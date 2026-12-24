package com.pixelmatrix.game.suara

import kotlin.math.abs
import kotlin.math.max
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
class Pencampur(sampel: Sampel) {
    // ---- perintah dari luar (dibaca thread audio) ----
    @Volatile var volumeMusik = 0.8f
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
    /** Sisa sampel sebelum not dilepas; -1 berarti dibiarkan habis sendiri. */
    private val sisa = IntArray(SUARA)
    private val lepas = FloatArray(SUARA)

    // Antrean dari thread UI ke thread audio, tanpa kunci di sisi audio.
    private val antre = java.util.concurrent.ArrayBlockingQueue<Permintaan>(64)

    private class Permintaan(val data: FloatArray, val laju: Double, val keras: Float, val geser: Float)

    private var volHalus = 0f
    private var saringKiri = 0f
    private var saringKanan = 0f
    private var potong = 0.9f

    // ---- musik ----
    private val lagu = Lagu(sampel)
    private var langkah = 0
    private var sampaiLangkah = 0
    private var suasanaLama = Suasana.DIAM
    private var tempo = BPM_MENU
    private val denyut = Instrumen.dum(92f, 60f, 0.17f, 0.8f)

    // ---- ruang (gema pendek) dan pembatas ----
    private val gema = Array(4) { FloatArray(PANJANG_GEMA[it]) }
    private val posGema = IntArray(4)
    private val redamGema = FloatArray(4)
    private var ikutiEfek = 0f
    private val tahanKiri = FloatArray(PANDANG)
    private val tahanKanan = FloatArray(PANDANG)
    private var posTahan = 0
    private var tekan = 1f

    /** Minta satu bunyi. Aman dipanggil dari thread mana pun. */
    fun bunyikan(data: FloatArray, laju: Float = 1f, keras: Float = 1f, geser: Float = 0f) {
        antre.offer(Permintaan(data, laju.toDouble(), keras, geser.coerceIn(-1f, 1f)))
    }

    private fun mulai(d: FloatArray, l: Double, keras: Float, geser: Float, dariMusik: Boolean, tundaan: Int, panjang: Int = -1) {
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
        sisa[slot] = panjang
        lepas[slot] = 1f
    }

    /** Isi [frame] pasang sampel kiri-kanan ke [keluar]. */
    fun isi(keluar: ShortArray, frame: Int) {
        while (true) {
            val p = antre.poll() ?: break
            mulai(p.data, p.laju, p.keras, p.geser, false, 0)
        }

        val s = suasana
        if (s != suasanaLama) {
            // Masuk permainan selalu mulai dari pengait lagunya, bukan dari tengah.
            if (suasanaLama == Suasana.DIAM || s == Suasana.MAIN) { langkah = 0; sampaiLangkah = 0 }
            if (suasanaLama == Suasana.DIAM) tempo = if (s == Suasana.MENU) BPM_MENU else BPM
            suasanaLama = s
        }
        if (s != Suasana.DIAM) {
            var i = sampaiLangkah
            while (i < frame) {
                val dasar = if (s == Suasana.MENU) BPM_MENU else BPM + semangat * 2
                val tuju = dasar + (BPM_TEGANG - dasar) * tegang
                tempo += (tuju - tempo) * 0.12
                val lama = LAJU * 60.0 / tempo / 4
                // Seperenam belas genap sedikit terlambat: dari sinilah pantulannya.
                mainkanLangkah(s, i + if (langkah % 2 == 1) (lama * AYUNAN).toInt() else 0, lama)
                i += lama.toInt()
                langkah = (langkah + 1) % Lagu.PANJANG
            }
            sampaiLangkah = i - frame
        }

        val volTuju = if (s == Suasana.DIAM) 0f else volumeMusik * GAIN_MUSIK
        val potongTuju = if (redam) 0.045f else 0.95f
        val volFx = volumeEfek * GAIN_EFEK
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
                var v = d[a] + (d[a + 1] - d[a]) * f
                posisi[i] = p + laju[i]
                if (sisa[i] == 0) {
                    lepas[i] *= PELEPASAN
                    if (lepas[i] < 0.004f) { data[i] = null; continue }
                    v *= lepas[i]
                } else if (sisa[i] > 0) sisa[i]--
                if (musik[i]) { mk += v * kiri[i]; mn += v * kanan[i] } else { ek += v * kiri[i]; en += v * kanan[i] }
            }
            saringKiri += potong * (mk - saringKiri)
            saringKanan += potong * (mn - saringKanan)
            ek *= volFx
            en *= volFx

