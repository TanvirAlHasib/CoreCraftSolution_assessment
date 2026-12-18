package com.stardust.fieldsales.sync;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Base64;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageException;
import com.google.firebase.storage.StorageReference;
import com.stardust.fieldsales.data.local.AppDatabase;
import com.stardust.fieldsales.data.local.Order;
import com.stardust.fieldsales.data.local.OrderDao;
import com.stardust.fieldsales.data.local.OrderItem;
import com.stardust.fieldsales.data.local.Product;
import com.stardust.fieldsales.data.local.SessionManager;
import com.stardust.fieldsales.data.local.Visit;
import com.stardust.fieldsales.data.local.VisitDao;
import com.stardust.fieldsales.data.remote.CatalogDiffHelper;
import com.stardust.fieldsales.data.remote.FirebaseRepository;
import com.stardust.fieldsales.data.remote.PriceConflictResolver;
import com.stardust.fieldsales.util.DateUtil;
import com.stardust.fieldsales.util.NotificationHelper;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * WorkManager background worker implementing the offline-to-cloud sync pipeline:
 * <pre>Local DB (Room) → Photo (Firebase Storage) → Visit (Firestore) → Order (Firestore)</pre>
 *
 * <p>Key guarantees:
 * <ul>
 *     <li>Strict ordering: a visit photo uploads before the visit document, and a visit
 *     document must be {@code SYNCED} before any linked order uploads.</li>
 *     <li>Price conflict check: before uploading each order, live server product prices are
 *     fetched via {@link Source#SERVER}. Quoted prices are preserved, and any mismatch
 *     flags {@code priceChanged = true} with both prices recorded.</li>
 *     <li>Idempotent retries: already-uploaded photo URLs are saved immediately in Room so a
 *     subsequent retry does not re-upload the binary image.</li>
 * </ul>
 */
public class SyncWorker extends Worker {

    private static final String TAG = "FieldSalesSync";

    public SyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        if (!FirebaseRepository.isFirebaseConfigured(context)) {
            return Result.failure();
        }

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            return Result.failure();
        }

        AppDatabase db = AppDatabase.get(context);
        VisitDao visitDao = db.visitDao();
        OrderDao orderDao = db.orderDao();
        FirebaseFirestore firestore = FirebaseFirestore.getInstance();
        FirebaseStorage storage = FirebaseStorage.getInstance();

        boolean hadFailure = false;

        // 1. Upload pending/failed visits in chronological order: Photo first, then Visit doc.
        List<Visit> unsyncedVisits = visitDao.getUnsyncedSync();
        for (Visit visit : unsyncedVisits) {
            try {
                String photoUrl = visit.photoUrl;
                if ((photoUrl == null || photoUrl.isEmpty())
                        && visit.photoPath != null && !visit.photoPath.isEmpty()) {
                    File photoFile = new File(visit.photoPath);
                    if (photoFile.exists()) {
                        photoUrl = uploadPhotoOrFallback(storage, visit, photoFile);
                        // Persist URL right away so retries skip re-uploading the image.
                        visitDao.updatePhotoUrl(visit.id, photoUrl);
                    }
                }

                Map<String, Object> visitMap = new HashMap<>();
                visitMap.put("id", visit.id);
                visitMap.put("shopId", visit.shopId);
                visitMap.put("shopName", visit.shopName);
                visitMap.put("repId", visit.repId);
                visitMap.put("repName", visit.repName);
                visitMap.put("deviceTime", visit.deviceTime);
                visitMap.put("dateKey", DateUtil.dateKeyFor(visit.deviceTime));
                visitMap.put("latitude", visit.latitude);
                visitMap.put("longitude", visit.longitude);
                visitMap.put("accuracyMeters", visit.accuracyMeters);
                visitMap.put("distanceMeters", visit.distanceMeters);
                visitMap.put("outOfRange", visit.outOfRange);
                visitMap.put("outOfRangeReason", visit.outOfRangeReason);
                visitMap.put("mockLocation", visit.mockLocation);
                visitMap.put("photoUrl", photoUrl != null ? photoUrl : "");
                visitMap.put("syncedAt", System.currentTimeMillis());

                Tasks.await(firestore.collection("visits").document(visit.id).set(visitMap));
                visitDao.updateSync(visit.id, Visit.SYNC_SYNCED, photoUrl != null ? photoUrl : "", "");
            } catch (Exception e) {
                hadFailure = true;
                visitDao.updateSync(visit.id, Visit.SYNC_FAILED, visit.photoUrl, extractMessage(e));
            }
        }

        // 2. Always fetch the live product catalog from Firestore (Source.SERVER) so we can both
        //    check order price conflicts and push any manager catalog updates to the rep's Room DB.
        List<Product> liveCatalog = null;
        Map<String, Long> serverPrices = null;
        try {
            liveCatalog = fetchLiveCatalogFromServer(firestore);
            serverPrices = new HashMap<>();
            for (Product p : liveCatalog) {
                serverPrices.put(p.id, p.priceMinor);
            }
        } catch (Exception e) {
            hadFailure = true;
            List<Order> pendingOrders = orderDao.getUnsyncedSync();
            for (Order order : pendingOrders) {
                orderDao.updateSyncResult(order.id, Order.SYNC_FAILED, order.priceChanged,
                        order.serverTotalMinor, extractMessage(e));
            }
        }

        // 3. Upload pending/failed orders after checking live server catalog prices.
        if (serverPrices != null) {
            List<Order> unsyncedOrders = orderDao.getUnsyncedSync();
            for (Order order : unsyncedOrders) {
                // Enforce invariant: photo -> visit -> order. Wait if parent visit is still unsynced.
                Visit parentVisit = visitDao.getByIdSync(order.visitId);
                if (parentVisit != null && !Visit.SYNC_SYNCED.equals(parentVisit.syncStatus)) {
                    hadFailure = true;
                    continue;
                }

                try {
                    List<OrderItem> items = orderDao.getItemsSync(order.id);
                    PriceConflictResolver.ResolutionResult resolution =
                            PriceConflictResolver.resolve(order, items, serverPrices);

                    List<Map<String, Object>> itemMaps = new ArrayList<>();
                    for (OrderItem item : items) {
                        Map<String, Object> itemMap = new HashMap<>();
                        itemMap.put("id", item.id);
                        itemMap.put("productId", item.productId);
                        itemMap.put("productName", item.productName);
                        itemMap.put("unit", item.unit);
                        itemMap.put("quantity", item.quantity);
                        itemMap.put("unitPriceMinor", item.unitPriceMinor);
                        itemMap.put("serverUnitPriceMinor", item.serverUnitPriceMinor);
                        itemMaps.add(itemMap);
                    }

                    Map<String, Object> orderMap = new HashMap<>();
                    orderMap.put("id", order.id);
                    orderMap.put("visitId", order.visitId);
                    orderMap.put("shopId", order.shopId);
                    orderMap.put("shopName", order.shopName);
                    orderMap.put("repId", order.repId);
                    orderMap.put("repName", order.repName);
                    orderMap.put("createdAt", order.createdAt);
                    orderMap.put("dateKey", DateUtil.dateKeyFor(order.createdAt));
                    orderMap.put("totalMinor", resolution.quotedTotalMinor);
                    orderMap.put("serverTotalMinor", resolution.serverTotalMinor);
                    orderMap.put("priceChanged", resolution.priceChanged);
                    orderMap.put("items", itemMaps);
                    orderMap.put("syncedAt", System.currentTimeMillis());

                    Tasks.await(firestore.collection("orders").document(order.id).set(orderMap));

                    orderDao.updateItems(items);
                    orderDao.updateSyncResult(
                            order.id,
                            Order.SYNC_SYNCED,
                            resolution.priceChanged,
                            resolution.serverTotalMinor,
                            ""
                    );
                } catch (Exception e) {
                    hadFailure = true;
                    orderDao.updateSyncResult(
                            order.id,
                            Order.SYNC_FAILED,
                            order.priceChanged,
                            order.serverTotalMinor,
                            extractMessage(e)
                    );
                }
            }

            // 4. Refresh local Room product catalog and notify the rep if the manager added,
            //    removed, or repriced any product while the rep was offline.
            applyCatalogUpdateAndNotify(context, db, liveCatalog);
        }

        return hadFailure ? Result.retry() : Result.success();
    }

    /**
     * Fetches the live product catalog from Firestore {@link Source#SERVER} (bypassing offline cache).
     */
    private List<Product> fetchLiveCatalogFromServer(FirebaseFirestore firestore) throws Exception {
        QuerySnapshot snap = Tasks.await(firestore.collection("products").get(Source.SERVER));
        List<Product> catalog = new ArrayList<>();

        for (DocumentSnapshot doc : snap.getDocuments()) {
            Product product = new Product();
            product.id = doc.getId();
            product.name = doc.getString("name") != null ? doc.getString("name") : "";
            product.unit = doc.getString("unit") != null ? doc.getString("unit") : "";
            Long price = doc.getLong("priceMinor");
            product.priceMinor = price != null ? price : 0L;
            Long updatedAt = doc.getLong("updatedAt");
            product.updatedAt = updatedAt != null ? updatedAt : 0L;
            catalog.add(product);
        }
        return catalog;
    }

    /**
     * Compares {@code newCatalog} against the rep's locally cached catalog, persists the update
     * to Room, and fires both an in-app banner notice and an Android system notification on change.
     */
    public static CatalogDiffHelper.DiffSummary applyCatalogUpdateAndNotify(
            Context context,
            AppDatabase db,
            List<Product> newCatalog
    ) {
        List<Product> oldCatalog = db.productDao().getAllSync();
        CatalogDiffHelper.DiffSummary diff = CatalogDiffHelper.diff(oldCatalog, newCatalog);
        db.productDao().replaceAll(newCatalog);

        if (diff.hasChanges()) {
            new SessionManager(context).setCatalogUpdateNotice(diff.message);
            NotificationHelper.showCatalogUpdatedNotification(context, diff.message);
        }
        return diff;
    }

    /**
     * Uploads the proof photo to Firebase Storage. If the Firebase Storage bucket has not been
     * provisioned yet (HTTP 404 / {@code ERROR_OBJECT_NOT_FOUND}, common on Spark projects where
     * Storage wasn't enabled), falls back to a small compressed JPEG data URI so the visit and
     * order pipeline can still complete end-to-end.
     */
    private String uploadPhotoOrFallback(FirebaseStorage storage, Visit visit, File photoFile)
            throws Exception {
        try {
            StorageReference photoRef = storage.getReference()
                    .child("visit_photos")
                    .child(visit.repId)
                    .child(visit.id + ".jpg");
            Tasks.await(photoRef.putFile(Uri.fromFile(photoFile)));
            Uri downloadUri = Tasks.await(photoRef.getDownloadUrl());
            return downloadUri.toString();
        } catch (Exception e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            if (cause instanceof StorageException) {
                StorageException se = (StorageException) cause;
                if (se.getHttpResultCode() == 404
                        || se.getErrorCode() == StorageException.ERROR_OBJECT_NOT_FOUND) {
                    Log.w(TAG, "Firebase Storage bucket not provisioned; encoding compressed thumbnail fallback.");
                    return encodeCompressedThumbnailDataUri(photoFile);
                }
            }
            throw e;
        }
    }

    /**
     * Scales and compresses a local check-in photo into a lightweight {@code data:image/jpeg;base64,...}
     * URI (~15-35 KB) suitable for embedding in Firestore when Storage is not enabled.
     */
    private static String encodeCompressedThumbnailDataUri(File photoFile) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inSampleSize = 4;
        Bitmap decoded = BitmapFactory.decodeFile(photoFile.getAbsolutePath(), bounds);
        if (decoded == null) {
            return "";
        }

        int maxDim = 480;
        int w = decoded.getWidth();
        int h = decoded.getHeight();
        Bitmap scaled = decoded;
        if (w > maxDim || h > maxDim) {
            float scale = Math.min((float) maxDim / w, (float) maxDim / h);
            scaled = Bitmap.createScaledBitmap(
                    decoded,
                    Math.max(1, Math.round(w * scale)),
                    Math.max(1, Math.round(h * scale)),
                    true
            );
            if (scaled != decoded) {
                decoded.recycle();
            }
        }

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        scaled.compress(Bitmap.CompressFormat.JPEG, 60, baos);
        scaled.recycle();
        String b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
        return "data:image/jpeg;base64," + b64;
    }

    private static String extractMessage(Exception e) {
        if (e.getCause() != null && e.getCause().getMessage() != null) {
            return e.getCause().getMessage();
        }
        return e.getMessage() != null ? e.getMessage() : "Sync error";
    }
}
