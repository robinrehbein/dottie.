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
}
