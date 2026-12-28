package de.robinrehbein.punkt.wear

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.robinrehbein.punkt.game.DailyChallenge
import de.robinrehbein.punkt.game.DeathCause
import de.robinrehbein.punkt.game.GameEventChainNext
import de.robinrehbein.punkt.game.GameEventDied
import de.robinrehbein.punkt.game.GameEventHit
import de.robinrehbein.punkt.game.GameEventNotYet
import de.robinrehbein.punkt.game.GameEventPerfectHit
import de.robinrehbein.punkt.game.GameEventSettled
import de.robinrehbein.punkt.game.GameEventStarted
import de.robinrehbein.punkt.game.GameEventTwistUnlocked
import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.LeaderboardBoard
import de.robinrehbein.punkt.game.LeaderboardEntry
import de.robinrehbein.punkt.game.PublicLeaderboardProtocol
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import de.robinrehbein.punkt.game.SkinPaint
import de.robinrehbein.punkt.game.SoundBank
import de.robinrehbein.punkt.game.SoundSetId
import de.robinrehbein.punkt.game.SyncState
import de.robinrehbein.punkt.game.TimingGame
import de.robinrehbein.punkt.game.TrailId
import de.robinrehbein.punkt.game.TrailPaint
import de.robinrehbein.punkt.game.Twist
import de.robinrehbein.punkt.game.countsWhenPaused
import android.os.Handler
import android.os.Looper
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.Executors

/** SharedPreferences-Datei und -Schlüssel für den lokalen Uhren-Rekord. */
private const val PREFS_NAME = "punkt_wear"
internal const val KEY_BEST = "best"

/** Ton an/aus — gleicher Mechanismus wie der Rekord, gleiche Prefs-Datei. */
private const val KEY_SOUND_MUTED = "sound_muted"

/**
 * Perfekt-Serie, Skin und Daily-Stand — gleiche Key-Namen wie im
 * Phone-Store (ScoreStore.kt), nur eben in der Uhren-Prefs-Datei. Der
 * Daily-Stand der Uhr ist bewusst lokal und unabhängig vom Phone, genau
 * wie der Rekord.
 */
internal const val KEY_BEST_PERFECT = "best_perfect_streak"
private const val KEY_SKIN = "selected_skin"
internal const val KEY_DAILY_BEST = "daily_best"
internal const val KEY_DAILY_DAY = "daily_day"
internal const val KEY_DAILY_STREAK = "daily_streak"

/** Die gespielten Daily-Tage als Text (siehe DailyLog in :core). */
internal const val KEY_DAILY_LOG = "daily_log"

/**
 * Bestwert der Daily-Serie — der Wert, an dem die Freischaltungen hängen
 * (PRISMA, KOI, AURORA, DISCO). [KEY_DAILY_STREAK] taugt dafür nicht: Die
 * laufende Serie fällt nach einer Lücke auf 1 zurück und würde bereits
 * gefeierte Skins wieder zusperren. Verdient bleibt verdient.
 */
internal const val KEY_BEST_DAILY_STREAK = "best_daily_streak"

/** Wann der Skin zuletzt bewusst gewechselt wurde — nur für den Abgleich. */
private const val KEY_SKIN_CHANGED = "skin_changed_at"

/**
 * Gewählte Welt und wann sie gewählt wurde — gleiche Schlüssel wie am
 * Telefon. Gewählt wird auf der Uhr im Welt-Wähler oder am Telefon; der
 * Abgleich trägt die neuere Wahl auf die andere Seite (SyncState).
 */
private const val KEY_SCENE = "selected_scene"
private const val KEY_SCENE_CHANGED = "scene_changed_at"

/**
 * Das gewählte Ton-Set und wann es gewählt wurde. Gewählt wird im
 * Ton-Wähler der Uhr oder am Telefon, die neuere Wahl gewinnt — und die
 * Uhr spielt sie dann auch. Ein Klang, den man am Telefon hört und auf
 * der Uhr nicht, wäre schlechter als gar keine Auswahl.
 */
private const val KEY_SOUND = "selected_sound"
private const val KEY_SOUND_CHANGED = "sound_changed_at"

/**
 * Ausdauer-Zähler. Sie hängen nicht am Können und sind der einzige Weg,
 * auf dem nach dem letzten Rekord noch Skins dazukommen (EI, TIGER,
 * DONUT, TAGESZEIT ...). Die Uhr zählt sie seit den neuen Skins selbst,
 * statt sie nur vom Telefon durchzureichen — sonst wären die Ausdauer-
 * Skins auf einer Uhr ohne Telefon unerreichbar.
 *
 * [KEY_MONTHS_PLAYED] ist eine 12-Bit-Maske (Bit 0 = Januar): Derselbe
 * Monat in zwei Jahren darf nicht doppelt zählen.
 */
internal const val KEY_RUNS = "run_count"
internal const val KEY_TOTAL_SCORE = "total_score"
internal const val KEY_DAYS_PLAYED = "days_played"
internal const val KEY_LAST_PLAYED_DAY = "last_played_day"

// Was nicht zur Uhr passt und wartet (siehe ClockParking in :core).
internal const val KEY_CLOCK_PARKING = "clock_parking"
internal const val KEY_MONTHS_PLAYED = "months_played"

/**
 * Saison: [KEY_SEASON_EARNED] ist die dauerhafte Maske (Season.bit) und
 * wird nie wieder gelöscht. Fenster, Tagesmaske und Altbestand sind nur
 * der Fortschritt im laufenden Fenster (siehe SeasonProgress) — Schlüssel
 * Jahr*100+Monat, damit der Zähler im nächsten Oktober von vorn anfängt.
 *
 * [KEY_SEASON_DAYS] und [KEY_SEASON_LAST_DAY] werden nur noch gelesen, für
 * Bestände ohne Tagesmaske.
 */
internal const val KEY_SEASON_EARNED = "season_earned"
internal const val KEY_SEASON_WINDOW = "season_window"
internal const val KEY_SEASON_MASK = "season_mask"
internal const val KEY_SEASON_LEGACY = "season_legacy"
internal const val KEY_SEASON_DAYS = "season_days"
internal const val KEY_SEASON_LAST_DAY = "season_last_day"

/**
 * Lokaler Spiegel des Gönner-Kaufs. Die Wahrheit ist Play (siehe
 * [WearPatron]) — gespiegelt wird sie, damit die Uhr beim Start ohne Netz
 * sofort Bescheid weiß, genau wie adsRemoved im Phone-Store.
 */
private const val KEY_PATRON = "patron_owned"

/**
 * Besitz-Menge der Welten (Bestandsschutz der Welten-Leiter), als Namen
 * wie SyncState.ownedScenes. Die Uhr füllt sie nicht selbst: Sie kommt
 * über den Abgleich vom Telefon, wird hier nur aufbewahrt und
 * zurückgemeldet — sonst verlöre ein Abgleich die STADT eines
 * Bestandsspielers, sobald die Uhr ihren Stand schickt.
 */
private const val KEY_OWNED_SCENES = "owned_scenes"

/**
 * Erledigte Tagesaufgaben (ab v2.36). Wie die Besitz-Menge nur ein
 * Spiegel: Aufgaben gibt es am Telefon, die Uhr bewahrt die Zahl auf,
 * damit die Aufgaben-Skins auch hier freigeschaltet sind.
 */
private const val KEY_MISSIONS_DONE = "missions_done"

/**
 * Serien-Joker wie am Telefon: je verdient und die überbrückten Tage,
 * der Vorrat ergibt sich daraus (DailyChallenge.jokerBalance). Verdient
 * werden sie nur am Telefon, ausgeben kann sie auch die Uhr.
 */
internal const val KEY_JOKERS_EARNED = "jokers_earned"
internal const val KEY_JOKER_DAYS = "joker_days"

/**
 * Welche Twists die Uhr schon im Game-Over erklärt hat — gleicher
 * Schlüssel und gleiche Schreibweise wie am Telefon (GameStore), aber in
 * der Uhren-Prefs-Datei und bewusst NICHT im Abgleich: Didaktik ist je
 * Gerät, kein Fortschritt.
 */
private const val KEY_TWISTS_EXPLAINED = "twists_explained"

// Neue Lebenszeit-Achsen, Schweif-Wahl und Rangliste (ab v2.44).
internal const val KEY_TOTAL_PERFECTS = "total_perfects"
internal const val KEY_TOTAL_BLIND_HITS = "total_blind_hits"
internal const val KEY_DAILY_RUNS = "daily_runs"
private const val KEY_TRAIL = "selected_trail"
private const val KEY_TRAIL_CHANGED = "trail_changed_at"
private const val KEY_LEADERBOARD_NAME = "leaderboard_name"
private const val KEY_LEADERBOARD_NAME_CHANGED = "leaderboard_name_changed_at"
private const val KEY_LB_UID = "lb_uid"
private const val KEY_LB_ID_TOKEN = "lb_id_token"
private const val KEY_LB_REFRESH_TOKEN = "lb_refresh_token"
private const val KEY_LB_TOKEN_EXP = "lb_token_exp"
private const val WEAR_FIREBASE_PROJECT_ID = "dottie-30c78"
private const val WEAR_FIREBASE_API_KEY = "AIzaSyBBpHLfyqjZB5Q89II6A8hzZtYnCPUPu20"

