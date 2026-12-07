package de.robinrehbein.punkt.ui.share

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShareTextBuilderTest {

    private val expectedClassicUrl =
        "https://play.google.com/store/apps/details?id=de.robinrehbein.pointless&referrer=utm_source%3Dshare%26utm_medium%3Dscorecard%26utm_content%3Dclassic"
    private val expectedDailyUrl =
        "https://play.google.com/store/apps/details?id=de.robinrehbein.pointless&referrer=utm_source%3Dshare%26utm_medium%3Dscorecard%26utm_content%3Ddaily"

    @Test
    fun `Klassik ohne Near-Miss enthaelt Basiszeile und Classic-UTM-Link`() {
        val text = buildShareText(
            baseLine = "24 points in DOTTIE. — can you beat that?",
            daily = false,
            dailyStreakLine = "Streak: 5 days",
            nearMissLine = null,
            playCtaTemplate = "Play DOTTIE.: %1\$s"
        )
        assertEquals(
            "24 points in DOTTIE. — can you beat that?\nPlay DOTTIE.: $expectedClassicUrl",
            text
        )
        assertFalse(text.contains("Streak: 5 days"))
    }

    @Test
    fun `Klassik mit Near-Miss enthaelt Abstand und Classic-UTM-Link`() {
        val text = buildShareText(
            baseLine = "18 Punkte in DOTTIE. — schaffst du mehr?",
            daily = false,
            dailyStreakLine = null,
            nearMissLine = "Um 0,03 s verfehlt",
            playCtaTemplate = "Spiel DOTTIE.: %1\$s"
        )
        assertEquals(
            "18 Punkte in DOTTIE. — schaffst du mehr?\nUm 0,03 s verfehlt\nSpiel DOTTIE.: $expectedClassicUrl",
            text
        )
    }

    @Test
    fun `Daily mit Serie und Near-Miss enthaelt alle Zeilen und Daily-UTM-Link`() {
        val text = buildShareText(
            baseLine = "Daily Challenge in DOTTIE.: 31 points — can you beat that?",
            daily = true,
            dailyStreakLine = "Streak: 7 days",
            nearMissLine = "Missed by 0.02s",
            playCtaTemplate = "Play DOTTIE.: %1\$s"
        )
        assertEquals(
            "Daily Challenge in DOTTIE.: 31 points — can you beat that?\nStreak: 7 days\nMissed by 0.02s\nPlay DOTTIE.: $expectedDailyUrl",
            text
        )
    }

    @Test
    fun `Daily ohne Serie und ohne Near-Miss bleibt kompakt`() {
        val text = buildShareText(
            baseLine = "Daily Challenge in DOTTIE.: 9 Punkte — schaffst du mehr?",
            daily = true,
            dailyStreakLine = null,
            nearMissLine = null,
            playCtaTemplate = "Spiel DOTTIE.: %1\$s"
        )
        assertEquals(
            "Daily Challenge in DOTTIE.: 9 Punkte — schaffst du mehr?\nSpiel DOTTIE.: $expectedDailyUrl",
            text
        )
        assertTrue(text.contains("utm_content%3Ddaily"))
    }
}
