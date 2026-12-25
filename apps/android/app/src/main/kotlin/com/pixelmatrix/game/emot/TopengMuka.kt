package com.pixelmatrix.game.emot

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Raut yang dipasang ke muka pemain. Semua ukuran jarak dalam kotak muka.
 *
 * Kiri dan kanan selalu dari sisi yang melihat.
 */
class Raut {
    /** Seberapa jauh rahangnya turun. */
    var buka = 0f
    /** Lebar mulutnya dibanding aslinya. */
    var lebar = 1f
    /**
     * Tinggi ujung mulut terhadap tengahnya: positif tersenyum, negatif cemberut,
     * kosong seperti fotonya. Dihitung dari lengkung aslinya, jadi foto yang sudah
     * tersenyum ditarik lebih jauh waktu menangis.
     */
    var ujungKiri: Float? = null
    var ujungKanan: Float? = null
    /** 0 tidak ada, 1 gigi atas, 2 gigi atas dan bawah. */
    var gigi = 1
    var lidah = true
    /** Panjang lidah yang dijulurkan, dan ke mana ujungnya mengibas. */
    var julur = 0f
    var kibas = 0f
    /** Besar matanya dibanding aslinya. */
    var besarKiri = 1f
    var besarKanan = 1f
    /** 0 terbuka seperti fotonya, 1 terpejam. */
    var pejamKiri = 0f
    var pejamKanan = 0f
    /** Pejamnya karena tertawa (kelopak bawahnya ikut naik), bukan karena terpejam lelap. */
    var pejamTawa = false
    var alisNaik = 0f
    /** Positif: ujung dalamnya turun (marah). Negatif: naik (sedih). */
    var alisMiring = 0f
    /** Pipi yang terangkat waktu tertawa. */
    var pipi = 0f
    /** 0 sampai 1, memerahnya muka. */
    var merah = 0f
    /** 0 muka seperti fotonya, 1 rautnya penuh. Emotnya mulai dari muka aslinya supaya orangnya dikenali dulu. */
    var kadar = 1f
}

/**
 * Menggerakkan muka pemain, kotak demi kotak.
 *
 * Tidak ada mata atau mulut kartun yang ditempel: bibir, kelopak, alis, pipi, dan
 * rahangnya sendiri yang ditarik, mengikuti titik-titik di [MukaPixel.titik].
 * Giginya pun gigi yang terlihat di fotonya, kalau ada. Hasilnya tetap di kisi
 * yang sama, tidak pernah kabur.
 */
internal class TopengMuka(private val muka: MukaPixel) {
    private val isi = IntArray(LEBAR * TINGGI)
    private val hasil: Bitmap = Bitmap.createBitmap(LEBAR, TINGGI, Bitmap.Config.ARGB_8888)
    private var terakhir = Float.NaN

    private fun x(i: Int) = muka.titik[i * 2]
    private fun y(i: Int) = muka.titik[i * 2 + 1]

    // ---- ukuran muka orangnya
    private val ujungX = floatArrayOf(x(MukaPixel.UJUNG_BIBIR), x(MukaPixel.UJUNG_BIBIR + 1))
    private val ujungY = floatArrayOf(y(MukaPixel.UJUNG_BIBIR), y(MukaPixel.UJUNG_BIBIR + 1))
    private val tengahX = (ujungX[0] + ujungX[1]) / 2
    private val setengahMulut = max(4f, (ujungX[1] - ujungX[0]) / 2)
    private val mulutY = (ujungY[0] + ujungY[1]) / 2
    private val rahangX = (x(MukaPixel.RAHANG) + x(MukaPixel.RAHANG + 2)) / 2
    private val setengahRahang = max(12f, (x(MukaPixel.RAHANG + 2) - x(MukaPixel.RAHANG)) / 2)
    private val hidungY = min(y(MukaPixel.HIDUNG), mulutY - 3f)
    private val dagu = max(y(MukaPixel.RAHANG + 1), mulutY + 5f)
    private val bibirAtas = IntArray(5) { MukaPixel.BIBIR_ATAS + it }
    private val bibirBawah = intArrayOf(MukaPixel.BIBIR_ATAS, MukaPixel.BIBIR_BAWAH, MukaPixel.BIBIR_BAWAH + 1, MukaPixel.BIBIR_BAWAH + 2, MukaPixel.BIBIR_ATAS + 4)
    private val belahan = (y(bibirAtas[2]) + y(bibirBawah[2])) / 2
    /** Mulutnya terbuka di fotonya, jadi gigi aslinya terlihat. */
    private val gigiAsli = y(bibirBawah[2]) - y(bibirAtas[2]) > 2.2f
    private val mata = arrayOf(Mata(MukaPixel.ATAS_KIRI, MukaPixel.BAWAH_KIRI, MukaPixel.ALIS_KIRI, true), Mata(MukaPixel.ATAS_KANAN, MukaPixel.BAWAH_KANAN, MukaPixel.ALIS_KANAN, false))
    /** Terang kulitnya, 0 sampai 1: gigi dan lidahnya ikut cahaya di fotonya. */
    private val terang = terangKulit()

