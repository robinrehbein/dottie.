package de.robinrehbein.punkt.ui.data

import de.robinrehbein.punkt.game.RunFacts
import de.robinrehbein.punkt.ui.screens.showsNewDailyBest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Wann ein Daily-Lauf den eigenen Tagesstand übertroffen hat. */
class DailyBestTest {

    private fun GameStore.lauf(day: Long, score: Int, daily: Boolean = true) = bankRun(
        FinishedRun(
            epochDay = day,
            month = 6,
            year = 2026,
            facts = RunFacts(score = score, perfectHits = 0, maxPerfectStreak = 0, blindHits = 0, daily = daily)
        )
    ).dailyBestBeaten

    @Test
    fun `erst der zweite Lauf des Tages kann den Tag schlagen`() {
        val store = GameStore(FakeKeyValueStore())
        assertFalse(store.lauf(DAY, 5), "der erste Lauf hat nichts zu schlagen")
        assertFalse(store.lauf(DAY, 5), "gleich gut ist nicht besser")
        assertFalse(store.lauf(DAY, 30, daily = false), "ein freier Lauf zählt nicht")
        assertTrue(store.lauf(DAY, 8))
        assertFalse(store.lauf(DAY + 1, 9), "am nächsten Tag beginnt alles neu")
    }

    @Test
    fun `ein Lauf von gestern zaehlt nach Mitternacht nicht gegen heute`() {
        val store = GameStore(FakeKeyValueStore())
        store.lauf(DAY, 5)
        // Die Uhr hat nach Mitternacht schon eine Daily gebracht; der hier
        // vor Mitternacht begonnene Lauf gehört noch zu gestern.
        store.lauf(DAY + 1, 3)
        assertFalse(store.lauf(DAY, 9))
        assertEquals(3, store.dailyBest)
    }

    @Test
    fun `kein Tagesrekord neben dem Rekord und keiner nach besserem Abgleich`() {
        assertTrue(showsNewDailyBest(beaten = true, isNewRecord = false, score = 8, dailyBest = 8))
        assertFalse(showsNewDailyBest(beaten = false, isNewRecord = false, score = 8, dailyBest = 8))
        assertFalse(showsNewDailyBest(beaten = true, isNewRecord = true, score = 8, dailyBest = 8))
        assertFalse(showsNewDailyBest(beaten = true, isNewRecord = false, score = 8, dailyBest = 12))
    }

    private companion object {
        const val DAY = 20_000L
    }
}
