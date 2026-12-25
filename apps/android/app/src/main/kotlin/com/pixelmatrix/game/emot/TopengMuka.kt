package com.pixelmatrix.game.emot

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Raut yang dipasang ke muka pemain. Semua ukuran jarak dalam kotak muka.
 *
 * Kiri dan kanan selalu dari sisi yang melihat.
 */
class Raut {
    /** Seberapa jauh rahangnya turun. */
    var buka = 0f
    var lebarMulut = 10f
    /** Ujung mulut terangkat (senyum) atau turun kalau negatif. */
    var ujungKiri = 0f
    var ujungKanan = 0f
    var gigi = true
    var lidah = true
    /** Besar matanya dibanding aslinya, mendatar dan tegak. */
    var mataKiriX = 1f
    var mataKiriY = 1f
    var mataKananX = 1f
    var mataKananY = 1f
    /** Garis mata terpejam: 1 melengkung ke atas (^), -1 ke bawah (terpejam lelap), 0 tidak ada. */
    var pejamKiri = 0
    var pejamKanan = 0
    var alisNaik = 0f
    /** Positif: ujung dalamnya turun (marah). Negatif: naik (sedih). */
    var alisMiring = 0f
    /** 0 sampai 1, memerahnya muka. */
    var merah = 0f
}

/**
 * Menggerakkan muka pemain, kotak demi kotak.
 *
 * Mukanya tidak ditempeli mata atau mulut kartun: gambarnya sendiri yang ditarik.
 * Rahangnya turun bersama pipinya, matanya membesar atau menyipit, alisnya naik
 * turun, jadi orangnya tetap dikenali di tiap raut. Hasilnya tetap di kisi yang
 * sama, tidak pernah kabur.
 */
internal class TopengMuka(private val muka: MukaPixel) {
    private val isi = IntArray(LEBAR * TINGGI)
    private val hasil: Bitmap = Bitmap.createBitmap(LEBAR, TINGGI, Bitmap.Config.ARGB_8888)
    private val gelap = warnaTergelap()
    private val mulut = muka.barisMulut
    private val atasBibir = mulut - 7f

    /** Gambar setinggi [TINGGI]; bagian di bawah baris ke-64 hanya terisi saat rahangnya turun. */
    fun gambar(r: Raut): Bitmap {
        for (y in 0 until TINGGI) for (x in 0 until LEBAR) isi[y * LEBAR + x] = kotak(r, x, y)
        pejam(r, MukaPixel.MATA_KIRI, r.pejamKiri)
        pejam(r, MukaPixel.MATA_KANAN, r.pejamKanan)
        hasil.setPixels(isi, 0, LEBAR, 0, 0, LEBAR, TINGGI)
        return hasil
    }

    private fun kotak(r: Raut, kolom: Int, baris: Int): Int {
        val x = kolom + 0.5f
        val y = baris + 0.5f
        val dx = x - TENGAH
        val jauh = abs(dx)
        // ---- mulut dan rahang
        val pinggir = min(1f, jauh / r.lebarMulut)
        val angkat = (if (dx < 0) r.ujungKiri else r.ujungKanan)
        // Garis mulut melengkung mengikuti ujungnya, lalu pudar ke arah pipi.
        val garis = mulut - angkat * (if (jauh <= r.lebarMulut) pinggir * pinggir else halus(1f - (jauh - r.lebarMulut) / 9f))
        val celah = if (r.buka > 0.4f && jauh < r.lebarMulut) r.buka * sqrt(1f - pinggir * pinggir) else 0f
        if (celah > 0.45f && y > garis && y < garis + celah) return dalamMulut(r, x, y, garis, celah, pinggir)
        val dagu = r.buka * halus(1f - (jauh - 7f) / 19f)
        var ys = y
        if (y >= garis + celah) {
            // Di samping mulut, pipinya mulai tertarik dari lebih atas.
            val bawah = N + dagu
            ys = mulut + (y - garis - celah) / max(1f, bawah - garis - celah) * (N - mulut)
        } else if (y > atasBibir) {
            ys = atasBibir + (y - atasBibir) / max(1f, garis - atasBibir) * (mulut - atasBibir)
        }
        var xs = x
        // ---- alis
        for (sisi in 0..1) {
            val cx = if (sisi == 0) MukaPixel.MATA_KIRI else MukaPixel.MATA_KANAN
            val ex = (x - cx) / 11f
            val ey = (y - Y_ALIS) / 8.5f
            val d = ex * ex + ey * ey
            if (d < 1f) {
                val dalam = (if (sisi == 0) x - cx else cx - x) / 8f
                ys += (r.alisNaik - r.alisMiring * dalam) * halus(1f - sqrt(d))
            }
        }
        // ---- mata
        for (sisi in 0..1) {
            val sx = if (sisi == 0) r.mataKiriX else r.mataKananX
            val sy = if (sisi == 0) r.mataKiriY else r.mataKananY
            if (sx == 1f && sy == 1f) continue
            val cx = if (sisi == 0) MukaPixel.MATA_KIRI else MukaPixel.MATA_KANAN
            val ex = xs - cx
            val ey = ys - MukaPixel.Y_MATA
            val besar = max(1f, max(sx, sy))
            val d = sqrt((ex / (8.6f * min(besar, 1.35f))).let { it * it } + (ey / (6.4f * min(besar, 1.5f))).let { it * it })
            if (d >= 1f) continue
            val s = halus(d)
            xs = cx + ex * (1f / sx + (1f - 1f / sx) * s)
            ys = MukaPixel.Y_MATA + ey * (1f / sy + (1f - 1f / sy) * s)
        }
        val a = floor(xs).toInt()
        val b = floor(ys).toInt()
        if (a !in 0 until N || b !in 0 until N) return 0
        val warna = muka.kotak[b * N + a]
        if (warna == 0 || r.merah <= 0f) return warna
        val m = halus(1.35f - sqrt((dx / 19f).let { it * it } + ((ys - 38f) / 24f).let { it * it }) * 1.2f) * r.merah
        return campurWarna(warna, 0xFFE0322E.toInt(), m * 0.42f)
    }

