package com.stardust.fieldsales.data.remote;

import android.content.Context;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;
import com.stardust.fieldsales.data.local.AppDatabase;
import com.stardust.fieldsales.data.local.Product;
import com.stardust.fieldsales.data.local.SessionManager;
import com.stardust.fieldsales.data.local.Shop;
import com.stardust.fieldsales.data.remote.ManagerModels.RemoteOrder;
import com.stardust.fieldsales.data.remote.ManagerModels.RemoteOrderItem;
import com.stardust.fieldsales.data.remote.ManagerModels.RemoteVisit;
import com.stardust.fieldsales.data.remote.ManagerModels.RepActivitySummary;
import com.stardust.fieldsales.sync.SyncScheduler;
import com.stardust.fieldsales.sync.SyncWorker;
import com.stardust.fieldsales.util.AppExecutors;
import com.stardust.fieldsales.util.DateUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Handles online Firebase interactions: authentication, initial Rep bootstrap (shops + catalog),
 * and Manager dashboard/detail queries.
 *
 * <p>All Manager queries explicitly request {@link Source#SERVER} so managers only ever see
 * records that have finished syncing to Firebase.
 */
public class FirebaseRepository {

    public interface Callback<T> {
        void onSuccess(T result);
        void onError(String message);
    }

    public static class LoginResult {
        public final String uid;
        public final String name;
        public final String role;
        public final int shopCount;
        public final int productCount;

        public LoginResult(String uid, String name, String role, int shopCount, int productCount) {
            this.uid = uid;
            this.name = name;
            this.role = role;
            this.shopCount = shopCount;
            this.productCount = productCount;
        }
    }

    /**
     * Checks whether Firebase was initialized from {@code app/google-services.json}.
     */
    public static boolean isFirebaseConfigured(Context context) {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context);
        }
        return !FirebaseApp.getApps(context).isEmpty();
    }

    /**
     * Signs into Firebase Auth, reads {@code users/{uid}} to resolve the user's role
     * ({@code REP} or {@code MANAGER}), and for Reps downloads assigned shops and product
     * catalog into Room so all subsequent Rep workflows work offline.
     */
    public static void loginAndBootstrap(
            Context context,
            String email,
            String password,
            Callback<LoginResult> callback
    ) {
        AppExecutors.IO.execute(() -> {
            if (!isFirebaseConfigured(context)) {
                postError(callback, "Firebase is not configured. Add app/google-services.json and rebuild.");
                return;
            }
            try {
                FirebaseAuth auth = FirebaseAuth.getInstance();
                AuthResult authResult = Tasks.await(auth.signInWithEmailAndPassword(email, password));
                FirebaseUser firebaseUser = authResult.getUser();
                if (firebaseUser == null) {
                    postError(callback, "Authentication failed: user unavailable.");
                    return;
                }

                String uid = firebaseUser.getUid();
                FirebaseFirestore firestore = FirebaseFirestore.getInstance();
                DocumentSnapshot userDoc = Tasks.await(
                        firestore.collection("users").document(uid).get(Source.SERVER)
                );

                if (!userDoc.exists()) {
                    auth.signOut();
                    postError(callback, "User profile missing in Firestore (users/" + uid + ").");
                    return;
                }

                String role = userDoc.getString("role");
                String name = userDoc.getString("name");
                String userEmail = userDoc.getString("email");
                if (name == null || name.trim().isEmpty()) {
                    name = email;
                }
                if (userEmail == null || userEmail.trim().isEmpty()) {
                    userEmail = email;
                }
                if (!SessionManager.ROLE_REP.equalsIgnoreCase(role)
                        && !SessionManager.ROLE_MANAGER.equalsIgnoreCase(role)) {
                    auth.signOut();
                    postError(callback, "Unsupported user role: " + role);
                    return;
                }

                String normalizedRole = role.toUpperCase();
                int shopCount = 0;
                int productCount = 0;

                if (SessionManager.ROLE_REP.equals(normalizedRole)) {
                    // Download assigned shops and product catalog once into local Room DB.
                    QuerySnapshot shopsSnap = Tasks.await(
                            firestore.collection("shops")
                                    .whereArrayContains("assignedRepIds", uid)
                                    .get(Source.SERVER)
                    );
                    List<Shop> shops = new ArrayList<>();
                    for (DocumentSnapshot doc : shopsSnap.getDocuments()) {
                        Shop shop = new Shop();
                        shop.id = doc.getId();
                        shop.name = safeString(doc.getString("name"));
                        shop.address = safeString(doc.getString("address"));
                        shop.latitude = safeDouble(doc.getDouble("latitude"));
                        shop.longitude = safeDouble(doc.getDouble("longitude"));
                        shop.assignedRepId = uid;
                        shops.add(shop);
                    }

                    QuerySnapshot productsSnap = Tasks.await(
                            firestore.collection("products").get(Source.SERVER)
                    );
                    List<Product> products = new ArrayList<>();
                    for (DocumentSnapshot doc : productsSnap.getDocuments()) {
                        Product product = new Product();
                        product.id = doc.getId();
                        product.name = safeString(doc.getString("name"));
                        product.unit = safeString(doc.getString("unit"));
                        product.priceMinor = safeLong(doc.getLong("priceMinor"));
                        product.updatedAt = safeLong(doc.getLong("updatedAt"));
                        products.add(product);
                    }

                    AppDatabase db = AppDatabase.get(context);
                    db.shopDao().replaceForRep(uid, shops);
                    db.productDao().replaceAll(products);

                    shopCount = shops.size();
                    productCount = products.size();
                    SyncScheduler.schedulePeriodicSync(context);
                    SyncScheduler.enqueueSync(context, false);
                }

                SessionManager session = new SessionManager(context);
                session.saveSession(uid, name, userEmail, normalizedRole, true);

                postSuccess(callback, new LoginResult(uid, name, normalizedRole, shopCount, productCount));
            } catch (Exception e) {
                String msg = e.getCause() != null && e.getCause().getMessage() != null
                        ? e.getCause().getMessage()
                        : e.getMessage();
                postError(callback, msg != null ? msg : "Login failed.");
            }
        });
    }

    /**
     * Refreshes the rep's assigned shops and product catalog from Firestore on demand.
     */
    public static void refreshRepCatalog(Context context, String repId, Callback<Void> callback) {
        AppExecutors.IO.execute(() -> {
            if (!isFirebaseConfigured(context)) {
                postError(callback, "Firebase is not configured.");
                return;
            }
            try {
                FirebaseFirestore firestore = FirebaseFirestore.getInstance();
                QuerySnapshot shopsSnap = Tasks.await(
                        firestore.collection("shops")
                                .whereArrayContains("assignedRepIds", repId)
                                .get(Source.SERVER)
                );
                List<Shop> shops = new ArrayList<>();
                for (DocumentSnapshot doc : shopsSnap.getDocuments()) {
                    Shop shop = new Shop();
                    shop.id = doc.getId();
                    shop.name = safeString(doc.getString("name"));
                    shop.address = safeString(doc.getString("address"));
                    shop.latitude = safeDouble(doc.getDouble("latitude"));
                    shop.longitude = safeDouble(doc.getDouble("longitude"));
                    shop.assignedRepId = repId;
                    shops.add(shop);
                }

                QuerySnapshot productsSnap = Tasks.await(
                        firestore.collection("products").get(Source.SERVER)
                );
                List<Product> products = new ArrayList<>();
                for (DocumentSnapshot doc : productsSnap.getDocuments()) {
                    Product product = new Product();
                    product.id = doc.getId();
                    product.name = safeString(doc.getString("name"));
                    product.unit = safeString(doc.getString("unit"));
                    product.priceMinor = safeLong(doc.getLong("priceMinor"));
                    product.updatedAt = safeLong(doc.getLong("updatedAt"));
                    products.add(product);
                }

                AppDatabase db = AppDatabase.get(context);
                db.shopDao().replaceForRep(repId, shops);
                SyncWorker.applyCatalogUpdateAndNotify(context, db, products);
                postSuccess(callback, null);
            } catch (Exception e) {
                String msg = e.getCause() != null ? e.getCause().getMessage() : e.getMessage();
                postError(callback, msg != null ? msg : "Refresh failed.");
            }
        });
    }

    /**
     * Fetches the live product catalog from Firestore {@link Source#SERVER} for the Manager editor.
     */
    public static void fetchProductsFromServer(
            Context context,
            Callback<List<Product>> callback
    ) {
        AppExecutors.IO.execute(() -> {
            if (!isFirebaseConfigured(context)) {
                postError(callback, "Firebase is not configured.");
                return;
            }
            try {
                FirebaseFirestore firestore = FirebaseFirestore.getInstance();
                QuerySnapshot snap = Tasks.await(
                        firestore.collection("products").get(Source.SERVER)
                );
                List<Product> products = new ArrayList<>();
                for (DocumentSnapshot doc : snap.getDocuments()) {
                    Product p = new Product();
                    p.id = doc.getId();
                    p.name = safeString(doc.getString("name"));
                    p.unit = safeString(doc.getString("unit"));
                    p.priceMinor = safeLong(doc.getLong("priceMinor"));
                    p.updatedAt = safeLong(doc.getLong("updatedAt"));
                    products.add(p);
                }
                Collections.sort(products, (a, b) -> a.name.compareToIgnoreCase(b.name));
                postSuccess(callback, products);
            } catch (Exception e) {
                String msg = e.getCause() != null && e.getCause().getMessage() != null
                        ? e.getCause().getMessage()
                        : e.getMessage();
                postError(callback, msg != null ? msg : "Failed to load products.");
            }
        });
    }

    /**
     * Creates or updates a product document in Firestore {@code products/{id}} from the Manager UI.
     */
    public static void saveProductOnServer(
            Context context,
            Product product,
            Callback<Void> callback
    ) {
        AppExecutors.IO.execute(() -> {
            if (!isFirebaseConfigured(context)) {
                postError(callback, "Firebase is not configured.");
                return;
            }
            try {
                FirebaseFirestore firestore = FirebaseFirestore.getInstance();
                Map<String, Object> data = new HashMap<>();
                data.put("name", product.name);
                data.put("unit", product.unit);
                data.put("priceMinor", product.priceMinor);
                data.put("updatedAt", System.currentTimeMillis());

                Tasks.await(firestore.collection("products").document(product.id).set(data));
                postSuccess(callback, null);
            } catch (Exception e) {
                String msg = e.getCause() != null && e.getCause().getMessage() != null
                        ? e.getCause().getMessage()
                        : e.getMessage();
                postError(callback, msg != null ? msg : "Failed to save product.");
            }
        });
    }

    /**
     * Deletes a product document from Firestore {@code products/{id}} from the Manager UI.
     */
    public static void deleteProductOnServer(
            Context context,
            String productId,
            Callback<Void> callback
    ) {
        AppExecutors.IO.execute(() -> {
            if (!isFirebaseConfigured(context)) {
                postError(callback, "Firebase is not configured.");
                return;
            }
            try {
                FirebaseFirestore firestore = FirebaseFirestore.getInstance();
                Tasks.await(firestore.collection("products").document(productId).delete());
                postSuccess(callback, null);
            } catch (Exception e) {
                String msg = e.getCause() != null && e.getCause().getMessage() != null
                        ? e.getCause().getMessage()
                        : e.getMessage();
                postError(callback, msg != null ? msg : "Failed to delete product.");
            }
        });
    }

    /**
     * Fetches today's synced activity aggregated per sales representative for the Manager Dashboard.
     */
    public static void fetchManagerDashboardToday(
            Context context,
            Callback<List<RepActivitySummary>> callback
    ) {
        AppExecutors.IO.execute(() -> {
            if (!isFirebaseConfigured(context)) {
                postError(callback, "Firebase is not configured.");
                return;
            }
            try {
                FirebaseFirestore firestore = FirebaseFirestore.getInstance();
                String today = DateUtil.todayDateKey();

                // Seed map with all known reps so reps with zero synced visits today still appear.
                Map<String, RepActivitySummary> byRep = new LinkedHashMap<>();
                QuerySnapshot repsSnap = Tasks.await(
                        firestore.collection("users")
                                .whereEqualTo("role", SessionManager.ROLE_REP)
                                .get(Source.SERVER)
                );
                for (DocumentSnapshot doc : repsSnap.getDocuments()) {
                    RepActivitySummary summary = new RepActivitySummary();
                    summary.repId = doc.getId();
                    summary.repName = safeString(doc.getString("name"));
                    summary.repEmail = safeString(doc.getString("email"));
                    if (summary.repName.isEmpty()) {
                        summary.repName = summary.repEmail;
                    }
                    byRep.put(summary.repId, summary);
                }

                QuerySnapshot visitsSnap = Tasks.await(
                        firestore.collection("visits")
                                .whereEqualTo("dateKey", today)
                                .get(Source.SERVER)
                );
                for (DocumentSnapshot doc : visitsSnap.getDocuments()) {
                    String repId = safeString(doc.getString("repId"));
                    RepActivitySummary summary = getOrCreateSummary(byRep, repId, doc.getString("repName"));
                    summary.visitCount++;
                    if (Boolean.TRUE.equals(doc.getBoolean("outOfRange"))) {
                        summary.outOfRangeCount++;
                    }
                }

                QuerySnapshot ordersSnap = Tasks.await(
                        firestore.collection("orders")
                                .whereEqualTo("dateKey", today)
                                .get(Source.SERVER)
                );
                for (DocumentSnapshot doc : ordersSnap.getDocuments()) {
                    String repId = safeString(doc.getString("repId"));
                    RepActivitySummary summary = getOrCreateSummary(byRep, repId, doc.getString("repName"));
                    summary.orderCount++;
                    summary.totalOrderValueMinor += safeLong(doc.getLong("totalMinor"));
                    if (Boolean.TRUE.equals(doc.getBoolean("priceChanged"))) {
                        summary.priceChangedCount++;
                    }
                }

                List<RepActivitySummary> result = new ArrayList<>(byRep.values());
                Collections.sort(result, (a, b) -> {
                    int cmp = Long.compare(b.totalOrderValueMinor, a.totalOrderValueMinor);
                    return cmp != 0 ? cmp : a.repName.compareToIgnoreCase(b.repName);
                });
                postSuccess(callback, result);
            } catch (Exception e) {
                String msg = e.getCause() != null && e.getCause().getMessage() != null
                        ? e.getCause().getMessage()
                        : e.getMessage();
                postError(callback, msg != null ? msg : "Unable to load manager dashboard.");
            }
        });
    }

    /**
     * Fetches today's synced visits and linked orders for a single rep from Firebase.
     */
    public static void fetchRepTodayActivity(
            Context context,
            String repId,
            Callback<List<RemoteVisit>> callback
    ) {
        AppExecutors.IO.execute(() -> {
            if (!isFirebaseConfigured(context)) {
                postError(callback, "Firebase is not configured.");
                return;
            }
            try {
                FirebaseFirestore firestore = FirebaseFirestore.getInstance();
                String today = DateUtil.todayDateKey();

                QuerySnapshot visitsSnap = Tasks.await(
                        firestore.collection("visits")
                                .whereEqualTo("repId", repId)
                                .whereEqualTo("dateKey", today)
                                .get(Source.SERVER)
                );

                Map<String, RemoteVisit> visitMap = new HashMap<>();
                List<RemoteVisit> visits = new ArrayList<>();
                for (DocumentSnapshot doc : visitsSnap.getDocuments()) {
                    RemoteVisit visit = new RemoteVisit();
                    visit.id = doc.getId();
                    visit.shopId = safeString(doc.getString("shopId"));
                    visit.shopName = safeString(doc.getString("shopName"));
                    visit.repId = safeString(doc.getString("repId"));
                    visit.repName = safeString(doc.getString("repName"));
                    visit.deviceTime = safeLong(doc.getLong("deviceTime"));
                    visit.distanceMeters = safeFloat(doc.getDouble("distanceMeters"));
                    visit.outOfRange = Boolean.TRUE.equals(doc.getBoolean("outOfRange"));
                    visit.outOfRangeReason = safeString(doc.getString("outOfRangeReason"));
                    visit.mockLocation = Boolean.TRUE.equals(doc.getBoolean("mockLocation"));
                    visit.photoUrl = safeString(doc.getString("photoUrl"));
                    visitMap.put(visit.id, visit);
                    visits.add(visit);
                }

                QuerySnapshot ordersSnap = Tasks.await(
                        firestore.collection("orders")
                                .whereEqualTo("repId", repId)
                                .whereEqualTo("dateKey", today)
                                .get(Source.SERVER)
                );

                for (DocumentSnapshot doc : ordersSnap.getDocuments()) {
                    RemoteOrder order = parseRemoteOrder(doc);
                    RemoteVisit parentVisit = visitMap.get(order.visitId);
                    if (parentVisit == null) {
                        // Defensive fallback if an order synced after midnight or its visit has another dateKey.
                        parentVisit = new RemoteVisit();
                        parentVisit.id = order.visitId;
                        parentVisit.shopId = order.shopId;
                        parentVisit.shopName = order.shopName;
                        parentVisit.repId = order.repId;
                        parentVisit.repName = order.repName;
                        parentVisit.deviceTime = order.createdAt;
                        visitMap.put(parentVisit.id, parentVisit);
                        visits.add(parentVisit);
                    }
                    parentVisit.orders.add(order);
                }

                for (RemoteVisit visit : visits) {
                    Collections.sort(visit.orders, (a, b) -> Long.compare(b.createdAt, a.createdAt));
                }
                Collections.sort(visits, (a, b) -> Long.compare(b.deviceTime, a.deviceTime));
                postSuccess(callback, visits);
            } catch (Exception e) {
                String msg = e.getCause() != null && e.getCause().getMessage() != null
                        ? e.getCause().getMessage()
                        : e.getMessage();
                postError(callback, msg != null ? msg : "Unable to load rep activity.");
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static RemoteOrder parseRemoteOrder(DocumentSnapshot doc) {
        RemoteOrder order = new RemoteOrder();
        order.id = doc.getId();
        order.visitId = safeString(doc.getString("visitId"));
        order.shopId = safeString(doc.getString("shopId"));
        order.shopName = safeString(doc.getString("shopName"));
        order.repId = safeString(doc.getString("repId"));
        order.repName = safeString(doc.getString("repName"));
        order.createdAt = safeLong(doc.getLong("createdAt"));
        order.totalMinor = safeLong(doc.getLong("totalMinor"));
        order.serverTotalMinor = safeLong(doc.getLong("serverTotalMinor"));
        order.priceChanged = Boolean.TRUE.equals(doc.getBoolean("priceChanged"));

        Object rawItems = doc.get("items");
        if (rawItems instanceof List<?>) {
            for (Object entry : (List<?>) rawItems) {
                if (entry instanceof Map<?, ?>) {
                    Map<String, Object> map = (Map<String, Object>) entry;
                    RemoteOrderItem item = new RemoteOrderItem();
                    item.id = asString(map.get("id"));
                    item.productId = asString(map.get("productId"));
                    item.productName = asString(map.get("productName"));
                    item.unit = asString(map.get("unit"));
                    item.quantity = asInt(map.get("quantity"));
                    item.unitPriceMinor = asLong(map.get("unitPriceMinor"));
                    item.serverUnitPriceMinor = asLong(map.get("serverUnitPriceMinor"));
                    order.items.add(item);
                }
            }
        }
        return order;
    }

    private static RepActivitySummary getOrCreateSummary(
            Map<String, RepActivitySummary> map,
            String repId,
            String repName
    ) {
        RepActivitySummary summary = map.get(repId);
        if (summary == null) {
            summary = new RepActivitySummary();
            summary.repId = repId;
            summary.repName = repName != null && !repName.isEmpty() ? repName : repId;
            map.put(repId, summary);
        }
        return summary;
    }

    private static <T> void postSuccess(Callback<T> cb, T data) {
        AppExecutors.MAIN.post(() -> cb.onSuccess(data));
    }

    private static <T> void postError(Callback<T> cb, String message) {
        AppExecutors.MAIN.post(() -> cb.onError(message));
    }

    private static String safeString(String v) {
        return v == null ? "" : v;
    }

    private static double safeDouble(Double v) {
        return v == null ? 0.0 : v;
    }

    private static float safeFloat(Double v) {
        return v == null ? 0f : v.floatValue();
    }

    private static long safeLong(Long v) {
        return v == null ? 0L : v;
    }

    private static String asString(Object o) {
        return o == null ? "" : String.valueOf(o);
    }

    private static int asInt(Object o) {
        return o instanceof Number ? ((Number) o).intValue() : 0;
    }

    private static long asLong(Object o) {
        return o instanceof Number ? ((Number) o).longValue() : 0L;
    }
}
