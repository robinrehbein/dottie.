package de.robinrehbein.punkt.game

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Serien-Joker im Abgleich: Beide Geräte geben aus demselben Vorrat aus,
 * ohne einander zu fragen. Geprüft wird, dass dabei keine gedeckte Serie
 * reißt, kein ausgegebener Joker zurückkommt und keine Serie länger wird,
 * als sie wirklich war.
 */
class JokerSyncTest {

    private val SyncState.jokers: Int
        get() = DailyChallenge.jokerBalance(jokersEarned, jokerDays)

    /** Ein Daily-Lauf, wie ihn Telefon und Uhr buchen. */
    private fun SyncState.play(day: Long): SyncState {
        if (day <= dailyDay) return this
        val step = DailyChallenge.nextStreak(dailyDay, dailyStreak, day, jokers)
        return copy(
            dailyDay = day,
            dailyStreak = step.streak,
            bestDailyStreak = maxOf(bestDailyStreak, step.streak),
            jokerDays = jokerDays + DailyChallenge.bridgedDays(dailyDay, day, step.jokersUsed)
        )
    }

    private fun SyncState.earn(): SyncState =
        if (jokers >= DailyChallenge.MAX_JOKERS) this
        else copy(jokersEarned = DailyChallenge.jokersEarnedAfterReward(jokersEarned, jokerDays))

    @Test
    fun `nach verpasstem Tag zuerst auf der Uhr - der Joker des Telefons rettet die Serie`() {
        val telefon = SyncState(dailyDay = 10L, dailyStreak = 10, jokersEarned = 1)
        val uhr = SyncState().mergedWith(telefon)

        val gespielt = uhr.play(12L)
        assertEquals(11, gespielt.dailyStreak)
        assertEquals(setOf(11L), gespielt.jokerDays)

        val merged = telefon.mergedWith(gespielt)
        assertEquals(11, merged.dailyStreak)
        assertEquals("der Joker ist ausgegeben", 0, merged.jokers)
    }

    @Test
    fun `dieselbe Luecke auf beiden Geraeten kostet einen Joker`() {
        val start = SyncState(dailyDay = 10L, dailyStreak = 10, jokersEarned = 2)
        val merged = start.play(12L).mergedWith(start.play(12L))
        assertEquals(11, merged.dailyStreak)
        assertEquals(setOf(11L), merged.jokerDays)
        assertEquals(1, merged.jokers)
    }

    @Test
    fun `ein veralteter Stand bringt keinen ausgegebenen Joker zurueck`() {
        val alt = SyncState(dailyDay = 10L, dailyStreak = 10, jokersEarned = 1)
        val neu = alt.play(12L)
        for (merged in listOf(neu.mergedWith(alt), alt.mergedWith(neu))) {
            assertEquals(neu, merged)
            assertEquals(0, merged.jokers)
        }
    }

    @Test
    fun `das Zusammenfuehren gibt nie selbst Joker aus`() {
        // Tag 11 fehlt, ein Joker läge bereit: Die Serie bleibt gerissen.
        val alt = SyncState(dailyDay = 10L, dailyStreak = 10, jokersEarned = 1)
        val neu = SyncState(dailyDay = 12L, dailyStreak = 1)
        val merged = alt.mergedWith(neu)
        assertEquals(1, merged.dailyStreak)
        assertEquals(1, merged.jokers)
    }

    @Test
    fun `zwei Tage ohne Verbindung verlieren keine taeglich gespielte Serie`() {
        val telefon = SyncState(dailyDay = 10L, dailyStreak = 10)
        val uhr = SyncState(dailyDay = 9L, dailyStreak = 9).play(11L).play(12L)
        assertEquals("die Uhr allein kennt Tag 10 nicht", 2, uhr.dailyStreak)
        assertEquals(12, telefon.mergedWith(uhr).dailyStreak)
        assertEquals(12, uhr.mergedWith(telefon).dailyStreak)
    }

    @Test
    fun `zwei Tage ohne Verbindung mit Joker in der Hand`() {
        // Die Uhr weiß nichts von Tag 10 und überbrückt ihn; gespielt wurde
        // er trotzdem, am Telefon.
        val telefon = SyncState(dailyDay = 10L, dailyStreak = 10, jokersEarned = 1)
        val uhr = SyncState(dailyDay = 9L, dailyStreak = 9, jokersEarned = 1).play(11L).play(12L)
        assertEquals(setOf(10L), uhr.jokerDays)
        assertEquals(12, telefon.mergedWith(uhr).dailyStreak)
        assertEquals(12, uhr.mergedWith(telefon).dailyStreak)
    }

    @Test
    fun `eine laengere Kette am aelteren Geraet geht nicht verloren`() {
        // Beide haben Tag 9 und 10 gespielt, die Uhr aber erst ab Tag 9.
        val telefon = SyncState(dailyDay = 10L, dailyStreak = 10)
        val uhr = SyncState(dailyDay = 12L, dailyStreak = 4)
        assertEquals(12, telefon.mergedWith(uhr).dailyStreak)
    }

    @Test
    fun `ein nicht notierter Joker aelterer Versionen zaehlt nicht als Tag`() {
        // Tag 101 verpasst und von einer alten App überbrückt. Von außen
        // sieht das aus wie eine lückenlose Kette, die Tag 101 enthält.
        val alt = SyncState(dailyDay = 100L, dailyStreak = 1)
        val neu = SyncState(dailyDay = 102L, dailyStreak = 2)
        assertEquals(2, alt.mergedWith(neu).dailyStreak)
    }

