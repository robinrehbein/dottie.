package de.robinrehbein.punkt.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.robinrehbein.punkt.game.CardStyle
import de.robinrehbein.punkt.game.DailyChallenge
import de.robinrehbein.punkt.game.DailyMissions
import de.robinrehbein.punkt.game.Mission
import de.robinrehbein.punkt.game.RunFacts
import de.robinrehbein.punkt.game.GameEventChainNext
import de.robinrehbein.punkt.game.GameEventDied
import de.robinrehbein.punkt.game.GameEventHit
import de.robinrehbein.punkt.game.GameEventNotYet
import de.robinrehbein.punkt.game.GameEventPerfectHit
import de.robinrehbein.punkt.game.GameEventSettled
import de.robinrehbein.punkt.game.GameEventStarted
import de.robinrehbein.punkt.game.GameEventTwistUnlocked
import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.Goal
import de.robinrehbein.punkt.game.Ground
import de.robinrehbein.punkt.game.MedalPaint
import de.robinrehbein.punkt.game.Progress
import de.robinrehbein.punkt.game.Prop
import de.robinrehbein.punkt.game.PropShape
import de.robinrehbein.punkt.game.BlockPart
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SkinPaint
import de.robinrehbein.punkt.game.SkinState
import de.robinrehbein.punkt.game.SoundBank
import de.robinrehbein.punkt.game.SoundSetId
import de.robinrehbein.punkt.game.TimingGame
import de.robinrehbein.punkt.game.TrailId
import de.robinrehbein.punkt.game.TrailPaint
import de.robinrehbein.punkt.game.Epithet
import de.robinrehbein.punkt.game.Twist
import de.robinrehbein.punkt.ui.data.PublicLeaderboardClient
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import de.robinrehbein.punkt.game.countsAsOwnTap
import de.robinrehbein.punkt.game.countsWhenPaused
import de.robinrehbein.punkt.ui.data.BankedRun
import de.robinrehbein.punkt.ui.data.DeviceCalendar
import de.robinrehbein.punkt.ui.data.FinishedRun
import de.robinrehbein.punkt.ui.data.GameStore
import de.robinrehbein.punkt.ui.data.RunUnlock
import de.robinrehbein.punkt.ui.data.bankRun
import de.robinrehbein.punkt.ui.data.deviceCalendar
import de.robinrehbein.punkt.ui.data.deviceHourAndMonth
import de.robinrehbein.punkt.ui.components.LocalPressFeedback
import de.robinrehbein.punkt.ui.components.PixelIcon
import de.robinrehbein.punkt.ui.components.PressFeedback
import de.robinrehbein.punkt.ui.components.drawPixelIcon
import de.robinrehbein.punkt.ui.components.pixelPressable
import de.robinrehbein.punkt.ui.platform.GameFeedback
import de.robinrehbein.punkt.ui.platform.GameSounds
import de.robinrehbein.punkt.ui.platform.PlatformBackHandler
import de.robinrehbein.punkt.ui.platform.PlatformKeepScreenOnEffect
import de.robinrehbein.punkt.ui.platform.PlatformPauseEffect
import de.robinrehbein.punkt.ui.platform.PlatformSystemBarsEffect
import de.robinrehbein.punkt.ui.platform.PlatformHooks
import de.robinrehbein.punkt.ui.platform.ShareRequest
import de.robinrehbein.punkt.ui.platform.SwitchableFeedback
import de.robinrehbein.punkt.ui.platform.AnalyticsEvent
import de.robinrehbein.punkt.ui.platform.Telemetry
import de.robinrehbein.punkt.ui.platform.rememberReducedMotionQuery
import de.robinrehbein.punkt.ui.resources.Res
import de.robinrehbein.punkt.ui.resources.banner_chain
import de.robinrehbein.punkt.ui.resources.banner_record
import de.robinrehbein.punkt.ui.resources.banner_stage
import de.robinrehbein.punkt.ui.resources.card_challenge
import de.robinrehbein.punkt.ui.resources.card_daily
import de.robinrehbein.punkt.ui.resources.card_daily_streak
import de.robinrehbein.punkt.ui.resources.card_points
import de.robinrehbein.punkt.ui.resources.card_record
import de.robinrehbein.punkt.ui.resources.card_scene
import de.robinrehbein.punkt.ui.resources.ctl_close
import de.robinrehbein.punkt.ui.resources.daily_intro_start
import de.robinrehbein.punkt.ui.resources.new_record
import de.robinrehbein.punkt.ui.resources.perfect_plus
import de.robinrehbein.punkt.ui.resources.ready_hint
import de.robinrehbein.punkt.ui.resources.remove_ads_nudge
import de.robinrehbein.punkt.ui.resources.share_daily_streak
import de.robinrehbein.punkt.ui.resources.share_daily_streak_one
import de.robinrehbein.punkt.ui.resources.share_near_miss
import de.robinrehbein.punkt.ui.resources.share_play_cta
import de.robinrehbein.punkt.ui.resources.share_text
import de.robinrehbein.punkt.ui.resources.share_text_daily
import de.robinrehbein.punkt.ui.resources.share_text_daily_one
import de.robinrehbein.punkt.ui.resources.share_text_one
import de.robinrehbein.punkt.ui.resources.start_not_yet
import de.robinrehbein.punkt.ui.resources.tap_retry
import de.robinrehbein.punkt.ui.resources.analytics_ask_fine
import de.robinrehbein.punkt.ui.resources.analytics_ask_no
import de.robinrehbein.punkt.ui.resources.analytics_ask_text
import de.robinrehbein.punkt.ui.resources.analytics_ask_title
import de.robinrehbein.punkt.ui.resources.analytics_ask_yes
import de.robinrehbein.punkt.ui.resources.hud_record_in
import de.robinrehbein.punkt.ui.resources.reminder_ask_no
import de.robinrehbein.punkt.ui.resources.reminder_ask_text
import de.robinrehbein.punkt.ui.resources.reminder_ask_title
import de.robinrehbein.punkt.ui.resources.reminder_ask_yes
import de.robinrehbein.punkt.ui.resources.rescue_banner
import de.robinrehbein.punkt.ui.resources.rescue_fine
import de.robinrehbein.punkt.ui.resources.rescue_no
import de.robinrehbein.punkt.ui.resources.rescue_text
import de.robinrehbein.punkt.ui.resources.rescue_title
import de.robinrehbein.punkt.ui.resources.rescue_watch
import de.robinrehbein.punkt.ui.share.ScoreCardContent
import de.robinrehbein.punkt.ui.share.buildShareText
import de.robinrehbein.punkt.ui.share.renderScoreCard
import de.robinrehbein.punkt.ui.text.sceneTitle
import de.robinrehbein.punkt.ui.theme.Bytesized
import de.robinrehbein.punkt.ui.theme.ScoreDigits
import de.robinrehbein.punkt.ui.world.CELEBRATE_SECONDS
import de.robinrehbein.punkt.ui.world.FxState
import de.robinrehbein.punkt.ui.world.OutlineColor
import de.robinrehbein.punkt.ui.world.PanelSand
import de.robinrehbein.punkt.ui.world.drawTimingWorld
import de.robinrehbein.punkt.ui.world.HitKind
import de.robinrehbein.punkt.ui.world.NOT_YET_SECONDS
import de.robinrehbein.punkt.ui.world.addHitBurst
import de.robinrehbein.punkt.ui.world.addTapEcho
import de.robinrehbein.punkt.ui.world.advanceHitBursts
import de.robinrehbein.punkt.ui.world.advanceSkyPhase
import de.robinrehbein.punkt.ui.world.advanceStartCoach
import de.robinrehbein.punkt.ui.world.drawNotYet
import de.robinrehbein.punkt.ui.world.drawTapEchoes
import de.robinrehbein.punkt.ui.world.notYetChordWidth
import de.robinrehbein.punkt.ui.world.startCoachActive
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.isActive
import org.jetbrains.compose.resources.stringResource


/** Nicht-Compose-Zeitgeber für die Banner im Lauf. */
private class BannerState {
    var timeLeft = 0f

    /** Priorität des laufenden Banners — höher gewinnt, gleich überschreibt. */
    var priority = 0

    /** Zuletzt gesehene Himmels-Stufe (score / 5), für Stufen-Feedback. */
    var lastStage = 0

    /** Wurde der Rekord in diesem Lauf schon live gefeiert? */
    var recordCelebrated = false
}

/** Nicht-Compose-Zustand des laufenden Versuchs. */
private class RunState {
    /** Tag, dem der Lauf zugerechnet wird (fixiert beim Start). */
    var epochDay = 0L

    /** Kalender des Laufs — Monat und Jahr gehören zu [epochDay]. */
    var month = 6
    var year = 0

    /** Stunde für TAGESZEIT; wie [month] die Uhr des Geräts. */
    var hour = 12

    /** Höchste Perfekt-Serie dieses Laufs, für die Bestleistung. */
    var maxPerfect = 0

    /** PERFEKT-Treffer und BLIND!-Treffer dieses Laufs, für die Tagesaufgaben. */
    var perfectHits = 0
    var blindHits = 0

    /**
     * Die Twists, die dieser Lauf freigeschaltet hat — in der Reihenfolge,
     * in der sie kamen. Daraus sucht sich das Game-Over den einen aus, der
     * erklärt wird (siehe TwistLessons).
     */
    val unlockedTwists = mutableListOf<Twist>()

    /**
     * Uhr und Kalender einmal je Lauf ablesen. Bewusst nicht pro Frame:
     * TAGESZEIT und JAHRESZEIT ändern sich in Stunden, nicht in
     * Millisekunden — und ein Systemaufruf im Zeichenpfad wäre teuer für
     * nichts. Ein Lauf über Mitternacht behält damit sein Kleid, genau
     * wie er seinen Tag behält.
     */
    fun applyCalendar(now: DeviceCalendar) {
        epochDay = now.epochDay
        month = now.month
        year = now.year
        hour = now.hour
    }

    fun readClock(): DeviceCalendar = deviceCalendar().also(::applyCalendar)
}

internal enum class DayClockChange { NONE, CLOCK, DAY }

private const val CLOCK_REFRESH_NANOS = 60_000_000_000L

internal class DayClockTracker(
    initial: DeviceCalendar,
    private val refreshIntervalNanos: Long = CLOCK_REFRESH_NANOS
) {
    var calendar: DeviceCalendar = initial
        private set
    private var lastCheckedNanos: Long = 0L
    private var anchored: Boolean = false

    fun sync(now: DeviceCalendar) {
        calendar = now
        anchored = false
    }

    fun poll(nowNanos: Long, readCalendar: () -> DeviceCalendar): DayClockChange {
        if (!anchored) {
            lastCheckedNanos = nowNanos
            anchored = true
            return DayClockChange.NONE
        }
        val elapsed = nowNanos - lastCheckedNanos
        if (elapsed in 0L until refreshIntervalNanos) {
            return DayClockChange.NONE
        }
        lastCheckedNanos = nowNanos
        val prev = calendar
        val current = readCalendar()
        calendar = current
        return when {
            current.epochDay != prev.epochDay -> DayClockChange.DAY
            current.hour != prev.hour || current.month != prev.month || current.year != prev.year ->
                DayClockChange.CLOCK
            else -> DayClockChange.NONE
        }
    }
}

internal fun dailyDisplayEpochDay(
    phase: GamePhase,
    dailyMode: Boolean,
    runEpochDay: Long,
    currentEpochDay: Long
): Long = if (phase == GamePhase.OVER && dailyMode && runEpochDay > 0L) {
    runEpochDay
} else {
    currentEpochDay
}

// == AP-14 bedienung ==
/**
 * Der Spielbildschirm. Hängt den Haptik-Tick der Knöpfe an
 * [GameFeedback.tap] (über [LocalPressFeedback]), damit jeder Pixel-Knopf,
 * Taster und Schalter darunter beim Drücken kurz tickt (Plan 7.2), und
 * zeichnet dann [GameScreenContent].
 */
@Composable
fun GameScreen(
    store: GameStore,
    sounds: GameSounds,
    feedback: GameFeedback,
    hooks: PlatformHooks = PlatformHooks(),
    modifier: Modifier = Modifier,
    // Das Spiel selbst. Von außen nur für Werkzeuge (ScreenshotRenderer)
    // gesetzt, die ein geseedetes Spiel brauchen.
    game: TimingGame = remember { TimingGame() },
    // Fester Seed für freie Läufe, sonst echter Zufall. Nur für
    // reproduzierbare Screenshots; die Daily behält ihren Tages-Seed.
    runSeed: Long? = null,
    publicLeaderboard: PublicLeaderboardClient? = null
) {
    // Ab hier kennt niemand mehr die nackte Haptik: Der VIBRATION-Schalter
    // sitzt vor jedem Muster und vor dem Knopf-Tick.
    val switchable = remember(feedback, store) { SwitchableFeedback(feedback) { store.vibrationOn } }
    val pressFeedback = remember(switchable) { PressFeedback { switchable.tap() } }
    CompositionLocalProvider(LocalPressFeedback provides pressFeedback) {
        GameScreenContent(store, sounds, switchable, hooks, modifier, game, runSeed, publicLeaderboard)
    }
}
// == /AP-14 ==

