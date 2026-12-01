package com.example.restredder.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Offline copy of a reservation from Firestore, used by My orders. */
@Entity(tableName = "reservations", indices = [Index("customerId")])
data class ReservationEntity(
    @PrimaryKey val id: String,
    val customerId: String,
    val bagId: String,
    val storeName: String,
    val bagTitle: String,
    val quantity: Int,
    val totalPrice: Double,
    val status: String,
    val createdAtMillis: Long?,
    // Null for reservations made before the pickup window was saved on them.
    val pickupStartMillis: Long?,
    val pickupEndMillis: Long?,
    // Null for reservations made before pickup codes existed.
    val pickupCode: String?
)
