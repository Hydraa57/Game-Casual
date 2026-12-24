package com.pixelmatrix.game.suara

import java.io.DataInputStream
import java.io.InputStream

/** Satu rekaman pendek alat musik: gelombangnya, nadanya, dan laju rekamannya. */
class Rekaman(val data: FloatArray, val midi: Float, val laju: Int) {
    /** Kecepatan putar supaya terdengar di nada [tuju]. */
    fun kecepatan(tuju: Int): Double = laju.toDouble() / LAJU * Math.pow(2.0, (tuju - midi) / 12.0)
}

/**
 * Rekaman alat musik sungguhan untuk lagu latar.
 *
 * Dibaca dari `assets/suara/sampel.bin`; susunan berkasnya dijelaskan di
 * `alat/rakit-sampel.py` yang membuatnya.
 */
class Sampel(private val isi: Map<String, Rekaman>) {
    fun ambil(nama: String): Rekaman = isi[nama] ?: error("sampel $nama tidak ada")

    /** Rekaman yang nadanya paling dekat, supaya diseret sesedikit mungkin. */
    fun terdekat(alat: String, midi: Int): Rekaman =
        isi.filterKeys { it.startsWith(alat) }.values.minBy { kotlin.math.abs(it.midi - midi) }

    companion object {
        fun baca(masukan: InputStream): Sampel = DataInputStream(masukan.buffered()).use { d ->
            fun u16() = d.readUnsignedByte() or (d.readUnsignedByte() shl 8)
            fun u32() = u16() or (u16() shl 16)
            val tanda = ByteArray(4).also(d::readFully).decodeToString()
            require(tanda == "PMS1") { "bukan berkas sampel" }
            class Kepala(val nama: String, val midi: Float, val laju: Int, val panjang: Int)
            val daftar = List(u16()) {
                val nama = ByteArray(16).also(d::readFully).decodeToString().trimEnd('\u0000')
                Kepala(nama, u16().toShort() / 100f, u32(), u32())
            }
            val total = daftar.sumOf { it.panjang }
            val tinggi = ByteArray(total).also(d::readFully)
            val rendah = ByteArray(total).also(d::readFully)
            var p = 0
            Sampel(
                daftar.associate { k ->
                    var nilai = 0
                    k.nama to Rekaman(
                        FloatArray(k.panjang) {
                            val selisih = (tinggi[p].toInt() shl 8) or (rendah[p].toInt() and 0xFF)
                            p++
                            nilai = (nilai + selisih).toShort().toInt()
                            nilai / 32768f
                        },
                        k.midi, k.laju,
                    )
                },
            )
        }
    }
}
