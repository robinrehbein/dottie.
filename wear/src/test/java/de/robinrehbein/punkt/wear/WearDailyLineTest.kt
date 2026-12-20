package de.robinrehbein.punkt.wear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    @Test
    fun topBannerHorizontalInsetClearsRoundBezel() {
        assertEquals(20f, wearTopBannerHorizontalInsetDp(100f), 0.01f)
        assertEquals(28.8f, wearTopBannerHorizontalInsetDp(192f), 0.01f)
        assertEquals(34.05f, wearTopBannerHorizontalInsetDp(227f), 0.01f)
    }

    @Test
    fun wearFitFontSpKeepsStandardAndShrinksNarrowLabelsSafely() {
        assertEquals(14f, wearFitFontSp(availableWidthDp = 200f, text = "TODAY: 9", fontScale = 1f, baseSp = 14f, minSp = 9.5f), 0.01f)
        val narrowDaily = wearFitFontSp(
            availableWidthDp = 160f,
            text = "TODAY: 99  ·  STREAK: 14",
            fontScale = 1.15f,
            baseSp = 14f,
            minSp = 9.5f
        )
        assertTrue("Unexpected narrowDaily: $narrowDaily", narrowDaily < 14f && narrowDaily * 1.15f >= 9.5f)

        val banner192 = wearFitFontSp(
            availableWidthDp = 192f - 2f * wearTopBannerHorizontalInsetDp(192f),
            text = "REKORD GEKNACKT!",
            fontScale = 1.1f,
            baseSp = 14f,
            minSp = 9.5f,
            maxScale = 1.1f
        )
        assertTrue("Unexpected banner192: $banner192", banner192 < 14f && banner192 * 1.1f >= 9.5f)

        assertEquals(14f, wearFitFontSp(availableWidthDp = 200f, text = "TODAY: 9", fontScale = 0f, baseSp = 14f, minSp = 9.5f), 0.01f)
        assertEquals(14f, wearFitFontSp(availableWidthDp = 200f, text = "TODAY: 9", fontScale = Float.NaN, baseSp = 14f, minSp = 9.5f), 0.01f)
    }
}
