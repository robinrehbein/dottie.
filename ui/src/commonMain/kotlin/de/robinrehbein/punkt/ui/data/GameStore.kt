package de.robinrehbein.punkt.ui.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import de.robinrehbein.punkt.game.ClockParking
import de.robinrehbein.punkt.game.ClockState
import de.robinrehbein.punkt.game.DailyChallenge
import de.robinrehbein.punkt.game.DailyLog
import de.robinrehbein.punkt.game.DailyMissions
import de.robinrehbein.punkt.game.DailyStand
import de.robinrehbein.punkt.game.DeathCause
import de.robinrehbein.punkt.game.MissionDay
import de.robinrehbein.punkt.game.RunFacts
import de.robinrehbein.punkt.game.CardFrame
import de.robinrehbein.punkt.game.CardStyle
import de.robinrehbein.punkt.game.Epithet
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import de.robinrehbein.punkt.game.Season
import de.robinrehbein.punkt.game.SeasonProgress
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SkinPaint
import de.robinrehbein.punkt.game.SkinStats
import de.robinrehbein.punkt.game.SoundBank
import de.robinrehbein.punkt.game.SoundSetId
import de.robinrehbein.punkt.game.SyncState
import de.robinrehbein.punkt.game.TrailId
import de.robinrehbein.punkt.game.TrailPaint
import de.robinrehbein.punkt.game.Twist

/**
 * Lokale Zusammenfassung der Laeufe 1-5, bevor Analytics-Opt-In vorliegt.
 * Wird beim Opt-In einmalig als `early_funnel_summary` gesendet und danach geloescht.
 */
data class EarlyFunnelSummary(
    val runs: Int,
    val bestEarlyScore: Int,
    val topCause: String
)

/**
 * Persistiert Highscore, Daily-Challenge-Stand, Bestleistungen und den
 * gewählten Skin — samt der Regeln, die daran hängen: Tages-Serie,
 * Saison-Fenster, Tagespass, Abgleich mit der Uhr.
 *
 * Das ist keine Speicher-Schicht, das sind Spielregeln mit einem
 * Speicher darunter. Sie lagen bis v2.24 zweimal im Repo — 470 Zeilen
 * Kotlin hier und 269 Zeilen Swift in `ios/.../Support/ScoreStore.swift`
 * — und liefen an genau einer Stelle schon auseinander: Android rechnete
 * einen Lauf dem Tag zu, an dem er startete, iOS dem, an dem er endete
 * (siehe parity/README.md). Deshalb stehen sie jetzt hier, über einem
 * [KeyValueStore], den jede Plattform selbst mitbringt.
 *
 * Die Keys tragen noch das "_timing"-Suffix aus der Zeit, als es neben
 * STOPP auch den FLIP-Modus gab (bis v2.5, Tag "v2.5-mit-flip") — so
 * überleben bestehende Highscores das Update.
 */
class GameStore(private val prefs: KeyValueStore) {

    val bestScore: Int
        get() = prefs.int(KEY_BEST, 0)

    val runCount: Int
        get() = prefs.int(KEY_RUNS, 0)

    /** Beste jemals erreichte Perfekt-Serie (für Skin-Freischaltungen). */
    val bestPerfectStreak: Int
        get() = prefs.int(KEY_BEST_PERFECT, 0)

    // ===== Ausdauer-Achsen (Menge statt Können) =====

    /** Summe aller je erspielten Punkte. */
    val totalScore: Int
        get() = prefs.int(KEY_TOTAL_SCORE, 0)

    /** Perfekt-Treffer insgesamt über alle Läufe. */
    val totalPerfects: Int
        get() = prefs.int(KEY_TOTAL_PERFECTS, 0)

    /** BLIND!-Treffer im Nebel insgesamt über alle Läufe. */
    val totalBlindHits: Int
        get() = prefs.int(KEY_TOTAL_BLIND_HITS, 0)

    /** Gespielte Daily-Läufe insgesamt. */
    val dailyRuns: Int
        get() = prefs.int(KEY_DAILY_RUNS, 0)

    /** Kalendertage mit mindestens einem Lauf. */
    val daysPlayed: Int
        get() = prefs.int(KEY_DAYS_PLAYED, 0)

    /**
     * Bitmaske der Kalendermonate mit mindestens einem Lauf (Bit 0 =
     * Januar). Eine Maske statt eines Zählers, weil "in drei Monaten
     * gespielt" verschiedene Monate meint — dreimal im Mai ist einer.
     */
    val monthsPlayedMask: Int
        get() = prefs.int(KEY_MONTHS_PLAYED, 0)

    /**
     * Bitmaske der verdienten Saison-Skins (siehe Season.bit in :core).
     * Sie ist die einzige Wahrheit über Saison-Skins: Der Kalender allein
     * würde den Kürbis im November wieder wegnehmen.
     */
    val seasonEarned: Int
        get() = prefs.int(KEY_SEASON_EARNED, 0)

    /**
     * Zählt jede Änderung an den lokalen Kauf-Spiegeln ([patronOwned],
     * [adsRemoved]). Wie [syncRevision] ein Signal für die Oberfläche,
     * damit ein Kauf oder Widerruf aus Play Billing noch in derselben
     * Sitzung sichtbar wird — auch bei offenem Sammlungs- oder
     * Game-Over-Overlay.
     */
    var entitlementRevision by mutableIntStateOf(0)
        private set

    /**
     * Gönner-Paket gekauft ("patron_pack"). Wie [adsRemoved] nur der
     * lokale Spiegel des Play-Kaufs, damit die drei Gönner-Skins beim
     * Start ohne Netz sofort dastehen.
     */
    var patronOwned: Boolean
        get() = prefs.boolean(KEY_PATRON, false)
        set(value) {
            if (value == patronOwned) return
            prefs.edit { putBoolean(KEY_PATRON, value) }
            entitlementRevision++
        }

    /** Ton an/aus — überlebt App-Neustarts. */
    var soundMuted: Boolean
        get() = prefs.boolean(KEY_MUTED, false)
        set(value) {
            prefs.edit { putBoolean(KEY_MUTED, value) }
        }

    /** Vibriert das Spiel? Standard an; gilt nur auf diesem Gerät. */
    var vibrationOn: Boolean
        get() = prefs.boolean(KEY_VIBRATION, true)
        set(value) {
            prefs.edit { putBoolean(KEY_VIBRATION, value) }
        }

    /** Tägliche Daily-Challenge-Erinnerung (Opt-in, lokal). */
    var reminderEnabled: Boolean
        get() = prefs.boolean(KEY_REMINDER, false)
        set(value) {
            prefs.edit { putBoolean(KEY_REMINDER, value) }
        }

    /**
     * Wurde schon einmal gefragt, ob die Erinnerung an soll (ab v2.36)?
     * Die Frage kommt genau einmal, nach dem ersten Tageslauf — ein Nein
     * ist eine Antwort, kein Aufschub. Rein lokal, nicht im Abgleich.
     */
    var reminderAsked: Boolean
        get() = prefs.boolean(KEY_REMINDER_ASKED, false)
        set(value) {
            prefs.edit { putBoolean(KEY_REMINDER_ASKED, value) }
        }

    /**
     * Einwilligung in die anonyme Nutzungsstatistik (ab v2.36): null = nie
     * gefragt, dann wird auch nichts gesendet. Die Plattform liest den
     * Wert beim Start und schaltet die Erfassung entsprechend (siehe
     * PlatformHooks.setAnalyticsConsent). Rein lokal, nicht im Abgleich:
     * Eine Einwilligung gilt für das Gerät, auf dem sie gegeben wurde.
     */
    var analyticsConsent: Boolean?
        get() = when (prefs.int(KEY_ANALYTICS_CONSENT, CONSENT_UNKNOWN)) {
            CONSENT_YES -> true
            CONSENT_NO -> false
            else -> null
        }
        set(value) {
            prefs.edit {
                putInt(
                    KEY_ANALYTICS_CONSENT,
                    when (value) {
                        true -> CONSENT_YES
                        false -> CONSENT_NO
                        null -> CONSENT_UNKNOWN
                    }
                )
            }
        }

    /**
     * Werbefrei gekauft ("remove_ads"). Play Billing ist die Wahrheit —
     * dieser Wert ist nur der lokale Spiegel, damit die UI beim Start
     * ohne Netz sofort weiß, dass keine Werbung erscheinen darf.
     */
    var adsRemoved: Boolean
        get() = prefs.boolean(KEY_ADS_REMOVED, false)
        set(value) {
            if (value == adsRemoved) return
            prefs.edit { putBoolean(KEY_ADS_REMOVED, value) }
            entitlementRevision++
        }

    /**
     * Gewählter Punkt-Skin, KLASSIK als Fallback. Beim Setzen wird der
     * Zeitpunkt mitgeschrieben: Für den Abgleich mit der Uhr ist die
     * Skin-Wahl der einzige Wert, bei dem nicht "größer", sondern
     * "neuer" gewinnt (siehe SyncState).
     */
    var selectedSkin: SkinId
        get() = SkinPaint.fromName(prefs.string(KEY_SKIN))
        set(value) {
            prefs.edit {
                putString(KEY_SKIN, value.name)
                putLong(KEY_SKIN_CHANGED, monotonicSelectionTimestamp(epochMillis(), prefs.long(KEY_SKIN_CHANGED, 0L)))
            }
        }

    /**
     * Gewählte Kulisse, WIESE als Fallback. Wie beim Skin wird der
     * Zeitpunkt mitgeschrieben: Auch die Kulisse ist eine Entscheidung,
     * beim Abgleich mit der Uhr gewinnt deshalb die neuere (siehe
     * SyncState). Einen Tagespass gibt es hier bewusst nicht — die
     * Kulisse ist der seltene große Wechsel, nicht das Probierstück.
     */
    var selectedScene: SceneId
        get() = ScenePaint.fromName(prefs.string(KEY_SCENE))
        set(value) {
            prefs.edit {
                putString(KEY_SCENE, value.name)
                putLong(KEY_SCENE_CHANGED, monotonicSelectionTimestamp(epochMillis(), prefs.long(KEY_SCENE_CHANGED, 0L)))
            }
        }

