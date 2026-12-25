package com.pixelmatrix.game

import androidx.compose.ui.test.junit4.createComposeRule
import com.pixelmatrix.game.toko.TokoUji
import com.pixelmatrix.game.toko.Produk
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pixelmatrix.game.online.Kabar
import com.pixelmatrix.game.emot.Emot
import com.pixelmatrix.game.emot.PilihanEmot
import com.pixelmatrix.game.emot.SuaraMuka
import com.pixelmatrix.game.online.LayarOnline
import com.pixelmatrix.game.online.RuangOnline
import com.pixelmatrix.game.online.Sambungan
import com.pixelmatrix.game.online.SetelanRoom
import com.pixelmatrix.game.online.kabar
import com.pixelmatrix.game.tema.Tema
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread
import kotlinx.serialization.json.Json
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

/** Jaringan HP yang bisa dijelekkan: isinya diteruskan setelah [tundaMs], atau ditahan selama [macet]. */
private class JaringanJelek(tujuan: String) {
    @Volatile var tundaMs = 0L
    @Volatile var macet = false
    private val ke = URI(tujuan).let { InetSocketAddress(it.host, it.port) }
    private val pintu = ServerSocket(0)
    val alamat = "http://localhost:${pintu.localPort}"

    init {
        thread(isDaemon = true) {
            while (!pintu.isClosed) {
                val a = runCatching { pintu.accept() }.getOrNull() ?: break
                val b = Socket().apply { connect(ke) }
                alir(a, b); alir(b, a)
            }
        }
    }

    private fun alir(dari: Socket, ke: Socket) {
        val antre = LinkedBlockingQueue<Pair<Long, ByteArray>>()
        thread(isDaemon = true) {
            val bak = ByteArray(16_384)
            runCatching { while (true) { val n = dari.getInputStream().read(bak); if (n < 0) break; antre.put(System.currentTimeMillis() to bak.copyOf(n)) } }
            antre.put(0L to ByteArray(0))
        }
        thread(isDaemon = true) {
            runCatching {
                while (true) {
                    val (tiba, isi) = antre.take()
                    if (isi.isEmpty()) break
                    while (macet || System.currentTimeMillis() < tiba + tundaMs) Thread.sleep(5)
                    ke.getOutputStream().run { write(isi); flush() }
                }
            }
            runCatching { ke.close() }
        }
    }

    fun tutup() = pintu.close()
}

