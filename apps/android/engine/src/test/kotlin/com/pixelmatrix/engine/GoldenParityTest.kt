package com.pixelmatrix.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Memutar ulang ronde yang direkam dari engine TypeScript, lalu membandingkan
 * tiap event dan tiap keadaan. Ini yang membuat dua salinan aturan main tidak
 * bisa diam-diam berpisah. Rekamannya dibuat `scripts/rekam-emas.mts`.
 */
class GoldenParityTest {
    private fun num(v: Double): String = if (v == Math.floor(v)) v.toLong().toString() else v.toString()
    private fun num(v: Int?): String = v?.toString() ?: "-"
    private fun List<PixelColor>.ids() = joinToString("+") { it.id }

    private val reasons = mapOf(
        RejectReason.WRONG_COLOR to "wrongColor",
        RejectReason.TOO_LATE to "tooLate",
        RejectReason.NOT_FOUND to "notFound",
        RejectReason.NOT_RUNNING to "notRunning",
    )
    private val statuses = mapOf(
        GameStatus.IDLE to "idle",
        GameStatus.RUNNING to "running",
        GameStatus.PAUSED to "paused",
        GameStatus.GAME_OVER to "gameOver",
        GameStatus.FINISHED to "finished",
    )

    private fun write(e: GameEvent): String = when (e) {
        is GameEvent.PixelSpawned -> with(e.pixel) {
            "S $id ${cell.row},${cell.col} ${color.id} ${kind.id} ${num(spawnedAtMs)} ${num(lifetimeMs)}"
        }
        is GameEvent.PixelExpired -> "X ${e.pixelId} ${e.wasTarget}"
        is GameEvent.TargetChanged -> "T ${e.colors.ids()} < ${e.previous.ids()}"
        is GameEvent.PixelClaimed -> "C ${e.pixelId} ${e.points} ${e.combo} ${e.score} ${e.kind.id} ${e.color.id}"
        is GameEvent.ClickRejected -> "R ${e.pixelId} ${reasons[e.reason]} ${e.penalty} ${num(e.livesLeft)}"
        is GameEvent.BombHit -> "B ${e.pixelId} ${num(e.livesLeft)} ${e.scorePenalty}"
        is GameEvent.LifeGained -> "L ${e.pixelId} ${e.lives}"
        GameEvent.BoardShuffled -> "H"
        is GameEvent.LevelUp -> "U ${e.level}"
        is GameEvent.CheckpointReached -> "K ${e.level} ${e.score}"
        is GameEvent.ComboBroken -> "P ${e.previousCombo}"
        is GameEvent.GameOver -> "G ${e.score}"
        is GameEvent.TargetScoreReached -> "W ${e.score}"
    }

    private fun digest(s: GameState): String = listOf(
        statuses[s.status],
        num(s.elapsedMs),
        s.score.score,
        s.score.combo,
        s.score.bestCombo,
        s.score.correctClicks,
        s.score.wrongClicks,
        num(s.score.lives),
        s.board.level,
        s.board.rngState,
        num(s.board.targetChangesAtMs),
        num(s.board.nextSpawnAtMs),
        s.board.pixels.joinToString(" ") { "${it.id}@${it.cell.row},${it.cell.col}" },
        stroopInkFor(s.board.targetColors, s.board.targetChangesAtMs + s.board.chaosSeed).ids(),
    ).joinToString("|")

    @Test
    fun `engine Kotlin menghasilkan ronde yang sama persis dengan engine TypeScript`() {
        val text = javaClass.getResource("/ronde-emas.json")!!.readText()
        val rounds = Json.parseToJsonElement(text).jsonArray
        assertTrue(rounds.size >= 15)
        rounds.forEach { replay(it.jsonObject) }
    }

    private fun JsonObject.intOrNull(key: String): Int? =
        getValue(key).let { if (it is JsonNull) null else it.jsonPrimitive.int }

    private fun replay(round: JsonObject) {
        val name = round.getValue("nama").jsonPrimitive.content
        val config = GameConfig(
            gridSize = round.intOrNull("grid")!!,
            startingLives = round.intOrNull("nyawa"),
            timeLimitMs = round.intOrNull("batasMs")?.toDouble(),
            targetScore = round.intOrNull("target"),
        )
        val startLevel = round.intOrNull("levelAwal")!!
        var state = startGame(createGameState(round.intOrNull("seed")!!, config).startingAtLevel(startLevel))
        val input = round.getValue("masukan").jsonArray.map { it.jsonPrimitive }
        val expected = round.getValue("keluaran").jsonArray.map { it.jsonPrimitive.content }

        var i = 0
        var step = 0
        var row = 0
        while (i < input.size) {
            val lines = ArrayList<String>()
            step(state, input[i++].double).let { state = it.state; it.events.mapTo(lines, ::write) }
            while (i < input.size && input[i].isString) {
                when (val action = input[i++].content) {
                    "!lanjut" -> state = continueFromCheckpoint(state)
                    "!ulang" -> state = startGame(state).startingAtLevel(startLevel)
                    else -> applyClick(state, action).let { state = it.state; it.events.mapTo(lines, ::write) }
                }
            }
            if (lines.isNotEmpty() || step % 50 == 0) {
                assertEquals("$name langkah $step", expected[row], "$step: ${lines.joinToString("; ")} # ${digest(state)}")
                row++
            }
            step++
        }
        assertEquals("$name: jumlah baris", expected.size, row)
    }
}
