package de.robinrehbein.punkt.ui.screens

import de.robinrehbein.punkt.game.GamePhase
import kotlin.test.Test
import kotlin.test.assertEquals

class RunCelebrationTest {

    @Test
    fun ersterLaufAufStufeFuenfMitTwistFeiertUnlockOhneLiveRekord() {
        val result = resolveRunCelebration(
            phase = GamePhase.RUNNING,
            score = 5,
            bestScore = 0,
            recordCelebrated = false,
            lastStage = 0,
            twistUnlockedThisFrame = true
        )
        assertEquals(
            RunCelebrationResolution(
                celebration = RunCelebration.UNLOCK,
                recordCelebrated = false,
                lastStage = 1
            ),
            result
        )
    }

    @Test
    fun liveRekordSchlaegtGleichzeitigenTwistUnlock() {
        val result = resolveRunCelebration(
            phase = GamePhase.RUNNING,
            score = 5,
            bestScore = 4,
            recordCelebrated = false,
            lastStage = 0,
            twistUnlockedThisFrame = true
        )
        assertEquals(
            RunCelebrationResolution(
                celebration = RunCelebration.NEW_RECORD,
                recordCelebrated = true,
                lastStage = 1
            ),
            result
        )
    }

    @Test
    fun liveRekordSchlaegtGleichzeitigenStufenwechselOhneTwist() {
        val result = resolveRunCelebration(
            phase = GamePhase.RUNNING,
            score = 35,
            bestScore = 34,
            recordCelebrated = false,
            lastStage = 6,
            twistUnlockedThisFrame = false
        )
        assertEquals(
            RunCelebrationResolution(
                celebration = RunCelebration.NEW_RECORD,
                recordCelebrated = true,
                lastStage = 7
            ),
            result
        )
    }

    @Test
    fun twistUnlockOhneRekordHatVorrangVorStufe() {
        val result = resolveRunCelebration(
            phase = GamePhase.RUNNING,
            score = 5,
            bestScore = 50,
            recordCelebrated = false,
            lastStage = 0,
            twistUnlockedThisFrame = true
        )
        assertEquals(
            RunCelebrationResolution(
                celebration = RunCelebration.UNLOCK,
                recordCelebrated = false,
                lastStage = 1
            ),
            result
        )
    }

    @Test
    fun stufenwechselOhneRekordUndTwistFeiertStufe() {
        val result = resolveRunCelebration(
            phase = GamePhase.RUNNING,
            score = 35,
            bestScore = 50,
            recordCelebrated = false,
            lastStage = 6,
            twistUnlockedThisFrame = false
        )
        assertEquals(
            RunCelebrationResolution(
                celebration = RunCelebration.STAGE,
                recordCelebrated = false,
                lastStage = 7
            ),
            result
        )
    }

    @Test
    fun nachLiveRekordFeiertNaechsteStufeNormalWeiter() {
        val result = resolveRunCelebration(
            phase = GamePhase.RUNNING,
            score = 40,
            bestScore = 34,
            recordCelebrated = true,
            lastStage = 7,
            twistUnlockedThisFrame = false
        )
        assertEquals(
            RunCelebrationResolution(
                celebration = RunCelebration.STAGE,
                recordCelebrated = true,
                lastStage = 8
            ),
            result
        )
    }

    @Test
    fun sterbenUndGameOverErhaltenStatusUndReadySetztZurueck() {
        val dying = resolveRunCelebration(
            phase = GamePhase.DYING,
            score = 10,
            bestScore = 5,
            recordCelebrated = true,
            lastStage = 2,
            twistUnlockedThisFrame = true
        )
        val over = resolveRunCelebration(
            phase = GamePhase.OVER,
            score = 10,
            bestScore = 5,
            recordCelebrated = true,
            lastStage = 2,
            twistUnlockedThisFrame = false
        )
        val ready = resolveRunCelebration(
            phase = GamePhase.READY,
            score = 0,
            bestScore = 5,
            recordCelebrated = true,
            lastStage = 2,
            twistUnlockedThisFrame = true
        )
        assertEquals(RunCelebrationResolution(RunCelebration.NONE, true, 2), dying)
        assertEquals(RunCelebrationResolution(RunCelebration.NONE, true, 2), over)
        assertEquals(RunCelebrationResolution(RunCelebration.NONE, false, 0), ready)
    }
}
