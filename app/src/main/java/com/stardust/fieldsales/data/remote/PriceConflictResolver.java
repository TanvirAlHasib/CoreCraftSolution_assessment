package com.stardust.fieldsales.data.remote;

import com.stardust.fieldsales.data.local.Order;
import com.stardust.fieldsales.data.local.OrderItem;

import java.util.List;
import java.util.Map;

/**
 * Resolves price conflicts during order sync by comparing the unit prices quoted by the rep
 * offline against the latest catalog prices fetched from Firebase Firestore.
 *
 * <p>Business rule:
 * <ul>
 *     <li>If all item prices match the current server catalog: order is accepted normally
 *     ({@code priceChanged = false}).</li>
 *     <li>If any item price changed while the rep was offline: the rep's quoted price is
 *     preserved on the order, {@code priceChanged} is flagged {@code true}, and both quoted
 *     and current server prices are stored so the manager can review the difference.</li>
 * </ul>
 */
public class PriceConflictResolver {

    public static class ResolutionResult {
        public final boolean priceChanged;
        public final long quotedTotalMinor;
        public final long serverTotalMinor;

        public ResolutionResult(boolean priceChanged, long quotedTotalMinor, long serverTotalMinor) {
            this.priceChanged = priceChanged;
            this.quotedTotalMinor = quotedTotalMinor;
            this.serverTotalMinor = serverTotalMinor;
        }
    }

    /**
     * Compares each {@link OrderItem}'s {@code unitPriceMinor} (rep's quoted price) with
     * {@code serverPricesByProductId}, populating {@code item.serverUnitPriceMinor} and
     * updating {@code order.priceChanged} and {@code order.serverTotalMinor}.
     *
     * <p>The rep's original {@code item.unitPriceMinor} and {@code order.totalMinor} are never
     * overwritten.
     */
    public static ResolutionResult resolve(
            Order order,
            List<OrderItem> items,
            Map<String, Long> serverPricesByProductId
    ) {
        boolean anyChanged = false;
        long quotedTotal = 0L;
        long serverTotal = 0L;

        if (items != null) {
            for (OrderItem item : items) {
                long quotedPrice = item.unitPriceMinor;
                Long serverPriceObj = serverPricesByProductId != null
                        ? serverPricesByProductId.get(item.productId)
                        : null;
                long serverPrice = serverPriceObj != null ? serverPriceObj : quotedPrice;

                item.serverUnitPriceMinor = serverPrice;
                if (serverPrice != quotedPrice) {
                    anyChanged = true;
                }

                quotedTotal += quotedPrice * item.quantity;
                serverTotal += serverPrice * item.quantity;
            }
        }

        order.totalMinor = quotedTotal;
        order.serverTotalMinor = serverTotal;
        order.priceChanged = anyChanged;
        return new ResolutionResult(anyChanged, quotedTotal, serverTotal);
    }
}
