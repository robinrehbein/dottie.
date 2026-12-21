package de.robinrehbein.punkt.wear

import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.TimingGame
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WearFxHitTest {

    @Test
    fun wearHitBurstsCapAdvanceAndReset() {
        val fx = WearFx()
        repeat(WearFx.MAX_HIT_BURSTS + 2) { i ->
            fx.hit(i.toFloat(), WearHitKind.NORMAL)
        }
        assertEquals(WearFx.MAX_HIT_BURSTS, fx.hitBursts.size)
        assertEquals(2f, fx.hitBursts.first().angle, 0f)

        fx.step(Float.NaN)
        fx.step(-0.1f)
        assertEquals(WearFx.MAX_HIT_BURSTS, fx.hitBursts.size)

        fx.step(WearFx.HIT_BURST_SECONDS + 0.01f)
        assertTrue(fx.hitBursts.isEmpty())

        fx.hit(1f, WearHitKind.PERFECT, streak = 10)
        assertEquals(5, fx.hitBursts.single().streak)
        fx.reset()
        assertTrue(fx.hitBursts.isEmpty())
    }

    @Test
    fun wearDotHitScalePulsesAndDecays() {
        val game = TimingGame(Random(42))
        assertEquals(1f, wearDotHitScale(game), 0f)

        var steps = 0
        while (!game.isInZone && steps++ < 500) game.update(0.016f)
        assertTrue(game.isInZone)
        game.tap()
        game.update(0f)

        assertTrue(wearDotHitScale(game) > 1.09f)
        repeat(8) { game.update(0.02f) }
        assertEquals(1f, wearDotHitScale(game), 0f)
    }

    @Test
    fun wearZoneSpawnScaleAndLifecycle() {
        assertEquals(1f, WearFx.zoneSpawnScale(-1f), 0f)
        assertEquals(1f, WearFx.zoneSpawnScale(Float.NaN), 0f)
        assertEquals(1f, WearFx.zoneSpawnScale(WearFx.ZONE_SPAWN_SECONDS), 0f)
        assertTrue(WearFx.zoneSpawnScale(0f) < 0.8f)
        assertTrue(WearFx.zoneSpawnScale(WearFx.ZONE_SPAWN_SECONDS * 0.55f) > 1.05f)

        val fx = WearFx()
        assertEquals(-1f, fx.zoneSpawnAge, 0f)
        fx.hit(0.5f, WearHitKind.NORMAL)
        assertEquals(0f, fx.zoneSpawnAge, 0f)

        fx.step(0.05f)
        assertEquals(0.05f, fx.zoneSpawnAge, 1e-5f)
        fx.step(WearFx.ZONE_SPAWN_SECONDS)
        assertEquals(-1f, fx.zoneSpawnAge, 0f)

        fx.hit(0.5f, WearHitKind.PERFECT)
        assertEquals(0f, fx.zoneSpawnAge, 0f)
        fx.died()
        assertEquals(-1f, fx.zoneSpawnAge, 0f)

        fx.hit(0.5f, WearHitKind.BLIND)
        fx.reset()
        assertEquals(-1f, fx.zoneSpawnAge, 0f)
    }

    @Test
    fun wearNotYetBeckonZoneOnlyPulsesInReady() {
        assertFalse(WearNotYet.beckonZone(GamePhase.READY, 0f))
        assertFalse(WearNotYet.beckonZone(GamePhase.READY, Float.NaN))
        assertTrue(WearNotYet.beckonZone(GamePhase.READY, 0.65f))
        assertFalse(WearNotYet.beckonZone(GamePhase.READY, 0.55f))
        assertFalse(WearNotYet.beckonZone(GamePhase.RUNNING, 0.65f))
    }

    @Test
    fun wearFxStepIgnoresNonFiniteAndNegativeDt() {
        val fx = WearFx()
        fx.died()
        fx.celebrate()
        fx.hit(0.5f, WearHitKind.NORMAL)
        fx.step(0.05f)
        val flash = fx.flashAlpha
        val shake = fx.shakeTime
        val celebrate = fx.celebrateTime
        val death = fx.deathTime
        val spawn = fx.zoneSpawnAge
        val burstAge = fx.hitBursts.single().age

        for (badDt in listOf(Float.NaN, -0.2f, 0f, Float.POSITIVE_INFINITY)) {
            fx.step(badDt)
            assertEquals(flash, fx.flashAlpha, 0f)
            assertEquals(shake, fx.shakeTime, 0f)
            assertEquals(celebrate, fx.celebrateTime, 0f)
            assertEquals(death, fx.deathTime, 0f)
            assertEquals(spawn, fx.zoneSpawnAge, 0f)
            assertEquals(burstAge, fx.hitBursts.single().age, 0f)
        }
    }
}
