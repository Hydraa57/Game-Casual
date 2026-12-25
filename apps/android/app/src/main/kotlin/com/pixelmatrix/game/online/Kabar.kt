package com.pixelmatrix.game.online

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelmatrix.game.LocalAlat
import com.pixelmatrix.game.R
import com.pixelmatrix.game.komponen.Teks
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.badan
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Kenapa seorang pemain diam. Yang tidak diam cukup diwakili pingnya. */
enum class Kabar(@StringRes val label: Int, @StringRes val arti: Int, val latar: Color, val tinta: Color) {
    LAG(R.string.kabar_lag, R.string.kabar_lag_arti, Color(0xFFD6333F), Color.White),
    AFK(R.string.kabar_afk, R.string.kabar_afk_arti, Color(0xFFFFC531), Color(0xFF3B2200)),
    KO(R.string.kabar_ko, R.string.kabar_ko_arti, Color(0xFF7CC4FF), Color(0xFF06223F)),
    PUTUS(R.string.kabar_putus, R.string.kabar_putus_arti, Color(0xFF8A1F2B), Color.White),
    MATI(R.string.kabar_mati, R.string.kabar_mati_arti, Color(0xFF4A4658), Color.White),
    KELUAR(R.string.kabar_keluar, R.string.kabar_keluar_arti, Color(0xFF4A4658), Color.White),
    ;

    /** Tidak akan mengetuk lagi, atau tidak bisa: barisnya ikut diredupkan. */
    val redup: Boolean get() = this == PUTUS || this == MATI || this == KELUAR
}

/**
 * Yang sudah pasti didahulukan dari dugaan, dan keadaan mainnya didahulukan dari
 * keadaan sinyalnya: lawan yang sudah mati tidak perlu lagi dibilang lag.
 */
fun BarisSkor.kabar(): Kabar? = when {
    presence == "left" -> Kabar.KELUAR
    eliminated -> Kabar.MATI
    !connected || presence == "offline" -> Kabar.PUTUS
    frozenMs > 0 -> Kabar.KO
    presence == "afk" -> Kabar.AFK
    presence == "lag" -> Kabar.LAG
    else -> null
}

/** Batasnya sama dengan `LATENCY_GOOD_MAX_MS` dan `LATENCY_FAIR_MAX_MS` di server. */
private fun batang(ms: Int) = if (ms <= 90) 3 else if (ms <= 200) 2 else 1

private val HIJAU = Color(0xFF63C74D)
private val KUNING = Color(0xFFFFC531)
private val MERAH = Color(0xFFFF5C6A)

/** Tiga batang sinyal, sebanyak yang pantas untuk [ms]; kosong selama belum terukur. */
@Composable
fun BatangSinyal(ms: Int?, modifier: Modifier = Modifier) {
    val t = LocalTema.current
    val isi = ms?.let(::batang) ?: 0
    val warna = when (isi) { 3 -> if (t.terang) Color(0xFF2E9E45) else HIJAU; 2 -> if (t.terang) Color(0xFFD98A00) else KUNING; else -> if (t.terang) Color(0xFFD6333F) else MERAH }
    val mati = t.teksRedup.copy(alpha = 0.3f)
    Canvas(modifier.width(13.dp).height(11.dp)) {
        val w = 3.dp.toPx()
        val r = CornerRadius(1.dp.toPx())
        for (i in 0 until 3) {
            val h = size.height * (0.4f + 0.3f * i)
            drawRoundRect(if (i < isi) warna else mati, Offset(i * (w + 2.dp.toPx()), size.height - h), Size(w, h), r)
        }
    }
}

/**
 * Sinyal seorang pemain: pingnya selama ia bermain, atau alasannya kalau diam.
 *
 * [ringkas] menghilangkan angkanya, untuk daftar yang tempatnya sempit. Bot tidak
 * punya jaringan, jadi cukup disebut bot.
 */
@Composable
fun Sinyal(p: BarisSkor, modifier: Modifier = Modifier, ringkas: Boolean = false, sempit: Boolean = false, paksa: Kabar? = null) {
    val k = paksa ?: p.kabar()
    val ms = p.latencyMs?.roundToInt()
    val arti = when {
        k != null -> stringResource(k.arti)
        p.bot != null -> stringResource(R.string.kabar_bot)
        ms != null -> stringResource(R.string.kabar_ping, ms)
        else -> stringResource(R.string.kabar_belum)
    }
    Box(modifier.clearAndSetSemantics { contentDescription = "${p.nickname}: $arti" }, contentAlignment = Alignment.CenterStart) {
        when {
            k != null -> LencanaKabar(k, if (k == Kabar.KO) " ${ceil(p.frozenMs / 1000).toInt()}" else "", sempit)
            p.bot != null -> Teks(stringResource(R.string.kabar_bot), badan(12.sp, true), warna = LocalTema.current.teksRedup, baris = 1)
            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                BatangSinyal(ms)
                if (!ringkas && ms != null) Teks("${ms}ms", badan(12.sp, true), Modifier.padding(start = 4.dp), warna = LocalTema.current.teksRedup, baris = 1)
            }
        }
    }
}

/** Muncul dengan sedikit lompatan, supaya terlihat dari sudut mata yang sedang di papan. */
@Composable
fun LencanaKabar(k: Kabar, tambahan: String = "", sempit: Boolean = false) {
    val diam = LocalAlat.current.kurangiGerak
    val besar = remember(k) { Animatable(if (diam) 1f else 1.45f) }
    LaunchedEffect(k) { besar.animateTo(1f, spring(0.45f, Spring.StiffnessMediumLow)) }
    Box(
        Modifier.graphicsLayer { scaleX = besar.value; scaleY = besar.value }
            .clip(RoundedCornerShape(5.dp)).background(k.latar).padding(horizontal = if (sempit) 3.dp else 5.dp, vertical = 1.dp),
    ) { Teks(stringResource(k.label) + tambahan, badan(if (sempit) 10.sp else 11.sp, true), warna = k.tinta, baris = 1) }
}
