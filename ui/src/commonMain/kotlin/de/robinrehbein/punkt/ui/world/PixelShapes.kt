package de.robinrehbein.punkt.ui.world

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import de.robinrehbein.punkt.game.BevelPaint
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SkinPaint
import de.robinrehbein.punkt.game.SkinState
import kotlin.math.sqrt

/**
 * Die Bausteine des Pixel-Looks: ein blockiger Kreis und eine Wolke.
 *
 * Sie sind der kleinste gemeinsame Nenner beider Oberflaechen — die
 * Spielwelt zeichnet damit den Vogel, die Overlays damit die Muenzen und
 * Vorschaukacheln.
 */

const val GRID = 13f

@PublishedApi internal const val PIXEL_CIRCLE_OUTSIDE: Byte = 0
@PublishedApi internal const val PIXEL_CIRCLE_FILL: Byte = 1
@PublishedApi internal const val PIXEL_CIRCLE_OUTLINE: Byte = 2

@PublishedApi
internal val PIXEL_CIRCLE_MASK: ByteArray = ByteArray(169).also { mask ->
    val n = GRID.toInt()
    val mid = (GRID - 1f) / 2f
    val rr = GRID / 2f - 0.25f
    for (row in 0 until n) {
        for (col in 0 until n) {
            val dx = col - mid
            val dy = row - mid
            val dist = kotlin.math.sqrt(dx * dx + dy * dy)
            mask[row * n + col] = when {
                dist > rr -> PIXEL_CIRCLE_OUTSIDE
                dist > rr - 1.1f -> PIXEL_CIRCLE_OUTLINE
                else -> PIXEL_CIRCLE_FILL
            }
        }
    }
}

internal val KUGEL_TIER: ByteArray = ByteArray(169).also { tiers ->
    val n = GRID.toInt()
    val mid = (GRID - 1f) / 2f
    val rr = GRID / 2f - 0.25f
    val denom = rr * sqrt(2f)
    for (row in 0 until n) {
        for (col in 0 until n) {
            val s = ((col - mid) + (row - mid)) / denom
            tiers[row * n + col] = when {
                s < -0.42f -> 1
                s < -0.12f -> 2
                s > 0.55f -> 3
                else -> 0
            }.toByte()
        }
    }
}

/**
 * Füllt das 13×13-Feld [out] mit den Kugel-Farben des Vogels. Nutzt einen
 * 1-Slot-Farbcache je Lichtstufe über [BevelPaint.kugel] — bitgenau, aber
 * ohne wiederholte Oklab-Mischungen für gleichfarbige Zellen.
 */
internal fun fillKugelBirdCells(out: LongArray, skin: SkinId, state: SkinState, shineArgb: Long) {
    val n = GRID.toInt()
    val mask = PIXEL_CIRCLE_MASK
    val tiers = KUGEL_TIER
    var lastBase = -1L
    var t0 = -1L
    var t1 = -1L
    var t2 = -1L
    var t3 = -1L
    for (row in 0 until n) {
        val rowOffset = row * n
        for (col in 0 until n) {
            val idx = rowOffset + col
            if (mask[idx] != PIXEL_CIRCLE_FILL) continue
            val base = SkinPaint.cell(skin, col, row, state)
            if (base != lastBase) {
                lastBase = base
                t0 = -1L
                t1 = -1L
                t2 = -1L
                t3 = -1L
            }
            val color = when (tiers[idx].toInt()) {
                0 -> if (t0 >= 0L) t0 else BevelPaint.kugel(col, row, base, shineArgb).also { t0 = it }
                1 -> if (t1 >= 0L) t1 else BevelPaint.kugel(col, row, base, shineArgb).also { t1 = it }
                2 -> if (t2 >= 0L) t2 else BevelPaint.kugel(col, row, base, shineArgb).also { t2 = it }
                else -> if (t3 >= 0L) t3 else BevelPaint.kugel(col, row, base, shineArgb).also { t3 = it }
            }
            out[idx] = color
        }
    }
}

/**
 * Zeichnet einen blockigen "Pixel"-Kreis aus Rasterzellen. Die Füllfarbe
 * kommt pro Feld aus [cell] — so zeichnet dieselbe Routine einfarbige,
 * gemusterte und animierte Skins (siehe SkinPaint in :core).
 */
