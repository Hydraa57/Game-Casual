package com.pixelmatrix.game.papan

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import com.pixelmatrix.engine.Cell
import com.pixelmatrix.engine.Pixel
import com.pixelmatrix.engine.PixelColor
import com.pixelmatrix.game.gambar.PolaPixel
import com.pixelmatrix.game.gambar.campur
import com.pixelmatrix.game.gambar.denganAlpha
import com.pixelmatrix.game.gambar.terang
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Apa yang harus digambar papan. Dipenuhi mesin solo, duel, dan match online. */
interface SumberPapan {
    val ukuran: Int
    val pixels: List<Pixel>
    /** Umur pixel dalam ms dan sisa umurnya 0..1. */
    fun umur(p: Pixel): Float
    fun sisa(p: Pixel): Float
    fun sembunyikanSimbol(p: Pixel): Boolean
    /** Terisi selama babak "ingat pola"; papannya lalu digambar sebagai sembilan petak besar. */
    val petak: PetakPola? get() = null
}

/** Sembilan petak 2x2 sel dengan sela satu sel, dan nyalanya masing-masing. */
class PetakPola {
    val nyala = FloatArray(9)
    var warna = 0

    fun redupkan(dt: Float) { for (i in nyala.indices) nyala[i] = max(0f, nyala[i] - dt * 4.5f) }
}

/**
 * Seluruh efek papan, dalam satuan SEL (bukan pixel layar), jadi tidak peduli
 * sebesar apa papannya digambar.
 *
 * Idenya: papannya sendiri yang bereaksi. Klaim menyalakan sel-sel di sekitarnya
 * seperti riak air, naik level menyapu pelangi, hitung mundur ditulis papannya
 * dengan sel yang menyala. Semua larik dialokasikan sekali di awal.
 */
class EfekPapan(private val n: Int) {
    var kurangiGerak = false

    // ---- riak ----
    private class Riak { var hidup = false; var x = 0f; var y = 0f; var t = 0f; var warna = 0; var kuat = 0f; var cepat = 0f }
    private val riak = Array(10) { Riak() }
    private var riakBerikut = 0

    // ---- partikel ----
    private val pMaks = 420
    private val px = FloatArray(pMaks)
    private val py = FloatArray(pMaks)
    private val pvx = FloatArray(pMaks)
    private val pvy = FloatArray(pMaks)
    private val pUmur = FloatArray(pMaks)
    private val pMaksUmur = FloatArray(pMaks)
    private val pBesar = FloatArray(pMaks)
    private val pPutar = FloatArray(pMaks)
    private val pVPutar = FloatArray(pMaks)
    private val pBerat = FloatArray(pMaks)
    private val pWarna = IntArray(pMaks)
    private var pBerikut = 0

    // ---- teks melayang ----
    private class Teks { var hidup = false; var isi = ""; var x = 0f; var y = 0f; var t = 0f; var lama = 0f; var warna = 0; var besar = 0f }
    private val teks = Array(14) { Teks() }
    private var teksBerikut = 0

    // ---- ubin yang sedang pergi (diklaim, pudar, atau runtuh) ----
    private class Pergi {
        var bitmap: Bitmap? = null
        var x = 0f; var y = 0f; var t = 0f; var lama = 0f
        var vx = 0f; var vy = 0f; var putar = 0f; var vPutar = 0f
        var gaya = 0
    }
    private val pergi = Array(28) { Pergi() }
    private var pergiBerikut = 0

    // ---- cap avatar (main bareng) ----
    private class Cap { var hidup = false; var isi = ""; var x = 0f; var y = 0f; var t = 0f; var saya = false }
    private val cap = Array(12) { Cap() }
    private var capBerikut = 0

    // ---- ubin yang digeleng karena salah ketuk ----
    private val gelengId = arrayOfNulls<String>(6)
    private val gelengT = FloatArray(6)
    private var gelengBerikut = 0

