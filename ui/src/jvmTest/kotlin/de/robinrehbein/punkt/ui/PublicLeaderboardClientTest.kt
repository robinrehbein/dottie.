package de.robinrehbein.punkt.ui

import de.robinrehbein.punkt.game.PublicLeaderboardProtocol
import de.robinrehbein.punkt.ui.data.FakeKeyValueStore
import de.robinrehbein.punkt.ui.data.GameStore
import de.robinrehbein.punkt.ui.data.PublicLeaderboardClient
import de.robinrehbein.punkt.ui.platform.HttpResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** Was die Rangliste sendet und wann — gegen einen nachgestellten Server. */
class PublicLeaderboardClientTest {

    private val today = PublicLeaderboardProtocol.FIRST_DAILY_DAY + 3
    private val calls = mutableListOf<Pair<String, String>>()
    private var deleteStatus = 200
    private var patchStatus = 200

    private fun store(best: Int = 40): GameStore {
        val prefs = FakeKeyValueStore()
        prefs.edit { putInt("best_score_timing", best) }
        return GameStore(prefs)
    }

    private fun client(store: GameStore) = PublicLeaderboardClient(store, "android", http = { method, url, _, _ ->
        calls += method to url
        when {
            "accounts:signUp" in url ->
                HttpResponse(200, """{"localId":"u1","idToken":"t","refreshToken":"r","expiresIn":"3600"}""")
            "/token?" in url ->
                HttpResponse(200, """{"user_id":"old","id_token":"t","refresh_token":"r","expires_in":"3600"}""")
            method == "PATCH" -> HttpResponse(patchStatus, "{}")
            method == "DELETE" -> HttpResponse(deleteStatus, "{}")
            else -> HttpResponse(200, "{}")
        }
    })

    private fun count(method: String) = calls.count { it.first == method }

    @Test
    fun `ohne Zustimmung geht nichts hinaus`() = runBlocking {
        val store = store()
        client(store).catchUp(today, store.stats())
        store.leaderboardConsent = false
        client(store).syncProfile(today, store.stats())
        assertTrue(calls.isEmpty(), "Gesendet: $calls")
    }

    @Test
    fun `mit Zustimmung geht jeder Rekord genau einmal hinaus`() = runBlocking {
        val store = store()
        store.leaderboardConsent = true
        repeat(3) { client(store).catchUp(today, store.stats()) }
        assertEquals(1, count("PATCH"))
    }

    @Test
    fun `ein gescheiterter Versand wird nachgeholt`() = runBlocking {
        val store = store()
        store.leaderboardConsent = true
        patchStatus = 503
        client(store).catchUp(today, store.stats())
        patchStatus = 200
        client(store).catchUp(today, store.stats())
        assertEquals(2, count("PATCH"))
    }

    @Test
    fun `Austragen loescht Eintraege und Konto`() = runBlocking {
        val store = store()
        store.leaderboardConsent = true
        val client = client(store)
        client.catchUp(today, store.stats())
        assertTrue(client.leave(today))
        assertTrue(calls.any { it.first == "DELETE" && "leaderboard_alltime/u1" in it.second })
        assertTrue(calls.any { "accounts:delete" in it.second })
        assertEquals("", store.leaderboardUid)
        assertFalse(client.deletePending)
        calls.clear()
        client.catchUp(today, store.stats())
        assertTrue(calls.isEmpty())
    }

    @Test
    fun `scheitert das Loeschen, bleibt es offen und wird nachgeholt`() = runBlocking {
        val store = store()
        store.leaderboardConsent = true
        val client = client(store)
        client.catchUp(today, store.stats())
        deleteStatus = 403
        assertFalse(client.leave(today))
        assertTrue(client.deletePending)
        assertEquals("u1", store.leaderboardUid)
        deleteStatus = 200
        client.catchUp(today, store.stats())
        assertFalse(client.deletePending)
    }

    @Test
    fun `ungefragt angelegte Eintraege verschwinden an jedem moeglichen Tag`() = runBlocking {
        val store = store()
        store.leaderboardUid = "old"
        store.leaderboardRefreshToken = "r"
        client(store).catchUp(today, store.stats())
        val days = PublicLeaderboardProtocol.legacyDays(today)
        assertEquals(1 + days.size, count("DELETE"))
        assertEquals(0, count("PATCH"))
        assertEquals("", store.leaderboardUid)
        // Danach ist wieder alles offen: Mitmachen legt einen neuen Eintrag an.
        store.leaderboardConsent = true
        client(store).catchUp(today, store.stats())
        assertEquals(1, count("PATCH"))
    }
}
