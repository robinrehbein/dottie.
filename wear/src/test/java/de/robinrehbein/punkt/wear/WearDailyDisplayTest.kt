package de.robinrehbein.punkt.wear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WearDailyDisplayTest {

    @Test
    fun sameDayShowsBestAndStreak() {
        val state = WearDailyDisplay.resolve(
            storedDay = 100L,
            storedBest = 24,
            storedStreak = 5,
            today = 100L
        )
        assertEquals(WearDailyDisplay.State(bestToday = 24, streak = 5), state)
    }

    @Test
    fun nextDayResetsBestTodayAndKeepsStreak() {
        val state = WearDailyDisplay.resolve(
            storedDay = 100L,
            storedBest = 24,
            storedStreak = 5,
            today = 101L
        )
        assertEquals(WearDailyDisplay.State(bestToday = 0, streak = 5), state)
    }

    @Test
    fun multiDayGapResetsBestAndStreak() {
        val state = WearDailyDisplay.resolve(
            storedDay = 100L,
            storedBest = 24,
            storedStreak = 5,
            today = 102L
        )
        assertEquals(WearDailyDisplay.State(bestToday = 0, streak = 0), state)
    }

    @Test
    fun clockSkewAheadOfTodayResetsBestAndStreak() {
        val state = WearDailyDisplay.resolve(
            storedDay = 105L,
            storedBest = 24,
            storedStreak = 5,
            today = 100L
        )
        assertEquals(WearDailyDisplay.State(bestToday = 0, streak = 0), state)
    }

    @Test
    fun negativeStoredValuesAreClampedToZero() {
        val state = WearDailyDisplay.resolve(
            storedDay = 100L,
            storedBest = -4,
            storedStreak = -2,
            today = 100L
        )
        assertEquals(WearDailyDisplay.State(bestToday = 0, streak = 0), state)
    }

    @Test
    fun dailyRunFirstRunStartsContinuesAndResetsStreak() {
        val first = WearDailyRun.compute(
            storedDay = 0L,
            storedBest = 0,
            storedStreak = 0,
            storedBestStreak = 0,
            epochDay = 100L,
            score = 12
        )
        assertEquals(WearDailyRun.Update(writeDay = true, day = 100L, best = 12, streak = 1, bestStreak = 1), first)

        val continued = WearDailyRun.compute(
            storedDay = 100L,
            storedBest = 12,
            storedStreak = 3,
            storedBestStreak = 5,
            epochDay = 101L,
            score = 8
        )
        assertEquals(WearDailyRun.Update(writeDay = true, day = 101L, best = 8, streak = 4, bestStreak = 5), continued)

        val reset = WearDailyRun.compute(
            storedDay = 100L,
            storedBest = 12,
            storedStreak = 6,
            storedBestStreak = 6,
            epochDay = 103L,
            score = -5
        )
        assertEquals(WearDailyRun.Update(writeDay = true, day = 103L, best = 0, streak = 1, bestStreak = 6), reset)
    }

    @Test
    fun dailyRunSameDayUpdatesOnlyWhenScoreImproves() {
        assertNull(
            WearDailyRun.compute(
                storedDay = 100L,
                storedBest = 10,
                storedStreak = 2,
                storedBestStreak = 4,
                epochDay = 100L,
                score = 10
            )
        )
        assertNull(
            WearDailyRun.compute(
                storedDay = 100L,
                storedBest = 10,
                storedStreak = 2,
                storedBestStreak = 4,
                epochDay = 100L,
                score = -3
            )
        )
        val improved = WearDailyRun.compute(
            storedDay = 100L,
            storedBest = 10,
            storedStreak = 2,
            storedBestStreak = 4,
            epochDay = 100L,
            score = 15
        )
        assertEquals(WearDailyRun.Update(writeDay = false, day = 100L, best = 15, streak = 2, bestStreak = 4), improved)
    }

    @Test
    fun dailyRunBackwardClockSkewPreservesStoredDayBestAndStreak() {
        assertNull(
            WearDailyRun.compute(
                storedDay = 100L,
                storedBest = 12,
                storedStreak = 5,
                storedBestStreak = 7,
                epochDay = 99L,
                score = 30
            )
        )
    }
}
