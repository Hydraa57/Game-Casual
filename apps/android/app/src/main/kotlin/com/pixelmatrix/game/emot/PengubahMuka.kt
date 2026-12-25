package com.pixelmatrix.game.emot

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Mengubah foto jadi [MukaPixel], semuanya di HP.
 *
 * Kepalanya dipotong mengikuti titik muka dan pemisah latar dari [PembacaMuka]:
 * muka, telinga, dan rambut atau hijabnya ikut; leher, baju, dan latarnya tidak.
 * Sesudah itu terang-gelapnya dirapikan dan warnanya diringkas, dengan jatah
 * terbanyak untuk bagian mukanya. Di situlah orang dikenali.
 */
internal object PengubahMuka {
    private const val N = MukaPixel.SISI
    private const val TINTA = 0x2A174F

    /**
     * [foto] adalah pixel ARGB sebuah persegi [n]x[n]; yang di luar fotonya tembus
     * pandang. [jala] letak mukanya di persegi itu (0 sampai 1). [orang] dari
     * [PembacaMuka.orang] seukuran kisinya, atau `null` untuk memotong mukanya saja.
     */
    fun ubah(foto: IntArray, n: Int, jala: Jala, orang: FloatArray?, suara: SuaraMuka): MukaPixel {
        require(foto.size == n * n && n >= N)
        val warna = FloatArray(N * N * 3)
        val sah = kecilkan(foto, n, warna)
        val muka = isi(jala) { i -> sah[i] }
        val kepala = if (orang == null) haluskan(muka, muka, 2) else Kepala(warna, sah, muka, orang, jala).bentuk()
        rapikan(warna, kepala)
        tajamkan(warna)
        val palet = Warna.kelompok(warna, kepala.indices.filter { kepala[it] }.toIntArray(), MukaPixel.WARNA - 1, 8) { if (muka[it]) 2.5f else 1f }
        for (i in palet.indices) palet[i] = palet[i].roundToInt().coerceIn(0, 255).toFloat()
        val nomor = IntArray(N * N) { i ->
            when {
                kepala[i] -> 1 + Warna.terdekat(palet, warna, i)
                bertetangga(kepala, i) -> MukaPixel.WARNA
                else -> 0
            }
        }
        val daftar = List(palet.size / 3) { (palet[it * 3].toInt() shl 16) or (palet[it * 3 + 1].toInt() shl 8) or palet[it * 3 + 2].toInt() }
        return MukaPixel.susun(daftar + TINTA, nomor, suara, jala)
    }

    /** Rata-rata tiap petak ke [hasil] (r, g, b); mengembalikan petak mana yang seluruhnya di dalam foto. */
    private fun kecilkan(foto: IntArray, n: Int, hasil: FloatArray): BooleanArray = BooleanArray(N * N) { i ->
        val x0 = i % N * n / N; val x1 = max(x0 + 1, (i % N + 1) * n / N)
        val y0 = i / N * n / N; val y1 = max(y0 + 1, (i / N + 1) * n / N)
        var r = 0L; var g = 0L; var b = 0L; var tembus = false
        for (y in y0 until y1) for (x in x0 until x1) {
            val c = foto[y * n + x]
            if (c ushr 24 < 250) tembus = true
            r += (c ushr 16) and 0xFF; g += (c ushr 8) and 0xFF; b += c and 0xFF
        }
        val jumlah = ((x1 - x0) * (y1 - y0)).toFloat()
        hasil[i * 3] = r / jumlah; hasil[i * 3 + 1] = g / jumlah; hasil[i * 3 + 2] = b / jumlah
        !tembus
    }

    /** Petak yang tengahnya di dalam garis luar muka. */
    private inline fun isi(j: Jala, boleh: (Int) -> Boolean): BooleanArray {
        val m = BooleanArray(N * N)
        val garis = Jala.LUAR
        for (y in 0 until N) {
            val yy = y + 0.5f
            val potong = ArrayList<Float>(4)
            for (k in garis.indices) {
                val a = garis[k]; val b = garis[(k + 1) % garis.size]
                val ya = j.y(a) * N; val yb = j.y(b) * N
                if ((ya <= yy) != (yb <= yy)) potong += j.x(a) * N + (yy - ya) / (yb - ya) * (j.x(b) - j.x(a)) * N
            }
            potong.sort()
            for (k in 0 until potong.size / 2) for (x in 0 until N) if (x + 0.5f >= potong[k * 2] && x + 0.5f < potong[k * 2 + 1] && boleh(y * N + x)) m[y * N + x] = true
        }
        return m
    }

