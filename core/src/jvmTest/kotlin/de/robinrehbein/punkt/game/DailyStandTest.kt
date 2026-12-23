package de.robinrehbein.punkt.game

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Was von einem Daily-Stand gilt, wenn die Uhr des Geräts falsch ging. */
class DailyStandTest {

    private fun stand(vararg tage: Pair<Long, Int>) = DailyStand(
        day = tage.last().first,
        best = 9,
        streak = tage.last().second,
        log = DailyLog(tage.toMap()),
        jokerDays = emptySet()
    )

    @Test
    fun `ein Lauf im falschen Jahr kostet die Serie nicht`() {
        val falsch = stand(HEUTE - 1 to 40, HEUTE + 365 to 1)
        val heute = falsch.asOf(HEUTE)
        assertEquals(HEUTE - 1, heute.day)
        assertEquals(40, heute.streak)
        assertEquals("der Tagesbest gehoerte zum falschen Tag", 0, heute.best)
        assertEquals(setOf(HEUTE - 1), heute.log.streaks.keys)
    }

    @Test
    fun `heute schon gespielt bleibt heute gespielt`() {
        val hin = stand(HEUTE to 41, HEUTE + 365 to 1).asOf(HEUTE)
        assertEquals(HEUTE, hin.day)
        assertEquals(41, hin.streak)
    }

    @Test
    fun `ein Bestand ohne aeltere Tage faengt neu an`() {
        assertEquals(DailyStand(0L, 0, 0, DailyLog(), emptySet()), stand(HEUTE + 365 to 7).asOf(HEUTE))
    }

    @Test
    fun `ein naher Tag bindet weiter, sonst liesse sich eine Luecke nachholen`() {
        // Die 200er-Serie riss, danach wurde wieder gespielt. Uhr zurück
        // auf den ersten verpassten Tag: Er darf nicht nachholbar sein.
        val gerissen = stand(HEUTE - 4 to 200, HEUTE - 1 to 1, HEUTE to 2)
        assertEquals(gerissen, gerissen.asOf(HEUTE - 3))
        val knapp = stand(HEUTE - 1 to 200, HEUTE + DailyStand.WRONG_CLOCK_DAYS - 1 to 1)
        assertEquals(knapp, knapp.asOf(HEUTE))
        assertEquals(HEUTE - 1, knapp.asOf(HEUTE - 1).day)
    }

    @Test
    fun `eine nachgehende Uhr nimmt nichts zurueck`() {
        val echt = stand(HEUTE - 1 to 40, HEUTE to 41)
        for (falsch in listOf(0L, 10_957L, ClockGuard.RELEASE_DAY - 1)) {
            assertEquals(echt, echt.asOf(falsch))
        }
    }

    @Test
    fun `ein Joker aus der falschen Zukunft wird wieder frei, ein echter nicht`() {
        val falsch = stand(HEUTE - 3 to 5, HEUTE - 1 to 6, HEUTE + 100 to 1, HEUTE + 102 to 2)
            .copy(jokerDays = setOf(HEUTE - 2, HEUTE + 101))
        val heute = falsch.asOf(HEUTE)
        assertEquals(setOf(HEUTE - 2), heute.jokerDays)
        assertEquals(6, heute.streak)
    }

    /** Ein Daily-Lauf, wie ihn beide Geräte buchen. */
    private fun DailyStand.play(today: Long): DailyStand {
        val stand = asOf(today)
        if (today < stand.day) return this
        if (today == stand.day) return stand
        val streak = DailyChallenge.nextStreak(stand.day, stand.streak, today)
        return stand.copy(day = today, streak = streak, log = stand.log.with(today, streak))
    }

    @Test
    fun `wildes Stellen der Uhr zaehlt keinen Tag doppelt und keinen ungespielten`() {
        repeat(3_000) { seed ->
            val random = Random(seed)
            var stand = DailyStand(0L, 0, 0, DailyLog(), emptySet())
            val gespielt = mutableSetOf<Long>()
            var uhr = HEUTE + 200L
            repeat(80) {
                uhr = when (random.nextInt(6)) {
                    0 -> HEUTE + random.nextLong(0L, 400L)
                    1 -> uhr - 1
                    2 -> uhr
                    else -> uhr + 1
                }.coerceAtLeast(HEUTE)
                stand = stand.play(uhr)
                gespielt += uhr
                var kette = 0
                while (stand.day - kette in gespielt) kette++
                assertTrue("Seed $seed: ${stand.streak} > $kette", stand.streak <= kette)
            }
        }
    }

    private companion object {
        const val HEUTE = 21_000L
    }
}
