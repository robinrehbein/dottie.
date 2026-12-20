package de.robinrehbein.punkt.ui.world

import androidx.compose.ui.graphics.Color
import de.robinrehbein.punkt.game.BevelPaint
import de.robinrehbein.punkt.game.DayCycle
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SkinPaint
import de.robinrehbein.punkt.game.SkinState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertSame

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

    @Test
    fun `Kugel-Vogelcache stimmt bitgenau fuer alle Skins und beachtet frameKey`() {
        val fx = FxState()
        val state = SkinState(elapsed = 1.2f, score = 17, perfectStreak = 3, hour = 21, month = 10)
        for (skin in SkinId.entries) {
            val shine = SkinPaint.shine(skin, state)
            val cached = fx.birdCellsFor(skin, state, shine)
            for (row in 0 until 13) {
                for (col in 0 until 13) {
                    val idx = row * 13 + col
                    if (PIXEL_CIRCLE_MASK[idx] != PIXEL_CIRCLE_FILL) continue
                    val expected = BevelPaint.kugel(col, row, SkinPaint.cell(skin, col, row, state), shine)
                    assertEquals(expected, cached[idx], "Mismatch for $skin at ($col,$row)")
                }
            }
        }
        val baseState = SkinState(elapsed = 0.0f, score = 0, perfectStreak = 0, hour = 12, month = 6)
        val klassik1 = fx.birdCellsFor(SkinId.KLASSIK, baseState, SkinPaint.shine(SkinId.KLASSIK, baseState))
        val klassik2 = fx.birdCellsFor(SkinId.KLASSIK, baseState.copy(elapsed = 5f), SkinPaint.shine(SkinId.KLASSIK, baseState))
        assertSame(klassik1, klassik2)

        val cham0 = fx.birdCellsFor(SkinId.CHAMAELEON, baseState, SkinPaint.shine(SkinId.CHAMAELEON, baseState)).clone()
        val cham10 = fx.birdCellsFor(SkinId.CHAMAELEON, baseState.copy(score = 10), SkinPaint.shine(SkinId.CHAMAELEON, baseState))
        assertNotEquals(cham0.toList(), cham10.toList())

        val kombo0 = fx.birdCellsFor(SkinId.KOMBO, baseState, SkinPaint.shine(SkinId.KOMBO, baseState)).clone()
        val kombo4 = fx.birdCellsFor(SkinId.KOMBO, baseState.copy(perfectStreak = 4), SkinPaint.shine(SkinId.KOMBO, baseState))
        assertNotEquals(kombo0.toList(), kombo4.toList())

        val thermo0 = fx.birdCellsFor(SkinId.THERMO, baseState, SkinPaint.shine(SkinId.THERMO, baseState)).clone()
        val thermo20 = fx.birdCellsFor(SkinId.THERMO, baseState.copy(score = 20), SkinPaint.shine(SkinId.THERMO, baseState))
        assertNotEquals(thermo0.toList(), thermo20.toList())

        val day12 = fx.birdCellsFor(SkinId.TAGESZEIT, baseState, SkinPaint.shine(SkinId.TAGESZEIT, baseState)).clone()
        val day23 = fx.birdCellsFor(SkinId.TAGESZEIT, baseState.copy(hour = 23), SkinPaint.shine(SkinId.TAGESZEIT, baseState))
        assertNotEquals(day12.toList(), day23.toList())

        val jun = fx.birdCellsFor(SkinId.JAHRESZEIT, baseState, SkinPaint.shine(SkinId.JAHRESZEIT, baseState)).clone()
        val dec = fx.birdCellsFor(SkinId.JAHRESZEIT, baseState.copy(month = 12), SkinPaint.shine(SkinId.JAHRESZEIT, baseState))
        assertNotEquals(jun.toList(), dec.toList())

        val rb0 = fx.birdCellsFor(SkinId.REGENBOGEN, baseState, SkinPaint.shine(SkinId.REGENBOGEN, baseState)).clone()
        val rbStep = fx.birdCellsFor(SkinId.REGENBOGEN, baseState.copy(elapsed = 0.5f), SkinPaint.shine(SkinId.REGENBOGEN, baseState))
        assertNotEquals(rb0.toList(), rbStep.toList())
    }

    @Test
    fun `Nebel-Puff Wellenblasen und UI-Bevel-Tabellen stimmen exakt`() {
        for (k in 0 until FOG_PUFF_COUNT) {
            val angle = (k + 0.5f) / FOG_PUFF_COUNT * 2f * PI.toFloat()
            assertEquals(cos(angle), FOG_PUFF_COS[k], 1e-6f)
            assertEquals(sin(angle), FOG_PUFF_SIN[k], 1e-6f)
        }
        val expectedBubbles = buildList {
            for (yy in -2..2) {
                for (xx in -2..2) {
                    if (hypot(xx.toFloat(), yy.toFloat()) in 1.5f..2.4f) {
                        add(xx)
                        add(yy)
                    }
                }
            }
        }.toIntArray()
        assertEquals(expectedBubbles.toList(), WAVE_BUBBLE_OFFSETS.toList())

        val uiColors = longArrayOf(
            PanelSand.toArgbLong(),
            DotBody.toArgbLong(),
            OutlineColor.toArgbLong(),
            0xFFFFFFFFL,
            0xFF74BF2EL,
            0xFFB9B28AL,
            0xFFE53935L
        )
        for (argb in uiColors) {
            assertEquals(Color(BevelPaint.light(argb)), bevelLight(argb), "light mismatch for $argb")
            assertEquals(Color(BevelPaint.dark(argb)), bevelDark(argb), "dark mismatch for $argb")
        }
    }
}
