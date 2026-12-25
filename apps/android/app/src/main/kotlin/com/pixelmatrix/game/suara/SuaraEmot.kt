package com.pixelmatrix.game.suara

import com.pixelmatrix.game.emot.Emot
import com.pixelmatrix.game.emot.SuaraMuka
import java.io.DataInputStream
import java.io.InputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Satu suara emot, siap dicampur. */
class BunyiEmot(val data: FloatArray, val laju: Float) {
    val detik: Float get() = data.size / (LAJU * laju)
}

/**
 * Semua suara emot.
 *
 * Yang bersuara mulut (ketawa, nangis, meledek) adalah rekaman di
 * `assets/suara/emot.bin`, dirakit `alat/rakit-suara-emot.py`: suara Piko, dan
 * suara cowok atau cewek untuk emot muka sendiri. Sisanya dihitung di HP seperti
 * efek lainnya. Isinya dibuka satu per satu saat pertama kali dibutuhkan.
 */
class SuaraEmot(masukan: InputStream, private val sampel: Sampel) {
    private class Rekam(val awal: Int, val panjang: Int, val titik: FloatArray)

    private val laju: Int
    private val daftar = HashMap<String, Rekam>()
    private val isi: ByteArray
    private val jadi = HashMap<String, BunyiEmot>()

    init {
        DataInputStream(masukan.buffered()).use { d ->
            fun u16() = d.readUnsignedByte() or (d.readUnsignedByte() shl 8)
            fun u32() = u16() or (u16() shl 16)
            require(ByteArray(4).also(d::readFully).decodeToString() == "PMA1") { "bukan berkas suara emot" }
            val jumlah = u16()
            laju = u32()
            var awal = 0
            repeat(jumlah) {
                val nama = ByteArray(16).also(d::readFully).decodeToString().trimEnd('\u0000')
                val panjang = u32()
                val titik = FloatArray(u16()).also { t -> for (i in t.indices) t[i] = d.readUnsignedByte() / 255f }
                daftar[nama] = Rekam(awal, panjang, titik)
                awal += (panjang + 1) / 2
            }
            isi = ByteArray(awal).also(d::readFully)
        }
    }

    private fun kunci(e: Emot, suara: SuaraMuka?): String =
        suara?.let { "${it.name.lowercase()}-${e.id}" }?.takeIf { it in daftar } ?: "piko-${e.id}"

    /** Keras-pelannya, tanpa perlu membuka rekamannya. */
    fun mulut(e: Emot, suara: SuaraMuka?): FloatArray? = daftar[kunci(e, suara)]?.titik

    /** [suara] diisi untuk emot muka sendiri. Boleh dipanggil dari thread mana saja, tapi membukanya butuh waktu. */
    fun ambil(e: Emot, suara: SuaraMuka?): BunyiEmot = synchronized(jadi) {
        val kunci = kunci(e, suara)
        jadi.getOrPut(kunci) { daftar[kunci]?.let(::buka) ?: BunyiEmot(samakan(rakit(e)), 1f) }
    }

    private fun buka(r: Rekam): BunyiEmot {
        val hasil = FloatArray(r.panjang)
        var kira = 0
        var indeks = 0
        for (i in hasil.indices) {
            val b = isi[r.awal + i / 2].toInt() and 0xFF
            val kode = if (i % 2 == 0) b ushr 4 else b and 0xF
            val langkah = LANGKAH[indeks]
            var beda = langkah shr 3
            if (kode and 4 != 0) beda += langkah
            if (kode and 2 != 0) beda += langkah shr 1
            if (kode and 1 != 0) beda += langkah shr 2
            kira = (if (kode and 8 != 0) kira - beda else kira + beda).coerceIn(-32768, 32767)
            indeks = (indeks + GESER[kode and 7]).coerceIn(0, 88)
            hasil[i] = kira / 32768f
        }
        return BunyiEmot(hasil, laju / LAJU.toFloat())
    }

    /** Rekaman alat musik di laju campuran, pada nada [midi]. */
    private fun alat(nama: String, midi: Int? = null): FloatArray {
        val r = if (midi != null) sampel.terdekat(nama, midi) else sampel.ambil(nama)
        val langkah = if (midi != null) r.kecepatan(midi) else r.laju / LAJU.toDouble()
        return FloatArray(((r.data.size - 1) / langkah).toInt()) { i ->
            val p = i * langkah
            val n = p.toInt()
            r.data[n] + (r.data[n + 1] - r.data[n]) * (p - n).toFloat()
        }
    }

    /** Kerasnya disamakan dengan suara rekaman, dan selesai sebelum gambarnya hilang. */
    private fun samakan(d: FloatArray): FloatArray {
        val hasil = d.copyOf(min(d.size, (2.2f * LAJU).toInt()))
        val petak = LAJU / 50
        val keras = FloatArray(max(1, hasil.size / petak)) { n -> var j = 0f; for (i in n * petak until min(hasil.size, (n + 1) * petak)) j += hasil[i] * hasil[i]; sqrt(j / petak) }
        val batas = keras.max() * 0.25f
        val bunyi = keras.filter { it >= batas }
        val rata = sqrt(bunyi.sumOf { (it * it).toDouble() } / bunyi.size).toFloat()
        val kali = min(0.17f / rata, 0.88f / hasil.maxOf { abs(it) })
        val ekor = LAJU / 12
        for (i in hasil.indices) hasil[i] *= kali * min(1f, (hasil.size - i) / ekor.toFloat())
        return hasil
    }

