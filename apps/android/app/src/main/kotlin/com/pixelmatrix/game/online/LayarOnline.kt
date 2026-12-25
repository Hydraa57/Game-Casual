package com.pixelmatrix.game.online

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.pixelmatrix.engine.Rules
import com.pixelmatrix.game.BuildConfig
import com.pixelmatrix.game.LocalAlat
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.delay
import kotlin.math.exp
import com.pixelmatrix.game.R
import com.pixelmatrix.game.emot.MukaDiam
import com.pixelmatrix.game.emot.MukaPixel
import com.pixelmatrix.game.gambar.Ikon
import com.pixelmatrix.game.gambar.Wajah
import com.pixelmatrix.game.akun.KartuPemain
import com.pixelmatrix.game.tema.peringatan
import com.pixelmatrix.game.komponen.BilahPixel
import com.pixelmatrix.game.komponen.Halaman
import com.pixelmatrix.game.komponen.IkonPixel
import com.pixelmatrix.game.komponen.Isian
import com.pixelmatrix.game.komponen.JenisIsian
import com.pixelmatrix.game.komponen.JudulBagian
import com.pixelmatrix.game.komponen.Kartu
import com.pixelmatrix.game.komponen.Piko
import com.pixelmatrix.game.komponen.PilihAvatar
import com.pixelmatrix.game.komponen.Teks
import com.pixelmatrix.game.komponen.Tombol
import com.pixelmatrix.game.komponen.TombolIkon
import com.pixelmatrix.game.komponen.TombolLembut
import com.pixelmatrix.game.layar.SITUS
import com.pixelmatrix.game.layar.TAUTAN_PLAY
import com.pixelmatrix.game.papan.Papan
import com.pixelmatrix.game.solo.KartuBerkaki
import com.pixelmatrix.game.solo.KartuTarget
import com.pixelmatrix.game.solo.Lapisan
import com.pixelmatrix.game.solo.LayarPenuh
import com.pixelmatrix.game.solo.LayarTetapNyala
import com.pixelmatrix.game.solo.Nyawa
import com.pixelmatrix.game.solo.PutarFrame
import com.pixelmatrix.game.solo.namaChaos
import com.pixelmatrix.game.solo.redupDiLatar
import com.pixelmatrix.game.suara.Suasana
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.badan
import com.pixelmatrix.game.tema.judul
import com.pixelmatrix.game.tema.peringatan
import kotlin.math.ceil
import kotlin.math.roundToInt

private val BIRU = Color(0xFF4D9BE6)
private val MERAH = Color(0xFFE43B44)

