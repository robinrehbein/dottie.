package de.robinrehbein.punkt.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.SoundSetId
import de.robinrehbein.punkt.game.TimingGame
import de.robinrehbein.punkt.ui.data.FakeKeyValueStore
import de.robinrehbein.punkt.ui.data.GameStore
import de.robinrehbein.punkt.ui.platform.GameFeedback
import de.robinrehbein.punkt.ui.platform.GameSounds
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Zwei Finger auf dem Spielfeld, durch die echte Eingabe von GameScreen:
 * Jeder zählt für sich, nur ein dicker Tap mit zwei Kontakten nicht doppelt.
 */
class TwoFingerTapTest {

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

    private val left = Offset(WIDTH * 0.4f, HEIGHT * 0.5f)
    private val right = Offset(WIDTH * 0.6f, HEIGHT * 0.5f)

    /** Spielt [block], nachdem Finger 1 zur Zeit 1000 den Lauf gestartet hat und liegen bleibt. */
    private fun withFirstFingerDown(block: (ProbeScene, TimingGame) -> Unit) {
        val game = TimingGame(Random(SEED))
        ProbeScene(WIDTH, HEIGHT, 2f) {
            GameScreen(GameStore(FakeKeyValueStore()), NoSounds(), NoFeedback(), game = game, runSeed = SEED)
        }.use { scene ->
            scene.step(0.4)
            scene.untilInZone(game)
            scene.touch(PointerEventType.Press, 1_000, Triple(1L, left, true))
            assertEquals(GamePhase.RUNNING, game.phase, "das erste Aufsetzen zählt sofort")
            assertEquals(1, game.hits)
            block(scene, game)
        }
    }

    private fun ProbeScene.untilInZone(game: TimingGame) {
        var frames = 0
        while (!game.isInZone && frames++ < 1_000) step(0.016)
    }

    @Test
    fun zweiterFingerZaehltWaehrendDerErsteLiegt() = withFirstFingerDown { scene, game ->
        scene.untilInZone(game)
        scene.touch(PointerEventType.Press, 2_000, Triple(1L, left, true), Triple(2L, right, true))
        assertEquals(2, game.hits, "der Tap des zweiten Fingers")
        assertEquals(GamePhase.RUNNING, game.phase)
    }

    @Test
    fun einTapMitZweiKontaktenBeendetDenLaufNicht() = withFirstFingerDown { scene, game ->
        scene.touch(PointerEventType.Press, 1_030, Triple(1L, left, true), Triple(2L, right, true))
        assertEquals(GamePhase.RUNNING, game.phase, "zweiter Kontakt desselben Taps")
        assertEquals(1, game.hits)
    }

    @Test
    fun derselbeFingerDarfSofortWiederTippen() = withFirstFingerDown { scene, game ->
        scene.touch(PointerEventType.Release, 1_030, Triple(1L, left, false))
        scene.touch(PointerEventType.Press, 1_060, Triple(2L, left, true))
        assertEquals(GamePhase.DYING, game.phase, "ein echter Fehltap bleibt ein Fehltap")
    }

    @Test
    fun eineWiederverwendeteKennungSperrtSichNichtSelbst() = withFirstFingerDown { scene, game ->
        // Eine Maus behält ihre Kennung über jedes Drücken hinweg.
        scene.touch(PointerEventType.Release, 1_030, Triple(1L, left, false))
        scene.touch(PointerEventType.Press, 1_060, Triple(1L, left, true))
        assertEquals(GamePhase.DYING, game.phase, "derselbe Zeiger ist kein zweiter Kontakt")
    }

    @Test
    fun zweiterKontaktNebenEinemKnopfStartetKeinenLauf() = withFirstFingerDown { scene, game ->
        // Fehltap, dann warten, bis das Game-Over steht und Taps annimmt.
        scene.touch(PointerEventType.Release, 1_030, Triple(1L, left, false))
        scene.touch(PointerEventType.Press, 1_060, Triple(2L, left, true))
        scene.touch(PointerEventType.Release, 1_090, Triple(2L, left, false))
        scene.step(4.0)
        assertEquals(GamePhase.OVER, game.phase)

        val menu = (scene.find("MENÜ") ?: scene.find("MENU") ?: error("${scene.labels()}")).boundsInRoot.center
        scene.touch(PointerEventType.Press, 6_000, Triple(3L, menu, true))
        scene.touch(PointerEventType.Press, 6_030, Triple(3L, menu, true), Triple(4L, left, true))
        assertEquals(GamePhase.OVER, game.phase, "der Daumen meinte den Knopf")
    }

    private companion object {
        const val SEED = 42L
        const val WIDTH = 720
        const val HEIGHT = 1280
    }
}
