package de.robinrehbein.punkt.wear

import android.content.SharedPreferences
import de.robinrehbein.punkt.game.ClockParking
import de.robinrehbein.punkt.game.ClockState
import de.robinrehbein.punkt.game.DailyChallenge
import de.robinrehbein.punkt.game.DailyLog
import de.robinrehbein.punkt.game.DailyStand
import de.robinrehbein.punkt.game.SeasonProgress
import de.robinrehbein.punkt.game.SyncState
import java.time.LocalDate

/**
 * Verbucht einen Lauf in den Uhren-Prefs: Rekord, Perfekt-Serie, Ausdauer
 * und Daily.
 *
 * Eine eigene Klasse, weil zwei Wege hierher führen — der Tod und der
 * Abbruch durch ON_PAUSE (siehe WearGameController.bankRun). Sie kennt nur
 * die Prefs-Schnittstelle, keine Haptik, keinen Ton und keinen Context,
 * und ist damit ohne Gerät prüfbar.
 */
internal class WearRunBank(private val prefs: SharedPreferences) {

    /** [epochDay] ist der Tag, an dem der Lauf gestartet ist, nicht "jetzt". */
    fun bank(
        score: Int,
        maxPerfectStreak: Int,
        epochDay: Long,
        daily: Boolean,
        perfectHits: Int = 0,
        blindHits: Int = 0
    ) {
        settleClock(epochDay)
        val editor = prefs.edit()
        if (score > prefs.getInt(KEY_BEST, 0)) editor.putInt(KEY_BEST, score)
        // Beste Perfekt-Serie fortschreiben (Skin-Freischaltung
        // SCHATTEN), wie submitPerfectStreak im Phone-Store.
        if (maxPerfectStreak > prefs.getInt(KEY_BEST_PERFECT, 0)) {
            editor.putInt(KEY_BEST_PERFECT, maxPerfectStreak)
        }
        // Ausdauer-Zähler fortschreiben (Läufe, Punktesumme, Tage, Monate,
        // Saison) — sie tragen die Skins, die nicht am Rekord hängen.
        val before = readProgress()
        appendProgress(
            editor,
            before,
            before.afterRun(score, LocalDate.ofEpochDay(epochDay), perfectHits, blindHits, daily)
        )
        if (daily) appendDailyRun(editor, epochDay, score)
        editor.apply()
    }

    /**
     * Beste je erreichte Daily-Serie, wie bestDailyStreak im Phone-Store.
     * Der Vergleich mit der gespeicherten Serie ist zugleich die
     * Migration: Wer vor v2.23 eine Serie aufgebaut hat, hat den
     * Schlüssel noch nicht — dann ist sie der beste bekannte Wert.
     */
    fun bestDailyStreak(): Int = maxOf(
        prefs.getInt(KEY_BEST_DAILY_STREAK, 0),
        prefs.getInt(KEY_DAILY_STREAK, 0)
    )

    /** Tage, die ein Serien-Joker überbrückt hat (siehe [KEY_JOKER_DAYS]). */
    fun jokerDays(): Set<Long> =
        DailyChallenge.decodeJokerDays(prefs.getString(KEY_JOKER_DAYS, null))

    /**
     * Die gespielten Daily-Tage. Ein Bestand ohne Logbuch beginnt es mit
     * dem, was er weiß: dem letzten Tag und der Serie an ihm.
     */
    fun dailyLog(): DailyLog = DailyLog.decode(prefs.getString(KEY_DAILY_LOG, null))
        .covering(prefs.getLong(KEY_DAILY_DAY, 0L), prefs.getInt(KEY_DAILY_STREAK, 0), jokerDays())

    /** Der Daily-Stand, wie er am Tag [today] gilt (siehe [ClockState]). */
    fun dailyStand(today: Long): DailyStand = clockState().settle(today).stand

    private fun clockState() = ClockState(
        stand = DailyStand(
            day = prefs.getLong(KEY_DAILY_DAY, 0L),
            best = prefs.getInt(KEY_DAILY_BEST, 0),
            streak = prefs.getInt(KEY_DAILY_STREAK, 0),
            log = dailyLog(),
            jokerDays = jokerDays()
        ),
        season = seasonProgress(),
        lastPlayedDay = prefs.getLong(KEY_LAST_PLAYED_DAY, Long.MIN_VALUE),
        parking = ClockParking.decode(prefs.getString(KEY_CLOCK_PARKING, null))
    )

