package de.robinrehbein.punkt.ui.world

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.compose.ui.use
import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.TimingGame
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap

/**
 * Nach NOCH NICHT wackelt auch der Vogel (Plan 8.7, Mockup :605):
 * dx = sin(t·40)·4·t dp, 0,7 s lang, nur in READY (AP-31).
 *
 * Wo der Vogel steht, zeigt das Bild: Dieselbe Szene einmal mit dem
 * gelben KLASSIK- und einmal mit dem grünen MINZE-Vogel. Die Pixel, die
 * sich unterscheiden, sind der Vogel; ihr Schwerpunkt ist seine Lage.
 */
class NotYetWobbleTest {

    @Test
    fun `der Vogel wackelt nach NOCH NICHT seitlich`() {
        val game = TimingGame(Random(SEED))
        repeat(20) { game.update(1f / 60f) }
        check(game.phase == GamePhase.READY)

        val ruhig = birdCenterX(game, notYetTime = 0f)
        val t = 0.66f
        val bewegt = birdCenterX(game, notYetTime = t)
        val erwartet = sin(t * 40f) * 4f * t * DENSITY
        assertTrue(abs(erwartet) > 3f, "Prüfzeitpunkt ohne Ausschlag gewählt")
        assertEquals(erwartet, bewegt - ruhig, 1.5f, "Vogel wackelt nicht wie im Mockup")
    }

    @Test
    fun `im Lauf wackelt nichts`() {
        val game = TimingGame(Random(SEED))
        game.start()
        repeat(5) { game.update(1f / 60f) }
        check(game.phase == GamePhase.RUNNING)
        assertEquals(birdCenterX(game, 0f), birdCenterX(game, 0.66f), 0.01f)
    }

    @Test
    fun `zone blinkt golden nach NOCH NICHT nur in READY`() {
        assertFalse(notYetBeckonZone(GamePhase.READY, 0f))
        assertFalse(notYetBeckonZone(GamePhase.READY, Float.NaN))
        assertTrue(notYetBeckonZone(GamePhase.READY, 0.65f))
        assertFalse(notYetBeckonZone(GamePhase.READY, 0.55f))
        assertFalse(notYetBeckonZone(GamePhase.RUNNING, 0.65f))

        fun haloPixels(game: TimingGame, notYetTime: Float): Int {
            val fx = FxState().apply {
                trainingWheels = false
                this.notYetTime = notYetTime
            }
            val bmp = render(game, fx, SkinId.KLASSIK)
            val halo = ZoneCoreHalo.toArgb()
            var count = 0
            for (y in 0 until H) for (x in 0 until W) {
                if (bmp.getColor(x, y) == halo) count++
            }
            return count
        }

        val ready = TimingGame(Random(SEED))
        repeat(20) { ready.update(1f / 60f) }
        check(ready.phase == GamePhase.READY)
        assertTrue(
            haloPixels(ready, 0.65f) > haloPixels(ready, 0f),
            "READY mit NOCH NICHT sollte mehr goldenen Saum um die Zone zeigen"
        )

        val running = TimingGame(Random(SEED))
        running.start()
        repeat(5) { running.update(1f / 60f) }
        check(running.phase == GamePhase.RUNNING)
        assertEquals(haloPixels(running, 0f), haloPixels(running, 0.65f))
    }

    @Test
    fun `nochNichtTextBleibtMitVorberechnetemLayoutIdentischUndImBild`() {
        val style = TextStyle(color = Color.White, fontSize = 22.sp)
        val text = "NOCH NICHT"
        val fx = FxState().apply { notYetTime = 0.5f }

        fun renderNotYet(width: Int, height: Int, fontScale: Float, label: String, premeasure: Boolean): Bitmap =
            ImageComposeScene(width = width, height = height, density = Density(DENSITY, fontScale = fontScale)) {
                val measurer = rememberTextMeasurer()
                val layout = remember(label, style, premeasure) {
                    if (premeasure) measurer.measure(label, style) else null
                }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(Color.Black)
                    drawNotYet(fx, label, measurer, style, premeasured = layout)
                }
            }.use { scene -> Bitmap.makeFromImage(scene.render(0L)) }

        val dynamic = renderNotYet(W, H, 1f, text, premeasure = false).readPixels()!!
        val cached = renderNotYet(W, H, 1f, text, premeasure = true).readPixels()!!
        assertTrue(dynamic.contentEquals(cached), "Vorberechnetes Layout weicht pixelweise ab")

        val longBmp = renderNotYet(360, 640, 1.5f, "NOCH NICHT NOCH NICHT NOCH NICHT", premeasure = true)
        var nonBlack = 0
        val bg = Color.Black.toArgb()
        for (y in 0 until 640) for (x in 0 until 360) {
            if (longBmp.getColor(x, y) != bg) nonBlack++
        }
        assertTrue(nonBlack > 0, "Langer NOCH-NICHT-Text wurde gar nicht gezeichnet")
    }

    private fun birdCenterX(game: TimingGame, notYetTime: Float): Float {
        val fx = FxState().apply {
            trainingWheels = false
            this.notYetTime = notYetTime
        }
        val a = render(game, fx, SkinId.KLASSIK).readPixels()!!
        val b = render(game, fx, SkinId.MINZE).readPixels()!!
        var sum = 0.0
        var n = 0
        for (i in a.indices step 4) {
            if (a[i] != b[i] || a[i + 1] != b[i + 1] || a[i + 2] != b[i + 2]) {
                sum += (i / 4) % W
                n++
            }
        }
        check(n > 0) { "kein Vogel im Bild" }
        return (sum / n).toFloat()
    }

    private fun render(game: TimingGame, fx: FxState, skin: SkinId): Bitmap =
        ImageComposeScene(width = W, height = H, density = Density(DENSITY)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawTimingWorld(game, fx, skin, SceneId.WIESE, hour = 12, month = 6)
            }
        }.use { scene -> Bitmap.makeFromImage(scene.render(0L)) }

    private companion object {
        const val SEED = 20260925L
        const val W = 720
        const val H = 1280
        const val DENSITY = 2f
    }
}
