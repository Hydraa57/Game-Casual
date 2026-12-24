package com.pixelmatrix.game.gambar

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.pixelmatrix.engine.PixelColor
import com.pixelmatrix.engine.PixelKind
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Bentuk pixel yang bisa dipilih pemain. Warna dan simbolnya tidak pernah berubah. */
enum class Kulit { PERMEN, RETRO, KRISTAL, KELERENG, NEON }

const val HITAM_BOM = 0xFF1A1230.toInt()
const val MERAH_BOM = 0xFFFF4D5A.toInt()
const val EMAS = 0xFFFFD23F.toInt()
const val MERAH_JAMBU = 0xFFFF6B9D.toInt()

fun campur(a: Int, b: Int, t: Float): Int {
    fun k(geser: Int): Int {
        val x = (a ushr geser) and 0xFF
        val y = (b ushr geser) and 0xFF
        return (x + (y - x) * t).roundToInt().coerceIn(0, 255) shl geser
    }
    return k(24) or k(16) or k(8) or k(0)
}

fun terang(c: Int, t: Float): Int = campur(c, 0xFFFFFFFF.toInt(), t)
fun gelap(c: Int, t: Float): Int = campur(c, 0xFF000000.toInt(), t)
fun denganAlpha(c: Int, a: Float): Int = (c and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).roundToInt() shl 24)

val PixelColor.argb: Int get() = rgb or (0xFF shl 24)

fun warnaPixel(warna: PixelColor, jenis: PixelKind): Int = when (jenis) {
    PixelKind.NORMAL -> warna.argb
    PixelKind.BOMB -> HITAM_BOM
    PixelKind.GOLD -> EMAS
    PixelKind.LIFE -> MERAH_JAMBU
}

/** Warna efek saat pixel ini diambil. Bom memercik merah, bukan hitam. */
fun warnaPercik(warna: PixelColor, jenis: PixelKind): Int =
    if (jenis == PixelKind.BOMB) MERAH_BOM else warnaPixel(warna, jenis)

/**
 * Menggambar satu pixel ke kanvas Android.
 *
 * Dipakai sekali per kombinasi lalu hasilnya disimpan sebagai bitmap
 * ([SimpananUbin]), jadi gradien dan kilaunya tidak dibayar ulang tiap frame.
 */
object PelukisPixel {
    fun lukis(
        k: Canvas,
        kulit: Kulit,
        warna: PixelColor,
        jenis: PixelKind,
        x: Float,
        y: Float,
        sisi: Float,
        simbol: Boolean,
    ) {
        val dasar = warnaPixel(warna, jenis)
        when (kulit) {
            Kulit.PERMEN -> permen(k, dasar, x, y, sisi)
            Kulit.RETRO -> retro(k, dasar, x, y, sisi)
            Kulit.KRISTAL -> kristal(k, dasar, x, y, sisi)
            Kulit.KELERENG -> kelereng(k, dasar, x, y, sisi)
            Kulit.NEON -> neon(k, if (jenis == PixelKind.BOMB) MERAH_BOM else dasar, x, y, sisi)
        }
        if (jenis == PixelKind.BOMB) bingkaiBom(k, kulit, x, y, sisi)

        val tinta = when {
            jenis == PixelKind.BOMB -> MERAH_BOM
            kulit == Kulit.NEON -> terang(dasar, 0.55f)
            else -> denganAlpha(gelap(dasar, 0.72f), 0.82f)
        }
        val cy = y + sisi * if (kulit == Kulit.PERMEN) 0.47f else 0.5f
        when (jenis) {
            PixelKind.BOMB -> ikon(k, Ikon.TENGKORAK, tinta, x + sisi / 2, cy, sisi * 0.52f)
            PixelKind.GOLD -> ikon(k, Ikon.BINTANG, tinta, x + sisi / 2, cy, sisi * 0.56f)
            PixelKind.LIFE -> ikon(k, Ikon.HATI, tinta, x + sisi / 2, cy, sisi * 0.52f)
            PixelKind.NORMAL -> if (simbol) bentuk(k, warna, tinta, x + sisi / 2, cy, sisi * 0.42f)
        }
    }

