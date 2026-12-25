package com.pixelmatrix.game

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pixelmatrix.engine.Pace
import com.pixelmatrix.engine.PixelKind
import com.pixelmatrix.engine.Rules
import com.pixelmatrix.engine.startingAtLevel
import com.pixelmatrix.game.data.Mode
import com.pixelmatrix.game.duel.LayarDuel
import com.pixelmatrix.game.duel.SesiDuel
import com.pixelmatrix.game.gambar.Kulit
import com.pixelmatrix.game.layar.LayarBeranda
import com.pixelmatrix.game.layar.gambarKartuSkor
import com.pixelmatrix.game.solo.Fase
import com.pixelmatrix.game.solo.LayarSolo
import com.pixelmatrix.game.solo.SesiSolo
import com.pixelmatrix.game.solo.Topik
import com.pixelmatrix.game.tema.Tema
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PIXEL_8)
class LayarMainTest {
    @get:Rule val aturan = createComposeRule()
    private lateinit var alat: Alat

    @Before fun siapkan() { alat = alatUji(); alat.gudang.ubah { progresContoh() } }

    private fun pakai(tema: Tema, kulit: Kulit) = alat.gudang.ubahSetelan { it.copy(tema = tema, kulit = kulit) }

    private fun sesi(mode: Mode, level: Int, seed: Int = 7) = SesiSolo(mode, alat, seedTetap = seed).also { s ->
        s.mainkan(3f)
        if (level > 1) s.pasangKeadaan { it.startingAtLevel(level) }
    }

    @Test fun bomDanChaos() {
        pakai(Tema.SENJA, Kulit.KRISTAL)
        val s = sesi(Mode.KLASIK, 21).also { it.mainkan(20f, 420f) { x -> x.pixels.any { p -> p.kind == PixelKind.BOMB } && x.pixels.size >= 3 && x.hud.combo > 6 } }
        aturan.potret("chaos", alat, 60, true) { LayarSolo(Mode.KLASIK, {}, s) }
    }

    @Test fun duaTarget() {
        pakai(Tema.SAMUDRA, Kulit.KELERENG)
        val s = sesi(Mode.KLASIK, 12).also { it.mainkan(15f, 460f) { x -> x.pixels.size >= 4 && x.hud.combo > 4 } }
        aturan.potret("dua-target", alat, 60, true) { LayarSolo(Mode.KLASIK, {}, s) }
    }

    @Test @Config(qualifiers = HP_KECIL) fun bacaKataDiHpKecil() {
        pakai(Tema.KREM, Kulit.PERMEN)
        val s = sesi(Mode.KLASIK, 21).also { it.mainkan(20f, 600f) { x -> x.hud.target.size == 2 && x.hud.tinta != null && x.pixels.isNotEmpty() } }
        assertEquals(2, s.hud.target.size)
        aturan.potret("baca-kecil", alat, 60, true) { LayarSolo(Mode.KLASIK, {}, s) }
    }

    @Test fun kilat() {
        pakai(Tema.NILA, Kulit.PERMEN)
        val s = sesi(Mode.KILAT, 1, 5).also { it.mainkan(26f, 520f) { x -> x.pixels.size >= 6 && x.hud.combo > 11 } }
        aturan.potret("kilat", alat, 60, true) { LayarSolo(Mode.KILAT, {}, s) }
    }

    @Test fun krem() {
        pakai(Tema.KREM, Kulit.PERMEN)
        val s = sesi(Mode.HARIAN, 1, 9).also { it.mainkan(20f, 560f) { x -> x.pixels.size >= 6 } }
        aturan.potret("krem", alat, 60, true) { LayarSolo(Mode.HARIAN, {}, s) }
    }

    @Test fun kremBeranda() {
        pakai(Tema.KREM, Kulit.PERMEN)
        aturan.potret("krem-beranda", alat) { LayarBeranda {} }
    }

