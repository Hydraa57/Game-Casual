package com.pixelmatrix.game.akun

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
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
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Papan yang ada pesertanya. Duel satu HP tidak ikut: tidak ada yang tahu siapa yang main. */
private val PAPAN = listOf(Mode.KLASIK, Mode.HARIAN, Mode.KILAT, Mode.ONLINE)

private val MEDALI = listOf(Color(0xFFFFC531), Color(0xFFC9D2E3), Color(0xFFE09A5B))

@Composable
fun LayarPeringkat(awal: Mode, onKembali: () -> Unit, onAkun: () -> Unit, onMain: (Mode) -> Unit, contoh: IsiPapan? = null) {
    val alat = LocalAlat.current
    val t = LocalTema.current
    val akun = alat.akun
    var mode by rememberSaveable { mutableStateOf(awal) }
    var semua by rememberSaveable { mutableStateOf(false) }
    var ulang by remember { mutableIntStateOf(0) }
    var dilaporkan by remember { mutableStateOf<String?>(null) }
    // Dibedakan per papan supaya berpindah tab tidak menampilkan isi papan sebelumnya.
    var isi by remember(mode, semua, ulang) { mutableStateOf<Balasan<IsiPapan>?>(contoh?.let { Balasan.Sukses(it) }) }

    // Skor yang baru terkirim dan akun yang baru dibuat mengubah papan ini juga.
    DisposableEffect(mode, semua, ulang, akun.pemain?.id, akun.adaTertunda) {
        val panggilan = if (contoh != null) null else akun.papan(mode, semua, hariIni()) {
            isi = it
            if (!semua) akun.peringkatDilihat(mode)
        }
        onDispose { panggilan?.cancel() }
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
                Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (mode == Mode.HARIAN) {
                        Teks(stringResource(R.string.papan_harian_ket), badan(14.sp, true), Modifier.fillMaxWidth().padding(vertical = 12.dp), warna = t.teksRedup, rata = TextAlign.Center)
                    } else {
                        Tab(listOf(false to stringResource(R.string.minggu_ini), true to stringResource(R.string.sepanjang_masa)), semua, halus = true) { semua = it }
                    }
                }

                val b = isi
                (b as? Balasan.Sukses)?.isi?.let { x ->
                    val sisa = x.endsAt?.let { sisaWaktu(it) }
                    if (sisa != null) Teks(stringResource(R.string.papan_ulang, sisa), badan(13.sp, true), Modifier.fillMaxWidth().padding(bottom = 8.dp), warna = t.teksRedup, rata = TextAlign.Center)
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    when {
                        b == null -> Teks(stringResource(R.string.sebentar), badan(16.sp, true), Modifier.padding(top = 70.dp), warna = t.teksRedup)
                        b is Balasan.Gagal -> Kosong(Wajah.SEDIH, stringResource(R.string.papan_gagal)) { Tombol(stringResource(R.string.coba_lagi), { ulang++ }, ikon = Ikon.ULANG) }
                        b is Balasan.Sukses && b.isi.rows.isEmpty() -> Kosong(Wajah.KEDIP, stringResource(if (mode == Mode.ONLINE) R.string.papan_kosong_online else R.string.papan_kosong)) {
                            Tombol(stringResource(R.string.main), { onMain(mode) }, ikon = Ikon.MAIN)
                        }
                        b is Balasan.Sukses -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            item("podium") { Podium(b.isi.rows.take(3), mode) { if (!it.you) dilaporkan = it.name } }
                            items(b.isi.rows.drop(3), key = { it.name }) { x -> BarisPeringkat(x, mode) { if (!x.you) dilaporkan = x.name } }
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

/** "2 hari 5 jam"; `null` kalau waktunya sudah lewat. */
@Composable
private fun sisaWaktu(sampai: Long): String? {
    var kini by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(sampai) { while (true) { delay(20_000); kini = System.currentTimeMillis() } }
    val menit = (sampai - kini) / 60_000
    return when {
        menit < 0 -> null
        menit >= 24 * 60 -> stringResource(R.string.sisa_hari, (menit / 1440).toInt(), (menit % 1440 / 60).toInt())
        menit >= 60 -> stringResource(R.string.sisa_jam, (menit / 60).toInt(), (menit % 60).toInt())
        else -> stringResource(R.string.sisa_menit, menit.toInt() + 1)
    }
}

/** Tiga teratas di atas balok pixel; yang nomor satu di tengah dan paling tinggi. */
@Composable
private fun Podium(tiga: List<BarisPapan>, mode: Mode, onKetuk: (BarisPapan) -> Unit) {
    val diam = LocalAlat.current.kurangiGerak
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        for ((urutan, tinggi) in listOf(1 to 66, 0 to 94, 2 to 48)) {
            val x = tiga.getOrNull(urutan)
            if (x == null) { Spacer(Modifier.weight(1f)); continue }
            // Baloknya tumbuh bergantian, juara tiga dulu.
            val naik = remember { Animatable(if (diam) 1f else 0f) }
            LaunchedEffect(Unit) { delay((2 - urutan) * 130L); naik.animateTo(1f, spring(0.62f, 260f)) }
            KolomPodium(x, mode, tinggi.dp, { naik.value }, Modifier.weight(1f)) { onKetuk(x) }
        }
    }
}

@Composable
private fun KolomPodium(x: BarisPapan, mode: Mode, tinggi: Dp, naik: () -> Float, modifier: Modifier, onKetuk: () -> Unit) {
    val t = LocalTema.current
    val medali = MEDALI[x.rank.coerceIn(1, 3) - 1]
    Column(
        modifier.clickable(enabled = !x.you, onClickLabel = stringResource(R.string.laporkan), onClick = onKetuk).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (x.rank == 1) IkonPixel(Ikon.MAHKOTA, medali, 26.dp, Modifier.padding(bottom = 1.dp))
        Teks(avatar(x.avatar), badan(if (x.rank == 1) 40.sp else 32.sp))
        // Nama sendiri diberi alas supaya langsung ketemu.
        Box(Modifier.padding(top = 3.dp).clip(RoundedCornerShape(9.dp)).background(if (x.you) t.aksen else Color.Transparent).padding(horizontal = 6.dp, vertical = 1.dp)) {
            Teks(x.name, judul(14.sp), warna = if (x.you) t.aksenTeks else t.teks, rata = TextAlign.Center, baris = 1)
        }
        Teks(skorPapan(x, mode), badan(13.sp, true), Modifier.padding(bottom = 5.dp), warna = t.teksRedup, baris = 1)
        Box(
            Modifier.fillMaxWidth().height(tinggi).drawBehind {
                // Baloknya tersusun dari kotak-kotak, seperti papannya.
                val kolom = 5
                val celah = 2.dp.toPx()
                val k = (size.width - celah * (kolom - 1)) / kolom
                val baris = (size.height / (k + celah)).roundToInt().coerceAtLeast(1)
                val tinggiKotak = (size.height + celah) / baris - celah
                val turun = size.height * (1f - naik())
                clipRect {
                    for (b in 0 until baris) for (c in 0 until kolom) {
                        val gelap = 0.06f + 0.36f * b / baris + if ((b * 3 + c * 5 + x.rank) % 4 == 0) 0.07f else 0f
                        drawRoundRect(lerp(medali, Color(0xFF2B1B53), gelap), Offset(c * (k + celah), turun + b * (tinggiKotak + celah)), Size(k, tinggiKotak), CornerRadius(k * 0.2f))
                    }
                }
            },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.graphicsLayer { alpha = naik().coerceIn(0f, 1f) }.clip(RoundedCornerShape(10.dp)).background(medali).padding(horizontal = 13.dp, vertical = 1.dp),
            ) { Teks("${x.rank}", judul(if (x.rank == 1) 30.sp else 24.sp, FontWeight.Bold), warna = Color(0xFF2B1B08)) }
        }
    }
}

@Composable
private fun skorPapan(x: BarisPapan, mode: Mode): String =
    if (mode == Mode.ONLINE) pluralStringResource(R.plurals.menang_angka, x.score, x.score) else "${x.score}"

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
        Teks(skorPapan(x, mode), judul(20.sp, FontWeight.Bold), warna = tinta, baris = 1)
    }
}