    /**
     * Bringt Daily, Saison und Tageszähler mit der Uhr in Einklang und
     * speichert es, wie settleClock im Phone-Store: bei jedem Start, jeder
     * Rückkehr, vor jedem Lauf und vor jedem Abgleich.
     */
    fun settleClock(today: Long) {
        val before = clockState()
        val after = before.settle(today)
        if (after == before) return
        // Der Bestwert kann noch an der Serie hängen, die gleich weicht.
        val bestStreak = maxOf(bestDailyStreak(), after.stand.streak)
        val editor = prefs.edit()
        if (after.stand != before.stand) {
            editor.putLong(KEY_DAILY_DAY, after.stand.day)
            editor.putInt(KEY_DAILY_BEST, after.stand.best)
            editor.putInt(KEY_DAILY_STREAK, after.stand.streak)
            editor.putInt(KEY_BEST_DAILY_STREAK, bestStreak)
            editor.putString(KEY_DAILY_LOG, after.stand.log.encode())
            editor.putString(KEY_JOKER_DAYS, DailyChallenge.encodeJokerDays(after.stand.jokerDays))
        }
        if (after.season != before.season) putSeasonProgress(editor, after.season)
        if (after.lastPlayedDay != before.lastPlayedDay) {
            editor.putLong(KEY_LAST_PLAYED_DAY, after.lastPlayedDay)
        }
        if (after.parking != before.parking) editor.putString(KEY_CLOCK_PARKING, after.parking.encode())
        editor.apply()
    }

    fun streakJokers(): Int =
        DailyChallenge.jokerBalance(prefs.getInt(KEY_JOKERS_EARNED, 0), jokerDays())

    /**
     * Die gespielten Tage im laufenden Saison-Fenster, wie im Phone-Store:
     * Fehlt die Maske, stammt der Stand aus einer Version, die nur zählte,
     * und wird beim Lesen übernommen.
     */
    fun seasonProgress(): SeasonProgress {
        val window = prefs.getInt(KEY_SEASON_WINDOW, 0)
        val mask = prefs.getInt(KEY_SEASON_MASK, -1)
        return if (mask >= 0) {
            SeasonProgress(window, mask, SeasonProgress.decodeLegacy(prefs.getString(KEY_SEASON_LEGACY, null)))
        } else {
            SeasonProgress.fromLegacy(
                window,
                prefs.getInt(KEY_SEASON_DAYS, 0),
                prefs.getLong(KEY_SEASON_LAST_DAY, Long.MIN_VALUE)
            )
        }
    }

    /**
     * Schreibt den Saison-Teil eines Abgleichs und meldet, ob sich etwas
     * geändert hat. [merged] ist der zusammengeführte Stand: Erst die Tage
     * beider Geräte zusammen können den Skin verdienen.
     */
    fun appendSeasonSync(editor: SharedPreferences.Editor, before: SyncState, merged: SyncState): Boolean {
        val earned = merged.seasonEarned != before.seasonEarned
        if (earned) editor.putInt(KEY_SEASON_EARNED, merged.seasonEarned)
        val days = merged.season != before.season
        if (days) putSeasonProgress(editor, merged.season)
        return earned || days
    }

    /**
     * Schreibt den Daily-Teil eines Abgleichs und meldet, ob sich etwas
     * geändert hat. Alles in einem Editor: Eine Serie darf nie ohne die
     * Tage und Joker dastehen, die sie belegen.
     */
    fun appendDailySync(editor: SharedPreferences.Editor, before: SyncState, merged: SyncState): Boolean {
        var changed = false
        if (merged.dailyDay != before.dailyDay ||
            merged.dailyBest != before.dailyBest ||
            merged.dailyStreak != before.dailyStreak
        ) {
            editor.putLong(KEY_DAILY_DAY, merged.dailyDay)
            editor.putInt(KEY_DAILY_BEST, merged.dailyBest)
            editor.putInt(KEY_DAILY_STREAK, merged.dailyStreak)
            changed = true
        }
        if (merged.dailyLog != before.dailyLog) {
            editor.putString(KEY_DAILY_LOG, merged.dailyLog.encode())
            changed = true
        }
        if (merged.jokersEarned != before.jokersEarned) {
            editor.putInt(KEY_JOKERS_EARNED, merged.jokersEarned)
            changed = true
        }
        if (merged.jokerDays != before.jokerDays) {
            editor.putString(KEY_JOKER_DAYS, DailyChallenge.encodeJokerDays(merged.jokerDays))
            changed = true
        }
        // Getrennt vom Block mit Tag und Serie: Die laufende Serie darf beim
        // Abgleich auch kleiner werden (eine Lücke reißt sie), der
        // Bestwert nie. Verglichen wird mit dem ROHEN Wert aus den Prefs:
        // Ein Bestand ohne den Schlüssel leiht sich seinen Bestwert von
        // der laufenden Serie — genau die wird hier gerade womöglich
        // kleiner geschrieben.
        val bestDaily = maxOf(merged.bestDailyStreak, before.bestDailyStreak)
        if (bestDaily > prefs.getInt(KEY_BEST_DAILY_STREAK, 0)) {
            editor.putInt(KEY_BEST_DAILY_STREAK, bestDaily)
            changed = true
        }
        return changed
    }

