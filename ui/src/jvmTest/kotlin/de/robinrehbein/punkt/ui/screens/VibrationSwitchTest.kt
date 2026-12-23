package de.robinrehbein.punkt.ui.screens

import androidx.compose.ui.geometry.Offset
import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.SoundSetId
import de.robinrehbein.punkt.game.TimingGame
import de.robinrehbein.punkt.ui.data.FakeKeyValueStore
import de.robinrehbein.punkt.ui.data.GameStore
import de.robinrehbein.punkt.ui.platform.GameFeedback
import de.robinrehbein.punkt.ui.platform.GameSounds
import de.robinrehbein.punkt.ui.platform.SwitchableFeedback
import java.io.File
import java.util.Locale
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Der Schalter VIBRATION: an ab Werk, gemerkt, und aus heißt ganz aus. */
class VibrationSwitchTest {

    private class Aufzeichnung : GameFeedback {
        val calls = mutableListOf<String>()
        override fun score() { calls += "score" }
        override fun perfect() { calls += "perfect" }
        override fun unlock() { calls += "unlock" }
        override fun death() { calls += "death" }
        override fun thud() { calls += "thud" }
        override fun newRecord() { calls += "newRecord" }
        override fun tap() { calls += "tap" }
    }

    private object NoSounds : GameSounds {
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

    private fun deutsch(block: () -> Unit) {
        val vorher = Locale.getDefault()
        Locale.setDefault(Locale.GERMANY)
        try {
            block()
        } finally {
            Locale.setDefault(vorher)
        }
    }

    @Test
    fun standardIstAnUndDieWahlBleibt() {
        val prefs = FakeKeyValueStore()
        assertTrue(GameStore(prefs).vibrationOn)
        GameStore(prefs).vibrationOn = false
        assertFalse(GameStore(prefs).vibrationOn)
    }

    @Test
    fun jedesMusterGehtDurchDenSchalter() {
        val ziel = Aufzeichnung()
        var an = false
        val feedback = SwitchableFeedback(ziel) { an }
        fun alle() = feedback.run { score(); perfect(); unlock(); death(); thud(); newRecord(); tap() }
        alle()
        assertEquals(emptyList(), ziel.calls)
        an = true
        alle()
        assertEquals(listOf("score", "perfect", "unlock", "death", "thud", "newRecord", "tap"), ziel.calls)
    }

    @Test
    fun ausHeisstKeinTickUndKeinMusterBisZumGameOver() = deutsch {
        val store = GameStore(FakeKeyValueStore())
        val feedback = Aufzeichnung()
        val game = TimingGame(Random(42L))
        ProbeScene(720, 1280, 2f) {
            GameScreen(store, NoSounds, feedback, game = game, runSeed = 42L)
        }.use { s ->
            s.step(0.3)
            s.tap("EINSTELLUNGEN")
            s.step(0.3)
            System.getenv("SHOTS_DIR")?.let { s.save(File(it, "settings-vibration-an.png")) }
            s.tap("VIBRATION")
            assertFalse(store.vibrationOn)
            s.step(0.3)
            System.getenv("SHOTS_DIR")?.let { s.save(File(it, "settings-vibration-aus.png")) }

            feedback.calls.clear()
            s.tap("SCHLIESSEN")
            s.step(0.3)
            var frames = 0
            while (!game.isInZone && frames++ < 1_000) s.step(0.016)
            s.tapAt(Offset(360f, 640f))
            while (game.phase != GamePhase.OVER && frames++ < 2_000) s.step(0.016)
            assertTrue(game.score > 0)
            s.step(1.0)
            s.tap("MENÜ")
            assertEquals(emptyList(), feedback.calls, "Vibration ist aus")

            // Wieder an: ein Tick als Probe, danach ticken die Knöpfe.
            s.step(0.3)
            s.tap("EINSTELLUNGEN")
            s.tap("VIBRATION")
            assertTrue(store.vibrationOn)
            assertEquals(listOf("tap"), feedback.calls)
            s.tap("SCHLIESSEN")
            assertEquals(listOf("tap", "tap"), feedback.calls)
        }
    }
}
