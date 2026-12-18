package com.stardust.fieldsales.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "products")
public class Product {
    @PrimaryKey
    @NonNull
    public String id = "";
    public String name;
    public String unit;
    public long priceMinor;     // current catalog price
    public long updatedAt;
}
