package de.robinrehbein.punkt.ui.world

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import de.robinrehbein.punkt.game.Ground
import de.robinrehbein.punkt.game.GroundPaint
import de.robinrehbein.punkt.game.GroundStyle
import de.robinrehbein.punkt.game.PropSprites
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

// Die Böden der Welten (Bevel-Look, docs/bevel-look.md Abschnitt 0
// Punkt 7). Welches Muster eine Welt trägt, sagt Ground.style in :core;
// die Farben kommen aus Ground und GroundPaint. Hier steht nur, wo die
// Rechtecke liegen — keine Kulisse braucht einen Sonderfall.
//
// Für alle Stile gilt: Die Bodenkante [top] (ScenePaint.groundY) bleibt,
// wo sie ist. Requisiten stehen darauf und die Tod-Animation landet dort;
// Dünen und Wellenkämme dürfen darüber hinausragen, die Linie selbst
// verschiebt kein Muster. Der Boden ist statisch, ohne Animation.

/** Zeichnet den Boden unterhalb von [top] im Muster von [Ground.style]. */
internal fun DrawScope.drawGroundStyle(cell: Float, top: Float, ground: Ground) {
    when (ground.style) {
        GroundStyle.NARBE -> drawTurfGround(cell, top, ground)
        GroundStyle.DUENE -> drawDuneGround(cell, top, ground)
        GroundStyle.WELLEN -> drawWaveGround(cell, top, ground)
        GroundStyle.SCHNEE -> drawSnowGround(cell, top, ground)
        GroundStyle.BORDSTEIN -> drawCurbGround(cell, top, ground)
        GroundStyle.BASALT -> drawBasaltGround(cell, top, ground)
        GroundStyle.KORALLEN -> drawCoralGround(cell, top, ground)
        GroundStyle.STEINPFAD -> drawStonePathGround(cell, top, ground)
        GroundStyle.PERMAFROST -> drawPermafrostGround(cell, top, ground)
        GroundStyle.ROHRBODEN -> drawPipeDeckGround(cell, top, ground)
    }
}

/** Auf das Raster der Zelle abrunden, damit Muster nie zwischen Pixeln liegen. */
private fun snap(v: Float, c: Float): Float = floor(v / c) * c

/** Höhe eines Bodenstreifens ab [bandTop], nie negativ und sicher bei NaN/Infinity. */
internal fun groundBandHeight(canvasHeight: Float, bandTop: Float): Float {
    if (!canvasHeight.isFinite() || !bandTop.isFinite()) return 0f
    return (canvasHeight - bandTop).coerceAtLeast(0f)
}

/** Y-Lage eines Kiesels im Wiesenboden; `null`, wenn unter der Narbe kein Platz bleibt. */
internal fun turfPebbleY(top: Float, canvasHeight: Float, cell: Float, index: Int): Float? {
    if (!top.isFinite() || !canvasHeight.isFinite() || !cell.isFinite() || cell <= 0f) return null
    val minY = top + cell * 11f
    if (canvasHeight <= minY) return null
    val span = (canvasHeight - top - cell * 14f).coerceAtLeast(0f)
    return snap(minY + ((index * 0.37f) % 1f) * span, cell)
}

/**
 * WIESE: Grasnarbe als Bevel-Kacheln im Wechsel hell/dunkel, darunter
 * Sand mit Schattenband und ein paar Kieseln. Die Kacheln bekommen nur
 * eine halbe Zelle Kante und einen weichen Schatten (GroundPaint.turfShade):
 * Sie sind nur vier Zellen hoch, eine volle Kante machte ein Gitter daraus.
 */
