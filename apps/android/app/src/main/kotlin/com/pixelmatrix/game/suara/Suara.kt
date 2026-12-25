package com.pixelmatrix.game.suara

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Process
import android.util.Log
import com.pixelmatrix.game.emot.Emot
import com.pixelmatrix.game.emot.SuaraMuka
import java.util.concurrent.Executors
import kotlin.math.max

/**
 * Jembatan ke perangkat audio HP: satu [AudioTrack] berlatensi rendah yang diisi
 * [Pencampur] dari thread berprioritas audio.
 */
class Suara(context: Context) {
    private val aset = context.applicationContext.assets
    private val pengelola = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val atribut = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    @Volatile private var pencampur: Pencampur? = null
    @Volatile private var bunyiEmot: SuaraEmot? = null
    private var efek: Array<FloatArray>? = null

    @Volatile private var jalan = false
    private var pekerja: Thread? = null
    private var volumeMusik = 0.8f
    private var volumeEfek = 0.9f
    private var suasana = Suasana.DIAM
    /** Lagu pemain sendiri (Spotify dan kawan-kawan) menang atas musik game. */
    private var musikLain = false
    private var fokusHilang = false
    /** Selama logo pembuka tampil, lagunya menunggu giliran. */
    private var tahan = false
    private var permintaanFokus: AudioFocusRequest? = null

    private val pendengarFokus = AudioManager.OnAudioFocusChangeListener { perubahan ->
        fokusHilang = perubahan != AudioManager.AUDIOFOCUS_GAIN
        terapkan()
    }

    init {
        // Merakit semua bunyi makan ratusan milidetik; jangan ditanggung thread UI.
        Thread({
            efek = Array(Efek.entries.size) { KamusEfek.buat(Efek.entries[it]) }
            val sampel = aset.open("suara/sampel.bin").use(Sampel::baca)
            pencampur = Pencampur(sampel)
            terapkan()
            bunyiEmot = SuaraEmot(aset.open("suara/emot.bin"), sampel)
        }, "rakit-suara").apply { priority = Thread.MIN_PRIORITY + 1 }.start()
    }

    fun setel(musik: Float, efek: Float) {
        volumeMusik = musik
        volumeEfek = efek
        terapkan()
    }

    fun suasana(s: Suasana) {
        suasana = s
        terapkan()
    }

    /** Semua bunyi selesai dirakit dan [main] sudah pasti terdengar. */
    val siap: Boolean get() = pencampur != null

    fun tahanLagu(ya: Boolean) {
        tahan = ya
        terapkan()
    }

    fun redam(ya: Boolean) { pencampur?.redam = ya }

    fun irama(combo: Int, tegang: Double) {
        pencampur?.let {
            it.semangat = when { combo >= 20 -> 3; combo >= 10 -> 2; combo >= 5 -> 1; else -> 0 }
            it.tegang = tegang.toFloat()
        }
    }

    private fun terapkan() {
        pencampur?.let {
            it.volumeMusik = if (musikLain || fokusHilang) 0f else volumeMusik
            it.volumeEfek = volumeEfek
            it.suasana = if (tahan) Suasana.DIAM else suasana
        }
    }

    /** Aplikasi tampil di layar. */
    fun hidupkan() {
        if (jalan) return
        musikLain = pengelola.isMusicActive
        if (!musikLain && volumeMusik > 0f) mintaFokus()
        jalan = true
        pekerja = Thread(::putar, "suara").also { it.start() }
        terapkan()
    }

    /** Aplikasi ditinggalkan: thread audio dimatikan, bukan cuma dibisukan. */
    fun matikan() {
        jalan = false
        pekerja?.join(500)
        pekerja = null
        lepasFokus()
    }

