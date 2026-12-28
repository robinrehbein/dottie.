package de.robinrehbein.punkt.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.robinrehbein.punkt.game.CardFrame
import de.robinrehbein.punkt.game.CardStyle
import de.robinrehbein.punkt.game.FrameRect
import de.robinrehbein.punkt.game.MedalId
import de.robinrehbein.punkt.game.MedalPaint
import de.robinrehbein.punkt.ui.components.UI_BEVEL_EDGE
import de.robinrehbein.punkt.ui.components.drawFaceBevel
import de.robinrehbein.punkt.ui.resources.Res
import de.robinrehbein.punkt.ui.resources.daily
import de.robinrehbein.punkt.ui.theme.Bytesized
import de.robinrehbein.punkt.ui.theme.ScoreDigits
import de.robinrehbein.punkt.ui.world.DotBody
import de.robinrehbein.punkt.ui.world.DotShine
import de.robinrehbein.punkt.ui.world.GRID
import de.robinrehbein.punkt.ui.world.OutlineColor
import de.robinrehbein.punkt.ui.world.PanelSand
import de.robinrehbein.punkt.ui.world.drawPixelCircle
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

// Bausteine, die mehrere Overlays teilen: Score-Stil, Punkte-HUD,
// Pixel-Panel, Medaille und die Familien-Überschrift. Bis v2.27 Teil von
// GameOverlays.kt (aufgeteilt nach Plan 8.4).

/**
 * Der Score-Stil mit hartem Pixel-Schatten. Als @Composable-Getter, weil
 * [Bytesized] die Schrift ueber Compose Resources laedt.
 */
val ScoreShadowStyle: TextStyle
    @Composable get() = TextStyle(
        fontFamily = Bytesized,
        shadow = Shadow(color = OutlineColor, offset = Offset(4f, 4f), blurRadius = 0f)
    )

/**
 * Titelgröße für Vollbild-Overlays (Einstellungen, Statistik, Hilfe):
 * auf normalen Telefonen unverändert `baseSp` (gedeckelt bei 1,2× fontScale),
 * auf sehr schmalen Fenstern (z. B. Cover-/Split-Screen) so skaliert,
 * dass lange Einzelwörter („EINSTELLUNGEN“, „CONFIGURAÇÕES“,
 * „ESTADÍSTICAS“) nie mitten im Wort umbrechen.
 */
internal fun safeFontScale(fontScale: Float): Float =
    if (fontScale.isFinite() && fontScale > 0f) fontScale else 1f

/** Standard-Zeilenhöhe als Vielfaches der gekappten Schriftgröße (verhindert Material3-bodyLarge-24sp-Leck bei großem fontScale). */
internal const val PROPORTIONAL_LINE_HEIGHT_FACTOR = 1.22f

internal fun proportionalLineHeight(
    fontSize: TextUnit,
    factor: Float = PROPORTIONAL_LINE_HEIGHT_FACTOR
): TextUnit = (fontSize.value * factor).sp

/**
 * Ersetzt ein reguläres Leerzeichen vor französischer Interpunktion
 * (` !`, ` ?`, ` :`, ` ;`) durch ein geschütztes Leerzeichen (`U+00A0`,
 * in `Bytesized` enthalten), damit Compose Satzzeichen beim Umbruch nie
 * allein auf die nächste Zeile schiebt.
 */
internal fun bindSpacedPunctuation(text: String): String = text
    .replace(" !", "\u00A0!")
    .replace(" ?", "\u00A0?")
    .replace(" :", "\u00A0:")
    .replace(" ;", "\u00A0;")

internal fun overlayTitleSize(
    maxWidth: Dp,
    text: String,
    fontScale: Float,
    baseSp: Float = 32f,
    horizontalMargin: Dp = 48.dp,
    maxFontScale: Float = 1.2f
): TextUnit {
    val safeFontScale = safeFontScale(fontScale)
    val cappedVisualSp = baseSp * safeFontScale.coerceAtMost(maxFontScale)
    val longestWord = text.split(' ').maxOfOrNull { it.length }?.coerceAtLeast(1) ?: 1
    val availableDp = (maxWidth - horizontalMargin).value.coerceAtLeast(120f)
    val fittedVisualSp = (availableDp / (longestWord * 0.58f)).coerceAtLeast(18f)
    return (minOf(cappedVisualSp, fittedVisualSp) / safeFontScale).sp
}