    @Test
    fun `ueberbrueckte Tage schliessen die Luecke, zaehlen aber nicht mit`() {
        // Tag 11 per Joker gedeckt, 12 und 13 gespielt.
        val alt = SyncState(dailyDay = 10L, dailyStreak = 10)
        val neu = SyncState(dailyDay = 13L, dailyStreak = 2, jokersEarned = 1, jokerDays = setOf(11L))
        assertEquals(12, alt.mergedWith(neu).dailyStreak)
    }

    @Test
    fun `eine echte Luecke vor der juengeren Serie bleibt eine Luecke`() {
        val alt = SyncState(dailyDay = 10L, dailyStreak = 10)
        val neu = SyncState(dailyDay = 13L, dailyStreak = 2)
        assertEquals(2, alt.mergedWith(neu).dailyStreak)
    }

    @Test
    fun `im Zweifel ueber einen Joker-Tag wird keine gerissene Serie belebt`() {
        // Tag 6 verpasst, die Serie begann an Tag 7 neu. An Tag 8 hat das
        // Telefon einen Joker ausgegeben, die Uhr aber gespielt: Der Tag
        // ist gezählt UND überbrückt. Wer ihn für ungezählt hielte, ließe
        // die Serie an Tag 6 beginnen und hängte die alte Fünf davor.
        val telefon = SyncState(dailyDay = 7L, dailyStreak = 1, jokersEarned = 1)
        val merged = telefon.play(9L).mergedWith(telefon.copy(jokersEarned = 0).play(8L))
        assertEquals(3, merged.dailyStreak)

        val veraltet = SyncState(dailyDay = 5L, dailyStreak = 5)
        assertEquals(3, merged.mergedWith(veraltet).dailyStreak)
    }

    @Test
    fun `doppelt ausgegeben - der naechste verdiente Joker zaehlt trotzdem`() {
        val start = SyncState(dailyDay = 10L, dailyStreak = 10, jokersEarned = 1)
        // Telefon überbrückt 11; die Uhr hat 11 gespielt und überbrückt 12.
        val merged = start.play(12L).mergedWith(start.play(11L).play(13L))
        assertEquals(setOf(11L, 12L), merged.jokerDays)
        assertEquals(0, merged.jokers)
        assertEquals(1, merged.earn().jokers)
    }

    @Test
    fun `kaputte Tage am Rand des Zahlenraums haengen nicht`() {
        val alt = SyncState(dailyDay = 1L, dailyStreak = Int.MAX_VALUE)
        val neu = SyncState(dailyDay = Long.MAX_VALUE, dailyStreak = 1, jokerDays = setOf(2L))
        assertEquals(1, alt.mergedWith(neu).dailyStreak)
        assertEquals(Int.MAX_VALUE, alt.mergedWith(SyncState(dailyDay = 2L, dailyStreak = 1)).dailyStreak)
    }

    @Test
    fun `Joker-Tage ueberstehen das Speichern als Text`() {
        val days = setOf(20_005L, 20_001L)
        assertEquals("20001,20005", DailyChallenge.encodeJokerDays(days))
        assertEquals(days, DailyChallenge.decodeJokerDays("20001,20005"))
        assertEquals(setOf(7L), DailyChallenge.decodeJokerDays("x,,-3,0, 7"))
        assertEquals(emptySet<Long>(), DailyChallenge.decodeJokerDays(null))
        assertEquals(emptySet<Long>(), DailyChallenge.decodeJokerDays(""))
    }

    /** Gespielte Tage der Kette, die am Tag [day] endet — die Wahrheit. */
    private fun trueStreak(day: Long, played: Set<Long>, bridged: Set<Long>): Int {
        var current = day
        var count = 0
        while (current in played || current in bridged) {
            if (current in played) count++
            current--
        }
        return count
    }

    @Test
    fun `zufaellige Verlaeufe - kommutativ, idempotent und nie zu lang`() {
        repeat(3_000) { seed ->
            val random = Random(seed)
            var telefon = SyncState()
            var uhr = SyncState()
            val played = mutableSetOf<Long>()
            val snapshots = mutableListOf(SyncState())
            val playChance = listOf(0.4, 0.6, 0.8)[seed % 3]
            for (day in 1L..40L) {
                if (random.nextDouble() < playChance) {
                    telefon = telefon.play(day)
                    played += day
                }
                if (random.nextDouble() < 0.35) telefon = telefon.earn()
                if (random.nextDouble() < playChance) {
                    uhr = uhr.play(day)
                    played += day
                }
                snapshots += telefon
                snapshots += uhr
                if (random.nextDouble() < 0.3) {
                    val merged = telefon.mergedWith(uhr)
                    assertEquals("kommutativ, Seed $seed", merged, uhr.mergedWith(telefon))
                    assertEquals("idempotent, Seed $seed", merged, merged.mergedWith(merged))
                    assertEquals("Seed $seed", merged, merged.mergedWith(uhr))
                    assertEquals("Seed $seed", merged, merged.mergedWith(telefon))

                    // Auch ein beliebig alter Stand darf nichts dazuerfinden.
                    val stale = merged.mergedWith(snapshots.random(random))
                    assertEquals("Seed $seed", merged.jokers, stale.jokers)
                    val truth = trueStreak(stale.dailyDay, played, stale.jokerDays)
                    assertTrue(
                        "Seed $seed, Tag $day: ${stale.dailyStreak} statt höchstens $truth",
                        stale.dailyStreak <= truth
                    )
                    telefon = stale
                    uhr = stale
                }
            }
        }
    }
}