    /** Posisi tampil tiap pixel; mengejar sel aslinya saat papan diacak. */
    private val tampilX = HashMap<String, Float>()
    private val tampilY = HashMap<String, Float>()

    var guncang = 0f
        private set
    private var guncangT = 0f
    var kilat = 0f
        private set
    var warnaKilat = 0
        private set
    private var pelangi = -1f
    private var sapuan = -1f
    private var warnaSapuan = 0
    private var pola: PolaPixel? = null
    private var polaT = 0f
    private var polaLama = 1f
    private var warnaPola = 0
    /** Sisa jeda dramatis sesudah bom, dalam detik. */
    var henti = 0f
        private set
    var jam = 0f
        private set
    /** 0..1, tepi merah saat nyawa tinggal satu. */
    var bahaya = 0f
    /** 0..1+, dari combo; menyalakan lampu bingkai. */
    var energi = 0f
    private var energiHalus = 0f
    var demam = false
    private var demamHalus = 0f

    private val acak = Random(5)

    // ------------------------------------------------------------ pemicu

    fun riak(x: Float, y: Float, warna: Int, kuat: Float, cepat: Float = 9f) {
        val r = riak[riakBerikut]
        riakBerikut = (riakBerikut + 1) % riak.size
        r.hidup = true; r.x = x; r.y = y; r.t = 0f; r.warna = warna; r.kuat = kuat; r.cepat = cepat
    }

    private fun partikel(x: Float, y: Float, warna: Int, jumlah: Int, cepat: Float, besar: Float, berat: Float = 14f, naik: Float = 2.5f, lama: Float = 0.6f) {
        if (kurangiGerak) return
        repeat(jumlah) {
            val i = pBerikut
            pBerikut = (pBerikut + 1) % pMaks
            val sudut = acak.nextFloat() * 2 * PI.toFloat()
            val v = cepat * (0.35f + acak.nextFloat() * 0.75f)
            px[i] = x + cos(sudut) * 0.18f
            py[i] = y + sin(sudut) * 0.18f
            pvx[i] = cos(sudut) * v
            pvy[i] = sin(sudut) * v - naik
            pMaksUmur[i] = lama * (0.6f + acak.nextFloat() * 0.8f)
            pUmur[i] = pMaksUmur[i]
            pBesar[i] = besar * (0.6f + acak.nextFloat() * 0.8f)
            pPutar[i] = acak.nextFloat() * 360
            pVPutar[i] = (acak.nextFloat() - 0.5f) * 900
            pBerat[i] = berat
            pWarna[i] = if (acak.nextInt(4) == 0) terang(warna, 0.5f) else warna
        }
    }

    fun melayang(isi: String, x: Float, y: Float, warna: Int, besar: Float = 0.5f, lama: Float = 0.8f) {
        val t = teks[teksBerikut]
        teksBerikut = (teksBerikut + 1) % teks.size
        t.hidup = true; t.isi = isi; t.x = x; t.y = y; t.t = 0f; t.lama = lama; t.warna = warna; t.besar = besar
    }

    private fun lepaskan(bitmap: Bitmap, x: Float, y: Float, gaya: Int, lama: Float): Pergi {
        val g = pergi[pergiBerikut]
        pergiBerikut = (pergiBerikut + 1) % pergi.size
        g.bitmap = bitmap; g.x = x; g.y = y; g.t = 0f; g.lama = lama; g.gaya = gaya
        g.vx = 0f; g.vy = 0f; g.putar = 0f; g.vPutar = 0f
        return g
    }

