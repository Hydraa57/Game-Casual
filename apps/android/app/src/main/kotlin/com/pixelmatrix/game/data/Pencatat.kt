package com.pixelmatrix.game.data

import com.pixelmatrix.game.emot.Emot
import com.pixelmatrix.game.gambar.Kulit
import com.pixelmatrix.game.tema.Tema

/** Apa saja yang berubah gara-gara satu ronde; ditampilkan di layar hasil. */
data class HasilRonde(
    val ronde: Ronde,
    val rekorBaru: Boolean,
    val rekorLama: Int,
    val xpRonde: Int,
    val xpMisi: Int,
    val xpSebelum: Int,
    val xpSesudah: Int,
    val misiSelesai: List<Misi>,
    val pencapaianBaru: List<Pencapaian>,
    val temaTerbuka: List<Tema>,
    val kulitTerbuka: List<Kulit>,
    val emotTerbuka: List<Emot>,
) {
    val pangkatSebelum: Int get() = Pangkat.dari(xpSebelum)
    val pangkatSesudah: Int get() = Pangkat.dari(xpSesudah)
}

/** Menghitung akibat satu ronde. Murni, tanpa Android, supaya bisa diuji langsung. */
object Pencatat {
    private const val RIWAYAT_MAKS = 60
    private const val HARIAN_MAKS = 60

    fun xpDari(r: Ronde): Int {
        val dasar = r.benar + r.skor / 40 + r.combo / 2
        val bonus = if (r.mode == Mode.HARIAN) 15 else 0
        return (dasar + bonus).coerceAtMost(400)
    }

    fun catat(awal: Progres, r: Ronde): Pair<Progres, HasilRonde> {
        val s = awal.statistik
        val statistik = s.copy(
            ronde = s.ronde + 1,
            benar = s.benar + r.benar,
            salah = s.salah + r.salah,
            emas = s.emas + r.emas,
            nyawa = s.nyawa + r.nyawa,
            bom = s.bom + r.bom,
            comboTerbaik = maxOf(s.comboTerbaik, r.combo),
            // Mode kilat dan harian mulai dari level tinggi, jadi levelnya tidak
            // membuktikan apa pun; yang dihitung hanya Klasik.
            levelTerbaik = if (r.mode == Mode.KLASIK) maxOf(s.levelTerbaik, r.level) else s.levelTerbaik,
            durasiMs = s.durasiMs + r.durasiMs,
            menangOnline = s.menangOnline + if (r.mode == Mode.ONLINE && r.menang) 1 else 0,
            duel = s.duel + if (r.mode == Mode.DUEL) 1 else 0,
        )

        // Duel dimainkan dua orang di satu HP: skornya bukan rekor siapa pun.
        val adaRekor = r.mode != Mode.DUEL
        val rekorLama = awal.rekorUntuk(r.mode)
        val rekorBaru = adaRekor && r.skor > rekorLama
        val rekor = if (rekorBaru) awal.rekor + (r.mode.name to r.skor) else awal.rekor

        val harian = if (r.mode != Mode.HARIAN) awal.harian else {
            val baru = awal.harian + (r.hari to maxOf(r.skor, awal.harian[r.hari] ?: 0))
            baru.entries.sortedByDescending { it.key }.take(HARIAN_MAKS).associate { it.key to it.value }
        }

        val rentetan = when (r.hari - awal.hariTerakhir) {
            0L -> maxOf(1, awal.rentetan)
            1L -> awal.rentetan + 1
            else -> 1
        }

        // Misi: kemajuan lama hanya berlaku kalau harinya sama.
        val daftar = Misi.untukHari(r.hari)
        val lama = if (awal.misi.hari == r.hari) awal.misi.kemajuan else listOf(0, 0, 0)
        val selesai = ArrayList<Misi>()
        val kemajuan = daftar.mapIndexed { i, m ->
            val sebelum = lama.getOrElse(i) { 0 }
            val nilai = m.ukur(r)
            val sesudah = (if (m.puncak) maxOf(sebelum, nilai) else sebelum + nilai).coerceAtMost(m.target)
            if (sebelum < m.target && sesudah >= m.target) selesai += m
            sesudah
        }

        val xpRonde = xpDari(r)
        val xpMisi = selesai.sumOf { it.xp }
        val xp = awal.xp + xpRonde + xpMisi

        val sementara = awal.copy(
            xp = xp,
            rekor = rekor,
            harian = harian,
            riwayat = (listOf(r) + awal.riwayat).take(RIWAYAT_MAKS),
            statistik = statistik,
            rentetan = rentetan,
            rentetanTerbaik = maxOf(awal.rentetanTerbaik, rentetan),
            hariTerakhir = r.hari,
            misi = MisiHarian(r.hari, kemajuan),
        )
        val capai = Pencapaian.SEMUA.filter { it.id !in awal.pencapaian && it.nilai(sementara) >= it.target }
        val akhir = sementara.copy(pencapaian = awal.pencapaian + capai.map { it.id })

        val dari = Pangkat.dari(awal.xp)
        val ke = Pangkat.dari(xp)
        return akhir to HasilRonde(
            ronde = r,
            rekorBaru = rekorBaru,
            rekorLama = rekorLama,
            xpRonde = xpRonde,
            xpMisi = xpMisi,
            xpSebelum = awal.xp,
            xpSesudah = xp,
            misiSelesai = selesai,
            pencapaianBaru = capai,
            temaTerbuka = Tema.entries.filter { Pangkat.syarat(it) in (dari + 1)..ke },
            kulitTerbuka = Kulit.entries.filter { Pangkat.syarat(it) in (dari + 1)..ke },
            emotTerbuka = Emot.GRATIS.filter { it.pangkat in (dari + 1)..ke },
        )
    }

    /** Papan yang isinya kurang dari ini tidak membuktikan apa pun. */
    const val PAPAN_RAMAI = 5

    /** Peringkat baru dari papan online. Mengembalikan pencapaian yang baru terbuka. */
    fun catatPeringkat(awal: Progres, peringkat: Int, peserta: Int): Pair<Progres, List<Pencapaian>> {
        if (peserta < PAPAN_RAMAI || (awal.peringkatTerbaik in 1..peringkat)) return awal to emptyList()
        val baru = awal.copy(peringkatTerbaik = peringkat)
        val capai = Pencapaian.SEMUA.filter { it.id !in awal.pencapaian && it.nilai(baru) >= it.target }
        return baru.copy(pencapaian = awal.pencapaian + capai.map { it.id }) to capai
    }

    /** Rentetan yang masih hidup hari ini; 0 kalau kemarin terlewat. */
    fun rentetanHidup(p: Progres, hariIni: Long): Int = if (hariIni - p.hariTerakhir <= 1) p.rentetan else 0

    fun kemajuanMisi(p: Progres, hariIni: Long): List<Int> =
        if (p.misi.hari == hariIni) p.misi.kemajuan else listOf(0, 0, 0)
}
