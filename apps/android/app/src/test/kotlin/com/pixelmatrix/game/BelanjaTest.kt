package com.pixelmatrix.game

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.billingclient.api.Purchase
import com.github.takahirom.roborazzi.captureRoboImage
import com.pixelmatrix.engine.PixelColor
import com.pixelmatrix.engine.PixelKind
import com.pixelmatrix.game.data.Mode
import com.pixelmatrix.game.data.Pencatat
import com.pixelmatrix.game.data.Progres
import com.pixelmatrix.game.data.Ronde
import com.pixelmatrix.game.gambar.Kulit
import com.pixelmatrix.game.gambar.PelukisPixel
import com.pixelmatrix.game.iklan.LocalIsiBanner
import com.pixelmatrix.game.komponen.Teks
import com.pixelmatrix.game.layar.LayarBeranda
import com.pixelmatrix.game.layar.LayarDukung
import com.pixelmatrix.game.layar.LayarKoleksi
import com.pixelmatrix.game.solo.LayarSolo
import com.pixelmatrix.game.solo.SesiSolo
import com.pixelmatrix.game.tema.Tema
import com.pixelmatrix.game.tema.badan
import com.pixelmatrix.game.toko.Produk
import com.pixelmatrix.game.toko.TokoUji
import com.pixelmatrix.game.toko.pilah
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Skin berbayar, toko, dan tempat iklan. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PIXEL_8)
class BelanjaTest {
    @get:Rule val aturan = createComposeRule()
    private lateinit var alat: Alat
    private val toko get() = alat.toko as TokoUji

    @Before fun siapkan() { alat = alatUji(); alat.gudang.ubah { progresContoh() } }

    private fun pembelian(id: String, status: Int, diakui: Boolean) =
        Purchase("""{"orderId":"GPA.1","packageName":"com.pixelmatrix.game","productIds":["$id"],"purchaseTime":1,"purchaseState":$status,"purchaseToken":"t-$id","acknowledged":$diakui}""", "")

    @Test fun tokoBaruDipajangSetelahAdaHarganya() {
        val konteks = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        konteks.getSharedPreferences("toko", 0).edit().clear().commit()
        class TokoKosong : com.pixelmatrix.game.toko.Toko(konteks) {
            override fun segarkan() = Unit
            override fun beli(activity: android.app.Activity, p: Produk) = Unit
            override fun pulihkan() = Unit
            fun adaHarga() { harga = mapOf(Produk.DONAT to "Rp10.000") }
        }
        val t = TokoKosong()
        assertFalse(t.dipajang)
        t.adaHarga()
        assertTrue(t.dipajang)
        assertTrue("tetap dipajang saat dibuka lagi tanpa internet", TokoKosong().dipajang)
    }

    @Test fun pembelianDipilahMenurutStatusnya() {
        val isi = pilah(
            listOf(
                pembelian("skin_donat", 0, true),
                pembelian("dukung_developer", 0, false),
                pembelian("skin_batik", 4, false),
                pembelian("barang_tak_dikenal", 0, false),
            ),
        )
        assertEquals(setOf(Produk.DONAT, Produk.DUKUNG), isi.lunas)
        assertEquals("belum lunas tidak boleh membuka apa pun", setOf(Produk.BATIK), isi.tertunda)
        assertTrue(isi.belumDiakui.any { it.purchaseToken == "t-dukung_developer" })
        assertFalse("yang belum lunas tidak boleh diakui", isi.belumDiakui.any { it.purchaseToken == "t-skin_batik" })
    }

    @Test fun skinBerbayarHanyaDipakaiSelamaDimiliki() {
        alat.gudang.ubahSetelan { it.copy(kulit = Kulit.DONAT) }
        assertEquals(Kulit.PERMEN, alat.kulit)
        toko.beli(Produk.DONAT)
        assertEquals(Kulit.DONAT, alat.kulit)
        assertFalse(toko.tanpaIklan)
        toko.beli(Produk.DUKUNG)
        assertEquals("yang baru dibeli langsung terpasang", Kulit.SULTAN, alat.kulit)
        assertTrue(toko.tanpaIklan)
        // Dibuka ulang dari catatan di HP, seperti saat tidak ada internet.
        assertEquals(setOf(Produk.DONAT, Produk.DUKUNG), TokoUji(ApplicationProvider.getApplicationContext()).milik)
        toko.kosongkan()
        assertEquals(Kulit.PERMEN, alat.kulit)
    }

    @Test fun skinBerbayarTidakTerbukaLewatPangkat() {
        val (_, hasil) = Pencatat.catat(Progres(xp = 900_000), Ronde(Mode.KLASIK, 9000, benar = 400, hari = 1))
        assertTrue(hasil.kulitTerbuka.none { it.produk != null })
        assertEquals("tiap produk skin punya satu skin", Produk.entries.toSet() - Produk.EMOT_HEBOH - Produk.EMOT_WAJAH, Kulit.SPESIAL.map { it.produk }.toSet())
    }

