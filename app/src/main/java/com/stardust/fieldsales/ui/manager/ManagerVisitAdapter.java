package com.stardust.fieldsales.ui.manager;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.stardust.fieldsales.R;
import com.stardust.fieldsales.data.remote.ManagerModels.RemoteOrder;
import com.stardust.fieldsales.data.remote.ManagerModels.RemoteVisit;
import com.stardust.fieldsales.util.DateUtil;
import com.stardust.fieldsales.util.DistanceUtil;
import com.stardust.fieldsales.util.MoneyUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Displays each synced visit for a rep, including shop name, check-in time, distance,
 * proof photo thumbnail, {@code OUT_OF_RANGE} / {@code PRICE_CHANGED} flags, and clickable orders.
 */
public class ManagerVisitAdapter extends RecyclerView.Adapter<ManagerVisitAdapter.Holder> {

    public interface Listener {
        void onOrderClick(RemoteOrder order);
        void onPhotoClick(String photoUrl, String shopName);
    }

    private List<RemoteVisit> visits = new ArrayList<>();
    private final Listener listener;

    public ManagerVisitAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submit(List<RemoteVisit> list) {
        visits = list == null ? new ArrayList<>() : list;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_manager_visit, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        RemoteVisit visit = visits.get(position);
        Context ctx = h.itemView.getContext();

        h.shopName.setText(visit.shopName.isEmpty() ? visit.shopId : visit.shopName);
        h.timeDistance.setText(String.format(Locale.US,
                "%s  •  %s away",
                DateUtil.formatTime(visit.deviceTime),
                DistanceUtil.formatDistance(visit.distanceMeters)));

        if (visit.photoUrl != null && !visit.photoUrl.isEmpty()) {
            h.photo.setVisibility(View.VISIBLE);
            Glide.with(ctx)
                    .load(visit.photoUrl)
                    .centerCrop()
                    .into(h.photo);
            h.photo.setOnClickListener(v -> listener.onPhotoClick(visit.photoUrl, visit.shopName));
        } else {
            h.photo.setVisibility(View.GONE);
            h.photo.setOnClickListener(null);
        }

        boolean showOutOfRange = visit.outOfRange;
        boolean showPriceChanged = visit.hasPriceChangedOrder();
        h.rowFlags.setVisibility((showOutOfRange || showPriceChanged) ? View.VISIBLE : View.GONE);
        h.flagOutOfRange.setVisibility(showOutOfRange ? View.VISIBLE : View.GONE);
        h.flagPriceChanged.setVisibility(showPriceChanged ? View.VISIBLE : View.GONE);

        if (showOutOfRange && visit.outOfRangeReason != null && !visit.outOfRangeReason.isEmpty()) {
            h.outOfRangeReason.setVisibility(View.VISIBLE);
            h.outOfRangeReason.setText("Reason: " + visit.outOfRangeReason);
        } else {
            h.outOfRangeReason.setVisibility(View.GONE);
        }

        // Render clickable order rows inside this visit card.
        h.ordersContainer.removeAllViews();
        if (visit.orders.isEmpty()) {
            TextView noOrder = new TextView(ctx);
            noOrder.setText("No order placed during this visit");
            noOrder.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary));
            noOrder.setTextSize(12f);
            h.ordersContainer.addView(noOrder);
        } else {
            for (RemoteOrder order : visit.orders) {
                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setBackgroundResource(R.drawable.bg_badge);
                row.setBackgroundTintList(ContextCompat.getColorStateList(ctx, R.color.brand_surface));
                int pad = dp(ctx, 10);
                row.setPadding(pad, pad, pad, pad);

                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );
                lp.topMargin = dp(ctx, 6);
                row.setLayoutParams(lp);

                TextView line1 = new TextView(ctx);
                line1.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary));
                line1.setTextSize(13f);
                line1.setTypeface(null, android.graphics.Typeface.BOLD);
                String priceTag = order.priceChanged ? "  [PRICE_CHANGED]" : "";
                line1.setText(String.format(Locale.US,
                        "Order (%d items) — %s%s",
                        order.items.size(),
                        MoneyUtil.formatBdt(order.totalMinor),
                        priceTag));

                TextView line2 = new TextView(ctx);
                line2.setTextColor(ContextCompat.getColor(ctx,
                        order.priceChanged ? R.color.status_amber_text : R.color.text_secondary));
                line2.setTextSize(12f);
                if (order.priceChanged) {
                    line2.setText(String.format(Locale.US,
                            "Quoted %s vs Current %s • Tap to inspect items →",
                            MoneyUtil.formatBdt(order.totalMinor),
                            MoneyUtil.formatBdt(order.serverTotalMinor)));
                } else {
                    line2.setText(DateUtil.formatTime(order.createdAt) + " • Tap to inspect items →");
                }

                row.addView(line1);
                row.addView(line2);
                row.setOnClickListener(v -> listener.onOrderClick(order));
                h.ordersContainer.addView(row);
            }
        }
    }

    @Override
    public int getItemCount() {
        return visits.size();
    }

    private static int dp(Context ctx, int dp) {
        return Math.round(dp * ctx.getResources().getDisplayMetrics().density);
    }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView shopName;
        final TextView timeDistance;
        final ImageView photo;
        final View rowFlags;
        final TextView flagOutOfRange;
        final TextView flagPriceChanged;
        final TextView outOfRangeReason;
        final LinearLayout ordersContainer;

        Holder(View v) {
            super(v);
            shopName = v.findViewById(R.id.tvShopName);
            timeDistance = v.findViewById(R.id.tvVisitTimeDistance);
            photo = v.findViewById(R.id.ivVisitPhoto);
            rowFlags = v.findViewById(R.id.rowVisitFlags);
            flagOutOfRange = v.findViewById(R.id.tvFlagOutOfRange);
            flagPriceChanged = v.findViewById(R.id.tvFlagPriceChanged);
            outOfRangeReason = v.findViewById(R.id.tvOutOfRangeReason);
            ordersContainer = v.findViewById(R.id.ordersContainer);
        }
    }
}
