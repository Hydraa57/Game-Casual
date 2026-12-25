package com.pixelmatrix.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.pixelmatrix.engine.PixelColor
import com.pixelmatrix.engine.PixelKind
import com.pixelmatrix.engine.startingAtLevel
import com.pixelmatrix.game.data.Mode
import com.pixelmatrix.game.duel.LayarDuel
import com.pixelmatrix.game.duel.SesiDuel
import com.pixelmatrix.game.gambar.Kulit
import com.pixelmatrix.game.gambar.PelukisPixel
import com.pixelmatrix.game.gambar.Wajah
import com.pixelmatrix.game.komponen.LatarMatriks
import com.pixelmatrix.game.komponen.LogoMatriks
import com.pixelmatrix.game.komponen.Piko
import com.pixelmatrix.game.komponen.Teks
import com.pixelmatrix.game.layar.LayarBeranda
import com.pixelmatrix.game.layar.LayarKoleksi
import com.pixelmatrix.game.layar.LayarMisi
import com.pixelmatrix.game.online.LayarOnline
import com.pixelmatrix.game.online.RuangOnline
import com.pixelmatrix.game.online.Sambungan
import com.pixelmatrix.game.online.SetelanRoom
import com.pixelmatrix.game.solo.LayarSolo
import com.pixelmatrix.game.solo.SesiSolo
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.Tema
import com.pixelmatrix.game.tema.judul
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Gambar untuk halaman Play Store, digambar dari layar aplikasi yang sebenarnya.
 * Tidak ikut jalan di tes biasa; perintahnya ada di `apps/android/README.md`.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class KerangkaToko {
    @get:Rule val aturan = createComposeRule()
    protected lateinit var alat: Alat

    @Before fun siapkan() {
        assumeTrue("butuh -Dpm.toko=ya", System.getProperty("pm.toko") != null)
        alat = alatUji()
        alat.gudang.ubah { progresContoh() }
        aturan.mainClock.autoAdvance = false
    }

    protected fun pakai(tema: Tema, kulit: Kulit = Kulit.PERMEN) = alat.gudang.ubahSetelan { it.copy(tema = tema, kulit = kulit) }

    protected fun gambar(berkas: String, ms: Long, isi: @Composable () -> Unit) {
        aturan.setContent {
            CompositionLocalProvider(LocalAlat provides alat, LocalTema provides alat.gudang.setelan.tema) { isi() }
        }
        aturan.mainClock.advanceTimeBy(ms)
        aturan.onRoot().captureRoboImage("../toko/grafis/$berkas.png")
    }

    protected fun sesi(mode: Mode, level: Int, seed: Int) = SesiSolo(mode, alat, seedTetap = seed).also { s ->
        s.mainkan(3f)
        if (level > 1) s.pasangKeadaan { it.startingAtLevel(level) }
    }

    /** Cari ronde yang papannya sedang ramai: combo jalan, warna target kelihatan. */
    protected fun ramai(mode: Mode, level: Int, jeda: Float, combo: Int = 10, syarat: (SesiSolo) -> Boolean = { true }): SesiSolo {
        for (minimal in 7 downTo 2) for (seed in 1..30) {
            val s = sesi(mode, level, seed)
            var dapat = false
            s.mainkan(24f, jeda) { x ->
                dapat = x.pixels.size >= minimal && x.hud.combo in combo..40 && x.fase == com.pixelmatrix.game.solo.Fase.MAIN &&
                    x.pixels.any { it.kind == PixelKind.NORMAL && it.color in x.keadaan.board.targetColors } && syarat(x)
                dapat
            }
            if (dapat) return s.also { println("$mode level $level: $minimal pixel, seed $seed") }
        }
        error("tidak ada momen ramai")
    }

    protected fun duel() = SesiDuel(alat).also { s ->
        s.mulai(77)
        var t = 0f
        while (t < 14_000) {
            s.maju(16f); t += 16f
            for ((sisi, jeda) in listOf(s.atas to 700, s.bawah to 540)) {
                if (t.toInt() % jeda < 16) sisi.pixels.firstOrNull { it.kind != PixelKind.BOMB && (it.color in sisi.target || it.kind == PixelKind.GOLD) }?.let { sisi.sentuh(it.cell.row, it.cell.col) }
            }
        }
    }
}

/** Satu bingkai: kalimat di atas, layar aplikasi 411x800 dp yang diperkecil di bawahnya. */
@Composable
private fun Bingkai(kalimat: String, tenang: Boolean, layar: @Composable () -> Unit) {
    val t = LocalTema.current
    val lebar = 268.dp
    val skala = lebar.value / 411f
    val asli = LocalDensity.current
    LatarMatriks {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(96.dp).padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
                Teks(kalimat, judul(27.sp), rata = TextAlign.Center)
            }
            Box(
                Modifier
                    .background(if (t.terang) t.teks else t.bibir, RoundedCornerShape(27.dp))
                    .border(1.5.dp, t.bingkai, RoundedCornerShape(27.dp))
                    .padding(5.dp)
                    .clip(RoundedCornerShape(22.dp)),
            ) {
                CompositionLocalProvider(LocalDensity provides Density(asli.density * skala, asli.fontScale)) {
                    Box(Modifier.size(411.dp, 800.dp)) { LatarMatriks(tenang = tenang) { layar() } }
                }
            }
        }
    }
}

