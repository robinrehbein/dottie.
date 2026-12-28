package de.robinrehbein.punkt.ui.world

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import de.robinrehbein.punkt.game.Backdrop
import de.robinrehbein.punkt.game.BackdropKind
import de.robinrehbein.punkt.game.BevelPaint
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Die Ebene hinter Wolken und Requisiten: Hügel (WIESE), Tafelberge
 * (WÜSTE), der Horizont (MEER), das Gebirge (BERG), die Skyline (STADT)
 * und der Sternenhimmel (WELTRAUM). Sie bewegt sich langsamer als alles
 * davor (Parallaxe) und zieht keine Zufallszahlen — Lage und Form kommen
 * aus einem festen Hash über ihre Nummer.
 *
 * [colors] sind die Farben der Ebene in der aktuellen Himmelsstufe, mit
 * dem Dunst des Himmels darüber ([DayCycle.backdrop]); [backdrop] trägt
 * die ungetönten, die für Lichter gebraucht werden — ein Fenster
 * leuchtet durch den Dunst hindurch. [night] ist 0 am Tag und 1 in
 * tiefer Nacht ([DayCycle.night]).
 *
 * [time] ist die Laufuhr des Spiels ([de.robinrehbein.punkt.game.TimingGame.elapsed]),
 * dieselbe, an der Wolken und Requisiten driften.
 *
 * Alles hier gleitet stufenlos: Formen liegen im Zellraster relativ zu
 * ihrem Ursprung, der Ursprung selbst auf ganzen Bildpixeln. Auf das
 * absolute Raster gerundet sprang eine Ebene bei jeder Zelle.
 */
internal fun hasDrawableBounds(width: Float, height: Float): Boolean =
    width.isFinite() && height.isFinite() && width > 0f && height > 0f

internal fun mesaInnerStrataWidth(lit: Float, cell: Float): Float =
    (lit - cell * 4f).coerceAtLeast(0f)

internal fun DrawScope.drawBackdrop(
    backdrop: Backdrop?,
    colors: List<Long>,
    time: Float,
    cell: Float,
    night: Float = 0f
) {
    if (!hasDrawableBounds(size.width, size.height)) return
    when (backdrop?.kind) {
        BackdropKind.GEBIRGE -> drawMountains(colors, time, cell)
        BackdropKind.STERNENHIMMEL -> drawStarfield(colors, time, cell)
        BackdropKind.HUEGEL -> drawHills(colors, time, cell)
        BackdropKind.TAFELBERGE -> drawMesas(colors, time, cell)
        BackdropKind.HORIZONT -> drawHorizon(colors, backdrop.colors, time, cell, night)
        BackdropKind.SKYLINE -> drawSkyline(colors, backdrop.colors, time, cell, night)
        BackdropKind.VULKANKETTE -> drawVolcanoRange(colors, time, cell)
        BackdropKind.RIFF -> drawDeepReef(colors, time, cell)
        BackdropKind.PAGODE -> drawPagodaHills(colors, time, cell)
        BackdropKind.AURORA -> drawAuroraRange(colors, time, cell)
        null -> Unit
    }
}

/** Grundlinie der fernen Ebene: knapp unter der Bodenkante, wie die Requisiten. */
private fun DrawScope.backdropBase(cell: Float): Float = ScenePaint.groundY(size.height) + cell * 2f

/**
 * Ein Höhenzug als Treppe aus Zellspalten: [height] liefert die Höhe der
 * Spalte mit der Weltnummer c (Pixel). Die Spalten wandern mit [drift]
 * stufenlos nach links; ihre Höhen hängen an der Weltnummer, damit die
 * Form beim Wandern dieselbe bleibt. Gleich hohe Nachbarn werden zu
 * einem Rechteck zusammengefasst — eine Hügelkette ist so ein paar
 * Dutzend Rechtecke statt zweihundert.
 */
private inline fun DrawScope.drawRidge(
    drift: Float,
    cell: Float,
    base: Float,
    body: Color,
    edge: Color,
    height: (Int) -> Float
) {
    val shift = floor(drift / cell).toInt()
    val off = (drift - shift * cell).roundToInt().toFloat()
    val cols = (size.width / cell).toInt() + 2
    var start = 0
    var runH = snap(height(shift), cell)
    for (i in 1..cols) {
        val hh = if (i == cols) -1f else snap(height(i + shift), cell)
        if (hh != runH) {
            val x = start * cell - off
            val wRun = (i - start) * cell
            drawRect(body, Offset(x, base - runH), Size(wRun, runH))
            drawRect(edge, Offset(x, base - runH), Size(wRun, cell))
            start = i
            runH = hh
        }
    }
}

// ===== Hügel (WIESE) =====

/**
 * Zwei Hügelketten: hinten hoch, hell und langsam, vorn flacher und
 * satter, mit runden Baumkronen auf dem Kamm. Die Farben sind blaustichig
 * — Luftdunst, und zugleich weit genug weg vom Grün der Zielzone.
 */
