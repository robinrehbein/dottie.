package de.robinrehbein.punkt.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.robinrehbein.punkt.game.BevelPaint
import de.robinrehbein.punkt.ui.world.toArgbLong
import kotlin.math.roundToInt

// Die Bevel-Kante der Menü-Flächen (docs/bevel-look.md, Abschnitt 0):
// Knöpfe, Taster, Schalter-Knebel und Panels. Dieselbe Regel wie in der
// Welt — erst die dunkle Kante unten und rechts, dann die helle oben und
// links darüber — und dieselben Töne aus BevelPaint. Nur die Fläche ist
// hier kein Rechteck im Bahnraster, sondern die Innenfläche eines
// Pixelrahmens.

/**
 * Eine Stufe des Menü-Pixelrasters: so breit wie die Bevel-Kante des
 * Eckknopfs ([CornerButton], halber 3-dp-Rand). Alle Menü-Flächen nehmen
 * diese eine Breite, damit Knopf, Taster und Panel nebeneinander gleich
 * geschliffen aussehen.
 */
internal val UI_BEVEL_EDGE: Dp = 1.5.dp

/**
 * Nur die Kanten einer Fläche bei [topLeft] mit [size] in der Grundfarbe
 * [base] — die Fläche selbst hat der Aufrufer schon gezeichnet.
 *
 * [pressed] kehrt das Licht um: dunkel oben und links, hell unten und
 * rechts. So liest sich ein gedrückter Knopf als eingedrückt, ohne dass
 * sich an seinem Einsinken etwas ändert.
 */
internal fun DrawScope.drawFaceBevel(
    base: Color,
    topLeft: Offset,
    size: Size,
    edge: Float,
    pressed: Boolean = false
) {
    val e = edge.roundToInt().coerceAtLeast(1).toFloat()
    if (size.height < e * 3f || size.width < e * 3f) return
    val light = Color(BevelPaint.light(base.toArgbLong()))
    val dark = Color(BevelPaint.dark(base.toArgbLong()))
    val obenLinks = if (pressed) dark else light
    val untenRechts = if (pressed) light else dark
    val x0 = topLeft.x
    val y0 = topLeft.y
    val x1 = x0 + size.width
    val y1 = y0 + size.height
    drawRect(untenRechts, Offset(x1 - e, y0), Size(e, size.height))
    drawRect(untenRechts, Offset(x0, y1 - e), Size(size.width, e))
    drawRect(obenLinks, Offset(x0, y0), Size(e, size.height - e))
    drawRect(obenLinks, Offset(x0, y0), Size(size.width - e, e))
}

/**
 * Kanten für die dreistufige Innenfläche des [PixelButton]-Rands ohne
 * `List<Rect>`-Allokation pro Frame. Fällt nur bei entarteten Maßen
 * (ein Band ≤ 0 px) auf [drawBandBevel] zurück.
 */
internal fun DrawScope.drawSteppedBevel(
    base: Color,
    narrowL: Float,
    narrowR: Float,
    wideL: Float,
    wideR: Float,
    top: Float,
    midTop: Float,
    midBottom: Float,
    bottom: Float,
    edge: Float,
    pressed: Boolean = false
) {
    if (narrowR <= narrowL || wideR <= wideL || midTop <= top || midBottom <= midTop || bottom <= midBottom) {
        val bands = ArrayList<Rect>(3)
        if (midTop > top && narrowR > narrowL) bands += Rect(narrowL, top, narrowR, midTop)
        if (midBottom > midTop && wideR > wideL) bands += Rect(wideL, midTop, wideR, midBottom)
        if (bottom > midBottom && narrowR > narrowL) bands += Rect(narrowL, midBottom, narrowR, bottom)
        drawBandBevel(base, bands, edge, pressed)
        return
    }
    val e = edge.roundToInt().coerceAtLeast(1).toFloat()
    val hoehe = bottom - top
    val breite = maxOf(narrowR - narrowL, wideR - wideL)
    if (hoehe < e * 3f || breite < e * 3f) return
    val light = Color(BevelPaint.light(base.toArgbLong()))
    val dark = Color(BevelPaint.dark(base.toArgbLong()))
    val obenLinks = if (pressed) dark else light
    val untenRechts = if (pressed) light else dark

    // Erst der Schatten: rechts ganz, unten nur dort, wo kein Nachbarband anschließt.
    drawBevelStrip(untenRechts, narrowR - e, top, narrowR, midTop)
    forEachFreeSpan(narrowL, narrowR, wideL, wideR) { a, z ->
        drawBevelStrip(untenRechts, a, midTop - e, z, midTop)
    }
    drawBevelStrip(untenRechts, wideR - e, midTop, wideR, midBottom)
    forEachFreeSpan(wideL, wideR, narrowL, narrowR) { a, z ->
        drawBevelStrip(untenRechts, a, midBottom - e, z, midBottom)
    }
    drawBevelStrip(untenRechts, narrowR - e, midBottom, narrowR, bottom)
    drawBevelStrip(untenRechts, narrowL, bottom - e, narrowR, bottom)

    // Dann das Licht darüber: links, oben nur dort, wo kein Nachbarband anschließt.
    drawBevelStrip(obenLinks, narrowL, top, narrowL + e, if (wideL > narrowL) midTop - e else midTop)
    drawBevelStrip(obenLinks, narrowL, top, narrowR - e, top + e)
    drawBevelStrip(obenLinks, wideL, midTop, wideL + e, if (narrowL > wideL) midBottom - e else midBottom)
    forEachFreeSpan(wideL, wideR, narrowL, narrowR) { a, z ->
        drawBevelStrip(obenLinks, a, midTop, if (z >= wideR) z - e else z, midTop + e)
    }
    drawBevelStrip(obenLinks, narrowL, midBottom, narrowL + e, bottom - e)
    forEachFreeSpan(narrowL, narrowR, wideL, wideR) { a, z ->
        drawBevelStrip(obenLinks, a, midBottom, if (z >= narrowR) z - e else z, midBottom + e)
    }
}

