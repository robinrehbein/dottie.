package de.robinrehbein.punkt.ui.world

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import de.robinrehbein.punkt.game.BevelPaint
import de.robinrehbein.punkt.game.FogPaint
import de.robinrehbein.punkt.game.FogSpeck
import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.TimingGame
import de.robinrehbein.punkt.game.Twist
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin

/**
 * NEBEL (Twist GHOST, Plan 3.3): eine Pixel-Wolke direkt vor der Zone,
 * dazu die Wölkchen beim Ein- und Austritt des Punkts.
 *
 * Wo der Nebel liegt, sagt allein die Engine ([TimingGame.fogStart] bis
 * [TimingGame.fogEnd]); ob der Punkt verdeckt ist, ebenfalls
 * ([TimingGame.isDotVisible]). Die Wolke ist Bild: Sie liegt über dem
 * Vogel, deshalb gleitet er an ihrer Kontur hinein und wieder heraus,
 * statt auf einen Schlag zu verschwinden. Das ist der Schnitt am Telefon
 * (Plan 8.6 Punkt 14) — ohne eigenen Clip, die Wolke ist deckend.
 *
 * Beim Eintritt steht die erste Bausche mit ihrer Mitte auf dem
 * Nebelanfang und ist breiter als der Vogel: Er ist schon ganz in der
 * Wolke, bevor die Engine ihn ausblendet. Am Ende hört die Wolke auf der
 * Bahn mit dem Nebel auf, damit der PERFEKT-Kern frei bleibt; dort taucht
 * der Vogel vorn aus der Wolke auf und zieht den Rest heraus.
 *
 * Form und Raster sind getrennt: Die Bauschen messen in Vogelpixeln
 * ([fogUnit]), damit die Wolke den Vogel sicher schluckt. Gezeichnet wird
 * sie aber auf dem groben Raster der Kulisse ([fogGrid], zwei Zellen) mit
 * dunklem Umriss — so steht sie wie Himmelswolken und Galaxien in der
 * Pixelwelt statt wie ein weicher Fleck davor. Wie die Himmelswolken
 * trägt sie den Bevel-Look: helle Kante oben und links, dunkle unten und
 * rechts, eine Rasterzelle breit ([BevelPaint.fogTone]). Wölkchen und
 * Partikel sind kleiner als drei Zellen und bleiben flach.
 *
 * Jede Welt färbt ihren Nebel selbst ([FogPaint]): Wiese blau-weiß mit
 * Pollen, Wüste Sandsturm, Meer Gischt mit Schaumkrone, Berg Schnee-
 * gestöber mit Flocken, Stadt Smog, Weltraum Nebelschleier mit Sternen.
 *
 * Kein Zufall (Plan 8.1 Punkt 7): Die Form hängt nur an [fogSeed], also
 * an Treffern und Laufrichtung, die Partikel an [fogNoise]. Unter DRIFT
 * wandert die Zone, die Form bleibt. Die Uhr fürs Einrollen ist
 * [TimingGame.zoneAge].
 */

/** Dauer des Einrollens einer neuen Nebelbank in Sekunden. */
internal const val FOG_ROLL_IN_SECONDS = 0.18f

/** Lebensdauer der Wölkchen beim Ein- und Austritt in Sekunden. */
internal const val FOG_PUFF_SECONDS = 0.35f

/** Zahl der Wölkchen-Pixel je Ein- oder Austritt. */
internal const val FOG_PUFF_COUNT = 6

/** Kleinster und größter Bauschradius in Wolkenpixeln (Plan 8.5: 8-12 u). */
internal const val FOG_BALL_MIN = 9f
internal const val FOG_BALL_MAX = 12f

/** Größter Abstand zweier Bauschmitten auf der Bahn, in Wolkenpixeln. */
internal const val FOG_BALL_SPACING = 6f

/** So weit ragt die letzte Bausche über das Nebelende, in Wolkenpixeln. */
private const val FOG_END_OVERHANG = 0.5f

/** Zeigt diese Zone gerade eine Nebelbank? Nur in RUNNING und nur unter NEBEL. */
internal fun isFogShown(game: TimingGame): Boolean =
    game.phase == GamePhase.RUNNING && Twist.GHOST in game.activeTwists

