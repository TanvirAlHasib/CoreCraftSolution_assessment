package com.stardust.fieldsales.ui.manager;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.stardust.fieldsales.R;
import com.stardust.fieldsales.data.remote.ManagerModels.RepActivitySummary;
import com.stardust.fieldsales.util.MoneyUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Adapter rendering today's synced activity summary per field sales representative.
 */
public class RepSummaryAdapter extends RecyclerView.Adapter<RepSummaryAdapter.Holder> {

    public interface OnRepClick {
        void onClick(RepActivitySummary summary);
    }

    private List<RepActivitySummary> items = new ArrayList<>();
    private final OnRepClick listener;

    public RepSummaryAdapter(OnRepClick listener) {
        this.listener = listener;
    }

    public void submit(List<RepActivitySummary> list) {
        items = list == null ? new ArrayList<>() : list;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_rep_summary, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        RepActivitySummary item = items.get(position);
        h.repName.setText(item.repName);
        h.orderValue.setText(MoneyUtil.formatBdt(item.totalOrderValueMinor));
        h.metrics.setText(String.format(Locale.US,
                "%d visit(s)  •  %d order(s)", item.visitCount, item.orderCount));

        boolean hasOutOfRange = item.outOfRangeCount > 0;
        boolean hasPriceChanged = item.priceChangedCount > 0;
        h.rowFlags.setVisibility((hasOutOfRange || hasPriceChanged) ? View.VISIBLE : View.GONE);

        if (hasOutOfRange) {
            h.outOfRangeFlag.setVisibility(View.VISIBLE);
            h.outOfRangeFlag.setText(item.outOfRangeCount + " OUT_OF_RANGE");
        } else {
            h.outOfRangeFlag.setVisibility(View.GONE);
        }

        if (hasPriceChanged) {
            h.priceChangedFlag.setVisibility(View.VISIBLE);
            h.priceChangedFlag.setText(item.priceChangedCount + " PRICE_CHANGED");
        } else {
            h.priceChangedFlag.setVisibility(View.GONE);
        }

        h.itemView.setOnClickListener(v -> listener.onClick(item));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView repName;
        final TextView orderValue;
        final TextView metrics;
        final View rowFlags;
        final TextView outOfRangeFlag;
        final TextView priceChangedFlag;

        Holder(View v) {
            super(v);
            repName = v.findViewById(R.id.tvRepName);
            orderValue = v.findViewById(R.id.tvOrderValue);
            metrics = v.findViewById(R.id.tvRepMetrics);
            rowFlags = v.findViewById(R.id.rowFlags);
            outOfRangeFlag = v.findViewById(R.id.tvOutOfRangeFlag);
            priceChangedFlag = v.findViewById(R.id.tvPriceChangedFlag);
        }
    }
}
