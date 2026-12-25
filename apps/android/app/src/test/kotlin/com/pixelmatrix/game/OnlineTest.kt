package com.pixelmatrix.game

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pixelmatrix.engine.PixelKind
import com.pixelmatrix.game.emot.Emot
import com.pixelmatrix.game.emot.PilihanEmot
import com.pixelmatrix.game.online.LayarOnline
import com.pixelmatrix.game.online.RuangOnline
import com.pixelmatrix.game.online.Sambungan
import com.pixelmatrix.game.online.SetelanRoom
import com.pixelmatrix.game.online.SoketIo
import java.util.PriorityQueue
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Antrean tugas yang diputar test sendiri, pengganti thread utama Android. */
internal class Jalur {
    private val tugas = LinkedBlockingQueue<() -> Unit>()
    private val nanti = PriorityQueue<Pair<Long, () -> Unit>>(compareBy { it.first })
    fun kerjakan(r: () -> Unit) = tugas.put(r)
    fun soket(server: String) = SoketIo(server, { r -> tugas.put { r.run() } }, { ms, f -> nanti.add(System.currentTimeMillis() + ms to f) })

    fun putar(detik: Double, tiap: () -> Unit = {}, sampai: () -> Boolean): Boolean {
        val batas = System.currentTimeMillis() + (detik * 1000).toLong()
        while (System.currentTimeMillis() < batas) {
            tugas.poll(8, TimeUnit.MILLISECONDS)?.invoke()
            while (true) tugas.poll()?.invoke() ?: break
            while (nanti.isNotEmpty() && nanti.peek()!!.first <= System.currentTimeMillis()) nanti.poll()!!.second()
            tiap()
            if (sampai()) return true
        }
        return false
    }
}

/** Ketuk pixel target, seperti pemain. */
internal class Jempol(val r: RuangOnline, val jeda: Long) {
    private var lalu = 0L
    fun tekan() {
        val kini = System.currentTimeMillis()
        if (kini - lalu < jeda) return
        val target = r.match?.hud?.target ?: return
        r.pixels.firstOrNull { it.kind != PixelKind.BOMB && (it.color in target || it.kind != PixelKind.NORMAL) && r.umur(it) > 120 }
            ?.let { r.sentuh(it.cell.row, it.cell.col); lalu = kini }
    }
}