private fun DrawScope.drawHills(colors: List<Long>, time: Float, cell: Float) {
    val h = size.height
    val base = backdropBase(cell)
    val farDrift = time * h * 0.004f
    drawRidge(farDrift, cell, base, Color(colors[0]), Color(colors[1])) { c ->
        h * (0.085f + 0.024f * sin(c * 0.05f) + 0.014f * sin(c * 0.13f + 1.3f))
    }
    val nearDrift = time * h * 0.008f
    val near = Color(colors[2])
    drawRidge(nearDrift, cell, base, near, Color(colors[3])) { c -> nearHill(c, h) }

    // Baumkronen auf dem nahen Kamm: an festen Weltspalten, sie wandern
    // mit dem Hügel. Rund aus drei Zeilen, eine Lichtzelle oben links.
    val crown = Color(colors[4])
    val crownLight = Color(colors[3])
    val shift = floor(nearDrift / cell).toInt()
    val off = (nearDrift - shift * cell).roundToInt().toFloat()
    val cols = (size.width / cell).toInt() + 2
    val crownTopSize = Size(cell * 3f, cell * 3f)
    val crownMidSize = Size(cell * 5f, cell * 2f)
    val cellSize = Size(cell, cell)
    for (i in -3..cols) {
        val c = i + shift
        if (hash(c * 7 + 3) < 0.9f) continue
        val x = i * cell - off
        val top = base - snap(nearHill(c, h), cell) - cell * 2f
        drawRect(crown, Offset(x - cell, top), crownTopSize)
        drawRect(crown, Offset(x - cell * 2f, top + cell), crownMidSize)
        drawRect(crownLight, Offset(x - cell, top), cellSize)
    }
}

private fun nearHill(c: Int, h: Float): Float =
    h * (0.045f + 0.016f * sin(c * 0.07f + 2f) + 0.009f * sin(c * 0.17f + 0.4f))

// ===== Tafelberge (WÜSTE) =====

/** Tafelberge: Breite als Anteil der Bildbreite, Höhe als Anteil der Bildhöhe. */
private val MESA_W = floatArrayOf(0.2f, 0.12f, 0.26f, 0.15f)
private val MESA_H = floatArrayOf(0.11f, 0.08f, 0.13f, 0.09f)
private val ISLAND_TIER_WIDTHS = intArrayOf(24, 17, 10)

/**
 * Tafelberge in drei Stufen, jede Stufe mit heller Gesteinsschicht an der
 * Oberkante und Schattenseite rechts; davor eine Reihe flacher Dünen.
 */
private fun DrawScope.drawMesas(colors: List<Long>, time: Float, cell: Float) {
    val w = size.width
    val h = size.height
    val base = backdropBase(cell)
    val body = Color(colors[0])
    val shade = Color(colors[1])
    val strata = Color(colors[2])
    val spacing = w * 0.42f
    val drift = time * h * 0.003f
    val perLap = MESA_W.size
    var count = perLap
    while (count * spacing < w + spacing * 3f) count += perLap
    val total = count * spacing
    for (k in 0 until count) {
        val x = ((k * spacing - drift) % total + total) % total - spacing
        drawMesa(x.roundToInt().toFloat(), base, w * MESA_W[k % perLap], h * MESA_H[k % perLap], cell, body, shade, strata)
    }
    drawRidge(time * h * 0.007f, cell, base, Color(colors[3]), Color(colors[4])) { c ->
        h * (0.034f + 0.012f * sin(c * 0.09f) + 0.006f * sin(c * 0.21f + 1f))
    }
}

private fun DrawScope.drawMesa(
    cx: Float,
    base: Float,
    width: Float,
    height: Float,
    cell: Float,
    body: Color,
    shade: Color,
    strata: Color
) {
    val tiers = 3
    val hh = snap(height, cell)
    // Von unten nach oben: breiter Fuß, Mitte, Plateau.
    val h0 = snap(hh * 0.3f, cell)
    val h1 = snap(hh * 0.3f, cell)
    val h2 = (hh - h0 - h1).coerceAtLeast(0f)
    var bottom = base
    for (t in 0 until tiers) {
        val th = when (t) {
            0 -> h0
            1 -> h1
            else -> h2
        }
        if (th <= 0f) continue
        val half = snap(width / 2f, cell) + cell * 2f * (tiers - 1 - t)
        val top = bottom - th
        val left = cx - half
        val full = half * 2f
        val lit = snap(full * 0.7f, cell)
        drawRect(body, Offset(left, top), Size(lit, th))
        drawRect(shade, Offset(left + lit, top), Size(full - lit, th))
        drawRect(strata, Offset(left, top), Size(lit, cell))
        // Eine zweite, dünnere Schicht mitten in der Stufe.
        val innerStrataW = mesaInnerStrataWidth(lit, cell)
        if (th >= cell * 5f && innerStrataW > 0f) {
            drawRect(strata, Offset(left + cell * 2f, top + snap(th * 0.55f, cell)), Size(innerStrataW, cell))
        }
        bottom = top
    }
}

// ===== Horizont (MEER) =====

