package com.pixelmatrix.engine

/**
 * Angka permainan. Disalin satu-satu dari `packages/shared/src/constants/game.ts`
 * dan dijaga `GoldenParityTest`: kalau satu angka di sini meleset dari versi
 * TypeScript, rekaman ronde emasnya langsung tidak cocok.
 */
object Rules {
    const val GRID_SIZE = 8

    const val BASE_POINTS = 10
    const val MAX_SPEED_BONUS = 10
    const val WRONG_CLICK_PENALTY = 5
    const val COMBO_STEP = 5
    val COMBO_MULTIPLIERS = doubleArrayOf(1.0, 1.5, 2.0)

    const val SOLO_STARTING_LIVES = 3
    const val CLICKS_PER_LEVEL = 15
    const val MAX_CURVE_LEVEL = 20
    const val INITIAL_SPAWN_INTERVAL_MS = 1200
    const val MIN_SPAWN_INTERVAL_MS = 500
    const val INITIAL_LIFETIME_MS = 3000
    const val MIN_LIFETIME_MS = 1000
    const val INITIAL_ACTIVE_COLORS = 3
    val COLOR_UNLOCK_LEVELS = intArrayOf(3, 5, 8)
    const val MAX_LEVEL_BONUS_MULTIPLIER = 2.0

    const val MAX_LIVES = 5
    const val BOMB_FIRST_LEVEL = 8
    const val BOMB_MIN_CHANCE = 0.08
    const val BOMB_MAX_CHANCE = 0.15
    const val BOMB_SCORE_PENALTY = 15
    const val BOMB_LIFE_COST = 2
    const val GOLD_FIRST_LEVEL = 3
    const val GOLD_CHANCE = 0.04
    const val GOLD_POINT_MULTIPLIER = 5
    const val GOLD_LIFETIME_FACTOR = 0.6
    const val LIFE_FIRST_LEVEL = 5
    const val LIFE_CHANCE = 0.03
    const val LIFE_LIFETIME_FACTOR = 0.7

    const val CHECKPOINT_EVERY_LEVELS = 5
    const val MAX_CONTINUES = 2
    const val TARGET_COLOR_SPAWN_WEIGHT = 0.5

    const val DUAL_TARGET_FIRST_LEVEL = 12
    const val STROOP_FIRST_LEVEL = 15
    const val CHAOS_FIRST_LEVEL = MAX_CURVE_LEVEL + 1
    const val CHAOS_RUSH_SPAWN_FACTOR = 0.7
    const val CHAOS_BOMB_MULTIPLIER = 2.0
    const val CHAOS_SHUFFLE_INTERVAL_MS = 4000.0

    const val TARGET_MIN_DURATION_MS = 8000.0
    const val TARGET_MAX_DURATION_MS = 12000.0
    const val TARGET_CHANGE_AFTER_CORRECT_CLICKS = 8
    const val TARGET_WARNING_MS = 1000.0

    const val MP_STARTING_LIVES = SOLO_STARTING_LIVES
    const val MP_MAX_KNOCKOUTS = 3
    const val MP_FREEZE_MS = 5000
    const val MP_TIME_WARNING_MS = 15_000
    const val MP_SCORE_WARNING_RATIO = 0.85
    const val ROOM_CODE_LENGTH = 6
    const val NICKNAME_MIN_LENGTH = 2
    const val NICKNAME_MAX_LENGTH = 12
    const val MAX_PLAYERS_LIMIT = 8
    val ALLOWED_TARGET_SCORES = listOf(500, 1000, 1500, 2500, 4000)
    val ALLOWED_TIME_LIMITS_SEC = listOf(90, 120, 180, 300, 420, 600)

    /** Batas spawn per `step`, supaya jeda panjang tidak menjejali papan. */
    const val MAX_SPAWNS_PER_STEP = 8
}
