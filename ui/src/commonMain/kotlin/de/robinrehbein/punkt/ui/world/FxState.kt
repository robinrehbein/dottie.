package de.robinrehbein.punkt.ui.world

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.Stroke
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SkinPaint
import de.robinrehbein.punkt.game.SkinState

/**
 * Nicht-Compose-State fuer Effekte, wird pro Frame im Canvas gelesen.
 *
 * Bewusst eine schlichte Klasse mit `var`s statt Compose-State: Diese
 * Werte aendern sich in jedem Frame, und jede Aenderung wuerde sonst eine
 * Neuzusammensetzung ausloesen — fuer etwas, das ohnehin nur der Canvas
 * liest.
 */
class FxState {
    /**
     * Weniger Bewegung (Systemeinstellung)? Kein Effekt, sondern
     * Einstellung wie [trainingWheels]: [reset] lässt sie stehen. Nur die
     * Zeichnung fragt danach — Uhren und Physik laufen gleich weiter.
     */
    var reducedMotion = false

    var flashAlpha = 0f
    // == AP-11 todesursache ==
    // == /AP-11 ==
    var shakeTime = 0f
    // == AP-12 bomben ==
    // == /AP-12 ==

    /** Restzeit der Freischalt-Zelebration (goldener Ring + Schimmer). */
    var celebrateTime = 0f
    // == AP-22 start ==

    /**
     * Stützräder an (Hand, Leuchten, Plan 8.6 #2)? Kein Effekt, sondern
     * Einstellung aus GameScreen: [reset] lässt ihn stehen.
     */
    var trainingWheels = false

    /** Restzeit von „NOCH NICHT“ nach einem Tap daneben in READY. */
    var notYetTime = 0f

    /** Drückt die Hand gerade (Punkt im Grün)? */
    var handPressed = false

    /** Sekunden seit dem Echo an der Fingerspitze, negativ = keins. */
    var handEchoTime = -1f

    /** Die laufenden Tipp-Echos, ältestes zuerst. */
    val tapEchoes = ArrayList<TapEcho>()

    /** Wiederverwendetes Paint für den Nachtschleier — keine Allokation pro Frame. */
    internal val veilPaint = Paint()
    internal val worldFrame = WorldFrame()
    private var hasVeilColor = false
    private var cachedVeilColor = Color.Unspecified
    private var cachedVeilBounds: Rect? = null

    internal fun veilPaintFor(mod: Color): Paint {
        if (!hasVeilColor || cachedVeilColor != mod) {
            cachedVeilColor = mod
            hasVeilColor = true
            veilPaint.colorFilter = ColorFilter.tint(mod, BlendMode.Modulate)
        }
        return veilPaint
    }

    internal fun veilBoundsFor(left: Float, top: Float, right: Float, bottom: Float): Rect {
        val current = cachedVeilBounds
        if (current != null &&
            current.left == left &&
            current.top == top &&
            current.right == right &&
            current.bottom == bottom
        ) {
            return current
        }
        return Rect(left, top, right, bottom).also { cachedVeilBounds = it }
    }

    private var cachedStrokeWidth = -1f
    private var cachedStroke: Stroke? = null

    internal fun strokeFor(width: Float): Stroke {
        val current = cachedStroke
        if (current != null && cachedStrokeWidth == width) return current
        return Stroke(width = width).also {
            cachedStrokeWidth = width
            cachedStroke = it
        }
    }

    private var cachedBirdSkin: SkinId? = null
    private var cachedBirdFrameKey: Int = Int.MIN_VALUE
    private var cachedBirdShine: Long = 0L
    private val birdCells = LongArray(169)

    /** Gecachtes 13×13-Kugel-Raster des Vogels, geschlüsselt über [SkinPaint.frameKey]. */
    internal fun birdCellsFor(skin: SkinId, state: SkinState, shineArgb: Long): LongArray {
        val frameKey = SkinPaint.frameKey(skin, state)
        if (cachedBirdSkin != skin || cachedBirdFrameKey != frameKey || cachedBirdShine != shineArgb) {
            fillKugelBirdCells(birdCells, skin, state, shineArgb)
            cachedBirdSkin = skin
            cachedBirdFrameKey = frameKey
            cachedBirdShine = shineArgb
        }
        return birdCells
    }