    private fun bertetangga(m: BooleanArray, i: Int): Boolean {
        val x = i % N; val y = i / N
        return (x > 0 && m[i - 1]) || (x < N - 1 && m[i + 1]) || (y > 0 && m[i - N]) || (y < N - 1 && m[i + N])
    }

    /** Tiap petak ikut suara terbanyak sekelilingnya, [kali] putaran; [tetap] tidak pernah hilang. */
    internal fun haluskan(m: BooleanArray, tetap: BooleanArray, kali: Int): BooleanArray {
        var kini = m
        repeat(kali) {
            val lama = kini
            kini = BooleanArray(N * N) { i ->
                val x = i % N; val y = i / N
                var ya = 0; var semua = 0
                for (yy in max(0, y - 1)..min(N - 1, y + 1)) for (xx in max(0, x - 1)..min(N - 1, x + 1)) { semua++; if (lama[yy * N + xx]) ya++ }
                ya * 2 > semua || (it == 0 && tetap[i] && ya * 3 > semua)
            }
        }
        return kini
    }

    /** Foto yang kusam atau kegelapan dirapikan sedikit saja; warna kulit aslinya dijaga. */
    private fun rapikan(d: FloatArray, kepala: BooleanArray) {
        val urut = FloatArray(kepala.count { it }); var n = 0
        for (i in kepala.indices) if (kepala[i]) urut[n++] = Warna.terang(d, i)
        if (n == 0) return
        urut.sort()
        val gelap = urut[n / 40]
        val cerah = urut[n - 1 - n / 40]
        val kali = (175f / max(1f, cerah - gelap)).coerceIn(1f, 1.14f)
        val geser = if (cerah < 125f) (125f - cerah) * 0.4f else 0f
        val pusat = (gelap + cerah) / 2
        for (i in 0 until N * N) {
            val lama = Warna.terang(d, i)
            val baru = (lama - pusat) * kali + pusat + geser
            for (c in 0..2) d[i * 3 + c] = (baru + (d[i * 3 + c] - lama) * kali).coerceIn(0f, 255f)
        }
    }

    private val SEBARAN = FloatArray(7) { exp(-(it - 3f).pow(2) / (2 * 1.1f * 1.1f)) }.let { s -> val j = s.sum(); FloatArray(7) { s[it] / j } }

    private fun tajamkan(d: FloatArray) {
        val datar = FloatArray(d.size)
        val kabur = FloatArray(d.size)
        for (i in 0 until N * N) for (c in 0..2) { var j = 0f; for (k in -3..3) j += SEBARAN[k + 3] * d[(i / N * N + (i % N + k).coerceIn(0, N - 1)) * 3 + c]; datar[i * 3 + c] = j }
        for (i in 0 until N * N) for (c in 0..2) { var j = 0f; for (k in -3..3) j += SEBARAN[k + 3] * datar[((i / N + k).coerceIn(0, N - 1) * N + i % N) * 3 + c]; kabur[i * 3 + c] = j }
        for (o in d.indices) d[o] = (d[o] + (d[o] - kabur[o]) * 0.5f).coerceIn(0f, 255f)
    }
}

/** Hitungan warna; gambarnya r, g, b berurutan per petak, daftarnya juga. */
internal object Warna {
    fun terang(d: FloatArray, i: Int) = d[i * 3] * 0.299f + d[i * 3 + 1] * 0.587f + d[i * 3 + 2] * 0.114f

    fun jarak(p: FloatArray, k: Int, d: FloatArray, i: Int): Float {
        val r = p[k * 3] - d[i * 3]; val g = p[k * 3 + 1] - d[i * 3 + 1]; val b = p[k * 3 + 2] - d[i * 3 + 2]
        return r * r * 0.9f + g * g * 1.5f + b * b * 0.6f
    }

    fun terdekat(p: FloatArray, d: FloatArray, i: Int): Int {
        var hasil = 0
        var dekat = Float.MAX_VALUE
        for (k in 0 until p.size / 3) { val j = jarak(p, k, d, i); if (j < dekat) { dekat = j; hasil = k } }
        return hasil
    }

    fun jarakTerdekat(p: FloatArray, d: FloatArray, i: Int): Float {
        var dekat = 1e9f
        for (k in 0 until p.size / 3) dekat = min(dekat, jarak(p, k, d, i))
        return dekat
    }

