package com.example.restredder.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteStoreDao {
    @Query("SELECT * FROM favorite_stores WHERE customerId = :customerId ORDER BY addedAt DESC")
    fun observe(customerId: String): Flow<List<FavoriteStore>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(favorite: FavoriteStore)

    @Query(
        "UPDATE favorite_stores SET name = :name, address = :address, city = :city " +
            "WHERE customerId = :customerId AND storeId = :storeId"
    )
    suspend fun update(customerId: String, storeId: String, name: String, address: String, city: String)

    @Query("DELETE FROM favorite_stores WHERE customerId = :customerId AND storeId = :storeId")
    suspend fun delete(customerId: String, storeId: String)
}