private fun DrawScope.drawTurfGround(c: Float, top: Float, ground: Ground) {
    val w = size.width
    val h = size.height
    val groundH = groundBandHeight(h, top)
    if (groundH > 0f) drawRect(Color(ground.sand), Offset(0f, top), Size(w, groundH))
    drawRect(Color(ground.sandShade), Offset(0f, top + c * 8), Size(w, c * 2))

    // Kiesel: ein Lichtpixel über einem flachen Zweierstein. Die Plätze
    // folgen dem goldenen Schnitt, damit sie nicht in Reihe stehen.
    val pebbleLight = Color(GroundPaint.PEBBLE_LIGHT)
    val pebbleDark = Color(GroundPaint.PEBBLE_DARK)
    val cellSize = Size(c, c)
    val pebbleDarkSize = Size(c * 2f, c)
    for (i in 0 until 14) {
        val x = snap(((i * 0.618f) % 1f) * w, c)
        val y = turfPebbleY(top, h, c, i) ?: break
        drawRect(pebbleLight, Offset(x, y - c), cellSize)
        drawRect(pebbleDark, Offset(x, y), pebbleDarkSize)
    }

    val toothW = c * 5f
    val toothSize = Size(toothW, c * 4f)
    val turfLight = Color(ground.turfLight)
    val turfDark = Color(ground.turfDark)
    val lightEdgeLight = bevelLight(ground.turfLight)
    val lightEdgeDark = turfShadeColor(ground.turfLight)
    val darkEdgeLight = bevelLight(ground.turfDark)
    val darkEdgeDark = turfShadeColor(ground.turfDark)
    var x = 0f
    var k = 0
    while (x < w) {
        val even = k % 2 == 0
        val edgeLight = if (even) lightEdgeLight else darkEdgeLight
        val edgeDark = if (even) lightEdgeDark else darkEdgeDark
        bevelRect(
            if (even) turfLight else turfDark,
            Offset(x, top),
            toothSize,
            c * 0.5f,
            edgeLight,
            edgeDark
        )
        x += toothW
        k++
    }
    // Unterkante der Narbe im Kantengrün der Zone: Die Wiese ist die
    // einzige Welt, deren Boden grün sein darf (LEGACY_ZONE_GREENS).
    drawRect(GrassEdge, Offset(0f, top + c * 4), Size(w, c))
    drawRect(OutlineColor, Offset(0f, top - c), Size(w, c))
}

private object TurfShadePalette {
    val keys: LongArray
    val shades: LongArray

    init {
        val unique = HashSet<Long>(16)
        for (sceneId in SceneId.entries) {
            ScenePaint.of(sceneId).ground?.let { ground ->
                unique.add(ground.turfLight)
                unique.add(ground.turfDark)
            }
        }
        keys = unique.toLongArray().also { it.sort() }
        shades = LongArray(keys.size) { GroundPaint.turfShade(keys[it]) }
    }
}

private fun turfShadeColor(argb: Long): Color {
    val keys = TurfShadePalette.keys
    var lo = 0
    var hi = keys.size - 1
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        val v = keys[mid]
        when {
            v < argb -> lo = mid + 1
            v > argb -> hi = mid - 1
            else -> return Color(TurfShadePalette.shades[mid])
        }
    }
    return Color(GroundPaint.turfShade(argb))
}

private val DunePebbleLight = Color(GroundPaint.DUNE_PEBBLE_LIGHT)
private val DunePebbleBody = Color(GroundPaint.DUNE_PEBBLE_BODY)
private val DunePebbleDark = Color(GroundPaint.DUNE_PEBBLE_DARK)

private fun DrawScope.drawDunePebble(x: Float, y: Float, u: Float) {
    val rows = PropSprites.DUNE_PEBBLE
    val cellSize = Size(u, u)
    for (r in rows.indices) {
        val row = rows[r]
        for (k in row.indices) {
            val col = when (row[k]) {
                'O' -> OutlineColor
                'L' -> DunePebbleLight
                'B' -> DunePebbleBody
                'D' -> DunePebbleDark
                else -> continue
            }
            drawRect(col, Offset(x + k * u, y + r * u), cellSize)
        }
    }
}

/**
 * Plätze der Wüstenkiesel: Anteil der Breite ([DunePebbleX]) und Zellen
 * unter der Bodenkante ([DunePebbleY]), Stelle für Stelle. Zwei Arrays
 * statt einer Liste von Paaren: kein Iterator und kein Auspacken
 * geboxter Zahlen in jedem Frame.
 */
private val DunePebbleX = floatArrayOf(0.16f, 0.2f, 0.53f, 0.82f)
private val DunePebbleY = intArrayOf(6, 7, 6, 7)

/**
 * WÜSTE: drei Sandsteinschichten mit versetzten Fugen, Unterkanten-
 * Schatten und feinen Wind-Rippeln; darüber eine plastische 2-stufige
 * Dünenkante mit hellem Kamm und dezentem Talschatten.
 */
