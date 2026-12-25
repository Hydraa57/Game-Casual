package com.pixelmatrix.game.layar

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelmatrix.engine.PixelColor
import com.pixelmatrix.engine.PixelKind
import com.pixelmatrix.game.LocalAlat
import com.pixelmatrix.game.R
import com.pixelmatrix.game.gambar.Ikon
import com.pixelmatrix.game.gambar.Kulit
import com.pixelmatrix.game.gambar.PelukisPixel
import com.pixelmatrix.game.gambar.PolaPixel
import com.pixelmatrix.game.gambar.Wajah
import com.pixelmatrix.game.komponen.Halaman
import com.pixelmatrix.game.komponen.IkonPixel
import com.pixelmatrix.game.komponen.Kartu
import com.pixelmatrix.game.komponen.Piko
import com.pixelmatrix.game.komponen.Teks
import com.pixelmatrix.game.komponen.Tombol
import com.pixelmatrix.game.komponen.TombolLembut
import com.pixelmatrix.game.solo.Lapisan
import com.pixelmatrix.game.solo.UbinContoh
import com.pixelmatrix.game.suara.Efek
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.badan
import com.pixelmatrix.game.tema.judul
import com.pixelmatrix.game.toko.Kabar
import com.pixelmatrix.game.toko.Produk
import com.pixelmatrix.game.toko.StatusToko
import com.pixelmatrix.game.toko.TokoUji

@Composable
fun LayarDukung(onKembali: () -> Unit) {
    val alat = LocalAlat.current
    val toko = alat.toko
    val t = LocalTema.current
    val sudah = toko.tanpaIklan
    LaunchedEffect(Unit) { toko.segarkan() }
    DisposableEffect(Unit) { toko.tutupKabar(); onDispose { toko.tutupKabar() } }

    Halaman(stringResource(R.string.dukung), onKembali) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Piko(if (sudah) Wajah.GIRANG else Wajah.SENYUM, 96.dp)
            Teks(stringResource(if (sudah) R.string.dukung_makasih else R.string.dukung_ajakan), judul(24.sp), rata = TextAlign.Center)
            Teks(stringResource(if (sudah) R.string.dukung_makasih_isi else R.string.dukung_isi), badan(15.sp), Modifier.widthIn(max = 420.dp), warna = t.teksRedup, rata = TextAlign.Center)
        }
        Kartu(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Manfaat(Ikon.SILANG, stringResource(R.string.manfaat_iklan), stringResource(R.string.manfaat_iklan_isi))
                Manfaat(Ikon.BINTANG, stringResource(R.string.manfaat_skin), stringResource(R.string.manfaat_skin_isi))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    for (w in PixelColor.ALL) UbinContoh(w, 42.dp, kulit = Kulit.SULTAN)
                }
            }
        }
        if (!sudah) TombolBeli(Produk.DUKUNG, stringResource(R.string.dukung_tombol))
        else if (alat.kulit != Kulit.SULTAN) {
            Tombol(stringResource(R.string.pakai_sultan), {
                alat.gudang.ubahSetelan { it.copy(kulit = Kulit.SULTAN) }
                alat.suara.main(Efek.EMAS)
            }, Modifier.fillMaxWidth(), ikon = Ikon.PALET, besar = true)
        }
        BarisKabar()
        TombolLembut(stringResource(R.string.pulihkan), toko::pulihkan, Modifier.fillMaxWidth(), Ikon.ULANG)
        if (toko is TokoUji) {
            Teks(stringResource(R.string.toko_uji), badan(14.sp, true), warna = t.teksRedup)
            TombolLembut(stringResource(R.string.toko_uji_kosongkan), toko::kosongkan, Modifier.fillMaxWidth(), Ikon.SILANG)
        }
    }
}

@Composable
private fun Manfaat(ikon: PolaPixel, nama: String, isi: String) {
    val t = LocalTema.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        IkonPixel(ikon, t.aksen, 26.dp)
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Teks(nama, judul(17.sp))
            Teks(isi, badan(14.sp), warna = t.teksRedup)
        }
    }
}

private var terakhirDibeli by mutableStateOf<Produk?>(null)

/** Tombol dengan harga dari Google. Tanpa harga, tidak ada yang bisa dibeli. */
@Composable
internal fun TombolBeli(p: Produk, ajakan: String) {
    val toko = LocalAlat.current.toko
    val layar = LocalActivity.current
    val harga = toko.harga[p]
    val t = LocalTema.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val menunggu = p in toko.tertunda
        Tombol(
            when {
                menunggu -> stringResource(R.string.beli_menunggu)
                harga != null -> "$ajakan · $harga"
                toko.status == StatusToko.MENYAMBUNG -> stringResource(R.string.toko_menyambung)
                else -> stringResource(R.string.toko_tutup)
            },
            { terakhirDibeli = p; if (layar != null) toko.beli(layar, p) },
            Modifier.fillMaxWidth(), ikon = Ikon.HATI.takeIf { p == Produk.DUKUNG }, besar = true,
            aktif = harga != null && !menunggu,
        )
        Teks(stringResource(if (harga == null && toko.status == StatusToko.TUTUP) R.string.toko_tutup_isi else R.string.beli_sekali), badan(13.sp), warna = t.teksRedup, rata = TextAlign.Center)
    }
}

