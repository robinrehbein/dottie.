package de.robinrehbein.punkt.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.robinrehbein.punkt.ui.screens.bindSpacedPunctuation
import de.robinrehbein.punkt.ui.theme.Bytesized
import kotlin.math.roundToInt

/**
 * Ein Text-Knopf im Pixel-Stil mit gestuftem Rand.
 *
 * Alle Knöpfe drücken sich gleich: ein harter Pixelschatten ([shadow],
 * 4 dp) unten rechts, beim Drücken sinkt der Knopf genau um diesen
 * Schatten ein. Keine Material-Welle, dafür ein kurzer Haptik-Tick über
 * [LocalPressFeedback] (siehe [pixelPressable]).
 *
 * Der Schatten liegt außerhalb von [width] × [height]: Der Knopf belegt
 * [shadow] mehr Platz nach rechts und unten als vorher. Das ist gewollt,
 * der Knopf selbst behält seine Maße.
 *
 * @param contentDescription Vorlesetext, falls [text] allein nicht reicht.
 * @param enabled Falsch: kein Tap, kein Einsinken, kein Tick.
 */
internal const val PIXEL_BUTTON_LINE_HEIGHT_FACTOR = 1.15f

internal fun pixelButtonLineHeight(fontSize: TextUnit): TextUnit =
    (fontSize.value * PIXEL_BUTTON_LINE_HEIGHT_FACTOR).sp

internal fun pixelButtonFontSize(
    width: Dp,
    height: Dp,
    text: String,
    fontScale: Float
): TextUnit {
    val safeFontScale = if (fontScale.isFinite() && fontScale > 0f) fontScale else 1f
    val displayText = bindSpacedPunctuation(text)
    val cappedVisualSp = 16f * safeFontScale.coerceAtMost(1.2f)
    val availableDp = (width.value - 32f).coerceAtLeast(24f)
    val letterSpacingDp = 0.5f * safeFontScale
    val chars = displayText.length.coerceAtLeast(1)
    if (height <= 44.dp) {
        val usableDp = (availableDp - chars * letterSpacingDp).coerceAtLeast(availableDp * 0.5f)
        val fittedVisualSp = (usableDp / (chars * 0.52f)).coerceAtLeast(10f)
        return (minOf(cappedVisualSp, fittedVisualSp) / safeFontScale).sp
    }
    val longestWord = displayText.split(' ').maxOfOrNull { it.length }?.coerceAtLeast(1) ?: 1
    val wordUsableDp = (availableDp - longestWord * letterSpacingDp).coerceAtLeast(availableDp * 0.5f)
    val wordFitVisualSp = wordUsableDp / (longestWord * 0.52f)
    val twoLineUsableDp = (availableDp * 1.8f - chars * letterSpacingDp).coerceAtLeast(availableDp)
    val twoLineFitVisualSp = twoLineUsableDp / (chars * 0.52f)
    val fittedVisualSp = minOf(wordFitVisualSp, twoLineFitVisualSp).coerceAtLeast(11f)
    val tentativeVisualSp = minOf(cappedVisualSp, fittedVisualSp)
    val singleLineNeededDp = chars * (tentativeVisualSp * 0.52f + letterSpacingDp)
    val finalVisualSp = if (singleLineNeededDp > availableDp) {
        val innerHeightDp = (height.value - 12f).coerceAtLeast(22f)
        val verticalCapVisualSp = (innerHeightDp / (2f * PIXEL_BUTTON_LINE_HEIGHT_FACTOR)).coerceAtLeast(11f)
        minOf(tentativeVisualSp, verticalCapVisualSp)
    } else {
        tentativeVisualSp
    }
    return (finalVisualSp / safeFontScale).sp
}

