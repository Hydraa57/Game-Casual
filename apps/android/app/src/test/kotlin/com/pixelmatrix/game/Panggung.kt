package com.pixelmatrix.game

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.pixelmatrix.engine.BonusKind
import com.pixelmatrix.engine.BonusPhase
import com.pixelmatrix.engine.Pixel
import com.pixelmatrix.engine.PixelKind
import com.pixelmatrix.game.data.MisiHarian
import com.pixelmatrix.game.data.Mode
import com.pixelmatrix.game.data.Progres
import com.pixelmatrix.game.data.Ronde
import com.pixelmatrix.game.data.Statistik
import com.pixelmatrix.game.data.hariIni
import com.pixelmatrix.game.emot.FotoMuka
import com.pixelmatrix.game.emot.MukaPixel
import com.pixelmatrix.game.emot.PembacaMuka
import com.pixelmatrix.game.emot.SuaraMuka
import com.pixelmatrix.game.komponen.LatarMatriks
import com.pixelmatrix.game.solo.Fase
import com.pixelmatrix.game.solo.SesiSolo
import com.pixelmatrix.game.tema.LocalTema

const val PIXEL_8 = "in-w411dp-h891dp-420dpi"
const val HP_KECIL = "in-w320dp-h568dp-320dpi"
const val TABLET = "in-w800dp-h1280dp-320dpi"

fun alatUji(): Alat = (ApplicationProvider.getApplicationContext<Application>() as PixelMatrixApp).alat

/** Potret karangan dari `alat/potret-uji.py`; tidak ada orang aslinya. */
fun potretUji(nama: String): Bitmap = Alat::class.java.getResourceAsStream("/muka/$nama.jpg").use { BitmapFactory.decodeStream(it) }!!
fun pembacaUji() = PembacaMuka(ApplicationProvider.getApplicationContext<Application>().assets)
fun mukaUji(nama: String): MukaPixel = potretUji(nama).let { b -> FotoMuka(b, pembacaUji()).run { ubah(letak()!!, SuaraMuka.COWOK, lonjong = false) } }

/** Tangkap satu layar setelah [ms] waktu animasi. */
fun ComposeContentTestRule.potret(nama: String, alat: Alat, ms: Long = 1500, tenang: Boolean = false, isi: @Composable () -> Unit) {
    mainClock.autoAdvance = false
    setContent {
        CompositionLocalProvider(LocalAlat provides alat, LocalTema provides alat.gudang.setelan.tema) {
            LatarMatriks(tenang = tenang) { isi() }
        }
    }
    mainClock.advanceTimeBy(ms)
    onRoot().captureRoboImage("build/potret/$nama.png")
}

fun ComposeContentTestRule.potretSaja(nama: String) { onRoot().captureRoboImage("build/potret/$nama.png") }

/** Mengetuk pixel ini sekarang memberi poin, juga di tengah babak bonus. */
fun SesiSolo.tepat(p: Pixel): Boolean {
    val babak = keadaan.bonus ?: return p.kind == PixelKind.GOLD || p.kind == PixelKind.LIFE || (p.kind == PixelKind.NORMAL && p.color in keadaan.board.targetColors)
    return babak.phase(keadaan.elapsedMs) == BonusPhase.PLAY && when (babak.kind) {
        BonusKind.GOLD_RAIN -> true
        BonusKind.SWEEP -> p.color == babak.color
        BonusKind.MEMORY -> p.id == babak.sequence[babak.hits]
    }
}

/** Pemain bohongan yang lumayan jago: mengetuk pixel target tiap [jeda] ms. */
fun SesiSolo.mainkan(detik: Float, jeda: Float = 380f, sampai: (SesiSolo) -> Boolean = { false }) {
    var t = 0f
    var ketuk = 0f
    while (t < detik * 1000 && !sampai(this)) {
        maju(16f)
        t += 16f
        ketuk += 16f
        if (fase == Fase.PENJELASAN) tutupPenjelasan()
        if (fase == Fase.MAIN && ketuk >= jeda) pixels.firstOrNull(::tepat)?.let { sentuh(it.cell.row, it.cell.col); ketuk = 0f }
    }
}

/** Progres pemain yang sudah dua minggu main. */
fun progresContoh(): Progres {
    val hari = hariIni()
    val skor = listOf(420, 610, 380, 890, 1240, 760, 1510, 1330, 980, 1820, 2140, 1675)
    return Progres(
        xp = 1460,
        rekor = mapOf(Mode.KLASIK.name to 2140, Mode.HARIAN.name to 2310, Mode.KILAT.name to 1840, Mode.ONLINE.name to 1500),
        harian = mapOf(hari - 1 to 2310),
        riwayat = skor.reversed().map { Ronde(Mode.KLASIK, it, level = 6, combo = 14, benar = 70, salah = 4, hari = hari) },
        statistik = Statistik(48, 3120, 214, 61, 18, 9, 38, 11, 7_920_000, 6, 4),
        rentetan = 6, rentetanTerbaik = 9, hariTerakhir = hari,
        misi = MisiHarian(hari, listOf(3, 640, 21)),
        pencapaian = setOf("pemula", "combo20", "level8", "pixel1000", "emas50", "rentetan7", "online5"),
        tutorialDilihat = setOf("EMAS", "NYAWA", "BOM", "DUA_TARGET", "STROOP", "CHAOS"),
        sudahCaraMain = true,
    )
}
