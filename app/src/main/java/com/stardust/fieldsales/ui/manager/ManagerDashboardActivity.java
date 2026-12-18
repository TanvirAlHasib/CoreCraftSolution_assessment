package com.stardust.fieldsales.ui.manager;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.firebase.auth.FirebaseAuth;
import com.stardust.fieldsales.data.local.SessionManager;
import com.stardust.fieldsales.data.remote.FirebaseRepository;
import com.stardust.fieldsales.data.remote.ManagerModels.RepActivitySummary;
import com.stardust.fieldsales.databinding.ActivityManagerDashboardBinding;
import com.stardust.fieldsales.ui.login.LoginActivity;
import com.stardust.fieldsales.util.MoneyUtil;
import com.stardust.fieldsales.util.UiUtil;

import java.util.List;

/**
 * Manager Dashboard showing today's synced activity per rep (visits, orders, total order value).
 *
 * <p>Reads strictly from Firebase {@code Source.SERVER} so offline rep activity only appears
 * once the rep's device reconnects and completes background sync.
 */
public class ManagerDashboardActivity extends AppCompatActivity {

    private ActivityManagerDashboardBinding binding;
    private SessionManager session;
    private RepSummaryAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());

        binding = ActivityManagerDashboardBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        UiUtil.applySystemBarInsets(binding.managerDashboardRoot);

        session = new SessionManager(this);
        binding.tvHeaderSubtitle.setText("Logged in as " + session.getName() + " • Synced today");

        adapter = new RepSummaryAdapter(summary -> {
            Intent intent = new Intent(this, RepDetailActivity.class);
            intent.putExtra(RepDetailActivity.EXTRA_REP_ID, summary.repId);
            intent.putExtra(RepDetailActivity.EXTRA_REP_NAME, summary.repName);
            startActivity(intent);
        });

        binding.rvReps.setLayoutManager(new LinearLayoutManager(this));
        binding.rvReps.setAdapter(adapter);

        binding.swipeRefresh.setOnRefreshListener(this::loadDashboard);
        binding.btnCatalog.setOnClickListener(v ->
                startActivity(new Intent(this, ManagerCatalogActivity.class)));
        binding.btnRefresh.setOnClickListener(v -> loadDashboard());
        binding.btnLogout.setOnClickListener(v -> logout());

        loadDashboard();
    }

    private void loadDashboard() {
        binding.swipeRefresh.setRefreshing(true);
        binding.tvErrorBanner.setVisibility(View.GONE);

        FirebaseRepository.fetchManagerDashboardToday(this,
                new FirebaseRepository.Callback<List<RepActivitySummary>>() {
                    @Override
                    public void onSuccess(List<RepActivitySummary> result) {
                        if (isFinishing() || isDestroyed()) return;
                        binding.swipeRefresh.setRefreshing(false);
                        adapter.submit(result);

                        int totalVisits = 0;
                        int totalOrders = 0;
                        long totalValue = 0L;
                        for (RepActivitySummary s : result) {
                            totalVisits += s.visitCount;
                            totalOrders += s.orderCount;
                            totalValue += s.totalOrderValueMinor;
                        }
                        binding.tvTotalVisits.setText(String.valueOf(totalVisits));
                        binding.tvTotalOrders.setText(String.valueOf(totalOrders));
                        binding.tvTotalValue.setText(MoneyUtil.formatBdt(totalValue));

                        boolean empty = result.isEmpty();
                        binding.tvEmptyReps.setVisibility(empty ? View.VISIBLE : View.GONE);
                        binding.rvReps.setVisibility(empty ? View.GONE : View.VISIBLE);
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) return;
                        binding.swipeRefresh.setRefreshing(false);
                        binding.tvErrorBanner.setText(
                                "Cannot reach Firebase (manager dashboard requires internet): " + message);
                        binding.tvErrorBanner.setVisibility(View.VISIBLE);
                    }
                });
    }

    private void logout() {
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
