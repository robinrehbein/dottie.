package de.robinrehbein.punkt.game

/**
 * Reines Kotlin-Protokoll für die plattformübergreifende Rangliste
 * (Firebase Anonymous Auth REST + Firestore REST API v1).
 *
 * Keine externen JSON-Abhängigkeiten — vollständig per Unit-Test prüfbar.
 */
enum class LeaderboardBoard { ALL_TIME, DAILY }

data class LeaderboardEntry(
    val uid: String,
    val name: String,
    val score: Int,
    val skin: SkinId,
    val epithet: Epithet?,
    val platform: String,
    val updatedAt: Long
)

data class AuthTokens(
    val uid: String,
    val idToken: String,
    val refreshToken: String,
    val expiresAtMs: Long
)

object PublicLeaderboardProtocol {

    const val MAX_RESULTS = 50
    const val MIN_NAME_LENGTH = 3
    const val MAX_NAME_LENGTH = 12
    const val MAX_SCORE = 9999

    val VALID_PLATFORMS: Set<String> = setOf("android", "ios", "wear")

    /**
     * Normalisiert einen Spitznamen auf Großbuchstaben `[A-Z0-9_-]`,
     * getrimmt und auf maximal [MAX_NAME_LENGTH] Zeichen gekürzt.
     */
    fun sanitizeNickname(raw: String): String = buildString(MAX_NAME_LENGTH) {
        for (ch in raw.trim().uppercase()) {
            if (length >= MAX_NAME_LENGTH) break
            if (isAllowedNameChar(ch)) append(ch)
        }
    }

    fun isValidNickname(name: String): Boolean =
        name.length in MIN_NAME_LENGTH..MAX_NAME_LENGTH && name.all(::isAllowedNameChar) && !isOffensive(name)

    /**
     * Grobe Beleidigungen, auch mit Ziffern oder Strichen getarnt. Solche
     * Namen lassen sich nicht wählen, und fremde Einträge damit zeigt die
     * Liste nicht an. Nur Wörter, die kaum in harmlosen Namen stecken.
     */
    private fun isOffensive(name: String): Boolean {
        val plain = buildString(name.length) {
            for (ch in name) {
                when (ch) {
                    '_', '-' -> Unit
                    '0' -> append('O')
                    '1' -> append('I')
                    '3' -> append('E')
                    '4' -> append('A')
                    '5' -> append('S')
                    '7' -> append('T')
                    else -> append(ch)
                }
            }
        }
        return BLOCKED_WORDS.any { it in plain }
    }

    private val BLOCKED_WORDS = arrayOf(
        "HITLER", "NAZI", "SIEGHEIL", "KKK", "NIGGER", "NIGGA", "NEGER", "FAGGOT",
        "FUCK", "CUNT", "BITCH", "WHORE", "SLUT", "PORN", "PENIS", "VAGINA",
        "FICK", "FOTZE", "HURE", "WICHS", "SCHLAMPE", "ARSCHLOCH", "MISSGEBURT",
        "PUTAIN", "SALOPE", "MERDA", "CARALHO", "MIERDA"
    )

    private val FUN_PREFIXES_DE = arrayOf(
        "PIXEL", "TURBO", "BLITZ", "FLINK", "KOSMO", "GOLD",
        "NEBEL", "SUPER", "STERN", "MINI", "HYPER", "FEUER"
    )
    private val FUN_NOUNS_DE = arrayOf(
        "MOPS", "IGEL", "EULE", "FUCHS", "HASE", "OTTER",
        "PINGU", "KATER", "SPATZ", "DACHS", "BIBER", "KAI"
    )
    private val FUN_PREFIXES_EN = arrayOf(
        "PIXEL", "TURBO", "BLITZ", "NOVA", "COSMO", "SPARK",
        "ASTRO", "HYPER", "LUCKY", "ZIPPY", "CYBER", "COMET"
    )
    private val FUN_NOUNS_EN = arrayOf(
        "FOX", "OWL", "PUG", "CAT", "BEE", "DUCK",
        "FROG", "DOT", "BIRD", "LYNX", "BEAR", "WOLF"
    )

