package com.pixelmatrix.game.layar

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.pixelmatrix.game.BuildConfig
import com.pixelmatrix.game.LocalAlat
import com.pixelmatrix.game.R
import com.pixelmatrix.game.Rute
import com.pixelmatrix.game.akun.KartuPemain
import com.pixelmatrix.game.gambar.Ikon
import com.pixelmatrix.game.gambar.Wajah
import com.pixelmatrix.game.komponen.Halaman
import com.pixelmatrix.game.komponen.JudulBagian
import com.pixelmatrix.game.komponen.Kartu
import com.pixelmatrix.game.komponen.Piko
import com.pixelmatrix.game.komponen.Teks
import com.pixelmatrix.game.komponen.Tombol
import com.pixelmatrix.game.komponen.TombolLembut
import com.pixelmatrix.game.pembuka.LogoHfdzDev
import com.pixelmatrix.game.solo.Lapisan
import com.pixelmatrix.game.solo.PengaturSuara
import com.pixelmatrix.game.suara.Getaran
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.badan
import com.pixelmatrix.game.tema.judul

const val SITUS = "https://game-casual-web.vercel.app"

fun Context.bukaTautan(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // Tidak ada peramban di perangkat ini; tidak ada yang bisa dibuka.
    }
}

@Composable
fun LayarPengaturan(onKembali: () -> Unit, onBuka: (Rute) -> Unit, onGantiBahasa: () -> Unit) {
    val alat = LocalAlat.current
    val konteks = LocalContext.current
    val s = alat.gudang.setelan
    var yakin by remember { mutableStateOf(false) }

    androidx.compose.foundation.layout.Box {
    Halaman(stringResource(R.string.pengaturan), onKembali) {
        JudulBagian(stringResource(R.string.suara_getar))
        Kartu(Modifier.fillMaxWidth()) {
            PengaturSuara()
            Sakelar(stringResource(R.string.getar), stringResource(R.string.getar_ket), s.getar) { v ->
                alat.gudang.ubahSetelan { it.copy(getar = v) }
                alat.terapkanSetelan()
                alat.getar.rasakan(Getaran.HADIAH)
            }
        }
        JudulBagian(stringResource(R.string.tampilan))
        Kartu(Modifier.fillMaxWidth()) {
            Sakelar(stringResource(R.string.simbol), stringResource(R.string.simbol_ket), s.simbol) { v -> alat.gudang.ubahSetelan { it.copy(simbol = v) } }
            Sakelar(stringResource(R.string.kurangi_gerak), stringResource(R.string.kurangi_gerak_ket), s.kurangiGerak) { v -> alat.gudang.ubahSetelan { it.copy(kurangiGerak = v) } }
        }
        JudulBagian(stringResource(R.string.mode_online))
        Kartu(Modifier.fillMaxWidth()) {
            Sakelar(stringResource(R.string.emot_lawan), stringResource(R.string.emot_lawan_ket), s.emotLawan) { v -> alat.gudang.ubahSetelan { it.copy(emotLawan = v) } }
        }
        JudulBagian(stringResource(R.string.bahasa))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val t = LocalTema.current
            for ((kode, nama) in listOf("" to stringResource(R.string.bahasa_hp), "id" to "Indonesia", "en" to "English")) {
                val pilih = s.bahasa == kode
                Tombol(
                    nama,
                    { if (!pilih) { alat.gudang.ubahSetelan { it.copy(bahasa = kode) }; onGantiBahasa() } },
                    Modifier.weight(1f),
                    if (pilih) t.aksen else t.permukaan, if (pilih) t.aksenTeks else t.teks,
                    tepi = 6.dp,
                )
            }
        }
        JudulBagian(stringResource(R.string.akun))
        val pemain = alat.akun.pemain
        if (pemain != null) KartuPemain(pemain) { onBuka(Rute.AKUN) }
        else TombolLembut(stringResource(R.string.akun_buat), { onBuka(Rute.AKUN) }, Modifier.fillMaxWidth(), Ikon.PIALA)
        JudulBagian(stringResource(R.string.lainnya))
        if (alat.toko.dipajang) TombolLembut(stringResource(R.string.dukung), { onBuka(Rute.DUKUNG) }, Modifier.fillMaxWidth(), Ikon.HATI)
        TombolLembut(stringResource(R.string.cara_main), { onBuka(Rute.CARA_MAIN) }, Modifier.fillMaxWidth(), Ikon.TANYA)
        val privasi = "$SITUS/${stringResource(R.string.kode_bahasa)}/privacy"
        TombolLembut(stringResource(R.string.kebijakan_privasi), { konteks.bukaTautan(privasi) }, Modifier.fillMaxWidth(), Ikon.GEMBOK)
        val layar = LocalActivity.current
        if (alat.iklan.adaPilihanPrivasi && !alat.toko.tanpaIklan && layar != null) {
            TombolLembut(stringResource(R.string.pilihan_iklan), { alat.iklan.bukaPilihanPrivasi(layar) }, Modifier.fillMaxWidth(), Ikon.GERIGI)
        }
        TombolLembut(stringResource(R.string.tentang), { onBuka(Rute.TENTANG) }, Modifier.fillMaxWidth(), Ikon.BINTANG)
        TombolLembut(stringResource(R.string.hapus_kemajuan), { yakin = true }, Modifier.fillMaxWidth(), Ikon.SILANG)
    }

    androidx.activity.compose.BackHandler(yakin) { yakin = false }
    Lapisan(yakin) {
        Kartu(Modifier.fillMaxWidth()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                Piko(Wajah.SEDIH, 72.dp)
                Teks(stringResource(R.string.hapus_tanya), judul(22.sp), rata = TextAlign.Center)
                Teks(stringResource(R.string.hapus_isi), badan(15.sp), warna = LocalTema.current.teksRedup, rata = TextAlign.Center)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TombolLembut(stringResource(R.string.batal), { yakin = false }, Modifier.weight(1f))
                    Tombol(stringResource(R.string.hapus), { alat.gudang.hapusKemajuan(); yakin = false }, Modifier.weight(1f), Color(0xFFD6333F), Color.White)
                }
            }
        }
    }
    }
}

