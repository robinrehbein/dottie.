package de.robinrehbein.punkt.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.SoundSetId
import de.robinrehbein.punkt.game.TimingGame
import de.robinrehbein.punkt.ui.data.FakeKeyValueStore
import de.robinrehbein.punkt.ui.data.GameStore
import de.robinrehbein.punkt.ui.platform.GameFeedback
import de.robinrehbein.punkt.ui.platform.GameSounds
import java.util.Locale
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spielen ohne Finger auf dem Glas: TalkBack und VoiceOver rufen die Aktion
 * der Spielfläche auf. Sie muss genau das tun, was ein Tap tut.
 */
class ScreenReaderPlayTest {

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

    private val sprache: Locale = Locale.getDefault()

    @BeforeTest
    fun deutsch() = Locale.setDefault(Locale.GERMAN)

    @AfterTest
    fun zurueck() = Locale.setDefault(sprache)

    private val game = TimingGame(Random(SEED))
    private val store = GameStore(FakeKeyValueStore())

    private fun scene(game: TimingGame = this.game, store: GameStore = this.store) =
        ProbeScene(WIDTH, HEIGHT, 2f) {
            GameScreen(store, NoSounds(), NoFeedback(), game = game, runSeed = SEED)
        }.apply { step(0.4) }

    private fun ProbeScene.surface(): SemanticsNode? = find(HINT) ?: find(RETRY)

    /** Was ein Doppeltipp mit TalkBack auslöst. */
    private fun SemanticsNode.activate(): Boolean =
        config[SemanticsActions.OnClick].action!!.invoke()

    private fun ProbeScene.untilInZone(game: TimingGame) {
        var frames = 0
        while (!game.isInZone && frames++ < 1_000) step(0.016)
    }

    private fun ProbeScene.finger(at: Long) {
        val middle = Offset(WIDTH / 2f, HEIGHT / 2f)
        touch(PointerEventType.Press, at, Triple(1L, middle, true))
        touch(PointerEventType.Release, at + 30, Triple(1L, middle, false))
    }

    private fun ProbeScene.liveRegion(): SemanticsNode {
        fun walk(node: SemanticsNode): SemanticsNode? =
            if (node.config.getOrNull(SemanticsProperties.LiveRegion) != null) node
            else node.children.firstNotNullOfOrNull(::walk)
        return assertNotNull(walk(generateSequence(assertNotNull(surface())) { it.parent }.last()))
    }

    private fun SemanticsNode.description(): String? =
        config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()

    @Test
    fun `die Aktion spielt einen ganzen Lauf und den naechsten`() = scene().use { scene ->
        scene.untilInZone(game)
        assertTrue(scene.surface()!!.activate())
        assertEquals(GamePhase.RUNNING, game.phase)
        assertEquals(1, game.hits, "der erste Treffer zählt wie beim Finger")

        scene.untilInZone(game)
        scene.surface()!!.activate()
        assertEquals(2, game.hits)
        // Gleich noch einmal liegt außerhalb der neuen Zone: Fehltap.
        scene.surface()!!.activate()
        assertEquals(GamePhase.DYING, game.phase)
        scene.step(4.0)
        assertEquals(GamePhase.OVER, game.phase)
        assertEquals(1, store.runCount)

        scene.surface()!!.activate()
        assertEquals(GamePhase.RUNNING, game.phase, "Neustart aus dem Game-Over")
    }

    @Test
    fun `die Aktion bereitet den Lauf vor wie ein Finger`() {
        val fingerGame = TimingGame(Random(1))
        val aktionGame = TimingGame(Random(2))
        scene(fingerGame, GameStore(FakeKeyValueStore())).use { finger ->
            scene(aktionGame, GameStore(FakeKeyValueStore())).use { aktion ->
                finger.untilInZone(fingerGame)
                finger.finger(1_000)
                aktion.untilInZone(aktionGame)
                aktion.surface()!!.activate()
            }
        }
        assertEquals(1, aktionGame.hits)
        // Ohne prepareRun() bliebe die Zone beim eigenen Zufall jedes Spiels.
        assertEquals(fingerGame.zoneCenter, aktionGame.zoneCenter)
    }

    @Test
    fun `daneben kostet auch mit der Aktion nichts`() = scene().use { scene ->
        var frames = 0
        while (game.isInZone && frames++ < 1_000) scene.step(0.016)
        scene.surface()!!.activate()
        assertEquals(GamePhase.READY, game.phase)
        assertEquals(0, store.runCount)
    }

    @Test
    fun `unter einem Overlay gibt es kein Spielfeld`() = scene().use { scene ->
        val vorher = scene.surface()!!
        scene.tap("EINSTELLUNGEN")
        scene.step(0.3)
        assertNull(scene.surface(), "${scene.labels()}")
        // Auch wer die alte Aktion noch in der Hand hält, startet nichts.
        scene.untilInZone(game)
        vorher.config.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
        assertEquals(GamePhase.READY, game.phase)
    }

    @Test
    fun `die Knoepfe stehen neben dem Spielfeld, nicht darin`() = scene().use { scene ->
        val surface = scene.surface()!!
        assertTrue(surface.children.isEmpty())
        assertFalse(surface.config.isMergingSemanticsOfDescendants)
        for (knopf in listOf("DAILY", "EINSTELLUNGEN")) {
            val node = assertNotNull(scene.find(knopf), "$knopf in ${scene.labels()}")
            assertFalse(generateSequence(node) { it.parent }.any { it.id == surface.id })
        }
    }

    @Test
    fun `das Game-Over sagt Punktzahl und Ursache an`() = scene().use { scene ->
        assertEquals(LiveRegionMode.Polite, scene.liveRegion().config[SemanticsProperties.LiveRegion])
        assertNull(scene.liveRegion().description(), "im Startbildschirm still")

        scene.untilInZone(game)
        scene.surface()!!.activate()
        assertNull(scene.liveRegion().description(), "im Lauf still")
        scene.surface()!!.activate()
        scene.step(4.0)
        assertEquals("GAME OVER. PUNKTE: ${game.score}. ZU FRÜH", scene.liveRegion().description())

        scene.surface()!!.activate()
        scene.step(0.1)
        assertNull(scene.liveRegion().description(), "die nächste Ansage ist wieder eine Änderung")
    }

    private companion object {
        const val SEED = 42L
        const val WIDTH = 720
        const val HEIGHT = 1280
        const val HINT = "TIPPE, WENN DER PUNKT IM GRÜNEN IST"
        const val RETRY = "TIPPEN = NOCHMAL"
    }
}
