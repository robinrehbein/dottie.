package de.robinrehbein.punkt.ui.world

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import de.robinrehbein.punkt.game.BevelPaint
import de.robinrehbein.punkt.game.DayCycle
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import de.robinrehbein.punkt.game.SkinPaint
import de.robinrehbein.punkt.game.TimingGame
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// Der Himmel über der Welt: Sonne, Mond, Sterne und Wolken. Wann was am
// Himmel steht, sagt DayCycle in :core; hier steht nur, wo.
//
// Lesbarkeit geht vor: Sonne und Mond stehen in den oberen Ecken, neben
// der Punktzahl und über dem Ring; die Abendsonne sinkt links hinter die
// ferne Ebene, weit unter der Bahn. Die Sterne sind einzelne Zellen und
// liegen wie im WELTRAUM hinter allem.

/** Anzahl der Nachtsterne außerhalb des WELTRAUMs — weniger als dort (110). */
internal const val NIGHT_STARS = 46

internal val NIGHT_STAR_HX = FloatArray(NIGHT_STARS) { worldHash(it * 2 + 501) }
internal val NIGHT_STAR_HY = FloatArray(NIGHT_STARS) { worldHash(it * 2 + 502) * 0.66f }
internal val NIGHT_STAR_KIND = FloatArray(NIGHT_STARS) { worldHash(it + 8111) }
internal val NIGHT_STAR_THRESHOLD = FloatArray(NIGHT_STARS) { 0.16f + (1f - NIGHT_STAR_KIND[it]) * 0.48f }
internal val NIGHT_STAR_SPEED = FloatArray(NIGHT_STARS) { 1f + NIGHT_STAR_KIND[it] * 2f }
internal val NIGHT_STAR_PHASE = FloatArray(NIGHT_STARS) { it * 2.3f }

private object CloudShadePalette {
    val keys: LongArray
    val shades: Array<Color>

    init {
        val unique = HashSet<Long>()
        unique.add(CloudColor.toArgbLong())
        for (scene in SceneId.entries) {
            for (stage in 0..6) {
                DayCycle.cloud(scene, stage.toFloat())?.let { unique.add(it) }
            }
        }
        val sorted = unique.toLongArray()
        sorted.sort()
        keys = sorted
        shades = Array(sorted.size) { Color(BevelPaint.cloudShade(sorted[it])) }
    }
}

internal fun cloudShadeColor(argb: Long): Color {
    val keys = CloudShadePalette.keys
    var lo = 0
    var hi = keys.size - 1
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        val value = keys[mid]
        when {
            value < argb -> lo = mid + 1
            value > argb -> hi = mid - 1
            else -> return CloudShadePalette.shades[mid]
        }
    }
    return Color(BevelPaint.cloudShade(argb))
}

private val RAY_SIGNS = intArrayOf(-1, 1)

private val DAY_SUN_LONG = LongArray(3) { stage ->
    BevelPaint.mix(DayCycle.SUN, DayCycle.SUN_LOW, (stage / 2.5f).coerceIn(0f, 1f) * 0.7f)
}
internal val DAY_SUN_COLOR = Array(3) { stage -> Color(DAY_SUN_LONG[stage]) }
internal val DAY_SUN_SHADE = Array(3) { stage -> Color(BevelPaint.mix(DAY_SUN_LONG[stage], DayCycle.SUN_SHADE, 0.5f)) }
internal val DAY_SUN_LIGHT = Array(3) { stage -> Color(BevelPaint.mix(DAY_SUN_LONG[stage], DayCycle.SUN_LIGHT, 0.7f)) }

internal val PIXEL_DISC_HALVES: Array<IntArray> = Array(13) { r ->
    IntArray(2 * r + 1) { idx ->
        val dy = idx - r
        floor(sqrt((r + 0.5f) * (r + 0.5f) - dy * dy.toFloat())).toInt()
    }
}

/**
 * Führt die animierte Himmelsphase ([FxState.skyPhase]) weich in Richtung
 * der aktuellen Score-Stufe. Beim allerersten Frame (`skyPhase < 0`)
 * springt sie direkt auf die Zielstufe, damit Standbilder und Tests
 * sofort das fertige Bild zeigen.
 */
internal fun advanceSkyPhase(fx: FxState, game: TimingGame, dt: Float) {
    advanceSkyPhase(fx, SkinPaint.skyStage(game.score), dt)
}

