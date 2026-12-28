package de.robinrehbein.punkt.sync

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMap
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import de.robinrehbein.punkt.game.DailyLog
import de.robinrehbein.punkt.game.DailyStand
import de.robinrehbein.punkt.game.SeasonProgress
import de.robinrehbein.punkt.game.SyncState
import java.time.LocalDate

/**
 * Gleicht den Spielstand zwischen Telefon und Uhr ab.
 *
 * Grundgedanke: Es gibt keine Haupt- und keine Nebenrolle. Jedes Gerät
 * legt seinen eigenen Stand in den Data Layer, hört auf den der anderen
 * Seite und führt beides mit [SyncState.mergedWith] zusammen. Weil das
 * Zusammenführen kommutativ und idempotent ist, landen beide Seiten
 * zwangsläufig beim selben Ergebnis — egal, wer zuerst da war und wie oft
 * dieselbe Nachricht ankommt.
 *
 * Bewusst ohne WearableListenerService: Der Abgleich läuft nur, während
 * eine der beiden Apps offen ist. Für ein Spiel reicht das, denn beim
 * Öffnen wird der zuletzt abgelegte Stand der Gegenseite ohnehin gelesen
 * ([pullAndPublish]) — der Data Layer hält ihn vor, auch wenn die andere
 * App längst geschlossen ist. Ein Hintergrunddienst würde dafür in beiden
 * Modulen Manifest-Einträge und einen eigenen Lebenszyklus brauchen,
 * ohne dass der Spieler etwas davon hätte.
 *
 * @param read  liefert den aktuellen lokalen Stand
 * @param write übernimmt den zusammengeführten Stand lokal; gibt zurück,
 *              ob sich dabei tatsächlich etwas geändert hat
 */