    private fun cat(warna: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = warna }

    private fun permen(k: Canvas, c: Int, x: Float, y: Float, s: Float) {
        val r = s * 0.27f
        val bibir = s * 0.09f
        k.drawRoundRect(x, y + bibir, x + s, y + s, r, r, cat(gelap(c, 0.42f)))
        val muka = cat(c)
        muka.shader = LinearGradient(0f, y, 0f, y + s, terang(c, 0.34f), c, Shader.TileMode.CLAMP)
        k.drawRoundRect(x, y, x + s, y + s - bibir, r, r, muka)
        val dalam = s * 0.065f
        muka.shader = LinearGradient(0f, y, 0f, y + s, terang(c, 0.16f), gelap(c, 0.05f), Shader.TileMode.CLAMP)
        k.drawRoundRect(x + dalam, y + dalam, x + s - dalam, y + s - bibir - dalam, r * 0.8f, r * 0.8f, muka)
        val kilau = cat(denganAlpha(-1, 0.72f))
        val t = s * 0.1f
        k.drawRoundRect(x + s * 0.17f, y + s * 0.12f, x + s * 0.55f, y + s * 0.12f + t, t, t, kilau)
        k.drawCircle(x + s * 0.68f, y + s * 0.12f + t / 2, t / 2, kilau)
    }

    /** Kotak 8-bit: sudutnya bertangga, bukan melengkung. */
    private fun retro(k: Canvas, c: Int, x: Float, y: Float, s: Float) {
        val u = s / 10f
        val p = Paint().apply { isAntiAlias = false }
        fun kotak(cx: Int, cy: Int, w: Int, h: Int, warna: Int) {
            p.color = warna
            k.drawRect(x + cx * u, y + cy * u, x + (cx + w) * u, y + (cy + h) * u, p)
        }
        kotak(1, 0, 8, 10, c)
        kotak(0, 1, 10, 8, c)
        val terangnya = terang(c, 0.48f)
        val gelapnya = gelap(c, 0.36f)
        kotak(1, 0, 8, 1, terangnya)
        kotak(0, 1, 1, 8, terangnya)
        kotak(1, 1, 1, 1, terangnya)
        kotak(1, 9, 8, 1, gelapnya)
        kotak(9, 1, 1, 8, gelapnya)
        kotak(8, 8, 1, 1, gelapnya)
        kotak(2, 2, 2, 1, denganAlpha(-1, 0.75f))
        kotak(2, 3, 1, 1, denganAlpha(-1, 0.75f))
    }

    /** Permata segi delapan: tiap sisi menangkap cahaya dari kiri atas. */
    private fun kristal(k: Canvas, c: Int, x: Float, y: Float, s: Float) {
        val a = s * 0.26f
        val luar = arrayOf(
            x + a to y, x + s - a to y, x + s to y + a, x + s to y + s - a,
            x + s - a to y + s, x + a to y + s, x to y + s - a, x to y + a,
        )
        val i = s * 0.2f
        val b = s * 0.36f
        val dalam = arrayOf(
            x + b to y + i, x + s - b to y + i, x + s - i to y + b, x + s - i to y + s - b,
            x + s - b to y + s - i, x + b to y + s - i, x + i to y + s - b, x + i to y + b,
        )
        val cahaya = floatArrayOf(0.55f, 0.28f, 0.02f, -0.2f, -0.42f, -0.3f, 0.08f, 0.38f)
        val p = cat(c)
        for (n in 0 until 8) {
            val m = (n + 1) % 8
            p.color = if (cahaya[n] >= 0) terang(c, cahaya[n]) else gelap(c, -cahaya[n])
            k.drawPath(
                Path().apply {
                    moveTo(luar[n].first, luar[n].second)
                    lineTo(luar[m].first, luar[m].second)
                    lineTo(dalam[m].first, dalam[m].second)
                    lineTo(dalam[n].first, dalam[n].second)
                    close()
                },
                p,
            )
        }
        p.shader = LinearGradient(x, y, x + s, y + s, terang(c, 0.3f), gelap(c, 0.04f), Shader.TileMode.CLAMP)
        k.drawPath(
            Path().apply {
                dalam.forEachIndexed { n, (px, py) -> if (n == 0) moveTo(px, py) else lineTo(px, py) }
                close()
            },
            p,
        )
        val kilau = cat(denganAlpha(-1, 0.85f))
        k.drawPath(
            Path().apply {
                moveTo(x + s * 0.27f, y + s * 0.31f)
                lineTo(x + s * 0.38f, y + s * 0.23f)
                lineTo(x + s * 0.52f, y + s * 0.23f)
                lineTo(x + s * 0.27f, y + s * 0.44f)
                close()
            },
            kilau.apply { alpha = 120 },
        )
    }

