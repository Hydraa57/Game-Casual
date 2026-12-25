package com.pixelmatrix.game.emot

import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Dp
import com.pixelmatrix.game.LocalAlat
import kotlin.math.floor
import kotlin.math.min
import kotlinx.coroutines.delay

/** Gambar diam sebuah emot, untuk tombol dan koleksi. */
@Composable
fun EmotDiam(p: PilihanEmot, ukuran: Dp, modifier: Modifier = Modifier, muka: MukaPixel? = LocalAlat.current.emot.muka) {
    val m = muka.takeIf { p.wajah }
    Canvas(modifier.size(ukuran)) {
        drawIntoCanvas { PelukisEmot.lukis(it.nativeCanvas, p.emot, m, 0f, 0f, 0f, size.minDimension, diam = true) }
    }
}

/** Muka pixel apa adanya, tanpa raut. */
@Composable
fun MukaDiam(muka: MukaPixel, ukuran: Dp, modifier: Modifier = Modifier) {
    val cat = remember { Paint().apply { isFilterBitmap = false } }
    Canvas(modifier.size(ukuran)) {
        drawIntoCanvas { it.nativeCanvas.drawBitmap(muka.gambar, null, RectF(0f, 0f, size.width, size.height), cat) }
    }
}

/**
 * Satu emot yang bergerak sekali dari awal sampai habis, lalu [onSelesai].
 *
 * Ganti kuncinya (`key`) untuk mengulang. Suaranya bukan urusan gambar ini;
 * yang diambil cuma keras-pelannya, untuk menggerakkan mulutnya.
 */
@Composable
fun EmotGerak(e: Emot, muka: MukaPixel?, ukuran: Dp, modifier: Modifier = Modifier, onSelesai: () -> Unit = {}) {
    val alat = LocalAlat.current
    val diam = alat.kurangiGerak
    val selesai by rememberUpdatedState(onSelesai)
    var t by remember { mutableFloatStateOf(0f) }
    val mulut = remember(e, muka) { alat.suara.mulutEmot(e, muka?.suara) }
    LaunchedEffect(Unit) {
        if (diam) delay((Emot.LAMA * 1000).toLong())
        else {
            val awal = withFrameNanos { it }
            while (t < Emot.LAMA) withFrameNanos { t = (it - awal) / 1e9f }
        }
        selesai()
    }
    Canvas(modifier.size(ukuran)) {
        drawIntoCanvas { PelukisEmot.lukis(it.nativeCanvas, e, muka, min(t, Emot.LAMA), 0f, 0f, size.minDimension, diam, mulut) }
    }
}

/** Beberapa emot bergantian tanpa henti, untuk contoh yang dipajang. */
@Composable
fun EmotBerputar(isi: List<Pair<Emot, MukaPixel?>>, ukuran: Dp, modifier: Modifier = Modifier) {
    if (LocalAlat.current.kurangiGerak) { EmotDiam(PilihanEmot(isi.first().first, isi.first().second != null), ukuran, modifier, isi.first().second); return }
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { val awal = withFrameNanos { it }; while (true) withFrameNanos { t = (it - awal) / 1e9f } }
    Canvas(modifier.size(ukuran)) {
        val putaran = floor(t / Emot.LAMA).toInt()
        val (e, m) = isi[putaran % isi.size]
        drawIntoCanvas { PelukisEmot.lukis(it.nativeCanvas, e, m, t - putaran * Emot.LAMA, 0f, 0f, size.minDimension) }
    }
}
