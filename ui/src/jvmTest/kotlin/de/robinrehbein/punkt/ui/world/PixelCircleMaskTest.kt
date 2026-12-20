package de.robinrehbein.punkt.ui.world

import androidx.compose.ui.graphics.Color
import de.robinrehbein.punkt.game.BevelPaint
import de.robinrehbein.punkt.game.DayCycle
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals

class PixelCircleMaskTest {

    @Test
    fun `vorberechnete Kreismaske entspricht exakt der Radiusformel`() {
        val n = GRID.toInt()
        val mid = (GRID - 1f) / 2f
        val rr = GRID / 2f - 0.25f
        for (row in 0 until n) {
            for (col in 0 until n) {
                val dx = col - mid
                val dy = row - mid
                val dist = sqrt(dx * dx + dy * dy)
                val expected = when {
                    dist > rr -> PIXEL_CIRCLE_OUTSIDE
                    dist > rr - 1.1f -> PIXEL_CIRCLE_OUTLINE
                    else -> PIXEL_CIRCLE_FILL
                }
                assertEquals(
                    expected,
                    PIXEL_CIRCLE_MASK[row * n + col],
                    "Abweichung bei ($col, $row)"
                )
            }
        }
    }

    @Test
    fun `Galaxie-Stufen stimmen fuer alle Armpunkte mit BevelPaint ueberein`() {
        val colors = ScenePaint.of(SceneId.WELTRAUM).backdrop!!.colors
        for (arm in listOf(colors[4], colors[5])) {
            val toneInner = BevelPaint.galaxyTone(arm, 0f)
            val toneMid = BevelPaint.galaxyTone(arm, 0.5f)
            val toneOuter = BevelPaint.galaxyTone(arm, 1f)
            for (k in 0 until 40) {
                val t = k / 39f
                val hoisted = when {
                    t < 0.35f -> toneInner
                    t < 0.7f -> toneMid
                    else -> toneOuter
                }
                assertEquals(
                    BevelPaint.galaxyTone(arm, t),
                    hoisted,
                    "Abweichung bei arm=$arm, k=$k, t=$t"
                )
            }
        }
    }

    @Test
    fun `Bahn-Trig-Tabellen stimmen mit trackSlotAngle cos und sin ueberein`() {
        for (k in 0 until TRACK_SEGMENTS) {
            val angle = trackSlotAngle(k, TRACK_SEGMENTS)
            assertEquals(angle, TRACK_ANGLES[k], 1e-6f)
            assertEquals(cos(angle), TRACK_COS[k], 1e-6f)
            assertEquals(sin(angle), TRACK_SIN[k], 1e-6f)
        }
    }

    @Test
    fun `vorberechnete Bevel-Tabelle stimmt fuer alle Szenenfarben und Fallback`() {
        val checked = HashSet<Long>()
        for (sceneId in SceneId.entries) {
            val scene = ScenePaint.of(sceneId)
            for (prop in scene.props) {
                checked.add(prop.dark)
                checked.add(prop.body)
                checked.add(prop.light)
                checked.add(prop.stem)
                checked.add(prop.stemShade)
                checked.addAll(prop.accents)
            }
            scene.ground?.let { ground ->
                checked.add(ground.sand)
                checked.add(ground.sandShade)
                checked.add(ground.turfDark)
                checked.add(ground.turfLight)
            }
        }
        for (argb in checked) {
            assertEquals(Color(BevelPaint.light(argb)), bevelLight(argb), "light mismatch for $argb")
            assertEquals(Color(BevelPaint.dark(argb)), bevelDark(argb), "dark mismatch for $argb")
        }
        val unlisted = 0xFF123456L
        assertEquals(Color(BevelPaint.light(unlisted)), bevelLight(unlisted))
        assertEquals(Color(BevelPaint.dark(unlisted)), bevelDark(unlisted))
    }

    @Test
    fun `Sonnentabelle stimmt fuer Stufen 0 bis 2 mit BevelPaint ueberein`() {
        for (stage in 0..2) {
            val sunLong = BevelPaint.mix(DayCycle.SUN, DayCycle.SUN_LOW, (stage / 2.5f).coerceIn(0f, 1f) * 0.7f)
            assertEquals(Color(sunLong), DAY_SUN_COLOR[stage])
            assertEquals(Color(BevelPaint.mix(sunLong, DayCycle.SUN_SHADE, 0.5f)), DAY_SUN_SHADE[stage])
            assertEquals(Color(BevelPaint.mix(sunLong, DayCycle.SUN_LIGHT, 0.7f)), DAY_SUN_LIGHT[stage])
        }
    }

    @Test
    fun `Pixel-Scheibe Planetenring und Trap-Boom-Tabellen stimmen exakt`() {
        for (r in 0..12) {
            for (dy in -r..r) {
                val expected = floor(sqrt((r + 0.5f) * (r + 0.5f) - dy * dy.toFloat())).toInt()
                assertEquals(expected, PIXEL_DISC_HALVES[r][dy + r], "disc mismatch r=$r dy=$dy")
            }
        }
        for (dx in -12..12) {
            val t = dx / 12f
            val expected = (3 * sqrt((1f - t * t).coerceAtLeast(0f))).roundToInt()
            assertEquals(expected, PLANET_RING_Y[dx + 12], "ring mismatch dx=$dx")
        }
        for (i in 0 until TRAP_BOOM_SPARKS) {
            val angle = i.toFloat() / TRAP_BOOM_SPARKS * (2f * PI.toFloat()) + (if (i % 2 == 1) 0.2f else 0f)
            assertEquals(cos(angle), TRAP_BOOM_COS[i], 1e-6f)
            assertEquals(sin(angle), TRAP_BOOM_SIN[i], 1e-6f)
        }
    }
}