internal fun advanceSkyPhase(fx: FxState, targetStage: Int, dt: Float) {
    val target = targetStage.coerceIn(0, 6).toFloat()
    if (fx.skyPhase < 0f) {
        fx.skyPhase = target
        fx.skyStart = target
        fx.skyTarget = target
        fx.skyElapsed = SKY_TRANSITION_SECONDS
        return
    }
    if (target != fx.skyTarget) {
        fx.skyStart = fx.skyPhase
        fx.skyTarget = target
        fx.skyElapsed = 0f
    }
    if (fx.skyPhase != fx.skyTarget) {
        val safeDt = if (dt.isFinite() && dt > 0f) dt else 0f
        fx.skyElapsed = (fx.skyElapsed + safeDt).coerceAtMost(SKY_TRANSITION_SECONDS)
        val p = (fx.skyElapsed / SKY_TRANSITION_SECONDS).coerceIn(0f, 1f)
        fx.skyPhase = if (p >= 1f) fx.skyTarget else lerp(fx.skyStart, fx.skyTarget, easeInOutCubic(p))
    }
}

/**
 * Nachtsterne: erscheinen gestaffelt mit der Abendstufe (helle Sterne
 * zuerst, schwächere folgen bis in die tiefe Nacht) und funkeln wie im
 * WELTRAUM. Sie stehen fest (ohne Drift) in den oberen zwei Dritteln des
 * Himmels.
 */
internal fun DrawScope.drawNightStars(night: Float, time: Float, cell: Float) {
    if (night <= 0.05f || !hasDrawableBounds(size.width, size.height)) return
    val w = size.width
    val h = size.height
    val star = Color(DayCycle.NIGHT_STAR)
    val crossH = Size(cell * 3f, cell)
    val crossV = Size(cell, cell * 3f)
    val dotSize = Size(cell, cell)
    for (i in 0 until NIGHT_STARS) {
        val x = snap(NIGHT_STAR_HX[i] * w, cell)
        val y = snap(NIGHT_STAR_HY[i] * h, cell)
        val kind = NIGHT_STAR_KIND[i]
        val twinkle = 0.55f + 0.45f * sin(time * NIGHT_STAR_SPEED[i] + NIGHT_STAR_PHASE[i])
        // Gestaffeltes Einblenden: helle Sterne zuerst, schwächere später.
        val a = (((night - NIGHT_STAR_THRESHOLD[i]) / 0.28f).coerceIn(0f, 1f) * twinkle).coerceIn(0f, 1f)
        if (a <= 0.01f) continue
        if (kind > 0.88f) {
            drawRect(star, Offset(x - cell, y), crossH, alpha = a)
            drawRect(star, Offset(x, y - cell), crossV, alpha = a)
        } else {
            drawRect(star, Offset(x, y), dotSize, alpha = a * 0.8f)
        }
    }
}

/**
 * Sonne oder Mond je nach stufenloser Himmelsphase (`0..6`, Variante B
 * Horizont-Wechsel):
 * - Tagessonne bleibt oben rechts außerhalb des Rings und verblasst sanft
 *   über die Dämmerung (Phase 2.0..2.8).
 * - Abendsonne taucht links hinter dem Horizont auf (Phase 2.2..3.0) und
 *   versinkt bis Phase 5.0 hinter der fernen Ebene.
 * - Vollmond steigt in der Nacht (Phase 4.25..5.0) oben links herauf.
 *
 * Muss VOR der fernen Ebene gezeichnet werden, damit die Abendsonne
 * hinter Hügeln, Tafelbergen und Häusern versinkt.
 */
