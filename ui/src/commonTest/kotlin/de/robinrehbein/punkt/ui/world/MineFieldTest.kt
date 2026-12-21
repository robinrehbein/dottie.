package de.robinrehbein.punkt.ui.world

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.TimingGame
import de.robinrehbein.punkt.game.TrapPaint
import de.robinrehbein.punkt.game.Twist
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Die Minen der Falle und ihr Lauflicht ([trapMines]): Die Zahl kommt aus
 * [TrapPaint.count] mit der Grundbreite und bleibt unter PULS stehen, jede
 * Mine hat ihren eigenen Maskeneintrag, und das Bild berührt den
 * Engine-Zufall nicht.
 */
class MineFieldTest {

    private val segments = 60
    private val cell = 2f * PI.toFloat() / segments

    /** Ein laufendes Spiel, dessen erste Zone eine Falle hat. */
    private fun gameWithTrap(twists: Set<Twist> = setOf(Twist.FAKE), from: Long = 1L): TimingGame {
        for (seed in from..from + 200L) {
            val game = TimingGame(Random(seed)).apply { twistOverride = twists }
            game.start()
            if (game.hasFakeZone) return game
        }
        fail("Kein Seed mit Falle gefunden")
    }

    /**
     * Spielt [seeds] Spiele mit [twists] je [frames] Frames ohne Tippen
     * durch und ruft [check] für jeden Frame mit Falle.
     */
    private fun eachTrapFrame(
        twists: Set<Twist>,
        seeds: LongRange = 1L..60L,
        frames: Int = 400,
        check: (TimingGame, List<TrapMine>) -> Unit
    ): Int {
        var checked = 0
        for (seed in seeds) {
            val game = TimingGame(Random(seed)).apply { twistOverride = twists }
            game.start()
            repeat(frames) {
                if (game.phase != GamePhase.RUNNING) return@repeat
                if (game.hasFakeZone) {
                    check(game, trapMines(game, segments, game.effectiveZoneHalf()))
                    checked++
                }
                game.update(1f / 120f)
            }
        }
        return checked
    }

    /**
     * Wie [eachTrapFrame], aber ein Bot tippt mitten in jede echte Zone:
     * Die Zonen werden mit jedem Treffer schmaler, die Fallen tragen
     * weniger Minen (sieben bis zwei). Geprüft wird jeder achte Frame mit
     * Falle, bis [hits] Treffer erreicht sind. Liefert die Minenzahlen,
     * die vorkamen.
     */
    private fun eachTrapFrameWhilePlaying(
        twists: Set<Twist>,
        seeds: LongRange = 1L..4L,
        hits: Int = 60,
        check: (TimingGame) -> Unit
    ): Set<Int> {
        val counts = HashSet<Int>()
        for (seed in seeds) {
            val game = TimingGame(Random(seed)).apply { twistOverride = twists }
            game.start()
            var frame = 0
            while (game.phase == GamePhase.RUNNING && game.hits < hits && frame < 400_000) {
                if (game.hasFakeZone && frame % 8 == 0) {
                    check(game)
                    counts.add(TrapPaint.count(game.zoneHalfWidth, cell))
                }
                game.update(1f / 240f)
                val rel = game.relativeToZone()
                if (abs(rel) <= game.perfectHalf() * 0.5f && !game.isInFakeZoneNow()) game.tap()
                frame++
            }
        }
        return counts
    }

    /** Steht der Punkt gerade in der Falle? Dann tippt der Bot nicht. */
    private fun TimingGame.isInFakeZoneNow(): Boolean =
        hasFakeZone && abs(TimingGame.wrapToPi(angle - fakeZoneCenter)) <= fakeZoneHalf()

    /** Berührt die Falle in diesem Frame die Zone? Dann dürfen Minen fehlen. */
    private fun touchesZone(game: TimingGame): Boolean =
        abs(TimingGame.wrapToPi(game.fakeZoneCenter - game.zoneCenter)) <=
            game.fakeZoneHalf() + game.effectiveZoneHalf()

    @Test
    fun `die Zahl der Minen kommt aus TrapPaint count`() {
        val count = TrapPaint.count(gameWithTrap().zoneHalfWidth, cell)
        val checked = eachTrapFrame(setOf(Twist.FAKE)) { game, mines ->
            if (touchesZone(game)) return@eachTrapFrame
            assertEquals(TrapPaint.count(game.zoneHalfWidth, cell), mines.size)
            assertEquals((0 until mines.size).toList(), mines.map { it.index })
        }
        assertTrue(checked > 1000, "genug Frames geprüft: $checked")
        assertEquals(7, count, "Grundbreite ergibt sieben Minen (AP-02)")
    }

