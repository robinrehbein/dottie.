package de.robinrehbein.punkt.ui.world

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import de.robinrehbein.punkt.game.BevelPaint
import de.robinrehbein.punkt.game.DeathCause
import de.robinrehbein.punkt.game.TimingGame
import de.robinrehbein.punkt.game.TrapPaint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Die Falle (Twist FAKE) als Kette von Minesweeper-Minen, dazu das rote
 * Lauflicht und die Explosion beim Hineintippen (Plan 3.4).
 *
 * Sprite, Farben und Takt stehen in [TrapPaint] in `:core`; hier wird nur
 * gezeichnet. Nichts in dieser Datei zieht eine Zufallszahl (Plan 8.1
 * Punkt 7): Die Uhr des Lauflichts ist [TimingGame.zoneAge], die Richtung
 * kommt aus [TrapPaint.direction].
 */

/** Dauer der Explosion in Sekunden. */
internal const val TRAP_BOOM_SECONDS = 0.45f

/**
 * Sekunden vom Tod bis zur Explosion: das Ende des Todes-Freeze, also
 * genau dann, wenn auch der Vogel platzt (drawBirdBurst). Vorher klingt
 * der weiße Blitz ab, der Vogel steht im Rahmen.
 */
internal const val TRAP_BOOM_DELAY = TimingGame.DEATH_FREEZE_SECONDS

/** Zahl der Funken der Explosion. */
internal const val TRAP_BOOM_SPARKS = 20

/**
 * Pixelmaß einer Mine: ein Sprite-Pixel ist 0,6 Bahnzellen breit, ganzzahlig
 * gerundet und mindestens 1 px, damit die Kanten scharf bleiben. Der Rand
 * steht 0,6 Sprite-Pixel über.
 */
internal fun minePixel(cell: Float): Int = (cell * 0.6f).roundToInt().coerceAtLeast(1)

/** Breite des hellen Rands in Bildpunkten bei Sprite-Pixeln der Kante [px]. */
internal fun mineRim(px: Int): Int = (px * 0.6f).roundToInt().coerceAtLeast(1)

/**
 * Passen zwei Minen mit Sprite-Pixeln [px] im Abstand [distance] (Bildpunkte,
 * beliebige Richtung) nebeneinander, ohne dass sich ihre Kugeln berühren?
 *
 * Zwischen zwei Kugeln bleibt mindestens eine Randbreite plus ein Bildpunkt
 * für das Runden auf ganze Pixel; die Ränder selbst dürfen sich teilen.
 * Das Sprite ist ein 5×5-Kern mit vier Zacken: Schräg (45°) begrenzt der
 * Kern (`√2 · (5 px + rim)`), längs der Achsen die Zacken (`7 px + rim`).
 */
internal fun minesFit(px: Int, distance: Float): Boolean = distance >= mineMineDistance(px)

/** Der kleinste Abstand zweier Minen, den [minesFit] zulässt, in Bildpunkten. */
internal fun mineMineDistance(px: Int): Float {
    val rim = mineRim(px)
    val diagonal = SQRT2 * (5 * px + rim)
    val axis = (TrapPaint.MINE_SIZE * px + rim).toFloat()
    return max(diagonal, axis) + 1f
}

private const val SQRT2 = 1.4142135f

/**
 * Wie weit (Bildpunkte, beliebige Richtung) die Mitte einer Mine mit
 * Sprite-Pixeln [px] von der Mitte eines Sandblocks der halben Kante
 * [blockHalf] mindestens entfernt sein muss, damit die Kugel der Mine den
 * Block nicht berührt.
 *
 * Die Mine ist ein 5×5-Kern mit je einem Zacken oben, unten, links und
 * rechts. Mit dem Block zusammen ergibt das drei Rechtecke um die
 * Minenmitte (Kern, senkrechter und waagrechter Zacken), die die
 * Blockmitte nicht treffen darf — in welcher Richtung auch immer der
 * Block liegt. Ein Bildpunkt Luft für das Runden auf ganze Pixel.
 *
 * Der helle Rand der Mine zählt hier bewusst nicht mit: Er darf auf dem
 * dunklen Umriss des Sandblocks liegen (Umriss eine halbe Zelle, siehe
 * `trackUnit`; Rand höchstens 0,36 Zellen breit), nur die Kugel nie. Mit Rand schrumpften die Minen
 * auf einem 1080×2340-Telefon auf 28 px und wirkten kleiner als der Sand.
 */
