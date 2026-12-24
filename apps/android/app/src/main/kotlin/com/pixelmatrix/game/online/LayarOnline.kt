package com.pixelmatrix.game.online

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelmatrix.engine.Rules
import com.pixelmatrix.game.BuildConfig
import com.pixelmatrix.game.LocalAlat
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import kotlin.math.exp
import com.pixelmatrix.game.R
import com.pixelmatrix.game.gambar.Ikon
import com.pixelmatrix.game.gambar.Wajah
import com.pixelmatrix.game.komponen.BilahPixel
import com.pixelmatrix.game.komponen.Halaman
import com.pixelmatrix.game.komponen.IkonPixel
import com.pixelmatrix.game.komponen.JudulBagian
import com.pixelmatrix.game.komponen.Kartu
import com.pixelmatrix.game.komponen.Piko
import com.pixelmatrix.game.komponen.Teks
import com.pixelmatrix.game.komponen.Tombol
import com.pixelmatrix.game.komponen.TombolIkon
import com.pixelmatrix.game.komponen.TombolLembut
import com.pixelmatrix.game.layar.SITUS
import com.pixelmatrix.game.layar.TAUTAN_PLAY
import com.pixelmatrix.game.papan.Papan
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
import kotlin.math.ceil
import kotlin.math.roundToInt

private val BIRU = Color(0xFF4D9BE6)
private val MERAH = Color(0xFFE43B44)

