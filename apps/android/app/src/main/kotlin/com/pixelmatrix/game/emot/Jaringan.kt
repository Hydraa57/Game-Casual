package com.pixelmatrix.game.emot

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Menjalankan satu jaringan saraf kecil, murni dengan Kotlin.
 *
 * Cukup untuk ketiga model di `assets/model` (lihat `alat/model-muka.py`), jadi
 * tidak perlu pustaka tambahan berukuran belasan MB. Semua angka disusun baris,
 * kolom, lalu kanal.
 */
internal class Jaringan private constructor(private val bentuk: Array<IntArray>, private val operasi: List<Operasi>, private val masukan: Int, private val keluaran: IntArray, private val w: FloatArray) {
    private class Operasi(val jenis: Int, val langkah: Int, val tepi: Boolean, val kh: Int, val kw: Int, val a: Int, val b: Int, val hasil: Int, val bobot: Int, val bias: Int)

    val tinggi get() = bentuk[masukan][0]
    val lebar get() = bentuk[masukan][1]

    // Di operasi mana tiap tensor terakhir dipakai; sesudah itu memorinya dilepas.
    private val terakhir = IntArray(bentuk.size) { -1 }.also { t -> operasi.forEachIndexed { i, o -> t[o.a] = i; if (o.b >= 0) t[o.b] = i }; keluaran.forEach { t[it] = Int.MAX_VALUE } }

    fun jalan(isi: FloatArray): List<FloatArray> {
        val t = arrayOfNulls<FloatArray>(bentuk.size)
        t[masukan] = isi
        operasi.forEachIndexed { i, o ->
            t[o.hasil] = hitung(o, t[o.a]!!, if (o.b >= 0) t[o.b] else null, terakhir[o.a] == i)
            if (terakhir[o.a] == i && o.a != o.hasil) t[o.a] = null
            if (o.b >= 0 && terakhir[o.b] == i) t[o.b] = null
        }
        return keluaran.map { t[it]!! }
    }

    private fun hitung(o: Operasi, x: FloatArray, y: FloatArray?, timpa: Boolean): FloatArray {
        val (ih, iw, ic) = bentuk[o.a]
        val (oh, ow, oc) = bentuk[o.hasil]
        // Yang bekerja per angka boleh menimpa masukannya kalau sudah tidak dipakai lagi.
        val h = if (timpa && o.jenis in PER_ANGKA) x else FloatArray(oh * ow * oc)
        when (o.jenis) {
            KONV -> if (o.kh == 1 && o.kw == 1 && o.langkah == 1) konvTitik(x, h, ih * iw, ic, oc, o) else konv(x, h, ih, iw, ic, oh, ow, oc, o)
            KONV_DALAM -> konvDalam(x, h, ih, iw, ic, oh, ow, o)
            PRELU -> { var i = 0; while (i < x.size) { for (c in 0 until ic) { val v = x[i + c]; h[i + c] = if (v < 0) v * w[o.bobot + c] else v }; i += ic } }
            RELU -> for (i in x.indices) h[i] = max(0f, x[i])
            HSWISH -> for (i in x.indices) { val v = x[i]; h[i] = v * min(6f, max(0f, v + 3f)) / 6f }
            SIGMOID -> for (i in x.indices) h[i] = 1f / (1f + exp(-x[i]))
            TAMBAH -> for (i in x.indices) h[i] = x[i] + y!![i]
            KALI -> { var i = 0; while (i < x.size) { for (c in 0 until ic) h[i + c] = x[i + c] * y!![c]; i += ic } }
            MAKS -> for (r in 0 until oh) for (k in 0 until ow) for (c in 0 until oc) {
                var v = Float.NEGATIVE_INFINITY
                for (dy in 0 until o.kh) for (dx in 0 until o.kw) v = max(v, x[((r * o.langkah + dy) * iw + k * o.langkah + dx) * ic + c])
                h[(r * ow + k) * oc + c] = v
            }
            RATA -> { var i = 0; while (i < x.size) { for (c in 0 until ic) h[c] += x[i + c]; i += ic }; for (c in 0 until ic) h[c] /= (ih * iw).toFloat() }
            LEBARKAN -> for (i in 0 until ih * iw) x.copyInto(h, i * oc, i * ic, (i + 1) * ic)
            BESARKAN -> besarkan(x, h, ih, iw, ic, oh, ow)
            KONV_BALIK -> for (r in 0 until ih) for (k in 0 until iw) for (dy in 0 until o.kh) for (dx in 0 until o.kw) for (c in 0 until oc) {
                var v = 0f
                val i = (r * iw + k) * ic
                val f = o.bobot + (dy * o.kw + dx) * ic * oc
                for (m in 0 until ic) v += x[i + m] * w[f + m * oc + c]
                h[((r * o.langkah + dy) * ow + k * o.langkah + dx) * oc + c] = v + w[o.bias + c]
            }
        }
        return h
    }

    private fun konvTitik(x: FloatArray, h: FloatArray, banyak: Int, ic: Int, oc: Int, o: Operasi) {
        val w = w
        for (p in 0 until banyak) {
            val i = p * ic
            val j = p * oc
            for (c in 0 until oc) h[j + c] = w[o.bias + c]
            for (m in 0 until ic) {
                val v = x[i + m]
                if (v == 0f) continue
                val f = o.bobot + m * oc
                for (c in 0 until oc) h[j + c] += v * w[f + c]
            }
        }
    }

