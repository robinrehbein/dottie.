package de.robinrehbein.punkt.ui.world

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import de.robinrehbein.punkt.game.TimingGame
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Taktiles Treffer-Feedback direkt auf dem Pixel-Raster der Bahn:
 *
 * - Ein kurzer Funken-Impuls ([HitBurst]) an der exakten Trefferstelle
 *   auf dem Ring — gruen bei normalem Treffer, gold-weiss mit wachsendem
 *   Ring bei PERFEKT (leicht skaliert mit der Serie), eisweiss bei BLIND!.
 * - Ein knapper Groessen-Impuls am Vogel ([dotHitScale]) fuer 0,14 s nach
 *   jedem Treffer, damit die Richtungs-Umkehr spuerbar einrastet.
 *
 * Rein kosmetisch, deterministisch ohne Zufallszahlen und ohne Allokation
 * im Zeichenpfad.
 */

enum class HitKind { NORMAL, PERFECT, BLIND }

class HitBurst(
    val angle: Float,
    val kind: HitKind,
    val streak: Int = 0
) {
    var age: Float = 0f
}

internal const val HIT_BURST_SECONDS = 0.28f
internal const val PERFECT_BURST_SECONDS = 0.42f
internal const val BLIND_BURST_SECONDS = 0.34f
internal const val MAX_HIT_BURSTS = 4

internal const val DOT_HIT_PULSE_SECONDS = 0.14f
internal const val DOT_HIT_PULSE = 0.10f
internal const val DOT_PERFECT_PULSE = 0.18f

internal const val ZONE_SPAWN_SECONDS = 0.12f
internal const val THUD_PUFF_SECONDS = 0.36f

private val BlindBurstLight = Color(0xFFE8F2FF)

private const val HIT_NORMAL_SPARKS = 6
private const val HIT_BLIND_SPARKS = 8
private const val HIT_TWO_PI = 2f * PI.toFloat()

internal val HIT_NORMAL_COS = FloatArray(HIT_NORMAL_SPARKS) { k ->
    cos(k.toFloat() / HIT_NORMAL_SPARKS * HIT_TWO_PI)
}
internal val HIT_NORMAL_SIN = FloatArray(HIT_NORMAL_SPARKS) { k ->
    sin(k.toFloat() / HIT_NORMAL_SPARKS * HIT_TWO_PI)
}
internal val HIT_BLIND_COS = FloatArray(HIT_BLIND_SPARKS) { k ->
    cos(k.toFloat() / HIT_BLIND_SPARKS * HIT_TWO_PI)
}
internal val HIT_BLIND_SIN = FloatArray(HIT_BLIND_SPARKS) { k ->
    sin(k.toFloat() / HIT_BLIND_SPARKS * HIT_TWO_PI)
}
internal val HIT_PERFECT_COS: Array<FloatArray> = Array(5) { extra ->
    val count = 8 + extra
    FloatArray(count) { k ->
        cos(k.toFloat() / count * HIT_TWO_PI + if (k % 2 == 1) 0.14f else 0f)
    }
}
internal val HIT_PERFECT_SIN: Array<FloatArray> = Array(5) { extra ->
    val count = 8 + extra
    FloatArray(count) { k ->
        sin(k.toFloat() / count * HIT_TWO_PI + if (k % 2 == 1) 0.14f else 0f)
    }
}

internal fun HitBurst.duration(): Float = when (kind) {
    HitKind.NORMAL -> HIT_BURST_SECONDS
    HitKind.PERFECT -> PERFECT_BURST_SECONDS
    HitKind.BLIND -> BLIND_BURST_SECONDS
}

/** Merkt einen Treffer-Impuls an [angle] auf der Bahn. */
fun FxState.addHitBurst(angle: Float, kind: HitKind, streak: Int = 0) {
    if (hitBursts.size >= MAX_HIT_BURSTS) hitBursts.removeAt(0)
    hitBursts.add(HitBurst(angle = angle, kind = kind, streak = streak.coerceIn(0, 5)))
}

