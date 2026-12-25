package com.pixelmatrix.game.online

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pixelmatrix.engine.ChaosModifier
import com.pixelmatrix.engine.Pixel
import com.pixelmatrix.engine.PixelColor
import com.pixelmatrix.engine.PixelKind
import com.pixelmatrix.engine.Rules
import com.pixelmatrix.engine.comboMultiplier
import com.pixelmatrix.engine.remainingRatio
import com.pixelmatrix.game.Alat
import com.pixelmatrix.game.data.HasilRonde
import com.pixelmatrix.game.data.Mode
import com.pixelmatrix.game.data.Pangkat
import com.pixelmatrix.game.data.Pencatat
import com.pixelmatrix.game.data.Ronde
import com.pixelmatrix.game.data.hariIni
import com.pixelmatrix.game.emot.Emot
import com.pixelmatrix.game.emot.MukaPixel
import com.pixelmatrix.game.emot.PilihanEmot
import com.pixelmatrix.game.gambar.PolaPapan
import com.pixelmatrix.game.gambar.argb
import com.pixelmatrix.game.gambar.warnaPercik
import com.pixelmatrix.game.papan.EfekPapan
import com.pixelmatrix.game.papan.SumberPapan
import com.pixelmatrix.game.papan.UbinPapan
import com.pixelmatrix.game.solo.Hud
import com.pixelmatrix.game.suara.Efek
import com.pixelmatrix.game.suara.Getaran
import com.pixelmatrix.game.suara.Suasana
import kotlin.math.ceil
import kotlin.math.min
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

enum class Sambungan { MENYAMBUNG, TERSAMBUNG, PUTUS }

/** Sampai di mana usaha menyambungnya, untuk ditunjukkan ke pemain yang menunggu. */
enum class Tahap { MENGHUBUNGI, MEMBANGUNKAN, MEMERIKSA, HP_OFFLINE }

/** Satu emot yang sedang tampil. [tempat] 0 sampai 3 dari kiri; nomornya naik supaya emot yang sama pun bergerak lagi. */
data class EmotMasuk(val nomor: Int, val emot: Emot, val muka: MukaPixel?, val tempat: Int)

/** Jarak antar emot dari satu HP; di server batasnya empat per delapan detik. */
const val JEDA_EMOT_MS = 2_050L

/** Keadaan match selain papannya, untuk digambar HUD. */
data class KeadaanMatch(
    val hud: Hud = Hud(),
    val sisaMs: Double = 0.0,
    val target: Int = 0,
    val majuLevel: Float = 0f,
    val papanSkor: List<BarisSkor> = emptyList(),
    val tim: List<SkorTim> = emptyList(),
    val suddenDeath: Boolean = false,
    val bekuMs: Double = 0.0,
    val tereliminasi: Boolean = false,
)

/**
 * Satu kunjungan ke main bareng: koneksi, lobby, dan match.
 *
 * Semua keputusan (siapa dapat pixel, skor, nyawa) milik server. Kelas ini
 * hanya mengirim ketukan dan menggambar apa yang dikabarkan balik, jadi pemain
 * Android, web, dan bot bisa berebut papan yang sama.
 */