    /** Pixel berhasil direbut. */
    fun klaim(sel: Cell, warna: Int, poin: Int, combo: Int, emas: Boolean, bitmap: Bitmap?, saya: Boolean = true) {
        val x = sel.col + 0.5f
        val y = sel.row + 0.5f
        val daya = min(1f, combo / 20f)
        riak(x, y, warna, if (saya) 0.55f + daya * 0.45f + if (emas) 0.4f else 0f else 0.35f)
        partikel(x, y, warna, (if (emas) 34 else 11 + (daya * 11).toInt()) / if (saya) 1 else 2, 4.2f + daya * 2.4f + if (emas) 2f else 0f, 0.15f)
        if (bitmap != null) lepaskan(bitmap, sel.col.toFloat(), sel.row.toFloat(), PERGI_KLAIM, 0.18f)
        if (poin > 0) melayang("+$poin", x, y - 0.25f, if (emas) 0xFFFFE27A.toInt() else -1, if (emas) 0.95f else 0.5f + daya * 0.2f)
        if (emas) { kilat = 0.35f; warnaKilat = warna }
    }

    /** Pixel pudar tanpa diambil. */
    fun pudar(sel: Cell, bitmap: Bitmap?, terlewat: Boolean) {
        if (bitmap != null) lepaskan(bitmap, sel.col.toFloat(), sel.row.toFloat(), PERGI_PUDAR, 0.16f)
        if (terlewat) riak(sel.col + 0.5f, sel.row + 0.5f, 0xFFFFFFFF.toInt(), 0.14f, 5f)
    }

    fun salah(id: String, sel: Cell) {
        gelengId[gelengBerikut] = id
        gelengT[gelengBerikut] = 0.34f
        gelengBerikut = (gelengBerikut + 1) % gelengId.size
        guncangkan(0.16f)
        kilat = 0.32f
        warnaKilat = MERAH
        riak(sel.col + 0.5f, sel.row + 0.5f, MERAH, 0.5f)
    }

    fun bom(sel: Cell) {
        val x = sel.col + 0.5f
        val y = sel.row + 0.5f
        guncangkan(0.5f)
        kilat = 0.85f
        warnaKilat = -1
        henti = if (kurangiGerak) 0f else 0.09f
        riak(x, y, MERAH, 1.3f, 13f)
        riak(x, y, 0xFFFFB03A.toInt(), 0.9f, 8f)
        partikel(x, y, MERAH, 34, 9f, 0.2f, 12f, 3f, 0.9f)
        partikel(x, y, 0xFFFFB03A.toInt(), 22, 6f, 0.16f, 8f, 3f, 0.8f)
        partikel(x, y, 0xFF3B2A5E.toInt(), 14, 5f, 0.24f, 16f, 4f, 1f)
    }

    fun naikLevel() { pelangi = 0f }

    fun gantiTarget(warna: Int) { sapuan = 0f; warnaSapuan = warna }

    fun tampilkan(p: PolaPixel, warna: Int, lama: Float) { pola = p; polaT = 0f; polaLama = lama; warnaPola = warna }

    fun capAvatar(isi: String, sel: Cell, saya: Boolean) {
        val c = cap[capBerikut]
        capBerikut = (capBerikut + 1) % cap.size
        c.hidup = true; c.isi = isi; c.x = sel.col + 0.5f; c.y = sel.row + 0.5f; c.t = 0f; c.saya = saya
    }

    fun guncangkan(besar: Float) { if (!kurangiGerak) { guncang = max(guncang, besar); guncangT = 0f } }

    /** Semua ubin tersisa jatuh dari papan. */
    fun runtuhkan(pixels: List<Pixel>, bitmap: (Pixel) -> Bitmap?) {
        for (p in pixels.take(pergi.size)) {
            val g = lepaskan(bitmap(p) ?: continue, p.cell.col.toFloat(), p.cell.row.toFloat(), PERGI_JATUH, 1.1f)
            g.vx = (acak.nextFloat() - 0.5f) * 5
            g.vy = -3f - acak.nextFloat() * 4
            g.vPutar = (acak.nextFloat() - 0.5f) * 500
        }
        guncangkan(0.3f)
    }

