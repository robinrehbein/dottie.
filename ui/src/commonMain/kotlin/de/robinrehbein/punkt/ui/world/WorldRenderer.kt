package de.robinrehbein.punkt.ui.world

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import de.robinrehbein.punkt.game.BackdropKind
import de.robinrehbein.punkt.game.DayCycle
import de.robinrehbein.punkt.game.DeathCause
import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.Ground
import de.robinrehbein.punkt.game.Prop
import de.robinrehbein.punkt.game.PropShape
import de.robinrehbein.punkt.game.PropSprites
import de.robinrehbein.punkt.game.BlockPart
import de.robinrehbein.punkt.game.BlockPattern
import de.robinrehbein.punkt.game.BevelPaint
import de.robinrehbein.punkt.game.TrackStyle
import de.robinrehbein.punkt.game.ZoneMotif
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SkinPaint
import de.robinrehbein.punkt.game.SkinState
import de.robinrehbein.punkt.game.TimingGame
import de.robinrehbein.punkt.game.TrackMarks
import de.robinrehbein.punkt.game.TrailId
import de.robinrehbein.punkt.game.TrailRects
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Die Spielwelt: Himmel, Wolken, Kulisse, Boden, Perlenketten-Bahn und
 * der Pixel-Vogel — alles als Rechtecke auf einem Canvas.
 *
 * Diese Datei lag bis v2.24 in :app und war damit Android-only; der
 * iOS-Port zeichnete dieselben Rechtecke ein zweites Mal mit SpriteKit.
 * Hier steht sie im geteilten Modul: derselbe Code fuer beide
 * Oberflaechen.
 *
 * Sie kennt weder Texte noch Knoepfe noch Werbung — nur `:core` und
 * Compose-Zeichenbefehle. Genau deshalb laesst sie sich teilen.
 *
 * Himmel, Wolken, Requisiten und Boden kommen aus [ScenePaint]: Die
 * Kulisse ist Daten, kein Zeichencode. Welche Himmelsstufe zu einem Score
 * gehoert, rechnet [SkinPaint.skyStage] — der Zaehler laeuft im Umlauf,
 * nach der Nacht geht es zurueck Richtung Tag.
 */

/**
 * Lage der Kreisbahn im Bild: Mitte und Radius. Eine Quelle für alles,
 * was sich am Ring ausrichten muss (Todesursache, Hinweis, Hand) — damit
 * niemand die Zahlen aus [drawTimingWorld] abschreibt.
 */
data class RingGeometry(val cx: Float, val cy: Float, val radius: Float)

/** Die Kreisbahn für eine Bildgröße: Mitte bei 44 % der Höhe, Radius min(0,36 w; 0,28 h). */
fun ringGeometry(size: Size): RingGeometry = RingGeometry(
    cx = size.width / 2f,
    cy = size.height * 0.44f,
    radius = min(size.width * 0.36f, size.height * 0.28f)
)

internal inline fun DrawScope.withOptionalSaveLayer(
    enabled: Boolean,
    bounds: () -> Rect,
    paint: () -> Paint,
    block: DrawScope.() -> Unit
) {
    if (!enabled) {
        block()
        return
    }
    drawContext.canvas.saveLayer(bounds(), paint())
    try {
        block()
    } finally {
        drawContext.canvas.restore()
    }
}

fun DrawScope.drawTimingWorld(
    game: TimingGame,
    fx: FxState,
    skin: SkinId,
    scene: SceneId,
    hour: Int,
    month: Int,
    trail: TrailId = TrailId.KEINE
) {
    val h = size.height
    val w = size.width
    if (!hasDrawableBounds(w, h)) return
    val cell = floor(h / 220f).coerceAtLeast(2f)
    val kulisse = ScenePaint.of(scene)

    // Screen-Shake beim Tod
    val shake = if (fx.shakeTime > 0f && !fx.reducedMotion) {
        val strength = fx.shakeTime * 28f
        Offset(
            (sin(fx.shakeTime * 91f) * strength),
            (sin(fx.shakeTime * 77f) * strength)
        )
    } else {
        Offset.Zero
    }

    translate(shake.x, shake.y) {
        // Himmel färbt sich mit jeder 5er-Stufe weiter Richtung Nacht —
        // welche sieben Töne das sind, sagt die Kulisse. Alles andere in
        // der Welt folgt dem Himmel über DayCycle: Dunst, Wolkentönung,
        // Sonne und Mond, Sterne, Lichter und der Schleier der Nacht.
        val phase = if (fx.skyPhase >= 0f) fx.skyPhase else SkinPaint.skyStage(game.score).toFloat()
        val night = DayCycle.night(phase)
        val time = game.elapsed
        val sky = Color(DayCycle.sky(scene, phase))
        drawRect(color = sky, topLeft = Offset(-40f, -40f), size = Size(w + 80f, h + 80f))

        val cx = w / 2f
        val cy = h * 0.44f
        val radius = min(w * 0.36f, h * 0.28f)
        val groundY = ScenePaint.groundY(h)
        val frame = updateWorldFrame(fx.worldFrame, time, cell, night, cx, cy, radius, groundY, sky)

        // Im WELTRAUM stehen eigene Sterne und keine Sonne; in TIEFSEE,
        // POLARLICHT, VULKAN und FABRIK gibt es ebenfalls keine helle Tagessonne.
        if (kulisse.backdrop?.kind != BackdropKind.STERNENHIMMEL &&
            kulisse.backdrop?.kind != BackdropKind.RIFF &&
            kulisse.backdrop?.kind != BackdropKind.AURORA &&
            kulisse.backdrop?.kind != BackdropKind.VULKANKETTE &&
            kulisse.backdrop?.kind != BackdropKind.FABRIK
        ) {
            drawNightStars(night, time, cell)
            drawSkyBody(phase, sky, time, cell)
        }
        // Hinter allem: die ferne Ebene der Welt, im Dunst der Stufe.
        drawBackdrop(kulisse.backdrop, DayCycle.backdrop(scene, phase), time, cell, night)
        // Polarlichter leuchten eigenständig über dem Nachtschleier des Himmels — sauber über dem Ring.
        if (kulisse.backdrop?.kind == BackdropKind.AURORA) {
            drawAuroraCurtains(
                colors = kulisse.backdrop!!.colors,
                time = time,
                cell = cell,
                topY = h * 0.02f,
                bandHeight = h * 0.25f
            )
        }
        drawLife(kulisse.life, LifeLayer.HORIZONT, frame)

        // Wolken — im Vakuum, unter Wasser und in der klaren Polarnacht keine.
        // VULKAN bekommt dunkle, von unten glühende Aschewolken.
        when (kulisse.backdrop?.kind) {
            BackdropKind.RIFF, BackdropKind.AURORA -> Unit
            BackdropKind.VULKANKETTE -> {
                drawVolcanoAshClouds(
                    time = time,
                    cell = cell,
                    top = maxOf(frame.skyTop - h * 0.02f, 0f),
                    bottom = frame.skyBottom
                )
            }
            else -> {
                DayCycle.cloud(scene, phase)?.let { cloud ->
                    drawClouds(
                        Color(cloud), time, cell, top = maxOf(frame.skyTop - h * 0.02f, 0f), bottom = frame.skyBottom,
                        light = Color(DayCycle.cloudLight(scene, phase))
                    )
                }
            }
        }
        drawLife(kulisse.life, LifeLayer.HIMMEL, frame)

        // Vordergrund: Requisiten, Boden und was darauf unterwegs ist.
        // Nachts liegt ein Schleier darüber — als Farbfilter auf einer
        // Ebene, damit nur Gezeichnetes dunkler wird und nicht der Himmel
        // zwischen den Bäumen. Am Tag (Schleier 0) gibt es keine Ebene.
        val veil = DayCycle.veil(phase)
        withOptionalSaveLayer(
            enabled = veil > 0f,
            bounds = { fx.veilBoundsFor(-40f, frame.bandTop - h * 0.2f, w + 40f, h + 40f) },
            paint = {
                val tint = Color(DayCycle.veilColor(scene, phase))
                val mod = Color(
                    red = 1f - veil * (1f - tint.red),
                    green = 1f - veil * (1f - tint.green),
                    blue = 1f - veil * (1f - tint.blue)
                )
                fx.veilPaintFor(mod)
            }
        ) {
            drawScenery(game, cell, kulisse.props, night)
            drawLife(kulisse.life, LifeLayer.VOR_BODEN, frame)
            kulisse.ground?.let { drawGroundStrip(cell, it) }
            drawLife(kulisse.life, LifeLayer.BODEN, frame)
        }
        drawSceneryLights(game, cell, kulisse.props, night)
        drawLife(kulisse.life, LifeLayer.LICHT, frame)

        // Kreisbahn mit Zielzone, ggf. Fallen-Zone und Punkt. Worauf
        // getippt wird, sieht überall gleich aus — sonst wäre die Kulisse
        // ein Vorteil: Zone, Kern und Minen bleiben in jeder Welt dieselben.
        // Die Kulisse wechselt nur das Material der normalen Blöcke und ein
        // Motiv von ein paar Pixeln auf der Zone (ScenePaint.track).
        drawTrack(
            game,
            cx,
            cy,
            radius,
            cell,
            scene,
            zoneScale = zoneSpawnScale(fx.zoneSpawnAge),
            beckonZone = notYetBeckonZone(game.phase, fx.notYetTime),
            fx = fx
        )
        // == AP-22 start ==
        drawStartCoach(game, fx, cx, cy, radius, cell)
        // == /AP-22 ==
        // Unter dem Vogel, und auch im NEBEL: Dort entsteht nichts Neues,
        // aber was schon auf der Bahn liegt, klingt aus.
        drawTrail(game, fx, trail, cx, cy, radius, h * DOT_RADIUS_SHARE)
        if (game.isDotVisible) {
            drawStreakShimmer(game, cx, cy, radius, cell)
            drawTimingDot(game, fx, cx, cy, radius, skin, hour, month, cell, skinTrail = trail == TrailId.KEINE)
        }
        drawHitBursts(fx, cx, cy, radius, cell)
        drawThudPuff(fx, cx, radius, groundY, cell, scene)
        // == AP-23 nebel ==
        // Die Nebelbank liegt über dem Vogel: Er gleitet an ihrer Kontur
        // hinein und heraus. Grenzen allein aus der Engine.
        drawFogBank(game, cx, cy, radius, game.fogStart(), game.fogEnd(), kulisse.fog, fx)
        drawFogPuffs(game, fx, cx, cy, radius, kulisse.fog)
        // == /AP-23 ==
        if (fx.celebrateTime > 0f) {
            drawUnlockBurst(fx.celebrateTime, cx, cy, radius, cell, fx.reducedMotion)
        }
        // == AP-12 bomben ==
        drawTrapBoom(game, fx.deathTime, cx, cy, radius, cell)
        // == /AP-12 ==
    }

    // Weißer Blitz beim Aufprall
    if (fx.flashAlpha > 0f) {
        drawRect(color = Color.White.copy(alpha = screenFlashAlpha(fx.flashAlpha, fx.reducedMotion)))
    }
}

/**
 * Deckkraft eines Blitzes über das ganze Bild. Bei weniger Bewegung bleibt
 * nur ein Hauch: Der Tod soll noch zu sehen sein, aber nicht blenden.
 */
internal fun screenFlashAlpha(alpha: Float, reducedMotion: Boolean): Float =
    alpha.coerceIn(0f, 1f) * if (reducedMotion) REDUCED_FLASH_SHARE else 1f

private const val REDUCED_FLASH_SHARE = 0.12f

/**
 * Requisiten vor dem Boden. Die Szenerie driftet wie die Wolken nach
 * links — nur schneller, weil sie näher am Betrachter ist (Parallaxe) —
 * und wickelt rechts wieder ein. Dazu wiegt ein leichter Wind sie, pro
 * Requisite phasenversetzt.
 *
 * Welche Requisite an welchem Platz steht, sagt die Kulisse: Die Liste
 * wird zyklisch abgelaufen, genau wie der Bestand bisher k % 4 benutzt
 * hat. Der Akzent (Blütenfarbe, Fensterfarbe) wechselt eine Ebene
 * langsamer, also erst mit der nächsten Wiederholung.
 */
internal fun DrawScope.drawScenery(game: TimingGame, cell: Float, props: List<Prop>, night: Float = 0f) {
    val groundY = ScenePaint.groundY(size.height) + cell * 2f
    forEachProp(game.elapsed, cell, props) { k, prop, x, wind, accent ->
        drawProp(prop, x, groundY, size.height * prop.size, wind * prop.sway, cell, accent, night, k, game.elapsed)
    }
}

/**
 * Was an den Requisiten leuchtet, nach dem Nachtschleier gezeichnet: der
 * Lichtschein der Laternen und die hellen Fenster der Hochhäuser. Am Tag
 * leuchtet nichts, und die Funktion tut nichts.
 */
internal fun DrawScope.drawSceneryLights(game: TimingGame, cell: Float, props: List<Prop>, night: Float) {
    if (night <= 0.25f) return
    val a = ((night - 0.25f) / 0.5f).coerceIn(0f, 1f)
    val groundY = ScenePaint.groundY(size.height) + cell * 2f
    forEachProp(game.elapsed, cell, props) { k, prop, x, _, accent ->
        val s = size.height * prop.size
        when (prop.shape) {
            PropShape.LATERNE -> drawLanternGlow(x, groundY, s, cell, accent, a)
            PropShape.HOCHHAUS -> drawTowerWindows(x, groundY, s, cell, accent, night, k, game.elapsed)
            else -> Unit
        }
    }
}

/**
 * Läuft die Plätze der Requisiten ab: Die Szenerie driftet wie die Wolken
 * nach links — nur schneller, weil sie näher am Betrachter ist
 * (Parallaxe) — und wickelt rechts wieder ein. [block] bekommt Platz,
 * Requisite, Mitte (auf ganzen Pixeln, damit sie ohne Kantenflimmern
 * gleitet), Windausschlag und Akzentfarbe.
 */
private inline fun DrawScope.forEachProp(
    time: Float,
    cell: Float,
    props: List<Prop>,
    block: (k: Int, prop: Prop, x: Float, wind: Float, accent: Color) -> Unit
) {
    // Im WELTRAUM treibt vor den Sternen nichts.
    if (props.isEmpty() || !hasDrawableBounds(size.width, size.height)) return
    val w = size.width
    val drift = time * size.height * 0.016f
    // Locker gestellt: zwei, höchstens drei Requisiten zugleich im Bild.
    // Die Abstände schwanken je Platz etwas, damit die Reihe nicht wie
    // gestempelt aussieht. Die Anzahl ist ein Vielfaches der Liste, sonst
    // stünden am Umbruch zwei gleiche Requisiten nebeneinander.
    val spacing = w * PROP_SPACING
    var count = props.size
    while (count * spacing < w + spacing * 2f) count += props.size
    val total = spacing * count
    for (k in 0 until count) {
        val jitter = PROP_JITTER[k % PROP_JITTER.size] * spacing
        val x = ((k * spacing + jitter - drift) % total + total) % total - spacing
        val wind = sin(time * 1.4f + k * 1.7f) * cell * 0.6f
        val prop = props[k % props.size]
        val accent = if (prop.accents.isEmpty()) {
            Color.Transparent
        } else {
            Color(prop.accents[(k / props.size) % prop.accents.size])
        }
        block(k, prop, x.roundToInt().toFloat(), wind, accent)
    }
}

/** Abstand der Requisiten als Anteil der Bildbreite (früher 0,26: zu voll). */
private const val PROP_SPACING = 0.42f

/** Feste Versätze je Platz, als Anteil des Abstands. */
private val PROP_JITTER = floatArrayOf(0f, 0.18f, -0.12f, 0.08f, -0.2f, 0.14f, -0.05f, 0.1f)

/** Verteilt eine Requisite auf die Zeichnung ihrer Form. */
internal fun DrawScope.drawProp(
    prop: Prop,
    cx: Float,
    groundY: Float,
    s: Float,
    sway: Float,
    cell: Float,
    accent: Color,
    night: Float = 0f,
    slot: Int = 0,
    time: Float = 0f
) {
    val dark = Color(prop.dark)
    val body = Color(prop.body)
    val light = Color(prop.light)
    val stem = Color(prop.stem)
    val stemShade = Color(prop.stemShade)
    when (prop.shape) {
        PropShape.BAUM -> drawPixelTree(cx, groundY, s, sway, cell, dark, body, light, stem, stemShade)
        PropShape.BLUME -> drawPixelFlower(cx, groundY, s, sway, cell, dark, body, light, accent)
        PropShape.STRAUCH -> drawPixelBush(cx, groundY, s, sway, cell, dark, body, light)
        PropShape.KAKTUS -> drawPixelCactus(cx, groundY, s, sway, cell, dark, body, light, accent)
        PropShape.WELLE -> drawBreaker(prop, cx, groundY, cell)
        PropShape.NADELBAUM ->
            drawPixelFir(cx, groundY, s, sway, cell, dark, body, light, stem, stemShade, accent)
        PropShape.HOCHHAUS -> drawPixelTower(cx, groundY, s, cell, dark, body, light, accent, night, slot)
        // Der Fels ist ein Findling aus PropSprites, keine Kastentabelle
        // mehr. ScenePaint.ROCK_PARTS bleibt für den Paritäts-Vertrag
        // (ParityVectors) bestehen; gezeichnet wird er nirgends mehr —
        // die Uhr zeichnet keine Requisiten, und CardPlan/CardStyle
        // nennen die Tabelle nur als Vorbild.
        PropShape.FELS -> drawBoulder(prop, cx, groundY, cell)
        PropShape.LATERNE ->
            drawBlockParts(ScenePaint.LANTERN_PARTS, cx, groundY, s, sway, cell,
                dark, body, light, accent)
        PropShape.INSEL ->
            drawPixelIsland(cx, groundY, s, sway, cell, dark, body, light, stem, stemShade, accent)
        PropShape.VULKAN -> drawPixelVolcano(cx, groundY, s, cell, dark, body, light, accent)
        PropShape.KORALLE -> drawPixelCoral(cx, groundY, s, sway, cell, dark, body, light, slot)
        PropShape.TORII -> drawPixelTorii(cx, groundY, s, cell, dark, body, light, accent)
        PropShape.EISKUPPEL -> drawPixelIceDome(cx, groundY, s, cell, dark, body, light, slot)
        PropShape.ROHR -> drawPixelPipe(cx, groundY, s, cell, dark, body, light, accent, slot, time)
    }
}

