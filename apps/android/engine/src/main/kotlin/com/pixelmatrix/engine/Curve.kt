package com.pixelmatrix.engine

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

fun levelFor(correctClicks: Int): Int = correctClicks / Rules.CLICKS_PER_LEVEL + 1

/** 0 di Lv 1, 1 di Lv 20 ke atas. Semua kesulitan diturunkan dari sini. */
fun curveProgress(level: Int): Double =
    min(1.0, max(0.0, (level - 1).toDouble() / (Rules.MAX_CURVE_LEVEL - 1)))

fun isMaxCurveLevel(level: Int): Boolean = level >= Rules.MAX_CURVE_LEVEL

private fun interpolate(from: Int, to: Int, level: Int): Double =
    jsRound(from + (to - from) * curveProgress(level))

fun spawnIntervalMs(level: Int): Double =
    interpolate(Rules.INITIAL_SPAWN_INTERVAL_MS, Rules.MIN_SPAWN_INTERVAL_MS, level)

fun lifetimeMs(level: Int): Double =
    interpolate(Rules.INITIAL_LIFETIME_MS, Rules.MIN_LIFETIME_MS, level)

fun activeColors(level: Int): List<PixelColor> {
    val unlocked = Rules.COLOR_UNLOCK_LEVELS.count { level >= it }
    return PixelColor.ALL.take(min(PixelColor.ALL.size, Rules.INITIAL_ACTIVE_COLORS + unlocked))
}

fun targetColorCount(level: Int): Int = if (level >= Rules.DUAL_TARGET_FIRST_LEVEL) 2 else 1

fun bombChance(level: Int): Double {
    if (level < Rules.BOMB_FIRST_LEVEL) return 0.0
    val span = max(1, Rules.MAX_CURVE_LEVEL - Rules.BOMB_FIRST_LEVEL)
    val progress = min(1.0, (level - Rules.BOMB_FIRST_LEVEL).toDouble() / span)
    return Rules.BOMB_MIN_CHANCE + (Rules.BOMB_MAX_CHANCE - Rules.BOMB_MIN_CHANCE) * progress
}

// ---------------------------------------------------------------- skor

fun remainingRatio(pixel: Pixel, elapsedMs: Double): Double =
    min(1.0, max(0.0, 1 - (elapsedMs - pixel.spawnedAtMs) / pixel.lifetimeMs))

fun comboMultiplier(combo: Int): Double =
    Rules.COMBO_MULTIPLIERS[min(max(0, combo) / Rules.COMBO_STEP, Rules.COMBO_MULTIPLIERS.size - 1)]

fun isComboMilestone(combo: Int): Boolean = combo > 0 && combo % Rules.COMBO_STEP == 0

fun levelBonusMultiplier(level: Int): Double =
    1 + (Rules.MAX_LEVEL_BONUS_MULTIPLIER - 1) * curveProgress(level)

fun pointsForClick(ratio: Double, combo: Int, level: Int): Int {
    val speed = jsRound(Rules.MAX_SPEED_BONUS * min(1.0, max(0.0, ratio)))
    return jsRound((Rules.BASE_POINTS + speed) * comboMultiplier(combo) * levelBonusMultiplier(level)).toInt()
}

// --------------------------------------------------------------- chaos

/** Deterministik dari seed + level, jadi ronde yang sama bisa diulang. */
fun chaosModifierFor(seed: Int, level: Int): ChaosModifier? {
    if (level < Rules.CHAOS_FIRST_LEVEL) return null
    val mixed = seedFromString("$seed:$level").toLong()
    return ChaosModifier.entries[(abs(mixed) % ChaosModifier.entries.size).toInt()]
}

// -------------------------------------------------------------- stroop

fun isStroopActive(level: Int): Boolean = level >= Rules.STROOP_FIRST_LEVEL

/** Warna tinta kata target. Tidak pernah sama dengan warna target mana pun. */
fun stroopInkFor(targets: List<PixelColor>, seed: Double): List<PixelColor> {
    val decoys = PixelColor.ALL.filter { it !in targets }
    if (decoys.isEmpty()) return targets
    var state = seed
    return targets.mapIndexed { index, _ ->
        // JS memotong `(seed + konstanta) | 0` SESUDAH dijumlah. Dengan seed
        // pecahan yang negatif, memotong lebih dulu meleset satu angka.
        val rng = Rng((state + index * 7919 + RNG_STEP).toLong().toInt() - RNG_STEP)
        val rolled = rng.next()
        state = rng.state.toDouble()
        decoys[(rolled * decoys.size).toInt() % decoys.size]
    }
}

/** Ketegangan musik 0..1 untuk mode bernyawa: hanya naik saat nyaris kalah. */
fun soloIntensity(lives: Int?): Double = when {
    lives == null -> 0.0
    lives <= 1 -> 0.8
    lives == 2 -> 0.35
    else -> 0.0
}
