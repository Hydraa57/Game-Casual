package com.pixelmatrix.game

import com.pixelmatrix.game.suara.Efek
import com.pixelmatrix.game.suara.KamusEfek
import com.pixelmatrix.game.suara.LAJU
import com.pixelmatrix.game.suara.Lagu
import com.pixelmatrix.game.suara.Pencampur
import com.pixelmatrix.game.suara.Sampel
import com.pixelmatrix.game.suara.Suasana
import java.io.DataOutputStream
import java.io.File
import kotlin.math.abs
import kotlin.math.log10
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Merender suara sungguhan ke WAV, lalu memeriksa yang bisa diukur. */
class SuaraTest {
    private val sampel by lazy { File("src/main/assets/suara/sampel.bin").inputStream().use(Sampel::baca) }

    private fun tulisWav(nama: String, pcm: ShortArray) {
        val f = File("build/suara/$nama.wav").apply { parentFile!!.mkdirs() }
        DataOutputStream(f.outputStream().buffered()).use { o ->
            fun i32(v: Int) = o.writeInt(Integer.reverseBytes(v))
            fun i16(v: Int) = o.writeShort(java.lang.Short.reverseBytes(v.toShort()).toInt())
            o.writeBytes("RIFF"); i32(36 + pcm.size * 2); o.writeBytes("WAVEfmt "); i32(16); i16(1); i16(2)
            i32(LAJU); i32(LAJU * 4); i16(4); i16(16); o.writeBytes("data"); i32(pcm.size * 2)
            for (s in pcm) i16(s.toInt())
        }
    }

    private fun render(p: Pencampur, detik: Double, tiapBlok: (Double) -> Unit = {}): ShortArray {
        val blok = ShortArray(192 * 2)
        val n = (detik * LAJU / 192).toInt()
        val hasil = ShortArray(n * blok.size)
        for (i in 0 until n) {
            tiapBlok(i * 192.0 / LAJU)
            p.isi(blok, 192)
            blok.copyInto(hasil, i * blok.size)
        }
        return hasil
    }

    @Test
    fun `setiap efek berbunyi, tidak pecah, dan berakhir di nol`() {
        for (e in Efek.entries) {
            val d = KamusEfek.buat(e)
            val puncak = d.maxOf { abs(it) }
            assertTrue("$e puncak $puncak", puncak in 0.08f..2.2f)
            assertTrue("$e berujung klik", abs(d.last()) < 0.02f)
            assertTrue("$e kepanjangan", d.size < LAJU * 3)
        }
    }

    /** Keras rata-rata menurut telinga (LUFS), pendekatan ITU-R BS.1770 tanpa gerbang relatif. */
    private fun lufs(a: ShortArray): Double {
        // Dua saring K-weighting untuk 48 kHz.
        val b1 = doubleArrayOf(1.53512485958697, -2.69169618940638, 1.19839281085285)
        val a1 = doubleArrayOf(-1.69065929318241, 0.73248077421585)
        val b2 = doubleArrayOf(1.0, -2.0, 1.0)
        val a2 = doubleArrayOf(-1.99004745483398, 0.99007225036621)
        fun saring(x: DoubleArray, b: DoubleArray, k: DoubleArray): DoubleArray {
            val y = DoubleArray(x.size)
            for (i in x.indices) {
                y[i] = b[0] * x[i]
                if (i > 0) y[i] += b[1] * x[i - 1] - k[0] * y[i - 1]
                if (i > 1) y[i] += b[2] * x[i - 2] - k[1] * y[i - 2]
            }
            return y
        }
        var tenaga = 0.0
        for (kanal in 0..1) {
            val x = saring(saring(DoubleArray(a.size / 2) { a[it * 2 + kanal] / 32768.0 }, b1, a1), b2, a2)
            tenaga += x.sumOf { it * it } / x.size
        }
        return -0.691 + 10 * log10(tenaga)
    }

    @Test
    fun `lagu cukup keras di setiap suasana dan tidak pecah`() {
        val keras = LinkedHashMap<String, Double>()
        fun satu(nama: String, s: Suasana, semangat: Int = 0, tegang: Float = 0f) {
            val p = Pencampur(sampel)
            p.suasana = s
            p.semangat = semangat
            p.tegang = tegang
            val a = render(p, 66.0)
            tulisWav("lagu-$nama", a)
            keras[nama] = lufs(a)
            assertTrue("$nama puncak", a.maxOf { abs(it.toInt()) } in 12000..32400)
        }
        satu("menu", Suasana.MENU)
        satu("main0", Suasana.MAIN)
        satu("main1", Suasana.MAIN, 1)
        satu("main2", Suasana.MAIN, 2)
        satu("main3", Suasana.MAIN, 3)
        satu("tegang", Suasana.MAIN, 0, 1f)
        println("LUFS " + keras.entries.joinToString { "${it.key} ${"%.1f".format(it.value)}" })
        // Versi pertama cuma -29 di menu, dan itu yang dikeluhkan terlalu kecil.
        for ((n, l) in keras) assertTrue("$n $l LUFS", l in -19.5..-13.0)
        assertTrue("makin tinggi combo makin ramai", keras.getValue("main3") > keras.getValue("main0"))
    }

