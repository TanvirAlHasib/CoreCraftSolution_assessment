package com.stardust.fieldsales.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "shops")
public class Shop {
    @PrimaryKey
    @NonNull
    public String id = "";
    public String name;
    public String address;
    public double latitude;
    public double longitude;
}