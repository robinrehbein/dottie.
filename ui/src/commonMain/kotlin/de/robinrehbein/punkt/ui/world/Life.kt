package de.robinrehbein.punkt.ui.world

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import de.robinrehbein.punkt.game.BevelPaint
import de.robinrehbein.punkt.game.Life
import de.robinrehbein.punkt.game.LifeKind
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// Was sich in den Welten bewegt (LifeKind in :core): Vögel, Boote, Autos,
// Schnee. Alles hier hängt an der Laufuhr und einem festen Hash, nichts an
// einer Zufallsquelle — dasselbe Bild zur selben Zeit.
//
// Die Lesbarkeitsregel: Nichts kreuzt das Ringband. Unterwegs ist es im
// Himmelsstreifen über dem Ring ([WorldFrame.skyBottom]), im Band unter
// dem Ring ([WorldFrame.bandTop]) oder auf dem Boden. Der Schnee fällt als
// einziger über das ganze Bild — hinter der Bahn, klein und langsam.
//
// Wie in Backdrop.kt gleitet alles stufenlos: Sprites liegen im
// Zellraster relativ zu ihrem Ursprung, der Ursprung auf ganzen Pixeln.

/**
 * Die Lage eines Bildes: Uhr, Zelle, Nacht und die freien Streifen um den
 * Ring. Einmal pro Bild angelegt, von allen Bewohnern gelesen.
 */
internal class WorldFrame(
    var time: Float = 0f,
    var cell: Float = 2f,
    var night: Float = 0f,
    var ringCx: Float = 0f,
    var ringCy: Float = 0f,
    var ringRadius: Float = 0f,
    /** Oberkante des freien Himmels — darüber steht die Punktzahl. */
    var skyTop: Float = 0f,
    /** Unterkante des freien Himmels über dem Ring. */
    var skyBottom: Float = 0f,
    /** Oberkante des freien Bands unter dem Ring. */
    var bandTop: Float = 0f,
    /** Bodenkante ([de.robinrehbein.punkt.game.ScenePaint.groundY]). */
    var groundY: Float = 0f,
    /** Himmelsfarbe dieser Stufe — Nachttönung für Dinge, die nicht verblassen. */
    var sky: Color = Color.Unspecified
)

/** Aktualisiert [frame] mit den freien Streifen um die Bahn ohne Allokation pro Frame. */
internal fun DrawScope.updateWorldFrame(
    frame: WorldFrame,
    time: Float,
    cell: Float,
    night: Float,
    cx: Float,
    cy: Float,
    radius: Float,
    groundY: Float,
    sky: Color
): WorldFrame {
    // Die Punktzahl steht 40 dp unter der Oberkante und ist gut 40 dp
    // hoch; der Ring trägt Blöcke von gut drei Zellen Kante, dazu Luft.
    var top = size.height * 0.12f
    var bottom = cy - radius - cell * 8f
    // Auf breiten Bildschirmen (Tablets) wird der Ring so groß, dass
    // zwischen Punktzahl und Ring kein Himmel bleibt. Dann ziehen Wolken
    // und Vögel über der Punktzahl, statt hinter ihr.
    if (bottom - top < cell * 14f) {
        top = cell * 2f
        bottom = size.height * 0.055f
    }
    frame.time = time
    frame.cell = cell
    frame.night = night
    frame.ringCx = cx
    frame.ringCy = cy
    frame.ringRadius = radius
    frame.skyTop = top
    frame.skyBottom = bottom
    frame.bandTop = cy + radius + cell * 8f
    frame.groundY = groundY
    frame.sky = sky
    return frame
}

/**
 * Wann ein Bewohner gezeichnet wird. Die Reihenfolge in drawTimingWorld:
 * HORIZONT gleich nach der fernen Ebene, HIMMEL nach den Wolken, VOR_BODEN
 * vor dem Boden (was dahinter abtaucht), BODEN nach dem Boden, LICHT nach
 * dem Nachtschleier — was leuchtet, soll nicht mit abgedunkelt werden.
 */
internal enum class LifeLayer { HORIZONT, HIMMEL, VOR_BODEN, BODEN, LICHT }

/** Zeichnet alle Bewohner der Welt, die in [layer] liegen. */
internal fun DrawScope.drawLife(life: List<Life>, layer: LifeLayer, f: WorldFrame) {
    if (!hasDrawableBounds(size.width, size.height)) return
    for (i in life.indices) {
        val l = life[i]
        val c = l.colors
        when (l.kind) {
            LifeKind.SCHWARM -> if (layer == LifeLayer.HIMMEL) drawFlock(c, f)
            LifeKind.GLUEHWUERMCHEN -> if (layer == LifeLayer.LICHT) drawFireflies(c, f)
            LifeKind.GEIER -> if (layer == LifeLayer.HIMMEL) drawVulture(c, f)
            LifeKind.STEPPENLAEUFER -> if (layer == LifeLayer.BODEN) drawTumbleweed(c, f)
            LifeKind.MOEWEN -> if (layer == LifeLayer.HIMMEL) drawGulls(c, f)
            LifeKind.SEGELBOOT -> if (layer == LifeLayer.HORIZONT) drawSailboat(c, f)
            LifeKind.DELFIN -> when (layer) {
                LifeLayer.VOR_BODEN -> drawDolphin(c, f)
                LifeLayer.BODEN -> drawDolphinSplash(c, f)
                else -> Unit
            }
            LifeKind.SCHNEEFALL -> if (layer == LifeLayer.LICHT) drawSnow(c, f)
            LifeKind.FLUGZEUG -> if (layer == LifeLayer.HIMMEL) drawPlane(c, f)
            LifeKind.AUTO -> when (layer) {
                LifeLayer.BODEN -> drawCars(c, f, lights = false)
                LifeLayer.LICHT -> drawCars(c, f, lights = true)
                else -> Unit
            }
            LifeKind.PLANET -> if (layer == LifeLayer.HIMMEL) drawPlanet(c, f)
            LifeKind.SATELLIT -> if (layer == LifeLayer.HIMMEL) drawSatellite(c, f)
            LifeKind.FUNKEN -> if (layer == LifeLayer.LICHT) drawEmbers(c, f)
            LifeKind.ASCHE -> if (layer == LifeLayer.HIMMEL) drawAsh(c, f)
            LifeKind.QUALLE -> if (layer == LifeLayer.HIMMEL) drawJellyfish(c, f)
            LifeKind.FISCHSCHWARM -> if (layer == LifeLayer.BODEN) drawFishSchool(c, f)
            LifeKind.BLUETEN -> if (layer == LifeLayer.LICHT) drawPetals(c, f)
            LifeKind.LATERNEN_SCHWEB -> if (layer == LifeLayer.LICHT) drawFloatingLanterns(c, f)
            LifeKind.POLARSTERN -> if (layer == LifeLayer.HIMMEL) drawPolarStars(c, f)
        }
    }
}

