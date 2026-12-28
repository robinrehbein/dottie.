package de.robinrehbein.punkt.ui.data

import de.robinrehbein.punkt.game.AuthTokens
import de.robinrehbein.punkt.game.CardStyle
import de.robinrehbein.punkt.game.LeaderboardBoard
import de.robinrehbein.punkt.game.LeaderboardEntry
import de.robinrehbein.punkt.game.PublicLeaderboardProtocol
import de.robinrehbein.punkt.game.SkinStats
import de.robinrehbein.punkt.ui.platform.HttpResponse
import de.robinrehbein.punkt.ui.platform.httpRequest

sealed interface LeaderboardFetchResult {
    data class Success(val entries: List<LeaderboardEntry>) : LeaderboardFetchResult
    data class Error(val code: Int, val message: String) : LeaderboardFetchResult
}

/**
 * Plattformübergreifender Client für die öffentliche Firebase-Rangliste
 * (Firestore REST v1 + Firebase Anonymous Auth REST). Keine extra SDKs.
 */
class PublicLeaderboardClient(
    private val store: GameStore,
    val platform: String,
    val projectId: String = DEFAULT_FIREBASE_PROJECT_ID,
    val apiKey: String = DEFAULT_FIREBASE_API_KEY
) {
    val myUid: String get() = store.leaderboardUid

    suspend fun fetchTop(board: LeaderboardBoard, epochDay: Long): LeaderboardFetchResult {
        return try {
            val res = httpRequest(
                method = "POST",
                url = PublicLeaderboardProtocol.runQueryUrl(projectId),
                headers = mapOf("Content-Type" to "application/json"),
                body = PublicLeaderboardProtocol.runQueryBody(board, epochDay)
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

    suspend fun submitScore(
        board: LeaderboardBoard,
        epochDay: Long,
        score: Int,
        stats: SkinStats
    ): Boolean {
        val nick = ensureNickname()
        if (!PublicLeaderboardProtocol.isValidNickname(nick) || score <= 0) return false
        val tokens = ensureAuth() ?: return false
        val nowMs = epochMillis()
        val body = PublicLeaderboardProtocol.submitBody(
            name = nick,
            score = score,
            skin = store.selectedSkin,
            epithet = CardStyle.epithet(store.selectedEpithet, stats),
            platform = platform,
            updatedAt = nowMs
        )
        return try {
            val res = httpRequest(
                method = "PATCH",
                url = PublicLeaderboardProtocol.documentUrl(projectId, board, epochDay, tokens.uid),
                headers = mapOf(
                    "Content-Type" to "application/json",
                    "Authorization" to "Bearer ${tokens.idToken}"
                ),
                body = body
            )
            res.statusCode in 200..299
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun syncProfile(epochDay: Long, stats: SkinStats) {
        val best = store.bestScore
        if (best > 0) submitScore(LeaderboardBoard.ALL_TIME, epochDay, best, stats)
        val daily = store.dailyBestFor(epochDay)
        if (daily > 0) submitScore(LeaderboardBoard.DAILY, epochDay, daily, stats)
    }

    private suspend fun ensureAuth(): AuthTokens? {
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
        val created = signUp(now) ?: return null
        saveTokens(created)
        return created
    }

    private suspend fun signUp(now: Long): AuthTokens? = try {
        val res = httpRequest(
            method = "POST",
            url = PublicLeaderboardProtocol.signUpUrl(apiKey),
            headers = mapOf("Content-Type" to "application/json"),
            body = PublicLeaderboardProtocol.signUpBody()
        )
        if (res.statusCode in 200..299) PublicLeaderboardProtocol.parseSignUpResponse(res.body, now) else null
    } catch (_: Throwable) {
        null
    }

    /** Die rohe Antwort; null = gar keine (offline, Zeitüberschreitung). */
    private suspend fun refresh(refreshToken: String): HttpResponse? = try {
        httpRequest(
            method = "POST",
            url = PublicLeaderboardProtocol.refreshUrl(apiKey),
            headers = mapOf("Content-Type" to "application/x-www-form-urlencoded"),
            body = PublicLeaderboardProtocol.refreshBody(refreshToken)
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
