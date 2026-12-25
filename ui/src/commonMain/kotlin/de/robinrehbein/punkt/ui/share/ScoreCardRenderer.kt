package de.robinrehbein.punkt.ui.share

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import de.robinrehbein.punkt.game.CardFrame
import de.robinrehbein.punkt.game.CardPlan
import de.robinrehbein.punkt.game.CardRect
import de.robinrehbein.punkt.game.CardStyle
import de.robinrehbein.punkt.game.FrameTone
import de.robinrehbein.punkt.game.MedalPaint
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SkinState
import de.robinrehbein.punkt.ui.world.OutlineColor
import de.robinrehbein.punkt.ui.world.drawGroundStyle
import de.robinrehbein.punkt.ui.world.drawPixelCircle

/**
 * Was auf der Karte steht. Alle Zeichenketten kommen fertig von außen:
 * Sie hängen an der Sprache der Oberfläche, und die kennt weder `:core`
 * noch diese Datei — nur der Bildschirm, der sie aus den Ressourcen
 * liest.
 *
 * [hour] und [month] sind das Kleid des Moments, in dem geteilt wird:
 * TAGESZEIT und JAHRESZEIT sollen auf der Karte nicht ewig Mittag im
 * Juni zeigen. Bewegte Skins stehen dagegen still — ein geteiltes Bild
 * ist ein Standbild.
 */
data class ScoreCardContent(
    val score: Int,
    val skin: SkinId,
    val scene: SceneId,
    val frame: CardFrame,
    val hour: Int,
    val month: Int,
    /** Peak-Perfekt-Serie des Laufs für den reaktiven KOMBO-Skin. */
    val perfectStreak: Int = 0,
    /** Der Daily-Hinweis über dem Beinamen — null außerhalb der Challenge. */
    val dailyLine: String?,
    /** Der Beiname, schon in der Sprache der Oberfläche — null in den ersten Läufen. */
    val epithet: String?,
    val pointsLine: String,
    val sceneLine: String,
    val recordLine: String,
    /** Ist die REKORD-Zeile eine Feier? Dann steht sie in Gold. */
    val recordHighlighted: Boolean,
    val challengeLine: String
)

/**
 * Die geteilte Score-Karte als Bild — eine Zeichnung für beide Apps.
 *
 * Bis v2.26 stand sie in `app/.../share/ScoreCard.kt` und malte mit
 * `android.graphics`. Auf dem iPhone gab es sie deshalb gar nicht, und
 * der TEILEN-Knopf im Game-Over fehlte dort. Der naheliegende Weg
 * dorthin wäre ein zweiter Port gewesen — dieselbe Karte ein zweites
 * Mal beschrieben, mit derselben Aussicht wie beim SpriteKit-Port des
 * Spiels: Sie laufen auseinander.
 *
 * Stattdessen steht die Geometrie als Datentabelle in `:core`
 * ([CardPlan], wie [CardStyle.frameRects] vorher), und hier wird sie
 * einmal ausgemalt — mit denselben Compose-Bausteinen, mit denen auch
 * die Spielwelt zeichnet ([drawPixelCircle]).
 *
 * Was dabei NICHT gleich bleiben kann, ist das Rastern der Schrift:
 * `android.graphics` und Compose setzen dieselbe Pixelschrift nicht
 * Pixel für Pixel identisch. Geometrie, Farben und Raster sind es —
 * und ein Test in `:core` hält sie fest.
 */
fun renderScoreCard(
    content: ScoreCardContent,
    measurer: TextMeasurer,
    font: FontFamily,
    /** Nur für die große Punktzahl, siehe `ScoreDigits`. */
    scoreFont: FontFamily
): ImageBitmap {
    val blatt = ImageBitmap(CardPlan.WIDTH, CardPlan.HEIGHT)
    CanvasDrawScope().draw(
        // Dichte 1: Die Karte rechnet in ihren eigenen Pixeln, nicht in
        // denen des Geräts. Ein iPhone mit dreifacher Dichte soll
        // dieselben 1080 mal 1350 Pixel abliefern wie ein Telefon mit
        // zweifacher — sonst hinge die Größe der geteilten Datei am
        // Bildschirm dessen, der teilt.
        density = Density(1f),
        layoutDirection = LayoutDirection.Ltr,
        canvas = Canvas(blatt),
        size = Size(CardPlan.WIDTH.toFloat(), CardPlan.HEIGHT.toFloat())
    ) {
        drawScoreCard(content, measurer, font, scoreFont)
    }
    return blatt
}

