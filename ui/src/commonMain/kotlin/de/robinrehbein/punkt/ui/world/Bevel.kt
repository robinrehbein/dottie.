package de.robinrehbein.punkt.ui.world

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import de.robinrehbein.punkt.game.BevelPaint
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import kotlin.math.roundToInt

// Die zwei Zeichenmittel des Bevel-Looks (docs/bevel-look.md). Sie
// rechnen keine Farben: Die Kanten kommen aus BevelPaint in :core, damit
// Telefon, iOS und Uhr dieselben Töne treffen. Hier steht nur, WO eine
// Kante liegt.

/** Compose-Farbe als ARGB-Long, wie :core sie erwartet. */
internal fun Color.toArgbLong(): Long = toArgb().toLong() and 0xFFFFFFFFL

private object BevelPaletteInit {
    val keys: LongArray
    val lights: LongArray
    val darks: LongArray

    init {
        val unique = HashSet<Long>(64)
        for (sceneId in SceneId.entries) {
            val scene = ScenePaint.of(sceneId)
            for (prop in scene.props) {
                unique.add(prop.dark)
                unique.add(prop.body)
                unique.add(prop.light)
                unique.add(prop.stem)
                unique.add(prop.stemShade)
                for (accent in prop.accents) {
                    unique.add(accent)
                }
            }
            scene.ground?.let { ground ->
                unique.add(ground.sand)
                unique.add(ground.sandShade)
                unique.add(ground.turfDark)
                unique.add(ground.turfLight)
            }
        }
        unique.add(PanelSand.toArgbLong())
        unique.add(DotBody.toArgbLong())
        unique.add(OutlineColor.toArgbLong())
        unique.add(0xFFFFFFFFL)
        unique.add(0xFF74BF2EL)
        unique.add(0xFFB9B28AL)
        unique.add(0xFFE53935L)
        val sorted = unique.toLongArray().also { it.sort() }
        keys = sorted
        lights = LongArray(sorted.size) { BevelPaint.light(sorted[it]) }
        darks = LongArray(sorted.size) { BevelPaint.dark(sorted[it]) }
    }
}

private val BEVEL_KEYS: LongArray = BevelPaletteInit.keys
private val BEVEL_LIGHTS: LongArray = BevelPaletteInit.lights
private val BEVEL_DARKS: LongArray = BevelPaletteInit.darks

private fun bevelLookupIndex(argb: Long): Int {
    var lo = 0
    var hi = BEVEL_KEYS.size - 1
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        val midVal = BEVEL_KEYS[mid]
        when {
            midVal < argb -> lo = mid + 1
            midVal > argb -> hi = mid - 1
            else -> return mid
        }
    }
    return -1
}

/** Vorberechnete Lichtkante für bekannte Palettenfarben, sonst direkter BevelPaint-Aufruf. */
internal fun bevelLight(argb: Long): Color {
    val idx = bevelLookupIndex(argb)
    return Color(if (idx >= 0) BEVEL_LIGHTS[idx] else BevelPaint.light(argb))
}

/** Vorberechnete Schattenkante für bekannte Palettenfarben, sonst direkter BevelPaint-Aufruf. */
internal fun bevelDark(argb: Long): Color {
    val idx = bevelLookupIndex(argb)
    return Color(if (idx >= 0) BEVEL_DARKS[idx] else BevelPaint.dark(argb))
}

/**
 * Fläche mit Bevel: Grundfarbe, dann die dunkle Kante unten und rechts,
 * darüber die helle oben und links — an den Ecken oben rechts und unten
 * links gewinnt damit das Licht, wie in drawZoneBlock.
 *
 * [edge] ist die Kantenbreite, auf ganze Pixel gerundet. Flächen unter
 * drei Kantenbreiten bleiben flach: Dort bliebe zwischen Licht und
 * Schatten keine Grundfarbe übrig, und die Form läse sich als Streifen.
 */
internal fun DrawScope.bevelRect(
    color: Color,
    topLeft: Offset,
    size: Size,
    edge: Float,
    light: Color = Color.Unspecified,
    dark: Color = Color.Unspecified,
    alpha: Float = 1f
) {
    drawRect(color, topLeft, size, alpha = alpha)
    val e = edge.roundToInt().coerceAtLeast(1).toFloat()
    if (size.width < e * 3f || size.height < e * 3f) return
    val argb = if (light == Color.Unspecified || dark == Color.Unspecified) color.toArgbLong() else 0L
    val resolvedLight = if (light == Color.Unspecified) bevelLight(argb) else light
    val resolvedDark = if (dark == Color.Unspecified) bevelDark(argb) else dark
    drawRect(resolvedDark, Offset(topLeft.x, topLeft.y + size.height - e), Size(size.width, e), alpha = alpha)
    drawRect(resolvedDark, Offset(topLeft.x + size.width - e, topLeft.y), Size(e, size.height), alpha = alpha)
    drawRect(resolvedLight, topLeft, Size(size.width - e, e), alpha = alpha)
    drawRect(resolvedLight, topLeft, Size(e, size.height - e), alpha = alpha)
}