/**
 * Spielprinzip "STOPP": Der Punkt kreist automatisch auf einer Bahn.
 * Ein Tap, während er in der Zielzone ist, zählt — daneben getappt oder
 * die Zone überfahren ist sofort das Ende. Präzision statt Dauerfeuer.
 * Mit steigendem Score schalten sich Twists frei (Puls, Drift, Nebel,
 * Bomben, Kette), die pro Zone zufällig gemischt werden.
 */
@Composable
private fun GameScreenContent(
    store: GameStore,
    sounds: GameSounds,
    feedback: GameFeedback,
    hooks: PlatformHooks,
    modifier: Modifier,
    game: TimingGame,
    runSeed: Long?,
    publicLeaderboard: PublicLeaderboardClient?
) {
    val scope = rememberCoroutineScope()
    remember(sounds) {
        sounds.muted = store.soundMuted
        sounds.soundSet = store.selectedSound
    }
    val currentHooks by rememberUpdatedState(hooks)
    val fx = remember { FxState() }
    val reducedMotion = rememberReducedMotionQuery()
    remember(reducedMotion) { fx.reducedMotion = reducedMotion() }
    val bannerState = remember { BannerState() }
    // Schon beim Aufbau die Uhr lesen: Der Vogel kreist auch im
    // Startbild, und TAGESZEIT soll dort nicht bis zum ersten Lauf im
    // Standard-Mittag stehen.
    val initialCalendar = remember { deviceCalendar() }
    val runState = remember { RunState().apply { applyCalendar(initialCalendar) } }
    val clockTracker = remember { DayClockTracker(initialCalendar) }
    // Der Gönner-Kauf liegt zusätzlich als Compose-Zustand vor: Er kann
    // bei offenem Skin-Menü eintreffen, und die drei neuen Skins sollen
    // dann sofort dastehen statt erst beim nächsten Öffnen.
    var patronOwned by remember { mutableStateOf(store.patronOwned) }
    // Ebenfalls als Zustand: Wer waehrend der Sitzung werbefrei kauft,
    // soll die Goenner-Zeile sofort in ihrer ehrlichen Fassung sehen
    // (siehe CollectionOverlay) — nicht erst beim naechsten Start.
    var adsRemoved by remember { mutableStateOf(store.adsRemoved) }

    // Texte, die in Ereignis-Handlern gebraucht werden: Lesen geht nur
    // waehrend der Zusammensetzung, gebraucht werden sie im Moment eines
    // Treffers oder des Todes. Also einmal hier, dann als reine Werte.
    val taunter = rememberTaunter()
    val bannerChainText = stringResource(Res.string.banner_chain)
    val bannerRecordText = stringResource(Res.string.banner_record)
    val bannerStageText = stringResource(Res.string.banner_stage)
    var frameTick by remember { mutableLongStateOf(0L) }
    var phase by remember { mutableStateOf(GamePhase.READY) }
    var score by remember { mutableIntStateOf(0) }
    var bestScore by remember { mutableIntStateOf(store.bestScore) }
    // Einstellungs-Overlay hinter dem Zahnrad: Ton, Erinnerung, Hilfe,
    // Werbe-Kauf und Datenschutz.
    var showSettings by remember { mutableStateOf(false) }
    // == AP-14 bedienung ==
    // Die Game-Over-Leiste ist gesperrt, solange OVER jünger ist als
    // GAME_OVER_BAR_LOCK_SECONDS. Gemessen an der Spielzeit (game.elapsed),
    // nicht an der Uhr (Plan 8.7). frameTick hält die Rechnung im Takt der
    // Frames; neu gezeichnet wird nur, wenn der Wert wirklich kippt.
    val overBarLocked by remember {
        derivedStateOf {
            frameTick
            phase == GamePhase.OVER && game.elapsed < GAME_OVER_BAR_LOCK_SECONDS
        }
    }
    val overRestartLocked by remember {
        derivedStateOf {
            frameTick
            phase == GamePhase.OVER && game.elapsed < TimingGame.RESTART_LOCK_SECONDS
        }
    }
    // == /AP-14 ==
    // Der Rahmen der Score-Karte als vierte Sammlung. null heisst "nie
    // gewaehlt" und ist etwas anderes als SCHLICHT: Ohne Wahl traegt die
    // Karte automatisch die hoechste verdiente Stufe.
    var cardFrame by remember { mutableStateOf(store.selectedCardFrame) }
    var selectedEpithet by remember { mutableStateOf(store.selectedEpithet) }
    var leaderboardName by remember { mutableStateOf(store.leaderboardName) }
    var leaderboardJoined by remember { mutableStateOf(store.leaderboardConsent == true) }
    var showLeaderboard by remember { mutableStateOf(false) }
    // Beim Start und wenn die Uhr etwas gebracht hat: Sie sendet nie selbst.
    LaunchedEffect(publicLeaderboard, store.syncRevision) {
        publicLeaderboard?.catchUp(deviceCalendar().epochDay, store.stats())
    }
    var isNewRecord by remember { mutableStateOf(false) }
    var taunt by remember { mutableStateOf("") }
    var showPerfect by remember { mutableStateOf(false) }
    // == AP-23 nebel ==
    // BLIND!-Pop nach einem gewerteten Blindtreffer, mit dessen Punkten.
    var showBlind by remember { mutableStateOf(false) }
    var blindPoints by remember { mutableIntStateOf(1) }
    // Wo getroffen wurde (Winkel) und bei welchem Treffer: Der Pop bleibt
    // an der Trefferstelle stehen, während der Vogel weiterfliegt.
    var blindAngle by remember { mutableFloatStateOf(0f) }
    var blindHits by remember { mutableIntStateOf(-1) }
    // == /AP-23 ==
    var perfectPoints by remember { mutableIntStateOf(2) }
    var hitCalloutProgress by remember { mutableFloatStateOf(0f) }
    var bannerText by remember { mutableStateOf("") }
    var bannerAlpha by remember { mutableFloatStateOf(1f) }
    var showHelp by remember { mutableStateOf(false) }
    var soundOn by remember { mutableStateOf(!store.soundMuted) }
    var vibrationOn by remember { mutableStateOf(store.vibrationOn) }
    var dailyMode by remember { mutableStateOf(false) }
    // == AP-22 start ==
    // dailyMode heißt seit AP-22 „DAILY ist scharf“: DAILY schaltet nur
    // noch um, gestartet wird per Tap im Grün (Plan 8.6 #4).
    // Die einmalige DAILY-Karte (DailyIntroCard).
    var showDailyIntro by remember { mutableStateOf(false) }
    // Stützräder (Hand, Leuchten, keine Zielzeile) für die ersten
    // START_COACH_RUNS Läufe. Nachgezogen bei jedem Phasenwechsel (ein
    // Lauf wurde gezählt) und nach jedem Abgleich (die Uhr zählt mit).
    var trainingWheels by remember { mutableStateOf(startCoachActive(store.runCount)) }
    LaunchedEffect(phase, store.syncRevision) {
        trainingWheels = startCoachActive(store.runCount)
    }
    val density = LocalDensity.current
    val notYetText = stringResource(Res.string.start_not_yet)
    val notYetMeasurer = rememberTextMeasurer()
    val baseNotYetStyle = ScoreShadowStyle
    val layoutDirection = LocalLayoutDirection.current
    // == /AP-22 ==
    var skin by remember { mutableStateOf(store.selectedSkin) }
    // Die Kulisse ist die zweite Sammlung: kein Tagespass, kein
    // Verfallsdatum — deshalb reicht ein schlichter Zustand.
    var scene by remember { mutableStateOf(store.selectedScene) }
    // Und das Ton-Set als dritte Sammlung — dieselbe Bauart, nur hört
    // man sie, statt sie zu sehen.
    var sound by remember { mutableStateOf(store.selectedSound) }
    var trail by remember { mutableStateOf(store.selectedTrail) }

    // Der Kulissenname und die Rekord-Feier stehen auch auf der geteilten
    // Karte. Die Karte kennt aber keine Ressourcen — sie bekommt jede
    // Zeile fertig gereicht (siehe renderScoreCard).
    val sceneNameText = sceneTitle(scene)
    val newRecordText = stringResource(Res.string.new_record)
    // Der per Spot geliehene Skin, Welt und Ton-Set des heutigen Tages (null = keiner).
    var skinPass by remember {
        mutableStateOf(store.skinPassFor(deviceCalendar().epochDay))
    }
    var scenePass by remember {
        mutableStateOf(store.scenePassFor(deviceCalendar().epochDay))
    }
    var soundPass by remember {
        mutableStateOf(store.soundPassFor(deviceCalendar().epochDay))
    }
    var trailPass by remember {
        mutableStateOf(store.trailPassFor(deviceCalendar().epochDay))
    }
    var showSkins by remember { mutableStateOf(false) }
    var collectionCalendar by remember { mutableStateOf(initialCalendar) }
    // Liegt in der Sammlung etwas Neues, das noch niemand angesehen hat?
    // Gefüllt ab AP-15, bis dahin immer false (Plan 8.3).
    var collectionHasNew by remember { mutableStateOf(false) }
    // == AP-15 sammlung ==
    // Die NEU-Kacheln der Sammlung (siehe CollectionSeen): Sie tragen den
    // roten Punkt am Taster, das Banner „NEUE WELTEN“ und die Schilder im
    // Raster. Nachgezogen bei jedem Phasenwechsel (ein Lauf kann etwas
    // freigeschaltet haben) und nach jedem Abgleich (die Uhr auch).
    var collectionNew by remember { mutableStateOf(emptySet<String>()) }
    // Mit welchem Reiter die Sammlung aufgeht: DOTTIE über den Taster, WELT
    // über das Banner.
    var collectionTab by remember { mutableStateOf(CollectionTab.VOGEL) }
    fun refreshCollection() {
        collectionNew = store.collectionNew()
        collectionHasNew = collectionNew.isNotEmpty()
    }
    LaunchedEffect(phase, store.syncRevision) { refreshCollection() }
    // == /AP-15 ==
    // Statistik-Seite: Zahlen und Ziele werden beim Öffnen einmal
    // gerechnet und festgehalten. Pro Frame nachzurechnen wäre für eine
    // Seite, die stillsteht, solange sie offen ist, reine Verschwendung.
    var showStats by remember { mutableStateOf(false) }
    var statsSnapshot by remember { mutableStateOf(store.stats()) }
    var statsGoals by remember { mutableStateOf(emptyList<Goal>()) }
    // Das nächstliegende Ziel für die Zeile im Game-Over — gefüllt in dem
    // Moment, in dem der Lauf gezählt ist, damit der Balken den gerade
    // beendeten Lauf schon enthält.
    var nextGoal by remember { mutableStateOf<Goal?>(null) }
    // Versteckte Diagnose-Zeile (langer Druck auf den Titel).
    var showDiagnostics by remember { mutableStateOf(false) }
    // Was der letzte Lauf geöffnet hat, mit Namen; der Saison-Skin steht
    // für sich, weil ihn die NEU-Markierung nicht kennt.
    var unlocksThisRun by remember { mutableStateOf(emptyList<RunUnlock>()) }
    var seasonSkinThisRun by remember { mutableStateOf(false) }
    var newMedalThisRun by remember { mutableStateOf(false) }
    // Der Twist, den dieses Game-Over erklärt — null, wenn der Lauf
    // nichts Neues gebracht hat oder alles Neue schon einmal erklärt
    // wurde. Gefüllt beim Tod, siehe GameEventDied.
    var twistToExplain by remember { mutableStateOf<Twist?>(null) }
    // == AP-11 todesursache ==
    // Warum der letzte Lauf endete — ein Spiegel von game.lastDeathCause,
    // den die Game-Loop pro Frame nachzieht. Als Compose-Zustand, weil
    // die Anzeige am Ring und im Game-Over sonst nicht neu zeichnet.
    var deathCause by remember { mutableStateOf(de.robinrehbein.punkt.game.DeathCause.NONE) }
    // Steht bei diesem Tod "BOMBE = NIE TIPPEN" dabei? Einmal pro Gerät.
    var bombLesson by remember { mutableStateOf(false) }
    // == /AP-11 ==
    var dailyBestToday by remember {
        mutableIntStateOf(store.dailyBestFor(deviceCalendar().epochDay))
    }
    var dailyStreak by remember {
        mutableIntStateOf(store.dailyStreakPreviewFor(deviceCalendar().epochDay))
    }
    // Der heutige Tageslauf ist gespielt: Der DAILY-Taster wird golden.
    // Nachgezogen in refreshReadyDayState — also nach Lauf, Mitternacht,
    // Rückkehr in die App und Abgleich. „Ab heute“ statt „heute“ wie bei
    // den Erinnerungen: Mit zurückgestellter Uhr zählt kein neuer Lauf.
    var dailyDone by remember {
        mutableStateOf(store.hasPlayedDailyOnOrAfter(deviceCalendar().epochDay))
    }
    var reminderOn by remember { mutableStateOf(store.reminderEnabled) }

    // ===== Wiederkehr (ab v2.36) =====
    // Nutzungsstatistik: gesendet wird nur mit Einwilligung, und nur, wenn
    // die Plattform überhaupt messen kann. Die Plattform prüft selbst noch
    // einmal — doppelt hält hier besser als einmal zu wenig.
    var analyticsOn by remember { mutableStateOf(store.analyticsConsent == true) }
    fun track(event: AnalyticsEvent) {
        if (currentHooks.analyticsSupported && store.analyticsConsent == true) currentHooks.onAnalytics(event)
    }
    fun flushEarlyFunnel() {
        if (!currentHooks.analyticsSupported || store.analyticsConsent != true || store.earlyFunnelSent) return
        store.consumeEarlyFunnelSummary()?.let { summary ->
            track(Telemetry.earlyFunnelSummary(summary.runs, summary.bestEarlyScore, summary.topCause))
        }
    }
    // Die Tagesaufgaben des heutigen Tages und was der letzte Lauf daran
    // bewegt hat (für die Zeilen im Game-Over).
    var missionDay by remember { mutableStateOf(store.missionDayFor(deviceCalendar().epochDay)) }
    var missionsDoneThisRun by remember { mutableStateOf(emptyList<Mission>()) }
    var missionsAllDoneThisRun by remember { mutableStateOf(false) }
    var jokerEarnedThisRun by remember { mutableStateOf(false) }
    var jokerUsedThisRun by remember { mutableStateOf(false) }
    var dailyStreakExtendedThisRun by remember { mutableStateOf(false) }
    var dailyBestBeatenThisRun by remember { mutableStateOf(false) }
    var jokers by remember { mutableIntStateOf(store.streakJokers) }
    // Kann ein Spot die Daily-Serie heute noch retten? Nachgezogen bei
    // jedem Eintritt in den Startbildschirm.
    var rescuable by remember { mutableStateOf(false) }
    var rescuableStreak by remember { mutableIntStateOf(store.dailyStreak) }
    var rescueShownTracked by remember { mutableStateOf(false) }
    // Die offene Frage-Karte und die in dieser Sitzung weggeklickten.
    var prompt by remember { mutableStateOf<Prompt?>(null) }
    var dismissedPrompts by remember { mutableStateOf(emptySet<Prompt>()) }
    // „Knapp daneben": wie weit der tödliche Tap danebenlag.
    var deathMissSeconds by remember { mutableFloatStateOf(0f) }
    var deathMissNear by remember { mutableStateOf(false) }

    /**
     * Frischt alle Tagespaesse auf und holt nicht mehr gedeckte Auswahlen
     * zurueck auf KLASSIK bzw. WIESE. Noetig, weil die Paesse um Mitternacht
     * verfallen und eine Sitzung diesen Wechsel ueberleben kann.
     */
    fun refreshDayPasses(today: Long) {
        val currentStats = store.stats()
        val sPass = store.skinPassFor(today)
        skinPass = sPass
        if (!SkinPaint.isUnlocked(skin, currentStats) && skin != sPass) {
            skin = SkinId.KLASSIK
            store.resetExpiredSkinFallback()
        }
        val scPass = store.scenePassFor(today)
        scenePass = scPass
        if (!ScenePaint.isUnlocked(scene, currentStats) && scene != scPass) {
            scene = SceneId.WIESE
            store.resetExpiredSceneFallback()
        }
        val soPass = store.soundPassFor(today)
        soundPass = soPass
        if (!SoundBank.isUnlocked(sound, currentStats) && sound != soPass) {
            sound = SoundSetId.KLASSIK
            store.resetExpiredSoundFallback()
            sounds.soundSet = SoundSetId.KLASSIK
        }
        val tPass = store.trailPassFor(today)
        trailPass = tPass
        if (!TrailPaint.isUnlocked(trail, currentStats) && trail != tPass) {
            trail = TrailId.KEINE
            store.resetExpiredTrailFallback()
        }
    }

    DisposableEffect(Unit) {
        onDispose { sounds.release() }
    }

    // Der Abgleich haengt am Lebenszyklus statt an der Composition: Beim
    // Zurueckkehren in die App soll er neu ziehen, und im Hintergrund
    // soll kein Listener offen bleiben.
    // Beim Start prüfen, ob die gespeicherte Auswahl heute noch gilt.
    // Die Ziel-Zeile des Startbildschirms wird beim Eintritt in READY
    // gerechnet und nicht pro Frame: Sie ändert sich nur durch einen Lauf,
    // und genau danach steht sie hier wieder an. Der Kalender wird dabei
    // frisch abgelesen — daran hängt, ob ein Saison-Ziel überhaupt gilt.
    fun refreshStreakRescue(today: Long) {
        rescuableStreak = store.dailyStreak
        val state = resolveStreakRescueUiState(
            adsEnabled = currentHooks.adsEnabled,
            rewardedReady = currentHooks.rewardedReady,
            storeRescuable = store.streakRescuableFor(today),
            shownTracked = rescueShownTracked,
            phase = phase,
            promptIsRescue = prompt == Prompt.RESCUE
        )
        rescuable = state.bannerVisible
        rescueShownTracked = state.shownTracked
        if (state.shouldRequestRewarded) {
            currentHooks.onRewardedNeeded()
        }
        if (state.shouldTrackShown) {
            track(Telemetry.streakRescue("shown", rescuableStreak))
        }
        if (state.shouldDismissPrompt) {
            prompt = null
        }
    }

    fun refreshReadyDayState() {
        val now = runState.readClock()
        clockTracker.sync(now)
        val today = now.epochDay
        store.settleClock(today)
        refreshDayPasses(today)
        val wheels = startCoachActive(store.runCount)
        trainingWheels = wheels
        dailyBestToday = store.dailyBestFor(today)
        dailyStreak = store.dailyStreakPreviewFor(today)
        dailyDone = store.hasPlayedDailyOnOrAfter(today)
        missionDay = store.missionDayFor(today)
        jokers = store.streakJokers
        nextGoal = if (wheels) {
            null
        } else {
            Progress.nextGoal(
                stats = store.stats(),
                month = runState.month,
                seasonDays = store.seasonDaysFor(runState.month, runState.year),
                currentDailyStreak = store.dailyStreakPreviewFor(runState.epochDay)
            )
        }
        refreshStreakRescue(today)
    }

    var lastAdOfferState by remember { mutableStateOf(hooks.adsEnabled to hooks.rewardedReady) }
    LaunchedEffect(hooks.adsEnabled, hooks.rewardedReady) {
        val current = hooks.adsEnabled to hooks.rewardedReady
        if (lastAdOfferState == current) return@LaunchedEffect
        lastAdOfferState = current
        refreshStreakRescue(deviceCalendar().epochDay)
    }

    LaunchedEffect(Unit) {
        refreshDayPasses(deviceCalendar().epochDay)
        flushEarlyFunnel()
        if (currentHooks.reminderSupported) {
            currentHooks.onSyncReminder { aktiv -> reminderOn = aktiv }
        }
    }

    // Über eine Erinnerung geöffnet? Das zählt für die Messung, ob die
    // Erinnerung überhaupt jemanden zurückholt.
    LaunchedEffect(hooks.openedFromReminder, hooks.openedFromReminderSeq) {
        val kind = hooks.openedFromReminder?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        track(Telemetry.reminderOpened(kind))
    }

    // Beim Eintritt in den Startbildschirm: Aufgaben des Tages (Mitternacht
    // kann dazwischen liegen), Joker, Rettungs-Angebot und höchstens eine
    // Frage. Nach einem Abgleich ebenso — die Uhr kann die Serie verändert
    // haben.
    LaunchedEffect(phase, store.syncRevision) {
        if (phase != GamePhase.READY) return@LaunchedEffect
        refreshReadyDayState()
        if (canPresentAutoPrompt(
                phase = phase,
                currentPrompt = prompt,
                overlayOpen = showDailyIntro || showSettings || showHelp || showStats || showSkins
            )
        ) {
            prompt = nextPrompt(
                reminderSupported = currentHooks.reminderSupported,
                reminderEnabled = store.reminderEnabled,
                reminderAsked = store.reminderAsked,
                dailyPlayedEver = store.dailyDay > 0L,
                analyticsSupported = currentHooks.analyticsSupported,
                analyticsAnswered = store.analyticsConsent != null,
                runCount = store.runCount,
                dismissed = dismissedPrompts
            )
        }
    }

    // Ein Play-Kauf oder Widerruf schreibt am Bildschirm vorbei in den
    // Speicher (BillingManager). Ueber entitlementRevision ziehen Sammlung
    // und Game-Over noch in derselben Sitzung nach, statt erst beim
    // naechsten Start.
    LaunchedEffect(store.entitlementRevision) {
        if (store.entitlementRevision == 0) return@LaunchedEffect
        patronOwned = store.patronOwned
        adsRemoved = store.adsRemoved
        if (phase == GamePhase.READY) {
            refreshReadyDayState()
        } else {
            val today = deviceCalendar().epochDay
            refreshDayPasses(today)
            refreshStreakRescue(today)
        }
        refreshCollection()
        if (showStats) {
            val now = deviceCalendar()
            statsSnapshot = store.stats()
            statsGoals = Progress.nextGoals(
                stats = statsSnapshot,
                month = now.month,
                seasonDays = store.seasonDaysFor(now.month, now.year),
                currentDailyStreak = store.dailyStreakPreviewFor(now.epochDay)
            )
        }
    }

    // Ein Abgleich mit der Uhr schreibt am Bildschirm vorbei in den
    // Speicher — die Zustände oben lesen ihn nur beim Erzeugen. Also
    // alles Angezeigte nachziehen, sobald ein Merge etwas übernommen hat
    // (GameStore.syncRevision); die Uhr tut am Ende ihres applySync
    // dasselbe. Ohne das stünden Rekord, Tagesbest, Serie, Skin, Kulisse
    // und Ton-Set bis zum nächsten Lauf-Ende auf dem alten Stand.
    LaunchedEffect(store.syncRevision) {
        // Der erste Durchlauf gehört noch zum Aufbau: Da stehen die Werte
        // schon frisch aus dem Speicher.
        if (store.syncRevision == 0) return@LaunchedEffect
        val now = deviceCalendar()
        val previousBest = bestScore
        bestScore = store.bestScore
        val dailyDay = dailyDisplayEpochDay(phase, dailyMode, runState.epochDay, now.epochDay)
        dailyBestToday = store.dailyBestFor(dailyDay)
        dailyStreak = store.dailyStreakPreviewFor(dailyDay)
        if (phase != GamePhase.READY) {
            refreshStreakRescue(now.epochDay)
        }
        scene = store.selectedScene
        sound = store.selectedSound
        sounds.soundSet = sound
        skin = store.selectedSkin
        trail = store.selectedTrail
        leaderboardName = store.leaderboardName
        // Der Abgleich kann eine hier ungedeckte Wahl hinterlassen (ein
        // abgelaufener Tagespass zum Beispiel) — refreshDayPasses holt sie
        // zurück auf KLASSIK/WIESE.
        refreshDayPasses(now.epochDay)
        val wheels = startCoachActive(store.runCount)
        trainingWheels = wheels
        nextGoal = if (wheels) {
            null
        } else {
            Progress.nextGoal(
                stats = store.stats(),
                month = now.month,
                seasonDays = store.seasonDaysFor(now.month, now.year),
                currentDailyStreak = store.dailyStreakPreviewFor(now.epochDay)
            )
        }
        if (showStats) {
            statsSnapshot = store.stats()
            statsGoals = Progress.nextGoals(
                stats = statsSnapshot,
                month = now.month,
                seasonDays = store.seasonDaysFor(now.month, now.year),
                currentDailyStreak = store.dailyStreakPreviewFor(now.epochDay)
            )
            missionDay = store.missionDayFor(now.epochDay)
            jokers = store.streakJokers
        }
        // Der Rekord kann gerade gewachsen sein. Lief die Live-Feier schon
        // gegen den alten, kleineren Wert, war sie verfrüht — dann darf
        // sie noch einmal kommen, sobald der Punkt den echten Rekord
        // wirklich überholt.
        val reconciled = reconcileRecordStateOnSync(
            phase = game.phase,
            runScore = game.score,
            previousBestScore = previousBest,
            syncedBestScore = bestScore,
            recordCelebrated = bannerState.recordCelebrated,
            isNewRecord = isNewRecord,
            newMedalThisRun = newMedalThisRun
        )
        bannerState.recordCelebrated = reconciled.recordCelebrated
        isNewRecord = reconciled.isNewRecord
        newMedalThisRun = reconciled.newMedalThisRun
        if (reconciled.recomputeTaunt) {
            taunt = taunter(game.score, bestScore, false)
        }
    }

    // Vor jedem Lauf-Start: Tag fixieren und die Zufallsquelle passend zum
    // Modus setzen — die Daily bekommt den Tages-Seed, damit jeder Versuch
    // des Tages dieselbe Zonen-Abfolge spielt.
    fun prepareRun() {
        // Tag, Monat, Jahr und Stunde kommen aus derselben Ablesung —
        // sonst könnte ein Lauf um Mitternacht seinen Tag aus dem einen
        // und seinen Monat aus dem anderen Datum bekommen.
        val now = runState.readClock()
        clockTracker.sync(now)
        val today = now.epochDay
        // Jeder Lauf-Start ist auch der Moment, den Tagespass nachzuziehen.
        refreshDayPasses(today)
        when {
            dailyMode -> game.reseed(DailyChallenge.seedFor(today))
            runSeed != null -> game.reseed(runSeed)
            else -> game.reseedSystem()
        }
    }

    // Banner mit Priorität: Ein wichtigeres Banner ("REKORD GEKNACKT!")
    // wird nicht von einem beiläufigen ("NOCH EINE!") überschrieben.
    fun showBanner(text: String, seconds: Float, priority: Int) {
        if (bannerState.timeLeft > 0f && bannerState.priority > priority) return
        bannerText = text
        bannerState.timeLeft = seconds
        bannerState.priority = priority
        bannerAlpha = 1f
    }

    // == AP-14 bedienung ==
    // Zurück in den Startbildschirm: MENÜ in der Game-Over-Leiste und die
    // Zurück-Geste im Game-Over rufen dasselbe.
    fun backToMenu() {
        dailyMode = false
        dailyStreakExtendedThisRun = false
        dailyBestBeatenThisRun = false
        if (currentHooks.showRemoveAdsNudge) currentHooks.onDismissRemoveAdsNudge()
        game.reset()
        // Auch die Effekte zurücksetzen — sonst läuft die
        // Sturz-Animation weiter und der Vogel fehlt im
        // Startbild, obwohl er dort wieder kreisen soll.
        fx.reset()
        phase = GamePhase.READY
        score = 0
        deathCause = de.robinrehbein.punkt.game.DeathCause.NONE
        showPerfect = false
        showBlind = false
        hitCalloutProgress = 0f
        blindHits = -1
        bannerState.timeLeft = 0f
        bannerText = ""
        bannerAlpha = 1f
        bannerState.lastStage = 0
        bannerState.recordCelebrated = false
        isNewRecord = false
        taunt = ""
        bombLesson = false
        deathMissSeconds = 0f
        deathMissNear = false
    }
    // == /AP-14 ==

    /**
     * Verbucht den laufenden Versuch — der gemeinsame Weg für den Tod
     * ([GameEventDied]) und für den Abbruch durch den Hintergrund. Hier
     * steht, was der Lauf WERT ist: Speicher, Bestenlisten, Abgleich, die
     * Messung des Fortschritts und die Anzeigen daraus. Was der TOD ist
     * (Effekte, Spott, Lektionen, Werbung, runEnd), bleibt beim Aufrufer.
     */
    fun bankCurrentRun(): BankedRun {
        val banked = store.bankRun(
            FinishedRun(
                epochDay = runState.epochDay,
                month = runState.month,
                year = runState.year,
                facts = RunFacts(
                    score = game.score,
                    perfectHits = runState.perfectHits,
                    maxPerfectStreak = runState.maxPerfect,
                    blindHits = runState.blindHits,
                    daily = dailyMode
                )
            )
        )
        bestScore = store.bestScore
        missionDay = banked.missions.day
        jokers = store.streakJokers
        if (dailyMode) {
            dailyBestToday = store.dailyBestFor(runState.epochDay)
            dailyStreak = store.dailyStreakPreviewFor(runState.epochDay)
            currentHooks.onSubmitDaily(game.score)
        }
        currentHooks.onSubmitBest(game.score)
        if (publicLeaderboard != null) {
            val statsNow = store.stats()
            val dayNow = runState.epochDay
            scope.launch { publicLeaderboard.catchUp(dayNow, statsNow) }
        }
        if (banked.firstDailyToday) {
            track(Telemetry.dailyEnd(game.score, store.dailyStreak, banked.dailyJokersUsed))
        }
        banked.missions.completed.forEach { i ->
            track(
                Telemetry.missionDone(
                    banked.missions.day.missions[i],
                    banked.missions.day.tier,
                    banked.missions.allDoneNow
                )
            )
        }
        if (banked.missions.jokerEarned) {
            track(Telemetry.jokerEarned("missions", store.streakJokers))
        }
        if (banked.skinUnlocked) track(Telemetry.skinUnlocked(store.runCount))
        // Jeder verbuchte Lauf ist ein moeglicher neuer Stand fuer die Uhr.
        // Ohne Aenderung ist der Aufruf ein No-op.
        currentHooks.onPublishSync()
        return banked
    }

    // Ein Schritt der Spiel-Loop: bei dt > 0 laufen Physik und Uhren fort,
    // bei dt == 0f wird nur der Event-Puffer geleert — so kommen Ton und
    // Haptik noch im selben Touch-Event statt erst im naechsten Frame
    // (16-33 ms spaeter), genau wie auf der Uhr (WearGameController.tap).
    // Wie TimingGame.update deckeln wir dt auf MAX_DELTA, damit Effekte,
    // Banner, Himmel und Todes-Animation bei Frame-Spruengen oder nach dem
    // Hintergrund nie vor der Physik weglaufen.
    fun stepFrame(rawDt: Float) {
        val dt = if (rawDt.isFinite()) rawDt.coerceIn(0f, TimingGame.MAX_DELTA) else 0f
        val events = game.update(dt)
        fx.flashAlpha = (fx.flashAlpha - dt * 3.5f).coerceAtLeast(0f)
        // == AP-11 todesursache ==
        // Gleiche Werte lösen keine Neuzusammensetzung aus.
        deathCause = game.lastDeathCause
        // == /AP-11 ==
        fx.shakeTime = (fx.shakeTime - dt).coerceAtLeast(0f)
        // == AP-22 start ==
        fx.trainingWheels = trainingWheels
        advanceStartCoach(fx, game, dt)
        // Die Zielzeile fällt während der Stützräder weg, auch im
        // Game-Over (Plan 8.6 #7). Gleiche Werte lösen keine
        // Neuzusammensetzung aus.
        if (trainingWheels) nextGoal = null
        // == /AP-22 ==
        fx.celebrateTime = (fx.celebrateTime - dt).coerceAtLeast(0f)
        advanceHitBursts(fx, dt)
        // == AP-23 nebel ==
        de.robinrehbein.punkt.ui.world.trackFog(fx, game, dt)
        showBlind = de.robinrehbein.punkt.ui.world.isBlindPopShown(game)
        if (showBlind && blindHits != game.hits) {
            blindHits = game.hits
            blindAngle = game.angle
            blindPoints = blindBonusPoints(game)
        }
        // == /AP-23 ==
        if (fx.deathTime >= 0f) fx.deathTime += dt
        bannerState.timeLeft = (bannerState.timeLeft - dt).coerceAtLeast(0f)
        if (bannerState.timeLeft <= 0f && bannerText.isNotEmpty()) {
            bannerText = ""
            bannerAlpha = 1f
        } else if (bannerText.isNotEmpty()) {
            bannerAlpha = (bannerState.timeLeft / BANNER_FADE_SECONDS).coerceIn(0f, 1f)
        }

        var twistUnlockedThisFrame = false
        events.forEach { event ->
            when (event) {
                is GameEventStarted -> {
                    if (currentHooks.showRemoveAdsNudge) currentHooks.onDismissRemoveAdsNudge()
                    // Auch beim Sofort-Neustart aus dem Game-Over:
                    // Banner, Stufen-Zähler und Rekord-Feier auf Anfang.
                    bannerState.lastStage = 0
                    bannerState.recordCelebrated = false
                    bannerState.timeLeft = 0f
                    bannerText = ""
                    bannerAlpha = 1f
                    runState.maxPerfect = 0
                    runState.perfectHits = 0
                    runState.blindHits = 0
                    missionsDoneThisRun = emptyList()
                    missionsAllDoneThisRun = false
                    jokerEarnedThisRun = false
                    jokerUsedThisRun = false
                    dailyStreakExtendedThisRun = false
                    dailyBestBeatenThisRun = false
                    runState.unlockedTwists.clear()
                    unlocksThisRun = emptyList()
                    seasonSkinThisRun = false
                    newMedalThisRun = false
                    isNewRecord = false
                    taunt = ""
                    twistToExplain = null
                    bombLesson = false
                    deathMissSeconds = 0f
                    deathMissNear = false
                    fx.deathTime = -1f
                    fx.skyPhase = -1f
                    fx.hitBursts.clear()
                    fx.zoneSpawnAge = -1f
                    fx.thudPuffAge = -1f
                    blindHits = -1
                    // == AP-22 start ==
                    // Beim READY-Treffer spielt der Treffer-Ton,
                    // nicht zusätzlich der Start (Plan 8.5 AP-22).
                    // Der Sofort-Neustart aus dem Game-Over hat
                    // keinen Treffer und behält den Start-Ton.
                    if (events.none { it is GameEventHit || it is GameEventPerfectHit }) {
                        sounds.start()
                    }
                    // == /AP-22 ==
                }
                // == AP-22 start ==
                is GameEventNotYet -> {
                    // Tap daneben im Startbildschirm: kostet nichts,
                    // sagt aber „NOCH NICHT“ und tickt (Plan 3.1).
                    fx.notYetTime = NOT_YET_SECONDS
                    feedback.tap()
                }
                // == /AP-22 ==
                is GameEventHit -> {
                    feedback.score()
                    sounds.hit(game.score)
                    fx.zoneSpawnAge = 0f
                    fx.addHitBurst(
                        angle = game.angle,
                        kind = if (game.lastHitBlind) HitKind.BLIND else HitKind.NORMAL
                    )
                    if (game.lastHitBlind) runState.blindHits++
                }
                is GameEventPerfectHit -> {
                    feedback.perfect()
                    sounds.perfect(game.perfectStreak)
                    fx.zoneSpawnAge = 0f
                    fx.addHitBurst(
                        angle = game.angle,
                        kind = HitKind.PERFECT,
                        streak = game.perfectStreak
                    )
                    perfectPoints = game.lastHitPoints
                    runState.maxPerfect = max(runState.maxPerfect, game.perfectStreak)
                    runState.perfectHits++
                }
                is GameEventChainNext -> {
                    showBanner(bannerChainText, 1.2f, priority = 1)
                    sounds.chain()
                }
                is GameEventTwistUnlocked -> {
                    twistUnlockedThisFrame = true
                    // Kein Text mehr mitten im Lauf: Während der
                    // Punkt kreist, klebt der Blick am Ring —
                    // gelesen hat das Banner niemand, und für
                    // Stammspieler war es in jedem Lauf dasselbe
                    // Rauschen. Erklärt wird jetzt im Game-Over,
                    // einmal je Twist (siehe TwistLessons).
                    // Fanfare, Haptik und Konfetti laufen gesammelt
                    // nach der Ereignisschleife (resolveRunCelebration),
                    // damit sie einen gleichzeitigen Live-Rekord nicht
                    // doppelt übertönen.
                    runState.unlockedTwists.add(event.twist)
                }
                is GameEventDied -> {
                    feedback.death()
                    sounds.death()
                    fx.flashAlpha = 1f
                    fx.shakeTime = 0.4f
                    fx.celebrateTime = 0f
                    fx.zoneSpawnAge = -1f
                    fx.deathTime = 0f
                    // == AP-11 todesursache ==
                    deathCause = game.lastDeathCause
                    bombLesson = deathCause == de.robinrehbein.punkt.game.DeathCause.TRAP &&
                        !store.bombLessonSeen
                    // == /AP-11 ==
                    deathMissSeconds = game.lastMissSeconds
                    deathMissNear = game.lastMissWasNear
                    val banked = bankCurrentRun()
                    val previousBest = banked.previousBest
                    newMedalThisRun = MedalPaint.isUpgrade(game.score, previousBest)
                    isNewRecord = banked.newRecord
                    if (store.runCount <= 5 && !store.earlyFunnelSent) {
                        store.recordEarlyRun(game.score, game.lastDeathCause)
                    }
                    dailyStreakExtendedThisRun = banked.firstDailyToday
                    dailyBestBeatenThisRun = banked.dailyBestBeaten
                    jokerUsedThisRun = banked.dailyJokersUsed > 0
                    val missions = banked.missions
                    missionsDoneThisRun = missions.completed.map { missions.day.missions[it] }
                    missionsAllDoneThisRun = missions.allDoneNow
                    jokerEarnedThisRun = missions.jokerEarned
                    unlocksThisRun = banked.unlocks
                    seasonSkinThisRun = banked.seasonSkinUnlocked
                    track(
                        Telemetry.runEnd(
                            score = game.score,
                            hits = game.hits,
                            cause = game.lastDeathCause,
                            missSeconds = game.lastMissSeconds,
                            daily = dailyMode,
                            runNumber = store.runCount,
                            bestBefore = previousBest,
                            newRecord = isNewRecord,
                            maxPerfectStreak = runState.maxPerfect,
                            activeTwists = game.activeTwists.toSet(),
                            skin = skin.name
                        )
                    )
                    // Erst zählen, dann zielen: Der Balken im
                    // Game-Over zeigt den Stand NACH diesem Lauf.
                    trainingWheels = startCoachActive(store.runCount)
                    nextGoal = if (trainingWheels) {
                        null
                    } else {
                        Progress.nextGoal(
                            stats = store.stats(),
                            month = runState.month,
                            seasonDays = store.seasonDaysFor(runState.month, runState.year),
                            currentDailyStreak = store.dailyStreakPreviewFor(runState.epochDay)
                        )
                    }
                    taunt = taunter(game.score, previousBest, isNewRecord)
                    // Einer je Tod, einmal je Twist: zuerst einer, der an
                    // der Zone des Todes wirkte (die Engine lässt
                    // activeTwists bis zum Neustart stehen), sonst der
                    // erste noch unerklärte dieses Laufs. Der Rest
                    // wartet auf die nächsten Tode — das Game-Over
                    // bleibt ruhig. Die Daily zählt dabei wie
                    // jeder andere Lauf.
                    twistToExplain = store.twistToExplain(
                        runState.unlockedTwists,
                        diedInTrap = game.lastDeathCause == de.robinrehbein.punkt.game.DeathCause.TRAP,
                        activeAtDeath = game.activeTwists.toSet()
                    )
                }
                is GameEventSettled -> {
                    twistToExplain?.let { store.markTwistExplained(it) }
                    if (bombLesson) store.takeBombLesson()
                    if (game.lastDeathCause != de.robinrehbein.punkt.game.DeathCause.TRAP &&
                        scene != SceneId.WELTRAUM
                    ) {
                        fx.thudPuffAge = 0f
                        fx.thudPuffAngle = game.angle
                    }
                    // Der Rekord-Jingle lief meist schon live im Lauf;
                    // sonst (z. B. allererster Lauf) kommt er jetzt —
                    // samt passender Haptik, damit er die Todes-Vibration
                    // nicht schon beim Aufprall abschneidet.
                    if (isNewRecord && !bannerState.recordCelebrated) {
                        bannerState.recordCelebrated = true
                        feedback.newRecord()
                        sounds.newRecord()
                    } else {
                        feedback.thud()
                        sounds.thud()
                    }
                    // Tot ist tot: Jedes Game-Over ist endgültig, also
                    // darf hier auch ein Interstitial kommen — wie oft,
                    // entscheidet allein das Gate. Die Daily bleibt
                    // ausgenommen, sie ist der ruhige Tageslauf.
                    if (!dailyMode) {
                        currentHooks.onRunEnded()
                    }
                    currentHooks.onRunMilestone(
                        game.score,
                        isNewRecord,
                        if (dailyStreakExtendedThisRun) dailyStreak else 0,
                        store.runCount
                    )
                }
                else -> Unit
            }
        }

        advanceSkyPhase(fx, game, dt)

        val celebration = resolveRunCelebration(
            phase = game.phase,
            score = game.score,
            bestScore = bestScore,
            recordCelebrated = bannerState.recordCelebrated,
            lastStage = bannerState.lastStage,
            twistUnlockedThisFrame = twistUnlockedThisFrame
        )
        bannerState.recordCelebrated = celebration.recordCelebrated
        bannerState.lastStage = celebration.lastStage
        when (celebration.celebration) {
            RunCelebration.NEW_RECORD -> {
                showBanner(bannerRecordText, 2.2f, priority = 2)
                fx.celebrateTime = CELEBRATE_SECONDS
                feedback.newRecord()
                sounds.newRecord()
            }
            RunCelebration.UNLOCK -> {
                fx.celebrateTime = CELEBRATE_SECONDS
                feedback.unlock()
                sounds.unlock()
            }
            RunCelebration.STAGE -> {
                showBanner(bannerStageText, 1.6f, priority = 1)
                fx.celebrateTime = CELEBRATE_SECONDS
                feedback.unlock()
                sounds.unlock()
            }
            RunCelebration.NONE -> Unit
        }

        phase = game.phase
        score = game.score
        showPerfect = game.lastHitPerfect && game.timeSinceHit < HIT_CALLOUT_SECONDS &&
            game.phase == GamePhase.RUNNING
        hitCalloutProgress = if (showPerfect || showBlind) {
            (game.timeSinceHit / HIT_CALLOUT_SECONDS).coerceIn(0f, 1f)
        } else {
            0f
        }
        frameTick++
    }

    fun pollClock(nowNanos: Long) {
        if (game.phase != GamePhase.READY && game.phase != GamePhase.OVER) return
        when (clockTracker.poll(nowNanos, ::deviceCalendar)) {
            DayClockChange.NONE -> Unit
            DayClockChange.CLOCK -> {
                val now = clockTracker.calendar
                if (phase == GamePhase.READY) {
                    runState.applyCalendar(now)
                }
                if (showSkins) {
                    collectionCalendar = now
                }
            }
            DayClockChange.DAY -> {
                val now = clockTracker.calendar
                if (phase == GamePhase.READY) {
                    refreshReadyDayState()
                } else {
                    refreshDayPasses(now.epochDay)
                    val dailyDay = dailyDisplayEpochDay(phase, dailyMode, runState.epochDay, now.epochDay)
                    dailyBestToday = store.dailyBestFor(dailyDay)
                    dailyStreak = store.dailyStreakPreviewFor(dailyDay)
                    missionDay = store.missionDayFor(now.epochDay)
                    refreshStreakRescue(now.epochDay)
                }
                if (showStats) {
                    statsSnapshot = store.stats()
                    statsGoals = Progress.nextGoals(
                        stats = statsSnapshot,
                        month = now.month,
                        seasonDays = store.seasonDaysFor(now.month, now.year),
                        currentDailyStreak = store.dailyStreakPreviewFor(now.epochDay)
                    )
                    missionDay = store.missionDayFor(now.epochDay)
                    jokers = store.streakJokers
                }
                if (showSkins) {
                    collectionCalendar = now
                }
            }
        }
    }

    val currentPrepareRun by rememberUpdatedState { prepareRun() }
    val currentStepFrame by rememberUpdatedState { dt: Float -> stepFrame(dt) }
    val currentPollClock by rememberUpdatedState { nowNanos: Long -> pollClock(nowNanos) }

    // Game-Loop: ein Update pro gerendertem Frame.
    LaunchedEffect(Unit) {
        var lastFrameNanos = 0L
        while (isActive) {
            androidx.compose.runtime.withFrameNanos { now ->
                val dt = if (lastFrameNanos == 0L) 0f else (now - lastFrameNanos) / 1_000_000_000f
                lastFrameNanos = now
                currentStepFrame(dt)
                currentPollClock(now)
            }
        }
    }

    val overlayOpen by rememberUpdatedState(
        showHelp || showSettings || showStats || showSkins || showLeaderboard ||
            showDailyIntro || (prompt != null && phase == GamePhase.READY)
    )

    /** Ein Tap auf die Spielfläche — vom Finger wie von der Bedienungshilfe. */
    fun tapSurface(position: Offset) {
        // == AP-22 start ==
        // Jeder freie Tap hinterlässt ein Echo, in allen Phasen.
        fx.addTapEcho(position)
        // == /AP-22 ==
        // Seed und Tag für den aktuellen Modus setzen, bevor ein
        // Tap einen Lauf startet: in READY nur, wenn er im Grün
        // liegt (sonst kommt NOCH NICHT, und der Lauf beginnt
        // erst später), aus OVER immer (Sofort-Neustart).
        if ((game.phase == GamePhase.READY && game.isInZone) ||
            (game.phase == GamePhase.OVER && game.elapsed >= TimingGame.RESTART_LOCK_SECONDS)
        ) {
            currentPrepareRun()
        }
        game.tap()
        currentStepFrame(0f)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                // Bewusst rohe Events statt detectTapGestures(onPress):
                // onPress startet eine Coroutine, die oft erst im naechsten
                // UI-Tick laeuft — wie auf der Uhr (WearGameScreen) werten
                // wir synchron im Touch-Event selbst. Knoepfe und Overlays
                // verbrauchen ihr Aufsetzen im Main-Pass zuerst, und
                // changedToDown überspringt Verbrauchtes.
                //
                // Und bewusst nicht awaitEachGesture: Das wartet, bis ALLE
                // Finger oben sind. Wer mit zwei Daumen spielt oder einen
                // Finger liegen lässt, dessen nächster Tap fiele lautlos
                // weg. Jedes Aufsetzen zählt für sich — bis auf den zweiten
                // Kontakt eines dicken Daumens (countsAsOwnTap).
                awaitPointerEventScope {
                    var lastTapFinger: PointerId? = null
                    var lastTapMillis = 0L
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { down ->
                            // Ein Knopf hat dieses Aufsetzen schon genommen. Gemerkt wird
                            // es trotzdem: Der zweite Kontakt desselben Daumens landet
                            // oft knapp neben dem Knopf und startete sonst einen Lauf.
                            if (down.isConsumed && down.changedToDownIgnoreConsumed()) {
                                lastTapFinger = down.id
                                lastTapMillis = down.uptimeMillis
                                return@forEach
                            }
                            if (!down.changedToDown() || overlayOpen) return@forEach
                            // Nur ein ANDERER Zeiger: Eine Maus behält ihre Kennung.
                            val fingerStillDown = event.changes.any {
                                it.id == lastTapFinger && it.id != down.id && it.pressed
                            }
                            if (!countsAsOwnTap(down.uptimeMillis, lastTapMillis, fingerStillDown)) {
                                down.consume()
                                return@forEach
                            }
                            lastTapFinger = down.id
                            lastTapMillis = down.uptimeMillis
                            tapSurface(down.position)
                            down.consume()
                        }
                    }
                }
            }
    ) {
        val notYetFontSize = notYetFontSizeSp(maxWidth, maxHeight, notYetText, density.fontScale).sp
        val notYetStyle = remember(baseNotYetStyle, notYetFontSize) {
            baseNotYetStyle.copy(
                fontSize = notYetFontSize,
                color = Color.White
            )
        }
        val notYetLayout = remember(notYetText, notYetStyle, density, layoutDirection) {
            if (notYetText.isEmpty()) null
            else notYetMeasurer.measure(
                text = notYetText,
                style = notYetStyle,
                softWrap = false,
                maxLines = 1
            )
        }
        // Für TalkBack und VoiceOver ist das Spielfeld ein Knopf: Sie melden
        // keinen Finger, sondern rufen die Aktion auf. Sie hängt an der
        // Zeichenfläche und nicht am Rahmen darum, damit die Knöpfe daneben
        // stehen und nicht darin. Unter einem offenen Overlay gibt es sie
        // nicht — dort gilt auch kein Finger.
        val surfaceText = stringResource(if (phase == GamePhase.OVER) Res.string.tap_retry else Res.string.ready_hint)
        val startText = stringResource(Res.string.daily_intro_start)
        val surfaceActionText = if (phase == GamePhase.READY || phase == GamePhase.OVER) startText else null
        val surfaceCenter = Offset(constraints.maxWidth / 2f, constraints.maxHeight / 2f)
        val surfaceSemantics = if (overlayOpen) {
            Modifier
        } else {
            Modifier.semantics {
                contentDescription = surfaceText
                onClick(label = surfaceActionText) {
                    if (overlayOpen) return@onClick false
                    tapSurface(surfaceCenter)
                    true
                }
            }
        }
        Canvas(modifier = Modifier.fillMaxSize().then(surfaceSemantics)) {
            frameTick // Frame-Abhängigkeit: erzwingt Neuzeichnen pro Tick.
            // Stunde und Monat kommen aus dem Lauf-Zustand, nicht frisch
            // von der Uhr — sie werden je Lauf einmal abgelesen.
            drawTimingWorld(game, fx, skin, scene, runState.hour, runState.month, trail)
            // == AP-22 start ==
            // Die Abdunklung hinter dem Game-Over gehört zur Welt, nicht ins
            // Overlay: So dunkelt sie auch hinter den Systemleisten ab, und
            // Sprünge beim Neustart gibt es keine — der Lauf ist wieder hell.
            val scrim = gameOverScrimAlpha(game.phase, game.elapsed, fx.reducedMotion)
            if (scrim > 0f) drawRect(GameOverScrim, alpha = scrim)
            drawNotYet(fx, notYetText, notYetMeasurer, notYetStyle, premeasured = notYetLayout)
            drawTapEchoes(fx)
            // == /AP-22 ==
        }
        GameOverAnnouncement(over = phase == GamePhase.OVER, score = { score }, cause = deathCause)

        // == AP-23 nebel ==
        // BLIND! +1 am Ring, an der Trefferstelle (Plan 8.6 #1).
        if (showBlind) {
            BlindPop(bonus = blindPoints, angle = blindAngle, progress = { hitCalloutProgress })
        }
        // == /AP-23 ==

        // Positionen relativ zur Bildhöhe: Die Bahn endet spätestens bei
        // 72% der Höhe, der Perfekt-Text sitzt knapp darunter — auf jedem
        // Display, statt auf festen dp-Werten.
        if (showPerfect) {
            val perfectText = bindSpacedPunctuation(stringResource(Res.string.perfect_plus, perfectPoints))
            val perfectSize = perfectCalloutSize(maxWidth, perfectText, density.fontScale)
            Text(
                text = perfectText,
                style = ScoreShadowStyle,
                fontSize = perfectSize,
                lineHeight = proportionalLineHeight(perfectSize, factor = 1.1f),
                color = Color(0xFFFFE95E),
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = maxHeight * 0.74f)
                    .padding(horizontal = 16.dp)
                    .graphicsLayer {
                        val motion = calloutMotion(hitCalloutProgress)
                        scaleX = motion.scale
                        scaleY = motion.scale
                        alpha = motion.alpha
                        translationY = -18.dp.toPx() * motion.liftFraction
                    }
            )
        }
        // == AP-11 todesursache ==
        // Die Ursache am Ring, solange der Vogel stürzt (Freeze und Fall).
        val marginText = deathMarginText(deathCause, deathMissSeconds, deathMissNear)
        if (phase == GamePhase.DYING) {
            DeathCauseLabel(cause = deathCause, bombLesson = bombLesson, margin = marginText)
        }
        // == /AP-11 ==

        when (phase) {
            GamePhase.READY -> ReadyOverlay(
                bestScore = bestScore,
                hint = stringResource(Res.string.ready_hint),
                dailyStreak = dailyStreak,
                dailyDone = dailyDone,
                goal = nextGoal,
                // == AP-22 start ==
                // DAILY schaltet nur noch um (Plan 8.6 #4): beim ersten Mal
                // die Karte, danach aus ↔ scharf. Gestartet wird per Tap im
                // Grün, prepareRun() setzt dann den Tages-Seed.
                onDaily = {
                    when (dailyTap(armed = dailyMode, introSeen = store.dailyIntroSeen)) {
                        DailyTap.SHOW_INTRO -> {
                            store.markDailyIntroSeen()
                            showDailyIntro = true
                        }
                        DailyTap.ARM -> dailyMode = true
                        DailyTap.DISARM -> dailyMode = false
                    }
                },
                dailyArmed = dailyMode,
                goalHidden = trainingWheels,
                // Während der Stützräder kein Abzeichen: Wer gerade lernt,
                // wo er tippen muss, braucht noch keine Aufgaben.
                missionsOpen = if (trainingWheels) 0 else DailyMissions.COUNT - missionDay.doneCount,
                // == /AP-22 ==
                onSkins = {
                    track(Telemetry.openScreen("collection"))
                    // Vor dem Öffnen nachziehen: Der Startscreen kann seit
                    // dem letzten Lauf einen Tageswechsel gesehen haben.
                    val now = deviceCalendar()
                    collectionCalendar = now
                    refreshDayPasses(now.epochDay)
                    // Und der Plattform sagen, dass jetzt der Moment für
                    // das Tagespass-Angebot ist — sie kann nachladen, was
                    // beim Start nicht geklappt hat.
                    hooks.onSkinsOpened()
                    refreshCollection()
                    collectionTab = CollectionTab.VOGEL
                    showSkins = true
                },
                onStats = {
                    // Kalender frisch ablesen: Der Startscreen kann seit
                    // dem letzten Lauf einen Monatswechsel gesehen haben,
                    // und daran hängt, ob ein Saison-Ziel gilt.
                    val now = deviceCalendar()
                    track(Telemetry.openScreen("stats"))
                    missionDay = store.missionDayFor(now.epochDay)
                    jokers = store.streakJokers
                    statsSnapshot = store.stats()
                    statsGoals = Progress.nextGoals(
                        stats = statsSnapshot,
                        month = now.month,
                        seasonDays = store.seasonDaysFor(now.month, now.year),
                        currentDailyStreak = store.dailyStreakPreviewFor(now.epochDay)
                    )
                    showStats = true
                },
                onSettings = {
                    track(Telemetry.openScreen("settings"))
                    reminderOn = store.reminderEnabled
                    if (hooks.reminderSupported) {
                        hooks.onSyncReminder { aktiv -> reminderOn = aktiv }
                    }
                    showSettings = true
                },
                diagnostics = if (showDiagnostics) hooks.diagnostics else null,
                onToggleDiagnostics = { showDiagnostics = !showDiagnostics },
                onLeaderboard = {
                    track(Telemetry.openScreen("leaderboard"))
                    showLeaderboard = true
                },
                collectionHasNew = collectionHasNew,
                banner = {
                    // Die Daily-Serie reißt heute, ein Spot könnte sie
                    // retten: Das Angebot steht über allem anderen, weil es
                    // nur heute gilt.
                    if (rescuable) {
                        AttentionBanner(
                            stringResource(Res.string.rescue_banner, rescuableStreak)
                        ) {
                            track(Telemetry.streakRescue("opened", rescuableStreak))
                            prompt = Prompt.RESCUE
                        }
                    } else {
                        // == AP-15 sammlung ==
                        // Neue Welten bekommen ein Banner unter dem Rekord:
                        // Eine Welt ändert das ganze Bild, sie soll nicht nur
                        // als roter Punkt am Taster warten. Tippen öffnet die
                        // Sammlung im Reiter WELT.
                        NewWorldsBanner(
                            de.robinrehbein.punkt.ui.data.CollectionSeen.newScenes(collectionNew)
                        ) {
                            track(Telemetry.openScreen("collection"))
                            val now = deviceCalendar()
                            collectionCalendar = now
                            refreshDayPasses(now.epochDay)
                            hooks.onSkinsOpened()
                            refreshCollection()
                            collectionTab = CollectionTab.WELT
                            showSkins = true
                        }
                        // == /AP-15 ==
                    }
                }
            )
            GamePhase.RUNNING, GamePhase.DYING ->
                ScoreHud(
                    score = score,
                    daily = dailyMode,
                    banner = if (phase == GamePhase.RUNNING) bannerText else "",
                    bannerAlpha = { bannerAlpha },
                    // Die letzten Treffer vor dem Rekord bekommen einen
                    // Zähler. Erst ab Rekord 10: Darunter ist jeder zweite
                    // Lauf ein Rekord, und die Zeile wäre Dauerrauschen.
                    recordHint = recordGap(bestScore, score)?.let {
                        if (phase == GamePhase.RUNNING) stringResource(Res.string.hud_record_in, it) else ""
                    } ?: "",
                    perfect = game.lastHitPerfect
                )
            GamePhase.OVER -> {
                // Die Texte der geteilten Karte werden hier gelesen und
                // nicht weiter oben: Sie haengen am Score, und ein
                // stringResource(…, score) am Kopf des Bildschirms zoege
                // bei jedem Treffer die ganze Spielflaeche in die
                // Neuberechnung. Im Game-Over steht die Zahl still.
                val kartenSchrift = Bytesized
                val kartenZiffern = ScoreDigits
                val kartenMass = rememberTextMeasurer()
                val kartenDaily = stringResource(Res.string.card_daily)
                val kartenPunkte = stringResource(Res.string.card_points)
                val kartenKulisse = stringResource(Res.string.card_scene, sceneNameText)
                val kartenAufforderung = stringResource(Res.string.card_challenge)
                val kartenRekord = when {
                    isNewRecord -> newRecordText
                    dailyMode && dailyStreak > 1 ->
                        stringResource(Res.string.card_daily_streak, dailyStreak)
                    else -> stringResource(Res.string.card_record, bestScore)
                }
                val shareBaseLine = when {
                    dailyMode && score == 1 -> stringResource(Res.string.share_text_daily_one)
                    dailyMode -> stringResource(Res.string.share_text_daily, score)
                    score == 1 -> stringResource(Res.string.share_text_one)
                    else -> stringResource(Res.string.share_text, score)
                }
                val shareStreakLine = when {
                    dailyMode && dailyStreak == 1 -> stringResource(Res.string.share_daily_streak_one)
                    dailyMode && dailyStreak > 1 -> stringResource(Res.string.share_daily_streak, dailyStreak)
                    else -> null
                }
                val shareNearMissLine = marginHundredths(deathCause, deathMissSeconds)?.let { hundredths ->
                    stringResource(Res.string.share_near_miss, hundredths)
                }
                val sharePlayCtaTemplate = stringResource(Res.string.share_play_cta)
                val teilenText = buildShareText(
                    baseLine = shareBaseLine,
                    daily = dailyMode,
                    dailyStreakLine = shareStreakLine,
                    nearMissLine = shareNearMissLine,
                    playCtaTemplate = sharePlayCtaTemplate
                )
                // Nur der Beiname haengt an der Sprache statt an einer
                // Ressource: Er steht mit seiner Bedingung in :core, weil
                // ein Titel ohne sie sinnlos ist (siehe Epithet).
                val sprache = Locale.current.language
                GameOverOverlay(
                    score = score,
                    bestScore = bestScore,
                    isNewRecord = isNewRecord,
                    taunt = taunt,
                    daily = dailyMode,
                    dailyBest = dailyBestToday,
                    dailyStreak = dailyStreak,
                    skinUnlocked = seasonSkinThisRun,
                    unlocks = unlocksThisRun,
                    newDailyBest = showsNewDailyBest(
                        beaten = dailyBestBeatenThisRun,
                        isNewRecord = isNewRecord,
                        score = score,
                        dailyBest = dailyBestToday
                    ),
                    newMedal = newMedalThisRun,
                    newTwist = twistToExplain,
                    goal = nextGoal,
                    // Derselbe Rahmen, den auch die geteilte Karte traegt —
                    // dieselbe Regel, dieselbe Tabelle. Sonst haette man von
                    // der Sammlung nur beim Teilen etwas.
                    cardFrame = CardStyle.frame(
                        cardFrame,
                        run {
                            store.syncRevision
                            store.stats()
                        }
                    ),
                    onShare = hooks.onShare?.let { teilen ->
                        {
                            // Beiname und Rahmen haengen am Gesamtstand, nicht
                            // am Lauf — der Stand wird erst beim Tippen auf
                            // TEILEN geholt, damit er den eben gezaehlten Lauf
                            // enthaelt. Wer sich die Rahmenstufe im letzten
                            // Lauf verdient hat, teilt sie also auch.
                            val stand = store.stats()
                            track(Telemetry.share(score, dailyMode))
                            val (stunde, monat) = deviceHourAndMonth()
                            teilen(
                                ShareRequest(
                                    image = renderScoreCard(
                                        content = ScoreCardContent(
                                            score = score,
                                            skin = skin,
                                            scene = scene,
                                            frame = CardStyle.frame(cardFrame, stand),
                                            hour = stunde,
                                            month = monat,
                                            perfectStreak = runState.maxPerfect,
                                            dailyLine = if (dailyMode) kartenDaily else null,
                                            epithet = CardStyle.epithet(selectedEpithet, stand)?.let {
                                                CardStyle.label(it, sprache)
                                            },
                                            pointsLine = kartenPunkte,
                                            sceneLine = kartenKulisse,
                                            recordLine = kartenRekord,
                                            recordHighlighted = isNewRecord,
                                            challengeLine = kartenAufforderung
                                        ),
                                        measurer = kartenMass,
                                        font = kartenSchrift,
                                        scoreFont = kartenZiffern
                                    ),
                                    text = teilenText
                                )
                            )
                        }
                    },
                    onMenu = { backToMenu() },
                    cause = {
                        // == AP-11 todesursache ==
                        DeathCauseSmall(deathCause, margin = marginText)
                        // == /AP-11 ==
                    },
                    barLocked = overBarLocked,
                    restartLocked = overRestartLocked,
                    rewards = RunRewards(
                        missionsDone = missionsDoneThisRun,
                        allDone = missionsAllDoneThisRun,
                        jokerEarned = jokerEarnedThisRun,
                        jokerUsed = jokerUsedThisRun
                    ),
                    removeAdsNudge = {
                        val nudgePrice = hooks.removeAdsPrice
                        if (hooks.showRemoveAdsNudge && nudgePrice != null && !adsRemoved) {
                            LaunchedEffect(Unit) {
                                track(Telemetry.iapOfferShown("game_over_nudge"))
                            }
                            RemoveAdsNudgeBanner(
                                text = stringResource(Res.string.remove_ads_nudge, nudgePrice),
                                closeDescription = stringResource(Res.string.ctl_close),
                                onClick = hooks.onRemoveAds,
                                onDismiss = hooks.onDismissRemoveAdsNudge,
                                enabled = !overBarLocked
                            )
                        }
                    }
                )
            }
        }

        // == AP-22 start ==
        if (showDailyIntro && phase == GamePhase.READY) {
            DailyIntroCard(
                onStart = {
                    showDailyIntro = false
                    dailyMode = true
                },
                onClose = { showDailyIntro = false }
            )
        }

        // Höchstens eine Frage-Karte, nur im Startbildschirm (ab v2.36).
        val offen = prompt
        if (offen != null && phase == GamePhase.READY && !showDailyIntro) {
            fun schliessen() {
                if (offen != Prompt.RESCUE) dismissedPrompts = dismissedPrompts + offen
                prompt = null
            }
            when (offen) {
                Prompt.REMINDER -> PromptCard(
                    title = stringResource(Res.string.reminder_ask_title),
                    text = stringResource(Res.string.reminder_ask_text),
                    fine = null,
                    yes = stringResource(Res.string.reminder_ask_yes),
                    onYes = {
                        store.reminderAsked = true
                        prompt = null
                        track(Telemetry.reminder("prompt_yes"))
                        hooks.setReminder(true) { aktiv ->
                            reminderOn = aktiv
                            store.reminderEnabled = aktiv
                        }
                    },
                    no = stringResource(Res.string.reminder_ask_no),
                    onNo = {
                        store.reminderAsked = true
                        prompt = null
                        track(Telemetry.reminder("prompt_no"))
                    },
                    onClose = { schliessen() }
                )
                Prompt.ANALYTICS -> PromptCard(
                    title = stringResource(Res.string.analytics_ask_title),
                    text = stringResource(Res.string.analytics_ask_text),
                    fine = stringResource(Res.string.analytics_ask_fine),
                    yes = stringResource(Res.string.analytics_ask_yes),
                    onYes = {
                        store.analyticsConsent = true
                        analyticsOn = true
                        hooks.setAnalyticsConsent(true)
                        flushEarlyFunnel()
                        prompt = null
                    },
                    no = stringResource(Res.string.analytics_ask_no),
                    onNo = {
                        store.analyticsConsent = false
                        analyticsOn = false
                        hooks.setAnalyticsConsent(false)
                        prompt = null
                    },
                    onClose = { schliessen() }
                )
                Prompt.RESCUE -> PromptCard(
                    title = stringResource(Res.string.rescue_title),
                    text = stringResource(Res.string.rescue_text, rescuableStreak),
                    fine = stringResource(Res.string.rescue_fine),
                    yes = stringResource(Res.string.rescue_watch),
                    onYes = {
                        prompt = null
                        val serie = rescuableStreak
                        if (currentHooks.adsEnabled && currentHooks.rewardedReady) {
                            // Erst der bestätigte Spot, dann der Joker — wie
                            // beim Tagespass. Bei Abbruch bleibt das Banner.
                            hooks.onWatchAdForJoker {
                                if (store.addStreakJoker()) {
                                    track(Telemetry.jokerEarned("ad", store.streakJokers))
                                    // Gleich zur Uhr: Wer die Daily jetzt
                                    // dort spielt, braucht den Joker da.
                                    currentHooks.onPublishSync()
                                }
                                track(Telemetry.adRewardedCompleted("streak"))
                                track(Telemetry.streakRescue("watched", serie))
                                val heute = deviceCalendar().epochDay
                                jokers = store.streakJokers
                                dailyStreak = store.dailyStreakPreviewFor(heute)
                                // Mit dem Joker lebt die Serie wieder — die
                                // Ziel-Zeile rechnet mit ihr, also mitziehen.
                                if (phase == GamePhase.READY) {
                                    refreshReadyDayState()
                                } else {
                                    refreshStreakRescue(heute)
                                }
                            }
                        } else {
                            refreshStreakRescue(deviceCalendar().epochDay)
                        }
                    },
                    no = stringResource(Res.string.rescue_no),
                    onNo = {
                        val today = deviceCalendar().epochDay
                        store.declineStreakRescue(today)
                        track(Telemetry.streakRescue("declined", rescuableStreak))
                        refreshStreakRescue(today)
                    },
                    onClose = { schliessen() }
                )
            }
        }
        // == /AP-22 ==

        if (showSettings) {
            SettingsOverlay(
                soundOn = soundOn,
                onToggleSound = {
                    soundOn = !soundOn
                    store.soundMuted = !soundOn
                    sounds.muted = !soundOn
                },
                vibrationOn = vibrationOn,
                onToggleVibration = {
                    vibrationOn = !vibrationOn
                    store.vibrationOn = vibrationOn
                    // Der Tick der Zeile kam noch bei ausgeschalteter
                    // Vibration. Beim Einschalten also einer als Probe.
                    if (vibrationOn) feedback.tap()
                },
                reminderOn = reminderOn,
                onToggleReminder = {
                    store.reminderAsked = true
                    if (prompt == Prompt.REMINDER) prompt = null
                    // Die Plattform sagt, was daraus geworden ist: Lehnt
                    // jemand die Berechtigung ab, bleibt der Schalter aus.
                    hooks.setReminder(!reminderOn) { aktiv ->
                        reminderOn = aktiv
                        store.reminderEnabled = aktiv
                        track(Telemetry.reminder(if (aktiv) "on" else "off"))
                    }
                },
                onHelp = {
                    track(Telemetry.openScreen("help"))
                    showSettings = false
                    showHelp = true
                },
                analyticsSupported = hooks.analyticsSupported,
                analyticsOn = analyticsOn,
                onToggleAnalytics = {
                    if (prompt == Prompt.ANALYTICS) prompt = null
                    val an = !analyticsOn
                    analyticsOn = an
                    store.analyticsConsent = an
                    hooks.setAnalyticsConsent(an)
                    if (an) flushEarlyFunnel()
                },
                onClose = { showSettings = false },
                // Kein Preis von Google = kein Angebot. Ein Knopf, der
                // ins Leere greift, ist schlimmer als gar keiner.
                removeAdsPrice = hooks.removeAdsPrice,
                onRemoveAds = hooks.onRemoveAds,
                privacyVisible = hooks.privacyVisible,
                onPrivacy = hooks.onPrivacy,
                reminderSupported = hooks.reminderSupported
            )
        }
        if (showHelp) {
            HelpOverlay(onClose = { showHelp = false })
        }
        // == AP-14 bedienung ==
        // Die Zurück-Geste (Plan 7.1): schließt das oberste Overlay, führt
        // aus dem Game-Over ins Menü und tut im Lauf nichts. Im
        // Startbildschirm ohne Overlay bleibt sie beim System (App zu).
        val zurueck = backAction(
            showHelp = showHelp,
            showSettings = showSettings,
            showStats = showStats,
            showSkins = showSkins,
            // == AP-22 start ==
            showDailyIntro = showDailyIntro,
            // == /AP-22 ==
            phase = phase,
            showPrompt = prompt != null && phase == GamePhase.READY,
            showLeaderboard = showLeaderboard
        )
        // Status- und Navigationsleisten-Symbole anhand der tatsächlichen Luminanz.
        val darkOverlayOpen = showHelp ||
            showSettings ||
            showStats ||
            showSkins ||
            showLeaderboard ||
            showDailyIntro ||
            (prompt != null && phase == GamePhase.READY)
        val lightStatusIcons = statusBarNeedsLightIcons(
            scene,
            score,
            darkOverlayOpen,
            scrimmed = phase == GamePhase.OVER
        )
        val lightNavigationIcons = navigationBarNeedsLightIcons(scene, score, phase, darkOverlayOpen)
        PlatformSystemBarsEffect(
            lightIcons = lightStatusIcons,
            lightNavigationIcons = lightNavigationIcons
        )
        PlatformKeepScreenOnEffect(keepOn = phase == GamePhase.RUNNING || phase == GamePhase.DYING)
        PlatformPauseEffect(
            onPause = {
                sounds.pause()
                if (game.phase == GamePhase.RUNNING || game.phase == GamePhase.DYING) {
                    // Eine Pause gibt es bewusst nicht, der Lauf ist zu
                    // Ende. Aber ein Anruf beim Rekord darf den Rekord
                    // nicht kosten: Erst verbuchen, dann abbrechen.
                    if (countsWhenPaused(game.phase, game.score)) bankCurrentRun()
                    game.reset()
                    fx.reset()
                    phase = GamePhase.READY
                    score = 0
                    deathCause = de.robinrehbein.punkt.game.DeathCause.NONE
                    bannerState.timeLeft = 0f
                    bannerText = ""
                    bannerAlpha = 1f
                    bannerState.lastStage = 0
                    bannerState.recordCelebrated = false
                    showPerfect = false
                    showBlind = false
                    hitCalloutProgress = 0f
                    blindHits = -1
                    bombLesson = false
                    deathMissSeconds = 0f
                    deathMissNear = false
                    isNewRecord = false
                    taunt = ""
                    missionsDoneThisRun = emptyList()
                    missionsAllDoneThisRun = false
                    jokerEarnedThisRun = false
                    jokerUsedThisRun = false
                    dailyStreakExtendedThisRun = false
                    dailyBestBeatenThisRun = false
                    unlocksThisRun = emptyList()
                    seasonSkinThisRun = false
                    newMedalThisRun = false
                    twistToExplain = null
                    runState.maxPerfect = 0
                    runState.perfectHits = 0
                    runState.blindHits = 0
                    runState.unlockedTwists.clear()
                }
            },
            onResume = {
                sounds.resume()
                fx.reducedMotion = reducedMotion()
                reminderOn = store.reminderEnabled
                if (currentHooks.reminderSupported) {
                    currentHooks.onSyncReminder { aktiv -> reminderOn = aktiv }
                }
                if (phase == GamePhase.READY) {
                    refreshReadyDayState()
                } else {
                    val now = deviceCalendar()
                    clockTracker.sync(now)
                    store.settleClock(now.epochDay)
                    refreshDayPasses(now.epochDay)
                    val dailyDay = dailyDisplayEpochDay(phase, dailyMode, runState.epochDay, now.epochDay)
                    dailyBestToday = store.dailyBestFor(dailyDay)
                    dailyStreak = store.dailyStreakPreviewFor(dailyDay)
                    missionDay = store.missionDayFor(now.epochDay)
                    refreshStreakRescue(now.epochDay)
                }
                if (showStats) {
                    val now = deviceCalendar()
                    statsSnapshot = store.stats()
                    statsGoals = Progress.nextGoals(
                        stats = statsSnapshot,
                        month = now.month,
                        seasonDays = store.seasonDaysFor(now.month, now.year),
                        currentDailyStreak = store.dailyStreakPreviewFor(now.epochDay)
                    )
                    missionDay = store.missionDayFor(now.epochDay)
                    jokers = store.streakJokers
                }
                if (showSkins) {
                    collectionCalendar = deviceCalendar()
                }
            }
        )

        PlatformBackHandler(enabled = zurueck != BackAction.NOT_HANDLED) {
            when (zurueck) {
                BackAction.CLOSE_HELP -> showHelp = false
                BackAction.CLOSE_SETTINGS -> showSettings = false
                BackAction.CLOSE_STATS -> showStats = false
                BackAction.CLOSE_COLLECTION -> showSkins = false
                BackAction.CLOSE_LEADERBOARD -> showLeaderboard = false
                BackAction.TO_MENU -> backToMenu()
                // == AP-22 start ==
                BackAction.CLOSE_DAILY_INTRO -> showDailyIntro = false
                // == /AP-22 ==
                BackAction.CLOSE_PROMPT -> prompt?.let { offen ->
                    // Ohne Antwort geschlossen: in dieser Sitzung nicht
                    // noch einmal. Die Rettung bleibt als Banner stehen.
                    if (offen != Prompt.RESCUE) dismissedPrompts = dismissedPrompts + offen
                    prompt = null
                }
                BackAction.CONSUME,
                BackAction.NOT_HANDLED -> Unit
            }
        }
        // == /AP-14 ==

        if (showStats) {
            StatsOverlay(
                stats = statsSnapshot,
                goals = statsGoals,
                onClose = { showStats = false },
                leaderboardAvailable = true,
                onLeaderboard = {
                    showStats = false
                    showLeaderboard = true
                },
                missionDay = if (trainingWheels) null else missionDay,
                jokers = jokers
            )
        }

        if (showLeaderboard) {
            LeaderboardOverlay(
                client = publicLeaderboard,
                epochDay = deviceCalendar().epochDay,
                stats = store.stats(),
                selectedSkin = skin,
                selectedEpithet = selectedEpithet,
                playerName = leaderboardName,
                joined = leaderboardJoined,
                onJoin = {
                    store.leaderboardConsent = true
                    leaderboardJoined = true
                },
                onLeave = {
                    store.leaderboardConsent = false
                    leaderboardJoined = false
                },
                onSaveName = { name ->
                    store.leaderboardName = name
                    leaderboardName = name
                    hooks.onPublishSync()
                },
                playGamesConfigured = hooks.playGamesConfigured,
                onShowPlayGames = hooks.onShowLeaderboard,
                onClose = { showLeaderboard = false }
            )
        }

        if (showSkins) {
            // Saison-Fenster für die Balken der Saison-Skins: wird beim
            // Öffnen und bei Rückkehr (onResume) aufgefrischt, nicht pro Frame.
            store.syncRevision
            CollectionOverlay(
                // patronOwned wird hier bewusst noch einmal gelesen: Erst
                // dieser Zugriff lässt die Sammlung nach dem Kauf neu zeichnen.
                stats = store.stats().copy(patronOwned = patronOwned),
                hour = collectionCalendar.hour,
                month = collectionCalendar.month,
                seasonDays = store.seasonDaysFor(collectionCalendar.month, collectionCalendar.year),
                currentDailyStreak = store.dailyStreakPreviewFor(collectionCalendar.epochDay),
                newKeys = collectionNew,
                onSeen = { key ->
                    store.markCollectionSeen(listOf(key))
                    refreshCollection()
                },
                initialTab = collectionTab,
                // Wer schon werbefrei ist, liest am Gönner-Angebot, was
                // für ihn wirklich neu ist — sonst zahlt er die
                // Werbefreiheit ein zweites Mal, ohne es zu merken.
                adsAlreadyRemoved = adsRemoved,
                selected = skin,
                selectedSound = sound,
                onSelectSound = {
                    sound = it
                    store.selectedSound = it
                    sounds.soundSet = it
                    // Wie Skin- und Welten-Wahl eine Entscheidung: Sie
                    // muss sofort raus, sonst überschreibt sie beim
                    // nächsten Abgleich die jüngere Wahl der Gegenseite.
                    hooks.onPublishSync()
                },
                // Die Hörprobe gibt es für jedes Set, auch gesperrt: Wer
                // es hört, will es haben (Plan 7.1).
                onPreviewSound = { sounds.preview(it) },
                selectedCardFrame = cardFrame,
                onSelectCardFrame = { gewaehlt ->
                    // Der Rahmen ist die einzige Sammlung, die andere
                    // Leute zu sehen bekommen. Er wird nicht mit der Uhr
                    // abgeglichen — die hat keine Score-Karte —, deshalb
                    // fällt hier auch kein onPublishSync an.
                    cardFrame = gewaehlt
                    store.selectedCardFrame = gewaehlt
                },
                selectedScene = scene,
                // Eine Auswahl schließt die Sammlung nicht (Plan 8.6 #12):
                // Man sieht sie im Schaufenster und wählt weiter.
                onSelectScene = {
                    scene = it
                    store.selectedScene = it
                    hooks.onPublishSync()
                },
                onSelect = {
                    skin = it
                    store.selectedSkin = it
                    // Die Skin-Wahl ist der einzige Wert, bei dem "neuer
                    // gewinnt" gilt — sie muss deshalb sofort raus, sonst
                    // überschreibt sie beim nächsten Abgleich die
                    // jüngere Wahl auf der Uhr.
                    hooks.onPublishSync()
                },
                onClose = {
                    showSkins = false
                    refreshCollection()
                },
                skinPass = skinPass,
                trailPass = trailPass,
                scenePass = scenePass,
                soundPass = soundPass,
                selectedTrail = trail,
                onSelectTrail = {
                    trail = it
                    store.selectedTrail = it
                    hooks.onPublishSync()
                },
                onWatchAdForTrail = { wanted ->
                    hooks.onWatchAdForTrail(wanted) {
                        val now = deviceCalendar()
                        collectionCalendar = now
                        store.grantTrailPass(now.epochDay, wanted)
                        trailPass = wanted
                        trail = wanted
                        store.selectedTrail = wanted
                        track(Telemetry.adRewardedCompleted("trail"))
                    }
                },
                selectedEpithet = selectedEpithet,
                onSelectEpithet = { ep ->
                    selectedEpithet = ep
                    store.selectedEpithet = ep
                },
                adOfferReady = hooks.adsEnabled && hooks.rewardedReady,
                onWatchAdFor = { wanted ->
                    // Erst der bestätigte Spot, dann der Pass: Bei Abbruch
                    // passiert nichts, die Sammlung bleibt stehen.
                    hooks.onWatchAdFor(wanted) {
                        val now = deviceCalendar()
                        collectionCalendar = now
                        store.grantSkinPass(now.epochDay, wanted)
                        skinPass = wanted
                        skin = wanted
                        store.selectedSkin = wanted
                        track(Telemetry.adRewardedCompleted("skin"))
                    }
                },
                onWatchAdForScene = { wanted ->
                    hooks.onWatchAdForScene(wanted) {
                        val now = deviceCalendar()
                        collectionCalendar = now
                        store.grantScenePass(now.epochDay, wanted)
                        scenePass = wanted
                        scene = wanted
                        store.selectedScene = wanted
                        track(Telemetry.adRewardedCompleted("scene"))
                    }
                },
                onWatchAdForSound = { wanted ->
                    hooks.onWatchAdForSound(wanted) {
                        val now = deviceCalendar()
                        collectionCalendar = now
                        store.grantSoundPass(now.epochDay, wanted)
                        soundPass = wanted
                        sound = wanted
                        store.selectedSound = wanted
                        sounds.soundSet = wanted
                        track(Telemetry.adRewardedCompleted("sound"))
                    }
                },
                // Kein Preis von Google = kein Angebot, wie bei "Werbung
                // entfernen". Wer das Paket hat, sieht statt des Preises
                // ein Danke.
                patronPrice = hooks.patronPrice,
                onPatron = hooks.onPatron
            )
        }
    }
}

