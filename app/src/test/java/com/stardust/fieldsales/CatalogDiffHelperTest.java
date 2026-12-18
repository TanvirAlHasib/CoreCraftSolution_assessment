package com.stardust.fieldsales;

import com.stardust.fieldsales.data.local.Product;
import com.stardust.fieldsales.data.remote.CatalogDiffHelper;
import com.stardust.fieldsales.data.remote.CatalogDiffHelper.DiffSummary;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for {@link CatalogDiffHelper} covering price edits, product additions,
 * removals, and initial empty-cache bootstrap.
 */
public class CatalogDiffHelperTest {

    @Test
    public void diff_whenOldCatalogIsEmpty_reportsNoChanges() {
        DiffSummary summary = CatalogDiffHelper.diff(
                Collections.emptyList(),
                Collections.singletonList(product("p1", "Rice", "5 kg", 38000))
        );
        assertFalse(summary.hasChanges());
    }

    @Test
    public void diff_whenCatalogUnchanged_reportsNoChanges() {
        Product p1 = product("p1", "Rice", "5 kg", 38000);
        Product p2 = product("p2", "Oil", "2 L", 34500);

        DiffSummary summary = CatalogDiffHelper.diff(
                Arrays.asList(p1, p2),
                Arrays.asList(
                        product("p1", "Rice", "5 kg", 38000),
                        product("p2", "Oil", "2 L", 34500)
                )
        );
        assertFalse(summary.hasChanges());
    }

    @Test
    public void diff_detectsAddedRemovedAndRepricedProducts() {
        Product oldRice = product("p1", "Miniket Rice", "5 kg", 38000);
        Product oldSalt = product("p2", "Salt", "1 kg", 4200);

        Product newRice = product("p1", "Miniket Rice", "5 kg", 40000); // price changed
        Product newTea = product("p3", "Mirzapore Tea", "400 g", 21000); // added

        DiffSummary summary = CatalogDiffHelper.diff(
                Arrays.asList(oldRice, oldSalt),
                Arrays.asList(newRice, newTea)
        );

        assertTrue(summary.hasChanges());
        assertEquals(1, summary.addedCount);
        assertEquals(1, summary.priceChangedCount);
        assertEquals(1, summary.removedCount);
        assertTrue(summary.message.contains("Miniket Rice"));
        assertTrue(summary.message.contains("৳380.00 → ৳400.00"));
        assertTrue(summary.message.contains("Mirzapore Tea"));
    }

    private static Product product(String id, String name, String unit, long priceMinor) {
        Product p = new Product();
        p.id = id;
        p.name = name;
        p.unit = unit;
        p.priceMinor = priceMinor;
        return p;
    }
}
