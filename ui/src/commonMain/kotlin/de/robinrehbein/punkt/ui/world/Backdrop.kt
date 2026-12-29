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
        BackdropKind.TAFELBERGE -> drawMesas(colors, time, cell, night)
        BackdropKind.HORIZONT -> drawHorizon(colors, backdrop.colors, time, cell, night)
        BackdropKind.SKYLINE -> drawSkyline(colors, backdrop.colors, time, cell, night)
        BackdropKind.VULKANKETTE -> drawVolcanoRange(colors, time, cell)
        BackdropKind.RIFF -> drawDeepReef(colors, time, cell)
        BackdropKind.PAGODE -> drawPagodaHills(colors, time, cell)
        BackdropKind.AURORA -> drawAuroraRange(colors, time, cell)
        BackdropKind.FABRIK -> drawFactorySkyline(colors, time, cell)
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
private val MESA_W = floatArrayOf(0.22f, 0.14f, 0.27f, 0.17f)
private val MESA_H = floatArrayOf(0.118f, 0.095f, 0.132f, 0.102f)
private val ISLAND_TIER_WIDTHS = intArrayOf(24, 17, 10)

/**
 * Zweireihige 1×-Pixel-Dither-Naht entlang der Oberkante eines
 * Horizontbands (wie in drawFactorySkyline) für samtige 16-Bit-Übergänge.
 */
private fun DrawScope.drawDitherBandEdge(
    y: Float,
    color: Color,
    alpha: Float,
    cell: Float
) {
    val dithCols = (size.width / cell).toInt() + 1
    val dithSize = Size(cell, cell)
    val a0 = alpha * 0.55f
    val a1 = alpha * 0.30f
    for (col in 0 until dithCols) {
        if (col % 2 == 0) {
            drawRect(color, Offset(col * cell, y - cell), dithSize, alpha = a0)
        } else {
            drawRect(color, Offset(col * cell, y - cell * 2f), dithSize, alpha = a1)
        }
    }
}

/**
 * 16-Bit-Wüstenhorizont (Monument-Valley-Stil): samtiger 4-stufiger
 * 1×-Dither-Dunst (Tag/Sonnenuntergang warm, Nacht kühl violett), ferne
 * Horizont-Silhouetten, 4 skulptierte Tafelberg-/Butte-/Nadel-/Arch-
 * Archetypen mit 5 geologischen Schichten & Erosionsrissen sowie zwei
 * plastische Dünenzüge mit geschatteten Lee-Hängen.
 */
private fun DrawScope.drawMesas(colors: List<Long>, time: Float, cell: Float, night: Float) {
    val w = size.width
    val h = size.height
    val base = backdropBase(cell)

    // 1. Samtiger 4-stufiger 1×-Dither-Wüstenhorizont (bleibt unter dem Spielring).
    val nightBlend = ((night - 0.35f) / 0.5f).coerceIn(0f, 1f)
    val dayBands = longArrayOf(0xFFF4D49CL, 0xFFEEC07EL, 0xFFE6A668L, 0xFFDC905AL)
    val nightBands = longArrayOf(0xFF422C4CL, 0xFF4E3250L, 0xFF5A3854L, 0xFF6B3E52L)
    val bandAlphas = floatArrayOf(0.08f, 0.13f, 0.18f, 0.22f)
    val bandH = snap(h * 0.036f, cell).coerceAtLeast(cell * 3f)
    val topBandY = base - bandH * dayBands.size
    for (b in dayBands.indices) {
        val by = topBandY + b * bandH
        val bh = if (b == dayBands.lastIndex) (base - by + cell).coerceAtLeast(bandH) else bandH
        val col = Color(BevelPaint.mix(dayBands[b], nightBands[b], nightBlend))
        val a = bandAlphas[b]
        drawRect(col, Offset(0f, by), Size(w, bh), alpha = a)
        drawDitherBandEdge(by, col, a, cell)
    }

    // 2. Ferne Monument-Valley-Horizontkette im Luftdunst (3. Tiefe).
    val farMesaCol = Color(BevelPaint.mix(colors[0], colors[2], 0.42f))
    val farSpacing = w * 0.34f
    val farDrift = time * h * 0.0016f
    var farCount = 4
    while (farCount * farSpacing < w + farSpacing * 3f) farCount += 4
    val farTotal = farCount * farSpacing
    for (k in 0 until farCount) {
        val fx = (((k * farSpacing - farDrift + w * 0.19f) % farTotal + farTotal) % farTotal - farSpacing).roundToInt().toFloat()
        val fw = snap(w * (0.14f + (k % 3) * 0.045f), cell)
        val fh = snap(h * (0.068f + ((k + 1) % 3) * 0.014f), cell)
        val fTop = base - fh
        drawRect(farMesaCol, Offset(fx - fw * 0.5f, fTop + fh * 0.34f), Size(fw, fh * 0.66f), alpha = 0.52f)
        drawRect(farMesaCol, Offset(fx - fw * 0.34f, fTop), Size(fw * 0.68f, fh * 0.38f), alpha = 0.52f)
        // Schmaler ferner Wüsten-Monolith neben jedem zweiten fernen Mesa.
        if (k % 2 == 1) {
            val sx = fx + fw * 0.58f
            val sh = snap(fh * 0.88f, cell)
            drawRect(farMesaCol, Offset(sx, base - sh), Size(cell * 4f, sh), alpha = 0.46f)
            drawRect(farMesaCol, Offset(sx + cell, base - sh - cell * 2f), Size(cell * 2f, cell * 2f), alpha = 0.46f)
        }
    }

    // 3. Skulptierte Haupt-Tafelberge, Buttes, Felsnadeln & Felsfenster.
    val body = Color(colors[0])
    val shade = Color(colors[1])
    val crevice = Color(BevelPaint.dark(colors[1]))
    val strata = Color(colors[2])
    val warmCap = Color(BevelPaint.mix(colors[2], 0xFFFCE2B4L, 0.25f))
    val archHole = Color(BevelPaint.mix(dayBands[2], nightBands[2], nightBlend))
    val spacing = w * 0.42f
    val drift = time * h * 0.003f
    val perLap = MESA_W.size
    var count = perLap
    while (count * spacing < w + spacing * 3f) count += perLap
    val total = count * spacing
    for (k in 0 until count) {
        val x = ((k * spacing - drift) % total + total) % total - spacing
        drawMesa(
            cx = x.roundToInt().toFloat(),
            base = base,
            width = w * MESA_W[k % perLap],
            height = h * MESA_H[k % perLap],
            cell = cell,
            variant = k % perLap,
            body = body,
            shade = shade,
            crevice = crevice,
            strata = strata,
            warmCap = warmCap,
            archHole = archHole
        )
    }

    // 4. Zwei plastische 3D-Dünenzüge mit geschatteten Lee-Hängen.
    val duneFar = Color(colors[3])
    val duneFarShade = Color(BevelPaint.mix(colors[3], colors[1], 0.36f))
    val duneNear = Color(BevelPaint.mix(colors[3], colors[1], 0.35f))
    val duneNearShade = Color(BevelPaint.mix(colors[1], colors[3], 0.22f))
    val duneCrest = Color(colors[4])
    drawDuneRidge(
        drift = time * h * 0.0045f,
        cell = cell,
        base = base,
        body = duneFar,
        leeShade = duneFarShade,
        crest = duneCrest,
        tufts = false
    ) { c ->
        h * (0.046f + 0.014f * sin(c * 0.06f + 0.5f) + 0.007f * sin(c * 0.15f + 2.1f))
    }
    drawDuneRidge(
        drift = time * h * 0.0078f,
        cell = cell,
        base = base,
        body = duneNear,
        leeShade = duneNearShade,
        crest = duneCrest,
        tufts = true
    ) { c ->
        h * (0.029f + 0.011f * sin(c * 0.09f) + 0.005f * sin(c * 0.21f + 1f))
    }
}

private inline fun DrawScope.drawDuneRidge(
    drift: Float,
    cell: Float,
    base: Float,
    body: Color,
    leeShade: Color,
    crest: Color,
    tufts: Boolean,
    height: (Int) -> Float
) {
    val shift = floor(drift / cell).toInt()
    val off = (drift - shift * cell).roundToInt().toFloat()
    val cols = (size.width / cell).toInt() + 2
    val scrubColor = Color(0xFF8B6842)
    val scrubLight = Color(0xFFA88454)
    val cellSize = Size(cell, cell)
    var prevH = snap(height(shift - 1), cell)
    for (i in 0..cols) {
        val c = i + shift
        val hh = snap(height(c), cell)
        val x = i * cell - off
        val top = base - hh
        val fallingRight = hh < prevH
        drawRect(if (fallingRight) leeShade else body, Offset(x, top), Size(cell + 0.5f, hh))
        drawRect(crest, Offset(x, top), Size(cell + 0.5f, cell))
        // Zarter 1-Zellen-Schattensaum direkt unter dem Dünenkamm auf der Schattenseite.
        if (fallingRight && hh >= cell * 3f) {
            drawRect(body, Offset(x, top + cell), Size(cell + 0.5f, cell), alpha = 0.45f)
        }
        // Vereinzelte kleine trockene Wüstenbüschel (warmes Braun-Ocker).
        if (tufts && hh >= cell * 4f && hash(c * 13 + 7) > 0.945f) {
            drawRect(scrubColor, Offset(x, top - cell), cellSize)
            drawRect(scrubLight, Offset(x - cell, top - cell * 2f), cellSize)
            drawRect(scrubColor, Offset(x + cell, top - cell * 2f), cellSize)
        }
        prevH = hh
    }
}

