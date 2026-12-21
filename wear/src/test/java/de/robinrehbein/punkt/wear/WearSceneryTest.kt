package de.robinrehbein.punkt.wear

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import de.robinrehbein.punkt.game.BevelPaint
import de.robinrehbein.punkt.game.DayCycle
import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import de.robinrehbein.punkt.game.SkinPaint
import de.robinrehbein.punkt.game.SkinState
import de.robinrehbein.punkt.game.TimingGame
import de.robinrehbein.punkt.game.TrapPaint
import de.robinrehbein.punkt.game.Twist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Kulisse, Nebel-Partikel, Lauflicht und Effekte auf der Uhr: geprüft
 * wird die Geometrie und der Takt, aus denen WearRenderer zeichnet.
 */
class WearSceneryTest {

    /** Runde Uhren von 384 (Pixel Watch) bis 480 px (Galaxy Watch Ultra). */
    private val displays = listOf(384f, 396f, 416f, 450f, 454f, 466f, 480f)

    @Test
    fun `Der Boden beginnt unter den Bahnbloecken`() {
        // Die Grasnarbe der WIESE trägt exakt Zonengrün — sie darf nie
        // auf einem Bahnblock liegen.
        for (d in displays) {
            val radius = d * 0.38f
            val zoneOuter = round(2f * PI.toFloat() * radius / WEAR_TRACK_SEGMENTS * 1.23f)
            val trackOuter = radius + zoneOuter / 2f
            val cell = wearCell(d)
            val top = wearGroundTop(d / 2f, trackOuter, cell)
            assertTrue("d=$d top=$top", top - cell > d / 2f + trackOuter)
            assertTrue("d=$d: Boden liegt noch im Bild", top < d)
        }
    }

    @Test
    fun `Die Kulisse liegt im Pixelraster und ist nie Staub`() {
        for (d in displays) assertTrue(wearCell(d) >= 2f)
        assertEquals(3f, wearCell(480f))
    }

    @Test
    fun `Jede Welt bringt ihren eigenen Nebel mit`() {
        val fogs = SceneId.entries.map { ScenePaint.of(it).fog }
        assertEquals(fogs.size, fogs.toSet().size)
    }

    private fun running(seed: Long, vararg twists: Twist): TimingGame = TimingGame().apply {
        twistOverride = twists.toSet()
        reseed(seed)
        start()
    }

    @Test
    fun `Nebel-Partikel bleiben im Kern und flackern nicht`() {
        val game = running(3L, Twist.GHOST)
        val angles = List(30) { it * 0.02f }
        val a = wearFogSpecks(game, angles, reach = 5f)
        assertEquals(10, a.size)
        a.forEach { assertTrue(it.offset in -5f..5f) }
        assertEquals(a, wearFogSpecks(game, angles, reach = 5f))
        assertTrue(wearFogSpecks(game, emptyList(), 5f).isEmpty())
        assertTrue(wearFogSpecks(game, angles, 0f).isEmpty())
    }

    @Test
    fun `Das Lauflicht der Bomben folgt TrapPaint`() {
        var game: TimingGame? = null
        for (seed in 1L..200L) {
            val g = running(seed, Twist.FAKE)
            if (g.hasFakeZone) { game = g; break }
        }
        val g = game ?: throw AssertionError("Keine Falle gefunden")
        val cell = 2f * PI.toFloat() / WEAR_TRACK_SEGMENTS
        val count = TrapPaint.count(g.zoneHalfWidth, cell)
        var sawRed = false
        repeat(200) {
            g.update(1f / 240f)
            if (g.phase != GamePhase.RUNNING) return@repeat
            val mines = wearTrapMines(g, WEAR_TRACK_SEGMENTS, g.effectiveZoneHalf())
            assertEquals(wearTrapMineAngles(g, WEAR_TRACK_SEGMENTS, g.effectiveZoneHalf()), mines.map { it.angle })
            val mask = TrapPaint.redMask(count, floor(g.zoneAge / TrapPaint.LIGHT_STEP_SECONDS).toInt())
            assertTrue(mines.count { it.red } <= mask.count { it })
            if (mines.any { it.red }) sawRed = true
        }
        assertTrue("Lauflicht nie gesehen", sawRed)
    }

