package de.robinrehbein.punkt.wear

import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SkinPaint
import de.robinrehbein.punkt.game.SkinState
import de.robinrehbein.punkt.game.TimingGame

/**
 * Die kurzen Effekte der Spielwelt, wie FxState am Telefon: Blitz und
 * Wackeln beim Tod, der Goldring bei jeder Freischaltung und die Uhr
 * seit dem Tod (für die Bomben-Funken). Reine Zahlen, ohne Compose-State:
 * Gelesen wird beim Zeichnen, und neu gezeichnet wird ohnehin jeden Frame.
 *
 * Die Werte stammen vom Telefon (GameScreen, Timing.kt), damit sich ein
 * Tod auf beiden Geräten gleich anfühlt.
 */
internal enum class WearHitKind { NORMAL, PERFECT, BLIND }

internal class WearHitBurst(
    val angle: Float,
    val kind: WearHitKind,
    val streak: Int = 0
) {
    var age: Float = 0f

    fun duration(): Float = when (kind) {
        WearHitKind.NORMAL -> WearFx.HIT_BURST_SECONDS
        WearHitKind.PERFECT -> WearFx.PERFECT_BURST_SECONDS
        WearHitKind.BLIND -> WearFx.BLIND_BURST_SECONDS
    }
}

internal class WearFx {

    /** Deckkraft des weißen Blitzes, 1 im Todesmoment, fällt mit 3,5/s. */
    var flashAlpha = 0f
        private set

    /** Restzeit des Wackelns nach dem Tod. */
    var shakeTime = 0f
        private set

    /** Restzeit des Goldrings (Twist, Stufe, Rekord), 0 = aus. */
    var celebrateTime = 0f
        private set

    /** Sekunden seit dem Tod, negativ = kein Tod in diesem Lauf. */
    var deathTime = -1f
        private set

    /** Laufende Treffer-Impulse auf der Bahn, aeltestes zuerst. */
    val hitBursts = ArrayList<WearHitBurst>()

    /** Alter des Zonen-Einploppens in Sekunden, negativ = inaktiv. */
    var zoneSpawnAge = -1f
        private set

    /** Weich animierte Himmelsphase (0..6); negativ = beim Zeichnen direkt auf Zielstufe. */
    var skyPhase = -1f
        private set
    private var skyStart = 0f
    private var skyTarget = 0f
    private var skyElapsed = SKY_TRANSITION_SECONDS

    private var sceneryClipPath: Path? = null

    /** Wiederverwendbarer Clip-Pfad fuer WearScenery (lazy, damit JVM-Tests ohne Android-Path laufen). */
    internal fun obtainSceneryClipPath(): Path =
        sceneryClipPath ?: Path().also { sceneryClipPath = it }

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

    private var fogXs = FloatArray(0)
    private var fogYs = FloatArray(0)
    private var fogAngles = FloatArray(0)

    internal fun ensureFogBuffers(size: Int) {
        if (fogXs.size < size) {
            fogXs = FloatArray(size)
            fogYs = FloatArray(size)
            fogAngles = FloatArray(size)
        }
    }

    internal fun fogXBuffer(): FloatArray = fogXs
    internal fun fogYBuffer(): FloatArray = fogYs
    internal fun fogAngleBuffer(): FloatArray = fogAngles

    private var mineXs = FloatArray(0)
    private var mineYs = FloatArray(0)
    private var mineReds = BooleanArray(0)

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

    internal val zoneLeft = FloatArray(WEAR_TRACK_SEGMENTS)
    internal val zoneTop = FloatArray(WEAR_TRACK_SEGMENTS)
    internal val zoneOuter = FloatArray(WEAR_TRACK_SEGMENTS)
    internal val zoneScales = FloatArray(WEAR_TRACK_SEGMENTS)
    internal val zoneCore = BooleanArray(WEAR_TRACK_SEGMENTS)
    internal val zoneMirrored = BooleanArray(WEAR_TRACK_SEGMENTS)
    internal val zoneOrder = IntArray(WEAR_TRACK_SEGMENTS)

