package com.pixelmatrix.game

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pixelmatrix.engine.Bonus
import com.pixelmatrix.engine.BonusKind
import com.pixelmatrix.engine.BonusPhase
import com.pixelmatrix.engine.PixelKind
import com.pixelmatrix.engine.startingAtLevel
import com.pixelmatrix.game.data.Mode
import com.pixelmatrix.game.gambar.Kulit
import com.pixelmatrix.game.solo.Fase
import com.pixelmatrix.game.solo.LayarSolo
import com.pixelmatrix.game.solo.SesiSolo
import com.pixelmatrix.game.solo.Topik
import com.pixelmatrix.game.tema.Tema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Babak bonus dan tempo baru mode Klasik, dimainkan lewat layar yang sebenarnya. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PIXEL_8)
class BabakTest {
    @get:Rule val aturan = createComposeRule()
    private lateinit var alat: Alat

    @Before fun siapkan() { alat = alatUji(); alat.gudang.ubah { progresContoh() } }

    private fun pakai(tema: Tema, kulit: Kulit = Kulit.PERMEN) = alat.gudang.ubahSetelan { it.copy(tema = tema, kulit = kulit) }

    private fun babak(jenis: BonusKind, level: Int = 6): SesiSolo {
        for (seed in 1..60) {
            val s = SesiSolo(Mode.KLASIK, alat, seedTetap = seed)
            s.mainkan(3f)
            s.pasangKeadaan { lama ->
                val g = lama.startingAtLevel(level)
                Bonus.open(g.copy(score = g.score.copy(score = 640), board = g.board.copy(lastBonus = if (jenis == BonusKind.GOLD_RAIN) null else BonusKind.GOLD_RAIN))).state
            }
            if (s.keadaan.bonus!!.kind == jenis) return s
        }
        error("tidak ketemu $jenis")
    }

    private fun SesiSolo.sampai(fase: BonusPhase, lebih: Float = 0f): SesiSolo {
        while (hud.bonus!!.fase != fase) maju(16f)
        if (lebih > 0) mainkan(lebih, 99_999f)
        return this
    }

    private fun potret(nama: String, s: SesiSolo, ms: Long = 420) = aturan.potret(nama, alat, ms, true) { LayarSolo(Mode.KLASIK, {}, s) }

    @Test fun judulHujanEmas() = potret("babak-judul-hujan", babak(BonusKind.GOLD_RAIN))
    @Test fun hujanEmas() { pakai(Tema.SENJA); potret("babak-hujan", babak(BonusKind.GOLD_RAIN).sampai(BonusPhase.PLAY).also { it.mainkan(3f, 330f) }) }
    @Test fun judulSapu() { pakai(Tema.KREM); potret("babak-judul-sapu", babak(BonusKind.SWEEP)) }
    @Test fun sapuBersih() { pakai(Tema.KREM); potret("babak-sapu", babak(BonusKind.SWEEP).sampai(BonusPhase.PLAY).also { it.mainkan(1.6f, 420f) }) }
    @Test fun polaDitunjukkan() = potret("babak-pola-lihat", babak(BonusKind.MEMORY).sampai(BonusPhase.SHOW, 0.5f), 80)
    @Test fun polaDiulang() { pakai(Tema.SAMUDRA, Kulit.KRISTAL); potret("babak-pola-ulang", babak(BonusKind.MEMORY).sampai(BonusPhase.PLAY).also { it.mainkan(1.3f, 500f) }, 60) }
    @Test fun sempurna() = potret("babak-sempurna", babak(BonusKind.SWEEP).also { it.mainkan(20f, 300f) { x -> x.hud.bonus?.fase == BonusPhase.RESULT } })
    @Test @Config(qualifiers = HP_KECIL) fun judulDiHpKecil() = potret("babak-judul-kecil", babak(BonusKind.SWEEP))
    @Test @Config(qualifiers = HP_KECIL) fun polaDiHpKecil() { pakai(Tema.KREM); potret("babak-pola-kecil", babak(BonusKind.MEMORY).sampai(BonusPhase.PLAY)) }
    @Test @Config(qualifiers = TABLET) fun hujanDiTablet() = potret("babak-hujan-tablet", babak(BonusKind.GOLD_RAIN).sampai(BonusPhase.PLAY).also { it.mainkan(3f, 330f) })
    @Test @Config(qualifiers = "en-w360dp-h640dp-xhdpi") fun judulInggris() = potret("babak-judul-inggris", babak(BonusKind.MEMORY))

