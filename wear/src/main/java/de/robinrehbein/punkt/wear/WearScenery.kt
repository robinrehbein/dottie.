package de.robinrehbein.punkt.wear

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import de.robinrehbein.punkt.game.BackdropKind
import de.robinrehbein.punkt.game.BevelPaint
import de.robinrehbein.punkt.game.DayCycle
import de.robinrehbein.punkt.game.Ground
import de.robinrehbein.punkt.game.Scene
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Die Kulisse der gewählten Welt auf dem runden Display: Hintergrund
 * (Gebirge, Sternenhimmel), Wolken und Bodenstreifen — alles aus
 * [de.robinrehbein.punkt.game.ScenePaint], also dieselben Farben wie am
 * Telefon.
 *
 * Was die Uhr anders macht als das Telefon, und warum:
 *
 * - **Die Bahn liegt in der Mitte und füllt das Bild.** Am Telefon steht
 *   die Kulisse unter dem Ring, auf der Uhr bleibt dafür nur der schmale
 *   Rand ringsum. Gebirge und Wolken werden deshalb aus dem Ring
 *   ausgeschnitten ([trackOuter]): Die Bahn liegt überall vor ruhigem
 *   Himmel, wie es die Kulissen-Regel verlangt (README, „Kulissen“).
 *   Wolken ziehen dafür oben durch den schmalen Streifen über dem Ring.
 * - **Der Boden beginnt unter der Bahn, nicht bei 88 %.** Auf der Uhr
 *   reicht die Bahn bis 88 % hinunter; an der Telefon-Bodenkante läge die
 *   Grasnarbe der WIESE — exakt Zonengrün — auf den Bahnblöcken. Der
 *   Streifen setzt deshalb erst unter den Blöcken an ([wearGroundTop]);
 *   nur der Vogel streift ihn ganz unten, wie er am Telefon die
 *   Requisiten streift.
 * - **Keine Requisiten.** Bäume, Kakteen, Hochhäuser brauchen am Telefon
 *   gut 500 Zeilen Zeichencode je Form; auf dem Rand der Uhr blieben
 *   davon ein paar Pixel übrig. Die Welt erkennt man hier an Himmel,
 *   Boden, Wolken, Gebirge und Sternen.
 * - **Bevel nur, wo Platz ist.** Die Wolken bekommen wie am Telefon eine
 *   weiße Oberkante und eine kühlere Unterkante, der Boden eine helle
 *   Oberkante auf der Narbe (docs/bevel-look.md, Abschnitt 0 Punkte 8
 *   und 12). Die Bodenmuster der Welten (Dünen, Wellen, Felsmauer,
 *   Bordstein) bleiben dem Telefon vorbehalten — keine neuen Formen auf
 *   dem schmalen Rand. Gebirge und Sterne bleiben unberührt.
 */

/**
 * Zellgröße der Kulisse in Bildpunkten: das Pixel-Raster, in dem Boden,
 * Wolken und Berge liegen. Am Telefon `floor(h / 220)`; auf der Uhr wäre
 * das 2 und alles Staub — der Teiler ist deshalb kleiner.
 */
internal fun wearCell(d: Float): Float = floor(d / 160f).coerceAtLeast(2f)

/**
 * Oberkante des Bodens: zwei Zellen unter der Außenkante der Bahnblöcke
 * ([trackOuter] = Bahnradius plus halber Zonenblock), im Zellraster.
 */
internal fun wearGroundTop(cy: Float, trackOuter: Float, cell: Float): Float =
    floor((cy + trackOuter) / cell) * cell + 2f * cell

internal data class WearCloudColors(
    val body: Color,
    val shade: Color,
    val light: Color
)

internal fun wearCloudColors(sceneId: SceneId, skyPhase: Float): WearCloudColors? {
    val bodyArgb = DayCycle.cloud(sceneId, skyPhase) ?: return null
    return WearCloudColors(
        body = Color(bodyArgb),
        shade = wearCloudShade(bodyArgb),
        light = Color(DayCycle.cloudLight(sceneId, skyPhase))
    )
}

