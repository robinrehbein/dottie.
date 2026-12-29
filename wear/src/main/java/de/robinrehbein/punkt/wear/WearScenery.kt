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
    val hasMesas = scene.backdrop?.kind == BackdropKind.TAFELBERGE
    val hasSkyline = scene.backdrop?.kind == BackdropKind.SKYLINE
    val hasVolcano = scene.backdrop?.kind == BackdropKind.VULKANKETTE
    val hasAurora = scene.backdrop?.kind == BackdropKind.AURORA
    val hasRiff = scene.backdrop?.kind == BackdropKind.RIFF
    val hasPagode = scene.backdrop?.kind == BackdropKind.PAGODE
    val hasFabrik = scene.backdrop?.kind == BackdropKind.FABRIK
    val cloudArgb = if (hasAurora || hasRiff) null else DayCycle.cloud(sceneId, skyPhase)
    if (hasMountains || hasMesas || hasSkyline || hasVolcano || hasAurora || hasRiff || hasPagode || hasFabrik || cloudArgb != null) {
        val ring = (clipPathBuffer ?: Path()).apply {
            reset()
            addOval(Rect(center = Offset(cx, cy), radius = trackOuter + cell))
        }
        clipPath(ring, clipOp = ClipOp.Difference) {
            if (hasMesas) {
                val mc = scene.backdrop!!.colors
                val w = size.width
                val mesaBody = Color(mc.getOrElse(0) { 0xFFD9946AL })
                val mesaShade = Color(mc.getOrElse(1) { 0xFFBF7A55L })
                val strata = Color(mc.getOrElse(2) { 0xFFE8B088L })
                val haze = Color(0xFFEEC07EL)
                val bandH = cell * 6f
                val dithCols = (w / cell).toInt() + 1
                drawRect(haze, Offset(0f, groundTop - bandH), Size(w, bandH), alpha = 0.20f)
                for (col in 0 until dithCols) {
                    if (col % 2 == 0) drawRect(haze, Offset(col * cell, groundTop - bandH - cell), Size(cell, cell), alpha = 0.12f)
                }
                // Links: gestufter Monument-Tafelberg mit Sandsteinschicht & Schatten.
                val lx = floor(w * 0.14f / cell) * cell
                drawRect(mesaBody, Offset(lx - cell * 14f, groundTop - cell * 6f), Size(cell * 20f, cell * 6f))
                drawRect(mesaShade, Offset(lx + cell * 6f, groundTop - cell * 6f), Size(cell * 8f, cell * 6f))
                drawRect(strata, Offset(lx - cell * 14f, groundTop - cell * 6f), Size(cell * 20f, cell))
                drawRect(mesaBody, Offset(lx - cell * 10f, groundTop - cell * 12f), Size(cell * 14f, cell * 6f))
                drawRect(mesaShade, Offset(lx + cell * 4f, groundTop - cell * 12f), Size(cell * 6f, cell * 6f))
                drawRect(strata, Offset(lx - cell * 10f, groundTop - cell * 12f), Size(cell * 14f, cell))
                drawRect(mesaBody, Offset(lx - cell * 7f, groundTop - cell * 16f), Size(cell * 10f, cell * 4f))
                drawRect(mesaShade, Offset(lx + cell * 3f, groundTop - cell * 16f), Size(cell * 4f, cell * 4f))
                drawRect(strata, Offset(lx - cell * 7f, groundTop - cell * 16f), Size(cell * 10f, cell))
                // Rechts: kleiner Butte + Mini-Saguaro mit Blüte.
                val rx = floor(w * 0.85f / cell) * cell
                drawRect(mesaBody, Offset(rx - cell * 8f, groundTop - cell * 8f), Size(cell * 10f, cell * 8f))
                drawRect(mesaShade, Offset(rx + cell * 2f, groundTop - cell * 8f), Size(cell * 6f, cell * 8f))
                drawRect(strata, Offset(rx - cell * 8f, groundTop - cell * 8f), Size(cell * 10f, cell))
                val kx = rx - cell * 12f
                val cactusBody = Color(0xFF2E8B57L)
                val cactusLight = Color(0xFF43A96BL)
                drawRect(WearOutlineColor, Offset(kx - cell, groundTop - cell * 13f), Size(cell * 5f, cell * 13f))
                drawRect(cactusBody, Offset(kx, groundTop - cell * 12f), Size(cell * 3f, cell * 12f))
                drawRect(cactusLight, Offset(kx, groundTop - cell * 12f), Size(cell, cell * 11f))
                drawRect(cactusBody, Offset(kx - cell * 3f, groundTop - cell * 8f), Size(cell * 3f, cell * 2f))
                drawRect(cactusBody, Offset(kx - cell * 3f, groundTop - cell * 11f), Size(cell * 2f, cell * 4f))
                drawRect(Color(0xFFE8607AL), Offset(kx, groundTop - cell * 14f), Size(cell * 3f, cell * 2f))
                drawRect(Color(0xFFFFE08AL), Offset(kx + cell, groundTop - cell * 14f), Size(cell, cell))
            }
            if (hasSkyline) {
                val sc = scene.backdrop!!.colors
                val w = size.width
                val night = DayCycle.night(skyPhase)
                val body = Color(sc.getOrElse(2) { 0xFF6F86A2L })
                val shade = Color(sc.getOrElse(3) { 0xFF607592L })
                val lit = Color(sc.getOrElse(4) { 0xFFFFE08AL })
                val beacon = Color(sc.getOrElse(5) { 0xFFE8524AL })
                val glow = if (night > 0.25f) Color(0xFFD49464L) else Color(0xFFB8D6ECL)
                val bandH = cell * 6f
                val dithCols = (w / cell).toInt() + 1
                drawRect(glow, Offset(0f, groundTop - bandH), Size(w, bandH), alpha = if (night > 0.25f) 0.22f else 0.14f)
                for (col in 0 until dithCols) {
                    if (col % 2 == 0) drawRect(glow, Offset(col * cell, groundTop - bandH - cell), Size(cell, cell), alpha = 0.12f)
                }
                // Links: Art-Déco-Stufenturm mit rotem Blinklicht.
                val lx = floor(w * 0.13f / cell) * cell
                drawRect(body, Offset(lx - cell * 6f, groundTop - cell * 18f), Size(cell * 9f, cell * 18f))
                drawRect(shade, Offset(lx + cell * 3f, groundTop - cell * 18f), Size(cell * 3f, cell * 18f))
                drawRect(body, Offset(lx - cell * 4f, groundTop - cell * 22f), Size(cell * 6f, cell * 4f))
                drawRect(shade, Offset(lx, groundTop - cell * 26f), Size(cell, cell * 4f))
                if (night > 0.25f && sin(time * 3f) > 0.2f) {
                    drawRect(beacon, Offset(lx, groundTop - cell * 27f), Size(cell, cell))
                }
                // Rechts: Stufenturm mit Mini-Wasserturm.
                val rx = floor(w * 0.85f / cell) * cell
                drawRect(body, Offset(rx - cell * 5f, groundTop - cell * 14f), Size(cell * 8f, cell * 14f))
                drawRect(shade, Offset(rx + cell * 3f, groundTop - cell * 14f), Size(cell * 3f, cell * 14f))
                drawRect(shade, Offset(rx - cell * 2f, groundTop - cell * 16f), Size(cell, cell * 2f))
                drawRect(shade, Offset(rx, groundTop - cell * 16f), Size(cell, cell * 2f))
                drawRect(body, Offset(rx - cell * 3f, groundTop - cell * 19f), Size(cell * 5f, cell * 3f))
                if (night > 0.25f) {
                    val a = ((night - 0.25f) / 0.5f).coerceIn(0f, 1f)
                    for (row in 0 until 4) {
                        val wy = groundTop - cell * (4f + row * 3.5f)
                        if (row % 2 == 0) drawRect(lit, Offset(lx - cell * 4f, wy), Size(cell * 1.5f, cell * 1.5f), alpha = a)
                        drawRect(lit, Offset(lx - cell, wy), Size(cell * 1.5f, cell * 1.5f), alpha = a)
                        if (row < 3) drawRect(lit, Offset(rx - cell * 3f, wy), Size(cell * 1.5f, cell * 1.5f), alpha = a)
                    }
                }
            }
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
            if (hasRiff) {
                val bc = scene.backdrop!!.colors
                val reefLight = Color(bc.getOrElse(0) { 0xFF1E5B7CL })
                val reefDark = Color(bc.getOrElse(2) { 0xFF184A68L })
                val w = size.width

                // Soft diagonal cyan caustic light shafts angling down from top-left.
                val shaftColor = Color(0xFF8CEEFFL)
                val shaftDrift = sin(time * 0.45f) * cell * 1.5f
                val shaftBaseX = floatArrayOf(w * 0.10f, w * 0.21f, w * 0.33f)
                val shaftWidths = floatArrayOf(cell * 4f, cell * 6f, cell * 3f)
                val shaftSteps = 10
                val stepH = ((cy * 0.92f) / shaftSteps).coerceAtLeast(cell)
                for (s in shaftBaseX.indices) {
                    val sx0 = shaftBaseX[s] + shaftDrift * (if (s % 2 == 0) 1f else -0.7f)
                    val sw = shaftWidths[s]
                    for (row in 0 until shaftSteps) {
                        drawRect(
                            shaftColor,
                            Offset(sx0 + row * cell * 2f, row * stepH),
                            Size(sw, stepH + 0.5f),
                            alpha = 0.14f
                        )
                    }
                }

                // Rugged stepped dark-teal reef ridges on left & right flanks.
                drawRect(reefDark, Offset(0f, groundTop - cell * 28f), Size(w * 0.16f, cell * 28f), alpha = 0.78f)
                drawRect(reefDark, Offset(w * 0.12f, groundTop - cell * 20f), Size(w * 0.14f, cell * 20f), alpha = 0.78f)
                drawRect(reefDark, Offset(w * 0.22f, groundTop - cell * 12f), Size(w * 0.12f, cell * 12f), alpha = 0.78f)
                drawRect(reefLight, Offset(0f, groundTop - cell * 22f), Size(w * 0.12f, cell * 22f), alpha = 0.85f)
                drawRect(reefLight, Offset(w * 0.08f, groundTop - cell * 15f), Size(w * 0.14f, cell * 15f), alpha = 0.85f)
                drawRect(reefLight, Offset(w * 0.18f, groundTop - cell * 9f), Size(w * 0.14f, cell * 9f), alpha = 0.85f)

                drawRect(reefDark, Offset(w * 0.82f, groundTop - cell * 32f), Size(w * 0.18f, cell * 32f), alpha = 0.78f)
                drawRect(reefDark, Offset(w * 0.72f, groundTop - cell * 22f), Size(w * 0.16f, cell * 22f), alpha = 0.78f)
                drawRect(reefDark, Offset(w * 0.64f, groundTop - cell * 13f), Size(w * 0.14f, cell * 13f), alpha = 0.78f)
                drawRect(reefLight, Offset(w * 0.86f, groundTop - cell * 25f), Size(w * 0.14f, cell * 25f), alpha = 0.85f)
                drawRect(reefLight, Offset(w * 0.76f, groundTop - cell * 17f), Size(w * 0.14f, cell * 17f), alpha = 0.85f)
                drawRect(reefLight, Offset(w * 0.68f, groundTop - cell * 10f), Size(w * 0.14f, cell * 10f), alpha = 0.85f)

                // Small asymmetric branching pink staghorn coral on the lower-left flank.
                val coralBody = Color(0xFFD65488L)
                val coralTip = Color(0xFFFF8AB4L)
                val coralX = floor(w * 0.215f / cell) * cell
                drawRect(coralBody, Offset(coralX - cell * 2f, groundTop - cell * 3f), Size(cell * 5f, cell * 3f))
                drawRect(coralBody, Offset(coralX - cell, groundTop - cell * 8f), Size(cell * 3f, cell * 5f))
                drawRect(coralBody, Offset(coralX - cell * 2f, groundTop - cell * 13f), Size(cell * 3f, cell * 5f))
                drawRect(coralBody, Offset(coralX - cell, groundTop - cell * 16f), Size(cell * 2f, cell * 3f))
                drawRect(coralTip, Offset(coralX - cell, groundTop - cell * 18f), Size(cell * 2f, cell * 2f))
                // Lower-left limb
                drawRect(coralBody, Offset(coralX - cell * 5f, groundTop - cell * 9f), Size(cell * 4f, cell * 2f))
                drawRect(coralBody, Offset(coralX - cell * 6f, groundTop - cell * 12f), Size(cell * 2f, cell * 3f))
                drawRect(coralTip, Offset(coralX - cell * 6f, groundTop - cell * 14f), Size(cell * 2f, cell * 2f))
                // Staggered mid-right branch
                drawRect(coralBody, Offset(coralX + cell, groundTop - cell * 11f), Size(cell * 4f, cell * 2f))
                drawRect(coralBody, Offset(coralX + cell * 3f, groundTop - cell * 14f), Size(cell * 2f, cell * 3f))
                drawRect(coralTip, Offset(coralX + cell * 3f, groundTop - cell * 16f), Size(cell * 2f, cell * 2f))
                // Small upper side nub
                drawRect(coralTip, Offset(coralX - cell * 4f, groundTop - cell * 15f), Size(cell * 2f, cell * 2f))

                // Small swaying cyan kelp blades + 2 tiny rising bubbles on the lower-right flank.
                val kelpBody = Color(0xFF2E9AB0L)
                val kelpLight = Color(0xFF72F2FFL)
                val kelpBases = floatArrayOf(w * 0.755f, w * 0.790f)
                val kelpSegs = intArrayOf(6, 8)
                val kelpPhase = floatArrayOf(0f, 1.4f)
                for (k in kelpBases.indices) {
                    val kx = kelpBases[k]
                    val segs = kelpSegs[k]
                    for (seg in 0 until segs) {
                        val sway = sin(time * 1.4f + seg * 0.65f + kelpPhase[k]) * cell * 0.9f
                        val sy = groundTop - (seg + 1) * cell * 2.4f
                        val sw = if (seg == segs - 1) cell * 1.5f else cell * 2f
                        drawRect(kelpBody, Offset(kx + sway, sy), Size(sw, cell * 2.5f))
                        drawRect(
                            if (seg == segs - 1) kelpLight else kelpLight.copy(alpha = 0.75f),
                            Offset(kx + sway, sy),
                            Size(cell, cell * 1.2f)
                        )
                    }
                }
                for (b in 0 until 2) {
                    val lift = ((time * (0.22f + b * 0.06f) + b * 0.48f) % 1f)
                    val bx = (if (b == 0) w * 0.795f else w * 0.820f) + sin(time * 2.0f + b * 2.3f) * cell * 1.4f
                    val by = groundTop - cell * 8f - lift * cell * 18f
                    val bSize = if (b == 0) cell * 2f else cell * 1.5f
                    drawRect(kelpLight, Offset(bx, by), Size(bSize, bSize), alpha = 0.55f)
                    drawRect(shaftColor, Offset(bx, by), Size(cell * 0.8f, cell * 0.8f), alpha = 0.85f)
                }
            }
            if (hasPagode) {
                val bc = scene.backdrop!!.colors
                val w = size.width
                val h = size.height

                // Iconic stepped snow-capped Mount Fuji silhouette on the left flank.
                val fujiBase = Color(0xFF7E7CB4L)
                val fujiSnow = Color(0xFFFFF6FAL)
                val fujiX = floor(w * 0.165f / cell) * cell
                drawRect(fujiBase, Offset(fujiX - cell * 22f, groundTop - cell * 5f), Size(cell * 44f, cell * 5f))
                drawRect(fujiBase, Offset(fujiX - cell * 16f, groundTop - cell * 10f), Size(cell * 32f, cell * 5f))
                drawRect(fujiBase, Offset(fujiX - cell * 11f, groundTop - cell * 15f), Size(cell * 22f, cell * 5f))
                drawRect(fujiBase, Offset(fujiX - cell * 7f, groundTop - cell * 19f), Size(cell * 14f, cell * 4f))
                drawRect(fujiBase, Offset(fujiX - cell * 4f, groundTop - cell * 22f), Size(cell * 8f, cell * 3f))
                drawRect(fujiSnow, Offset(fujiX - cell * 4f, groundTop - cell * 22f), Size(cell * 8f, cell * 3f))
                drawRect(fujiSnow, Offset(fujiX - cell * 7f, groundTop - cell * 19f), Size(cell * 14f, cell * 3f))
                drawRect(fujiSnow, Offset(fujiX - cell * 6f, groundTop - cell * 16f), Size(cell * 3f, cell * 2f))
                drawRect(fujiSnow, Offset(fujiX - cell * 1.5f, groundTop - cell * 16f), Size(cell * 3f, cell * 3f))
                drawRect(fujiSnow, Offset(fujiX + cell * 3f, groundTop - cell * 16f), Size(cell * 3f, cell * 2f))

                // Crisp mini 2-tier vermilion-and-ivory pagoda on the right flank.
                val wallColor = Color(bc.getOrElse(4) { 0xFFFFF2F6L })
                val roofColor = Color(bc.getOrElse(5) { 0xFFD84248L })
                val spireColor = Color(0xFFFFD847L)
                val px = floor(w * 0.81f / cell) * cell
                // Tier 1 walls, doorway & upturned roof
                drawRect(wallColor, Offset(px - cell * 4f, groundTop - cell * 5f), Size(cell * 8f, cell * 5f))
                drawRect(roofColor, Offset(px - cell, groundTop - cell * 3f), Size(cell * 2f, cell * 3f))
                drawRect(roofColor, Offset(px - cell * 6f, groundTop - cell * 7f), Size(cell * 12f, cell * 2f))
                drawRect(roofColor, Offset(px - cell * 4.5f, groundTop - cell * 8f), Size(cell * 9f, cell))
                drawRect(roofColor, Offset(px - cell * 6.5f, groundTop - cell * 7.5f), Size(cell, cell))
                drawRect(roofColor, Offset(px + cell * 5.5f, groundTop - cell * 7.5f), Size(cell, cell))
                // Tier 2 walls & upturned roof
                drawRect(wallColor, Offset(px - cell * 3f, groundTop - cell * 12f), Size(cell * 6f, cell * 4f))
                drawRect(roofColor, Offset(px - cell * 5f, groundTop - cell * 14f), Size(cell * 10f, cell * 2f))
                drawRect(roofColor, Offset(px - cell * 3.5f, groundTop - cell * 15f), Size(cell * 7f, cell))
                drawRect(roofColor, Offset(px - cell * 5.5f, groundTop - cell * 14.5f), Size(cell, cell))
                drawRect(roofColor, Offset(px + cell * 4.5f, groundTop - cell * 14.5f), Size(cell, cell))
                // Golden spire
                drawRect(spireColor, Offset(px - cell * 1.5f, groundTop - cell * 16f), Size(cell * 3f, cell))
                drawRect(spireColor, Offset(px - cell * 0.5f, groundTop - cell * 20f), Size(cell, cell * 4f))

                // 5 gently drifting pink sakura petals outside the track ring.
                val petalDark = Color(0xFFFF6FA2L)
                val petalLight = Color(0xFFFFB2CEL)
                val petalX = floatArrayOf(0.20f, 0.37f, 0.63f, 0.80f, 0.12f)
                val petalYMin = floatArrayOf(0.10f, 0.02f, 0.02f, 0.10f, 0.66f)
                val petalSpan = floatArrayOf(0.22f, 0.08f, 0.08f, 0.22f, 0.16f)
                for (i in petalX.indices) {
                    val fall = ((time * (0.12f + (i % 2) * 0.04f) + i * 0.21f) % 1f)
                    val pX = w * petalX[i] + sin(time * 1.1f + i * 1.7f) * cell * 2.2f
                    val pY = h * (petalYMin[i] + fall * petalSpan[i])
                    val main = if (i % 2 == 0) petalDark else petalLight
                    val glint = if (i % 2 == 0) petalLight else fujiSnow
                    drawRect(main, Offset(pX, pY), Size(cell * 2f, cell), alpha = 0.92f)
                    drawRect(glint, Offset(pX + cell * 0.5f, pY - cell * 0.5f), Size(cell, cell), alpha = 0.9f)
                }
            }
            if (hasFabrik) {
                val fc = scene.backdrop!!.colors
                val w = size.width
                val pipeDark = Color(0xFF3E4A66L)
                val pipeBody = Color(0xFF6B7B99L)
                val pipeLight = Color(0xFFAEBBD4L)
                val starGold = Color(0xFFFFE8A8L)
                val winAmber = Color(fc.getOrElse(3) { 0xFFFFB866L })
                val valveCoral = Color(0xFFFF7A52L)
                val coolantCyan = Color(0xFF68E8D8L)

                // Gestufter Pflaume→Altrosa→Koralle→Pfirsich Abenddunst mit Pixel-Dithering.
                val bandColors = arrayOf(
                    Color(0xFF5C3468L),
                    Color(0xFF984B78L),
                    Color(0xFFE88264L),
                    Color(0xFFF6A472L)
                )
                val bandAlphas = floatArrayOf(0.18f, 0.26f, 0.36f, 0.44f)
                val bandH = cell * 7f
                val topBandY = groundTop - bandH * bandColors.size
                val dith = cell
                val dithCols = (w / dith).toInt() + 1
                for (b in bandColors.indices) {
                    val by = topBandY + b * bandH
                    drawRect(bandColors[b], Offset(0f, by), Size(w, bandH + cell), alpha = bandAlphas[b])
                    for (col in 0 until dithCols) {
                        if (col % 2 == 0) {
                            drawRect(bandColors[b], Offset(col * dith, by - dith), Size(dith, dith), alpha = bandAlphas[b] * 0.55f)
                        } else {
                            drawRect(bandColors[b], Offset(col * dith, by - dith * 2f), Size(dith, dith), alpha = bandAlphas[b] * 0.30f)
                        }
                    }
                }

                // Langsam drehendes Zahnrad hinter der unteren linken Flanke.
                val gearCx = floor(w * 0.22f / cell) * cell
                val gearCy = groundTop - cell * 11f
                val gearR = cell * 9f
                val gearAngle = time * 0.18f
                val gearCol = Color(0xFF282E4CL)
                for (t in 0 until 8) {
                    val a = gearAngle + t * (kotlin.math.PI.toFloat() / 4f)
                    val tx = floor((gearCx + kotlin.math.cos(a) * gearR) / cell) * cell - cell
                    val ty = floor((gearCy + kotlin.math.sin(a) * gearR) / cell) * cell - cell
                    drawRect(gearCol, Offset(tx, ty), Size(cell * 3f, cell * 3f))
                }
                for (s in 0 until 12) {
                    val a = gearAngle + s * (kotlin.math.PI.toFloat() / 6f)
                    val rx = floor((gearCx + kotlin.math.cos(a) * gearR * 0.72f) / cell) * cell - cell
                    val ry = floor((gearCy + kotlin.math.sin(a) * gearR * 0.72f) / cell) * cell - cell
                    drawRect(gearCol, Offset(rx, ry), Size(cell * 2.5f, cell * 2.5f))
                }

                // Goldene Pixel-Kreuzsterne oben links/rechts außerhalb der Bahn.
                for (i in 0 until 8) {
                    val sx = floor((if (i % 2 == 0) 0.10f + (i * 0.045f) else 0.72f + ((i - 1) * 0.032f)) * w / cell) * cell
                    val sy = floor((0.08f + (i % 4) * 0.06f) * size.height / cell) * cell
                    val twinkle = 0.45f + 0.55f * (0.5f + 0.5f * sin(time * (1.3f + i * 0.3f) + i))
                    if (i % 2 == 0) {
                        drawRect(starGold, Offset(sx - cell, sy), Size(cell * 3f, cell), alpha = twinkle * 0.8f)
                        drawRect(starGold, Offset(sx, sy - cell), Size(cell, cell * 3f), alpha = twinkle * 0.8f)
                        drawRect(Color.White, Offset(sx, sy), Size(cell, cell), alpha = twinkle)
                    } else {
                        drawRect(starGold, Offset(sx, sy), Size(cell, cell), alpha = twinkle)
                    }
                }

                // Linkes Rohr: hoher Kesselschornstein mit Haube, Dampf & Bernstein-Manometer.
                val lx = floor(w * 0.09f / cell) * cell
                val pw = cell * 6f
                val lph = cell * 24f
                val lpt = groundTop - lph
                val puffLift = ((time * 0.38f) % 1f) * cell * 9f
                drawRect(Color(0xFFF6C6BEL), Offset(lx - cell, lpt - cell * 5f - puffLift), Size(cell * 6f, cell * 2.5f), alpha = (1f - puffLift / (cell * 9f)) * 0.6f)
                drawRect(WearOutlineColor, Offset(lx - cell, lpt - cell), Size(pw + cell * 2f, lph + cell))
                drawRect(WearOutlineColor, Offset(lx - cell * 2f, lpt - cell * 2.5f), Size(pw + cell * 4f, cell * 3f))
                drawRect(pipeDark, Offset(lx, lpt), Size(pw, lph))
                drawRect(pipeBody, Offset(lx, lpt), Size(pw * 0.72f, lph))
                drawRect(pipeLight, Offset(lx + cell, lpt), Size(cell * 1.5f, lph))
                drawRect(pipeBody, Offset(lx - cell, lpt - cell * 1.5f), Size(pw + cell * 2f, cell * 1.5f))
                drawRect(pipeLight, Offset(lx - cell, lpt - cell * 1.5f), Size(pw + cell * 2f, cell * 0.8f))
                drawRect(WearOutlineColor, Offset(lx - cell * 2f, lpt + cell * 7f), Size(pw + cell * 4f, cell * 3.5f))
                drawRect(pipeBody, Offset(lx - cell, lpt + cell * 8f), Size(pw + cell * 2f, cell * 1.8f))
                drawRect(WearOutlineColor, Offset(lx + cell, lpt + cell * 13f), Size(cell * 4f, cell * 4f))
                drawRect(winAmber, Offset(lx + cell * 1.6f, lpt + cell * 13.6f), Size(cell * 2.8f, cell * 2.8f))

                // Rechtes Rohr: L-Winkel-Rohr mit `+`-Ventilrad & eiszyanfarbenem Schauglas.
                val rx = floor(w * 0.84f / cell) * cell
                val rph = cell * 19f
                val rpt = groundTop - rph
                drawRect(WearOutlineColor, Offset(rx - cell, rpt - cell), Size(pw + cell * 2f, rph + cell))
                drawRect(pipeDark, Offset(rx, rpt), Size(pw, rph))
                drawRect(pipeBody, Offset(rx, rpt), Size(pw * 0.72f, rph))
                drawRect(pipeLight, Offset(rx + cell, rpt), Size(cell * 1.5f, rph))
                drawRect(WearOutlineColor, Offset(rx - cell * 2f, rpt + cell * 4f), Size(pw + cell * 4f, cell * 3.5f))
                drawRect(pipeBody, Offset(rx - cell, rpt + cell * 5f), Size(pw + cell * 2f, cell * 1.8f))
                drawRect(WearOutlineColor, Offset(rx + cell * 1.2f, rpt + cell * 9.5f), Size(cell * 3.6f, cell * 5f))
                drawRect(coolantCyan, Offset(rx + cell * 1.8f, rpt + cell * 10.2f), Size(cell * 2.4f, cell * 3.6f))
                drawRect(Color.White, Offset(rx + cell * 2f, rpt + cell * 10.5f), Size(cell, cell))
                // Kleines korallenfarbenes `+`-Ventil links am rechten Rohr
                drawRect(valveCoral, Offset(rx - cell * 2.6f, rpt + cell * 11f), Size(cell * 2.4f, cell))
                drawRect(valveCoral, Offset(rx - cell * 1.9f, rpt + cell * 10.2f), Size(cell, cell * 2.6f))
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
