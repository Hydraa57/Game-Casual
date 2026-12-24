package com.pixelmatrix.game.duel

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.pixelmatrix.engine.GameConfig
import com.pixelmatrix.engine.GameEvent
import com.pixelmatrix.engine.GameState
import com.pixelmatrix.engine.GameStatus
import com.pixelmatrix.engine.Pixel
import com.pixelmatrix.engine.PixelColor
import com.pixelmatrix.engine.PixelKind
import com.pixelmatrix.engine.RejectReason
import com.pixelmatrix.engine.Rules
import com.pixelmatrix.engine.applyClick
import com.pixelmatrix.engine.createGameState
import com.pixelmatrix.engine.remainingRatio
import com.pixelmatrix.engine.startGame
import com.pixelmatrix.engine.startingAtLevel
import com.pixelmatrix.engine.step
import com.pixelmatrix.game.Alat
import com.pixelmatrix.game.LocalAlat
import com.pixelmatrix.game.R
import com.pixelmatrix.game.data.Mode
import com.pixelmatrix.game.data.Pencatat
import com.pixelmatrix.game.data.Ronde
import com.pixelmatrix.game.data.hariIni
import com.pixelmatrix.game.gambar.Ikon
import com.pixelmatrix.game.gambar.PolaPapan
import com.pixelmatrix.game.gambar.Wajah
import com.pixelmatrix.game.gambar.argb
import com.pixelmatrix.game.gambar.warnaPercik
import com.pixelmatrix.game.komponen.Kartu
import com.pixelmatrix.game.komponen.Piko
import com.pixelmatrix.game.komponen.Teks
import com.pixelmatrix.game.komponen.Tombol
import com.pixelmatrix.game.komponen.TombolIkon
import com.pixelmatrix.game.komponen.TombolLembut
import com.pixelmatrix.game.papan.EfekPapan
import com.pixelmatrix.game.papan.Papan
import com.pixelmatrix.game.papan.SumberPapan
import com.pixelmatrix.game.papan.UbinPapan
import com.pixelmatrix.game.solo.Lapisan
import com.pixelmatrix.game.solo.LayarPenuh
import com.pixelmatrix.game.solo.LayarTetapNyala
import com.pixelmatrix.game.solo.PutarFrame
import com.pixelmatrix.game.solo.UbinContoh
import com.pixelmatrix.game.solo.namaWarna
import com.pixelmatrix.game.suara.Efek
import com.pixelmatrix.game.suara.Getaran
import com.pixelmatrix.game.suara.Suasana
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.badan
import com.pixelmatrix.game.tema.judul
import kotlin.math.ceil
import kotlin.math.min

/**
 * Duel satu HP: dua papan, dua pemain duduk berhadapan.
 *
 * Kedua papan memakai seed yang sama, jadi tidak ada yang dapat papan lebih
 * mudah. Tidak ada nyawa: salah ketuk memotong poin dan membekukan papan
 * sebentar, supaya asal menggaruk layar selalu lebih rugi.
 */
class SisiDuel(private val alat: Alat) : SumberPapan {
    override val ukuran = 6
    val efek = EfekPapan(6).apply { kurangiGerak = alat.kurangiGerak }
    val ubin = UbinPapan(alat.gudang.setelan.kulit)
    internal var state: GameState = buat(0)
        private set
    var skor by mutableIntStateOf(0)
        private set
    var target by mutableStateOf(listOf(PixelColor.RED))
        private set
    var combo by mutableIntStateOf(0)
        private set
    private var beku = 0f

    private fun buat(seed: Int) = createGameState(
        seed, GameConfig(gridSize = 6, spawnCrowdFactor = 1.8, startingLives = null, timeLimitMs = DETIK * 1000.0, targetScore = TARGET, continues = 0),
    ).startingAtLevel(4)

    override val pixels: List<Pixel> get() = if (state.status == GameStatus.FINISHED) emptyList() else state.board.pixels
    override fun umur(p: Pixel) = (state.elapsedMs - p.spawnedAtMs).toFloat()
    override fun sisa(p: Pixel) = remainingRatio(p, state.elapsedMs).toFloat()
    override fun sembunyikanSimbol(p: Pixel) = false