    private fun tepi(masuk: Int, keluar: Int, o: Operasi, k: Int) = if (o.tepi) max(0, (keluar - 1) * o.langkah + k - masuk) / 2 else 0

    private fun konv(x: FloatArray, h: FloatArray, ih: Int, iw: Int, ic: Int, oh: Int, ow: Int, oc: Int, o: Operasi) {
        val w = w
        val py = tepi(ih, oh, o, o.kh)
        val px = tepi(iw, ow, o, o.kw)
        for (r in 0 until oh) for (k in 0 until ow) {
            val j = (r * ow + k) * oc
            for (c in 0 until oc) h[j + c] = w[o.bias + c]
            for (dy in 0 until o.kh) {
                val yy = r * o.langkah + dy - py
                if (yy !in 0 until ih) continue
                for (dx in 0 until o.kw) {
                    val xx = k * o.langkah + dx - px
                    if (xx !in 0 until iw) continue
                    val i = (yy * iw + xx) * ic
                    for (m in 0 until ic) {
                        val v = x[i + m]
                        val f = o.bobot + ((dy * o.kw + dx) * ic + m) * oc
                        for (c in 0 until oc) h[j + c] += v * w[f + c]
                    }
                }
            }
        }
    }

    private fun konvDalam(x: FloatArray, h: FloatArray, ih: Int, iw: Int, ic: Int, oh: Int, ow: Int, o: Operasi) {
        val w = w
        val py = tepi(ih, oh, o, o.kh)
        val px = tepi(iw, ow, o, o.kw)
        for (r in 0 until oh) for (k in 0 until ow) {
            val j = (r * ow + k) * ic
            for (c in 0 until ic) h[j + c] = w[o.bias + c]
            for (dy in 0 until o.kh) {
                val yy = r * o.langkah + dy - py
                if (yy !in 0 until ih) continue
                for (dx in 0 until o.kw) {
                    val xx = k * o.langkah + dx - px
                    if (xx !in 0 until iw) continue
                    val i = (yy * iw + xx) * ic
                    val f = o.bobot + (dy * o.kw + dx) * ic
                    for (c in 0 until ic) h[j + c] += x[i + c] * w[f + c]
                }
            }
        }
    }

    private fun besarkan(x: FloatArray, h: FloatArray, ih: Int, iw: Int, ic: Int, oh: Int, ow: Int) {
        for (r in 0 until oh) {
            val sy = max(0f, (r + 0.5f) * ih / oh - 0.5f)
            val y0 = sy.toInt(); val y1 = min(ih - 1, y0 + 1); val fy = sy - y0
            for (k in 0 until ow) {
                val sx = max(0f, (k + 0.5f) * iw / ow - 0.5f)
                val x0 = sx.toInt(); val x1 = min(iw - 1, x0 + 1); val fx = sx - x0
                val a = (y0 * iw + x0) * ic; val b = (y0 * iw + x1) * ic; val c = (y1 * iw + x0) * ic; val d = (y1 * iw + x1) * ic
                val j = (r * ow + k) * ic
                val wa = (1 - fy) * (1 - fx); val wb = (1 - fy) * fx; val wc = fy * (1 - fx); val wd = fy * fx
                for (m in 0 until ic) h[j + m] = x[a + m] * wa + x[b + m] * wb + x[c + m] * wc + x[d + m] * wd
            }
        }
    }

    companion object {
        private const val TANDA = 0x4E4D5031
        private const val KONV = 0
        private const val KONV_DALAM = 1
        private const val PRELU = 2
        private const val RELU = 3
        private const val HSWISH = 4
        private const val SIGMOID = 5
        private const val TAMBAH = 6
        private const val KALI = 7
        private const val MAKS = 8
        private const val RATA = 9
        private const val LEBARKAN = 10
        private const val BESARKAN = 11
        private const val KONV_BALIK = 12
        private val PER_ANGKA = PRELU..KALI

        fun baca(aliran: InputStream): Jaringan {
            val b = ByteBuffer.wrap(aliran.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
            require(b.int == TANDA)
            val bentuk = Array(b.short.toInt()) { IntArray(3) { b.short.toInt() } }
            val operasi = List(b.short.toInt()) {
                val s = IntArray(6) { b.get().toInt() }
                val t = IntArray(3) { b.short.toInt() }
                Operasi(s[0], s[1], s[2] == 1, s[3], s[4], t[0], t[1], t[2], b.int, b.int)
            }
            val masukan = b.short.toInt()
            val keluaran = IntArray(b.short.toInt()) { b.short.toInt() }
            return Jaringan(bentuk, operasi, masukan, keluaran, FloatArray(b.int) { setengah(b.short.toInt()) })
        }

        /** float16 ke float biasa. */
        private fun setengah(v: Int): Float {
            val pangkat = (v shr 10) and 0x1F
            val sisa = v and 0x3FF
            val tanda = if (v and 0x8000 != 0) -1f else 1f
            return if (pangkat == 0) tanda * sisa / 16777216f else Float.fromBits(((v and 0x8000) shl 16) or ((pangkat + 112) shl 23) or (sisa shl 13))
        }
    }
}
