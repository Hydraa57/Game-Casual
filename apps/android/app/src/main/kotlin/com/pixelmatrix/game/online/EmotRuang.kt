package com.pixelmatrix.game.online

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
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
import com.pixelmatrix.game.komponen.Kartu
import com.pixelmatrix.game.komponen.Tekan
import com.pixelmatrix.game.komponen.Teks
import com.pixelmatrix.game.komponen.Tombol
import com.pixelmatrix.game.komponen.TombolIkon
import com.pixelmatrix.game.komponen.TombolLembut
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.badan
import com.pixelmatrix.game.tema.judul
import kotlinx.coroutines.delay

/**
 * Tempat emot muncul selama match: di celah antara papan skor dan kartu target.
 *
 * Tingginya nol dan isinya tumbuh ke atas, jadi yang tertutup paling-paling
 * papan skornya. Kartu target dan papan pixel tidak pernah tertutup.
 */
@Composable
fun PanggungEmot(ruang: RuangOnline, m: KeadaanMatch, modifier: Modifier = Modifier) {
    if (ruang.emot.isEmpty() || ruang.hasil != null) return
    BoxWithConstraints(modifier.fillMaxWidth().height(0.dp).wrapContentHeight(Alignment.Bottom, unbounded = true)) {
        val lebar = maxWidth / 4
        val besar = min(lebar - 8.dp, 86.dp)
        for ((id, e) in ruang.emot) key(id, e.nomor) {
            Box(Modifier.width(lebar).offset(x = lebar * e.tempat).padding(bottom = 9.dp), contentAlignment = Alignment.BottomCenter) {
                val p = m.papanSkor.find { it.playerId == id }
                BalonEmot(e, p?.let { "${avatar(it.avatar)} ${it.nickname}" }.orEmpty(), id == ruang.saya, besar) { ruang.emotSelesai(id, e.nomor) }
            }
        }
    }
}

@Composable
private fun BalonEmot(e: EmotMasuk, nama: String, aku: Boolean, ukuran: Dp, onSelesai: () -> Unit) {
    val t = LocalTema.current
    val diam = LocalAlat.current.kurangiGerak
    val masuk = remember { Animatable(if (diam) 1f else 0f) }
    LaunchedEffect(Unit) { masuk.animateTo(1f, spring(0.55f, 420f)) }
    val sebut = "$nama: ${stringResource(e.emot.nama)}"
    Column(
        Modifier.graphicsLayer {
            transformOrigin = TransformOrigin(if (aku) 1f else 0f, 1f)
            scaleX = masuk.value; scaleY = masuk.value
        }.semantics(mergeDescendants = true) { contentDescription = sebut; if (!aku) liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val sudut = RoundedCornerShape(20.dp)
        Box(
            Modifier.size(ukuran).clip(sudut).background(Color(0xFF1B0F42)).border(3.dp, if (aku) t.aksen else t.kedua, sudut),
            contentAlignment = Alignment.Center,
        ) { EmotGerak(e.emot, e.muka, ukuran * 0.84f, onSelesai = onSelesai) }
        Box(Modifier.offset(y = (-8).dp).clip(RoundedCornerShape(9.dp)).background(if (aku) t.aksen else t.kedua).padding(horizontal = 7.dp, vertical = 1.dp)) {
            Teks(nama, badan(11.sp, true), Modifier.widthIn(max = ukuran - 8.dp), warna = if (aku) t.aksenTeks else Color.White, baris = 1)
        }
    }
}

/** Emot di layar hasil, meletup dari avatar pengirimnya. */
@Composable
fun EmotHasil(e: EmotMasuk, onSelesai: () -> Unit) {
    Box(Modifier.size(0.dp).wrapContentSize(Alignment.TopStart, unbounded = true)) {
        val sudut = RoundedCornerShape(18.dp)
        Box(
            Modifier.offset((-14).dp, (-26).dp).size(76.dp).clip(sudut).background(Color(0xFF1B0F42)).border(3.dp, LocalTema.current.aksen, sudut),
            contentAlignment = Alignment.Center,
        ) { EmotGerak(e.emot, e.muka, 65.dp, onSelesai = onSelesai) }
    }
}

/** `true` selama emot berikutnya belum boleh dikirim. */
@Composable
private fun menungguEmot(ruang: RuangOnline): Boolean {
    var tunggu by remember { mutableStateOf(false) }
    LaunchedEffect(ruang.emotTerakhir) {
        val sisa = JEDA_EMOT_MS - (System.nanoTime() - ruang.emotTerakhir) / 1_000_000
        if (ruang.emotTerakhir != 0L && sisa > 0) { tunggu = true; delay(sisa) }
        tunggu = false
    }
    return tunggu
}

/** Empat tombol emot berjajar. Sekali ketuk langsung terkirim. */
@Composable
fun BarisEmot(ruang: RuangOnline, modifier: Modifier = Modifier, tinggi: Dp = 56.dp, onTerkirim: () -> Unit = {}) {
    val alat = LocalAlat.current
    val t = LocalTema.current
    val tunggu = menungguEmot(ruang)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (p in alat.emot.baki) {
            // Di "Cari lawan", mukanya memang tidak ikut terkirim, jadi tidak dipajang juga.
            val isi = if (ruang.bolehWajah) p else p.copy(wajah = false)
            Tekan(
                { ruang.kirimEmot(p); onTerkirim() }, Modifier.weight(1f).height(tinggi).alpha(if (tunggu) 0.45f else 1f),
                t.permukaanTinggi, t.bibir, 16.dp, 4.dp, aktif = !tunggu, keterangan = stringResource(R.string.emot_kirim, stringResource(p.emot.nama)),
            ) { EmotDiam(isi, tinggi - 10.dp) }
        }
    }
}

