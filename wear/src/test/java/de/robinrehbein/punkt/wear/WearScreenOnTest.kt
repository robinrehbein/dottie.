package de.robinrehbein.punkt.wear

import de.robinrehbein.punkt.game.GamePhase
import org.junit.Assert.assertEquals
import org.junit.Test

class WearScreenOnTest {

    @Test
    fun screenStaysOnOnlyDuringARun() {
        assertEquals(
            setOf(GamePhase.RUNNING, GamePhase.DYING),
            GamePhase.entries.filter(::keepsScreenOn).toSet()
        )
    }
}
