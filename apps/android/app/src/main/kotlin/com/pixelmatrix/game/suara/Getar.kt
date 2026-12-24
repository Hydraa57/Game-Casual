package com.pixelmatrix.game.suara

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

enum class Getaran { TIPIS, BENAR, SALAH, BOM, HADIAH, NAIK, JANTUNG }

/**
 * Getar. Di HP dengan motor bagus dipakai getaran bertekstur (Android 11+); di
 * yang lain polanya diturunkan ke nyala-mati biasa.
 */
class Getar(context: Context) {
    private val motor: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }?.takeIf { it.hasVibrator() }

    var aktif = true

    private val bertekstur = Build.VERSION.SDK_INT >= 30 && motor != null && motor.areAllPrimitivesSupported(
        VibrationEffect.Composition.PRIMITIVE_CLICK,
        VibrationEffect.Composition.PRIMITIVE_TICK,
        VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
    )

    fun rasakan(g: Getaran, kuat: Float = 1f) {
        val m = motor ?: return
        if (!aktif) return
        try {
            when {
                bertekstur && Build.VERSION.SDK_INT >= 30 -> m.vibrate(komposisi(g, kuat.coerceIn(0.05f, 1f)))
                Build.VERSION.SDK_INT >= 26 -> {
                    val (waktu, tenaga) = pola(g)
                    m.vibrate(
                        if (m.hasAmplitudeControl()) VibrationEffect.createWaveform(waktu, tenaga, -1)
                        else VibrationEffect.createWaveform(waktu, -1),
                    )
                }
                else -> @Suppress("DEPRECATION") m.vibrate(pola(g).first, -1)
            }
        } catch (_: RuntimeException) {
            // Beberapa pabrikan melempar kesalahan sendiri. Getar hanya bumbu.
        }
    }

    @androidx.annotation.RequiresApi(30)
    private fun komposisi(g: Getaran, kuat: Float): VibrationEffect {
        val klik = VibrationEffect.Composition.PRIMITIVE_CLICK
        val detik = VibrationEffect.Composition.PRIMITIVE_TICK
        val naik = VibrationEffect.Composition.PRIMITIVE_QUICK_RISE
        val c = VibrationEffect.startComposition()
        when (g) {
            Getaran.TIPIS -> c.addPrimitive(detik, 0.35f * kuat)
            Getaran.BENAR -> c.addPrimitive(klik, 0.35f + 0.45f * kuat)
            Getaran.SALAH -> c.addPrimitive(klik, 1f).addPrimitive(klik, 0.7f, 70)
            Getaran.BOM -> c.addPrimitive(naik, 1f).addPrimitive(klik, 1f, 20).addPrimitive(klik, 0.8f, 60).addPrimitive(detik, 0.6f, 60)
            Getaran.HADIAH -> c.addPrimitive(detik, 0.5f).addPrimitive(detik, 0.75f, 60).addPrimitive(klik, 1f, 60)
            Getaran.NAIK -> c.addPrimitive(naik, 0.8f).addPrimitive(klik, 0.9f, 30)
            Getaran.JANTUNG -> c.addPrimitive(klik, 0.6f).addPrimitive(klik, 0.35f, 120)
        }
        return c.compose()
    }

    private fun pola(g: Getaran): Pair<LongArray, IntArray> = when (g) {
        Getaran.TIPIS -> longArrayOf(0, 8) to intArrayOf(0, 60)
        Getaran.BENAR -> longArrayOf(0, 14) to intArrayOf(0, 110)
        Getaran.SALAH -> longArrayOf(0, 40, 40, 30) to intArrayOf(0, 200, 0, 140)
        Getaran.BOM -> longArrayOf(0, 60, 40, 110) to intArrayOf(0, 255, 0, 220)
        Getaran.HADIAH -> longArrayOf(0, 15, 50, 15, 50, 30) to intArrayOf(0, 90, 0, 130, 0, 200)
        Getaran.NAIK -> longArrayOf(0, 25, 30, 45) to intArrayOf(0, 120, 0, 220)
        Getaran.JANTUNG -> longArrayOf(0, 25, 110, 18) to intArrayOf(0, 130, 0, 80)
    }
}
