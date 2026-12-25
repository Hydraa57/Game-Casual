package com.pixelmatrix.game.emot

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pixelmatrix.game.data.Gudang
import com.pixelmatrix.game.toko.Produk
import com.pixelmatrix.game.toko.Toko
import java.io.File
import java.util.concurrent.Executors

/**
 * Emot mana yang boleh dipakai, isi bakinya, dan muka pixel milik pemain.
 *
 * Mukanya disimpan di berkas sendiri supaya tidak ikut cadangan Android (yang
 * dicadangkan cuma yang tercantum di `backup_rules`), dan bisa dihapus kapan saja.
 */
class GudangEmot(private val context: Context, private val gudang: Gudang, private val toko: Toko) {
    private val berkas = AtomicFile(File(context.filesDir, "wajah.bin"))
    private val penulis = Executors.newSingleThreadExecutor()

    var muka: MukaPixel? by mutableStateOf(runCatching { MukaPixel.dari(berkas.readFully()) }.getOrNull())
        private set

    /** Muka karangan untuk memperlihatkan Emot Wajah ke yang belum punya. */
    val contoh: List<MukaPixel> by lazy {
        listOf("cowok", "cewek").mapNotNull { n -> runCatching { context.assets.open("wajah/$n.bin").use { MukaPixel.dari(it.readBytes()) } }.getOrNull() }
    }

    fun simpan(m: MukaPixel) {
        muka = m
        val isi = m.byte()
        penulis.execute {
            val aliran = berkas.startWrite()
            try { aliran.write(isi); berkas.finishWrite(aliran) } catch (e: Exception) { berkas.failWrite(aliran); Log.w("PixelMatrix", "wajah gagal disimpan", e) }
        }
    }

    fun hapus() {
        muka = null
        penulis.execute { berkas.delete() }
    }

    val punyaWajah: Boolean get() = toko.punya(Produk.EMOT_WAJAH)

    /** Sudah terbuka, entah gratis, lewat pangkat, atau dibeli. */
    fun terbuka(e: Emot): Boolean = if (e.produk != null) toko.punya(e.produk) else gudang.progres.pangkat >= e.pangkat

    /** Versi muka sendiri tidak butuh pangkat: yang dibeli memang semua rautnya. */
    fun boleh(p: PilihanEmot): Boolean = if (p.wajah) punyaWajah && muka != null else terbuka(p.emot)

    val baki: List<PilihanEmot> get() = PilihanEmot.susun(gudang.setelan.emot, ::boleh)

    /** Taruh [p] di [kotak]; kalau sudah ada di kotak lain, keduanya bertukar tempat. */
    fun pasang(kotak: Int, p: PilihanEmot) {
        val isi = baki.toMutableList()
        val lama = isi.indexOf(p)
        if (lama >= 0) isi[lama] = isi[kotak]
        isi[kotak] = p
        tulis(isi)
    }

    private fun tulis(isi: List<PilihanEmot>) = gudang.ubahSetelan { s -> s.copy(emot = isi.map { it.kunci }) }

    /** Muka baru langsung mengisi seluruh baki: untuk itulah dibuatnya. */
    fun pasangWajah() = tulis(listOf(Emot.NGAKAK, Emot.LEDEK, Emot.KAGET, Emot.NGAMUK).map { PilihanEmot(it, true) })

    /** Paket yang baru dibeli langsung bisa dipakai di dua kotak terakhir. */
    fun pasangHeboh() { pasang(2, PilihanEmot(Emot.JOGET)); pasang(3, PilihanEmot(Emot.AYAM)) }

    /** Yang dikirim ke teman seroom, atau `null` kalau bakinya tidak memakai muka sama sekali. */
    val untukDikirim: MukaPixel? get() = muka?.takeIf { baki.any(PilihanEmot::wajah) }
}
