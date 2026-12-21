package de.robinrehbein.punkt.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import de.robinrehbein.punkt.ui.world.PanelSand
import kotlin.test.Test
import kotlin.test.assertContentEquals
import org.jetbrains.skia.Bitmap

class FaceBevelTest {

    private fun renderPixels(width: Int, height: Int, draw: DrawScope.() -> Unit): IntArray =
        ImageComposeScene(width = width, height = height, density = Density(1f)) {
            Canvas(modifier = androidx.compose.ui.Modifier.size(width.dp, height.dp)) {
                draw()
            }
        }.use { scene ->
            val bitmap = Bitmap.makeFromImage(scene.render(0L))
            IntArray(width * height) { idx ->
                bitmap.getColor(idx % width, idx / width)
            }
        }

    @Test
    fun faceBevelMatchesSingleBandBevelPixelForPixel() {
        for (pressed in listOf(false, true)) {
            val expected = renderPixels(120, 64) {
                drawRect(PanelSand, Offset(10f, 8f), Size(96f, 44f))
                drawBandBevel(
                    base = PanelSand,
                    bands = listOf(Rect(Offset(10f, 8f), Size(96f, 44f))),
                    edge = 3f,
                    pressed = pressed
                )
            }
            val actual = renderPixels(120, 64) {
                drawRect(PanelSand, Offset(10f, 8f), Size(96f, 44f))
                drawFaceBevel(
                    base = PanelSand,
                    topLeft = Offset(10f, 8f),
                    size = Size(96f, 44f),
                    edge = 3f,
                    pressed = pressed
                )
            }
            assertContentEquals(expected, actual, "drawFaceBevel mismatch (pressed=$pressed)")
        }
    }

    @Test
    fun steppedBevelMatchesThreeBandBevelPixelForPixel() {
        val narrowL = 12f
        val narrowR = 108f
        val wideL = 6f
        val wideR = 114f
        val top = 6f
        val midTop = 18f
        val midBottom = 42f
        val bottom = 54f
        for (pressed in listOf(false, true)) {
            val expected = renderPixels(120, 60) {
                drawBandBevel(
                    base = PanelSand,
                    bands = listOf(
                        Rect(narrowL, top, narrowR, midTop),
                        Rect(wideL, midTop, wideR, midBottom),
                        Rect(narrowL, midBottom, narrowR, bottom)
                    ),
                    edge = 3f,
                    pressed = pressed
                )
            }
            val actual = renderPixels(120, 60) {
                drawSteppedBevel(
                    base = PanelSand,
                    narrowL = narrowL,
                    narrowR = narrowR,
                    wideL = wideL,
                    wideR = wideR,
                    top = top,
                    midTop = midTop,
                    midBottom = midBottom,
                    bottom = bottom,
                    edge = 3f,
                    pressed = pressed
                )
            }
            assertContentEquals(expected, actual, "drawSteppedBevel mismatch (pressed=$pressed)")
        }
    }

    @Test
    fun steppedBevelMatchesFallbackForCollapsedBand() {
        val expected = renderPixels(80, 40) {
            drawBandBevel(
                base = PanelSand,
                bands = listOf(Rect(6f, 6f, 74f, 34f)),
                edge = 3f,
                pressed = false
            )
        }
        val actual = renderPixels(80, 40) {
            drawSteppedBevel(
                base = PanelSand,
                narrowL = 12f,
                narrowR = 68f,
                wideL = 6f,
                wideR = 74f,
                top = 6f,
                midTop = 6f,
                midBottom = 34f,
                bottom = 34f,
                edge = 3f,
                pressed = false
            )
        }
        assertContentEquals(expected, actual, "drawSteppedBevel collapsed-band fallback mismatch")
    }
}
