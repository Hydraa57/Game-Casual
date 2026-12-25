package com.pixelmatrix.engine

data class GameConfig(
    val mode: GameMode = GameMode.SOLO,
    val gridSize: Int = Rules.GRID_SIZE,
    val spawnCrowdFactor: Double = 1.0,
    /** `null` = tanpa sistem nyawa. */
    val startingLives: Int? = Rules.SOLO_STARTING_LIVES,
    /** `null` = tanpa batas waktu. */
    val timeLimitMs: Double? = null,
    val targetScore: Int? = null,
    /** Mode bertarung waktu tidak menawarkan lanjut dari checkpoint. */
    val continues: Int = Rules.MAX_CONTINUES,
    val pace: Pace = Pace.SATU,
)

data class ScoreState(
    val score: Int = 0,
    val combo: Int = 0,
    val bestCombo: Int = 0,
    val correctClicks: Int = 0,
    val wrongClicks: Int = 0,
    val lives: Int?,
)

data class BoardState(
    val pixels: List<Pixel>,
    val level: Int,
    val targetColors: List<PixelColor>,
    val targetChangesAtMs: Double,
    val correctClicksSinceTargetChange: Int,
    val nextSpawnAtMs: Double,
    val rngState: Int,
    val nextPixelSeq: Int,
    val chaosSeed: Int,
    val nextShuffleAtMs: Double,
    /** Pixel spesial yang baru terbuka dan akan jadi spawn berikutnya. */
    val debut: PixelKind? = null,
    val bonusesPlayed: Int = 0,
    val lastBonus: BonusKind? = null,
)

data class Checkpoint(val level: Int, val score: Int, val correctClicks: Int)

data class GameState(
    val config: GameConfig,
    val status: GameStatus,
    val elapsedMs: Double,
    val board: BoardState,
    val score: ScoreState,
    val checkpoint: Checkpoint?,
    val continuesLeft: Int,
    /** Babak bonus yang sedang berjalan; `null` saat permainan biasa. */
    val bonus: BonusState? = null,
)

data class Result(val state: GameState, val events: List<GameEvent>)

private val NO_EVENTS = emptyList<GameEvent>()

fun createGameState(seed: Int, config: GameConfig = GameConfig()): GameState {
    val rng = Rng(seed)
    val target = rng.pick(activeColors(1))
    val firstChange = jsRound(rng.inRange(Rules.TARGET_MIN_DURATION_MS, Rules.TARGET_MAX_DURATION_MS))
    return GameState(
        config = config,
        status = GameStatus.IDLE,
        elapsedMs = 0.0,
        board = BoardState(
            pixels = emptyList(),
            level = 1,
            targetColors = listOf(target),
            targetChangesAtMs = firstChange,
            correctClicksSinceTargetChange = 0,
            nextSpawnAtMs = 0.0,
            rngState = rng.state,
            nextPixelSeq = 1,
            chaosSeed = seed,
            nextShuffleAtMs = Rules.CHAOS_SHUFFLE_INTERVAL_MS,
        ),
        score = ScoreState(lives = config.startingLives),
        checkpoint = null,
        continuesLeft = if (config.mode == GameMode.SOLO) config.continues else 0,
    )
}

/**
 * Mulai dari level tertentu, seolah pemain sudah mengumpulkan klik untuk sampai
 * di sana, supaya `levelFor()` dan `board.level` tetap sepakat.
 */
fun GameState.startingAtLevel(level: Int): GameState =
    if (level <= 1) this
    else copy(
        board = board.copy(level = level),
        score = score.copy(correctClicks = config.pace.clicksToReach(level)),
    )

fun startGame(state: GameState): GameState = when (state.status) {
    GameStatus.RUNNING -> state
    GameStatus.IDLE -> state.copy(status = GameStatus.RUNNING)
    else -> createGameState(state.board.rngState, state.config).copy(status = GameStatus.RUNNING)
}

fun pauseGame(state: GameState): GameState =
    if (state.status == GameStatus.RUNNING) state.copy(status = GameStatus.PAUSED) else state

