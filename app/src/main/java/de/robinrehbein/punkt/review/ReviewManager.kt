package de.robinrehbein.punkt.review

import android.app.Activity
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.play.core.review.ReviewManagerFactory
import de.robinrehbein.punkt.ui.data.KeyValueStore
import java.lang.ref.WeakReference

/**
 * Dünne Hülle um Google Play In-App Review.
 *
 * Komplett fehlertolerant: Ohne Play-Dienste oder bei Sideload-Builds
 * schlägt `requestReviewFlow()` still fehl, ohne dass das Spiel etwas
 * merkt. Die Regeln, *wann* gefragt werden darf, liegen testbar in
 * [ReviewGate].
 */
class ReviewManager(
    activity: Activity?,
    prefs: KeyValueStore,
    private val onReviewRequested: (trigger: String) -> Unit = {},
    private val gate: ReviewGate = ReviewGate(prefs)
) {

    private val activityRef: WeakReference<Activity>? = activity?.let(::WeakReference)

    @Volatile
    private var released = false

    private var attemptedThisSession = false

    fun release() {
        released = true
        activityRef?.clear()
    }

    private fun liveActivity(): Activity? =
        if (released) null else activityRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }

    internal fun canAttempt(hasLiveActivity: Boolean): Boolean =
        !released && hasLiveActivity && !attemptedThisSession

    /**
     * Prüft nach einem beendeten Lauf, ob eine Bewertungsanfrage fällig
     * ist, und startet bei Erfolg den nativen Play-Review-Flow.
     */
    fun onRunMilestone(
        score: Int,
        newRecord: Boolean,
        dailyStreak: Int,
        runCount: Int
    ) {
        val act = liveActivity() ?: return
        if (!canAttempt(hasLiveActivity = true)) return
        val trigger = gate.evaluate(
            score = score,
            newRecord = newRecord,
            dailyStreak = dailyStreak,
            runCount = runCount
        ) ?: return

        attemptedThisSession = true
        try {
            val appContext = act.applicationContext
            val mainExecutor = ContextCompat.getMainExecutor(appContext)
            val manager = ReviewManagerFactory.create(appContext)
            val request = manager.requestReviewFlow()
            request.addOnCompleteListener(mainExecutor) { task ->
                try {
                    if (!task.isSuccessful) {
                        Log.i(TAG, "Review-Anfrage fehlgeschlagen", task.exception)
                        return@addOnCompleteListener
                    }
                    val currentAct = liveActivity() ?: return@addOnCompleteListener
                    val reviewInfo = task.result ?: return@addOnCompleteListener
                    val flow = manager.launchReviewFlow(currentAct, reviewInfo)
                    flow.addOnSuccessListener(mainExecutor) {
                        if (!released) {
                            gate.markRequested()
                            onReviewRequested(trigger)
                        }
                    }
                    flow.addOnFailureListener(mainExecutor) { error ->
                        Log.i(TAG, "Review-Flow fehlgeschlagen", error)
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "Review-Auswertung fehlgeschlagen", t)
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Review-Start fehlgeschlagen", t)
        }
    }

    private companion object {
        const val TAG = "ReviewManager"
    }
}