internal const val SEA_GLINT_COUNT = 16
internal val SEA_GLINT_HX = FloatArray(SEA_GLINT_COUNT) { hash(it * 3 + 11) }
internal val SEA_GLINT_HY = FloatArray(SEA_GLINT_COUNT) { hash(it * 3 + 12) }
internal val SEA_GLINT_LEN_CELLS = IntArray(SEA_GLINT_COUNT) { 2 + (hash(it * 3 + 13) * 3f).toInt() }
internal val SEA_GLINT_SPEED = FloatArray(SEA_GLINT_COUNT) { 1.3f + hash(it + 77) * 1.5f }
internal val SEA_GLINT_PHASE = FloatArray(SEA_GLINT_COUNT) { it * 1.7f }

/**
 * Das offene Meer bis zum Horizont: ein Wasserband über dem Boden mit
 * glitzernden Strichen, dahinter zieht sehr langsam eine Insel mit
 * Leuchtturm vorbei. Nachts dreht der Leuchtturm sein Licht.
 */
private fun DrawScope.drawHorizon(colors: List<Long>, raw: List<Long>, time: Float, cell: Float, night: Float) {
    val w = size.width
    val h = size.height
    val ground = ScenePaint.groundY(h)
    val horizon = snap(ground - h * 0.04f, cell)

    // Ferne Insel mit Leuchtturm, halb eingetaucht in den Horizont.
    val lap = w * 1.7f
    val drift = time * h * 0.0035f
    val ix = (((w * 0.72f - drift) % lap + lap) % lap - w * 0.35f).roundToInt().toFloat()
    drawFarIsland(ix, horizon, cell, colors, raw, time, night)

    val sea = Color(colors[0])
    val glint = Color(colors[1])
    val seaHeight = ground - horizon + cell * 2f
    if (seaHeight > 0f) {
        drawRect(sea, Offset(0f, horizon), Size(w, seaHeight))
    }
    drawRect(glint, Offset(0f, horizon), Size(w, cell), alpha = 0.45f)
    // Glitzern: kurze helle Striche, die langsam mitziehen und aufblitzen.
    val rows = ((ground - horizon) / cell).toInt() - 2
    if (rows > 0) {
        val gDrift = time * h * 0.006f
        val fade = 1f - night * 0.5f
        for (i in 0 until SEA_GLINT_COUNT) {
            val gx = ((SEA_GLINT_HX[i] * w - gDrift) % w + w) % w
            val gy = horizon + cell * (2 + (SEA_GLINT_HY[i] * rows).toInt())
            val len = cell * SEA_GLINT_LEN_CELLS[i]
            val a = (0.2f + 0.6f * sin(time * SEA_GLINT_SPEED[i] + SEA_GLINT_PHASE[i])).coerceIn(0f, 1f)
            drawRect(glint, Offset(gx.roundToInt().toFloat(), gy), Size(len, cell), alpha = a * fade)
        }
    }
}

private fun DrawScope.drawFarIsland(
    x: Float,
    horizon: Float,
    cell: Float,
    colors: List<Long>,
    raw: List<Long>,
    time: Float,
    night: Float
) {
    val land = Color(colors[2])
    val landShade = Color(colors[3])
    // Drei Stufen, die unterste reicht unter die Horizontlinie.
    var top = horizon + cell
    for (t in ISLAND_TIER_WIDTHS.indices) {
        top -= cell * 2f
        val half = ISLAND_TIER_WIDTHS[t] / 2 * cell
        drawRect(land, Offset(x - half, top), Size(half * 1.4f, cell * 2f))
        drawRect(landShade, Offset(x - half + half * 1.4f, top), Size(half * 0.6f, cell * 2f))
    }
    // Leuchtturm rechts auf dem Plateau: rot-weiß gestreift, oben die Lampe.
    val white = Color(colors[4])
    val red = Color(colors[5])
    val tx = x + cell
    val towerH = 10
    val stripeSize = Size(cell * 3f, cell)
    for (r in 0 until towerH) {
        drawRect(if ((r / 2) % 2 == 0) white else red, Offset(tx, top - cell * (r + 1)), stripeSize)
    }
    val lampY = top - cell * (towerH + 2)
    val lampRaw = Color(raw[6])
    drawRect(Color(colors[6]), Offset(tx, lampY), Size(cell * 3f, cell * 2f))
    drawRect(red, Offset(tx - cell, lampY - cell), Size(cell * 5f, cell))
    drawRect(red, Offset(tx + cell, lampY - cell * 2f), Size(cell, cell))
    // Nachts: Die Lampe leuchtet und ihr Strahl streicht über das Meer.
    if (night > 0.25f) {
        val a = ((night - 0.25f) / 0.5f).coerceIn(0f, 1f)
        drawRect(lampRaw, Offset(tx, lampY), Size(cell * 3f, cell * 2f), alpha = a)
        drawRect(lampRaw, Offset(tx - cell * 2f, lampY - cell), Size(cell * 7f, cell * 4f), alpha = a * 0.25f)
        val sweep = sin(time * 1.1f)
        val len = size.width * 0.16f * abs(sweep)
        val bx = if (sweep > 0f) tx + cell * 3f else tx - len
        drawRect(lampRaw, Offset(bx.roundToInt().toFloat(), lampY), Size(len, cell * 2f), alpha = a * 0.35f)
        drawRect(lampRaw, Offset(bx.roundToInt().toFloat(), lampY - cell), Size(len, cell * 4f), alpha = a * 0.12f)
    }
}