    fun pesta() {
        for (w in PixelColor.ALL) {
            partikel(acak.nextFloat() * n, n * 0.35f, w.rgb or (0xFF shl 24), 24, 8f, 0.2f, 7f, 5f, 1.4f)
        }
        naikLevel()
    }

    fun bersihkan() {
        riak.forEach { it.hidup = false }
        pUmur.fill(0f)
        teks.forEach { it.hidup = false }
        pergi.forEach { it.bitmap = null }
        cap.forEach { it.hidup = false }
        tampilX.clear(); tampilY.clear()
        guncang = 0f; kilat = 0f; pelangi = -1f; sapuan = -1f; pola = null; henti = 0f
        bahaya = 0f; energi = 0f; demam = false
    }

    // -------------------------------------------------------------- maju

    fun maju(dt: Float) {
        jam += dt
        henti = max(0f, henti - dt)
        energiHalus += (energi - energiHalus) * min(1f, dt * 8)
        demamHalus += ((if (demam) 1f else 0f) - demamHalus) * min(1f, dt * 5)
        for (r in riak) if (r.hidup) { r.t += dt; if (r.t * r.cepat > n * 1.6f) r.hidup = false }
        for (i in 0 until pMaks) {
            if (pUmur[i] <= 0f) continue
            pUmur[i] -= dt
            pvy[i] += pBerat[i] * dt
            px[i] += pvx[i] * dt
            py[i] += pvy[i] * dt
            pvx[i] *= 1 - 1.6f * dt
            pPutar[i] += pVPutar[i] * dt
        }
        for (t in teks) if (t.hidup) { t.t += dt; if (t.t > t.lama) t.hidup = false }
        for (g in pergi) {
            if (g.bitmap == null) continue
            g.t += dt
            if (g.gaya == PERGI_JATUH) {
                g.vy += 26 * dt
                g.x += g.vx * dt
                g.y += g.vy * dt
                g.putar += g.vPutar * dt
            }
            if (g.t > g.lama) g.bitmap = null
        }
        for (c in cap) if (c.hidup) { c.t += dt; if (c.t > 0.65f) c.hidup = false }
        for (i in gelengT.indices) if (gelengT[i] > 0) { gelengT[i] -= dt; if (gelengT[i] <= 0) gelengId[i] = null }
        guncangT += dt
        guncang *= max(0f, 1 - dt * 7.5f)
        if (guncang < 0.004f) guncang = 0f
        kilat = max(0f, kilat - dt * 2.8f)
        if (pelangi >= 0) { pelangi += dt * 1.15f; if (pelangi > 1.5f) pelangi = -1f }
        if (sapuan >= 0) { sapuan += dt * 2.6f; if (sapuan > 1.6f) sapuan = -1f }
        if (pola != null) { polaT += dt; if (polaT > polaLama) pola = null }
    }

    fun geserX(): Float = if (guncang == 0f) 0f else sin(guncangT * 71f) * guncang
    fun geserY(): Float = if (guncang == 0f) 0f else cos(guncangT * 59f) * guncang * 0.8f

    private fun geleng(id: String): Float {
        for (i in gelengId.indices) if (gelengId[i] == id) return sin(gelengT[i] * 55f) * 0.13f * min(1f, gelengT[i] * 6)
        return 0f
    }

    // ------------------------------------------------------------- gambar

    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val catUbin = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val catTeks = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val matriks = Matrix()

    fun hurufTeks(t: Typeface) { catTeks.typeface = t }

