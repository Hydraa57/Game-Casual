package com.pixelmatrix.game.suara

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

const val LAJU = 48_000

/**
 * Bunyi yang dihitung di HP: semua efek suara, ditambah bas dan ketukan lagunya.
 * Alat musik lainnya rekaman sungguhan, lihat [Sampel].
 *
 * Tiap fungsi menghasilkan potongan mono yang siap dicampur [Pencampur]. Tidak
 * ada desis: suara benturan memakai nada rendah yang jatuh ("dum"), bukan derau.
 */
object Instrumen {
    private inline fun buat(detik: Float, isi: (t: Float) -> Float): FloatArray {
        val n = (detik * LAJU).toInt()
        val ekor = min(n / 4, LAJU / 200)
        return FloatArray(n) { i ->
            val v = isi(i / LAJU.toFloat())
            // Ujungnya selalu dirapatkan ke nol supaya tidak berbunyi "klik".
            if (i > n - ekor) v * (n - i) / ekor else v
        }
    }

    private fun sinus(f: Float, t: Float) = sin(2 * PI * f * t).toFloat()
    private fun segitiga(f: Float, t: Float): Float {
        val x = f * t
        return 4 * abs(x - floor(x + 0.5f)) - 1
    }

    private fun serang(t: Float, a: Float) = min(1f, t / a)

    /** Balok kayu dipukul: nada utama plus denting di harmonik ke-4 dan ke-10. */
    fun marimba(f: Float, detik: Float = 0.5f): FloatArray = buat(detik) { t ->
        val a = serang(t, 0.003f)
        a * (
            sinus(f, t) * exp(-t * 7.5f) * 0.72f +
                sinus(f * 3.98f, t) * exp(-t * 26f) * 0.22f +
                sinus(f * 9.9f, t) * exp(-t * 70f) * 0.07f
            )
    }

    /** Lonceng kecil, dipakai emas dan kilau. */
    fun lonceng(f: Float, detik: Float = 0.7f): FloatArray = buat(detik) { t ->
        serang(t, 0.002f) * (
            sinus(f, t) * exp(-t * 6f) * 0.5f +
                sinus(f * 2.76f, t) * exp(-t * 11f) * 0.2f +
                sinus(f * 5.4f, t) * exp(-t * 22f) * 0.08f
            )
    }

    fun bas(f: Float, detik: Float = 0.42f): FloatArray = buat(detik) { t ->
        val badan = segitiga(f, t) * 0.55f + sinus(f, t) * 0.5f
        tanh(badan * 1.4f) * serang(t, 0.006f) * exp(-t * 4.2f) * 0.8f
    }

    /**
     * Bas petik lagu latar. Speaker HP hampir tidak membunyikan apa pun di bawah
     * 200 Hz, jadi harmonik kedua sampai keempatnya sengaja ditebalkan: telinga
     * menyimpulkan sendiri nada dasarnya dari situ.
     */
    fun basPetik(f: Float, detik: Float = 0.5f): FloatArray = buat(detik) { t ->
        val v = sinus(f, t) * 0.62f + sinus(f * 2, t) * 0.42f * exp(-t * 3f) +
            sinus(f * 3, t) * 0.26f * exp(-t * 6f) + sinus(f * 4, t) * 0.14f * exp(-t * 10f)
        tanh(v * 1.5f) * serang(t, 0.004f) * exp(-t * 4.6f) * 0.85f
    }

    /** Petikan pendek untuk iringan. */
    fun petik(f: Float, detik: Float = 0.26f): FloatArray = buat(detik) { t ->
        (segitiga(f, t) * 0.6f + sinus(f * 2, t) * 0.25f) * serang(t, 0.003f) * exp(-t * 14f)
    }