internal fun mineBlockDistance(px: Int, blockHalf: Float): Float {
    val core = 2.5f * px + blockHalf + 1f
    val thin = 0.5f * px + blockHalf + 1f
    val long = 3.5f * px + blockHalf + 1f
    return max(SQRT2 * core, sqrt(thin * thin + long * long))
}

/** Winkel des Bahn-Blocks [k] von [segments] — dieselbe Rechnung wie in `drawTrack`. */
internal fun trackSlotAngle(k: Int, segments: Int): Float =
    k.toFloat() / segments * (2f * PI.toFloat())

/**
 * Die Kette der Minen einer Falle, gemessen in Bahn-Blöcken: Block `k`
 * liegt bei `k` (Winkel `k · 2π / segments`).
 *
 * [at]: die Lage der Minen, aufsteigend nach Winkel. [before] und [after]:
 * die Blöcke direkt vor und hinter der Kette, auf denen wieder Sand liegt
 * (oder die Zone), oder null, wenn die Falle keinen Block belegt.
 */
internal class TrapChain(val at: FloatArray, val before: Int?, val after: Int?)

/**
 * Die Bahn-Blöcke, die eine Falle der halben Breite [half] um [center]
 * belegt — genau die, die `drawTrack` frei lässt
 * (`|wrapToPi(Winkel − center)| ≤ half`). Als fortlaufender Bereich,
 * gezählt vom Block, der [center] am nächsten liegt; die Grenzen dürfen
 * unter 0 und über [segments] hinaus reichen. Null, wenn kein Block darin
 * liegt.
 */
private fun isSlotInside(k: Int, center: Float, half: Float, segments: Int): Boolean =
    abs(TimingGame.wrapToPi(trackSlotAngle(k.mod(segments), segments) - center)) <= half

internal fun trapSlotRun(center: Float, half: Float, segments: Int): IntRange? {
    val slot = 2f * PI.toFloat() / segments
    val mid = (center / slot).roundToInt()
    if (!isSlotInside(mid, center, half, segments)) return null
    var first = mid
    var last = mid
    while (last - first + 1 < segments && isSlotInside(first - 1, center, half, segments)) first--
    while (last - first + 1 < segments && isSlotInside(last + 1, center, half, segments)) last++
    return first..last
}

/**
 * Berechnet dieselben Minen-Slots wie [trapChain] direkt in [out], ohne
 * `IntRange`, `TrapChain` oder `FloatArray` pro Frame zu allozieren.
 */
