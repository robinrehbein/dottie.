package de.robinrehbein.punkt.game

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TapDebounceTest {

    @Test
    fun `ein zweiter Kontakt im selben Tap zaehlt nicht`() {
        assertFalse("gleichzeitig", countsAsOwnTap(1_000, 1_000, lastFingerStillDown = true))
        assertFalse(countsAsOwnTap(1_119, 1_000, lastFingerStillDown = true))
    }

    @Test
    fun `ein zweiter Finger nach der Sperre zaehlt, auch wenn der erste liegt`() {
        assertTrue(countsAsOwnTap(1_120, 1_000, lastFingerStillDown = true))
        assertTrue(countsAsOwnTap(9_000, 1_000, lastFingerStillDown = true))
    }

    @Test
    fun `ist der erste Finger oben, zaehlt jedes Aufsetzen sofort`() {
        assertTrue(countsAsOwnTap(1_001, 1_000, lastFingerStillDown = false))
        assertTrue("der allererste Tap", countsAsOwnTap(5, 0, lastFingerStillDown = false))
    }
}