@Composable
fun LayarOnline(onKeluar: () -> Unit, onMainLain: () -> Unit = onKeluar, onAkun: () -> Unit = {}, undangan: String? = null, onUndanganDipakai: () -> Unit = {}, ruangAwal: RuangOnline? = null) {
    val alat = LocalAlat.current
    val ruang = ruangAwal ?: remember {
        val h = Handler(Looper.getMainLooper())
        RuangOnline(alat, SoketIo(BuildConfig.SERVER, { h.post(it) }, { ms, f -> h.postDelayed(f, ms) }))
    }
    var yakinKeluar by remember { mutableStateOf(false) }
    var pesanDipilih by remember { mutableStateOf<PesanChat?>(null) }
    var wajahDipilih by remember { mutableStateOf<Pair<String, String>?>(null) }
    DisposableEffect(ruang) {
        ruang.buka()
        onDispose { ruang.tutup() }
    }
    LifecycleResumeEffect(ruang) {
        ruang.dibukaLagi()
        onPauseOrDispose { }
    }
    LifecycleStartEffect(ruang) {
        ruang.ditinggal(false)
        onStopOrDispose { ruang.ditinggal(true) }
    }
    LaunchedEffect(Unit) { if (ruang.match == null) alat.suara.suasana(Suasana.MENU) }

    fun mundur() {
        when {
            ruang.antrean != null -> ruang.batalCari()
            ruang.hasil != null -> if (ruang.room?.quickMatch == true) ruang.keluarRoom() else ruang.kembaliKeLobby()
            ruang.room != null -> yakinKeluar = true
            else -> onKeluar()
        }
    }
    BackHandler { if (yakinKeluar) yakinKeluar = false else if (wajahDipilih != null) wajahDipilih = null else if (pesanDipilih != null) pesanDipilih = null else mundur() }

    Box(Modifier.fillMaxSize()) {
        val room = ruang.room
        val match = ruang.match
        when {
            room != null && match != null -> LayarMatch(ruang, match, { id, nama -> wajahDipilih = id to nama }) { yakinKeluar = true }
            room != null && room.quickMatch -> Perkenalan(ruang, room)
            room != null -> Lobby(ruang, room, { pesanDipilih = it }, { id, nama -> wajahDipilih = id to nama }) { yakinKeluar = true }
            // Selama belum tersambung, tidak ada formulir sama sekali: mengisi
            // nama dan kode lalu tahu servernya belum siap itu mengesalkan.
            ruang.sambungan != Sambungan.TERSAMBUNG -> Gerbang(ruang, onKeluar, onMainLain)
            else -> PintuMasuk(ruang, onKeluar, onAkun, undangan, onUndanganDipakai)
        }
        // Lobby yang sinyalnya putus ditutup dulu. Tombol di bawahnya tidak akan
        // sampai ke server, dan daftar pemainnya sudah tidak bisa dipercaya.
        Lapisan(room != null && match == null && ruang.sambungan != Sambungan.TERSAMBUNG && !yakinKeluar) {
            Kartu(Modifier.fillMaxWidth(), PaddingValues(20.dp)) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Piko(Wajah.KAGET, 72.dp)
                    Teks(stringResource(R.string.menyambung_lagi), judul(23.sp), rata = TextAlign.Center)
                    Teks(stringResource(if (ruang.tahap == Tahap.HP_OFFLINE) R.string.hp_offline_isi else R.string.kursi_ditahan), badan(15.sp), warna = LocalTema.current.teksRedup, rata = TextAlign.Center)
                    BilahTunggu(ruang)
                    TombolLembut(stringResource(R.string.keluar), { yakinKeluar = true }, Modifier.fillMaxWidth())
                }
            }
        }
        Lapisan(pesanDipilih != null && room != null && match == null && !yakinKeluar) { pesanDipilih?.let { KartuPesan(ruang, it) { pesanDipilih = null } } }
        // Mukanya hilang kalau pemiliknya keluar, dan kartunya ikut tertutup.
        val wajah = wajahDipilih?.let { (id, nama) -> ruang.wajahTeman[id]?.let { Triple(id, nama, it) } }
        Lapisan(wajah != null && (match == null || ruang.hasil != null) && !yakinKeluar) { wajah?.let { (id, nama, muka) -> KartuWajah(ruang, id, nama, muka) { wajahDipilih = null } } }
        Lapisan(ruang.antrean != null && room == null) { ruang.antrean?.let { KartuCari(ruang, it) } }
        Lapisan(yakinKeluar) {
            Kartu(Modifier.fillMaxWidth(), PaddingValues(20.dp)) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Piko(Wajah.SEDIH, 72.dp)
                    Teks(stringResource(R.string.keluar_room_tanya), judul(23.sp), rata = TextAlign.Center)
                    Teks(stringResource(R.string.keluar_room_isi), badan(15.sp), warna = LocalTema.current.teksRedup, rata = TextAlign.Center)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TombolLembut(stringResource(R.string.batal), { yakinKeluar = false }, Modifier.weight(1f))
                        Tombol(stringResource(R.string.keluar), { yakinKeluar = false; ruang.keluarRoom() }, Modifier.weight(1f), Color(0xFFD6333F), Color.White)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- gerbang

/** Detik yang sudah dihabiskan menunggu sambungan. */
@Composable
private fun detikMenunggu(ruang: RuangOnline): Float {
    var detik by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(ruang) {
        while (true) {
            detik = (System.nanoTime() - ruang.mulaiMenunggu) / 1e9f
            delay(120)
        }
    }
    return detik
}

/**
 * Bilah yang terus maju tapi tidak pernah penuh sebelum waktunya.
 *
 * Lamanya bangun tidak bisa diketahui dari sini, jadi bilahnya mengikuti waktu
 * bangun yang biasa (semenit) dan makin pelan, bukan berpura-pura tahu.
 */
@Composable
private fun BilahTunggu(ruang: RuangOnline) {
    val t = LocalTema.current
    val detik = detikMenunggu(ruang)
    val lama = if (ruang.tahap == Tahap.MEMBANGUNKAN) 32f else 5f
    BilahPixel(if (ruang.tahap == Tahap.HP_OFFLINE) 0f else 0.96f * (1f - exp(-detik / lama)), 18, t.aksen, Modifier.fillMaxWidth(), 14.dp)
}

/** Ruang tunggu sebelum pintu masuk: tidak ada yang bisa masuk room sebelum servernya menjawab. */
@Composable
private fun Gerbang(ruang: RuangOnline, onKeluar: () -> Unit, onMainLain: () -> Unit) {
    val t = LocalTema.current
    val tahap = ruang.tahap
    val putus = tahap == Tahap.HP_OFFLINE
    Halaman(stringResource(R.string.mode_online), onKeluar) {
        ruang.galat?.takeIf { it == "SEAT_LOST" }?.let { KartuGalat(ruang, it) }
        Kartu(Modifier.fillMaxWidth(), PaddingValues(20.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Piko(if (putus) Wajah.SEDIH else Wajah.KEDIP, 84.dp)
                Teks(
                    stringResource(
                        when {
                            putus -> R.string.hp_offline
                            ruang.diperbarui -> R.string.server_diperbarui
                            tahap == Tahap.MEMBANGUNKAN -> R.string.server_bangun
                            else -> R.string.menyambungkan
                        },
                    ),
                    judul(23.sp), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, rata = TextAlign.Center,
                )
                Teks(
                    stringResource(
                        when {
                            putus -> R.string.hp_offline_isi
                            tahap == Tahap.MEMBANGUNKAN -> R.string.server_bangun_isi
                            else -> R.string.menyambungkan_isi
                        },
                    ),
                    badan(15.sp), warna = t.teksRedup, rata = TextAlign.Center,
                )
                if (!putus) {
                    BilahTunggu(ruang)
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BarisTahap(stringResource(R.string.tahap_server), selesai = tahap == Tahap.MEMERIKSA, jalan = tahap != Tahap.MEMERIKSA)
                        BarisTahap(stringResource(R.string.tahap_cek), selesai = false, jalan = tahap == Tahap.MEMERIKSA)
                        BarisTahap(stringResource(R.string.tahap_masuk), selesai = false, jalan = false)
                    }
                }
            }
        }
        if (putus) Tombol(stringResource(R.string.coba_lagi), ruang::cobaLagi, Modifier.fillMaxWidth(), ikon = Ikon.ULANG, besar = true)
        if (putus || tahap == Tahap.MEMBANGUNKAN) {
            TombolLembut(stringResource(R.string.main_kilat_dulu), onMainLain, Modifier.fillMaxWidth(), Ikon.MAIN)
            if (!putus) Teks(stringResource(R.string.main_kilat_dulu_isi), badan(13.sp), Modifier.fillMaxWidth(), warna = t.teksRedup, rata = TextAlign.Center)
        }
    }
}

@Composable
private fun BarisTahap(nama: String, selesai: Boolean, jalan: Boolean) {
    val t = LocalTema.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        val kotak = if (selesai) Color(0xFF63C74D) else if (jalan) t.aksen else t.permukaanTinggi
        Box(Modifier.width(18.dp).height(18.dp).clip(RoundedCornerShape(5.dp)).background(kotak), contentAlignment = Alignment.Center) {
            if (selesai) IkonPixel(Ikon.CENTANG, Color.White, 11.dp)
        }
        Teks(nama, badan(15.sp, jalan), Modifier.padding(start = 11.dp), warna = if (jalan || selesai) t.teks else t.teksRedup)
    }
}