    /** Sel-sel papan beserta nyalanya. [s] = sisi satu sel di layar. */
    fun gambarSel(k: Canvas, s: Float, dasar: Int) {
        val jarak = s * 0.045f
        val r = s * 0.2f
        val p = pola
        val polaAlpha = if (p == null) 0f else min(1f, polaT * 10) * min(1f, (polaLama - polaT) * 6)
        for (baris in 0 until n) for (kolom in 0 until n) {
            var w = dasar
            val cx = kolom + 0.5f
            val cy = baris + 0.5f
            for (q in riak) {
                if (!q.hidup) continue
                val jauh = sqrt((cx - q.x) * (cx - q.x) + (cy - q.y) * (cy - q.y))
                val depan = q.t * q.cepat
                val dekat = 1f - abs(jauh - depan) / 1.25f
                if (dekat > 0f) {
                    val a = dekat * q.kuat * max(0f, 1f - depan / (n * 0.95f))
                    if (a > 0.01f) w = campur(w, q.warna, min(0.6f, a * 0.55f))
                }
            }
            if (sapuan >= 0) {
                val a = 1f - abs(baris / n.toFloat() - sapuan + 0.2f) * 3.2f
                if (a > 0) w = campur(w, warnaSapuan, a * 0.3f)
            }
            if (pelangi >= 0) {
                val d = (baris + kolom) / (2f * n)
                val a = 1f - abs(d - pelangi + 0.15f) * 3.4f
                if (a > 0) w = campur(w, PixelColor.ALL[(baris + kolom) % 6].rgb or (0xFF shl 24), a * 0.7f)
            }
            if (demamHalus > 0.02f && !kurangiGerak) {
                val g = sin(jam * 5f - (baris + kolom) * 0.55f)
                if (g > 0) w = campur(w, PixelColor.ALL[((baris + kolom + (jam * 1.4f).toInt()) % 6)].rgb or (0xFF shl 24), g * 0.13f * demamHalus)
            }
            if (p != null && polaAlpha > 0f && n == 8 && p.menyala(baris, kolom)) w = campur(w, warnaPola, polaAlpha * 0.92f)
            cat.color = w
            k.drawRoundRect(kolom * s + jarak, baris * s + jarak, (kolom + 1) * s - jarak, (baris + 1) * s - jarak, r, r, cat)
        }
        if (p != null && polaAlpha > 0f && n != 8) {
            // Papan kecil atau besar: polanya digambar di tengah dengan kotaknya sendiri.
            val u = n * s * 0.72f / 8
            val o = (n * s - u * 8) / 2
            cat.color = denganAlpha(warnaPola, polaAlpha * 0.95f)
            var i = 0
            while (i < p.kotak.size) {
                val x = o + p.kotak[i] * u
                val y = o + p.kotak[i + 1] * u
                k.drawRoundRect(x + u * 0.06f, y + u * 0.06f, x + u * 0.94f, y + u * 0.94f, u * 0.2f, u * 0.2f, cat)
                i += 2
            }
        }
    }

    private fun tempel(k: Canvas, b: Bitmap, tepi: Int, s: Float, x: Float, y: Float, skala: Float, putar: Float, alpha: Float) {
        if (alpha <= 0f || skala <= 0f) return
        val sisi = b.width - tepi * 2
        val besar = s * 0.86f / sisi * skala
        val pusat = b.width / 2f
        matriks.setTranslate(-pusat, -pusat)
        if (putar != 0f) matriks.postRotate(putar)
        matriks.postScale(besar, besar)
        matriks.postTranslate((x + 0.5f) * s, (y + 0.5f) * s)
        catUbin.alpha = (alpha * 255).toInt().coerceIn(0, 255)
        k.drawBitmap(b, matriks, catUbin)
    }

