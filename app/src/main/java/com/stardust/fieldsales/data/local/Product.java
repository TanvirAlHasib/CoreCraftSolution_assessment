package com.stardust.fieldsales.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Local Room entity for a sellable product in the catalog.
 * Prices are stored in minor currency units (paisa for BDT, where 100 paisa = ৳1.00)
 * to prevent floating-point rounding drift.
 */
@Entity(tableName = "products")
public class Product {
    @PrimaryKey
    @NonNull
    public String id = "";

    public String name = "";
    public String unit = "";
    public long priceMinor;     // Current local catalog price in paisa
    public long updatedAt;
}
