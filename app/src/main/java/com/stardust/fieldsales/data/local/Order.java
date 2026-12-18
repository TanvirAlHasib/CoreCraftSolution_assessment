package com.stardust.fieldsales.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "orders")
public class Order {
    @PrimaryKey
    @NonNull
    public String id = "";   // UUID
    public String visitId;
    public String shopId;
    public String repId;
    public long createdAt;
    public long totalMinor;
    public boolean priceChanged;
    public String syncStatus = "PENDING";
}