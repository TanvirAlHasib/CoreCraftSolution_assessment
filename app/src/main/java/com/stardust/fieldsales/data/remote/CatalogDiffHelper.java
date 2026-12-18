package com.stardust.fieldsales.data.remote;

import com.stardust.fieldsales.data.local.Product;
import com.stardust.fieldsales.util.MoneyUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Compares the rep's locally cached product catalog against the latest catalog fetched from
 * Firestore so the rep can be notified whenever the manager adds/removes products or updates prices.
 */
public class CatalogDiffHelper {

    public static class DiffSummary {
        public final int addedCount;
        public final int priceChangedCount;
        public final int detailsChangedCount;
        public final int removedCount;
        public final String message;

        public DiffSummary(
                int addedCount,
                int priceChangedCount,
                int detailsChangedCount,
                int removedCount,
                String message
        ) {
            this.addedCount = addedCount;
            this.priceChangedCount = priceChangedCount;
            this.detailsChangedCount = detailsChangedCount;
            this.removedCount = removedCount;
            this.message = message;
        }

        public boolean hasChanges() {
            return addedCount > 0 || priceChangedCount > 0
                    || detailsChangedCount > 0 || removedCount > 0;
        }
    }

    /**
     * Computes a human-readable summary of differences between {@code oldCatalog} and
     * {@code newCatalog}. Returns a summary with {@link DiffSummary#hasChanges()} == false
     * if {@code oldCatalog} was empty (initial bootstrap) or nothing changed.
     */
    public static DiffSummary diff(List<Product> oldCatalog, List<Product> newCatalog) {
        if (oldCatalog == null || oldCatalog.isEmpty() || newCatalog == null) {
            return new DiffSummary(0, 0, 0, 0, "");
        }

        Map<String, Product> oldById = new HashMap<>();
        for (Product p : oldCatalog) {
            oldById.put(p.id, p);
        }

        Map<String, Product> newById = new HashMap<>();
        for (Product p : newCatalog) {
            newById.put(p.id, p);
        }

        int added = 0;
        int priceChanged = 0;
        int detailsChanged = 0;
        int removed = 0;
        List<String> highlights = new ArrayList<>();

        for (Product remote : newCatalog) {
            Product local = oldById.get(remote.id);
            if (local == null) {
                added++;
                if (highlights.size() < 3) {
                    highlights.add("+ " + remote.name + " (" + MoneyUtil.formatBdt(remote.priceMinor) + ")");
                }
            } else if (local.priceMinor != remote.priceMinor) {
                priceChanged++;
                if (highlights.size() < 3) {
                    highlights.add(remote.name + ": "
                            + MoneyUtil.formatBdt(local.priceMinor)
                            + " → " + MoneyUtil.formatBdt(remote.priceMinor));
                }
            } else if (!safe(local.name).equals(safe(remote.name))
                    || !safe(local.unit).equals(safe(remote.unit))) {
                detailsChanged++;
                if (highlights.size() < 3) {
                    highlights.add(remote.name + " details updated");
                }
            }
        }

        for (Product local : oldCatalog) {
            if (!newById.containsKey(local.id)) {
                removed++;
            }
        }

        if (added == 0 && priceChanged == 0 && detailsChanged == 0 && removed == 0) {
            return new DiffSummary(0, 0, 0, 0, "");
        }

        StringBuilder sb = new StringBuilder();
        if (!highlights.isEmpty()) {
            sb.append(String.join("; ", highlights));
        }
        int totalChanges = added + priceChanged + detailsChanged + removed;
        if (totalChanges > highlights.size()) {
            int remaining = totalChanges - highlights.size();
            if (sb.length() > 0) sb.append(" ");
            sb.append("(+").append(remaining).append(" more)");
        }
        if (removed > 0 && highlights.size() < 3) {
            if (sb.length() > 0) sb.append("; ");
            sb.append(removed).append(" product(s) removed");
        }

        return new DiffSummary(added, priceChanged, detailsChanged, removed, sb.toString());
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }
}
