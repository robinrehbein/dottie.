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
    /**
     * Hat der Lauf eine frühere Daily desselben Tages übertroffen? Der
     * erste Lauf des Tages ist immer der beste — das ist keine Feier wert.
     */
    val dailyBestBeaten: Boolean,
    val missions: GameStore.MissionUpdate,
    /** Irgendein verdienter Skin, Saison eingeschlossen — für die Messung. */
    val skinUnlocked: Boolean,
    /** Was der Lauf in der Sammlung geöffnet hat, mit Namen (siehe [runUnlocks]). */
    val unlocks: List<RunUnlock>,
    /** Ein Saison-Skin ist dazugekommen — er steht nie in [unlocks]. */
    val seasonSkinUnlocked: Boolean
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
    val statsBefore = stats()
    val earnedBefore = SkinPaint.earnedCount(statsBefore)
    val newRecord = submitRun(
        score = facts.score,
        epochDay = run.epochDay,
        month = run.month,
        year = run.year
    )
    submitPerfectStreak(facts.maxPerfectStreak)
    submitRunSkills(facts.perfectHits, facts.blindHits, facts.daily)
    var firstDailyToday = false
    var dailyJokersUsed = 0
    var dailyBestBeaten = false
    if (facts.daily) {
        val dailyDayBefore = dailyDayAsOf(run.epochDay)
        val newDayBest = submitDailyRun(run.epochDay, facts.score)
        dailyBestBeaten = newDayBest && dailyDayBefore == run.epochDay
        firstDailyToday = dailyDay == run.epochDay && dailyDayBefore != run.epochDay
        dailyJokersUsed = lastDailyJokersUsed
    }
    // Tagesaufgaben vor der Skin-Prüfung: Die letzte Aufgabe kann
    // STERNCHEN, ORDEN oder POKAL freischalten, und das soll das Game-Over
    // dieses Laufs feiern.
    val missions = submitMissionRun(run.epochDay, facts)
    val statsAfter = stats()
    val newlyEarned = SkinPaint.earnedCount(statsAfter) - earnedBefore
    val unlocks = runUnlocks(statsBefore, statsAfter)
    return BankedRun(
        previousBest = previousBest,
        newRecord = newRecord,
        firstDailyToday = firstDailyToday,
        dailyJokersUsed = dailyJokersUsed,
        dailyBestBeaten = dailyBestBeaten,
        missions = missions,
        skinUnlocked = newlyEarned > 0,
        unlocks = unlocks,
        // Was gezählt wurde, aber keinen Namen in der Liste hat, ist Saison.
        seasonSkinUnlocked = newlyEarned > unlocks.count { it is RunUnlock.Skin }
    )
}