class StatsSync(
    context: Context,
    private val read: () -> SyncState,
    private val write: (SyncState) -> Boolean
) {

    private val appContext = context.applicationContext

    private val dataClient: DataClient? by lazy {
        try {
            Wearable.getDataClient(appContext)
        } catch (t: Throwable) {
            Log.i(TAG, "Wearable DataClient nicht verfügbar: ${t.message}")
            null
        }
    }

    /**
     * Zuletzt selbst veröffentlichter Stand. Der Data Layer verwirft
     * zwar inhaltsgleiche Schreibvorgänge von sich aus, aber jeder
     * Aufruf kostet trotzdem einen Rundlauf — und ohne diese Bremse
     * würde jede empfangene Nachricht eine Antwort auslösen, die die
     * Gegenseite wieder antworten ließe.
     */
    @Volatile
    private var active = false

    private var lastPublished: SyncState? = null

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private fun runOnMain(block: () -> Unit) {
        val looper = Looper.getMainLooper()
        if (looper == null || Looper.myLooper() == looper) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private val listener = DataClient.OnDataChangedListener { events ->
        onDataChanged(events)
    }

    /** Ab jetzt auf Änderungen der Gegenseite hören. */
    fun start() {
        val client = dataClient ?: return
        if (active) {
            pullAndPublish()
            return
        }
        try {
            client.addListener(listener)
            active = true
        } catch (t: Throwable) {
            Log.i(TAG, "Listener konnte nicht registriert werden: ${t.message}")
            return
        }
        pullAndPublish()
    }

    /** Beim Pausieren der App aufräumen — sonst bleibt der Listener hängen. */
    fun stop() {
        val client = dataClient ?: return
        if (!active) return
        active = false
        try {
            client.removeListener(listener)
        } catch (t: Throwable) {
            Log.i(TAG, "Listener konnte nicht entfernt werden: ${t.message}")
        }
    }

    /**
     * Einmal beide Richtungen: erst holen, was schon im Data Layer liegt
     * (auch von einer längst geschlossenen Gegenseite), dann den eigenen
     * — jetzt zusammengeführten — Stand hinterlegen.
     */
    fun pullAndPublish() {
        if (!shouldPullSync(active)) return
        val client = dataClient ?: return
        try {
            client.dataItems.addOnSuccessListener { buffer ->
                val incoming = ArrayList<SyncState>()
                try {
                    if (!active) return@addOnSuccessListener
                    for (item in buffer) {
                        if (item.uri.path != PATH) continue
                        val state = try {
                            DataMapItem.fromDataItem(item).dataMap.toState()
                        } catch (t: Throwable) {
                            Log.w(TAG, "Überspringe fehlerhaftes DataItem", t)
                            continue
                        }
                        incoming.add(state)
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "Lesen des Data Layer fehlgeschlagen", t)
                } finally {
                    buffer.release()
                }
                runOnMain {
                    if (!active) return@runOnMain
                    val merged = mergeIncomingStates(read(), incoming)
                    write(merged)
                    if (active) publish()
                }
            }.addOnFailureListener { t ->
                // Kein Play-Dienst, keine gekoppelte Uhr, keine Berechtigung:
                // Der Abgleich ist eine Zugabe, das Spiel läuft ohne ihn
                // vollständig weiter.
                Log.i(TAG, "Kein Data Layer verfügbar — Abgleich bleibt aus: ${t.message}")
            }
        } catch (t: Throwable) {
            Log.i(TAG, "Data Layer nicht erreichbar — Abgleich bleibt aus: ${t.message}")
        }
    }

    /**
     * Den eigenen Stand veröffentlichen. Nach jedem Lauf und jeder
     * Skin-Wahl aufzurufen — der Aufruf ist billig, solange sich nichts
     * geändert hat.
     */
    fun publish() {
        val client = dataClient ?: return
        val state = read()
        if (state == lastPublished) return
        lastPublished = state
        try {
            val request = PutDataMapRequest.create(PATH).apply {
                dataMap.putState(state)
                // Ohne das darf Play die Übertragung bis zu 30 Minuten
                // sammeln. Wer am Telefon gerade die Daily gespielt hat und
                // zur Uhr greift, soll die Serie dort schon vorfinden.
                // Geschrieben wird nur bei echter Änderung (siehe oben),
                // der Akku merkt davon also wenig.
                setUrgent()
            }
            client.putDataItem(request.asPutDataRequest())
                .addOnFailureListener { t ->
                    runOnMain { if (lastPublished == state) lastPublished = null }
                    Log.w(TAG, "Senden fehlgeschlagen", t)
                }
                .addOnCanceledListener {
                    runOnMain { if (lastPublished == state) lastPublished = null }
                }
        } catch (t: Throwable) {
            if (lastPublished == state) lastPublished = null
            Log.w(TAG, "Senden nicht möglich", t)
        }
    }

    private fun onDataChanged(events: DataEventBuffer) {
        val incoming = ArrayList<SyncState>()
        try {
            if (!active) return
            for (event in events) {
                if (event.type != DataEvent.TYPE_CHANGED) continue
                if (event.dataItem.uri.path != PATH) continue
                val state = try {
                    DataMapItem.fromDataItem(event.dataItem).dataMap.toState()
                } catch (t: Throwable) {
                    Log.w(TAG, "Überspringe fehlerhaftes DataEvent", t)
                    continue
                }
                incoming.add(state)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Empfang fehlgeschlagen", t)
        } finally {
            events.release()
        }
        if (incoming.isEmpty()) return
        runOnMain {
            if (!active) return@runOnMain
            val merged = mergeIncomingStates(read(), incoming)
            // Nur antworten, wenn der eigene Stand dabei tatsächlich
            // gewachsen ist. Sonst schaukeln sich zwei Geräte gegenseitig
            // hoch, ohne dass sich je etwas ändert.
            if (write(merged) && active) publish()
        }
    }

    // internal statt private, damit der Test das Austauschformat selbst prüft.
    internal companion object {
        const val TAG = "StatsSync"

        /**
         * Jedes Gerät schreibt unter diesen Pfad. Das kollidiert nicht:
         * Der Data Layer hängt die Knoten-ID des Absenders an die URI, es
         * gibt also pro Gerät einen eigenen Eintrag.
         */
        const val PATH = "/dottie/stats"

        const val KEY_BEST = "best_score"
        const val KEY_RUNS = "run_count"
        const val KEY_BEST_PERFECT = "best_perfect"
        const val KEY_DAILY_DAY = "daily_day"
        const val KEY_DAILY_BEST = "daily_best"
        const val KEY_DAILY_STREAK = "daily_streak"
        const val KEY_SKIN = "skin"
        const val KEY_SKIN_CHANGED = "skin_changed_at"

        // Ausdauer-Achsen und Saison-Maske (ab v2.20). Fehlen sie in einer
        // Nachricht, weil die Gegenseite noch die alte App fährt, greifen
        // die Standardwerte — und das Zusammenführen nimmt ohnehin den
        // größeren Wert bzw. die vereinigte Maske.
        const val KEY_TOTAL_SCORE = "total_score"
        const val KEY_DAYS_PLAYED = "days_played"
        const val KEY_LAST_PLAYED_DAY = "last_played_day"
        const val KEY_MONTHS_PLAYED = "months_played"
        const val KEY_SEASON_EARNED = "season_earned"

        // Kulissen-Wahl (ab v2.21). Wie der Skin eine Entscheidung: Fehlt
        // sie in einer Nachricht, weil die Gegenseite eine ältere App
        // fährt, bleibt der Zeitstempel 0 — dann gewinnt die lokale Wahl.
        const val KEY_SCENE = "scene"
        const val KEY_SCENE_CHANGED = "scene_changed_at"

        /**
         * Bestwert der Daily-Serie (ab v2.23). Er steht als eigenes Feld
         * im Austausch, weil die aktuelle Serie ihn nicht ersetzen kann:
         * Sie fällt nach einer Lücke auf 1 zurück, und ein auf der Uhr
         * verdienter AURORA bliebe am Telefon sonst für immer gesperrt.
         * Fehlt der Schlüssel, weil die Gegenseite eine ältere App fährt,
         * tritt deren laufende Serie als Untergrenze ein — mehr weiß man
         * von ihr nicht, weniger darf man ihr nicht zutrauen.
         */
        const val KEY_BEST_DAILY_STREAK = "best_daily_streak"

        // Ton-Set-Wahl (ab v2.23), nach derselben Regel: Fehlt sie in
        // einer Nachricht, bleibt der Zeitstempel 0 und die lokale Wahl
        // gewinnt — eine ältere App darf keinen Klang zurückdrehen.
        const val KEY_SOUND = "sound"
        const val KEY_SOUND_CHANGED = "sound_changed_at"

        /**
         * Welten im Besitz (Bestandsschutz der Welten-Leiter) als
         * Namensliste. Fehlt der Schlüssel, weil die Gegenseite eine
         * ältere App fährt, bleibt die Menge leer — das Zusammenführen
         * vereinigt ohnehin, verloren geht dadurch nichts.
         */
        const val KEY_OWNED_SCENES = "owned_scenes"

        /**
         * Erledigte Tagesaufgaben (ab v2.36). Eine ältere Gegenseite
         * schickt das Feld nicht — dann 0, und das Maximum im
         * Zusammenführen nimmt ohnehin den eigenen Wert.
         */
        const val KEY_MISSIONS_DONE = "missions_done"

        /**
         * Serien-Joker: je verdiente Joker und die überbrückten Tage. Eine
         * ältere Gegenseite schickt beides nicht — dann 0 und leer, und
         * Maximum und Vereinigung lassen den eigenen Stand stehen.
         */
        const val KEY_JOKER_EARNED = "joker_earned"
        const val KEY_JOKER_DAYS = "joker_days"

        /**
         * Die gespielten Daily-Tage samt Serie als Text (siehe [DailyLog]).
         * Eine ältere Gegenseite schickt nichts — dann ist das Logbuch
         * leer, und es gilt die vorsichtigere Regel aus Tag und Serie.
         */
        const val KEY_DAILY_LOG = "daily_log"

        /**
         * Laufendes Saison-Fenster, seine Tagesmaske und der Altbestand
         * (siehe [SeasonProgress]). Eine ältere Gegenseite schickt nichts
         * davon — dann ist es leer, und jedes eigene Fenster gewinnt.
         */
        const val KEY_SEASON_WINDOW = "season_window"
        const val KEY_SEASON_MASK = "season_mask"
        const val KEY_SEASON_LEGACY = "season_legacy"

        // Neue Lebenszeit-Achsen, Schweif-Wahl und Ranglisten-Spitzname (ab v2.44).
        const val KEY_TOTAL_PERFECTS = "total_perfects"
        const val KEY_TOTAL_BLIND_HITS = "total_blind_hits"
        const val KEY_DAILY_RUNS = "daily_runs"
        const val KEY_TRAIL = "trail"
        const val KEY_TRAIL_CHANGED = "trail_changed_at"
        const val KEY_LEADERBOARD_NAME = "leaderboard_name"
        const val KEY_LEADERBOARD_NAME_CHANGED = "leaderboard_name_changed_at"

        fun DataMap.putState(s: SyncState) {
            putInt(KEY_BEST, s.bestScore)
            putInt(KEY_RUNS, s.runCount)
            putInt(KEY_BEST_PERFECT, s.bestPerfectStreak)
            putLong(KEY_DAILY_DAY, s.dailyDay)
            putInt(KEY_DAILY_BEST, s.dailyBest)
            putInt(KEY_DAILY_STREAK, s.dailyStreak)
            putInt(KEY_BEST_DAILY_STREAK, s.bestDailyStreak)
            putInt(KEY_TOTAL_SCORE, s.totalScore)
            putInt(KEY_DAYS_PLAYED, s.daysPlayed)
            putLong(KEY_LAST_PLAYED_DAY, s.lastPlayedDay)
            putInt(KEY_MONTHS_PLAYED, s.monthsPlayed)
            putInt(KEY_SEASON_EARNED, s.seasonEarned)
            putInt(KEY_SEASON_WINDOW, s.season.window)
            putInt(KEY_SEASON_MASK, s.season.dayMask)
            putIntegerArrayList(KEY_SEASON_LEGACY, ArrayList(s.season.legacy.sorted()))
            putString(KEY_SKIN, s.skin)
            putLong(KEY_SKIN_CHANGED, s.skinChangedAt)
            putString(KEY_SCENE, s.scene)
            putLong(KEY_SCENE_CHANGED, s.sceneChangedAt)
            putString(KEY_SOUND, s.sound)
            putLong(KEY_SOUND_CHANGED, s.soundChangedAt)
            putStringArrayList(KEY_OWNED_SCENES, ArrayList(s.ownedScenes.sorted()))
            putInt(KEY_MISSIONS_DONE, s.missionsDone)
            putInt(KEY_JOKER_EARNED, s.jokersEarned)
            putLongArray(KEY_JOKER_DAYS, s.jokerDays.sorted().toLongArray())
            putString(KEY_DAILY_LOG, s.dailyLog.encode())
            putInt(KEY_TOTAL_PERFECTS, s.totalPerfects)
            putInt(KEY_TOTAL_BLIND_HITS, s.totalBlindHits)
            putInt(KEY_DAILY_RUNS, s.dailyRuns)
            putString(KEY_TRAIL, s.trail)
            putLong(KEY_TRAIL_CHANGED, s.trailChangedAt)
            putString(KEY_LEADERBOARD_NAME, s.leaderboardName)
            putLong(KEY_LEADERBOARD_NAME_CHANGED, s.leaderboardNameChangedAt)
        }

        fun DataMap.toState() = sanitizeSyncState(
            SyncState(
                bestScore = getInt(KEY_BEST, 0),
                runCount = getInt(KEY_RUNS, 0),
                bestPerfectStreak = getInt(KEY_BEST_PERFECT, 0),
                dailyDay = getLong(KEY_DAILY_DAY, 0L),
                dailyBest = getInt(KEY_DAILY_BEST, 0),
                dailyStreak = getInt(KEY_DAILY_STREAK, 0),
                // Die laufende Serie ist die Untergrenze des Bestwerts: Eine
                // ältere App schickt den Bestwert nicht mit, hat aber
                // offensichtlich mindestens ihre laufende Serie erreicht.
                bestDailyStreak = maxOf(
                    getInt(KEY_BEST_DAILY_STREAK, 0),
                    getInt(KEY_DAILY_STREAK, 0)
                ),
                totalScore = getInt(KEY_TOTAL_SCORE, 0),
                daysPlayed = getInt(KEY_DAYS_PLAYED, 0),
                lastPlayedDay = getLong(KEY_LAST_PLAYED_DAY, 0L),
                monthsPlayed = getInt(KEY_MONTHS_PLAYED, 0),
                seasonEarned = getInt(KEY_SEASON_EARNED, 0),
                season = SeasonProgress(
                    window = getInt(KEY_SEASON_WINDOW, 0),
                    dayMask = getInt(KEY_SEASON_MASK, 0),
                    legacy = getIntegerArrayList(KEY_SEASON_LEGACY)?.toSet() ?: emptySet()
                ),
                skin = getString(KEY_SKIN, ""),
                skinChangedAt = getLong(KEY_SKIN_CHANGED, 0L),
                scene = getString(KEY_SCENE, ""),
                sceneChangedAt = getLong(KEY_SCENE_CHANGED, 0L),
                sound = getString(KEY_SOUND, ""),
                soundChangedAt = getLong(KEY_SOUND_CHANGED, 0L),
                ownedScenes = getStringArrayList(KEY_OWNED_SCENES)?.toSet() ?: emptySet(),
                missionsDone = getInt(KEY_MISSIONS_DONE, 0),
                jokersEarned = getInt(KEY_JOKER_EARNED, 0),
                jokerDays = getLongArray(KEY_JOKER_DAYS)?.toSet() ?: emptySet(),
                dailyLog = DailyLog.decode(getString(KEY_DAILY_LOG, "")),
                totalPerfects = getInt(KEY_TOTAL_PERFECTS, 0),
                totalBlindHits = getInt(KEY_TOTAL_BLIND_HITS, 0),
                dailyRuns = getInt(KEY_DAILY_RUNS, 0),
                trail = getString(KEY_TRAIL, ""),
                trailChangedAt = getLong(KEY_TRAIL_CHANGED, 0L),
                leaderboardName = getString(KEY_LEADERBOARD_NAME, ""),
                leaderboardNameChangedAt = getLong(KEY_LEADERBOARD_NAME_CHANGED, 0L)
            )
        )
    }
}

internal fun sanitizeSyncState(state: SyncState): SyncState {
    val safeDailyStreak = state.dailyStreak.coerceAtLeast(0)
    val safeBestDailyStreak = maxOf(state.bestDailyStreak.coerceAtLeast(0), safeDailyStreak)
    val safeOwnedScenes = state.ownedScenes.mapNotNullTo(LinkedHashSet()) { it.trim().takeIf(String::isNotEmpty) }
    val safeSkin = state.skin.trim()
    val safeScene = state.scene.trim()
    val safeSound = state.sound.trim()
    val safeTrail = state.trail.trim()
    val safeLeaderboardName = state.leaderboardName.trim()
    return state.copy(
        bestScore = state.bestScore.coerceAtLeast(0),
        runCount = state.runCount.coerceAtLeast(0),
        bestPerfectStreak = state.bestPerfectStreak.coerceAtLeast(0),
        dailyDay = state.dailyDay.coerceAtLeast(0L),
        dailyBest = state.dailyBest.coerceAtLeast(0),
        dailyStreak = safeDailyStreak,
        bestDailyStreak = safeBestDailyStreak,
        totalScore = state.totalScore.coerceAtLeast(0),
        daysPlayed = state.daysPlayed.coerceAtLeast(0),
        lastPlayedDay = state.lastPlayedDay.coerceAtLeast(0L),
        monthsPlayed = state.monthsPlayed and 0xFFF,
        seasonEarned = state.seasonEarned.coerceAtLeast(0),
        season = state.season.sanitized(),
        skin = safeSkin,
        skinChangedAt = if (safeSkin.isEmpty()) 0L else state.skinChangedAt.coerceAtLeast(0L),
        scene = safeScene,
        sceneChangedAt = if (safeScene.isEmpty()) 0L else state.sceneChangedAt.coerceAtLeast(0L),
        sound = safeSound,
        soundChangedAt = if (safeSound.isEmpty()) 0L else state.soundChangedAt.coerceAtLeast(0L),
        ownedScenes = safeOwnedScenes,
        missionsDone = state.missionsDone.coerceAtLeast(0),
        jokersEarned = state.jokersEarned.coerceAtLeast(0),
        jokerDays = state.jokerDays.filterTo(LinkedHashSet()) { it > 0L },
        // Kein Eintrag kann nach dem letzten Daily-Tag liegen.
        dailyLog = DailyLog(state.dailyLog.streaks.filter { (day, streak) -> day > 0L && streak > 0 })
            .notAfter(state.dailyDay),
        totalPerfects = state.totalPerfects.coerceAtLeast(0),
        totalBlindHits = state.totalBlindHits.coerceAtLeast(0),
        dailyRuns = state.dailyRuns.coerceAtLeast(0),
        trail = safeTrail,
        trailChangedAt = if (safeTrail.isEmpty()) 0L else state.trailChangedAt.coerceAtLeast(0L),
        leaderboardName = safeLeaderboardName,
        leaderboardNameChangedAt = if (safeLeaderboardName.isEmpty()) 0L else state.leaderboardNameChangedAt.coerceAtLeast(0L)
    )
}

internal fun shouldPullSync(active: Boolean): Boolean = active

/**
 * Nimmt einem empfangenen Stand den Daily-Teil, wenn er aus der Zukunft
 * kommt: Beim Zusammenführen gewinnt der jüngere Tag, ein Gerät mit
 * verstellter Uhr sperrte sonst auf beiden jede Daily, bis der Kalender es
 * eingeholt hat. Alles andere an dem Stand bleibt gültig, auch der
 * Bestwert der Serie — er hängt an keinem Datum.
 *
 * Ein Tag Vorsprung ist erlaubt: Die Geräte können in verschiedenen
 * Zeitzonen stehen. Joker-Tage gelten nach derselben Grenze, sonst
 * kostete ein nie dagewesener Tag dauerhaft einen Joker.
 *
 * Was im Logbuch vor dieser Grenze steht, ist trotzdem gespielt worden:
 * Sein letzter glaubwürdiger Tag tritt an die Stelle des falschen. Der
 * Tagesbest gehörte zum falschen Tag und zählt nicht.
 */
internal fun dropFutureDaily(state: SyncState, today: Long): SyncState {
    val stand = with(state) { DailyStand(dailyDay, dailyBest, dailyStreak, dailyLog, jokerDays) }
        .notAfter(today + 1L)
    return state.copy(
        dailyDay = stand.day,
        dailyBest = stand.best,
        dailyStreak = stand.streak,
        dailyLog = stand.log,
        jokerDays = stand.jokerDays
    )
}

/**
 * Dasselbe für das Saison-Fenster: Das neuere gewinnt, ein Oktober aus dem
 * nächsten Jahr löschte sonst die echten Tage dieses Monats. Auch hier ist
 * ein Tag Vorsprung erlaubt.
 */
internal fun dropFutureSeason(state: SyncState, today: Long): SyncState =
    state.copy(season = state.season.notAfter(today + 1L))

/**
 * Und für den letzten gespielten Tag: Ein Datum aus der Zukunft hielte
 * hier den Zähler der gespielten Tage an. Der Zähler selbst bleibt.
 */
internal fun dropFutureLastPlayed(state: SyncState, today: Long): SyncState =
    if (state.lastPlayedDay <= today + 1L) state else state.copy(lastPlayedDay = 0L)

/** Alles an einem empfangenen Stand, was ein falsches Datum verdirbt. */
private fun dropFuture(state: SyncState, today: Long): SyncState =
    dropFutureLastPlayed(dropFutureSeason(dropFutureDaily(state, today), today), today)

internal fun mergeIncomingStates(
    local: SyncState,
    incoming: List<SyncState>,
    today: Long = LocalDate.now().toEpochDay()
): SyncState {
    var merged = local
    for (i in incoming.indices) {
        merged = merged.mergedWith(dropFuture(incoming[i], today))
    }
    return merged
}