/**
 * Einzeilige Schriftgröße für kurze Schlagzeilen („GAME OVER“, „TARDE DEMAIS“,
 * „¡PERFECTO! +2“) auf schmalen Fenstern: auf normalen Telefonen unverändert
 * `baseSp` (gedeckelt bei `maxFontScale`), auf sehr schmalen Displays so
 * skaliert, dass die ganze Zeile ohne Umbruch in [availableWidth] passt.
 */
internal fun singleLineFitSize(
    availableWidth: Dp,
    text: String,
    fontScale: Float,
    baseSp: Float,
    minSp: Float = 16f,
    maxFontScale: Float = 1.2f
): TextUnit {
    val safeFontScale = safeFontScale(fontScale)
    val cappedVisualSp = baseSp * safeFontScale.coerceAtMost(maxFontScale)
    val chars = text.length.coerceAtLeast(1)
    val availableDp = availableWidth.value.coerceAtLeast(24f)
    // Bytesized hat 0,50 em Laufweite plus 0,5 sp Material3-Zeichenabstand (bodyLarge).
    val letterSpacingDp = 0.5f * safeFontScale
    val usableDp = (availableDp - chars * letterSpacingDp).coerceAtLeast(availableDp * 0.5f)
    val fittedVisualSp = (usableDp / (chars * 0.52f)).coerceAtLeast(minSp)
    return (minOf(cappedVisualSp, fittedVisualSp) / safeFontScale).sp
}

// ===== Overlays =====

/** Dauer des weichen Ausblendens der Lauf-Banner am Ende, wie auf der Uhr. */
internal const val BANNER_FADE_SECONDS = 0.35f

/** Groesste Pop-Skalierung des Lauf-Banners in [ScoreHud]. */
internal const val SCORE_HUD_BANNER_POP_SCALE = 1.16f

internal fun scoreHudRecordHintSize(hudWidth: Dp, text: String, fontScale: Float): TextUnit =
    singleLineFitSize(
        availableWidth = (hudWidth - 48.dp).coerceAtLeast(24.dp),
        text = text,
        fontScale = fontScale,
        baseSp = 16f,
        minSp = 9.5f,
        maxFontScale = 1.2f
    )

internal fun scoreHudBannerSize(
    hudWidth: Dp,
    compact: Boolean,
    text: String,
    fontScale: Float
): TextUnit = singleLineFitSize(
    availableWidth = ((hudWidth - 48.dp) / SCORE_HUD_BANNER_POP_SCALE).coerceAtLeast(24.dp),
    text = text,
    fontScale = fontScale,
    baseSp = if (compact) 20f else 30f,
    minSp = 12f,
    maxFontScale = 1.2f
)

