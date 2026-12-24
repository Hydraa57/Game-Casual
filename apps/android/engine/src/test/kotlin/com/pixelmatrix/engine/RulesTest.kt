package com.pixelmatrix.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    @Test
    fun `kepadatan pixel menurun seiring level, bukan naik`() {
        val alive = (1..20).map { lifetimeMs(it) / spawnIntervalMs(it) }
        assertTrue(alive.last() < alive.first())
        assertEquals(1000.0, lifetimeMs(20), 0.0)
        assertEquals(500.0, spawnIntervalMs(20), 0.0)
    }

    @Test
    fun `poin maksimum satu klik biasa adalah 80`() {
        assertEquals(20, pointsForClick(1.0, 1, 1))
        assertEquals(80, pointsForClick(1.0, 10, 20))
    }

    @Test
    fun `chaos hanya aktif di atas level 20`() {
        assertNull(chaosModifierFor(1, 20))
        assertTrue((21..60).mapNotNull { chaosModifierFor(7, it) }.toSet().size == ChaosModifier.entries.size)
    }

    @Test
    fun `tinta stroop tidak pernah sama dengan warna target`() {
        for (seed in 0..500) {
            val targets = listOf(PixelColor.RED, PixelColor.GREEN)
            assertFalse(stroopInkFor(targets, seed * 977.0).any { it in targets })
        }
    }

    @Test
    fun `mode tanpa lanjut tidak pernah menawarkan checkpoint`() {
        var s = startGame(createGameState(3, GameConfig(continues = 0)).startingAtLevel(6))
        s = s.copy(status = GameStatus.GAME_OVER, checkpoint = Checkpoint(5, 10, 60))
        assertFalse(canContinue(s))
    }
}
