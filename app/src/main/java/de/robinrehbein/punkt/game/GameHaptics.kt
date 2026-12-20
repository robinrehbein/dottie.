package de.robinrehbein.punkt.game

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import de.robinrehbein.punkt.ui.platform.GameFeedback
import java.lang.ref.WeakReference

/**
 * Haptisches Feedback für das Spiel. Jeder Effekt ist bewusst kurz gehalten,
 * damit er das Spielgefühl unterstützt statt zu nerven.
 */
class GameHaptics(context: Context) : GameFeedback {

    private val appContext = context.applicationContext
    private val touchViewRef: WeakReference<View>? = findTouchView(context)?.let(::WeakReference)

    // VibratorManager gibt es erst ab API 31 — auf Android 9-11 (minSdk 28)
    // führt der alte Weg über VIBRATOR_SERVICE. Nullable + as?, damit ein
    // Gerät ganz ohne Vibrator niemals crasht, sondern nur still bleibt.
    // hasVibrator() wird genau einmal gecacht, nicht bei jedem Treffer via Binder.
    private val vibratorCache = CachedVibrator(
        fetch = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE)
                    as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        },
        hasHardware = Vibrator::hasVibrator
    )

    private val scoreEffect: VibrationEffect = VibrationEffect.createOneShot(28, 140)
    private val perfectEffect: VibrationEffect = VibrationEffect.createWaveform(
        longArrayOf(0, 20, 40, 35),
        intArrayOf(0, 120, 0, 220),
        -1
    )
    private val deathEffect: VibrationEffect = VibrationEffect.createWaveform(
        longArrayOf(0, 70, 40, 130),
        intArrayOf(0, 255, 0, 180),
        -1
    )
    private val thudEffect: VibrationEffect = VibrationEffect.createOneShot(50, 90)
    private val unlockEffect: VibrationEffect = VibrationEffect.createWaveform(
        longArrayOf(0, 25, 45, 25, 45, 25, 45, 90),
        intArrayOf(0, 90, 0, 140, 0, 200, 0, 255),
        -1
    )
    private val newRecordEffect: VibrationEffect = VibrationEffect.createWaveform(
        longArrayOf(0, 40, 60, 40, 60, 80),
        intArrayOf(0, 160, 0, 200, 0, 255),
        -1
    )

    /** Kurzer, satter Blip bei einem Treffer in der Zone. */
    override fun score() = vibrate(scoreEffect)

    /** Doppel-Tick für einen perfekten Treffer. */
    override fun perfect() = vibrate(perfectEffect)

    /** Harter Schlag beim Aufprall — der Rage-Moment. */
    override fun death() = vibrate(deathEffect)

    /** Dumpfer Thud, wenn der Punkt nach dem Aus am Boden aufschlägt. */
    override fun thud() = vibrate(thudEffect)

    /** Aufsteigende Fanfare, wenn ein Twist oder eine neue Stufe freigeschaltet wird. */
    override fun unlock() = vibrate(unlockEffect)

    /** Feier-Muster für einen neuen Rekord. */
    override fun newRecord() = vibrate(newRecordEffect)

    /**
     * Kurzer Tick beim Drücken eines Knopfs.
     *
     * Bewusst nicht über den Vibrator wie die Spiel-Muster oben, sondern
     * über `View.performHapticFeedback`: Das folgt der Systemeinstellung
     * für Berührungs-Feedback. Wer sie abschaltet, spürt keinen Tick.
     */
    override fun tap() {
        try {
            touchViewRef?.get()?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        } catch (_: Throwable) {
        }
    }

    // Der Tick braucht eine View. GameHaptics bekommt nur den Context
    // aus LocalContext, das ist die Activity (oder eine Hülle um sie).
    private fun findTouchView(context: Context): View? {
        var c: Context? = context
        var steps = 0
        while (c is ContextWrapper && c !is Activity && steps++ < MAX_CONTEXT_UNWRAP_DEPTH) {
            val next = c.baseContext
            if (next == null || next === c) break
            c = next
        }
        return (c as? Activity)?.window?.decorView
    }

    private companion object {
        const val MAX_CONTEXT_UNWRAP_DEPTH = 32
    }

    private fun vibrate(effect: VibrationEffect) {
        val v = vibratorCache.getOrNull() ?: return
        try {
            v.vibrate(effect)
        } catch (_: Throwable) {
        }
    }
}

/** Lazy, einmalig ausgewerteter Cache für Vibrator-Service und Hardware-Verfügbarkeit. */
internal class CachedVibrator<T : Any>(
    private val fetch: () -> T?,
    private val hasHardware: (T) -> Boolean
) {
    @Volatile
    private var resolved = false
    private var cached: T? = null

    fun getOrNull(): T? {
        if (resolved) return cached
        return synchronized(this) {
            if (resolved) return@synchronized cached
            val candidate = try {
                val v = fetch()
                if (v != null && hasHardware(v)) v else null
            } catch (_: Throwable) {
                null
            }
            cached = candidate
            resolved = true
            candidate
        }
    }
}