    @Test
    fun `unter PULS schwankt die Zahl der Minen nicht`() {
        var pulsed = false
        val checked = eachTrapFrame(setOf(Twist.FAKE, Twist.PULSE)) { game, mines ->
            if (touchesZone(game)) return@eachTrapFrame
            if (game.effectiveZoneHalf() < game.zoneHalfWidth * 0.8f) pulsed = true
            assertEquals(TrapPaint.count(game.zoneHalfWidth, cell), mines.size)
        }
        assertTrue(checked > 1000, "genug Frames geprüft: $checked")
        assertTrue(pulsed, "die Zone hat tatsächlich geatmet")
    }

    @Test
    fun `unter PULS atmet nur die Zone, die Kette steht`() {
        // Je Falle (Mitte) dieselben Winkel in jedem Frame, solange die
        // Zone nicht in die Kette hineinreicht.
        val seen = HashMap<Float, List<Float>>()
        var pulsed = false
        val checked = eachTrapFrame(setOf(Twist.FAKE, Twist.PULSE)) { game, mines ->
            if (touchesZone(game)) return@eachTrapFrame
            if (game.effectiveZoneHalf() < game.zoneHalfWidth * 0.8f) pulsed = true
            val angles = mines.map { it.angle }
            val first = seen.getOrPut(game.fakeZoneCenter * 1000f + game.zoneHalfWidth) { angles }
            assertEquals(first, angles, "Die Kette hat sich unter PULS bewegt")
        }
        assertTrue(checked > 1000, "genug Frames geprüft: $checked")
        assertTrue(pulsed, "die Zone hat tatsächlich geatmet")
    }

    @Test
    fun `die Minen sind in jeder Falle gleich groß, rote eine Stufe größer`() {
        for (t in tracks) {
            val sizes = HashSet<Pair<Int, Int>>()
            for (twists in listOf(setOf(Twist.FAKE), setOf(Twist.FAKE, Twist.PULSE))) {
                eachTrapFrameWhilePlaying(twists) { game ->
                    val trap = layout(game, t)
                    sizes.add(trap.px to trap.redPx)
                }
            }
            assertEquals(1, sizes.size, "Minengrößen schwanken (${t.name}): $sizes")
            val (px, red) = sizes.single()
            assertEquals(px + 1, red, "Rot ist eine Stufe größer (${t.name})")
        }
    }

    @Test
    fun `die Minen liegen in der Breite der Falle und in Laufrichtung`() {
        eachTrapFrame(setOf(Twist.FAKE, Twist.PULSE)) { game, mines ->
            val half = game.fakeZoneHalf()
            val direction = TrapPaint.direction(game.fakeZoneCenter)
            var last = Float.NEGATIVE_INFINITY
            for (mine in mines) {
                val d = TimingGame.wrapToPi(mine.angle - game.fakeZoneCenter)
                assertTrue(abs(d) <= half + 1e-4f, "Mine außerhalb der Falle: $d > $half")
                assertTrue(d * direction > last, "Minen in Laufrichtung sortiert")
                last = d * direction
            }
        }
    }

    @Test
    fun `rot ist genau was die Maske sagt, im ersten Schritt eine Mine`() {
        var firstSteps = 0
        val checked = eachTrapFrame(setOf(Twist.FAKE, Twist.PULSE)) { game, mines ->
            if (touchesZone(game)) return@eachTrapFrame
            val count = TrapPaint.count(game.zoneHalfWidth, cell)
            val step = floor(game.zoneAge / TrapPaint.LIGHT_STEP_SECONDS).toInt()
            val mask = TrapPaint.redMask(count, step)
            assertEquals(mask, mines.map { it.red }, "Schritt $step")
            val period = count + (count + 1) / 2
            if (((step % period) + period) % period == 0) {
                assertEquals(1, mines.count { it.red }, "Schritt 0: genau eine Mine rot")
                assertTrue(mines.first().red, "Schritt 0: die erste Mine in Laufrichtung")
                firstSteps++
            }
        }
        assertTrue(checked > 1000, "genug Frames geprüft: $checked")
        assertTrue(firstSteps > 0, "Schritt 0 kam vor")
    }

    /**
     * Bildgrößen wie im Spiel: Bahnradius und Zellgröße für ein kleines
     * Telefon, ein übliches Telefon (1080×2340), ein Tablet und die Maße
     * des ScreenshotRenderers.
     */
    private val geometries = listOf(
        150f to 2f,
        388.8f to 10f,
        576f to 14f,
        259.2f to 7f
    )