    private fun rakit(e: Emot): FloatArray = with(Instrumen) {
        when (e) {
            // Jempol menancap di detik 0,42; lihat PelukisEmot.
            Emot.JEMPOL -> susun(
                Triple(luncur(260f, 620f, 0.2f, 0.3f), 0.18f, 0.8f), Triple(dum(200f, 90f, 0.16f), 0.42f, 0.7f),
                Triple(alat("marimba", 79), 0.42f, 0.8f), Triple(alat("marimba", 84), 0.52f, 0.9f), Triple(alat("lonceng", 96), 0.52f, 0.35f),
            )
            Emot.API -> susun(
                Triple(luncur(110f, 440f, 0.5f, 0.45f), 0f, 0.9f), Triple(dum(180f, 46f, 0.5f), 0.34f, 0.95f),
                *listOf(67, 72, 76, 79).mapIndexed { i, m -> Triple(alat("marimba", m), 0.36f + i * 0.09f, 0.75f) }.toTypedArray(),
                Triple(alas(floatArrayOf(261.6f, 329.6f, 392f, 523.25f), 1.1f), 0.6f, 0.5f), Triple(alat("lonceng", 96), 0.72f, 0.3f),
            )
            // Kacamata jatuh dan "klik", lalu petikan bas yang malas.
            Emot.SANTAI -> susun(
                Triple(luncur(720f, 300f, 0.36f, 0.3f), 0.12f, 0.7f), Triple(tok(1500f), 0.54f, 0.9f), Triple(tok(900f), 0.56f, 0.8f),
                Triple(basPetik(130.81f), 0.7f, 0.8f), Triple(basPetik(155.56f), 0.98f, 0.8f), Triple(basPetik(174.61f), 1.12f, 0.8f), Triple(basPetik(196f, 0.7f), 1.42f, 0.9f),
                Triple(alat("tepuk1"), 0.98f, 0.35f), Triple(alat("tepuk2"), 1.7f, 0.35f),
            )
            Emot.PUSING -> susun(
                *(0..6).map { i -> Triple(luncur(if (i % 2 == 0) 300f else 520f, if (i % 2 == 0) 520f else 300f, 0.3f, 0.3f), i * 0.26f, 0.8f - i * 0.05f) }.toTypedArray(),
                *(0..4).map { i -> Triple(alat("lonceng", listOf(91, 96, 93, 98, 91)[i]), 0.1f + i * 0.36f, 0.22f) }.toTypedArray(),
            )
            // Terompet malas yang turun, seukuran langkah siputnya.
            Emot.SIPUT -> susun(
                *listOf(67 to 0.1f, 65 to 0.55f, 63 to 1f).map { (m, t) -> Triple(alat("suling", m + 12), t, 0.55f) }.toTypedArray(),
                Triple(luncur(330f, 150f, 0.75f, 0.45f), 1.35f, 0.9f), Triple(dum(120f, 60f, 0.2f), 0.1f, 0.4f), Triple(dum(120f, 60f, 0.2f), 1f, 0.4f),
            )
            // Hentakan 2,4 kali per detik, sama dengan goyangannya.
            Emot.JOGET -> {
                val k = 1 / 2.4f
                susun(
                    *(0..4).map { i -> Triple(alat(if (i % 2 == 0) "bongoR1" else "bongoR2"), i * k, 0.9f) }.toTypedArray(),
                    *(0..3).map { i -> Triple(alat("bongoT1"), (i + 0.5f) * k, 0.7f) }.toTypedArray(),
                    *(0..3).map { i -> Triple(alat("bongoT2"), (i + 0.75f) * k, 0.5f) }.toTypedArray(),
                    *(0..1).map { i -> Triple(alat("tepuk1"), (i * 2 + 1) * k, 0.5f) }.toTypedArray(),
                    *listOf(76, 79, 81, 79, 76, 74, 76, 72, 72).mapIndexed { i, m -> Triple(alat("marimba", m), i * k / 2, 0.75f) }.toTypedArray(),
                )
            }
            // Telapaknya bertemu tiap 0,62 detik, pertama di detik 0,26.
            Emot.TEPUK -> susun(*(0..2).map { i -> Triple(alat("tepuk${i + 1}"), 0.26f + i * 0.62f, 0.95f) }.toTypedArray(), *(0..2).map { i -> Triple(dum(210f, 120f, 0.08f), 0.26f + i * 0.62f, 0.45f) }.toTypedArray())
            Emot.DADAH -> susun(
                Triple(alat("marimba", 79), 0.08f, 0.85f), Triple(alat("marimba", 76), 0.3f, 0.85f), Triple(alat("marimba", 72), 0.62f, 0.95f),
                Triple(alat("suling", 88), 0.62f, 0.3f), Triple(alat("lonceng", 91), 0.62f, 0.3f),
            )
            // Yang lainnya selalu ada rekamannya.
            else -> tok(900f)
        }
    }

    private companion object {
        val GESER = intArrayOf(-1, -1, -1, -1, 2, 4, 6, 8)
        val LANGKAH = intArrayOf(
            7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107, 118, 130,
            143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658, 724, 796, 876, 963, 1060, 1166, 1282,
            1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493,
            10442, 11487, 12635, 13899, 15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767,
        )
    }
}