// ------------------------------------------------------------ pintu masuk

@Composable
private fun PintuMasuk(ruang: RuangOnline, onKeluar: () -> Unit, onAkun: () -> Unit, undangan: String?, onUndanganDipakai: () -> Unit) {
    val alat = LocalAlat.current
    val t = LocalTema.current
    val s = alat.gudang.setelan
    val akun = alat.akun.pemain
    var namaTamu by rememberSaveable { mutableStateOf(s.nama.ifEmpty(::namaAcak)) }
    var avatarTamu by rememberSaveable { mutableStateOf(s.avatar) }
    var kode by rememberSaveable { mutableStateOf("") }
    // Yang punya akun bermain dengan nama akunnya, supaya menangnya jelas milik siapa.
    val nama = akun?.name ?: namaTamu.trim()
    val avatar = akun?.avatar ?: avatarTamu
    val namaSah = akun != null || (Regex("^[\\p{L}\\p{N} _.-]+$").matches(nama) &&
        nama.length in Rules.NICKNAME_MIN_LENGTH..Rules.NICKNAME_MAX_LENGTH && !NamaKasar.mengandung(nama))
    val bisa = namaSah && !ruang.sibuk && ruang.sambungan == Sambungan.TERSAMBUNG
    // Datang dari tautan undangan: langsung masuk, tidak perlu menyalin kodenya lagi.
    LaunchedEffect(undangan) {
        if (undangan == null) return@LaunchedEffect
        kode = undangan
        if (bisa) ruang.gabung(undangan, nama, avatar)
        onUndanganDipakai()
    }
    fun simpan() { if (akun == null) alat.gudang.ubahSetelan { it.copy(nama = nama, avatar = avatar) } }

    Halaman(stringResource(R.string.mode_online), onKeluar, Modifier.imePadding(), aksi = { LampuSambungan(ruang) }) {
        KabarSambungan(ruang)
        if (akun != null) {
            KartuPemain(akun, onAkun)
        } else {
            Kartu(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Isian(namaTamu, { namaTamu = it.take(Rules.NICKNAME_MAX_LENGTH) }, stringResource(R.string.nama_kamu), stringResource(R.string.nama_contoh))
                    if (namaTamu.isNotEmpty() && !namaSah) {
                        Teks(stringResource(if (NamaKasar.mengandung(namaTamu)) R.string.nama_kasar else R.string.nama_aturan), badan(14.sp), warna = t.peringatan)
                    }
                    PilihAvatar(avatarTamu) { avatarTamu = it }
                }
            }
        }
        Tombol(stringResource(R.string.cari_lawan), { simpan(); ruang.cariLawan(nama, avatar) }, Modifier.fillMaxWidth(), ikon = Ikon.GLOBE, besar = true, aktif = bisa)
        Teks(stringResource(R.string.cari_lawan_ket), badan(14.sp), Modifier.fillMaxWidth(), warna = t.teksRedup, rata = TextAlign.Center)

        JudulBagian(stringResource(R.string.main_teman))
        Kartu(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Tombol(stringResource(R.string.buat_room), { simpan(); ruang.buatRoom(nama, avatar) }, Modifier.fillMaxWidth(), t.kedua, Color.White, Ikon.TAMBAH, aktif = bisa)
                Isian(
                    kode, { baru -> kode = baru.uppercase().filter(Char::isLetterOrDigit).take(Rules.ROOM_CODE_LENGTH) },
                    stringResource(R.string.kode_room), "ABC234", JenisIsian.KODE,
                )
                TombolLembut(stringResource(R.string.gabung), { simpan(); ruang.gabung(kode, nama, avatar) }, Modifier.fillMaxWidth(), aktif = bisa && kode.length == Rules.ROOM_CODE_LENGTH)
            }
        }
        JudulBagian(stringResource(R.string.lawan_bot))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for ((tingkat, teks) in listOf("easy" to R.string.bot_santai, "medium" to R.string.bot_jago, "hard" to R.string.bot_sangar)) {
                TombolLembut(stringResource(teks), { simpan(); ruang.lawanBot(nama, avatar, tingkat) }, Modifier.weight(1f), aktif = bisa, tepi = 6.dp)
            }
        }
        Teks(stringResource(R.string.online_privasi), badan(13.sp), warna = t.teksRedup)
    }
}

// ------------------------------------------------------------ cari lawan

/** Menunggu orang lain. Lamanya selalu terlihat: menunggu tanpa ujung itu yang bikin orang pergi. */
@Composable
private fun KartuCari(ruang: RuangOnline, a: Antrean) {
    val t = LocalTema.current
    var berlalu by remember(a) { mutableFloatStateOf(0f) }
    LaunchedEffect(a) {
        while (true) {
            berlalu = (System.nanoTime() - ruang.antreanSejak) / 1e6f
            delay(80)
        }
    }
    val ketemu = a.players > 1
    Kartu(Modifier.fillMaxWidth(), PaddingValues(20.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(13.dp)) {
            KursiCari(a.players, ruang.avatarPencari)
            Teks(
                if (ketemu) stringResource(R.string.lawan_ketemu, a.players) else stringResource(R.string.mencari_lawan),
                judul(24.sp), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, rata = TextAlign.Center,
            )
            Teks(stringResource(if (ketemu) R.string.lawan_ketemu_isi else R.string.mencari_lawan_isi), badan(15.sp), warna = t.teksRedup, rata = TextAlign.Center)
            BilahPixel((berlalu / a.startsInMs.coerceAtLeast(1)).coerceIn(0f, 1f), 18, if (ketemu) Color(0xFF63C74D) else t.aksen, Modifier.fillMaxWidth(), 14.dp)
            TombolLembut(stringResource(R.string.batal), ruang::batalCari, Modifier.fillMaxWidth())
        }
    }
}