private fun DrawScope.drawDuneGround(c: Float, top: Float, ground: Ground) {
    val w = size.width
    val h = size.height
    val groundH = groundBandHeight(h, top)
    if (groundH > 0f) drawRect(Color(ground.sand), Offset(0f, top), Size(w, groundH))
    val joint = Color(GroundPaint.SANDSTONE_JOINT)
    val bandSize = Size(w, c * 4f)
    val bandLightSize = Size(w, c)
    val jointSize = Size(c, c * 3f)
    val rippleLight = Color(GroundPaint.DUNE_CREST)
    val rippleShade = Color(ground.sandShade)
    for (i in GroundPaint.SANDSTONE_BANDS.indices) {
        val y = top + c * (8 + i * 8)
        drawRect(Color(GroundPaint.SANDSTONE_BANDS[i]), Offset(0f, y), bandSize)
        drawRect(Color(GroundPaint.SANDSTONE_BAND_LIGHTS[i]), Offset(0f, y), bandLightSize)
        // Zarter Unterkanten-Schatten unter jeder Sandsteinschicht.
        drawRect(joint, Offset(0f, y + c * 4f), Size(w, c * 0.6f), alpha = 0.25f)
        // Fugen je Schicht versetzt, sonst stünden sie als Säulen übereinander.
        var fx = (i * 7 % 11) * c
        while (fx < w) {
            drawRect(joint, Offset(fx, y + c), jointSize)
            drawRect(Color(GroundPaint.SANDSTONE_BAND_LIGHTS[i]), Offset(fx + c, y + c), Size(c * 0.6f, c * 2.5f), alpha = 0.45f)
            fx += c * 23
        }
        // Feine Wind-Rippeln im Sand zwischen den Schichten.
        var rx = ((i * 11 + 5) % 17) * c
        while (rx < w) {
            val rw = c * (2f + ((rx / c).toInt() + i) % 3)
            drawRect(rippleLight, Offset(rx, y - c * 2.5f), Size(rw, c * 0.8f), alpha = 0.55f)
            drawRect(rippleShade, Offset(rx + c, y - c * 1.7f), Size(rw, c * 0.8f), alpha = 0.45f)
            rx += c * 18
        }
    }

    // 2-stufige sonnenbeschienene Dünenkante mit Talschatten.
    val crest = Color(GroundPaint.DUNE_CREST)
    val dune = Color(ground.turfLight)
    val trough = Color(ground.turfDark)
    val cellSize = Size(c, c)
    var x = 0f
    while (x < w) {
        val wave = sin(x / (c * 9f))
        val hh = snap(c * (2.2f + 2f * wave), c)
        drawRect(OutlineColor, Offset(x, top - hh - c), cellSize)
        drawRect(crest, Offset(x, top - hh), cellSize)
        drawRect(dune, Offset(x, top - hh + c), Size(c, hh + c * 3))
        if (wave < -0.15f) {
            drawRect(trough, Offset(x, top + c * 2.6f), Size(c, c * 1.4f), alpha = 0.45f)
        } else if (wave > 0.45f) {
            drawRect(crest, Offset(x, top - hh + c), Size(c, c * 0.8f), alpha = 0.55f)
        }
        x += c
    }
    drawRect(Color(ground.sandShade), Offset(0f, top + c * 4), Size(w, c))

    for (i in DunePebbleX.indices) {
        drawDunePebble(snap(DunePebbleX[i] * w, c), top + c * DunePebbleY[i], c)
    }
}

/** Luftblasen im MEER: Anteil der Breite und Zellen unter der Bodenkante, wie [DunePebbleX]. */
internal val WAVE_BUBBLE_OFFSETS: IntArray = buildList {
    for (yy in -2..2) {
        for (xx in -2..2) {
            val d = hypot(xx.toFloat(), yy.toFloat())
            if (d in 1.5f..2.4f) {
                add(xx)
                add(yy)
            }
        }
    }
}.toIntArray()

private val BubbleX = floatArrayOf(0.13f, 0.33f, 0.57f, 0.78f)
private val BubbleY = intArrayOf(25, 13, 28, 16)

/**
 * MEER: Wellenkämme mit Schaum, die bis drei Zellen über die Bodenkante
 * reichen, darunter Wasser in drei Stufen und Luftblasen als runde Ringe
 * mit Glanzpixel und kleiner Begleitblase. Einzelne Pixel wirkten hier
 * wie Kratzer, deshalb nur Ringe und 2×2-Blasen.
 */