internal fun wearVeilModulate(color: Color, veil: Float, veilColor: Color): Color {
    if (!veil.isFinite() || veil <= 0f) return color
    val v = veil.coerceAtMost(1f)
    val mr = 1f - v * (1f - veilColor.red)
    val mg = 1f - v * (1f - veilColor.green)
    val mb = 1f - v * (1f - veilColor.blue)
    return Color(
        red = color.red * mr,
        green = color.green * mg,
        blue = color.blue * mb,
        alpha = color.alpha
    )
}

/**
 * Hinter der Bahn: Hintergrund, Wolken und Boden der Welt. [time] ist die
 * Laufuhr des Spiels (TimingGame.elapsed), an der am Telefon Wolken und
 * Berge driften. [trackOuter] ist der Radius, ab dem außen kein Bahnblock
 * mehr liegt (Bahnradius plus halber Zonenblock).
 */
internal fun wearHasDrawableBounds(width: Float, height: Float): Boolean =
    width.isFinite() && height.isFinite() && width > 0f && height > 0f

internal fun DrawScope.drawWearScenery(
    sceneId: SceneId,
    scene: Scene,
    time: Float,
    cx: Float,
    cy: Float,
    trackOuter: Float,
    cell: Float,
    skyPhase: Float = 0f,
    clipPathBuffer: Path? = null
) {
    if (!wearHasDrawableBounds(size.width, size.height)) return
    val groundTop = wearGroundTop(cy, trackOuter, cell)
    // Sterne dürfen überall stehen — sie sind einzelne Pixel und liegen
    // am Telefon ebenfalls hinter der Bahn.
    if (scene.backdrop?.kind == BackdropKind.STERNENHIMMEL) {
        drawWearStarfield(scene.backdrop!!.colors, time, cell)
    }
    val hasMountains = scene.backdrop?.kind == BackdropKind.GEBIRGE
    val hasVolcano = scene.backdrop?.kind == BackdropKind.VULKANKETTE
    val hasAurora = scene.backdrop?.kind == BackdropKind.AURORA
    val hasRiff = scene.backdrop?.kind == BackdropKind.RIFF
    val hasPagode = scene.backdrop?.kind == BackdropKind.PAGODE
    val cloudArgb = if (hasAurora || hasRiff) null else DayCycle.cloud(sceneId, skyPhase)
    if (hasMountains || hasVolcano || hasAurora || hasRiff || hasPagode || cloudArgb != null) {
        val ring = (clipPathBuffer ?: Path()).apply {
            reset()
            addOval(Rect(center = Offset(cx, cy), radius = trackOuter + cell))
        }
        clipPath(ring, clipOp = ClipOp.Difference) {
            if (hasVolcano) {
                val vc = scene.backdrop!!.colors
                val body = Color(vc.getOrElse(2) { 0xFF34202CL })
                val lava = Color(vc.getOrElse(4) { 0xFFFF5A1FL })
                val glow = Color(vc.getOrElse(5) { 0xFFFFD847L })
                drawRect(lava, Offset(0f, groundTop - cell * 10f), Size(size.width, cell * 10f), alpha = 0.24f)
                val cxLeft = size.width * 0.18f
                val cxRight = size.width * 0.82f
                listOf(cxLeft, cxRight).forEach { vx ->
                    drawRect(body, Offset(vx - cell * 10f, groundTop - cell * 6f), Size(cell * 20f, cell * 6f))
                    drawRect(body, Offset(vx - cell * 6f, groundTop - cell * 11f), Size(cell * 12f, cell * 5f))
                    drawRect(lava, Offset(vx - cell * 3f, groundTop - cell * 12f), Size(cell * 6f, cell * 2f))
                    drawRect(glow, Offset(vx - cell * 1.5f, groundTop - cell * 12f), Size(cell * 3f, cell))
                }
            }
            if (hasAurora) {
                val ac = scene.backdrop!!.colors
                val mint = Color(ac.getOrElse(4) { 0xFF62F2D6L })
                val violet = Color(ac.getOrElse(5) { 0xFF9C84FFL })
                val colW = (cell * 2f).coerceAtLeast(3f)
                val cols = (size.width / colW).toInt() + 1
                for (i in 0 until cols) {
                    val x = i * colW
                    val wave = sin(i * 0.22f + time * 0.7f) * cell * 5f
                    val yBase = cy - trackOuter * 0.72f + wave
                    drawRect(violet, Offset(x, yBase - cell * 10f), Size(colW + 0.5f, cell * 6f), alpha = 0.42f)
                    drawRect(mint, Offset(x, yBase - cell * 5f), Size(colW + 0.5f, cell * 5f), alpha = 0.68f)
                }
            }
            if (hasMountains) {
                val mountainColors = DayCycle.backdrop(sceneId, skyPhase)
                drawWearMountains(mountainColors, time, groundTop, cell)
            }
            if (hasRiff || hasPagode) {
                val bc = scene.backdrop!!.colors
                if (bc.isNotEmpty()) {
                    val col = Color(bc[0])
                    drawRect(col, Offset(0f, groundTop - cell * 6f), Size(size.width * 0.28f, cell * 6f), alpha = 0.75f)
                    drawRect(col, Offset(size.width * 0.72f, groundTop - cell * 8f), Size(size.width * 0.28f, cell * 8f), alpha = 0.75f)
                }
            }
            cloudArgb?.let { cloud ->
                // Zwei Wolken im Streifen über dem Ring, in derselben Drift
                // wie am Telefon; sie wickeln rechts wieder ein.
                val w = size.width
                val drift = time * size.height * 0.01f
                val lap = w * 1.4f
                val y = floor((cy - trackOuter) * 0.45f / cell) * cell
                val c = Color(cloud)
                val shade = wearCloudShade(cloud)
                val light = Color(DayCycle.cloudLight(sceneId, skyPhase))
                val x1 = (((w * 0.3f - drift) % lap + lap) % lap - w * 0.2f).roundToInt().toFloat()
                val x2 = (((w * 1.0f - drift) % lap + lap) % lap - w * 0.2f).roundToInt().toFloat()
                drawWearCloud(x1, y, cell, c, shade, light)
                drawWearCloud(x2, y, cell, c, shade, light)
            }
        }
    }
    val veil = DayCycle.veil(skyPhase)
    val veilColor = if (veil > 0f) Color(DayCycle.veilColor(sceneId, skyPhase)) else Color.White
    scene.ground?.let { drawWearGround(it, groundTop, cell, veil, veilColor) }
}

