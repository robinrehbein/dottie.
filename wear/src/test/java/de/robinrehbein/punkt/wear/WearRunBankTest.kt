package de.robinrehbein.punkt.wear

import android.content.SharedPreferences
import de.robinrehbein.punkt.game.DailyLog
import de.robinrehbein.punkt.game.Season
import de.robinrehbein.punkt.game.SeasonProgress
import de.robinrehbein.punkt.game.SyncState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Das Verbuchen eines Laufs auf der Uhr — der Weg, den Tod und ON_PAUSE
 * gemeinsam gehen (WearGameController.bankRun).
 */
class WearRunBankTest {

    private val prefs = FakePrefs()
    private val bank = WearRunBank(prefs)

    @Test
    fun `ein Lauf landet in Rekord, Serie und Ausdauer`() {
        bank.bank(score = 12, maxPerfectStreak = 4, epochDay = DAY, daily = false)
        assertEquals(12, prefs.getInt(KEY_BEST, 0))
        assertEquals(4, prefs.getInt(KEY_BEST_PERFECT, 0))
        assertEquals(1, prefs.getInt(KEY_RUNS, 0))
        assertEquals(12, prefs.getInt(KEY_TOTAL_SCORE, 0))
        assertEquals(1, prefs.getInt(KEY_DAYS_PLAYED, 0))
        assertEquals("ein freier Lauf ist keine Daily", 0L, prefs.getLong(KEY_DAILY_DAY, 0L))
    }

    @Test
    fun `ein schwaecherer Lauf senkt keinen Bestwert`() {
        bank.bank(score = 12, maxPerfectStreak = 4, epochDay = DAY, daily = false)
        bank.bank(score = 3, maxPerfectStreak = 1, epochDay = DAY, daily = false)
        assertEquals(12, prefs.getInt(KEY_BEST, 0))
        assertEquals(4, prefs.getInt(KEY_BEST_PERFECT, 0))
        assertEquals(2, prefs.getInt(KEY_RUNS, 0))
        assertEquals(15, prefs.getInt(KEY_TOTAL_SCORE, 0))
    }

    @Test
    fun `die Daily zaehlt ihren Tag genau einmal`() {
        bank.bank(score = 5, maxPerfectStreak = 0, epochDay = DAY - 1, daily = true)
        bank.bank(score = 9, maxPerfectStreak = 0, epochDay = DAY, daily = true)
        bank.bank(score = 7, maxPerfectStreak = 0, epochDay = DAY, daily = true)
        assertEquals(DAY, prefs.getLong(KEY_DAILY_DAY, 0L))
        assertEquals(9, prefs.getInt(KEY_DAILY_BEST, 0))
        assertEquals(2, prefs.getInt(KEY_DAILY_STREAK, 0))
        assertEquals(2, bank.bestDailyStreak())
    }

    @Test
    fun `ein Joker vom Telefon rettet die Serie und ist danach ausgegeben`() {
        prefs.edit()
            .putLong(KEY_DAILY_DAY, DAY - 2)
            .putInt(KEY_DAILY_STREAK, 10)
            .putInt(KEY_JOKERS_EARNED, 1)
            .apply()
        bank.bank(score = 5, maxPerfectStreak = 0, epochDay = DAY, daily = true)
        assertEquals(11, prefs.getInt(KEY_DAILY_STREAK, 0))
        assertEquals(setOf(DAY - 1), bank.jokerDays())
        assertEquals(0, bank.streakJokers())
    }

    // ===== Daily-Tage über beide Geräte =====

    private fun dailyStand() = SyncState(
        dailyDay = prefs.getLong(KEY_DAILY_DAY, 0L),
        dailyBest = prefs.getInt(KEY_DAILY_BEST, 0),
        dailyStreak = prefs.getInt(KEY_DAILY_STREAK, 0),
        bestDailyStreak = bank.bestDailyStreak(),
        jokersEarned = prefs.getInt(KEY_JOKERS_EARNED, 0),
        jokerDays = bank.jokerDays(),
        dailyLog = bank.dailyLog()
    )

