package com.pixelmatrix.game.layar

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelmatrix.game.LocalAlat
import com.pixelmatrix.game.R
import com.pixelmatrix.game.emot.AmbilSelfie
import com.pixelmatrix.game.emot.Emot
import com.pixelmatrix.game.emot.EmotBerputar
import com.pixelmatrix.game.emot.Foto
import com.pixelmatrix.game.emot.LetakFoto
import com.pixelmatrix.game.emot.MukaDiam
import com.pixelmatrix.game.emot.MukaPixel
import com.pixelmatrix.game.emot.PilihanEmot
import com.pixelmatrix.game.emot.SuaraMuka
import com.pixelmatrix.game.gambar.Ikon
import com.pixelmatrix.game.gambar.Wajah
import com.pixelmatrix.game.komponen.Halaman
import com.pixelmatrix.game.komponen.IkonPixel
import com.pixelmatrix.game.komponen.JudulBagian
import com.pixelmatrix.game.komponen.Kartu
import com.pixelmatrix.game.komponen.Piko
import com.pixelmatrix.game.komponen.Tekan
import com.pixelmatrix.game.komponen.Teks
import com.pixelmatrix.game.komponen.Tombol
import com.pixelmatrix.game.komponen.TombolIkon
import com.pixelmatrix.game.komponen.TombolLembut
import com.pixelmatrix.game.suara.Efek
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.badan
import com.pixelmatrix.game.tema.judul
import com.pixelmatrix.game.tema.peringatan
import com.pixelmatrix.game.toko.Produk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Membuat Emot Wajah: aturan dulu, pilih foto, paskan, dengar suaranya, pakai.
 *
 * Fotonya hanya hidup di layar ini. Yang tersisa sesudah ditutup cuma muka
 * pixelnya.
 */
@Composable
fun LayarWajah(onKembali: () -> Unit) {
    val alat = LocalAlat.current
    val konteks = LocalContext.current
    val lingkup = rememberCoroutineScope()
    var foto by remember { mutableStateOf<Bitmap?>(null) }
    var membaca by remember { mutableStateOf(false) }
    var gagal by remember { mutableStateOf<Int?>(null) }

    fun muat(ambil: () -> Bitmap?) {
        membaca = true
        gagal = null
        lingkup.launch {
            foto = withContext(Dispatchers.IO) { ambil() }
            if (foto == null) gagal = R.string.foto_gagal
            membaca = false
        }
    }
    val galeri = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) muat { Foto.baca(konteks, uri) } }
    val kamera = rememberLauncherForActivityResult(AmbilSelfie()) { jadi -> if (jadi) muat { Foto.bacaSelfie(konteks) } else Foto.buangSelfie(konteks) }

    val f = foto
    BackHandler(f != null) { foto = null }
    Halaman(stringResource(R.string.emot_wajah), { if (f != null) foto = null else onKembali() }) {
        when {
            !alat.emot.punyaWajah -> { TombolBeli(Produk.EMOT_WAJAH, stringResource(R.string.beli)); BarisKabar(Produk.EMOT_WAJAH) }
            f != null -> Pengepas(f, { foto = null }) { m ->
                alat.emot.simpan(m)
                alat.emot.pasangWajah()
                alat.suara.main(Efek.EMAS)
                onKembali()
            }
            else -> {
                alat.emot.muka?.let { MukaSekarang(it) }
                PilihFoto(
                    membaca, gagal,
                    onGaleri = { galeri.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onKamera = { runCatching { kamera.launch(Foto.alamatSelfie(konteks)) }.onFailure { gagal = R.string.kamera_tidak_ada } },
                )
            }
        }
    }
}

/** Muka yang sudah jadi: suaranya bisa diganti tanpa mengulang fotonya. */
@Composable
private fun MukaSekarang(m: MukaPixel) {
    val alat = LocalAlat.current
    var yakin by remember { mutableStateOf(false) }
    Kartu(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            EmotBerputar(Emot.WAJAH.map { it to m }, 148.dp)
            PilihSuara(m.suara) { alat.emot.simpan(m.bersuara(it)) }
            if (!yakin) TombolLembut(stringResource(R.string.wajah_hapus), { yakin = true }, Modifier.fillMaxWidth(), Ikon.SILANG)
            else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TombolLembut(stringResource(R.string.batal), { yakin = false }, Modifier.weight(1f))
                Tombol(stringResource(R.string.hapus), { alat.emot.hapus() }, Modifier.weight(1f), Color(0xFFD6333F), Color.White)
            }
        }
    }
}