/** Empat kursi: yang masih kosong berputar mencari, yang terisi berhenti dan menyala. */
@Composable
private fun KursiCari(pemain: Int, avatarku: String) {
    val t = LocalTema.current
    val diam = LocalAlat.current.kurangiGerak
    var putaran by remember { mutableIntStateOf(0) }
    LaunchedEffect(diam) { if (!diam) while (true) { delay(95); putaran++ } }
    val hewan = remember { AVATAR.values.toList() }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (i in 0 until 4) {
            val isi = i < pemain
            Box(
                Modifier.size(58.dp).clip(RoundedCornerShape(17.dp)).background(if (i == 0) t.aksen else if (isi) Color(0xFF63C74D) else t.bibir),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    i == 0 -> Teks(avatar(avatarku), badan(31.sp))
                    isi -> IkonPixel(Ikon.CENTANG, Color.White, 28.dp)
                    diam -> Teks("?", judul(26.sp), warna = t.teksRedup)
                    else -> Teks(hewan[(putaran + i * 5) % hewan.size], badan(27.sp), Modifier.alpha(0.42f))
                }
            }
        }
    }
}

/** Beberapa detik antara lawan ketemu dan hitung mundur: siapa melawan siapa. */
@Composable
private fun Perkenalan(ruang: RuangOnline, room: KeadaanRoom) {
    val t = LocalTema.current
    val diam = LocalAlat.current.kurangiGerak
    val urut = room.players.sortedByDescending { it.id == ruang.saya }
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Teks(stringResource(R.string.siap_siap), judul(32.sp, FontWeight.Bold), Modifier.padding(bottom = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }, rata = TextAlign.Center)
        urut.forEachIndexed { i, p ->
            if (i == 1 && urut.size == 2) Muncul(260, diam, dari = 0f) { Teks("VS", judul(44.sp, FontWeight.Bold), warna = t.aksen) }
            Muncul(i * 140, diam, dari = if (i % 2 == 0) -1f else 1f) { KartuLawan(p, p.id == ruang.saya, urut.size <= 2) }
        }
        val s = room.settings
        Teks(stringResource(R.string.aturan_cepat, s.targetScore, "%d:%02d".format(s.timeLimitSec / 60, s.timeLimitSec % 60)), badan(16.sp, true), Modifier.padding(top = 6.dp), warna = t.teksRedup, rata = TextAlign.Center)
    }
}

@Composable
private fun KartuLawan(p: Pemain, aku: Boolean, besar: Boolean) {
    val t = LocalTema.current
    val tinta = if (aku) t.aksenTeks else t.teks
    Kartu(Modifier.widthIn(max = 420.dp).fillMaxWidth(), PaddingValues(horizontal = 18.dp, vertical = if (besar) 18.dp else 11.dp), if (aku) t.aksen else t.permukaan) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Teks(avatar(p.avatar), badan(if (besar) 46.sp else 32.sp))
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Teks(p.nickname, judul(if (besar) 26.sp else 21.sp), warna = tinta, baris = 1)
                Teks(
                    if (aku) stringResource(R.string.kamu) else if (p.bot != null) stringResource(R.string.bot_angka, stringResource(namaBot(p.bot))) else stringResource(R.string.lawanmu),
                    badan(14.sp, true), warna = if (aku) tinta.copy(alpha = 0.8f) else t.teksRedup,
                )
            }
        }
    }
}

/** Isi yang meluncur masuk dari samping ([dari] -1 kiri, 1 kanan) atau membesar di tempat (0). */
@Composable
private fun Muncul(tundaMs: Int, diam: Boolean, dari: Float, isi: @Composable () -> Unit) {
    val m = remember { Animatable(if (diam) 1f else 0f) }
    LaunchedEffect(Unit) { delay(tundaMs.toLong()); m.animateTo(1f, spring(0.68f, 210f)) }
    Box(
        Modifier.graphicsLayer {
            translationX = (1f - m.value) * dari * size.width * 1.2f
            if (dari == 0f) { scaleX = m.value; scaleY = m.value }
            alpha = (m.value * 1.6f).coerceIn(0f, 1f)
        },
    ) { isi() }
}

/** Nama untuk yang belum mengisi apa pun, supaya "Cari lawan" bisa langsung ditekan. */
private fun namaAcak(): String = listOf("Jempol", "Kilat", "Pixel", "Gesit", "Lincah", "Komet").random() + kotlin.random.Random.nextInt(10, 100)

@Composable
private fun LampuSambungan(ruang: RuangOnline) {
    val ping = ruang.room?.players?.find { it.id == ruang.saya }?.latencyMs?.roundToInt() ?: ruang.pingMs
    val (warna, teks) = when (ruang.sambungan) {
        Sambungan.TERSAMBUNG -> (if ((ping ?: 0) > PING_LAMBAT) Color(0xFFFFC531) else Color(0xFF63C74D)) to
            if (ping == null) stringResource(R.string.tersambung) else "$ping ms"
        Sambungan.MENYAMBUNG -> Color(0xFFFFC531) to stringResource(R.string.menyambung)
        Sambungan.PUTUS -> Color(0xFFFF5C6A) to stringResource(R.string.terputus)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(12.dp).height(12.dp).clip(RoundedCornerShape(3.dp)).background(warna))
        Teks(teks, badan(14.sp, true), Modifier.padding(start = 7.dp), warna = LocalTema.current.teksRedup)
    }
}

/** Di atas ini ketukan terasa telat; pemain diberi tahu sebelum masuk, bukan sesudah kalah. */
private const val PING_LAMBAT = 250