private fun DrawScope.drawPixelVolcano(
    cx: Float, groundY: Float, s: Float, cell: Float,
    dark: Color, body: Color, light: Color, lava: Color
) {
    // Asymmetrische, gezackte Obsidian-Basaltklippe mit glühender Magma-Spalte und Lavapool am Fuß.
    val baseW = s * 1.65f
    val hgt = s * 1.22f
    val cW = baseW * 0.42f
    val cH = hgt * 1.15f
    val lW = baseW * 0.34f
    val lH = hgt * 0.85f
    val rW = baseW * 0.36f
    val rH = hgt * 0.55f

    // Kontur-Durchgang für geschlossene Silhouette ohne innere Fugen.
    drawRect(OutlineColor, Offset(cx - baseW * 0.50f - cell, groundY - lH * 0.52f - cell), Size(lW + cell * 2f, lH * 0.52f + cell))
    drawRect(OutlineColor, Offset(cx - baseW * 0.42f - cell, groundY - lH * 0.82f - cell), Size(lW * 0.66f + cell * 2f, lH * 0.32f + cell))
    drawRect(OutlineColor, Offset(cx - baseW * 0.35f - cell, groundY - lH - cell), Size(lW * 0.36f + cell * 2f, lH * 0.22f + cell))

    drawRect(OutlineColor, Offset(cx - cW * 0.52f - cell, groundY - cH * 0.56f - cell), Size(cW + cell * 2f, cH * 0.56f + cell))
    drawRect(OutlineColor, Offset(cx - cW * 0.38f - cell, groundY - cH * 0.84f - cell), Size(cW * 0.72f + cell * 2f, cH * 0.30f + cell))
    drawRect(OutlineColor, Offset(cx - cW * 0.22f - cell, groundY - cH - cell), Size(cW * 0.40f + cell * 2f, cH * 0.20f + cell))

    drawRect(OutlineColor, Offset(cx + baseW * 0.14f - cell, groundY - rH * 0.62f - cell), Size(rW + cell * 2f, rH * 0.62f + cell))
    drawRect(OutlineColor, Offset(cx + baseW * 0.20f - cell, groundY - rH - cell), Size(rW * 0.58f + cell * 2f, rH * 0.42f + cell))

    // Linke Basalt-Spitze
    val lx = cx - baseW * 0.50f
    drawRect(body, Offset(lx, groundY - lH * 0.52f), Size(lW, lH * 0.52f))
    drawRect(light, Offset(lx, groundY - lH * 0.52f), Size(lW * 0.28f, lH * 0.52f))
    drawRect(body, Offset(cx - baseW * 0.42f, groundY - lH * 0.82f), Size(lW * 0.66f, lH * 0.32f))
    drawRect(light, Offset(cx - baseW * 0.42f, groundY - lH * 0.82f), Size(lW * 0.24f, lH * 0.32f))
    drawRect(light, Offset(cx - baseW * 0.35f, groundY - lH), Size(lW * 0.36f, lH * 0.22f))

    // Hohe mittlere Klippe
    val mx = cx - cW * 0.52f
    drawRect(body, Offset(mx, groundY - cH * 0.56f), Size(cW, cH * 0.56f))
    drawRect(light, Offset(mx, groundY - cH * 0.56f), Size(cW * 0.22f, cH * 0.56f))
    drawRect(dark, Offset(mx + cW * 0.58f, groundY - cH * 0.56f), Size(cW * 0.42f, cH * 0.56f))
    drawRect(body, Offset(cx - cW * 0.38f, groundY - cH * 0.84f), Size(cW * 0.72f, cH * 0.30f))
    drawRect(dark, Offset(cx + cW * 0.06f, groundY - cH * 0.84f), Size(cW * 0.28f, cH * 0.30f))
    drawRect(light, Offset(cx - cW * 0.22f, groundY - cH), Size(cW * 0.40f, cH * 0.20f))

    // Niedrige rechte Schulter
    val rx = cx + baseW * 0.14f
    drawRect(dark, Offset(rx, groundY - rH * 0.62f), Size(rW, rH * 0.62f))
    drawRect(body, Offset(rx, groundY - rH * 0.62f), Size(rW * 0.30f, rH * 0.62f))
    drawRect(dark, Offset(cx + baseW * 0.20f, groundY - rH), Size(rW * 0.58f, rH * 0.42f))
    drawRect(body, Offset(cx + baseW * 0.20f, groundY - rH), Size(rW * 0.22f, rH * 0.42f))

    // Diagonale glühende Magma-Spalte durch den Fels
    val coreGold = Color(0xFFFFD847)
    val hotWhite = Color(0xFFFFF4C4)
    val fissureW = (cell * 1.4f).coerceAtLeast(2f)
    drawRect(lava, Offset(cx - cell * 0.6f, groundY - cH * 0.72f), Size(fissureW, cH * 0.20f))
    drawRect(lava, Offset(cx + cell * 0.2f, groundY - cH * 0.54f), Size(fissureW * 1.1f, cH * 0.20f))
    drawRect(coreGold, Offset(cx + cell * 0.5f, groundY - cH * 0.52f), Size(fissureW * 0.55f, cH * 0.18f))
    drawRect(lava, Offset(cx - cell * 0.2f, groundY - cH * 0.36f), Size(fissureW * 1.2f, cH * 0.20f))
    drawRect(coreGold, Offset(cx + cell * 0.1f, groundY - cH * 0.34f), Size(fissureW * 0.6f, cH * 0.18f))
    drawRect(lava, Offset(cx + cell * 0.6f, groundY - cH * 0.18f), Size(fissureW * 1.3f, cH * 0.18f))

    // Blubbernder Lavapool am Fuß der Spalte
    val poolW = baseW * 0.42f
    drawRect(lava, Offset(cx - poolW * 0.30f, groundY - cell * 2.2f), Size(poolW, cell * 2.2f))
    drawRect(coreGold, Offset(cx - poolW * 0.14f, groundY - cell * 1.8f), Size(poolW * 0.58f, cell * 1.4f))
    drawRect(hotWhite, Offset(cx, groundY - cell * 1.4f), Size(poolW * 0.24f, cell * 0.9f))

    // Zwei feine Glut-Funken über der Spalte
    drawRect(coreGold, Offset(cx - cell * 2.4f, groundY - cH - cell * 2.6f), Size(cell * 1.1f, cell * 1.1f))
    drawRect(lava, Offset(cx + cell * 2.8f, groundY - cH * 0.85f - cell * 3.8f), Size(cell, cell))
}

private fun DrawScope.drawPixelCoral(
    cx: Float, groundY: Float, s: Float, sway: Float, cell: Float,
    dark: Color, body: Color, light: Color, slot: Int
) {
    val swayX = sway * 0.35f
    if (slot % 2 == 0) {
        // Organisches, mehrästiges Geweihkorallen-Riff (kein Dreizack!)
        val tW = s * 0.26f
        val h1 = s * 1.15f
        val glowTip = Color(0xFFFFC8E6)
        // Konturen
        drawRect(OutlineColor, Offset(cx - tW * 0.6f - cell, groundY - h1 * 0.55f - cell), Size(tW * 1.2f + cell * 2f, h1 * 0.55f + cell))
        drawRect(OutlineColor, Offset(cx - s * 0.62f + swayX * 0.5f - cell, groundY - h1 * 0.88f - cell), Size(tW * 0.9f + cell * 2f, h1 * 0.58f + cell * 2f))
        drawRect(OutlineColor, Offset(cx - s * 0.44f + swayX * 0.3f - cell, groundY - h1 * 0.52f - cell), Size(s * 0.52f + cell * 2f, tW * 0.82f + cell * 2f))
        drawRect(OutlineColor, Offset(cx - s * 0.16f + swayX * 0.8f - cell, groundY - h1 * 1.24f - cell), Size(tW * 0.95f + cell * 2f, h1 * 0.78f + cell * 2f))
        drawRect(OutlineColor, Offset(cx + s * 0.12f + swayX * 0.4f - cell, groundY - h1 * 0.66f - cell), Size(s * 0.50f + cell * 2f, tW * 0.78f + cell * 2f))
        drawRect(OutlineColor, Offset(cx + s * 0.42f + swayX * 0.6f - cell, groundY - h1 * 1.04f - cell), Size(tW * 0.82f + cell * 2f, h1 * 0.48f + cell * 2f))
        drawRect(OutlineColor, Offset(cx + s * 0.22f + swayX * 0.9f - cell, groundY - h1 * 1.12f - cell), Size(tW * 0.68f + cell * 2f, h1 * 0.32f + cell * 2f))
        // Körper & Schattenseiten
        drawRect(dark, Offset(cx - tW * 0.6f, groundY - h1 * 0.55f), Size(tW * 1.2f, h1 * 0.55f))
        drawRect(body, Offset(cx - tW * 0.6f, groundY - h1 * 0.55f), Size(tW * 0.82f, h1 * 0.55f))
        // Linker Ast
        drawRect(body, Offset(cx - s * 0.44f + swayX * 0.3f, groundY - h1 * 0.52f), Size(s * 0.52f, tW * 0.82f))
        drawRect(body, Offset(cx - s * 0.62f + swayX * 0.5f, groundY - h1 * 0.88f), Size(tW * 0.9f, h1 * 0.58f))
        drawRect(light, Offset(cx - s * 0.62f + swayX * 0.5f, groundY - h1 * 0.88f), Size(tW * 0.9f, cell * 2.2f))
        drawRect(glowTip, Offset(cx - s * 0.56f + swayX * 0.5f, groundY - h1 * 0.88f), Size(cell * 1.6f, cell * 1.2f))
        // Hoher Mittelast mit Nebenspross
        drawRect(body, Offset(cx - s * 0.16f + swayX * 0.8f, groundY - h1 * 1.24f), Size(tW * 0.95f, h1 * 0.78f))
        drawRect(dark, Offset(cx - s * 0.16f + tW * 0.55f + swayX * 0.8f, groundY - h1 * 1.05f), Size(tW * 0.40f, h1 * 0.59f))
        drawRect(light, Offset(cx - s * 0.16f + swayX * 0.8f, groundY - h1 * 1.24f), Size(tW * 0.95f, cell * 2.4f))
        drawRect(glowTip, Offset(cx - s * 0.10f + swayX * 0.8f, groundY - h1 * 1.24f), Size(cell * 1.6f, cell * 1.2f))
        // Rechter Ast & kleiner Zweig
        drawRect(body, Offset(cx + s * 0.12f + swayX * 0.4f, groundY - h1 * 0.66f), Size(s * 0.50f, tW * 0.78f))
        drawRect(body, Offset(cx + s * 0.42f + swayX * 0.6f, groundY - h1 * 1.04f), Size(tW * 0.82f, h1 * 0.48f))
        drawRect(light, Offset(cx + s * 0.42f + swayX * 0.6f, groundY - h1 * 1.04f), Size(tW * 0.82f, cell * 2f))
        drawRect(glowTip, Offset(cx + s * 0.46f + swayX * 0.6f, groundY - h1 * 1.04f), Size(cell * 1.4f, cell))
        drawRect(body, Offset(cx + s * 0.22f + swayX * 0.9f, groundY - h1 * 1.12f), Size(tW * 0.68f, h1 * 0.32f))
        drawRect(light, Offset(cx + s * 0.22f + swayX * 0.9f, groundY - h1 * 1.12f), Size(tW * 0.68f, cell * 1.6f))
    } else {
        // Wogender Tiefsee-Seetang mit biolumineszenter Seeanemone auf Fels
        val rockDark = Color(0xFF142E48)
        val rockMid = Color(0xFF214666)
        val kelpDark = Color(0xFF1A6878)
        val kelpMid = Color(0xFF2E9AB0)
        val kelpGlow = Color(0xFF72F2FF)
        val anemone = Color(0xFFFF7CD0)
        val heights = floatArrayOf(s * 1.35f, s * 1.75f, s * 1.10f)
        val offsets = floatArrayOf(-s * 0.42f, 0f, s * 0.40f)
        for (i in offsets.indices) {
            val segs = 5
            val segH = heights[i] / segs
            for (k in 0 until segs) {
                val frac = k.toFloat() / segs
                val bx = cx + offsets[i] + sway * (0.3f + frac * 1.8f) + (if (k % 2 == 0) -cell * 0.6f else cell * 0.6f)
                val by = groundY - (k + 1) * segH
                val sw = cell * 2.4f
                drawRect(OutlineColor, Offset(bx - sw / 2f - cell, by - cell * 0.6f), Size(sw + cell * 2f, segH + cell * 1.2f))
                drawRect(if (k == segs - 1) kelpGlow else if (k >= 2) kelpMid else kelpDark, Offset(bx - sw / 2f, by), Size(sw, segH + 1f))
            }
        }
        // Kleiner Riff-Fels mit leuchtender Seeanemone davor
        drawRect(OutlineColor, Offset(cx - s * 0.56f - cell, groundY - s * 0.34f - cell), Size(s * 1.12f + cell * 2f, s * 0.34f + cell))
        drawRect(rockDark, Offset(cx - s * 0.56f, groundY - s * 0.34f), Size(s * 1.12f, s * 0.34f))
        drawRect(rockMid, Offset(cx - s * 0.48f, groundY - s * 0.34f), Size(s * 0.68f, s * 0.16f))
        // Leuchtende Anemonen-Fühler
        for (a in -1..1) {
            val ax = cx + a * cell * 2.2f
            drawRect(anemone, Offset(ax - cell * 0.6f, groundY - s * 0.48f), Size(cell * 1.2f, s * 0.16f))
            drawRect(Color(0xFFFFD8F2), Offset(ax - cell * 0.6f, groundY - s * 0.50f), Size(cell * 1.2f, cell))
        }
    }
}

private fun DrawScope.drawPixelTorii(
    cx: Float, groundY: Float, s: Float, cell: Float,
    dark: Color, body: Color, light: Color, cap: Color
) {
    val span = s * 1.55f
    val hgt = s * 2.0f
    val postW = s * 0.22f
    val left = cx - span * 0.35f
    val right = cx + span * 0.35f - postW
    drawRect(OutlineColor, Offset(left - cell, groundY - hgt - cell), Size(postW + cell * 2f, hgt + cell))
    drawRect(OutlineColor, Offset(right - cell, groundY - hgt - cell), Size(postW + cell * 2f, hgt + cell))
    drawRect(body, Offset(left, groundY - hgt), Size(postW, hgt))
    drawRect(body, Offset(right, groundY - hgt), Size(postW, hgt))
    drawRect(dark, Offset(left + postW * 0.5f, groundY - hgt), Size(postW * 0.5f, hgt))
    drawRect(dark, Offset(right + postW * 0.5f, groundY - hgt), Size(postW * 0.5f, hgt))
    // Dunkle Sockelsteine
    drawRect(cap, Offset(left - cell * 0.4f, groundY - cell * 2f), Size(postW + cell * 0.8f, cell * 2f))
    drawRect(cap, Offset(right - cell * 0.4f, groundY - cell * 2f), Size(postW + cell * 0.8f, cell * 2f))
    // Oberer Kasagi-Balken mit aufwärts geschwungenen Ecken
    drawRect(OutlineColor, Offset(cx - span / 2f - cell, groundY - hgt - cell * 2f), Size(span + cell * 2f, s * 0.22f + cell * 2f))
    drawRect(body, Offset(cx - span / 2f, groundY - hgt), Size(span, s * 0.22f))
    drawRect(cap, Offset(cx - span * 0.56f, groundY - hgt - cell * 2f), Size(span * 1.12f, cell * 2f))
    drawRect(cap, Offset(cx - span * 0.62f, groundY - hgt - cell * 3.2f), Size(cell * 2.2f, cell * 1.8f))
    drawRect(cap, Offset(cx + span * 0.62f - cell * 2.2f, groundY - hgt - cell * 3.2f), Size(cell * 2.2f, cell * 1.8f))
    // Unterer Nuki-Querbalken + dunkles Namensschild (Gakuzuka)
    drawRect(OutlineColor, Offset(cx - span * 0.44f - cell * 0.5f, groundY - hgt + s * 0.44f), Size(span * 0.88f + cell, s * 0.16f + cell * 0.8f))
    drawRect(light, Offset(cx - span * 0.44f, groundY - hgt + s * 0.46f), Size(span * 0.88f, s * 0.14f))
    drawRect(cap, Offset(cx - cell * 1.3f, groundY - hgt + s * 0.18f), Size(cell * 2.6f, s * 0.30f))
    drawRect(Color(0xFFFFD847), Offset(cx - cell * 0.4f, groundY - hgt + s * 0.26f), Size(cell * 0.8f, s * 0.14f))
}

