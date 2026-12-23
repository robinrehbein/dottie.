package de.robinrehbein.punkt.sync

import com.google.android.gms.wearable.DataMap
import de.robinrehbein.punkt.game.SyncState
import org.junit.Assert.assertEquals
import org.junit.Test

/** Das Austauschformat selbst: was geschrieben wird und was beim Lesen ankommt. */
class StatsSyncWireTest {

    private fun write(state: SyncState) = DataMap().also { map ->
        with(StatsSync.Companion) { map.putState(state) }
    }

    private fun read(map: DataMap): SyncState = with(StatsSync.Companion) { map.toState() }

    @Test
    fun jokersSurviveTheRoundTrip() {
        val state = SyncState(
            dailyDay = 12L,
            dailyStreak = 11,
            bestDailyStreak = 11,
            jokersEarned = 3,
            jokerDays = setOf(11L, 4L)
        )
        assertEquals(state, read(write(state)))
    }

    @Test
    fun missingJokerFieldsFromAnOlderPeerChangeNothingLocally() {
        val map = write(SyncState(dailyDay = 12L, dailyStreak = 1, bestDailyStreak = 1))
        map.remove("joker_earned")
        map.remove("joker_days")

        val incoming = read(map)
        assertEquals(0, incoming.jokersEarned)
        assertEquals(emptySet<Long>(), incoming.jokerDays)

        val local = SyncState(dailyDay = 12L, dailyStreak = 1, jokersEarned = 2, jokerDays = setOf(5L))
        val merged = mergeIncomingStates(local, listOf(incoming))
        assertEquals(2, merged.jokersEarned)
        assertEquals(setOf(5L), merged.jokerDays)
    }

    @Test
    fun corruptJokerValuesAreDropped() {
        val map = DataMap().apply {
            putInt("joker_earned", -4)
            putLongArray("joker_days", longArrayOf(-1L, 0L, 7L))
        }
        val incoming = read(map)
        assertEquals(0, incoming.jokersEarned)
        assertEquals(setOf(7L), incoming.jokerDays)
    }
}
