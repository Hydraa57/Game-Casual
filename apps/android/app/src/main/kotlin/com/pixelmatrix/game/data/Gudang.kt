package com.pixelmatrix.game.data

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.util.Calendar
import java.util.concurrent.Executors
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Penyimpanan di HP: satu berkas JSON, ditulis atomik di thread latar.
 *
 * Satu berkas dan bukan basis data karena isinya memang sekecil itu, dan karena
 * satu berkas gampang ikut cadangan Android tanpa menyeret apa pun yang lain.
 */
class Gudang(context: Context) {
    private val berkas = AtomicFile(File(context.filesDir, "progres.json"))
    private val penulis = Executors.newSingleThreadExecutor()
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; allowStructuredMapKeys = true }

    var progres: Progres by mutableStateOf(baca())
        private set

    val setelan: Setelan get() = progres.setelan

    private fun baca(): Progres = try {
        json.decodeFromString<Progres>(berkas.readFully().decodeToString())
    } catch (_: java.io.FileNotFoundException) {
        Progres()
    } catch (e: Exception) {
        // Berkas rusak tidak boleh membuat aplikasinya tidak bisa dibuka lagi.
        Log.w("PixelMatrix", "progres tidak terbaca, mulai dari awal", e)
        Progres()
    }

    fun ubah(perubahan: (Progres) -> Progres) {
        val baru = perubahan(progres)
        if (baru == progres) return
        progres = baru
        penulis.execute {
            val aliran = berkas.startWrite()
            try {
                aliran.write(json.encodeToString(baru).encodeToByteArray())
                berkas.finishWrite(aliran)
            } catch (e: Exception) {
                berkas.failWrite(aliran)
                Log.w("PixelMatrix", "progres gagal ditulis", e)
            }
        }
    }

    fun ubahSetelan(perubahan: (Setelan) -> Setelan) = ubah { it.copy(setelan = perubahan(it.setelan)) }

    /** Hapus kemajuan, tapi pertahankan setelan suara, bahasa, dan nama. */
    fun hapusKemajuan() = ubah {
        Progres(sudahCaraMain = true, setelan = it.setelan.copy(tema = Setelan().tema, kulit = Setelan().kulit))
    }
}

/** Nomor hari menurut kalender lokal pemain (jumlah hari sejak 1970). */
fun hariIni(): Long {
    val k = Calendar.getInstance()
    return hariDari(k.get(Calendar.YEAR), k.get(Calendar.MONTH) + 1, k.get(Calendar.DAY_OF_MONTH))
}

/** Kapan hari ke-[hari] berakhir di zona waktu pemain, sebagai waktu Unix (ms). */
fun akhirHari(hari: Long): Long {
    val tengahMalam = (hari + 1) * 86_400_000L
    val zona = java.util.TimeZone.getDefault()
    return tengahMalam - zona.getOffset(tengahMalam - zona.rawOffset)
}

/** Tanggal → nomor hari, tanpa java.time yang baru ada di Android 8. */
fun hariDari(tahun: Int, bulan: Int, tanggal: Int): Long {
    val y = if (bulan <= 2) tahun - 1 else tahun
    val era = Math.floorDiv(y, 400)
    val yoe = y - era * 400
    val doy = (153 * (bulan + if (bulan > 2) -3 else 9) + 2) / 5 + tanggal - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era * 146097L + doe - 719468L
}

/** Seed tantangan harian: sama untuk semua orang di tanggal yang sama. */
fun seedHarian(hari: Long): Int = com.pixelmatrix.engine.seedFromString("pixel-matrix-harian-$hari")
