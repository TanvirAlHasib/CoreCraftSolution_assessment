package com.stardust.fieldsales.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Local Room entity representing a rep's physical check-in at a shop.
 * Saved immediately to Room with {@code syncStatus = "PENDING"} so the UI never waits
 * for network connectivity. During sync, the photo is uploaded first, then this visit record.
 */
@Entity(tableName = "visits")
public class Visit {
    public static final String SYNC_PENDING = "PENDING";
    public static final String SYNC_SYNCED = "SYNCED";
    public static final String SYNC_FAILED = "FAILED";

    @PrimaryKey
    @NonNull
    public String id = "";       // Client-generated UUID

    public String shopId = "";
    public String shopName = "";
    public String repId = "";
    public String repName = "";
    public long deviceTime;
    public double latitude;
    public double longitude;
    public float accuracyMeters;
    public float distanceMeters;
    public boolean outOfRange;
    public String outOfRangeReason = "";
    public boolean mockLocation;
    public String photoPath = "";    // Local private file path for offline capture
    public String photoUrl = "";     // Remote Firebase Storage URL populated during sync
    public String syncStatus = SYNC_PENDING;
    public String lastSyncError = "";
}