// ===== Sprites =====

/**
 * Zeichnet eine Pixel-Maske: eine Zelle [u] pro Zeichen, '1'…'9' wählen
 * die Farbe aus [colors] (Index Ziffer − 1), 'o' ist die Kontur, '.'
 * bleibt frei. Gleiche Nachbarn einer Zeile werden ein Rechteck.
 *
 * [flip] spiegelt waagrecht (Blickrichtung), [shear] versetzt jede Spalte
 * um shear · (Spalte − Mitte) Zellen senkrecht — so neigt sich ein
 * springender Delfin, ohne dass es drei Masken braucht. [tint] legt eine
 * Farbe mit [tintAlpha] darüber (Nachttönung), ohne die Farben zu mischen.
 */
private fun DrawScope.mask(
    x: Float,
    y: Float,
    u: Float,
    rows: Array<String>,
    colors: List<Long>,
    alpha: Float = 1f,
    flip: Boolean = false,
    shear: Float = 0f,
    tint: Color? = null,
    tintAlpha: Float = 0f,
    outline: Boolean = false
) {
    // Mit Kontur zwei Durchgänge: erst jede Zelle eine Zelle breiter in
    // Konturfarbe, dann die Flächen darüber — wie bei den Requisiten.
    if (outline) maskPass(x, y, u, rows, colors, alpha, flip, shear, null, 0f, grow = true)
    maskPass(x, y, u, rows, colors, alpha, flip, shear, tint, tintAlpha, grow = false)
}

private fun DrawScope.maskPass(
    x: Float,
    y: Float,
    u: Float,
    rows: Array<String>,
    colors: List<Long>,
    alpha: Float,
    flip: Boolean,
    shear: Float,
    tint: Color?,
    tintAlpha: Float,
    grow: Boolean
) {
    val width = rows[0].length
    val mid = (width - 1) / 2f
    val g = if (grow) u else 0f
    val cellHeight = u + g * 2f
    val singleSize = Size(cellHeight, cellHeight)
    val tintFinalAlpha = alpha * tintAlpha
    for (r in rows.indices) {
        val row = rows[r]
        val rowTop = y + r * u - g
        var k = 0
        while (k < row.length) {
            val ch = row[k]
            if (ch == '.' || ch == ' ') {
                k++
                continue
            }
            // Mit Scherung jede Spalte einzeln, sonst gleiche Nachbarn zusammen.
            var end = k + 1
            if (shear == 0f) while (end < row.length && row[end] == ch) end++
            val color = if (grow || ch == 'o') OutlineColor else Color(colors[ch - '1'])
            val col = if (flip) width - end else k
            // Die Scherung hängt an der Spalte der Maske, nicht an der
            // gezeichneten: Gespiegelt bleibt die Nase vorn oben.
            val dy = if (shear == 0f) 0f else (shear * (k - mid)).roundToInt() * u
            val left = x + col * u - g
            val top = rowTop + dy
            val span = end - k
            val rectSize = if (span == 1) singleSize else Size(span * u + g * 2f, cellHeight)
            val topLeft = Offset(left, top)
            drawRect(color, topLeft, rectSize, alpha = alpha)
            if (tint != null && tintAlpha > 0f) {
                drawRect(tint, topLeft, rectSize, alpha = tintFinalAlpha)
            }
            k = end
        }
    }
}

private fun px(v: Float): Float = v.roundToInt().toFloat()

/** Eine Höhe im freien Himmel: 0 = gleich unter der Punktzahl, 1 = knapp über dem Ring. */
private fun WorldFrame.skyY(t: Float): Float = skyTop + (skyBottom - skyTop) * t

/** Wie weit etwas am Tag Sichtbares nachts schon verblasst ist (1 = voll da). */
private fun dayAlpha(night: Float, speed: Float): Float = (1f - night * speed).coerceIn(0f, 1f)

// ===== WIESE =====

private val BIRD_UP = arrayOf(
    "1.....1",
    ".1...1.",
    "..111.."
)
private val BIRD_DOWN = arrayOf(
    "..111..",
    ".1...1.",
    "1.....1"
)

/** Keilformation, von vorn nach hinten versetzt (Zellen). */
private val FLOCK_DX = floatArrayOf(0f, 6f, 6f, 12f, 12f)
private val FLOCK_DY = floatArrayOf(0f, -3.5f, 3.5f, -7f, 7f)

/** Ein kleiner Schwarm im Keil, alle 17 Sekunden einmal von rechts nach links. */
private fun DrawScope.drawFlock(c: List<Long>, f: WorldFrame) {
    val a = dayAlpha(f.night, 1.6f)
    if (a <= 0f) return
    val w = size.width
    val cell = f.cell
    val period = 17f
    val cycle = floor(f.time / period).toInt()
    val local = f.time - cycle * period
    val lead = w + cell * 4f - local * w * 0.085f
    if (lead < -cell * 24f) return
    val y0 = f.skyY(0.3f + 0.4f * worldHash(cycle * 3 + 1))
    for (i in FLOCK_DX.indices) {
        val flap = ((f.time * 5f + i * 0.37f).toInt() % 2) == 0
        val bob = sin(f.time * 2.2f + i * 1.3f) * cell * 0.6f
        mask(
            px(lead + FLOCK_DX[i] * cell), px(y0 + FLOCK_DY[i] * cell + bob), cell,
            if (flap) BIRD_UP else BIRD_DOWN, c, alpha = a
        )
    }
}

internal const val FIREFLY_COUNT = 14
internal val FIREFLY_HX = FloatArray(FIREFLY_COUNT) { worldHash(it * 4 + 900) }
internal val FIREFLY_HY = FloatArray(FIREFLY_COUNT) { worldHash(it * 4 + 901) }
internal val FIREFLY_BLINK_SPEED = FloatArray(FIREFLY_COUNT) { 1.2f + worldHash(it * 4 + 902) * 1.6f }
internal val FIREFLY_BLINK_PHASE = FloatArray(FIREFLY_COUNT) { it * 2.7f }

