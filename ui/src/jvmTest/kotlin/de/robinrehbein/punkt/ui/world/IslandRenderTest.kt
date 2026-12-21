package de.robinrehbein.punkt.ui.world

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap

class IslandRenderTest {

    @Test
    fun `zweipassInselBleibtPixelgenauZurReferenz`() {
        val prop = ScenePaint.of(SceneId.MEER).props.first()
        val frondDark = Color(prop.dark)
        val frond = Color(prop.body)
        val sand = Color(prop.light)
        val trunk = Color(prop.stem)
        val trunkShade = Color(prop.stemShade)
        val sandShade = Color(prop.accents.first())

        for (sway in floatArrayOf(0f, 3f)) {
            val actualBmp = render {
                drawRect(Color.Black)
                drawPixelIsland(200f, 240f, 44f, sway, 4f, frondDark, frond, sand, trunk, trunkShade, sandShade)
            }
            val expectedBmp = render {
                drawRect(Color.Black)
                drawReferenceIsland(200f, 240f, 44f, sway, 4f, frondDark, frond, sand, trunk, trunkShade, sandShade)
            }
            assertTrue(
                actualBmp.readPixels()!!.contentEquals(expectedBmp.readPixels()!!),
                "Insel weicht bei sway=$sway pixelweise von der Referenz ab"
            )
            var outlineCount = 0
            var sandCount = 0
            var frondCount = 0
            val outlineArgb = OutlineColor.toArgb()
            val sandArgb = sand.toArgb()
            val frondArgb = frond.toArgb()
            for (y in 0 until H) for (x in 0 until W) {
                when (actualBmp.getColor(x, y)) {
                    outlineArgb -> outlineCount++
                    sandArgb -> sandCount++
                    frondArgb -> frondCount++
                }
            }
            assertTrue(outlineCount > 0 && sandCount > 0 && frondCount > 0)
        }
    }

    private fun render(draw: DrawScope.() -> Unit): Bitmap =
        ImageComposeScene(width = W, height = H, density = Density(2f)) {
            Canvas(modifier = Modifier.fillMaxSize()) { draw() }
        }.use { scene -> Bitmap.makeFromImage(scene.render(0L)) }

    private data class RefRect(val x: Float, val y: Float, val w: Float, val h: Float)

    private fun DrawScope.drawRefOutlinedBlocks(cell: Float, blocks: List<Pair<RefRect, Color>>) {
        for (i in blocks.indices) {
            val r = blocks[i].first
            drawRect(
                color = OutlineColor,
                topLeft = Offset(r.x - cell, r.y - cell),
                size = Size(r.w + cell * 2f, r.h + cell * 2f)
            )
        }
        for (i in blocks.indices) {
            val (r, color) = blocks[i]
            bevelRect(color, Offset(r.x, r.y), Size(r.w, r.h), cell)
        }
    }

    private fun DrawScope.drawReferenceIsland(
        cx: Float,
        groundY: Float,
        s: Float,
        sway: Float,
        cell: Float,
        frondDark: Color,
        frond: Color,
        sand: Color,
        trunk: Color,
        trunkShade: Color,
        sandShade: Color
    ) {
        val u = snapUp(s * 0.16f, cell)
        val ox = cx.roundToInt().toFloat()
        val water = groundY - cell * 2f
        val blocks = ArrayList<Pair<RefRect, Color>>(6)
        var top = water
        for (i in REF_MOUND_W.indices) {
            val hh = snapUp(s * REF_MOUND_H[i], cell)
            top -= hh
            val half = snapUp(s * REF_MOUND_W[i] / 2f, cell)
            blocks += RefRect(ox - half, top, half, hh) to sand
            blocks += RefRect(ox, top, half, hh) to sandShade
        }
        val crest = top + snapUp(s * 0.08f, cell)
        drawRefPalm(ox, -s * 0.3f, crest, s * 1.7f, -1f, sway, u, cell, frondDark, frond, trunk, trunkShade)
        drawRefPalm(ox, s * 0.35f, crest + s * 0.1f, s * 1.25f, 1f, sway * 0.8f, u, cell, frondDark, frond, trunk, trunkShade)
        drawRefOutlinedBlocks(cell, blocks)
    }

    private fun DrawScope.drawRefPalm(
        ox: Float,
        footX: Float,
        footY: Float,
        height: Float,
        lean: Float,
        sway: Float,
        u: Float,
        cell: Float,
        frondDark: Color,
        frond: Color,
        trunk: Color,
        trunkShade: Color
    ) {
        val segments = 5
        val segH = snapUp(height / segments, cell)
        val trunkW = snapUp(u * 0.9f, cell)
        val blocks = mutableListOf<Pair<RefRect, Color>>()
        fun snapX(v: Float): Float = ox + snap(v, cell)
        var x = footX
        var y = footY
        for (i in 0 until segments) {
            x += lean * cell * (0.2f + i * 0.3f) + sway * 0.1f * i
            y -= segH
            val sx = snapX(x)
            blocks += RefRect(sx - trunkW / 2f, y, trunkW / 2f, segH) to trunk
            blocks += RefRect(sx, y, trunkW / 2f, segH) to trunkShade
        }
        val topX = snapX(x + sway * 0.6f)
        val topY = y
        for (f in REF_PALM_FRONDS.indices) {
            val path = REF_PALM_FRONDS[f]
            var idx = 0
            while (idx < path.size) {
                val dx = path[idx]
                val dy = path[idx + 1]
                val color = if (idx >= path.size - 4) frondDark else frond
                blocks += RefRect(
                    topX + snap(dx * u - u / 2f, cell),
                    snap(topY + dy * u - u * 0.35f, cell),
                    u,
                    snapUp(u * 0.5f, cell)
                ) to color
                idx += 2
            }
        }
        blocks += RefRect(topX - u * 0.75f, topY - u * 0.5f, u * 1.5f, snapUp(u * 0.7f, cell)) to frond
        blocks += RefRect(topX - u * 0.6f, topY + u * 0.5f, u * 0.6f, u * 0.6f) to trunkShade
        blocks += RefRect(topX + u * 0.1f, topY + u * 0.5f, u * 0.6f, u * 0.6f) to trunkShade
        drawRefOutlinedBlocks(cell, blocks)
    }

    private fun snap(v: Float, cell: Float): Float = floor(v / cell) * cell
    private fun snapUp(v: Float, cell: Float): Float = (floor(v / cell) * cell).coerceAtLeast(cell)

    private companion object {
        const val W = 400
        const val H = 300
        val REF_MOUND_W = floatArrayOf(2.8f, 2.0f, 1.2f)
        val REF_MOUND_H = floatArrayOf(0.22f, 0.18f, 0.14f)
        val REF_PALM_FRONDS: Array<FloatArray> = arrayOf(
            floatArrayOf(-1f, -0.2f, -2f, -0.2f, -3f, 0.3f, -3.8f, 1.1f, -4.3f, 2f),
            floatArrayOf(1f, -0.2f, 2f, -0.2f, 3f, 0.3f, 3.8f, 1.1f, 4.3f, 2f),
            floatArrayOf(-0.8f, -0.9f, -1.7f, -1.5f, -2.6f, -1.5f),
            floatArrayOf(0.8f, -0.9f, 1.7f, -1.5f, 2.6f, -1.5f),
            floatArrayOf(-0.8f, 0.7f, -1.4f, 1.6f, -1.8f, 2.5f),
            floatArrayOf(0.8f, 0.7f, 1.4f, 1.6f, 1.8f, 2.5f)
        )
    }
}