    /** Eine Bahn auf dem Bild: Mitte, Radius und Zellgröße wie in drawTimingWorld. */
    private class Track(val name: String, val cx: Float, val cy: Float, val radius: Float, val cell: Float)

    /** Die Bahn eines Bildschirms [w]×[h], gerechnet wie drawTimingWorld. */
    private fun screen(w: Int, h: Int): Track {
        val (cx, cy, radius) = ringGeometry(Size(w.toFloat(), h.toFloat()))
        return Track("${w}x$h", cx, cy, radius, floor(h / 220f).coerceAtLeast(2f))
    }

    /** Die Telefone aus der Meldung und das kleine Format der Bilder. */
    private val screens = listOf(screen(1080, 2400), screen(1080, 2340), screen(720, 1280))

    private val tracks = geometries.map { (r, c) -> Track("r=$r", 0f, 0f, r, c) } + screens

    /** Die Pixel-Rechtecke der Kugel einer Mine, wie drawMineBody sie setzt. */
    private fun bodyRects(c: Offset, px: Int): List<Rect> {
        val u = px.toFloat()
        val ox = (c.x - u * TrapPaint.MINE_SIZE / 2f).roundToInt().toFloat()
        val oy = (c.y - u * TrapPaint.MINE_SIZE / 2f).roundToInt().toFloat()
        val out = ArrayList<Rect>()
        for (r in 0 until TrapPaint.MINE_SIZE) for (k in 0 until TrapPaint.MINE_SIZE) {
            if (TrapPaint.MINE[r][k] == '.') continue
            out.add(Rect(ox + k * u, oy + r * u, ox + (k + 1) * u, oy + (r + 1) * u))
        }
        return out
    }

    private fun Rect.hits(o: Rect): Boolean =
        left < o.right && o.left < right && top < o.bottom && o.top < bottom

    private fun Track.at(angle: Float): Offset = Offset(cx + cos(angle) * radius, cy + sin(angle) * radius)

    /** Der Sandblock [k], wie drawTrack ihn ins Raster legt (sandBlock). */
    private fun Track.sand(k: Int): TrackBlock {
        val p = at(trackSlotAngle(k, segments))
        return sandBlock(p.x, p.y, cell)
    }

    /** Die Minen, wie drawTrack sie auf [t] legt. */
    private fun layout(game: TimingGame, t: Track): TrapLayout =
        trapLayout(game, segments, game.effectiveZoneHalf(), t.radius, t.cell)

    /** Die Plätze für Sand: jeder Block außerhalb von Zone und Falle (Regel wie in drawTrack). */
    private fun sandSlots(game: TimingGame): List<Int> = (0 until segments).filter { k ->
        val a = trackSlotAngle(k, segments)
        abs(TimingGame.wrapToPi(a - game.zoneCenter)) > game.effectiveZoneHalf() &&
            !(abs(TimingGame.wrapToPi(a - game.fakeZoneCenter)) <= game.fakeZoneHalf())
    }

    /**
     * Die Sandblöcke, die drawTrack auf [t] wirklich zeichnet: [sandSlots]
     * ohne die, an die im Notfall eine Mine heranreicht (mineTouchesBlock).
     */
    private fun drawnSand(game: TimingGame, t: Track, trap: TrapLayout): List<Int> {
        val centers = trap.mines.map { t.at(it.angle) }
        return sandSlots(game).filter { k ->
            val b = t.sand(k)
            centers.none { mineTouchesBlock(it.x - b.centerX, it.y - b.centerY, trap.px, b.outer / 2f) }
        }
    }

