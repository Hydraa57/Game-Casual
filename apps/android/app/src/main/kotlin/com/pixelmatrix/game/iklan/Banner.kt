package com.pixelmatrix.game.iklan

import android.os.Handler
import android.os.Looper
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.libraries.ads.mobile.sdk.banner.AdSize
import com.google.android.libraries.ads.mobile.sdk.banner.AdView
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAd
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAdRequest
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.pixelmatrix.game.BuildConfig
import com.pixelmatrix.game.LocalAlat
import kotlinx.coroutines.delay

/** Isi banner. Tes menggantinya dengan kotak kosong, karena iklan sungguhan butuh internet. */
val LocalIsiBanner = staticCompositionLocalOf<(@Composable (onGagal: () -> Unit) -> Unit)?> { null }

/**
 * Tempat satu banner kecil 320x50. Tempatnya dipesan sejak awal supaya tombol
 * lain tidak bergeser saat iklannya muncul, dan hilang kalau iklannya gagal.
 */
@Composable
fun SlotIklan(modifier: Modifier = Modifier) {
    val contoh = LocalIsiBanner.current
    if (contoh == null && !LocalAlat.current.iklan.tampil) return
    var gagal by remember { mutableStateOf(false) }
    if (gagal) return
    Box(modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(AdSize.BANNER_WIDTH.dp, AdSize.BANNER_HEIGHT.dp)) {
            if (contoh != null) contoh { gagal = true } else BannerAdmob { gagal = true }
        }
    }
}

@Composable
private fun BannerAdmob(onGagal: () -> Unit) {
    val activity = LocalActivity.current ?: return
    val wadah = remember(activity) { AdView(activity) }
    LaunchedEffect(wadah) {
        // Animasi pindah layar dibiarkan selesai dulu: memuat iklan membuat WebView.
        delay(500)
        wadah.loadAd(
            BannerAdRequest.Builder(BuildConfig.ADMOB_BANNER, AdSize.BANNER).build(),
            object : AdLoadCallback<BannerAd> {
                override fun onAdFailedToLoad(adError: LoadAdError) { Handler(Looper.getMainLooper()).post(onGagal) }
            },
        )
    }
    DisposableEffect(wadah) { onDispose { wadah.destroy() } }
    AndroidView({ wadah }, Modifier.size(AdSize.BANNER_WIDTH.dp, AdSize.BANNER_HEIGHT.dp))
}