    private inner class Mata(atas: Int, bawah: Int, alis: Int, val kiri: Boolean) {
        val x = (x(atas) + x(atas + 4)) / 2
        val lebar = max(3f, abs(x(atas + 4) - x(atas)) / 2)
        val y = (y(atas + 2) + y(bawah + 1)) / 2
        val sudutY = (y(atas) + y(atas + 4)) / 2
        val buka = max(3f, y(bawah + 1) - y(atas + 2))
        val garisAtas = Lengkung(FloatArray(5) { x(atas + it) }, FloatArray(5) { y(atas + it) })
        val garisBawah = Lengkung(floatArrayOf(x(atas), x(bawah), x(bawah + 1), x(bawah + 2), x(atas + 4)), floatArrayOf(y(atas), y(bawah), y(bawah + 1), y(bawah + 2), y(atas + 4)))
        val garisAlis = Lengkung(FloatArray(3) { x(alis + it) }, FloatArray(3) { y(alis + it) })
        val alisX = (x(alis) + x(alis + 2)) / 2
        val alisLebar = max(4f, abs(x(alis + 2) - x(alis)) / 2)
        /** Warna bulu matanya, dari garis kelopak atasnya. */
        val bulu: Int = run {
            var c = 0; var paling = Float.MAX_VALUE
            for (i in 1..3) for (dy in -1..1) {
                val w = warna(x(atas + i).toInt(), Math.round(y(atas + i)) + dy)
                if (w != 0 && terangnya(w) < paling) { paling = terangnya(w); c = w }
            }
            campurWarna(if (c == 0) 0xFF3A2620.toInt() else c, 0xFF000000.toInt(), 0.45f)
        }
    }

    // ---- per frame, supaya tidak ada yang dibuat ulang tiap kali
    private val dorongX = FloatArray(4); private val dorongY = FloatArray(4)
    private val arahX = FloatArray(4); private val arahY = FloatArray(4)
    private val luas = FloatArray(4)
    private var banyakDorong = 0
    private var gx = 0f; private var gy = 0f
    private val px = FloatArray(5); private val py = FloatArray(5)
    private val garisGigi = Lengkung(FloatArray(5), FloatArray(5)); private val garisBibir = Lengkung(FloatArray(5), FloatArray(5))
    private val jauh = FloatArray(LEBAR); private val celah = FloatArray(LEBAR); private val turun = FloatArray(LEBAR); private val pangkal = FloatArray(LEBAR)

    /**
     * Gambar setinggi [TINGGI]; di bawah baris ke-96 hanya terisi saat rahangnya turun.
     * Selama [t] belum maju sepertiga puluh detik, gambar yang tadi dipakai lagi.
     */
    fun gambar(r: Raut, t: Float = Float.NaN): Bitmap {
        if (abs(t - terakhir) < 1f / 32) return hasil
        terakhir = t
        lukis(r)
        hasil.setPixels(isi, 0, LEBAR, 0, 0, LEBAR, TINGGI)
        return hasil
    }

