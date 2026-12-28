package de.robinrehbein.punkt.ui.data

import de.robinrehbein.punkt.game.AuthTokens
import de.robinrehbein.punkt.game.CardStyle
import de.robinrehbein.punkt.game.LeaderboardBoard
import de.robinrehbein.punkt.game.LeaderboardEntry
import de.robinrehbein.punkt.game.PublicLeaderboardProtocol
import de.robinrehbein.punkt.game.SkinStats
import de.robinrehbein.punkt.ui.platform.HttpResponse
import de.robinrehbein.punkt.ui.platform.httpRequest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface LeaderboardFetchResult {
    data class Success(val entries: List<LeaderboardEntry>) : LeaderboardFetchResult
    data class Error(val code: Int, val message: String) : LeaderboardFetchResult
}

/**
 * Plattformübergreifender Client für die öffentliche Firebase-Rangliste
 * (Firestore REST v1 + Firebase Anonymous Auth REST). Keine extra SDKs.
 *
 * Gesendet wird nur mit [GameStore.leaderboardConsent] == true. Die Uhr
 * sendet nie selbst: Ihre Werte kommen über den Abgleich hier an und gehen
 * mit [catchUp] hinaus — ein Mensch, ein Konto, ein Eintrag.
 */
class PublicLeaderboardClient(
    private val store: GameStore,
    val platform: String,
    val projectId: String = DEFAULT_FIREBASE_PROJECT_ID,
    val apiKey: String = DEFAULT_FIREBASE_API_KEY,
    private val http: suspend (method: String, url: String, headers: Map<String, String>, body: String?) -> HttpResponse =
        { method, url, headers, body -> httpRequest(method, url, headers, body) }
) {
    /** Senden und Löschen nie gleichzeitig: Sonst überlebte ein Eintrag den Austritt. */
    private val lock = Mutex()

    val deletePending: Boolean get() = store.leaderboardDeletePending

    val myUid: String get() = store.leaderboardUid

    suspend fun fetchTop(board: LeaderboardBoard, epochDay: Long): LeaderboardFetchResult {
        return try {
            val res = http(
                "POST",
                PublicLeaderboardProtocol.runQueryUrl(projectId),
                mapOf("Content-Type" to "application/json"),
                PublicLeaderboardProtocol.runQueryBody(board, epochDay)
            )
            if (res.statusCode in 200..299) {
                LeaderboardFetchResult.Success(PublicLeaderboardProtocol.parseQueryResponse(res.body))
            } else {
                LeaderboardFetchResult.Error(res.statusCode, "HTTP ${res.statusCode}")
            }
        } catch (t: Throwable) {
            LeaderboardFetchResult.Error(0, t.message ?: "offline")
        }
    }

    fun ensureNickname(language: String = "en"): String {
        val existing = PublicLeaderboardProtocol.sanitizeNickname(store.leaderboardName)
        if (PublicLeaderboardProtocol.isValidNickname(existing)) return existing
        val generated = PublicLeaderboardProtocol.generateFunNickname(
            seed = epochMillis() xor (store.runCount.toLong() shl 16) xor store.bestScore.toLong(),
            language = language
        )
        store.leaderboardName = generated
        return generated
    }

    /**
     * Bringt die Rangliste auf den Stand des Geräts: holt eine offene
     * Löschung nach oder sendet, was sie noch nicht kennt. Billig, wenn es
     * nichts zu tun gibt; gerufen bei Start, nach Läufen und Abgleichen.
     */
    suspend fun catchUp(epochDay: Long, stats: SkinStats) {
        lock.withLock {
            if (store.leaderboardDeletePending) {
                deleteEntries(epochDay)
            } else {
                val best = store.bestScore
                if (best > store.leaderboardSentBest) submit(LeaderboardBoard.ALL_TIME, epochDay, best, stats)
                val daily = store.dailyBestFor(epochDay)
                if (daily > store.leaderboardSentDaily(epochDay)) submit(LeaderboardBoard.DAILY, epochDay, daily, stats)
            }
        }
    }

    /** Wie [catchUp], aber auch ohne neuen Rekord: Der Name hat gewechselt. */
    suspend fun syncProfile(epochDay: Long, stats: SkinStats) {
        // Erst vergessen, dann senden: Bricht es ab, holt catchUp es nach.
        store.leaderboardSentBest = 0
        store.setLeaderboardSentDaily(epochDay, 0)
        catchUp(epochDay, stats)
    }

    /** Austragen: ab sofort nichts mehr senden, Einträge und Konto löschen. */
    suspend fun leave(epochDay: Long): Boolean {
        store.leaderboardConsent = false
        return lock.withLock { !store.leaderboardDeletePending || deleteEntries(epochDay) }
    }

    private suspend fun submit(board: LeaderboardBoard, epochDay: Long, score: Int, stats: SkinStats): Boolean {
        if (store.leaderboardConsent != true || score <= 0) return false
        val nick = ensureNickname()
        val tokens = ensureAuth() ?: return false
        if (board == LeaderboardBoard.DAILY) {
            // Vor dem Senden: Auch wenn die Antwort ausbleibt, kann er dort stehen.
            val days = store.leaderboardDays ?: PublicLeaderboardProtocol.legacyDays(epochDay)
            if (epochDay !in days || store.leaderboardDays == null) store.leaderboardDays = (days + epochDay).distinct()
        }
        val status = send(
            method = "PATCH",
            url = PublicLeaderboardProtocol.documentUrl(projectId, board, epochDay, tokens.uid),
            idToken = tokens.idToken,
            body = PublicLeaderboardProtocol.submitBody(
                name = nick,
                score = score,
                skin = store.selectedSkin,
                epithet = CardStyle.epithet(store.selectedEpithet, stats),
                platform = platform,
                updatedAt = epochMillis()
            )
        )
        if (status !in 200..299) return false
        when (board) {
            LeaderboardBoard.ALL_TIME -> store.leaderboardSentBest = score
            LeaderboardBoard.DAILY -> store.setLeaderboardSentDaily(epochDay, score)
        }
        return true
    }

    private suspend fun deleteEntries(epochDay: Long): Boolean {
        if (store.leaderboardUid.isBlank()) {
            store.forgetLeaderboardAccount()
            return true
        }
        val tokens = ensureAuth(mayCreate = false) ?: return false
        val days = store.leaderboardDays ?: PublicLeaderboardProtocol.legacyDays(epochDay)
        for (url in PublicLeaderboardProtocol.entryUrls(projectId, tokens.uid, days)) {
            val status = send("DELETE", url, tokens.idToken)
            if (status !in 200..299 && status != 404) return false
        }
        // Das leere Konto hinterher; bleibt es stehen, enthält es nichts mehr.
        try {
            http(
                "POST",
                PublicLeaderboardProtocol.deleteAccountUrl(apiKey),
                mapOf("Content-Type" to "application/json"),
                PublicLeaderboardProtocol.deleteAccountBody(tokens.idToken)
            )
        } catch (_: Throwable) {
        }
        store.forgetLeaderboardAccount()
        return true
    }

    /** Der Status der Antwort; 0 = gar keine. */
    private suspend fun send(method: String, url: String, idToken: String, body: String? = null): Int = try {
        val headers = mapOf("Authorization" to "Bearer $idToken")
        http(method, url, if (body == null) headers else headers + ("Content-Type" to "application/json"), body).statusCode
    } catch (_: Throwable) {
        0
    }

    private suspend fun ensureAuth(mayCreate: Boolean = true): AuthTokens? {
        val now = epochMillis()
        val cachedUid = store.leaderboardUid
        val cachedId = store.leaderboardIdToken
        val cachedRefresh = store.leaderboardRefreshToken
        val cachedExp = store.leaderboardTokenExpiryMs
        if (cachedUid.isNotBlank() && cachedId.isNotBlank() && cachedRefresh.isNotBlank() && now < cachedExp) {
            return AuthTokens(cachedUid, cachedId, cachedRefresh, cachedExp)
        }
        if (cachedRefresh.isNotBlank()) {
            val res = refresh(cachedRefresh) ?: return null
            if (res.statusCode in 200..299) {
                return PublicLeaderboardProtocol.parseRefreshResponse(res.body, now)?.also(::saveTokens)
            }
            if (!PublicLeaderboardProtocol.isRefreshRejected(res.statusCode)) return null
        }
        if (!mayCreate) return null
        val created = signUp(now) ?: return null
        saveTokens(created)
        return created
    }

    private suspend fun signUp(now: Long): AuthTokens? = try {
        val res = http(
            "POST",
            PublicLeaderboardProtocol.signUpUrl(apiKey),
            mapOf("Content-Type" to "application/json"),
            PublicLeaderboardProtocol.signUpBody()
        )
        if (res.statusCode in 200..299) PublicLeaderboardProtocol.parseSignUpResponse(res.body, now) else null
    } catch (_: Throwable) {
        null
    }

    /** Die rohe Antwort; null = gar keine (offline, Zeitüberschreitung). */
    private suspend fun refresh(refreshToken: String): HttpResponse? = try {
        http(
            "POST",
            PublicLeaderboardProtocol.refreshUrl(apiKey),
            mapOf("Content-Type" to "application/x-www-form-urlencoded"),
            PublicLeaderboardProtocol.refreshBody(refreshToken)
        )
    } catch (_: Throwable) {
        null
    }

    private fun saveTokens(t: AuthTokens) {
        store.leaderboardUid = t.uid
        store.leaderboardIdToken = t.idToken
        store.leaderboardRefreshToken = t.refreshToken
        store.leaderboardTokenExpiryMs = t.expiresAtMs
    }

    companion object {
        const val DEFAULT_FIREBASE_PROJECT_ID = "dottie-30c78"
        const val DEFAULT_FIREBASE_API_KEY = "AIzaSyBBpHLfyqjZB5Q89II6A8hzZtYnCPUPu20"
    }
}