    /** K-means dengan titik awal yang tersebar menurut terang-gelap, jadi hasilnya selalu sama. */
    inline fun kelompok(d: FloatArray, isi: IntArray, k: Int, putaran: Int, bobot: (Int) -> Float = { 1f }): FloatArray {
        if (isi.isEmpty()) return FloatArray(k * 3)
        val urut = isi.sortedBy { terang(d, it) }
        val p = FloatArray(k * 3) { val i = urut[((it / 3 * 2 + 1) * urut.size / (k * 2)).coerceAtMost(urut.size - 1)]; d[i * 3 + it % 3] }
        val berat = FloatArray(isi.size) { bobot(isi[it]) }
        val sisa = FloatArray(isi.size)
        repeat(putaran) {
            val jumlah = FloatArray(k * 4)
            for (n in isi.indices) {
                val i = isi[n]
                val m = terdekat(p, d, i)
                sisa[n] = jarak(p, m, d, i) * berat[n]
                for (c in 0..2) jumlah[m * 4 + c] += d[i * 3 + c] * berat[n]
                jumlah[m * 4 + 3] += berat[n]
            }
            for (m in 0 until k) {
                if (jumlah[m * 4 + 3] > 0) { for (c in 0..2) p[m * 3 + c] = jumlah[m * 4 + c] / jumlah[m * 4 + 3]; continue }
                // Kelompok yang kosong dipindah ke warna yang paling belum terwakili.
                var n = 0
                for (q in sisa.indices) if (sisa[q] > sisa[n]) n = q
                for (c in 0..2) p[m * 3 + c] = d[isi[n] * 3 + c]
                sisa[n] = 0f
            }
        }
        return p
    }
}

/** Memisahkan kepala (muka, telinga, rambut atau hijab) dari leher, baju, dan latarnya. */
private class Kepala(private val d: FloatArray, private val sah: BooleanArray, private val muka: BooleanArray, private val orang: FloatArray, private val j: Jala) {
    private val semua = 0 until N * N
    private val ada = BooleanArray(N * N) { (orang[it] > 0.5f && sah[it]) || muka[it] }
    private val dagu = j.y(Jala.DAGU) * N
    private val hidung = j.y(Jala.HIDUNG) * N
    private val dahi = j.y(Jala.DAHI) * N
    private val mata = (j.y(33) + j.y(263)) / 2 * N
    private val tengahX = (j.x(234) + j.x(454)) / 2 * N
    private val lebarRahang = (j.x(454) - j.x(234)) / 2 * N

