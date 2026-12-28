package de.robinrehbein.punkt.wear

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import de.robinrehbein.punkt.game.BevelPaint
import de.robinrehbein.punkt.game.BlockPattern
import de.robinrehbein.punkt.game.DayCycle
import de.robinrehbein.punkt.game.DeathCause
import de.robinrehbein.punkt.game.FogPaint
import de.robinrehbein.punkt.game.FogSpeck
import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SkinPaint
import de.robinrehbein.punkt.game.SkinState
import de.robinrehbein.punkt.game.SoundBank
import de.robinrehbein.punkt.game.SoundSetId
import de.robinrehbein.punkt.game.TimingGame
import de.robinrehbein.punkt.game.TrackMark
import de.robinrehbein.punkt.game.TrackMarks
import de.robinrehbein.punkt.game.TrailId
import de.robinrehbein.punkt.game.TrailRects
import de.robinrehbein.punkt.game.TrapPaint
import de.robinrehbein.punkt.game.Twist
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// ===== Palette 1:1 aus ui/.../world/Palette.kt (bis v2.27
// GameOverlays.kt und TimingGameScreen.kt) übernommen, damit der Wear-Prototyp optisch zur
// Telefon-Version passt, ohne eine Abhängigkeit auf :app zu brauchen. =====

// Himmel, Kulisse und Nebel kommen aus ScenePaint (:core), je nach
// gewählter Welt. Die Bahn-Blöcke tragen das Material der Welt
// (ScenePaint.track), die Zone bleibt überall grün wie am Telefon:
// Worauf getippt wird, sieht überall gleich aus.

internal val WearOutlineColor = Color(0xFF543847)
internal val WearGrassLight = Color(0xFF9DE85A)
internal val WearGrassDark = Color(0xFF74BF2E)

/**
 * Gold-Akzent (DotBody am Phone) für Overlay-Texte und der Glanzton der
 * Medaillen-Münze. Der Vogel selbst zeichnet nicht mehr mit diesen
 * Konstanten, sondern mit dem gewählten Skin (WearDotSkin) — KLASSIK
 * trägt dieselben Werte.
 */
internal val WearDotBody = Color(0xFFFFD847)
internal val WearDotShine = Color(0xFFFFF3B8)

/** Raster-Auflösung für den Pixel-Vogel, wie GRID in ui/.../world/PixelShapes.kt. */
private const val WEAR_GRID = 13f

/**
 * Mario-Tod, Werte 1:1 aus TimingGameScreen.kt: Nach dem Todes-Freeze
 * hüpft der Vogel mit dieser Anfangsgeschwindigkeit nach oben und fällt
 * dann mit der Gravitation unten aus dem Bild — beides in Bildhöhen pro
 * Sekunde(²), skaliert also automatisch aufs kleine Display.
 */
private const val WEAR_DEATH_HOP_SPEED = 1.6f
private const val WEAR_DEATH_GRAVITY = 6f

/**
 * Während des Hüpfers dreht sich der Vogel um 180° auf den Rücken und
 * fällt kopfüber — die Drehung ist am Scheitelpunkt (~0,27s) fertig.
 */
private const val WEAR_DEATH_FLIP_SECONDS = 0.3f

/** Vogelradius im Verhältnis zur kleineren Displaykante. */
private const val WEAR_DOT_RADIUS_SHARE = 0.075f

/** Segmentzahl der Bahn — dieselbe wie am Phone (drawTrack). */
internal const val WEAR_TRACK_SEGMENTS = 60

internal val WEAR_TRACK_ANGLES = FloatArray(WEAR_TRACK_SEGMENTS) {
    it.toFloat() / WEAR_TRACK_SEGMENTS * (2f * PI.toFloat())
}
internal val WEAR_TRACK_COS = FloatArray(WEAR_TRACK_SEGMENTS) { cos(WEAR_TRACK_ANGLES[it]) }
internal val WEAR_TRACK_SIN = FloatArray(WEAR_TRACK_SEGMENTS) { sin(WEAR_TRACK_ANGLES[it]) }

private const val WEAR_BURST_RING_SPARKS = 20

private val WEAR_BURST_RING_COS = FloatArray(2 * WEAR_BURST_RING_SPARKS) { idx ->
    val ring = idx / WEAR_BURST_RING_SPARKS
    val k = idx % WEAR_BURST_RING_SPARKS
    cos((k.toFloat() / WEAR_BURST_RING_SPARKS + ring * 0.025f) * (2f * PI.toFloat()))
}

private val WEAR_BURST_RING_SIN = FloatArray(2 * WEAR_BURST_RING_SPARKS) { idx ->
    val ring = idx / WEAR_BURST_RING_SPARKS
    val k = idx % WEAR_BURST_RING_SPARKS
    sin((k.toFloat() / WEAR_BURST_RING_SPARKS + ring * 0.025f) * (2f * PI.toFloat()))
}

/**
 * Blockbreiten als Vielfaches des Segment-Abstands. Die Werte stammen aus
 * der Phone-Bahn: Dort liegen bei 60 Segmenten rund 41 Pixel zwischen den
 * Mittelpunkten, die neutralen Blöcke sind 30 Pixel breit (0,74) und die
 * Zonen-Blöcke 50 (1,23). Genau daraus entsteht der gewollte Unterschied —
 * die Kette behält ihre Lücken, die Zone überlappt sich zu einem
 * durchgehenden Band.
 *
 * Warum am Abstand statt an einer festen Zellgröße (so war es vorher):
 * `floor(d / 220)` ergibt auf einem 480er Uhren-Display die Zellgröße 2,
 * damit waren die Blöcke nur 6 bzw. 14 Pixel breit — bei 29 Pixeln
 * Abstand. Die Kette zerfiel in Staubkörner und die Zone blieb eine Reihe
 * einzelner Quadrate statt eines Bandes. Am Abstand gerechnet stimmen die
 * Proportionen auf jeder Displaygröße von selbst.
 */
private const val WEAR_SEG_NEUTRAL = 0.74f
private const val WEAR_SEG_ZONE = 1.23f

/** Farbkern eines Sandblocks im Verhältnis zum Block — am Phone 1.8/3. */
private const val WEAR_CORE_NEUTRAL = 0.6f

/**
 * Zeichnet die komplette Spielwelt für das runde Wear-Display: Himmel je
 * nach Score-Stufe, die Kulisse der Welt am Rand (siehe WearScenery.kt),
 * die Bahn als Perlenkette, den Nebel der Welt und den Vogel — dazu die
 * Effekte aus [fx]: Wackeln und Blitz beim Tod, Goldring bei jeder
 * Freischaltung, Funken bei BOOM!.
 *
 * [hour] und [month] kommen von der Geräte-Uhr (Controller): TAGESZEIT
 * und JAHRESZEIT ziehen daraus ihr Kleid. [scene] ist die gewählte Welt —
 * auf der Uhr gewählt oder über den Abgleich vom Telefon.
 * [dotWobble] schiebt den Vogel seitlich, in Vogel-Pixeln: das Wackeln
 * nach einem Tap daneben in READY (siehe WearNotYet.wobble).
 */
internal fun DrawScope.drawWearWorld(
    game: TimingGame,
    skin: WearDotSkin,
    hour: Int,
    month: Int,
    scene: SceneId = SceneId.WIESE,
    dotWobble: Float = 0f,
    fx: WearFx? = null,
    notYetBeckonZone: Boolean = false,
    trail: TrailId = TrailId.KEINE
) {
    val d = size.minDimension
    if (!wearHasDrawableBounds(size.width, size.height)) return
    val cx = size.width / 2f
    val cy = size.height / 2f
    val kulisse = ScenePaint.of(scene)

    // Wackeln beim Tod, wie am Telefon — auf die Bildgröße umgerechnet.
    val shake = fx?.shakeTime ?: 0f
    val strength = shake * WearFx.SHAKE_SHARE * d / 0.45f
    val sx = if (shake > 0f) sin(shake * 91f) * strength else 0f
    val sy = if (shake > 0f) sin(shake * 77f) * strength else 0f

    translate(sx, sy) {
        val skyPhase = fx?.skyPhase?.takeIf { it >= 0f } ?: SkinPaint.skyStage(game.score).toFloat()
        val sky = Color(DayCycle.sky(scene, skyPhase))
        drawRect(color = sky, topLeft = Offset(-20f, -20f), size = Size(size.width + 40f, size.height + 40f))

        // Radius proportional zu minDimension statt zur Bildhöhe wie am Phone —
        // auf der Uhr sind Breite und Höhe (fast) identisch, aber minDimension
        // ist robust gegenüber eckigen/ovalen Displays.
        val radius = d * WEAR_TRACK_RADIUS_SHARE
        val dotRadius = d * WEAR_DOT_RADIUS_SHARE
        val cell = wearCell(d)
        val trackOuter = radius + round(2f * PI.toFloat() * radius / WEAR_TRACK_SEGMENTS * WEAR_SEG_ZONE) / 2f
        drawWearScenery(
            sceneId = scene,
            scene = kulisse,
            time = game.elapsed,
            cx = cx,
            cy = cy,
            trackOuter = trackOuter,
            cell = cell,
            skyPhase = skyPhase,
            clipPathBuffer = fx?.obtainSceneryClipPath()
        )
        drawWearTrack(
            game,
            cx,
            cy,
            radius,
            scene,
            zoneScale = WearFx.zoneSpawnScale(fx?.zoneSpawnAge ?: -1f),
            beckonZone = notYetBeckonZone,
            fx = fx
        )
        // Die Spur liegt unter Nebel und Vogel, wie am Telefon.
        if (fx != null) drawWearTrail(game, fx, trail, cx, cy, radius, dotRadius)
        // Die Nebelbank liegt über der Bahn und unter dem Vogel. Verdeckt wird
        // der Vogel nicht vom Band, sondern von der Engine (isDotVisible) —
        // das Band zeigt nur, wo das passiert. Farben und Partikel sind die
        // des Nebels der Welt (ScenePaint.of(scene).fog).
        drawFogBand(game, cx, cy, radius, dotRadius, scene, kulisse.fog, fx)
        // In OVER ist der Vogel bereits unten aus dem Bild gefallen
        // (Mario-Hüpfer in der DYING-Phase) — die Bahn bleibt leer, bis der
        // nächste Lauf startet. Am Phone regelt das fx.deathTime genauso.
        if (game.phase != GamePhase.OVER && game.isDotVisible) {
            drawWearStreakShimmer(game, cx, cy, radius, cell)
            drawWearDot(game, cx, cy, radius, d, skin, hour, month, dotWobble, fx, skinTrail = trail == TrailId.KEINE)
        }
        if (fx != null) {
            drawWearHitBursts(fx, cx, cy, radius, cell)
            if (fx.celebrateTime > 0f) drawWearBurst(fx.celebrateTime, cx, cy, radius, cell)
            drawWearTrapBoom(game, fx.deathTime, cx, cy, radius, cell)
        }
    }

    // Weißer Blitz beim Aufprall, über allem und ohne Wackeln.
    val flash = fx?.flashAlpha ?: 0f
    if (flash > 0f) drawRect(color = Color.White.copy(alpha = flash.coerceAtMost(1f)))
}

