package com.example.restredder.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

@IgnoreExtraProperties
data class Reservation(
    @DocumentId val id: String = "",
    val bagId: String = "",
    val storeId: String = "",
    val customerId: String = "",
    val bagTitle: String = "",
    val storeName: String = "",
    val quantity: Int = 0,
    val totalPrice: Double = 0.0,
    val status: String = STATUS_RESERVED,
    val createdAt: Timestamp? = null,
    // Copied from the bag, so My orders can show the pickup time offline.
    val pickupStart: Timestamp? = null,
    val pickupEnd: Timestamp? = null,
    // Null for reservations made before pickup codes existed.
    val pickupCode: String? = null
) {
    companion object {
        const val STATUS_RESERVED = "reserved"
        const val STATUS_PICKED_UP = "picked_up"
        const val STATUS_CANCELLED = "cancelled"
    }
}
