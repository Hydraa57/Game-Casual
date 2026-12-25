package com.pixelmatrix.game.emot

import android.graphics.Bitmap
import android.util.Base64
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** Suara untuk emot muka sendiri. Urutannya ikut tersimpan: jangan ditukar. */
enum class SuaraMuka { COWOK, CEWEK }

/**
 * Muka pemain sebagai gambar 64x64 kotak dengan 63 warna.
 *
 * Hanya bentuk inilah yang disimpan dan dikirim ke teman seroom. Foto aslinya
 * dibaca sekali di HP, diubah [PengubahMuka], lalu dilepas. Susunan byte-nya sama
 * dengan yang diperiksa server (lihat `FACE_BYTES` di `constants/game.ts`).
 */
class MukaPixel private constructor(private val data: ByteArray) {
    val suara: SuaraMuka get() = SuaraMuka.entries[data[1].toInt()]
    /** Di baris mana mulutnya; jaraknya dari mata beda-beda tiap orang. */
    val barisMulut: Int get() = data[2].toInt()

    /** Warna tiap kotak (ARGB), 0 kalau tembus pandang. */
    val kotak: IntArray = IntArray(SISI * SISI) { i ->
        val n = nomor(data, i)
        if (n == 0) 0 else { val o = KEPALA + (n - 1) * 3; (0xFF shl 24) or (u8(o) shl 16) or (u8(o + 1) shl 8) or u8(o + 2) }
    }

    private fun u8(o: Int) = data[o].toInt() and 0xFF

    /** Muka apa adanya, 64x64; dibesarkan tanpa dihaluskan supaya tetap kotak-kotak. */
    val gambar: Bitmap by lazy { Bitmap.createBitmap(kotak, SISI, SISI, Bitmap.Config.ARGB_8888) }

    // Satu topeng per tempat pemakaian: gambarnya ditimpa tiap frame, jadi tidak
    // boleh dipakai dua emot yang tampil bersamaan.
    private val topeng = HashMap<String, TopengMuka>()
    internal fun topeng(tempat: String): TopengMuka = topeng.getOrPut(tempat) { TopengMuka(this) }

    fun bersuara(s: SuaraMuka): MukaPixel = MukaPixel(data.copyOf().also { it[1] = s.ordinal.toByte() })

    fun byte(): ByteArray = data.copyOf()
    fun teks(): String = Base64.encodeToString(data, Base64.NO_WRAP)

    override fun equals(other: Any?) = other is MukaPixel && other.data.contentEquals(data)
    override fun hashCode() = data.contentHashCode()

    companion object {
        const val SISI = 64
        const val WARNA = 63
        const val KEPALA = 3
        const val ISI = KEPALA + WARNA * 3
        const val UKURAN = ISI + SISI * SISI * 6 / 8
        private const val VERSI: Byte = 1

        // Letak bagian muka di dalam 64x64. Pemain memaskan fotonya ke garis ini,
        // jadi tiap ekspresi tahu di mana mata dan mulutnya.
        const val MATA_KIRI = 24f
        const val MATA_KANAN = 40f
        const val Y_MATA = 32f
        const val BARIS_MULUT = 50
        const val MULUT_TERATAS = 42
        const val MULUT_TERBAWAH = 56

        fun dari(data: ByteArray): MukaPixel? =
            if (data.size == UKURAN && data[0] == VERSI && data[1] in 0..1 && data[2] in MULUT_TERATAS..MULUT_TERBAWAH) MukaPixel(data.copyOf()) else null

        fun dari(teks: String): MukaPixel? = try { dari(Base64.decode(teks, Base64.NO_WRAP)) } catch (_: IllegalArgumentException) { null }

        /** Susun dari palet dan nomor warna tiap kotak (0 = tembus pandang). */
        internal fun susun(palet: List<Int>, nomor: IntArray, suara: SuaraMuka, mulut: Int): MukaPixel {
            require(palet.size == WARNA && nomor.size == SISI * SISI)
            val data = ByteArray(UKURAN)
            data[0] = VERSI
            data[1] = suara.ordinal.toByte()
            data[2] = mulut.toByte()
            palet.forEachIndexed { i, c -> for (k in 0..2) data[KEPALA + i * 3 + k] = (c ushr (16 - k * 8)).toByte() }
            for (g in 0 until SISI * SISI / 4) {
                val v = (nomor[g * 4] shl 18) or (nomor[g * 4 + 1] shl 12) or (nomor[g * 4 + 2] shl 6) or nomor[g * 4 + 3]
                for (k in 0..2) data[ISI + g * 3 + k] = (v ushr (16 - k * 8)).toByte()
            }
            return MukaPixel(data)
        }

        /** Empat kotak dalam tiga byte. */
        private fun nomor(d: ByteArray, i: Int): Int {
            val o = ISI + i / 4 * 3
            val v = ((d[o].toInt() and 0xFF) shl 16) or ((d[o + 1].toInt() and 0xFF) shl 8) or (d[o + 2].toInt() and 0xFF)
            return (v ushr (18 - i % 4 * 6)) and 0x3F
        }
    }
}