@Composable
fun LayarOnline(onKeluar: () -> Unit, onMainLain: () -> Unit = onKeluar, ruangAwal: RuangOnline? = null) {
    val alat = LocalAlat.current
    val ruang = ruangAwal ?: remember {
        val h = Handler(Looper.getMainLooper())
        RuangOnline(alat, SoketIo(BuildConfig.SERVER, { h.post(it) }, { ms, f -> h.postDelayed(f, ms) }))
    }
    var yakinKeluar by remember { mutableStateOf(false) }
    DisposableEffect(ruang) {
        ruang.buka()
        onDispose { ruang.tutup() }
    }
    LifecycleResumeEffect(ruang) {
        ruang.dibukaLagi()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) { if (ruang.match == null) alat.suara.suasana(Suasana.MENU) }

    fun mundur() {
        when {
            ruang.hasil != null -> ruang.kembaliKeLobby()
            ruang.room != null -> yakinKeluar = true
            else -> onKeluar()
        }
    }
    BackHandler { if (yakinKeluar) yakinKeluar = false else mundur() }

    Box(Modifier.fillMaxSize()) {
        val room = ruang.room
        val match = ruang.match
        when {
            room != null && match != null -> LayarMatch(ruang, match) { yakinKeluar = true }
            room != null -> Lobby(ruang, room) { yakinKeluar = true }
            // Selama belum tersambung, tidak ada formulir sama sekali: mengisi
            // nama dan kode lalu tahu servernya belum siap itu mengesalkan.
            ruang.sambungan != Sambungan.TERSAMBUNG -> Gerbang(ruang, onKeluar, onMainLain)
            else -> PintuMasuk(ruang, onKeluar)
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
private fun PintuMasuk(ruang: RuangOnline, onKeluar: () -> Unit) {
    val alat = LocalAlat.current
    val t = LocalTema.current
    val s = alat.gudang.setelan
    var nama by rememberSaveable { mutableStateOf(s.nama) }
    var avatar by rememberSaveable { mutableStateOf(s.avatar) }
    var kode by rememberSaveable { mutableStateOf("") }
    val namaSah = Regex("^[\\p{L}\\p{N} _.-]+$").matches(nama.trim()) &&
        nama.trim().length in Rules.NICKNAME_MIN_LENGTH..Rules.NICKNAME_MAX_LENGTH && !NamaKasar.mengandung(nama)
    val bisa = namaSah && !ruang.sibuk && ruang.sambungan == Sambungan.TERSAMBUNG
    fun simpan() = alat.gudang.ubahSetelan { it.copy(nama = nama.trim(), avatar = avatar) }

    Halaman(stringResource(R.string.mode_online), onKeluar, Modifier.imePadding(), aksi = { LampuSambungan(ruang) }) {
        KabarSambungan(ruang)
        Kartu(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Isian(nama, { nama = it.take(Rules.NICKNAME_MAX_LENGTH) }, stringResource(R.string.nama_kamu), stringResource(R.string.nama_contoh))
                if (nama.isNotEmpty() && !namaSah) {
                    Teks(stringResource(if (NamaKasar.mengandung(nama)) R.string.nama_kasar else R.string.nama_aturan), badan(14.sp), warna = if (t.terang) Color(0xFFB3202B) else Color(0xFFFF9AA2))
                }
                for (baris in AVATAR.keys.chunked(8)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (id in baris) {
                        val pilih = id == avatar
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                                .background(if (pilih) t.aksen else t.permukaanTinggi)
                                .clickable(role = Role.RadioButton) { avatar = id }
                                .semantics { selected = pilih; contentDescription = id },
                            contentAlignment = Alignment.Center,
                        ) { Teks(avatar(id), badan(22.sp)) }
                    }
                }
            }
        }
        Tombol(stringResource(R.string.buat_room), { simpan(); ruang.buatRoom(nama.trim(), avatar) }, Modifier.fillMaxWidth(), ikon = Ikon.TAMBAH, besar = true, aktif = bisa)
        Kartu(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Isian(
                    kode, { baru -> kode = baru.uppercase().filter(Char::isLetterOrDigit).take(Rules.ROOM_CODE_LENGTH) },
                    stringResource(R.string.kode_room), "ABC234", kode = true,
                )
                Tombol(stringResource(R.string.gabung), { simpan(); ruang.gabung(kode, nama.trim(), avatar) }, Modifier.fillMaxWidth(), t.kedua, Color.White, aktif = bisa && kode.length == Rules.ROOM_CODE_LENGTH)
            }
        }
        JudulBagian(stringResource(R.string.lawan_bot))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for ((tingkat, teks) in listOf("easy" to R.string.bot_santai, "medium" to R.string.bot_jago, "hard" to R.string.bot_sangar)) {
                TombolLembut(stringResource(teks), { simpan(); ruang.lawanBot(nama.trim(), avatar, tingkat) }, Modifier.weight(1f), aktif = bisa, tepi = 6.dp)
            }
        }
        Teks(stringResource(R.string.online_privasi), badan(13.sp), warna = t.teksRedup)
    }
}

/** Saringan nama paling dasar. Nama terlihat pemain lain, jadi tidak boleh sembarangan. */
object NamaKasar {
    private val daftar = listOf(
        "anjing", "anjg", "ajg", "bangsat", "bgst", "babi", "kontol", "kntl", "memek", "mmk", "ngentot", "ngntt", "jancok", "jembut",
        "pepek", "goblok", "tolol", "lonte", "pelacur", "perek", "bajingan", "asu ",
        "fuck", "shit", "bitch", "cunt", "nigg", "faggot", "whore", "slut", "dick", "pussy", "rape", "nazi", "hitler",
    )

    fun mengandung(nama: String): Boolean {
        val rapat = (nama.lowercase() + " ").map { ANGKA[it] ?: it }.joinToString("")
        return daftar.any { it in rapat || it.trim() == rapat.trim() }
    }

    private val ANGKA = mapOf('0' to 'o', '1' to 'i', '3' to 'e', '4' to 'a', '5' to 's', '7' to 't')
}