    /**
     * Erzeugt deterministisch einen kurzen, witzigen Arcade-Spitznamen
     * (3..12 Zeichen, garantiert [isValidNickname] == true).
     */
    fun generateFunNickname(seed: Long, language: String = "en"): String {
        val h = ((seed xor (seed ushr 32)) * 0x9E3779B1L) and 0x7FFF_FFFFL
        val prefixes = if (language.startsWith("de", ignoreCase = true)) FUN_PREFIXES_DE else FUN_PREFIXES_EN
        val nouns = if (language.startsWith("de", ignoreCase = true)) FUN_NOUNS_DE else FUN_NOUNS_EN
        val prefix = prefixes[(h % prefixes.size).toInt()]
        val noun = nouns[((h / 13L) % nouns.size).toInt()]
        val num = ((h / 197L) % 90L + 10L).toInt()
        val combined = "$prefix$noun$num"
        return sanitizeNickname(
            if (combined.length <= MAX_NAME_LENGTH) combined
            else "$prefix$noun".take(MAX_NAME_LENGTH)
        )
    }

    private fun isAllowedNameChar(ch: Char): Boolean =
        ch in 'A'..'Z' || ch in '0'..'9' || ch == '_' || ch == '-'

    fun collectionId(board: LeaderboardBoard, epochDay: Long): String = when (board) {
        LeaderboardBoard.ALL_TIME -> "leaderboard_alltime"
        LeaderboardBoard.DAILY -> "leaderboard_daily_$epochDay"
    }

    fun signUpUrl(apiKey: String): String =
        "https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=${urlEncode(apiKey)}"

    fun signUpBody(): String = """{"returnSecureToken":true}"""

    fun refreshUrl(apiKey: String): String =
        "https://securetoken.googleapis.com/v1/token?key=${urlEncode(apiKey)}"

    fun refreshBody(refreshToken: String): String =
        "grant_type=refresh_token&refresh_token=${urlEncode(refreshToken)}"

    /**
     * Ob [statusCode] auf eine Token-Erneuerung heißt, dass die Anmeldung
     * selbst verloren ist (Google meldet das mit 400). Nur dann darf ein
     * neues anonymes Konto her: Jedes weitere hinterließe in der Rangliste
     * einen zweiten Eintrag, der niemandem mehr gehört. Funkloch,
     * Zeitüberschreitung, 429 und 5xx gehen vorbei.
     */
    fun isRefreshRejected(statusCode: Int): Boolean = statusCode == 400

    fun runQueryUrl(projectId: String): String =
        "https://firestore.googleapis.com/v1/projects/${urlEncode(projectId)}/databases/(default)/documents:runQuery"

    fun runQueryBody(board: LeaderboardBoard, epochDay: Long, limit: Int = MAX_RESULTS): String {
        val col = escapeJsonString(collectionId(board, epochDay))
        val clampedLimit = limit.coerceIn(1, MAX_RESULTS)
        return """{"structuredQuery":{"from":[{"collectionId":"$col"}],"orderBy":[{"field":{"fieldPath":"score"},"direction":"DESCENDING"}],"limit":$clampedLimit}}"""
    }

    fun documentUrl(projectId: String, board: LeaderboardBoard, epochDay: Long, uid: String): String {
        val col = urlEncode(collectionId(board, epochDay))
        val safeUid = urlEncode(uid)
        return "https://firestore.googleapis.com/v1/projects/${urlEncode(projectId)}/databases/(default)/documents/$col/$safeUid"
    }

    /** Einen Tag vor dem Start der Rangliste: Älter ist kein Eintrag. */
    const val FIRST_DAILY_DAY = 20814L

    /** Tage, an denen ein Konto ohne Buchführung (bis v2.47) stehen kann. */
    fun legacyDays(epochDay: Long): List<Long> = (FIRST_DAILY_DAY..epochDay + 1).toList()

    /** Alle Stellen, an denen [uid] stehen kann: Gesamtliste und [days]. */
    fun entryUrls(projectId: String, uid: String, days: Collection<Long>): List<String> =
        listOf(documentUrl(projectId, LeaderboardBoard.ALL_TIME, 0L, uid)) +
            days.map { documentUrl(projectId, LeaderboardBoard.DAILY, it, uid) }

    /** Löscht das anonyme Konto selbst, nach den Einträgen. */
    fun deleteAccountUrl(apiKey: String): String =
        "https://identitytoolkit.googleapis.com/v1/accounts:delete?key=${urlEncode(apiKey)}"

    fun deleteAccountBody(idToken: String): String = """{"idToken":"${escapeJsonString(idToken)}"}"""