/**
 * Der Seed der Wolkenform: aus Treffern und Laufrichtung, nicht aus
 * `zoneCenter` — der wandert unter DRIFT, und die Wolke flackerte.
 * Jeder Treffer setzt eine neue Zone und damit eine neue Form.
 */
internal fun fogSeed(game: TimingGame): Int = game.hits * 2 + if (game.direction > 0) 1 else 0

/** Eine Bausche: Lage auf der Bahn relativ zur Zone (Radiant) und Radius in Wolkenpixeln. */
internal data class FogBall(val rel: Float, val radius: Float)

/**
 * Wolkenpixel in Bildpunkten: ein Wolkenpixel = ein Vogelpixel
 * (`2r / GRID` mit `r = DOT_RADIUS_SHARE · Bildhöhe`). Das ist das Maß
 * der FORM — Bauschradien und Abstände hängen am Vogel, damit er immer
 * ganz in der Wolke steckt. Gezeichnet wird auf [fogGrid].
 */
internal fun fogUnit(height: Float): Float = 2f * height * DOT_RADIUS_SHARE / GRID

/**
 * Eine Szenenzelle in Bildpunkten, dieselbe wie `cell` in
 * [drawTimingWorld] (auf 1080×2340: 10 px). Daran hängen Umriss und
 * Partikel der Wolke.
 */
internal fun fogCell(height: Float): Float = floor(height / 220f).coerceAtLeast(2f)

/**
 * Das Abtastraster der Wolke: zwei Szenenzellen (auf 1080×2340: 20 px),
 * so grob wie Galaxien und Himmelswolken. Mit dem feineren Vogelraster
 * sah der Nebel wie ein Fremdkörper vor der Kulisse aus.
 */
internal fun fogGrid(height: Float): Float = 2f * fogCell(height)

/**
 * Die Bauschen entlang der Bahn von [from] bis [to] (relativ zur Zone,
 * wie [TimingGame.fogStart]/[TimingGame.fogEnd]). [unitAngle] ist ein
 * Wolkenpixel als Winkel auf der Bahn.
 *
 * Die erste Bausche sitzt auf dem Nebelanfang, die letzte endet kurz
 * hinter dem Nebelende; dazwischen höchstens [FOG_BALL_SPACING] Abstand,
 * damit der Vogel überall ganz in der Wolke steckt. Die Radien schwanken
 * nur mit dem Seed, in der Mitte ist die Wolke dicker.
 */
internal fun fogBalls(seed: Int, from: Float, to: Float, unitAngle: Float): List<FogBall> {
    val firstRadius = FOG_BALL_MIN + fogNoise(seed, 0) * 1.5f
    val lastRadius = FOG_BALL_MIN + fogNoise(seed, 1) * 1f
    val first = from
    val last = max(first, to - (lastRadius - FOG_END_OVERHANG) * unitAngle)
    val gaps = max(1, ceil((last - first) / (FOG_BALL_SPACING * unitAngle)).toInt())
    return List(gaps + 1) { i ->
        val rel = first + (last - first) * i / gaps
        val radius = when (i) {
            0 -> firstRadius
            gaps -> lastRadius
            else -> {
                val middle = min(i, gaps - i).toFloat() / gaps * 2f
                (FOG_BALL_MIN + middle * 1.8f + fogNoise(seed, i + 2) * 1.2f)
                    .coerceAtMost(FOG_BALL_MAX)
            }
        }
        FogBall(rel, radius)
    }
}

/** Fester Wert in [0, 1) aus Seed und Index — ohne Zufallsquelle. */
internal fun fogNoise(seed: Int, index: Int): Float {
    var x = seed * -0x61c88647 + index * -0x7a143595
    x = x xor (x ushr 15)
    x *= 0x2c1b3c6d
    x = x xor (x ushr 12)
    x *= 0x297a2d39
    x = x xor (x ushr 15)
    return (x ushr 8 and 0xFFFF) / 65536f
}

/**
 * Die Nebelbank auf der Bahn. [from] und [to] kommen aus der Engine,
 * der Aufruf lautet `drawFogBank(game, cx, cy, radius, game.fogStart(),
 * game.fogEnd(), scene.fog)`. Gezeichnet wird nur, wenn [isFogShown]
 * gilt — beim Tod verschwindet die Wolke.
 *
 * Reihenfolge: erst der Umriss aller Rasterzellen, dann die Flächen,
 * zuletzt die Partikel ([FogPaint.speck]) im Innern.
 */
