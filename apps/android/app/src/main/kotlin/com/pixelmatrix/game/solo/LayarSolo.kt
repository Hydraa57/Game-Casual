package com.pixelmatrix.game.solo

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ColumnScope
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.pixelmatrix.engine.BonusPhase
import com.pixelmatrix.engine.ChaosModifier
import com.pixelmatrix.engine.PixelColor
import com.pixelmatrix.engine.PixelKind
import com.pixelmatrix.engine.Rules
import com.pixelmatrix.game.LocalAlat
import com.pixelmatrix.game.R
import com.pixelmatrix.game.data.Mode
import com.pixelmatrix.game.gambar.Ikon
import com.pixelmatrix.game.gambar.Kulit
import com.pixelmatrix.game.gambar.PelukisPixel
import com.pixelmatrix.game.gambar.Wajah
import com.pixelmatrix.game.gambar.argb
import com.pixelmatrix.game.iklan.SlotIklan
import com.pixelmatrix.game.komponen.BilahPixel
import com.pixelmatrix.game.komponen.IkonPixel
import com.pixelmatrix.game.komponen.Kartu
import com.pixelmatrix.game.komponen.Piko
import com.pixelmatrix.game.komponen.Teks
import com.pixelmatrix.game.komponen.Tombol
import com.pixelmatrix.game.komponen.TombolIkon
import com.pixelmatrix.game.komponen.TombolLembut
import com.pixelmatrix.game.papan.Papan
import com.pixelmatrix.game.suara.Suasana
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.Tema
import com.pixelmatrix.game.tema.badan
import com.pixelmatrix.game.tema.judul

