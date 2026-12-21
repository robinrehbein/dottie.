package de.robinrehbein.punkt

import de.robinrehbein.punkt.play.Leaderboards
import de.robinrehbein.punkt.play.isGamesAppIdConfigured
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LeaderboardsTest {

    @Test
    fun isGamesAppIdConfiguredRejectsBlankAndZeroPlaceholder() {
        assertFalse(isGamesAppIdConfigured(null))
        assertFalse(isGamesAppIdConfigured(""))
        assertFalse(isGamesAppIdConfigured("   "))
        assertFalse(isGamesAppIdConfigured("0"))
        assertFalse(isGamesAppIdConfigured(" 0 "))
        assertTrue(isGamesAppIdConfigured("1234567890"))
        assertTrue(isGamesAppIdConfigured(" 1234567890 "))
    }

    @Test
    fun leaderboardsWithoutActivityIsSafeNoOp() {
        val leaderboards = Leaderboards(activity = null)
        assertFalse(leaderboards.available)

        leaderboards.connect()
        leaderboards.submitBest(10)
        leaderboards.submitDaily(5)
        leaderboards.show()

        assertFalse(leaderboards.available)
    }

    @Test
    fun releaseClearsAvailabilityAndSuppressesSubsequentAuthUpdates() {
        val leaderboards = Leaderboards(activity = null)
        leaderboards.onAuthenticationResult(true)
        assertTrue(leaderboards.available)

        leaderboards.release()
        assertFalse(leaderboards.available)

        leaderboards.onAuthenticationResult(true)
        assertFalse(leaderboards.available)

        leaderboards.connect()
        leaderboards.submitBest(10)
        leaderboards.submitDaily(5)
        leaderboards.show()
        assertFalse(leaderboards.available)
    }

    @Test
    fun tryBeginShowPreventsConcurrentDuplicateLaunches() {
        val leaderboards = Leaderboards(activity = null)
        assertFalse(leaderboards.tryBeginShow())

        leaderboards.onAuthenticationResult(true)
        assertTrue(leaderboards.tryBeginShow())
        assertFalse(leaderboards.tryBeginShow())

        leaderboards.endShow()
        assertTrue(leaderboards.tryBeginShow())

        leaderboards.release()
        assertFalse(leaderboards.tryBeginShow())
    }
}
