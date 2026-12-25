package de.robinrehbein.punkt.ui.share

import androidx.compose.runtime.SideEffect
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.compose.ui.use
import de.robinrehbein.punkt.game.CardFrame
import de.robinrehbein.punkt.game.CardPlan
import de.robinrehbein.punkt.game.CardStyle
import de.robinrehbein.punkt.game.Epithet
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SkinState
import de.robinrehbein.punkt.ui.theme.Bytesized
import de.robinrehbein.punkt.ui.theme.ScoreDigits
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
            val ziffern = ScoreDigits
            SideEffect {
                rendered = renderScoreCard(content, measurer, font, ziffern)
            }
        }.use { scene ->
            scene.render(0L).close()
            scene.render(16_000_000L).close()
        }
        val bitmap = checkNotNull(rendered)
        assertTrue(bitmap.width == 1080 && bitmap.height == 1350)
    }

    /**
     * Ein Beiname darf nicht verkleinert werden müssen: Auch der längste
     * steht im breitesten Rahmen in voller Größe auf seinem Schild.
     */
    @Test
    fun everyEpithetFitsTheOrnatestCardAtFullSize() {
        var widths = emptyMap<String, Int>()
        ImageComposeScene(width = 10, height = 10, density = Density(1f)) {
            val measurer = rememberTextMeasurer()
            val font = Bytesized
            SideEffect {
                widths = Epithet.entries
                    .flatMap { e -> listOf("de", "en", "es", "pt", "fr").map { CardStyle.label(e, it) } }
                    .associateWith {
                        measurer.measure(
                            text = it,
                            style = TextStyle(fontFamily = font, fontSize = CardPlan.EPITHET_SIZE.sp),
                            softWrap = false,
                            maxLines = 1,
                            density = Density(1f)
                        ).size.width
                    }
            }
        }.use { scene ->
            scene.render(0L).close()
            scene.render(16_000_000L).close()
        }
        val thickest = CardFrame.entries.maxOf { CardStyle.thickness(it) }
        // Dieselbe Rechnung wie in renderScoreCard: Rahmen, Luft, Schildrand.
        val room = CardPlan.WIDTH - 2f * (thickest * CardPlan.CELL + CardPlan.CELL * 4f) -
            CardPlan.CELL * 10f
        assertTrue(widths.isNotEmpty())
        widths.forEach { (title, width) ->
            assertTrue(width <= room, "$title ist $width px breit, Platz ist $room")
        }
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
                recordLine = "SÉRIE DE DÉFIS : 14 JOURS",
                recordHighlighted = true,
                challengeLine = "PEUX-TU FAIRE MIEUX ?"
            )
        )
        for ((fileName, content) in cases) {
            var rendered: ImageBitmap? = null
            ImageComposeScene(width = 10, height = 10, density = Density(1f)) {
                val measurer = rememberTextMeasurer()
                val font = Bytesized
                val ziffern = ScoreDigits
                SideEffect {
                    rendered = renderScoreCard(content, measurer, font, ziffern)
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
            val ziffern = ScoreDigits
            SideEffect {
                rendered = renderScoreCard(content, measurer, font, ziffern)
            }
        }.use { scene ->
            scene.render(0L).close()
            scene.render(16_000_000L).close()
        }
        val bitmap = checkNotNull(rendered)
        assertTrue(bitmap.width == 1080 && bitmap.height == 1350)
    }

    @Test
    fun reactiveSkinsReflectScoreAndPerfectStreakOnScoreCard() {
        val base = ScoreCardContent(
            score = -5,
            skin = SkinId.MEDAILLE,
            scene = SceneId.WIESE,
            frame = CardFrame.SCHLICHT,
            hour = 21,
            month = 10,
            perfectStreak = -3,
            dailyLine = null,
            epithet = null,
            pointsLine = "POINTS",
            sceneLine = "WORLD: MEADOW",
            recordLine = "BEST: 0",
            recordHighlighted = false,
            challengeLine = "BEAT THAT?"
        )
        assertEquals(
            SkinState(score = 0, perfectStreak = 0, hour = 21, month = 10),
            scoreCardSkinState(base)
        )
        val positive = base.copy(score = 42, perfectStreak = 4)
        assertEquals(
            SkinState(score = 42, perfectStreak = 4, hour = 21, month = 10),
            scoreCardSkinState(positive)
        )

        val dir = System.getProperty("shots.dir") ?: System.getenv("SHOTS_DIR")
        val out = dir?.let { File(it, "share").apply { mkdirs() } }
        val layout = CardStyle.layout(CardFrame.SCHLICHT)
        val u = layout.dotRadius * 2f / 13f
        val sampleX = (CardPlan.CENTER_X - layout.dotRadius + (5 + 0.5f) * u).toInt()
        val sampleY = (CardPlan.HEIGHT * layout.dot - layout.dotRadius + (9 + 0.5f) * u).toInt()

        fun renderCard(content: ScoreCardContent): ImageBitmap {
            var rendered: ImageBitmap? = null
            ImageComposeScene(width = 10, height = 10, density = Density(1f)) {
                val measurer = rememberTextMeasurer()
                val font = Bytesized
                val ziffern = ScoreDigits
                SideEffect {
                    rendered = renderScoreCard(content, measurer, font, ziffern)
                }
            }.use { scene ->
                scene.render(0L).close()
                scene.render(16_000_000L).close()
            }
            return checkNotNull(rendered)
        }

        fun card(
            skin: SkinId,
            score: Int,
            perfectStreak: Int = 0,
            scene: SceneId = SceneId.WIESE
        ) = ScoreCardContent(
            score = score,
            skin = skin,
            scene = scene,
            frame = CardFrame.SCHLICHT,
            hour = 12,
            month = 6,
            perfectStreak = perfectStreak,
            dailyLine = null,
            epithet = null,
            pointsLine = "POINTS",
            sceneLine = "WORLD: ${scene.name}",
            recordLine = "BEST: $score",
            recordHighlighted = score > 0,
            challengeLine = "BEAT THAT?"
        )

        val cases = listOf(
            Triple("scorecard-medaille-57.png", card(SkinId.MEDAILLE, score = 57), card(SkinId.MEDAILLE, score = 0)),
            Triple("scorecard-thermo-35.png", card(SkinId.THERMO, score = 35), card(SkinId.THERMO, score = 0)),
            Triple("scorecard-chamaeleon-30.png", card(SkinId.CHAMAELEON, score = 30), card(SkinId.CHAMAELEON, score = 0)),
            Triple(
                "scorecard-kombo-5x.png",
                card(SkinId.KOMBO, score = 20, perfectStreak = 5),
                card(SkinId.KOMBO, score = 20, perfectStreak = 0)
            )
        )
        for ((fileName, activeContent, zeroContent) in cases) {
            val activeBitmap = renderCard(activeContent)
            val zeroBitmap = renderCard(zeroContent)
            val activePixel = activeBitmap.asSkiaBitmap().getColor(sampleX, sampleY).toLong() and 0xFFFFFFFFL
            val zeroPixel = zeroBitmap.asSkiaBitmap().getColor(sampleX, sampleY).toLong() and 0xFFFFFFFFL
            val expectedActive = CardPlan.dotCell(activeContent.skin, scoreCardSkinState(activeContent), 5, 9)
            val expectedZero = CardPlan.dotCell(zeroContent.skin, scoreCardSkinState(zeroContent), 5, 9)
            assertEquals(expectedActive, activePixel, "Active pixel mismatch for ${activeContent.skin}")
            assertEquals(expectedZero, zeroPixel, "Zero pixel mismatch for ${zeroContent.skin}")
            assertTrue(
                activePixel != zeroPixel,
                "Expected reactive skin ${activeContent.skin} to differ at ($sampleX,$sampleY): $activePixel vs $zeroPixel"
            )
            if (out != null) {
                val data = Image.makeFromBitmap(activeBitmap.asSkiaBitmap())
                    .encodeToData(EncodedImageFormat.PNG)!!
                File(out, fileName).writeBytes(data.bytes)
                println("-> share/$fileName")
            }
        }
    }
}
