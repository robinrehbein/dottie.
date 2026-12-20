package de.robinrehbein.punkt.wear

import org.junit.Assert.assertEquals
import org.junit.Test

class WearDailyLineTest {

    @Test
    fun joinsTodayAndStreakWhenBothPresent() {
        assertEquals("TODAY: 12  ·  STREAK: 4", formatWearDailyLine("TODAY: 12", "STREAK: 4"))
    }

    @Test
    fun returnsTodayOnlyWhenStreakMissing() {
        assertEquals("TODAY: 12", formatWearDailyLine("TODAY: 12", null))
    }

    @Test
    fun returnsStreakOnlyWhenTodayMissing() {
        assertEquals("STREAK: 4", formatWearDailyLine(null, "STREAK: 4"))
    }

    @Test
    fun returnsEmptyWhenBothMissing() {
        assertEquals("", formatWearDailyLine(null, null))
    }
}