/**
 * Glühwürmchen über dem Gras, ab der Dämmerung: Jedes schwebt auf seiner
 * eigenen kleinen Bahn und glimmt in seinem eigenen Takt.
 */
private fun DrawScope.drawFireflies(c: List<Long>, f: WorldFrame) {
    val a = ((f.night - 0.25f) / 0.5f).coerceIn(0f, 1f)
    if (a <= 0f) return
    val w = size.width
    val cell = f.cell
    val core = Color(c[0])
    val glow = Color(c[1])
    val top = maxOf(f.bandTop, f.groundY - size.height * 0.15f)
    val band = f.groundY - cell * 2f - top
    if (band <= 0f) return
    val glowSize = Size(cell * 3f, cell * 3f)
    val coreSize = Size(cell, cell)
    for (i in 0 until FIREFLY_COUNT) {
        val bx = FIREFLY_HX[i] * w
        val by = top + FIREFLY_HY[i] * band
        val x = bx + sin(f.time * 0.35f + i * 2.1f) * w * 0.05f
        val y = by + sin(f.time * 0.6f + i * 1.3f) * band * 0.18f
        val blink = sin(f.time * FIREFLY_BLINK_SPEED[i] + FIREFLY_BLINK_PHASE[i])
        if (blink <= 0f) continue
        val b = blink * blink * a
        val gx = px(x)
        val gy = px(y)
        drawRect(glow, Offset(gx - cell, gy - cell), glowSize, alpha = b * 0.3f)
        drawRect(core, Offset(gx, gy), coreSize, alpha = b)
    }
}

// ===== WÜSTE =====

private val VULTURE = arrayOf(
    "22...........22",
    ".222.......222.",
    "..32211111122..",
    "......111......"
)

/** Ein Geier, der oben links in einer flachen Ellipse kreist. */
private fun DrawScope.drawVulture(c: List<Long>, f: WorldFrame) {
    val a = dayAlpha(f.night, 1.5f)
    if (a <= 0f) return
    val w = size.width
    val cell = f.cell
    val theta = f.time * 0.3f
    val cx = w * 0.22f
    val cy = f.skyY(0.35f)
    val x = cx + cos(theta) * w * 0.11f - cell * 7.5f
    val y = cy + sin(theta) * cell * 4f
    // Kopf voran: Die Maske blickt nach links, nach rechts gespiegelt.
    val toRight = -sin(theta) > 0f
    mask(px(x), px(y), cell, VULTURE, c, alpha = a, flip = toRight)
}

private val TUMBLEWEED = arrayOf(
    "..21112..",
    ".2..1..2.",
    "2.113.1.2",
    "1.3..31.1",
    "113.1..31",
    "1.13..1.1",
    "2..31.3.2",
    ".2..1..2.",
    "..21112.."
)

/** Die Maske um eine Vierteldrehung gedreht, je Drehstufe einmal angelegt. */
private val TUMBLEWEED_TURNS: Array<Array<String>> = Array(4) { turn ->
    var m = TUMBLEWEED
    repeat(turn) {
        val n = m.size
        m = Array(n) { r -> CharArray(n) { k -> m[n - 1 - k][r] }.concatToString() }
    }
    m
}

/**
 * Ein Steppenläufer, der alle zwölf Sekunden von rechts nach links über
 * den Boden rollt und dabei hüpft. Er dreht sich in Vierteldrehungen wie
 * ein Sprite aus einem alten Spiel; darunter ein flacher Schatten, der
 * schmaler wird, je höher er springt.
 */
private fun DrawScope.drawTumbleweed(c: List<Long>, f: WorldFrame) {
    val w = size.width
    val cell = f.cell
    val period = 12f
    val cycle = floor(f.time / period).toInt()
    val local = f.time - cycle * period
    val speed = w * 0.2f
    val x = w + cell * 6f - local * speed
    if (x < -cell * 12f) return
    val hop = abs(sin(local * 1.8f * PI.toFloat())) * size.height * 0.012f * (0.6f + 0.4f * worldHash(cycle))
    val sw = cell * (7f - (hop / cell).coerceAtMost(4f))
    drawRect(OutlineColor, Offset(px(x + cell * 4.5f - sw / 2f), f.groundY - cell), Size(sw, cell), alpha = 0.22f)
    // Rollt nach links, dreht also gegen den Uhrzeigersinn.
    val turns = (local * speed / (cell * 4.5f) / (PI.toFloat() / 2f)).toInt()
    val m = TUMBLEWEED_TURNS[(4 - turns % 4) % 4]
    mask(px(x), px(f.groundY - cell * 10f - hop), cell, m, c)
}

// ===== MEER =====

private val GULL_GLIDE = arrayOf(
    "2.......2",
    ".11...11.",
    "...111..."
)
private val GULL_FLAP = arrayOf(
    "...111...",
    ".11...11.",
    "2.......2"
)

/** Möwen: drei, jede mit eigener Runde, mal von links, mal von rechts. */
private fun DrawScope.drawGulls(c: List<Long>, f: WorldFrame) {
    val a = dayAlpha(f.night, 1.4f)
    if (a <= 0f) return
    val w = size.width
    val cell = f.cell
    for (i in 0 until 3) {
        val period = 13f + i * 4f
        val t = f.time + i * 5.3f
        val cycle = floor(t / period).toInt()
        val local = t - cycle * period
        val lap = w + cell * 20f
        val travel = local * w * 0.07f
        if (travel > lap) continue
        val fromLeft = (cycle + i) % 2 == 0
        val x = if (fromLeft) travel - cell * 10f else w + cell * 10f - travel
        val y = f.skyY(0.15f + 0.6f * worldHash(cycle * 7 + i)) + sin(t * 0.9f + i) * cell * 3f
        // Meist gleiten, zwischendurch ein paar Flügelschläge.
        val flapping = (t % 3f) < 0.8f && ((t * 6f).toInt() % 2 == 0)
        mask(px(x), px(y), cell, if (flapping) GULL_FLAP else GULL_GLIDE, c, alpha = a)
    }
}

private val SAILBOAT = arrayOf(
    "....4....",
    "....41...",
    "....411..",
    "...2411..",
    "...24111.",
    "..224111.",
    "..2241111",
    "....4....",
    "333333333",
    ".444444.."
)

/** Horizontlinie des MEERs — dieselbe Rechnung wie in drawHorizon. */
private fun horizonY(groundY: Float, h: Float, cell: Float): Float =
    floor((groundY - h * 0.04f) / cell) * cell