internal fun campurWarna(a: Int, b: Int, t: Float): Int {
    fun k(geser: Int): Int { val x = (a ushr geser) and 0xFF; val y = (b ushr geser) and 0xFF; return (x + (y - x) * t).roundToInt().coerceIn(0, 255) shl geser }
    return (0xFF shl 24) or k(16) or k(8) or k(0)
}

/**
 * Mengubah foto jadi [MukaPixel], semuanya di HP.
 *
 * Urutannya: dikecilkan ke 64x64, bentuk kepala dan rambutnya dipisahkan dari
 * latar, terang-gelapnya dirapikan, lalu warnanya diringkas dengan bagian mata,
 * hidung, dan mulut mendapat jatah warna paling banyak. Di situlah orang dikenali.
 */
object PengubahMuka {
    private const val N = MukaPixel.SISI
    private const val TINTA = 0x2A174F

    /**
     * [foto] adalah pixel ARGB sebuah persegi [n]x[n] yang matanya sudah pas di garisnya.
     * [lonjong] memotong mukanya saja, untuk foto yang latarnya terlalu mirip rambutnya.
     * [mulut] adalah baris mulutnya; kalau kosong dicari sendiri.
     */
    fun ubah(foto: IntArray, n: Int, suara: SuaraMuka = SuaraMuka.COWOK, lonjong: Boolean = false, mulut: Int? = null): MukaPixel {
        require(foto.size == n * n && n >= N)
        val kecil = kecilkan(foto, n)
        val kepala = if (lonjong) BooleanArray(N * N) { elips(it, 32f, 35f, 18f, 26.5f) < 1f } else bentukKepala(kecil)
        val letakMulut = (mulut ?: cariMulut(kecil)).coerceIn(MukaPixel.MULUT_TERATAS, MukaPixel.MULUT_TERBAWAH)
        bersihkanTepi(kecil, kepala)
        rapikan(kecil, kepala)
        tajamkan(kecil)
        val palet = ringkas(kecil, kepala)
        val nomor = IntArray(N * N) { i ->
            when {
                kepala[i] -> 1 + terdekat(palet, kecil, i)
                bertetangga(kepala, i) -> MukaPixel.WARNA
                else -> 0
            }
        }
        val warna = palet.map { (it[0].roundToInt().coerceIn(0, 255) shl 16) or (it[1].roundToInt().coerceIn(0, 255) shl 8) or it[2].roundToInt().coerceIn(0, 255) }
        return MukaPixel.susun(warna + TINTA, nomor, suara, letakMulut)
    }

    private fun terang(d: FloatArray, i: Int) = d[i * 3] * 0.299f + d[i * 3 + 1] * 0.587f + d[i * 3 + 2] * 0.114f

    /** Seberapa jauh kotak ini dari pusat sebuah elips; 1 tepat di garisnya. */
    private fun elips(i: Int, cx: Float, cy: Float, rx: Float, ry: Float): Float {
        val x = (i % N + 0.5f - cx) / rx
        val y = (i / N + 0.5f - cy) / ry
        return kotlin.math.sqrt(x * x + y * y)
    }

    private fun bertetangga(m: BooleanArray, i: Int): Boolean {
        val x = i % N; val y = i / N
        return (x > 0 && m[i - 1]) || (x < N - 1 && m[i + 1]) || (y > 0 && m[i - N]) || (y < N - 1 && m[i + N])
    }

    /** Rata-rata tiap petak; hasilnya r, g, b berurutan. */
    private fun kecilkan(foto: IntArray, n: Int): FloatArray {
        val hasil = FloatArray(N * N * 3)
        for (y in 0 until N) for (x in 0 until N) {
            val x0 = x * n / N; val x1 = max(x0 + 1, (x + 1) * n / N)
            val y0 = y * n / N; val y1 = max(y0 + 1, (y + 1) * n / N)
            var r = 0L; var g = 0L; var b = 0L
            for (yy in y0 until y1) for (xx in x0 until x1) {
                val c = foto[yy * n + xx]
                r += (c ushr 16) and 0xFF; g += (c ushr 8) and 0xFF; b += c and 0xFF
            }
            val jumlah = ((x1 - x0) * (y1 - y0)).toFloat()
            val o = (y * N + x) * 3
            hasil[o] = r / jumlah; hasil[o + 1] = g / jumlah; hasil[o + 2] = b / jumlah
        }
        return hasil
    }

