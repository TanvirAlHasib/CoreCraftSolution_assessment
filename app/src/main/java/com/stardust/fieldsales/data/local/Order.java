package com.stardust.fieldsales.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Local Room entity representing a sales order linked to a {@link Visit}.
 * Keeps the rep's quoted {@link #totalMinor} even if server catalog prices changed while offline;
 * during sync, {@link #priceChanged} and {@link #serverTotalMinor} record any price drift.
 */
@Entity(tableName = "orders")
public class Order {
    public static final String SYNC_PENDING = "PENDING";
    public static final String SYNC_SYNCED = "SYNCED";
    public static final String SYNC_FAILED = "FAILED";

    @PrimaryKey
    @NonNull
    public String id = "";       // Client-generated UUID

    public String visitId = "";
    public String shopId = "";
    public String shopName = "";
    public String repId = "";
    public String repName = "";
    public long createdAt;

    /** Grand total calculated using the prices quoted by the rep at order creation time. */
    public long totalMinor;

    /** Grand total recalculated using current server catalog prices during sync. */
    public long serverTotalMinor;

    /** True if any line item's quoted price differed from the live server price at sync time. */
    public boolean priceChanged;

    public String syncStatus = SYNC_PENDING;
    public String lastSyncError = "";
}
