package com.pixelmatrix.game.solo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pixelmatrix.engine.Bonus
import com.pixelmatrix.engine.BonusKind
import com.pixelmatrix.engine.BonusPhase
import com.pixelmatrix.engine.ChaosModifier
import com.pixelmatrix.engine.GameConfig
import com.pixelmatrix.engine.GameEvent
import com.pixelmatrix.engine.GameState
import com.pixelmatrix.engine.GameStatus
import com.pixelmatrix.engine.Pace
import com.pixelmatrix.engine.Pixel
import com.pixelmatrix.engine.PixelColor
import com.pixelmatrix.engine.PixelKind
import com.pixelmatrix.engine.RejectReason
import com.pixelmatrix.engine.Rules
import com.pixelmatrix.engine.applyClick
import com.pixelmatrix.engine.canContinue
import com.pixelmatrix.engine.chaosModifierFor
import com.pixelmatrix.engine.comboMultiplier
import com.pixelmatrix.engine.continueFromCheckpoint
import com.pixelmatrix.engine.createGameState
import com.pixelmatrix.engine.isMaxCurveLevel
import com.pixelmatrix.engine.isStroopActive
import com.pixelmatrix.engine.pauseGame
import com.pixelmatrix.engine.remainingRatio
import com.pixelmatrix.engine.resumeGame
import com.pixelmatrix.engine.soloIntensity
import com.pixelmatrix.engine.startGame
import com.pixelmatrix.engine.startingAtLevel
import com.pixelmatrix.engine.step
import com.pixelmatrix.engine.stroopInkFor
import com.pixelmatrix.game.Alat
import com.pixelmatrix.game.data.HasilRonde
import com.pixelmatrix.game.data.Mode
import com.pixelmatrix.game.data.Pencatat
import com.pixelmatrix.game.data.Perekam
import com.pixelmatrix.game.data.Progres
import com.pixelmatrix.game.data.Rekaman
import com.pixelmatrix.game.data.Ronde
import com.pixelmatrix.game.data.hariIni
import com.pixelmatrix.game.data.seedHarian
import com.pixelmatrix.game.gambar.MERAH_BOM
import com.pixelmatrix.game.gambar.MERAH_JAMBU
import com.pixelmatrix.game.gambar.PolaPapan
import com.pixelmatrix.game.gambar.Wajah
import com.pixelmatrix.game.gambar.argb
import com.pixelmatrix.game.gambar.warnaPercik
import com.pixelmatrix.game.papan.EfekPapan
import com.pixelmatrix.game.papan.PetakPola
import com.pixelmatrix.game.papan.SumberPapan
import com.pixelmatrix.game.papan.UbinPapan
import com.pixelmatrix.game.suara.Efek
import com.pixelmatrix.game.suara.Getaran
import com.pixelmatrix.game.suara.KamusEfek
import kotlin.math.abs
import kotlin.math.min

enum class Fase { HITUNG, MAIN, JEDA, PENJELASAN, RUNTUH, HASIL }

/**
 * Mekanik yang dijelaskan sekali, tepat saat pertama kali muncul.
 *
 * Yang [menghentikan] permainan hanya yang bisa merugikan kalau belum paham.
 * Emas dan nyawa selalu menguntungkan, jadi cukup satu baris di bawah papan;
 * permainannya tidak perlu berhenti dua kali di menit pertama.
 */
enum class Topik(val menghentikan: Boolean, val level: (Pace) -> Int) {
    EMAS(false, Pace::goldLevel),
    NYAWA(false, Pace::lifeLevel),
    BOM(true, Pace::bombLevel),
    DUA_TARGET(true, Pace::dualTargetLevel),
    STROOP(true, Pace::stroopLevel),
    CHAOS(true, { Rules.CHAOS_FIRST_LEVEL }),
}

/** Babak bonus yang sedang berjalan, seperti yang perlu diketahui layarnya. */
data class HudBonus(
    val jenis: BonusKind,
    val fase: BonusPhase,
    val poin: Int,
    val kena: Int,
    /** Ketukan benar untuk sempurna; 0 kalau tidak ada batasnya. */
    val tujuan: Int,
    val warna: PixelColor,
    val sempurna: Boolean,
    val sisaDetik: Int,
)

