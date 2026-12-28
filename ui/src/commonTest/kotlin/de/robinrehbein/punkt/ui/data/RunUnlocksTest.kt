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
                is RunUnlock.Trail -> 3
                is RunUnlock.Frame -> 4
            }
        }
        assertEquals(arten.sorted(), arten)
        assertEquals(setOf(0, 1, 2, 3, 4), arten.toSet())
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
    fun `ein einzelner Fund behaelt seinen Namen`() {
        for (fund in listOf(
            RunUnlock.Scene(SceneId.WUESTE),
            RunUnlock.Skin(SkinId.LAVA),
            RunUnlock.Sound(SoundSetId.TROMMEL),
            RunUnlock.Frame(CardFrame.ZINNEN)
        )) {
            assertEquals(UnlockSummary.Named(fund), unlockSummary(listOf(fund), seasonSkin = false))
        }
        assertEquals(UnlockSummary.SeasonSkin, unlockSummary(emptyList(), seasonSkin = true))
        assertEquals(null, unlockSummary(emptyList(), seasonSkin = false))
    }

    @Test
    fun `mehrere Funde werden je Art gezaehlt und keiner geht verloren`() {
        val funde = listOf(
            RunUnlock.Scene(SceneId.WUESTE),
            RunUnlock.Skin(SkinId.TIGER),
            RunUnlock.Skin(SkinId.LAVA),
            RunUnlock.Sound(SoundSetId.TROMMEL),
            RunUnlock.Frame(CardFrame.ZINNEN)
        )
        assertEquals(UnlockSummary.Counts(scenes = 1, skins = 2, sounds = 1, frames = 1), unlockSummary(funde, seasonSkin = false))
        // Der Saison-Skin zählt als Skin mit.
        assertEquals(UnlockSummary.Counts(scenes = 1, skins = 3, sounds = 1, frames = 1), unlockSummary(funde, seasonSkin = true))
        assertEquals(
            UnlockSummary.Counts(scenes = 1, skins = 1, sounds = 0, frames = 0),
            unlockSummary(funde.take(1), seasonSkin = true)
        )
    }
}
