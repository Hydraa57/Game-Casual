package com.pixelmatrix.game.solo

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelmatrix.game.LocalAlat
import com.pixelmatrix.game.R
import com.pixelmatrix.game.akun.Posisi
import com.pixelmatrix.game.data.HasilRonde
import com.pixelmatrix.game.data.Mode
import com.pixelmatrix.game.data.Pangkat
import com.pixelmatrix.game.gambar.Ikon
import com.pixelmatrix.game.gambar.PolaPixel
import com.pixelmatrix.game.gambar.Wajah
import com.pixelmatrix.game.komponen.BilahPixel
import com.pixelmatrix.game.komponen.IkonPixel
import com.pixelmatrix.game.komponen.Kartu
import com.pixelmatrix.game.komponen.Piko
import com.pixelmatrix.game.komponen.Tekan
import com.pixelmatrix.game.komponen.Teks
import com.pixelmatrix.game.komponen.Tombol
import com.pixelmatrix.game.komponen.TombolLembut
import com.pixelmatrix.game.layar.bagikanSkor
import com.pixelmatrix.game.layar.namaKulit
import com.pixelmatrix.game.layar.namaMode
import com.pixelmatrix.game.suara.Efek
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.badan
import com.pixelmatrix.game.tema.judul
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
internal fun KartuHasil(h: HasilRonde, sesi: SesiSolo, onKeluar: () -> Unit, onPeringkat: () -> Unit) {
    val t = LocalTema.current
    val konteks = LocalContext.current
    val r = h.ronde
    KartuBerkaki(
        kaki = {
            sesi.bisaLanjut?.let { level ->
                TombolLembut(stringResource(R.string.lanjut_dari, level, sesi.sisaLanjut), sesi::lanjutDariCheckpoint, Modifier.fillMaxWidth(), Ikon.HATI)
            }
            Tombol(stringResource(R.string.main_lagi), sesi::ulang, Modifier.fillMaxWidth(), ikon = Ikon.MAIN, besar = true)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TombolLembut(stringResource(R.string.bagikan), { bagikanSkor(konteks, r, h.rekorBaru) }, Modifier.weight(1f), Ikon.BAGIKAN, tepi = 8.dp)
                TombolLembut(stringResource(R.string.beranda), onKeluar, Modifier.weight(1f), tepi = 8.dp)
            }
        },
    ) {
        // Di HP pendek hiasannya mengecil supaya angka dan peringkatnya tetap terlihat tanpa menggulir.
        val pendek = LocalConfiguration.current.screenHeightDp < 640
        Piko(if (h.rekorBaru) Wajah.GIRANG else if (r.skor < h.rekorLama / 3) Wajah.SEDIH else Wajah.SENYUM, if (pendek) 50.dp else 76.dp)
        Teks(stringResource(if (h.rekorBaru) R.string.rekor_baru else namaMode(r.mode)), judul(22.sp), warna = if (h.rekorBaru && !t.terang) Color(0xFFFFD23F) else t.teks)
        SkorNaik(r.skor, if (pendek) 48 else 62)
        if (!h.rekorBaru && h.rekorLama > 0) Teks(stringResource(R.string.rekor_angka, h.rekorLama), badan(15.sp, true), warna = t.teksRedup)

        BarisPosisi(r.mode, onPeringkat)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Angka("${r.level}", stringResource(R.string.level))
            Angka("${r.combo}", stringResource(R.string.combo))
            Angka("${(r.akurasi * 100).roundToInt()}%", stringResource(R.string.akurasi))
            Angka("${r.benar}", stringResource(R.string.pixel))
        }

        BarisXp(h)
        for (m in h.misiSelesai) Hadiah(m.ikon, stringResource(m.teks, m.target), "+${m.xp} XP")
        for (p in h.pencapaianBaru) Hadiah(p.ikon, stringResource(p.nama), stringResource(R.string.pencapaian_baru))
        for (x in h.temaTerbuka) Hadiah(Ikon.PALET, stringResource(x.nama), stringResource(R.string.tema_terbuka))
        for (x in h.kulitTerbuka) Hadiah(Ikon.PALET, stringResource(namaKulit(x)), stringResource(R.string.kulit_terbuka))
        for (x in h.emotTerbuka) Hadiah(Ikon.SENYUM, stringResource(x.nama), stringResource(R.string.emot_terbuka))
    }
}