fun resumeGame(state: GameState): GameState =
    if (state.status == GameStatus.PAUSED) state.copy(status = GameStatus.RUNNING) else state

fun canContinue(state: GameState): Boolean =
    state.status == GameStatus.GAME_OVER &&
        state.checkpoint != null &&
        state.continuesLeft > 0 &&
        state.config.mode == GameMode.SOLO

fun continueFromCheckpoint(state: GameState): GameState {
    val checkpoint = state.checkpoint
    if (!canContinue(state) || checkpoint == null) return state
    val fresh = createGameState(state.board.rngState, state.config)
    return fresh.copy(
        status = GameStatus.RUNNING,
        elapsedMs = state.elapsedMs,
        // chaosSeed dipertahankan: modifier per level tidak boleh berubah di
        // tengah ronde hanya karena pemain memakai "lanjut".
        board = fresh.board.copy(
            level = checkpoint.level,
            chaosSeed = state.board.chaosSeed,
            bonusesPlayed = state.board.bonusesPlayed,
            lastBonus = state.board.lastBonus,
        ),
        score = fresh.score.copy(
            score = checkpoint.score,
            correctClicks = checkpoint.correctClicks,
            bestCombo = state.score.bestCombo,
            wrongClicks = state.score.wrongClicks,
            lives = state.config.startingLives,
        ),
        checkpoint = checkpoint,
        continuesLeft = state.continuesLeft - 1,
    )
}

private fun checkpointFor(state: GameState, level: Int): Checkpoint? {
    if (state.config.mode != GameMode.SOLO) return null
    if (level < Rules.CHECKPOINT_EVERY_LEVELS || level % Rules.CHECKPOINT_EVERY_LEVELS != 0) return null
    if (state.checkpoint != null && state.checkpoint.level >= level) return null
    return Checkpoint(level, state.score.score, state.score.correctClicks)
}

// =========================================================================
// step
// =========================================================================

fun step(state: GameState, deltaMs: Double): Result {
    if (state.status != GameStatus.RUNNING || deltaMs <= 0) return Result(state, NO_EVENTS)

    val elapsedMs = state.elapsedMs + deltaMs
    // Selama babak bonus, jadwal papan biasa diam di tempatnya.
    if (state.bonus != null) return Bonus.step(state, state.bonus, elapsedMs)

    val events = ArrayList<GameEvent>(4)
    val pace = state.config.pace
    val level = state.board.level
    val chaos = chaosModifierFor(state.board.chaosSeed, level)
    var board = state.board
    var score = state.score

    // 1. Pixel yang habis umurnya. Hanya warna target yang memutus combo.
    var missedTarget = false
    if (board.pixels.any { it.spawnedAtMs + it.lifetimeMs <= elapsedMs }) {
        val survivors = ArrayList<Pixel>(board.pixels.size)
        for (pixel in board.pixels) {
            if (pixel.spawnedAtMs + pixel.lifetimeMs <= elapsedMs) {
                val wasTarget = pixel.kind == PixelKind.NORMAL && pixel.color in board.targetColors
                if (wasTarget) missedTarget = true
                events += GameEvent.PixelExpired(pixel.id, wasTarget)
            } else {
                survivors += pixel
            }
        }
        board = board.copy(pixels = survivors)
    }
    if (missedTarget && score.combo > 0) {
        events += GameEvent.ComboBroken(score.combo)
        score = score.copy(combo = 0)
    }

    // 2. Pergantian warna target: waktu, jumlah klik, atau level yang baru
    //    membuka target kedua.
    if (elapsedMs >= board.targetChangesAtMs ||
        board.correctClicksSinceTargetChange >= Rules.TARGET_CHANGE_AFTER_CORRECT_CLICKS ||
        board.targetColors.size != targetColorCount(level, pace)
    ) {
        val changed = changeTargets(board, level, elapsedMs, pace)
        events += GameEvent.TargetChanged(changed.targetColors, board.targetColors)
        board = changed
    }

    // 3. Spawn sesuai jadwal.
    var spawned = 0
    while (board.nextSpawnAtMs <= elapsedMs && spawned < Rules.MAX_SPAWNS_PER_STEP) {
        val spawnAt = board.nextSpawnAtMs
        val lives = score.lives
        val canDropLife = state.config.mode == GameMode.MULTIPLAYER || (lives != null && lives < Rules.MAX_LIVES)
        val rng = Rng(board.rngState)
        val debut = board.debut?.takeIf { it != PixelKind.LIFE || canDropLife }
        val pixel = spawnPixel(board, level, state.config.gridSize, spawnAt, canDropLife, chaos, rng, pace, debut)
        val factor = if (chaos == ChaosModifier.RUSH) Rules.CHAOS_RUSH_SPAWN_FACTOR else 1.0
        val nextAt = spawnAt + jsRound(spawnIntervalMs(level) * factor / (state.config.spawnCrowdFactor * pace.crowd(level)))
        board = if (pixel == null) {
            board.copy(nextSpawnAtMs = nextAt)
        } else {
            events += GameEvent.PixelSpawned(pixel)
            board.copy(
                pixels = board.pixels + pixel,
                rngState = rng.state,
                nextPixelSeq = board.nextPixelSeq + 1,
                nextSpawnAtMs = nextAt,
                debut = if (debut != null) null else board.debut,
            )
        }
        spawned++
    }

    if (chaos == ChaosModifier.SHUFFLE && elapsedMs >= board.nextShuffleAtMs) {
        board = shuffle(board, state.config.gridSize, elapsedMs)
        events += GameEvent.BoardShuffled
    }

    val timeLimit = state.config.timeLimitMs
    val status = if (timeLimit != null && elapsedMs >= timeLimit) GameStatus.FINISHED else state.status

    return Result(state.copy(status = status, elapsedMs = elapsedMs, board = board, score = score), events)
}

