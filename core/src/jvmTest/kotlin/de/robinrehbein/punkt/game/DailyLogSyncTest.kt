package de.robinrehbein.punkt.game

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Das Logbuch der Daily-Serie im Abgleich. Der Maßstab ist überall die
 * Wahrheit: welche Tage auf irgendeinem Gerät wirklich gespielt wurden.
 */
class DailyLogSyncTest {

    private val SyncState.jokers: Int
        get() = DailyChallenge.jokerBalance(jokersEarned, jokerDays)

    /** Ein Daily-Lauf, wie ihn Telefon und Uhr buchen — mit Logbuch. */
    private fun SyncState.play(day: Long): SyncState {
        if (day <= dailyDay) return this
        val step = DailyChallenge.nextStreak(dailyDay, dailyStreak, day, jokers)
        return copy(
            dailyDay = day,
            dailyStreak = step.streak,
            bestDailyStreak = maxOf(bestDailyStreak, step.streak),
            jokerDays = jokerDays + DailyChallenge.bridgedDays(dailyDay, day, step.jokersUsed),
            dailyLog = dailyLog.covering(dailyDay, dailyStreak, jokerDays).with(day, step.streak)
        )
    }

    private fun SyncState.earn(): SyncState =
        if (jokers >= DailyChallenge.MAX_JOKERS) this
        else copy(jokersEarned = DailyChallenge.jokersEarnedAfterReward(jokersEarned, jokerDays))

    /** Ein Bestand vor dem Logbuch, wie ihn die App nach dem Update liest. */
    private fun bestand(day: Long, streak: Int) = SyncState(
        dailyDay = day,
        dailyStreak = streak,
        bestDailyStreak = streak,
        dailyLog = DailyLog().covering(day, streak, emptySet())
    )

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

    private fun SyncState.playAll(vararg days: Long) = days.fold(this) { state, day -> state.play(day) }

    @Test
    fun `Tag fuer Tag abwechselnd ohne Verbindung haelt die Serie`() {
        val start = bestand(9L, 9)
        val telefon = start.playAll(10L, 12L)
        val uhr = start.playAll(11L, 13L)
        assertEquals("die Uhr allein sieht nur Luecken", 1, uhr.dailyStreak)
        for (merged in listOf(telefon.mergedWith(uhr), uhr.mergedWith(telefon))) {
            assertEquals(13, merged.dailyStreak)
            assertEquals(13, merged.bestDailyStreak)
            assertEquals("der naechste Lauf zaehlt richtig weiter", 14, merged.play(14L).dailyStreak)
        }
    }

    @Test
    fun `ein Joker nach dem Wechsel haelt die Kette der anderen Seite`() {
        val start = bestand(9L, 9)
        val uhr = start.play(10L)
        val telefon = start.play(11L).earn().play(13L)
        assertEquals(2, telefon.dailyStreak)
        assertEquals(12, telefon.mergedWith(uhr).dailyStreak)
        assertEquals(12, uhr.mergedWith(telefon).dailyStreak)
    }

    @Test
    fun `eine laengst gerissene Kette hebt nur den Bestwert`() {
        val telefon = SyncState().playAll(1L, 3L, 5L, 9L)
        val uhr = SyncState().playAll(2L, 4L)
        val merged = telefon.mergedWith(uhr)
        assertEquals(1, merged.dailyStreak)
        assertEquals(5, merged.bestDailyStreak)
    }

    @Test
    fun `ein doch gespielter Joker-Tag zaehlt, der Joker bleibt ausgegeben`() {
        val start = bestand(10L, 10).earn()
        val telefon = start.play(12L)
        val uhr = start.play(11L)
        val merged = telefon.mergedWith(uhr)
        assertEquals(12, merged.dailyStreak)
        assertEquals(0, merged.jokers)
    }