// ===== Skyline (STADT) =====

/**
 * Zwei Reihen Hochhäuser als Silhouette. Die hintere steht im Dunst und
 * zeigt am Tag keine Fenster; die vordere trägt Fensterbänder, auf manchen
 * Dächern eine Antenne. Nachts gehen Fenster an — je dunkler, desto mehr —
 * und auf den Antennen blinkt ein rotes Licht.
 */
private fun DrawScope.drawSkyline(colors: List<Long>, raw: List<Long>, time: Float, cell: Float, night: Float) {
    val h = size.height
    val base = backdropBase(cell)
    val lit = Color(raw[4])
    val share = litShare(night)
    drawTowerRow(
        time * h * 0.004f, cell * 11f, cell, base, 0.05f, 0.06f, seed = 1,
        body = Color(colors[0]), shade = Color(colors[0]), windowDay = null,
        lit = lit, share = share * 0.6f, beacon = null, time = time
    )
    drawTowerRow(
        time * h * 0.007f, cell * 16f, cell, base, 0.07f, 0.065f, seed = 2,
        body = Color(colors[2]), shade = Color(colors[3]), windowDay = Color(colors[1]),
        lit = lit, share = share, beacon = if (night > 0.25f) Color(raw[5]) else null, time = time
    )
}

/** Anteil der Fenster, die in dieser Nachtstärke leuchten. */
internal fun litShare(night: Float): Float = ((night - 0.2f) / 0.6f).coerceIn(0f, 1f) * 0.6f

private fun DrawScope.drawTowerRow(
    drift: Float,
    slot: Float,
    cell: Float,
    base: Float,
    minH: Float,
    rangeH: Float,
    seed: Int,
    body: Color,
    shade: Color,
    windowDay: Color?,
    lit: Color,
    share: Float,
    beacon: Color?,
    time: Float
) {
    val h = size.height
    val shift = floor(drift / slot).toInt()
    val off = (drift - shift * slot).roundToInt().toFloat()
    val slots = (size.width / slot).toInt() + 2
    val antennaSize = Size(cell, cell * 5f)
    val cellSize = Size(cell, cell)
    val beaconGlowSize = Size(cell * 3f, cell * 3f)
    val windowSize = Size(cell, cell * 2f)
    for (i in -1..slots) {
        val n = i + shift
        val bw = snap(slot * (0.6f + 0.35f * hash(n * 5 + seed)), cell)
        val bh = snap(h * (minH + rangeH * hash(n * 5 + seed + 101)), cell)
        val x = i * slot - off + snap((slot - bw) * hash(n * 5 + seed + 202), cell)
        val top = base - bh
        val lip = snap(bw * 0.3f, cell)
        drawRect(body, Offset(x, top), Size(bw - lip, bh))
        drawRect(shade, Offset(x + bw - lip, top), Size(lip, bh))
        // Antenne auf jedem dritten Dach, nachts mit Blinklicht.
        if (hash(n * 5 + seed + 303) > 0.66f) {
            val ax = x + snap(bw * 0.4f, cell)
            drawRect(shade, Offset(ax, top - cell * 5f), antennaSize)
            if (beacon != null && sin(time * 3f + n) > 0.3f) {
                drawRect(beacon, Offset(ax, top - cell * 6f), cellSize)
                drawRect(beacon, Offset(ax - cell, top - cell * 7f), beaconGlowSize, alpha = 0.3f)
            }
        }
        // Am Tag: senkrechte Fensterbänder. Nachts: einzelne helle Fenster.
        val winH = bh - cell * 5f
        if (windowDay != null && share < 0.3f && winH > 0f) {
            var wx = x + cell * 2f
            while (wx < x + bw - lip - cell) {
                drawRect(windowDay, Offset(wx, top + cell * 3f), Size(cell, winH))
                wx += cell * 3f
            }
        }
        if (share > 0f) {
            var row = 0
            var wy = top + cell * 3f
            while (wy < base - cell * 4f) {
                var col = 0
                var wx = x + cell * 2f
                while (wx < x + bw - cell * 2f) {
                    if (hash(n * 977 + row * 31 + col * 7 + seed) < share) {
                        drawRect(lit, Offset(wx, wy), windowSize)
                    }
                    wx += cell * 3f
                    col++
                }
                wy += cell * 4f
                row++
            }
        }
    }
}

// ===== Gebirge =====

/**
 * Zwei Ketten aus gestuften Pixel-Bergen: hinten heller und langsamer
 * (Dunst), vorn dunkler mit Kontur. Die oberen Stufen tragen Schnee mit
 * gezackter Unterkante. Die Gipfel bleiben unter der Kreisbahn, damit die
 * Bahn vor ruhigem Himmel liegt.
 */
