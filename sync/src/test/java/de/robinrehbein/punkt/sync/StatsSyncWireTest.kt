package de.robinrehbein.punkt.sync

import com.google.android.gms.wearable.DataMap
import de.robinrehbein.punkt.game.DailyLog
import de.robinrehbein.punkt.game.SeasonProgress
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

    @Test
    fun dailyLogSurvivesTheRoundTrip() {
        val state = SyncState(
            dailyDay = 20_012L,
            dailyStreak = 11,
            bestDailyStreak = 11,
            dailyLog = DailyLog(mapOf(20_010L to 10, 20_012L to 11))
        )
        assertEquals(state, read(write(state)))
    }

    @Test
    fun missingDailyLogFromAnOlderPeerChangesNothingLocally() {
        val map = write(SyncState(dailyDay = 99L, dailyStreak = 1, bestDailyStreak = 1))
        map.remove("daily_log")
        val incoming = read(map)
        assertEquals(DailyLog(), incoming.dailyLog)

        val local = SyncState(
            dailyDay = 101L, dailyStreak = 2, bestDailyStreak = 2,
            dailyLog = DailyLog(mapOf(100L to 1, 101L to 2))
        )
        assertEquals(local, mergeIncomingStates(local, listOf(incoming), today = 101L))
    }

    @Test
    fun corruptDailyLogEntriesAreDropped() {
        val map = DataMap().apply {
            putLong("daily_day", 50L)
            putInt("daily_streak", 3)
            putString("daily_log", "49:2,x,-1:4,48:0,50:3,51:9")
        }
        // Tag 51 läge nach dem letzten Daily-Tag, das gibt es nicht.
        assertEquals(DailyLog(mapOf(49L to 2, 50L to 3)), read(map).dailyLog)
        assertEquals(DailyLog(), read(DataMap().apply { putString("daily_log", "49:2") }).dailyLog)
    }

    @Test
    fun seasonDaysSurviveTheRoundTrip() {
        val state = SyncState(
            seasonEarned = 0b0010,
            season = SeasonProgress(202_610, 0b10110, setOf(503, 1204))
        )
        assertEquals(state, read(write(state)))
    }

    @Test
    fun missingSeasonFieldsFromAnOlderPeerChangeNothingLocally() {
        val map = write(SyncState(season = SeasonProgress(202_612, 0b1, setOf(503))))
        map.remove("season_window")
        map.remove("season_mask")
        map.remove("season_legacy")

        val incoming = read(map)
        assertEquals(SeasonProgress(), incoming.season)

        val local = SyncState(season = SeasonProgress(202_610, 0b11, setOf(302)))
        assertEquals(local, mergeIncomingStates(local, listOf(incoming)))
    }

    @Test
    fun corruptSeasonValuesAreDropped() {
        fun season(window: Int, mask: Int, vararg legacy: Int) = read(
            DataMap().apply {
                putInt("season_window", window)
                putInt("season_mask", mask)
                putIntegerArrayList("season_legacy", ArrayList(legacy.toList()))
            }
        ).season

        assertEquals("kein Saison-Monat", SeasonProgress(), season(202_613, 0b1))
        assertEquals("negativ heißt nicht alle Tage", SeasonProgress(), season(202_610, -1))
        assertEquals("der 30. Februar", SeasonProgress(202_602, 0b1), season(202_602, (1 shl 29) or 0b1))
        assertEquals(
            SeasonProgress(202_610, 0b1, setOf(503)),
            season(202_610, 0b1, 503, 506, 3205, 0, -503, 500)
        )
    }

    @Test
    fun endgameFieldsSurviveRoundTripAndSanitize() {
        val state = SyncState(
            totalPerfects = 420,
            totalBlindHits = 18,
            dailyRuns = 12,
            trail = "FEUER",
            trailChangedAt = 1234L,
            leaderboardName = "ROBIN_1",
            leaderboardNameChangedAt = 5678L
        )
        assertEquals(state, read(write(state)))

        val map = DataMap().apply {
            putInt("total_perfects", -5)
            putInt("total_blind_hits", -2)
            putInt("daily_runs", -1)
            putString("trail", "  ")
            putLong("trail_changed_at", 99L)
            putString("leaderboard_name", "")
            putLong("leaderboard_name_changed_at", 42L)
        }
        val clean = read(map)
        assertEquals(0, clean.totalPerfects)
        assertEquals(0, clean.totalBlindHits)
        assertEquals(0, clean.dailyRuns)
        assertEquals("", clean.trail)
        assertEquals(0L, clean.trailChangedAt)
        assertEquals("", clean.leaderboardName)
        assertEquals(0L, clean.leaderboardNameChangedAt)
    }

    @Test
    fun missingEndgameFieldsFromOlderPeerKeepLocalValues() {
        val map = write(SyncState(bestScore = 50))
        listOf(
            "total_perfects", "total_blind_hits", "daily_runs",
            "trail", "trail_changed_at", "leaderboard_name", "leaderboard_name_changed_at"
        ).forEach { map.remove(it) }

        val incoming = read(map)
        val local = SyncState(
            bestScore = 40,
            totalPerfects = 90,
            totalBlindHits = 7,
            dailyRuns = 5,
            trail = "STERNE",
            trailChangedAt = 100L,
            leaderboardName = "ALPHA",
            leaderboardNameChangedAt = 200L
        )
        val merged = mergeIncomingStates(local, listOf(incoming))
        assertEquals(50, merged.bestScore)
        assertEquals(90, merged.totalPerfects)
        assertEquals(7, merged.totalBlindHits)
        assertEquals(5, merged.dailyRuns)
        assertEquals("STERNE", merged.trail)
        assertEquals("ALPHA", merged.leaderboardName)
    }
}