    /**
     * Gewähltes Ton-Set, KLASSIK als Fallback. Dieselbe Bauart wie Skin
     * und Kulisse — die dritte Entscheidung, bei der beim Abgleich die
     * neuere gewinnt und nicht die "größere" (siehe SyncState).
     */
    var selectedSound: SoundSetId
        get() = SoundBank.fromName(prefs.string(KEY_SOUND))
        set(value) {
            prefs.edit {
                putString(KEY_SOUND, value.name)
                putLong(KEY_SOUND_CHANGED, monotonicSelectionTimestamp(epochMillis(), prefs.long(KEY_SOUND_CHANGED, 0L)))
            }
        }

    /**
     * Gewählter Rahmen der Score-Karte — null heißt "nie gewählt", und
     * das ist etwas anderes als SCHLICHT. Wer nie gewählt hat, bekommt
     * automatisch seine höchste verdiente Stufe; erst eine Wahl macht
     * SCHLICHT zu einer Entscheidung statt zu einem Anfangszustand.
     *
     * Anders als Skin, Kulisse und Ton-Set wird der Rahmen **nicht** mit
     * der Uhr abgeglichen und trägt deshalb auch keinen Zeitstempel: Die
     * Uhr hat keine Score-Karte. Ein Wert, den die Gegenseite nicht
     * benutzen kann, gehört nicht in den [SyncState] — er wäre nur ein
     * weiteres Feld, das auseinanderlaufen kann, ohne dass es jemandem
     * auffällt.
     */
    var selectedCardFrame: CardFrame?
        get() = CardStyle.fromName(prefs.string(KEY_CARD_FRAME))
        set(value) {
            prefs.edit {
                if (value == null) remove(KEY_CARD_FRAME) else putString(KEY_CARD_FRAME, value.name)
            }
        }

    /** Gewählter Schweif (Trail), KEINE als Fallback. */
    var selectedTrail: TrailId
        get() = TrailPaint.fromName(prefs.string(KEY_TRAIL))
        set(value) {
            prefs.edit {
                putString(KEY_TRAIL, value.name)
                putLong(KEY_TRAIL_CHANGED, monotonicSelectionTimestamp(epochMillis(), prefs.long(KEY_TRAIL_CHANGED, 0L)))
            }
        }

    /** Gewählter Beiname (Titel); null = automatische höchste Stufe. */
    var selectedEpithet: Epithet?
        get() = CardStyle.epithetFromName(prefs.string(KEY_EPITHET))
        set(value) {
            prefs.edit {
                if (value == null) remove(KEY_EPITHET) else putString(KEY_EPITHET, value.name)
            }
        }

    /** Öffentlicher Ranglisten-Spitzname (wird mit der Uhr synchronisiert). */
    var leaderboardName: String
        get() = prefs.string(KEY_LB_NAME).orEmpty()
        set(value) {
            val clean = value.trim().uppercase()
            prefs.edit {
                putString(KEY_LB_NAME, clean)
                putLong(KEY_LB_NAME_CHANGED, monotonicSelectionTimestamp(epochMillis(), prefs.long(KEY_LB_NAME_CHANGED, 0L)))
            }
        }

    /** Lokaler Cache für Firebase Anonymous Auth (nie im SyncState). */
    var leaderboardUid: String
        get() = prefs.string(KEY_LB_UID).orEmpty()
        set(value) { prefs.edit { putString(KEY_LB_UID, value) } }

    var leaderboardRefreshToken: String
        get() = prefs.string(KEY_LB_REFRESH_TOKEN).orEmpty()
        set(value) { prefs.edit { putString(KEY_LB_REFRESH_TOKEN, value) } }

    var leaderboardIdToken: String
        get() = prefs.string(KEY_LB_ID_TOKEN).orEmpty()
        set(value) { prefs.edit { putString(KEY_LB_ID_TOKEN, value) } }

    var leaderboardTokenExpiryMs: Long
        get() = prefs.long(KEY_LB_TOKEN_EXPIRY, 0L)
        set(value) { prefs.edit { putLong(KEY_LB_TOKEN_EXPIRY, value) } }

    /**
     * Zustimmung zur öffentlichen Rangliste; null = nie gefragt. Ohne ein
     * Ja verlässt kein Wert das Gerät. Ein Ja nimmt eine noch offene
     * Löschung zurück, ein Nein beauftragt sie.
     */
    var leaderboardConsent: Boolean?
        get() = when (prefs.int(KEY_LB_CONSENT, CONSENT_UNKNOWN)) {
            CONSENT_YES -> true
            CONSENT_NO -> false
            else -> null
        }
        set(value) {
            prefs.edit {
                putInt(KEY_LB_CONSENT, when (value) { true -> CONSENT_YES; false -> CONSENT_NO; null -> CONSENT_UNKNOWN })
                putBoolean(KEY_LB_DELETE_PENDING, value != true && leaderboardUid.isNotBlank())
            }
        }

    /** Die eigenen Einträge sollen weg, sind es aber noch nicht sicher. */
    val leaderboardDeletePending: Boolean
        get() = prefs.boolean(KEY_LB_DELETE_PENDING) ||
            // Bis v2.47 wurde ungefragt hochgeladen: Das kommt wieder herunter.
            (leaderboardConsent == null && leaderboardUid.isNotBlank())

    /** Daily-Tage mit eigenem Eintrag; null = Konto aus der Zeit vor der Buchführung. */
    var leaderboardDays: List<Long>?
        get() = prefs.string(KEY_LB_DAYS)?.split(',')?.mapNotNull { it.toLongOrNull() }
        set(value) {
            prefs.edit { if (value == null) remove(KEY_LB_DAYS) else putString(KEY_LB_DAYS, value.joinToString(",")) }
        }

    /** Was die Rangliste schon kennt, damit nur Neues gesendet wird. */
    var leaderboardSentBest: Int
        get() = prefs.int(KEY_LB_SENT_BEST)
        set(value) { prefs.edit { putInt(KEY_LB_SENT_BEST, value) } }

    fun leaderboardSentDaily(epochDay: Long): Int =
        if (prefs.long(KEY_LB_SENT_DAY) == epochDay) prefs.int(KEY_LB_SENT_DAILY) else 0

    fun setLeaderboardSentDaily(epochDay: Long, score: Int) = prefs.edit {
        putLong(KEY_LB_SENT_DAY, epochDay)
        putInt(KEY_LB_SENT_DAILY, score)
    }

    /** Nach dem Löschen: kein Konto, keine Buchführung, nichts mehr offen. */
    fun forgetLeaderboardAccount() = prefs.edit {
        listOf(
            KEY_LB_UID, KEY_LB_REFRESH_TOKEN, KEY_LB_ID_TOKEN, KEY_LB_TOKEN_EXPIRY, KEY_LB_DAYS,
            KEY_LB_SENT_BEST, KEY_LB_SENT_DAY, KEY_LB_SENT_DAILY, KEY_LB_DELETE_PENDING
        ).forEach(::remove)
    }

    /** Setzt eine abgelaufene Tagespass-Schweif-Wahl zurück. */
    fun resetExpiredTrailFallback() {
        prefs.edit {
            putString(KEY_TRAIL, TrailId.KEINE.name)
            putLong(KEY_TRAIL_CHANGED, 0L)
        }
    }

    /** Der per Spot geliehene Schweif — nur gültig am [epochDay]. */
    fun trailPassFor(epochDay: Long): TrailId? {
        if (prefs.long(KEY_TRAIL_PASS_DAY, Long.MIN_VALUE) != epochDay) return null
        val name = prefs.string(KEY_TRAIL_PASS_TRAIL) ?: return null
        return TrailPaint.ORDER.firstOrNull { it.name == name }
    }

    fun grantTrailPass(epochDay: Long, trail: TrailId) {
        prefs.edit {
            putLong(KEY_TRAIL_PASS_DAY, epochDay)
            putString(KEY_TRAIL_PASS_TRAIL, trail.name)
        }
    }

    /** Setzt eine abgelaufene Tagespass-Skin-Wahl zurück, ohne eine neuere Uhr-Wahl zu überschreiben. */
    fun resetExpiredSkinFallback() {
        prefs.edit {
            putString(KEY_SKIN, SkinId.KLASSIK.name)
            putLong(KEY_SKIN_CHANGED, 0L)
        }
    }

    /** Setzt eine abgelaufene Tagespass-Welt-Wahl zurück, ohne eine neuere Uhr-Wahl zu überschreiben. */
    fun resetExpiredSceneFallback() {
        prefs.edit {
            putString(KEY_SCENE, SceneId.WIESE.name)
            putLong(KEY_SCENE_CHANGED, 0L)
        }
    }

    /** Setzt eine abgelaufene Tagespass-Ton-Wahl zurück, ohne eine neuere Uhr-Wahl zu überschreiben. */
    fun resetExpiredSoundFallback() {
        prefs.edit {
            putString(KEY_SOUND, SoundSetId.KLASSIK.name)
            putLong(KEY_SOUND_CHANGED, 0L)
        }
    }

    // ===== Skin-Tagespass (Rewarded) =====

    /**
     * Der per Spot geliehene Skin — aber nur, wenn der Pass zu [epochDay]
     * gehört. Wie beim Tagesbest entscheidet allein der Vergleich mit dem
     * gespeicherten Tag; abgelaufene Pässe werden nicht aufgeräumt,
     * sondern beantworten die Frage einfach mit null.
     */
    fun skinPassFor(epochDay: Long): SkinId? {
        if (prefs.long(KEY_SKIN_PASS_DAY, Long.MIN_VALUE) != epochDay) return null
        val name = prefs.string(KEY_SKIN_PASS_SKIN) ?: return null
        return SkinPaint.ORDER.firstOrNull { it.name == name }
    }

    /**
     * Gewährt den Tagespass. Es gibt immer nur EINEN: Ein neuer Spot für
     * einen anderen Skin ersetzt den alten — der Pass ist zum Probieren
     * da, gesammelt wird weiter über Medaillen.
     */
    fun grantSkinPass(epochDay: Long, skin: SkinId) {
        prefs.edit {
                putLong(KEY_SKIN_PASS_DAY, epochDay)
                putString(KEY_SKIN_PASS_SKIN, skin.name)
        }
    }