private fun DrawScope.drawWaveGround(c: Float, top: Float, ground: Ground) {
    val w = size.width
    val h = size.height
    val waterMid = Color(GroundPaint.WATER_MID)
    val crest = Color(ground.turfDark)
    val spray = Color(ground.turfLight)
    val foam = Color(GroundPaint.FOAM)
    val groundH = groundBandHeight(h, top)
    if (groundH > 0f) drawRect(Color(ground.sand), Offset(0f, top), Size(w, groundH))
    val midTop = top + c * 12f
    val midH = minOf(c * 9f, groundBandHeight(h, midTop))
    if (midH > 0f) drawRect(waterMid, Offset(0f, midTop), Size(w, midH))
    val deepTop = top + c * 21f
    val deepH = groundBandHeight(h, deepTop)
    if (deepH > 0f) drawRect(Color(ground.sandShade), Offset(0f, deepTop), Size(w, deepH))
    drawRect(OutlineColor, Offset(0f, top - c), Size(w, c))
    val crestBodySize = Size(c * 12f, c * 4f)
    val outlineTopSize = Size(c * 6f, c)
    val cellSize = Size(c, c)
    val crestTopSize = Size(c * 6f, c * 2f)
    val foamSize = Size(c * 4f, c)
    val spraySize = Size(c * 2f, c)
    val bubbleCompanionSize = Size(c * 2f, c * 2f)
    var x = 0f
    while (x < w) {
        drawRect(crest, Offset(x, top), crestBodySize)
        drawRect(OutlineColor, Offset(x + c * 2, top - c * 3), outlineTopSize)
        drawRect(OutlineColor, Offset(x + c, top - c * 2), cellSize)
        drawRect(OutlineColor, Offset(x + c * 8, top - c * 2), cellSize)
        drawRect(crest, Offset(x + c * 2, top - c * 2), crestTopSize)
        drawRect(foam, Offset(x + c * 3, top - c * 2), foamSize)
        drawRect(spray, Offset(x + c * 2, top), spraySize)
        x += c * 12
    }
    drawRect(waterMid, Offset(0f, top + c * 4), Size(w, c))

    for (i in BubbleX.indices) {
        val bx = snap(BubbleX[i] * w, c)
        val by = top + c * BubbleY[i]
        var idx = 0
        while (idx < WAVE_BUBBLE_OFFSETS.size) {
            val xx = WAVE_BUBBLE_OFFSETS[idx]
            val yy = WAVE_BUBBLE_OFFSETS[idx + 1]
            drawRect(spray, Offset(bx + xx * c, by + yy * c), cellSize)
            idx += 2
        }
        drawRect(foam, Offset(bx - c, by - c), cellSize)
        drawRect(spray, Offset(bx + c * 4, by - c * 6), bubbleCompanionSize)
    }
}

/**
 * BERG: Felsmauer aus bevelten Blöcken, jede Reihe versetzt und mit
 * wechselnden Breiten, darüber eine Schneedecke mit Eiszapfen. Die Fugen
 * sind die dunkle Fläche hinter den Blöcken.
 */
private fun DrawScope.drawSnowGround(c: Float, top: Float, ground: Ground) {
    val w = size.width
    val h = size.height
    val rock = Color(GroundPaint.ROCK)
    val rockLight = Color(GroundPaint.ROCK_LIGHT)
    val rockDark = Color(GroundPaint.ROCK_DARK)
    val groundH = groundBandHeight(h, top)
    if (groundH > 0f) drawRect(Color(GroundPaint.ROCK_JOINT), Offset(0f, top), Size(w, groundH))
    var y = top + c * 6
    var row = 0
    while (y < h) {
        var x = -((row * 5) % 8) * c
        var n = 0
        while (x < w) {
            val bw = c * (9 + (n * 7 + row * 3) % 7)
            bevelRect(rock, Offset(x + c, y + c), Size(bw - c, c * 6), c, rockLight, rockDark)
            x += bw
            n++
        }
        y += c * 8
        row++
    }
    val snowShade = Color(ground.sandShade)
    drawRect(OutlineColor, Offset(0f, top - c), Size(w, c))
    drawRect(Color(ground.sand), Offset(0f, top), Size(w, c * 5))
    drawRect(Color(GroundPaint.SNOW_TOP), Offset(0f, top), Size(w, c))
    drawRect(snowShade, Offset(0f, top + c * 4), Size(w, c))
    // Eiszapfen: zwei Zellen breit, zwei bis vier lang, mit dunkler Spitze.
    val tip = Color(ground.turfDark)
    val cellSize = Size(c, c)
    var x = c * 3
    while (x < w) {
        val ln = 2 + ((x / c).toInt() * 7) % 3
        drawRect(snowShade, Offset(x, top + c * 5), Size(c * 2, c * ln))
        drawRect(tip, Offset(x, top + c * (5 + ln)), cellSize)
        x += c * 9
    }
}

/**
 * STADT: Bordsteine als bevelte Platten mit Lichtreflex und tiefer
 * Rinnstein-Fuge; darunter Asphalt mit dezenten Reifenspuren und Körnung,
 * plastischer gelber Mittellinie, weißer Seitenlinie und beveltem Gully.
 */
