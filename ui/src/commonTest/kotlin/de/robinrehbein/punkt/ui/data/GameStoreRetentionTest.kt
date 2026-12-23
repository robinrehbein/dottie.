package de.robinrehbein.punkt.ui.data

import de.robinrehbein.punkt.game.DailyChallenge
import de.robinrehbein.punkt.game.DailyMissions
import de.robinrehbein.punkt.game.RunFacts
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SkinPaint
import de.robinrehbein.punkt.game.SyncState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Tagesaufgaben, Serien-Joker und die einmaligen Fragen (ab v2.36), von
 * der Speicher-Seite aus gesehen.
 */
class GameStoreRetentionTest {

    private fun store() = GameStore(FakeKeyValueStore())

    private val tag = 20_000L

    /** Ein Lauf, der jede Aufgabe jeder Stufe auf einen Schlag erledigt. */
    private val alles = RunFacts(score = 999, perfectHits = 99, maxPerfectStreak = 99, blindHits = 9, daily = true)

    @Test
    fun `die Stufe des Tages bleibt, auch wenn der Rekord mittags steigt`() {
        val store = store()
        val morgens = store.missionDayFor(tag)
        assertEquals(0, morgens.tier)
        store.submitRun(score = 30, epochDay = tag, month = 6, year = 2026)
        assertEquals(0, store.missionDayFor(tag).tier, "Stufe wechselt erst mit dem Tag")
        assertEquals(DailyMissions.tierFor(30), store.missionDayFor(tag + 1).tier)
    }

    @Test
    fun `ein neuer Tag beginnt bei null`() {
        val store = store()
        store.submitMissionRun(tag, alles)
        assertTrue(store.missionDayFor(tag).allDone)
        val morgen = store.missionDayFor(tag + 1)
        assertEquals(listOf(0, 0, 0), morgen.progress)
    }

    @Test
    fun `alle drei erledigt zaehlt drei Aufgaben und bringt einen Joker`() {
        val store = store()
        val update = store.submitMissionRun(tag, alles)
        assertEquals(listOf(0, 1, 2), update.completed)
        assertTrue(update.allDoneNow)
        assertTrue(update.jokerEarned)
        assertEquals(3, store.missionsDone)
        assertEquals(1, store.streakJokers)

        // Ein zweiter Lauf am selben Tag zählt nichts doppelt.
        val nochmal = store.submitMissionRun(tag, alles)
        assertTrue(nochmal.completed.isEmpty())
        assertFalse(nochmal.allDoneNow)
        assertEquals(3, store.missionsDone)
        assertEquals(1, store.streakJokers)
    }

    @Test
    fun `der Joker-Vorrat ist gedeckelt`() {
        val store = store()
        repeat(DailyChallenge.MAX_JOKERS + 2) { store.submitMissionRun(tag + it, alles) }
        assertEquals(DailyChallenge.MAX_JOKERS, store.streakJokers)
        assertFalse(store.addStreakJoker())
    }

    @Test
    fun `ein Joker rettet die Serie ueber einen verpassten Tag`() {
        val store = store()
        store.submitDailyRun(tag, 5)
        store.submitDailyRun(tag + 1, 5)
        assertEquals(2, store.dailyStreak)
        store.addStreakJoker()

        // Tag +2 verpasst. Die Vorschau zeigt die Serie trotzdem als lebend.
        assertEquals(2, store.dailyStreakPreviewFor(tag + 3))
        store.submitDailyRun(tag + 3, 5)
        assertEquals(3, store.dailyStreak)
        assertEquals(1, store.lastDailyJokersUsed)
        assertEquals(0, store.streakJokers)
    }

    /** Ein Bestand aus einer Version, die nur den Vorrat kannte. */
    private fun altbestand(joker: Int) = GameStore(
        FakeKeyValueStore().apply {
            edit {
                putInt("streak_jokers", joker)
                putLong("daily_day", tag)
                putInt("daily_streak", 6)
            }
        }
    )

