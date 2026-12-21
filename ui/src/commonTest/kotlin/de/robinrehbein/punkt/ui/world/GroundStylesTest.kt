package de.robinrehbein.punkt.ui.world

import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GroundStylesTest {

    @Test
    fun `groundBandHeight klemmt kurze und ungueltige Hoehen sauber auf null`() {
        assertEquals(0f, groundBandHeight(canvasHeight = 840f, bandTop = 739.2f + 5f * 21f))
        assertEquals(0f, groundBandHeight(canvasHeight = 280f, bandTop = 246.4f + 2f * 21f))
        assertEquals(0f, groundBandHeight(canvasHeight = 100f, bandTop = 100f))
        assertEquals(0f, groundBandHeight(canvasHeight = 100f, bandTop = 120f))
        assertEquals(0f, groundBandHeight(canvasHeight = Float.NaN, bandTop = 10f))
        assertEquals(0f, groundBandHeight(canvasHeight = 100f, bandTop = Float.POSITIVE_INFINITY))
        assertEquals(0f, groundBandHeight(canvasHeight = Float.NEGATIVE_INFINITY, bandTop = 10f))

        val normalTop = 1689.6f + 8f * 21f
        assertEquals(1920f - normalTop, groundBandHeight(canvasHeight = 1920f, bandTop = normalTop), 1e-4f)
    }

    @Test
    fun `turfPebbleY verhindert schwebende Kiesel auf kurzen Flaechen`() {
        assertNull(turfPebbleY(top = 158.4f, canvasHeight = 180f, cell = 2f, index = 0))
        assertNull(turfPebbleY(top = 158.4f, canvasHeight = 180f, cell = 2f, index = 5))
        assertNull(turfPebbleY(top = 100f, canvasHeight = 200f, cell = 0f, index = 0))
        assertNull(turfPebbleY(top = Float.NaN, canvasHeight = 200f, cell = 2f, index = 0))

        val tightMinY = floor((184.8f + 2f * 11f) / 2f) * 2f
        for (i in 0 until 14) {
            val y = turfPebbleY(top = 184.8f, canvasHeight = 210f, cell = 2f, index = i)
            assertNotNull(y)
            assertTrue(y >= tightMinY, "Kiesel $i liegt über der Unterkante: y=$y < minY=$tightMinY")
            assertEquals(tightMinY, y)
        }

        val normalTop = 1689.6f
        val normalH = 1920f
        val normalC = 8f
        for (i in 0 until 14) {
            val expected = floor(
                (normalTop + normalC * 11f + ((i * 0.37f) % 1f) * (normalH - normalTop - normalC * 14f)) / normalC
            ) * normalC
            val actual = turfPebbleY(top = normalTop, canvasHeight = normalH, cell = normalC, index = i)
            assertEquals(expected, actual)
        }
    }
}