private fun DrawScope.drawCurbGround(c: Float, top: Float, ground: Ground) {
    val w = size.width
    val h = size.height
    val shade = Color(ground.sandShade)
    val curb = Color(ground.turfLight)
    val curbLight = Color(GroundPaint.CURB_LIGHT)
    val curbDark = Color(ground.turfDark)
    val groundH = groundBandHeight(h, top)
    if (groundH > 0f) drawRect(Color(ground.sand), Offset(0f, top), Size(w, groundH))
    // Dezente abgedunkelte Fahrspur-/Reifenspur-Bänder im Asphalt.
    drawRect(shade, Offset(0f, top + c * 11), Size(w, c * 3), alpha = 0.28f)
    drawRect(shade, Offset(0f, top + c * 20), Size(w, c * 3), alpha = 0.32f)
    // Feine Asphalt-Körnung (unaufdringliche 1-Zellen-Sprenkel).
    var gxGrain = c * 3
    var gIdx = 0
    while (gxGrain < w) {
        val gyOff = 8 + (gIdx * 7) % 16
        val col = if (gIdx % 3 == 0) curbDark else shade
        drawRect(col, Offset(gxGrain, top + c * gyOff), Size(c * 1.4f, c * 0.8f), alpha = if (gIdx % 3 == 0) 0.16f else 0.32f)
        gxGrain += c * 11
        gIdx++
    }
    // Bordsteine mit Lichtreflex & Rinnstein-Fuge.
    drawRect(OutlineColor, Offset(0f, top - c), Size(w, c))
    val curbSize = Size(c * 14f, c * 5f)
    val jointSize = Size(c, c * 5f)
    var x = 0f
    while (x < w) {
        bevelRect(curb, Offset(x, top), curbSize, c, curbLight, curbDark)
        drawRect(Color.White, Offset(x + c, top), Size(c * 5f, c * 0.7f), alpha = 0.24f)
        drawRect(OutlineColor, Offset(x + c * 14, top), jointSize)
        x += c * 15
    }
    drawRect(OutlineColor, Offset(0f, top + c * 5), Size(w, c * 0.7f), alpha = 0.55f)
    drawRect(shade, Offset(0f, top + c * 5.7f), Size(w, c * 1.3f))
    // Plastische gelbe Mittellinie mit Lichtkante & leichtem Schatten darunter.
    val line = Color(GroundPaint.CENTER_LINE)
    val lineLight = Color(GroundPaint.CENTER_LINE_LIGHT)
    val lineSize = Size(c * 10f, c * 2f)
    val lineLightSize = Size(c * 10f, c)
    x = c * 4
    while (x < w) {
        drawRect(shade, Offset(x, top + c * 18), Size(c * 10f, c * 0.7f), alpha = 0.55f)
        drawRect(line, Offset(x, top + c * 16), lineSize)
        drawRect(lineLight, Offset(x, top + c * 16), lineLightSize)
        x += c * 20
    }
    // Dezente weiße Fußgänger-Streifenmarkierung sauber in der Lücke zwischen den Mittellinien.
    val stripeColor = Color(0xFFD8D6E0)
    var sy = top + c * 8
    var sIdx = 0
    while (sIdx < 4) {
        drawRect(stripeColor, Offset(c * 15, sy), Size(c * 8, c * 1.8f), alpha = 0.24f)
        sy += c * 4.5f
        sIdx++
    }
    drawRect(shade, Offset(0f, top + c * 26), Size(w, c * 2))
    // Geschärfter bevelter Gully-Deckel bei zwei Dritteln der Breite.
    val gx = snap(w * 0.66f, c)
    val slitSize = Size(c, c * 2.2f)
    drawRect(OutlineColor, Offset(gx - c * 0.6f, top + c * 6.5f), Size(c * 11.2f, c * 5f))
    bevelRect(curbDark, Offset(gx, top + c * 7), Size(c * 10, c * 4), c * 0.6f, curb, shade)
    var k = 1
    while (k < 9) {
        drawRect(OutlineColor, Offset(gx + k * c, top + c * 7.9f), slitSize)
        k += 2
    }
}

