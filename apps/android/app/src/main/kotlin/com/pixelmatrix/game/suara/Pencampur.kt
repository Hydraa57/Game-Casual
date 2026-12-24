package com.pixelmatrix.game.suara

import kotlin.math.min
import kotlin.math.tanh

/** Suasana lagu; mengatur lapisan mana yang bunyi. */
enum class Suasana { DIAM, MENU, MAIN }

/**
 * Mesin campur: efek suara dan musik adaptif dalam satu aliran stereo.
 *
 * Murni hitungan, tidak tahu apa-apa soal Android, jadi hasilnya bisa dirender
 * ke berkas di dalam test. [isi] tidak mengalokasikan apa pun: ia dipanggil dari
 * thread audio, dan satu jeda pengumpul sampah di sana terdengar sebagai "krek".
 */
class Pencampur {
    // ---- perintah dari luar (dibaca thread audio) ----
    @Volatile var volumeMusik = 0.6f
    @Volatile var volumeEfek = 0.9f
    @Volatile var suasana = Suasana.DIAM
    /** 0 tenang, 1 nyaris kalah: tempo naik, ada denyut rendah. */
    @Volatile var tegang = 0f
    /** 0..3, dari combo: tiap tingkat menambah satu lapisan musik. */
    @Volatile var semangat = 0
    /** Musik diredam saat dijeda, seperti terdengar dari balik pintu. */
    @Volatile var redam = false

    // ---- suara yang sedang berbunyi ----
    private val data = arrayOfNulls<FloatArray>(SUARA)
    private val posisi = DoubleArray(SUARA)
    private val laju = DoubleArray(SUARA)
    private val kiri = FloatArray(SUARA)
    private val kanan = FloatArray(SUARA)
    private val musik = BooleanArray(SUARA)
    private val tunda = IntArray(SUARA)

    // Antrean dari thread UI ke thread audio, tanpa kunci di sisi audio.
    private val antre = java.util.concurrent.ArrayBlockingQueue<Permintaan>(64)

    private class Permintaan(val data: FloatArray, val laju: Double, val keras: Float, val geser: Float)

    private var volHalus = 0f
    private var saringKiri = 0f
    private var saringKanan = 0f
    private var potong = 0.9f

    // ---- musik ----
    private var langkah = 0
    private var sampaiLangkah = 0
    private var suasanaLama = Suasana.DIAM

    private val marimba = Array(NADA.size) { Instrumen.marimba(NADA[it], 0.42f) }
    private val petik = Array(NADA.size) { Instrumen.petik(NADA[it]) }
    private val bas = Array(4) { Instrumen.bas(AKAR[it]) }
    private val basLima = Array(4) { Instrumen.bas(AKAR[it] * 1.5f, 0.3f) }
    private val alas = Array(4) { Instrumen.alas(AKOR[it], 2.3f) }
    private val kick = Instrumen.dum(140f, 46f, 0.24f, 0.9f)
    private val tok = Instrumen.tok(1250f)
    private val tokRendah = Instrumen.tok(760f)
    private val denyut = Instrumen.dum(92f, 60f, 0.17f, 0.8f)

    /** Minta satu bunyi. Aman dipanggil dari thread mana pun. */
    fun bunyikan(data: FloatArray, laju: Float = 1f, keras: Float = 1f, geser: Float = 0f) {
        antre.offer(Permintaan(data, laju.toDouble(), keras, geser.coerceIn(-1f, 1f)))
    }

    private fun mulai(d: FloatArray, l: Double, keras: Float, geser: Float, dariMusik: Boolean, tundaan: Int) {
        var slot = -1
        var tertua = 0.0
        for (i in 0 until SUARA) {
            if (data[i] == null) { slot = i; break }
            val maju = posisi[i] / data[i]!!.size
            if (maju >= tertua) { tertua = maju; slot = i }
        }
        if (slot < 0) return
        data[slot] = d
        posisi[slot] = 0.0
        laju[slot] = l
        kiri[slot] = keras * min(1f, 1f - geser)
        kanan[slot] = keras * min(1f, 1f + geser)
        musik[slot] = dariMusik
        tunda[slot] = tundaan
    }

    /** Isi [frame] pasang sampel kiri-kanan ke [keluar]. */
    fun isi(keluar: ShortArray, frame: Int) {
        while (true) {
            val p = antre.poll() ?: break
            mulai(p.data, p.laju, p.keras, p.geser, false, 0)
        }

        val s = suasana
        if (s != suasanaLama) {
            if (suasanaLama == Suasana.DIAM) { langkah = 0; sampaiLangkah = 0 }
            suasanaLama = s
        }
        if (s != Suasana.DIAM) {
            var i = sampaiLangkah
            while (i < frame) {
                mainkanLangkah(s, i)
                i += (LAJU * 60.0 / (BPM + (BPM_TEGANG - BPM) * tegang) / 4).toInt()
                langkah = (langkah + 1) % PANJANG
            }
            sampaiLangkah = i - frame
        }

        val volTuju = if (s == Suasana.DIAM) 0f else volumeMusik * 0.62f
        val potongTuju = if (redam) 0.045f else 0.9f
        val volFx = volumeEfek * 0.85f
        for (n in 0 until frame) {
            volHalus += (volTuju - volHalus) * 0.0006f
            potong += (potongTuju - potong) * 0.0002f
            var mk = 0f
            var mn = 0f
            var ek = 0f
            var en = 0f
            for (i in 0 until SUARA) {
                val d = data[i] ?: continue
                if (tunda[i] > 0) { tunda[i]--; continue }
                val p = posisi[i]
                val a = p.toInt()
                if (a >= d.size - 1) { data[i] = null; continue }
                val f = (p - a).toFloat()
                val v = d[a] + (d[a + 1] - d[a]) * f
                posisi[i] = p + laju[i]
                if (musik[i]) { mk += v * kiri[i]; mn += v * kanan[i] } else { ek += v * kiri[i]; en += v * kanan[i] }
            }
            saringKiri += potong * (mk - saringKiri)
            saringKanan += potong * (mn - saringKanan)
            // tanh sebagai pembatas: ledakan bom di tengah musik ramai tidak pecah.
            keluar[n * 2] = (tanh(saringKiri * volHalus + ek * volFx) * 30000f).toInt().toShort()
            keluar[n * 2 + 1] = (tanh(saringKanan * volHalus + en * volFx) * 30000f).toInt().toShort()
        }
    }