private fun DrawScope.drawPixelIceDome(
    cx: Float, groundY: Float, s: Float, cell: Float,
    dark: Color, body: Color, light: Color, slot: Int
) {
    if (slot % 2 == 0) {
        // Geschwungenes fünfstufiges Arktis-Iglu mit Tunnel, Blockfugen & warmem Lichtschein.
        val w = s * 1.92f
        val hgt = s * 1.34f
        val tiersW = floatArrayOf(1.0f, 0.90f, 0.74f, 0.54f, 0.30f)
        val tiersH = floatArrayOf(0.24f, 0.22f, 0.20f, 0.18f, 0.16f)
        val tW = w * 0.32f
        val tH = hgt * 0.36f
        val tx = cx + w * 0.34f

        // Kontur-Durchgang für Kuppel + Tunnel
        var yBot = groundY
        for (i in tiersW.indices) {
            val tw = w * tiersW[i]
            val th = hgt * tiersH[i]
            yBot -= th
            drawRect(OutlineColor, Offset(cx - tw / 2f - cell, yBot - cell), Size(tw + cell * 2f, th + cell + 1f))
        }
        drawRect(OutlineColor, Offset(tx - cell, groundY - tH - cell), Size(tW + cell * 2f, tH + cell))

        // Kuppel-Flächen mit kaltem Eis-Schatten rechts & hellem Schnee-Schimmer links
        yBot = groundY
        val seam = dark.copy(alpha = 0.55f)
        for (i in tiersW.indices) {
            val tw = w * tiersW[i]
            val th = hgt * tiersH[i]
            yBot -= th
            drawRect(body, Offset(cx - tw / 2f, yBot), Size(tw, th + 1f))
            drawRect(light, Offset(cx - tw / 2f, yBot), Size(tw * 0.38f, th + 1f))
            drawRect(dark, Offset(cx + tw * 0.14f, yBot), Size(tw * 0.36f, th + 1f))
            if (i < tiersW.lastIndex) {
                drawRect(seam, Offset(cx - tw / 2f, yBot), Size(tw, (cell * 0.6f).coerceAtLeast(1f)))
                val brickOff = if (i % 2 == 0) 0.22f else 0.10f
                drawRect(seam, Offset(cx - tw * brickOff, yBot), Size((cell * 0.6f).coerceAtLeast(1f), th))
                drawRect(seam, Offset(cx + tw * (0.34f - brickOff), yBot), Size((cell * 0.6f).coerceAtLeast(1f), th))
            }
        }
        // Glanzpixel oben links auf der Eiskuppel
        drawRect(Color.White, Offset(cx - w * 0.16f, groundY - hgt + cell * 0.5f), Size(cell * 2f, cell))

        // Seitlicher Eingangstunnel + warmes Herdfeuer + Lichtpool auf dem Schnee
        drawRect(body, Offset(tx, groundY - tH), Size(tW, tH))
        drawRect(light, Offset(tx, groundY - tH), Size(tW, cell * 1.4f))
        drawRect(dark, Offset(tx + tW * 0.55f, groundY - tH), Size(tW * 0.45f, tH))
        val doorW = tW * 0.56f
        val doorH = tH * 0.68f
        val doorX = tx + tW * 0.32f
        drawRect(OutlineColor, Offset(doorX - cell, groundY - doorH - cell), Size(doorW + cell * 2f, doorH + cell))
        drawRect(Color(0xFFFF9838), Offset(doorX, groundY - doorH), Size(doorW, doorH))
        drawRect(Color(0xFFFFE27A), Offset(doorX + cell * 0.5f, groundY - doorH + cell * 0.6f), Size((doorW - cell).coerceAtLeast(cell), (doorH - cell * 0.6f).coerceAtLeast(cell)))
        drawRect(Color(0xFFFFD847), Offset(doorX - cell * 2f, groundY - cell * 1.2f), Size(doorW + cell * 5f, cell * 1.8f), alpha = 0.28f)
    } else {
        // Skulpturale kristalline Arktis-Eisspitzen mit Polarlicht-Kantenlicht
        val cW = s * 0.48f
        val cH = s * 1.48f
        val lW = s * 0.36f
        val lH = s * 0.96f
        val rW = s * 0.36f
        val rH = s * 0.78f
        // Konturen
        drawRect(OutlineColor, Offset(cx - s * 0.60f - cell, groundY - lH - cell), Size(lW + cell * 2f, lH + cell))
        drawRect(OutlineColor, Offset(cx - cW * 0.5f - cell, groundY - cH - cell), Size(cW + cell * 2f, cH + cell))
        drawRect(OutlineColor, Offset(cx + s * 0.22f - cell, groundY - rH - cell), Size(rW + cell * 2f, rH + cell))
        // Linker Kristall
        drawRect(body, Offset(cx - s * 0.60f, groundY - lH), Size(lW, lH))
        drawRect(light, Offset(cx - s * 0.60f, groundY - lH), Size(lW * 0.45f, lH))
        drawRect(Color(0xFF4FF5D0), Offset(cx - s * 0.60f, groundY - lH), Size(lW * 0.32f, cell * 2f), alpha = 0.65f)
        // Hoher Mittelkristall
        drawRect(body, Offset(cx - cW * 0.5f, groundY - cH), Size(cW, cH))
        drawRect(light, Offset(cx - cW * 0.5f, groundY - cH), Size(cW * 0.42f, cH))
        drawRect(dark, Offset(cx + cW * 0.08f, groundY - cH), Size(cW * 0.42f, cH))
        drawRect(Color.White, Offset(cx - cW * 0.5f, groundY - cH), Size(cell * 1.4f, cH * 0.55f), alpha = 0.85f)
        drawRect(Color(0xFF9B7BFF), Offset(cx + cW * 0.14f, groundY - cH), Size(cW * 0.36f, cell * 3f), alpha = 0.55f)
        // Rechter Kristall
        drawRect(dark, Offset(cx + s * 0.22f, groundY - rH), Size(rW, rH))
        drawRect(body, Offset(cx + s * 0.22f, groundY - rH), Size(rW * 0.42f, rH))
        drawRect(Color(0xFF64DCFF), Offset(cx + s * 0.22f, groundY - rH), Size(rW * 0.38f, cell * 2f), alpha = 0.65f)
    }
}

/**
 * Genietete 16-Bit-Industrierohre (FABRIK): gerade Slots als hoher
 * Kesselschornstein mit Haube, aufsteigenden Dampfwolken und
 * Bernstein-Manometer; ungerade Slots als kompaktes L-Winkel-Rohr mit
 * `+`-Ventilrad und eiszyanfarbenem Kühlmittel-Schauglas.
 */
private fun DrawScope.drawPixelPipe(
    cx: Float, groundY: Float, s: Float, cell: Float,
    dark: Color, body: Color, light: Color, accent: Color, slot: Int, time: Float
) {
    val isStack = slot % 2 == 0
    val pipeW = (s * (if (isStack) 0.46f else 0.54f)).coerceAtLeast(cell * 4.5f)
    val pipeH = (s * (if (isStack) 1.56f else 1.18f)).coerceAtLeast(cell * 9f)
    val left = (cx - pipeW / 2f).roundToInt().toFloat()
    val top = (groundY - pipeH).roundToInt().toFloat()
    val collarH = (cell * 2.2f).coerceAtLeast(cell)
    val collarExtra = cell * 1.2f
    val dialFace = Color(0xFFFFB84A)
    val dialGlint = Color(0xFFFFF0C0)
    val valveCoral = Color(0xFFFF7A52)
    val coolantCyan = Color(0xFF68E8D8)
    val coolantDeep = Color(0xFF2898A8)
    val steamLight = Color(0xFFFFEBE4)
    val steamCoral = Color(0xFFF6C6BE)

    if (isStack) {
        // Animierte geschichtete Pixel-Dampfwolken über der Schornsteinhaube.
        val hoodTop = top - cell * 2.4f
        for (p in 0 until 3) {
            val cycle = ((time * 0.36f + slot * 0.23f + p / 3f) % 1f)
            val lift = cycle * cell * 18f
            val driftX = -cycle * cell * 5f + sin(time * 1.1f + p * 2.2f + slot) * cell * 1.4f
            val pw = cell * (4.5f + cycle * 6f)
            val ph = cell * (2.6f + cycle * 2.6f)
            val py = hoodTop - cell * 2.2f - lift
            val px = cx + driftX - pw * 0.5f
            val a = ((1f - cycle) * 0.72f).coerceIn(0f, 0.72f)
            if (a > 0.05f) {
                drawRect(steamCoral, Offset(px, py + ph * 0.35f), Size(pw, ph * 0.65f), alpha = a * 0.8f)
                drawRect(steamLight, Offset(px + cell, py), Size((pw - cell * 2f).coerceAtLeast(cell * 2f), ph * 0.72f), alpha = a)
            }
        }
    }

    // Kontur-Durchgang für geschlossene 16-Bit-Silhouette.
    drawRect(OutlineColor, Offset(left - cell, top - cell), Size(pipeW + cell * 2f, pipeH + cell))
    val lowerCollarY = groundY - pipeH * (if (isStack) 0.40f else 0.36f)
    val upperCollarY = if (isStack) top + cell * 1.8f else top
    listOf(upperCollarY, lowerCollarY).forEach { cyPos ->
        drawRect(
            OutlineColor,
            Offset(left - collarExtra - cell, cyPos - cell),
            Size(pipeW + (collarExtra + cell) * 2f, collarH + cell * 2f)
        )
    }

    if (isStack) {
        // Ausgestellte Kesselschornstein-Haube oben.
        val hoodExtra = cell * 1.8f
        val hoodH = cell * 2.4f
        val hoodY = top - hoodH + cell * 0.4f
        drawRect(OutlineColor, Offset(left - hoodExtra - cell, hoodY - cell), Size(pipeW + (hoodExtra + cell) * 2f, hoodH + cell * 2f))
        drawRect(dark, Offset(left - hoodExtra, hoodY), Size(pipeW + hoodExtra * 2f, hoodH))
        drawRect(body, Offset(left - hoodExtra, hoodY), Size((pipeW + hoodExtra * 2f) * 0.76f, hoodH * 0.72f))
        drawRect(light, Offset(left - hoodExtra, hoodY), Size(pipeW + hoodExtra * 2f, cell))
    } else {
        // Kompakter L-Winkel-Seitenstutzen mit Endflansch.
        val stubY = (top + collarH * 1.5f).roundToInt().toFloat()
        val stubW = pipeW * 0.78f
        val stubH = (pipeW * 0.54f).coerceAtLeast(cell * 3.2f)
        drawRect(OutlineColor, Offset(left + pipeW - cell, stubY - cell), Size(stubW + cell * 2f, stubH + cell * 2f))
        drawRect(OutlineColor, Offset(left + pipeW + stubW - cell * 0.4f, stubY - cell * 1.8f), Size(cell * 2.4f, stubH + cell * 3.6f))
        drawRect(dark, Offset(left + pipeW, stubY), Size(stubW, stubH))
        drawRect(body, Offset(left + pipeW, stubY), Size(stubW, stubH * 0.72f))
        drawRect(light, Offset(left + pipeW, stubY + cell * 0.7f), Size(stubW, cell))
        // Seiten-Endflansch
        val efX = left + pipeW + stubW - cell * 0.2f
        drawRect(body, Offset(efX, stubY - cell), Size(cell * 1.4f, stubH + cell * 2f))
        drawRect(light, Offset(efX, stubY - cell), Size(cell * 1.4f, cell))

        // Prägnantes bernstein-/korallfarbenes `+`-Drehrad-Ventil auf dem Seitenstutzen.
        val vx = efX + cell * 1.8f
        val vy = stubY + stubH * 0.5f
        val arm = cell * 2.2f
        drawRect(OutlineColor, Offset(vx - cell * 1.3f, vy - arm - cell), Size(cell * 2.6f, arm * 2f + cell * 2f))
        drawRect(OutlineColor, Offset(vx - arm - cell, vy - cell * 1.3f), Size(arm * 2f + cell * 2f, cell * 2.6f))
        drawRect(valveCoral, Offset(vx - cell * 0.7f, vy - arm), Size(cell * 1.4f, arm * 2f))
        drawRect(valveCoral, Offset(vx - arm, vy - cell * 0.7f), Size(arm * 2f, cell * 1.4f))
        drawRect(dialFace, Offset(vx - cell * 0.6f, vy - cell * 0.6f), Size(cell * 1.2f, cell * 1.2f))
        drawRect(dialGlint, Offset(vx - cell * 0.6f, vy - cell * 0.6f), Size(cell * 0.6f, cell * 0.6f))
    }

    // Zylindrischer Rohrkörper: Schatten rechts, Metallmitte, Glanz links.
    drawRect(dark, Offset(left, top), Size(pipeW, pipeH))
    drawRect(body, Offset(left, top), Size(pipeW * 0.72f, pipeH))
    drawRect(light, Offset(left + cell, top), Size((pipeW * 0.24f).coerceAtLeast(cell), pipeH))

    // Doppelte verschraubte Flansch-Kragen mit Nieten.
    listOf(upperCollarY, lowerCollarY).forEach { cyPos ->
        val fx = left - collarExtra
        val fw = pipeW + collarExtra * 2f
        drawRect(dark, Offset(fx, cyPos), Size(fw, collarH))
        drawRect(body, Offset(fx, cyPos), Size(fw * 0.78f, collarH))
        drawRect(light, Offset(fx, cyPos), Size(fw, (cell * 0.85f).coerceAtLeast(1f)))
        drawRect(OutlineColor, Offset(fx + cell, cyPos + collarH * 0.45f), Size(cell, cell))
        drawRect(OutlineColor, Offset(fx + fw - cell * 2f, cyPos + collarH * 0.45f), Size(cell, cell))
        drawRect(light, Offset(fx + cell, cyPos + collarH * 0.22f), Size(cell * 0.7f, cell * 0.5f))
    }

    if (isStack) {
        // Klares Bernstein-Manometer mit dunkler Kontur, warmem Zifferblatt und Zeigerpixel.
        val gaugeS = (cell * 3.2f).coerceAtLeast(cell * 2.5f)
        val gx = (cx - gaugeS / 2f).roundToInt().toFloat()
        val gy = (groundY - pipeH * 0.66f).roundToInt().toFloat()
        drawRect(OutlineColor, Offset(gx - cell, gy - cell), Size(gaugeS + cell * 2f, gaugeS + cell * 2f))
        drawRect(dialFace, Offset(gx, gy), Size(gaugeS, gaugeS))
        drawRect(dialGlint, Offset(gx, gy), Size(gaugeS * 0.5f, gaugeS * 0.5f))
        // Zeigerpixel diagonal nach oben rechts.
        drawRect(OutlineColor, Offset(gx + gaugeS * 0.42f, gy + gaugeS * 0.45f), Size(cell, cell))
        drawRect(OutlineColor, Offset(gx + gaugeS * 0.62f, gy + gaugeS * 0.20f), Size(cell, cell))
    } else {
        // Leuchtendes eiszyanfarbenes Kühlmittel-Schauglas mit weißem Glanzpixel.
        val sgW = (cell * 2.8f).coerceAtLeast(cell * 2f)
        val sgH = (cell * 4.2f).coerceAtLeast(cell * 3f)
        val gx = (cx - sgW / 2f).roundToInt().toFloat()
        val gy = (groundY - pipeH * 0.62f).roundToInt().toFloat()
        drawRect(OutlineColor, Offset(gx - cell, gy - cell), Size(sgW + cell * 2f, sgH + cell * 2f))
        drawRect(coolantDeep, Offset(gx, gy), Size(sgW, sgH))
        drawRect(coolantCyan, Offset(gx, gy), Size(sgW, sgH * 0.70f))
        drawRect(Color.White, Offset(gx + cell * 0.4f, gy + cell * 0.4f), Size(cell, cell * 1.4f), alpha = 0.90f)
        // Horizontale Messstrich-Klammer in der Mitte.
        drawRect(OutlineColor, Offset(gx, gy + sgH * 0.52f), Size(sgW, (cell * 0.6f).coerceAtLeast(1f)), alpha = 0.65f)
    }
}

/** Pixel-Baum: Stamm mit Schattenseite, dreistufige Krone im Wind. */
internal fun DrawScope.drawPixelTree(
    cx: Float,
    groundY: Float,
    s: Float,
    sway: Float,
    cell: Float,
    dark: Color,
    body: Color,
    light: Color,
    stem: Color,
    stemShade: Color
) {
    val trunkW = s * 0.30f
    val trunkH = s * 0.60f
    drawRect(
        color = OutlineColor,
        topLeft = Offset(cx - trunkW / 2f - cell, groundY - trunkH - cell),
        size = Size(trunkW + cell * 2f, trunkH + cell)
    )
    drawRect(
        color = stem,
        topLeft = Offset(cx - trunkW / 2f, groundY - trunkH),
        size = Size(trunkW, trunkH)
    )
    drawRect(
        color = stemShade,
        topLeft = Offset(cx, groundY - trunkH),
        size = Size(trunkW / 2f, trunkH)
    )

    // Krone: von unten (breit, dunkel) nach oben (schmal, hell); der Wind
    // greift oben stärker.
    var layerTop = groundY - trunkH
    val h0 = s * 0.45f
    layerTop -= h0
    drawTreeCrownLayer(cx, layerTop, 0, s * 1.6f, h0, sway, cell, dark)
    val h1 = s * 0.40f
    layerTop -= h1
    drawTreeCrownLayer(cx, layerTop, 1, s * 1.2f, h1, sway, cell, body)
    val h2 = s * 0.35f
    layerTop -= h2
    drawTreeCrownLayer(cx, layerTop, 2, s * 0.7f, h2, sway, cell, light)
}

private fun DrawScope.drawTreeCrownLayer(
    cx: Float,
    layerTop: Float,
    i: Int,
    lw: Float,
    lh: Float,
    sway: Float,
    cell: Float,
    color: Color
) {
    val lx = cx + sway * (0.35f + 0.35f * i)
    drawRect(
        color = OutlineColor,
        topLeft = Offset(lx - lw / 2f - cell, layerTop - cell),
        size = Size(lw + cell * 2f, lh + cell * 2f)
    )
    val argb = color.toArgbLong()
    val leaf = bevelLight(argb)
    val dark = bevelDark(argb)
    bevelRect(color, Offset(lx - lw / 2f, layerTop), Size(lw, lh), cell, leaf, dark)
    // Laub: zwei helle Tupfer je Lage, gegeneinander versetzt, damit
    // die Krone nicht wie drei glatte Kästen aussieht.
    drawRect(leaf, Offset(lx - lw * 0.3f, layerTop + lh * 0.4f), Size(cell * 2f, cell))
    drawRect(leaf, Offset(lx + lw * (0.05f + 0.08f * i), layerTop + lh * 0.62f - cell), Size(cell, cell))
}

/**
 * Pixel-Strauch: runde Beeren-Silhouette statt Torten-Stufen — der Bauch
 * in der Mitte ist die breiteste Lage, oben sitzt eine helle Kuppe, und
 * zwei Licht-Tupfer geben der Fläche Textur.
 */
internal fun DrawScope.drawPixelBush(
    cx: Float,
    groundY: Float,
    s: Float,
    sway: Float,
    cell: Float,
    dark: Color,
    body: Color,
    light: Color
) {
    var layerTop = groundY
    val h0 = s * 0.55f
    layerTop -= h0
    drawBushLayerRect(cx, layerTop, 0, s * 2.1f, h0, sway, cell, dark) // Sockel
    val h1 = s * 0.70f
    layerTop -= h1
    drawBushLayerRect(cx, layerTop, 1, s * 2.7f, h1, sway, cell, body) // Bauch — am breitesten
    val h2 = s * 0.55f
    layerTop -= h2
    drawBushLayerRect(cx, layerTop, 2, s * 1.5f, h2, sway, cell, light) // Kuppe

    // Licht-Tupfer auf dem Bauch
    val u = cell * 1.5f
    drawRect(
        color = light,
        topLeft = Offset(cx - s * 1.0f + sway * 0.4f, groundY - s * 1.05f),
        size = Size(u * 2f, u)
    )
    drawRect(
        color = light,
        topLeft = Offset(cx + s * 0.35f + sway * 0.4f, groundY - s * 0.8f),
        size = Size(u, u)
    )
}

private fun DrawScope.drawBushLayerRect(
    cx: Float,
    layerTop: Float,
    i: Int,
    lw: Float,
    lh: Float,
    sway: Float,
    cell: Float,
    color: Color
) {
    val lx = cx + sway * (0.2f + 0.3f * i)
    drawRect(
        color = OutlineColor,
        topLeft = Offset(lx - lw / 2f - cell, layerTop - cell),
        size = Size(lw + cell * 2f, lh + cell * 2f)
    )
    bevelRect(color, Offset(lx - lw / 2f, layerTop), Size(lw, lh), cell)
}

/**
 * Pixel-Blume: Stiel mit Blättern und großer Blüte (vier Blütenblätter
 * um eine helle Mitte). Die Blüte wiegt im Wind, der Stiel bleibt unten
 * verwurzelt.
 */