            // Musik menepi sebentar saat ada efek, supaya ketukan pemain selalu paling jelas.
            val kerasEfek = max(abs(ek), abs(en))
            ikutiEfek += (kerasEfek - ikutiEfek) * if (kerasEfek > ikutiEfek) 0.01f else 0.00012f
            val tepi = volHalus * (1f - 0.38f * min(1f, ikutiEfek * 1.6f))
            val lk = saringKiri * tepi
            val ln = saringKanan * tepi

            // Ruang kecil di sekeliling semuanya, supaya rekaman yang beda-beda terasa sekamar.
            val g0 = gema[0][posGema[0]]
            val g1 = gema[1][posGema[1]]
            val g2 = gema[2][posGema[2]]
            val g3 = gema[3][posGema[3]]
            val masukKiri = (lk + ek * 0.6f) * 0.32f
            val masukKanan = (ln + en * 0.6f) * 0.32f
            serapGema(0, masukKiri + (g0 + g1 + g2 + g3) * PANTUL)
            serapGema(1, masukKanan + (g0 - g1 + g2 - g3) * PANTUL)
            serapGema(2, masukKiri + (g0 + g1 - g2 - g3) * PANTUL)
            serapGema(3, masukKanan + (g0 - g1 - g2 + g3) * PANTUL)

            tulis(keluar, n, lk + ek + (g0 + g2) * 0.3f, ln + en + (g1 + g3) * 0.3f)
        }
    }

    private fun serapGema(i: Int, v: Float) {
        redamGema[i] += (v - redamGema[i]) * 0.55f
        val g = gema[i]
        g[posGema[i]] = redamGema[i]
        posGema[i] = if (posGema[i] + 1 == g.size) 0 else posGema[i] + 1
    }

    /**
     * Pembatas yang melihat ke depan 2,7 ms.
     *
     * Puncak yang mau lewat sudah ditekan sebelum ia sampai, jadi lagunya bisa
     * dibuat keras tanpa pecah, dan tanpa bengek seperti kalau hanya dipotong.
     */
    private fun tulis(keluar: ShortArray, n: Int, kiri: Float, kanan: Float) {
        val puncak = max(abs(kiri), abs(kanan))
        val tuju = if (puncak > BATAS) BATAS / puncak else 1f
        if (tuju < tahanTekan) { tahanTekan = tuju; lamaTahan = PANDANG } else if (lamaTahan > 0) lamaTahan-- else tahanTekan += (1f - tahanTekan) * 0.00035f
        tekan += (tahanTekan - tekan) * if (tahanTekan < tekan) 0.045f else 0.004f
        val a = tahanKiri[posTahan] * tekan
        val b = tahanKanan[posTahan] * tekan
        tahanKiri[posTahan] = kiri
        tahanKanan[posTahan] = kanan
        posTahan = if (posTahan + 1 == PANDANG) 0 else posTahan + 1
        keluar[n * 2] = (halus(a) * 32000f).toInt().toShort()
        keluar[n * 2 + 1] = (halus(b) * 32000f).toInt().toShort()
    }

    private var tahanTekan = 1f
    private var lamaTahan = 0

    /** Jaring terakhir: lurus sampai 0,9, melengkung sesudahnya, tidak pernah lewat 1. */
    private fun halus(v: Float): Float {
        val x = abs(v)
        if (x <= 0.9f) return v
        val y = 0.9f + 0.1f * tanh((x - 0.9f) * 10f)
        return if (v < 0) -y else y
    }

    private fun mainkanLangkah(s: Suasana, o: Int, lama: Double) {
        val menu = s == Suasana.MENU
        val lapis = if (menu) 0 else semangat + 1
        for (b in lagu.langkah[langkah]) {
            if (b.dari > lapis || (b.menuSaja && !menu)) continue
            mulai(b.data, b.laju, b.keras, b.geser, true, o, if (b.panjang > 0) (b.panjang * lama * 0.92).toInt() else -1)
        }
        // Nyaris kalah: degup jantung.
        val d = langkah % 16
        if (tegang > 0.5f && (d % 8 == 0 || d % 8 == 2)) mulai(denyut, 1.0, 0.8f * tegang, 0f, true, o)
    }

    private companion object {
        const val SUARA = 56
        const val BPM_MENU = 114.0
        const val BPM = 126.0
        const val BPM_TEGANG = 148.0
        const val AYUNAN = 0.16
        const val GAIN_MUSIK = 0.62f
        const val GAIN_EFEK = 1.05f
        const val BATAS = 0.88f
        const val PANDANG = 128
        const val PANTUL = 0.36f
        /** Kira-kira 45 ms sampai hening setelah not dilepas. */
        const val PELEPASAN = 0.9975f
        val PANJANG_GEMA = intArrayOf(1103, 1429, 1777, 2131)
    }
}