    @Test
    fun `Tod setzt Blitz und Wackeln, beides klingt ab`() {
        val fx = WearFx()
        fx.died()
        assertEquals(1f, fx.flashAlpha)
        assertEquals(0f, fx.deathTime)
        fx.step(0.1f)
        assertEquals(1f - 0.1f * WearFx.FLASH_FADE_PER_SECOND, fx.flashAlpha, 1e-5f)
        assertEquals(0.1f, fx.deathTime, 1e-5f)
        fx.step(1f)
        assertEquals(0f, fx.flashAlpha)
        assertEquals(0f, fx.shakeTime)
        fx.reset()
        assertEquals(-1f, fx.deathTime)
    }

    @Test
    fun `Die Feier laeuft so lang wie am Telefon und endet der Tod`() {
        val fx = WearFx()
        fx.celebrate()
        assertEquals(1.1f, fx.celebrateTime)
        fx.died()
        assertEquals(0f, fx.celebrateTime)
    }

    @Test
    fun `WearFx stepSky animiert weich, faengt NaN ab und reset setzt zurueck`() {
        val fx = WearFx()
        assertTrue(fx.skyPhase < 0f)

        // Erster Frame rastet direkt auf die Zielstufe ein.
        fx.stepSky(3, 0.016f)
        assertEquals(3f, fx.skyPhase, 1e-5f)

        // Reset stellt Ausgangszustand wieder her.
        fx.reset()
        assertTrue(fx.skyPhase < 0f)

        // Monotoner Übergang 0 -> 1 über SKY_TRANSITION_SECONDS mit Mittelpunkt 0.5.
        fx.stepSky(0, 0.016f)
        val steps = 16
        val stepDt = WearFx.SKY_TRANSITION_SECONDS / steps
        var prev = fx.skyPhase
        repeat(steps) { i ->
            fx.stepSky(1, stepDt)
            assertTrue("Schritt $i monoton", fx.skyPhase >= prev)
            if (i + 1 == steps / 2) assertEquals(0.5f, fx.skyPhase, 1e-4f)
            prev = fx.skyPhase
        }
        assertEquals(1f, fx.skyPhase, 1e-5f)

        // Umsteuern mitten im Übergang ohne Sprung + NaN-Schutz.
        fx.stepSky(2, WearFx.SKY_TRANSITION_SECONDS / 2f)
        assertEquals(1.5f, fx.skyPhase, 1e-4f)
        fx.stepSky(3, Float.NaN)
        fx.stepSky(3, -1f)
        assertEquals(1.5f, fx.skyPhase, 1e-4f)
        fx.stepSky(3, WearFx.SKY_TRANSITION_SECONDS)
        assertEquals(3f, fx.skyPhase, 1e-5f)

        // Rückweg 6 -> 5.
        fx.reset()
        fx.stepSky(6, 0.016f)
        fx.stepSky(5, WearFx.SKY_TRANSITION_SECONDS / 2f)
        assertEquals(5.5f, fx.skyPhase, 1e-4f)
        fx.stepSky(5, WearFx.SKY_TRANSITION_SECONDS / 2f)
        assertEquals(5f, fx.skyPhase, 1e-5f)
    }

    @Test
    fun `WearFx ensureFogBuffers verwendet Puffer wieder und waechst bei Bedarf`() {
        val fx = WearFx()
        fx.ensureFogBuffers(16)
        val xs16 = fx.fogXBuffer()
        val ys16 = fx.fogYBuffer()
        val angles16 = fx.fogAngleBuffer()
        assertTrue(xs16.size >= 16 && ys16.size >= 16 && angles16.size >= 16)

        fx.ensureFogBuffers(10)
        assertSame(xs16, fx.fogXBuffer())
        assertSame(ys16, fx.fogYBuffer())
        assertSame(angles16, fx.fogAngleBuffer())

        fx.ensureFogBuffers(32)
        assertTrue(fx.fogXBuffer().size >= 32)
        assertTrue(fx.fogYBuffer().size >= 32)
        assertTrue(fx.fogAngleBuffer().size >= 32)
    }

