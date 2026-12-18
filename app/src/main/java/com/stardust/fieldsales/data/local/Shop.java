package com.stardust.fieldsales.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Local Room entity representing a retail shop assigned to a field sales representative.
 * Downloaded once during the rep's initial online login and queried offline thereafter.
 */
@Entity(tableName = "shops")
public class Shop {
    @PrimaryKey
    @NonNull
    public String id = "";

    public String name = "";
    public String address = "";
    public double latitude;
    public double longitude;

    /** UID of the rep this shop is assigned to, scoping local data per signed-in rep. */
    public String assignedRepId = "";
}