abstract class GambarHp(private val kode: String) : KerangkaToko() {
    private fun kata(id: String, en: String) = if (kode == "id") id else en

    private fun bingkai(nomor: Int, id: String, en: String, ms: Long = 60, main: Boolean = true, layar: @Composable () -> Unit) =
        gambar("$kode/hp-$nomor", ms) { Bingkai(kata(id, en), main, layar) }

    @Test fun satu() {
        pakai(Tema.NILA)
        val s = ramai(Mode.KILAT, 1, 520f)
        bingkai(1, "Ketuk warna yang diminta, secepatnya", "Tap the color\nit asks for") { LayarSolo(Mode.KILAT, {}, s) }
    }

    @Test fun dua() {
        pakai(Tema.SENJA, Kulit.KRISTAL)
        val s = ramai(Mode.KLASIK, 21, 620f, 4) { x -> x.pixels.any { it.kind == PixelKind.BOMB } }
        bingkai(2, "Makin tinggi levelnya, makin kacau", "The higher you climb, the wilder it gets") { LayarSolo(Mode.KLASIK, {}, s) }
    }

    @Test fun tiga() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val berkas = java.io.File(app.filesDir, "contoh.json")
        berkas.writeText("""{"kunci":"contoh","pemain":{"id":"1","name":"Bimo","avatar":"fox"}}""")
        val akun = com.pixelmatrix.game.akun.Akun(berkas, "http://127.0.0.1:9", { it.run() })
        alat = Alat(app, akun)
        pakai(Tema.NILA)
        val nama = listOf("Naya" to "cat", "raka_12" to "dragon", "Bimo" to "fox", "SiKilat" to "bee", "putri_a" to "unicorn", "JempolSakti" to "octopus", "Wahyu" to "robot", "zaki99" to "shark")
        val skor = listOf(6240, 5815, 5790, 5120, 4685, 4310, 3975, 3540)
        val isi = com.pixelmatrix.game.akun.IsiPapan(
            nama.mapIndexed { i, (n, a) -> com.pixelmatrix.game.akun.BarisPapan(i + 1, n, a, skor[i], n == "Bimo") },
            com.pixelmatrix.game.akun.PosisiPapan(3, 5790), System.currentTimeMillis() + 190_000_000, 8,
        )
        bingkai(3, "Rebut nomor 1 sebelum minggunya habis", "Take number one before the week runs out", 2500, false) {
            com.pixelmatrix.game.akun.LayarPeringkat(Mode.KLASIK, {}, {}, {}, isi)
        }
    }

    @Test fun empat() {
        assumeTrue("butuh -Dpm.server", System.getProperty("pm.server") != null)
        pakai(Tema.HUTAN)
        val j = Jalur()
        fun masuk() = RuangOnline(alat, j.soket(System.getProperty("pm.server")!!)).also { r ->
            r.buka()
            assertTrue(j.putar(10.0) { r.sambungan == Sambungan.TERSAMBUNG })
        }
        val a = masuk()
        val b = masuk()
        a.buatRoom("Bimo", "fox", SetelanRoom(4, 1000, 90))
        assertTrue(j.putar(5.0) { a.room != null })
        b.gabung(a.room!!.roomCode, "Naya", "cat")
        assertTrue(j.putar(5.0) { b.room != null })
        a.tambahBot("medium")
        assertTrue(j.putar(5.0) { a.room!!.players.size == 3 })
        b.siap(true)
        assertTrue(j.putar(5.0) { a.room!!.players.first { it.nickname == "Naya" }.isReady })
        a.mulai()
        assertTrue(j.putar(12.0) { a.pixels.isNotEmpty() })
        val jempol = listOf(Jempol(a, 480), Jempol(b, 760))
        var lalu = System.nanoTime()
        val tiap = {
            val kini = System.nanoTime()
            val dt = (kini - lalu) / 1e6f
            lalu = kini
            a.maju(dt); b.maju(dt)
            jempol.forEach { it.tekan() }
        }
        assertTrue(j.putar(60.0, tiap) { (a.match?.hud?.skor ?: 0) in 200..900 && a.pixels.size >= 3 && a.pixels.any { it.kind == PixelKind.NORMAL && it.color in a.match!!.hud!!.target } })
        bingkai(4, "Rebutan pixel bareng teman, online", "Race your friends for every pixel, online") { LayarOnline({}, ruangAwal = a) }
        a.keluarRoom(); b.tutup(); a.tutup()
    }

    @Test fun lima() {
        pakai(Tema.NILA, Kulit.RETRO)
        val s = duel()
        bingkai(5, "Atau berdua di satu HP", "Or two players on one phone") { LayarDuel({}, s) }
    }

    @Test fun enam() {
        pakai(Tema.KREM)
        val s = ramai(Mode.HARIAN, 1, 540f)
        bingkai(6, "Papan harian yang sama untuk semua orang", "One daily board, the same for everyone") { LayarSolo(Mode.HARIAN, {}, s) }
    }

    @Test fun tujuh() {
        pakai(Tema.SENJA)
        bingkai(7, "Buka bentuk pixel dan tema baru", "Unlock new pixel shapes and themes", 1500, false) { LayarKoleksi {} }
    }

    @Test fun delapan() {
        pakai(Tema.SAMUDRA)
        bingkai(8, "Misi baru tiap hari", "New missions every day", 1500, false) { LayarMisi {} }
    }
}

