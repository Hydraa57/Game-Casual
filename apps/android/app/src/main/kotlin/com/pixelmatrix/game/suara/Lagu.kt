package com.pixelmatrix.game.suara

import kotlin.math.abs

/**
 * Lagu latar: 32 bar, C mayor, ditulis sebagai not lalu dirakit jadi daftar
 * bunyi per langkah (satu langkah = seperenam belas).
 *
 * Bentuknya A B A C. A pengaitnya: marimba dengan ketukan 3-3-2 yang memantul.
 * B melambung lewat suling, C bagian panggil-jawab yang menanjak balik ke A.
 * Nadanya berbagi tangga nada dengan bunyi klik benar di [KamusEfek], jadi
 * ketukan pemain ikut jadi bagian lagunya.
 */
class Lagu(sampel: Sampel) {
    /** Satu bunyi. [dari] = lapisan terendah yang membunyikannya, 0 = juga di menu. */
    class Bunyi(
        val data: FloatArray, val laju: Double, val keras: Float, val geser: Float,
        /** Panjang not dalam langkah; 0 = biarkan habis sendiri. */
        val panjang: Int,
        val dari: Int,
        /** Hanya di menu, untuk ketukan yang di permainan sudah diganti yang lebih ramai. */
        val menuSaja: Boolean = false,
    )

    val langkah: Array<Array<Bunyi>>

    private val rakitan = Array(PANJANG) { ArrayList<Bunyi>() }

    init {
        fun nada(alat: String, l: Int, midi: Int, keras: Float, geser: Float, panjang: Int, dari: Int, menuSaja: Boolean = false) {
            val r = sampel.terdekat(alat, midi)
            rakitan[l] += Bunyi(r.data, r.kecepatan(midi), keras, geser, panjang, dari, menuSaja)
        }
        fun pukul(nama: String, l: Int, keras: Float, geser: Float, dari: Int, menuSaja: Boolean = false) {
            val r = sampel.ambil(nama)
            rakitan[l] += Bunyi(r.data, r.laju.toDouble() / LAJU, keras, geser, 0, dari, menuSaja)
        }

        val genjreng = AKOR.mapValues { (_, a) -> genjreng(sampel, a.dawai, naik = false) to genjreng(sampel, a.dawai, naik = true) }
        val bas = HashMap<Int, FloatArray>()
        val kick = Instrumen.dum(150f, 50f, 0.2f, 0.95f)

        for (bar in 0 until BAR) {
            val o = bar * 16
            val bagian = bar / 8
            fun akor(d: Int) = AKOR.getValue(PROGRESI[bar].let { if (d >= 8) it.last() else it.first() })

            // Genjrengan dawai: bawah - bawah atas - atas bawah atas.
            for ((d, k) in GENJRENG) {
                val (turun, naik) = genjreng.getValue(PROGRESI[bar].let { if (d >= 8) it.last() else it.first() })
                rakitan[o + d] += Bunyi(if (k > 0) turun else naik, 1.0, abs(k) * 0.62f, 0.3f, 3, 0)
            }

            // Bas memantul. Bagian B melompat satu oktaf supaya terasa terbang.
            val pola = if (bagian == 1) BAS_LOMPAT else BAS
            for ((d, langkahNada, panjang) in pola) {
                val akar = akor(d).akar
                val midi = when (langkahNada) { 0 -> akar; 5 -> akar + 7; else -> akar + 12 }
                val data = bas.getOrPut(midi) { Instrumen.basPetik(frekuensi(midi)) }
                rakitan[o + d] += Bunyi(data, 1.0, if (d == 0) 0.54f else 0.43f, 0f, panjang, 0)
            }

            // Ketukan. Di menu cukup tepuk tangan ringan.
            pukul("tepuk1", o + 4, 0.4f, -0.1f, 0, menuSaja = true)
            pukul("tepuk2", o + 12, 0.42f, 0.1f, 0, menuSaja = true)
            pukul("kajon1", o, 0.72f, 0f, 1)
            pukul("kajonTepi", o, 0.2f, 0f, 1)
            pukul("kajon2", o + 8, 0.62f, 0f, 1)
            pukul("kajonTepi", o + 8, 0.16f, 0f, 1)
            pukul("kajon1", o + 11, 0.26f, 0f, 1)
            pukul("tepuk3", o + 4, 0.74f, -0.12f, 1)
            pukul("tepuk1", o + 12, 0.78f, 0.12f, 1)
            for ((d, r) in listOf(3 to "bongoT1", 6 to "bongoR1", 10 to "bongoT2", 11 to "bongoT1", 14 to "bongoR2")) {
                pukul(r, o + d, if (d % 2 == 0) 0.44f else 0.32f, -0.4f, 2)
            }
            for (d in intArrayOf(2, 6, 10, 14)) pukul("kayu", o + d, if (d % 8 == 6) 0.34f else 0.22f, 0.45f, 2)
            for (d in intArrayOf(0, 4, 8, 12)) rakitan[o + d] += Bunyi(kick, 1.0, 0.5f, 0f, 0, 3)
            // Ujung tiap delapan bar: isian pendek, penanda bagian baru mau masuk.
            if (bar % 8 == 7) for ((i, r) in listOf("bongoT1", "bongoT2", "bongoR1", "kajonTepi").withIndex()) {
                pukul(r, o + 12 + i, 0.34f + i * 0.05f, -0.4f + i * 0.2f, 1)
            }

            // Hiasan rapat saat combo tinggi.
            for (d in 0 until 16 step 2) {
                val n = akor(d).dawai
                nada("lonceng", o + d, n[(d / 2 * 3) % n.size] + 24, if (d % 4 == 0) 0.075f else 0.05f, 0.5f, 0, 4)
            }
        }

        // Bagian A dan C: marimba yang memegang lagu. Kali kedua A, lonceng ikut.
        for (bar in 0 until BAR) {
            val teks = when (bar / 8) { 0, 2 -> KAIT[bar % 8]; 3 -> JAWAB[bar % 8]; else -> null } ?: continue
            baris(bar * 16, teks) { l, midi, _ ->
                val akor = AKOR.getValue(PROGRESI[bar].let { if (l % 16 >= 8) it.last() else it.first() })
                val aksen = if (l % 16 == 0 || l % 16 == 6) 1f else 0.86f
                nada("marimba", l, midi, 0.54f * aksen, -0.12f, 0, 0)
                // Suara kedua: nada akor terdekat di bawahnya, minimal satu terts.
                val bawah = akor.dawai.flatMap { listOf(it, it - 12) }.filter { it <= midi - 3 }.max()
                nada("marimba", l, bawah, 0.3f * aksen, -0.3f, 0, if (bar / 8 == 2) 0 else 2)
                nada("lonceng", l, midi + 12, if (bar / 8 == 2) 0.17f else 0.15f, 0.25f, 0, if (bar / 8 == 2) 1 else 3)
            }
        }
        // Bagian B: suling di depan, marimba mengalun di belakangnya.
        for (bar in 8 until 16) {
            LAMBUNG[bar - 8]?.let { teks -> baris(bar * 16, teks) { l, midi, panjang -> nada("suling", l, midi, 0.2f, 0.08f, panjang, 0) } }
            if (bar == 15) {
                baris(bar * 16, "G4:1 A4:1 B4:1 C5:1 D5:1 E5:1 F5:1 G5:1 A5:2 B5:2 G5:4") { l, midi, _ -> nada("marimba", l, midi, 0.42f + (l % 16) * 0.015f, -0.12f, 0, 0) }
            } else {
                for (d in 0 until 16 step 2) {
                    val n = AKOR.getValue(PROGRESI[bar].let { if (d >= 8) it.last() else it.first() }).dawai
                    nada("marimba", bar * 16 + d, n[ALUN[d / 2]], if (d % 8 == 0) 0.4f else 0.3f, -0.15f, 0, 0)
                }
            }
        }
        // Combo 20+: suling menahan nada panjang di atas bagian A.
        for (bar in (0 until 8) + (16 until 24)) {
            baris(bar * 16, NAUNGAN[bar % 8]) { l, midi, panjang -> nada("suling", l, midi, 0.1f, 0.35f, panjang, 4) }
        }
        langkah = Array(PANJANG) { rakitan[it].toTypedArray() }
        rakitan.forEach { it.clear() }
    }