    @Test
    fun `WEAR_CIRCLE_MASK entspricht exakt der Radiusformel`() {
        val n = 13
        val mid = (n - 1f) / 2f
        val rr = n / 2f - 0.25f
        for (row in 0 until n) {
            for (col in 0 until n) {
                val dx = col - mid
                val dy = row - mid
                val dist = sqrt(dx * dx + dy * dy)
                val expected = when {
                    dist > rr -> WEAR_CIRCLE_OUTSIDE
                    dist > rr - 1.1f -> WEAR_CIRCLE_OUTLINE
                    else -> WEAR_CIRCLE_FILL
                }
                assertEquals(
                    "Abweichung bei ($col, $row)",
                    expected,
                    WEAR_CIRCLE_MASK[row * n + col]
                )
            }
        }
    }

    @Test
    fun `WearFx birdCellsFor stimmt bitgenau fuer alle Skins und invalidiert per frameKey`() {
        val fx = WearFx()
        val state = SkinState(elapsed = 1.2f, score = 17, perfectStreak = 3, hour = 21, month = 10)
        for (wearSkin in WearDotSkin.entries) {
            val shine = wearSkin.shineArgb(state)
            val cached = fx.birdCellsFor(wearSkin.id, state, shine)
            for (row in 0 until 13) {
                for (col in 0 until 13) {
                    val idx = row * 13 + col
                    if (WEAR_CIRCLE_MASK[idx] != WEAR_CIRCLE_FILL) continue
                    val expected = BevelPaint.kugel(col, row, SkinPaint.cell(wearSkin.id, col, row, state), shine)
                    assertEquals("Mismatch for $wearSkin at ($col,$row)", expected, cached[idx])
                }
            }
        }
        val base = SkinState(elapsed = 0f, score = 0, perfectStreak = 0, hour = 12, month = 6)
        val a = fx.birdCellsFor(WearDotSkin.KLASSIK.id, base, WearDotSkin.KLASSIK.shineArgb(base))
        val b = fx.birdCellsFor(WearDotSkin.KLASSIK.id, base.copy(elapsed = 3f), WearDotSkin.KLASSIK.shineArgb(base))
        assertSame(a, b)

        val rb0 = fx.birdCellsFor(WearDotSkin.REGENBOGEN.id, base, WearDotSkin.REGENBOGEN.shineArgb(base)).clone()
        val rb1 = fx.birdCellsFor(WearDotSkin.REGENBOGEN.id, base.copy(elapsed = 0.5f), WearDotSkin.REGENBOGEN.shineArgb(base))
        assertNotEquals(rb0.toList(), rb1.toList())

        val day12 = fx.birdCellsFor(WearDotSkin.TAGESZEIT.id, base, WearDotSkin.TAGESZEIT.shineArgb(base)).clone()
        val day23 = fx.birdCellsFor(WearDotSkin.TAGESZEIT.id, base.copy(hour = 23), WearDotSkin.TAGESZEIT.shineArgb(base))
        assertNotEquals(day12.toList(), day23.toList())
    }

    @Test
    fun `WearScenery Paletten Boom-Tabellen und primitive Minenkollision stimmen exakt`() {
        for (sceneId in SceneId.entries) {
            val scene = ScenePaint.of(sceneId)
            scene.cloud?.let { cloud ->
                assertEquals(Color(BevelPaint.cloudShade(cloud)), wearCloudShade(cloud))
            }
            scene.ground?.let { ground ->
                assertEquals(Color(BevelPaint.light(ground.turfDark)), wearTurfLightEdge(ground.turfDark))
                assertEquals(Color(BevelPaint.light(ground.turfLight)), wearTurfLightEdge(ground.turfLight))
            }
        }
        val unlisted = 0xFF224466L
        assertEquals(Color(BevelPaint.cloudShade(unlisted)), wearCloudShade(unlisted))
        assertEquals(Color(BevelPaint.light(unlisted)), wearTurfLightEdge(unlisted))

        for (i in 0 until WEAR_TRAP_BOOM_SPARKS) {
            val angle = i.toFloat() / WEAR_TRAP_BOOM_SPARKS * (2f * PI.toFloat()) + (if (i % 2 == 1) 0.2f else 0f)
            assertEquals(cos(angle), WEAR_TRAP_BOOM_COS[i], 1e-6f)
            assertEquals(sin(angle), WEAR_TRAP_BOOM_SIN[i], 1e-6f)
        }

        val centers = listOf(Offset(100f, 100f), Offset(180f, 95f), Offset(260f, 140f))
        val xs = FloatArray(centers.size) { centers[it].x }
        val ys = FloatArray(centers.size) { centers[it].y }
        val tests = listOf(
            Offset(105f, 105f),
            Offset(130f, 100f),
            Offset(180f, 95f),
            Offset(220f, 140f),
            Offset(0f, 0f)
        )
        for (p in tests) {
            assertEquals(
                wearBlockHitsMine(p.x, p.y, 10f, centers, 12f),
                wearBlockHitsMine(p.x, p.y, 10f, xs, ys, centers.size, 12f)
            )
        }
    }

