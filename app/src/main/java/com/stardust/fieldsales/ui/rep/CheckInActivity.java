package com.stardust.fieldsales.ui.rep;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.location.Location;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.view.WindowCompat;
import androidx.lifecycle.LiveData;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;
import com.stardust.fieldsales.R;
import com.stardust.fieldsales.data.local.AppDatabase;
import com.stardust.fieldsales.data.local.OrderWithItems;
import com.stardust.fieldsales.data.local.SessionManager;
import com.stardust.fieldsales.data.local.Shop;
import com.stardust.fieldsales.data.local.Visit;
import com.stardust.fieldsales.databinding.ActivityCheckInBinding;
import com.stardust.fieldsales.sync.SyncScheduler;
import com.stardust.fieldsales.util.AppExecutors;
import com.stardust.fieldsales.util.DateUtil;
import com.stardust.fieldsales.util.DistanceUtil;
import com.stardust.fieldsales.util.MoneyUtil;
import com.stardust.fieldsales.util.UiUtil;

import java.io.File;
import java.util.List;
import java.util.UUID;

/**
 * Shop Check-in screen supporting 100% offline operation:
 * <ol>
 *     <li>Grabs GPS coordinates via FusedLocationProvider and computes distance to the shop.</li>
 *     <li>Flags visits farther than 150m as {@code OUT_OF_RANGE} and requires a short reason.</li>
 *     <li>Captures a local proof photo via {@link FileProvider} and device camera.</li>
 *     <li>Persists the {@link Visit} locally as {@code PENDING} and schedules background sync.</li>
 *     <li>Enables tapping "New order" immediately once checked in.</li>
 * </ol>
 */
public class CheckInActivity extends AppCompatActivity {

    public static final String EXTRA_SHOP_ID = "extra_shop_id";

    private ActivityCheckInBinding binding;
    private AppDatabase db;
    private SessionManager session;
    private FusedLocationProviderClient fusedLocationClient;

    private Shop shop;
    private Visit latestVisit;
    private LiveData<List<OrderWithItems>> activeOrdersLiveData;

    private Location currentLocation;
    private float currentDistanceMeters = -1f;
    private File pendingPhotoFile;
    private boolean hasPhoto = false;

