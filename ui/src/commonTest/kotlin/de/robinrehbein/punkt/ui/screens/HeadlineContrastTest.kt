package de.robinrehbein.punkt.ui.screens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import de.robinrehbein.punkt.game.DayCycle
import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import de.robinrehbein.punkt.ui.world.CloudColor
import de.robinrehbein.punkt.ui.world.GrassShineCore
import de.robinrehbein.punkt.ui.world.ZoneCoreHalo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * „GAME OVER“ und „REKORD GEKNACKT!“ waren orange vor orangem Himmel. Hier
 * steht für jede Welt und jede Himmelsstufe fest, dass die Schrift sich
 * abhebt — wer eine Himmelsfarbe ändert oder eine Welt dazulegt, merkt es.
 */
class HeadlineContrastTest {

    private fun argb(color: Color): Long = color.toArgb().toLong() and 0xFFFFFFFFL

    private fun contrast(a: Long, b: Long): Float {
        val la = relativeLuminance(a)
        val lb = relativeLuminance(b)
        return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
    }

    /** Was sich vom Hintergrund abhebt: die Füllung oder ihre Kontur. */
    private fun outlined(fill: Color, background: Long): Float =
        maxOf(contrast(argb(fill), background), contrast(argb(HeadlineOutline), background))

    /** Jeder Himmel jeder Welt, dazu die Wolken, hinter denen er liegt. */
    private fun backgrounds(): List<Pair<String, Long>> = SceneId.entries.flatMap { scene ->
        (0..6).flatMap { stage ->
            listOfNotNull(
                "$scene Himmel $stage" to ScenePaint.of(scene).sky[stage],
                DayCycle.cloud(scene, stage)?.let { "$scene Wolke $stage" to it },
                DayCycle.cloud(scene, stage)?.let { "$scene Wolkenkante $stage" to DayCycle.cloudLight(scene, stage) }
            )
        }
    }

    @Test
    fun `die Schlagzeile hebt sich im Lauf von jedem Himmel ab`() {
        for ((name, color) in backgrounds()) {
            assertTrue(outlined(HeadlineOrange, color) >= 3f, "$name: ${outlined(HeadlineOrange, color)}")
        }
        // Auch vor allem, was es heute noch nicht gibt (und den Tönen
        // zwischen zwei Stufen): Grau durchläuft jede Helligkeit.
        for (v in 0L..255L) {
            val grey = 0xFF000000L or (v shl 16) or (v shl 8) or v
            assertTrue(outlined(HeadlineOrange, grey) >= 3f, "Grau $v: ${outlined(HeadlineOrange, grey)}")
        }
        // Die Kontur nützt nur, wenn sich die Füllung auch von ihr abhebt.
        assertTrue(contrast(argb(HeadlineOrange), argb(HeadlineOutline)) >= 4.5f)
    }

    @Test
    fun `die Schlagzeile hebt sich auch vor dem abgedunkelten Himmel ab`() {
        for ((name, color) in backgrounds()) {
            val dimmed = underGameOverScrim(color)
            assertTrue(outlined(HeadlineOrange, dimmed) >= 3f, "$name: ${outlined(HeadlineOrange, dimmed)}")
        }
    }

    @Test
    fun `der Rekord im Startbild hebt sich von Himmel und Wolken ab`() {
        for ((name, color) in backgrounds()) {
            assertTrue(outlined(Color.White, color) >= 3f, "$name: ${outlined(Color.White, color)}")
        }
    }

    @Test
    fun `Weiss und Gelb sind im Game-Over ueber allem lesbar`() {
        val zone = listOf(
            "Zonenkern" to argb(GrassShineCore),
            "Zonensaum" to argb(ZoneCoreHalo),
            "Wolke" to argb(CloudColor)
        )
        for ((name, color) in backgrounds() + zone) {
            val dimmed = underGameOverScrim(color)
            assertTrue(contrast(argb(Color.White), dimmed) >= 3f, "weiß, $name: ${contrast(argb(Color.White), dimmed)}")
            assertTrue(contrast(0xFFFFE95E, dimmed) >= 3f, "gelb, $name: ${contrast(0xFFFFE95E, dimmed)}")
        }
    }

    @Test
    fun `abgedunkelt wird erst nach dem Sturz`() {
        for (phase in listOf(GamePhase.READY, GamePhase.RUNNING, GamePhase.DYING)) {
            assertEquals(0f, gameOverScrimAlpha(phase, elapsed = 5f, reducedMotion = false), "$phase")
            assertEquals(0f, gameOverScrimAlpha(phase, elapsed = 5f, reducedMotion = true), "$phase")
        }
        assertEquals(0f, gameOverScrimAlpha(GamePhase.OVER, elapsed = 0f, reducedMotion = false))
        assertEquals(GAME_OVER_SCRIM_ALPHA, gameOverScrimAlpha(GamePhase.OVER, elapsed = 0.3f, reducedMotion = false))
        // Weniger Bewegung: kein Blenden, sofort das fertige Bild.
        assertEquals(GAME_OVER_SCRIM_ALPHA, gameOverScrimAlpha(GamePhase.OVER, elapsed = 0f, reducedMotion = true))
    }
}