/**
 * Ein Segelboot, das langsam am Horizont entlang nach rechts kreuzt und
 * in der Dünung schaukelt. Nachts brennt oben am Mast eine Laterne.
 */
private fun DrawScope.drawSailboat(c: List<Long>, f: WorldFrame) {
    val w = size.width
    val cell = f.cell
    val lap = w * 1.6f
    val x = (f.time * w * 0.02f + w * 0.55f) % lap - w * 0.3f
    val horizon = horizonY(f.groundY, size.height, cell)
    val y = horizon - cell * 8f + sin(f.time * 1.4f) * cell * 0.4f
    val bx = px(x)
    val by = px(y)
    mask(bx, by, cell, SAILBOAT, c, tint = f.sky, tintAlpha = f.night * 0.45f)
    if (f.night > 0.25f) {
        val a = ((f.night - 0.25f) / 0.5f).coerceIn(0f, 1f)
        val lamp = Color(c[4])
        drawRect(lamp, Offset(bx + cell * 4f, by - cell), Size(cell, cell), alpha = a)
        drawRect(lamp, Offset(bx + cell * 3f, by - cell * 2f), Size(cell * 3f, cell * 3f), alpha = a * 0.3f)
    }
}

private val DOLPHIN = arrayOf(
    "......3.....",
    ".....33.....",
    "3...311113..",
    "33311111111.",
    "3...2222223.",
)

private const val DOLPHIN_PERIOD = 8f
private const val DOLPHIN_JUMP = 1.5f

/**
 * Ein Delfin, der alle acht Sekunden aus dem Wasser springt: ein Bogen
 * über dem Boden, der Körper neigt sich mit der Bahn. Er wird VOR dem
 * Boden gezeichnet — beim Ein- und Auftauchen verdecken ihn die Wellen.
 */
private fun DrawScope.drawDolphin(c: List<Long>, f: WorldFrame) {
    val w = size.width
    val cell = f.cell
    val cycle = floor(f.time / DOLPHIN_PERIOD).toInt()
    val local = f.time - cycle * DOLPHIN_PERIOD
    if (local > DOLPHIN_JUMP) return
    val q = local / DOLPHIN_JUMP
    val x0 = w * (0.12f + 0.76f * worldHash(cycle * 5 + 2))
    val dir = if (worldHash(cycle * 5 + 3) > 0.5f) 1f else -1f
    val span = w * 0.2f
    val height = size.height * 0.055f
    val x = x0 + dir * span * (q - 0.5f) - cell * 6f
    val y = f.groundY + cell * 3f - 4f * q * (1f - q) * height
    // Steigung der Bahn: vorn hoch beim Auftauchen, vorn tief beim Eintauchen.
    val shear = -(1f - 2f * q) * 0.55f
    mask(px(x), px(y), cell, DOLPHIN, c, flip = dir < 0f, shear = shear, outline = true)
}

/** Gischt, wo der Delfin auftaucht und wieder eintaucht — vor den Wellen. */
private fun DrawScope.drawDolphinSplash(c: List<Long>, f: WorldFrame) {
    val w = size.width
    val cell = f.cell
    val cycle = floor(f.time / DOLPHIN_PERIOD).toInt()
    val local = f.time - cycle * DOLPHIN_PERIOD
    if (local > DOLPHIN_JUMP + 0.4f) return
    val x0 = w * (0.12f + 0.76f * worldHash(cycle * 5 + 2))
    val dir = if (worldHash(cycle * 5 + 3) > 0.5f) 1f else -1f
    val span = w * 0.2f
    val foam = Color(c[3])
    val cellSize = Size(cell, cell)
    for (end in 0..1) {
        val t0 = if (end == 0) 0.05f else DOLPHIN_JUMP * 0.95f
        val age = local - t0
        if (age < 0f || age > 0.45f) continue
        val sx = x0 + dir * span * (if (end == 0) -0.42f else 0.42f)
        val fade = 1f - age / 0.45f
        for (k in 0 until 5) {
            val ox = (k - 2) * cell * 1.5f * (1f + age * 2f)
            val oy = -age * cell * 14f * (1f - abs(k - 2) * 0.25f) + age * age * cell * 30f
            drawRect(foam, Offset(px(sx + ox), px(f.groundY - cell * 2f + oy)), cellSize, alpha = fade)
        }
    }
}

// ===== BERG =====

internal const val SNOW_COUNT = 70
internal val SNOW_V_MULT = FloatArray(SNOW_COUNT) { 0.8f + 0.4f * worldHash(it * 3 + 700) }
internal val SNOW_Y0 = FloatArray(SNOW_COUNT) { worldHash(it * 3 + 701) }
internal val SNOW_SWAY_SPEED = FloatArray(SNOW_COUNT) { 0.5f + worldHash(it + 55) * 0.6f }
internal val SNOW_SWAY_PHASE = FloatArray(SNOW_COUNT) { it * 1.9f }
internal val SNOW_X0 = FloatArray(SNOW_COUNT) { worldHash(it * 3 + 702) }

/**
 * Leiser Schneefall über das ganze Bild, hinter der Bahn, in zwei Tiefen:
 * viele kleine, blasse Flocken, die langsam fallen, und wenige große, die
 * schneller fallen und weiter pendeln. Alle treiben mit dem Wind nach
 * links; am Boden verschwinden sie. Innerhalb des Rings sind sie
 * halb so deutlich — dort wird getippt.
 */
private fun DrawScope.drawSnow(c: List<Long>, f: WorldFrame) {
    val w = size.width
    val h = size.height
    val cell = f.cell
    val fall = f.groundY + cell * 4f
    val inner = f.ringRadius + cell * 6f
    val innerSq = inner * inner
    val snowNear = Color(c[0])
    val snowFar = Color(c[1])
    val nearSpeedBase = h * 0.05f
    val farSpeedBase = h * 0.022f
    val windNear = f.time * h * 0.01f
    val windFar = f.time * h * 0.005f
    val nearSize = Size(cell * 2f, cell * 2f)
    val farSize = Size(cell, cell)
    val swingNear = cell * 4f
    val swingFar = cell * 2f
    val ringCx = f.ringCx
    val ringCy = f.ringCy
    for (i in 0 until SNOW_COUNT) {
        val near = i % 3 == 0
        val v = (if (near) nearSpeedBase else farSpeedBase) * SNOW_V_MULT[i]
        val y = (SNOW_Y0[i] * fall + f.time * v) % fall - cell * 3f
        val swing = if (near) swingNear else swingFar
        val sway = sin(f.time * SNOW_SWAY_SPEED[i] + SNOW_SWAY_PHASE[i]) * swing
        val wind = if (near) windNear else windFar
        val x = ((SNOW_X0[i] * w + sway - wind) % w + w) % w
        val dx = x - ringCx
        val dy = y - ringCy
        val damp = if (dx * dx + dy * dy < innerSq) 0.5f else 1f
        if (near) {
            drawRect(snowNear, Offset(px(x), px(y)), nearSize, alpha = 0.9f * damp)
        } else {
            drawRect(snowFar, Offset(px(x), px(y)), farSize, alpha = 0.6f * damp)
        }
    }
}

