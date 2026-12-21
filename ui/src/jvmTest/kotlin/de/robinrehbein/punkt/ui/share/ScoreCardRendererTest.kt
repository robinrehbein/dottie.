package de.robinrehbein.punkt.ui.share

import androidx.compose.runtime.SideEffect
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import de.robinrehbein.punkt.game.CardFrame
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.ui.theme.Bytesized
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

class ScoreCardRendererTest {

    @Test
    fun fittedCardFontSizeKeepsFittingLinesUntouched() {
        assertEquals(68f, fittedCardFontSize(68f, measuredWidth = 400f, maxWidth = 800f))
        assertEquals(68f, fittedCardFontSize(68f, measuredWidth = 800f, maxWidth = 800f))
    }

    @Test
    fun fittedCardFontSizeScalesOverflowProportionallyWithHalfFloor() {
        assertEquals(34f, fittedCardFontSize(68f, measuredWidth = 1600f, maxWidth = 800f))
        assertEquals(51f, fittedCardFontSize(68f, measuredWidth = 1200f, maxWidth = 900f))
        assertEquals(34f, fittedCardFontSize(68f, measuredWidth = 4000f, maxWidth = 800f))
    }

    @Test
    fun fittedCardFontSizeGuardsNonPositiveWidths() {
        assertEquals(68f, fittedCardFontSize(68f, measuredWidth = 0f, maxWidth = 800f))
        assertEquals(68f, fittedCardFontSize(68f, measuredWidth = 900f, maxWidth = 0f))
        assertEquals(68f, fittedCardFontSize(68f, measuredWidth = Float.NaN, maxWidth = 800f))
        assertEquals(68f, fittedCardFontSize(68f, measuredWidth = 900f, maxWidth = Float.POSITIVE_INFINITY))
    }

    @Test
    fun blankEpithetAndDailyLineRenderCleanly() {
        var rendered: ImageBitmap? = null
        val content = ScoreCardContent(
            score = 12,
            skin = SkinId.KLASSIK,
            scene = SceneId.WIESE,
            frame = CardFrame.SCHLICHT,
            hour = 12,
            month = 6,
            dailyLine = "   ",
            epithet = "   ",
            pointsLine = "POINTS",
            sceneLine = "WORLD: MEADOW",
            recordLine = "BEST: 12",
            recordHighlighted = false,
            challengeLine = "BEAT THAT?"
        )
        ImageComposeScene(width = 10, height = 10, density = Density(1f)) {
            val measurer = rememberTextMeasurer()
            val font = Bytesized
            SideEffect {
                rendered = renderScoreCard(content, measurer, font)
            }
        }.use { scene ->
            scene.render(0L).close()
            scene.render(16_000_000L).close()
        }
        val bitmap = checkNotNull(rendered)
        assertTrue(bitmap.width == 1080 && bitmap.height == 1350)
    }

    @Test
    fun localizedOrnateCardsRenderCleanly() {
        val dir = System.getProperty("shots.dir") ?: System.getenv("SHOTS_DIR")
        val out = dir?.let { File(it, "share").apply { mkdirs() } }
        val cases = listOf(
            "scorecard-pt-krone.png" to ScoreCardContent(
                score = 57,
                skin = SkinId.GOLD,
                scene = SceneId.WELTRAUM,
                frame = CardFrame.KRONE,
                hour = 12,
                month = 6,
                dailyLine = "DESAFIO DIÁRIO",
                epithet = "SCHARFSCHUETZE",
                pointsLine = "PONTOS",
                sceneLine = "MUNDO: ESPAÇO",
                recordLine = "SEQUÊNCIA DIÁRIA: 14 DIAS",
                recordHighlighted = true,
                challengeLine = "CONSEGUE SUPERAR?"
            ),
            "scorecard-fr-pracht.png" to ScoreCardContent(
                score = 33,
                skin = SkinId.KOI,
                scene = SceneId.BERG,
                frame = CardFrame.PRACHT,
                hour = 12,
                month = 6,
                dailyLine = "DÉFI DU JOUR",
                epithet = "STAMMGAST",
                pointsLine = "POINTS",
                sceneLine = "MONDE : MONTAGNE",
                recordLine = "SÉRIE DU JOUR : 14 JOURS",
                recordHighlighted = true,
                challengeLine = "PEUX-TU FAIRE MIEUX ?"
            )
        )
        for ((fileName, content) in cases) {
            var rendered: ImageBitmap? = null
            ImageComposeScene(width = 10, height = 10, density = Density(1f)) {
                val measurer = rememberTextMeasurer()
                val font = Bytesized
                SideEffect {
                    rendered = renderScoreCard(content, measurer, font)
                }
            }.use { scene ->
                scene.render(0L).close()
                scene.render(16_000_000L).close()
            }
            val bitmap = checkNotNull(rendered) { "Score card did not render: $fileName" }
            assertTrue(bitmap.width == 1080 && bitmap.height == 1350)
            if (out != null) {
                val data = Image.makeFromBitmap(bitmap.asSkiaBitmap())
                    .encodeToData(EncodedImageFormat.PNG)!!
                File(out, fileName).writeBytes(data.bytes)
                println("-> share/$fileName")
            }
        }
    }

    @Test
    fun extremelyLongLinesOnKroneFrameRenderSingleLineCleanly() {
        var rendered: ImageBitmap? = null
        val content = ScoreCardContent(
            score = 999,
            skin = SkinId.REGENBOGEN,
            scene = SceneId.WELTRAUM,
            frame = CardFrame.KRONE,
            hour = 12,
            month = 6,
            dailyLine = "DESAFIO DIÁRIO · SEQUÊNCIA EXTRAORDINÁRIA",
            epithet = "UNSTOPPABLE REACTION MASTER LEGEND",
            pointsLine = "PONTOS",
            sceneLine = "MUNDO: ESPAÇO SIDERAL INFINITO",
            recordLine = "SEQUÊNCIA DIÁRIA: 365 DIAS SEGUIDOS",
            recordHighlighted = true,
            challengeLine = "CONSEGUE SUPERAR ESSE RECORDE HOJE?"
        )
        ImageComposeScene(width = 10, height = 10, density = Density(1f)) {
            val measurer = rememberTextMeasurer()
            val font = Bytesized
            SideEffect {
                rendered = renderScoreCard(content, measurer, font)
            }
        }.use { scene ->
            scene.render(0L).close()
            scene.render(16_000_000L).close()
        }
        val bitmap = checkNotNull(rendered)
        assertTrue(bitmap.width == 1080 && bitmap.height == 1350)
    }
}
