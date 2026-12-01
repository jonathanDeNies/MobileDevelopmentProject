package com.example.restredder.data.repository

import com.example.restredder.data.model.Bag
import com.example.restredder.data.model.Reservation
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

class NotSignedInException : Exception()

/** Fewer bags are left than the customer asked for. */
class NotEnoughBagsException(val quantityLeft: Int) : Exception()

class ReservationRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val bags = firestore.collection("bags")
    private val reservations = firestore.collection("reservations")

    /**
     * Reserves [quantity] bags. The transaction reads the latest count, so two customers
     * reserving at the same time can never take more bags than there are.
     * Returns how many bags are left afterwards.
     */
    suspend fun reserve(bagId: String, quantity: Int): Int {
        val uid = auth.currentUser?.uid ?: throw NotSignedInException()
        val bagRef = bags.document(bagId)
        val reservationRef = reservations.document()

        return firestore.runTransaction { transaction ->
            val bag = transaction.get(bagRef).toObject(Bag::class.java)
            val pickupEnd = bag?.pickupEnd?.toDate()?.time
            if (bag == null || !bag.active || pickupEnd == null ||
                pickupEnd <= System.currentTimeMillis()
            ) {
                throw BagUnavailableException()
            }
            if (quantity < 1 || quantity > bag.quantityLeft) {
                throw NotEnoughBagsException(bag.quantityLeft)
            }

            // The security rules check that this reservation matches the lowered count.
            transaction.update(
                bagRef,
                mapOf(
                    "quantityLeft" to bag.quantityLeft - quantity,
                    "lastReservationId" to reservationRef.id
                )
            )
            transaction.set(
                reservationRef,
                mapOf(
                    "bagId" to bagId,
                    "storeId" to bag.storeId,
                    "customerId" to uid,
                    "bagTitle" to bag.title,
                    "storeName" to bag.storeName,
                    "quantity" to quantity,
                    "totalPrice" to bag.price * quantity,
                    "status" to Reservation.STATUS_RESERVED,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "pickupStart" to bag.pickupStart,
                    "pickupEnd" to bag.pickupEnd
                )
            )
            bag.quantityLeft - quantity
        }.await()
    }
}
