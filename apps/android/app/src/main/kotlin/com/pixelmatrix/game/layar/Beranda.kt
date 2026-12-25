package com.pixelmatrix.game.layar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelmatrix.game.LocalAlat
import com.pixelmatrix.game.R
import com.pixelmatrix.game.Rute
import com.pixelmatrix.game.data.Misi
import com.pixelmatrix.game.data.Mode
import com.pixelmatrix.game.data.Pangkat
import com.pixelmatrix.game.data.Pencatat
import com.pixelmatrix.game.data.hariIni
import com.pixelmatrix.game.gambar.Ikon
import com.pixelmatrix.game.gambar.Kulit
import com.pixelmatrix.game.gambar.PolaPixel
import com.pixelmatrix.game.gambar.Wajah
import com.pixelmatrix.game.iklan.SlotIklan
import com.pixelmatrix.game.komponen.BilahPixel
import com.pixelmatrix.game.komponen.IkonPixel
import com.pixelmatrix.game.komponen.LogoMatriks
import com.pixelmatrix.game.komponen.Piko
import com.pixelmatrix.game.komponen.Tekan
import com.pixelmatrix.game.komponen.Teks
import com.pixelmatrix.game.komponen.TombolIkon
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.badan
import com.pixelmatrix.game.tema.judul
import com.pixelmatrix.game.tema.peringatan

fun namaMode(m: Mode): Int = when (m) {
    Mode.KLASIK -> R.string.mode_klasik
    Mode.HARIAN -> R.string.mode_harian
    Mode.KILAT -> R.string.mode_kilat
    Mode.DUEL -> R.string.mode_duel
    Mode.ONLINE -> R.string.mode_online
}

fun namaKulit(k: Kulit): Int = when (k) {
    Kulit.PERMEN -> R.string.kulit_permen
    Kulit.RETRO -> R.string.kulit_retro
    Kulit.KRISTAL -> R.string.kulit_kristal
    Kulit.KELERENG -> R.string.kulit_kelereng
    Kulit.NEON -> R.string.kulit_neon
    Kulit.DONAT -> R.string.kulit_donat
    Kulit.BATIK -> R.string.kulit_batik
    Kulit.PLANET -> R.string.kulit_planet
    Kulit.SULTAN -> R.string.kulit_sultan
}

@Composable
fun LayarBeranda(onBuka: (Rute) -> Unit) {
    val alat = LocalAlat.current
    val p = alat.gudang.progres
    val t = LocalTema.current
    val hari = hariIni()
    // "Rekor 1840" jadi "Rekor 1840 · #5" selama ada di papan peringkat.
    fun denganPosisi(teks: String, m: Mode) = alat.akun.peringkatDi(m)?.let { "$teks · #$it" } ?: teks
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        val tinggi = maxHeight
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .heightIn(min = tinggi)
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            // Di layar tinggi sisanya dibagi rata, di layar pendek digulir.
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            val jarak = Modifier.padding(bottom = 14.dp)
            Row(jarak, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                BarisPemain(alat.akun.pemain?.name, p.xp, Pencatat.rentetanHidup(p, hari), Modifier.weight(1f)) { onBuka(Rute.STATISTIK) }
                if (alat.toko.dipajang) TombolIkon(Ikon.HATI, stringResource(R.string.dukung), { onBuka(Rute.DUKUNG) }, warna = Color(0xFFFF6B9D))
            }
            LogoMatriks(Modifier.padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 20.dp))

            // Tombol utama: satu ketukan langsung main.
            Tekan({ onBuka(Rute.KLASIK) }, jarak.fillMaxWidth(), t.aksen, sudut = 28.dp, tinggiBibir = 8.dp) {
                Row(Modifier.padding(horizontal = 22.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                    IkonPixel(Ikon.MAIN, t.aksenTeks, 34.dp)
                    Column(Modifier.weight(1f).padding(start = 18.dp)) {
                        Teks(stringResource(R.string.main), judul(33.sp), warna = t.aksenTeks)
                        val rekor = p.rekorUntuk(Mode.KLASIK)
                        Teks(
                            if (rekor > 0 && alat.akun.peringkatDi(Mode.KLASIK) != null) denganPosisi(stringResource(R.string.rekor_angka, rekor), Mode.KLASIK) else if (rekor > 0) stringResource(R.string.klasik_rekor, rekor) else stringResource(R.string.klasik_ajakan),
                            badan(14.sp, true), warna = lerp(t.aksenTeks, t.aksen, 0.15f),
                        )
                    }
                    Piko(if (Pencatat.rentetanHidup(p, hari) >= 3) Wajah.GIRANG else Wajah.SENYUM, 54.dp)
                }
            }

            Row(jarak, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val skorHarian = p.harian[hari]
                KartuMode(
                    Ikon.KALENDER, stringResource(R.string.mode_harian),
                    if (skorHarian != null) alat.akun.peringkatDi(Mode.HARIAN)?.let { stringResource(R.string.harian_posisi, it, skorHarian) } ?: stringResource(R.string.harian_skor, skorHarian) else stringResource(R.string.harian_ajakan),
                    Color(0xFFE4476B), Modifier.weight(1f), tanda = skorHarian == null,
                ) { onBuka(Rute.HARIAN) }
                val rekorKilat = p.rekorUntuk(Mode.KILAT)
                KartuMode(
                    Ikon.KILAT, stringResource(R.string.mode_kilat),
                    if (rekorKilat > 0) denganPosisi(stringResource(R.string.rekor_angka, rekorKilat), Mode.KILAT) else stringResource(R.string.kilat_ajakan),
                    Color(0xFFE8751A), Modifier.weight(1f),
                ) { onBuka(Rute.KILAT) }
            }
            Row(jarak, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                KartuMode(Ikon.DUA_ORANG, stringResource(R.string.mode_duel), stringResource(R.string.duel_ajakan), Color(0xFF2E7FD0), Modifier.weight(1f)) { onBuka(Rute.DUEL) }
                KartuMode(Ikon.GLOBE, stringResource(R.string.mode_online), stringResource(R.string.online_ajakan), Color(0xFF1F9560), Modifier.weight(1f)) { onBuka(Rute.ONLINE) }
            }

            val kemajuan = Pencatat.kemajuanMisi(p, hari)
            val selesai = Misi.untukHari(hari).withIndex().count { (i, m) -> kemajuan[i] >= m.target }
            Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MenuKecil(Ikon.SASARAN, stringResource(R.string.misi), "$selesai/3", Modifier.weight(1f)) { onBuka(Rute.MISI) }
                MenuKecil(Ikon.PALET, stringResource(R.string.koleksi), null, Modifier.weight(1f)) { onBuka(Rute.KOLEKSI) }
                // Disalip selagi pergi: angkanya memerah sampai papannya dibuka.
                val posisi = alat.akun.peringkatTerbaik()?.second
                MenuKecil(Ikon.PIALA, stringResource(R.string.peringkat), posisi?.let { "#${it.peringkat}" }, Modifier.weight(1f), if (posisi?.turun == true) t.peringatan else t.teksRedup) { onBuka(Rute.PERINGKAT) }
                MenuKecil(Ikon.GERIGI, stringResource(R.string.pengaturan), null, Modifier.weight(1f)) { onBuka(Rute.PENGATURAN) }
            }
        }
    }
    SlotIklan()
    }
}