// ===== STADT =====

private val PLANE = arrayOf(
    "............2...",
    "...........112..",
    ".511111111111112",
    "1131313131311112",
    ".2222333322222..",
    "......22........"
)

/**
 * Ein Flugzeug, alle 24 Sekunden über den Himmel, abwechselnd nach links
 * und nach rechts. Am Tag zieht es einen zweistufigen Kondensstreifen,
 * nachts blinken rote/türkis-grüne Positionslichter und der Blitzer.
 */
private fun DrawScope.drawPlane(c: List<Long>, f: WorldFrame) {
    val w = size.width
    val cell = f.cell
    val period = 24f
    val cycle = floor(f.time / period).toInt()
    val local = f.time - cycle * period
    val travel = local * w * 0.075f
    val lap = w + cell * 60f
    if (travel > lap) return
    val toLeft = cycle % 2 == 0
    val x = if (toLeft) w + cell * 2f - travel else travel - cell * 18f
    val y = f.skyY(0.1f + 0.6f * worldHash(cycle * 11 + 5))
    val bx = px(x)
    val by = px(y)
    // Zweistufiger Kondensstreifen hinter dem Heck, am Tag.
    val trail = dayAlpha(f.night, 1.4f)
    if (trail > 0f) {
        val trailColor = Color(c[0])
        val len = cell * 6f
        val trailSize = Size(len, cell)
        val trailY = by + cell * 2f
        val softTrailY = by + cell * 3f
        for (k in 0 until 8) {
            val tx = if (toLeft) bx + cell * 16f + k * len else bx - (k + 1) * len
            val fade = trail * (1f - k / 8f)
            drawRect(trailColor, Offset(tx, trailY), trailSize, alpha = fade * 0.6f)
            if (k >= 1) {
                drawRect(trailColor, Offset(tx, softTrailY), trailSize, alpha = fade * 0.25f)
            }
        }
    }
    val planePalette = listOf(c[0], c[1], c[2], c[3], 0xFF9ADAF0L)
    mask(bx, by, cell, PLANE, planePalette, flip = !toLeft, tint = f.sky, tintAlpha = f.night * 0.5f)
    if (f.night > 0.25f) {
        val blink = (f.time * 1.5f) % 1f < 0.15f
        val wingX = if (toLeft) bx + cell * 6f else bx + cell * 9f
        val oppWingX = if (toLeft) bx + cell * 9f else bx + cell * 6f
        drawRect(Color(c[3]), Offset(wingX, by + cell * 5f), Size(cell, cell))
        drawRect(Color(c[4]), Offset(oppWingX, by + cell * 4f), Size(cell, cell), alpha = 0.9f)
        if (blink) {
            val tailX = if (toLeft) bx + cell * 12f else bx + cell * 3f
            drawRect(Color.White, Offset(tailX, by - cell), Size(cell, cell))
            drawRect(Color.White, Offset(tailX - cell, by - cell * 2f), Size(cell * 3f, cell * 3f), alpha = 0.3f)
        }
    }
}

// Lokale 9-Farben-Fahrzeugpalette:
// '1' Lack, '2' Lackschatten, '3' Lack-Highlight, '4' Fensterglas,
// '5' Glasglanz, '6' Reifen, '7' Scheinwerfer, '8' Rücklicht,
// '9' Chrom-Felgen & Stoßstangen, 'o' Kontur (Türfuge/Karo).
private val CAR_COUPE = arrayOf(
    ".......333333.....",
    "......15441441....",
    ".3333311111111133.",
    "711111111o11111118",
    "922222222o22222229",
    "..26662222226662..",
    "...696......696..."
)

private val CAR_VAN = arrayOf(
    "..333333333333333..",
    ".15441444144411111.",
    ".14441444144411111.",
    "3111111o11111111111",
    "7111111o11111111118",
    "9222222o22222222229",
    "..266622222226662..",
    "...696.......696..."
)

private val CAR_TAXI = arrayOf(
    "........777.......",
    "......3333333.....",
    ".....154414441....",
    ".3333111111111133.",
    "711111o5o5o5o51118",
    "922222222222222229",
    "..26662222226662..",
    "...696......696..."
)

private fun carPalette(paint: Long, shade: Long, base: List<Long>): List<Long> = listOf(
    paint,                                   // '1' Lack
    shade,                                   // '2' Lackschatten
    BevelPaint.mix(paint, 0xFFFFFFFFL, 0.36f), // '3' Lack-Highlight
    base[4],                                 // '4' Fensterglas
    0xFFF2FAFFL,                             // '5' weißer Glasglanz / Karo
    base[5],                                 // '6' Reifen
    base[6],                                 // '7' Scheinwerfer
    base[7],                                 // '8' Rücklicht
    0xFFD4DAE4L                              // '9' Chrom-Felgen & Stoßstangen
)

/**
 * Drei 16-Bit-Stadt-Fahrzeuge auf zwei Fahrspuren: oben fahren rotes
 * Sport-Coupé und blauer Stadt-Van nach links, unten zieht ein gelbes
 * Retro-Taxi als Gegenverkehr nach rechts vorbei.
 *
 * [lights] zeichnet nur die Lichter (nach dem Nachtschleier): bündige
 * Scheinwerferkegel, leuchtende Rücklichter mit Asphalt-Widerschein und
 * das beleuchtete Taxi-Dachschild.
 */
