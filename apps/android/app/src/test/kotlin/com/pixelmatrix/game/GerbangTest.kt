package com.pixelmatrix.game

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pixelmatrix.game.online.LayarOnline
import com.pixelmatrix.game.online.RuangOnline
import com.pixelmatrix.game.online.Sambungan
import com.pixelmatrix.game.online.Tahap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.junit.After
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

/**
 * Pintu masuk room tertutup sampai servernya benar-benar menjawab.
 *
 * Servernya tiruan, karena yang diuji justru keadaan yang susah dibuat dengan
 * server sungguhan: tidur, bangun setelah beberapa saat, dan jalur yang terbuka
 * tapi tidak menjawab.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PIXEL_8)
class GerbangTest {
    @get:Rule val aturan = createComposeRule()
    private lateinit var alat: Alat
    private val tiruan = MockWebServer()
    private val diterima = CopyOnWriteArrayList<String>()
    private val jalurDibuka = CopyOnWriteArrayList<String>()
    @Volatile private var tidur = false
    @Volatile private var menjawab = true

    private val soketServer = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            webSocket.send("""0{"sid":"a","upgrades":[],"pingInterval":20000,"pingTimeout":25000}""")
        }
        override fun onMessage(webSocket: WebSocket, text: String) {
            diterima += text
            if (text == "40") webSocket.send("""40{"sid":"b"}""")
            val id = Regex("^42(\\d+)").find(text)?.groupValues?.get(1)
            if (id != null && menjawab) webSocket.send("""43$id[{"ok":false,"error":{"code":"NOT_IN_ROOM","message":""}}]""")
        }
    }

    @Before fun siapkan() {
        alat = alatUji()
        alat.gudang.ubah { progresContoh() }
        alat.gudang.ubahSetelan { it.copy(nama = "Bimo") }
        tiruan.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val jalur = request.url.encodedPath
                jalurDibuka += jalur
                return when {
                    jalur == "/health" -> {
                        // Hosting menahan permintaan ini sampai servernya bangun.
                        tidur = false
                        MockResponse.Builder().code(200).body("{}").headersDelay(900, TimeUnit.MILLISECONDS).build()
                    }
                    tidur -> MockResponse.Builder().code(503).build()
                    else -> MockResponse.Builder().webSocketUpgrade(soketServer).build()
                }
            }
        }
        tiruan.start()
    }

    // Soket yang diputus klien kadang masih dianggap berjalan oleh server tiruannya.
    @After fun beres() { runCatching { tiruan.close() } }

    private fun ruang(j: Jalur) = RuangOnline(alat, j.soket(tiruan.url("/").toString()))

    @Test
    fun `server tidur dibangunkan sekali, lalu langsung tersambung`() {
        tidur = true
        val j = Jalur()
        val r = ruang(j)
        r.buka()
        assertTrue(j.putar(5.0) { r.tahap == Tahap.MEMBANGUNKAN })
        assertEquals(Sambungan.MENYAMBUNG, r.sambungan)
        aturan.potret("gerbang-bangun", alat, 900) { LayarOnline({}, ruangAwal = r) }
        assertTrue(j.putar(10.0) { r.sambungan == Sambungan.TERSAMBUNG })
        assertEquals("satu ketukan cukup", 1, jalurDibuka.count { it == "/health" })
        assertNotNull(r.pingMs)
        r.tutup()
    }

    @Test
    fun `jalur terbuka tapi server diam tetap tidak boleh masuk`() {
        menjawab = false
        val j = Jalur()
        val r = ruang(j)
        r.buka()
        assertTrue(j.putar(5.0) { r.tahap == Tahap.MEMERIKSA })
        r.buatRoom("Bimo", "fox")
        r.gabung("ABC234", "Bimo", "fox")
        j.putar(0.8) { false }
        assertEquals(Sambungan.MENYAMBUNG, r.sambungan)
        assertEquals("BELUM_NYAMBUNG", r.galat)
        assertNull(r.room)
        assertTrue("tidak ada permintaan room yang lolos", diterima.none { "room:" in it })

        // Begitu servernya menjawab lagi, pintunya terbuka tanpa disentuh.
        menjawab = true
        assertTrue(j.putar(15.0) { r.sambungan == Sambungan.TERSAMBUNG })
        assertNull(r.galat)
        r.tutup()
    }

    @Test
    fun `HP tanpa internet dibilang apa adanya`() {
        val j = Jalur()
        val r = RuangOnline(alat, j.soket("http://tidak-ada.invalid"))
        r.buka()
        assertTrue(j.putar(20.0) { r.tahap == Tahap.HP_OFFLINE })
        aturan.potret("gerbang-offline", alat, 900) { LayarOnline({}, ruangAwal = r) }
        r.tutup()
    }
}
