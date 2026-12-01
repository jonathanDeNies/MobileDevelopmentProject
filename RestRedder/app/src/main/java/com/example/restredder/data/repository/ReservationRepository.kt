package com.example.restredder.data.repository

import com.example.restredder.data.model.Bag
import com.example.restredder.data.model.Reservation
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.tasks.await

class NotSignedInException : Exception()

/** Fewer bags are left than the customer asked for. */
class NotEnoughBagsException(val quantityLeft: Int) : Exception()

/** Not the customer's reservation, already cancelled or picked up, or without pickup time. */
class ReservationNotCancellableException : Exception()

/** Cancelling is only possible before the pickup window starts. */
class PickupStartedException : Exception()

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

    /**
     * Cancels the customer's reservation before pickup starts and gives the bags back.
     * When the bag was deleted in the meantime, only the reservation is cancelled.
     */
    suspend fun cancel(reservationId: String) {
        val uid = auth.currentUser?.uid ?: throw NotSignedInException()
        try {
            runCancel(reservationId, uid, giveBagsBack = true)
        } catch (e: FirebaseFirestoreException) {
            // A deleted bag can't be updated. Retry without it: the rules only allow
            // that when the bag really is gone, so this can't skip giving bags back.
            val gone = e.code == FirebaseFirestoreException.Code.NOT_FOUND ||
                e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
            if (!gone || e.cause != null) throw e
            runCancel(reservationId, uid, giveBagsBack = false)
        }
    }

    private suspend fun runCancel(reservationId: String, uid: String, giveBagsBack: Boolean) {
        val reservationRef = reservations.document(reservationId)
        firestore.runTransaction { transaction ->
            val reservation = transaction.get(reservationRef).toObject(Reservation::class.java)
            if (reservation == null || reservation.customerId != uid ||
                reservation.status != Reservation.STATUS_RESERVED
            ) {
                throw ReservationNotCancellableException()
            }
            val pickupStart = reservation.pickupStart?.toDate()?.time ?: throw ReservationNotCancellableException()
            if (pickupStart <= System.currentTimeMillis()) throw PickupStartedException()

            transaction.update(
                reservationRef,
                mapOf(
                    "status" to Reservation.STATUS_CANCELLED,
                    "cancelledAt" to FieldValue.serverTimestamp()
                )
            )
            if (giveBagsBack) {
                // Increment instead of read + write: customers can't read a bag that's offline.
                transaction.update(
                    bags.document(reservation.bagId),
                    mapOf(
                        "quantityLeft" to FieldValue.increment(reservation.quantity.toLong()),
                        "lastReservationId" to reservationId
                    )
                )
            }
        }.await()
    }
}
