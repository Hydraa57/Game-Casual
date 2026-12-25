package com.pixelmatrix.engine

/** Warna pixel. `id` adalah ejaan yang dipakai server; jangan diterjemahkan. */
enum class PixelColor(val id: String, val rgb: Int) {
    RED("red", 0xE43B44),
    BLUE("blue", 0x4D9BE6),
    GREEN("green", 0x63C74D),
    YELLOW("yellow", 0xFEE761),
    PURPLE("purple", 0xB55088),
    ORANGE("orange", 0xF77622);

    companion object {
        val ALL: List<PixelColor> = entries.toList()
        private val byId = entries.associateBy { it.id }
        fun of(id: String): PixelColor? = byId[id]
    }
}

enum class PixelKind(val id: String) {
    NORMAL("normal"), BOMB("bomb"), GOLD("gold"), LIFE("life");

    companion object {
        private val byId = entries.associateBy { it.id }
        fun of(id: String): PixelKind = byId[id] ?: NORMAL
    }
}

enum class ChaosModifier(val id: String) {
    RUSH("rush"), BLACKOUT("blackout"), BOMB_RAIN("bombRain"), SHUFFLE("shuffle");

    companion object {
        private val byId = entries.associateBy { it.id }
        fun of(id: String?): ChaosModifier? = byId[id]
    }
}

enum class GameMode { SOLO, MULTIPLAYER }

enum class GameStatus { IDLE, RUNNING, PAUSED, GAME_OVER, FINISHED }

data class Cell(val row: Int, val col: Int)

data class Pixel(
    val id: String,
    val cell: Cell,
    val color: PixelColor,
    val kind: PixelKind,
    /** Relatif terhadap awal ronde (`elapsedMs`), bukan jam dinding. */
    val spawnedAtMs: Double,
    val lifetimeMs: Double,
)

enum class RejectReason { WRONG_COLOR, TOO_LATE, NOT_FOUND, NOT_RUNNING }

sealed interface GameEvent {
    data class PixelSpawned(val pixel: Pixel) : GameEvent
    data class PixelExpired(val pixelId: String, val wasTarget: Boolean) : GameEvent
    data class TargetChanged(val colors: List<PixelColor>, val previous: List<PixelColor>) : GameEvent
    data class PixelClaimed(
        val pixelId: String,
        val cell: Cell,
        val points: Int,
        val combo: Int,
        val multiplier: Double,
        val score: Int,
        val kind: PixelKind,
        val color: PixelColor,
    ) : GameEvent

    data class ClickRejected(
        val pixelId: String,
        val reason: RejectReason,
        val penalty: Int,
        val livesLeft: Int?,
    ) : GameEvent

    data class BombHit(val pixelId: String, val livesLeft: Int?, val scorePenalty: Int) : GameEvent
    data class LifeGained(val pixelId: String, val lives: Int) : GameEvent
    data object BoardShuffled : GameEvent
    data class LevelUp(val level: Int) : GameEvent
    data class CheckpointReached(val level: Int, val score: Int) : GameEvent
    data class ComboBroken(val previousCombo: Int) : GameEvent
    data class GameOver(val score: Int) : GameEvent
    data class TargetScoreReached(val score: Int) : GameEvent

    /** Papan dikosongkan dan judul babak bonus tampil. */
    data class BonusReady(val kind: BonusKind, val count: Int) : GameEvent
    data class BonusStarted(val kind: BonusKind) : GameEvent
    data class BonusHit(
        val pixelId: String,
        val cell: Cell,
        val points: Int,
        val hits: Int,
        val kind: PixelKind,
        val color: PixelColor,
    ) : GameEvent
    data class BonusMissed(val pixelId: String, val cell: Cell) : GameEvent
    /** [points] sudah termasuk [extra], tambahan karena sempurna. */
    data class BonusEnded(val kind: BonusKind, val points: Int, val extra: Int, val perfect: Boolean) : GameEvent
    data object BonusClosed : GameEvent
}