@Composable
fun LayarSolo(mode: Mode, onKeluar: () -> Unit, sesiAwal: SesiSolo? = null, onPeringkat: () -> Unit = {}) {
    val alat = LocalAlat.current
    val sesi = sesiAwal ?: remember(mode) { SesiSolo(mode, alat) }

    PutarFrame(sesi::maju)
    LayarPenuh()
    LayarTetapNyala(sesi.fase == Fase.MAIN || sesi.fase == Fase.HITUNG)
    LaunchedEffect(sesi) { alat.suara.suasana(Suasana.MAIN) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { sesi.jeda() }

    BackHandler {
        when (sesi.fase) {
            Fase.MAIN, Fase.HITUNG -> sesi.jeda()
            Fase.JEDA -> sesi.lanjutkan()
            Fase.PENJELASAN -> sesi.tutupPenjelasan()
            Fase.RUNTUH -> Unit
            Fase.HASIL -> onKeluar()
        }
    }

    Box(Modifier.fillMaxSize()) {
        Arena(sesi)
        Lapisan(sesi.fase == Fase.JEDA) { KartuJeda(sesi) }
        Lapisan(sesi.fase == Fase.PENJELASAN) { sesi.penjelasan?.let { KartuPenjelasan(it, sesi::tutupPenjelasan) } }
        Lapisan(sesi.fase == Fase.HASIL, bawah = { SlotIklan() }, kakiTetap = true) { sesi.hasil?.let { KartuHasil(it, sesi, onKeluar, onPeringkat) } }
    }
}

/** Jam permainan: satu panggilan per frame layar, 60 maupun 120 Hz. */
@Composable
fun PutarFrame(maju: (Float) -> Unit) {
    LaunchedEffect(maju) {
        var lalu = withFrameNanos { it }
        while (true) withFrameNanos {
            maju((it - lalu) / 1e6f)
            lalu = it
        }
    }
}

/** Warna kotak bilah yang belum terisi saat bilahnya langsung di atas latar halaman. */
fun redupDiLatar(t: Tema): Color = if (t.terang) t.bibir else t.bingkai.copy(alpha = 0.55f).compositeOver(t.latarBawah)

/** Berapa layar main yang sedang terpasang; saat berganti ronde, yang lama dan yang baru sempat hidup bersamaan. */
private val pemakaiLayarPenuh = java.util.WeakHashMap<android.app.Activity, Int>()

/** Sembunyikan bilah status dan navigasi selama bermain; geser dari tepi memunculkannya sebentar. */
@Composable
fun LayarPenuh() {
    val aktivitas = LocalActivity.current ?: return
    val tampilan = LocalView.current
    val pengatur = remember(aktivitas, tampilan) { WindowCompat.getInsetsController(aktivitas.window, tampilan) }
    val berfokus = LocalWindowInfo.current.isWindowFocused
    DisposableEffect(aktivitas) {
        pengatur.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        pemakaiLayarPenuh[aktivitas] = (pemakaiLayarPenuh[aktivitas] ?: 0) + 1
        onDispose {
            val sisa = (pemakaiLayarPenuh[aktivitas] ?: 1) - 1
            pemakaiLayarPenuh[aktivitas] = sisa
            // Layar lama yang baru dilepas tidak boleh memunculkan bilah di atas ronde yang sudah mulai.
            if (sisa == 0) pengatur.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    // Android sebelum 11 menghapus permintaan ini tiap kali jendela kehilangan fokus, jadi diminta lagi.
    LaunchedEffect(berfokus) { pengatur.hide(WindowInsetsCompat.Type.systemBars()) }
}

@Composable
fun LayarTetapNyala(ya: Boolean) {
    val jendela = LocalActivity.current?.window ?: return
    DisposableEffect(ya) {
        if (ya) jendela.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { jendela.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}

/**
 * Kartu di atas permainan. [kakiTetap]: isinya mengatur gulirannya sendiri lewat
 * [KartuBerkaki], supaya tombolnya selalu terlihat sepanjang apa pun isinya.
 */
@Composable
fun Lapisan(tampil: Boolean, bawah: @Composable () -> Unit = {}, kakiTetap: Boolean = false, isi: @Composable () -> Unit) {
    AnimatedVisibility(tampil, enter = fadeIn(tween(160)), exit = fadeOut(tween(110))) {
        Column(
            Modifier
                .fillMaxSize()
                .background(Color(0xB30A0520))
                // Menelan ketukan supaya tidak tembus ke papan di bawahnya.
                .clickable(remember { MutableInteractionSource() }, indication = null) {}
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .animateEnterExit(enter = scaleIn(tween(200), 0.9f))
                        .then(if (kakiTetap) Modifier else Modifier.verticalScroll(rememberScrollState()))
                        .widthIn(max = 440.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                ) { isi() }
            }
            bawah()
        }
    }
}

/** Kartu yang isinya bisa digulir sementara tombol di [kaki]-nya diam di tempat. */
@Composable
fun KartuBerkaki(kaki: @Composable ColumnScope.() -> Unit, isi: @Composable ColumnScope.() -> Unit) {
    val t = LocalTema.current
    val gulir = rememberScrollState()
    Kartu(Modifier.fillMaxWidth(), PaddingValues(horizontal = 20.dp)) {
        Column(
            Modifier
                .weight(1f, fill = false)
                // Tepi bawahnya memudar selama masih ada isi di baliknya.
                .drawWithContent {
                    drawContent()
                    val h = 30.dp.toPx()
                    if (gulir.canScrollForward) drawRect(Brush.verticalGradient(listOf(t.permukaan.copy(alpha = 0f), t.permukaan), size.height - h, size.height), Offset(0f, size.height - h), Size(size.width, h))
                }
                .verticalScroll(gulir)
                .fillMaxWidth()
                .padding(top = 20.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = isi,
        )
        Column(Modifier.fillMaxWidth().padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = kaki)
    }
}

// ------------------------------------------------------------------ arena

@Composable
private fun Arena(sesi: SesiSolo) {
    val alat = LocalAlat.current
    val t = LocalTema.current
    val hud = sesi.hud
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.widthIn(max = 660.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(92.dp)) { TombolIkon(Ikon.JEDA, stringResource(R.string.jeda), sesi::jeda) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                AngkaSkor(hud.skor, 42)
                val rekor = alat.gudang.progres.rekorUntuk(sesi.mode)
                if (rekor > 0) Teks(stringResource(R.string.rekor_angka, rekor), badan(13.sp, true), warna = t.teksRedup)
            }
            Box(Modifier.width(92.dp), contentAlignment = Alignment.CenterEnd) {
                val sisa = hud.sisaDetik
                Column(horizontalAlignment = Alignment.End) {
                    if (sisa != null) {
                        val genting = sisa <= 10
                        Teks("$sisa", judul(30.sp, FontWeight.Bold), warna = if (genting) Color(0xFFFF6B75) else t.teks)
                    }
                    hud.nyawa?.let { Nyawa(it, if (sisa != null) 13.dp else 16.dp) }
                }
            }
        }
        // Target, papan, dan bilah level satu kelompok supaya mata tidak
        // perlu melompat jauh. Di layar tinggi, Piko menonton dari atas kartu.
        BoxWithConstraints(Modifier.weight(1f).widthIn(max = 660.dp).fillMaxWidth()) {
        val longgar = maxHeight - maxWidth > 290.dp
        Column(
            Modifier.fillMaxSize().padding(top = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, BiasAlignment.Vertical(0.1f)),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (longgar) PikoPenonton(sesi)
                val babak = hud.bonus
                if (babak != null) KartuBabak(babak, alat.kulit, Modifier.fillMaxWidth())
                else KartuTarget(hud, alat.kulit, Modifier.fillMaxWidth(), besar = true)
            }
            Box(Modifier.weight(1f, fill = false), contentAlignment = Alignment.Center) {
            Papan(
                sumber = sesi,
                efek = sesi.efek,
                ubin = sesi.ubin,
                frame = sesi.frame,
                simbol = alat.gudang.setelan.simbol,
                warnaLampu = if (hud.combo >= 5) Color(0xFFFFD23F) else t.kedua,
                keterangan = stringResource(R.string.papan_keterangan),
                onSentuh = sesi::sentuh,
            )
            TulisanBabak(hud.bonus)
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                if (hud.sisaDetik != null || hud.bonus != null) {
                    BilahWaktu(sesi)
                } else {
                    BilahPixel(hud.menujuLevel / hud.panjangLevel.toFloat(), hud.panjangLevel, t.aksen, Modifier.fillMaxWidth(), 14.dp, redupDiLatar(t))
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Teks(stringResource(R.string.level_angka, hud.level) + if (hud.levelMaks) "  MAX" else "", judul(18.sp), baris = 1)
                    val chaos = hud.chaos
                    val kabar = sesi.kabar
                    if (hud.bonus != null) {
                        val sisa = hud.bonus.sisaDetik
                        if (hud.bonus.fase == BonusPhase.PLAY) Teks("$sisa", judul(18.sp), Modifier.weight(1f), rata = TextAlign.End, baris = 1)
                    } else if (kabar != null) {
                        KabarMekanik(kabar, alat.kulit, Modifier.weight(1f).padding(start = 12.dp))
                    } else if (chaos != null) {
                        // Kejadian di papan lebih penting daripada hitungan naik level, jadi ia yang dapat tempat.
                        Teks(
                            stringResource(namaChaos(chaos)), judul(18.sp), Modifier.weight(1f).padding(start = 12.dp),
                            warna = if (t.terang) Color(0xFFB3202B) else Color(0xFFFF8A94), rata = TextAlign.End, baris = 1,
                        )
                    } else if (hud.sisaDetik == null) {
                        Teks(
                            stringResource(R.string.menuju_level, hud.panjangLevel - hud.menujuLevel), badan(15.sp, true),
                            Modifier.weight(1f).padding(start = 12.dp), warna = t.teksRedup, rata = TextAlign.End, baris = 1,
                        )
                    }
                }
            }
        }
        }
    }
}

/** Satu baris di bawah papan untuk mekanik baru yang tidak bisa merugikan. */
@Composable
private fun KabarMekanik(topik: Topik, kulit: Kulit, modifier: Modifier) {
    val emas = topik == Topik.EMAS
    Row(modifier, horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        UbinContoh(if (emas) PixelColor.YELLOW else PixelColor.RED, 24.dp, Modifier.padding(end = 6.dp), if (emas) PixelKind.GOLD else PixelKind.LIFE, kulit)
        Teks(stringResource(if (emas) R.string.kabar_emas else R.string.kabar_nyawa), badan(15.sp, true), baris = 2)
    }
}

/** Piko duduk di tepi kartu target dan ikut bereaksi. */
@Composable
private fun PikoPenonton(sesi: SesiSolo) {
    val lompat by animateFloatAsState(if (sesi.wajah == Wajah.GIRANG) 1f else 0f, spring(0.4f, 500f), label = "lompat")
    Piko(
        sesi.wajah, 74.dp,
        Modifier.graphicsLayer {
            translationY = 9.dp.toPx() - lompat * 9.dp.toPx()
            rotationZ = if (sesi.wajah == Wajah.KAGET) -7f else 0f
        },
    )
}

@Composable
private fun BilahWaktu(sesi: SesiSolo) {
    val t = LocalTema.current
    Canvas(Modifier.fillMaxWidth().height(12.dp)) {
        val n = 30
        val celah = 2.dp.toPx()
        val w = (size.width - celah * (n - 1)) / n
        val sisa = sesi.sisaWaktu.floatValue
        for (i in 0 until n) {
            val isi = (sisa * n - i).coerceIn(0f, 1f)
            val warna = if (sisa < 0.17f) Color(0xFFFF4D5A) else t.aksen
            drawRoundRect(androidx.compose.ui.graphics.lerp(redupDiLatar(t), warna, isi), Offset(i * (w + celah), 0f), Size(w, size.height), CornerRadius(w * 0.28f))
        }
    }
}

fun namaChaos(c: ChaosModifier): Int = when (c) {
    ChaosModifier.RUSH -> R.string.chaos_serbuan
    ChaosModifier.BLACKOUT -> R.string.chaos_gelap
    ChaosModifier.BOMB_RAIN -> R.string.chaos_hujan_bom
    ChaosModifier.SHUFFLE -> R.string.chaos_acak
}

fun namaWarna(w: PixelColor): Int = when (w) {
    PixelColor.RED -> R.string.merah
    PixelColor.BLUE -> R.string.biru
    PixelColor.GREEN -> R.string.hijau
    PixelColor.YELLOW -> R.string.kuning
    PixelColor.PURPLE -> R.string.ungu
    PixelColor.ORANGE -> R.string.oranye
}

/** Skor yang menghitung naik, bukan melompat. */
@Composable
fun AngkaSkor(skor: Int, ukuran: Int, modifier: Modifier = Modifier) {
    val tampil by androidx.compose.animation.core.animateIntAsState(skor, tween(if (LocalAlat.current.kurangiGerak) 0 else 260), label = "skor")
    Teks("$tampil", judul(ukuran.sp, FontWeight.Bold), modifier, rata = TextAlign.Center)
}

@Composable
fun Nyawa(jumlah: Int, ukuran: Dp, modifier: Modifier = Modifier, dari: Int = Rules.SOLO_STARTING_LIVES) {
    val keterangan = pluralStringResource(R.plurals.nyawa_keterangan, jumlah, jumlah)
    val mati = LocalTema.current.permukaanTinggi
    Row(modifier.semantics { contentDescription = keterangan }, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in 0 until maxOf(dari, jumlah)) {
            val skala by animateFloatAsState(if (i < jumlah) 1f else 0.82f, label = "hati")
            IkonPixel(Ikon.HATI, if (i < jumlah) Color(0xFFFF5C7A) else mati, ukuran, Modifier.scale(skala))
        }
    }
}

/** Pixel contoh di luar papan, digambar dengan bentuk pilihan pemain. */
@Composable
fun UbinContoh(warna: PixelColor, ukuran: Dp, modifier: Modifier = Modifier, jenis: PixelKind = PixelKind.NORMAL, kulit: Kulit = LocalAlat.current.kulit, simbol: Boolean = true) {
    Canvas(modifier.size(ukuran)) {
        val tepi = size.minDimension * 0.06f
        drawIntoCanvas {
            PelukisPixel.lukis(it.nativeCanvas, kulit, warna, jenis, tepi, tepi, size.minDimension - tepi * 2, simbol)
        }
    }
}

/** Alas kartu di atas papan: permukaan biasa, disapu tipis warna yang sedang penting. */
internal fun Modifier.latarTarget(t: Tema, warna: Color, pekat: Float): Modifier = drawBehind {
    val r = CornerRadius(22.dp.toPx())
    drawRoundRect(t.bibir, Offset(0f, 5.dp.toPx()), size, r)
    drawRoundRect(t.permukaan, Offset.Zero, size, r)
    drawRoundRect(warna.copy(alpha = pekat), Offset.Zero, size, r)
}

/** Warna yang harus diketuk sekarang. Elemen terpenting di layar setelah papannya. */
@Composable
fun KartuTarget(hud: Hud, kulit: Kulit, modifier: Modifier = Modifier, besar: Boolean = false) {
    val t = LocalTema.current
    val kedip by animateFloatAsState(if (hud.targetSegera) 1f else 0f, tween(180), label = "segera")
    Row(
        modifier
            // Saat harus membaca katanya, warna kartu tidak boleh membocorkan jawabannya.
            .latarTarget(t, if (hud.tinta == null) Color(hud.target.first().argb) else t.bibir, 0.2f + 0.28f * kedip)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tinta = hud.tinta
        val nama = hud.target.map { stringResource(namaWarna(it)) }
        if (tinta == null) {
            for (w in hud.target) UbinContoh(w, if (besar) 68.dp else 54.dp, Modifier.padding(end = 8.dp), kulit = kulit)
        }
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Teks(
                stringResource(
                    when {
                        hud.targetSegera -> R.string.target_ganti
                        tinta != null -> R.string.target_baca
                        nama.size > 1 -> R.string.target_ketuk_dua
                        else -> R.string.target_ketuk
                    },
                ),
                badan(13.sp, true),
                warna = t.teksRedup,
                baris = 1,
            )
            if (tinta == null) {
                Teks(nama.joinToString("\n"), judul(if (nama.size > 1) 20.sp else if (besar) 34.sp else 27.sp), baris = nama.size)
            } else {
                // Alasnya sewarna papan: di atas itu keenam warna pixel pasti terbaca, di tema apa pun.
                BoxWithConstraints(Modifier.padding(top = 3.dp)) {
                    val sempit = nama.size > 1 && maxWidth / LocalDensity.current.fontScale < 236.dp
                    Row(
                        Modifier.background(t.papan, RoundedCornerShape(12.dp)).padding(horizontal = if (sempit) 8.dp else 11.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (sempit) 8.dp else 12.dp),
                    ) {
                        nama.forEachIndexed { i, n -> Teks(n.uppercase(), judul(if (sempit) 18.sp else 25.sp, FontWeight.Bold), warna = Color(tinta[i].argb), baris = 1) }
                    }
                }
            }
        }
        val penuh = hud.kali >= 2.0
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(74.dp)) {
            Teks(
                "×" + if (hud.kali % 1.0 == 0.0) hud.kali.toInt().toString() else hud.kali.toString(),
                judul(28.sp, FontWeight.Bold),
                warna = if (hud.kali > 1) (if (t.terang) Color(0xFFB54D0A) else Color(0xFFFFD23F)) else t.teksRedup,
            )
            Teks(
                if (penuh) stringResource(R.string.combo_angka, hud.combo) else stringResource(R.string.combo_lagi, Rules.COMBO_STEP - hud.combo % Rules.COMBO_STEP),
                badan(12.sp, true), warna = t.teksRedup, rata = TextAlign.Center, baris = 1,
            )
        }
    }
}

