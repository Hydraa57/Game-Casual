package com.pixelmatrix.game.online

import com.pixelmatrix.engine.Cell
import com.pixelmatrix.engine.Pixel
import com.pixelmatrix.engine.PixelColor
import com.pixelmatrix.engine.PixelKind
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/*
 * Bentuk pesan server main bareng. Nama field mengikuti
 * `packages/shared/src/events/socket.ts` apa adanya; mengganti satu huruf di
 * sini berarti pemain Android tidak bisa lagi sekamar dengan pemain web.
 */

@Serializable data class Balasan(val ok: Boolean = false, val data: JsonElement? = null, val error: Galat? = null)
@Serializable data class Galat(val code: String = "", val message: String = "")

@Serializable
data class SetelanRoom(val maxPlayers: Int = 4, val targetScore: Int = 1500, val timeLimitSec: Int = 300, val teamMode: String = "ffa") {
    val beregu: Boolean get() = teamMode == "teams"
}

@Serializable
data class Pemain(
    val id: String,
    val nickname: String,
    val avatar: String,
    val isHost: Boolean = false,
    val isReady: Boolean = false,
    val connected: Boolean = true,
    val latencyMs: Double? = null,
    /** Aplikasinya sedang ditinggal. */
    val away: Boolean = false,
    val bot: String? = null,
    val team: String? = null,
)

@Serializable
data class KeadaanRoom(
    val roomCode: String,
    val hostId: String,
    val players: List<Pemain>,
    val settings: SetelanRoom,
    val status: String,
    /** Room hasil "cari lawan": tidak ada lobby, match-nya mulai sendiri. */
    val quickMatch: Boolean = false,
)

@Serializable data class PesanChat(val id: String, val playerId: String, val nickname: String, val avatar: String, val text: String)

@Serializable
data class Masuk(
    val roomCode: String,
    val playerId: String,
    val roomState: KeadaanRoom,
    val sessionKey: String,
    val chat: List<PesanChat> = emptyList(),
    /** Muka pixel milik orang yang sudah lebih dulu di room, per ID pemain. */
    val faces: Map<String, String> = emptyMap(),
)

/** [face]: pakai muka pixel pengirimnya, yang sudah dikirim lewat `player:face`. */
@Serializable data class EmotKirim(val playerId: String, val emote: String, val face: Boolean = false)

@Serializable data class WajahKirim(val playerId: String, val face: String? = null)

/** Keadaan antrean cari lawan. */
@Serializable data class Antrean(val players: Int = 1, val startsInMs: Long = 0)

@Serializable data class SelKirim(val row: Int, val col: Int) { fun ke() = Cell(row, col) }

@Serializable
data class PixelKirim(val id: String, val cell: SelKirim, val color: String, val kind: String = "normal", val lifetimeMs: Double = 3000.0) {
    /** Waktu munculnya diganti jam lokal: jam server dan HP tidak pernah persis sama. */
    fun ke(jam: Double) = Pixel(id, cell.ke(), PixelColor.of(color) ?: PixelColor.RED, PixelKind.of(kind), jam, lifetimeMs)
}

@Serializable
data class MulaiMatch(val targetColors: List<String>, val targetScore: Int, val timeLimitSec: Int, val level: Int = 1, val gridSize: Int = 8)

@Serializable data class PixelMuncul(val pixel: PixelKirim)
@Serializable data class PixelPudar(val pixelId: String)

@Serializable
data class PixelDirebut(val pixelId: String, val cell: SelKirim, val byPlayerId: String, val points: Int = 0, val combo: Int = 0, val score: Int = 0, val kind: String = "normal")

@Serializable data class KlikDitolak(val pixelId: String, val reason: String, val penalty: Int = 0)
@Serializable data class KenaBom(val pixelId: String, val byPlayerId: String, val livesLeft: Int? = null)
@Serializable data class GantiTarget(val colors: List<String>, val stroopInk: List<String>? = null)
@Serializable data class PapanAcak(val pixels: List<PixelKirim>)

@Serializable
data class BarisSkor(
    val playerId: String,
    val nickname: String,
    val avatar: String,
    val score: Int = 0,
    val combo: Int = 0,
    val lives: Int? = null,
    val frozenMs: Double = 0.0,
    val knockouts: Int = 0,
    val eliminated: Boolean = false,
    val connected: Boolean = true,
    val latencyMs: Double? = null,
    /** `ok`, `lag`, `afk`, `offline`, atau `left`; server lama tidak mengirimnya. */
    val presence: String = "ok",
    val bot: String? = null,
    val team: String? = null,
)

@Serializable
data class SkorTim(val team: String, val score: Int = 0, val lives: Int = 0, val targetScore: Int = 0, val frozenMs: Double = 0.0, val eliminated: Boolean = false)

@Serializable
data class Detak(
    val remainingMs: Double = 0.0,
    val level: Int = 1,
    val levelFraction: Float = 0f,
    val chaos: String? = null,
    val scoreboard: List<BarisSkor> = emptyList(),
    val teams: List<SkorTim> = emptyList(),
    val targetColors: List<String> = emptyList(),
    val stroopInk: List<String>? = null,
    val targetImminent: Boolean = false,
)

@Serializable
data class Susulan(
    val pixels: List<PixelKirim> = emptyList(),
    val gridSize: Int = 8,
    val targetColors: List<String> = emptyList(),
    val stroopInk: List<String>? = null,
    val level: Int = 1,
    val chaos: String? = null,
    val remainingMs: Double? = null,
    val suddenDeath: Boolean = false,
    val scoreboard: List<BarisSkor> = emptyList(),
    val teams: List<SkorTim> = emptyList(),
)

@Serializable
data class BarisHasil(
    val playerId: String,
    val nickname: String,
    val avatar: String,
    val score: Int = 0,
    val rank: Int = 0,
    val accuracy: Float = 0f,
    val bestCombo: Int = 0,
    val eliminated: Boolean = false,
)

@Serializable data class HasilTim(val team: String, val rank: Int, val score: Int = 0)

@Serializable
data class HasilMatch(
    val ranking: List<BarisHasil>,
    val teams: List<HasilTim> = emptyList(),
    val reason: String = "timeUp",
    val durationMs: Double = 0.0,
)

@Serializable data class HitungMundur(val seconds: Int)

val AVATAR: Map<String, String> = linkedMapOf(
    "fox" to "🦊", "cat" to "🐱", "frog" to "🐸", "owl" to "🦉", "panda" to "🐼", "bee" to "🐝",
    "shark" to "🦈", "robot" to "🤖", "dog" to "🐶", "monkey" to "🐵", "lion" to "🦁", "penguin" to "🐧",
    "unicorn" to "🦄", "octopus" to "🐙", "dino" to "🦖", "dragon" to "🐲",
)

fun avatar(id: String): String = AVATAR[id] ?: "🦊"
