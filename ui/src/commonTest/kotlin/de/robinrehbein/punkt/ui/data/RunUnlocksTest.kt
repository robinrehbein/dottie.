package de.robinrehbein.punkt.ui.data

import de.robinrehbein.punkt.game.CardFrame
import de.robinrehbein.punkt.game.RunFacts
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SkinPaint
import de.robinrehbein.punkt.game.SkinStats
import de.robinrehbein.punkt.game.SoundSetId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Was ein Lauf geöffnet hat, beim Namen — und wie viel davon Platz bekommt. */
class RunUnlocksTest {

    private fun lauf(day: Long = 20_000L, month: Int = 6, score: Int = 1) = FinishedRun(
        epochDay = day,
        month = month,
        year = 2026,
        facts = RunFacts(score = score, perfectHits = 0, maxPerfectStreak = 0, blindHits = 0, daily = false)
    )

    @Test
    fun `Welt und Skin aus demselben Lauf stehen beide da und die Welt vorn`() {
        val store = GameStore(FakeKeyValueStore().apply { edit { putInt("run_count_timing", 99) } })
        val banked = store.bankRun(lauf())
        assertEquals(
            listOf(RunUnlock.Scene(SceneId.WUESTE), RunUnlock.Skin(SkinId.TIGER)),
            banked.unlocks
        )
        assertFalse(banked.seasonSkinUnlocked)
        assertTrue(banked.skinUnlocked)
        assertEquals(emptyList(), store.bankRun(lauf()).unlocks, "derselbe Fund zählt nur einmal")
    }

    @Test
    fun `ein Ton-Set wird genannt`() {
        val store = GameStore(FakeKeyValueStore().apply { edit { putInt("run_count_timing", 149) } })
        assertTrue(RunUnlock.Sound(SoundSetId.TROMMEL) in store.bankRun(lauf()).unlocks)
    }

    @Test
    fun `ein Rahmen wird genannt und Welten stehen vor Skins vor Toenen vor Rahmen`() {
        val vorher = SkinStats(bestScore = 0, bestPerfectStreak = 0, bestDailyStreak = 0)
        val nachher = SkinStats(bestScore = 90, bestPerfectStreak = 20, bestDailyStreak = 10, runCount = 150, totalScore = 25_000)
        val arten = runUnlocks(vorher, nachher).map {
            when (it) {
                is RunUnlock.Scene -> 0
                is RunUnlock.Skin -> 1
                is RunUnlock.Sound -> 2
                is RunUnlock.Frame -> 3
            }
        }
        assertEquals(arten.sorted(), arten)
        assertEquals(setOf(0, 1, 2, 3), arten.toSet())
    }

    @Test
    fun `der Saison-Skin meldet sich ohne Namen und kein zweites Mal`() {
        val store = GameStore(FakeKeyValueStore())
        val gefeiert = (0L until 31L).map { store.bankRun(lauf(day = 20_728L + it, month = 10)) }
            .filter { it.seasonSkinUnlocked }
        assertEquals(1, gefeiert.size)
        assertTrue(gefeiert.single().skinUnlocked)
        assertTrue(gefeiert.single().unlocks.none { it is RunUnlock.Skin && SkinPaint.isSeasonal(it.id) })
    }

    @Test
    fun `hoechstens zwei Zeilen und der Rest als Zahl`() {
        val funde = listOf(
            RunUnlock.Scene(SceneId.WUESTE),
            RunUnlock.Skin(SkinId.TIGER),
            RunUnlock.Sound(SoundSetId.TROMMEL),
            RunUnlock.Frame(CardFrame.ZINNEN)
        )
        assertEquals(UnlockLines(emptyList(), 0), unlockLines(emptyList(), seasonSkin = true))
        assertEquals(UnlockLines(funde.take(2), 0), unlockLines(funde.take(2), seasonSkin = false))
        assertEquals(UnlockLines(funde.take(2), 2), unlockLines(funde, seasonSkin = false))
        // Der Saison-Skin belegt einen der beiden Plätze.
        assertEquals(UnlockLines(funde.take(1), 3), unlockLines(funde, seasonSkin = true))
    }
}
