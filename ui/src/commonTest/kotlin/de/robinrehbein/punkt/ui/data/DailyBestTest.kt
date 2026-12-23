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

/** Die Uhr des Telefons ging einmal vor, und mit ihr wurde gespielt. */
class WrongClockTest {

    private fun GameStore.lauf(day: Long, score: Int) = bankRun(
        FinishedRun(
            epochDay = day,
            month = 2,
            year = 2027,
            facts = RunFacts(score = score, perfectHits = 0, maxPerfectStreak = 0, blindHits = 0, daily = true)
        )
    )

    @Test
    fun `nach einem Lauf im falschen Jahr geht es heute normal weiter`() {
        val store = GameStore(FakeKeyValueStore())
        for (tag in HEUTE - 3..HEUTE - 1) store.lauf(tag, 5)
        store.lauf(HEUTE + 365, 7)
        assertEquals(1, store.dailyStreak)
        val tage = store.daysPlayed

        assertFalse(store.hasPlayedDailyOnOrAfter(HEUTE), "heute ist noch offen")
        assertEquals(3, store.dailyStreakPreviewFor(HEUTE))
        assertEquals(0, store.dailyBestFor(HEUTE))

        assertTrue(store.lauf(HEUTE, 6).firstDailyToday)
        assertEquals(HEUTE, store.dailyDay)
        assertEquals(6, store.dailyBest)
        assertEquals(4, store.dailyStreak)
        assertEquals(4, store.bestDailyStreak)
        assertEquals(HEUTE, store.syncState().lastPlayedDay)
        assertEquals(tage, store.daysPlayed, "ob heute schon zählte, ist nicht mehr zu sehen")

        store.lauf(HEUTE + 1, 6)
        assertEquals(5, store.dailyStreak)
        assertEquals(tage + 1, store.daysPlayed)
    }

    @Test
    fun `hin und her gestellt zaehlt derselbe Tag nur einmal`() {
        val store = GameStore(FakeKeyValueStore())
        store.lauf(HEUTE - 1, 5)
        repeat(3) {
            store.lauf(HEUTE, 5)
            store.lauf(HEUTE + 365, 5)
        }
        val wieder = store.lauf(HEUTE, 8)
        assertFalse(wieder.firstDailyToday, "heute war schon gespielt")
        assertTrue(wieder.dailyBestBeaten, "der Stand von heute lag bereit, samt den 5 Punkten")
        assertEquals(HEUTE, store.dailyDay)
        assertEquals(8, store.dailyBest)
        assertEquals(2, store.dailyStreak)
        assertEquals(2, store.bestDailyStreak)
    }

    @Test
    fun `ein gesperrter Bestand spielt wieder und behaelt den Bestwert`() {
        val store = GameStore(
            FakeKeyValueStore().apply {
                edit {
                    putLong("daily_day", HEUTE + 400)
                    putInt("daily_streak", 14)
                }
            }
        )
        store.lauf(HEUTE, 5)
        assertEquals(HEUTE, store.dailyDay)
        assertEquals(1, store.dailyStreak)
        assertEquals(14, store.bestDailyStreak)
    }

    @Test
    fun `eine nachgehende Uhr loescht keine Serie`() {
        val store = GameStore(FakeKeyValueStore())
        store.lauf(HEUTE - 1, 5)
        store.lauf(HEUTE, 5)
        store.lauf(10_957L, 9)
        assertEquals(HEUTE, store.dailyDay)
        assertEquals(2, store.dailyStreak)
    }

    // ===== Die Uhr geht nach, und der gespeicherte Tag ist der echte =====

    @Test
    fun `nach einem Lauf im Januar kommt die Serie vom Juni von selbst zurueck`() {
        val store = GameStore(FakeKeyValueStore())
        for (tag in JUNI - 99..JUNI) store.lauf(tag, 5)
        assertEquals(100, store.dailyStreak)
        val tage = store.daysPlayed

        store.settleClock(JANUAR)
        assertTrue(store.lauf(JANUAR, 9).firstDailyToday, "die Uhr sperrt nicht")
        assertEquals(1, store.dailyStreak)

        store.settleClock(JUNI)
        assertTrue(store.hasPlayedDailyOnOrAfter(JUNI))
        assertEquals(5, store.dailyBestFor(JUNI))
        store.lauf(JUNI + 1, 5)
        assertEquals(101, store.dailyStreak)
        assertEquals(tage + 1, store.daysPlayed)
    }

