package de.robinrehbein.punkt.wear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WearPatronTest {

    @Test
    fun dispatchRunsBeforeReleaseAndDropsCallbacksAfterRelease() {
        val queued = ArrayDeque<() -> Unit>()
        val gate = MainThreadGate(runOnMain = { queued.addLast(it) })

        var ranBefore = false
        var ranQueuedAfterRelease = false
        var ranAfterRelease = false

        gate.dispatch { ranBefore = true }
        assertEquals(1, queued.size)
        queued.removeFirst().invoke()
        assertTrue(ranBefore)

        gate.dispatch { ranQueuedAfterRelease = true }
        assertEquals(1, queued.size)

        gate.release()
        queued.removeFirst().invoke()
        assertFalse(ranQueuedAfterRelease)

        gate.dispatch { ranAfterRelease = true }
        assertTrue(queued.isEmpty())
        assertFalse(ranAfterRelease)
    }

    @Test
    fun activateReEnablesDispatchAfterRelease() {
        val gate = MainThreadGate(runOnMain = { it() })

        gate.release()
        var ranWhileReleased = false
        gate.dispatch { ranWhileReleased = true }
        assertFalse(ranWhileReleased)

        gate.activate()
        var ranAfterActivate = false
        gate.dispatch { ranAfterActivate = true }
        assertTrue(ranAfterActivate)
    }

    @Test
    fun connectionStateHandlesSetupFailureDisconnectAndRelease() {
        val state = BillingConnectionState()
        assertFalse(state.isConnected)
        assertFalse(state.isConnecting)

        assertEquals(BillingConnectAction.START_NEW, state.requestConnect())
        assertTrue(state.isConnecting)
        assertEquals(BillingConnectAction.NOOP, state.requestConnect())

        state.onSetupFinished(false)
        assertFalse(state.isConnected)
        assertFalse(state.isConnecting)

        assertEquals(BillingConnectAction.START_NEW, state.requestConnect())
        state.onSetupFinished(true)
        assertTrue(state.isConnected)
        assertFalse(state.isConnecting)
        assertEquals(BillingConnectAction.QUERY_EXISTING, state.requestConnect())

        state.onDisconnected()
        assertFalse(state.isConnected)
        assertEquals(BillingConnectAction.START_NEW, state.requestConnect())

        state.onRelease()
        assertFalse(state.isConnected)
        assertFalse(state.isConnecting)
        assertEquals(BillingConnectAction.START_NEW, state.requestConnect())
    }

    @Test
    fun connectionStateReconnectsWhenClientIsNotReady() {
        val state = BillingConnectionState()
        assertEquals(BillingConnectAction.START_NEW, state.requestConnect())
        state.onSetupFinished(true)
        assertTrue(state.isConnected)

        assertEquals(BillingConnectAction.QUERY_EXISTING, state.requestConnect(clientReady = true))
        assertEquals(BillingConnectAction.START_NEW, state.requestConnect(clientReady = false))
        assertFalse(state.isConnected)
        assertTrue(state.isConnecting)
        assertEquals(BillingConnectAction.NOOP, state.requestConnect(clientReady = false))
    }
}
