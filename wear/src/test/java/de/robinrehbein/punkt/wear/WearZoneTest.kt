package de.robinrehbein.punkt.wear

import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.TimingGame
import de.robinrehbein.punkt.game.Twist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin
import kotlin.random.Random

/**
 * Die Zone der Uhr wie am Telefon (WearZone.kt). Geprüft wird die
 * Geometrie, aus der gezeichnet wird: Größenverlauf, Raster, Reihenfolge
 * und der Kern aus der Engine.
 */
class WearZoneTest {

    private val size = 454f
    private val radius = size * WEAR_TRACK_RADIUS_SHARE
    private val spacing = wearTrackSpacing(radius)
    private val zoneOuter = round(spacing * 1.23f)

    private fun running(): TimingGame = TimingGame().apply {
        twistOverride = emptySet()
        reseed(7L)
        start()
    }

    @Test
    fun `Größenverlauf wie am Telefon - Mitte voll, Rand wie Sand`() {
        assertEquals(1f, wearZoneBlockScale(0f), 1e-6f)
        assertEquals(0.6f, wearZoneBlockScale(1f), 1e-6f)
        assertEquals(0.6f, wearZoneBlockScale(3f), 1e-6f)
        var last = 1f
        for (i in 1..10) {
            val s = wearZoneBlockScale(i / 10f)
            assertTrue("fällt monoton", s <= last)
            last = s
        }
    }

    @Test
    fun `Rasterstufe hält das Verhältnis des Telefons`() {
        assertEquals(2, wearZoneUnit(spacing))
        assertEquals(1, wearZoneUnit(3f))
    }

    @Test
    fun `Blöcke liegen im Raster und haben mindestens vier Stufen`() {
        val game = running()
        val slots = wearZoneSlots(game, size / 2f, size / 2f, radius, game.perfectHalf(), spacing, zoneOuter)
        assertTrue(slots.isNotEmpty())
        for (z in slots) {
            val b = z.block
            val u = b.unit
            assertEquals(0f, b.left % u, 1e-4f)
            assertEquals(0f, b.top % u, 1e-4f)
            assertEquals(0f, b.outer % u, 1e-4f)
            assertTrue(b.outer >= 4 * u)
            assertTrue(b.outer <= zoneOuter + u)
        }
    }

    @Test
    fun `kleine Blöcke zuerst, damit die großen oben liegen`() {
        val game = running()
        val slots = wearZoneSlots(game, size / 2f, size / 2f, radius, game.perfectHalf(), spacing, zoneOuter)
        for (i in 1 until slots.size) assertTrue(slots[i - 1].scale <= slots[i].scale)
        // Der größte Block liegt in der Mitte und ist Kern.
        assertTrue(slots.last().core)
    }

    @Test
    fun `Kern und Zonenbreite kommen aus der Engine`() {
        val game = running()
        val slots = wearZoneSlots(game, 0f, 0f, radius, game.perfectHalf(), spacing, zoneOuter)
        val coreSlots = (0 until WEAR_TRACK_SEGMENTS).count { k ->
            val a = k.toFloat() / WEAR_TRACK_SEGMENTS * (2f * Math.PI.toFloat())
            abs(TimingGame.wrapToPi(a - game.zoneCenter)) <= game.perfectHalf()
        }
        val zoneSlots = (0 until WEAR_TRACK_SEGMENTS).count { k ->
            val a = k.toFloat() / WEAR_TRACK_SEGMENTS * (2f * Math.PI.toFloat())
            abs(TimingGame.wrapToPi(a - game.zoneCenter)) <= game.effectiveZoneHalf()
        }
        assertEquals(zoneSlots, slots.size)
        assertEquals(coreSlots, slots.count { it.core })
    }

    @Test
    fun `Bahn-Trig-Tabellen stimmen mit Winkelformel cos und sin ueberein`() {
        for (k in 0 until WEAR_TRACK_SEGMENTS) {
            val angle = k.toFloat() / WEAR_TRACK_SEGMENTS * (2f * PI.toFloat())
            assertEquals(angle, WEAR_TRACK_ANGLES[k], 1e-6f)
            assertEquals(cos(angle), WEAR_TRACK_COS[k], 1e-6f)
            assertEquals(sin(angle), WEAR_TRACK_SIN[k], 1e-6f)
        }
    }

    @Test
    fun `fillWearZoneSlots stimmt bitgenau mit wearZoneSlots ueberein`() {
        val fx = WearFx()
        val scales = floatArrayOf(0.85f, 1f, 1.06f)
        for (twists in listOf(emptySet(), setOf(Twist.PULSE), setOf(Twist.FAKE, Twist.PULSE))) {
            for (seed in 1L..5L) {
                val game = TimingGame(Random(seed)).apply { twistOverride = twists }
                game.start()
                var frame = 0
                while (game.phase == GamePhase.RUNNING && frame < 180) {
                    if (frame % 15 == 0) {
                        val coreHalf = game.perfectHalf()
                        for (zoneScale in scales) {
                            val expected = wearZoneSlots(game, size / 2f, size / 2f, radius, coreHalf, spacing, zoneOuter, zoneScale)
                            val count = fillWearZoneSlots(game, size / 2f, size / 2f, radius, coreHalf, spacing, zoneOuter, zoneScale, fx)
                            assertEquals(expected.size, count)
                            for (i in 0 until count) {
                                val idx = fx.zoneOrder[i]
                                val slot = expected[i]
                                assertEquals(slot.block.left, fx.zoneLeft[idx], 0f)
                                assertEquals(slot.block.top, fx.zoneTop[idx], 0f)
                                assertEquals(slot.block.outer, fx.zoneOuter[idx], 0f)
                                assertEquals(slot.scale, fx.zoneScales[idx], 0f)
                                assertEquals(slot.core, fx.zoneCore[idx])
                                assertEquals(slot.mirrored, fx.zoneMirrored[idx])
                            }
                        }
                    }
                    game.update(1f / 60f)
                    frame++
                }
            }
        }
    }
}
