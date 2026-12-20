package de.robinrehbein.punkt.wear

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Haptik zusätzlich zum Sound (WearAudio) — Vibration bleibt das
 * primäre Feedback am Handgelenk, gerade wenn der Ton aus ist
 * (siehe GameHaptics in :app für die Telefon-Entsprechung).
 *
 * minSdk 30 liegt unter API 31 (VibratorManager) — auf API 30 muss der
 * alte Weg über den klassischen Vibrator-Service greifen.
 */
class WearHaptics(context: Context) {

    private val appContext = context.applicationContext

    // Lazy + einmalig gecacht, damit MainActivity.onCreate keinen Binder-Call
    // auslöst und hasVibrator() nicht bei jedem Treffer erneut abfragt.
    private val vibratorCache = CachedWearVibrator(
        fetch = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                    ?.defaultVibrator
            } else {
                appContext.getSystemService(Vibrator::class.java)
            }
        },
        hasHardware = Vibrator::hasVibrator
    )

    private val hitEffect: VibrationEffect = VibrationEffect.createOneShot(20, 120)
    private val perfectHitEffect: VibrationEffect = VibrationEffect.createWaveform(
        longArrayOf(0, 18, 35, 30),
        intArrayOf(0, 140, 0, 220),
        -1
    )
    private val unlockEffect: VibrationEffect = VibrationEffect.createWaveform(
        longArrayOf(0, 25, 60, 25),
        intArrayOf(0, 180, 0, 180),
        -1
    )
    private val newRecordEffect: VibrationEffect = VibrationEffect.createWaveform(
        longArrayOf(0, 20, 50, 25, 50, 40),
        intArrayOf(0, 120, 0, 180, 0, 255),
        -1
    )
    private val thudEffect: VibrationEffect = VibrationEffect.createOneShot(35, 90)
    private val diedEffect: VibrationEffect = VibrationEffect.createOneShot(120, 255)

    /** Kurzer Klick bei einem normalen Treffer. */
    fun hit() = vibrate(hitEffect)

    /** Stärkerer Doppelklick bei einem perfekten Treffer. */
    fun perfectHit() = vibrate(perfectHitEffect)

    /** Freischaltung (Twist, neue Stufe): zwei kurze, gleich starke Stöße. */
    fun unlock() = vibrate(unlockEffect)

    /** Rekord geknackt: drei aufsteigende Stöße. */
    fun newRecord() = vibrate(newRecordEffect)

    /** Aufschlag nach dem Sturz: ein kurzer, dumpfer Stoß. */
    fun thud() = vibrate(thudEffect)

    /** Langes Rumpeln beim Tod. */
    fun died() = vibrate(diedEffect)

    private fun vibrate(effect: VibrationEffect) {
        val v = vibratorCache.getOrNull() ?: return
        try {
            v.vibrate(effect)
        } catch (_: Throwable) {
        }
    }
}

/** Lazy, einmalig ausgewerteter Cache für Vibrator-Service und Hardware-Verfügbarkeit. */
internal class CachedWearVibrator<T : Any>(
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