internal fun fillTrapChainSlots(
    center: Float,
    half: Float,
    count: Int,
    segments: Int,
    endGap: Float,
    minPitch: Float,
    out: FloatArray
) {
    val slot = 2f * PI.toFloat() / segments
    val mid = (center / slot).roundToInt()
    if (!isSlotInside(mid, center, half, segments)) {
        for (i in 0 until count) {
            out[i] = (center - half + (i + 0.5f) * 2f * half / count) / slot
        }
        return
    }
    var first = mid
    var last = mid
    while (last - first + 1 < segments && isSlotInside(first - 1, center, half, segments)) first--
    while (last - first + 1 < segments && isSlotInside(last + 1, center, half, segments)) last++
    if (count == 1) {
        out[0] = (first + last) / 2f
        return
    }
    val c = center / slot
    val h = half / slot
    val k = last - first + 1
    var lo: Float
    var hi: Float
    if (k >= count) {
        val gap = max(1f, (k + 1f) / (count + 1f))
        lo = first - 1 + gap
        hi = last + 1 - gap
    } else {
        val gap = min(1f, max(endGap, (k + 1f) / (count + 1f)))
        lo = max(c - h, first - 1 + gap)
        hi = min(c + h, last + 1 - gap)
    }
    val need = minPitch * (count - 1)
    if (hi - lo < need) {
        val m = (lo + hi) / 2f
        lo = m - need / 2f
        hi = m + need / 2f
        if (lo < c - h) {
            hi += c - h - lo
            lo = c - h
        }
        if (hi > c + h) {
            lo -= hi - (c + h)
            hi = c + h
        }
        lo = max(lo, c - h)
    }
    val step = (hi - lo) / (count - 1)
    for (i in 0 until count) {
        out[i] = lo + i * step
    }
}

/**
 * Wo die [count] Minen einer Falle (Mitte [center], halbe Breite [half])
 * liegen: im Takt der Bahn-Blöcke, wie die grünen Zonenblöcke.
 *
 * Die Falle belegt die Blöcke `first..last` ([trapSlotRun]); dort bleibt
 * die Bahn frei, davor und dahinter liegt wieder Sand.
 * - Passen die Minen hinein (`k = last − first + 1 ≥ count`), liegen sie
 *   im Blockabstand auf den Blöcken, die Lücke zum Sand ist genau ein
 *   Blockabstand. Ist ein Block übrig (`k = count + 1`), rücken Minen und
 *   Lücken gleichmäßig um `(k + 1) / (count + 1)` auseinander.
 * - Unter PULS wird die Falle schmaler als die Kette (`k < count`): Die
 *   Minen rücken zusammen, die Lücke zum Sand bleibt höchstens ein
 *   Blockabstand und mindestens [endGap] (in Blöcken; so weit, dass eine
 *   Mine den Sandblock nicht berührt, siehe [trapEndGap]).
 *
 * Keine Mine liegt außerhalb der Falle. Nur wenn selbst die kleinsten
 * Minen so nicht nebeneinander passen (winzige Bahn unter PULS), spreizt
 * sich die Kette auf [minPitch] Blöcke Abstand, so weit die Falle reicht;
 * dann darf sie den Sand daneben berühren, und `drawTrack` lässt diesen
 * Block frei ([mineTouchesBlock]). Ist die Falle schmaler als ein halber
 * Block (kein Block liegt darin), verteilen sich die Minen gleichmäßig
 * über die Breite.
 */
internal fun trapChain(
    center: Float,
    half: Float,
    count: Int,
    segments: Int,
    endGap: Float,
    minPitch: Float = 0f
): TrapChain {
    val slot = 2f * PI.toFloat() / segments
    val run = trapSlotRun(center, half, segments)
        ?: return TrapChain(
            FloatArray(count) { i -> (center - half + (i + 0.5f) * 2f * half / count) / slot },
            null,
            null
        )
    val first = run.first
    val last = run.last
    if (count == 1) return TrapChain(floatArrayOf((first + last) / 2f), first - 1, last + 1)
    // Mitte und Breite der Falle in derselben Zählung wie first (siehe trapSlotRun).
    val c = center / slot
    val h = half / slot
    val k = last - first + 1
    var lo: Float
    var hi: Float
    if (k >= count) {
        val gap = max(1f, (k + 1f) / (count + 1f))
        lo = first - 1 + gap
        hi = last + 1 - gap
    } else {
        val gap = min(1f, max(endGap, (k + 1f) / (count + 1f)))
        lo = max(c - h, first - 1 + gap)
        hi = min(c + h, last + 1 - gap)
    }
    val need = minPitch * (count - 1)
    if (hi - lo < need) {
        // Notfall: Minen vor Sand. Um die Mitte der Kette spreizen,
        // höchstens bis an die Ränder der Falle.
        val mid = (lo + hi) / 2f
        lo = mid - need / 2f
        hi = mid + need / 2f
        if (lo < c - h) {
            hi += c - h - lo
            lo = c - h
        }
        if (hi > c + h) {
            lo -= hi - (c + h)
            hi = c + h
        }
        lo = max(lo, c - h)
    }
    val step = (hi - lo) / (count - 1)
    return TrapChain(FloatArray(count) { i -> lo + i * step }, first - 1, last + 1)
}

