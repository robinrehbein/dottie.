package de.robinrehbein.punkt.ui.world

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import de.robinrehbein.punkt.game.BevelPaint
import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.TimingGame
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Der Startbildschirm als Tutorial (Plan 3.1, 8.5 AP-22).
 *
 * Unter der Startregel ist der erste Tap im Grün schon Treffer 1, ein Tap
 * daneben kostet nichts ([de.robinrehbein.punkt.game.GameEventNotYet]).
 * Damit das niemand erklären muss, zeigt der Startbildschirm es vor:
 *
 * - Eine Pixel-Hand in der Ringmitte drückt genau dann, wenn der Punkt
 *   im Grün ist, und lässt los, wenn er draußen ist. Beim Drücken läuft
 *   ein Echo an der Fingerspitze. Nur in READY und nur während der
 *   Stützräder ([START_COACH_RUNS]).
 * - Jeder freie Tap hinterlässt ein Tipp-Echo, einen wachsenden Umriss,
 *   in allen Phasen und für alle Spieler ([drawTapEchoes]).
 * - Ein Tap daneben in READY zeigt „NOCH NICHT“ im Ring über der Hand und
 *   wackelt 0,7 s ([drawNotYet]).
 *
 * Nichts davon zieht Zufallszahlen oder ändert das Spiel (Plan 8.1).
 */

/** So viele Läufe lang helfen Hand und Leuchten (Plan 8.6 #2). */
const val START_COACH_RUNS = 5

/** Die Stützräder gelten, solange weniger als [START_COACH_RUNS] Läufe gezählt sind. */
fun startCoachActive(runCount: Int): Boolean = runCount < START_COACH_RUNS

/** So lange steht „NOCH NICHT“ und wackelt (Plan 3.1). */
const val NOT_YET_SECONDS = 0.7f

/** Dauer eines Tipp-Echos (Plan 8.7, feedback-check.html:616-619). */
const val TAP_ECHO_SECONDS = 0.45f

/** Dauer des Echos an der Fingerspitze der Hand. */
const val HAND_ECHO_SECONDS = 0.5f

/** Mehr Echos gleichzeitig zeichnet niemand ab, der Rest fällt weg. */
private const val MAX_TAP_ECHOES = 8

/** Ein Tipp-Echo: Stelle des Taps und sein Alter in Sekunden. */
class TapEcho(val x: Float, val y: Float) {
    var age = 0f
}

/** Merkt einen Tap für das Echo. Aufgerufen aus `onPress`, in jeder Phase. */
fun FxState.addTapEcho(position: Offset) {
    if (tapEchoes.size >= MAX_TAP_ECHOES) tapEchoes.removeAt(0)
    tapEchoes.add(TapEcho(position.x, position.y))
}

/**
 * Schreibt die Uhren des Startbildschirms um [dt] fort: „NOCH NICHT“,
 * die Tipp-Echos und das Drücken der Hand. Die Hand drückt, solange der
 * Punkt im Grün ist; beim Wechsel auf „gedrückt“ beginnt das Echo an der
 * Fingerspitze.
 */
fun advanceStartCoach(fx: FxState, game: TimingGame, dt: Float) {
    val safeDt = if (dt.isFinite() && dt > 0f) dt else 0f
    fx.notYetTime = (fx.notYetTime - safeDt).coerceAtLeast(0f)
    if (fx.tapEchoes.isNotEmpty()) {
        val iterator = fx.tapEchoes.iterator()
        while (iterator.hasNext()) {
            val echo = iterator.next()
            echo.age += safeDt
            if (echo.age > TAP_ECHO_SECONDS) iterator.remove()
        }
    }
    if (fx.handEchoTime >= 0f) {
        fx.handEchoTime += safeDt
        if (fx.handEchoTime > HAND_ECHO_SECONDS) fx.handEchoTime = -1f
    }
    val pressed = game.phase == GamePhase.READY && game.isInZone
    if (pressed && !fx.handPressed) fx.handEchoTime = 0f
    fx.handPressed = pressed
}

/** Die waagrechte Auslenkung beim Wackeln, in Vielfachen von [unit] (Mockup :605). */
fun notYetWobble(notYetTime: Float, unit: Float): Float =
    if (!notYetTime.isFinite() || !unit.isFinite() || notYetTime <= 0f) 0f
    else sin(notYetTime * 40f) * 4f * unit * notYetTime