    private fun dalamMulut(r: Raut, x: Float, y: Float, garis: Float, celah: Float, pinggir: Float): Int {
        val atas = y - garis
        val bawah = garis + celah - y
        if (atas < 1f || bawah < 1f || pinggir > 1f - 1.1f / r.lebarMulut) return 0xFF3A0B1E.toInt()
        if (r.gigi && atas < 1f + min(3f, celah * 0.34f) && pinggir < 0.86f) return if (abs(x - TENGAH) % 3f < 0.5f && atas > 2f) 0xFFE9DFDA.toInt() else 0xFFFFFFFF.toInt()
        if (r.lidah && celah > 4f && bawah < 1f + celah * 0.36f * (1f - pinggir * pinggir * 1.5f)) return if (bawah > celah * 0.36f) 0xFFFF8FB4.toInt() else 0xFFF0608F.toInt()
        return 0xFF6E1734.toInt()
    }

    /** Kelopak yang tertutup: matanya dilapis kulit di bawahnya, lalu diberi satu garis lengkung. */
    private fun pejam(r: Raut, cx: Float, arah: Int) {
        if (arah == 0) return
        val kulit = kulitBawahMata(cx)
        for (baris in 25..39) for (kolom in (cx - 8).toInt()..(cx + 7).toInt()) {
            val d = sqrt(((kolom + 0.5f - cx) / 7.6f).let { it * it } + ((baris + 0.5f - MukaPixel.Y_MATA) / 5.2f).let { it * it })
            val i = baris * LEBAR + kolom
            if (d < 1f && isi[i] != 0) isi[i] = campurWarna(isi[i], if (r.merah > 0f) campurWarna(kulit, 0xFFE0322E.toInt(), r.merah * 0.3f) else kulit, halus((1f - d) * 4f))
        }
        for (i in -6..6) {
            val naik = (1f - (i / 6f) * (i / 6f)) * 3.4f
            val y = if (arah > 0) MukaPixel.Y_MATA + 1.8f - naik else MukaPixel.Y_MATA - 1f + naik * 0.7f
            val kolom = (cx + i).roundToInt() - if (cx < TENGAH) 0 else 1
            for (t in 0..1) isi[(y.roundToInt() + t) * LEBAR + kolom] = gelap
        }
        // Bulu mata di ujung luarnya.
        if (arah < 0) { val luar = if (cx < TENGAH) -7 else 6; isi[(MukaPixel.Y_MATA - 1).toInt() * LEBAR + (cx + luar).toInt()] = gelap }
    }

    private fun kulitBawahMata(cx: Float): Int {
        var a = 0; var b = 0; var c = 0; var n = 0
        for (baris in 37..39) for (kolom in (cx - 5).toInt()..(cx + 4).toInt()) {
            val w = muka.kotak[baris * N + kolom]
            if (w == 0) continue
            a += (w ushr 16) and 0xFF; b += (w ushr 8) and 0xFF; c += w and 0xFF; n++
        }
        return if (n == 0) 0xFFD9A074.toInt() else (0xFF shl 24) or (a / n shl 16) or (b / n shl 8) or (c / n)
    }

    private fun warnaTergelap(): Int {
        val c = muka.kotak.filter { it != 0 }.minBy { ((it ushr 16) and 0xFF) * 3 + ((it ushr 8) and 0xFF) * 6 + (it and 0xFF) }
        return campurWarna(c, 0xFF1A0E14.toInt(), 0.5f)
    }

    private fun halus(v: Float): Float { val t = v.coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

    companion object {
        private const val N = MukaPixel.SISI
        const val LEBAR = N
        const val TINGGI = N + 16
        private const val TENGAH = 32f
        private const val Y_ALIS = 26f
    }
}