private fun DrawScope.drawBasaltGround(c: Float, top: Float, ground: Ground) {
    val w = size.width
    val h = size.height
    val groundH = groundBandHeight(h, top)
    if (groundH > 0f) drawRect(Color(ground.sand), Offset(0f, top), Size(w, groundH))
    // Glühender unterirdischer Lava-Strom zwischen Basalt-Kruste und Tiefengestein
    val glow = Color(ground.turfLight)
    val bright = Color(GroundPaint.MAGMA_GLOW)
    val deep = Color(GroundPaint.MAGMA_DEEP)
    val slab = Color(GroundPaint.BASALT_MID)
    drawRect(deep, Offset(0f, top + c * 5), Size(w, c * 6))
    drawRect(glow, Offset(0f, top + c * 6), Size(w, c * 4))
    var lx = 0f
    var li = 0
    while (lx < w) {
        val sw = c * (8 + (li % 3) * 4)
        if (li % 2 == 0) drawRect(bright, Offset(lx, top + c * 7), Size(sw, c * 2))
        lx += sw + c * 5
        li++
    }
    drawRect(Color(ground.sandShade), Offset(0f, top + c * 11), Size(w, c * 4))
    var x = 0f
    var k = 0
    while (x < w) {
        val bw = c * (10 + (k % 3) * 2)
        bevelRect(if (k % 2 == 0) Color(ground.turfDark) else slab, Offset(x, top), Size(bw - c, c * 5), c)
        drawRect(deep, Offset(x + bw - c, top), Size(c, c * 7))
        drawRect(glow, Offset(x + bw - c, top), Size(c, c * 5))
        if (k % 2 == 0) drawRect(bright, Offset(x + bw - c, top + c), Size(c, c * 3))
        x += bw
        k++
    }
    drawRect(OutlineColor, Offset(0f, top - c), Size(w, c))
}

private fun DrawScope.drawCoralGround(c: Float, top: Float, ground: Ground) {
    val w = size.width
    val h = size.height
    val groundH = groundBandHeight(h, top)
    if (groundH > 0f) drawRect(Color(ground.sand), Offset(0f, top), Size(w, groundH))
    drawRect(Color(GroundPaint.ABYSS_DARK), Offset(0f, top + c * 9), Size(w, c * 7))
    drawRect(Color(ground.sandShade), Offset(0f, top + c * 17), Size(w, groundBandHeight(h, top + c * 17)))
    val ripple = Color(GroundPaint.ABYSS_MID)
    val crest = Color(ground.turfLight)
    val glow = Color(GroundPaint.ABYSS_GLOW)
    val magGlow = Color(0xFFFF7CD0)
    val pebbleLight = Color(0xFF3E7FA0)
    var x = 0f
    var k = 0
    while (x < w) {
        val bw = c * (10 + (k % 2) * 2)
        bevelRect(Color(ground.turfDark), Offset(x, top), Size(bw - c, c * 4), c * 0.5f)
        drawRect(crest, Offset(x + c, top), Size(bw * 0.55f, c))
        // Abgesetzte Riff-Platten und Sandkiesel darunter
        if (k % 2 == 0) {
            drawRect(pebbleLight, Offset(x + c * 2, top + c * 6), Size(c * 3, c * 2), alpha = 0.7f)
            drawRect(Color.White, Offset(x + c * 2, top + c * 6), Size(c, c), alpha = 0.35f)
        }
        if (k % 3 == 0) {
            drawRect(glow, Offset(x + c * 3, top + c * 8), Size(c * 3, c), alpha = 0.85f)
            drawRect(glow, Offset(x + c * 5, top + c * 9), Size(c * 2, c), alpha = 0.55f)
            drawRect(ripple, Offset(x + c * 2, top + c * 13), Size(c * 6, c))
        } else if (k % 5 == 2) {
            drawRect(magGlow, Offset(x + c * 4, top + c * 10), Size(c * 2, c), alpha = 0.55f)
        }
        x += bw
        k++
    }
    drawRect(OutlineColor, Offset(0f, top - c), Size(w, c))
}

private fun DrawScope.drawStonePathGround(c: Float, top: Float, ground: Ground) {
    val w = size.width
    val h = size.height
    val groundH = groundBandHeight(h, top)
    if (groundH > 0f) drawRect(Color(ground.sand), Offset(0f, top), Size(w, groundH))
    drawRect(Color(ground.sandShade), Offset(0f, top + c * 12), Size(w, c * 3))
    val stone = Color(GroundPaint.PATH_STONE)
    val stoneDark = Color(GroundPaint.PATH_STONE_DARK)
    val petal = Color(0xFFFF7AA8)
    val petalLight = Color(GroundPaint.PETAL_LIGHT)
    var x = 0f
    var k = 0
    while (x < w) {
        bevelRect(Color(ground.turfDark), Offset(x, top), Size(c * 11, c * 4), c * 0.5f)
        bevelRect(if (k % 2 == 0) stone else stoneDark, Offset(x + c, top + c * 6), Size(c * 8, c * 4), c * 0.5f)
        // Verstreute gefallene Kirschblüten auf Bordstein und Steinweg
        drawRect(petal, Offset(x + c * (1 + k % 4), top), Size(c * 2.5f, c * 1.2f))
        drawRect(petalLight, Offset(x + c * (5 + k % 3), top + c * 2), Size(c * 1.5f, c))
        if (k % 2 == 0) {
            drawRect(petal, Offset(x + c * 3, top + c * 10.5f), Size(c * 2, c))
        }
        x += c * 12
        k++
    }
    drawRect(OutlineColor, Offset(0f, top - c), Size(w, c))
}