    /**
     * Keine Kugel kommt einer anderen näher als eine Randbreite. Rote Minen
     * sind größer ([TrapLayout.redPx]): Ihre Kugel darf den Rand einer
     * schwarzen Nachbarin überdecken, aber nie deren Kugel; zwei rote
     * Minen dürfen sich berühren.
     */
    private fun assertMinesApart(game: TimingGame, t: Track, trap: TrapLayout = layout(game, t)) {
        val px = trap.px
        assertTrue(px in 1..minePixel(t.cell), "Pixelmaß $px")
        assertTrue(trap.redPx == px || trap.redPx == px + 1, "Rote Minen ${trap.redPx} bei $px")
        val rim = mineRim(px).toFloat()
        val centers = trap.mines.map { t.at(it.angle) }
        val red = trap.mines.map { it.red }
        val reach = 2f * (TrapPaint.MINE_SIZE * trap.redPx + 2f * rim)
        val bodies = centers.mapIndexed { i, c -> bodyRects(c, if (red[i]) trap.redPx else px) }
        // Zwischen zwei schwarzen Kugeln bleibt mindestens eine Randbreite.
        val grownBodies = bodies.map { rects ->
            rects.map { Rect(it.left - rim, it.top - rim, it.right + rim, it.bottom + rim) }
        }
        for (i in bodies.indices) for (j in i + 1 until bodies.size) {
            if ((centers[i] - centers[j]).getDistance() > reach) continue
            if (red[i] && red[j]) continue
            val margin = if (red[i] || red[j]) bodies[i] else grownBodies[i]
            for (a in margin) for (b in bodies[j]) assertTrue(
                !a.hits(b),
                "Minen $i/$j überdecken sich (${t.name}, cell=${t.cell}, px=$px, rot=${trap.redPx}, " +
                    "Breite ${game.fakeZoneHalf()})"
            )
        }
    }

    /**
     * Kein gezeichneter Sandblock berührt die Kugel einer Mine, und der
     * helle Rand reicht höchstens auf den dunklen Umriss des Blocks, nie
     * auf seine Sandfläche (außen 3 Zellen minus zwei Rasterstufen, an der
     * gerundeten Lage — wie sandBlock und drawTrack).
     */
    private fun assertSandClear(game: TimingGame, t: Track, trap: TrapLayout = layout(game, t)) {
        val px = trap.px
        val rim = mineRim(px).toFloat()
        val blockHalf = t.cell * 3f / 2f
        val centers = trap.mines.map { t.at(it.angle) }
        val reach = (TrapPaint.MINE_SIZE * trap.redPx / 2f + rim + blockHalf) * 1.5f + 2f + t.cell
        // Ein Viertelpixel Luft: Block und Mine teilen sich keinen Bildpunkt.
        fun square(c: Offset, half: Float) =
            Rect(c.x - half - 0.25f, c.y - half - 0.25f, c.x + half + 0.25f, c.y + half + 0.25f)
        for (k in drawnSand(game, t, trap)) {
            val s = t.sand(k)
            val b = Offset(s.centerX, s.centerY)
            val block = square(b, s.outer / 2f)
            val face = square(b, s.inner / 2f)
            for ((i, c) in centers.withIndex()) {
                if ((c - b).getDistance() > reach) continue
                if (trap.mines[i].red) {
                    // Rote Minen sind größer: Ihre Kugel darf auf den dunklen
                    // Umriss reichen, nie auf die Sandfläche.
                    for (m in bodyRects(c, trap.redPx)) assertTrue(
                        !face.hits(m),
                        "Rote Mine auf dem Sand von Block $k (${t.name}, rot=${trap.redPx})"
                    )
                    continue
                }
                for (m in bodyRects(c, px)) {
                    assertTrue(
                        !block.hits(m),
                        "Sandblock $k unter einer Mine (${t.name}, px=$px, Breite ${game.fakeZoneHalf()})"
                    )
                    val grown = Rect(m.left - rim, m.top - rim, m.right + rim, m.bottom + rim)
                    assertTrue(
                        !face.hits(grown),
                        "Minenrand auf dem Sand von Block $k (${t.name}, px=$px)"
                    )
                }
            }
        }
    }

    @Test
    fun `die Kugeln benachbarter Minen berühren sich nie, auch nicht unter PULS`() {
        for (t in tracks) {
            var narrow = false
            eachTrapFrame(setOf(Twist.FAKE, Twist.PULSE), seeds = 1L..30L, frames = 300) { game, _ ->
                if (game.effectiveZoneHalf() < game.zoneHalfWidth * 0.7f) narrow = true
                assertMinesApart(game, t)
            }
            assertTrue(narrow, "die Zone war eng (${t.name})")
            eachTrapFrame(setOf(Twist.FAKE), seeds = 1L..20L, frames = 300) { game, _ ->
                assertMinesApart(game, t)
            }
        }
    }

    @Test
    fun `keine Mine liegt auf einem Sandblock`() {
        // Früher blieben Sandblöcke neben der Kette frei, wenn eine Mine sie
        // berührt hätte — das war die große Lücke. Heute bleibt nur frei,
        // was in der Falle liegt, und trotzdem berührt keine Mine den Sand.
        for (t in tracks) {
            eachTrapFrame(setOf(Twist.FAKE, Twist.PULSE), seeds = 1L..30L, frames = 300) { game, _ ->
                assertSandClear(game, t)
            }
            eachTrapFrame(setOf(Twist.FAKE), seeds = 1L..20L, frames = 300) { game, _ ->
                assertSandClear(game, t)
            }
        }
    }