internal fun DrawScope.drawSkyBody(phase: Float, sky: Color, time: Float, cell: Float) {
    val w = size.width
    val h = size.height
    if (!hasDrawableBounds(w, h)) return
    val groundY = ScenePaint.groundY(h)
    clipRect(left = -40f, top = -40f, right = w + 40f, bottom = groundY + cell * 2f) {
        if (phase < 2.85f) {
            val t = (phase / 2.8f).coerceIn(0f, 1f)
            // Unterhalb des Einstellungs-Knopfs rechts oben (inkl. realer
            // Statusleisten-Hoehe) und ueber der rechten Flanke des Rings —
            // auch auf 720x1280 komplett frei.
            val cx = lerp(w * 0.87f, w * 0.91f, t).roundToInt().toFloat()
            val cy = lerp(h * 0.185f, h * 0.24f, t).roundToInt().toFloat()
            val alpha = if (phase <= 2f) 1f else 1f - smoothstep(2f, 2.8f, phase)
            if (alpha > 0.005f) {
                val rayScale = if (phase <= 2f) lerp(1f, 0.7f, phase / 2f) else lerp(0.7f, 0.1f, (phase - 2f) / 0.8f)
                val sun: Color
                val shade: Color
                val light: Color
                when (phase) {
                    0f -> {
                        sun = DAY_SUN_COLOR[0]
                        shade = DAY_SUN_SHADE[0]
                        light = DAY_SUN_LIGHT[0]
                    }
                    1f -> {
                        sun = DAY_SUN_COLOR[1]
                        shade = DAY_SUN_SHADE[1]
                        light = DAY_SUN_LIGHT[1]
                    }
                    2f -> {
                        sun = DAY_SUN_COLOR[2]
                        shade = DAY_SUN_SHADE[2]
                        light = DAY_SUN_LIGHT[2]
                    }
                    else -> {
                        val sunLong = BevelPaint.mix(DayCycle.SUN, DayCycle.SUN_LOW, (phase / 2.5f).coerceIn(0f, 1f) * 0.7f)
                        sun = Color(sunLong)
                        shade = Color(BevelPaint.mix(sunLong, DayCycle.SUN_SHADE, 0.5f))
                        light = Color(BevelPaint.mix(sunLong, DayCycle.SUN_LIGHT, 0.7f))
                    }
                }
                val r = 4
                if (rayScale > 0.05f) {
                    val ray = cell * (2f + (sin(time * 1.6f) > 0f).toFloat()) * rayScale
                    val gap = cell * (r + 2)
                    drawRect(sun, Offset(cx - cell / 2f, cy - gap - ray), Size(cell, ray), alpha = alpha)
                    drawRect(sun, Offset(cx - cell / 2f, cy + gap), Size(cell, ray), alpha = alpha)
                    drawRect(sun, Offset(cx - gap - ray, cy - cell / 2f), Size(ray, cell), alpha = alpha)
                    drawRect(sun, Offset(cx + gap, cy - cell / 2f), Size(ray, cell), alpha = alpha)
                    val d = cell * (r + 1)
                    val rayDotSize = Size(cell, cell)
                    for (sx in RAY_SIGNS) for (sy in RAY_SIGNS) {
                        drawRect(sun, Offset(cx + sx * d - cell / 2f, cy + sy * d - cell / 2f), rayDotSize, alpha = alpha)
                    }
                }
                pixelDisc(cx, cy, r, cell, sun, alpha = alpha)
                drawRect(shade, Offset(cx + cell, cy + cell * 2f), Size(cell * 3f, cell), alpha = alpha)
                drawRect(shade, Offset(cx + cell * 3f, cy), Size(cell, cell * 2f), alpha = alpha)
                drawRect(light, Offset(cx - cell * 2f, cy - cell * 3f), Size(cell * 2f, cell), alpha = alpha)
                drawRect(light, Offset(cx - cell * 3f, cy - cell * 2f), Size(cell, cell * 2f), alpha = alpha)
            }
        }

        if (phase > 2.15f && phase < 5.05f) {
            val cx = snap(w * 0.2f, cell)
            val cy: Float
            val alpha: Float
            when {
                phase <= 3f -> {
                    val t = easeInOutCubic(((phase - 2.2f) / 0.8f).coerceIn(0f, 1f))
                    cy = lerp(groundY + h * 0.07f, groundY - h * 0.085f, t).roundToInt().toFloat()
                    alpha = smoothstep(2.2f, 2.55f, phase)
                }
                phase <= 4f -> {
                    val t = easeInOutCubic((phase - 3f).coerceIn(0f, 1f))
                    cy = lerp(groundY - h * 0.085f, groundY - h * 0.055f, t).roundToInt().toFloat()
                    alpha = 1f
                }
                else -> {
                    val t = easeInOutCubic((phase - 4f).coerceIn(0f, 1f))
                    cy = lerp(groundY - h * 0.055f, groundY + h * 0.09f, t).roundToInt().toFloat()
                    alpha = 1f - smoothstep(0.55f, 1f, t)
                }
            }
            if (alpha > 0.005f) {
                val r = 8
                pixelDisc(cx, cy, r + 3, cell, Color(DayCycle.SUN_LOW_LIGHT), alpha = 0.18f * alpha)
                pixelDisc(cx, cy, r, cell, Color(DayCycle.SUN_LOW), alpha = alpha)
                drawRect(Color(DayCycle.SUN_LOW_LIGHT), Offset(cx - cell * 4f, cy - cell * 6f), Size(cell * 5f, cell), alpha = alpha)
                drawRect(Color(DayCycle.SUN_LOW_LIGHT), Offset(cx - cell * 6f, cy - cell * 4f), Size(cell * 2f, cell * 2f), alpha = alpha)
                for (k in 0 until 3) {
                    drawRect(
                        sky,
                        Offset(cx - cell * (r + 1), cy + cell * (1.5f + k * 2.5f)),
                        Size(cell * (2 * r + 3), cell * (1 + k / 2)),
                        alpha = alpha
                    )
                }
            }
        }

        if (phase > 4.25f) {
            val mt = smoothstep(4.25f, 5.0f, phase)
            if (mt > 0.005f) {
                val cx = snap(w * 0.15f, cell)
                val cy = lerp(h * 0.145f, h * 0.075f, mt).roundToInt().toFloat()
                val r = 4
                pixelDisc(cx, cy, r + 2, cell, Color(DayCycle.MOON), alpha = 0.12f * mt)
                pixelDisc(cx, cy, r, cell, Color(DayCycle.MOON), alpha = mt)
                val crater = Color(DayCycle.MOON_SHADE)
                drawRect(crater, Offset(cx - cell * 2f, cy - cell), Size(cell * 2f, cell * 2f), alpha = mt)
                drawRect(crater, Offset(cx + cell, cy + cell), Size(cell * 2f, cell), alpha = mt)
                drawRect(crater, Offset(cx + cell, cy - cell * 3f), Size(cell, cell), alpha = mt)
                // Schattenrand rechts unten: der Mond ist eine Kugel, keine Scheibe.
                drawRect(crater, Offset(cx + cell * 3f, cy), Size(cell, cell * 2f), alpha = mt)
                drawRect(crater, Offset(cx + cell, cy + cell * 3f), Size(cell * 2f, cell), alpha = mt)
            }
        }
    }
}