@Composable
fun PixelButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backgroundColor: Color = Color(0xFFE8B4E8), // Light pink/purple
    borderColor: Color = Color(0xFF5555FF), // Blue/purple
    textColor: Color = borderColor,
    width: Dp = 200.dp,
    height: Dp = 60.dp,
    borderWidth: Dp = 4.dp,
    contentDescription: String? = null,
    enabled: Boolean = true,
    shadow: Dp = PIXEL_SHADOW,
    shadowColor: Color = ButtonShadow,
    steppedBorder: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val cd = contentDescription
    val displayText = bindSpacedPunctuation(text)
    val singleLine = height <= 44.dp
    val labelSize = pixelButtonFontSize(width, height, displayText, LocalDensity.current.fontScale)
    Box(
        modifier = modifier
            .size(width + shadow, height + shadow)
            .pixelPressable(
                enabled = enabled,
                interactionSource = interactionSource,
                onClick = onClick
            )
            .then(
                if (cd != null) Modifier.semantics { this.contentDescription = cd }
                else Modifier
            )
    ) {
        Canvas(modifier = Modifier.size(width + shadow, height + shadow)) {
            drawPressedFrame(
                shadow = shadow.toPx(),
                pressed = pressed,
                shadowColor = shadowColor
            ) {
                if (steppedBorder) {
                    drawPixelBorder(
                        backgroundColor = backgroundColor,
                        borderColor = borderColor,
                        borderWidth = borderWidth.toPx()
                    )
                    // Die Fläche im Rahmen bekommt die Bevel-Kante; gedrückt
                    // kehrt sich das Licht um. Schatten und Einsinken bleiben,
                    // wie sie sind: Sie zeigen das Drücken, die Kante die Form.
                    drawPixelButtonBevel(
                        backgroundColor = backgroundColor,
                        borderWidth = borderWidth.toPx(),
                        edge = UI_BEVEL_EDGE.toPx(),
                        pressed = pressed
                    )
                } else {
                    val b = borderWidth.toPx()
                    drawRect(color = borderColor)
                    val innerW = size.width - 2f * b
                    val innerH = size.height - 2f * b
                    if (innerW > 0f && innerH > 0f) {
                        val innerTopLeft = Offset(b, b)
                        val innerSize = Size(innerW, innerH)
                        drawRect(
                            color = backgroundColor,
                            topLeft = innerTopLeft,
                            size = innerSize
                        )
                        drawFaceBevel(
                            base = backgroundColor,
                            topLeft = innerTopLeft,
                            size = innerSize,
                            edge = (b / 2f).coerceAtLeast(UI_BEVEL_EDGE.toPx()),
                            pressed = pressed
                        )
                    }
                }
            }
        }

        // Die Schrift sinkt mit dem Knopf ein.
        Box(
            modifier = Modifier
                .size(width, height)
                .offset(
                    x = if (pressed) shadow else 0.dp,
                    y = if (pressed) shadow else 0.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = displayText,
                fontFamily = Bytesized,
                fontWeight = FontWeight.Normal,
                fontSize = labelSize,
                lineHeight = pixelButtonLineHeight(labelSize),
                color = textColor,
                textAlign = TextAlign.Center,
                maxLines = if (singleLine) 1 else 2,
                softWrap = !singleLine,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
}

/** Der Pixelschatten aller Knöpfe: so weit sinkt ein Knopf beim Drücken ein. */
val PIXEL_SHADOW: Dp = 4.dp

/**
 * Schatten und Einsinken für einen Knopf, der die ganze Zeichenfläche
 * minus [shadow] belegt: ungedrückt liegt er oben links mit dem Schatten
 * darunter, gedrückt liegt er genau auf dem Schatten. [face] zeichnet
 * den Knopf selbst.
 */
internal fun DrawScope.drawPressedFrame(
    shadow: Float,
    pressed: Boolean,
    shadowColor: Color,
    face: DrawScope.() -> Unit
) {
    // Zu wenig Platz für Knopf und Schatten (ein Layout, das den Knopf
    // staucht): nichts zeichnen statt negativ einzurücken — inset wirft
    // bei negativer Größe, und die App stürzte ab.
    if (size.width < shadow || size.height < shadow) return
    val press = if (pressed) shadow else 0f
    if (shadow > 0f && !pressed) {
        drawRect(
            color = shadowColor,
            topLeft = Offset(shadow, shadow),
            size = Size(size.width - shadow, size.height - shadow)
        )
    }
    inset(left = press, top = press, right = shadow - press, bottom = shadow - press) {
        face()
    }
}

/** Icon motifs for [PixelIconButton], drawn as blocky shapes on a 16-unit grid. */
enum class PixelIcon {
    SPEAKER_ON, SPEAKER_OFF, VIBRATION_ON, VIBRATION_OFF, BELL_ON, BELL_OFF, STATS_ON, STATS_OFF, SLIDERS, CLOSE, TROPHY
}

/**
 * A square pixel art button showing an icon instead of text — same border
 * style as [PixelButton]. The "off" variants draw a stepped diagonal strike.
 * Taps tick through [LocalPressFeedback] like every [pixelPressable].
 *
 * [shadow] > 0 draws a hard pixel drop shadow (like the title text) and
 * lets the button visually sink into it while pressed; [highlightColor]
 * adds a light edge just below the top border. Both default to off, so
 * existing call sites render unchanged.
 */
@Composable
fun PixelIconButton(
    icon: PixelIcon,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backgroundColor: Color = Color(0xFFE8B4E8),
    borderColor: Color = Color(0xFF5555FF),
    iconColor: Color = borderColor,
    strikeColor: Color = Color(0xFFE53935),
    buttonSize: Dp = 48.dp,
    borderWidth: Dp = 4.dp,
    shadow: Dp = 0.dp,
    shadowColor: Color = ButtonShadow,
    highlightColor: Color? = null
) {
    val cd = contentDescription
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = modifier
            .size(buttonSize + shadow)
            .pixelPressable(
                interactionSource = interactionSource,
                onClick = onClick
            )
            .semantics { this.contentDescription = cd },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(buttonSize + shadow)) {
            drawPressedFrame(
                shadow = shadow.toPx(),
                pressed = pressed,
                shadowColor = shadowColor
            ) {
                drawPixelBorder(
                    backgroundColor = backgroundColor,
                    borderColor = borderColor,
                    borderWidth = borderWidth.toPx()
                )
                // Dieselbe Kante wie beim Text-Knopf.
                drawPixelButtonBevel(
                    backgroundColor = backgroundColor,
                    borderWidth = borderWidth.toPx(),
                    edge = UI_BEVEL_EDGE.toPx(),
                    pressed = pressed
                )
                if (highlightColor != null) {
                    val border = borderWidth.toPx()
                    if (size.width > border * 4f) {
                        drawRect(
                            color = highlightColor,
                            topLeft = Offset(border * 2f, border),
                            size = Size(size.width - border * 4f, border)
                        )
                    }
                }
                drawPixelIcon(icon, iconColor, strikeColor, backgroundColor)
            }
        }
    }
}