    private fun kelereng(k: Canvas, c: Int, x: Float, y: Float, s: Float) {
        val r = s / 2
        val p = cat(c)
        p.shader = RadialGradient(
            x + s * 0.36f, y + s * 0.3f, s * 0.78f,
            intArrayOf(terang(c, 0.55f), c, gelap(c, 0.5f)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP,
        )
        k.drawCircle(x + r, y + r, r, p)
        val pantul = cat(-1)
        pantul.shader = RadialGradient(
            x + r, y + s * 0.95f, s * 0.42f,
            denganAlpha(terang(c, 0.6f), 0.55f), denganAlpha(c, 0f), Shader.TileMode.CLAMP,
        )
        k.drawCircle(x + r, y + r, r * 0.96f, pantul)
        val kilau = cat(denganAlpha(-1, 0.85f))
        k.drawOval(RectF(x + s * 0.2f, y + s * 0.1f, x + s * 0.5f, y + s * 0.27f), kilau)
        k.drawCircle(x + s * 0.6f, y + s * 0.17f, s * 0.035f, kilau)
    }

    private fun neon(k: Canvas, c: Int, x: Float, y: Float, s: Float) {
        val r = s * 0.24f
        val g = s * 0.075f
        val kotak = RectF(x + g, y + g, x + s - g, y + s - g)
        val pendar = cat(denganAlpha(c, 0.75f)).apply {
            style = Paint.Style.STROKE
            strokeWidth = g * 1.7f
            maskFilter = BlurMaskFilter(g * 1.5f, BlurMaskFilter.Blur.NORMAL)
        }
        k.drawRoundRect(kotak, r, r, cat(campur(0xFF0B0716.toInt(), c, 0.24f)))
        k.drawRoundRect(kotak, r, r, pendar)
        k.drawRoundRect(kotak, r, r, cat(terang(c, 0.25f)).apply { style = Paint.Style.STROKE; strokeWidth = g })
    }

    /** Bom selalu berbingkai merah, apa pun kulitnya. Tidak boleh bisa disangka pixel lain. */
    private fun bingkaiBom(k: Canvas, kulit: Kulit, x: Float, y: Float, s: Float) {
        val t = s * 0.09f
        val p = cat(MERAH_BOM).apply { style = Paint.Style.STROKE; strokeWidth = t }
        when (kulit) {
            Kulit.KELERENG -> k.drawCircle(x + s / 2, y + s / 2, s / 2 - t / 2, p)
            Kulit.RETRO -> k.drawRect(x + t / 2, y + t / 2, x + s - t / 2, y + s - t / 2, p)
            Kulit.KRISTAL -> {
                val a = s * 0.26f
                val h = t / 2
                k.drawPath(
                    Path().apply {
                        moveTo(x + a, y + h); lineTo(x + s - a, y + h); lineTo(x + s - h, y + a); lineTo(x + s - h, y + s - a)
                        lineTo(x + s - a, y + s - h); lineTo(x + a, y + s - h); lineTo(x + h, y + s - a); lineTo(x + h, y + a); close()
                    },
                    p,
                )
            }
            else -> k.drawRoundRect(x + t / 2, y + t / 2, x + s - t / 2, y + s - t / 2, s * 0.24f, s * 0.24f, p)
        }
    }

    fun ikon(k: Canvas, pola: PolaPixel, warna: Int, cx: Float, cy: Float, ukuran: Float) {
        val u = ukuran / max(pola.lebar, pola.tinggi)
        val x0 = cx - pola.lebar * u / 2
        val y0 = cy - pola.tinggi * u / 2
        // Satu path, bukan banyak kotak: kotak terpisah meninggalkan garis tipis
        // di sela-selanya saat ukurannya bukan kelipatan pixel layar.
        val path = Path()
        var i = 0
        while (i < pola.kotak.size) {
            val x = x0 + pola.kotak[i] * u
            val y = y0 + pola.kotak[i + 1] * u
            path.addRect(x, y, x + u, y + u, Path.Direction.CW)
            i += 2
        }
        k.drawPath(path, cat(warna))
    }

    /** Simbol pembeda warna (▲ ● ■ ▼ ◆ ✚), dukungan buta warna. */
    fun bentuk(k: Canvas, warna: PixelColor, tinta: Int, cx: Float, cy: Float, d: Float) {
        val r = d / 2
        val p = cat(tinta).apply {
            style = Paint.Style.FILL_AND_STROKE
            strokeJoin = Paint.Join.ROUND
            strokeWidth = d * 0.14f
        }
        val s = r * 0.9f
        val path = Path()
        when (warna) {
            PixelColor.RED -> path.apply { moveTo(cx, cy - s); lineTo(cx + s, cy + s * 0.8f); lineTo(cx - s, cy + s * 0.8f); close() }
            PixelColor.YELLOW -> path.apply { moveTo(cx, cy + s); lineTo(cx + s, cy - s * 0.8f); lineTo(cx - s, cy - s * 0.8f); close() }
            PixelColor.BLUE -> path.addCircle(cx, cy, s * 0.92f, Path.Direction.CW)
            PixelColor.GREEN -> path.addRect(cx - s * 0.78f, cy - s * 0.78f, cx + s * 0.78f, cy + s * 0.78f, Path.Direction.CW)
            PixelColor.PURPLE -> path.apply { moveTo(cx, cy - s * 1.08f); lineTo(cx + s * 1.02f, cy); lineTo(cx, cy + s * 1.08f); lineTo(cx - s * 1.02f, cy); close() }
            PixelColor.ORANGE -> {
                val t = s * 0.3f
                path.addRect(cx - t, cy - s, cx + t, cy + s, Path.Direction.CW)
                path.addRect(cx - s, cy - t, cx + s, cy + t, Path.Direction.CW)
            }
        }
        k.drawPath(path, p)
    }
}

/** Ekspresi Piko, maskotnya. */
enum class Wajah { SENYUM, GIRANG, KAGET, SEDIH, KEDIP }

object PelukisPiko {
    fun lukis(k: Canvas, wajah: Wajah, x: Float, y: Float, s: Float, warna: Int = 0xFFFFCB3C.toInt()) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = s * 0.26f
        val bibir = s * 0.1f
        p.color = gelap(warna, 0.34f)
        k.drawRoundRect(x, y + bibir, x + s, y + s, r, r, p)
        p.shader = LinearGradient(0f, y, 0f, y + s, terang(warna, 0.6f), warna, Shader.TileMode.CLAMP)
        k.drawRoundRect(x, y, x + s, y + s - bibir, r, r, p)
        p.shader = null
        p.color = denganAlpha(-1, 0.8f)
        k.drawRoundRect(x + s * 0.16f, y + s * 0.1f, x + s * 0.52f, y + s * 0.2f, s * 0.05f, s * 0.05f, p)
        k.drawCircle(x + s * 0.64f, y + s * 0.15f, s * 0.05f, p)