/**
 * Freischalt-Feier wie drawUnlockBurst am Telefon: zwei Ringe goldener
 * Pixel steigen von der Bahn nach außen und verblassen, am Anfang liegt
 * ein kurzer Goldschimmer über dem Bild.
 */
private fun DrawScope.drawWearBurst(timeLeft: Float, cx: Float, cy: Float, radius: Float, cell: Float) {
    val progress = 1f - (timeLeft / WearFx.CELEBRATE_SECONDS).coerceIn(0f, 1f)
    val fade = 1f - progress
    val glow = (fade - 0.66f).coerceAtLeast(0f) * 0.9f
    if (glow > 0f) drawRect(color = WearDotBody.copy(alpha = glow))
    for (ring in 0 until 2) {
        val ringProgress = (progress - ring * 0.15f).coerceIn(0f, 1f)
        if (ringProgress <= 0f) continue
        // Auf der Uhr steigen die Ringe nach INNEN: Außen schneidet das
        // runde Display sie nach wenigen Pixeln ab.
        val burstRadius = radius * (1.05f - ringProgress * 0.6f)
        val block = cell * (2.5f - ring) * fade
        if (block <= 0f) continue
        val halfBlock = block / 2f
        val rectSize = Size(block, block)
        val color = (if (ring == 0) WearDotBody else WearDotShine).copy(alpha = fade)
        val baseIdx = ring * WEAR_BURST_RING_SPARKS
        for (k in 0 until WEAR_BURST_RING_SPARKS) {
            val idx = baseIdx + k
            drawRect(
                color = color,
                topLeft = Offset(
                    cx + WEAR_BURST_RING_COS[idx] * burstRadius - halfBlock,
                    cy + WEAR_BURST_RING_SIN[idx] * burstRadius - halfBlock
                ),
                size = rectSize
            )
        }
    }
}

/**
 * Die Explosion beim Tippen in die Bomben, wie drawTrapBoom am Telefon:
 * zwanzig Funken, erst gelb/orange, dann rot/grau, dazu ein schrumpfender
 * heller Kern. Nur bei Todesursache TRAP, [time] = Sekunden seit dem Tod;
 * die Funken beginnen [WearFx.BOOM_DELAY] danach, zugleich mit dem Platzen.
 */
private fun DrawScope.drawWearTrapBoom(
    game: TimingGame,
    time: Float,
    cx: Float,
    cy: Float,
    radius: Float,
    cell: Float
) {
    if (game.lastDeathCause != DeathCause.TRAP) return
    val t = time - WearFx.BOOM_DELAY
    if (time < 0f || t < 0f || t >= WearFx.BOOM_SECONDS) return
    val x = cx + cos(game.angle) * radius
    val y = cy + sin(game.angle) * radius
    val q = (t / WearFx.BOOM_SECONDS).coerceIn(0f, 1f)
    val sparks = WEAR_TRAP_BOOM_SPARKS
    val s = max(1f, (cell * (4.5f - q * 2.5f)).roundToInt().toFloat())
    val halfS = s / 2f
    val sparkSize = Size(s, s)
    val distEven = cell * (3f + q * 15f)
    val distOdd = cell * (3f + q * 11f)
    val cOdd = if (q < 0.5f) WearDotBody else Color(TrapPaint.RED)
    val cEven = if (q < 0.5f) WearBoomOrange else WearBoomSmoke
    for (i in 0 until sparks) {
        val odd = i % 2 == 1
        val dist = if (odd) distOdd else distEven
        drawRect(
            color = if (odd) cOdd else cEven,
            topLeft = Offset(
                (x + WEAR_TRAP_BOOM_COS[i] * dist - halfS).roundToInt().toFloat(),
                (y + WEAR_TRAP_BOOM_SIN[i] * dist - halfS).roundToInt().toFloat()
            ),
            size = sparkSize
        )
    }
    val core = (cell * 6f * (1f - q)).roundToInt().toFloat()
    if (core >= 1f) {
        drawRect(WearDotShine, Offset((x - core / 2f).roundToInt().toFloat(), (y - core / 2f).roundToInt().toFloat()), Size(core, core))
    }
}

internal const val WEAR_TRAP_BOOM_SPARKS = 20

internal val WEAR_TRAP_BOOM_COS = FloatArray(WEAR_TRAP_BOOM_SPARKS) { i ->
    cos(i.toFloat() / WEAR_TRAP_BOOM_SPARKS * (2f * PI.toFloat()) + (if (i % 2 == 1) 0.2f else 0f))
}

internal val WEAR_TRAP_BOOM_SIN = FloatArray(WEAR_TRAP_BOOM_SPARKS) { i ->
    sin(i.toFloat() / WEAR_TRAP_BOOM_SPARKS * (2f * PI.toFloat()) + (if (i % 2 == 1) 0.2f else 0f))
}

/** Funkenfarben der Bomben wie am Telefon (DotShade, Rauchgrau). */
private val WearBoomOrange = Color(0xFFF5A623)
private val WearHitGreen = Color(0xFFD8FFB0)
private val WearHitGold = Color(0xFFFFF6B0)
private val WearHitBlind = Color(0xFFE8F2FF)

/** Kurzer Groessen-Impuls des Vogels nach einem Treffer wie am Telefon (HitFx.kt). */
internal fun wearDotHitScale(game: TimingGame): Float {
    if (game.phase != GamePhase.RUNNING || game.hits <= 0) return 1f
    val t = game.timeSinceHit
    if (!t.isFinite() || t < 0f || t >= WearFx.DOT_HIT_PULSE_SECONDS) return 1f
    val q = (t / WearFx.DOT_HIT_PULSE_SECONDS).coerceIn(0f, 1f)
    val decay = (1f - q) * (1f - q)
    val peak = if (game.lastHitPerfect) 0.18f else 0.10f
    return 1f + peak * decay
}

/** Goldener Serien-Schimmer hinter dem Vogel ab 2x PERFEKT in Folge (wie am Telefon). */
private fun DrawScope.drawWearStreakShimmer(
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
    val halfS = s / 2f
    val sparkSize = Size(s, s)
    for (k in 0 until count) {
        val lag = (k + 1) * 0.085f + 0.03f * sin(t * 9f + k * 2.1f)
        val a = game.angle - game.direction * lag
        val radial = sin(t * 11f + k * 1.7f) * cell * (1.1f + k * 0.3f)
        val px = (cx + cos(a) * (radius + radial) - halfS).roundToInt().toFloat()
        val py = (cy + sin(a) * (radius + radial) - halfS).roundToInt().toFloat()
        val twinkle = 0.55f + 0.45f * sin(t * 14f + k * 2.4f)
        val alpha = (twinkle * (1f - k * 0.16f)).coerceIn(0.25f, 1f)
        val color = when (k % 3) {
            0 -> Color.White
            1 -> WearDotShine
            else -> WearDotBody
        }
        drawRect(color = color.copy(alpha = alpha), topLeft = Offset(px, py), size = sparkSize)
    }
}

private const val WEAR_HIT_NORMAL_SPARKS = 6
private const val WEAR_HIT_BLIND_SPARKS = 8
private const val WEAR_HIT_TWO_PI = 2f * PI.toFloat()

internal val WEAR_HIT_NORMAL_COS = FloatArray(WEAR_HIT_NORMAL_SPARKS) { k ->
    cos(k.toFloat() / WEAR_HIT_NORMAL_SPARKS * WEAR_HIT_TWO_PI)
}
internal val WEAR_HIT_NORMAL_SIN = FloatArray(WEAR_HIT_NORMAL_SPARKS) { k ->
    sin(k.toFloat() / WEAR_HIT_NORMAL_SPARKS * WEAR_HIT_TWO_PI)
}
internal val WEAR_HIT_BLIND_COS = FloatArray(WEAR_HIT_BLIND_SPARKS) { k ->
    cos(k.toFloat() / WEAR_HIT_BLIND_SPARKS * WEAR_HIT_TWO_PI)
}
internal val WEAR_HIT_BLIND_SIN = FloatArray(WEAR_HIT_BLIND_SPARKS) { k ->
    sin(k.toFloat() / WEAR_HIT_BLIND_SPARKS * WEAR_HIT_TWO_PI)
}
internal val WEAR_HIT_PERFECT_COS: Array<FloatArray> = Array(5) { extra ->
    val count = 8 + extra
    FloatArray(count) { k -> cos(k.toFloat() / count * WEAR_HIT_TWO_PI) }
}
internal val WEAR_HIT_PERFECT_SIN: Array<FloatArray> = Array(5) { extra ->
    val count = 8 + extra
    FloatArray(count) { k -> sin(k.toFloat() / count * WEAR_HIT_TWO_PI) }
}

