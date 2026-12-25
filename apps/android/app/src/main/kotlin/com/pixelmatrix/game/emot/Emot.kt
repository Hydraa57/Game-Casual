package com.pixelmatrix.game.emot

import androidx.annotation.StringRes
import com.pixelmatrix.game.R
import com.pixelmatrix.game.toko.Produk

/**
 * Semua emot. [id] dikirim lewat server (`EMOTE_IDS`) dan ikut tersimpan di HP,
 * jadi tidak bisa diganti.
 *
 * Tiga cara mendapatkannya: gratis ([pangkat] 1), terbuka di pangkat tertentu,
 * atau dibeli sepaket ([produk]). Emot cuma gaya; tidak ada yang mengganggu
 * papan lawan.
 */
enum class Emot(
    val id: String,
    @StringRes val nama: Int,
    val pangkat: Int = 1,
    val produk: Produk? = null,
    /** Bisa memakai muka pemain sendiri; sama dengan `FACE_EMOTE_IDS` di server. */
    val bisaWajah: Boolean = false,
    /** Detik yang paling pas untuk gambar diamnya. */
    val pose: Float = 0.9f,
) {
    NGAKAK("haha", R.string.emot_ngakak, bisaWajah = true, pose = 0.74f),
    LEDEK("ledek", R.string.emot_ledek, bisaWajah = true, pose = 0.8f),
    JEMPOL("jempol", R.string.emot_jempol),
    KAGET("kaget", R.string.emot_kaget, bisaWajah = true, pose = 0.7f),
    NANGIS("nangis", R.string.emot_nangis, bisaWajah = true, pose = 1.1f),
    API("api", R.string.emot_api),

    SANTAI("santai", R.string.emot_santai, pangkat = 4, bisaWajah = true, pose = 1.2f),
    NGANTUK("ngantuk", R.string.emot_ngantuk, pangkat = 7, pose = 1.25f),
    NGAMUK("ngamuk", R.string.emot_ngamuk, pangkat = 9, bisaWajah = true, pose = 1f),
    PUSING("pusing", R.string.emot_pusing, pangkat = 11),

    AYAM("ayam", R.string.emot_ayam, produk = Produk.EMOT_HEBOH),
    SIPUT("siput", R.string.emot_siput, produk = Produk.EMOT_HEBOH, pose = 1.1f),
    BADUT("badut", R.string.emot_badut, produk = Produk.EMOT_HEBOH, pose = 1f),
    JOGET("joget", R.string.emot_joget, produk = Produk.EMOT_HEBOH, pose = 0.62f),
    TEPUK("tepuk", R.string.emot_tepuk, produk = Produk.EMOT_HEBOH, pose = 0.3f),
    DADAH("dadah", R.string.emot_dadah, produk = Produk.EMOT_HEBOH);

    companion object {
        /** Lamanya satu emot tampil, dalam detik. Suaranya selalu lebih pendek dari ini. */
        const val LAMA = 2.3f

        val GRATIS = entries.filter { it.produk == null }
        val HEBOH = entries.filter { it.produk == Produk.EMOT_HEBOH }
        val WAJAH = entries.filter { it.bisaWajah }
        fun dari(id: String): Emot? = entries.firstOrNull { it.id == id }
    }
}

/** Satu isi baki: emotnya, dengan atau tanpa muka sendiri. */
data class PilihanEmot(val emot: Emot, val wajah: Boolean = false) {
    /** Bentuk yang disimpan di setelan. */
    val kunci: String get() = if (wajah) AWALAN + emot.id else emot.id

    companion object {
        private const val AWALAN = "wajah:"
        const val ISI_BAKI = 4
        val BAWAAN = listOf(Emot.NGAKAK, Emot.LEDEK, Emot.KAGET, Emot.NANGIS).map { PilihanEmot(it) }

        fun dari(kunci: String): PilihanEmot? {
            val wajah = kunci.startsWith(AWALAN)
            val emot = Emot.dari(kunci.removePrefix(AWALAN)) ?: return null
            return if (wajah && !emot.bisaWajah) null else PilihanEmot(emot, wajah)
        }

        /**
         * Isi baki yang benar-benar bisa dipakai. Yang belum terbuka, sudah tidak
         * dimiliki, atau kembar diganti emot gratis, jadi bakinya selalu penuh.
         */
        fun susun(kunci: List<String>, boleh: (PilihanEmot) -> Boolean): List<PilihanEmot> {
            val hasil = kunci.take(ISI_BAKI).map { k -> dari(k)?.takeIf(boleh) }.toMutableList<PilihanEmot?>()
            while (hasil.size < ISI_BAKI) hasil += null
            for (i in hasil.indices) if (hasil[i] != null && hasil.indexOf(hasil[i]) < i) hasil[i] = null
            for (i in hasil.indices) if (hasil[i] == null) {
                hasil[i] = (listOf(BAWAAN[i]) + Emot.GRATIS.filter { it.pangkat == 1 }.map { PilihanEmot(it) }).first { it !in hasil }
            }
            return hasil.map { it!! }
        }
    }
}
