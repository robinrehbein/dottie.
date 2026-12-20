package de.robinrehbein.punkt.review

import de.robinrehbein.punkt.ui.data.KeyValueStore

/**
 * Entscheidet ohne Android- oder Play-SDK-Bezug, ob nach einem Lauf um
 * eine Google-Play-Bewertung gebeten werden darf.
 *
 * Warum so streng? Play drosselt In-App-Review-Dialoge ohnehin hart; wenn
 * wir den Platz in Lauf 1 beim ersten Fehlschlag verbrennen, ist die
 * Chance vertan. Gefragt wird deshalb erst nach einem echten Glücksmoment
 * — einem späten Rekord oder einer Daily-Serie — und höchstens dreimal
 * pro Installation mit mindestens 30 Tagen Abstand.
 */
class ReviewGate(
    private val prefs: KeyValueStore,
    private val nowMillis: () -> Long = { System.currentTimeMillis() }
) {

    val requestCount: Int
        get() = prefs.int(KEY_REQUEST_COUNT, 0)

    val lastRequestedAt: Long?
        get() = prefs.long(KEY_LAST_REQUESTED_AT, NEVER).takeIf { it >= 0L }

    /**
     * Prüft, ob die Bedingungen für eine Bewertungsanfrage erfüllt sind,
     * und gibt den Auslösegrund (`"record"` oder `"daily_streak"`) zurück
     * — oder `null`, falls nicht gefragt werden soll.
     */
    fun evaluate(
        score: Int,
        newRecord: Boolean,
        dailyStreak: Int,
        runCount: Int
    ): String? {
        if (requestCount >= MAX_REQUESTS) return null
        val last = lastRequestedAt
        if (last != null) {
            val now = nowMillis()
            val withinCooldown = if (now >= last) {
                now - last < COOLDOWN_MILLIS
            } else {
                last - now < COOLDOWN_MILLIS
            }
            if (withinCooldown) return null
        }
        if (runCount < MIN_RUNS) return null
        return when {
            newRecord && score >= MIN_RECORD_SCORE -> TRIGGER_RECORD
            dailyStreak >= MIN_DAILY_STREAK -> TRIGGER_DAILY_STREAK
            else -> null
        }
    }

    /**
     * Hält fest, dass eine Anfrage gestartet wurde, damit Cooldown und
     * Installations-Obergrenze über App-Neustarts hinweg gelten.
     */
    fun markRequested() {
        prefs.edit {
            putInt(KEY_REQUEST_COUNT, requestCount.coerceAtLeast(0) + 1)
            putLong(KEY_LAST_REQUESTED_AT, nowMillis().coerceAtLeast(0L))
        }
    }

    companion object {
        const val MIN_RUNS = 5
        const val MIN_RECORD_SCORE = 15
        const val MIN_DAILY_STREAK = 2
        const val COOLDOWN_MILLIS = 30L * 24L * 60L * 60L * 1000L
        const val MAX_REQUESTS = 3

        const val TRIGGER_RECORD = "record"
        const val TRIGGER_DAILY_STREAK = "daily_streak"

        private const val KEY_REQUEST_COUNT = "review_request_count"
        private const val KEY_LAST_REQUESTED_AT = "review_last_requested_at"
        private const val NEVER = -1L
    }
}