    private fun dorong(x: Float, y: Float, dx: Float, dy: Float, sebar: Float) {
        val i = banyakDorong++
        dorongX[i] = x; dorongY[i] = y; arahX[i] = dx; arahY[i] = dy; luas[i] = 1f / (6f * sebar * sebar)
    }

    /** Ke mana titik ini terdorong; hasilnya di [gx] dan [gy]. */
    private fun geser(x: Float, y: Float) {
        gx = 0f; gy = 0f
        for (i in 0 until banyakDorong) {
            val a = x - dorongX[i]; val b = y - dorongY[i]
            val d = 1f - (a * a + b * b) * luas[i]
            if (d <= 0f) continue
            val w = d * d * d
            gx += arahX[i] * w; gy += arahY[i] * w
        }
    }

    private fun pindahkan(titik: IntArray, ke: Lengkung) {
        for (i in 0..4) { geser(x(titik[i]), y(titik[i])); px[i] = x(titik[i]) + gx; py[i] = y(titik[i]) + gy }
        ke.pasang(px, py)
    }

    private fun lukis(r: Raut) {
        val q = r.kadar.coerceIn(0f, 1f)
        val buka = (r.buka * q).coerceIn(0f, 22f)
        // ---- ujung mulut dan pipi
        banyakDorong = 0
        val melar = setengahMulut * (r.lebar - 1f) * q
        for (s in 0..1) {
            val mau = if (s == 0) r.ujungKiri else r.ujungKanan
            val naik = if (mau == null) 0f else (mau - (belahan - ujungY[s])).coerceIn(-9.5f, 7f) * q
            dorong(ujungX[s], ujungY[s], if (s == 0) -melar else melar, -naik, setengahMulut * 0.62f)
        }
        if (r.pipi > 0f) for (m in mata) dorong(m.x + (m.x - tengahX) * 0.12f, hidungY - 3f, 0f, -r.pipi * q, 7.5f)
        pindahkan(bibirAtas, garisGigi)
        pindahkan(bibirBawah, garisBibir)
        val kiri = garisBibir.awal; val kanan = garisBibir.akhir
        val pusat = (kiri + kanan) / 2
        val setengah = max(2f, (kanan - kiri) / 2)
        for (k in 0 until LEBAR) {
            val x = k + 0.5f
            val u = abs(x - pusat) / setengah
            jauh[k] = u
            val c = if (u < 1f) buka * sqrt(1f - u * u * sqrt(u)) else 0f
            celah[k] = if (c < 0.5f) 0f else c
            turun[k] = buka * halus(1f - (abs(x - rahangX) - setengahRahang * 0.3f) / (setengahRahang * 0.66f))
            // Di samping mulut, rahangnya mulai turun dari makin atas ke arah pipi.
            pangkal[k] = garisBibir.di(x) - halus((u - 1f).coerceIn(0f, 3f) * setengah / (setengahRahang * 0.55f)) * (mulutY - hidungY)
        }
        val tawa = r.pejamTawa
        for (baris in 0 until TINGGI) for (kolom in 0 until LEBAR) {
            val x = kolom + 0.5f
            val y = baris + 0.5f
            val i = baris * LEBAR + kolom
            // ---- rahang
            val lubang = celah[kolom]
            val p = pangkal[kolom]
            if (lubang > 0f) {
                val bibir = garisBibir.di(x)
                if (y > bibir && y < bibir + lubang) { isi[i] = dalamMulut(r, x, y - bibir, lubang, pusat, setengah, jauh[kolom]); continue }
            }
            var xs = x
            var ys = y
            if (buka > 0f && y > p + lubang) {
                val akhir = max(dagu, p + 4f)
                val jatuh = turun[kolom]
                val t = (y - p - lubang) / max(1f, akhir + jatuh - p - lubang)
                ys = if (t < 1f) p + t * (akhir - p) else y - jatuh
            }
            // ---- ujung mulut dan pipi: dicari titik asal yang terdorong ke sini
            if (banyakDorong > 0) {
                val x0 = xs; val y0 = ys
                geser(x0, y0)
                if (gx != 0f || gy != 0f) { geser(x0 - gx, y0 - gy); xs = x0 - gx; ys = y0 - gy }
            }
            // ---- mata, lalu alis di atasnya
            var garisBulu = 0f
            var bulu = 0
            for (m in mata) {
                if (abs(xs - m.x) > m.lebar * 2.4f || ys > m.y + 14f || ys < m.y - 30f) continue
                val besar = 1f + ((if (m.kiri) r.besarKiri else r.besarKanan) - 1f) * q
                if (besar != 1f) {
                    val a = xs - m.x; val b = (ys - m.y) * 1.12f
                    val jari = m.lebar * (1.25f + 0.45f * besar)
                    val d = sqrt(a * a + b * b) / jari
                    if (d < 1f) { val z = 1f / besar + (1f - 1f / besar) * halus(d); xs = m.x + a * z; ys = m.y + (ys - m.y) * z }
                }
                val pejam = ((if (m.kiri) r.pejamKiri else r.pejamKanan) * q).coerceIn(0f, 1f)
                val v = abs(xs - m.x) / m.lebar
                if (pejam > 0f && v < 1.28f) {
                    val tepi = halus((1.28f - v) / 0.28f)
                    val u = m.garisAtas.di(xs)
                    val l = max(m.garisBawah.di(xs), u + 0.5f)
                    // Tempat kedua kelopaknya bertemu: di tengah waktu tertawa, di bawah waktu terpejam.
                    val temu = if (tawa) u + (l - u) * 0.42f - m.buka * 0.22f * max(0f, 1f - v * v) else u + (l - u) * 0.92f
                    val atas = u + (temu - u) * pejam
                    val bawah = l + (temu - l) * pejam
                    val lipat = m.buka * 1.25f
                    val y0 = ys
                    if (y0 <= atas && y0 > u - lipat) ys += (u - lipat + (y0 - u + lipat) / max(0.1f, atas - u + lipat) * lipat - y0) * tepi
                    else if (y0 >= bawah && y0 < l + lipat) ys += (l + lipat - (l + lipat - y0) / max(0.1f, l + lipat - bawah) * lipat - y0) * tepi
                    // Bulu matanya menebal begitu kelopaknya hampir rapat.
                    if (pejam > 0.5f) {
                        val w = (1.4f - abs(y0 - atas + 0.2f)).coerceIn(0f, 1f) * halus((1.12f - v) / 0.2f) * halus((pejam - 0.5f) * 2f) * 0.9f
                        if (w > garisBulu) { garisBulu = w; bulu = m.bulu }
                    }
                }
                val lebarAlis = halus(1.5f - abs(xs - m.alisX) / m.alisLebar)
                if (lebarAlis > 0f) {
                    val alis = m.garisAlis.di(xs)
                    val ruang = max(2f, min(m.garisAtas.di(xs), m.sudutY) - 1f - alis)
                    val w = lebarAlis * if (ys < alis) halus(1f - (alis - ys) / (m.alisLebar * 1.25f)) else halus(1f - (ys - alis) / ruang)
                    if (w > 0f) {
                        val dalam = ((if (m.kiri) xs - m.alisX else m.alisX - xs) / m.alisLebar).coerceIn(-1f, 1f)
                        ys += ((r.alisNaik - r.alisMiring * dalam) * q).coerceIn(-0.62f * ruang, 0.62f * ruang) * w
                    }
                }
            }
            var c = warna(floor(xs).toInt(), floor(ys).toInt())
            if (c != 0) {
                if (garisBulu > 0f) c = campurWarna(c, bulu, garisBulu)
                if (r.merah > 0f) c = merahkan(c, x, ys, r.merah * q)
            }
            isi[i] = c
        }
        if (r.julur * q > 1f) julurkan(r, r.julur * q, pusat, setengah, garisBibir.di(tengahX) + buka * 0.55f)
    }