    @Test fun hasilRekor() {
        alat.gudang.ubah { it.copy(rekor = mapOf(Mode.KLASIK.name to 300), xp = 1240) }
        val s = sesi(Mode.KLASIK, 1).also { it.mainkan(70f) }
        s.akhiri()
        s.mainkan(2f)
        assertEquals(Fase.HASIL, s.fase)
        assertTrue(s.hasil!!.rekorBaru)
        aturan.potret("hasil", alat, 2600, true) { LayarSolo(Mode.KLASIK, {}, s) }
    }

    @Test fun matiKenaBomLaluLanjut() {
        val s = sesi(Mode.KLASIK, 1)
        s.pasangKeadaan { it.startingAtLevel(9).copy(checkpoint = com.pixelmatrix.engine.Checkpoint(5, 420, Pace.DUA.clicksToReach(5))) }
        // Tunggu bom, lalu sengaja diketuk sampai nyawa habis.
        var batas = 0
        while (s.fase == Fase.MAIN && batas++ < 20_000) {
            s.maju(16f)
            s.pixels.firstOrNull { it.kind == PixelKind.BOMB }?.let { s.sentuh(it.cell.row, it.cell.col) }
        }
        s.mainkan(2f)
        assertEquals(Fase.HASIL, s.fase)
        assertEquals(5, s.bisaLanjut)
        val ronde = alat.gudang.progres.statistik.ronde
        aturan.potret("tamat", alat, 2600, true) { LayarSolo(Mode.KLASIK, {}, s) }
        s.lanjutDariCheckpoint()
        s.mainkan(5f) { it.fase == Fase.MAIN }
        assertEquals(Fase.MAIN, s.fase)
        assertEquals(5, s.hud.level)
        assertEquals(Rules.SOLO_STARTING_LIVES, s.hud.nyawa)
        s.akhiri()
        assertEquals("ronde yang dilanjutkan dihitung sekali", ronde, alat.gudang.progres.statistik.ronde)
    }

    @Test fun jeda() {
        val s = sesi(Mode.KLASIK, 1).also { it.mainkan(20f) }
        s.jeda()
        aturan.potret("jeda", alat, 600, true) { LayarSolo(Mode.KLASIK, {}, s) }
    }

    @Test fun penjelasan() {
        alat.gudang.ubah { it.copy(tutorialDilihat = emptySet()) }
        val s = sesi(Mode.KLASIK, Pace.DUA.stroopLevel)
        s.maju(16f)
        assertEquals(Fase.PENJELASAN, s.fase)
        assertEquals(Topik.STROOP, s.penjelasan)
        aturan.potret("penjelasan", alat, 600, true) { LayarSolo(Mode.KLASIK, {}, s) }
    }

    @Test fun duel() {
        val s = SesiDuel(alat)
        s.mulai(77)
        var t = 0f
        while (t < 14_000) {
            s.maju(16f); t += 16f
            for ((sisi, jeda) in listOf(s.atas to 700, s.bawah to 540)) {
                if (t.toInt() % jeda < 16) sisi.pixels.firstOrNull { it.kind != PixelKind.BOMB && (it.color in sisi.target || it.kind == PixelKind.GOLD) }?.let { sisi.sentuh(it.cell.row, it.cell.col) }
            }
        }
        aturan.potret("duel", alat, 60, true) { LayarDuel({}, s) }
    }

    @Test @Config(qualifiers = TABLET) fun tablet() {
        val s = sesi(Mode.KLASIK, 5).also { it.mainkan(12f) }
        aturan.potret("tablet", alat, 60, true) { LayarSolo(Mode.KLASIK, {}, s) }
    }

    @Test fun kartuBagikan() {
        val r = alat.gudang.progres.riwayat[1].copy(skor = 2140)
        val konteks = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val b = gambarKartuSkor(konteks, r, true, Tema.NILA)
        File("build/potret").mkdirs()
        File("build/potret/bagikan.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
}