/**
 * Kurzes goldenes Blinken um die gesamte grüne Zone nach einem Fehltap in READY,
 * damit sofort klar ist, wohin getippt werden soll. Außerhalb von READY stets aus.
 */
fun notYetBeckonZone(phase: GamePhase, notYetTime: Float): Boolean =
    phase == GamePhase.READY && notYetTime.isFinite() && notYetTime > 0f &&
        ((notYetTime * 10f).toInt() % 2 == 0)

// ===== Hand =====

/**
 * Pixel-Hand (16×17), Zeigefinger nach oben, wie `HAND` in
 * docs/feedback-check.html. O = Kontur, W = Haut, S = Schatten, Y = Ärmel.
 * Die Bevel-Kanten darauf stehen in [HAND_EDGES].
 */
internal val HAND = listOf(
    "....OO..........",
    "...OWWO.........",
    "...OWWO.........",
    "...OWWO.........",
    "...OWWOOO.......",
    "...OWWOWWOOO....",
    "...OWWOWWOWWOO..",
    "OO.OWWOWWOWWOWO.",
    "OWOOWWWWWWWWOWO.",
    "OWWOWWWWWWWWWWO.",
    ".OWWWWWWWWWWWWO.",
    ".OWWWWWWWWWWWSO.",
    "..OWWWWWWWWWSO..",
    "..OWWWWWWWWWSO..",
    "...OWWWWWWWSO...",
    "...OYYYYYYYYO...",
    "...OOOOOOOOOO..."
)

internal const val HAND_COLUMNS = 16

/** Die Farben der Hand (feedback-check.html:813, `P.finger`). */
internal val HandSkin = Color(0xFFFFFFFF)
internal val HandShade = Color(0xFFD9CFD6)
internal val HandSleeve = Color(0xFFFFD847)

/** Die Fingerspitze beim Drücken (feedback-check.html:825). */
internal val HandPressedTip = Color(0xFFFFE9A8)

/**
 * Zu welcher Fläche ein Hand-Pixel gehört: 1 = Haut (W, S), 2 = Ärmel
 * (Y), 0 = keine (Kontur und frei). Die Kanten laufen je Fläche — die
 * Haut bekommt über dem Ärmel ihre Unterkante wie über der Kontur.
 */
internal fun handSurface(ch: Char): Int = when (ch) {
    'W', 'S' -> 1
    'Y' -> 2
    else -> 0
}

/**
 * Die Kante jedes Hand-Pixels (Bevel-Look, docs/bevel-look.md Abschnitt 0),
 * einmal vorberechnet wie die Minenkanten: Sie hängt nur an der Maske.
 * Licht oben und links, Schatten unten und rechts, je Fläche
 * ([handSurface]). Die Finger sind zwei Zellen breit und der Ärmel eine
 * Zeile hoch — beides bleibt nach der Drei-Stufen-Regel flach, die
 * Kante trägt der Handballen.
 */
internal val HAND_EDGES: List<List<BevelPaint.Edge>> = HAND.indices.map { row ->
    (0 until HAND_COLUMNS).map { col ->
        val surface = handSurface(HAND[row][col])
        if (surface == 0) {
            BevelPaint.Edge.FLAT
        } else {
            BevelPaint.maskEdge(col, row) { c, r ->
                r in HAND.indices && c in 0 until HAND_COLUMNS && handSurface(HAND[r][c]) == surface
            }
        }
    }
}

/**
 * Farbe jedes Hand-Pixels mit Kante, ARGB, 0 = frei. Einmal vorberechnet
 * statt im Frame gemischt: Die Hand steht auf dem Startbildschirm in
 * jedem Frame, die Töne ändern sich aber nur mit dem Drücken.
 */
private fun handTones(pressed: Boolean): List<LongArray> = HAND.indices.map { row ->
    LongArray(HAND_COLUMNS) { col ->
        val base = when (HAND[row][col]) {
            'O' -> OutlineColor
            'W' -> if (pressed && row < 4) HandPressedTip else HandSkin
            'S' -> HandShade
            'Y' -> HandSleeve
            else -> return@LongArray 0L
        }
        BevelPaint.edgeTone(base.toArgbLong(), HAND_EDGES[row][col])
    }
}

internal val HAND_TONES: List<LongArray> = handTones(pressed = false)
internal val HAND_TONES_PRESSED: List<LongArray> = handTones(pressed = true)