    private fun warna(a: Int, b: Int) = if (a in 0 until N && b in 0 until N) muka.kotak[b * N + a] else 0

    /** Memerah dengan mengurangi hijau dan birunya, jadi bayangan dan raut kulitnya tetap ada. */
    private fun merahkan(c: Int, x: Float, y: Float, kuat: Float): Int {
        val a = (x - rahangX) / (setengahRahang * 1.05f)
        val b = (y - (mata[0].y + mulutY) / 2) / max(10f, dagu - mata[0].y)
        val m = halus(1.5f - 1.3f * sqrt(a * a + b * b)) * kuat
        if (m <= 0f) return c
        val r = (c ushr 16) and 0xFF; val g = (c ushr 8) and 0xFF; val u = c and 0xFF
        return rgb(r + (r * 0.06f + 10f) * m, g - g * 0.28f * m, u - u * 0.32f * m)
    }

    /** Isi mulut yang terbuka: gelap di dalam, gigi menempel di bibirnya, lidah di dasar. [dalam] diukur dari bibir atas. */
    private fun dalamMulut(r: Raut, x: Float, dalam: Float, celah: Float, pusat: Float, setengah: Float, u: Float): Int {
        val sisa = celah - dalam
        val cahaya = 0.45f + 0.6f * terang
        val putih = (0.62f + 0.56f * terang).coerceIn(0.78f, 1f)
        val f = halus(dalam / celah) * 0.8f
        var terbayang = 0.55f
        var a = (58f + 54f * f) * cahaya; var b = (14f + 16f * f) * cahaya; var c = (22f + 18f * f) * cahaya
        if (r.lidah && u < 0.82f) {
            val puncak = celah * (0.62f + 0.3f * (u / 0.8f) * (u / 0.8f))
            if (dalam > puncak) {
                val z = (1.08f - 0.35f * ((dalam - puncak) / max(1f, celah * 0.38f)).coerceIn(0f, 1f)) * (1f - 0.16f * max(0f, 1f - abs(x - pusat) / 1.6f)) * cahaya
                a = 206f * z; b = 92f * z; c = 98f * z
            }
        }
        fun gigi(tinggi: Float, jarak: Float, lebar: Float, geser: Float, redup: Float) {
            if (jarak >= tinggi) return
            val sela = abs((x - pusat) / (setengah * lebar) + geser).let { val s = it % 1f; min(s, 1f - s) }
            val z = (1f - 0.1f * jarak / max(0.5f, tinggi) - 0.2f * u * u - (if (sela < 0.1f) 0.045f else 0f)) * putih * redup
            a = 252f * z; b = 246f * z; c = 234f * z
            terbayang = 0.22f
        }
        if (r.gigi >= 1 && !gigiAsli && u < 0.86f) gigi(min(setengah * 0.3f, celah * 0.42f) * min(1f, 1.15f - u * u * u), dalam, 0.26f, 0f, 1f)
        if (r.gigi >= 2 && u < 0.82f) gigi(min(setengah * 0.26f, celah * 0.36f) * min(1f, 1.1f - u * u * u), sisa, 0.22f, 0.5f, 0.95f)
        // Pinggirnya gelap, seperti bayangan bibirnya.
        val tepi = 1f - terbayang * (1f - (min(dalam, sisa) / 1.3f).coerceIn(0f, 1f))
        return rgb(a * tepi, b * tepi, c * tepi)
    }