internal fun DrawScope.drawPixelFlower(
    cx: Float,
    groundY: Float,
    s: Float,
    sway: Float,
    cell: Float,
    dark: Color,
    body: Color,
    light: Color,
    petal: Color
) {
    val stemH = s * 1.15f
    val bx = cx + sway
    val by = groundY - stemH

    // Stiel (mit Outline), oben leicht zur Blüte versetzt gezeichnet
    drawRect(
        color = OutlineColor,
        topLeft = Offset(cx - cell * 1.5f, by),
        size = Size(cell * 3f, stemH)
    )
    drawRect(
        color = dark,
        topLeft = Offset(cx - cell * 0.75f, by),
        size = Size(cell * 1.5f, stemH)
    )

    // Zwei Blätter auf halber Höhe
    val leafY = groundY - stemH * 0.45f
    drawRect(
        color = OutlineColor,
        topLeft = Offset(cx - s * 0.6f - cell, leafY - cell),
        size = Size(s * 0.6f + cell * 2f, cell * 3f)
    )
    drawRect(
        color = body,
        topLeft = Offset(cx - s * 0.6f, leafY),
        size = Size(s * 0.6f, cell * 1.5f)
    )
    drawRect(
        color = OutlineColor,
        topLeft = Offset(cx - cell, leafY + cell * 3f),
        size = Size(s * 0.55f + cell * 2f, cell * 3f)
    )
    drawRect(
        color = body,
        topLeft = Offset(cx, leafY + cell * 4f),
        size = Size(s * 0.55f, cell * 1.5f)
    )

    // Blüte: Plus aus vier Blütenblättern um die helle Mitte
    val u = s * 0.38f
    val petalArgb = petal.toArgbLong()
    val petalLight = bevelLight(petalArgb)
    val petalDark = bevelDark(petalArgb)
    drawFlowerBlock(bx - u / 2f, by - u * 1.5f, u, cell, petal, petalLight, petalDark) // oben
    drawFlowerBlock(bx - u * 1.5f, by - u / 2f, u, cell, petal, petalLight, petalDark) // links
    drawFlowerBlock(bx + u / 2f, by - u / 2f, u, cell, petal, petalLight, petalDark)   // rechts
    drawFlowerBlock(bx - u / 2f, by + u / 2f, u, cell, petal, petalLight, petalDark)   // unten
    drawFlowerBlock(bx - u / 2f, by - u / 2f, u, cell, light)                          // Mitte
}

private fun DrawScope.drawFlowerBlock(
    x: Float,
    y: Float,
    u: Float,
    cell: Float,
    color: Color,
    light: Color = Color.Unspecified,
    dark: Color = Color.Unspecified
) {
    drawRect(
        color = OutlineColor,
        topLeft = Offset(x - cell, y - cell),
        size = Size(u + cell * 2f, u + cell * 2f)
    )
    bevelRect(color, Offset(x, y), Size(u, u), cell, light, dark)
}

/**
 * Kaktus: Saguaro-Säule mit abgerundeten Pixel-Kuppen, vertikalen Rippen,
 * zwei versetzten Armen, feinem Bodenschatten und einer mehrpixeligen
 * Wüstenblüte mit goldener Mitte.
 */
internal fun DrawScope.drawPixelCactus(
    cx: Float,
    groundY: Float,
    s: Float,
    sway: Float,
    cell: Float,
    dark: Color,
    body: Color,
    light: Color,
    bloom: Color
) {
    val stemW = s * 0.34f
    val stemH = s * 1.5f
    val armW = s * 0.20f
    val leftY = groundY - stemH * 0.55f
    val rightY = groundY - stemH * 0.78f
    val lean = sway * 0.4f

    val stemX = cx - stemW / 2f
    val stemY = groundY - stemH
    val lArmX = cx - s * 0.75f + lean
    val lArmTopY = leftY - s * 0.45f
    val lArmH = s * 0.45f + armW
    val rArmX = cx + lean
    val rArmVertX = cx + s * 0.75f - armW + lean
    val rArmTopY = rightY - s * 0.38f
    val rArmH = s * 0.38f + armW
    val pad = cell * 2f
    val capH = cell * 1.2f

    // Dezenter Bodenschatten direkt am Fuß des Kaktus.
    drawRect(OutlineColor, Offset(cx - stemW * 0.85f, groundY - cell * 1.2f), Size(stemW * 1.7f, cell * 1.8f), alpha = 0.22f)

    // Kontur-Durchgang inkl. abgerundeter Pixel-Kuppen oben an Stamm & Armen.
    drawRect(OutlineColor, Offset(stemX - cell, stemY - cell), Size(stemW + pad, stemH + pad))
    drawRect(OutlineColor, Offset(stemX + cell * 0.5f, stemY - capH - cell * 0.8f), Size((stemW - cell).coerceAtLeast(cell * 2f), capH + cell))
    drawRect(OutlineColor, Offset(lArmX - cell, leftY - cell), Size(s * 0.75f + pad, armW + pad))
    drawRect(OutlineColor, Offset(lArmX - cell, lArmTopY - cell), Size(armW + pad, lArmH + pad))
    drawRect(OutlineColor, Offset(lArmX + cell * 0.4f, lArmTopY - capH - cell * 0.6f), Size((armW - cell * 0.8f).coerceAtLeast(cell * 1.5f), capH + cell))
    drawRect(OutlineColor, Offset(rArmX - cell, rightY - cell), Size(s * 0.75f + pad, armW + pad))
    drawRect(OutlineColor, Offset(rArmVertX - cell, rArmTopY - cell), Size(armW + pad, rArmH + pad))
    drawRect(OutlineColor, Offset(rArmVertX + cell * 0.4f, rArmTopY - capH - cell * 0.6f), Size((armW - cell * 0.8f).coerceAtLeast(cell * 1.5f), capH + cell))

    // Körper & Bevel
    val bodyArgb = body.toArgbLong()
    val bodyLight = bevelLight(bodyArgb)
    val bodyDark = bevelDark(bodyArgb)
    bevelRect(body, Offset(stemX, stemY), Size(stemW, stemH), cell, bodyLight, bodyDark)
    drawRect(body, Offset(stemX + cell, stemY - capH * 0.85f), Size((stemW - cell * 2f).coerceAtLeast(cell * 2f), capH))
    bevelRect(body, Offset(lArmX, leftY), Size(s * 0.75f, armW), cell, bodyLight, bodyDark)
    bevelRect(body, Offset(lArmX, lArmTopY), Size(armW, lArmH), cell, bodyLight, bodyDark)
    drawRect(body, Offset(lArmX + cell * 0.7f, lArmTopY - capH * 0.7f), Size((armW - cell * 1.4f).coerceAtLeast(cell), capH))
    bevelRect(body, Offset(rArmX, rightY), Size(s * 0.75f, armW), cell, bodyLight, bodyDark)
    bevelRect(body, Offset(rArmVertX, rArmTopY), Size(armW, rArmH), cell, bodyLight, bodyDark)
    drawRect(body, Offset(rArmVertX + cell * 0.7f, rArmTopY - capH * 0.7f), Size((armW - cell * 1.4f).coerceAtLeast(cell), capH))

    // Vertikale Saguaro-Rippen sauber innerhalb der Kuppe.
    drawRect(dark, Offset(cx + stemW * 0.14f, stemY), Size(stemW * 0.34f, stemH))
    drawRect(dark, Offset(cx - cell * 0.4f, stemY + cell), Size(cell * 0.85f, stemH - cell * 2f), alpha = 0.55f)
    drawRect(light, Offset(stemX + cell * 0.5f, stemY), Size(stemW * 0.24f, stemH * 0.94f))
    drawRect(light, Offset(stemX + cell, stemY - capH * 0.72f), Size(stemW * 0.28f, capH * 0.65f))
    // Rippen & Lichtkanten auf beiden Armen.
    drawRect(light, Offset(lArmX + cell * 0.5f, lArmTopY), Size(armW * 0.28f, lArmH - cell * 1.2f))
    drawRect(dark, Offset(lArmX + armW * 0.62f, lArmTopY), Size(armW * 0.34f, lArmH - cell))
    drawRect(light, Offset(rArmVertX + cell * 0.5f, rArmTopY), Size(armW * 0.28f, rArmH - cell * 1.2f))
    drawRect(dark, Offset(rArmVertX + armW * 0.62f, rArmTopY), Size(armW * 0.34f, rArmH - cell))

    // Stacheln an Stamm und Außenkanten der Arme.
    val spine = bevelLight(light.toArgbLong())
    val cellSize = Size(cell, cell)
    var sy = stemY + cell * 3f
    var left = true
    while (sy < groundY - cell * 4f) {
        val sx = if (left) stemX - cell * 2f else stemX + stemW + cell
        drawRect(spine, Offset(sx, sy), cellSize)
        sy += cell * 3f
        left = !left
    }
    drawRect(spine, Offset(lArmX - cell * 2f, lArmTopY + cell * 2f), cellSize)
    drawRect(spine, Offset(rArmVertX + armW + cell, rArmTopY + cell * 2f), cellSize)

    // Mehrpixel-Wüstenblüte bündig auf der abgerundeten Hauptkuppe.
    val fw = cell * 3.0f
    val flowerY = stemY - capH - fw * 0.45f
    val centerGold = Color(0xFFFFE08A)
    val bloomLight = bevelLight(bloom.toArgbLong())
    drawRect(OutlineColor, Offset(cx - fw * 0.78f - cell * 0.6f, flowerY - cell * 0.5f), Size(fw * 1.56f + cell * 1.2f, fw * 0.75f + cell * 1.1f))
    drawRect(OutlineColor, Offset(cx - fw * 0.42f - cell * 0.6f, flowerY - cell * 1.6f), Size(fw * 0.84f + cell * 1.2f, fw * 0.85f + cell * 1.1f))
    drawRect(bloom, Offset(cx - fw * 0.78f, flowerY), Size(fw * 1.56f, fw * 0.75f))
    drawRect(bloomLight, Offset(cx - fw * 0.42f, flowerY - cell * 1.1f), Size(fw * 0.84f, fw * 0.65f))
    drawRect(centerGold, Offset(cx - cell * 0.8f, flowerY - cell * 0.1f), Size(cell * 1.6f, cell * 1.0f))
    // Kleine Knospe auf der rechten Armspitze.
    drawRect(OutlineColor, Offset(rArmVertX + armW * 0.5f - cell * 1.2f, rArmTopY - capH - cell * 1.9f), Size(cell * 2.4f, cell * 2.0f))
    drawRect(bloom, Offset(rArmVertX + armW * 0.5f - cell * 0.7f, rArmTopY - capH - cell * 1.4f), Size(cell * 1.4f, cell * 1.1f))
}

/**
 * Findling (FELS) mit Kiesel daneben, als Pixel-Maske aus
 * [PropSprites.BOULDER] und [PropSprites.PEBBLE]: eine Zelle pro
 * Maskenpixel. Gestapelte Rechtecke lasen sich als Kasten; die Maske
 * bringt die runde Kuppe, Licht oben links, dunklen Fuß und den Riss.
 * Er liegt auf der Bodenkante ([groundY] ist die Requisiten-Basis, zwei
 * Zellen darunter) und wiegt nicht im Wind — Steine tun das nicht.
 */
internal fun DrawScope.drawBoulder(prop: Prop, cx: Float, groundY: Float, cell: Float) {
    val base = groundY - cell * 2f
    // Ursprung auf ganzen Bildpixeln, nicht auf ganzen Zellen: Die Maske
    // bleibt in sich pixelgenau und gleitet trotzdem stufenlos mit.
    val x = (cx - 8 * cell).roundToInt().toFloat()
    propSprite(x, base - PropSprites.BOULDER.size * cell, cell, PropSprites.BOULDER, prop)
    propSprite(x + 14 * cell, base - PropSprites.PEBBLE.size * cell, cell, PropSprites.PEBBLE, prop)
}

/**
 * Brecher (WELLE) aus [PropSprites.BREAKER]: eingerollte Krone mit
 * Schaumkante und Gischt. Der Fuß sitzt zwei Zellen über der Bodenkante,
 * sonst verdeckten ihn die Wellenkämme des Bodens.
 */
internal fun DrawScope.drawBreaker(prop: Prop, cx: Float, groundY: Float, cell: Float) {
    val base = groundY - cell * 2f
    val x = (cx - 9 * cell).roundToInt().toFloat()
    propSprite(x, base - (PropSprites.BREAKER.size + 2) * cell, cell, PropSprites.BREAKER, prop)
}

/**
 * Zeichnet eine Requisiten-Maske aus [PropSprites]: eine Zelle pro
 * Maskenpixel, die Farbe je Zeichen aus [PropSprites.color]. Ohne
 * Palette und ohne Cache — kein Zustand im Renderer, nichts, was pro
 * Frame angelegt wird.
 */
private fun DrawScope.propSprite(x: Float, y: Float, u: Float, rows: List<String>, prop: Prop) {
    val cellSize = Size(u, u)
    for (r in rows.indices) {
        val row = rows[r]
        val ry = y + r * u
        for (k in row.indices) {
            val argb = PropSprites.color(row[k], prop)
            if (argb == 0L) continue
            drawRect(Color(argb), Offset(x + k * u, ry), cellSize)
        }
    }
}

/**
 * Nadelbaum: schmaler Stamm, drei spitze Lagen, helle Spitze obendrauf.
 * Mit [snow] liegt auf jeder Lage ein Schneestreifen.
 */
internal fun DrawScope.drawPixelFir(
    cx: Float,
    groundY: Float,
    s: Float,
    sway: Float,
    cell: Float,
    dark: Color,
    body: Color,
    light: Color,
    stem: Color,
    stemShade: Color,
    snow: Color = Color.Transparent
) {
    val trunkW = s * 0.22f
    val trunkH = s * 0.30f
    drawRect(
        color = OutlineColor,
        topLeft = Offset(cx - trunkW / 2f - cell, groundY - trunkH - cell),
        size = Size(trunkW + cell * 2f, trunkH + cell)
    )
    drawRect(
        color = stem,
        topLeft = Offset(cx - trunkW / 2f, groundY - trunkH),
        size = Size(trunkW, trunkH)
    )
    drawRect(
        color = stemShade,
        topLeft = Offset(cx, groundY - trunkH),
        size = Size(trunkW / 2f, trunkH)
    )

    var layerTop = groundY - trunkH
    val h0 = s * 0.42f
    layerTop -= h0
    drawFirLayerRect(cx, layerTop, 0, s * 1.50f, h0, sway, cell, dark, snow)
    val bodyArgb = body.toArgbLong()
    val bodyLight = bevelLight(bodyArgb)
    val bodyDark = bevelDark(bodyArgb)
    val h1 = s * 0.38f
    layerTop -= h1
    drawFirLayerRect(cx, layerTop, 1, s * 1.05f, h1, sway, cell, body, snow, bodyLight, bodyDark)
    val h2 = s * 0.34f
    layerTop -= h2
    drawFirLayerRect(cx, layerTop, 2, s * 0.60f, h2, sway, cell, body, snow, bodyLight, bodyDark)

    val tw = s * 0.24f
    val th = s * 0.26f
    val lx = cx + sway * 1.2f
    drawRect(
        color = OutlineColor,
        topLeft = Offset(lx - tw / 2f - cell, layerTop - th - cell),
        size = Size(tw + cell * 2f, th + cell * 2f)
    )
    drawRect(color = light, topLeft = Offset(lx - tw / 2f, layerTop - th), size = Size(tw, th))
}

private fun DrawScope.drawFirLayerRect(
    cx: Float,
    layerTop: Float,
    i: Int,
    lw: Float,
    lh: Float,
    sway: Float,
    cell: Float,
    color: Color,
    snow: Color,
    light: Color = Color.Unspecified,
    dark: Color = Color.Unspecified
) {
    val lx = cx + sway * (0.3f + 0.3f * i)
    drawRect(
        color = OutlineColor,
        topLeft = Offset(lx - lw / 2f - cell, layerTop - cell),
        size = Size(lw + cell * 2f, lh + cell * 2f)
    )
    bevelRect(color, Offset(lx - lw / 2f, layerTop), Size(lw, lh), cell, light, dark)
    // Schnee auf der Lage (BERG): ein Streifen an der Oberkante,
    // links länger, als wäre er von rechts angeweht.
    if (snow != Color.Transparent) {
        drawRect(
            color = snow,
            topLeft = Offset(lx - lw / 2f, layerTop),
            size = Size(lw * 0.7f, maxOf(cell, lh * 0.22f))
        )
    }
}

/**
 * Hochhaus: ein Block mit Schattenseite, heller Dachkante und einem
 * Fensterraster. Ohne Wind — ein wankendes Haus wäre ein Witz, den das
 * Spiel an dieser Stelle nicht macht.
 *
 * Auf dem Dach steht abwechselnd ein Aufbau oder eine Antenne ([slot]).
 * Am Tag spiegeln die Fenster den Himmel (die helle Fassadenfarbe mit
 * einem Glanzstrich); ab der Dämmerung sind sie dunkel, und
 * [drawTowerWindows] schaltet nach dem Nachtschleier die an, hinter
 * denen jemand wohnt.
 */
