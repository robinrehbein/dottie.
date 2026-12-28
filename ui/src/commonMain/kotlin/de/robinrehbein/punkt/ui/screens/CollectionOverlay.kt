package de.robinrehbein.punkt.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.robinrehbein.punkt.game.BackdropKind
import de.robinrehbein.punkt.game.CardFrame
import de.robinrehbein.punkt.game.CardStyle
import de.robinrehbein.punkt.game.CollectionAxis
import de.robinrehbein.punkt.game.CollectionItemProgress
import de.robinrehbein.punkt.game.CollectionProgress
import de.robinrehbein.punkt.game.Epithet
import de.robinrehbein.punkt.game.FrameRect
import de.robinrehbein.punkt.game.FrameTone
import de.robinrehbein.punkt.game.GoalAxis
import de.robinrehbein.punkt.game.PropShape
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import de.robinrehbein.punkt.game.SkinFamily
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SkinPaint
import de.robinrehbein.punkt.game.SkinState
import de.robinrehbein.punkt.game.SkinStats
import de.robinrehbein.punkt.game.SoundBank
import de.robinrehbein.punkt.game.SoundSetId
import de.robinrehbein.punkt.game.TimingGame
import de.robinrehbein.punkt.game.TrailId
import de.robinrehbein.punkt.game.TrailPaint
import de.robinrehbein.punkt.ui.components.CORNER_BUTTON_PADDING
import de.robinrehbein.punkt.ui.components.OverlayCloseButton
import de.robinrehbein.punkt.ui.components.PIXEL_SHADOW
import de.robinrehbein.punkt.ui.components.PixelButton
import de.robinrehbein.punkt.ui.components.UI_BEVEL_EDGE
import de.robinrehbein.punkt.ui.components.drawFaceBevel
import de.robinrehbein.punkt.ui.components.drawSandBevel
import de.robinrehbein.punkt.ui.components.pixelPressable
import de.robinrehbein.punkt.ui.data.CollectionSeen
import de.robinrehbein.punkt.ui.data.deviceHourAndMonth
import de.robinrehbein.punkt.ui.resources.Res
import de.robinrehbein.punkt.ui.resources.collection
import de.robinrehbein.punkt.ui.resources.collection_hear
import de.robinrehbein.punkt.ui.resources.collection_locked
import de.robinrehbein.punkt.ui.resources.collection_locked_preview
import de.robinrehbein.punkt.ui.resources.collection_new
import de.robinrehbein.punkt.ui.resources.collection_new_world
import de.robinrehbein.punkt.ui.resources.collection_new_worlds
import de.robinrehbein.punkt.ui.resources.collection_progress
import de.robinrehbein.punkt.ui.resources.collection_unlocked
import de.robinrehbein.punkt.ui.resources.ctl_close
import de.robinrehbein.punkt.ui.resources.frame_on_card
import de.robinrehbein.punkt.ui.resources.patron_owned
import de.robinrehbein.punkt.ui.resources.patron_pack
import de.robinrehbein.punkt.ui.resources.patron_pack_skins_only
import de.robinrehbein.punkt.ui.resources.scene_pass_offer
import de.robinrehbein.punkt.ui.resources.scene_pass_today
import de.robinrehbein.punkt.ui.resources.skin_pass_offer
import de.robinrehbein.punkt.ui.resources.skin_pass_today
import de.robinrehbein.punkt.ui.resources.skin_selected
import de.robinrehbein.punkt.ui.resources.sound_pass_offer
import de.robinrehbein.punkt.ui.resources.sound_pass_today
import de.robinrehbein.punkt.ui.resources.sounds
import de.robinrehbein.punkt.ui.resources.stats_trails
import de.robinrehbein.punkt.ui.resources.tab_bird
import de.robinrehbein.punkt.ui.resources.tab_frame
import de.robinrehbein.punkt.ui.resources.tab_sound
import de.robinrehbein.punkt.ui.resources.tab_trail
import de.robinrehbein.punkt.ui.resources.tab_world
import de.robinrehbein.punkt.ui.resources.title_auto
import de.robinrehbein.punkt.ui.resources.title_heading
import de.robinrehbein.punkt.ui.resources.title_subtitle
import de.robinrehbein.punkt.ui.resources.trail_pass_offer
import de.robinrehbein.punkt.ui.resources.trail_pass_today
import de.robinrehbein.punkt.ui.text.familyTitle
import de.robinrehbein.punkt.ui.text.frameHint
import de.robinrehbein.punkt.ui.text.frameTitle
import de.robinrehbein.punkt.ui.text.sceneHint
import de.robinrehbein.punkt.ui.text.sceneTitle
import de.robinrehbein.punkt.ui.text.skinHint
import de.robinrehbein.punkt.ui.text.skinTitle
import de.robinrehbein.punkt.ui.text.soundHint
import de.robinrehbein.punkt.ui.text.soundTitle
import de.robinrehbein.punkt.ui.text.trailHint
import de.robinrehbein.punkt.ui.text.trailTitle
import de.robinrehbein.punkt.ui.theme.Bytesized
import de.robinrehbein.punkt.ui.world.DotBody
import de.robinrehbein.punkt.ui.world.FxState
import de.robinrehbein.punkt.ui.world.GrassLight
import de.robinrehbein.punkt.ui.world.OutlineColor
import de.robinrehbein.punkt.ui.world.PanelSand
import de.robinrehbein.punkt.ui.world.RecordRed
import de.robinrehbein.punkt.ui.world.TextDark
import de.robinrehbein.punkt.ui.world.DOT_RADIUS_SHARE
import de.robinrehbein.punkt.ui.world.drawAuroraCurtains
import de.robinrehbein.punkt.ui.world.drawClouds
import de.robinrehbein.punkt.ui.world.drawBackdrop
import de.robinrehbein.punkt.ui.world.drawDeepLightShafts
import de.robinrehbein.punkt.ui.world.drawGroundStrip
import de.robinrehbein.punkt.ui.world.drawPixelCircle
import de.robinrehbein.punkt.ui.world.drawPolarSkyDetails
import de.robinrehbein.punkt.ui.world.drawScenery
import de.robinrehbein.punkt.ui.world.drawTimingTrail
import de.robinrehbein.punkt.ui.world.drawTrailMark
import de.robinrehbein.punkt.ui.world.drawVolcanoAshClouds
import de.robinrehbein.punkt.ui.world.drawVolcanoSkyGlow
import de.robinrehbein.punkt.ui.world.drawTimingDot
import de.robinrehbein.punkt.ui.world.drawTrack
import de.robinrehbein.punkt.ui.world.fillKugelBirdCells
import de.robinrehbein.punkt.ui.world.hasDrawableBounds
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import org.jetbrains.compose.resources.stringResource

// Die Sammlung (Plan 7.1, AP-15): vier Reiter DOTTIE · WELT · TON ·
// RAHMEN, oben ein Schaufenster, darunter ein Raster mit vier Kacheln pro
// Zeile. Bis v2.27 eine Liste mit 62 Zeilen in GameOverlays.kt.

/** Die fünf Reiter der Sammlung, in der Reihenfolge von links nach rechts. */
enum class CollectionTab { VOGEL, WELT, TON, SPUR, RAHMEN }

/**
 * Die Sammlung: Skins, Welten, Ton-Sets und Rahmen in vier Reitern.
 *
 * **Anschauen darf man alles, auswählen nur Freigeschaltetes.** Ein Tap
 * auf eine Kachel zeigt sie im Schaufenster oben — die Welt als Stück
 * Bahn mit Vogel, bei Tönen spielt die Hörprobe ([onPreviewSound], auch
 * für gesperrte). Ist die Kachel offen, ist sie damit auch gewählt; die
 * Sammlung bleibt dabei offen. Gesperrte Kacheln sind blass, tragen einen
 * kleinen Fortschrittsbalken und zeigen im Schaufenster Bedingung und
 * Stand („37/500 LÄUFE“), bei Skins dazu „HEUTE PER SPOT TESTEN“ als
 * Knopf (nie für Gönner-Skins: Ein Spot ersetzt keinen Kauf).
 *
 * [newKeys] sind die NEU-Kacheln (siehe CollectionSeen). Was im
 * Schaufenster steht, gilt als angesehen und wird über [onSeen] gemeldet.
 *
 * Ausgang über das X oben rechts, die Zurück-Geste oder einen Tap auf den
 * Rand neben dem Kopf; Taps in die Sammlung selbst schließen nicht.
 *
 * [skinPass] ist der heute per Spot freigeschaltete Probier-Skin,
 * [adOfferReady] sagt, ob dafür ein Spot bereitliegt. [patronPrice] ist
 * der Preis des Gönner-Pakets (null = nicht kaufbar), [adsAlreadyRemoved]
 * ändert nur dessen Beschriftung: Wer schon werbefrei ist, liest, was für
 * ihn wirklich neu ist — die drei Skins.
 */