    @Test
    fun `auch schmale Fallen mit wenigen Minen überdecken nichts`() {
        for (twists in listOf(setOf(Twist.FAKE), setOf(Twist.FAKE, Twist.PULSE))) {
            val counts = eachTrapFrameWhilePlaying(twists) { game ->
                for (t in tracks) {
                    val trap = layout(game, t)
                    assertMinesApart(game, t, trap)
                    assertSandClear(game, t, trap)
                }
            }
            assertTrue(7 in counts && 2 in counts, "Fallen mit sieben bis zwei Minen geprüft: $counts ($twists)")
        }
    }

    /**
     * Die Lücke zwischen den Enden der Kette und dem nächsten gezeichneten
     * Sandblock, in Blockabständen (Mitte zu Mitte), dazu der Abstand der
     * Minen in der Kette.
     */
    private class EndGaps(
        val before: Float,
        val after: Float,
        val pitch: Float,
        val count: Int,
        val hidden: Int
    )

    private fun endGaps(game: TimingGame, t: Track): EndGaps {
        val trap = layout(game, t)
        val rel = trap.mines.map { TimingGame.wrapToPi(it.angle - game.fakeZoneCenter) }.sorted()
        val drawn = drawnSand(game, t, trap)
        val sand = drawn.map {
            TimingGame.wrapToPi(trackSlotAngle(it, segments) - game.fakeZoneCenter)
        }
        val before = sand.filter { it < rel.first() }.max()
        val after = sand.filter { it > rel.last() }.min()
        return EndGaps(
            before = (rel.first() - before) / cell,
            after = (after - rel.last()) / cell,
            pitch = if (rel.size > 1) (rel[1] - rel[0]) / cell else 1f,
            count = rel.size,
            hidden = sandSlots(game).size - drawn.size
        )
    }

    @Test
    fun `zwischen Kette und Sand liegt ein Blockabstand, wie zwischen zwei Sandblöcken`() {
        for (t in screens) {
            var exact = 0
            var frames = 0
            fun check(game: TimingGame) {
                if (touchesZone(game)) return
                val g = endGaps(game, t)
                assertEquals(0, g.hidden, "kein Sandblock neben der Kette fällt weg (${t.name})")
                // Belegt die Falle einen Block mehr, als sie Minen hat, rücken
                // Minen und Lücken gleichmäßig um höchstens 1/(n+1) auseinander.
                val loose = 1f / (g.count + 1) + 0.01f
                for ((side, gap) in listOf("vorn" to g.before, "hinten" to g.after)) {
                    assertTrue(
                        gap >= 0.99f && gap <= 1f + loose,
                        "Lücke $side ${gap}× Blockabstand statt 1 (${t.name}, ${g.count} Minen)"
                    )
                    // Die Lücke hat denselben Takt wie die Kette.
                    assertEquals(g.pitch, gap, 0.01f, "Lücke $side ungleich Takt der Minen (${t.name})")
                }
                if (abs(g.before - 1f) < 0.01f && abs(g.after - 1f) < 0.01f) exact++
                frames++
            }
            eachTrapFrame(setOf(Twist.FAKE)) { game, _ -> check(game) }
            val counts = eachTrapFrameWhilePlaying(setOf(Twist.FAKE)) { check(it) }
            assertTrue(7 in counts && 2 in counts, "Fallen mit sieben bis zwei Minen geprüft: $counts")
            // Meist belegt die Falle genau so viele Blöcke, wie sie Minen trägt.
            assertTrue(exact * 2 > frames, "genau ein Blockabstand in $exact von $frames Frames (${t.name})")
        }
    }

    @Test
    fun `ohne PULS ist eine Mine fast so groß wie ein Sandblock`() {
        for (t in screens) {
            eachTrapFrame(setOf(Twist.FAKE), seeds = 1L..10L) { game, _ ->
                val px = layout(game, t).px
                val block = 3f * t.cell
                assertTrue(
                    TrapPaint.MINE_SIZE * px >= 0.9f * block,
                    "Mine ${TrapPaint.MINE_SIZE * px} px, Block $block px (${t.name})"
                )
            }
        }
    }

