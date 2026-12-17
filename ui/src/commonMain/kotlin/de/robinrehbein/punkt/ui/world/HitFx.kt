package de.robinrehbein.punkt.ui.world

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import de.robinrehbein.punkt.game.GamePhase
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

private val BlindBurstLight = Color(0xFFE8F2FF)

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

/** Schreibt alle laufenden Treffer-Impulse um [dt] Sekunden fort. */
fun advanceHitBursts(fx: FxState, dt: Float) {
    if (!dt.isFinite() || dt <= 0f) return
    val iterator = fx.hitBursts.iterator()
    while (iterator.hasNext()) {
        val burst = iterator.next()
        burst.age += dt
        if (burst.age >= burst.duration()) iterator.remove()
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
    for (k in 0 until count) {
        val lag = (k + 1) * 0.085f + 0.03f * sin(t * 9f + k * 2.1f)
        val a = game.angle - game.direction * lag
        val radial = sin(t * 11f + k * 1.7f) * cell * (1.2f + k * 0.35f)
        val px = (cx + cos(a) * (radius + radial) - s / 2f).roundToInt().toFloat()
        val py = (cy + sin(a) * (radius + radial) - s / 2f).roundToInt().toFloat()
        val twinkle = 0.55f + 0.45f * sin(t * 14f + k * 2.4f)
        val alpha = (twinkle * (1f - k * 0.16f)).coerceIn(0.25f, 1f)
        val color = when (k % 3) {
            0 -> Color.White
            1 -> DotShine
            else -> DotBody
        }
        drawRect(color = OutlineColor.copy(alpha = alpha * 0.65f), topLeft = Offset(px - s * 0.5f, py - s * 0.5f), size = Size(s * 2f, s * 2f))
        drawRect(color = color.copy(alpha = alpha), topLeft = Offset(px, py), size = Size(s, s))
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
    val twoPi = 2f * PI.toFloat()
    val ringStroke = Stroke(width = max(1f, cell))
    for (i in fx.hitBursts.indices) {
        val burst = fx.hitBursts[i]
        val q = (burst.age / burst.duration()).coerceIn(0f, 1f)
        if (q >= 1f) continue
        val ease = 1f - (1f - q) * (1f - q)
        val hx = cx + cos(burst.angle) * radius
        val hy = cy + sin(burst.angle) * radius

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
                val count = 6
                val alpha = (1f - q).coerceIn(0f, 1f)
                val s = max(1f, (cell * (1.8f - q * 0.9f)).roundToInt().toFloat())
                for (k in 0 until count) {
                    val a = burst.angle + k.toFloat() / count * twoPi
                    val dist = cell * (2.5f + ease * 8.5f)
                    val px = (hx + cos(a) * dist - s / 2f).roundToInt().toFloat()
                    val py = (hy + sin(a) * dist - s / 2f).roundToInt().toFloat()
                    if (q < 0.55f) {
                        drawRect(
                            color = OutlineColor.copy(alpha = alpha * 0.8f),
                            topLeft = Offset(px - cell * 0.5f, py - cell * 0.5f),
                            size = Size(s + cell, s + cell)
                        )
                    }
                    val color = if (k % 2 == 0) GrassShineCore else GrassLight
                    drawRect(color = color.copy(alpha = alpha), topLeft = Offset(px, py), size = Size(s, s))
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
                val count = 8 + extra
                val alpha = (1f - q).coerceIn(0f, 1f)
                for (k in 0 until count) {
                    val odd = k % 2 == 1
                    val a = burst.angle + k.toFloat() / count * twoPi + if (odd) 0.14f else 0f
                    val reach = if (odd) 8.5f + extra * 0.7f else 12.5f + extra
                    val dist = cell * (2.5f + ease * reach)
                    val s = max(1f, (cell * ((if (odd) 1.8f else 2.3f) - q * 1.1f)).roundToInt().toFloat())
                    val px = (hx + cos(a) * dist - s / 2f).roundToInt().toFloat()
                    val py = (hy + sin(a) * dist - s / 2f).roundToInt().toFloat()
                    if (q < 0.6f) {
                        drawRect(
                            color = OutlineColor.copy(alpha = alpha * 0.85f),
                            topLeft = Offset(px - cell * 0.5f, py - cell * 0.5f),
                            size = Size(s + cell, s + cell)
                        )
                    }
                    val color = when (k % 3) {
                        0 -> Color.White
                        1 -> DotShine
                        else -> DotBody
                    }
                    drawRect(color = color.copy(alpha = alpha), topLeft = Offset(px, py), size = Size(s, s))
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
                val count = 8
                val alpha = (1f - q).coerceIn(0f, 1f)
                val s = max(1f, (cell * (2.0f - q * 1.0f)).roundToInt().toFloat())
                for (k in 0 until count) {
                    val a = burst.angle + k.toFloat() / count * twoPi
                    val dist = cell * (2.5f + ease * 10.0f)
                    val px = (hx + cos(a) * dist - s / 2f).roundToInt().toFloat()
                    val py = (hy + sin(a) * dist - s / 2f).roundToInt().toFloat()
                    if (q < 0.55f) {
                        drawRect(
                            color = OutlineColor.copy(alpha = alpha * 0.8f),
                            topLeft = Offset(px - cell * 0.5f, py - cell * 0.5f),
                            size = Size(s + cell, s + cell)
                        )
                    }
                    val color = if (k % 2 == 0) Color.White else BlindBurstLight
                    drawRect(color = color.copy(alpha = alpha), topLeft = Offset(px, py), size = Size(s, s))
                }
            }
        }
    }
}
