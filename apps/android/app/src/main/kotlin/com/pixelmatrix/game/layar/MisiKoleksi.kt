package com.pixelmatrix.game.layar

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelmatrix.engine.PixelColor
import com.pixelmatrix.game.LocalAlat
import com.pixelmatrix.game.R
import com.pixelmatrix.game.data.Misi
import com.pixelmatrix.game.data.Pangkat
import com.pixelmatrix.game.data.Pencapaian
import com.pixelmatrix.game.data.Pencatat
import com.pixelmatrix.game.data.hariIni
import com.pixelmatrix.game.gambar.Ikon
import com.pixelmatrix.game.gambar.Kulit
import com.pixelmatrix.game.gambar.argb
import com.pixelmatrix.game.komponen.BilahPixel
import com.pixelmatrix.game.komponen.Halaman
import com.pixelmatrix.game.komponen.IkonPixel
import com.pixelmatrix.game.komponen.JudulBagian
import com.pixelmatrix.game.komponen.Kartu
import com.pixelmatrix.game.komponen.Tekan
import com.pixelmatrix.game.komponen.Teks
import com.pixelmatrix.game.solo.UbinContoh
import com.pixelmatrix.game.suara.Efek
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.Tema
import com.pixelmatrix.game.tema.badan
import com.pixelmatrix.game.tema.judul

@Composable
fun LayarMisi(onKembali: () -> Unit) {
    val p = LocalAlat.current.gudang.progres
    val t = LocalTema.current
    val hari = hariIni()
    val kemajuan = Pencatat.kemajuanMisi(p, hari)
    Halaman(stringResource(R.string.misi), onKembali) {
        JudulBagian(stringResource(R.string.misi_hari_ini))
        Misi.untukHari(hari).forEachIndexed { i, m ->
            BarisKemajuan(m.ikon, stringResource(m.teks, m.target), "+${m.xp} XP", kemajuan[i], m.target)
        }
        Teks(stringResource(R.string.misi_ganti), badan(14.sp), warna = t.teksRedup)
        JudulBagian(stringResource(R.string.pencapaian_angka, p.pencapaian.size, Pencapaian.SEMUA.size))
        for (c in Pencapaian.SEMUA) {
            BarisKemajuan(c.ikon, stringResource(c.nama), null, c.nilai(p).coerceAtMost(c.target), c.target, stringResource(c.syarat, c.target))
        }
    }
}

@Composable
private fun BarisKemajuan(ikon: com.pixelmatrix.game.gambar.PolaPixel, nama: String, hadiah: String?, nilai: Int, target: Int, ket: String? = null) {
    val t = LocalTema.current
    val beres = nilai >= target
    val hijau = if (t.terang) Color(0xFF147A51) else Color(0xFF8CE99A)
    Kartu(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IkonPixel(if (beres) Ikon.CENTANG else ikon, if (beres) hijau else t.teks, 28.dp)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Teks(nama, judul(17.sp), Modifier.weight(1f))
                    if (hadiah != null) Teks(hadiah, judul(14.sp), Modifier.padding(start = 8.dp), warna = hijau)
                }
                if (ket != null) Teks(ket, badan(14.sp), warna = t.teksRedup)
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BilahPixel(nilai / target.toFloat(), 14, if (beres) Color(0xFF63C74D) else t.aksen, Modifier.weight(1f), 10.dp)
                    Teks("${nilai.coerceAtMost(target)}/$target", badan(13.sp, true), Modifier.padding(start = 10.dp), warna = t.teksRedup)
                }
            }
        }
    }
}

enum class TabKoleksi(@StringRes val nama: Int) { BENTUK(R.string.bentuk), EMOT(R.string.emot), TEMA(R.string.tema) }