    // ===== Welt-Tagespass (Rewarded) =====

    /**
     * Die per Spot geliehene Welt — nur gueltig am [epochDay]. Rein lokal,
     * nicht in [ownedScenes] und nicht im [syncState].
     */
    fun scenePassFor(epochDay: Long): SceneId? {
        if (prefs.long(KEY_SCENE_PASS_DAY, Long.MIN_VALUE) != epochDay) return null
        val name = prefs.string(KEY_SCENE_PASS_SCENE) ?: return null
        return ScenePaint.ORDER.firstOrNull { it.name == name }
    }

    /** Gewaehrt den Welt-Tagespass fuer [epochDay]. */
    fun grantScenePass(epochDay: Long, scene: SceneId) {
        prefs.edit {
            putLong(KEY_SCENE_PASS_DAY, epochDay)
            putString(KEY_SCENE_PASS_SCENE, scene.name)
        }
    }

    // ===== Ton-Set-Tagespass (Rewarded) =====

    /**
     * Das per Spot geliehene Ton-Set — nur gueltig am [epochDay]. Rein lokal,
     * nicht im [syncState].
     */
    fun soundPassFor(epochDay: Long): SoundSetId? {
        if (prefs.long(KEY_SOUND_PASS_DAY, Long.MIN_VALUE) != epochDay) return null
        val name = prefs.string(KEY_SOUND_PASS_SOUND) ?: return null
        return SoundBank.ORDER.firstOrNull { it.name == name }
    }

    /** Gewaehrt den Ton-Set-Tagespass fuer [epochDay]. */
    fun grantSoundPass(epochDay: Long, sound: SoundSetId) {
        prefs.edit {
            putLong(KEY_SOUND_PASS_DAY, epochDay)
            putString(KEY_SOUND_PASS_SOUND, sound.name)
        }
    }

    // ===== Early-Funnel-Pufferung (Laeufe 1-5, rein lokal bis Opt-In) =====

    /** Wurde die lokale Zusammenfassung der Laeufe 1-5 bereits gesendet? */
    val earlyFunnelSent: Boolean
        get() = prefs.boolean(KEY_EARLY_FUNNEL_SENT, false)

    /**
     * Pufferung fuer die Laeufe 1-5 ohne Analytics-Versand (DSGVO-konform).
     * Speichert Anzahl, besten Score und haeufigste Todesursache nur lokal,
     * solange [earlyFunnelSent] false ist und maximal 5 Laeufe erfasst wurden.
     */
    fun recordEarlyRun(score: Int, cause: DeathCause) {
        if (earlyFunnelSent) return
        val recorded = prefs.int(KEY_EARLY_RUNS, 0)
        if (recorded >= EARLY_FUNNEL_MAX_RUNS) return
        if (runCount > EARLY_FUNNEL_MAX_RUNS) return
        val best = maxOf(prefs.int(KEY_EARLY_BEST, 0), score)
        val causes = decodeCauses(prefs.string(KEY_EARLY_CAUSES)).toMutableMap()
        causes[cause.name] = (causes[cause.name] ?: 0) + 1
        prefs.edit {
            putInt(KEY_EARLY_RUNS, recorded + 1)
            putInt(KEY_EARLY_BEST, best)
            putString(KEY_EARLY_CAUSES, encodeCauses(causes))
        }
    }

    /**
     * Liefert die gepufferte Early-Funnel-Zusammenfassung genau einmal und
     * markiert sie als gesendet; liefert null, wenn nichts vorliegt oder
     * bereits gesendet wurde.
     */
    fun consumeEarlyFunnelSummary(): EarlyFunnelSummary? {
        if (earlyFunnelSent) return null
        val runs = prefs.int(KEY_EARLY_RUNS, 0)
        if (runs <= 0) return null
        val best = prefs.int(KEY_EARLY_BEST, 0)
        val causes = decodeCauses(prefs.string(KEY_EARLY_CAUSES))
        val topCause = topCauseName(causes)
        prefs.edit {
            putBoolean(KEY_EARLY_FUNNEL_SENT, true)
            remove(KEY_EARLY_RUNS)
            remove(KEY_EARLY_BEST)
            remove(KEY_EARLY_CAUSES)
        }
        return EarlyFunnelSummary(runs = runs, bestEarlyScore = best, topCause = topCause)
    }

    private fun decodeCauses(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split(',')
            .mapNotNull { entry ->
                val parts = entry.split(':')
                if (parts.size != 2) return@mapNotNull null
                val count = parts[1].toIntOrNull() ?: return@mapNotNull null
                if (count > 0) parts[0] to count else null
            }
            .toMap()
    }

    private fun encodeCauses(causes: Map<String, Int>): String =
        causes.entries
            .filter { it.value > 0 }
            .sortedBy { it.key }
            .joinToString(",") { "${it.key}:${it.value}" }

    private fun topCauseName(causes: Map<String, Int>): String {
        val best = DeathCause.entries
            .filter { it != DeathCause.NONE }
            .maxByOrNull { causes[it.name] ?: 0 }
        val count = best?.let { causes[it.name] ?: 0 } ?: 0
        return if (count > 0) best!!.name.lowercase()
        else causes.entries.maxByOrNull { it.value }?.key?.lowercase() ?: DeathCause.NONE.name.lowercase()
    }

    // ===== Twist-Erklaerungen =====

    /**
     * Die Twists, die im Game-Over schon einmal erklaert wurden — als
     * Namen, siehe [TwistLessons].
     *
     * Bewusst NICHT im [SyncState]: Das ist Didaktik, kein Fortschritt.
     * Wer die Falle am Telefon erklaert bekommen hat, verliert nichts,
     * wenn die Uhr sie noch einmal erklaert — der Austausch waere nur ein
     * weiteres Feld, das auseinanderlaufen kann, ohne dass es jemandem
     * nuetzt.
     */
    val explainedTwists: Set<String>
        get() = TwistLessons.decode(prefs.string(KEY_TWISTS_EXPLAINED))

    /**
     * Der Twist, den dieser Lauf erklaeren soll — null, wenn er nichts
     * Neues gebracht hat. Die Daily zaehlt dabei wie jeder andere Lauf:
     * Auch dort ist die Falle beim ersten Mal neu.
     *
     * [diedInTrap]: Der Lauf endete in den Bomben. Dann darf die
     * Bomben-Erklärung vordrängeln (Plan 3.4, [TwistLessons.next]).
     * [activeAtDeath]: die Twists der Zone, an der er endete.
     */
    fun twistToExplain(
        unlockedThisRun: List<Twist>,
        diedInTrap: Boolean = false,
        activeAtDeath: Set<Twist> = emptySet()
    ): Twist? = TwistLessons.next(unlockedThisRun, explainedTwists, diedInTrap, activeAtDeath)

    /**
     * Merkt sich einen erklaerten Twist. Geschrieben wird an den
     * gespeicherten Stand ANGEHAENGT, statt ihn aus der Aufzaehlung neu
     * zu bauen: Ein Name, den diese Version nicht kennt (ein Twist aus
     * einer neueren), soll ein Downgrade ueberleben.
     */
    fun markTwistExplained(twist: Twist) {
        val known = explainedTwists
        if (twist.name in known) return
        prefs.edit {
            putString(KEY_TWISTS_EXPLAINED, TwistLessons.encode(known + twist.name))
        }
    }

    // == AP-11 todesursache ==
    /**
     * Hat dieses Gerät „BOMBE = NIE TIPPEN“ schon gezeigt? Rein lokal wie
     * die Twist-Erklärungen und bewusst nicht im SyncState: Es ist
     * Didaktik, kein Fortschritt (Plan 8.6 #9).
     */
    val bombLessonSeen: Boolean
        get() = prefs.boolean(KEY_BOMB_LESSON_SEEN, false)

    /**
     * Die Bomben-Lektion für diesen Tod: true genau beim ersten Mal, dann
     * ist sie gemerkt und kommt auf diesem Gerät nie wieder.
     */
    fun takeBombLesson(): Boolean {
        if (bombLessonSeen) return false
        prefs.edit { putBoolean(KEY_BOMB_LESSON_SEEN, true) }
        return true
    }
    // == /AP-11 ==

    // ===== Daily Challenge =====

    /** Tagesbest-Score — gilt nur für den in [dailyDay] gespeicherten Tag. */
    val dailyBest: Int
        get() = prefs.int(KEY_DAILY_BEST, 0)

    /** Epoch-Day, zu dem [dailyBest] gehört. */
    val dailyDay: Long
        get() = prefs.long(KEY_DAILY_DAY, 0L)

    /** Aktuelle Serie an Tagen mit mindestens einem Daily-Lauf. */
    val dailyStreak: Int
        get() = prefs.int(KEY_DAILY_STREAK, 0)

    /**
     * Beste je erreichte Daily-Serie — der Wert, an dem PRISMA, KOI,
     * AURORA, DISCO und die Kulisse BERG hängen. Die laufende Serie taugt
     * dafür nicht: Sie fällt nach einer Lücke auf 1 zurück und würde
     * bereits gefeierte Freischaltungen wieder zusperren.
     *
     * Der Vergleich mit [dailyStreak] ist zugleich die Migration: Wer vor
     * v2.23 eine Serie aufgebaut hat, hat den Schlüssel noch nicht — dann
     * ist die laufende Serie der beste bekannte Wert.
     */
    val bestDailyStreak: Int
        get() = maxOf(prefs.int(KEY_BEST_DAILY_STREAK, 0), dailyStreak)

    /**
     * Die gespielten Daily-Tage. Ein Bestand ohne Logbuch beginnt es mit
     * dem, was er weiß: dem letzten Tag und der Serie an ihm.
     */
    private val dailyLog: DailyLog
        get() = DailyLog.decode(prefs.string(KEY_DAILY_LOG)).covering(dailyDay, dailyStreak, jokerDays)