/** Tempat ronde ini di papan peringkat, siapa yang harus disalip berikutnya, dan jalan ke papannya. */
@Composable
private fun BarisPosisi(mode: Mode, onKetuk: () -> Unit) {
    val t = LocalTema.current
    val alat = LocalAlat.current
    val p = alat.akun.posisi ?: return
    val dapat = p as? Posisi.Dapat
    val juara = dapat != null && dapat.peringkat <= 3
    // Sorotan sekali saat peringkatnya datang: ia muncul belakangan, jadi mudah terlewat.
    val denyut = remember { Animatable(1f) }
    LaunchedEffect(dapat?.peringkat) {
        if (dapat == null) return@LaunchedEffect
        if (juara) alat.suara.main(Efek.BUKA)
        if (!alat.kurangiGerak) { denyut.snapTo(1.07f); denyut.animateTo(1f, spring(0.38f, 420f)) }
    }
    val warna = if (juara) t.aksen else t.permukaanTinggi
    val tinta = if (juara) t.aksenTeks else t.teks
    Tekan(onKetuk, Modifier.fillMaxWidth().scale(denyut.value), warna, sudut = 16.dp, tinggiBibir = 4.dp) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IkonPixel(Ikon.PIALA, if (juara) tinta else t.aksen, 24.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Teks(
                    when (p) {
                        Posisi.TanpaAkun -> stringResource(R.string.posisi_tanpa_akun)
                        Posisi.Menghitung -> stringResource(R.string.posisi_menghitung)
                        Posisi.Nanti -> stringResource(R.string.posisi_nanti)
                        is Posisi.Dapat -> stringResource(if (mode == Mode.HARIAN) R.string.posisi_hari_ini else R.string.posisi_minggu_ini, p.peringkat)
                    },
                    judul(16.sp), warna = tinta,
                )
                dapat?.kejar?.let { Teks(stringResource(R.string.posisi_kejar, it.kurang, it.nama), badan(13.sp, true), warna = tinta.copy(alpha = 0.82f)) }
            }
            IkonPixel(Ikon.KANAN, tinta.copy(alpha = 0.7f), 16.dp)
        }
    }
    dapat?.pencapaian?.forEach { Hadiah(it.ikon, stringResource(it.nama), stringResource(R.string.pencapaian_baru)) }
}

@Composable
private fun SkorNaik(skor: Int, ukuran: Int) {
    val diam = LocalAlat.current.kurangiGerak
    val a = remember(skor) { Animatable(if (diam) skor.toFloat() else 0f) }
    LaunchedEffect(skor) { a.animateTo(skor.toFloat(), tween(850, easing = FastOutSlowInEasing)) }
    Teks("${a.value.roundToInt()}", judul(ukuran.sp, androidx.compose.ui.text.font.FontWeight.Bold), rata = TextAlign.Center)
}

@Composable
private fun Angka(nilai: String, nama: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Teks(nilai, judul(23.sp))
        Teks(nama, badan(13.sp, true), warna = LocalTema.current.teksRedup)
    }
}

@Composable
private fun BarisXp(h: HasilRonde) {
    val alat = LocalAlat.current
    val t = LocalTema.current
    var xp by remember(h) { mutableIntStateOf(if (alat.kurangiGerak) h.xpSesudah else h.xpSebelum) }
    LaunchedEffect(h) {
        if (xp >= h.xpSesudah) return@LaunchedEffect
        delay(550)
        val langkah = 28
        for (i in 1..langkah) {
            val baru = h.xpSebelum + (h.xpSesudah - h.xpSebelum) * i / langkah
            if (Pangkat.dari(baru) > Pangkat.dari(xp)) alat.suara.main(Efek.BUKA)
            xp = baru
            delay(26)
        }
    }
    val pangkat = Pangkat.dari(xp)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Teks(stringResource(R.string.pangkat_angka, pangkat), judul(16.sp))
            Teks("+${h.xpRonde + h.xpMisi} XP", judul(16.sp), warna = if (t.terang) Color(0xFF147A51) else Color(0xFF8CE99A))
        }
        BilahPixel(Pangkat.terkumpul(xp) / Pangkat.butuh(pangkat).toFloat(), 20, Color(0xFF63C74D), Modifier.fillMaxWidth(), 12.dp)
        if (h.pangkatSesudah > h.pangkatSebelum) {
            Teks(stringResource(R.string.naik_pangkat, h.pangkatSesudah), badan(14.sp, true), Modifier.fillMaxWidth().padding(top = 6.dp), rata = TextAlign.Center)
        }
    }
}

@Composable
private fun Hadiah(ikon: PolaPixel, nama: String, nilai: String) {
    val t = LocalTema.current
    Kartu(Modifier.fillMaxWidth().padding(bottom = 4.dp), PaddingValues(horizontal = 14.dp, vertical = 10.dp), t.permukaanTinggi) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IkonPixel(ikon, t.aksen, 22.dp)
            Teks(nama, badan(15.sp, true), Modifier.weight(1f).padding(horizontal = 12.dp))
            Teks(nilai, judul(14.sp), warna = t.teksRedup)
        }
    }
}