/**
 * Zustands-Holder außerhalb der Composition. MainActivity braucht ihn in
 * onKeyDown (Hardware-Zusatztasten wie der Quick-Button der Galaxy Watch
 * Ultra), WearGameScreen für Touch-Taps und fürs Zeichnen — game.tap() +
 * Event-Auswertung + Haptik/Sound + Rekord-Handling laufen dadurch für beide
 * Eingabewege über exakt denselben Code, statt sich zu duplizieren.
 *
 * Compose-State-Felder funktionieren auch außerhalb einer Composable-
 * Funktion (Snapshot-State ist unabhängig von der Composition) — Lese-
 * zugriffe in WearGameScreen lösen trotzdem ganz normal Recomposition aus.
 */
internal class WearGameController(context: Context) {

    val game = TimingGame()

    /** Für Prefs, Haptik, Audio und Spott-Text-Ressourcen; ApplicationContext leakt nicht. */
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val initialSoundSet = SoundBank.fromName(prefs.getString(KEY_SOUND, null))
    private val runBank = WearRunBank(prefs)
    private val haptics = WearHaptics(appContext)
    private val audio = WearAudio(appContext, initialSet = initialSoundSet)

    var phase by mutableStateOf(GamePhase.READY)
        private set
    var score by mutableIntStateOf(0)
        private set
    var bestScore by mutableIntStateOf(prefs.getInt(KEY_BEST, 0))
        private set
    var isNewRecord by mutableStateOf(false)
        private set

    /** Spott-Text des letzten Todes, fürs OVER-Overlay (leer bei Rekord). */
    var taunt by mutableStateOf("")
        private set

    /** Restzeit des "REKORD GEKNACKT!"-Banners im Lauf, 0 = ausgeblendet. */
    var recordBannerTimeLeft by mutableFloatStateOf(0f)
        private set

    /** Ton an/aus; persistent, damit die Wahl App-Neustarts überlebt. */
    var soundOn by mutableStateOf(!prefs.getBoolean(KEY_SOUND_MUTED, false))
        private set

    /** Daily-Modus an/aus — Session-Zustand wie am Phone, nicht persistent. */
    var dailyMode by mutableStateOf(false)
        private set

    /** Tagesbest von HEUTE (0, solange heute noch kein Daily-Lauf lief). */
    var dailyBestToday by mutableIntStateOf(0)
        private set

    /** Anzeige-Serie: 0, wenn der letzte Daily-Lauf länger als einen Tag her ist. */
    var dailyStreak by mutableIntStateOf(0)
        private set

    /** Gewählter Punkt-Skin; persistent wie der Rekord. */
    var skin by mutableStateOf(WearDotSkin.fromName(prefs.getString(KEY_SKIN, null)))
        private set

    /** Die gewählte Welt (siehe [KEY_SCENE]); Kulisse, Himmel und Nebel. */
    var scene by mutableStateOf(ScenePaint.fromName(prefs.getString(KEY_SCENE, null)))
        private set

    /** Das gewählte Ton-Set (siehe [KEY_SOUND]). */
    var soundSet by mutableStateOf(initialSoundSet)
        private set

    /** Der gewählte Schweif (siehe [KEY_TRAIL]). */
    var trail by mutableStateOf(TrailPaint.fromName(prefs.getString(KEY_TRAIL, null)))
        private set

    /** Vom Telefon synchronisierter Ranglisten-Spitzname. */
    var leaderboardName by mutableStateOf(prefs.getString(KEY_LEADERBOARD_NAME, "").orEmpty())
        private set

    var leaderboardBoard by mutableStateOf(LeaderboardBoard.ALL_TIME)
        private set
    var leaderboardEntries by mutableStateOf<List<LeaderboardEntry>>(emptyList())
        private set
    var leaderboardLoading by mutableStateOf(false)
        private set
    var leaderboardError by mutableStateOf(false)
        private set

    private val lbExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    /** Welcher Wähler offen ist, null = keiner. Nur aus dem READY-Overlay erreichbar. */
    var picker by mutableStateOf<WearPickerKind?>(null)
        private set

    /** Ist gerade ein Wähler offen? Dann sind Krone und Tasten Cursor und Bestätigen. */
    val pickerOpen: Boolean get() = picker != null

    /**
     * Gönner-Paket gekauft. Play ist die Wahrheit ([WearPatron] fragt sie
     * ab), dies ist nur der lokale Spiegel — damit die Gönner-Skins beim
     * Start ohne Netz sofort dastehen.
     */
    var patronOwned by mutableStateOf(prefs.getBoolean(KEY_PATRON, false))
        private set

    /**
     * Die aktuell wählbaren Skins, beim Öffnen des Wählers einmal aus den
     * Ständen abgeleitet. Während der Wähler offen ist, ändert sich daran
     * nichts — es läuft ja gerade kein Versuch.
     */
    var unlockedSkins by mutableStateOf(listOf(WearDotSkin.KLASSIK))
        private set

    /** Sammlungsstand für die Kopfzeile des Wählers (ohne Saison/Gönner). */
    var collectedSkins by mutableIntStateOf(0)
        private set

    /** Die offenen Welten, beim Öffnen des Welt-Wählers abgeleitet. */
    var unlockedScenes by mutableStateOf(listOf(SceneId.WIESE))
        private set

    /** Die offenen Ton-Sets, beim Öffnen des Ton-Wählers abgeleitet. */
    var unlockedSounds by mutableStateOf(listOf(SoundSetId.KLASSIK))
        private set

    /** Die offenen Schweife, beim Öffnen des Schweif-Wählers abgeleitet. */
    var unlockedTrails by mutableStateOf(listOf(TrailId.KEINE))
        private set

    // ===== Rückmeldung im Lauf (wie am Telefon) =====

    /** Warum der letzte Lauf endete; NONE vor dem ersten Tod eines Laufs. */
    var deathCause by mutableStateOf(DeathCause.NONE)
        private set

    /** Steht gerade „PERFEKT! +n“? Wie am Telefon 0,6 s nach dem Treffer. */
    var perfectPoints by mutableIntStateOf(0)
        private set

    /**
     * Bonus des letzten Blindtreffers im Nebel, 0 = kein „BLIND!“ zu
     * zeigen. [blindAngle] ist die Stelle des Treffers auf der Bahn.
     */
    var blindPoints by mutableIntStateOf(0)
        private set
    var blindAngle by mutableFloatStateOf(0f)
        private set

    /** Restzeit des „NOCH EINE!“ nach der ersten Zone einer KETTE. */
    var chainBannerTimeLeft by mutableFloatStateOf(0f)
        private set

    /** Der Twist, den dieses Game-Over erklärt, oder null (siehe [WearLessons]). */
    var lesson by mutableStateOf<Twist?>(null)
        private set

    /** Effekte der Spielwelt (Blitz, Wackeln, Goldring, Funken). */
    val fx = WearFx()

    private val blindTracker = WearBlindTracker()

    /** In diesem Lauf freigeschaltete Twists, für die Erklärung im Game-Over. */
    private val unlockedThisRun = mutableListOf<Twist>()

    /**
     * Stunde (0-23) und Monat (1-12) der Geräte-Uhr — TAGESZEIT und
     * JAHRESZEIT ziehen daraus ihr Kleid. Höchstens minütlich frisch
     * geholt: Ein LocalDateTime.now() je Frame wäre für diese Auflösung
     * nur Müll für den Sammler.
     */
    var clockHour = 12
        private set
    var clockMonth = 6
        private set
    private val clock = WearClockTracker(CLOCK_REFRESH_MS)

    /** Beste jemals erreichte Perfekt-Serie (für Skin-Freischaltungen). */
    private var bestPerfectStreak = prefs.getInt(KEY_BEST_PERFECT, 0)

    /** Höchste Perfekt-Serie des laufenden Versuchs. */
    private var runMaxPerfect = 0

    /** Perfekt- und Blindtreffer des laufenden Versuchs. */
    private var runPerfectHits = 0
    private var runBlindHits = 0

    /** Tag, dem der laufende Versuch zugerechnet wird (fixiert beim Start). */
    private var runEpochDay = 0L

    /** Zuletzt gesehene Himmels-Stufe (score / 5), für die Stufen-Fanfare. */
    private var lastStage = 0

    /** Wurde der Rekord in diesem Lauf schon live gefeiert? */
    private var recordCelebrated = false

    /** Sekunden seit dem letzten Phasenwechsel — für die RESTART_LOCK-Anzeige. */
    var phaseElapsed by mutableFloatStateOf(0f)
        private set

    /** Reiner Invalidierungs-Trigger fürs Canvas-Neuzeichnen pro Frame. */
    var frameTick by mutableLongStateOf(0L)
        private set

    /**
     * Restzeit des „NOCH NICHT“ nach einem Tap daneben in READY, 0 =
     * ausgeblendet. Gilt für jeden Eingabeweg (Touch, Taste, Drehring),
     * weil alle über [tap] laufen (siehe [WearNotYet]).
     */
    var notYetTimeLeft by mutableFloatStateOf(0f)
        private set

