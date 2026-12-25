package com.pixelmatrix.game.data

import androidx.annotation.StringRes
import com.pixelmatrix.game.R
import com.pixelmatrix.game.gambar.Ikon
import com.pixelmatrix.game.gambar.PolaPixel
import kotlin.random.Random

/**
 * Satu misi harian. [ukur] menjawab "seberapa jauh ronde ini memajukannya";
 * [puncak] berarti yang dihitung nilai terbaik satu ronde, bukan jumlahnya.
 */
class Misi(
    val id: String,
    @StringRes val teks: Int,
    val target: Int,
    val xp: Int,
    val puncak: Boolean,
    val ikon: PolaPixel,
    val ukur: (Ronde) -> Int,
) {
    companion object {
        private fun solo(r: Ronde) = r.mode == Mode.KLASIK || r.mode == Mode.HARIAN || r.mode == Mode.KILAT

        private val MUDAH = listOf(
            Misi("pixel80", R.string.misi_pixel, 80, 50, false, Ikon.SASARAN) { it.benar },
            Misi("ronde3", R.string.misi_ronde, 3, 50, false, Ikon.MAIN) { 1 },
            Misi("combo12", R.string.misi_combo, 12, 50, true, Ikon.API) { it.combo },
            Misi("kilat1000", R.string.misi_kilat, 1000, 50, true, Ikon.KILAT) { if (it.mode == Mode.KILAT) it.skor else 0 },
        )
        private val SEDANG = listOf(
            Misi("emas3", R.string.misi_emas, 3, 70, false, Ikon.BINTANG) { it.emas },
            Misi("level6", R.string.misi_level, 6, 70, true, Ikon.GRAFIK) { if (it.mode == Mode.KLASIK) it.level else 0 },
            Misi("harian1", R.string.misi_harian, 1, 70, false, Ikon.KALENDER) { if (it.mode == Mode.HARIAN) 1 else 0 },
            Misi("klasik1000", R.string.misi_klasik, 1000, 70, true, Ikon.PIALA) { if (it.mode == Mode.KLASIK) it.skor else 0 },
        )
        private val SULIT = listOf(
            Misi("combo25", R.string.misi_combo, 25, 110, true, Ikon.API) { it.combo },
            Misi("rapi", R.string.misi_rapi, 40, 110, true, Ikon.BINTANG) { if (solo(it) && it.salah == 0 && it.bom == 0) it.benar else 0 },
            Misi("level9", R.string.misi_level, 9, 110, true, Ikon.GRAFIK) { if (it.mode == Mode.KLASIK) it.level else 0 },
            Misi("klasik2500", R.string.misi_klasik, 2500, 110, true, Ikon.PIALA) { if (it.mode == Mode.KLASIK) it.skor else 0 },
        )

        /** Tiga misi: mudah, sedang, sulit. Sama untuk semua orang di hari yang sama. */
        fun untukHari(hari: Long): List<Misi> {
            val acak = Random(hari * 7919 + 17)
            val a = MUDAH.random(acak)
            val b = SEDANG.random(acak)
            // Dua misi berjudul sama di satu hari terasa seperti salah cetak.
            val c = SULIT.filter { it.teks != a.teks && it.teks != b.teks }.random(acak)
            return listOf(a, b, c)
        }
    }
}

class Pencapaian(
    val id: String,
    @StringRes val nama: Int,
    @StringRes val syarat: Int,
    val target: Int,
    val ikon: PolaPixel,
    val nilai: (Progres) -> Int,
) {
    companion object {
        val SEMUA = listOf(
            Pencapaian("pemula", R.string.capai_pemula, R.string.capai_pemula_syarat, 1, Ikon.MAIN) { it.statistik.ronde },
            Pencapaian("combo20", R.string.capai_combo20, R.string.capai_combo_syarat, 20, Ikon.API) { it.statistik.comboTerbaik },
            Pencapaian("combo50", R.string.capai_combo50, R.string.capai_combo_syarat, 50, Ikon.API) { it.statistik.comboTerbaik },
            Pencapaian("level8", R.string.capai_level8, R.string.capai_level_syarat, 8, Ikon.TENGKORAK) { it.statistik.levelTerbaik },
            Pencapaian("level12", R.string.capai_level12, R.string.capai_level_syarat, 12, Ikon.SASARAN) { it.statistik.levelTerbaik },
            Pencapaian("level20", R.string.capai_level20, R.string.capai_level_syarat, 20, Ikon.PIALA) { it.statistik.levelTerbaik },
            Pencapaian("chaos", R.string.capai_chaos, R.string.capai_level_syarat, 25, Ikon.KILAT) { it.statistik.levelTerbaik },
            Pencapaian("pixel1000", R.string.capai_pixel1000, R.string.capai_pixel_syarat, 1000, Ikon.SASARAN) { it.statistik.benar },
            Pencapaian("pixel10000", R.string.capai_pixel10000, R.string.capai_pixel_syarat, 10000, Ikon.SASARAN) { it.statistik.benar },
            Pencapaian("emas50", R.string.capai_emas, R.string.capai_emas_syarat, 50, Ikon.BINTANG) { it.statistik.emas },
            Pencapaian("nyawa25", R.string.capai_nyawa, R.string.capai_nyawa_syarat, 25, Ikon.HATI) { it.statistik.nyawa },
            Pencapaian("kilat2500", R.string.capai_kilat, R.string.capai_kilat_syarat, 2500, Ikon.KILAT) { it.rekorUntuk(Mode.KILAT) },
            Pencapaian("rentetan7", R.string.capai_rentetan, R.string.capai_rentetan_syarat, 7, Ikon.KALENDER) { it.rentetanTerbaik },
            Pencapaian("duel10", R.string.capai_duel, R.string.capai_duel_syarat, 10, Ikon.DUA_ORANG) { it.statistik.duel },
            Pencapaian("online5", R.string.capai_online, R.string.capai_online_syarat, 5, Ikon.GLOBE) { it.statistik.menangOnline },
            Pencapaian("podium", R.string.capai_podium, R.string.capai_podium_syarat, 1, Ikon.PIALA) { if (it.peringkatTerbaik in 1..3) 1 else 0 },
            Pencapaian("nomor1", R.string.capai_nomor1, R.string.capai_nomor1_syarat, 1, Ikon.PIALA) { if (it.peringkatTerbaik == 1) 1 else 0 },
        )
    }
}
