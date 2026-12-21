package de.robinrehbein.punkt

import de.robinrehbein.punkt.ads.RemoteAdConfig
import de.robinrehbein.punkt.ads.clampRemoteAdConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteAdConfigTest {

    @Test
    fun withoutContextIsInactiveNoOp() {
        var called = false
        val config = RemoteAdConfig(context = null) { _, _ -> called = true }

        assertFalse(config.available)
        assertEquals(RemoteAdConfig.STATUS_INACTIVE, config.status)

        config.fetch()

        assertFalse(called)
        assertEquals(RemoteAdConfig.STATUS_INACTIVE, config.status)
    }

    @Test
    fun clampRemoteAdConfigEnforcesBounds() {
        assertEquals(0 to 0L, clampRemoteAdConfig(-5L, -10L))
        assertEquals(7 to 120_000L, clampRemoteAdConfig(7L, 120L))
        assertEquals(1000 to 3_600_000L, clampRemoteAdConfig(9_999L, 99_999L))
    }

    @Test
    fun applyRawValuesRunsBeforeReleaseAndSuppressesAfterRelease() {
        val received = mutableListOf<Pair<Int, Long>>()
        val config = RemoteAdConfig(context = null) { deaths, intervalMillis ->
            received += deaths to intervalMillis
        }

        config.applyRawValues(5L, 90L)
        assertEquals(listOf(5 to 90_000L), received)

        config.release()
        config.applyRawValues(8L, 180L)
        assertEquals(1, received.size)
        assertTrue(received.single() == 5 to 90_000L)
    }
}