/** Kurze Pixel-Funken an der Trefferstelle auf der Uhr (wie drawHitBursts am Telefon). */
private fun DrawScope.drawWearHitBursts(
    fx: WearFx,
    cx: Float,
    cy: Float,
    radius: Float,
    cell: Float
) {
    if (fx.hitBursts.isEmpty()) return
    val stroke = fx.strokeFor(max(1f, cell))
    for (i in fx.hitBursts.indices) {
        val burst = fx.hitBursts[i]
        val q = (burst.age / burst.duration()).coerceIn(0f, 1f)
        if (q >= 1f) continue
        val ease = 1f - (1f - q) * (1f - q)
        val cosB = cos(burst.angle)
        val sinB = sin(burst.angle)
        val hx = cx + cosB * radius
        val hy = cy + sinB * radius
        val alpha = (1f - q).coerceIn(0f, 1f)
        val sparkCos: FloatArray
        val sparkSin: FloatArray
        when (burst.kind) {
            WearHitKind.NORMAL -> {
                sparkCos = WEAR_HIT_NORMAL_COS
                sparkSin = WEAR_HIT_NORMAL_SIN
            }
            WearHitKind.PERFECT -> {
                val extra = burst.streak.coerceIn(0, 4)
                sparkCos = WEAR_HIT_PERFECT_COS[extra]
                sparkSin = WEAR_HIT_PERFECT_SIN[extra]
            }
            WearHitKind.BLIND -> {
                sparkCos = WEAR_HIT_BLIND_COS
                sparkSin = WEAR_HIT_BLIND_SIN
            }
        }
        val count = sparkCos.size
        val ringShare = (q / 0.7f).coerceIn(0f, 1f)
        if (ringShare < 1f) {
            val side = (cell * (4f + ringShare * (if (burst.kind == WearHitKind.PERFECT) 7.5f else 5f))).roundToInt().toFloat()
            val ringColor = when (burst.kind) {
                WearHitKind.NORMAL -> WearHitGreen
                WearHitKind.PERFECT -> WearHitGold
                WearHitKind.BLIND -> WearHitBlind
            }
            drawRect(
                color = ringColor.copy(alpha = (1f - ringShare) * 0.9f),
                topLeft = Offset((hx - side / 2f).roundToInt().toFloat(), (hy - side / 2f).roundToInt().toFloat()),
                size = Size(side, side),
                style = stroke
            )
        }
        val reach = if (burst.kind == WearHitKind.PERFECT) 10f else 7.5f
        val dist = cell * (2f + ease * reach)
        val s = max(1f, (cell * (1.8f - q * 0.9f)).roundToInt().toFloat())
        val halfS = s / 2f
        val sparkSize = Size(s, s)
        val c0: Color
        val c1: Color
        val c2: Color
        when (burst.kind) {
            WearHitKind.NORMAL -> {
                c0 = WearHitGreen.copy(alpha = alpha)
                c1 = WearGrassLight.copy(alpha = alpha)
                c2 = c0
            }
            WearHitKind.PERFECT -> {
                c0 = Color.White.copy(alpha = alpha)
                c1 = WearDotShine.copy(alpha = alpha)
                c2 = WearDotBody.copy(alpha = alpha)
            }
            WearHitKind.BLIND -> {
                c0 = Color.White.copy(alpha = alpha)
                c1 = WearHitBlind.copy(alpha = alpha)
                c2 = c0
            }
        }
        for (k in 0 until count) {
            val ck = sparkCos[k]
            val sk = sparkSin[k]
            val px = (hx + (cosB * ck - sinB * sk) * dist - halfS).roundToInt().toFloat()
            val py = (hy + (sinB * ck + cosB * sk) * dist - halfS).roundToInt().toFloat()
            val color = if (burst.kind == WearHitKind.PERFECT) {
                when (k % 3) {
                    0 -> c0
                    1 -> c1
                    else -> c2
                }
            } else {
                if (k % 2 == 0) c0 else c1
            }
            drawRect(color = color, topLeft = Offset(px, py), size = sparkSize)
        }
    }
}
private val WearBoomSmoke = Color(0xFF8A8A8A)

private val WearMarkOnwardFace = Color(TrackMarks.face(TrackMark.ONWARD))
private val WearMarkOnwardLight = Color(BevelPaint.light(TrackMarks.face(TrackMark.ONWARD)))
private val WearMarkOnwardDark = Color(BevelPaint.dark(TrackMarks.face(TrackMark.ONWARD)))
private val WearMarkFastFace = Color(TrackMarks.face(TrackMark.FAST))
private val WearMarkFastLight = Color(BevelPaint.light(TrackMarks.face(TrackMark.FAST)))
private val WearMarkFastDark = Color(BevelPaint.dark(TrackMarks.face(TrackMark.FAST)))
private val WearMarkSlowFace = Color(TrackMarks.face(TrackMark.SLOW))
private val WearMarkSlowLight = Color(BevelPaint.light(TrackMarks.face(TrackMark.SLOW)))
private val WearMarkSlowDark = Color(BevelPaint.dark(TrackMarks.face(TrackMark.SLOW)))

/**
 * Die Kreisbahn als Kette blockiger Zellen — dieselbe Zeichnung wie
 * drawTrack am Phone, nur dass die Blockgrößen hier aus dem
 * Segment-Abstand folgen (siehe WEAR_SEG_*), damit die Proportionen auf
 * dem kleinen Display erhalten bleiben.
 *
 * Die Falle (Twist FAKE) ist wie am Telefon eine Kette aus Minen aus
 * [TrapPaint], mit demselben roten Lauflicht (siehe [wearTrapMines]).
 * Wo eine Mine liegt, bleibt die Bahn frei.
 *
 * Die Sandblöcke tragen die Farben der Welt [scene] aus
 * [ScenePaint.track] (Fläche, helle und dunkle Kante), aber anders als
 * am Telefon ohne Muster und ohne Zonen-Motive: Auf rund acht
 * Bildpunkten Blockfläche bliebe von Fuge oder Niete nur ein
 * verirrter Pixel, der wie Schmutz aussähe (docs/bevel-look.md,
 * Abschnitt 0 Punkt 12). Die Zone bleibt, wie sie ist.
 */
