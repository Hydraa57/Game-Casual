package com.pixelmatrix.game.emot

import android.content.res.AssetManager
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/** 468 titik muka MediaPipe; [isi] berisi x lalu y tiap titik. */
class Jala(val isi: FloatArray) {
    fun x(n: Int) = isi[n * 2]
    fun y(n: Int) = isi[n * 2 + 1]

    inline fun ubah(f: (Float, Float) -> Pair<Float, Float>): Jala {
        val h = FloatArray(isi.size)
        for (n in 0 until isi.size / 2) { val (a, b) = f(isi[n * 2], isi[n * 2 + 1]); h[n * 2] = a; h[n * 2 + 1] = b }
        return Jala(h)
    }

    /** Tengah mata kiri dan kanan. */
    val mataKiri get() = (x(33) + x(133)) / 2 to (y(33) + y(133)) / 2
    val mataKanan get() = (x(362) + x(263)) / 2 to (y(362) + y(263)) / 2

    companion object {
        /** Garis luar muka, berurutan. */
        internal val LUAR = intArrayOf(10, 338, 297, 332, 284, 251, 389, 356, 454, 323, 361, 288, 397, 365, 379, 378, 400, 377, 152, 148, 176, 149, 150, 136, 172, 58, 132, 93, 234, 127, 162, 21, 54, 103, 67, 109)
        /** Bagian bawahnya saja, dari kiri ke kanan. */
        internal val BAWAH = intArrayOf(234, 93, 132, 58, 172, 136, 150, 149, 176, 148, 152, 377, 400, 378, 379, 365, 397, 288, 361, 323, 454)
        internal val MATA = listOf(intArrayOf(33, 160, 159, 158, 133, 153, 145, 144), intArrayOf(362, 385, 386, 387, 263, 373, 374, 380))
        internal val BIBIR_LUAR = intArrayOf(61, 40, 37, 0, 267, 270, 291, 321, 314, 17, 84, 91)
        internal const val DAHI = 10
        internal const val DAGU = 152
        internal const val HIDUNG = 2
        internal const val BIBIR = 13
    }
}

/** Muka yang ditemukan di sebuah foto: letak kedua mata dan besar kotaknya, dalam pixel fotonya. */
class TemuanMuka(val xKiri: Float, val yKiri: Float, val xKanan: Float, val yKanan: Float, val sisi: Float, val yakin: Float)

/**
 * Mata yang mengenali muka di foto: mencari mukanya, menandai 468 titiknya, dan
 * memisahkan orangnya dari latar.
 *
 * Ketiga modelnya ada di dalam aplikasi dan dijalankan [Jaringan] di HP. Tidak
 * ada foto yang dikirim ke mana pun.
 */
class PembacaMuka(private val aset: AssetManager) {
    private val cari by lazy { aset.open("model/cari.bin").use(Jaringan::baca) }
    private val titik by lazy { aset.open("model/titik.bin").use(Jaringan::baca) }
    private val latar by lazy { aset.open("model/latar.bin").use(Jaringan::baca) }

    /** Muka kebanyakan orang, untuk foto yang titiknya tidak terbaca. */
    val rata: Jala by lazy {
        val b = ByteBuffer.wrap(aset.open("model/rata.bin").use { it.readBytes() })
        Jala(FloatArray(468 * 2) { (b.short.toInt() and 0xFFFF) / 65535f })
    }

    /** Semua muka di foto [w]x[h], yang paling besar dulu. */
    fun temukan(foto: IntArray, w: Int, h: Int): List<TemuanMuka> {
        val sisi = max(w, h).toFloat()
        val semua = lihat(foto, w, h, (w - sisi) / 2, (h - sisi) / 2, sisi).toMutableList()
        // Muka yang kecil di foto lebar baru terlihat kalau fotonya didekati.
        if (semua.isEmpty()) for (r in 0..2) for (k in 0..2) semua += lihat(foto, w, h, (w - sisi) / 2 + k * sisi / 4, (h - sisi) / 2 + r * sisi / 4, sisi / 2)
        val hasil = mutableListOf<TemuanMuka>()
        for (m in semua.sortedByDescending { it.yakin }) {
            val x = (m.xKiri + m.xKanan) / 2; val y = (m.yKiri + m.yKanan) / 2
            if (hasil.none { abs((it.xKiri + it.xKanan) / 2 - x) < it.sisi * 0.5f && abs((it.yKiri + it.yKanan) / 2 - y) < it.sisi * 0.5f }) hasil += m
        }
        return hasil.sortedByDescending { it.sisi }.take(4)
    }