/**
 * Berührt die Kugel einer Mine mit Sprite-Pixeln [px] einen Sandblock der
 * halben Kante [blockHalf], dessen Mitte um ([dx], [dy]) Bildpunkte neben
 * der Minenmitte liegt? Dieselben drei Rechtecke wie in
 * [mineBlockDistance], hier für die tatsächliche Lage statt für jede
 * Richtung; der Rand zählt auch hier nicht.
 */
internal fun mineTouchesBlock(dx: Float, dy: Float, px: Int, blockHalf: Float): Boolean {
    val core = 2.5f * px + blockHalf + 1f
    val thin = 0.5f * px + blockHalf + 1f
    val long = 3.5f * px + blockHalf + 1f
    val x = abs(dx)
    val y = abs(dy)
    return (x < core && y < core) || (x < thin && y < long) || (x < long && y < thin)
}

/** Sehne auf der Bahn mit Radius [radius] → Winkel in Bahn-Blöcken. */
private fun chordToSlots(chord: Float, radius: Float, segments: Int): Float =
    2f * asin((chord / (2f * radius)).coerceIn(0f, 1f)) / (2f * PI.toFloat() / segments)

/**
 * Die kleinste Lücke zwischen Mine und Sandblock, in Bahn-Blöcken: so
 * weit, dass eine Mine mit Sprite-Pixeln [px] den Sandblock (Kante
 * `3 · cell`) auf der Bahn mit Radius [radius] nicht berührt
 * ([mineBlockDistance], dazu ein halber Bildpunkt gegen Rundung).
 */
internal fun trapEndGap(px: Int, radius: Float, cell: Float, segments: Int): Float =
    chordToSlots(mineBlockDistance(px, cell * 3f / 2f) + 0.5f, radius, segments)

/**
 * Kleinster Abstand zwischen einer roten Mine ([px] + 1) und einer
 * schwarzen ([px]), bei dem sich ihre Kugeln nicht berühren: schräg die
 * beiden Kerne, längs der Achsen die Zacken, dazu ein Bildpunkt Luft.
 */
internal fun redBlackDistance(px: Int): Float {
    val sum = (px + 1) + px
    return max(SQRT2 * 2.5f * sum, 3.5f * sum) + 1f
}

/** Was `drawTrack` von der Falle zeichnet: die Minen und ihr Pixelmaß. */
internal class TrapLayout(val mines: List<TrapMine>, val px: Int, val redPx: Int = px)

/**
 * Die Minen der Falle so, wie `drawTrack` sie auf die Bahn mit Radius
 * [radius] und Zellgröße [cell] legt: Pixelmaß aus [trapMinePixel], rote
 * Minen immer eine Stufe größer, Lage aus [trapMines] mit der Lücke
 * [trapEndGap] dieses Pixelmaßes. Passen selbst Minen mit einem Bildpunkt
 * nicht (winzige Bahn, siehe [trapChain]), halten sie wenigstens
 * untereinander Abstand.
 */
internal fun trapLayout(
    game: TimingGame,
    segments: Int,
    zoneHalf: Float,
    radius: Float,
    cell: Float
): TrapLayout {
    ensureTrapMineFit(segments, radius, cell)
    return TrapLayout(
        trapMines(game, segments, zoneHalf, cachedFitEndGap, cachedFitMinPitch),
        cachedFitPx,
        cachedFitPx + 1
    )
}

