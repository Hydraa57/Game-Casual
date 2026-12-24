package com.pixelmatrix.game.layar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelmatrix.engine.Cell
import com.pixelmatrix.engine.Pixel
import com.pixelmatrix.engine.PixelColor
import com.pixelmatrix.engine.PixelKind
import com.pixelmatrix.game.Alat
import com.pixelmatrix.game.LocalAlat
import com.pixelmatrix.game.R
import com.pixelmatrix.game.gambar.Wajah
import com.pixelmatrix.game.gambar.argb
import com.pixelmatrix.game.komponen.BilahPixel
import com.pixelmatrix.game.komponen.Kartu
import com.pixelmatrix.game.komponen.Piko
import com.pixelmatrix.game.komponen.Teks
import com.pixelmatrix.game.komponen.Tombol
import com.pixelmatrix.game.komponen.TombolLembut
import com.pixelmatrix.game.papan.EfekPapan
import com.pixelmatrix.game.papan.Papan
import com.pixelmatrix.game.papan.SumberPapan
import com.pixelmatrix.game.papan.UbinPapan
import com.pixelmatrix.game.solo.Hud
import com.pixelmatrix.game.solo.KartuTarget
import com.pixelmatrix.game.solo.LayarPenuh
import com.pixelmatrix.game.solo.PutarFrame
import com.pixelmatrix.game.suara.Efek
import com.pixelmatrix.game.suara.Getaran
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.badan
import com.pixelmatrix.game.tema.judul

/** Latihan empat langkah di papan 4x4. Dimainkan, bukan dibaca. */
internal class Latihan(private val alat: Alat) : SumberPapan {
    override val ukuran = 4
    override var pixels: List<Pixel> = emptyList()
        private set
    private var jam = 0f
    val efek = EfekPapan(4).apply { kurangiGerak = alat.kurangiGerak }
    val ubin = UbinPapan(alat.gudang.setelan.kulit)
    val frame = mutableLongStateOf(0L)
    var langkah by mutableIntStateOf(0)
        private set
    var target by mutableStateOf(PixelColor.RED)
        private set
    var combo by mutableIntStateOf(0)
        private set
    var keliru by mutableStateOf(false)
        private set
    private var tunda = 0f

    override fun umur(p: Pixel) = jam - p.spawnedAtMs.toFloat()
    override fun sisa(p: Pixel) = 1f
    override fun sembunyikanSimbol(p: Pixel) = false

    init { siapkan() }

    private fun pasang(vararg isi: Triple<Int, Int, PixelColor>) {
        pixels = isi.mapIndexed { i, (b, k, w) ->
            Pixel("$langkah-$i", Cell(b, k), w, PixelKind.NORMAL, (jam + i * 90).toDouble(), 1e9)
        }
    }

    private fun siapkan() {
        val m = PixelColor.RED
        val b = PixelColor.BLUE
        when (langkah) {
            0 -> { target = m; pasang(Triple(1, 1, m)) }
            1 -> pasang(Triple(0, 2, b), Triple(2, 0, m), Triple(3, 3, b), Triple(1, 1, b))
            2 -> {
                target = b
                efek.gantiTarget(b.argb)
                alat.suara.main(Efek.GANTI_TARGET)
                pasang(Triple(1, 0, m), Triple(2, 2, b), Triple(0, 3, m))
            }
            3 -> pasang(Triple(0, 0, b), Triple(1, 2, b), Triple(3, 1, b), Triple(2, 3, b), Triple(3, 3, PixelColor.GREEN), Triple(0, 3, b))
            else -> Unit
        }
    }

    fun sentuh(baris: Int, kolom: Int) {
        val p = pixels.find { it.cell.row == baris && it.cell.col == kolom }
        if (p == null) { efek.riak(kolom + 0.5f, baris + 0.5f, -1, 0.16f); return }
        if (p.color != target) {
            keliru = true
            combo = 0
            efek.salah(p.id, p.cell)
            alat.suara.main(Efek.SALAH)
            alat.getar.rasakan(Getaran.SALAH)
            return
        }
        keliru = false
        combo++
        pixels = pixels - p
        efek.klaim(p.cell, p.color.argb, 0, combo, false, ubin.ambil(p, true))
        alat.suara.benar(combo, 0f)
        alat.getar.rasakan(Getaran.BENAR)
        if (pixels.none { it.color == target }) tunda = 0.55f
    }

    fun maju(dtMs: Float) {
        val dt = dtMs.coerceAtMost(100f)
        jam += dt
        efek.energi = combo / 8f
        efek.maju(dt / 1000f)
        if (tunda > 0f) {
            tunda -= dt / 1000f
            if (tunda <= 0f) {
                langkah++
                siapkan()
                if (langkah == JUMLAH) { pixels = emptyList(); efek.pesta(); alat.suara.main(Efek.NAIK_LEVEL) }
            }
        }
        frame.longValue++
    }

    companion object { const val JUMLAH = 4 }
}

@Composable
fun LayarCaraMain(onSelesai: () -> Unit) {
    // Petunjuk layar penuh dari Android muncul sekali saja; lebih baik di sini daripada di tengah ronde pertama.
    LayarPenuh()
    val alat = LocalAlat.current
    val t = LocalTema.current
    val l = remember { Latihan(alat) }
    PutarFrame(l::maju)
    fun beres() {
        alat.gudang.ubah { it.copy(sudahCaraMain = true) }
        onSelesai()
    }
    // Menekan "kembali" di layar pertama juga dihitung sudah lihat.
    LaunchedEffect(Unit) { alat.gudang.ubah { it.copy(sudahCaraMain = true) } }

    val selesai = l.langkah >= Latihan.JUMLAH
    val pesan = when {
        selesai -> R.string.latihan_selesai
        l.keliru -> R.string.latihan_keliru
        l.langkah == 0 -> R.string.latihan_1
        l.langkah == 1 -> R.string.latihan_2
        l.langkah == 2 -> R.string.latihan_3
        else -> R.string.latihan_4
    }
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.widthIn(max = 480.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BilahPixel(l.langkah / Latihan.JUMLAH.toFloat(), Latihan.JUMLAH, t.aksen, Modifier.weight(1f).padding(end = 18.dp), 14.dp)
            TombolLembut(stringResource(R.string.lewati), ::beres)
        }
        Kartu(Modifier.widthIn(max = 480.dp).fillMaxWidth(), PaddingValues(16.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 78.dp), verticalAlignment = Alignment.CenterVertically) {
                Piko(if (selesai) Wajah.GIRANG else if (l.keliru) Wajah.KAGET else Wajah.SENYUM, 66.dp)
                Teks(stringResource(pesan), badan(17.sp, true), Modifier.weight(1f).padding(start = 16.dp))
            }
        }
        KartuTarget(Hud(target = listOf(l.target), combo = l.combo, kali = if (l.combo >= 5) 1.5 else 1.0), alat.gudang.setelan.kulit, Modifier.widthIn(max = 480.dp).fillMaxWidth())
        Box(Modifier.weight(1f).widthIn(max = 420.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Papan(l, l.efek, l.ubin, l.frame, true, t.aksen, stringResource(R.string.papan_keterangan), onSentuh = l::sentuh)
        }
        if (selesai) {
            Tombol(stringResource(R.string.siap_main), ::beres, Modifier.widthIn(max = 480.dp).fillMaxWidth(), besar = true)
        } else {
            Teks(stringResource(R.string.latihan_tenang), badan(14.sp), warna = t.teksRedup, rata = TextAlign.Center)
        }
    }
}
