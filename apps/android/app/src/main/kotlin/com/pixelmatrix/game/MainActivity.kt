package com.pixelmatrix.game

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.pixelmatrix.engine.Rules
import com.pixelmatrix.game.data.hariIni
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val alat get() = (application as PixelMatrixApp).alat
    private var pintasan by mutableStateOf<Rute?>(null)
    private var undangan by mutableStateOf<String?>(null)

    override fun attachBaseContext(dasar: Context) {
        val bahasa = (dasar.applicationContext as? PixelMatrixApp)?.alat?.gudang?.setelan?.bahasa.orEmpty()
        super.attachBaseContext(dasar.berbahasa(bahasa))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        // Tombol volume selalu mengatur suara game, juga saat sedang hening.
        volumeControlStream = AudioManager.STREAM_MUSIC
        if (savedInstanceState == null) terima(intent)
        pasangPintasan()

        setContent {
            val tema = alat.gudang.setelan.tema
            LaunchedEffect(tema) {
                val gaya = if (tema.terang) {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(gaya, gaya)
            }
            Aplikasi(
                alat = alat,
                tujuanAwal = pintasan,
                onTujuanDipakai = { pintasan = null },
                undangan = undangan,
                onUndanganDipakai = { undangan = null },
                onGantiBahasa = { recreate() },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        terima(intent)
    }

    private fun terima(intent: Intent?) {
        undangan = kodeUndangan(intent?.data) ?: undangan
        rutePintasan(intent)?.let { pintasan = it }
    }

    override fun onStart() {
        super.onStart()
        alat.suara.hidupkan()
    }

    override fun onResume() {
        super.onResume()
        // Pembayaran tunai bisa lunas saat aplikasinya sedang ditutup.
        alat.toko.segarkan()
        // Skor yang tercetak saat tidak ada internet menyusul di sini.
        alat.akun.kirimTertunda()
        alat.akun.segarkanPeringkat(hariIni())
        // Pemain baru menyelesaikan latihannya dulu, baru ditanya soal iklan.
        if (alat.gudang.progres.sudahCaraMain) alat.iklan.siapkan(this)
    }

    override fun onStop() {
        alat.suara.matikan()
        super.onStop()
    }

    private fun rutePintasan(intent: Intent?): Rute? = when (intent?.action) {
        AKSI_HARIAN -> Rute.HARIAN
        AKSI_KILAT -> Rute.KILAT
        Intent.ACTION_VIEW -> Rute.ONLINE
        else -> null
    }

    /** Pintasan saat ikon aplikasi ditahan. Dipasang dari kode supaya ikut bahasa pilihan. */
    private fun pasangPintasan() {
        fun buat(id: String, aksi: String, nama: Int, ikon: Int) = ShortcutInfoCompat.Builder(this, id)
            .setShortLabel(getString(nama))
            .setIcon(IconCompat.createWithResource(this, ikon))
            .setIntent(Intent(this, MainActivity::class.java).setAction(aksi))
            .build()
        runCatching {
            ShortcutManagerCompat.setDynamicShortcuts(
                this,
                listOf(
                    buat("harian", AKSI_HARIAN, R.string.mode_harian, R.drawable.pintasan_harian),
                    buat("kilat", AKSI_KILAT, R.string.mode_kilat, R.drawable.pintasan_kilat),
                ),
            )
        }
    }

    private companion object {
        const val AKSI_HARIAN = "com.pixelmatrix.game.HARIAN"
        const val AKSI_KILAT = "com.pixelmatrix.game.KILAT"
    }
}

/** Kode room dari tautan undangan `/play/room?code=...`; `null` kalau bentuknya bukan kode. */
fun kodeUndangan(tautan: Uri?): String? =
    tautan?.takeIf { it.isHierarchical }?.getQueryParameter("code")?.uppercase()?.takeIf { it.length == Rules.ROOM_CODE_LENGTH && it.all(Char::isLetterOrDigit) }

/** Konteks dengan bahasa pilihan pemain; kosong berarti ikut bahasa HP. */
fun Context.berbahasa(kode: String): Context {
    if (kode.isEmpty()) return this
    val lokal = Locale.forLanguageTag(kode)
    Locale.setDefault(lokal)
    return createConfigurationContext(Configuration(resources.configuration).apply { setLocale(lokal) })
}