private fun DrawScope.drawCars(c: List<Long>, f: WorldFrame, lights: Boolean) {
    if (lights && f.night <= 0.25f) return
    val w = size.width
    val cell = f.cell
    val a = ((f.night - 0.25f) / 0.5f).coerceIn(0f, 1f)

    // Obere Fahrspur (nach links ←): Rad-Basislinie bei groundY + 14.5c.
    val topSpeed = w * 0.19f
    val topLap = w * 3f
    for (i in 0 until 2) {
        val sprite = if (i == 0) CAR_COUPE else CAR_VAN
        val cols = sprite[0].length
        val rows = sprite.size
        val x = w + cell * 4f - ((f.time * topSpeed + i * w * 1.5f) % topLap)
        if (x < -cell * 40f || x > w + cell * 4f) continue
        val bx = px(x)
        val by = px(f.groundY + cell * (14.5f - rows))
        val headlightRow = if (i == 0) 3 else 4
        if (!lights) {
            drawCarShadow(bx, by, cols, rows, cell)
            val palette = if (i == 0) carPalette(c[0], c[1], c) else carPalette(c[2], c[3], c)
            mask(bx, by, cell, sprite, palette, outline = true)
        } else {
            drawCarLights(bx, by, cols, headlightRow, cell, Color(c[6]), Color(c[7]), a, flip = false)
        }
    }

    // Untere Fahrspur (Gegenverkehr nach rechts →): gelbes Retro-Taxi.
    val taxiSpeed = w * 0.155f
    val taxiLap = w * 3.1f
    val taxiCols = CAR_TAXI[0].length
    val taxiRows = CAR_TAXI.size
    val taxiX = ((f.time * taxiSpeed + w * 0.55f) % taxiLap) - cell * 22f
    if (taxiX >= -cell * 40f && taxiX <= w + cell * 4f) {
        val bx = px(taxiX)
        val by = px(f.groundY + cell * 18.0f)
        if (!lights) {
            drawCarShadow(bx, by, taxiCols, taxiRows, cell)
            val taxiPalette = carPalette(0xFFF2C238L, 0xFFC49220L, c)
            mask(bx, by, cell, CAR_TAXI, taxiPalette, flip = true, outline = true)
        } else {
            drawCarLights(bx, by, taxiCols, headlightRow = 4, cell, Color(c[6]), Color(c[7]), a, flip = true)
            // Leuchtendes TAXI-Dachschild (gespiegelt bei col 7..9) mit hellem Kern.
            val signX = bx + cell * 7f
            drawRect(Color(0xFFFFE88AL), Offset(signX - cell, by - cell * 0.8f), Size(cell * 5f, cell * 2.5f), alpha = a * 0.28f)
            drawRect(Color(0xFFFFF2A0L), Offset(signX, by), Size(cell * 3f, cell), alpha = a)
            drawRect(Color(0xFFFFFCE0L), Offset(signX + cell * 0.5f, by), Size(cell * 2f, cell * 0.8f), alpha = a * 0.9f)
        }
    }
}

private fun DrawScope.drawCarShadow(bx: Float, by: Float, cols: Int, rows: Int, cell: Float) {
    drawRect(
        OutlineColor,
        Offset(bx + cell, by + (rows - 0.6f) * cell),
        Size((cols - 2) * cell, cell * 1.2f),
        alpha = 0.36f
    )
}

private fun DrawScope.drawCarLights(
    bx: Float,
    by: Float,
    cols: Int,
    headlightRow: Int,
    cell: Float,
    head: Color,
    tail: Color,
    a: Float,
    flip: Boolean
) {
    val headLensX = if (flip) bx + (cols - 1) * cell else bx
    val tailLensX = if (flip) bx else bx + (cols - 1) * cell
    val lampY = by + headlightRow * cell
    val core = Color(0xFFFFFCE0L)

    // 6 fein gestufte Scheinwerferkegel-Segmente bündig an der Frontlinse.
    val stepW = cell * 2.8f
    for (k in 0 until 6) {
        val h = cell * (1.2f + k * 0.68f)
        val segX = if (flip) bx + cols * cell + k * stepW else bx - (k + 1) * stepW
        val segY = lampY + cell * 0.5f - h * 0.5f
        val segAlpha = a * (0.28f - k * 0.048f).coerceAtLeast(0.04f)
        drawRect(head, Offset(segX, segY), Size(stepW, h), alpha = segAlpha)
        if (k < 3) {
            val coreH = h * 0.48f
            drawRect(core, Offset(segX, lampY + cell * 0.5f - coreH * 0.5f), Size(stepW, coreH), alpha = segAlpha * 0.65f)
        }
    }
    // Helle Frontlinse + weiß-goldener Kern.
    drawRect(head, Offset(headLensX - cell * 0.1f, lampY - cell * 0.1f), Size(cell * 1.2f, cell * 1.2f), alpha = a)
    drawRect(core, Offset(headLensX, lampY), Size(cell, cell), alpha = a * 0.92f)

    // Leuchtendes Rücklicht + weicher Halo + dezenter roter Asphalt-Widerschein.
    drawRect(tail, Offset(tailLensX - cell, lampY - cell), Size(cell * 3f, cell * 3f), alpha = a * 0.32f)
    drawRect(tail, Offset(tailLensX - cell * 0.1f, lampY - cell * 0.1f), Size(cell * 1.2f, cell * 1.2f), alpha = a)
    val glowX = if (flip) bx - cell * 3.5f else bx + cols * cell
    drawRect(tail, Offset(glowX, lampY + cell * 0.6f), Size(cell * 3.5f, cell * 1.1f), alpha = a * 0.14f)
}

// ===== WELTRAUM =====

/**
 * Ein Ringplanet oben rechts: Scheibe mit Bändern und Schattenseite, der
 * Ring als flache Ellipse — hinten verdeckt vom Planeten, vorn davor. Ein
 * kleiner Mond umrundet ihn.
 */
internal val PLANET_RING_Y = IntArray(25) { idx ->
    val dx = idx - 12
    val t = dx / 12f
    (3 * sqrt((1f - t * t).coerceAtLeast(0f))).roundToInt()
}