    fun siapkan(seed: Int) { efek.bersihkan(); state = buat(seed); beku = 0f; salin() }
    fun mulai() { state = startGame(state) }

    private fun salin() {
        skor = state.score.score
        target = state.board.targetColors
        combo = state.score.combo
        efek.energi = min(1f, combo / 10f)
        efek.demam = combo >= 10
    }

    fun maju(dt: Float, main: Boolean) {
        efek.maju(dt / 1000f)
        beku = (beku - dt / 1000f).coerceAtLeast(0f)
        if (!main || efek.henti > 0f) return
        val sebelum = state.board.pixels
        val r = step(state, dt.toDouble())
        state = r.state
        for (e in r.events) when (e) {
            is GameEvent.PixelExpired -> sebelum.find { it.id == e.pixelId }?.let { efek.pudar(it.cell, ubin.ambil(it, true), e.wasTarget) }
            is GameEvent.TargetChanged -> { efek.gantiTarget(e.colors.first().argb); alat.suara.main(Efek.GANTI_TARGET, keras = 0.5f) }
            else -> Unit
        }
        salin()
    }

    fun sentuh(baris: Int, kolom: Int) {
        if (state.status != GameStatus.RUNNING || beku > 0f) return
        val p = state.board.pixels.find { it.cell.row == baris && it.cell.col == kolom }
        if (p == null) { efek.riak(kolom + 0.5f, baris + 0.5f, -1, 0.16f); return }
        val r = applyClick(state, p.id)
        state = r.state
        for (e in r.events) when (e) {
            is GameEvent.PixelClaimed -> {
                efek.klaim(e.cell, warnaPercik(e.color, e.kind), e.points, e.combo, e.kind == PixelKind.GOLD, ubin.ambil(p, true))
                if (e.kind == PixelKind.GOLD) alat.suara.main(Efek.EMAS) else alat.suara.benar(e.combo, 0f)
                alat.getar.rasakan(Getaran.BENAR, 0.4f)
            }
            is GameEvent.ClickRejected -> if (e.reason == RejectReason.WRONG_COLOR) {
                beku = 0.5f
                efek.salah(p.id, p.cell)
                efek.melayang("-${Rules.WRONG_CLICK_PENALTY}", kolom + 0.5f, baris + 0.2f, 0xFFFF4D5A.toInt(), 0.6f)
                alat.suara.main(Efek.SALAH)
                alat.getar.rasakan(Getaran.SALAH)
            }
            is GameEvent.BombHit -> { beku = 1f; efek.bom(p.cell); alat.suara.main(Efek.BOM); alat.getar.rasakan(Getaran.BOM) }
            is GameEvent.LevelUp -> efek.naikLevel()
            else -> Unit
        }
        salin()
    }

    companion object { const val TARGET = 1500; const val DETIK = 60 }
}

enum class FaseDuel { SIAP, HITUNG, MAIN, JEDA, HASIL }

class SesiDuel(private val alat: Alat) {
    val atas = SisiDuel(alat)
    val bawah = SisiDuel(alat)
    val frame = mutableLongStateOf(0L)
    var fase by mutableStateOf(FaseDuel.SIAP)
        private set
    var sisa by mutableIntStateOf(SisiDuel.DETIK)
        private set
    var menangAtas by mutableIntStateOf(0)
        private set
    var menangBawah by mutableIntStateOf(0)
        private set
    /** -1 atas menang, 1 bawah menang, 0 seri. */
    var pemenang by mutableIntStateOf(0)
        private set
    private var hitung = 3
    private var jam = 0f

    fun mulai(seed: Int = System.nanoTime().toInt()) {
        atas.siapkan(seed); bawah.siapkan(seed)
        sisa = SisiDuel.DETIK
        ulangHitung()
    }

    private fun ulangHitung() { hitung = 3; jam = 0f; fase = FaseDuel.HITUNG; detak() }