private fun changeTargets(board: BoardState, level: Int, elapsedMs: Double, pace: Pace): BoardState {
    val colors = activeColors(level)
    val wanted = minOf(targetColorCount(level, pace), colors.size)
    var pool = colors.filter { it !in board.targetColors }
    if (pool.size < wanted) pool = colors

    val rng = Rng(board.rngState)
    val picked = ArrayList<PixelColor>(wanted)
    while (picked.size < wanted && pool.isNotEmpty()) {
        val choice = rng.pick(pool)
        picked += choice
        pool = pool.filter { it != choice }
    }
    val duration = jsRound(rng.inRange(Rules.TARGET_MIN_DURATION_MS, Rules.TARGET_MAX_DURATION_MS))
    return board.copy(
        targetColors = picked,
        targetChangesAtMs = elapsedMs + duration,
        correctClicksSinceTargetChange = 0,
        rngState = rng.state,
    )
}

private fun spawnPixel(
    board: BoardState,
    level: Int,
    gridSize: Int,
    spawnAtMs: Double,
    canDropLife: Boolean,
    chaos: ChaosModifier?,
    rng: Rng,
    pace: Pace,
    debut: PixelKind?,
): Pixel? {
    val occupied = BooleanArray(gridSize * gridSize)
    for (p in board.pixels) occupied[p.cell.row * gridSize + p.cell.col] = true
    val free = occupied.indices.filter { !occupied[it] }
    if (free.isEmpty()) return null

    val cell = rng.pick(free)
    // Undiannya tetap dijalankan, supaya urutan angka acaknya tidak bergantung pada debut.
    val drawn = pickKind(rng, level, canDropLife, chaos, pace)
    val kind = debut ?: drawn
    val color = pickColor(rng, board.targetColors, activeColors(level))
    val base = lifetimeMs(level)
    return Pixel(
        id = "p${board.nextPixelSeq}",
        cell = Cell(cell / gridSize, cell % gridSize),
        color = color,
        kind = kind,
        spawnedAtMs = spawnAtMs,
        lifetimeMs = when (kind) {
            PixelKind.GOLD -> jsRound(base * Rules.GOLD_LIFETIME_FACTOR)
            PixelKind.LIFE -> jsRound(base * Rules.LIFE_LIFETIME_FACTOR)
            else -> base
        },
    )
}

