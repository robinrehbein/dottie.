package de.robinrehbein.punkt.ui.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReminderRefreshCoordinatorTest {

    private class Harness(
        var enabled: Boolean = true,
        var playedToday: Boolean = false
    ) {
        val pendingAuth = ArrayList<(Boolean) -> Unit>()
        var schedules = 0
        var cancels = 0
        var dismissals = 0

        val coordinator = ReminderRefreshCoordinator(
            isReminderEnabled = { enabled },
            setReminderEnabled = { enabled = it },
            hasPlayedDailyToday = { playedToday },
            requestAuth = { cb -> pendingAuth.add(cb) },
            schedule = { schedules++ },
            cancel = { cancels++ },
            dismissDelivered = { dismissals++ }
        )
    }

    @Test
    fun staleRefreshDoesNotClobberNewerRefreshWaiters() {
        val h = Harness(enabled = true)
        val refresh1Results = ArrayList<Boolean>()
        val setResults = ArrayList<Boolean>()
        val refresh2Results = ArrayList<Boolean>()

        h.coordinator.refresh { refresh1Results.add(it) }
        assertEquals(1, h.pendingAuth.size)

        h.coordinator.set(true) { setResults.add(it) }
        assertEquals(2, h.pendingAuth.size)
        h.pendingAuth[1](true)
        assertEquals(listOf(true), setResults)
        assertEquals(1, h.schedules)

        h.coordinator.refresh { refresh2Results.add(it) }
        assertEquals(3, h.pendingAuth.size)

        // Late completion of refresh #1 must not clear refresh #2's waiters or state.
        h.pendingAuth[0](false)
        assertTrue(refresh1Results.isEmpty())
        assertTrue(h.enabled)
        assertEquals(0, h.cancels)
        assertTrue(refresh2Results.isEmpty())

        // Refresh #2 still completes cleanly and delivers true to its waiter.
        h.pendingAuth[2](true)
        assertEquals(listOf(true), refresh2Results)
        assertEquals(2, h.schedules)
        assertTrue(h.enabled)
    }

    @Test
    fun concurrentRefreshesCoalesceIntoSingleAuthRequest() {
        val h = Harness(enabled = true)
        val results = ArrayList<String>()

        h.coordinator.refresh { results.add("a:$it") }
        h.coordinator.refresh { results.add("b:$it") }
        assertEquals(1, h.pendingAuth.size)

        h.pendingAuth[0](true)
        assertEquals(listOf("a:true", "b:true"), results)
        assertEquals(1, h.schedules)
    }

    @Test
    fun revokedAuthorizationDuringRefreshCancelsAndDisables() {
        val h = Harness(enabled = true)
        val results = ArrayList<Boolean>()

        h.coordinator.refresh { results.add(it) }
        h.pendingAuth[0](false)

        assertFalse(h.enabled)
        assertEquals(1, h.cancels)
        assertEquals(0, h.schedules)
        assertEquals(listOf(false), results)
    }

    @Test
    fun setFalseCancelsImmediatelyAndIgnoresStaleSetTrue() {
        val h = Harness(enabled = true)
        val trueResults = ArrayList<Boolean>()
        val falseResults = ArrayList<Boolean>()

        h.coordinator.set(true) { trueResults.add(it) }
        h.coordinator.set(false) { falseResults.add(it) }

        assertEquals(1, h.cancels)
        assertEquals(listOf(false), falseResults)

        h.pendingAuth[0](true)
        assertTrue(trueResults.isEmpty())
        assertEquals(0, h.schedules)
    }

    @Test
    fun refreshDismissesDeliveredNotificationWhenDailyPlayedToday() {
        val h = Harness(enabled = false, playedToday = true)
        val results = ArrayList<Boolean>()

        h.coordinator.refresh { results.add(it) }

        assertEquals(1, h.dismissals)
        assertEquals(1, h.cancels)
        assertEquals(listOf(false), results)
        assertTrue(h.pendingAuth.isEmpty())
    }

    @Test
    fun externalDisableDuringInFlightRefreshCancelsAndNotifiesFalse() {
        val h = Harness(enabled = true)
        val results = ArrayList<Boolean>()

        h.coordinator.refresh { results.add(it) }
        h.enabled = false
        h.pendingAuth[0](true)

        assertEquals(1, h.cancels)
        assertEquals(0, h.schedules)
        assertEquals(listOf(false), results)
    }

    @Test
    fun refreshProceedsAfterSetFalseSupersedesInFlightSetTrue() {
        val h = Harness(enabled = false)
        val setResults = ArrayList<Boolean>()
        val refreshResults = ArrayList<Boolean>()

        h.coordinator.set(true) { setResults.add(it) }
        assertEquals(1, h.pendingAuth.size)

        h.coordinator.set(false) { setResults.add(it) }
        assertEquals(1, h.cancels)
        assertEquals(listOf(false), setResults)

        h.coordinator.refresh { refreshResults.add(it) }
        assertEquals(listOf(false), refreshResults)
        assertEquals(2, h.cancels)

        // Late completion of stale set(true) must not schedule or invoke callback.
        h.pendingAuth[0](true)
        assertEquals(listOf(false), setResults)
        assertEquals(0, h.schedules)
    }

    @Test
    fun refreshProceedsAfterNewerSetTrueCompletesBeforeStaleSetTrue() {
        val h = Harness(enabled = true)
        val set1Results = ArrayList<Boolean>()
        val set2Results = ArrayList<Boolean>()
        val refreshResults = ArrayList<Boolean>()

        h.coordinator.set(true) { set1Results.add(it) }
        h.coordinator.set(true) { set2Results.add(it) }
        assertEquals(2, h.pendingAuth.size)

        h.pendingAuth[1](true)
        assertEquals(listOf(true), set2Results)
        assertEquals(1, h.schedules)

        h.coordinator.refresh { refreshResults.add(it) }
        assertEquals(3, h.pendingAuth.size)

        h.pendingAuth[2](true)
        assertEquals(listOf(true), refreshResults)
        assertEquals(2, h.schedules)

        // Late stale set(true) #1 must be ignored completely.
        h.pendingAuth[0](false)
        assertTrue(set1Results.isEmpty())
        assertTrue(h.enabled)
        assertEquals(0, h.cancels)
    }
}