/** Schreibt alle laufenden Treffer-Impulse sowie Zonen-Pop und Aufprall-Staub um [dt] Sekunden fort. */
fun advanceHitBursts(fx: FxState, dt: Float) {
    if (!dt.isFinite() || dt <= 0f) return
    if (fx.hitBursts.isNotEmpty()) {
        val iterator = fx.hitBursts.iterator()
        while (iterator.hasNext()) {
            val burst = iterator.next()
            burst.age += dt
            if (burst.age >= burst.duration()) iterator.remove()
        }
    }
    if (fx.zoneSpawnAge >= 0f) {
        fx.zoneSpawnAge += dt
        if (fx.zoneSpawnAge >= ZONE_SPAWN_SECONDS) fx.zoneSpawnAge = -1f
    }
    if (fx.thudPuffAge >= 0f) {
        fx.thudPuffAge += dt
        if (fx.thudPuffAge >= THUD_PUFF_SECONDS) fx.thudPuffAge = -1f
    }
}

/**
 * Kurzer Einplopp-Impuls einer neuen Zielzone nach jedem Treffer:
 * 0,78x -> 1,06x -> 1,0x über [ZONE_SPAWN_SECONDS]. Inaktiv (< 0, >= Dauer, NaN)
 * liefert immer exakt 1,0.
 */
fun zoneSpawnScale(age: Float): Float {
    if (!age.isFinite() || age < 0f || age >= ZONE_SPAWN_SECONDS) return 1f
    val q = age / ZONE_SPAWN_SECONDS
    return if (q <= 0.55f) {
        val t = q / 0.55f
        0.78f + (1.06f - 0.78f) * (1f - (1f - t) * (1f - t))
    } else {
        val t = (q - 0.55f) / 0.45f
        1.06f + (1.0f - 1.06f) * t
    }
}

/**
 * Kurzer Groessen-Impuls des Vogels direkt nach einem Treffer: rastet
 * sofort auf 1,10x (normal) bzw. 1,18x (PERFEKT) ein und faellt weich auf
 * 1,0x zurueck. In READY, DYING und OVER immer exakt 1,0.
 */
fun dotHitScale(game: TimingGame): Float {
    if (game.phase != GamePhase.RUNNING || game.hits <= 0) return 1f
    val t = game.timeSinceHit
    if (!t.isFinite() || t < 0f || t >= DOT_HIT_PULSE_SECONDS) return 1f
    val q = (t / DOT_HIT_PULSE_SECONDS).coerceIn(0f, 1f)
    val decay = (1f - q) * (1f - q)
    val peak = if (game.lastHitPerfect) DOT_PERFECT_PULSE else DOT_HIT_PULSE
    return 1f + peak * decay
}

/**
 * Goldener Serien-Schimmer hinter dem Vogel ab 2x PERFEKT in Folge:
 * 2 bis 4 kleine Pixel-Funken laufen entlang der Bahn knapp hinter dem
 * Vogel her — nie vor ihm, damit die Zielzone frei bleibt. Rein aus
 * Winkel, Richtung und Uhr gerechnet, ohne Zufall und ohne Allokation.
 */