    /** Alas akor yang mengembang pelan. */
    fun alas(nada: FloatArray, detik: Float): FloatArray = buat(detik) { t ->
        var v = 0f
        for (f in nada) v += sinus(f, t) * 0.5f + sinus(f * 1.004f, t) * 0.4f + segitiga(f * 0.5f, t) * 0.12f
        val masuk = min(1f, t / 0.35f)
        val keluar = min(1f, (detik - t) / 0.5f)
        v / nada.size * masuk * keluar * 0.8f
    }

    /** "Dum": gelombang sinus yang nadanya jatuh. */
    fun dum(dari: Float, ke: Float, detik: Float, keras: Float = 1f, jatuh: Float = 26f): FloatArray {
        var fase = 0.0
        return buat(detik) { t ->
            val f = ke + (dari - ke) * exp(-t * jatuh)
            fase += 2 * PI * f / LAJU
            tanh(sin(fase).toFloat() * 1.8f) * serang(t, 0.002f) * exp(-t * (3.2f / detik)) * keras
        }
    }

    /** Ketukan ringan berwarna kayu, pengganti hi-hat supaya tidak mendesis. */
    fun tok(f: Float): FloatArray = buat(0.05f) { t ->
        (sinus(f, t) * 0.6f + sinus(f * 1.51f, t) * 0.3f) * serang(t, 0.001f) * exp(-t * 95f)
    }

    fun lembut(f: Float, detik: Float, keras: Float = 0.5f): FloatArray = buat(detik) { t ->
        (sinus(f, t) + sinus(f * 2, t) * 0.18f) * serang(t, 0.008f) * exp(-t * (4.5f / detik)) * keras
    }

    /** Nada meluncur, dipakai "wush" menu dan bunyi turun. */
    fun luncur(dari: Float, ke: Float, detik: Float, keras: Float = 0.4f): FloatArray {
        var fase = 0.0
        return buat(detik) { t ->
            val x = t / detik
            fase += 2 * PI * (dari + (ke - dari) * x * x) / LAJU
            val sampul = sin(PI * x).toFloat()
            (sin(fase).toFloat() + sin(fase * 2).toFloat() * 0.15f) * sampul * keras
        }
    }

    /** Dengung parau untuk salah ketuk: pendek dan rendah, bukan alarm. */
    fun dengung(f: Float, detik: Float): FloatArray = buat(detik) { t ->
        var v = 0f
        for (n in 1..5) v += sinus(f * n, t) / n
        tanh(v * 1.2f) * serang(t, 0.004f) * exp(-t * 9f) * 0.55f
    }

    /** Gemuruh rendah bom: derau yang sudah disaring habis bagian desisnya. */
    fun gemuruh(detik: Float): FloatArray {
        val acak = Random(7)
        var a = 0f
        var b = 0f
        return buat(detik) { t ->
            val x = acak.nextFloat() * 2 - 1
            a += 0.018f * (x - a)
            b += 0.018f * (a - b)
            b * 9f * serang(t, 0.004f) * exp(-t * 5f)
        }
    }

    /** Gabungkan beberapa potongan dengan jeda (detik) dan kerasnya masing-masing. */
    fun susun(vararg bagian: Triple<FloatArray, Float, Float>): FloatArray {
        val n = bagian.maxOf { (d, jeda, _) -> (jeda * LAJU).toInt() + d.size }
        val hasil = FloatArray(n)
        for ((d, jeda, keras) in bagian) {
            val o = (jeda * LAJU).toInt()
            for (i in d.indices) hasil[o + i] += d[i] * keras
        }
        return hasil
    }
}

/** Seluruh efek suara. Urutan di enum = indeks di [KamusEfek]. */
enum class Efek {
    KETUK, BENAR, SALAH, BOM, EMAS, NYAWA, NAIK_LEVEL, GANTI_TARGET, HITUNG, MULAI,
    TAMAT, REKOR, SELESAI, BUKA, REBUT_LAWAN, BEKU, WUSH, ACAK, DEMAM, PEMBUKA, BABAK,
}