        val u = s / 14f
        val tinta = 0xFF2A174F.toInt()
        fun kotak(cx: Float, cy: Float, w: Float, h: Float, c: Int = tinta) {
            p.color = c
            k.drawRoundRect(x + cx * u, y + cy * u, x + (cx + w) * u, y + (cy + h) * u, u * 0.2f, u * 0.2f, p)
        }
        when (wajah) {
            Wajah.SENYUM, Wajah.KAGET, Wajah.SEDIH -> {
                kotak(3.2f, 4.4f, 2.2f, 3f); kotak(8.6f, 4.4f, 2.2f, 3f)
                kotak(3.6f, 4.8f, 0.9f, 0.9f, -1); kotak(9f, 4.8f, 0.9f, 0.9f, -1)
            }
            Wajah.GIRANG -> for (ex in floatArrayOf(3f, 8.4f)) {
                kotak(ex, 5.4f, 0.9f, 1.4f); kotak(ex + 0.8f, 4.6f, 1f, 0.95f); kotak(ex + 1.7f, 5.4f, 0.9f, 1.4f)
            }
            Wajah.KEDIP -> { kotak(3f, 6f, 2.6f, 0.9f); kotak(8.4f, 6f, 2.6f, 0.9f) }
        }
        when (wajah) {
            Wajah.SENYUM, Wajah.KEDIP -> { kotak(4.2f, 8.2f, 1.1f, 1.1f); kotak(5.3f, 9.2f, 3.4f, 1.1f); kotak(8.7f, 8.2f, 1.1f, 1.1f) }
            Wajah.GIRANG -> { kotak(4.6f, 7.9f, 4.8f, 1.2f); kotak(5.1f, 9f, 3.8f, 1.2f); kotak(5.9f, 9.3f, 2.2f, 0.9f, MERAH_JAMBU) }
            Wajah.KAGET -> kotak(6f, 8.2f, 2f, 2.3f)
            Wajah.SEDIH -> { kotak(5.3f, 8.4f, 3.4f, 1.1f); kotak(4.2f, 9.4f, 1.1f, 1.1f); kotak(8.7f, 9.4f, 1.1f, 1.1f) }
        }
        if (wajah != Wajah.SEDIH) {
            kotak(1.5f, 7.9f, 1.6f, 1.1f, 0x8CFF7A59.toInt()); kotak(10.9f, 7.9f, 1.6f, 1.1f, 0x8CFF7A59.toInt())
        } else {
            kotak(3.4f, 7.7f, 0.9f, 1.5f, 0xFF6FC3FF.toInt())
        }
    }
}

