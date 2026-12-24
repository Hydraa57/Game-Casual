package com.pixelmatrix.game.komponen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import com.pixelmatrix.engine.PixelColor
import com.pixelmatrix.engine.PixelKind
import com.pixelmatrix.game.LocalAlat
import com.pixelmatrix.game.gambar.HurufPixel
import com.pixelmatrix.game.gambar.Kulit
import com.pixelmatrix.game.gambar.PelukisPixel
import com.pixelmatrix.game.tema.LocalTema
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Latar seluruh aplikasi: matriks pixel yang hidup.
 *
 * Sel-selnya berombak pelan dan menyala di tempat layar disentuh. Digambar
 * ulang 30x per detik, bukan mengikuti kecepatan layar: gerakannya memang
 * lambat, dan di HP kelas bawah separuh kerjanya bisa dipakai papan.
 */
@Composable
fun LatarMatriks(modifier: Modifier = Modifier, tenang: Boolean = false, isi: @Composable () -> Unit) {
    val tema = LocalTema.current
    val diam = LocalAlat.current.kurangiGerak
    val jam = remember { mutableFloatStateOf(0f) }
    val sentuhan = remember { FloatArray(5 * 3) { -9f } }
    val berikut = remember { intArrayOf(0) }

    if (!diam) {
        LaunchedEffect(tenang) {
            val awal = withFrameNanos { it }
            val mulai = jam.floatValue
            var genap = false
            while (true) {
                withFrameNanos {
                    genap = !genap
                    if (genap) jam.floatValue = mulai + (it - awal) / 1e9f
                }
            }
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        // Pass awal dan tidak dikonsumsi: riaknya cuma menonton.
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        for (j in e.changes) if (j.changedToDownIgnoreConsumed()) {
                            val o = berikut[0] * 3
                            sentuhan[o] = j.position.x; sentuhan[o + 1] = j.position.y; sentuhan[o + 2] = jam.floatValue
                            berikut[0] = (berikut[0] + 1) % 5
                        }
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.verticalGradient(listOf(tema.latarAtas, tema.latarBawah)))
            val t = jam.floatValue
            val s = 32.dp.toPx()
            val celah = 2.5.dp.toPx()
            val r = CornerRadius(7.dp.toPx())
            val kolom = ceil(size.width / s).toInt()
            val baris = ceil(size.height / s).toInt()
            val ox = (size.width - kolom * s) / 2
            val kuat = if (tenang) 0.55f else 1f
            for (b in 0 until baris) for (k in 0 until kolom) {
                val g = sin(k * 0.55f + t * 0.5f) + sin(b * 0.4f - t * 0.35f) + sin((k + b) * 0.3f + t * 0.22f)
                var a = (0.045f + max(0f, g) * 0.045f) * kuat
                val x = ox + k * s
                val y = b * s
                if (!diam) for (n in 0 until 5) {
                    val lama = t - sentuhan[n * 3 + 2]
                    if (lama !in 0f..1.1f) continue
                    val dx = x + s / 2 - sentuhan[n * 3]
                    val dy = y + s / 2 - sentuhan[n * 3 + 1]
                    val jauh = sqrt(dx * dx + dy * dy)
                    val dekat = 1 - abs(jauh - lama * 620f * density / 2.6f) / (s * 1.6f)
                    if (dekat > 0) a += dekat * 0.38f * (1 - lama / 1.1f)
                }
                drawRoundRect(tema.sel, Offset(x + celah, y + celah), Size(s - celah * 2, s - celah * 2), r, alpha = min(1f, a))
            }
        }
        isi()
    }
}

/** "PIXEL MATRIX", ditulis dengan pixel gamenya sendiri. */
@Composable
fun LogoMatriks(modifier: Modifier = Modifier, lebarMaks: Dp = 420.dp) {
    val diam = LocalAlat.current.kurangiGerak
    val atas = remember { HurufPixel.susun("PIXEL") }
    val bawah = remember { HurufPixel.susun("MATRIX") }
    val jam = remember { mutableFloatStateOf(if (diam) 9f else 0f) }
    if (!diam) {
        LaunchedEffect(Unit) {
            val awal = withFrameNanos { it }
            while (true) withFrameNanos { jam.floatValue = (it - awal) / 1e9f }
        }
    }
    val lebar = max(atas.second, bawah.second)
    val ubin = remember { arrayOfNulls<android.graphics.Bitmap>(6) }
    val sisiUbin = remember { intArrayOf(0) }

    Canvas(
        modifier
            .fillMaxWidth()
            .aspectRatio(lebar / 12.6f)
            .clearAndSetSemantics { contentDescription = "Pixel Matrix" },
    ) {
        val s = size.width / lebar
        val sisi = max(4, (s * 0.94f).toInt())
        if (sisiUbin[0] != sisi) {
            sisiUbin[0] = sisi
            for (w in PixelColor.ALL) {
                ubin[w.ordinal] = android.graphics.Bitmap.createBitmap(sisi, sisi, android.graphics.Bitmap.Config.ARGB_8888).also {
                    PelukisPixel.lukis(android.graphics.Canvas(it), Kulit.PERMEN, w, PixelKind.NORMAL, 0f, 0f, sisi.toFloat(), false)
                }
            }
        }
        val t = jam.floatValue
        drawIntoCanvas { c ->
            val k = c.nativeCanvas
            fun kata(huruf: Pair<List<HurufPixel.Kotak>, Int>, y0: Float, geserWarna: Int, tunda: Float) {
                val x0 = (lebar - huruf.second) / 2f
                for (q in huruf.first) {
                    val kolom = x0 + q.x
                    // Jatuh ke tempatnya satu per satu, lalu berombak pelan.
                    val m = ((t - tunda - kolom * 0.022f - (4 - q.y) * 0.03f) / 0.42f).coerceIn(0f, 1f)
                    if (m <= 0f) continue
                    val x = m - 1
                    val mulus = 1 + 2.4f * x * x * x + 1.4f * x * x
                    val ombak = if (m >= 1f) sin(t * 1.7f - kolom * 0.33f) * 0.09f else 0f
                    val b = ubin[(q.urutanHuruf + geserWarna) % 6] ?: continue
                    k.drawBitmap(b, kolom * s, (y0 + q.y + ombak - (1 - mulus) * 7f) * s, null)
                }
            }
            kata(atas, 0.4f, 0, 0.05f)
            kata(bawah, 6.9f, 3, 0.25f)
        }
    }
}

