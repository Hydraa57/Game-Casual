package com.pixelmatrix.game.akun

import android.util.AtomicFile
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pixelmatrix.game.data.Mode
import com.pixelmatrix.game.data.Pencapaian
import com.pixelmatrix.game.data.Rekaman
import com.pixelmatrix.game.data.akhirHari
import java.io.File
import java.io.IOException
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

@Serializable
data class PemainAkun(val id: String, val name: String, val avatar: String, val hasPassword: Boolean = false)

@Serializable data class BarisPapan(val rank: Int, val name: String, val avatar: String, val score: Int, val you: Boolean = false)
@Serializable data class PosisiPapan(val rank: Int, val score: Int)
@Serializable
data class IsiPapan(val rows: List<BarisPapan> = emptyList(), val me: PosisiPapan? = null, val endsAt: Long? = null, val total: Int = 0)

/** Ronde yang belum sampai ke server. */
@Serializable data class Kiriman(val rekaman: Rekaman, val skor: Int)

/** Posisi terakhir yang diketahui di satu papan, berlaku sampai papannya mulai dari nol lagi. */
@Serializable data class PosisiPeringkat(val peringkat: Int, val sampai: Long, val turun: Boolean = false)

@Serializable
private data class Simpanan(
    val kunci: String = "",
    val pemain: PemainAkun? = null,
    val antre: List<Kiriman> = emptyList(),
    val peringkat: Map<Mode, PosisiPeringkat> = emptyMap(),
    /** Papan Klasik mulai dari nol di 1.4.0; posisi yang diingat dari sebelumnya tidak berlaku lagi. */
    val musim: Int = 1,
)

private const val MUSIM = 2

/** Nasib ronde terakhir di papan peringkat, untuk layar hasil. */
sealed interface Posisi {
    /** Belum punya akun; rondenya disimpan dan ikut terkirim begitu akunnya dibuat. */
    data object TanpaAkun : Posisi
    data object Menghitung : Posisi
    /** Tidak ada internet. Dikirim sendiri nanti. */
    data object Nanti : Posisi
    data class Dapat(val peringkat: Int, val terbaik: Int, val kejar: Kejar? = null, val pencapaian: List<Pencapaian> = emptyList()) : Posisi
}

/** Orang tepat di atas, dan berapa poin lagi untuk menyalipnya. */
data class Kejar(val nama: String, val kurang: Int)

sealed interface Balasan<out T> {
    data class Sukses<T>(val isi: T) : Balasan<T>
    /** [kode] dari server, atau [OFFLINE] kalau servernya tidak terjangkau. */
    data class Gagal(val kode: String) : Balasan<Nothing>
}

const val OFFLINE = "offline"

/**
 * Akun pemain dan papan peringkat.
 *
 * Akun tidak pernah wajib. Semua mode tetap jalan tanpa ini, dan kegagalan apa
 * pun di sini tidak boleh terasa di permainannya: ronde yang gagal terkirim
 * disimpan dan dicoba lagi diam-diam.
 */
