package com.pixelmatrix.game.akun

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelmatrix.game.LocalAlat
import com.pixelmatrix.game.R
import com.pixelmatrix.game.gambar.Ikon
import com.pixelmatrix.game.gambar.Wajah
import com.pixelmatrix.game.komponen.Halaman
import com.pixelmatrix.game.komponen.IkonPixel
import com.pixelmatrix.game.komponen.Isian
import com.pixelmatrix.game.komponen.JenisIsian
import com.pixelmatrix.game.komponen.JudulBagian
import com.pixelmatrix.game.komponen.Kartu
import com.pixelmatrix.game.komponen.Piko
import com.pixelmatrix.game.komponen.PilihAvatar
import com.pixelmatrix.game.komponen.Tab
import com.pixelmatrix.game.komponen.Tekan
import com.pixelmatrix.game.komponen.Teks
import com.pixelmatrix.game.komponen.Tombol
import com.pixelmatrix.game.komponen.TombolLembut
import com.pixelmatrix.game.online.NamaKasar
import com.pixelmatrix.game.online.avatar
import com.pixelmatrix.game.solo.Lapisan
import com.pixelmatrix.game.suara.Efek
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.badan
import com.pixelmatrix.game.tema.judul
import com.pixelmatrix.game.tema.peringatan

private const val NAMA_MIN = 3
private const val NAMA_MAKS = 12
private const val SANDI_MIN = 6
private const val SANDI_MAKS = 72
private val HURUF_NAMA = Regex("^[A-Za-z0-9_]+$")

private fun rapikanNama(nama: String) = nama.replace(' ', '_').filter { it.isLetterOrDigit() || it == '_' }.take(NAMA_MAKS)

/** Kesalahan yang bisa diketahui tanpa bertanya ke server; `null` kalau tidak ada. */
private fun galatNama(nama: String): String? = when {
    nama.length < NAMA_MIN || nama.length > NAMA_MAKS -> "nameLength"
    !HURUF_NAMA.matches(nama) -> "nameChars"
    NamaKasar.mengandung(nama) -> "nameNotAllowed"
    else -> null
}

private fun pesan(kode: String): Int = when (kode) {
    "nameLength" -> R.string.akun_galat_panjang
    "nameChars" -> R.string.akun_galat_huruf
    "nameNotAllowed" -> R.string.nama_kasar
    "nameTaken" -> R.string.akun_galat_dipakai
    "passwordLength" -> R.string.akun_galat_sandi
    "invalidCredentials" -> R.string.akun_galat_cocok
    "tooMany" -> R.string.akun_galat_sering
    "signedOut" -> R.string.akun_galat_keluar
    OFFLINE -> R.string.akun_galat_offline
    else -> R.string.galat_umum
}

@Composable
private fun PesanGalat(kode: String?) {
    if (kode != null) Teks(stringResource(pesan(kode)), badan(14.sp, true), Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, warna = LocalTema.current.peringatan)
}

/** Siapa yang sedang bermain; ketuk untuk mengaturnya. */
@Composable
fun KartuPemain(p: PemainAkun, onKetuk: () -> Unit) {
    val t = LocalTema.current
    Tekan(onKetuk, Modifier.fillMaxWidth(), t.permukaan, t.bibir, 22.dp, 5.dp) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Teks(avatar(p.avatar), badan(32.sp))
            Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
                Teks(p.name, judul(21.sp), baris = 1)
                Teks(stringResource(R.string.akun_kamu), badan(13.sp, true), warna = t.teksRedup)
            }
            IkonPixel(Ikon.GERIGI, t.teksRedup, 20.dp)
        }
    }
}

@Composable
fun LayarAkun(onKembali: () -> Unit, onSelesai: () -> Unit = {}) {
    val pemain = LocalAlat.current.akun.pemain
    if (pemain == null) Masuk(onKembali, onSelesai) else Profil(pemain, onKembali)
}