    private fun putar() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val track = try {
            buatTrack()
        } catch (e: Exception) {
            Log.w("PixelMatrix", "audio tidak tersedia", e)
            return
        }
        val blok = ShortArray(BLOK * 2)
        try {
            track.play()
            while (jalan) {
                val p = pencampur
                if (p == null) blok.fill(0) else p.isi(blok, BLOK)
                if (track.write(blok, 0, blok.size) < 0) break
            }
        } catch (e: IllegalStateException) {
            Log.w("PixelMatrix", "audio berhenti", e)
        } finally {
            runCatching { track.pause(); track.flush() }
            track.release()
        }
    }

    private fun buatTrack(): AudioTrack {
        val format = AudioFormat.Builder()
            .setSampleRate(LAJU)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .build()
        val terkecil = AudioTrack.getMinBufferSize(LAJU, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val pembuat = AudioTrack.Builder()
            .setAudioAttributes(atribut)
            .setAudioFormat(format)
            .setBufferSizeInBytes(max(terkecil, BLOK * 4 * 3))
            .setTransferMode(AudioTrack.MODE_STREAM)
        if (Build.VERSION.SDK_INT >= 26) pembuat.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        return pembuat.build()
    }

    private fun mintaFokus() {
        fokusHilang = false
        if (Build.VERSION.SDK_INT >= 26) {
            val p = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(atribut)
                .setOnAudioFocusChangeListener(pendengarFokus)
                .build()
            permintaanFokus = p
            pengelola.requestAudioFocus(p)
        } else {
            @Suppress("DEPRECATION")
            pengelola.requestAudioFocus(pendengarFokus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        }
    }

    private fun lepasFokus() {
        if (Build.VERSION.SDK_INT >= 26) {
            permintaanFokus?.let(pengelola::abandonAudioFocusRequest)
            permintaanFokus = null
        } else {
            @Suppress("DEPRECATION")
            pengelola.abandonAudioFocus(pendengarFokus)
        }
    }

    // ------------------------------------------------------------ efek

    /** [geser] -1 kiri .. 1 kanan, supaya bunyi datang dari arah pixelnya. */
    fun main(e: Efek, laju: Float = 1f, keras: Float = 1f, geser: Float = 0f) {
        val data = efek?.get(e.ordinal) ?: return
        pencampur?.bunyikan(data, laju, keras, geser)
    }

    /** Klik benar: nadanya memanjat tangga nada seiring combo. */
    fun benar(combo: Int, geser: Float) {
        val n = KamusEfek.TANGGA
        val i = (combo - 1).coerceAtLeast(0)
        // Setelah puncak, berayun di empat nada teratas alih-alih macet di satu nada.
        val nada = if (i < n.size) n[i] else n[n.size - 1 - AYUN[(i - n.size) % AYUN.size]]
        main(Efek.BENAR, nada / n[0], 0.9f, geser)
    }

    // Membuka rekaman atau merakit bunyi emot makan puluhan milidetik, jadi tidak
    // pernah di thread layar.
    private val pekerjaEmot = Executors.newSingleThreadExecutor { Thread(it, "suara-emot").apply { isDaemon = true } }

    /** Siapkan suara emot yang sebentar lagi mungkin dipakai, supaya tidak telat saat ditekan. */
    fun siapkanEmot(daftar: List<Pair<Emot, SuaraMuka?>>) = pekerjaEmot.execute { daftar.forEach { (e, s) -> bunyiEmot?.ambil(e, s) } }

    fun emot(e: Emot, suara: SuaraMuka?, keras: Float = 1f, geser: Float = 0f) = pekerjaEmot.execute {
        bunyiEmot?.ambil(e, suara)?.let { pencampur?.bunyikan(it.data, it.laju, keras, geser) }
    }

    /** Keras-pelannya suara emot, 30 kali per detik; `null` kalau emotnya tidak bersuara mulut. */
    fun mulutEmot(e: Emot, suara: SuaraMuka?): FloatArray? = bunyiEmot?.mulut(e, suara)

    private companion object {
        const val BLOK = 192
        val AYUN = intArrayOf(1, 2, 1, 0, 2, 3, 1, 0)
    }
}