    @Test
    fun `setiap bar lagu pas enam belas langkah dan nadanya selaras akor`() {
        val lagu = Lagu(sampel)
        assertEquals(Lagu.PANJANG, lagu.langkah.size)
        for (l in 0 until Lagu.PANJANG step 16) assertTrue("bar ${l / 16} diam di ketukan satu", lagu.langkah[l].isNotEmpty())
        // Nada di ketukan kuat harus nada akornya; di situlah sumbang paling terdengar.
        for (bar in listOf(0 until 8, 16 until 24, 24 until 32).flatten()) {
            val teks = (if (bar / 8 == 3) Lagu.JAWAB else Lagu.KAIT)[bar % 8]
            val pertama = Lagu.midi(teks.substringBefore(':'))
            val akor = Lagu.AKOR.getValue(Lagu.PROGRESI[bar].first())
            assertTrue("bar $bar ${teks.substringBefore(':')}", akor.dawai.any { (it - pertama) % 12 == 0 })
        }
        for ((i, teks) in Lagu.LAMBUNG.withIndex()) {
            val pertama = Lagu.midi(teks.substringBefore(':'))
            val akor = Lagu.AKOR.getValue(Lagu.PROGRESI[8 + i].first())
            assertTrue("suling bar $i", akor.dawai.any { (it - pertama) % 12 == 0 })
        }
    }

    @Test
    fun `musik berpindah suasana tanpa meledak`() {
        val p = Pencampur(sampel)
        p.suasana = Suasana.MENU
        val a = render(p, 45.0) { t ->
            when {
                t > 38 -> { p.semangat = 0; p.tegang = 0.8f }
                t > 28 -> p.semangat = 3
                t > 20 -> p.semangat = 1
                t > 10 -> p.suasana = Suasana.MAIN
            }
        }
        tulisWav("musik", a)
        val lompat = (2 until a.size).maxOf { abs(a[it] - a[it - 2]) }
        assertTrue("ada klik: lompatan $lompat", lompat < 22000)
    }

    @Test
    fun `efek terdengar jelas di atas musik`() {
        val p = Pencampur(sampel)
        p.suasana = Suasana.MAIN
        p.semangat = 1
        val efek = Efek.entries.associateWith { KamusEfek.buat(it) }
        val urut = listOf(Efek.HITUNG, Efek.HITUNG, Efek.HITUNG, Efek.MULAI) + List(10) { Efek.BENAR } +
            listOf(Efek.EMAS, Efek.NAIK_LEVEL, Efek.NYAWA, Efek.SALAH, Efek.BOM, Efek.TAMAT, Efek.REKOR)
        var i = 0
        var berikut = 1.0
        val a = render(p, 18.0) { t ->
            if (i < urut.size && t >= berikut) {
                val e = urut[i]
                val naik = if (e == Efek.BENAR) KamusEfek.TANGGA[(i - 4).coerceIn(0, 10)] / KamusEfek.TANGGA[0] else 1f
                p.bunyikan(efek.getValue(e), naik)
                berikut = t + if (e == Efek.BENAR) 0.34 else 0.95
                i++
            }
        }
        tulisWav("ronde", a)
        assertTrue(a.maxOf { abs(it.toInt()) } < 32400)
    }

    @Test
    fun `mixer cukup ringan untuk HP lama`() {
        val p = Pencampur(sampel)
        p.suasana = Suasana.MAIN
        p.semangat = 3
        p.tegang = 1f
        render(p, 5.0)
        val mulai = System.nanoTime()
        render(p, 20.0)
        val beban = (System.nanoTime() - mulai) / 1e9 / 20.0
        println("beban mixer: ${"%.2f".format(beban * 100)}% satu inti")
        assertTrue("beban $beban", beban < 0.08)
    }

    @Test
    fun `bunyi logo pembuka tidak lebih keras dari lagunya dan lagunya menyusul`() {
        val p = Pencampur(sampel)
        var sudah = false
        val a = render(p, 5.0) { t ->
            if (!sudah) { p.bunyikan(KamusEfek.buat(Efek.PEMBUKA), keras = 0.6f); sudah = true }
            // Tirainya mulai terbuka di 1,75 detik; dari situ lagu menunya masuk.
            if (t >= 1.75) p.suasana = Suasana.MENU
        }
        tulisWav("pembuka", a)
        val logo = lufs(a.copyOfRange(0, (1.7 * LAJU).toInt() * 2))
        val lagu = lufs(a.copyOfRange((2.2 * LAJU).toInt() * 2, a.size))
        println("logo pembuka %.1f LUFS, lagu %.1f LUFS".format(logo, lagu))
        assertTrue("logo $logo jauh dari lagu $lagu", abs(logo - lagu) < 4)
    }
}
