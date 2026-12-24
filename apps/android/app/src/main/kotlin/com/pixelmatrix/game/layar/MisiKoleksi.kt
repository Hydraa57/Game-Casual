package com.pixelmatrix.game.layar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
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

@Composable
fun LayarKoleksi(onKembali: () -> Unit) {
    val alat = LocalAlat.current
    val p = alat.gudang.progres
    val t = LocalTema.current
    val pangkat = p.pangkat
    Halaman(stringResource(R.string.koleksi), onKembali) {
        Teks(stringResource(R.string.koleksi_ket, pangkat), badan(15.sp), warna = t.teksRedup)
        JudulBagian(stringResource(R.string.bentuk_pixel))
        for (k in Kulit.entries) {
            val terbuka = pangkat >= Pangkat.syarat(k)
            val dipakai = p.setelan.kulit == k
            BarisPilihan(dipakai, terbuka, stringResource(namaKulit(k)), Pangkat.syarat(k), {
                alat.gudang.ubahSetelan { it.copy(kulit = k) }
                alat.suara.main(Efek.EMAS)
            }) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (w in listOf(PixelColor.RED, PixelColor.BLUE, PixelColor.YELLOW, PixelColor.GREEN)) UbinContoh(w, 36.dp, kulit = k)
                }
            }
        }
        JudulBagian(stringResource(R.string.tema))
        for (x in Tema.entries) {
            val terbuka = pangkat >= Pangkat.syarat(x)
            BarisPilihan(p.setelan.tema == x, terbuka, stringResource(x.nama), Pangkat.syarat(x), {
                alat.gudang.ubahSetelan { it.copy(tema = x) }
                alat.suara.main(Efek.EMAS)
            }) { ContohTema(x, Modifier.fillMaxWidth(0.62f)) }
        }
    }
}

@Composable
private fun BarisPilihan(dipakai: Boolean, terbuka: Boolean, nama: String, syarat: Int, onPilih: () -> Unit, contoh: @Composable () -> Unit) {
    val t = LocalTema.current
    Tekan(
        onPilih,
        Modifier.fillMaxWidth().semantics { selected = dipakai },
        if (dipakai) t.permukaanTinggi else t.permukaan,
        t.bibir, 22.dp, 5.dp, aktif = terbuka,
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Teks(nama, judul(18.sp), Modifier.padding(bottom = 9.dp), warna = if (terbuka) t.teks else t.teksRedup)
                contoh()
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IkonPixel(if (!terbuka) Ikon.GEMBOK else Ikon.CENTANG, if (dipakai) t.aksen else if (terbuka) t.permukaanTinggi else t.teksRedup, 24.dp)
                if (!terbuka) Teks(stringResource(R.string.pangkat_angka, syarat), badan(13.sp, true), Modifier.padding(top = 5.dp), warna = t.teksRedup)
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
