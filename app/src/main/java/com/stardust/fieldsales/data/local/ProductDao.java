package com.stardust.fieldsales.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;

import java.util.List;

/**
 * Data access object for the locally cached product catalog.
 */
@Dao
public interface ProductDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertAll(List<Product> products);

    @Query("DELETE FROM products")
    void deleteAll();

    /**
     * Atomically replaces the cached catalog when refreshed from Firestore.
     */
    @Transaction
    default void replaceAll(List<Product> products) {
        deleteAll();
        if (products != null && !products.isEmpty()) {
            insertAll(products);
        }
    }

    @Query("SELECT * FROM products ORDER BY name ASC")
    LiveData<List<Product>> getAll();

    @Query("SELECT * FROM products ORDER BY name ASC")
    List<Product> getAllSync();

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    Product getByIdSync(String id);
}
