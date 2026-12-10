package com.example.restredder.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A saved reverse geocoding result, so the same spot isn't requested from Nominatim twice. */
@Entity(tableName = "cached_addresses")
data class CachedAddress(
    // Rounded lat/lon, plus the zoom and language: those change the answer too.
    @PrimaryKey val key: String,
    val displayName: String,
    val city: String,
    // Time in milliseconds.
    val fetchedAt: Long
)