@Composable
fun LayarKoleksi(onDukung: () -> Unit = {}, onWajah: () -> Unit = {}, tabAwal: TabKoleksi = TabKoleksi.BENTUK, onKembali: () -> Unit) {
    val alat = LocalAlat.current
    val p = alat.gudang.progres
    val t = LocalTema.current
    val pangkat = p.pangkat
    var dilihat by remember { mutableStateOf<Kulit?>(null) }
    var tab by rememberSaveable { mutableStateOf(tabAwal) }
    fun pakai(k: Kulit) {
        alat.gudang.ubahSetelan { it.copy(kulit = k) }
        alat.suara.main(Efek.EMAS)
    }
    Box {
        Halaman(stringResource(R.string.koleksi), onKembali) {
            BarisTab(TabKoleksi.entries.map { it to stringResource(it.nama) }, tab) { tab = it }
            if (tab != TabKoleksi.EMOT) Teks(stringResource(R.string.koleksi_ket, pangkat), badan(15.sp), warna = t.teksRedup)
            when (tab) {
                TabKoleksi.BENTUK -> {
                    for (k in Kulit.GRATIS) {
                        val syarat = Pangkat.syarat(k)
                        val terbuka = pangkat >= syarat
                        BarisPilihan(alat.kulit == k, terbuka, stringResource(namaKulit(k)), stringResource(R.string.pangkat_angka, syarat), { pakai(k) }) { ContohKulit(k) }
                    }
                    if (alat.toko.dipajang) {
                        JudulBagian(stringResource(R.string.skin_spesial))
                        Teks(stringResource(R.string.skin_spesial_ket), badan(15.sp), warna = t.teksRedup)
                        for (k in Kulit.SPESIAL) {
                            val milik = alat.toko.punya(k.produk)
                            val label = if (k == Kulit.SULTAN) stringResource(R.string.hadiah_dukung) else alat.toko.harga[k.produk]
                            BarisPilihan(alat.kulit == k, milik, stringResource(namaKulit(k)), label, { if (milik) pakai(k) else dilihat = k }, bisaDiketuk = true) { ContohKulit(k) }
                        }
                    }
                }
                TabKoleksi.EMOT -> BagianEmot(onWajah)
                TabKoleksi.TEMA -> for (x in Tema.entries) {
                    val syarat = Pangkat.syarat(x)
                    BarisPilihan(p.setelan.tema == x, pangkat >= syarat, stringResource(x.nama), stringResource(R.string.pangkat_angka, syarat), {
                        alat.gudang.ubahSetelan { it.copy(tema = x) }
                        alat.suara.main(Efek.EMAS)
                    }) { ContohTema(x, Modifier.fillMaxWidth(0.62f)) }
                }
            }
        }
        PanelSkin(dilihat, { dilihat = null }, { dilihat = null; onDukung() })
    }
}

@Composable
private fun ContohKulit(k: Kulit) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for (w in listOf(PixelColor.RED, PixelColor.BLUE, PixelColor.YELLOW, PixelColor.GREEN)) UbinContoh(w, 36.dp, kulit = k)
    }
}

/** [label] tampil di bawah gembok: pangkat yang dibutuhkan, atau harganya. */
@Composable
private fun BarisPilihan(dipakai: Boolean, terbuka: Boolean, nama: String, label: String?, onPilih: () -> Unit, bisaDiketuk: Boolean = terbuka, contoh: @Composable () -> Unit) {
    val t = LocalTema.current
    Tekan(
        onPilih,
        Modifier.fillMaxWidth().semantics { selected = dipakai },
        if (dipakai) t.permukaanTinggi else t.permukaan,
        t.bibir, 22.dp, 5.dp, aktif = bisaDiketuk,
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Teks(nama, judul(18.sp), Modifier.padding(bottom = 9.dp), warna = if (bisaDiketuk) t.teks else t.teksRedup)
                contoh()
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IkonPixel(if (!terbuka) Ikon.GEMBOK else Ikon.CENTANG, if (dipakai) t.aksen else if (terbuka) t.permukaanTinggi else t.teksRedup, 24.dp)
                if (!terbuka && label != null) Teks(label, badan(13.sp, true), Modifier.widthIn(max = 92.dp).padding(top = 5.dp), warna = if (bisaDiketuk) t.teks else t.teksRedup, rata = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun ContohTema(x: Tema, modifier: Modifier) {
    Canvas(modifier.height(40.dp)) {
        val r = CornerRadius(11.dp.toPx())
        drawRoundRect(Brush.verticalGradient(listOf(x.latarAtas, x.latarBawah)), cornerRadius = r)
        val s = 24.dp.toPx()
        val y = (size.height - s) / 2
        var i = 0
        var posisi = y
        while (posisi + s < size.width) {
            val c = if (i % 2 == 0) x.selPapan else Color(PixelColor.ALL[(i / 2) % 6].argb)
            drawRoundRect(c, Offset(posisi, y), Size(s, s), CornerRadius(6.dp.toPx()))
            posisi += s + 4.dp.toPx()
            i++
        }
    }
}
