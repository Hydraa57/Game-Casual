package com.pixelmatrix.game.layar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelmatrix.game.LocalAlat
import com.pixelmatrix.game.R
import com.pixelmatrix.game.akun.KartuPemain
import com.pixelmatrix.game.data.Mode
import com.pixelmatrix.game.data.Pencatat
import com.pixelmatrix.game.data.hariIni
import com.pixelmatrix.game.gambar.Ikon
import com.pixelmatrix.game.gambar.PolaPixel
import com.pixelmatrix.game.gambar.Wajah
import com.pixelmatrix.game.komponen.Halaman
import com.pixelmatrix.game.komponen.IkonPixel
import com.pixelmatrix.game.komponen.JudulBagian
import com.pixelmatrix.game.komponen.Kartu
import com.pixelmatrix.game.komponen.Piko
import com.pixelmatrix.game.komponen.Teks
import com.pixelmatrix.game.komponen.TombolLembut
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.badan
import com.pixelmatrix.game.tema.judul
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun LayarStatistik(onAkun: () -> Unit = {}, onKembali: () -> Unit) {
    val alat = LocalAlat.current
    val p = alat.gudang.progres
    val t = LocalTema.current
    val s = p.statistik
    Halaman(stringResource(R.string.statistik), onKembali) {
        val pemain = alat.akun.pemain
        if (pemain != null) KartuPemain(pemain, onAkun)
        else TombolLembut(stringResource(R.string.akun_buat), onAkun, Modifier.fillMaxWidth(), Ikon.PIALA)
        if (s.ronde == 0) {
            Column(Modifier.fillMaxWidth().padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Piko(Wajah.KEDIP, 96.dp)
                Teks(stringResource(R.string.statistik_kosong), badan(17.sp), warna = t.teksRedup, rata = androidx.compose.ui.text.style.TextAlign.Center)
            }
            return@Halaman
        }
        JudulBagian(stringResource(R.string.rekor))
        Kartu(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
                BarisRekor(Ikon.PIALA, stringResource(R.string.mode_klasik), p.rekorUntuk(Mode.KLASIK))
                BarisRekor(Ikon.KALENDER, stringResource(R.string.mode_harian), p.rekorUntuk(Mode.HARIAN))
                BarisRekor(Ikon.KILAT, stringResource(R.string.mode_kilat), p.rekorUntuk(Mode.KILAT))
                BarisRekor(Ikon.GLOBE, stringResource(R.string.mode_online), p.rekorUntuk(Mode.ONLINE))
            }
        }
        val klasik = p.riwayat.filter { it.mode == Mode.KLASIK }.take(12).reversed()
        if (klasik.size >= 2) {
            JudulBagian(stringResource(R.string.klasik_terakhir, klasik.size))
            Kartu(Modifier.fillMaxWidth()) { GrafikRonde(klasik.map { it.skor }) }
        }
        JudulBagian(stringResource(R.string.sepanjang_waktu))
        val kotak = listOf(
            stringResource(R.string.ronde) to "${s.ronde}",
            stringResource(R.string.pixel_direbut) to "${s.benar}",
            stringResource(R.string.akurasi) to "${(s.akurasi * 100).roundToInt()}%",
            stringResource(R.string.combo_terbaik) to "${s.comboTerbaik}",
            stringResource(R.string.level_terbaik) to "${s.levelTerbaik}",
            stringResource(R.string.waktu_main) to waktu(s.durasiMs),
            stringResource(R.string.pixel_emas) to "${s.emas}",
            stringResource(R.string.kena_bom) to "${s.bom}",
            stringResource(R.string.rentetan_terbaik) to max(p.rentetanTerbaik, Pencatat.rentetanHidup(p, hariIni())).let { pluralStringResource(R.plurals.rentetan_hari, it, it) },
            stringResource(R.string.menang_online) to "${s.menangOnline}",
        )
        for (baris in kotak.chunked(2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for ((nama, nilai) in baris) {
                    Kartu(Modifier.weight(1f)) {
                        Teks(nilai, judul(26.sp))
                        Teks(nama, badan(13.sp, true), warna = t.teksRedup)
                    }
                }
            }
        }
    }
}

@Composable
private fun waktu(ms: Long): String {
    val menit = (ms / 60_000).toInt()
    return if (menit < 60) stringResource(R.string.menit, menit) else stringResource(R.string.jam_menit, menit / 60, menit % 60)
}

@Composable
private fun BarisRekor(ikon: PolaPixel, nama: String, nilai: Int) {
    val t = LocalTema.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        IkonPixel(ikon, t.teksRedup, 22.dp)
        Teks(nama, badan(16.sp, true), Modifier.weight(1f).padding(start = 13.dp))
        Teks(if (nilai > 0) "$nilai" else "–", judul(21.sp))
    }
}

/** Batang dari tumpukan pixel. Batang tertinggi diberi angka dan warna aksen. */
@Composable
private fun GrafikRonde(skor: List<Int>) {
    val t = LocalTema.current
    val puncak = max(1, skor.max())
    val iPuncak = skor.indexOf(skor.max())
    val ket = stringResource(R.string.grafik_ket, skor.last(), puncak)
    Column(Modifier.fillMaxWidth().semantics { contentDescription = ket }) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Teks(stringResource(R.string.tertinggi_angka, puncak), badan(14.sp, true), warna = t.teksRedup)
            Teks(stringResource(R.string.terakhir_angka, skor.last()), badan(14.sp, true), warna = t.teksRedup)
        }
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            val tumpuk = 10
            val n = 12
            val sel = size.width / n
            val tinggi = size.height / tumpuk
            val celah = 2.dp.toPx()
            skor.forEachIndexed { i, v ->
                val isi = max(1, (v / puncak.toFloat() * tumpuk).roundToInt())
                for (b in 0 until tumpuk) {
                    val warna = if (b >= isi) t.bibir.copy(alpha = 0.45f) else if (i == iPuncak) t.aksen else t.kedua
                    drawRoundRect(warna, Offset(i * sel + celah, size.height - (b + 1) * tinggi + celah), Size(sel - celah * 2, tinggi - celah), CornerRadius(3.dp.toPx()))
                }
            }
        }
    }
}