/**
 * Eine Pixel-Wolke, dieselbe Form wie drawCloud am Telefon — und
 * dieselbe Kante: Unterkante und rechter Rand in [BevelPaint.cloudShade],
 * darüber die Oberkanten der drei Stufen und der linke Rand in [light].
 * Ohne Outline, wie bisher; eine Kontur machte aus der Wolke einen Stein.
 */
private fun DrawScope.drawWearCloud(
    x: Float,
    y: Float,
    cell: Float,
    color: Color,
    shade: Color,
    light: Color = Color.White
) {
    val u = cell
    drawRect(color = color, topLeft = Offset(x, y + u * 2), size = Size(u * 14, u * 3))
    drawRect(color = color, topLeft = Offset(x + u * 2, y), size = Size(u * 7, u * 2))
    drawRect(color = color, topLeft = Offset(x + u * 4, y - u * 1.5f), size = Size(u * 4, u * 1.5f))
    drawRect(color = shade, topLeft = Offset(x, y + u * 5 - cell), size = Size(u * 14, cell))
    drawRect(color = shade, topLeft = Offset(x + u * 14 - cell, y + u * 2), size = Size(cell, u * 3))
    drawRect(color = light, topLeft = Offset(x, y + u * 2), size = Size(u * 2, cell))
    drawRect(color = light, topLeft = Offset(x + u * 2, y), size = Size(u * 2, cell))
    drawRect(color = light, topLeft = Offset(x + u * 4, y - u * 1.5f), size = Size(u * 4, cell))
    drawRect(color = light, topLeft = Offset(x, y + u * 2), size = Size(cell, u * 3 - cell))
}

