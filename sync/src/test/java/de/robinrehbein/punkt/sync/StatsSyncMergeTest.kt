package de.robinrehbein.punkt.sync

import de.robinrehbein.punkt.game.DailyLog
import de.robinrehbein.punkt.game.SeasonProgress
import de.robinrehbein.punkt.game.SyncState
import org.junit.Assert.assertEquals
import org.junit.Test

class StatsSyncMergeTest {

    @Test
    fun emptyIncomingReturnsLocalUnchanged() {
        val local = SyncState(
            bestScore = 12,
            runCount = 5,
            bestPerfectStreak = 3,
            monthsPlayed = 0b0011,
            seasonEarned = 0b0001,
            ownedScenes = setOf("WIESE", "WUESTE"),
            skin = "MINZE",
            skinChangedAt = 10L
        )

        assertEquals(local, mergeIncomingStates(local, emptyList()))
    }

    @Test
    fun multipleIncomingStatesMergeCommutativelyAndIdempotently() {
        val local = SyncState(
            bestScore = 10,
            runCount = 4,
            monthsPlayed = 0b0001,
            seasonEarned = 0b0001,
            ownedScenes = setOf("WIESE"),
            skin = "KLASSIK",
            skinChangedAt = 5L,
            scene = "WIESE",
            sceneChangedAt = 20L,
            sound = "KLASSIK",
            soundChangedAt = 10L
        )
        val peerA = SyncState(
            bestScore = 24,
            runCount = 2,
            monthsPlayed = 0b0010,
            seasonEarned = 0b0100,
            ownedScenes = setOf("WUESTE"),
            skin = "GOLD",
            skinChangedAt = 15L,
            scene = "WUESTE",
            sceneChangedAt = 12L,
            sound = "GLOCKE",
            soundChangedAt = 30L
        )
        val peerB = SyncState(
            bestScore = 18,
            runCount = 9,
            monthsPlayed = 0b1000,
            seasonEarned = 0b0010,
            ownedScenes = setOf("MEER"),
            skin = "LAVA",
            skinChangedAt = 30L,
            scene = "MEER",
            sceneChangedAt = 25L,
            sound = "AMBOSS",
            soundChangedAt = 18L
        )

        val mergedAB = mergeIncomingStates(local, listOf(peerA, peerB))
        val mergedBA = mergeIncomingStates(local, listOf(peerB, peerA))
        val mergedAgain = mergeIncomingStates(mergedAB, listOf(peerA, peerB))

        assertEquals(mergedAB, mergedBA)
        assertEquals(mergedAB, mergedAgain)
        assertEquals(24, mergedAB.bestScore)
        assertEquals(9, mergedAB.runCount)
        assertEquals(0b1011, mergedAB.monthsPlayed)
        assertEquals(0b0111, mergedAB.seasonEarned)
        assertEquals(setOf("WIESE", "WUESTE", "MEER"), mergedAB.ownedScenes)
        assertEquals("LAVA", mergedAB.skin)
        assertEquals(30L, mergedAB.skinChangedAt)
        assertEquals("MEER", mergedAB.scene)
        assertEquals(25L, mergedAB.sceneChangedAt)
        assertEquals("GLOCKE", mergedAB.sound)
        assertEquals(30L, mergedAB.soundChangedAt)
    }

    @Test
    fun sanitizeSyncStateClampsNegativeCountersAndDropsBlankScenes() {
        val corrupted = SyncState(
            bestScore = -10,
            runCount = -3,
            bestPerfectStreak = -2,
            dailyDay = 20_600L,
            dailyBest = -5,
            dailyStreak = 4,
            bestDailyStreak = 2,
            totalScore = -100,
            daysPlayed = -1,
            lastPlayedDay = 20_599L,
            monthsPlayed = 0b0101,
            seasonEarned = 0b0010,
            skin = "GOLD",
            skinChangedAt = 123L,
            scene = "MEER",
            sceneChangedAt = 456L,
            sound = "GLOCKE",
            soundChangedAt = 789L,
            ownedScenes = setOf("WIESE", "", "   ", "MEER"),
            missionsDone = -7
        )

        val cleaned = sanitizeSyncState(corrupted)

        assertEquals(0, cleaned.bestScore)
        assertEquals(0, cleaned.runCount)
        assertEquals(0, cleaned.bestPerfectStreak)
        assertEquals(20_600L, cleaned.dailyDay)
        assertEquals(0, cleaned.dailyBest)
        assertEquals(4, cleaned.dailyStreak)
        assertEquals(4, cleaned.bestDailyStreak)
        assertEquals(0, cleaned.totalScore)
        assertEquals(0, cleaned.daysPlayed)
        assertEquals(20_599L, cleaned.lastPlayedDay)
        assertEquals(0b0101, cleaned.monthsPlayed)
        assertEquals(0b0010, cleaned.seasonEarned)
        assertEquals("GOLD", cleaned.skin)
        assertEquals(123L, cleaned.skinChangedAt)
        assertEquals("MEER", cleaned.scene)
        assertEquals(456L, cleaned.sceneChangedAt)
        assertEquals("GLOCKE", cleaned.sound)
        assertEquals(789L, cleaned.soundChangedAt)
        assertEquals(setOf("WIESE", "MEER"), cleaned.ownedScenes)
        assertEquals(0, cleaned.missionsDone)
    }

