package com.pixelmatrix.game.emot

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import com.pixelmatrix.game.gambar.PolaPixel
import com.pixelmatrix.game.gambar.campur
import com.pixelmatrix.game.gambar.denganAlpha
import com.pixelmatrix.game.gambar.gelap
import com.pixelmatrix.game.gambar.terang
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val TINTA = 0xFF2A174F.toInt()
private const val PUTIH = 0xFFFFFFFF.toInt()
private const val KUNING = 0xFFFFCB3C.toInt()
private const val MERAH = 0xFFE8424F.toInt()
private const val JAMBU = 0xFFFF6B9D.toInt()
private const val BIRU = 0xFF6FC3FF.toInt()
private const val JINGGA = 0xFFFF8A2B.toInt()

private val JEMPOL = PolaPixel(
    "....##...",
    "...###...",
    "...##....",
    "..#######",
    "#########",
    "########.",
    "#########",
    "########.",
    ".######..",
)
private val TELAPAK = PolaPixel(
    "..#.#.#..",
    "..#.#.#.#",
    "..#.#.#.#",
    "#.#######",
    "##.######",
    ".########",
    "..######.",
    "...####..",
)
private val HURUF_Z = PolaPixel("####", "..##", ".##.", "####")
private val SERU = PolaPixel("###", "###", "###", ".#.", ".#.", "...", "...", ".#.", ".#.")
private val BINTANG_KECIL = PolaPixel("..#..", "#####", ".###.", ".#.#.")
private val API = PolaPixel(
    ".....#.......",
    "....##....#..",
    ".#..###..##..",
    ".##.####.###.",
    ".###########.",
    "#############",
    "#############",
)

/**
 * Melukis satu emot pada detik ke-[t]-nya.
 *
 * Semua emot memakai kisi 32x32 satuan. Badannya Piko, atau muka pemain sendiri
 * ([MukaPixel]) untuk emot yang punya versinya. Muka sendiri digerakkan
 * [TopengMuka], dan rahangnya turun naik mengikuti suaranya.
 */
object PelukisEmot {
    fun lukis(k: Canvas, emot: Emot, muka: MukaPixel?, t: Float, x: Float, y: Float, s: Float, diam: Boolean = false, mulut: FloatArray? = null) {
        val w = if (diam) emot.pose else t
        k.save()
        k.translate(x, y)
        k.scale(s / 32f, s / 32f)
        Lukisan(k, emot, muka?.takeIf { emot.bisaWajah }, w, mulut.takeIf { !diam }, if (diam) "diam" else "gerak").lukis()
        k.restore()
    }
}

