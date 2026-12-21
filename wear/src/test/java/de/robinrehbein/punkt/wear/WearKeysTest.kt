package de.robinrehbein.punkt.wear

import android.view.KeyEvent
import de.robinrehbein.punkt.game.GamePhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Die Tastenbelegung der Uhr (WearKeys): Multifunktionstasten tippen
 * immer, ZURÜCK nur im laufenden Lauf, die Home-Taste nie. Die Keycodes
 * sind Konstanten und stehen auch im Unit-Test ohne Android bereit.
 */
class WearKeysTest {

    private fun down(
        key: Int,
        phase: GamePhase,
        repeat: Int = 0,
        elapsed: Float = 5f,
        picker: Boolean = false,
        physical: Boolean = true,
        backTaps: Boolean = true
    ) = WearKeys.onDown(key, repeat, phase, elapsed, picker, physical, backTaps)

    private val stems = listOf(KeyEvent.KEYCODE_STEM_1, KeyEvent.KEYCODE_STEM_2, KeyEvent.KEYCODE_STEM_3)

    @Test
    fun `Multifunktionstasten tippen in jeder Phase`() {
        for (key in stems) for (phase in GamePhase.entries) {
            assertEquals("$key in $phase", WearKeyAction.TAP, down(key, phase))
        }
    }

    @Test
    fun `Eine gehaltene Taste tippt nie ein zweites Mal`() {
        for (key in stems) assertEquals(WearKeyAction.SWALLOW, down(key, GamePhase.RUNNING, repeat = 1))
        assertEquals(WearKeyAction.SWALLOW, down(KeyEvent.KEYCODE_BACK, GamePhase.RUNNING, repeat = 3))
    }

    @Test
    fun `Im offenen Waehler bestaetigen Taste und Zurueck`() {
        for (key in stems) assertEquals(WearKeyAction.CONFIRM_PICKER, down(key, GamePhase.READY, picker = true))
        assertEquals(
            WearKeyAction.CONFIRM_PICKER,
            down(KeyEvent.KEYCODE_BACK, GamePhase.READY, picker = true)
        )
    }

    @Test
    fun `Zurueck tippt nur im laufenden Lauf`() {
        assertEquals(WearKeyAction.TAP, down(KeyEvent.KEYCODE_BACK, GamePhase.RUNNING))
        assertEquals(WearKeyAction.SYSTEM, down(KeyEvent.KEYCODE_BACK, GamePhase.READY))
    }

    @Test
    fun `Zurueck direkt nach dem Tod schliesst die App nicht`() {
        // Wer mit Zurück getippt hat und gestorben ist, drückt gerade noch
        // einmal: Sturz und Neustart-Sperre schlucken die Taste.
        assertEquals(WearKeyAction.SWALLOW, down(KeyEvent.KEYCODE_BACK, GamePhase.DYING))
        assertEquals(WearKeyAction.SWALLOW, down(KeyEvent.KEYCODE_BACK, GamePhase.OVER, elapsed = 0.2f))
        assertEquals(
            WearKeyAction.SYSTEM,
            down(KeyEvent.KEYCODE_BACK, GamePhase.OVER, elapsed = WearKeys.BACK_GRACE_SECONDS)
        )
    }

    @Test
    fun `Ein vom System erzeugtes Zurueck bleibt Zurueck`() {
        assertEquals(WearKeyAction.SYSTEM, down(KeyEvent.KEYCODE_BACK, GamePhase.RUNNING, physical = false))
    }

    @Test
    fun `Ohne Zurueck-Tipp bleibt Zurueck immer Zurueck`() {
        for (phase in GamePhase.entries) {
            assertEquals(WearKeyAction.SYSTEM, down(KeyEvent.KEYCODE_BACK, phase, backTaps = false))
        }
    }

    @Test
    fun `Home und alle anderen Tasten gehen unveraendert ans System`() {
        for (key in listOf(KeyEvent.KEYCODE_STEM_PRIMARY, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_ENTER)) {
            for (phase in GamePhase.entries) {
                assertEquals("$key in $phase", WearKeyAction.SYSTEM, down(key, phase))
                assertEquals("$key im Waehler", WearKeyAction.SYSTEM, down(key, phase, picker = true))
            }
        }
    }

    @Test
    fun `Nicht-endliche elapsed-Werte in OVER schlucken Zurueck`() {
        assertEquals(WearKeyAction.SWALLOW, down(KeyEvent.KEYCODE_BACK, GamePhase.OVER, elapsed = Float.NaN))
    }

