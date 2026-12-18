package com.stardust.fieldsales.ui.manager;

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
import java.util.List;

/**
 * RecyclerView adapter displaying products for the Manager catalog & price editor.
 */
public class ManagerProductAdapter extends RecyclerView.Adapter<ManagerProductAdapter.Holder> {

    public interface OnEditClick {
        void onEdit(Product product);
    }

    private List<Product> items = new ArrayList<>();
    private final OnEditClick listener;

    public ManagerProductAdapter(OnEditClick listener) {
        this.listener = listener;
    }

    public void submit(List<Product> products) {
        items = products == null ? new ArrayList<>() : products;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_manager_product, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        Product p = items.get(position);
        h.name.setText(p.name);
        h.unit.setText(p.unit != null && !p.unit.isEmpty() ? p.unit : "Unit not set");
        h.price.setText(MoneyUtil.formatBdt(p.priceMinor));
        h.btnEdit.setOnClickListener(v -> listener.onEdit(p));
        h.itemView.setOnClickListener(v -> listener.onEdit(p));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView name;
        final TextView unit;
        final TextView price;
        final MaterialButton btnEdit;

        Holder(View v) {
            super(v);
            name = v.findViewById(R.id.tvName);
            unit = v.findViewById(R.id.tvUnit);
            price = v.findViewById(R.id.tvPrice);
            btnEdit = v.findViewById(R.id.btnEdit);
        }
    }
}