/** Kabar pembayaran. Dengan [untuk], hanya kalau tombol barang itulah yang terakhir ditekan. */
@Composable
internal fun BarisKabar(untuk: Produk? = null) {
    val kabar = LocalAlat.current.toko.kabar ?: return
    if (untuk != null && terakhirDibeli != untuk) return
    val isi = when (kabar) {
        Kabar.TERBELI -> R.string.kabar_terbeli
        Kabar.TERTUNDA -> R.string.kabar_tertunda
        Kabar.GAGAL -> R.string.kabar_gagal
        Kabar.PULIH -> R.string.kabar_pulih
        Kabar.PULIH_KOSONG -> R.string.kabar_pulih_kosong
    }
    Teks(stringResource(isi), badan(15.sp, true), Modifier.fillMaxWidth(), rata = TextAlign.Center)
}

/** Melihat skin di papan sebelum membelinya. */
@Composable
fun PanelSkin(kulit: Kulit?, onTutup: () -> Unit, onDukung: () -> Unit) {
    val alat = LocalAlat.current
    val t = LocalTema.current
    // Diingat supaya isinya tidak hilang duluan saat panelnya memudar.
    var terakhir by remember { mutableStateOf(kulit) }
    if (kulit != null) terakhir = kulit
    LaunchedEffect(kulit) { if (kulit != null) { alat.toko.tutupKabar(); alat.toko.segarkan() } }
    BackHandler(kulit != null, onTutup)
    Lapisan(kulit != null) {
        val k = terakhir ?: return@Lapisan
        val produk = k.produk ?: return@Lapisan
        val milik = alat.toko.punya(produk)
        Kartu(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Teks(stringResource(namaKulit(k)), judul(26.sp))
                PapanContoh(k, Modifier.widthIn(max = 300.dp).fillMaxWidth(0.84f))
                Teks(stringResource(if (milik) R.string.kabar_terbeli else ketKulit(k)), badan(15.sp), warna = t.teksRedup, rata = TextAlign.Center)
                when {
                    milik -> Tombol(stringResource(R.string.paham), onTutup, Modifier.fillMaxWidth(), besar = true)
                    k == Kulit.SULTAN -> Tombol(stringResource(R.string.lihat_dukung), onDukung, Modifier.fillMaxWidth(), ikon = Ikon.HATI, besar = true)
                    else -> TombolBeli(produk, stringResource(R.string.beli))
                }
                if (!milik) {
                    BarisKabar()
                    TombolLembut(stringResource(R.string.nanti), onTutup, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

private fun ketKulit(k: Kulit): Int = when (k) {
    Kulit.DONAT -> R.string.kulit_donat_ket
    Kulit.BATIK -> R.string.kulit_batik_ket
    Kulit.PLANET -> R.string.kulit_planet_ket
    else -> R.string.kulit_sultan_ket
}

/** Papan kecil yang diam, berisi semua warna plus emas dan bom. */
@Composable
private fun PapanContoh(kulit: Kulit, modifier: Modifier) {
    val t = LocalTema.current
    val simbol = LocalAlat.current.gudang.setelan.simbol
    Canvas(modifier.aspectRatio(1f)) {
        val n = 4
        val r = size.width * 0.09f
        drawRoundRect(t.bingkai, cornerRadius = CornerRadius(r))
        val b = size.width * 0.05f
        drawRoundRect(t.papan, Offset(b * 0.7f, b * 0.7f), Size(size.width - b * 1.4f, size.height - b * 1.4f), CornerRadius(r * 0.7f))
        val sel = (size.width - b * 2) / n
        for (i in 0 until n * n) {
            val x = b + (i % n) * sel
            val y = b + (i / n) * sel
            val c = sel * 0.05f
            drawRoundRect(t.selPapan, Offset(x + c, y + c), Size(sel - c * 2, sel - c * 2), CornerRadius(sel * 0.2f))
            val (warna, jenis) = ISI_CONTOH[i] ?: continue
            val o = sel * 0.08f
            drawIntoCanvas { PelukisPixel.lukis(it.nativeCanvas, kulit, warna, jenis, x + o, y + o, sel - o * 2, simbol) }
        }
    }
}

private val ISI_CONTOH: Map<Int, Pair<PixelColor, PixelKind>> = mapOf(
    0 to (PixelColor.RED to PixelKind.NORMAL),
    2 to (PixelColor.BLUE to PixelKind.NORMAL),
    3 to (PixelColor.YELLOW to PixelKind.NORMAL),
    5 to (PixelColor.GREEN to PixelKind.NORMAL),
    6 to (PixelColor.RED to PixelKind.BOMB),
    8 to (PixelColor.ORANGE to PixelKind.NORMAL),
    11 to (PixelColor.PURPLE to PixelKind.NORMAL),
    13 to (PixelColor.YELLOW to PixelKind.GOLD),
    14 to (PixelColor.BLUE to PixelKind.NORMAL),
)