    private fun julurkan(r: Raut, panjang: Float, pusat: Float, setengah: Float, atas: Float) {
        val cahaya = 0.62f + 0.5f * terang
        for (baris in max(0, atas.toInt())..min(TINGGI - 1, (atas + panjang + 2f).toInt())) {
            val f = (baris + 0.5f - atas) / panjang
            if (f <= 0f) continue
            val tengah = pusat + r.kibas * min(1f, f) * sqrt(min(1f, f))
            val penuh = setengah * 0.62f * (1f - 0.1f * f)
            val bulat = penuh / panjang
            val lebar = if (f >= 1f) 0f else if (f > 1f - bulat) penuh * sqrt(max(0f, 1f - ((f - 1f + bulat) / bulat).let { it * it })) else penuh
            for (kolom in max(0, (tengah - penuh - 2f).toInt())..min(LEBAR - 1, (tengah + penuh + 2f).toInt())) {
                val d = abs(kolom + 0.5f - tengah)
                val i = baris * LEBAR + kolom
                if (d < lebar) {
                    val u = d / max(0.5f, lebar)
                    var z = 1.1f - 0.34f * u * u - 0.16f * max(0f, 1f - f * 3f)
                    z *= 1f - 0.22f * max(0f, 1f - d / 1.6f) * (1.15f - f).coerceIn(0f, 1f)
                    val a = (kolom + 0.5f - tengah + lebar * 0.45f) / 2.6f; val b = (f - 0.62f) / 0.26f
                    val kilau = 0.35f * max(0f, 1f - a * a - b * b)
                    isi[i] = rgb((222f * z + (255f - 222f * z) * kilau) * cahaya, (96f * z + (255f - 96f * z) * kilau) * cahaya, (108f * z + (255f - 108f * z) * kilau) * cahaya)
                } else if (d < lebar + 1.1f && f < 1f + 1.2f / panjang && (f < 1f || d < penuh * 0.6f)) {
                    isi[i] = campurWarna(if (isi[i] == 0) 0xFF2A174F.toInt() else isi[i], 0xFF3C0E18.toInt(), 0.55f)
                }
            }
        }
    }