/**
 * Sprite-Pixelmaß der Minen (Plan 3.4: Mine in Blockgröße) auf einer Bahn
 * mit Radius [radius] und Zellgröße [cell] — fest für den Bildschirm, nicht
 * je Falle. Das größte (höchstens [minePixel]), bei dem jede Falle des
 * Laufs passt: jede Zonenbreite von der Grundbreite bis zur schmalsten und
 * jede Lage der Falle zwischen zwei Blöcken. Dabei berühren sich weder
 * zwei Kugeln ([minesFit]) noch Kugel und Sandblock ([mineBlockDistance]),
 * und die rote Mine eine Stufe größer hält Abstand zu schwarzen Nachbarn
 * ([redBlackDistance]) und zur Sandfläche. Mindestens 1.
 *
 * Früher wurde die Größe je Falle so groß wie möglich gerechnet; dann
 * wechselte sie von Runde zu Runde, und unter PULS schrumpfte sie auf
 * wenige Pixel. Die Falle atmet heute nicht mehr ([TimingGame.fakeZoneHalf]).
 */
internal fun trapMinePixel(segments: Int, radius: Float, cell: Float): Int {
    ensureTrapMineFit(segments, radius, cell)
    return cachedFitPx
}

/** Berechnet [trapMinePixel] samt Randabständen und legt sie in primitiven Feldern ab. */
private fun ensureTrapMineFit(segments: Int, radius: Float, cell: Float) {
    if (segments == cachedFitSegments && radius == cachedFitRadius && cell == cachedFitCell) return
    val slot = 2f * PI.toFloat() / segments
    fun chord(slots: Float): Float = 2f * radius * sin(abs(slots) * slot / 2f)
    val faceHalf = sandBlock(0f, 0f, cell).inner / 2f
    val halves = generateSequence(TimingGame.BASE_ZONE_HALF) { it - TimingGame.ZONE_SHRINK_PER_HIT }
        .takeWhile { it >= TimingGame.MIN_ZONE_HALF - 1e-4f }
        .toList()
    fun fits(px: Int): Boolean {
        val endGap = trapEndGap(px, radius, cell, segments)
        val blockDistance = mineBlockDistance(px, cell * 3f / 2f)
        val redSand = mineBlockDistance(px + 1, faceHalf)
        return halves.all { half ->
            val count = TrapPaint.count(half, slot)
            (0 until FIXED_PX_OFFSETS).all { o ->
                val center = (FIXED_PX_SLOT + o.toFloat() / FIXED_PX_OFFSETS) * slot
                val chain = trapChain(center, half, count, segments, endGap)
                val at = chain.at
                val pitchOk = (1 until at.size).all {
                    val d = chord(at[it] - at[it - 1])
                    minesFit(px, d) && d >= redBlackDistance(px)
                }
                val sandOk = chain.before == null || chain.after == null ||
                    (min(chord(at.first() - chain.before), chord(chain.after - at.last())) >=
                        max(blockDistance, redSand))
                pitchOk && sandOk
            }
        }
    }
    var px = minePixel(cell)
    while (px > 1 && !fits(px)) px--
    val fitsEverywhere = px > 1 || fits(1)
    cachedFitSegments = segments
    cachedFitRadius = radius
    cachedFitCell = cell
    cachedFitPx = px
    cachedFitEndGap = trapEndGap(px, radius, cell, segments)
    cachedFitMinPitch = if (fitsEverywhere) 0f else chordToSlots(mineMineDistance(px) + 0.25f, radius, segments)
}

/** Letztes Ergebnis von [ensureTrapMineFit]: Die Bahn ändert sich nur mit der Bildgröße. */
private var cachedFitSegments = -1
private var cachedFitRadius = Float.NaN
private var cachedFitCell = Float.NaN
private var cachedFitPx = 1
private var cachedFitEndGap = 0f
private var cachedFitMinPitch = 0f

