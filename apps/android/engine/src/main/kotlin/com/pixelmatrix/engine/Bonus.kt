package com.pixelmatrix.engine

import kotlin.math.ceil

/**
 * Babak bonus: selingan pendek di papan yang sama, tiap beberapa level.
 * Salinan `packages/shared/src/engine/bonus.ts`, dijaga `GoldenParityTest`.
 */
enum class BonusKind(val id: String) {
    /** Papan dihujani pixel emas, ketuk sebanyak-banyaknya. */
    GOLD_RAIN("goldRain"),
    /** Papan langsung penuh, habiskan satu warna sebelum waktunya habis. */
    SWEEP("sweep"),
    /** Sembilan petak besar, beberapa menyala bergiliran; ulangi urutannya. */
    MEMORY("memory"),
}

enum class BonusPhase { READY, SHOW, PLAY, RESULT }

data class BonusState(
    val kind: BonusKind,
    /** Babak keberapa di ronde ini, mulai dari 1. */
    val count: Int,
    val startsAtMs: Double,
    /** Ketukan mulai dihitung. Hanya beda dari [startsAtMs] di [BonusKind.MEMORY]. */
    val opensAtMs: Double,
    /** Batas waktu; salah ketuk di [BonusKind.SWEEP] memajukannya. */
    val endsAtMs: Double,
    val started: Boolean = false,
    val finishedAtMs: Double? = null,
    val perfect: Boolean = false,
    val points: Int = 0,
    val hits: Int = 0,
    /** Berapa ketukan benar untuk sempurna; 0 kalau tidak ada batasnya. */
    val goal: Int,
    val color: PixelColor,
    /** [BonusKind.MEMORY]: id petak menurut urutan nyalanya. */
    val sequence: List<String> = emptyList(),
    val targetRestMs: Double,
    val shuffleRestMs: Double,
) {
    fun phase(elapsedMs: Double): BonusPhase = when {
        finishedAtMs != null -> BonusPhase.RESULT
        !started -> BonusPhase.READY
        elapsedMs < opensAtMs -> BonusPhase.SHOW
        else -> BonusPhase.PLAY
    }

    /** Petak yang sedang menyala selama urutannya ditunjukkan. */
    fun litPad(elapsedMs: Double): String? {
        if (kind != BonusKind.MEMORY || phase(elapsedMs) != BonusPhase.SHOW) return null
        val since = elapsedMs - startsAtMs - Bonus.MEMORY_LEAD_MS
        if (since < 0 || since % Bonus.MEMORY_STEP_MS >= Bonus.MEMORY_LIT_MS) return null
        return sequence.getOrNull((since / Bonus.MEMORY_STEP_MS).toInt())
    }
}

object Bonus {
    const val READY_MS = 2200.0
    const val RESULT_MS = 1500.0
    private const val STAY_MS = 60_000.0

    const val RAIN_DURATION_MS = 8000.0
    private const val RAIN_FIRST = 12
    private const val RAIN_INTERVAL_MS = 170.0
    private const val RAIN_LIFETIME_MS = 1700.0
    private const val RAIN_MAX_ALIVE = 18
    private const val RAIN_POINTS = 10

    const val SWEEP_DURATION_MS = 10_000.0
    private const val SWEEP_TARGETS = 12
    private const val SWEEP_OTHERS = 20
    private const val SWEEP_POINTS = 14
    private const val SWEEP_MISS_COST_MS = 1000.0
    private const val SWEEP_SECOND_POINTS = 20

    private const val MEMORY_PADS = 9
    const val MEMORY_STEP_MS = 560.0
    const val MEMORY_LIT_MS = 420.0
    internal const val MEMORY_LEAD_MS = 400.0
    private const val MEMORY_POINTS = 25
    private const val MEMORY_PERFECT_POINTS = 100

    private fun memoryLength(count: Int) = minOf(7, 3 + (count + 1) / 2)
    private fun worth(points: Int, level: Int) = jsRound(points * levelBonusMultiplier(level)).toInt()

    private fun limitMs(kind: BonusKind, length: Int): Double = when (kind) {
        BonusKind.GOLD_RAIN -> RAIN_DURATION_MS
        BonusKind.SWEEP -> SWEEP_DURATION_MS
        BonusKind.MEMORY -> 2000.0 + length * 1000
    }

    /** Sisa waktu babak ini, 0..1, untuk bilahnya. */
    fun remaining(bonus: BonusState, elapsedMs: Double): Double =
        ((bonus.endsAtMs - maxOf(elapsedMs, bonus.opensAtMs)) / limitMs(bonus.kind, bonus.goal)).coerceIn(0.0, 1.0)