@Composable
private fun BarisPemain(nama: String?, xp: Int, rentetan: Int, modifier: Modifier, onKetuk: () -> Unit) {
    val t = LocalTema.current
    val pangkat = Pangkat.dari(xp)
    Tekan(onKetuk, modifier.fillMaxWidth(), t.permukaan, t.bibir, 18.dp, 4.dp) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val angka = stringResource(R.string.pangkat_angka, pangkat)
                Teks(nama ?: angka, judul(16.sp), baris = 1)
                Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    BilahPixel(Pangkat.terkumpul(xp) / Pangkat.butuh(pangkat).toFloat(), if (nama == null) 18 else 8, Color(0xFF63C74D), Modifier.weight(1f), 9.dp)
                    if (nama != null) Teks(angka, badan(12.sp, true), Modifier.padding(start = 9.dp), warna = t.teksRedup, baris = 1)
                }
            }
            if (rentetan > 0) {
                Row(Modifier.padding(start = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    IkonPixel(Ikon.API, Color(0xFFFF8B3D), 22.dp)
                    Teks(pluralStringResource(R.plurals.rentetan_hari, rentetan, rentetan), judul(16.sp), Modifier.padding(start = 7.dp))
                }
            }
        }
    }
}

@Composable
private fun KartuMode(ikon: PolaPixel, nama: String, ket: String, warna: Color, modifier: Modifier, tanda: Boolean = false, onKetuk: () -> Unit) {
    val putih = Color.White
    Tekan(onKetuk, modifier, warna, sudut = 24.dp, tinggiBibir = 7.dp) {
        Column(Modifier.fillMaxWidth().heightIn(min = 128.dp).padding(horizontal = 15.dp, vertical = 14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                IkonPixel(ikon, putih, 28.dp)
                if (tanda) IkonPixel(Ikon.BINTANG, Color(0xFFFFE27A), 17.dp)
            }
            Teks(nama, judul(20.sp), Modifier.padding(top = 9.dp), warna = putih)
            Teks(ket, badan(13.sp, true), warna = putih, modifier = Modifier.padding(top = 1.dp))
        }
    }
}

@Composable
private fun MenuKecil(ikon: PolaPixel, nama: String, hitungan: String?, modifier: Modifier, warna: Color = LocalTema.current.teksRedup, onKetuk: () -> Unit) {
    val t = LocalTema.current
    Tekan(onKetuk, modifier, t.permukaan, t.bibir, 18.dp, 5.dp) {
        Column(Modifier.fillMaxWidth().padding(PaddingValues(vertical = 10.dp, horizontal = 4.dp)), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                IkonPixel(ikon, t.teks, 22.dp)
                if (hitungan != null) Teks(hitungan, judul(14.sp), warna = warna, baris = 1)
            }
            Teks(nama, badan(12.sp, true), Modifier.padding(top = 5.dp), rata = TextAlign.Center, baris = 1)
        }
    }
}