internal fun DrawScope.drawPixelTower(
    cx: Float,
    groundY: Float,
    s: Float,
    cell: Float,
    dark: Color,
    body: Color,
    light: Color,
    window: Color,
    night: Float = 0f,
    slot: Int = 0
) {
    val w = s * 0.9f
    val hgt = s * 2.4f
    val roof = groundY - hgt
    val roofType = ((slot % 3) + 3) % 3

    // 3 Dach-Archetypen hinter der Hauptkontur des Hauses.
    when (roofType) {
        0 -> {
            // Art-Déco-Rücksprung + hohe Antennenspitze.
            val stW = w * 0.62f
            val stH = s * 0.20f
            val stX = cx - stW / 2f
            drawRect(OutlineColor, Offset(stX - cell, roof - stH - cell), Size(stW + cell * 2f, stH + cell))
            bevelRect(body, Offset(stX, roof - stH), Size(stW, stH), cell)
            drawRect(dark, Offset(cx, roof - stH), Size(stW / 2f, stH))
            val ax = cx + w * 0.22f
            drawRect(OutlineColor, Offset(ax - cell, roof - s * 0.56f - cell), Size(cell * 3f, s * 0.56f + cell))
            drawRect(light, Offset(ax, roof - s * 0.56f), Size(cell, s * 0.56f))
        }
        1 -> {
            // Klassischer Pixel-Wasserturm auf zwei Beinen mit Kegeldach.
            val wtW = w * 0.38f
            val wtH = s * 0.28f
            val wtX = cx - w * 0.34f
            val wtTop = roof - s * 0.14f - wtH
            drawRect(OutlineColor, Offset(wtX + cell * 0.4f - cell * 0.6f, roof - s * 0.14f), Size(cell * 2.2f, s * 0.14f))
            drawRect(OutlineColor, Offset(wtX + wtW - cell * 1.6f, roof - s * 0.14f), Size(cell * 2.2f, s * 0.14f))
            drawRect(dark, Offset(wtX + cell * 0.5f, roof - s * 0.14f), Size(cell, s * 0.14f))
            drawRect(dark, Offset(wtX + wtW - cell * 1.5f, roof - s * 0.14f), Size(cell, s * 0.14f))
            drawRect(OutlineColor, Offset(wtX - cell, wtTop - cell), Size(wtW + cell * 2f, wtH + cell * 2f))
            bevelRect(body, Offset(wtX, wtTop), Size(wtW, wtH), cell)
            drawRect(dark, Offset(wtX + wtW * 0.6f, wtTop), Size(wtW * 0.4f, wtH))
            drawRect(OutlineColor, Offset(wtX - cell * 0.5f, wtTop - cell * 2f), Size(wtW + cell, cell * 1.5f))
            drawRect(light, Offset(wtX + cell * 0.5f, wtTop - cell * 1.5f), Size((wtW - cell).coerceAtLeast(cell * 2f), cell))
            drawRect(dark, Offset(wtX + wtW * 0.5f - cell * 0.7f, wtTop - cell * 2.6f), Size(cell * 1.4f, cell))
        }
        else -> {
            // Penthouse-Aufbau + kleines Dach-Schild/HVAC.
            val bw = w * 0.46f
            val bx = cx - w * 0.36f
            val bh = s * 0.20f
            drawRect(OutlineColor, Offset(bx - cell, roof - bh - cell), Size(bw + cell * 2f, bh + cell))
            bevelRect(dark, Offset(bx, roof - bh), Size(bw, bh), cell)
            drawRect(light, Offset(bx, roof - bh), Size(bw, cell))
            val signX = cx + w * 0.14f
            drawRect(OutlineColor, Offset(signX - cell * 0.6f, roof - s * 0.28f - cell * 0.6f), Size(w * 0.28f + cell * 1.2f, s * 0.18f + cell * 1.2f))
            drawRect(body, Offset(signX, roof - s * 0.28f), Size(w * 0.28f, s * 0.18f))
            drawRect(dark, Offset(signX + w * 0.12f, roof - s * 0.10f), Size(cell, s * 0.10f))
        }
    }

    // Hauptkörper, Licht-/Schattenseiten und Dachsimskante (Cornice).
    drawRect(
        color = OutlineColor,
        topLeft = Offset(cx - w / 2f - cell, roof - cell),
        size = Size(w + cell * 2f, hgt + cell)
    )
    bevelRect(body, Offset(cx - w / 2f, roof), Size(w, hgt), cell)
    drawRect(color = dark, topLeft = Offset(cx, roof), size = Size(w / 2f, hgt))
    drawRect(color = light, topLeft = Offset(cx - w / 2f, roof), size = Size(w, s * 0.13f))
    drawRect(color = OutlineColor, topLeft = Offset(cx - w / 2f, roof + s * 0.13f), size = Size(w, cell * 0.8f), alpha = 0.4f)
    drawRect(color = light, topLeft = Offset(cx - w / 2f, roof), size = Size(cell, hgt), alpha = 0.35f)

    // Horizontale Geschoss-Simse zwischen den Fensterreihen.
    for (r in 0 until 5) {
        val ledgeY = groundY - hgt + s * 0.34f + r * s * 0.36f + s * 0.16f + cell * 0.5f
        if (ledgeY < groundY - s * 0.26f) {
            drawRect(dark, Offset(cx - w / 2f + cell, ledgeY), Size(w - cell * 2f, cell * 0.7f), alpha = 0.45f)
        }
    }

    // Fensterraster: dunkler Rahmen + klare Glasfläche mit diagonalem Glanz am Tag.
    val evening = night > 0.25f
    val shine = Color.White
    val glintSize = Size(w * 0.11f, cell)
    forEachTowerWindow(cx, groundY, s) { r, c, fx, fy, uw, uh, winSize ->
        val off = (r + c) % 3 == 0
        drawRect(OutlineColor, Offset(fx - cell * 0.5f, fy - cell * 0.5f), Size(uw + cell, uh + cell), alpha = 0.65f)
        drawRect(
            color = if (off || evening) dark else light,
            topLeft = Offset(fx, fy),
            size = winSize
        )
        if (!off && !evening) {
            drawRect(shine, Offset(fx, fy), glintSize, alpha = 0.55f)
            drawRect(shine, Offset(fx + cell, fy + cell), Size(cell, cell), alpha = 0.35f)
            drawRect(window, Offset(fx, fy + uh - cell), Size(uw, cell), alpha = 0.65f)
        }
    }

    // Eingang / Markise sauber oberhalb der Bordsteinkante.
    val doorW = w * 0.34f
    val doorH = s * 0.22f
    val doorBaseY = groundY - cell * 2.2f
    val doorX = cx - doorW / 2f
    val doorY = doorBaseY - doorH
    drawRect(OutlineColor, Offset(doorX - cell, doorY - cell), Size(doorW + cell * 2f, doorH + cell))
    drawRect(dark, Offset(doorX, doorY), Size(doorW, doorH))
    val awningH = cell * 1.4f
    val awningColor = if (roofType == 1) Color(0xFFD96452) else light
    drawRect(OutlineColor, Offset(doorX - cell * 1.4f, doorY - awningH - cell * 0.6f), Size(doorW + cell * 2.8f, awningH + cell * 1.2f))
    drawRect(awningColor, Offset(doorX - cell * 0.8f, doorY - awningH), Size(doorW + cell * 1.6f, awningH))
    drawRect(Color.White, Offset(doorX - cell * 0.8f, doorY - awningH), Size(cell * 1.2f, awningH), alpha = 0.45f)
    drawRect(Color.White, Offset(doorX + doorW * 0.45f, doorY - awningH), Size(cell * 1.2f, awningH), alpha = 0.45f)
}

/**
 * Die Fenster eines Hochhauses bei Nacht: Ein Teil brennt ([litShare]),
 * mit hellem innerem Glanzpixel, warmem Lobby-Eingang und blinkendem
 * Warnlicht auf Art-Déco-Antennen (`slot % 3 == 0`).
 */
internal fun DrawScope.drawTowerWindows(
    cx: Float,
    groundY: Float,
    s: Float,
    cell: Float,
    window: Color,
    night: Float,
    slot: Int,
    time: Float
) {
    val share = litShare(night) * 1.3f
    val glowCore = Color(0xFFFFF4C8)
    forEachTowerWindow(cx, groundY, s) { r, c, fx, fy, uw, uh, winSize ->
        val id = slot * 97 + r * 13 + c * 5
        val epoch = floor(time / 9f + worldHash(id + 4001)).toInt()
        if (worldHash(id * 31 + epoch) < share) {
            drawRect(window, Offset(fx, fy), winSize)
            drawRect(glowCore, Offset(fx + cell * 0.6f, fy + cell * 0.6f), Size((uw * 0.45f).coerceAtLeast(cell), (uh * 0.42f).coerceAtLeast(cell)), alpha = 0.82f)
        }
    }
    // Warm erleuchteter Lobby-Eingang sauber oberhalb der Bordsteinkante.
    val w = s * 0.9f
    val doorW = w * 0.34f
    val doorH = s * 0.22f
    val doorBaseY = groundY - cell * 2.2f
    val doorX = cx - doorW / 2f
    val doorY = doorBaseY - doorH
    val lobbyAlpha = ((night - 0.25f) / 0.45f).coerceIn(0f, 1f) * 0.78f
    drawRect(window, Offset(doorX + cell * 0.4f, doorY + cell * 0.4f), Size((doorW - cell * 0.8f).coerceAtLeast(cell * 2f), (doorH - cell * 0.6f).coerceAtLeast(cell * 1.6f)), alpha = lobbyAlpha)
    drawRect(glowCore, Offset(doorX + doorW * 0.26f, doorY + doorH * 0.22f), Size(doorW * 0.48f, doorH * 0.42f), alpha = lobbyAlpha * 0.65f)

    val roofType = ((slot % 3) + 3) % 3
    if (roofType == 0 && sin(time * 2.6f + slot) > 0.35f) {
        val ax = cx + w * 0.22f
        val ay = groundY - s * 2.4f - s * 0.56f - cell
        drawRect(RecordRed, Offset(ax, ay), Size(cell, cell))
        drawRect(RecordRed, Offset(ax - cell, ay - cell), Size(cell * 3f, cell * 3f), alpha = 0.34f)
    } else if (roofType == 2 && night > 0.35f) {
        val signX = cx + w * 0.14f
        val signCol = if (slot % 2 == 0) window else Color(0xFF8CD8F4)
        drawRect(signCol, Offset(signX + cell * 0.6f, groundY - s * 2.4f - s * 0.28f + cell * 0.6f), Size((w * 0.28f - cell * 1.2f).coerceAtLeast(cell * 2f), (s * 0.18f - cell * 1.2f).coerceAtLeast(cell)), alpha = lobbyAlpha * 0.9f)
    }
}

/** Das Fensterraster eines Hochhauses — eine Stelle für Tag und Nacht. */
private inline fun forEachTowerWindow(
    cx: Float,
    groundY: Float,
    s: Float,
    block: (r: Int, c: Int, fx: Float, fy: Float, uw: Float, uh: Float, winSize: Size) -> Unit
) {
    val w = s * 0.9f
    val hgt = s * 2.4f
    val uw = w * 0.22f
    val uh = s * 0.16f
    val winSize = Size(uw, uh)
    for (r in 0 until 5) {
        val fy = groundY - hgt + s * 0.34f + r * s * 0.36f
        if (fy + uh > groundY - s * 0.1f) break
        for (c in 0 until 2) {
            block(r, c, cx - w * 0.30f + c * w * 0.34f, fy, uw, uh, winSize)
        }
    }
}

/**
 * Das Licht einer Laterne bei Nacht: Das Glas leuchtet über dem Schleier,
 * darunter fällt ein Lichtkegel in harten Stufen auf die Straße — Blöcke
 * wie alles im Spiel, kein weicher Verlauf.
 */
private fun DrawScope.drawLanternGlow(cx: Float, groundY: Float, s: Float, cell: Float, glass: Color, a: Float) {
    val glassTop = groundY - 3.50f * s
    val glassH = 0.62f * s
    drawRect(glass, Offset(cx - 0.36f * s, glassTop), Size(0.72f * s, glassH), alpha = a)
    drawRect(Color(0xFFFFF6D0), Offset(cx - 0.14f * s, glassTop + glassH * 0.18f), Size(0.28f * s, glassH * 0.56f), alpha = a * 0.9f)
    drawRect(OutlineColor, Offset(cx - 0.19f * s, glassTop), Size(0.09f * s, glassH), alpha = a)
    drawRect(OutlineColor, Offset(cx + 0.10f * s, glassTop), Size(0.09f * s, glassH), alpha = a)
    drawRect(glass, Offset(cx - 0.7f * s, glassTop - cell), Size(1.4f * s, glassH + cell * 2f), alpha = a * 0.22f)
    // Kegel: vier Stufen, jede breiter, bis auf den Boden.
    val coneTop = groundY - 2.76f * s
    val coneHeight = groundY - cell * 2f - coneTop
    if (coneHeight > 0f) {
        val step = coneHeight / 4f
        for (k in 0 until 4) {
            val half = s * (0.5f + k * 0.35f)
            drawRect(glass, Offset(cx - half, coneTop + k * step), Size(half * 2f, coneHeight - k * step), alpha = a * 0.07f)
        }
    }
    // Weicher goldener Lichtfleck direkt auf dem Bordstein.
    drawRect(glass, Offset(cx - 1.5f * s, groundY - cell * 2f), Size(3.0f * s, cell * 1.4f), alpha = a * 0.18f)
    drawRect(Color(0xFFFFF6D0), Offset(cx - 0.7f * s, groundY - cell * 2f), Size(1.4f * s, cell), alpha = a * 0.22f)
}

/**
 * Formen, die als Tabelle in :core stehen statt als Zeichencode hier —
 * heute nur noch die Laterne ([ScenePaint.LANTERN_PARTS]); der Fels ist
 * im Bevel-Look ein Findling aus [PropSprites]. Der Renderer füllt stumpf
 * Rechtecke; welche, sagt die Tabelle. Genau deshalb kann die Form
 * zwischen den Ports nicht auseinanderlaufen, ohne dass der
 * Paritäts-Vertrag es meldet.
 *
 * Erst alle Konturen, dann alle Flächen — sonst schnitte die Kontur
 * eines höheren Stücks in die Fläche des darunterliegenden, und die Form
 * bekäme Fugen, die sie nicht hat.
 */
internal fun DrawScope.drawBlockParts(
    parts: List<BlockPart>,
    cx: Float,
    groundY: Float,
    s: Float,
    sway: Float,
    cell: Float,
    dark: Color,
    body: Color,
    light: Color,
    accent: Color
) {
    for (i in parts.indices) {
        val p = parts[i]
        val px = cx + sway * (0.15f + 0.25f * p.y) + p.x * s
        val py = groundY - (p.y + p.h) * s
        drawRect(
            color = OutlineColor,
            topLeft = Offset(px - cell, py - cell),
            size = Size(p.w * s + cell * 2f, p.h * s + cell * 2f)
        )
    }
    val darkArgb = dark.toArgbLong()
    val darkLight = bevelLight(darkArgb)
    val darkDark = bevelDark(darkArgb)
    val bodyArgb = body.toArgbLong()
    val bodyLight = bevelLight(bodyArgb)
    val bodyDark = bevelDark(bodyArgb)
    val lightArgb = light.toArgbLong()
    val lightLight = bevelLight(lightArgb)
    val lightDark = bevelDark(lightArgb)
    val accentArgb = accent.toArgbLong()
    val accentLight = bevelLight(accentArgb)
    val accentDark = bevelDark(accentArgb)
    for (i in parts.indices) {
        val p = parts[i]
        val px = cx + sway * (0.15f + 0.25f * p.y) + p.x * s
        val py = groundY - (p.y + p.h) * s
        val pos = Offset(px, py)
        val rectSize = Size(p.w * s, p.h * s)
        when (p.tone) {
            0 -> bevelRect(dark, pos, rectSize, cell, darkLight, darkDark)
            1 -> bevelRect(body, pos, rectSize, cell, bodyLight, bodyDark)
            2 -> bevelRect(light, pos, rectSize, cell, lightLight, lightDark)
            else -> bevelRect(accent, pos, rectSize, cell, accentLight, accentDark)
        }
    }
}

/**
 * Bodenstreifen: der statische Boden unter allem. Welches Muster und
 * welche Farben, sagt die Kulisse (Ground.style, siehe GroundStyles.kt);
 * wo er beginnt, sagt ScenePaint.groundY und sonst niemand.
 */
internal fun DrawScope.drawGroundStrip(cell: Float, ground: Ground) {
    drawGroundStyle(cell, ScenePaint.groundY(size.height), ground)
}

/**
 * Die Kreisbahn als Kette blockiger Zellen. Die Zielzone ist grün mit
 * hellem Perfekt-Kern, die Falle eine Kette aus Minen mit rotem Lauflicht
 * (siehe MineField.kt) — alles im Pixel-Raster.
 *
 * Sand- und Zonenblöcke liegen im Raster der halben Zelle ([trackUnit],
 * auf 1080×2340 fünf Bildpunkte): Kanten, Umrisse, Licht-Kanten und
 * Blätter sind Vielfache davon. Siehe [TrackBlock].
 */