/** Dichte 1 — siehe [renderScoreCard]. */
private val EINS = Density(1f)

private val GOLD = Color(FrameTone.GOLD.argb)
private val ACCENT = Color(FrameTone.ACCENT.argb)

internal fun scoreCardSkinState(content: ScoreCardContent): SkinState = SkinState(
    score = content.score.coerceAtLeast(0),
    perfectStreak = content.perfectStreak.coerceAtLeast(0),
    hour = content.hour,
    month = content.month
)

private fun DrawScope.drawScoreCard(
    content: ScoreCardContent,
    measurer: TextMeasurer,
    font: FontFamily,
    scoreFont: FontFamily
) {
    // Wo die Zeilen sitzen, hängt am Rahmen: Die breiten Stufen schieben
    // den Inhalt nach innen, SCHLICHT nicht. Siehe CardStyle.layout.
    val layout = CardStyle.layout(content.frame)
    val hoehe = CardPlan.HEIGHT.toFloat()
    val frameInset = CardStyle.thickness(content.frame) * CardPlan.CELL + CardPlan.CELL * 4f
    val maxTextWidth = (CardPlan.WIDTH - 2f * frameInset).coerceAtLeast(CardPlan.WIDTH * 0.5f)

    // Himmel, Wolken und Boden aus der gewählten Kulisse — sonst sähe
    // niemand außer der Besitzerin, welche sie trägt. Der Boden ist der
    // Boden des Spiels, mit derselben Routine gezeichnet (siehe
    // CardPlan.ground): Die Karte zeigt die Welt, wie man sie spielt.
    fuellen(CardPlan.background(content.scene, content.score))
    CardPlan.ground(content.scene)?.let { drawGroundStyle(CardPlan.CELL, CardPlan.groundY(), it) }

    zeile(measurer, font, "DOTTIE.", hoehe * layout.title, layout.titleSize, Color.White, maxTextWidth)

    // Unter dem Titel wird gestapelt, nicht gesetzt: Daily-Hinweis und
    // Beiname können einzeln oder zusammen auftreten, und zwei feste
    // Zeilen ständen im Leerfall schief.
    var subline = hoehe * layout.subline
    content.dailyLine?.takeIf { it.isNotBlank() }?.let {
        zeile(measurer, font, it, subline, layout.sublineSize, GOLD, maxTextWidth)
        subline += hoehe * CardPlan.DAILY_GAP
    }
    content.epithet?.takeIf { it.isNotBlank() }?.let { titel ->
        // Der Beiname bekommt ein dunkles Schild statt nur einen
        // Schatten: In dieser Höhe stehen die Wolken, und heller Text auf
        // heller Wolke ist genau die Stelle, an der eine geteilte Karte
        // unleserlich wird.
        val initialMass = messen(measurer, font, titel, CardPlan.EPITHET_SIZE)
        val plaqueMaxText = (maxTextWidth - CardPlan.CELL * 10f).coerceAtLeast(maxTextWidth * 0.5f)
        val fitSize = fittedCardFontSize(CardPlan.EPITHET_SIZE, initialMass.size.width.toFloat(), plaqueMaxText)
        val mass = if (fitSize < CardPlan.EPITHET_SIZE) {
            messen(measurer, font, titel, fitSize)
        } else {
            initialMass
        }
        val schild = CardPlan.plaque(subline, mass.size.width / 2f)
        fuellen(schild.rects)
        setzen(mass, schild.baseline, GOLD)
    }

    // Punkt im gewählten Skin, mittig über dem Score — als Kugel, wie
    // er über die Bahn fliegt (CardPlan.dotCell). Reaktive Skins zeigen
    // den Punktestand und die höchste Perfekt-Serie des Laufs; bewegte
    // Skins bleiben auf dem Standbild bei elapsed = 0f stehen.
    val kleid = scoreCardSkinState(content)
    val dotY = hoehe * layout.dot
    drawPixelCircle(
        outline = OutlineColor,
        centerX = CardPlan.CENTER_X,
        centerY = dotY,
        radius = layout.dotRadius
    ) { col, row -> Color(CardPlan.dotCell(content.skin, kleid, col, row)) }
    fuellen(CardPlan.dotDetails(content.skin, kleid, dotY, layout.dotRadius))

    zeile(
        measurer, scoreFont, content.score.toString(),
        hoehe * CardPlan.SCORE, CardPlan.SCORE_SIZE, Color.White, maxTextWidth
    )
    zeile(
        measurer, font, content.pointsLine,
        hoehe * CardPlan.POINTS, CardPlan.POINTS_SIZE, Color.White, maxTextWidth
    )
    // Die Kulisse steht klein neben PUNKTE: Sie ist Teil der Sammlung,
    // aber sie ist nicht die Nachricht der Karte.
    zeile(
        measurer, font, content.sceneLine,
        hoehe * CardPlan.SCENE, CardPlan.SCENE_SIZE, Color.White, maxTextWidth
    )
    zeile(
        measurer, font, content.recordLine,
        hoehe * CardPlan.RECORD, CardPlan.RECORD_SIZE,
        if (content.recordHighlighted) GOLD else Color.White, maxTextWidth
    )

    CardPlan.medal(content.score)?.let { medaille ->
        fuellen(medaille.ribbon)
        drawPixelCircle(
            color = Color(MedalPaint.body(medaille.tier)),
            outline = OutlineColor,
            centerX = medaille.centerX,
            centerY = medaille.centerY,
            radius = medaille.radius,
            shade = Color(MedalPaint.shade(medaille.tier))
        )
        fuellen(medaille.face)
    }

    // Die Aufforderung sitzt bei den breiten Rahmen weiter innen — bei
    // 94,5 % läge sie unter der Prachtstufe.
    zeile(
        measurer, font, content.challengeLine,
        hoehe * layout.challenge, CardPlan.CHALLENGE_SIZE, ACCENT, maxTextWidth
    )

    // Der Rahmen kommt zuletzt: Er liegt über Kulisse UND Schrift, damit
    // an der Kante nichts durchscheint.
    fuellen(CardPlan.frame(content.frame))
}