private fun DrawScope.drawMountains(colors: List<Long>, time: Float, cell: Float) {
    val h = size.height
    val w = size.width
    val base = ScenePaint.groundY(h) + cell * 2f
    val snow = Color(colors[4])
    val snowShade = Color(colors[5])
    // Ferne Kette: breite, hohe Gipfel, kaum Bewegung.
    drawRange(
        peaks = FAR_PEAKS, spacing = w * 0.36f, drift = time * h * 0.003f,
        base = base, cell = cell, body = Color(colors[0]), shade = Color(colors[1]),
        snow = snow, snowShade = snowShade, outline = false
    )
    // Nahe Kette: niedriger, dunkler, mit Kontur wie die Requisiten.
    drawRange(
        peaks = NEAR_PEAKS, spacing = w * 0.5f, drift = time * h * 0.006f,
        base = base, cell = cell, body = Color(colors[2]), shade = Color(colors[3]),
        snow = snow, snowShade = snowShade, outline = true
    )
}

/** Gipfelhöhen als Anteil der Bildhöhe, zyklisch. */
private val FAR_PEAKS = floatArrayOf(0.15f, 0.11f, 0.13f, 0.10f)
private val NEAR_PEAKS = floatArrayOf(0.09f, 0.115f, 0.075f)

private fun DrawScope.drawRange(
    peaks: FloatArray,
    spacing: Float,
    drift: Float,
    base: Float,
    cell: Float,
    body: Color,
    shade: Color,
    snow: Color,
    snowShade: Color,
    outline: Boolean
) {
    val w = size.width
    // Genug Berge, dass die Kette über den Rand hinaus reicht, und eine
    // Anzahl, die ein Vielfaches der Gipfelliste ist — sonst stünden am
    // Umbruch zwei gleiche Gipfel nebeneinander.
    val perLap = peaks.size
    var count = perLap
    while (count * spacing < w + spacing * 3f) count += perLap
    val total = count * spacing
    for (k in 0 until count) {
        val x = ((k * spacing - drift) % total + total) % total - spacing
        drawMountain(x, base, size.height * peaks[k % perLap], cell, body, shade, snow, snowShade, outline)
    }
}

/**
 * Ein Berg als Treppe aus waagrechten Stufen, Gipfel bei [cx]. Rechte
 * Hälfte im Schatten, obere Stufen verschneit.
 */
private fun DrawScope.drawMountain(
    cx: Float,
    base: Float,
    height: Float,
    cell: Float,
    body: Color,
    shade: Color,
    snow: Color,
    snowShade: Color,
    outline: Boolean
) {
    val step = cell * 3f
    val rows = (height / step).toInt().coerceAtLeast(3)
    val halfBase = height * 1.2f
    val snowRows = (rows * 0.34f).toInt().coerceAtLeast(1)
    // Erst die Kontur (eine Zelle rundum), dann die Flächen darüber.
    if (outline) {
        for (r in 0 until rows) {
            val half = snap(halfBase * (rows - r) / rows, cell)
            val top = base - (r + 1) * step
            drawRect(
                color = OutlineColor,
                topLeft = Offset(cx - half - cell, top - cell),
                size = Size(half * 2f + cell * 2f, step + cell)
            )
        }
    }
    for (r in 0 until rows) {
        val half = snap(halfBase * (rows - r) / rows, cell)
        val top = base - (r + 1) * step
        val snowy = r >= rows - snowRows
        // Die Schneegrenze ist gezackt: Auf der untersten Schneestufe
        // liegt der Schnee nur in der Mitte.
        val firstSnow = r == rows - snowRows
        drawRect(color = body, topLeft = Offset(cx - half, top), size = Size(half, step))
        drawRect(color = shade, topLeft = Offset(cx, top), size = Size(half, step))
        if (snowy) {
            val snowHalf = if (firstSnow) snap(half * 0.55f, cell) else half
            drawRect(color = snow, topLeft = Offset(cx - snowHalf, top), size = Size(snowHalf, step))
            drawRect(color = snowShade, topLeft = Offset(cx, top), size = Size(snowHalf, step))
        }
    }
}

/** Auf ganze Zellen runden, damit die Stufen im Pixelraster liegen. */
private fun snap(v: Float, cell: Float): Float = floor(v / cell) * cell

// ===== Sternenhimmel =====

/**
 * Sterne über das ganze Bild, die meisten eine Zelle groß, einige zwei,
 * ein paar helle als Kreuz. Jeder funkelt in seinem eigenen Takt. Dazu
 * zwei Galaxien, die sich sehr langsam drehen, und alle paar Sekunden
 * eine Sternschnuppe.
 */
