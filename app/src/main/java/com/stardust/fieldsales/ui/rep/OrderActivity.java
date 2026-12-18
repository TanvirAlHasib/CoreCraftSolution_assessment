package com.stardust.fieldsales.ui.rep;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.stardust.fieldsales.data.local.AppDatabase;
import com.stardust.fieldsales.data.local.Order;
import com.stardust.fieldsales.data.local.OrderItem;
import com.stardust.fieldsales.data.local.Product;
import com.stardust.fieldsales.data.local.SessionManager;
import com.stardust.fieldsales.databinding.ActivityOrderBinding;
import com.stardust.fieldsales.sync.SyncScheduler;
import com.stardust.fieldsales.util.AppExecutors;
import com.stardust.fieldsales.util.MoneyUtil;
import com.stardust.fieldsales.util.UiUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Order-taking screen linked to a {@link com.stardust.fieldsales.data.local.Visit}.
 *
 * <p>Each selected line snapshots {@link Product#priceMinor} as {@link OrderItem#unitPriceMinor}
 * at the moment the rep places the order. The order is saved atomically to Room as {@code PENDING}
 * so the UI returns immediately without waiting for network connectivity.
 */
public class OrderActivity extends AppCompatActivity {

    public static final String EXTRA_VISIT_ID = "extra_visit_id";
    public static final String EXTRA_SHOP_ID = "extra_shop_id";
    public static final String EXTRA_SHOP_NAME = "extra_shop_name";

    private ActivityOrderBinding binding;
    private OrderProductAdapter adapter;
    private AppDatabase db;
    private SessionManager session;

    private String visitId;
    private String shopId;
    private String shopName;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());

        binding = ActivityOrderBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        UiUtil.applySystemBarInsets(binding.orderRoot);

        visitId = getIntent().getStringExtra(EXTRA_VISIT_ID);
        shopId = getIntent().getStringExtra(EXTRA_SHOP_ID);
        shopName = getIntent().getStringExtra(EXTRA_SHOP_NAME);

        if (visitId == null || shopId == null) {
            finish();
            return;
        }

        db = AppDatabase.get(this);
        session = new SessionManager(this);

        binding.tvShopSubtitle.setText(shopName != null ? shopName : shopId);
        binding.btnBack.setOnClickListener(v -> finish());

        adapter = new OrderProductAdapter((distinct, totalUnits, grandTotalMinor) -> {
            binding.tvCartSummary.setText(distinct + " item(s) • " + totalUnits + " unit(s)");
            binding.tvGrandTotal.setText(MoneyUtil.formatBdt(grandTotalMinor));
        });

        binding.rvProducts.setLayoutManager(new LinearLayoutManager(this));
        binding.rvProducts.setAdapter(adapter);

        db.productDao().getAll().observe(this, products -> {
            adapter.submitProducts(products);
            boolean empty = products == null || products.isEmpty();
            binding.tvEmptyProducts.setVisibility(empty ? View.VISIBLE : View.GONE);
            binding.rvProducts.setVisibility(empty ? View.GONE : View.VISIBLE);
        });

        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                adapter.applyFilter(s != null ? s.toString() : "");
            }

            @Override
            public void afterTextChanged(Editable s) { }
        });

        binding.btnSaveOrder.setOnClickListener(v -> saveOrder());
    }

    private void saveOrder() {
        List<Product> selected = adapter.getSelectedProducts();
        if (selected.isEmpty()) {
            Toast.makeText(this, "Select at least 1 product to save an order.", Toast.LENGTH_SHORT).show();
            return;
        }

        String orderId = UUID.randomUUID().toString();
        long now = System.currentTimeMillis();
        long grandTotal = 0L;

        List<OrderItem> items = new ArrayList<>();
        for (Product product : selected) {
            int qty = adapter.getQty(product.id);
            OrderItem item = new OrderItem();
            item.id = UUID.randomUUID().toString();
            item.orderId = orderId;
            item.productId = product.id;
            item.productName = product.name;
            item.unit = product.unit;
            item.quantity = qty;
            // Snapshot current local catalog price at order creation time.
            item.unitPriceMinor = product.priceMinor;
            item.serverUnitPriceMinor = product.priceMinor;
            items.add(item);

            grandTotal += product.priceMinor * qty;
        }

        Order order = new Order();
        order.id = orderId;
        order.visitId = visitId;
        order.shopId = shopId;
        order.shopName = shopName != null ? shopName : "";
        order.repId = session.getUid();
        order.repName = session.getName();
        order.createdAt = now;
        order.totalMinor = grandTotal;
        order.serverTotalMinor = grandTotal;
        order.priceChanged = false;
        order.syncStatus = Order.SYNC_PENDING;

        binding.btnSaveOrder.setEnabled(false);
        AppExecutors.DB.execute(() -> {
            db.orderDao().insertOrderWithItems(order, items);
            SyncScheduler.enqueueSync(this, false);

            AppExecutors.MAIN.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(this, "Order saved locally (PENDING sync).", Toast.LENGTH_SHORT).show();
                finish();
            });
        });
    }
}