@Composable
private fun Masuk(onKembali: () -> Unit, onSelesai: () -> Unit) {
    val alat = LocalAlat.current
    val t = LocalTema.current
    var punya by rememberSaveable { mutableStateOf(false) }
    var nama by rememberSaveable { mutableStateOf(rapikanNama(alat.gudang.setelan.nama)) }
    var avatar by rememberSaveable { mutableStateOf(alat.gudang.setelan.avatar) }
    var sandi by remember { mutableStateOf("") }
    var galat by remember { mutableStateOf<String?>(null) }
    var sibuk by remember { mutableStateOf(false) }

    val balas: (Balasan<PemainAkun>) -> Unit = { b ->
        sibuk = false
        when (b) {
            is Balasan.Gagal -> galat = b.kode
            is Balasan.Sukses -> {
                alat.gudang.ubahSetelan { it.copy(nama = b.isi.name, avatar = b.isi.avatar) }
                alat.suara.main(Efek.BUKA)
                onSelesai()
            }
        }
    }
    fun kirim() {
        if (sibuk) return
        galat = if (punya) (if (nama.isEmpty() || sandi.isEmpty()) "invalidCredentials" else null) else galatNama(nama)
        if (galat != null) return
        sibuk = true
        if (punya) alat.akun.masuk(nama, sandi, balas) else alat.akun.daftar(nama, avatar, balas)
    }

    Halaman(stringResource(R.string.akun), onKembali, Modifier.imePadding()) {
        Tab(listOf(false to stringResource(R.string.akun_baru), true to stringResource(R.string.akun_punya)), punya) { punya = it; galat = null }
        Kartu(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Isian(nama, { nama = it.take(NAMA_MAKS); galat = null }, stringResource(R.string.akun_nama), stringResource(R.string.akun_nama_contoh), JenisIsian.NAMA_AKUN) { if (!punya) kirim() }
                if (punya) {
                    Isian(sandi, { sandi = it.take(SANDI_MAKS); galat = null }, stringResource(R.string.akun_sandi), "", JenisIsian.SANDI, ::kirim)
                } else {
                    PilihAvatar(avatar) { avatar = it }
                }
                PesanGalat(galat)
            }
        }
        Tombol(
            stringResource(if (sibuk) R.string.sebentar else if (punya) R.string.akun_masuk else R.string.akun_buat),
            ::kirim, Modifier.fillMaxWidth(), ikon = if (sibuk) null else Ikon.CENTANG, besar = true, aktif = !sibuk,
        )
        Teks(stringResource(if (punya) R.string.akun_punya_ket else R.string.akun_baru_ket), badan(14.sp), warna = t.teksRedup)
    }
}

private enum class Tanya { KELUAR, HAPUS }

