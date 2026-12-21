package de.robinrehbein.punkt.ui.world

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import de.robinrehbein.punkt.ui.screens.withDrawContextSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CanvasGuardTest {

    private class CountingCanvas(private val delegate: Canvas) : Canvas by delegate {
        var saveLayerCalls = 0
        var restoreCalls = 0

        override fun saveLayer(bounds: Rect, paint: Paint) {
            saveLayerCalls++
            delegate.saveLayer(bounds, paint)
        }

        override fun restore() {
            restoreCalls++
            delegate.restore()
        }
    }

    private fun drawWithCountingCanvas(
        size: Size = Size(64f, 64f),
        block: androidx.compose.ui.graphics.drawscope.DrawScope.(CountingCanvas) -> Unit
    ): CountingCanvas {
        val bitmap = ImageBitmap(size.width.toInt(), size.height.toInt())
        val canvas = CountingCanvas(Canvas(bitmap))
        CanvasDrawScope().draw(
            density = Density(1f),
            layoutDirection = LayoutDirection.Ltr,
            canvas = canvas,
            size = size
        ) {
            block(canvas)
        }
        return canvas
    }

    @Test
    fun withDrawContextSizeAppliesVirtualSizeAndRestoresNormallyAndOnThrow() {
        val original = Size(64f, 64f)
        val virtual = Size(64f, 200f)

        drawWithCountingCanvas(original) {
            var insideSize: Size? = null
            withDrawContextSize(virtual) {
                insideSize = drawContext.size
            }
            assertEquals(virtual, insideSize)
            assertEquals(original, drawContext.size)

            assertFailsWith<IllegalStateException> {
                withDrawContextSize(virtual) {
                    assertEquals(virtual, drawContext.size)
                    throw IllegalStateException("boom")
                }
            }
            assertEquals(original, drawContext.size)
        }
    }

    @Test
    fun withOptionalSaveLayerSkipsWhenDisabledAndBalancesWhenEnabledOrThrowing() {
        var boundsCalls = 0
        var paintCalls = 0
        var disabledSaveLayers = -1
        var disabledRestores = -1
        drawWithCountingCanvas { canvas ->
            val saveBefore = canvas.saveLayerCalls
            val restoreBefore = canvas.restoreCalls
            var ran = false
            withOptionalSaveLayer(
                enabled = false,
                bounds = { boundsCalls++; Rect(0f, 0f, 64f, 64f) },
                paint = { paintCalls++; Paint() }
            ) {
                ran = true
            }
            assertEquals(true, ran)
            disabledSaveLayers = canvas.saveLayerCalls - saveBefore
            disabledRestores = canvas.restoreCalls - restoreBefore
        }
        assertEquals(0, boundsCalls)
        assertEquals(0, paintCalls)
        assertEquals(0, disabledSaveLayers)
        assertEquals(0, disabledRestores)

        var enabledSaveLayers = -1
        var enabledRestores = -1
        drawWithCountingCanvas { canvas ->
            val saveBefore = canvas.saveLayerCalls
            val restoreBefore = canvas.restoreCalls
            withOptionalSaveLayer(
                enabled = true,
                bounds = { boundsCalls++; Rect(0f, 0f, 64f, 64f) },
                paint = { paintCalls++; Paint() }
            ) {
                assertEquals(saveBefore + 1, canvas.saveLayerCalls)
                assertEquals(restoreBefore, canvas.restoreCalls)
            }
            enabledSaveLayers = canvas.saveLayerCalls - saveBefore
            enabledRestores = canvas.restoreCalls - restoreBefore
        }
        assertEquals(1, boundsCalls)
        assertEquals(1, paintCalls)
        assertEquals(1, enabledSaveLayers)
        assertEquals(1, enabledRestores)

        boundsCalls = 0
        paintCalls = 0
        var throwingSaveLayers = -1
        var throwingRestores = -1
        drawWithCountingCanvas { canvas ->
            val saveBefore = canvas.saveLayerCalls
            val restoreBefore = canvas.restoreCalls
            assertFailsWith<IllegalStateException> {
                withOptionalSaveLayer(
                    enabled = true,
                    bounds = { boundsCalls++; Rect(0f, 0f, 64f, 64f) },
                    paint = { paintCalls++; Paint() }
                ) {
                    assertEquals(saveBefore + 1, canvas.saveLayerCalls)
                    assertEquals(restoreBefore, canvas.restoreCalls)
                    throw IllegalStateException("boom")
                }
            }
            throwingSaveLayers = canvas.saveLayerCalls - saveBefore
            throwingRestores = canvas.restoreCalls - restoreBefore
        }
        assertEquals(1, boundsCalls)
        assertEquals(1, paintCalls)
        assertEquals(1, throwingSaveLayers)
        assertEquals(1, throwingRestores)
    }
}