private fun DrawScope.drawPlanet(c: List<Long>, f: WorldFrame) {
    val w = size.width
    val cell = f.cell
    val cx = snapTo(w * 0.8f, cell)
    val cy = snapTo(f.skyY(0.45f), cell)
    val r = 6
    val rx = 12
    val ry = 3
    val theta = f.time * 0.45f
    val sinTheta = sin(theta)
    val moonX = px(cx + cos(theta) * cell * (rx + 2))
    val moonY = px(cy + sinTheta * cell * (ry + 3))
    val moon = Color(c[5])
    if (sinTheta < 0f) drawRect(moon, Offset(moonX, moonY), Size(cell * 2f, cell * 2f))

    val ringColor = Color(c[3])
    val ringShadeColor = Color(c[4])
    ringArc(cx, cy, rx, ry, cell, ringColor, ringShadeColor, front = false)
    val body = Color(c[0])
    val shade = Color(c[1])
    val band = Color(c[2])
    val discHalves = PIXEL_DISC_HALVES[r]
    for (dy in -r..r) {
        val half = discHalves[dy + r]
        val left = cx - half * cell
        val full = (half * 2 + 1) * cell
        val lit = snapTo(full * 0.68f, cell)
        val y = cy + dy * cell - cell / 2f
        drawRect(if (dy == -2 || dy == 1 || dy == 2) band else body, Offset(left, y), Size(lit, cell))
        drawRect(shade, Offset(left + lit, y), Size(full - lit, cell))
    }
    ringArc(cx, cy, rx, ry, cell, ringColor, ringShadeColor, front = true)
    if (sinTheta >= 0f) drawRect(moon, Offset(moonX, moonY), Size(cell * 2f, cell * 2f))
}

/** Eine Hälfte des Planetenrings: hinten die obere, vorn die untere. */
private fun DrawScope.ringArc(
    cx: Float,
    cy: Float,
    rx: Int,
    ry: Int,
    cell: Float,
    ring: Color,
    ringShade: Color,
    front: Boolean
) {
    val presetY = if (rx == 12 && ry == 3) PLANET_RING_Y else null
    val cellSize = Size(cell, cell)
    val halfCell = cell / 2f
    for (dx in -rx..rx) {
        val yy = presetY?.get(dx + rx) ?: run {
            val t = dx / rx.toFloat()
            (ry * sqrt((1f - t * t).coerceAtLeast(0f))).roundToInt()
        }
        val x = cx + dx * cell - halfCell
        if (front) {
            drawRect(ring, Offset(x, cy + yy * cell - halfCell), cellSize)
            drawRect(ringShade, Offset(x, cy + yy * cell + halfCell), cellSize)
        } else {
            drawRect(ring, Offset(x, cy - yy * cell - halfCell), cellSize)
        }
    }
}

private fun snapTo(v: Float, cell: Float): Float = floor(v / cell) * cell

private val SATELLITE = arrayOf(
    "......111......",
    "23232.111.23232",
    "323231111132323",
    "23232.111.23232"
)

/** Ein Satellit, der alle 34 Sekunden langsam unter dem Ring vorbeizieht. */
private fun DrawScope.drawSatellite(c: List<Long>, f: WorldFrame) {
    val w = size.width
    val cell = f.cell
    val period = 34f
    val cycle = floor(f.time / period).toInt()
    val local = f.time - cycle * period
    val x = local * w * 0.045f - cell * 16f
    if (x > w + cell) return
    val y = f.bandTop + (f.groundY - f.bandTop) * (0.2f + 0.45f * worldHash(cycle * 13 + 7))
    val bx = px(x)
    val by = px(y)
    mask(bx, by, cell, SATELLITE, c)
    if ((f.time * 1.2f) % 1f < 0.25f) {
        drawRect(Color(c[3]), Offset(bx + cell * 7f, by - cell), Size(cell, cell))
    }
}

// ===== VULKAN, TIEFSEE, KIRSCHBLUETE, POLARLICHT =====

private fun DrawScope.drawEmbers(c: List<Long>, f: WorldFrame) {
    val w = size.width
    val cell = f.cell
    val span = (f.groundY - f.bandTop).coerceAtLeast(cell * 4f)
    for (i in 0 until 20) {
        val life = ((f.time * (0.26f + worldHash(i * 5 + 3) * 0.28f) + worldHash(i * 5 + 1)) % 1f)
        val x = worldHash(i * 5 + 2) * w + sin(f.time * 1.8f + i * 1.1f) * cell * 5f
        val y = f.groundY - life * span
        val a = (1f - life * 0.85f) * 0.95f
        val halo = Color(c[1])
        val core = Color(c[0])
        val px0 = px(x)
        val py0 = px(y)
        drawRect(halo, Offset(px0 - cell * 0.4f, py0 - cell * 0.4f), Size(cell * 2.2f, cell * 2.2f), alpha = a * 0.55f)
        drawRect(core, Offset(px0, py0), Size(cell * 1.4f, cell * 1.4f), alpha = a)
    }
}

private fun DrawScope.drawAsh(c: List<Long>, f: WorldFrame) {
    val w = size.width
    val cell = f.cell
    val band = (f.skyBottom - f.skyTop).coerceAtLeast(cell * 4f)
    for (i in 0 until 16) {
        val fall = ((f.time * 0.14f + worldHash(i * 7 + 2)) % 1f)
        val x = ((worldHash(i * 7 + 1) * w - f.time * cell * 3f) % w + w) % w
        val y = f.skyTop + fall * band
        if (i % 3 == 0) {
            val ember = if (i % 6 == 0) Color(0xFFFFD847) else Color(0xFFFF8838)
            drawRect(ember, Offset(px(x), px(y)), Size(cell * 1.2f, cell * 1.2f), alpha = 0.78f)
        } else {
            drawRect(Color(c[i % 2]), Offset(px(x), px(y)), Size(cell, cell), alpha = 0.65f)
        }
    }
}

