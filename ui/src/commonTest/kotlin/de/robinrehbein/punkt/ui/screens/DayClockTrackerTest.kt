package de.robinrehbein.punkt.ui.screens

import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.ui.data.DeviceCalendar
import kotlin.test.Test
import kotlin.test.assertEquals

class DayClockTrackerTest {

    private val interval = 60_000_000_000L
    private val base = DeviceCalendar(epochDay = 20_000L, month = 6, year = 2026, hour = 23)

    @Test
    fun firstPollAnchorsWithoutReadingCalendar() {
        val tracker = DayClockTracker(base, interval)
        var reads = 0
        val change = tracker.poll(nowNanos = 1_000L) {
            reads++
            base.copy(epochDay = 20_001L, hour = 0)
        }
        assertEquals(DayClockChange.NONE, change)
        assertEquals(0, reads)
        assertEquals(base, tracker.calendar)
    }

    @Test
    fun pollsWithinIntervalSkipCalendarRead() {
        val tracker = DayClockTracker(base, interval)
        var reads = 0
        tracker.poll(1_000L) { reads++; base }
        val change = tracker.poll(1_000L + interval - 1L) {
            reads++
            base.copy(hour = 0, epochDay = 20_001L)
        }
        assertEquals(DayClockChange.NONE, change)
        assertEquals(0, reads)
    }

    @Test
    fun detectsHourMonthYearAndDayTransitions() {
        val tracker = DayClockTracker(base, interval)
        tracker.poll(0L) { base }

        var next = base
        assertEquals(DayClockChange.NONE, tracker.poll(interval) { next })

        next = base.copy(hour = 22)
        assertEquals(DayClockChange.CLOCK, tracker.poll(interval * 2) { next })
        assertEquals(next, tracker.calendar)

        next = base.copy(hour = 22, month = 7)
        assertEquals(DayClockChange.CLOCK, tracker.poll(interval * 3) { next })
        assertEquals(next, tracker.calendar)

        next = base.copy(hour = 22, month = 7, year = 2027)
        assertEquals(DayClockChange.CLOCK, tracker.poll(interval * 4) { next })
        assertEquals(next, tracker.calendar)

        next = DeviceCalendar(epochDay = 20_001L, month = 7, year = 2027, hour = 0)
        assertEquals(DayClockChange.DAY, tracker.poll(interval * 5) { next })
        assertEquals(next, tracker.calendar)
    }

    @Test
    fun syncReanchorsAndSuppressesStaleDiff() {
        val tracker = DayClockTracker(base, interval)
        tracker.poll(0L) { base }
        val updated = DeviceCalendar(epochDay = 20_001L, month = 6, year = 2026, hour = 0)
        tracker.sync(updated)

        var reads = 0
        assertEquals(DayClockChange.NONE, tracker.poll(interval * 2) { reads++; updated })
        assertEquals(0, reads)
        assertEquals(updated, tracker.calendar)

        assertEquals(DayClockChange.NONE, tracker.poll(interval * 3) { reads++; updated })
        assertEquals(1, reads)
    }

    @Test
    fun negativeElapsedDeltaTriggersRefreshInsteadOfStalling() {
        val tracker = DayClockTracker(base, interval)
        tracker.poll(500_000_000_000L) { base }
        val afterMidnight = DeviceCalendar(epochDay = 20_001L, month = 6, year = 2026, hour = 0)
        val change = tracker.poll(100L) { afterMidnight }
        assertEquals(DayClockChange.DAY, change)
        assertEquals(afterMidnight, tracker.calendar)
    }

    @Test
    fun resolveCollectionClockUsesValidOverridesAndFallsBackOnInvalidValues() {
        val fallback = 14 to 8
        assertEquals(23 to 12, resolveCollectionClock(hour = 23, month = 12, fallback = fallback))
        assertEquals(0 to 1, resolveCollectionClock(hour = 0, month = 1, fallback = fallback))
        assertEquals(14 to 8, resolveCollectionClock(hour = -1, month = 0, fallback = fallback))
        assertEquals(14 to 8, resolveCollectionClock(hour = 24, month = 13, fallback = fallback))
        assertEquals(5 to 8, resolveCollectionClock(hour = 5, month = 0, fallback = fallback))
        assertEquals(14 to 3, resolveCollectionClock(hour = 99, month = 3, fallback = fallback))
    }

    @Test
    fun dailyDisplayEpochDayPreservesRunDayOnlyForFinishedDailyRuns() {
        val runDay = 20_000L
        val nextDay = 20_002L
        assertEquals(runDay, dailyDisplayEpochDay(GamePhase.OVER, dailyMode = true, runEpochDay = runDay, currentEpochDay = nextDay))
        assertEquals(nextDay, dailyDisplayEpochDay(GamePhase.OVER, dailyMode = false, runEpochDay = runDay, currentEpochDay = nextDay))
        assertEquals(nextDay, dailyDisplayEpochDay(GamePhase.READY, dailyMode = true, runEpochDay = runDay, currentEpochDay = nextDay))
        assertEquals(nextDay, dailyDisplayEpochDay(GamePhase.RUNNING, dailyMode = true, runEpochDay = runDay, currentEpochDay = nextDay))
        assertEquals(nextDay, dailyDisplayEpochDay(GamePhase.DYING, dailyMode = true, runEpochDay = runDay, currentEpochDay = nextDay))
        assertEquals(nextDay, dailyDisplayEpochDay(GamePhase.OVER, dailyMode = true, runEpochDay = 0L, currentEpochDay = nextDay))
        assertEquals(nextDay, dailyDisplayEpochDay(GamePhase.OVER, dailyMode = true, runEpochDay = -1L, currentEpochDay = nextDay))
    }
}