    fun gambarUbin(k: Canvas, s: Float, tepi: Int, sumber: SumberPapan, dt: Float, tanpaPixel: Boolean = false, bitmap: (Pixel) -> Bitmap) {
        val hidup = if (tanpaPixel) emptyList() else sumber.pixels
        for (p in hidup) {
            val umur = sumber.umur(p)
            val sisa = sumber.sisa(p)
            val muncul = if (kurangiGerak) 1f else pantul(umur / 190f)
            // Makin tua makin pudar dan mengecil. Bom dijaga tetap jelas: pixel
            // yang menghukum karena disentuh tidak boleh nyaris tak terlihat.
            val bom = p.kind == com.pixelmatrix.engine.PixelKind.BOMB
            val redup = if (bom) 0.72f + 0.28f * sisa else 0.38f + 0.62f * min(1f, sisa * 1.25f)
            val susut = if (bom) 1f else 0.8f + 0.2f * min(1f, sisa * 1.6f)
            val getar = if (sisa < 0.22f && !kurangiGerak) sin(umur * 0.06f) * 0.025f else 0f

            val tx = tampilX[p.id] ?: p.cell.col.toFloat()
            val ty = tampilY[p.id] ?: p.cell.row.toFloat()
            val kejar = if (kurangiGerak) 1f else min(1f, dt * 16)
            val x = tx + (p.cell.col - tx) * kejar
            val y = ty + (p.cell.row - ty) * kejar
            tampilX[p.id] = x
            tampilY[p.id] = y

            val denyut = if (p.kind == com.pixelmatrix.engine.PixelKind.GOLD || p.kind == com.pixelmatrix.engine.PixelKind.LIFE) 1f + sin(jam * 11f) * 0.05f else 1f
            tempel(k, bitmap(p), tepi, s, x + geleng(p.id) + getar, y, muncul * susut * denyut, 0f, redup)
        }
        if (tampilX.size > hidup.size + 24) {
            val ada = hidup.mapTo(HashSet()) { it.id }
            tampilX.keys.retainAll(ada); tampilY.keys.retainAll(ada)
        }
        for (g in pergi) {
            val b = g.bitmap ?: continue
            val t = g.t / g.lama
            when (g.gaya) {
                PERGI_KLAIM -> tempel(k, b, tepi, s, g.x, g.y, 1f + t * 0.45f, 0f, 1f - t)
                PERGI_PUDAR -> tempel(k, b, tepi, s, g.x, g.y, 0.8f * (1f - t), 0f, 0.35f * (1f - t))
                else -> tempel(k, b, tepi, s, g.x, g.y, 1f, g.putar, min(1f, (1f - t) * 2.5f))
            }
        }
    }

    fun gambarPetak(k: Canvas, s: Float, petak: PetakPola, dasar: Int) {
        val r = s * 0.42f
        val jarak = s * 0.06f
        for (i in petak.nyala.indices) {
            val nyala = petak.nyala[i]
            val x = i % 3 * 3 * s
            val y = i / 3 * 3 * s
            val besar = if (kurangiGerak) 0f else nyala * s * 0.07f
            val kiri = x + jarak - besar
            val atas = y + jarak - besar
            val kanan = x + 2 * s - jarak + besar
            val bawah = y + 2 * s - jarak + besar
            val isi = campur(campur(dasar, petak.warna, 0.3f), terang(petak.warna, 0.25f), nyala)
            cat.color = campur(isi, 0xFF000000.toInt(), 0.35f)
            k.drawRoundRect(kiri, atas + s * 0.1f, kanan, bawah + s * 0.1f, r, r, cat)
            cat.color = isi
            k.drawRoundRect(kiri, atas, kanan, bawah, r, r, cat)
            // Kilap di sisi atas, seperti pixel lainnya.
            cat.color = denganAlpha(-1, 0.1f + 0.35f * nyala)
            k.drawRoundRect(kiri + s * 0.2f, atas + s * 0.16f, kanan - s * 0.2f, atas + s * 0.42f, s * 0.13f, s * 0.13f, cat)
        }
    }