@Composable
private fun PilihFoto(membaca: Boolean, gagal: Int?, onGaleri: () -> Unit, onKamera: () -> Unit) {
    val t = LocalTema.current
    // Yang sudah punya muka pernah menyetujuinya, tapi tiap foto baru tetap ditanya lagi.
    var setuju by rememberSaveable { mutableStateOf(false) }
    Kartu(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Piko(Wajah.SENYUM, 52.dp)
                Teks(stringResource(R.string.foto_sebelum), judul(20.sp), Modifier.weight(1f).padding(start = 12.dp))
            }
            for (isi in listOf(R.string.foto_aturan_1, R.string.foto_aturan_2, R.string.foto_aturan_3, R.string.foto_aturan_4)) {
                Row {
                    Box(Modifier.padding(top = 7.dp, end = 11.dp).size(8.dp).clip(RoundedCornerShape(2.dp)).background(t.aksen))
                    Teks(stringResource(isi), badan(15.sp), Modifier.weight(1f))
                }
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role = Role.Checkbox) { setuju = !setuju }
                    .semantics { toggleableState = if (setuju) ToggleableState.On else ToggleableState.Off }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(if (setuju) t.aksen else t.permukaanTinggi), contentAlignment = Alignment.Center) {
                    if (setuju) IkonPixel(Ikon.CENTANG, t.aksenTeks, 17.dp)
                }
                Teks(stringResource(R.string.foto_setuju), badan(16.sp, true), Modifier.weight(1f).padding(start = 12.dp))
            }
        }
    }
    Tombol(stringResource(if (membaca) R.string.foto_membuka else R.string.foto_galeri), onGaleri, Modifier.fillMaxWidth(), besar = true, aktif = setuju && !membaca)
    TombolLembut(stringResource(R.string.foto_kamera), onKamera, Modifier.fillMaxWidth(), aktif = setuju && !membaca)
    gagal?.let { Teks(stringResource(it), badan(15.sp, true), Modifier.fillMaxWidth(), warna = t.peringatan, rata = TextAlign.Center) }
}

/** Memaskan foto ke garis bantu sambil melihat hasilnya. */
@Composable
internal fun Pengepas(foto: Bitmap, onFotoLain: () -> Unit, onPakai: (MukaPixel) -> Unit) {
    val alat = LocalAlat.current
    val t = LocalTema.current
    var letak by remember(foto) { mutableStateOf(LetakFoto.tebakan(foto)) }
    var ketemu by remember(foto) { mutableStateOf<Boolean?>(null) }
    var suara by rememberSaveable { mutableStateOf(alat.emot.muka?.suara ?: SuaraMuka.COWOK) }
    var lonjong by rememberSaveable { mutableStateOf(false) }
    // Kosong berarti dicari sendiri; terisi begitu pemainnya menggeser garis mulutnya.
    var mulut by remember(foto) { mutableStateOf<Int?>(null) }
    var muka by remember(foto) { mutableStateOf<MukaPixel?>(null) }
    var dicoba by remember { mutableStateOf<Pair<PilihanEmot, Int>?>(null) }
    var hitung by remember { mutableIntStateOf(0) }

    LaunchedEffect(foto) {
        val hasil = withContext(Dispatchers.Default) { Foto.cariMuka(foto) }
        if (hasil != null) letak = hasil
        ketemu = hasil != null
    }
    LaunchedEffect(foto, letak, lonjong, mulut, ketemu) {
        // Selama jarinya masih bergerak, hitungan yang lama dibatalkan.
        if (ketemu == null) return@LaunchedEffect
        delay(90)
        muka = withContext(Dispatchers.Default) { Foto.ubah(foto, letak, suara, lonjong, mulut) }
    }
    LaunchedEffect(suara) { muka = muka?.bersuara(suara); alat.suara.siapkanEmot(Emot.WAJAH.map { it to suara }) }

    val m = muka
    Kartu(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Teks(stringResource(if (ketemu == false) R.string.foto_pas_manual else R.string.foto_pas), badan(15.sp, true), rata = TextAlign.Center)
            val ket = stringResource(R.string.foto_kotak)
            Canvas(
                Modifier.widthIn(max = 320.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)).background(Color(0xFF9A9AA2)).semantics { contentDescription = ket }
                    .pointerInput(foto) {
                        detectTransformGestures { titik, geser, besar, putar ->
                            val s = size.width.toFloat()
                            letak = letak.digerakkan(titik.x / s, titik.y / s, geser.x / s, geser.y / s, besar, putar, foto)
                        }
                    },
            ) {
                drawIntoCanvas { it.nativeCanvas.drawBitmap(foto, letak.matriks(foto, size.width), Paint(Paint.FILTER_BITMAP_FLAG)) }
                garisBantu(mulut ?: m?.barisMulut ?: MukaPixel.BARIS_MULUT)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val kini = mulut ?: m?.barisMulut ?: MukaPixel.BARIS_MULUT
                Teks(stringResource(R.string.foto_mulut), badan(14.sp, true), warna = t.teksRedup)
                TombolIkon(Ikon.ATAS, stringResource(R.string.foto_mulut_naik), { mulut = (kini - 1).coerceAtLeast(MukaPixel.MULUT_TERATAS) }, ukuran = 42.dp)
                TombolIkon(Ikon.BAWAH, stringResource(R.string.foto_mulut_turun), { mulut = (kini + 1).coerceAtMost(MukaPixel.MULUT_TERBAWAH) }, ukuran = 42.dp)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(124.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF1B0F42)), contentAlignment = Alignment.Center) {
                    if (m != null) MukaDiam(m, 112.dp)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Teks(stringResource(R.string.foto_potongan), badan(14.sp, true), warna = t.teksRedup)
                    TombolPilih(stringResource(R.string.foto_ikut_rambut), !lonjong, Modifier.fillMaxWidth()) { lonjong = false }
                    TombolPilih(stringResource(R.string.foto_muka_saja), lonjong, Modifier.fillMaxWidth()) { lonjong = true }
                }
            }
        }
    }
    JudulBagian(stringResource(R.string.wajah_suara))
    PilihSuara(suara) { suara = it }
    if (m != null) {
        JudulBagian(stringResource(R.string.wajah_coba))
        Kisi(Emot.WAJAH.map { PilihanEmot(it, true) }, m, dicoba, emptyList(), { p -> dicoba = p to ++hitung; alat.suara.emot(p.emot, suara) }, kolom = 3) { dicoba = null }
    }
    Tombol(stringResource(R.string.wajah_pakai), { m?.let { onPakai(it.bersuara(suara)) } }, Modifier.fillMaxWidth(), ikon = Ikon.CENTANG, besar = true, aktif = m != null)
    TombolLembut(stringResource(R.string.foto_lain), onFotoLain, Modifier.fillMaxWidth(), Ikon.ULANG)
}