@Composable
fun CollectionOverlay(
    stats: SkinStats,
    selected: SkinId,
    onSelect: (SkinId) -> Unit,
    selectedScene: SceneId,
    onSelectScene: (SceneId) -> Unit,
    selectedSound: SoundSetId,
    onSelectSound: (SoundSetId) -> Unit,
    onPreviewSound: (SoundSetId) -> Unit,
    selectedCardFrame: CardFrame?,
    onSelectCardFrame: (CardFrame) -> Unit,
    onClose: () -> Unit,
    // Kalendermonat, Stunde und Tage im laufenden Saison-Fenster, für den
    // Balken der Saison-Skins und TAGESZEIT/JAHRESZEIT-Vorschauen.
    month: Int = 0,
    hour: Int = -1,
    seasonDays: Int = 0,
    // Die Daily-Serie von heute für die Balken der Serien-Kacheln; null =
    // der Bestwert (siehe CollectionProgress.skin).
    currentDailyStreak: Int? = null,
    newKeys: Set<String> = emptySet(),
    onSeen: (String) -> Unit = {},
    initialTab: CollectionTab = CollectionTab.VOGEL,
    skinPass: SkinId? = null,
    adOfferReady: Boolean = false,
    onWatchAdFor: (SkinId) -> Unit = {},
    patronPrice: String? = null,
    adsAlreadyRemoved: Boolean = false,
    onPatron: () -> Unit = {},
    scenePass: SceneId? = null,
    onWatchAdForScene: (SceneId) -> Unit = {},
    soundPass: SoundSetId? = null,
    onWatchAdForSound: (SoundSetId) -> Unit = {},
    selectedTrail: TrailId = TrailId.KEINE,
    onSelectTrail: (TrailId) -> Unit = {},
    trailPass: TrailId? = null,
    onWatchAdForTrail: (TrailId) -> Unit = {},
    selectedEpithet: Epithet? = null,
    onSelectEpithet: (Epithet?) -> Unit = {}
) {
    // Uhr und Kalender als Rückfallwert einmal pro Öffnen ablesen, nicht pro
    // Vorschau; wenn GameScreen eine aufgefrischte Uhr liefert, gilt diese.
    val fallbackClock = remember { deviceHourAndMonth() }
    val (displayHour, displayMonth) = resolveCollectionClock(hour, month, fallbackClock)

    // Eine Uhr für Schaufenster und Kacheln. Das Schaufenster schreibt ein
    // eigenes, stilles Spiel im READY fort (kein Zufall, kein Lauf), die
    // Kacheln rasten auf die Kadenz von frameKey (12 Hz) ein — feiner
    // ändert sich kein Vogel, und stehende Skins zeichnen nicht umsonst.
    val showcaseGame = remember { TimingGame(Random(0)) }
    val showcaseFx = remember { FxState() }
    val showcaseTick = remember { mutableLongStateOf(0L) }
    val previewElapsed = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = -1L
        var start = -1L
        while (true) {
            withFrameNanos { now ->
                if (start < 0) start = now
                val dt = if (last < 0) 0f else (now - last) / 1_000_000_000f
                last = now
                showcaseGame.update(dt)
                showcaseTick.longValue++
                val quantized = ((now - start) / 1_000_000_000f * 12f).toInt() / 12f
                if (quantized != previewElapsed.floatValue) previewElapsed.floatValue = quantized
            }
        }
    }
    val staticTileState = remember(displayHour, displayMonth) {
        SkinState(elapsed = 0f, hour = displayHour, month = displayMonth)
    }

    var tab by remember { mutableStateOf(initialTab) }
    // Was gerade im Schaufenster steht, je Reiter. Zu Beginn die eigene
    // Wahl — außer, die Sammlung wurde über das Banner „NEUE WELTEN“
    // geöffnet: Dann steht die erste neue Welt vorn.
    var viewSkin by remember { mutableStateOf(selected) }
    var viewScene by remember {
        mutableStateOf(
            if (initialTab == CollectionTab.WELT) {
                CollectionSeen.newScenes(newKeys).firstOrNull() ?: selectedScene
            } else {
                selectedScene
            }
        )
    }
    var viewSound by remember { mutableStateOf(selectedSound) }
    var viewTrail by remember { mutableStateOf(selectedTrail) }
    var viewFrame by remember { mutableStateOf(CardStyle.frame(selectedCardFrame, stats)) }
    val shownFrame = CardStyle.frame(selectedCardFrame, stats)
    val language = Locale.current.language

    // Jede Kachel wird nur einmal als angesehen gemeldet, auch wenn Tap
    // und Schaufenster sie im selben Moment melden.
    val reported = remember { mutableSetOf<String>() }
    fun see(key: String) {
        if (key in newKeys && reported.add(key)) onSeen(key)
    }

    val viewedKey = when (tab) {
        CollectionTab.VOGEL -> CollectionSeen.key(viewSkin)
        CollectionTab.WELT -> CollectionSeen.key(viewScene)
        CollectionTab.TON -> CollectionSeen.key(viewSound)
        CollectionTab.SPUR -> CollectionSeen.key(viewTrail)
        CollectionTab.RAHMEN -> CollectionSeen.key(viewFrame)
    }
    // Was im Schaufenster steht, ist angesehen — auch das, was beim
    // Öffnen oder beim Reiterwechsel schon vorne steht.
    LaunchedEffect(viewedKey, newKeys) { see(viewedKey) }

    fun skinAvailable(id: SkinId) = SkinPaint.isUnlocked(id, stats) || id == skinPass
    fun sceneAvailable(id: SceneId) = ScenePaint.isUnlocked(id, stats) || id == scenePass
    fun soundAvailable(id: SoundSetId) = SoundBank.isUnlocked(id, stats) || id == soundPass
    fun trailAvailable(id: TrailId) = TrailPaint.isUnlocked(id, stats) || id == trailPass

    val currentOnClose by rememberUpdatedState(onClose)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(OutlineColor)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { currentOnClose() })
            }
            .windowInsetsPadding(WindowInsets.systemBars)
    ) {
        val availableWidth = maxWidth
        Column(modifier = Modifier.fillMaxSize()) {
            // Der Kopf gehört zum Rand: Ein Tap auf ihn schließt wie
            // früher „TIPPEN ZUM SCHLIESSEN“, das X steht rechts.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HEADER_HEIGHT)
            ) {
                // Auf Höhe der Knopfmitte, nicht der Kopfmitte.
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(start = 72.dp, end = 72.dp, top = CORNER_BUTTON_PADDING)
                        .height(48.dp)
                ) {
                    val headerFontScale = LocalDensity.current.fontScale
                    val title = stringResource(Res.string.collection)
                    val titleSize = overlayTitleSize(
                        maxWidth = availableWidth,
                        text = title,
                        fontScale = headerFontScale,
                        baseSp = 28f,
                        horizontalMargin = 144.dp,
                        maxFontScale = 1.15f
                    )
                    Text(
                        text = title,
                        style = ScoreShadowStyle,
                        fontSize = titleSize,
                        lineHeight = proportionalLineHeight(titleSize, factor = 1.08f),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Alles darunter schluckt Taps: Wer in der Sammlung daneben
            // tippt, will weiterschauen, nicht gehen.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(Unit) { detectTapGestures(onTap = {}) }
            ) {
                val showSkin = if (tab == CollectionTab.VOGEL) viewSkin else selected
                val showScene = if (tab == CollectionTab.WELT) viewScene else selectedScene
                val showTrail = if (tab == CollectionTab.SPUR) viewTrail else selectedTrail
                val viewedOpen = when (tab) {
                    CollectionTab.VOGEL -> skinAvailable(viewSkin)
                    CollectionTab.WELT -> sceneAvailable(viewScene)
                    CollectionTab.TON -> soundAvailable(viewSound)
                    CollectionTab.SPUR -> trailAvailable(viewTrail)
                    CollectionTab.RAHMEN -> CardStyle.isUnlocked(viewFrame, stats)
                }
                val activeEpithetLabel = if (tab == CollectionTab.RAHMEN) {
                    CardStyle.epithet(selectedEpithet, stats)?.let { CardStyle.label(it, language) }
                } else null
                Showcase(
                    tick = { showcaseTick.longValue },
                    game = showcaseGame,
                    fx = showcaseFx,
                    skin = showSkin,
                    scene = showScene,
                    trail = showTrail,
                    frame = if (tab == CollectionTab.RAHMEN) viewFrame else null,
                    hour = displayHour,
                    month = displayMonth,
                    locked = !viewedOpen,
                    titleBadge = activeEpithetLabel
                )

                ShowcaseInfo(
                    tab = tab,
                    stats = stats,
                    month = displayMonth,
                    seasonDays = seasonDays,
                    currentDailyStreak = currentDailyStreak,
                    viewSkin = viewSkin,
                    viewScene = viewScene,
                    viewSound = viewSound,
                    viewTrail = viewTrail,
                    viewFrame = viewFrame,
                    selectedSkin = selected,
                    selectedScene = selectedScene,
                    selectedSound = selectedSound,
                    selectedTrail = selectedTrail,
                    shownFrame = shownFrame,
                    skinPass = skinPass,
                    scenePass = scenePass,
                    soundPass = soundPass,
                    trailPass = trailPass,
                    adOfferReady = adOfferReady,
                    onWatchAdFor = onWatchAdFor,
                    onWatchAdForScene = onWatchAdForScene,
                    onWatchAdForSound = onWatchAdForSound,
                    onWatchAdForTrail = onWatchAdForTrail,
                    onPreviewSound = onPreviewSound
                )

                CollectionTabs(
                    current = tab,
                    stats = stats,
                    newKeys = newKeys,
                    onTab = { tab = it }
                )

                val gridState = rememberLazyGridState()
                LaunchedEffect(tab) { gridState.scrollToItem(0) }

                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(4),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                ) {
                    when (tab) {
                        CollectionTab.VOGEL -> {
                            // Die Familien bleiben als Zwischenüberschriften:
                            // Sie sagen, wonach die nächsten Kacheln
                            // funktionieren — Muster, Zeit, Spielstand, Kauf.
                            SkinFamily.entries.forEach { family ->
                                item(key = "family-${family.name}", span = { GridItemSpan(maxLineSpan) }) {
                                    Box(contentAlignment = Alignment.Center) {
                                        SkinFamilyHeading(familyTitle(family))
                                    }
                                }
                                // Das Gönner-Angebot steht unter seiner
                                // Familie und nirgends sonst.
                                if (family == SkinFamily.GOENNER &&
                                    (stats.patronOwned || patronPrice != null)
                                ) {
                                    item(key = "patron-offer", span = { GridItemSpan(maxLineSpan) }) {
                                        PatronOffer(
                                            owned = stats.patronOwned,
                                            price = patronPrice.orEmpty(),
                                            adsAlreadyRemoved = adsAlreadyRemoved,
                                            onPatron = onPatron
                                        )
                                    }
                                }
                                items(SKINS_BY_FAMILY[family].orEmpty(), key = { "skin-${it.name}" }) { skin ->
                                    val progress = CollectionProgress.skin(skin, stats, displayMonth, seasonDays, currentDailyStreak)
                                    val available = skinAvailable(skin)
                                    val animated = SkinPaint.isAnimated(skin)
                                    val staticCells = if (animated) {
                                        null
                                    } else {
                                        remember(skin, staticTileState) {
                                            LongArray(169).also {
                                                fillKugelBirdCells(
                                                    it,
                                                    skin,
                                                    staticTileState,
                                                    SkinPaint.shine(skin, staticTileState)
                                                )
                                            }
                                        }
                                    }
                                    val tileCache = if (animated) remember(skin) { TileBirdCache() } else null
                                    CollectionTile(
                                        label = skinTitle(skin),
                                        open = available,
                                        progress = progress,
                                        isSelected = skin == selected,
                                        isViewed = skin == viewSkin,
                                        isNew = CollectionSeen.key(skin) in newKeys,
                                        onClick = {
                                            viewSkin = skin
                                            see(CollectionSeen.key(skin))
                                            if (available && skin != selected) onSelect(skin)
                                        }
                                    ) {
                                        val cells = if (staticCells != null) {
                                            staticCells
                                        } else {
                                            val tileState = SkinState(
                                                elapsed = previewElapsed.floatValue,
                                                hour = displayHour,
                                                month = displayMonth
                                            )
                                            tileCache!!.cellsFor(skin, tileState)
                                        }
                                        val d = size.minDimension
                                        // Dieselbe Kugel wie im Spiel (BevelPaint.kugel):
                                        // Wer hier einen Skin wählt, soll ihn so sehen,
                                        // wie er dann über die Bahn fliegt.
                                        drawPixelCircle(
                                            outline = OutlineColor,
                                            centerX = size.width / 2f,
                                            centerY = size.height / 2f,
                                            radius = d / 2f,
                                            alpha = if (available) 1f else LOCKED_ALPHA
                                        ) { col, row ->
                                            Color(cells[row * 13 + col])
                                        }
                                    }
                                }
                            }
                        }
                        CollectionTab.WELT -> items(ScenePaint.ORDER, key = { "scene-${it.name}" }) { scene ->
                            val progress = CollectionProgress.scene(scene, stats, currentDailyStreak)
                            val available = sceneAvailable(scene)
                            CollectionTile(
                                label = sceneTitle(scene),
                                open = available,
                                progress = progress,
                                isSelected = scene == selectedScene,
                                isViewed = scene == viewScene,
                                isNew = CollectionSeen.key(scene) in newKeys,
                                onClick = {
                                    viewScene = scene
                                    see(CollectionSeen.key(scene))
                                    if (available && scene != selectedScene) onSelectScene(scene)
                                }
                            ) {
                                drawScenePreview(scene, alpha = if (available) 1f else LOCKED_ALPHA)
                            }
                        }
                        CollectionTab.TON -> items(SoundBank.ORDER, key = { "sound-${it.name}" }) { sound ->
                            val progress = CollectionProgress.sound(sound, stats, currentDailyStreak)
                            val available = soundAvailable(sound)
                            CollectionTile(
                                label = soundTitle(sound),
                                open = available,
                                progress = progress,
                                isSelected = sound == selectedSound,
                                isViewed = sound == viewSound,
                                isNew = CollectionSeen.key(sound) in newKeys,
                                onClick = {
                                    viewSound = sound
                                    see(CollectionSeen.key(sound))
                                    // Die Hörprobe gibt es für jedes Set, auch
                                    // gesperrt: Wer es hört, will es haben.
                                    onPreviewSound(sound)
                                    if (available && sound != selectedSound) onSelectSound(sound)
                                }
                            ) {
                                drawSoundPreview(sound, alpha = if (available) 1f else LOCKED_ALPHA)
                            }
                        }
                        CollectionTab.SPUR -> items(TrailPaint.ORDER, key = { "trail-${it.name}" }) { trailId ->
                            val progress = CollectionProgress.trail(trailId, stats, currentDailyStreak)
                            val available = trailAvailable(trailId)
                            CollectionTile(
                                label = trailTitle(trailId),
                                open = available,
                                progress = progress,
                                isSelected = trailId == selectedTrail,
                                isViewed = trailId == viewTrail,
                                isNew = CollectionSeen.key(trailId) in newKeys,
                                onClick = {
                                    viewTrail = trailId
                                    see(CollectionSeen.key(trailId))
                                    if (available && trailId != selectedTrail) onSelectTrail(trailId)
                                }
                            ) {
                                drawTrailPreview(trailId, alpha = if (available) 1f else LOCKED_ALPHA)
                            }
                        }
                        CollectionTab.RAHMEN -> {
                            items(CardFrame.entries, key = { "frame-${it.name}" }) { frame ->
                                val progress = CollectionProgress.frame(frame, stats)
                                CollectionTile(
                                    label = frameTitle(frame),
                                    open = progress.unlocked,
                                    progress = progress,
                                    isSelected = frame == shownFrame,
                                    isViewed = frame == viewFrame,
                                    isNew = CollectionSeen.key(frame) in newKeys,
                                    onClick = {
                                        viewFrame = frame
                                        see(CollectionSeen.key(frame))
                                        if (progress.unlocked && frame != shownFrame) onSelectCardFrame(frame)
                                    }
                                ) {
                                    drawCardFramePreview(frame, alpha = if (progress.unlocked) 1f else LOCKED_ALPHA)
                                }
                            }
                            val unlockedTitles = CardStyle.unlockedEpithets(stats)
                            if (unlockedTitles.isNotEmpty()) {
                                item(key = "title-heading", span = { GridItemSpan(maxLineSpan) }) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                                    ) {
                                        SkinFamilyHeading(stringResource(Res.string.title_heading))
                                        Text(
                                            text = stringResource(Res.string.title_subtitle),
                                            fontFamily = Bytesized,
                                            fontSize = 10.sp,
                                            color = PanelSand.copy(alpha = 0.78f),
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(top = 2.dp)
                                        )
                                    }
                                }
                                val activeTitle = selectedEpithet?.takeIf { it in unlockedTitles }
                                item(key = "title-auto", span = { GridItemSpan(2) }) {
                                    TitleChip(
                                        label = stringResource(Res.string.title_auto),
                                        selected = activeTitle == null,
                                        onClick = { onSelectEpithet(null) }
                                    )
                                }
                                items(unlockedTitles, key = { "title-${it.name}" }, span = { GridItemSpan(2) }) { ep ->
                                    TitleChip(
                                        label = CardStyle.label(ep, language),
                                        selected = activeTitle == ep,
                                        onClick = { onSelectEpithet(ep) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Das X liegt wie in jedem Overlay genau dort, wo im
        // Startbildschirm die Einstellungen sitzen.
        OverlayCloseButton(
            onClose = onClose,
            contentDescription = stringResource(Res.string.ctl_close),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(CORNER_BUTTON_PADDING)
        )
    }
}

/**
 * Höhe des Kopfs mit Titel und X — er zählt zum Rand und schließt beim
 * Tippen. Der Eckknopf (48 dp plus 4 dp Schatten) sitzt 16 dp unter der
 * Oberkante; darunter bleiben 8 dp Luft bis zum Schaufenster.
 */
internal fun resolveCollectionClock(hour: Int, month: Int, fallback: Pair<Int, Int>): Pair<Int, Int> {
    val resolvedHour = if (hour in 0..23) hour else fallback.first
    val resolvedMonth = if (month in 1..12) month else fallback.second
    return resolvedHour to resolvedMonth
}

private val HEADER_HEIGHT = 76.dp

/** Wie blass gesperrte Vorschauen sind. */
private const val LOCKED_ALPHA = 0.3f

/** Wie groß der Vogel im Schaufenster gegenüber dem Spielbild steht. */
private const val SHOWCASE_BIRD_SCALE = 2.4f

private val TileBackground = Color(0xFF4A3642)
private val TileEdge = Color(0xFF1A1016)

private val SKINS_BY_FAMILY: Map<SkinFamily, List<SkinId>> =
    SkinFamily.entries.associateWith { f -> SkinPaint.ORDER.filter { SkinPaint.family(it) == f } }

private val SPACE_PREVIEW_STARS = floatArrayOf(
    0.2f, 0.2f, 0.7f, 0.16f, 0.45f, 0.32f, 0.8f, 0.42f, 0.25f, 0.55f, 0.62f, 0.7f, 0.18f, 0.78f
)

private class TileBirdCache {
    private var frameKey: Int = Int.MIN_VALUE
    private var shineArgb: Long = 0L
    private val cells = LongArray(169)

    fun cellsFor(skin: SkinId, state: SkinState): LongArray {
        val nextKey = SkinPaint.frameKey(skin, state)
        val nextShine = SkinPaint.shine(skin, state)
        if (frameKey != nextKey || shineArgb != nextShine) {
            fillKugelBirdCells(cells, skin, state, nextShine)
            frameKey = nextKey
            shineArgb = nextShine
        }
        return cells
    }
}

private class ShowcaseFrameCache {
    var cols = -1
    var rows = -1
    var rects: List<FrameRect> = emptyList()
}

/**
 * Das Schaufenster: ein Stück Spielbild in der angesehenen Welt mit dem
 * angesehenen Vogel — gezeichnet mit denselben Funktionen wie das Spiel
 * ([drawScenery], [drawGroundStrip], [drawTrack], [drawTimingDot]), damit
 * die Vorschau nicht lügt. Im Reiter RAHMEN liegt der Rahmen darum.
 * Gesperrtes bekommt einen Schleier und „VORSCHAU · GESPERRT“.
 */
@Composable
private fun Showcase(
    tick: () -> Long,
    game: TimingGame,
    fx: FxState,
    skin: SkinId,
    scene: SceneId,
    trail: TrailId,
    frame: CardFrame?,
    hour: Int,
    month: Int,
    locked: Boolean,
    titleBadge: String? = null
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(SHOWCASE_HEIGHT)
            .clipToBounds()
    ) {
        // Wie weit der Rahmen nach innen reicht: Schriftzug und Ring
        // bleiben innerhalb der Rahmenkante.
        val depth = remember(frame) { showcaseFrameDepth(frame) }
        val frameCache = remember(frame) { ShowcaseFrameCache() }
        Canvas(modifier = Modifier.fillMaxSize()) {
            tick() // pro Frame neu zeichnen
            drawShowcase(game, fx, skin, scene, trail, hour, month, depth.toPx())
            if (locked) drawRect(color = TileEdge.copy(alpha = 0.35f))
            drawShowcaseFrame(frame, fx, frameCache)
        }
        if (locked) {
            val previewLabel = bindSpacedPunctuation(stringResource(Res.string.collection_locked_preview))
            val badgeFontSize = singleLineFitSize(
                availableWidth = maxWidth - (depth + 16.dp) * 2,
                text = previewLabel,
                fontScale = LocalDensity.current.fontScale,
                baseSp = 14f,
                minSp = 9f,
                maxFontScale = 1.2f
            )
            Text(
                text = previewLabel,
                style = ScoreShadowStyle,
                fontSize = badgeFontSize,
                lineHeight = proportionalLineHeight(badgeFontSize, factor = 1.12f),
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(start = depth + 8.dp, end = depth + 8.dp, top = depth + SHOWCASE_LABEL_TOP)
                    .background(OutlineColor.copy(alpha = 0.72f))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        } else if (titleBadge != null) {
            // Live-Vorschau des gewählten Kartentitels im Score-Karten-Schild!
            val plaqueText = bindSpacedPunctuation(titleBadge)
            val plaqueFontSize = singleLineFitSize(
                availableWidth = maxWidth - (depth + 20.dp) * 2,
                text = plaqueText,
                fontScale = LocalDensity.current.fontScale,
                baseSp = 13f,
                minSp = 9f,
                maxFontScale = 1.15f
            )
            Text(
                text = plaqueText,
                fontFamily = Bytesized,
                fontSize = plaqueFontSize,
                lineHeight = proportionalLineHeight(plaqueFontSize, factor = 1.12f),
                color = DotBody,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(start = depth + 12.dp, end = depth + 12.dp, top = depth + SHOWCASE_LABEL_TOP)
                    .background(OutlineColor)
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
    }
}

private val SHOWCASE_HEIGHT = 168.dp

/** Abstand des Schriftzugs „VORSCHAU · GESPERRT“ unter der Rahmenkante. */
private val SHOWCASE_LABEL_TOP = 6.dp

/**
 * Das Band oben im Schaufenster (unter der Rahmenkante), das dem
 * Schriftzug gehört. Der Ring beginnt erst darunter — auch wenn nichts
 * gesperrt ist, damit das Bild beim Blättern nicht springt.
 */
private val SHOWCASE_LABEL_BAND = 36.dp

/** Luft zwischen Ring und Bodenkante (bzw. unterer Rahmenkante). */
private val SHOWCASE_RING_BOTTOM = 10.dp

/**
 * Wo im Schaufenster die Bodenkante liegt, als Anteil der Höhe. Darunter
 * bleibt ein Fünftel für Boden und Grasnarbe — genug, dass die Welt
 * steht, statt am unteren Rand abgeschnitten zu wirken.
 */
private const val SHOWCASE_GROUND_SHARE = 0.8f

/** Größter Ring im Schaufenster, als Anteil der Höhe. */
private const val SHOWCASE_RING_MAX = 0.27f

/**
 * Wie tief der Rahmen von oben ins Schaufenster reicht — aus derselben
 * Tabelle, mit der er gezeichnet wird ([drawShowcaseFrame]).
 */
private fun showcaseFrameDepth(frame: CardFrame?): androidx.compose.ui.unit.Dp = when (frame) {
    null -> 0.dp
    CardFrame.SCHLICHT -> 4.dp
    else -> {
        val zeilen = (SHOWCASE_HEIGHT / FRAME_CELL).roundToInt().coerceAtLeast(1)
        val zellen = CardStyle.frameRects(frame, 200, zeilen)
            // Nur Stücke der oberen Kante; die Seitenbänder reichen
            // von oben bis unten und zählen hier nicht.
            .filter { it.row + it.rows < zeilen / 3 }
            .maxOfOrNull { it.row + it.rows } ?: 0
        FRAME_CELL * zellen
    }
}

/** Kantenlänge einer Rahmenzelle im Schaufenster (proportional zur Karte). */
private val FRAME_CELL = 1.15.dp

internal inline fun DrawScope.withDrawContextSize(
    virtualSize: Size,
    block: DrawScope.() -> Unit
) {
    val previousSize = drawContext.size
    drawContext.size = virtualSize
    try {
        block()
    } finally {
        drawContext.size = previousSize
    }
}

private fun DrawScope.drawShowcase(
    game: TimingGame,
    fx: FxState,
    skin: SkinId,
    scene: SceneId,
    trail: TrailId,
    hour: Int,
    month: Int,
    frameDepth: Float
) {
    val w = size.width
    val h = size.height
    if (!hasDrawableBounds(w, h)) return
    // Gröber gerastert als das Spielbild: Das Schaufenster ist klein, und
    // die Pixel sollen trotzdem als Pixel lesbar bleiben.
    val cell = (h / 110f).roundToInt().toFloat().coerceAtLeast(2f)
    val kulisse = ScenePaint.of(scene)

    val sky = Color(kulisse.sky[0])
    drawRect(color = sky)
    when (kulisse.backdrop?.kind) {
        BackdropKind.AURORA -> {
            drawPolarSkyDetails(game.elapsed, cell, h * SHOWCASE_GROUND_SHARE * 0.65f)
            drawAuroraCurtains(
                colors = kulisse.backdrop!!.colors,
                time = game.elapsed,
                cell = cell,
                topY = h * 0.02f,
                bandHeight = h * 0.42f
            )
        }
        BackdropKind.RIFF -> {
            drawDeepLightShafts(game.elapsed, cell)
        }
        BackdropKind.VULKANKETTE -> {
            drawVolcanoSkyGlow(game.elapsed, cell, h * SHOWCASE_GROUND_SHARE)
            drawVolcanoAshClouds(game.elapsed, cell, top = h * 0.04f, bottom = h * 0.30f)
            for (i in 0 until 10) {
                val lift = (game.elapsed * (0.28f + (i % 3) * 0.08f) + i * 0.13f) % 1f
                val ex = (w * (0.08f + (i * 0.092f)) + kotlin.math.sin(game.elapsed * 2f + i) * cell * 2.5f)
                val ey = h * SHOWCASE_GROUND_SHARE - lift * h * 0.70f
                drawRect(Color(0xFFFFD847), Offset(ex, ey), Size(cell * 1.1f, cell * 1.1f), alpha = (1f - lift) * 0.9f)
            }
        }
        BackdropKind.PAGODE -> {
            kulisse.cloud?.let { cloud ->
                drawClouds(Color(cloud), game.elapsed, cell, top = h * 0.06f, bottom = h * 0.3f, speed = 2f)
            }
            for (i in 0 until 12) {
                val fall = (game.elapsed * (0.20f + (i % 3) * 0.06f) + i * 0.17f) % 1f
                val px0 = (w * (0.05f + i * 0.082f) + kotlin.math.sin(game.elapsed * 1.7f + i) * cell * 3f)
                val py0 = fall * h * SHOWCASE_GROUND_SHARE
                drawRect(Color(0xFFFF6FA2), Offset(px0, py0), Size(cell * 1.8f, cell * 1.1f), alpha = 0.9f)
                drawRect(Color(0xFFFFF4F8), Offset(px0, py0), Size(cell * 0.8f, cell * 0.6f), alpha = 0.95f)
            }
        }
        BackdropKind.FABRIK -> {
            kulisse.cloud?.let { cloud ->
                drawClouds(
                    Color(cloud),
                    game.elapsed,
                    cell,
                    top = h * 0.05f,
                    bottom = h * 0.28f,
                    speed = 1.6f,
                    light = Color(0xFFFFEAE4)
                )
            }
            for (i in 0 until 8) {
                val lift = (game.elapsed * (0.24f + (i % 3) * 0.07f) + i * 0.19f) % 1f
                val ex = w * (0.10f + i * 0.11f) + kotlin.math.sin(game.elapsed * 1.9f + i) * cell * 2f
                val ey = h * SHOWCASE_GROUND_SHARE * 0.60f - lift * h * 0.42f
                val col = if (i % 2 == 0) Color(0xFFFFE8A8) else Color(0xFFFF8850)
                drawRect(col, Offset(ex, ey), Size(cell * 1.1f, cell * 1.1f), alpha = (1f - lift) * 0.85f)
            }
        }
        else -> {
            kulisse.cloud?.let { cloud ->
                drawClouds(Color(cloud), game.elapsed, cell, top = h * 0.06f, bottom = h * 0.3f, speed = 2f)
            }
        }
    }

    // Die Welt rechnet in Anteilen der Bildhöhe (Bodenkante bei 88 %,
    // Requisiten und Hintergrund-Ebenen als Anteil davon) — gebaut für das
    // hohe Spielbild. Im flachen Schaufenster blieb davon nur ein
    // schmaler Streifen: Boden abgeschnitten, Bäume winzig, der Ring
    // mitten in der Grasnarbe. Deshalb wird sie auf eine höhere,
    // gedachte Fläche gezeichnet und davon das untere Stück gezeigt —
    // so, dass die Bodenkante bei SHOWCASE_GROUND_SHARE der Höhe liegt.
    val groundShare = ScenePaint.groundY(1f)
    val virtualHeight = h * (1f - SHOWCASE_GROUND_SHARE) / (1f - groundShare)
    val shift = h - virtualHeight
    translate(top = shift) {
        withDrawContextSize(Size(w, virtualHeight)) {
            drawBackdrop(kulisse.backdrop, kulisse.backdrop?.colors.orEmpty(), game.elapsed, cell)
            drawScenery(game, cell, kulisse.props)
            kulisse.ground?.let { drawGroundStrip(cell, it) }
        }
    }
    val groundLine = ScenePaint.groundY(virtualHeight) + shift

    // Die Bahn als Ring, der Vogel darauf größer als im Spiel: Im
    // Schaufenster soll man sein Muster erkennen. Der Ring bleibt
    // innerhalb der Rahmenkante, unter dem Band, das oben dem Schriftzug
    // „VORSCHAU · GESPERRT“ gehört, und über der Bodenkante — wie im
    // Spiel, wo die Bahn nie den Boden berührt.
    val top = frameDepth + SHOWCASE_LABEL_BAND.toPx()
    val bottom = minOf(h - frameDepth, groundLine) - SHOWCASE_RING_BOTTOM.toPx()
    val radius = minOf((bottom - top) / 2f, h * SHOWCASE_RING_MAX)
    if (radius > 0f) {
        val cx = w / 2f
        val cy = (top + bottom) / 2f
        drawTrack(game, cx, cy, radius, cell, scene, fx = fx)
        // Den Schweif UNSKALIERT direkt auf dem echten Ringbogen zeichnen,
        // damit er sauber hinter Dottie entlang der Kreisbahn läuft!
        val dotR = (h * DOT_RADIUS_SHARE * SHOWCASE_BIRD_SCALE).coerceAtMost(radius * 0.42f)
        drawTimingTrail(
            game = game,
            cx = cx,
            cy = cy,
            radius = radius,
            r = dotR,
            skin = skin,
            cell = cell,
            trail = trail,
            reducedMotion = fx.reducedMotion
        )
        val px = cx + cos(game.angle) * radius
        val py = cy + sin(game.angle) * radius
        scale(SHOWCASE_BIRD_SCALE, pivot = Offset(px, py)) {
            drawTimingDot(game, fx, cx, cy, radius, skin, hour, month, cell, trail = trail, drawTrail = false)
        }
    }
}

/**
 * Der Rahmen um das Schaufenster im Reiter RAHMEN — aus derselben
 * Tabelle wie Karte und Game-Over ([CardStyle.frameRects]).
 */
private fun DrawScope.drawShowcaseFrame(frame: CardFrame?, fx: FxState, cache: ShowcaseFrameCache) {
    if (frame == null || !hasDrawableBounds(size.width, size.height)) return
    if (frame == CardFrame.SCHLICHT) {
        val strokeWidth = 4.dp.toPx()
        if (size.width > strokeWidth && size.height > strokeWidth) {
            val half = strokeWidth / 2f
            drawRect(
                color = OutlineColor,
                topLeft = Offset(half, half),
                size = Size(size.width - strokeWidth, size.height - strokeWidth),
                style = fx.strokeFor(strokeWidth)
            )
        }
        return
    }
    val zelle = FRAME_CELL.toPx()
    val spalten = (size.width / zelle).roundToInt().coerceAtLeast(1)
    val zeilen = (size.height / zelle).roundToInt().coerceAtLeast(1)
    val breite = size.width / spalten
    val hoehe = size.height / zeilen
    if (cache.cols != spalten || cache.rows != zeilen) {
        cache.rects = CardStyle.frameRects(frame, spalten, zeilen)
        cache.cols = spalten
        cache.rows = zeilen
    }
    val rects = cache.rects
    for (i in rects.indices) {
        val r = rects[i]
        drawRect(
            color = Color(r.tone.argb),
            topLeft = Offset(r.col * breite, r.row * hoehe),
            size = Size(r.cols * breite, r.rows * hoehe)
        )
    }
}

/**
 * Name, Bedingung und Stand der angesehenen Kachel, darunter der eine
 * Knopf, den es gerade braucht: der Spot für einen gesperrten Skin oder
 * die Hörprobe bei Tönen. Die Höhe steht fest, damit das Raster darunter
 * nicht springt.
 */
internal data class CollectionLockedStatusLayout(
    val text: String,
    val fontSize: TextUnit
)

private fun joinedStatusLayout(
    availableWidth: Dp,
    primary: String,
    secondary: String?,
    fontScale: Float,
    minSingleSp: Float = 11f,
    minSplitSp: Float = 9.5f
): CollectionLockedStatusLayout {
    val safeScale = safeFontScale(fontScale)
    val cappedVisualSp = 14f * safeScale.coerceAtMost(1.2f)
    val boundPrimary = bindSpacedPunctuation(primary)
    val boundSecondary = secondary?.let(::bindSpacedPunctuation)
    if (boundSecondary.isNullOrBlank()) {
        return CollectionLockedStatusLayout(
            text = boundPrimary,
            fontSize = singleLineFitSize(
                availableWidth = availableWidth,
                text = boundPrimary,
                fontScale = fontScale,
                baseSp = 14f,
                minSp = minSingleSp,
                maxFontScale = 1.2f
            )
        )
    }
    val single = "$boundPrimary · $boundSecondary"
    val availableDp = availableWidth.value.coerceAtLeast(24f)
    val letterSpacingDp = 0.5f * safeScale
    val singleChars = single.length.coerceAtLeast(1)
    val singleUsableDp = (availableDp - singleChars * letterSpacingDp).coerceAtLeast(availableDp * 0.5f)
    val singleVisualSp = singleUsableDp / (singleChars * 0.52f)
    if (singleVisualSp >= minSingleSp) {
        return CollectionLockedStatusLayout(
            text = single,
            fontSize = (minOf(cappedVisualSp, singleVisualSp) / safeScale).sp
        )
    }
    val longestLine = if (boundPrimary.length >= boundSecondary.length) boundPrimary else boundSecondary
    return CollectionLockedStatusLayout(
        text = "$boundPrimary\n$boundSecondary",
        fontSize = singleLineFitSize(
            availableWidth = availableWidth,
            text = longestLine,
            fontScale = fontScale,
            baseSp = 14f,
            minSp = minSplitSp,
            maxFontScale = 1.2f
        )
    )
}

internal fun collectionLockedStatusLayout(
    availableWidth: Dp,
    locked: String,
    hint: String?,
    fontScale: Float
): CollectionLockedStatusLayout = joinedStatusLayout(
    availableWidth = availableWidth,
    primary = locked,
    secondary = hint,
    fontScale = fontScale
)

internal fun collectionDayPassStatusLayout(
    availableWidth: Dp,
    selectedLabel: String,
    passLabel: String,
    isSelected: Boolean,
    fontScale: Float
): CollectionLockedStatusLayout = if (isSelected) {
    joinedStatusLayout(
        availableWidth = availableWidth,
        primary = selectedLabel,
        secondary = passLabel,
        fontScale = fontScale
    )
} else {
    joinedStatusLayout(
        availableWidth = availableWidth,
        primary = passLabel,
        secondary = null,
        fontScale = fontScale
    )
}

internal data class EmDashSplitLayout(
    val text: String,
    val fontSize: TextUnit
)

internal fun emDashSplitLayout(
    availableWidth: Dp,
    text: String,
    fontScale: Float,
    baseSp: Float,
    minSingleSp: Float,
    minSplitSp: Float,
    maxFontScale: Float = 1.2f
): EmDashSplitLayout {
    val bound = bindSpacedPunctuation(text)
    val safeScale = safeFontScale(fontScale)
    val cappedVisualSp = baseSp * safeScale.coerceAtMost(maxFontScale)
    val availableDp = availableWidth.value.coerceAtLeast(24f)
    val letterSpacingDp = 0.5f * safeScale
    val chars = bound.length.coerceAtLeast(1)
    val usableDp = (availableDp - chars * letterSpacingDp).coerceAtLeast(availableDp * 0.5f)
    val singleVisualSp = usableDp / (chars * 0.52f)
    if (singleVisualSp >= minSingleSp) {
        return EmDashSplitLayout(
            text = bound,
            fontSize = (minOf(cappedVisualSp, singleVisualSp) / safeScale).sp
        )
    }
    val sep = bound.indexOf(" — ")
    if (sep > 0) {
        val left = bound.substring(0, sep).trimEnd()
        val right = bound.substring(sep + 3).trimStart()
        if (left.isNotEmpty() && right.isNotEmpty()) {
            val longest = if (left.length >= right.length) left else right
            return EmDashSplitLayout(
                text = "$left\n$right",
                fontSize = singleLineFitSize(
                    availableWidth = availableWidth,
                    text = longest,
                    fontScale = fontScale,
                    baseSp = baseSp,
                    minSp = minSplitSp,
                    maxFontScale = maxFontScale
                )
            )
        }
    }
    return EmDashSplitLayout(
        text = bound,
        fontSize = singleLineFitSize(
            availableWidth = availableWidth,
            text = bound,
            fontScale = fontScale,
            baseSp = baseSp,
            minSp = minSplitSp,
            maxFontScale = maxFontScale
        )
    )
}

internal data class CollectionProgressLayout(
    val barWidth: Dp,
    val fontSize: TextUnit
)

internal fun collectionProgressLayout(
    availableWidth: Dp,
    progressText: String,
    fontScale: Float
): CollectionProgressLayout {
    val safeScale = safeFontScale(fontScale)
    val legacyBar = if (safeScale > 1.2f) 84.dp else 112.dp
    val barWidth = minOf(legacyBar, (availableWidth * 0.36f).coerceAtLeast(64.dp))
    val textAvailable = (availableWidth - barWidth - 8.dp).coerceAtLeast(24.dp)
    val fontSize = singleLineFitSize(
        availableWidth = textAvailable,
        text = progressText,
        fontScale = fontScale,
        baseSp = 13f,
        minSp = 9f,
        maxFontScale = 1.2f
    )
    return CollectionProgressLayout(barWidth = barWidth, fontSize = fontSize)
}

@Composable
private fun ShowcaseInfo(
    tab: CollectionTab,
    stats: SkinStats,
    month: Int,
    seasonDays: Int,
    currentDailyStreak: Int?,
    viewSkin: SkinId,
    viewScene: SceneId,
    viewSound: SoundSetId,
    viewTrail: TrailId,
    viewFrame: CardFrame,
    selectedSkin: SkinId,
    selectedScene: SceneId,
    selectedSound: SoundSetId,
    selectedTrail: TrailId,
    shownFrame: CardFrame,
    skinPass: SkinId?,
    scenePass: SceneId?,
    soundPass: SoundSetId?,
    trailPass: TrailId?,
    adOfferReady: Boolean,
    onWatchAdFor: (SkinId) -> Unit,
    onWatchAdForScene: (SceneId) -> Unit,
    onWatchAdForSound: (SoundSetId) -> Unit,
    onWatchAdForTrail: (TrailId) -> Unit,
    onPreviewSound: (SoundSetId) -> Unit
) {
    val name: String
    val hint: String?
    val progress: CollectionItemProgress
    val isSelected: Boolean
    var onPass = false
    when (tab) {
        CollectionTab.VOGEL -> {
            name = skinTitle(viewSkin)
            hint = skinHint(viewSkin)
            progress = CollectionProgress.skin(viewSkin, stats, month, seasonDays, currentDailyStreak)
            isSelected = viewSkin == selectedSkin
            onPass = viewSkin == skinPass && !progress.unlocked
        }
        CollectionTab.WELT -> {
            name = sceneTitle(viewScene)
            hint = sceneHint(viewScene)
            progress = CollectionProgress.scene(viewScene, stats, currentDailyStreak)
            isSelected = viewScene == selectedScene
            onPass = viewScene == scenePass && !progress.unlocked
        }
        CollectionTab.TON -> {
            name = soundTitle(viewSound)
            hint = soundHint(viewSound)
            progress = CollectionProgress.sound(viewSound, stats, currentDailyStreak)
            isSelected = viewSound == selectedSound
            onPass = viewSound == soundPass && !progress.unlocked
        }
        CollectionTab.SPUR -> {
            name = trailTitle(viewTrail)
            hint = trailHint(viewTrail)
            progress = CollectionProgress.trail(viewTrail, stats, currentDailyStreak)
            isSelected = viewTrail == selectedTrail
            onPass = viewTrail == trailPass && !progress.unlocked
        }
        CollectionTab.RAHMEN -> {
            name = frameTitle(viewFrame)
            hint = frameHint(viewFrame)
            progress = CollectionProgress.frame(viewFrame, stats)
            isSelected = viewFrame == shownFrame
        }
    }
    val open = progress.unlocked || onPass

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 10.dp)
    ) {
        val rawFontScale = LocalDensity.current.fontScale
        val isLockedStatus = !isSelected && !onPass && !open
        val lockedLabel = stringResource(Res.string.collection_locked)
        val selectedLabel = stringResource(Res.string.skin_selected)
        val passLabel = when (tab) {
            CollectionTab.WELT -> stringResource(Res.string.scene_pass_today)
            CollectionTab.TON -> stringResource(Res.string.sound_pass_today)
            CollectionTab.SPUR -> stringResource(Res.string.trail_pass_today)
            else -> stringResource(Res.string.skin_pass_today)
        }
        val status = when {
            isSelected -> selectedLabel
            onPass -> passLabel
            open && tab == CollectionTab.RAHMEN -> stringResource(Res.string.frame_on_card)
            open -> stringResource(Res.string.collection_unlocked)
            else -> lockedLabel + (hint?.let { " · $it" } ?: "")
        }
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val infoWidth = maxWidth
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val nameSize = singleLineFitSize(
                    availableWidth = infoWidth,
                    text = name,
                    fontScale = rawFontScale,
                    baseSp = 20f,
                    minSp = 13f,
                    maxFontScale = 1.2f
                )
                Text(
                    text = name,
                    style = ScoreShadowStyle,
                    fontSize = nameSize,
                    lineHeight = proportionalLineHeight(nameSize, factor = 1.12f),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                val statusText: String
                val statusSize: TextUnit
                when {
                    isLockedStatus -> {
                        val layout = collectionLockedStatusLayout(
                            availableWidth = infoWidth,
                            locked = lockedLabel,
                            hint = hint,
                            fontScale = rawFontScale
                        )
                        statusText = layout.text
                        statusSize = layout.fontSize
                    }
                    onPass -> {
                        val layout = collectionDayPassStatusLayout(
                            availableWidth = infoWidth,
                            selectedLabel = selectedLabel,
                            passLabel = passLabel,
                            isSelected = isSelected,
                            fontScale = rawFontScale
                        )
                        statusText = layout.text
                        statusSize = layout.fontSize
                    }
                    else -> {
                        statusText = bindSpacedPunctuation(status)
                        statusSize = singleLineFitSize(
                            availableWidth = infoWidth,
                            text = statusText,
                            fontScale = rawFontScale,
                            baseSp = 14f,
                            minSp = 10f
                        )
                    }
                }
                Text(
                    text = statusText,
                    fontFamily = Bytesized,
                    fontSize = statusSize,
                    lineHeight = proportionalLineHeight(statusSize),
                    color = when {
                        onPass -> GrassLight
                        isSelected -> DotBody
                        open -> Color.White.copy(alpha = 0.75f)
                        else -> Color.White.copy(alpha = 0.6f)
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        val axis = axisText(progress.axis)
        if (!progress.unlocked && axis != null) {
            val progressText = stringResource(
                Res.string.collection_progress,
                progress.current,
                progress.target,
                axis
            )
            Spacer(modifier = Modifier.height(6.dp))
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val layout = collectionProgressLayout(
                    availableWidth = maxWidth,
                    progressText = progressText,
                    fontScale = rawFontScale
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GoalBar(fraction = progress.fraction, modifier = Modifier.width(layout.barWidth), height = 10.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = progressText,
                        fontFamily = Bytesized,
                        fontSize = layout.fontSize,
                        lineHeight = proportionalLineHeight(layout.fontSize),
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
        }
        // Der Spot macht einen gesperrten Skin, eine gesperrte Welt oder ein
        // gesperrtes Ton-Set fuer heute spielbar. Goenner bleiben ausgenommen:
        // Ein Spot darf keinen Kauf ersetzen.
        val skinSpotOffer = tab == CollectionTab.VOGEL && !open && adOfferReady &&
            !SkinPaint.isPatron(viewSkin)
        val sceneSpotOffer = tab == CollectionTab.WELT && !open && adOfferReady
        val soundSpotOffer = tab == CollectionTab.TON && !open && adOfferReady
        val trailSpotOffer = tab == CollectionTab.SPUR && !open && adOfferReady
        val hasAction = skinSpotOffer || sceneSpotOffer || soundSpotOffer || trailSpotOffer || tab == CollectionTab.TON
        if (hasAction) {
            Spacer(modifier = Modifier.height(8.dp))
        }
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val maxButtonWidth = (maxWidth - PIXEL_SHADOW).coerceAtLeast(160.dp)
            when {
                skinSpotOffer -> PixelButton(
                    text = stringResource(Res.string.skin_pass_offer),
                    onClick = { onWatchAdFor(viewSkin) },
                    backgroundColor = GrassLight,
                    borderColor = TextDark,
                    textColor = TextDark,
                    width = minOf(260.dp, maxButtonWidth),
                    height = 40.dp,
                    borderWidth = 3.dp
                )
                sceneSpotOffer -> PixelButton(
                    text = stringResource(Res.string.scene_pass_offer),
                    onClick = { onWatchAdForScene(viewScene) },
                    backgroundColor = GrassLight,
                    borderColor = TextDark,
                    textColor = TextDark,
                    width = minOf(290.dp, maxButtonWidth),
                    height = 40.dp,
                    borderWidth = 3.dp
                )
                trailSpotOffer -> PixelButton(
                    text = stringResource(Res.string.trail_pass_offer),
                    onClick = { onWatchAdForTrail(viewTrail) },
                    backgroundColor = GrassLight,
                    borderColor = TextDark,
                    textColor = TextDark,
                    width = minOf(290.dp, maxButtonWidth),
                    height = 40.dp,
                    borderWidth = 3.dp
                )
                soundSpotOffer -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    PixelButton(
                        text = stringResource(Res.string.sound_pass_offer),
                        onClick = { onWatchAdForSound(viewSound) },
                        backgroundColor = GrassLight,
                        borderColor = TextDark,
                        textColor = TextDark,
                        width = minOf(290.dp, maxButtonWidth),
                        height = 36.dp,
                        borderWidth = 3.dp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    PixelButton(
                        text = stringResource(Res.string.collection_hear),
                        onClick = { onPreviewSound(viewSound) },
                        backgroundColor = PanelSand,
                        borderColor = TextDark,
                        textColor = TextDark,
                        width = minOf(180.dp, maxButtonWidth),
                        height = 36.dp,
                        borderWidth = 3.dp
                    )
                }
                tab == CollectionTab.TON -> PixelButton(
                    text = stringResource(Res.string.collection_hear),
                    onClick = { onPreviewSound(viewSound) },
                    backgroundColor = PanelSand,
                    borderColor = TextDark,
                    textColor = TextDark,
                    width = minOf(180.dp, maxButtonWidth),
                    height = 40.dp,
                    borderWidth = 3.dp
                )
            }
        }
    }
}

/** Worauf ein Balken zählt, als Wort — null, wo es nichts zu zählen gibt. */
@Composable
private fun axisText(axis: CollectionAxis): String? = when (axis) {
    CollectionAxis.NONE, CollectionAxis.PURCHASE -> null
    CollectionAxis.SOUND_COLLECTION -> stringResource(Res.string.sounds)
    CollectionAxis.TRAIL_COLLECTION -> stringResource(Res.string.stats_trails)
    else -> stringResource(goalAxisText(GoalAxis.valueOf(axis.name)))
}

/**
 * Die vier Reiter mit Zähler („12/46“) und rotem Punkt, solange darin
 * etwas NEU ist.
 */
@Composable
private fun CollectionTabs(
    current: CollectionTab,
    stats: SkinStats,
    newKeys: Set<String>,
    onTab: (CollectionTab) -> Unit
) {
    // Eine Leiste im Pixel-Stil wie die Kacheln darunter: gemeinsamer
    // dunkler Rahmen, dunkle Trennstriche, der aktive Reiter sandfarben
    // mit derselben Bevel-Kante wie die Eckknöpfe. Seitlich bündig mit dem Raster.
    val newText = stringResource(Res.string.collection_new)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(top = 4.dp)
            .height(TAB_HEIGHT)
            .background(TileEdge)
            .padding(TAB_BORDER),
        horizontalArrangement = Arrangement.spacedBy(TAB_BORDER)
    ) {
        CollectionTab.entries.forEach { t ->
            val (label, count, total, prefix) = when (t) {
                CollectionTab.VOGEL -> TabData(
                    stringResource(Res.string.tab_bird),
                    CollectionProgress.skinCount(stats),
                    CollectionProgress.SKIN_TOTAL,
                    CollectionSeen.SKIN
                )
                CollectionTab.WELT -> TabData(
                    stringResource(Res.string.tab_world),
                    CollectionProgress.sceneCount(stats),
                    CollectionProgress.SCENE_TOTAL,
                    CollectionSeen.SCENE
                )
                CollectionTab.TON -> TabData(
                    stringResource(Res.string.tab_sound),
                    CollectionProgress.soundCount(stats),
                    CollectionProgress.SOUND_TOTAL,
                    CollectionSeen.SOUND
                )
                CollectionTab.SPUR -> TabData(
                    stringResource(Res.string.tab_trail),
                    CollectionProgress.trailCount(stats),
                    CollectionProgress.TRAIL_TOTAL,
                    CollectionSeen.TRAIL
                )
                CollectionTab.RAHMEN -> TabData(
                    stringResource(Res.string.tab_frame),
                    CollectionProgress.frameCount(stats),
                    CollectionProgress.FRAME_TOTAL,
                    CollectionSeen.FRAME
                )
            }
            val active = t == current
            val hasNew = newKeys.any { it.startsWith(prefix) }
            val ink = if (active) TextDark else PanelSand
            val rawFontScale = LocalDensity.current.fontScale
            val safeFontScale = if (rawFontScale.isFinite() && rawFontScale > 0f) rawFontScale else 1f
            val clampedScale = safeFontScale.coerceAtMost(1.15f)
            val countSize = (11f * clampedScale / safeFontScale).sp
            val interactionSource = remember { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(if (active) PanelSand else TileBackground)
                    .drawBehind {
                        if (active) {
                            drawSandBevel(
                                Offset.Zero,
                                size,
                                edge = TAB_BORDER.toPx() / 2f,
                                pressed = pressed
                            )
                        } else if (pressed) {
                            drawRect(color = OutlineColor.copy(alpha = 0.2f))
                        }
                    }
                    .pixelPressable(role = Role.Tab, interactionSource = interactionSource) { onTab(t) }
                    .semantics { selected = active },
                contentAlignment = Alignment.Center
            ) {
                val tabWidth = maxWidth
                val compactDot = tabWidth < 66.dp
                val labelSize = collectionTabLabelSize(tabWidth, label, hasNew, rawFontScale)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // Der rote Punkt steht direkt hinter dem Wort, nicht
                    // lose in der Ecke.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 3.dp)
                    ) {
                        Text(
                            text = label,
                            fontFamily = Bytesized,
                            fontSize = labelSize,
                            lineHeight = proportionalLineHeight(labelSize, factor = 1.08f),
                            color = ink,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (hasNew) {
                            Spacer(modifier = Modifier.width(if (compactDot) 3.dp else 5.dp))
                            NewDot(dotSize = if (compactDot) 8.dp else 9.dp, contentDescription = newText)
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$count/$total",
                        fontFamily = Bytesized,
                        fontSize = countSize,
                        lineHeight = proportionalLineHeight(countSize, factor = 1.08f),
                        color = ink.copy(alpha = if (active) 0.7f else 0.6f),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

internal fun collectionTabLabelSize(
    tabWidth: Dp,
    label: String,
    hasNew: Boolean,
    fontScale: Float
): TextUnit {
    val baseSp = when {
        tabWidth < 68.dp -> 11.5f
        label.length >= 7 && hasNew -> 12f
        else -> 13f
    }
    val dotReserve = if (hasNew) (if (tabWidth < 66.dp) 10.dp else 14.dp) else 0.dp
    val available = (tabWidth - 6.dp - dotReserve).coerceAtLeast(22.dp)
    return singleLineFitSize(
        availableWidth = available,
        text = label,
        fontScale = fontScale,
        baseSp = baseSp,
        minSp = 7.5f,
        maxFontScale = 1.15f
    )
}

private val TAB_HEIGHT = 52.dp
private val TAB_BORDER = 3.dp

private data class TabData(val label: String, val count: Int, val total: Int, val prefix: String)

/**
 * Eine Kachel im Raster: Vorschau in der Mitte, gesperrt blass mit
 * kleinem Fortschrittsbalken, gewählt mit goldenem Rand, angesehen mit
 * weißem, NEU mit rotem Schild in der Ecke.
 */
@Composable
private fun CollectionTile(
    label: String,
    open: Boolean,
    progress: CollectionItemProgress,
    isSelected: Boolean,
    isViewed: Boolean,
    isNew: Boolean,
    onClick: () -> Unit,
    preview: DrawScope.() -> Unit
) {
    val lockedText = stringResource(Res.string.collection_locked)
    val newText = stringResource(Res.string.collection_new)
    val cd = buildString {
        append(label)
        if (!open) append(", ").append(lockedText)
        if (isNew && open) append(", ").append(newText)
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    BoxWithConstraints(
        modifier = Modifier
            .aspectRatio(1f)
            .background(TileBackground)
            .drawBehind {
                if (pressed) drawRect(OutlineColor.copy(alpha = 0.24f))
            }
            .border(
                width = 3.dp,
                color = when {
                    isSelected -> DotBody
                    isViewed -> Color.White
                    else -> TileEdge
                }
            )
            .pixelPressable(interactionSource = interactionSource, onClick = onClick)
            .semantics {
                contentDescription = cd
                selected = isSelected
            }
    ) {
        Canvas(
            modifier = Modifier
                .align(Alignment.Center)
                .offset(
                    x = if (pressed) 1.dp else 0.dp,
                    y = if (pressed) 1.dp else 0.dp
                )
                .fillMaxSize(0.58f)
        ) {
            preview()
        }
        val axisCounts = progress.axis != CollectionAxis.NONE && progress.axis != CollectionAxis.PURCHASE
        if (!open && axisCounts) {
            GoalBar(
                fraction = progress.fraction,
                height = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 6.dp, bottom = 5.dp)
            )
        }
        if (isNew && open) {
            NewBadge(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = 2.dp, y = 2.dp)
                    .clearAndSetSemantics {},
                maxWidth = (maxWidth - 4.dp).coerceAtLeast(24.dp)
            )
        }
    }
}

internal fun newBadgeFontSize(
    maxBadgeWidth: Dp,
    text: String,
    fontScale: Float
): TextUnit {
    val safeScale = safeFontScale(fontScale)
    if (maxBadgeWidth == Dp.Unspecified) {
        return (10f * safeScale.coerceAtMost(1.15f) / safeScale).sp
    }
    // 2 dp Rand links/rechts + 3 dp Innenabstand links/rechts = 10 dp.
    val available = (maxBadgeWidth - 10.dp).coerceAtLeast(16.dp)
    return singleLineFitSize(
        availableWidth = available,
        text = text,
        fontScale = fontScale,
        baseSp = 10f,
        minSp = 6.5f,
        maxFontScale = 1.15f
    )
}

/** Das rote „NEU“-Schild an einer Kachel. */
@Composable
internal fun NewBadge(
    modifier: Modifier = Modifier,
    maxWidth: Dp = Dp.Unspecified
) {
    Box(
        modifier = modifier
            .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier)
            .background(TileEdge)
            .padding(2.dp)
            .background(RecordRed)
            .padding(horizontal = 3.dp)
    ) {
        val badgeText = stringResource(Res.string.collection_new)
        val badgeSize = newBadgeFontSize(maxWidth, badgeText, LocalDensity.current.fontScale)
        Text(
            text = badgeText,
            fontFamily = Bytesized,
            fontSize = badgeSize,
            lineHeight = proportionalLineHeight(badgeSize, factor = 1.1f),
            color = Color.White,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Der rote Punkt: am Reiter und am Taster SAMMLUNG im Startbildschirm,
 * solange es in der Sammlung etwas NEU gibt.
 */
@Composable
internal fun NewDot(
    modifier: Modifier = Modifier,
    dotSize: Dp = 12.dp,
    contentDescription: String? = null
) {
    Canvas(
        modifier = modifier
            .size(dotSize)
            .then(
                if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                }
            )
    ) {
        val border = 2.dp.toPx()
        drawRect(color = TileEdge)
        val innerW = size.width - 2 * border
        val innerH = size.height - 2 * border
        if (innerW > 0f && innerH > 0f) {
            drawRect(
                color = RecordRed,
                topLeft = Offset(border, border),
                size = Size(innerW, innerH)
            )
        }
    }
}

/** Das Gönner-Angebot unter seiner Familie — oder ein Danke, wenn es gekauft ist. */
@Composable
internal fun PatronOffer(
    owned: Boolean,
    price: String,
    adsAlreadyRemoved: Boolean,
    onPatron: () -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val rawFontScale = LocalDensity.current.fontScale
        val text = when {
            owned -> stringResource(Res.string.patron_owned)
            adsAlreadyRemoved -> stringResource(Res.string.patron_pack_skins_only, price)
            else -> stringResource(Res.string.patron_pack, price)
        }
        val layout = emDashSplitLayout(
            availableWidth = (maxWidth - 32.dp).coerceAtLeast(24.dp),
            text = text,
            fontScale = rawFontScale,
            baseSp = 15f,
            minSingleSp = 10.5f,
            minSplitSp = 10f
        )
        if (!owned) {
            val interactionSource = remember { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .pixelPressable(interactionSource = interactionSource, onClick = onPatron)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(
                    text = layout.text,
                    fontFamily = Bytesized,
                    fontSize = layout.fontSize,
                    lineHeight = proportionalLineHeight(layout.fontSize),
                    color = DotBody.copy(alpha = if (pressed) 0.65f else 1f),
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Text(
                text = layout.text,
                fontFamily = Bytesized,
                fontSize = layout.fontSize,
                lineHeight = proportionalLineHeight(layout.fontSize),
                color = DotBody,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
    }
}

/**
 * Das Banner im Startbildschirm, wenn neue Welten auf sind:
 * „NEUE WELTEN: WÜSTE, MEER“. Mehrere Welten auf einmal (nach dem Update
 * oder wenn Skin und Welt zusammenfallen) stehen gesammelt in einer
 * Zeile. Tippen öffnet die Sammlung im Reiter WELT. Es ist bewusst flach
 * und sitzt dicht unter dem Rekord: Darunter beginnt der Ring, und in
 * seinem Inneren gehört der Platz dem Spiel (Hinweise von AP-22).
 */
@Composable
fun NewWorldsBanner(scenes: List<SceneId>, onClick: () -> Unit) {
    if (scenes.isEmpty()) return
    val names = scenes.map { sceneTitle(it) }.joinToString(", ")
    val text = bindSpacedPunctuation(
        if (scenes.size == 1) {
            stringResource(Res.string.collection_new_world, names)
        } else {
            stringResource(Res.string.collection_new_worlds, names)
        }
    )
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    BoxWithConstraints(
        modifier = Modifier.padding(top = 4.dp, start = 16.dp, end = 16.dp)
    ) {
        val bannerMaxWidth = maxWidth
        Box(
            modifier = Modifier
                .pixelPressable(interactionSource = interactionSource, onClick = onClick)
                .offset(
                    x = if (pressed) PIXEL_SHADOW else 0.dp,
                    y = if (pressed) PIXEL_SHADOW else 0.dp
                )
                .drawBehind {
                    val s = PIXEL_SHADOW.toPx()
                    val b = 3.dp.toPx()
                    if (!pressed) {
                        drawRect(TileEdge, topLeft = Offset(s, s), size = size)
                    }
                    drawRect(OutlineColor)
                    val innerW = size.width - 2 * b
                    val innerH = size.height - 2 * b
                    if (innerW > 0f && innerH > 0f) {
                        val innerTopLeft = Offset(b, b)
                        val innerSize = Size(innerW, innerH)
                        drawRect(RecordRed, topLeft = innerTopLeft, size = innerSize)
                        drawFaceBevel(
                            base = RecordRed,
                            topLeft = innerTopLeft,
                            size = innerSize,
                            edge = UI_BEVEL_EDGE.toPx(),
                            pressed = pressed
                        )
                    }
                }
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            val rawFontScale = LocalDensity.current.fontScale
            val bannerFontSize = singleLineFitSize(
                availableWidth = bannerMaxWidth - 24.dp,
                text = text,
                fontScale = rawFontScale,
                baseSp = 13f,
                minSp = 9f,
                maxFontScale = 1.15f
            )
            Text(
                text = text,
                fontFamily = Bytesized,
                fontSize = bannerFontSize,
                lineHeight = proportionalLineHeight(bannerFontSize),
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Vorschau einer Welt in einer Kachel: Tageshimmel, Bodenkante mit Narbe
 * und eine Requisite als Silhouette. Mehr passt nicht hinein — und
 * weniger wäre nicht auseinanderzuhalten.
 */
private fun DrawScope.drawScenePreview(scene: SceneId, alpha: Float) {
    val d = size.minDimension
    val paint = ScenePaint.of(scene)
    val border = d / 12f
    val horizon = d * 0.62f

    drawRect(color = OutlineColor, size = Size(d, d), alpha = alpha)
    drawRect(
        color = Color(paint.sky[0]),
        topLeft = Offset(border, border),
        size = Size(d - border * 2f, horizon - border),
        alpha = alpha
    )
    // Ohne Boden (WELTRAUM) läuft der Himmel bis unten durch und zeigt
    // dort seine Nachtstufe — die Kachel bleibt so trotzdem lesbar.
    val ground = paint.ground
    drawRect(
        color = Color(ground?.sand ?: paint.sky[6]),
        topLeft = Offset(border, horizon),
        size = Size(d - border * 2f, d - horizon - border),
        alpha = alpha
    )
    if (ground != null) {
        drawRect(
            color = Color(ground.turfLight),
            topLeft = Offset(border, horizon),
            size = Size(d - border * 2f, d * 0.07f),
            alpha = alpha
        )
    }
    val backdrop = paint.backdrop
    when {
        // WELTRAUM: Sterne und eine kleine Galaxie statt Requisiten.
        backdrop?.kind == BackdropKind.STERNENHIMMEL -> {
            val c = backdrop.colors
            val starSize = Size(d * 0.05f, d * 0.05f)
            for (i in SPACE_PREVIEW_STARS.indices step 2) {
                drawRect(
                    color = Color(c[(i / 2) % 3]),
                    topLeft = Offset(d * SPACE_PREVIEW_STARS[i], d * SPACE_PREVIEW_STARS[i + 1]),
                    size = starSize,
                    alpha = alpha
                )
            }
            drawPreviewBlock(d, c[4], 0.44f, 0.5f, 0.3f, 0.08f, alpha * 0.8f)
            drawPreviewBlock(d, c[5], 0.36f, 0.56f, 0.18f, 0.06f, alpha * 0.7f)
            drawPreviewBlock(d, c[3], 0.52f, 0.49f, 0.1f, 0.1f, alpha)
        }
        // BERG: ein verschneiter Gipfel hinter einer Tanne.
        backdrop?.kind == BackdropKind.GEBIRGE -> {
            val c = backdrop.colors
            drawPreviewBlock(d, c[0], 0.14f, horizon / d - 0.14f, 0.6f, 0.14f, alpha)
            drawPreviewBlock(d, c[0], 0.24f, horizon / d - 0.26f, 0.4f, 0.12f, alpha)
            drawPreviewBlock(d, c[4], 0.32f, horizon / d - 0.36f, 0.24f, 0.1f, alpha)
            val tanne = paint.props.first()
            drawPreviewBlock(d, tanne.dark, 0.6f, horizon / d - 0.18f, 0.22f, 0.18f, alpha)
            drawPreviewBlock(d, tanne.body, 0.64f, horizon / d - 0.3f, 0.14f, 0.12f, alpha)
            drawPreviewBlock(d, tanne.light, 0.67f, horizon / d - 0.36f, 0.08f, 0.06f, alpha)
        }
        // MEER: Insel mit Palme.
        paint.props.first().shape == PropShape.INSEL -> {
            val insel = paint.props.first()
            drawPreviewBlock(d, insel.light, 0.2f, horizon / d - 0.08f, 0.44f, 0.08f, alpha)
            drawPreviewBlock(d, insel.stem, 0.36f, horizon / d - 0.3f, 0.06f, 0.22f, alpha)
            drawPreviewBlock(d, insel.body, 0.24f, horizon / d - 0.36f, 0.3f, 0.07f, alpha)
            drawPreviewBlock(d, insel.dark, 0.2f, horizon / d - 0.3f, 0.08f, 0.06f, alpha)
            drawPreviewBlock(d, insel.dark, 0.48f, horizon / d - 0.3f, 0.08f, 0.06f, alpha)
        }
        // VULKAN: feuriger Zweiton-Himmel, dunkler Obsidian-Vulkan mit Caldera-Schultern, Lavaader & Rauchballen.
        backdrop?.kind == BackdropKind.VULKANKETTE -> {
            val c = backdrop.colors
            drawPreviewBlock(d, 0xFF3A1826L, border / d, border / d, (d - border * 2f) / d, (horizon - border) / d, alpha)
            drawPreviewBlock(d, 0xFF7E2424L, border / d, horizon / d - 0.28f, (d - border * 2f) / d, 0.28f, alpha)
            drawPreviewBlock(d, 0xFFFF5A1FL, border / d, horizon / d - 0.10f, (d - border * 2f) / d, 0.10f, alpha * 0.72f)
            // Klobige Rauchfahne aus dem Krater
            drawPreviewBlock(d, 0xFF2F1E28L, 0.44f, 0.14f, 0.18f, 0.08f, alpha * 0.92f)
            drawPreviewBlock(d, 0xFF4B323EL, 0.56f, 0.10f, 0.22f, 0.07f, alpha * 0.78f)
            // Dunkler Obsidian-Vulkankegel
            drawPreviewBlock(d, 0xFF1E121AL, 0.14f, horizon / d - 0.14f, 0.72f, 0.14f, alpha)
            drawPreviewBlock(d, 0xFF1E121AL, 0.24f, horizon / d - 0.27f, 0.52f, 0.13f, alpha)
            drawPreviewBlock(d, 0xFF34202CL, 0.24f, horizon / d - 0.27f, 0.26f, 0.13f, alpha)
            drawPreviewBlock(d, 0xFF1E121AL, 0.34f, horizon / d - 0.37f, 0.32f, 0.10f, alpha)
            drawPreviewBlock(d, 0xFF34202CL, 0.34f, horizon / d - 0.37f, 0.16f, 0.10f, alpha)
            // Erhöhte Caldera-Schultern links & rechts
            drawPreviewBlock(d, 0xFF34202CL, 0.34f, horizon / d - 0.42f, 0.07f, 0.05f, alpha)
            drawPreviewBlock(d, 0xFF1E121AL, 0.59f, horizon / d - 0.42f, 0.07f, 0.05f, alpha)
            // Glühender Kratersee + verzweigte Lavaader
            drawPreviewBlock(d, c[4], 0.40f, horizon / d - 0.41f, 0.20f, 0.06f, alpha)
            drawPreviewBlock(d, c[5], 0.44f, horizon / d - 0.41f, 0.12f, 0.04f, alpha)
            drawPreviewBlock(d, c[4], 0.49f, horizon / d - 0.35f, 0.06f, 0.13f, alpha)
            drawPreviewBlock(d, c[5], 0.50f, horizon / d - 0.35f, 0.03f, 0.09f, alpha)
            drawPreviewBlock(d, c[4], 0.54f, horizon / d - 0.23f, 0.06f, 0.12f, alpha)
            drawPreviewBlock(d, c[4], 0.58f, horizon / d - 0.12f, 0.06f, 0.12f, alpha)
            drawPreviewBlock(d, c[4], 0.37f, horizon / d - 0.26f, 0.05f, 0.12f, alpha)
            // Zwei Eruptionsfunken
            drawPreviewBlock(d, c[5], 0.32f, 0.17f, 0.045f, 0.045f, alpha)
            drawPreviewBlock(d, c[4], 0.68f, 0.22f, 0.04f, 0.04f, alpha)
        }
        // TIEFSEE: Lichtstrahl, verzweigte pinke Geweihkoralle (kein Dreizack!), Cyan-Seetang & Blasen.
        backdrop?.kind == BackdropKind.RIFF -> {
            val c = backdrop.colors
            drawPreviewBlock(d, 0xFF1A588CL, border / d, border / d, (d - border * 2f) / d, (horizon - border) * 0.45f / d, alpha)
            drawPreviewBlock(d, 0xFF163268L, border / d, (horizon - border) * 0.45f / d + border / d, (d - border * 2f) / d, (horizon - border) * 0.55f / d, alpha)
            drawPreviewBlock(d, 0xFF8CEEFFL, 0.22f, border / d, 0.16f, (horizon - border) / d, alpha * 0.16f)
            drawPreviewBlock(d, c[0], 0.10f, horizon / d - 0.14f, 0.34f, 0.14f, alpha)
            drawPreviewBlock(d, c[2], 0.54f, horizon / d - 0.18f, 0.36f, 0.18f, alpha)
            // Verzweigte pinke Geweihkoralle links-mittig
            val coral = paint.props.first()
            drawPreviewBlock(d, coral.dark, 0.36f, horizon / d - 0.14f, 0.08f, 0.14f, alpha)
            drawPreviewBlock(d, coral.body, 0.24f, horizon / d - 0.22f, 0.16f, 0.06f, alpha)
            drawPreviewBlock(d, coral.body, 0.22f, horizon / d - 0.32f, 0.07f, 0.12f, alpha)
            drawPreviewBlock(d, coral.light, 0.36f, horizon / d - 0.36f, 0.07f, 0.24f, alpha)
            drawPreviewBlock(d, coral.body, 0.42f, horizon / d - 0.24f, 0.14f, 0.06f, alpha)
            drawPreviewBlock(d, coral.light, 0.50f, horizon / d - 0.32f, 0.06f, 0.10f, alpha)
            // Cyan-Seetang rechts
            drawPreviewBlock(d, 0xFF2E9AB0L, 0.72f, horizon / d - 0.30f, 0.05f, 0.30f, alpha)
            drawPreviewBlock(d, 0xFF72F2FFL, 0.70f, horizon / d - 0.34f, 0.05f, 0.06f, alpha)
            drawPreviewBlock(d, 0xFFAEE8FFL, 0.64f, 0.20f, 0.06f, 0.06f, alpha)
            drawPreviewBlock(d, 0xFFAEE8FFL, 0.48f, 0.13f, 0.045f, 0.045f, alpha)
        }
        // KIRSCHBLUETE: kleiner Mount Fuji hinter zinnoberrotem Torii & rosa Blüten.
        backdrop?.kind == BackdropKind.PAGODE -> {
            drawPreviewBlock(d, 0xFFE8D0E4L, border / d, border / d, (d - border * 2f) / d, (horizon - border) / d, alpha)
            drawPreviewBlock(d, 0xFFD6B8DEL, border / d, border / d, (d - border * 2f) / d, (horizon - border) * 0.45f / d, alpha)
            drawPreviewBlock(d, 0xFF7E7CB4L, 0.14f, horizon / d - 0.18f, 0.56f, 0.18f, alpha)
            drawPreviewBlock(d, 0xFF7E7CB4L, 0.24f, horizon / d - 0.30f, 0.36f, 0.12f, alpha)
            drawPreviewBlock(d, 0xFFFFF6FAL, 0.31f, horizon / d - 0.38f, 0.22f, 0.09f, alpha)
            val torii = paint.props[1]
            drawPreviewBlock(d, torii.dark, 0.42f, horizon / d - 0.26f, 0.06f, 0.26f, alpha)
            drawPreviewBlock(d, torii.dark, 0.68f, horizon / d - 0.26f, 0.06f, 0.26f, alpha)
            drawPreviewBlock(d, torii.body, 0.34f, horizon / d - 0.31f, 0.48f, 0.06f, alpha)
            drawPreviewBlock(d, torii.body, 0.38f, horizon / d - 0.20f, 0.40f, 0.05f, alpha)
            drawPreviewBlock(d, 0xFFFF6FA2L, 0.18f, 0.18f, 0.07f, 0.06f, alpha)
            drawPreviewBlock(d, 0xFFFFB2CEL, 0.74f, 0.16f, 0.07f, 0.05f, alpha)
            drawPreviewBlock(d, 0xFFFF6FA2L, 0.62f, 0.26f, 0.06f, 0.05f, alpha)
        }
        // POLARLICHT: geschwungene Polarlicht-Vorhänge, Sterne, Mond, Fjordberge & rundes warmes Iglu.
        backdrop?.kind == BackdropKind.AURORA -> {
            val c = backdrop.colors
            drawPreviewBlock(d, 0xFF101A3CL, border / d, border / d, (d - border * 2f) / d, (horizon - border) / d, alpha)
            drawPreviewBlock(d, 0xFFFFFFFFL, 0.18f, 0.14f, 0.045f, 0.045f, alpha)
            drawPreviewBlock(d, 0xFFF0F8FFL, 0.72f, 0.13f, 0.06f, 0.07f, alpha)
            drawPreviewBlock(d, 0xFF101A3CL, 0.75f, 0.14f, 0.04f, 0.05f, alpha)
            // Geschwungener mehrschichtiger Polarlicht-Bogen
            drawPreviewBlock(d, 0xFF9B7BFFL, 0.10f, 0.24f, 0.36f, 0.06f, alpha * 0.75f)
            drawPreviewBlock(d, 0xFF64DCFFL, 0.42f, 0.21f, 0.44f, 0.06f, alpha * 0.78f)
            drawPreviewBlock(d, 0xFF4FF5D0L, 0.12f, 0.29f, 0.74f, 0.07f, alpha * 0.92f)
            // Weite Gletscherberge über dunklem Fjord
            drawPreviewBlock(d, c[0], 0.10f, horizon / d - 0.16f, 0.46f, 0.16f, alpha)
            drawPreviewBlock(d, c[2], 0.46f, horizon / d - 0.18f, 0.44f, 0.18f, alpha)
            drawPreviewBlock(d, 0xFF0A1934L, border / d, horizon / d - 0.07f, (d - border * 2f) / d, 0.07f, alpha)
            // Rundes Arktis-Iglu mit warmem Eingang
            val dome = paint.props.first()
            drawPreviewBlock(d, dome.body, 0.24f, horizon / d - 0.12f, 0.44f, 0.12f, alpha)
            drawPreviewBlock(d, dome.light, 0.30f, horizon / d - 0.20f, 0.32f, 0.08f, alpha)
            drawPreviewBlock(d, dome.light, 0.38f, horizon / d - 0.25f, 0.16f, 0.05f, alpha)
            drawPreviewBlock(d, 0xFFFFD847L, 0.56f, horizon / d - 0.09f, 0.10f, 0.09f, alpha)
        }
        // FABRIK: Indigo→Pflaume→Altrosa→Koralle→Pfirsich Abendhimmel mit Dithering, Sägezahn-Fabrik & gebogener Stahlröhre.
        backdrop?.kind == BackdropKind.FABRIK -> {
            val c = backdrop.colors
            val hFrac = horizon / d
            val innerLeft = border / d
            val innerW = (d - border * 2f) / d
            // Lebendige 5-Band-Abenddämmerung mit feiner Pixel-Dithering-Kante.
            drawPreviewBlock(d, 0xFF282D54L, innerLeft, border / d, innerW, (horizon - border) / d, alpha)
            drawPreviewBlock(d, 0xFF5C3468L, innerLeft, hFrac - 0.36f, innerW, 0.10f, alpha)
            drawPreviewBlock(d, 0xFF984B78L, innerLeft, hFrac - 0.26f, innerW, 0.09f, alpha)
            drawPreviewBlock(d, 0xFFE88264L, innerLeft, hFrac - 0.17f, innerW, 0.09f, alpha)
            drawPreviewBlock(d, 0xFFF6A472L, innerLeft, hFrac - 0.08f, innerW, 0.08f, alpha)
            // Schachbrett-Pixeldithering am Horizontsaum.
            for (di in 0 until 6) {
                val dx = innerLeft + (di * 2) * (innerW / 12f)
                val dw = innerW / 12f
                drawPreviewBlock(d, 0xFF984B78L, dx, hFrac - 0.29f, dw, 0.03f, alpha)
                drawPreviewBlock(d, 0xFFE88264L, dx + dw * 0.8f, hFrac - 0.20f, dw, 0.03f, alpha)
            }
            // Goldene Mini-Kreuzsterne oben.
            drawPreviewBlock(d, 0xFFFFE8A8L, 0.18f, 0.14f, 0.045f, 0.045f, alpha)
            drawPreviewBlock(d, 0xFFFFE8A8L, 0.72f, 0.17f, 0.055f, 0.055f, alpha)
            drawPreviewBlock(d, 0xFFFFFFFFL, 0.74f, 0.19f, 0.02f, 0.02f, alpha)
            // Fabrik-Silhouette mit Sägezahn-Dach, Schornstein & 3 warmen Bernstein-Fenstern.
            drawPreviewBlock(d, c[2], 0.12f, hFrac - 0.20f, 0.44f, 0.20f, alpha)
            drawPreviewBlock(d, c[2], 0.16f, hFrac - 0.25f, 0.12f, 0.05f, alpha)
            drawPreviewBlock(d, c[2], 0.30f, hFrac - 0.25f, 0.12f, 0.05f, alpha)
            drawPreviewBlock(d, c[2], 0.44f, hFrac - 0.25f, 0.10f, 0.05f, alpha)
            drawPreviewBlock(d, c[2], 0.18f, hFrac - 0.38f, 0.09f, 0.14f, alpha)
            drawPreviewBlock(d, 0xFFF6A472L, 0.13f, hFrac - 0.44f, 0.10f, 0.045f, alpha * 0.75f)
            drawPreviewBlock(d, c[3], 0.18f, hFrac - 0.12f, 0.07f, 0.06f, alpha)
            drawPreviewBlock(d, c[3], 0.31f, hFrac - 0.12f, 0.07f, 0.06f, alpha)
            drawPreviewBlock(d, c[3], 0.44f, hFrac - 0.12f, 0.07f, 0.06f, alpha)
            // Vertikales genietetes Stahlrohr rechts mit eiszyanfarbenem Schauglas.
            val pipe = paint.props.first()
            drawPreviewBlock(d, 0xFF543847L, 0.63f, hFrac - 0.35f, 0.19f, 0.35f, alpha)
            drawPreviewBlock(d, pipe.dark, 0.65f, hFrac - 0.33f, 0.15f, 0.33f, alpha)
            drawPreviewBlock(d, pipe.body, 0.65f, hFrac - 0.33f, 0.10f, 0.33f, alpha)
            drawPreviewBlock(d, pipe.light, 0.67f, hFrac - 0.33f, 0.04f, 0.33f, alpha)
            drawPreviewBlock(d, 0xFF68E8D8L, 0.69f, hFrac - 0.22f, 0.07f, 0.08f, alpha)
            drawPreviewBlock(d, 0xFFFFFFFFL, 0.70f, hFrac - 0.21f, 0.025f, 0.025f, alpha)
            // Markanter gebogener Stahlrohr-Bogen mit leuchtend smaragdgrünem Glasrohr-Zielsegment.
            drawPreviewBlock(d, 0xFF543847L, 0.21f, 0.29f, 0.14f, 0.10f, alpha)
            drawPreviewBlock(d, 0xFF543847L, 0.29f, 0.23f, 0.42f, 0.12f, alpha)
            drawPreviewBlock(d, 0xFF543847L, 0.65f, 0.29f, 0.14f, 0.10f, alpha)
            drawPreviewBlock(d, pipe.body, 0.23f, 0.31f, 0.12f, 0.06f, alpha)
            drawPreviewBlock(d, pipe.body, 0.31f, 0.25f, 0.38f, 0.08f, alpha)
            drawPreviewBlock(d, pipe.body, 0.65f, 0.31f, 0.12f, 0.06f, alpha)
            drawPreviewBlock(d, pipe.light, 0.31f, 0.25f, 0.38f, 0.028f, alpha)
            // Leuchtendes smaragdgrünes Glasrohr-Segment
            drawPreviewBlock(d, 0xFF74BF2EL, 0.42f, 0.24f, 0.18f, 0.10f, alpha)
            drawPreviewBlock(d, 0xFF9DE85AL, 0.44f, 0.25f, 0.12f, 0.045f, alpha)
            drawPreviewBlock(d, 0xFFFFFFFFL, 0.46f, 0.255f, 0.035f, 0.025f, alpha)
        }
        // WIESE: gestufte Hügel, klassischer Pixel-Baum links & rot-goldene Blume rechts.
        backdrop?.kind == BackdropKind.HUEGEL -> {
            val c = backdrop.colors
            val hFrac = horizon / d
            val innerLeft = border / d
            val innerRight = (d - border) / d
            val innerWidth = innerRight - innerLeft
            // Kleiner Wolken-Tupfer im klaren Himmel
            val cloud = paint.cloud ?: 0xFFE9FCFDL
            drawPreviewBlock(d, cloud, 0.58f, 0.18f, 0.21f, 0.055f, alpha)
            drawPreviewBlock(d, cloud, 0.63f, 0.135f, 0.11f, 0.05f, alpha)
            // Ferne & nahe Hügelkette mit heller Kante
            drawPreviewBlock(d, c[0], innerLeft, hFrac - 0.14f, innerWidth, 0.14f, alpha)
            drawPreviewBlock(d, c[0], innerLeft, hFrac - 0.22f, 0.34f, 0.08f, alpha)
            drawPreviewBlock(d, c[1], innerLeft, hFrac - 0.24f, 0.34f, 0.025f, alpha)
            drawPreviewBlock(d, c[1], innerLeft + 0.34f, hFrac - 0.16f, 0.14f, 0.025f, alpha)
            drawPreviewBlock(d, c[0], 0.56f, hFrac - 0.20f, innerRight - 0.56f, 0.06f, alpha)
            drawPreviewBlock(d, c[1], 0.56f, hFrac - 0.22f, innerRight - 0.56f, 0.025f, alpha)
            drawPreviewBlock(d, c[2], innerLeft, hFrac - 0.08f, 0.28f, 0.08f, alpha)
            drawPreviewBlock(d, c[3], innerLeft, hFrac - 0.10f, 0.28f, 0.025f, alpha)
            drawPreviewBlock(d, c[2], 0.36f, hFrac - 0.10f, innerRight - 0.36f, 0.10f, alpha)
            drawPreviewBlock(d, c[3], 0.36f, hFrac - 0.12f, innerRight - 0.36f, 0.025f, alpha)
            drawPreviewBlock(d, c[4], 0.50f, hFrac - 0.16f, 0.09f, 0.045f, alpha)
            // Klassischer Pixel-Baum links (Stamm + dreistufige Krone)
            val tree = paint.props.first()
            drawPreviewBlock(d, tree.stem, 0.275f, hFrac - 0.15f, 0.07f, 0.15f, alpha)
            drawPreviewBlock(d, tree.stemShade, 0.315f, hFrac - 0.15f, 0.03f, 0.15f, alpha)
            drawPreviewBlock(d, tree.dark, 0.16f, hFrac - 0.24f, 0.30f, 0.09f, alpha)
            drawPreviewBlock(d, tree.body, 0.19f, hFrac - 0.33f, 0.24f, 0.10f, alpha)
            drawPreviewBlock(d, tree.light, 0.23f, hFrac - 0.40f, 0.16f, 0.08f, alpha)
            drawPreviewBlock(d, tree.light, 0.19f, hFrac - 0.33f, 0.06f, 0.04f, alpha)
            // Rot-goldene Blume rechts
            val flower = paint.props[1]
            val petal = flower.accents.first()
            drawPreviewBlock(d, flower.dark, 0.715f, hFrac - 0.14f, 0.035f, 0.14f, alpha)
            drawPreviewBlock(d, flower.body, 0.665f, hFrac - 0.08f, 0.05f, 0.03f, alpha)
            drawPreviewBlock(d, flower.body, 0.75f, hFrac - 0.06f, 0.05f, 0.03f, alpha)
            drawPreviewBlock(d, petal, 0.705f, hFrac - 0.255f, 0.055f, 0.055f, alpha)
            drawPreviewBlock(d, petal, 0.705f, hFrac - 0.165f, 0.055f, 0.055f, alpha)
            drawPreviewBlock(d, petal, 0.66f, hFrac - 0.21f, 0.055f, 0.055f, alpha)
            drawPreviewBlock(d, petal, 0.75f, hFrac - 0.21f, 0.055f, 0.055f, alpha)
            drawPreviewBlock(d, flower.light, 0.705f, hFrac - 0.21f, 0.055f, 0.055f, alpha)
            // Knackige Rasenkante unter dem hellen Streifen
            ground?.let { drawPreviewBlock(d, it.turfDark, innerLeft, hFrac + 0.07f, innerWidth, 0.03f, alpha) }
        }
        // WÜSTE: warmer Dunst, geschichtete Tafelberge, Düne & asymmetrischer Saguaro mit rosa Blüte.
        backdrop?.kind == BackdropKind.TAFELBERGE -> {
            val c = backdrop.colors
            val hFrac = horizon / d
            val innerLeft = border / d
            val innerRight = (d - border) / d
            val innerWidth = innerRight - innerLeft
            // Subtiler warmer Horizontdunst hinter den Tafelbergen
            drawPreviewBlock(d, 0xFFE8A26AL, innerLeft, hFrac - 0.24f, innerWidth, 0.24f, alpha * 0.18f)
            drawPreviewBlock(d, 0xFFF2BE7EL, innerLeft, hFrac - 0.11f, innerWidth, 0.11f, alpha * 0.16f)
            // Ferner Tafelberg links
            drawPreviewBlock(d, c[0], innerLeft, hFrac - 0.16f, 0.18f, 0.16f, alpha)
            drawPreviewBlock(d, c[1], innerLeft + 0.18f, hFrac - 0.16f, 0.08f, 0.16f, alpha)
            drawPreviewBlock(d, c[2], innerLeft, hFrac - 0.16f, 0.18f, 0.022f, alpha)
            drawPreviewBlock(d, c[0], innerLeft, hFrac - 0.22f, 0.11f, 0.06f, alpha)
            drawPreviewBlock(d, c[1], innerLeft + 0.11f, hFrac - 0.22f, 0.05f, 0.06f, alpha)
            drawPreviewBlock(d, c[2], innerLeft, hFrac - 0.22f, 0.11f, 0.022f, alpha)
            // Gestufter Haupt-Tafelberg rechts
            drawPreviewBlock(d, c[0], 0.44f, hFrac - 0.14f, 0.30f, 0.14f, alpha)
            drawPreviewBlock(d, c[1], 0.74f, hFrac - 0.14f, 0.13f, 0.14f, alpha)
            drawPreviewBlock(d, c[2], 0.44f, hFrac - 0.14f, 0.30f, 0.025f, alpha)
            drawPreviewBlock(d, c[0], 0.49f, hFrac - 0.23f, 0.23f, 0.09f, alpha)
            drawPreviewBlock(d, c[1], 0.72f, hFrac - 0.23f, 0.10f, 0.09f, alpha)
            drawPreviewBlock(d, c[2], 0.49f, hFrac - 0.23f, 0.23f, 0.025f, alpha)
            drawPreviewBlock(d, c[0], 0.54f, hFrac - 0.31f, 0.16f, 0.08f, alpha)
            drawPreviewBlock(d, c[1], 0.70f, hFrac - 0.31f, 0.07f, 0.08f, alpha)
            drawPreviewBlock(d, c[2], 0.54f, hFrac - 0.31f, 0.16f, 0.025f, alpha)
            // Vordergrund-Düne mit hellem Kamm
            drawPreviewBlock(d, c[3], innerLeft, hFrac - 0.065f, innerWidth, 0.065f, alpha)
            drawPreviewBlock(d, c[4], innerLeft, hFrac - 0.08f, 0.52f, 0.022f, alpha)
            drawPreviewBlock(d, c[3], 0.58f, hFrac - 0.085f, innerRight - 0.58f, 0.02f, alpha)
            drawPreviewBlock(d, c[4], 0.58f, hFrac - 0.095f, innerRight - 0.58f, 0.022f, alpha)
            // Asymmetrischer Saguaro-Kaktus mit rosa Blüte
            val cactus = paint.props.first()
            drawPreviewBlock(d, cactus.body, 0.31f, hFrac - 0.36f, 0.10f, 0.36f, alpha)
            drawPreviewBlock(d, cactus.light, 0.325f, hFrac - 0.385f, 0.07f, 0.03f, alpha)
            drawPreviewBlock(d, cactus.light, 0.31f, hFrac - 0.355f, 0.03f, 0.355f, alpha)
            drawPreviewBlock(d, cactus.dark, 0.385f, hFrac - 0.355f, 0.025f, 0.355f, alpha)
            // Linker Arm (tiefer)
            drawPreviewBlock(d, cactus.body, 0.19f, hFrac - 0.21f, 0.13f, 0.06f, alpha)
            drawPreviewBlock(d, cactus.dark, 0.19f, hFrac - 0.17f, 0.13f, 0.02f, alpha)
            drawPreviewBlock(d, cactus.body, 0.19f, hFrac - 0.31f, 0.06f, 0.12f, alpha)
            drawPreviewBlock(d, cactus.light, 0.19f, hFrac - 0.31f, 0.022f, 0.11f, alpha)
            // Rechter Arm (höher & kürzer)
            drawPreviewBlock(d, cactus.body, 0.40f, hFrac - 0.26f, 0.12f, 0.055f, alpha)
            drawPreviewBlock(d, cactus.dark, 0.40f, hFrac - 0.225f, 0.12f, 0.02f, alpha)
            drawPreviewBlock(d, cactus.body, 0.46f, hFrac - 0.34f, 0.06f, 0.10f, alpha)
            drawPreviewBlock(d, cactus.dark, 0.495f, hFrac - 0.34f, 0.025f, 0.10f, alpha)
            // Rosa Blüte obenauf
            drawPreviewBlock(d, cactus.accents.first(), 0.333f, hFrac - 0.43f, 0.056f, 0.05f, alpha)
            drawPreviewBlock(d, cactus.accents[1], 0.348f, hFrac - 0.43f, 0.026f, 0.025f, alpha)
            // Kleiner Wüstenstein rechts
            val rock = paint.props[1]
            drawPreviewBlock(d, rock.dark, 0.68f, hFrac - 0.05f, 0.14f, 0.05f, alpha)
            drawPreviewBlock(d, rock.body, 0.70f, hFrac - 0.088f, 0.09f, 0.042f, alpha)
            drawPreviewBlock(d, rock.light, 0.70f, hFrac - 0.088f, 0.048f, 0.024f, alpha)
            // Sandsteinkante unter der Dünenoberkante
            ground?.let { drawPreviewBlock(d, it.turfDark, innerLeft, hFrac + 0.07f, innerWidth, 0.03f, alpha) }
        }
        // STADT: Dämmerungshimmel, gestufte Skyline mit warmen Fenstern, Dachantenne, Bordstein & Asphalt.
        backdrop?.kind == BackdropKind.SKYLINE -> {
            val c = backdrop.colors
            val hFrac = horizon / d
            val innerLeft = border / d
            val innerWidth = (d - border * 2f) / d
            val skyH = (horizon - border) / d
            // Dämmerungs-Schieferhimmel
            drawPreviewBlock(d, 0xFF283558L, innerLeft, border / d, innerWidth, skyH, alpha)
            drawPreviewBlock(d, 0xFF425278L, innerLeft, border / d + skyH * 0.48f, innerWidth, skyH * 0.52f, alpha)
            drawPreviewBlock(d, 0xFF6E6284L, innerLeft, hFrac - 0.09f, innerWidth, 0.09f, alpha * 0.75f)
            // Ferne Skyline-Türme
            drawPreviewBlock(d, c[0], 0.11f, hFrac - 0.30f, 0.18f, 0.30f, alpha)
            drawPreviewBlock(d, c[0], 0.68f, hFrac - 0.27f, 0.20f, 0.27f, alpha)
            // Nahe Skyline-Türme mit Schattenseite
            drawPreviewBlock(d, c[2], 0.15f, hFrac - 0.24f, 0.15f, 0.24f, alpha)
            drawPreviewBlock(d, c[3], 0.30f, hFrac - 0.24f, 0.06f, 0.24f, alpha)
            drawPreviewBlock(d, c[2], 0.38f, hFrac - 0.40f, 0.17f, 0.40f, alpha)
            drawPreviewBlock(d, c[3], 0.55f, hFrac - 0.40f, 0.07f, 0.40f, alpha)
            drawPreviewBlock(d, c[2], 0.41f, hFrac - 0.43f, 0.18f, 0.03f, alpha)
            // Dachantenne mit rotem Blinklicht
            drawPreviewBlock(d, c[3], 0.49f, hFrac - 0.485f, 0.025f, 0.06f, alpha)
            drawPreviewBlock(d, c[5], 0.486f, hFrac - 0.508f, 0.034f, 0.030f, alpha)
            drawPreviewBlock(d, c[2], 0.64f, hFrac - 0.32f, 0.15f, 0.32f, alpha)
            drawPreviewBlock(d, c[3], 0.79f, hFrac - 0.32f, 0.06f, 0.32f, alpha)
            // Warme gelbe Fenster
            val winWarm = 0xFFFFD847L
            val winSoft = c[4]
            drawPreviewBlock(d, winWarm, 0.415f, hFrac - 0.355f, 0.042f, 0.048f, alpha)
            drawPreviewBlock(d, winSoft, 0.48f, hFrac - 0.355f, 0.042f, 0.048f, alpha)
            drawPreviewBlock(d, winSoft, 0.415f, hFrac - 0.28f, 0.042f, 0.048f, alpha)
            drawPreviewBlock(d, winWarm, 0.48f, hFrac - 0.205f, 0.042f, 0.048f, alpha)
            drawPreviewBlock(d, winWarm, 0.415f, hFrac - 0.13f, 0.042f, 0.048f, alpha)
            drawPreviewBlock(d, winSoft, 0.185f, hFrac - 0.19f, 0.04f, 0.046f, alpha)
            drawPreviewBlock(d, winWarm, 0.245f, hFrac - 0.115f, 0.04f, 0.046f, alpha)
            drawPreviewBlock(d, winWarm, 0.675f, hFrac - 0.27f, 0.04f, 0.046f, alpha)
            drawPreviewBlock(d, winSoft, 0.735f, hFrac - 0.195f, 0.04f, 0.046f, alpha)
            drawPreviewBlock(d, winWarm, 0.675f, hFrac - 0.12f, 0.04f, 0.046f, alpha)
            // Grauer Bordstein & gelbe Mittellinie auf dem Asphalt
            ground?.let { drawPreviewBlock(d, it.turfDark, innerLeft, hFrac + 0.07f, innerWidth, 0.035f, alpha) }
            drawPreviewBlock(d, 0xFFF2C94CL, 0.18f, hFrac + 0.18f, 0.18f, 0.035f, alpha)
            drawPreviewBlock(d, 0xFFF2C94CL, 0.56f, hFrac + 0.18f, 0.18f, 0.035f, alpha)
        }
        // Sonst: die größte Form der Welt als drei Blöcke.
        else -> {
            val prop = paint.props.first()
            drawPreviewBlock(d, prop.dark, 0.22f, horizon / d - 0.22f, 0.26f, 0.22f, alpha)
            drawPreviewBlock(d, prop.body, 0.28f, horizon / d - 0.34f, 0.16f, 0.14f, alpha)
            drawPreviewBlock(d, prop.light, 0.58f, horizon / d - 0.16f, 0.18f, 0.16f, alpha)
        }
    }
}

private fun DrawScope.drawPreviewBlock(
    d: Float,
    color: Long,
    x: Float,
    y: Float,
    bw: Float,
    bh: Float,
    alpha: Float
) {
    drawRect(color = Color(color), topLeft = Offset(d * x, d * y), size = Size(d * bw, d * bh), alpha = alpha)
}

/**
 * Vorschau eines Ton-Sets in einer Kachel: drei Balken für Treffer, Perfekt
 * und Rekord, deren Höhe aus [SoundBank.chips] kommt. Ein Ton-Set hat
 * kein Bild — die Kachel zeigt deshalb die Lage des Sets: Die Glocke
 * steht hoch, der Amboss bleibt am Boden. Die Zahlen stammen aus :core,
 * damit die PWA dieselbe Kachel zeichnet.
 */
private fun DrawScope.drawSoundPreview(sound: SoundSetId, alpha: Float) {
    val d = size.minDimension
    val border = d / 12f
    val innen = d - border * 2f

    drawRect(color = OutlineColor, size = Size(d, d), alpha = alpha)
    drawRect(
        color = PanelSand,
        topLeft = Offset(border, border),
        size = Size(innen, innen),
        alpha = alpha
    )
    // Dieselbe Sprache wie der Fortschrittsbalken: Sandbett, goldene
    // Blöcke — nur senkrecht, weil hier keine Strecke gemeint ist.
    val chips = SoundBank.chips(sound)
    val breite = innen / (chips.size * 2f - 1f)
    for (index in chips.indices) {
        val anteil = chips[index]
        // Auch das tiefste Set bleibt sichtbar: ein Fünftel Mindesthöhe.
        val hoehe = innen * (0.2f + 0.75f * anteil)
        drawRect(
            color = DotBody,
            topLeft = Offset(border + index * breite * 2f, border + innen - hoehe),
            size = Size(breite, hoehe),
            alpha = alpha
        )
    }
}

/**
 * Vorschau einer Rahmenstufe: eine leere Karte im Seitenverhältnis der
 * echten, mit genau dem Rahmen, den sie bekäme.
 *
 * Bewusst ohne Inhalt — kein Punkt, kein Titel, keine Zahl. Die Kachel
 * beantwortet eine einzige Frage („wie dick und wie verziert ist der
 * Rand"), und alles andere darin wäre bei 36 dp ohnehin nur Grieß.
 */
private fun DrawScope.drawCardFramePreview(frame: CardFrame, alpha: Float) {
    val d = size.minDimension
    // Die Karte ist breiter als hoch; die Kachel ist quadratisch. Also
    // ein liegendes Rechteck mittig einsetzen, statt zu verzerren.
    val h = d * 0.72f
    val top = (d - h) / 2f
    // Bewusst kräftiger als auf der echten Karte: Auf 36 dp wäre der
    // wahre Anteil (15 von 180 Feldern) ein Haar. Die Reihenfolge
    // stimmt trotzdem — jede Stufe ist breiter als die darunter.
    val staerke = when (frame) {
        CardFrame.SCHLICHT -> d / 18f
        CardFrame.DOPPELLINIE -> d / 12f
        CardFrame.ZINNEN -> d / 8f
        CardFrame.PRACHT -> d / 6f
        CardFrame.KASKADE -> d / 5.5f
        CardFrame.PERLENKRANZ -> d / 5f
        CardFrame.KRONE -> d / 4.5f
        CardFrame.STERNENBAND -> d / 4.2f
        CardFrame.KLANGKRONE -> d / 3.9f
        CardFrame.OLYMP -> d / 3.6f
    }

    drawRect(color = OutlineColor, topLeft = Offset(0f, top), size = Size(d, h), alpha = alpha)
    drawRect(
        color = PanelSand,
        topLeft = Offset(staerke, top + staerke),
        size = Size(d - staerke * 2f, h - staerke * 2f),
        alpha = alpha
    )
    // Ab der zweiten Stufe liegt ein farbiges Band im Rahmen — dasselbe
    // Erkennungszeichen wie auf der Karte selbst.
    if (frame != CardFrame.SCHLICHT) {
        val band = staerke / 3f
        drawRect(
            color = DotBody,
            topLeft = Offset(band, top + band),
            size = Size(d - band * 2f, h - band * 2f),
            alpha = alpha,
            style = Stroke(width = band)
        )
    }
    // Ab der Prachtstufe kommen Eckornamente dazu, sonst sähen die
    // oberen vier Stufen alle aus wie eine bloß dickere Zinnenstufe.
    // Die Farbe unterscheidet sie: Gold für die Pracht, danach das
    // Kennzeichen der jeweiligen Sammlung.
    val eckFarbe = when (frame) {
        CardFrame.PRACHT -> DotBody
        CardFrame.KASKADE -> Color(FrameTone.INLAY.argb)
        CardFrame.PERLENKRANZ -> Color(FrameTone.PEARL.argb)
        CardFrame.KRONE -> Color(FrameTone.GOLD.argb)
        CardFrame.STERNENBAND -> Color(FrameTone.INLAY.argb)
        CardFrame.KLANGKRONE -> Color(FrameTone.ACCENT.argb)
        CardFrame.OLYMP -> Color(FrameTone.GOLD.argb)
        else -> null
    }
    if (eckFarbe != null) {
        val eck = staerke * 0.8f
        val cornerSize = Size(eck, eck)
        drawRect(color = eckFarbe, topLeft = Offset(0f, top), size = cornerSize, alpha = alpha)
        drawRect(color = eckFarbe, topLeft = Offset(d - eck, top), size = cornerSize, alpha = alpha)
        drawRect(color = eckFarbe, topLeft = Offset(0f, top + h - eck), size = cornerSize, alpha = alpha)
        drawRect(color = eckFarbe, topLeft = Offset(d - eck, top + h - eck), size = cornerSize, alpha = alpha)
    }
}

private fun DrawScope.drawTrailPreview(trail: TrailId, alpha: Float) {
    val d = size.minDimension
    val border = d / 12f
    val innen = d - border * 2f
    drawRect(color = OutlineColor, size = Size(d, d), alpha = alpha)
    drawRect(
        color = Color(0xFF2A2640),
        topLeft = Offset(border, border),
        size = Size(innen, innen),
        alpha = alpha
    )
    val style = TrailPaint.of(trail)
    if (style.steps == 0) {
        drawRect(
            color = Color(style.primary),
            topLeft = Offset(d * 0.42f, d * 0.42f),
            size = Size(d * 0.16f, d * 0.16f),
            alpha = alpha * 0.7f
        )
        return
    }
    val pts = arrayOf(
        Offset(d * 0.26f, d * 0.70f),
        Offset(d * 0.48f, d * 0.50f),
        Offset(d * 0.70f, d * 0.30f)
    )
    for (i in pts.indices) {
        val frac = (i + 1).toFloat() / pts.size
        val sz = d * (0.14f + 0.11f * frac)
        val col = Color(TrailPaint.stepColor(trail, pts.size - 1 - i, elapsed = 0.4f))
        drawTrailMark(
            shape = style.shape,
            cx = pts[i].x,
            cy = pts[i].y,
            sz = sz,
            cell = (d / 28f).coerceAtLeast(1.5f),
            color = col,
            alpha = alpha * (0.55f + 0.45f * frac),
            accent = Color(style.accent)
        )
    }
}

@Composable
private fun TitleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val bg = if (selected) PanelSand else TileBackground
    val fg = if (selected) TextDark else PanelSand
    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .background(if (selected) DotBody else TileEdge)
            .padding(2.dp)
            .background(bg)
            .drawBehind {
                if (selected) {
                    drawSandBevel(Offset.Zero, size, edge = 1.5.dp.toPx(), pressed = pressed)
                } else if (pressed) {
                    drawRect(color = OutlineColor.copy(alpha = 0.2f))
                }
            }
            .pixelPressable(role = Role.Button, interactionSource = interactionSource, onClick = onClick)
            .padding(horizontal = 6.dp)
    ) {
        val sizeSp = singleLineFitSize(
            availableWidth = maxWidth,
            text = label,
            fontScale = LocalDensity.current.fontScale,
            baseSp = 12f,
            minSp = 8f,
            maxFontScale = 1.15f
        )
        Text(
            text = label,
            fontFamily = Bytesized,
            fontSize = sizeSp,
            lineHeight = proportionalLineHeight(sizeSp, factor = 1.08f),
            color = fg,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