@Composable
fun ScoreHud(
    score: Int,
    daily: Boolean = false,
    banner: String = "",
    /**
     * „NOCH 3 BIS REKORD" (ab v2.36) — leer, solange der Rekord nicht in
     * Reichweite ist. Klein und ohne Farbe: Es soll die letzten Treffer
     * vor dem Rekord aufladen, nicht vom Ring ablenken.
     */
    recordHint: String = "",
    /** War der letzte Treffer PERFEKT? Gibt dem Score-Pop etwas mehr Schwung. */
    perfect: Boolean = false,
    /** Deckkraft des laufenden Banners (blendet am Ende ueber BANNER_FADE_SECONDS aus). */
    bannerAlpha: () -> Float = { 1f }
) {
    val scoreScale = remember { Animatable(1f) }
    LaunchedEffect(score) {
        if (score <= 0) {
            scoreScale.snapTo(1f)
        } else {
            scoreScale.snapTo(if (perfect) 1.22f else 1.12f)
            scoreScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing)
            )
        }
    }
    val bannerScale = remember { Animatable(1f) }
    LaunchedEffect(banner) {
        if (banner.isNotEmpty()) {
            bannerScale.snapTo(SCORE_HUD_BANNER_POP_SCALE)
            bannerScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing)
            )
        } else {
            bannerScale.snapTo(1f)
        }
    }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.systemBars)
    ) {
        val hudWidth = maxWidth
        val compact = maxHeight < 700.dp
        val narrow = maxWidth < 320.dp
        val rawFontScale = LocalDensity.current.fontScale
        val fontScale = safeFontScale(rawFontScale)
        val scoreFontScale = fontScale.coerceAtMost(1.1f) / fontScale
        val textScale = fontScale.coerceAtMost(1.2f) / fontScale
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = if (compact) 14.dp else 40.dp)
        ) {
            val scoreSize = ((if (compact && narrow) 48f else if (compact) 62f else 72f) * scoreFontScale).sp
            Text(
                text = score.toString(),
                style = ScoreShadowStyle,
                fontFamily = ScoreDigits,
                fontSize = scoreSize,
                lineHeight = proportionalLineHeight(scoreSize, factor = 1.05f),
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    scaleX = scoreScale.value
                    scaleY = scoreScale.value
                }
            )
            // Banner und Rekord-Hinweis teilen sich den einen Platz unter dem Score,
            // damit ein Banner auf kleinen Displays nie in den Ring rutscht.
            if (recordHint.isNotEmpty() && banner.isEmpty()) {
                val boundHint = bindSpacedPunctuation(recordHint)
                val hintSize = scoreHudRecordHintSize(hudWidth, boundHint, rawFontScale)
                Text(
                    text = boundHint,
                    style = ScoreShadowStyle,
                    fontSize = hintSize,
                    lineHeight = proportionalLineHeight(hintSize),
                    color = Color.White.copy(alpha = 0.9f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
            }
            // Twist-Banner direkt unter der Punktzahl statt an einer festen
            // Bildschirmhöhe — so können sich beide nie überlappen.
            if (banner.isNotEmpty()) {
                val boundBanner = bindSpacedPunctuation(banner)
                val bannerSize = scoreHudBannerSize(hudWidth, compact, boundBanner, rawFontScale)
                Spacer(modifier = Modifier.height(if (compact) 2.dp else 6.dp))
                OutlinedText(
                    text = boundBanner,
                    fontSize = bannerSize,
                    lineHeight = proportionalLineHeight(bannerSize),
                    color = HeadlineOrange,
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .graphicsLayer {
                            scaleX = bannerScale.value
                            scaleY = bannerScale.value
                            alpha = bannerAlpha().coerceIn(0f, 1f)
                        }
                )
            }
        }
        // Modus-Hinweis in der Ecke statt in der Spalte: Eine Zeile mehr
        // unter dem Score schob das Banner („NEUE STUFE!“) in den Ring.
        if (daily) {
            val dailySize = ((if (narrow) 14f else 18f) * textScale).sp
            Text(
                text = stringResource(Res.string.daily),
                style = ScoreShadowStyle,
                fontSize = dailySize,
                lineHeight = proportionalLineHeight(dailySize),
                color = DotBody,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 12.dp, start = if (narrow) 10.dp else 16.dp)
            )
        }
    }
}

/**
* Wie groß ein Rahmenfeld auf dem Panel ist.
 *
 * Die Karte rechnet mit 6 Pixeln je Feld auf 180 Feldern Breite; das
 * Panel ist gut ein Sechstel so breit, also ist auch sein Feld gut ein
 * Sechstel so groß. Genau deshalb steht das Muster in Feldern und nicht
 * in Pixeln (siehe [FramePart]): Dieselbe Tabelle trägt beide Größen,
 * und der Rahmen um das Panel hat dieselben Verhältnisse wie der auf der
 * geteilten Karte.
 */
private val PANEL_FRAME_CELL = 1.5.dp

/**
 * Beiger Panel-Hintergrund mit dunklem Pixelrahmen — und, ab der zweiten
 * Rahmenstufe, mit dem Rahmen der Spielerin darum.
 *
 * Dass der gewählte Rahmen hier auftaucht und nicht nur auf der geteilten
 * Karte, ist der Sinn der Sache: Sonst hätte man von einer ganzen
 * Sammlung nur beim Teilen etwas. [CardFrame.SCHLICHT] bleibt dabei
 * unangetastet der Treppenrahmen des Bestands — dieselbe Regel wie bei
 * der WIESE und bei [CardStyle.layout]: Wer nichts gesammelt hat, sieht
 * genau das, was er vorher sah.
 */