    /**
     * Baris yang paling mirip mulut: lebih merah dan lebih gelap dari kulit di atas
     * dan di bawahnya, di tengah muka, dan tidak jauh dari tempat yang wajar.
     */
    private fun cariMulut(d: FloatArray): Int {
        fun rata(baris: Int, f: (Int) -> Float): Float { var j = 0f; for (x in 27..36) j += f(baris * N + x); return j / 10 }
        val gelap = FloatArray(N) { y -> rata(y) { terang(d, it) } }
        val merah = FloatArray(N) { y -> rata(y) { d[it * 3] - d[it * 3 + 1] } }
        return (MukaPixel.MULUT_TERATAS..MukaPixel.MULUT_TERBAWAH - 1).maxBy { y ->
            fun beda(a: FloatArray) = (a[y] + a[y - 1]) / 2 - (a[y - 5] + a[(y + 5).coerceAtMost(N - 1)]) / 2
            beda(merah) * 1.3f - beda(gelap) * 0.5f - (y - MukaPixel.BARIS_MULUT) * (y - MukaPixel.BARIS_MULUT) * 0.4f
        }
    }

    // ------------------------------------------------------- bentuk kepala

    /**
     * Mana yang kepala, mana yang latar.
     *
     * Bagian muka sudah pasti (pemain memaskannya sendiri), sudut foto hampir
     * pasti latar. Sisanya diputuskan dari kemiripan warnanya dengan keduanya, lalu
     * diratakan mengikuti batas warna di foto, supaya rambut panjang dan hijab
     * ikut masuk. Kalau hasilnya janggal, dipakai bentuk lonjong biasa.
     */
    private fun bentukKepala(d: FloatArray): BooleanArray {
        val inti = BooleanArray(N * N) { elips(it, 32f, 35.5f, 15f, 20f) < 1f }
        val luar = BooleanArray(N * N) { i -> val y = i / N; elips(i, 32f, 34f, 30f, 35f) > 1f || (y > 53 && abs(i % N + 0.5f - 32f) > 21f && elips(i, 32f, 32f, 25f, 33f) > 1f) }
        val depan = kelompok(d, (0 until N * N).filter { inti[it] || (it / N in 5..15 && abs(it % N - 32) < 11) }, 8)
        val latar = kelompok(d, (0 until N * N).filter { luar[it] && it / N < 52 }, 8)
        val nilai = FloatArray(N * N) { i ->
            val a = depan.minOf { jarak(it, d, i) }
            val b = latar.minOf { jarak(it, d, i) }
            val warna = (b - a) / (a + b + 260f)
            // Makin jauh dari bentuk kepala yang wajar, makin perlu bukti dari warnanya.
            val letak = 1.05f - elips(i, 32f, 33.5f, 24.5f, 32f)
            val dugaan = 1f / (1f + exp(-(warna * 3.4f + letak * 4.6f)))
            // Yang warnanya persis latar tetap latar, walau terjepit antara rambut dan pipi.
            if (b < 420f && a > b * 2.5f && a > 500f) dugaan * 0.12f else dugaan
        }
        var u = FloatArray(N * N) { if (inti[it]) 1f else if (luar[it]) nilai[it] * 0.35f else nilai[it] }
        repeat(90) {
            val baru = u.copyOf()
            for (i in u.indices) {
                if (inti[i]) continue
                val x = i % N; val y = i / N
                var jumlah = nilai[i] * 0.55f * (if (luar[i]) 0.35f else 1f)
                var bobot = 0.55f
                fun ajak(j: Int) {
                    val r = d[i * 3] - d[j * 3]; val g = d[i * 3 + 1] - d[j * 3 + 1]; val b = d[i * 3 + 2] - d[j * 3 + 2]
                    val w = 0.04f + exp(-(r * r + g * g + b * b) / 420f)
                    jumlah += u[j] * w; bobot += w
                }
                if (x > 0) ajak(i - 1)
                if (x < N - 1) ajak(i + 1)
                if (y > 0) ajak(i - N)
                if (y < N - 1) ajak(i + N)
                baru[i] = jumlah / bobot
            }
            u = baru
        }
        var m = BooleanArray(N * N) { u[it] > 0.5f }
        // Leher, baju, dan bahu bukan bagian emotnya: mulai dari dagu ke bawah, yang
        // boleh hanya kulit mukanya dan rambut atau hijab yang turun dari atas.
        val kulit = rataRata(d, m.indices.filter { elips(it, 32f, 42f, 9f, 4.5f) < 1f })
        val penutup = kelompok(d, m.indices.filter { m[it] && it / N in 2..15 && jarak(kulit, d, it) > 2600f }.ifEmpty { listOf(3 * N + 32) }, 4)
        for (y in 47 until N) for (x in 0 until N) {
            val i = y * N + x
            if (!m[i]) continue
            val rambut = penutup.minOf { jarak(it, d, i) }
            val turunan = m[i - N] && rambut < 2600f && rambut < jarak(kulit, d, i) && y < 62
            val dagu = elips(i, 32f, 33f, 20.5f, 28.6f) < 1f && (y < 55 || jarak(kulit, d, i) < 9000f)
            if (!turunan && !dagu) m[i] = false
        }
        repeat(2) { m = BooleanArray(N * N) { i -> suaraTetangga(m, i) } }
        m = satuBagian(m)
        val luas = m.count { it } / (N * N).toFloat()
        val lonjong = BooleanArray(N * N) { elips(it, 32f, 33f, 22.5f, 30.8f) < 1f }
        return if (luas in 0.36f..0.86f) m else lonjong
    }