private fun DrawScope.drawPermafrostGround(c: Float, top: Float, ground: Ground) {
    val w = size.width
    val h = size.height
    val groundH = groundBandHeight(h, top)
    if (groundH > 0f) drawRect(Color(ground.sand), Offset(0f, top), Size(w, groundH))
    // Tiefere Gletscher-Eisschichten unterhalb der hellen Kruste (SystemBarContrastTest bleibt grün)
    drawRect(Color(0xFFB4D2E8), Offset(0f, top + c * 10), Size(w, c * 6))
    drawRect(Color(0xFF9AC0DC), Offset(0f, top + c * 16), Size(w, groundBandHeight(h, top + c * 16)))
    val mid = Color(GroundPaint.ICE_MID)
    val dark = Color(GroundPaint.ICE_DARK)
    val glow = Color(GroundPaint.ICE_GLOW)
    val auroraMint = Color(0xFF4FF5D0)
    val auroraCyan = Color(0xFF64DCFF)
    val auroraViolet = Color(0xFF9B7BFF)
    val shine = Color(ground.turfLight)
    var x = 0f
    var k = 0
    while (x < w) {
        val bw = c * 10
        // Bevelte Gletscherschelf-Blöcke oben
        bevelRect(if (k % 2 == 0) mid else dark, Offset(x, top + c * 5), Size(bw - c, c * 5), c)
        drawRect(Color(ground.turfDark), Offset(x, top), Size(bw, c * 5))
        drawRect(shine, Offset(x, top), Size(bw, c))
        drawRect(Color.White, Offset(x + c, top), Size(c * 4, c), alpha = 0.85f)
        if (k % 3 == 0) drawRect(glow, Offset(x + c * 2, top + c), Size(c * 3, c))
        // Diagonale kristalline Frostrisse durch das Gletschereis
        if (k % 2 == 0) {
            drawRect(Color(0xFFE6F6FF), Offset(x + c * 6, top + c * 5), Size(c, c * 3), alpha = 0.65f)
            drawRect(Color(0xFFE6F6FF), Offset(x + c * 7, top + c * 8), Size(c, c * 3), alpha = 0.50f)
            drawRect(Color(0xFF6EA8CE), Offset(x + c * 8, top + c * 11), Size(c, c * 3), alpha = 0.45f)
        }
        // Weicher Polarlicht-Schimmer auf der obersten Eiskruste
        when (k % 4) {
            0 -> drawRect(auroraMint, Offset(x + c, top + c * 2), Size(c * 6, c * 1.4f), alpha = 0.42f)
            1 -> drawRect(auroraCyan, Offset(x + c * 2, top + c * 2.5f), Size(c * 5, c), alpha = 0.36f)
            2 -> drawRect(auroraViolet, Offset(x + c * 2, top + c * 2), Size(c * 5, c * 1.4f), alpha = 0.38f)
        }
        x += bw
        k++
    }
    drawRect(OutlineColor, Offset(0f, top - c), Size(w, c))
}

/**
 * FABRIK: dunkles genietetes Stahldeck mit Lüftungsschlitzen auf
 * wechselnden Platten, Doppel-Ecknieten und einem horizontalen
 * Unterdeck-Rohr mit verschraubten Kupplungen, Druckmanometern &
 * Cyan-/Bernstein-Signalleuchten.
 */