    fun bentuk(): BooleanArray {
        val kulit = intArrayOf(205, 425, 151, 50, 280).flatMap { tengah(j.x(it) * N, j.y(it) * N).toList() }.toFloatArray()
        val keKulit = FloatArray(N * N) { Warna.jarakTerdekat(kulit, d, it) }
        // Contoh warna rambut, topi, atau hijabnya diambil dari atas dahi.
        var atas = semua.filter { orang[it] > 0.8f && sah[it] && !muka[it] && it / N + 0.5f < dahi + N * 0.05f }
        if (atas.size < 30) atas = semua.filter { ada[it] && it / N + 0.5f < dahi + N * 0.02f }
        val penutup = if (atas.size < 10) FloatArray(0) else Warna.kelompok(d, atas.toIntArray(), 5, 8).let { p ->
            (0 until 5).filter { k -> (0 until kulit.size / 3).minOf { Warna.jarak(kulit, it, p, k) } > 1500f }.flatMap { listOf(p[it * 3], p[it * 3 + 1], p[it * 3 + 2]) }.toFloatArray()
        }
        val kePenutup = FloatArray(N * N) { Warna.jarakTerdekat(penutup, d, it) }
        val luar = semua.filter { orang[it] < 0.2f && sah[it] }
        val latar = if (luar.size > 60) Warna.kelompok(d, luar.toIntArray(), 10, 8) else FloatArray(0)
        val keLatar = FloatArray(N * N) { Warna.jarakTerdekat(latar, d, it) }
        // Latar yang ikut terbawa: warnanya jelas milik latar, bukan rambut atau kulit.
        val nyasar = BooleanArray(N * N) { i -> val a = min(kePenutup[i], keKulit[i]); (keLatar[i] < 3000f && keLatar[i] * 2.5f < a && a > 1800f) || (keLatar[i] < 6000f && keLatar[i] * 2f < a && a > 6000f) }
        val mirip = BooleanArray(N * N) { ada[it] && !nyasar[it] && kePenutup[it] < 4200f && kePenutup[it] < keKulit[it] }

        // Seberapa jauh tiap petak dari sisi mukanya, mendatar; negatif di dalamnya.
        val samping = FloatArray(N * N)
        for (y in 0 until N) {
            var kiri = N / 2; var kanan = N / 2
            val isi = (0 until N).filter { muka[y * N + it] }
            if (isi.isNotEmpty()) { kiri = isi.first(); kanan = isi.last() + 1 }
            for (x in 0 until N) samping[y * N + x] = if (x + 0.5f < N / 2f) kiri - x - 0.5f else x + 0.5f - kanan
        }
        val rahang = FloatArray(N) { garisRahang(it + 0.5f) }
        val hijab = berhijab(mirip, samping)

        var h = BooleanArray(N * N)
        for (y in 0 until N) for (x in 0 until N) {
            val i = y * N + x
            val yy = y + 0.5f
            h[i] = when {
                muka[i] -> true
                !ada[i] || nyasar[i] -> false
                yy < mata - N * 0.02f -> kePenutup[i] < 9000f || keKulit[i] < 5000f || penutup.isEmpty()
                samping[i] > 0 && samping[i] < N * 0.085f && yy < hidung + N * 0.05f -> true // telinga
                !mirip[i] -> false
                // Jenggot boleh sedikit melewati dagu; selebihnya itu baju yang warnanya mirip.
                !hijab && rahang[x] > 0 && yy - rahang[x] > N * 0.05f && abs(x + 0.5f - tengahX) < lebarRahang * 0.5f -> false
                // Rambut dan hijab turun dari atas, tidak muncul tiba-tiba di bawah. Yang
                // tertutup telinga boleh terputus sebentar.
                else -> y > 0 && (h[i - N] || (x > 0 && h[i - N - 1]) || (x < N - 1 && h[i - N + 1]) || (2..N / 6).any { y - it >= 0 && mirip[i - it * N] && h[i - it * N] })
            }
        }
        for (i in semua) if (h[i] && diLuarBingkai(i)) h[i] = false
        h = buangSerpihan(h)
        h = PengubahMuka.haluskan(h, muka, 3)
        h = satuBagian(h)
        bersihkanTepi(h, kePenutup, keKulit, keLatar)
        return h
    }

    /** Warna tengah (median) dari petak 5x5. */
    private fun tengah(x: Float, y: Float): FloatArray {
        val cx = x.toInt().coerceIn(2, N - 3); val cy = y.toInt().coerceIn(2, N - 3)
        return FloatArray(3) { c -> FloatArray(25) { d[((cy + it / 5 - 2) * N + cx + it % 5 - 2) * 3 + c] }.also { it.sort() }[12] }
    }

    private fun garisRahang(x: Float): Float {
        val g = Jala.BAWAH
        for (k in 0 until g.size - 1) {
            val a = j.x(g[k]) * N; val b = j.x(g[k + 1]) * N
            if (x >= a && x < b) return j.y(g[k]) * N + (x - a) / (b - a) * (j.y(g[k + 1]) - j.y(g[k])) * N
        }
        return -1f
    }

    /** Kainnya ada di kedua sisi muka dari mata sampai rahang, dan tepat di bawah dagu. */
    private fun berhijab(mirip: BooleanArray, samping: FloatArray): Boolean {
        fun bagian(pilih: (Int, Float, Float) -> Boolean): Float {
            var ya = 0; var n = 0
            for (i in semua) if (pilih(i, i % N + 0.5f, i / N + 0.5f)) { n++; if (mirip[i]) ya++ }
            return if (n < 4) 0f else ya / n.toFloat()
        }
        if (bagian { _, x, y -> abs(x - j.x(Jala.DAGU) * N) < N * 0.12f && y > dagu + N * 0.02f && y < dagu + N * 0.09f } < 0.7f) return false
        for (k in 0..2) for (kiri in listOf(true, false)) {
            val y0 = mata - N * 0.04f + (dagu - mata) * k / 3; val y1 = y0 + (dagu - mata) / 3
            if (bagian { i, x, y -> samping[i] > 0 && samping[i] < N * 0.06f && (x < N / 2f) == kiri && y > y0 && y < y1 } < 0.7f) return false
        }
        return true
    }

