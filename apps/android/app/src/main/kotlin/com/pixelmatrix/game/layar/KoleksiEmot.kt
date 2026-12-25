package com.pixelmatrix.game.layar

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelmatrix.game.LocalAlat
import com.pixelmatrix.game.R
import com.pixelmatrix.game.emot.Emot
import com.pixelmatrix.game.emot.EmotBerputar
import com.pixelmatrix.game.emot.EmotDiam
import com.pixelmatrix.game.emot.EmotGerak
import com.pixelmatrix.game.emot.MukaPixel
import com.pixelmatrix.game.emot.PilihanEmot
import com.pixelmatrix.game.gambar.Ikon
import com.pixelmatrix.game.komponen.IkonPixel
import com.pixelmatrix.game.komponen.JudulBagian
import com.pixelmatrix.game.komponen.Kartu
import com.pixelmatrix.game.komponen.Tekan
import com.pixelmatrix.game.komponen.Teks
import com.pixelmatrix.game.komponen.Tombol
import com.pixelmatrix.game.komponen.TombolLembut
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.badan
import com.pixelmatrix.game.tema.judul
import com.pixelmatrix.game.toko.Produk

private const val KOLOM = 4

/**
 * Bagian emot di Koleksi: isi baki di atas, semua emot di bawahnya.
 *
 * Satu ketukan sekaligus mencoba (gambarnya bergerak, suaranya terdengar) dan
 * memasangnya di kotak yang sedang dipilih. Yang belum terbuka tetap bisa dicoba.
 */
@Composable
internal fun BagianEmot(onWajah: () -> Unit) {
    val alat = LocalAlat.current
    val t = LocalTema.current
    val e = alat.emot
    var kotak by rememberSaveable { mutableIntStateOf(0) }
    // Yang sedang dicoba, dengan nomor yang naik supaya ketukan kedua mengulanginya.
    var dicoba by remember { mutableStateOf<Pair<PilihanEmot, Int>?>(null) }
    var hitung by remember { mutableIntStateOf(0) }
    val baki = e.baki
    LaunchedEffect(Unit) { alat.toko.tutupKabar(); alat.toko.segarkan() }
    LaunchedEffect(e.muka) { alat.suara.siapkanEmot(Emot.entries.map { it to null } + (e.muka?.let { m -> Emot.WAJAH.map { it to m.suara } } ?: emptyList())) }

    fun ketuk(p: PilihanEmot) {
        dicoba = p to ++hitung
        alat.suara.emot(p.emot, e.muka?.suara.takeIf { p.wajah })
        if (e.boleh(p)) e.pasang(kotak, p)
    }

    Teks(stringResource(R.string.emot_ket), badan(15.sp), warna = t.teksRedup)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        baki.forEachIndexed { i, p ->
            val pilih = i == kotak
            val ket = stringResource(R.string.emot_kotak, i + 1, stringResource(p.emot.nama))
            Tekan(
                { kotak = i }, Modifier.weight(1f).semantics { selected = pilih; contentDescription = ket },
                t.permukaanTinggi, t.bibir, 20.dp, 5.dp,
            ) {
                Isi(p, e.muka, dicoba?.takeIf { it.first == p }?.second, Modifier.then(if (pilih) Modifier.border(3.5.dp, t.aksen, RoundedCornerShape(20.dp)) else Modifier).padding(7.dp)) { dicoba = null }
            }
        }
    }

    if (alat.toko.dipajang || e.punyaWajah) {
        JudulBagian(stringResource(R.string.emot_wajah))
        val muka = e.muka
        if (e.punyaWajah && muka != null) {
            Kisi(Emot.WAJAH.map { PilihanEmot(it, true) }, muka, dicoba, baki, ::ketuk, kolom = 3) { dicoba = null }
            TombolLembut(stringResource(R.string.wajah_ganti), onWajah, Modifier.fillMaxWidth(), Ikon.SENYUM)
        } else {
            KartuEmotWajah(onWajah)
        }
    }

    JudulBagian(stringResource(R.string.emot_gratis))
    Kisi(Emot.GRATIS.map { PilihanEmot(it) }, null, dicoba, baki, ::ketuk) { dicoba = null }

    if (alat.toko.dipajang || Emot.HEBOH.any(e::terbuka)) {
        JudulBagian(stringResource(R.string.emot_heboh))
        Kisi(Emot.HEBOH.map { PilihanEmot(it) }, null, dicoba, baki, ::ketuk, kolom = 3) { dicoba = null }
        if (!alat.toko.punya(Produk.EMOT_HEBOH)) {
            TombolBeli(Produk.EMOT_HEBOH, stringResource(R.string.emot_heboh_beli))
            BarisKabar(Produk.EMOT_HEBOH)
        }
    }
}