@Composable
private fun KartuGalat(ruang: RuangOnline, galat: String) {
    Kartu(Modifier.fillMaxWidth().clickable { ruang.galat = null }, warna = Color(0xFF9C2430)) {
        Teks(stringResource(pesanGalat(galat)), badan(15.sp, true), warna = Color.White)
    }
}

@Composable
private fun KabarSambungan(ruang: RuangOnline) {
    ruang.galat?.let { KartuGalat(ruang, it) }
    if (ruang.room == null && (ruang.pingMs ?: 0) > PING_LAMBAT) {
        Kartu(Modifier.fillMaxWidth()) {
            Teks(stringResource(R.string.koneksi_lambat, ruang.pingMs ?: 0), badan(15.sp), warna = LocalTema.current.teks)
        }
    }
}

private fun pesanGalat(kode: String): Int = when (kode) {
    "ROOM_NOT_FOUND" -> R.string.galat_tak_ada
    "ROOM_FULL" -> R.string.galat_penuh
    "GAME_IN_PROGRESS" -> R.string.galat_berjalan
    "NICKNAME_TAKEN" -> R.string.galat_nama_dipakai
    "NICKNAME_INVALID", "INVALID_PAYLOAD" -> R.string.nama_aturan
    "NOT_HOST" -> R.string.galat_bukan_host
    "NOT_ENOUGH_PLAYERS" -> R.string.galat_belum_siap
    "TEAM_FULL" -> R.string.galat_tim_penuh
    "UNEVEN_TEAMS" -> R.string.galat_tim_timpang
    "BELUM_NYAMBUNG" -> R.string.galat_belum_nyambung
    "SEAT_LOST", "NOT_IN_ROOM" -> R.string.galat_kursi_hangus
    else -> R.string.galat_umum
}

// ------------------------------------------------------------------ lobby

private fun bagikanRoom(konteks: Context, kode: String) {
    val tautan = "$SITUS/${konteks.getString(R.string.kode_bahasa)}/play/room?code=$kode"
    val kirim = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, konteks.getString(R.string.undangan, kode, tautan, TAUTAN_PLAY))
    }
    konteks.startActivity(Intent.createChooser(kirim, null))
}

@Composable
private fun Lobby(ruang: RuangOnline, room: KeadaanRoom, onPesan: (PesanChat) -> Unit, onWajah: (String, String) -> Unit, onKeluar: () -> Unit) {
    val konteks = LocalContext.current
    val t = LocalTema.current
    val s = room.settings
    val aku = room.players.find { it.id == ruang.saya }
    Halaman(stringResource(R.string.lobby), onKeluar, aksi = { LampuSambungan(ruang) }) {
        KabarSambungan(ruang)
        Kartu(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Teks(stringResource(R.string.kode_room), badan(14.sp, true), warna = t.teksRedup)
                Row(
                    Modifier.widthIn(max = 288.dp).fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = room.roomCode.toList().joinToString(" ") },
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (c in room.roomCode) {
                        Box(Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(12.dp)).background(t.aksen), contentAlignment = Alignment.Center) {
                            Teks("$c", judul(30.sp, FontWeight.Bold), warna = t.aksenTeks)
                        }
                    }
                }
                TombolLembut(stringResource(R.string.undang), { bagikanRoom(konteks, room.roomCode) }, Modifier.fillMaxWidth(), Ikon.BAGIKAN)
            }
        }

        JudulBagian(stringResource(R.string.pemain_angka, room.players.size, s.maxPlayers))
        if (s.beregu) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for ((tim, nama, warna) in listOf(Triple("a", R.string.tim_biru, BIRU), Triple("b", R.string.tim_merah, MERAH))) {
                    Kartu(Modifier.weight(1f), PaddingValues(12.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Teks(stringResource(nama), judul(17.sp), warna = if (t.terang) t.teks else warna)
                            for (p in room.players.filter { it.team == tim }) BarisPemain(ruang, room, p, onWajah, sempit = true)
                            if (aku?.team != tim) TombolLembut(stringResource(R.string.pindah_sini), { ruang.pindahTim(tim) }, Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        } else {
            Kartu(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { for (p in room.players) BarisPemain(ruang, room, p, onWajah) }
            }
        }
        if (ruang.isHost && room.players.size < s.maxPlayers) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for ((tingkat, teks) in listOf("easy" to R.string.bot_santai, "medium" to R.string.bot_jago, "hard" to R.string.bot_sangar)) {
                    TombolLembut("+ " + stringResource(teks), { ruang.tambahBot(tingkat) }, Modifier.weight(1f), aktif = !ruang.sibuk, tepi = 6.dp)
                }
            }
        }

        // Tombol utama ditaruh sebelum pengaturan supaya terlihat tanpa menggulir.
        if (ruang.isHost) {
            val lain = room.players.filter { it.id != ruang.saya && it.connected }
            val siap = lain.isNotEmpty() && lain.all { it.isReady }
            Tombol(stringResource(R.string.mulai), ruang::mulai, Modifier.fillMaxWidth(), ikon = Ikon.MAIN, besar = true, aktif = siap && !ruang.sibuk)
            if (!siap) Teks(stringResource(if (lain.isEmpty()) R.string.tunggu_pemain else R.string.tunggu_siap), badan(14.sp, true), Modifier.fillMaxWidth(), warna = t.teksRedup, rata = TextAlign.Center)
        } else {
            val siap = aku?.isReady == true
            Tombol(stringResource(if (siap) R.string.batal_siap else R.string.saya_siap), { ruang.siap(!siap) }, Modifier.fillMaxWidth(), if (siap) t.permukaanTinggi else t.aksen, if (siap) t.teks else t.aksenTeks, Ikon.CENTANG, besar = true)
            if (siap) Teks(stringResource(R.string.tunggu_host), badan(14.sp, true), Modifier.fillMaxWidth(), warna = t.teksRedup, rata = TextAlign.Center)
        }

        JudulBagian(stringResource(R.string.chat_judul))
        KartuObrolan(ruang, room, onPesan)

        JudulBagian(stringResource(R.string.aturan_match))
        Kartu(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val ubah = ruang.isHost && !ruang.sibuk
                Pilihan(stringResource(R.string.maks_pemain), (2..Rules.MAX_PLAYERS_LIMIT).toList(), s.maxPlayers, { "$it" }, ubah) { ruang.ubahSetelan(s.copy(maxPlayers = it, teamMode = if (it in listOf(4, 6, 8)) s.teamMode else "ffa")) }
                Pilihan(stringResource(R.string.target_skor), Rules.ALLOWED_TARGET_SCORES, s.targetScore, { "$it" }, ubah) { ruang.ubahSetelan(s.copy(targetScore = it)) }
                Pilihan(stringResource(R.string.batas_waktu), Rules.ALLOWED_TIME_LIMITS_SEC, s.timeLimitSec, { "%d:%02d".format(it / 60, it % 60) }, ubah) { ruang.ubahSetelan(s.copy(timeLimitSec = it)) }
                if (s.maxPlayers in listOf(4, 6, 8)) {
                    val bebas = stringResource(R.string.bebas)
                    val beregu = stringResource(R.string.beregu, s.maxPlayers / 2)
                    Pilihan(stringResource(R.string.mode_main), listOf("ffa", "teams"), s.teamMode, { if (it == "ffa") bebas else beregu }, ubah) { ruang.ubahSetelan(s.copy(teamMode = it)) }
                }
            }
        }
    }
}