internal fun DrawScope.drawFogBank(
    game: TimingGame,
    cx: Float,
    cy: Float,
    radius: Float,
    from: Float,
    to: Float,
    fog: FogPaint,
    fx: FxState? = null
) {
    if (!isFogShown(game) || !hasDrawableBounds(size.width, size.height) || !radius.isFinite() || radius <= 0f) return
    val u = fogUnit(size.height)
    val unitAngle = u / radius
    val seed = fogSeed(game)
    val firstRadius = FOG_BALL_MIN + fogNoise(seed, 0) * 1.5f
    val lastRadius = FOG_BALL_MIN + fogNoise(seed, 1) * 1f
    val first = from
    val lastRel = max(first, to - (lastRadius - FOG_END_OVERHANG) * unitAngle)
    val gaps = max(1, ceil((lastRel - first) / (FOG_BALL_SPACING * unitAngle)).toInt())
    val ballCount = gaps + 1
    val grow = (game.zoneAge / FOG_ROLL_IN_SECONDS).coerceIn(0f, 1f)

    // Kugeln im Bild (Mitte x, Mitte y, Quadrat des Radius in Bildpunkten).
    // Beim Einrollen wachsen sie nacheinander vom Nebelanfang her.
    val capacity = ballCount * 2
    val circleX: FloatArray
    val circleY: FloatArray
    val circleR2: FloatArray
    if (fx != null) {
        fx.ensureFogCircleBuffers(capacity)
        circleX = fx.fogCircleXBuffer()
        circleY = fx.fogCircleYBuffer()
        circleR2 = fx.fogCircleR2Buffer()
    } else {
        circleX = FloatArray(capacity)
        circleY = FloatArray(capacity)
        circleR2 = FloatArray(capacity)
    }
    var circleCount = 0
    var minX = Float.MAX_VALUE
    var minY = Float.MAX_VALUE
    var maxX = -Float.MAX_VALUE
    var maxY = -Float.MAX_VALUE
    val last = (ballCount - 1).coerceAtLeast(1)
    for (i in 0 until ballCount) {
        val ballRel = first + (lastRel - first) * i / gaps
        val ballRadius = when (i) {
            0 -> firstRadius
            gaps -> lastRadius
            else -> {
                val middle = min(i, gaps - i).toFloat() / gaps * 2f
                (FOG_BALL_MIN + middle * 1.8f + fogNoise(seed, i + 2) * 1.2f)
                    .coerceAtMost(FOG_BALL_MAX)
            }
        }
        val scale = (grow * 2f - i.toFloat() / last).coerceIn(0f, 1f)
        if (scale <= 0f) continue
        val a = game.zoneCenter + game.direction * ballRel
        val cosA = cos(a)
        val sinA = sin(a)
        val bx = cx + cosA * radius
        val by = cy + sinA * radius
        val br = ballRadius * u * scale
        circleX[circleCount] = bx
        circleY[circleCount] = by
        circleR2[circleCount] = br * br
        circleCount++
        minX = min(minX, bx - br)
        maxX = max(maxX, bx + br)
        minY = min(minY, by - br)
        maxY = max(maxY, by + br)
        // Kleine Bauschen obendrauf, abwechselnd außen und innen am Ring,
        // nicht an der letzten Kugel (dort liegt die Zone). Sie wabern
        // leicht; die tragenden Kugeln bleiben fest.
        if (i < ballCount - 1) {
            val outside = (i + seed) % 2 == 0
            val wob = sin(game.elapsed * 2f + i * 1.7f) * 0.6f
            val lift = (ballRadius * (if (outside) 0.8f else 0.7f) + wob) * if (outside) 1f else -1f
            val small = ballRadius * (if (outside) 0.5f else 0.42f) + fogNoise(seed, i + 40) * 1.5f
            val sx = bx + cosA * lift * u
            val sy = by + sinA * lift * u
            val sr = small * u * scale
            circleX[circleCount] = sx
            circleY[circleCount] = sy
            circleR2[circleCount] = sr * sr
            circleCount++
            minX = min(minX, sx - sr)
            maxX = max(maxX, sx + sr)
            minY = min(minY, sy - sr)
            maxY = max(maxY, sy + sr)
        }
    }
    if (circleCount == 0) return

    // Raster: zwei Szenenzellen je Rasterzelle, wie Galaxien und
    // Himmelswolken — die Wolke gehört zur Pixelwelt, nicht zum Vogel.
    // Verankert an der Mitte der Bank, damit das Muster mit der Wolke
    // wandert und nicht über sie kriecht.
    val cell = fogCell(size.height)
    val g = 2f * cell
    val midAngle = game.zoneCenter + game.direction * (from + to) / 2f
    val ax = cx + cos(midAngle) * radius
    val ay = cy + sin(midAngle) * radius
    val gx0 = floor((minX - ax) / g).toInt() - 1
    val gy0 = floor((minY - ay) / g).toInt() - 1
    val cols = floor((maxX - ax) / g).toInt() + 2 - gx0
    val rows = floor((maxY - ay) / g).toInt() + 2 - gy0
    val maskSize = cols * rows
    val on = fx?.obtainFogMask(maskSize) ?: BooleanArray(maskSize)
    for (row in 0 until rows) {
        val py = ay + (gy0 + row + 0.5f) * g
        val rowOffset = row * cols
        for (col in 0 until cols) {
            val px = ax + (gx0 + col + 0.5f) * g
            var k = 0
            while (k < circleCount) {
                val dx = px - circleX[k]
                val dy = py - circleY[k]
                if (dx * dx + dy * dy <= circleR2[k]) {
                    on[rowOffset + col] = true
                    break
                }
                k++
            }
        }
    }

    // Erst der Umriss: jede Rasterzelle um eine halbe Zelle größer in
    // OutlineColor, wie bei allen Pixelformen der Welt. Die Flächen
    // darüber lassen davon nur den Rand außen stehen.
    val o = round(cell * 0.5f)
    for (row in 0 until rows) {
        val top = fogEdge(ay, gy0, row, g) - o
        val bot = fogEdge(ay, gy0, row + 1, g) + o
        var col = 0
        while (col < cols) {
            if (!fogMaskOn(on, cols, rows, col, row)) { col++; continue }
            var end = col + 1
            while (end < cols && fogMaskOn(on, cols, rows, end, row)) end++
            val left = fogEdge(ax, gx0, col, g) - o
            drawRect(
                color = OutlineColor,
                topLeft = Offset(left, top),
                size = Size(fogEdge(ax, gx0, end, g) + o - left, bot - top)
            )
            col = end
        }
    }

    for (row in 0 until rows) {
        val top = fogEdge(ay, gy0, row, g)
        val bot = fogEdge(ay, gy0, row + 1, g)
        var col = 0
        var cachedCol = -1
        var cachedColor = Color.Transparent
        while (col < cols) {
            if (!fogMaskOn(on, cols, rows, col, row)) { col++; continue }
            val color = if (col == cachedCol) cachedColor else fogCellColor(on, cols, rows, gx0, gy0, fog, col, row)
            var end = col + 1
            while (end < cols && fogMaskOn(on, cols, rows, end, row)) {
                val next = fogCellColor(on, cols, rows, gx0, gy0, fog, end, row)
                if (next != color) {
                    cachedCol = end
                    cachedColor = next
                    break
                }
                end++
            }
            val left = fogEdge(ax, gx0, col, g)
            drawRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(fogEdge(ax, gx0, end, g) - left, bot - top)
            )
            col = end
        }
    }

    // Partikel der Welt (Pollen, Staub, Schnee …) nur tief in der Wolke,
    // nie am Rand — dort stünden sie wie Löcher in der Kontur. Welche
    // Zelle eines trägt, sagt fogNoise: dieselbe Wolke, dieselben Körner.
    val speck = Color(fog.speck)
    var placedCols: IntArray? = if (fx != null && fog.speckShape == FogSpeck.CROSS) fx.obtainFogPlacedCols(32) else null
    var placedRows: IntArray? = if (fx != null && fog.speckShape == FogSpeck.CROSS) fx.obtainFogPlacedRows(32) else null
    var placedCount = 0
    for (row in 1 until rows - 1) {
        for (col in 1 until cols - 1) {
            if (!fogMaskOn(on, cols, rows, col, row) || !fogMaskOn(on, cols, rows, col - 1, row) ||
                !fogMaskOn(on, cols, rows, col + 1, row) || !fogMaskOn(on, cols, rows, col, row - 1) ||
                !fogMaskOn(on, cols, rows, col, row + 1)
            ) continue
            if (fogNoise(seed + 99, (gx0 + col) * 131 + (gy0 + row)) > 0.1f) continue
            val mx = ax + (gx0 + col + 0.5f) * g
            val my = ay + (gy0 + row + 0.5f) * g
            when (fog.speckShape) {
                FogSpeck.DOT -> drawFogSpeck(speck, mx - cell / 2f, my - cell / 2f, cell, cell)
                FogSpeck.CROSS -> {
                    // Flocken brauchen Luft, sonst wachsen sie zu einem Gitter zusammen.
                    val pCols = placedCols ?: IntArray(32).also { placedCols = it }
                    val pRows = placedRows ?: IntArray(32).also { placedRows = it }
                    var tooClose = false
                    for (j in 0 until placedCount) {
                        if (max(abs(pCols[j] - col), abs(pRows[j] - row)) < 3) {
                            tooClose = true
                            break
                        }
                    }
                    if (tooClose) continue
                    val targetCols: IntArray
                    val targetRows: IntArray
                    if (placedCount == pCols.size) {
                        if (fx != null) {
                            fx.growFogPlacedBuffers(placedCount)
                            targetCols = fx.obtainFogPlacedCols(placedCount + 1).also { placedCols = it }
                            targetRows = fx.obtainFogPlacedRows(placedCount + 1).also { placedRows = it }
                        } else {
                            targetCols = pCols.copyOf(pCols.size * 2).also { placedCols = it }
                            targetRows = pRows.copyOf(pRows.size * 2).also { placedRows = it }
                        }
                    } else {
                        targetCols = pCols
                        targetRows = pRows
                    }
                    targetCols[placedCount] = col
                    targetRows[placedCount] = row
                    placedCount++
                    drawFogSpeck(speck, mx - cell * 1.5f, my - cell / 2f, cell * 3f, cell)
                    drawFogSpeck(speck, mx - cell / 2f, my - cell * 1.5f, cell, cell * 3f)
                }
            }
        }
    }
}