/**
 * Der Bodenstreifen wie drawGroundStrip am Telefon: Fläche mit dunklerem
 * Band, darüber die Grasnarbe mit hellen Zähnen und eine Konturlinie —
 * nur eben ab [top] statt ab der Telefon-Bodenkante.
 *
 * Die oberste Zeile der Narbe ist die helle Kante aus
 * [BevelPaint.light], je über dem Zahn oder der Lücke darunter: Licht
 * von oben, wie auf den Blöcken. Mehr Bevel gibt es hier nicht — die
 * Narbe ist drei Zellen hoch, eine dunkle Unterkante ließe von der
 * Grasfarbe nur eine Zeile übrig.
 */
private fun DrawScope.drawWearGround(
    ground: Ground,
    top: Float,
    cell: Float,
    veil: Float = 0f,
    veilColor: Color = Color.White
) {
    val w = size.width
    val h = size.height
    if (top >= h) return
    val sand = wearVeilModulate(Color(ground.sand), veil, veilColor)
    val sandShade = wearVeilModulate(Color(ground.sandShade), veil, veilColor)
    val turfDark = wearVeilModulate(Color(ground.turfDark), veil, veilColor)
    val turfLight = wearVeilModulate(Color(ground.turfLight), veil, veilColor)
    val turfDarkEdge = wearVeilModulate(wearTurfLightEdge(ground.turfDark), veil, veilColor)
    val turfLightEdge = wearVeilModulate(wearTurfLightEdge(ground.turfLight), veil, veilColor)
    val outline = wearVeilModulate(WearOutlineColor, veil, veilColor)
    drawRect(color = sand, topLeft = Offset(0f, top), size = Size(w, h - top))
    drawRect(color = sandShade, topLeft = Offset(0f, top + cell * 6), size = Size(w, cell * 2))
    drawRect(color = turfDark, topLeft = Offset(0f, top), size = Size(w, cell * 3))
    val tooth = cell * 3f
    drawRect(color = turfDarkEdge, topLeft = Offset(0f, top), size = Size(w, cell))
    val toothSize = Size(tooth, cell * 2f)
    val toothEdgeSize = Size(tooth, cell)
    val toothStep = tooth * 2f
    var x = 0f
    while (x < w) {
        drawRect(color = turfLight, topLeft = Offset(x, top), size = toothSize)
        drawRect(color = turfLightEdge, topLeft = Offset(x, top), size = toothEdgeSize)
        x += toothStep
    }
    drawRect(color = outline, topLeft = Offset(0f, top - cell), size = Size(w, cell))
}

private object WearSceneryPalette {
    val cloudKeys: LongArray
    val cloudShades: LongArray
    val turfKeys: LongArray
    val turfEdges: LongArray

    init {
        val clouds = HashSet<Long>(32)
        val turfs = HashSet<Long>(16)
        for (sceneId in SceneId.entries) {
            for (stage in 0..6) {
                DayCycle.cloud(sceneId, stage)?.let { clouds.add(it) }
            }
            val scene = ScenePaint.of(sceneId)
            scene.ground?.let {
                turfs.add(it.turfDark)
                turfs.add(it.turfLight)
            }
        }
        cloudKeys = clouds.toLongArray().also { it.sort() }
        cloudShades = LongArray(cloudKeys.size) { BevelPaint.cloudShade(cloudKeys[it]) }
        turfKeys = turfs.toLongArray().also { it.sort() }
        turfEdges = LongArray(turfKeys.size) { BevelPaint.light(turfKeys[it]) }
    }
}

