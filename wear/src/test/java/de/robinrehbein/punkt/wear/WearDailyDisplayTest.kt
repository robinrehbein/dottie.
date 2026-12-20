package de.robinrehbein.punkt.wear

import org.junit.Assert.assertEquals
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
}
