package com.pixelmatrix.game.online

import java.io.IOException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/**
 * Klien Socket.IO v4 seperlunya: satu namespace, WebSocket saja, teks saja.
 *
 * Ditulis sendiri karena pustaka Java resminya masih menarik OkHttp 3 yang sudah
 * lama tidak dirawat, sedangkan bagian protokol yang dipakai game ini cuma
 * sekian ratus baris. Semua callback dijalankan di [jalur].
 */
class SoketIo(
    private val alamat: String,
    private val jalur: Executor,
    private val nanti: (Long, () -> Unit) -> Unit,
    klien: OkHttpClient? = null,
) {
    interface Pendengar {
        /** Jalurnya terbuka. Belum tentu servernya sudah melayani; itu urusan yang memeriksa. */
        fun tersambung()
        fun terputus()
        /** Belum bisa tersambung, dan ini sebabnya. */
        fun tertahan(sebab: Sebab) {}
        /** [balas] tidak null kalau server menunggu jawaban. */
        fun kejadian(nama: String, isi: JsonElement?, balas: ((JsonElement?) -> Unit)?)
    }

    enum class Sebab { HP_OFFLINE, SERVER_TIDUR, LAINNYA }

    var pendengar: Pendengar? = null

    private val klien = klien ?: OkHttpClient.Builder()
        // Server gratisan tidur saat sepi dan butuh hampir semenit untuk bangun.
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(75, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    /** Permintaan pertama ke server yang tidur ditahan sampai ia bangun, dan itu bisa lebih dari semenit. */
    private val klienBangun by lazy { this.klien.newBuilder().readTimeout(100, TimeUnit.SECONDS).callTimeout(110, TimeUnit.SECONDS).build() }
    private var panggilanBangun: Call? = null

    private var soket: WebSocket? = null
    private var generasi = 0
    private var idBalas = 0L
    private val menunggu = HashMap<Long, (JsonElement?) -> Unit>()
    private var percobaan = 0
    private var ditutup = true
    var hidup = false
        private set
    private var batasSunyiMs = 45_000L
    /**
     * Batas sunyi yang lebih ketat, dipasang selama di dalam room. Di sana server
     * selalu bicara (ping tiap 3 detik, detak 4 kali sedetik), jadi hening belasan
     * detik sudah pasti putus dan tidak perlu menunggu batas umum 45 detik.
     */
    var batasRoomMs: Long? = null
    private var kabarTerakhir = 0L

    fun buka() {
        if (!ditutup) return
        ditutup = false
        percobaan = 0
        sambung()
    }

    /** Jalurnya terlihat hidup tapi servernya tidak menjawab: buang dan sambung dari awal. */
    fun ulangi() {
        if (ditutup) return
        soket?.cancel()
        putus()
    }

    /** Jangan tunggu jeda percobaan berikutnya; dipakai tombol "coba lagi" dan saat aplikasi dibuka lagi. */
    fun cobaSekarang() {
        if (ditutup || hidup || soket != null || panggilanBangun != null) return
        percobaan = 0
        sambung()
    }

    fun tutup() {
        ditutup = true
        generasi++
        panggilanBangun?.cancel()
        panggilanBangun = null
        soket?.send("41")
        soket?.close(1000, null)
        soket = null
        gagalkanSemua()
        hidup = false
    }

    /** Meniru sinyal hilang mendadak. Hanya dipakai test. */
    internal fun putuskanUntukUji() { soket?.cancel() }

    private fun sambung() {
        if (ditutup) return
        val g = ++generasi
        val url = alamat.trimEnd('/') + "/socket.io/?EIO=4&transport=websocket"
        val permintaan = Request.Builder().url(url).build()
        soket = klien.newWebSocket(permintaan, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) = jalur.execute { if (g == generasi) terima(text, g) }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null) }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = jalur.execute { if (g == generasi) putus() }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val kode = response?.code ?: 0
                jalur.execute { if (g == generasi) putus(kode, t) }
            }
        })
    }

    private fun putus(kodeHttp: Int = 0, galat: Throwable? = null) {
        generasi++
        soket = null
        gagalkanSemua()
        val tadinya = hidup
        hidup = false
        if (tadinya || percobaan == 0) pendengar?.terputus()
        if (ditutup) return
        val tidur = kodeHttp in SEDANG_BANGUN || galat is SocketTimeoutException
        pendengar?.tertahan(
            when {
                tidur -> Sebab.SERVER_TIDUR
                // Nama servernya saja tidak ketemu, atau tidak ada jalan keluar: HP-nya yang tidak punya internet.
                galat is UnknownHostException || galat is NoRouteToHostException -> Sebab.HP_OFFLINE
                else -> Sebab.LAINNYA
            },
        )
        if (tidur) { bangunkan(); return }
        nantiSambung(minOf(6000L, 500L shl minOf(percobaan, 4)))
    }

    private fun nantiSambung(jeda: Long) {
        percobaan++
        val g = generasi
        nanti(jeda) { if (g == generasi && !ditutup) sambung() }
    }

    /**
     * Ketuk /health satu kali dan tunggu di situ.
     *
     * Hosting gratis menahan permintaan ini sampai servernya bangun, jadi begitu
     * ia menjawab, soketnya langsung disambung. Mengetuk berulang-ulang justru
     * membuat hosting-nya menolak (429) dan bangunnya makin lama.
     */
    private fun bangunkan() {
        val g = generasi
        val panggilan = klienBangun.newCall(Request.Builder().url(alamat.trimEnd('/') + "/health").build())
        panggilanBangun = panggilan
        fun selesai(kode: Int) = jalur.execute {
            if (panggilanBangun === panggilan) panggilanBangun = null
            if (g != generasi || ditutup) return@execute
            if (kode == 200) sambung() else nantiSambung(if (kode == 429) 15_000L else 4_000L)
        }
        panggilan.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = selesai(0)
            override fun onResponse(call: Call, response: Response) = response.use { selesai(it.code) }
        })
    }

    private fun gagalkanSemua() {
        val lama = menunggu.values.toList()
        menunggu.clear()
        lama.forEach { it(null) }
    }

    private fun terima(teks: String, g: Int) {
        if (teks.isEmpty()) return
        kabarTerakhir = System.nanoTime()
        when (teks[0]) {
            '0' -> {
                val j = Json.parseToJsonElement(teks.substring(1)).jsonObject
                val selang = j["pingInterval"]?.jsonPrimitive?.longOrNull ?: 25_000
                val toleransi = j["pingTimeout"]?.jsonPrimitive?.longOrNull ?: 20_000
                batasSunyiMs = selang + toleransi
                soket?.send("40")
                jagaSunyi(g)
            }
            '1' -> { soket?.close(1000, null); putus() }
            '2' -> soket?.send("3" + teks.substring(1))
            '4' -> paket(teks)
        }
    }

    /** Koneksi yang mati diam-diam (pindah WiFi ke seluler) tidak mengirim apa pun. */
    private fun jagaSunyi(g: Int) {
        nanti(2_500) {
            if (g != generasi || ditutup) return@nanti
            if ((System.nanoTime() - kabarTerakhir) / 1_000_000 > (batasRoomMs ?: batasSunyiMs)) { soket?.cancel(); putus() } else jagaSunyi(g)
        }
    }

    private fun paket(teks: String) {
        if (teks.length < 2) return
        when (teks[1]) {
            '0' -> { hidup = true; percobaan = 0; pendengar?.tersambung() }
            '1' -> { soket?.cancel(); putus() }
            '2', '3' -> {
                var i = 2
                while (i < teks.length && teks[i].isDigit()) i++
                val id = if (i > 2) teks.substring(2, i).toLong() else null
                val isi = runCatching { Json.parseToJsonElement(teks.substring(i)).jsonArray }.getOrNull() ?: return
                if (teks[1] == '3') {
                    menunggu.remove(id)?.invoke(isi.firstOrNull())
                } else {
                    val nama = (isi.firstOrNull() as? JsonPrimitive)?.contentOrNull ?: return
                    val balas: ((JsonElement?) -> Unit)? = id?.let { n ->
                        { jawab -> soket?.send("43$n" + JsonArray(listOfNotNull(jawab))) }
                    }
                    pendengar?.kejadian(nama, isi.getOrNull(1), balas)
                }
            }
            '4' -> { soket?.cancel(); putus() }
        }
    }

    fun kirim(nama: String, isi: JsonElement? = null, batasMs: Long = 12_000, balasan: ((JsonElement?) -> Unit)? = null) {
        val s = soket
        if (!hidup || s == null) { balasan?.invoke(null); return }
        val paket = buildJsonArray { add(JsonPrimitive(nama)); if (isi != null && isi !is JsonNull) add(isi) }
        val id = if (balasan != null) {
            val n = idBalas++
            menunggu[n] = balasan
            nanti(batasMs) { menunggu.remove(n)?.invoke(null) }
            n.toString()
        } else ""
        s.send("42$id$paket")
    }

    private companion object { val SEDANG_BANGUN = setOf(429, 502, 503) }
}