/** Eine Rechteckliste aus dem Bauplan, in ihrer Reihenfolge. */
private fun DrawScope.fuellen(rects: List<CardRect>) {
    rects.forEach {
        drawRect(Color(it.color), Offset(it.x, it.y), Size(it.w, it.h))
    }
}

private fun messen(
    measurer: TextMeasurer,
    font: FontFamily,
    text: String,
    size: Float
): TextLayoutResult = measurer.measure(
    text = AnnotatedString(text),
    style = TextStyle(fontFamily = font, fontSize = size.sp),
    softWrap = false,
    maxLines = 1,
    density = EINS
)

/**
 * Ein gemessener Text, mittig auf [baseline].
 *
 * `android.graphics` setzte Text auf eine Grundlinie, Compose auf die
 * obere Kante seines Kastens — die Differenz ist genau
 * [TextLayoutResult.firstBaseline]. Ohne diese Umrechnung säße jede
 * Zeile der Karte um eine Zeilenhöhe zu tief.
 */
private fun DrawScope.setzen(mass: TextLayoutResult, baseline: Float, color: Color, versatz: Float = 0f) {
    drawText(
        textLayoutResult = mass,
        color = color,
        topLeft = Offset(
            CardPlan.CENTER_X - mass.size.width / 2f + versatz,
            baseline - mass.firstBaseline + versatz
        )
    )
}

internal fun fittedCardFontSize(
    requestedSize: Float,
    measuredWidth: Float,
    maxWidth: Float
): Float {
    if (!requestedSize.isFinite() || requestedSize <= 0f ||
        !measuredWidth.isFinite() || !maxWidth.isFinite() ||
        measuredWidth <= maxWidth || measuredWidth <= 0f || maxWidth <= 0f
    ) {
        return requestedSize
    }
    return (requestedSize * (maxWidth / measuredWidth)).coerceAtLeast(requestedSize * 0.5f)
}

/** Eine Zeile mit dem dunklen Schatten dahinter, den die Karte immer hatte. */
private fun DrawScope.zeile(
    measurer: TextMeasurer,
    font: FontFamily,
    text: String,
    baseline: Float,
    size: Float,
    color: Color,
    maxWidth: Float
) {
    val initialMass = messen(measurer, font, text, size)
    val fitSize = fittedCardFontSize(size, initialMass.size.width.toFloat(), maxWidth)
    val mass = if (fitSize < size) messen(measurer, font, text, fitSize) else initialMass
    setzen(mass, baseline, OutlineColor, versatz = fitSize * CardPlan.SHADOW)
    setzen(mass, baseline, color)
}
