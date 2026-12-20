package de.robinrehbein.punkt.ui.platform

import de.robinrehbein.punkt.game.DailyMissions
import de.robinrehbein.punkt.game.DeathCause
import de.robinrehbein.punkt.game.Twist
import de.robinrehbein.punkt.ui.data.EarlyFunnelSummary
import de.robinrehbein.punkt.ui.data.FakeKeyValueStore
import de.robinrehbein.punkt.ui.data.GameStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Die Ereignisse bleiben in den Grenzen von Firebase Analytics — sonst
 * verwirft Firebase sie still, und die Zahlen fehlen, ohne dass es
 * jemand merkt.
 */
class TelemetryTest {

    private val name = Regex("^[a-z][a-z0-9_]{0,39}$")

    private val alle = listOf(
        Telemetry.runEnd(
            score = 23, hits = 17, cause = DeathCause.EARLY, missSeconds = 0.034f,
            daily = true, runNumber = 120, bestBefore = 41, newRecord = false,
            maxPerfectStreak = 4, activeTwists = setOf(Twist.FAKE, Twist.PULSE), skin = "KLASSIK"
        ),
        Telemetry.dailyEnd(12, 5, 1),
        Telemetry.missionDone(DailyMissions.forDay(20_000L, 2)[0], 2, allDone = true),
        Telemetry.jokerEarned("missions", 1),
        Telemetry.streakRescue("watched", 9),
        Telemetry.skinUnlocked(25),
        Telemetry.reminder("prompt_yes"),
        Telemetry.reminderOpened("risk"),
        Telemetry.openScreen("stats"),
        Telemetry.share(30, daily = false),
        Telemetry.adInterstitialShown(3),
        Telemetry.adRewardedCompleted("scene"),
        Telemetry.iapOfferShown("game_over_nudge"),
        Telemetry.iapPurchased("remove_ads"),
        Telemetry.reviewRequested("record"),
        Telemetry.earlyFunnelSummary(5, 14, "early")
    )

    @Test
    fun `Namen und Parameter halten die Grenzen ein`() {
        alle.forEach { e ->
            assertTrue(name.matches(e.name), "Ereignisname: ${e.name}")
            assertTrue(e.params.size <= 25, "zu viele Parameter: ${e.name}")
            e.params.forEach { (k, v) ->
                assertTrue(name.matches(k), "Parametername: $k")
                assertTrue(v is Long || v is String, "Wert $k ist ${v::class}")
                if (v is String) assertTrue(v.length <= 100, "Wert $k zu lang")
            }
        }
    }

    @Test
    fun `run_end traegt Ursache, Abstand und Twists`() {
        val e = alle.first()
        assertEquals("run_end", e.name)
        assertEquals("early", e.params["cause"])
        assertEquals(34L, e.params["miss_ms"])
        assertEquals("fake+pulse", e.params["twists"])
        assertEquals(1L, e.params["daily"])
    }

    @Test
    fun `ohne Fehltap kein Abstand`() {
        val e = Telemetry.runEnd(
            score = 5, hits = 5, cause = DeathCause.MISSED, missSeconds = 0f,
            daily = false, runNumber = 1, bestBefore = 0, newRecord = true,
            maxPerfectStreak = 0, activeTwists = emptySet(), skin = "KLASSIK"
        )
        assertFalse("miss_ms" in e.params)
        assertEquals("none", e.params["twists"])
    }

    @Test
    fun `neue Wachstums-Events tragen erwartete Parameter`() {
        assertEquals(3L, Telemetry.adInterstitialShown(3).params["deaths"])
        assertEquals("sound", Telemetry.adRewardedCompleted("sound").params["kind"])
        assertEquals("game_over_nudge", Telemetry.iapOfferShown("game_over_nudge").params["placement"])
        assertEquals("remove_ads", Telemetry.iapPurchased("remove_ads").params["product_id"])
        assertEquals("daily_streak", Telemetry.reviewRequested("daily_streak").params["trigger"])
        val summary = Telemetry.earlyFunnelSummary(4, 11, "late")
        assertEquals(4L, summary.params["runs"])
        assertEquals(11L, summary.params["best_score"])
        assertEquals("late", summary.params["top_cause"])
    }

    @Test
    fun `Early-Funnel puffert Laeufe 1 bis 5 lokal und liefert genau einmal`() {
        val store = GameStore(FakeKeyValueStore())
        assertNull(store.consumeEarlyFunnelSummary())
        assertFalse(store.earlyFunnelSent)

        val scores = listOf(2, 9, 4, 15, 6, 99)
        val causes = listOf(
            DeathCause.EARLY,
            DeathCause.LATE,
            DeathCause.EARLY,
            DeathCause.TRAP,
            DeathCause.EARLY,
            DeathCause.MISSED
        )
        scores.zip(causes).forEachIndexed { i, (score, cause) ->
            store.submitRun(score, 20_000L + i, 6, 2026)
            store.recordEarlyRun(score, cause)
        }

        // Lauf 6 (score 99, MISSED) wurde nicht mehr gepuffert.
        val summary = store.consumeEarlyFunnelSummary()
        assertEquals(EarlyFunnelSummary(runs = 5, bestEarlyScore = 15, topCause = "early"), summary)
        assertTrue(store.earlyFunnelSent)

        // Zweiter Abruf liefert null; weitere Aufzeichnungen passieren nicht mehr.
        assertNull(store.consumeEarlyFunnelSummary())
        store.recordEarlyRun(200, DeathCause.LATE)
        assertNull(store.consumeEarlyFunnelSummary())
    }

    @Test
    fun `run_end filtert nicht-finite und klemmt negative missSeconds`() {
        listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY).forEach { bad ->
            val e = Telemetry.runEnd(
                score = 3, hits = 3, cause = DeathCause.EARLY, missSeconds = bad,
                daily = false, runNumber = 2, bestBefore = 5, newRecord = false,
                maxPerfectStreak = 0, activeTwists = emptySet(), skin = "KLASSIK"
            )
            assertFalse("miss_ms" in e.params, "Expected miss_ms omitted for $bad")
        }
        val neg = Telemetry.runEnd(
            score = 3, hits = 3, cause = DeathCause.LATE, missSeconds = -0.02f,
            daily = false, runNumber = 2, bestBefore = 5, newRecord = false,
            maxPerfectStreak = 0, activeTwists = emptySet(), skin = "KLASSIK"
        )
        assertEquals(0L, neg.params["miss_ms"])
    }
}