internal fun DrawScope.drawStreakShimmer(
    game: TimingGame,
    cx: Float,
    cy: Float,
    radius: Float,
    cell: Float
) {
    if (game.phase != GamePhase.RUNNING || game.perfectStreak < 2) return
    val count = game.perfectStreak.coerceIn(2, 4)
    val t = game.elapsed
    val s = max(1f, cell.roundToInt().toFloat())
    val halfS = s * 0.5f
    val outlineSize = Size(s * 2f, s * 2f)
    val sparkSize = Size(s, s)
    for (k in 0 until count) {
        val lag = (k + 1) * 0.085f + 0.03f * sin(t * 9f + k * 2.1f)
        val a = game.angle - game.direction * lag
        val radial = sin(t * 11f + k * 1.7f) * cell * (1.2f + k * 0.35f)
        val px = (cx + cos(a) * (radius + radial) - halfS).roundToInt().toFloat()
        val py = (cy + sin(a) * (radius + radial) - halfS).roundToInt().toFloat()
        val twinkle = 0.55f + 0.45f * sin(t * 14f + k * 2.4f)
        val alpha = (twinkle * (1f - k * 0.16f)).coerceIn(0.25f, 1f)
        val color = when (k % 3) {
            0 -> Color.White
            1 -> DotShine
            else -> DotBody
        }
        drawRect(color = OutlineColor.copy(alpha = alpha * 0.65f), topLeft = Offset(px - halfS, py - halfS), size = outlineSize)
        drawRect(color = color.copy(alpha = alpha), topLeft = Offset(px, py), size = sparkSize)
    }
}

/**
 * Zeichnet alle aktiven Treffer-Impulse an ihrer Trefferstelle auf dem
 * Ring: ein wachsender Pixel-Rahmen plus ausstrahlende Pixel-Funken.
 */