object KamusEfek {
    // C mayor pentatonik, tangga nada yang sama dengan musiknya: rentetan benar
    // selalu terdengar serasi dengan lagu yang sedang berjalan.
    val TANGGA = floatArrayOf(
        523.25f, 587.33f, 659.25f, 783.99f, 880f, 1046.5f, 1174.66f, 1318.51f, 1567.98f, 1760f, 2093f,
    )

    fun buat(e: Efek): FloatArray = with(Instrumen) {
        when (e) {
            Efek.KETUK -> susun(Triple(tok(900f), 0f, 0.9f), Triple(dum(260f, 160f, 0.06f), 0f, 0.35f))
            // Dimainkan di C5; Suara menaikkan nadanya mengikuti combo.
            Efek.BENAR -> susun(Triple(marimba(523.25f, 0.4f), 0f, 0.95f), Triple(tok(1900f), 0f, 0.25f))
            Efek.SALAH -> susun(Triple(dengung(110f, 0.26f), 0f, 0.9f), Triple(dum(180f, 70f, 0.2f), 0f, 0.6f))
            Efek.BOM -> susun(Triple(dum(210f, 34f, 0.85f, 1f, 16f), 0f, 1f), Triple(gemuruh(0.8f), 0f, 0.55f))
            Efek.EMAS -> susun(
                Triple(lonceng(1046.5f), 0f, 0.55f), Triple(lonceng(1318.5f), 0.055f, 0.5f),
                Triple(lonceng(1568f), 0.11f, 0.5f), Triple(lonceng(2093f, 0.9f), 0.165f, 0.55f),
            )
            Efek.NYAWA -> susun(
                Triple(lembut(659.3f, 0.16f), 0f, 0.9f), Triple(lembut(880f, 0.16f), 0.08f, 0.9f),
                Triple(lembut(1174.7f, 0.42f), 0.16f, 1f),
            )
            Efek.NAIK_LEVEL -> susun(
                Triple(marimba(523.25f), 0f, 0.8f), Triple(marimba(659.25f), 0.075f, 0.8f),
                Triple(marimba(783.99f), 0.15f, 0.8f), Triple(marimba(1046.5f, 0.9f), 0.225f, 1f),
                Triple(alas(floatArrayOf(261.6f, 329.6f, 392f), 0.9f), 0.2f, 0.5f),
                Triple(dum(150f, 60f, 0.35f), 0.225f, 0.55f), Triple(lonceng(2093f), 0.3f, 0.2f),
            )
            Efek.GANTI_TARGET -> susun(Triple(lonceng(880f, 0.35f), 0f, 0.45f), Triple(lonceng(1174.7f, 0.5f), 0.09f, 0.45f))
            Efek.HITUNG -> susun(Triple(lembut(523.25f, 0.18f, 0.7f), 0f, 0.8f), Triple(dum(150f, 80f, 0.12f), 0f, 0.5f))
            Efek.MULAI -> susun(Triple(lembut(1046.5f, 0.45f, 0.7f), 0f, 0.9f), Triple(lembut(1318.5f, 0.45f), 0f, 0.6f), Triple(dum(190f, 60f, 0.3f), 0f, 0.7f))
            Efek.TAMAT -> susun(
                Triple(marimba(659.25f), 0f, 0.8f), Triple(marimba(523.25f), 0.17f, 0.8f),
                Triple(marimba(440f), 0.34f, 0.8f), Triple(marimba(349.2f, 0.9f), 0.51f, 0.9f), Triple(dum(120f, 45f, 0.6f), 0.51f, 0.6f),
            )
            Efek.REKOR -> susun(
                Triple(marimba(523.25f), 0f, 0.7f), Triple(marimba(659.25f), 0.1f, 0.7f), Triple(marimba(783.99f), 0.2f, 0.7f),
                Triple(marimba(1046.5f, 0.8f), 0.3f, 0.9f), Triple(marimba(783.99f), 0.45f, 0.6f), Triple(marimba(1046.5f, 1.1f), 0.55f, 1f),
                Triple(alas(floatArrayOf(261.6f, 329.6f, 392f, 523.25f), 1.4f), 0.3f, 0.6f),
                Triple(lonceng(2093f, 1f), 0.6f, 0.25f), Triple(lonceng(2637f, 1f), 0.72f, 0.2f),
            )
            Efek.SELESAI -> susun(Triple(marimba(783.99f), 0f, 0.8f), Triple(marimba(1046.5f, 0.7f), 0.12f, 0.9f), Triple(dum(150f, 60f, 0.3f), 0.12f, 0.5f))
            Efek.BUKA -> susun(Triple(lonceng(784f), 0f, 0.4f), Triple(lonceng(1174.7f), 0.08f, 0.4f), Triple(lonceng(1568f, 0.9f), 0.16f, 0.5f))
            Efek.REBUT_LAWAN -> susun(Triple(petik(392f), 0f, 0.45f))
            Efek.BEKU -> susun(Triple(lembut(392f, 0.2f), 0f, 0.8f), Triple(lembut(293.7f, 0.45f), 0.15f, 0.8f), Triple(dum(110f, 50f, 0.4f), 0.15f, 0.7f))
            Efek.WUSH -> luncur(180f, 520f, 0.22f, 0.32f)
            Efek.ACAK -> susun(Triple(luncur(300f, 700f, 0.2f, 0.4f), 0f, 1f), Triple(luncur(700f, 300f, 0.2f, 0.4f), 0.14f, 1f))
            Efek.DEMAM -> susun(Triple(luncur(220f, 880f, 0.4f, 0.35f), 0f, 0.9f), Triple(alas(floatArrayOf(392f, 523.25f, 659.25f), 0.8f), 0.2f, 0.6f), Triple(dum(170f, 48f, 0.5f), 0.32f, 0.8f))
            // Pembuka babak bonus: luncuran naik, lalu tiga nada terang yang berhenti menggantung.
            Efek.BABAK -> susun(
                Triple(luncur(200f, 780f, 0.34f, 0.35f), 0f, 0.8f),
                Triple(marimba(783.99f), 0.2f, 0.75f), Triple(marimba(1046.5f), 0.29f, 0.8f), Triple(marimba(1318.5f, 0.9f), 0.38f, 0.95f),
                Triple(alas(floatArrayOf(392f, 523.25f, 659.25f), 1.1f), 0.3f, 0.5f),
                Triple(dum(160f, 52f, 0.4f), 0.38f, 0.7f), Triple(lonceng(2093f, 0.9f), 0.47f, 0.22f),
            )
            // Mengikuti naskah di Pembuka.kt: tombol putar menancap di 190 ms, tiga huruf mulai 520 ms.
            Efek.PEMBUKA -> susun(
                Triple(luncur(130f, 460f, 0.2f, 0.4f), 0f, 0.7f),
                Triple(dum(175f, 44f, 0.7f, 1f, 18f), 0.19f, 0.95f), Triple(marimba(261.63f, 0.6f), 0.19f, 0.5f), Triple(tok(700f), 0.19f, 0.5f),
                Triple(marimba(659.25f), 0.53f, 0.62f), Triple(marimba(783.99f), 0.6f, 0.66f), Triple(marimba(1046.5f, 0.9f), 0.67f, 0.8f),
                Triple(dum(150f, 66f, 0.3f), 0.67f, 0.45f),
                Triple(alas(floatArrayOf(261.63f, 329.63f, 392f, 523.25f), 1.3f), 0.5f, 0.42f),
                Triple(lonceng(1567.98f, 0.8f), 0.87f, 0.2f), Triple(lonceng(2093f, 0.9f), 0.95f, 0.2f),
            )
        }
    }
}
