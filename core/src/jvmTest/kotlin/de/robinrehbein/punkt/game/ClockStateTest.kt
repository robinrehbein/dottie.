package de.robinrehbein.punkt.game

import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Beiseitelegen statt löschen, wenn Uhr und Speicher nicht zusammenpassen. */
class ClockStateTest {

    private fun leer() = ClockState(DailyStand(0L, 0, 0, DailyLog(), emptySet()), SeasonProgress(), Long.MIN_VALUE)

    /** Ein Daily-Lauf, wie ihn beide Geräte buchen. */
    private fun ClockState.play(today: Long): ClockState {
        val now = settle(today)
        if (today <= now.stand.day) return now
        val streak = DailyChallenge.nextStreak(now.stand.day, now.stand.streak, today)
        return now.copy(stand = now.stand.copy(day = today, best = 5, streak = streak, log = now.stand.log.with(today, streak)))
    }

    private fun ClockState.playAll(days: LongRange): ClockState = days.fold(this) { state, day -> state.play(day) }

    /** Speichern und Lesen, wie es zwischen zwei Starts geschieht. */
    private fun ClockState.reloaded() = copy(parking = ClockParking.decode(parking.encode()))

    @Test
    fun `was wartet, uebersteht das Speichern`() {
        val season = SeasonProgress(202_706, 0b101, setOf(1005))
        val state = leer().playAll(JUNI - 4..JUNI)
            .let { it.copy(stand = it.stand.copy(jokerDays = setOf(JUNI - 9, JUNI - 8)), season = season, lastPlayedDay = JUNI) }
            .settle(JANUAR)
        assertEquals(1, state.parking.stands.size)
        assertEquals(season, state.parking.season?.value)
        assertEquals(state, state.reloaded())
        assertEquals(ClockParking(), ClockParking.decode("quatsch;d|1;s|x|2|3;;p|"))
        assertEquals(ClockParking(), ClockParking.decode(null))
    }

    @Test
    fun `eine nachgehende Uhr laesst alles zurueckkommen`() {
        val echt = leer().playAll(JUNI - 99..JUNI)
        val zurueck = echt.playAll(JANUAR..JANUAR + 4).reloaded().settle(JUNI + 5)
        assertEquals(echt.stand, zurueck.stand)
    }

    @Test
    fun `der erreichte falsche Tag gilt weder als gespielt noch fuellt er eine Luecke`() {
        val falsch = JANUAR + 40
        var state = leer().playAll(JANUAR - 9..JANUAR).play(falsch)
        // Jeden Tag gespielt bis auf den, den die Uhr einmal zeigte.
        state = state.playAll(JANUAR + 1..falsch - 1)
        assertEquals(falsch - 1, state.stand.day)
        assertEquals("heute ist noch offen", falsch - 1, state.settle(falsch).stand.day)
        assertEquals("die Lücke bleibt eine", 1, state.settle(falsch).play(falsch + 1).stand.streak)
        assertEquals(50, state.play(falsch).stand.streak)
        assertTrue("nichts wartet mehr", state.settle(falsch).parking.stands.none { it.isAhead })
    }

    @Test
    fun `Hin- und Herstellen holt keine gerissene Serie zurueck`() {
        // 100 Tage bis R, dann gerissen und an R+5 neu angefangen.
        val riss = JUNI
        val gerissen = leer().playAll(riss - 99..riss).play(riss + 5)
        val fern = gerissen.play(riss + 45)
        for (start in listOf(gerissen, fern)) {
            for (zurueck in riss - 60..riss + 4) {
                for (weiter in listOf(null, riss, riss + 1)) {
                    var state = start.settle(zurueck).play(zurueck + 1)
                    if (weiter != null) state = state.settle(weiter)
                    state = state.playAll(riss + 1..riss + 6)
                    assertTrue("$zurueck $weiter: ${state.stand.streak}", state.stand.streak < 100)
                }
            }
        }
    }

    @Test
    fun `ein Lauf mit zurueckgestellter Uhr fuellt keine alte Luecke`() {
        val luecke = JUNI - 40
        val echt = leer().playAll(luecke - 50..luecke - 1).playAll(luecke + 1..JUNI)
        assertEquals(40, echt.stand.streak)
        assertEquals(41, echt.play(luecke).settle(JUNI + 1).play(JUNI + 1).stand.streak)
    }

    @Test
    fun `nach jedem Irrtum der Uhr gilt genau die echte Serie`() {
        repeat(4_000) { seed ->
            val random = Random(seed)
            var state = leer()
            var echt = leer()
            var heute = JUNI + random.nextLong(0L, 200L)
            repeat(4) {
                repeat(random.nextInt(1, 90)) {
                    heute++
                    state = state.settle(heute)
                    if (echt.stand.day == 0L || random.nextInt(12) > 0) {
                        state = state.play(heute)
                        echt = echt.play(heute)
                    }
                }
                // Die Uhr geht ein paar Tage falsch, vor oder nach. Vor
                // immer so weit, dass am Ende noch vier Wochen fehlen:
                // Ein näherer Tag bindet mit Absicht (siehe DailyStand.asOf).
                val fehler = if (random.nextBoolean()) random.nextLong(33L, 170L) else -random.nextLong(28L, 170L)
                repeat(random.nextInt(1, 6)) {
                    heute++
                    state = state.settle(heute + fehler).reloaded()
                    if (random.nextInt(3) > 0) state = state.play(heute + fehler)
                }
                heute++
                state = state.settle(heute)
                // Ohne den Tagesbest, den ein falscher Tag ablöste, und ohne
                // die ältesten Tage, die er aus dem Logbuch gedrängt hat.
                fun DailyStand.kern() = Triple(day, streak, log.streaks.filterKeys { it > day - 40 })
                assertEquals("Seed $seed, Fehler $fehler", echt.stand.kern(), state.stand.kern())
            }
        }
    }

    @Test
    fun `wildes Stellen belegt nie mehr, als gespielt wurde`() {
        repeat(3_000) { seed ->
            val random = Random(seed)
            var state = leer()
            val gespielt = mutableSetOf<Long>()
            var uhr = JUNI
            repeat(80) {
                uhr = when (random.nextInt(6)) {
                    0 -> JANUAR + random.nextLong(0L, 400L)
                    1 -> uhr - 1
                    2 -> uhr
                    else -> uhr + 1
                }
                state = if (random.nextInt(4) == 0) state.settle(uhr) else state.play(uhr).also { gespielt += uhr }
                var kette = 0
                while (state.stand.day - kette in gespielt) kette++
                assertTrue("Seed $seed: ${state.stand.streak} > $kette", state.stand.streak <= kette)
            }
        }
    }

    @Test
    fun `die Saison kommt nach einer nachgehenden Uhr zurueck, ein falscher Monat nicht`() {
        val juni = LocalDate.of(2027, 6, 10).toEpochDay()
        val echt = leer().copy(season = SeasonProgress(202_706, 0b1111))
        val nach = echt.settle(JANUAR).let { it.copy(season = it.season.played(JANUAR, 202_701)) }
        assertEquals(1, nach.season.days)
        assertEquals(echt.season, nach.reloaded().settle(juni).season)

        var vor = echt.settle(JANUAR)
        for (tag in JANUAR..juni) vor = vor.settle(tag)
        assertEquals(0, vor.season.days)
        assertEquals(null, vor.parking.season)
    }

    private companion object {
        /** 10. Januar und 10. Juni 2027. */
        val JANUAR = LocalDate.of(2027, 1, 10).toEpochDay()
        val JUNI = LocalDate.of(2027, 6, 10).toEpochDay()
    }
}
