package com.pixelmatrix.engine

import kotlin.math.floor

internal const val RNG_STEP = 0x6D2B79F5

/**
 * mulberry32, bit demi bit sama dengan `engine/rng.ts`.
 *
 * State-nya disimpan di objek kecil yang berumur satu pemanggilan `step`, lalu
 * ditulis balik ke [BoardState.rngState]. Jadi statenya tetap bisa disalin dan
 * diulang persis seperti versi aslinya.
 */
internal class Rng(var state: Int) {
    fun next(): Double {
        val a = state + RNG_STEP
        var t = (a xor (a ushr 15)) * (1 or a)
        t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
        state = a
        return ((t xor (t ushr 14)).toLong() and 0xFFFFFFFFL).toDouble() / 4294967296.0
    }

    fun nextInt(maxExclusive: Int): Int = floor(next() * maxExclusive).toInt()

    fun inRange(min: Double, max: Double): Double = min + next() * (max - min)

    fun <T> pick(items: List<T>): T {
        require(items.isNotEmpty()) { "pick: daftar kosong" }
        return items[nextInt(items.size)]
    }
}

/** FNV-1a 32-bit, sama dengan `seedFromString`. */
fun seedFromString(input: String): Int {
    var hash = 0x811C9DC5.toInt()
    for (ch in input) {
        hash = hash xor ch.code
        hash *= 0x01000193
    }
    return hash
}

/** `Math.round` JavaScript: setengah selalu dibulatkan ke atas. */
internal fun jsRound(value: Double): Double = floor(value + 0.5)
