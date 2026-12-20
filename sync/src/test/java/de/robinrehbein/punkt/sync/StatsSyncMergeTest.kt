package de.robinrehbein.punkt.sync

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
}
