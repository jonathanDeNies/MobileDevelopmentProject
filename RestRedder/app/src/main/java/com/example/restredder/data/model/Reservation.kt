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
    val createdAt: Timestamp? = null
) {
    companion object {
        const val STATUS_RESERVED = "reserved"
    }
}