private fun wearBinarySearch(keys: LongArray, target: Long): Int {
    var lo = 0
    var hi = keys.size - 1
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        val v = keys[mid]
        when {
            v < target -> lo = mid + 1
            v > target -> hi = mid - 1
            else -> return mid
        }
    }
    return -1
}

internal fun wearCloudShade(cloudArgb: Long): Color {
    val idx = wearBinarySearch(WearSceneryPalette.cloudKeys, cloudArgb)
    return Color(if (idx >= 0) WearSceneryPalette.cloudShades[idx] else BevelPaint.cloudShade(cloudArgb))
}

internal fun wearTurfLightEdge(turfArgb: Long): Color {
    val idx = wearBinarySearch(WearSceneryPalette.turfKeys, turfArgb)
    return Color(if (idx >= 0) WearSceneryPalette.turfEdges[idx] else BevelPaint.light(turfArgb))
}

// ===== Gebirge (BERG) =====

/** Gipfelhöhen als Anteil der Bildhöhe, zyklisch — wie am Telefon. */
private val WEAR_FAR_PEAKS = floatArrayOf(0.15f, 0.11f, 0.13f, 0.10f)
private val WEAR_NEAR_PEAKS = floatArrayOf(0.09f, 0.115f, 0.075f)

/**
 * Zwei Ketten gestufter Berge auf dem Boden, die hintere heller. Am
 * Telefon bleiben die Gipfel unter der Bahn; hier schneidet der Aufrufer
 * das Ringband aus, übrig bleiben die Hänge links und rechts unten.
 */
private fun DrawScope.drawWearMountains(colors: List<Long>, time: Float, base: Float, cell: Float) {
    if (colors.size < 6) return
    val w = size.width
    val h = size.height
    val snow = Color(colors[4])
    val snowShade = Color(colors[5])
    drawWearRange(WEAR_FAR_PEAKS, w * 0.36f, time * h * 0.003f, base, cell, Color(colors[0]), Color(colors[1]), snow, snowShade, outline = false)
    drawWearRange(WEAR_NEAR_PEAKS, w * 0.5f, time * h * 0.006f, base, cell, Color(colors[2]), Color(colors[3]), snow, snowShade, outline = true)
}

private fun DrawScope.drawWearRange(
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
    val h = size.height
    var count = peaks.size
    while (count * spacing < w + spacing * 3f) count += peaks.size
    val total = count * spacing
    for (k in 0 until count) {
        val x = ((k * spacing - drift) % total + total) % total - spacing
        drawWearMountain(x, base, h * peaks[k % peaks.size], cell, body, shade, snow, snowShade, outline)
    }
}

private fun wearSnap(v: Float, cell: Float): Float = floor(v / cell) * cell

/** Ein Berg als Treppe aus Stufen, Gipfel bei [cx], rechte Seite im Schatten. */
private fun DrawScope.drawWearMountain(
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
    if (outline) {
        for (r in 0 until rows) {
            val half = wearSnap(halfBase * (rows - r) / rows, cell)
            val top = base - (r + 1) * step
            drawRect(WearOutlineColor, Offset(cx - half - cell, top - cell), Size(half * 2f + cell * 2f, step + cell))
        }
    }
    for (r in 0 until rows) {
        val half = wearSnap(halfBase * (rows - r) / rows, cell)
        val top = base - (r + 1) * step
        val rowSize = Size(half, step)
        drawRect(body, Offset(cx - half, top), rowSize)
        drawRect(shade, Offset(cx, top), rowSize)
        if (r >= rows - snowRows) {
            val snowHalf = if (r == rows - snowRows) wearSnap(half * 0.55f, cell) else half
            val snowSize = Size(snowHalf, step)
            drawRect(snow, Offset(cx - snowHalf, top), snowSize)
            drawRect(snowShade, Offset(cx, top), snowSize)
        }
    }
}

// ===== Sternenhimmel (WELTRAUM) =====

/** Weniger Sterne als am Telefon (110): Die Uhr hat ein Zehntel der Fläche. */
internal const val WEAR_STAR_COUNT = 48

