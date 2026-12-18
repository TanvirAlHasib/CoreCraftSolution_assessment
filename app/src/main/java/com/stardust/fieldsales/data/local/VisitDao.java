package com.stardust.fieldsales.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

/**
 * Data access object for shop check-in {@link Visit} records.
 */
@Dao
public interface VisitDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(Visit visit);

    /**
     * Fetches all visits not yet confirmed on Firebase in chronological order so older
     * check-ins upload before newer ones and before dependent orders.
     */
    @Query("SELECT * FROM visits WHERE syncStatus != 'SYNCED' ORDER BY deviceTime ASC")
    List<Visit> getUnsyncedSync();

    @Query("SELECT * FROM visits WHERE id = :id LIMIT 1")
    Visit getByIdSync(String id);

    /**
     * Persists the uploaded Firebase Storage photo URL before uploading the visit document,
     * preventing duplicate photo uploads if the Firestore write fails and retries later.
     */
    @Query("UPDATE visits SET photoUrl = :url WHERE id = :id")
    void updatePhotoUrl(String id, String url);

    @Query("UPDATE visits SET syncStatus = :status, photoUrl = :url, lastSyncError = :error WHERE id = :id")
    void updateSync(String id, String status, String url, String error);

    @Query("SELECT * FROM visits WHERE shopId = :shopId AND repId = :repId AND deviceTime >= :since ORDER BY deviceTime DESC LIMIT 1")
    LiveData<Visit> observeTodayLatestForShop(String shopId, String repId, long since);

    @Query("SELECT COUNT(*) FROM visits WHERE repId = :repId AND syncStatus != 'SYNCED'")
    LiveData<Integer> pendingCount(String repId);

    @Query("SELECT * FROM visits WHERE repId = :repId AND syncStatus != 'SYNCED' ORDER BY deviceTime DESC")
    LiveData<List<Visit>> observePending(String repId);
}
