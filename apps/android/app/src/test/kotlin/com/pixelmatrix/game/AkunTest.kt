package com.pixelmatrix.game

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pixelmatrix.engine.PixelKind
import com.pixelmatrix.game.akun.Akun
import com.pixelmatrix.game.akun.Balasan
import com.pixelmatrix.game.akun.LayarAkun
import com.pixelmatrix.game.akun.LayarPeringkat
import com.pixelmatrix.game.akun.OFFLINE
import com.pixelmatrix.game.akun.Posisi
import com.pixelmatrix.game.data.Mode
import com.pixelmatrix.game.data.Rekaman
import com.pixelmatrix.game.solo.Fase
import com.pixelmatrix.game.solo.LayarSolo
import com.pixelmatrix.game.solo.SesiSolo
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PIXEL_8)
class AkunTest {
    @get:Rule val aturan = createComposeRule()
    @get:Rule val map = TemporaryFolder()
    private val tiruan = MockWebServer()
    private val diminta = CopyOnWriteArrayList<Pair<String, String>>()
    /** Bagian sesudah tanda tanya dari tiap permintaan papan. */
    private val papanDiminta = CopyOnWriteArrayList<String>()
    private val tugas = LinkedBlockingQueue<Runnable>()
    @Volatile private var jawab: (String) -> Pair<Int, String> = { 200 to """{"ok":true}""" }
    private lateinit var akun: Akun
    private lateinit var alat: Alat