    @Test
    fun sanitizeSyncStateClampsNegativeTimestampsDaysAndInvalidMonthBits() {
        val corrupted = SyncState(
            dailyDay = -42L,
            lastPlayedDay = -99L,
            monthsPlayed = 0x1F0005,
            skinChangedAt = -1L,
            sceneChangedAt = -10L,
            soundChangedAt = Long.MIN_VALUE
        )

        val cleaned = sanitizeSyncState(corrupted)

        assertEquals(0L, cleaned.dailyDay)
        assertEquals(0L, cleaned.lastPlayedDay)
        assertEquals(0x005, cleaned.monthsPlayed)
        assertEquals(0L, cleaned.skinChangedAt)
        assertEquals(0L, cleaned.sceneChangedAt)
        assertEquals(0L, cleaned.soundChangedAt)
    }

    @Test
    fun sanitizeSyncStateClampsNegativeSeasonMaskTrimsNamesAndZeroesBlankTimestamps() {
        val local = SyncState(
            seasonEarned = 0b0101,
            skin = "LAVA",
            skinChangedAt = 100L,
            scene = "BERG",
            sceneChangedAt = 200L,
            sound = "ORGEL",
            soundChangedAt = 300L
        )
        val blankPeer = sanitizeSyncState(
            SyncState(
                seasonEarned = -1,
                skin = "   ",
                skinChangedAt = 999L,
                scene = "\t\n",
                sceneChangedAt = 999L,
                sound = " ",
                soundChangedAt = 999L
            )
        )
        assertEquals(0, blankPeer.seasonEarned)
        assertEquals("", blankPeer.skin)
        assertEquals(0L, blankPeer.skinChangedAt)
        assertEquals("", blankPeer.scene)
        assertEquals(0L, blankPeer.sceneChangedAt)
        assertEquals("", blankPeer.sound)
        assertEquals(0L, blankPeer.soundChangedAt)

        val merged = mergeIncomingStates(local, listOf(blankPeer))
        assertEquals(0b0101, merged.seasonEarned)
        assertEquals("LAVA", merged.skin)
        assertEquals(100L, merged.skinChangedAt)
        assertEquals("BERG", merged.scene)
        assertEquals(200L, merged.sceneChangedAt)
        assertEquals("ORGEL", merged.sound)
        assertEquals(300L, merged.soundChangedAt)

        val padded = sanitizeSyncState(
            SyncState(
                seasonEarned = Int.MIN_VALUE,
                skin = " GOLD ",
                skinChangedAt = 50L,
                scene = " MEER ",
                sceneChangedAt = 60L,
                sound = " GLOCKE ",
                soundChangedAt = 70L,
                ownedScenes = setOf(" WIESE ", " ")
            )
        )
        assertEquals(0, padded.seasonEarned)
        assertEquals("GOLD", padded.skin)
        assertEquals(50L, padded.skinChangedAt)
        assertEquals("MEER", padded.scene)
        assertEquals(60L, padded.sceneChangedAt)
        assertEquals("GLOCKE", padded.sound)
        assertEquals(70L, padded.soundChangedAt)
        assertEquals(setOf("WIESE"), padded.ownedScenes)
    }

    @Test
    fun shouldPullSyncMatchesActiveState() {
        assertEquals(true, shouldPullSync(active = true))
        assertEquals(false, shouldPullSync(active = false))
    }