    /** Sudut dan ujung bawahnya dibulatkan supaya rambutnya tidak terpotong lurus oleh tepi foto. */
    private fun diLuarBingkai(i: Int): Boolean {
        val x = abs(i % N + 0.5f - N / 2f) / (N / 2f)
        val y = i / N + 0.5f
        if ((x / 1.005f).pow(5) + (abs(y - N / 2f) / (N / 2f) / 1.005f).pow(5) > 1f) return true
        return !muka[i] && y > N * 0.74f && x * x + ((y - N * 0.74f) / (N * 0.262f)).pow(2) > 1f
    }

    /** Yang tipis dan tidak menempel dibuang: dikikis dua petak, lalu ditebalkan lagi. */
    private fun buangSerpihan(h: BooleanArray): BooleanArray {
        fun sekitar(m: BooleanArray, i: Int, cari: Boolean): Boolean {
            val x = i % N; val y = i / N
            for (yy in max(0, y - 1)..min(N - 1, y + 1)) for (xx in max(0, x - 1)..min(N - 1, x + 1)) if (m[yy * N + xx] == cari) return true
            return false
        }
        var m = h
        repeat(2) { val a = m; m = BooleanArray(N * N) { !sekitar(a, it, false) } }
        repeat(2) { val a = m; m = BooleanArray(N * N) { sekitar(a, it, true) } }
        return BooleanArray(N * N) { (m[it] && h[it]) || muka[it] }
    }

    /** Hanya bagian yang tersambung dengan mukanya, tanpa lubang di dalam. */
    private fun satuBagian(m: BooleanArray): BooleanArray {
        fun rambat(awal: List<Int>, boleh: (Int) -> Boolean): BooleanArray {
            val sudah = BooleanArray(N * N)
            val antre = ArrayDeque(awal.filter(boleh))
            antre.forEach { sudah[it] = true }
            while (antre.isNotEmpty()) {
                val i = antre.removeFirst()
                val x = i % N; val y = i / N
                fun coba(k: Int) { if (!sudah[k] && boleh(k)) { sudah[k] = true; antre += k } }
                if (x > 0) coba(i - 1)
                if (x < N - 1) coba(i + 1)
                if (y > 0) coba(i - N)
                if (y < N - 1) coba(i + N)
            }
            return sudah
        }
        val utama = rambat(semua.filter { muka[it] }) { m[it] }
        val luar = rambat(semua.filter { it % N == 0 || it % N == N - 1 || it / N == 0 || it / N == N - 1 }) { !utama[it] }
        return BooleanArray(N * N) { !luar[it] }
    }

    /**
     * Petak di tepi kepala biasanya campuran rambut dan latar, dan terlihat seperti
     * pinggiran yang kotor. Warnanya diganti dengan warna di sebelah dalamnya.
     */
    private fun bersihkanTepi(h: BooleanArray, kePenutup: FloatArray, keKulit: FloatArray, keLatar: FloatArray) {
        val dalam = IntArray(N * N) { if (h[it]) 9 else 0 }
        for (k in 1..3) for (i in semua) if (dalam[i] == 9) {
            val x = i % N; val y = i / N
            if (x == 0 || y == 0 || x == N - 1 || y == N - 1 || dalam[i - 1] == k - 1 || dalam[i + 1] == k - 1 || dalam[i - N] == k - 1 || dalam[i + N] == k - 1) dalam[i] = k
        }
        val kotor = BooleanArray(N * N) { h[it] && !muka[it] && (dalam[it] == 1 || (dalam[it] <= 3 && keLatar[it] < min(kePenutup[it], keKulit[it]))) }
        val asli = d.copyOf()
        for (i in semua) {
            if (!kotor[i]) continue
            val x = i % N; val y = i / N
            var dekat = Float.MAX_VALUE
            for (yy in max(0, y - 4)..min(N - 1, y + 4)) for (xx in max(0, x - 4)..min(N - 1, x + 4)) {
                val k = yy * N + xx
                if (!h[k] || kotor[k]) continue
                val jauh = (xx - x) * (xx - x) + (yy - y) * (yy - y) + if (abs(xx - N / 2) >= abs(x - N / 2)) 0.5f else 0f
                if (jauh < dekat) { dekat = jauh; for (c in 0..2) d[i * 3 + c] = asli[k * 3 + c] }
            }
        }
    }

    private companion object { const val N = MukaPixel.SISI }
}
