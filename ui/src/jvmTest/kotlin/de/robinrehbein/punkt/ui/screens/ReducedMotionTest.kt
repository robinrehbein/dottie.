package de.robinrehbein.punkt.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.SkinId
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
import de.robinrehbein.punkt.ui.platform.LocalJvmReducedMotion
import de.robinrehbein.punkt.ui.world.CELEBRATE_SECONDS
import de.robinrehbein.punkt.ui.world.FxState
import de.robinrehbein.punkt.ui.world.drawTimingWorld
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap

/** Weniger Bewegung: kein Wackeln, kein Blenden — und dasselbe Spiel. */
class ReducedMotionTest {

    private fun welt(block: FxState.() -> Unit): Bitmap {
        val fx = FxState().apply(block)
        return ProbeScene(W, H, 1f) {
            Canvas(Modifier.fillMaxSize()) {
                drawTimingWorld(TimingGame(Random(SEED)), fx, SkinId.KLASSIK, SceneId.WIESE, hour = 12, month = 6)
            }
        }.use { it.bitmap() }
    }

    /** Größter Farbabstand eines Pixels, über das ganze Bild gemittelt. */
    private fun abstand(a: Bitmap, b: Bitmap): Double {
        var summe = 0L
        for (y in 0 until H) for (x in 0 until W) {
            val p = a.getColor(x, y)
            val q = b.getColor(x, y)
            summe += maxOf(
                abs((p shr 16 and 0xFF) - (q shr 16 and 0xFF)),
                abs((p shr 8 and 0xFF) - (q shr 8 and 0xFF)),
                abs((p and 0xFF) - (q and 0xFF))
            )
        }
        return summe.toDouble() / (W * H)
    }

    @Test
    fun dasBildWackeltNicht() {
        val ruhe = welt {}
        assertTrue(abstand(ruhe, welt { shakeTime = 0.38f }) > 1.0, "Gegenprobe: sonst wackelt es")
        assertEquals(0.0, abstand(ruhe, welt { shakeTime = 0.38f; reducedMotion = true }))
    }

    @Test
    fun todesblitzUndGoldschimmerBlendenNicht() {
        val ruhe = welt {}
        val blitz = abstand(ruhe, welt { flashAlpha = 1f })
        val sanft = abstand(ruhe, welt { flashAlpha = 1f; reducedMotion = true })
        assertTrue(sanft > 0.0 && sanft < blitz * 0.15, "Blitz $blitz, sanft $sanft")

        val gold = abstand(ruhe, welt { celebrateTime = CELEBRATE_SECONDS })
        val goldSanft = abstand(ruhe, welt { celebrateTime = CELEBRATE_SECONDS; reducedMotion = true })
        assertTrue(goldSanft < gold * 0.25, "Schimmer $gold, sanft $goldSanft")
    }

    /** Spielt bis zum Tod; liefert die Spielwerte und wie hell der Todes-Frame wurde. */
    private fun sturz(vorher: Boolean, nachher: Boolean): Pair<String, Double> {
        var reduziert = vorher
        val lifecycle = JvmLifecycle()
        val game = TimingGame(Random(SEED))
        return ProbeScene(W, H, 1f) {
            CompositionLocalProvider(
                LocalJvmLifecycle provides lifecycle,
                LocalJvmReducedMotion provides { reduziert }
            ) {
                GameScreen(GameStore(FakeKeyValueStore()), NoSounds, NoFeedback, game = game, runSeed = SEED)
            }
        }.use { s ->
            s.step(0.3)
            lifecycle.pause()
            reduziert = nachher
            lifecycle.resume()
            game.start()
            var frames = 0
            var davor = s.bitmap()
            while (game.phase != GamePhase.DYING && frames++ < 1_000) {
                davor = s.bitmap()
                s.step(0.016)
            }
            val sprung = abstand(davor, s.bitmap())
            while (game.phase != GamePhase.OVER && frames++ < 2_000) s.step(0.016)
            "$frames ${game.angle} ${game.lastMissSeconds} ${game.lastDeathCause}" to sprung
        }
    }

    @Test
    fun nachDerRueckkehrGiltDieNeueEinstellungUndDasSpielBleibtGleich() {
        val uhr = fixedCalendarForTools
        fixedCalendarForTools = DeviceCalendar(epochDay = 20_300L, hour = 12, month = 8, year = 2025)
        try {
            val normal = sturz(vorher = false, nachher = false)
            val umgestellt = sturz(vorher = false, nachher = true)
            val zurueck = sturz(vorher = true, nachher = false)
            assertEquals(normal.first, umgestellt.first, "Physik und Takt")
            assertTrue(umgestellt.second < normal.second * 0.3, "$normal $umgestellt")
            assertEquals(normal.second, zurueck.second, normal.second * 0.05)
        } finally {
            fixedCalendarForTools = uhr
        }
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

    private object NoFeedback : GameFeedback {
        override fun score() {}
        override fun perfect() {}
        override fun unlock() {}
        override fun death() {}
        override fun thud() {}
        override fun newRecord() {}
    }

    private companion object {
        const val SEED = 42L
        const val W = 360
        const val H = 640
    }
}
