package com.pixelmatrix.game.akun

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelmatrix.game.LocalAlat
import com.pixelmatrix.game.R
import com.pixelmatrix.game.data.Mode
import com.pixelmatrix.game.data.hariIni
import com.pixelmatrix.game.gambar.Ikon
import com.pixelmatrix.game.gambar.Wajah
import com.pixelmatrix.game.komponen.IkonPixel
import com.pixelmatrix.game.komponen.Kartu
import com.pixelmatrix.game.komponen.Piko
import com.pixelmatrix.game.komponen.Tab
import com.pixelmatrix.game.komponen.Tekan
import com.pixelmatrix.game.komponen.Teks
import com.pixelmatrix.game.komponen.Tombol
import com.pixelmatrix.game.komponen.TombolIkon
import com.pixelmatrix.game.komponen.TombolLembut
import com.pixelmatrix.game.layar.namaMode
import com.pixelmatrix.game.online.avatar
import com.pixelmatrix.game.solo.Lapisan
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.badan
import com.pixelmatrix.game.tema.judul

/** Papan yang ada pesertanya. Duel satu HP tidak ikut: tidak ada yang tahu siapa yang main. */
private val PAPAN = listOf(Mode.KLASIK, Mode.HARIAN, Mode.KILAT, Mode.ONLINE)

private val MEDALI = listOf(Color(0xFFFFC531), Color(0xFFC9D2E3), Color(0xFFE09A5B))