private fun DrawScope.drawStarfield(colors: List<Long>, time: Float, cell: Float) {
    val w = size.width
    val h = size.height
    val c0 = Color(colors[0])
    val c1 = Color(colors[1])
    val c2 = Color(colors[2])

    drawGalaxy(
        cx = w * 0.22f, cy = h * 0.11f, radius = w * 0.17f, turn = time * 0.06f,
        cell = cell, core = Color(colors[3]), arm = colors[4], tilt = 0.5f
    )
    drawGalaxy(
        cx = w * 0.76f, cy = h * 0.84f, radius = w * 0.2f, turn = -time * 0.045f + 1.3f,
        cell = cell, core = Color(colors[3]), arm = colors[5], tilt = 0.42f
    )

    val drift = time * h * 0.002f
    val cellSize = Size(cell, cell)
    val bigStarSize = Size(cell * 2f, cell * 2f)
    val crossH1 = Size(cell * 3f, cell)
    val crossV1 = Size(cell, cell * 3f)
    val crossH2 = Size(cell * 5f, cell)
    val crossV2 = Size(cell, cell * 5f)
    for (i in 0 until STAR_COUNT) {
        val x = ((STAR_HX[i] * w - drift) % w + w) % w
        val y = STAR_HY[i] * h
        val kind = STAR_KIND[i]
        val color = when (STAR_COLOR_IDX[i]) {
            0 -> c0
            1 -> c1
            else -> c2
        }
        // Funkeln: eigener Takt und eigene Phase je Stern.
        val twinkle = 0.7f + 0.3f * sin(time * STAR_SPEED[i] + STAR_PHASE[i])
        // Waagrecht auf ganze Pixel, nicht auf ganze Zellen: Die Sterne
        // driften langsam und sprangen sonst alle zwei Sekunden eine Zelle.
        val px = x.roundToInt().toFloat()
        val py = snap(y, cell)
        when {
            kind > 0.9f -> {
                // Heller Stern als Kreuz, sein Arm atmet mit.
                val big = twinkle > 0.85f
                val arm = if (big) cell * 2f else cell
                drawRect(color, Offset(px - arm, py), if (big) crossH2 else crossH1, alpha = twinkle)
                drawRect(color, Offset(px, py - arm), if (big) crossV2 else crossV1, alpha = twinkle)
            }
            kind > 0.7f -> drawRect(color, Offset(px, py), bigStarSize, alpha = twinkle)
            else -> drawRect(color, Offset(px, py), cellSize, alpha = twinkle)
        }
    }

    drawShootingStar(time, cell, c0)
}

internal const val STAR_COUNT = 110
internal const val GALAXY_STEPS = 40

internal val STAR_HX = FloatArray(STAR_COUNT) { hash(it * 2 + 1) }
internal val STAR_HY = FloatArray(STAR_COUNT) { hash(it * 2 + 2) }
internal val STAR_KIND = FloatArray(STAR_COUNT) { hash(it + 7919) }
internal val STAR_COLOR_IDX = IntArray(STAR_COUNT) { (STAR_KIND[it] * 3f).toInt().coerceIn(0, 2) }
internal val STAR_SPEED = FloatArray(STAR_COUNT) { 1.1f + hash(it + 104729) * 2.2f }
internal val STAR_PHASE = FloatArray(STAR_COUNT) { hash(it + 1299709) * 6.28f }

internal val GALAXY_BASE_COS = FloatArray(GALAXY_STEPS) { k -> cos((k / (GALAXY_STEPS - 1f)) * 4.6f) }
internal val GALAXY_BASE_SIN = FloatArray(GALAXY_STEPS) { k -> sin((k / (GALAXY_STEPS - 1f)) * 4.6f) }
internal val GALAXY_R_SCALE = FloatArray(GALAXY_STEPS) { k -> 0.1f + (k / (GALAXY_STEPS - 1f)) * 0.9f }
internal val GALAXY_TONE_IDX = IntArray(GALAXY_STEPS) { k ->
    val t = k / (GALAXY_STEPS - 1f)
    when {
        t < 0.35f -> 0
        t < 0.7f -> 1
        else -> 2
    }
}

internal class GalaxyPalette(
    val dust: Color,
    val inner: Color,
    val mid: Color,
    val outer: Color,
    val glow: Color
)

private fun buildGalaxyPalette(arm: Long): GalaxyPalette = GalaxyPalette(
    dust = Color(BevelPaint.galaxyDust(arm)),
    inner = Color(BevelPaint.galaxyTone(arm, 0f)),
    mid = Color(BevelPaint.galaxyTone(arm, 0.5f)),
    outer = Color(BevelPaint.galaxyTone(arm, 1f)),
    glow = Color(BevelPaint.galaxyGlow(arm))
)

private val WELTRAUM_ARM_0: Long = ScenePaint.of(SceneId.WELTRAUM).backdrop!!.colors[4]
private val WELTRAUM_ARM_1: Long = ScenePaint.of(SceneId.WELTRAUM).backdrop!!.colors[5]
private val WELTRAUM_PALETTE_0: GalaxyPalette = buildGalaxyPalette(WELTRAUM_ARM_0)
private val WELTRAUM_PALETTE_1: GalaxyPalette = buildGalaxyPalette(WELTRAUM_ARM_1)

internal fun galaxyPalette(arm: Long): GalaxyPalette = when (arm) {
    WELTRAUM_ARM_0 -> WELTRAUM_PALETTE_0
    WELTRAUM_ARM_1 -> WELTRAUM_PALETTE_1
    else -> buildGalaxyPalette(arm)
}

