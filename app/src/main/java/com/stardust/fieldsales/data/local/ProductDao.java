package com.stardust.fieldsales.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface ProductDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertAll(List<Product> products);

    @Query("SELECT * FROM products ORDER BY name")
    LiveData<List<Product>> getAll();

    @Query("SELECT * FROM products WHERE id = :id")
    Product getByIdSync(String id);
}