@Composable
private fun Isian(nilai: String, onUbah: (String) -> Unit, label: String, contoh: String, kode: Boolean = false) {
    val t = LocalTema.current
    Column {
        Teks(label, badan(14.sp, true), Modifier.padding(bottom = 6.dp), warna = t.teksRedup)
        val gaya = judul(if (kode) 28.sp else 19.sp, warna = t.teks).copy(
            letterSpacing = if (kode) 7.sp else 0.sp, textAlign = if (kode) TextAlign.Center else TextAlign.Start,
        )
        BasicTextField(
            value = nilai, onValueChange = onUbah, singleLine = true, textStyle = gaya, cursorBrush = SolidColor(t.aksen),
            keyboardOptions = KeyboardOptions(
                capitalization = if (kode) KeyboardCapitalization.Characters else KeyboardCapitalization.Words,
                autoCorrectEnabled = false, imeAction = ImeAction.Done,
            ),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            decorationBox = { isi ->
                Box(
                    Modifier.clip(RoundedCornerShape(16.dp)).background(t.bibir).border(2.dp, t.permukaanTinggi, RoundedCornerShape(16.dp))
                        .heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                    contentAlignment = if (kode) Alignment.Center else Alignment.CenterStart,
                ) {
                    if (nilai.isEmpty()) Teks(contoh, gaya.copy(color = t.teksRedup.copy(alpha = 0.45f)), rata = gaya.textAlign)
                    isi()
                }
            },
        )
    }
}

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
private fun Lobby(ruang: RuangOnline, room: KeadaanRoom, onKeluar: () -> Unit) {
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
                    Modifier.semantics(mergeDescendants = true) { contentDescription = room.roomCode.toList().joinToString(" ") },
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (c in room.roomCode) {
                        Box(Modifier.width(43.dp).height(54.dp).clip(RoundedCornerShape(12.dp)).background(t.aksen), contentAlignment = Alignment.Center) {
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
                            for (p in room.players.filter { it.team == tim }) BarisPemain(ruang, room, p, sempit = true)
                            if (aku?.team != tim) TombolLembut(stringResource(R.string.pindah_sini), { ruang.pindahTim(tim) }, Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        } else {
            Kartu(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { for (p in room.players) BarisPemain(ruang, room, p) }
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
private fun BarisPemain(ruang: RuangOnline, room: KeadaanRoom, p: Pemain, sempit: Boolean = false) {
    val t = LocalTema.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Teks(avatar(p.avatar), badan(if (sempit) 20.sp else 27.sp))
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Teks(p.nickname, judul(if (sempit) 15.sp else 18.sp), baris = 1)
            val ket = when {
                p.bot != null -> stringResource(R.string.bot_angka, stringResource(namaBot(p.bot)))
                !p.connected -> stringResource(R.string.terputus)
                p.id == room.hostId -> stringResource(R.string.host) + (p.latencyMs?.let { " · ${it.roundToInt()} ms" } ?: "")
                else -> p.latencyMs?.let { "${it.roundToInt()} ms" }
            }
            if (ket != null) Teks(ket, badan(13.sp, true), warna = t.teksRedup)
        }
        if (p.bot != null && ruang.isHost) {
            TombolIkon(Ikon.SILANG, stringResource(R.string.keluarkan_bot), { ruang.buangBot(p.id) }, ukuran = 40.dp)
        } else if (p.isReady || p.id == room.hostId) {
            IkonPixel(Ikon.CENTANG, if (t.terang) Color(0xFF147A51) else Color(0xFF8CE99A), 20.dp)
        }
    }
}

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
private fun LayarMatch(ruang: RuangOnline, m: KeadaanMatch, onKeluar: () -> Unit) {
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
                    Teks(stringResource(R.string.level_target, hud.level, m.target), badan(13.sp, true), warna = t.teksRedup)
                }
                Nyawa(hud.nyawa ?: 0, 14.dp)
            }
            PapanSkor(ruang, m, Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(vertical = 8.dp))
            Column(
                Modifier.weight(1f).widthIn(max = 660.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            ) {
                KartuTarget(hud, alat.gudang.setelan.kulit, Modifier.fillMaxWidth(), besar = true)
                Box(Modifier.weight(1f, fill = false), contentAlignment = Alignment.Center) {
                    Papan(
                        ruang, ruang.efek, ruang.ubin, ruang.frame, alat.gudang.setelan.simbol,
                        if (hud.combo >= 5) Color(0xFFFFD23F) else t.kedua, stringResource(R.string.papan_keterangan), onSentuh = ruang::sentuh,
                    )
                    PesanTengah(ruang, m)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    BilahPixel(m.majuLevel, 20, t.kedua, Modifier.weight(1f), 12.dp, redupDiLatar(t))
                    hud.chaos?.let { Teks(stringResource(namaChaos(it)), judul(16.sp), Modifier.padding(start = 12.dp), warna = if (t.terang) Color(0xFFB3202B) else Color(0xFFFF8A94)) }
                }
            }
        }
        Lapisan(ruang.hasil != null) { ruang.hasil?.let { KartuHasilMatch(ruang, it) } }
    }
}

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
                }
            } else {
                // Empat teratas, dan baris sendiri selalu ikut walau di bawah itu.
                val atas = m.papanSkor.take(4)
                val aku = m.papanSkor.find { it.playerId == ruang.saya }
                val tampil = if (aku == null || aku in atas) atas else atas.take(3) + aku
                for (p in tampil) {
                    BarisBalap(avatar(p.avatar), p.nickname, p.score, p.score / m.target.coerceAtLeast(1).toFloat(), if (p.playerId == ruang.saya) t.aksen else t.kedua, p.playerId == ruang.saya, p.eliminated || !p.connected)
                }
            }
        }
    }
}

