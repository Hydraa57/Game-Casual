package com.pixelmatrix.game.online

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
        fun tersambung()
        fun terputus()
        /** [balas] tidak null kalau server menunggu jawaban. */
        fun kejadian(nama: String, isi: JsonElement?, balas: ((JsonElement?) -> Unit)?)
    }

    var pendengar: Pendengar? = null

    private val klien = klien ?: OkHttpClient.Builder()
        // Server gratisan tidur saat sepi dan butuh hampir semenit untuk bangun.
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(75, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private var soket: WebSocket? = null
    private var generasi = 0
    private var idBalas = 0L
    private val menunggu = HashMap<Long, (JsonElement?) -> Unit>()
    private var percobaan = 0
    private var ditutup = true
    var hidup = false
        private set
    private var batasSunyiMs = 45_000L
    private var kabarTerakhir = 0L

    fun buka() {
        if (!ditutup) return
        ditutup = false
        percobaan = 0
        sambung()
    }

    fun tutup() {
        ditutup = true
        generasi++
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
                jalur.execute { if (g == generasi) putus(kode) }
            }
        })
    }

    private fun putus(kodeHttp: Int = 0) {
        generasi++
        soket = null
        gagalkanSemua()
        val tadinya = hidup
        hidup = false
        if (tadinya || percobaan == 0) pendengar?.terputus()
        if (ditutup) return
        // 429/502/503 berarti servernya sedang bangun atau menahan diri. Mengetuk
        // lebih sering justru membuatnya makin lama menolak.
        val jeda = if (kodeHttp in SEDANG_BANGUN) 12_000L else minOf(6000L, 500L shl minOf(percobaan, 4))
        percobaan++
        val g = generasi
        nanti(jeda) { if (g == generasi && !ditutup) sambung() }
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
        nanti(5_000) {
            if (g != generasi || ditutup) return@nanti
            if ((System.nanoTime() - kabarTerakhir) / 1_000_000 > batasSunyiMs) { soket?.cancel(); putus() } else jagaSunyi(g)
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

    fun kirim(nama: String, isi: JsonElement? = null, balasan: ((JsonElement?) -> Unit)? = null) {
        val s = soket
        if (!hidup || s == null) { balasan?.invoke(null); return }
        val paket = buildJsonArray { add(JsonPrimitive(nama)); if (isi != null && isi !is JsonNull) add(isi) }
        val id = if (balasan != null) {
            val n = idBalas++
            menunggu[n] = balasan
            nanti(12_000) { menunggu.remove(n)?.invoke(null) }
            n.toString()
        } else ""
        s.send("42$id$paket")
    }

    private companion object { val SEDANG_BANGUN = setOf(429, 502, 503) }
}
