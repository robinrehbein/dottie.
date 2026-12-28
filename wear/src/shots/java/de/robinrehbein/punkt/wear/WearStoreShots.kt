package de.robinrehbein.punkt.wear

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Shader
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.TimingGame
import de.robinrehbein.punkt.game.TrailId
import de.robinrehbein.punkt.game.Twist
import java.io.File
import java.time.Duration
import kotlin.math.abs
import kotlin.math.cos
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowTrace

/**
 * Store-Bilder der Uhr: der echte WearGameScreen, von einem Bot gespielt —
 * das Gegenstück zu StoreShots in :ui. Vorher malte ein Python-Skript die
 * Uhr nach und hinkte ihr hinterher (falsche Schrift, altes Game-Over).
 *
 * Ein Werkzeug, kein Prüfstein: Liegt außerhalb der normalen Tests und
 * wird nur mit SHOTS_DIR übersetzt (siehe wear/build.gradle.kts). Die
 * Bilder landen in SHOTS_DIR/store/wear/<sprache>/, von dort holt sie
 * `store/compose_store_assets.py`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class WearStoreShots {

    private val root = File(System.getenv("SHOTS_DIR"), "store/wear")

    @Test
    fun render() {
        // Ein Bild je 16 ms Spielzeit. Ohne das liefe die Bildschleife des
        // Spiels innerhalb eines einzigen Schritts endlos weiter.
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(FRAME)
        for ((lang, qualifier) in LANGUAGES) {
            RuntimeEnvironment.setQualifiers("$qualifier-w227dp-h227dp-round-watch-xhdpi")
            val dir = File(root, lang).apply { mkdirs() }

            Watch(WearDotSkin.KLASSIK, SceneId.WIESE).shoot {
                playTo(7) { it.relativeToZone() in before(it, 0.9f, 0.6f) }
                save(File(dir, "wear-01-gameplay.png"))
            }
            Watch(WearDotSkin.KLASSIK, SceneId.WIESE).shoot {
                step(1.0)
                save(File(dir, "wear-02-ready.png"))
            }
            Watch(WearDotSkin.BIENE, SceneId.WUESTE, Twist.FAKE).shoot {
                // Der Vogel steht neben der Bombenkette, nicht darauf.
                playTo(33) {
                    it.hasFakeZone && it.relativeToZone() in before(it, 1.6f, 0.3f) &&
                        cos(it.angle - it.fakeZoneCenter) < cos(it.fakeZoneHalf() + 0.3f)
                }
                save(File(dir, "wear-03-twist.png"))
            }
            Watch(WearDotSkin.LAVA, SceneId.STADT, best = 21).shoot {
                playTo(34) { true }
                while (controller.phase == GamePhase.RUNNING) {
                    val g = controller.game
                    val edge = -g.effectiveZoneHalf()
                    if (g.relativeToZone() in (edge - g.dotSpeed() * 0.045f)..edge) controller.tap()
                    step(0.016)
                }
                while (controller.phase != GamePhase.OVER) step(0.016)
                step(1.5)
                check(controller.bestScore == controller.score) { "Rekord ${controller.bestScore}, Score ${controller.score}" }
                save(File(dir, "wear-04-gameover.png"))
            }
            Watch(WearDotSkin.PINGUIN, SceneId.BERG, Twist.GHOST).shoot {
                playTo(17) { it.relativeToZone() in (it.fogStart() - 0.25f)..(it.fogStart() + 0.05f) }
                save(File(dir, "wear-05-nebel.png"))
            }
        }
    }

    /** Die Spuren auf der Uhr, zur Kontrolle; kein Store-Motiv. */
    @Test
    fun spuren() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(FRAME)
        RuntimeEnvironment.setQualifiers("de-w227dp-h227dp-round-watch-xhdpi")
        val dir = File(System.getenv("SHOTS_DIR"), "spuren").apply { mkdirs() }
        TrailId.entries.filter { it != TrailId.KEINE }.forEach { trail ->
            Watch(WearDotSkin.KLASSIK, SceneId.WIESE, trail = trail).shoot {
                playTo(5) { it.relativeToZone() in before(it, 0.5f, 0.2f) }
                save(File(dir, "uhr-${trail.name.lowercase()}.png"))
            }
        }
    }

    /** Fenster vor der Zone, in Bogenmaß vor ihrer vorderen Kante. */
    private fun before(g: TimingGame, from: Float, to: Float): ClosedFloatingPointRange<Float> {
        val edge = -g.effectiveZoneHalf()
        return (edge - from)..(edge - to)
    }

    /** Eine Uhr mit eigenem Stand und eigenem Fenster. */
    private class Watch(skin: WearDotSkin, scene: SceneId, vararg twists: Twist, best: Int = 150, trail: TrailId = TrailId.KEINE) {
        private val window = Robolectric.buildActivity(ComponentActivity::class.java)
        private val activity: ComponentActivity
        val controller: WearGameController
        private val scratch = if (trail == TrailId.KEINE) null else Canvas(Bitmap.createBitmap(454, 454, Bitmap.Config.ARGB_8888))

        init {
            val app = RuntimeEnvironment.getApplication()
            app.getSharedPreferences("punkt_wear", Context.MODE_PRIVATE).edit().clear()
                .putInt("best", best)
                .putString("selected_skin", skin.name)
                .putString("selected_scene", scene.name)
                .putString("selected_trail", trail.name)
                .putStringSet("owned_scenes", SceneId.entries.map { it.name }.toSet())
                .putString("twists_explained", Twist.entries.joinToString(",") { it.name })
                .commit()
            activity = window.setup().get()
            controller = WearGameController(app)
            controller.game.twistOverride = twists.toSet()
            activity.setContent { WearGameScreen(controller) }
            step(0.5)
        }

        /**
         * Ein Motiv, danach geht das Fenster zu. Bliebe es offen, liefe der
         * Lauf weiter und schriebe seinen Rekord in den Stand des nächsten.
         */
        fun shoot(motif: Watch.() -> Unit) {
            motif()
            window.pause().stop().destroy()
            controller.release()
        }

        fun step(seconds: Double) {
            repeat((seconds / 0.016).toInt().coerceAtLeast(1)) {
                shadowOf(Looper.getMainLooper()).idleFor(FRAME)
                // Eine Spur entsteht beim Zeichnen, und von selbst malt
                // Robolectric nichts: ohne das läge nie etwas auf der Bahn.
                scratch?.let { activity.window.decorView.draw(it) }
            }
            // Robolectric merkt sich jeden Trace-Abschnitt; bei tausenden
            // Bildern ist sonst der Speicher voll.
            ShadowTrace.reset()
        }

        /** Spielt bis [target] und löst aus, sobald Banner und Treffer-Text weg sind und [ready] passt. */
        fun playTo(target: Int, ready: (TimingGame) -> Boolean) {
            val g = controller.game
            var sinceHit = 0
            repeat(12_000) {
                check(controller.phase != GamePhase.DYING) { "Bot gestorben bei ${controller.score}" }
                val quiet = sinceHit > 20 && controller.recordBannerTimeLeft <= 0f && controller.perfectPoints == 0
                if (controller.score >= target && quiet && ready(g)) return
                val before = controller.score
                val rel = g.relativeToZone()
                val half = g.effectiveZoneHalf()
                val perfect = g.perfectHalf()
                // Nach dem Ziel nur noch normale Treffer: +1 statt Bonus,
                // sonst rennt der Score am Motiv vorbei.
                val hit = if (controller.score < target - 5) abs(rel) <= perfect * 0.6f else rel in (perfect * 1.2f)..(half * 0.95f)
                if (hit) controller.tap()
                // Erst der Start setzt den Zufall neu; ab hier ist der Lauf wiederholbar.
                if (before == 0 && controller.score == 1) g.reseed(SEED)
                sinceHit = if (controller.score != before) 0 else sinceHit + 1
                step(0.016)
            }
            error("Motiv nicht erreicht (Score ${controller.score})")
        }

        /** Speichert das Bild rund ausgestanzt: Die Ecken sieht auf der Uhr niemand. */
        fun save(file: File) {
            val view = activity.window.decorView
            val shot = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(shot))
            val round = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            Canvas(round).run {
                drawColor(Color.BLACK)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = BitmapShader(shot, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                }
                drawCircle(view.width / 2f, view.height / 2f, view.width / 2f, paint)
            }
            // Play will Bilder ohne Alphakanal.
            round.setHasAlpha(false)
            file.outputStream().use { round.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private companion object {
        val FRAME: Duration = Duration.ofMillis(16)
        const val SEED = 20260928L
        val LANGUAGES = listOf("de" to "de-rDE", "en" to "en-rUS", "es" to "es-rES", "pt" to "pt-rBR", "fr" to "fr-rFR")
    }
}