    @Test
    fun `auf dem 1080x2340-Telefon ist eine Mine groesser als ein Sandblock`() {
        // Robins Telefon: Früher schrumpften die Minen hier auf Sprite-Pixel
        // 4 (28 px) und wirkten kleiner als der Sand (30 px). Seit der Rand
        // auf dem Umriss des Sandblocks liegen darf, sind es 5 (35 px).
        val t = screens.first { it.name == "1080x2340" }
        eachTrapFrame(setOf(Twist.FAKE), seeds = 1L..10L) { game, _ ->
            assertEquals(5, layout(game, t).px, "Sprite-Pixel der Minen")
        }
    }

    @Test
    fun `rote Minen sind eine Pixelstufe groesser, wo es passt`() {
        // Das Lauflicht wechselt nicht nur die Farbe, sondern auch die
        // Größe. Ohne PULS passt das auf den Telefonen immer; unter PULS
        // nur, wenn die Kette nicht zu eng wird — sonst bleibt es bei px.
        for (t in screens) {
            var roteGesehen = false
            eachTrapFrame(setOf(Twist.FAKE), seeds = 1L..10L) { game, _ ->
                val trap = layout(game, t)
                assertEquals(trap.px + 1, trap.redPx, "rote Mine ohne PULS (${t.name})")
                if (trap.mines.any { it.red }) roteGesehen = true
            }
            assertTrue(roteGesehen, "kein rotes Lauflicht gesehen (${t.name})")
        }
        // Robins Telefon: schwarz 5, rot 6 Sprite-Pixel (35 bzw. 42 px).
        val phone = screens.first { it.name == "1080x2340" }
        eachTrapFrame(setOf(Twist.FAKE), seeds = 1L..5L) { game, _ ->
            assertEquals(6, layout(game, phone).redPx)
        }
    }

    @Test
    fun `ohne Falle gibt es keine Minen`() {
        val game = TimingGame(Random(1L)).apply { twistOverride = emptySet() }
        game.start()
        assertTrue(trapMines(game, segments, game.effectiveZoneHalf()).isEmpty())
    }

    @Test
    fun `das Lauflicht zieht keine Zufallszahl`() {
        // Zwei gleiche Spiele: eins wird zusätzlich gezeichnet, danach
        // müssen beide denselben Verlauf haben.
        val a = gameWithTrap()
        val b = gameWithTrap()
        repeat(600) {
            trapMines(a, segments, a.effectiveZoneHalf())
            a.update(1f / 120f)
            b.update(1f / 120f)
            if (a.isInZone) a.tap()
            if (b.isInZone) b.tap()
        }
        assertEquals(b.zoneCenter, a.zoneCenter, 0f)
        assertEquals(b.score, a.score)
    }

    @Test
    fun `fillTrapMines stimmt bitgenau mit trapLayout ueberein`() {
        val fx = FxState()
        val formats = listOf(1080f to 2340f, 720f to 1280f)
        for ((w, h) in formats) {
            val (cx, cy, radius) = ringGeometry(Size(w, h))
            val cellSize = floor(h / 220f).coerceAtLeast(2f)
            for (twists in listOf(setOf(Twist.FAKE), setOf(Twist.FAKE, Twist.PULSE))) {
                for (seed in 1L..20L) {
                    val game = TimingGame(Random(seed)).apply { twistOverride = twists }
                    game.start()
                    var frame = 0
                    while (game.phase == GamePhase.RUNNING && frame < 240) {
                        if (frame % 10 == 0) {
                            val zoneHalf = game.effectiveZoneHalf()
                            val expectedCount: Int
                            val expectedPx: Int
                            val expectedRedPx: Int
                            val expectedMines: List<TrapMine>
                            if (game.hasFakeZone) {
                                val layout = trapLayout(game, segments, zoneHalf, radius, cellSize)
                                expectedCount = layout.mines.size
                                expectedPx = layout.px
                                expectedRedPx = layout.redPx
                                expectedMines = layout.mines
                            } else {
                                expectedCount = 0
                                expectedPx = 0
                                expectedRedPx = 0
                                expectedMines = emptyList()
                            }
                            val actualCount = fillTrapMines(game, segments, zoneHalf, cx, cy, radius, cellSize, fx)
                            assertEquals(expectedCount, actualCount, "count w=$w seed=$seed frame=$frame twists=$twists")
                            assertEquals(expectedPx, fx.trapMinePx)
                            assertEquals(expectedRedPx, fx.trapMineRedPx)
                            for (i in 0 until actualCount) {
                                val mine = expectedMines[i]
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
    }
}