/** Prüft, ob die Rasterzelle ([col], [row]) innerhalb der Nebelmaske liegt. */
private fun fogMaskOn(on: BooleanArray, cols: Int, rows: Int, col: Int, row: Int): Boolean =
    col in 0 until cols && row in 0 until rows && on[row * cols + col]

/** Bevel-Farbe einer Nebelzelle (analog Himmelswolken, ohne Lambda-Allokation dank inline maskEdge). */
private fun fogCellColor(
    on: BooleanArray,
    cols: Int,
    rows: Int,
    gx0: Int,
    gy0: Int,
    fog: FogPaint,
    col: Int,
    row: Int
): Color {
    val edge = BevelPaint.maskEdge(col, row, cloud = true) { c, r -> fogMaskOn(on, cols, rows, c, r) }
    val nearTop = !fogMaskOn(on, cols, rows, col, row - 1) || !fogMaskOn(on, cols, rows, col, row - 2)
    val speckle = (gx0 + col + gy0 + row).mod(4) == 0
    return Color(BevelPaint.fogTone(fog, edge, nearTop, speckle))
}

/** Gerundete Kante einer Rasterzelle — verhindert geglättete Nähte zwischen Läufen. */
private fun fogEdge(anchor: Float, origin: Int, index: Int, grid: Float): Float =
    round(anchor + (origin + index) * grid)