/**
 * Spiralgalaxie aus zwei Armen, als Pixelblöcke auf dem Raster. [turn]
 * dreht sie, [tilt] staucht sie senkrecht (schräg von der Seite gesehen).
 * Die Arme werden nach außen blasser — in drei deckenden Stufen zum
 * festen Galaxienhimmel hin ([BevelPaint.galaxyTone]), nicht
 * durchsichtig: Rosé halb durchsichtig über Dunkelblau wurde ein
 * schmutziges Grau-Lila.
 */
private fun DrawScope.drawGalaxy(
    cx: Float,
    cy: Float,
    radius: Float,
    turn: Float,
    cell: Float,
    core: Color,
    arm: Long,
    tilt: Float
) {
    val block = cell * 2f
    val palette = galaxyPalette(arm)
    val cosTurn = cos(turn)
    val sinTurn = sin(turn)
    val blockSize = Size(block, block)
    val cellSize = Size(cell, cell)
    for (a in 0 until 2) {
        val sign = if (a == 0) 1f else -1f
        for (k in 0 until GALAXY_STEPS) {
            val bc = GALAXY_BASE_COS[k]
            val bs = GALAXY_BASE_SIN[k]
            val r = radius * GALAXY_R_SCALE[k]
            val dirX = (cosTurn * bc - sinTurn * bs) * sign
            val dirY = (sinTurn * bc + cosTurn * bs) * sign
            val x = snap(cx + dirX * r, block)
            val y = snap(cy + dirY * r * tilt, block)
            val tone = when (GALAXY_TONE_IDX[k]) {
                0 -> palette.inner
                1 -> palette.mid
                else -> palette.outer
            }
            drawRect(tone, Offset(x, y), blockSize)
            // Staub und Sterne am Arm: versetzte Einzelzellen, nur auf der
            // inneren Hälfte und deckend. Außen wirkten sie wie Bildrauschen.
            if (k % 3 == 0 && k < 20) {
                drawRect(palette.dust, Offset(x + block, y - cell), cellSize)
            }
        }
    }
    // Kern: helles Kreuz.
    val kx = snap(cx, cell)
    val ky = snap(cy, cell)
    // Schimmer als Kreuz, nicht als Kasten: Ein Rechteck mit Deckkraft
    // läse sich als Fenster im Himmel. Deckend in der mittleren Armstufe.
    val glow = palette.glow
    drawRect(glow, Offset(kx - block * 2f, ky - cell), Size(block * 5f, block * 2f))
    drawRect(glow, Offset(kx - cell, ky - block * 1.5f), Size(block * 2f, block * 4f))
    drawRect(core, Offset(kx - block, ky - cell), Size(block * 3f, block * 2f))
    drawRect(core, Offset(kx - cell, ky - block), Size(block * 2f, block * 3f))
}

/**
 * Alle [SHOOTING_PERIOD] Sekunden zieht für kurze Zeit eine Sternschnuppe
 * schräg nach unten links. Start und Richtung hängen am Zyklus, nicht am
 * Zufall.
 */
private fun DrawScope.drawShootingStar(time: Float, cell: Float, color: Color) {
    val cycle = floor(time / SHOOTING_PERIOD).toInt()
    val t = time - cycle * SHOOTING_PERIOD
    if (t > SHOOTING_DURATION) return
    val q = t / SHOOTING_DURATION
    val w = size.width
    val h = size.height
    val startX = w * (0.45f + hash(cycle + 31) * 0.5f)
    val startY = h * (0.04f + hash(cycle + 57) * 0.3f)
    val len = w * 0.35f
    val headX = startX - len * q
    val headY = startY + len * 0.45f * q
    val block = cell * 2f
    val headSize = Size(block, block)
    val tailSize = Size(cell * 1.5f, cell)
    for (k in 0 until 8) {
        val back = k * block
        val x = (headX + back).roundToInt().toFloat()
        val y = (headY - back * 0.45f).roundToInt().toFloat()
        val fade = (1f - k / 8f) * (1f - q * 0.6f)
        drawRect(color, Offset(x, y), if (k == 0) headSize else tailSize, alpha = fade)
    }
}

private const val SHOOTING_PERIOD = 7.5f
private const val SHOOTING_DURATION = 0.7f

/** Fester Hash 0..1 aus einer Ganzzahl — Sternlage ohne Zufallsquelle. */
private fun hash(n: Int): Float {
    var x = n * 0x9E3779B1.toInt()
    x = x xor (x ushr 16)
    x *= 0x85EBCA6B.toInt()
    x = x xor (x ushr 13)
    x *= 0xC2B2AE35.toInt()
    x = x xor (x ushr 16)
    return (x ushr 8) / 16_777_216f
}

/** Derselbe feste Hash für die übrigen Ebenen der Welt (Life.kt). */
internal fun worldHash(n: Int): Float = hash(n)

// ===== Vulkankette (VULKAN) =====

