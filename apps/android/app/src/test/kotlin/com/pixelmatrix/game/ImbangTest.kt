package com.pixelmatrix.game

import com.pixelmatrix.engine.GameConfig
import com.pixelmatrix.engine.GameEvent
import com.pixelmatrix.engine.GameStatus
import com.pixelmatrix.engine.PixelKind
import com.pixelmatrix.engine.applyClick
import com.pixelmatrix.engine.createGameState
import com.pixelmatrix.engine.startGame
import com.pixelmatrix.engine.startingAtLevel
import com.pixelmatrix.engine.step
import com.pixelmatrix.game.data.Mode
import com.pixelmatrix.game.solo.AturanMode
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Mengadu pemain simulasi dengan tiap mode supaya target misi dan duel masuk akal. */
class ImbangTest {
    private class Hasil(val skor: Int, val level: Int, val klaim: Int, val detik: Double)

    /** [reaksi] ms dari pixel muncul sampai terlihat, [jeda] ms antar ketukan. */
    private fun main(config: GameConfig, level: Int, seed: Int, reaksi: Int, jeda: Int, salah: Double, batas: Double = 600_000.0): Hasil {
        val acak = Random(seed * 31 + reaksi)
        var s = startGame(createGameState(seed, config).startingAtLevel(level))
        var berikut = 0.0
        var klaim = 0
        while (s.status == GameStatus.RUNNING && s.elapsedMs < batas) {
            s = step(s, 16.0).state
            if (s.elapsedMs < berikut) continue
            val terlihat = s.board.pixels.filter { s.elapsedMs - it.spawnedAtMs > reaksi }
            val benar = terlihat.filter { it.kind != PixelKind.BOMB && (it.kind != PixelKind.NORMAL || it.color in s.board.targetColors) }
            // Salahnya diundi per KETUKAN, bukan per frame.
            if (benar.isEmpty()) continue
            val sasaran = if (acak.nextDouble() < salah) terlihat.random(acak) else benar.minBy { it.spawnedAtMs }
            val r = applyClick(s, sasaran.id)
            s = r.state
            if (r.events.any { it is GameEvent.PixelClaimed }) klaim++
            berikut = s.elapsedMs + jeda * (0.8 + acak.nextDouble() * 0.4)
        }
        return Hasil(s.score.score, s.board.level, klaim, s.elapsedMs / 1000)
    }

    private fun median(n: Int = 15, f: (Int) -> Hasil): Hasil = (1..n).map(f).sortedBy { it.skor }[n / 2]

    @Test
    fun `skor wajar per mode`() {
        val pemain = listOf(Triple("pemula", 750 to 700, 0.10), Triple("lancar", 480 to 420, 0.045), Triple("jago", 330 to 300, 0.015))
        val skor = HashMap<String, Int>()
        for ((nama, tempo, salah) in pemain) {
            for (mode in listOf(Mode.KLASIK, Mode.HARIAN, Mode.KILAT)) {
                val a = AturanMode.untuk(mode)
                val h = median { main(a.config, a.levelAwal, it, tempo.first, tempo.second, salah) }
                skor["$nama/$mode"] = h.skor
                println("IMBANG $nama $mode skor=${h.skor} level=${h.level} klaim=${h.klaim} detik=${"%.0f".format(h.detik)}")
            }
            val duel = GameConfig(gridSize = 6, spawnCrowdFactor = 1.8, startingLives = null, timeLimitMs = 60_000.0, targetScore = 100_000)
            val h = median { main(duel, 4, it, tempo.first, tempo.second, salah) }
            println("IMBANG $nama DUEL skor=${h.skor} klaim=${h.klaim}")
            skor["$nama/DUEL"] = h.skor
        }
        // Yang lebih cepat dan teliti harus selalu dibayar lebih.
        for (m in listOf("KLASIK", "HARIAN", "KILAT", "DUEL")) {
            assertTrue(m, skor.getValue("pemula/$m") < skor.getValue("lancar/$m") && skor.getValue("lancar/$m") < skor.getValue("jago/$m"))
        }
    }
}
