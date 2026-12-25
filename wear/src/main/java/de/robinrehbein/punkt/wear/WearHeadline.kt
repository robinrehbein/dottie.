package de.robinrehbein.punkt.wear

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.Text

// Orange Zeilen, die auf der Uhr frei vor dem Himmel stehen: Banner,
// NOCH NICHT und die Todesursache. Farben und Kontur wie am Telefon
// (Readability.kt in :ui) — als Kopie, weil :wear nicht von :ui abhängt.

/** Das Orange der Zeilen, wie `HeadlineOrange` am Telefon. */
internal val WearHeadlineOrange = Color(0xFFFF9A4A)

/**
 * Die Kontur, wie `HeadlineOutline` am Telefon: Orange allein verschwindet
 * vor dem Abendhimmel. Vor hellem Himmel trägt die Kontur, vor dunklem das
 * Orange — vor jedem Himmel jeder Welt erreicht eins von beiden 3 zu 1.
 */
internal val WearHeadlineOutline = Color(0xFF180B12)

/** Breite der Kontur im Verhältnis zur Schriftgröße, knapp ein halber Schriftpixel. */
private const val OUTLINE_EM = 0.055f

/**
 * Eine orange Zeile mit dunkler Pixelkontur. Die Kontur ist derselbe
 * gesetzte Text als Strich darunter: Mit spitzen Ecken bleibt sie bei einer
 * Schrift aus Quadraten im Raster, und TalkBack liest die Zeile einmal.
 */
@Composable
internal fun WearHeadline(
    text: String,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    modifier: Modifier = Modifier
) {
    var laidOut by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = text,
        color = WearHeadlineOrange,
        fontSize = fontSize,
        lineHeight = lineHeight,
        fontFamily = WearBytesized,
        textAlign = TextAlign.Center,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { laidOut = it },
        modifier = modifier
            // Platz für die Kontur: Das ausblendende Banner liegt in einer
            // eigenen Ebene und würde sonst an der Textkante beschnitten.
            .padding(horizontal = 2.dp)
            .drawBehind {
                laidOut?.let {
                    drawText(
                        textLayoutResult = it,
                        color = WearHeadlineOutline,
                        drawStyle = Stroke(
                            width = fontSize.toPx() * OUTLINE_EM * 2f,
                            join = StrokeJoin.Miter
                        )
                    )
                }
            }
    )
}