inline fun DrawScope.drawPixelCircle(
    outline: Color,
    centerX: Float,
    centerY: Float,
    radius: Float,
    alpha: Float = 1f,
    cell: (col: Int, row: Int) -> Color
) {
    val n = GRID.toInt()
    val u = (radius * 2f) / GRID
    val left0 = centerX - radius
    val top0 = centerY - radius
    val cellSize = Size(u + 0.5f, u + 0.5f)
    val mask = PIXEL_CIRCLE_MASK

    for (row in 0 until n) {
        val rowOffset = row * n
        val y = top0 + row * u
        for (col in 0 until n) {
            val kind = mask[rowOffset + col]
            if (kind == PIXEL_CIRCLE_OUTSIDE) continue
            val cellColor = if (kind == PIXEL_CIRCLE_OUTLINE) outline else cell(col, row)
            drawRect(
                color = cellColor,
                topLeft = Offset(left0 + col * u, y),
                size = cellSize,
                alpha = alpha
            )
        }
    }
}

/** Einfarbige Variante mit Schattenseite — für Münzen und Deko. */
fun DrawScope.drawPixelCircle(
    color: Color,
    outline: Color,
    centerX: Float,
    centerY: Float,
    radius: Float,
    shade: Color = color
) {
    drawPixelCircle(outline, centerX, centerY, radius) { col, row ->
        if (col + row > GRID * 1.15f) shade else color
    }
}

/**
 * Blockige Retro-Wolke aus gestapelten Rechtecken. Die Farbe kommt
 * seit den Kulissen von außen (ScenePaint) — der Standard ist die Wolke
 * der WIESE, damit Aufrufer ohne Kulisse unverändert bleiben.
 *
 * Zwei Formen ([shape]): 0 ist die Bestandswolke aus drei Stufen, 1 eine
 * breitere mit zwei Buckeln. [u] ist die Einheit der Form (Standard zwei
 * Zellen; eine kleine, ferne Wolke nimmt eine).
 *
 * Bevel-Look ohne Kontur: Licht oben links in Weiß, an der Unterkante
 * und rechts am Sockel ein kühler Schatten ([BevelPaint.cloudShade]).
 * Die Kanten sind eine [cell] breit, nicht die doppelte Wolkenzelle —
 * breiter wirkte die Wolke wie ein Kasten mit Rahmen.
 */
fun DrawScope.drawCloud(
    x: Float,
    y: Float,
    cell: Float,
    color: Color = CloudColor,
    shape: Int = 0,
    u: Float = cell * 2f,
    light: Color = Color.White,
    shade: Color = Color(BevelPaint.cloudShade(color.toArgbLong()))
) {
    val parts = CLOUD_PARTS[shape]
    for (p in parts.indices step 4) {
        drawRect(color = color, topLeft = Offset(x + parts[p] * u, y + parts[p + 1] * u), size = Size(parts[p + 2] * u, parts[p + 3] * u))
    }
    // Erst der Schatten unten und rechts am Sockel (dem ersten Teil),
    // dann das Licht auf den Oberkanten und links am Sockel.
    val bx = x + parts[0] * u
    val by = y + parts[1] * u
    val bw = parts[2] * u
    val bh = parts[3] * u
    drawRect(color = shade, topLeft = Offset(bx, by + bh - cell), size = Size(bw, cell))
    drawRect(color = shade, topLeft = Offset(bx + bw - cell, by), size = Size(cell, bh))
    val lights = CLOUD_LIGHTS[shape]
    for (p in lights.indices step 3) {
        drawRect(color = light, topLeft = Offset(x + lights[p] * u, y + lights[p + 1] * u), size = Size(lights[p + 2] * u, cell))
    }
    drawRect(color = light, topLeft = Offset(bx, by), size = Size(cell, bh - cell))
}

/**
 * Die Teile der Wolkenformen in Einheiten: je x, y, Breite, Höhe; das
 * erste Teil ist der Sockel. Form 0 ist Pixel für Pixel die Bestandswolke.
 */
private val CLOUD_PARTS: Array<FloatArray> = arrayOf(
    floatArrayOf(0f, 2f, 14f, 3f, 2f, 0f, 7f, 2f, 4f, -1.5f, 4f, 1.5f),
    floatArrayOf(0f, 2f, 16f, 2.5f, 1.5f, 0.5f, 6f, 1.5f, 7f, -0.5f, 7f, 2.5f, 9f, -1.5f, 3f, 1f)
)

/** Lichtkanten der Formen: je x, y, Breite (Höhe ist eine Zelle). */
private val CLOUD_LIGHTS: Array<FloatArray> = arrayOf(
    floatArrayOf(0f, 2f, 2f, 2f, 0f, 2f, 4f, -1.5f, 4f),
    floatArrayOf(0f, 2f, 1.5f, 1.5f, 0.5f, 5.5f, 7f, -0.5f, 2f, 9f, -1.5f, 3f)
)