    @Test
    fun `auch ein frisch aktualisierter Bestand verliert seine Serie nicht`() {
        // Nur Tag und Serie, noch kein Logbuch; die Uhr geht 28 Tage nach.
        val store = GameStore(
            FakeKeyValueStore().apply {
                edit {
                    putLong("daily_day", JUNI)
                    putInt("daily_streak", 100)
                }
            }
        )
        store.lauf(JUNI - 28, 5)
        assertEquals(1, store.dailyStreak)
        store.lauf(JUNI + 1, 5)
        assertEquals(101, store.dailyStreak)
    }

    @Test
    fun `ohne Lauf rueckt der falsche Tag nicht wieder unter die Schwelle`() {
        val store = GameStore(FakeKeyValueStore())
        for (tag in HEUTE - 9..HEUTE) store.lauf(tag, 5)
        store.lauf(HEUTE + 30, 5)
        store.settleClock(HEUTE)
        assertEquals(HEUTE, store.dailyDay)
        // Vier Tage später liegt der falsche Tag nur noch 26 Tage voraus.
        assertFalse(store.hasPlayedDailyOnOrAfter(HEUTE + 4))
        assertTrue(store.lauf(HEUTE + 4, 5).firstDailyToday)
        assertEquals(10, store.bestDailyStreak)
    }

    @Test
    fun `der falsche Tag zaehlt nicht, wenn der Kalender ihn erreicht`() {
        val store = GameStore(FakeKeyValueStore())
        store.lauf(HEUTE, 5)
        store.lauf(HEUTE + 40, 5)
        for (tag in HEUTE + 1..HEUTE + 39) store.lauf(tag, 5)
        store.settleClock(HEUTE + 40)
        assertFalse(store.hasPlayedDailyOnOrAfter(HEUTE + 40))
        store.lauf(HEUTE + 41, 5)
        assertEquals(1, store.dailyStreak, "der ausgelassene Tag bleibt eine Lücke")
    }

    @Test
    fun `Saison-Tage ueberstehen einen Lauf mit nachgehender Uhr`() {
        val store = GameStore(FakeKeyValueStore())
        val april = HEUTE + 55
        for (tag in april..april + 3) store.submitRun(5, tag, 4, 2027)
        // Der Februar ist auch ein Saison-Monat und verdrängte den April.
        store.submitRun(5, april - 40, 2, 2027)
        assertEquals(1, store.seasonDaysFor(2, 2027))
        store.submitRun(5, april + 4, 4, 2027)
        assertEquals(5, store.seasonDaysFor(4, 2027))
        assertTrue(store.seasonEarned != 0, "fünf Tage verdienen das Osterei")
        assertEquals(5, store.daysPlayed)
    }

    @Test
    fun `Februartage ueberstehen einen Lauf am 30 Januar`() {
        val store = GameStore(FakeKeyValueStore())
        val februar = HEUTE - 4
        for (tag in februar..februar + 1) store.submitRun(5, tag, 2, 2027)
        store.submitRun(5, februar - 2, 1, 2027)
        assertEquals(2, store.seasonDaysFor(2, 2027))
        store.submitRun(5, februar + 2, 2, 2027)
        assertEquals(3, store.seasonDaysFor(2, 2027))
        assertEquals(3, store.daysPlayed)
    }

    @Test
    fun `eine drei Tage nachgehende Uhr zaehlt keinen Tag doppelt`() {
        val store = GameStore(FakeKeyValueStore())
        for (tag in HEUTE - 5..HEUTE) store.submitRun(5, tag, 2, 2027)
        for (tag in HEUTE - 3..HEUTE + 1) store.submitRun(5, tag, 2, 2027)
        assertEquals(7, store.daysPlayed)
    }

    @Test
    fun `was wartet, geht nicht zur Uhr`() {
        val store = GameStore(FakeKeyValueStore())
        for (tag in JUNI - 9..JUNI) store.lauf(tag, 5)
        store.settleClock(JANUAR)
        assertEquals(0L, store.syncState().dailyDay)
        assertTrue(store.syncState().dailyLog.isEmpty)
    }

    private companion object {
        /** 10. Januar und 10. Juni 2027. */
        const val JANUAR = 20_828L
        const val JUNI = 20_979L

        /** 5. Februar 2027. */
        const val HEUTE = 20_854L
    }
}
