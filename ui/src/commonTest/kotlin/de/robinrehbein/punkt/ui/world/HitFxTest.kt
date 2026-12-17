package de.robinrehbein.punkt.ui.world

import de.robinrehbein.punkt.game.TimingGame
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HitFxTest {

    @Test
    fun hitBurstsCapAtMaxAndExpireCleanly() {
        val fx = FxState()
        repeat(MAX_HIT_BURSTS + 2) { i ->
            fx.addHitBurst(angle = i.toFloat(), kind = HitKind.NORMAL)
        }
        assertEquals(MAX_HIT_BURSTS, fx.hitBursts.size)
        assertEquals(2f, fx.hitBursts.first().angle)

        // Non-finite or non-positive dt is safely ignored.
        advanceHitBursts(fx, Float.NaN)
        advanceHitBursts(fx, -0.5f)
        advanceHitBursts(fx, 0f)
        assertEquals(MAX_HIT_BURSTS, fx.hitBursts.size)
        assertEquals(0f, fx.hitBursts.first().age)

        // Halfway through duration: still alive.
        advanceHitBursts(fx, HIT_BURST_SECONDS * 0.5f)
        assertEquals(MAX_HIT_BURSTS, fx.hitBursts.size)

        // Past duration: all expired and removed.
        advanceHitBursts(fx, HIT_BURST_SECONDS * 0.6f)
        assertTrue(fx.hitBursts.isEmpty())
    }

    @Test
    fun perfectBurstLastsLongerThanNormalAndClampsStreak() {
        val fx = FxState()
        fx.addHitBurst(angle = 0f, kind = HitKind.NORMAL)
        fx.addHitBurst(angle = 1f, kind = HitKind.PERFECT, streak = 99)
        assertEquals(5, fx.hitBursts.last().streak)

        advanceHitBursts(fx, HIT_BURST_SECONDS + 0.01f)
        assertEquals(1, fx.hitBursts.size)
        assertEquals(HitKind.PERFECT, fx.hitBursts.single().kind)

        fx.reset()
        assertTrue(fx.hitBursts.isEmpty())
    }

    @Test
    fun dotHitScalePulsesAfterHitAndDecaysToOne() {
        val game = TimingGame(Random(42))
        // In READY: always 1f.
        assertEquals(1f, dotHitScale(game))

        // Advance READY until dot enters the green zone, then tap for Hit 1.
        var steps = 0
        while (!game.isInZone && steps++ < 500) game.update(0.016f)
        assertTrue(game.isInZone)
        game.tap()
        game.update(0f)

        val peak = dotHitScale(game)
        assertTrue(peak > 1.09f, "Expected hit pulse > 1.09, got $peak")

        // Mid-decay is strictly between 1f and peak (step in <= MAX_DELTA frames).
        repeat(3) { game.update(0.02f) }
        val mid = dotHitScale(game)
        assertTrue(mid > 1f && mid < peak, "Expected mid decay between 1 and $peak, got $mid")

        // Past pulse duration: settles back to 1f.
        repeat(6) { game.update(0.02f) }
        assertEquals(1f, dotHitScale(game))
    }
}
