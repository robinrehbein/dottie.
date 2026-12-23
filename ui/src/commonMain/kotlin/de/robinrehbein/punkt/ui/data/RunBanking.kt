package de.robinrehbein.punkt.ui.data

import de.robinrehbein.punkt.game.RunFacts
import de.robinrehbein.punkt.game.SkinPaint

/**
 * Ein beendeter Lauf, wie ihn der Speicher braucht. Der Kalender ist der
 * vom START des Laufs (siehe [GameStore.submitRun]).
 */
internal data class FinishedRun(
    val epochDay: Long,
    val month: Int,
    val year: Int,
    val facts: RunFacts
)

/** Was das Verbuchen eines Laufs bewegt hat — für Game-Over und Messung. */
internal data class BankedRun(
    val previousBest: Int,
    val newRecord: Boolean,
    /** War das der erste Daily-Lauf seines Tages (und zählt die Serie weiter)? */
    val firstDailyToday: Boolean,
    val dailyJokersUsed: Int,
    val missions: GameStore.MissionUpdate,
    val skinUnlocked: Boolean
)

/**
 * Schreibt einen Lauf in alle Zähler: Rekord, Ausdauer, Perfekt-Serie,
 * Daily und Tagesaufgaben. Bewusst ohne die Todesursache — auch ein Lauf,
 * den ein Anruf abbricht, geht hier durch und hat keine.
 */
internal fun GameStore.bankRun(run: FinishedRun): BankedRun {
    val facts = run.facts
    val previousBest = bestScore
    // Gezählt wird, was VERDIENT ist: Saison zählt mit, Gönner nie — ein
    // Kauf ist keine Leistung und darf die Feier nicht auslösen.
    val earnedBefore = SkinPaint.earnedCount(stats())
    val newRecord = submitRun(
        score = facts.score,
        epochDay = run.epochDay,
        month = run.month,
        year = run.year
    )
    submitPerfectStreak(facts.maxPerfectStreak)
    var firstDailyToday = false
    var dailyJokersUsed = 0
    if (facts.daily) {
        val dailyDayBefore = dailyDay
        submitDailyRun(run.epochDay, facts.score)
        firstDailyToday = dailyDay == run.epochDay && dailyDayBefore != run.epochDay
        dailyJokersUsed = lastDailyJokersUsed
    }
    // Tagesaufgaben vor der Skin-Prüfung: Die letzte Aufgabe kann
    // STERNCHEN, ORDEN oder POKAL freischalten, und das soll das Game-Over
    // dieses Laufs feiern.
    val missions = submitMissionRun(run.epochDay, facts)
    return BankedRun(
        previousBest = previousBest,
        newRecord = newRecord,
        firstDailyToday = firstDailyToday,
        dailyJokersUsed = dailyJokersUsed,
        missions = missions,
        skinUnlocked = SkinPaint.earnedCount(stats()) > earnedBefore
    )
}