/** Ein Hand-Pixel für einen Ringradius: wie im Mockup (R = 0,34 W, u = W/90), auf ganze Pixel. */
internal fun handUnit(radius: Float): Float = max(1f, floor(radius / 30.6f))

/**
 * Linke obere Ecke des Hand-Sprites, auf ganze Pixel abgerundet. Die
 * Fingerspitze (Spalte 4–5, Zeile 0) liegt bei [tipX]/[tipY].
 */
internal fun handOrigin(tipX: Float, tipY: Float, u: Float): Offset =
    Offset(floor(tipX - u * 5f), floor(tipY))

/**
 * Hand und Echo an der Fingerspitze. Die Spitze (Spalte 4–5, Zeile 0)
 * steht knapp über der Ringmitte; gedrückt sinkt sie um zwei Pixel und
 * färbt sich gelblich.
 */
fun DrawScope.drawStartHand(
    fx: FxState,
    cx: Float,
    cy: Float,
    radius: Float,
    wobble: Float
) {
    val u = handUnit(radius)
    val pressed = fx.handPressed
    val tipX = cx + wobble
    val tipY = cy - u + if (pressed) u * 2f else 0f
    // Auf ganze Pixel gerundet: u ist ganzzahlig, liegt auch der Ursprung
    // im Raster, stoßen die Hand-Pixel ohne Naht aneinander, auch wenn die
    // Ringmitte gebrochen ist (720×1280: cy = 563,2).
    val origin = handOrigin(tipX, tipY, u)
    val ox = origin.x
    val oy = origin.y
    // Kein Schlagschatten mehr (Bevel-Look: keine Schlagschatten, kein
    // 2.5D) — die Tiefe trägt jetzt die Kante auf dem Handballen.
    val tones = if (pressed) HAND_TONES_PRESSED else HAND_TONES
    val cellSize = Size(u, u)
    for (row in HAND.indices) {
        for (col in 0 until HAND_COLUMNS) {
            val tone = tones[row][col]
            if (tone == 0L) continue
            drawRect(color = Color(tone), topLeft = Offset(ox + col * u, oy + row * u), size = cellSize)
        }
    }
    val t = fx.handEchoTime
    if (t >= 0f && t < HAND_ECHO_SECONDS) {
        val q = t / HAND_ECHO_SECONDS
        val s = u * (3f + q * 9f)
        drawRect(
            color = Color.White.copy(alpha = 1f - q),
            topLeft = Offset(tipX - s / 2f, tipY - s / 2f),
            size = Size(s, s),
            style = fx.strokeFor(u * 0.9f)
        )
    }
}

/**
 * Was vom Startbildschirm in die Welt gehört: die Hand. Aufgerufen aus
 * [drawTimingWorld] nach der Bahn und vor dem Vogel.
 */
fun DrawScope.drawStartCoach(
    game: TimingGame,
    fx: FxState,
    cx: Float,
    cy: Float,
    radius: Float,
    cell: Float
) {
    if (!fx.trainingWheels) return
    // Früher leuchtete hier zusätzlich die Zone, solange der Punkt drin
    // war. Seit die Zone selbst Blätter, Licht-Kante und goldenen Saum
    // trägt, überdeckte das Leuchten genau diese Details mit flachen
    // Quadraten; den Einstieg erklären Hand und Tipp-Echos.
    if (game.phase == GamePhase.READY) {
        drawStartHand(fx, cx, cy, radius, notYetWobble(fx.notYetTime, 1.dp.toPx()))
    }
}

// ===== Tipp-Echos und NOCH NICHT =====

/**
 * Die Tipp-Echos: ein weißer Umriss, der von 8 auf 38 dp wächst und dabei
 * verblasst, Strich 3 dp, 0,45 s (feedback-check.html:616-619).
 */
fun DrawScope.drawTapEchoes(fx: FxState) {
    if (fx.tapEchoes.isEmpty()) return
    val stroke = fx.strokeFor(3.dp.toPx())
    for (i in fx.tapEchoes.indices) {
        val echo = fx.tapEchoes[i]
        val q = (echo.age / TAP_ECHO_SECONDS).coerceIn(0f, 1f)
        val s = (8f + q * 30f).dp.toPx()
        drawRect(
            color = Color.White.copy(alpha = 1f - q),
            topLeft = Offset(echo.x - s / 2f, echo.y - s / 2f),
            size = Size(s, s),
            style = stroke
        )
    }
}