    /**
     * Haptik-Tick für „NOCH NICHT“. MainActivity hängt daran das
     * System-Feedback der Ansicht, damit der Tick der Einstellung für
     * Berührungs-Feedback folgt (Plan 8.6 Punkt 17) — der Controller
     * selbst kennt keine View.
     */
    var onNotYetTick: (() -> Unit)? = null

    init {
        audio.muted = !soundOn
        audio.soundSet = soundSet
        refreshClock(force = true)
        runBank.settleClock(clock.epochDay)
        refreshDailyDisplay(clock.epochDay)
    }

    /** Stunde, Monat und Tag nachziehen, höchstens einmal je CLOCK_REFRESH_MS. */
    private fun refreshClock(force: Boolean = false) {
        val dayChanged = clock.refreshIfNeeded(
            nowElapsedMs = SystemClock.elapsedRealtime(),
            force = force,
            readStamp = LocalDateTime::now
        )
        clockHour = clock.hour
        clockMonth = clock.month
        if (dayChanged) {
            refreshDailyDisplay(
                WearDailyDisplay.displayEpochDay(game.phase, dailyMode, runEpochDay, clock.epochDay)
            )
        }
    }

    /**
     * Gemeinsamer Tap-Einstieg für Touch UND Hardware-Zusatztasten. tap()
     * selbst puffert nur das Event in TimingGame — die eigentliche Aus-
     * wertung (Haptik, Sound, Rekord) passiert zentral in update(), damit beide
     * Eingabewege exakt denselben Weg durch die Spiel-Loop nehmen und kein
     * Event doppelt verarbeitet wird.
     */
    fun tap() {
        if (pickerOpen) return
        // Ein Tap, der gleich einen Lauf startet, braucht vorher Tag und
        // Seed für den aktuellen Modus (wie prepareRun am Phone). In READY
        // startet nur ein Tap im Grün; daneben kommt GameEventNotYet und
        // der Lauf beginnt nicht.
        if (WearNotYet.shouldPrepareRun(game)) prepareRun()
        game.tap()
        // Feedback sofort statt erst im nächsten Frame: update(0f) leert
        // nur den Event-Puffer (Haptik, Ton, Score, Phase) und lässt Winkel
        // und Uhren stehen. Gewertet hat game.tap() oben ohnehin schon —
        // so kommen Vibration und Ton noch im selben Touch-Event, nicht
        // 16-33 ms später, und der nächste Frame zeigt den neuen Stand.
        update(0f)
    }

    /**
     * Vor jedem Lauf-Start: Tag fixieren und die Zufallsquelle passend zum
     * Modus setzen. Die Daily bekommt exakt den Tages-Seed aus :core
     * (DailyChallenge.seedFor) — also dieselbe Zonen- und Twist-Abfolge
     * wie jeder Daily-Versuch des Tages, auch auf dem Phone.
     */
    private fun prepareRun() {
        refreshClock(force = true)
        runEpochDay = clock.epochDay
        if (dailyMode) game.reseed(DailyChallenge.seedFor(runEpochDay)) else game.reseedSystem()
    }

    /** Schaltet zwischen CLASSIC und DAILY um (READY-/OVER-Overlay). */
    fun toggleDailyMode() {
        if (!WearNotYet.canToggleMode(game.phase, game.elapsed)) return
        dailyMode = !dailyMode
        refreshDailyDisplay()
    }

    // ===== Gönner-Kauf =====

    /**
     * Meldung aus der Play-Abfrage ([WearPatron]). Nur der Zuwachs zählt:
     * Eine ausbleibende Antwort — kein Play, kein Netz — darf einen
     * bekannten Kauf nie zurücknehmen. Liefert true, wenn sich dadurch
     * hier etwas geändert hat; dann lohnt ein frischer Abgleich, weil
     * jetzt auch ein Gönner-Skin des Telefons durchgeht.
     */
    fun onPatronResolved(owned: Boolean): Boolean {
        if (!owned || patronOwned) return false
        patronOwned = true
        prefs.edit().putBoolean(KEY_PATRON, true).apply()
        refreshOpenPicker()
        return true
    }

    // ===== Skin-Wahl =====

    /**
     * Alle Stände, aus denen sich Freischaltungen ableiten — wie stats()
     * im Phone-Store. Für die Daily-Serie zählt der Bestwert, nicht die
     * Anzeige-Vorschau (die fällt nach einer Lücke auf 0) und auch nicht
     * die laufende Serie (die fällt nach einer Lücke auf 1).
     *
     * patronOwned kommt aus dem lokalen Spiegel des Play-Kaufs: Wer das
     * Gönner-Paket gekauft hat, sieht seine Skins auch auf der Uhr — der
     * Kauf hängt am Konto, nicht am Gerät.
     */
    private fun skinStats(): WearDotSkin.Stats = WearDotSkin.Stats(
        bestScore = bestScore,
        bestPerfectStreak = bestPerfectStreak,
        bestDailyStreak = runBank.bestDailyStreak(),
        runCount = prefs.getInt(KEY_RUNS, 0),
        totalScore = prefs.getInt(KEY_TOTAL_SCORE, 0),
        daysPlayed = prefs.getInt(KEY_DAYS_PLAYED, 0),
        // SkinStats will die ANZAHL der Monate, nicht die Maske.
        monthsPlayed = Integer.bitCount(prefs.getInt(KEY_MONTHS_PLAYED, 0)),
        seasonEarned = prefs.getInt(KEY_SEASON_EARNED, 0),
        patronOwned = patronOwned,
        ownedScenes = ownedScenes(),
        missionsDone = prefs.getInt(KEY_MISSIONS_DONE, 0),
        totalPerfects = prefs.getInt(KEY_TOTAL_PERFECTS, 0),
        totalBlindHits = prefs.getInt(KEY_TOTAL_BLIND_HITS, 0),
        dailyRuns = prefs.getInt(KEY_DAILY_RUNS, 0)
    )

    /** Die gespeicherte Besitz-Menge der Welten, als Kopie (siehe [KEY_OWNED_SCENES]). */
    private fun ownedScenes(): Set<String> =
        prefs.getStringSet(KEY_OWNED_SCENES, null)?.toSet() ?: emptySet()

    /**
     * Öffnet einen Wähler. Die Liste wird hier einmal frisch aus den
     * Ständen abgeleitet — ein neuer Rekord macht einen Skin, eine Welt
     * oder ein Ton-Set also ab dem nächsten Öffnen wählbar. Welten und
     * Ton-Sets gelten nach denselben Regeln wie am Telefon als offen
     * (ScenePaint/SoundBank in :core, samt Besitz-Menge der Welten).
     */
    private fun populatePicker(kind: WearPickerKind) {
        val stats = skinStats()
        val core = stats.toSkinStats()
        when (kind) {
            WearPickerKind.SKIN -> {
                unlockedSkins = WearDotSkin.entries.filter { it.isUnlocked(stats) }
                collectedSkins = SkinPaint.unlockedCount(core)
            }
            WearPickerKind.SCENE ->
                unlockedScenes = ScenePaint.ORDER.filter { ScenePaint.isUnlocked(it, core) }
            WearPickerKind.SOUND ->
                unlockedSounds = SoundSetId.entries.filter { SoundBank.isUnlocked(it, core) }
            WearPickerKind.TRAIL ->
                unlockedTrails = TrailId.entries.filter { TrailPaint.isUnlocked(it, core) }
            WearPickerKind.LEADERBOARD -> Unit
        }
    }

    private fun refreshOpenPicker() {
        val current = picker ?: return
        populatePicker(current)
    }

    fun openPicker(kind: WearPickerKind) {
        if (!WearPickerCursor.canOpenPicker(game.phase)) return
        populatePicker(kind)
        openedWith = SelectionSnapshot(skin, scene, soundSet, trail)
        picker = kind
        if (kind == WearPickerKind.LEADERBOARD) {
            fetchLeaderboard(leaderboardBoard)
        }
    }

    private data class SelectionSnapshot(
        val skin: WearDotSkin,
        val scene: SceneId,
        val sound: SoundSetId,
        val trail: TrailId
    )

    /** Skin, Welt, Ton-Set und Schweif beim Öffnen des Wählers. */
    private var openedWith = SelectionSnapshot(skin, scene, soundSet, trail)

    /** Ein Tap auf eine Zeile des Schweif-Wählers: übernehmen und schließen. */
    fun chooseTrail(next: TrailId) {
        previewTrail(next)
        closePicker()
    }

    fun switchLeaderboardBoard(board: LeaderboardBoard) {
        if (leaderboardBoard == board && leaderboardEntries.isNotEmpty() && !leaderboardError) return
        leaderboardBoard = board
        fetchLeaderboard(board)
    }