/** Ein Partikel, Kanten auf ganzen Bildpunkten wie die Wolke darunter. */
private fun DrawScope.drawFogSpeck(color: Color, x: Float, y: Float, w: Float, h: Float) {
    val left = round(x)
    val top = round(y)
    drawRect(color = color, topLeft = Offset(left, top), size = Size(round(x + w) - left, round(y + h) - top))
}

/**
 * Hält die Wölkchen im Takt: Kippt [TimingGame.isInFog] unter NEBEL,
 * entsteht am Punkt ein Wölkchen — beim Eintritt und beim Austritt. Es
 * zeigt, WANN der Punkt verschwindet, nicht wo er dazwischen ist.
 * Außerhalb von RUNNING ist nichts zu sehen. Einmal je Frame aufrufen.
 */
fun trackFog(fx: FxState, game: TimingGame, dt: Float) {
    val safeDt = if (dt.isFinite() && dt > 0f) dt else 0f
    if (fx.fogInTime >= 0f) {
        fx.fogInTime += safeDt
        if (fx.fogInTime > FOG_PUFF_SECONDS) fx.fogInTime = -1f
    }
    if (fx.fogOutTime >= 0f) {
        fx.fogOutTime += safeDt
        if (fx.fogOutTime > FOG_PUFF_SECONDS) fx.fogOutTime = -1f
    }
    if (game.phase != GamePhase.RUNNING) {
        fx.fogWasIn = -1
        fx.fogInTime = -1f
        fx.fogOutTime = -1f
        return
    }
    val now = if (Twist.GHOST in game.activeTwists && game.isInFog) 1 else 0
    if (fx.fogWasIn >= 0 && now != fx.fogWasIn) {
        if (now == 1) {
            fx.fogInTime = 0f
            fx.fogInAngle = game.angle
        } else {
            fx.fogOutTime = 0f
            fx.fogOutAngle = game.angle
        }
    }
    fx.fogWasIn = now
}

