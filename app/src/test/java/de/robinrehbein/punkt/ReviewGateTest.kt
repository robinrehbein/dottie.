package de.robinrehbein.punkt

import de.robinrehbein.punkt.review.ReviewGate
import de.robinrehbein.punkt.review.ReviewManager
import de.robinrehbein.punkt.ui.data.KeyValueEditor
import de.robinrehbein.punkt.ui.data.KeyValueStore
import de.robinrehbein.punkt.ui.screens.shouldRequestReviewAfterRun
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewGateTest {

    private class Clock(var now: Long = 1_000_000L) {
        fun advanceDays(days: Long) {
            now += days * 24L * 60L * 60L * 1000L
        }
    }

    private class MemoryStore : KeyValueStore {
        private val data = mutableMapOf<String, Any>()

        override fun int(key: String, fallback: Int): Int = (data[key] as? Int) ?: fallback
        override fun long(key: String, fallback: Long): Long = (data[key] as? Long) ?: fallback
        override fun boolean(key: String, fallback: Boolean): Boolean =
            (data[key] as? Boolean) ?: fallback

        override fun string(key: String): String? = data[key] as? String

        override fun edit(block: KeyValueEditor.() -> Unit) {
            object : KeyValueEditor {
                override fun putInt(key: String, value: Int) { data[key] = value }
                override fun putLong(key: String, value: Long) { data[key] = value }
                override fun putBoolean(key: String, value: Boolean) { data[key] = value }
                override fun putString(key: String, value: String) { data[key] = value }
                override fun remove(key: String) { data.remove(key) }
            }.block()
        }
    }

    @Test
    fun `early runs under five are blocked even on high record and streak`() {
        val gate = ReviewGate(MemoryStore()) { 1_000_000L }

        repeat(4) { idx ->
            assertNull(
                gate.evaluate(
                    score = 40,
                    newRecord = true,
                    dailyStreak = 5,
                    runCount = idx + 1
                )
            )
        }
    }

    @Test
    fun `record below minimum score is blocked`() {
        val gate = ReviewGate(MemoryStore()) { 1_000_000L }

        assertNull(
            gate.evaluate(
                score = 14,
                newRecord = true,
                dailyStreak = 1,
                runCount = 5
            )
        )
        assertNull(
            gate.evaluate(
                score = 25,
                newRecord = false,
                dailyStreak = 1,
                runCount = 10
            )
        )
    }

    @Test
    fun `new record at or above fifteen triggers record reason`() {
        val gate = ReviewGate(MemoryStore()) { 1_000_000L }

        assertEquals(
            ReviewGate.TRIGGER_RECORD,
            gate.evaluate(
                score = 15,
                newRecord = true,
                dailyStreak = 0,
                runCount = 5
            )
        )
    }

    @Test
    fun `daily streak of two or more triggers daily_streak reason`() {
        val gate = ReviewGate(MemoryStore()) { 1_000_000L }

        assertEquals(
            ReviewGate.TRIGGER_DAILY_STREAK,
            gate.evaluate(
                score = 3,
                newRecord = false,
                dailyStreak = 2,
                runCount = 5
            )
        )
    }

    @Test
    fun `thirty day cooldown blocks earlier requests and allows at boundary`() {
        val clock = Clock(now = 0L)
        val gate = ReviewGate(MemoryStore()) { clock.now }

        assertEquals(
            ReviewGate.TRIGGER_RECORD,
            gate.evaluate(score = 20, newRecord = true, dailyStreak = 0, runCount = 5)
        )
        gate.markRequested()

        clock.advanceDays(29)
        assertNull(gate.evaluate(score = 30, newRecord = true, dailyStreak = 3, runCount = 20))

        clock.now += 24L * 60L * 60L * 1000L - 1L
        assertNull(gate.evaluate(score = 30, newRecord = true, dailyStreak = 3, runCount = 20))

        clock.now += 1L // genau 30 Tage
        assertEquals(
            ReviewGate.TRIGGER_RECORD,
            gate.evaluate(score = 30, newRecord = true, dailyStreak = 3, runCount = 20)
        )
    }

    @Test
    fun `max three requests per installation are enforced`() {
        val clock = Clock(now = 1_000L)
        val store = MemoryStore()
        val gate = ReviewGate(store) { clock.now }

        repeat(3) {
            assertEquals(
                ReviewGate.TRIGGER_DAILY_STREAK,
                gate.evaluate(score = 5, newRecord = false, dailyStreak = 2, runCount = 10)
            )
            gate.markRequested()
            clock.advanceDays(31)
        }

        // Nach dem 3. Mal auch nach langem Cooldown und neuem Rekord gesperrt.
        clock.advanceDays(365)
        assertNull(
            gate.evaluate(score = 99, newRecord = true, dailyStreak = 10, runCount = 100)
        )
        assertEquals(3, gate.requestCount)
    }

    @Test
    fun `reviewManager without activity is safe no-op`() {
        val store = MemoryStore()
        val gate = ReviewGate(store) { 1_000_000L }
        var called = false
        val manager = ReviewManager(
            activity = null,
            prefs = store,
            onReviewRequested = { called = true },
            gate = gate
        )

        manager.onRunMilestone(score = 40, newRecord = true, dailyStreak = 5, runCount = 10)

        assertFalse(called)
        assertEquals(0, gate.requestCount)
    }

    @Test
    fun `small backward clock adjustment keeps cooldown while far-future timestamp recovers`() {
        val clock = Clock(now = 100L * 24L * 60L * 60L * 1000L)
        val gate = ReviewGate(MemoryStore()) { clock.now }

        assertEquals(
            ReviewGate.TRIGGER_RECORD,
            gate.evaluate(score = 20, newRecord = true, dailyStreak = 0, runCount = 5)
        )
        gate.markRequested()

        // 2 Stunden zurück (DST/NTP): Cooldown greift weiterhin.
        clock.now -= 2L * 60L * 60L * 1000L
        assertNull(gate.evaluate(score = 30, newRecord = true, dailyStreak = 3, runCount = 10))

        // Mehr als 30 Tage vor dem gespeicherten Zeitstempel: kein dauerhaftes Aussperren.
        clock.now -= 30L * 24L * 60L * 60L * 1000L
        assertEquals(
            ReviewGate.TRIGGER_RECORD,
            gate.evaluate(score = 30, newRecord = true, dailyStreak = 3, runCount = 10)
        )
    }

    @Test
    fun `reviewManager release blocks future attempts`() {
        val store = MemoryStore()
        val gate = ReviewGate(store) { 1_000_000L }
        var called = false
        val manager = ReviewManager(
            activity = null,
            prefs = store,
            onReviewRequested = { called = true },
            gate = gate
        )

        assertTrue(manager.canAttempt(hasLiveActivity = true))
        assertFalse(manager.canAttempt(hasLiveActivity = false))

        manager.release()

        assertFalse(manager.canAttempt(hasLiveActivity = true))
        manager.onRunMilestone(score = 40, newRecord = true, dailyStreak = 5, runCount = 10)
        assertFalse(called)
        assertEquals(0, gate.requestCount)
    }

    @Test
    fun `review request is skipped while interstitial ad is showing`() {
        assertTrue(shouldRequestReviewAfterRun(interstitialShowing = false))
        assertFalse(shouldRequestReviewAfterRun(interstitialShowing = true))
    }
}
