package com.pixelmatrix.game.komponen

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelmatrix.game.LocalAlat
import com.pixelmatrix.game.R
import com.pixelmatrix.game.gambar.Ikon
import com.pixelmatrix.game.gambar.PelukisPiko
import com.pixelmatrix.game.gambar.PolaPixel
import com.pixelmatrix.game.gambar.Wajah
import com.pixelmatrix.game.suara.Efek
import com.pixelmatrix.game.suara.Getaran
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.judul
import kotlin.math.max

@Composable
fun Teks(
    isi: String,
    gaya: TextStyle,
    modifier: Modifier = Modifier,
    warna: Color = LocalTema.current.teks,
    rata: TextAlign = TextAlign.Start,
    baris: Int = Int.MAX_VALUE,
) {
    BasicText(
        text = isi,
        modifier = modifier,
        style = gaya.copy(color = if (gaya.color == Color.Unspecified) warna else gaya.color, textAlign = rata),
        maxLines = baris,
        overflow = if (baris == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
    )
}

@Composable
fun IkonPixel(pola: PolaPixel, warna: Color, ukuran: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(ukuran)) {
        val u = size.minDimension / max(pola.lebar, pola.tinggi)
        val x0 = (size.width - pola.lebar * u) / 2
        val y0 = (size.height - pola.tinggi * u) / 2
        val path = Path()
        var i = 0
        while (i < pola.kotak.size) {
            val x = x0 + pola.kotak[i] * u
            val y = y0 + pola.kotak[i + 1] * u
            path.addRect(Rect(x, y, x + u, y + u))
            i += 2
        }
        drawPath(path, warna)
    }
}

@Composable
fun Piko(wajah: Wajah, ukuran: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(ukuran)) {
        drawIntoCanvas { PelukisPiko.lukis(it.nativeCanvas, wajah, 0f, 0f, size.minDimension) }
    }
}

/**
 * Permukaan yang bisa ditekan: balok dengan bibir di bawahnya, yang
 * benar-benar turun saat jari menyentuh. Semua tombol dan kartu menu memakainya.
 */
@Composable
fun Tekan(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    warna: Color,
    bibir: Color = lerp(warna, Color.Black, 0.36f),
    sudut: Dp = 20.dp,
    tinggiBibir: Dp = 6.dp,
    aktif: Boolean = true,
    keterangan: String? = null,
    isi: @Composable BoxScope.() -> Unit,
) {
    val alat = LocalAlat.current
    val sumber = remember { MutableInteractionSource() }
    val ditekan by sumber.collectIsPressedAsState()
    val turun by animateFloatAsState(
        if (ditekan && aktif) 1f else 0f,
        spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessHigh),
        label = "tekan",
    )
    val muka = if (aktif) warna else lerp(warna, LocalTema.current.permukaan, 0.6f)
    val bawah = if (aktif) bibir else lerp(bibir, LocalTema.current.bibir, 0.5f)
    Box(
        modifier
            .drawBehind {
                val r = CornerRadius(sudut.toPx())
                val h = tinggiBibir.toPx()
                val y = h * turun * 0.8f
                drawRoundRect(bawah, Offset(0f, h), Size(size.width, size.height - h), r)
                drawRoundRect(muka, Offset(0f, y), Size(size.width, size.height - h), r)
                // Garis cahaya tipis di tepi atas.
                drawRoundRect(
                    lerp(muka, Color.White, if (muka.luminance() > 0.5f) 0.45f else 0.16f),
                    Offset(sudut.toPx() * 0.55f, y + 3.dp.toPx()),
                    Size(size.width - sudut.toPx() * 1.1f, 2.5.dp.toPx()),
                    CornerRadius(2.dp.toPx()),
                )
            }
            .clickable(
                interactionSource = sumber,
                indication = null,
                enabled = aktif,
                role = Role.Button,
            ) {
                alat.suara.main(Efek.KETUK)
                alat.getar.rasakan(Getaran.TIPIS)
                onClick()
            }
            .then(if (keterangan != null) Modifier.semantics { contentDescription = keterangan } else Modifier)
            .offset { IntOffset(0, (tinggiBibir.toPx() * turun * 0.8f).toInt()) }
            .padding(bottom = tinggiBibir),
        contentAlignment = Alignment.Center,
        content = isi,
    )
}

