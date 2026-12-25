package com.pixelmatrix.game.solo

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelmatrix.engine.BonusKind
import com.pixelmatrix.engine.BonusPhase
import com.pixelmatrix.engine.PixelColor
import com.pixelmatrix.engine.PixelKind
import com.pixelmatrix.game.LocalAlat
import com.pixelmatrix.game.R
import com.pixelmatrix.game.gambar.Kulit
import com.pixelmatrix.game.gambar.argb
import com.pixelmatrix.game.komponen.Teks
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.badan
import com.pixelmatrix.game.tema.judul

@StringRes
private fun namaBabak(jenis: BonusKind): Int = when (jenis) {
    BonusKind.GOLD_RAIN -> R.string.babak_hujan
    BonusKind.SWEEP -> R.string.babak_sapu
    BonusKind.MEMORY -> R.string.babak_pola
}

@Composable
private fun aturanBabak(b: HudBonus): String = when (b.jenis) {
    BonusKind.GOLD_RAIN -> stringResource(R.string.babak_hujan_isi)
    BonusKind.SWEEP -> stringResource(R.string.babak_sapu_isi, stringResource(namaWarna(b.warna)).lowercase())
    BonusKind.MEMORY -> stringResource(R.string.babak_pola_isi)
}

@Composable
private fun LambangBabak(b: HudBonus, ukuran: Dp, kulit: Kulit) = when (b.jenis) {
    BonusKind.GOLD_RAIN -> UbinContoh(PixelColor.YELLOW, ukuran, jenis = PixelKind.GOLD, kulit = kulit)
    BonusKind.SWEEP -> UbinContoh(b.warna, ukuran, kulit = kulit)
    BonusKind.MEMORY -> {
        val redup = LocalTema.current.selPapan
        val nyala = Color(b.warna.argb)
        Canvas(Modifier.size(ukuran).padding(ukuran * 0.06f)) {
            val petak = size.width * 0.28f
            val langkah = (size.width - petak) / 2
            for (i in 0..8) drawRoundRect(if (i == 1 || i == 5 || i == 6) nyala else redup, Offset(i % 3 * langkah, i / 3 * langkah), Size(petak, petak), CornerRadius(petak * 0.26f))
        }
    }
}

/** Menggantikan kartu target selama babak bonus, dengan ukuran yang sama supaya papannya tidak bergeser. */
@Composable
internal fun KartuBabak(b: HudBonus, kulit: Kulit, modifier: Modifier = Modifier) {
    val t = LocalTema.current
    val warna = if (b.jenis == BonusKind.GOLD_RAIN) Color(0xFFFFD23F) else Color(b.warna.argb)
    Row(
        modifier.latarTarget(t, warna, 0.34f).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LambangBabak(b, 68.dp, kulit)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 6.dp)) {
            Teks(stringResource(namaBabak(b.jenis)), badan(13.sp, true), warna = t.teksRedup, baris = 1)
            Teks(
                when (b.jenis) {
                    BonusKind.GOLD_RAIN -> stringResource(R.string.babak_hujan_ajak)
                    BonusKind.SWEEP -> stringResource(namaWarna(b.warna))
                    BonusKind.MEMORY -> stringResource(if (b.fase == BonusPhase.PLAY || b.fase == BonusPhase.RESULT) R.string.babak_pola_ulang else R.string.babak_pola_lihat)
                },
                judul(if (b.jenis == BonusKind.SWEEP) 34.sp else 23.sp), baris = if (b.jenis == BonusKind.SWEEP) 1 else 2,
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(74.dp)) {
            Teks("+${b.poin}", judul(24.sp, FontWeight.Bold), warna = warnaPoin(), baris = 1)
            if (b.tujuan > 0) Teks("${b.kena}/${b.tujuan}", badan(14.sp, true), warna = t.teksRedup)
        }
    }
}

@Composable
private fun warnaPoin(): Color = if (LocalTema.current.terang) Color(0xFFB54D0A) else Color(0xFFFFD23F)

/** Judul babak sebelum mulai dan poinnya sesudah selesai, di tengah papan. */
@Composable
internal fun TulisanBabak(b: HudBonus?, modifier: Modifier = Modifier) {
    val diam = LocalAlat.current.kurangiGerak
    AnimatedContent(
        b?.takeIf { it.fase == BonusPhase.READY || it.fase == BonusPhase.RESULT },
        modifier,
        transitionSpec = {
            (fadeIn(tween(120)) + if (diam) fadeIn() else scaleIn(spring(0.55f, 420f), 0.7f)) togetherWith fadeOut(tween(140))
        },
        contentAlignment = Alignment.Center,
        contentKey = { it?.fase },
        label = "babak",
    ) { isi ->
        if (isi == null) {
            Box(Modifier.fillMaxWidth())
            return@AnimatedContent
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .background(Color(0xE6150A33), RoundedCornerShape(24.dp))
                .padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val putih = Color.White
            val emas = Color(0xFFFFD23F)
            if (isi.fase == BonusPhase.READY) {
                Teks(stringResource(R.string.babak_bonus).uppercase(), badan(14.sp, true), warna = emas, rata = TextAlign.Center)
                Teks(stringResource(namaBabak(isi.jenis)), judul(34.sp, FontWeight.Bold), warna = putih, rata = TextAlign.Center)
                Teks(aturanBabak(isi), badan(17.sp, true), warna = putih, rata = TextAlign.Center)
                Teks(stringResource(R.string.babak_aman), badan(14.sp), warna = putih.copy(alpha = 0.75f), rata = TextAlign.Center)
            } else {
                Teks(
                    stringResource(if (isi.sempurna) R.string.babak_sempurna else if (isi.poin > 0) R.string.babak_selesai else R.string.babak_nol),
                    judul(24.sp), warna = putih, rata = TextAlign.Center,
                )
                Teks("+${isi.poin}", judul(52.sp, FontWeight.Bold), warna = emas, rata = TextAlign.Center)
            }
        }
    }
}
