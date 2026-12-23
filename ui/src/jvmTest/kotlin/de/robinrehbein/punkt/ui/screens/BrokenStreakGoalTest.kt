package de.robinrehbein.punkt.ui.screens

import de.robinrehbein.punkt.game.SoundSetId
import de.robinrehbein.punkt.ui.data.DeviceCalendar
import de.robinrehbein.punkt.ui.data.FakeKeyValueStore
import de.robinrehbein.punkt.ui.data.GameStore
import de.robinrehbein.punkt.ui.data.fixedCalendarForTools
import de.robinrehbein.punkt.ui.platform.GameFeedback
import de.robinrehbein.punkt.ui.platform.GameSounds
import de.robinrehbein.punkt.ui.platform.PlatformHooks
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Bestwert 6, Serie gerissen: Der KOI (7 Tage) ist dann sieben Tage weit
 * weg und nicht einen — im Startbild und in der Sammlung.
 */
class BrokenStreakGoalTest {

    private class NoSounds : GameSounds {
        override var muted = false
        override var soundSet = SoundSetId.KLASSIK
        override fun start() {}
        override fun hit(score: Int) {}
        override fun perfect(streak: Int) {}
        override fun chain() {}
        override fun unlock() {}
        override fun death() {}
        override fun thud() {}
        override fun newRecord() {}
        override fun preview(set: SoundSetId) {}
        override fun release() {}
    }

    private class NoFeedback : GameFeedback {
        override fun score() {}
        override fun perfect() {}
        override fun unlock() {}
        override fun death() {}
        override fun thud() {}
        override fun newRecord() {}
    }

    /** Sechs Tage Daily am Stück, der letzte vor [daysAgo] Tagen. */
    private fun sixDayStreak(daysAgo: Long, block: (ProbeScene) -> Unit) {
        val vorherLocale = Locale.getDefault()
        val vorherUhr = fixedCalendarForTools
        Locale.setDefault(Locale.GERMANY)
        fixedCalendarForTools = TODAY
        try {
            val store = GameStore(FakeKeyValueStore())
            for (day in TODAY.epochDay - daysAgo - 5..TODAY.epochDay - daysAgo) {
                store.submitRun(score = 1, epochDay = day, month = TODAY.month, year = TODAY.year)
                store.submitDailyRun(day, 1)
            }
            val hooks = PlatformHooks(
                adsEnabled = true,
                rewardedReady = true,
                onWatchAdForJoker = { onEarned -> onEarned() }
            )
            ProbeScene(720, 1280, 2f) {
                GameScreen(store, NoSounds(), NoFeedback(), hooks)
            }.use { scene ->
                scene.step(0.4)
                block(scene)
            }
        } finally {
            fixedCalendarForTools = vorherUhr
            Locale.setDefault(vorherLocale)
        }
    }

    @Test
    fun lebendeSerieBleibtDasNaechsteZiel() = sixDayStreak(daysAgo = 1) { scene ->
        assertNotNull(scene.findText(KOI_6_OF_7))
    }

    @Test
    fun gerisseneSerieIstNichtMehrFastAmZiel() = sixDayStreak(daysAgo = 5) { scene ->
        assertNull(scene.findText(KOI_6_OF_7), "die Serie ist gerissen")
        assertNotNull(scene.findText("NÄCHSTE"), "eine Ziel-Zeile gibt es trotzdem")

        scene.tap("SAMMLUNG")
        scene.step(0.3)
        scene.tap("KOI")
        scene.step(0.3)
        assertNotNull(scene.findText("0/7"), "die Sammlung zählt die laufende Serie")
    }

    @Test
    fun geretteteSerieIstSofortWiederDasNaechsteZiel() = sixDayStreak(daysAgo = 2) { scene ->
        assertNull(scene.findText(KOI_6_OF_7), "ohne Joker ist die Serie gerissen")
        scene.tap("SERIE VON 6 TAGEN RETTEN?")
        scene.step(0.3)
        scene.tap("SPOT ANSEHEN")
        scene.step(0.3)
        assertNotNull(scene.findText(KOI_6_OF_7), "der Joker trägt sie weiter")
    }

    private companion object {
        const val KOI_6_OF_7 = "NÄCHSTER SKIN: KOI — 6/7"
        val TODAY = DeviceCalendar(epochDay = 20_300L, hour = 12, month = 8, year = 2025)
    }
}