/** Urutannya penting: nyawa, lalu emas, lalu bom, seperti versi aslinya. */
private fun pickKind(rng: Rng, level: Int, canDropLife: Boolean, chaos: ChaosModifier?, pace: Pace): PixelKind {
    val roll = rng.next()
    var threshold = 0.0
    if (canDropLife && level >= pace.lifeLevel) {
        threshold += Rules.LIFE_CHANCE
        if (roll < threshold) return PixelKind.LIFE
    }
    if (level >= pace.goldLevel) {
        threshold += Rules.GOLD_CHANCE
        if (roll < threshold) return PixelKind.GOLD
    }
    val bombFactor = if (chaos == ChaosModifier.BOMB_RAIN) Rules.CHAOS_BOMB_MULTIPLIER else 1.0
    threshold += minOf(0.6, bombChance(level, pace) * bombFactor)
    return if (roll < threshold) PixelKind.BOMB else PixelKind.NORMAL
}

private fun pickColor(rng: Rng, targets: List<PixelColor>, colors: List<PixelColor>): PixelColor {
    val roll = rng.next()
    if (roll < Rules.TARGET_COLOR_SPAWN_WEIGHT && targets.isNotEmpty()) return rng.pick(targets)
    val others = colors.filter { it !in targets }
    return rng.pick(others.ifEmpty { targets })
}

private fun shuffle(board: BoardState, gridSize: Int, elapsedMs: Double): BoardState {
    val rng = Rng(board.rngState)
    var pool = (0 until gridSize * gridSize).toList()
    val pixels = board.pixels.map { pixel ->
        if (pool.isEmpty()) return@map pixel
        val choice = rng.pick(pool)
        pool = pool.filter { it != choice }
        pixel.copy(cell = Cell(choice / gridSize, choice % gridSize))
    }
    return board.copy(
        pixels = pixels,
        rngState = rng.state,
        nextShuffleAtMs = elapsedMs + Rules.CHAOS_SHUFFLE_INTERVAL_MS,
    )
}

// =========================================================================
// klik
// =========================================================================

fun applyClick(state: GameState, pixelId: String): Result {
    fun reject(reason: RejectReason) = Result(
        state,
        listOf(GameEvent.ClickRejected(pixelId, reason, 0, state.score.lives)),
    )

    if (state.status != GameStatus.RUNNING) return reject(RejectReason.NOT_RUNNING)
    val pixel = state.board.pixels.find { it.id == pixelId } ?: return reject(RejectReason.NOT_FOUND)
    if (state.bonus != null) return Bonus.click(state, state.bonus, pixel)
    val ratio = remainingRatio(pixel, state.elapsedMs)
    if (ratio <= 0) return reject(RejectReason.TOO_LATE)

    return when (pixel.kind) {
        PixelKind.BOMB -> applyBomb(state, pixel)
        PixelKind.GOLD, PixelKind.LIFE -> applyCorrect(state, pixel, ratio)
        PixelKind.NORMAL ->
            if (pixel.color in state.board.targetColors) applyCorrect(state, pixel, ratio)
            else applyWrong(state, pixel)
    }
}

private fun applyWrong(state: GameState, pixel: Pixel): Result {
    // Pixel-nya sengaja tetap di papan: kalau klik salah membersihkannya, klik
    // ngawur jadi strategi untuk menyingkirkan distraktor.
    val previousCombo = state.score.combo
    val lives = state.score.lives?.let { maxOf(0, it - 1) }
    val score = state.score.copy(
        score = maxOf(0, state.score.score - Rules.WRONG_CLICK_PENALTY),
        combo = 0,
        wrongClicks = state.score.wrongClicks + 1,
        lives = lives,
    )
    val events = ArrayList<GameEvent>(3)
    events += GameEvent.ClickRejected(pixel.id, RejectReason.WRONG_COLOR, Rules.WRONG_CLICK_PENALTY, lives)
    if (previousCombo > 0) events += GameEvent.ComboBroken(previousCombo)
    var status = state.status
    if (lives != null && lives <= 0) {
        status = GameStatus.GAME_OVER
        events += GameEvent.GameOver(score.score)
    }
    return Result(state.copy(status = status, score = score), events)
}

