package com.pixelmatrix.game

import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.staticCompositionLocalOf
import com.pixelmatrix.game.akun.Akun
import com.pixelmatrix.game.data.Gudang
import com.pixelmatrix.game.data.Pencapaian
import com.pixelmatrix.game.data.Pencatat
import com.pixelmatrix.game.emot.GudangEmot
import com.pixelmatrix.game.emot.PembacaMuka
import com.pixelmatrix.game.gambar.Kulit
import com.pixelmatrix.game.iklan.Iklan
import com.pixelmatrix.game.suara.Getar
import com.pixelmatrix.game.suara.Suara
import com.pixelmatrix.game.toko.Produk
import com.pixelmatrix.game.toko.Toko
import com.pixelmatrix.game.toko.TokoPlay
import com.pixelmatrix.game.toko.TokoUji
import java.io.File

/** Benda yang dibutuhkan hampir semua layar, dibuat sekali per proses. */
class Alat(private val context: Context, akunTiruan: Akun? = null) {
    val gudang = Gudang(context)
    val suara = Suara(context)
    val getar = Getar(context)
    val toko: Toko = if (BuildConfig.TOKO_UJI) TokoUji(context) else TokoPlay(context)
    val iklan = Iklan(context, toko)
    val emot = GudangEmot(context, gudang, toko)
    val pembacaMuka = PembacaMuka(context.assets)
    val akun = akunTiruan ?: Handler(Looper.getMainLooper()).let { h -> Akun(File(context.filesDir, "akun.json"), BuildConfig.AKUN, { h.post(it) }) }

    init {
        terapkanSetelan()
        // Yang baru dibeli langsung dipakai, tidak perlu dicari lagi di Koleksi.
        akun.onPeringkat = { peringkat, peserta ->
            var capai = emptyList<Pencapaian>()
            gudang.ubah { p -> Pencatat.catatPeringkat(p, peringkat, peserta).also { capai = it.second }.first }
            capai
        }
        toko.onTerbeli = { p ->
            Kulit.milik(p)?.let { k -> gudang.ubahSetelan { it.copy(kulit = k) } }
            if (p == Produk.EMOT_HEBOH) emot.pasangHeboh()
        }
    }

    /** Bentuk pixel yang benar-benar dipakai; yang berbayar hanya selama masih dimiliki. */
    val kulit: Kulit get() = gudang.setelan.kulit.takeIf { toko.punya(it.produk) } ?: Kulit.PERMEN

    fun terapkanSetelan() {
        val s = gudang.setelan
        suara.setel(s.musik, s.efek)
        getar.aktif = s.getar
    }

    /** Setelan pemain ATAU "Hapus animasi" dari setelan aksesibilitas Android. */
    val kurangiGerak: Boolean
        get() = gudang.setelan.kurangiGerak || animasiSistemMati

    private val animasiSistemMati: Boolean by lazy {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

class PixelMatrixApp : Application() {
    val alat: Alat by lazy { Alat(this) }
}

val LocalAlat = staticCompositionLocalOf<Alat> { error("Alat belum disediakan") }
