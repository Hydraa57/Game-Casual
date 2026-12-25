package com.pixelmatrix.game.emot

import android.graphics.Bitmap
import android.util.Base64
import kotlin.math.roundToInt

/** Suara untuk emot muka sendiri. Urutannya ikut tersimpan: jangan ditukar. */
enum class SuaraMuka { COWOK, CEWEK }

/**
 * Muka pemain sebagai gambar 96x96 kotak dengan 255 warna, berikut letak mata,
 * alis, bibir, dan rahangnya.
 *
 * Hanya bentuk inilah yang disimpan dan dikirim ke teman seroom. Foto aslinya
 * dibaca sekali di HP, diubah [PengubahMuka], lalu dilepas. Susunan byte-nya sama
 * dengan yang diperiksa server (lihat `FACE_BYTES` di `constants/game.ts`).
 */
class MukaPixel private constructor(private val data: ByteArray) {
    val suara: SuaraMuka get() = SuaraMuka.entries[data[1].toInt()]

    /** Warna tiap kotak (ARGB), 0 kalau tembus pandang. */
    val kotak: IntArray = IntArray(SISI * SISI) { i ->
        val n = u8(ISI + i)
        if (n == 0) 0 else { val o = PALET + (n - 1) * 3; (0xFF shl 24) or (u8(o) shl 16) or (u8(o + 1) shl 8) or u8(o + 2) }
    }

    /** x dan y tiap titik di [TITIK], dalam kotak. */
    val titik: FloatArray = FloatArray(TITIK.size * 2) { (u8(KEPALA + it) + 0.5f) * SISI / 256f }

    /** Tengah tiap mata, untuk yang digambar di atas mukanya (kacamata, air mata). */
    val xMataKiri get() = (titik[ATAS_KIRI * 2] + titik[(ATAS_KIRI + 4) * 2]) / 2
    val xMataKanan get() = (titik[ATAS_KANAN * 2] + titik[(ATAS_KANAN + 4) * 2]) / 2
    val yMata get() = (titik[(ATAS_KIRI + 2) * 2 + 1] + titik[(BAWAH_KIRI + 1) * 2 + 1] + titik[(ATAS_KANAN + 2) * 2 + 1] + titik[(BAWAH_KANAN + 1) * 2 + 1]) / 4

    /** Kotak terkecil yang memuat kepalanya: kiri, atas, kanan, bawah. */
    internal val batas: IntArray = run {
        val b = intArrayOf(SISI, SISI, 0, 0)
        for (i in kotak.indices) if (kotak[i] != 0) { b[0] = minOf(b[0], i % SISI); b[1] = minOf(b[1], i / SISI); b[2] = maxOf(b[2], i % SISI + 1); b[3] = maxOf(b[3], i / SISI + 1) }
        if (b[2] <= b[0]) intArrayOf(0, 0, SISI, SISI) else b
    }

    private fun u8(o: Int) = data[o].toInt() and 0xFF

    /** Muka apa adanya, 96x96; dibesarkan tanpa dihaluskan supaya tetap kotak-kotak. */
    val gambar: Bitmap by lazy { Bitmap.createBitmap(kotak, SISI, SISI, Bitmap.Config.ARGB_8888) }

    // Satu topeng per tempat pemakaian: gambarnya ditimpa tiap frame, jadi tidak
    // boleh dipakai dua emot yang tampil bersamaan.
    private val topeng = HashMap<String, TopengMuka>()
    internal fun topeng(tempat: String): TopengMuka = topeng.getOrPut(tempat) { TopengMuka(this) }

    fun bersuara(s: SuaraMuka): MukaPixel = MukaPixel(data.copyOf().also { it[1] = s.ordinal.toByte() })

    fun byte(): ByteArray = data.copyOf()
    fun teks(): String = Base64.encodeToString(data, Base64.NO_WRAP)

    override fun equals(other: Any?) = other is MukaPixel && other.data.contentEquals(data)
    override fun hashCode() = data.contentHashCode()

    companion object {
        const val SISI = 96
        const val WARNA = 255
        private const val KEPALA = 3
        private const val VERSI: Byte = 2

        /**
         * Titik yang ikut disimpan, dengan nomornya di jala 468 titik MediaPipe.
         * Kiri dan kanan selalu dari sisi yang melihat; di tiap baris urut dari kiri.
         */
        internal val TITIK = intArrayOf(
            33, 160, 159, 158, 133, // kelopak atas mata kiri, dari ujung ke ujung
            144, 145, 153, // kelopak bawahnya, tanpa kedua ujungnya
            362, 385, 386, 387, 263, // kelopak atas mata kanan
            380, 374, 373,
            70, 105, 107, // alis kiri
            336, 334, 300, // alis kanan
            61, 291, // ujung bibir
            78, 81, 13, 311, 308, // tepi bawah bibir atas
            178, 14, 402, // tepi atas bibir bawah
            234, 152, 454, // rahang kiri, dagu, rahang kanan
            2, // bawah hidung
        )
        internal const val ATAS_KIRI = 0
        internal const val BAWAH_KIRI = 5
        internal const val ATAS_KANAN = 8
        internal const val BAWAH_KANAN = 13
        internal const val ALIS_KIRI = 16
        internal const val ALIS_KANAN = 19
        internal const val UJUNG_BIBIR = 22
        internal const val BIBIR_ATAS = 24
        internal const val BIBIR_BAWAH = 29
        internal const val RAHANG = 32
        internal const val HIDUNG = 35

        private val PALET = KEPALA + TITIK.size * 2
        private val ISI = PALET + WARNA * 3
        val UKURAN = ISI + SISI * SISI

        // Letak mata waktu fotonya dipaskan, sebagai bagian dari sisi kotaknya.
        const val MATA_KIRI = 0.375f
        const val MATA_KANAN = 0.625f
        const val Y_MATA = 0.5f

        fun dari(data: ByteArray): MukaPixel? =
            if (data.size == UKURAN && data[0] == VERSI && data[1] in 0..1 && data[2] == 0.toByte()) MukaPixel(data.copyOf()) else null

        fun dari(teks: String): MukaPixel? = try { dari(Base64.decode(teks, Base64.NO_WRAP)) } catch (_: IllegalArgumentException) { null }

        /**
         * Susun dari palet, nomor warna tiap kotak (0 = tembus pandang), dan jala
         * mukanya (0 sampai 1 di dalam kotak).
         */
        internal fun susun(palet: List<Int>, nomor: IntArray, suara: SuaraMuka, jala: Jala): MukaPixel {
            require(palet.size == WARNA && nomor.size == SISI * SISI)
            val data = ByteArray(UKURAN)
            data[0] = VERSI
            data[1] = suara.ordinal.toByte()
            TITIK.forEachIndexed { i, n ->
                data[KEPALA + i * 2] = (jala.x(n) * 256f).toInt().coerceIn(0, 255).toByte()
                data[KEPALA + i * 2 + 1] = (jala.y(n) * 256f).toInt().coerceIn(0, 255).toByte()
            }
            palet.forEachIndexed { i, c -> for (k in 0..2) data[PALET + i * 3 + k] = (c ushr (16 - k * 8)).toByte() }
            for (i in nomor.indices) data[ISI + i] = nomor[i].toByte()
            return MukaPixel(data)
        }
    }
}

internal fun campurWarna(a: Int, b: Int, t: Float): Int {
    fun k(geser: Int): Int { val x = (a ushr geser) and 0xFF; val y = (b ushr geser) and 0xFF; return (x + (y - x) * t).roundToInt().coerceIn(0, 255) shl geser }
    return (0xFF shl 24) or k(16) or k(8) or k(0)
}