    /** Der Daily-Teil von WearGameController.applySync. */
    private fun gleicheDailyAb(telefon: SyncState): Boolean {
        val before = dailyStand()
        val editor = prefs.edit()
        val changed = bank.appendDailySync(editor, before, before.mergedWith(telefon))
        editor.apply()
        return changed
    }

    private fun spieleDaily(vararg tage: Long) =
        tage.forEach { bank.bank(score = 5, maxPerfectStreak = 0, epochDay = it, daily = true) }

    @Test
    fun `abwechselnd mit dem Telefon gespielt haelt die Uhr die Serie`() {
        // Bestand ohne Logbuch: beide standen an Tag 0 bei 9.
        prefs.edit().putLong(KEY_DAILY_DAY, DAY).putInt(KEY_DAILY_STREAK, 9).apply()
        spieleDaily(DAY + 2, DAY + 4)
        assertEquals(1, prefs.getInt(KEY_DAILY_STREAK, 0))

        val telefon = SyncState(
            dailyDay = DAY + 3,
            dailyBest = 7,
            dailyStreak = 1,
            bestDailyStreak = 10,
            dailyLog = DailyLog(mapOf(DAY to 9, DAY + 1 to 10, DAY + 3 to 1))
        )
        assertTrue(gleicheDailyAb(telefon))
        assertEquals(DAY + 4, prefs.getLong(KEY_DAILY_DAY, 0L))
        assertEquals(13, prefs.getInt(KEY_DAILY_STREAK, 0))
        assertEquals(13, prefs.getInt(KEY_BEST_DAILY_STREAK, 0))
        assertFalse("ein zweites Mal ist nichts neu", gleicheDailyAb(telefon))

        spieleDaily(DAY + 5)
        assertEquals(14, prefs.getInt(KEY_DAILY_STREAK, 0))
    }

    @Test
    fun `ein Bestand ohne Logbuch meldet beim ersten Abgleich nichts Neues`() {
        prefs.edit()
            .putLong(KEY_DAILY_DAY, DAY)
            .putInt(KEY_DAILY_STREAK, 9)
            .putInt(KEY_BEST_DAILY_STREAK, 9)
            .apply()
        assertFalse(gleicheDailyAb(dailyStand()))
        assertFalse(gleicheDailyAb(SyncState()))
        assertEquals(mapOf(DAY to 9), bank.dailyLog().streaks)
    }

    // ===== Die Uhr ging einmal vor =====

    @Test
    fun `nach einem Lauf im falschen Jahr geht es heute normal weiter`() {
        val heute = 20_854L
        spieleDaily(heute - 2, heute - 1, heute + 365)
        assertEquals(heute - 1, bank.dailyStand(heute).day)
        val tage = prefs.getInt(KEY_DAYS_PLAYED, 0)

        spieleDaily(heute)
        assertEquals(heute, prefs.getLong(KEY_DAILY_DAY, 0L))
        assertEquals(3, prefs.getInt(KEY_DAILY_STREAK, 0))
        assertEquals(3, bank.bestDailyStreak())
        assertEquals(heute, prefs.getLong(KEY_LAST_PLAYED_DAY, 0L))
        assertEquals("nur die Marke rueckt", tage, prefs.getInt(KEY_DAYS_PLAYED, 0))

        // Noch einmal hin und her: heute zaehlt nicht doppelt.
        spieleDaily(heute + 365, heute)
        assertEquals(heute, prefs.getLong(KEY_DAILY_DAY, 0L))
        assertEquals(3, prefs.getInt(KEY_DAILY_STREAK, 0))
        assertEquals(mapOf(heute - 2 to 1, heute - 1 to 2, heute to 3), bank.dailyLog().streaks)

        spieleDaily(heute + 1)
        assertEquals(4, prefs.getInt(KEY_DAILY_STREAK, 0))
        // Der falsche Tag war beim ersten Mal schon gezählt, seine Marke
        // lag bereit: Es kommt nur der neue dazu.
        assertEquals(tage + 1, prefs.getInt(KEY_DAYS_PLAYED, 0))
    }