    private fun detak() {
        PolaPapan.hitungMundur(hitung)?.let {
            atas.efek.tampilkan(it, 0xFFFFD23F.toInt(), 0.46f)
            bawah.efek.tampilkan(it, 0xFFFFD23F.toInt(), 0.46f)
        }
        alat.suara.main(if (hitung == 0) Efek.MULAI else Efek.HITUNG)
    }

    fun jeda() { if (fase == FaseDuel.MAIN || fase == FaseDuel.HITUNG) { fase = FaseDuel.JEDA; alat.suara.redam(true) } }
    fun lanjutkan() { alat.suara.redam(false); ulangHitung() }

    fun maju(dtMs: Float) {
        val dt = min(dtMs, 100f)
        if (fase == FaseDuel.HITUNG) {
            jam += dt / 1000f
            if (jam > if (hitung == 0) 0.3f else 0.48f) {
                jam = 0f
                if (hitung == 0) { atas.mulai(); bawah.mulai(); fase = FaseDuel.MAIN } else { hitung--; detak() }
            }
        }
        val main = fase == FaseDuel.MAIN
        atas.maju(dt, main)
        bawah.maju(dt, main)
        if (main) {
            sisa = ceil((SisiDuel.DETIK * 1000 - atas.state.elapsedMs).coerceAtLeast(0.0) / 1000).toInt()
            if (atas.state.status == GameStatus.FINISHED || bawah.state.status == GameStatus.FINISHED) tamat()
        }
        frame.longValue++
    }

    private fun tamat() {
        pemenang = bawah.skor.compareTo(atas.skor)
        if (pemenang < 0) menangAtas++ else if (pemenang > 0) menangBawah++
        if (pemenang <= 0) atas.efek.pesta()
        if (pemenang >= 0) bawah.efek.pesta()
        fase = FaseDuel.HASIL
        alat.suara.irama(0, 0.0)
        alat.suara.main(Efek.REKOR)
        val (a, b) = atas.state to bawah.state
        val ronde = Ronde(
            // Dua orang di satu HP: combo, pixel, dan akurasinya tidak dicatat
            // karena bukan milik satu orang.
            mode = Mode.DUEL, skor = maxOf(atas.skor, bawah.skor),
            durasiMs = maxOf(a.elapsedMs, b.elapsedMs).toLong(), hari = hariIni(),
        )
        alat.gudang.ubah { Pencatat.catat(it, ronde).first }
    }
}

