package de.robinrehbein.punkt.wear

import de.robinrehbein.punkt.game.GamePhase
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
    fun jokerBridgesMissedDayOnTheWatchAndNamesTheDay() {
        val bridged = WearDailyRun.compute(
            storedDay = 100L,
            storedBest = 12,
            storedStreak = 6,
            storedBestStreak = 6,
            epochDay = 102L,
            score = 9,
            jokers = 1
        )
        assertEquals(
            WearDailyRun.Update(
                writeDay = true,
                day = 102L,
                best = 9,
                streak = 7,
                bestStreak = 7,
                bridgedDays = setOf(101L)
            ),
            bridged
        )

        // Zwei verpasste Tage, ein Joker: Die Serie reißt, der Joker bleibt.
        val broken = WearDailyRun.compute(
            storedDay = 100L,
            storedBest = 12,
            storedStreak = 6,
            storedBestStreak = 6,
            epochDay = 103L,
            score = 9,
            jokers = 1
        )
        assertEquals(1, broken?.streak)
        assertEquals(emptySet<Long>(), broken?.bridgedDays)
    }

    @Test
    fun displayedStreakStaysAliveWhileJokersCoverTheGap() {
        fun streak(today: Long, jokers: Int) = WearDailyDisplay.resolve(
            storedDay = 100L,
            storedBest = 24,
            storedStreak = 5,
            today = today,
            jokers = jokers
        ).streak
        assertEquals(5, streak(today = 102L, jokers = 1))
        assertEquals(0, streak(today = 103L, jokers = 1))
        assertEquals(5, streak(today = 103L, jokers = 2))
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

    @Test
    fun clockTrackerInitializesOnceAndThrottlesWithinInterval() {
        val tracker = WearClockTracker(refreshIntervalMs = 60_000L)
        var reads = 0
        val stamp1 = LocalDateTime.of(2026, 6, 15, 14, 30)
        val stamp2 = LocalDateTime.of(2026, 6, 15, 15, 0)

        assertFalse(tracker.refreshIfNeeded(nowElapsedMs = 5_000L, force = false) { reads++; stamp1 })
        assertEquals(1, reads)
        assertEquals(14, tracker.hour)
        assertEquals(6, tracker.month)
        assertEquals(LocalDate.of(2026, 6, 15).toEpochDay(), tracker.epochDay)

        assertFalse(tracker.refreshIfNeeded(nowElapsedMs = 64_999L, force = false) { reads++; stamp2 })
        assertEquals(1, reads)

        assertFalse(tracker.refreshIfNeeded(nowElapsedMs = 64_999L, force = true) { reads++; stamp2 })
        assertEquals(2, reads)
        assertEquals(15, tracker.hour)

        assertFalse(tracker.refreshIfNeeded(nowElapsedMs = 124_999L, force = false) { reads++; stamp2 })
        assertEquals(3, reads)
    }

    @Test
    fun clockTrackerSignalsMidnightRolloverAndClearsStaleDailyDisplay() {
        val tracker = WearClockTracker(refreshIntervalMs = 60_000L)
        val day1 = LocalDate.of(2026, 6, 15).toEpochDay()
        val day2 = LocalDate.of(2026, 6, 16).toEpochDay()
        val day3 = LocalDate.of(2026, 6, 17).toEpochDay()

        assertFalse(tracker.refreshIfNeeded(nowElapsedMs = 1_000L, force = true) {
            LocalDateTime.of(2026, 6, 15, 23, 59)
        })
        assertEquals(
            WearDailyDisplay.State(bestToday = 19, streak = 4),
            WearDailyDisplay.resolve(storedDay = day1, storedBest = 19, storedStreak = 4, today = tracker.epochDay)
        )

        assertTrue(tracker.refreshIfNeeded(nowElapsedMs = 61_000L, force = false) {
            LocalDateTime.of(2026, 6, 16, 0, 0)
        })
        assertEquals(0, tracker.hour)
        assertEquals(day2, tracker.epochDay)
        assertEquals(
            WearDailyDisplay.State(bestToday = 0, streak = 4),
            WearDailyDisplay.resolve(storedDay = day1, storedBest = 19, storedStreak = 4, today = tracker.epochDay)
        )

        assertTrue(tracker.refreshIfNeeded(nowElapsedMs = 121_000L, force = false) {
            LocalDateTime.of(2026, 6, 17, 0, 0)
        })
        assertEquals(day3, tracker.epochDay)
        assertEquals(
            WearDailyDisplay.State(bestToday = 0, streak = 0),
            WearDailyDisplay.resolve(storedDay = day1, storedBest = 19, storedStreak = 4, today = tracker.epochDay)
        )
    }

    @Test
    fun clockTrackerRefreshesIfElapsedClockMovesBackwards() {
        val tracker = WearClockTracker(refreshIntervalMs = 60_000L)
        var reads = 0
        assertFalse(tracker.refreshIfNeeded(nowElapsedMs = 100_000L, force = false) {
            reads++; LocalDateTime.of(2026, 6, 15, 10, 0)
        })
        assertEquals(1, reads)

        assertFalse(tracker.refreshIfNeeded(nowElapsedMs = 50_000L, force = false) {
            reads++; LocalDateTime.of(2026, 6, 15, 11, 0)
        })
        assertEquals(2, reads)
        assertEquals(11, tracker.hour)
    }

    @Test
    fun clockTrackerPollsOnlyInReadyAndOverAndMidnightRunKeepsRunDayDisplay() {
        assertTrue(WearClockTracker.shouldPoll(GamePhase.READY))
        assertTrue(WearClockTracker.shouldPoll(GamePhase.OVER))
        assertFalse(WearClockTracker.shouldPoll(GamePhase.RUNNING))
        assertFalse(WearClockTracker.shouldPoll(GamePhase.DYING))

        val day1 = LocalDate.of(2026, 6, 15).toEpochDay()
        val day2 = LocalDate.of(2026, 6, 16).toEpochDay()
        assertEquals(
            WearDailyDisplay.State(bestToday = 19, streak = 4),
            WearDailyDisplay.resolve(storedDay = day1, storedBest = 19, storedStreak = 4, today = day1)
        )
        assertEquals(
            WearDailyDisplay.State(bestToday = 0, streak = 4),
            WearDailyDisplay.resolve(storedDay = day1, storedBest = 19, storedStreak = 4, today = day2)
        )
    }

    @Test
    fun displayEpochDayPreservesRunDayOnlyInOverDailyMode() {
        val day1 = LocalDate.of(2026, 6, 15).toEpochDay()
        val day3 = LocalDate.of(2026, 6, 17).toEpochDay()

        assertEquals(day1, WearDailyDisplay.displayEpochDay(GamePhase.OVER, dailyMode = true, runEpochDay = day1, currentEpochDay = day3))
        assertEquals(day3, WearDailyDisplay.displayEpochDay(GamePhase.OVER, dailyMode = false, runEpochDay = day1, currentEpochDay = day3))
        assertEquals(day3, WearDailyDisplay.displayEpochDay(GamePhase.READY, dailyMode = true, runEpochDay = day1, currentEpochDay = day3))
        assertEquals(day3, WearDailyDisplay.displayEpochDay(GamePhase.RUNNING, dailyMode = true, runEpochDay = day1, currentEpochDay = day3))
        assertEquals(day3, WearDailyDisplay.displayEpochDay(GamePhase.DYING, dailyMode = true, runEpochDay = day1, currentEpochDay = day3))
        assertEquals(day3, WearDailyDisplay.displayEpochDay(GamePhase.OVER, dailyMode = true, runEpochDay = 0L, currentEpochDay = day3))
        assertEquals(day3, WearDailyDisplay.displayEpochDay(GamePhase.OVER, dailyMode = true, runEpochDay = -5L, currentEpochDay = day3))

        val effectiveDay = WearDailyDisplay.displayEpochDay(GamePhase.OVER, dailyMode = true, runEpochDay = day1, currentEpochDay = day3)
        assertEquals(
            WearDailyDisplay.State(bestToday = 19, streak = 4),
            WearDailyDisplay.resolve(storedDay = day1, storedBest = 19, storedStreak = 4, today = effectiveDay)
        )
        assertEquals(
            WearDailyDisplay.State(bestToday = 0, streak = 0),
            WearDailyDisplay.resolve(storedDay = day1, storedBest = 19, storedStreak = 4, today = day3)
        )
    }
}