/** Lonjong muka, dua mata, dan mulut, persis di tempat yang dipakai pelukisnya. */
private fun DrawScope.garisBantu(mulut: Int) {
    val u = size.width / MukaPixel.SISI
    val putus = PathEffect.dashPathEffect(floatArrayOf(4.5f * u / 2, 3f * u / 2))
    for ((warna, tebal) in listOf(Color(0x99000000) to u * 0.95f, Color.White to u * 0.45f)) {
        val garis = Stroke(tebal, cap = StrokeCap.Round, pathEffect = putus)
        drawOval(warna, Offset(12.5f * u, 5f * u), Size(39f * u, 57f * u), style = garis)
        for (x in listOf(MukaPixel.MATA_KIRI, MukaPixel.MATA_KANAN)) drawOval(warna, Offset((x - 5.5f) * u, (MukaPixel.Y_MATA - 3.6f) * u), Size(11f * u, 7.2f * u), style = Stroke(tebal))
        drawArc(warna, 25f, 130f, false, Offset(24f * u, (mulut - 9f) * u), Size(16f * u, 10f * u), style = Stroke(tebal, cap = StrokeCap.Round))
    }
}

@Composable
private fun PilihSuara(dipilih: SuaraMuka, onPilih: (SuaraMuka) -> Unit) {
    val alat = LocalAlat.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for ((s, nama) in listOf(SuaraMuka.COWOK to R.string.suara_cowok, SuaraMuka.CEWEK to R.string.suara_cewek)) {
            TombolPilih(stringResource(nama), s == dipilih, Modifier.weight(1f)) { onPilih(s); alat.suara.emot(Emot.NGAKAK, s) }
        }
    }
}

@Composable
private fun TombolPilih(nama: String, dipilih: Boolean, modifier: Modifier, onPilih: () -> Unit) {
    val t = LocalTema.current
    Tekan(onPilih, modifier.semantics { selected = dipilih }, if (dipilih) t.aksen else t.permukaanTinggi, if (dipilih) t.aksen.redup() else t.bibir, 15.dp, 4.dp) {
        Teks(nama, judul(16.sp), Modifier.padding(horizontal = 8.dp, vertical = 10.dp), warna = if (dipilih) t.aksenTeks else t.teks, rata = TextAlign.Center, baris = 1)
    }
}

private fun Color.redup() = lerp(this, Color.Black, 0.36f)