@Composable
private fun BarisPemain(ruang: RuangOnline, room: KeadaanRoom, p: Pemain, onWajah: (String, String) -> Unit, sempit: Boolean = false) {
    val t = LocalTema.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Teks(avatar(p.avatar), badan(if (sempit) 20.sp else 27.sp))
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Teks(p.nickname, judul(if (sempit) 15.sp else 18.sp), baris = 1)
            val ms = p.latencyMs?.roundToInt()
            val kabar = when {
                p.bot != null -> null
                !p.connected -> Kabar.PUTUS
                p.away -> Kabar.AFK
                else -> null
            }
            val ket = listOfNotNull(
                p.bot?.let { stringResource(R.string.bot_angka, stringResource(namaBot(it))) },
                if (p.id == room.hostId) stringResource(R.string.host) else null,
                if (p.bot == null && kabar == null && ms != null) "$ms ms" else null,
            ).joinToString(" · ")
            val ucapan = ruang.gelembung[p.id]
            LaunchedEffect(ucapan?.id) { if (ucapan != null) { delay(LAMA_UCAPAN_MS); ruang.gelembung.remove(p.id) } }
            if (ucapan != null && p.id !in ruang.bisu) Teks("“${ucapan.text}”", badan(13.sp, true), baris = 1)
            else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (kabar != null) LencanaKabar(kabar) else if (p.bot == null) BatangSinyal(ms)
                if (ket.isNotEmpty()) Teks(ket, badan(13.sp, true), warna = t.teksRedup, baris = 1)
            }
        }
        ruang.wajahTeman[p.id]?.takeIf { p.id !in ruang.bisu }?.let { MukaTeman(it, p.nickname, if (sempit) 30.dp else 38.dp) { onWajah(p.id, p.nickname) } }
        if (p.bot != null && ruang.isHost) {
            TombolIkon(Ikon.SILANG, stringResource(R.string.keluarkan_bot), { ruang.buangBot(p.id) }, ukuran = 40.dp)
        } else if (p.isReady || p.id == room.hostId) {
            IkonPixel(Ikon.CENTANG, if (t.terang) Color(0xFF147A51) else Color(0xFF8CE99A), 20.dp)
        }
    }
}

/** Muka pixel yang dipasang seorang teman. Diketuk untuk melihatnya, atau melaporkannya. */
@Composable
private fun MukaTeman(muka: MukaPixel, nama: String, ukuran: Dp, onKetuk: () -> Unit) {
    val ket = stringResource(R.string.wajah_milik, nama)
    Box(Modifier.padding(end = 8.dp).clip(RoundedCornerShape(11.dp)).background(Color(0xFF1B0F42)).clickable(role = Role.Button, onClick = onKetuk).semantics { contentDescription = ket }.padding(3.dp)) {
        MukaDiam(muka, ukuran)
    }
}

private const val LAMA_UCAPAN_MS = 6_000L

private fun namaBot(tingkat: String): Int = when (tingkat) {
    "easy" -> R.string.bot_santai
    "hard" -> R.string.bot_sangar
    else -> R.string.bot_jago
}

@Composable
private fun <T> Pilihan(nama: String, isi: List<T>, dipilih: T, teks: (T) -> String, aktif: Boolean, onPilih: (T) -> Unit) {
    val t = LocalTema.current
    Column {
        Teks(nama, badan(14.sp, true), Modifier.padding(bottom = 6.dp), warna = t.teksRedup)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (x in isi) {
                val ya = x == dipilih
                Box(
                    Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(11.dp)).background(if (ya) t.aksen else t.permukaanTinggi)
                        .clickable(enabled = aktif && !ya, role = Role.RadioButton) { onPilih(x) }.semantics { selected = ya },
                    contentAlignment = Alignment.Center,
                ) { Teks(teks(x), judul(15.sp), warna = if (ya) t.aksenTeks else t.teks, baris = 1) }
            }
        }
    }
}

// ------------------------------------------------------------------ match

