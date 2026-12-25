package com.pixelmatrix.game.online

/** Saringan nama paling dasar. Nama terlihat pemain lain, jadi tidak boleh sembarangan. */
object NamaKasar {
    private val daftar = listOf(
        "anjing", "anjg", "ajg", "bangsat", "bgst", "babi", "kontol", "kntl", "memek", "mmk", "ngentot", "ngntt", "jancok", "jembut",
        "pepek", "goblok", "tolol", "lonte", "pelacur", "perek", "bajingan", "asu ",
        "fuck", "shit", "bitch", "cunt", "nigg", "faggot", "whore", "slut", "dick", "pussy", "rape", "nazi", "hitler",
    )

    fun mengandung(nama: String): Boolean {
        val rapat = (nama.lowercase() + " ").map { ANGKA[it] ?: it }.joinToString("")
        return daftar.any { it in rapat || it.trim() == rapat.trim() }
    }

    private val ANGKA = mapOf('0' to 'o', '1' to 'i', '3' to 'e', '4' to 'a', '5' to 's', '7' to 't')
}
