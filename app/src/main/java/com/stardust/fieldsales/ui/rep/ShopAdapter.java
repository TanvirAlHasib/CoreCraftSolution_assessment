package com.stardust.fieldsales.ui.rep;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.stardust.fieldsales.R;
import com.stardust.fieldsales.data.local.ShopWithStatus;
import com.stardust.fieldsales.util.UiUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * RecyclerView adapter displaying the rep's assigned shops with today's visit/order status.
 */
public class ShopAdapter extends RecyclerView.Adapter<ShopAdapter.Holder> {

    public interface OnShopClick {
        void onClick(ShopWithStatus shop);
    }

    private List<ShopWithStatus> items = new ArrayList<>();
    private final OnShopClick listener;

    public ShopAdapter(OnShopClick listener) {
        this.listener = listener;
    }

    public void submit(List<ShopWithStatus> list) {
        items = list == null ? new ArrayList<>() : list;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_shop, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        ShopWithStatus s = items.get(position);
        h.name.setText(s.name);
        h.address.setText(s.address);

        if (s.orderCount > 0) {
            h.status.setText("Order taken");
            UiUtil.styleBadge(h.status, R.color.status_green_bg, R.color.status_green_text);
        } else if (s.visitCount > 0) {
            h.status.setText("Visited");
            UiUtil.styleBadge(h.status, R.color.status_amber_bg, R.color.status_amber_text);
        } else {
            h.status.setText("Not visited");
            UiUtil.styleBadge(h.status, R.color.status_gray_bg, R.color.status_gray_text);
        }

        h.counts.setText(String.format(java.util.Locale.US,
                "Today: %d visit(s) • %d order(s)", s.visitCount, s.orderCount));

        if (s.pendingCount > 0) {
            h.pendingBadge.setVisibility(View.VISIBLE);
            h.pendingBadge.setText(s.pendingCount + " pending");
        } else {
            h.pendingBadge.setVisibility(View.GONE);
        }

        h.itemView.setOnClickListener(v -> listener.onClick(s));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView name;
        final TextView address;
        final TextView status;
        final TextView counts;
        final TextView pendingBadge;

        Holder(View v) {
            super(v);
            name = v.findViewById(R.id.tvShopName);
            address = v.findViewById(R.id.tvShopAddress);
            status = v.findViewById(R.id.tvStatus);
            counts = v.findViewById(R.id.tvCounts);
            pendingBadge = v.findViewById(R.id.tvPendingBadge);
        }
    }
}