@Composable
fun LayarDuel(onKeluar: () -> Unit, sesiAwal: SesiDuel? = null) {
    val alat = LocalAlat.current
    val sesi = sesiAwal ?: remember { SesiDuel(alat) }
    PutarFrame(sesi::maju)
    LayarPenuh()
    LayarTetapNyala(sesi.fase == FaseDuel.MAIN || sesi.fase == FaseDuel.HITUNG)
    LaunchedEffect(Unit) { alat.suara.suasana(Suasana.MAIN); alat.suara.irama(5, 0.0) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { sesi.jeda() }
    fun keluar() { alat.suara.redam(false); onKeluar() }
    BackHandler { if (sesi.fase == FaseDuel.MAIN || sesi.fase == FaseDuel.HITUNG) sesi.jeda() else keluar() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 10.dp, vertical = 4.dp)) {
            Separuh(sesi.atas, sesi, -1, Modifier.weight(1f).rotate(180f))
            TarikTambang(sesi)
            Separuh(sesi.bawah, sesi, 1, Modifier.weight(1f))
        }
        Lapisan(sesi.fase == FaseDuel.SIAP) {
            KartuDuel(Wajah.SENYUM, stringResource(R.string.mode_duel), stringResource(R.string.duel_aturan, SisiDuel.TARGET, SisiDuel.DETIK)) {
                Tombol(stringResource(R.string.mulai), { sesi.mulai() }, Modifier.fillMaxWidth(), ikon = Ikon.MAIN, besar = true)
                TombolLembut(stringResource(R.string.beranda), ::keluar, Modifier.fillMaxWidth())
            }
        }
        Lapisan(sesi.fase == FaseDuel.JEDA) {
            KartuDuel(Wajah.KEDIP, stringResource(R.string.dijeda), null) {
                Tombol(stringResource(R.string.lanjut), sesi::lanjutkan, Modifier.fillMaxWidth(), ikon = Ikon.MAIN, besar = true)
                TombolLembut(stringResource(R.string.beranda), ::keluar, Modifier.fillMaxWidth())
            }
        }
        Lapisan(sesi.fase == FaseDuel.HASIL) {
            KartuDuel(Wajah.GIRANG, "${sesi.menangAtas} : ${sesi.menangBawah}", stringResource(if (sesi.pemenang == 0) R.string.duel_seri else if (sesi.pemenang < 0) R.string.duel_atas else R.string.duel_bawah)) {
                Tombol(stringResource(R.string.tanding_ulang), { sesi.mulai() }, Modifier.fillMaxWidth(), ikon = Ikon.ULANG, besar = true)
                TombolLembut(stringResource(R.string.beranda), ::keluar, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun KartuDuel(wajah: Wajah, nama: String, ket: String?, tombol: @Composable () -> Unit) {
    Kartu(Modifier.fillMaxWidth(), PaddingValues(22.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Piko(wajah, 78.dp)
            Teks(nama, judul(30.sp), rata = TextAlign.Center)
            if (ket != null) Teks(ket, badan(16.sp), warna = LocalTema.current.teksRedup, rata = TextAlign.Center)
            tombol()
        }
    }
}

@Composable
private fun Separuh(sisi: SisiDuel, sesi: SesiDuel, pihak: Int, modifier: Modifier) {
    val alat = LocalAlat.current
    val t = LocalTema.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(86.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Teks("${sisi.skor}", judul(32.sp, FontWeight.Bold))
            Box(Modifier.height(6.dp))
            for (w in sisi.target) UbinContoh(w, 58.dp)
            Teks(sisi.target.map { stringResource(namaWarna(it)) }.joinToString("\n"), judul(16.sp), rata = TextAlign.Center)
            if (pihak == 1 && (sesi.fase == FaseDuel.MAIN || sesi.fase == FaseDuel.HITUNG)) {
                Box(Modifier.height(10.dp))
                TombolIkon(Ikon.JEDA, stringResource(R.string.jeda), sesi::jeda, ukuran = 44.dp)
            }
        }
        Box(Modifier.weight(1f).padding(4.dp), contentAlignment = Alignment.Center) {
            Papan(
                sisi, sisi.efek, sisi.ubin, sesi.frame, alat.gudang.setelan.simbol,
                if (sisi.combo >= 5) Color(0xFFFFD23F) else t.kedua,
                stringResource(R.string.papan_keterangan), onSentuh = sisi::sentuh,
            )
        }
    }
}

/** Tali tarik-tambang di tengah: batasnya bergeser ke arah yang tertinggal. */
@Composable
private fun TarikTambang(sesi: SesiDuel) {
    val t = LocalTema.current
    val a = sesi.atas.skor
    val b = sesi.bawah.skor
    val bagian by androidx.compose.animation.core.animateFloatAsState(0.5f + ((b - a) / 700f).coerceIn(-0.46f, 0.46f), label = "tambang")
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.weight(1f).height(18.dp)) {
            val n = 26
            val celah = 2.dp.toPx()
            val w = (size.width - celah * (n - 1)) / n
            for (i in 0 until n) {
                val biru = (i + 0.5f) / n < bagian
                drawRoundRect(if (biru) Color(0xFF4D9BE6) else Color(0xFFE43B44), Offset(i * (w + celah), 0f), Size(w, size.height), CornerRadius(w * 0.28f))
            }
        }
        Teks("${sesi.sisa}", judul(23.sp, FontWeight.Bold), Modifier.width(50.dp), warna = if (sesi.sisa <= 10 && sesi.fase == FaseDuel.MAIN) Color(0xFFFF6B75) else t.teks, rata = TextAlign.End)
    }
}
