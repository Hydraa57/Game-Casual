package com.pixelmatrix.game

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pixelmatrix.game.data.Mode
import com.pixelmatrix.game.data.Pencatat
import com.pixelmatrix.game.data.Progres
import com.pixelmatrix.game.data.Ronde
import com.pixelmatrix.game.emot.Emot
import com.pixelmatrix.game.emot.Foto
import com.pixelmatrix.game.emot.FotoMuka
import com.pixelmatrix.game.emot.LetakFoto
import com.pixelmatrix.game.emot.MukaPixel
import com.pixelmatrix.game.emot.PelukisEmot
import com.pixelmatrix.game.emot.PilihanEmot
import com.pixelmatrix.game.emot.SuaraMuka
import com.pixelmatrix.game.komponen.Halaman
import com.pixelmatrix.game.komponen.LatarMatriks
import com.pixelmatrix.game.layar.LayarKoleksi
import com.pixelmatrix.game.layar.LayarWajah
import com.pixelmatrix.game.layar.Pengepas
import com.pixelmatrix.game.layar.TabKoleksi
import com.pixelmatrix.game.suara.LAJU
import com.pixelmatrix.game.suara.Sampel
import com.pixelmatrix.game.suara.SuaraEmot
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.Tema
import com.pixelmatrix.game.toko.Produk
import com.pixelmatrix.game.toko.TokoUji
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PIXEL_8)
class EmotTest {
    @get:Rule val aturan = createComposeRule()

