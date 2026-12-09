package de.robinrehbein.punkt.ui.world

import kotlin.test.Test
import kotlin.test.assertEquals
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
}