class Akun(
    berkas: File,
    private val alamat: String,
    private val jalur: Executor,
    private val klien: OkHttpClient = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build(),
) {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val berkas = AtomicFile(berkas)
    private val penulis = Executors.newSingleThreadExecutor()
    private var simpanan by mutableStateOf(baca())

    val pemain: PemainAkun? get() = simpanan.pemain
    /** Bukti identitas untuk server main bareng; `null` berarti main sebagai tamu. */
    val kunci: String? get() = simpanan.kunci.ifEmpty { null }
    val adaTertunda: Boolean get() = simpanan.antre.isNotEmpty()

    /** Peringkat di satu papan, selama papannya belum mulai dari nol lagi. */
    fun peringkatDi(mode: Mode, kini: Long = System.currentTimeMillis()): Int? =
        simpanan.peringkat[mode]?.takeIf { it.sampai > kini }?.peringkat

    /** Papan tempat posisinya paling tinggi sekarang, untuk dipajang di beranda. */
    fun peringkatTerbaik(kini: Long = System.currentTimeMillis()): Pair<Mode, PosisiPeringkat>? =
        simpanan.peringkat.entries.filter { it.value.sampai > kini }.minByOrNull { it.value.peringkat }?.toPair()

    var posisi by mutableStateOf<Posisi?>(null)
        private set
    private var mengirim = false
    private var rondeTerakhir: Rekaman? = null
    /** Dikabari tiap kali peringkat sendiri diketahui: peringkat, jumlah peserta, pencapaian yang terbuka karenanya. */
    var onPeringkat: (Int, Int) -> List<Pencapaian> = { _, _ -> emptyList() }
    private var disegarkan = 0L

    // -------------------------------------------------------------- simpanan

    private fun baca(): Simpanan = try {
        json.decodeFromString<Simpanan>(berkas.readFully().decodeToString()).let {
            if (it.musim >= MUSIM) it else it.copy(peringkat = it.peringkat - Mode.KLASIK, musim = MUSIM)
        }
    } catch (_: java.io.FileNotFoundException) {
        Simpanan(musim = MUSIM)
    } catch (e: Exception) {
        Log.w("PixelMatrix", "akun tidak terbaca", e)
        Simpanan(musim = MUSIM)
    }

    private fun simpan(baru: Simpanan) {
        if (baru == simpanan) return
        simpanan = baru
        penulis.execute {
            val aliran = berkas.startWrite()
            try {
                aliran.write(json.encodeToString(baru).encodeToByteArray())
                berkas.finishWrite(aliran)
            } catch (e: Exception) {
                berkas.failWrite(aliran)
                Log.w("PixelMatrix", "akun gagal ditulis", e)
            }
        }
    }

    // ---------------------------------------------------------------- server

    private fun minta(cara: String, tujuan: String, isi: JsonObject? = null, kunci: String? = this.kunci, balas: (Balasan<JsonObject>) -> Unit): Call {
        val p = Request.Builder().url("${alamat.trimEnd('/')}/$tujuan")
            // Jalankan di sebelah databasenya, bukan di dekat pemanggil; lihat ACCOUNT_API_HEADERS.
            .header("x-region", "ap-southeast-1")
            .apply { if (kunci != null) header("Authorization", "Bearer $kunci") }
            .method(cara, if (cara == "GET") null else (isi ?: JsonObject(emptyMap())).toString().toRequestBody(JSON))
            .build()
        val panggilan = klien.newCall(p)
        panggilan.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!call.isCanceled()) jalur.execute { balas(Balasan.Gagal(OFFLINE)) }
            }

            override fun onResponse(call: Call, response: Response) {
                val b = runCatching { response.use { json.parseToJsonElement(it.body.string()).jsonObject } }.getOrNull()
                jalur.execute {
                    when {
                        b == null || response.code >= 500 -> balas(Balasan.Gagal(OFFLINE))
                        (b["ok"] as? JsonPrimitive)?.booleanOrNull == true -> balas(Balasan.Sukses(b))
                        else -> {
                            val kode = (b["error"] as? JsonPrimitive)?.contentOrNull ?: OFFLINE
                            // Sesinya dicabut (akun dihapus dari HP lain): kembali jadi tamu.
                            if (kode == "signedOut" && kunci != null && kunci == this@Akun.kunci) lupakan()
                            balas(Balasan.Gagal(kode))
                        }
                    }
                }
            }
        })
        return panggilan
    }

    private inline fun <reified T> JsonObject.ambil(nama: String): T = json.decodeFromJsonElement<T>(this[nama] ?: JsonNull)

    private fun lupakan() = simpan(Simpanan(antre = simpanan.antre, musim = MUSIM))

    // ------------------------------------------------------------------ akun

    private fun masukkan(tujuan: String, isi: JsonObject, balas: (Balasan<PemainAkun>) -> Unit) {
        minta("POST", tujuan, isi, kunci = null) { b ->
            when (b) {
                is Balasan.Gagal -> balas(b)
                is Balasan.Sukses -> {
                    val p = b.isi.ambil<PemainAkun>("player")
                    simpan(simpanan.copy(kunci = b.isi.ambil("token"), pemain = p))
                    // Ronde yang bikin orang tertarik daftar tidak boleh hangus.
                    if (posisi != null) posisi = Posisi.Menghitung
                    kirimTertunda()
                    balas(Balasan.Sukses(p))
                }
            }
        }
    }

    fun daftar(nama: String, avatar: String, balas: (Balasan<PemainAkun>) -> Unit) =
        masukkan("signup", buildJsonObject { put("name", nama); put("avatar", avatar) }, balas)

    fun masuk(nama: String, sandi: String, balas: (Balasan<PemainAkun>) -> Unit) =
        masukkan("login", buildJsonObject { put("name", nama); put("password", sandi) }, balas)

    private fun perbarui(tujuan: String, isi: JsonObject, balas: (Balasan<PemainAkun>) -> Unit) {
        minta("POST", tujuan, isi) { b ->
            when (b) {
                is Balasan.Gagal -> balas(b)
                is Balasan.Sukses -> {
                    val p = b.isi.ambil<PemainAkun>("player")
                    simpan(simpanan.copy(pemain = p))
                    balas(Balasan.Sukses(p))
                }
            }
        }
    }

    fun ubah(nama: String, avatar: String, balas: (Balasan<PemainAkun>) -> Unit) =
        perbarui("profile", buildJsonObject { put("name", nama); put("avatar", avatar) }, balas)

    fun pasangSandi(sandi: String, balas: (Balasan<PemainAkun>) -> Unit) =
        perbarui("password", buildJsonObject { put("password", sandi) }, balas)

    /** Keluar selalu berhasil di HP ini, juga tanpa internet. */
    fun keluar() {
        if (kunci != null) minta("POST", "logout") { }
        posisi = null
        lupakan()
    }

    fun hapus(balas: (Balasan<Unit>) -> Unit) {
        minta("POST", "delete") { b ->
            when (b) {
                is Balasan.Gagal -> balas(b)
                is Balasan.Sukses -> { posisi = null; simpan(Simpanan(musim = MUSIM)); balas(Balasan.Sukses(Unit)) }
            }
        }
    }

    fun laporkan(nama: String) { minta("POST", "report-name", buildJsonObject { put("name", nama) }) { } }

    // ------------------------------------------------------------- peringkat

    fun papan(mode: Mode, sepanjangMasa: Boolean, hari: Long, balas: (Balasan<IsiPapan>) -> Unit): Call {
        val tanya = "board?mode=${mode.name.lowercase()}" + (if (mode == Mode.KLASIK) "&pace=2" else "") +
            if (mode == Mode.HARIAN) "&day=$hari" else if (sepanjangMasa) "&period=all" else ""
        return minta("GET", tanya) { b ->
            when (b) {
                is Balasan.Gagal -> balas(b)
                is Balasan.Sukses -> {
                    val asli = json.decodeFromJsonElement<IsiPapan>(b.isi)
                    // Papan harian berganti tengah malam menurut jam pemain, dan itu hanya diketahui di sini.
                    val isi = if (mode == Mode.HARIAN) asli.copy(endsAt = akhirHari(hari)) else asli
                    if (!sepanjangMasa) ingatPosisi(mode, isi)
                    balas(Balasan.Sukses(isi))
                }
            }
        }
    }

    private fun ingatPosisi(mode: Mode, isi: IsiPapan) {
        if (kunci == null) return
        val sampai = isi.endsAt ?: return
        val saya = isi.me
        if (saya == null) { simpan(simpanan.copy(peringkat = simpanan.peringkat - mode)); return }
        val lama = simpanan.peringkat[mode]?.takeIf { it.sampai == sampai }
        val turun = lama != null && (saya.rank > lama.peringkat || (lama.turun && saya.rank == lama.peringkat))
        simpan(simpanan.copy(peringkat = simpanan.peringkat + (mode to PosisiPeringkat(saya.rank, sampai, turun))))
    }

    /** Pemain sudah melihat papannya, jadi kabar "disalip" tidak perlu ditunjukkan lagi. */
    fun peringkatDilihat(mode: Mode) {
        val p = simpanan.peringkat[mode]?.takeIf { it.turun } ?: return
        simpan(simpanan.copy(peringkat = simpanan.peringkat + (mode to p.copy(turun = false))))
    }

    /** Cek apakah ada yang menyalip selagi aplikasinya ditutup. Paling sering sepuluh menit sekali. */
    fun segarkanPeringkat(hari: Long, kini: Long = System.currentTimeMillis()) {
        if (kunci == null || kini - disegarkan < SEGARKAN_MS) return
        disegarkan = kini
        for ((mode, p) in simpanan.peringkat) if (p.sampai > kini) papan(mode, false, hari) { }
    }

    /** Ronde solo selesai. Yang disimpan per papan hanya yang terbaik. */
    fun catatRonde(r: Rekaman?, skor: Int) {
        rondeTerakhir = r
        posisi = null
        if (r == null || skor <= 0) return
        val baru = Kiriman(r, skor)
        val sejenis = simpanan.antre.filter { samaPapan(it.rekaman, r) }
        if (sejenis.none { it.skor > skor }) {
            simpan(simpanan.copy(antre = (simpanan.antre - sejenis.toSet() + baru).takeLast(ANTRE_MAKS)))
        }
        posisi = if (kunci == null) Posisi.TanpaAkun else Posisi.Menghitung
        kirimTertunda()
    }

    private fun samaPapan(a: Rekaman, b: Rekaman) = a.mode == b.mode && a.tempo == b.tempo && (a.mode != Mode.HARIAN || a.hari == b.hari)

    /** Kirim yang tertinggal, satu per satu. Aman dipanggil kapan saja. */
    fun kirimTertunda() {
        val k = simpanan.antre.firstOrNull() ?: return
        if (kunci == null || mengirim) return
        mengirim = true
        val r = k.rekaman
        val isi = buildJsonObject {
            putJsonObject("replay") {
                put("mode", r.mode.name.lowercase())
                if (r.tempo != 1) put("pace", r.tempo)
                put("seed", r.seed)
                put("day", r.hari)
                put("ticks", r.detak)
                putJsonArray("actions") { r.aksi.forEach { add(JsonPrimitive(it)) } }
            }
        }
        minta("POST", "scores", isi) { b ->
            mengirim = false
            val terakhir = r == rondeTerakhir || (posisi == Posisi.Menghitung && rondeTerakhir?.let { samaPapan(it, r) } == true)
            when {
                b is Balasan.Sukses -> {
                    simpan(simpanan.copy(antre = simpanan.antre - k))
                    val saya: JsonElement? = b.isi["me"]
                    if (terakhir) {
                        posisi = saya?.takeIf { it !is JsonNull }?.let { json.decodeFromJsonElement<PosisiPapan>(it) }?.let { Posisi.Dapat(it.rank, it.score) }
                        cariYangDikejar(r)
                    }
                    kirimTertunda()
                }
                b is Balasan.Gagal && b.kode in COBA_LAGI -> if (posisi == Posisi.Menghitung) posisi = Posisi.Nanti
                else -> {
                    // Ditolak karena isinya; mengirimnya lagi tidak akan mengubah apa pun.
                    simpan(simpanan.copy(antre = simpanan.antre - k))
                    if (terakhir) posisi = null
                    kirimTertunda()
                }
            }
        }
    }

    /** Peringkat saja kurang berarti; yang bikin orang main lagi adalah tahu siapa yang harus disalip. */
    private fun cariYangDikejar(r: Rekaman) {
        papan(r.mode, false, r.hari) { b ->
            val isi = (b as? Balasan.Sukses)?.isi ?: return@papan
            val saya = isi.me ?: return@papan
            val capai = onPeringkat(saya.rank, isi.total)
            if (posisi !is Posisi.Dapat || rondeTerakhir !== r) return@papan
            val atas = isi.rows.find { it.rank == saya.rank - 1 }
            posisi = Posisi.Dapat(saya.rank, saya.score, atas?.let { Kejar(it.name, it.score - saya.score + 1) }, capai)
        }
    }

    private companion object {
        const val SEGARKAN_MS = 600_000L
        val JSON = "application/json".toMediaType()
        const val ANTRE_MAKS = 6
        val COBA_LAGI = setOf(OFFLINE, "tooMany", "signedOut")
    }
}