data class Hud(
    val skor: Int = 0,
    val combo: Int = 0,
    val kali: Double = 1.0,
    val nyawa: Int? = null,
    val level: Int = 1,
    val levelMaks: Boolean = false,
    /** Klik yang sudah terkumpul menuju level berikutnya, dan berapa yang dibutuhkan. */
    val menujuLevel: Int = 0,
    val panjangLevel: Int = Rules.CLICKS_PER_LEVEL,
    val target: List<PixelColor> = listOf(PixelColor.RED),
    val tinta: List<PixelColor>? = null,
    val targetSegera: Boolean = false,
    val chaos: ChaosModifier? = null,
    /** Sisa detik, dibulatkan ke atas; `null` kalau tanpa batas waktu. */
    val sisaDetik: Int? = null,
    val bonus: HudBonus? = null,
)

/**
 * Aturan tiap mode solo. Engine-nya sama; yang beda hanya konfigurasinya.
 *
 * Klasik memakai tempo 2 sejak 1.4.0: awalnya rapat, dan ada babak bonusnya.
 * Harian dan Kilat dibatasi waktu, jadi pixelnya dibuat dua kali lebih deras: di
 * 60 detik tidak ada waktu untuk menunggu.
 */
internal data class AturanMode(val config: GameConfig, val levelAwal: Int, val batasDetik: Int?) {
    companion object {
        fun untuk(mode: Mode): AturanMode = when (mode) {
            Mode.HARIAN -> AturanMode(GameConfig(spawnCrowdFactor = 2.0, timeLimitMs = 90_000.0, continues = 0), 4, 90)
            Mode.KILAT -> AturanMode(GameConfig(spawnCrowdFactor = 2.0, startingLives = null, timeLimitMs = 60_000.0, continues = 0), 3, 60)
            else -> AturanMode(GameConfig(pace = Pace.DUA), 1, null)
        }
    }
}

/**
 * Satu sesi bermain sendirian: menyetir engine, lalu menerjemahkan tiap
 * kejadiannya jadi efek, suara, dan getar.
 */
