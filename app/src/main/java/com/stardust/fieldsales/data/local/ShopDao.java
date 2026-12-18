package com.stardust.fieldsales.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface ShopDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertAll(List<Shop> shops);

    @Query("SELECT * FROM shops ORDER BY name")
    LiveData<List<Shop>> getAll();
}