@Composable
private fun LayarMatch(ruang: RuangOnline, m: KeadaanMatch, onWajah: (String, String) -> Unit, onKeluar: () -> Unit) {
    val alat = LocalAlat.current
    val t = LocalTema.current
    PutarFrame(ruang::maju)
    LayarPenuh()
    LayarTetapNyala(ruang.hasil == null)
    val hud = m.hud
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TombolIkon(Ikon.SILANG, stringResource(R.string.keluar), onKeluar, ukuran = 42.dp)
                val detik = ceil(m.sisaMs / 1000).toInt().coerceAtLeast(0)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Teks(
                        if (m.suddenDeath) stringResource(R.string.sudden_death) else "%d:%02d".format(detik / 60, detik % 60),
                        judul(if (m.suddenDeath) 22.sp else 28.sp, FontWeight.Bold), warna = if (detik <= 15) Color(0xFFFF6B75) else t.teks,
                    )
                    if (ruang.tersendat) Teks(stringResource(R.string.sinyalmu_tersendat), badan(13.sp, true), warna = t.peringatan, baris = 1)
                    else Teks(stringResource(R.string.level_target, hud.level, m.target), badan(13.sp, true), warna = t.teksRedup)
                }
                val nyawa = hud.nyawa ?: 0
                // Kolam nyawa tim bisa sampai belasan; sederet hati sepanjang itu mendesak waktunya.
                if (nyawa <= 5) Nyawa(nyawa, 14.dp)
                else Row(verticalAlignment = Alignment.CenterVertically) { Nyawa(1, 14.dp, dari = 1); Teks("$nyawa", judul(18.sp), Modifier.padding(start = 5.dp)) }
            }
            PapanSkor(ruang, m, Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(vertical = 8.dp))
            // Baris emot hanya dipajang kalau papannya tidak perlu mengecil karenanya.
            BoxWithConstraints(Modifier.weight(1f).widthIn(max = 660.dp).fillMaxWidth()) {
                val lega = maxHeight - maxWidth > TINGGI_SELAIN_PAPAN + TINGGI_EMOT
                var emotBuka by remember { mutableStateOf(false) }
                Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    // Agak ke bawah: dekat dengan jempol, dan menyisakan tempat emot di atasnya.
                    verticalArrangement = Arrangement.spacedBy(14.dp, BiasAlignment.Vertical(if (lega) 0.55f else 0f)),
                ) {
                    Box {
                        KartuTarget(hud, alat.kulit, Modifier.fillMaxWidth(), besar = true)
                        PanggungEmot(ruang, m)
                    }
                    Box(Modifier.weight(1f, fill = false), contentAlignment = Alignment.Center) {
                        Papan(
                            ruang, ruang.efek, ruang.ubin, ruang.frame, alat.gudang.setelan.simbol,
                            if (hud.combo >= 5) Color(0xFFFFD23F) else t.kedua, stringResource(R.string.papan_keterangan), onSentuh = ruang::sentuh,
                        )
                        PesanTengah(ruang, m)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (lega || !emotBuka) {
                            BilahPixel(m.majuLevel, 20, t.kedua, Modifier.weight(1f), 12.dp, redupDiLatar(t))
                            hud.chaos?.let { Teks(stringResource(namaChaos(it)), judul(16.sp), Modifier.padding(start = 12.dp), warna = if (t.terang) Color(0xFFB3202B) else Color(0xFFFF8A94)) }
                        } else {
                            Box(Modifier.weight(1f))
                        }
                        if (!lega) {
                            if (!emotBuka) Box(Modifier.width(12.dp))
                            EmotTerlipat(ruang, emotBuka) { emotBuka = it }
                        }
                    }
                    if (lega) EmotDiBawah(ruang)
                }
            }
        }
        Lapisan(ruang.hasil != null, kakiTetap = true) { ruang.hasil?.let { KartuHasilMatch(ruang, it, onWajah) } }
    }
}

/** Kartu target, bilah level, dan jarak di antaranya. */
private val TINGGI_SELAIN_PAPAN = 162.dp

@Composable
private fun PesanTengah(ruang: RuangOnline, m: KeadaanMatch) {
    val pesan = when {
        ruang.hasil != null -> null
        ruang.sambungan != Sambungan.TERSAMBUNG -> stringResource(R.string.menyambung_lagi) to stringResource(R.string.kursi_ditahan)
        m.tereliminasi -> stringResource(R.string.tereliminasi) to stringResource(R.string.tereliminasi_isi)
        m.bekuMs > 0 -> "${ceil(m.bekuMs / 1000).toInt()}" to stringResource(R.string.beku_isi)
        else -> null
    } ?: return
    Column(
        Modifier.clip(RoundedCornerShape(24.dp)).background(Color(0xE6120930)).padding(horizontal = 26.dp, vertical = 18.dp).widthIn(max = 280.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Teks(pesan.first, judul(32.sp, FontWeight.Bold), warna = Color.White, rata = TextAlign.Center)
        Teks(pesan.second, badan(15.sp, true), warna = Color(0xFFD5CBF5), rata = TextAlign.Center)
    }
}

/** Papan skor langsung: bilah balapan menuju target, satu baris per pemain atau tim. */
@Composable
private fun PapanSkor(ruang: RuangOnline, m: KeadaanMatch, modifier: Modifier) {
    val t = LocalTema.current
    Kartu(modifier, PaddingValues(horizontal = 12.dp, vertical = 9.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            if (m.tim.isNotEmpty()) {
                for (x in m.tim) {
                    val biru = x.team == "a"
                    BarisBalap("", stringResource(if (biru) R.string.tim_biru else R.string.tim_merah), x.score, x.score / x.targetScore.coerceAtLeast(1).toFloat(), if (biru) BIRU else MERAH, true, x.eliminated)
                    DeretSinyal(ruang, m.papanSkor.filter { it.team == x.team })
                }
            } else {
                // Empat teratas, dan baris sendiri selalu ikut walau di bawah itu.
                val atas = m.papanSkor.take(4)
                val aku = m.papanSkor.find { it.playerId == ruang.saya }
                val tampil = if (aku == null || aku in atas) atas else atas.take(3) + aku
                for (p in tampil) {
                    BarisBalap(
                        avatar(p.avatar), p.nickname, p.score, p.score / m.target.coerceAtLeast(1).toFloat(),
                        if (p.playerId == ruang.saya) t.aksen else t.kedua, p.playerId == ruang.saya, p.kabar()?.redup == true,
                    ) { Sinyal(p, Modifier.width(62.dp), paksa = paksaan(ruang, p)) }
                }
                DeretSinyal(ruang, m.papanSkor - tampil.toSet())
            }
        }
    }
}

/** Papan skor yang kita pegang sudah basi saat sinyal kita sendiri yang tersendat. */
private fun paksaan(ruang: RuangOnline, p: BarisSkor): Kabar? =
    if (ruang.tersendat && p.playerId == ruang.saya && p.kabar()?.redup != true) Kabar.LAG else null

/**
 * Pemain yang tidak punya baris sendiri: karakter dan sinyalnya saja.
 *
 * Urutannya tetap, tidak ikut skor. Lencana yang bertukar tempat tiap kali ada
 * yang menyalip tidak bisa diikuti sambil mengetuk.
 */
@Composable
private fun DeretSinyal(ruang: RuangOnline, pemain: List<BarisSkor>) {
    if (pemain.isEmpty()) return
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        for (p in pemain.sortedBy { it.playerId }) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Teks(avatar(p.avatar), badan(14.sp), Modifier.padding(end = 4.dp).graphicsLayer { alpha = if (p.kabar()?.redup == true) 0.5f else 1f })
                Sinyal(p, ringkas = pemain.size > 3, sempit = pemain.size > 3, paksa = paksaan(ruang, p))
            }
        }
    }
}