    fun submitBody(
        name: String,
        score: Int,
        skin: SkinId,
        epithet: Epithet?,
        platform: String,
        updatedAt: Long
    ): String {
        val safeName = escapeJsonString(sanitizeNickname(name))
        val safeScore = score.coerceIn(1, MAX_SCORE)
        val safeSkin = escapeJsonString(skin.name)
        val safeEpithet = escapeJsonString(epithet?.name.orEmpty())
        val safePlatform = if (platform in VALID_PLATFORMS) platform else "android"
        return """{"fields":{"name":{"stringValue":"$safeName"},"score":{"integerValue":"$safeScore"},"skin":{"stringValue":"$safeSkin"},"epithet":{"stringValue":"$safeEpithet"},"platform":{"stringValue":"$safePlatform"},"updatedAt":{"integerValue":"$updatedAt"}}}"""
    }

    fun parseSignUpResponse(json: String, nowMs: Long): AuthTokens? {
        val root = JsonScanner.parseObject(json) ?: return null
        val uid = root.string("localId") ?: return null
        val idToken = root.string("idToken") ?: return null
        val refreshToken = root.string("refreshToken") ?: return null
        val expiresInSec = root.string("expiresIn")?.toLongOrNull() ?: 3600L
        if (uid.isBlank() || idToken.isBlank() || refreshToken.isBlank()) return null
        return AuthTokens(uid, idToken, refreshToken, nowMs + (expiresInSec - 60L).coerceAtLeast(60L) * 1000L)
    }

    fun parseRefreshResponse(json: String, nowMs: Long): AuthTokens? {
        val root = JsonScanner.parseObject(json) ?: return null
        val uid = root.string("user_id") ?: return null
        val idToken = root.string("id_token") ?: return null
        val refreshToken = root.string("refresh_token") ?: return null
        val expiresInSec = root.string("expires_in")?.toLongOrNull() ?: 3600L
        if (uid.isBlank() || idToken.isBlank() || refreshToken.isBlank()) return null
        return AuthTokens(uid, idToken, refreshToken, nowMs + (expiresInSec - 60L).coerceAtLeast(60L) * 1000L)
    }

    fun parseQueryResponse(json: String): List<LeaderboardEntry> {
        val items = JsonScanner.parseArray(json) ?: return emptyList()
        val entries = ArrayList<LeaderboardEntry>(items.size)
        for (item in items) {
            val row = item as? Map<*, *> ?: continue
            val doc = row["document"] as? Map<*, *> ?: continue
            val docName = doc["name"] as? String ?: continue
            val uid = docName.substringAfterLast('/')
            if (uid.isBlank()) continue
            val fields = doc["fields"] as? Map<*, *> ?: continue
            val name = firestoreString(fields, "name")?.let(::sanitizeNickname) ?: continue
            if (!isValidNickname(name)) continue
            val score = firestoreInt(fields, "score") ?: continue
            if (score !in 1..MAX_SCORE) continue
            val skin = SkinPaint.fromName(firestoreString(fields, "skin"))
            val epithet = CardStyle.epithetFromName(firestoreString(fields, "epithet")?.takeIf { it.isNotBlank() })
            val platform = firestoreString(fields, "platform")?.takeIf { it in VALID_PLATFORMS } ?: "android"
            val updatedAt = firestoreLong(fields, "updatedAt") ?: 0L
            entries += LeaderboardEntry(uid, name, score, skin, epithet, platform, updatedAt)
        }
        return entries.sortedWith(compareByDescending<LeaderboardEntry> { it.score }.thenBy { it.updatedAt }.thenBy { it.name })
    }

    private fun firestoreString(fields: Map<*, *>, key: String): String? {
        val obj = fields[key] as? Map<*, *> ?: return null
        return obj["stringValue"] as? String
    }

    private fun firestoreLong(fields: Map<*, *>, key: String): Long? {
        val obj = fields[key] as? Map<*, *> ?: return null
        return when (val v = obj["integerValue"]) {
            is String -> v.toLongOrNull()
            is Number -> v.toLong()
            else -> null
        }
    }

