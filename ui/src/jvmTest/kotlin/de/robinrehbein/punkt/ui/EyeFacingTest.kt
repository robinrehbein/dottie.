package de.robinrehbein.punkt.ui

import de.robinrehbein.punkt.ui.world.FxState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EyeFacingTest {

    @Test
    fun snapsOnFirstFrameAndResetsCleanly() {
        val fx = FxState()
        assertFalse(fx.facingInitialized)

        fx.updateFacing(targetRight = false, gameElapsed = 1.0f)
        assertTrue(fx.facingInitialized)
        assertEquals(0f, fx.facingValue)
        assertEquals(0f, fx.facingPupil)

        fx.reset()
        assertFalse(fx.facingInitialized)
        assertEquals(1f, fx.facingValue)
        assertEquals(1f, fx.facingPupil)
    }

    @Test
    fun animatesSmoothlyWithPupilLeadOnReversal() {
        val fx = FxState()
        fx.updateFacing(targetRight = false, gameElapsed = 1.00f)
        assertEquals(0f, fx.facingValue)

        // Reverse rightwards
        fx.updateFacing(targetRight = true, gameElapsed = 1.016f)
        fx.updateFacing(targetRight = true, gameElapsed = 1.040f)
        assertTrue(fx.facingValue > 0f && fx.facingValue < 1f, "Expected mid-turn eye, got ${fx.facingValue}")
        assertTrue(fx.facingPupil > fx.facingValue, "Expected pupil to lead eye (${fx.facingPupil} vs ${fx.facingValue})")

        // Completes cleanly at >= 110ms
        fx.updateFacing(targetRight = true, gameElapsed = 1.13f)
        assertEquals(1f, fx.facingValue)
        assertEquals(1f, fx.facingPupil)

        // Reverse leftwards: pupil leads downwards too
        fx.updateFacing(targetRight = false, gameElapsed = 1.146f)
        fx.updateFacing(targetRight = false, gameElapsed = 1.170f)
        assertTrue(fx.facingValue > 0f && fx.facingValue < 1f)
        assertTrue(fx.facingPupil < fx.facingValue, "Expected pupil to lead leftwards (${fx.facingPupil} vs ${fx.facingValue})")
    }

    @Test
    fun snapsImmediatelyWhenReducedMotionIsEnabled() {
        val fx = FxState().apply { reducedMotion = true }
        fx.updateFacing(targetRight = false, gameElapsed = 1.00f)
        fx.updateFacing(targetRight = true, gameElapsed = 1.02f)
        assertEquals(1f, fx.facingValue)
        assertEquals(1f, fx.facingPupil)
    }
}