    @Test
    fun `Wear Treffer-Funken-Tabellen stimmen exakt`() {
        val twoPi = 2f * PI.toFloat()
        for (k in WEAR_HIT_NORMAL_COS.indices) {
            val a = k.toFloat() / 6f * twoPi
            assertEquals(cos(a), WEAR_HIT_NORMAL_COS[k], 1e-6f)
            assertEquals(sin(a), WEAR_HIT_NORMAL_SIN[k], 1e-6f)
        }
        for (k in WEAR_HIT_BLIND_COS.indices) {
            val a = k.toFloat() / 8f * twoPi
            assertEquals(cos(a), WEAR_HIT_BLIND_COS[k], 1e-6f)
            assertEquals(sin(a), WEAR_HIT_BLIND_SIN[k], 1e-6f)
        }
        for (extra in 0..4) {
            val count = 8 + extra
            for (k in 0 until count) {
                val a = k.toFloat() / count * twoPi
                assertEquals(cos(a), WEAR_HIT_PERFECT_COS[extra][k], 1e-6f)
                assertEquals(sin(a), WEAR_HIT_PERFECT_SIN[extra][k], 1e-6f)
            }
        }
    }

    @Test
    fun `Wear Sternenhimmel-Tabellen stimmen exakt`() {
        for (i in 0 until WEAR_STAR_COUNT) {
            assertEquals(wearHash(i * 2 + 1), WEAR_STAR_HX[i], 0f)
            assertEquals(wearHash(i * 2 + 2), WEAR_STAR_HY[i], 0f)
            val kind = wearHash(i + 7919)
            assertEquals(kind, WEAR_STAR_KIND[i], 0f)
            assertEquals((kind * 3f).toInt().coerceIn(0, 2), WEAR_STAR_COLOR_IDX[i])
            assertEquals(1.1f + wearHash(i + 104729) * 2.2f, WEAR_STAR_SPEED[i], 0f)
            assertEquals(wearHash(i + 1299709) * 6.28f, WEAR_STAR_PHASE[i], 0f)
        }
    }

    @Test
    fun `Wear Nebel-Bevel-Tabellen stimmen fuer alle Welten mit BevelPaint ueberein`() {
        for (scene in SceneId.entries) {
            val fog = ScenePaint.of(scene).fog
            assertEquals(
                Color(BevelPaint.fogTone(fog, BevelPaint.Edge.DARK, nearTop = false, speckle = false)),
                WEAR_FOG_DARK[scene.ordinal]
            )
            assertEquals(
                Color(BevelPaint.fogTone(fog, BevelPaint.Edge.LIGHT, nearTop = false, speckle = false)),
                WEAR_FOG_LIGHT[scene.ordinal]
            )
        }
    }

    @Test
    fun `fillWearTrapMines stimmt bitgenau mit wearTrapMines ueberein`() {
        val fx = WearFx()
        val cx = 227f
        val cy = 227f
        val radius = 172.52f
        for (twists in listOf(setOf(Twist.FAKE), setOf(Twist.FAKE, Twist.PULSE))) {
            for (seed in 1L..20L) {
                val game = TimingGame(kotlin.random.Random(seed)).apply { twistOverride = twists }
                game.start()
                var frame = 0
                while (game.phase == GamePhase.RUNNING && frame < 240) {
                    if (frame % 10 == 0) {
                        val zoneHalf = game.effectiveZoneHalf()
                        val expected = wearTrapMines(game, WEAR_TRACK_SEGMENTS, zoneHalf)
                        val count = fillWearTrapMines(game, WEAR_TRACK_SEGMENTS, zoneHalf, cx, cy, radius, fx)
                        assertEquals("seed=$seed frame=$frame twists=$twists", expected.size, count)
                        for (i in 0 until count) {
                            val mine = expected[i]
                            assertEquals(cx + cos(mine.angle) * radius, fx.mineXBuffer()[i], 0f)
                            assertEquals(cy + sin(mine.angle) * radius, fx.mineYBuffer()[i], 0f)
                            assertEquals(mine.red, fx.mineRedBuffer()[i])
                        }
                    }
                    game.update(1f / 60f)
                    frame++
                }
            }
        }
    }