internal val WEAR_STAR_HX = FloatArray(WEAR_STAR_COUNT) { wearHash(it * 2 + 1) }
internal val WEAR_STAR_HY = FloatArray(WEAR_STAR_COUNT) { wearHash(it * 2 + 2) }
internal val WEAR_STAR_KIND = FloatArray(WEAR_STAR_COUNT) { wearHash(it + 7919) }
internal val WEAR_STAR_COLOR_IDX = IntArray(WEAR_STAR_COUNT) { (WEAR_STAR_KIND[it] * 3f).toInt().coerceIn(0, 2) }
internal val WEAR_STAR_SPEED = FloatArray(WEAR_STAR_COUNT) { 1.1f + wearHash(it + 104729) * 2.2f }
internal val WEAR_STAR_PHASE = FloatArray(WEAR_STAR_COUNT) { wearHash(it + 1299709) * 6.28f }

/**
 * Funkelnde Sterne und ab und zu eine Sternschnuppe — Lage und Takt aus
 * einem festen Hash, wie am Telefon; ohne die beiden Galaxien, die dort
 * in Ecken stehen, die das runde Display abschneidet.
 */
private fun DrawScope.drawWearStarfield(colors: List<Long>, time: Float, cell: Float) {
    val w = size.width
    val h = size.height
    val c0 = Color(colors[0])
    val c1 = Color(colors[1])
    val c2 = Color(colors[2])
    val drift = time * h * 0.002f
    val crossH = Size(cell * 3f, cell)
    val crossV = Size(cell, cell * 3f)
    val dotSize = Size(cell, cell)
    for (i in 0 until WEAR_STAR_COUNT) {
        val x = ((WEAR_STAR_HX[i] * w - drift) % w + w) % w
        val y = WEAR_STAR_HY[i] * h
        val color = when (WEAR_STAR_COLOR_IDX[i]) {
            0 -> c0
            1 -> c1
            else -> c2
        }
        val twinkle = 0.7f + 0.3f * sin(time * WEAR_STAR_SPEED[i] + WEAR_STAR_PHASE[i])
        // Waagrecht auf ganze Pixel statt auf ganze Zellen: Die Sterne
        // driften langsam und sprangen sonst alle paar Sekunden eine Zelle.
        val px = x.roundToInt().toFloat()
        val py = floor(y / cell) * cell
        if (WEAR_STAR_KIND[i] > 0.9f) {
            drawRect(color, Offset(px - cell, py), crossH, alpha = twinkle)
            drawRect(color, Offset(px, py - cell), crossV, alpha = twinkle)
        } else {
            drawRect(color, Offset(px, py), dotSize, alpha = twinkle)
        }
    }
    // Sternschnuppe alle 7,5 s für 0,7 s, schräg nach unten links.
    val period = 7.5f
    val cycle = floor(time / period).toInt()
    val t = time - cycle * period
    if (t <= 0.7f) {
        val q = t / 0.7f
        val headX = w * (0.45f + wearHash(cycle + 31) * 0.4f) - w * 0.35f * q
        val headY = h * (0.12f + wearHash(cycle + 57) * 0.2f) + w * 0.35f * 0.45f * q
        for (k in 0 until 6) {
            val back = k * cell * 2f
            drawRect(
                c0,
                Offset((headX + back).roundToInt().toFloat(), (headY - back * 0.45f).roundToInt().toFloat()),
                dotSize,
                alpha = (1f - k / 6f) * (1f - q * 0.6f)
            )
        }
    }
}

/** Fester Hash 0..1 aus einer Ganzzahl (derselbe wie am Telefon). */
internal fun wearHash(n: Int): Float {
    var x = n * 0x9E3779B1.toInt()
    x = x xor (x ushr 16)
    x *= 0x85EBCA6B.toInt()
    x = x xor (x ushr 13)
    x *= 0xC2B2AE35.toInt()
    x = x xor (x ushr 16)
    return (x ushr 8) / 16_777_216f
}