    internal fun opens(state: GameState, level: Int): Boolean {
        val every = state.config.pace.bonusEveryLevels ?: return false
        return state.config.mode == GameMode.SOLO && state.config.timeLimitMs == null &&
            state.status == GameStatus.RUNNING && level % every == 0
    }

    /** Kosongkan papan dan mulai babaknya. Isinya baru turun di [step]. */
    fun open(state: GameState): Result {
        val board = state.board
        val now = state.elapsedMs
        val count = board.bonusesPlayed + 1
        val rng = Rng(board.rngState)
        val last = board.lastBonus
        val kind = if (last == null) BonusKind.GOLD_RAIN else rng.pick(BonusKind.entries.filter { it != last })
        val color = rng.pick(activeColors(board.level))
        val startsAt = now + READY_MS
        val length = memoryLength(count)
        val opensAt = if (kind == BonusKind.MEMORY) startsAt + MEMORY_LEAD_MS + length * MEMORY_STEP_MS else startsAt
        val bonus = BonusState(
            kind = kind,
            count = count,
            startsAtMs = startsAt,
            opensAtMs = opensAt,
            endsAtMs = opensAt + limitMs(kind, length),
            goal = when (kind) {
                BonusKind.GOLD_RAIN -> 0
                BonusKind.SWEEP -> SWEEP_TARGETS
                BonusKind.MEMORY -> length
            },
            color = color,
            targetRestMs = maxOf(0.0, board.targetChangesAtMs - now),
            shuffleRestMs = maxOf(0.0, board.nextShuffleAtMs - now),
        )
        return Result(
            state.copy(
                board = board.copy(pixels = emptyList(), rngState = rng.state, bonusesPlayed = count, lastBonus = kind),
                bonus = bonus,
            ),
            listOf(GameEvent.BonusReady(kind, count)),
        )
    }

    internal fun step(state: GameState, bonus: BonusState, elapsedMs: Double): Result {
        val grid = state.config.gridSize
        val finished = bonus.finishedAtMs
        if (finished != null) {
            if (elapsedMs < finished + RESULT_MS) return Result(state.copy(elapsedMs = elapsedMs), emptyList())
            val board = state.board.copy(
                nextSpawnAtMs = elapsedMs,
                targetChangesAtMs = elapsedMs + bonus.targetRestMs,
                nextShuffleAtMs = elapsedMs + bonus.shuffleRestMs,
            )
            return Result(state.copy(elapsedMs = elapsedMs, board = board, bonus = null), listOf(GameEvent.BonusClosed))
        }

        val events = ArrayList<GameEvent>(4)
        var board = state.board
        var current = bonus
        if (!current.started) {
            if (elapsedMs < current.startsAtMs) return Result(state.copy(elapsedMs = elapsedMs), emptyList())
            val (filled, begun) = fill(board, current, grid, elapsedMs)
            board = filled
            current = begun
            events += GameEvent.BonusStarted(current.kind)
            board.pixels.mapTo(events) { GameEvent.PixelSpawned(it) }
        }

        if (current.kind == BonusKind.GOLD_RAIN) {
            if (board.pixels.any { it.spawnedAtMs + it.lifetimeMs <= elapsedMs }) {
                val (alive, gone) = board.pixels.partition { it.spawnedAtMs + it.lifetimeMs > elapsedMs }
                gone.mapTo(events) { GameEvent.PixelExpired(it.id, false) }
                board = board.copy(pixels = alive)
            }
            while (board.nextSpawnAtMs <= elapsedMs) {
                val at = board.nextSpawnAtMs
                if (board.pixels.size < RAIN_MAX_ALIVE) {
                    board = place(board, grid, PixelColor.YELLOW, PixelKind.GOLD, at, RAIN_LIFETIME_MS)
                    events += GameEvent.PixelSpawned(board.pixels.last())
                }
                board = board.copy(nextSpawnAtMs = at + RAIN_INTERVAL_MS)
            }
        }

        val next = state.copy(elapsedMs = elapsedMs, board = board, bonus = current)
        if (elapsedMs < current.endsAtMs) return Result(next, events)
        val done = finish(next, current, perfect = false, extra = 0)
        return Result(done.state, events + done.events)
    }

