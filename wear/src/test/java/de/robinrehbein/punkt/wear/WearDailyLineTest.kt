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
            "NEU: TEMPO - SCHNELL/LANGSAM"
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

    @Test
    fun wearOverPanelAndLineHeightStayCompactOnSmallWatches() {
        assertEquals(13.8f, wearLineHeightSp(12f), 0.01f)
        assertEquals(110.24f, wearOverPanelInnerWidthDp(192f), 0.01f)
        assertEquals(135.44f, wearOverPanelInnerWidthDp(227f), 0.01f)
        assertEquals(72f, wearOverPanelInnerWidthDp(100f), 0.01f)

        val fontScale = 1.35f
        val inner = wearOverPanelInnerWidthDp(192f)
        val scoreSp = clampedWearFontSp(34f, fontScale, maxScale = 1.1f)
        val causeSp = wearFitFontSp(inner, "VERPASST", fontScale, baseSp = 12f, minSp = 9.5f)
        val medalSp = wearFitFontSp((inner - 19f).coerceAtLeast(54f), "PLATINUM", fontScale, baseSp = 12f, minSp = 9.5f)
        val bestSp = wearFitFontSp(inner, "REKORD: 12345", fontScale, baseSp = 15f, minSp = 10f)
        val lesson = wearSubtitleLayout(192f - 40f, "NEU: SPIEGEL - KEINE WENDE", fontScale)
        val dailySp = wearFitFontSp(192f - 40f, "TODAY: 99  ·  STREAK: 14", fontScale, baseSp = 12f, minSp = 9f)
        val tapSp = clampedWearFontSp(16f, fontScale, maxScale = 1.15f)

        assertTrue("cause visual >= 9.5sp: ${causeSp * fontScale}", causeSp * fontScale >= 9.5f)
        assertTrue("medal visual >= 9.5sp: ${medalSp * fontScale}", medalSp * fontScale >= 9.5f)
        assertTrue("best visual >= 10sp: ${bestSp * fontScale}", bestSp * fontScale >= 10f)

        val totalLineHeightDp = (
            wearLineHeightSp(scoreSp) +
                wearLineHeightSp(causeSp) +
                wearLineHeightSp(medalSp) +
                wearLineHeightSp(bestSp) +
                2f * wearLineHeightSp(lesson.fontSizeSp) +
                wearLineHeightSp(dailySp) +
                wearLineHeightSp(tapSp)
            ) * fontScale
        assertTrue(
            "Expected stacked WearOverOverlay text height < 162dp at 1.35x (down from ~230dp), got $totalLineHeightDp",
            totalLineHeightDp < 162f
        )
    }

    @Test
    fun wearModeHalfAndPickerRowAndChordDailyLineFitSmallWatches() {
        for (label in listOf("CLASSIC", "KLASSIK", "DAILY")) {
            for (scale in listOf(1.0f, 1.35f)) {
                val sizeSp = wearModeHalfFontSp(label, scale)
                assertTrue("Mode half '$label' @ $scale below 8.5sp visual: ${sizeSp * scale}", sizeSp * scale >= 8.5f)
                assertTrue(
                    "Mode half '$label' @ $scale lineHeight too tall: ${wearLineHeightSp(sizeSp) * scale}",
                    wearLineHeightSp(sizeSp) * scale < 18f
                )
            }
            val zeroSp = wearModeHalfFontSp(label, 0f)
            val nanSp = wearModeHalfFontSp(label, Float.NaN)
            assertEquals(zeroSp, nanSp, 0.01f)
            assertEquals(wearModeHalfFontSp(label, 1.0f), zeroSp, 0.01f)
        }

        assertEquals(14f, wearPickerRowFontSp(112f, "MINZE", 1.0f), 0.01f)
        val longPickerSp = wearPickerRowFontSp(88f, "ZUCKERSTANGE", 1.35f)
        val maxPickerSp = clampedWearFontSp(14f, 1.35f)
        assertTrue(
            "Expected ZUCKERSTANGE at 88dp to shrink cleanly below $maxPickerSp, got $longPickerSp",
            longPickerSp < maxPickerSp && longPickerSp * 1.35f >= 9.5f
        )

        assertEquals(134.4f, wearRingChordWidthDp(192f, 0.70f), 0.01f)
        val chordDailySp = wearFitFontSp(
            availableWidthDp = wearRingChordWidthDp(192f, 0.70f),
            text = "TODAY: 99  ·  STREAK: 14",
            fontScale = 1.35f,
            baseSp = 14f,
            minSp = 9.5f
        )
        assertTrue(
            "Expected chord daily line to shrink cleanly and stay >= 9.5sp visual: $chordDailySp",
            chordDailySp < clampedWearFontSp(14f, 1.35f) && chordDailySp * 1.35f >= 9.5f
        )
    }

    @Test
    fun wearOverLayoutMetricsFitsRoundBezelAcrossWatchSizesAndFontScales() {
        val scenarios = listOf(
            Triple("Classic+medal+1L", 1, false),
            Triple("Daily+medal+1L", 1, true),
            Triple("Daily+medal+2L", 2, true)
        )
        for (diameter in listOf(192f, 213f, 227f)) {
            for (scale in listOf(1.0f, 1.15f, 1.35f)) {
                for ((name, subtitleLines, hasDaily) in scenarios) {
                    val metrics = wearOverLayoutMetrics(
                        overlayWidthDp = diameter,
                        overlayHeightDp = diameter,
                        fontScale = scale,
                        hasCause = true,
                        hasMedal = true,
                        hasSubtitle = true,
                        subtitleLines = subtitleLines,
                        hasDailyLine = hasDaily
                    )
                    assertTrue(
                        "$diameter @ $scale $name exceeds round bezel chord: ${metrics.estimatedHeightDp} > ${metrics.maxChordHeightDp}",
                        metrics.estimatedHeightDp <= metrics.maxChordHeightDp
                    )
                    for (label in listOf("KLASSIK", "CLASSIC")) {
                        val visual = wearModeHalfFontSp(label, scale, metrics.modeHalfDp) * scale
                        assertTrue(
                            "$diameter @ $scale $name mode '$label' below 8.5sp visual: $visual",
                            visual >= 8.5f
                        )
                    }
                }
            }
        }

        val largeClassic = wearOverLayoutMetrics(
            overlayWidthDp = 227f,
            overlayHeightDp = 227f,
            fontScale = 1.0f,
            hasCause = true,
            hasMedal = true,
            hasSubtitle = true,
            subtitleLines = 1,
            hasDailyLine = false
        )
        assertEquals(34f, largeClassic.scoreBaseSp, 0.01f)
        assertEquals(56f, largeClassic.modeHalfDp, 0.01f)

        assertEquals(0f, wearRoundChordMaxHeightDp(0f, 100f), 0.01f)
        assertEquals(0f, wearRoundChordMaxHeightDp(-10f, 100f), 0.01f)
        assertEquals(0f, wearRoundChordMaxHeightDp(Float.NaN, 100f), 0.01f)
        assertEquals(0f, wearRoundChordMaxHeightDp(192f, Float.POSITIVE_INFINITY), 0.01f)
        assertEquals(0f, wearRoundChordMaxHeightDp(192f, 200f), 0.01f)

        for (bad in listOf(0f, -10f, Float.NaN, Float.POSITIVE_INFINITY)) {
            val metrics = wearOverLayoutMetrics(
                overlayWidthDp = bad,
                overlayHeightDp = bad,
                fontScale = bad,
                hasCause = true,
                hasMedal = true,
                hasSubtitle = true,
                subtitleLines = 2,
                hasDailyLine = true
            )
            assertTrue(metrics.estimatedHeightDp.isFinite() && metrics.estimatedHeightDp > 0f)
            assertTrue(metrics.maxChordHeightDp.isFinite() && metrics.maxChordHeightDp >= 0f)
        }
    }

    @Test
    fun resolveWearOverLayoutKeepsTierEstimateAndSubtitleLineCountInSync() {
        val subtitles = listOf(
            "",
            "NEW RECORD!",
            "NEU: SPIEGEL - KEINE WENDE",
            "NEW: PULSE - ZONE BREATHES",
            "NEU: TEMPO - SCHNELL/LANGSAM"
        )
        for (diameter in listOf(192f, 200f, 213f, 227f)) {
            val subtitleWidthDp = diameter - 40f
            for (scale in listOf(1.0f, 1.15f, 1.35f)) {
                for (subtitle in subtitles) {
                    val resolved = resolveWearOverLayout(
                        overlayWidthDp = diameter,
                        overlayHeightDp = diameter,
                        fontScale = scale,
                        hasCause = true,
                        hasMedal = true,
                        subtitle = subtitle,
                        subtitleWidthDp = subtitleWidthDp,
                        hasDailyLine = true
                    )
                    assertTrue(
                        "$diameter @ $scale '$subtitle' exceeds chord: ${resolved.metrics.estimatedHeightDp} > ${resolved.metrics.maxChordHeightDp}",
                        resolved.metrics.estimatedHeightDp <= resolved.metrics.maxChordHeightDp
                    )
                    val expectedSub = if (subtitle.isNotEmpty()) {
                        wearSubtitleLayout(
                            availableWidthDp = subtitleWidthDp,
                            text = subtitle,
                            fontScale = scale,
                            baseSp = resolved.metrics.subtitleBaseSp,
                            minSingleSp = minOf(11f, resolved.metrics.subtitleBaseSp),
                            minSp = minOf(9f, resolved.metrics.subtitleBaseSp)
                        )
                    } else {
                        null
                    }
                    assertEquals(expectedSub, resolved.subtitleLayout)
                    val actualLines = if (expectedSub != null && '\n' in expectedSub.text) 2 else 1
                    val m = resolved.metrics
                    val modeTextH = wearLineHeightSp(clampedWearFontSp(12f, scale, maxScale = 1.1f)) * scale
                    val scoreH = wearLineHeightSp(clampedWearFontSp(m.scoreBaseSp, scale, maxScale = 1.1f)) * scale
                    val causeH = wearLineHeightSp(clampedWearFontSp(m.causeBaseSp, scale)) * scale
                    val medalH = maxOf(m.medalCoinDp, wearLineHeightSp(clampedWearFontSp(m.medalBaseSp, scale)) * scale)
                    val bestH = wearLineHeightSp(clampedWearFontSp(m.bestBaseSp, scale)) * scale
                    val panelH = 2f + 2f * m.panelPadVDp + scoreH + causeH + medalH + bestH
                    val subH = if (subtitle.isNotEmpty()) {
                        m.subtitleGapDp + actualLines * wearLineHeightSp(clampedWearFontSp(m.subtitleBaseSp, scale)) * scale
                    } else {
                        0f
                    }
                    val dailyH = m.dailyGapDp + wearLineHeightSp(clampedWearFontSp(m.dailyBaseSp, scale)) * scale
                    val tapH = m.tapGapDp + wearLineHeightSp(clampedWearFontSp(m.tapBaseSp, scale)) * scale
                    val modeH = m.modeGapDp + 2f * m.modeOuterPadVDp + 2f + 2f * m.modeHalfPadVDp + modeTextH
                    assertEquals(panelH + subH + dailyH + tapH + modeH, m.estimatedHeightDp, 0.001f)

                    val fixedLineMetrics = wearOverLayoutMetrics(
                        overlayWidthDp = diameter,
                        overlayHeightDp = diameter,
                        fontScale = scale,
                        hasCause = true,
                        hasMedal = true,
                        hasSubtitle = subtitle.isNotEmpty(),
                        subtitleLines = actualLines,
                        hasDailyLine = true
                    )
                    if (fixedLineMetrics.subtitleBaseSp == m.subtitleBaseSp) {
                        assertEquals(fixedLineMetrics.estimatedHeightDp, m.estimatedHeightDp, 0.001f)
                    } else {
                        assertTrue(
                            "Expected tier mismatch only when taller tier wraps to 2 lines ($diameter @ $scale '$subtitle')",
                            m.subtitleBaseSp < fixedLineMetrics.subtitleBaseSp && actualLines == 1
                        )
                        val fixedSub = wearSubtitleLayout(
                            availableWidthDp = subtitleWidthDp,
                            text = subtitle,
                            fontScale = scale,
                            baseSp = fixedLineMetrics.subtitleBaseSp,
                            minSingleSp = minOf(11f, fixedLineMetrics.subtitleBaseSp),
                            minSp = minOf(9f, fixedLineMetrics.subtitleBaseSp)
                        )
                        assertTrue('\n' in fixedSub.text)
                    }
                }
            }
        }

        for (bad in listOf(0f, -10f, Float.NaN, Float.POSITIVE_INFINITY)) {
            val resolved = resolveWearOverLayout(
                overlayWidthDp = bad,
                overlayHeightDp = bad,
                fontScale = bad,
                hasCause = true,
                hasMedal = true,
                subtitle = "NEU: SPIEGEL - KEINE WENDE",
                subtitleWidthDp = bad,
                hasDailyLine = true
            )
            assertTrue(resolved.metrics.estimatedHeightDp.isFinite() && resolved.metrics.estimatedHeightDp > 0f)
            assertTrue(resolved.metrics.maxChordHeightDp.isFinite() && resolved.metrics.maxChordHeightDp >= 0f)
            assertTrue(resolved.subtitleLayout != null && resolved.subtitleLayout!!.fontSizeSp.isFinite())
        }
    }

    @Test
    fun localizedEsFrPtLabelsFitCompactWatchLayouts() {
        val modeLabels = listOf("CLÁSICO", "DIARIO", "CLASSIQUE", "DÉFI", "CLÁSSICO", "DIÁRIO")
        for (scale in listOf(1f, 1.15f)) {
            for (label in modeLabels) {
                val sizeSp = wearModeHalfFontSp(label, fontScale = scale)
                assertTrue(
                    "Unexpected mode label size for '$label' @ $scale: $sizeSp",
                    sizeSp * scale >= 8.5f - 1e-4f
                )
            }
        }

        val dailyLines = listOf(
            formatWearDailyLine("HOY: 99", "RACHA: 14"),
            formatWearDailyLine("JOUR : 99", "SÉRIE : 14"),
            formatWearDailyLine("HOJE: 99", "SEQ.: 14")
        )
        for (line in dailyLines) {
            val sizeSp = wearFitFontSp(
                availableWidthDp = wearRingChordWidthDp(192f, 0.70f),
                text = line,
                fontScale = 1.15f,
                baseSp = 14f,
                minSp = 9.5f
            )
            assertTrue(
                "Unexpected daily line size for '$line': ${sizeSp * 1.15f}",
                sizeSp * 1.15f >= 9.5f - 1e-4f
            )
        }

        val lessons = listOf(
            "NUEVO: RITMO - RÁPIDO O LENTO",
            "NOUVEAU : MIROIR - SANS DEMI-TOUR",
            "NOVO: RITMO - RÁPIDO OU LENTO"
        )
        for (lesson in lessons) {
            val resolved = resolveWearOverLayout(
                overlayWidthDp = 192f,
                overlayHeightDp = 192f,
                fontScale = 1.15f,
                hasCause = true,
                hasMedal = true,
                subtitle = lesson,
                subtitleWidthDp = 152f,
                hasDailyLine = true
            )
            val sub = checkNotNull(resolved.subtitleLayout)
            assertTrue("Expected split on ' - ' for '$lesson', got '${sub.text}'", '\n' in sub.text)
            assertFalse("Trailing hyphen for '$lesson': '${sub.text}'", sub.text.substringBefore('\n').endsWith("-"))
            assertTrue(
                "Layout overflows 192dp watch for '$lesson': ${resolved.metrics.estimatedHeightDp} > ${resolved.metrics.maxChordHeightDp}",
                resolved.metrics.estimatedHeightDp <= resolved.metrics.maxChordHeightDp
            )
        }
    }
}