class SesiSolo(
    val mode: Mode,
    private val alat: Alat,
    private val seedTetap: Int? = null,
    private val hari: Long = hariIni(),
) : SumberPapan {
    internal val aturan = AturanMode.untuk(mode)
    val efek = EfekPapan(aturan.config.gridSize).apply { kurangiGerak = alat.kurangiGerak }
    val ubin = UbinPapan(alat.kulit)
    val frame = mutableLongStateOf(0L)

    var fase by mutableStateOf(Fase.HITUNG)
        private set
    var hud by mutableStateOf(Hud())
        private set
    var penjelasan by mutableStateOf<Topik?>(null)
        private set
    /** Mekanik baru yang cukup dikabari sebaris, tanpa menghentikan permainan. */
    var kabar by mutableStateOf<Topik?>(null)
        private set
    private var kabarSampai = 0f
    var hasil by mutableStateOf<HasilRonde?>(null)
        private set
    /** Sisa waktu 0..1 untuk bilah; dibaca hanya di fase gambar. */
    val sisaWaktu = androidx.compose.runtime.mutableFloatStateOf(1f)

    private var seed = 0
    private var state: GameState = buatRonde()
    /**
     * Waktu yang sudah lewat di layar tapi belum cukup untuk satu detak engine.
     *
     * Engine maju dalam detak tetap supaya rondenya bisa diputar ulang persis sama
     * di server. Sisanya tetap dipakai menggambar, jadi layar 120 Hz tidak
     * terlihat tersendat.
     */
    private var sisaDetak = 0.0
    private var detak = 0
    private val perekam = Perekam()
    private var fasePapan = 0f
    private var hitung = 3
    private var emas = 0
    private var nyawaDiambil = 0
    private var bomKena = 0
    /** Progres sebelum ronde ini dicatat; "lanjut" menghitung ulang dari sini. */
    private var dasarCatatan: Progres? = null
    private var degup = 0f
    /** Raut Piko, penonton di atas papan. */
    var wajah by mutableStateOf(Wajah.SENYUM)
        private set
    private var wajahSampai = 0f
    private var jamPiko = 0f
    private val pola = PetakPola()
    private var petakMenyala: String? = null

    init {
        perbaruiHud()
        mulaiHitung()
    }

    // --------------------------------------------------------- SumberPapan

    override val ukuran: Int get() = state.config.gridSize
    override val pixels: List<Pixel> get() = if (fase == Fase.RUNTUH || fase == Fase.HASIL) emptyList() else state.board.pixels
    override fun umur(p: Pixel): Float = (state.elapsedMs + sisaDetak - p.spawnedAtMs).toFloat()
    override fun sisa(p: Pixel): Float = remainingRatio(p, state.elapsedMs + sisaDetak).toFloat()
    override fun sembunyikanSimbol(p: Pixel): Boolean = p.kind == PixelKind.NORMAL && hud.chaos == ChaosModifier.BLACKOUT && hud.bonus == null
    override val petak: PetakPola? get() = pola.takeIf { fase != Fase.RUNTUH && fase != Fase.HASIL && state.bonus?.kind == BonusKind.MEMORY && state.board.pixels.isNotEmpty() }

    // ------------------------------------------------------------- kontrol

    private fun buatRonde(): GameState {
        seed = seedTetap ?: if (mode == Mode.HARIAN) seedHarian(hari) else System.nanoTime().toInt()
        return createGameState(seed, aturan.config).startingAtLevel(aturan.levelAwal)
    }

    private fun mulaiHitung() {
        hitung = 3
        fasePapan = 0f
        fase = Fase.HITUNG
        detakHitung()
    }

    private fun detakHitung() {
        PolaPapan.hitungMundur(hitung)?.let {
            efek.tampilkan(it, if (hitung == 0) HIJAU else state.board.targetColors.first().argb, 0.46f)
        }
        alat.suara.main(if (hitung == 0) Efek.MULAI else Efek.HITUNG)
        alat.getar.rasakan(Getaran.TIPIS)
    }

    fun ulang() {
        efek.bersihkan()
        state = buatRonde()
        sisaDetak = 0.0; detak = 0
        perekam.ulang()
        emas = 0; nyawaDiambil = 0; bomKena = 0
        dasarCatatan = null
        hasil = null
        kabar = null
        alat.suara.redam(false)
        perbaruiHud()
        mulaiHitung()
    }

    fun lanjutDariCheckpoint() {
        if (!canContinue(state)) return
        efek.bersihkan()
        perekam.lanjut(detak)
        state = pauseGame(continueFromCheckpoint(state))
        hasil = null
        perbaruiHud()
        mulaiHitung()
    }

    val bisaLanjut: Int? get() = if (canContinue(state)) state.checkpoint?.level else null
    val sisaLanjut: Int get() = state.continuesLeft

    /** Catatan ronde ini untuk papan peringkat; `null` kalau terlalu panjang untuk dikirim. */
    val rekaman: Rekaman? get() = perekam.hasil(mode, seed, hari, detak, aturan.config.pace.nomor)

    fun jeda() {
        if (fase != Fase.MAIN && fase != Fase.HITUNG) return
        state = pauseGame(state)
        fase = Fase.JEDA
        alat.suara.redam(true)
    }

    fun lanjutkan() {
        if (fase != Fase.JEDA) return
        alat.suara.redam(false)
        mulaiHitung()
    }

    fun tutupPenjelasan() {
        val topik = penjelasan ?: return
        alat.gudang.ubah { it.copy(tutorialDilihat = it.tutorialDilihat + topik.name) }
        penjelasan = null
        alat.suara.redam(false)
        mulaiHitung()
    }

    /** Pemain memilih berhenti: skornya tetap dicatat. */
    fun akhiri() {
        alat.suara.redam(false)
        state = state.copy(status = GameStatus.FINISHED)
        tamat()
    }

    fun sentuh(baris: Int, kolom: Int) {
        if (fase != Fase.MAIN) return
        val babak = state.bonus
        // Sebelum babaknya dibuka, ketukan belum berarti apa-apa.
        if (babak != null && babak.phase(state.elapsedMs) != BonusPhase.PLAY) return
        val p = kenai(baris, kolom, babak?.kind)
        if (p == null) {
            // Sel kosong tidak dihukum; riak kecil memberi tahu ketukannya sampai.
            efek.riak(kolom + 0.5f, baris + 0.5f, -1, 0.16f)
            return
        }
        perekam.ketuk(detak, p.id)
        val sebelum = state.board.pixels
        val r = applyClick(state, p.id)
        state = r.state
        for (e in r.events) {
            if (e is GameEvent.BonusReady) efek.runtuhkan(sebelum - p) { ubin.ambil(it, true) }
            terima(e, p)
        }
        perbaruiHud()
        if (state.status == GameStatus.GAME_OVER) tamat()
    }

    private fun kenai(baris: Int, kolom: Int, babak: BonusKind?): Pixel? {
        val pixels = state.board.pixels
        // Petak pola menutup 2x2 sel; `cell`-nya sel kiri atas.
        if (babak == BonusKind.MEMORY) return pixels.find { baris - it.cell.row in 0..1 && kolom - it.cell.col in 0..1 }
        pixels.find { it.cell.row == baris && it.cell.col == kolom }?.let { return it }
        // Hujan emas itu soal menepuk secepatnya, jadi meleset satu sel tetap dihitung.
        return if (babak == BonusKind.GOLD_RAIN) pixels.find { abs(it.cell.row - baris) <= 1 && abs(it.cell.col - kolom) <= 1 } else null
    }

    // ---------------------------------------------------------------- jalan

    fun maju(dtMs: Float) {
        val dt = min(dtMs, 100f)
        efek.maju(dt / 1000f)
        jamPiko += dt / 1000f
        if (kabar != null && jamPiko > kabarSampai) kabar = null
        wajah = when {
            jamPiko < wajahSampai -> wajah
            hud.combo >= 5 || hud.bonus != null -> Wajah.GIRANG
            hud.nyawa == 1 -> Wajah.SEDIH
            jamPiko % 3.4f < 0.14f -> Wajah.KEDIP
            else -> Wajah.SENYUM
        }
        when (fase) {
            Fase.HITUNG -> {
                fasePapan += dt / 1000f
                if (fasePapan >= if (hitung == 0) 0.3f else 0.48f) {
                    fasePapan = 0f
                    if (hitung == 0) {
                        state = if (state.status == GameStatus.PAUSED) resumeGame(state) else startGame(state)
                        fase = Fase.MAIN
                    } else {
                        hitung--
                        detakHitung()
                    }
                }
            }
            Fase.MAIN -> if (efek.henti <= 0f) {
                sisaDetak += dt
                while (sisaDetak >= Rekaman.DETAK_MS && state.status == GameStatus.RUNNING) {
                    sisaDetak -= Rekaman.DETAK_MS
                    detak++
                    val sebelum = state.board.pixels
                    val r = step(state, Rekaman.DETAK_MS)
                    state = r.state
                    for (e in r.events) terima(e, if (e is GameEvent.PixelExpired) sebelum.find { it.id == e.pixelId } else null)
                }
                majukanPola(dt / 1000f)
                val batas = state.config.timeLimitMs
                val babak = state.bonus
                if (babak != null) sisaWaktu.floatValue = Bonus.remaining(babak, babak.finishedAtMs ?: state.elapsedMs).toFloat()
                else if (batas != null) sisaWaktu.floatValue = (1 - state.elapsedMs / batas).toFloat().coerceIn(0f, 1f)
                perbaruiHud()
                if (hud.nyawa == 1) {
                    degup += dt / 1000f
                    if (degup > 1.05f) { degup = 0f; alat.getar.rasakan(Getaran.JANTUNG) }
                }
                if (state.status == GameStatus.FINISHED) tamat() else if (state.bonus == null) periksaPenjelasan()
            }
            Fase.RUNTUH -> {
                fasePapan += dt / 1000f
                if (fasePapan > 0.95f) { fase = Fase.HASIL }
            }
            Fase.JEDA, Fase.PENJELASAN, Fase.HASIL -> Unit
        }
        frame.longValue++
    }

    private fun periksaPenjelasan() {
        val dilihat = alat.gudang.progres.tutorialDilihat
        val level = state.board.level
        val perlu = Topik.entries.filter { t ->
            val mulai = t.level(aturan.config.pace)
            t.name !in dilihat && (t != Topik.NYAWA || state.score.lives != null) &&
                (mulai == level || (mulai < level && state.board.pixels.any { cocok(t, it) }))
        }
        // Bom tidak boleh menunggu kabar emas selesai dibaca.
        val topik = perlu.firstOrNull { it.menghentikan } ?: perlu.firstOrNull() ?: return
        if (!topik.menghentikan) {
            // Satu kabar selesai dibaca dulu sebelum yang berikutnya.
            if (kabar != null) return
            alat.gudang.ubah { it.copy(tutorialDilihat = it.tutorialDilihat + topik.name) }
            kabar = topik
            kabarSampai = jamPiko + 5f
            alat.suara.main(Efek.BUKA, keras = 0.7f)
            return
        }
        state = pauseGame(state)
        penjelasan = topik
        fase = Fase.PENJELASAN
        alat.suara.redam(true)
        alat.suara.main(Efek.BUKA)
    }

    /** Nyala tiap petak "ingat pola", beserta nadanya saat urutannya ditunjukkan. */
    private fun majukanPola(dt: Float) {
        val babak = state.bonus?.takeIf { it.kind == BonusKind.MEMORY } ?: run { petakMenyala = null; return }
        pola.warna = babak.color.argb
        pola.redupkan(dt)
        val nyala = babak.litPad(state.elapsedMs)
        if (nyala != null) nomorPetak(nyala)?.let {
            pola.nyala[it] = 1f
            if (nyala != petakMenyala) bunyikanPetak(it)
        }
        petakMenyala = nyala
    }

    private fun nomorPetak(id: String): Int? = state.board.pixels.find { it.id == id }?.let(::nomorPetak)
    private fun nomorPetak(p: Pixel): Int = p.cell.row + p.cell.col / 3

    private fun bunyikanPetak(i: Int) {
        alat.suara.main(Efek.BENAR, KamusEfek.TANGGA[i] / KamusEfek.TANGGA[0], 0.95f, (i % 3 - 1) * 0.6f)
        alat.getar.rasakan(Getaran.TIPIS)
    }

    private fun cocok(t: Topik, p: Pixel) = when (t) {
        Topik.EMAS -> p.kind == PixelKind.GOLD
        Topik.NYAWA -> p.kind == PixelKind.LIFE
        Topik.BOM -> p.kind == PixelKind.BOMB
        else -> false
    }

    private fun terima(e: GameEvent, p: Pixel?) {
        val s = alat.suara
        val g = alat.getar
        when (e) {
            is GameEvent.PixelClaimed -> {
                val geser = (e.cell.col + 0.5f) / ukuran * 1.4f - 0.7f
                efek.klaim(e.cell, warnaPercik(e.color, e.kind), e.points, e.combo, e.kind == PixelKind.GOLD, p?.let { ubin.ambil(it, !sembunyikanSimbol(it)) })
                when (e.kind) {
                    PixelKind.GOLD -> { emas++; s.main(Efek.EMAS, geser = geser); g.rasakan(Getaran.HADIAH) }
                    PixelKind.LIFE -> { nyawaDiambil++; s.main(Efek.NYAWA, geser = geser); g.rasakan(Getaran.HADIAH) }
                    else -> { s.benar(e.combo, geser); g.rasakan(Getaran.BENAR, min(1f, e.combo / 15f)) }
                }
                if (e.combo == 10 || e.combo == 20) {
                    s.main(Efek.DEMAM)
                    efek.guncangkan(0.1f)
                    efek.riak(e.cell.col + 0.5f, e.cell.row + 0.5f, 0xFFFFE27A.toInt(), 1.2f, 7f)
                }
                if (e.combo % 5 == 0) efek.melayang("COMBO ${e.combo}", ukuran / 2f, ukuran * 0.3f, 0xFFFFE27A.toInt(), 0.92f, 0.95f)
            }
            is GameEvent.ClickRejected -> if (e.reason == RejectReason.WRONG_COLOR && p != null) {
                efek.salah(p.id, p.cell)
                efek.melayang("-${e.penalty}", p.cell.col + 0.5f, p.cell.row + 0.2f, MERAH_BOM, 0.55f)
                kaget(Wajah.KAGET, 0.7f)
                s.main(Efek.SALAH)
                g.rasakan(Getaran.SALAH)
            }
            is GameEvent.BombHit -> if (p != null) {
                bomKena++
                efek.bom(p.cell)
                kaget(Wajah.SEDIH, 1.3f)
                s.main(Efek.BOM)
                g.rasakan(Getaran.BOM)
            }
            is GameEvent.LifeGained -> efek.melayang("+1", ukuran / 2f, ukuran * 0.55f, MERAH_JAMBU, 1.1f, 0.9f)
            is GameEvent.PixelExpired -> if (p != null) efek.pudar(p.cell, ubin.ambil(p, true), e.wasTarget)
            is GameEvent.TargetChanged -> {
                efek.gantiTarget(e.colors.first().argb)
                s.main(Efek.GANTI_TARGET, keras = 0.8f)
            }
            is GameEvent.LevelUp -> {
                efek.naikLevel()
                efek.melayang("LEVEL ${e.level}", ukuran / 2f, ukuran * 0.52f, -1, 1.15f, 1.2f)
                s.main(Efek.NAIK_LEVEL)
                g.rasakan(Getaran.NAIK)
            }
            GameEvent.BoardShuffled -> s.main(Efek.ACAK, keras = 0.7f)
            is GameEvent.BonusReady -> {
                kabar = null
                s.main(Efek.BABAK)
                g.rasakan(Getaran.NAIK)
            }
            is GameEvent.BonusStarted -> {
                s.main(Efek.MULAI)
                if (e.kind == BonusKind.SWEEP) state.bonus?.let { efek.gantiTarget(it.color.argb) }
            }
            is GameEvent.BonusHit -> if (state.bonus?.kind == BonusKind.MEMORY && p != null) {
                val i = nomorPetak(p)
                pola.nyala[i] = 1f
                bunyikanPetak(i)
                efek.riak(e.cell.col + 1f, e.cell.row + 1f, e.color.argb, 0.7f)
                efek.melayang("+${e.points}", e.cell.col + 1f, e.cell.row + 0.8f, -1, 0.7f)
            } else {
                val geser = (e.cell.col + 0.5f) / ukuran * 1.4f - 0.7f
                efek.klaim(e.cell, warnaPercik(e.color, e.kind), e.points, e.hits, false, p?.let { ubin.ambil(it, true) })
                s.benar(e.hits, geser)
                g.rasakan(Getaran.BENAR, min(1f, e.hits / 15f))
            }
            is GameEvent.BonusMissed -> if (p != null) {
                if (state.bonus?.kind == BonusKind.MEMORY) efek.guncangkan(0.2f) else efek.salah(p.id, p.cell)
                kaget(Wajah.KAGET, 0.9f)
                s.main(Efek.SALAH)
                g.rasakan(Getaran.SALAH)
            }
            is GameEvent.BonusEnded -> {
                if (e.perfect) efek.pesta() else if (e.points > 0) efek.naikLevel()
                s.main(if (e.perfect) Efek.REKOR else Efek.SELESAI)
                g.rasakan(Getaran.HADIAH)
            }
            GameEvent.BonusClosed -> s.main(Efek.WUSH)
            is GameEvent.ComboBroken, is GameEvent.CheckpointReached, is GameEvent.GameOver,
            is GameEvent.TargetScoreReached, is GameEvent.PixelSpawned -> Unit
        }
    }

    private fun kaget(w: Wajah, lama: Float) { wajah = w; wajahSampai = jamPiko + lama }

    private fun tamat() {
        val habis = state.status == GameStatus.GAME_OVER
        efek.runtuhkan(state.board.pixels) { ubin.ambil(it, true) }
        if (habis) efek.tampilkan(PolaPapan.SEDIH, MERAH_BOM, 0.95f)
        fasePapan = 0f
        catat()
        fase = Fase.RUNTUH
        alat.suara.irama(0, 0.0)
        val h = hasil
        alat.suara.main(if (h?.rekorBaru == true) Efek.REKOR else if (habis) Efek.TAMAT else Efek.SELESAI)
        if (h?.rekorBaru == true) efek.pesta()
        efek.demam = false
        efek.energi = 0f
        efek.bahaya = 0f
    }

    private fun catat() {
        val dasar = dasarCatatan ?: alat.gudang.progres.also { dasarCatatan = it }
        val s = state.score
        val ronde = Ronde(
            mode = mode,
            skor = s.score,
            level = state.board.level,
            combo = s.bestCombo,
            benar = s.correctClicks - aturan.config.pace.clicksToReach(aturan.levelAwal),
            salah = s.wrongClicks - bomKena,
            emas = emas,
            nyawa = nyawaDiambil,
            bom = bomKena,
            durasiMs = state.elapsedMs.toLong(),
            hari = hari,
        )
        val (baru, h) = Pencatat.catat(dasar, ronde)
        // Peringkat dan pencapaiannya datang belakangan dari server, jadi tidak ikut diulang dari dasar.
        alat.gudang.ubah {
            baru.copy(
                setelan = it.setelan, tutorialDilihat = it.tutorialDilihat, sudahCaraMain = it.sudahCaraMain,
                peringkatTerbaik = it.peringkatTerbaik, pencapaian = baru.pencapaian + it.pencapaian,
            )
        }
        alat.akun.catatRonde(rekaman, s.score)
        hasil = h
    }

    private fun perbaruiHud() {
        val b = state.board
        val s = state.score
        val batas = state.config.timeLimitMs
        val pace = state.config.pace
        val levelKlik = pace.levelFor(s.correctClicks)
        val babak = state.bonus
        val baru = Hud(
            skor = s.score,
            combo = s.combo,
            kali = comboMultiplier(s.combo),
            nyawa = s.lives,
            level = b.level,
            levelMaks = isMaxCurveLevel(b.level),
            menujuLevel = s.correctClicks - pace.clicksToReach(levelKlik),
            panjangLevel = pace.clicksInLevel(levelKlik),
            target = b.targetColors,
            tinta = if (isStroopActive(b.level, pace)) stroopInkFor(b.targetColors, b.targetChangesAtMs + b.chaosSeed) else null,
            targetSegera = state.status == GameStatus.RUNNING && b.targetChangesAtMs - state.elapsedMs <= Rules.TARGET_WARNING_MS,
            chaos = chaosModifierFor(b.chaosSeed, b.level),
            sisaDetik = batas?.let { detikLagi(it) },
            bonus = babak?.let {
                HudBonus(it.kind, it.phase(state.elapsedMs), it.points, it.hits, it.goal, it.color, it.perfect, detikLagi(it.endsAtMs))
            },
        )
        if (baru != hud) {
            val lama = hud.sisaDetik
            val babakLama = hud.bonus
            hud = baru
            val babakKini = baru.bonus
            if (babakKini?.fase == BonusPhase.PLAY && babakLama?.fase == BonusPhase.PLAY && babakKini.sisaDetik < babakLama.sisaDetik && babakKini.sisaDetik in 1..3) {
                alat.suara.main(Efek.HITUNG, laju = 1f + (3 - babakKini.sisaDetik) * 0.08f, keras = 0.7f)
            }
            if (lama != null && baru.sisaDetik != null && baru.sisaDetik != lama && baru.sisaDetik in 1..5) {
                alat.suara.main(Efek.HITUNG, laju = 1f + (5 - baru.sisaDetik) * 0.08f, keras = 0.8f)
            }
        }
        // Di babak bonus papannya berpesta, apa pun keadaan ronde biasanya.
        efek.energi = if (babak != null) 1f else min(1f, s.combo / 10f)
        efek.demam = babak?.kind == BonusKind.GOLD_RAIN || (babak == null && s.combo >= 10)
        efek.bahaya = if (s.lives == 1 && babak == null) 1f else 0f
        alat.suara.irama(if (babak != null) 20 else s.combo, if (babak != null) 0.0 else soloIntensity(s.lives))
    }

    private fun detikLagi(sampai: Double): Int = Math.ceil((sampai - state.elapsedMs).coerceAtLeast(0.0) / 1000).toInt()

    /** Dipakai test untuk melompat ke keadaan tertentu. */
    internal fun pasangKeadaan(ubah: (GameState) -> GameState) { state = ubah(state); fase = Fase.MAIN; perbaruiHud() }
    internal val keadaan: GameState get() = state

    private companion object { const val HIJAU = 0xFF63C74D.toInt() }
}
