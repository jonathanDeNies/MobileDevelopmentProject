package com.example.restredder.ui.packages

import com.example.restredder.data.model.Bag
import kotlinx.coroutines.delay

/** A customer can still reserve the bag: online, at least 1 left and pickup not over yet. */
fun Bag.isAvailableAt(nowMillis: Long): Boolean {
    val pickupEndMillis = pickupEnd?.toDate()?.time ?: return false
    return active && quantityLeft > 0 && pickupEndMillis > nowMillis
}

/**
 * Calls [show] with the bags that are available now, and again every time one of them
 * expires, so expired bags disappear without a new Firestore update.
 * Use it inside collectLatest: a new Firestore list cancels the waiting.
 */
suspend fun showAvailableBags(bags: List<Bag>, show: (List<Bag>) -> Unit) {
    while (true) {
        val available = bags.filter { it.isAvailableAt(System.currentTimeMillis()) }
        show(available)
        val nextExpiry = available.mapNotNull { it.pickupEnd?.toDate()?.time }.minOrNull() ?: return
        delay((nextExpiry - System.currentTimeMillis()).coerceAtLeast(1L))
    }
}