internal fun DrawScope.drawHitBursts(
    fx: FxState,
    cx: Float,
    cy: Float,
    radius: Float,
    cell: Float
) {
    if (fx.hitBursts.isEmpty()) return
    val ringStroke = fx.strokeFor(max(1f, cell))
    for (i in fx.hitBursts.indices) {
        val burst = fx.hitBursts[i]
        val q = (burst.age / burst.duration()).coerceIn(0f, 1f)
        if (q >= 1f) continue
        val ease = 1f - (1f - q) * (1f - q)
        val cosB = cos(burst.angle)
        val sinB = sin(burst.angle)
        val hx = cx + cosB * radius
        val hy = cy + sinB * radius

        when (burst.kind) {
            HitKind.NORMAL -> {
                val ringShare = (q / 0.65f).coerceIn(0f, 1f)
                if (ringShare < 1f) {
                    val side = (cell * (4.5f + ringShare * 5.0f)).roundToInt().toFloat()
                    drawRect(
                        color = GrassShineCore.copy(alpha = (1f - ringShare) * 0.85f),
                        topLeft = Offset((hx - side / 2f).roundToInt().toFloat(), (hy - side / 2f).roundToInt().toFloat()),
                        size = Size(side, side),
                        style = ringStroke
                    )
                }
                val alpha = (1f - q).coerceIn(0f, 1f)
                val s = max(1f, (cell * (1.8f - q * 0.9f)).roundToInt().toFloat())
                val halfS = s / 2f
                val halfCell = cell * 0.5f
                val dist = cell * (2.5f + ease * 8.5f)
                val drawOutline = q < 0.55f
                val outlineColor = OutlineColor.copy(alpha = alpha * 0.8f)
                val outlineSize = Size(s + cell, s + cell)
                val sparkSize = Size(s, s)
                val cEven = GrassShineCore.copy(alpha = alpha)
                val cOdd = GrassLight.copy(alpha = alpha)
                for (k in 0 until HIT_NORMAL_SPARKS) {
                    val ck = HIT_NORMAL_COS[k]
                    val sk = HIT_NORMAL_SIN[k]
                    val px = (hx + (cosB * ck - sinB * sk) * dist - halfS).roundToInt().toFloat()
                    val py = (hy + (sinB * ck + cosB * sk) * dist - halfS).roundToInt().toFloat()
                    if (drawOutline) {
                        drawRect(
                            color = outlineColor,
                            topLeft = Offset(px - halfCell, py - halfCell),
                            size = outlineSize
                        )
                    }
                    drawRect(
                        color = if (k % 2 == 0) cEven else cOdd,
                        topLeft = Offset(px, py),
                        size = sparkSize
                    )
                }
            }

            HitKind.PERFECT -> {
                val extra = burst.streak.coerceIn(0, 4)
                val ringShare = (q / 0.78f).coerceIn(0f, 1f)
                if (ringShare < 1f) {
                    val side = (cell * (5.0f + ringShare * (8.5f + extra * 1.2f))).roundToInt().toFloat()
                    drawRect(
                        color = ZoneCoreHalo.copy(alpha = (1f - ringShare) * 0.95f),
                        topLeft = Offset((hx - side / 2f).roundToInt().toFloat(), (hy - side / 2f).roundToInt().toFloat()),
                        size = Size(side, side),
                        style = ringStroke
                    )
                }
                val innerShare = ((q - 0.12f) / 0.65f).coerceIn(0f, 1f)
                if (q > 0.12f && innerShare < 1f) {
                    val side = (cell * (3.5f + innerShare * (6.5f + extra * 0.8f))).roundToInt().toFloat()
                    drawRect(
                        color = DotBody.copy(alpha = (1f - innerShare) * 0.85f),
                        topLeft = Offset((hx - side / 2f).roundToInt().toFloat(), (hy - side / 2f).roundToInt().toFloat()),
                        size = Size(side, side),
                        style = ringStroke
                    )
                }
                val sparkCos = HIT_PERFECT_COS[extra]
                val sparkSin = HIT_PERFECT_SIN[extra]
                val count = sparkCos.size
                val alpha = (1f - q).coerceIn(0f, 1f)
                val halfCell = cell * 0.5f
                val drawOutline = q < 0.6f
                val outlineColor = OutlineColor.copy(alpha = alpha * 0.85f)
                val c0 = Color.White.copy(alpha = alpha)
                val c1 = DotShine.copy(alpha = alpha)
                val c2 = DotBody.copy(alpha = alpha)
                val distEven = cell * (2.5f + ease * (12.5f + extra))
                val distOdd = cell * (2.5f + ease * (8.5f + extra * 0.7f))
                val sEven = max(1f, (cell * (2.3f - q * 1.1f)).roundToInt().toFloat())
                val sOdd = max(1f, (cell * (1.8f - q * 1.1f)).roundToInt().toFloat())
                val halfSEven = sEven / 2f
                val halfSOdd = sOdd / 2f
                val sparkSizeEven = Size(sEven, sEven)
                val sparkSizeOdd = Size(sOdd, sOdd)
                val outlineSizeEven = Size(sEven + cell, sEven + cell)
                val outlineSizeOdd = Size(sOdd + cell, sOdd + cell)
                for (k in 0 until count) {
                    val odd = k % 2 == 1
                    val dist = if (odd) distOdd else distEven
                    val halfS = if (odd) halfSOdd else halfSEven
                    val ck = sparkCos[k]
                    val sk = sparkSin[k]
                    val px = (hx + (cosB * ck - sinB * sk) * dist - halfS).roundToInt().toFloat()
                    val py = (hy + (sinB * ck + cosB * sk) * dist - halfS).roundToInt().toFloat()
                    if (drawOutline) {
                        drawRect(
                            color = outlineColor,
                            topLeft = Offset(px - halfCell, py - halfCell),
                            size = if (odd) outlineSizeOdd else outlineSizeEven
                        )
                    }
                    val color = when (k % 3) {
                        0 -> c0
                        1 -> c1
                        else -> c2
                    }
                    drawRect(color = color, topLeft = Offset(px, py), size = if (odd) sparkSizeOdd else sparkSizeEven)
                }
            }

            HitKind.BLIND -> {
                val ringShare = (q / 0.72f).coerceIn(0f, 1f)
                if (ringShare < 1f) {
                    val side = (cell * (4.5f + ringShare * 6.5f)).roundToInt().toFloat()
                    drawRect(
                        color = BlindBurstLight.copy(alpha = (1f - ringShare) * 0.9f),
                        topLeft = Offset((hx - side / 2f).roundToInt().toFloat(), (hy - side / 2f).roundToInt().toFloat()),
                        size = Size(side, side),
                        style = ringStroke
                    )
                }
                val alpha = (1f - q).coerceIn(0f, 1f)
                val s = max(1f, (cell * (2.0f - q * 1.0f)).roundToInt().toFloat())
                val halfS = s / 2f
                val halfCell = cell * 0.5f
                val dist = cell * (2.5f + ease * 10.0f)
                val drawOutline = q < 0.55f
                val outlineColor = OutlineColor.copy(alpha = alpha * 0.8f)
                val outlineSize = Size(s + cell, s + cell)
                val sparkSize = Size(s, s)
                val cEven = Color.White.copy(alpha = alpha)
                val cOdd = BlindBurstLight.copy(alpha = alpha)
                for (k in 0 until HIT_BLIND_SPARKS) {
                    val ck = HIT_BLIND_COS[k]
                    val sk = HIT_BLIND_SIN[k]
                    val px = (hx + (cosB * ck - sinB * sk) * dist - halfS).roundToInt().toFloat()
                    val py = (hy + (sinB * ck + cosB * sk) * dist - halfS).roundToInt().toFloat()
                    if (drawOutline) {
                        drawRect(
                            color = outlineColor,
                            topLeft = Offset(px - halfCell, py - halfCell),
                            size = outlineSize
                        )
                    }
                    drawRect(
                        color = if (k % 2 == 0) cEven else cOdd,
                        topLeft = Offset(px, py),
                        size = sparkSize
                    )
                }
            }
        }
    }
}

