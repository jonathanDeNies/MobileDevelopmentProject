package com.example.restredder.data.repository

import com.example.restredder.data.model.Bag
import com.example.restredder.data.model.PickupCode
import com.example.restredder.data.model.Reservation
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class NotSignedInException : Exception()

/** Fewer bags are left than the customer asked for. */
class NotEnoughBagsException(val quantityLeft: Int) : Exception()

/** Not the customer's reservation, already cancelled or picked up, or without pickup time. */
class ReservationNotCancellableException : Exception()

/** Cancelling is only possible before the pickup window starts. */
class PickupStartedException : Exception()

/** No free pickup code was found after a few tries (practically never happens). */
class PickupCodeUnavailableException : Exception()

/** The code doesn't belong to an open reservation in one of the merchant's stores. */
class PickupCodeNotFoundException : Exception()

/** A new reservation: how many bags are left, and the code to show in the store. */
data class ReserveResult(val quantityLeft: Int, val pickupCode: String)

class ReservationRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val bags = firestore.collection("bags")
    private val reservations = firestore.collection("reservations")

    // One document per code in use, so two reservations can never get the same code.
    private val pickupCodes = firestore.collection("pickupCodes")

    /** Live list of all reservations in a store; the security rules only allow this for its owner. */
    fun observeStoreReservations(storeId: String): Flow<List<Reservation>> =
        reservations.whereEqualTo("storeId", storeId).snapshots()
            .map { snapshot -> snapshot.toObjects(Reservation::class.java) }

    /**
     * Reserves [quantity] bags. The transaction reads the latest count, so two customers
     * reserving at the same time can never take more bags than there are.
     * It also claims a free pickup code. Returns how many bags are left and the code.
     */
    suspend fun reserve(bagId: String, quantity: Int): ReserveResult {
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

            // Find a free code. All reads must come before the writes.
            var code: String
            var attempts = 0
            do {
                if (++attempts > MAX_CODE_ATTEMPTS) throw PickupCodeUnavailableException()
                code = PickupCode.generate()
            } while (transaction.get(pickupCodes.document(code)).exists())

            // The security rules check that this reservation matches the lowered count.
            transaction.update(
                bagRef,
                mapOf(
                    "quantityLeft" to bag.quantityLeft - quantity,
                    "lastReservationId" to reservationRef.id
                )
            )
            // The security rules check that the claimed code and the reservation match.
            transaction.set(
                pickupCodes.document(code),
                mapOf("reservationId" to reservationRef.id, "storeId" to bag.storeId)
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
                    "pickupEnd" to bag.pickupEnd,
                    "pickupCode" to code
                )
            )
            ReserveResult(bag.quantityLeft - quantity, code)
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
            // Frees the code, so a later reservation can get it.
            reservation.pickupCode?.let { transaction.delete(pickupCodes.document(it)) }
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

    /**
     * Finds the open reservation with this pickup code (H6). Asks the server, not the offline
     * cache, because the code may just have been used or cancelled.
     */
    suspend fun findByPickupCode(code: String): Reservation {
        val reservationId = pickupCodes.document(code).get(Source.SERVER).await()
            .getString("reservationId") ?: throw PickupCodeNotFoundException()
        val reservation = try {
            reservations.document(reservationId).get(Source.SERVER).await()
                .toObject(Reservation::class.java)
        } catch (e: FirebaseFirestoreException) {
            // The security rules only show merchants the reservations of their own stores.
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                throw PickupCodeNotFoundException()
            }
            throw e
        }
        if (reservation == null || !reservation.isOpenWith(code)) throw PickupCodeNotFoundException()
        return reservation
    }

    /**
     * Marks a reservation as collected (H6). The transaction checks the code and status again,
     * so a reservation can't be collected twice or after the customer cancelled it.
     */
    suspend fun markCollected(reservationId: String, code: String) {
        val reservationRef = reservations.document(reservationId)
        firestore.runTransaction { transaction ->
            val reservation = transaction.get(reservationRef).toObject(Reservation::class.java)
            if (reservation == null || !reservation.isOpenWith(code)) throw PickupCodeNotFoundException()
            transaction.update(
                reservationRef,
                mapOf(
                    "status" to Reservation.STATUS_COLLECTED,
                    "collectedAt" to FieldValue.serverTimestamp()
                )
            )
            // Frees the code, so it can't be used again and a later reservation can get it.
            transaction.delete(pickupCodes.document(code))
        }.await()
    }

    private fun Reservation.isOpenWith(code: String) =
        status == Reservation.STATUS_RESERVED && pickupCode == code

    private companion object {
        const val MAX_CODE_ATTEMPTS = 5
    }
}