    internal fun click(state: GameState, bonus: BonusState, pixel: Pixel): Result {
        // Petak yang masih menunjukkan urutannya belum bisa diketuk, dan itu bukan kesalahan.
        if (bonus.phase(state.elapsedMs) != BonusPhase.PLAY) return Result(state, emptyList())
        val right = when (bonus.kind) {
            BonusKind.GOLD_RAIN -> true
            BonusKind.SWEEP -> pixel.color == bonus.color
            BonusKind.MEMORY -> pixel.id == bonus.sequence.getOrNull(bonus.hits)
        }
        if (!right) {
            val missed = GameEvent.BonusMissed(pixel.id, pixel.cell)
            if (bonus.kind == BonusKind.MEMORY) {
                val done = finish(state, bonus, perfect = false, extra = 0)
                return Result(done.state, listOf(missed) + done.events)
            }
            return Result(state.copy(bonus = bonus.copy(endsAtMs = bonus.endsAtMs - SWEEP_MISS_COST_MS)), listOf(missed))
        }

        val level = state.board.level
        val points = worth(
            when (bonus.kind) {
                BonusKind.GOLD_RAIN -> RAIN_POINTS
                BonusKind.SWEEP -> SWEEP_POINTS
                BonusKind.MEMORY -> MEMORY_POINTS
            },
            level,
        )
        val hits = bonus.hits + 1
        val scored = bonus.copy(hits = hits, points = bonus.points + points)
        val next = state.copy(
            bonus = scored,
            score = state.score.copy(score = state.score.score + points),
            // Petak ingat pola tetap di tempatnya: satu petak bisa muncul dua kali dalam urutannya.
            board = if (bonus.kind == BonusKind.MEMORY) state.board
            else state.board.copy(pixels = state.board.pixels.filter { it.id != pixel.id }),
        )
        val hit = GameEvent.BonusHit(pixel.id, pixel.cell, points, hits, pixel.kind, pixel.color)
        if (bonus.goal == 0 || hits < bonus.goal) return Result(next, listOf(hit))

        val secondsLeft = ceil((bonus.endsAtMs - state.elapsedMs) / 1000).toInt()
        val extra = worth(if (bonus.kind == BonusKind.SWEEP) secondsLeft * SWEEP_SECOND_POINTS else MEMORY_PERFECT_POINTS, level)
        val done = finish(next, scored, perfect = true, extra = extra)
        return Result(done.state, listOf(hit) + done.events)
    }

    private fun finish(state: GameState, bonus: BonusState, perfect: Boolean, extra: Int): Result {
        val points = bonus.points + extra
        return Result(
            state.copy(
                board = state.board.copy(pixels = emptyList()),
                score = state.score.copy(score = state.score.score + extra),
                bonus = bonus.copy(points = points, perfect = perfect, finishedAtMs = state.elapsedMs),
            ),
            listOf(GameEvent.BonusEnded(bonus.kind, points, extra, perfect)),
        )
    }

    private fun fill(from: BoardState, bonus: BonusState, grid: Int, now: Double): Pair<BoardState, BonusState> {
        var board = from
        when (bonus.kind) {
            BonusKind.GOLD_RAIN -> {
                repeat(RAIN_FIRST) { board = place(board, grid, PixelColor.YELLOW, PixelKind.GOLD, now, RAIN_LIFETIME_MS + it * 120) }
                return board.copy(nextSpawnAtMs = now + RAIN_INTERVAL_MS) to bonus.copy(started = true)
            }
            BonusKind.SWEEP -> {
                val others = activeColors(maxOf(board.level, Rules.COLOR_UNLOCK_LEVELS[0])).filter { it != bonus.color }
                repeat(SWEEP_TARGETS) { board = place(board, grid, bonus.color, PixelKind.NORMAL, now, STAY_MS) }
                repeat(SWEEP_OTHERS) { board = place(board, grid, others[it % others.size], PixelKind.NORMAL, now, STAY_MS) }
                return board to bonus.copy(started = true)
            }
            BonusKind.MEMORY -> {
                val first = board.nextPixelSeq
                val pads = List(MEMORY_PADS) { Pixel("p${first + it}", Cell(it / 3 * 3, it % 3 * 3), bonus.color, PixelKind.NORMAL, now, STAY_MS) }
                val sequence = ArrayList<String>(bonus.goal)
                val rng = Rng(board.rngState)
                while (sequence.size < bonus.goal) sequence += rng.pick(pads.filter { it.id != sequence.lastOrNull() }).id
                return board.copy(pixels = pads, nextPixelSeq = first + MEMORY_PADS, rngState = rng.state) to
                    bonus.copy(started = true, sequence = sequence)
            }
        }
    }

    private fun place(board: BoardState, grid: Int, color: PixelColor, kind: PixelKind, at: Double, lifetime: Double): BoardState {
        val occupied = BooleanArray(grid * grid)
        for (p in board.pixels) occupied[p.cell.row * grid + p.cell.col] = true
        val rng = Rng(board.rngState)
        val cell = rng.pick(occupied.indices.filter { !occupied[it] })
        val pixel = Pixel("p${board.nextPixelSeq}", Cell(cell / grid, cell % grid), color, kind, at, lifetime)
        return board.copy(pixels = board.pixels + pixel, rngState = rng.state, nextPixelSeq = board.nextPixelSeq + 1)
    }
}