@Composable
private fun TombolSembunyi(ukuran: Dp) {
    val alat = LocalAlat.current
    val nyala = alat.gudang.setelan.emotLawan
    TombolIkon(
        if (nyala) Ikon.SUARA else Ikon.BISU, stringResource(if (nyala) R.string.emot_sembunyikan else R.string.emot_tampilkan),
        { alat.gudang.ubahSetelan { it.copy(emotLawan = !nyala) } }, ukuran = ukuran, warna = if (nyala) LocalTema.current.teks else Color(0xFFFF8A94),
    )
}

/** Baris emot lengkap di bawah papan, untuk layar yang masih punya tempat. */
@Composable
fun EmotDiBawah(ruang: RuangOnline, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BarisEmot(ruang, Modifier.weight(1f), TINGGI_EMOT)
        TombolSembunyi(TINGGI_EMOT - 4.dp)
    }
}

val TINGGI_EMOT = 54.dp

/** Untuk layar pendek: emotnya menumpang di baris bilah level, dan baru muncul kalau diketuk. */
@Composable
fun EmotTerlipat(ruang: RuangOnline, buka: Boolean, onBuka: (Boolean) -> Unit) {
    if (buka) { BarisEmot(ruang, Modifier.width(196.dp), 40.dp) { onBuka(false) }; Box(Modifier.width(8.dp)); TombolSembunyi(36.dp); Box(Modifier.width(8.dp)) }
    TombolIkon(if (buka) Ikon.SILANG else Ikon.SENYUM, stringResource(if (buka) R.string.tutup else R.string.emot_buka), { onBuka(!buka) }, ukuran = 36.dp)
}

/** Muka pixel seorang teman: siapa yang memasangnya, dan pilihan untuk melaporkan atau menyembunyikannya. */
@Composable
fun KartuWajah(ruang: RuangOnline, id: String, nama: String, muka: MukaPixel, onTutup: () -> Unit) {
    val t = LocalTema.current
    var hasil by remember(id) { mutableStateOf<Boolean?>(null) }
    Kartu(Modifier.fillMaxWidth(), PaddingValues(20.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            EmotBerputar(Emot.WAJAH.map { it to muka }, 132.dp)
            Teks(nama, judul(22.sp), rata = TextAlign.Center)
            Teks(
                stringResource(when (hasil) { null -> R.string.wajah_teman_isi; true -> R.string.wajah_terlapor; false -> R.string.chat_gagal }),
                badan(15.sp), warna = t.teksRedup, rata = TextAlign.Center,
            )
            if (hasil != true) Tombol(stringResource(R.string.wajah_laporkan), { ruang.laporkanWajah(id) { hasil = it } }, Modifier.fillMaxWidth(), Color(0xFFD6333F), Color.White, Ikon.BENDERA)
            if (id !in ruang.bisu) TombolLembut(stringResource(R.string.chat_bisukan, nama), { ruang.bisukan(id, nama); onTutup() }, Modifier.fillMaxWidth())
            TombolLembut(stringResource(if (hasil == true) R.string.selesai else R.string.batal), onTutup, Modifier.fillMaxWidth())
        }
    }
}