    @Test
    fun `der alte Joker-Vorrat geht beim Update nicht verloren`() {
        for (joker in 0..2) assertEquals(joker, altbestand(joker).streakJokers)
        assertEquals(DailyChallenge.MAX_JOKERS, altbestand(7).streakJokers)

        // Ausgeben: genau einer weg, und der alte Schlüssel holt ihn nicht zurück.
        val store = altbestand(2)
        store.submitDailyRun(tag + 2, 5)
        assertEquals(7, store.dailyStreak)
        assertEquals(1, store.streakJokers)
        // Dazuverdienen setzt auf dem alten Vorrat auf.
        assertTrue(store.addStreakJoker())
        assertEquals(2, store.streakJokers)

        val viaAufgaben = altbestand(1)
        assertTrue(viaAufgaben.submitMissionRun(tag, alles).jokerEarned)
        assertEquals(2, viaAufgaben.streakJokers)
    }

    @Test
    fun `der alte Vorrat uebersteht den ersten Abgleich`() {
        val store = altbestand(2)
        // Die Uhr hat Tag +1 schon überbrückt.
        assertTrue(store.applySync(SyncState(dailyDay = tag + 2, dailyStreak = 7, jokerDays = setOf(tag + 1))))
        assertEquals(7, store.dailyStreak)
        assertEquals(1, store.streakJokers)
    }

    @Test
    fun `ein auf der Uhr ausgegebener Joker rettet die Serie am Telefon`() {
        val telefon = altbestand(1)
        // Dieselben Regeln, dieselben Felder: Ein zweiter Store ist die Uhr.
        val uhr = store()
        assertTrue(uhr.applySync(uhr.syncState().mergedWith(telefon.syncState())))
        assertEquals(6, uhr.dailyStreakPreviewFor(tag + 2))

        uhr.submitDailyRun(tag + 2, 5)
        assertTrue(telefon.applySync(telefon.syncState().mergedWith(uhr.syncState())))
        assertEquals(7, telefon.dailyStreak)
        assertEquals(0, telefon.streakJokers)

        // Danach ist Ruhe: Kein Gerät hat dem anderen noch etwas zu sagen.
        assertFalse(uhr.applySync(uhr.syncState().mergedWith(telefon.syncState())))
        assertFalse(telefon.applySync(telefon.syncState().mergedWith(uhr.syncState())))
    }

    @Test
    fun `allein neue Joker gelten als Aenderung`() {
        val store = store()
        assertTrue(store.applySync(SyncState(jokersEarned = 1)))
        assertEquals(1, store.streakJokers)
        assertTrue(store.applySync(SyncState(jokerDays = setOf(tag))))
        assertEquals(0, store.streakJokers)
    }

    @Test
    fun `ohne Joker reisst die Serie wie bisher`() {
        val store = store()
        store.submitDailyRun(tag, 5)
        store.submitDailyRun(tag + 1, 5)
        assertEquals(0, store.dailyStreakPreviewFor(tag + 3))
        store.submitDailyRun(tag + 3, 5)
        assertEquals(1, store.dailyStreak)
        assertEquals(0, store.lastDailyJokersUsed)
    }

    @Test
    fun `das Rettungs-Angebot kommt einmal und laesst sich ausschlagen`() {
        val store = store()
        store.submitDailyRun(tag, 5)
        store.submitDailyRun(tag + 1, 5)
        assertTrue(store.streakRescuableFor(tag + 3))
        store.declineStreakRescue(tag + 3)
        assertFalse(store.streakRescuableFor(tag + 3))
    }

    @Test
    fun `ein Joker aus dem Spot beendet das Angebot`() {
        val store = store()
        store.submitDailyRun(tag, 5)
        store.submitDailyRun(tag + 1, 5)
        assertTrue(store.streakRescuableFor(tag + 3))
        store.addStreakJoker()
        assertFalse(store.streakRescuableFor(tag + 3))
        assertEquals(2, store.dailyStreakPreviewFor(tag + 3))
    }

    @Test
    fun `erledigte Aufgaben schalten die Aufgaben-Skins frei`() {
        val store = store()
        assertFalse(SkinPaint.isUnlocked(SkinId.STERNCHEN, store.stats()))
        repeat(4) { store.submitMissionRun(tag + it, alles) }
        assertEquals(12, store.missionsDone)
        assertTrue(SkinPaint.isUnlocked(SkinId.STERNCHEN, store.stats()))
        assertFalse(SkinPaint.isUnlocked(SkinId.ORDEN, store.stats()))
    }