internal fun DrawScope.drawTrack(
    game: TimingGame,
    cx: Float,
    cy: Float,
    radius: Float,
    cell: Float,
    scene: SceneId,
    zoneScale: Float = 1f,
    beckonZone: Boolean = false,
    fx: FxState? = null
) {
    val style = ScenePaint.track(scene)
    // 60 statt 72 Segmente: Die einzelnen Kettenglieder bekommen sichtbaren
    // Abstand (Perlenketten-Look), statt sich zu überlappen. Die Zonen
    // bleiben durch ihre größeren Blöcke bewusst ein durchgehendes Band.
    val segments = TRACK_SEGMENTS
    val zoneHalf = game.effectiveZoneHalf()
    // Minen in fester Größe je Bildschirm, so groß, dass sie sich und den
    // Sand daneben in keiner Falle berühren (trapMinePixel). Sie liegen im
    // Takt der Blöcke auf den Plätzen, die die Falle frei lässt.
    val hasFake = game.hasFakeZone
    val minePx: Int
    val mineRedPx: Int
    val mineCount: Int
    val mineX: FloatArray
    val mineY: FloatArray
    val mineRed: BooleanArray
    if (!hasFake) {
        mineCount = 0
        minePx = 0
        mineRedPx = 0
        mineX = EmptyFloatArray
        mineY = EmptyFloatArray
        mineRed = EmptyBooleanArray
    } else if (fx != null) {
        mineCount = fillTrapMines(game, segments, zoneHalf, cx, cy, radius, cell, fx)
        minePx = fx.trapMinePx
        mineRedPx = fx.trapMineRedPx
        mineX = fx.mineXBuffer()
        mineY = fx.mineYBuffer()
        mineRed = fx.mineRedBuffer()
    } else {
        val trap = trapLayout(game, segments, zoneHalf, radius, cell)
        minePx = trap.px
        mineRedPx = trap.redPx
        val mines = trap.mines
        mineCount = mines.size
        if (mineCount == 0) {
            mineX = EmptyFloatArray
            mineY = EmptyFloatArray
            mineRed = EmptyBooleanArray
        } else {
            mineX = FloatArray(mineCount)
            mineY = FloatArray(mineCount)
            mineRed = BooleanArray(mineCount)
            for (i in 0 until mineCount) {
                val mine = mines[i]
                mineX[i] = cx + cos(mine.angle) * radius
                mineY[i] = cy + sin(mine.angle) * radius
                mineRed[i] = mine.red
            }
        }
    }
    // Die Zone wird zur Mitte hin größer (zoneBlockScale). Kleine Blöcke
    // zuerst gezeichnet, damit die größeren oben liegen.
    val zoneUnitInt = trackUnit(cell)
    val zoneUnit = zoneUnitInt.toFloat()
    val zoneBlocks: List<ZoneSlot>?
    val zoneCount: Int
    if (fx != null) {
        zoneBlocks = null
        zoneCount = fillZoneSlots(game, cx, cy, radius, cell, zoneScale, fx)
        val order = fx.zoneOrder
        val zLeft = fx.zoneLeft
        val zTop = fx.zoneTop
        val zOuter = fx.zoneOuter
        val zCore = fx.zoneCore
        for (i in 0 until zoneCount) {
            val idx = order[i]
            if (!zCore[idx] && !beckonZone) continue
            val outer = zOuter[idx]
            drawRect(
                color = ZoneCoreHalo,
                topLeft = Offset(zLeft[idx] - zoneUnit, zTop[idx] - zoneUnit),
                size = Size(outer + 2f * zoneUnit, outer + 2f * zoneUnit)
            )
        }
    } else {
        zoneBlocks = zoneSlots(game, cx, cy, radius, cell, zoneScale)
        zoneCount = zoneBlocks.size
        // Erst der goldene Saum des Perfekt-Kerns, dann alle Blöcke: Die
        // Nachbarn überdecken ihn, sichtbar bleibt er nur außen um den Kern.
        // Er ist eine Rasterstufe breit und folgt der gerundeten Außenkante.
        for (i in zoneBlocks.indices) {
            val z = zoneBlocks[i]
            if (!z.core && !beckonZone) continue
            val b = z.block
            drawRect(
                color = ZoneCoreHalo,
                topLeft = Offset(b.left - b.unit, b.top - b.unit),
                size = Size(b.outer + 2f * b.unit, b.outer + 2f * b.unit)
            )
        }
    }
    val fakeHalf = if (hasFake) game.fakeZoneHalf() else 0f
    val sandUnitInt = zoneUnitInt
    val sandUnits = floor(cell * 3f / sandUnitInt + 1e-4f).toInt().coerceAtLeast(3)
    val sandOuter = (sandUnits * sandUnitInt).toFloat()
    val sandHalfOuter = sandOuter / 2f
    val sandUnit = zoneUnit
    val sandInner = sandOuter - 2f * sandUnit
    val sandOuterSize = Size(sandOuter, sandOuter)
    val sandInnerSize = Size(sandInner, sandInner)
    val sandUnitSize = Size(sandUnit, sandUnit)
    val sandBlockColor = Color(style.block)
    val sandLightColor = Color(style.light)
    val sandDarkColor = Color(style.dark)
    val sandAccentColor = Color(style.accent)
    val sandPattern = style.pattern
    val sandMid = (((sandInner / sandUnit).roundToInt() - 1) / 2) * sandUnit
    val sandFugeSize = Size(sandInner - 2f * sandUnit, sandUnit)
    val sandSnowCapSize = Size(sandInner, sandUnit)
    val sandSnowDropSize = Size(sandUnit, sandUnit * 2f)
    val hasTrackMarks = (game.phase == GamePhase.RUNNING || game.phase == GamePhase.DYING) &&
        (game.hasTempo || game.isMirrorZone)
    if (sandPattern == BlockPattern.ROEHRE) {
        // 60 Segmente passen exakt in 64-Bit-Bitmasken (keine Allokation pro Frame).
        var neutralMask = 0L
        var zoneMask = 0L
        var mineMask = 0L
        for (k in 0 until segments) {
            val a = TRACK_ANGLES[k]
            val bit = 1L shl k
            if (abs(TimingGame.wrapToPi(a - game.zoneCenter)) <= zoneHalf) {
                zoneMask = zoneMask or bit
                continue
            }
            if (hasFake && abs(TimingGame.wrapToPi(a - game.fakeZoneCenter)) <= fakeHalf) {
                mineMask = mineMask or bit
                continue
            }
            val px = cx + TRACK_COS[k] * radius
            val py = cy + TRACK_SIN[k] * radius
            val bLeft = (((px - sandHalfOuter) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
            val bTop = (((py - sandHalfOuter) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
            if (mineCount > 0) {
                val bCenterX = bLeft + sandHalfOuter
                val bCenterY = bTop + sandHalfOuter
                var underMine = false
                for (m in 0 until mineCount) {
                    if (mineTouchesBlock(mineX[m] - bCenterX, mineY[m] - bCenterY, minePx, sandHalfOuter)) {
                        underMine = true
                        break
                    }
                }
                if (underMine) {
                    mineMask = mineMask or bit
                    continue
                }
            }
            neutralMask = neutralMask or bit
        }

        // Schlanke, elegante 16-Bit-Metallröhre (v1-Proportionen), damit Dottie und Zielzone dominieren.
        val pipeOuter = sandOuter
        val pipeHalf = pipeOuter / 2f
        val pipeOuterSize = Size(pipeOuter, pipeOuter)
        val pipeDarkSide = sandInner.coerceAtLeast(sandUnit * 2f)
        val pipeDarkSize = Size(pipeDarkSide, pipeDarkSide)
        val pipeMidSide = (sandInner - sandUnit).coerceAtLeast(sandUnit)
        val pipeMidSize = Size(pipeMidSide, pipeMidSide)
        val pipeHiSide = (sandInner - 2f * sandUnit).coerceAtLeast(sandUnit)
        val pipeHiSize = Size(pipeHiSide, pipeHiSide)

        // Zeichnet einen einzelnen Rohrpass entlang aller neutralen Segmente inkl. 3 Brückenschritten
        // und einem halben Übergangsschritt direkt an die grüne Zielzone (nie in eine Minenlücke!).
        fun drawPipePass(color: Color, layerSize: Size, inset: Float) {
            for (k in 0 until segments) {
                if ((neutralMask and (1L shl k)) == 0L) continue
                val px = cx + TRACK_COS[k] * radius
                val py = cy + TRACK_SIN[k] * radius
                val baseLeft = (((px - pipeHalf) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
                val baseTop = (((py - pipeHalf) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
                drawRect(color, Offset(baseLeft + inset, baseTop + inset), layerSize)

                val next = (k + 1) % segments
                val nextBit = 1L shl next
                if ((neutralMask and nextBit) != 0L) {
                    val nx = cx + TRACK_COS[next] * radius
                    val ny = cy + TRACK_SIN[next] * radius
                    for (step in 1..3) {
                        val t = step / 4f
                        val bx = px + (nx - px) * t
                        val by = py + (ny - py) * t
                        val bl = (((bx - pipeHalf) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
                        val bt = (((by - pipeHalf) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
                        drawRect(color, Offset(bl + inset, bt + inset), layerSize)
                    }
                } else if ((zoneMask and nextBit) != 0L && (mineMask and nextBit) == 0L) {
                    val nx = cx + TRACK_COS[next] * radius
                    val ny = cy + TRACK_SIN[next] * radius
                    val bx = (px + nx) * 0.5f
                    val by = (py + ny) * 0.5f
                    val bl = (((bx - pipeHalf) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
                    val bt = (((by - pipeHalf) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
                    drawRect(color, Offset(bl + inset, bt + inset), layerSize)
                }

                val prev = (k + segments - 1) % segments
                val prevBit = 1L shl prev
                if ((zoneMask and prevBit) != 0L && (mineMask and prevBit) == 0L) {
                    val qx = cx + TRACK_COS[prev] * radius
                    val qy = cy + TRACK_SIN[prev] * radius
                    val bx = (px + qx) * 0.5f
                    val by = (py + qy) * 0.5f
                    val bl = (((bx - pipeHalf) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
                    val bt = (((by - pipeHalf) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
                    drawRect(color, Offset(bl + inset, bt + inset), layerSize)
                }
            }
        }

        // 4-Lagen-Zylinderschattierung über die komplette zusammenhängende Röhre:
        drawPipePass(OutlineColor, pipeOuterSize, 0f)
        drawPipePass(sandDarkColor, pipeDarkSize, sandUnit)
        drawPipePass(sandBlockColor, pipeMidSize, sandUnit)
        drawPipePass(sandLightColor, pipeHiSize, sandUnit)

        // Pass 5: Feine senkrecht zum Ring stehende, verschraubte Rohrflansche
        // (alle 5 neutralen Segmente + an beiden Zonen-Endkappen ohne Minenkontakt).
        val rSpan = pipeHalf + sandUnit * 0.7f
        val flangeFace = (sandUnit * 1.8f).coerceAtLeast(sandUnit)
        val flangeFaceHalf = flangeFace / 2f
        val flangeOut = flangeFace + 2f * sandUnit
        val flangeOutHalf = flangeOut / 2f
        val flangeOutSize = Size(flangeOut, flangeOut)
        val flangeFaceSize = Size(flangeFace, flangeFace)
        val rivetSpan = rSpan * 0.85f

        for (k in 0 until segments) {
            if ((neutralMask and (1L shl k)) == 0L) continue
            val prev = (k + segments - 1) % segments
            val next = (k + 1) % segments
            val prevBit = 1L shl prev
            val nextBit = 1L shl next
            val bothNeutral = (neutralMask and prevBit) != 0L && (neutralMask and nextBit) != 0L
            val bordersZone = ((zoneMask and prevBit) != 0L || (zoneMask and nextBit) != 0L) &&
                (mineMask and prevBit) == 0L && (mineMask and nextBit) == 0L
            val isRegularFlange = k % 5 == 0 && bothNeutral
            if (!isRegularFlange && !bordersZone) continue

            val rx = TRACK_COS[k]
            val ry = TRACK_SIN[k]
            val fcx = cx + rx * radius
            val fcy = cy + ry * radius

            // 1) Dunkler Kontur-Rahmen des schlanken radialen Flansch-Bands
            for (s in -1..1) {
                val offR = s * rSpan
                val fx = (((fcx + rx * offR - flangeOutHalf) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
                val fy = (((fcy + ry * offR - flangeOutHalf) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
                drawRect(OutlineColor, Offset(fx, fy), flangeOutSize)
            }
            // 2) Metallkörper + obere Lichtkante
            for (s in -1..1) {
                val offR = s * rSpan
                val fx = (((fcx + rx * offR - flangeFaceHalf) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
                val fy = (((fcy + ry * offR - flangeFaceHalf) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
                drawRect(if (s <= 0) sandLightColor else sandBlockColor, Offset(fx, fy), flangeFaceSize)
            }
            // 3) Dezente dunkle Mittelfuge des Flansches
            val gx = (((fcx - sandUnit * 0.5f) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
            val gy = (((fcy - sandUnit * 0.5f) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
            drawRect(sandDarkColor, Offset(gx, gy), sandUnitSize)
            // 4) Zwei scharfe Pixel-Nieten auf innerer & äußerer Flansch-Schulter
            val n1x = (((fcx - rx * rivetSpan - sandUnit * 0.5f) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
            val n1y = (((fcy - ry * rivetSpan - sandUnit * 0.5f) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
            val n2x = (((fcx + rx * rivetSpan - sandUnit * 0.5f) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
            val n2y = (((fcy + ry * rivetSpan - sandUnit * 0.5f) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
            drawRect(sandAccentColor, Offset(n1x, n1y), sandUnitSize)
            drawRect(sandLightColor, Offset(n2x, n2y), sandUnitSize)
        }
        // SPIEGEL und TEMPO bleiben unverändert auf der Röhre lesbar.
        if (hasTrackMarks) {
            for (k in 0 until segments) {
                if ((neutralMask and (1L shl k)) == 0L) continue
                val a = TRACK_ANGLES[k]
                TrackMarks.at(game, a, segments)?.let { mark ->
                    val px = cx + TRACK_COS[k] * radius
                    val py = cy + TRACK_SIN[k] * radius
                    val bLeft = (((px - sandHalfOuter) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
                    val bTop = (((py - sandHalfOuter) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
                    drawTrackMark(bLeft + sandUnit, bTop + sandUnit, sandInner, sandUnit, mark, travelOctant(a, game.direction))
                }
            }
        }
    } else {
    for (k in 0 until segments) {
        val a = TRACK_ANGLES[k]
        val px = cx + TRACK_COS[k] * radius
        val py = cy + TRACK_SIN[k] * radius

        // Die Zonenblöcke kommen nach der Schleife (zoneBlocks) und liegen
        // damit über dem Sand daneben.
        val inZone = abs(TimingGame.wrapToPi(a - game.zoneCenter)) <= zoneHalf
        if (inZone) continue

        // Die Fallenbreite kommt aus der Engine, nicht aus dem Renderer:
        // Die Falle misst sich wie die echte Zone.
        val inFake = hasFake && abs(TimingGame.wrapToPi(a - game.fakeZoneCenter)) <= fakeHalf

        // Die Falle ist eine Kette aus Minen statt aus Blöcken: Hier
        // bleibt die Bahn frei, die Minen kommen nach der Schleife — auf
        // genau diese Plätze (trapChain), der Sand daneben bleibt liegen.
        // Liegt die Falle auf der Zone, gewinnt die Zone: Grün bleibt Grün.
        if (inFake) continue

        val bLeft = (((px - sandHalfOuter) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
        val bTop = (((py - sandHalfOuter) / sandUnitInt).roundToInt() * sandUnitInt).toFloat()
        // Nur im Notfall (winzige Bahn unter PULS, siehe trapChain) reicht
        // eine Mine an den Sand heran; dann bleibt dieser Block frei.
        // Gemessen an der gerundeten Lage, die wirklich gezeichnet wird.
        if (mineCount > 0) {
            val bCenterX = bLeft + sandHalfOuter
            val bCenterY = bTop + sandHalfOuter
            var underMine = false
            for (m in 0 until mineCount) {
                if (mineTouchesBlock(mineX[m] - bCenterX, mineY[m] - bCenterY, minePx, sandHalfOuter)) {
                    underMine = true
                    break
                }
            }
            if (underMine) continue
        }
        drawTrackBlock(
            left = bLeft,
            top = bTop,
            inner = sandInner,
            unit = sandUnit,
            outerSize = sandOuterSize,
            innerSize = sandInnerSize,
            unitSize = sandUnitSize,
            fugeSize = sandFugeSize,
            snowCapSize = sandSnowCapSize,
            snowDropSize = sandSnowDropSize,
            mid = sandMid,
            blockColor = sandBlockColor,
            lightColor = sandLightColor,
            darkColor = sandDarkColor,
            accentColor = sandAccentColor,
            pattern = sandPattern
        )
        // SPIEGEL und TEMPO zeigen sich auf der Bahn, bevor sie wirken
        // (ab v2.36, siehe LateTwistMarks.kt).
        if (hasTrackMarks) {
            TrackMarks.at(game, a, segments)?.let { mark ->
                drawTrackMark(bLeft + sandUnit, bTop + sandUnit, sandInner, sandUnit, mark, travelOctant(a, game.direction))
            }
        }
    }
    }

    if (fx != null) {
        val order = fx.zoneOrder
        val zLeft = fx.zoneLeft
        val zTop = fx.zoneTop
        val zOuter = fx.zoneOuter
        val zCore = fx.zoneCore
        val zMirrored = fx.zoneMirrored
        for (i in 0 until zoneCount) {
            val idx = order[i]
            drawZoneBlock(zLeft[idx], zTop[idx], zOuter[idx], zoneUnit, zCore[idx], zMirrored[idx], style.motif)
        }
    } else {
        val slots = zoneBlocks!!
        for (i in slots.indices) {
            val z = slots[i]
            drawZoneBlock(z.block, z.core, z.mirrored, style.motif)
        }
    }

    // Die Minen der Falle: so viele, wie TrapPaint.count aus der
    // Grundbreite ergibt, im Takt der Blöcke über die Breite
    // fakeZoneHalf(). Erst alle Ränder, dann alle Kugeln:
    // Benachbarte Minen teilen sich ihren Rand, die Kugeln berühren sich
    // nie (trapMinePixel).
    // Rote Minen sind immer eine Pixelstufe größer (trapLayout).
    if (mineCount > 0) {
        for (i in 0 until mineCount) {
            drawMineRim(mineX[i], mineY[i], if (mineRed[i]) mineRedPx else minePx)
        }
        for (i in 0 until mineCount) {
            val red = mineRed[i]
            drawMineBody(mineX[i], mineY[i], if (red) mineRedPx else minePx, red)
        }
    }
}

/**
 * Ein normaler Block der Bahn ([b], siehe [sandBlock]) im Material der
 * Welt ([style], aus [ScenePaint.track]): Umriss eine Rasterstufe breit
 * wie bisher, darin die Fläche mit Bevel und darauf das Muster der Welt.
 *
 * Kante und Muster liegen im Raster der Bahn (Kante = [TrackBlock.unit]),
 * genau wie Umriss und Blätter der Zone — sonst säßen sie neben den
 * Minen in krummen Pixeln. Die Mitte `m` ist auf eine ganze Stufe
 * abgerundet: Bei einer geraden Zahl von Stufen gibt es keine echte
 * Mitte, und ein halbes Rasterpixel läse sich unscharf.
 */
internal fun DrawScope.drawTrackBlock(b: TrackBlock, style: TrackStyle) {
    val unit = b.unit
    val inner = b.outer - 2f * unit
    val mid = (((inner / unit).roundToInt() - 1) / 2) * unit
    drawTrackBlock(
        left = b.left,
        top = b.top,
        inner = inner,
        unit = unit,
        outerSize = Size(b.outer, b.outer),
        innerSize = Size(inner, inner),
        unitSize = Size(unit, unit),
        fugeSize = Size(inner - 2f * unit, unit),
        snowCapSize = Size(inner, unit),
        snowDropSize = Size(unit, unit * 2f),
        mid = mid,
        blockColor = Color(style.block),
        lightColor = Color(style.light),
        darkColor = Color(style.dark),
        accentColor = Color(style.accent),
        pattern = style.pattern
    )
}

private fun DrawScope.drawTrackBlock(
    left: Float,
    top: Float,
    inner: Float,
    unit: Float,
    outerSize: Size,
    innerSize: Size,
    unitSize: Size,
    fugeSize: Size,
    snowCapSize: Size,
    snowDropSize: Size,
    mid: Float,
    blockColor: Color,
    lightColor: Color,
    darkColor: Color,
    accentColor: Color,
    pattern: BlockPattern
) {
    drawRect(color = OutlineColor, topLeft = Offset(left, top), size = outerSize)
    val l = left + unit
    val t = top + unit
    bevelRect(blockColor, Offset(l, t), innerSize, unit, lightColor, darkColor)
    // GLATT hat keinen Akzent (durchsichtig) — dort bleibt die Fläche leer.
    when (pattern) {
        BlockPattern.GLATT -> return
        // Waagrechte Fuge durch die Mitte, links und rechts eine Stufe frei.
        BlockPattern.FUGE -> if (fugeSize.width > 0f) drawRect(accentColor, Offset(l + unit, t + mid), fugeSize)
        // Zwei Maserungspunkte übereinander.
        BlockPattern.PLANKE -> {
            drawRect(accentColor, Offset(l + mid, t + unit), unitSize)
            drawRect(accentColor, Offset(l + mid, t + inner - 2f * unit), unitSize)
        }
        // Schneekappe über die ganze Oberkante, links eine Stufe tiefer
        // (angeweht wie auf den Nadelbäumen).
        BlockPattern.SCHNEEKAPPE -> {
            drawRect(accentColor, Offset(l, t), snowCapSize)
            drawRect(accentColor, Offset(l, t), snowDropSize)
        }
        // Zwei Nieten in gegenüberliegenden Ecken.
        BlockPattern.NIETEN -> {
            drawRect(accentColor, Offset(l + unit, t + unit), unitSize)
            drawRect(accentColor, Offset(l + inner - 2f * unit, t + inner - 2f * unit), unitSize)
        }
        // Ein Lämpchen in der Mitte.
        BlockPattern.LAEMPCHEN -> drawRect(accentColor, Offset(l + mid, t + mid), unitSize)
        // Glühender Riss (Vulkan-Basalt).
        BlockPattern.RISS -> {
            drawRect(accentColor, Offset(l + unit, t + mid), unitSize)
            drawRect(accentColor, Offset(l + mid, t + unit), unitSize)
        }
        // Schimmernde Blase (Tiefsee).
        BlockPattern.BLASE -> drawRect(accentColor, Offset(l + unit, t + unit), unitSize)
        // Blütenpixel (Kirschblüte).
        BlockPattern.BLUETE -> {
            drawRect(accentColor, Offset(l + mid, t + unit), unitSize)
            drawRect(accentColor, Offset(l + inner - 2f * unit, t + mid), unitSize)
        }
        // Eiskristall-Facette (Polarlicht).
        BlockPattern.EISKRISTALL -> {
            drawRect(accentColor, Offset(l + unit, t + inner - 2f * unit), unitSize)
            drawRect(accentColor, Offset(l + inner - 2f * unit, t + unit), unitSize)
        }
        // Vernietetes Rohrsegment-Fallback für Einzelblock-Vorschauen.
        BlockPattern.ROEHRE -> {
            drawRect(lightColor, Offset(l, t + unit), Size(inner, unit))
            drawRect(accentColor, Offset(l + unit, t + unit), unitSize)
            drawRect(darkColor, Offset(l + inner - 2f * unit, t + inner - 2f * unit), unitSize)
        }
    }
}

/** Zahl der Blöcke auf der Bahn. */
internal const val TRACK_SEGMENTS = 60

internal val TRACK_ANGLES = FloatArray(TRACK_SEGMENTS) { trackSlotAngle(it, TRACK_SEGMENTS) }
internal val TRACK_COS = FloatArray(TRACK_SEGMENTS) { cos(TRACK_ANGLES[it]) }
internal val TRACK_SIN = FloatArray(TRACK_SEGMENTS) { sin(TRACK_ANGLES[it]) }
private val ZONE_SLOT_ORDER = Comparator<ZoneSlot> { a, b -> a.scale.compareTo(b.scale) }

/**
 * Die Rasterstufe der Bahn: eine halbe Zelle, ganzzahlig gerundet und
 * mindestens 1 px — auf 1080×2340 fünf Bildpunkte.
 *
 * Warum die halbe Zelle: Alles, womit auf der Bahn gespielt wird — Sand,
 * Zone und Minen — teilt sich so eine Pixelstufe. Die Minen zeichnen ihr
 * Sprite in genau diesem Maß (5 px auf 1080×2340, siehe [minePixel]);
 * Umrisse, Blätter und Licht-Kanten der Blöcke waren dagegen in krummen
 * Größen zwischen 2 und 8 px gesetzt und wirkten neben den Minen unscharf.
 * Die Welt dahinter (Wolken, Büsche, Boden) bleibt bei ganzen und
 * doppelten Zellen: Sie ist Kulisse und darf gröber sein.
 */
internal fun trackUnit(cell: Float): Int = (cell * 0.5f).roundToInt().coerceAtLeast(1)

/**
 * Ein Block der Bahn im Bild, fertig gerundet: linke obere Ecke
 * ([left], [top]) und Kante [outer] sind Vielfache der Rasterstufe
 * [unit] ([trackUnit]), gezählt ab dem Bildursprung. Der dunkle Umriss
 * ist überall genau eine Stufe breit, die Fläche darin ([inner]) also
 * `outer − 2 · unit`.
 */
internal class TrackBlock(val left: Float, val top: Float, val outer: Float, val unit: Float) {
    val inner: Float get() = outer - 2f * unit
    val faceLeft: Float get() = left + unit
    val faceTop: Float get() = top + unit
    val centerX: Float get() = left + outer / 2f
    val centerY: Float get() = top + outer / 2f
}

/**
 * Legt einen Block aus [units] Rasterstufen der Größe [unit] so ins
 * Raster, dass seine Mitte der Bahnposition ([x], [y]) so nah wie möglich
 * bleibt (höchstens eine halbe Stufe daneben).
 */
private fun snapBlock(x: Float, y: Float, units: Int, unit: Int): TrackBlock {
    val outer = units * unit
    val left = ((x - outer / 2f) / unit).roundToInt() * unit
    val top = ((y - outer / 2f) / unit).roundToInt() * unit
    return TrackBlock(left.toFloat(), top.toFloat(), outer.toFloat(), unit.toFloat())
}

/**
 * Ein Sandblock an der Bahnposition ([x], [y]): außen 3 Zellen (auf
 * 1080×2340 30 px, sechs Stufen), Umriss eine Stufe, Sandfläche
 * `3 Zellen − 2 Stufen` (20 px). Passt die Kante nicht auf das Raster
 * (etwa Zelle 7 px, Stufe 4 px), wird sie abgerundet — nie größer als
 * 3 Zellen, damit die Abstände der Minen ([mineBlockDistance]) halten.
 */
internal fun sandBlock(x: Float, y: Float, cell: Float): TrackBlock {
    val unit = trackUnit(cell)
    val units = floor(cell * 3f / unit + 1e-4f).toInt().coerceAtLeast(3)
    return snapBlock(x, y, units, unit)
}

/**
 * Ein Zonenblock an der Bahnposition ([x], [y]) mit dem Anteil [scale]
 * ([zoneBlockScale]) der vollen Größe von 5 Zellen: Kante auf ganze
 * Rasterstufen gerundet, mindestens vier (Umriss, zwei Stufen Gras,
 * Umriss). Auf 1080×2340 sind das 30 bis 50 px.
 */
internal fun zoneBlock(x: Float, y: Float, cell: Float, scale: Float): TrackBlock {
    val unit = trackUnit(cell)
    val units = (cell * scale * 5f / unit).roundToInt().coerceAtLeast(4)
    return snapBlock(x, y, units, unit)
}

/** Ein Block der grünen Zone vor dem Zeichnen: Lage und Maß, Anteil, Kern, gespiegelt. */
internal class ZoneSlot(val block: TrackBlock, val scale: Float, val core: Boolean, val mirrored: Boolean)

/**
 * Die Blöcke der grünen Zone, wie [drawTrack] sie zeichnet: in der
 * Reihenfolge des Zeichnens, kleine zuerst, damit die größeren oben
 * liegen. Kern und Breite kommen aus der Engine: Was hier leuchtet, ist
 * exakt das Fenster, das der Tap auch wertet.
 */
internal fun zoneSlots(
    game: TimingGame,
    cx: Float,
    cy: Float,
    radius: Float,
    cell: Float,
    zoneScale: Float = 1f
): List<ZoneSlot> {
    val segments = TRACK_SEGMENTS
    val zoneHalf = game.effectiveZoneHalf()
    // Gemessen bis einen halben Block über den Rand hinaus: Sonst schrumpft
    // ein Block, der zufällig genau auf der Grenze liegt, auf Sandgröße,
    // und eine schmale Zone (drei Blöcke) wirkt schief und kürzer.
    val taper = zoneHalf + PI.toFloat() / segments
    val slots = ArrayList<ZoneSlot>()
    for (k in 0 until segments) {
        val a = TRACK_ANGLES[k]
        val rel = abs(TimingGame.wrapToPi(a - game.zoneCenter))
        if (rel > zoneHalf) continue
        val scale = zoneBlockScale(rel / taper)
        slots += ZoneSlot(
            block = zoneBlock(cx + TRACK_COS[k] * radius, cy + TRACK_SIN[k] * radius, cell, scale * zoneScale),
            scale = scale,
            core = rel <= game.perfectHalf(),
            mirrored = k % 2 == 1
        )
    }
    slots.sortWith(ZONE_SLOT_ORDER)
    return slots
}

/**
 * Befüllt die wiederverwendbaren Zonenpuffer in [fx] ohne Listen- oder
 * Objektallokation pro Frame und liefert die Anzahl der aktiven Blöcke.
 */
internal fun fillZoneSlots(
    game: TimingGame,
    cx: Float,
    cy: Float,
    radius: Float,
    cell: Float,
    zoneScale: Float,
    fx: FxState
): Int {
    val segments = TRACK_SEGMENTS
    val unit = trackUnit(cell)
    val zoneHalf = game.effectiveZoneHalf()
    val taper = zoneHalf + PI.toFloat() / segments
    val perfectHalf = game.perfectHalf()
    val zLeft = fx.zoneLeft
    val zTop = fx.zoneTop
    val zOuter = fx.zoneOuter
    val zScales = fx.zoneScales
    val zCore = fx.zoneCore
    val zMirrored = fx.zoneMirrored
    val order = fx.zoneOrder
    var count = 0
    for (k in 0 until segments) {
        val a = TRACK_ANGLES[k]
        val rel = abs(TimingGame.wrapToPi(a - game.zoneCenter))
        if (rel > zoneHalf) continue
        val scale = zoneBlockScale(rel / taper)
        val x = cx + TRACK_COS[k] * radius
        val y = cy + TRACK_SIN[k] * radius
        val units = (cell * scale * zoneScale * 5f / unit).roundToInt().coerceAtLeast(4)
        val outer = units * unit
        val left = ((x - outer / 2f) / unit).roundToInt() * unit
        val top = ((y - outer / 2f) / unit).roundToInt() * unit
        zLeft[count] = left.toFloat()
        zTop[count] = top.toFloat()
        zOuter[count] = outer.toFloat()
        zScales[count] = scale
        zCore[count] = rel <= perfectHalf
        zMirrored[count] = k % 2 == 1
        order[count] = count
        count++
    }
    for (i in 1 until count) {
        val key = order[i]
        val keyScale = zScales[key]
        var j = i - 1
        while (j >= 0 && zScales[order[j]] > keyScale) {
            order[j + 1] = order[j]
            j--
        }
        order[j + 1] = key
    }
    return count
}

/**
 * Wie groß ein Zonenblock im Abstand [d] von der Zonenmitte ist (0 =
 * Mitte, 1 = einen halben Block hinter dem Rand), als Anteil der vollen
 * Größe: in der Mitte 1, bei 1 genau 0,6 — so groß wie ein Sandblock (3
 * von 5 Zellen). Dazwischen ein Viertel Kosinus: Die Blöcke bleiben lange
 * fast voll groß und werden erst zu den Enden hin schmaler.
 *
 * So zeigt die Zone ohne Worte zur Mitte, wo Perfekt liegt, und wirkt
 * trotzdem nie schmaler, als sie trifft: Der äußerste Block einer breiten
 * Zone bekommt etwa 0,67, der einer schmalen (drei Blöcke) etwa 0,77.
 * Das Trefferfenster ändert sich nicht, nur die Zeichnung. Gezeichnet
 * wird der Anteil auf ganze Rasterstufen gerundet ([zoneBlock]).
 */
internal fun zoneBlockScale(d: Float): Float =
    0.6f + 0.4f * cos(d.coerceIn(0f, 1f) * PI.toFloat() / 2f)

/**
 * Ein Block der grünen Zone ([block], siehe [zoneBlock]): dunkler Umriss
 * eine Rasterstufe breit, darin die Grasfläche, darauf Blätterbüschel wie
 * bei den Büschen und eine Licht-Kante wie bei den Knöpfen — hell oben
 * und links, dunkel unten und rechts. Im Perfekt-Kern ([core]) ist alles
 * heller; den goldenen Saum zeichnet [drawTrack] vorher. Der Umriss ist
 * auch im Kern nur eine Stufe breit: Hervorgehoben wird der Kern durch
 * Farbe und Saum, nicht durch einen dickeren Rand.
 *
 * Alles liegt im Raster der Bahn ([trackUnit]): Die Grasfläche ist in
 * `n = inner / unit` Rasterpixel geteilt, Büschel und Tupfer sind ganze
 * Rasterpixel, ihre Lage wächst mit `n / 8` mit (auf 1080×2340 ist der
 * volle Block 10 Stufen, die Grasfläche 8).
 *
 * Früher saß im Kern eine rosa Blüte mit gelber Mitte. Sie ist weg: Das
 * Rot direkt neben der Nebelwolke irritierte die Tester — es las sich wie
 * ein Warnsignal oder eine Mine, nicht wie das Ziel.
 *
 * Die Zone war das einzige flache Element neben Wolken, Kaktus und Minen.
 * Die Form bleibt bewusst ein Quadrat: Die runden Minen unterscheiden sich
 * so auch ohne Farbe von der Zone (Rot-Grün-Schwäche), und die
 * überlappenden Quadrate lesen sich weiter als durchgehendes Band.
 *
 * [mirrored] spiegelt die Spalten der Büschel, damit nicht jeder Block
 * gleich aussieht.
 *
 * [motif] ist das Motiv der Welt ([ScenePaint.track], vom Aufrufer schon
 * geholt statt je Block neu): Der Körper bleibt in jeder Welt grün, denn
 * die Zone ist das Signal. Blätter und Tupfer trägt nur
 * die WIESE, die anderen Welten ein Motiv von ein paar Pixeln
 * ([ScenePaint.motif]); der Kern-Akzent ist nie rot oder rosa.
 */
internal fun DrawScope.drawZoneBlock(block: TrackBlock, core: Boolean, mirrored: Boolean, motif: ZoneMotif) {
    drawZoneBlock(block.left, block.top, block.outer, block.unit, core, mirrored, motif)
}

private fun DrawScope.drawZoneBlock(
    blockLeft: Float,
    blockTop: Float,
    blockOuter: Float,
    unit: Float,
    core: Boolean,
    mirrored: Boolean,
    motif: ZoneMotif
) {
    val inner = blockOuter - 2f * unit
    val left = blockLeft + unit
    val top = blockTop + unit
    val n = (inner / unit).roundToInt()
    val unitSize = Size(unit, unit)
    drawRect(color = OutlineColor, topLeft = Offset(blockLeft, blockTop), size = Size(blockOuter, blockOuter))
    drawRect(color = if (core) GrassLight else GrassDark, topLeft = Offset(left, top), size = Size(inner, inner))
    // Blätter und Tupfer gehören zur Wiese. Die anderen Welten setzen ihr
    // eigenes Motiv (unten, nach der Kante); zwei Muster übereinander
    // machten die Fläche unruhig.
    if (motif == ZoneMotif.WIESE) {
        val f = n / 8f
        // Blätterbüschel: ein Pixel, sein rechter Nachbar und der darüber.
        val leaf = if (core) GrassLeafCore else GrassLight
        for (i in ZONE_LEAF_COLS.indices) {
            val col = (ZONE_LEAF_COLS[i] * f).roundToInt()
            val row = (ZONE_LEAF_ROWS[i] * f).roundToInt()
            drawZonePixel(left, top, unit, unitSize, n, mirrored, col, row, leaf)
            drawZonePixel(left, top, unit, unitSize, n, mirrored, col + 1, row, leaf)
            drawZonePixel(left, top, unit, unitSize, n, mirrored, col, row - 1, leaf)
        }
        // Dunkle Tupfer, je ein Pixel.
        val deep = if (core) GrassDark else GrassDeep
        for (i in ZONE_SPECK_COLS.indices) {
            drawZonePixel(
                left, top, unit, unitSize, n, mirrored,
                (ZONE_SPECK_COLS[i] * f).roundToInt(),
                (ZONE_SPECK_ROWS[i] * f).roundToInt(),
                deep
            )
        }
    }
    // Licht-Kante wie bei den Eckknöpfen (drawSandBevel), eine Stufe breit:
    // erst der Schatten unten und rechts, dann das Licht oben und links darüber.
    val shade = if (core) GrassEdgeCore else GrassEdge
    val shine = if (core) GrassShineCore else GrassShine
    drawRect(shade, Offset(left, top + inner - unit), Size(inner, unit))
    drawRect(shade, Offset(left + inner - unit, top), Size(unit, inner))
    drawRect(shine, Offset(left, top), Size(inner - unit, unit))
    drawRect(shine, Offset(left, top), Size(unit, inner - unit))
    // Das Motiv der Welt liegt über der Kante, im Raster um die Mitte der
    // Grasfläche. Nicht gespiegelt: Es ist klein und mittig, ein
    // gespiegeltes Motiv sähe nur wie ein anderes aus. Die WIESE liefert
    // keine Pixel, dort bleiben die Blätter von oben.
    val mx = (left + inner / 2f - unit / 2f).roundToInt().toFloat()
    val my = (top + inner / 2f - unit / 2f).roundToInt().toFloat()
    // Mit Index statt for-in: Das läuft pro Zonenblock und Frame, ein
    // Iterator wäre jedes Mal eine Allokation.
    val px = ScenePaint.motif(motif, core)
    for (i in px.indices) {
        val p = px[i]
        drawRect(Color(p.color), Offset(mx + p.dx * unit, my + p.dy * unit), unitSize)
    }
}

/** Ein Rasterpixel der Grasfläche in Spalte [col], Zeile [row]; außerhalb fällt es weg. */
private fun DrawScope.drawZonePixel(
    left: Float,
    top: Float,
    unit: Float,
    unitSize: Size,
    n: Int,
    mirrored: Boolean,
    col: Int,
    row: Int,
    color: Color
) {
    if (col !in 0 until n || row !in 0 until n) return
    val c = if (mirrored) n - 1 - col else col
    drawRect(color = color, topLeft = Offset(left + c * unit, top + row * unit), size = unitSize)
}

/** Lage der Blätterbüschel auf der Grasfläche, in Achteln (Spalte, Zeile). */
private val ZONE_LEAF_COLS = intArrayOf(1, 4, 2)
private val ZONE_LEAF_ROWS = intArrayOf(2, 1, 4)

/** Lage der dunklen Tupfer, in Achteln (Spalte, Zeile). */
private val ZONE_SPECK_COLS = intArrayOf(4, 2, 5)
private val ZONE_SPECK_ROWS = intArrayOf(4, 6, 2)

private const val UNLOCK_BURST_SPARKS = 20

private val UNLOCK_BURST_COS = FloatArray(2 * UNLOCK_BURST_SPARKS) { idx ->
    val ring = idx / UNLOCK_BURST_SPARKS
    val k = idx % UNLOCK_BURST_SPARKS
    cos((k.toFloat() / UNLOCK_BURST_SPARKS + ring * 0.025f) * (2f * PI.toFloat()))
}

private val UNLOCK_BURST_SIN = FloatArray(2 * UNLOCK_BURST_SPARKS) { idx ->
    val ring = idx / UNLOCK_BURST_SPARKS
    val k = idx % UNLOCK_BURST_SPARKS
    sin((k.toFloat() / UNLOCK_BURST_SPARKS + ring * 0.025f) * (2f * PI.toFloat()))
}

/**
 * Freischalt-Zelebration: ein goldener Ring aus Pixel-Blöcken, der von der
 * Bahn nach außen aufsteigt und dabei verblasst — plus kurzer Goldschimmer
 * über dem ganzen Bild direkt am Anfang.
 */
internal fun DrawScope.drawUnlockBurst(
    timeLeft: Float,
    cx: Float,
    cy: Float,
    radius: Float,
    cell: Float,
    reducedMotion: Boolean = false
) {
    val progress = 1f - (timeLeft / CELEBRATE_SECONDS).coerceIn(0f, 1f)
    val fade = 1f - progress

    // Goldschimmer, nur im ersten Drittel spürbar
    val glow = screenFlashAlpha((fade - 0.66f).coerceAtLeast(0f) * 0.9f, reducedMotion)
    if (glow > 0f) {
        drawRect(color = DotBody.copy(alpha = glow))
    }

    // Zwei versetzte Pixel-Ringe wandern nach außen
    for (ring in 0 until 2) {
        val ringProgress = (progress - ring * 0.15f).coerceIn(0f, 1f)
        if (ringProgress <= 0f) continue
        val burstRadius = radius * (0.55f + ringProgress * 0.9f)
        val blockSize = cell * (3.5f - ring) * fade
        if (blockSize <= 0f) continue
        val halfBlock = blockSize / 2f
        val rectSize = Size(blockSize, blockSize)
        val color = (if (ring == 0) DotBody else DotShine).copy(alpha = fade)
        val baseIdx = ring * UNLOCK_BURST_SPARKS
        for (k in 0 until UNLOCK_BURST_SPARKS) {
            val idx = baseIdx + k
            val px = cx + UNLOCK_BURST_COS[idx] * burstRadius - halfBlock
            val py = cy + UNLOCK_BURST_SIN[idx] * burstRadius - halfBlock
            drawRect(
                color = color,
                topLeft = Offset(px, py),
                size = rectSize
            )
        }
    }
}

/** Radius des Vogels relativ zur Bildhöhe — auch für alles, was ihm ausweichen muss. */
internal const val DOT_RADIUS_SHARE = 0.026f

internal fun DrawScope.drawTimingDot(
    game: TimingGame,
    fx: FxState,
    cx: Float,
    cy: Float,
    radius: Float,
    skin: SkinId,
    hour: Int,
    month: Int,
    cell: Float = floor(size.height / 220f).coerceAtLeast(2f),
    skinTrail: Boolean = true
) {
    val h = size.height
    // == AP-31 release ==
    // Nach NOCH NICHT wackelt der Vogel 0,7 s seitlich (Plan 8.7, Mockup
    // feedback-check.html:605), wie Hand und Schriftzug (AP-22). Nur in
    // READY: Ein Start-Treffer beendet das Wackeln sofort.
    val wobble = if (game.phase == GamePhase.READY) notYetWobble(fx.notYetTime, 1.dp.toPx()) else 0f
    val px = cx + cos(game.angle) * radius + wobble
    // == /AP-31 ==
    var py = cy + sin(game.angle) * radius
    val r = h * DOT_RADIUS_SHARE * dotHitScale(game)

    // In die Bomben getippt: Der Vogel steht den Todes-Freeze über im
    // Rahmen wie bei jedem Tod und platzt dann in Stücke (drawBirdBurst)
    // statt des Mario-Hüpfers.
    val trapDeath = fx.deathTime >= 0f && game.lastDeathCause == DeathCause.TRAP
    val burstTime = fx.deathTime - TimingGame.DEATH_FREEZE_SECONDS

    // Mario-Tod: Während des Todes-Freeze bleibt der Vogel stehen, dann
    // hüpft er nach oben, dreht sich dabei auf den Rücken und fällt
    // kopfüber mit Gravitation unten aus dem Bild.
    var flip = 0f
    if (fx.deathTime >= 0f && !trapDeath) {
        val t = fx.deathTime - TimingGame.DEATH_FREEZE_SECONDS
        if (t > 0f) {
            py += (-DEATH_HOP_SPEED * t + 0.5f * DEATH_GRAVITY * t * t) * h
            if (py - r * 2f > h) return
            flip = 180f * (t / DEATH_FLIP_SECONDS).coerceAtMost(1f)
        }
    }

    val state = SkinState(
        elapsed = game.elapsed,
        score = game.score,
        perfectStreak = game.perfectStreak,
        hour = hour,
        month = month
    )

    // Dottie als Kugel (docs/bevel-look.md, Abschnitt 4): Jede Zelle
    // bekommt ihre Stufe auf der Lichtachse, zum Glanz des Skins hin statt
    // zu Weiß — so bleibt ein goldener Vogel golden. Die Glanzfarbe steht
    // einmal pro Frame fest, nicht pro Zelle.
    val shineArgb = SkinPaint.shine(skin, state)
    val birdCells = fx.birdCellsFor(skin, state, shineArgb)

    // TINTE und PHÖNIX ziehen ihr eigenes Nachbild, solange keine Spur gewählt ist.
    if (skinTrail && fx.deathTime < 0f && (game.phase == GamePhase.RUNNING || game.phase == GamePhase.READY)) {
        fx.trailPath.record(game.angle)
        if (SkinPaint.hasTrail(skin)) {
            for (step in SkinPaint.TRAIL_STEPS downTo 1) {
                val a = fx.trailPath.angleAt(step * SkinPaint.TRAIL_SPACING, game.angle, game.direction)
                drawTimingBird(
                    game = game,
                    skin = skin,
                    birdCells = birdCells,
                    shineArgb = shineArgb,
                    r = r,
                    centerX = cx + cos(a) * radius,
                    centerY = cy + sin(a) * radius,
                    alpha = 0.34f / step
                )
            }
        }
    }

    val targetRight = sin(game.angle) * game.direction <= 0f
    fx.eye.update(targetRight, game.elapsed, fx.reducedMotion)
    val facing = fx.eye.value
    val pupilFacing = fx.eye.pupil

    if (trapDeath && burstTime > 0f) {
        drawBirdBurst(px, py, r, burstTime, h) { col, row ->
            Color(birdCells[row * 13 + col])
        }
    } else if (flip > 0f) {
        rotate(degrees = flip, pivot = Offset(px, py)) {
            drawTimingBird(game, skin, birdCells, shineArgb, r, px, py, facing = facing, pupilFacing = pupilFacing)
        }
    } else {
        drawTimingBird(game, skin, birdCells, shineArgb, r, px, py, facing = facing, pupilFacing = pupilFacing)
    }

    // Todesmarker (Plan 3.2): Im Freeze steht ein weißer Pixelrahmen um
    // den Vogel — genau dort ist es passiert. Mit dem Hüpfer ist er weg,
    // dann steht die Ursache als Text unter dem Ring.
    if (fx.deathTime >= 0f && fx.deathTime < TimingGame.DEATH_FREEZE_SECONDS) {
        drawDeathFrame(px, py, r, cell)
    }
}

private fun DrawScope.drawTimingBird(
    game: TimingGame,
    skin: SkinId,
    birdCells: LongArray,
    shineArgb: Long,
    r: Float,
    centerX: Float,
    centerY: Float,
    alpha: Float = 1f,
    facing: Float = if (sin(game.angle) * game.direction > 0f) 0f else 1f,
    pupilFacing: Float = facing
) {
    drawPixelCircle(
        outline = OutlineColor,
        centerX = centerX,
        centerY = centerY,
        radius = r,
        alpha = alpha
    ) { col, row -> Color(birdCells[row * 13 + col]) }

    val u = (r * 2f) / GRID
    // Glanzpunkt und Auge folgen der sichtbaren Flugrichtung: Die
    // horizontale Geschwindigkeit ist ~ -sin(angle) * direction — beim
    // Wechsel gleitet das Auge in ~110 ms im halben Pixelraster über die
    // Kugel, die Pupille läuft leicht vor, und der Glanz blendet sauber um.
    val f = facing.coerceIn(0f, 1f)
    val pf = pupilFacing.coerceIn(0f, 1f)
    val eyeCol = ((2.0f + f * 5.5f) * 2f).roundToInt() * 0.5f
    val pupilCol = ((eyeCol + pf * 2.0f) * 2f).roundToInt() * 0.5f
    val shine = Color(shineArgb)
    // Weißer Kern im Glanzpunkt und eine halbe Zeile Schatten unter dem
    // Augenweiß: Der Glanz liegt auf der Kugel, das Auge in ihr.
    val eyeEdge = Color(BevelPaint.EYE_EDGE)
    val eyeOutline = SkinPaint.needsEyeOutline(skin)
    val rightShineAlpha = ((0.5f - f) * 2f).coerceIn(0f, 1f) * alpha
    val leftShineAlpha = ((f - 0.5f) * 2f).coerceIn(0f, 1f) * alpha
    if (rightShineAlpha > 0f) {
        drawTimingBirdRect(centerX, centerY, r, u, GRID - 4.5f, 2.5f, 2f, 2f, shine, rightShineAlpha)
        drawTimingBirdRect(centerX, centerY, r, u, GRID - 3.5f, 2.5f, 1f, 1f, Color.White, rightShineAlpha)
    }
    if (leftShineAlpha > 0f) {
        drawTimingBirdRect(centerX, centerY, r, u, 2.5f, 2.5f, 2f, 2f, shine, leftShineAlpha)
        drawTimingBirdRect(centerX, centerY, r, u, 2.5f, 2.5f, 1f, 1f, Color.White, leftShineAlpha)
    }
    if (eyeOutline) {
        drawTimingBirdRect(centerX, centerY, r, u, eyeCol, 2.5f, 3.5f, 0.5f, OutlineColor, alpha)
        drawTimingBirdRect(centerX, centerY, r, u, eyeCol, 7.0f, 3.5f, 0.5f, OutlineColor, alpha)
        if (f < 0.85f) {
            drawTimingBirdRect(centerX, centerY, r, u, eyeCol + 3.5f, 3f, 0.5f, 4f, OutlineColor, alpha)
        }
        if (f > 0.15f) {
            drawTimingBirdRect(centerX, centerY, r, u, eyeCol - 0.5f, 3f, 0.5f, 4f, OutlineColor, alpha)
        }
    }
    drawTimingBirdRect(centerX, centerY, r, u, eyeCol, 3f, 3.5f, 4f, Color.White, alpha)
    drawTimingBirdRect(centerX, centerY, r, u, eyeCol, 6.5f, 3.5f, 0.5f, eyeEdge, alpha)
    drawTimingBirdRect(centerX, centerY, r, u, pupilCol, 4f, 1.5f, 2f, OutlineColor, alpha)
}

private fun DrawScope.drawTimingBirdRect(
    centerX: Float,
    centerY: Float,
    r: Float,
    u: Float,
    col: Float,
    row: Float,
    cols: Float,
    rows: Float,
    color: Color,
    alpha: Float
) {
    drawRect(
        color = color,
        topLeft = Offset(centerX - r + col * u, centerY - r + row * u),
        size = Size(cols * u, rows * u),
        alpha = alpha
    )
}

/**
 * Die gewählte Spur auf der Bahn, ein Bild weiter. Was sie tut, steht in
 * [de.robinrehbein.punkt.game.TrailFx]; hier wird nur ausgemalt. [r] ist
 * der ruhende Vogel-Radius, ohne das Aufploppen beim Treffer.
 */
internal fun DrawScope.drawTrail(
    game: TimingGame,
    fx: FxState,
    trail: TrailId,
    cx: Float,
    cy: Float,
    radius: Float,
    r: Float
) {
    if (radius <= 0f || r <= 0f) return
    if (fx.deathTime >= 0f || (game.phase != GamePhase.RUNNING && game.phase != GamePhase.READY)) {
        // Mit dem Vogel endet seine Spur; der nächste Lauf fängt leer an.
        fx.trailFx.reset()
        fx.trailPath.reset()
        return
    }
    fx.trailFx.step(
        id = trail,
        angle = game.angle,
        direction = game.direction,
        elapsed = game.elapsed,
        arc = r / radius,
        visible = game.isDotVisible,
        still = fx.reducedMotion,
        playing = game.phase == GamePhase.RUNNING
    )
    fx.trailFx.draw(fx.trailRects, cx, cy, radius, r)
    drawTrailRects(fx.trailRects)
}

internal fun DrawScope.drawTrailRects(rects: TrailRects, alpha: Float = 1f) {
    for (i in 0 until rects.count) {
        drawRect(
            color = Color(rects.argb[i]),
            topLeft = Offset(rects.x[i], rects.y[i]),
            size = Size(rects.w[i], rects.h[i]),
            alpha = (rects.alpha[i] * alpha).coerceIn(0f, 1f)
        )
    }
}

/**
 * Der Vogel platzt (Tod durch die Bomben): Seine Pixel fallen in einen
 * äußeren und einen inneren Ring aus Tortenstücken und einen Kern
 * auseinander, jedes Stück fliegt aus der Mitte heraus (außen schneller), bekommt einen Schubs nach oben und fällt dann mit
 * [DEATH_GRAVITY] aus dem Bild; gegen Ende blassen sie aus. [time] sind
 * die Sekunden seit dem Ende des Todes-Freeze: Wie beim Mario-Hüpfer
 * steht der Vogel erst im Rahmen, während der Blitz abklingt, und platzt
 * dann zugleich mit der Explosion (drawTrapBoom).
 *
 * Dieselbe Zeichnung wie [drawPixelCircle], nur mit Versatz pro Stück;
 * alles hängt allein an [time], also ohne eigenen Zustand.
 */
private const val BURST_OUTLINE_BIT = 0x40
private const val BURST_PIECE_MASK = 0x3F
private const val BURST_CORE = BURST_OUTER + BURST_INNER

private val BIRD_BURST_CELLS: ByteArray = ByteArray(169).also { table ->
    val n = GRID.toInt()
    val mid = (GRID - 1f) / 2f
    val rr = GRID / 2f - 0.25f
    val twoPi = 2f * PI.toFloat()
    for (row in 0 until n) {
        for (col in 0 until n) {
            val dx = col - mid
            val dy = row - mid
            val dist = kotlin.math.sqrt(dx * dx + dy * dy)
            if (dist > rr) {
                table[row * n + col] = -1
            } else {
                val turn = (kotlin.math.atan2(dy, dx) + twoPi) / twoPi
                val piece = when {
                    dist < 1.5f -> BURST_CORE
                    dist < BURST_INNER_RADIUS -> BURST_OUTER + ((turn * BURST_INNER + 0.5f).toInt() % BURST_INNER)
                    else -> (turn * BURST_OUTER).toInt() % BURST_OUTER
                }
                val outlineBit = if (dist > rr - 1.1f) BURST_OUTLINE_BIT else 0
                table[row * n + col] = (piece or outlineBit).toByte()
            }
        }
    }
}

private val BURST_PIECE_VX = FloatArray(BURST_CORE + 1).also { vx ->
    val twoPi = 2f * PI.toFloat()
    for (piece in 0 until BURST_CORE) {
        val a: Float
        val speed: Float
        if (piece < BURST_OUTER) {
            a = (piece + 0.5f) / BURST_OUTER * twoPi
            speed = BURST_SPEED * (0.8f + 0.2f * (piece % 3))
        } else {
            a = (piece - BURST_OUTER + 1f) / BURST_INNER * twoPi
            speed = BURST_SPEED * (0.45f + 0.15f * (piece % 2))
        }
        vx[piece] = cos(a) * speed
    }
}

private val BURST_PIECE_VY = FloatArray(BURST_CORE + 1).also { vy ->
    val twoPi = 2f * PI.toFloat()
    for (piece in 0 until BURST_CORE) {
        val a: Float
        val speed: Float
        if (piece < BURST_OUTER) {
            a = (piece + 0.5f) / BURST_OUTER * twoPi
            speed = BURST_SPEED * (0.8f + 0.2f * (piece % 3))
        } else {
            a = (piece - BURST_OUTER + 1f) / BURST_INNER * twoPi
            speed = BURST_SPEED * (0.45f + 0.15f * (piece % 2))
        }
        vy[piece] = sin(a) * speed
    }
}

internal fun DrawScope.drawBirdBurst(
    centerX: Float,
    centerY: Float,
    radius: Float,
    time: Float,
    height: Float,
    cell: (col: Int, row: Int) -> Color
) {
    val alpha = (1f - (time - BURST_FADE_START) / (BURST_SECONDS - BURST_FADE_START)).coerceIn(0f, 1f)
    if (alpha <= 0f) return
    val n = GRID.toInt()
    val u = (radius * 2f) / GRID
    val left0 = centerX - radius
    val top0 = centerY - radius
    val cellSize = Size(u + 0.5f, u + 0.5f)
    val scale = time * height
    val hopY = (-BURST_HOP * time + 0.5f * DEATH_GRAVITY * time * time) * height
    val cells = BIRD_BURST_CELLS
    val pieceVx = BURST_PIECE_VX
    val pieceVy = BURST_PIECE_VY
    for (row in 0 until n) {
        val rowOffset = row * n
        val baseY = top0 + row * u + hopY
        for (col in 0 until n) {
            val entry = cells[rowOffset + col].toInt()
            if (entry < 0) continue
            val piece = entry and BURST_PIECE_MASK
            val color = if ((entry and BURST_OUTLINE_BIT) != 0) OutlineColor else cell(col, row)
            drawRect(
                color = color,
                topLeft = Offset(
                    (left0 + col * u + pieceVx[piece] * scale).roundToInt().toFloat(),
                    (baseY + pieceVy[piece] * scale).roundToInt().toFloat()
                ),
                size = cellSize,
                alpha = alpha
            )
        }
    }
}

private val EmptyFloatArray = FloatArray(0)
private val EmptyBooleanArray = BooleanArray(0)

/**
 * Weißer Rahmen um den Vogel, gezeichnet als vier Pixelbalken im
 * Raster der Bahn ([cell]), mit dunkler Kontur außen herum, damit er auch
 * vor hellem Himmel steht.
 */
private fun DrawScope.drawDeathFrame(px: Float, py: Float, r: Float, cell: Float) {
    val half = r + cell * 2f
    val stroke = cell
    drawDeathFrameRect(px, py, half, inset = stroke * 0.5f, width = stroke * 2f, color = OutlineColor)
    drawDeathFrameRect(px, py, half, inset = 0f, width = stroke, color = Color.White)
}

private fun DrawScope.drawDeathFrameRect(
    px: Float,
    py: Float,
    half: Float,
    inset: Float,
    width: Float,
    color: Color
) {
    val left = px - half - inset
    val top = py - half - inset
    val side = (half + inset) * 2f
    val horizSize = Size(side, width)
    val vertSize = Size(width, side)
    drawRect(color, Offset(left, top), horizSize)
    drawRect(color, Offset(left, top + side - width), horizSize)
    drawRect(color, Offset(left, top), vertSize)
    drawRect(color, Offset(left + side - width, top), vertSize)
}