/** Die Wölkchen beim Ein- und Austritt, nur in RUNNING. */
internal fun DrawScope.drawFogPuffs(game: TimingGame, fx: FxState, cx: Float, cy: Float, radius: Float, fog: FogPaint) {
    if (game.phase != GamePhase.RUNNING || !hasDrawableBounds(size.width, size.height) || !radius.isFinite() || radius <= 0f) return
    val u = fogUnit(size.height)
    val color = Color(fog.top)
    if (fx.fogInTime >= 0f) drawFogPuff(fx.fogInAngle, fx.fogInTime, cx, cy, radius, u, color)
    if (fx.fogOutTime >= 0f) drawFogPuff(fx.fogOutAngle, fx.fogOutTime, cx, cy, radius, u, color)
}

/**
 * Sechs Pixel in der hellsten Nebelfarbe der Welt ([FogPaint.top])
 * fliegen vom Punkt aus der Wolke nach außen und verblassen.
 */
private fun DrawScope.drawFogPuff(
    angle: Float,
    time: Float,
    cx: Float,
    cy: Float,
    radius: Float,
    u: Float,
    color: Color
) {
    val q = (time / FOG_PUFF_SECONDS).coerceIn(0f, 1f)
    val px = cx + cos(angle) * radius
    val py = cy + sin(angle) * radius
    val distance = (FOG_BALL_MIN + 1f + q * 6f) * u
    val side = u * 1.6f * (1f - q)
    if (side <= 0f) return
    val alpha = 1f - q
    val halfSide = side / 2f
    val outlinePad = u * 0.25f
    val outlineSize = Size(side + u * 0.5f, side + u * 0.5f)
    val puffSize = Size(side, side)
    for (k in 0 until FOG_PUFF_COUNT) {
        val x = px + FOG_PUFF_COS[k] * distance
        val y = py + FOG_PUFF_SIN[k] * distance
        drawRect(
            color = OutlineColor,
            topLeft = Offset(x - halfSide - outlinePad, y - halfSide - outlinePad),
            size = outlineSize,
            alpha = alpha
        )
        drawRect(
            color = color,
            topLeft = Offset(x - halfSide, y - halfSide),
            size = puffSize,
            alpha = alpha
        )
    }
}

internal val FOG_PUFF_COS = FloatArray(FOG_PUFF_COUNT) { k ->
    cos((k + 0.5f) / FOG_PUFF_COUNT * 2f * PI.toFloat())
}

internal val FOG_PUFF_SIN = FloatArray(FOG_PUFF_COUNT) { k ->
    sin((k + 0.5f) / FOG_PUFF_COUNT * 2f * PI.toFloat())
}

/**
 * Soll gerade der BLIND!-Pop stehen? Nur nach einem gewerteten
 * Blindtreffer ([TimingGame.lastHitBlind]), so lange wie PERFEKT.
 */
fun isBlindPopShown(game: TimingGame): Boolean =
    game.lastHitBlind && game.timeSinceHit < BLIND_POP_SECONDS && game.phase == GamePhase.RUNNING

/** Standzeit des BLIND!-Pops in Sekunden — dieselbe wie bei PERFEKT. */
internal const val BLIND_POP_SECONDS = 0.6f
