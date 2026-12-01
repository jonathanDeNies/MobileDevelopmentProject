package com.example.restredder.data.model

import java.security.SecureRandom

/** The 6-character code a customer shows in the store to pick up their reservation. */
object PickupCode {
    // No 0/O or 1/I, so the code can't be misread at the counter.
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val LENGTH = 6

    // SecureRandom: the code proves who may collect the bag, so it mustn't be guessable.
    private val random = SecureRandom()

    fun generate(): String =
        buildString { repeat(LENGTH) { append(ALPHABET[random.nextInt(ALPHABET.length)]) } }

    /** "K7P4X2" → "K7P 4X2", easier to read out. */
    fun format(code: String): String =
        if (code.length == LENGTH) "${code.take(3)} ${code.drop(3)}" else code
}
