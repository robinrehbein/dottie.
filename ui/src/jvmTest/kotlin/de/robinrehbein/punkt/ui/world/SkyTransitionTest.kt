package de.robinrehbein.punkt.ui.world

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Prüft die stufenlose Himmelsphase ([advanceSkyPhase]): sofortiges
 * Einrasten auf dem ersten Bild, weiches Ease-in-out über
 * [SKY_TRANSITION_SECONDS], nahtloses Umsteuern mitten im Übergang und
 * Rückweg von Nacht zu Tag.
 */
class SkyTransitionTest {

    @Test
    fun `erster Frame rastet ohne Uebergang auf die Zielstufe ein`() {
        val fx = FxState()
        assertTrue(fx.skyPhase < 0f)

        advanceSkyPhase(fx, targetStage = 3, dt = 0.016f)

        assertEquals(3f, fx.skyPhase, 1e-5f)
        assertEquals(3f, fx.skyTarget, 1e-5f)
    }

    @Test
    fun `Uebergang laeuft monoton mit Ease-in-out ueber SKY_TRANSITION_SECONDS`() {
        val fx = FxState()
        advanceSkyPhase(fx, targetStage = 0, dt = 0.016f)

        val steps = 16
        val stepDt = SKY_TRANSITION_SECONDS / steps
        var prev = fx.skyPhase
        repeat(steps) { i ->
            advanceSkyPhase(fx, targetStage = 1, dt = stepDt)
            assertTrue(fx.skyPhase >= prev, "Schritt $i muss monoton steigen")
            if (i + 1 == steps / 2) {
                assertEquals(0.5f, fx.skyPhase, 1e-4f)
            }
            prev = fx.skyPhase
        }
        assertEquals(1f, fx.skyPhase, 1e-5f)
    }

    @Test
    fun `Umsteuern mitten im Uebergang springt nicht`() {
        val fx = FxState()
        advanceSkyPhase(fx, targetStage = 0, dt = 0.016f)
        advanceSkyPhase(fx, targetStage = 1, dt = SKY_TRANSITION_SECONDS / 2f)
        assertEquals(0.5f, fx.skyPhase, 1e-4f)

        // Direkt auf Stufe 2 umschalten: Phase startet ab 0.5, kein Sprung auf 0 oder 1.
        advanceSkyPhase(fx, targetStage = 2, dt = 0.05f)
        assertTrue(fx.skyPhase > 0.5f && fx.skyPhase < 0.6f, "Phase darf nicht springen: ${fx.skyPhase}")

        advanceSkyPhase(fx, targetStage = 2, dt = SKY_TRANSITION_SECONDS)
        assertEquals(2f, fx.skyPhase, 1e-5f)
    }

    @Test
    fun `Rueckweg von Nacht Richtung Tag laeuft ebenfalls weich`() {
        val fx = FxState()
        advanceSkyPhase(fx, targetStage = 6, dt = 0.016f)

        advanceSkyPhase(fx, targetStage = 5, dt = SKY_TRANSITION_SECONDS / 2f)
        assertEquals(5.5f, fx.skyPhase, 1e-4f)

        advanceSkyPhase(fx, targetStage = 5, dt = SKY_TRANSITION_SECONDS / 2f)
        assertEquals(5f, fx.skyPhase, 1e-5f)
    }

    @Test
    fun `ungueltige dt-Werte vergiften skyPhase nicht`() {
        val fx = FxState()
        advanceSkyPhase(fx, targetStage = 0, dt = 0.016f)

        advanceSkyPhase(fx, targetStage = 1, dt = Float.NaN)
        advanceSkyPhase(fx, targetStage = 1, dt = Float.POSITIVE_INFINITY)
        advanceSkyPhase(fx, targetStage = 1, dt = -1f)
        assertEquals(0f, fx.skyPhase, 1e-5f)

        advanceSkyPhase(fx, targetStage = 1, dt = SKY_TRANSITION_SECONDS)
        assertEquals(1f, fx.skyPhase, 1e-5f)
    }

    @Test
    fun `Nachtschleier cached ColorFilter und Bounds bis zur Aenderung`() {
        val fx = FxState()
        val firstColor = Color(0.5f, 0.6f, 0.8f)
        val secondColor = Color(0.3f, 0.4f, 0.7f)

        val paint1 = fx.veilPaintFor(firstColor)
        val filter1 = paint1.colorFilter
        val paint2 = fx.veilPaintFor(firstColor)
        assertSame(paint1, paint2)
        assertSame(filter1, paint2.colorFilter)

        val paint3 = fx.veilPaintFor(secondColor)
        assertSame(paint1, paint3)
        assertNotSame(filter1, paint3.colorFilter)

        val bounds1 = fx.veilBoundsFor(-40f, 100f, 1120f, 2380f)
        val bounds2 = fx.veilBoundsFor(-40f, 100f, 1120f, 2380f)
        assertSame(bounds1, bounds2)

        val bounds3 = fx.veilBoundsFor(-40f, 120f, 1120f, 2380f)
        assertNotSame(bounds1, bounds3)
    }
}
