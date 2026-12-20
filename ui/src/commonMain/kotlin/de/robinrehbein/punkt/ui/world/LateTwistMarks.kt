package de.robinrehbein.punkt.ui.world

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import de.robinrehbein.punkt.game.BevelPaint
import de.robinrehbein.punkt.game.TrackMark
import de.robinrehbein.punkt.game.TrackMarks
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Die Markierungen der späten Twists auf der Bahn (ab v2.36).
 *
 * Beide Twists ändern etwas, das man sonst im Gefühl hat — das Tempo und
 * die Wende nach dem Treffer. Damit das fair bleibt, steht es VOR dem
 * Treffer auf der Bahn:
 *
 * - **TEMPO**: Die Blöcke im Tempo-Band vor der Zone ([TimingGame.tempoStart]
 *   bis [TimingGame.tempoEnd]) leuchten. Orange mit Pfeil in Laufrichtung
 *   heißt schneller, Eisblau mit Pause-Strichen heißt langsamer.
 * - **SPIEGEL**: Hinter der Zone zeigen [TrackMarks.MIRROR_BLOCKS] helle Blöcke
 *   mit Pfeil weiter in Laufrichtung — der Punkt kehrt nach dem Treffer
 *   nicht um.
 *
 * Welcher Platz welche Markierung trägt, entscheidet [TrackMarks] in
 * `:core` — die Uhr zeichnet aus derselben Quelle. Gezeichnet wird auf den Sandblöcken, im Raster der Bahn: Die Fläche
 * bekommt die Farbe (mit Bevel wie jeder Block), das Zeichen darauf liegt
 * in ganzen Rasterstufen. Kein Block wird gedreht — die Bahn bleibt
 * achsparallel (siehe docs/TODO.md, „Bahn: Blöcke drehen").
 */
/**
 * Die Laufrichtung am Bahnplatz [angle], auf eine von acht Richtungen
 * gerundet: 0 = rechts, 1 = rechts unten, 2 = unten … 7 = rechts oben
 * (Bildschirm, y nach unten).
 */
internal fun travelOctant(angle: Float, direction: Int): Int {
    // Tangente an den Kreis: Ableitung von (cos a, sin a), mal Richtung.
    val tx = -sin(angle) * direction
    val ty = cos(angle) * direction
    val a = atan2(ty, tx)
    val oct = (a / (PI.toFloat() / 4f)).roundToInt()
    return ((oct % 8) + 8) % 8
}

private val StraightArrowCells = listOf(0 to 0, 1 to 1, 0 to 2) // nach rechts
private val DiagonalArrowCells = listOf(0 to 2, 1 to 2, 2 to 2, 2 to 1, 2 to 0) // nach rechts unten

private val ArrowCellsByOctant: Array<List<Pair<Int, Int>>> = Array(8) { octant ->
    var cells = if (octant % 2 == 0) StraightArrowCells else DiagonalArrowCells
    // Je eine Vierteldrehung im Uhrzeigersinn: (x, y) -> (2 - y, x).
    repeat(octant / 2) { cells = cells.map { (x, y) -> (2 - y) to x } }
    cells
}

private val ArrowCellsPackedByOctant: Array<IntArray> = Array(8) { octant ->
    val cells = ArrowCellsByOctant[octant]
    IntArray(cells.size * 2) { idx ->
        val pair = cells[idx / 2]
        if (idx % 2 == 0) pair.first else pair.second
    }
}

/**
 * Pfeilspitze in 3×3 Rasterstufen für eine der acht Richtungen. Die
 * geraden Richtungen sind ein Winkel „>“, die schrägen eine Ecke „┘“.
 */
internal fun arrowCells(octant: Int): List<Pair<Int, Int>> =
    ArrowCellsByOctant[((octant % 8) + 8) % 8]

/** Gepackte (x, y)-Koordinaten von [arrowCells] ohne Pair-Allokation pro Frame. */
internal fun arrowCellsPacked(octant: Int): IntArray =
    ArrowCellsPackedByOctant[((octant % 8) + 8) % 8]

/** Pause-Striche „||“ für langsamer, in 3×3 Rasterstufen. */
private val PauseCellsPacked = intArrayOf(0, 0, 0, 1, 0, 2, 2, 0, 2, 1, 2, 2)

private val OnwardFace = Color(TrackMarks.face(TrackMark.ONWARD))
private val OnwardLight = Color(BevelPaint.light(TrackMarks.face(TrackMark.ONWARD)))
private val OnwardDark = Color(BevelPaint.dark(TrackMarks.face(TrackMark.ONWARD)))
private val FastFace = Color(TrackMarks.face(TrackMark.FAST))
private val FastLight = Color(BevelPaint.light(TrackMarks.face(TrackMark.FAST)))
private val FastDark = Color(BevelPaint.dark(TrackMarks.face(TrackMark.FAST)))
private val SlowFace = Color(TrackMarks.face(TrackMark.SLOW))
private val SlowLight = Color(BevelPaint.light(TrackMarks.face(TrackMark.SLOW)))
private val SlowDark = Color(BevelPaint.dark(TrackMarks.face(TrackMark.SLOW)))

/**
 * Zeichnet die Markierung auf einen Sandblock [b] (siehe [sandBlock]):
 * Fläche in der Farbe der Markierung, darauf das Zeichen in Umrissfarbe.
 */
internal fun DrawScope.drawTrackMark(b: TrackBlock, mark: TrackMark, octant: Int) {
    drawTrackMark(b.faceLeft, b.faceTop, b.inner, b.unit, mark, octant)
}

internal fun DrawScope.drawTrackMark(
    faceLeft: Float,
    faceTop: Float,
    inner: Float,
    unit: Float,
    mark: TrackMark,
    octant: Int
) {
    val face: Color
    val light: Color
    val dark: Color
    when (mark) {
        TrackMark.ONWARD -> {
            face = OnwardFace
            light = OnwardLight
            dark = OnwardDark
        }
        TrackMark.FAST -> {
            face = FastFace
            light = FastLight
            dark = FastDark
        }
        TrackMark.SLOW -> {
            face = SlowFace
            light = SlowLight
            dark = SlowDark
        }
    }
    val e = unit
    bevelRect(face, Offset(faceLeft, faceTop), Size(inner, inner), e, light, dark)
    val packed = if (mark == TrackMark.SLOW) PauseCellsPacked else arrowCellsPacked(octant)
    // Das Zeichen ist drei Stufen breit, die Fläche meist vier: Es rückt
    // eine Stufe in die Richtung, in die es zeigt, damit die Spitze vorn
    // liegt und nichts zwischen zwei Rasterstufen fällt.
    val n = (inner / e).roundToInt()
    val spare = (n - 3).coerceAtLeast(0)
    val dx = if (spare > 0 && (octant == 7 || octant == 0 || octant == 1)) spare else 0
    val dy = if (spare > 0 && octant in 1..3) spare else 0
    val cellSize = Size(e, e)
    var i = 0
    while (i < packed.size) {
        val x = packed[i]
        val y = packed[i + 1]
        drawRect(
            color = OutlineColor,
            topLeft = Offset(faceLeft + (x + dx) * e, faceTop + (y + dy) * e),
            size = cellSize
        )
        i += 2
    }
}