    fun fetchLeaderboard(board: LeaderboardBoard = leaderboardBoard) {
        leaderboardLoading = true
        leaderboardError = false
        val day = LocalDate.now().toEpochDay()
        lbExecutor.execute {
            val result = try {
                val res = wearHttpRequest(
                    method = "POST",
                    url = PublicLeaderboardProtocol.runQueryUrl(WEAR_FIREBASE_PROJECT_ID),
                    headers = mapOf("Content-Type" to "application/json"),
                    body = PublicLeaderboardProtocol.runQueryBody(board, day, limit = 10)
                )
                if (res.first in 200..299) {
                    PublicLeaderboardProtocol.parseQueryResponse(res.second)
                } else null
            } catch (_: Throwable) {
                null
            }
            mainHandler.post {
                if (leaderboardBoard != board) return@post
                leaderboardLoading = false
                if (result != null) {
                    leaderboardEntries = result
                    leaderboardError = false
                } else {
                    leaderboardError = true
                }
            }
        }
    }

    private fun submitLeaderboardIfReady(score: Int, daily: Boolean, epochDay: Long) {
        val nick = PublicLeaderboardProtocol.sanitizeNickname(leaderboardName)
        if (!PublicLeaderboardProtocol.isValidNickname(nick) || score <= 0) return
        val core = skinStats().toSkinStats()
        val chosenSkin = WearDotSkin.fromName(prefs.getString(KEY_SKIN, null)).id
        val ep = de.robinrehbein.punkt.game.CardStyle.epithet(core)
        val board = if (daily) LeaderboardBoard.DAILY else LeaderboardBoard.ALL_TIME
        lbExecutor.execute {
            val tokens = ensureWearLbAuth() ?: return@execute
            try {
                wearHttpRequest(
                    method = "PATCH",
                    url = PublicLeaderboardProtocol.documentUrl(WEAR_FIREBASE_PROJECT_ID, board, epochDay, tokens.first),
                    headers = mapOf(
                        "Content-Type" to "application/json",
                        "Authorization" to "Bearer ${tokens.second}"
                    ),
                    body = PublicLeaderboardProtocol.submitBody(
                        name = nick,
                        score = score,
                        skin = chosenSkin,
                        epithet = ep,
                        platform = "wear",
                        updatedAt = System.currentTimeMillis()
                    )
                )
            } catch (_: Throwable) {
                // Offline auf der Uhr ist normal.
            }
        }
    }

    private fun ensureWearLbAuth(): Pair<String, String>? {
        val now = System.currentTimeMillis()
        val uid = prefs.getString(KEY_LB_UID, "").orEmpty()
        val idTok = prefs.getString(KEY_LB_ID_TOKEN, "").orEmpty()
        val refTok = prefs.getString(KEY_LB_REFRESH_TOKEN, "").orEmpty()
        val exp = prefs.getLong(KEY_LB_TOKEN_EXP, 0L)
        if (uid.isNotBlank() && idTok.isNotBlank() && refTok.isNotBlank() && now < exp) {
            return uid to idTok
        }
        val parsed = if (refTok.isNotBlank()) {
            try {
                val r = wearHttpRequest(
                    method = "POST",
                    url = PublicLeaderboardProtocol.refreshUrl(WEAR_FIREBASE_API_KEY),
                    headers = mapOf("Content-Type" to "application/x-www-form-urlencoded"),
                    body = PublicLeaderboardProtocol.refreshBody(refTok)
                )
                // Nur eine abgelehnte Anmeldung darf ein neues Konto anlegen,
                // siehe isRefreshRejected.
                when {
                    r.first in 200..299 ->
                        PublicLeaderboardProtocol.parseRefreshResponse(r.second, now) ?: return null
                    PublicLeaderboardProtocol.isRefreshRejected(r.first) -> null
                    else -> return null
                }
            } catch (_: Throwable) {
                return null
            }
        } else null
        val finalTok = parsed ?: try {
            val r = wearHttpRequest(
                method = "POST",
                url = PublicLeaderboardProtocol.signUpUrl(WEAR_FIREBASE_API_KEY),
                headers = mapOf("Content-Type" to "application/json"),
                body = PublicLeaderboardProtocol.signUpBody()
            )
            if (r.first in 200..299) PublicLeaderboardProtocol.parseSignUpResponse(r.second, now) else null
        } catch (_: Throwable) { null } ?: return null
        prefs.edit()
            .putString(KEY_LB_UID, finalTok.uid)
            .putString(KEY_LB_ID_TOKEN, finalTok.idToken)
            .putString(KEY_LB_REFRESH_TOKEN, finalTok.refreshToken)
            .putLong(KEY_LB_TOKEN_EXP, finalTok.expiresAtMs)
            .apply()
        return finalTok.uid to finalTok.idToken
    }

