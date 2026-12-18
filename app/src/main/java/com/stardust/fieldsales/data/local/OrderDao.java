package com.stardust.fieldsales.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Transaction;
import androidx.room.Update;

import java.util.List;

/**
 * Data access object for {@link Order} headers and {@link OrderItem} lines.
 */
@Dao
public interface OrderDao {
    @Insert
    void insertOrder(Order order);

    @Insert
    void insertItems(List<OrderItem> items);

    @Update
    void updateItems(List<OrderItem> items);

    /**
     * Inserts an order and all its line items inside a single Room transaction so partial
     * orders can never exist on disk if the app is killed mid-save.
     */
    @Transaction
    default void insertOrderWithItems(Order order, List<OrderItem> items) {
        insertOrder(order);
        insertItems(items);
    }

    @Query("SELECT * FROM orders WHERE syncStatus != 'SYNCED' ORDER BY createdAt ASC")
    List<Order> getUnsyncedSync();

    @Query("SELECT * FROM order_items WHERE orderId = :orderId")
    List<OrderItem> getItemsSync(String orderId);

    @Query("UPDATE orders SET syncStatus = :status, priceChanged = :changed, " +
            "serverTotalMinor = :serverTotalMinor, lastSyncError = :error WHERE id = :id")
    void updateSyncResult(String id, String status, boolean changed, long serverTotalMinor, String error);

    @Transaction
    @Query("SELECT * FROM orders WHERE visitId = :visitId ORDER BY createdAt DESC")
    LiveData<List<OrderWithItems>> observeOrdersForVisit(String visitId);

    @Query("SELECT COUNT(*) FROM orders WHERE repId = :repId AND syncStatus != 'SYNCED'")
    LiveData<Integer> pendingCount(String repId);

    @Query("SELECT * FROM orders WHERE repId = :repId AND syncStatus != 'SYNCED' ORDER BY createdAt DESC")
    LiveData<List<Order>> observePending(String repId);
}
