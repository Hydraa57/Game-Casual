package com.pixelmatrix.game.pembuka

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pixelmatrix.game.Alat
import com.pixelmatrix.game.suara.Efek
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

private val GELAP = Color(0xFF0E1014)
private val ORANYE = Color(0xFFFF8A1F)
private val ABU = Color(0xFFA5AAB8)

/** dp per satuan kisi huruf saat H masih sendirian; sama dengan drawable/splash_ikon. */
private const val BESAR = 1.12f

// Naskah adegan, dalam milidetik sejak suaranya siap. Efek.PEMBUKA mengikuti angka yang sama.
private const val KENA = 190f
private const val GESER = 430f
private const val LAMA_GESER = 430f
private const val HURUF = 520f
private const val JEDA_HURUF = 70f
private const val DEV = 860f
/** Logo sudah diam: saat paling aman menyusun beranda di belakangnya. */
private const val SIAPKAN = 1180f
private const val BUKA = 1750f
private const val LAMA_BUKA = 520f
/** Menunggu suara paling lama segini, supaya HP lambat tidak tertahan di layar gelap. */
private const val TUNGGU_SUARA = 700L

/**
 * Logo pembuatnya sebelum beranda.
 *
 * Layar awal Android menampilkan dua tiang, tanda jeda. Begitu game siap, tombol
 * putar menancap di tengahnya dan keduanya jadi huruf H. Ketuk untuk melewati.
 *
 * [onSiapkan] dipanggil sebelum tirainya terbuka: beranda harus mulai disusun.
 * [onBuka] saat tirai mulai terbuka, [onSelesai] saat sudah hilang.
 */
@Composable
fun Pembuka(alat: Alat, onSiapkan: () -> Unit, onBuka: () -> Unit, onSelesai: () -> Unit) {
    val siapkan by rememberUpdatedState(onSiapkan)
    val buka by rememberUpdatedState(onBuka)
    val selesai by rememberUpdatedState(onSelesai)
    val tenang = remember { alat.kurangiGerak }
    var t by remember { mutableFloatStateOf(if (tenang) SIAPKAN else 0f) }
    var tirai by remember { mutableFloatStateOf(0f) }
    var lewati by remember { mutableStateOf(false) }
    val gambar = remember { GambarPembuka() }

    LaunchedEffect(Unit) {
        withTimeoutOrNull(TUNGGU_SUARA) { while (!alat.suara.siap && !lewati) delay(16) }
        if (!tenang && !lewati) alat.suara.main(Efek.PEMBUKA, keras = 0.6f)
        var awal = withFrameNanos { it }
        val mulai = if (tenang) SIAPKAN else 0f
        val akhir = if (tenang) SIAPKAN + 900f else BUKA
        var sudahSiapkan = false
        while (t < akhir && !lewati) {
            t = mulai + (withFrameNanos { it } - awal) / 1e6f
            if (t >= SIAPKAN && !sudahSiapkan) { sudahSiapkan = true; siapkan() }
        }
        if (!sudahSiapkan) siapkan()
        // Beranda digambar penuh dulu di balik tirai, baru tirainya bergerak.
        repeat(2) { withFrameNanos { } }
        buka()
        awal = withFrameNanos { it }
        val lama = if (tenang) 160f else LAMA_BUKA
        while (tirai < 1f) tirai = min(1f, (withFrameNanos { it } - awal) / 1e6f / lama)
        selesai()
    }

    Canvas(
        Modifier
            .fillMaxSize()
            .semantics { contentDescription = "HFDZ Dev" }
            // Semua sentuhan berhenti di sini, supaya tidak menembus ke tombol beranda.
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume(); lewati = true } },
    ) {
        if (tenang) {
            drawRect(GELAP, alpha = 1f - tirai)
            gambar.logo(this, t, 1f - tirai, 1f)
        } else {
            gambar.tirai(this, tirai)
            if (tirai < 0.4f) gambar.logo(this, t, 1f - tirai / 0.4f, 1f + tirai * 0.16f)
        }
    }
}

