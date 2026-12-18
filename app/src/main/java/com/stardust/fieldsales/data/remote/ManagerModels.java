package com.stardust.fieldsales.data.remote;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Remote DTOs hydrated exclusively from synced Firebase Firestore records for Manager views.
 */
public class ManagerModels {

    /** Summary row shown on the Manager Dashboard for each rep's activity today. */
    public static class RepActivitySummary {
        public String repId = "";
        public String repName = "";
        public String repEmail = "";
        public int visitCount;
        public int orderCount;
        public long totalOrderValueMinor;
        public int outOfRangeCount;
        public int priceChangedCount;
    }

    /** Line item inside a synced order, carrying both quoted and current server prices. */
    public static class RemoteOrderItem implements Serializable {
        public String id = "";
        public String productId = "";
        public String productName = "";
        public String unit = "";
        public int quantity;
        public long unitPriceMinor;
        public long serverUnitPriceMinor;
    }

    /** Synced sales order visible to the manager. */
    public static class RemoteOrder implements Serializable {
        public String id = "";
        public String visitId = "";
        public String shopId = "";
        public String shopName = "";
        public String repId = "";
        public String repName = "";
        public long createdAt;
        public long totalMinor;
        public long serverTotalMinor;
        public boolean priceChanged;
        public List<RemoteOrderItem> items = new ArrayList<>();
    }

    /** Synced shop check-in visit along with any orders placed during that visit. */
    public static class RemoteVisit {
        public String id = "";
        public String shopId = "";
        public String shopName = "";
        public String repId = "";
        public String repName = "";
        public long deviceTime;
        public float distanceMeters;
        public boolean outOfRange;
        public String outOfRangeReason = "";
        public boolean mockLocation;
        public String photoUrl = "";
        public List<RemoteOrder> orders = new ArrayList<>();

        /** Convenience helper: true if any order attached to this visit had a price conflict. */
        public boolean hasPriceChangedOrder() {
            for (RemoteOrder order : orders) {
                if (order.priceChanged) {
                    return true;
                }
            }
            return false;
        }
    }
}