@Composable
fun LayarPeringkat(awal: Mode, onKembali: () -> Unit, onAkun: () -> Unit, onMain: (Mode) -> Unit) {
    val alat = LocalAlat.current
    val t = LocalTema.current
    val akun = alat.akun
    var mode by rememberSaveable { mutableStateOf(awal) }
    var semua by rememberSaveable { mutableStateOf(false) }
    var ulang by remember { mutableIntStateOf(0) }
    var dilaporkan by remember { mutableStateOf<String?>(null) }
    // Dibedakan per papan supaya berpindah tab tidak menampilkan isi papan sebelumnya.
    var isi by remember(mode, semua, ulang) { mutableStateOf<Balasan<IsiPapan>?>(null) }

    // Skor yang baru terkirim dan akun yang baru dibuat mengubah papan ini juga.
    DisposableEffect(mode, semua, ulang, akun.pemain?.id, akun.adaTertunda) {
        val panggilan = akun.papan(mode, semua, hariIni()) { isi = it }
        onDispose { panggilan.cancel() }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 588.dp).fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    TombolIkon(Ikon.KEMBALI, stringResource(R.string.kembali), onKembali)
                    Teks(stringResource(R.string.peringkat), judul(26.sp), Modifier.weight(1f).padding(start = 14.dp), baris = 1)
                    akun.pemain?.let { p -> TombolAvatar(p, onAkun) }
                }
                Tab(PAPAN.map { it to stringResource(if (it == Mode.KILAT) R.string.papan_kilat else if (it == Mode.ONLINE) R.string.papan_online else namaMode(it)) }, mode) { mode = it }
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (mode == Mode.HARIAN) {
                        Teks(stringResource(R.string.papan_harian_ket), badan(14.sp, true), Modifier.fillMaxWidth().padding(vertical = 12.dp), warna = t.teksRedup, rata = TextAlign.Center)
                    } else {
                        Tab(listOf(false to stringResource(R.string.minggu_ini), true to stringResource(R.string.sepanjang_masa)), semua, halus = true) { semua = it }
                    }
                }

                val b = isi
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    when {
                        b == null -> Teks(stringResource(R.string.sebentar), badan(16.sp, true), Modifier.padding(top = 70.dp), warna = t.teksRedup)
                        b is Balasan.Gagal -> Kosong(Wajah.SEDIH, stringResource(R.string.papan_gagal)) { Tombol(stringResource(R.string.coba_lagi), { ulang++ }, ikon = Ikon.ULANG) }
                        b is Balasan.Sukses && b.isi.rows.isEmpty() -> Kosong(Wajah.KEDIP, stringResource(if (mode == Mode.ONLINE) R.string.papan_kosong_online else R.string.papan_kosong)) {
                            Tombol(stringResource(R.string.main), { onMain(mode) }, ikon = Ikon.MAIN)
                        }
                        b is Balasan.Sukses -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            itemsIndexed(b.isi.rows, key = { _, x -> x.name }) { _, x ->
                                BarisPeringkat(x, mode) { if (!x.you) dilaporkan = x.name }
                            }
                        }
                    }
                }

                val saya = (b as? Balasan.Sukses)?.isi?.me
                val pemain = akun.pemain
                Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp)) {
                    when {
                        pemain == null -> Tombol(stringResource(R.string.papan_ikut), onAkun, Modifier.fillMaxWidth(), ikon = Ikon.PIALA, besar = true)
                        // Barisnya sendiri dipaku di bawah selama tidak terlihat di daftar.
                        saya != null && b.isi.rows.none { it.you } -> BarisPeringkat(BarisPapan(saya.rank, pemain.name, pemain.avatar, saya.score, true), mode) {}
                        akun.adaTertunda -> Teks(stringResource(R.string.papan_menyusul), badan(14.sp, true), Modifier.fillMaxWidth(), warna = t.teksRedup, rata = TextAlign.Center)
                        b is Balasan.Sukses && saya == null && b.isi.rows.isNotEmpty() -> Tombol(stringResource(R.string.papan_main), { onMain(mode) }, Modifier.fillMaxWidth(), ikon = Ikon.MAIN)
                    }
                }
            }
        }

        BackHandler(dilaporkan != null) { dilaporkan = null }
        Lapisan(dilaporkan != null) {
            val nama = remember { dilaporkan.orEmpty() }
            var terkirim by remember { mutableStateOf(false) }
            Kartu(Modifier.fillMaxWidth(), PaddingValues(20.dp)) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Teks(nama, judul(24.sp), rata = TextAlign.Center)
                    Teks(stringResource(if (terkirim) R.string.lapor_terkirim else R.string.lapor_nama_isi), badan(15.sp), warna = t.teksRedup, rata = TextAlign.Center)
                    if (terkirim) {
                        Tombol(stringResource(R.string.paham), { dilaporkan = null }, Modifier.fillMaxWidth())
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TombolLembut(stringResource(R.string.batal), { dilaporkan = null }, Modifier.weight(1f))
                            Tombol(stringResource(R.string.laporkan), { akun.laporkan(nama); terkirim = true }, Modifier.weight(1f), Color(0xFFD6333F), Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TombolAvatar(p: PemainAkun, onKetuk: () -> Unit) {
    val t = LocalTema.current
    Tekan(onKetuk, Modifier.size(48.dp, 52.dp), t.permukaanTinggi, t.bibir, 16.dp, 4.dp, keterangan = stringResource(R.string.akun)) { Teks(avatar(p.avatar), badan(24.sp)) }
}

@Composable
private fun Kosong(wajah: Wajah, pesan: String, tombol: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 46.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Piko(wajah, 88.dp)
        Teks(pesan, badan(17.sp), Modifier.padding(horizontal = 20.dp), warna = LocalTema.current.teksRedup, rata = TextAlign.Center)
        tombol()
    }
}

@Composable
private fun BarisPeringkat(x: BarisPapan, mode: Mode, onKetuk: () -> Unit) {
    val t = LocalTema.current
    val tinta = if (x.you) t.aksenTeks else t.teks
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (x.you) t.aksen else t.permukaan)
            .clickable(enabled = !x.you, onClickLabel = stringResource(R.string.laporkan), onClick = onKetuk)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val medali = MEDALI.getOrNull(x.rank - 1)
        Box(
            Modifier.widthIn(min = 38.dp).height(34.dp).clip(RoundedCornerShape(10.dp)).background(medali ?: Color.Transparent).padding(horizontal = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Teks("${x.rank}", judul(if (x.rank > 999) 14.sp else 18.sp, FontWeight.Bold), warna = if (medali != null) Color(0xFF2B1B08) else tinta.copy(alpha = 0.8f), baris = 1)
        }
        Teks(avatar(x.avatar), badan(25.sp), Modifier.padding(start = 10.dp))
        Teks(x.name, judul(18.sp), Modifier.weight(1f).padding(horizontal = 11.dp), warna = tinta, baris = 1)
        if (x.rank == 1) IkonPixel(Ikon.PIALA, if (x.you) tinta else MEDALI[0], 20.dp, Modifier.padding(end = 9.dp))
        Teks(if (mode == Mode.ONLINE) pluralStringResource(R.plurals.menang_angka, x.score, x.score) else "${x.score}", judul(20.sp, FontWeight.Bold), warna = tinta, baris = 1)
    }
}