    private fun rataRata(d: FloatArray, isi: List<Int>) = FloatArray(3) { c -> isi.sumOf { d[it * 3 + c].toDouble() }.toFloat() / isi.size }

    /**
     * Kotak di tepi kepala biasanya campuran rambut dan latar, dan terlihat seperti
     * pinggiran yang kotor. Warnanya diganti dengan tetangganya yang lebih dalam.
     */
    private fun bersihkanTepi(d: FloatArray, kepala: BooleanArray) {
        val dalam = BooleanArray(N * N) { i -> val x = i % N; val y = i / N; kepala[i] && x in 1 until N - 1 && y in 1 until N - 1 && kepala[i - 1] && kepala[i + 1] && kepala[i - N] && kepala[i + N] }
        for (i in kepala.indices) {
            if (!kepala[i] || dalam[i]) continue
            val x = i % N; val y = i / N
            val dekat = (-2..2).flatMap { dy -> (-2..2).map { dx -> (x + dx) to (y + dy) } }
                .filter { (a, b) -> a in 0 until N && b in 0 until N && dalam[b * N + a] }
                .minByOrNull { (a, b) -> (a - x) * (a - x) + (b - y) * (b - y) + (if (abs(a - 32) < abs(x - 32)) 0f else 0.5f) } ?: continue
            for (c in 0..2) d[i * 3 + c] = d[(dekat.second * N + dekat.first) * 3 + c]
        }
    }

    /** Titik yang sendirian ikut sekelilingnya. */
    private fun suaraTetangga(m: BooleanArray, i: Int): Boolean {
        val x = i % N; val y = i / N
        var ya = 0; var semua = 0
        for (dy in -1..1) for (dx in -1..1) {
            val xx = x + dx; val yy = y + dy
            if (xx !in 0 until N || yy !in 0 until N) continue
            semua++
            if (m[yy * N + xx]) ya++
        }
        return if (ya * 2 == semua) m[i] else ya * 2 > semua
    }

    /** Hanya bagian yang tersambung dengan mukanya, tanpa lubang di dalam. */
    private fun satuBagian(m: BooleanArray): BooleanArray {
        fun rambat(awal: List<Int>, boleh: (Int) -> Boolean): BooleanArray {
            val sudah = BooleanArray(N * N)
            val antre = ArrayDeque(awal.filter(boleh))
            antre.forEach { sudah[it] = true }
            while (antre.isNotEmpty()) {
                val i = antre.removeFirst()
                for ((dx, dy) in ARAH) {
                    val x = i % N + dx; val y = i / N + dy
                    if (x !in 0 until N || y !in 0 until N) continue
                    val j = y * N + x
                    if (!sudah[j] && boleh(j)) { sudah[j] = true; antre += j }
                }
            }
            return sudah
        }
        val muka = rambat(listOf(38 * N + 32)) { m[it] }
        val latar = rambat((0 until N * N).filter { it % N == 0 || it % N == N - 1 || it / N == 0 || it / N == N - 1 }) { !muka[it] }
        return BooleanArray(N * N) { !latar[it] }
    }