private fun DrawScope.drawVolcanoRange(colors: List<Long>, time: Float, cell: Float) {
    val h = size.height
    val w = size.width
    val base = backdropBase(cell)
    val lava = Color(colors[4])
    val lavaBright = Color(colors[5])
    drawRange(FAR_PEAKS, w * 0.42f, time * h * 0.003f, base, cell, Color(colors[0]), Color(colors[1]), lava, lavaBright, outline = false)
    drawRange(NEAR_PEAKS, w * 0.56f, time * h * 0.006f, base, cell, Color(colors[2]), Color(colors[3]), lava, lavaBright, outline = true)
    // Pulsierendes Kraterglühen entlang der nahen Vulkankette
    val glowAlpha = 0.2f + 0.14f * sin(time * 2.2f)
    drawRect(lava, Offset(0f, base - cell * 3f), Size(w, cell * 3f), alpha = glowAlpha)
}

// ===== Tiefsee-Riff (TIEFSEE) =====

private fun DrawScope.drawDeepReef(colors: List<Long>, time: Float, cell: Float) {
    val h = size.height
    val base = backdropBase(cell)
    drawRidge(time * h * 0.003f, cell, base, Color(colors[0]), Color(colors[1])) { c ->
        h * (0.10f + 0.03f * sin(c * 0.08f) + 0.015f * sin(c * 0.2f))
    }
    drawRidge(time * h * 0.007f, cell, base, Color(colors[2]), Color(colors[3])) { c ->
        h * (0.055f + 0.02f * sin(c * 0.12f + 1.5f))
    }
    val glow = Color(colors[4])
    val drift = time * h * 0.005f
    for (i in 0 until 12) {
        val x = ((worldHash(i * 13 + 7) * size.width - drift) % size.width + size.width) % size.width
        val y = base - cell * (4f + (i % 4) * 3f)
        val a = 0.25f + 0.35f * (0.5f + 0.5f * sin(time * 1.8f + i))
        drawRect(glow, Offset(x.roundToInt().toFloat(), y), Size(cell * 2f, cell * 2f), alpha = a)
    }
}

// ===== Pagoden-Hügel (KIRSCHBLUETE) =====

private fun DrawScope.drawPagodaHills(colors: List<Long>, time: Float, cell: Float) {
    val h = size.height
    val w = size.width
    val base = backdropBase(cell)
    drawRidge(time * h * 0.003f, cell, base, Color(colors[0]), Color(colors[1])) { c ->
        h * (0.095f + 0.028f * sin(c * 0.06f) + 0.012f * sin(c * 0.15f))
    }
    drawRidge(time * h * 0.007f, cell, base, Color(colors[2]), Color(colors[3])) { c ->
        h * (0.05f + 0.018f * sin(c * 0.09f + 1.1f))
    }
    // Ferne Pagode mit geschwungenen Etagen und Blütenkrone
    val lap = w * 1.5f
    val px = (((w * 0.72f - time * h * 0.004f) % lap + lap) % lap - w * 0.25f).roundToInt().toFloat()
    val roof = Color(colors[5])
    val wall = Color(colors[4])
    val hillTop = base - snap(h * 0.055f, cell)
    for (tier in 0 until 3) {
        val tw = cell * (12f - tier * 3f)
        val ty = hillTop - cell * (tier * 5f + 5f)
        drawRect(wall, Offset(px - tw * 0.32f, ty + cell * 2f), Size(tw * 0.64f, cell * 3f))
        drawRect(roof, Offset(px - tw / 2f, ty), Size(tw, cell * 2f))
        drawRect(roof, Offset(px - tw * 0.35f, ty - cell), Size(tw * 0.7f, cell))
    }
    drawRect(roof, Offset(px - cell * 0.5f, hillTop - cell * 19f), Size(cell, cell * 3f))
}

// ===== Polarlicht (POLARLICHT) =====

private fun DrawScope.drawAuroraRange(colors: List<Long>, time: Float, cell: Float) {
    val h = size.height
    val w = size.width
    val base = backdropBase(cell)
    // Wellige Polarlicht-Vorhänge hoch oben im Himmel (frei über dem Ring)
    val ribbonA = Color(colors[4])
    val ribbonB = Color(colors[5])
    val cols = (w / (cell * 2f)).toInt() + 1
    for (i in 0 until cols) {
        val x = i * cell * 2f
        val wave = sin(i * 0.28f + time * 0.9f)
        val curtainTop = h * 0.04f + wave * cell * 6f
        val curtainH = cell * (14f + 6f * sin(i * 0.17f - time * 0.6f))
        val c = if (i % 3 == 0) ribbonB else ribbonA
        drawRect(c, Offset(x, curtainTop), Size(cell * 2f, curtainH), alpha = 0.26f)
        drawRect(c, Offset(x, curtainTop + curtainH * 0.55f), Size(cell * 2f, curtainH * 0.45f), alpha = 0.16f)
    }
    drawRange(FAR_PEAKS, w * 0.38f, time * h * 0.003f, base, cell, Color(colors[0]), Color(colors[1]), Color(0xFFE6F4FF), Color(0xFFA4C0D8), outline = false)
    drawRange(NEAR_PEAKS, w * 0.52f, time * h * 0.006f, base, cell, Color(colors[2]), Color(colors[3]), Color(0xFFE6F4FF), Color(0xFFA4C0D8), outline = true)
}