internal fun DrawScope.drawPixelIcon(
    icon: PixelIcon,
    color: Color,
    strikeColor: Color,
    backgroundColor: Color
) {
    val u = size.minDimension / 16f
    when (icon) {
        PixelIcon.SPEAKER_ON, PixelIcon.SPEAKER_OFF -> {
            // Driver box plus cone opening to the right
            drawIconBlock(u, 3f, 6f, 2.5f, 4f, color)
            drawIconBlock(u, 5.5f, 5f, 1.5f, 6f, color)
            drawIconBlock(u, 7f, 4f, 1.5f, 8f, color)
            if (icon == PixelIcon.SPEAKER_ON) {
                // Two blocky sound waves
                drawIconBlock(u, 10f, 6f, 1.2f, 4f, color)
                drawIconBlock(u, 12f, 4.5f, 1.2f, 7f, color)
            }
        }
        PixelIcon.VIBRATION_ON, PixelIcon.VIBRATION_OFF -> {
            // Telefon mit ausgespartem Bildschirm
            drawIconBlock(u, 5f, 3f, 6f, 1.5f, color)
            drawIconBlock(u, 5f, 10.5f, 6f, 2.5f, color)
            drawIconBlock(u, 5f, 4.5f, 1.2f, 6f, color)
            drawIconBlock(u, 9.8f, 4.5f, 1.2f, 6f, color)
            if (icon == PixelIcon.VIBRATION_ON) {
                // Zwei Striche links und rechts, wie die Wellen am Lautsprecher
                drawIconBlock(u, 2.4f, 5.5f, 1.2f, 5f, color)
                drawIconBlock(u, 12.4f, 5.5f, 1.2f, 5f, color)
            }
        }
        PixelIcon.BELL_ON, PixelIcon.BELL_OFF -> {
            // Knob, dome, body, lip, clapper
            drawIconBlock(u, 7.2f, 2.5f, 1.6f, 1.5f, color)
            drawIconBlock(u, 5.5f, 3.8f, 5f, 2.2f, color)
            drawIconBlock(u, 4.5f, 6f, 7f, 3.5f, color)
            drawIconBlock(u, 3.5f, 9.3f, 9f, 1.6f, color)
            drawIconBlock(u, 7.2f, 11.2f, 1.6f, 1.6f, color)
        }
        PixelIcon.STATS_ON, PixelIcon.STATS_OFF -> {
            // Three ascending pixel bars on baseline y = 13
            drawIconBlock(u, 3f, 9f, 2.5f, 4f, color)
            drawIconBlock(u, 6.75f, 6f, 2.5f, 7f, color)
            drawIconBlock(u, 10.5f, 3f, 2.5f, 10f, color)
        }
        PixelIcon.SLIDERS -> {
            // Three sliders with staggered knobs — the settings icon.
            // Deliberately not a gear: at 48 dp the gear's teeth blur into
            // a blob, while three bars with knobs stay unmistakable.
            drawIconBlock(u, 3f, 4f, 10f, 1.5f, color)
            drawIconBlock(u, 3f, 7.25f, 10f, 1.5f, color)
            drawIconBlock(u, 3f, 10.5f, 10f, 1.5f, color)
            drawIconBlock(u, 9.2f, 3.1f, 2.6f, 3.3f, color)
            drawIconBlock(u, 4.8f, 6.35f, 2.6f, 3.3f, color)
            drawIconBlock(u, 9.8f, 9.6f, 2.6f, 3.3f, color)
        }
        PixelIcon.CLOSE -> {
            // Ein X aus 2 × 2 großen Blöcken auf den beiden Diagonalen,
            // derselbe Rand wie bei den Schiebern (3 bis 13).
            val blockSize = Size(2f * u, 2f * u)
            for (i in 0 until 5) {
                val y = (3f + i * 2f) * u
                drawRect(color = color, topLeft = Offset((3f + i * 2f) * u, y), size = blockSize)
                if (i != 2) {
                    drawRect(color = color, topLeft = Offset((11f - i * 2f) * u, y), size = blockSize)
                }
            }
        }
        PixelIcon.TROPHY -> {
            // Pixel-Pokal mit ausgestelltem Rand, hohlen C-Henkeln und gestuftem Sockel.
            // Benachbarte Blöcke überlappen leicht (~0,1–0,2 u), damit bei ungeraden
            // Dichten keine Subpixel-Haarlinie zwischen Rand und Kelch aufblitzt.
            drawIconBlock(u, 3.5f, 2.5f, 9f, 1.35f, color)
            drawIconBlock(u, 4.5f, 3.6f, 7f, 3.25f, color)
            drawIconBlock(u, 5.5f, 6.6f, 5f, 1.85f, color)
            drawIconBlock(u, 6.5f, 8.2f, 3f, 1.15f, color)
            // Linker Henkel (offene Schleife)
            drawIconBlock(u, 2.0f, 3.6f, 2.65f, 1.05f, color)
            drawIconBlock(u, 2.0f, 4.5f, 1.2f, 1.95f, color)
            drawIconBlock(u, 2.0f, 6.0f, 3.65f, 1.05f, color)
            // Rechter Henkel (Spiegelbild)
            drawIconBlock(u, 11.35f, 3.6f, 2.65f, 1.05f, color)
            drawIconBlock(u, 12.8f, 4.5f, 1.2f, 1.95f, color)
            drawIconBlock(u, 10.35f, 6.0f, 3.65f, 1.05f, color)
            // Stiel und Sockel
            drawIconBlock(u, 7.2f, 9.1f, 1.6f, 2.05f, color)
            drawIconBlock(u, 5.5f, 10.9f, 5f, 1.25f, color)
            drawIconBlock(u, 4.0f, 12.0f, 8f, 1.5f, color)
        }
    }
    if (icon == PixelIcon.SPEAKER_OFF || icon == PixelIcon.VIBRATION_OFF ||
        icon == PixelIcon.BELL_OFF || icon == PixelIcon.STATS_OFF
    ) {
        // Stepped diagonal strike, top-left to bottom-right
        val strikeSize = Size(2.2f * u, 2.2f * u)
        for (i in 0 until 6) {
            val pos = (2.5f + i * 1.9f) * u
            drawRect(color = strikeColor, topLeft = Offset(pos, pos), size = strikeSize)
        }
    }
}

