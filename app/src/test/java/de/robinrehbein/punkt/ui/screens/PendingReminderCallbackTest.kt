package de.robinrehbein.punkt.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class PendingReminderCallbackTest {

    @Test
    fun deliversResultOnceAndIgnoresSubsequentCompleteCalls() {
        val holder = PendingReminderCallback()
        val received = mutableListOf<Boolean>()

        holder.set { received.add(it) }
        holder.complete(true)
        holder.complete(false)

        assertEquals(listOf(true), received)
    }

    @Test
    fun clearSuppressesPendingCallback() {
        val holder = PendingReminderCallback()
        val received = mutableListOf<Boolean>()

        holder.set { received.add(it) }
        holder.clear()
        holder.complete(true)

        assertEquals(emptyList<Boolean>(), received)
    }

    @Test
    fun settingAgainReplacesEarlierCallback() {
        val holder = PendingReminderCallback()
        val first = mutableListOf<Boolean>()
        val second = mutableListOf<Boolean>()

        holder.set { first.add(it) }
        holder.set { second.add(it) }
        holder.complete(false)

        assertEquals(emptyList<Boolean>(), first)
        assertEquals(listOf(false), second)
    }
}
