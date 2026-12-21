package de.robinrehbein.punkt.wear

import org.junit.Assert.assertEquals
import org.junit.Test

class WearBlindTrackerTest {

    @Test
    fun locksAnglePerHitAndUpdatesOnConsecutiveBlindHitAndAfterReset() {
        val tracker = WearBlindTracker()

        assertEquals(0.8f, tracker.update(blindPoints = 1, hits = 12, currentAngle = 0.8f), 0f)
        // Subsequent frames of the same hit keep the popup anchored at the original hit angle.
        assertEquals(0.8f, tracker.update(blindPoints = 1, hits = 12, currentAngle = 1.4f), 0f)
        // A consecutive blind hit within the popup window immediately moves to the new angle.
        assertEquals(2.5f, tracker.update(blindPoints = 1, hits = 13, currentAngle = 2.5f), 0f)
        // After resetting for a new run, the same hit count must update to the new run's angle.
        tracker.reset()
        assertEquals(-1.1f, tracker.update(blindPoints = 1, hits = 13, currentAngle = -1.1f), 0f)
    }
}