internal fun panelFrameBorderWidth(frame: CardFrame): Dp =
    if (frame == CardFrame.SCHLICHT) 4.dp else PANEL_FRAME_CELL * CardStyle.thickness(frame)

internal data class ModalCardMetrics(
    val outerHorizontal: Dp,
    val panelHorizontal: Dp,
    val panelVertical: Dp,
    val columnHorizontal: Dp,
    val columnVertical: Dp,
    val contentMaxWidth: Dp
)

internal fun modalCardMetrics(availableWidth: Dp): ModalCardMetrics {
    val safeW = if (availableWidth.value.isFinite()) availableWidth.coerceAtLeast(180.dp) else 360.dp
    val outerH = ((safeW.value - 240f) * 0.1f).coerceIn(12f, 24f).dp
    val panelH = ((safeW.value - 220f) * 0.1f).coerceIn(16f, 28f).dp
    val colH = 4.dp
    val panelV = if (safeW < 340.dp) 16.dp else 24.dp
    val colV = if (safeW < 340.dp) 8.dp else 12.dp
    val chromeH = (outerH + panelH + colH) * 2
    val contentMax = minOf(300.dp, (safeW - chromeH).coerceAtLeast(160.dp))
    return ModalCardMetrics(
        outerHorizontal = outerH,
        panelHorizontal = panelH,
        panelVertical = panelV,
        columnHorizontal = colH,
        columnVertical = colV,
        contentMaxWidth = contentMax
    )
}

@Composable
fun PixelPanel(
    frame: CardFrame = CardFrame.SCHLICHT,
    horizontalPadding: Dp = 32.dp,
    verticalPadding: Dp = 24.dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    // Der Bestand hat 4 dp Rand; die verzierten Stufen so viele Felder,
    // wie ihr Muster tief ist.
    val rand = panelFrameBorderWidth(frame)
    val frameCache = remember(frame) { PanelFrameCache() }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier.matchParentSize()
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val border = rand.toPx()
                drawRect(color = OutlineColor)
                val innerW = (size.width - 2f * border).coerceAtLeast(0f)
                val innerH = (size.height - 2f * border).coerceAtLeast(0f)
                if (innerW > 0f && innerH > 0f) {
                    val innerTopLeft = Offset(border, border)
                    val innerSize = Size(innerW, innerH)
                    drawRect(
                        color = PanelSand,
                        topLeft = innerTopLeft,
                        size = innerSize
                    )
                    // Die Sandfläche bekommt eine Bevel-Kante innen am Rand,
                    // eine Stufe breit wie bei den Knöpfen. Sie liegt vor dem
                    // verzierten Rahmen: Dessen Eckklötze ragen ins Innere und
                    // decken die Kante dort ab, statt unter ihr zu liegen. Der
                    // Text steht weit genug innen, er bleibt auf reinem Sand.
                    drawFaceBevel(
                        base = PanelSand,
                        topLeft = innerTopLeft,
                        size = innerSize,
                        edge = UI_BEVEL_EDGE.toPx()
                    )
                }
                if (frame == CardFrame.SCHLICHT) return@Canvas
                // Wie viele Felder auf das Panel passen — und dann die
                // Feldgröße noch einmal darauf gerechnet, damit die
                // letzte Spalte bündig an der Kante endet statt einen
                // halben Rest offen zu lassen.
                val zelle = PANEL_FRAME_CELL.toPx()
                val spalten = (size.width / zelle).roundToInt().coerceAtLeast(1)
                val zeilen = (size.height / zelle).roundToInt().coerceAtLeast(1)
                val breite = size.width / spalten
                val hoehe = size.height / zeilen
                if (frameCache.cols != spalten || frameCache.rows != zeilen) {
                    frameCache.rects = CardStyle.frameRects(frame, spalten, zeilen)
                    frameCache.cols = spalten
                    frameCache.rows = zeilen
                }
                val rects = frameCache.rects
                for (i in rects.indices) {
                    val r = rects[i]
                    drawRect(
                        color = Color(r.tone.argb),
                        topLeft = Offset(r.col * breite, r.row * hoehe),
                        size = Size(r.cols * breite, r.rows * hoehe)
                    )
                }
            }
        }
        Box(
            modifier = Modifier.padding(
                horizontal = (rand + 6.dp).coerceAtLeast(horizontalPadding),
                vertical = (rand + 6.dp).coerceAtLeast(verticalPadding)
            )
        ) {
            content()
        }
    }
}