    @Test
    fun `nach einem Lauf im Januar kommt die Serie vom Juni von selbst zurueck`() {
        val januar = 20_828L
        val juni = 20_979L
        spieleDaily(*(juni - 99..juni).toList().toLongArray())
        val tage = prefs.getInt(KEY_DAYS_PLAYED, 0)
        spieleDaily(januar)
        assertEquals(1, prefs.getInt(KEY_DAILY_STREAK, 0))

        bank.settleClock(juni)
        assertEquals(juni, prefs.getLong(KEY_DAILY_DAY, 0L))
        assertEquals(5, prefs.getInt(KEY_DAILY_BEST, 0))
        spieleDaily(juni + 1)
        assertEquals(101, prefs.getInt(KEY_DAILY_STREAK, 0))
        assertEquals(tage + 1, prefs.getInt(KEY_DAYS_PLAYED, 0))
    }

    @Test
    fun `auch ein frisch aktualisierter Bestand verliert seine Serie nicht`() {
        val juni = 20_979L
        prefs.edit().putLong(KEY_DAILY_DAY, juni).putInt(KEY_DAILY_STREAK, 100).apply()
        spieleDaily(juni - 28)
        assertEquals(1, prefs.getInt(KEY_DAILY_STREAK, 0))
        spieleDaily(juni + 1)
        assertEquals(101, prefs.getInt(KEY_DAILY_STREAK, 0))
    }

    @Test
    fun `ohne Lauf rueckt der falsche Tag nicht wieder unter die Schwelle`() {
        val heute = 20_854L
        spieleDaily(heute - 1, heute, heute + 30)
        bank.settleClock(heute)
        assertEquals(heute, prefs.getLong(KEY_DAILY_DAY, 0L))
        spieleDaily(heute + 4)
        assertEquals(heute + 4, prefs.getLong(KEY_DAILY_DAY, 0L))
    }

    @Test
    fun `eine nachgehende Uhr loescht weder Saison-Tage noch zaehlt sie Tage neu`() {
        val april = 20_909L
        for (tag in april..april + 3) bank.bank(5, 0, tag, daily = false)
        for (tag in april - 2..april + 1) bank.bank(5, 0, tag, daily = false)
        assertEquals(4, prefs.getInt(KEY_DAYS_PLAYED, 0))
        // Der Februar ist auch ein Saison-Monat und verdrängte den April.
        bank.bank(5, 0, april - 40, daily = false)
        assertEquals(1, bank.seasonProgress().days)
        bank.settleClock(april + 3)
        assertEquals(4, bank.seasonProgress().days)
        assertEquals(4, prefs.getInt(KEY_DAYS_PLAYED, 0))
    }

    // ===== Saison-Tage über beide Geräte =====

    private fun spieleOktober(vararg tage: Int) = tage.forEach {
        bank.bank(score = 1, maxPerfectStreak = 0, epochDay = OKT_1 + it - 1, daily = false)
    }

    private fun saisonStand() = SyncState(
        seasonEarned = prefs.getInt(KEY_SEASON_EARNED, 0),
        season = bank.seasonProgress()
    )

    /** Der Saison-Teil von WearGameController.applySync. */
    private fun gleicheAb(telefon: SyncState): Boolean {
        val before = saisonStand()
        val editor = prefs.edit()
        val changed = bank.appendSeasonSync(editor, before, before.mergedWith(telefon))
        editor.apply()
        return changed
    }

    @Test
    fun `zwei Tage auf der Uhr und drei vom Telefon verdienen den Kuerbis`() {
        spieleOktober(2, 4)
        val telefon = SyncState(season = SeasonProgress(202_610, 0b10101))
        assertTrue(gleicheAb(telefon))
        assertEquals(5, bank.seasonProgress().days)
        assertEquals(Season.KUERBIS.bit, prefs.getInt(KEY_SEASON_EARNED, 0))
        assertFalse("ein zweites Mal ist nichts neu", gleicheAb(telefon))
    }