    /**
     * Der Daily-Stand, wie er am Tag [epochDay] gilt: Ein Tag, den eine
     * falsch gestellte Uhr weit in die Zukunft gelegt hat, zählt nicht
     * (siehe [ClockState]). Hier wird nur gelesen; gespeichert wird das in
     * [settleClock].
     */
    private fun dailyStand(epochDay: Long): DailyStand = clockState().settle(epochDay).stand

    private fun clockState() = ClockState(
        stand = DailyStand(dailyDay, dailyBest, dailyStreak, dailyLog, jokerDays),
        season = seasonProgress,
        lastPlayedDay = prefs.long(KEY_LAST_PLAYED_DAY, Long.MIN_VALUE),
        parking = ClockParking.decode(prefs.string(KEY_CLOCK_PARKING))
    )

    /**
     * Bringt Daily, Saison und Tageszähler mit der Uhr in Einklang und
     * speichert es. Gehört an jeden Start, jede Rückkehr und vor jeden
     * Lauf: Bliebe es beim Lesen, rückte ein falscher Tag mit der Zeit
     * unter die Schwelle und sperrte wieder.
     */
    fun settleClock(epochDay: Long) {
        val before = clockState()
        val after = before.settle(epochDay)
        if (after == before) return
        // Der Bestwert kann noch an der Serie hängen, die gleich weicht.
        val bestStreak = bestDailyStreak
        val earned = jokersEarned
        prefs.edit {
            if (after.stand != before.stand) {
                putJokers(earned, after.stand.jokerDays)
                putInt(KEY_DAILY_STREAK, after.stand.streak)
                putInt(KEY_BEST_DAILY_STREAK, maxOf(bestStreak, after.stand.streak))
                putLong(KEY_DAILY_DAY, after.stand.day)
                putInt(KEY_DAILY_BEST, after.stand.best)
                putString(KEY_DAILY_LOG, after.stand.log.encode())
            }
            if (after.season != before.season) putSeasonProgress(after.season)
            if (after.lastPlayedDay != before.lastPlayedDay) putLong(KEY_LAST_PLAYED_DAY, after.lastPlayedDay)
            if (after.parking != before.parking) putString(KEY_CLOCK_PARKING, after.parking.encode())
        }
    }

    /** Der letzte Daily-Tag, wie er am Tag [epochDay] gilt; 0 = keiner. */
    fun dailyDayAsOf(epochDay: Long): Long = dailyStand(epochDay).day

    /** Tagesbest für einen konkreten Tag — 0, wenn der Tag nicht passt. */
    fun dailyBestFor(epochDay: Long): Int =
        dailyStand(epochDay).let { if (it.day == epochDay) it.best else 0 }

    /**
     * Hat der Spieler die heutige (oder bei rückwärts gestellter Uhr eine
     * spätere) Daily schon gespielt? Einheitlicher Schutz für Erinnerungen
     * gegen Uhrsprünge.
     */
    fun hasPlayedDailyOnOrAfter(epochDay: Long): Boolean = dailyDayAsOf(epochDay) >= epochDay

    // == AP-22 start ==
    /**
     * Hat dieses Gerät die DAILY-Karte schon gezeigt (Plan 7.2, 8.6 #4)?
     * Rein lokal wie die Bomben-Lektion und bewusst nicht im SyncState:
     * Es ist eine Erklärung, kein Fortschritt.
     */
    val dailyIntroSeen: Boolean
        get() = prefs.boolean(KEY_DAILY_INTRO_SEEN, false)

    /** Merkt, dass die DAILY-Karte gezeigt wurde. Sie kommt nie wieder. */
    fun markDailyIntroSeen() {
        prefs.edit { putBoolean(KEY_DAILY_INTRO_SEEN, true) }
    }
    // == /AP-22 ==

    /**
     * Die Serie, wie sie ein Daily-Lauf HEUTE fortschreiben würde. Für die
     * Anzeige auf dem Startscreen: War gestern der letzte Lauf, läuft die
     * Serie noch; liegt er länger zurück, ist sie faktisch gerissen.
     */
    fun dailyStreakPreviewFor(epochDay: Long): Int =
        // Seit v2.36 lebt eine Serie auch über eine Lücke, die die Joker
        // decken: Sie wird beim nächsten Tageslauf fortgeschrieben.
        dailyStand(epochDay).let {
            if (DailyChallenge.isStreakAlive(it.day, epochDay, streakJokers)) it.streak else 0
        }

    // ===== Serien-Joker (ab v2.36) =====

    /**
     * Joker auf Vorrat (0 bis [DailyChallenge.MAX_JOKERS]). Jeder deckt
     * einen verpassten Tag der Daily-Serie. Verdient mit allen drei
     * Tagesaufgaben eines Tages oder per freiwilligem Spot, wenn die Serie
     * sonst reißen würde.
     *
     * Abgeleitet, nicht gespeichert: Mit der Uhr abgeglichen werden nur
     * [jokersEarned] und [jokerDays] (siehe DailyChallenge.jokerBalance).
     */
    val streakJokers: Int
        get() = DailyChallenge.jokerBalance(jokersEarned, jokerDays)

    /**
     * Je verdiente Joker. Fehlt der Schlüssel, stammt der Bestand aus
     * einer Version, die nur den Vorrat kannte: Dann gilt der alte Vorrat
     * als verdient, dazu die schon überbrückten Tage, damit unterm Strich
     * genau dieser Vorrat übrig bleibt.
     */
    private val jokersEarned: Int
        get() {
            val stored = prefs.int(KEY_JOKERS_EARNED, -1)
            if (stored >= 0) return stored
            return prefs.int(KEY_STREAK_JOKERS, 0).coerceIn(0, DailyChallenge.MAX_JOKERS) + jokerDays.size
        }

    /** Tage, die ein Joker überbrückt hat — hier oder auf der Uhr. */
    private val jokerDays: Set<Long>
        get() = DailyChallenge.decodeJokerDays(prefs.string(KEY_JOKER_DAYS))

    /**
     * Beide Werte immer zusammen: Steht der neue Zähler einmal da, wird
     * der alte Vorrat nie wieder gelesen, und die Übernahme kann keinen
     * ausgegebenen Joker zurückbringen.
     */
    private fun KeyValueEditor.putJokers(earned: Int, days: Set<Long>) {
        putInt(KEY_JOKERS_EARNED, earned)
        putString(KEY_JOKER_DAYS, DailyChallenge.encodeJokerDays(days))
    }

    /** Einen Joker gutschreiben; false, wenn der Vorrat schon voll ist. */
    fun addStreakJoker(): Boolean {
        if (streakJokers >= DailyChallenge.MAX_JOKERS) return false
        val days = jokerDays
        val earned = DailyChallenge.jokersEarnedAfterReward(jokersEarned, days)
        prefs.edit { putJokers(earned, days) }
        return true
    }

    /**
     * Kann ein Spot die Serie heute noch retten (siehe
     * [DailyChallenge.isRescuable])? Nicht mehr, sobald das Angebot heute
     * abgelehnt wurde — es soll einmal fragen, nicht bei jedem Blick.
     */
    fun streakRescuableFor(epochDay: Long): Boolean =
        prefs.long(KEY_RESCUE_DECLINED_DAY, Long.MIN_VALUE) != epochDay &&
            dailyStand(epochDay).let {
                DailyChallenge.isRescuable(it.day, it.streak, epochDay, streakJokers)
            }

    /** Das Rettungs-Angebot für heute ausschlagen. */
    fun declineStreakRescue(epochDay: Long) {
        prefs.edit { putLong(KEY_RESCUE_DECLINED_DAY, epochDay) }
    }

    /**
     * Wie viele Joker der letzte Tageslauf verbraucht hat — 0, wenn keiner
     * nötig war. Nur für die Zeile „JOKER EINGESETZT" im Game-Over, deshalb
     * nicht gespeichert.
     */
    var lastDailyJokersUsed: Int = 0
        private set