private fun DrawScope.drawJellyfish(c: List<Long>, f: WorldFrame) {
    val w = size.width
    val cell = f.cell
    val rim = Color(c[1])
    val bell = Color(c[0])
    val tent = Color(c[2])
    for (i in 0 until 2) {
        val baseX = ((w * (0.20f + i * 0.56f) + f.time * cell * 2f) % (w + cell * 18f)) - cell * 9f
        val pulse = sin(f.time * 2.2f + i * 2.1f)
        val bob = pulse * cell * 3f
        val baseY = f.skyY(0.32f + i * 0.24f) + bob
        // Durchscheinende 3-stufige Schirmglocke
        drawRect(bell, Offset(px(baseX + cell * 2f), px(baseY - cell * 2f)), Size(cell * 4f, cell * 1.5f), alpha = 0.80f)
        drawRect(bell, Offset(px(baseX + cell), px(baseY - cell)), Size(cell * 6f, cell * 2f), alpha = 0.86f)
        drawRect(bell, Offset(px(baseX), px(baseY + cell)), Size(cell * 8f, cell * 2f), alpha = 0.88f)
        drawRect(rim, Offset(px(baseX + cell * 2f), px(baseY - cell)), Size(cell * 3f, cell), alpha = 0.95f)
        drawRect(Color.White, Offset(px(baseX + cell * 2.2f), px(baseY - cell)), Size(cell * 1.4f, cell), alpha = 0.72f)
        drawRect(rim, Offset(px(baseX), px(baseY + cell * 2.4f)), Size(cell * 8f, cell * 0.8f), alpha = 0.82f)
        // Vier wogende Tentakel
        for (t in 0 until 4) {
            val tx0 = baseX + cell * (0.8f + t * 1.9f)
            for (s in 0 until 3) {
                val wave = sin(f.time * 3.4f + t * 0.9f + s * 0.85f + i) * cell * (0.6f + s * 0.3f)
                val ty = baseY + cell * (3.2f + s * 1.8f)
                drawRect(if (s == 2) rim else tent, Offset(px(tx0 + wave), px(ty)), Size(cell, cell * 1.9f), alpha = 0.78f - s * 0.16f)
            }
        }
    }
}

private fun DrawScope.drawFishSchool(c: List<Long>, f: WorldFrame) {
    val w = size.width
    val cell = f.cell
    val y0 = f.groundY + cell * 5.5f
    val x0 = w + cell * 10f - ((f.time * w * 0.085f) % (w + cell * 44f))
    val body = Color(c[0])
    val hi = Color(c[1])
    val eye = Color(c[2])
    val dx = floatArrayOf(0f, 7f, 13f, 20f, 26f)
    val dy = floatArrayOf(0f, 3.2f, -1.2f, 2.5f, 0.4f)
    for (i in dx.indices) {
        val fx = px(x0 + dx[i] * cell)
        val fy = px(y0 + dy[i] * cell + sin(f.time * 2.8f + i * 1.1f) * cell * 0.9f)
        // Fischkörper (nach links schwimmend) + Rückenflosse + gegabelte Schwanzflosse + Auge
        drawRect(body, Offset(fx + cell, fy), Size(cell * 4f, cell * 2.2f))
        drawRect(body, Offset(fx, fy + cell * 0.5f), Size(cell, cell * 1.2f))
        drawRect(hi, Offset(fx + cell * 2f, fy - cell * 0.8f), Size(cell * 1.8f, cell))
        drawRect(hi, Offset(fx + cell * 1.5f, fy + cell * 0.4f), Size(cell * 2.4f, cell * 0.7f))
        // Gegabelte Schwanzflosse rechts
        drawRect(hi, Offset(fx + cell * 5f, fy - cell * 0.4f), Size(cell * 1.4f, cell * 1.2f))
        drawRect(hi, Offset(fx + cell * 5f, fy + cell * 1.4f), Size(cell * 1.4f, cell * 1.2f))
        // Auge
        drawRect(eye, Offset(fx + cell * 1.1f, fy + cell * 0.6f), Size(cell * 0.9f, cell * 0.9f))
    }
}

private fun DrawScope.drawPetals(c: List<Long>, f: WorldFrame) {
    val w = size.width
    val h = size.height
    val cell = f.cell
    val innerSq = (f.ringRadius + cell * 6f) * (f.ringRadius + cell * 6f)
    for (i in 0 until 32) {
        val y = ((worldHash(i * 3 + 91) * f.groundY + f.time * h * (0.042f + (i % 3) * 0.009f)) % f.groundY)
        val x = ((worldHash(i * 3 + 92) * w + sin(f.time * 1.7f + i * 0.85f) * cell * 10f - f.time * h * 0.028f) % w + w) % w
        val dx = x - f.ringCx
        val dy = y - f.ringCy
        val damp = if (dx * dx + dy * dy < innerSq) 0.65f else 0.96f
        val px0 = px(x)
        val py0 = px(y)
        val col = Color(c[i % c.size])
        // Kontrastreiche, schwebende Kirschblüten mit Rosé-Schatten & hellem Glanz
        drawRect(Color(0xFFD84A7E), Offset(px0, py0 + cell * 0.8f), Size(cell * 2.2f, cell * 0.9f), alpha = damp * 0.85f)
        drawRect(col, Offset(px0, py0), Size(cell * 2.2f, cell * 1.3f), alpha = damp)
        drawRect(Color(0xFFFFF4F8), Offset(px0, py0), Size(cell, cell * 0.7f), alpha = damp)
        if (i % 2 == 0) {
            drawRect(col, Offset(px0 + cell * 1.2f, py0 + cell), Size(cell * 1.1f, cell * 1.1f), alpha = damp * 0.95f)
        }
    }
}

private fun DrawScope.drawFloatingLanterns(c: List<Long>, f: WorldFrame) {
    if (f.night < 0.25f) return
    val a = ((f.night - 0.25f) / 0.5f).coerceIn(0f, 1f)
    val w = size.width
    val cell = f.cell
    for (i in 0 until 4) {
        val x = worldHash(i * 9 + 15) * w * 0.85f + w * 0.075f
        val lift = ((f.time * 0.07f + i * 0.25f) % 1f)
        val y = f.skyBottom - lift * (f.skyBottom - f.skyTop).coerceAtLeast(cell * 8f)
        drawRect(Color(c[1]), Offset(px(x - cell), px(y - cell)), Size(cell * 4f, cell * 5f), alpha = a * 0.25f)
        drawRect(Color(c[0]), Offset(px(x), px(y)), Size(cell * 2f, cell * 3f), alpha = a * 0.9f)
    }
}

private fun DrawScope.drawPolarStars(c: List<Long>, f: WorldFrame) {
    val w = size.width
    val cell = f.cell
    for (i in 0 until 18) {
        val x = worldHash(i * 4 + 211) * w
        val y = f.skyY(worldHash(i * 4 + 212))
        val a = (0.35f + 0.65f * (0.5f + 0.5f * sin(f.time * 2.1f + i * 1.3f))).coerceIn(0f, 1f)
        val color = Color(c[i % c.size])
        drawRect(color, Offset(px(x), px(y)), Size(cell * 2f, cell * 2f), alpha = a)
        if (i % 4 == 0) {
            drawRect(color, Offset(px(x - cell), px(y)), Size(cell * 4f, cell), alpha = a * 0.7f)
            drawRect(color, Offset(px(x), px(y - cell)), Size(cell, cell * 4f), alpha = a * 0.7f)
        }
    }
}
