package com.pixelmatrix.game

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pixelmatrix.game.data.Mode
import com.pixelmatrix.game.layar.LayarBeranda
import com.pixelmatrix.game.layar.LayarCaraMain
import com.pixelmatrix.game.layar.LayarKoleksi
import com.pixelmatrix.game.layar.LayarMisi
import com.pixelmatrix.game.layar.LayarPengaturan
import com.pixelmatrix.game.layar.LayarStatistik
import com.pixelmatrix.game.layar.LayarTentang
import com.pixelmatrix.game.solo.LayarSolo
import com.pixelmatrix.game.solo.SesiSolo
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Menggambar tiap layar sungguhan di JVM. Hasilnya di `app/build/potret`. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PIXEL_8)
class LayarTest {
    @get:Rule val aturan = createComposeRule()
    private lateinit var alat: Alat

    @Before fun siapkan() { alat = alatUji(); alat.gudang.ubah { progresContoh() } }

    @Test fun beranda() = aturan.potret("beranda", alat) { LayarBeranda {} }

    @Test @Config(qualifiers = HP_KECIL) fun berandaKecil() = aturan.potret("beranda-kecil", alat) { LayarBeranda {} }

    @Test fun caraMain() = aturan.potret("cara-main", alat) { LayarCaraMain {} }

    @Test fun klasik() {
        val s = SesiSolo(Mode.KLASIK, alat, seedTetap = 11).also { it.mainkan(42f) }
        aturan.potret("klasik", alat, 60, tenang = true) { LayarSolo(Mode.KLASIK, {}, s) }
    }

    @Test @Config(qualifiers = HP_KECIL) fun klasikKecil() {
        val s = SesiSolo(Mode.KLASIK, alat, seedTetap = 11).also { it.mainkan(30f) }
        aturan.potret("klasik-kecil", alat, 60, tenang = true) { LayarSolo(Mode.KLASIK, {}, s) }
    }

    @Test fun misi() = aturan.potret("misi", alat) { LayarMisi {} }
    @Test fun koleksi() = aturan.potret("koleksi", alat) { LayarKoleksi {} }
    @Test fun statistik() = aturan.potret("statistik", alat) { LayarStatistik {} }
    @Test fun pengaturan() = aturan.potret("pengaturan", alat) { LayarPengaturan({}, {}, {}) }
    @Test fun tentang() = aturan.potret("tentang", alat) { LayarTentang {} }
}