    @Test
    fun `RotaryAccumulator behaelt Bruchteile und buendelt Mehrfach-Rasten im Waehler`() {
        val acc = WearRotaryAccumulator()
        assertEquals(WearRotaryAction.None, acc.onScroll(0.6f, pickerOpen = true, nowMs = 100L))
        // 0.6 + 0.6 = 1.2 -> 1 Schritt, Rest 0.2 bleibt erhalten.
        assertEquals(WearRotaryAction.MovePicker(1), acc.onScroll(0.6f, pickerOpen = true, nowMs = 110L))
        // 0.2 + 0.85 = 1.05 -> 1 Schritt, Rest ~0.05.
        assertEquals(WearRotaryAction.MovePicker(1), acc.onScroll(0.85f, pickerOpen = true, nowMs = 120L))

        // Gebündelte Mehrfach-Rasten behalten ebenfalls den Rest.
        val multi = WearRotaryAccumulator()
        assertEquals(WearRotaryAction.MovePicker(2), multi.onScroll(2.6f, pickerOpen = true, nowMs = 100L))
        assertEquals(WearRotaryAction.MovePicker(1), multi.onScroll(0.5f, pickerOpen = true, nowMs = 110L))

        // Richtungswechsel verwirft den alten Rest.
        assertEquals(WearRotaryAction.MovePicker(-1), multi.onScroll(-1.2f, pickerOpen = true, nowMs = 120L))

        // Ausreißer wird gedeckelt und nullt den Rest.
        assertEquals(WearRotaryAction.MovePicker(5), multi.onScroll(50f, pickerOpen = true, nowMs = 130L))
        assertEquals(WearRotaryAction.None, multi.onScroll(0.2f, pickerOpen = true, nowMs = 140L))
    }

    @Test
    fun `RotaryAccumulator verwirft Reste beim Wechsel zwischen Waehler und Spiel`() {
        val acc = WearRotaryAccumulator()
        assertEquals(WearRotaryAction.None, acc.onScroll(0.8f, pickerOpen = true, nowMs = 100L))
        assertEquals(WearRotaryAction.None, acc.onScroll(0.5f, pickerOpen = false, nowMs = 110L))

        acc.reset()
        assertEquals(WearRotaryAction.None, acc.onScroll(0.8f, pickerOpen = false, nowMs = 120L))
        assertEquals(WearRotaryAction.None, acc.onScroll(0.5f, pickerOpen = true, nowMs = 130L))
    }

    @Test
    fun `RotaryAccumulator entprellt Spiel-Taps ohne den ersten Tap zu schlucken`() {
        val acc = WearRotaryAccumulator(tapDebounceMs = 250L)
        assertEquals(WearRotaryAction.Tap, acc.onScroll(1f, pickerOpen = false, nowMs = 0L))
        assertEquals(WearRotaryAction.None, acc.onScroll(1f, pickerOpen = false, nowMs = 100L))
        assertEquals(WearRotaryAction.None, acc.onScroll(1f, pickerOpen = false, nowMs = 249L))
        assertEquals(WearRotaryAction.Tap, acc.onScroll(1f, pickerOpen = false, nowMs = 250L))

        // Uhrzeit-Rücksprung sperrt Taps nicht aus.
        assertEquals(WearRotaryAction.Tap, acc.onScroll(-1f, pickerOpen = false, nowMs = 50L))

        // Ungültige und Null-Deltas stören den gesammelten Rest nicht.
        assertEquals(WearRotaryAction.None, acc.onScroll(0.6f, pickerOpen = false, nowMs = 400L))
        assertEquals(WearRotaryAction.None, acc.onScroll(Float.NaN, pickerOpen = false, nowMs = 410L))
        assertEquals(WearRotaryAction.None, acc.onScroll(Float.POSITIVE_INFINITY, pickerOpen = false, nowMs = 420L))
        assertEquals(WearRotaryAction.None, acc.onScroll(Float.NEGATIVE_INFINITY, pickerOpen = false, nowMs = 430L))
        assertEquals(WearRotaryAction.None, acc.onScroll(0f, pickerOpen = false, nowMs = 440L))
        assertEquals(WearRotaryAction.Tap, acc.onScroll(0.5f, pickerOpen = false, nowMs = 450L))

        // reset() leert sowohl Rest als auch Entprellzeitstempel.
        assertEquals(WearRotaryAction.None, acc.onScroll(0.7f, pickerOpen = false, nowMs = 460L))
        acc.reset()
        assertEquals(WearRotaryAction.None, acc.onScroll(0.4f, pickerOpen = false, nowMs = 470L))
        assertEquals(WearRotaryAction.Tap, acc.onScroll(0.6f, pickerOpen = false, nowMs = 480L))
    }

    @Test
    fun `System-Zurueck wird nur bei offenem Waehler abgefangen`() {
        assertTrue(WearKeys.shouldInterceptSystemBack(pickerOpen = true))
        assertFalse(WearKeys.shouldInterceptSystemBack(pickerOpen = false))
    }
}