@Composable
private fun Sakelar(nama: String, ket: String, nyala: Boolean, onUbah: (Boolean) -> Unit) {
    val t = LocalTema.current
    val geser by animateFloatAsState(if (nyala) 1f else 0f, label = "sakelar")
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(nyala, remember { MutableInteractionSource() }, null, role = Role.Switch, onValueChange = onUbah)
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 14.dp)) {
            Teks(nama, judul(17.sp))
            Teks(ket, badan(14.sp), warna = t.teksRedup)
        }
        Canvas(Modifier.size(58.dp, 34.dp)) {
            val r = CornerRadius(11.dp.toPx())
            drawRoundRect(lerp(t.bibir, t.aksen, geser), cornerRadius = r)
            val s = 24.dp.toPx()
            val o = 5.dp.toPx()
            drawRoundRect(lerp(t.teksRedup, if (t.terang) Color.White else t.aksenTeks, geser), Offset(o + (size.width - s - o * 2) * geser, o), Size(s, s), CornerRadius(7.dp.toPx()))
        }
    }
}

@Composable
fun LayarTentang(onKembali: () -> Unit) {
    val konteks = LocalContext.current
    val t = LocalTema.current
    Halaman(stringResource(R.string.tentang), onKembali) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Piko(Wajah.GIRANG, 104.dp)
            Teks("Pixel Matrix", judul(30.sp))
            Teks(stringResource(R.string.versi_angka, BuildConfig.VERSION_NAME), badan(15.sp), warna = t.teksRedup)
        }
        Kartu(Modifier.fillMaxWidth()) {
            LogoHfdzDev(t.teks, t.teksRedup, Modifier.width(132.dp).padding(bottom = 12.dp))
            Teks(stringResource(R.string.dibuat_oleh), judul(17.sp))
            Teks(stringResource(R.string.dibuat_oleh_isi), badan(15.sp), warna = t.teksRedup)
        }
        TombolLembut("hfdz.my.id", { konteks.bukaTautan("https://hfdz.my.id") }, Modifier.fillMaxWidth(), Ikon.GLOBE)
        TombolLembut(stringResource(R.string.kode_sumber), { konteks.bukaTautan("https://github.com/Hydraa57/Game-Casual") }, Modifier.fillMaxWidth(), Ikon.SALIN)
        TombolLembut(stringResource(R.string.lapor_masalah), { konteks.bukaTautan("https://github.com/Hydraa57/Game-Casual/issues") }, Modifier.fillMaxWidth(), Ikon.BENDERA)
        Kartu(Modifier.fillMaxWidth()) {
            Teks(stringResource(R.string.lisensi), judul(17.sp))
            Teks(stringResource(R.string.lisensi_isi), badan(14.sp), warna = t.teksRedup)
        }
    }
}