@Config(sdk = [35], qualifiers = "in-w360dp-h640dp-480dpi")
class GambarHpId : GambarHp("id")

@Config(sdk = [35], qualifiers = "en-w360dp-h640dp-480dpi")
class GambarHpEn : GambarHp("en")

/** Layar tablet apa adanya, tanpa bingkai. */
abstract class GambarTablet(private val kode: String) : KerangkaToko() {
    private fun tablet(nomor: Int, ms: Long = 60, tenang: Boolean = true, layar: @Composable () -> Unit) =
        gambar("$kode/tablet-$nomor", ms) { LatarMatriks(tenang = tenang) { layar() } }

    @Test fun satu() { pakai(Tema.NILA); val s = ramai(Mode.KILAT, 1, 520f); tablet(1) { LayarSolo(Mode.KILAT, {}, s) } }
    @Test fun dua() { pakai(Tema.SENJA); tablet(2, 1500, false) { LayarBeranda {} } }
    @Test fun tiga() { pakai(Tema.SAMUDRA); val s = duel(); tablet(3) { LayarDuel({}, s) } }
    @Test fun empat() { pakai(Tema.HUTAN); tablet(4, 1500, false) { LayarKoleksi {} } }
}

@Config(sdk = [35], qualifiers = "in-w800dp-h1280dp-320dpi")
class GambarTabletId : GambarTablet("id")

@Config(sdk = [35], qualifiers = "en-w800dp-h1280dp-320dpi")
class GambarTabletEn : GambarTablet("en")

/** Gambar spanduk 1024x500 di puncak halaman Play Store. */
@Config(sdk = [35], qualifiers = "en-w512dp-h250dp-land-320dpi")
class GambarFitur : KerangkaToko() {
    @Test fun fitur() {
        pakai(Tema.NILA)
        gambar("fitur-1024x500", 3200) { LatarMatriks { Spanduk() } }
    }

    @Composable
    private fun Spanduk() {
        val t = LocalTema.current
        Box(Modifier.fillMaxSize()) {
            LogoMatriks(Modifier.align(Alignment.CenterStart).padding(start = 30.dp).width(262.dp))
            Canvas(Modifier.offset(322.dp, 78.dp).size(260.dp, 260.dp)) {
                val d = density
                drawRoundRect(t.bibir, Offset(0f, 7 * d), size, CornerRadius(26 * d))
                drawRoundRect(t.bingkai, Offset.Zero, size, CornerRadius(26 * d))
                drawRoundRect(t.papan, Offset(12 * d, 12 * d), Size(size.width - 24 * d, size.height - 24 * d), CornerRadius(16 * d))
                val sisi = 50 * d
                val isi = mapOf(
                    (0 to 0) to (PixelColor.ALL[0] to PixelKind.NORMAL), (0 to 2) to (PixelColor.ALL[1] to PixelKind.NORMAL),
                    (1 to 1) to (PixelColor.ALL[2] to PixelKind.NORMAL), (1 to 3) to (PixelColor.ALL[3] to PixelKind.NORMAL),
                    (2 to 0) to (PixelColor.ALL[4] to PixelKind.NORMAL), (2 to 2) to (PixelColor.ALL[0] to PixelKind.BOMB),
                )
                for (b in 0..4) for (k in 0..4) {
                    val x = 18 * d + k * (sisi + 5 * d)
                    val y = 18 * d + b * (sisi + 5 * d)
                    val ubin = isi[b to k]
                    if (ubin == null) drawRoundRect(t.selPapan, Offset(x, y), Size(sisi, sisi), CornerRadius(12 * d))
                    else drawIntoCanvas { PelukisPixel.lukis(it.nativeCanvas, Kulit.PERMEN, ubin.first, ubin.second, x, y, sisi, false) }
                }
            }
            Piko(Wajah.GIRANG, 62.dp, Modifier.offset(384.dp, 21.dp))
        }
    }
}