    private fun wearHttpRequest(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?
    ): Pair<Int, String> {
        val conn = URL(url).openConnection() as HttpURLConnection
        return try {
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            if (method == "PATCH") {
                conn.requestMethod = "POST"
                conn.setRequestProperty("X-HTTP-Method-Override", "PATCH")
            } else {
                conn.requestMethod = method
            }
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            if (body != null) {
                conn.doOutput = true
                conn.outputStream.use { it.write(body.encodeToByteArray()) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            code to text
        } finally {
            conn.disconnect()
        }
    }

    /** Ein Tap auf eine Zeile des Skin-Wählers: übernehmen und schließen. */
    fun chooseSkin(next: WearDotSkin) {
        previewSkin(next)
        closePicker()
    }

    /** Ein Tap auf eine Zeile des Welt-Wählers. */
    fun chooseScene(next: SceneId) {
        previewScene(next)
        closePicker()
    }

    /**
     * Ein Tap auf eine Zeile des Ton-Wählers: Hörprobe, aber der Wähler
     * bleibt offen — wie am Telefon: Wer eines hört, will das nächste
     * hören. Zu geht er über ZURÜCK, die Taste oder einen Tap daneben.
     */
    fun chooseSound(next: SoundSetId) {
        previewSound(next, force = true)
    }

    /**
     * Krone im Wähler: Cursor um [steps] Einträge weiter, zyklisch. Die
     * Wahl wird sofort sichtbar (hörbar), aber erst beim Schließen
     * festgeschrieben — siehe [closePicker].
     */
    fun movePickerCursor(steps: Int) {
        when (picker) {
            WearPickerKind.SKIN -> previewSkin(WearPickerCursor.step(unlockedSkins, skin, steps))
            WearPickerKind.SCENE -> previewScene(WearPickerCursor.step(unlockedScenes, scene, steps))
            WearPickerKind.SOUND -> previewSound(WearPickerCursor.step(unlockedSounds, soundSet, steps))
            WearPickerKind.TRAIL -> previewTrail(WearPickerCursor.step(unlockedTrails, trail, steps))
            WearPickerKind.LEADERBOARD, null -> Unit
        }
    }

    /** Zeigt einen Schweif an, ohne ihn zu speichern. */
    private fun previewTrail(next: TrailId) {
        if (next == trail) return
        trail = next
        haptics.hit()
    }

    /** Zeigt einen Skin an, ohne ihn zu speichern. */
    private fun previewSkin(next: WearDotSkin) {
        if (next == skin) return
        skin = next
        // Kurzes Klick-Feedback, damit der Wechsel auch haptisch ankommt.
        haptics.hit()
    }

    /** Zeigt eine Welt an, ohne sie zu speichern — die Kulisse wechselt hinter dem Wähler. */
    private fun previewScene(next: SceneId) {
        if (next == scene) return
        scene = next
        haptics.hit()
    }

    /** Stellt ein Ton-Set ein, ohne es zu speichern, und spielt seine Fanfare. */
    private fun previewSound(next: SoundSetId, force: Boolean = false) {
        if (next == soundSet && !force) return
        soundSet = next
        audio.soundSet = next
        audio.preview(next)
        haptics.hit()
    }

    /**
     * Schließt den Wähler und schreibt die Wahl fest — erst hier, nicht
     * bei jedem Rasten der Krone: Sonst ginge für jeden übersprungenen
     * Eintrag ein Abgleich ans Telefon raus, und der Zeitstempel des
     * letzten Wechsels wäre der eines Eintrags, den niemand gewählt hat.
     */
    fun closePicker() {
        if (picker == null) return
        picker = null
        val (skinBefore, sceneBefore, soundBefore, trailBefore) = openedWith
        val now = System.currentTimeMillis()
        val editor = prefs.edit()
        var changed = false
        // Nur was im Wähler wirklich verändert wurde, gilt als gewählt.
        // Alles andere folgt den Prefs — dort kann inzwischen eine neuere
        // Wahl des Telefons stehen (applySync lässt die Vorschau in Ruhe).
        if (skin != skinBefore) {
            val stamp = WearSyncMerge.nextSelectionTimestamp(now, prefs.getLong(KEY_SKIN_CHANGED, 0L))
            editor.putString(KEY_SKIN, skin.name).putLong(KEY_SKIN_CHANGED, stamp)
            changed = true
        } else {
            skin = WearDotSkin.fromName(prefs.getString(KEY_SKIN, null))
        }
        if (scene != sceneBefore) {
            val stamp = WearSyncMerge.nextSelectionTimestamp(now, prefs.getLong(KEY_SCENE_CHANGED, 0L))
            editor.putString(KEY_SCENE, scene.name).putLong(KEY_SCENE_CHANGED, stamp)
            changed = true
        } else {
            scene = ScenePaint.fromName(prefs.getString(KEY_SCENE, null))
        }
        if (soundSet != soundBefore) {
            val stamp = WearSyncMerge.nextSelectionTimestamp(now, prefs.getLong(KEY_SOUND_CHANGED, 0L))
            editor.putString(KEY_SOUND, soundSet.name).putLong(KEY_SOUND_CHANGED, stamp)
            changed = true
        } else {
            soundSet = SoundBank.fromName(prefs.getString(KEY_SOUND, null))
            audio.soundSet = soundSet
        }
        if (trail != trailBefore) {
            val stamp = WearSyncMerge.nextSelectionTimestamp(now, prefs.getLong(KEY_TRAIL_CHANGED, 0L))
            editor.putString(KEY_TRAIL, trail.name).putLong(KEY_TRAIL_CHANGED, stamp)
            changed = true
        } else {
            trail = TrailPaint.fromName(prefs.getString(KEY_TRAIL, null))
        }
        if (!changed) return
        editor.apply()
        onStateChanged?.invoke()
    }

    /** Schaltet den Ton um und merkt sich die Wahl in den Prefs. */
    fun toggleSound() {
        soundOn = !soundOn
        audio.muted = !soundOn
        prefs.edit().putBoolean(KEY_SOUND_MUTED, !soundOn).apply()
    }

    /** Gibt den SoundPool frei; aus MainActivity.onDestroy gerufen. */
    fun release() {
        audio.release()
        lbExecutor.shutdownNow()
    }

    // ===== Abgleich mit dem Telefon =====

    /**
     * Wird gerufen, wenn sich hier etwas geändert hat, das die andere
     * Seite angeht. MainActivity hängt daran das Veröffentlichen im Data
     * Layer — der Controller selbst kennt den Abgleich nicht und bleibt
     * damit ohne Android-Dienste testbar.
     */
    var onStateChanged: (() -> Unit)? = null

    /** Der lokale Stand als Austauschformat für den Data Layer. */
    fun syncState(): SyncState {
        // Erst die Uhr klären: Ein fremder Stand darf sich nie mit einem
        // mischen, der gleich beiseitegelegt oder zurückgeholt wird.
        runBank.settleClock(LocalDate.now().toEpochDay())
        val stats = skinStats()
        val (shareSkin, shareSkinChangedAt) = WearSyncMerge.shareableSkin(
            skin = WearDotSkin.fromName(prefs.getString(KEY_SKIN, null)),
            stats = stats,
            changedAt = prefs.getLong(KEY_SKIN_CHANGED, 0L)
        )
        val (shareScene, shareSceneChangedAt) = WearSyncMerge.shareableScene(
            scene = ScenePaint.fromName(prefs.getString(KEY_SCENE, null)),
            stats = stats,
            changedAt = prefs.getLong(KEY_SCENE_CHANGED, 0L)
        )
        val (shareSound, shareSoundChangedAt) = WearSyncMerge.shareableSound(
            sound = SoundBank.fromName(prefs.getString(KEY_SOUND, null)),
            stats = stats,
            changedAt = prefs.getLong(KEY_SOUND_CHANGED, 0L)
        )
        val (shareTrail, shareTrailChangedAt) = WearSyncMerge.shareableTrail(
            trail = TrailPaint.fromName(prefs.getString(KEY_TRAIL, null)),
            stats = stats,
            changedAt = prefs.getLong(KEY_TRAIL_CHANGED, 0L)
        )
        return SyncState(
            bestScore = bestScore,
            runCount = prefs.getInt(KEY_RUNS, 0),
            bestPerfectStreak = bestPerfectStreak,
            dailyDay = prefs.getLong(KEY_DAILY_DAY, 0L),
            dailyBest = prefs.getInt(KEY_DAILY_BEST, 0),
            dailyStreak = prefs.getInt(KEY_DAILY_STREAK, 0),
            bestDailyStreak = runBank.bestDailyStreak(),
            totalScore = prefs.getInt(KEY_TOTAL_SCORE, 0),
            daysPlayed = prefs.getInt(KEY_DAYS_PLAYED, 0),
            lastPlayedDay = prefs.getLong(KEY_LAST_PLAYED_DAY, 0L),
            // Hier die MASKE, nicht der Zähler: SyncState verodert sie mit der
            // des Telefons, damit kein Monat verlorengeht (siehe SyncState).
            monthsPlayed = prefs.getInt(KEY_MONTHS_PLAYED, 0),
            seasonEarned = prefs.getInt(KEY_SEASON_EARNED, 0),
            season = runBank.seasonProgress(),
            // Gemeldet wird die GESPEICHERTE und lokal gedeckte Wahl, nicht die
            // angezeigte Vorschau eines offenen Wählers.
            skin = shareSkin,
            skinChangedAt = shareSkinChangedAt,
            // Welt und Ton-Set: dieselbe Deckungsprüfung wie am Telefon.
            scene = shareScene,
            sceneChangedAt = shareSceneChangedAt,
            sound = shareSound,
            soundChangedAt = shareSoundChangedAt,
            // Die Besitz-Menge der Welten geht so zurück, wie sie gekommen
            // ist: SyncState.mergedWith vereinigt, verloren geht nichts.
            ownedScenes = ownedScenes(),
            // Die Uhr erledigt selbst keine Aufgaben, sie spiegelt die Zahl
            // des Telefons zurück — sonst hielte sie sie jedes Mal für neu.
            missionsDone = prefs.getInt(KEY_MISSIONS_DONE, 0),
            jokersEarned = prefs.getInt(KEY_JOKERS_EARNED, 0),
            jokerDays = runBank.jokerDays(),
            dailyLog = runBank.dailyLog(),
            totalPerfects = prefs.getInt(KEY_TOTAL_PERFECTS, 0),
            totalBlindHits = prefs.getInt(KEY_TOTAL_BLIND_HITS, 0),
            dailyRuns = prefs.getInt(KEY_DAILY_RUNS, 0),
            trail = shareTrail,
            trailChangedAt = shareTrailChangedAt,
            leaderboardName = prefs.getString(KEY_LEADERBOARD_NAME, "").orEmpty(),
            leaderboardNameChangedAt = prefs.getLong(KEY_LEADERBOARD_NAME_CHANGED, 0L)
        )
    }

    /**
     * Übernimmt einen zusammengeführten Stand und meldet, ob sich dabei
     * hier etwas geändert hat. Nur bei einem echten Zuwachs antwortet der
     * Abgleich der Gegenseite — sonst würden sich beide Geräte endlos
     * gegenseitig bestätigen.
     */
    fun applySync(state: SyncState): Boolean {
        val before = syncState()
        if (before == state) return false
        var changed = false
        val mergedDaily = WearSyncMerge.mergedDaily(before, state)
        val editor = prefs.edit()
        if (state.bestScore > before.bestScore) {
            editor.putInt(KEY_BEST, state.bestScore)
            changed = true
        }
        if (state.runCount > before.runCount) {
            editor.putInt(KEY_RUNS, state.runCount)
            changed = true
        }
        if (state.bestPerfectStreak > before.bestPerfectStreak) {
            editor.putInt(KEY_BEST_PERFECT, state.bestPerfectStreak)
            changed = true
        }
        if (runBank.appendDailySync(editor, before, mergedDaily)) changed = true
        if (state.totalScore > before.totalScore) {
            editor.putInt(KEY_TOTAL_SCORE, state.totalScore)
            changed = true
        }
        if (state.daysPlayed > before.daysPlayed) {
            editor.putInt(KEY_DAYS_PLAYED, state.daysPlayed)
            changed = true
        }
        if (state.lastPlayedDay > before.lastPlayedDay) {
            editor.putLong(KEY_LAST_PLAYED_DAY, state.lastPlayedDay)
            changed = true
        }
        // Masken werden verodert statt maximiert — jede Seite kennt
        // Monate und Saison-Erfolge, die die andere nie gesehen hat.
        val months = before.monthsPlayed or state.monthsPlayed
        if (months != before.monthsPlayed) {
            editor.putInt(KEY_MONTHS_PLAYED, months)
            changed = true
        }
        if (runBank.appendSeasonSync(editor, before, mergedDaily)) changed = true
        // Die Besitz-Menge der Welten wird vereinigt wie in
        // SyncState.mergedWith: Eine Welt, die eine Seite besitzt, bleibt.
        val owned = before.ownedScenes + state.ownedScenes
        if (owned != before.ownedScenes) {
            editor.putStringSet(KEY_OWNED_SCENES, owned)
            changed = true
        }
        if (state.missionsDone > before.missionsDone) {
            editor.putInt(KEY_MISSIONS_DONE, state.missionsDone)
            changed = true
        }
        if (state.totalPerfects > before.totalPerfects) {
            editor.putInt(KEY_TOTAL_PERFECTS, state.totalPerfects)
            changed = true
        }
        if (state.totalBlindHits > before.totalBlindHits) {
            editor.putInt(KEY_TOTAL_BLIND_HITS, state.totalBlindHits)
            changed = true
        }
        if (state.dailyRuns > before.dailyRuns) {
            editor.putInt(KEY_DAILY_RUNS, state.dailyRuns)
            changed = true
        }
        WearSyncMerge.trailToAdopt(
            before,
            state,
            patronOwned,
            localChangedAt = prefs.getLong(KEY_TRAIL_CHANGED, 0L)
        )?.let { adopted ->
            editor.putString(KEY_TRAIL, adopted.name)
            editor.putLong(KEY_TRAIL_CHANGED, state.trailChangedAt)
            changed = true
        }
        WearSyncMerge.leaderboardNameToAdopt(
            state,
            localChangedAt = prefs.getLong(KEY_LEADERBOARD_NAME_CHANGED, 0L)
        )?.let { adoptedName ->
            editor.putString(KEY_LEADERBOARD_NAME, adoptedName)
            editor.putLong(KEY_LEADERBOARD_NAME_CHANGED, state.leaderboardNameChangedAt)
            changed = true
        }
        // Freischaltungen leitet die Uhr aus den Ständen ab — mit den
        // zusammengeführten Zahlen, nicht mit den alten (siehe
        // WearSyncMerge). Für die Gönner-Skins zählt der lokale
        // Spiegel des Play-Kaufs; ohne Übernahme bleibt der Zeitstempel
        // stehen, damit die Wahl nach dem Kauf erneut ankommt.
        WearSyncMerge.skinToAdopt(
            before,
            state,
            patronOwned,
            localChangedAt = prefs.getLong(KEY_SKIN_CHANGED, 0L)
        )?.let { adopted ->
            editor.putString(KEY_SKIN, adopted.name)
            editor.putLong(KEY_SKIN_CHANGED, state.skinChangedAt)
            changed = true
        }
        // Kulisse nach derselben Neuer-gewinnt-Regel wie der Skin — die
        // Rechnung steckt in WearSyncMerge, damit sie ohne Prefs testbar
        // bleibt. null heißt: nichts übernehmen, Zeitstempel bleibt stehen
        // (siehe WearSyncMerge.sceneToAdopt).
        WearSyncMerge.sceneToAdopt(
            before,
            state,
            patronOwned,
            localChangedAt = prefs.getLong(KEY_SCENE_CHANGED, 0L)
        )?.let { adopted ->
            editor.putString(KEY_SCENE, adopted.name)
            editor.putLong(KEY_SCENE_CHANGED, state.sceneChangedAt)
            changed = true
        }
        // Das Ton-Set nach derselben Regel wie der Skin: Die neuere Wahl
        // gewinnt, aber nur, wenn sie hier auch verdient ist. Die Uhr
        // leitet das aus den zusammengeführten Zahlen ab und nicht aus
        // dem, was das Telefon behauptet.
        WearSyncMerge.soundToAdopt(
            before,
            state,
            patronOwned,
            localChangedAt = prefs.getLong(KEY_SOUND_CHANGED, 0L)
        )?.let { adopted ->
            editor.putString(KEY_SOUND, adopted.name)
            editor.putLong(KEY_SOUND_CHANGED, state.soundChangedAt)
            changed = true
        }
        if (!changed) return false
        editor.apply()

        // Angezeigte Werte nachziehen — die Compose-Felder lesen die Prefs
        // nur beim Erzeugen.
        val previousBest = bestScore
        bestScore = prefs.getInt(KEY_BEST, 0)
        val reconciled = WearSyncMerge.reconcileRecordState(
            phase = game.phase,
            runScore = game.score,
            previousBestScore = previousBest,
            syncedBestScore = bestScore,
            recordCelebrated = recordCelebrated,
            isNewRecord = isNewRecord
        )
        recordCelebrated = reconciled.recordCelebrated
        val wasNewRecord = isNewRecord
        isNewRecord = reconciled.isNewRecord
        if (WearLessons.shouldPersistOnSync(game.phase, wasNewRecord, isNewRecord, lesson)) {
            persistSettledLesson(lesson, isNewRecord = false)
        }
        if (reconciled.recomputeTaunt) {
            taunt = pickTaunt(game.score, bestScore)
        }
        bestPerfectStreak = prefs.getInt(KEY_BEST_PERFECT, 0)
        // Ein offener Wähler behält seine Vorschau: Was dort gerade
        // angezeigt wird, schreibt closePicker gleich mit frischem
        // Zeitstempel fest — die Wahl von eben ist neuer als jede, die
        // der Abgleich hereinträgt.
        if (picker == null) {
            skin = WearDotSkin.fromName(prefs.getString(KEY_SKIN, null))
            scene = ScenePaint.fromName(prefs.getString(KEY_SCENE, null))
            soundSet = SoundBank.fromName(prefs.getString(KEY_SOUND, null))
            trail = TrailPaint.fromName(prefs.getString(KEY_TRAIL, null))
            leaderboardName = prefs.getString(KEY_LEADERBOARD_NAME, "").orEmpty()
            audio.soundSet = soundSet
        } else {
            leaderboardName = prefs.getString(KEY_LEADERBOARD_NAME, "").orEmpty()
            refreshOpenPicker()
        }
        refreshDailyDisplay(
            WearDailyDisplay.displayEpochDay(game.phase, dailyMode, runEpochDay, LocalDate.now().toEpochDay())
        )
        return true
    }

    /** Ein Frame der Spiel-Loop; wird aus WearGameScreens LaunchedEffect gerufen. */
    fun update(rawDt: Float) {
        val dt = if (rawDt.isFinite()) rawDt.coerceIn(0f, TimingGame.MAX_DELTA) else 0f
        notYetTimeLeft = WearNotYet.after(notYetTimeLeft, dt)
        if (WearClockTracker.shouldPoll(game.phase)) {
            refreshClock()
        }
        recordBannerTimeLeft = (recordBannerTimeLeft - dt).coerceAtLeast(0f)
        chainBannerTimeLeft = (chainBannerTimeLeft - dt).coerceAtLeast(0f)
        fx.step(dt)
        val events = game.update(dt)
        var twistUnlockedThisFrame = false
        events.forEach { event ->
            when (event) {
                GameEventNotYet -> {
                    // Tap daneben in READY: kostet nichts, aber man soll
                    // spüren und lesen, dass er angekommen ist.
                    notYetTimeLeft = WearNotYet.SECONDS
                    onNotYetTick?.invoke()
                }
                GameEventStarted -> {
                    notYetTimeLeft = 0f
                    lastStage = 0
                    recordCelebrated = false
                    isNewRecord = false
                    taunt = ""
                    recordBannerTimeLeft = 0f
                    chainBannerTimeLeft = 0f
                    runMaxPerfect = 0
                    runPerfectHits = 0
                    runBlindHits = 0
                    unlockedThisRun.clear()
                    lesson = null
                    deathCause = DeathCause.NONE
                    fx.reset(startOfRun = true)
                    blindTracker.reset()
                    // Wie am Telefon: Startet ein Treffer im Grün den Lauf,
                    // spielt der Treffer-Ton, nicht zusätzlich der Start.
                    // Der Sofort-Neustart aus dem Game-Over hat keinen
                    // Treffer und behält den Start-Ton.
                    if (events.none { it == GameEventHit || it == GameEventPerfectHit }) {
                        audio.start()
                    }
                }
                GameEventHit -> {
                    haptics.hit()
                    audio.hit(game.score)
                    if (game.lastHitBlind) runBlindHits++
                    fx.hit(
                        angle = game.angle,
                        kind = if (game.lastHitBlind) WearHitKind.BLIND else WearHitKind.NORMAL
                    )
                }
                GameEventPerfectHit -> {
                    haptics.perfectHit()
                    audio.perfect(game.perfectStreak)
                    runPerfectHits++
                    if (game.lastHitBlind) runBlindHits++
                    fx.hit(
                        angle = game.angle,
                        kind = WearHitKind.PERFECT,
                        streak = game.perfectStreak
                    )
                    runMaxPerfect = maxOf(runMaxPerfect, game.perfectStreak)
                }
                GameEventChainNext -> {
                    // KETTE: Die zweite Zone folgt sofort — wie am Telefon
                    // ein kurzes „NOCH EINE!“ plus eigener Ton.
                    chainBannerTimeLeft = CHAIN_BANNER_SECONDS
                    audio.chain()
                }
                is GameEventTwistUnlocked -> {
                    // Ohne Text im Lauf (wie am Telefon): Fanfare, Haptik
                    // und Goldring laufen gesammelt nach der Ereignisschleife
                    // (resolveWearRunCelebration), damit ein gleichzeitiger
                    // Live-Rekord nicht doppelt gefeiert wird. Erklärt wird
                    // im Game-Over (siehe lesson).
                    twistUnlockedThisFrame = true
                    unlockedThisRun.add(event.twist)
                }
                GameEventDied -> {
                    haptics.died()
                    audio.death()
                    fx.died()
                    deathCause = game.lastDeathCause
                    val previousBest = bestScore
                    isNewRecord = game.score > previousBest
                    // Spott-Text vor dem Rekord-Update wählen — die Pools
                    // hängen am Abstand zum ALTEN Bestwert (wie am Phone).
                    taunt = pickTaunt(game.score, previousBest)
                    lesson = selectPendingLesson(game.lastDeathCause == DeathCause.TRAP)
                    bankRun()
                }
                GameEventSettled -> {
                    persistSettledLesson(lesson, isNewRecord)
                    // Der Rekord-Jingle lief meist schon live im Lauf; sonst
                    // (z. B. allererster Lauf) kommt er jetzt — wie am Phone.
                    if (isNewRecord && !recordCelebrated) {
                        recordCelebrated = true
                        haptics.newRecord()
                        audio.newRecord()
                    } else {
                        haptics.thud()
                        audio.thud()
                    }
                }
                else -> Unit
            }
        }
        fx.stepSky(SkinPaint.skyStage(game.score), dt)

        val celebration = resolveWearRunCelebration(
            phase = game.phase,
            score = game.score,
            bestScore = bestScore,
            recordCelebrated = recordCelebrated,
            lastStage = lastStage,
            twistUnlockedThisFrame = twistUnlockedThisFrame
        )
        recordCelebrated = celebration.recordCelebrated
        lastStage = celebration.lastStage
        when (celebration.celebration) {
            WearRunCelebration.NEW_RECORD -> {
                recordBannerTimeLeft = RECORD_BANNER_SECONDS
                fx.celebrate()
                haptics.newRecord()
                audio.newRecord()
            }
            WearRunCelebration.UNLOCK -> {
                fx.celebrate()
                haptics.unlock()
                audio.unlock()
            }
            WearRunCelebration.NONE -> Unit
        }

        phase = game.phase
        score = game.score
        phaseElapsed = game.elapsed
        // PERFEKT und BLIND stehen 0,6 s nach dem Treffer, nur im Lauf —
        // dieselben Bedingungen wie am Telefon (GameScreen, BlindPop).
        val fresh = game.phase == GamePhase.RUNNING && game.timeSinceHit < POP_SECONDS
        perfectPoints = if (fresh && game.lastHitPerfect) game.lastHitPoints else 0
        val blind = if (fresh && game.lastHitBlind) (game.lastHitPoints - 1).coerceAtLeast(0) else 0
        blindAngle = blindTracker.update(blindPoints = blind, hits = game.hits, currentAngle = game.angle)
        blindPoints = blind
        frameTick++
    }

    /**
     * Welcher Twist in diesem Game-Over erklärt wird (einer je Tod,
     * siehe [WearLessons]); gespeichert wird erst bei [GameEventSettled],
     * damit ein Abbruch während DYING keine Lektion verbraucht.
     */
    private fun selectPendingLesson(diedInTrap: Boolean): Twist? {
        val known = WearLessons.decode(prefs.getString(KEY_TWISTS_EXPLAINED, null))
        return WearLessons.next(unlockedThisRun, known, diedInTrap, game.activeTwists.toSet())
    }

    private fun persistSettledLesson(pending: Twist?, isNewRecord: Boolean) {
        val known = WearLessons.decode(prefs.getString(KEY_TWISTS_EXPLAINED, null))
        val updated = WearLessons.markSettled(pending, known, isNewRecord = isNewRecord)
        if (updated != known) {
            prefs.edit().putString(KEY_TWISTS_EXPLAINED, WearLessons.encode(updated)).apply()
        }
    }

    /**
     * Bei ON_PAUSE während eines laufenden Versuchs: Lauf hart abbrechen
     * statt ihn im Hintergrund weiterlaufen zu lassen — sonst kreist die
     * Bahn blind weiter und man stirbt unsichtbar, bis man zurückkommt.
     *
     * Abgebrochen heißt nicht verloren: Was bis hier erspielt ist, wird
     * vorher verbucht (Rekord, Zähler, Daily) — nur eben ohne Tod, also
     * ohne Haptik, Ton, Spott und Lektion. In DYING ist der Lauf schon
     * verbucht (siehe [countsWhenPaused]).
     */
    fun onAppPaused() {
        audio.pause()
        // Offener Wähler: Die Wahl jetzt festschreiben, sonst ginge sie
        // mit der Composition verloren (sie wird erst beim Schließen
        // gespeichert).
        if (pickerOpen) closePicker()
        if (game.phase == GamePhase.RUNNING || game.phase == GamePhase.DYING) {
            if (countsWhenPaused(game.phase, game.score)) bankRun()
            game.reset()
            phase = GamePhase.READY
            score = 0
            phaseElapsed = 0f
            lastStage = 0
            recordCelebrated = false
            isNewRecord = false
            taunt = ""
            runMaxPerfect = 0
            runPerfectHits = 0
            runBlindHits = 0
            unlockedThisRun.clear()
            deathCause = DeathCause.NONE
            lesson = null
            recordBannerTimeLeft = 0f
            chainBannerTimeLeft = 0f
            perfectPoints = 0
            blindPoints = 0
            blindTracker.reset()
            fx.reset()
        }
        notYetTimeLeft = 0f
    }

    /**
     * Verbucht den laufenden Versuch — der gemeinsame Weg für den Tod und
     * für den Abbruch durch ON_PAUSE, damit beide dieselben Zähler und
     * dieselbe Tagesregel ([runEpochDay]) benutzen.
     */
    private fun bankRun() {
        val runScore = game.score
        val wasDaily = dailyMode
        val day = runEpochDay
        val bestBefore = prefs.getInt(KEY_BEST, 0)
        runBank.bank(
            score = runScore,
            maxPerfectStreak = runMaxPerfect,
            epochDay = day,
            daily = wasDaily,
            perfectHits = runPerfectHits,
            blindHits = runBlindHits
        )
        bestScore = prefs.getInt(KEY_BEST, 0)
        bestPerfectStreak = prefs.getInt(KEY_BEST_PERFECT, 0)
        if (wasDaily) refreshDailyDisplay(day)
        // Auch ein Daily-Lauf zählt für die Gesamtliste, wie am Telefon.
        if (runScore > bestBefore) submitLeaderboardIfReady(runScore, daily = false, epochDay = day)
        if (wasDaily) submitLeaderboardIfReady(runScore, daily = true, epochDay = day)
        // Jeder verbuchte Lauf ist ein moeglicher neuer Stand
        // fuers Telefon. Ohne Aenderung ist das ein No-op.
        onStateChanged?.invoke()
    }

    fun onAppResumed() {
        audio.resume()
        refreshClock(force = true)
        runBank.settleClock(clock.epochDay)
        refreshDailyDisplay(
            WearDailyDisplay.displayEpochDay(game.phase, dailyMode, runEpochDay, clock.epochDay)
        )
    }

    /**
     * Anzeige-Stände fürs Overlay aus den Prefs ableiten — wie
     * dailyBestFor/dailyStreakPreviewFor im Phone-Store: Der Tagesbest
     * gilt nur für den gespeicherten Tag; die Serie gilt als laufend,
     * wenn der letzte Daily-Lauf heute oder gestern war oder die Joker
     * die Lücke decken, sonst als gerissen (angezeigt wird dann 0).
     */
    private fun refreshDailyDisplay(today: Long = LocalDate.now().toEpochDay()) {
        val stand = runBank.dailyStand(today)
        val state = WearDailyDisplay.resolve(
            storedDay = stand.day,
            storedBest = stand.best,
            storedStreak = stand.streak,
            today = today,
            jokers = runBank.streakJokers()
        )
        dailyBestToday = state.bestToday
        dailyStreak = state.streak
    }

    /**
     * Spott-Text pro Tod, gleiche Logik wie rememberTaunter in ui/.../screens/GameOverOverlay.kt:
     * Pool nach Situation (Null-Runde, knapp dran, weit drunter, sonst),
     * Auswahl deterministisch über score+best statt echtem Zufall — fühlt
     * sich zufällig an, bleibt aber testbar. Die Wear-Arrays sind eine
     * gekürzte Teilmenge der Phone-Texte (Platz auf dem runden Display).
     */
    private fun pickTaunt(score: Int, previousBest: Int): String {
        val gap = previousBest - score
        val pool = appContext.resources.getStringArray(
            when {
                score == 0 -> R.array.taunts_zero
                gap in 1..3 -> R.array.taunts_close
                score < previousBest / 2 -> R.array.taunts_low
                else -> R.array.taunts_default
            }
        )
        return selectWearTaunt(pool, score, previousBest)
    }

    private companion object {
        /** Anzeigedauer des Rekord-Banners im Lauf, wie am Phone (2,2s). */
        const val RECORD_BANNER_SECONDS = 2.2f

        /** „NOCH EINE!“ nach der ersten Zone einer KETTE, wie am Phone (1,2 s). */
        const val CHAIN_BANNER_SECONDS = 1.2f

        /** So lange stehen PERFEKT und BLIND nach dem Treffer, wie am Phone. */
        const val POP_SECONDS = 0.6f

        /** Wie oft Stunde und Monat der Geräte-Uhr neu geholt werden. */
        const val CLOCK_REFRESH_MS = 60_000L
    }
}

/**
 * Die Startregel auf der Uhr (Plan 3.1, 8.5 AP-24), ohne Android-Dienste
 * und damit prüfbar: Erster Tap im Grün ist Treffer 1, ein Tap daneben
 * kostet nichts und zeigt 0,7 s „NOCH NICHT“ mit kurzem Wackeln. Keine
 * Hand, keine Todesursache — dafür ist das Display zu klein.
 */
internal object WearNotYet {

    /** Wie lange „NOCH NICHT“ steht und wackelt, wie am Telefon. */
    const val SECONDS = 0.7f

    /** Sperrzeit der Game-Over-Steuerung nach dem Tod (analog zu GAME_OVER_BAR_LOCK_SECONDS am Telefon). */
    const val OVER_CONTROL_LOCK_SECONDS = 0.8f

    /** Darf der Modus-Schalter (CLASSIC/DAILY) jetzt umgeschaltet werden? */
    fun canToggleMode(phase: GamePhase, phaseElapsed: Float): Boolean = when (phase) {
        GamePhase.READY -> true
        GamePhase.OVER -> phaseElapsed.isFinite() && phaseElapsed >= OVER_CONTROL_LOCK_SECONDS
        GamePhase.RUNNING, GamePhase.DYING -> false
    }

    /** Ausschlag des Wackelns je Sekunde Restzeit, in Vogel-Pixeln (Mockup: 4). */
    const val WOBBLE_PER_SECOND = 4f

    /**
     * Startet dieser Tap einen Lauf? In READY nur im Grün, in OVER immer
     * (die Engine prüft dort selbst die Neustart-Sperre, ein gesperrter
     * Tap startet dann eben nichts). Dann muss vorher der Seed stehen.
     */
    fun startsRun(game: TimingGame): Boolean = when (game.phase) {
        GamePhase.READY -> game.isInZone
        GamePhase.OVER -> true
        else -> false
    }

    /**
     * Muss vor diesem Tap ein neuer Tag/Seed vorbereitet werden?
     * In READY nur im Grün; in OVER erst, wenn die Neustart-Sperre
     * ([TimingGame.RESTART_LOCK_SECONDS]) abgelaufen ist — blockierte
     * Wut-Taps direkt nach dem Tod ziehen sonst umsonst Datum und Seed neu.
     */
    fun shouldPrepareRun(game: TimingGame): Boolean = when (game.phase) {
        GamePhase.READY -> game.isInZone
        GamePhase.OVER -> game.elapsed >= TimingGame.RESTART_LOCK_SECONDS
        else -> false
    }

    /** Restzeit nach einem Frame von [dt] Sekunden, nie unter 0. */
    fun after(timeLeft: Float, dt: Float): Float = (timeLeft - dt).coerceAtLeast(0f)

    /**
     * Seitlicher Versatz des Vogels in Vogel-Pixeln bei [timeLeft]
     * Sekunden Restzeit: `sin(t·40)·4·t`, wie im Mockup
     * (feedback-check.html, `nope`). Klingt zum Ende hin aus, bei 0 steht
     * der Vogel wieder auf seiner Bahn.
     */
    fun wobble(timeLeft: Float): Float {
        val t = timeLeft.coerceIn(0f, SECONDS)
        return kotlin.math.sin(t * 40f) * WOBBLE_PER_SECOND * t
    }

    /** Kurzes goldenes Blinken um die gesamte grüne Zone nach einem Fehltap in READY. */
    fun beckonZone(phase: GamePhase, remaining: Float): Boolean =
        phase == GamePhase.READY && remaining.isFinite() && remaining > 0f &&
            ((remaining * 10f).toInt() % 2 == 0)
}

internal class WearClockTracker(private val refreshIntervalMs: Long = 60_000L) {
    var hour: Int = 12
        private set
    var month: Int = 6
        private set
    var epochDay: Long = Long.MIN_VALUE
        private set
    private var checkedAtMs: Long = 0L
    private var initialized: Boolean = false

    fun refreshIfNeeded(
        nowElapsedMs: Long,
        force: Boolean,
        readStamp: () -> LocalDateTime
    ): Boolean {
        val elapsed = nowElapsedMs - checkedAtMs
        if (initialized && !force && elapsed in 0L until refreshIntervalMs) {
            return false
        }
        checkedAtMs = nowElapsedMs
        val stamp = readStamp()
        hour = stamp.hour
        month = stamp.monthValue
        val newDay = stamp.toLocalDate().toEpochDay()
        val dayChanged = initialized && newDay != epochDay
        epochDay = newDay
        initialized = true
        return dayChanged
    }

    companion object {
        /** Uhr/Tageswechsel nur in Ruhephasen prüfen — ein Lauf behält Stunde, Monat und Tag vom Start. */
        fun shouldPoll(phase: GamePhase): Boolean =
            phase == GamePhase.READY || phase == GamePhase.OVER
    }
}

internal object WearDailyDisplay {
    data class State(val bestToday: Int, val streak: Int)

    fun displayEpochDay(
        phase: GamePhase,
        dailyMode: Boolean,
        runEpochDay: Long,
        currentEpochDay: Long
    ): Long = if (phase == GamePhase.OVER && dailyMode && runEpochDay > 0L) {
        runEpochDay
    } else {
        currentEpochDay
    }

    fun resolve(storedDay: Long, storedBest: Int, storedStreak: Int, today: Long, jokers: Int = 0): State {
        val bestToday = if (storedDay == today) storedBest.coerceAtLeast(0) else 0
        val alive = DailyChallenge.isStreakAlive(storedDay, today, jokers)
        val streak = if (alive) storedStreak.coerceAtLeast(0) else 0
        return State(bestToday = bestToday, streak = streak)
    }
}

internal object WearDailyRun {
    data class Update(
        val writeDay: Boolean,
        val day: Long,
        val best: Int,
        val streak: Int,
        val bestStreak: Int,
        /** Tage, für die dieser Lauf Serien-Joker ausgegeben hat. */
        val bridgedDays: Set<Long> = emptySet()
    )

    fun compute(
        storedDay: Long,
        storedBest: Int,
        storedStreak: Int,
        storedBestStreak: Int,
        epochDay: Long,
        score: Int,
        jokers: Int = 0
    ): Update? {
        val safeScore = score.coerceAtLeast(0)
        if (storedDay > 0L && epochDay < storedDay) return null
        if (storedDay != epochDay) {
            val step = DailyChallenge.nextStreak(
                lastPlayedEpochDay = storedDay,
                currentStreak = storedStreak,
                todayEpochDay = epochDay,
                jokers = jokers
            )
            val streak = step.streak
            val bestStreak = maxOf(storedBestStreak, storedStreak, streak)
            return Update(
                writeDay = true,
                day = epochDay,
                best = safeScore,
                streak = streak,
                bestStreak = bestStreak,
                bridgedDays = DailyChallenge.bridgedDays(storedDay, epochDay, step.jokersUsed)
            )
        }
        if (safeScore > storedBest) {
            return Update(
                writeDay = false,
                day = epochDay,
                best = safeScore,
                streak = storedStreak,
                bestStreak = maxOf(storedBestStreak, storedStreak)
            )
        }
        return null
    }
}

internal fun selectWearTaunt(pool: Array<String>, score: Int, previousBest: Int): String {
    if (pool.isEmpty()) return ""
    val idx = ((score + previousBest) % pool.size + pool.size) % pool.size
    val line = pool[idx]
    val gap = previousBest - score
    // Nur die "knapp daneben"-Zeilen tragen einen %1$d-Platzhalter.
    // Ersetzen statt format(), damit arabische/persische Locales ASCII-Ziffern behalten.
    return if (line.contains("%1\$d")) line.replace("%1\$d", gap.toString()) else line
}

internal class WearBlindTracker {
    private var lastBlindHits = -1
    var angle: Float = 0f
        private set

    fun reset() {
        lastBlindHits = -1
    }

    fun update(blindPoints: Int, hits: Int, currentAngle: Float): Float {
        if (blindPoints > 0 && hits != lastBlindHits) {
            lastBlindHits = hits
            angle = currentAngle
        }
        return angle
    }
}

internal enum class WearRunCelebration { NONE, UNLOCK, NEW_RECORD }

internal data class WearCelebrationResolution(
    val celebration: WearRunCelebration,
    val recordCelebrated: Boolean,
    val lastStage: Int
)

internal fun resolveWearRunCelebration(
    phase: GamePhase,
    score: Int,
    bestScore: Int,
    recordCelebrated: Boolean,
    lastStage: Int,
    twistUnlockedThisFrame: Boolean
): WearCelebrationResolution = when (phase) {
    GamePhase.READY -> WearCelebrationResolution(
        celebration = WearRunCelebration.NONE,
        recordCelebrated = false,
        lastStage = 0
    )
    GamePhase.RUNNING -> {
        val stage = (score / 5).coerceAtLeast(0)
        val stageCrossed = stage > lastStage
        val nextStage = maxOf(lastStage, stage)
        val recordNow = !recordCelebrated && bestScore > 0 && score > bestScore
        val nextRecordCelebrated = recordCelebrated || recordNow
        val celebration = when {
            recordNow -> WearRunCelebration.NEW_RECORD
            twistUnlockedThisFrame || stageCrossed -> WearRunCelebration.UNLOCK
            else -> WearRunCelebration.NONE
        }
        WearCelebrationResolution(
            celebration = celebration,
            recordCelebrated = nextRecordCelebrated,
            lastStage = nextStage
        )
    }
    GamePhase.DYING, GamePhase.OVER -> WearCelebrationResolution(
        celebration = WearRunCelebration.NONE,
        recordCelebrated = recordCelebrated,
        lastStage = lastStage
    )
}