@Composable
private fun BarisBalap(kiri: String, nama: String, skor: Int, maju: Float, warna: Color, tebal: Boolean, redup: Boolean, sinyal: @Composable () -> Unit = {}) {
    val t = LocalTema.current
    val m by animateFloatAsState(maju.coerceIn(0f, 1f), label = "balap")
    val tinta = if (redup) t.teksRedup.copy(alpha = 0.6f) else if (tebal) t.teks else t.teksRedup
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (kiri.isNotEmpty()) Teks(kiri, badan(15.sp), Modifier.width(26.dp))
        Teks(nama, badan(14.sp, true), Modifier.width(80.dp), warna = tinta, baris = 1)
        sinyal()
        BilahPixel(m, if (LocalConfiguration.current.screenWidthDp < 380) 8 else 16, if (redup) t.permukaanTinggi else warna, Modifier.weight(1f), 9.dp)
        Teks("$skor", judul(16.sp), Modifier.width(52.dp), warna = tinta, rata = TextAlign.End)
    }
}

@Composable
private fun KartuHasilMatch(ruang: RuangOnline, h: HasilMatch, onWajah: (String, String) -> Unit) {
    val t = LocalTema.current
    val menang = ruang.menangkah(h)
    KartuBerkaki(
        kaki = {
            if (ruang.room?.quickMatch == true) {
                Tombol(stringResource(R.string.cari_lagi), ruang::cariLagi, Modifier.fillMaxWidth(), ikon = Ikon.GLOBE, besar = true)
                TombolLembut(stringResource(R.string.selesai), ruang::keluarRoom, Modifier.fillMaxWidth())
            } else {
                Tombol(stringResource(R.string.kembali_lobby), ruang::kembaliKeLobby, Modifier.fillMaxWidth(), ikon = Ikon.ULANG, besar = true)
            }
        },
    ) {
        Piko(if (menang) Wajah.GIRANG else Wajah.SENYUM, 78.dp)
        Teks(stringResource(if (menang) R.string.kamu_menang else R.string.match_selesai), judul(30.sp, FontWeight.Bold), rata = TextAlign.Center)
        val detik = (h.durationMs / 1000).roundToInt()
        Teks(
            stringResource(
                when (h.reason) {
                    "targetScore" -> R.string.alasan_target
                    "elimination" -> R.string.alasan_eliminasi
                    "suddenDeath" -> R.string.alasan_sudden
                    else -> R.string.alasan_waktu
                },
                "%d:%02d".format(detik / 60, detik % 60),
            ),
            badan(15.sp, true), warna = t.teksRedup, rata = TextAlign.Center,
        )
        for (p in h.ranking) {
            val aku = p.playerId == ruang.saya
            // Emotnya menjulur keluar kartunya, jadi baris yang sedang beremot digambar paling atas.
            Kartu(Modifier.zIndex(if (ruang.emot[p.playerId] != null) 1f else 0f).fillMaxWidth().padding(bottom = 3.dp), PaddingValues(horizontal = 13.dp, vertical = 9.dp), if (aku) t.aksen else t.permukaanTinggi) {
                val tinta = if (aku) t.aksenTeks else t.teks
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Teks("${p.rank}", judul(20.sp, FontWeight.Bold), Modifier.width(24.dp), warna = tinta)
                    Box(Modifier.zIndex(1f)) {
                        Teks(avatar(p.avatar), badan(22.sp))
                        ruang.emot[p.playerId]?.let { e -> key(e.nomor) { EmotHasil(e) { ruang.emotSelesai(p.playerId, e.nomor) } } }
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Teks(p.nickname, judul(17.sp), warna = tinta, baris = 1)
                        Teks(stringResource(R.string.akurasi_combo, (p.accuracy * 100).roundToInt(), p.bestCombo), badan(13.sp, true), warna = tinta.copy(alpha = 0.8f))
                    }
                    ruang.wajahTeman[p.playerId]?.takeIf { p.playerId !in ruang.bisu }?.let { MukaTeman(it, p.nickname, 34.dp) { onWajah(p.playerId, p.nickname) } }
                    Teks("${p.score}", judul(22.sp, FontWeight.Bold), Modifier.padding(start = 8.dp), warna = tinta)
                }
            }
        }
        BarisEmot(ruang, Modifier.fillMaxWidth(), 62.dp)
        ruang.hasilRonde?.let { Teks("+${it.xpRonde + it.xpMisi} XP", judul(17.sp), warna = if (t.terang) Color(0xFF147A51) else Color(0xFF8CE99A)) }
    }
}
