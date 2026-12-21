package de.robinrehbein.punkt.wear

import de.robinrehbein.punkt.game.GamePhase
import org.junit.Assert.assertEquals
import org.junit.Test

class WearCelebrationTest {

    @Test
    fun simultaneousRecordAndTwistUnlockPlaysOnlyNewRecord() {
        val result = resolveWearRunCelebration(
            phase = GamePhase.RUNNING,
            score = 5,
            bestScore = 4,
            recordCelebrated = false,
            lastStage = 0,
            twistUnlockedThisFrame = true
        )
        assertEquals(
            WearCelebrationResolution(
                celebration = WearRunCelebration.NEW_RECORD,
                recordCelebrated = true,
                lastStage = 1
            ),
            result
        )
    }

    @Test
    fun simultaneousRecordAndStageWithoutTwistPlaysOnlyNewRecord() {
        val result = resolveWearRunCelebration(
            phase = GamePhase.RUNNING,
            score = 35,
            bestScore = 34,
            recordCelebrated = false,
            lastStage = 6,
            twistUnlockedThisFrame = false
        )
        assertEquals(
            WearCelebrationResolution(
                celebration = WearRunCelebration.NEW_RECORD,
                recordCelebrated = true,
                lastStage = 7
            ),
            result
        )
    }

    @Test
    fun firstRunCrossingStageFivePlaysUnlockWithoutLiveRecord() {
        val result = resolveWearRunCelebration(
            phase = GamePhase.RUNNING,
            score = 5,
            bestScore = 0,
            recordCelebrated = false,
            lastStage = 0,
            twistUnlockedThisFrame = true
        )
        assertEquals(
            WearCelebrationResolution(
                celebration = WearRunCelebration.UNLOCK,
                recordCelebrated = false,
                lastStage = 1
            ),
            result
        )
    }

    @Test
    fun nonRecordTwistAndStagePlaySingleUnlock() {
        val twistOnly = resolveWearRunCelebration(
            phase = GamePhase.RUNNING,
            score = 5,
            bestScore = 50,
            recordCelebrated = false,
            lastStage = 0,
            twistUnlockedThisFrame = true
        )
        val stageOnly = resolveWearRunCelebration(
            phase = GamePhase.RUNNING,
            score = 35,
            bestScore = 50,
            recordCelebrated = false,
            lastStage = 6,
            twistUnlockedThisFrame = false
        )
        assertEquals(WearCelebrationResolution(WearRunCelebration.UNLOCK, false, 1), twistOnly)
        assertEquals(WearCelebrationResolution(WearRunCelebration.UNLOCK, false, 7), stageOnly)
    }

    @Test
    fun stageAfterLiveRecordStillPlaysUnlock() {
        val result = resolveWearRunCelebration(
            phase = GamePhase.RUNNING,
            score = 40,
            bestScore = 34,
            recordCelebrated = true,
            lastStage = 7,
            twistUnlockedThisFrame = false
        )
        assertEquals(
            WearCelebrationResolution(
                celebration = WearRunCelebration.UNLOCK,
                recordCelebrated = true,
                lastStage = 8
            ),
            result
        )
    }

    @Test
    fun dyingAndOverPreserveStateWhileReadyResets() {
        val dying = resolveWearRunCelebration(
            phase = GamePhase.DYING,
            score = 10,
            bestScore = 5,
            recordCelebrated = true,
            lastStage = 2,
            twistUnlockedThisFrame = true
        )
        val over = resolveWearRunCelebration(
            phase = GamePhase.OVER,
            score = 10,
            bestScore = 5,
            recordCelebrated = true,
            lastStage = 2,
            twistUnlockedThisFrame = false
        )
        val ready = resolveWearRunCelebration(
            phase = GamePhase.READY,
            score = 0,
            bestScore = 5,
            recordCelebrated = true,
            lastStage = 2,
            twistUnlockedThisFrame = true
        )
        assertEquals(WearCelebrationResolution(WearRunCelebration.NONE, true, 2), dying)
        assertEquals(WearCelebrationResolution(WearRunCelebration.NONE, true, 2), over)
        assertEquals(WearCelebrationResolution(WearRunCelebration.NONE, false, 0), ready)
    }
}