private class PanelFrameCache {
    var cols = -1
    var rows = -1
    var rects: List<FrameRect> = emptyList()
}

/**
 * Körper- und Schattenfarbe pro Medaillen-Stufe. Die Werte kommen aus
 * MedalPaint (:core) — derselben Quelle, aus der sich auch die Uhr
 * bedient.
 */
fun medalColors(tier: MedalId): Pair<Color, Color> =
    Color(MedalPaint.body(tier)) to Color(MedalPaint.shade(tier))

/**
 * Medaille ab 10 Punkten: rotes Band im V, Münze mit geprägtem Stern und
 * Glanzpunkt; Platin funkelt. Unterhalb von Bronze erscheint dieselbe
 * Form als Sand-Silhouette — man sieht, dass es hier etwas zu holen gibt.
 */
@Composable
fun MedalBadge(score: Int, modifier: Modifier = Modifier, badgeSize: Dp = 72.dp) {
    val tier = MedalPaint.forScore(score)
    val (body, shade) = tier?.let { medalColors(it) }
        ?: (Color(0xFFBDB48A) to Color(0xFFA89E74))
    // Bandfarben aus MedalPaint — dieselbe Quelle, aus der sich seit dem
    // Umzug der Karte auch die geteilte Medaille bedient.
    val ribbon = if (tier != null) Color(MedalPaint.RIBBON) else Color(0xFFBDB48A)
    val ribbonDark = if (tier != null) Color(MedalPaint.RIBBON_SHADE) else Color(0xFFA89E74)

    Canvas(modifier = modifier.size(badgeSize)) {
        val u = size.minDimension / 16f
        val outlineSize = Size(3f * u, 2.5f * u)
        val bandSize = Size(2f * u, 1.5f * u)

        // Band im V: erst Outline-Pass, dann Farbe (links hell, rechts dunkel)
        for (i in MEDAL_LEFT_BAND_C.indices) {
            drawRect(OutlineColor, Offset((MEDAL_LEFT_BAND_C[i] - 0.5f) * u, (MEDAL_LEFT_BAND_R[i] - 0.5f) * u), outlineSize)
        }
        for (i in MEDAL_RIGHT_BAND_C.indices) {
            drawRect(OutlineColor, Offset((MEDAL_RIGHT_BAND_C[i] - 0.5f) * u, (MEDAL_RIGHT_BAND_R[i] - 0.5f) * u), outlineSize)
        }
        for (i in MEDAL_LEFT_BAND_C.indices) {
            drawRect(ribbon, Offset(MEDAL_LEFT_BAND_C[i] * u, MEDAL_LEFT_BAND_R[i] * u), bandSize)
        }
        for (i in MEDAL_RIGHT_BAND_C.indices) {
            drawRect(ribbonDark, Offset(MEDAL_RIGHT_BAND_C[i] * u, MEDAL_RIGHT_BAND_R[i] * u), bandSize)
        }

        if (tier == MedalId.MASTER) {
            // Symmetrische goldene Band-Spange genau mittig über dem V-Knoten (Mitte = 7.5f)
            drawRect(Color(0xFFFFD847), Offset(6.0f * u, 3.2f * u), Size(3.0f * u, 0.8f * u))
        }

        // Münze
        val coinR = size.minDimension * 0.33f
        val coinCx = size.minDimension * 0.5f
        val coinCy = size.minDimension * 0.6f
        drawPixelCircle(
            color = body,
            outline = OutlineColor,
            centerX = coinCx,
            centerY = coinCy,
            radius = coinR,
            shade = shade
        )

        // Geprägter Stern (Plus-Form in Schattenfarbe) und Glanzpunkt
        val cu = coinR * 2f / GRID
        val coinLeft = coinCx - coinR
        val coinTop = coinCy - coinR
        val embossArmSize = Size(2f * cu, 2f * cu)
        drawRect(shade, Offset(coinLeft + 5f * cu, coinTop + 5f * cu), Size(3f * cu, 3f * cu))
        drawRect(shade, Offset(coinLeft + 5.5f * cu, coinTop + 3.5f * cu), embossArmSize)
        drawRect(shade, Offset(coinLeft + 5.5f * cu, coinTop + 7.5f * cu), embossArmSize)
        drawRect(shade, Offset(coinLeft + 3.5f * cu, coinTop + 5.5f * cu), embossArmSize)
        drawRect(shade, Offset(coinLeft + 7.5f * cu, coinTop + 5.5f * cu), embossArmSize)

        // Besondere Prägung für die Medaillen-Stufen
        when (tier) {
            MedalId.BRONZE -> {
                val bevel = Color(0xFF7A4110)
                val bronzeHi = Color(0xFFE8A86A)
                drawRect(bevel, Offset(coinLeft + 6.0f * cu, coinTop + 5.7f * cu), Size(1.0f * cu, 2.4f * cu))
                drawRect(bevel, Offset(coinLeft + 5.3f * cu, coinTop + 6.4f * cu), Size(2.4f * cu, 1.0f * cu))
                drawRect(bevel, Offset(coinLeft + 5.7f * cu, coinTop + 6.1f * cu), Size(1.6f * cu, 1.6f * cu))
                drawRect(bronzeHi, Offset(coinLeft + 6.0f * cu, coinTop + 5.3f * cu), Size(1.0f * cu, 2.4f * cu))
                drawRect(bronzeHi, Offset(coinLeft + 5.3f * cu, coinTop + 6.0f * cu), Size(2.4f * cu, 1.0f * cu))
                drawRect(bronzeHi, Offset(coinLeft + 5.7f * cu, coinTop + 5.7f * cu), Size(1.6f * cu, 1.6f * cu))
            }
            MedalId.SILVER -> {
                val silverHi = Color(0xFFF4F8FF)
                val steelCore = Color(0xFF9EB4CC)
                drawRect(silverHi, Offset(coinLeft + 5.9f * cu, coinTop + 4.6f * cu), Size(1.2f * cu, 3.8f * cu))
                drawRect(silverHi, Offset(coinLeft + 4.6f * cu, coinTop + 5.9f * cu), Size(3.8f * cu, 1.2f * cu))
                drawRect(steelCore, Offset(coinLeft + 5.9f * cu, coinTop + 5.9f * cu), Size(1.2f * cu, 1.2f * cu))
                drawRect(silverHi, Offset(coinLeft + 7.7f * cu, coinTop + 4.6f * cu), Size(0.7f * cu, 0.7f * cu))
                drawRect(silverHi, Offset(coinLeft + 4.6f * cu, coinTop + 7.7f * cu), Size(0.7f * cu, 0.7f * cu))
            }
            MedalId.GOLD -> {
                val amberEdge = Color(0xFFD49200)
                val creamGold = Color(0xFFFFEE9C)
                val warmCore = Color(0xFFFFF8D6)
                drawRect(amberEdge, Offset(coinLeft + 5.5f * cu, coinTop + 4.1f * cu), Size(2.0f * cu, 4.8f * cu))
                drawRect(amberEdge, Offset(coinLeft + 4.1f * cu, coinTop + 5.5f * cu), Size(4.8f * cu, 2.0f * cu))
                drawRect(amberEdge, Offset(coinLeft + 5.1f * cu, coinTop + 5.1f * cu), Size(2.8f * cu, 2.8f * cu))
                drawRect(creamGold, Offset(coinLeft + 5.7f * cu, coinTop + 4.3f * cu), Size(1.6f * cu, 4.4f * cu))
                drawRect(creamGold, Offset(coinLeft + 4.3f * cu, coinTop + 5.7f * cu), Size(4.4f * cu, 1.6f * cu))
                drawRect(creamGold, Offset(coinLeft + 5.3f * cu, coinTop + 5.3f * cu), Size(2.4f * cu, 2.4f * cu))
                drawRect(warmCore, Offset(coinLeft + 5.8f * cu, coinTop + 5.8f * cu), Size(1.4f * cu, 1.4f * cu))
                drawRect(Color.White, Offset(coinLeft + 6.1f * cu, coinTop + 6.1f * cu), Size(0.8f * cu, 0.8f * cu))
                drawRect(creamGold, Offset(coinLeft + 2.7f * cu, coinTop + 7.6f * cu), Size(0.8f * cu, 0.8f * cu))
                drawRect(creamGold, Offset(coinLeft + 9.5f * cu, coinTop + 7.6f * cu), Size(0.8f * cu, 0.8f * cu))
                drawRect(creamGold, Offset(coinLeft + 4.0f * cu, coinTop + 8.6f * cu), Size(0.8f * cu, 0.8f * cu))
                drawRect(creamGold, Offset(coinLeft + 8.2f * cu, coinTop + 8.6f * cu), Size(0.8f * cu, 0.8f * cu))
            }
            MedalId.PLATINUM -> {
                val skySilver = Color(0xFFC8E4FF)
                drawRect(skySilver, Offset(coinLeft + 5.4f * cu, coinTop + 4.4f * cu), Size(2.2f * cu, 4.2f * cu))
                drawRect(skySilver, Offset(coinLeft + 4.4f * cu, coinTop + 5.4f * cu), Size(4.2f * cu, 2.2f * cu))
                drawRect(skySilver, Offset(coinLeft + 4.9f * cu, coinTop + 4.9f * cu), Size(3.2f * cu, 3.2f * cu))
                drawRect(Color.White, Offset(coinLeft + 6.0f * cu, coinTop + 3.4f * cu), Size(1.0f * cu, 6.2f * cu))
                drawRect(Color.White, Offset(coinLeft + 3.4f * cu, coinTop + 6.0f * cu), Size(6.2f * cu, 1.0f * cu))
                drawRect(Color.White, Offset(coinLeft + 5.5f * cu, coinTop + 4.9f * cu), Size(2.0f * cu, 3.2f * cu))
                drawRect(Color.White, Offset(coinLeft + 4.9f * cu, coinTop + 5.5f * cu), Size(3.2f * cu, 2.0f * cu))
                drawRect(skySilver, Offset(coinLeft + 5.9f * cu, coinTop + 5.4f * cu), Size(1.2f * cu, 2.2f * cu))
                drawRect(skySilver, Offset(coinLeft + 5.4f * cu, coinTop + 5.9f * cu), Size(2.2f * cu, 1.2f * cu))
                drawRect(Color.White, Offset(coinLeft + 6.0f * cu, coinTop + 5.9f * cu), Size(0.9f * cu, 0.9f * cu))
            }
            MedalId.EMERALD -> {
                drawRect(Color(0xFFC8FFF4), Offset(coinLeft + 5.5f * cu, coinTop + 5.5f * cu), Size(2f * cu, 2f * cu))
            }
            MedalId.DIAMOND -> {
                drawRect(Color.White, Offset(coinLeft + 5.5f * cu, coinTop + 4.3f * cu), Size(2f * cu, 4.4f * cu))
                drawRect(Color.White, Offset(coinLeft + 4.3f * cu, coinTop + 5.5f * cu), Size(4.4f * cu, 2f * cu))
                drawRect(Color(0xFF7CE8FF), Offset(coinLeft + 5.8f * cu, coinTop + 5.8f * cu), Size(1.4f * cu, 1.4f * cu))
            }
            MedalId.MASTER -> {
                // Kräftige, klar erkennbare Pixel-Krone mit Edelstein-Band
                val gold = Color(0xFFFFD847)
                val goldHi = Color(0xFFFFF3B8)
                val ruby = Color(0xFFC02868)
                // Schatten unter dem Kronenband
                drawRect(shade, Offset(coinLeft + 3.5f * cu, coinTop + 8.6f * cu), Size(6.0f * cu, 0.8f * cu))
                // Drei breite, kurze Zacken
                drawRect(gold, Offset(coinLeft + 3.5f * cu, coinTop + 5.4f * cu), Size(1.6f * cu, 1.5f * cu))
                drawRect(Color(0xFFFFE87A), Offset(coinLeft + 5.6f * cu, coinTop + 4.9f * cu), Size(1.8f * cu, 2.0f * cu))
                drawRect(gold, Offset(coinLeft + 7.9f * cu, coinTop + 5.4f * cu), Size(1.6f * cu, 1.5f * cu))
                // Kräftiges Kronenband mit heller Oberkante
                drawRect(gold, Offset(coinLeft + 3.5f * cu, coinTop + 6.8f * cu), Size(6.0f * cu, 1.9f * cu))
                drawRect(goldHi, Offset(coinLeft + 3.5f * cu, coinTop + 6.8f * cu), Size(6.0f * cu, 0.6f * cu))
                // Edelsteine im Band
                drawRect(ruby, Offset(coinLeft + 4.2f * cu, coinTop + 7.4f * cu), Size(0.8f * cu, 0.9f * cu))
                drawRect(Color.White, Offset(coinLeft + 6.0f * cu, coinTop + 7.4f * cu), Size(1.0f * cu, 0.9f * cu))
                drawRect(ruby, Offset(coinLeft + 7.8f * cu, coinTop + 7.4f * cu), Size(0.8f * cu, 0.9f * cu))
            }
            else -> Unit
        }

        drawRect(
            if (tier != null) Color(MedalPaint.GLINT) else Color(0xFFEFE7C0),
            Offset(coinLeft + 2.5f * cu, coinTop + 2.5f * cu),
            embossArmSize
        )

        if (tier == MedalId.PLATINUM || tier == MedalId.EMERALD || tier == MedalId.DIAMOND || tier == MedalId.MASTER) {
            val sparkSize = Size(cu, cu)
            for (i in PLATINUM_SPARK_C.indices) {
                drawRect(
                    DotShine,
                    Offset(coinLeft + PLATINUM_SPARK_C[i] * cu, coinTop + PLATINUM_SPARK_R[i] * cu),
                    sparkSize
                )
            }
            if (tier == MedalId.DIAMOND || tier == MedalId.MASTER) {
                val starCol = if (tier == MedalId.MASTER) Color(0xFFFFE27A) else Color.White
                drawRect(starCol, Offset(coinLeft + 11.4f * cu, coinTop + 2.2f * cu), Size(cu, cu * 2.2f))
                drawRect(starCol, Offset(coinLeft + 10.8f * cu, coinTop + 2.8f * cu), Size(cu * 2.2f, cu))
            }
        }
    }
}

