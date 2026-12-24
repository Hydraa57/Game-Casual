package com.pixelmatrix.game

import android.app.Application
import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.staticCompositionLocalOf
import com.pixelmatrix.game.data.Gudang
import com.pixelmatrix.game.suara.Getar
import com.pixelmatrix.game.suara.Suara

/** Tiga benda yang dibutuhkan hampir semua layar, dibuat sekali per proses. */
class Alat(private val context: Context) {
    val gudang = Gudang(context)
    val suara = Suara(context)
    val getar = Getar(context)

    init { terapkanSetelan() }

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