private fun DrawScope.drawPipeDeckGround(c: Float, top: Float, ground: Ground) {
    val w = size.width
    val h = size.height
    val groundH = groundBandHeight(h, top)
    if (groundH > 0f) drawRect(Color(ground.sand), Offset(0f, top), Size(w, groundH))
    val shade = Color(ground.sandShade)
    val railDark = Color(ground.turfDark)
    val railLight = Color(ground.turfLight)
    val pipeSteel = Color(GroundPaint.PIPE_STEEL)
    val pipeLight = Color(GroundPaint.PIPE_LIGHT)
    val valveGold = Color(GroundPaint.PIPE_VALVE)
    val valveCyan = Color(GroundPaint.PIPE_CYAN)
    val dialGlint = Color(0xFFFFF0C0)

    // Genietete Stahldeck-Platten an der Oberkante mit Doppel-Ecknieten & Gitterschlitzen.
    drawRect(OutlineColor, Offset(0f, top - c), Size(w, c))
    var x = 0f
    var k = 0
    val plateW = c * 14f
    val rivetSize = Size(c, c)
    while (x < w) {
        bevelRect(railDark, Offset(x, top), Size(plateW - c, c * 4f), c * 0.5f, railLight, shade)
        drawRect(OutlineColor, Offset(x + plateW - c, top), Size(c, c * 4f))
        // Doppelte Ecknieten links & rechts
        drawRect(railLight, Offset(x + c, top + c * 0.9f), rivetSize)
        drawRect(railLight, Offset(x + c, top + c * 2.5f), rivetSize)
        drawRect(railLight, Offset(x + plateW - c * 3f, top + c * 0.9f), rivetSize)
        drawRect(railLight, Offset(x + plateW - c * 3f, top + c * 2.5f), rivetSize)
        // Industrielle Lüftungs- / Gitterschlitze auf jeder zweiten Platte
        if (k % 2 == 1) {
            var sx = x + c * 3.5f
            while (sx + c < x + plateW - c * 4f) {
                drawRect(OutlineColor, Offset(sx, top + c), Size(c, c * 2.2f))
                drawRect(railLight, Offset(sx + c, top + c), Size(c * 0.5f, c * 2f), alpha = 0.45f)
                sx += c * 2f
            }
        }
        x += plateW
        k++
    }
    drawRect(shade, Offset(0f, top + c * 4f), Size(w, c * 2f))

    // Waagrechtes Unterdeck-Rohr mit Glanzstreifen, Kupplungen, Druckmanometern & Signalleuchten.
    val pipeTop = top + c * 9f
    if (pipeTop < h) {
        drawRect(OutlineColor, Offset(0f, pipeTop - c), Size(w, c * 7f))
        drawRect(shade, Offset(0f, pipeTop), Size(w, c * 5f))
        drawRect(pipeSteel, Offset(0f, pipeTop), Size(w, c * 4f))
        drawRect(pipeLight, Offset(0f, pipeTop + c), Size(w, c))
        drawRect(OutlineColor, Offset(0f, pipeTop + c * 4.2f), Size(w, c * 0.6f), alpha = 0.45f)

        var px = c * 6f
        var p = 0
        while (px < w) {
            // Breite verschraubte Kupplungsschelle mit 4 Ecknieten.
            drawRect(OutlineColor, Offset(px - c, pipeTop - c * 2f), Size(c * 6f, c * 9f))
            bevelRect(pipeSteel, Offset(px, pipeTop - c), Size(c * 4f, c * 7f), c * 0.5f, pipeLight, shade)
            drawRect(shade, Offset(px + c * 0.4f, pipeTop - c * 0.4f), rivetSize)
            drawRect(shade, Offset(px + c * 2.6f, pipeTop - c * 0.4f), rivetSize)
            drawRect(shade, Offset(px + c * 0.4f, pipeTop + c * 4.6f), rivetSize)
            drawRect(shade, Offset(px + c * 2.6f, pipeTop + c * 4.6f), rivetSize)

            // Leuchtendes Druckmanometer mittig auf der Kupplung.
            val dialColor = if (p % 2 == 0) valveGold else valveCyan
            drawRect(OutlineColor, Offset(px + c * 0.7f, pipeTop + c * 1.1f), Size(c * 2.6f, c * 2.6f))
            drawRect(dialColor, Offset(px + c, pipeTop + c * 1.4f), Size(c * 2f, c * 2f))
            drawRect(if (p % 2 == 0) dialGlint else Color.White, Offset(px + c, pipeTop + c * 1.4f), rivetSize, alpha = 0.9f)
            if (p % 2 == 0) {
                drawRect(OutlineColor, Offset(px + c * 2f, pipeTop + c * 2.2f), Size(c * 0.8f, c * 0.8f))
            }

            // Flankierende subtile Statusleuchten neben jeder zweiten Kupplung.
            if (p % 2 == 0 && px + c * 10f < w) {
                drawRect(valveCyan, Offset(px + c * 7f, pipeTop + c * 2f), rivetSize, alpha = 0.80f)
                drawRect(valveGold, Offset(px + c * 12f, pipeTop + c * 2f), rivetSize, alpha = 0.65f)
            }
            px += c * 20f
            p++
        }
    }
    val deepTop = top + c * 19f
    if (deepTop < h) {
        drawRect(shade, Offset(0f, deepTop), Size(w, groundBandHeight(h, deepTop)))
    }
}
