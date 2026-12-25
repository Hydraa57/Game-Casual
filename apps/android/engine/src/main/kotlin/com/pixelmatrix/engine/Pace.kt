package com.pixelmatrix.engine

/**
 * Seberapa cepat satu ronde dibuka: panjang tiap level, kepadatan pixel, dan
 * level tempat tiap mekanik muncul. Salinan `packages/shared/src/engine/pace.ts`;
 * alasan angkanya ada di sana.
 */
enum class Pace(
    /** Klik benar yang dibutuhkan di Lv 1, 2, 3, dan seterusnya; yang terakhir berulang. */
    private val levelClicks: IntArray,
    private val crowdFrom: Double,
    private val crowdTo: Double,
    val goldLevel: Int,
    val lifeLevel: Int,
    val bombLevel: Int,
    val dualTargetLevel: Int,
    val stroopLevel: Int,
    val debut: Boolean,
    /** Babak bonus tiap sekian level; `null` berarti tidak ada. */
    val bonusEveryLevels: Int?,
) {
    /** Angka asli game ini: semua mode selain Klasik, dan Klasik sebelum 1.4.0. */
    SATU(
        intArrayOf(Rules.CLICKS_PER_LEVEL), 1.0, 1.0,
        Rules.GOLD_FIRST_LEVEL, Rules.LIFE_FIRST_LEVEL, Rules.BOMB_FIRST_LEVEL,
        Rules.DUAL_TARGET_FIRST_LEVEL, Rules.STROOP_FIRST_LEVEL, false, null,
    ),
    /** Klasik sejak 1.4.0. */
    DUA(intArrayOf(8, 8, 10, 10, 12, 12, 14, 15), 1.8, 1.4, 2, 4, 5, 10, 13, true, 3);

    /** Nomornya di catatan ronde yang dikirim ke server. */
    val nomor: Int get() = ordinal + 1

    fun clicksInLevel(level: Int): Int = levelClicks[(maxOf(1, level) - 1).coerceAtMost(levelClicks.size - 1)]

    /** Klik benar yang sudah harus terkumpul untuk berada di awal [level]. */
    fun clicksToReach(level: Int): Int = (1 until level).sumOf(::clicksInLevel)

    fun levelFor(correctClicks: Int): Int {
        var level = 1
        var left = correctClicks
        while (left >= clicksInLevel(level)) left -= clicksInLevel(level++)
        return level
    }

    /** Pengali kepadatan spawn di level tertentu. */
    fun crowd(level: Int): Double = crowdFrom + (crowdTo - crowdFrom) * curveProgress(level)

    /** Pixel spesial yang baru terbuka di level ini, kalau ada. */
    fun debutAt(level: Int): PixelKind? = when {
        !debut -> null
        level == goldLevel -> PixelKind.GOLD
        level == lifeLevel -> PixelKind.LIFE
        level == bombLevel -> PixelKind.BOMB
        else -> null
    }
}
