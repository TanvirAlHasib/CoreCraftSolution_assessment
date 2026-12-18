package com.stardust.fieldsales.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface VisitDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(Visit visit);

    @Query("SELECT * FROM visits WHERE syncStatus != 'SYNCED'")
    List<Visit> getUnsyncedSync();

    @Query("UPDATE visits SET syncStatus = :status, photoUrl = :url WHERE id = :id")
    void updateSync(String id, String status, String url);

    @Query("SELECT * FROM visits WHERE shopId = :shopId AND deviceTime > :since LIMIT 1")
    Visit findRecentSync(String shopId, long since);

    @Query("SELECT COUNT(*) FROM visits WHERE syncStatus != 'SYNCED'")
    LiveData<Integer> pendingCount();
}