/** Penjelasan Emot Wajah, dengan contoh yang bergerak. Tombolnya beli, atau langsung bikin kalau sudah punya. */
@Composable
private fun KartuEmotWajah(onWajah: () -> Unit) {
    val alat = LocalAlat.current
    val t = LocalTema.current
    val contoh = alat.emot.contoh
    Kartu(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (contoh.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    contoh.forEachIndexed { i, m ->
                        // Tidak seragam, supaya kelihatan rautnya banyak.
                        val urutan = Emot.WAJAH.drop(i * 2) + Emot.WAJAH.take(i * 2)
                        EmotBerputar(urutan.map { it to m }, 118.dp)
                    }
                }
            }
            Teks(stringResource(R.string.wajah_judul), judul(20.sp), rata = TextAlign.Center)
            Teks(stringResource(R.string.wajah_isi), badan(15.sp), warna = t.teksRedup, rata = TextAlign.Center)
            if (alat.emot.punyaWajah) Tombol(stringResource(R.string.wajah_bikin), onWajah, Modifier.fillMaxWidth(), ikon = Ikon.SENYUM, besar = true)
            else { TombolBeli(Produk.EMOT_WAJAH, stringResource(R.string.beli)); BarisKabar(Produk.EMOT_WAJAH) }
        }
    }
}

@Composable
internal fun Kisi(isi: List<PilihanEmot>, muka: MukaPixel?, dicoba: Pair<PilihanEmot, Int>?, baki: List<PilihanEmot>, onKetuk: (PilihanEmot) -> Unit, kolom: Int = KOLOM, onSelesai: () -> Unit) {
    val alat = LocalAlat.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (baris in isi.chunked(kolom)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (p in baris) {
                    val terbuka = p.wajah || alat.emot.terbuka(p.emot)
                    val label = if (terbuka || p.emot.produk != null) stringResource(p.emot.nama) else stringResource(R.string.pangkat_angka, p.emot.pangkat)
                    SelEmot(p, muka, terbuka, p in baki, label, dicoba?.takeIf { it.first == p }?.second, Modifier.weight(1f), { onKetuk(p) }, onSelesai)
                }
                repeat(kolom - baris.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SelEmot(p: PilihanEmot, muka: MukaPixel?, terbuka: Boolean, dipakai: Boolean, label: String, nomor: Int?, modifier: Modifier, onKetuk: () -> Unit, onSelesai: () -> Unit) {
    val t = LocalTema.current
    val nama = stringResource(p.emot.nama)
    val ket = if (label == nama) nama else "$nama, $label"
    val sudut = RoundedCornerShape(18.dp)
    Tekan(
        onKetuk, modifier.semantics { selected = dipakai; contentDescription = ket },
        if (dipakai) t.permukaanTinggi else t.permukaan, t.bibir, 18.dp, 5.dp,
    ) {
        Column(
            Modifier.fillMaxWidth().then(if (dipakai) Modifier.border(2.5.dp, t.aksen, sudut) else Modifier).padding(PaddingValues(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 7.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box {
                Isi(p, muka, nomor, Modifier.alpha(if (terbuka || nomor != null || p.emot.produk != null) 1f else 0.4f), onSelesai)
                if (!terbuka) IkonPixel(Ikon.GEMBOK, t.teks, 15.dp, Modifier.align(Alignment.TopEnd).offset(1.dp, 1.dp))
            }
            Teks(label, badan(12.sp, true), Modifier.fillMaxWidth(), warna = if (terbuka) t.teks else t.teksRedup, rata = TextAlign.Center, baris = 1)
        }
    }
}

/** Emot selebar tempatnya: diam, atau bergerak sekali selama [nomor] terisi. */
@Composable
private fun Isi(p: PilihanEmot, muka: MukaPixel?, nomor: Int?, modifier: Modifier, onSelesai: () -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(1f)) {
        if (nomor != null) key(nomor) { EmotGerak(p.emot, muka.takeIf { p.wajah }, maxWidth, onSelesai = onSelesai) }
        else EmotDiam(p, maxWidth, muka = muka)
    }
}

/** Tab di atas Koleksi. */
@Composable
internal fun <T> BarisTab(isi: List<Pair<T, String>>, dipilih: T, modifier: Modifier = Modifier, onPilih: (T) -> Unit) {
    val t = LocalTema.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((x, nama) in isi) {
            val ya = x == dipilih
            Tekan({ if (!ya) onPilih(x) }, Modifier.weight(1f).semantics { selected = ya }, if (ya) t.aksen else t.permukaan, sudut = 16.dp, tinggiBibir = 4.dp) {
                Teks(nama, judul(16.sp), Modifier.padding(horizontal = 6.dp, vertical = 11.dp), warna = if (ya) t.aksenTeks else t.teks, rata = TextAlign.Center, baris = 1)
            }
        }
    }
}