    private fun simpan(b: Bitmap, nama: String) {
        File("build/potret").mkdirs()
        File("build/potret/$nama.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun lembar(emot: List<Emot>, muka: MukaPixel?, waktu: List<Float>, s: Int = 150): Bitmap {
        val j = 14
        val b = Bitmap.createBitmap(waktu.size * (s + j) + j, emot.size * (s + j) + j, Bitmap.Config.ARGB_8888)
        val k = Canvas(b)
        k.drawColor(0xFF4B2E91.toInt())
        emot.forEachIndexed { y, e -> waktu.forEachIndexed { x, t -> PelukisEmot.lukis(k, e, muka, t, j + x * (s + j).toFloat(), j + y * (s + j).toFloat(), s.toFloat()) } }
        return b
    }

    @Test fun lembarEmot() {
        val waktu = listOf(0.1f, 0.3f, 0.55f, 0.8f, 1.1f, 1.45f, 1.9f)
        simpan(lembar(Emot.entries.take(8), null, waktu), "emot-1")
        simpan(lembar(Emot.entries.drop(8), null, waktu), "emot-2")
    }

    /** Tiap emot berbunyi, tidak pecah, dan selesai sebelum gambarnya hilang. */
    @Test fun semuaEmotBersuara() {
        val aset = ApplicationProvider.getApplicationContext<Application>().assets
        val suara = SuaraEmot(aset.open("suara/emot.bin"), aset.open("suara/sampel.bin").use(Sampel::baca))
        File("build/suara").mkdirs()
        for (e in Emot.entries) for (s in listOf(null) + if (e.bisaWajah) SuaraMuka.entries else emptyList()) {
            val b = suara.ambil(e, s)
            val nama = "${e.id} ${s ?: "piko"}"
            val puncak = b.data.maxOf { abs(it) }
            assertTrue("$nama ${b.detik} detik", b.detik in 0.4f..Emot.LAMA)
            assertTrue("$nama puncaknya $puncak", puncak in 0.35f..1.05f)
            if (s != null) assertNotNull("mulutnya harus ikut suara", suara.mulut(e, s))
            val laju = (LAJU * b.laju).toInt()
            java.nio.ByteBuffer.allocate(4 + b.data.size * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(laju)
                .also { k -> b.data.forEach(k::putFloat) }.array().let { File("build/suara/${nama.replace(' ', '-').lowercase()}.f32").writeBytes(it) }
        }
        assertNotSame(suara.ambil(Emot.NGAKAK, SuaraMuka.COWOK), suara.ambil(Emot.NGAKAK, SuaraMuka.CEWEK))
    }

    /** Dilihat mata: potret karangan di `test/resources/muka` dan rautnya sesudah jadi muka pixel. */
    @Test fun lembarMuka() {
        val nama = listOf("1-pendek", "2-hijab", "3-kacamata", "4-panjang")
        val s = 384
        val b = Bitmap.createBitmap(s * 2, s * nama.size, Bitmap.Config.ARGB_8888)
        val k = Canvas(b)
        k.drawColor(0xFF4B2E91.toInt())
        nama.forEachIndexed { i, n ->
            val muka = mukaUji(n)
            k.drawBitmap(potretUji(n), null, Rect(0, i * s, s, (i + 1) * s), Paint(Paint.FILTER_BITMAP_FLAG))
            k.drawBitmap(muka.gambar, null, Rect(s, i * s, s * 2, (i + 1) * s), Paint().apply { isFilterBitmap = false })
            // Muka contoh di toko dibuat dari potret yang sama.
            System.getProperty("pm.contoh")?.let { map ->
                val contoh = when (i) { 0 -> SuaraMuka.COWOK; 1 -> SuaraMuka.CEWEK; else -> null }
                if (contoh != null) File(map, "${contoh.name.lowercase()}.bin").writeBytes(muka.bersuara(contoh).byte())
            }
            simpan(lembar(Emot.WAJAH, muka, listOf(0.1f, 0.3f, 0.55f, 0.8f, 1.1f, 1.45f, 1.9f)), "emot-$n")
        }
        simpan(b, "muka")
    }

    /**
     * Foto sungguhan dari luar repo, untuk menilai kemiripannya dengan mata:
     * `-Dpm.foto=<map gambar>`. Tiap baris: potongan fotonya, muka pixelnya, lalu
     * keenam emotnya.
     */
    @Test fun lembarFoto() {
        val map = File(System.getProperty("pm.foto") ?: return)
        val s = 230
        val pembaca = pembacaUji()
        for ((lembar, isi) in map.listFiles { f -> f.extension in setOf("png", "jpg") }!!.sorted().chunked(4).withIndex()) {
            val b = Bitmap.createBitmap(s * 8, s * isi.size, Bitmap.Config.ARGB_8888)
            val k = Canvas(b)
            k.drawColor(0xFF1B1040.toInt())
            isi.forEachIndexed { i, berkas ->
                val foto = BitmapFactory.decodeFile(berkas.path)
                val f = FotoMuka(foto, pembaca)
                val t0 = System.nanoTime()
                val letak = f.letak()
                val t1 = System.nanoTime()
                val muka = f.ubah(letak ?: LetakFoto.tebakan(foto), SuaraMuka.COWOK, lonjong = false)
                println("${berkas.name} ketemu=${letak != null} cari ${(t1 - t0) / 1000000} ms, ubah ${(System.nanoTime() - t1) / 1000000} ms")
                k.save(); k.translate(0f, (i * s).toFloat()); k.clipRect(0, 0, s, s)
                k.drawBitmap(foto, (letak ?: LetakFoto.tebakan(foto)).matriks(foto, s.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG)); k.restore()
                k.drawBitmap(muka.gambar, null, Rect(s, i * s, s * 2, (i + 1) * s), Paint().apply { isFilterBitmap = false })
                Emot.WAJAH.forEachIndexed { j, e -> PelukisEmot.lukis(k, e, muka, 1.1f, (j + 2f) * s, i * s.toFloat(), s.toFloat()) }
            }
            simpan(b, "foto-$lembar")
        }
    }

    /** Titik mukanya harus sama dengan yang dihitung MediaPipe sendiri untuk potret yang sama. */
    @Test fun titikMukaCocok() {
        val b = Bitmap.createScaledBitmap(potretUji("1-pendek"), 384, 384, true)
        val isi = IntArray(384 * 384).also { b.getPixels(it, 0, 384, 0, 0, 384, 384) }
        val j = pembacaUji().jala(isi, 384)!!
        // x dan y dari paket mediapipe 0.10.21, dalam bagian dari sisi gambarnya.
        for ((n, x, y) in listOf(Triple(33, 0.3210f, 0.5002f), Triple(133, 0.4375f, 0.5105f), Triple(362, 0.5681f, 0.5099f), Triple(263, 0.6860f, 0.4988f), Triple(159, 0.3700f, 0.4741f), Triple(145, 0.3741f, 0.5216f), Triple(13, 0.5046f, 0.7597f), Triple(14, 0.5053f, 0.7710f), Triple(61, 0.4010f, 0.7601f), Triple(291, 0.6104f, 0.7606f), Triple(152, 0.5083f, 0.9354f), Triple(10, 0.5002f, 0.2921f), Triple(234, 0.2097f, 0.5822f), Triple(454, 0.7985f, 0.5807f), Triple(105, 0.3305f, 0.3892f), Triple(334, 0.6747f, 0.3877f))) {
            assertEquals("x titik $n", x, j.x(n), 0.012f)
            assertEquals("y titik $n", y, j.y(n), 0.012f)
        }
    }

    /** Foto tanpa muka tetap bisa dipaskan dengan tangan, dan tidak pernah dikira muka. */
    @Test fun fotoTanpaMuka() {
        val b = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF6A8F5A.toInt()) }
        val f = FotoMuka(b, pembacaUji())
        assertNull(f.letak())
        val tebakan = LetakFoto.tebakan(b)
        assertNull(f.jala(tebakan))
        for (lonjong in listOf(true, false)) assertTrue(f.ubah(tebakan, SuaraMuka.CEWEK, lonjong).kotak.count { it != 0 } > 2000)
    }