private fun DrawScope.drawIconBlock(u: Float, x: Float, y: Float, w: Float, h: Float, color: Color) {
    drawRect(color = color, topLeft = Offset(x * u, y * u), size = Size(w * u, h * u))
}

/**
 * Draws the pixel art border with stepped/staircase pattern on the sides
 */
private fun DrawScope.drawPixelBorder(
    backgroundColor: Color,
    borderColor: Color,
    borderWidth: Float
) {
    val width = size.width
    val height = size.height
    if (width <= 0f || height <= 0f) return
    val pixelSize = borderWidth

    // Fill background
    drawRect(
        color = backgroundColor,
        topLeft = Offset(0f, 0f),
        size = Size(width, height)
    )

    // Draw top border (solid)
    drawRect(
        color = borderColor,
        topLeft = Offset(0f, 0f),
        size = Size(width, minOf(pixelSize, height))
    )

    // Draw bottom border (solid)
    if (height >= pixelSize) {
        drawRect(
            color = borderColor,
            topLeft = Offset(0f, height - pixelSize),
            size = Size(width, pixelSize)
        )
    }
    
    // Draw left stepped border
    drawLeftSteppedBorder(borderColor, pixelSize, width, height)
    
    // Draw right stepped border
    drawRightSteppedBorder(borderColor, pixelSize, width, height)
}

