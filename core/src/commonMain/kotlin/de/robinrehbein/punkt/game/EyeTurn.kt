package de.robinrehbein.punkt.game

/**
 * Dotties Blickrichtung: Dreht er um, gleitet das Auge auf die andere
 * Seite, und die Pupille läuft ein Stück voraus. Eine Quelle für Telefon,
 * iPhone und Uhr.
 *
 * Getaktet wird mit der Spieluhr. Die springt beim ersten Treffer auf
 * null — genau in dem Bild, in dem Dottie auch umdreht. Das ist deshalb
 * kein Grund, das Auge zu setzen statt zu bewegen.
 */
class EyeTurn {
    /** 0 = links, 1 = rechts. */
    var value: Float = 1f
        private set
    var pupil: Float = 1f
        private set

    private var started = false
    private var target = 1f
    private var from = 1f
    private var pupilFrom = 1f
    private var turned = TURN_SECONDS
    private var lastElapsed = 0f

    fun reset() {
        started = false
        place(1f)
    }

    /** Ein Bild weiter; mehrfach je Bild ist harmlos. */
    fun update(targetRight: Boolean, elapsed: Float, still: Boolean = false) {
        val next = if (targetRight) 1f else 0f
        val raw = elapsed - lastElapsed
        // Erstes Bild, weniger Bewegung oder lange nicht gezeichnet (NEBEL)
        if (!started || still || !elapsed.isFinite() || raw > MAX_GAP) {
            started = true
            lastElapsed = if (elapsed.isFinite()) elapsed else 0f
            place(next)
            return
        }
        lastElapsed = elapsed
        if (next != target) {
            target = next
            from = value
            pupilFrom = pupil
            turned = 0f
        }
        if (turned >= TURN_SECONDS) return
        turned = (turned + raw.coerceAtLeast(0f)).coerceAtMost(TURN_SECONDS)
        val p = turned / TURN_SECONDS
        value = from + (target - from) * smooth(p)
        pupil = pupilFrom + (target - pupilFrom) * smooth((p * PUPIL_LEAD).coerceAtMost(1f))
    }

    private fun place(side: Float) {
        value = side
        pupil = side
        target = side
        turned = TURN_SECONDS
    }

    /** Weich an und weich aus — ein reines Ausrollen wirkt wie ein Sprung. */
    private fun smooth(p: Float): Float = p * p * (3f - 2f * p)

    companion object {
        /** Sichtbar gleitend, aber fertig, bevor die nächste Zone kommt. */
        const val TURN_SECONDS: Float = 0.2f
        private const val PUPIL_LEAD = 1.35f
        private const val MAX_GAP = 0.25f
    }
}