/**
 * Sechs deterministische Staub-Pixel beim Boden-Aufprall nach dem Mario-Tod.
 * Nicht im WELTRAUM (kein Boden).
 */
internal fun DrawScope.drawThudPuff(
    fx: FxState,
    cx: Float,
    radius: Float,
    groundY: Float,
    cell: Float,
    scene: SceneId
) {
    if (!fx.thudPuffAge.isFinite() || fx.thudPuffAge < 0f || fx.thudPuffAge >= THUD_PUFF_SECONDS) return
    if (scene == SceneId.WELTRAUM) return
    val q = (fx.thudPuffAge / THUD_PUFF_SECONDS).coerceIn(0f, 1f)
    val ease = 1f - (1f - q) * (1f - q)
    val alpha = (1f - q).coerceIn(0f, 1f)
    val impactX = cx + cos(fx.thudPuffAngle) * radius
    val dust = ScenePaint.of(scene).ground?.let { Color(it.sand) } ?: GroundSandShade
    val arc = 4f * q * (1f - q)
    val drawOutline = q < 0.7f
    val halfCell = cell * 0.5f
    val outlineColor = OutlineColor.copy(alpha = alpha * 0.65f)
    val dustColor = dust.copy(alpha = alpha)

    for (k in 0 until 3) {
        val spread = cell * ((1.5f + k * 1.4f) + ease * (4.0f + k * 2.2f))
        val hop = cell * (3.2f - k * 0.6f) * arc
        val s = max(1f, (cell * (2.6f - k * 0.35f - q * 1.0f)).roundToInt().toFloat())
        val halfS = s / 2f
        val py = (groundY - hop - s).roundToInt().toFloat()
        val dustSize = Size(s, s)
        val outlineSize = Size(s + cell, s + cell)
        for (dir in -1..1 step 2) {
            val px = (impactX + dir * spread - halfS).roundToInt().toFloat()
            if (drawOutline) {
                drawRect(
                    color = outlineColor,
                    topLeft = Offset(px - halfCell, py - halfCell),
                    size = outlineSize
                )
            }
            drawRect(
                color = dustColor,
                topLeft = Offset(px, py),
                size = dustSize
            )
        }
    }
}
