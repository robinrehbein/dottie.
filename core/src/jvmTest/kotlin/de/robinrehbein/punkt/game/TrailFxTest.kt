package de.robinrehbein.punkt.game

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrailFxTest {

    private val trails = TrailId.entries.filter { it != TrailId.KEINE }
    private val rects = TrailRects()

    /** Ein Vogel, der mit [speed] fliegt; Maße wie auf 1080×2340. */
    private inner class Flight(val id: TrailId, val speed: Float = 3f, val still: Boolean = false, val playing: Boolean = false) {
        val fx = TrailFx()
        var angle = 1f
        var direction = 1
        var elapsed = 0f

        fun fly(seconds: Float, visible: Boolean = true, each: () -> Unit = {}): Flight {
            repeat((seconds / DT).toInt()) {
                angle = TimingGame.wrapTwoPi(angle + direction * speed * DT)
                elapsed += DT
                fx.step(id, angle, direction, elapsed, R / RADIUS, visible, still, playing)
                fx.draw(rects, CX, CY, RADIUS, R)
                each()
            }
            return this
        }
    }

    private fun picture(): List<Float> = (0 until rects.count).flatMap {
        listOf(rects.x[it], rects.y[it], rects.w[it], rects.alpha[it], rects.argb[it].toFloat())
    }

    @Test
    fun `jede Spur zeichnet etwas, KEINE nichts`() {
        trails.forEach {
            Flight(it).fly(1f)
            assertTrue("$it bleibt leer", rects.count > 0)
        }
        Flight(TrailId.KEINE).fly(1f)
        assertEquals(0, rects.count)
    }

    @Test
    fun `alle Farben sind deckend und fern vom Zonengrün`() {
        val greens = listOf(0xFF74BF2EL, 0xFF9DE85AL)
        trails.forEach { id ->
            Flight(id).fly(3f) {
                for (i in 0 until rects.count) {
                    val c = rects.argb[i]
                    assertEquals("$id", 0xFFL, c shr 24)
                    greens.forEach { assertTrue("$id ${c.toString(16)}", distance(c, it) >= 60f) }
                }
            }
        }
    }

    @Test
    fun `was auf der Bahn liegt, bleibt dort liegen`() {
        // Der Kern der Sache: Eine Spur wird nicht hinterhergezogen.
        listOf(TrailId.SCHATTEN, TrailId.STERNE, TrailId.EIS, TrailId.FEUER).forEach { id ->
            val flight = Flight(id, speed = 2f, still = true).fly(1f)
            val before = HashSet<Pair<Float, Float>>()
            for (i in 0 until rects.count) before += rects.x[i] to rects.y[i]
            flight.fly(0.05f)
            val same = (0 until rects.count).count { (rects.x[it] to rects.y[it]) in before }
            assertTrue("$id wandert mit: $same von ${rects.count}", same > rects.count / 3)
        }
    }

    @Test
    fun `nach der Wende ist die Bahn voraus schnell frei`() {
        trails.forEach { id ->
            val flight = Flight(id, speed = TimingGame.MAX_SPEED).fly(1.5f)
            flight.direction = -1
            flight.fly(TrailFx.CLEAR_SECONDS + 3 * DT)
            // Bis zur frühesten Zone (1,1 rad) darf nur Dotties Nähe belegt sein.
            for (i in 0 until rects.count) {
                val x = rects.x[i] + rects.w[i] / 2f - CX
                val y = rects.y[i] + rects.h[i] / 2f - CY
                if (abs(hypot(x, y) - RADIUS) > R * 0.6f) continue
                val ahead = TimingGame.wrapToPi(flight.direction * (atan2(y, x) - flight.angle))
                assertTrue("$id liegt $ahead rad voraus", ahead < 0.75f || ahead > PI - 1.8f)
            }
        }
    }

    /** Wie weit hinter dem Vogel noch etwas liegt, im Mittel über eine Sekunde. */
    private fun length(id: TrailId, speed: Float, playing: Boolean): Float {
        val flight = Flight(id, speed, playing = playing).fly(1.5f)
        var sum = 0f
        var frames = 0
        flight.fly(1f) {
            var far = 0f
            for (i in 0 until rects.count) {
                val x = rects.x[i] + rects.w[i] / 2f - CX
                val y = rects.y[i] + rects.h[i] / 2f - CY
                far = maxOf(far, -TimingGame.wrapToPi(atan2(y, x) - flight.angle))
            }
            sum += far
            frames++
        }
        return sum / frames
    }

    @Test
    fun `im Spiel ist die Spur kurz und waechst nicht mit dem Tempo`() {
        trails.forEach { id ->
            val lengths = listOf(TimingGame.BASE_SPEED, 3.5f, TimingGame.MAX_SPEED).map { speed ->
                val playing = length(id, speed, playing = true)
                val share = playing / length(id, speed, playing = false)
                println("$id $speed $playing $share")
                // Blitz und Kosmos sind auch sonst nur ein Hof um Dottie.
                if (id != TrailId.BLITZ) assertTrue("$id bei $speed: Anteil $share", share < 0.68f)
                playing
            }
            assertTrue("$id: $lengths", lengths.max() < 1.3f)
            if (id != TrailId.BLITZ) assertTrue("$id waechst: $lengths", lengths.last() < lengths.first() * 1.3f)
        }
    }

    @Test
    fun `im Nebel entsteht nichts Neues`() {
        trails.forEach { id ->
            val flight = Flight(id).fly(1f)
            flight.fly(1.6f, visible = false)
            assertEquals("$id verrät den Vogel", 0, rects.count)
        }
    }

    @Test
    fun `der Ring laeuft auch beim Hoechsttempo nicht voll`() {
        trails.forEach { id ->
            val flight = Flight(id, speed = TimingGame.MAX_SPEED * 1.4f)
            flight.fly(4f) { assertTrue("$id: ${flight.fx.particles}", flight.fx.particles < 128) }
        }
    }

    @Test
    fun `Neustart und Sprung hinterlassen keinen Strich quer über die Bahn`() {
        val flight = Flight(TrailId.FEUER).fly(1f)
        flight.angle += 2.5f
        flight.fx.step(flight.id, flight.angle, 1, flight.elapsed + DT, R / RADIUS)
        assertEquals(0, flight.fx.particles)
    }

    @Test
    fun `mehrfaches Zeichnen desselben Bildes aendert nichts`() {
        trails.forEach { id ->
            val flight = Flight(id).fly(1f)
            val first = picture()
            flight.fx.step(id, flight.angle, 1, flight.elapsed, R / RADIUS)
            flight.fx.draw(rects, CX, CY, RADIUS, R)
            assertEquals("$id", first, picture())
        }
    }

    @Test
    fun `die Kacheln zeigen je Spur ein eigenes Bild`() {
        val seen = trails.map { id ->
            val r = TrailTile.of(id).rects(96f)
            assertTrue("$id leer", r.count > 0)
            (0 until r.count).map { r.x[it] to r.argb[it] }
        }
        assertEquals(seen.size, seen.toSet().size)
    }

    @Test
    fun `das Nachbild folgt dem geflogenen Weg um die Wende`() {
        val path = TrailPath()
        for (i in 0..20) path.record(1f + i * 0.05f) // bis 2,0
        for (i in 1..4) path.record(2f - i * 0.05f) // zurück bis 1,8
        assertEquals(1.9f, path.angleAt(0.1f, 1.8f, -1), 1e-3f)
        assertEquals(2.0f, path.angleAt(0.2f, 1.8f, -1), 1e-3f)
        assertEquals(1.7f, path.angleAt(0.5f, 1.8f, -1), 1e-3f)
    }

    @Test
    fun `ohne Weg rechnet das Nachbild gegen die Flugrichtung`() {
        assertEquals(0.7f, TrailPath().angleAt(0.3f, 1f, 1), 1e-6f)
        assertNotEquals(0.7f, TrailPath().angleAt(0.3f, 1f, -1), 1e-6f)
    }

    private fun distance(a: Long, b: Long): Float {
        var sum = 0f
        for (shift in intArrayOf(16, 8, 0)) {
            val d = (((a shr shift) and 0xFF) - ((b shr shift) and 0xFF)).toFloat()
            sum += d * d
        }
        return sqrt(sum)
    }

    private companion object {
        const val DT = 1f / 60f
        const val CX = 540f
        const val CY = 1030f
        const val RADIUS = 389f
        const val R = 61f
    }
}
