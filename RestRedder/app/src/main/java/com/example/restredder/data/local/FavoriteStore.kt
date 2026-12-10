package com.example.restredder.data.local

import androidx.room.Entity

/** A store a customer saved as a favorite; kept per customer, so it also works offline. */
@Entity(tableName = "favorite_stores", primaryKeys = ["customerId", "storeId"])
data class FavoriteStore(
    val customerId: String,
    val storeId: String,
    val name: String,
    val address: String,
    val city: String,
    val addedAt: Long
)
