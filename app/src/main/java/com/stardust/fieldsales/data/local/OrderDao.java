package com.stardust.fieldsales.data.local;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Transaction;

import java.util.List;

@Dao
public interface OrderDao {
    @Insert
    void insertOrder(Order order);
    @Insert void insertItems(List<OrderItem> items);

    @Transaction
    default void insertOrderWithItems(Order order, List<OrderItem> items) {
        insertOrder(order);
        insertItems(items);
    }

    @Query("SELECT * FROM orders WHERE syncStatus != 'SYNCED'")
    List<Order> getUnsyncedSync();

    @Query("SELECT * FROM order_items WHERE orderId = :orderId")
    List<OrderItem> getItemsSync(String orderId);

    @Query("UPDATE orders SET syncStatus = :status, priceChanged = :changed WHERE id = :id")
    void updateSync(String id, String status, boolean changed);
}