    private fun mainkanLangkah(s: Suasana, o: Int) {
        val bar = langkah / 16
        val d = langkah % 16
        val akor = PROGRESI[bar]
        val menu = s == Suasana.MENU
        val lapis = if (menu) 0 else semangat + 1

        // Alas akor: tebal di menu, tipis saat bermain.
        if (d == 0) mulai(alas[akor], 1.0, if (menu) 0.34f else 0.16f, 0f, true, o)

        // Bas.
        if (menu) {
            if (d == 0) mulai(bas[akor], 1.0, 0.42f, 0f, true, o)
        } else {
            if (d == 0 || d == 6 || d == 10) mulai(bas[akor], 1.0, 0.55f, 0f, true, o)
            if (d == 14) mulai(basLima[akor], 1.0, 0.4f, 0f, true, o)
        }

        // Melodi marimba.
        val nada = MELODI[langkah]
        if (nada >= 0 && (!menu || langkah % 4 == 0)) {
            mulai(marimba[nada], 1.0, if (menu) 0.26f else 0.34f, -0.18f, true, o)
        }

        // Iringan petik dari nada akor, di sela ketukan.
        if (lapis >= 1 && d % 4 == 2) {
            val i = ARPEGIO[akor][(langkah / 4) % 3]
            mulai(petik[i], 1.0, 0.2f, 0.35f, true, o)
        }
        // Combo 5+: arpeggio jadi rapat, ketukan kayu masuk.
        if (lapis >= 2) {
            if (d % 2 == 1) mulai(petik[ARPEGIO[akor][(langkah / 2) % 3]], 2.0, 0.13f, 0.5f, true, o)
            if (d % 4 == 2) mulai(tok, 1.0, 0.3f, 0.2f, true, o)
        }
        // Combo 10+: kick penuh.
        if (lapis >= 3) {
            if (d % 4 == 0) mulai(kick, 1.0, 0.75f, 0f, true, o)
            if (d == 4 || d == 12) mulai(tokRendah, 1.0, 0.5f, -0.1f, true, o)
        } else if (lapis >= 1 && d % 8 == 0) {
            mulai(kick, 1.0, 0.4f, 0f, true, o)
        }
        // Combo 20+: denting tinggi menari di atasnya.
        if (lapis >= 4 && d % 4 == 0) {
            mulai(marimba[ARPEGIO[akor][(langkah / 4) % 3]], 2.0, 0.2f, 0.4f, true, o)
        }
        // Nyaris kalah: degup jantung.
        if (tegang > 0.5f && (d % 8 == 0 || d % 8 == 2)) {
            mulai(denyut, 1.0, 0.85f * tegang, 0f, true, o)
        }
    }

    private companion object {
        const val SUARA = 40
        const val BPM = 116.0
        const val BPM_TEGANG = 140.0
        const val PANJANG = 128

        // C mayor pentatonik dari G4 sampai E6.
        val NADA = floatArrayOf(392f, 440f, 523.25f, 587.33f, 659.25f, 783.99f, 880f, 1046.5f, 1174.66f, 1318.51f)
        // Akor I, V, vi, IV, urutan yang sama dengan versi web.
        val AKAR = floatArrayOf(65.41f, 98f, 110f, 87.31f)
        val AKOR = arrayOf(
            floatArrayOf(261.63f, 329.63f, 392f),
            floatArrayOf(246.94f, 293.66f, 392f),
            floatArrayOf(261.63f, 329.63f, 440f),
            floatArrayOf(261.63f, 349.23f, 440f),
        )
        val ARPEGIO = arrayOf(intArrayOf(2, 4, 5), intArrayOf(0, 3, 5), intArrayOf(1, 2, 4), intArrayOf(1, 2, 6))
        val PROGRESI = intArrayOf(0, 1, 2, 3, 0, 1, 3, 1)

        // Delapan bar, satu angka per seperenam belas; -1 diam.
        val MELODI: IntArray = listOf(
            "4..5..4.2...3.2.", "3..4..3.0...2...", "2..4..5.6...5.4.", "6..5..4.2.......",
            "4..5..7.5...4.5.", "8..7..5.3...4...", "6..6.5.4..2.3.4.", "3...5...3...0...",
        ).joinToString("").map { if (it == '.') -1 else it.digitToInt() }.toIntArray()
    }
}