    /** Die laufenden Treffer-Impulse auf der Bahn, ältestes zuerst. */
    val hitBursts = ArrayList<HitBurst>()

    /** Alter des aktuellen Zonen-Einploppens in Sekunden, negativ = inaktiv. */
    var zoneSpawnAge = -1f

    /** Alter der Staubwolke beim Boden-Aufprall nach Mario-Tod, negativ = inaktiv. */
    var thudPuffAge = -1f
    var thudPuffAngle = 0f
    // == /AP-22 ==

    /** Sekunden seit dem Tod (Mario-Huepfer), negativ = kein Tod aktiv. */
    var deathTime = -1f

    /**
     * Weich animierte Himmelsphase (0..6); negativ = noch nicht
     * initialisiert (springt beim Zeichnen direkt auf die Zielstufe,
     * wichtig für Standbilder und Tests ohne Game-Loop).
     */
    var skyPhase = -1f
    var skyStart = 0f
    var skyTarget = 0f
    var skyElapsed = SKY_TRANSITION_SECONDS
    // == AP-23 nebel ==

    /**
     * Wölkchen beim Ein- und Austritt in den Nebel (siehe trackFog):
     * Sekunden seit dem Wechsel (negativ = keins) und Bahnwinkel des Punkts.
     */
    var fogInTime = -1f
    var fogInAngle = 0f
    var fogOutTime = -1f
    var fogOutAngle = 0f

    /** War der Punkt im letzten Frame im Nebel? 1 = ja, 0 = nein, -1 = unbekannt. */
    var fogWasIn = -1

    /** Animierte Blickrichtung (0 = links, 1 = rechts) inkl. Pupillen-Vorlauf. */
    internal var facingInitialized = false
    internal var facingTarget = 1f
    internal var facingStart = 1f
    internal var facingValue = 1f
    internal var facingPupil = 1f
    internal var facingTurnElapsed = EYE_TURN_SECONDS
    internal var facingLastGameElapsed = -1f

    internal fun updateFacing(targetRight: Boolean, gameElapsed: Float) {
        val target = if (targetRight) 1f else 0f
        val jump = !facingInitialized ||
            reducedMotion ||
            !gameElapsed.isFinite() ||
            gameElapsed < facingLastGameElapsed ||
            gameElapsed - facingLastGameElapsed > 0.25f
        if (jump) {
            facingValue = target
            facingPupil = target
            facingStart = target
            facingTarget = target
            facingTurnElapsed = EYE_TURN_SECONDS
            facingInitialized = true
            facingLastGameElapsed = gameElapsed
            return
        }
        val dt = (gameElapsed - facingLastGameElapsed).coerceAtLeast(0f)
        facingLastGameElapsed = gameElapsed
        if (target != facingTarget) {
            facingStart = facingValue
            facingTarget = target
            facingTurnElapsed = 0f
        }
        if (facingTurnElapsed < EYE_TURN_SECONDS) {
            facingTurnElapsed = (facingTurnElapsed + dt).coerceAtMost(EYE_TURN_SECONDS)
            val p = (facingTurnElapsed / EYE_TURN_SECONDS).coerceIn(0f, 1f)
            val eyeEase = 1f - (1f - p) * (1f - p) * (1f - p)
            val pp = (p * 1.38f).coerceIn(0f, 1f)
            val pupilEase = 1f - (1f - pp) * (1f - pp)
            facingValue = facingStart + (facingTarget - facingStart) * eyeEase
            facingPupil = facingStart + (facingTarget - facingStart) * pupilEase
        } else {
            facingValue = facingTarget
            facingPupil = facingTarget
        }
    }

    private var fogCircleX = FloatArray(0)
    private var fogCircleY = FloatArray(0)
    private var fogCircleR2 = FloatArray(0)
    private var fogMask = BooleanArray(0)
    private var fogPlacedCols = IntArray(32)
    private var fogPlacedRows = IntArray(32)

    private var mineXs = FloatArray(0)
    private var mineYs = FloatArray(0)
    private var mineReds = BooleanArray(0)
    private var trapChainSlots = FloatArray(0)
    internal var trapMinePx: Int = 0
    internal var trapMineRedPx: Int = 0

    internal fun ensureMineBuffers(size: Int) {
        if (mineXs.size < size) {
            mineXs = FloatArray(size)
            mineYs = FloatArray(size)
            mineReds = BooleanArray(size)
        }
    }

