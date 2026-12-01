package com.example.restredder.data.repository

import android.content.Context
import com.example.restredder.data.local.AppDatabase
import com.example.restredder.data.local.ReservationEntity
import com.example.restredder.data.model.Reservation
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map

/**
 * My orders: Room is what the screen shows, so it also works offline.
 * [sync] keeps Room up to date with the customer's reservations in Firestore.
 */
class MyOrdersRepository(
    context: Context,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val dao = AppDatabase.get(context).reservationDao()

    fun currentCustomerId(): String? = auth.currentUser?.uid

    fun observeOrders(customerId: String): Flow<List<ReservationEntity>> = dao.observe(customerId)

    /**
     * Listens to Firestore and saves every server update in Room.
     * Emits true while the data comes from the server, false while offline.
     */
    fun sync(customerId: String): Flow<Boolean> = callbackFlow {
        val listener = firestore.collection("reservations")
            .whereEqualTo("customerId", customerId)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener
                val fromServer = !snapshot.metadata.isFromCache
                // Only a server answer is complete; a cached one must not overwrite Room.
                val items = if (fromServer) {
                    snapshot.toObjects(Reservation::class.java).map { it.toEntity() }
                } else {
                    null
                }
                trySend(items to fromServer)
            }
        awaitClose { listener.remove() }
    }.map { (items, fromServer) ->
        if (items != null) dao.replaceAll(customerId, items)
        fromServer
    }

    private fun Reservation.toEntity() = ReservationEntity(
        id = id,
        customerId = customerId,
        bagId = bagId,
        storeName = storeName,
        bagTitle = bagTitle,
        quantity = quantity,
        totalPrice = totalPrice,
        status = status,
        createdAtMillis = createdAt?.toDate()?.time,
        pickupStartMillis = pickupStart?.toDate()?.time,
        pickupEndMillis = pickupEnd?.toDate()?.time,
        pickupCode = pickupCode
    )
}
