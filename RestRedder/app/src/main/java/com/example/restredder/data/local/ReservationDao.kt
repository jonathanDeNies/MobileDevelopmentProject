package com.example.restredder.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ReservationDao {
    @Query("SELECT * FROM reservations WHERE customerId = :customerId ORDER BY createdAtMillis DESC")
    fun observe(customerId: String): Flow<List<ReservationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ReservationEntity>)

    @Query("DELETE FROM reservations WHERE customerId = :customerId")
    suspend fun deleteFor(customerId: String)

    /** Replaces the saved list, so reservations removed in Firestore disappear here too. */
    @Transaction
    suspend fun replaceAll(customerId: String, items: List<ReservationEntity>) {
        deleteFor(customerId)
        insertAll(items)
    }
}
