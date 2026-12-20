package de.robinrehbein.punkt.ui.world

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import de.robinrehbein.punkt.game.BevelPaint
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

    var top = water
    for (i in MOUND_W.indices) {
        top -= snapUp(s * MOUND_H[i], cell)
    }

    val sandArgb = sand.toArgbLong()
    val sandLight = Color(BevelPaint.light(sandArgb))
    val sandDark = Color(BevelPaint.dark(sandArgb))
    val sandShadeArgb = sandShade.toArgbLong()
    val sandShadeLight = Color(BevelPaint.light(sandShadeArgb))
    val sandShadeDark = Color(BevelPaint.dark(sandShadeArgb))
    val frondDarkArgb = frondDark.toArgbLong()
    val frondDarkLight = Color(BevelPaint.light(frondDarkArgb))
    val frondDarkDark = Color(BevelPaint.dark(frondDarkArgb))
    val frondArgb = frond.toArgbLong()
    val frondLight = Color(BevelPaint.light(frondArgb))
    val frondDark2 = Color(BevelPaint.dark(frondArgb))
    val trunkArgb = trunk.toArgbLong()
    val trunkLight = Color(BevelPaint.light(trunkArgb))
    val trunkDark = Color(BevelPaint.dark(trunkArgb))
    val trunkShadeArgb = trunkShade.toArgbLong()
    val trunkShadeLight = Color(BevelPaint.light(trunkShadeArgb))
    val trunkShadeDark = Color(BevelPaint.dark(trunkShadeArgb))

    // Palmen hinter dem obersten Sand, ihre Füße stecken im Hügel.
    val crest = top + snapUp(s * 0.08f, cell)
    drawPalm(
        ox, -s * 0.3f, crest, s * 1.7f, -1f, sway, u, cell,
        frondDark, frondDarkLight, frondDarkDark,
        frond, frondLight, frondDark2,
        trunk, trunkLight, trunkDark,
        trunkShade, trunkShadeLight, trunkShadeDark
    )
    drawPalm(
        ox, s * 0.35f, crest + s * 0.1f, s * 1.25f, 1f, sway * 0.8f, u, cell,
        frondDark, frondDarkLight, frondDarkDark,
        frond, frondLight, frondDark2,
        trunk, trunkLight, trunkDark,
        trunkShade, trunkShadeLight, trunkShadeDark
    )

    // Sandhügel: drei Stufen, rechts im Schatten — erst alle Konturen, dann alle Füllungen.
    drawMoundPass(
        ox, water, s, cell,
        sand, sandLight, sandDark,
        sandShade, sandShadeLight, sandShadeDark,
        outlineOnly = true
    )
    drawMoundPass(
        ox, water, s, cell,
        sand, sandLight, sandDark,
        sandShade, sandShadeLight, sandShadeDark,
        outlineOnly = false
    )
}

private fun DrawScope.drawMoundPass(
    ox: Float,
    water: Float,
    s: Float,
    cell: Float,
    sand: Color,
    sandLight: Color,
    sandDark: Color,
    sandShade: Color,
    sandShadeLight: Color,
    sandShadeDark: Color,
    outlineOnly: Boolean
) {
    var top = water
    for (i in MOUND_W.indices) {
        val hh = snapUp(s * MOUND_H[i], cell)
        top -= hh
        val half = snapUp(s * MOUND_W[i] / 2f, cell)
        drawIslandBlock(ox - half, top, half, hh, cell, sand, sandLight, sandDark, outlineOnly)
        drawIslandBlock(ox, top, half, hh, cell, sandShade, sandShadeLight, sandShadeDark, outlineOnly)
    }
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
    frondDarkLight: Color,
    frondDarkDark: Color,
    frond: Color,
    frondLight: Color,
    frondDark2: Color,
    trunk: Color,
    trunkLight: Color,
    trunkDark: Color,
    trunkShade: Color,
    trunkShadeLight: Color,
    trunkShadeDark: Color
) {
    drawPalmPass(
        ox, footX, footY, height, lean, sway, u, cell,
        frondDark, frondDarkLight, frondDarkDark,
        frond, frondLight, frondDark2,
        trunk, trunkLight, trunkDark,
        trunkShade, trunkShadeLight, trunkShadeDark,
        outlineOnly = true
    )
    drawPalmPass(
        ox, footX, footY, height, lean, sway, u, cell,
        frondDark, frondDarkLight, frondDarkDark,
        frond, frondLight, frondDark2,
        trunk, trunkLight, trunkDark,
        trunkShade, trunkShadeLight, trunkShadeDark,
        outlineOnly = false
    )
}