    @Test
    fun futureDailyFromAWrongClockIsDroppedButTheRestIsKept() {
        val today = 20_000L
        val local = SyncState(dailyDay = today, dailyBest = 9, dailyStreak = 5, bestDailyStreak = 5, jokersEarned = 1)
        val fromTheFuture = SyncState(
            bestScore = 77,
            dailyDay = today + 400L,
            dailyBest = 50,
            dailyStreak = 1,
            bestDailyStreak = 8,
            jokersEarned = 2,
            jokerDays = setOf(today - 3L, today + 399L)
        )

        val merged = mergeIncomingStates(local, listOf(fromTheFuture), today)
        assertEquals(today, merged.dailyDay)
        assertEquals(9, merged.dailyBest)
        assertEquals(5, merged.dailyStreak)
        assertEquals(77, merged.bestScore)
        assertEquals(8, merged.bestDailyStreak)
        assertEquals(2, merged.jokersEarned)
        assertEquals(setOf(today - 3L), merged.jokerDays)
    }

    @Test
    fun oneDayAheadIsATimeZoneAndIsAccepted() {
        val today = 20_000L
        val ahead = SyncState(dailyDay = today + 1L, dailyStreak = 6, bestDailyStreak = 6, jokerDays = setOf(today))
        assertEquals(ahead, dropFutureDaily(ahead, today))
        assertEquals(0L, dropFutureDaily(ahead.copy(dailyDay = today + 2L), today).dailyDay)
    }

    @Test
    fun aFutureDailyFallsBackToTheLastPlausibleDayOfTheLog() {
        val today = 20_000L
        val fromTheFuture = SyncState(
            dailyDay = today + 400L,
            dailyBest = 50,
            dailyStreak = 1,
            bestDailyStreak = 8,
            jokerDays = setOf(today - 1L),
            dailyLog = DailyLog(mapOf(today - 2L to 8, today to 1, today + 400L to 1))
        )
        val cleaned = dropFutureDaily(fromTheFuture, today)
        assertEquals(today, cleaned.dailyDay)
        assertEquals("der Tagesbest gehoerte zum falschen Tag", 0, cleaned.dailyBest)
        assertEquals(9, cleaned.dailyStreak)
        assertEquals(setOf(today - 2L, today), cleaned.dailyLog.streaks.keys)
    }

    /** 1. Oktober 2026 als Epoch-Day. */
    private val oct1 = 20_727L

    @Test
    fun futureSeasonWindowFromAWrongClockDoesNotWipeRealProgress() {
        val today = oct1 + 9L
        val local = SyncState(season = SeasonProgress(202_610, 0b1011))
        val fromTheFuture = SyncState(
            bestScore = 77,
            seasonEarned = 0b0100,
            season = SeasonProgress(202_710, 0b11111)
        )

        val merged = mergeIncomingStates(local, listOf(fromTheFuture), today)
        assertEquals(local.season, merged.season)
        assertEquals(77, merged.bestScore)
        assertEquals("nur das mitgeschickte Bit, kein KUERBIS", 0b0100, merged.seasonEarned)
    }

    @Test
    fun futureDaysOfTheCurrentSeasonDoNotCount() {
        val today = oct1 + 2L
        val ahead = SyncState(season = SeasonProgress(202_610, 0b11111, setOf(402, 503)))
        // Der Vierte ist eine Zeitzone, der Fünfte eine falsche Uhr.
        assertEquals(SeasonProgress(202_610, 0b01111, setOf(402)), dropFutureSeason(ahead, today).season)
        assertEquals(ahead, dropFutureSeason(ahead, today + 1L))
        assertEquals(SeasonProgress(), dropFutureSeason(ahead, oct1 - 2L).season)
    }

    @Test
    fun aFutureLastPlayedDayDoesNotStopTheDayCounter() {
        val today = 20_000L
        val local = SyncState(daysPlayed = 4, lastPlayedDay = today)
        val merged = mergeIncomingStates(
            local,
            listOf(SyncState(daysPlayed = 9, lastPlayedDay = today + 400L)),
            today
        )
        assertEquals(today, merged.lastPlayedDay)
        assertEquals(9, merged.daysPlayed)
        assertEquals(
            "ein Tag voraus ist eine Zeitzone",
            today + 1L,
            mergeIncomingStates(local, listOf(SyncState(lastPlayedDay = today + 1L)), today).lastPlayedDay
        )
    }
}
