package de.robinrehbein.punkt.wear

import kotlin.math.PI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WearBlindPopLayoutTest {

    private val watchSizes = listOf(384, 416, 454, 480)
    private val angles = FloatArray(8) { i -> (i * PI / 4.0).toFloat() }
    private val margin = 24

    @Test
    fun staysWithinWatchViewportForShortAndWideLabels() {
        val labelSizes = listOf(
            120 to 36, // "BLIND! +1"
            260 to 44  // "¡A CIEGAS! +1"
        )
        for (size in watchSizes) {
            for ((textW, textH) in labelSizes) {
                for (angle in angles) {
                    val pos = wearBlindPopOffset(size, size, textW, textH, angle, margin)
                    assertTrue(
                        "left out of bounds: size=$size textW=$textW angle=$angle pos=$pos",
                        pos.x >= margin && pos.x + textW <= size - margin
                    )
                    assertTrue(
                        "top out of bounds: size=$size textH=$textH angle=$angle pos=$pos",
                        pos.y >= margin && pos.y + textH <= size - margin
                    )
                }
            }
        }
    }

    @Test
    fun centersOversizedTextWithoutNegativeOverflow() {
        val pos = wearBlindPopOffset(
            viewportWidth = 384,
            viewportHeight = 384,
            textWidth = 360,
            textHeight = 370,
            angle = 0f,
            marginPx = margin
        )
        assertEquals(12, pos.x)
        assertEquals(7, pos.y)
    }

    @Test
    fun oppositeAnglesAreSymmetricAroundCenter() {
        val viewport = 454
        val textW = 140
        val textH = 36
        val right = wearBlindPopOffset(viewport, viewport, textW, textH, 0f, margin)
        val left = wearBlindPopOffset(viewport, viewport, textW, textH, PI.toFloat(), margin)
        assertTrue(right.x > left.x)
        assertEquals(right.y, left.y)
        assertEquals(viewport - (right.x + textW), left.x)
    }

    @Test
    fun clampedWearFontSpCapsLargeFontsAndGuardsInvalidScale() {
        assertEquals(14f, clampedWearFontSp(14f, fontScale = 1.0f), 1e-5f)
        val scaled = clampedWearFontSp(14f, fontScale = 1.5f, maxScale = 1.15f)
        assertEquals(14f * 1.15f, scaled * 1.5f, 1e-4f)
        assertEquals(14f, clampedWearFontSp(14f, fontScale = 0f), 1e-5f)
        assertEquals(14f, clampedWearFontSp(14f, fontScale = Float.NaN), 1e-5f)
    }
}