    private fun baris(mulai: Int, teks: String, bunyi: (langkah: Int, midi: Int, panjang: Int) -> Unit) {
        var l = mulai
        for (potong in teks.split(' ')) {
            val (nama, panjang) = potong.split(':')
            if (nama != "-") bunyi(l, midi(nama), panjang.toInt())
            l += panjang.toInt()
        }
        require(l == mulai + 16) { "bar ${mulai / 16} panjangnya ${l - mulai} langkah: $teks" }
    }

    class Akor(val akar: Int, val dawai: IntArray)

    companion object {
        const val BAR = 32
        const val PANJANG = BAR * 16

        fun frekuensi(midi: Int): Float = (440.0 * Math.pow(2.0, (midi - 69) / 12.0)).toFloat()

        private val NAMA = mapOf('C' to 0, 'D' to 2, 'E' to 4, 'F' to 5, 'G' to 7, 'A' to 9, 'B' to 11)
        fun midi(nama: String): Int = NAMA.getValue(nama[0]) + (nama.last().digitToInt() + 1) * 12

        val AKOR = mapOf(
            "C" to Akor(48, intArrayOf(67, 72, 76, 79)),
            "G" to Akor(43, intArrayOf(67, 71, 74, 79)),
            "Am" to Akor(45, intArrayOf(69, 72, 76, 81)),
            "F" to Akor(41, intArrayOf(69, 72, 77, 81)),
            "Em" to Akor(40, intArrayOf(67, 71, 76, 79)),
            "Dm" to Akor(38, intArrayOf(69, 74, 77, 81)),
        )
        val PROGRESI: List<List<String>> = listOf(
            "C", "G", "Am", "F", "C", "G", "F G", "C",
            "F", "G", "Em", "Am", "F", "G", "C", "G",
            "C", "G", "Am", "F", "C", "G", "F G", "C",
            "Am", "Em", "F", "C", "Dm", "Am", "F", "G",
        ).map { it.split(' ') }

        /** Langkah ke kerasnya; negatif berarti disapu ke atas. */
        private val GENJRENG = listOf(0 to 1f, 4 to 0.72f, 6 to -0.6f, 10 to -0.66f, 12 to 0.8f, 14 to -0.6f)

        /** Langkah, nada (0 akar, 5 kuint, 8 oktaf), panjang. */
        private val BAS = listOf(Triple(0, 0, 3), Triple(6, 0, 2), Triple(8, 5, 3), Triple(12, 8, 2), Triple(14, 5, 2))
        private val BAS_LOMPAT = listOf(
            Triple(0, 0, 2), Triple(2, 8, 1), Triple(4, 0, 2), Triple(6, 8, 1),
            Triple(8, 0, 2), Triple(10, 8, 1), Triple(12, 5, 2), Triple(14, 8, 1),
        )
        private val ALUN = intArrayOf(0, 1, 2, 3, 2, 1, 2, 1)

        val KAIT = listOf(
            "E5:3 G5:3 E5:2 C5:2 D5:2 E5:2 G5:2",
            "D5:3 G5:3 D5:2 B4:2 C5:2 D5:4",
            "C5:3 E5:3 A5:2 G5:2 E5:2 C5:2 D5:2",
            "C5:3 F5:3 E5:2 D5:2 C5:2 A4:2 -:2",
            "E5:3 G5:3 E5:2 C5:2 D5:2 E5:2 G5:2",
            "D5:3 G5:3 A5:2 B5:2 A5:2 G5:4",
            "A5:3 G5:3 F5:2 D5:3 E5:3 F5:2",
            "E5:3 G5:3 C6:4 -:2 G5:2 C6:2",
        )
        val LAMBUNG = listOf(
            "A6:4 C7:2 A6:2 G6:2 F6:2 A6:4",
            "B6:4 A6:2 G6:2 D6:4 G6:4",
            "G6:4 B6:2 G6:2 E6:4 G6:4",
            "A6:6 G6:2 E6:6 -:2",
            "F6:2 G6:2 A6:4 C7:4 A6:4",
            "B6:4 A6:2 G6:2 A6:2 B6:4 -:2",
            "C7:6 G6:2 E6:4 G6:4",
            "G6:6 -:10",
        )
        val JAWAB = listOf(
            "A4:2 C5:2 E5:2 C5:2 A5:3 G5:3 E5:2",
            "G4:2 B4:2 E5:2 B4:2 G5:3 E5:3 B4:2",
            "A4:2 C5:2 F5:2 C5:2 A5:3 G5:3 F5:2",
            "G4:2 C5:2 E5:2 G5:2 E5:4 -:4",
            "A4:2 D5:2 F5:2 D5:2 A5:3 F5:3 D5:2",
            "C5:2 E5:2 A5:2 E5:2 C6:3 A5:3 E5:2",
            "A5:2 F5:2 C5:2 F5:2 A5:2 C6:2 A5:2 F5:2",
            "G5:1 A5:1 B5:1 C6:1 B5:1 A5:1 G5:1 A5:1 B5:2 D6:2 G5:4",
        )
        private val NAUNGAN = listOf(
            "G6:12 -:4", "G6:8 D6:6 -:2", "E6:12 -:4", "F6:8 A6:6 -:2",
            "G6:12 -:4", "B6:8 G6:6 -:2", "A6:8 B6:8", "C7:12 -:4",
        )

        /** Empat dawai disapu cepat, disatukan jadi satu bunyi supaya hemat suara. */
        private fun genjreng(sampel: Sampel, nada: IntArray, naik: Boolean): FloatArray {
            val hasil = FloatArray((0.62f * LAJU).toInt())
            val urut = if (naik) nada.reversed() else nada.toList()
            for ((i, n) in urut.withIndex()) {
                val r = sampel.terdekat("dawai", n)
                val laju = r.kecepatan(n)
                val o = (i * (if (naik) 0.009f else 0.012f) * LAJU).toInt()
                val keras = 0.42f * (1f - i * 0.08f)
                for (j in 0 until hasil.size - o) {
                    val p = j * laju
                    val a = p.toInt()
                    if (a >= r.data.size - 1) break
                    val f = (p - a).toFloat()
                    hasil[o + j] += (r.data[a] + (r.data[a + 1] - r.data[a]) * f) * keras
                }
            }
            val ekor = LAJU / 10
            for (i in 0 until ekor) hasil[hasil.size - 1 - i] *= i / ekor.toFloat()
            return hasil
        }
    }
}
