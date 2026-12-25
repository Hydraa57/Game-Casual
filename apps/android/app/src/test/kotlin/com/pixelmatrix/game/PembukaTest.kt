package com.pixelmatrix.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pixelmatrix.game.pembuka.Pembuka
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Logo pembuka: urutannya, bisa dilewati, dan potret tiap adegannya. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PIXEL_8)
class PembukaTest {
    @get:Rule val aturan = createComposeRule()
    private lateinit var alat: Alat
    private val urutan = mutableListOf<String>()

    @Before fun siapkan() {
        alat = alatUji()
        // Bunyinya dirakit di thread lain; jam uji tidak ikut menunggunya.
        val batas = System.nanoTime() + 20_000_000_000L
        while (!alat.suara.siap && System.nanoTime() < batas) Thread.sleep(10)
        assertTrue("suara tidak pernah siap", alat.suara.siap)
    }

    private fun pasang() {
        aturan.mainClock.autoAdvance = false
        aturan.setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFF3A2284))) {
                Pembuka(alat, { urutan += "siapkan" }, { urutan += "buka" }, { urutan += "selesai" })
            }
        }
    }

    @Test fun `beranda disusun dulu, baru tirai terbuka, dan selesai di bawah tiga detik`() {
        pasang()
        aturan.mainClock.advanceTimeBy(900)
        assertEquals(emptyList<String>(), urutan)
        aturan.mainClock.advanceTimeBy(500)
        assertEquals(listOf("siapkan"), urutan)
        aturan.mainClock.advanceTimeBy(1500)
        assertEquals(listOf("siapkan", "buka", "selesai"), urutan)
    }

    @Test fun `ketukan melewati logonya`() {
        pasang()
        aturan.mainClock.advanceTimeBy(300)
        aturan.onNodeWithContentDescription("HFDZ Dev").performTouchInput { down(center); up() }
        aturan.mainClock.advanceTimeBy(750)
        assertEquals(listOf("siapkan", "buka", "selesai"), urutan)
    }

    @Test fun `mode kurangi gerak langsung menampilkan logo utuh`() {
        alat.gudang.ubahSetelan { it.copy(kurangiGerak = true) }
        pasang()
        aturan.mainClock.advanceTimeBy(200)
        aturan.potretSaja("pembuka-tenang")
        aturan.mainClock.advanceTimeBy(1300)
        assertEquals(listOf("siapkan", "buka", "selesai"), urutan)
    }

    /** Seluruh pembuka sampai beranda, 60 gambar per detik, untuk pratinjau video. */
    @Test @Config(qualifiers = "in-w360dp-h640dp-320dpi") fun film() {
        assumeTrue("butuh -Dpm.toko=ya", System.getProperty("pm.toko") != null)
        alat.gudang.ubah { progresContoh() }
        aturan.mainClock.autoAdvance = false
        aturan.setContent {
            var isi by remember { mutableStateOf(false) }
            var pembuka by remember { mutableStateOf(true) }
            Box(Modifier.fillMaxSize()) {
                if (isi) Aplikasi(alat)
                if (pembuka) Pembuka(alat, { isi = true }, {}, { pembuka = false })
            }
        }
        for (i in 0 until 200) {
            aturan.potretSaja("film/%03d".format(i))
            aturan.mainClock.advanceTimeByFrame()
        }
    }

    @Test fun adegan() {
        pasang()
        var kini = 0L
        for (t in listOf(50L, 170, 220, 300, 600, 700, 900, 1500, 1900, 2050, 2200)) {
            aturan.mainClock.advanceTimeBy(t - kini)
            kini = t
            aturan.potretSaja("pembuka-%04d".format(t))
        }
    }
}
