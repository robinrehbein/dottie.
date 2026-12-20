package de.robinrehbein.punkt.ads

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import de.robinrehbein.punkt.R

/**
 * Liest dynamische Interstitial-Schwellen aus Firebase Remote Config,
 * solange ein Firebase-Projekt in `res/values/analytics.xml` eingetragen
 * ist.
 *
 * Ohne eingetragene Projekt-IDs bleibt die Klasse komplett passiv (kein
 * Firebase-Aufruf) und belässt [InterstitialGate] auf den sicheren
 * Defaults (`6` Tode / `180_000L` ms). Alle SDK-Fehler werden still
 * geloggt, damit Werbung oder Spielstart nie daran hängen bleiben.
 */
class RemoteAdConfig(
    context: Context?,
    private val onConfig: (minDeaths: Int, minIntervalMillis: Long) -> Unit
) {

    private val appContext = context?.applicationContext

    @Volatile
    private var released = false

    /** Wie `GameAnalytics`: nur aktiv, wenn alle drei Ressourcen gefüllt sind. */
    val available: Boolean = appContext != null && listOf(
        R.string.google_app_id,
        R.string.google_api_key,
        R.string.project_id
    ).all { appContext.getString(it).isNotBlank() }

    /** Klartext-Status für die versteckte Diagnose-Zeile. */
    var status by mutableStateOf(if (available) "lädt..." else STATUS_INACTIVE)
        private set

    fun release() {
        released = true
    }

    /**
     * Lädt Remote Config asynchron nach und aktualisiert [InterstitialGate]
     * über [onConfig]. Ohne Firebase-Konfiguration ein No-op.
     */
    fun fetch() {
        if (released) return
        val ctx = appContext
        if (!available || ctx == null) {
            status = STATUS_INACTIVE
            return
        }
        try {
            val rc = FirebaseRemoteConfig.getInstance()
            val mainExecutor = ContextCompat.getMainExecutor(ctx)
            val defaults = mapOf<String, Any>(
                KEY_MIN_DEATHS to DEFAULT_MIN_DEATHS.toLong(),
                KEY_MIN_INTERVAL_SEC to DEFAULT_MIN_INTERVAL_SEC
            )
            rc.setDefaultsAsync(defaults)
                .addOnCompleteListener(mainExecutor) {
                    if (released) return@addOnCompleteListener
                    try {
                        applyFrom(rc)
                        rc.fetchAndActivate().addOnCompleteListener(mainExecutor) { task ->
                            if (released) return@addOnCompleteListener
                            try {
                                applyFrom(rc)
                                status = if (task.isSuccessful) {
                                    "aktiv (aktualisiert)"
                                } else {
                                    "aktiv (Cache/Defaults)"
                                }
                            } catch (t: Throwable) {
                                Log.w(TAG, "Remote Config Aktivierung fehlgeschlagen", t)
                                status = "Fehler (Defaults)"
                            }
                        }
                    } catch (t: Throwable) {
                        Log.w(TAG, "Remote Config Defaults fehlgeschlagen", t)
                        status = "Fehler (Defaults)"
                    }
                }
        } catch (t: Throwable) {
            Log.w(TAG, "Firebase Remote Config nicht verfügbar", t)
            status = "Fehler (Defaults)"
        }
    }

    internal fun applyRawValues(rawMinDeaths: Long, rawMinIntervalSec: Long) {
        if (released) return
        val (deaths, intervalMillis) = clampRemoteAdConfig(rawMinDeaths, rawMinIntervalSec)
        onConfig(deaths, intervalMillis)
    }

    private fun applyFrom(rc: FirebaseRemoteConfig) {
        applyRawValues(rc.getLong(KEY_MIN_DEATHS), rc.getLong(KEY_MIN_INTERVAL_SEC))
    }

    companion object {
        const val KEY_MIN_DEATHS = "interstitial_min_deaths"
        const val KEY_MIN_INTERVAL_SEC = "interstitial_min_interval_sec"
        const val DEFAULT_MIN_DEATHS = InterstitialGate.MIN_DEATHS
        const val DEFAULT_MIN_INTERVAL_SEC = InterstitialGate.MIN_INTERVAL_MILLIS / 1000L
        const val STATUS_INACTIVE = "aus (Defaults)"
        private const val TAG = "RemoteAdConfig"
    }
}

internal fun clampRemoteAdConfig(rawMinDeaths: Long, rawMinIntervalSec: Long): Pair<Int, Long> {
    val deaths = rawMinDeaths.coerceIn(0L, 1000L).toInt()
    val intervalMillis = rawMinIntervalSec.coerceIn(0L, 3600L) * 1000L
    return deaths to intervalMillis
}
