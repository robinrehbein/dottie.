package de.robinrehbein.punkt.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PublicLeaderboardProtocolTest {

    @Test
    fun `sanitize und validiere Spitznamen`() {
        assertEquals("ROBIN_42", PublicLeaderboardProtocol.sanitizeNickname("  robin_42!  "))
        assertEquals("ABCDEFGHIJKL", PublicLeaderboardProtocol.sanitizeNickname("abcdefghijklmnop"))
        assertTrue(PublicLeaderboardProtocol.isValidNickname("ROBIN"))
        assertTrue(PublicLeaderboardProtocol.isValidNickname("A_1"))
        assertFalse(PublicLeaderboardProtocol.isValidNickname("AB"))
        assertFalse(PublicLeaderboardProtocol.isValidNickname("abc"))
        assertFalse(PublicLeaderboardProtocol.isValidNickname("A B"))
        assertFalse(PublicLeaderboardProtocol.isValidNickname("ABCDEFGHIJKLM"))
    }

    @Test
    fun `Auth signUp und refresh Parsing`() {
        val signUpJson = """{"idToken":"tok1","refreshToken":"ref1","localId":"uid123","expiresIn":"3600"}"""
        val tokens = PublicLeaderboardProtocol.parseSignUpResponse(signUpJson, nowMs = 1_000L)
        assertNotNull(tokens)
        assertEquals("uid123", tokens!!.uid)
        assertEquals("tok1", tokens.idToken)
        assertEquals("ref1", tokens.refreshToken)
        assertEquals(1_000L + 3540L * 1000L, tokens.expiresAtMs)

        val refreshJson = """{"id_token":"tok2","refresh_token":"ref2","user_id":"uid123","expires_in":"3600"}"""
        val refreshed = PublicLeaderboardProtocol.parseRefreshResponse(refreshJson, nowMs = 2_000L)
        assertNotNull(refreshed)
        assertEquals("tok2", refreshed!!.idToken)
        assertEquals("ref2", refreshed.refreshToken)
        assertNull(PublicLeaderboardProtocol.parseSignUpResponse("{broken", 0L))
    }

    @Test
    fun `Firestore runQuery Parsing sortiert und ueberspringt fehlerhafte Zeilen`() {
        val json = """[
          {"document":{"name":"projects/p/databases/(default)/documents/leaderboard_alltime/u1","fields":{"name":{"stringValue":"ALICE"},"score":{"integerValue":"42"},"skin":{"stringValue":"GOLD"},"epithet":{"stringValue":"LEGENDE"},"platform":{"stringValue":"ios"},"updatedAt":{"integerValue":"200"}}}},
          {"document":{"name":"projects/p/databases/(default)/documents/leaderboard_alltime/u2","fields":{"name":{"stringValue":"BOB"},"score":{"integerValue":"120"},"skin":{"stringValue":"UNBEKANNT"},"epithet":{"stringValue":""},"platform":{"stringValue":"android"},"updatedAt":{"integerValue":"100"}}}},
          {"document":{"name":"projects/p/databases/(default)/documents/leaderboard_alltime/u3","fields":{"name":{"stringValue":"X"},"score":{"integerValue":"99"}}}},
          {"readTime":"2026-01-01T00:00:00Z"}
        ]"""
        val list = PublicLeaderboardProtocol.parseQueryResponse(json)
        assertEquals(2, list.size)
        assertEquals("BOB", list[0].name)
        assertEquals(120, list[0].score)
        assertEquals(SkinId.KLASSIK, list[0].skin)
        assertNull(list[0].epithet)
        assertEquals("android", list[0].platform)

        assertEquals("ALICE", list[1].name)
        assertEquals(42, list[1].score)
        assertEquals(SkinId.GOLD, list[1].skin)
        assertEquals(Epithet.LEGENDE, list[1].epithet)
        assertEquals("ios", list[1].platform)
    }

    @Test
    fun `collectionId und submitBody enthalten korrekte Felder`() {
        assertEquals("leaderboard_alltime", PublicLeaderboardProtocol.collectionId(LeaderboardBoard.ALL_TIME, 20000L))
        assertEquals("leaderboard_daily_20000", PublicLeaderboardProtocol.collectionId(LeaderboardBoard.DAILY, 20000L))
        val body = PublicLeaderboardProtocol.submitBody("robin", 88, SkinId.KOSMOS, Epithet.MYTHOS, "wear", 12345L)
        assertTrue(body.contains(""""stringValue":"ROBIN""""))
        assertTrue(body.contains(""""integerValue":"88""""))
        assertTrue(body.contains(""""stringValue":"KOSMOS""""))
        assertTrue(body.contains(""""stringValue":"MYTHOS""""))
        assertTrue(body.contains(""""stringValue":"wear""""))
    }

    @Test
    fun `generateFunNickname liefert gueltige abwechslungsreiche Namen`() {
        listOf("de", "en", "es").forEach { lang ->
            val generated = (0L until 100L).map { seed ->
                val name = PublicLeaderboardProtocol.generateFunNickname(seed * 37L + 11L, lang)
                assertTrue("$lang seed=$seed -> '$name' ungueltig", PublicLeaderboardProtocol.isValidNickname(name))
                name
            }.toSet()
            assertTrue("Erwarte Abwechslung fuer $lang, bekam ${generated.size}", generated.size >= 40)
        }
    }

    @Test
    fun `nur eine abgelehnte Erneuerung darf ein neues Konto anlegen`() {
        assertTrue(PublicLeaderboardProtocol.isRefreshRejected(400))
        listOf(0, 200, 403, 408, 429, 500, 503).forEach {
            assertFalse("$it", PublicLeaderboardProtocol.isRefreshRejected(it))
        }
    }

    @Test
    fun `beleidigende Namen gelten nicht, auch getarnt`() {
        for (name in listOf("HITLER", "XNAZIX", "F-U_C-K", "H1TL3R", "N4Z1")) {
            assertFalse(name, PublicLeaderboardProtocol.isValidNickname(name))
        }
        for (name in listOf("PIXELFOX10", "HEILIG", "CRISIS", "GRAPE", "ASSASSIN")) {
            assertTrue(name, PublicLeaderboardProtocol.isValidNickname(name))
        }
    }

    @Test
    fun `gewuerfelte Namen sind immer gueltig`() {
        for (seed in 0L until 20_000L) for (language in listOf("de", "en")) {
            val name = PublicLeaderboardProtocol.generateFunNickname(seed * 7919L, language)
            assertTrue(name, PublicLeaderboardProtocol.isValidNickname(name))
        }
    }
}
