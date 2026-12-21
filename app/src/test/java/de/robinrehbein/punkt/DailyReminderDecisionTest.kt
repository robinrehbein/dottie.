package de.robinrehbein.punkt

import android.content.Intent
import de.robinrehbein.punkt.notify.DailyReminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Wann welche Erinnerung kommt (ab v2.36): 18 Uhr immer, solange die
 * Daily offen ist; 21 Uhr nur, wenn eine echte Serie auf dem Spiel steht.
 */
class DailyReminderDecisionTest {

    @Test
    fun `heute schon gespielt heisst nie erinnern`() {
        assertNull(DailyReminder.decide("daily", playedToday = true, streakAlive = 9))
        assertNull(DailyReminder.decide("risk", playedToday = true, streakAlive = 9))
    }

    @Test
    fun `um 18 Uhr immer, auch ohne Serie`() {
        assertEquals("daily", DailyReminder.decide("daily", playedToday = false, streakAlive = 0))
        assertEquals("daily", DailyReminder.decide("daily", playedToday = false, streakAlive = 5))
    }

    @Test
    fun `um 21 Uhr nur fuer eine Serie ab drei Tagen`() {
        assertNull(DailyReminder.decide("risk", playedToday = false, streakAlive = 0))
        assertNull(DailyReminder.decide("risk", playedToday = false, streakAlive = DailyReminder.RISK_MIN_STREAK - 1))
        assertEquals("risk", DailyReminder.decide("risk", playedToday = false, streakAlive = DailyReminder.RISK_MIN_STREAK))
    }

    @Test
    fun `computeReminderDelayMinutes beruecksichtigt Tageswechsel Minimum und Sommerzeit`() {
        val berlin = ZoneId.of("Europe/Berlin")
        val target = LocalTime.of(18, 0)

        val sameDay = ZonedDateTime.of(2026, 6, 15, 14, 30, 0, 0, berlin)
        assertEquals(210L, DailyReminder.computeReminderDelayMinutes(sameDay, target))

        val exactTarget = ZonedDateTime.of(2026, 6, 15, 18, 0, 0, 0, berlin)
        assertEquals(1440L, DailyReminder.computeReminderDelayMinutes(exactTarget, target))

        val subMinute = ZonedDateTime.of(2026, 6, 15, 17, 59, 40, 0, berlin)
        assertEquals(1L, DailyReminder.computeReminderDelayMinutes(subMinute, target))

        // Sommerzeit-Umstellung (2026-03-29: 23h-Tag in Europe/Berlin): 22:00 -> 18:00 = 19h.
        val springForward = ZonedDateTime.of(2026, 3, 28, 22, 0, 0, 0, berlin)
        assertEquals(1140L, DailyReminder.computeReminderDelayMinutes(springForward, target))

        // Winterzeit-Umstellung (2026-10-25: 25h-Tag in Europe/Berlin): 22:00 -> 18:00 = 21h.
        val fallBack = ZonedDateTime.of(2026, 10, 24, 22, 0, 0, 0, berlin)
        assertEquals(1260L, DailyReminder.computeReminderDelayMinutes(fallBack, target))
    }

    @Test
    fun `reminderLaunchFlags enthaelt SINGLE_TOP fuer Warmstart`() {
        val flags = DailyReminder.reminderLaunchFlags()
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, flags and Intent.FLAG_ACTIVITY_NEW_TASK)
        assertEquals(Intent.FLAG_ACTIVITY_CLEAR_TOP, flags and Intent.FLAG_ACTIVITY_CLEAR_TOP)
        assertEquals(Intent.FLAG_ACTIVITY_SINGLE_TOP, flags and Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }

    @Test
    fun `extractReminderKind filtert Wiederherstellung und Leerwerte`() {
        assertEquals("daily", extractReminderKind("daily", restored = false))
        assertEquals("risk", extractReminderKind(" risk ", restored = false))
        assertNull(extractReminderKind(null, restored = false))
        assertNull(extractReminderKind("", restored = false))
        assertNull(extractReminderKind("   ", restored = false))
        assertNull(extractReminderKind("daily", restored = true))
        assertNull(extractReminderKind("risk", restored = true))
    }
}
