package de.robinrehbein.punkt

import de.robinrehbein.punkt.ads.InterstitialGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Der Frequenz-Deckel entscheidet, wie aufdringlich sich das Spiel
 * anfühlt — deshalb ist er die einzige Ads-Logik, die wirklich getestet
 * wird (der Rest ist SDK-Verdrahtung).
 */
class InterstitialGateTest {

    /** Testuhr in Millisekunden, von Hand weitergedreht. */
    private class Clock(var now: Long = 0L) {
        fun advanceSeconds(seconds: Long) {
            now += seconds * 1000L
        }
    }

    private fun gateWith(clock: Clock) = InterstitialGate { clock.now }

    @Test
    fun `the first five deaths of a session stay ad-free`() {
        val gate = gateWith(Clock())

        repeat(5) { assertFalse(gate.onDeathShouldShow()) }
        assertEquals(5, gate.deathCount)
    }

    @Test
    fun `the sixth death may show an interstitial`() {
        val gate = gateWith(Clock())
        repeat(5) { gate.onDeathShouldShow() }

        assertTrue(gate.onDeathShouldShow())
    }

    @Test
    fun `no second interstitial right after one was shown`() {
        val clock = Clock()
        val gate = gateWith(clock)
        repeat(5) { gate.onDeathShouldShow() }
        assertTrue(gate.onDeathShouldShow())
        gate.markShown()

        // Mehrere schnelle Läufe direkt danach — alle bleiben werbefrei.
        clock.advanceSeconds(8)
        assertFalse(gate.onDeathShouldShow())
        clock.advanceSeconds(30)
        assertFalse(gate.onDeathShouldShow())
        clock.advanceSeconds(60)
        assertFalse(gate.onDeathShouldShow())
    }

    @Test
    fun `after the interval another interstitial is allowed`() {
        val clock = Clock()
        val gate = gateWith(clock)
        repeat(5) { gate.onDeathShouldShow() }
        gate.onDeathShouldShow()
        gate.markShown()

        clock.advanceSeconds(179)
        assertFalse(gate.onDeathShouldShow())

        clock.advanceSeconds(1) // genau 180 s Abstand
        assertTrue(gate.onDeathShouldShow())
    }

    @Test
    fun `an interstitial that never ran does not burn the time window`() {
        val clock = Clock()
        val gate = gateWith(clock)
        repeat(5) { gate.onDeathShouldShow() }

        // Erlaubnis erteilt, aber nichts geladen → kein markShown().
        assertTrue(gate.onDeathShouldShow())

        // Der nächste Tod darf es deshalb sofort wieder versuchen.
        assertTrue(gate.onDeathShouldShow())
    }

    @Test
    fun `the death counter keeps running across shown ads`() {
        val clock = Clock()
        val gate = gateWith(clock)
        repeat(8) {
            if (gate.onDeathShouldShow()) gate.markShown()
            clock.advanceSeconds(20)
        }

        assertEquals(8, gate.deathCount)
    }

    @Test
    fun `updateConfig adjusts thresholds dynamically`() {
        val clock = Clock()
        val gate = gateWith(clock)
        gate.updateConfig(minDeaths = 3, minIntervalMillis = 45_000L)

        assertEquals(3, gate.minDeaths)
        assertEquals(45_000L, gate.minIntervalMillis)

        assertFalse(gate.onDeathShouldShow()) // 1
        assertFalse(gate.onDeathShouldShow()) // 2
        assertTrue(gate.onDeathShouldShow())  // 3
        gate.markShown()

        clock.advanceSeconds(44)
        assertFalse(gate.onDeathShouldShow())
        clock.advanceSeconds(1) // 45s
        assertTrue(gate.onDeathShouldShow())
    }

    @Test
    fun `updateConfig clamps out of range values to safe bounds`() {
        val gate = gateWith(Clock())

        gate.updateConfig(minDeaths = 0, minIntervalMillis = 1_000L)
        assertEquals(2, gate.minDeaths)
        assertEquals(30_000L, gate.minIntervalMillis)

        gate.updateConfig(minDeaths = 999, minIntervalMillis = 9_999_999L)
        assertEquals(20, gate.minDeaths)
        assertEquals(600_000L, gate.minIntervalMillis)
    }

    @Test
    fun `negative monotonic clock crossing zero enforces interval accurately`() {
        val clock = Clock(now = -100_000L)
        val gate = gateWith(clock)
        repeat(5) { gate.onDeathShouldShow() }
        assertTrue(gate.onDeathShouldShow())
        gate.markShown()

        clock.advanceSeconds(179)
        assertFalse(gate.onDeathShouldShow())

        clock.advanceSeconds(1)
        assertTrue(gate.onDeathShouldShow())
    }

    @Test
    fun `backward clock jump does not permanently suppress interstitials`() {
        val clock = Clock(now = 300_000L)
        val gate = gateWith(clock)
        repeat(5) { gate.onDeathShouldShow() }
        assertTrue(gate.onDeathShouldShow())
        gate.markShown()

        clock.now = 100_000L
        assertTrue(gate.onDeathShouldShow())
    }
}
