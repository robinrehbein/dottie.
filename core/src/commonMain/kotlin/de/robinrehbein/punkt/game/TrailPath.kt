package de.robinrehbein.punkt.game

import kotlin.math.abs

/**
 * Der Weg, den Dottie zuletzt auf der Bahn geflogen ist — für das
 * Nachbild der Skins TINTE und PHÖNIX ([SkinPaint.hasTrail]).
 *
 * Bis v2.47 wurde es aus der aktuellen Flugrichtung zurückgerechnet.
 * Weil Dottie bei jedem Treffer umdreht, sprang es dabei von einem Bild
 * zum nächsten auf die andere Seite des Vogels — auf ein Stück Bahn, das
 * er nie überflogen hatte. Mit dem Weg faltet es sich stattdessen an der
 * Wende und läuft hinterher.
 *
 * Gemerkt werden nur Wendepunkte und in Abständen Zwischenpunkte, in einem
 * festen Ring: keine Allokation pro Bild.
 */
class TrailPath {

    /** Abgewickelte Winkel (laufen über 2π hinaus weiter). */
    private val points = FloatArray(CAPACITY)
    private var head = -1
    private var count = 0

    fun reset() {
        head = -1
        count = 0
    }

    /** Merkt sich den Bahnwinkel dieses Bildes; mehrfach je Bild ist harmlos. */
    fun record(angle: Float) {
        if (!angle.isFinite()) return
        if (count == 0) {
            push(angle)
            return
        }
        val last = points[head]
        val delta = TimingGame.wrapToPi(angle - last)
        if (abs(delta) > JUMP) {
            // Neuer Lauf oder lange unsichtbar (GEIST): kein geflogener Weg.
            reset()
            push(angle)
            return
        }
        if (delta == 0f) return
        val next = last + delta
        if (count >= 2) {
            val segment = last - points[index(1)]
            // Geradeaus wandert der jüngste Punkt mit, statt neue zu häufen.
            if (segment * delta > 0f && abs(segment) < MIN_SEGMENT) {
                points[head] = next
                return
            }
        }
        push(next)
        if (abs(next) > REBASE) rebase()
    }

    /**
     * Bahnwinkel [distance] (Bogenmaß) zurück auf dem geflogenen Weg. Reicht
     * der Weg nicht so weit, geht es gerade weiter; ohne jeden Weg gegen
     * [direction] — so stimmen auch Standbilder.
     */
    fun angleAt(distance: Float, angle: Float, direction: Int): Float {
        if (count == 0) return angle - direction * distance
        var rest = distance.coerceAtLeast(0f)
        var from = points[head]
        var heading = direction.toFloat()
        for (back in 1 until count) {
            val to = points[index(back)]
            val segment = from - to
            val length = abs(segment)
            if (length > 0f) heading = if (segment > 0f) 1f else -1f
            if (rest <= length) return from - heading * rest
            rest -= length
            from = to
        }
        return from - heading * rest
    }

    private fun index(back: Int): Int = (head - back + CAPACITY) % CAPACITY

    private fun push(value: Float) {
        head = (head + 1) % CAPACITY
        points[head] = value
        if (count < CAPACITY) count++
    }

    /** Hält die abgewickelten Winkel klein, sonst frisst Float die Schritte. */
    private fun rebase() {
        val turns = (points[head] / TWO_PI).toInt() * TWO_PI
        for (i in points.indices) points[i] -= turns
    }

    private companion object {
        const val TWO_PI = 6.2831855f

        /** Mal [MIN_SEGMENT]: über 3 rad Weg, weit mehr als jedes Nachbild. */
        const val CAPACITY = 64
        const val MIN_SEGMENT = 0.05f

        /** Größer als jeder echte Bildschritt, auch bei Rucklern. */
        const val JUMP = 0.7f
        const val REBASE = 60f
    }
}