private fun DrawScope.drawMesa(
    cx: Float,
    base: Float,
    width: Float,
    height: Float,
    cell: Float,
    variant: Int,
    body: Color,
    shade: Color,
    crevice: Color,
    strata: Color,
    warmCap: Color,
    archHole: Color
) {
    val tiers = 5
    val hh = snap(height, cell)
    val tierFracs = floatArrayOf(0.22f, 0.20f, 0.20f, 0.20f, 0.18f)
    val insetCells = floatArrayOf(6f, 3.5f, 2f, 1f, 0f)
    var bottom = base
    for (t in 0 until tiers) {
        val th = if (t == tiers - 1) {
            (hh - (base - bottom)).coerceAtLeast(cell)
        } else {
            snap(hh * tierFracs[t], cell).coerceAtLeast(cell)
        }
        val extra = when (variant) {
            1 -> if (t >= 3) -cell * 3f else cell * 0.5f // schlanker Butte
            2 -> if (t == 0) cell * 3f else 0f            // breites Canyon-Plateau
            else -> 0f
        }
        val half = (snap(width / 2f, cell) + cell * insetCells[t] + extra).coerceAtLeast(cell * 4f)
        val top = bottom - th
        val left = cx - half
        val full = half * 2f
        val lit = snap(full * 0.68f, cell)
        val deepW = (full - lit).coerceAtLeast(cell)
        drawRect(body, Offset(left, top), Size(lit, th + 0.5f))
        drawRect(shade, Offset(left + lit, top), Size(deepW, th + 0.5f))
        // Tieferer Schattenriss rechts außen für 16-Bit-Klippenplastik.
        if (deepW >= cell * 3f) {
            drawRect(crevice, Offset(left + full - cell * 1.5f, top), Size(cell * 1.5f, th + 0.5f), alpha = 0.55f)
        }
        // Obere Sandsteinschicht jeder Stufe (auf der Krone wärmer beleuchtet).
        drawRect(if (t == tiers - 1) warmCap else strata, Offset(left, top), Size(lit, cell))
        // Dünne innere Sandsteinschicht unter Beibehaltung von mesaInnerStrataWidth.
        val innerStrataW = mesaInnerStrataWidth(lit, cell)
        if (th >= cell * 4f && innerStrataW > 0f) {
            drawRect(strata, Offset(left + cell * 2f, top + snap(th * 0.55f, cell)), Size(innerStrataW, cell), alpha = 0.8f)
        }
        // Dezente vertikale 1-cell-Erosionsrisse an den Steilwänden.
        if (t in 1..3 && th >= cell * 3f) {
            val crack1 = left + snap(lit * 0.32f, cell)
            val crack2 = left + snap(lit * 0.72f, cell)
            drawRect(shade, Offset(crack1, top + cell), Size(cell, (th - cell).coerceAtLeast(cell)), alpha = 0.38f)
            if (lit >= cell * 12f) {
                drawRect(crevice, Offset(crack2, top + cell * 1.5f), Size(cell, (th - cell * 1.5f).coerceAtLeast(cell)), alpha = 0.32f)
            }
        }
        bottom = top
    }

    val topY = bottom
    val baseHalf = snap(width / 2f, cell) + cell * 6f
    when (variant) {
        0 -> {
            // Grand Monument Mesa: seitliche Schulter-Terrasse links.
            val shW = snap(width * 0.34f, cell).coerceAtLeast(cell * 6f)
            val shH = snap(hh * 0.44f, cell)
            val shX = cx - baseHalf - shW * 0.45f
            val shTop = base - shH
            drawRect(body, Offset(shX, shTop), Size(shW * 0.75f, shH))
            drawRect(shade, Offset(shX + shW * 0.75f, shTop), Size(shW * 0.25f, shH))
            drawRect(strata, Offset(shX, shTop), Size(shW * 0.75f, cell))
        }
        1 -> {
            // Mitten Butte + schlanke Felsnadel (Spire) rechts daneben.
            val spX = cx + baseHalf + cell * 2f
            val spH = snap(hh * 0.78f, cell)
            val spTop = base - spH
            drawRect(body, Offset(spX, spTop + cell * 4f), Size(cell * 3f, spH - cell * 4f))
            drawRect(shade, Offset(spX + cell * 3f, spTop + cell * 4f), Size(cell * 1.5f, spH - cell * 4f))
            drawRect(body, Offset(spX + cell, spTop + cell * 2f), Size(cell * 2f, cell * 2f))
            drawRect(warmCap, Offset(spX + cell, spTop), Size(cell * 2f, cell * 2f))
        }
        2 -> {
            // Canyon-Plateau: gestufte Sattel-Kerbe oben links/rechts (Zwillingsgipfel).
            val notchW = snap(width * 0.24f, cell).coerceAtLeast(cell * 5f)
            val crownH = cell * 3f
            val leftPeakX = cx - snap(width * 0.42f, cell)
            val rightPeakX = cx + snap(width * 0.16f, cell)
            drawRect(body, Offset(leftPeakX, topY - crownH), Size(notchW, crownH))
            drawRect(warmCap, Offset(leftPeakX, topY - crownH), Size(notchW, cell))
            drawRect(shade, Offset(rightPeakX, topY - crownH * 0.7f), Size(notchW * 0.9f, crownH * 0.7f))
            drawRect(strata, Offset(rightPeakX, topY - crownH * 0.7f), Size(notchW * 0.55f, cell))
        }
        else -> {
            // Wüsten-Butte mit kleinem Felsfenster/Arch-Durchbruch im mittleren Bereich.
            val holeW = cell * 5f
            val holeH = cell * 5f
            val holeX = cx - holeW * 0.6f
            val holeY = base - snap(hh * 0.46f, cell)
            drawRect(crevice, Offset(holeX - cell, holeY - cell), Size(holeW + cell * 2f, holeH + cell))
            drawRect(archHole, Offset(holeX, holeY), Size(holeW, holeH), alpha = 0.92f)
            drawRect(warmCap, Offset(holeX, holeY + holeH - cell), Size(holeW, cell), alpha = 0.35f)
        }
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
 * 16-Bit-Metropolen-Skyline: samtiger 3-stufiger 1×-Dither-Horizontdunst
 * (tagsüber heller Luftdunst, nachts warmer City-Glow), 3 Parallax-Ebenen
 * aus Hochhäusern und 4 Dach-Archetypen (Art-Déco-Stufengiebel,
 * Dach-Wasserturm, modernes Stufendach, Zwillingsantennen/Leuchtschild).
 */
private fun DrawScope.drawSkyline(colors: List<Long>, raw: List<Long>, time: Float, cell: Float, night: Float) {
    val w = size.width
    val h = size.height
    val base = backdropBase(cell)
    val lit = Color(raw[4])
    val litGold = Color(0xFFFFEEAA)
    val litCyan = Color(0xFF8CD8F4)
    val beacon = Color(raw[5])
    val share = litShare(night)

    // 1. Samtiger 3-stufiger 1×-Dither-Stadt-Horizont (Tag = Luftdunst, Nacht = City-Glow).
    val hazeDay = longArrayOf(
        BevelPaint.mix(colors[0], 0xFFEAF4FFL, 0.45f),
        BevelPaint.mix(colors[0], 0xFFEAF4FFL, 0.25f),
        colors[0]
    )
    val glowNight = longArrayOf(0xFF4A4274L, 0xFF7C5A82L, 0xFFD49464L)
    val glowBlend = ((night - 0.18f) / 0.55f).coerceIn(0f, 1f)
    val bandH = snap(h * 0.042f, cell).coerceAtLeast(cell * 4f)
    val topBandY = base - bandH * 3f
    val dayAlphas = floatArrayOf(0.08f, 0.12f, 0.16f)
    val nightAlphas = floatArrayOf(0.12f, 0.20f, 0.28f)
    for (b in 0..2) {
        val by = topBandY + b * bandH
        val bh = if (b == 2) (base - by + cell).coerceAtLeast(bandH) else bandH
        val col = Color(BevelPaint.mix(hazeDay[b], glowNight[b], glowBlend))
        val a = dayAlphas[b] + (nightAlphas[b] - dayAlphas[b]) * glowBlend
        drawRect(col, Offset(0f, by), Size(w, bh), alpha = a)
        drawDitherBandEdge(by, col, a, cell)
    }

    // 2. Ferne Silhouette (3. Tiefe): weiche Hochhaus- & Funkturm-Konturen im Dunst.
    val farColor = Color(BevelPaint.mix(colors[0], 0xFFDCE8F4L, 0.28f * (1f - glowBlend)))
    drawTowerRow(
        drift = time * h * 0.0026f, slot = cell * 10f, cell = cell, base = base,
        minH = 0.055f, rangeH = 0.068f, seed = 11,
        body = farColor, shade = Color(colors[0]), windowDay = null,
        lit = lit, litGold = litGold, litCyan = litCyan,
        share = share * 0.25f, beacon = null, time = time, detailTier = 0
    )

    // 3. Mittlere Ebene: Hochhäuser mit gestuften Rücksprüngen (Setbacks).
    val midBody = Color(BevelPaint.mix(colors[0], colors[2], 0.45f))
    val midShade = Color(BevelPaint.mix(colors[0], colors[3], 0.48f))
    drawTowerRow(
        drift = time * h * 0.0046f, slot = cell * 13f, cell = cell, base = base,
        minH = 0.062f, rangeH = 0.064f, seed = 1,
        body = midBody, shade = midShade, windowDay = null,
        lit = lit, litGold = litGold, litCyan = litCyan,
        share = share * 0.55f, beacon = null, time = time, detailTier = 1
    )

    // 4. Nahe Skyline: 4 Dach-Archetypen, gerasterte Glasfenster & Nachtlichter.
    drawTowerRow(
        drift = time * h * 0.0072f, slot = cell * 17f, cell = cell, base = base,
        minH = 0.068f, rangeH = 0.068f, seed = 2,
        body = Color(colors[2]), shade = Color(colors[3]), windowDay = Color(colors[1]),
        lit = lit, litGold = litGold, litCyan = litCyan,
        share = share, beacon = if (night > 0.25f) beacon else null, time = time, detailTier = 2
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
    litGold: Color,
    litCyan: Color,
    share: Float,
    beacon: Color?,
    time: Float,
    detailTier: Int
) {
    val h = size.height
    val shift = floor(drift / slot).toInt()
    val off = (drift - shift * slot).roundToInt().toFloat()
    val slots = (size.width / slot).toInt() + 2
    val cellSize = Size(cell, cell)
    val beaconGlowSize = Size(cell * 3f, cell * 3f)
    val windowSize = Size(cell * 1.4f, cell * 1.6f)
    val roofLit = if (detailTier == 2) Color(BevelPaint.light(body.toArgbLong())) else body
    val dayGlint = Color(0xFFEAF6FF)
    for (i in -1..slots) {
        val n = i + shift
        val bw = snap(slot * (0.60f + 0.34f * hash(n * 5 + seed)), cell)
        val bh = snap(h * (minH + rangeH * hash(n * 5 + seed + 101)), cell)
        val x = i * slot - off + snap((slot - bw) * hash(n * 5 + seed + 202), cell)
        val top = base - bh
        val lip = snap(bw * 0.30f, cell)
        drawRect(body, Offset(x, top), Size(bw - lip, bh))
        drawRect(shade, Offset(x + bw - lip, top), Size(lip, bh))
        // Zarte Brüstungs-Lichtkante auf der nahen Ebene.
        if (detailTier == 2) {
            drawRect(roofLit, Offset(x, top), Size(bw - lip, cell), alpha = 0.72f)
        }

        val archetype = ((n % 4) + 4) % 4
        if (detailTier == 1) {
            // Mittlere Ebene: dezente Setbacks.
            val sbW = snap(bw * 0.62f, cell).coerceAtLeast(cell * 4f)
            val sbX = x + snap((bw - sbW) * 0.4f, cell)
            drawRect(body, Offset(sbX, top - cell * 2.5f), Size(sbW, cell * 2.5f))
            drawRect(shade, Offset(sbX + sbW - cell * 2f, top - cell * 2.5f), Size(cell * 2f, cell * 2.5f))
        } else if (detailTier == 2) {
            when (archetype) {
                0 -> {
                    // Art-Déco-Stufengiebel + hohe Spitze mit Warnlicht.
                    val step1W = snap(bw * 0.66f, cell).coerceAtLeast(cell * 5f)
                    val step1X = x + snap((bw - step1W) * 0.5f, cell)
                    drawRect(body, Offset(step1X, top - cell * 2f), Size(step1W, cell * 2f))
                    drawRect(shade, Offset(step1X + step1W - cell * 2f, top - cell * 2f), Size(cell * 2f, cell * 2f))
                    val step2W = snap(step1W * 0.52f, cell).coerceAtLeast(cell * 3f)
                    val step2X = x + snap((bw - step2W) * 0.5f, cell)
                    drawRect(body, Offset(step2X, top - cell * 4f), Size(step2W, cell * 2f))
                    val ax = step2X + snap(step2W * 0.5f - cell * 0.5f, cell)
                    drawRect(shade, Offset(ax, top - cell * 9f), Size(cell, cell * 5f))
                    if (beacon != null && sin(time * 3f + n) > 0.2f) {
                        drawRect(beacon, Offset(ax, top - cell * 10f), cellSize)
                        drawRect(beacon, Offset(ax - cell, top - cell * 11f), beaconGlowSize, alpha = 0.34f)
                    }
                }
                1 -> {
                    // Klassischer Dach-Wasserturm auf Stelzen + Lüftungskasten.
                    val wtX = x + cell * 2f
                    val wtY = top - cell * 5.5f
                    drawRect(shade, Offset(wtX + cell, top - cell * 2.2f), Size(cell, cell * 2.2f))
                    drawRect(shade, Offset(wtX + cell * 3f, top - cell * 2.2f), Size(cell, cell * 2.2f))
                    drawRect(body, Offset(wtX, wtY), Size(cell * 5f, cell * 3.5f))
                    drawRect(shade, Offset(wtX + cell * 3.5f, wtY), Size(cell * 1.5f, cell * 3.5f))
                    drawRect(roofLit, Offset(wtX, wtY - cell), Size(cell * 5f, cell), alpha = 0.65f)
                    drawRect(shade, Offset(wtX + cell, wtY - cell * 2f), Size(cell * 3f, cell))
                    if (bw >= cell * 12f) {
                        drawRect(shade, Offset(x + bw - cell * 5f, top - cell * 2f), Size(cell * 3f, cell * 2f))
                    }
                }
                2 -> {
                    // Modernes gestuftes Glasdach mit heller Oberkante.
                    val crownW = snap(bw * 0.78f, cell).coerceAtLeast(cell * 5f)
                    val crownX = x + snap((bw - crownW) * 0.25f, cell)
                    drawRect(body, Offset(crownX, top - cell * 2.2f), Size(crownW, cell * 2.2f))
                    drawRect(shade, Offset(crownX + crownW - cell * 2f, top - cell * 2.2f), Size(cell * 2f, cell * 2.2f))
                    drawRect(roofLit, Offset(crownX, top - cell * 2.8f), Size(crownW, cell), alpha = 0.85f)
                    if (share > 0.15f) {
                        drawRect(litCyan, Offset(crownX + cell, top - cell * 1.2f), Size((crownW - cell * 3f).coerceAtLeast(cell * 2f), cell), alpha = share * 0.7f)
                    }
                }
                else -> {
                    // Zwillings-Antennen + beleuchtetes Dach-Schild (Bernstein / Eis-Cyan).
                    val a1 = x + cell * 2f
                    val a2 = x + bw - cell * 4f
                    drawRect(shade, Offset(a1, top - cell * 4.5f), Size(cell, cell * 4.5f))
                    drawRect(shade, Offset(a2, top - cell * 6f), Size(cell, cell * 6f))
                    if (beacon != null && sin(time * 2.6f + n * 1.3f) > 0.3f) {
                        drawRect(beacon, Offset(a2, top - cell * 7f), cellSize)
                        drawRect(beacon, Offset(a2 - cell, top - cell * 8f), beaconGlowSize, alpha = 0.30f)
                    }
                    if (bw >= cell * 10f) {
                        val signW = cell * 5f
                        val signX = x + snap(bw * 0.3f, cell)
                        drawRect(shade, Offset(signX, top - cell * 3f), Size(signW, cell * 2.4f))
                        if (share > 0.1f) {
                            val signCol = if (n % 2 == 0) lit else litCyan
                            drawRect(signCol, Offset(signX + cell * 0.6f, top - cell * 2.4f), Size(signW - cell * 1.2f, cell * 1.2f), alpha = (share * 1.2f).coerceAtMost(0.9f))
                        }
                    }
                }
            }
        }

        // Tag: gerasterte Glasfenster-Etagen mit hellem Himmelsreflex statt Barcode-Streifen.
        if (windowDay != null && share < 0.35f) {
            val dayA = (1f - share / 0.35f).coerceIn(0f, 1f)
            var wy = top + cell * 2.5f
            while (wy + cell * 2f < base - cell * 3f) {
                var wx = x + cell * 2f
                while (wx + cell * 1.6f < x + bw - lip - cell * 0.5f) {
                    drawRect(windowDay, Offset(wx, wy), windowSize, alpha = 0.9f * dayA)
                    drawRect(dayGlint, Offset(wx, wy), Size(cell * 0.8f, cell * 0.7f), alpha = 0.42f * dayA)
                    wx += cell * 2.8f
                }
                wy += cell * 3.4f
            }
        }
        // Nacht: lebendige Mischung aus warmem Gelb, hellem Gold & vereinzeltem Büro-Cyan.
        if (share > 0f) {
            // Dezenter leuchtender Penthouse-Streifen auf den höchsten nahen Türmen.
            if (detailTier == 2 && bh > h * 0.105f) {
                drawRect(litGold, Offset(x + cell * 1.5f, top + cell * 1.4f), Size((bw - lip - cell * 3f).coerceAtLeast(cell * 2f), cell), alpha = share * 0.75f)
            }
            var row = 0
            var wy = top + cell * 3f
            while (wy + cell * 1.6f < base - cell * 3.5f) {
                var col = 0
                var wx = x + cell * 2f
                while (wx + cell * 1.4f < x + bw - cell * 1.5f) {
                    val hVal = hash(n * 977 + row * 31 + col * 7 + seed)
                    if (hVal < share) {
                        val tint = when {
                            hVal < share * 0.18f -> litCyan
                            hVal < share * 0.52f -> litGold
                            else -> lit
                        }
                        val a = if (detailTier == 1) 0.72f else 1f
                        drawRect(tint, Offset(wx, wy), windowSize, alpha = a)
                    }
                    wx += cell * 2.8f
                    col++
                }
                wy += cell * 3.4f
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
    val step = cell * 2f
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

/** Warmes, pulsierendes Magma-Horizontglühen hinter der Vulkankette. */
internal fun DrawScope.drawVolcanoSkyGlow(time: Float, cell: Float, bottomY: Float) {
    val w = size.width
    val pulse = 0.86f + 0.14f * sin(time * 1.8f)
    val crimson = Color(0xFF9C2224)
    val orange = Color(0xFFFF4D1C)
    val amber = Color(0xFFFFAE3A)
    drawRect(crimson, Offset(0f, bottomY - cell * 52f), Size(w, cell * 52f), alpha = 0.24f * pulse)
    drawRect(orange, Offset(0f, bottomY - cell * 28f), Size(w, cell * 28f), alpha = 0.30f * pulse)
    drawRect(amber, Offset(0f, bottomY - cell * 11f), Size(w, cell * 11f), alpha = 0.28f * pulse)
}

/** Dunkle, von unten feurig angestrahlte Aschewolken im Vulkan-Himmel. */
internal fun DrawScope.drawVolcanoAshClouds(time: Float, cell: Float, top: Float, bottom: Float) {
    val w = size.width
    val h = size.height
    val band = (bottom - top).coerceAtLeast(cell * 6f)
    val drift = time * h * 0.005f
    val lap = w * 1.45f
    val darkAsh = Color(0xFF2D1C28)
    val midAsh = Color(0xFF472C38)
    val underLight = Color(0xFFC84624)
    val underGlint = Color(0xFFFF8638)
    val xSeeds = floatArrayOf(0.18f, 0.62f, 1.08f)
    val ySeeds = floatArrayOf(0.28f, 0.56f, 0.34f)
    val scaleSeeds = floatArrayOf(1.0f, 1.25f, 0.90f)
    for (i in xSeeds.indices) {
        val sc = scaleSeeds[i]
        val cx = (((xSeeds[i] * w - drift) % lap + lap) % lap - w * 0.22f).roundToInt().toFloat()
        val cy = (top + band * ySeeds[i]).roundToInt().toFloat()
        val cw = cell * 18f * sc
        val ch = cell * 3.2f * sc
        // Unterseite mit vulkanischem Glut-Widerschein
        drawRect(underLight, Offset(cx, cy + ch), Size(cw, cell * 1.3f * sc), alpha = 0.85f)
        drawRect(underGlint, Offset(cx + cell * 2f * sc, cy + ch + cell * 0.5f * sc), Size(cw - cell * 4f * sc, cell * 0.7f * sc), alpha = 0.80f)
        // Stufiger dunkler Aschewolken-Körper
        drawRect(darkAsh, Offset(cx, cy), Size(cw, ch))
        drawRect(darkAsh, Offset(cx + cell * 2.5f * sc, cy - cell * 2f * sc), Size(cw * 0.70f, cell * 2.2f * sc))
        drawRect(midAsh, Offset(cx + cell * 5f * sc, cy - cell * 3.4f * sc), Size(cw * 0.42f, cell * 1.6f * sc))
        drawRect(midAsh, Offset(cx + cell * 1.5f * sc, cy), Size(cw * 0.62f, cell * 1.5f * sc), alpha = 0.85f)
    }
}

private fun DrawScope.drawVolcanoCone(
    cx: Float,
    base: Float,
    baseW: Float,
    height: Float,
    craterW: Float,
    steps: Int,
    cell: Float,
    lit: Color,
    dark: Color,
    lava: Color,
    lavaBright: Color,
    time: Float,
    phase: Float,
    outline: Boolean,
    plumePuffs: Int,
    dualRivers: Boolean,
    eruptionSparks: Int
) {
    val stepH = height / steps
    val rimY = base - height
    val hotWhite = Color(0xFFFFF4C4)

    // Klobige, aufsteigende Pixel-Rauchfahne direkt aus dem Krater.
    if (plumePuffs > 0) {
        val ashDark = Color(0xFF2F1E28)
        val ashCrown = Color(0xFF4B323E)
        val ashEmber = Color(0xFFB83A22)
        for (p in 0 until plumePuffs) {
            val lift = ((time * 0.14f + p.toFloat() / plumePuffs + phase) % 1f)
            val py = rimY - cell * 3f - lift * cell * 28f
            val px = cx + lift * lift * cell * 18f + sin(time * 0.85f + p * 1.4f + phase * 6f) * cell * (1.2f + lift * 2.5f)
            val pw = craterW * (0.85f + lift * 1.35f)
            val ph = cell * (3.2f + lift * 3.8f)
            val a = (1f - lift * 0.72f).coerceIn(0.22f, 0.94f)
            // Untere Glut-Beleuchtung in der Nähe des Kraters
            if (lift < 0.52f) {
                drawRect(ashEmber, Offset(px - pw * 0.44f, py + ph * 0.25f), Size(pw * 0.88f, cell * 2f), alpha = a * (1f - lift * 1.1f))
            }
            // Drei versetzte Pixel-Wolkenblöcke je Rauchballen (echte Pixel-Art-Plume)
            drawRect(ashDark, Offset(px - pw * 0.50f, py - ph * 0.25f), Size(pw, ph * 0.65f), alpha = a)
            drawRect(ashDark, Offset(px - pw * 0.34f, py - ph * 0.65f), Size(pw * 0.74f, ph * 0.52f), alpha = a)
            drawRect(ashCrown, Offset(px - pw * 0.28f, py - ph * 0.58f), Size(pw * 0.52f, ph * 0.34f), alpha = a * 0.92f)
        }
    }

    // Pulsierender orangefarbener Glut-Schein über der Kratermündung
    val glowPulse = 0.82f + 0.18f * sin(time * 3.2f + phase * 5f)
    drawRect(lava, Offset(cx - craterW * 0.85f, rimY - cell * 6.5f), Size(craterW * 1.70f, cell * 6.5f), alpha = 0.22f * glowPulse)
    drawRect(lavaBright, Offset(cx - craterW * 0.52f, rimY - cell * 3.8f), Size(craterW * 1.04f, cell * 3.8f), alpha = 0.28f * glowPulse)

    // Kontur-Durchgang für die gesamte Vulkansilhouette (ohne interne Fugen).
    if (outline) {
        for (st in 0 until steps) {
            val frac = st.toFloat() / (steps - 1)
            val sw = baseW + (craterW - baseW) * frac
            val sx = cx - sw / 2f
            val sy = base - (st + 1) * stepH
            drawRect(OutlineColor, Offset(sx - cell, sy - cell), Size(sw + cell * 2f, stepH + cell + 1f))
        }
    }

    // Stufiger Obsidian-Kegel
    for (st in 0 until steps) {
        val frac = st.toFloat() / (steps - 1)
        val sw = baseW + (craterW - baseW) * frac
        val sx = cx - sw / 2f
        val sy = base - (st + 1) * stepH
        val litW = sw * 0.54f
        drawRect(lit, Offset(sx, sy), Size(litW, stepH + 1f))
        drawRect(dark, Offset(sx + litW, sy), Size(sw - litW, stepH + 1f))
        // Zarte Lava-Reflexion auf der linken oberen Flanke
        if (st >= steps - 3) {
            drawRect(Color(0xFF7A2A2A), Offset(sx, sy), Size(cell * 1.8f, stepH + 1f), alpha = 0.65f)
        }
    }

    // Haupt-Lavarinnel rechts (breit, organisch im Zickzack, oben mit heißem Gold-Kern)
    for (st in 1 until steps) {
        val progress = (steps - 1 - st).toFloat() / (steps - 2)
        val zig = ((st % 2) * 2 - 1) * cell * 1.15f
        val rx = cx + craterW * 0.14f + progress * baseW * 0.20f + zig
        val ry = base - (st + 1) * stepH
        val rw = cell * (2.6f + progress * 1.4f)
        drawRect(lava, Offset(rx - rw * 0.5f, ry), Size(rw, stepH + cell * 0.6f))
        if (st >= steps / 2) {
            drawRect(lavaBright, Offset(rx - rw * 0.26f, ry), Size(rw * 0.52f, stepH + cell * 0.4f))
        }
        if (st >= steps - 2) {
            drawRect(hotWhite, Offset(rx - rw * 0.12f, ry), Size(rw * 0.24f, stepH * 0.8f))
        }
    }

    // Zweite, schmalere Lavaader auf der linken Flanke des Hauptvulkans
    if (dualRivers) {
        for (st in 2 until steps) {
            val progress = (steps - 1 - st).toFloat() / (steps - 2)
            val zig = (((st + 1) % 2) * 2 - 1) * cell * 0.9f
            val lx = cx - craterW * 0.22f - progress * baseW * 0.24f + zig
            val ly = base - (st + 1) * stepH
            val lw = cell * (1.8f + progress * 0.7f)
            drawRect(lava, Offset(lx - lw * 0.5f, ly), Size(lw, stepH + cell * 0.5f))
            if (st >= steps - 3) {
                drawRect(lavaBright, Offset(lx - lw * 0.25f, ly), Size(lw * 0.5f, stepH * 0.9f))
            }
        }
    }

    // Erhöhte Caldera-Randschultern links & rechts + versenkter glühender Magmasee
    val shoulderW = craterW * 0.24f
    val shoulderH = cell * 2.2f
    if (outline) {
        drawRect(OutlineColor, Offset(cx - craterW * 0.52f - cell, rimY - shoulderH - cell), Size(shoulderW + cell * 2f, shoulderH + cell * 1.5f))
        drawRect(OutlineColor, Offset(cx + craterW * 0.52f - shoulderW - cell, rimY - shoulderH - cell), Size(shoulderW + cell * 2f, shoulderH + cell * 1.5f))
    }
    drawRect(lit, Offset(cx - craterW * 0.52f, rimY - shoulderH), Size(shoulderW, shoulderH + cell * 0.5f))
    drawRect(dark, Offset(cx + craterW * 0.52f - shoulderW, rimY - shoulderH), Size(shoulderW, shoulderH + cell * 0.5f))

    // Glühender Lavasee zwischen den Randschultern
    val lakeW = craterW * 0.62f
    drawRect(lava, Offset(cx - lakeW * 0.5f, rimY - cell * 1.6f), Size(lakeW, cell * 2.2f))
    drawRect(lavaBright, Offset(cx - lakeW * 0.36f, rimY - cell * 1.3f), Size(lakeW * 0.72f, cell * 1.5f), alpha = glowPulse)
    drawRect(hotWhite, Offset(cx - lakeW * 0.20f, rimY - cell * 1.0f), Size(lakeW * 0.40f, cell * 0.9f), alpha = glowPulse)

    // Animierte Lavafontäne / Eruptionsfunken in Parabelbahnen aus dem Krater
    for (s in 0 until eruptionSparks) {
        val p = ((time * (0.48f + (s % 3) * 0.14f) + s.toFloat() / eruptionSparks + phase) % 1f)
        val dir = if (s % 2 == 0) 1f else -1f
        val spread = (0.4f + (s % 3) * 0.35f) * craterW * 0.75f
        val sx = cx + dir * spread * p
        val sy = rimY - cell * 1.6f - sin(p * PI.toFloat()) * cell * (7f + (s % 2) * 3f)
        val sa = (1f - p * 0.75f).coerceIn(0f, 1f)
        val sc = if (s % 2 == 0) lavaBright else lava
        drawRect(sc, Offset(sx - cell * 0.7f, sy - cell * 0.7f), Size(cell * 1.5f, cell * 1.5f), alpha = sa)
        if (p < 0.45f) {
            drawRect(hotWhite, Offset(sx - cell * 0.3f, sy - cell * 0.3f), Size(cell * 0.7f, cell * 0.7f), alpha = sa)
        }
    }
}

private fun DrawScope.drawVolcanoRange(colors: List<Long>, time: Float, cell: Float) {
    val h = size.height
    val w = size.width
    val base = backdropBase(cell)
    val lava = Color(colors[4])
    val lavaBright = Color(colors[5])
    drawVolcanoSkyGlow(time, cell, base)

    // Durchgehende, schroffe Obsidian-Bergkette im Hintergrund für einen geschlossenen Horizont
    drawRidge(time * h * 0.0020f, cell, base, Color(colors[0]), Color(colors[1])) { c ->
        h * (0.055f + 0.018f * abs(sin(c * 0.07f)) + 0.012f * sin(c * 0.19f + 0.6f))
    }

    val lap = w * 1.45f
    val driftFar = time * h * 0.0025f

    // Hero-Hauptvulkan (dominante, unverwechselbare Silhouette links-mittig)
    val heroCx = (((w * 0.62f - driftFar) % lap + lap) % lap - w * 0.22f).roundToInt().toFloat()
    drawVolcanoCone(
        cx = heroCx, base = base, baseW = w * 0.56f, height = snap(h * 0.175f, cell),
        craterW = w * 0.16f, steps = 9, cell = cell,
        lit = Color(colors[2]), dark = Color(colors[3]),
        lava = lava, lavaBright = lavaBright,
        time = time, phase = 0.12f, outline = true,
        plumePuffs = 5, dualRivers = true, eruptionSparks = 6
    )

    // Zweiter aktiver Begleitvulkan rechts im Bild
    val compCx = (((w * 1.18f - driftFar) % lap + lap) % lap - w * 0.22f).roundToInt().toFloat()
    drawVolcanoCone(
        cx = compCx, base = base, baseW = w * 0.40f, height = snap(h * 0.120f, cell),
        craterW = w * 0.12f, steps = 7, cell = cell,
        lit = Color(colors[0]), dark = Color(colors[1]),
        lava = lava, lavaBright = lavaBright,
        time = time, phase = 0.58f, outline = true,
        plumePuffs = 4, dualRivers = false, eruptionSparks = 3
    )
}

// ===== Tiefsee-Riff (TIEFSEE) =====

/** Diagonale Unterwasser-Lichtstrahlen (Caustics) und aufsteigende Bläschen. */
internal fun DrawScope.drawDeepLightShafts(time: Float, cell: Float) {
    val w = size.width
    val h = size.height
    val rayColor = Color(0xFF8CEEFF)
    val raySoft = Color(0xFF56C8E8)
    val bubbleColor = Color(0xFFC8F6FF)
    for (i in 0 until 4) {
        val baseX = w * (0.06f + i * 0.25f) + sin(time * 0.42f + i * 1.7f) * cell * 6f
        val bands = 12
        val stepH = (h * 0.78f) / bands
        val shaftW = cell * (10f + (i % 2) * 4f)
        for (b in 0 until bands) {
            val frac = b.toFloat() / bands
            val rx = baseX + b * cell * 2.6f
            val ry = b * stepH
            val pulse = 0.85f + 0.15f * sin(time * 1.3f + i + b * 0.3f)
            val a = (0.14f * (1f - frac * 0.84f)) * pulse
            drawRect(raySoft, Offset(rx - cell * 2f, ry), Size(shaftW * (1.25f + frac * 0.35f), stepH + 1f), alpha = a * 0.55f)
            drawRect(rayColor, Offset(rx, ry), Size(shaftW * (0.9f + frac * 0.25f), stepH + 1f), alpha = a)
        }
    }
    for (i in 0 until 10) {
        val life = (time * (0.10f + (i % 3) * 0.035f) + worldHash(i * 19 + 3)) % 1f
        val bx = worldHash(i * 17 + 11) * w + sin(time * 1.4f + i) * cell * 2.5f
        val by = h * 0.86f - life * h * 0.82f
        val bs = cell * if (i % 2 == 0) 2.4f else 1.5f
        val ba = (1f - life * 0.5f) * 0.65f
        drawRect(OutlineColor, Offset(bx - cell * 0.5f, by - cell * 0.5f), Size(bs + cell, bs + cell), alpha = ba * 0.55f)
        drawRect(bubbleColor, Offset(bx, by), Size(bs, bs), alpha = ba)
        drawRect(Color.White, Offset(bx, by), Size((bs * 0.45f).coerceAtLeast(1f), (bs * 0.45f).coerceAtLeast(1f)), alpha = ba)
    }
}

private fun DrawScope.drawDeepReef(colors: List<Long>, time: Float, cell: Float) {
    val w = size.width
    val h = size.height
    val base = backdropBase(cell)
    drawDeepLightShafts(time, cell)

    // Schroffe ferne Tiefsee-Grabenwand & Felsenrücken
    drawRidge(time * h * 0.0025f, cell, base, Color(colors[0]), Color(colors[1])) { c ->
        h * (0.115f + 0.032f * abs(sin(c * 0.065f)) + 0.020f * sin(c * 0.17f))
    }

    // Dramatischer versunkener Tiefsee-Felsbogen im Mittelgrund
    val lap = w * 1.6f
    val archDrift = time * h * 0.0038f
    val ax = (((w * 0.72f - archDrift) % lap + lap) % lap - w * 0.25f).roundToInt().toFloat()
    val archSpan = w * 0.34f
    val archH = snap(h * 0.135f, cell)
    val archDark = Color(colors[3])
    val archLit = Color(colors[2])
    // Linker & rechter Pfeiler
    drawRect(archLit, Offset(ax - archSpan * 0.5f, base - archH * 0.78f), Size(archSpan * 0.26f, archH * 0.78f))
    drawRect(archDark, Offset(ax + archSpan * 0.24f, base - archH * 0.84f), Size(archSpan * 0.26f, archH * 0.84f))
    // Stufige Brücke des Felsbogens
    drawRect(archLit, Offset(ax - archSpan * 0.44f, base - archH * 0.92f), Size(archSpan * 0.88f, archH * 0.20f))
    drawRect(archDark, Offset(ax - archSpan * 0.30f, base - archH), Size(archSpan * 0.60f, archH * 0.12f))
    drawRect(Color(colors[4]), Offset(ax - archSpan * 0.32f, base - archH * 0.92f), Size(cell * 2f, cell * 1.4f), alpha = 0.55f)
    drawRect(Color(0xFFFF8AD4), Offset(ax + archSpan * 0.26f, base - archH * 0.84f), Size(cell * 2f, cell * 1.4f), alpha = 0.55f)

    // Nahe zerklüftete Riffkante
    drawRidge(time * h * 0.0065f, cell, base, Color(colors[2]), Color(colors[3])) { c ->
        h * (0.056f + 0.024f * abs(sin(c * 0.11f + 1.2f)) + 0.012f * sin(c * 0.24f))
    }

    // Ferner, sanft wogender Seetang im Hintergrund
    val kelpDrift = time * h * 0.0065f
    val kelpCol = Color(0xFF164A5E)
    for (k in 0 until 8) {
        val kx = ((worldHash(k * 11 + 29) * w - kelpDrift) % w + w) % w
        val segs = 5 + (k % 3)
        for (s in 0 until segs) {
            val sway = sin(time * 1.8f + k * 1.3f + s * 0.55f) * cell * (0.6f + s * 0.35f)
            drawRect(kelpCol, Offset(px(kx + sway), base - cell * (2f + s * 2.4f)), Size(cell * 1.8f, cell * 2.6f), alpha = 0.8f)
        }
    }

    // Pulsierende biolumineszente Riff-Polypen (Cyan & Magenta)
    val glowCyan = Color(colors[4])
    val glowMag = Color(0xFFFF7CD0)
    val drift = time * h * 0.005f
    for (i in 0 until 14) {
        val x = ((worldHash(i * 13 + 7) * w - drift) % w + w) % w
        val y = base - cell * (3.5f + (i % 4) * 3f)
        val a = 0.32f + 0.42f * (0.5f + 0.5f * sin(time * 1.9f + i * 1.4f))
        val col = if (i % 3 == 0) glowMag else glowCyan
        drawRect(col, Offset(x.roundToInt().toFloat() - cell * 0.5f, y - cell * 0.5f), Size(cell * 3f, cell * 3f), alpha = a * 0.32f)
        drawRect(col, Offset(x.roundToInt().toFloat(), y), Size(cell * 1.8f, cell * 1.8f), alpha = a)
    }
}

private fun px(v: Float): Float = v.roundToInt().toFloat()

// ===== Pagoden-Hügel & Mount Fuji (KIRSCHBLUETE) =====

private fun DrawScope.drawPagodaHills(colors: List<Long>, time: Float, cell: Float) {
    val h = size.height
    val w = size.width
    val base = backdropBase(cell)
    val lap = w * 1.5f

    // Ikonischer schneebedeckter Mount Fuji links-mittig (ungeschnitten im Bild)
    val fx = (((w * 0.56f - time * h * 0.0018f) % lap + lap) % lap - w * 0.25f).roundToInt().toFloat()
    val fujiH = snap(h * 0.185f, cell)
    val fujiBaseW = w * 0.62f
    val fujiTopW = w * 0.12f
    val fujiLit = Color(0xFF7E7CB4)
    val fujiDark = Color(0xFF605E96)
    val snowLit = Color(0xFFFFF6FA)
    val snowShade = Color(0xFFDCD6F0)
    val fSteps = 10
    val fStepH = fujiH / fSteps
    for (st in 0 until fSteps) {
        val frac = st.toFloat() / (fSteps - 1)
        val sw = fujiBaseW + (fujiTopW - fujiBaseW) * frac
        val sx = fx - sw / 2f
        val sy = base - (st + 1) * fStepH
        val isSnow = st >= fSteps - 4
        val litCol = if (isSnow) snowLit else fujiLit
        val darkCol = if (isSnow) snowShade else fujiDark
        drawRect(litCol, Offset(sx, sy), Size(sw * 0.56f, fStepH + 1f))
        drawRect(darkCol, Offset(sx + sw * 0.56f, sy), Size(sw * 0.44f, fStepH + 1f))
        if (st == fSteps - 4) {
            // Zarte gezackte Schneegrenze mit Fingern
            drawRect(snowLit, Offset(sx + sw * 0.12f, sy + fStepH - cell * 0.5f), Size(sw * 0.16f, cell * 1.8f))
            drawRect(snowLit, Offset(sx + sw * 0.36f, sy + fStepH - cell * 0.5f), Size(sw * 0.12f, cell * 1.4f))
            drawRect(snowShade, Offset(sx + sw * 0.58f, sy + fStepH - cell * 0.5f), Size(sw * 0.18f, cell * 1.8f))
            drawRect(snowShade, Offset(sx + sw * 0.80f, sy + fStepH - cell * 0.5f), Size(sw * 0.10f, cell * 1.2f))
        }
    }

    // Sanfte rosa-violette Frühlingshügel
    drawRidge(time * h * 0.003f, cell, base, Color(colors[0]), Color(colors[1])) { c ->
        h * (0.088f + 0.025f * sin(c * 0.06f) + 0.012f * sin(c * 0.15f))
    }
    drawRidge(time * h * 0.006f, cell, base, Color(colors[2]), Color(colors[3])) { c ->
        h * (0.048f + 0.016f * sin(c * 0.09f + 1.1f))
    }

    // Ferne Kirschblüten-Kronen entlang des vorderen Hügels
    val groveDrift = time * h * 0.006f
    val blossom = Color(0xFFF28AAE)
    val blossomHi = Color(0xFFFFD0E2)
    val grovePos = floatArrayOf(0.12f, 0.44f, 0.62f, 0.90f)
    for (i in grovePos.indices) {
        val gx = (((grovePos[i] * w - groveDrift) % lap + lap) % lap - w * 0.2f).roundToInt().toFloat()
        val gy = base - snap(h * (0.048f + (i % 2) * 0.010f), cell)
        drawRect(blossom, Offset(gx - cell * 4f, gy - cell * 4f), Size(cell * 8f, cell * 4f))
        drawRect(blossomHi, Offset(gx - cell * 3f, gy - cell * 5f), Size(cell * 5f, cell * 2f))
    }

    // Markante dreistufige Pagode rechts im Ausgleich zu Mount Fuji
    val px = (((w * 0.98f - time * h * 0.004f) % lap + lap) % lap - w * 0.25f).roundToInt().toFloat()
    val roof = Color(colors[5])
    val roofDark = Color(0xFF9C262C)
    val wall = Color(colors[4])
    val hillTop = base - snap(h * 0.048f, cell)
    for (tier in 0 until 3) {
        val tw = cell * (14f - tier * 3.5f)
        val ty = hillTop - cell * (tier * 5.2f + 5.2f)
        // Elfenbeinweiße Wand + warmes Fenster
        drawRect(OutlineColor, Offset(px - tw * 0.34f - cell * 0.6f, ty + cell * 1.8f), Size(tw * 0.68f + cell * 1.2f, cell * 3.4f))
        drawRect(wall, Offset(px - tw * 0.34f, ty + cell * 2f), Size(tw * 0.68f, cell * 3.2f))
        drawRect(Color(0xFFFFD847), Offset(px - cell * 0.7f, ty + cell * 2.8f), Size(cell * 1.4f, cell * 1.4f), alpha = 0.85f)
        // Geschwungenes rotes Dach mit hochgezogenen Ecken
        drawRect(OutlineColor, Offset(px - tw / 2f - cell, ty - cell * 0.6f), Size(tw + cell * 2f, cell * 2.8f))
        drawRect(roof, Offset(px - tw / 2f, ty), Size(tw, cell * 1.8f))
        drawRect(roofDark, Offset(px - tw / 2f, ty + cell * 1.1f), Size(tw, cell * 0.7f))
        drawRect(roof, Offset(px - tw * 0.36f, ty - cell * 0.8f), Size(tw * 0.72f, cell))
        // Aufwärts gebogene Traufspitzen
        drawRect(roof, Offset(px - tw / 2f - cell * 0.8f, ty - cell * 0.7f), Size(cell * 1.2f, cell))
        drawRect(roof, Offset(px + tw / 2f - cell * 0.4f, ty - cell * 0.7f), Size(cell * 1.2f, cell))
    }
    // Goldene Sorin-Spitze
    drawRect(OutlineColor, Offset(px - cell, hillTop - cell * 21f), Size(cell * 2f, cell * 5f))
    drawRect(Color(0xFFFFD847), Offset(px - cell * 0.5f, hillTop - cell * 20.5f), Size(cell, cell * 4.5f))
}

// ===== Polarlicht (POLARLICHT) =====

/**
 * Seidige, fünfschichtige Polarlicht-Vorhänge im oberen Himmel:
 * geschwungene S-Kurven in Smaragd-Mint, Arktis-Cyan, Violett und
 * zarten Magenta-Spitzen, die nach oben weich auslaufen — sauber über
 * dem Spielring gerahmt.
 */
internal fun DrawScope.drawAuroraCurtains(
    colors: List<Long>,
    time: Float,
    cell: Float,
    topY: Float,
    bandHeight: Float
) {
    val w = size.width
    val mint = Color(0xFF4FF5D0)
    val cyan = Color(0xFF64DCFF)
    val violet = Color(0xFF9B7BFF)
    val magenta = Color(0xFFE078FF)
    val colW = (cell * 2f).coerceAtLeast(3f)
    val cols = (w / colW).toInt() + 1

    // Hinterer, weiter Vorhang (Arktis-Cyan -> Violett -> Magenta-Spitzen)
    for (i in 0 until cols) {
        val x = i * colW
        val t = i.toFloat() / cols
        val sCurve = sin(t * PI.toFloat() * 2.1f - time * 0.42f + 0.8f) * 0.16f +
            cos(t * PI.toFloat() * 4.2f + time * 0.28f) * 0.06f
        val shimmer = 0.5f + 0.5f * sin(i * 0.52f + time * 1.15f)
        val archBottom = topY + bandHeight * (0.58f + sCurve)
        val pillarH = bandHeight * (0.42f + 0.22f * shimmer)
        val bH = pillarH / 5f
        val shaftBoost = 0.85f + 0.30f * (0.5f + 0.5f * sin(i * 0.68f - time * 1.4f))
        drawRect(magenta, Offset(x, archBottom - bH * 5f), Size(colW + 0.5f, bH + 0.5f), alpha = (0.06f * shaftBoost).coerceAtMost(0.18f))
        drawRect(violet, Offset(x, archBottom - bH * 4f), Size(colW + 0.5f, bH + 0.5f), alpha = (0.14f * shaftBoost).coerceAtMost(0.28f))
        drawRect(violet, Offset(x, archBottom - bH * 3f), Size(colW + 0.5f, bH + 0.5f), alpha = (0.24f * shaftBoost).coerceAtMost(0.38f))
        drawRect(cyan, Offset(x, archBottom - bH * 2f), Size(colW + 0.5f, bH + 0.5f), alpha = (0.34f * shaftBoost).coerceAtMost(0.48f))
        drawRect(cyan, Offset(x, archBottom - bH), Size(colW + 0.5f, bH + 0.5f), alpha = (0.42f * shaftBoost).coerceAtMost(0.56f))
    }

    // Vorderer, seidiger Hauptvorhang (leuchtendes Smaragd-Mint -> Cyan -> Violett)
    for (i in 0 until cols) {
        val x = i * colW
        val t = i.toFloat() / cols
        val sCurve = sin(t * PI.toFloat() * 2.4f + time * 0.55f) * 0.17f +
            sin(t * PI.toFloat() * 1.1f - time * 0.25f) * 0.08f
        val ray = 0.5f + 0.5f * sin(i * 0.65f + time * 1.4f)
        val archBottom = topY + bandHeight * (0.72f + sCurve)
        val pillarH = bandHeight * (0.46f + 0.24f * ray)
        val bH = pillarH / 5f
        val glow = 0.80f + 0.35f * ray
        drawRect(magenta, Offset(x, archBottom - bH * 5f), Size(colW + 0.5f, bH + 0.5f), alpha = (0.06f * glow).coerceAtMost(0.16f))
        drawRect(violet, Offset(x, archBottom - bH * 4f), Size(colW + 0.5f, bH + 0.5f), alpha = (0.14f * glow).coerceAtMost(0.28f))
        drawRect(cyan, Offset(x, archBottom - bH * 3f), Size(colW + 0.5f, bH + 0.5f), alpha = (0.24f * glow).coerceAtMost(0.40f))
        drawRect(mint, Offset(x, archBottom - bH * 2f), Size(colW + 0.5f, bH + 0.5f), alpha = (0.36f * glow).coerceAtMost(0.54f))
        drawRect(mint, Offset(x, archBottom - bH), Size(colW + 0.5f, bH + 0.5f), alpha = (0.50f * glow).coerceAtMost(0.68f))
        // Zarte leuchtende Unterkante statt hartem Zickzack-Balken
        drawRect(Color(0xFFD8FFF8), Offset(x, archBottom - cell * 1.2f), Size(colW + 0.5f, cell * 1.2f), alpha = 0.42f * glow.coerceAtMost(1.1f))
    }
}

/** Funkelnde Polarsterne (inkl. einzelner Kreuzsterne) und klare silberne Mondsichel. */
internal fun DrawScope.drawPolarSkyDetails(time: Float, cell: Float, skyBandHeight: Float) {
    val w = size.width
    val starColor = Color(0xFFEAF6FF)
    val mintStar = Color(0xFF8CFFEC)
    for (i in 0 until 28) {
        val sx = worldHash(i * 19 + 5) * w
        val sy = worldHash(i * 23 + 11) * skyBandHeight
        val twinkle = 0.45f + 0.55f * sin(time * (1.8f + (i % 4) * 0.6f) + i * 2.1f)
        val col = if (i % 5 == 0) mintStar else starColor
        val px0 = sx.roundToInt().toFloat()
        val py0 = sy.roundToInt().toFloat()
        if (i % 9 == 0) {
            drawRect(col, Offset(px0 - cell, py0), Size(cell * 3f, cell), alpha = twinkle * 0.85f)
            drawRect(col, Offset(px0, py0 - cell), Size(cell, cell * 3f), alpha = twinkle * 0.85f)
            drawRect(Color.White, Offset(px0, py0), Size(cell, cell), alpha = twinkle)
        } else {
            val s = if (i % 7 == 0) cell * 1.5f else cell
            drawRect(col, Offset(px0, py0), Size(s, s), alpha = twinkle)
        }
    }
    // Feine fünfstufige Mondsichel mit sanftem Polarlicht-Hof oben rechts
    val mx = (w * 0.82f).roundToInt().toFloat()
    val my = (skyBandHeight * 0.24f).roundToInt().toFloat()
    val moon = Color(0xFFF0F8FF)
    val glow = Color(0xFF8ED8FF)
    drawRect(glow, Offset(mx - cell * 2f, my - cell * 1.5f), Size(cell * 7f, cell * 8f), alpha = 0.14f)
    drawRect(moon, Offset(mx + cell, my), Size(cell * 2.5f, cell))
    drawRect(moon, Offset(mx, my + cell), Size(cell * 2f, cell))
    drawRect(moon, Offset(mx, my + cell * 2f), Size(cell * 1.5f, cell))
    drawRect(moon, Offset(mx, my + cell * 3f), Size(cell * 2f, cell))
    drawRect(moon, Offset(mx + cell, my + cell * 4f), Size(cell * 2.5f, cell))
}

private fun DrawScope.drawGlacierPeak(
    cx: Float,
    base: Float,
    baseW: Float,
    height: Float,
    steps: Int,
    cell: Float,
    lit: Color,
    dark: Color,
    rimHighlight: Color,
    peakSkew: Float,
    outline: Boolean
) {
    val stepH = height / steps
    if (outline) {
        for (st in 0 until steps) {
            val frac = st.toFloat() / (steps - 1)
            val sw = baseW * (1f - frac * 0.86f)
            val sx = cx - sw * peakSkew
            val sy = base - (st + 1) * stepH
            drawRect(OutlineColor, Offset(sx - cell, sy - cell), Size(sw + cell * 2f, stepH + cell + 1f))
        }
    }
    for (st in 0 until steps) {
        val frac = st.toFloat() / (steps - 1)
        val sw = baseW * (1f - frac * 0.86f)
        val sx = cx - sw * peakSkew
        val sy = base - (st + 1) * stepH
        val litW = sw * 0.56f
        drawRect(lit, Offset(sx, sy), Size(litW, stepH + 1f))
        drawRect(dark, Offset(sx + litW, sy), Size(sw - litW, stepH + 1f))
        // Heller Eis-/Polarlicht-Widerschein auf der linken Schneefacette
        if (st >= steps / 2) {
            drawRect(rimHighlight, Offset(sx, sy), Size((litW * 0.65f).coerceAtLeast(cell), (cell * 1.1f).coerceAtMost(stepH + 1f)), alpha = 0.72f)
        }
    }
}

/**
 * POLARLICHT-Hintergrund: weite, facettierte arktische Fjordberge &
 * Gletscherrücken über einem dunklen Polarfjord mit wogender
 * Polarlicht-Spiegelung.
 */
private fun DrawScope.drawAuroraRange(colors: List<Long>, time: Float, cell: Float) {
    val h = size.height
    val w = size.width
    val base = backdropBase(cell)
    drawPolarSkyDetails(time, cell, h * 0.44f)

    val farLit = Color(colors[0])
    val farDark = Color(colors[1])
    val nearLit = Color(colors[2])
    val nearDark = Color(colors[3])
    val mint = Color(0xFF4FF5D0)
    val cyan = Color(0xFF64DCFF)
    val violet = Color(0xFF9B7BFF)

    // Breiter, dunkler Polarfjord-Streifen am Horizont
    val fjordH = cell * 14f
    val fjordTop = base - fjordH
    drawRect(Color(0xFF0A1934), Offset(0f, fjordTop), Size(w, fjordH))

    // Weite, geschwungene ferne Fjordberge (11–12 Stufen, breite Basis)
    val driftFar = time * h * 0.0022f
    val lap = w * 1.50f
    val farCx = floatArrayOf(0.18f, 0.62f, 1.08f)
    val farW = floatArrayOf(0.46f, 0.52f, 0.44f)
    val farH = floatArrayOf(0.115f, 0.145f, 0.108f)
    val farSkew = floatArrayOf(0.42f, 0.54f, 0.46f)
    for (i in farCx.indices) {
        val cx = (((farCx[i] * w - driftFar) % lap + lap) % lap - w * 0.22f).roundToInt().toFloat()
        drawGlacierPeak(
            cx = cx, base = fjordTop + cell, baseW = w * farW[i], height = snap(h * farH[i], cell),
            steps = 11, cell = cell, lit = farLit, dark = farDark,
            rimHighlight = Color(0xFF8BE2EE), peakSkew = farSkew[i], outline = false
        )
    }

    // Nahe facettierte Gletscherrücken mit Polarlicht-Eisschimmer links
    val driftNear = time * h * 0.0046f
    val nearCx = floatArrayOf(0.30f, 0.84f, 1.32f)
    val nearW = floatArrayOf(0.38f, 0.42f, 0.34f)
    val nearH = floatArrayOf(0.082f, 0.098f, 0.072f)
    val nearSkew = floatArrayOf(0.56f, 0.40f, 0.52f)
    for (i in nearCx.indices) {
        val cx = (((nearCx[i] * w - driftNear) % lap + lap) % lap - w * 0.22f).roundToInt().toFloat()
        drawGlacierPeak(
            cx = cx, base = fjordTop + cell, baseW = w * nearW[i], height = snap(h * nearH[i], cell),
            steps = 10, cell = cell, lit = nearLit, dark = nearDark,
            rimHighlight = Color(0xFFB8F6FF), peakSkew = nearSkew[i], outline = true
        )
    }

    // Sanfte, schimmernde vertikale Polarlicht-Spiegelungen im Fjordwasser
    val reflCols = (w / (cell * 4f)).toInt() + 1
    for (i in 0 until reflCols) {
        val rx = i * cell * 4f + sin(time * 0.8f + i * 0.7f) * cell * 1.5f
        val col = when (i % 3) {
            0 -> mint
            1 -> cyan
            else -> violet
        }
        val wave = 0.5f + 0.5f * sin(time * 1.2f + i * 0.55f)
        drawRect(col, Offset(rx.roundToInt().toFloat(), fjordTop + cell), Size(cell * 2.5f, fjordH - cell * 2f), alpha = 0.08f + 0.10f * wave)
    }
    for (row in 0 until 5) {
        val ry = fjordTop + cell * (1.8f + row * 2.4f)
        for (k in 0 until 8) {
            val rx = (((worldHash(row * 17 + k * 7) * w + sin(time * 0.85f + k + row) * cell * 6f) % w + w) % w)
            val rw = cell * (7f + (k % 3) * 5f)
            val col = when ((k + row) % 3) {
                0 -> mint
                1 -> cyan
                else -> violet
            }
            drawRect(col, Offset(rx.roundToInt().toFloat(), ry), Size(rw, cell), alpha = (0.30f - row * 0.04f).coerceAtLeast(0.10f))
        }
    }
}

// ===== Fabrik (FABRIK) =====

/**
 * Retro-16-Bit-Fabrikhorizont (im Stil des App-Icons): 5-stufiger
 * Dämmerungs-Horizontverlauf von Pflaume zu Pfirsich mit Schachbrett-
 * Pixeldithering, goldene Kreuzsterne im tiefen Abend-Indigo, ein langsam
 * drehendes Riesenzahnrad und zwei Parallax-Ebenen aus Sägezahn-
 * Oberlichtdächern, Zwillingsschornsteinen, Fachwerk-Rohrbrücken und
 * glühenden Schmelzofen-Gittern.
 */
private fun DrawScope.drawFactorySkyline(colors: List<Long>, time: Float, cell: Float) {
    val w = size.width
    val h = size.height
    val base = backdropBase(cell)
    val farColor = Color(colors[0])
    val farShade = Color(colors[1])
    val nearColor = Color(colors[2])
    val windowGlow = Color(colors[3])
    val starGold = Color(0xFFFFE8A8)
    val beaconCoral = Color(0xFFFF7A52)
    val steamTop = Color(0xFFF2D4DC)
    val steamWarm = Color(0xFFF6A472)

    // 5-bandiger 16-Bit-Dämmerungsverlauf am Horizont (oben Pflaume -> unten Pfirsich).
    val bandColors = arrayOf(
        Color(0xFF5C3468), // Pflaume
        Color(0xFF984B78), // Altrosa
        Color(0xFFC86472), // Warmes Pink
        Color(0xFFE88264), // Sonnenuntergangs-Koralle
        Color(0xFFF6A472)  // Pfirsich-Horizontglühen
    )
    val bandAlphas = floatArrayOf(0.16f, 0.24f, 0.34f, 0.42f, 0.50f)
    val bandH = snap(h * 0.064f, cell).coerceAtLeast(cell * 5f)
    val topBandY = base - bandH * bandColors.size
    val dith = cell
    val dithCols = (w / dith).toInt() + 1
    val dithSize = Size(dith, dith)

    for (b in bandColors.indices) {
        val by = topBandY + b * bandH
        val bh = if (b == bandColors.lastIndex) (base - by + cell).coerceAtLeast(bandH) else bandH
        drawRect(bandColors[b], Offset(0f, by), Size(w, bh), alpha = bandAlphas[b])
        // Feine zweireihige 1x-Pixel-Dither-Naht für einen samtigen 16-Bit-Übergang.
        val da0 = bandAlphas[b] * 0.55f
        val da1 = bandAlphas[b] * 0.30f
        for (col in 0 until dithCols) {
            if (col % 2 == 0) {
                drawRect(bandColors[b], Offset(col * dith, by - dith), dithSize, alpha = da0)
            } else {
                drawRect(bandColors[b], Offset(col * dith, by - dith * 2f), dithSize, alpha = da1)
            }
        }
    }

    // Gold-cremefarbene Pixel-Kreuzsterne im oberen Indigo-Himmel (3x3 und 5x5).
    val skyBand = h * 0.34f
    for (i in 0 until 24) {
        val sx = snap(worldHash(i * 17 + 41) * w, cell)
        val sy = snap(worldHash(i * 29 + 13) * skyBand, cell)
        val twinkle = 0.42f + 0.58f * (0.5f + 0.5f * sin(time * (1.25f + (i % 4) * 0.42f) + i * 1.9f))
        when {
            i % 7 == 0 -> {
                // 5x5 großer goldener Kreuzstern
                drawRect(starGold, Offset(sx - cell * 2f, sy), Size(cell * 5f, cell), alpha = twinkle * 0.72f)
                drawRect(starGold, Offset(sx, sy - cell * 2f), Size(cell, cell * 5f), alpha = twinkle * 0.72f)
                drawRect(Color.White, Offset(sx - cell, sy), Size(cell * 3f, cell), alpha = twinkle * 0.88f)
                drawRect(Color.White, Offset(sx, sy - cell), Size(cell, cell * 3f), alpha = twinkle * 0.88f)
            }
            i % 3 == 0 -> {
                // 3x3 kleiner Kreuzstern
                drawRect(starGold, Offset(sx - cell, sy), Size(cell * 3f, cell), alpha = twinkle * 0.78f)
                drawRect(starGold, Offset(sx, sy - cell), Size(cell, cell * 3f), alpha = twinkle * 0.78f)
                drawRect(Color.White, Offset(sx, sy), Size(cell, cell), alpha = twinkle * 0.95f)
            }
            else -> {
                drawRect(starGold, Offset(sx, sy), Size(cell, cell), alpha = twinkle * 0.65f)
            }
        }
    }

    // Langsam drehendes Riesenzahnrad / Schwungrad hinter dem Sägezahn-Dachfirst.
    val gearAngle = time * 0.18f
    val gearLap = w * 1.55f
    val gearCx = (((w * 0.34f - time * h * 0.0018f) % gearLap + gearLap) % gearLap - w * 0.25f).roundToInt().toFloat()
    val gearCy = base - snap(h * 0.072f, cell)
    val gearOuterR = snap(h * 0.078f, cell).coerceAtLeast(cell * 10f)
    val gearRimR = gearOuterR * 0.80f
    val gearBlock = (cell * 2f)
    val toothSize = Size(gearBlock * 2.4f, gearBlock * 2.4f)
    val gearSilhouette = Color(0xFF282E4C)
    val gearRimLit = Color(0xFF424E72)
    // 8 rotierende Zahnradzähne
    for (t in 0 until 8) {
        val a = gearAngle + t * (PI.toFloat() / 4f)
        val tx = snap(gearCx + cos(a) * gearOuterR - toothSize.width * 0.5f, cell)
        val ty = snap(gearCy + sin(a) * gearOuterR - toothSize.height * 0.5f, cell)
        drawRect(gearSilhouette, Offset(tx, ty), toothSize)
        drawRect(gearRimLit, Offset(tx, ty), Size(toothSize.width, cell), alpha = 0.75f)
    }
    // Zahnradkranz
    for (seg in 0 until 24) {
        val a = gearAngle + seg * (2f * PI.toFloat() / 24f)
        val rx = snap(gearCx + cos(a) * gearRimR - gearBlock, cell)
        val ry = snap(gearCy + sin(a) * gearRimR - gearBlock, cell)
        drawRect(gearSilhouette, Offset(rx, ry), Size(gearBlock * 2f, gearBlock * 2f))
    }
    // 4 rotierende Speichen
    for (sp in 0 until 4) {
        val a = gearAngle + sp * (PI.toFloat() * 0.5f)
        for (step in 1..4) {
            val sr = gearRimR * (step / 4.5f)
            val sx = snap(gearCx + cos(a) * sr - cell, cell)
            val sy = snap(gearCy + sin(a) * sr - cell, cell)
            drawRect(gearSilhouette, Offset(sx, sy), Size(cell * 2.2f, cell * 2.2f))
        }
    }
    // Nabe mit warmem Kantenlicht
    drawRect(gearSilhouette, Offset(gearCx - cell * 3f, gearCy - cell * 3f), Size(cell * 6f, cell * 6f))
    drawRect(gearRimLit, Offset(gearCx - cell * 2f, gearCy - cell * 2f), Size(cell * 4f, cell * 2f))

    // Ferne Sägezahn-Dachlinie + hohe Schornsteine.
    val farDrift = time * h * 0.003f
    drawRidge(farDrift, cell, base, farColor, farShade) { c ->
        val tile = ((c % 18) + 18) % 18
        val saw = if (tile < 10) tile * 0.0045f else 0.006f
        val chimney = if (((c / 18) % 4 + 4) % 4 == 1 && tile in 12..14) 0.056f else 0f
        h * (0.068f + saw + chimney)
    }

    // Nahe Fabrikblöcke mit Sägezahn-Oberlichtern, Zwillings-Schornsteinen,
    // Fachwerk-Rohrbrücken, blinkenden Warnleuchten und warmen Schmelzofen-Gittern.
    val nearDrift = time * h * 0.007f
    val spacing = w * 0.42f
    var count = 4
    while (count * spacing < w + spacing * 2f) count += 4
    val total = count * spacing
    for (k in 0 until count) {
        val x = (((k * spacing - nearDrift) % total + total) % total - spacing).roundToInt().toFloat()
        val bw = snap(w * (0.22f + (k % 2) * 0.05f), cell)
        val bh = snap(h * (0.050f + (k % 3) * 0.015f), cell)
        val top = base - bh

        // Verbindende Stahl-Rohrbrücke mit diagonalen Fachwerkstreben.
        val bridgeY = base - snap(bh * 0.64f, cell)
        val bridgeLen = spacing - bw + cell * 2f
        val bridgeX = x + bw - cell
        drawRect(OutlineColor, Offset(bridgeX, bridgeY - cell), Size(bridgeLen, cell * 4.5f))
        drawRect(farShade, Offset(bridgeX, bridgeY), Size(bridgeLen, cell * 2.6f))
        drawRect(farColor, Offset(bridgeX, bridgeY), Size(bridgeLen, cell))
        var trussX = bridgeX + cell * 2f
        while (trussX + cell * 4f < bridgeX + bridgeLen) {
            drawRect(farColor, Offset(trussX, bridgeY + cell * 2.2f), Size(cell, cell * 2.2f))
            drawRect(farShade, Offset(trussX + cell, bridgeY + cell * 1.6f), Size(cell, cell))
            drawRect(farShade, Offset(trussX + cell * 2f, bridgeY + cell * 0.8f), Size(cell, cell))
            trussX += cell * 5f
        }

        // Schräge Sägezahn-Oberlichtdächer mit warm glühenden Bernsteinglas-Streifen.
        val toothW = cell * 6f
        var tx = x
        while (tx + toothW <= x + bw) {
            val peakH = cell * 3.2f
            drawRect(OutlineColor, Offset(tx - cell, top - peakH - cell), Size(cell * 4.5f, peakH + cell))
            drawRect(nearColor, Offset(tx, top - peakH), Size(cell * 3f, peakH))
            drawRect(farColor, Offset(tx, top - peakH * 0.55f), Size(cell * 5f, peakH * 0.55f))
            // Leuchtendes schräges Oberlicht-Paneel
            drawRect(windowGlow, Offset(tx + cell * 0.6f, top - peakH + cell * 0.7f), Size(cell * 1.4f, cell * 2.0f), alpha = 0.82f)
            tx += toothW
        }

        // Hauptkörper + Kontur + rechte Schattenseite.
        drawRect(OutlineColor, Offset(x - cell, top - cell), Size(bw + cell * 2f, bh + cell))
        drawRect(nearColor, Offset(x, top), Size(bw, bh))
        val shadeX = x + snap(bw * 0.72f, cell)
        drawRect(farShade, Offset(shadeX, top), Size(bw - snap(bw * 0.72f, cell), bh))
        drawRect(farColor, Offset(x, top), Size(bw, cell))

        // Zwillings-Schornsteine auf jedem zweiten Block, sonst hoher Einzelschlot.
        val stackPositions = if (k % 2 == 0) {
            floatArrayOf(0.14f, 0.34f)
        } else {
            floatArrayOf(0.68f)
        }
        val stackHeights = if (k % 2 == 0) {
            floatArrayOf(h * 0.068f, h * 0.054f)
        } else {
            floatArrayOf(h * 0.062f)
        }
        for (si in stackPositions.indices) {
            val stackX = x + snap(bw * stackPositions[si], cell)
            val stackH = snap(stackHeights[si], cell)
            val stackTop = top - stackH
            // Schlotkörper mit ausgestellter Kragenkante
            drawRect(OutlineColor, Offset(stackX - cell, stackTop - cell), Size(cell * 5f, stackH + cell))
            drawRect(nearColor, Offset(stackX, stackTop), Size(cell * 3f, stackH))
            drawRect(farColor, Offset(stackX, stackTop), Size(cell, stackH))
            // Ausgestellter Randkragen + Warnband
            drawRect(OutlineColor, Offset(stackX - cell * 1.5f, stackTop - cell), Size(cell * 6f, cell * 2.2f))
            drawRect(farColor, Offset(stackX - cell * 0.5f, stackTop), Size(cell * 4f, cell))
            drawRect(beaconCoral, Offset(stackX, stackTop + cell * 2.5f), Size(cell * 3f, cell), alpha = 0.72f)
            // Blinkendes Bernstein-/Korallen-Warnlicht am hohen Schornstein
            if (si == 0) {
                val blink = 0.35f + 0.65f * (0.5f + 0.5f * sin(time * 3.2f + k * 1.7f))
                drawRect(beaconCoral, Offset(stackX + cell * 1.5f, stackTop - cell * 2f), Size(cell, cell), alpha = blink)
                drawRect(beaconCoral, Offset(stackX + cell * 0.5f, stackTop - cell * 3f), Size(cell * 3f, cell * 3f), alpha = blink * 0.25f)
            }
            // Weiche, organische zweistufige Pixel-Dampfwölkchen.
            for (pf in 0 until 3) {
                val cycle = ((time * 0.34f + k * 0.29f + si * 0.17f + pf / 3f) % 1f)
                val puffLift = cycle * cell * 14f
                val puffDrift = -cycle * cell * 8f
                val puffA = (1f - cycle * 0.85f) * 0.30f
                val pw = cell * (2.6f + cycle * 4.0f)
                val ph = cell * (1.4f + cycle * 1.6f)
                val py = stackTop - cell * 3.4f - puffLift
                val px = stackX + puffDrift
                val crownW = (pw * 0.55f).coerceAtLeast(cell * 1.6f)
                drawRect(steamWarm, Offset(px, py + ph * 0.45f), Size(pw, ph * 0.55f), alpha = puffA)
                drawRect(steamTop, Offset(px + (pw - crownW) * 0.5f, py), Size(crownW, ph * 0.62f), alpha = puffA * 0.82f)
            }
        }

        // Warme Bernstein-Fensterreihe.
        val winSize = Size(cell * 2f, cell * 2f)
        var wx = x + cell * 2f
        val wy = top + cell * 3f
        var idx = 0
        while (wx + cell * 2f < x + bw - cell * 2f && wy + cell * 2f < base - cell * 4f) {
            if ((idx + k) % 3 != 1) {
                drawRect(windowGlow, Offset(wx, wy), winSize, alpha = 0.88f)
                drawRect(Color(0xFFFFE29A), Offset(wx, wy), Size(cell, cell), alpha = 0.85f)
            }
            wx += cell * 4f
            idx++
        }

        // Warmes Schmelzofen-Gitterglühen nahe der Bodenlinie.
        val furnacePulse = 0.72f + 0.28f * sin(time * 2.1f + k * 1.3f)
        val fgW = cell * 5f
        val fgH = cell * 3.2f
        val fgX = x + snap(bw * 0.36f, cell)
        val fgY = base - fgH - cell * 0.6f
        if (fgX + fgW < shadeX - cell) {
            drawRect(OutlineColor, Offset(fgX - cell * 0.6f, fgY - cell * 0.6f), Size(fgW + cell * 1.2f, fgH + cell * 0.8f))
            drawRect(Color(0xFFFF7A36), Offset(fgX, fgY), Size(fgW, fgH), alpha = 0.78f * furnacePulse)
            drawRect(Color(0xFFFFC866), Offset(fgX + cell * 0.5f, fgY + cell), Size(fgW - cell, fgH * 0.45f), alpha = 0.82f * furnacePulse)
            // Vertikale dunkle Gitterstäbe
            drawRect(OutlineColor, Offset(fgX + cell * 1.2f, fgY), Size(cell * 0.7f, fgH))
            drawRect(OutlineColor, Offset(fgX + cell * 3.0f, fgY), Size(cell * 0.7f, fgH))
        }
    }
}