@Composable
private fun Profil(p: PemainAkun, onKembali: () -> Unit) {
    val alat = LocalAlat.current
    val t = LocalTema.current
    var nama by rememberSaveable(p.name) { mutableStateOf(p.name) }
    var avatarBaru by rememberSaveable(p.avatar) { mutableStateOf(p.avatar) }
    var sandi by remember { mutableStateOf("") }
    var galat by remember { mutableStateOf<String?>(null) }
    var galatSandi by remember { mutableStateOf<String?>(null) }
    var sandiJadi by remember { mutableStateOf(false) }
    var sibuk by remember { mutableStateOf(false) }
    var tanya by remember { mutableStateOf<Tanya?>(null) }
    var galatHapus by remember { mutableStateOf<String?>(null) }
    val berubah = nama != p.name || avatarBaru != p.avatar

    fun simpan() {
        galat = galatNama(nama)
        if (galat != null || !berubah || sibuk) return
        sibuk = true
        alat.akun.ubah(nama, avatarBaru) { b ->
            sibuk = false
            when (b) {
                is Balasan.Gagal -> galat = b.kode
                is Balasan.Sukses -> alat.gudang.ubahSetelan { it.copy(nama = b.isi.name, avatar = b.isi.avatar) }
            }
        }
    }
    fun simpanSandi() {
        galatSandi = if (sandi.length < SANDI_MIN) "passwordLength" else null
        if (galatSandi != null || sibuk) return
        sibuk = true
        alat.akun.pasangSandi(sandi) { b ->
            sibuk = false
            when (b) {
                is Balasan.Gagal -> galatSandi = b.kode
                is Balasan.Sukses -> { sandi = ""; sandiJadi = true; alat.suara.main(Efek.BUKA) }
            }
        }
    }

    Box {
        Halaman(stringResource(R.string.akun), onKembali, Modifier.imePadding()) {
            Kartu(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Isian(nama, { nama = it.take(NAMA_MAKS); galat = null }, stringResource(R.string.akun_nama), stringResource(R.string.akun_nama_contoh), JenisIsian.NAMA_AKUN, ::simpan)
                    PilihAvatar(avatarBaru) { avatarBaru = it }
                    PesanGalat(galat)
                    if (berubah) Tombol(stringResource(R.string.simpan), ::simpan, Modifier.fillMaxWidth(), ikon = Ikon.CENTANG, aktif = !sibuk)
                }
            }

            JudulBagian(stringResource(if (p.hasPassword) R.string.akun_ganti_sandi else R.string.akun_amankan))
            Kartu(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!p.hasPassword) Teks(stringResource(R.string.akun_amankan_isi), badan(15.sp), warna = t.teksRedup)
                    Isian(sandi, { sandi = it.take(SANDI_MAKS); galatSandi = null; sandiJadi = false }, stringResource(R.string.akun_sandi_baru), "", JenisIsian.SANDI_BARU, ::simpanSandi)
                    PesanGalat(galatSandi)
                    if (sandiJadi) Teks(stringResource(R.string.akun_sandi_jadi), badan(14.sp, true), warna = if (t.terang) Color(0xFF147A51) else Color(0xFF8CE99A))
                    TombolLembut(stringResource(R.string.akun_simpan_sandi), ::simpanSandi, Modifier.fillMaxWidth(), Ikon.GEMBOK, aktif = !sibuk && sandi.isNotEmpty())
                }
            }

            JudulBagian(stringResource(R.string.lainnya))
            TombolLembut(stringResource(R.string.akun_keluar), { tanya = Tanya.KELUAR }, Modifier.fillMaxWidth(), Ikon.KEMBALI)
            TombolLembut(stringResource(R.string.akun_hapus), { galatHapus = null; tanya = Tanya.HAPUS }, Modifier.fillMaxWidth(), Ikon.SILANG)
        }

        BackHandler(tanya != null) { tanya = null }
        Lapisan(tanya != null) {
            // Isinya diingat supaya tidak berubah selagi kartunya memudar.
            val x = remember { tanya ?: Tanya.KELUAR }
            Kartu(Modifier.fillMaxWidth(), PaddingValues(20.dp)) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Piko(Wajah.SEDIH, 72.dp)
                    Teks(stringResource(if (x == Tanya.HAPUS) R.string.akun_hapus_tanya else R.string.akun_keluar_tanya), judul(23.sp), rata = TextAlign.Center)
                    Teks(
                        stringResource(
                            when {
                                x == Tanya.HAPUS -> R.string.akun_hapus_isi
                                p.hasPassword -> R.string.akun_keluar_isi
                                else -> R.string.akun_keluar_hangus
                            },
                        ),
                        badan(15.sp), warna = t.teksRedup, rata = TextAlign.Center,
                    )
                    PesanGalat(galatHapus)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TombolLembut(stringResource(R.string.batal), { tanya = null }, Modifier.weight(1f))
                        Tombol(
                            stringResource(if (x == Tanya.HAPUS) R.string.hapus else R.string.keluar),
                            {
                                if (x == Tanya.KELUAR) {
                                    tanya = null
                                    alat.akun.keluar()
                                } else {
                                    sibuk = true
                                    alat.akun.hapus { b -> sibuk = false; if (b is Balasan.Gagal) galatHapus = b.kode else tanya = null }
                                }
                            },
                            Modifier.weight(1f), Color(0xFFD6333F), Color.White, aktif = !sibuk,
                        )
                    }
                }
            }
        }
    }
}