    @Test
    fun `derselbe Tag auf Uhr und Telefon zaehlt einmal, der naechste Lauf rechnet weiter`() {
        spieleOktober(1, 2)
        assertTrue(gleicheAb(SyncState(season = SeasonProgress(202_610, 0b1110))))
        assertEquals(4, bank.seasonProgress().days)
        spieleOktober(4)
        assertEquals(4, bank.seasonProgress().days)
        assertEquals(0, prefs.getInt(KEY_SEASON_EARNED, 0))
        spieleOktober(5)
        assertEquals(Season.KUERBIS.bit, prefs.getInt(KEY_SEASON_EARNED, 0))
    }

    @Test
    fun `ein Bestand mit blossem Zaehler behaelt seine Tage`() {
        prefs.edit()
            .putInt(KEY_SEASON_WINDOW, 202_610)
            .putInt(KEY_SEASON_DAYS, 3)
            .putLong(KEY_SEASON_LAST_DAY, OKT_1 + 9)
            .apply()
        assertEquals(3, bank.seasonProgress().days)
        spieleOktober(10)
        assertEquals("der letzte Tag war schon gezaehlt", 3, bank.seasonProgress().days)
        // Die Tage des Telefons koennen dieselben sein: keiner kommt dazu.
        gleicheAb(SyncState(season = SeasonProgress(202_610, 0b110000000)))
        assertEquals(3, bank.seasonProgress().days)
        spieleOktober(11, 12)
        assertEquals(5, bank.seasonProgress().days)
        assertEquals(Season.KUERBIS.bit, prefs.getInt(KEY_SEASON_EARNED, 0))
    }

    @Test
    fun `ein aelteres Telefon ohne Saison-Tage aendert nichts`() {
        spieleOktober(1, 2)
        assertFalse(gleicheAb(SyncState()))
        assertEquals(2, bank.seasonProgress().days)
    }

    /** Prefs im Arbeitsspeicher; geschrieben wird wie am Gerät erst mit apply(). */
    private class FakePrefs : SharedPreferences {
        private val werte = mutableMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = werte
        override fun getString(key: String, def: String?) = werte[key] as? String ?: def

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String, def: MutableSet<String>?) =
            werte[key] as? MutableSet<String> ?: def
        override fun getInt(key: String, def: Int) = werte[key] as? Int ?: def
        override fun getLong(key: String, def: Long) = werte[key] as? Long ?: def
        override fun getFloat(key: String, def: Float) = werte[key] as? Float ?: def
        override fun getBoolean(key: String, def: Boolean) = werte[key] as? Boolean ?: def
        override fun contains(key: String) = key in werte
        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) = Unit

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val offen = mutableMapOf<String, Any?>()
            private fun put(key: String, value: Any?) = apply { offen[key] = value }
            override fun putString(key: String, value: String?) = put(key, value)
            override fun putStringSet(key: String, values: MutableSet<String>?) = put(key, values)
            override fun putInt(key: String, value: Int) = put(key, value)
            override fun putLong(key: String, value: Long) = put(key, value)
            override fun putFloat(key: String, value: Float) = put(key, value)
            override fun putBoolean(key: String, value: Boolean) = put(key, value)
            override fun remove(key: String) = put(key, null)
            override fun clear() = apply { werte.keys.forEach { offen[it] = null } }
            override fun commit(): Boolean {
                offen.forEach { (key, value) -> if (value == null) werte.remove(key) else werte[key] = value }
                return true
            }
            override fun apply() {
                commit()
            }
        }
    }

    private companion object {
        const val DAY = 20_300L

        /** 1. Oktober 2026 als Epoch-Day. */
        const val OKT_1 = 20_727L
    }
}