internal fun clampedNotYetFontSizeSp(fontScale: Float): Float {
    val safe = if (fontScale.isFinite() && fontScale > 0f) fontScale else 1f
    return 22f * safe.coerceAtMost(1.2f) / safe
}

internal fun notYetFontSizeSp(
    viewportWidth: Dp,
    viewportHeight: Dp,
    text: String,
    fontScale: Float
): Float {
    val chordDp = notYetChordWidth(
        size = Size(viewportWidth.value, viewportHeight.value),
        wobbleMargin = 9f
    ).dp
    return singleLineFitSize(
        availableWidth = chordDp,
        text = text,
        fontScale = fontScale,
        baseSp = 22f,
        minSp = 10f,
        maxFontScale = 1.2f
    ).value
}

internal fun perfectCalloutSize(maxWidth: Dp, text: String, fontScale: Float): TextUnit =
    singleLineFitSize(
        availableWidth = ((maxWidth - 32.dp) / CALLOUT_POP_PEAK_SCALE).coerceAtLeast(24.dp),
        text = text,
        fontScale = fontScale,
        baseSp = 28f,
        minSp = 14f
    )

@Composable
internal fun RemoveAdsNudgeBanner(
    text: String,
    closeDescription: String,
    onClick: () -> Unit,
    onDismiss: () -> Unit,
    enabled: Boolean = true
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .background(OutlineColor.copy(alpha = 0.88f))
            .border(2.dp, PanelSand.copy(alpha = 0.7f))
    ) {
        val interactionSource = remember { MutableInteractionSource() }
        val pressed by interactionSource.collectIsPressedAsState()
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f, fill = false)
                .heightIn(min = 48.dp)
                .pixelPressable(enabled = enabled, interactionSource = interactionSource, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            val layout = emDashSplitLayout(
                availableWidth = maxWidth,
                text = text,
                fontScale = LocalDensity.current.fontScale,
                baseSp = 13f,
                minSingleSp = 9.5f,
                minSplitSp = 9f
            )
            Text(
                text = layout.text,
                style = ScoreShadowStyle,
                fontSize = layout.fontSize,
                lineHeight = proportionalLineHeight(layout.fontSize),
                color = PanelSand.copy(alpha = if (pressed) 0.65f else 1f),
                textAlign = TextAlign.Center
            )
        }
        val closeInteraction = remember { MutableInteractionSource() }
        val closePressed by closeInteraction.collectIsPressedAsState()
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .pixelPressable(enabled = enabled, interactionSource = closeInteraction, onClick = onDismiss)
                .semantics { contentDescription = closeDescription }
        ) {
            Canvas(modifier = Modifier.size(18.dp)) {
                drawPixelIcon(
                    icon = PixelIcon.CLOSE,
                    color = Color.White.copy(alpha = if (closePressed) 0.45f else 0.75f),
                    strikeColor = Color.Transparent,
                    backgroundColor = Color.Transparent
                )
            }
        }
    }
}

