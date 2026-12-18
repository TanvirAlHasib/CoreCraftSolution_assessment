package com.stardust.fieldsales.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;

import java.util.List;

/**
 * Data access object for locally cached {@link Shop} records.
 */
@Dao
public interface ShopDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertAll(List<Shop> shops);

    @Query("DELETE FROM shops WHERE assignedRepId = :repId")
    void deleteByRep(String repId);

    /**
     * Replaces the assigned shop list for a rep atomically after a fresh server fetch.
     */
    @Transaction
    default void replaceForRep(String repId, List<Shop> shops) {
        deleteByRep(repId);
        if (shops != null && !shops.isEmpty()) {
            insertAll(shops);
        }
    }

    @Query("SELECT * FROM shops WHERE assignedRepId = :repId ORDER BY name ASC")
    LiveData<List<Shop>> getAllForRep(String repId);

    @Query("SELECT * FROM shops WHERE id = :shopId LIMIT 1")
    Shop getByIdSync(String shopId);

    /**
     * Returns today's status ("Not visited", "Visited", "Order taken") and unsynced item count
     * for each shop assigned to the given rep.
     */
    @Query("SELECT s.id, s.name, s.address, s.latitude, s.longitude, " +
            "(SELECT COUNT(*) FROM visits v WHERE v.shopId = s.id AND v.repId = :repId AND v.deviceTime >= :since) AS visitCount, " +
            "(SELECT COUNT(*) FROM orders o WHERE o.shopId = s.id AND o.repId = :repId AND o.createdAt >= :since) AS orderCount, " +
            "((SELECT COUNT(*) FROM visits v2 WHERE v2.shopId = s.id AND v2.repId = :repId AND v2.syncStatus != 'SYNCED') + " +
            " (SELECT COUNT(*) FROM orders o2 WHERE o2.shopId = s.id AND o2.repId = :repId AND o2.syncStatus != 'SYNCED')) AS pendingCount " +
            "FROM shops s WHERE s.assignedRepId = :repId ORDER BY s.name ASC")
    LiveData<List<ShopWithStatus>> getAllWithStatus(String repId, long since);
}
