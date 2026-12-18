package com.stardust.fieldsales.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "visits")
public class Visit {
    @PrimaryKey
    @NonNull
    public String id = "";   // UUID
    public String shopId;
    public String repId;
    public long deviceTime;
    public double latitude;
    public double longitude;
    public float accuracyMeters;
    public float distanceMeters;
    public boolean outOfRange;
    public String outOfRangeReason;
    public boolean mockLocation;
    public String photoPath;     // local file
    public String photoUrl;      // set after upload
    public String syncStatus = "PENDING";   // PENDING, SYNCED, FAILED
}
