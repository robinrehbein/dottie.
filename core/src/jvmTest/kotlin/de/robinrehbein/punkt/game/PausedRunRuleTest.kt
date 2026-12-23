package de.robinrehbein.punkt.game

import org.junit.Assert.assertEquals
import org.junit.Test

class PausedRunRuleTest {

    @Test
    fun `verbucht wird nur ein laufender Versuch mit Punkten`() {
        GamePhase.entries.forEach { phase ->
            assertEquals("$phase mit Punkten", phase == GamePhase.RUNNING, countsWhenPaused(phase, 1))
            assertEquals("$phase ohne Punkte", false, countsWhenPaused(phase, 0))
        }
    }
}
