package de.robinrehbein.punkt.wear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test
    fun wearSubtitleLayoutSplitsLongTwistLessonsCleanlyAndFitsShortOnes() {
        val longLessons = listOf(
            "NEW: PULSE - ZONE BREATHES",
            "NEU: SPIEGEL - KEINE WENDE",
            "NEW: DRIFT - ZONE WANDERS",
            "NEU: TEMPO - AUF DAS BAND"
        )
        for (lesson in longLessons) {
            for (scale in listOf(1f, 1.15f)) {
                val narrow = wearSubtitleLayout(
                    availableWidthDp = 152f,
                    text = lesson,
                    fontScale = scale
                )
                assertTrue("Expected clean split for '$lesson' @ $scale, got '${narrow.text}'", '\n' in narrow.text)
                assertFalse("Trailing hyphen for '$lesson': '${narrow.text}'", narrow.text.substringBefore('\n').endsWith("-"))
                assertTrue("Too small for '$lesson' @ $scale: ${narrow.fontSizeSp * scale}", narrow.fontSizeSp * scale >= 11f)
            }
            val wide = wearSubtitleLayout(
                availableWidthDp = 187f,
                text = lesson,
                fontScale = 1f
            )
            assertFalse("Expected single line on 227dp for '$lesson', got '${wide.text}'", '\n' in wide.text)
        }

        for (short in listOf("NEW: CHAIN - 2 ZONES", "NEU: KETTE - 2 ZONEN")) {
            val layout = wearSubtitleLayout(availableWidthDp = 152f, text = short, fontScale = 1f)
            assertFalse("Expected single line for '$short', got '${layout.text}'", '\n' in layout.text)
        }

        for (plain in listOf("NEW RECORD!", "BOMBE = NIE TIPPEN", "YOU CAN DO BETTER.")) {
            val layout = wearSubtitleLayout(availableWidthDp = 152f, text = plain, fontScale = 1.15f)
            assertEquals(plain, layout.text)
            assertTrue("Unexpected size for '$plain': ${layout.fontSizeSp}", layout.fontSizeSp * 1.15f >= 9f)
        }

        val zeroScale = wearSubtitleLayout(availableWidthDp = 152f, text = "NEW RECORD!", fontScale = 0f)
        val nanScale = wearSubtitleLayout(availableWidthDp = 152f, text = "NEW RECORD!", fontScale = Float.NaN)
        assertEquals("NEW RECORD!", zeroScale.text)
        assertEquals("NEW RECORD!", nanScale.text)
        assertEquals(zeroScale.fontSizeSp, nanScale.fontSizeSp, 0.01f)
    }

    @Test
    fun wearRingChordWidthAndInnerLabelsFitRoundWatches() {
        assertEquals(115.2f, wearRingChordWidthDp(192f, 0.60f), 0.01f)
        assertEquals(136.2f, wearRingChordWidthDp(227f, 0.60f), 0.01f)
        assertEquals(80f, wearRingChordWidthDp(100f, 0.60f), 0.01f)

        val notYetWide = wearFitFontSp(
            availableWidthDp = wearRingChordWidthDp(227f, 0.60f),
            text = "NOCH NICHT",
            fontScale = 1.0f,
            baseSp = 20f,
            minSp = 13f
        )
        assertEquals(20f, notYetWide, 0.01f)

        val notYetNarrow = wearFitFontSp(
            availableWidthDp = wearRingChordWidthDp(192f, 0.60f),
            text = "NOCH NICHT",
            fontScale = 1.15f,
            baseSp = 20f,
            minSp = 13f
        )
        assertTrue("Expected NOCH NICHT to shrink cleanly: $notYetNarrow", notYetNarrow < 20f && notYetNarrow * 1.15f >= 13f)

        val bestNarrow = wearFitFontSp(
            availableWidthDp = wearRingChordWidthDp(192f, 0.68f) - 19f,
            text = "REKORD: 1234",
            fontScale = 1.15f,
            baseSp = 16f,
            minSp = 11f
        )
        assertTrue("Expected REKORD: 1234 to shrink cleanly: $bestNarrow", bestNarrow < 16f && bestNarrow * 1.15f >= 11f)

        val perfectWide = wearFitFontSp(
            availableWidthDp = wearRingChordWidthDp(227f, 0.62f),
            text = "PERFEKT! +10",
            fontScale = 1.0f,
            baseSp = 15f,
            minSp = 11f
        )
        assertEquals(15f, perfectWide, 0.01f)

        val perfectNarrow = wearFitFontSp(
            availableWidthDp = wearRingChordWidthDp(192f, 0.62f),
            text = "PERFEKT! +10",
            fontScale = 1.5f,
            baseSp = 15f,
            minSp = 11f
        )
        assertTrue("Expected PERFEKT! +10 >= 11sp visual: $perfectNarrow", perfectNarrow * 1.5f >= 11f)

        val causeWide = wearFitFontSp(
            availableWidthDp = wearRingChordWidthDp(227f, 0.62f),
            text = "TOO EARLY",
            fontScale = 1.0f,
            baseSp = 16f,
            minSp = 11f
        )
        assertEquals(16f, causeWide, 0.01f)

        val causeNarrow = wearFitFontSp(
            availableWidthDp = wearRingChordWidthDp(192f, 0.62f),
            text = "TOO EARLY",
            fontScale = 1.5f,
            baseSp = 16f,
            minSp = 11f
        )
        assertTrue("Expected TOO EARLY >= 11sp visual: $causeNarrow", causeNarrow * 1.5f >= 11f)
    }
}