    /** Der gespeicherte Ausdauer-Stand als reine Zahlen. */
    private fun readProgress(): WearProgress = WearProgress(
        runCount = prefs.getInt(KEY_RUNS, 0),
        totalScore = prefs.getInt(KEY_TOTAL_SCORE, 0),
        daysPlayed = prefs.getInt(KEY_DAYS_PLAYED, 0),
        lastPlayedDay = prefs.getLong(KEY_LAST_PLAYED_DAY, Long.MIN_VALUE),
        monthsPlayed = prefs.getInt(KEY_MONTHS_PLAYED, 0),
        seasonEarned = prefs.getInt(KEY_SEASON_EARNED, 0),
        season = seasonProgress(),
        totalPerfects = prefs.getInt(KEY_TOTAL_PERFECTS, 0),
        totalBlindHits = prefs.getInt(KEY_TOTAL_BLIND_HITS, 0),
        dailyRuns = prefs.getInt(KEY_DAILY_RUNS, 0)
    )

    /** Nur schreiben, was sich geändert hat — der Rest ist schon da. */
    private fun appendProgress(
        editor: SharedPreferences.Editor,
        before: WearProgress,
        after: WearProgress
    ) {
        if (after.runCount != before.runCount) editor.putInt(KEY_RUNS, after.runCount)
        if (after.totalScore != before.totalScore) {
            editor.putInt(KEY_TOTAL_SCORE, after.totalScore)
        }
        if (after.daysPlayed != before.daysPlayed) {
            editor.putInt(KEY_DAYS_PLAYED, after.daysPlayed)
        }
        if (after.lastPlayedDay != before.lastPlayedDay) {
            editor.putLong(KEY_LAST_PLAYED_DAY, after.lastPlayedDay)
        }
        if (after.monthsPlayed != before.monthsPlayed) {
            editor.putInt(KEY_MONTHS_PLAYED, after.monthsPlayed)
        }
        if (after.seasonEarned != before.seasonEarned) {
            editor.putInt(KEY_SEASON_EARNED, after.seasonEarned)
        }
        if (after.season != before.season) putSeasonProgress(editor, after.season)
        if (after.totalPerfects != before.totalPerfects) {
            editor.putInt(KEY_TOTAL_PERFECTS, after.totalPerfects)
        }
        if (after.totalBlindHits != before.totalBlindHits) {
            editor.putInt(KEY_TOTAL_BLIND_HITS, after.totalBlindHits)
        }
        if (after.dailyRuns != before.dailyRuns) {
            editor.putInt(KEY_DAILY_RUNS, after.dailyRuns)
        }
    }

    /** Immer alle drei zusammen: Eine Maske ohne ihr Fenster wäre wertlos. */
    private fun putSeasonProgress(editor: SharedPreferences.Editor, season: SeasonProgress) {
        editor.putInt(KEY_SEASON_WINDOW, season.window)
        editor.putInt(KEY_SEASON_MASK, season.dayMask)
        editor.putString(KEY_SEASON_LEGACY, SeasonProgress.encodeLegacy(season.legacy))
    }

    /**
     * Beendeter Daily-Lauf, gleiche Regeln wie submitDailyRun im
     * Phone-Store: Nur der erste Lauf des Tages schreibt die Tages-Serie
     * fort (DailyChallenge.nextStreak aus :core, samt Serien-Jokern)
     * und setzt den Tagesbest neu; danach zählt für den Tag nur noch ein
     * besserer Tagesbest.
     */
    private fun appendDailyRun(
        editor: SharedPreferences.Editor,
        epochDay: Long,
        score: Int
    ) {
        val stand = dailyStand(epochDay)
        val update = WearDailyRun.compute(
            storedDay = stand.day,
            storedBest = stand.best,
            storedStreak = stand.streak,
            storedBestStreak = bestDailyStreak(),
            epochDay = epochDay,
            score = score,
            jokers = DailyChallenge.jokerBalance(prefs.getInt(KEY_JOKERS_EARNED, 0), stand.jokerDays)
        ) ?: return
        if (update.writeDay) {
            // Im selben Editor wie Tag und Serie, damit nie eine gerettete
            // Serie ohne ausgegebenen Joker dasteht.
            val jokers = stand.jokerDays + update.bridgedDays
            if (jokers != jokerDays()) {
                editor.putString(KEY_JOKER_DAYS, DailyChallenge.encodeJokerDays(jokers))
            }
            editor.putInt(KEY_DAILY_STREAK, update.streak)
            editor.putInt(KEY_BEST_DAILY_STREAK, update.bestStreak)
            editor.putLong(KEY_DAILY_DAY, update.day)
            editor.putString(KEY_DAILY_LOG, stand.log.with(update.day, update.streak).encode())
        }
        editor.putInt(KEY_DAILY_BEST, update.best)
    }
}