    /** Semua skin berjajar, untuk dilihat mata dan untuk menjaga warnanya tetap terbaca. */
    @Test fun lembarSkin() {
        val s = 120
        val jarak = 24
        val jenis = PixelColor.ALL.map { it to PixelKind.NORMAL } +
            listOf(PixelColor.RED to PixelKind.GOLD, PixelColor.RED to PixelKind.LIFE, PixelColor.RED to PixelKind.BOMB)
        val b = Bitmap.createBitmap(jarak + jenis.size * (s + jarak), jarak + Kulit.entries.size * (s + jarak), Bitmap.Config.ARGB_8888)
        val k = Canvas(b)
        k.drawColor(0xFF2B1A5C.toInt())
        Kulit.entries.forEachIndexed { j, kulit ->
            jenis.forEachIndexed { i, (w, jn) ->
                PelukisPixel.lukis(k, kulit, w, jn, jarak + i * (s + jarak).toFloat(), jarak + j * (s + jarak).toFloat(), s.toFloat(), true)
            }
        }
        File("build/potret").mkdirs()
        File("build/potret/skin.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

        // Skin baru tidak boleh mengaburkan warna: di antara enam warna permainan,
        // yang paling banyak muncul di tiap ubin harus warnanya sendiri. Bagian
        // yang gelap atau pucat (garis, lubang, kilau) tidak dibaca mata sebagai warna.
        for (kulit in Kulit.SPESIAL) for (w in PixelColor.ALL) {
            val u = Bitmap.createBitmap(60, 60, Bitmap.Config.ARGB_8888)
            PelukisPixel.lukis(Canvas(u), kulit, w, PixelKind.NORMAL, 0f, 0f, 60f, false)
            val hitung = IntArray(PixelColor.ALL.size)
            for (n in 0 until 3600) {
                val a = u.getPixel(n % 60, n / 60)
                val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(a, it) }
                if ((a ushr 24) > 200 && hsv[1] > 0.3f && hsv[2] > 0.6f) hitung[PixelColor.ALL.indices.minBy { q -> beda(a, PixelColor.ALL[q].rgb) }]++
            }
            assertEquals("$kulit $w ${hitung.toList()}", w, PixelColor.ALL[hitung.indices.maxBy { hitung[it] }])
        }
    }

    private fun beda(a: Int, b: Int): Int {
        fun k(g: Int) = ((a ushr g) and 0xFF) - ((b ushr g) and 0xFF)
        return k(16) * k(16) + k(8) * k(8) + k(0) * k(0)
    }

    private fun potretBanner(nama: String, ms: Long = 1500, isi: @Composable () -> Unit) = aturan.potret(nama, alat, ms) {
        CompositionLocalProvider(
            LocalIsiBanner provides { Box(Modifier.fillMaxSize().background(Color.White), Alignment.Center) { Teks("banner 320x50", badan(14.sp), warna = Color.DarkGray) } },
        ) { isi() }
    }

    @Test fun berandaBeriklan() = potretBanner("beranda-iklan") { LayarBeranda {} }

    @Test @Config(qualifiers = HP_KECIL) fun berandaBeriklanKecil() = potretBanner("beranda-iklan-kecil") { LayarBeranda {} }

    @Test fun hasilBeriklan() {
        val s = SesiSolo(Mode.KILAT, alat, seedTetap = 5).also { it.mainkan(70f, 520f) }
        potretBanner("hasil-iklan", 3000) { LayarSolo(Mode.KILAT, {}, s) }
    }

    @Test fun dukung() = aturan.potret("dukung", alat) { LayarDukung {} }

    @Test fun dukungSudah() { toko.beli(Produk.DUKUNG); aturan.potret("dukung-sudah", alat) { LayarDukung {} } }

    /** Layarnya dibuat sepanjang isinya supaya tidak perlu digulir. */
    @Test @Config(qualifiers = "in-w411dp-h2300dp-420dpi") fun panelSkin() {
        aturan.potret("koleksi-skin", alat) { LayarKoleksi {} }
        aturan.onNodeWithText("Batik").performClick()
        aturan.mainClock.advanceTimeBy(800)
        aturan.onRoot().captureRoboImage("build/potret/panel-skin.png")
    }

    @Test fun mainDenganPlanet() {
        toko.beli(Produk.PLANET)
        val s = SesiSolo(Mode.KLASIK, alat, seedTetap = 11).also { it.mainkan(42f) }
        aturan.potret("main-planet", alat, 60, tenang = true) { LayarSolo(Mode.KLASIK, {}, s) }
    }

    @Test fun mainDenganSultan() {
        alat.gudang.ubahSetelan { it.copy(tema = Tema.SENJA) }
        toko.beli(Produk.DUKUNG)
        val s = SesiSolo(Mode.KILAT, alat, seedTetap = 5).also { it.mainkan(26f, 520f) }
        aturan.potret("main-sultan", alat, 60, tenang = true) { LayarSolo(Mode.KILAT, {}, s) }
    }
}