    /** Bentuk yang dikirim harus persis yang diterima server: 10056 byte, dan sama sesudah bolak-balik. */
    @Test fun mukaUtuhSesudahDikirim() {
        val m = mukaUji("4-panjang").bersuara(SuaraMuka.CEWEK)
        assertEquals(10056, m.byte().size)
        assertEquals(13408, m.teks().length)
        val lagi = MukaPixel.dari(m.teks())!!
        assertEquals(m, lagi)
        assertEquals(SuaraMuka.CEWEK, lagi.suara)
        assertTrue(m.kotak.contentEquals(lagi.kotak))
        assertTrue(m.titik.contentEquals(lagi.titik))
        for (rusak in listOf("", "bukan base64!", m.teks().dropLast(4), "AAAA" + m.teks().drop(4))) assertNull(MukaPixel.dari(rusak))
    }

    /** Titiknya datang dari HP orang lain: letak yang ngawur pun tidak boleh membuat game berhenti. */
    @Test fun titikNgawurTetapAman() {
        val asli = mukaUji("1-pendek").byte()
        val acak = java.util.Random(7)
        val kanvas = Canvas(Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888))
        repeat(60) { putaran ->
            val isi = asli.copyOf()
            for (i in 3 until 75) isi[i] = when (putaran) { 0 -> 0; 1 -> -1; else -> acak.nextInt(256).toByte() }
            val m = MukaPixel.dari(isi)!!
            for (e in Emot.WAJAH) for (t in listOf(0.2f, 0.9f)) PelukisEmot.lukis(kanvas, e, m, t, 0f, 0f, 120f)
        }
    }

    /** Warna mukanya harus dekat dengan fotonya: gelap terangnya kulit orang tidak boleh berubah. */
    @Test fun warnaKulitnyaTetap() {
        for (n in listOf("1-pendek", "2-hijab", "3-kacamata", "4-panjang")) {
            val asli = potretUji(n)
            val f = FotoMuka(asli, pembacaUji())
            val letak = f.letak()!!
            val m = f.ubah(letak, SuaraMuka.COWOK, lonjong = false)
            val balik = android.graphics.Matrix().also { letak.matriks(asli, 1f).invert(it) }
            var beda = 0
            // Kedua pipi, dahi, dan dagu.
            val titik = listOf(0.33f to 0.66f, 0.67f to 0.66f, 0.5f to 0.4f, 0.5f to 0.85f)
            for ((x, y) in titik) {
                val p = floatArrayOf(x, y).also(balik::mapPoints)
                val a = asli.getPixel(p[0].toInt(), p[1].toInt())
                val b = m.kotak[(y * MukaPixel.SISI).toInt() * MukaPixel.SISI + (x * MukaPixel.SISI).toInt()]
                beda += abs(Color.red(a) - Color.red(b)) + abs(Color.green(a) - Color.green(b)) + abs(Color.blue(a) - Color.blue(b))
            }
            assertTrue("$n meleset ${beda / titik.size / 3}", beda / titik.size / 3 < 14)
        }
    }

    // ------------------------------------------------------------ bakinya

    @Test fun bakiSelaluPenuhDanSah() {
        val alat = alatUji()
        val toko = alat.toko as TokoUji
        toko.kosongkan()
        alat.emot.hapus()
        alat.gudang.ubah { Progres() }
        assertEquals(PilihanEmot.BAWAAN, alat.emot.baki)
        alat.gudang.ubahSetelan { it.copy(emot = listOf("ayam", "wajah:haha", "ngamuk", "tidak-ada")) }
        assertEquals("yang belum terbuka diganti yang gratis", PilihanEmot.BAWAAN, alat.emot.baki)
        alat.emot.pasang(0, PilihanEmot(Emot.API))
        assertEquals(Emot.API, alat.emot.baki[0].emot)
        alat.emot.pasang(0, PilihanEmot(Emot.KAGET))
        assertEquals("yang sudah terpasang cuma bertukar tempat", listOf(Emot.KAGET, Emot.LEDEK, Emot.API, Emot.NANGIS), alat.emot.baki.map { it.emot })

        toko.beli(Produk.EMOT_HEBOH)
        assertEquals(listOf(Emot.JOGET, Emot.AYAM), alat.emot.baki.drop(2).map { it.emot })
        assertNull(alat.emot.untukDikirim)
        alat.emot.simpan(mukaUji("1-pendek"))
        assertFalse("muka tanpa beli tidak boleh dipakai", alat.emot.boleh(PilihanEmot(Emot.NGAKAK, true)))
        toko.beli(Produk.EMOT_WAJAH)
        alat.emot.pasangWajah()
        assertTrue(alat.emot.baki.all { it.wajah })
        assertNotNull(alat.emot.untukDikirim)
        alat.emot.hapus()
        assertTrue("tanpa muka, kembali ke emot biasa", alat.emot.baki.none { it.wajah })
        assertEquals(4, alat.emot.baki.toSet().size)
        toko.kosongkan()
    }

    @Test fun naikPangkatMembukaEmot() {
        val (_, hasil) = Pencatat.catat(Progres(), Ronde(Mode.KLASIK, 9000, benar = 400, hari = 1))
        assertTrue(Emot.SANTAI in hasil.emotTerbuka)
        assertTrue("yang gratis sejak awal bukan hadiah", hasil.emotTerbuka.none { it.pangkat == 1 || it.produk != null })
    }

    /** Memutar dan memperbesar tidak boleh membuat fotonya loncat dari jarinya. */
    @Test fun fotoMengikutiJari() {
        val f = potretUji("1-pendek")
        val awal = LetakFoto.tebakan(f)
        fun titik(l: LetakFoto, x: Float, y: Float) = floatArrayOf(x, y).also { l.matriks(f, 1f).mapPoints(it) }
        // Titik foto yang ada di bawah jari sebelum digerakkan...
        val balik = android.graphics.Matrix().also { awal.matriks(f, 1f).invert(it) }
        val q = floatArrayOf(0.3f, 0.7f).also(balik::mapPoints)
        val sesudah = titik(awal.digerakkan(0.3f, 0.7f, 0.1f, -0.05f, 1.4f, 25f, f), q[0], q[1])
        // ...harus tetap di bawah jarinya sesudahnya.
        assertEquals(0.4f, sesudah[0], 0.002f)
        assertEquals(0.65f, sesudah[1], 0.002f)
        // Mata yang ditemukan mendarat di garis matanya, dan kepala yang miring ditegakkan.
        for ((ay, by) in listOf(180f to 180f, 160f to 210f)) {
            val l = LetakFoto.dariMata(f, android.graphics.PointF(155f, ay), android.graphics.PointF(245f, by))
            val kiri = titik(l, 155f, ay); val kanan = titik(l, 245f, by)
            assertEquals(MukaPixel.MATA_KIRI, kiri[0], 0.002f); assertEquals(MukaPixel.MATA_KANAN, kanan[0], 0.002f)
            assertEquals(MukaPixel.Y_MATA, kiri[1], 0.002f); assertEquals(MukaPixel.Y_MATA, kanan[1], 0.002f)
        }
    }

    /** Kamera HP menyimpan foto dalam posisi rebah dan menitipkan arahnya di EXIF. */
    @Test fun fotoKameraDitegakkan() {
        val konteks = ApplicationProvider.getApplicationContext<Application>()
        val tegak = potretUji("1-pendek")
        for ((arah, putar) in listOf(ExifInterface.ORIENTATION_ROTATE_90 to -90f, ExifInterface.ORIENTATION_ROTATE_270 to 90f, ExifInterface.ORIENTATION_ROTATE_180 to 180f, ExifInterface.ORIENTATION_NORMAL to 0f)) {
            val rebah = Bitmap.createBitmap(tegak, 0, 0, 512, 400, android.graphics.Matrix().apply { postRotate(putar) }, true)
            val f = File(konteks.cacheDir, "uji.jpg")
            f.outputStream().use { rebah.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            ExifInterface(f).apply { setAttribute(ExifInterface.TAG_ORIENTATION, "$arah"); saveAttributes() }
            val hasil = Foto.baca(konteks, android.net.Uri.fromFile(f))!!
            assertEquals(512 to 400, hasil.width to hasil.height)
            // Rambut hitam di tengah atas, latar biru muda di sudut.
            assertTrue("arah $arah", Color.green(hasil.getPixel(256, 60)) < 60 && Color.green(hasil.getPixel(12, 12)) > 120)
        }
        assertNull("bukan gambar", Foto.baca(konteks, android.net.Uri.fromFile(File(konteks.cacheDir, "kosong.jpg").apply { writeText("halo") })))
    }

    // ------------------------------------------------------------- layarnya

    private fun koleksi(nama: String, siapkan: (Alat, TokoUji) -> Unit) {
        val alat = alatUji()
        val toko = alat.toko as TokoUji
        toko.kosongkan(); alat.emot.hapus()
        alat.gudang.ubah { progresContoh() }
        siapkan(alat, toko)
        aturan.potret(nama, alat) { LayarKoleksi(tabAwal = TabKoleksi.EMOT) {} }
        toko.kosongkan(); alat.emot.hapus()
    }

    @Test @Config(qualifiers = "in-w411dp-h1500dp-420dpi") fun koleksiEmot() = koleksi("koleksi-emot") { _, _ -> }
    @Test @Config(qualifiers = "in-w411dp-h1300dp-420dpi") fun koleksiEmotPunya() = koleksi("koleksi-emot-punya") { alat, toko ->
        toko.beli(Produk.EMOT_HEBOH); toko.beli(Produk.EMOT_WAJAH); alat.emot.simpan(mukaUji("4-panjang")); alat.emot.pasangWajah()
        alat.gudang.ubahSetelan { it.copy(tema = Tema.KREM) }
    }
    @Test @Config(qualifiers = "en-w320dp-h1500dp-320dpi") fun koleksiEmotKecil() = koleksi("koleksi-emot-kecil") { _, toko -> toko.beli(Produk.EMOT_WAJAH) }

    private fun wajah(nama: String, siapkan: (Alat) -> Unit = {}) {
        val alat = alatUji()
        val toko = alat.toko as TokoUji
        alat.gudang.ubah { progresContoh() }
        alat.emot.hapus()
        toko.beli(Produk.EMOT_WAJAH)
        siapkan(alat)
        aturan.potret(nama, alat) { LayarWajah {} }
        toko.kosongkan(); alat.emot.hapus()
    }

    @Test fun wajahAturan() = wajah("wajah-aturan")
    @Test @Config(qualifiers = "in-w411dp-h1300dp-420dpi") fun wajahSudahAda() = wajah("wajah-sudah") { it.emot.simpan(mukaUji("1-pendek").bersuara(SuaraMuka.COWOK)) }

    private fun pengepas(nama: String) {
        val alat = alatUji()
        alat.gudang.ubah { progresContoh() }
        val foto = potretUji("2-hijab")
        aturan.mainClock.autoAdvance = false
        aturan.setContent {
            CompositionLocalProvider(LocalAlat provides alat, LocalTema provides alat.gudang.setelan.tema) {
                LatarMatriks(tenang = false) { Halaman("Emot Wajah", {}) { Pengepas(foto, {}) {} } }
            }
        }
        // Pencarian muka dan pengubahannya jalan di thread lain.
        repeat(30) { aturan.mainClock.advanceTimeBy(100); Thread.sleep(60) }
        aturan.potretSaja(nama)
    }
    @Test @Config(qualifiers = "in-w411dp-h1400dp-420dpi") fun wajahPas() = pengepas("wajah-pas")
    @Test @Config(qualifiers = "en-w320dp-h1400dp-320dpi") fun wajahPasKecil() = pengepas("wajah-pas-kecil")
}