    internal fun mineXBuffer(): FloatArray = mineXs
    internal fun mineYBuffer(): FloatArray = mineYs
    internal fun mineRedBuffer(): BooleanArray = mineReds

    internal fun ensureTrapChainBuffer(size: Int) {
        if (trapChainSlots.size < size) {
            trapChainSlots = FloatArray(size)
        }
    }

    internal fun trapChainSlotBuffer(): FloatArray = trapChainSlots

    internal val zoneLeft = FloatArray(TRACK_SEGMENTS)
    internal val zoneTop = FloatArray(TRACK_SEGMENTS)
    internal val zoneOuter = FloatArray(TRACK_SEGMENTS)
    internal val zoneScales = FloatArray(TRACK_SEGMENTS)
    internal val zoneCore = BooleanArray(TRACK_SEGMENTS)
    internal val zoneMirrored = BooleanArray(TRACK_SEGMENTS)
    internal val zoneOrder = IntArray(TRACK_SEGMENTS)

    internal fun ensureFogCircleBuffers(capacity: Int) {
        if (fogCircleX.size < capacity) {
            fogCircleX = FloatArray(capacity)
            fogCircleY = FloatArray(capacity)
            fogCircleR2 = FloatArray(capacity)
        }
    }

    internal fun fogCircleXBuffer(): FloatArray = fogCircleX
    internal fun fogCircleYBuffer(): FloatArray = fogCircleY
    internal fun fogCircleR2Buffer(): FloatArray = fogCircleR2

    internal fun obtainFogMask(size: Int): BooleanArray {
        val current = fogMask
        val mask = if (current.size < size) BooleanArray(size).also { fogMask = it } else current
        mask.fill(false, 0, size)
        return mask
    }

    internal fun obtainFogPlacedCols(minCapacity: Int): IntArray {
        if (fogPlacedCols.size < minCapacity) {
            fogPlacedCols = fogPlacedCols.copyOf(maxOf(minCapacity, fogPlacedCols.size * 2))
        }
        return fogPlacedCols
    }

    internal fun obtainFogPlacedRows(minCapacity: Int): IntArray {
        if (fogPlacedRows.size < minCapacity) {
            fogPlacedRows = fogPlacedRows.copyOf(maxOf(minCapacity, fogPlacedRows.size * 2))
        }
        return fogPlacedRows
    }

    internal fun growFogPlacedBuffers(count: Int) {
        val newSize = maxOf(count + 1, fogPlacedCols.size * 2)
        fogPlacedCols = fogPlacedCols.copyOf(newSize)
        fogPlacedRows = fogPlacedRows.copyOf(newSize)
    }
    // == /AP-23 ==

    /**
     * Alle Effekte auf den Ruhezustand — noetig ueberall dort, wo ein Lauf
     * endet, ohne dass gleich der naechste startet (Rueckkehr ins Menue).
     * Vor allem [deathTime]: Bliebe der Sturz aktiv, waere der Vogel im
     * READY-Bild laengst unten aus dem Kader gefallen und unsichtbar.
     */
    fun reset() {
        flashAlpha = 0f
        // == AP-11 todesursache ==
        // == /AP-11 ==
        shakeTime = 0f
        // == AP-12 bomben ==
        // == /AP-12 ==
        celebrateTime = 0f
        // == AP-22 start ==
        notYetTime = 0f
        handPressed = false
        handEchoTime = -1f
        tapEchoes.clear()
        hitBursts.clear()
        zoneSpawnAge = -1f
        thudPuffAge = -1f
        thudPuffAngle = 0f
        // == /AP-22 ==
        deathTime = -1f
        skyPhase = -1f
        skyStart = 0f
        skyTarget = 0f
        skyElapsed = SKY_TRANSITION_SECONDS
        // == AP-23 nebel ==
        fogInTime = -1f
        fogOutTime = -1f
        fogWasIn = -1
        facingInitialized = false
        facingTarget = 1f
        facingStart = 1f
        facingValue = 1f
        facingPupil = 1f
        facingTurnElapsed = EYE_TURN_SECONDS
        facingLastGameElapsed = -1f
        cachedBirdSkin = null
        // == /AP-23 ==
    }

    companion object {
        /** Dauer einer Blickrichtungswende (knackig für hohes Tempo). */
        const val EYE_TURN_SECONDS = 0.11f
    }
}
