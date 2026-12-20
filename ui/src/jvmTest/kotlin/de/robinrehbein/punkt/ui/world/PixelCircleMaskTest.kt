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

    @Test
    fun `Sternenhimmel Galaxie Nachtsterne Wolken und Treffer-Funken-Tabellen stimmen exakt`() {
        for (i in 0 until STAR_COUNT) {
            assertEquals(worldHash(i * 2 + 1), STAR_HX[i], 0f)
            assertEquals(worldHash(i * 2 + 2), STAR_HY[i], 0f)
            val kind = worldHash(i + 7919)
            assertEquals(kind, STAR_KIND[i], 0f)
            assertEquals((kind * 3f).toInt().coerceIn(0, 2), STAR_COLOR_IDX[i])
            assertEquals(1.1f + worldHash(i + 104729) * 2.2f, STAR_SPEED[i], 0f)
            assertEquals(worldHash(i + 1299709) * 6.28f, STAR_PHASE[i], 0f)
        }
        for (i in 0 until NIGHT_STARS) {
            assertEquals(worldHash(i * 2 + 501), NIGHT_STAR_HX[i], 0f)
            assertEquals(worldHash(i * 2 + 502) * 0.66f, NIGHT_STAR_HY[i], 0f)
            val kind = worldHash(i + 8111)
            assertEquals(kind, NIGHT_STAR_KIND[i], 0f)
            assertEquals(0.16f + (1f - kind) * 0.48f, NIGHT_STAR_THRESHOLD[i], 0f)
            assertEquals(1f + kind * 2f, NIGHT_STAR_SPEED[i], 0f)
            assertEquals(i * 2.3f, NIGHT_STAR_PHASE[i], 0f)
        }

        for (turn in floatArrayOf(0f, 0.37f, -1.25f, 2.8f)) {
            val cosTurn = cos(turn)
            val sinTurn = sin(turn)
            for (a in 0 until 2) {
                val sign = if (a == 0) 1f else -1f
                for (k in 0 until GALAXY_STEPS) {
                    val t = k / (GALAXY_STEPS - 1f)
                    val theta = turn + a * PI.toFloat() + t * 4.6f
                    val dirX = (cosTurn * GALAXY_BASE_COS[k] - sinTurn * GALAXY_BASE_SIN[k]) * sign
                    val dirY = (sinTurn * GALAXY_BASE_COS[k] + cosTurn * GALAXY_BASE_SIN[k]) * sign
                    assertEquals(cos(theta), dirX, 1e-5f)
                    assertEquals(sin(theta), dirY, 1e-5f)
                    assertEquals(0.1f + t * 0.9f, GALAXY_R_SCALE[k], 1e-6f)
                    val expectedTone = when {
                        t < 0.35f -> 0
                        t < 0.7f -> 1
                        else -> 2
                    }
                    assertEquals(expectedTone, GALAXY_TONE_IDX[k])
                }
            }
        }
        val spaceColors = ScenePaint.of(SceneId.WELTRAUM).backdrop!!.colors
        for (arm in longArrayOf(spaceColors[4], spaceColors[5], 0xFF336699L)) {
            val p = galaxyPalette(arm)
            assertEquals(Color(BevelPaint.galaxyDust(arm)), p.dust)
            assertEquals(Color(BevelPaint.galaxyTone(arm, 0f)), p.inner)
            assertEquals(Color(BevelPaint.galaxyTone(arm, 0.5f)), p.mid)
            assertEquals(Color(BevelPaint.galaxyTone(arm, 1f)), p.outer)
            assertEquals(Color(BevelPaint.galaxyGlow(arm)), p.glow)
        }

        for (scene in SceneId.entries) {
            for (stage in 0..6) {
                DayCycle.cloud(scene, stage.toFloat())?.let { argb ->
                    assertEquals(Color(BevelPaint.cloudShade(argb)), cloudShadeColor(argb))
                }
            }
        }
        assertEquals(Color(BevelPaint.cloudShade(CloudColor.toArgbLong())), cloudShadeColor(CloudColor.toArgbLong()))
        assertEquals(Color(BevelPaint.cloudShade(0xFF13579BL)), cloudShadeColor(0xFF13579BL))

        val twoPi = 2f * PI.toFloat()
        for (burstAngle in floatArrayOf(0f, 0.9f, 2.4f, -0.7f)) {
            val cosB = cos(burstAngle)
            val sinB = sin(burstAngle)
            for (k in HIT_NORMAL_COS.indices) {
                val a = burstAngle + k.toFloat() / 6f * twoPi
                assertEquals(cos(a), cosB * HIT_NORMAL_COS[k] - sinB * HIT_NORMAL_SIN[k], 1e-5f)
                assertEquals(sin(a), sinB * HIT_NORMAL_COS[k] + cosB * HIT_NORMAL_SIN[k], 1e-5f)
            }
            for (k in HIT_BLIND_COS.indices) {
                val a = burstAngle + k.toFloat() / 8f * twoPi
                assertEquals(cos(a), cosB * HIT_BLIND_COS[k] - sinB * HIT_BLIND_SIN[k], 1e-5f)
                assertEquals(sin(a), sinB * HIT_BLIND_COS[k] + cosB * HIT_BLIND_SIN[k], 1e-5f)
            }
            for (extra in 0..4) {
                val count = 8 + extra
                for (k in 0 until count) {
                    val a = burstAngle + k.toFloat() / count * twoPi + if (k % 2 == 1) 0.14f else 0f
                    assertEquals(cos(a), cosB * HIT_PERFECT_COS[extra][k] - sinB * HIT_PERFECT_SIN[extra][k], 1e-5f)
                    assertEquals(sin(a), sinB * HIT_PERFECT_COS[extra][k] + cosB * HIT_PERFECT_SIN[extra][k], 1e-5f)
                }
            }
        }
    }

    @Test
    fun `Schnee Gluehwuermchen und Meeresglitzern-Tabellen stimmen exakt`() {
        for (i in 0 until SNOW_COUNT) {
            assertEquals(0.8f + 0.4f * worldHash(i * 3 + 700), SNOW_V_MULT[i], 0f)
            assertEquals(worldHash(i * 3 + 701), SNOW_Y0[i], 0f)
            assertEquals(0.5f + worldHash(i + 55) * 0.6f, SNOW_SWAY_SPEED[i], 0f)
            assertEquals(i * 1.9f, SNOW_SWAY_PHASE[i], 0f)
            assertEquals(worldHash(i * 3 + 702), SNOW_X0[i], 0f)
        }
        for (i in 0 until FIREFLY_COUNT) {
            assertEquals(worldHash(i * 4 + 900), FIREFLY_HX[i], 0f)
            assertEquals(worldHash(i * 4 + 901), FIREFLY_HY[i], 0f)
            assertEquals(1.2f + worldHash(i * 4 + 902) * 1.6f, FIREFLY_BLINK_SPEED[i], 0f)
            assertEquals(i * 2.7f, FIREFLY_BLINK_PHASE[i], 0f)
        }
        for (i in 0 until SEA_GLINT_COUNT) {
            assertEquals(worldHash(i * 3 + 11), SEA_GLINT_HX[i], 0f)
            assertEquals(worldHash(i * 3 + 12), SEA_GLINT_HY[i], 0f)
            assertEquals(2 + (worldHash(i * 3 + 13) * 3f).toInt(), SEA_GLINT_LEN_CELLS[i])
            assertEquals(1.3f + worldHash(i + 77) * 1.5f, SEA_GLINT_SPEED[i], 0f)
            assertEquals(i * 1.7f, SEA_GLINT_PHASE[i], 0f)
        }
    }
}
