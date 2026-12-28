package de.robinrehbein.punkt.wear

import de.robinrehbein.punkt.game.ClockGuard
import de.robinrehbein.punkt.game.Season
import de.robinrehbein.punkt.game.SeasonProgress
import java.time.LocalDate

/**
 * Die Ausdauer-Buchführung der Uhr als reine Rechnung: Läufe,
 * Punktesumme, Tage, Monats-Maske und Saison-Fortschritt.
 *
 * Bewusst ohne Android — [WearGameController] lädt die Werte aus den
 * Prefs, lässt hier rechnen und schreibt das Ergebnis zurück. Damit ist
 * die Buchführung als Unit-Test prüfbar, genau wie SyncState in :core.
 * Die Regeln sind unverändert die von writeSeasonProgress/submitRun im
 * Phone-Store — nur eben ohne SharedPreferences dazwischen.
 */
internal data class WearProgress(
    val runCount: Int = 0,
    val totalScore: Int = 0,
    val daysPlayed: Int = 0,
    /** Zuletzt gezählter Kalendertag; MIN_VALUE = noch nie gespielt. */
    val lastPlayedDay: Long = Long.MIN_VALUE,
    /** 12-Bit-Maske (Bit 0 = Januar): Derselbe Monat zählt nur einmal. */
    val monthsPlayed: Int = 0,
    /** Dauerhafte Maske der verdienten Saison-Skins (Season.bit). */
    val seasonEarned: Int = 0,
    /** Die gespielten Tage im laufenden Saison-Fenster. */
    val season: SeasonProgress = SeasonProgress(),
    val totalPerfects: Int = 0,
    val totalBlindHits: Int = 0,
    val dailyRuns: Int = 0
) {

    /** Laufendes Saison-Fenster als Jahr*100+Monat, 0 = keins. */
    val seasonWindow: Int get() = season.window

    /** Tage mit Lauf im laufenden Fenster. */
    val seasonDays: Int get() = season.days

    /**
     * Ein beendeter Lauf. [date] ist der Tag, dem der Lauf zugerechnet
     * ist — der, an dem er GESTARTET wurde (der Controller fixiert ihn in
     * prepareRun), nicht "jetzt": Ein Lauf über Mitternacht darf nicht in
     * zwei Tagestöpfe fallen.
     */
    fun afterRun(
        score: Int,
        date: LocalDate,
        perfectHits: Int = 0,
        blindHits: Int = 0,
        daily: Boolean = false
    ): WearProgress {
        val safeScore = score.coerceAtLeast(0)
        val safePerfects = perfectHits.coerceAtLeast(0)
        val safeBlinds = blindHits.coerceAtLeast(0)
        val epochDay = date.toEpochDay()
        // Der letzte Tag steht als Marke daneben, damit mehrere Läufe an
        // einem Tag nur einen Tag zählen.
        val newDay = epochDay > lastPlayedDay
        // Eine Marke weit in der Zukunft hielte den Zähler an. WearRunBank
        // legt sie vorher beiseite; käme doch eine an, rückt sie auf heute, ohne zu zählen: Ob heute schon gezählt
        // ist, weiß niemand mehr.
        val moveMark = newDay || ClockGuard.isWrongClock(lastPlayedDay, epochDay)
        return copy(
            runCount = (runCount.toLong() + 1L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            totalScore = (totalScore.toLong() + safeScore).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            daysPlayed = if (newDay) {
                (daysPlayed.toLong() + 1L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            } else {
                daysPlayed
            },
            lastPlayedDay = if (moveMark) epochDay else lastPlayedDay,
            monthsPlayed = monthsPlayed or (1 shl (date.monthValue - 1)),
            totalPerfects = (totalPerfects.toLong() + safePerfects).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            totalBlindHits = (totalBlindHits.toLong() + safeBlinds).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            dailyRuns = if (daily) (dailyRuns.toLong() + 1L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt() else dailyRuns
        ).withSeasonProgress(date, epochDay)
    }

    /**
     * Saison-Fortschritt: Tage mit mindestens einem Lauf im aktiven
     * Saison-Monat. Ist die Marke erreicht, wandert das Bit in die
     * dauerhafte Maske und bleibt dort — der Kalender allein würde den
     * Kürbis im November wieder wegnehmen.
     */
    private fun withSeasonProgress(date: LocalDate, epochDay: Long): WearProgress {
        val season = Season.forMonth(date.monthValue) ?: return this
        // Verdient ist verdient: Steht das Bit, ist am Fortschritt nichts
        // mehr zu rechnen.
        if (seasonEarned and season.bit != 0) return this
        // Fenster-Schlüssel: Derselbe Monat im nächsten Jahr fängt bei
        // null an, sonst ließe sich der Skin über Jahre zusammenstückeln.
        val after = this.season.played(epochDay, date.year * 100 + date.monthValue)
        return copy(season = after, seasonEarned = seasonEarned or after.earnedBit)
    }
}