internal data class SyncedRecordReconciliation(
    val recordCelebrated: Boolean,
    val isNewRecord: Boolean,
    val newMedalThisRun: Boolean,
    val recomputeTaunt: Boolean
)

internal fun reconcileRecordStateOnSync(
    phase: GamePhase,
    runScore: Int,
    previousBestScore: Int,
    syncedBestScore: Int,
    recordCelebrated: Boolean,
    isNewRecord: Boolean,
    newMedalThisRun: Boolean
): SyncedRecordReconciliation = when (phase) {
    GamePhase.RUNNING -> SyncedRecordReconciliation(
        recordCelebrated = if (syncedBestScore >= runScore) false else recordCelebrated,
        isNewRecord = isNewRecord,
        newMedalThisRun = newMedalThisRun,
        recomputeTaunt = false
    )
    GamePhase.DYING, GamePhase.OVER -> {
        val superseded = syncedBestScore > runScore
        SyncedRecordReconciliation(
            recordCelebrated = recordCelebrated,
            isNewRecord = if (superseded) false else isNewRecord,
            newMedalThisRun = if (superseded) false else newMedalThisRun,
            recomputeTaunt = superseded && (isNewRecord || syncedBestScore > previousBestScore)
        )
    }
    GamePhase.READY -> SyncedRecordReconciliation(
        recordCelebrated = false,
        isNewRecord = false,
        newMedalThisRun = false,
        recomputeTaunt = false
    )
}

internal enum class RunCelebration { NONE, STAGE, UNLOCK, NEW_RECORD }

internal data class RunCelebrationResolution(
    val celebration: RunCelebration,
    val recordCelebrated: Boolean,
    val lastStage: Int
)

internal fun resolveRunCelebration(
    phase: GamePhase,
    score: Int,
    bestScore: Int,
    recordCelebrated: Boolean,
    lastStage: Int,
    twistUnlockedThisFrame: Boolean
): RunCelebrationResolution = when (phase) {
    GamePhase.READY -> RunCelebrationResolution(
        celebration = RunCelebration.NONE,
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
            recordNow -> RunCelebration.NEW_RECORD
            twistUnlockedThisFrame -> RunCelebration.UNLOCK
            stageCrossed -> RunCelebration.STAGE
            else -> RunCelebration.NONE
        }
        RunCelebrationResolution(
            celebration = celebration,
            recordCelebrated = nextRecordCelebrated,
            lastStage = nextStage
        )
    }
    GamePhase.DYING, GamePhase.OVER -> RunCelebrationResolution(
        celebration = RunCelebration.NONE,
        recordCelebrated = recordCelebrated,
        lastStage = lastStage
    )
}
