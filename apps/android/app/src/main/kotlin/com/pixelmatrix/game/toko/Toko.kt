package com.pixelmatrix.game.toko

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/**
 * Barang yang dijual, semuanya sekali beli. [id] harus sama persis dengan ID
 * produk di Play Console dan tidak bisa diganti sesudah ada yang membeli.
 * [hargaContoh] hanya tampil di versi uji; harga sebenarnya datang dari Google.
 */
enum class Produk(val id: String, val hargaContoh: String) {
    DUKUNG("dukung_developer", "Rp25.000"),
    DONAT("skin_donat", "Rp10.000"),
    BATIK("skin_batik", "Rp10.000"),
    PLANET("skin_planet", "Rp10.000"),
    EMOT_HEBOH("emot_heboh", "Rp10.000"),
    EMOT_WAJAH("emot_wajah", "Rp15.000");

    companion object {
        fun dari(id: String): Produk? = entries.firstOrNull { it.id == id }
    }
}

enum class StatusToko { MENYAMBUNG, BUKA, TUTUP }

/** Kejadian terakhir yang perlu diberitahukan ke pemain. */
enum class Kabar { TERBELI, TERTUNDA, GAGAL, PULIH, PULIH_KOSONG }

/**
 * Siapa memiliki apa. Google Play yang memegang kebenarannya; catatan di HP
 * hanya supaya pembelian tetap berlaku saat tidak ada internet. Catatan itu
 * sengaja tidak ikut cadangan Android, jadi tidak pindah ke akun lain.
 */
abstract class Toko(context: Context) {
    private val catatan = context.getSharedPreferences("toko", Context.MODE_PRIVATE)

    var milik: Set<Produk> by mutableStateOf(baca())
        private set
    /** Sudah dipesan tapi belum lunas, misalnya bayar tunai di minimarket. */
    var tertunda: Set<Produk> by mutableStateOf(emptySet())
        protected set
    private var isiHarga: Map<Produk, String> by mutableStateOf(emptyMap())
    var harga: Map<Produk, String>
        get() = isiHarga
        protected set(baru) {
            isiHarga = baru
            if (baru.isNotEmpty() && !pernahBuka) { pernahBuka = true; catatan.edit { putBoolean(KUNCI_BUKA, true) } }
        }
    private var pernahBuka by mutableStateOf(catatan.getBoolean(KUNCI_BUKA, false))

    /**
     * Tokonya baru dipajang setelah Google pernah memberi harga. Selama produknya
     * belum dibuat di Play Console, tombol yang berujung "toko tutup" cuma mengganggu;
     * begitu dibuat, tokonya muncul sendiri tanpa pembaruan aplikasi.
     */
    val dipajang: Boolean get() = pernahBuka || milik.isNotEmpty()

    var status: StatusToko by mutableStateOf(StatusToko.MENYAMBUNG)
        protected set
    var kabar: Kabar? by mutableStateOf(null)
        protected set

    /** Dipanggil sekali tiap barang baru saja dibeli, bukan saat dipulihkan. */
    var onTerbeli: (Produk) -> Unit = {}

    val tanpaIklan: Boolean get() = Produk.DUKUNG in milik

    fun punya(p: Produk?): Boolean = p == null || p in milik

    /** Ambil ulang harga dan kepemilikan. Aman dipanggil berkali-kali. */
    abstract fun segarkan()
    abstract fun beli(activity: Activity, p: Produk)
    abstract fun pulihkan()

    fun tutupKabar() { kabar = null }

    protected fun simpanMilik(baru: Set<Produk>) {
        if (baru == milik) return
        milik = baru
        catatan.edit { putStringSet(KUNCI, baru.mapTo(HashSet()) { it.id }) }
    }

    private fun baca(): Set<Produk> = catatan.getStringSet(KUNCI, null).orEmpty().mapNotNullTo(LinkedHashSet(), Produk::dari)

    private companion object { const val KUNCI = "milik"; const val KUNCI_BUKA = "pernah_buka" }
}

/**
 * Toko bohongan untuk versi uji dan tes: barangnya langsung didapat, tidak ada
 * uang yang berpindah. Tidak ikut terkompilasi di versi rilis.
 */
class TokoUji(context: Context) : Toko(context) {
    init { segarkan() }

    override fun segarkan() {
        harga = Produk.entries.associateWith { it.hargaContoh }
        status = StatusToko.BUKA
    }

    override fun beli(activity: Activity, p: Produk) = beli(p)

    fun beli(p: Produk) {
        simpanMilik(milik + p)
        kabar = Kabar.TERBELI
        onTerbeli(p)
    }

    override fun pulihkan() { kabar = if (milik.isEmpty()) Kabar.PULIH_KOSONG else Kabar.PULIH }

    fun kosongkan() { simpanMilik(emptySet()); kabar = null }
}
