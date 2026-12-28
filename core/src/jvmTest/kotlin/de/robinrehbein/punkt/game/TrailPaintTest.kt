package de.robinrehbein.punkt.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrailPaintTest {

    @Test
    fun `KEINE ist immer offen, alle anderen genau an ihrer Schwelle`() {
        val empty = SkinStats(0, 0, 0)
        assertTrue(TrailPaint.isUnlocked(TrailId.KEINE, empty))
        TrailId.entries.filter { it != TrailId.KEINE }.forEach {
            assertFalse("$it darf leer nicht offen sein", TrailPaint.isUnlocked(it, empty))
        }
        assertEquals(1, TrailPaint.unlockedCount(empty))

        val max = SkinStats(
            bestScore = 999,
            bestPerfectStreak = 99,
            bestDailyStreak = 99,
            runCount = 9_999,
            totalScore = 999_999,
            daysPlayed = 365,
            monthsPlayed = 12,
            totalPerfects = 9_999,
            totalBlindHits = 999,
            dailyRuns = 365
        )
        assertEquals(TrailId.entries.size, TrailPaint.unlockedCount(max))
    }

    @Test
    fun `fromName faellt auf KEINE zurueck`() {
        TrailId.entries.forEach { assertEquals(it, TrailPaint.fromName(it.name)) }
        assertEquals(TrailId.KEINE, TrailPaint.fromName(null))
        assertEquals(TrailId.KEINE, TrailPaint.fromName("UNBEKANNT"))
    }
}