private class Lukisan(private val k: Canvas, private val emot: Emot, private val muka: MukaPixel?, private val t: Float, private val mulut: FloatArray?, private val tempat: String) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val catMuka = Paint().apply { isFilterBitmap = false }
    private val asal = Rect()
    private val tuju = RectF()

    // Letak mata di kisi: milik Piko, atau milik orangnya sendiri.
    // Muka orang dibesarkan sampai kepalanya memenuhi tempatnya, seberapa pun lebar rambutnya.
    private val petak = muka?.batas?.let { b -> min(min(27f / (b[3] - b[1]), 27.5f / (b[2] - b[0])), 0.33f) } ?: 0f
    private val kiriMuka = muka?.batas?.let { b -> 16f - (b[0] + b[2]) / 2f * petak } ?: 0f
    private val atasMuka = muka?.batas?.let { b -> 27.8f - b[3] * petak } ?: 0f
    private val mataKiri = if (muka != null) kiriMuka + muka.xMataKiri * petak else 12.1f
    private val mataKanan = if (muka != null) kiriMuka + muka.xMataKanan * petak else 19.9f
    private val barisMata = if (muka != null) atasMuka + muka.yMata * petak else 16f
    private val barisMulut = 21.4f

    private fun gelombang(hz: Float, geser: Float = 0f) = sin((t * hz + geser) * 2 * PI).toFloat()
    /** 0 sampai 1 selama [lama] detik sejak [mulai]. */
    private fun maju(mulai: Float, lama: Float) = ((t - mulai) / lama).coerceIn(0f, 1f)
    /** Mulutnya mengikuti suaranya; [cadangan] dipakai selama suaranya belum siap. */
    private fun bicara(cadangan: Float): Float {
        val m = mulut ?: return cadangan
        val p = t * 30f
        val i = p.toInt()
        if (i >= m.size - 1) return 0f
        return m[i] + (m[i + 1] - m[i]) * (p - i)
    }

    private fun halus(v: Float): Float { val x = v.coerceIn(0f, 1f); return x * x * (3 - 2 * x) }
    private fun membal(v: Float): Float { val c = 1.7f; val q = v - 1; return 1 + (c + 1) * q * q * q + c * q * q }

    private fun kotak(cx: Float, cy: Float, w: Float, h: Float, warna: Int = TINTA, r: Float = 0.3f) {
        p.color = warna
        k.drawRoundRect(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2, r, r, p)
    }

    private inline fun ubah(putar: Float = 0f, px: Float = 16f, py: Float = 20f, geserX: Float = 0f, geserY: Float = 0f, sx: Float = 1f, sy: Float = 1f, isi: () -> Unit) {
        k.save()
        k.translate(geserX, geserY)
        k.rotate(putar, px, py)
        k.scale(sx, sy, px, py)
        isi()
        k.restore()
    }

    private fun pola(isi: PolaPixel, cx: Float, cy: Float, u: Float, warna: Int, tepi: Int? = TINTA) {
        val x0 = cx - isi.lebar * u / 2
        val y0 = cy - isi.tinggi * u / 2
        fun cap(dx: Float, dy: Float, c: Int, lebih: Float) {
            p.color = c
            var i = 0
            while (i < isi.kotak.size) {
                val x = x0 + isi.kotak[i] * u + dx
                val y = y0 + isi.kotak[i + 1] * u + dy
                k.drawRect(x - lebih, y - lebih, x + u + lebih, y + u + lebih, p)
                i += 2
            }
        }
        if (tepi != null) cap(0f, 0f, tepi, u * 0.62f)
        cap(0f, 0f, warna, u * 0.09f)
    }

    // ------------------------------------------------------------- badan

    private fun badanPiko(warna: Int = KUNING) {
        val x = 6f; val y = 8f; val s = 20f
        val r = s * 0.26f
        p.color = gelap(warna, 0.34f)
        k.drawRoundRect(x, y + 2f, x + s, y + s, r, r, p)
        p.color = PUTIH
        p.shader = LinearGradient(0f, y, 0f, y + s, terang(warna, 0.6f), warna, Shader.TileMode.CLAMP)
        k.drawRoundRect(x, y, x + s, y + s - 2f, r, r, p)
        p.shader = null
        p.color = denganAlpha(PUTIH, 0.8f)
        k.drawRoundRect(x + 3.2f, y + 2f, x + 10.4f, y + 4f, 1f, 1f, p)
        k.drawCircle(x + 12.8f, y + 3f, 1f, p)
    }

    /** Muka orang dengan [raut]-nya, di kisi yang sama dengan badan Piko. */
    private inline fun badanMuka(m: MukaPixel, raut: Raut.() -> Unit) {
        // Mulai dari muka seperti di fotonya, baru rautnya berubah.
        val r = Raut().apply { kadar = halus((t - 0.14f) / 0.24f) }.apply(raut)
        val gambar = m.topeng("$tempat-${emot.id}").gambar(r, t)
        asal.set(0, 0, TopengMuka.LEBAR, TopengMuka.TINGGI)
        tuju.set(kiriMuka, atasMuka, kiriMuka + TopengMuka.LEBAR * petak, atasMuka + TopengMuka.TINGGI * petak)
        k.drawBitmap(gambar, asal, tuju, catMuka)
    }

    private fun badan(rona: Int? = null, warna: Int = KUNING) = badanPiko(if (rona != null) campur(warna, rona, 0.55f) else warna)

    private fun pipi() {
        kotak(9.1f, 20.2f, 2.3f, 1.6f, 0x8CFF7A59.toInt()); kotak(22.9f, 20.2f, 2.3f, 1.6f, 0x8CFF7A59.toInt())
    }

    // -------------------------------------------------------------- mata

    private fun mataBiasa(tinggi: Float = 4.3f) {
        for (x in floatArrayOf(mataKiri, mataKanan)) {
            kotak(x, barisMata, 3.1f, tinggi)
            if (tinggi > 2.4f) kotak(x - 0.45f, barisMata - tinggi / 2 + 1.2f, 1.2f, 1.2f, PUTIH)
        }
    }

    /** Mata menyipit bahagia: ^ ^ */
    private fun mataLengkung(x: Float) {
        for (sisi in intArrayOf(-1, 1)) ubah(38f * sisi, x + sisi * 1.1f, barisMata) { kotak(x + sisi * 1.1f, barisMata, 3.1f, 1.35f) }
    }

    private fun mataPejam(x: Float, y: Float = barisMata + 0.6f) = kotak(x, y, 4f, 1.35f)

    private fun mataMelotot(x: Float, besar: Float, bola: Float, lirikX: Float = 0f, lirikY: Float = 0f) {
        kotak(x, barisMata, besar + 1.3f, besar + 1.3f, TINTA, 1.9f)
        kotak(x, barisMata, besar, besar, PUTIH, 1.4f)
        kotak(x + lirikX, barisMata + lirikY, bola, bola, TINTA, 0.4f)
    }

    private fun alis(miring: Float, naik: Float = 0f) {
        val y = barisMata - 3.5f - naik
        ubah(miring, mataKiri, y) { kotak(mataKiri, y, 4.6f, 1.5f) }
        ubah(-miring, mataKanan, y) { kotak(mataKanan, y, 4.6f, 1.5f) }
    }

    // ------------------------------------------------------------- mulut

    private fun mulutLebar(lebar: Float, tinggi: Float, lidah: Boolean = true) {
        val y = barisMulut - 1.1f + tinggi / 2
        kotak(16f, y, lebar, tinggi, TINTA, min(1.6f, tinggi / 2))
        if (tinggi > 2f) kotak(16f, y - tinggi / 2 + 0.95f, lebar - 1.7f, 0.9f, PUTIH, 0.2f)
        if (lidah && tinggi > 2.6f) kotak(16f, y + tinggi / 2 - 1f, lebar * 0.5f, 1.3f, JAMBU, 0.5f)
    }

    private fun senyum(lebar: Float = 4.8f) {
        kotak(16f - lebar / 2 - 0.7f, barisMulut - 0.5f, 1.6f, 1.6f); kotak(16f, barisMulut + 0.7f, lebar, 1.6f); kotak(16f + lebar / 2 + 0.7f, barisMulut - 0.5f, 1.6f, 1.6f)
    }

    private fun cemberut(lebar: Float = 4.6f) {
        kotak(16f, barisMulut - 0.6f, lebar, 1.6f); kotak(16f - lebar / 2 - 0.7f, barisMulut + 0.7f, 1.6f, 1.6f); kotak(16f + lebar / 2 + 0.7f, barisMulut + 0.7f, 1.6f, 1.6f)
    }

    // -------------------------------------------------------- pernak-pernik

    private fun tetes(x: Float, y: Float, besar: Float, warna: Int = BIRU) {
        kotak(x, y, besar, besar * 1.35f, campur(warna, TINTA, 0.25f), besar * 0.45f)
        kotak(x, y, besar * 0.74f, besar * 1.08f, warna, besar * 0.35f)
        kotak(x - besar * 0.14f, y - besar * 0.2f, besar * 0.22f, besar * 0.3f, PUTIH, 0.1f)
    }

    private fun asap(x: Float, y: Float, besar: Float, alpha: Float) {
        for ((dx, dy, r) in listOf(Triple(-0.45f, 0.1f, 0.75f), Triple(0.45f, 0.15f, 0.7f), Triple(0f, -0.3f, 0.9f))) {
            kotak(x + dx * besar, y + dy * besar, besar * r, besar * r, denganAlpha(PUTIH, alpha), besar * 0.25f)
        }
    }

    private fun lengan(x: Float, y: Float, u: Float, isi: PolaPixel, putar: Float = 0f, cermin: Boolean = false) {
        ubah(putar, x, y + 2f, sx = if (cermin) -1f else 1f) { pola(isi, x, y, u, 0xFFFFE9B8.toInt()) }
    }

    // -------------------------------------------------------------- emotnya

    fun lukis() {
        // Meletup masuk, lalu mengempis di ujungnya.
        val masuk = membal(maju(0f, 0.22f))
        val keluar = 1f - maju(Emot.LAMA - 0.2f, 0.2f)
        val skala = max(0.001f, masuk * keluar)
        ubah(px = 16f, py = 18f, sx = skala, sy = skala) {
            when (emot) {
                Emot.NGAKAK -> ngakak()
                Emot.LEDEK -> ledek()
                Emot.JEMPOL -> jempol()
                Emot.KAGET -> kaget()
                Emot.NANGIS -> nangis()
                Emot.API -> api()
                Emot.SANTAI -> santai()
                Emot.NGANTUK -> ngantuk()
                Emot.NGAMUK -> ngamuk()
                Emot.PUSING -> pusing()
                Emot.AYAM -> ayam()
                Emot.SIPUT -> siput()
                Emot.BADUT -> badut()
                Emot.JOGET -> joget()
                Emot.TEPUK -> tepuk()
                Emot.DADAH -> dadah()
            }
        }
    }

    private fun ngakak() {
        val ha = bicara(abs(gelombang(2.7f)))
        ubah(putar = gelombang(1.35f) * 9f, geserY = -ha * 1.7f) {
            if (muka != null) badanMuka(muka) {
                buka = 4f + ha * 9f; lebar = 1.16f; ujungKiri = 5f; ujungKanan = 5f
                pejamKiri = 1f; pejamKanan = 1f; pejamTawa = true; alisNaik = 1.2f + ha; pipi = 1.6f + ha * 0.8f; merah = 0.2f
            } else {
                badan(); mataLengkung(mataKiri); mataLengkung(mataKanan)
                pipi(); mulutLebar(9f, 3.4f + ha * 2.6f)
            }
        }
        for (i in 0..5) {
            val umur = ((t * 1.7f + i / 6f) % 1f)
            val sisi = if (i % 2 == 0) -1 else 1
            tetes(16f + sisi * (9f + umur * 6f), 12.5f - 6f * sin(umur * PI).toFloat() + umur * 5f, 2.1f * (1f - umur * 0.5f))
        }
    }

    private fun ledek() {
        val goyang = gelombang(2.2f)
        val julurnya = membal(maju(0.12f, 0.25f)).coerceAtLeast(0f)
        ubah(putar = goyang * 8f, geserX = goyang * 1.1f) {
            if (muka != null) badanMuka(muka) {
                // Satu matanya melotot, satunya mengedip, lidahnya menjulur dan mengibas.
                buka = 4f + bicara(0.2f) * 2.5f; ujungKiri = 3.6f; ujungKanan = 3.6f; gigi = 0; lidah = false
                julur = 15f * julurnya; kibas = gelombang(3.6f) * 5f
                besarKiri = 1.5f; pejamKanan = 1f; pejamTawa = true; alisMiring = -1f; alisNaik = 1.6f; pipi = 1f
            } else {
                badan()
                mataMelotot(mataKiri, 5f, 1.9f, goyang * 0.7f, 0.2f)
                mataPejam(mataKanan)
                ubah(-16f, mataKanan, barisMata - 3f) { kotak(mataKanan, barisMata - 3.2f, 4.2f, 1.3f) }
                pipi()
                kotak(16f, barisMulut, 7.4f, 1.7f, TINTA, 0.8f)
            }
            // Lidah Piko menjulur dan mengibas.
            if (muka == null) ubah(putar = gelombang(3.6f) * 13f, px = 16f, py = barisMulut) {
                val p1 = 5.6f * julurnya
                kotak(16f, barisMulut + p1 / 2, 4.9f, p1 + 0.9f, TINTA, 2f)
                kotak(16f, barisMulut + p1 / 2 - 0.2f, 3.7f, p1, JAMBU, 1.6f)
                kotak(16f, barisMulut + p1 * 0.4f, 0.6f, p1 * 0.6f, 0xFFD9437A.toInt())
            }
        }
        // Dua tangan di samping kepala, jarinya melambai.
        if (julurnya > 0.3f) {
            lengan(4f, 11f + goyang, 0.72f, TELAPAK, -24f + gelombang(3.6f) * 16f)
            lengan(28f, 11f - goyang, 0.72f, TELAPAK, 24f - gelombang(3.6f) * 16f, cermin = true)
        }
    }

    private fun jempol() {
        val naik = membal(maju(0.15f, 0.28f))
        ubah(putar = gelombang(0.9f) * 3f - 3f) {
            badan()
            mataLengkung(mataKiri)
            kotak(mataKanan, barisMata, 3.1f, 4.3f); kotak(mataKanan - 0.45f, barisMata - 1f, 1.2f, 1.2f, PUTIH)
            pipi(); senyum()
        }
        val tekan = if (t > 0.42f && t < 0.6f) 1.18f else 1f
        ubah(putar = -8f + gelombang(1.6f) * 5f, px = 24f, py = 25f, geserY = (1f - naik) * 7f, sx = tekan * naik.coerceAtLeast(0f), sy = tekan * naik.coerceAtLeast(0f)) { pola(JEMPOL, 24f, 23f, 1.12f, 0xFFFFE9B8.toInt()) }
        kilau(maju(0.42f, 0.6f), 27f, 12f)
    }

    private fun kilau(x: Float, cx: Float, cy: Float) {
        if (x <= 0f || x >= 1f) return
        for (i in 0 until 8) {
            val a = i * PI / 4
            val r = 2f + x * 5f
            kotak(cx + cos(a).toFloat() * r, cy + sin(a).toFloat() * r, 1.3f * (1f - x), 1.3f * (1f - x), if (i % 2 == 0) PUTIH else 0xFFFFE27A.toInt(), 0.2f)
        }
    }

    private fun kaget() {
        val lompat = sin(maju(0f, 0.42f) * PI).toFloat()
        val getar = gelombang(9f) * 0.35f
        val besar = 5f + membal(maju(0.08f, 0.2f)) * 1.1f
        ubah(geserY = -lompat * 5f, geserX = getar, sy = 1f + lompat * 0.12f, py = 28f) {
            if (muka != null) badanMuka(muka) {
                val x = membal(maju(0.12f, 0.24f)).coerceAtLeast(0f)
                kadar = 1f
                buka = 12.8f * x + gelombang(9f) * 0.5f; lebar = 0.74f; ujungKiri = -1.5f; ujungKanan = -1.5f
                besarKiri = 1f + 0.42f * x; besarKanan = besarKiri; alisNaik = 5f * x
            } else {
                badan(); mataMelotot(mataKiri, besar, 1.7f); mataMelotot(mataKanan, besar, 1.7f)
                alis(-14f, 2.2f); kotak(16f, barisMulut + 1.4f, 4.6f, 5.6f, TINTA, 2.2f); kotak(16f, barisMulut + 3f, 2.6f, 1.7f, JAMBU, 0.8f)
            }
        }
        val muncul = membal(maju(0.18f, 0.2f))
        for (sisi in intArrayOf(-1, 1)) ubah(putar = sisi * 14f, px = 16f + sisi * 12.4f, py = 9f, sx = muncul, sy = muncul) {
            pola(SERU, 16f + sisi * 12.4f, 6.8f + gelombang(3f) * 0.4f, 0.92f, 0xFFFF4D5A.toInt(), PUTIH)
        }
    }

    private fun nangis() {
        val sesak = bicara(abs(gelombang(1.6f)))
        ubah(geserY = sesak * 0.8f, sy = 1f - sesak * 0.03f, py = 28f) {
            if (muka != null) badanMuka(muka) {
                buka = 3f + sesak * 7f; ujungKiri = -4.6f; ujungKanan = -4.6f
                pejamKiri = 1f; pejamKanan = 1f; alisMiring = -3.2f; alisNaik = 0.4f; merah = 0.35f
            } else {
                badan(); mataPejam(mataKiri); mataPejam(mataKanan); alis(-22f, 0.2f)
                kotak(16f, barisMulut + 0.9f, 8f, 3f + sesak * 1.4f, TINTA, 1.5f); kotak(16f, barisMulut + 1.7f + sesak * 0.5f, 4.4f, 1.3f, JAMBU, 0.6f)
            }
            // Dua aliran yang terus jatuh, bukan satu tetes.
            for (x in floatArrayOf(mataKiri, mataKanan)) {
                val w = if (muka != null) 2.1f else 3f
                kotak(x, (barisMata + 28f) / 2 + 1f, w, 27f - barisMata, if (muka != null) 0x8C8FD2FF.toInt() else 0xB36FC3FF.toInt(), w * 0.4f)
                for (i in 0..2) { val umur = (t * 2.1f + i / 3f) % 1f; kotak(x + w * 0.13f, barisMata + 2f + umur * (24f - barisMata), w * 0.37f, w * 0.7f, denganAlpha(PUTIH, 0.85f), w * 0.17f) }
            }
        }
        for (i in 0..5) {
            val umur = (t * 1.5f + i / 6f) % 1f
            val sisi = if (i % 2 == 0) -1 else 1
            tetes(16f + sisi * (6f + umur * 9f), 26f - 7f * sin(umur * PI).toFloat() + umur * 3f, 1.9f * (1f - umur * 0.4f))
        }
    }

    private fun api() {
        val kedip = floor(t * 9f).toInt()
        for ((u, warna, geser) in listOf(Triple(2.35f, 0xFFE8424F.toInt(), 0f), Triple(1.95f, JINGGA, 1f), Triple(1.5f, 0xFFFFD23F.toInt(), 2f))) {
            ubah(sx = if ((kedip + geser.toInt()) % 2 == 0) 1f else -1f, sy = 1f + gelombang(4f, geser / 3) * 0.07f, py = 26f) { pola(API, 16f, 9.5f + (2.35f - u) * 5f, u, warna, null) }
        }
        ubah(putar = gelombang(1.8f) * 3f, geserY = -abs(gelombang(1.8f)) * 1.2f) {
            badan(warna = 0xFFFFB02E.toInt())
            for (x in floatArrayOf(mataKiri, mataKanan)) pola(BINTANG_KECIL, x, barisMata, 1.05f, PUTIH, TINTA)
            mulutLebar(8.6f, 4.4f)
        }
        for (i in 0..4) { val umur = (t * 1.2f + i / 5f) % 1f; kotak(6f + i * 5f + gelombang(1f, i / 5f), 12f - umur * 12f, 1.4f * (1 - umur), 1.4f * (1 - umur), 0xFFFFD23F.toInt()) }
    }

    private fun santai() {
        val jatuh = maju(0.12f, 0.42f).let { it * it }
        val angguk = if (t > 0.7f) gelombang(1.4f) else 0f
        ubah(putar = angguk * 4f - 2f, geserY = abs(angguk) * 0.8f) {
            if (muka != null) badanMuka(muka) {
                // Senyum miring sebelah.
                buka = bicara(0f) * 5f; lebar = 1.05f; ujungKanan = 5f; ujungKiri = 0.4f; alisNaik = 1f
            } else {
                badan(); if (jatuh < 1f) mataBiasa(); pipi()
                kotak(15.6f, barisMulut + 0.6f, 5f, 1.6f); kotak(18.9f, barisMulut - 0.5f, 1.8f, 1.6f)
            }
            val y = -3f + (barisMata + 3f) * jatuh
            val lebar = mataKanan - mataKiri
            kotak(16f, y - 1.2f, lebar + 10.4f, 1.7f, 0xFF14101F.toInt(), 0.2f)
            for (x in floatArrayOf(mataKiri, mataKanan)) {
                kotak(x, y + 0.6f, 6.4f, 4f, 0xFF14101F.toInt(), 0.4f)
                kotak(x, y + 2.8f, 4.4f, 1.2f, 0xFF14101F.toInt(), 0.3f)
                kotak(x - 1.4f, y, 1.5f, 1f, 0xFF8FA3C8.toInt(), 0.1f); kotak(x - 0.2f, y + 1f, 1.5f, 1f, 0xFF8FA3C8.toInt(), 0.1f)
            }
        }
        kilau(maju(0.56f, 0.5f), mataKanan + 3f, barisMata - 2f)
    }

    private fun ngantuk() {
        val napas = (gelombang(0.62f, -0.25f) + 1f) / 2
        ubah(putar = -5f + napas * 4f, sy = 0.97f + napas * 0.05f, py = 28f) {
            badan()
            mataPejam(mataKiri); mataPejam(mataKanan)
            pipi()
            kotak(15.2f, barisMulut + 1f, 3.4f, 2.4f + napas, TINTA, 1.3f)
            // Gelembung ingus yang ikut napasnya.
            val r = 2.2f + napas * 4.6f
            kotak(18.6f + r / 2, barisMulut - 1f, r, r, 0xD98FD6FF.toInt(), r / 2)
            kotak(17.9f + r / 2, barisMulut - 1.2f - r * 0.18f, r * 0.24f, r * 0.24f, PUTIH, r * 0.12f)
        }
        for (i in 0..1) {
            val umur = (t * 0.6f + i / 2f) % 1f
            pola(HURUF_Z, 23f + umur * 5f + sin(umur * 9f) * 0.8f, 9.5f - umur * 9f, 0.62f + umur * 0.6f, denganAlpha(PUTIH, 1f - umur * 0.8f), denganAlpha(TINTA, 1f - umur))
        }
    }

    private fun ngamuk() {
        val panas = maju(0.1f, 0.7f)
        val getar = gelombang(12f) * 0.75f * panas
        ubah(geserX = getar, sx = 1f + panas * 0.05f, sy = 1f + panas * 0.05f) {
            if (muka != null) badanMuka(muka) {
                buka = 2.5f + bicara(abs(gelombang(5f))) * 7f; lebar = 1.08f; ujungKiri = -2.6f; ujungKanan = -2.6f; gigi = 2; lidah = false
                pejamKiri = 0.3f; pejamKanan = 0.3f; alisNaik = -2.4f * panas; alisMiring = 3.4f * panas; merah = 0.85f * panas
            } else {
                badan(rona = MERAH.takeIf { panas > 0.2f }); mataBiasa(3f); alis(24f, -1.3f)
                // Gigi yang digertakkan.
                kotak(16f, barisMulut + 0.8f, 9.6f, 4.2f, TINTA, 0.9f)
                for (i in -2..2) for (j in 0..1) kotak(16f + i * 1.65f, barisMulut + 0.1f + j * 1.5f, 1.35f, 1.2f, PUTIH, 0.15f)
            }
        }
        // Uap dari kedua telinga.
        if (t > 0.35f) for (sisi in intArrayOf(-1, 1)) for (i in 0..2) {
            val umur = (t * 1.9f + i / 3f) % 1f
            asap(16f + sisi * (11.5f + umur * 5f), 11f - umur * 8f, 2.4f + umur * 2.6f, 0.95f * (1f - umur))
        }
        // Urat marah di dahi.
        if (panas >= 1f) for (a in 0..3) ubah(putar = a * 90f + 45f, px = 24.2f, py = 9f) { kotak(24.2f, 7.1f, 1.3f, 2.4f, 0xFF9C1B2B.toInt(), 0.4f) }
    }

    private fun pusing() {
        ubah(putar = gelombang(0.75f) * 11f, py = 28f, geserX = gelombang(0.75f, 0.1f) * 1.4f) {
            badan()
            for (x in floatArrayOf(mataKiri, mataKanan)) pusaran(x, barisMata, 3.1f, t * 420f)
            val jalur = Path()
            for (i in 0..12) { val x = 11.4f + i * 0.77f; val y = barisMulut + 0.4f + sin(i * 1.15f + t * 9f) * 0.8f; if (i == 0) jalur.moveTo(x, y) else jalur.lineTo(x, y) }
            garis(jalur, 1.4f, TINTA)
        }
        for (i in 0..3) {
            val a = t * 4.4f + i * PI.toFloat() / 2
            val dekat = (sin(a) + 1f) / 2
            pola(BINTANG_KECIL, 16f + cos(a) * 11f, 6.5f + sin(a) * 2.6f, 0.55f + dekat * 0.35f, 0xFFFFE27A.toInt(), TINTA)
        }
    }

    private fun garis(jalur: Path, tebal: Float, warna: Int) {
        p.color = warna
        p.style = Paint.Style.STROKE
        p.strokeWidth = tebal
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        k.drawPath(jalur, p)
        p.style = Paint.Style.FILL
    }

    private fun pusaran(x: Float, y: Float, r: Float, putar: Float) {
        p.color = PUTIH
        k.drawCircle(x, y, r + 0.7f, p)
        val jalur = Path()
        for (i in 0..40) {
            val a = i / 40f * 4.6f * PI + putar / 180 * PI
            val rr = r * i / 40f
            val px = x + cos(a).toFloat() * rr
            val py = y + sin(a).toFloat() * rr
            if (i == 0) jalur.moveTo(px, py) else jalur.lineTo(px, py)
        }
        garis(jalur, 0.95f, TINTA)
    }

    /** Lawannya penakut: jadi ayam, mematuk-matuk. */
    private fun ayam() {
        val patuk = max(0f, gelombang(2.4f))
        ubah(putar = patuk * 13f, px = 16f, py = 28f, geserY = patuk * 0.8f) {
            // Jengger, lalu badan putihnya.
            for ((x, r) in listOf(12.6f to 3.4f, 16f to 4.4f, 19.4f to 3.4f)) { kotak(x, 7.4f, r + 1f, r + 1.6f, TINTA, 1.8f) }
            for ((x, r) in listOf(12.6f to 3.4f, 16f to 4.4f, 19.4f to 3.4f)) { kotak(x, 7.5f, r, r + 0.6f, MERAH, 1.4f) }
            badan(warna = 0xFFF4F1EA.toInt())
            mataMelotot(mataKiri - 0.6f, 3.4f, 1.5f, 0.5f); mataMelotot(mataKanan + 0.6f, 3.4f, 1.5f, -0.5f)
            val buka = patuk * 1.5f
            kotak(16f, barisMulut + 3.4f + buka, 2.6f, 3f, MERAH, 1.2f)
            kotak(16f, barisMulut + 0.9f + buka, 5.4f, 2.6f, campur(JINGGA, TINTA, 0.35f), 0.7f)
            kotak(16f, barisMulut - 1f, 6.8f, 3f, JINGGA, 0.9f)
            kotak(15f, barisMulut - 1.5f, 1.8f, 0.7f, 0xFFFFC48A.toInt(), 0.2f)
        }
        for (sisi in intArrayOf(-1, 1)) ubah(putar = sisi * (18f + abs(gelombang(4.8f)) * 30f), px = 16f + sisi * 9.5f, py = 17f) {
            kotak(16f + sisi * 10.6f, 21f, 4.4f, 8f, campur(0xFFF4F1EA.toInt(), TINTA, 0.3f), 2f)
            kotak(16f + sisi * 10.6f, 20.6f, 3.2f, 6.8f, 0xFFF4F1EA.toInt(), 1.5f)
        }
        for (i in 0..3) { val umur = (t * 0.9f + i / 4f) % 1f; ubah(putar = umur * 200f, px = 5f + i * 7f, py = 3f + umur * 26f) { kotak(5f + i * 7f + gelombang(1f, i / 4f), 3f + umur * 26f, 1.1f, 2.6f, denganAlpha(PUTIH, 1f - umur), 0.5f) } }
    }

    /** Lawannya lemot: merayap sambil membawa rumahnya. */
    private fun siput() {
        val rayap = (gelombang(0.9f) + 1f) / 2
        ubah(geserX = 2.5f - maju(0f, Emot.LAMA) * 5f + 1.5f) {
            // Lendir di belakangnya, makin lama makin panjang.
            kotak(24f + maju(0f, Emot.LAMA) * 2f, 28.6f, 8f + maju(0f, Emot.LAMA) * 6f, 1.4f, 0x99A9E8C2.toInt(), 0.7f)
            ubah(sx = 1f + rayap * 0.1f, px = 24f, py = 28f) {
                kotak(15.5f, 25.6f, 25f, 6.4f, campur(0xFFF2C38B.toInt(), TINTA, 0.35f), 3f)
                kotak(15.5f, 25.1f, 24f, 5.2f, 0xFFF2C38B.toInt(), 2.6f)
                kotak(6.6f, 20f, 8.4f, 13f, campur(0xFFF2C38B.toInt(), TINTA, 0.35f), 3.4f)
                kotak(6.6f, 20f, 7.4f, 12f, 0xFFF2C38B.toInt(), 3f)
                // Matanya bertangkai, setengah terpejam.
                for ((i, x) in floatArrayOf(4.2f, 9f).withIndex()) {
                    val ayun = gelombang(0.9f, i * 0.2f) * 0.7f
                    val batang = Path().apply { moveTo(x, 15f); lineTo(x + ayun, 8.6f) }
                    garis(batang, 1.7f, 0xFFF2C38B.toInt())
                    kotak(x + ayun, 7.4f, 4.4f, 4.4f, TINTA, 1.7f); kotak(x + ayun, 7.4f, 3.4f, 3.4f, PUTIH, 1.3f)
                    kotak(x + ayun, 8.2f, 1.5f, 1.5f); kotak(x + ayun, 6.4f, 3.6f, 1.7f, 0xFFF2C38B.toInt(), 0.5f)
                }
                kotak(5.4f, 20.6f, 3.6f, 1.2f); kotak(3.4f, 19.8f, 1.2f, 1.2f)
            }
            p.color = campur(0xFFB56BE0.toInt(), TINTA, 0.45f); k.drawCircle(20f, 17.4f, 9f, p)
            p.color = 0xFFB56BE0.toInt(); k.drawCircle(20f, 17f, 8.2f, p)
            val ulir = Path()
            for (i in 0..44) { val a = i / 44f * 5f * PI; val r = 6.6f * i / 44f; val x = 20f + cos(a).toFloat() * r; val y = 17f + sin(a).toFloat() * r; if (i == 0) ulir.moveTo(x, y) else ulir.lineTo(x, y) }
            garis(ulir, 1.5f, 0xFF7A3FB0.toInt())
            kotak(16.4f, 11.6f, 3.4f, 1.3f, denganAlpha(PUTIH, 0.6f), 0.6f)
        }
    }

    private fun badut() {
        val pencet = bicara(maju(0.4f, 0.1f) * (1f - maju(0.55f, 0.2f)))
        ubah(putar = gelombang(0.9f) * 7f, sy = 1f - pencet * 0.06f, py = 28f) {
            for ((x, y, w) in listOf(Triple(5f, 13f, 0xFFE8424F.toInt()), Triple(27f, 13f, 0xFF4D9BE6.toInt()), Triple(4.4f, 18.4f, 0xFFFFB02E.toInt()), Triple(27.6f, 18.4f, 0xFF63C74D.toInt()))) {
                kotak(x, y, 7.4f, 7.4f, TINTA, 3.2f); kotak(x, y, 6.2f, 6.2f, w, 2.7f)
            }
            badan(warna = 0xFFFDEFE2.toInt())
            // Topi kecil yang miring.
            ubah(putar = 12f, px = 19f, py = 9f) {
                val topi = Path().apply { moveTo(14.6f, 9.2f); lineTo(19.4f, 0.8f); lineTo(24f, 9.2f); close() }
                p.color = 0xFF8E5BEB.toInt(); k.drawPath(topi, p); garis(topi, 0.9f, TINTA)
                kotak(19.4f, 1.2f, 3f, 3f, 0xFFFFD23F.toInt(), 1.5f)
            }
            for (x in floatArrayOf(mataKiri, mataKanan)) { kotak(x, barisMata, 1.5f, 7f, 0xFF4D9BE6.toInt(), 0.6f) }
            mataBiasa(3.6f)
            kotak(16f, barisMulut + 1.2f, 11.6f, 5f, MERAH, 2.4f); kotak(16f, barisMulut + 1f, 8.8f, 2.4f, TINTA, 1.2f); kotak(16f, barisMulut + 0.4f, 7f, 0.9f, PUTIH, 0.2f)
            val r = 5.2f + pencet * 1.6f
            kotak(16f, barisMata + 2.8f, r + 1f, r + 1f - pencet * 2f, TINTA, r / 2); kotak(16f, barisMata + 2.8f, r, r - pencet * 2f, 0xFFFF3B4B.toInt(), r / 2)
            kotak(14.9f, barisMata + 1.7f, 1.3f, 1.3f, PUTIH, 0.6f)
        }
        if (pencet > 0.3f) for (sisi in intArrayOf(-1, 1)) for (i in -1..1) ubah(putar = sisi * i * 22f, px = 16f, py = barisMata + 2.8f) { kotak(16f + sisi * 13f, barisMata + 2.8f, 3f, 1f, 0xFFFFE27A.toInt(), 0.4f) }
    }

    private fun joget() {
        val ketuk = t * 2.4f
        val sisi = if (floor(ketuk).toInt() % 2 == 0) 1f else -1f
        val x = ketuk % 1f
        val ayun = sin(x * PI).toFloat() * sisi
        // Lampu lantai disko.
        val lampu = intArrayOf(0xFFFF4D9A.toInt(), 0xFF35D3E8.toInt(), 0xFFFFD23F.toInt(), 0xFF8E5BEB.toInt())
        for (i in 0..5) kotak(3.4f + i * 5.05f, 29.6f, 4.4f, 2.6f, lampu[(i + floor(ketuk).toInt()) % 4], 0.6f)
        for (i in 0..3) { val a = -PI / 2 + (i - 1.5f) * 0.55f + sin(t * 3 + i) * 0.2f; val sinar = Path().apply { moveTo(16f, 2f); lineTo(16f + cos(a + PI).toFloat() * 30 - 3, 30f); lineTo(16f + cos(a + PI).toFloat() * 30 + 3, 30f); close() }; p.color = denganAlpha(lampu[(i + floor(ketuk).toInt()) % 4], 0.22f); k.drawPath(sinar, p) }
        ubah(putar = ayun * 13f, px = 16f, py = 28f, geserX = ayun * 2.6f, geserY = -abs(ayun) * 2.2f, sy = 1f - (1f - abs(ayun)) * 0.07f) {
            badan(warna = 0xFFFFCB3C.toInt())
            mataLengkung(mataKiri); mataLengkung(mataKanan)
            pipi(); mulutLebar(7.6f, 3.8f)
        }
        lengan(4.6f + ayun * 2f, if (sisi > 0) 10f else 19f, 0.8f, TELAPAK, -20f + ayun * 20f)
        lengan(27.4f + ayun * 2f, if (sisi > 0) 19f else 10f, 0.8f, TELAPAK, 20f + ayun * 20f, cermin = true)
        for (i in 0..2) { val umur = (t * 0.9f + i / 3f) % 1f; val nx = 5f + i * 11f; nada(nx + sin(umur * 7f) * 1.4f, 10f - umur * 9f, 1f - umur * 0.7f, lampu[i]) }
    }

    private fun nada(x: Float, y: Float, alpha: Float, warna: Int) {
        val c = denganAlpha(warna, alpha)
        kotak(x, y, 2.4f, 1.9f, c, 0.8f); kotak(x + 1f, y - 2.4f, 0.7f, 4.8f, c, 0.2f); kotak(x + 1.9f, y - 4.4f, 2.4f, 1.1f, c, 0.3f)
    }

    /** Tepuk tangan pelan yang tidak tulus. */
    private fun tepuk() {
        val daur = (t % 0.62f) / 0.62f
        val rapat = if (daur < 0.42f) (daur / 0.42f).let { it * it } else 1f - ((daur - 0.42f) / 0.58f)
        ubah(putar = -4f, geserY = if (daur in 0.42f..0.55f) 0.5f else 0f) {
            badan()
            // Mata malas yang melirik ke samping.
            for (x in floatArrayOf(mataKiri, mataKanan)) { kotak(x, barisMata, 5f, 5f, TINTA, 1.8f); kotak(x, barisMata, 4f, 4f, PUTIH, 1.4f); kotak(x + 0.9f, barisMata + 0.7f, 1.8f, 1.8f); kotak(x, barisMata - 1.5f, 5.2f, 2.4f, campur(KUNING, PUTIH, 0.25f), 0.5f); kotak(x, barisMata - 0.4f, 5.2f, 0.9f) }
            kotak(16.4f, barisMulut - 0.6f, 5.4f, 1.4f)
        }
        val celah = 1.9f + (1f - rapat) * 6.4f
        lengan(16f - celah, 25f, 0.98f, TELAPAK, 26f - (1f - rapat) * 14f)
        lengan(16f + celah, 25f, 0.98f, TELAPAK, -26f + (1f - rapat) * 14f, cermin = true)
        if (daur in 0.42f..0.72f) for (i in -2..2) { val a = -PI / 2 + i * 0.5f; val r = 6f + (daur - 0.42f) * 14f; kotak(16f + cos(a).toFloat() * r, 23f + sin(a).toFloat() * r, 1.2f, 1.2f, 0xFFFFE27A.toInt(), 0.3f) }
    }

    private fun dadah() {
        ubah(putar = gelombang(0.9f) * 4f + 4f) {
            badan()
            mataLengkung(mataKiri); mataLengkung(mataKanan)
            pipi(); senyum(5.6f)
        }
        ubah(putar = gelombang(2.4f) * 24f, px = 25.6f, py = 21f) { pola(TELAPAK, 25.8f, 13.4f, 1.24f, 0xFFFFE9B8.toInt()) }
        for (i in 0..1) { val umur = (t * 0.8f + i / 2f) % 1f; val x = 6f + i * 4f; val c = denganAlpha(JAMBU, 1f - umur); kotak(x - 0.9f, 9f - umur * 8f, 1.9f, 1.9f, c, 0.8f); kotak(x + 0.9f, 9f - umur * 8f, 1.9f, 1.9f, c, 0.8f); ubah(45f, x, 10f - umur * 8f) { kotak(x, 10f - umur * 8f, 2.2f, 2.2f, c, 0.3f) } }
    }
}
