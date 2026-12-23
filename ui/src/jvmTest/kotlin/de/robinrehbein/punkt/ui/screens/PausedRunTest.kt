package de.robinrehbein.punkt.ui.screens

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.SoundSetId
import de.robinrehbein.punkt.game.TimingGame
import de.robinrehbein.punkt.ui.data.DeviceCalendar
import de.robinrehbein.punkt.ui.data.FakeKeyValueStore
import de.robinrehbein.punkt.ui.data.GameStore
import de.robinrehbein.punkt.ui.data.fixedCalendarForTools
import de.robinrehbein.punkt.ui.platform.GameFeedback
import de.robinrehbein.punkt.ui.platform.GameSounds
import de.robinrehbein.punkt.ui.platform.JvmLifecycle
import de.robinrehbein.punkt.ui.platform.LocalJvmLifecycle
import de.robinrehbein.punkt.ui.platform.PlatformHooks
import java.util.Locale
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Ein Anruf mitten im Lauf: Der Lauf ist zu Ende (eine Pause gibt es
 * bewusst nicht), aber was erspielt ist, wird verbucht — genau einmal,
 * unter dem Tag des Starts und ohne alles, was nur zum Tod gehört.
 */
class PausedRunTest {

    private inner class Probe(val store: GameStore = GameStore(FakeKeyValueStore())) {
        val lifecycle = JvmLifecycle()
        val game = TimingGame(Random(SEED))

        /** Alles, was GameScreen nach draußen meldet, in Reihenfolge. */
        val calls = mutableListOf<String>()

        private val sounds = object : GameSounds {
            override var muted = false
            override var soundSet = SoundSetId.KLASSIK
            override fun start() {}
            override fun hit(score: Int) {}
            override fun perfect(streak: Int) {}
            override fun chain() {}
            override fun unlock() {}
            override fun death() { calls += "ton:tod" }
            override fun thud() {}
            override fun newRecord() {}
            override fun preview(set: SoundSetId) {}
            override fun release() {}
        }

        private val feedback = object : GameFeedback {
            override fun score() {}
            override fun perfect() {}
            override fun unlock() {}
            override fun death() { calls += "haptik:tod" }
            override fun thud() {}
            override fun newRecord() {}
        }

        private val hooks = PlatformHooks(
            analyticsSupported = true,
            onAnalytics = { calls += it.name },
            onRunEnded = { calls += "werbung" },
            onRunMilestone = { _, _, _, _ -> calls += "bewertung" },
            onSubmitBest = { calls += "best:$it" },
            onSubmitDaily = { calls += "daily:$it" },
            onPublishSync = { calls += "sync" }
        )

        val scene = ProbeScene(WIDTH, HEIGHT, DENSITY) {
            CompositionLocalProvider(LocalJvmLifecycle provides lifecycle) {
                GameScreen(store, sounds, feedback, hooks, game = game, runSeed = SEED)
            }
        }

        /** Startet per Tap im Grün und trifft, bis [hits] Treffer stehen. */
        fun play(hits: Int) {
            repeat(hits) {
                var frames = 0
                while (!game.isInZone && frames++ < 1_000) scene.step(0.016)
                scene.tapAt(Offset(WIDTH / 2f, HEIGHT * 0.5f))
            }
            assertEquals(GamePhase.RUNNING, game.phase)
            assertTrue(game.score >= hits)
        }

        fun until(phase: GamePhase) {
            var frames = 0
            while (game.phase != phase && frames++ < 2_000) scene.step(0.016)
            assertEquals(phase, game.phase)
        }

        fun armDaily() {
            scene.tap("DAILY")
            scene.step(0.3)
        }
    }

    private fun probe(
        store: GameStore = GameStore(FakeKeyValueStore()),
        block: Probe.() -> Unit
    ) {
        val vorherLocale = Locale.getDefault()
        val vorherUhr = fixedCalendarForTools
        Locale.setDefault(Locale.GERMANY)
        fixedCalendarForTools = TODAY
        store.analyticsConsent = true
        store.markDailyIntroSeen()
        try {
            val probe = Probe(store)
            probe.scene.use {
                it.step(0.4)
                probe.block()
            }
        } finally {
            fixedCalendarForTools = vorherUhr
            Locale.setDefault(vorherLocale)
        }
    }

