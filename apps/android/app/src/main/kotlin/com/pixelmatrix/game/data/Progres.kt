package com.pixelmatrix.game.data

import com.pixelmatrix.game.gambar.Kulit
import com.pixelmatrix.game.tema.Tema
import kotlinx.serialization.Serializable

/** Mode yang skornya dicatat. Namanya ikut tersimpan di HP: jangan diganti. */
enum class Mode { KLASIK, HARIAN, KILAT, DUEL, ONLINE }

/** Kemajuan pemain. Hanya ada di HP; yang dikirim untuk papan peringkat cuma [Rekaman] rondenya. */
@Serializable
data class Progres(
    val versi: Int = 1,
    val xp: Int = 0,
    val rekor: Map<String, Int> = emptyMap(),
    /** Skor terbaik tiap tantangan harian, kuncinya hari ke berapa (epoch day). */
    val harian: Map<Long, Int> = emptyMap(),
    val riwayat: List<Ronde> = emptyList(),
    val statistik: Statistik = Statistik(),
    val rentetan: Int = 0,
    val rentetanTerbaik: Int = 0,
    val hariTerakhir: Long = -1,
    val misi: MisiHarian = MisiHarian(),
    val pencapaian: Set<String> = emptySet(),
    /** Peringkat terbaik yang pernah didapat di papan yang ramai; 0 = belum pernah. */
    val peringkatTerbaik: Int = 0,
    val tutorialDilihat: Set<String> = emptySet(),
    val sudahCaraMain: Boolean = false,
    val setelan: Setelan = Setelan(),
) {
    fun rekorUntuk(mode: Mode): Int = rekor[mode.name] ?: 0
    val pangkat: Int get() = Pangkat.dari(xp)
}

@Serializable
data class Statistik(
    val ronde: Int = 0,
    val benar: Int = 0,
    val salah: Int = 0,
    val emas: Int = 0,
    val nyawa: Int = 0,
    val bom: Int = 0,
    val comboTerbaik: Int = 0,
    val levelTerbaik: Int = 1,
    val durasiMs: Long = 0,
    val menangOnline: Int = 0,
    val duel: Int = 0,
) {
    val akurasi: Float get() = if (benar + salah + bom == 0) 0f else benar.toFloat() / (benar + salah + bom)
}

@Serializable
data class Ronde(
    val mode: Mode,
    val skor: Int,
    val level: Int = 1,
    val combo: Int = 0,
    val benar: Int = 0,
    val salah: Int = 0,
    val emas: Int = 0,
    val nyawa: Int = 0,
    val bom: Int = 0,
    val durasiMs: Long = 0,
    val hari: Long = 0,
    val menang: Boolean = false,
) {
    val akurasi: Float get() = if (benar + salah + bom == 0) 0f else benar.toFloat() / (benar + salah + bom)
}

@Serializable
data class MisiHarian(
    val hari: Long = -1,
    /** Kemajuan tiga misi hari itu, seurut [Misi.untukHari]. */
    val kemajuan: List<Int> = listOf(0, 0, 0),
)

@Serializable
data class Setelan(
    val musik: Float = 0.8f,
    val efek: Float = 0.9f,
    val getar: Boolean = true,
    val kurangiGerak: Boolean = false,
    val simbol: Boolean = true,
    val tema: Tema = Tema.NILA,
    val kulit: Kulit = Kulit.PERMEN,
    /** Kosong = ikut bahasa HP. */
    val bahasa: String = "",
    val nama: String = "",
    val avatar: String = "fox",
    /** Isi baki emot, lihat `PilihanEmot.kunci`; kosong berarti bawaannya. */
    val emot: List<String> = emptyList(),
    /** Emot dari pemain lain ditampilkan dan dibunyikan. */
    val emotLawan: Boolean = true,
)

/** Pangkat pemain: naik dari XP, dan membuka tema serta bentuk pixel yang gratis. */
object Pangkat {
    fun butuh(pangkat: Int): Int = 80 + 50 * (pangkat - 1)

    fun dari(xp: Int): Int {
        var sisa = xp
        var p = 1
        while (sisa >= butuh(p)) sisa -= butuh(p++)
        return p
    }

    /** XP yang sudah terkumpul di dalam pangkat sekarang. */
    fun terkumpul(xp: Int): Int {
        var sisa = xp
        var p = 1
        while (sisa >= butuh(p)) sisa -= butuh(p++)
        return sisa
    }

    fun syarat(tema: Tema): Int = when (tema) {
        Tema.NILA, Tema.KREM -> 1
        Tema.SAMUDRA -> 2
        Tema.SENJA -> 5
        Tema.HUTAN -> 8
        Tema.TINTA -> 12
    }

    fun syarat(kulit: Kulit): Int = when (kulit) {
        Kulit.PERMEN -> 1
        Kulit.RETRO -> 3
        Kulit.KRISTAL -> 6
        Kulit.KELERENG -> 10
        Kulit.NEON -> 14
        // Berbayar: tidak pernah terbuka lewat pangkat.
        Kulit.DONAT, Kulit.BATIK, Kulit.PLANET, Kulit.SULTAN -> Int.MAX_VALUE
    }
}