    private var cachedBirdSkin: SkinId? = null
    private var cachedBirdFrameKey: Int = Int.MIN_VALUE
    private var cachedBirdShine: Long = 0L
    private val birdCells = LongArray(169)

    /** Gecachtes 13×13-Kugel-Raster des Vogels, geschlüsselt über [SkinPaint.frameKey]. */
    internal fun birdCellsFor(skin: SkinId, state: SkinState, shineArgb: Long): LongArray {
        val frameKey = SkinPaint.frameKey(skin, state)
        if (cachedBirdSkin != skin || cachedBirdFrameKey != frameKey || cachedBirdShine != shineArgb) {
            fillWearKugelBirdCells(birdCells, skin, state, shineArgb)
            cachedBirdSkin = skin
            cachedBirdFrameKey = frameKey
            cachedBirdShine = shineArgb
        }
        return birdCells
    }

    /** Ein Frame von [dt] Sekunden. */
    fun step(dt: Float) {
        if (!dt.isFinite() || dt <= 0f) return
        flashAlpha = (flashAlpha - dt * FLASH_FADE_PER_SECOND).coerceAtLeast(0f)
        shakeTime = (shakeTime - dt).coerceAtLeast(0f)
        celebrateTime = (celebrateTime - dt).coerceAtLeast(0f)
        if (deathTime >= 0f) deathTime += dt
        if (hitBursts.isNotEmpty()) {
            val iterator = hitBursts.iterator()
            while (iterator.hasNext()) {
                val burst = iterator.next()
                burst.age += dt
                if (burst.age >= burst.duration()) iterator.remove()
            }
        }
        if (zoneSpawnAge >= 0f) {
            zoneSpawnAge += dt
            if (zoneSpawnAge >= ZONE_SPAWN_SECONDS) zoneSpawnAge = -1f
        }
    }

    /** Treffer-Impuls an [angle] auf der Bahn (normal, PERFEKT oder BLIND). */
    fun hit(angle: Float, kind: WearHitKind, streak: Int = 0) {
        if (hitBursts.size >= MAX_HIT_BURSTS) hitBursts.removeAt(0)
        hitBursts.add(WearHitBurst(angle = angle, kind = kind, streak = streak.coerceIn(0, 5)))
        zoneSpawnAge = 0f
    }

    /** Tod: Blitz, Wackeln, Feier aus, Todesuhr läuft. */
    fun died() {
        flashAlpha = 1f
        shakeTime = SHAKE_SECONDS
        celebrateTime = 0f
        zoneSpawnAge = -1f
        deathTime = 0f
    }

    /** Freischaltung, neue Stufe oder Rekord im Lauf. */
    fun celebrate() {
        celebrateTime = CELEBRATE_SECONDS
    }

    /** Führt [skyPhase] weich in Richtung [targetStage] (0..6). */
    fun stepSky(targetStage: Int, dt: Float) {
        val target = targetStage.coerceIn(0, 6).toFloat()
        if (skyPhase < 0f) {
            skyPhase = target
            skyStart = target
            skyTarget = target
            skyElapsed = SKY_TRANSITION_SECONDS
            return
        }
        if (target != skyTarget) {
            skyStart = skyPhase
            skyTarget = target
            skyElapsed = 0f
        }
        if (skyPhase != skyTarget) {
            val safeDt = if (dt.isFinite() && dt > 0f) dt else 0f
            skyElapsed = (skyElapsed + safeDt).coerceAtMost(SKY_TRANSITION_SECONDS)
            val p = (skyElapsed / SKY_TRANSITION_SECONDS).coerceIn(0f, 1f)
            val ease = if (p < 0.5f) 4f * p * p * p else 1f - (-2f * p + 2f).let { it * it * it } / 2f
            skyPhase = if (p >= 1f) skyTarget else skyStart + (skyTarget - skyStart) * ease
        }
    }

