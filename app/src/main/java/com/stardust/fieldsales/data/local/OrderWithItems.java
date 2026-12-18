package com.stardust.fieldsales.data.local;

import androidx.room.Embedded;
import androidx.room.Relation;

import java.util.List;

/**
 * Room relation projection pairing an {@link Order} with its {@link OrderItem} lines.
 */
public class OrderWithItems {
    @Embedded
    public Order order;

    @Relation(parentColumn = "id", entityColumn = "orderId")
    public List<OrderItem> items;
}