/**
 * Main sungguhan melawan game-server asli yang jalan di komputer ini.
 *
 *   ACCOUNT_API_URL= pnpm --filter @pixelmatrix/game-server start    (kosong: jangan menyentuh akun sungguhan)
 *   ./gradlew :app:testDebugUnitTest --tests '*OnlineTest*' -Dpm.server=http://localhost:3001
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PIXEL_8)
class OnlineTest {
    @get:Rule val aturan = createComposeRule()
    private lateinit var alat: Alat
    private val server: String get() = System.getProperty("pm.server").orEmpty()

    @Before fun siapkan() {
        alat = alatUji()
        alat.gudang.ubah { progresContoh() }
        alat.gudang.ubahSetelan { it.copy(nama = "Bimo") }
    }

    private fun masuk(jalur: Jalur, nama: String): RuangOnline {
        val r = RuangOnline(alat, jalur.soket(server))
        r.buka()
        assertTrue("$nama tersambung", jalur.putar(10.0) { r.sambungan == Sambungan.TERSAMBUNG })
        return r
    }

    @Test
    fun `pintu masuk tergambar walau server tidak ada`() {
        val j = Jalur()
        val r = RuangOnline(alat, j.soket("http://127.0.0.1:9"))
        aturan.potret("online-masuk", alat, 900) { LayarOnline({}, ruangAwal = r) }
    }

    @Test
    fun `dua HP masuk satu room, rebutan sampai selesai, lalu ronde lagi`() {
        assumeTrue("butuh -Dpm.server", server.isNotEmpty())
        val j = Jalur()
        val a = masuk(j, "a")
        val b = masuk(j, "b")

        a.buatRoom("Bimo", "fox", SetelanRoom(4, 500, 90))
        assertTrue(j.putar(5.0) { a.room != null })
        assertTrue(a.isHost)
        b.gabung("SALAH1", "Naya", "cat")
        assertTrue(j.putar(5.0) { b.galat == "ROOM_NOT_FOUND" })
        b.gabung(a.room!!.roomCode, "Naya", "cat")
        assertTrue(j.putar(5.0) { a.room!!.players.size == 2 && b.room != null })
        assertFalse(b.isHost)
        a.tambahBot("easy")
        assertTrue(j.putar(5.0) { a.room!!.players.size == 3 })
        val bot = a.room!!.players.first { it.bot != null }
        a.buangBot(bot.id)
        assertTrue(j.putar(5.0) { a.room!!.players.size == 2 })
        a.tambahBot("medium")
        assertTrue(j.putar(5.0) { a.room!!.players.size == 3 })
        a.ubahSetelan(a.room!!.settings.copy(targetScore = 1000))
        assertTrue(j.putar(5.0) { b.room!!.settings.targetScore == 1000 })

        aturan.mainClock.autoAdvance = false
        a.mulai()
        assertTrue("host tidak bisa mulai sebelum semua siap", j.putar(5.0) { a.galat == "NOT_ENOUGH_PLAYERS" })
        b.siap(true)
        assertTrue(j.putar(5.0) { a.room!!.players.first { it.nickname == "Naya" }.isReady })
        a.mulai()
        assertTrue("match mulai di kedua HP", j.putar(12.0) { a.pixels.isNotEmpty() && b.pixels.isNotEmpty() })
        assertEquals(a.pixels.map { it.id }, b.pixels.map { it.id })

        val jempolA = Jempol(a, 420)
        val jempolB = Jempol(b, 650)
        var lalu = System.nanoTime()
        val tiap = {
            val kini = System.nanoTime()
            val dt = (kini - lalu) / 1e6f
            lalu = kini
            a.maju(dt); b.maju(dt)
            jempolA.tekan(); jempolB.tekan()
        }
        assertTrue("skor bergerak", j.putar(45.0, tiap) { (a.match?.hud?.skor ?: 0) > 150 && a.pixels.size >= 2 })
        aturan.potret("online-match", alat, 60, true) { LayarOnline({}, ruangAwal = a) }

        assertTrue("match selesai", j.putar(120.0, tiap) { a.hasil != null && b.hasil != null })
        assertEquals(a.hasil!!.ranking.map { it.score }, b.hasil!!.ranking.map { it.score })
        assertEquals(3, a.hasil!!.ranking.size)
        assertFalse("tidak mungkin dua-duanya menang", a.menangkah(a.hasil!!) && b.menangkah(b.hasil!!))
        assertNotNull(a.hasilRonde)
        println("ONLINE hasil: " + a.hasil!!.ranking.joinToString { "${it.nickname} ${it.score}" } + " (${a.hasil!!.reason})")

        a.kembaliKeLobby(); b.kembaliKeLobby()
        assertTrue("kembali ke lobby", j.putar(5.0) { a.room?.status == "waiting" && a.match == null })
        a.keluarRoom(); b.tutup(); a.tutup()
    }

    @Test
    fun `koneksi putus di tengah match lalu kursinya didapat kembali`() {
        assumeTrue("butuh -Dpm.server", server.isNotEmpty())
        val j = Jalur()
        val s = j.soket(server)
        val a = RuangOnline(alat, s)
        a.buka()
        assertTrue(j.putar(10.0) { a.sambungan == Sambungan.TERSAMBUNG })
        a.lawanBot("Bimo", "owl", "easy")
        assertTrue("langsung main lawan bot", j.putar(14.0, { a.maju(8f) }) { a.pixels.isNotEmpty() })
        val saya = a.saya
        s.putuskanUntukUji()
        assertTrue(j.putar(5.0) { a.sambungan == Sambungan.PUTUS })
        assertTrue("tersambung lagi", j.putar(15.0, { a.maju(8f) }) { a.sambungan == Sambungan.TERSAMBUNG && a.pixels.isNotEmpty() && (a.match?.papanSkor?.size ?: 0) == 2 })
        assertEquals("kursi yang sama", saya, a.saya)
        a.keluarRoom(); a.tutup()
    }

    @Test
    fun `lobby dan hasil tergambar`() {
        assumeTrue("butuh -Dpm.server", server.isNotEmpty())
        val j = Jalur()
        val a = masuk(j, "a")
        a.buatRoom("Bimo", "fox")
        assertTrue(j.putar(5.0) { a.room != null })
        a.tambahBot("medium"); assertTrue(j.putar(5.0) { a.room!!.players.size == 2 })
        a.tambahBot("hard"); assertTrue(j.putar(5.0) { a.room!!.players.size == 3 })
        aturan.potret("online-lobby", alat, 900) { LayarOnline({}, ruangAwal = a) }
    }

    @Test
    fun `cari lawan mempertemukan dua orang asing tanpa lobby`() {
        assumeTrue("butuh -Dpm.server", server.isNotEmpty())
        val j = Jalur()
        val a = masuk(j, "a")
        val b = masuk(j, "b")
        a.cariLawan("Bimo", "fox")
        assertTrue(j.putar(5.0) { a.antrean != null })
        b.cariLawan("Bimo", "cat")
        assertTrue(j.putar(5.0) { a.antrean?.players == 2 && b.antrean?.players == 2 })
        assertTrue(j.putar(10.0) { a.room != null && b.room != null })
        assertEquals(a.room!!.roomCode, b.room!!.roomCode)
        assertTrue(a.room!!.quickMatch)
        assertEquals(setOf("Bimo", "Bimo 2"), a.room!!.players.map { it.nickname }.toSet())
        assertEquals(null, a.antrean)

        val jempol = listOf(Jempol(a, 260), Jempol(b, 420))
        assertTrue("match-nya mulai sendiri", j.putar(10.0) { a.match != null && b.match != null })
        assertTrue("match-nya selesai", j.putar(200.0, { a.maju(8f); b.maju(8f); jempol.forEach(Jempol::tekan) }) { a.hasil != null && b.hasil != null })

        // Salah satu mencari lagi; yang lain tidak ikut terseret.
        a.cariLagi()
        assertTrue(j.putar(5.0) { a.antrean != null })
        assertEquals(null, a.hasil)
        assertNotNull(b.hasil)
        a.batalCari()
        assertTrue(j.putar(1.0) { a.antrean == null })
        a.cariLawan("Bimo", "fox")
        assertTrue("bisa mencari lagi setelah batal", j.putar(5.0) { a.antrean != null })
        a.tutup(); b.tutup()
    }

    @Test
    fun `cari lawan saat sepi, lalu bot yang datang`() {
        assumeTrue("butuh -Dpm.server", server.isNotEmpty())
        val j = Jalur()
        val a = masuk(j, "a")
        aturan.potret("online-pintu", alat, 900) { LayarOnline({}, ruangAwal = a) }
        a.cariLawan("Bimo", "fox")
        assertTrue(j.putar(5.0) { a.antrean != null })
        j.putar(4.0) { false }
        aturan.mainClock.advanceTimeBy(700)
        aturan.potretSaja("online-cari")
        assertTrue(j.putar(15.0) { a.room != null })
        aturan.mainClock.advanceTimeBy(700)
        aturan.potretSaja("online-kenalan")
        assertEquals(1, a.room!!.players.count { it.bot != null })
        val jempol = Jempol(a, 260)
        assertTrue(j.putar(10.0) { a.match != null })
        assertTrue(j.putar(200.0, { a.maju(8f); jempol.tekan() }) { a.hasil != null })
        aturan.mainClock.advanceTimeBy(1200)
        a.kirimEmot(PilihanEmot(Emot.API, false))
        assertTrue("emot sendiri kembali lewat server", j.putar(3.0) { a.emot[a.saya]?.emot == Emot.API })
        a.kirimEmot(PilihanEmot(Emot.NGAKAK))
        assertFalse("yang terlalu cepat tidak terkirim", j.putar(0.5) { a.emot[a.saya]?.emot == Emot.NGAKAK })
        for (i in 1..12) { if (a.emot.size > 1) break; j.putar(2.1) { a.emot.size > 1 }; a.kirimEmot(PilihanEmot(Emot.NGAKAK)) }
        assertTrue("bot sesekali membalas", a.emot.size > 1)
        aturan.mainClock.advanceTimeBy(420)
        aturan.potretSaja("online-hasil-cari")
        a.tutup()
    }

    @Test
    fun `kode dari tautan undangan`() {
        fun kode(x: String) = kodeUndangan(android.net.Uri.parse(x))
        assertEquals("ABC234", kode("https://game-casual-web.vercel.app/id/play/room?code=ABC234"))
        assertEquals("ABC234", kode("https://game-casual-web.vercel.app/en/play/room?code=abc234&x=1"))
        assertEquals(null, kode("https://game-casual-web.vercel.app/id/play/room"))
        assertEquals(null, kode("https://game-casual-web.vercel.app/id/play/room?code=<script>"))
        assertEquals(null, kode("mailto:a@b.c"))
        assertEquals(null, kodeUndangan(null))
    }

    @Test
    fun `tautan undangan langsung masuk ke room temannya`() {
        assumeTrue("butuh -Dpm.server", server.isNotEmpty())
        val j = Jalur()
        val a = masuk(j, "a")
        a.buatRoom("Naya", "cat")
        assertTrue(j.putar(5.0) { a.room != null })
        val b = masuk(j, "b")
        var dipakai = 0
        aturan.mainClock.autoAdvance = false
        aturan.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalAlat provides alat, com.pixelmatrix.game.tema.LocalTema provides alat.gudang.setelan.tema) {
                LayarOnline({}, undangan = a.room!!.roomCode, onUndanganDipakai = { dipakai++ }, ruangAwal = b)
            }
        }
        aturan.mainClock.advanceTimeBy(300)
        assertTrue(j.putar(5.0) { b.room != null && a.room!!.players.size == 2 })
        assertEquals("Bimo", a.room!!.players.last().nickname)
        assertEquals(1, dipakai)
        a.tutup(); b.tutup()
    }

    /**
     * Dua akun sungguhan dipertemukan acak di server yang sedang tayang, dan menangnya masuk papan:
     *
     *   ./gradlew :app:testDebugUnitTest --tests '*OnlineTest*tayang*' -Dpm.akun=ya -Dpm.server=https://pixelmatrix-game-server.onrender.com
     */
    @Test
    fun `menang lawan pemain sungguhan di server yang tayang masuk papan peringkat`() {
        assumeTrue("butuh -Dpm.akun dan -Dpm.server", server.isNotEmpty() && System.getProperty("pm.akun") != null)
        val j = Jalur()
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val orang = List(2) { n ->
            val akun = com.pixelmatrix.game.akun.Akun(java.io.File(app.cacheDir, "uji$n.json").apply { delete() }, BuildConfig.AKUN, { r -> j.kerjakan { r.run() } })
            val nama = "uji_" + kotlin.random.Random.nextInt(100_000, 999_999)
            akun.daftar(nama, "owl") { }
            assertTrue("akun $n", j.putar(20.0) { akun.pemain != null })
            Alat(app, akun) to RuangOnline(Alat(app, akun), j.soket(server)).also { it.buka() }
        }
        try {
            val ruang = orang.map { it.second }
            assertTrue("tersambung", j.putar(90.0) { ruang.all { it.sambungan == Sambungan.TERSAMBUNG } })
            ruang.forEach { it.cariLawan("tamu", "fox") }
            assertTrue("sekamar", j.putar(20.0) { ruang.all { it.room != null } })
            assertEquals(ruang[0].room!!.roomCode, ruang[1].room!!.roomCode)
            assertEquals("namanya dari akun, bukan dari HP", orang.map { it.first.akun.pemain!!.name }.toSet(), ruang[0].room!!.players.map { it.nickname }.toSet())
            val jempol = listOf(Jempol(ruang[0], 420), Jempol(ruang[1], 900))
            assertTrue("mulai sendiri", j.putar(15.0) { ruang.all { it.match != null } })
            assertTrue("selesai", j.putar(200.0, { ruang.forEach { it.maju(8f) }; jempol.forEach(Jempol::tekan) }) { ruang.all { it.hasil != null } })
            println("PING ${ruang.map { it.pingMs }} SELESAI ${ruang[0].hasil!!.durationMs / 1000} dtk, skor ${ruang[0].hasil!!.ranking.map { it.nickname to it.score }}")

            val juara = ruang[0].hasil!!.ranking.first().nickname
            var baris: com.pixelmatrix.game.akun.BarisPapan? = null
            for (coba in 1..8) {
                orang[0].first.akun.papan(com.pixelmatrix.game.data.Mode.ONLINE, false, 0) { b ->
                    baris = (b as? com.pixelmatrix.game.akun.Balasan.Sukses)?.isi?.rows?.find { it.name == juara }
                }
                if (j.putar(3.0) { baris != null }) break
            }
            assertEquals("satu kemenangan tercatat", 1, baris?.score)
        } finally {
            orang.forEach { (a, r) -> r.tutup(); a.akun.hapus { } }
            j.putar(15.0) { orang.all { it.first.akun.pemain == null } }
        }
        assertTrue("akun percobaannya terhapus", orang.all { it.first.akun.pemain == null })
    }
}
