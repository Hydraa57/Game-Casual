package com.pixelmatrix.game

import com.pixelmatrix.engine.PixelColor
import com.pixelmatrix.engine.PixelKind
import com.pixelmatrix.game.data.Misi
import com.pixelmatrix.game.data.Mode
import com.pixelmatrix.game.data.Pangkat
import com.pixelmatrix.game.data.Pencatat
import com.pixelmatrix.game.data.Progres
import com.pixelmatrix.game.data.Ronde
import com.pixelmatrix.game.data.hariDari
import com.pixelmatrix.game.data.seedHarian
import com.pixelmatrix.game.gambar.EMAS
import com.pixelmatrix.game.gambar.MERAH_JAMBU
import com.pixelmatrix.game.gambar.argb
import com.pixelmatrix.game.gambar.kontras
import com.pixelmatrix.game.online.NamaKasar
import com.pixelmatrix.game.tema.Tema
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PencatatTest {
    private val hari = hariDari(2026, 12, 24)
    private fun ronde(skor: Int, hari: Long = this.hari, mode: Mode = Mode.KLASIK) =
        Ronde(mode, skor, level = 4, combo = 13, benar = 50, salah = 2, emas = 1, durasiMs = 90_000, hari = hari)

    @Test
    fun `nomor hari cocok dengan kalender`() {
        assertEquals(0L, hariDari(1970, 1, 1))
        assertEquals(java.time.LocalDate.of(2026, 12, 24).toEpochDay(), hari)
        assertEquals(java.time.LocalDate.of(2028, 2, 29).toEpochDay(), hariDari(2028, 2, 29))
    }

    @Test
    fun `rekor hanya berubah kalau dikalahkan`() {
        val (a, h1) = Pencatat.catat(Progres(), ronde(700))
        val (b, h2) = Pencatat.catat(a, ronde(500))
        assertTrue(h1.rekorBaru)
        assertFalse(h2.rekorBaru)
        assertEquals(700, b.rekorUntuk(Mode.KLASIK))
        assertEquals(2, b.statistik.ronde)
    }

    @Test
    fun `duel tidak pernah menjadi rekor pribadi`() {
        val (a, h) = Pencatat.catat(Progres(), ronde(900, mode = Mode.DUEL))
        assertFalse(h.rekorBaru)
        assertEquals(0, a.rekorUntuk(Mode.DUEL))
    }

    @Test
    fun `rentetan naik tiap hari berturut-turut dan putus kalau terlewat`() {
        var p = Progres()
        for (i in 0L..4L) p = Pencatat.catat(p, ronde(10, hari + i)).first
        assertEquals(5, p.rentetan)
        p = Pencatat.catat(p, ronde(10, hari + 4)).first
        assertEquals("main lagi di hari yang sama tidak menambah", 5, p.rentetan)
        assertEquals(5, Pencatat.rentetanHidup(p, hari + 5))
        assertEquals(0, Pencatat.rentetanHidup(p, hari + 6))
        p = Pencatat.catat(p, ronde(10, hari + 9)).first
        assertEquals(1, p.rentetan)
        assertEquals(5, p.rentetanTerbaik)
    }

    @Test
    fun `misi berganti tiap hari dan xp-nya hanya dibayar sekali`() {
        val daftar = (0L..60L).map { Misi.untukHari(hari + it) }
        assertTrue(daftar.map { d -> d.map { it.id } }.toSet().size > 10)
        daftar.forEach { d -> assertEquals("judul misi tidak boleh kembar", 3, d.map { it.teks }.toSet().size) }

        val besar = ronde(5000).copy(benar = 200, salah = 0, combo = 60, level = 12, emas = 9)
        var p = Progres()
        val dibayar = HashSet<String>()
        repeat(5) {
            val (baru, h) = Pencatat.catat(p, besar)
            h.misiSelesai.forEach { m -> assertTrue("${m.id} dibayar dua kali", dibayar.add(m.id)) }
            p = baru
        }
    }

    @Test
    fun `lanjut dari checkpoint tidak menghitung ronde dua kali`() {
        val dasar = Pencatat.catat(Progres(), ronde(100)).first
        val mati = Pencatat.catat(dasar, ronde(300)).first
        val sesudahLanjut = Pencatat.catat(dasar, ronde(800)).first
        assertEquals(mati.statistik.ronde, sesudahLanjut.statistik.ronde)
        assertEquals(800, sesudahLanjut.rekorUntuk(Mode.KLASIK))
    }

    @Test
    fun `pangkat dan sisa xp selalu sepakat`() {
        for (xp in 0..20_000 step 37) {
            val p = Pangkat.dari(xp)
            assertTrue(Pangkat.terkumpul(xp) in 0 until Pangkat.butuh(p))
            assertEquals(xp, (1 until p).sumOf(Pangkat::butuh) + Pangkat.terkumpul(xp))
        }
    }

    @Test
    fun `papan harian sama di satu tanggal dan beda di tanggal lain`() {
        assertEquals(seedHarian(hari), seedHarian(hari))
        assertNotEquals(seedHarian(hari), seedHarian(hari + 1))
    }

    @Test
    fun `semua pixel yang boleh diketuk terbaca di papan setiap tema`() {
        for (t in Tema.entries) for (latar in listOf(t.papan.toArgb(), t.selPapan.toArgb())) {
            for (w in PixelColor.ALL) assertTrue("${t.name}/${w.id}: ${kontras(w.argb, latar)}", kontras(w.argb, latar) >= 2.6)
            assertTrue(kontras(EMAS, latar) >= 3)
            assertTrue(kontras(MERAH_JAMBU, latar) >= 3)
        }
        assertEquals(4, PixelKind.entries.size)
    }

    @Test
    fun `teks terbaca di setiap tema`() {
        for (t in Tema.entries) {
            for (latar in listOf(t.permukaan, t.permukaanTinggi, t.latarAtas, t.latarBawah)) {
                val k = kontras(t.teks.toArgb(), latar.toArgb())
                assertTrue("${t.name} teks: $k", k >= 4.5)
            }
            for (latar in listOf(t.permukaan, t.latarBawah)) {
                val k = kontras(t.teksRedup.toArgb(), latar.toArgb())
                assertTrue("${t.name} teks redup: $k", k >= 4.5)
            }
            assertTrue("${t.name} tombol", kontras(t.aksenTeks.toArgb(), t.aksen.toArgb()) >= 4.5)
        }
    }

    @Test
    fun `saringan nama menangkap yang kasar dan membiarkan yang wajar`() {
        for (n in listOf("Anjing", "b4ngsat", "FuckYou", "asu")) assertTrue(n, NamaKasar.mengandung(n))
        for (n in listOf("Bimo", "Budi 12", "Kasur", "Asus", "Sinta", "Dimas")) assertFalse(n, NamaKasar.mengandung(n))
    }

    @Test fun `peringkat di papan sepi tidak dihitung, yang ramai membuka pencapaian sekali saja`() {
        val (sepi, kosong) = Pencatat.catatPeringkat(Progres(), 1, 4)
        assertEquals(0, sepi.peringkatTerbaik)
        assertEquals(0, kosong.size)
        val (naik, capai) = Pencatat.catatPeringkat(sepi, 3, 5)
        assertEquals(listOf("podium"), capai.map { it.id })
        assertEquals(0, Pencatat.catatPeringkat(naik, 4, 9).second.size)
        val (juara, lagi) = Pencatat.catatPeringkat(naik, 1, 9)
        assertEquals(listOf("nomor1"), lagi.map { it.id })
        assertEquals(1, juara.peringkatTerbaik)
    }
}
