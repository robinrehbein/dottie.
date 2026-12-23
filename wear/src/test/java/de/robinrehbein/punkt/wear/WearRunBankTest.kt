package de.robinrehbein.punkt.wear

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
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
    }
}
