package com.stardust.fieldsales.ui.manager;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.stardust.fieldsales.R;
import com.stardust.fieldsales.data.remote.ManagerModels.RemoteOrder;
import com.stardust.fieldsales.data.remote.ManagerModels.RemoteOrderItem;
import com.stardust.fieldsales.util.DateUtil;
import com.stardust.fieldsales.util.MoneyUtil;

import java.util.Locale;

/**
 * Bottom sheet displaying every line item of a synced order, highlighting any
 * {@code PRICE_CHANGED} discrepancy between the rep's quoted price and current catalog price.
 */
public class OrderItemsBottomSheet extends BottomSheetDialogFragment {

    private static final String ARG_ORDER = "arg_order";

    public static OrderItemsBottomSheet newInstance(RemoteOrder order) {
        OrderItemsBottomSheet sheet = new OrderItemsBottomSheet();
        Bundle args = new Bundle();
        args.putSerializable(ARG_ORDER, order);
        sheet.setArguments(args);
        return sheet;
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        return inflater.inflate(R.layout.bottom_sheet_order_items, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        RemoteOrder order = getArguments() != null
                ? (RemoteOrder) getArguments().getSerializable(ARG_ORDER)
                : null;
        if (order == null) {
            dismiss();
            return;
        }

        TextView tvTitle = view.findViewById(R.id.tvOrderTitle);
        TextView tvSubtitle = view.findViewById(R.id.tvOrderSubtitle);
        TextView tvBanner = view.findViewById(R.id.tvPriceConflictBanner);
        LinearLayout itemsContainer = view.findViewById(R.id.itemsContainer);
        TextView tvQuotedTotal = view.findViewById(R.id.tvQuotedGrandTotal);
        TextView tvServerTotal = view.findViewById(R.id.tvServerGrandTotal);

        tvTitle.setText(order.shopName.isEmpty() ? "Order Items" : order.shopName);
        tvSubtitle.setText(String.format(Locale.US,
                "Placed %s • %d item(s)", DateUtil.formatDateTime(order.createdAt), order.items.size()));

        if (order.priceChanged) {
            tvBanner.setVisibility(View.VISIBLE);
            tvBanner.setText("PRICE_CHANGED: Catalog prices changed before sync. " +
                    "Rep's quoted prices are kept, with current server prices shown below.");
            tvServerTotal.setVisibility(View.VISIBLE);
            tvServerTotal.setText("Current Catalog Total: " + MoneyUtil.formatBdt(order.serverTotalMinor));
        } else {
            tvBanner.setVisibility(View.GONE);
            tvServerTotal.setVisibility(View.GONE);
        }

        tvQuotedTotal.setText(MoneyUtil.formatBdt(order.totalMinor));

        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (RemoteOrderItem item : order.items) {
            View row = inflater.inflate(R.layout.item_manager_order_line, itemsContainer, false);
            TextView tvNameQty = row.findViewById(R.id.tvItemNameQty);
            TextView tvLineTotal = row.findViewById(R.id.tvItemLineTotal);
            TextView tvDetail = row.findViewById(R.id.tvItemPriceDetail);

            tvNameQty.setText(item.productName + " × " + item.quantity);
            tvLineTotal.setText(MoneyUtil.formatBdt(item.unitPriceMinor * item.quantity));

            if (item.serverUnitPriceMinor != item.unitPriceMinor) {
                tvDetail.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_amber_text));
                tvDetail.setText(String.format(Locale.US,
                        "Quoted: %s  vs  Current Server: %s (diff %s/unit)",
                        MoneyUtil.formatBdt(item.unitPriceMinor),
                        MoneyUtil.formatBdt(item.serverUnitPriceMinor),
                        MoneyUtil.formatBdt(item.serverUnitPriceMinor - item.unitPriceMinor)));
            } else {
                tvDetail.setText("Unit price: " + MoneyUtil.formatBdt(item.unitPriceMinor));
            }
            itemsContainer.addView(row);
        }
    }
}