    private fun terangKulit(): Float {
        var j = 0f; var n = 0
        for (b in hidungY.toInt()..mulutY.toInt()) for (a in (tengahX - 8f).toInt()..(tengahX + 8f).toInt()) { val c = warna(a, b); if (c != 0) { j += terangnya(c); n++ } }
        return if (n == 0) 0.6f else j / n / 255f
    }

    companion object {
        private const val N = MukaPixel.SISI
        const val LEBAR = N
        const val TINGGI = N + 24

        private fun terangnya(c: Int) = ((c ushr 16) and 0xFF) * 0.299f + ((c ushr 8) and 0xFF) * 0.587f + (c and 0xFF) * 0.114f
        private fun rgb(r: Float, g: Float, b: Float) = (0xFF shl 24) or (r.toInt().coerceIn(0, 255) shl 16) or (g.toInt().coerceIn(0, 255) shl 8) or b.toInt().coerceIn(0, 255)
        private fun halus(v: Float): Float { val t = v.coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
    }
}

/** Garis mulus lewat beberapa titik, sudah dihitung untuk tiap kolom; datar di luar ujungnya. */
internal class Lengkung(x: FloatArray, y: FloatArray) {
    private val isi = FloatArray(MukaPixel.SISI + 1)
    private val banyak = x.size
    private val px = FloatArray(banyak); private val py = FloatArray(banyak); private val miring = FloatArray(banyak)
    val awal get() = px[0]
    val akhir get() = px[banyak - 1]

    init { pasang(x, y) }

    fun pasang(x: FloatArray, y: FloatArray) {
        // Titiknya datang dari luar, jadi urutannya dipastikan dulu.
        for (i in 0 until banyak) { px[i] = if (i == 0) x[0] else max(x[i], px[i - 1] + 0.05f); py[i] = y[i] }
        for (i in 0 until banyak) { val a = max(0, i - 1); val b = min(banyak - 1, i + 1); miring[i] = (py[b] - py[a]) / (px[b] - px[a]) }
        var i = 0
        for (k in isi.indices) {
            val v = k.toFloat().coerceIn(px[0], px[banyak - 1])
            while (i < banyak - 2 && v > px[i + 1]) i++
            val h = px[i + 1] - px[i]
            val t = (v - px[i]) / h
            val t2 = t * t; val t3 = t2 * t
            isi[k] = (2 * t3 - 3 * t2 + 1) * py[i] + (t3 - 2 * t2 + t) * h * miring[i] + (3 * t2 - 2 * t3) * py[i + 1] + (t3 - t2) * h * miring[i + 1]
        }
    }

    fun di(x: Float): Float {
        val v = x.coerceIn(0f, MukaPixel.SISI - 0.001f)
        val i = v.toInt()
        return isi[i] + (isi[i + 1] - isi[i]) * (v - i)
    }
}