@Composable
private fun BarisBalap(kiri: String, nama: String, skor: Int, maju: Float, warna: Color, tebal: Boolean, redup: Boolean) {
    val t = LocalTema.current
    val m by animateFloatAsState(maju.coerceIn(0f, 1f), label = "balap")
    val tinta = if (redup) t.teksRedup.copy(alpha = 0.6f) else if (tebal) t.teks else t.teksRedup
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (kiri.isNotEmpty()) Teks(kiri, badan(15.sp), Modifier.width(26.dp))
        Teks(nama, badan(14.sp, true), Modifier.width(84.dp), warna = tinta, baris = 1)
        BilahPixel(m, 16, if (redup) t.permukaanTinggi else warna, Modifier.weight(1f), 9.dp)
        Teks("$skor", judul(16.sp), Modifier.width(52.dp), warna = tinta, rata = TextAlign.End)
    }
}

@Composable
private fun KartuHasilMatch(ruang: RuangOnline, h: HasilMatch) {
    val t = LocalTema.current
    val menang = ruang.menangkah(h)
    Kartu(Modifier.fillMaxWidth(), PaddingValues(20.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(11.dp)) {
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
                Kartu(Modifier.fillMaxWidth().padding(bottom = 3.dp), PaddingValues(horizontal = 13.dp, vertical = 9.dp), if (aku) t.aksen else t.permukaanTinggi) {
                    val tinta = if (aku) t.aksenTeks else t.teks
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Teks("${p.rank}", judul(20.sp, FontWeight.Bold), Modifier.width(24.dp), warna = tinta)
                        Teks(avatar(p.avatar), badan(22.sp))
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Teks(p.nickname, judul(17.sp), warna = tinta, baris = 1)
                            Teks(stringResource(R.string.akurasi_combo, (p.accuracy * 100).roundToInt(), p.bestCombo), badan(13.sp, true), warna = tinta.copy(alpha = 0.8f))
                        }
                        Teks("${p.score}", judul(22.sp, FontWeight.Bold), warna = tinta)
                    }
                }
            }
            ruang.hasilRonde?.let { Teks("+${it.xpRonde + it.xpMisi} XP", judul(17.sp), warna = if (t.terang) Color(0xFF147A51) else Color(0xFF8CE99A)) }
            Tombol(stringResource(R.string.kembali_lobby), ruang::kembaliKeLobby, Modifier.fillMaxWidth(), ikon = Ikon.ULANG, besar = true)
        }
    }
}
