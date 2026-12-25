package com.pixelmatrix.game.data

import kotlinx.serialization.Serializable

/**
 * Catatan satu ronde solo: papannya (seed) dan setiap ketukan yang mengenai
 * pixel. Server memutar ulang catatan ini dengan aturan main yang sama, dan skor
 * yang keluar di sana yang masuk papan peringkat. Angka dari HP tidak dipercaya.
 *
 * Bentuknya kontrak dengan `packages/shared/src/engine/replay.ts`.
 */
@Serializable
data class Rekaman(
    val mode: Mode,
    val seed: Int,
    val hari: Long,
    /** Panjang ronde, dalam detak [DETAK_MS]. */
    val detak: Int,
    /** Pasangan datar: selisih detak, lalu nomor pixel. Nomor 0 = lanjut dari checkpoint. */
    val aksi: List<Int>,
    /** Aturan tempo yang dipakai; ronde dari aplikasi sebelum 1.4.0 tidak menulisnya. */
    val tempo: Int = 1,
) {
    companion object {
        /** Ronde solo selalu maju sejauh ini tiap langkah, berapa pun kecepatan layarnya. */
        const val DETAK_MS = 10.0
        const val LANJUT = 0
        /** Batas server; ronde yang lebih panjang tidak dikirim. */
        const val DETAK_MAKS = 720_000
        const val AKSI_MAKS = 12_000
    }
}

class Perekam {
    private val aksi = ArrayList<Int>()
    private var terakhir = 0

    fun ulang() { aksi.clear(); terakhir = 0 }

    fun ketuk(detak: Int, pixelId: String) { catat(detak, pixelId.drop(1).toIntOrNull() ?: return) }
    fun lanjut(detak: Int) = catat(detak, Rekaman.LANJUT)

    private fun catat(detak: Int, nomor: Int) {
        aksi += detak - terakhir
        aksi += nomor
        terakhir = detak
    }

    fun hasil(mode: Mode, seed: Int, hari: Long, detak: Int, tempo: Int): Rekaman? =
        if (detak !in 1..Rekaman.DETAK_MAKS || aksi.size > Rekaman.AKSI_MAKS * 2) null
        else Rekaman(mode, seed, hari, detak, aksi.toList(), tempo)
}