@Composable
fun Tombol(
    teks: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    warna: Color = LocalTema.current.aksen,
    warnaTeks: Color = LocalTema.current.aksenTeks,
    ikon: PolaPixel? = null,
    besar: Boolean = false,
    aktif: Boolean = true,
    tepi: Dp = 18.dp,
) {
    Tekan(onClick, modifier, warna, sudut = if (besar) 24.dp else 18.dp, aktif = aktif) {
        val tinta = if (aktif) warnaTeks else LocalTema.current.teksRedup
        Row(
            Modifier
                .defaultMinSize(minHeight = if (besar) 60.dp else 50.dp)
                .padding(horizontal = tepi, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (ikon != null) IkonPixel(ikon, tinta, if (besar) 24.dp else 18.dp)
            Teks(teks, judul(if (besar) 23.sp else 17.sp), warna = tinta, rata = TextAlign.Center)
        }
    }
}

/** Tombol sekunder: warnanya ikut permukaan tema. */
@Composable
fun TombolLembut(teks: String, onClick: () -> Unit, modifier: Modifier = Modifier, ikon: PolaPixel? = null, aktif: Boolean = true, tepi: Dp = 18.dp) {
    val t = LocalTema.current
    Tombol(teks, onClick, modifier, if (t.terang) t.permukaanTinggi else lerp(t.permukaanTinggi, Color.White, 0.08f), t.teks, ikon, aktif = aktif, tepi = tepi)
}

@Composable
fun TombolIkon(ikon: PolaPixel, keterangan: String, onClick: () -> Unit, modifier: Modifier = Modifier, ukuran: Dp = 48.dp, warna: Color = LocalTema.current.teks) {
    val t = LocalTema.current
    Tekan(
        onClick, modifier.size(ukuran, ukuran + 4.dp),
        if (t.terang) t.permukaanTinggi else lerp(t.permukaanTinggi, Color.White, 0.1f),
        t.bibir, 16.dp, 4.dp, keterangan = keterangan,
    ) { IkonPixel(ikon, warna, ukuran * 0.4f) }
}

@Composable
fun Kartu(modifier: Modifier = Modifier, isi: PaddingValues = PaddingValues(16.dp), warna: Color = LocalTema.current.permukaan, konten: @Composable ColumnScope.() -> Unit) {
    val t = LocalTema.current
    Column(
        modifier
            .drawBehind {
                val r = CornerRadius(22.dp.toPx())
                drawRoundRect(t.bibir, Offset(0f, 5.dp.toPx()), size, r)
                drawRoundRect(warna, Offset.Zero, size, r)
            }
            .padding(isi),
        content = konten,
    )
}

/** Bilah kemajuan dari pixel-pixel kecil, bukan garis mulus. */
@Composable
fun BilahPixel(bagian: Float, jumlah: Int, warna: Color, modifier: Modifier = Modifier, tinggi: Dp = 10.dp, mati: Color = LocalTema.current.bibir) {
    Canvas(modifier.height(tinggi)) {
        val celah = 2.dp.toPx()
        val w = (size.width - celah * (jumlah - 1)) / jumlah
        val r = CornerRadius(minOf(w, size.height) * 0.28f)
        for (i in 0 until jumlah) {
            val isi = (bagian * jumlah - i).coerceIn(0f, 1f)
            drawRoundRect(lerp(mati, warna, isi), Offset(i * (w + celah), 0f), Size(w, size.height), r)
        }
    }
}

/** Kerangka halaman biasa: judul, tombol kembali, isi yang bisa digulir. */
@Composable
fun Halaman(judulnya: String, onKembali: () -> Unit, modifier: Modifier = Modifier, aksi: @Composable () -> Unit = {}, isi: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.widthIn(max = 620.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TombolIkon(Ikon.KEMBALI, androidx.compose.ui.res.stringResource(R.string.kembali), onKembali)
            Teks(judulnya, judul(25.sp), Modifier.weight(1f).padding(start = 14.dp).semantics { heading() }, baris = 1)
            aksi()
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .widthIn(max = 620.dp)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            content = isi,
        )
    }
}

@Composable
fun JudulBagian(isi: String, modifier: Modifier = Modifier) {
    Teks(isi, judul(19.sp), modifier.semantics { heading() })
}

@Composable
fun Sela(lebar: Dp = 0.dp, tinggi: Dp = 0.dp) = Spacer(Modifier.width(lebar).height(tinggi))