private fun DrawScope.drawPalmPass(
    ox: Float,
    footX: Float,
    footY: Float,
    height: Float,
    lean: Float,
    sway: Float,
    u: Float,
    cell: Float,
    frondDark: Color,
    frondDarkLight: Color,
    frondDarkDark: Color,
    frond: Color,
    frondLight: Color,
    frondDark2: Color,
    trunk: Color,
    trunkLight: Color,
    trunkDark: Color,
    trunkShade: Color,
    trunkShadeLight: Color,
    trunkShadeDark: Color,
    outlineOnly: Boolean
) {
    val segments = 5
    val segH = snapUp(height / segments, cell)
    val trunkW = snapUp(u * 0.9f, cell)
    var x = footX
    var y = footY
    for (i in 0 until segments) {
        // Der Stamm biegt sich: oben stärker als unten, und der Wind
        // nimmt die Spitze mit.
        x += lean * cell * (0.2f + i * 0.3f) + sway * 0.1f * i
        y -= segH
        val sx = ox + snap(x, cell)
        drawIslandBlock(sx - trunkW / 2f, y, trunkW / 2f, segH, cell, trunk, trunkLight, trunkDark, outlineOnly)
        drawIslandBlock(sx, y, trunkW / 2f, segH, cell, trunkShade, trunkShadeLight, trunkShadeDark, outlineOnly)
    }
    val topX = ox + snap(x + sway * 0.6f, cell)
    val topY = y

    // Wedel: je ein Pfad aus Blöcken (dx, dy in Einheiten u), außen
    // dunkler. Links und rechts hängen sie, oben stehen zwei ab.
    val frondH = snapUp(u * 0.5f, cell)
    for (f in PALM_FRONDS.indices) {
        val path = PALM_FRONDS[f]
        var idx = 0
        while (idx < path.size) {
            val dx = path[idx]
            val dy = path[idx + 1]
            val isDark = idx >= path.size - 4
            drawIslandBlock(
                topX + snap(dx * u - u / 2f, cell),
                snap(topY + dy * u - u * 0.35f, cell),
                u,
                frondH,
                cell,
                if (isDark) frondDark else frond,
                if (isDark) frondDarkLight else frondLight,
                if (isDark) frondDarkDark else frondDark2,
                outlineOnly
            )
            idx += 2
        }
    }
    // Krone in der Mitte, zwei Kokosnüsse darunter.
    drawIslandBlock(topX - u * 0.75f, topY - u * 0.5f, u * 1.5f, snapUp(u * 0.7f, cell), cell, frond, frondLight, frondDark2, outlineOnly)
    drawIslandBlock(topX - u * 0.6f, topY + u * 0.5f, u * 0.6f, u * 0.6f, cell, trunkShade, trunkShadeLight, trunkShadeDark, outlineOnly)
    drawIslandBlock(topX + u * 0.1f, topY + u * 0.5f, u * 0.6f, u * 0.6f, cell, trunkShade, trunkShadeLight, trunkShadeDark, outlineOnly)
}

private fun DrawScope.drawIslandBlock(
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    cell: Float,
    color: Color,
    light: Color,
    dark: Color,
    outlineOnly: Boolean
) {
    if (outlineOnly) {
        drawRect(
            color = OutlineColor,
            topLeft = Offset(x - cell, y - cell),
            size = Size(w + cell * 2f, h + cell * 2f)
        )
    } else {
        bevelRect(color, Offset(x, y), Size(w, h), cell, light, dark)
    }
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
