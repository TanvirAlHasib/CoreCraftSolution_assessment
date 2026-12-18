package com.stardust.fieldsales.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Line item belonging to an {@link Order}.
 * Preserves {@link #unitPriceMinor} (quoted price at order capture time) alongside
 * {@link #serverUnitPriceMinor} (current server price observed during sync) so the manager
 * can inspect both prices whenever a {@code PRICE_CHANGED} conflict occurs.
 */
@Entity(
        tableName = "order_items",
        foreignKeys = @ForeignKey(
                entity = Order.class,
                parentColumns = "id",
                childColumns = "orderId",
                onDelete = ForeignKey.CASCADE
        ),
        indices = @Index("orderId")
)
public class OrderItem {
    @PrimaryKey
    @NonNull
    public String id = "";

    public String orderId = "";
    public String productId = "";
    public String productName = "";
    public String unit = "";
    public int quantity;

    /** Price per unit in paisa at the moment the rep placed the order. */
    public long unitPriceMinor;

    /** Live server price per unit in paisa detected during sync (defaults to quoted price offline). */
    public long serverUnitPriceMinor;
}