    @Test
    fun hintergrundVerbuchtDenLaufOhneTod() = probe {
        play(hits = 3)
        val score = game.score
        lifecycle.pause()

        assertEquals(GamePhase.READY, game.phase, "der Lauf bleibt abgebrochen")
        assertEquals(score, store.bestScore, "der Rekord")
        assertEquals(1, store.runCount, "der Lauf")
        assertEquals(score, store.totalScore, "die Punktesumme")
        assertEquals(1, store.daysPlayed, "der Tag")
        assertTrue(
            store.missionDayFor(TODAY.epochDay).progress.any { it > 0 },
            "die Tagesaufgaben: ${store.missionDayFor(TODAY.epochDay)}"
        )
        assertTrue("best:$score" in calls, "die Bestenliste: $calls")
        assertTrue("sync" in calls, "der Abgleich mit der Uhr: $calls")
        assertEquals(0L, store.dailyDay, "ein freier Lauf ist keine Daily")

        listOf("ton:tod", "haptik:tod", "werbung", "bewertung", "run_end").forEach {
            assertFalse(it in calls, "$it gehört zum Tod, nicht zur Pause: $calls")
        }

        // Zurück und gleich wieder weg: Es gibt nichts mehr zu verbuchen.
        lifecycle.resume()
        scene.step(0.3)
        lifecycle.pause()
        assertEquals(1, store.runCount, "genau einmal")
    }

    @Test
    fun imSturzIstDerLaufSchonVerbucht() = probe {
        play(hits = 2)
        val score = game.score
        until(GamePhase.DYING)
        assertEquals(1, store.runCount)
        lifecycle.pause()
        assertEquals(GamePhase.READY, game.phase)
        assertEquals(1, store.runCount, "der Tod hat schon gezählt")
        assertEquals(score, store.totalScore)
    }

    @Test
    fun ohnePunkteZaehltDerAbbruchNicht() = probe {
        game.start()
        scene.step(0.05)
        assertEquals(GamePhase.RUNNING, game.phase)
        lifecycle.pause()
        assertEquals(GamePhase.READY, game.phase)
        assertEquals(0, store.runCount)
    }

    @Test
    fun dailyZaehltFuerDenStarttagUndGenauEinmal() {
        val store = GameStore(FakeKeyValueStore())
        store.submitDailyRun(TODAY.epochDay - 1, 1)
        probe(store) {
            armDaily()
            play(hits = 2)
            val score = game.score
            // Mitternacht zwischen Start und Anruf: Es zählt der Starttag,
            // wie bei einem Tod nach Mitternacht.
            fixedCalendarForTools = TODAY.copy(epochDay = TODAY.epochDay + 1)
            lifecycle.pause()
            assertEquals(TODAY.epochDay, store.dailyDay, "der Tag des Starts")
            assertEquals(score, store.dailyBest)
            assertEquals(2, store.dailyStreak, "die Serie läuft weiter")
            assertEquals(1, calls.count { it.startsWith("daily:") })

            // Derselbe Tag noch einmal, diesmal bis zum Tod: Die Serie
            // steht schon, sie zählt kein zweites Mal.
            fixedCalendarForTools = TODAY
            lifecycle.resume()
            scene.step(0.3)
            play(hits = 1)
            until(GamePhase.OVER)
            assertEquals(2, store.dailyStreak, "ein Tag zählt einmal")
            assertEquals(score, store.dailyBest, "das bessere Ergebnis bleibt")
            assertEquals(2, store.runCount)
            assertEquals(1, calls.count { it == "daily_end" }, "$calls")
        }
    }

    private companion object {
        const val SEED = 42L
        const val WIDTH = 720
        const val HEIGHT = 1280
        const val DENSITY = 2f
        val TODAY = DeviceCalendar(epochDay = 20_300L, hour = 12, month = 8, year = 2025)
    }
}