/** Lagen der Falle zwischen zwei Blöcken, die [trapMinePixel] prüft. */
private const val FIXED_PX_OFFSETS = 12

/** Ein beliebiger Block als Bezug für die Lagen in [trapMinePixel]. */
private const val FIXED_PX_SLOT = 15

/**
 * Eine Mine, mittig auf ([cx], [cy]), mit Sprite-Pixeln der Kantenlänge
 * [px]. [red]: Das Lauflicht steht gerade auf ihr, die Kugel ist rot.
 *
 * Erst der helle Rand um jeden gesetzten Pixel (für dunkle Himmel), dann
 * Kugel und Glanz darüber. Alle Koordinaten auf ganze Pixel gerundet.
 */
internal fun DrawScope.drawMine(cx: Float, cy: Float, px: Int, red: Boolean) {
    drawMineRim(cx, cy, px)
    drawMineBody(cx, cy, px, red)
}

/** Linke obere Ecke des Sprites, auf ganze Pixel gerundet. */
private fun mineOrigin(c: Float, u: Float): Float =
    (c - u * TrapPaint.MINE_SIZE / 2f).roundToInt().toFloat()

/**
 * Nur der helle Rand einer Mine. Liegen Minen dicht (PULS drückt die
 * Kette zusammen), zeichnet `drawTrack` erst alle Ränder, dann alle
 * Kugeln, damit kein Rand über eine Nachbarkugel fällt.
 */
internal fun DrawScope.drawMineRim(cx: Float, cy: Float, px: Int) {
    val u = px.toFloat()
    val size = TrapPaint.MINE_SIZE
    val ox = mineOrigin(cx, u)
    val oy = mineOrigin(cy, u)
    val rim = mineRim(px).toFloat()
    val rimColor = Color(TrapPaint.RIM)
    val rimSize = Size(u + 2f * rim, u + 2f * rim)
    for (r in 0 until size) {
        val row = TrapPaint.MINE[r]
        for (k in 0 until size) {
            if (row[k] == '.') continue
            drawRect(
                color = rimColor,
                topLeft = Offset(ox + k * u - rim, oy + r * u - rim),
                size = rimSize
            )
        }
    }
}

/**
 * Kugel und Glanz einer Mine, ohne Rand (siehe [drawMineRim]). Die Kugel
 * hat eine Kante wie alles im Bevel-Look: an der Lichtseite heller, an der
 * Schattenseite dunkler ([BevelPaint.mineEdge], vorberechnet aus [BevelPaint.mineCell]). Die Form bleibt exakt
 * [TrapPaint.MINE]; nur die Randpixel wechseln die Farbe.
 */
internal fun DrawScope.drawMineBody(cx: Float, cy: Float, px: Int, red: Boolean) {
    val u = px.toFloat()
    val size = TrapPaint.MINE_SIZE
    val ox = mineOrigin(cx, u)
    val oy = mineOrigin(cy, u)
    val gloss = Color(TrapPaint.GLOSS)
    val cellSize = Size(u, u)
    for (r in 0 until size) {
        val row = TrapPaint.MINE[r]
        for (k in 0 until size) {
            val ch = row[k]
            if (ch == '.') continue
            drawRect(
                color = if (ch == 'W') gloss else Color(BevelPaint.mineEdge(r, k, red)),
                topLeft = Offset(ox + k * u, oy + r * u),
                size = cellSize
            )
        }
    }
}

/**
 * Eine Mine der Falle: Winkel auf der Bahn, ihr Platz [index] in der
 * Lauflicht-Maske und ob sie gerade rot ist.
 */
internal class TrapMine(val angle: Float, val index: Int, val red: Boolean)