/** Logo HFDZ Dev yang diam. Tingginya mengikuti lebar; [tiang] warna hurufnya. */
@Composable
fun LogoHfdzDev(tiang: Color, kecil: Color, modifier: Modifier = Modifier) {
    val gambar = remember { GambarPembuka() }
    Canvas(modifier.aspectRatio(LogoHfdz.LEBAR / LogoHfdz.TINGGI).semantics { contentDescription = "HFDZ Dev" }) {
        gambar.diam(this, tiang, kecil)
    }
}

/** Semua yang tergambar di pembuka. Bentuk hurufnya dibaca sekali saja. */
private class GambarPembuka {
    private fun huruf(d: String): Path = PathParser().parsePathString(d).toPath().apply { fillType = PathFillType.EvenOdd }

    private val tiangKiri = huruf(LogoHfdz.TIANG_KIRI)
    private val tiangKanan = huruf(LogoHfdz.TIANG_KANAN)
    private val putar = huruf(LogoHfdz.PUTAR)
    private val besar = listOf(huruf(LogoHfdz.F), huruf(LogoHfdz.D), huruf(LogoHfdz.Z)).map { it to it.getBounds() }
    private val kecil = listOf(huruf(LogoHfdz.KECIL_D), huruf(LogoHfdz.KECIL_E), huruf(LogoHfdz.KECIL_V))

    private class Serpih(val sudut: Float, val jauh: Float, val sisi: Float, val oranye: Boolean)

    private val acak = Random(21)
    private val serpihan = List(18) {
        // Lebih banyak yang terlempar searah tombol putarnya.
        val sudut = (acak.nextFloat() - 0.5f) * PI.toFloat() * 1.5f
        Serpih(sudut, 26f + acak.nextFloat() * 62f, 3f + acak.nextFloat() * 5f, acak.nextFloat() < 0.75f)
    }
    private val giliran = FloatArray(1024) { acak.nextFloat() }

    fun diam(d: DrawScope, tiang: Color, warnaKecil: Color) = with(d) {
        scale(size.width / LogoHfdz.LEBAR, Offset.Zero) {
            drawPath(putar, ORANYE)
            drawPath(tiangKiri, tiang)
            drawPath(tiangKanan, tiang)
            for ((jalur, _) in besar) drawPath(jalur, tiang)
            for (jalur in kecil) drawPath(jalur, warnaKecil)
        }
    }

    fun logo(d: DrawScope, t: Float, alpha: Float, zum: Float) = with(d) {
        val k = halus(bagian(t, GESER, LAMA_GESER))
        val akhir = min(size.width * 0.72f, 420.dp.toPx()) / LogoHfdz.LEBAR
        val s = campur(BESAR * density, akhir, k) * zum * (1f + 0.018f * bagian(t, DEV, BUKA - DEV))
        // Titik di kisi huruf yang jatuh tepat di tengah layar: mula-mula tengah H, lalu tengah seluruh logo.
        val tx = campur(45f, LogoHfdz.LEBAR / 2, k)
        val ty = campur(50f, LogoHfdz.TINGGI / 2, k)
        withTransform({
            translate(size.width / 2, size.height / 2)
            scale(s, s, Offset.Zero)
            translate(-tx, -ty)
        }) {
            tanda(t, alpha, size.width / 2 / s + 60f)
            besar.forEachIndexed { i, (jalur, kotak) ->
                val p = lentur(bagian(t, HURUF + i * JEDA_HURUF, 330f))
                if (p <= 0f) return@forEachIndexed
                clipRect(kotak.left - 3f, -4f, kotak.right + 8f, 104f) {
                    translate(left = -(kotak.width + 8f) * (1f - p)) { drawPath(jalur, Color.White, alpha) }
                }
            }
            kecil.forEachIndexed { i, jalur ->
                val p = halus(bagian(t, DEV + i * 60f, 260f))
                if (p > 0f) translate(top = 9f * (1f - p)) { drawPath(jalur, ABU, alpha * p) }
            }
        }
    }

