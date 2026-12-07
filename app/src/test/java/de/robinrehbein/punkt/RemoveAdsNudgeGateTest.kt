package de.robinrehbein.punkt

import de.robinrehbein.punkt.ads.RemoveAdsNudgeGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoveAdsNudgeGateTest {

    @Test
    fun `nudge triggers at spot two, five, eight and caps at three per session`() {
        val gate = RemoveAdsNudgeGate()

        // 1. Spot: noch kein Hinweis
        assertFalse(gate.onInterstitialShown())
        assertFalse(gate.shouldShow)

        // 2. Spot: erster Hinweis
        assertTrue(gate.onInterstitialShown())
        assertTrue(gate.shouldShow)

        // 3. und 4. Spot: still
        assertFalse(gate.onInterstitialShown())
        assertFalse(gate.shouldShow)
        assertFalse(gate.onInterstitialShown())
        assertFalse(gate.shouldShow)

        // 5. Spot: zweiter Hinweis
        assertTrue(gate.onInterstitialShown())
        assertTrue(gate.shouldShow)

        // 6. und 7. Spot: still
        assertFalse(gate.onInterstitialShown())
        assertFalse(gate.onInterstitialShown())

        // 8. Spot: dritter Hinweis
        assertTrue(gate.onInterstitialShown())
        assertTrue(gate.shouldShow)

        // 9., 10., 11., 14. Spot: Obergrenze 3 erreicht
        assertFalse(gate.onInterstitialShown())
        assertFalse(gate.onInterstitialShown())
        assertFalse(gate.onInterstitialShown())
        assertFalse(gate.onInterstitialShown())
        assertFalse(gate.onInterstitialShown())
        assertFalse(gate.onInterstitialShown())
        assertEquals(3, gate.nudgesShown)
    }

    @Test
    fun `dismiss hides current nudge without breaking future triggers`() {
        val gate = RemoveAdsNudgeGate()

        assertFalse(gate.onInterstitialShown())
        assertTrue(gate.onInterstitialShown())
        assertTrue(gate.shouldShow)

        gate.dismiss()
        assertFalse(gate.shouldShow)

        // 3. und 4. Spot
        assertFalse(gate.onInterstitialShown())
        assertFalse(gate.onInterstitialShown())
        // 5. Spot zeigt wieder
        assertTrue(gate.onInterstitialShown())
        assertTrue(gate.shouldShow)
    }
}