    private val ARAH = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)

    // --------------------------------------------------------------- warna

    /** Foto yang kusam atau kegelapan dirapikan sedikit saja; warna kulit aslinya dijaga. */
    private fun rapikan(d: FloatArray, kepala: BooleanArray) {
        val urut = kepala.indices.filter { kepala[it] }.map { terang(d, it) }.sorted()
        val gelap = urut[urut.size / 40]
        val cerah = urut[urut.size - 1 - urut.size / 40]
        val kali = (175f / max(1f, cerah - gelap)).coerceIn(1f, 1.14f)
        val geser = if (cerah < 125f) (125f - cerah) * 0.4f else 0f
        val pusat = (gelap + cerah) / 2
        for (i in 0 until N * N) {
            val lama = terang(d, i)
            val baru = (lama - pusat) * kali + pusat + geser
            for (c in 0..2) d[i * 3 + c] = (baru + (d[i * 3 + c] - lama) * kali).coerceIn(0f, 255f)
        }
    }

    private fun tajamkan(d: FloatArray) {
        val asli = d.copyOf()
        for (y in 0 until N) for (x in 0 until N) for (c in 0..2) {
            var jumlah = 0f; var banyak = 0
            for (dy in -1..1) for (dx in -1..1) {
                val xx = x + dx; val yy = y + dy
                if (xx in 0 until N && yy in 0 until N) { jumlah += asli[(yy * N + xx) * 3 + c]; banyak++ }
            }
            val o = (y * N + x) * 3 + c
            d[o] = (asli[o] + (asli[o] - jumlah / banyak) * 0.45f).coerceIn(0f, 255f)
        }
    }

    private fun jarak(p: FloatArray, d: FloatArray, i: Int): Float {
        val r = p[0] - d[i * 3]; val g = p[1] - d[i * 3 + 1]; val b = p[2] - d[i * 3 + 2]
        return r * r * 0.9f + g * g * 1.5f + b * b * 0.6f
    }

    private fun terdekat(palet: List<FloatArray>, d: FloatArray, i: Int): Int {
        var hasil = 0
        var dekat = Float.MAX_VALUE
        for (k in palet.indices) { val j = jarak(palet[k], d, i); if (j < dekat) { dekat = j; hasil = k } }
        return hasil
    }

    /** K-means dengan titik awal yang tersebar menurut terang-gelap, jadi hasilnya selalu sama. */
    private fun kelompok(d: FloatArray, isi: List<Int>, k: Int, bobot: (Int) -> Float = { 1f }, putaran: Int = 12): List<FloatArray> {
        val urut = isi.sortedBy { terang(d, it) }
        val palet = List(k) { n -> val i = urut[((n * 2 + 1) * urut.size / (k * 2)).coerceAtMost(urut.size - 1)]; floatArrayOf(d[i * 3], d[i * 3 + 1], d[i * 3 + 2]) }
        repeat(putaran) {
            val jumlah = Array(k) { FloatArray(4) }
            for (i in isi) {
                val n = terdekat(palet, d, i)
                val b = bobot(i)
                for (c in 0..2) jumlah[n][c] += d[i * 3 + c] * b
                jumlah[n][3] += b
            }
            // Kelompok yang kosong dipindah ke warna yang paling belum terwakili.
            for (n in 0 until k) {
                if (jumlah[n][3] > 0) for (c in 0..2) palet[n][c] = jumlah[n][c] / jumlah[n][3]
                else isi.maxByOrNull { i -> palet.minOf { p -> jarak(p, d, i) } * bobot(i) }?.let { i -> for (c in 0..2) palet[n][c] = d[i * 3 + c] }
            }
        }
        return palet
    }

    private fun ringkas(d: FloatArray, kepala: BooleanArray): List<FloatArray> {
        val muka = MukaPixel.WARNA - 1 - WARNA_LUAR
        // Mata, hidung, dan mulut dulu, dengan paletnya sendiri; rambut dan tepinya belakangan.
        val dalam = kepala.indices.filter { kepala[it] && elips(it, 32f, 40f, 15f, 17f) < 1f }
        val tepi = kepala.indices.filter { kepala[it] && elips(it, 32f, 40f, 15f, 17f) >= 1f }
        return kelompok(d, dalam, muka, { i -> 1f + 2f * (1.4f - elips(i, 32f, 40f, 15f, 17f)).pow(2) }) + kelompok(d, tepi, WARNA_LUAR)
    }

    private const val WARNA_LUAR = 24
}