/** Ping, lag, AFK, putus, dan mati tiap pemain, seperti yang dilihat lawannya. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PIXEL_8)
class KabarTest {
    @get:Rule val aturan = createComposeRule()
    private lateinit var alat: Alat
    private val server: String get() = System.getProperty("pm.server").orEmpty()

    @Before fun siapkan() {
        assumeTrue("butuh -Dpm.server", server.isNotEmpty())
        alat = alatUji()
        alat.gudang.ubahSetelan { it.copy(nama = "Bimo", tema = Tema.NILA) }
    }

    private fun masuk(j: Jalur, alamat: String = server): RuangOnline = RuangOnline(alat, j.soket(alamat)).also { r ->
        r.buka()
        assertTrue("tersambung", j.putar(10.0) { r.sambungan == Sambungan.TERSAMBUNG })
    }

    @Test
    fun `lawan yang lag, putus, AFK, dan keluar terlihat berbeda`() {
        val j = Jalur()
        val jelek = JaringanJelek(server)
        val a = masuk(j)
        val b = masuk(j, jelek.alamat)
        val c = masuk(j)
        a.buatRoom("Bimo", "fox", SetelanRoom(4, 2500, 300))
        assertTrue(j.putar(5.0) { a.room != null })
        b.gabung(a.room!!.roomCode, "Naya", "cat"); c.gabung(a.room!!.roomCode, "Raka", "owl")
        assertTrue(j.putar(5.0) { a.room!!.players.size == 3 && b.room != null && c.room != null })

        // Di lobby pun sudah terlihat kalau ada yang meninggalkan aplikasinya.
        c.ditinggal(true)
        assertTrue("ditinggal di lobby", j.putar(3.0) { a.room!!.players.any { it.nickname == "Raka" && it.away } })
        c.ditinggal(false)
        assertTrue(j.putar(3.0) { a.room!!.players.none { it.away } })

        b.siap(true); c.siap(true)
        assertTrue(j.putar(5.0) { a.room!!.players.count { it.isReady } == 2 })
        a.mulai()
        assertTrue("mulai", j.putar(12.0) { a.match?.papanSkor?.size == 3 })

        val jempol = mutableListOf(Jempol(a, 900), Jempol(b, 1100), Jempol(c, 1300))
        val putar = { s: Double, sampai: () -> Boolean -> j.putar(s, { listOf(a, b, c).forEach { it.maju(8f) }; jempol.forEach(Jempol::tekan) }, sampai) }
        fun baris(nama: String) = a.match!!.papanSkor.first { it.nickname == nama }
        fun lama(apa: String, batas: Double, sampai: () -> Boolean) {
            val t = System.currentTimeMillis()
            assertTrue("$apa: ${a.match!!.papanSkor.map { it.nickname to (it.kabar() ?: it.latencyMs) }}", putar(batas, sampai))
            println("KABAR $apa setelah ${(System.currentTimeMillis() - t) / 100 / 10.0} dtk")
        }

        putar(4.0) { false }
        assertEquals("semuanya main dan sehat", listOf(null, null, null), a.match!!.papanSkor.map { it.kabar() })
        assertTrue("pingnya terukur", a.match!!.papanSkor.all { it.latencyMs != null })

        jelek.tundaMs = 300
        lama("ping tinggi terbaca lag", 6.0) { baris("Naya").kabar() == Kabar.LAG }
        assertTrue(baris("Naya").latencyMs!! > 100)
        jelek.tundaMs = 0
        lama("pulih dari ping tinggi", 6.0) { baris("Naya").kabar() == null }

        jelek.macet = true
        lama("HP yang macet tahu sinyalnya sendiri tersendat", 3.0) { b.tersendat }
        lama("sinyal hilang terbaca lag dulu", 6.0) { baris("Naya").kabar() == Kabar.LAG }
        lama("lalu putus", 8.0) { baris("Naya").kabar() == Kabar.PUTUS }
        assertEquals("yang lain tidak ikut kena", null, baris("Raka").kabar())
        jelek.macet = false
        lama("pulih dari sinyal hilang", 12.0) { baris("Naya").kabar() == null && !b.tersendat }

        c.ditinggal(true)
        lama("pindah aplikasi terbaca AFK", 2.0) { baris("Raka").kabar() == Kabar.AFK }
        c.ditinggal(false)
        lama("kembali ke aplikasi", 2.0) { baris("Raka").kabar() == null }
        jempol.removeAll { it.r === c }
        lama("berhenti mengetuk terbaca AFK", 16.0) { baris("Raka").kabar() == Kabar.AFK }
        c.keluarRoom()
        lama("keluar", 2.0) { baris("Raka").kabar() == Kabar.KELUAR }
        a.tutup(); b.tutup(); c.tutup(); jelek.tutup()
    }

    @Test
    fun `mengobrol di lobby sebelum match mulai`() {
        val j = Jalur()
        val a = masuk(j)
        val b = masuk(j)
        a.buatRoom("Bimo", "fox", SetelanRoom(4, 1000, 90))
        assertTrue(j.putar(5.0) { a.room != null })
        var kabar: String? = "belum dijawab"
        a.kirimChat("ada orang?") { kabar = it }
        assertTrue("sendirian belum bisa", j.putar(3.0) { kabar == "NOT_ENOUGH_PLAYERS" })

        b.gabung(a.room!!.roomCode, "Naya", "cat")
        assertTrue(j.putar(5.0) { a.room!!.players.size == 2 && b.room != null })
        a.kirimChat("gas, main 3 ronde ya") { kabar = it }
        assertTrue(j.putar(3.0) { kabar == null && b.chat.size == 1 && a.chat.size == 1 })
        assertEquals("gas, main 3 ronde ya", b.chat.single().text)
        assertEquals("Bimo", b.gelembung[a.saya]?.nickname)
        assertTrue("pesan sendiri tidak jadi gelembung", a.gelembung.isEmpty())
        b.kirimChat("siap goblok") { kabar = it }
        assertTrue(j.putar(3.0) { a.chat.size == 2 })
        assertEquals("siap g*****", a.chat.last().text)

        // Yang datang belakangan ikut melihat obrolan yang sudah lewat.
        val c = masuk(j)
        c.gabung(a.room!!.roomCode, "Raka", "owl")
        assertTrue(j.putar(5.0) { c.room != null })
        assertEquals(2, c.chat.size)

        var terlapor: Boolean? = null
        b.laporkan(b.chat.last()) { terlapor = it }
        assertTrue("pesan sendiri tidak bisa dilaporkan", j.putar(3.0) { terlapor == false })
        repeat(8) { b.kirimChat("spam $it") { k -> kabar = k } }
        assertTrue("banjir pesan ditahan", j.putar(3.0) { kabar == "RATE_LIMITED" })

        b.siap(true); c.siap(true)
        j.putar(1.0) { a.room!!.players.count { it.isReady } == 2 }
        a.mulai()
        assertTrue(j.putar(12.0) { a.pixels.isNotEmpty() })
        a.kirimChat("eh") { kabar = it }
        assertTrue("selama match ditutup", j.putar(3.0) { kabar == "GAME_IN_PROGRESS" })
        a.keluarRoom()
        assertTrue("obrolannya tidak ikut ke room berikutnya", a.chat.isEmpty())
        a.tutup(); b.tutup(); c.tutup()
    }

    @Test
    fun `emot dan muka sendiri sampai ke teman seroom`() {
        val toko = alat.toko as TokoUji
        toko.beli(Produk.EMOT_WAJAH)
        alat.emot.simpan(mukaUji("4-panjang").bersuara(SuaraMuka.CEWEK))
        alat.emot.pasangWajah()
        try {
            val j = Jalur()
            val a = masuk(j)
            val b = masuk(j)
            a.buatRoom("Bimo", "fox", SetelanRoom(4, 1000, 90))
            assertTrue(j.putar(5.0) { a.room != null })
            j.putar(0.3) { false }
            b.gabung(a.room!!.roomCode, "Naya", "cat")
            assertTrue("yang baru masuk langsung dapat muka yang sudah ada", j.putar(5.0) { b.wajahTeman[a.saya] == alat.emot.muka })
            assertTrue("yang sudah di dalam dikabari", j.putar(5.0) { a.wajahTeman[b.saya] == alat.emot.muka })
            assertEquals(null, a.wajahTeman[a.saya])

            var terlapor: Boolean? = null
            a.laporkanWajah(b.saya!!) { terlapor = it }
            // Server lokal tidak punya tempat menyimpan laporan, jadi jawabannya "gagal"; yang
            // berhasil dites di sisi server. Di sini cukup: tombolnya selalu dapat jawaban.
            assertTrue("laporannya dijawab", j.putar(10.0) { terlapor != null })

            a.kirimEmot(PilihanEmot(Emot.LEDEK, true))
            assertFalse("di lobby belum ada emot", j.putar(0.6) { b.emot.isNotEmpty() })
            b.siap(true)
            j.putar(1.0) { a.room!!.players.count { it.isReady } == 1 }
            a.mulai()
            assertTrue(j.putar(12.0) { a.pixels.isNotEmpty() && b.match != null })
            a.kirimEmot(PilihanEmot(Emot.LEDEK, true))
            assertTrue("di tengah match sampai ke dua-duanya", j.putar(3.0) { b.emot[a.saya]?.muka == alat.emot.muka && a.emot[a.saya]?.muka != null })
            assertEquals("emotku di kanan, emot lawan dari kiri", 3 to 0, a.emot[a.saya]!!.tempat to b.emot[a.saya]!!.tempat)

            a.bisukan(b.saya!!, "Naya")
            b.kirimEmot(PilihanEmot(Emot.NGAMUK, true))
            assertTrue(j.putar(3.0) { b.emot[b.saya] != null })
            assertFalse("yang dibisukan tidak muncul lagi", j.putar(0.5) { b.saya in a.emot })
            alat.gudang.ubahSetelan { it.copy(emotLawan = false) }
            b.emot.clear()
            j.putar(2.1) { false }
            a.kirimEmot(PilihanEmot(Emot.API))
            assertTrue("emot sendiri tetap terlihat", j.putar(3.0) { a.emot[a.saya]?.emot == Emot.API })
            assertFalse("emot orang lain dimatikan di setelan", j.putar(0.5) { a.saya in b.emot })

            b.keluarRoom()
            assertTrue("mukanya ikut hilang", j.putar(5.0) { a.wajahTeman.isEmpty() })
            a.tutup(); b.tutup()
        } finally {
            alat.gudang.ubahSetelan { it.copy(emotLawan = true, emot = emptyList()) }
            toko.kosongkan(); alat.emot.hapus()
        }
    }

    // ------------------------------------------------------------ tampilan

    private data class Orang(val nama: String, val avatar: String, val skor: Int, val ping: Int? = 40, val kabar: String = "ok", val tim: String? = null, val beku: Int = 0, val mati: Boolean = false, val putus: Boolean = false, val bot: Boolean = false)

    private fun skor(o: Orang) = """{"playerId":"${o.nama}","nickname":"${o.nama}","avatar":"${o.avatar}","score":${o.skor},"combo":0,"lives":3,"frozenMs":${o.beku},"knockouts":0,"eliminated":${o.mati},"connected":${!o.putus},"latencyMs":${o.ping},"presence":"${o.kabar}","fairDelayMs":0,"bot":${if (o.bot) "\"easy\"" else null},"team":${o.tim?.let { "\"$it\"" }}}"""

    /** Match palsu di atas koneksi sungguhan: keadaannya persis seperti kiriman server. */
    private fun adegan(j: Jalur, orang: List<Orang>, lobby: Boolean = false): RuangOnline {
        val r = masuk(j)
        val tim = orang.any { it.tim != null }
        fun kirim(nama: String, isi: String) = r.kejadian(nama, Json.parseToJsonElement(isi), null)
        val pemain = orang.mapIndexed { i, o ->
            """{"id":"${o.nama}","nickname":"${o.nama}","avatar":"${o.avatar}","isHost":${i == 0},"isReady":${i % 2 == 1},"score":0,"combo":0,"connected":${!o.putus},"latencyMs":${o.ping},"away":${o.kabar == "afk"},"bot":${if (o.bot) "\"easy\"" else null},"team":${o.tim?.let { "\"$it\"" }}}"""
        }
        val room = """{"roomCode":"PIXEL7","hostId":"${orang[0].nama}","players":$pemain,"settings":{"maxPlayers":8,"targetScore":1500,"timeLimitSec":300,"teamMode":"${if (tim) "teams" else "ffa"}"},"status":"${if (lobby) "waiting" else "playing"}"}"""
        r.cariLawan("Bimo", "fox")
        kirim("queue:matched", """{"roomCode":"PIXEL7","playerId":"Bimo","roomState":$room,"sessionKey":"x","chat":[]}""")
        if (lobby) return r
        kirim("game:started", """{"targetColors":["blue"],"targetScore":1500,"timeLimitSec":300,"level":3,"gridSize":${if (orang.size > 4) 10 else 8}}""")
        listOf("blue" to (2 to 1), "red" to (4 to 5), "blue" to (6 to 3), "green" to (1 to 6)).forEachIndexed { i, (w, s) ->
            kirim("game:pixelSpawned", """{"pixel":{"id":"p$i","cell":{"row":${s.first},"col":${s.second}},"color":"$w","kind":"normal","spawnedAtMs":0,"lifetimeMs":3000}}""")
        }
        val regu = if (!tim) "[]" else listOf("a", "b").map { t -> """{"team":"$t","score":${orang.filter { it.tim == t }.sumOf { it.skor }},"lives":9,"maxLives":12,"targetScore":6000,"frozenMs":0,"knockouts":0,"eliminated":false}""" }.toString()
        kirim("game:tick", """{"remainingMs":184000,"level":3,"levelFraction":0.4,"levelRemainingMs":9000,"chaos":null,"scoreboard":${orang.map(::skor)},"teams":$regu,"targetColors":["blue"],"stroopInk":null,"targetImminent":false}""")
        assertNotNull(r.match)
        return r
    }

    private val berempat = listOf(
        Orang("Bimo", "fox", 940, 38), Orang("Naya", "cat", 1120, 143), Orang("Raka", "owl", 610, 620, "lag"), Orang("Sinta", "panda", 280, 55, "afk"),
    )
    private val berdelapan = listOf(
        Orang("Bimo", "fox", 940, 38), Orang("Naya", "cat", 1120, 212), Orang("Raka", "owl", 1010, 620, "lag"), Orang("Bot 1", "robot", 990, null, bot = true),
        Orang("Sinta", "panda", 280, 55, "afk"), Orang("Dewi", "bee", 410, 80, beku = 3400), Orang("Fajar", "lion", 350, null, "offline", putus = true), Orang("Tono", "dino", 120, 44, mati = true),
    )

    private fun obrolan(r: RuangOnline) {
        listOf("Naya" to "cat" to "halo semua", "Naya" to "cat" to "tungguin Raka dulu ya, dia lagi ganti wifi", "Bimo" to "fox" to "oke siap", "Raka" to "owl" to "udah, gas!").forEachIndexed { i, (siapa, isi) ->
            r.kejadian("chat:message", Json.parseToJsonElement("""{"id":"c$i","playerId":"${siapa.first}","nickname":"${siapa.first}","avatar":"${siapa.second}","text":"$isi","at":0}"""), null)
        }
    }

    private fun potret(nama: String, orang: List<Orang>, tema: Tema = Tema.NILA, lobby: Boolean = false, chat: Boolean = false, emot: List<Triple<String, Emot, String?>> = emptyList(), hasil: Boolean = false, sesudah: () -> Unit = {}) {
        val j = Jalur()
        alat.gudang.ubahSetelan { it.copy(tema = tema) }
        val r = adegan(j, orang, lobby)
        if (chat) obrolan(r)
        fun kirim(nama: String, isi: String) = r.kejadian(nama, Json.parseToJsonElement(isi), null)
        for ((siapa, _, muka) in emot) if (muka != null) kirim("player:face", """{"playerId":"$siapa","face":"${mukaUji(muka).teks()}"}""")
        aturan.potret("$nama-awal", alat, 1200, !lobby) { LayarOnline({}, ruangAwal = r) }
        if (hasil) {
            val urut = orang.sortedByDescending { it.skor }.mapIndexed { i, o -> """{"playerId":"${o.nama}","nickname":"${o.nama}","avatar":"${o.avatar}","score":${o.skor},"rank":${i + 1},"accuracy":0.9,"bestCombo":12,"eliminated":false}""" }
            kirim("game:ended", """{"ranking":$urut,"teams":[],"reason":"timeUp","durationMs":180000}""")
            aturan.mainClock.advanceTimeBy(900)
        }
        for ((siapa, e, muka) in emot) if (!lobby) kirim("match:emote", """{"playerId":"$siapa","emote":"${e.id}","face":${muka != null}}""")
        aturan.mainClock.advanceTimeBy(820)
        aturan.potretSaja(nama)
        sesudah()
        r.tutup()
    }

    private val emotBerempat = listOf(Triple("Naya", Emot.LEDEK, "2-hijab"), Triple("Raka", Emot.NGAKAK, "1-pendek"), Triple("Bimo", Emot.JEMPOL, null))
    @Test fun gambarEmotMatch() = potret("emot-match", berempat.take(3), emot = emotBerempat)
    @Test @Config(qualifiers = HP_KECIL) fun gambarEmotMatchKecil() = potret("emot-match-kecil", berdelapan, emot = emotBerempat + Triple("Bot 1", Emot.BADUT, null)) {
        aturan.onNodeWithContentDescription("Buka emot").performClick()
        aturan.mainClock.advanceTimeBy(500)
        aturan.potretSaja("emot-match-kecil-buka")
    }
    @Test fun gambarEmotHasil() = potret("emot-hasil", berempat, Tema.KREM, emot = emotBerempat, hasil = true)
    @Test fun gambarWajahLobby() = potret("emot-lobby", berempat.take(3), lobby = true, emot = emotBerempat.take(2)) {
        aturan.onNodeWithContentDescription("Muka Naya").performClick()
        aturan.mainClock.advanceTimeBy(900)
        aturan.potretSaja("emot-lapor")
    }

    @Test fun gambarBerempat() = potret("kabar-4", berempat)
    @Test @Config(qualifiers = HP_KECIL) fun gambarBerdelapanKecil() = potret("kabar-8-kecil", berdelapan)
    @Test fun gambarBerdelapanTerang() = potret("kabar-8-terang", berdelapan, Tema.KREM)
    @Test fun gambarTim() = potret("kabar-tim", berdelapan.mapIndexed { i, o -> o.copy(tim = if (i % 2 == 0) "a" else "b", mati = false) })
    @Test @Config(qualifiers = HP_KECIL) fun gambarTimKecil() = potret("kabar-tim-kecil", berdelapan.mapIndexed { i, o -> o.copy(tim = if (i % 2 == 0) "a" else "b", mati = false) })
    @Test fun gambarLobby() = potret("kabar-lobby", berempat + berdelapan[3] + berdelapan[6], lobby = true)
    @Test @Config(qualifiers = "in-w411dp-h1300dp-420dpi") fun gambarObrolan() {
        potret("chat-lobby", berempat.take(3), lobby = true, chat = true)
        aturan.onAllNodesWithText("udah, gas!").onLast().performClick()
        aturan.mainClock.advanceTimeBy(900)
        aturan.potretSaja("chat-pesan")
    }
    @Test @Config(qualifiers = "in-w320dp-h1200dp-320dpi") fun gambarObrolanKecil() = potret("chat-lobby-kecil", berempat.take(3), Tema.KREM, lobby = true, chat = true)
    @Test @Config(qualifiers = "en-w320dp-h568dp-320dpi") fun gambarInggrisKecil() = potret("kabar-8-inggris", berdelapan)
    @Test fun gambarSendiri() = potret("chat-sendiri", berempat.take(1), lobby = true)
}
