package com.stardust.fieldsales.ui.rep;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;

import com.google.firebase.auth.FirebaseAuth;
import com.stardust.fieldsales.R;
import com.stardust.fieldsales.data.local.SessionManager;
import com.stardust.fieldsales.data.remote.FirebaseRepository;
import com.stardust.fieldsales.databinding.ActivityRepHomeBinding;
import com.stardust.fieldsales.sync.SyncScheduler;
import com.stardust.fieldsales.ui.login.LoginActivity;
import com.stardust.fieldsales.util.UiUtil;

import java.util.List;

/**
 * Rep Home screen showing today's assigned shops with live local status ("Not visited",
 * "Visited", "Order taken") and a sync status banner with a manual "Sync now" trigger.
 */
public class RepHomeActivity extends AppCompatActivity {

    private ActivityRepHomeBinding binding;
    private SessionManager session;
    private int latestPendingCount = 0;

    private final ActivityResultLauncher<String> notificationPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> { });

    private final SharedPreferences.OnSharedPreferenceChangeListener prefsListener =
            (prefs, key) -> runOnUiThread(this::renderCatalogUpdateNotice);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());

        binding = ActivityRepHomeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        UiUtil.applySystemBarInsets(binding.repHomeRoot);

        session = new SessionManager(this);
        binding.tvWelcome.setText("Hi, " + session.getName());
        binding.tvRepSubtitle.setText("Today's assigned shops • " + session.getEmail());

        ShopAdapter adapter = new ShopAdapter(shop -> {
            Intent intent = new Intent(this, CheckInActivity.class);
            intent.putExtra(CheckInActivity.EXTRA_SHOP_ID, shop.id);
            startActivity(intent);
        });
        binding.rvShops.setLayoutManager(new LinearLayoutManager(this));
        binding.rvShops.setAdapter(adapter);

        ShopListViewModel vm = new ViewModelProvider(this).get(ShopListViewModel.class);
        vm.shops.observe(this, list -> {
            adapter.submit(list);
            boolean empty = list == null || list.isEmpty();
            binding.tvEmptyShops.setVisibility(empty ? View.VISIBLE : View.GONE);
            binding.rvShops.setVisibility(empty ? View.GONE : View.VISIBLE);
        });

        vm.pendingCount.observe(this, count -> {
            latestPendingCount = count == null ? 0 : count;
            renderSyncBanner(latestPendingCount, false);
        });

        vm.latestSyncError.observe(this, error -> {
            if (error != null && !error.isEmpty()) {
                binding.tvSyncError.setText("Last sync error: " + error);
                binding.tvSyncError.setVisibility(View.VISIBLE);
            } else {
                binding.tvSyncError.setVisibility(View.GONE);
            }
        });

        // Reflect active WorkManager execution in the sync banner when running.
        WorkManager.getInstance(this)
                .getWorkInfosForUniqueWorkLiveData("field_sales_immediate_sync")
                .observe(this, infos -> {
                    boolean running = isRunning(infos);
                    renderSyncBanner(latestPendingCount, running);
                });

        binding.btnSyncNow.setOnClickListener(v -> {
            SyncScheduler.enqueueSync(this, true);
            Toast.makeText(this,
                    latestPendingCount > 0
                            ? "Sync scheduled (runs automatically when online)"
                            : "Checking for updates...",
                    Toast.LENGTH_SHORT).show();
        });

        binding.btnRefreshCatalog.setOnClickListener(v -> {
            binding.btnRefreshCatalog.setEnabled(false);
            FirebaseRepository.refreshRepCatalog(this, session.getUid(),
                    new FirebaseRepository.Callback<Void>() {
                        @Override
                        public void onSuccess(Void result) {
                            if (isFinishing() || isDestroyed()) return;
                            binding.btnRefreshCatalog.setEnabled(true);
                            Toast.makeText(RepHomeActivity.this,
                                    "Shops & prices refreshed", Toast.LENGTH_SHORT).show();
                        }

                        @Override
                        public void onError(String message) {
                            if (isFinishing() || isDestroyed()) return;
                            binding.btnRefreshCatalog.setEnabled(true);
                            Toast.makeText(RepHomeActivity.this,
                                    "Offline or unavailable: " + message, Toast.LENGTH_SHORT).show();
                        }
                    });
        });

        binding.btnDismissCatalogNotice.setOnClickListener(v -> {
            session.clearCatalogUpdateNotice();
            renderCatalogUpdateNotice();
        });

        binding.btnLogout.setOnClickListener(v -> confirmLogout());

        requestNotificationPermissionIfNeeded();
        renderCatalogUpdateNotice();
    }

    @Override
    protected void onStart() {
        super.onStart();
        session.getPrefs().registerOnSharedPreferenceChangeListener(prefsListener);
        renderCatalogUpdateNotice();
    }

    @Override
    protected void onStop() {
        super.onStop();
        session.getPrefs().unregisterOnSharedPreferenceChangeListener(prefsListener);
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    private void renderCatalogUpdateNotice() {
        String notice = session.getCatalogUpdateNotice();
        if (notice != null && !notice.isEmpty()) {
            binding.tvCatalogUpdateNotice.setText("Catalog & prices updated: " + notice);
            binding.catalogUpdateBanner.setVisibility(View.VISIBLE);
        } else {
            binding.catalogUpdateBanner.setVisibility(View.GONE);
        }
    }

    private void renderSyncBanner(int pending, boolean isSyncingNow) {
        if (isSyncingNow && pending > 0) {
            binding.syncBanner.setBackgroundColor(ContextCompat.getColor(this, R.color.status_amber_bg));
            binding.tvSyncBanner.setTextColor(ContextCompat.getColor(this, R.color.status_amber_text));
            binding.tvSyncBanner.setText("Syncing " + pending + " item(s)...");
        } else if (pending > 0) {
            binding.syncBanner.setBackgroundColor(ContextCompat.getColor(this, R.color.status_amber_bg));
            binding.tvSyncBanner.setTextColor(ContextCompat.getColor(this, R.color.status_amber_text));
            binding.tvSyncBanner.setText(pending == 1
                    ? "1 item waiting to sync"
                    : pending + " items waiting to sync");
        } else {
            binding.syncBanner.setBackgroundColor(ContextCompat.getColor(this, R.color.status_green_bg));
            binding.tvSyncBanner.setTextColor(ContextCompat.getColor(this, R.color.status_green_text));
            binding.tvSyncBanner.setText("All synced");
        }
    }

    private boolean isRunning(List<WorkInfo> infos) {
        if (infos == null) return false;
        for (WorkInfo info : infos) {
            if (info.getState() == WorkInfo.State.RUNNING) {
                return true;
            }
        }
        return false;
    }

    private void confirmLogout() {
        if (latestPendingCount > 0) {
            new AlertDialog.Builder(this)
                    .setTitle("Unsynced work pending")
                    .setMessage("You have " + latestPendingCount + " item(s) waiting to sync. " +
                            "They stay saved on this device, but won't reach the manager until you sign back in online. Log out anyway?")
                    .setPositiveButton("Log out", (d, w) -> performLogout())
                    .setNegativeButton("Stay", null)
                    .show();
        } else {
            performLogout();
        }
    }

    private void performLogout() {
        SyncScheduler.cancelAll(this);
        if (FirebaseRepository.isFirebaseConfigured(this)) {
            FirebaseAuth.getInstance().signOut();
        }
        session.clear();
        Intent intent = new Intent(this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