private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private fun easeInOutCubic(t: Float): Float =
    if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).let { it * it * it } / 2f

private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun Boolean.toFloat(): Float = if (this) 1f else 0f

/**
 * Pixel-Scheibe mit Radius [r] Zellen um ([cx], [cy]), Zeile für Zeile
 * als ein Rechteck — eine Scheibe sind so 2r+1 Rechtecke.
 */
internal fun DrawScope.pixelDisc(cx: Float, cy: Float, r: Int, cell: Float, color: Color, alpha: Float = 1f) {
    val halves = if (r in PIXEL_DISC_HALVES.indices) PIXEL_DISC_HALVES[r] else null
    for (dy in -r..r) {
        val half = halves?.get(dy + r) ?: floor(sqrt((r + 0.5f) * (r + 0.5f) - dy * dy.toFloat())).toInt()
        drawRect(
            color,
            Offset(cx - half * cell, cy + dy * cell - cell / 2f),
            Size((half * 2 + 1) * cell, cell),
            alpha = alpha
        )
    }
}

// ===== Wolken =====

/**
 * Die Wolken einer Welt: drei statt zwei, in zwei Formen und zwei
 * Größen, jede mit eigener Geschwindigkeit — die kleine ist weiter weg
 * und zieht langsamer. Alle bleiben über dem Ring.
 *
 * Jede Wolke läuft auf ihrer eigenen Runde über die ganze Bildbreite
 * plus ihre eigene Breite: Sie verlässt das Bild links vollständig, bevor
 * sie rechts wieder hereinkommt. Vorher sprang sie mit `drift % (1,4 w)`
 * mitten im Bild aus dem Nichts an ihren Startplatz.
 *
 * [top] und [bottom] sind der Himmelsstreifen, in dem sie ziehen dürfen;
 * [speed] skaliert die Drift (das Schaufenster zieht schneller).
 */
internal fun DrawScope.drawClouds(
    color: Color,
    time: Float,
    cell: Float,
    top: Float,
    bottom: Float,
    speed: Float = 1f,
    light: Color = Color.White
) {
    val w = size.width
    val h = size.height
    if (!hasDrawableBounds(w, h)) return
    val band = bottom - top
    val shade = cloudShadeColor(color.toArgbLong())
    for (i in CLOUD_START.indices) {
        val u = if (CLOUD_SMALL[i]) cell else cell * 2f
        val cw = u * 16f
        val lap = w + cw * 2f
        val drift = time * h * CLOUD_SPEED[i] * speed
        val x = ((CLOUD_START[i] * w - drift) % lap + lap) % lap - cw
        // Die Form reicht 1,5 Einheiten über y und 5 darunter.
        val y = snap(top + u * 1.5f + (band - u * 6.5f).coerceAtLeast(0f) * CLOUD_Y[i], cell)
        drawCloud(x.roundToInt().toFloat(), y, cell, color, CLOUD_SHAPE[i], u, light, shade = shade)
    }
}

private val CLOUD_START = floatArrayOf(0.1f, 0.78f, 0.45f)
private val CLOUD_Y = floatArrayOf(0.25f, 0.62f, 0.9f)
private val CLOUD_SPEED = floatArrayOf(0.01f, 0.012f, 0.006f)
private val CLOUD_SMALL = booleanArrayOf(false, false, true)
private val CLOUD_SHAPE = intArrayOf(0, 1, 0)

/** Auf ganze Zellen abrunden: Sonne, Mond und Sterne stehen im Raster. */
private fun snap(v: Float, cell: Float): Float = floor(v / cell) * cell