    @Test
    fun `die Aufgaben-Zahl wandert zur Uhr und zurueck`() {
        val store = store()
        store.submitMissionRun(tag, alles)
        assertEquals(3, store.syncState().missionsDone)
        assertTrue(store.applySync(store.syncState().copy(missionsDone = 50)))
        assertEquals(50, store.missionsDone)
        // Kleiner wird die Zahl durch einen Abgleich nie.
        store.applySync(SyncState(missionsDone = 1))
        assertEquals(50, store.missionsDone)
    }

    @Test
    fun `Einwilligung hat drei Zustaende`() {
        val store = store()
        assertNull(store.analyticsConsent, "nie gefragt heisst: nichts senden")
        store.analyticsConsent = true
        assertEquals(true, store.analyticsConsent)
        store.analyticsConsent = false
        assertEquals(false, store.analyticsConsent)
        store.analyticsConsent = null
        assertNull(store.analyticsConsent)
    }

    @Test
    fun `Aufgaben-Abschluss schreibt atomar und ein zweiter gleicher Lauf spart den Schreibvorgang`() {
        val prefs = FakeKeyValueStore()
        val store = GameStore(prefs)
        val editsBefore = prefs.editCount

        val update = store.submitMissionRun(tag, alles)
        assertTrue(update.allDoneNow)
        assertTrue(update.jokerEarned)
        assertEquals(editsBefore + 1, prefs.editCount)

        val repeat = store.submitMissionRun(tag, alles)
        assertTrue(repeat.completed.isEmpty())
        assertFalse(repeat.allDoneNow)
        assertEquals(editsBefore + 1, prefs.editCount)
    }

    @Test
    fun `submitRun und submitDailyRun begrenzen negative Werte, Ueberlaeufe und Monate`() {
        val prefs = FakeKeyValueStore()
        val store = GameStore(prefs)

        assertFalse(store.submitRun(score = -5, epochDay = tag, month = 0, year = 2026))
        assertEquals(0, store.bestScore)
        assertEquals(0, store.totalScore)
        assertEquals(1, store.runCount)
        assertEquals(1, store.daysPlayed)
        assertEquals(0, store.monthsPlayedMask)

        assertFalse(store.submitRun(score = -10, epochDay = tag + 1, month = 13, year = 2026))
        assertEquals(0, store.totalScore)
        assertEquals(0, store.monthsPlayedMask)

        assertFalse(store.submitDailyRun(tag, score = -7))
        assertEquals(0, store.dailyBest)

        prefs.edit {
            putInt("run_count_timing", Int.MAX_VALUE)
            putInt("total_score", Int.MAX_VALUE - 3)
            putInt("days_played", Int.MAX_VALUE)
            putInt("best_score_timing", 50)
        }
        assertFalse(store.submitRun(score = 10, epochDay = tag + 2, month = 6, year = 2026))
        assertEquals(Int.MAX_VALUE, store.runCount)
        assertEquals(Int.MAX_VALUE, store.totalScore)
        assertEquals(Int.MAX_VALUE, store.daysPlayed)
        assertEquals(1 shl 5, store.monthsPlayedMask)
    }