// ---------------------------------------------------------------- lapisan

@Composable
private fun KartuJeda(sesi: SesiSolo) {
    Kartu(Modifier.fillMaxWidth(), isi = androidx.compose.foundation.layout.PaddingValues(22.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Piko(Wajah.KEDIP, 78.dp)
            Teks(stringResource(R.string.dijeda), judul(28.sp))
            Tombol(stringResource(R.string.lanjut), sesi::lanjutkan, Modifier.fillMaxWidth(), ikon = Ikon.MAIN, besar = true)
            PengaturSuara()
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TombolLembut(stringResource(R.string.ulang), sesi::ulang, Modifier.weight(1f), Ikon.ULANG)
                TombolLembut(stringResource(R.string.selesai), sesi::akhiri, Modifier.weight(1f), Ikon.BENDERA)
            }
        }
    }
}

@Composable
private fun KartuPenjelasan(topik: Topik, onTutup: () -> Unit) {
    val (nama, isi) = when (topik) {
        // Dikabari KabarMekanik tanpa menghentikan permainan.
        Topik.EMAS, Topik.NYAWA -> return
        Topik.BOM -> R.string.topik_bom to R.string.topik_bom_isi
        Topik.DUA_TARGET -> R.string.topik_dua to R.string.topik_dua_isi
        Topik.STROOP -> R.string.topik_stroop to R.string.topik_stroop_isi
        Topik.CHAOS -> R.string.topik_chaos to R.string.topik_chaos_isi
    }
    val t = LocalTema.current
    Kartu(Modifier.fillMaxWidth(), isi = androidx.compose.foundation.layout.PaddingValues(22.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (topik) {
                Topik.BOM -> UbinContoh(PixelColor.RED, 84.dp, jenis = PixelKind.BOMB)
                Topik.DUA_TARGET -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { UbinContoh(PixelColor.BLUE, 72.dp); UbinContoh(PixelColor.ORANGE, 72.dp) }
                Topik.STROOP -> Teks(stringResource(R.string.merah).uppercase(), judul(44.sp, FontWeight.Bold), warna = Color(PixelColor.BLUE.argb))
                else -> Piko(Wajah.KAGET, 84.dp)
            }
            Teks(stringResource(R.string.baru_dibuka), badan(14.sp, true), warna = t.teksRedup)
            Teks(stringResource(nama), judul(26.sp), rata = TextAlign.Center)
            Teks(stringResource(isi), badan(16.sp), warna = t.teksRedup, rata = TextAlign.Center)
            Tombol(stringResource(R.string.paham), onTutup, Modifier.fillMaxWidth(), besar = true)
        }
    }
}