private fun DrawScope.drawWearTrack(
    game: TimingGame,
    cx: Float,
    cy: Float,
    radius: Float,
    scene: SceneId,
    zoneScale: Float = 1f,
    beckonZone: Boolean = false,
    fx: WearFx? = null
) {
    val segments = WEAR_TRACK_SEGMENTS
    // Abstand zwischen zwei Segment-Mittelpunkten. Auf ganze Pixel
    // gerundet, damit die Blöcke ihre harten Kanten behalten.
    val spacing = wearTrackSpacing(radius)
    val zoneOuter = round(spacing * WEAR_SEG_ZONE).coerceAtLeast(4f)
    val neutralOuter = wearNeutralOuter(radius)
    val neutralInner = wearNeutralInner(radius)
    val track = ScenePaint.track(scene)
    val trackBlock = Color(track.block)
    val trackLight = Color(track.light)
    val trackDark = Color(track.dark)
    val trackEdge = wearTrackEdge(neutralInner)

    val zoneHalf = game.effectiveZoneHalf()
    // Kern und Fallenbreite kommen aus der Engine — siehe perfectHalf()
    // und fakeZoneHalf(). Die Minen verteilen sich über fakeZoneHalf().
    val coreHalf = game.perfectHalf()
    val fakeHalf = game.fakeZoneHalf()
    val hasFake = game.hasFakeZone
    val mineCount: Int
    val minePx: Int
    val mineHalf: Float
    val mineX: FloatArray
    val mineY: FloatArray
    val mineRed: BooleanArray
    if (!hasFake) {
        mineCount = 0
        minePx = 0
        mineHalf = 0f
        mineX = EMPTY_WEAR_FLOATS
        mineY = EMPTY_WEAR_FLOATS
        mineRed = EMPTY_WEAR_BOOLEANS
    } else if (fx != null) {
        mineCount = fillWearTrapMines(game, segments, zoneHalf, cx, cy, radius, fx)
        minePx = if (mineCount > 0) wearMinePixel(wearMineDistance(game, segments, radius), zoneOuter) else 0
        mineHalf = if (mineCount > 0) wearMineHalfExtent(minePx) else 0f
        mineX = fx.mineXBuffer()
        mineY = fx.mineYBuffer()
        mineRed = fx.mineRedBuffer()
    } else {
        val mines = wearTrapMines(game, segments, zoneHalf)
        mineCount = mines.size
        minePx = if (mineCount > 0) wearMinePixel(wearMineDistance(game, segments, radius), zoneOuter) else 0
        mineHalf = if (mineCount > 0) wearMineHalfExtent(minePx) else 0f
        if (mineCount == 0) {
            mineX = EMPTY_WEAR_FLOATS
            mineY = EMPTY_WEAR_FLOATS
            mineRed = EMPTY_WEAR_BOOLEANS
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

    val neutralSize = Size(neutralOuter, neutralOuter)
    val neutralInnerSize = Size(neutralInner, neutralInner)
    val hasTrackMarks = (game.phase == GamePhase.RUNNING || game.phase == GamePhase.DYING) &&
        (game.hasTempo || game.isMirrorZone)
    if (track.pattern == BlockPattern.ROEHRE) {
        // Durchgehende genietete Metallröhre (FABRIK): 60 Segmente in 64-Bit-Bitmasken.
        var neutralMask = 0L
        var zoneMask = 0L
        var mineMask = 0L
        for (k in 0 until segments) {
            val a = WEAR_TRACK_ANGLES[k]
            val bit = 1L shl k
            if (abs(TimingGame.wrapToPi(a - game.zoneCenter)) <= zoneHalf) {
                zoneMask = zoneMask or bit
                continue
            }
            if (hasFake && abs(TimingGame.wrapToPi(a - game.fakeZoneCenter)) <= fakeHalf) {
                mineMask = mineMask or bit
                continue
            }
            val px = cx + WEAR_TRACK_COS[k] * radius
            val py = cy + WEAR_TRACK_SIN[k] * radius
            if (mineCount > 0 && wearBlockHitsMine(px, py, neutralOuter / 2f, mineX, mineY, mineCount, mineHalf)) {
                mineMask = mineMask or bit
                continue
            }
            neutralMask = neutralMask or bit
        }
        val pipeEdge = trackEdge.coerceAtLeast(1f)
        val pipeOuter = neutralOuter
        val pipeHalf = pipeOuter / 2f
        val pipeOuterSize = Size(pipeOuter, pipeOuter)
        val pipeDarkSide = neutralInner.coerceAtLeast(pipeEdge)
        val pipeDarkSize = Size(pipeDarkSide, pipeDarkSide)
        val pipeMidSide = (neutralInner - pipeEdge).coerceAtLeast(pipeEdge)
        val pipeMidSize = Size(pipeMidSide, pipeMidSide)
        val pipeHiSide = (neutralInner - 2f * pipeEdge).coerceAtLeast(pipeEdge)
        val pipeHiSize = Size(pipeHiSide, pipeHiSide)
        val halfInner = neutralInner / 2f
        val rivetColor = Color(track.accent)
        val rivetSize = Size(pipeEdge, pipeEdge)

        fun drawWearPipePass(color: Color, layerSize: Size, inset: Float) {
            for (k in 0 until segments) {
                if ((neutralMask and (1L shl k)) == 0L) continue
                val px = cx + WEAR_TRACK_COS[k] * radius
                val py = cy + WEAR_TRACK_SIN[k] * radius
                drawRect(color, Offset(px - pipeHalf + inset, py - pipeHalf + inset), layerSize)

                val next = (k + 1) % segments
                val nextBit = 1L shl next
                if ((neutralMask and nextBit) != 0L) {
                    val nx = cx + WEAR_TRACK_COS[next] * radius
                    val ny = cy + WEAR_TRACK_SIN[next] * radius
                    for (step in 1..3) {
                        val t = step / 4f
                        drawRect(color, Offset(px + (nx - px) * t - pipeHalf + inset, py + (ny - py) * t - pipeHalf + inset), layerSize)
                    }
                } else if ((zoneMask and nextBit) != 0L && (mineMask and nextBit) == 0L) {
                    val nx = cx + WEAR_TRACK_COS[next] * radius
                    val ny = cy + WEAR_TRACK_SIN[next] * radius
                    drawRect(color, Offset((px + nx) * 0.5f - pipeHalf + inset, (py + ny) * 0.5f - pipeHalf + inset), layerSize)
                }

                val prev = (k + segments - 1) % segments
                val prevBit = 1L shl prev
                if ((zoneMask and prevBit) != 0L && (mineMask and prevBit) == 0L) {
                    val qx = cx + WEAR_TRACK_COS[prev] * radius
                    val qy = cy + WEAR_TRACK_SIN[prev] * radius
                    drawRect(color, Offset((px + qx) * 0.5f - pipeHalf + inset, (py + qy) * 0.5f - pipeHalf + inset), layerSize)
                }
            }
        }

        // 4-Lagen-Zylinderschattierung über die komplette zusammenhängende Röhre:
        drawWearPipePass(WearOutlineColor, pipeOuterSize, 0f)
        drawWearPipePass(trackDark, pipeDarkSize, pipeEdge)
        drawWearPipePass(trackBlock, pipeMidSize, pipeEdge)
        drawWearPipePass(trackLight, pipeHiSize, pipeEdge)

        // Feine senkrechte verschraubte Rohrflansche (alle 5 neutralen Segmente + Zonen-Endkappen).
        val rSpan = pipeHalf + pipeEdge * 0.6f
        val fFace = (pipeEdge * 1.6f).coerceAtLeast(1.5f)
        val fFaceHalf = fFace / 2f
        val fOut = fFace + 2f * pipeEdge * 0.7f
        val fOutHalf = fOut / 2f
        val fOutSize = Size(fOut, fOut)
        val fFaceSize = Size(fFace, fFace)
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
            if (!(k % 5 == 0 && bothNeutral) && !bordersZone) continue
            val rx = WEAR_TRACK_COS[k]
            val ry = WEAR_TRACK_SIN[k]
            val fcx = cx + rx * radius
            val fcy = cy + ry * radius
            for (s in -1..1) {
                val offR = s * rSpan
                drawRect(WearOutlineColor, Offset(fcx + rx * offR - fOutHalf, fcy + ry * offR - fOutHalf), fOutSize)
            }
            for (s in -1..1) {
                val offR = s * rSpan
                drawRect(if (s <= 0) trackLight else trackBlock, Offset(fcx + rx * offR - fFaceHalf, fcy + ry * offR - fFaceHalf), fFaceSize)
            }
            drawRect(rivetColor, Offset(fcx - rx * rivetSpan - pipeEdge * 0.5f, fcy - ry * rivetSpan - pipeEdge * 0.5f), rivetSize)
            drawRect(trackLight, Offset(fcx + rx * rivetSpan - pipeEdge * 0.5f, fcy + ry * rivetSpan - pipeEdge * 0.5f), rivetSize)
        }
        // TrackMark-Farben bleiben auf der Röhre erhalten.
        if (hasTrackMarks) {
            for (k in 0 until segments) {
                if ((neutralMask and (1L shl k)) == 0L) continue
                val a = WEAR_TRACK_ANGLES[k]
                val mark = TrackMarks.at(game, a, segments) ?: continue
                val px = cx + WEAR_TRACK_COS[k] * radius
                val py = cy + WEAR_TRACK_SIN[k] * radius
                val innerTopLeft = Offset(px - halfInner, py - halfInner)
                when (mark) {
                    TrackMark.ONWARD -> wearBevelRect(WearMarkOnwardFace, innerTopLeft, neutralInnerSize, trackEdge, WearMarkOnwardLight, WearMarkOnwardDark)
                    TrackMark.FAST -> wearBevelRect(WearMarkFastFace, innerTopLeft, neutralInnerSize, trackEdge, WearMarkFastLight, WearMarkFastDark)
                    TrackMark.SLOW -> wearBevelRect(WearMarkSlowFace, innerTopLeft, neutralInnerSize, trackEdge, WearMarkSlowLight, WearMarkSlowDark)
                }
            }
        }
    } else {
    for (k in 0 until segments) {
        val a = WEAR_TRACK_ANGLES[k]
        val px = cx + WEAR_TRACK_COS[k] * radius
        val py = cy + WEAR_TRACK_SIN[k] * radius

        // Die Zonenblöcke kommen nach der Schleife (wearZoneSlots) und
        // liegen damit über dem Sand daneben — wie am Telefon.
        val inZone = abs(TimingGame.wrapToPi(a - game.zoneCenter)) <= zoneHalf
        if (inZone) continue

        val inFake = hasFake &&
            abs(TimingGame.wrapToPi(a - game.fakeZoneCenter)) <= fakeHalf
        // Auf der Falle liegen die Minen statt der Blöcke. Liegt sie auf
        // der Zone, gewinnt die Zone: Grün bleibt Grün.
        if (inFake) continue

        // Die Minen liegen nicht auf dem Segment-Raster: Ein Sandblock,
        // den eine Mine berühren würde, bleibt ebenfalls frei.
        if (mineCount > 0 && wearBlockHitsMine(px, py, neutralOuter / 2f, mineX, mineY, mineCount, mineHalf)) continue

        drawRect(
            color = WearOutlineColor,
            topLeft = Offset(px - neutralOuter / 2f, py - neutralOuter / 2f),
            size = neutralSize
        )
        val innerTopLeft = Offset(px - neutralInner / 2f, py - neutralInner / 2f)
        // SPIEGEL und TEMPO (ab v2.36): Auf der Uhr trägt der Block nur
        // die Farbe der Markierung — für Pfeil oder Pause-Striche ist
        // die Fläche mit rund acht Pixeln zu klein. Welche Farbe, sagt
        // TrackMarks in :core, wie am Telefon.
        val mark = if (hasTrackMarks) TrackMarks.at(game, a, segments) else null
        when (mark) {
            TrackMark.ONWARD -> wearBevelRect(
                WearMarkOnwardFace, innerTopLeft, neutralInnerSize, trackEdge,
                WearMarkOnwardLight, WearMarkOnwardDark
            )
            TrackMark.FAST -> wearBevelRect(
                WearMarkFastFace, innerTopLeft, neutralInnerSize, trackEdge,
                WearMarkFastLight, WearMarkFastDark
            )
            TrackMark.SLOW -> wearBevelRect(
                WearMarkSlowFace, innerTopLeft, neutralInnerSize, trackEdge,
                WearMarkSlowLight, WearMarkSlowDark
            )
            null -> wearBevelRect(trackBlock, innerTopLeft, neutralInnerSize, trackEdge, trackLight, trackDark)
        }
    }
    }

    // Die Zone wie am Telefon: im Raster der Bahn, zur Mitte hin größer,
    // goldener Saum um den Kern, Kante und das Motiv der Welt (WearZone.kt).
    if (fx != null) {
        val zoneCount = fillWearZoneSlots(game, cx, cy, radius, coreHalf, spacing, zoneOuter, zoneScale, fx)
        drawWearZone(fx, zoneCount, wearZoneUnit(spacing).toFloat(), track.motif, beckonZone)
    } else {
        drawWearZone(wearZoneSlots(game, cx, cy, radius, coreHalf, spacing, zoneOuter, zoneScale), track.motif, beckonZone)
    }

    // Erst alle Ränder, dann alle Kugeln: Benachbarte Minen teilen sich
    // ihren Rand, die Kugeln berühren sich nie (wearMinePixel).
    if (mineCount > 0) {
        for (i in 0 until mineCount) {
            drawWearMine(mineX[i], mineY[i], minePx, rimOnly = true)
        }
        // Das Lauflicht läuft nur, solange der Lauf läuft — im Todes-Freeze
        // bleibt es stehen, weil die Zonenuhr steht.
        for (i in 0 until mineCount) {
            drawWearMine(mineX[i], mineY[i], minePx, rimOnly = false, red = mineRed[i])
        }
    }
}

/**
 * Kantenbreite der Bahn-Blöcke bei einer Blockfläche von [inner]
 * Bildpunkten: ein Viertel davon, auf ganze Pixel gerundet. Am Telefon
 * ist die Fläche vier Rasterstufen breit und die Kante eine Stufe
 * (TrackBlock.unit) — dasselbe Verhältnis hält die Uhr. Die Kontur
 * drumherum taugt hier nicht als Maß: Bei 13 zu 8 Pixeln wäre sie
 * 2,5 Pixel und die Kante gerundet so breit, dass die Fläche flach
 * bliebe.
 */
internal fun wearTrackEdge(inner: Float): Float = wearBevelEdge(inner / 4f)

/** Radius der Bahn im Verhältnis zur kürzeren Displayseite. */
internal const val WEAR_TRACK_RADIUS_SHARE = 0.38f

/** Abstand zweier Segment-Mittelpunkte auf der Bahn mit [radius]. */
internal fun wearTrackSpacing(radius: Float): Float = 2f * Math.PI.toFloat() * radius / WEAR_TRACK_SEGMENTS

/**
 * Farbfläche eines Sandblocks außerhalb der Zone, auf ganze Pixel
 * gerundet. Eine Funktion statt einer Rechnung in [drawWearTrack], damit
 * der Test genau das prüft, was gezeichnet wird: Mit nachgerechneten
 * Literalen bliebe er grün, wenn sich eine Konstante ändert.
 */
internal fun wearNeutralInner(radius: Float): Float =
    round(wearNeutralOuter(radius) * WEAR_CORE_NEUTRAL).coerceAtLeast(1f)

/** Ganzer Sandblock außerhalb der Zone, samt Kontur (siehe [wearNeutralInner]). */
internal fun wearNeutralOuter(radius: Float): Float =
    round(wearTrackSpacing(radius) * WEAR_SEG_NEUTRAL).coerceAtLeast(2f)

// ===== Minen der Falle (Plan 3.4) =====

/**
 * Winkel der Minen der aktuellen Falle auf der Bahn.
 *
 * Die Zahl kommt aus [TrapPaint.count] mit der Grundbreite
 * [TimingGame.zoneHalfWidth] und dem Winkel eines Bahn-Blocks als Zelle;
 * sie rundet ab und bleibt unter PULS stehen. Die Minen liegen gleichmäßig
 * über die Breite von [TimingGame.fakeZoneHalf] verteilt (je eine in der
 * Mitte von n gleich breiten Feldern). Unter PULS atmet nur die Zone, die
 * Kette steht. Minen, die in der echten Zone ([zoneHalf]) lägen, entfallen.
 * Keine Zufallszahl.
 */
internal fun wearTrapMineAngles(game: TimingGame, segments: Int, zoneHalf: Float): List<Float> =
    wearTrapMines(game, segments, zoneHalf).map { it.angle }

/** Eine Mine der Falle: Winkel auf der Bahn und ob das Lauflicht gerade auf ihr steht. */
internal data class WearMine(val angle: Float, val red: Boolean)

/**
 * Die Minen samt rotem Lauflicht, wie am Telefon: Welche Minen rot sind,
 * sagt [TrapPaint.redMask] im Takt von [TrapPaint.LIGHT_STEP_SECONDS] an
 * der Zonenuhr ([TimingGame.zoneAge]), die Laufrichtung
 * [TrapPaint.direction] — beides ohne Zufallszahl. Lauflicht-Index 0 ist
 * bei Richtung +1 die erste Mine in Bahnrichtung, sonst die letzte.
 */
internal fun wearTrapMines(game: TimingGame, segments: Int, zoneHalf: Float): List<WearMine> {
    if (!game.hasFakeZone) return emptyList()
    val cell = 2f * PI.toFloat() / segments
    val count = TrapPaint.count(game.zoneHalfWidth, cell)
    val fakeHalf = game.fakeZoneHalf()
    val pitch = 2f * fakeHalf / count
    val mask = TrapPaint.redMask(count, floor(game.zoneAge / TrapPaint.LIGHT_STEP_SECONDS).toInt())
    val forward = TrapPaint.direction(game.fakeZoneCenter) > 0
    val mines = ArrayList<WearMine>(count)
    for (i in 0 until count) {
        val angle = TimingGame.wrapTwoPi(game.fakeZoneCenter - fakeHalf + (i + 0.5f) * pitch)
        if (abs(TimingGame.wrapToPi(angle - game.zoneCenter)) <= zoneHalf) continue
        val light = if (forward) i else count - 1 - i
        mines.add(WearMine(angle, mask[light]))
    }
    return mines
}

/**
 * Befüllt die wiederverwendbaren Minenpuffer in [fx] ohne Listen- oder
 * [WearMine]-Allokation pro Frame und liefert die Anzahl sichtbarer Minen.
 */
internal fun fillWearTrapMines(
    game: TimingGame,
    segments: Int,
    zoneHalf: Float,
    cx: Float,
    cy: Float,
    radius: Float,
    fx: WearFx
): Int {
    if (!game.hasFakeZone) return 0
    val cell = 2f * PI.toFloat() / segments
    val count = TrapPaint.count(game.zoneHalfWidth, cell)
    val fakeHalf = game.fakeZoneHalf()
    val pitch = 2f * fakeHalf / count
    val mask = TrapPaint.redMask(count, floor(game.zoneAge / TrapPaint.LIGHT_STEP_SECONDS).toInt())
    val forward = TrapPaint.direction(game.fakeZoneCenter) > 0
    fx.ensureMineBuffers(count)
    val mineX = fx.mineXBuffer()
    val mineY = fx.mineYBuffer()
    val mineRed = fx.mineRedBuffer()
    var outCount = 0
    for (i in 0 until count) {
        val angle = TimingGame.wrapTwoPi(game.fakeZoneCenter - fakeHalf + (i + 0.5f) * pitch)
        if (abs(TimingGame.wrapToPi(angle - game.zoneCenter)) <= zoneHalf) continue
        val light = if (forward) i else count - 1 - i
        mineX[outCount] = cx + cos(angle) * radius
        mineY[outCount] = cy + sin(angle) * radius
        mineRed[outCount] = mask[light]
        outCount++
    }
    return outCount
}

/**
 * Abstand zweier benachbarter Minen auf dem Bild (Sehne, in Bildpunkten).
 * Die Falle atmet unter PULS nicht ([TimingGame.fakeZoneHalf]), der
 * Abstand steht also die ganze Runde.
 */
internal fun wearMineDistance(game: TimingGame, segments: Int, radius: Float): Float {
    val count = TrapPaint.count(game.zoneHalfWidth, 2f * PI.toFloat() / segments)
    val pitch = 2f * game.fakeZoneHalf() / count
    return 2f * radius * sin(pitch / 2f)
}

/** Breite des hellen Rands in Bildpunkten bei Sprite-Pixeln der Kante [px]. */
internal fun wearMineRim(px: Int): Int = (px * 0.6f).roundToInt().coerceAtLeast(1)

/** Halbe Kantenlänge einer Mine samt Rand, von der Mitte gemessen. */
internal fun wearMineHalfExtent(px: Int): Float = TrapPaint.MINE_SIZE * px / 2f + wearMineRim(px)

/**
 * Berühren sich zwei Kugeln mit Sprite-Pixeln [px] im Abstand [distance]
 * nicht? Zwischen ihnen bleibt mindestens ein Bildpunkt; die hellen Ränder
 * dürfen sich teilen, sie liegen unter den Kugeln. Das Sprite ist ein
 * 5×5-Kern mit vier Zacken: schräg begrenzt der Kern (`√2 · 5 px`), längs
 * der Achsen die Zacken (`7 px`).
 */
internal fun wearMinesFit(px: Int, distance: Float): Boolean {
    val diagonal = sqrt(2f) * 5f * px
    val axis = (TrapPaint.MINE_SIZE * px).toFloat()
    return distance >= max(diagonal, axis) + 1f
}

/**
 * Sprite-Pixelmaß der Minen: höchstens so groß, wie ein Zonenblock
 * ([zoneOuter]) es hergibt, und nie so groß, dass sich benachbarte Kugeln
 * im Abstand [distance] berühren. Mindestens 1.
 */
internal fun wearMinePixel(distance: Float, zoneOuter: Float): Int {
    var px = (zoneOuter / TrapPaint.MINE_SIZE).roundToInt().coerceAtLeast(1)
    while (px > 1 && !wearMinesFit(px, distance)) px--
    return px
}

/**
 * Überdeckt ein Bahn-Block mit Mitte ([bx], [by]) und halber Kante
 * [blockHalf] eine der Minen? Ein Bildpunkt Luft zählt mit.
 */
internal fun wearBlockHitsMine(
    bx: Float,
    by: Float,
    blockHalf: Float,
    mineCenters: List<Offset>,
    mineHalf: Float
): Boolean {
    val reach = blockHalf + mineHalf + 1f
    for (i in mineCenters.indices) {
        val c = mineCenters[i]
        if (abs(c.x - bx) < reach && abs(c.y - by) < reach) return true
    }
    return false
}

internal fun wearBlockHitsMine(
    bx: Float,
    by: Float,
    blockHalf: Float,
    mineX: FloatArray,
    mineY: FloatArray,
    mineCount: Int,
    mineHalf: Float
): Boolean {
    val reach = blockHalf + mineHalf + 1f
    for (i in 0 until mineCount) {
        if (abs(mineX[i] - bx) < reach && abs(mineY[i] - by) < reach) return true
    }
    return false
}

private val EMPTY_WEAR_FLOATS = FloatArray(0)
private val EMPTY_WEAR_BOOLEANS = BooleanArray(0)

/**
 * Eine Mine aus [TrapPaint.MINE], mittig auf ([cx], [cy]). [rimOnly]: nur
 * der helle Rand um jeden gesetzten Pixel, sonst Kugel und Glanz. [red]:
 * Das Lauflicht steht gerade auf dieser Mine.
 *
 * Die Kugel-Pixel bekommen ihre Kante aus [BevelPaint.mineEdge] (vorberechnet) — hell
 * oben links, dunkel unten rechts, wie am Telefon. Das Sprite selbst,
 * Rand, Glanz und Lauflicht bleiben unverändert.
 */
private fun DrawScope.drawWearMine(cx: Float, cy: Float, px: Int, rimOnly: Boolean, red: Boolean = false) {
    val u = px.toFloat()
    val n = TrapPaint.MINE_SIZE
    val ox = (cx - u * n / 2f).roundToInt().toFloat()
    val oy = (cy - u * n / 2f).roundToInt().toFloat()
    val rim = wearMineRim(px).toFloat()
    val rimColor = Color(TrapPaint.RIM)
    val gloss = Color(TrapPaint.GLOSS)
    val rimSize = Size(u + 2f * rim, u + 2f * rim)
    val cellSize = Size(u, u)
    for (r in 0 until n) {
        val row = TrapPaint.MINE[r]
        for (k in 0 until n) {
            val ch = row[k]
            if (ch == '.') continue
            if (rimOnly) {
                drawRect(
                    color = rimColor,
                    topLeft = Offset(ox + k * u - rim, oy + r * u - rim),
                    size = rimSize
                )
            } else {
                drawRect(
                    color = if (ch == 'W') gloss else Color(BevelPaint.mineEdge(r, k, red)),
                    topLeft = Offset(ox + k * u, oy + r * u),
                    size = cellSize
                )
            }
        }
    }
}

// ===== Nebelband (Twist NEBEL, Plan 3.3 und 8.6 Punkt 15) =====

/**
 * Winkel, an denen das Nebelband Blöcke setzt, vom Anfang der Nebelbank
 * bis zu ihrem Ende, im Abstand von höchstens [step] (Radiant). Leer, wenn
 * gerade kein Nebel liegt: nur in RUNNING (beim Tod verschwindet das
 * Band) und nur unter NEBEL.
 *
 * Die Grenzen kommen allein aus der Engine ([TimingGame.fogStart],
 * [TimingGame.fogEnd], relativ zur Zone in Laufrichtung) — dieselben, an
 * denen [TimingGame.isDotVisible] den Vogel verbirgt.
 */
internal fun wearFogAngles(game: TimingGame, step: Float): List<Float> {
    if (game.phase != GamePhase.RUNNING || Twist.GHOST !in game.activeTwists) return emptyList()
    if (!(step > 0f)) return emptyList()
    val from = game.fogStart()
    val to = game.fogEnd()
    if (to < from) return emptyList()
    val n = ceil((to - from) / step).toInt().coerceAtLeast(1)
    return List(n + 1) { i ->
        val rel = from + (to - from) * i / n
        TimingGame.wrapTwoPi(game.zoneCenter + game.direction * rel)
    }
}

/**
 * Das Nebelband: eine Reihe heller Pixel-Blöcke über der Bahn, etwas
 * dicker als der Vogel. Keine Wolkenform, kein Einrollen — auf dem
 * kleinen Display zählt nur, dass man sieht, wo der Vogel verschwindet.
 * [dotRadius] ist der Vogelradius in Bildpunkten.
 *
 * Farben und Partikel sind die des Nebels der gewählten Welt ([fog], aus
 * ScenePaint): Rand mit Bevel wie die Telefon-Wolke (oben und links
 * deren Lichtkante, unten und rechts ihre Unterkante), darin die Tupfer-
 * und die Flächenfarbe. Die Partikel (Pollen, Staub, Gischt, Schneekreuze, Ruß, Sterne)
 * liegen verstreut im Kern, ihre Lage hängt an der Zone ([wearFogSpecks]).
 */
internal val WEAR_FOG_DARK: Array<Color> = Array(SceneId.entries.size) { idx ->
    val f = ScenePaint.of(SceneId.entries[idx]).fog
    Color(BevelPaint.fogTone(f, BevelPaint.Edge.DARK, nearTop = false, speckle = false))
}

internal val WEAR_FOG_LIGHT: Array<Color> = Array(SceneId.entries.size) { idx ->
    val f = ScenePaint.of(SceneId.entries[idx]).fog
    Color(BevelPaint.fogTone(f, BevelPaint.Edge.LIGHT, nearTop = false, speckle = false))
}

private fun DrawScope.drawFogBand(
    game: TimingGame,
    cx: Float,
    cy: Float,
    radius: Float,
    dotRadius: Float,
    scene: SceneId,
    fog: FogPaint,
    fx: WearFx?
) {
    if (game.phase != GamePhase.RUNNING || Twist.GHOST !in game.activeTwists) return
    // Ein Band-Pixel = ein Vogel-Pixel, wie die Wolke am Telefon.
    val u = (dotRadius * 2f) / WEAR_GRID
    val edge = round(u).coerceAtLeast(1f)
    val outer = round(u * (WEAR_GRID + 2f))
    val mid = outer - 2f * edge
    val core = mid - 4f * edge
    // Blöcke im Abstand eines halben Blocks: Das Band hat keine Lücken.
    val step = (outer / 2f) / radius
    if (!(step > 0f)) return
    val from = game.fogStart()
    val to = game.fogEnd()
    if (to < from) return
    val n = ceil((to - from) / step).toInt().coerceAtLeast(1)
    val count = n + 1
    val angles: FloatArray
    val xs: FloatArray
    val ys: FloatArray
    if (fx != null) {
        fx.ensureFogBuffers(count)
        angles = fx.fogAngleBuffer()
        xs = fx.fogXBuffer()
        ys = fx.fogYBuffer()
    } else {
        angles = FloatArray(count)
        xs = FloatArray(count)
        ys = FloatArray(count)
    }
    val span = to - from
    for (i in 0 until count) {
        val rel = from + span * i / n
        val a = TimingGame.wrapTwoPi(game.zoneCenter + game.direction * rel)
        angles[i] = a
        xs[i] = round(cx + cos(a) * radius)
        ys[i] = round(cy + sin(a) * radius)
    }
    // Der Rand trägt den Bevel wie die Nebelbank am Telefon: erst alle
    // Blöcke in der Schattenfarbe, dann oben und links die Lichtkante —
    // links endet sie über der Unterkante, wie in drawCloud. Die Töne
    // wählt BevelPaint.fogTone. Was davon im Innern des Bandes liegt,
    // decken die mittleren Blöcke danach wieder zu; übrig bleibt der
    // Rand, oben und links hell, unten und rechts dunkel.
    val dark = WEAR_FOG_DARK[scene.ordinal]
    val light = WEAR_FOG_LIGHT[scene.ordinal]
    val lit = wearBevelFits(outer, outer, edge)
    drawWearFogLayer(xs, ys, count, outer, dark, light, edge, withLight = true, lit = lit)
    drawWearFogLayer(xs, ys, count, mid, Color(fog.mid), light, edge, withLight = false, lit = lit)
    drawWearFogLayer(xs, ys, count, core, Color(fog.inner), light, edge, withLight = false, lit = lit)
    // Partikel: im Kern, damit sie nie über den Rand ragen.
    val speck = Color(fog.speck)
    val reach = core / 2f - edge
    if (reach > 0f) {
        val seed = game.hits * 131
        val crossH = Size(edge * 3f, edge)
        val crossV = Size(edge, edge * 3f)
        val dotSize = Size(edge, edge)
        for (i in 0 until count step 3) {
            val angle = angles[i]
            val offset = (wearHash(seed + i) * 2f - 1f) * reach
            val px = round(cx + cos(angle) * (radius + offset))
            val py = round(cy + sin(angle) * (radius + offset))
            if (fog.speckShape == FogSpeck.CROSS) {
                drawRect(speck, Offset(px - edge * 1.5f, py - edge / 2f), crossH)
                drawRect(speck, Offset(px - edge / 2f, py - edge * 1.5f), crossV)
            } else {
                drawRect(speck, Offset(px - edge / 2f, py - edge / 2f), dotSize)
            }
        }
    }
}

private fun DrawScope.drawWearFogLayer(
    xs: FloatArray,
    ys: FloatArray,
    count: Int,
    extent: Float,
    color: Color,
    light: Color,
    edge: Float,
    withLight: Boolean,
    lit: Boolean
) {
    if (extent <= 0f) return
    val half = extent / 2f
    val blockSize = Size(extent, extent)
    for (i in 0 until count) {
        drawRect(
            color = color,
            topLeft = Offset(xs[i] - half, ys[i] - half),
            size = blockSize
        )
    }
    if (withLight && lit) {
        for (i in 0 until count) {
            wearCloudLight(light, Offset(xs[i] - half, ys[i] - half), blockSize, edge)
        }
    }
}

/** Ein Partikel im Nebelband: Winkel auf der Bahn und Versatz quer dazu. */
internal data class WearFogSpeck(val angle: Float, val offset: Float)

/**
 * Die Partikel im Nebelband: jeder dritte Block trägt eines, quer zur
 * Bahn um höchstens [reach] Bildpunkte versetzt. Lage aus einem festen
 * Hash über Zone und Block (game.hits) statt aus einer Zufallszahl —
 * der Engine-Zufall bleibt unberührt, und das Bild flackert nicht.
 */
internal fun wearFogSpecks(game: TimingGame, angles: List<Float>, reach: Float): List<WearFogSpeck> {
    if (angles.isEmpty() || !(reach > 0f)) return emptyList()
    val seed = game.hits * 131
    val out = ArrayList<WearFogSpeck>()
    for (i in angles.indices step 3) {
        val h = wearHash(seed + i)
        out.add(WearFogSpeck(angles[i], (h * 2f - 1f) * reach))
    }
    return out
}

/** Die gewählte Spur, wie drawTrail am Telefon; was sie tut, steht in TrailFx. */
private fun DrawScope.drawWearTrail(
    game: TimingGame,
    fx: WearFx,
    trail: TrailId,
    cx: Float,
    cy: Float,
    radius: Float,
    r: Float
) {
    if (radius <= 0f || r <= 0f) return
    if ((game.phase != GamePhase.RUNNING && game.phase != GamePhase.READY)) {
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
        playing = game.phase == GamePhase.RUNNING
    )
    fx.trailFx.draw(fx.trailRects, cx, cy, radius, r)
    drawWearTrailRects(fx.trailRects)
}

internal fun DrawScope.drawWearTrailRects(rects: TrailRects) {
    for (i in 0 until rects.count) {
        drawRect(
            color = Color(rects.argb[i]),
            topLeft = Offset(rects.x[i], rects.y[i]),
            size = Size(rects.w[i], rects.h[i]),
            alpha = rects.alpha[i].coerceIn(0f, 1f)
        )
    }
}

/**
 * Vogel als Pixel-Kreis mit Auge/Glanzpunkt in Flugrichtung — Körper-,
 * Schatten- und Glanzfarbe kommen aus dem gewählten Skin, wie
 * drawTimingDot am Phone.
 */
private fun DrawScope.drawWearDot(
    game: TimingGame,
    cx: Float,
    cy: Float,
    radius: Float,
    minDimension: Float,
    skin: WearDotSkin,
    hour: Int,
    month: Int,
    wobble: Float,
    fx: WearFx?,
    skinTrail: Boolean = true
) {
    val r = minDimension * WEAR_DOT_RADIUS_SHARE * wearDotHitScale(game)
    val px = cx + cos(game.angle) * radius + wobble * (r * 2f) / WEAR_GRID
    var py = cy + sin(game.angle) * radius

    // Mario-Tod wie am Phone (drawTimingDot in TimingGameScreen.kt):
    // Während des Todes-Freeze bleibt der Vogel stehen, dann hüpft er nach
    // oben, dreht sich dabei auf den Rücken und fällt kopfüber mit
    // Gravitation unten aus dem Bild. Ein eigener Zeitgeber ist unnötig —
    // game.elapsed zählt in DYING ab dem Todesmoment.
    // In die Bomben getippt: Der Vogel steht den Freeze über im Rahmen und
    // platzt dann wie am Phone (drawBirdBurst) statt des Mario-Hüpfers.
    val trapDeath = game.phase == GamePhase.DYING && game.lastDeathCause == DeathCause.TRAP
    val burstTime = game.elapsed - TimingGame.DEATH_FREEZE_SECONDS
    var flip = 0f
    if (game.phase == GamePhase.DYING && !trapDeath) {
        val t = game.elapsed - TimingGame.DEATH_FREEZE_SECONDS
        if (t > 0f) {
            val h = size.height
            py += (-WEAR_DEATH_HOP_SPEED * t + 0.5f * WEAR_DEATH_GRAVITY * t * t) * h
            if (py - r * 2f > h) return
            flip = 180f * (t / WEAR_DEATH_FLIP_SECONDS).coerceAtMost(1f)
        }
    }

    val state = SkinState(
        elapsed = game.elapsed,
        score = game.score,
        perfectStreak = game.perfectStreak,
        hour = hour,
        month = month
    )

    // Glanzfarbe einmal je Bild: Die Kugel-Stufen brauchen sie für jedes
    // der 169 Felder, und bewegte Skins rechnen sie aus der Zeit.
    val shineArgb = skin.shineArgb(state)
    val birdCells = fx?.birdCellsFor(skin.id, state, shineArgb)

    // TINTE und PHÖNIX ziehen ihr eigenes Nachbild, solange keine Spur
    // gewählt ist — auf dem Weg, den der Vogel wirklich geflogen ist.
    fx?.trailPath?.record(game.angle)
    if (skinTrail && skin.hasTrail && (game.phase == GamePhase.RUNNING || game.phase == GamePhase.READY)) {
        for (step in SkinPaint.TRAIL_STEPS downTo 1) {
            val back = step * SkinPaint.TRAIL_SPACING
            val a = fx?.trailPath?.angleAt(back, game.angle, game.direction) ?: (game.angle - game.direction * back)
            drawWearBird(
                game = game,
                skin = skin,
                state = state,
                birdCells = birdCells,
                shineArgb = shineArgb,
                r = r,
                centerX = cx + cos(a) * radius,
                centerY = cy + sin(a) * radius,
                alpha = 0.34f / step
            )
        }
    }

    val targetRight = sin(game.angle) * game.direction <= 0f
    val facing: Float
    val pupilFacing: Float
    if (fx != null) {
        fx.eye.update(targetRight, game.elapsed)
        facing = fx.eye.value
        pupilFacing = fx.eye.pupil
    } else {
        facing = if (targetRight) 1f else 0f
        pupilFacing = facing
    }

    if (trapDeath && burstTime > 0f) {
        drawWearBirdBurst(px, py, r, burstTime, size.height) { col, row ->
            if (birdCells != null) Color(birdCells[row * 13 + col]) else skin.kugelCell(col, row, state, shineArgb)
        }
    } else if (flip > 0f) {
        rotate(degrees = flip, pivot = Offset(px, py)) {
            drawWearBird(game, skin, state, birdCells, shineArgb, r, px, py, facing = facing, pupilFacing = pupilFacing)
        }
    } else {
        drawWearBird(game, skin, state, birdCells, shineArgb, r, px, py, facing = facing, pupilFacing = pupilFacing)
    }

    // Todesmarker wie am Telefon: Im Freeze steht ein weißer Pixelrahmen
    // um den Vogel — genau dort ist es passiert. Mit dem Hüpfer ist er weg.
    if (game.phase == GamePhase.DYING && game.elapsed < TimingGame.DEATH_FREEZE_SECONDS) {
        drawWearDeathFrame(px, py, r, wearCell(minDimension))
    }
}

private fun DrawScope.drawWearBird(
    game: TimingGame,
    skin: WearDotSkin,
    state: SkinState,
    birdCells: LongArray?,
    shineArgb: Long,
    r: Float,
    centerX: Float,
    centerY: Float,
    alpha: Float = 1f,
    facing: Float = if (sin(game.angle) * game.direction > 0f) 0f else 1f,
    pupilFacing: Float = facing
) {
    // Dottie als Kugel (docs/bevel-look.md, Abschnitt 4): Die Stufen
    // hängen am festen Licht oben links, sie werden beim Blick nach
    // links also NICHT gespiegelt — nur Glanzpunkt und Auge.
    drawWearPixelCircle(
        outline = WearOutlineColor,
        centerX = centerX,
        centerY = centerY,
        radius = r,
        alpha = alpha
    ) { col, row ->
        if (birdCells != null) Color(birdCells[row * 13 + col]) else skin.kugelCell(col, row, state, shineArgb)
    }

    val u = (r * 2f) / WEAR_GRID
    // Auge/Glanzpunkt folgen der sichtbaren Flugrichtung wie am Phone:
    // beim Wechsel gleitet das Auge in ~110 ms im halben Pixelraster über
    // die Kugel, die Pupille läuft leicht vor, der Glanz blendet sauber um.
    val f = facing.coerceIn(0f, 1f)
    val pf = pupilFacing.coerceIn(0f, 1f)
    val eyeCol = ((2.0f + f * 5.5f) * 2f).roundToInt() * 0.5f
    val pupilCol = ((eyeCol + pf * 2.0f) * 2f).roundToInt() * 0.5f
    val shine = Color(shineArgb)
    // Weißer Kern im Glanzpunkt, an seiner äußeren oberen Ecke, und eine
    // halbe Zeile Schatten unter dem Augenweiß: Das Auge sitzt in der
    // Kugel statt auf ihr.
    val eyeEdge = Color(BevelPaint.EYE_EDGE)
    val eyeOutline = skin.needsEyeOutline
    val rightShineAlpha = ((0.5f - f) * 2f).coerceIn(0f, 1f) * alpha
    val leftShineAlpha = ((f - 0.5f) * 2f).coerceIn(0f, 1f) * alpha
    if (rightShineAlpha > 0f) {
        drawWearBirdRect(centerX, centerY, r, u, WEAR_GRID - 4.5f, 2.5f, 2f, 2f, shine, rightShineAlpha)
        drawWearBirdRect(centerX, centerY, r, u, WEAR_GRID - 3.5f, 2.5f, 1f, 1f, Color.White, rightShineAlpha)
    }
    if (leftShineAlpha > 0f) {
        drawWearBirdRect(centerX, centerY, r, u, 2.5f, 2.5f, 2f, 2f, shine, leftShineAlpha)
        drawWearBirdRect(centerX, centerY, r, u, 2.5f, 2.5f, 1f, 1f, Color.White, leftShineAlpha)
    }
    if (eyeOutline) {
        drawWearBirdRect(centerX, centerY, r, u, eyeCol, 2.5f, 3.5f, 0.5f, WearOutlineColor, alpha)
        drawWearBirdRect(centerX, centerY, r, u, eyeCol, 7.0f, 3.5f, 0.5f, WearOutlineColor, alpha)
        if (f < 0.85f) {
            drawWearBirdRect(centerX, centerY, r, u, eyeCol + 3.5f, 3f, 0.5f, 4f, WearOutlineColor, alpha)
        }
        if (f > 0.15f) {
            drawWearBirdRect(centerX, centerY, r, u, eyeCol - 0.5f, 3f, 0.5f, 4f, WearOutlineColor, alpha)
        }
    }
    drawWearBirdRect(centerX, centerY, r, u, eyeCol, 3f, 3.5f, 4f, Color.White, alpha)
    drawWearBirdRect(centerX, centerY, r, u, eyeCol, 6.5f, 3.5f, 0.5f, eyeEdge, alpha)
    drawWearBirdRect(centerX, centerY, r, u, pupilCol, 4f, 1.5f, 2f, WearOutlineColor, alpha)
}

private fun DrawScope.drawWearBirdRect(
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
 * Der Vogel platzt (Tod durch die Bomben), wie drawBirdBurst am Telefon:
 * zwölf äußere, sechs innere Tortenstücke und ein Kern fliegen aus der Mitte, hüpfen hoch,
 * fallen mit Gravitation und blassen aus. [time] = Sekunden seit dem Ende
 * des Todes-Freeze.
 */
private const val WEAR_BURST_OUTER = 12
private const val WEAR_BURST_INNER = 6
private const val WEAR_BURST_CORE = WEAR_BURST_OUTER + WEAR_BURST_INNER
private const val WEAR_BURST_OUTLINE_BIT = 0x40
private const val WEAR_BURST_PIECE_MASK = 0x3F

private val WEAR_BURST_CELLS: ByteArray = ByteArray(169).also { table ->
    val n = WEAR_GRID.toInt()
    val mid = (WEAR_GRID - 1f) / 2f
    val rr = WEAR_GRID / 2f - 0.25f
    val twoPi = 2f * Math.PI.toFloat()
    for (row in 0 until n) {
        for (col in 0 until n) {
            val dx = col - mid
            val dy = row - mid
            val dist = sqrt(dx * dx + dy * dy)
            if (dist > rr) {
                table[row * n + col] = -1
            } else {
                val turn = (kotlin.math.atan2(dy, dx) + twoPi) / twoPi
                val piece = when {
                    dist < 1.5f -> WEAR_BURST_CORE
                    dist < 3.8f -> WEAR_BURST_OUTER + ((turn * WEAR_BURST_INNER + 0.5f).toInt() % WEAR_BURST_INNER)
                    else -> (turn * WEAR_BURST_OUTER).toInt() % WEAR_BURST_OUTER
                }
                val outlineBit = if (dist > rr - 1.1f) WEAR_BURST_OUTLINE_BIT else 0
                table[row * n + col] = (piece or outlineBit).toByte()
            }
        }
    }
}

private val WEAR_BURST_VX = FloatArray(WEAR_BURST_CORE + 1).also { vx ->
    val twoPi = 2f * Math.PI.toFloat()
    for (piece in 0 until WEAR_BURST_CORE) {
        val a: Float
        val speed: Float
        if (piece < WEAR_BURST_OUTER) {
            a = (piece + 0.5f) / WEAR_BURST_OUTER * twoPi
            speed = 0.35f * (0.8f + 0.2f * (piece % 3))
        } else {
            a = (piece - WEAR_BURST_OUTER + 1f) / WEAR_BURST_INNER * twoPi
            speed = 0.35f * (0.45f + 0.15f * (piece % 2))
        }
        vx[piece] = cos(a) * speed
    }
}

private val WEAR_BURST_VY = FloatArray(WEAR_BURST_CORE + 1).also { vy ->
    val twoPi = 2f * Math.PI.toFloat()
    for (piece in 0 until WEAR_BURST_CORE) {
        val a: Float
        val speed: Float
        if (piece < WEAR_BURST_OUTER) {
            a = (piece + 0.5f) / WEAR_BURST_OUTER * twoPi
            speed = 0.35f * (0.8f + 0.2f * (piece % 3))
        } else {
            a = (piece - WEAR_BURST_OUTER + 1f) / WEAR_BURST_INNER * twoPi
            speed = 0.35f * (0.45f + 0.15f * (piece % 2))
        }
        vy[piece] = sin(a) * speed
    }
}

private fun DrawScope.drawWearBirdBurst(
    centerX: Float,
    centerY: Float,
    radius: Float,
    time: Float,
    height: Float,
    cell: (col: Int, row: Int) -> Color
) {
    val alpha = (1f - (time - 0.5f) / 0.5f).coerceIn(0f, 1f)
    if (alpha <= 0f) return
    val n = WEAR_GRID.toInt()
    val u = (radius * 2f) / WEAR_GRID
    val left0 = centerX - radius
    val top0 = centerY - radius
    val cellSize = Size(u + 0.5f, u + 0.5f)
    val scale = time * height
    val gravY = (-0.8f * time + 0.5f * WEAR_DEATH_GRAVITY * time * time) * height
    val cells = WEAR_BURST_CELLS
    val pieceVx = WEAR_BURST_VX
    val pieceVy = WEAR_BURST_VY
    for (row in 0 until n) {
        val rowOffset = row * n
        val baseY = top0 + row * u + gravY
        for (col in 0 until n) {
            val entry = cells[rowOffset + col].toInt()
            if (entry < 0) continue
            val piece = entry and WEAR_BURST_PIECE_MASK
            val color = if ((entry and WEAR_BURST_OUTLINE_BIT) != 0) WearOutlineColor else cell(col, row)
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

/** Weißer Rahmen mit dunkler Kontur um den Vogel (drawDeathFrame am Telefon). */
private fun DrawScope.drawWearDeathFrame(px: Float, py: Float, r: Float, cell: Float) {
    val half = r + cell * 2f
    drawWearFrameOutline(px, py, half, inset = cell * 0.5f, width = cell * 2f, color = WearOutlineColor)
    drawWearFrameOutline(px, py, half, inset = 0f, width = cell, color = Color.White)
}

private fun DrawScope.drawWearFrameOutline(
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

/**
 * Kleine Pixel-Münze in den Farben der Medaillen-Stufe. Die 72dp-Medaille
 * des Phones (MedalBadge in ui/.../screens/Panels.kt) samt Band wäre auf der Uhr
 * zu groß — hier reicht die Münze mit Glanzpunkt als kompaktes Symbol.
 */
internal fun DrawScope.drawWearMedalCoin(tier: WearMedalTier) {
    if (!wearHasDrawableBounds(size.width, size.height)) return
    val r = size.minDimension / 2f
    val cx = size.width / 2f
    val cy = size.height / 2f
    drawWearPixelCircle(
        outline = WearOutlineColor,
        centerX = cx,
        centerY = cy,
        radius = r
    ) { col, row -> if (col + row > WEAR_GRID * 1.15f) tier.shade else tier.body }
    // Glanzpunkt oben links, wie auf der Phone-Münze.
    val u = (r * 2f) / WEAR_GRID
    drawRect(
        color = WearDotShine,
        topLeft = Offset(cx - r + 2.5f * u, cy - r + 2.5f * u),
        size = Size(2f * u, 2f * u)
    )
}

/**
 * Kleine Skin-Vorschau-Münze: im READY-Overlay der Knopf zum Skin-Wähler,
 * in dessen Liste das Symbol jeder Zeile. Pixel-Kreis in den Farben des
 * Skins mit Glanzpunkt — dieselbe Zeichnung wie die Medaillen-Münze.
 *
 * Bewusst als Standbild (elapsed = 0): Eine Liste mit lauter animierten
 * Münzen würde die Uhr pro Frame durch dutzende Raster jagen. Stunde und
 * Monat kommen trotzdem mit, sonst zeigten TAGESZEIT und JAHRESZEIT in
 * der Vorschau ein anderes Kleid als im Lauf.
 *
 * Mit denselben Kugel-Stufen und demselben Glanzkern wie im Spiel: Die
 * Vorschau soll den Vogel zeigen, den man bekommt.
 */
internal fun DrawScope.drawWearSkinCoin(skin: WearDotSkin, hour: Int, month: Int) {
    if (!wearHasDrawableBounds(size.width, size.height)) return
    val r = size.minDimension / 2f
    val cx = size.width / 2f
    val cy = size.height / 2f
    val state = SkinState(hour = hour, month = month)
    val shine = skin.shineArgb(state)
    drawWearPixelCircle(
        outline = WearOutlineColor,
        centerX = cx,
        centerY = cy,
        radius = r
    ) { col, row -> skin.kugelCell(col, row, state, shine) }
    val u = (r * 2f) / WEAR_GRID
    drawRect(
        color = Color(shine),
        topLeft = Offset(cx - r + 2.5f * u, cy - r + 2.5f * u),
        size = Size(2f * u, 2f * u)
    )
    drawRect(
        color = Color.White,
        topLeft = Offset(cx - r + 2.5f * u, cy - r + 2.5f * u),
        size = Size(u, u)
    )
}

/**
 * Lokale Kopie von drawPixelCircle (ui/.../world/PixelShapes.kt) — kein :app-Zugriff.
 * Die Füllfarbe kommt pro Feld aus [cell], damit gemusterte und bewegte
 * Skins auf der Uhr genauso aussehen wie am Phone.
 */
internal const val WEAR_CIRCLE_OUTSIDE: Byte = 0
internal const val WEAR_CIRCLE_FILL: Byte = 1
internal const val WEAR_CIRCLE_OUTLINE: Byte = 2

internal val WEAR_CIRCLE_MASK: ByteArray = ByteArray(169).also { mask ->
    val n = WEAR_GRID.toInt()
    val mid = (WEAR_GRID - 1f) / 2f
    val rr = WEAR_GRID / 2f - 0.25f
    for (row in 0 until n) {
        for (col in 0 until n) {
            val dx = col - mid
            val dy = row - mid
            val dist = sqrt(dx * dx + dy * dy)
            mask[row * n + col] = when {
                dist > rr -> WEAR_CIRCLE_OUTSIDE
                dist > rr - 1.1f -> WEAR_CIRCLE_OUTLINE
                else -> WEAR_CIRCLE_FILL
            }
        }
    }
}

internal val WEAR_KUGEL_TIER: ByteArray = ByteArray(169).also { tiers ->
    val n = WEAR_GRID.toInt()
    val mid = (WEAR_GRID - 1f) / 2f
    val rr = WEAR_GRID / 2f - 0.25f
    val denom = rr * sqrt(2f)
    for (row in 0 until n) {
        for (col in 0 until n) {
            val s = ((col - mid) + (row - mid)) / denom
            tiers[row * n + col] = when {
                s < -0.42f -> 1
                s < -0.12f -> 2
                s > 0.55f -> 3
                else -> 0
            }.toByte()
        }
    }
}

internal fun fillWearKugelBirdCells(out: LongArray, skin: SkinId, state: SkinState, shineArgb: Long) {
    val n = WEAR_GRID.toInt()
    val mask = WEAR_CIRCLE_MASK
    val tiers = WEAR_KUGEL_TIER
    var lastBase = -1L
    var t0 = -1L
    var t1 = -1L
    var t2 = -1L
    var t3 = -1L
    for (row in 0 until n) {
        val rowOffset = row * n
        for (col in 0 until n) {
            val idx = rowOffset + col
            if (mask[idx] != WEAR_CIRCLE_FILL) continue
            val base = SkinPaint.cell(skin, col, row, state)
            if (base != lastBase) {
                lastBase = base
                t0 = -1L
                t1 = -1L
                t2 = -1L
                t3 = -1L
            }
            val color = when (tiers[idx].toInt()) {
                0 -> if (t0 >= 0L) t0 else BevelPaint.kugel(col, row, base, shineArgb).also { t0 = it }
                1 -> if (t1 >= 0L) t1 else BevelPaint.kugel(col, row, base, shineArgb).also { t1 = it }
                2 -> if (t2 >= 0L) t2 else BevelPaint.kugel(col, row, base, shineArgb).also { t2 = it }
                else -> if (t3 >= 0L) t3 else BevelPaint.kugel(col, row, base, shineArgb).also { t3 = it }
            }
            out[idx] = color
        }
    }
}

private inline fun DrawScope.drawWearPixelCircle(
    outline: Color,
    centerX: Float,
    centerY: Float,
    radius: Float,
    alpha: Float = 1f,
    cell: (col: Int, row: Int) -> Color
) {
    val n = WEAR_GRID.toInt()
    val u = (radius * 2f) / WEAR_GRID
    val left0 = centerX - radius
    val top0 = centerY - radius
    val cellSize = Size(u + 0.5f, u + 0.5f)
    val mask = WEAR_CIRCLE_MASK

    for (row in 0 until n) {
        val rowOffset = row * n
        val y = top0 + row * u
        for (col in 0 until n) {
            val kind = mask[rowOffset + col]
            if (kind == WEAR_CIRCLE_OUTSIDE) continue
            val cellColor = if (kind == WEAR_CIRCLE_OUTLINE) outline else cell(col, row)
            drawRect(
                color = cellColor,
                topLeft = Offset(left0 + col * u, y),
                size = cellSize,
                alpha = alpha
            )
        }
    }
}

/**
 * Vorschau-Münze einer Welt: der Tageshimmel oben, der Boden unten und
 * ein Tupfer in der Farbe der größten Requisite — die drei Farben aus
 * [ScenePaint.chips], dieselben wie auf den Welt-Kacheln am Telefon.
 */
internal fun DrawScope.drawWearSceneCoin(scene: SceneId) {
    if (!wearHasDrawableBounds(size.width, size.height)) return
    val r = size.minDimension / 2f
    val cx = size.width / 2f
    val cy = size.height / 2f
    val chips = ScenePaint.chips(scene)
    val sky = Color(chips[0])
    val ground = Color(chips[1])
    val accent = Color(chips[2])
    drawWearPixelCircle(
        outline = WearOutlineColor,
        centerX = cx,
        centerY = cy,
        radius = r
    ) { col, row ->
        when {
            row >= 9 -> ground
            row >= 6 && col in 7..9 -> accent
            else -> sky
        }
    }
}

/**
 * Vorschau eines Ton-Sets: drei Balken (Treffer, Perfekt, Rekord) in der
 * Höhe, in der das Set klingt ([SoundBank.chips]) — ein Ton-Set hat kein
 * Bild, die Balken zeigen, wo es liegt.
 */
internal fun DrawScope.drawWearSoundBars(set: SoundSetId, color: Color) {
    val w = size.width
    val h = size.height
    if (!wearHasDrawableBounds(w, h)) return
    val bar = floor(w / 5f).coerceAtLeast(1f)
    val chips = SoundBank.chips(set)
    for (i in chips.indices) {
        val barH = (h * (0.25f + 0.75f * chips[i])).roundToInt().toFloat()
        drawRect(color, Offset(bar * (i * 2f), h - barH), Size(bar, barH))
    }
}

/**
 * Lautsprecher-Symbol für den Ton-Knopf im Startbildschirm, als
 * Pixelblöcke. [muted]: rotes Kreuz statt Schallwellen.
 */
internal fun DrawScope.drawWearSpeaker(muted: Boolean, color: Color) {
    if (!wearHasDrawableBounds(size.width, size.height)) return
    val u = floor(size.minDimension / 8f).coerceAtLeast(1f)
    val oy = (size.height - 8f * u) / 2f
    val ox = (size.width - 8f * u) / 2f
    drawWearSpeakerRect(ox, oy, u, 0, 3, 2, 2, color)
    drawWearSpeakerRect(ox, oy, u, 2, 2, 1, 4, color)
    drawWearSpeakerRect(ox, oy, u, 3, 1, 1, 6, color)
    if (muted) {
        val red = Color(TrapPaint.RED)
        val cellSize = Size(u, u)
        for (k in 0 until 3) {
            drawRect(red, Offset(ox + (5 + k) * u, oy + (2 + k) * u), cellSize)
            drawRect(red, Offset(ox + (7 - k) * u, oy + (2 + k) * u), cellSize)
        }
    } else {
        val cellSize = Size(u, u)
        drawWearSpeakerRect(ox, oy, u, 5, 3, 1, 2, color)
        drawRect(color, Offset(ox + 6 * u, oy + 2 * u), cellSize)
        drawRect(color, Offset(ox + 6 * u, oy + 5 * u), cellSize)
        drawWearSpeakerRect(ox, oy, u, 7, 3, 1, 2, color)
    }
}

private fun DrawScope.drawWearSpeakerRect(
    ox: Float,
    oy: Float,
    u: Float,
    col: Int,
    row: Int,
    cols: Int,
    rows: Int,
    color: Color
) {
    drawRect(color, Offset(ox + col * u, oy + row * u), Size(cols * u, rows * u))
}