    @Test
    fun `rueckwaertsSpringendeUhrSchuetztTageSaisonUndDailySerie`() {
        val prefs = FakeKeyValueStore()
        val store = GameStore(prefs)
        val feb1 = 20485L
        val oct2 = 20728L
        val oct3 = 20729L

        store.submitRun(score = 5, epochDay = oct2, month = 10, year = 2026)
        store.submitRun(score = 7, epochDay = oct3, month = 10, year = 2026)
        assertEquals(2, store.daysPlayed)
        assertEquals(2, store.seasonDaysFor(month = 10, year = 2026))
        assertEquals(oct3, prefs.long("last_played_day", Long.MIN_VALUE))

        // Rueckwaerts im selben Monat: Zaehler und Saison wachsen nicht doppelt.
        store.submitRun(score = 3, epochDay = oct2, month = 10, year = 2026)
        store.submitRun(score = 4, epochDay = oct3, month = 10, year = 2026)
        assertEquals(4, store.runCount)
        assertEquals(19, store.totalScore)
        assertEquals(2, store.daysPlayed)
        assertEquals(oct3, prefs.long("last_played_day", Long.MIN_VALUE))
        assertEquals(2, store.seasonDaysFor(month = 10, year = 2026))

        // Rueckwaerts in einen frueheren Saison-Monat: Oktober-Fenster bleibt stehen.
        store.submitRun(score = 1, epochDay = feb1, month = 2, year = 2026)
        assertEquals(5, store.runCount)
        assertEquals(20, store.totalScore)
        assertEquals(2, store.daysPlayed)
        assertEquals(oct3, prefs.long("last_played_day", Long.MIN_VALUE))
        assertEquals(2, store.seasonDaysFor(month = 10, year = 2026))
        assertEquals(2026 * 100 + 10, prefs.int("season_window", 0))

        // Daily-Serie, Tagesbest und Joker bleiben bei rueckwaerts gestellter Uhr unberuehrt.
        store.addStreakJoker()
        store.submitDailyRun(epochDay = oct2, score = 10)
        store.submitDailyRun(epochDay = oct3, score = 14)
        assertEquals(oct3, store.dailyDay)
        assertEquals(14, store.dailyBest)
        assertEquals(2, store.dailyStreak)
        assertEquals(2, store.bestDailyStreak)
        assertEquals(1, store.streakJokers)

        assertFalse(store.submitDailyRun(epochDay = oct2, score = 99))
        assertEquals(oct3, store.dailyDay)
        assertEquals(14, store.dailyBest)
        assertEquals(2, store.dailyStreak)
        assertEquals(2, store.bestDailyStreak)
        assertEquals(1, store.streakJokers)
    }

    @Test
    fun `rueckwaertsSpringendeUhrSchuetztTagesaufgaben`() {
        val prefs = FakeKeyValueStore()
        val store = GameStore(prefs)
        val earlier = tag - 1
        val today = tag

        val done = store.submitMissionRun(today, alles)
        assertTrue(done.allDoneNow)
        assertTrue(done.jokerEarned)
        assertEquals(3, store.missionsDone)
        assertEquals(1, store.streakJokers)
        val progressBefore = prefs.string("mission_progress")

        // Rueckwaerts springende Uhr liefert den juengeren gespeicherten Stand unveraendert.
        val skewedView = store.missionDayFor(earlier)
        assertEquals(today, skewedView.epochDay)
        assertTrue(skewedView.allDone)
        assertEquals(today, prefs.long("mission_day", Long.MIN_VALUE))
        assertEquals(progressBefore, prefs.string("mission_progress"))

        // Ein Lauf mit aelterem Datum darf weder Aufgaben zuruecksetzen noch Joker/Zaehler farmen.
        val skewedSubmit = store.submitMissionRun(earlier, alles)
        assertTrue(skewedSubmit.completed.isEmpty())
        assertFalse(skewedSubmit.allDoneNow)
        assertFalse(skewedSubmit.jokerEarned)
        assertEquals(3, store.missionsDone)
        assertEquals(1, store.streakJokers)
        assertEquals(today, prefs.long("mission_day", Long.MIN_VALUE))
        assertEquals(progressBefore, prefs.string("mission_progress"))

        // Der naechste echte Tag beginnt weiter sauber bei null.
        val nextDay = store.missionDayFor(today + 1)
        assertEquals(today + 1, nextDay.epochDay)
        assertEquals(listOf(0, 0, 0), nextDay.progress)
    }

    @Test
    fun `hasPlayedDailyOnOrAfterSchuetztBeiRueckwaertsSpringenderUhr`() {
        val store = GameStore(FakeKeyValueStore())
        val today = tag

        assertFalse(store.hasPlayedDailyOnOrAfter(today))

        store.submitDailyRun(today - 1, 5)
        assertFalse(store.hasPlayedDailyOnOrAfter(today))
        assertTrue(store.hasPlayedDailyOnOrAfter(today - 1))

        store.submitDailyRun(today, 5)
        assertTrue(store.hasPlayedDailyOnOrAfter(today))
        assertTrue(store.hasPlayedDailyOnOrAfter(today - 1))
        assertFalse(store.hasPlayedDailyOnOrAfter(today + 1))
    }
}
