package de.robinrehbein.punkt.ui.platform

/**
 * Reiner Zustands-Koordinator fuer asynchrone Erinnerungs-Aenderungen und
 * Auffrischungen (iOS UserNotifications). Verhindert, dass ein verspaeteter
 * Refresh-Rueckruf eine juengere Anfrage oder deren Warteliste ueberschreibt.
 */
internal class ReminderRefreshCoordinator(
    private val isReminderEnabled: () -> Boolean,
    private val setReminderEnabled: (Boolean) -> Unit,
    private val hasPlayedDailyToday: () -> Boolean,
    private val requestAuth: ((Boolean) -> Unit) -> Unit,
    private val schedule: () -> Unit,
    private val cancel: () -> Unit,
    private val dismissDelivered: () -> Unit
) {
    private var setSeq = 0
    private var refreshSeq = 0
    private var activeSetSeq: Int? = null
    private var refreshInFlight = false
    private val refreshWaiters = mutableListOf<(Boolean) -> Unit>()

    fun set(wanted: Boolean, onResult: (Boolean) -> Unit) {
        val seq = ++setSeq
        refreshSeq++
        refreshWaiters.clear()
        refreshInFlight = false
        if (!wanted) {
            activeSetSeq = null
            cancel()
            onResult(false)
            return
        }
        activeSetSeq = seq
        requestAuth { granted ->
            if (seq != setSeq) return@requestAuth
            activeSetSeq = null
            if (granted) schedule() else cancel()
            onResult(granted)
        }
    }

    fun refresh(onUpdated: (Boolean) -> Unit = {}) {
        if (hasPlayedDailyToday()) {
            dismissDelivered()
        }
        if (activeSetSeq != null) return
        if (!isReminderEnabled()) {
            cancel()
            onUpdated(false)
            return
        }
        refreshWaiters.add(onUpdated)
        if (refreshInFlight) return
        refreshInFlight = true
        val reqId = ++refreshSeq
        val seq = setSeq
        requestAuth { granted ->
            if (reqId != refreshSeq || seq != setSeq) return@requestAuth
            val waiters = refreshWaiters.toList()
            refreshWaiters.clear()
            refreshInFlight = false
            if (!isReminderEnabled()) {
                cancel()
                waiters.forEach { it(false) }
                return@requestAuth
            }
            if (granted) {
                schedule()
            } else {
                cancel()
                setReminderEnabled(false)
            }
            waiters.forEach { it(granted) }
        }
    }
}