    private final ActivityResultLauncher<String[]> locationPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                boolean granted = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_FINE_LOCATION))
                        || Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_COARSE_LOCATION));
                if (granted) {
                    fetchLocation();
                } else {
                    UiUtil.styleBadge(binding.tvDistanceBadge, R.color.status_red_bg, R.color.status_red_text);
                    binding.tvDistanceBadge.setText("Location permission denied");
                }
            });

    private final ActivityResultLauncher<String> cameraPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    launchCamera();
                } else {
                    Toast.makeText(this, "Camera permission is required for shop proof photo.", Toast.LENGTH_SHORT).show();
                }
            });

    private final ActivityResultLauncher<Uri> takePictureLauncher =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), success -> {
                if (success && pendingPhotoFile != null && pendingPhotoFile.exists() && pendingPhotoFile.length() > 0) {
                    hasPhoto = true;
                    showPhotoPreview(pendingPhotoFile);
                    binding.btnTakePhoto.setText("Retake Shop Photo");
                } else {
                    hasPhoto = false;
                    if (pendingPhotoFile != null && pendingPhotoFile.exists()) {
                        pendingPhotoFile.delete();
                    }
                    Toast.makeText(this, "Photo capture cancelled.", Toast.LENGTH_SHORT).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());

        binding = ActivityCheckInBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        UiUtil.applySystemBarInsets(binding.checkInRoot);

        db = AppDatabase.get(this);
        session = new SessionManager(this);
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        String shopId = getIntent().getStringExtra(EXTRA_SHOP_ID);
        if (shopId == null || shopId.isEmpty()) {
            finish();
            return;
        }

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnRefreshGps.setOnClickListener(v -> requestLocationAndFetch());
        binding.btnTakePhoto.setOnClickListener(v -> checkCameraAndLaunch());
        binding.btnCheckIn.setOnClickListener(v -> saveCheckIn());
        binding.btnNewOrder.setOnClickListener(v -> openNewOrder());

        loadShopAndObserveVisit(shopId);
        requestLocationAndFetch();
    }

    private void loadShopAndObserveVisit(String shopId) {
        AppExecutors.DB.execute(() -> {
            Shop loaded = db.shopDao().getByIdSync(shopId);
            AppExecutors.MAIN.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (loaded == null) {
                    Toast.makeText(this, "Shop not found locally.", Toast.LENGTH_SHORT).show();
                    finish();
                    return;
                }
                shop = loaded;
                binding.tvShopName.setText(shop.name);
                binding.tvShopAddress.setText(shop.address);
                updateDistanceUi();
            });
        });

        db.visitDao()
                .observeTodayLatestForShop(shopId, session.getUid(), DateUtil.startOfToday())
                .observe(this, visit -> {
                    latestVisit = visit;
                    renderActiveVisit(visit);
                });
    }

    private void renderActiveVisit(Visit visit) {
        if (visit == null) {
            binding.cardActiveVisit.setVisibility(View.GONE);
            return;
        }
        binding.cardActiveVisit.setVisibility(View.VISIBLE);

        String rangeTag = visit.outOfRange ? " • OUT_OF_RANGE" : "";
        binding.tvActiveVisitMeta.setText(String.format(java.util.Locale.US,
                "Time: %s • Distance: %s%s",
                DateUtil.formatTime(visit.deviceTime),
                DistanceUtil.formatDistance(visit.distanceMeters),
                rangeTag));

        if (Visit.SYNC_SYNCED.equals(visit.syncStatus)) {
            UiUtil.styleBadge(binding.tvActiveVisitSync, R.color.status_green_bg, R.color.status_green_text);
            binding.tvActiveVisitSync.setText("SYNCED");
        } else if (Visit.SYNC_FAILED.equals(visit.syncStatus)) {
            UiUtil.styleBadge(binding.tvActiveVisitSync, R.color.status_red_bg, R.color.status_red_text);
            binding.tvActiveVisitSync.setText("RETRYING");
        } else {
            UiUtil.styleBadge(binding.tvActiveVisitSync, R.color.status_amber_bg, R.color.status_amber_text);
            binding.tvActiveVisitSync.setText("PENDING");
        }

        // Observe orders linked to this visit so the rep can see what they already captured.
        if (activeOrdersLiveData != null) {
            activeOrdersLiveData.removeObservers(this);
        }
        activeOrdersLiveData = db.orderDao().observeOrdersForVisit(visit.id);
        activeOrdersLiveData.observe(this, orders -> {
            if (orders == null || orders.isEmpty()) {
                binding.tvActiveVisitOrders.setVisibility(View.GONE);
            } else {
                binding.tvActiveVisitOrders.setVisibility(View.VISIBLE);
                StringBuilder sb = new StringBuilder("Orders this visit:\n");
                for (OrderWithItems owi : orders) {
                    int itemCount = owi.items != null ? owi.items.size() : 0;
                    sb.append("• ").append(DateUtil.formatTime(owi.order.createdAt))
                            .append(" — ").append(itemCount).append(" item(s), ")
                            .append(MoneyUtil.formatBdt(owi.order.totalMinor))
                            .append(" [").append(owi.order.syncStatus).append("]");
                    if (owi.order.priceChanged) {
                        sb.append(" [PRICE_CHANGED]");
                    }
                    sb.append("\n");
                }
                binding.tvActiveVisitOrders.setText(sb.toString().trim());
            }
        });
    }

    private void requestLocationAndFetch() {
        boolean hasFine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean hasCoarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;

        if (hasFine || hasCoarse) {
            fetchLocation();
        } else {
            locationPermLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
        }
    }

    @SuppressLint("MissingPermission")
    private void fetchLocation() {
        UiUtil.styleBadge(binding.tvDistanceBadge, R.color.status_gray_bg, R.color.status_gray_text);
        binding.tvDistanceBadge.setText("Fetching GPS...");

        CancellationTokenSource cts = new CancellationTokenSource();
        fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.getToken())
                .addOnSuccessListener(this, location -> {
                    if (location != null) {
                        currentLocation = location;
                        updateDistanceUi();
                    } else {
                        // Fall back to last cached location if live GPS fix times out indoors.
                        fusedLocationClient.getLastLocation().addOnSuccessListener(this, lastLoc -> {
                            if (lastLoc != null) {
                                currentLocation = lastLoc;
                                updateDistanceUi();
                            } else {
                                UiUtil.styleBadge(binding.tvDistanceBadge, R.color.status_red_bg, R.color.status_red_text);
                                binding.tvDistanceBadge.setText("GPS unavailable — tap Refresh GPS");
                            }
                        });
                    }
                })
                .addOnFailureListener(this, e -> {
                    UiUtil.styleBadge(binding.tvDistanceBadge, R.color.status_red_bg, R.color.status_red_text);
                    binding.tvDistanceBadge.setText("GPS error: " + e.getMessage());
                });
    }

    private void updateDistanceUi() {
        if (currentLocation == null || shop == null) return;

        currentDistanceMeters = DistanceUtil.distanceMeters(
                currentLocation.getLatitude(),
                currentLocation.getLongitude(),
                shop.latitude,
                shop.longitude
        );

        boolean outOfRange = DistanceUtil.isOutOfRange(currentDistanceMeters);
        if (outOfRange) {
            UiUtil.styleBadge(binding.tvDistanceBadge, R.color.status_red_bg, R.color.status_red_text);
            binding.tvDistanceBadge.setText(DistanceUtil.formatDistance(currentDistanceMeters)
                    + " away — OUT_OF_RANGE");
            binding.tilOutOfRangeReason.setVisibility(View.VISIBLE);
        } else {
            UiUtil.styleBadge(binding.tvDistanceBadge, R.color.status_green_bg, R.color.status_green_text);
            binding.tvDistanceBadge.setText(DistanceUtil.formatDistance(currentDistanceMeters)
                    + " away (Within 150 m)");
            binding.tilOutOfRangeReason.setVisibility(View.GONE);
        }

        binding.tvGpsCoords.setText(String.format(java.util.Locale.US,
                "Rep: %.5f, %.5f (±%.0f m)  •  Shop: %.5f, %.5f",
                currentLocation.getLatitude(),
                currentLocation.getLongitude(),
                currentLocation.getAccuracy(),
                shop.latitude,
                shop.longitude));
    }

    private void checkCameraAndLaunch() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            launchCamera();
        } else {
            cameraPermLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void launchCamera() {
        try {
            File dir = new File(getFilesDir(), "visit_photos");
            if (!dir.exists()) {
                dir.mkdirs();
            }
            pendingPhotoFile = new File(dir, "visit_" + UUID.randomUUID() + ".jpg");
            Uri photoUri = FileProvider.getUriForFile(
                    this,
                    getPackageName() + ".fileprovider",
                    pendingPhotoFile
            );
            takePictureLauncher.launch(photoUri);
        } catch (Exception e) {
            Toast.makeText(this, "Unable to launch camera: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void showPhotoPreview(File file) {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = 4;
        Bitmap bmp = BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
        if (bmp != null) {
            binding.ivPhotoPreview.setImageBitmap(bmp);
            binding.ivPhotoPreview.setVisibility(View.VISIBLE);
        }
    }

    private void saveCheckIn() {
        if (shop == null) return;

        if (currentLocation == null || currentDistanceMeters < 0f) {
            Toast.makeText(this, "Waiting for GPS location. Tap Refresh GPS.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!hasPhoto || pendingPhotoFile == null || !pendingPhotoFile.exists()) {
            Toast.makeText(this, "Please take a photo of the shop as proof.", Toast.LENGTH_SHORT).show();
            return;
        }

        boolean outOfRange = DistanceUtil.isOutOfRange(currentDistanceMeters);
        String reason = binding.etOutOfRangeReason.getText() == null
                ? ""
                : binding.etOutOfRangeReason.getText().toString().trim();

        if (outOfRange && reason.isEmpty()) {
            binding.tilOutOfRangeReason.setError("Please enter a short reason for out-of-range check-in.");
            return;
        }
        binding.tilOutOfRangeReason.setError(null);

        Visit visit = new Visit();
        visit.id = UUID.randomUUID().toString();
        visit.shopId = shop.id;
        visit.shopName = shop.name;
        visit.repId = session.getUid();
        visit.repName = session.getName();
        visit.deviceTime = System.currentTimeMillis();
        visit.latitude = currentLocation.getLatitude();
        visit.longitude = currentLocation.getLongitude();
        visit.accuracyMeters = currentLocation.getAccuracy();
        visit.distanceMeters = currentDistanceMeters;
        visit.outOfRange = outOfRange;
        visit.outOfRangeReason = reason;
        visit.mockLocation = isMock(currentLocation);
        visit.photoPath = pendingPhotoFile.getAbsolutePath();
        visit.photoUrl = "";
        visit.syncStatus = Visit.SYNC_PENDING;

        binding.btnCheckIn.setEnabled(false);
        // Save locally first—UI never waits for Firebase or network connectivity.
        AppExecutors.DB.execute(() -> {
            db.visitDao().insert(visit);
            SyncScheduler.enqueueSync(this, false);

            AppExecutors.MAIN.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                binding.btnCheckIn.setEnabled(true);
                Toast.makeText(this, "Check-in saved locally (PENDING sync).", Toast.LENGTH_SHORT).show();
                // Reset photo draft so a second check-in requires a fresh photo.
                hasPhoto = false;
                pendingPhotoFile = null;
                binding.ivPhotoPreview.setVisibility(View.GONE);
                binding.btnTakePhoto.setText("Take Shop Photo");
                binding.etOutOfRangeReason.setText("");
            });
        });
    }

    private void openNewOrder() {
        if (latestVisit == null || shop == null) return;
        Intent intent = new Intent(this, OrderActivity.class);
        intent.putExtra(OrderActivity.EXTRA_VISIT_ID, latestVisit.id);
        intent.putExtra(OrderActivity.EXTRA_SHOP_ID, shop.id);
        intent.putExtra(OrderActivity.EXTRA_SHOP_NAME, shop.name);
        startActivity(intent);
    }

    @SuppressWarnings("deprecation")
    private static boolean isMock(Location location) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return location.isMock();
        }
        return location.isFromMockProvider();
    }
}