    /** Huruf H: dua tiang jeda, lalu tombol putar yang menancap di antaranya. */
    private fun DrawScope.tanda(t: Float, alpha: Float, jarak: Float) {
        val kena = t - KENA
        // Tersentak ke kanan lalu kembali, sekali ayun.
        val sentak = if (kena > 0f) exp(-kena / 85f) * cos(kena / 60f) else 0f
        if (kena < 0f) {
            if (t > 0f) {
                val p = (t / KENA).pow(1.7f)
                val mundur = -jarak * (1f - p)
                val ekor = 150f * (1f - p * 0.55f)
                drawRect(
                    Brush.horizontalGradient(listOf(ORANYE.copy(alpha = 0f), ORANYE.copy(alpha = 0.75f)), 26f + mundur - ekor, 26f + mundur),
                    Offset(26f + mundur - ekor, 34f), Size(ekor, 32f), alpha,
                )
                translate(left = mundur) { scale(1.35f, 0.86f, Offset(67f, 50f)) { drawPath(putar, ORANYE, alpha) } }
            }
        } else {
            translate(left = 5f * sentak) { drawPath(putar, ORANYE, alpha) }
        }
        translate(left = 3f * sentak) { drawPath(tiangKiri, Color.White, alpha) }
        translate(left = 11f * sentak) { drawPath(tiangKanan, Color.White, alpha) }
        val u = bagian(t, KENA, 430f)
        if (u > 0f && u < 1f) {
            val maju = 1f - (1f - u).pow(3)
            for (x in serpihan) {
                val sisi = x.sisi * (1f - u * u)
                val px = 70f + cos(x.sudut) * x.jauh * maju
                val py = 50f + sin(x.sudut) * x.jauh * maju + 14f * u * u
                drawRect(if (x.oranye) ORANYE else Color.White, Offset(px - sisi / 2, py - sisi / 2), Size(sisi, sisi), alpha)
            }
        }
    }

    /** Latar gelap yang pecah jadi pixel dari kiri ke kanan, searah tombol putar. */
    fun tirai(d: DrawScope, buka: Float) = with(d) {
        if (buka <= 0f) { drawRect(GELAP); return }
        val kolom = 9
        val sisi = size.width / kolom
        val baris = ceil(size.height / sisi).toInt()
        for (b in 0 until baris) for (a in 0 until kolom) {
            val untung = giliran[(b * kolom + a) % giliran.size]
            val mulai = (a / (kolom - 1f) * 0.6f + untung * 0.4f) * 0.55f
            val p = ((buka - mulai) / 0.45f).coerceIn(0f, 1f)
            if (p >= 1f) continue
            val kini = if (p <= 0f) sisi + 1f else sisi * (1f - p * p)
            // Sebagian kecil sempat menyala oranye sebelum hilang.
            val warna = if (untung > 0.78f) lerp(GELAP, ORANYE, min(1f, p * 3f)) else GELAP
            drawRect(warna, Offset((a + 0.5f) * sisi - kini / 2, (b + 0.5f) * sisi - kini / 2), Size(kini, kini))
        }
    }

    private fun bagian(t: Float, dari: Float, lama: Float) = ((t - dari) / lama).coerceIn(0f, 1f)
    private fun campur(a: Float, b: Float, k: Float) = a + (b - a) * k
    private fun halus(x: Float) = if (x < 0.5f) 4f * x * x * x else 1f - (2f - 2f * x).pow(3) / 2f
    /** Keluar cepat, lewat sedikit, lalu pas. */
    private fun lentur(x: Float): Float { val y = x - 1f; return if (x <= 0f) 0f else 1f + 2.1f * y * y * y + 1.1f * y * y }
}