    @Test
    fun `Wear Kulisse folgt DayCycle bei Tag Daemmerung und Nacht`() {
        for (sceneId in SceneId.entries) {
            for (stage in 0..6) {
                DayCycle.cloud(sceneId, stage)?.let { cloudArgb ->
                    assertEquals(
                        "Cloud shade mismatch for $sceneId stage $stage",
                        Color(BevelPaint.cloudShade(cloudArgb)),
                        wearCloudShade(cloudArgb)
                    )
                }
            }
            if (sceneId == SceneId.WELTRAUM) {
                assertNull(wearCloudColors(sceneId, 0f))
                assertNull(wearCloudColors(sceneId, 3f))
                assertNull(wearCloudColors(sceneId, 6f))
            } else {
                val day = wearCloudColors(sceneId, 0f)!!
                assertEquals(Color(ScenePaint.of(sceneId).cloud!!), day.body)
                assertEquals(Color.White, day.light)

                for (phase in listOf(3f, 6f)) {
                    val tinted = wearCloudColors(sceneId, phase)!!
                    assertEquals(Color(DayCycle.cloud(sceneId, phase)!!), tinted.body)
                    assertEquals(Color(DayCycle.cloudLight(sceneId, phase)), tinted.light)
                    assertNotEquals("$sceneId phase $phase should tint cloud light", Color.White, tinted.light)
                }
            }
        }

        val sample = Color(red = 0.8f, green = 0.6f, blue = 0.4f, alpha = 0.75f)
        val veilColor = Color(red = 0.2f, green = 0.3f, blue = 0.5f, alpha = 1f)
        assertEquals(sample, wearVeilModulate(sample, 0f, veilColor))
        assertEquals(sample, wearVeilModulate(sample, -0.5f, veilColor))
        assertEquals(sample, wearVeilModulate(sample, Float.NaN, veilColor))

        val dimmed = wearVeilModulate(sample, 0.3f, veilColor)
        assertEquals(
            Color(
                red = sample.red * (1f - 0.3f * (1f - veilColor.red)),
                green = sample.green * (1f - 0.3f * (1f - veilColor.green)),
                blue = sample.blue * (1f - 0.3f * (1f - veilColor.blue)),
                alpha = sample.alpha
            ),
            dimmed
        )

        val clamped = wearVeilModulate(sample, 2f, veilColor)
        assertEquals(
            Color(
                red = sample.red * veilColor.red,
                green = sample.green * veilColor.green,
                blue = sample.blue * veilColor.blue,
                alpha = sample.alpha
            ),
            clamped
        )

        val bergDay = ScenePaint.of(SceneId.BERG).backdrop!!.colors
        assertEquals(bergDay, DayCycle.backdrop(SceneId.BERG, 0f))
        assertNotEquals(bergDay, DayCycle.backdrop(SceneId.BERG, 6f))
    }

    @Test
    fun `wearHasDrawableBounds weist Null-, Negativ- und NaN-Flaechen ab`() {
        assertFalse(wearHasDrawableBounds(0f, 0f))
        assertFalse(wearHasDrawableBounds(0f, 454f))
        assertFalse(wearHasDrawableBounds(454f, 0f))
        assertFalse(wearHasDrawableBounds(-1f, 454f))
        assertFalse(wearHasDrawableBounds(454f, -1f))
        assertFalse(wearHasDrawableBounds(Float.NaN, 454f))
        assertFalse(wearHasDrawableBounds(454f, Float.NaN))
        assertFalse(wearHasDrawableBounds(Float.POSITIVE_INFINITY, 454f))
        assertFalse(wearHasDrawableBounds(454f, Float.NEGATIVE_INFINITY))
        assertTrue(wearHasDrawableBounds(1f, 1f))
        assertTrue(wearHasDrawableBounds(454f, 454f))
    }
}
