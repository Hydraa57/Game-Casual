package com.pixelmatrix.game

import com.pixelmatrix.game.suara.Efek
import com.pixelmatrix.game.suara.KamusEfek
import com.pixelmatrix.game.suara.LAJU
import com.pixelmatrix.game.suara.Pencampur
import com.pixelmatrix.game.suara.Suasana
import java.io.DataOutputStream
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt
import org.junit.Assert.assertTrue
import org.junit.Test

/** Merender suara sungguhan ke WAV, lalu memeriksa yang bisa diukur. */
class SuaraTest {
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

    private fun rms(a: ShortArray, dari: Int = 0, sampai: Int = a.size): Double {
        var j = 0.0
        for (i in dari until sampai) j += (a[i] / 32768.0).let { it * it }
        return sqrt(j / (sampai - dari))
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

    @Test
    fun `musik berubah dari menu ke main ke demam ke tegang tanpa pecah`() {
        val p = Pencampur()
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
        val puncak = a.maxOf { abs(it.toInt()) }
        assertTrue("puncak $puncak", puncak in 6000..32000)
        val d = LAJU * 2
        val menu = rms(a, d * 3, d * 9)
        val demam = rms(a, d * 30, d * 37)
        assertTrue("demam ($demam) harus lebih ramai dari menu ($menu)", demam > menu * 1.2)
    }

    @Test
    fun `efek terdengar jelas di atas musik`() {
        val p = Pencampur()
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
        assertTrue(a.maxOf { abs(it.toInt()) } < 32000)
    }

    @Test
    fun `mixer cukup ringan untuk HP lama`() {
        val p = Pencampur()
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
}