    @Before fun siapkan() {
        tiruan.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val jalur = request.url.encodedPath.removePrefix("/game/")
                diminta += jalur to (request.body?.utf8().orEmpty())
                if (jalur == "board") papanDiminta += request.url.query.orEmpty()
                assertEquals("ap-southeast-1", request.headers["x-region"])
                val (kode, isi) = jawab(jalur)
                return MockResponse.Builder().code(kode).body(isi).build()
            }
        }
        tiruan.start()
        akun = buka()
        alat = Alat(ApplicationProvider.getApplicationContext<Application>(), akun)
        alat.gudang.ubah { progresContoh() }
        alat.gudang.ubahSetelan { it.copy(nama = "Bimo") }
    }

    @After fun beres() { runCatching { tiruan.close() } }

    private fun buka(alamat: String = tiruan.url("/game").toString()) = Akun(File(map.root, "akun.json"), alamat, { tugas.put(it) })

    private fun tunggu(syarat: () -> Boolean) {
        val batas = System.currentTimeMillis() + 5_000
        while (!syarat()) {
            assertTrue("kelamaan", System.currentTimeMillis() < batas)
            tugas.poll(10, TimeUnit.MILLISECONDS)?.run()
        }
    }

    private fun daftar() {
        var hasil: Balasan<*>? = null
        akun.daftar("Bimo", "fox") { hasil = it }
        tunggu { hasil != null }
        assertTrue("$hasil", hasil is Balasan.Sukses)
    }

    private fun rekaman(hari: Long = 20_000, detak: Int = 500, mode: Mode = Mode.KLASIK) = Rekaman(mode, 7, hari, detak, listOf(30, 1, 40, 2))

    private val server: (String) -> Pair<Int, String> = { jalur ->
        when (jalur) {
            "signup", "login" -> 200 to """{"ok":true,"token":"pma_abc","player":{"id":"1","name":"Bimo","avatar":"fox","hasPassword":false}}"""
            "scores" -> 200 to """{"ok":true,"score":120,"period":"2026-W52","me":{"rank":4,"score":310}}"""
            "delete", "logout" -> 200 to """{"ok":true}"""
            else -> 404 to """{"ok":false,"error":"notFound"}"""
        }
    }

    /**
     * Ronde yang dimainkan di sini harus menghasilkan skor yang sama saat diputar
     * ulang oleh server. Catatannya disimpan di repo dan diperiksa
     * `packages/shared/src/engine/replay.test.ts` memakai engine server.
     *
     * Aturan mainnya berubah? Tulis ulang dengan -Dpm.tulis=ya.
     */
    @Test fun `catatan ronde dari HP sama dengan yang diperiksa server`() {
        val berkas = File("../../../packages/shared/src/engine/replay-android.json")
        val isi = buildJsonArray {
            for ((mode, seed, lanjut) in listOf(Triple(Mode.KLASIK, 11, 0), Triple(Mode.KLASIK, 12, 2), Triple(Mode.KILAT, 13, 0), Triple(Mode.HARIAN, null, 0))) {
                val s = SesiSolo(mode, alat, seedTetap = seed, hari = 20_500)
                main(s, 100 + (seed ?: 0), lanjut)
                val r = s.rekaman!!
                addJsonObject {
                    put("score", s.keadaan.score.score)
                    put("level", s.hasil!!.ronde.level)
                    putJsonObject("replay") {
                        put("mode", mode.name.lowercase()); if (r.tempo != 1) put("pace", r.tempo); put("seed", r.seed); put("day", r.hari); put("ticks", r.detak)
                        putJsonArray("actions") { r.aksi.forEach { add(JsonPrimitive(it)) } }
                    }
                }
            }
        }.joinToString(",\n", "[\n", "\n]\n") { it.toString() }
        if (System.getProperty("pm.tulis") != null) berkas.writeText(isi)
        assertEquals(Json.parseToJsonElement(berkas.readText()), Json.parseToJsonElement(isi))
    }

    /** Jari yang kadang meleset, di layar yang kecepatannya tidak rata. */
    private fun main(s: SesiSolo, benih: Int, lanjut: Int) {
        val acak = Random(benih)
        var sisaLanjut = lanjut
        var tunggu = 400f
        var salah = false
        // Server menolak reaksi yang mustahil untuk manusia, jadi pemain ini juga harus sempat melihat.
        var reaksi = 400f
        repeat(400_000) {
            if (s.fase == Fase.HASIL) {
                if (sisaLanjut-- <= 0 || s.bisaLanjut == null) return
                s.lanjutDariCheckpoint()
            }
            if (s.fase == Fase.PENJELASAN) s.tutupPenjelasan()
            val dt = acak.nextInt(6, 34).toFloat()
            s.maju(dt)
            tunggu -= dt
            if (s.fase != Fase.MAIN || tunggu > 0) return@repeat
            val p = s.pixels.firstOrNull { p ->
                if (s.umur(p) < reaksi) false
                else if (salah) p.kind == PixelKind.NORMAL && !s.tepat(p)
                else s.tepat(p)
            } ?: return@repeat
            s.sentuh(p.cell.row, p.cell.col)
            tunggu = acak.nextInt(260, 720).toFloat()
            salah = acak.nextFloat() < 0.05f
            reaksi = acak.nextInt(280, 620).toFloat()
        }
        error("rondenya tidak selesai")
    }

    @Test fun `ronde sebelum punya akun ikut terkirim begitu akunnya dibuat`() {
        jawab = server
        akun.catatRonde(rekaman(), 300)
        assertEquals(Posisi.TanpaAkun, akun.posisi)
        assertTrue(diminta.isEmpty())
        daftar()
        assertEquals("pma_abc", akun.kunci)
        tunggu { akun.posisi is Posisi.Dapat }
        assertEquals(Posisi.Dapat(4, 310), akun.posisi)
        assertEquals(false, akun.adaTertunda)
        val kirim = Json.parseToJsonElement(diminta.last { it.first == "scores" }.second).jsonObject["replay"]!!.jsonObject
        assertEquals("\"klasik\"", kirim["mode"].toString())
        assertEquals("[30,1,40,2]", kirim["actions"].toString())
    }

    @Test fun `tanpa internet skornya disimpan, yang terbaik saja, lalu menyusul setelah aplikasi dibuka lagi`() {
        jawab = server
        daftar()
        jawab = { 503 to "" }
        akun.catatRonde(rekaman(detak = 1), 300)
        tunggu { akun.posisi == Posisi.Nanti }
        akun.catatRonde(rekaman(detak = 2), 200)
        akun.catatRonde(rekaman(detak = 3, mode = Mode.KILAT), 50)
        tunggu { akun.posisi == Posisi.Nanti }
        Thread.sleep(200)
        val lama = diminta.size

        jawab = server
        akun = buka()
        assertEquals("Bimo", akun.pemain?.name)
        akun.kirimTertunda()
        tunggu { !akun.adaTertunda }
        val terkirim = diminta.drop(lama).filter { it.first == "scores" }.map { it.second }
        assertEquals(2, terkirim.size)
        assertTrue(terkirim[0].contains("\"ticks\":1,"))
        assertTrue(terkirim[1].contains("\"kilat\""))
    }

    @Test fun `setelah ronde terkirim, pemain tahu siapa yang harus disalip`() {
        jawab = { if (it == "board") 200 to isiPapan(12, 4) else server(it) }
        daftar()
        akun.catatRonde(rekaman(), 300)
        tunggu { (akun.posisi as? Posisi.Dapat)?.kejar != null }
        val p = akun.posisi as Posisi.Dapat
        assertEquals("SiKilat", p.kejar!!.nama)
        assertEquals(311, p.kejar!!.kurang)
        assertEquals(4, alat.gudang.progres.peringkatTerbaik)
        assertEquals(4, akun.peringkatTerbaik()!!.second.peringkat)
    }

    @Test fun `disalip selagi aplikasinya ditutup, sampai papannya dilihat`() {
        val sampai = System.currentTimeMillis() + 90_000_000
        var saya = 3
        jawab = { if (it == "board") 200 to isiPapan(12, saya, sampai = sampai) else server(it) }
        daftar()
        akun.catatRonde(rekaman(), 300)
        tunggu { akun.peringkatTerbaik() != null }
        assertEquals(false, akun.peringkatTerbaik()!!.second.turun)
        saya = 6
        akun.segarkanPeringkat(20_000)
        tunggu { akun.peringkatTerbaik()!!.second.peringkat == 6 }
        assertTrue(akun.peringkatTerbaik()!!.second.turun)
        // Dicek lagi tanpa perubahan: kabarnya belum dibaca, jadi tetap ada.
        akun.segarkanPeringkat(20_000, System.currentTimeMillis() + 700_000)
        val n = diminta.size
        tunggu { diminta.size > n || diminta.count { it.first == "board" } >= 3 }
        repeat(20) { tugas.poll(10, TimeUnit.MILLISECONDS)?.run() }
        assertTrue(akun.peringkatTerbaik()!!.second.turun)
        akun.peringkatDilihat(Mode.KLASIK)
        assertEquals(false, akun.peringkatTerbaik()!!.second.turun)
        assertNull("papan minggu lalu tidak dipajang lagi", akun.peringkatTerbaik(sampai + 1))
    }

    @Test fun `diperbarui dari 1_3_0 - papan Klasik mulai dari nol, ronde lama yang tertunda tetap sampai ke papannya`() {
        val sampai = System.currentTimeMillis() + 90_000_000
        // Persis bentuk yang ditulis 1.3.0: belum ada `tempo` maupun `musim`.
        File(map.root, "akun.json").writeText(
            """{"kunci":"pma_abc","pemain":{"id":"1","name":"Bimo","avatar":"fox"},
              "antre":[{"rekaman":{"mode":"KLASIK","seed":7,"hari":20000,"detak":500,"aksi":[30,1]},"skor":90}],
              "peringkat":{"KLASIK":{"peringkat":1,"sampai":$sampai},"KILAT":{"peringkat":4,"sampai":$sampai}}}""",
        )
        jawab = { if (it == "board") 200 to isiPapan(12, 3, sampai = sampai) else server(it) }
        akun = buka()
        assertNull(akun.peringkatDi(Mode.KLASIK))
        assertEquals(4, akun.peringkatDi(Mode.KILAT))

        // Ronde tempo baru tidak menggusur ronde lama yang belum terkirim: papannya beda.
        akun.catatRonde(rekaman().copy(tempo = 2), 300)
        tunggu { !akun.adaTertunda && akun.peringkatDi(Mode.KLASIK) != null }
        val (lama, baru) = diminta.filter { it.first == "scores" }.map { it.second }
        assertTrue(lama, "pace" !in lama)
        assertTrue(baru, "\"pace\":2" in baru)
        assertEquals("mode=klasik&pace=2", papanDiminta.first())

        // Sekali saja: peringkat baru tidak ikut hilang saat aplikasinya dibuka lagi.
        tunggu { "\"musim\":2" in File(map.root, "akun.json").readText() && "KLASIK" in File(map.root, "akun.json").readText().substringAfter("peringkat") }
        assertEquals(3, buka().peringkatDi(Mode.KLASIK))
    }

    @Test fun `ronde yang ditolak dibuang, bukan dikirim terus`() {
        jawab = server
        daftar()
        jawab = { 400 to """{"ok":false,"error":"tooFast"}""" }
        akun.catatRonde(rekaman(), 300)
        tunggu { !akun.adaTertunda }
        assertNull(akun.posisi)
    }

    @Test fun `akun yang dihapus dari HP lain kembali jadi tamu`() {
        jawab = server
        daftar()
        jawab = { 401 to """{"ok":false,"error":"signedOut"}""" }
        var hasil: Balasan<*>? = null
        akun.ubah("Bima", "cat") { hasil = it }
        tunggu { hasil != null }
        assertEquals("signedOut", (hasil as Balasan.Gagal).kode)
        assertNull(akun.kunci)
        assertNull(akun.pemain)
    }

    @Test fun `server mati dibedakan dari nama yang ditolak`() {
        var hasil: Balasan<*>? = null
        buka("http://127.0.0.1:9").daftar("Bimo", "fox") { hasil = it }
        tunggu { hasil != null }
        assertEquals(OFFLINE, (hasil as Balasan.Gagal).kode)
        hasil = null
        jawab = { 409 to """{"ok":false,"error":"nameTaken"}""" }
        akun.daftar("Bimo", "fox") { hasil = it }
        tunggu { hasil != null }
        assertEquals("nameTaken", (hasil as Balasan.Gagal).kode)
    }

    /**
     * Layanan akun yang sungguhan, dari daftar sampai hapus akun:
     *
     *   ./gradlew :app:testDebugUnitTest --tests '*AkunTest*sungguhan*' -Dpm.akun=ya
     */
    @Test fun `layanan sungguhan menerima ronde dari HP`() {
        assumeTrue("butuh -Dpm.akun", System.getProperty("pm.akun") != null)
        akun = Akun(File(map.root, "asli.json"), BuildConfig.AKUN, { tugas.put(it) })
        alat = Alat(ApplicationProvider.getApplicationContext<Application>(), akun)
        fun <T> balasan(minta: ((Balasan<T>) -> Unit) -> Unit): T {
            var b: Balasan<T>? = null
            minta { b = it }
            val batas = System.currentTimeMillis() + 25_000
            while (b == null && System.currentTimeMillis() < batas) tugas.poll(10, TimeUnit.MILLISECONDS)?.run()
            return (b as? Balasan.Sukses<T> ?: error("$b")).isi
        }
        val nama = "uji_" + Random.nextInt(100_000, 999_999)
        balasan { akun.daftar(nama, "owl", it) }
        try {
            for (mode in listOf(Mode.KLASIK, Mode.HARIAN, Mode.KILAT)) {
                val s = SesiSolo(mode, alat)
                main(s, 7, 0)
                val batas = System.currentTimeMillis() + 25_000
                while (akun.posisi !is Posisi.Dapat && System.currentTimeMillis() < batas) tugas.poll(10, TimeUnit.MILLISECONDS)?.run()
                assertEquals("$mode", s.keadaan.score.score, (akun.posisi as? Posisi.Dapat)?.terbaik)
                val papan = balasan { akun.papan(mode, false, com.pixelmatrix.game.data.hariIni(), it) }
                assertEquals(nama, papan.rows.single { it.you }.name)
                assertEquals(s.keadaan.score.score, papan.me?.score)
            }
            assertTrue(balasan { akun.pasangSandi("sementara-1", it) }.hasPassword)
            akun.keluar()
            assertNull(akun.kunci)
            assertEquals("owl", balasan { akun.masuk(nama, "sementara-1", it) }.avatar)
        } finally {
            balasan { akun.hapus(it) }
        }
        assertNull(akun.pemain)
    }

    // ------------------------------------------------------------ tampilan

    private fun isiPapan(jumlah: Int, saya: Int, online: Boolean = false, sampai: Long = System.currentTimeMillis() + 190_000_000): String {
        val nama = listOf("Naya", "raka_12", "SiKilat", "Dimas", "putri_a", "JempolSakti", "Wahyu", "zaki99", "Laras", "Bagas_K", "mimi", "Fajar")
        val hewan = listOf("cat", "dragon", "bee", "lion", "unicorn", "octopus", "robot", "shark", "panda", "dog", "frog", "owl")
        val baris = (1..jumlah).joinToString(",") { i ->
            val aku = i == saya
            """{"rank":$i,"name":"${if (aku) "Bimo" else nama[i - 1]}","avatar":"${if (aku) "fox" else hewan[i - 1]}","score":${if (online) 14 - i else 5200 - i * 310},"you":$aku}"""
        }
        val me = if (saya > 0) """{"rank":$saya,"score":${if (saya > jumlah) 840 else 5200 - saya * 310}}""" else "null"
        return """{"ok":true,"mode":"klasik","period":"x","endsAt":$sampai,"total":60,"rows":[$baris],"me":$me}"""
    }

    private fun potretPapan(nama: String, mode: Mode, isi: Pair<Int, String>) {
        jawab = { if (it.startsWith("board")) isi else server(it) }
        aturan.mainClock.autoAdvance = false
        aturan.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalAlat provides alat, com.pixelmatrix.game.tema.LocalTema provides alat.gudang.setelan.tema) {
                com.pixelmatrix.game.komponen.LatarMatriks { LayarPeringkat(mode, {}, {}, {}) }
            }
        }
        aturan.mainClock.advanceTimeBy(200)
        tunggu { diminta.any { it.first == "board" } }
        repeat(30) { tugas.poll(10, TimeUnit.MILLISECONDS)?.run() }
        aturan.mainClock.advanceTimeBy(2500)
        aturan.potretSaja(nama)
    }

    @Test fun papanPenuh() { jawab = server; daftar(); potretPapan("papan-penuh", Mode.KLASIK, 200 to isiPapan(12, 4)) }
    @Test @Config(qualifiers = HP_KECIL) fun papanJauh() { jawab = server; daftar(); potretPapan("papan-jauh-kecil", Mode.KILAT, 200 to isiPapan(12, 57)) }
    @Test fun papanKrem() { jawab = server; daftar(); alat.gudang.ubahSetelan { it.copy(tema = com.pixelmatrix.game.tema.Tema.KREM) }; potretPapan("papan-krem", Mode.KLASIK, 200 to isiPapan(12, 1)) }
    @Test fun papanTamu() = potretPapan("papan-tamu", Mode.ONLINE, 200 to isiPapan(3, 0, true))
    @Test fun papanKosong() = potretPapan("papan-kosong", Mode.HARIAN, 200 to isiPapan(0, 0))
    @Test fun papanOffline() = potretPapan("papan-offline", Mode.KLASIK, 503 to "")

    @Test fun akunBaru() = aturan.potret("akun-baru", alat, 900) { LayarAkun({}) }
    @Test @Config(qualifiers = HP_KECIL) fun akunBaruKecil() = aturan.potret("akun-baru-kecil", alat, 900) { LayarAkun({}) }
    @Test fun akunProfil() { jawab = server; daftar(); aturan.potret("akun-profil", alat, 900) { LayarAkun({}) } }

    @Test @Config(qualifiers = HP_KECIL) fun berandaBerakun() { jawab = server; daftar(); jawab = { 200 to isiPapan(12, 5) }; akun.papan(Mode.KLASIK, false, 0) {}; akun.papan(Mode.KILAT, false, 0) {}; tunggu { akun.peringkatDi(Mode.KLASIK) == 5 && akun.peringkatDi(Mode.KILAT) == 5 }; aturan.potret("beranda-akun-kecil", alat, 900) { com.pixelmatrix.game.layar.LayarBeranda {} } }

    @Test fun hasilDenganPeringkat() {
        hasilDi(4, "hasil-peringkat")
    }

    @Test @Config(qualifiers = HP_KECIL) fun hasilDiHpKecil() = hasilDi(4, "hasil-kecil")
    @Test fun hasilNaikPodium() = hasilDi(2, "hasil-podium")

    private fun hasilDi(peringkat: Int, nama: String) {
        jawab = { if (it == "board") 200 to isiPapan(12, peringkat) else server(it) }
        daftar()
        alat.gudang.ubah { it.copy(peringkatTerbaik = 0) }
        val s = SesiSolo(Mode.KILAT, alat, seedTetap = 5)
        s.mainkan(90f) { it.fase == Fase.HASIL }
        assertNotNull(s.hasil)
        tunggu { (akun.posisi as? Posisi.Dapat)?.kejar != null }
        aturan.potret(nama, alat, 2500, true) { LayarSolo(Mode.KILAT, {}, s) }
    }

    @Test fun hasilTanpaAkun() {
        val s = SesiSolo(Mode.KILAT, alat, seedTetap = 6)
        s.mainkan(90f) { it.fase == Fase.HASIL }
        aturan.potret("hasil-tanpa-akun", alat, 2500, true) { LayarSolo(Mode.KILAT, {}, s) }
    }
}
