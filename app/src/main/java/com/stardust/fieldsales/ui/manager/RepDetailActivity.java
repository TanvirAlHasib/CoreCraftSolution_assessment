package com.stardust.fieldsales.ui.manager;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.bumptech.glide.Glide;
import com.stardust.fieldsales.R;
import com.stardust.fieldsales.data.remote.FirebaseRepository;
import com.stardust.fieldsales.data.remote.ManagerModels.RemoteOrder;
import com.stardust.fieldsales.data.remote.ManagerModels.RemoteVisit;
import com.stardust.fieldsales.databinding.ActivityRepDetailBinding;
import com.stardust.fieldsales.util.UiUtil;

import java.util.List;

/**
 * Manager drill-down screen displaying today's synced visits and orders for a selected rep.
 */
public class RepDetailActivity extends AppCompatActivity {

    public static final String EXTRA_REP_ID = "extra_rep_id";
    public static final String EXTRA_REP_NAME = "extra_rep_name";

    private ActivityRepDetailBinding binding;
    private ManagerVisitAdapter adapter;
    private String repId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());

        binding = ActivityRepDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        UiUtil.applySystemBarInsets(binding.repDetailRoot);

        repId = getIntent().getStringExtra(EXTRA_REP_ID);
        String repName = getIntent().getStringExtra(EXTRA_REP_NAME);
        if (repId == null || repId.isEmpty()) {
            finish();
            return;
        }

        binding.tvRepName.setText(repName != null && !repName.isEmpty() ? repName : repId);
        binding.btnBack.setOnClickListener(v -> finish());

        adapter = new ManagerVisitAdapter(new ManagerVisitAdapter.Listener() {
            @Override
            public void onOrderClick(RemoteOrder order) {
                OrderItemsBottomSheet.newInstance(order)
                        .show(getSupportFragmentManager(), "order_items");
            }

            @Override
            public void onPhotoClick(String photoUrl, String shopName) {
                showFullPhotoDialog(photoUrl, shopName);
            }
        });

        binding.rvVisits.setLayoutManager(new LinearLayoutManager(this));
        binding.rvVisits.setAdapter(adapter);
        binding.swipeRefresh.setOnRefreshListener(this::loadRepActivity);

        loadRepActivity();
    }

    private void loadRepActivity() {
        binding.swipeRefresh.setRefreshing(true);
        binding.tvErrorBanner.setVisibility(View.GONE);

        FirebaseRepository.fetchRepTodayActivity(this, repId,
                new FirebaseRepository.Callback<List<RemoteVisit>>() {
                    @Override
                    public void onSuccess(List<RemoteVisit> visits) {
                        if (isFinishing() || isDestroyed()) return;
                        binding.swipeRefresh.setRefreshing(false);
                        adapter.submit(visits);

                        int orderCount = 0;
                        for (RemoteVisit v : visits) {
                            orderCount += v.orders.size();
                        }
                        binding.tvRepSummary.setText(visits.size() + " visit(s) • " + orderCount + " order(s) synced today");

                        boolean empty = visits.isEmpty();
                        binding.tvEmptyVisits.setVisibility(empty ? View.VISIBLE : View.GONE);
                        binding.rvVisits.setVisibility(empty ? View.GONE : View.VISIBLE);
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) return;
                        binding.swipeRefresh.setRefreshing(false);
                        binding.tvErrorBanner.setText("Error loading rep details: " + message);
                        binding.tvErrorBanner.setVisibility(View.VISIBLE);
                    }
                });
    }

    private void showFullPhotoDialog(String photoUrl, String shopName) {
        View content = LayoutInflater.from(this).inflate(R.layout.dialog_photo_preview, null);
        ImageView iv = content.findViewById(R.id.ivFullPhoto);
        Glide.with(this).load(photoUrl).into(iv);

        new AlertDialog.Builder(this)
                .setTitle(shopName != null && !shopName.isEmpty() ? shopName : "Visit Proof Photo")
                .setView(content)
                .setPositiveButton("Close", null)
                .show();
    }
}
