package de.robinrehbein.punkt.ui.screens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import de.robinrehbein.punkt.game.DayCycle
import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.GroundPaint
import de.robinrehbein.punkt.game.GroundStyle
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import de.robinrehbein.punkt.game.SkinPaint
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Exakte WCAG-2.x-Luminanzschwelle, an der weißer Kontrast (`#FFFFFF`) und
 * schwarzer Kontrast (`#000000`) identisch sind (~4,58:1):
 * `sqrt(1.05 * 0.05) - 0.05`.
 */
internal const val LIGHT_ICON_LUMINANCE_THRESHOLD = 0.17912878f

private fun linearizeChannel(srgb: Float): Float =
    if (srgb <= 0.04045f) srgb / 12.92f else ((srgb + 0.055f) / 1.055f).pow(2.4f)

/** Relative Leuchtdichte nach WCAG 2.x (0 = schwarz, 1 = weiß). */
internal fun relativeLuminance(argb: Long): Float {
    val r = linearizeChannel(((argb ushr 16) and 0xFFL).toFloat() / 255f)
    val g = linearizeChannel(((argb ushr 8) and 0xFFL).toFloat() / 255f)
    val b = linearizeChannel((argb and 0xFFL).toFloat() / 255f)
    return 0.2126f * r + 0.7152f * g + 0.0722f * b
}

/** Liefert `true`, wenn weiße Systemleisten-Symbole höheren Kontrast bieten als dunkle. */
internal fun needsLightSystemIcons(argb: Long): Boolean =
    relativeLuminance(argb) < LIGHT_ICON_LUMINANCE_THRESHOLD

/** Statusleisten-Kontrast anhand dunkler Overlays oder der tatsächlichen Himmelsfarbe. */
internal fun statusBarNeedsLightIcons(
    scene: SceneId,
    score: Int,
    darkOverlayOpen: Boolean,
    /** Liegt die Abdunklung des Game-Overs über dem Himmel ([GameOverScrim])? */
    scrimmed: Boolean = false
): Boolean {
    if (darkOverlayOpen) return true
    val sky = ScenePaint.skyFor(scene, score)
    return needsLightSystemIcons(if (scrimmed) underGameOverScrim(sky) else sky)
}

/** Eine Farbe der Welt, wie sie unter der fertigen Abdunklung aussieht. */
internal fun underGameOverScrim(argb: Long): Long =
    GameOverScrim.copy(alpha = GAME_OVER_SCRIM_ALPHA).compositeOver(Color(argb)).toArgb().toLong() and 0xFFFFFFFFL

/**
 * Grundfarbe des unteren Bildschirmrands im laufenden Spiel — inklusive
 * Nachtschleier wie in `WorldRenderer.drawTimingWorld`.
 */
internal fun navigationBarSurfaceArgb(scene: SceneId, score: Int): Long {
    val ground = ScenePaint.ground(scene) ?: return ScenePaint.skyFor(scene, score)
    val baseArgb = when (ground.style) {
        GroundStyle.NARBE -> ground.sand
        GroundStyle.DUENE -> ground.sand
        GroundStyle.WELLEN -> ground.sandShade
        GroundStyle.SCHNEE -> GroundPaint.ROCK
        GroundStyle.BORDSTEIN -> ground.sand
        GroundStyle.BASALT -> ground.sand
        GroundStyle.KORALLEN -> ground.sandShade
        GroundStyle.STEINPFAD -> ground.sand
        GroundStyle.PERMAFROST -> ground.sand
        GroundStyle.ROHRBODEN -> ground.sand
    }
    val stage = SkinPaint.skyStage(score)
    val veil = DayCycle.veil(stage)
    if (veil <= 0f) return baseArgb
    val baseR = ((baseArgb ushr 16) and 0xFFL).toFloat() / 255f
    val baseG = ((baseArgb ushr 8) and 0xFFL).toFloat() / 255f
    val baseB = (baseArgb and 0xFFL).toFloat() / 255f
    val tintArgb = DayCycle.veilColor(scene, stage)
    val tintR = ((tintArgb ushr 16) and 0xFFL).toFloat() / 255f
    val tintG = ((tintArgb ushr 8) and 0xFFL).toFloat() / 255f
    val tintB = (tintArgb and 0xFFL).toFloat() / 255f
    val outR = (baseR * (1f - veil * (1f - tintR)) * 255f).roundToInt().coerceIn(0, 255).toLong()
    val outG = (baseG * (1f - veil * (1f - tintG)) * 255f).roundToInt().coerceIn(0, 255).toLong()
    val outB = (baseB * (1f - veil * (1f - tintB)) * 255f).roundToInt().coerceIn(0, 255).toLong()
    return 0xFF000000L or (outR shl 16) or (outG shl 8) or outB
}

/**
 * Navigationsleisten-Kontrast:
 * - dunkle Overlays -> helle Symbole
 * - `READY` / `OVER` -> dunkle Symbole (helle Sand-/Gold-Leiste bis zum unteren Rand)
 * - `RUNNING` / `DYING` -> aus der modulierten Boden-/Himmelsfarbe abgeleitet
 */
internal fun navigationBarNeedsLightIcons(
    scene: SceneId,
    score: Int,
    phase: GamePhase,
    darkOverlayOpen: Boolean
): Boolean {
    if (darkOverlayOpen) return true
    if (phase == GamePhase.READY || phase == GamePhase.OVER) return false
    return needsLightSystemIcons(navigationBarSurfaceArgb(scene, score))
}