class RuangOnline(private val alat: Alat, private val soket: SoketIo) : SoketIo.Pendengar, SumberPapan {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }

    var sambungan by mutableStateOf(Sambungan.MENYAMBUNG)
        private set
    var tahap by mutableStateOf(Tahap.MENGHUBUNGI)
        private set
    /** Bolak-balik ke server, dari pemeriksaan terakhir. */
    var pingMs by mutableStateOf<Int?>(null)
        private set
    /** Sejak kapan menunggu tersambung (nanoTime), supaya layar bisa menunjukkan lamanya. */
    var mulaiMenunggu = System.nanoTime()
        private set
    var room by mutableStateOf<KeadaanRoom?>(null)
        private set
    var saya by mutableStateOf<String?>(null)
        private set
    var galat by mutableStateOf<String?>(null)
    var sibuk by mutableStateOf(false)
        private set
    /** Server mengabari akan mulai ulang; sebentar lagi tersambung sendiri. */
    var diperbarui by mutableStateOf(false)
        private set
    var match by mutableStateOf<KeadaanMatch?>(null)
        private set
    /** Match sedang jalan tapi kabar dari server berhenti datang: yang tersendat sinyal kita sendiri. */
    var tersendat by mutableStateOf(false)
        private set
    private var berjalan = false
    private var kabarTerakhir = 0L
    private var diLatar = false
    var hasil by mutableStateOf<HasilMatch?>(null)
        private set
    var hasilRonde by mutableStateOf<HasilRonde?>(null)
        private set
    /** Sedang mencari lawan acak; `null` kalau tidak. */
    var antrean by mutableStateOf<Antrean?>(null)
        private set
    /** Kapan [antrean] terakhir dikabarkan (nanoTime), untuk menghitung mundur di layar. */
    var antreanSejak = 0L
        private set
    private var pencari: Pair<String, String>? = null
    /** Emot yang sedang tampil, satu per pemain. */
    val emot = mutableStateMapOf<String, EmotMasuk>()
    private var nomorEmot = 0
    /** Kapan emot terakhir dikirim (nanoTime); tombolnya redup sampai [JEDA_EMOT_MS] lewat. */
    var emotTerakhir by mutableLongStateOf(0L)
        private set
    /** Muka pixel teman seroom. Hanya di memori, dan hilang begitu keluar dari room. */
    val wajahTeman = mutableStateMapOf<String, MukaPixel>()
    /** Obrolan lobby; ikut hilang begitu keluar dari room. */
    val chat = mutableStateListOf<PesanChat>()
    /** Pesan terbaru tiap orang, ditampilkan sebentar di baris namanya. */
    val gelembung = mutableStateMapOf<String, PesanChat>()
    /** Orang yang pesannya disembunyikan di HP ini, dengan namanya. */
    val bisu = mutableStateMapOf<String, String>()
    /** Emot Wajah hanya untuk room teman; orang asing dari "Cari lawan" melihat versi biasanya. */
    val bolehWajah: Boolean get() = room?.quickMatch == false
    val avatarPencari: String get() = pencari?.second ?: alat.gudang.setelan.avatar

    private var kunciSesi: String? = null
    private var jam = 0.0
    private var daftar: List<Pixel> = emptyList()
    private var gridSize = 8
    val frame = mutableLongStateOf(0L)
    var efek by mutableStateOf(EfekPapan(8).apply { kurangiGerak = alat.kurangiGerak })
        private set
    val ubin = UbinPapan(alat.kulit)
    private var tahanSampai = 0.0
    private var benar = 0
    private var salahnya = 0
    private var emas = 0
    private var nyawa = 0
    private var bomnya = 0
    private var levelAkhir = 1
    private var detikLalu = 99

    val isHost: Boolean get() = room?.hostId == saya && saya != null

    init { soket.pendengar = this }

    fun buka() = soket.buka()

    fun cobaLagi() {
        tahap = Tahap.MENGHUBUNGI
        soket.cobaSekarang()
    }

    /** Aplikasi dibuka lagi: koneksi yang ditinggal bisa sudah mati tanpa kabar. */
    fun dibukaLagi() { if (soket.hidup) periksa() else soket.cobaSekarang() }

    /** Layarnya mati atau pindah aplikasi. Lawan diberi tahu supaya tidak mengira sinyalnya yang jelek. */
    fun ditinggal(ya: Boolean) {
        if (diLatar == ya) return
        diLatar = ya
        if (room != null) kabarkanLatar()
    }

    private fun kabarkanLatar() = soket.kirim("player:away", buildJsonObject { put("away", diLatar) })

    fun tutup() {
        if (antrean != null) soket.kirim("queue:leave")
        if (room != null) soket.kirim("room:leave")
        kunciSesi = null
        soket.tutup()
    }

    // ------------------------------------------------------- SumberPapan

    override val ukuran: Int get() = gridSize
    override val pixels: List<Pixel> get() = daftar
    override fun umur(p: Pixel) = (jam - p.spawnedAtMs).toFloat()
    // Pixel yang umurnya sudah habis tetap ditampilkan tipis sampai server
    // bilang ia hilang: yang berhak menghapusnya cuma server.
    override fun sisa(p: Pixel) = remainingRatio(p, jam).toFloat()
    override fun sembunyikanSimbol(p: Pixel) = p.kind == PixelKind.NORMAL && match?.hud?.chaos == ChaosModifier.BLACKOUT

    fun maju(dtMs: Float) {
        val dt = min(dtMs, 250f)
        jam += dt
        efek.maju(min(dt, 100f) / 1000f)
        frame.longValue++
        // Papan skor datang empat kali sedetik, jadi hening selama ini bukan kebetulan.
        val hening = berjalan && System.nanoTime() - kabarTerakhir > HENING_NS
        if (hening != tersendat) tersendat = hening
    }

    // ---------------------------------------------------------- perintah

    private fun minta(nama: String, isi: JsonElement?, onSukses: (JsonElement) -> Unit = {}) {
        // Tombolnya memang tidak bisa ditekan sebelum ini, tapi jarak antara
        // ketukan dan koneksi yang baru saja putus tidak boleh jadi celah.
        if (sambungan != Sambungan.TERSAMBUNG) { galat = "BELUM_NYAMBUNG"; return }
        sibuk = true
        galat = null
        soket.kirim(nama, isi) { jawab ->
            sibuk = false
            val b = jawab?.let { runCatching { json.decodeFromJsonElement<Balasan>(it) }.getOrNull() }
            when {
                b == null -> galat = "TIMEOUT"
                b.ok -> onSukses(b.data ?: JsonNull)
                else -> galat = b.error?.code ?: "UNKNOWN"
            }
        }
    }

    private fun diterima(data: JsonElement, sambungUlang: Boolean = false) {
        val m = json.decodeFromJsonElement<Masuk>(data)
        kunciSesi = m.sessionKey
        saya = m.playerId
        room = m.roomState
        chat.clear(); chat += m.chat
        wajahTeman.clear()
        for ((id, isi) in m.faces) if (id != saya) MukaPixel.dari(isi)?.let { wajahTeman[id] = it }
        if (bolehWajah) alat.emot.untukDikirim?.let { muka -> soket.kirim("player:face", buildJsonObject { put("face", muka.teks()) }) { } }
        siapkanSuaraEmot()
        soket.batasRoomMs = BATAS_SUNYI_ROOM_MS
        if (diLatar) kabarkanLatar()
        if (!sambungUlang) { match = null; hasil = null }
    }

    fun buatRoom(nama: String, avatar: String, setelan: SetelanRoom? = null, sesudah: () -> Unit = {}) = minta(
        "room:create",
        buildJsonObject {
            identitas(nama, avatar)
            if (setelan != null) putJsonObject("settings") {
                put("maxPlayers", setelan.maxPlayers); put("targetScore", setelan.targetScore); put("timeLimitSec", setelan.timeLimitSec)
            }
        },
    ) { diterima(it); sesudah() }

    fun gabung(kode: String, nama: String, avatar: String) = minta(
        "room:join", buildJsonObject { put("roomCode", kode); identitas(nama, avatar) },
    ) { diterima(it) }

    /** Server memeriksa sendiri kuncinya; tanpa akun, pemainnya ikut sebagai tamu. */
    private fun JsonObjectBuilder.identitas(nama: String, avatar: String) {
        put("nickname", nama)
        put("avatar", avatar)
        alat.akun.kunci?.let { put("playerToken", it) }
    }

    // ------------------------------------------------------- cari lawan

    /** Cari lawan acak. Kalau tidak ada yang online, server memberi bot; match-nya mulai sendiri. */
    fun cariLawan(nama: String, avatar: String) {
        pencari = nama to avatar
        minta(
            "queue:join",
            buildJsonObject { identitas(nama, avatar); put("level", Pangkat.dari(alat.gudang.progres.xp)) },
        ) { kabarAntrean(json.decodeFromJsonElement(it)) }
    }

    fun batalCari() {
        pencari = null
        antrean = null
        soket.kirim("queue:leave")
    }

    fun cariLagi() {
        val (nama, avatar) = pencari ?: return keluarRoom()
        keluarRoom()
        cariLawan(nama, avatar)
    }

    private fun kabarAntrean(a: Antrean) {
        // Kabar terakhir bisa menyusul setelah lawannya ketemu atau pencariannya dibatalkan.
        if (pencari == null || room != null) return
        antreanSejak = System.nanoTime()
        antrean = a
    }

    fun keluarRoom() {
        soket.kirim("room:leave")
        kunciSesi = null
        soket.batasRoomMs = null
        room = null; saya = null; match = null; hasil = null; galat = null
        berjalan = false
        chat.clear(); gelembung.clear(); bisu.clear(); emot.clear(); wajahTeman.clear()
        alat.suara.irama(0, 0.0)
        alat.suara.suasana(Suasana.MENU)
    }

    fun siap(ya: Boolean) = soket.kirim("player:ready", buildJsonObject { put("ready", ya) })
    fun tambahBot(tingkat: String, sesudah: () -> Unit = {}) = minta("room:addBot", buildJsonObject { put("difficulty", tingkat) }) { sesudah() }
    fun buangBot(id: String) = minta("room:removeBot", buildJsonObject { put("botId", id) })
    fun pindahTim(tim: String) = minta("room:setTeam", buildJsonObject { put("team", tim) })

    fun ubahSetelan(s: SetelanRoom) = minta(
        "room:updateSettings",
        buildJsonObject {
            putJsonObject("settings") {
                put("maxPlayers", s.maxPlayers); put("targetScore", s.targetScore); put("timeLimitSec", s.timeLimitSec); put("teamMode", s.teamMode)
            }
        },
    )

    /** Host otomatis siap saat menekan mulai: menekan dua tombol untuk satu niat itu sia-sia. */
    fun mulai() { siap(true); minta("game:start", null) }

    fun kembaliKeLobby() {
        hasil = null
        match = null
        soket.kirim("room:backToLobby")
        alat.suara.irama(0, 0.0)
        alat.suara.suasana(Suasana.MENU)
    }

    /** Jalan pintas: buat room, isi satu bot, langsung mulai. */
    fun lawanBot(nama: String, avatar: String, tingkat: String) =
        buatRoom(nama, avatar, SetelanRoom(2, 1000, 180)) { tambahBot(tingkat) { mulai() } }

    /** [sesudah] menerima kode galatnya, atau `null` kalau pesannya terkirim. */
    fun kirimChat(isi: String, sesudah: (String?) -> Unit) = tanya("chat:send", buildJsonObject { put("text", isi) }, sesudah)

    fun laporkan(p: PesanChat, sesudah: (Boolean) -> Unit) = tanya("chat:report", buildJsonObject { put("messageId", p.id) }) { sesudah(it == null) }

    /** Seperti [minta], tapi tanpa mengunci tombol lain di lobby. */
    private fun tanya(nama: String, isi: JsonElement, sesudah: (String?) -> Unit) = soket.kirim(nama, isi) { jawab ->
        val b = jawab?.let { runCatching { json.decodeFromJsonElement<Balasan>(it) }.getOrNull() }
        sesudah(if (b?.ok == true) null else b?.error?.code ?: "TIMEOUT")
    }

    // -------------------------------------------------------------- emot

    fun kirimEmot(p: PilihanEmot) {
        val kini = System.nanoTime()
        if (kini - emotTerakhir < JEDA_EMOT_MS * 1_000_000 || sambungan != Sambungan.TERSAMBUNG) return
        emotTerakhir = kini
        soket.kirim("match:emote", buildJsonObject { put("emote", p.emot.id); if (p.wajah && bolehWajah) put("face", true) })
    }

    /** Dipanggil gambarnya sendiri begitu selesai bergerak. */
    fun emotSelesai(id: String, nomor: Int) { if (emot[id]?.nomor == nomor) emot.remove(id) }

    private fun emotDatang(e: EmotKirim) {
        val isi = Emot.dari(e.emote) ?: return
        val aku = e.playerId == saya
        if (!aku && (e.playerId in bisu || !alat.gudang.setelan.emotLawan)) return
        val muka = if (!e.face || !isi.bisaWajah) null else if (aku) alat.emot.muka else wajahTeman[e.playerId]
        val tempat = emot[e.playerId]?.tempat ?: tempatKosong(aku)
        emot.entries.firstOrNull { it.key != e.playerId && it.value.tempat == tempat }?.let { emot.remove(it.key) }
        emot[e.playerId] = EmotMasuk(++nomorEmot, isi, muka, tempat)
        alat.suara.emot(isi, muka?.suara, if (aku) 0.6f else 0.95f, if (aku) 0.35f else tempat * 0.3f - 0.5f)
        if (!aku) alat.getar.rasakan(Getaran.TIPIS)
    }

    /** Emotku di ujung kanan, emot orang lain dari kiri. Kalau penuh, yang paling lama mengalah. */
    private fun tempatKosong(aku: Boolean): Int {
        if (aku) return TEMPAT_EMOT - 1
        val kosong = (0 until TEMPAT_EMOT).filter { n -> emot.values.none { it.tempat == n } }
        return kosong.firstOrNull() ?: emot.filterKeys { it != saya }.minByOrNull { it.value.nomor }?.value?.tempat ?: 0
    }

    private fun siapkanSuaraEmot() {
        val punyaku = alat.emot.baki.map { it.emot to alat.emot.muka?.suara.takeIf { _ -> it.wajah && bolehWajah } }
        val punyaTeman = wajahTeman.values.map { it.suara }.distinct().flatMap { s -> Emot.WAJAH.map { it to s } }
        alat.suara.siapkanEmot(punyaku + PilihanEmot.BAWAAN.map { it.emot to null } + punyaTeman)
    }

    /** [sesudah] menerima `true` kalau laporannya sampai. */
    fun laporkanWajah(id: String, sesudah: (Boolean) -> Unit) = tanya("face:report", buildJsonObject { put("playerId", id) }) { sesudah(it == null) }

    /** Sembunyikan pesan, emot, dan muka seseorang di HP ini. */
    fun bisukan(id: String, nama: String) { bisu[id] = nama; emot.remove(id); gelembung.remove(id) }

    fun sentuh(baris: Int, kolom: Int) {
        val m = match ?: return
        if (jam < tahanSampai || m.bekuMs > 0 || m.tereliminasi) return
        val p = daftar.find { it.cell.row == baris && it.cell.col == kolom }
        if (p == null) { efek.riak(kolom + 0.5f, baris + 0.5f, -1, 0.16f); return }
        soket.kirim("game:click", buildJsonObject { put("pixelId", p.id); put("clientTs", System.currentTimeMillis()) })
    }

    // ---------------------------------------------------------- koneksi

    /**
     * Jalur terbuka belum berarti boleh masuk room.
     *
     * Di jaringan HP, sambungan bisa terlihat hidup padahal tidak ada yang sampai
     * ke seberang. Statusnya baru "tersambung" setelah satu pesan benar-benar
     * pergi dan dijawab; sampai saat itu pintu masuknya tetap tertutup.
     */
    override fun tersambung() {
        tahap = Tahap.MEMERIKSA
        val kunci = kunciSesi
        if (kunci == null) { periksa(); return }
        soket.kirim("room:reconnect", buildJsonObject { put("sessionKey", kunci) }) { jawab ->
            if (jawab == null) { if (soket.hidup) soket.ulangi(); return@kirim }
            siapDipakai()
            val b = runCatching { json.decodeFromJsonElement<Balasan>(jawab) }.getOrNull()
            if (b?.ok == true && b.data != null) {
                diterima(b.data, sambungUlang = true)
                if (room?.status == "playing" || room?.status == "countdown") susulkan()
            } else {
                // Kursinya sudah hangus (terlalu lama putus, atau servernya mulai ulang).
                kunciSesi = null
                soket.batasRoomMs = null
                room = null; match = null; hasil = null
                berjalan = false
                galat = "SEAT_LOST"
                alat.suara.suasana(Suasana.MENU)
            }
        }
    }

    /**
     * Satu pesan bolak-balik. Dipakai `game:requestResync` karena server lama pun
     * menjawabnya: di luar room jawabannya cuma "tidak di room", dan itu cukup.
     */
    private fun periksa() {
        val mulai = System.nanoTime()
        soket.kirim("game:requestResync", batasMs = BATAS_PERIKSA_MS) { jawab ->
            if (jawab == null) { if (soket.hidup) soket.ulangi(); return@kirim }
            pingMs = ((System.nanoTime() - mulai) / 1_000_000).toInt()
            siapDipakai()
        }
    }

    private fun siapDipakai() {
        val baru = sambungan != Sambungan.TERSAMBUNG
        sambungan = Sambungan.TERSAMBUNG
        diperbarui = false
        if (galat == "BELUM_NYAMBUNG") galat = null
        // Antrean ikut hilang saat sinyalnya putus; niat mencarinya belum tentu.
        if (baru && antrean != null && kunciSesi == null) {
            antrean = null
            pencari?.let { (nama, avatar) -> cariLawan(nama, avatar) }
        }
    }

    override fun tertahan(sebab: SoketIo.Sebab) {
        tahap = when (sebab) {
            SoketIo.Sebab.HP_OFFLINE -> Tahap.HP_OFFLINE
            SoketIo.Sebab.SERVER_TIDUR -> Tahap.MEMBANGUNKAN
            // Sekali tahu servernya sedang bangun, galat singkat di sela-selanya bukan berita baru.
            SoketIo.Sebab.LAINNYA -> if (tahap == Tahap.MEMBANGUNKAN) tahap else Tahap.MENGHUBUNGI
        }
    }

    private fun susulkan() = soket.kirim("game:requestResync") { jawab ->
        val b = jawab?.let { runCatching { json.decodeFromJsonElement<Balasan>(it) }.getOrNull() }
        val data = b?.data?.takeIf { b.ok && it !is JsonNull } ?: return@kirim
        val s = json.decodeFromJsonElement<Susulan>(data)
        pasangPapan(s.gridSize)
        daftar = s.pixels.map { it.ke(jam) }
        val lama = match ?: KeadaanMatch(target = room?.settings?.targetScore ?: 0)
        match = lama.copy(
            hud = lama.hud.copy(target = warna(s.targetColors), tinta = s.stroopInk?.let(::warna), level = s.level, chaos = ChaosModifier.of(s.chaos)),
            sisaMs = s.remainingMs ?: lama.sisaMs, suddenDeath = s.suddenDeath,
        )
        terapkanSkor(s.scoreboard, s.teams)
    }

    override fun terputus() {
        if (sambungan == Sambungan.TERSAMBUNG) { mulaiMenunggu = System.nanoTime(); tahap = Tahap.MENGHUBUNGI }
        sambungan = if (kunciSesi != null || sambungan == Sambungan.TERSAMBUNG) Sambungan.PUTUS else Sambungan.MENYAMBUNG
        sibuk = false
    }

    private inline fun <reified T> baca(isi: JsonElement?): T = json.decodeFromJsonElement(isi ?: JsonNull)

    override fun kejadian(nama: String, isi: JsonElement?, balas: ((JsonElement?) -> Unit)?) {
        // Server yang mengukur ping; balas dulu, baru kerjakan yang lain.
        if (nama == "net:ping") { balas?.invoke(null); return }
        kabarTerakhir = System.nanoTime()
        try {
            tangani(nama, isi)
        } catch (e: Exception) {
            // Satu pesan yang bentuknya tidak dikenal tidak boleh mematikan match.
            println("PixelMatrix: pesan $nama dilewati (${e.message})")
        }
    }

    private fun tangani(nama: String, isi: JsonElement?) {
        when (nama) {
            "room:state" -> {
                room = baca(isi)
                room?.let { r -> wajahTeman.keys.filter { id -> r.players.none { it.id == id } }.forEach(wajahTeman::remove) }
                if (room?.status == "waiting" && hasil == null) match = null
            }
            "queue:status" -> kabarAntrean(baca(isi))
            "queue:matched" -> {
                diterima(isi ?: JsonNull)
                antrean = null
                alat.suara.main(Efek.BUKA)
                alat.getar.rasakan(Getaran.HADIAH)
            }
            "match:emote" -> emotDatang(baca(isi))
            "player:face" -> {
                val w = baca<WajahKirim>(isi)
                val muka = w.face?.let(MukaPixel::dari)
                if (muka == null) wajahTeman.remove(w.playerId) else { wajahTeman[w.playerId] = muka; siapkanSuaraEmot() }
            }
            "chat:message" -> {
                val p = baca<PesanChat>(isi)
                chat += p
                if (chat.size > RIWAYAT_CHAT) chat.removeAt(0)
                if (p.playerId != saya && p.playerId !in bisu) {
                    gelembung[p.playerId] = p
                    if (match == null) { alat.suara.main(Efek.KETUK, laju = 1.35f); alat.getar.rasakan(Getaran.TIPIS) }
                }
            }
            "server:shutdown" -> diperbarui = true
            "error" -> galat = baca<Galat>(isi).code
            "game:countdown" -> hitungMundur(baca<HitungMundur>(isi).seconds)
            "game:started" -> mulaiMatch(baca(isi))
            "game:pixelSpawned" -> daftar = daftar + baca<PixelMuncul>(isi).pixel.ke(jam)
            "game:pixelExpired" -> {
                val id = baca<PixelPudar>(isi).pixelId
                daftar.find { it.id == id }?.let { p ->
                    efek.pudar(p.cell, ubin.ambil(p, true), false)
                    daftar = daftar - p
                }
            }
            "game:pixelClaimed" -> direbut(baca(isi))
            "game:clickRejected" -> ditolak(baca(isi))
            "game:bombHit" -> kenaBom(baca(isi))
            "game:targetChanged" -> {
                val g = baca<GantiTarget>(isi)
                val w = warna(g.colors)
                ubahHud { it.copy(target = w, tinta = g.stroopInk?.let(::warna), targetSegera = false) }
                efek.gantiTarget(w.first().argb)
                alat.suara.main(Efek.GANTI_TARGET, keras = 0.8f)
            }
            "game:boardShuffled" -> {
                val lama = daftar.associateBy { it.id }
                daftar = baca<PapanAcak>(isi).pixels.map { p -> lama[p.id]?.copy(cell = p.cell.ke()) ?: p.ke(jam) }
                alat.suara.main(Efek.ACAK, keras = 0.7f)
            }
            "game:tick" -> detak(baca(isi))
            "game:suddenDeath" -> {
                match = match?.copy(suddenDeath = true)
                daftar = emptyList()
                efek.guncangkan(0.3f)
                alat.suara.main(Efek.DEMAM)
            }
            "game:eliminated" -> {
                match = match?.copy(tereliminasi = true)
                alat.suara.main(Efek.TAMAT)
                alat.getar.rasakan(Getaran.BOM)
            }
            "game:ended" -> tamat(baca(isi))
        }
    }

    // ------------------------------------------------------------- match

    private fun warna(id: List<String>): List<PixelColor> = id.mapNotNull(PixelColor::of).ifEmpty { listOf(PixelColor.RED) }

    private inline fun ubahHud(f: (Hud) -> Hud) { match?.let { match = it.copy(hud = f(it.hud)) } }

    private fun pasangPapan(n: Int) {
        if (n == gridSize) return
        gridSize = n
        efek = EfekPapan(n).apply { kurangiGerak = alat.kurangiGerak }
    }

    private fun hitungMundur(detik: Int) {
        if (match == null || hasil != null) {
            hasil = null
            efek.bersihkan()
            daftar = emptyList()
            match = KeadaanMatch(target = room?.settings?.targetScore ?: 0, sisaMs = (room?.settings?.timeLimitSec ?: 0) * 1000.0)
            alat.suara.suasana(Suasana.MAIN)
        }
        PolaPapan.hitungMundur(detik)?.let { efek.tampilkan(it, 0xFFFFD23F.toInt(), 0.85f) }
        alat.suara.main(if (detik == 0) Efek.MULAI else Efek.HITUNG)
        alat.getar.rasakan(Getaran.TIPIS)
    }

    private fun mulaiMatch(m: MulaiMatch) {
        pasangPapan(m.gridSize)
        efek.bersihkan()
        daftar = emptyList()
        hasil = null
        hasilRonde = null
        emot.clear()
        tahanSampai = 0.0
        benar = 0; salahnya = 0; emas = 0; nyawa = 0; bomnya = 0; levelAkhir = m.level; detikLalu = 99
        match = KeadaanMatch(
            hud = Hud(target = warna(m.targetColors), level = m.level, nyawa = Rules.MP_STARTING_LIVES),
            sisaMs = m.timeLimitSec * 1000.0,
            target = m.targetScore,
        )
        efek.tampilkan(PolaPapan.MULAI, 0xFF63C74D.toInt(), 0.5f)
        alat.suara.suasana(Suasana.MAIN)
        alat.suara.main(Efek.MULAI)
    }

    private fun direbut(e: PixelDirebut) {
        val p = daftar.find { it.id == e.pixelId }
        daftar = daftar.filter { it.id != e.pixelId }
        val aku = e.byPlayerId == saya
        val jenis = PixelKind.of(e.kind)
        val w = p?.color ?: match?.hud?.target?.first() ?: PixelColor.RED
        val sel = e.cell.ke()
        efek.klaim(sel, warnaPercik(w, jenis), if (aku) e.points else 0, if (aku) e.combo else 0, jenis == PixelKind.GOLD && aku, p?.let { ubin.ambil(it, true) }, aku)
        room?.players?.find { it.id == e.byPlayerId }?.let { efek.capAvatar(avatar(it.avatar), sel, aku) }
        val geser = (sel.col + 0.5f) / gridSize * 1.4f - 0.7f
        if (!aku) { alat.suara.main(Efek.REBUT_LAWAN, keras = 0.7f, geser = geser); return }
        benar++
        when (jenis) {
            PixelKind.GOLD -> { emas++; alat.suara.main(Efek.EMAS, geser = geser); alat.getar.rasakan(Getaran.HADIAH) }
            PixelKind.LIFE -> { nyawa++; alat.suara.main(Efek.NYAWA, geser = geser); alat.getar.rasakan(Getaran.HADIAH) }
            else -> { alat.suara.benar(e.combo, geser); alat.getar.rasakan(Getaran.BENAR, min(1f, e.combo / 15f)) }
        }
        if (e.combo > 0 && e.combo % 5 == 0) efek.melayang("COMBO ${e.combo}", gridSize / 2f, gridSize * 0.3f, 0xFFFFE27A.toInt(), 0.92f, 0.95f)
        ubahHud { it.copy(skor = e.score, combo = e.combo, kali = comboMultiplier(e.combo)) }
        iramakan()
    }

    private fun ditolak(e: KlikDitolak) {
        // "Keduluan" bukan salah pemain, jadi tidak ada efek apa pun.
        if (e.reason != "wrongColor") return
        salahnya++
        tahanSampai = jam + 500
        daftar.find { it.id == e.pixelId }?.let { efek.salah(it.id, it.cell) }
        ubahHud { it.copy(combo = 0, kali = 1.0) }
        alat.suara.main(Efek.SALAH)
        alat.getar.rasakan(Getaran.SALAH)
        iramakan()
    }

    private fun kenaBom(e: KenaBom) {
        val p = daftar.find { it.id == e.pixelId }
        daftar = daftar.filter { it.id != e.pixelId }
        if (e.byPlayerId == saya) {
            bomnya++
            p?.let { efek.bom(it.cell) }
            ubahHud { it.copy(combo = 0, kali = 1.0, nyawa = e.livesLeft ?: it.nyawa) }
            alat.suara.main(Efek.BOM)
            alat.getar.rasakan(Getaran.BOM)
            iramakan()
        } else if (p != null) {
            efek.pudar(p.cell, ubin.ambil(p, true), false)
        }
    }

    private fun terapkanSkor(skor: List<BarisSkor>, tim: List<SkorTim>) {
        val m = match ?: return
        val aku = skor.find { it.playerId == saya }
        val timku = tim.find { it.team == aku?.team }
        val beku = timku?.frozenMs ?: aku?.frozenMs ?: 0.0
        if (beku > 0 && m.bekuMs <= 0) { alat.suara.main(Efek.BEKU); alat.getar.rasakan(Getaran.BOM) }
        match = m.copy(
            papanSkor = skor.sortedWith(compareBy<BarisSkor> { it.eliminated }.thenByDescending { it.score }),
            tim = tim,
            bekuMs = beku,
            tereliminasi = timku?.eliminated ?: aku?.eliminated ?: m.tereliminasi,
            hud = m.hud.copy(
                skor = aku?.score ?: m.hud.skor,
                combo = aku?.combo ?: m.hud.combo,
                kali = comboMultiplier(aku?.combo ?: 0),
                nyawa = timku?.lives ?: aku?.lives ?: m.hud.nyawa,
            ),
        )
    }

    private fun detak(d: Detak) {
        if (hasil != null) return
        berjalan = true
        if (match == null) match = KeadaanMatch(target = room?.settings?.targetScore ?: 0)
        terapkanSkor(d.scoreboard, d.teams)
        val m = match ?: return
        if (d.level > m.hud.level && m.hud.level > 0) {
            efek.naikLevel()
            efek.melayang("LEVEL ${d.level}", gridSize / 2f, gridSize * 0.52f, -1, 1.15f, 1.2f)
            alat.suara.main(Efek.NAIK_LEVEL)
        }
        levelAkhir = d.level
        val detik = ceil(d.remainingMs / 1000).toInt()
        if (detik in 1..5 && detik < detikLalu) alat.suara.main(Efek.HITUNG, laju = 1f + (5 - detik) * 0.08f)
        detikLalu = detik
        match = m.copy(
            sisaMs = d.remainingMs,
            majuLevel = d.levelFraction,
            hud = m.hud.copy(
                level = d.level,
                target = if (d.targetColors.isEmpty()) m.hud.target else warna(d.targetColors),
                tinta = d.stroopInk?.let(::warna),
                targetSegera = d.targetImminent,
                chaos = ChaosModifier.of(d.chaos),
            ),
        )
        iramakan()
    }

    /** Musik menegang di babak akhir, siapa pun yang sedang memimpin. */
    private fun iramakan() {
        val m = match ?: return
        val c = m.hud.combo
        efek.energi = min(1f, c / 10f)
        efek.demam = c >= 10
        efek.bahaya = if (m.hud.nyawa == 1) 1f else 0f
        val teratas = (m.tim.maxOfOrNull { it.score.toDouble() / it.targetScore.coerceAtLeast(1) })
            ?: (m.papanSkor.maxOfOrNull { it.score } ?: 0).toDouble() / m.target.coerceAtLeast(1)
        val balapan = ((teratas - Rules.MP_SCORE_WARNING_RATIO) / (1 - Rules.MP_SCORE_WARNING_RATIO)).coerceIn(0.0, 1.0)
        val waktu = (1 - m.sisaMs / Rules.MP_TIME_WARNING_MS).coerceIn(0.0, 1.0)
        alat.suara.irama(c, maxOf(balapan, waktu, if (m.hud.nyawa == 1) 0.7 else 0.0))
    }

    private fun tamat(h: HasilMatch) {
        efek.runtuhkan(daftar) { ubin.ambil(it, true) }
        daftar = emptyList()
        efek.demam = false; efek.energi = 0f; efek.bahaya = 0f
        berjalan = false
        hasil = h
        val aku = h.ranking.find { it.playerId == saya }
        val menang = menangkah(h)
        alat.suara.irama(0, 0.0)
        alat.suara.main(if (menang) Efek.REKOR else Efek.SELESAI)
        if (menang) efek.pesta()
        if (aku != null) {
            val ronde = Ronde(
                Mode.ONLINE, aku.score, levelAkhir, aku.bestCombo, benar, salahnya, emas, nyawa, bomnya,
                h.durationMs.toLong(), hariIni(), menang,
            )
            var catatan: HasilRonde? = null
            alat.gudang.ubah { p -> Pencatat.catat(p, ronde).also { catatan = it.second }.first }
            hasilRonde = catatan
        }
    }

    fun menangkah(h: HasilMatch): Boolean {
        val aku = h.ranking.find { it.playerId == saya } ?: return false
        if (h.teams.isEmpty()) return aku.rank == 1
        val timku = match?.papanSkor?.find { it.playerId == saya }?.team
        return h.teams.find { it.rank == 1 }?.team == timku
    }

    private companion object {
        const val BATAS_PERIKSA_MS = 6_000L
        const val BATAS_SUNYI_ROOM_MS = 12_000L
        const val RIWAYAT_CHAT = 30
        const val HENING_NS = 1_200_000_000L
        const val TEMPAT_EMOT = 4
    }
}