    /** Animierte Blickrichtung (0 = links, 1 = rechts) inkl. Pupillen-Vorlauf. */
    internal var facingInitialized = false
    internal var facingTarget = 1f
    internal var facingStart = 1f
    internal var facingValue = 1f
    internal var facingPupil = 1f
    internal var facingTurnElapsed = EYE_TURN_SECONDS
    internal var facingLastGameElapsed = -1f

    internal fun updateFacing(targetRight: Boolean, gameElapsed: Float, reducedMotion: Boolean = false) {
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

    /** Neuer Lauf oder App im Hintergrund: alles auf Anfang. */
    fun reset() {
        flashAlpha = 0f
        shakeTime = 0f
        celebrateTime = 0f
        deathTime = -1f
        hitBursts.clear()
        zoneSpawnAge = -1f
        skyPhase = -1f
        skyStart = 0f
        skyTarget = 0f
        skyElapsed = SKY_TRANSITION_SECONDS
        facingInitialized = false
        facingTarget = 1f
        facingStart = 1f
        facingValue = 1f
        facingPupil = 1f
        facingTurnElapsed = EYE_TURN_SECONDS
        facingLastGameElapsed = -1f
        cachedBirdSkin = null
    }

    companion object {
        /** Dauer einer Blickrichtungswende (knackig für hohes Tempo). */
        const val EYE_TURN_SECONDS = 0.11f

        /** Wie am Telefon (CELEBRATE_SECONDS in ui/.../world/Timing.kt). */
        const val CELEBRATE_SECONDS = 1.1f

        /** Wie am Telefon (SKY_TRANSITION_SECONDS in ui/.../world/Timing.kt). */
        const val SKY_TRANSITION_SECONDS = 1.6f

        /** Wie am Telefon (fx.shakeTime = 0.4f beim Tod). */
        const val SHAKE_SECONDS = 0.4f

        /** Wie am Telefon (flashAlpha - dt * 3.5f). */
        const val FLASH_FADE_PER_SECOND = 3.5f

        /**
         * Wackel-Ausschlag je Sekunde Restzeit, als Anteil der Bildgröße.
         * Am Telefon 28 px bei 2400 px Höhe; auf der Uhr dieselbe Relation.
         */
        const val SHAKE_SHARE = 28f / 2400f

        /** Dauer der Bomben-Funken (TRAP_BOOM_SECONDS am Telefon). */
        const val BOOM_SECONDS = 0.45f

        /**
         * Verzögerung der Bomben-Funken nach dem Tod (TRAP_BOOM_DELAY am
         * Telefon): das Ende des Freeze, zugleich mit dem Platzen des Vogels.
         */
        const val BOOM_DELAY = TimingGame.DEATH_FREEZE_SECONDS

        /** Dauer der Treffer-Impulse wie am Telefon (HitFx.kt). */
        const val HIT_BURST_SECONDS = 0.28f
        const val PERFECT_BURST_SECONDS = 0.42f
        const val BLIND_BURST_SECONDS = 0.34f
        const val MAX_HIT_BURSTS = 4
        const val DOT_HIT_PULSE_SECONDS = 0.14f
        const val ZONE_SPAWN_SECONDS = 0.12f

        /** Einplopp-Faktor einer neuen Zielzone (0,78 -> 1,06 -> 1,0) wie am Telefon. */
        fun zoneSpawnScale(age: Float): Float {
            if (!age.isFinite() || age < 0f || age >= ZONE_SPAWN_SECONDS) return 1f
            val q = age / ZONE_SPAWN_SECONDS
            return if (q <= 0.55f) {
                val t = q / 0.55f
                0.78f + (1.06f - 0.78f) * (1f - (1f - t) * (1f - t))
            } else {
                val t = (q - 0.55f) / 0.45f
                1.06f + (1.0f - 1.06f) * t
            }
        }
    }
}