/**
 * Die Minen der aktuellen Falle samt Lauflicht (Plan 3.4, 8.5, 8.7).
 *
 * Die Zahl ist `n = TrapPaint.count(zoneHalfWidth, cell)` mit der
 * Grundbreite [TimingGame.zoneHalfWidth] und [cell] = Winkel eines
 * Bahn-Blocks ([segments] Blöcke im Kreis). Sie hängt also nicht an der
 * Lage der Falle zum Segment-Raster und bleibt unter PULS stehen. Wo die
 * n Minen liegen, sagt [trapChain] mit der Breite
 * [TimingGame.fakeZoneHalf]: im Takt der Bahn-Blöcke, ein Blockabstand
 * Luft zum Sand. Unter PULS atmet die Kette, die Zahl nicht. [endGap] ist
 * die kleinste Lücke zum Sand in Blöcken, wenn PULS die Kette
 * zusammendrückt, [minPitch] der Notfall-Abstand der Minen (beides setzt
 * [trapLayout] passend zum Pixelmaß der Minen).
 *
 * Mine `i` (in Laufrichtung des Lichts, [TrapPaint.direction]) bekommt
 * genau den Maskeneintrag `i` aus [TrapPaint.redMask]; die Uhr ist
 * [TimingGame.zoneAge]. Nur wenn die Falle die Zone ([zoneHalf]) berührt,
 * entfallen die Minen darin (Grün bleibt Grün), ihre Einträge ebenso.
 * Nichts hier zieht eine Zufallszahl.
 */
internal fun trapMines(
    game: TimingGame,
    segments: Int,
    zoneHalf: Float,
    endGap: Float = 1f,
    minPitch: Float = 0f
): List<TrapMine> {
    if (!game.hasFakeZone) return emptyList()
    val cell = 2f * PI.toFloat() / segments
    val count = TrapPaint.count(game.zoneHalfWidth, cell)
    val mask = TrapPaint.redMask(
        count,
        floor(game.zoneAge / TrapPaint.LIGHT_STEP_SECONDS).toInt()
    )
    val direction = TrapPaint.direction(game.fakeZoneCenter)
    val at = trapChain(game.fakeZoneCenter, game.fakeZoneHalf(), count, segments, endGap, minPitch).at
    val mines = ArrayList<TrapMine>(count)
    for (i in 0 until count) {
        val slot = if (direction > 0) at[i] else at[count - 1 - i]
        val angle = TimingGame.wrapTwoPi(slot * cell)
        if (abs(TimingGame.wrapToPi(angle - game.zoneCenter)) <= zoneHalf) continue
        mines.add(TrapMine(angle, i, mask[i]))
    }
    return mines
}

/**
 * Befüllt die wiederverwendbaren Minenpuffer in [fx] ohne Listen- oder
 * [TrapMine]-Allokation pro Frame und liefert die Anzahl sichtbarer Minen.
 */
internal fun fillTrapMines(
    game: TimingGame,
    segments: Int,
    zoneHalf: Float,
    cx: Float,
    cy: Float,
    radius: Float,
    cell: Float,
    fx: FxState
): Int {
    if (!game.hasFakeZone) {
        fx.trapMinePx = 0
        fx.trapMineRedPx = 0
        return 0
    }
    ensureTrapMineFit(segments, radius, cell)
    fx.trapMinePx = cachedFitPx
    fx.trapMineRedPx = cachedFitPx + 1
    val slotAngle = 2f * PI.toFloat() / segments
    val count = TrapPaint.count(game.zoneHalfWidth, slotAngle)
    val mask = TrapPaint.redMask(
        count,
        floor(game.zoneAge / TrapPaint.LIGHT_STEP_SECONDS).toInt()
    )
    val direction = TrapPaint.direction(game.fakeZoneCenter)
    fx.ensureTrapChainBuffer(count)
    val slots = fx.trapChainSlotBuffer()
    fillTrapChainSlots(
        game.fakeZoneCenter,
        game.fakeZoneHalf(),
        count,
        segments,
        cachedFitEndGap,
        cachedFitMinPitch,
        slots
    )
    fx.ensureMineBuffers(count)
    val mineX = fx.mineXBuffer()
    val mineY = fx.mineYBuffer()
    val mineRed = fx.mineRedBuffer()
    var outCount = 0
    for (i in 0 until count) {
        val slot = if (direction > 0) slots[i] else slots[count - 1 - i]
        val angle = TimingGame.wrapTwoPi(slot * slotAngle)
        if (abs(TimingGame.wrapToPi(angle - game.zoneCenter)) <= zoneHalf) continue
        mineX[outCount] = cx + cos(angle) * radius
        mineY[outCount] = cy + sin(angle) * radius
        mineRed[outCount] = mask[i]
        outCount++
    }
    return outCount
}