private val MEDAL_LEFT_BAND_C = floatArrayOf(3.5f, 4.5f, 5.5f)
private val MEDAL_LEFT_BAND_R = floatArrayOf(0f, 1.5f, 3f)
private val MEDAL_RIGHT_BAND_C = floatArrayOf(9.5f, 8.5f, 7.5f)
private val MEDAL_RIGHT_BAND_R = floatArrayOf(0f, 1.5f, 3f)
private val PLATINUM_SPARK_C = floatArrayOf(0.2f, 12.6f, 10.5f)
private val PLATINUM_SPARK_R = floatArrayOf(4f, 7f, 0.2f)

/**
 * Überschrift einer Skin-Familie — schmal, damit die Liste ruhig bleibt.
 * Die Statistik-Seite benutzt dieselbe Überschrift für ihre Ziel-Liste:
 * Beide Seiten sind gegliederte Listen im selben Scrim.
 */
@Composable
fun SkinFamilyHeading(text: String) {
    val fontScale = safeFontScale(LocalDensity.current.fontScale)
    val headingSize = (18f * fontScale.coerceAtMost(1.2f) / fontScale).sp
    Spacer(modifier = Modifier.height(10.dp))
    Text(
        text = text,
        style = ScoreShadowStyle,
        fontSize = headingSize,
        lineHeight = proportionalLineHeight(headingSize),
        color = Color(0xFFFF8A3C),
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 2.dp)
    )
}
