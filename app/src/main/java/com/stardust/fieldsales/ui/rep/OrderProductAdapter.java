package com.stardust.fieldsales.ui.rep;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.stardust.fieldsales.R;
import com.stardust.fieldsales.data.local.Product;
import com.stardust.fieldsales.util.MoneyUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Product catalog adapter with inline quantity steppers and live line-total calculation.
 */
public class OrderProductAdapter extends RecyclerView.Adapter<OrderProductAdapter.Holder> {

    public interface OnCartChangedListener {
        void onCartChanged(int distinctItems, int totalUnits, long grandTotalMinor);
    }

    private final List<Product> allProducts = new ArrayList<>();
    private final List<Product> visibleProducts = new ArrayList<>();
    private final Map<String, Integer> quantities = new HashMap<>();
    private final OnCartChangedListener cartListener;
    private String currentFilter = "";

    public OrderProductAdapter(OnCartChangedListener cartListener) {
        this.cartListener = cartListener;
    }

    public void submitProducts(List<Product> products) {
        allProducts.clear();
        if (products != null) {
            allProducts.addAll(products);
        }
        applyFilter(currentFilter);
    }

    public void applyFilter(String query) {
        currentFilter = query == null ? "" : query.trim().toLowerCase(Locale.US);
        visibleProducts.clear();
        for (Product p : allProducts) {
            if (currentFilter.isEmpty() || p.name.toLowerCase(Locale.US).contains(currentFilter)) {
                visibleProducts.add(p);
            }
        }
        notifyDataSetChanged();
    }

    /**
     * Returns all selected products with quantity > 0 alongside their exact quoted unit price.
     */
    public List<Product> getSelectedProducts() {
        List<Product> selected = new ArrayList<>();
        for (Product p : allProducts) {
            if (getQty(p.id) > 0) {
                selected.add(p);
            }
        }
        return selected;
    }

    public int getQty(String productId) {
        Integer q = quantities.get(productId);
        return q == null ? 0 : q;
    }

    private void setQty(String productId, int newQty) {
        if (newQty <= 0) {
            quantities.remove(productId);
        } else {
            quantities.put(productId, newQty);
        }
        notifyCartChanged();
    }

    private void notifyCartChanged() {
        int distinct = 0;
        int totalUnits = 0;
        long grandTotal = 0L;
        for (Product p : allProducts) {
            int q = getQty(p.id);
            if (q > 0) {
                distinct++;
                totalUnits += q;
                grandTotal += p.priceMinor * q;
            }
        }
        cartListener.onCartChanged(distinct, totalUnits, grandTotal);
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_order_product, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        Product p = visibleProducts.get(position);
        int qty = getQty(p.id);

        h.name.setText(p.name);
        String unitSuffix = (p.unit != null && !p.unit.isEmpty()) ? " / " + p.unit : "";
        h.unitPrice.setText(MoneyUtil.formatBdt(p.priceMinor) + unitSuffix);
        h.qty.setText(String.valueOf(qty));

        if (qty > 0) {
            h.lineTotal.setVisibility(View.VISIBLE);
            h.lineTotal.setText("Line total: " + MoneyUtil.formatBdt(p.priceMinor * qty));
        } else {
            h.lineTotal.setVisibility(View.GONE);
        }

        h.btnMinus.setEnabled(qty > 0);
        h.btnMinus.setOnClickListener(v -> {
            int pos = h.getAdapterPosition();
            if (pos == RecyclerView.NO_POSITION) return;
            int current = getQty(p.id);
            if (current > 0) {
                setQty(p.id, current - 1);
                notifyItemChanged(pos);
            }
        });

        h.btnPlus.setOnClickListener(v -> {
            int pos = h.getAdapterPosition();
            if (pos == RecyclerView.NO_POSITION) return;
            int current = getQty(p.id);
            setQty(p.id, current + 1);
            notifyItemChanged(pos);
        });
    }

    @Override
    public int getItemCount() {
        return visibleProducts.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView name;
        final TextView unitPrice;
        final TextView lineTotal;
        final TextView qty;
        final MaterialButton btnMinus;
        final MaterialButton btnPlus;

        Holder(View v) {
            super(v);
            name = v.findViewById(R.id.tvProductName);
            unitPrice = v.findViewById(R.id.tvUnitPrice);
            lineTotal = v.findViewById(R.id.tvLineTotal);
            qty = v.findViewById(R.id.tvQty);
            btnMinus = v.findViewById(R.id.btnMinus);
            btnPlus = v.findViewById(R.id.btnPlus);
        }
    }
}
