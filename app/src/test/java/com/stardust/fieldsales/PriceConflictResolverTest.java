package com.stardust.fieldsales;

import com.stardust.fieldsales.data.local.Order;
import com.stardust.fieldsales.data.local.OrderItem;
import com.stardust.fieldsales.data.remote.PriceConflictResolver;
import com.stardust.fieldsales.data.remote.PriceConflictResolver.ResolutionResult;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for {@link PriceConflictResolver}, verifying that rep-quoted prices are always
 * preserved and server price mismatches flag {@code PRICE_CHANGED} with both prices stored.
 */
public class PriceConflictResolverTest {

    @Test
    public void resolve_whenAllPricesMatch_marksPriceChangedFalse() {
        Order order = new Order();
        OrderItem item1 = item("p1", 2, 15000); // 2 * ৳150.00
        OrderItem item2 = item("p2", 1, 8500);  // 1 * ৳85.00

        Map<String, Long> serverPrices = new HashMap<>();
        serverPrices.put("p1", 15000L);
        serverPrices.put("p2", 8500L);

        ResolutionResult result = PriceConflictResolver.resolve(
                order, Arrays.asList(item1, item2), serverPrices);

        assertFalse(result.priceChanged);
        assertFalse(order.priceChanged);
        assertEquals(38500L, result.quotedTotalMinor);
        assertEquals(38500L, result.serverTotalMinor);
        assertEquals(15000L, item1.serverUnitPriceMinor);
        assertEquals(8500L, item2.serverUnitPriceMinor);
    }

    @Test
    public void resolve_whenServerPriceChanged_keepsQuotedPriceAndFlagsConflict() {
        Order order = new Order();
        OrderItem item1 = item("p1", 3, 10000); // Quoted ৳100.00 each -> ৳300.00
        OrderItem item2 = item("p2", 2, 5000);  // Quoted ৳50.00 each -> ৳100.00

        Map<String, Long> serverPrices = new HashMap<>();
        serverPrices.put("p1", 12000L); // Server rose to ৳120.00
        serverPrices.put("p2", 5000L);  // Unchanged

        ResolutionResult result = PriceConflictResolver.resolve(
                order, Arrays.asList(item1, item2), serverPrices);

        assertTrue(result.priceChanged);
        assertTrue(order.priceChanged);

        // Rep's quoted prices must remain intact.
        assertEquals(10000L, item1.unitPriceMinor);
        assertEquals(40000L, order.totalMinor);
        assertEquals(40000L, result.quotedTotalMinor);

        // Server prices must also be recorded for Manager comparison.
        assertEquals(12000L, item1.serverUnitPriceMinor);
        assertEquals(5000L, item2.serverUnitPriceMinor);
        assertEquals(46000L, order.serverTotalMinor);
        assertEquals(46000L, result.serverTotalMinor);
    }

    @Test
    public void resolve_whenProductMissingFromServer_fallsBackToQuotedPrice() {
        Order order = new Order();
        OrderItem item = item("deleted_sku", 2, 7500);

        ResolutionResult result = PriceConflictResolver.resolve(
                order, Collections.singletonList(item), Collections.emptyMap());

        assertFalse(result.priceChanged);
        assertEquals(15000L, result.quotedTotalMinor);
        assertEquals(15000L, result.serverTotalMinor);
        assertEquals(7500L, item.serverUnitPriceMinor);
    }

    private static OrderItem item(String productId, int qty, long unitPriceMinor) {
        OrderItem item = new OrderItem();
        item.id = "item-" + productId;
        item.productId = productId;
        item.productName = "Product " + productId;
        item.quantity = qty;
        item.unitPriceMinor = unitPriceMinor;
        item.serverUnitPriceMinor = unitPriceMinor;
        return item;
    }
}