    private fun lihat(foto: IntArray, w: Int, h: Int, x0: Float, y0: Float, sisi: Float): List<TemuanMuka> {
        val n = cari.lebar
        val (kotak1, kotak2, nilai1, nilai2) = cari.jalan(ambil(foto, w, h, x0, y0, sisi, n, 2f, -1f))
        val hasil = mutableListOf<TemuanMuka>()
        fun periksa(kotak: FloatArray, nilai: FloatArray, kisi: Int, per: Int) {
            for (i in nilai.indices) {
                val yakin = 1f / (1f + exp(-nilai[i].coerceIn(-50f, 50f)))
                if (yakin < 0.5f) continue
                val sel = i / per
                val ax = (sel % kisi + 0.5f) / kisi
                val ay = (sel / kisi + 0.5f) / kisi
                fun x(k: Int) = x0 + (kotak[i * 16 + k] / n + ax) * sisi
                fun y(k: Int) = y0 + (kotak[i * 16 + k] / n + ay) * sisi
                hasil += TemuanMuka(x(4), y(5), x(6), y(7), kotak[i * 16 + 2] / n * sisi, yakin)
            }
        }
        periksa(kotak1, nilai1, 16, 2)
        periksa(kotak2, nilai2, 8, 6)
        return hasil
    }

    /** Titik muka di potongan persegi [n]x[n] yang matanya kira-kira sudah di tempatnya; `null` kalau itu bukan muka. */
    fun jala(foto: IntArray, n: Int): Jala? {
        var cx = 0.5f; var cy = 0.6f; var s = 0.86f
        var hasil: Jala? = null
        // Yang kedua kali, bingkainya mengikuti titik yang sudah ketemu.
        repeat(2) {
            val m = titik.lebar
            val keluar = titik.jalan(ambil(foto, n, n, (cx - s / 2) * n, (cy - s / 2) * n, s * n, m, 1f, 0f))
            if (keluar.first { it.size == 1 }[0] < 2f) return null
            val t = keluar.first { it.size > 1 }
            val j = Jala(FloatArray(468 * 2) { i -> t[i / 2 * 3 + i % 2] / m * s + (if (i % 2 == 0) cx else cy) - s / 2 })
            hasil = j
            val x0 = Jala.LUAR.minOf(j::x); val x1 = Jala.LUAR.maxOf(j::x); val y0 = Jala.LUAR.minOf(j::y); val y1 = Jala.LUAR.maxOf(j::y)
            cx = (x0 + x1) / 2; cy = (y0 + y1) / 2; s = max(x1 - x0, y1 - y0) * 1.5f
        }
        return hasil
    }

    /** Seberapa yakin tiap petak bagian dari orangnya (0 sampai 1), diringkas ke [m]x[m]. */
    fun orang(foto: IntArray, n: Int, m: Int): FloatArray {
        val s = latar.lebar
        val u = latar.jalan(ambil(foto, n, n, 0f, 0f, n.toFloat(), s, 1f, 0f))[0]
        return FloatArray(m * m) { i ->
            val x0 = i % m * s / m; val x1 = max(x0 + 1, (i % m + 1) * s / m)
            val y0 = i / m * s / m; val y1 = max(y0 + 1, (i / m + 1) * s / m)
            var j = 0f
            for (y in y0 until y1) for (x in x0 until x1) j += u[y * s + x]
            j / ((x1 - x0) * (y1 - y0))
        }
    }

    /** Sebuah persegi dari foto, dikecilkan ke [m]x[m] dengan rata-rata; di luar fotonya hitam. */
    private fun ambil(foto: IntArray, w: Int, h: Int, x0: Float, y0: Float, sisi: Float, m: Int, kali: Float, tambah: Float): FloatArray {
        val hasil = FloatArray(m * m * 3)
        val u = sisi / m
        val cuplik = max(1, min(6, (u + 0.5f).toInt()))
        for (r in 0 until m) for (k in 0 until m) {
            var a = 0f; var b = 0f; var c = 0f
            for (j in 0 until cuplik) for (i in 0 until cuplik) {
                val fx = x0 + (k + (i + 0.5f) / cuplik) * u - 0.5f
                val fy = y0 + (r + (j + 0.5f) / cuplik) * u - 0.5f
                val ix = kotlin.math.floor(fx).toInt(); val iy = kotlin.math.floor(fy).toInt()
                if (ix < -1 || iy < -1 || ix >= w || iy >= h) continue
                val tx = fx - ix; val ty = fy - iy
                for (q in 0..3) {
                    val xx = ix + (q and 1); val yy = iy + (q shr 1)
                    if (xx < 0 || yy < 0 || xx >= w || yy >= h) continue
                    val p = foto[yy * w + xx]
                    val bobot = (if (q and 1 == 0) 1 - tx else tx) * (if (q < 2) 1 - ty else ty) * ((p ushr 24) / 255f)
                    a += ((p ushr 16) and 0xFF) * bobot; b += ((p ushr 8) and 0xFF) * bobot; c += (p and 0xFF) * bobot
                }
            }
            val o = (r * m + k) * 3
            val bagi = kali / (cuplik * cuplik * 255f)
            hasil[o] = a * bagi + tambah; hasil[o + 1] = b * bagi + tambah; hasil[o + 2] = c * bagi + tambah
        }
        return hasil
    }
}