/** Bitmap siap tempel untuk tiap pixel pada satu ukuran sel. */
class SimpananUbin(val kulit: Kulit, val sisi: Int) {
    /** Ruang ekstra di sekeliling ubin untuk pendar neon. */
    val tepi: Int = max(2, sisi / 10)
    val ukuran: Int = sisi + tepi * 2

    private val isi = arrayOfNulls<Bitmap>(16)

    fun ambil(warna: PixelColor, jenis: PixelKind, simbol: Boolean): Bitmap {
        val n = when (jenis) {
            PixelKind.NORMAL -> warna.ordinal * 2 + if (simbol) 1 else 0
            else -> 11 + jenis.ordinal
        }
        return isi[n] ?: Bitmap.createBitmap(ukuran, ukuran, Bitmap.Config.ARGB_8888).also {
            PelukisPixel.lukis(Canvas(it), kulit, warna, jenis, tepi.toFloat(), tepi.toFloat(), sisi.toFloat(), simbol)
            isi[n] = it
        }
    }

    /** Dilukis di awal supaya kemunculan pertama tidak membuat frame tersendat. */
    fun panaskan() {
        for (w in PixelColor.ALL) { ambil(w, PixelKind.NORMAL, true); ambil(w, PixelKind.NORMAL, false) }
        for (j in listOf(PixelKind.BOMB, PixelKind.GOLD, PixelKind.LIFE)) ambil(PixelColor.RED, j, true)
    }
}

/** Kontras WCAG antara dua warna; dijaga test untuk semua tema papan. */
fun kontras(a: Int, b: Int): Double {
    fun lum(c: Int): Double {
        fun k(geser: Int): Double {
            val v = ((c ushr geser) and 0xFF) / 255.0
            return if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * k(16) + 0.7152 * k(8) + 0.0722 * k(0)
    }
    val x = lum(a)
    val y = lum(b)
    return (max(x, y) + 0.05) / (min(x, y) + 0.05)
}