/**
 * Die Bevel-Kante auf der Innenfläche des gestuften Rands aus
 * [drawPixelBorder]: drei Bänder, oben und unten um eine Randstufe
 * schmaler als in der Mitte — dieselbe Rechnung wie die Treppe links
 * und rechts. Auf ganze Pixel gerundet, damit die Kante hart bleibt.
 */
internal fun DrawScope.drawPixelButtonBevel(
    backgroundColor: Color,
    borderWidth: Float,
    edge: Float,
    pressed: Boolean
) {
    val steps = ((size.height - 2 * borderWidth) / borderWidth).toInt()
    if (steps <= 0) return
    val stepHeight = (size.height - 2 * borderWidth) / steps
    val oben = borderWidth.roundToInt().toFloat()
    val mitteOben = (borderWidth + (steps / 4) * stepHeight).roundToInt().toFloat()
    val mitteUnten = (borderWidth + (steps * 3 / 4) * stepHeight).roundToInt().toFloat()
    val unten = (size.height - borderWidth).roundToInt().toFloat()
    val schmalL = (borderWidth * 2).roundToInt().toFloat()
    val schmalR = (size.width - borderWidth * 2).roundToInt().toFloat()
    val breitL = borderWidth.roundToInt().toFloat()
    val breitR = (size.width - borderWidth).roundToInt().toFloat()
    drawSteppedBevel(
        base = backgroundColor,
        narrowL = schmalL,
        narrowR = schmalR,
        wideL = breitL,
        wideR = breitR,
        top = oben,
        midTop = mitteOben,
        midBottom = mitteUnten,
        bottom = unten,
        edge = edge,
        pressed = pressed
    )
}

/**
 * Draws the left side stepped/staircase border pattern
 */
private fun DrawScope.drawLeftSteppedBorder(
    borderColor: Color,
    pixelSize: Float,
    width: Float,
    height: Float
) {
    val steps = ((height - 2 * pixelSize) / pixelSize).toInt()
    if (steps <= 0) return
    val stepHeight = (height - 2 * pixelSize) / steps
    val narrowSize = Size(pixelSize, stepHeight + 1f) // +1 to avoid gaps
    val wideSize = Size(pixelSize * 2f, stepHeight + 1f)

    for (i in 0 until steps) {
        val y = pixelSize + i * stepHeight
        val stepSize = when {
            i < steps / 4 -> wideSize // Wider at top
            i < steps * 3 / 4 -> narrowSize // Normal width in middle
            else -> wideSize // Wider at bottom
        }

        drawRect(
            color = borderColor,
            topLeft = Offset(0f, y),
            size = stepSize
        )
    }
}

/**
 * Draws the right side stepped/staircase border pattern
 */
private fun DrawScope.drawRightSteppedBorder(
    borderColor: Color,
    pixelSize: Float,
    width: Float,
    height: Float
) {
    val steps = ((height - 2 * pixelSize) / pixelSize).toInt()
    if (steps <= 0) return
    val stepHeight = (height - 2 * pixelSize) / steps
    val narrowSize = Size(pixelSize, stepHeight + 1f) // +1 to avoid gaps
    val wideSize = Size(pixelSize * 2f, stepHeight + 1f)

    for (i in 0 until steps) {
        val y = pixelSize + i * stepHeight
        val stepSize = when {
            i < steps / 4 -> wideSize // Wider at top
            i < steps * 3 / 4 -> narrowSize // Normal width in middle
            else -> wideSize // Wider at bottom
        }

        drawRect(
            color = borderColor,
            topLeft = Offset(width - stepSize.width, y),
            size = stepSize
        )
    }
}