private fun applyBomb(state: GameState, pixel: Pixel): Result {
    val previousCombo = state.score.combo
    val hasLives = state.score.lives != null
    val lives = state.score.lives?.let { maxOf(0, it - Rules.BOMB_LIFE_COST) }
    val score = state.score.copy(
        score = if (hasLives) state.score.score else maxOf(0, state.score.score - Rules.BOMB_SCORE_PENALTY),
        combo = 0,
        wrongClicks = state.score.wrongClicks + 1,
        lives = lives,
    )
    val events = ArrayList<GameEvent>(3)
    events += GameEvent.BombHit(pixel.id, lives, if (hasLives) 0 else Rules.BOMB_SCORE_PENALTY)
    if (previousCombo > 0) events += GameEvent.ComboBroken(previousCombo)
    var status = state.status
    if (lives != null && lives <= 0) {
        status = GameStatus.GAME_OVER
        events += GameEvent.GameOver(score.score)
    }
    val board = state.board.copy(pixels = state.board.pixels.filter { it.id != pixel.id })
    return Result(state.copy(status = status, board = board, score = score), events)
}

private fun applyCorrect(state: GameState, pixel: Pixel, ratio: Double): Result {
    val events = ArrayList<GameEvent>(4)
    val combo = state.score.combo + 1
    val base = pointsForClick(ratio, combo, state.board.level)
    val points = if (pixel.kind == PixelKind.GOLD) base * Rules.GOLD_POINT_MULTIPLIER else base
    val correctClicks = state.score.correctClicks + 1
    val oldLives = state.score.lives
    val lives = if (pixel.kind == PixelKind.LIFE && oldLives != null) minOf(Rules.MAX_LIVES, oldLives + 1) else oldLives

    val score = state.score.copy(
        score = state.score.score + points,
        combo = combo,
        bestCombo = maxOf(state.score.bestCombo, combo),
        correctClicks = correctClicks,
        lives = lives,
    )
    if (pixel.kind == PixelKind.LIFE && lives != null && lives != oldLives) {
        events += GameEvent.LifeGained(pixel.id, lives)
    }

    val pace = state.config.pace
    val newLevel = pace.levelFor(correctClicks)
    val leveledUp = newLevel > pace.levelFor(state.score.correctClicks)
    val board = state.board.copy(
        level = if (state.config.mode == GameMode.SOLO) maxOf(state.board.level, newLevel) else state.board.level,
        pixels = state.board.pixels.filter { it.id != pixel.id },
        correctClicksSinceTargetChange = state.board.correctClicksSinceTargetChange + 1,
        debut = (if (leveledUp) pace.debutAt(newLevel) else null) ?: state.board.debut,
    )
    events += GameEvent.PixelClaimed(
        pixel.id, pixel.cell, points, combo, comboMultiplier(combo), score.score, pixel.kind, pixel.color,
    )
    if (leveledUp) events += GameEvent.LevelUp(newLevel)

    var status = state.status
    if (state.config.targetScore != null && score.score >= state.config.targetScore) {
        status = GameStatus.FINISHED
        events += GameEvent.TargetScoreReached(score.score)
    }

    var next = state.copy(status = status, board = board, score = score)
    checkpointFor(next, newLevel)?.let {
        events += GameEvent.CheckpointReached(it.level, it.score)
        next = next.copy(checkpoint = it)
    }
    if (leveledUp && Bonus.opens(next, newLevel)) {
        val opened = Bonus.open(next)
        events += opened.events
        next = opened.state
    }
    return Result(next, events)
}