/**
 * Die Explosion beim Hineintippen in die Falle: 20 Pixel-Funken, erst
 * gelb/orange, dann rot/grau, über [TRAP_BOOM_SECONDS], dazu ein kleiner
 * heller Kern, der schrumpft.
 *
 * Nur bei [TimingGame.lastDeathCause] == TRAP. Ohne eigenen Blitz: Jeder
 * Tod setzt schon `flashAlpha = 1` (Plan 8.7), ein zweiter wäre doppelt.
 * [time] ist die Zeit seit dem Tod (`FxState.deathTime`), negativ = kein Tod;
 * die Explosion beginnt [TRAP_BOOM_DELAY] danach.
 */
internal fun DrawScope.drawTrapBoom(
    game: TimingGame,
    time: Float,
    cx: Float,
    cy: Float,
    radius: Float,
    cell: Float
) {
    if (game.lastDeathCause != DeathCause.TRAP) return
    val t = time - TRAP_BOOM_DELAY
    if (time < 0f || t < 0f || t >= TRAP_BOOM_SECONDS) return
    val x = cx + cos(game.angle) * radius
    val y = cy + sin(game.angle) * radius
    val q = (t / TRAP_BOOM_SECONDS).coerceIn(0f, 1f)
    val s = max(1f, (cell * (4.5f - q * 2.5f)).roundToInt().toFloat())
    val halfS = s / 2f
    val sparkSize = Size(s, s)
    val dEven = cell * (3f + q * 15f)
    val dOdd = cell * (3f + q * 11f)
    val cOdd = if (q < 0.5f) BoomYellow else BoomRed
    val cEven = if (q < 0.5f) BoomOrange else BoomSmoke
    for (i in 0 until TRAP_BOOM_SPARKS) {
        val odd = i % 2 == 1
        val d = if (odd) dOdd else dEven
        drawRect(
            color = if (odd) cOdd else cEven,
            topLeft = Offset(
                (x + TRAP_BOOM_COS[i] * d - halfS).roundToInt().toFloat(),
                (y + TRAP_BOOM_SIN[i] * d - halfS).roundToInt().toFloat()
            ),
            size = sparkSize
        )
    }
    val core = (cell * 6f * (1f - q)).roundToInt().toFloat()
    if (core >= 1f) {
        drawRect(
            color = DotShine,
            topLeft = Offset((x - core / 2f).roundToInt().toFloat(), (y - core / 2f).roundToInt().toFloat()),
            size = Size(core, core)
        )
    }
}

internal val TRAP_BOOM_COS = FloatArray(TRAP_BOOM_SPARKS) { i ->
    cos(i.toFloat() / TRAP_BOOM_SPARKS * (2f * PI.toFloat()) + (if (i % 2 == 1) 0.2f else 0f))
}

internal val TRAP_BOOM_SIN = FloatArray(TRAP_BOOM_SPARKS) { i ->
    sin(i.toFloat() / TRAP_BOOM_SPARKS * (2f * PI.toFloat()) + (if (i % 2 == 1) 0.2f else 0f))
}

private val BoomYellow = DotBody
private val BoomOrange = DotShade
private val BoomRed = Color(TrapPaint.RED)
private val BoomSmoke = Color(0xFF8A8A8A)