private fun DrawScope.drawBevelStrip(c: Color, x0: Float, y0: Float, x1: Float, y1: Float) {
    if (x1 > x0 && y1 > y0) drawRect(c, Offset(x0, y0), Size(x1 - x0, y1 - y0))
}

private inline fun forEachFreeSpan(
    x0: Float,
    x1: Float,
    neighborLeft: Float,
    neighborRight: Float,
    block: (Float, Float) -> Unit
) {
    val leftEnd = minOf(x1, neighborLeft)
    if (leftEnd > x0) block(x0, leftEnd)
    val rightStart = maxOf(x0, neighborRight)
    if (x1 > rightStart) block(rightStart, x1)
}

/**
 * Kanten für eine Fläche aus übereinander liegenden Bändern, etwa die
 * Innenfläche des gestuften [PixelButton]-Rands: oben und unten
 * schmaler, in der Mitte breiter. Jedes Band bekommt links Licht und
 * rechts Schatten; oben und unten nur dort, wo kein Nachbarband
 * anschließt. So läuft die Kante die Treppe des Rahmens mit, statt unter
 * ihm zu verschwinden.
 *
 * Wie [de.robinrehbein.punkt.ui.world.bevelRect]: Die helle Kante endet
 * eine Stufe vor der dunklen, die Ecken oben rechts und unten links
 * bleiben dunkel. Unter drei Stufen Breite oder Höhe bleibt die Fläche
 * flach.
 */
internal fun DrawScope.drawBandBevel(
    base: Color,
    bands: List<Rect>,
    edge: Float,
    pressed: Boolean = false
) {
    if (bands.isEmpty()) return
    val e = edge.roundToInt().coerceAtLeast(1).toFloat()
    val hoehe = bands[bands.lastIndex].bottom - bands[0].top
    var breite = 0f
    for (i in bands.indices) {
        val w = bands[i].width
        if (w > breite) breite = w
    }
    if (hoehe < e * 3f || breite < e * 3f) return
    val light = Color(BevelPaint.light(base.toArgbLong()))
    val dark = Color(BevelPaint.dark(base.toArgbLong()))
    // Gedrückt tauschen nur die Farben, die Reihenfolge bleibt: oben und
    // links liegt zuletzt oben.
    val obenLinks = if (pressed) dark else light
    val untenRechts = if (pressed) light else dark

    // Erst der Schatten: rechts ganz, unten, wo nichts anschließt.
    for (i in bands.indices) {
        val b = bands[i]
        drawBevelStrip(untenRechts, b.right - e, b.top, b.right, b.bottom)
        val unten = if (i + 1 < bands.size) bands[i + 1] else null
        if (unten == null) {
            drawBevelStrip(untenRechts, b.left, b.bottom - e, b.right, b.bottom)
        } else {
            forEachFreeSpan(b.left, b.right, unten.left, unten.right) { a, z ->
                drawBevelStrip(untenRechts, a, b.bottom - e, z, b.bottom)
            }
        }
    }
    // Dann das Licht darüber: links, oben, wo nichts anschließt.
    for (i in bands.indices) {
        val b = bands[i]
        val unten = if (i + 1 < bands.size) bands[i + 1] else null
        val eckeUnten = unten == null || unten.left > b.left
        drawBevelStrip(obenLinks, b.left, b.top, b.left + e, if (eckeUnten) b.bottom - e else b.bottom)
        val oben = if (i > 0) bands[i - 1] else null
        if (oben == null) {
            drawBevelStrip(obenLinks, b.left, b.top, b.right - e, b.top + e)
        } else {
            forEachFreeSpan(b.left, b.right, oben.left, oben.right) { a, z ->
                drawBevelStrip(obenLinks, a, b.top, if (z >= b.right) z - e else z, b.top + e)
            }
        }
    }
}