    fun gambarAtas(k: Canvas, s: Float) {
        for (i in 0 until pMaks) {
            if (pUmur[i] <= 0f) continue
            val a = min(1f, pUmur[i] / pMaksUmur[i] * 1.8f)
            val b = pBesar[i] * s * (0.55f + 0.45f * a) / 2
            cat.color = denganAlpha(pWarna[i], a)
            k.save()
            k.translate(px[i] * s, py[i] * s)
            k.rotate(pPutar[i])
            k.drawRect(-b, -b, b, b, cat)
            k.restore()
        }
        for (c in cap) if (c.hidup) {
            val t = c.t / 0.65f
            catTeks.textSize = s * (if (c.saya) 0.78f else 0.56f) * pantul(min(1f, c.t / 0.16f))
            catTeks.color = denganAlpha(-1, (if (c.saya) 1f else 0.72f) * min(1f, (1 - t) * 3))
            k.drawText(c.isi, c.x * s, c.y * s + catTeks.textSize * 0.36f, catTeks)
        }
        for (t in teks) if (t.hidup) {
            val m = t.t / t.lama
            val besar = t.besar * s * pantul(min(1f, t.t / 0.14f))
            catTeks.textSize = besar
            val x = (t.x * s).coerceIn(besar * 0.9f, n * s - besar * 0.9f)
            val y = (t.y - m * 0.95f) * s
            val a = min(1f, (1 - m) * 2.4f)
            catTeks.style = Paint.Style.STROKE
            catTeks.strokeWidth = besar * 0.2f
            catTeks.strokeJoin = Paint.Join.ROUND
            catTeks.color = denganAlpha(0xFF150A33.toInt(), a * 0.85f)
            k.drawText(t.isi, x, y, catTeks)
            catTeks.style = Paint.Style.FILL
            catTeks.color = denganAlpha(t.warna, a)
            k.drawText(t.isi, x, y, catTeks)
        }
    }

    /**
     * Bingkai lampu: satu lampu per setengah sel mengelilingi papan. Nyalanya
     * mengikuti combo, jadi mata tidak perlu meninggalkan papan untuk tahu
     * seberapa panjang rentetannya.
     */
    fun gambarLampu(k: Canvas, sisi: Float, tebal: Float, mati: Int, nyala: Int) {
        val per = n * 2
        val total = per * 4
        // Sudut papan membulat, jadi lampunya mulai dan berhenti sebelum sudut.
        val mulai = sisi * 0.045f
        val langkah = (sisi - tebal - mulai * 2) / (per - 1)
        val menyala = min(1f, energiHalus) * total
        val r = tebal * 0.24f
        val b = tebal * 0.5f
        for (i in 0 until total) {
            val e = i % per
            val x: Float
            val y: Float
            when (i / per) {
                0 -> { x = mulai + e * langkah; y = 0f }
                1 -> { x = sisi - tebal; y = mulai + e * langkah }
                2 -> { x = sisi - tebal - mulai - e * langkah; y = sisi - tebal }
                else -> { x = 0f; y = sisi - tebal - mulai - e * langkah }
            }
            val isi = (menyala - i).coerceIn(0f, 1f)
            var w = campur(mati, nyala, isi)
            if (demamHalus > 0.01f) {
                val putar = if (kurangiGerak) 0 else (jam * 22).toInt()
                val c = PixelColor.ALL[((i + putar) / 4) % 6].rgb or (0xFF shl 24)
                w = campur(w, c, demamHalus * isi)
            }
            if (bahaya > 0f) w = campur(w, MERAH, bahaya * (0.35f + 0.35f * sin(jam * 7f)))
            cat.color = w
            val cx = x + tebal / 2
            val cy = y + tebal / 2
            k.drawRoundRect(cx - b, cy - b, cx + b, cy + b, r, r, cat)
        }
    }

    private fun pantul(t: Float): Float {
        if (t >= 1f) return 1f
        if (t <= 0f) return 0.01f
        val x = t - 1
        return 1 + 2.4f * x * x * x + 1.4f * x * x
    }

    private companion object {
        const val PERGI_KLAIM = 0
        const val PERGI_PUDAR = 1
        const val PERGI_JATUH = 2
        val MERAH = 0xFFFF3B4E.toInt()
    }
}
