package de.robinrehbein.punkt.ui.world

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Insel im MEER: flacher Sandhügel in drei Stufen, darauf zwei Palmen mit
 * gebogenem Stamm, sechs Wedeln und zwei Kokosnüssen. Die Wedel wiegen im
 * Wind ([sway]), der Hügel nicht.
 *
 * Farben wie bei [de.robinrehbein.punkt.game.PropShape.INSEL]: [frondDark]
 * und [frond] die Wedel, [sand] und [sandShade] der Hügel, [trunk] und
 * [trunkShade] die Stämme.
 */
internal fun DrawScope.drawPixelIsland(
    cx: Float,
    groundY: Float,
    s: Float,
    sway: Float,
    cell: Float,
    frondDark: Color,
    frond: Color,
    sand: Color,
    trunk: Color,
    trunkShade: Color,
    sandShade: Color
) {
    val u = snapUp(s * 0.16f, cell)
    // Die Insel gleitet stufenlos: Ihr Ursprung liegt auf ganzen
    // Bildpixeln, ihre Blöcke auf dem Zellraster RELATIV dazu. Auf das
    // absolute Raster gerundet sprang sie bei jeder Zelle — viermal pro
    // Sekunde, neben Wolken, die flüssig ziehen.
    val ox = cx.roundToInt().toFloat()
    // Der Hügel steht auf der Wasserlinie, nicht auf dem Grund: Der
    // Bodenstreifen (Wasser) wird danach gezeichnet und würde ihn sonst
    // fast ganz verdecken.
    val water = groundY - cell * 2f

    // Sandhügel: drei Stufen, rechts im Schatten.
    val blocks = ArrayList<Pair<Rect, Color>>(6)
    var top = water
    for (i in MOUND_W.indices) {
        val hh = snapUp(s * MOUND_H[i], cell)
        top -= hh
        val half = snapUp(s * MOUND_W[i] / 2f, cell)
        blocks += Rect(ox - half, top, half, hh) to sand
        blocks += Rect(ox, top, half, hh) to sandShade
    }

    // Palmen hinter dem obersten Sand, ihre Füße stecken im Hügel.
    val crest = top + snapUp(s * 0.08f, cell)
    drawPalm(ox, -s * 0.3f, crest, s * 1.7f, -1f, sway, u, cell, frondDark, frond, trunk, trunkShade)
    drawPalm(ox, s * 0.35f, crest + s * 0.1f, s * 1.25f, 1f, sway * 0.8f, u, cell, frondDark, frond, trunk, trunkShade)
    drawOutlinedBlocks(cell, blocks)
}

/**
 * Palme: Stamm aus fünf Segmenten, die sich zur Seite [lean] neigen,
 * oben sechs Wedel aus Blöcken, die nach außen hängen. [footX] ist der
 * Abstand vom Inselursprung [ox]; gerastert wird relativ zu ihm.
 */
private fun DrawScope.drawPalm(
    ox: Float,
    footX: Float,
    footY: Float,
    height: Float,
    lean: Float,
    sway: Float,
    u: Float,
    cell: Float,
    frondDark: Color,
    frond: Color,
    trunk: Color,
    trunkShade: Color
) {
    val segments = 5
    val segH = snapUp(height / segments, cell)
    val trunkW = snapUp(u * 0.9f, cell)
    val blocks = mutableListOf<Pair<Rect, Color>>()
    fun snapX(v: Float): Float = ox + snap(v, cell)
    var x = footX
    var y = footY
    for (i in 0 until segments) {
        // Der Stamm biegt sich: oben stärker als unten, und der Wind
        // nimmt die Spitze mit.
        x += lean * cell * (0.2f + i * 0.3f) + sway * 0.1f * i
        y -= segH
        val sx = snapX(x)
        blocks += Rect(sx - trunkW / 2f, y, trunkW / 2f, segH) to trunk
        blocks += Rect(sx, y, trunkW / 2f, segH) to trunkShade
    }
    val topX = snapX(x + sway * 0.6f)
    val topY = y

    // Wedel: je ein Pfad aus Blöcken (dx, dy in Einheiten u), außen
    // dunkler. Links und rechts hängen sie, oben stehen zwei ab.
    for (f in PALM_FRONDS.indices) {
        val path = PALM_FRONDS[f]
        var idx = 0
        while (idx < path.size) {
            val dx = path[idx]
            val dy = path[idx + 1]
            val color = if (idx >= path.size - 4) frondDark else frond
            blocks += Rect(
                topX + snap(dx * u - u / 2f, cell),
                snap(topY + dy * u - u * 0.35f, cell),
                u,
                snapUp(u * 0.5f, cell)
            ) to color
            idx += 2
        }
    }
    // Krone in der Mitte, zwei Kokosnüsse darunter.
    blocks += Rect(topX - u * 0.75f, topY - u * 0.5f, u * 1.5f, snapUp(u * 0.7f, cell)) to frond
    blocks += Rect(topX - u * 0.6f, topY + u * 0.5f, u * 0.6f, u * 0.6f) to trunkShade
    blocks += Rect(topX + u * 0.1f, topY + u * 0.5f, u * 0.6f, u * 0.6f) to trunkShade
    drawOutlinedBlocks(cell, blocks)
}

private val MOUND_W = floatArrayOf(2.8f, 2.0f, 1.2f)
private val MOUND_H = floatArrayOf(0.22f, 0.18f, 0.14f)

private val PALM_FRONDS: Array<FloatArray> = arrayOf(
    // Lange Wedel links und rechts, die nach außen abknicken.
    floatArrayOf(-1f, -0.2f, -2f, -0.2f, -3f, 0.3f, -3.8f, 1.1f, -4.3f, 2f),
    floatArrayOf(1f, -0.2f, 2f, -0.2f, 3f, 0.3f, 3.8f, 1.1f, 4.3f, 2f),
    // Kürzere, die nach oben abstehen.
    floatArrayOf(-0.8f, -0.9f, -1.7f, -1.5f, -2.6f, -1.5f),
    floatArrayOf(0.8f, -0.9f, 1.7f, -1.5f, 2.6f, -1.5f),
    // Und zwei, die steil hängen.
    floatArrayOf(-0.8f, 0.7f, -1.4f, 1.6f, -1.8f, 2.5f),
    floatArrayOf(0.8f, 0.7f, 1.4f, 1.6f, 1.8f, 2.5f)
)

private fun snap(v: Float, cell: Float): Float = floor(v / cell) * cell

private fun snapUp(v: Float, cell: Float): Float = (floor(v / cell) * cell).coerceAtLeast(cell)