    @Test @Config(qualifiers = "in-w360dp-h640dp-xhdpi", fontScale = 1.5f) fun hurufBesar() = potret("babak-huruf-besar", babak(BonusKind.SWEEP))

    @Test fun `pixel emas dan nyawa dikabari tanpa menghentikan permainan, bom tetap dijelaskan`() {
        alat.gudang.ubah { it.copy(tutorialDilihat = emptySet()) }
        val s = SesiSolo(Mode.KLASIK, alat, seedTetap = 3)
        s.mainkan(30f) { it.kabar != null }
        assertEquals(Topik.EMAS, s.kabar)
        assertEquals(Fase.MAIN, s.fase)
        s.mainkan(1f, 99_999f)
        potret("babak-kabar-emas", s)
        var berhenti = 0f
        while (s.fase != Fase.PENJELASAN) { s.maju(16f); if (s.fase == Fase.MAIN) s.pixels.firstOrNull(s::tepat)?.let { s.sentuh(it.cell.row, it.cell.col) }; berhenti += 16f; check(berhenti < 120_000) }
        assertEquals(Topik.BOM, s.penjelasan)
        assertTrue("EMAS" in alat.gudang.progres.tutorialDilihat && "NYAWA" in alat.gudang.progres.tutorialDilihat)
    }

    @Test fun `ronde baru sampai ke babak pertama dalam setengah menit dan ke bom sekitar semenit`() {
        val s = SesiSolo(Mode.KLASIK, alat, seedTetap = 11)
        s.mainkan(60f, 450f) { it.hud.bonus != null }
        assertEquals(BonusKind.GOLD_RAIN, s.hud.bonus?.jenis)
        assertTrue("${s.keadaan.elapsedMs}", s.keadaan.elapsedMs < 30_000)
        s.mainkan(120f, 450f) { it.pixels.any { p -> p.kind == PixelKind.BOMB } }
        assertTrue("${s.keadaan.elapsedMs}", s.keadaan.elapsedMs < 80_000)
        s.akhiri()
        assertEquals(2, s.rekaman!!.tempo)
    }

    @Test fun `di hujan emas meleset satu sel tetap kena, di sapu bersih tidak`() {
        val hujan = babak(BonusKind.GOLD_RAIN).sampai(BonusPhase.PLAY)
        val kosong = (0..7).flatMap { b -> (0..7).map { k -> b to k } }.first { (b, k) ->
            hujan.pixels.none { it.cell.row == b && it.cell.col == k } && hujan.pixels.any { kotlin.math.abs(it.cell.row - b) <= 1 && kotlin.math.abs(it.cell.col - k) <= 1 }
        }
        hujan.sentuh(kosong.first, kosong.second)
        assertEquals(1, hujan.hud.bonus!!.kena)

        val sapu = babak(BonusKind.SWEEP).sampai(BonusPhase.PLAY)
        val celah = (0..7).flatMap { b -> (0..7).map { k -> b to k } }.first { (b, k) -> sapu.pixels.none { it.cell.row == b && it.cell.col == k } }
        val sebelum = sapu.hud
        sapu.sentuh(celah.first, celah.second)
        assertEquals(sebelum, sapu.hud)
    }

    @Test fun `dijeda di tengah babak lalu dilanjutkan, dan babaknya selesai seperti biasa`() {
        val s = babak(BonusKind.MEMORY).sampai(BonusPhase.SHOW)
        assertNotNull(s.petak)
        s.jeda()
        s.mainkan(5f)
        assertEquals(BonusPhase.SHOW, s.hud.bonus!!.fase)
        s.lanjutkan()
        s.mainkan(20f, 400f) { it.hud.bonus == null }
        assertNull(s.petak)
        assertEquals(Fase.MAIN, s.fase)
        assertEquals(6, s.hud.level)
    }
}
