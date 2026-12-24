package com.pixelmatrix.game.solo

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelmatrix.game.LocalAlat
import com.pixelmatrix.game.R
import com.pixelmatrix.game.gambar.Ikon
import com.pixelmatrix.game.komponen.BilahPixel
import com.pixelmatrix.game.komponen.IkonPixel
import com.pixelmatrix.game.komponen.Teks
import com.pixelmatrix.game.suara.Efek
import com.pixelmatrix.game.suara.Getaran
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.judul
import kotlin.math.roundToInt

/** Dua geseran suara yang sama, dipakai di layar jeda dan di Pengaturan. */
@Composable
fun PengaturSuara(modifier: Modifier = Modifier) {
    val alat = LocalAlat.current
    val s = alat.gudang.setelan
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Geseran(stringResource(R.string.musik), s.musik, {}) { v ->
            alat.gudang.ubahSetelan { it.copy(musik = v) }
            alat.terapkanSetelan()
        }
        Geseran(stringResource(R.string.efek_suara), s.efek, { alat.suara.main(Efek.EMAS) }) { v ->
            alat.gudang.ubahSetelan { it.copy(efek = v) }
            alat.terapkanSetelan()
        }
    }
}

private const val TINGKAT = 10

/** Geseran sepuluh pixel: tiap kotak satu tingkat, terasa berdetak saat digeser. */
@Composable
private fun Geseran(nama: String, nilai: Float, onLepas: () -> Unit, onUbah: (Float) -> Unit) {
    val alat = LocalAlat.current
    val t = LocalTema.current
    val sekarang by rememberUpdatedState(nilai)
    val ubah by rememberUpdatedState(onUbah)
    val lepas by rememberUpdatedState(onLepas)

    fun setel(v: Float) {
        val baru = (v.coerceIn(0f, 1f) * TINGKAT).roundToInt() / TINGKAT.toFloat()
        if (baru != sekarang) { alat.getar.rasakan(Getaran.TIPIS); ubah(baru) }
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IkonPixel(if (nilai > 0f) Ikon.SUARA else Ikon.BISU, t.teksRedup, 18.dp)
        Teks(nama, judul(16.sp), Modifier.width(72.dp).then(Modifier), rata = androidx.compose.ui.text.style.TextAlign.Center)
        Box(
            Modifier
                .weight(1f)
                .height(48.dp)
                .semantics {
                    contentDescription = nama
                    progressBarRangeInfo = ProgressBarRangeInfo(nilai, 0f..1f, TINGKAT - 1)
                    setProgress { setel(it); true }
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val awal = awaitFirstDown()
                        fun dari(x: Float) = setel(x / size.width + 0.04f)
                        dari(awal.position.x)
                        horizontalDrag(awal.id) { dari(it.position.x); it.consume() }
                        lepas()
                    }
                },
            contentAlignment = Alignment.Center,
        ) { BilahPixel(nilai, TINGKAT, t.aksen, Modifier.fillMaxWidth(), 22.dp) }
    }
}
