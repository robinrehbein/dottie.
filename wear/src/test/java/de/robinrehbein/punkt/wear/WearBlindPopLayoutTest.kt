package de.robinrehbein.punkt.wear

import kotlin.math.PI
import kotlin.math.hypot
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

    @Test
    fun allFourCornersStayInsideRoundWatchFace() {
        val roundAngles = FloatArray(16) { i -> (i * PI / 8.0).toFloat() }
        val labelSizes = listOf(
            120 to 36,
            260 to 44
        )
        for (size in watchSizes) {
            val center = size / 2f
            val safeRadius = center - margin
            for ((textW, textH) in labelSizes) {
                for (angle in roundAngles) {
                    val pos = wearBlindPopOffset(size, size, textW, textH, angle, margin)
                    val corners = listOf(
                        pos.x.toFloat() to pos.y.toFloat(),
                        (pos.x + textW).toFloat() to pos.y.toFloat(),
                        pos.x.toFloat() to (pos.y + textH).toFloat(),
                        (pos.x + textW).toFloat() to (pos.y + textH).toFloat()
                    )
                    for ((cx, cy) in corners) {
                        val dist = hypot(cx - center, cy - center)
                        assertTrue(
                            "corner ($cx, $cy) outside safe radius $safeRadius (dist=$dist) size=$size text=${textW}x$textH angle=$angle",
                            dist <= safeRadius + 1f
                        )
                    }
                }
            }
        }
    }

    @Test
    fun wearBlindPopFontSpFitsSmallRoundWatchAndLargeFontScale() {
        assertEquals(14f, wearBlindPopFontSp(227f, "BLIND! +1", fontScale = 1.0f), 1e-4f)
        val compactWide = wearBlindPopFontSp(192f, "BLIND! +10", fontScale = 1.3f)
        val maxVisual = 14f * 1.15f
        val minVisual = 10f
        assertTrue(
            "expected compact wide blind pop to shrink cleanly, got visual=${compactWide * 1.3f}",
            compactWide * 1.3f <= maxVisual && compactWide * 1.3f >= minVisual
        )
        assertTrue(
            "expected compact wide blind pop below 14sp, got $compactWide",
            compactWide < 14f
        )
    }
}
