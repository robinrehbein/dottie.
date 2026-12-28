package de.robinrehbein.punkt.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.TimingGame
import de.robinrehbein.punkt.game.TrailId
import de.robinrehbein.punkt.ui.world.FxState
import de.robinrehbein.punkt.ui.world.drawTimingWorld
import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

/**
 * Die Spuren ohne Bildschirm, als Kontaktbogen `spuren.png`: Zeilen sind
 * die Spuren, Spalten ein Lauf in Bewegung — freie Fahrt (zwei Bilder für
 * die Animation) und die Bilder kurz nach einem Treffer, wenn Dottie
 * umdreht. Wie WorldShots ein Werkzeug: Ohne SHOTS_DIR tut es nichts.
 */
class TrailShots {

    @Test
    fun spuren() {
        val root = System.getProperty("shots.dir") ?: System.getenv("SHOTS_DIR") ?: return
        val dir = File(root, "spuren").apply { mkdirs() }
        val scenes = listOf(SceneId.WIESE, SceneId.WELTRAUM)
        scenes.forEach { scene ->
            val sheet = Surface.makeRasterN32Premul(THUMB * COLS, THUMB * TrailId.entries.size)
            TrailId.entries.forEachIndexed { row, trail ->
                val game = TimingGame(Random(SEED)).apply { twistOverride = emptySet() }
                val fx = FxState()
                val tick = mutableIntStateOf(0)
                ImageComposeScene(W, H, Density(2.625f)) {
                    Canvas(Modifier.fillMaxSize()) {
                        tick.intValue // pro Bild neu zeichnen
                        drawTimingWorld(game, fx, SkinId.KLASSIK, scene, hour = 12, month = 6, trail = trail)
                    }
                }.use { s ->
                    var frame = 0
                    var sinceHit = -1
                    var hits = 0
                    var col = 0
                    while (col < COLS) {
                        if (sinceHit >= 0) sinceHit++
                        repeat(SUBSTEPS) {
                            game.update(DT / SUBSTEPS)
                            val rel = game.relativeToZone()
                            val core = game.perfectHalf() * 0.5f
                            if (rel >= -core && rel <= core) {
                                game.tap()
                                hits++
                                sinceHit = 0
                            }
                        }
                        check(game.phase == GamePhase.READY || game.phase == GamePhase.RUNNING)
                        tick.intValue = ++frame
                        Snapshot.sendApplyNotifications()
                        val img = s.render(frame * 16_666_667L)
                        val wanted = hits == SHOT_HIT && sinceHit in SHOTS
                        if (wanted) {
                            sheet.canvas.drawImageRect(
                                img,
                                Rect.makeXYWH((W - CROP) / 2f, H * 0.44f - CROP / 2f, CROP, CROP),
                                Rect.makeXYWH((col * THUMB).toFloat(), (row * THUMB).toFloat(), THUMB.toFloat(), THUMB.toFloat())
                            )
                            col++
                        }
                        img.close()
                    }
                }
            }
            File(dir, "spuren-${scene.name.lowercase()}.png")
                .writeBytes(sheet.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes)
        }
    }

    private companion object {
        const val W = 1080
        const val H = 2340
        const val CROP = 1080f
        const val THUMB = 400
        const val DT = 1f / 60f
        const val SUBSTEPS = 4
        const val SEED = 7
        const val SHOT_HIT = 5
        val SHOTS = setOf(0, 4, 10, 18, 26)
        val COLS = SHOTS.size
    }
}