/** Mitte von „NOCH NICHT“: im Ring über der Hand, bei cy − 0,45 R (Plan 8.7). */
fun notYetCenter(size: Size): Offset {
    val ring = ringGeometry(size)
    return Offset(ring.cx, ring.cy - ring.radius * 0.45f)
}

private val NOT_YET_CHORD_FACTOR = sqrt(1f - 0.45f * 0.45f)

/** Waagrechte Innenweite des Rings auf Höhe von „NOCH NICHT“ (abzüglich Blöcke und Wackel-Spielraum). */
internal fun notYetChordWidth(size: Size, wobbleMargin: Float = 0f): Float {
    if (!size.width.isFinite() || !size.height.isFinite() || size.width <= 0f || size.height <= 0f) return 0f
    val ring = ringGeometry(size)
    if (ring.radius <= 0f) return 0f
    val chord = 2f * ring.radius * NOT_YET_CHORD_FACTOR
    val blockInset = max(size.height * (5f / 220f), ring.radius * 0.12f)
    val safeMargin = if (wobbleMargin.isFinite() && wobbleMargin > 0f) wobbleMargin else 0f
    return (chord - blockInset - safeMargin * 2f).coerceAtLeast(0f)
}

/**
 * „NOCH NICHT“ nach einem Tap daneben in READY. Weiß mit dunklem
 * Schatten wie alle Texte über der Welt, und es wackelt, solange es steht.
 */
fun DrawScope.drawNotYet(
    fx: FxState,
    text: String,
    measurer: TextMeasurer,
    style: TextStyle,
    premeasured: TextLayoutResult? = null
) {
    if (fx.notYetTime <= 0f || text.isEmpty()) return
    val layout = premeasured ?: measurer.measure(text, style, softWrap = false, maxLines = 1)
    val center = notYetCenter(size)
    val pad = 8.dp.toPx()
    val maxX = (size.width - layout.size.width - pad).coerceAtLeast(pad)
    val x = (center.x - layout.size.width / 2f + notYetWobble(fx.notYetTime, 1.dp.toPx())).coerceIn(pad, maxX)
    val y = center.y - layout.size.height / 2f
    drawText(layout, topLeft = Offset(x, y))
}

// ===== Hinweis unter dem Ring =====

/** Luft zwischen Vogel-Unterkante und Hinweis, relativ zur Bildhöhe. */
private const val HINT_GAP_SHARE = 0.012f

/** Höhe der Hinweis-Fläche, relativ zur Bildhöhe (zwei Zeilen). */
private const val HINT_HEIGHT_SHARE = 0.08f

/** Seitlicher Rand der Fläche, relativ zur Bildbreite. */
private const val HINT_SIDE_SHARE = 0.06f

/**
 * Die Fläche für „TIPPE, WENN DER PUNKT IM GRÜNEN IST“: unter dem Ring,
 * mit Abstand für den Vogel, der über die Bahn hinausragt, und damit
 * auch für die Zonenblöcke (die kleiner sind als der Vogel). Koordinaten
 * im ganzen Bild, wie [ringGeometry]; wer innerhalb der Systemleisten
 * zeichnet, zieht den oberen Inset ab.
 */
fun readyHintArea(size: Size): Rect {
    val ring = ringGeometry(size)
    val top = ring.cy + ring.radius + size.height * (DOT_RADIUS_SHARE + HINT_GAP_SHARE)
    return Rect(
        left = size.width * HINT_SIDE_SHARE,
        top = top,
        right = size.width * (1f - HINT_SIDE_SHARE),
        bottom = top + size.height * HINT_HEIGHT_SHARE
    )
}

/**
 * Wie weit Ring, Zone und Vogel reichen: das Quadrat um die Bahn plus
 * den größten Überstand (Vogelradius oder halber Zonenblock).
 */
fun ringExtent(size: Size): Rect {
    val ring = ringGeometry(size)
    val cell = floor(size.height / 220f).coerceAtLeast(2f)
    val reach = ring.radius + max(size.height * DOT_RADIUS_SHARE, cell * 2.5f)
    return Rect(ring.cx - reach, ring.cy - reach, ring.cx + reach, ring.cy + reach)
}

