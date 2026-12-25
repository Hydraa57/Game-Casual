package com.pixelmatrix.game.papan

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.content.res.ResourcesCompat
import com.pixelmatrix.engine.Pixel
import com.pixelmatrix.game.R
import com.pixelmatrix.game.gambar.Kulit
import com.pixelmatrix.game.gambar.SimpananUbin
import com.pixelmatrix.game.gambar.denganAlpha
import com.pixelmatrix.game.tema.LocalTema
import kotlin.math.max

/** Dipegang pemilik papan supaya ia bisa memakai bitmap yang sama untuk efek. */
class UbinPapan(private val kulit: Kulit) {
    var simpanan: SimpananUbin? = null
        private set

    fun siapkan(sisiSel: Float) {
        val sisi = max(8, (sisiSel * 0.86f).toInt())
        if (simpanan?.sisi != sisi) simpanan = SimpananUbin(kulit, sisi).also { it.panaskan() }
    }

    fun ambil(p: Pixel, simbol: Boolean): Bitmap? = simpanan?.ambil(p.color, p.kind, simbol)
}

/**
 * Papan permainan: satu kanvas, digambar ulang tiap frame lewat [frame].
 *
 * Yang dibaca di dalam blok gambar hanya [frame], jadi tiap frame cuma
 * mengulang fase gambar. Tidak ada komposisi maupun tata letak ulang.
 */
@Composable
fun Papan(
    sumber: SumberPapan,
    efek: EfekPapan,
    ubin: UbinPapan,
    frame: LongState,
    simbol: Boolean,
    warnaLampu: Color,
    keterangan: String,
    modifier: Modifier = Modifier,
    onSentuh: (baris: Int, kolom: Int) -> Unit,
) {
    val tema = LocalTema.current
    val konteks = LocalContext.current
    val sentuh by rememberUpdatedState(onSentuh)
    var lebar by remember { mutableIntStateOf(0) }
    val huruf = remember { ResourcesCompat.getFont(konteks, R.font.fredoka_bold) }
    remember(efek, huruf) { huruf?.let(efek::hurufTeks); true }

    Canvas(
        modifier
            .aspectRatio(1f)
            .onSizeChanged { lebar = it.width }
            .semantics { contentDescription = keterangan }
            .pointerInput(sumber.ukuran) {
                val n = sumber.ukuran
                awaitPointerEventScope {
                    while (true) {
                        val kejadian = awaitPointerEvent()
                        for (jari in kejadian.changes) {
                            if (!jari.changedToDownIgnoreConsumed()) continue
                            val bingkai = size.width * BINGKAI
                            val sel = (size.width - bingkai * 2) / n
                            // Ketukan di bingkai dihitung ke sel terdekat: jempol
                            // sering meleset sedikit di tepi papan.
                            val kolom = ((jari.position.x - bingkai) / sel).toInt().coerceIn(0, n - 1)
                            val baris = ((jari.position.y - bingkai) / sel).toInt().coerceIn(0, n - 1)
                            sentuh(baris, kolom)
                            jari.consume()
                        }
                    }
                }
            },
    ) {
        frame.longValue
        val sisi = size.width
        if (sisi <= 0f) return@Canvas
        val n = sumber.ukuran
        val bingkai = sisi * BINGKAI
        val sel = (sisi - bingkai * 2) / n
        ubin.siapkan(sel)
        val dt = 1 / 60f

        drawIntoCanvas { c ->
            val k = c.nativeCanvas
            val simpanan = ubin.simpanan ?: return@drawIntoCanvas
            k.save()
            k.translate(efek.geserX() * sel, efek.geserY() * sel)

            catLatar.color = tema.bingkai.toArgb()
            val r = sisi * 0.055f
            k.drawRoundRect(0f, 0f, sisi, sisi, r, r, catLatar)
            catLatar.color = tema.papan.toArgb()
            val d = bingkai * 0.86f
            k.drawRoundRect(d, d, sisi - d, sisi - d, r * 0.55f, r * 0.55f, catLatar)

            val tebal = bingkai * 0.52f
            val o = bingkai * 0.17f
            k.save()
            k.translate(o, o)
            efek.gambarLampu(k, sisi - o * 2, tebal, denganAlpha(tema.papan.toArgb(), 0.55f), warnaLampu.toArgb())
            k.restore()

            k.translate(bingkai, bingkai)
            efek.gambarSel(k, sel, tema.selPapan.toArgb())
            val petak = sumber.petak
            efek.gambarUbin(k, sel, simpanan.tepi, sumber, dt, tanpaPixel = petak != null) { p ->
                simpanan.ambil(p.color, p.kind, simbol && !sumber.sembunyikanSimbol(p))
            }
            if (petak != null) efek.gambarPetak(k, sel, petak, tema.selPapan.toArgb())
            if (efek.kilat > 0f) {
                catLatar.color = denganAlpha(efek.warnaKilat, efek.kilat * 0.6f)
                k.drawRoundRect(0f, 0f, n * sel, n * sel, sel * 0.2f, sel * 0.2f, catLatar)
            }
            efek.gambarAtas(k, sel)
            k.restore()
        }
    }
}

const val BINGKAI = 0.041f
private val catLatar = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
