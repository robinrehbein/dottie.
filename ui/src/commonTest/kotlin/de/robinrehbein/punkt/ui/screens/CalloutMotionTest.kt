package de.robinrehbein.punkt.ui.screens

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CalloutMotionTest {

    @Test
    fun restingAndNonFiniteProgressStayAtFullScaleAndOpacity() {
        for (p in listOf(0f, -0.5f, Float.NaN, Float.NEGATIVE_INFINITY)) {
            val m = calloutMotion(p)
            assertEquals(1f, m.scale)
            assertEquals(1f, m.alpha)
            assertEquals(0f, m.liftFraction)
        }
    }

    @Test
    fun calloutPopsInRisesSmoothlyAndFadesOutAtEnd() {
        val peak = calloutMotion(0.16f)
        assertTrue(peak.scale > 1.1f, "Expected pop overshoot > 1.1, got ${peak.scale}")
        assertEquals(1f, peak.alpha)

        val mid = calloutMotion(0.5f)
        assertEquals(1f, mid.scale)
        assertEquals(1f, mid.alpha)
        assertTrue(mid.liftFraction in 0.5f..0.9f)

        val fading = calloutMotion(0.84f)
        assertTrue(fading.alpha in 0.3f..0.7f, "Expected mid fade, got ${fading.alpha}")

        val end = calloutMotion(1f)
        assertEquals(1f, end.scale)
        assertEquals(0f, end.alpha)
        assertEquals(1f, end.liftFraction)
    }
}