    /**
     * Meldet einen beendeten Lauf; liefert true, wenn es ein neuer Rekord
     * war.
     *
     * Der Lauf bringt seinen Kalender selbst mit ([epochDay], [month],
     * [year]) statt hier die Uhr zu fragen: Ein Lauf gehört dem Tag, an
     * dem er gestartet ist — auch wenn er über Mitternacht läuft —, und
     * genau dieser Tag entscheidet schon über den Daily-Seed.
     */
    fun submitRun(score: Int, epochDay: Long, month: Int, year: Int): Boolean {
        val safeScore = score.coerceAtLeast(0)
        val record = safeScore > bestScore
        settleClock(epochDay)
        prefs.edit {
                putInt(KEY_RUNS, (runCount.toLong() + 1L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                putInt(KEY_TOTAL_SCORE, (totalScore.toLong() + safeScore).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())

                // Ein neuer Kalendertag zählt genau einmal — gespeichert wird
                // deshalb der Zähler UND der Tag, an dem er zuletzt stieg.
                val lastPlayedDay = prefs.long(KEY_LAST_PLAYED_DAY, Long.MIN_VALUE)
                if (epochDay > lastPlayedDay) {
                    putInt(KEY_DAYS_PLAYED, (daysPlayed.toLong() + 1L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                    putLong(KEY_LAST_PLAYED_DAY, epochDay)
                }
                if (month in 1..12) {
                    putInt(KEY_MONTHS_PLAYED, monthsPlayedMask or (1 shl (month - 1)))
                }

                writeSeasonProgress(epochDay, month, year)

                if (record) putInt(KEY_BEST, safeScore)
        }
        return record
    }

    /**
     * Saison-Fortschritt: Tage mit Lauf im laufenden Saison-Monat. Der
     * Fensterschlüssel (Jahr*100+Monat) setzt den Zähler beim Wechsel des
     * Fensters zurück — der Oktober 2026 fängt wieder bei null an, sonst
     * bekäme man den Kürbis über Jahre zusammengestückelt. Die Regel
     * selbst steht in [SeasonProgress], gemeinsam mit der Uhr.
     *
     * Das erreichte Bit wird dagegen NIE zurückgenommen: Verdient ist
     * verdient, auch im November.
     */
    private fun KeyValueEditor.writeSeasonProgress(
        epochDay: Long,
        month: Int,
        year: Int
    ) {
        val season = Season.forMonth(month) ?: return
        if (seasonEarned and season.bit != 0) return
        val before = seasonProgress
        val after = before.played(epochDay, year * 100 + month)
        if (after == before) return
        putSeasonProgress(after)
        if (after.earnedBit != 0) {
            putInt(KEY_SEASON_EARNED, seasonEarned or after.earnedBit)
        }
    }

    /**
     * Die gespielten Tage im laufenden Saison-Fenster. Fehlt die Maske,
     * stammt der Stand aus einer Version, die nur zählte; er wird beim
     * Lesen übernommen und mit dem nächsten Saison-Tag neu geschrieben.
     */
    private val seasonProgress: SeasonProgress
        get() {
            val window = prefs.int(KEY_SEASON_WINDOW, 0)
            val mask = prefs.int(KEY_SEASON_MASK, -1)
            return if (mask >= 0) {
                SeasonProgress(window, mask, SeasonProgress.decodeLegacy(prefs.string(KEY_SEASON_LEGACY)))
            } else {
                SeasonProgress.fromLegacy(
                    window,
                    prefs.int(KEY_SEASON_DAYS, 0),
                    prefs.long(KEY_SEASON_LAST_DAY, Long.MIN_VALUE)
                )
            }
        }

    /** Immer alle drei zusammen: Eine Maske ohne ihr Fenster wäre wertlos. */
    private fun KeyValueEditor.putSeasonProgress(season: SeasonProgress) {
        putInt(KEY_SEASON_WINDOW, season.window)
        putInt(KEY_SEASON_MASK, season.dayMask)
        putString(KEY_SEASON_LEGACY, SeasonProgress.encodeLegacy(season.legacy))
    }

    /** Meldet die höchste Perfekt-Serie eines Laufs. */
    fun submitPerfectStreak(streak: Int) {
        if (streak > bestPerfectStreak) {
            prefs.edit { putInt(KEY_BEST_PERFECT, streak) }
        }
    }

    /** Schreibt die neuen Lebenszeit-Skill-Achsen eines Laufs fort. */
    fun submitRunSkills(perfectHits: Int, blindHits: Int, daily: Boolean) {
        val addPerf = perfectHits.coerceAtLeast(0)
        val addBlind = blindHits.coerceAtLeast(0)
        if (addPerf == 0 && addBlind == 0 && !daily) return
        prefs.edit {
            if (addPerf > 0) {
                putInt(KEY_TOTAL_PERFECTS, (totalPerfects.toLong() + addPerf).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            }
            if (addBlind > 0) {
                putInt(KEY_TOTAL_BLIND_HITS, (totalBlindHits.toLong() + addBlind).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            }
            if (daily) {
                putInt(KEY_DAILY_RUNS, (dailyRuns.toLong() + 1L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            }
        }
    }

    /**
     * Meldet einen beendeten Daily-Lauf: schreibt die Tages-Serie fort
     * (nur der erste Lauf des Tages zählt dafür) und aktualisiert den
     * Tagesbest-Score. Liefert true bei neuem Tagesbest.
     */
    fun submitDailyRun(epochDay: Long, score: Int): Boolean {
        val safeScore = score.coerceAtLeast(0)
        lastDailyJokersUsed = 0
        settleClock(epochDay)
        val storedDay = dailyDay
        if (storedDay > 0L && epochDay < storedDay) return false
        val firstRunToday = storedDay != epochDay
        val earned = jokersEarned
        val bestStreak = bestDailyStreak
        if (firstRunToday) {
            val step = DailyChallenge.nextStreak(
                lastPlayedEpochDay = storedDay,
                currentStreak = dailyStreak,
                todayEpochDay = epochDay,
                jokers = streakJokers
            )
            val streak = step.streak
            lastDailyJokersUsed = step.jokersUsed
            val days = jokerDays + DailyChallenge.bridgedDays(storedDay, epochDay, step.jokersUsed)
            val log = dailyLog.with(epochDay, streak)
            prefs.edit {
                if (step.jokersUsed > 0) putJokers(earned, days)
                putInt(KEY_DAILY_STREAK, streak)
                // Der Bestwert wandert bei jedem Schreiben der Serie mit:
                // Fällt sie gleich hier auf 1 zurück, bleibt oben stehen,
                // was einmal erreicht war.
                putInt(KEY_BEST_DAILY_STREAK, maxOf(bestStreak, streak))
                putLong(KEY_DAILY_DAY, epochDay)
                putInt(KEY_DAILY_BEST, safeScore)
                putString(KEY_DAILY_LOG, log.encode())
            }
            return safeScore > 0
        }
        if (safeScore > dailyBest) {
            prefs.edit { putInt(KEY_DAILY_BEST, safeScore) }
            return true
        }
        return false
    }

    /**
     * Tage mit Lauf im laufenden Saison-Fenster — 0, sobald der Kalender
     * weitergezogen ist. Der Wert steht bewusst nicht in [stats]: Er
     * verfällt mit dem Monat und taugt deshalb für keine Freischaltung,
     * nur für die Anzeige des Saison-Ziels (siehe Progress in :core).
     */
    fun seasonDaysFor(month: Int, year: Int): Int =
        seasonProgress.let { if (it.window == year * 100 + month) it.days else 0 }

    // ===== Tagesaufgaben (ab v2.36) =====

    /** Erledigte Tagesaufgaben insgesamt — die Achse der Aufgaben-Skins. */
    val missionsDone: Int
        get() = prefs.int(KEY_MISSIONS_DONE, 0)

    /**
     * Der Aufgaben-Stand eines Tages. Ist der gespeicherte Stand von einem
     * anderen Tag, beginnt ein neuer — und seine Stufe wird sofort
     * festgeschrieben: Wer mittags den Rekord hebt, behält seine drei
     * Aufgaben bis Mitternacht (siehe DailyMissions).
     */
    private fun readOrCreateMissionDay(epochDay: Long): Pair<MissionDay, Boolean> {
        val storedDay = prefs.long(KEY_MISSION_DAY, Long.MIN_VALUE)
        if (storedDay == epochDay || (storedDay != Long.MIN_VALUE && epochDay < storedDay)) {
            val progress = decodeProgress(prefs.string(KEY_MISSION_PROGRESS))
            return MissionDay(storedDay, prefs.int(KEY_MISSION_TIER, 0), progress) to false
        }
        return DailyMissions.emptyDay(epochDay, DailyMissions.tierFor(bestScore)) to true
    }

    fun missionDayFor(epochDay: Long): MissionDay {
        val (day, needsWrite) = readOrCreateMissionDay(epochDay)
        if (needsWrite) writeMissionDay(day)
        return day
    }

    /** Was ein Lauf an den Aufgaben bewegt hat. */
    data class MissionUpdate(
        val day: MissionDay,
        /** Indizes der Aufgaben, die dieser Lauf erledigt hat. */
        val completed: List<Int>,
        /** Hat dieser Lauf die letzte der drei erledigt — und gab es dafür einen Joker? */
        val allDoneNow: Boolean,
        val jokerEarned: Boolean
    )

    /**
     * Schreibt einen beendeten Lauf in die Aufgaben seines Tages. Der Tag
     * ist der, an dem der Lauf startete — wie bei allen anderen Zählern.
     *
     * Wer alle drei erledigt, bekommt einen Serien-Joker (solange der
     * Vorrat nicht voll ist): Die Aufgaben sind der Weg, die Daily-Serie
     * gegen einen verpassten Tag abzusichern, ohne Werbung anzusehen.
     */
    fun submitMissionRun(epochDay: Long, facts: RunFacts): MissionUpdate {
        val (before, needsWrite) = readOrCreateMissionDay(epochDay)
        if (before.epochDay > epochDay) {
            return MissionUpdate(before, emptyList(), allDoneNow = false, jokerEarned = false)
        }
        val after = DailyMissions.apply(before, facts)
        val completed = before.missions.indices.filter { !before.isDone(it) && after.isDone(it) }
        val allDoneNow = !before.allDone && after.allDone
        val joker = allDoneNow && streakJokers < DailyChallenge.MAX_JOKERS
        val writeDay = needsWrite || after != before
        if (writeDay || completed.isNotEmpty() || joker) {
            prefs.edit {
                if (writeDay) {
                    putLong(KEY_MISSION_DAY, after.epochDay)
                    putInt(KEY_MISSION_TIER, after.tier)
                    putString(KEY_MISSION_PROGRESS, after.progress.joinToString(","))
                }
                if (completed.isNotEmpty()) {
                    putInt(
                        KEY_MISSIONS_DONE,
                        (missionsDone.toLong() + completed.size).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                    )
                }
                if (joker) {
                    val days = jokerDays
                    putJokers(DailyChallenge.jokersEarnedAfterReward(jokersEarned, days), days)
                }
            }
        }
        return MissionUpdate(after, completed, allDoneNow, joker)
    }

    private fun writeMissionDay(day: MissionDay) {
        prefs.edit {
            putLong(KEY_MISSION_DAY, day.epochDay)
            putInt(KEY_MISSION_TIER, day.tier)
            putString(KEY_MISSION_PROGRESS, day.progress.joinToString(","))
        }
    }

    private fun decodeProgress(raw: String?): List<Int> {
        val values = raw?.split(',')?.mapNotNull { it.trim().toIntOrNull() } ?: emptyList()
        return List(DailyMissions.COUNT) { values.getOrElse(it) { 0 }.coerceAtLeast(0) }
    }

    /** Aktueller Stand gebündelt, für Skin-Freischaltungen. */
    fun stats(): SkinStats = SkinStats(
        bestScore = bestScore,
        bestPerfectStreak = bestPerfectStreak,
        bestDailyStreak = bestDailyStreak,
        runCount = runCount,
        totalScore = totalScore,
        daysPlayed = daysPlayed,
        // Gespeichert wird die Maske, gefragt ist die Anzahl VERSCHIEDENER
        // Monate — deshalb hier die gesetzten Bits zählen.
        monthsPlayed = monthsPlayedMask.countOneBits(),
        seasonEarned = seasonEarned,
        patronOwned = patronOwned,
        // == AP-13 welten ==
        ownedScenes = rememberOwnedScenes(),
        // == /AP-13 ==
        missionsDone = missionsDone,
        totalPerfects = totalPerfects,
        totalBlindHits = totalBlindHits,
        dailyRuns = dailyRuns
    )

    // == AP-13 welten ==

    // ===== Welten im Besitz (Bestandsschutz) =====

    init {
        adoptLegacyScenes()
    }

    /**
     * Die Welten im Besitz, als Namen (siehe SkinStats.ownedScenes).
     *
     * Bis zur Welten-Leiter wurden Freischaltungen nicht gespeichert,
     * sondern bei jedem Aufruf aus den Zahlen berechnet. Seit die STADT
     * Rekord 100 statt 85 verlangt, hält diese Menge fest, was einmal
     * offen war: Offen ist eine Welt, wenn sie hier steht ODER ihre Regel
     * erfüllt ist, und greift die Regel, kommt sie dauerhaft hinzu
     * ([rememberOwnedScenes]).
     *
     * Gelesen wird roh; ein Name, den diese Version nicht kennt (eine
     * Welt aus einer neueren), bleibt beim Schreiben erhalten.
     */
    val ownedScenes: Set<String>
        get() = decodeScenes(prefs.string(KEY_OWNED_SCENES))

    /**
     * Die einmalige Übernahme beim ersten Start nach dem Update: Alle
     * Welten, die der Spieler nach den ALTEN Schwellen schon hatte
     * (ScenePaint.legacyUnlocked), kommen in die Besitz-Menge. Der
     * Versionsmerker verhindert eine Wiederholung — sonst bekäme ein
     * frischer Spieler, der später Rekord 90 erreicht, die STADT beim
     * nächsten Start doch noch nach der alten Regel.
     *
     * Bei einer Neuinstallation läuft sie genauso, findet aber nur die
     * WIESE: Der Merker steht danach, und die alte Regel ist für immer
     * vorbei.
     */
    private fun adoptLegacyScenes() {
        if (prefs.int(KEY_OWNED_SCENES_VERSION, 0) >= OWNED_SCENES_VERSION) return
        val legacy = ScenePaint.legacyUnlockedNames(sceneAxes(emptySet()))
        prefs.edit {
            putString(KEY_OWNED_SCENES, encodeScenes(ownedScenes + legacy))
            putInt(KEY_OWNED_SCENES_VERSION, OWNED_SCENES_VERSION)
        }
    }

    /**
     * Die Besitz-Menge samt allem, was die heutige Regel dazu hergibt —
     * und was neu dazukommt, wird gleich gespeichert. Geschrieben wird
     * nur, wenn die Menge wächst, also höchstens einmal je Welt.
     */
    private fun rememberOwnedScenes(): Set<String> {
        val stored = ownedScenes
        val all = stored + ScenePaint.unlockedNames(sceneAxes(stored))
        if (all != stored) prefs.edit { putString(KEY_OWNED_SCENES, encodeScenes(all)) }
        return all
    }

    /**
     * Die Achsen, an denen Welten hängen, ohne den Rest von [stats] —
     * [stats] selbst fragt [rememberOwnedScenes] und kann deshalb hier
     * nicht benutzt werden.
     */
    private fun sceneAxes(owned: Set<String>): SkinStats = SkinStats(
        bestScore = bestScore,
        bestPerfectStreak = bestPerfectStreak,
        bestDailyStreak = bestDailyStreak,
        runCount = runCount,
        totalScore = totalScore,
        ownedScenes = owned
    )

    private fun encodeScenes(names: Set<String>): String =
        names.filter { it.isNotBlank() }.sorted().joinToString(",")

    private fun decodeScenes(raw: String?): Set<String> =
        raw?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
    // == /AP-13 ==

    // ===== Abgleich mit der Uhr =====

    /**
     * Zählt jeden Abgleich, der hier tatsächlich etwas übernommen hat.
     *
     * Der Speicher selbst hat keine beobachtbaren Werte: Er liest und
     * schreibt Preferences, und die Oberfläche kopiert sich beim Aufbau
     * einmal heraus, was sie anzeigt (siehe GameScreen). Ein Merge kommt
     * aber von außen — aus dem Data Layer, während der Bildschirm längst
     * steht — und schreibt an diesen Kopien vorbei. Ohne ein Signal
     * blieben Rekord, Tagesbest, Serie, Skin, Kulisse und Ton-Set bis zum
     * nächsten Lauf-Ende stehen, und das Live-Banner "REKORD GEKNACKT!"
     * verglich gegen einen veralteten Rekord — es konnte also feiern, wo
     * es nichts zu feiern gab.
     *
     * Ein Zähler statt beobachtbarer Einzelwerte: Er kostet ein Feld
     * statt eines Zwillings je Wert, und die Oberfläche zieht ohnehin
     * alles in einem Rutsch nach. Die Uhr macht dasselbe von Hand am Ende
     * von WearGameController.applySync ("Angezeigte Werte nachziehen").
     */
    var syncRevision by mutableIntStateOf(0)
        private set

    /**
     * Der lokale Stand als Austauschformat für den Data Layer.
     *
     * Ein nur geliehener Skin (Tagespass) wird bewusst nicht mitgeteilt:
     * Er ist morgen wieder weg, und die Uhr könnte ihn gar nicht
     * annehmen, weil sie ihre Freischaltungen selbst aus den
     * Bestleistungen ableitet. Damit bleibt die Regel auch hier gültig —
     * geliehen ist nicht verdient.
     */
    fun syncState(): SyncState {
        val chosen = selectedSkin
        val currentStats = stats()
        val shareSkin = SkinPaint.isUnlocked(chosen, currentStats)
        val sceneShared = ScenePaint.isUnlocked(selectedScene, currentStats)
        val soundShared = SoundBank.isUnlocked(selectedSound, currentStats)
        val trailShared = TrailPaint.isUnlocked(selectedTrail, currentStats)
        return SyncState(
            bestScore = bestScore,
            runCount = runCount,
            bestPerfectStreak = bestPerfectStreak,
            dailyDay = dailyDay,
            dailyBest = dailyBest,
            dailyStreak = dailyStreak,
            bestDailyStreak = bestDailyStreak,
            totalScore = totalScore,
            daysPlayed = daysPlayed,
            lastPlayedDay = prefs.long(KEY_LAST_PLAYED_DAY, 0L),
            monthsPlayed = monthsPlayedMask,
            seasonEarned = seasonEarned,
            season = seasonProgress,
            // Der Gönner-Kauf wird bewusst NICHT geteilt: Er hängt am
            // Google-Konto, und die Uhr stellt ihn über Play selbst wieder
            // her. Ein mitgeteiltes Flag wäre nur eine zweite, schlechtere
            // Wahrheit — und über den Data Layer fälschbar.
            skin = if (shareSkin) chosen.name else "",
            skinChangedAt = if (shareSkin) prefs.long(KEY_SKIN_CHANGED, 0L) else 0L,
            // Die Kulisse hat keinen Tagespass, sie ist also entweder
            // verdient oder gar nicht ausgewählt — die Prüfung bleibt
            // trotzdem stehen, damit ein wiederhergestelltes Backup keine
            // ungedeckte Wahl auf die Uhr trägt.
            scene = if (sceneShared) selectedScene.name else "",
            sceneChangedAt = if (sceneShared) prefs.long(KEY_SCENE_CHANGED, 0L) else 0L,
            // Dieselbe Prüfung für das Ton-Set: Die Uhr leitet ihre
            // Freischaltungen selbst aus den Ständen ab und würde ein
            // ungedecktes Set ohnehin abweisen.
            sound = if (soundShared) selectedSound.name else "",
            soundChangedAt = if (soundShared) prefs.long(KEY_SOUND_CHANGED, 0L) else 0L,
            // == AP-13 welten ==
            // Die Besitz-Menge wandert mit und wird drüben vereinigt: So
            // verliert auch die Uhr oder ein zweites Gerät keine Welt.
            ownedScenes = currentStats.ownedScenes,
            // == /AP-13 ==
            // Die Uhr erledigt keine Aufgaben, bekommt die Zahl aber, damit
            // sie die Aufgaben-Skins als verdient erkennt.
            missionsDone = missionsDone,
            jokersEarned = jokersEarned,
            jokerDays = jokerDays,
            dailyLog = dailyLog,
            totalPerfects = totalPerfects,
            totalBlindHits = totalBlindHits,
            dailyRuns = dailyRuns,
            trail = if (trailShared) selectedTrail.name else "",
            trailChangedAt = if (trailShared) prefs.long(KEY_TRAIL_CHANGED, 0L) else 0L,
            leaderboardName = leaderboardName,
            leaderboardNameChangedAt = if (leaderboardName.isNotBlank()) prefs.long(KEY_LB_NAME_CHANGED, 0L) else 0L
        )
    }

    /**
     * Übernimmt einen zusammengeführten Stand und meldet, ob sich dabei
     * lokal etwas geändert hat. Genau diese Rückmeldung bremst den
     * Abgleich: Nur wer wirklich dazugelernt hat, antwortet der
     * Gegenseite — sonst würden sich beide Geräte endlos gegenseitig
     * bestätigen.
     *
     * Skin, Kulisse und Ton-Set werden nur übernommen, wenn sie hier auch
     * spielbar sind: Die Uhr kennt ihre eigenen Freischaltungen, und eine
     * dort erspielte Wahl wäre am Telefon sonst plötzlich aktiv, ohne
     * verdient zu sein. Wird nichts übernommen, bleibt auch der
     * Zeitstempel stehen — die Wahl der Gegenseite darf beim nächsten
     * Abgleich erneut anklopfen (siehe die Blöcke unten).
     */
    fun applySync(state: SyncState): Boolean {
        val before = syncState()
        if (before == state) return false
        var changed = false
        val mergedDaily = before.mergedWith(state)
        val merged = mergedStats(state, before, mergedDaily)
        prefs.edit {
            if (state.bestScore > before.bestScore) {
                putInt(KEY_BEST, state.bestScore)
                changed = true
            }
            if (state.runCount > before.runCount) {
                putInt(KEY_RUNS, state.runCount)
                changed = true
            }
            if (state.bestPerfectStreak > before.bestPerfectStreak) {
                putInt(KEY_BEST_PERFECT, state.bestPerfectStreak)
                changed = true
            }
            // Zahlen wachsen nur, Masken werden verodert — dieselbe Regel wie
            // in SyncState.mergedWith. Ein Monat oder ein Saison-Skin, den nur
            // die Uhr gesehen hat, darf hier nicht verlorengehen.
            if (state.totalScore > before.totalScore) {
                putInt(KEY_TOTAL_SCORE, state.totalScore)
                changed = true
            }
            if (state.daysPlayed > before.daysPlayed) {
                putInt(KEY_DAYS_PLAYED, state.daysPlayed)
                changed = true
            }
            if (state.lastPlayedDay > before.lastPlayedDay) {
                putLong(KEY_LAST_PLAYED_DAY, state.lastPlayedDay)
                changed = true
            }
            val months = before.monthsPlayed or state.monthsPlayed
            if (months != before.monthsPlayed) {
                putInt(KEY_MONTHS_PLAYED, months)
                changed = true
            }
            // Aus dem Zusammengeführten, nicht aus den beiden Masken: Erst
            // die Tage beider Geräte zusammen können den Skin verdienen.
            if (mergedDaily.seasonEarned != before.seasonEarned) {
                putInt(KEY_SEASON_EARNED, mergedDaily.seasonEarned)
                changed = true
            }
            if (mergedDaily.season != before.season) {
                putSeasonProgress(mergedDaily.season)
                changed = true
            }
            if (state.missionsDone > before.missionsDone) {
                putInt(KEY_MISSIONS_DONE, state.missionsDone)
                changed = true
            }
            if (state.totalPerfects > before.totalPerfects) {
                putInt(KEY_TOTAL_PERFECTS, state.totalPerfects)
                changed = true
            }
            if (state.totalBlindHits > before.totalBlindHits) {
                putInt(KEY_TOTAL_BLIND_HITS, state.totalBlindHits)
                changed = true
            }
            if (state.dailyRuns > before.dailyRuns) {
                putInt(KEY_DAILY_RUNS, state.dailyRuns)
                changed = true
            }
            // Im selben Schreibblock wie Tag und Serie: Eine Serie, die ein
            // Joker der Uhr gerettet hat, darf hier nie ohne dessen Tag stehen.
            if (mergedDaily.jokersEarned != before.jokersEarned ||
                mergedDaily.jokerDays != before.jokerDays
            ) {
                putJokers(mergedDaily.jokersEarned, mergedDaily.jokerDays)
                changed = true
            }
            if (mergedDaily.dailyDay != before.dailyDay ||
                mergedDaily.dailyBest != before.dailyBest ||
                mergedDaily.dailyStreak != before.dailyStreak
            ) {
                putLong(KEY_DAILY_DAY, mergedDaily.dailyDay)
                putInt(KEY_DAILY_BEST, mergedDaily.dailyBest)
                putInt(KEY_DAILY_STREAK, mergedDaily.dailyStreak)
                changed = true
            }
            if (mergedDaily.dailyLog != before.dailyLog) {
                putString(KEY_DAILY_LOG, mergedDaily.dailyLog.encode())
                changed = true
            }
            // Der Bestwert steht bewusst außerhalb dieses Blocks: Die aktuelle
            // Serie darf beim Abgleich auch kleiner werden (eine Lücke reißt
            // sie), der Bestwert nie. Verglichen wird mit dem ROHEN Wert, nicht
            // mit dem aus syncState(): Ein Bestand ohne den Schlüssel leiht
            // sich seinen Bestwert von der laufenden Serie — genau die wird
            // hier gerade womöglich kleiner geschrieben.
            val bestDaily = maxOf(mergedDaily.bestDailyStreak, before.bestDailyStreak)
            if (bestDaily > prefs.int(KEY_BEST_DAILY_STREAK, 0)) {
                putInt(KEY_BEST_DAILY_STREAK, bestDaily)
                changed = true
            }
            // Bewusst gegen den ROHEN Zeitstempel geprüft, nicht gegen den aus
            // syncState(): Wer sich gerade einen Tagespass-Skin ausgesucht
            // hat, teilt diese Wahl zwar nicht mit, soll sie aber auch nicht
            // von einer älteren Wahl der Uhr weggerissen bekommen.
            if (state.skin.isNotBlank() && state.skinChangedAt > prefs.long(KEY_SKIN_CHANGED, 0L)) {
                val incoming = SkinId.entries.firstOrNull { it.name == state.skin }
                // stats() liest die Werte, die gerade erst geschrieben werden —
                // deshalb hier mit den zusammengeführten Zahlen prüfen.
                if (incoming != null && SkinPaint.isUnlocked(incoming, merged)) {
                    putString(KEY_SKIN, incoming.name)
                    putLong(KEY_SKIN_CHANGED, state.skinChangedAt)
                    changed = true
                }
                // Sonst bleibt der Zeitstempel bewusst stehen — dieselbe Regel
                // wie auf der Uhr (WearGameController.applySync): Ein
                // Gönner-Skin, von dessen Kauf dieses Gerät noch nichts weiß,
                // soll beim nächsten Abgleich erneut ankommen. Mit
                // fortgeschriebenem Zeitstempel wäre die Wahl der Gegenseite
                // für immer verschluckt — nach einer Neuinstallation hat das
                // Telefon die Uhr-Wahl genau so dauerhaft geschluckt.
            }
            // Dieselbe Regel für die Kulisse: Die neuere Wahl gewinnt, aber
            // nur, wenn sie hier auch verdient ist — verdient bleibt verdient.
            // Und wie beim Skin bleibt der Zeitstempel stehen, solange nichts
            // übernommen wurde.
            if (state.scene.isNotBlank() && state.sceneChangedAt > prefs.long(KEY_SCENE_CHANGED, 0L)) {
                val incoming = SceneId.entries.firstOrNull { it.name == state.scene }
                if (incoming != null && ScenePaint.isUnlocked(incoming, merged)) {
                    putString(KEY_SCENE, incoming.name)
                    putLong(KEY_SCENE_CHANGED, state.sceneChangedAt)
                    changed = true
                }
            }
            // Und dieselbe für das Ton-Set.
            if (state.sound.isNotBlank() && state.soundChangedAt > prefs.long(KEY_SOUND_CHANGED, 0L)) {
                val incoming = SoundSetId.entries.firstOrNull { it.name == state.sound }
                if (incoming != null && SoundBank.isUnlocked(incoming, merged)) {
                    putString(KEY_SOUND, incoming.name)
                    putLong(KEY_SOUND_CHANGED, state.soundChangedAt)
                    changed = true
                }
            }
            if (state.trail.isNotBlank() && state.trailChangedAt > prefs.long(KEY_TRAIL_CHANGED, 0L)) {
                val incoming = TrailId.entries.firstOrNull { it.name == state.trail }
                if (incoming != null && TrailPaint.isUnlocked(incoming, merged)) {
                    putString(KEY_TRAIL, incoming.name)
                    putLong(KEY_TRAIL_CHANGED, state.trailChangedAt)
                    changed = true
                }
            }
            if (state.leaderboardName.isNotBlank() && state.leaderboardNameChangedAt > prefs.long(KEY_LB_NAME_CHANGED, 0L)) {
                putString(KEY_LB_NAME, state.leaderboardName)
                putLong(KEY_LB_NAME_CHANGED, state.leaderboardNameChangedAt)
                changed = true
            }
            // == AP-13 welten ==
            // Die Besitz-Menge wird vereinigt (wie in SyncState.mergedWith),
            // dazu kommt, was die zusammengeführten Zahlen hergeben. Gegen den
            // ROHEN Stand geprüft: Nur wer wirklich dazulernt, schreibt.
            val scenes = before.ownedScenes + state.ownedScenes +
                ScenePaint.unlockedNames(merged)
            if (scenes != ownedScenes) {
                putString(KEY_OWNED_SCENES, encodeScenes(scenes))
                changed = true
            }
            // == /AP-13 ==
        }
        if (!changed) return false
        // Erst ganz am Ende, wenn alles geschrieben ist: Wer auf den
        // Zähler hört, liest gleich darauf die Werte — und soll dabei den
        // vollständigen Stand sehen, nicht einen halben.
        syncRevision++
        return true
    }

    /**
     * Der Stand, wie er nach dem Zusammenführen aussieht. [stats] taugt
     * hier nicht: Es liest die Werte aus den Preferences, die gerade erst
     * geschrieben werden — Skin- und Kulissen-Prüfung liefen sonst gegen
     * den alten Stand und lehnten eine soeben verdiente Wahl ab.
     */
    private fun mergedStats(state: SyncState, before: SyncState, merged: SyncState) = SkinStats(
        bestScore = maxOf(state.bestScore, before.bestScore),
        bestPerfectStreak = maxOf(state.bestPerfectStreak, before.bestPerfectStreak),
        bestDailyStreak = maxOf(state.bestDailyStreak, before.bestDailyStreak, merged.bestDailyStreak),
        runCount = maxOf(state.runCount, before.runCount),
        totalScore = maxOf(state.totalScore, before.totalScore),
        daysPlayed = maxOf(state.daysPlayed, before.daysPlayed),
        monthsPlayed = (state.monthsPlayed or before.monthsPlayed).countOneBits(),
        seasonEarned = merged.seasonEarned,
        // Der Kauf steht nicht im Austauschformat, also gilt hier der
        // lokale Spiegel — sonst fiele ein Gönner-Skin beim Abgleich
        // stumm auf KLASSIK zurück.
        patronOwned = patronOwned,
        // == AP-13 welten ==
        ownedScenes = before.ownedScenes + state.ownedScenes,
        // == /AP-13 ==
        missionsDone = maxOf(state.missionsDone, before.missionsDone),
        totalPerfects = maxOf(state.totalPerfects, before.totalPerfects),
        totalBlindHits = maxOf(state.totalBlindHits, before.totalBlindHits),
        dailyRuns = maxOf(state.dailyRuns, before.dailyRuns)
    )

    // == AP-15 sammlung ==

    // ===== Sammlung: schon angesehen (NEU-Markierung) =====

    /**
     * Die schon angesehenen Kacheln der Sammlung (siehe [CollectionSeen]).
     * Rein lokal, nicht im [SyncState].
     *
     * Die zweite Migration nach der Besitz-Menge der Welten (AP-13): Beim
     * ersten Lesen gibt es den Schlüssel noch nicht, dann gilt alles
     * Offene als gesehen — außer dem, was erst die Welten-Leiter geöffnet
     * hat (CollectionSeen.migrated). Die alten Schwellen fragt sie an den
     * rohen Zahlen, genau wie die Übernahme der Besitz-Menge.
     */
    val collectionSeen: Set<String>
        get() {
            prefs.string(KEY_COLLECTION_SEEN)?.let { return CollectionSeen.decode(it) }
            val legacy = ScenePaint.legacyUnlockedNames(sceneAxes(emptySet())).toSet()
            val seen = CollectionSeen.migrated(stats(), legacy)
            prefs.edit { putString(KEY_COLLECTION_SEEN, CollectionSeen.encode(seen)) }
            return seen
        }

    /** Was in der Sammlung gerade NEU ist (offen, noch nicht angesehen). */
    fun collectionNew(): Set<String> = CollectionSeen.newKeys(stats(), collectionSeen)

    /**
     * Merkt sich angesehene Kacheln. Angehängt an den gespeicherten Stand,
     * nicht aus den Aufzählungen neu gebaut: Ein Schlüssel aus einer
     * neueren Version überlebt so das Schreiben.
     */
    fun markCollectionSeen(keys: Collection<String>) {
        val known = collectionSeen
        if (known.containsAll(keys)) return
        prefs.edit { putString(KEY_COLLECTION_SEEN, CollectionSeen.encode(known + keys)) }
    }
    // == /AP-15 ==

    private companion object {
        const val PREFS_NAME = "punkt_scores"
        const val KEY_BEST = "best_score_timing"
        const val KEY_RUNS = "run_count_timing"
        const val KEY_MUTED = "sound_muted"
        const val KEY_VIBRATION = "vibration_on"
        const val KEY_REMINDER = "daily_reminder"
        const val KEY_BEST_PERFECT = "best_perfect_streak"
        const val KEY_SKIN = "selected_skin"
        const val KEY_SCENE = "selected_scene"
        const val KEY_SCENE_CHANGED = "scene_changed_at"
        const val KEY_SOUND = "selected_sound"
        const val KEY_SOUND_CHANGED = "sound_changed_at"
        const val KEY_CARD_FRAME = "selected_card_frame"
        const val KEY_TRAIL = "selected_trail"
        const val KEY_TRAIL_CHANGED = "trail_changed_at"
        const val KEY_TRAIL_PASS_TRAIL = "trail_pass_trail"
        const val KEY_TRAIL_PASS_DAY = "trail_pass_day"
        const val KEY_EPITHET = "selected_epithet"
        const val KEY_LB_NAME = "leaderboard_name"
        const val KEY_LB_NAME_CHANGED = "leaderboard_name_changed_at"
        const val KEY_LB_CONSENT = "leaderboard_consent"
        const val KEY_LB_DELETE_PENDING = "leaderboard_delete_pending"
        const val KEY_LB_DAYS = "leaderboard_days"
        const val KEY_LB_SENT_BEST = "leaderboard_sent_best"
        const val KEY_LB_SENT_DAY = "leaderboard_sent_day"
        const val KEY_LB_SENT_DAILY = "leaderboard_sent_daily"
        const val KEY_LB_UID = "leaderboard_uid"
        const val KEY_LB_REFRESH_TOKEN = "leaderboard_refresh_token"
        const val KEY_LB_ID_TOKEN = "leaderboard_id_token"
        const val KEY_LB_TOKEN_EXPIRY = "leaderboard_token_expiry"
        const val KEY_TOTAL_PERFECTS = "total_perfects"
        const val KEY_TOTAL_BLIND_HITS = "total_blind_hits"
        const val KEY_DAILY_RUNS = "daily_runs"
        const val KEY_ADS_REMOVED = "ads_removed"
        const val KEY_DAILY_BEST = "daily_best"
        const val KEY_DAILY_DAY = "daily_day"
        const val KEY_DAILY_STREAK = "daily_streak"
        // Die gespielten Daily-Tage ("20001:5,20002:6"), siehe DailyLog.
        const val KEY_DAILY_LOG = "daily_log"
        // Der Bestwert der Daily-Serie (ab v2.23). Bestände ohne diesen
        // Schlüssel starten mit der laufenden Serie, siehe bestDailyStreak.
        const val KEY_BEST_DAILY_STREAK = "best_daily_streak"
        const val KEY_SKIN_CHANGED = "skin_changed_at"
        const val KEY_SKIN_PASS_SKIN = "skin_pass_skin"
        const val KEY_SKIN_PASS_DAY = "skin_pass_day"
        const val KEY_SCENE_PASS_SCENE = "scene_pass_scene"
        const val KEY_SCENE_PASS_DAY = "scene_pass_day"
        const val KEY_SOUND_PASS_SOUND = "sound_pass_sound"
        const val KEY_SOUND_PASS_DAY = "sound_pass_day"
        const val KEY_EARLY_RUNS = "early_funnel_runs"
        const val KEY_EARLY_BEST = "early_funnel_best"
        const val KEY_EARLY_CAUSES = "early_funnel_causes"
        const val KEY_EARLY_FUNNEL_SENT = "early_funnel_sent"
        const val EARLY_FUNNEL_MAX_RUNS = 5
        const val KEY_TOTAL_SCORE = "total_score"
        const val KEY_DAYS_PLAYED = "days_played"
        const val KEY_LAST_PLAYED_DAY = "last_played_day"

        /** Was nicht zur Uhr passt und wartet (siehe ClockParking). */
        const val KEY_CLOCK_PARKING = "clock_parking"
        const val KEY_MONTHS_PLAYED = "months_played"
        // Fenster, Tagesmaske und Altbestand der laufenden Saison (siehe
        // SeasonProgress); nur KEY_SEASON_EARNED überlebt den Monat.
        const val KEY_SEASON_WINDOW = "season_window"
        // == AP-22 start ==
        /** Die DAILY-Karte wurde gezeigt (lokal, nicht im Abgleich). */
        const val KEY_DAILY_INTRO_SEEN = "daily_intro_seen"
        // == /AP-22 ==
        const val KEY_SEASON_MASK = "season_mask"
        const val KEY_SEASON_LEGACY = "season_legacy"
        // Nur noch gelesen, für Bestände ohne Tagesmaske.
        const val KEY_SEASON_DAYS = "season_days"
        const val KEY_SEASON_LAST_DAY = "season_last_day"
        const val KEY_SEASON_EARNED = "season_earned"
        // == AP-13 welten ==
        // Welten im Besitz als Namensliste ("STADT,WIESE"), siehe ownedScenes.
        const val KEY_OWNED_SCENES = "owned_scenes"
        // Versionsmerker der einmaligen Übernahme nach den alten Schwellen.
        const val KEY_OWNED_SCENES_VERSION = "owned_scenes_version"
        const val OWNED_SCENES_VERSION = 1
        // == /AP-13 ==
        const val KEY_PATRON = "patron_owned"
        // == AP-15 sammlung ==
        // Die schon angesehenen Kacheln der Sammlung ("SCENE:WUESTE,SKIN:MINZE"),
        // siehe CollectionSeen. Lokal, nicht im Sync.
        const val KEY_COLLECTION_SEEN = "collection_seen"
        // == /AP-15 ==
        // Die schon erklaerten Twists als Namensliste ("FAKE,CHAIN"),
        // siehe TwistLessons. Rein lokal — kein Fortschritt, nur Didaktik.
        const val KEY_TWISTS_EXPLAINED = "twists_explained"
        // == AP-11 todesursache ==
        // Ob „BOMBE = NIE TIPPEN“ schon einmal kam. Lokal, nicht im Sync.
        const val KEY_BOMB_LESSON_SEEN = "bomb_lesson_seen"
        // == /AP-11 ==

        // ===== ab v2.36: Aufgaben, Joker, Erinnerungs-Frage, Statistik =====
        // Erledigte Aufgaben insgesamt — im Abgleich (Aufgaben-Skins).
        const val KEY_MISSIONS_DONE = "missions_done"
        // Der Aufgaben-Stand des laufenden Tages: Tag, Stufe, "a,b,c".
        const val KEY_MISSION_DAY = "mission_day"
        const val KEY_MISSION_TIER = "mission_tier"
        const val KEY_MISSION_PROGRESS = "mission_progress"
        // Serien-Joker: je verdient und überbrückte Tage ("20001,20005"),
        // beides im Abgleich. Der Vorrat ergibt sich daraus.
        const val KEY_JOKERS_EARNED = "jokers_earned"
        const val KEY_JOKER_DAYS = "joker_days"
        // Der Vorrat alter Bestände. Nur noch gelesen, siehe jokersEarned.
        const val KEY_STREAK_JOKERS = "streak_jokers"
        // Tag, an dem das Rettungs-Angebot ausgeschlagen wurde.
        const val KEY_RESCUE_DECLINED_DAY = "rescue_declined_day"
        // Wurde nach der Erinnerung gefragt? Lokal.
        const val KEY_REMINDER_ASKED = "reminder_asked"
        // Einwilligung in die Nutzungsstatistik: 0 unbekannt, 1 ja, 2 nein.
        const val KEY_ANALYTICS_CONSENT = "analytics_consent"
        const val CONSENT_UNKNOWN = 0
        const val CONSENT_YES = 1
        const val CONSENT_NO = 2
    }
}

internal fun monotonicSelectionTimestamp(nowMillis: Long, previousStamp: Long): Long {
    val floor = nowMillis.coerceAtLeast(1L)
    val next = if (previousStamp >= Long.MAX_VALUE) Long.MAX_VALUE else previousStamp.coerceAtLeast(0L) + 1L
    return maxOf(floor, next)
}
