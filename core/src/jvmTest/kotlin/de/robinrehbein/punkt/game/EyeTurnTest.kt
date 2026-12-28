package de.robinrehbein.punkt.game

import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EyeTurnTest {

    private fun EyeTurn.look(game: TimingGame) =
        update(sin(game.angle) * game.direction <= 0f, game.elapsed)

    @Test
    fun `das erste Bild steht sofort richtig`() {
        val eye = EyeTurn()
        eye.update(targetRight = false, elapsed = 1f)
        assertEquals(0f, eye.value)
        assertEquals(0f, eye.pupil)
        eye.reset()
        assertEquals(1f, eye.value)
    }

    @Test
    fun `die Wende gleitet, die Pupille voraus`() {
        val eye = EyeTurn()
        var t = 1f
        eye.update(false, t)
        var last = 0f
        while (eye.value < 1f) {
            t += DT
            eye.update(true, t)
            assertTrue("Sprung um ${eye.value - last}", eye.value - last < 0.2f)
            assertTrue(eye.pupil >= eye.value)
            last = eye.value
        }
        assertEquals(1f + EyeTurn.TURN_SECONDS, t, 2 * DT)
        assertEquals(1f, eye.pupil)
    }

    @Test
    fun `kein Tap laesst das Auge springen, auch der erste nicht`() {
        // Der erste Treffer setzt die Spieluhr auf null und dreht zugleich um.
        val game = TimingGame(Random(7)).apply { twistOverride = emptySet() }
        val eye = EyeTurn()
        eye.look(game)
        var before = eye.value
        var hits = 0
        while (hits < 12) {
            repeat(4) {
                game.update(DT / 4)
                if (abs(game.relativeToZone()) < game.perfectHalf() * 0.5f) {
                    game.tap()
                    hits++
                }
            }
            eye.look(game)
            assertTrue("Treffer $hits: ${eye.value - before}", abs(eye.value - before) < 0.2f)
            before = eye.value
        }
        assertEquals(GamePhase.RUNNING, game.phase)
    }

    @Test
    fun `bei weniger Bewegung wechselt der Blick ohne Fahrt`() {
        val eye = EyeTurn()
        eye.update(false, 1f, still = true)
        eye.update(true, 1.02f, still = true)
        assertEquals(1f, eye.value)
    }

    private companion object {
        const val DT = 1f / 60f
    }
}
