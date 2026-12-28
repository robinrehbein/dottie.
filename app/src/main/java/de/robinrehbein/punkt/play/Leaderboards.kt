package de.robinrehbein.punkt.play

import android.app.Activity
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.google.android.gms.games.PlayGames
import com.google.android.gms.games.PlayGamesSdk
import de.robinrehbein.punkt.R
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Duenner Wrapper um Play Games Services v2 (Bestenlisten).
 *
 * Die Integration ist hart feature-geflaggt: Solange in
 * res/values/games.xml die Platzhalter stehen (games_app_id = "0"),
 * wird das SDK nie initialisiert, es gibt keinen Google-Kontakt und
 * [available] bleibt false — die App verhaelt sich exakt wie ohne die
 * Abhaengigkeit. Erst mit echten IDs aus der Play Console (Anleitung
 * in PUBLISHING.md) meldet sich der automatische Games-Sign-in, und
 * Submit/Anzeige werden aktiv.
 */
class Leaderboards(activity: Activity?) {

    private val activityRef = WeakReference(activity)

    @Volatile
    private var released = false

    private val showInFlight = AtomicBoolean(false)

    private val enabled: Boolean =
        isGamesAppIdConfigured(activity?.getString(R.string.games_app_id))

    /** Ob in games.xml eine echte Play-Games-App-ID eingetragen ist. */
    val configured: Boolean get() = enabled

    /** Sign-in erfolgreich — erst dann zeigen wir den RANGLISTE-Button. */
    var available by mutableStateOf(false)
        private set

    /** Diagnosezeile fuer den Einstellungs-Status. */
    var status by mutableStateOf(if (enabled) "prueft..." else "aus (keine ID)")
        private set

    private var sdkInitialized = false

    private fun currentActivity(): Activity? =
        if (released) null else activityRef.get()?.takeIf { !it.isFinishing && !it.isDestroyed }

    internal fun onAuthenticationResult(authenticated: Boolean) {
        if (released) return
        available = authenticated
        status = when {
            !enabled -> "aus (keine ID)"
            authenticated -> "angemeldet"
            else -> "nicht angemeldet"
        }
    }

    internal fun tryBeginShow(): Boolean =
        !released && available && showInFlight.compareAndSet(false, true)

    internal fun endShow() {
        showInFlight.set(false)
    }

    fun release() {
        released = true
        available = false
        endShow()
        activityRef.clear()
    }

    /** Einmal beim Start aufrufen; ohne echte IDs ein No-op. */
    fun connect() {
        val current = currentActivity() ?: return
        if (!enabled) return
        try {
            if (!sdkInitialized) {
                PlayGamesSdk.initialize(current.applicationContext)
                sdkInitialized = true
            }
            refreshAuth()
        } catch (t: Throwable) {
            Log.w(TAG, "Play-Games-Start fehlgeschlagen", t)
            available = false
            status = "fehler: ${t.message ?: t.javaClass.simpleName}"
        }
    }

    /** Prueft den Anmeldestatus erneut (z. B. bei ON_START). */
    fun refreshAuth() {
        val current = currentActivity() ?: return
        if (!enabled || released) return
        try {
            if (!sdkInitialized) {
                PlayGamesSdk.initialize(current.applicationContext)
                sdkInitialized = true
            }
            val mainExecutor = ContextCompat.getMainExecutor(current)
            PlayGames.getGamesSignInClient(current).isAuthenticated
                .addOnCompleteListener(mainExecutor) { task ->
                    if (currentActivity() == null) return@addOnCompleteListener
                    if (task.isSuccessful) {
                        onAuthenticationResult(task.result?.isAuthenticated == true)
                    } else {
                        available = false
                        status = "fehler: ${task.exception?.message ?: "auth"}"
                    }
                }
        } catch (t: Throwable) {
            Log.w(TAG, "Play-Games-Auth-Check fehlgeschlagen", t)
            available = false
            status = "fehler: ${t.message ?: t.javaClass.simpleName}"
        }
    }

    /** Meldet bei Bedarf manuell an, sendet aktuelle Bestwerte und oeffnet die Rangliste. */
    fun signInAndShow(bestScore: Int, dailyBest: Int) {
        val current = currentActivity() ?: return
        if (!enabled || released) return
        if (available) {
            submitBest(bestScore)
            submitDaily(dailyBest)
            show()
            return
        }
        try {
            if (!sdkInitialized) {
                PlayGamesSdk.initialize(current.applicationContext)
                sdkInitialized = true
            }
            val mainExecutor = ContextCompat.getMainExecutor(current)
            PlayGames.getGamesSignInClient(current).signIn()
                .addOnCompleteListener(mainExecutor) { task ->
                    if (currentActivity() == null) return@addOnCompleteListener
                    val ok = task.isSuccessful && task.result?.isAuthenticated == true
                    onAuthenticationResult(ok)
                    if (ok) {
                        submitBest(bestScore)
                        submitDaily(dailyBest)
                        show()
                    } else if (!task.isSuccessful) {
                        status = "fehler: ${task.exception?.message ?: "signIn"}"
                    }
                }
        } catch (t: Throwable) {
            Log.w(TAG, "Play-Games-Anmeldung fehlgeschlagen", t)
            available = false
            status = "fehler: ${t.message ?: t.javaClass.simpleName}"
        }
    }

    /** Bester Lauf (STOPP gesamt). */
    fun submitBest(score: Int) = submit(R.string.leaderboard_rekord_id, score)

    /** Bester Daily-Lauf des Tages. */
    fun submitDaily(score: Int) = submit(R.string.leaderboard_daily_id, score)

    private fun submit(idRes: Int, score: Int) {
        val current = currentActivity() ?: return
        if (!available || score <= 0) return
        val id = current.getString(idRes)
        if (id.isBlank()) return
        try {
            PlayGames.getLeaderboardsClient(current).submitScore(id, score.toLong())
        } catch (t: Throwable) {
            Log.w(TAG, "Leaderboard-Submit fehlgeschlagen", t)
        }
    }

    /** Oeffnet die Play-Games-Bestenlisten-UI. */
    fun show() {
        val current = currentActivity() ?: return
        if (!tryBeginShow()) return
        try {
            val mainExecutor = ContextCompat.getMainExecutor(current)
            PlayGames.getLeaderboardsClient(current).allLeaderboardsIntent
                .addOnSuccessListener(mainExecutor) { intent ->
                    try {
                        val target = currentActivity() ?: return@addOnSuccessListener
                        try {
                            @Suppress("DEPRECATION")
                            target.startActivityForResult(intent, RC_LEADERBOARD)
                        } catch (t: Throwable) {
                            Log.w(TAG, "Leaderboard-Ansicht fehlgeschlagen", t)
                        }
                    } finally {
                        endShow()
                    }
                }
                .addOnFailureListener(mainExecutor) { t ->
                    endShow()
                    Log.w(TAG, "Leaderboard-Intent fehlgeschlagen", t)
                }
                .addOnCanceledListener(mainExecutor) {
                    endShow()
                }
        } catch (t: Throwable) {
            endShow()
            Log.w(TAG, "Leaderboard-Abfrage fehlgeschlagen", t)
        }
    }

    private companion object {
        const val RC_LEADERBOARD = 9004
        const val TAG = "Leaderboards"
    }
}

internal fun isGamesAppIdConfigured(raw: String?): Boolean =
    raw?.trim()?.let { it.isNotEmpty() && it != "0" } == true
