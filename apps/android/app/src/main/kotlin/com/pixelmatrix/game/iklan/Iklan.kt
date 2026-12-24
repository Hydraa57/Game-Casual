package com.pixelmatrix.game.iklan

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.libraries.ads.mobile.sdk.MobileAds
import com.google.android.libraries.ads.mobile.sdk.common.RequestConfiguration
import com.google.android.libraries.ads.mobile.sdk.initialization.InitializationConfig
import com.google.android.ump.ConsentInformation.PrivacyOptionsRequirementStatus
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.pixelmatrix.game.BuildConfig
import com.pixelmatrix.game.toko.Toko
import kotlin.concurrent.thread

/**
 * Pintu iklan. Tidak ada satu pun permintaan iklan sebelum tiga hal beres: ID
 * AdMob terisi, pemain belum mendukung developer, dan izin privasinya (wajib di
 * Eropa dan Inggris) sudah dijawab.
 */
class Iklan(private val context: Context, private val toko: Toko) {
    /** SDK menyala dan boleh meminta iklan. */
    var siap: Boolean by mutableStateOf(false)
        private set
    /** Hukum di negara pemain mewajibkan tombol untuk mengubah pilihan iklannya. */
    var adaPilihanPrivasi: Boolean by mutableStateOf(false)
        private set
    val tampil: Boolean get() = siap && !toko.tanpaIklan

    private val utama = Handler(Looper.getMainLooper())
    private var sedang = false
    private var menyala = false

    /** Dipanggil tiap aplikasi tampil; yang sudah beres tidak diulang. */
    fun siapkan(activity: Activity) {
        if (BuildConfig.ADMOB_APP.isEmpty() || BuildConfig.ADMOB_BANNER.isEmpty()) return
        if (toko.tanpaIklan || sedang || siap) return
        sedang = true
        val izin = UserMessagingPlatform.getConsentInformation(context)
        fun selesai() {
            sedang = false
            adaPilihanPrivasi = izin.privacyOptionsRequirementStatus == PrivacyOptionsRequirementStatus.REQUIRED
            if (izin.canRequestAds()) nyalakan()
        }
        izin.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            {
                if (activity.isFinishing || activity.isDestroyed) selesai()
                else UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { selesai() }
            },
            // Tanpa internet: jawaban dari sesi sebelumnya masih berlaku.
            { selesai() },
        )
    }

    fun bukaPilihanPrivasi(activity: Activity) = UserMessagingPlatform.showPrivacyOptionsForm(activity) {}

    private fun nyalakan() {
        if (menyala) return
        menyala = true
        thread(name = "iklan") {
            try {
                // Pemainnya mulai 13 tahun, jadi hanya iklan yang aman untuk semua umur.
                val aturan = RequestConfiguration.Builder()
                    .setMaxAdContentRating(RequestConfiguration.MaxAdContentRating.MAX_AD_CONTENT_RATING_G)
                    .build()
                MobileAds.initialize(context, InitializationConfig.Builder(BuildConfig.ADMOB_APP).setRequestConfiguration(aturan).build())
                // Iklan tidak boleh menyela musik game.
                MobileAds.setUserMutedApp(true)
                utama.post { siap = true }
            } catch (e: Exception) {
                // Iklan gagal menyala tidak boleh menjatuhkan gamenya.
                Log.w("PixelMatrix", "iklan gagal menyala", e)
                menyala = false
            }
        }
    }
}