    @Test
    fun `eine Serie laenger als das Logbuch verliert nichts`() {
        var telefon = SyncState()
        for (day in 1L..200L) telefon = telefon.play(day)
        val uhr = telefon.playAll(202L, 204L)
        telefon = telefon.playAll(201L, 203L)
        assertEquals(DailyLog.MAX_DAYS, telefon.dailyLog.streaks.size)
        assertEquals(204, telefon.mergedWith(uhr).dailyStreak)
    }

    @Test
    fun `ein Lauf aus der Zukunft loescht das Logbuch nicht`() {
        val state = SyncState().playAll(100L, 101L, 5_000L)
        assertEquals(mapOf(100L to 1, 101L to 2), state.dailyLog.notAfter(102L).streaks)
    }

    @Test
    fun `eine Gegenseite ohne Logbuch behaelt die vorsichtige Regel`() {
        val telefon = SyncState().playAll(101L, 102L)
        // Der aeltere Stand koennte ein Teil der Serie sein: Sie bleibt.
        val alt = SyncState(dailyDay = 100L, dailyStreak = 1, bestDailyStreak = 1)
        assertEquals(telefon, telefon.mergedWith(alt))
        assertEquals(telefon, alt.mergedWith(telefon))

        // Ist sie die juengere, geht ihr Tag samt Serie ins Logbuch ein.
        val neu = SyncState(dailyDay = 103L, dailyStreak = 1, bestDailyStreak = 1)
        val merged = telefon.mergedWith(neu)
        assertEquals(3, merged.dailyStreak)
        assertEquals(setOf(101L, 102L, 103L), merged.dailyLog.streaks.keys)
        assertEquals(4, merged.play(104L).dailyStreak)
        assertEquals(merged, merged.mergedWith(neu))
    }

    @Test
    fun `das Logbuch uebersteht das Speichern als Text`() {
        val log = DailyLog(mapOf(20_002L to 6, 20_001L to 5))
        assertEquals("20001:5,20002:6", log.encode())
        assertEquals(log, DailyLog.decode(log.encode()))
        assertEquals(mapOf(7L to 2), DailyLog.decode("x,,-3:1,5,0:4, 7 : 2 ,8:0,9:x,7:1").streaks)
        assertTrue(DailyLog.decode(null).isEmpty)
        assertTrue(DailyLog.decode("").isEmpty)
    }

    @Test
    fun `Raender des Zahlenraums haengen nicht und laufen nicht ueber`() {
        val log = DailyLog(mapOf(1L to Int.MAX_VALUE, 2L to 1, Long.MAX_VALUE to 1))
        assertEquals(
            mapOf(1L to Int.MAX_VALUE, 2L to Int.MAX_VALUE, Long.MAX_VALUE to 1),
            log.proven(setOf(5L))
        )
    }

    private fun assertAlgebra(message: String, a: SyncState, b: SyncState, c: SyncState) {
        val merged = a.mergedWith(b)
        assertEquals("kommutativ, $message", merged, b.mergedWith(a))
        assertEquals("idempotent, $message", merged, merged.mergedWith(merged))
        assertEquals("absorbiert, $message", merged, merged.mergedWith(a))
        assertEquals("absorbiert, $message", merged, merged.mergedWith(b))
        assertEquals("assoziativ, $message", merged.mergedWith(c), a.mergedWith(b.mergedWith(c)))
    }

