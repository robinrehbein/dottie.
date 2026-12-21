package de.robinrehbein.punkt.ui.screens

import de.robinrehbein.punkt.game.GamePhase
import kotlin.test.Test
import kotlin.test.assertEquals

class SyncRecordReconciliationTest {

    @Test
    fun runningKeepsCelebratedWhenSyncedBestStillBelowRunScore() {
        val result = reconcileRecordStateOnSync(
            phase = GamePhase.RUNNING,
            runScore = 15,
            previousBestScore = 10,
            syncedBestScore = 14,
            recordCelebrated = true,
            isNewRecord = false,
            newMedalThisRun = false
        )
        assertEquals(
            SyncedRecordReconciliation(
                recordCelebrated = true,
                isNewRecord = false,
                newMedalThisRun = false,
                recomputeTaunt = false
            ),
            result
        )
    }

    @Test
    fun runningResetsCelebratedWhenSyncedBestReachesOrExceedsRunScore() {
        val result = reconcileRecordStateOnSync(
            phase = GamePhase.RUNNING,
            runScore = 15,
            previousBestScore = 10,
            syncedBestScore = 15,
            recordCelebrated = true,
            isNewRecord = false,
            newMedalThisRun = false
        )
        assertEquals(
            SyncedRecordReconciliation(
                recordCelebrated = false,
                isNewRecord = false,
                newMedalThisRun = false,
                recomputeTaunt = false
            ),
            result
        )
    }

    @Test
    fun dyingWithEqualBestPreservesCelebratedAndRecordFlags() {
        val result = reconcileRecordStateOnSync(
            phase = GamePhase.DYING,
            runScore = 15,
            previousBestScore = 15,
            syncedBestScore = 15,
            recordCelebrated = true,
            isNewRecord = true,
            newMedalThisRun = true
        )
        assertEquals(
            SyncedRecordReconciliation(
                recordCelebrated = true,
                isNewRecord = true,
                newMedalThisRun = true,
                recomputeTaunt = false
            ),
            result
        )
    }

    @Test
    fun dyingFirstEverRunPreservesUncelebratedSoSettledJinglePlaysOnce() {
        val result = reconcileRecordStateOnSync(
            phase = GamePhase.DYING,
            runScore = 15,
            previousBestScore = 15,
            syncedBestScore = 15,
            recordCelebrated = false,
            isNewRecord = true,
            newMedalThisRun = true
        )
        assertEquals(
            SyncedRecordReconciliation(
                recordCelebrated = false,
                isNewRecord = true,
                newMedalThisRun = true,
                recomputeTaunt = false
            ),
            result
        )
    }

    @Test
    fun dyingSupersededByHigherSyncedBestClearsRecordAndMedalFlags() {
        val result = reconcileRecordStateOnSync(
            phase = GamePhase.DYING,
            runScore = 15,
            previousBestScore = 15,
            syncedBestScore = 20,
            recordCelebrated = true,
            isNewRecord = true,
            newMedalThisRun = true
        )
        assertEquals(
            SyncedRecordReconciliation(
                recordCelebrated = true,
                isNewRecord = false,
                newMedalThisRun = false,
                recomputeTaunt = true
            ),
            result
        )
    }

    @Test
    fun overSupersededRecordClearsFlagsAndRequestsTauntRecompute() {
        val result = reconcileRecordStateOnSync(
            phase = GamePhase.OVER,
            runScore = 15,
            previousBestScore = 15,
            syncedBestScore = 20,
            recordCelebrated = true,
            isNewRecord = true,
            newMedalThisRun = true
        )
        assertEquals(
            SyncedRecordReconciliation(
                recordCelebrated = true,
                isNewRecord = false,
                newMedalThisRun = false,
                recomputeTaunt = true
            ),
            result
        )
    }

    @Test
    fun overNonRecordRecomputesTauntOnlyWhenBestIncreased() {
        val grown = reconcileRecordStateOnSync(
            phase = GamePhase.OVER,
            runScore = 15,
            previousBestScore = 18,
            syncedBestScore = 25,
            recordCelebrated = false,
            isNewRecord = false,
            newMedalThisRun = false
        )
        assertEquals(
            SyncedRecordReconciliation(
                recordCelebrated = false,
                isNewRecord = false,
                newMedalThisRun = false,
                recomputeTaunt = true
            ),
            grown
        )

        val unchanged = reconcileRecordStateOnSync(
            phase = GamePhase.OVER,
            runScore = 15,
            previousBestScore = 18,
            syncedBestScore = 18,
            recordCelebrated = false,
            isNewRecord = false,
            newMedalThisRun = false
        )
        assertEquals(
            SyncedRecordReconciliation(
                recordCelebrated = false,
                isNewRecord = false,
                newMedalThisRun = false,
                recomputeTaunt = false
            ),
            unchanged
        )
    }

    @Test
    fun readyResetsAllRecordFlags() {
        val result = reconcileRecordStateOnSync(
            phase = GamePhase.READY,
            runScore = 15,
            previousBestScore = 15,
            syncedBestScore = 20,
            recordCelebrated = true,
            isNewRecord = true,
            newMedalThisRun = true
        )
        assertEquals(
            SyncedRecordReconciliation(
                recordCelebrated = false,
                isNewRecord = false,
                newMedalThisRun = false,
                recomputeTaunt = false
            ),
            result
        )
    }
}