    private fun firestoreInt(fields: Map<*, *>, key: String): Int? =
        firestoreLong(fields, key)?.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())?.toInt()

    fun escapeJsonString(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) {
                    val hex = ch.code.toString(16).padStart(4, '0')
                    append("\\u").append(hex)
                } else {
                    append(ch)
                }
            }
        }
    }

    private fun urlEncode(raw: String): String = buildString(raw.length) {
        for (b in raw.encodeToByteArray()) {
            val c = b.toInt() and 0xFF
            if (c in 'A'.code..'Z'.code || c in 'a'.code..'z'.code || c in '0'.code..'9'.code ||
                c == '-'.code || c == '_'.code || c == '.'.code || c == '~'.code
            ) {
                append(c.toChar())
            } else {
                append('%')
                append(HEX[c ushr 4])
                append(HEX[c and 0x0F])
            }
        }
    }

    private const val HEX = "0123456789ABCDEF"
}

private fun Map<String, Any?>.string(key: String): String? = this[key] as? String

/**
 * Kompakter rekursiver JSON-Parser für REST-Antworten ohne externe Bibliothek.
 */
private object JsonScanner {

    @Suppress("UNCHECKED_CAST")
    fun parseObject(src: String): Map<String, Any?>? {
        val p = Parser(src)
        p.skipWs()
        if (p.peek() != '{') return null
        return runCatching { p.readObject() }.getOrNull()
    }

    fun parseArray(src: String): List<Any?>? {
        val p = Parser(src)
        p.skipWs()
        if (p.peek() != '[') return null
        return runCatching { p.readArray() }.getOrNull()
    }

    private class Parser(private val s: String) {
        private var i = 0

        fun peek(): Char? = if (i < s.length) s[i] else null

        fun skipWs() {
            while (i < s.length && (s[i] == ' ' || s[i] == '\t' || s[i] == '\n' || s[i] == '\r')) i++
        }

        private fun expect(ch: Char) {
            if (i >= s.length || s[i] != ch) error("Expected '$ch' at $i")
            i++
        }

        fun readValue(): Any? {
            skipWs()
            return when (peek()) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> { expectLiteral("true"); true }
                'f' -> { expectLiteral("false"); false }
                'n' -> { expectLiteral("null"); null }
                '-', in '0'..'9' -> readNumber()
                else -> error("Unexpected char at $i")
            }
        }

        fun readObject(): Map<String, Any?> {
            expect('{')
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (peek() == '}') {
                i++
                return map
            }
            while (true) {
                skipWs()
                val key = readString()
                skipWs()
                expect(':')
                val value = readValue()
                map[key] = value
                skipWs()
                when (peek()) {
                    ',' -> i++
                    '}' -> { i++; return map }
                    else -> error("Expected ',' or '}' at $i")
                }
            }
        }

        fun readArray(): List<Any?> {
            expect('[')
            val list = ArrayList<Any?>()
            skipWs()
            if (peek() == ']') {
                i++
                return list
            }
            while (true) {
                list += readValue()
                skipWs()
                when (peek()) {
                    ',' -> i++
                    ']' -> { i++; return list }
                    else -> error("Expected ',' or ']' at $i")
                }
            }
        }

        private fun readString(): String {
            expect('"')
            val out = StringBuilder()
            while (i < s.length) {
                val ch = s[i++]
                if (ch == '"') return out.toString()
                if (ch == '\\') {
                    if (i >= s.length) error("Unterminated escape")
                    when (val esc = s[i++]) {
                        '"', '\\', '/' -> out.append(esc)
                        'b' -> out.append('\b')
                        'f' -> out.append('\u000C')
                        'n' -> out.append('\n')
                        'r' -> out.append('\r')
                        't' -> out.append('\t')
                        'u' -> {
                            if (i + 4 > s.length) error("Bad unicode escape")
                            val code = s.substring(i, i + 4).toInt(16)
                            out.append(code.toChar())
                            i += 4
                        }
                        else -> error("Invalid escape \\$esc")
                    }
                } else {
                    out.append(ch)
                }
            }
            error("Unterminated string")
        }

        private fun expectLiteral(lit: String) {
            if (!s.startsWith(lit, i)) error("Expected $lit at $i")
            i += lit.length
        }

        private fun readNumber(): Number {
            val start = i
            if (peek() == '-') i++
            while (i < s.length && s[i] in '0'..'9') i++
            var isFloat = false
            if (peek() == '.') {
                isFloat = true
                i++
                while (i < s.length && s[i] in '0'..'9') i++
            }
            if (peek() == 'e' || peek() == 'E') {
                isFloat = true
                i++
                if (peek() == '+' || peek() == '-') i++
                while (i < s.length && s[i] in '0'..'9') i++
            }
            val token = s.substring(start, i)
            return if (isFloat) token.toDouble() else token.toLong()
        }
    }
}