    @Test
    fun `zufaellige Verlaeufe - genau die Wahrheit, in jeder Reihenfolge`() {
        repeat(3_000) { seed ->
            val random = Random(seed)
            val geraete = Array(3) { SyncState() }
            val played = mutableSetOf<Long>()
            val snapshots = mutableListOf(SyncState())
            val playChance = listOf(0.25, 0.4, 0.6)[seed % 3]
            val syncChance = listOf(0.02, 0.1, 0.4)[seed / 3 % 3]
            for (day in 1L..55L) {
                for (i in geraete.indices) {
                    if (random.nextDouble() < playChance) {
                        geraete[i] = geraete[i].play(day)
                        played += day
                    }
                    if (random.nextDouble() < 0.1) geraete[i] = geraete[i].earn()
                    snapshots += geraete[i]
                }
                val (a, b, c) = geraete
                if (random.nextDouble() < syncChance) {
                    assertAlgebra("Seed $seed, Tag $day", a, b, snapshots.random(random))
                    // Zwei treffen sich, der dritte bleibt allein.
                    val merged = a.mergedWith(b).mergedWith(snapshots.random(random))
                    assertTrue(merged.dailyStreak <= trueStreak(merged.dailyDay, played, merged.jokerDays))
                    geraete[0] = merged
                    geraete[1] = merged
                }
                if (random.nextDouble() < 0.1) {
                    assertAlgebra("Seed $seed, Tag $day", a, b, c)
                    // Kommen alle drei zusammen, bleibt keine Frage offen.
                    val all = a.mergedWith(b).mergedWith(c)
                    assertEquals(
                        "Seed $seed, Tag $day",
                        trueStreak(all.dailyDay, played, all.jokerDays),
                        all.dailyStreak
                    )
                    assertEquals(
                        "Bestwert, Seed $seed, Tag $day",
                        played.maxOfOrNull { trueStreak(it, played, all.jokerDays) } ?: 0,
                        all.bestDailyStreak
                    )
                    geraete.fill(all)
                }
            }
        }
    }

    @Test
    fun `zufaellige lange Verlaeufe mit Bestand und alten Versionen - nie ueber der Wahrheit`() {
        repeat(600) { seed ->
            val random = Random(seed)
            // Vor dem Update wurde an den Tagen 1 bis 20 durchgespielt.
            val played = (1L..20L).toMutableSet()
            var telefon = bestand(20L, 20)
            var uhr = telefon
            val snapshots = mutableListOf(telefon)
            for (day in 21L..260L) {
                if (random.nextDouble() < 0.7) {
                    telefon = telefon.play(day)
                    played += day
                }
                if (random.nextDouble() < 0.7) {
                    uhr = uhr.play(day)
                    played += day
                }
                if (random.nextDouble() < 0.2) telefon = telefon.earn()
                snapshots += listOf(telefon, uhr)
                if (random.nextDouble() < 0.05) {
                    var incoming = snapshots.random(random)
                    // Eine alte App reicht nur Tag und Serie weiter.
                    if (random.nextBoolean()) incoming = incoming.copy(dailyLog = DailyLog())
                    val merged = telefon.mergedWith(uhr).mergedWith(incoming)
                    val truth = trueStreak(merged.dailyDay, played, merged.jokerDays)
                    assertTrue("Seed $seed, Tag $day: ${merged.dailyStreak} > $truth", merged.dailyStreak <= truth)
                    assertEquals("das Logbuch belegt die Serie", merged.dailyStreak,
                        merged.dailyLog.proven(merged.jokerDays)[merged.dailyDay])
                    assertEquals(merged, merged.mergedWith(incoming))
                    telefon = merged
                    uhr = merged
                }
            }
        }
    }

    @Test
    fun `die Kuerzung haengt nicht an der Reihenfolge`() {
        repeat(500) { seed ->
            val random = Random(seed)
            fun log() = DailyLog(
                List(DailyLog.MAX_DAYS) { random.nextLong(1L, 150L) to random.nextInt(1, 9) }.toMap()
            )
            val (a, b, c) = List(3) { log() }
            val merged = a.mergedWith(b).mergedWith(c)
            assertEquals(merged, a.mergedWith(b.mergedWith(c)))
            assertEquals(merged, c.mergedWith(b).mergedWith(a))
            assertEquals(merged, merged.mergedWith(b))
            assertTrue(merged.streaks.size <= DailyLog.MAX_DAYS)
        }
    }
}
