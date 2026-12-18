package com.stardust.fieldsales.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "order_items",
        foreignKeys = @ForeignKey(entity = Order.class,
                parentColumns = "id", childColumns = "orderId",
                onDelete = ForeignKey.CASCADE),
        indices = @Index("orderId"))
public class OrderItem {
    @PrimaryKey
    @NonNull
    public String id = "";
    public String orderId;
    public String productId;
    public String productName;
    public int quantity;
    public long unitPriceMinor;   // price quoted at order time
}
