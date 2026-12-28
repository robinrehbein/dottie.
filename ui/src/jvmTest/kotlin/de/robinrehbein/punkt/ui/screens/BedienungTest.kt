package de.robinrehbein.punkt.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.PlatformContext
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.scene.ComposeSceneContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import de.robinrehbein.punkt.ui.platform.AnalyticsEvent
import de.robinrehbein.punkt.ui.platform.PlatformHooks
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import de.robinrehbein.punkt.game.CardFrame
import de.robinrehbein.punkt.game.DailyMissions
import de.robinrehbein.punkt.game.DeathCause
import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.Goal
import de.robinrehbein.punkt.game.GoalAxis
import de.robinrehbein.punkt.game.Mission
import de.robinrehbein.punkt.game.MissionDay
import de.robinrehbein.punkt.game.MissionType
import de.robinrehbein.punkt.game.Progress
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SkinStats
import de.robinrehbein.punkt.game.SoundSetId
import de.robinrehbein.punkt.game.SyncState
import de.robinrehbein.punkt.game.TimingGame
import de.robinrehbein.punkt.game.Twist
import de.robinrehbein.punkt.ui.resources.Res
import de.robinrehbein.punkt.ui.resources.analytics_ask_fine
import de.robinrehbein.punkt.ui.resources.analytics_ask_no
import de.robinrehbein.punkt.ui.resources.analytics_ask_text
import de.robinrehbein.punkt.ui.resources.analytics_ask_title
import de.robinrehbein.punkt.ui.resources.analytics_ask_yes
import de.robinrehbein.punkt.ui.resources.ready_hint
import de.robinrehbein.punkt.ui.resources.reminder_ask_no
import de.robinrehbein.punkt.ui.resources.reminder_ask_text
import de.robinrehbein.punkt.ui.resources.reminder_ask_title
import de.robinrehbein.punkt.ui.resources.reminder_ask_yes
import de.robinrehbein.punkt.ui.resources.start_not_yet
import de.robinrehbein.punkt.ui.world.FxState
import de.robinrehbein.punkt.ui.world.drawTimingWorld
import de.robinrehbein.punkt.ui.world.notYetChordWidth
import de.robinrehbein.punkt.ui.world.ringGeometry
import de.robinrehbein.punkt.ui.data.FakeKeyValueStore
import de.robinrehbein.punkt.ui.data.GameStore
import de.robinrehbein.punkt.ui.data.deviceCalendar
import de.robinrehbein.punkt.ui.platform.GameFeedback
import de.robinrehbein.punkt.ui.platform.GameSounds
import org.jetbrains.compose.resources.stringResource
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Surface

/**
 * Bedienung nach Plan 7.1/7.2 (AP-14), headless wie im ScreenshotRenderer:
 * die gesperrte Game-Over-Leiste, MENÜ danach, der Haptik-Tick über
 * GameScreen und die Rollen aller Knöpfe für Vorleser.
 */
class BedienungTest {

    private val width = 720
    private val height = 1280
    private val density = 2f

    private class NoSounds : GameSounds {
        override var muted = false
        override var soundSet = SoundSetId.KLASSIK
        override fun start() {}
        override fun hit(score: Int) {}
        override fun perfect(streak: Int) {}
        override fun chain() {}
        override fun unlock() {}
        override fun death() {}
        override fun thud() {}
        override fun newRecord() {}
        override fun preview(set: SoundSetId) {}
        override fun release() {}
    }

    private class CountingFeedback : GameFeedback {
        var ticks = 0
        override fun score() {}
        override fun perfect() {}
        override fun unlock() {}
        override fun death() {}
        override fun thud() {}
        override fun newRecord() {}
        override fun tap() {
            ticks++
        }
    }

    private var now = 0L

    private fun ImageComposeScene.step(seconds: Double) {
        val until = now + (seconds * 1_000_000_000L).toLong()
        while (now < until) {
            now += 16_000_000L
            render(now)
        }
    }

    private fun ImageComposeScene.tap(x: Float, y: Float) {
        sendPointerEvent(PointerEventType.Press, Offset(x, y))
        render(now)
        sendPointerEvent(PointerEventType.Release, Offset(x, y))
        render(now)
    }

    /** Mitte der Leiste unten, linkes Feld (MENÜ). */
    private val barX get() = width / 4f
    private val barY get() = height - 32 * density

    /**
     * GameScreen mit geseedetem Spiel bis ins Game-Over bringen: starten,
     * die Zone überfahren lassen, Freeze und Sturz abwarten. Danach steht
     * `game.elapsed` bei 0 (plus höchstens ein Frame).
     */
    private fun gameOverScene(
        game: TimingGame,
        feedback: GameFeedback = CountingFeedback()
    ): ImageComposeScene {
        now = 0L
        val scene = ImageComposeScene(width, height, Density(density)) {
            GameScreen(
                store = GameStore(FakeKeyValueStore()),
                sounds = NoSounds(),
                feedback = feedback,
                game = game,
                runSeed = SEED
            )
        }
        scene.step(0.5)
        game.start()
        var frames = 0
        while (game.phase != GamePhase.OVER && frames++ < 1_000) scene.step(0.016)
        assertEquals(GamePhase.OVER, game.phase, "kein Game-Over erreicht")
        return scene
    }

    /** Bis `game.elapsed` in OVER bei [seconds] steht. */
    private fun ImageComposeScene.untilOverElapsed(game: TimingGame, seconds: Float) {
        while (game.phase == GamePhase.OVER && game.elapsed < seconds) step(0.016)
    }

    @Test
    fun gesperrteLeisteSchlucktTapsBis08Sekunden() {
        val game = TimingGame(Random(SEED))
        gameOverScene(game).use { scene ->
            // 0,3 s: Neustart und Leiste gesperrt.
            scene.untilOverElapsed(game, 0.3f)
            scene.tap(barX, barY)
            scene.step(0.05)
            assertEquals(GamePhase.OVER, game.phase, "Tap auf die Leiste bei 0,3 s")

            // 0,65 s: Der Neustart wäre schon frei. Ein Tap auf die noch
            // gesperrte Leiste darf trotzdem weder neu starten noch ins Menü.
            scene.untilOverElapsed(game, 0.65f)
            scene.tap(barX, barY)
            scene.step(0.05)
            assertEquals(GamePhase.OVER, game.phase, "Tap auf die Leiste bei 0,65 s")

            // 1,0 s: MENÜ öffnet.
            scene.untilOverElapsed(game, 1.0f)
            scene.tap(barX, barY)
            scene.step(0.1)
            assertEquals(GamePhase.READY, game.phase, "MENÜ bei 1,0 s")
        }
    }

    @Test
    fun ueberDerLeisteHeisstNochmal() {
        // Gegenprobe: Derselbe Zeitpunkt, aber über der Leiste, startet neu.
        val game = TimingGame(Random(SEED))
        gameOverScene(game).use { scene ->
            scene.untilOverElapsed(game, 0.65f)
            scene.tap(width / 2f, height * 0.6f)
            scene.step(0.05)
            assertEquals(GamePhase.RUNNING, game.phase)
        }
    }

    @Test
    fun neustartSperreVerbirgtHinweisBisNach045Sekunden() {
        val game = TimingGame(Random(SEED))
        gameOverScene(game).use { scene ->
            scene.untilOverElapsed(game, 0.25f)
            scene.tap(width / 2f, height * 0.6f)
            scene.step(0.05)
            assertEquals(GamePhase.OVER, game.phase, "Tap über der Leiste bei 0,25 s")

            scene.untilOverElapsed(game, 0.65f)
            scene.tap(width / 2f, height * 0.6f)
            scene.step(0.05)
            assertEquals(GamePhase.RUNNING, game.phase, "Tap über der Leiste bei 0,65 s")
        }
    }

    @Test
    fun menueTicktUeberDasSpielFeedback() {
        val game = TimingGame(Random(SEED))
        val feedback = CountingFeedback()
        gameOverScene(game, feedback).use { scene ->
            scene.untilOverElapsed(game, 1.0f)
            assertEquals(0, feedback.ticks)
            scene.tap(barX, barY)
            scene.step(0.1)
            assertEquals(1, feedback.ticks, "LocalPressFeedback ist nicht an GameFeedback.tap() gebunden")
        }
    }

    // ===== Rollen für Vorleser =====

    /**
     * Alle antippbaren Knoten (mit OnClick) und ihre Rolle.
     *
     * ImageComposeScene verrät seine Semantik nicht mehr (`roots` ist
     * abgekündigt), deshalb eine eigene Szene, deren Plattform sich die
     * SemanticsOwner meldet.
     */
    @OptIn(InternalComposeUiApi::class)
    private fun clickableRoles(content: @Composable () -> Unit): List<Pair<String, Role?>> {
        val owners = mutableListOf<SemanticsOwner>()
        val listener = object : PlatformContext.SemanticsOwnerListener {
            override fun onSemanticsOwnerAppended(semanticsOwner: SemanticsOwner) {
                owners += semanticsOwner
            }
            override fun onSemanticsOwnerRemoved(semanticsOwner: SemanticsOwner) {
                owners -= semanticsOwner
            }
            override fun onSemanticsChange(semanticsOwner: SemanticsOwner) {}
            override fun onLayoutChange(semanticsOwner: SemanticsOwner, semanticsNodeId: Int) {}
        }
        val platform = object : PlatformContext by PlatformContext.Empty {
            override val semanticsOwnerListener = listener
        }
        val context = object : ComposeSceneContext {
            override val platformContext = platform
        }
        val scene = CanvasLayersComposeScene(
            Density(density),
            LayoutDirection.Ltr,
            IntSize(width, height),
            Dispatchers.Unconfined,
            context,
            {}
        )
        val out = mutableListOf<Pair<String, Role?>>()
        try {
            scene.setContent(content)
            val surface = Surface.makeRasterN32Premul(width, height)
            repeat(5) { scene.render(surface.canvas.asComposeCanvas(), it * 16_000_000L) }
            fun walk(node: SemanticsNode) {
                if (node.config.getOrNull(SemanticsActions.OnClick) != null) {
                    val label = node.config.getOrNull(SemanticsProperties.Text)?.joinToString()
                        ?: node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
                        ?: node.children.firstNotNullOfOrNull {
                            it.config.getOrNull(SemanticsProperties.Text)?.joinToString()
                        }
                        ?: "?"
                    out += label to node.config.getOrNull(SemanticsProperties.Role)
                }
                node.children.forEach { walk(it) }
            }
            owners.forEach { walk(it.unmergedRootSemanticsNode) }
        } finally {
            scene.close()
        }
        return out
    }

    private fun assertButtonsOrSwitches(roles: List<Pair<String, Role?>>, expected: Int) {
        assertTrue(roles.size >= expected, "zu wenige Knöpfe gefunden: $roles")
        roles.forEach { (label, role) ->
            assertTrue(
                role == Role.Button || role == Role.Switch,
                "„$label“ hat die Rolle $role statt Button/Switch"
            )
        }
    }

    @Test
    fun einstellungenHabenNurKnoepfeUndSchalter() {
        val roles = clickableRoles {
            SettingsOverlay(
                soundOn = true,
                onToggleSound = {},
                reminderOn = false,
                onToggleReminder = {},
                onHelp = {},
                onClose = {},
                removeAdsPrice = "1,99 €",
                onRemoveAds = {},
                privacyVisible = true,
                onPrivacy = {},
                reminderSupported = true
            )
        }
        // TON, VIBRATION, ERINNERUNG, HILFE, Werbung, Datenschutz, X
        assertButtonsOrSwitches(roles, expected = 7)
        assertEquals(3, roles.count { it.second == Role.Switch }, "$roles")
    }

    @Test
    fun einstellungenZeigenStatistikIconAnUndAus() {
        val strike = 0xFFE53935.toInt()
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }

        fun renderAndCountStrike(analyticsOn: Boolean, fileName: String): Int {
            now = 0L
            return ImageComposeScene(width, height, Density(density)) {
                SettingsOverlay(
                    soundOn = true,
                    onToggleSound = {},
                    reminderOn = false,
                    onToggleReminder = {},
                    onHelp = {},
                    onClose = {},
                    reminderSupported = true,
                    analyticsSupported = true,
                    analyticsOn = analyticsOn,
                    onToggleAnalytics = {}
                )
            }.use { scene ->
                val img = scene.render(now + 16_000_000L)
                if (shotDir != null) {
                    val data = img.encodeToData(EncodedImageFormat.PNG)
                    if (data != null) File(shotDir, fileName).writeBytes(data.bytes)
                }
                val bmp = Bitmap.makeFromImage(img)
                var count = 0
                for (y in 0 until height) for (x in 0 until width) {
                    if (bmp.getColor(x, y) == strike) count++
                }
                count
            }
        }

        val strikeOff = renderAndCountStrike(analyticsOn = false, fileName = "settings-analytics-off.png")
        val strikeOn = renderAndCountStrike(analyticsOn = true, fileName = "settings-analytics-on.png")
        assertTrue(strikeOn > 0, "Expected BELL_OFF strike pixels when reminderOn=false, got $strikeOn")
        assertTrue(strikeOff > strikeOn, "Expected extra STATS_OFF strike pixels ($strikeOff vs $strikeOn)")
    }

    @OptIn(InternalComposeUiApi::class)
    @Test
    fun einstellungenPassenAufSchmalenBildschirm() {
        val narrowW = 540
        val narrowH = 1200
        val narrowDensity = 2f
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }

        val owners = mutableListOf<SemanticsOwner>()
        val listener = object : PlatformContext.SemanticsOwnerListener {
            override fun onSemanticsOwnerAppended(semanticsOwner: SemanticsOwner) {
                owners += semanticsOwner
            }
            override fun onSemanticsOwnerRemoved(semanticsOwner: SemanticsOwner) {
                owners -= semanticsOwner
            }
            override fun onSemanticsChange(semanticsOwner: SemanticsOwner) {}
            override fun onLayoutChange(semanticsOwner: SemanticsOwner, semanticsNodeId: Int) {}
        }
        val platform = object : PlatformContext by PlatformContext.Empty {
            override val semanticsOwnerListener = listener
        }
        val context = object : ComposeSceneContext {
            override val platformContext = platform
        }
        val scene = CanvasLayersComposeScene(
            Density(narrowDensity, fontScale = 1.3f),
            LayoutDirection.Ltr,
            IntSize(narrowW, narrowH),
            Dispatchers.Unconfined,
            context,
            {}
        )
        val controls = mutableListOf<Triple<String, Role?, androidx.compose.ui.geometry.Rect>>()
        var headingBounds: androidx.compose.ui.geometry.Rect? = null
        try {
            scene.setContent {
                SettingsOverlay(
                    soundOn = true,
                    onToggleSound = {},
                    reminderOn = false,
                    onToggleReminder = {},
                    onHelp = {},
                    onClose = {},
                    removeAdsPrice = "2,99 €",
                    onRemoveAds = {},
                    privacyVisible = true,
                    onPrivacy = {},
                    reminderSupported = true,
                    analyticsSupported = true,
                    analyticsOn = true,
                    onToggleAnalytics = {}
                )
            }
            val surface = Surface.makeRasterN32Premul(narrowW, narrowH)
            repeat(5) { scene.render(surface.canvas.asComposeCanvas(), it * 16_000_000L) }
            if (shotDir != null) {
                val data = surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)
                if (data != null) File(shotDir, "settings-narrow.png").writeBytes(data.bytes)
            }
            fun walk(node: SemanticsNode) {
                val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString()
                if (text == "EINSTELLUNGEN" || text == "SETTINGS") {
                    headingBounds = node.boundsInRoot
                }
                val role = node.config.getOrNull(SemanticsProperties.Role)
                if (node.config.getOrNull(SemanticsActions.OnClick) != null &&
                    (role == Role.Button || role == Role.Switch)
                ) {
                    val label = text
                        ?: node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
                        ?: node.children.firstNotNullOfOrNull {
                            it.config.getOrNull(SemanticsProperties.Text)?.joinToString()
                        }
                        ?: "?"
                    controls += Triple(label, role, node.boundsInRoot)
                }
                node.children.forEach { walk(it) }
            }
            owners.forEach { walk(it.unmergedRootSemanticsNode) }
        } finally {
            scene.close()
        }

        val titleRect = headingBounds ?: error("Settings heading node not found")
        assertTrue(titleRect.left >= 0f && titleRect.right <= narrowW.toFloat(), "Heading clips horizontally: $titleRect")
        assertTrue(titleRect.height < 52f * narrowDensity, "Heading wrapped unexpectedly: $titleRect")

        assertTrue(controls.size >= 7, "Expected at least 7 controls, got $controls")
        controls.forEach { (label, role, bounds) ->
            assertTrue(bounds.width > 0f, "Control „$label“ ($role) has empty width: $bounds")
            assertTrue(bounds.left >= 0f, "Control „$label“ ($role) clips left: $bounds")
            assertTrue(bounds.right <= narrowW.toFloat(), "Control „$label“ ($role) clips right: $bounds")
        }

        now = 0L
        var closed = 0
        ImageComposeScene(narrowW, narrowH, Density(narrowDensity, fontScale = 1.3f)) {
            SettingsOverlay(
                soundOn = true,
                onToggleSound = {},
                reminderOn = false,
                onToggleReminder = {},
                onHelp = {},
                onClose = { closed++ },
                removeAdsPrice = "2,99 €",
                onRemoveAds = {},
                privacyVisible = true,
                onPrivacy = {},
                reminderSupported = true,
                analyticsSupported = true,
                analyticsOn = true,
                onToggleAnalytics = {}
            )
        }.use { tapScene ->
            tapScene.step(0.1)
            tapScene.tap(narrowW - 32f * narrowDensity, 32f * narrowDensity)
            tapScene.step(0.1)
            assertEquals(1, closed)
        }
    }

    @OptIn(InternalComposeUiApi::class)
    @Test
    fun statistikPasstAufSchmalenBildschirm() {
        val narrowW = 540
        val narrowH = 2400
        val narrowDensity = 2f
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val stats = SkinStats(
            bestScore = 45,
            bestPerfectStreak = 8,
            bestDailyStreak = 5,
            runCount = 130,
            totalScore = 1_800,
            daysPlayed = 14,
            monthsPlayed = 3,
            missionsDone = 12
        )
        val goals = Progress.nextGoals(stats = stats, month = 6, seasonDays = 0)
        val missionDay = DailyMissions.emptyDay(epochDay = 20_600L, tier = 1)

        val owners = mutableListOf<SemanticsOwner>()
        val listener = object : PlatformContext.SemanticsOwnerListener {
            override fun onSemanticsOwnerAppended(semanticsOwner: SemanticsOwner) {
                owners += semanticsOwner
            }
            override fun onSemanticsOwnerRemoved(semanticsOwner: SemanticsOwner) {
                owners -= semanticsOwner
            }
            override fun onSemanticsChange(semanticsOwner: SemanticsOwner) {}
            override fun onLayoutChange(semanticsOwner: SemanticsOwner, semanticsNodeId: Int) {}
        }
        val platform = object : PlatformContext by PlatformContext.Empty {
            override val semanticsOwnerListener = listener
        }
        val context = object : ComposeSceneContext {
            override val platformContext = platform
        }
        val scene = CanvasLayersComposeScene(
            Density(narrowDensity, fontScale = 1.3f),
            LayoutDirection.Ltr,
            IntSize(narrowW, narrowH),
            Dispatchers.Unconfined,
            context,
            {}
        )
        val controls = mutableListOf<Triple<String, Role?, androidx.compose.ui.geometry.Rect>>()
        var headingBounds: androidx.compose.ui.geometry.Rect? = null
        try {
            scene.setContent {
                StatsOverlay(
                    stats = stats,
                    goals = goals,
                    missionDay = missionDay,
                    jokers = 1,
                    leaderboardAvailable = true,
                    onLeaderboard = {},
                    onClose = {}
                )
            }
            val surface = Surface.makeRasterN32Premul(narrowW, narrowH)
            repeat(5) { scene.render(surface.canvas.asComposeCanvas(), it * 16_000_000L) }
            if (shotDir != null) {
                val data = surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)
                if (data != null) File(shotDir, "stats-narrow.png").writeBytes(data.bytes)
            }
            fun walk(node: SemanticsNode) {
                val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString()
                if (text == "STATISTIK" || text == "STATS") {
                    headingBounds = node.boundsInRoot
                }
                val role = node.config.getOrNull(SemanticsProperties.Role)
                if (node.config.getOrNull(SemanticsActions.OnClick) != null &&
                    (role == Role.Button || role == Role.Switch)
                ) {
                    val label = text
                        ?: node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
                        ?: node.children.firstNotNullOfOrNull {
                            it.config.getOrNull(SemanticsProperties.Text)?.joinToString()
                        }
                        ?: "?"
                    controls += Triple(label, role, node.boundsInRoot)
                }
                node.children.forEach { walk(it) }
            }
            owners.forEach { walk(it.unmergedRootSemanticsNode) }
        } finally {
            scene.close()
        }

        val titleRect = headingBounds ?: error("Stats heading node not found")
        assertTrue(titleRect.left >= 0f && titleRect.right <= narrowW.toFloat(), "Heading clips horizontally: $titleRect")
        assertTrue(titleRect.height < 52f * narrowDensity, "Heading wrapped unexpectedly: $titleRect")

        assertTrue(controls.size >= 2, "Expected at least leaderboard and close controls, got $controls")
        controls.forEach { (label, role, bounds) ->
            assertTrue(bounds.width > 0f, "Control „$label“ ($role) has empty width: $bounds")
            assertTrue(bounds.left >= 0f, "Control „$label“ ($role) clips left: $bounds")
            assertTrue(bounds.right <= narrowW.toFloat(), "Control „$label“ ($role) clips right: $bounds")
        }

        now = 0L
        var closed = 0
        ImageComposeScene(narrowW, narrowH, Density(narrowDensity, fontScale = 1.3f)) {
            StatsOverlay(
                stats = stats,
                goals = goals,
                missionDay = missionDay,
                jokers = 1,
                leaderboardAvailable = true,
                onLeaderboard = {},
                onClose = { closed++ }
            )
        }.use { tapScene ->
            tapScene.step(0.1)
            tapScene.tap(narrowW - 32f * narrowDensity, 32f * narrowDensity)
            tapScene.step(0.1)
            assertEquals(1, closed)
        }
    }

    @OptIn(InternalComposeUiApi::class)
    @Test
    fun abzeichenUndGesperrterNeustartHinweisBleibenSemantischSauber() {
        val narrowW = 540
        val narrowH = 1200
        val narrowDensity = 2f
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val goal = Goal(
            skin = SkinId.LAVA,
            scene = null,
            axis = GoalAxis.BEST_SCORE,
            current = 24,
            target = 30
        )

        fun withSemanticsRoots(
            saveName: String?,
            content: @Composable () -> Unit,
            inspect: (List<SemanticsNode>) -> Unit
        ) {
            val owners = mutableListOf<SemanticsOwner>()
            val listener = object : PlatformContext.SemanticsOwnerListener {
                override fun onSemanticsOwnerAppended(semanticsOwner: SemanticsOwner) {
                    owners += semanticsOwner
                }
                override fun onSemanticsOwnerRemoved(semanticsOwner: SemanticsOwner) {
                    owners -= semanticsOwner
                }
                override fun onSemanticsChange(semanticsOwner: SemanticsOwner) {}
                override fun onLayoutChange(semanticsOwner: SemanticsOwner, semanticsNodeId: Int) {}
            }
            val platform = object : PlatformContext by PlatformContext.Empty {
                override val semanticsOwnerListener = listener
            }
            val context = object : ComposeSceneContext {
                override val platformContext = platform
            }
            val scene = CanvasLayersComposeScene(
                Density(narrowDensity, fontScale = 1.2f),
                LayoutDirection.Ltr,
                IntSize(narrowW, narrowH),
                Dispatchers.Unconfined,
                context,
                {}
            )
            try {
                scene.setContent(content)
                val surface = Surface.makeRasterN32Premul(narrowW, narrowH)
                repeat(5) { scene.render(surface.canvas.asComposeCanvas(), it * 16_000_000L) }
                if (shotDir != null && saveName != null) {
                    val data = surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)
                    if (data != null) File(shotDir, saveName).writeBytes(data.bytes)
                }
                inspect(owners.map { it.unmergedRootSemanticsNode })
            } finally {
                scene.close()
            }
        }

        val clearedDescriptions = mutableListOf<String>()
        var dottieBounds: Rect? = null
        var settingsBounds: Rect? = null
        withSemanticsRoots(
            saveName = "ready-narrow.png",
            content = {
                Box(modifier = Modifier.background(Color(0xFF4EC0CA))) {
                    ReadyOverlay(
                        bestScore = 24,
                        hint = "TIPPE IM GRÜNEN",
                        dailyStreak = 123,
                        goal = goal,
                        onDaily = {},
                        onSkins = {},
                        onStats = {},
                        onSettings = {},
                        missionsOpen = 3
                    )
                }
            }
        ) { roots ->
            fun collectCleared(node: SemanticsNode) {
                val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString()
                if (text == "DOTTIE.") dottieBounds = node.boundsInRoot
                val descriptions = node.config.getOrNull(SemanticsProperties.ContentDescription)
                if (descriptions?.any { it.contains("EINSTELLUNGEN") || it.contains("SETTINGS") } == true) {
                    settingsBounds = node.boundsInRoot
                }
                if (node.config.isClearingSemantics) {
                    descriptions?.forEach { clearedDescriptions += it }
                    return
                }
                node.children.forEach { collectCleared(it) }
            }
            roots.forEach { collectCleared(it) }
        }
        assertTrue(
            clearedDescriptions.any { it.contains("123") },
            "Expected cleared ContentDescription for streak badge 123, got $clearedDescriptions"
        )
        assertTrue(
            clearedDescriptions.any { it.contains("3") },
            "Expected cleared ContentDescription for missions badge 3, got $clearedDescriptions"
        )
        val titleRect = checkNotNull(dottieBounds) { "Expected DOTTIE. semantics node" }
        val settingsRect = checkNotNull(settingsBounds) { "Expected settings button semantics node" }
        assertTrue(titleRect.left >= 0f, "Expected DOTTIE. left >= 0f, got $titleRect")
        assertTrue(
            titleRect.right <= settingsRect.left,
            "Expected DOTTIE. ($titleRect) to clear settings button ($settingsRect)"
        )

        val retryLabels = setOf("TIPPEN = NOCHMAL", "TAP = RETRY")
        fun hasVisibleRetry(roots: List<SemanticsNode>): Boolean {
            var found = false
            fun walk(node: SemanticsNode) {
                if (node.config.isClearingSemantics) return
                val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString()
                if (text != null && text in retryLabels) found = true
                node.children.forEach { walk(it) }
            }
            roots.forEach { walk(it) }
            return found
        }

        var lockedHasRetry = true
        withSemanticsRoots(
            saveName = null,
            content = {
                Box(modifier = Modifier.background(Color(0xFF4EC0CA))) {
                    GameOverOverlay(
                        score = 18,
                        bestScore = 24,
                        isNewRecord = false,
                        taunt = "FAST!",
                        daily = false,
                        dailyBest = 0,
                        dailyStreak = 0,
                        skinUnlocked = false,
                        newMedal = false,
                        newTwist = null,
                        goal = goal,
                        onShare = {},
                        onMenu = {},
                        restartLocked = true
                    )
                }
            }
        ) { roots ->
            lockedHasRetry = hasVisibleRetry(roots)
        }
        assertTrue(!lockedHasRetry, "Locked restart hint should be hidden from semantics")

        var unlockedHasRetry = false
        withSemanticsRoots(
            saveName = "gameover-narrow.png",
            content = {
                Box(modifier = Modifier.background(Color(0xFF4EC0CA))) {
                    GameOverOverlay(
                        score = 18,
                        bestScore = 24,
                        isNewRecord = false,
                        taunt = "FAST!",
                        daily = false,
                        dailyBest = 0,
                        dailyStreak = 0,
                        skinUnlocked = false,
                        newMedal = false,
                        newTwist = null,
                        goal = goal,
                        onShare = {},
                        onMenu = {},
                        restartLocked = false
                    )
                }
            }
        ) { roots ->
            unlockedHasRetry = hasVisibleRetry(roots)
        }
        assertTrue(unlockedHasRetry, "Unlocked restart hint should be visible in semantics")
    }

    @Test
    fun leisteHatNurKnoepfe() {
        val roles = clickableRoles {
            GameOverOverlay(
                score = 7,
                bestScore = 12,
                isNewRecord = false,
                taunt = "ERNSTHAFT?",
                daily = false,
                dailyBest = 0,
                dailyStreak = 0,
                skinUnlocked = false,
                newMedal = false,
                newTwist = null,
                goal = null,
                onShare = {},
                onMenu = {}
            )
        }
        // Nur MENÜ und TEILEN; das „?“ ist seit AP-31 weg (Plan 7.3).
        assertButtonsOrSwitches(roles, expected = 2)
        assertTrue(roles.any { it.first in setOf("MENÜ", "MENU") }, "$roles")
        assertTrue(roles.any { it.first in setOf("TEILEN", "SHARE") }, "$roles")
    }

    @Test
    fun hilfeUndStatistikHabenEinX() {
        val roles = clickableRoles { HelpOverlay(onClose = {}) }
        assertTrue(roles.any { it.first in setOf("SCHLIESSEN", "CLOSE") && it.second == Role.Button }, "kein X in der Hilfe: $roles")
        now = 0L
        var closed = 0
        ImageComposeScene(width, height, Density(density)) {
            HelpOverlay(onClose = { closed++ })
        }.use { scene ->
            scene.step(0.1)
            // X oben rechts: 8 dp Rand, 48 dp Tippfläche.
            scene.tap(width - 32 * density, 32 * density)
            scene.step(0.1)
            assertEquals(1, closed)
        }
        now = 0L
        closed = 0
        ImageComposeScene(width, height, Density(density)) {
            StatsOverlay(
                stats = SkinStats(bestScore = 12, bestPerfectStreak = 3, bestDailyStreak = 1),
                goals = emptyList(),
                onClose = { closed++ }
            )
        }.use { scene ->
            scene.step(0.1)
            scene.tap(width - 32 * density, 32 * density)
            scene.step(0.1)
            assertEquals(1, closed)
        }
    }

    @Test
    fun statistikUndEinstellungenUeberstehenGrosseSchrift() {
        val stats = SkinStats(
            bestScore = 45,
            bestPerfectStreak = 8,
            bestDailyStreak = 5,
            runCount = 130,
            totalScore = 1_800,
            daysPlayed = 14,
            monthsPlayed = 3,
            missionsDone = 12
        )
        val goals = Progress.nextGoals(stats = stats, month = 6, seasonDays = 0)
        val missionDay = DailyMissions.emptyDay(epochDay = 20_600L, tier = 1)

        now = 0L
        var closed = 0
        ImageComposeScene(width, height, Density(density, fontScale = 1.5f)) {
            StatsOverlay(
                stats = stats,
                goals = goals,
                missionDay = missionDay,
                jokers = 1,
                onClose = { closed++ }
            )
        }.use { scene ->
            scene.step(0.1)
            scene.tap(width - 32 * density, 32 * density)
            scene.step(0.1)
            assertEquals(1, closed)
        }

        now = 0L
        closed = 0
        ImageComposeScene(width, height, Density(density, fontScale = 1.5f)) {
            SettingsOverlay(
                soundOn = true,
                onToggleSound = {},
                reminderOn = true,
                onToggleReminder = {},
                reminderSupported = true,
                analyticsSupported = true,
                analyticsOn = true,
                onToggleAnalytics = {},
                privacyVisible = true,
                removeAdsPrice = "2,99 €",
                onHelp = {},
                onClose = { closed++ }
            )
        }.use { scene ->
            scene.step(0.1)
            scene.tap(width - 32 * density, 32 * density)
            scene.step(0.1)
            assertEquals(1, closed)
        }
    }

    @Test
    fun erinnerungsSchalterFolgtExternemWiderruf() {
        val store = GameStore(FakeKeyValueStore()).apply {
            reminderEnabled = true
        }
        val game = TimingGame(Random(SEED))
        ProbeScene(width, height, density) {
            GameScreen(
                store = store,
                sounds = NoSounds(),
                feedback = CountingFeedback(),
                game = game,
                runSeed = SEED,
                hooks = PlatformHooks(reminderSupported = true)
            )
        }.use { s ->
            s.step(0.2)
            // Wie IosReminder.refresh() oder Android ON_START nach Widerruf.
            store.reminderEnabled = false
            val settingsButton = s.find("EINSTELLUNGEN") ?: s.find("SETTINGS")
                ?: error("Kein Einstellungs-Knopf in ${s.labels()}")
            s.tapAt(settingsButton.boundsInRoot.center)
            s.step(0.2)
            val switches = s.clickables().filter { it.second == Role.Switch }
            assertEquals(3, switches.size, "Erwartet TON-, VIBRATION- und ERINNERUNG-Schalter: ${s.labels()}")
            assertEquals(
                ToggleableState.Off,
                switches[2].third.config.getOrNull(SemanticsProperties.ToggleableState),
                "Erinnerungsschalter blieb nach externem Widerruf an"
            )
        }
    }

    @Test
    fun erinnerungsSchalterFolgtAsynchronemWiderruf() {
        val store = GameStore(FakeKeyValueStore()).apply {
            reminderEnabled = true
        }
        val game = TimingGame(Random(SEED))
        var pendingSync: ((Boolean) -> Unit)? = null
        ProbeScene(width, height, density) {
            GameScreen(
                store = store,
                sounds = NoSounds(),
                feedback = CountingFeedback(),
                game = game,
                runSeed = SEED,
                hooks = PlatformHooks(
                    reminderSupported = true,
                    onSyncReminder = { cb -> pendingSync = cb }
                )
            )
        }.use { s ->
            s.step(0.2)
            val settingsButton = s.find("EINSTELLUNGEN") ?: s.find("SETTINGS")
                ?: error("Kein Einstellungs-Knopf in ${s.labels()}")
            s.tapAt(settingsButton.boundsInRoot.center)
            s.step(0.2)
            var switches = s.clickables().filter { it.second == Role.Switch }
            assertEquals(3, switches.size, "Erwartet TON-, VIBRATION- und ERINNERUNG-Schalter: ${s.labels()}")
            assertEquals(
                ToggleableState.On,
                switches[2].third.config.getOrNull(SemanticsProperties.ToggleableState),
                "Erinnerungsschalter sollte anfangs an sein"
            )
            val sync = pendingSync ?: error("onSyncReminder wurde nicht aufgerufen")
            store.reminderEnabled = false
            sync(false)
            s.step(0.2)
            switches = s.clickables().filter { it.second == Role.Switch }
            assertEquals(
                ToggleableState.Off,
                switches[2].third.config.getOrNull(SemanticsProperties.ToggleableState),
                "Erinnerungsschalter blieb nach asynchronem Widerruf an"
            )
        }
    }

    @Test
    fun dreistelligesSerienAbzeichenBleibtSauber() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        ProbeScene(width, height, density) {
            Box(modifier = Modifier.background(Color(0xFF4EC0CA))) {
                ReadyOverlay(
                    bestScore = 45,
                    hint = "TIPPE IM GRÜNEN",
                    dailyStreak = 123,
                    goal = null,
                    onDaily = {},
                    onSkins = {},
                    onStats = {},
                    onSettings = {},
                    missionsOpen = 3
                )
            }
        }.use { s ->
            s.step(0.1)
            val descriptions = s.descriptions()
            assertTrue(
                descriptions.any { it.contains("123") },
                "Serien-Abzeichen 123 fehlt in $descriptions"
            )
            if (shotDir != null) {
                s.save(File(shotDir, "ready-streak-123.png"))
            }
        }
    }

    @Test
    fun removeAdsNudgeUeberstehtGrosseSchrift() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        var dismissed = 0
        ProbeScene(width, height, density, fontScale = 1.5f) {
            Box(modifier = Modifier.background(Color(0xFF4EC0CA))) {
                GameOverOverlay(
                    score = 18,
                    bestScore = 25,
                    isNewRecord = false,
                    taunt = "FAST!",
                    daily = false,
                    dailyBest = 0,
                    dailyStreak = 0,
                    skinUnlocked = false,
                    newMedal = false,
                    newTwist = null,
                    goal = null,
                    onShare = {},
                    onMenu = {},
                    removeAdsNudge = {
                        RemoveAdsNudgeBanner(
                            text = "WERBUNG ENTFERNEN — 2,99 €",
                            closeDescription = "SCHLIESSEN",
                            onClick = {},
                            onDismiss = { dismissed++ }
                        )
                    }
                )
            }
        }.use { s ->
            s.step(1.2)
            val closeNode = s.find("SCHLIESSEN")
                ?: error("Close-Knopf im Nudge-Banner fehlt: ${s.labels()}")
            assertTrue(
                closeNode.boundsInRoot.right <= width + 1f && closeNode.boundsInRoot.left >= 0f,
                "Close-Knopf außerhalb des Bildschirms: ${closeNode.boundsInRoot}"
            )
            if (shotDir != null) {
                s.save(File(shotDir, "gameover-nudge-largefont.png"))
            }
            s.tapAt(closeNode.boundsInRoot.center)
            s.step(0.1)
            assertEquals(1, dismissed)
        }
    }

    @Test
    fun tasterLeisteInSpanischUndFranzoesisch() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        try {
            val cases = listOf(
                Triple(Locale.forLanguageTag("es-ES"), 14 to 3, "ready-es.png"),
                Triple(Locale.forLanguageTag("fr-FR"), 7 to 2, "ready-fr.png")
            )
            for ((locale, badges, fileName) in cases) {
                Locale.setDefault(locale)
                ProbeScene(width, height, density) {
                    Box(modifier = Modifier.background(Color(0xFF4EC0CA))) {
                        ReadyOverlay(
                            bestScore = 45,
                            hint = if (locale.language == "es") "TOCA EN VERDE" else "TAPE EN VERT",
                            dailyStreak = badges.first,
                            goal = null,
                            onDaily = {},
                            onSkins = {},
                            onStats = {},
                            onSettings = {},
                            dailyArmed = true,
                            missionsOpen = badges.second
                        )
                    }
                }.use { s ->
                    s.step(0.1)
                    if (shotDir != null) {
                        s.save(File(shotDir, fileName))
                    }
                    assertTrue(s.clickables().size >= 4, "Taster/Knöpfe fehlen für $locale: ${s.labels()}")
                }
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun frageKarteUndDailyIntroBleibenAufKleinemDisplayBedienbar() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.GERMANY)
        try {
            var promptClosed = 0
            var promptYes = 0
            var promptNo = 0
            ProbeScene(width, height, density, fontScale = 1.5f) {
                PromptCard(
                    title = "STATISTIK HELFEN?",
                    text = "DARF DOTTIE ANONYME SPIELDATEN SENDEN, UM DAS TIMING UND DIE TWISTS ZU VERBESSERN?",
                    fine = "KEINE WERBE-ID, JEDERZEIT IN DEN EINSTELLUNGEN ABSCHALTBAR.",
                    yes = "JA, HELFEN",
                    onYes = { promptYes++ },
                    no = "NEIN, DANKE",
                    onNo = { promptNo++ },
                    onClose = { promptClosed++ }
                )
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "prompt-card-largefont.png"))
                }
                val titleNode = s.findText("STATISTIK HELFEN?")
                    ?: error("Titel der Frage-Karte fehlt")
                val yesNode = s.find("JA, HELFEN")
                    ?: error("JA-Knopf fehlt in ${s.labels()}")
                val noNode = s.find("NEIN, DANKE")
                    ?: error("NEIN-Knopf fehlt in ${s.labels()}")
                val closeNode = s.find("SCHLIESSEN")
                    ?: error("Close-Knopf fehlt in ${s.labels()}")
                assertTrue(
                    yesNode.boundsInRoot.left >= 0f && yesNode.boundsInRoot.right <= width + 1f,
                    "JA-Knopf außerhalb des Bildschirms: ${yesNode.boundsInRoot}"
                )
                assertTrue(
                    noNode.boundsInRoot.left >= 0f && noNode.boundsInRoot.right <= width + 1f &&
                        noNode.boundsInRoot.bottom <= height + 1f,
                    "NEIN-Knopf nicht vollständig sichtbar: ${noNode.boundsInRoot}"
                )
                assertTrue(
                    closeNode.boundsInRoot.bottom <= titleNode.boundsInRoot.top + 1f ||
                        closeNode.boundsInRoot.left >= titleNode.boundsInRoot.right,
                    "Close-Knopf überlappt Titel: close=${closeNode.boundsInRoot}, title=${titleNode.boundsInRoot}"
                )
                // Tap auf die Karte selbst schließt nicht.
                s.tapAt(titleNode.boundsInRoot.center)
                assertEquals(0, promptClosed)
                // Tap außerhalb der Karte schließt.
                s.tapAt(Offset(12f, height - 12f))
                assertEquals(1, promptClosed)
                // Tap auf X schließt.
                s.tapAt(closeNode.boundsInRoot.center)
                assertEquals(2, promptClosed)
                // JA und NEIN sind bedienbar.
                s.tapAt(yesNode.boundsInRoot.center)
                assertEquals(1, promptYes)
                s.tapAt(noNode.boundsInRoot.center)
                assertEquals(1, promptNo)
            }

            var introClosed = 0
            var introStart = 0
            ProbeScene(width, height, density, fontScale = 1.5f) {
                DailyIntroCard(
                    onStart = { introStart++ },
                    onClose = { introClosed++ }
                )
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "daily-intro-largefont.png"))
                }
                val startNode = s.find("START")
                    ?: error("START-Knopf fehlt in ${s.labels()}")
                val closeNode = s.find("SCHLIESSEN")
                    ?: error("Close-Knopf fehlt in ${s.labels()}")
                val titleNode = s.findText("TAGESLAUF")
                    ?: error("TAGESLAUF-Titel fehlt")
                assertTrue(
                    startNode.boundsInRoot.left >= 0f && startNode.boundsInRoot.right <= width + 1f,
                    "START-Knopf außerhalb des Bildschirms: ${startNode.boundsInRoot}"
                )
                assertTrue(
                    closeNode.boundsInRoot.bottom <= titleNode.boundsInRoot.top + 1f ||
                        closeNode.boundsInRoot.left >= titleNode.boundsInRoot.right,
                    "Close-Knopf überlappt Daily-Titel: close=${closeNode.boundsInRoot}, title=${titleNode.boundsInRoot}"
                )
                s.tapAt(titleNode.boundsInRoot.center)
                assertEquals(0, introClosed)
                s.tapAt(Offset(12f, height - 12f))
                assertEquals(1, introClosed)
                s.tapAt(closeNode.boundsInRoot.center)
                assertEquals(2, introClosed)
                s.tapAt(startNode.boundsInRoot.center)
                assertEquals(1, introStart)
            }

            val day = MissionDay(epochDay = 20_621L, tier = 1, progress = listOf(1, 0, 2))
            val stats = SkinStats(
                bestScore = 30,
                bestPerfectStreak = 0,
                bestDailyStreak = 0,
                runCount = 12,
                totalScore = 150
            )
            ProbeScene(width, height, density, fontScale = 1.5f) {
                StatsOverlay(
                    stats = stats,
                    goals = Progress.nextGoals(stats, month = 6, seasonDays = 0),
                    onClose = {},
                    missionDay = day,
                    jokers = 1
                )
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "stats-missions-largefont.png"))
                }
                val closeNode = s.find("SCHLIESSEN")
                    ?: error("Close-Knopf in Statistik fehlt: ${s.labels()}")
                val titleNode = s.findText("STATISTIK")
                    ?: error("STATISTIK-Titel fehlt")
                assertTrue(
                    closeNode.boundsInRoot.left >= titleNode.boundsInRoot.right - 1f ||
                        closeNode.boundsInRoot.bottom <= titleNode.boundsInRoot.top + 1f,
                    "Close-Knopf überlappt STATISTIK-Titel: close=${closeNode.boundsInRoot}, title=${titleNode.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun startBildschirmUndTasterUeberstehenGrosseSchrift() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            val goal = Progress.nextGoal(
                SkinStats(bestScore = 10, bestPerfectStreak = 0, bestDailyStreak = 0),
                month = 6,
                seasonDays = 0
            )
            ProbeScene(width, height, density, fontScale = 1.5f) {
                Box(modifier = Modifier.background(Color(0xFF4EC0CA))) {
                    ReadyOverlay(
                        bestScore = 45,
                        hint = "TIPPE, WENN DER PUNKT IM GRÜNEN IST",
                        dailyStreak = 123,
                        goal = goal,
                        onDaily = {},
                        onSkins = {},
                        onStats = {},
                        onSettings = {},
                        dailyArmed = true,
                        collectionHasNew = true,
                        missionsOpen = 3
                    )
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "ready-largefont.png"))
                }
                val controls = s.clickables()
                assertTrue(controls.size >= 4, "Taster/Knöpfe fehlen: ${s.labels()}")
                for ((label, _, node) in controls) {
                    assertTrue(
                        node.boundsInRoot.left >= -1f && node.boundsInRoot.right <= width + 1f,
                        "Element außerhalb des Bildschirms ($label): ${node.boundsInRoot}"
                    )
                }
                val hintNode = s.findText("TIPPE, WENN") ?: error("ReadyHint fehlt")
                val goalNode = s.findText("NÄCHSTER SKIN") ?: error("GoalHeadline fehlt")
                assertTrue(
                    hintNode.boundsInRoot.bottom <= goalNode.boundsInRoot.top - 4f,
                    "ReadyHint zu dicht am Ziel-Banner: hint=${hintNode.boundsInRoot}, goal=${goalNode.boundsInRoot}"
                )
            }

            Locale.setDefault(Locale.forLanguageTag("es-ES"))
            ProbeScene(width, height, density, fontScale = 1.5f) {
                Box(modifier = Modifier.background(Color(0xFF4EC0CA))) {
                    ReadyOverlay(
                        bestScore = 45,
                        hint = "TOCA EN VERDE",
                        dailyStreak = 14,
                        goal = null,
                        onDaily = {},
                        onSkins = {},
                        onStats = {},
                        onSettings = {},
                        dailyArmed = true,
                        missionsOpen = 3
                    )
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "ready-es-largefont.png"))
                }
                assertTrue(s.clickables().size >= 4, "Taster/Knöpfe fehlen für es-ES: ${s.labels()}")
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun gameOverMitDailyFeiernUndZielBleibtZentriertBeiGrosserSchrift() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.GERMANY)
        try {
            val goal = Progress.nextGoal(
                SkinStats(bestScore = 24, bestPerfectStreak = 0, bestDailyStreak = 14),
                month = 6,
                seasonDays = 0
            )
            ProbeScene(width, height, density, fontScale = 1.5f) {
                Box(modifier = Modifier.background(Color(0xFF4EC0CA))) {
                    GameOverOverlay(
                        score = 24,
                        bestScore = 24,
                        isNewRecord = true,
                        taunt = "NEUER REKORD!",
                        daily = true,
                        dailyBest = 24,
                        dailyStreak = 14,
                        skinUnlocked = true,
                        newMedal = true,
                        newTwist = Twist.FAKE,
                        goal = goal,
                        onShare = {},
                        onMenu = {}
                    )
                }
            }.use { s ->
                s.step(1.2)
                if (shotDir != null) {
                    s.save(File(shotDir, "gameover-full-largefont.png"))
                }
                val menu = s.find("MENÜ") ?: error("MENÜ fehlt in ${s.labels()}")
                val share = s.find("TEILEN") ?: error("TEILEN fehlt in ${s.labels()}")
                val goalNode = s.findText("MELONE") ?: error("Zielzeile fehlt in ${s.labels()}")
                val retryNode = s.findText("TIPPEN = NOCHMAL") ?: error("Neustart-Hinweis fehlt in ${s.labels()}")
                assertTrue(
                    goalNode.boundsInRoot.bottom <= menu.boundsInRoot.top,
                    "Zielzeile abgeschnitten: goal=${goalNode.boundsInRoot}, menu=${menu.boundsInRoot}"
                )
                assertTrue(
                    retryNode.boundsInRoot.bottom <= menu.boundsInRoot.top,
                    "Neustart-Hinweis abgeschnitten: retry=${retryNode.boundsInRoot}, menu=${menu.boundsInRoot}"
                )
                assertTrue(
                    menu.boundsInRoot.left >= -1f && menu.boundsInRoot.right <= width + 1f &&
                        share.boundsInRoot.left >= -1f && share.boundsInRoot.right <= width + 1f,
                    "Game-Over-Leiste außerhalb des Bildschirms: menu=${menu.boundsInRoot}, share=${share.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun blindPopBleibtBeiGrosserSchriftUndRandwinkelImBild() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("fr-FR"))
            for (angle in floatArrayOf(0f, kotlin.math.PI.toFloat())) {
                ProbeScene(width, height, density, fontScale = 1.5f) {
                    Box(modifier = Modifier.background(Color(0xFF4EC0CA))) {
                        BlindPop(bonus = 1, angle = angle)
                    }
                }.use { s ->
                    s.step(0.1)
                    val label = s.findText("À L'AVEUGLE") ?: s.findText("BLIND")
                        ?: error("BlindPop-Text fehlt")
                    assertTrue(
                        label.boundsInRoot.left >= 0f && label.boundsInRoot.right <= width + 1f,
                        "BlindPop außerhalb des Bildschirms bei angle=$angle: ${label.boundsInRoot}"
                    )
                    if (angle == 0f && shotDir != null) {
                        s.save(File(shotDir, "blindpop-fr-largefont.png"))
                    }
                }
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun einstellungenInPortugiesischBeiGrosserSchriftBleibenSauber() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("pt-BR"))
            ProbeScene(width, height, density, fontScale = 1.5f) {
                SettingsOverlay(
                    soundOn = true,
                    onToggleSound = {},
                    reminderOn = false,
                    onToggleReminder = {},
                    onHelp = {},
                    onClose = {},
                    removeAdsPrice = "1,99 €",
                    onRemoveAds = {},
                    privacyVisible = true,
                    onPrivacy = {},
                    reminderSupported = true,
                    analyticsSupported = true,
                    analyticsOn = true,
                    onToggleAnalytics = {}
                )
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "settings-pt-largefont.png"))
                }
                val title = s.findText("CONFIGURAÇÕES") ?: error("Titel fehlt in ${s.labels()}")
                val close = s.find("FECHAR") ?: error("Schließen-Knopf fehlt in ${s.labels()}")
                assertTrue(
                    title.boundsInRoot.right <= close.boundsInRoot.left - 4f ||
                        title.boundsInRoot.top >= close.boundsInRoot.bottom + 4f,
                    "Titel kollidiert mit Schließen-Knopf: title=${title.boundsInRoot}, close=${close.boundsInRoot}"
                )
                assertTrue(
                    title.boundsInRoot.height <= 48f * density,
                    "Titel bricht unerwartet um: ${title.boundsInRoot}"
                )
                val analytics = s.findText("COMPARTILHAR DADOS") ?: error("Analytics-Zeile fehlt")
                assertTrue(
                    analytics.boundsInRoot.left >= 0f && analytics.boundsInRoot.right <= width + 1f,
                    "Analytics-Text außerhalb des Bildschirms: ${analytics.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun todesursacheUndTwistSchildBleibenBeiGrosserSchriftImBild() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("fr-FR"))
            val trapGame = TimingGame(Random(SEED)).apply {
                twistOverride = setOf(Twist.FAKE)
            }
            ProbeScene(width, height, density, fontScale = 1.5f) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawTimingWorld(trapGame, FxState(), SkinId.KLASSIK, SceneId.WIESE, hour = 12, month = 6)
                    }
                    DeathCauseLabel(cause = DeathCause.TRAP, bombLesson = true)
                }
            }.use { s ->
                s.step(0.2)
                if (shotDir != null) {
                    s.save(File(shotDir, "death-cause-fr-largefont.png"))
                }
                val lesson = s.findText("BOMBE = NE JAMAIS TOUCHER") ?: error("Bomben-Lektion fehlt")
                assertTrue(
                    lesson.boundsInRoot.bottom <= height - 16f * density,
                    "Bomben-Lektion zu weit unten: ${lesson.boundsInRoot}"
                )
            }

            Locale.setDefault(Locale.forLanguageTag("pt-BR"))
            ProbeScene(width, height, density, fontScale = 1.5f) {
                Box(modifier = Modifier.fillMaxSize().background(Color(0xFF4EC0CA))) {
                    GameOverOverlay(
                        score = 18,
                        bestScore = 24,
                        isNewRecord = false,
                        taunt = "QUASE!",
                        daily = false,
                        dailyBest = 0,
                        dailyStreak = 0,
                        skinUnlocked = false,
                        newMedal = false,
                        newTwist = Twist.TEMPO,
                        goal = null,
                        onShare = {},
                        onMenu = {},
                        cause = {
                            DeathCauseSmall(cause = DeathCause.EARLY, margin = "POR POUCO! 0,03 S")
                        },
                        removeAdsNudge = {
                            RemoveAdsNudgeBanner(
                                text = "REMOVER ANÚNCIOS — 1,99 €",
                                closeDescription = "FECHAR",
                                onClick = {},
                                onDismiss = {}
                            )
                        }
                    )
                }
            }.use { s ->
                s.step(1.2)
                if (shotDir != null) {
                    s.save(File(shotDir, "gameover-twist-pt-largefont.png"))
                }
                val share = s.find("COMPARTILHAR") ?: error("COMPARTILHAR fehlt in ${s.labels()}")
                val menu = s.find("MENU") ?: error("MENU fehlt in ${s.labels()}")
                val twistNode = s.findText("NOVO AQUI: RITMO") ?: error("Twist-Schild fehlt in ${s.labels()}")
                val retryNode = s.findText("TOQUE = TENTAR") ?: error("Retry-Hinweis fehlt in ${s.labels()}")
                val nudgeNode = s.findText("REMOVER ANÚNCIOS") ?: error("Nudge-Banner fehlt in ${s.labels()}")
                assertTrue(
                    twistNode.boundsInRoot.bottom <= nudgeNode.boundsInRoot.top,
                    "Twist-Schild vom Nudge-Banner abgeschnitten: twist=${twistNode.boundsInRoot}, nudge=${nudgeNode.boundsInRoot}"
                )
                assertTrue(
                    retryNode.boundsInRoot.bottom <= nudgeNode.boundsInRoot.top,
                    "Retry-Hinweis vom Nudge-Banner abgeschnitten: retry=${retryNode.boundsInRoot}, nudge=${nudgeNode.boundsInRoot}"
                )
                assertTrue(
                    share.boundsInRoot.left >= -1f && share.boundsInRoot.right <= width + 1f &&
                        menu.boundsInRoot.left >= -1f && menu.boundsInRoot.right <= width + 1f,
                    "Game-Over-Leiste außerhalb des Bildschirms: share=${share.boundsInRoot}, menu=${menu.boundsInRoot}"
                )
            }

            if (shotDir != null) {
                val fogGame = TimingGame(Random(SEED)).apply {
                    twistOverride = setOf(Twist.GHOST)
                }
                // Advance into RUNNING with score >= 15 for night veil + GHOST fog.
                var ticks = 0
                while (fogGame.hits < 15 && ticks < 200_000) {
                    fogGame.update(1f / 240f)
                    if (fogGame.phase == GamePhase.READY && fogGame.isInZone) {
                        fogGame.tap()
                    } else if (fogGame.phase == GamePhase.RUNNING) {
                        val rel = fogGame.relativeToZone()
                        if (rel >= -fogGame.perfectHalf() * 0.5f && rel <= fogGame.perfectHalf() * 0.5f) {
                            fogGame.tap()
                        }
                    }
                    ticks++
                }
                repeat(48) { fogGame.update(1f / 240f) }
                val nightFx = FxState().apply { skyPhase = 5.5f }
                ProbeScene(width, height, density) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawTimingWorld(fogGame, nightFx, SkinId.KLASSIK, SceneId.WIESE, hour = 22, month = 6)
                    }
                }.use { s ->
                    s.step(0.05)
                    s.save(File(shotDir, "fog-night-world.png"))
                }
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun scoreHudUndHilfeUndStatistikBleibenBeiGrosserSchriftSauber() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("pt-BR"))
            val runningGame = TimingGame(Random(SEED))
            while (runningGame.phase == GamePhase.READY) {
                runningGame.update(1f / 240f)
                if (runningGame.isInZone) runningGame.tap()
            }
            val ring = ringGeometry(Size(width.toFloat(), height.toFloat()))
            val ringTop = ring.cy - ring.radius
            ProbeScene(width, height, density, fontScale = 1.5f) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawTimingWorld(runningGame, FxState(), SkinId.KLASSIK, SceneId.WIESE, hour = 12, month = 6)
                    }
                    ScoreHud(
                        score = 24,
                        daily = true,
                        recordHint = "FALTAM 2 PARA O RECORDE",
                        banner = "RECORDE BATIDO!"
                    )
                }
            }.use { s ->
                s.step(0.2)
                if (shotDir != null) {
                    s.save(File(shotDir, "scorehud-pt-largefont.png"))
                }
                val scoreNode = s.findText("24") ?: error("Score fehlt")
                val bannerNode = s.findText("RECORDE BATIDO!") ?: error("Banner fehlt")
                assertTrue(
                    s.findText("FALTAM") == null,
                    "Record-Hinweis darf bei aktivem Banner nicht zusätzlich erscheinen"
                )
                assertTrue(
                    scoreNode.boundsInRoot.bottom <= ringTop && bannerNode.boundsInRoot.bottom <= ringTop,
                    "ScoreHud kollidiert mit Ring (ringTop=$ringTop): score=${scoreNode.boundsInRoot}, banner=${bannerNode.boundsInRoot}"
                )
            }

            ProbeScene(width, height, density, fontScale = 1.5f) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawTimingWorld(runningGame, FxState(), SkinId.KLASSIK, SceneId.WIESE, hour = 12, month = 6)
                    }
                    ScoreHud(
                        score = 24,
                        daily = true,
                        recordHint = "FALTAM 2 PARA O RECORDE",
                        banner = ""
                    )
                }
            }.use { s ->
                s.step(0.2)
                val hintNode = s.findText("FALTAM") ?: error("Record-Hinweis fehlt")
                assertTrue(
                    hintNode.boundsInRoot.bottom <= ringTop,
                    "Record-Hinweis kollidiert mit Ring (ringTop=$ringTop): hint=${hintNode.boundsInRoot}"
                )
            }

            ProbeScene(width, height, density, fontScale = 1.5f) {
                HelpOverlay(onClose = {})
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "help-pt-largefont.png"))
                }
                val title = s.findText("COMO JOGAR") ?: error("Hilfe-Titel fehlt")
                val close = s.find("FECHAR") ?: error("Schließen-Knopf fehlt")
                assertTrue(
                    title.boundsInRoot.right <= close.boundsInRoot.left - 4f ||
                        title.boundsInRoot.top >= close.boundsInRoot.bottom + 4f,
                    "Hilfe-Titel kollidiert mit Schließen-Knopf: title=${title.boundsInRoot}, close=${close.boundsInRoot}"
                )
                assertTrue(
                    title.boundsInRoot.height <= 48f * density,
                    "Hilfe-Titel bricht unerwartet um: ${title.boundsInRoot}"
                )
            }

            val stats = SkinStats(
                bestScore = 30,
                bestPerfectStreak = 6,
                bestDailyStreak = 5,
                runCount = 12,
                totalScore = 150,
                daysPlayed = 4,
                monthsPlayed = 2
            )
            val missions = MissionDay(
                epochDay = 20_600L,
                tier = 0,
                progress = listOf(1, 0, 2)
            )
            ProbeScene(width, height, density, fontScale = 1.5f) {
                StatsOverlay(
                    stats = stats,
                    goals = Progress.nextGoals(stats, month = 6, seasonDays = 0),
                    onClose = {},
                    missionDay = missions
                )
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "stats-pt-largefont.png"))
                }
                val title = s.findText("ESTATÍSTICAS") ?: error("Statistik-Titel fehlt")
                val close = s.find("FECHAR") ?: error("Schließen-Knopf fehlt")
                assertTrue(
                    title.boundsInRoot.right <= close.boundsInRoot.left - 4f ||
                        title.boundsInRoot.top >= close.boundsInRoot.bottom + 4f,
                    "Statistik-Titel kollidiert mit Schließen-Knopf: title=${title.boundsInRoot}, close=${close.boundsInRoot}"
                )
                assertTrue(
                    title.boundsInRoot.height <= 48f * density,
                    "Statistik-Titel bricht unerwartet um: ${title.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun startbildschirmMitBannerUndRekordBleibtBeiGrosserSchriftUeberRing() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("pt-BR"))
            val readyGame = TimingGame(Random(SEED))
            val ring = ringGeometry(Size(width.toFloat(), height.toFloat()))
            val ringTop = ring.cy - ring.radius
            ProbeScene(width, height, density, fontScale = 1.5f) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawTimingWorld(readyGame, FxState(), SkinId.KLASSIK, SceneId.WIESE, hour = 12, month = 6)
                    }
                    ReadyOverlay(
                        bestScore = 24,
                        hint = stringResource(Res.string.ready_hint),
                        dailyStreak = 4,
                        goal = Goal(
                            skin = SkinId.LAVA,
                            scene = null,
                            axis = GoalAxis.BEST_SCORE,
                            current = 24,
                            target = 30
                        ),
                        onDaily = {},
                        onSkins = {},
                        onStats = {},
                        onSettings = {},
                        collectionHasNew = true,
                        missionsOpen = 2,
                        banner = {
                            NewWorldsBanner(listOf(SceneId.WUESTE, SceneId.MEER, SceneId.BERG)) {}
                        }
                    )
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "ready-banner-pt-largefont.png"))
                }
                val recordNode = s.findText("RECORDE") ?: error("Rekord-Zeile fehlt in ${s.labels()}")
                val bannerNode = s.findText("NOVOS MUNDOS") ?: error("Banner fehlt in ${s.labels()}")
                assertTrue(
                    recordNode.boundsInRoot.left >= -1f && recordNode.boundsInRoot.right <= width + 1f &&
                        recordNode.boundsInRoot.bottom <= ringTop,
                    "Rekord kollidiert mit Ring (ringTop=$ringTop, width=$width): ${recordNode.boundsInRoot}"
                )
                assertTrue(
                    bannerNode.boundsInRoot.left >= -1f && bannerNode.boundsInRoot.right <= width + 1f &&
                        bannerNode.boundsInRoot.bottom <= ringTop - 16f,
                    "NewWorldsBanner kollidiert mit Ring (ringTop=$ringTop, width=$width): ${bannerNode.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun nochNichtBleibtBeiGrosserSchriftImRing() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("pt-BR"))
            val readyGame = TimingGame(Random(SEED))
            // Sicherstellen, dass der Tap außerhalb der grünen Zone liegt.
            var safety = 0
            while (readyGame.isInZone && safety++ < 200) {
                readyGame.update(1f / 60f)
            }
            assertTrue(!readyGame.isInZone, "Startpunkt sollte außerhalb der Zone liegen")
            assertEquals(22f, clampedNotYetFontSizeSp(1.0f), 1e-4f)
            assertEquals(22f * 1.2f / 1.5f, clampedNotYetFontSizeSp(1.5f), 1e-4f)
            assertEquals(22f * 1.2f / 2.0f, clampedNotYetFontSizeSp(2.0f), 1e-4f)

            val store = GameStore(FakeKeyValueStore())
            val ring = ringGeometry(Size(width.toFloat(), height.toFloat()))
            var measuredWidthPx = -1f
            ProbeScene(width, height, density, fontScale = 1.5f) {
                val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                val text = stringResource(Res.string.start_not_yet)
                val style = ScoreShadowStyle.copy(
                    fontSize = androidx.compose.ui.unit.TextUnit(
                        clampedNotYetFontSizeSp(1.5f),
                        androidx.compose.ui.unit.TextUnitType.Sp
                    )
                )
                measuredWidthPx = measurer.measure(text, style).size.width.toFloat()
                GameScreen(
                    store = store,
                    sounds = NoSounds(),
                    feedback = CountingFeedback(),
                    hooks = PlatformHooks(),
                    game = readyGame,
                    runSeed = SEED
                )
            }.use { s ->
                var safetyTap = 0
                while (readyGame.isInZone && safetyTap++ < 200) {
                    s.step(0.05)
                }
                s.tapAt(Offset(ring.cx, ring.cy))
                s.step(0.05)
                assertTrue(readyGame.phase == GamePhase.READY, "Fehltap in READY darf Lauf nicht starten")
                assertTrue(
                    measuredWidthPx in 1f..(ring.radius * 2f),
                    "NOCH NICHT überragt den Ring: width=$measuredWidthPx, diameter=${ring.radius * 2f}"
                )
                if (shotDir != null) {
                    s.save(File(shotDir, "ready-notyet-pt-largefont.png"))
                }
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun kartenUndScoreHudPassenAufSchmalenBildschirm() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val narrowW = 540
        val narrowH = 1200
        val narrowDensity = 2f
        val minLeft = 12f * narrowDensity - 1f
        val maxRight = narrowW - 12f * narrowDensity + 1f

        ProbeScene(narrowW, narrowH, narrowDensity, fontScale = 1.2f) {
            PromptCard(
                title = "STATISTIK HELFEN?",
                text = "DARF DOTTIE ANONYME SPIELDATEN SENDEN, UM DAS TIMING UND DIE TWISTS ZU VERBESSERN?",
                fine = "KEINE WERBE-ID. JEDERZEIT IN DEN EINSTELLUNGEN ABSCHALTBAR.",
                yes = "JA, HELFEN",
                onYes = {},
                no = "NEIN, DANKE",
                onNo = {},
                onClose = {}
            )
        }.use { s ->
            s.step(0.1)
            if (shotDir != null) {
                s.save(File(shotDir, "prompt-card-narrow.png"))
            }
            val yes = s.find("JA, HELFEN") ?: error("JA, HELFEN fehlt in ${s.labels()}")
            val no = s.find("NEIN, DANKE") ?: error("NEIN, DANKE fehlt in ${s.labels()}")
            assertTrue(
                yes.boundsInRoot.left >= minLeft && yes.boundsInRoot.right <= maxRight,
                "JA-Knopf überragt schmale Karte: ${yes.boundsInRoot}"
            )
            assertTrue(
                no.boundsInRoot.left >= minLeft && no.boundsInRoot.right <= maxRight,
                "NEIN-Knopf überragt schmale Karte: ${no.boundsInRoot}"
            )
        }

        ProbeScene(narrowW, narrowH, narrowDensity, fontScale = 1.2f) {
            DailyIntroCard(onStart = {}, onClose = {})
        }.use { s ->
            s.step(0.1)
            if (shotDir != null) {
                s.save(File(shotDir, "daily-intro-narrow.png"))
            }
            val start = s.find("START") ?: error("START fehlt in ${s.labels()}")
            assertTrue(
                start.boundsInRoot.left >= minLeft && start.boundsInRoot.right <= maxRight,
                "START-Knopf überragt schmale Karte: ${start.boundsInRoot}"
            )
        }

        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("pt-BR"))
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = 1.2f) {
                Box(modifier = Modifier.background(Color(0xFF4EC0CA))) {
                    ScoreHud(score = 124, daily = true, banner = "RECORDE BATIDO!")
                }
            }.use { s ->
                s.step(0.2)
                if (shotDir != null) {
                    s.save(File(shotDir, "scorehud-narrow.png"))
                }
                val dailyNode = s.findText("DIÁRIO") ?: error("DIÁRIO fehlt in ${s.labels()}")
                val scoreNode = s.findText("124") ?: error("124 fehlt in ${s.labels()}")
                assertTrue(
                    dailyNode.boundsInRoot.right <= scoreNode.boundsInRoot.left,
                    "DIÁRIO (${dailyNode.boundsInRoot}) berührt Score 124 (${scoreNode.boundsInRoot})"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun menueWechseltSofortInReadyUndOffenesOverlaySchlucktSpielTaps() {
        val store = GameStore(FakeKeyValueStore())
        val game = TimingGame(Random(SEED))
        val ring = ringGeometry(Size(width.toFloat(), height.toFloat()))
        ProbeScene(width, height, density) {
            GameScreen(
                store = store,
                sounds = NoSounds(),
                feedback = CountingFeedback(),
                hooks = PlatformHooks(),
                game = game,
                runSeed = SEED
            )
        }.use { s ->
            s.step(0.1)
            var guard = 0
            while (!game.isInZone && guard++ < 200) {
                s.step(0.05)
            }
            assertTrue(game.isInZone, "Vogel sollte in der Zone stehen")

            val settingsBtn = s.find("EINSTELLUNGEN") ?: s.find("SETTINGS")
                ?: error("Einstellungen-Knopf fehlt in ${s.labels()}")
            s.tapAt(settingsBtn.boundsInRoot.center)
            s.step(0.05)
            assertTrue(s.findText("HILFE") != null || s.findText("HELP") != null, "Einstellungen nicht geöffnet")

            // Tap in die Ringmitte darf hinter offenem Overlay keinen Lauf starten.
            s.tapAt(Offset(ring.cx, ring.cy))
            s.step(0.05)
            assertEquals(GamePhase.READY, game.phase, "Tap hinter Overlay startete Spiel")

            // Overlay schließen, falls es noch offen ist.
            (s.find("SCHLIESSEN") ?: s.find("CLOSE"))?.let { close ->
                s.tapAt(close.boundsInRoot.center)
                s.step(0.05)
            }

            guard = 0
            while (!game.isInZone && guard++ < 200) {
                s.step(0.05)
            }
            s.tapAt(Offset(ring.cx, ring.cy))
            s.step(0.05)
            assertEquals(GamePhase.RUNNING, game.phase, "Tap im Grün startete keinen Lauf")

            guard = 0
            while (game.isInZone && guard++ < 200) {
                s.step(0.05)
            }
            s.tapAt(Offset(ring.cx, ring.cy))
            guard = 0
            while ((game.phase != GamePhase.OVER || game.elapsed < GAME_OVER_BAR_LOCK_SECONDS + 0.1f) && guard++ < 200) {
                s.step(0.05)
            }
            assertEquals(GamePhase.OVER, game.phase, "Spiel erreichte OVER nicht")

            val menuBtn = s.find("MENÜ") ?: s.find("MENU")
                ?: error("MENÜ-Knopf fehlt in ${s.labels()}")
            s.tapAt(menuBtn.boundsInRoot.center)
            s.step(0.0)
            assertEquals(GamePhase.READY, game.phase, "MENÜ wechselte nicht sofort in READY")
            assertTrue(s.findText("DOTTIE.") != null, "DOTTIE.-Titel fehlt direkt nach MENÜ: ${s.labels()}")
        }
    }

    @Test
    fun tasterUndOverlaysPassenAufSchmalenBildschirm() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val narrowW = 540
        val narrowH = 1200
        val narrowDensity = 2f
        val narrowFontScale = 1.2f
        val prevLocale = Locale.getDefault()
        try {
            val labelsToCheck = listOf(
                "SAMMLUNG",
                "STATISTIK",
                "COLLECTION",
                "ESTADÍSTICAS",
                "ESTATÍSTICAS",
                "COMPARTILHAR",
                "DU JOUR : OUI",
                "DIÁRIO: SIM"
            )
            val measuredWidths = LinkedHashMap<String, Float>()
            val tasterInnerWidthPx = 78f * narrowDensity
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = narrowFontScale) {
                val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                val baseStyle = androidx.compose.material3.LocalTextStyle.current
                labelsToCheck.forEach { label ->
                    val style = baseStyle.copy(
                        fontFamily = de.robinrehbein.punkt.ui.theme.Bytesized,
                        fontSize = tasterLabelFontSize(
                            maxWidth = androidx.compose.ui.unit.Dp(78f),
                            text = label,
                            fontScale = narrowFontScale
                        )
                    )
                    measuredWidths[label] = measurer.measure(label, style, maxLines = 1, softWrap = false).size.width.toFloat()
                }
            }.use { s ->
                s.step(0.1)
            }
            for ((label, measuredWidth) in measuredWidths) {
                assertTrue(
                    measuredWidth <= tasterInnerWidthPx + 0.5f,
                    "Taster-Label '$label' überragt 78dp: width=$measuredWidth px > $tasterInnerWidthPx px"
                )
            }

            Locale.setDefault(Locale.FRANCE)
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = narrowFontScale) {
                Box(modifier = Modifier.background(Color(0xFF4EC0CA))) {
                    ReadyOverlay(
                        bestScore = 24,
                        hint = stringResource(Res.string.ready_hint),
                        dailyStreak = 5,
                        goal = null,
                        onDaily = {},
                        onSkins = {},
                        onStats = {},
                        onSettings = {},
                        dailyArmed = true,
                        collectionHasNew = true,
                        missionsOpen = 2
                    )
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "ready-taster-narrow-fr.png"))
                }
                assertTrue(s.clickables().size >= 4, "Taster/Knöpfe fehlen für fr-FR: ${s.labels()}")
                for ((label, _, node) in s.clickables()) {
                    assertTrue(
                        node.boundsInRoot.left >= -1f && node.boundsInRoot.right <= narrowW + 1f,
                        "Element außerhalb (fr-FR, $label): ${node.boundsInRoot}"
                    )
                }
            }

            Locale.setDefault(Locale.forLanguageTag("pt-BR"))
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = narrowFontScale) {
                Box(modifier = Modifier.background(Color(0xFF4EC0CA))) {
                    ReadyOverlay(
                        bestScore = 24,
                        hint = stringResource(Res.string.ready_hint),
                        dailyStreak = 5,
                        goal = null,
                        onDaily = {},
                        onSkins = {},
                        onStats = {},
                        onSettings = {},
                        dailyArmed = true,
                        collectionHasNew = true,
                        missionsOpen = 2
                    )
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "ready-taster-narrow-pt.png"))
                }
                assertTrue(s.clickables().size >= 4, "Taster/Knöpfe fehlen für pt-BR: ${s.labels()}")
                for ((label, _, node) in s.clickables()) {
                    assertTrue(
                        node.boundsInRoot.left >= -1f && node.boundsInRoot.right <= narrowW + 1f,
                        "Element außerhalb (pt-BR, $label): ${node.boundsInRoot}"
                    )
                }
            }

            Locale.setDefault(Locale.GERMANY)
            val stats = SkinStats(
                bestScore = 45,
                bestPerfectStreak = 8,
                bestDailyStreak = 5,
                runCount = 130,
                totalScore = 1_800,
                daysPlayed = 14,
                monthsPlayed = 3,
                missionsDone = 12
            )
            val goals = Progress.nextGoals(stats = stats, month = 6, seasonDays = 0)
            val missionDay = MissionDay(epochDay = 20_600L, tier = 1, progress = listOf(1, 0, 2))
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = narrowFontScale) {
                StatsOverlay(
                    stats = stats,
                    goals = goals,
                    onClose = {},
                    leaderboardAvailable = true,
                    missionDay = missionDay,
                    jokers = 1
                )
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "stats-narrow-de.png"))
                }
                val title = s.findText("STATISTIK") ?: error("STATISTIK-Titel fehlt in ${s.labels()}")
                val close = s.find("SCHLIESSEN") ?: error("SCHLIESSEN fehlt in ${s.labels()}")
                assertTrue(
                    title.boundsInRoot.right <= close.boundsInRoot.left - 4f ||
                        title.boundsInRoot.top >= close.boundsInRoot.bottom + 4f,
                    "Statistik-Titel kollidiert mit Schließen-Knopf: title=${title.boundsInRoot}, close=${close.boundsInRoot}"
                )
                assertTrue(
                    title.boundsInRoot.left >= -1f && title.boundsInRoot.right <= narrowW + 1f,
                    "Statistik-Titel außerhalb: ${title.boundsInRoot}"
                )
            }

            Locale.setDefault(Locale.forLanguageTag("pt-BR"))
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = narrowFontScale) {
                HelpOverlay(onClose = {})
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "help-narrow-pt.png"))
                }
                val title = s.findText("COMO JOGAR") ?: error("COMO JOGAR fehlt in ${s.labels()}")
                val twists = s.findText("AS REVIRAVOLTAS") ?: error("AS REVIRAVOLTAS fehlt in ${s.labels()}")
                val close = s.find("FECHAR") ?: error("FECHAR fehlt in ${s.labels()}")
                assertTrue(
                    title.boundsInRoot.right <= close.boundsInRoot.left - 4f ||
                        title.boundsInRoot.top >= close.boundsInRoot.bottom + 4f,
                    "Hilfe-Titel kollidiert mit Schließen-Knopf: title=${title.boundsInRoot}, close=${close.boundsInRoot}"
                )
                assertTrue(
                    twists.boundsInRoot.left >= 0f && twists.boundsInRoot.right <= narrowW + 1f,
                    "AS REVIRAVOLTAS überragt Viewport: ${twists.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun todesursacheUndGameOverPassenAufSchmalenBildschirm() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val narrowW = 540
        val narrowH = 1200
        val narrowDensity = 2f
        val narrowFontScale = 1.5f
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("pt-BR"))
            val game = TimingGame(Random(SEED))
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = narrowFontScale) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawTimingWorld(game, FxState(), SkinId.KLASSIK, SceneId.WIESE, hour = 12, month = 6)
                    }
                    DeathCauseLabel(
                        cause = DeathCause.LATE,
                        bombLesson = false,
                        margin = "POR POUCO! 0,03 S"
                    )
                }
            }.use { s ->
                s.step(0.2)
                if (shotDir != null) {
                    s.save(File(shotDir, "death-cause-narrow-pt.png"))
                }
                val label = s.findText("TARDE DEMAIS") ?: error("TARDE DEMAIS fehlt in ${s.labels()}")
                val margin = s.findText("POR POUCO! 0,03 S") ?: error("Abstand fehlt in ${s.labels()}")
                assertTrue(
                    label.boundsInRoot.height < 64f * narrowDensity,
                    "TARDE DEMAIS umgebrochen: ${label.boundsInRoot}"
                )
                assertTrue(
                    label.boundsInRoot.left >= 0f && label.boundsInRoot.right <= narrowW + 1f,
                    "TARDE DEMAIS außerhalb: ${label.boundsInRoot}"
                )
                assertTrue(
                    margin.boundsInRoot.bottom <= narrowH - 12f * narrowDensity,
                    "Abstand zu weit unten: ${margin.boundsInRoot}"
                )
            }

            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = narrowFontScale) {
                Box(modifier = Modifier.fillMaxSize().background(Color(0xFF4EC0CA))) {
                    GameOverOverlay(
                        score = 18,
                        bestScore = 24,
                        isNewRecord = false,
                        taunt = "QUASE!",
                        daily = false,
                        dailyBest = 0,
                        dailyStreak = 0,
                        skinUnlocked = false,
                        newMedal = false,
                        newTwist = Twist.TEMPO,
                        goal = null,
                        onShare = {},
                        onMenu = {},
                        cause = {
                            DeathCauseSmall(cause = DeathCause.LATE, margin = "POR POUCO! 0,03 S")
                        }
                    )
                }
            }.use { s ->
                s.step(1.2)
                if (shotDir != null) {
                    s.save(File(shotDir, "gameover-narrow-pt.png"))
                }
                val title = s.findText("GAME OVER") ?: error("GAME OVER fehlt in ${s.labels()}")
                val share = s.find("COMPARTILHAR") ?: error("COMPARTILHAR fehlt in ${s.labels()}")
                val menu = s.find("MENU") ?: error("MENU fehlt in ${s.labels()}")
                assertTrue(
                    title.boundsInRoot.height < 76f * narrowDensity,
                    "GAME OVER umgebrochen: ${title.boundsInRoot}"
                )
                assertTrue(
                    title.boundsInRoot.left >= 0f && title.boundsInRoot.right <= narrowW + 1f,
                    "GAME OVER außerhalb: ${title.boundsInRoot}"
                )
                assertTrue(
                    share.boundsInRoot.left >= -1f && share.boundsInRoot.right <= narrowW + 1f &&
                        menu.boundsInRoot.left >= -1f && menu.boundsInRoot.right <= narrowW + 1f,
                    "Game-Over-Leiste außerhalb: share=${share.boundsInRoot}, menu=${menu.boundsInRoot}"
                )
                val retry = s.findText("TOQUE = TENTAR DE NOVO") ?: error("Retry fehlt in ${s.labels()}")
                assertTrue(
                    retry.boundsInRoot.left >= 0f && retry.boundsInRoot.right <= narrowW + 1f,
                    "Retry außerhalb: ${retry.boundsInRoot}"
                )
                assertTrue(
                    retry.boundsInRoot.height < 36f * narrowDensity,
                    "Retry umgebrochen: ${retry.boundsInRoot}"
                )
                val twistNode = s.findText("NOVO AQUI: RITMO") ?: error("Twist-Schild fehlt in ${s.labels()}")
                val twistText = twistNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(
                    '\n' in twistText && !twistText.substringBefore('\n').trimEnd().endsWith("—"),
                    "Twist-Schild hat verwaisten Gedankenstrich: '$twistText'"
                )
                assertTrue(
                    twistNode.boundsInRoot.left >= 0f && twistNode.boundsInRoot.right <= narrowW + 1f,
                    "Twist-Schild außerhalb: ${twistNode.boundsInRoot}"
                )
                assertTrue(
                    twistNode.boundsInRoot.height < 42f * narrowDensity,
                    "Twist-Schild über 2 Zeilen: ${twistNode.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun sammlungZiehtFortschrittBeiLaufendemSyncNach() {
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            val store = GameStore(FakeKeyValueStore())
            store.submitRun(0, 20_000L, 6, 2026)
            store.submitRun(0, 20_000L, 6, 2026)
            ProbeScene(width, height, density) {
                GameScreen(
                    store = store,
                    sounds = NoSounds(),
                    feedback = CountingFeedback(),
                    hooks = PlatformHooks(),
                    game = TimingGame(Random(SEED)),
                    runSeed = SEED
                )
            }.use { s ->
                s.step(0.1)
                val sammlung = s.find("SAMMLUNG") ?: error("SAMMLUNG fehlt in ${s.labels()}")
                s.tapAt(sammlung.boundsInRoot.center)
                s.step(0.1)

                val matcha = s.find("MATCHA") ?: s.findText("MATCHA")
                    ?: error("MATCHA fehlt in ${s.labels()}")
                s.tapAt(matcha.boundsInRoot.center)
                s.step(0.1)
                assertTrue(
                    s.findText("2/5 LÄUFE") != null,
                    "Erwartet 2/5 LÄUFE vor Sync, gefunden: ${s.labels()}"
                )

                store.applySync(store.syncState().copy(runCount = 3))
                s.step(0.1)
                assertTrue(
                    s.findText("3/5 LÄUFE") != null,
                    "Erwartet 3/5 LÄUFE nach Sync, gefunden: ${s.labels()}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun bannerUndFragekartePassenAufSchmalenBildschirm() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val narrowW = 540
        val narrowH = 1200
        val narrowDensity = 2f
        val narrowFontScale = 1.2f
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("es-ES"))
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = narrowFontScale) {
                PromptCard(
                    title = stringResource(Res.string.reminder_ask_title),
                    text = stringResource(Res.string.reminder_ask_text),
                    fine = null,
                    yes = stringResource(Res.string.reminder_ask_yes),
                    onYes = {},
                    no = stringResource(Res.string.reminder_ask_no),
                    onNo = {},
                    onClose = {}
                )
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "prompt-narrow-es.png"))
                }
                val title = s.findText("¿RECORDATORIO?")
                    ?: error("¿RECORDATORIO? fehlt in ${s.labels()}")
                assertTrue(
                    title.boundsInRoot.height < 48f * narrowDensity,
                    "¿RECORDATORIO? umgebrochen: ${title.boundsInRoot}"
                )
                assertTrue(
                    title.boundsInRoot.left >= 0f && title.boundsInRoot.right <= narrowW + 1f,
                    "¿RECORDATORIO? außerhalb: ${title.boundsInRoot}"
                )
            }

            val frBanner = "SAUVER TA SÉRIE DE 12 JOURS ?"
            var measuredBannerWidth = 0f
            val bannerAvailablePx = 214f * narrowDensity
            Locale.setDefault(Locale.FRANCE)
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = narrowFontScale) {
                val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                val baseStyle = androidx.compose.material3.LocalTextStyle.current
                val style = baseStyle.copy(
                    fontFamily = de.robinrehbein.punkt.ui.theme.Bytesized,
                    fontSize = singleLineFitSize(
                        availableWidth = androidx.compose.ui.unit.Dp(214f),
                        text = frBanner,
                        fontScale = narrowFontScale,
                        baseSp = 13f,
                        minSp = 9f,
                        maxFontScale = 1.15f
                    )
                )
                measuredBannerWidth = measurer.measure(frBanner, style, maxLines = 1, softWrap = false).size.width.toFloat()
                Box(modifier = Modifier.background(Color(0xFF4EC0CA))) {
                    ReadyOverlay(
                        bestScore = 24,
                        hint = stringResource(Res.string.ready_hint),
                        dailyStreak = 12,
                        goal = null,
                        onDaily = {},
                        onSkins = {},
                        onStats = {},
                        onSettings = {},
                        banner = {
                            AttentionBanner(text = frBanner, onClick = {})
                        }
                    )
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "attention-banner-narrow-fr.png"))
                }
                val bannerNode = s.findText(frBanner) ?: error("Banner fehlt in ${s.labels()}")
                assertTrue(
                    bannerNode.boundsInRoot.height < 40f * narrowDensity,
                    "Banner umgebrochen: ${bannerNode.boundsInRoot}"
                )
                assertTrue(
                    bannerNode.boundsInRoot.left >= 0f && bannerNode.boundsInRoot.right <= narrowW + 1f,
                    "Banner außerhalb: ${bannerNode.boundsInRoot}"
                )
            }
            assertTrue(
                measuredBannerWidth <= bannerAvailablePx + 0.5f,
                "FR-Banner überragt 214dp: width=$measuredBannerWidth px > $bannerAvailablePx px"
            )
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun sammlungReiterPassenAufSchmalenBildschirm() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val narrowW = 540
        val narrowH = 1200
        val narrowDensity = 2f
        val narrowFontScale = 1.2f
        val prevLocale = Locale.getDefault()
        try {
            val labels = listOf("PÁSSARO", "MOLDURA", "OISEAU", "SONIDO", "RAHMEN")
            val measured = LinkedHashMap<String, Float>()
            val availablePx = 40f * narrowDensity
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = narrowFontScale) {
                val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                val baseStyle = androidx.compose.material3.LocalTextStyle.current
                labels.forEach { label ->
                    val style = baseStyle.copy(
                        fontFamily = de.robinrehbein.punkt.ui.theme.Bytesized,
                        fontSize = collectionTabLabelSize(
                            tabWidth = androidx.compose.ui.unit.Dp(57f),
                            label = label,
                            hasNew = true,
                            fontScale = narrowFontScale
                        )
                    )
                    measured[label] = measurer.measure(label, style, maxLines = 1, softWrap = false).size.width.toFloat()
                }
            }.use { s ->
                s.step(0.1)
            }
            for ((label, widthPx) in measured) {
                assertTrue(
                    widthPx <= availablePx + 0.5f,
                    "Reiter '$label' überragt 40dp: width=$widthPx px > $availablePx px"
                )
            }

            Locale.setDefault(Locale.forLanguageTag("pt-BR"))
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = narrowFontScale) {
                CollectionOverlay(
                    stats = SkinStats(bestScore = 10, bestPerfectStreak = 0, bestDailyStreak = 0, runCount = 2),
                    selected = SkinId.KLASSIK,
                    onSelect = {},
                    selectedScene = SceneId.WIESE,
                    onSelectScene = {},
                    selectedSound = SoundSetId.KLASSIK,
                    onSelectSound = {},
                    onPreviewSound = {},
                    selectedCardFrame = null,
                    onSelectCardFrame = {},
                    onClose = {},
                    newKeys = setOf("SKIN:MINZE", "FRAME:KASKADE")
                )
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "collection-narrow-pt.png"))
                }
                val passaro = s.findText("PÁSSARO") ?: error("PÁSSARO fehlt in ${s.labels()}")
                val moldura = s.findText("MOLDURA") ?: error("MOLDURA fehlt in ${s.labels()}")
                assertTrue(
                    passaro.boundsInRoot.left >= 0f && passaro.boundsInRoot.right <= narrowW + 1f,
                    "PÁSSARO außerhalb: ${passaro.boundsInRoot}"
                )
                assertTrue(
                    moldura.boundsInRoot.left >= 0f && moldura.boundsInRoot.right <= narrowW + 1f,
                    "MOLDURA außerhalb: ${moldura.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun scoreHudBannerUndHinweisBleibenUeberDemRingAufSchmalenBildschirm() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val narrowW = 540
        val tallH = 1440
        val shortH = 1200
        val narrowDensity = 2f
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("pt-BR"))
            val tallGame = TimingGame(Random(SEED))
            val tallRing = ringGeometry(Size(narrowW.toFloat(), tallH.toFloat()))
            ProbeScene(narrowW, tallH, narrowDensity, fontScale = 1.2f) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawTimingWorld(tallGame, FxState(), SkinId.KLASSIK, SceneId.WIESE, hour = 12, month = 6)
                    }
                    ScoreHud(
                        score = 42,
                        banner = "RECORDE BATIDO!",
                        perfect = true
                    )
                }
            }.use { s ->
                s.step(0.3)
                if (shotDir != null) {
                    s.save(File(shotDir, "scorehud-narrow-pt.png"))
                }
                val bannerNode = s.findText("RECORDE BATIDO!")
                    ?: error("RECORDE BATIDO! fehlt in ${s.labels()}")
                assertTrue(
                    bannerNode.boundsInRoot.height < 48f * narrowDensity,
                    "Banner umgebrochen: ${bannerNode.boundsInRoot}"
                )
                assertTrue(
                    bannerNode.boundsInRoot.left >= 0f && bannerNode.boundsInRoot.right <= narrowW + 1f,
                    "Banner außerhalb: ${bannerNode.boundsInRoot}"
                )
                assertTrue(
                    bannerNode.boundsInRoot.bottom <= tallRing.cy - tallRing.radius,
                    "Banner ragt in den Ring: ${bannerNode.boundsInRoot}, ringTop=${tallRing.cy - tallRing.radius}"
                )
            }

            val shortGame = TimingGame(Random(SEED))
            val shortRing = ringGeometry(Size(narrowW.toFloat(), shortH.toFloat()))
            ProbeScene(narrowW, shortH, narrowDensity, fontScale = 1.5f) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawTimingWorld(shortGame, FxState(), SkinId.KLASSIK, SceneId.WIESE, hour = 12, month = 6)
                    }
                    ScoreHud(
                        score = 19,
                        recordHint = "FALTAM 3 PARA O RECORDE"
                    )
                }
            }.use { s ->
                s.step(0.3)
                if (shotDir != null) {
                    s.save(File(shotDir, "scorehud-hint-narrow-pt.png"))
                }
                val hintNode = s.findText("FALTAM 3 PARA O RECORDE")
                    ?: error("Rekord-Hinweis fehlt in ${s.labels()}")
                assertTrue(
                    hintNode.boundsInRoot.height < 32f * narrowDensity,
                    "Hinweis umgebrochen: ${hintNode.boundsInRoot}"
                )
                assertTrue(
                    hintNode.boundsInRoot.left >= 0f && hintNode.boundsInRoot.right <= narrowW + 1f,
                    "Hinweis außerhalb: ${hintNode.boundsInRoot}"
                )
                assertTrue(
                    hintNode.boundsInRoot.bottom <= shortRing.cy - shortRing.radius,
                    "Hinweis ragt in den Ring: ${hintNode.boundsInRoot}, ringTop=${shortRing.cy - shortRing.radius}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun einstellungenUndTagespassPassenAufSchmalenBildschirm() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val narrowW = 540
        val narrowH = 1200
        val narrowDensity = 2f
        val narrowFontScale = 1.2f
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("pt-BR"))
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = narrowFontScale) {
                SettingsOverlay(
                    soundOn = true,
                    onToggleSound = {},
                    reminderOn = false,
                    onToggleReminder = {},
                    onHelp = {},
                    onClose = {},
                    reminderSupported = true,
                    analyticsSupported = true,
                    analyticsOn = false,
                    onToggleAnalytics = {}
                )
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "settings-narrow-pt.png"))
                }
                val analytics = s.findText("COMPARTILHAR DADOS")
                    ?: error("COMPARTILHAR DADOS fehlt in ${s.labels()}")
                assertTrue(
                    analytics.boundsInRoot.left >= 0f && analytics.boundsInRoot.right <= narrowW + 1f,
                    "COMPARTILHAR DADOS außerhalb: ${analytics.boundsInRoot}"
                )
                assertTrue(
                    analytics.boundsInRoot.height < 56f * narrowDensity,
                    "COMPARTILHAR DADOS zu hoch: ${analytics.boundsInRoot}"
                )
            }

            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = narrowFontScale) {
                CollectionOverlay(
                    stats = SkinStats(bestScore = 5, bestPerfectStreak = 0, bestDailyStreak = 0, runCount = 2),
                    selected = SkinId.KLASSIK,
                    onSelect = {},
                    selectedScene = SceneId.WIESE,
                    onSelectScene = {},
                    selectedSound = SoundSetId.KLASSIK,
                    onSelectSound = {},
                    onPreviewSound = {},
                    selectedCardFrame = null,
                    onSelectCardFrame = {},
                    onClose = {},
                    initialTab = CollectionTab.WELT,
                    adOfferReady = true
                )
            }.use { s ->
                s.step(0.1)
                val desert = s.find("DESERTO") ?: s.findText("DESERTO")
                    ?: error("DESERTO fehlt in ${s.labels()}")
                s.tapAt(desert.boundsInRoot.center)
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "collection-offer-narrow-pt.png"))
                }
                val offer = s.findText("TESTAR MUNDO HOJE (ANÚNCIO)")
                    ?: error("TESTAR MUNDO HOJE (ANÚNCIO) fehlt in ${s.labels()}")
                assertTrue(
                    offer.boundsInRoot.height < 28f * narrowDensity,
                    "Tagespass-Knopf umgebrochen: ${offer.boundsInRoot}"
                )
                assertTrue(
                    offer.boundsInRoot.left >= 0f && offer.boundsInRoot.right <= narrowW + 1f,
                    "Tagespass-Knopf außerhalb: ${offer.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun sammlungFortschrittVorschauUndBlindPopPassenAufSchmalenBildschirm() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val narrowW = 540
        val narrowH = 1200
        val narrowDensity = 2f
        val prevLocale = Locale.getDefault()
        try {
            val ptProgress = "2/100 PARTIDAS"
            val frPreview = "APERÇU · VERROUILLÉ"
            val progressLayout = collectionProgressLayout(
                availableWidth = androidx.compose.ui.unit.Dp(222f),
                progressText = ptProgress,
                fontScale = 1.2f
            )
            var measuredProgressWidth = 0f
            var measuredPreviewWidth = 0f
            val progressAvailablePx = (222f - progressLayout.barWidth.value - 8f) * narrowDensity
            val previewAvailablePx = 166f * narrowDensity
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = 1.2f) {
                val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                val baseStyle = androidx.compose.material3.LocalTextStyle.current
                val progressStyle = baseStyle.copy(
                    fontFamily = de.robinrehbein.punkt.ui.theme.Bytesized,
                    fontSize = progressLayout.fontSize
                )
                measuredProgressWidth = measurer.measure(ptProgress, progressStyle, maxLines = 1, softWrap = false).size.width.toFloat()
                val previewStyle = baseStyle.copy(
                    fontFamily = de.robinrehbein.punkt.ui.theme.Bytesized,
                    fontSize = singleLineFitSize(
                        availableWidth = androidx.compose.ui.unit.Dp(166f),
                        text = frPreview,
                        fontScale = 1.2f,
                        baseSp = 14f,
                        minSp = 9f,
                        maxFontScale = 1.2f
                    )
                )
                measuredPreviewWidth = measurer.measure(frPreview, previewStyle, maxLines = 1, softWrap = false).size.width.toFloat()
            }.use { s ->
                s.step(0.1)
            }
            assertTrue(
                measuredProgressWidth <= progressAvailablePx + 0.5f,
                "Fortschritt '$ptProgress' überragt ${progressAvailablePx}px: width=$measuredProgressWidth px"
            )
            assertTrue(
                measuredPreviewWidth <= previewAvailablePx + 0.5f,
                "Vorschau '$frPreview' überragt ${previewAvailablePx}px: width=$measuredPreviewWidth px"
            )

            Locale.setDefault(Locale.forLanguageTag("pt-BR"))
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = 1.2f) {
                CollectionOverlay(
                    stats = SkinStats(bestScore = 5, bestPerfectStreak = 0, bestDailyStreak = 0, runCount = 2),
                    selected = SkinId.KLASSIK,
                    onSelect = {},
                    selectedScene = SceneId.WIESE,
                    onSelectScene = {},
                    selectedSound = SoundSetId.KLASSIK,
                    onSelectSound = {},
                    onPreviewSound = {},
                    selectedCardFrame = null,
                    onSelectCardFrame = {},
                    onClose = {},
                    initialTab = CollectionTab.WELT,
                    adOfferReady = true
                )
            }.use { s ->
                s.step(0.1)
                val desert = s.find("DESERTO") ?: s.findText("DESERTO")
                    ?: error("DESERTO fehlt in ${s.labels()}")
                s.tapAt(desert.boundsInRoot.center)
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "collection-progress-narrow-pt.png"))
                }
                val progressNode = s.findText(ptProgress)
                    ?: error("$ptProgress fehlt in ${s.labels()}")
                assertTrue(
                    progressNode.boundsInRoot.left >= 0f && progressNode.boundsInRoot.right <= narrowW + 1f,
                    "$ptProgress außerhalb: ${progressNode.boundsInRoot}"
                )
            }

            Locale.setDefault(Locale.FRANCE)
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = 1.2f) {
                CollectionOverlay(
                    stats = SkinStats(bestScore = 5, bestPerfectStreak = 0, bestDailyStreak = 0, runCount = 2),
                    selected = SkinId.KLASSIK,
                    onSelect = {},
                    selectedScene = SceneId.WIESE,
                    onSelectScene = {},
                    selectedSound = SoundSetId.KLASSIK,
                    onSelectSound = {},
                    onPreviewSound = {},
                    selectedCardFrame = null,
                    onSelectCardFrame = {},
                    onClose = {},
                    initialTab = CollectionTab.RAHMEN
                )
            }.use { s ->
                s.step(0.1)
                val crown = s.find("COURONNE") ?: s.findText("COURONNE")
                    ?: error("COURONNE fehlt in ${s.labels()}")
                s.tapAt(crown.boundsInRoot.center)
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "collection-preview-narrow-fr.png"))
                }
                val previewNode = s.findText(frPreview)
                    ?: error("$frPreview fehlt in ${s.labels()}")
                assertTrue(
                    previewNode.boundsInRoot.left >= 0f && previewNode.boundsInRoot.right <= narrowW + 1f,
                    "$frPreview außerhalb: ${previewNode.boundsInRoot}"
                )
            }

            Locale.setDefault(Locale.forLanguageTag("es-ES"))
            val game = TimingGame(Random(SEED))
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = 1.5f) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawTimingWorld(game, FxState(), SkinId.KLASSIK, SceneId.WIESE, hour = 12, month = 6)
                    }
                    BlindPop(bonus = 1, angle = 0f)
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "blindpop-narrow-es.png"))
                }
                val blindNode = s.findText("¡A CIEGAS! +1")
                    ?: error("¡A CIEGAS! +1 fehlt in ${s.labels()}")
                assertTrue(
                    blindNode.boundsInRoot.height < 48f * narrowDensity,
                    "BlindPop umgebrochen: ${blindNode.boundsInRoot}"
                )
                assertTrue(
                    blindNode.boundsInRoot.left >= 0f && blindNode.boundsInRoot.right <= narrowW + 1f,
                    "BlindPop außerhalb: ${blindNode.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun gameOverKroneUndStatistikPassenAufSchmalenBildschirm() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val narrowW = 540
        val narrowH = 1200
        val narrowDensity = 2f
        val narrowFontScale = 1.2f
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("pt-BR"))
            // Eine Aufgabe steht beim Namen da; mit der dritten steht stattdessen
            // „ALLE 3“ da. Beide Zeilen müssen auf den schmalen Bildschirm passen.
            for ((alle, belohnung) in listOf(
                false to "MISSÃO CONCLUÍDA: FAÇA 30 PONTOS",
                true to "TODAS AS 3 FEITAS! +1 SALVA-SEQUÊNCIA"
            )) {
                ProbeScene(narrowW, narrowH, narrowDensity, fontScale = narrowFontScale) {
                    GameOverOverlay(
                        score = 36,
                        bestScore = 100,
                        isNewRecord = false,
                        taunt = "QUASE LÁ!",
                        daily = true,
                        dailyBest = 36,
                        dailyStreak = 5,
                        skinUnlocked = false,
                        newMedal = false,
                        newTwist = null,
                        cardFrame = CardFrame.KRONE,
                        goal = Goal(
                            skin = SkinId.STERNCHEN,
                            scene = null,
                            sound = null,
                            axis = GoalAxis.RUN_COUNT,
                            current = 42,
                            target = 100
                        ),
                        rewards = RunRewards(
                            missionsDone = listOf(Mission(MissionType.POINTS_TODAY, 30)),
                            allDone = alle,
                            jokerEarned = alle,
                            jokerUsed = false
                        ),
                        removeAdsNudge = {
                            RemoveAdsNudgeBanner(
                                text = "REMOVER ANÚNCIOS — R$ 4,99",
                                closeDescription = "FECHAR",
                                onClick = {},
                                onDismiss = {}
                            )
                        },
                        cause = {
                            DeathCauseSmall(DeathCause.LATE, margin = "QUASE! 0,03 S")
                        },
                        onMenu = {},
                        onShare = {},
                        barLocked = false,
                        restartLocked = false
                    )
                }.use { s ->
                    s.step(0.5)
                    if (shotDir != null) {
                        s.save(File(shotDir, "gameover-krone-narrow-pt.png"))
                    }
                    for (label in listOf("PONTOS", "36", "100", "MAIS 4 PARA PLATINA", "REMOVER ANÚNCIOS — R$ 4,99")) {
                        val node = s.findText(label) ?: error("'$label' fehlt in ${s.labels()}")
                        assertTrue(
                            node.boundsInRoot.left >= 0f && node.boundsInRoot.right <= narrowW + 1f,
                            "'$label' außerhalb: ${node.boundsInRoot}"
                        )
                    }
                    val causeNode = s.findText("TARDE DEMAIS") ?: error("TARDE DEMAIS fehlt in ${s.labels()}")
                    assertTrue(
                        causeNode.boundsInRoot.left >= 0f && causeNode.boundsInRoot.right <= narrowW + 1f,
                        "TARDE DEMAIS außerhalb: ${causeNode.boundsInRoot}"
                    )
                    assertTrue(
                        causeNode.boundsInRoot.height < 36f * narrowDensity,
                        "TARDE DEMAIS umgebrochen: ${causeNode.boundsInRoot}"
                    )
                    val dailyNode = s.findText("DIÁRIO") ?: error("DIÁRIO fehlt in ${s.labels()}")
                    assertTrue(
                        dailyNode.boundsInRoot.left >= 0f && dailyNode.boundsInRoot.right <= narrowW + 1f,
                        "DIÁRIO außerhalb: ${dailyNode.boundsInRoot}"
                    )
                    val dailyText = dailyNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                    assertTrue(
                        '\n' in dailyText && !dailyText.substringBefore('\n').trimEnd().endsWith("·"),
                        "DIÁRIO-Zeile hat verwaisten Trennpunkt: '$dailyText'"
                    )
                    val nudgeNode = s.findText("REMOVER ANÚNCIOS — R$ 4,99")
                        ?: error("Nudge-Text fehlt in ${s.labels()}")
                    assertTrue(
                        nudgeNode.boundsInRoot.height < 28f * narrowDensity,
                        "Nudge-Text umgebrochen: ${nudgeNode.boundsInRoot}"
                    )
                    for (reward in listOf(belohnung)) {
                        val rewardNode = s.findText(reward) ?: error("'$reward' fehlt in ${s.labels()}")
                        assertTrue(
                            rewardNode.boundsInRoot.left >= 0f && rewardNode.boundsInRoot.right <= narrowW + 1f,
                            "'$reward' außerhalb: ${rewardNode.boundsInRoot}"
                        )
                        assertTrue(
                            rewardNode.boundsInRoot.height < 28f * narrowDensity,
                            "'$reward' umgebrochen: ${rewardNode.boundsInRoot}"
                        )
                        assertTrue(
                            rewardNode.boundsInRoot.bottom <= nudgeNode.boundsInRoot.top,
                            "'$reward' abgeschnitten: reward=${rewardNode.boundsInRoot}, nudge=${nudgeNode.boundsInRoot}"
                        )
                    }
                }
            }

            Locale.setDefault(Locale.FRANCE)
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = narrowFontScale) {
                StatsOverlay(
                    stats = SkinStats(
                        bestScore = 46,
                        bestPerfectStreak = 8,
                        bestDailyStreak = 12,
                        runCount = 87,
                        totalScore = 1420,
                        daysPlayed = 19,
                        monthsPlayed = 4,
                        missionsDone = 15
                    ),
                    goals = listOf(
                        Goal(
                            skin = SkinId.STERNCHEN,
                            scene = null,
                            sound = null,
                            axis = GoalAxis.RUN_COUNT,
                            current = 87,
                            target = 100
                        )
                    ),
                    missionDay = DailyMissions.emptyDay(20_000L, tier = 1).copy(progress = listOf(2, 15, 0)),
                    jokers = 1,
                    leaderboardAvailable = true,
                    onLeaderboard = {},
                    onClose = {}
                )
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "stats-narrow-fr.png"))
                }
                for (label in listOf("STATS", "MEILLEURE SÉRIE PARFAITE", "MISSIONS RÉUSSIES")) {
                    val node = s.findText(label) ?: error("'$label' fehlt in ${s.labels()}")
                    assertTrue(
                        node.boundsInRoot.left >= 0f && node.boundsInRoot.right <= narrowW + 1f,
                        "'$label' außerhalb: ${node.boundsInRoot}"
                    )
                }
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun startZielUndTwistSchildPassenAufSchmalenBildschirm() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val narrowW = 540
        val narrowH = 1200
        val narrowDensity = 2f
        val narrowFontScale = 1.2f
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.FRANCE)
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = narrowFontScale) {
                Box(modifier = Modifier.fillMaxSize().background(Color(0xFF4EC0CA))) {
                    ReadyOverlay(
                        bestScore = 24,
                        hint = stringResource(Res.string.ready_hint),
                        dailyStreak = 12,
                        goal = Goal(
                            skin = SkinId.REGENBOGEN,
                            scene = null,
                            sound = null,
                            axis = GoalAxis.RUN_COUNT,
                            current = 42,
                            target = 100
                        ),
                        onDaily = {},
                        onSkins = {},
                        onStats = {},
                        onSettings = {},
                        banner = {
                            AttentionBanner(text = "SAUVER TA SÉRIE DE 12 JOURS ?", onClick = {})
                        }
                    )
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "ready-goal-narrow-fr.png"))
                }
                val goalNode = s.findText("PROCHAIN SKIN") ?: error("Zielzeile fehlt in ${s.labels()}")
                val goalText = goalNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(
                    '\n' in goalText && !goalText.substringBefore('\n').trimEnd().endsWith("—"),
                    "Zielzeile hat verwaisten Gedankenstrich: '$goalText'"
                )
                assertTrue("42/100" in goalText, "Fortschritt fehlt in '$goalText'")
                assertTrue(
                    goalNode.boundsInRoot.left >= 0f && goalNode.boundsInRoot.right <= narrowW + 1f,
                    "Zielzeile außerhalb: ${goalNode.boundsInRoot}"
                )
                val hintNode = s.findText("TOUCHE QUAND LE POINT EST DANS LE VERT")
                    ?: error("Hinweis fehlt in ${s.labels()}")
                assertTrue(
                    hintNode.boundsInRoot.bottom <= goalNode.boundsInRoot.top,
                    "Hinweis überlappt Zielzeile: hint=${hintNode.boundsInRoot}, goal=${goalNode.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun sammlungStatusGoennerUndEinstellungsLinksPassenAufSchmalenBildschirm() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val narrowW = 540
        val narrowH = 1200
        val narrowDensity = 2f
        val narrowFontScale = 1.2f
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("pt-BR"))
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = narrowFontScale) {
                CollectionOverlay(
                    stats = SkinStats(bestScore = 0, bestPerfectStreak = 0, bestDailyStreak = 0, runCount = 0),
                    selected = SkinId.KLASSIK,
                    onSelect = {},
                    selectedScene = SceneId.WIESE,
                    onSelectScene = {},
                    selectedSound = SoundSetId.KLASSIK,
                    onSelectSound = {},
                    onPreviewSound = {},
                    selectedCardFrame = null,
                    onSelectCardFrame = {},
                    onClose = {},
                    initialTab = CollectionTab.VOGEL,
                    adOfferReady = true
                )
            }.use { s ->
                s.step(0.1)
                val prismaTile = s.find("PRISMA") ?: s.findText("PRISMA")
                    ?: error("PRISMA fehlt in ${s.labels()}")
                s.tapAt(prismaTile.boundsInRoot.center)
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "collection-locked-narrow-pt.png"))
                }
                val lockedNode = s.findText("BLOQUEADO")
                    ?: error("Gesperrt-Hinweis fehlt in ${s.labels()}")
                val lockedText = lockedNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(
                    lockedText == "BLOQUEADO\nSEQUÊNCIA DIÁRIA: 3 DIAS" &&
                        !lockedText.substringBefore('\n').trimEnd().endsWith("·"),
                    "Gesperrt-Status hat verwaisten Trennpunkt: '$lockedText'"
                )
                assertTrue(
                    lockedNode.boundsInRoot.left >= 0f && lockedNode.boundsInRoot.right <= narrowW + 1f,
                    "Gesperrt-Status außerhalb: ${lockedNode.boundsInRoot}"
                )
                val offerNode = s.findText("TESTAR HOJE — VER ANÚNCIO")
                    ?: error("Tagespass-Knopf fehlt in ${s.labels()}")
                assertTrue(
                    offerNode.boundsInRoot.left >= 0f && offerNode.boundsInRoot.right <= narrowW + 1f,
                    "Tagespass-Knopf außerhalb: ${offerNode.boundsInRoot}"
                )
            }

            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = narrowFontScale) {
                Box(
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(de.robinrehbein.punkt.ui.world.OutlineColor)
                ) {
                    PatronOffer(
                        owned = false,
                        price = "R$ 14,90",
                        adsAlreadyRemoved = true,
                        onPatron = {}
                    )
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "collection-patron-narrow-pt.png"))
                }
                val patronNode = s.findText("PACOTE APOIADOR")
                    ?: error("Gönner-Text fehlt in ${s.labels()}")
                val patronText = patronNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(
                    !patronText.substringBefore('\n').trimEnd().endsWith("—"),
                    "Gönner-Text hat verwaisten Gedankenstrich: '$patronText'"
                )
                assertTrue(
                    patronNode.boundsInRoot.left >= 0f && patronNode.boundsInRoot.right <= narrowW + 1f,
                    "Gönner-Text außerhalb: ${patronNode.boundsInRoot}"
                )
            }

            Locale.setDefault(Locale.GERMANY)
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = narrowFontScale) {
                SettingsOverlay(
                    soundOn = true,
                    onToggleSound = {},
                    reminderOn = false,
                    onToggleReminder = {},
                    onHelp = {},
                    onClose = {},
                    removeAdsPrice = "1,99 €",
                    privacyVisible = true,
                    reminderSupported = true,
                    analyticsSupported = true,
                    analyticsOn = false,
                    onToggleAnalytics = {}
                )
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "settings-narrow-de.png"))
                }
                val removeAdsNode = s.findText("WERBUNG ENTFERNEN")
                    ?: error("Werbung-entfernen-Link fehlt in ${s.labels()}")
                val removeAdsText = removeAdsNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(
                    !removeAdsText.substringBefore('\n').trimEnd().endsWith("—"),
                    "Werbung-entfernen-Link hat verwaisten Gedankenstrich: '$removeAdsText'"
                )
                assertTrue(
                    removeAdsNode.boundsInRoot.left >= 0f && removeAdsNode.boundsInRoot.right <= narrowW + 1f,
                    "Werbung-entfernen-Link außerhalb: ${removeAdsNode.boundsInRoot}"
                )
                val privacyNode = s.findText("DATENSCHUTZ-EINSTELLUNGEN")
                    ?: error("Datenschutz-Link fehlt in ${s.labels()}")
                assertTrue(
                    privacyNode.boundsInRoot.height < 28f * narrowDensity,
                    "Datenschutz-Link umgebrochen: ${privacyNode.boundsInRoot}"
                )
                assertTrue(
                    privacyNode.boundsInRoot.left >= 0f && privacyNode.boundsInRoot.right <= narrowW + 1f,
                    "Datenschutz-Link außerhalb: ${privacyNode.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun gameOverSchlagzeileUndMissionenPassenAufSchmalenBildschirm() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val narrowW = 540
        val narrowH = 1200
        val narrowDensity = 2f
        val narrowFontScale = 1.2f
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.FRANCE)
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = narrowFontScale) {
                GameOverOverlay(
                    score = 52,
                    bestScore = 52,
                    isNewRecord = true,
                    taunt = "",
                    daily = false,
                    dailyBest = 0,
                    dailyStreak = 0,
                    skinUnlocked = false,
                    newMedal = false,
                    newTwist = null,
                    goal = Goal(
                        skin = SkinId.ZUCKERSTANGE,
                        scene = null,
                        sound = null,
                        axis = GoalAxis.TOTAL_SCORE,
                        current = 950,
                        target = 1000
                    ),
                    rewards = RunRewards(
                        // Ohne „ALLE 3“: Damit stünde die Aufgabe nicht mehr
                        // beim Namen da, und um deren Umbruch geht es hier.
                        missionsDone = listOf(Mission(MissionType.BLIND_HITS, 3)),
                        allDone = false,
                        jokerEarned = false,
                        jokerUsed = false
                    ),
                    onMenu = {},
                    onShare = {},
                    barLocked = false,
                    restartLocked = false
                )
            }.use { s ->
                s.step(0.5)
                if (shotDir != null) {
                    s.save(File(shotDir, "gameover-record-narrow-fr.png"))
                }
                val recordNode = s.findText("NOUVEAU RECORD")
                    ?: error("NOUVEAU RECORD fehlt in ${s.labels()}")
                assertTrue(
                    recordNode.boundsInRoot.height < 36f * narrowDensity,
                    "NOUVEAU RECORD umgebrochen: ${recordNode.boundsInRoot}"
                )
                assertTrue(
                    recordNode.boundsInRoot.left >= 0f && recordNode.boundsInRoot.right <= narrowW + 1f,
                    "NOUVEAU RECORD außerhalb: ${recordNode.boundsInRoot}"
                )
                val missionNode = s.findText("MISSION RÉUSSIE")
                    ?: error("MISSION RÉUSSIE fehlt in ${s.labels()}")
                val missionText = missionNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(
                    '\n' in missionText && !missionText.substringBefore('\n').trimEnd().endsWith(":"),
                    "Missionstext hat verwaisten Doppelpunkt: '$missionText'"
                )
                val goalNode = s.findText("SUCRE D'ORGE 950/1000")
                    ?: error("Ziel-Abzeichen fehlt in ${s.labels()}")
                assertTrue(
                    goalNode.boundsInRoot.height < 28f * narrowDensity,
                    "Ziel-Abzeichen umgebrochen: ${goalNode.boundsInRoot}"
                )
                assertTrue(
                    goalNode.boundsInRoot.left >= 0f && goalNode.boundsInRoot.right <= narrowW + 1f,
                    "Ziel-Abzeichen außerhalb: ${goalNode.boundsInRoot}"
                )
            }

            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = narrowFontScale) {
                GameOverOverlay(
                    score = 0,
                    bestScore = 24,
                    isNewRecord = false,
                    taunt = "L'ÉCHAUFFEMENT NE COMPTE PAS.",
                    daily = false,
                    dailyBest = 0,
                    dailyStreak = 0,
                    skinUnlocked = false,
                    newMedal = false,
                    newTwist = null,
                    goal = null,
                    onMenu = {},
                    onShare = {},
                    barLocked = false,
                    restartLocked = false
                )
            }.use { s ->
                s.step(0.5)
                if (shotDir != null) {
                    s.save(File(shotDir, "gameover-taunt-narrow-fr.png"))
                }
                val tauntNode = s.findText("L'ÉCHAUFFEMENT")
                    ?: error("Spott-Text fehlt in ${s.labels()}")
                assertTrue(
                    tauntNode.boundsInRoot.height < 68f * narrowDensity,
                    "Spott-Text zu hoch (>2 Zeilen): ${tauntNode.boundsInRoot}"
                )
                assertTrue(
                    tauntNode.boundsInRoot.left >= 0f && tauntNode.boundsInRoot.right <= narrowW + 1f,
                    "Spott-Text außerhalb: ${tauntNode.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun frageKarteHilfeTodesursacheUndNudgePassenAufSchmalenBildschirm() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val narrowW = 540
        val narrowH = 1200
        val narrowDensity = 2f
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.FRANCE)
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = 1.2f) {
                PromptCard(
                    title = stringResource(Res.string.analytics_ask_title),
                    text = stringResource(Res.string.analytics_ask_text),
                    fine = stringResource(Res.string.analytics_ask_fine),
                    yes = stringResource(Res.string.analytics_ask_yes),
                    onYes = {},
                    no = stringResource(Res.string.analytics_ask_no),
                    onNo = {},
                    onClose = {}
                )
            }.use { s ->
                s.step(0.2)
                if (shotDir != null) {
                    s.save(File(shotDir, "prompt-analytics-narrow-fr.png"))
                }
                val titleNode = s.findText("AIDER DOTTIE")
                    ?: error("AIDER DOTTIE fehlt in ${s.labels()}")
                val titleText = titleNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(titleText.contains("\u00A0?"), "Geschütztes Leerzeichen vor '?' fehlt: '$titleText'")
                assertTrue(
                    titleNode.boundsInRoot.left >= 0f && titleNode.boundsInRoot.right <= narrowW + 1f,
                    "Titel außerhalb: ${titleNode.boundsInRoot}"
                )
            }

            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = 1.2f) {
                HelpOverlay(onClose = {})
            }.use { s ->
                s.step(0.2)
                if (shotDir != null) {
                    s.save(File(shotDir, "help-narrow-fr.png"))
                }
                val line3Node = s.findText("CENTRE CLAIR")
                    ?: error("help_line3 fehlt in ${s.labels()}")
                val line3Text = line3Node.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(line3Text.contains("\u00A0:"), "Geschütztes Leerzeichen vor ':' fehlt: '$line3Text'")
                assertTrue(
                    line3Node.boundsInRoot.left >= 0f && line3Node.boundsInRoot.right <= narrowW + 1f,
                    "help_line3 außerhalb: ${line3Node.boundsInRoot}"
                )

                val line4Node = s.findText("SÉRIE PARFAITE")
                    ?: error("help_line4 fehlt in ${s.labels()}")
                val line4Text = line4Node.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(
                    line4Text.contains("\u00A0?") && line4Text.contains("\u00A0!"),
                    "Geschütztes Leerzeichen vor '?'/'!' fehlt: '$line4Text'"
                )
                assertTrue(
                    line4Node.boundsInRoot.left >= 0f && line4Node.boundsInRoot.right <= narrowW + 1f,
                    "help_line4 außerhalb: ${line4Node.boundsInRoot}"
                )

                val fakeNode = s.findText("UNE CHAÎNE DE BOMBES")
                    ?: error("twist_fake_text fehlt in ${s.labels()}")
                val fakeText = fakeNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(
                    fakeText.contains("\u00A0:") && fakeText.contains("\u00A0!"),
                    "Geschütztes Leerzeichen vor ':'/'!' fehlt: '$fakeText'"
                )
                assertTrue(
                    fakeNode.boundsInRoot.left >= 0f && fakeNode.boundsInRoot.right <= narrowW + 1f,
                    "twist_fake_text außerhalb: ${fakeNode.boundsInRoot}"
                )
            }

            val trapGame = TimingGame(Random(SEED)).apply {
                twistOverride = setOf(Twist.FAKE)
            }
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = 1.2f) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawTimingWorld(trapGame, FxState(), SkinId.KLASSIK, SceneId.WIESE, hour = 12, month = 6)
                    }
                    DeathCauseLabel(cause = DeathCause.TRAP, bombLesson = true)
                }
            }.use { s ->
                s.step(0.2)
                if (shotDir != null) {
                    s.save(File(shotDir, "death-cause-narrow-fr.png"))
                }
                val lessonNode = s.findText("BOMBE = NE JAMAIS TOUCHER")
                    ?: error("Bomben-Lektion fehlt in ${s.labels()}")
                assertTrue(
                    lessonNode.boundsInRoot.height < 28f * narrowDensity,
                    "Bomben-Lektion umgebrochen: ${lessonNode.boundsInRoot}"
                )
                assertTrue(
                    lessonNode.boundsInRoot.left >= 0f && lessonNode.boundsInRoot.right <= narrowW + 1f &&
                        lessonNode.boundsInRoot.bottom <= narrowH - 16f * narrowDensity,
                    "Bomben-Lektion außerhalb: ${lessonNode.boundsInRoot}"
                )
            }

            Locale.setDefault(Locale.GERMANY)
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = 1.5f) {
                Box(modifier = Modifier.fillMaxSize().background(Color(0xFF4EC0CA))) {
                    GameOverOverlay(
                        score = 18,
                        bestScore = 25,
                        isNewRecord = false,
                        taunt = "FAST!",
                        daily = false,
                        dailyBest = 0,
                        dailyStreak = 0,
                        skinUnlocked = false,
                        newMedal = false,
                        newTwist = null,
                        goal = null,
                        onShare = {},
                        onMenu = {},
                        removeAdsNudge = {
                            RemoveAdsNudgeBanner(
                                text = "WERBUNG ENTFERNEN — CHF 2.50",
                                closeDescription = "SCHLIESSEN",
                                onClick = {},
                                onDismiss = {}
                            )
                        }
                    )
                }
            }.use { s ->
                s.step(1.2)
                if (shotDir != null) {
                    s.save(File(shotDir, "gameover-nudge-narrow-de.png"))
                }
                val nudgeNode = s.findText("WERBUNG ENTFERNEN")
                    ?: error("Nudge-Banner fehlt in ${s.labels()}")
                val nudgeText = nudgeNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(
                    ('\n' !in nudgeText && nudgeNode.boundsInRoot.height < 24f * narrowDensity) ||
                        ('\n' in nudgeText && !nudgeText.substringBefore('\n').trimEnd().endsWith("—")),
                    "Nudge-Banner unerwartet umgebrochen: '$nudgeText' (${nudgeNode.boundsInRoot})"
                )
                val closeNode = s.find("SCHLIESSEN")
                    ?: error("Close-Knopf fehlt in ${s.labels()}")
                assertTrue(
                    closeNode.boundsInRoot.left >= 0f && closeNode.boundsInRoot.right <= narrowW + 1f,
                    "Close-Knopf außerhalb: ${closeNode.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun erinnerungsOeffnungWirdAuchBeiWarmstartGezaehlt() {
        val store = GameStore(FakeKeyValueStore())
        store.analyticsConsent = true
        val events = ArrayList<AnalyticsEvent>()
        var reminderKind by mutableStateOf<String?>(null)
        var reminderSeq by mutableIntStateOf(0)

        ProbeScene(width, height, density) {
            GameScreen(
                store = store,
                sounds = NoSounds(),
                feedback = CountingFeedback(),
                hooks = PlatformHooks(
                    analyticsSupported = true,
                    onAnalytics = { events.add(it) },
                    openedFromReminder = reminderKind,
                    openedFromReminderSeq = reminderSeq
                ),
                game = TimingGame(Random(SEED)),
                runSeed = SEED
            )
        }.use { s ->
            fun reminderEvents() = events.filter { it.name == "reminder_opened" }

            s.step(0.1)
            assertEquals(0, reminderEvents().size)

            reminderKind = "daily"
            reminderSeq = 1
            s.step(0.1)
            assertEquals(listOf("daily"), reminderEvents().map { it.params["kind"] })

            reminderKind = "daily"
            reminderSeq = 2
            s.step(0.1)
            assertEquals(listOf("daily", "daily"), reminderEvents().map { it.params["kind"] })

            reminderKind = "risk"
            reminderSeq = 3
            s.step(0.1)
            assertEquals(listOf("daily", "daily", "risk"), reminderEvents().map { it.params["kind"] })

            s.step(0.1)
            assertEquals(3, reminderEvents().size)
        }
    }

    @Test
    fun franzoesischeInterpunktionUndFeierzeilenPassenAufSchmalenBildschirm() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val narrowW = 540
        val narrowH = 1200
        val narrowDensity = 2f
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.FRANCE)
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = 1.2f) {
                Box(modifier = Modifier.fillMaxSize().background(Color(0xFF4EC0CA))) {
                    GameOverOverlay(
                        score = 42,
                        bestScore = 40,
                        isNewRecord = true,
                        taunt = "ENCORE !",
                        daily = true,
                        dailyBest = 42,
                        dailyStreak = 14,
                        skinUnlocked = true,
                        newMedal = true,
                        newTwist = Twist.TEMPO,
                        goal = null,
                        onShare = {},
                        onMenu = {}
                    )
                }
            }.use { s ->
                s.step(1.2)
                if (shotDir != null) {
                    s.save(File(shotDir, "gameover-celebrations-narrow-fr.png"))
                }
                val medalNode = s.findText("NOUVELLE MÉDAILLE")
                    ?: error("NOUVELLE MÉDAILLE fehlt in ${s.labels()}")
                val medalText = medalNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(medalText.contains("\u00A0!"), "NBSP vor '!' fehlt: '$medalText'")
                assertTrue(medalNode.boundsInRoot.height < 28f * narrowDensity, "Médaille umgebrochen: ${medalNode.boundsInRoot}")
                assertTrue(medalNode.boundsInRoot.left >= 0f && medalNode.boundsInRoot.right <= narrowW + 1f)

                val skinNode = s.findText("NOUVEAU SKIN DÉBLOQUÉ")
                    ?: error("NOUVEAU SKIN DÉBLOQUÉ fehlt in ${s.labels()}")
                val skinText = skinNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(skinText.contains("\u00A0!"), "NBSP vor '!' fehlt: '$skinText'")
                assertTrue(skinNode.boundsInRoot.height < 28f * narrowDensity, "Skin umgebrochen: ${skinNode.boundsInRoot}")
                assertTrue(skinNode.boundsInRoot.left >= 0f && skinNode.boundsInRoot.right <= narrowW + 1f)

                val dailyNode = s.findText("DÉFI")
                    ?: error("Daily-Zeile fehlt in ${s.labels()}")
                val dailyText = dailyNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(dailyText.contains("\u00A0:"), "NBSP vor ':' fehlt: '$dailyText'")
                assertTrue(
                    '\n' !in dailyText || !dailyText.substringBefore('\n').trimEnd().endsWith("·"),
                    "Daily-Zeile hat verwaisten Punkt: '$dailyText'"
                )

                val twistNode = s.findText("NOUVEAU\u00A0: TEMPO")
                    ?: error("Twist-Lektion fehlt in ${s.labels()}")
                val twistText = twistNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(twistText.contains("\u00A0:"), "NBSP vor ':' fehlt: '$twistText'")
                assertTrue(
                    '\n' !in twistText || !twistText.substringBefore('\n').trimEnd().endsWith("—"),
                    "Twist-Lektion hat verwaisten Gedankenstrich: '$twistText'"
                )
            }

            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = 1.2f) {
                Box(modifier = Modifier.fillMaxSize().background(Color(0xFF282028))) {
                    PatronOffer(
                        owned = false,
                        price = "2,99 €",
                        adsAlreadyRemoved = true,
                        onPatron = {}
                    )
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "patron-offer-narrow-fr.png"))
                }
                val patronNode = s.findText("PACK MÉCÈNE")
                    ?: error("PACK MÉCÈNE fehlt in ${s.labels()}")
                val patronText = patronNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(patronText.contains("\u00A0:"), "NBSP vor ':' fehlt: '$patronText'")
                assertTrue(
                    '\n' !in patronText || !patronText.substringBefore('\n').trimEnd().endsWith("—"),
                    "PatronOffer hat verwaisten Gedankenstrich: '$patronText'"
                )
                assertTrue(patronNode.boundsInRoot.left >= 0f && patronNode.boundsInRoot.right <= narrowW + 1f)
            }

            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = 1.2f) {
                Box(modifier = Modifier.fillMaxSize().background(Color(0xFF4EC0CA))) {
                    ReadyOverlay(
                        bestScore = 24,
                        hint = stringResource(Res.string.ready_hint),
                        dailyStreak = 14,
                        goal = Goal(
                            skin = SkinId.REGENBOGEN,
                            scene = null,
                            sound = null,
                            axis = GoalAxis.RUN_COUNT,
                            current = 42,
                            target = 100
                        ),
                        onDaily = {},
                        onSkins = {},
                        onStats = {},
                        onSettings = {}
                    )
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "ready-goal-narrow-fr.png"))
                }
                val goalNode = s.findText("PROCHAIN SKIN")
                    ?: error("PROCHAIN SKIN fehlt in ${s.labels()}")
                val goalText = goalNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(goalText.contains("\u00A0:"), "NBSP vor ':' fehlt: '$goalText'")
                assertTrue(
                    '\n' !in goalText || !goalText.substringBefore('\n').trimEnd().endsWith("—"),
                    "Zielzeile hat verwaisten Gedankenstrich: '$goalText'"
                )
                assertTrue(goalNode.boundsInRoot.left >= 0f && goalNode.boundsInRoot.right <= narrowW + 1f)
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun rekordZeileBleibtImKompaktenStartbildFreiVomEinstellungsKnopf() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val narrowW = 540
        val narrowH = 1200
        val narrowDensity = 2f
        val prevLocale = Locale.getDefault()
        try {
            val cases = listOf(
                Triple(Locale.forLanguageTag("pt-BR"), "RECORDE: 124", "CONFIGURAÇÕES") to "ready-best-compact-narrow-pt.png",
                Triple(Locale.FRANCE, "RECORD\u00A0: 124", "RÉGLAGES") to "ready-best-compact-narrow-fr.png"
            )
            for ((spec, shotName) in cases) {
                val (locale, bestPrefix, settingsLabel) = spec
                Locale.setDefault(locale)
                ProbeScene(narrowW, narrowH, narrowDensity, fontScale = 1.2f) {
                    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF4EC0CA))) {
                        ReadyOverlay(
                            bestScore = 124,
                            hint = stringResource(Res.string.ready_hint),
                            dailyStreak = 0,
                            goal = null,
                            onDaily = {},
                            onSkins = {},
                            onStats = {},
                            onSettings = {}
                        )
                    }
                }.use { s ->
                    s.step(0.1)
                    if (shotDir != null) {
                        s.save(File(shotDir, shotName))
                    }
                    val bestNode = s.findText(bestPrefix)
                        ?: error("$bestPrefix fehlt in ${s.labels()}")
                    val settingsNode = s.find(settingsLabel)
                        ?: error("$settingsLabel fehlt in ${s.labels()}")
                    val bestText = bestNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                    if (locale == Locale.FRANCE) {
                        assertTrue(bestText.contains("\u00A0:"), "NBSP vor ':' fehlt: '$bestText'")
                    }
                    assertTrue(
                        bestNode.boundsInRoot.height < 28f * narrowDensity,
                        "Rekord-Zeile umgebrochen ($locale): ${bestNode.boundsInRoot}"
                    )
                    assertTrue(
                        bestNode.boundsInRoot.left >= 0f &&
                            bestNode.boundsInRoot.right <= settingsNode.boundsInRoot.left,
                        "Rekord-Zeile kollidiert mit Einstellungs-Knopf ($locale): best=${bestNode.boundsInRoot}, settings=${settingsNode.boundsInRoot}"
                    )
                }
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun rettungskarteSchliesstSichWennAbgleichHeutigeDailyBringt() {
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMAN)
            val today = deviceCalendar().epochDay
            val store = GameStore(FakeKeyValueStore())
            repeat(6) { store.submitRun(10, today - 2L, 6, 2026) }
            store.submitDailyRun(today - 4L, 5)
            store.submitDailyRun(today - 3L, 5)
            store.submitDailyRun(today - 2L, 5)
            store.reminderAsked = true
            store.analyticsConsent = false
            assertTrue(store.streakRescuableFor(today), "Vorbedingung: Serie muss rettbar sein")

            val game = TimingGame(Random(SEED))
            ProbeScene(width, height, density) {
                GameScreen(
                    store = store,
                    sounds = NoSounds(),
                    feedback = CountingFeedback(),
                    hooks = PlatformHooks(adsEnabled = true, rewardedReady = true),
                    game = game,
                    runSeed = SEED
                )
            }.use { s ->
                s.step(0.1)
                val banner = s.findText("SERIE VON 3")
                    ?: error("Rettungs-Banner fehlt in ${s.labels()}")
                s.tapAt(banner.boundsInRoot.center)
                s.step(0.1)
                assertTrue(s.findText("SERIE IN GEFAHR") != null, "Rettungs-Karte sollte offen sein")

                store.applySync(
                    store.syncState().copy(
                        dailyDay = today,
                        dailyBest = 12,
                        dailyStreak = 1,
                        bestDailyStreak = 3
                    )
                )
                s.step(0.1)

                assertTrue(
                    s.findText("SERIE IN GEFAHR") == null,
                    "Veraltete Rettungs-Karte muss sich nach Daily-Abgleich schließen"
                )
                assertTrue(
                    s.findText("SERIE VON 3") == null,
                    "Rettungs-Banner muss nach Daily-Abgleich verschwinden"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun inRunRufeUndHudPassenAufSchmalenFranzoesischenBildschirm() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val narrowW = 540
        val narrowH = 1200
        val narrowDensity = 2f
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.FRANCE)
            val runningGame = TimingGame(Random(SEED)).apply {
                tap()
                repeat(40) {
                    update(1f / 60f)
                    if (isInZone) tap()
                }
            }
            val ring = ringGeometry(Size(narrowW.toFloat(), narrowH.toFloat()))
            val ringTop = ring.cy - ring.radius

            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = 1.2f) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val density = LocalDensity.current
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawTimingWorld(runningGame, FxState(), SkinId.KLASSIK, SceneId.WIESE, hour = 12, month = 6)
                    }
                    ScoreHud(score = 25, daily = true, banner = "NOUVEAU PALIER !")
                    BlindPop(bonus = 1, angle = 0f, progress = { 0.16f })
                    val perfectText = bindSpacedPunctuation("PARFAIT ! +5")
                    Text(
                        text = perfectText,
                        style = ScoreShadowStyle,
                        fontSize = perfectCalloutSize(maxWidth, perfectText, density.fontScale),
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
                                val motion = calloutMotion(0.16f)
                                scaleX = motion.scale
                                scaleY = motion.scale
                                alpha = motion.alpha
                                translationY = -18.dp.toPx() * motion.liftFraction
                            }
                    )
                }
            }.use { s ->
                s.step(0.2)
                if (shotDir != null) {
                    s.save(File(shotDir, "scorehud-callouts-narrow-fr.png"))
                }
                val bannerNode = s.findText("NOUVEAU PALIER")
                    ?: error("NOUVEAU PALIER fehlt in ${s.labels()}")
                val bannerText = bannerNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(bannerText.contains("\u00A0!"), "NBSP vor '!' fehlt im Banner: '$bannerText'")
                assertTrue(
                    bannerNode.boundsInRoot.height < 34f * narrowDensity,
                    "Banner umgebrochen: ${bannerNode.boundsInRoot}"
                )
                assertTrue(
                    bannerNode.boundsInRoot.left >= 0f &&
                        bannerNode.boundsInRoot.right <= narrowW + 1f &&
                        bannerNode.boundsInRoot.bottom <= ringTop,
                    "Banner kollidiert mit Rand oder Ring (ringTop=$ringTop): ${bannerNode.boundsInRoot}"
                )

                val blindNode = s.findText("À L'AVEUGLE")
                    ?: error("À L'AVEUGLE fehlt in ${s.labels()}")
                val blindText = blindNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(blindText.contains("\u00A0!"), "NBSP vor '!' fehlt im BlindPop: '$blindText'")
                assertTrue(
                    blindNode.boundsInRoot.height < 50f * narrowDensity,
                    "BlindPop umgebrochen: ${blindNode.boundsInRoot}"
                )
                assertTrue(
                    blindNode.boundsInRoot.left >= 0f && blindNode.boundsInRoot.right <= narrowW + 1f,
                    "BlindPop außerhalb des Bildschirms: ${blindNode.boundsInRoot}"
                )

                val perfectNode = s.findText("PARFAIT")
                    ?: error("PARFAIT fehlt in ${s.labels()}")
                val perfectText = perfectNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(perfectText.contains("\u00A0!"), "NBSP vor '!' fehlt in PARFAIT: '$perfectText'")
                assertTrue(
                    perfectNode.boundsInRoot.height < 50f * narrowDensity,
                    "PARFAIT umgebrochen: ${perfectNode.boundsInRoot}"
                )
                assertTrue(
                    perfectNode.boundsInRoot.left >= 0f && perfectNode.boundsInRoot.right <= narrowW + 1f,
                    "PARFAIT außerhalb des Bildschirms: ${perfectNode.boundsInRoot}"
                )
            }

            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = 1.2f) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawTimingWorld(runningGame, FxState(), SkinId.KLASSIK, SceneId.WIESE, hour = 12, month = 6)
                    }
                    ScoreHud(score = 22, daily = true, recordHint = "PLUS QUE 3 AVANT RECORD", banner = "")
                }
            }.use { s ->
                s.step(0.2)
                if (shotDir != null) {
                    s.save(File(shotDir, "scorehud-recordhint-narrow-fr.png"))
                }
                val hintNode = s.findText("PLUS QUE 3 AVANT RECORD")
                    ?: error("Record-Hinweis fehlt in ${s.labels()}")
                assertTrue(
                    hintNode.boundsInRoot.height < 24f * narrowDensity,
                    "Record-Hinweis umgebrochen: ${hintNode.boundsInRoot}"
                )
                assertTrue(
                    hintNode.boundsInRoot.left >= 0f &&
                        hintNode.boundsInRoot.right <= narrowW + 1f &&
                        hintNode.boundsInRoot.bottom <= ringTop,
                    "Record-Hinweis kollidiert mit Rand oder Ring (ringTop=$ringTop): ${hintNode.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun todesursacheImPopPeakUndSammlungPassenAufSchmalenFranzoesischenBildschirm() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val narrowW = 540
        val narrowH = 1200
        val narrowDensity = 2f
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.FRANCE)
            val trapGame = TimingGame(Random(SEED)).apply {
                twistOverride = setOf(Twist.FAKE)
            }

            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = 1.4f) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawTimingWorld(trapGame, FxState(), SkinId.KLASSIK, SceneId.WIESE, hour = 12, month = 6)
                    }
                    DeathCauseLabel(cause = DeathCause.TRAP, bombLesson = true)
                }
            }.use { s ->
                // Kein s.step(): misst exakt den ersten Frame bei Peak-Pop-Skalierung (1.16f).
                if (shotDir != null) {
                    s.save(File(shotDir, "death-cause-peak-pop-trap-fr.png"))
                }
                val causeNode = s.findText("BOOM") ?: error("BOOM fehlt in ${s.labels()}")
                val causeText = causeNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(causeText.contains("\u00A0!"), "NBSP vor '!' fehlt in BOOM: '$causeText'")
                assertTrue(
                    causeNode.boundsInRoot.height < 68f * narrowDensity,
                    "BOOM umgebrochen: ${causeNode.boundsInRoot}"
                )
                assertTrue(
                    causeNode.boundsInRoot.left >= 0f && causeNode.boundsInRoot.right <= narrowW + 1f,
                    "BOOM außerhalb bei Peak-Pop: ${causeNode.boundsInRoot}"
                )
                val lessonNode = s.findText("BOMBE = NE JAMAIS TOUCHER")
                    ?: error("Bomben-Lektion fehlt in ${s.labels()}")
                assertTrue(
                    lessonNode.boundsInRoot.height < 32f * narrowDensity,
                    "Bomben-Lektion umgebrochen: ${lessonNode.boundsInRoot}"
                )
                assertTrue(
                    lessonNode.boundsInRoot.left >= 0f && lessonNode.boundsInRoot.right <= narrowW + 1f,
                    "Bomben-Lektion außerhalb bei Peak-Pop: ${lessonNode.boundsInRoot}"
                )
            }

            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = 1.4f) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawTimingWorld(trapGame, FxState(), SkinId.KLASSIK, SceneId.WIESE, hour = 12, month = 6)
                    }
                    DeathCauseLabel(
                        cause = DeathCause.EARLY,
                        bombLesson = false,
                        margin = "SI PRÈS ! 0,03 S"
                    )
                }
            }.use { s ->
                if (shotDir != null) {
                    s.save(File(shotDir, "death-cause-peak-pop-margin-fr.png"))
                }
                val causeNode = s.findText("TROP TÔT") ?: error("TROP TÔT fehlt in ${s.labels()}")
                assertTrue(
                    causeNode.boundsInRoot.height < 68f * narrowDensity,
                    "TROP TÔT umgebrochen: ${causeNode.boundsInRoot}"
                )
                assertTrue(
                    causeNode.boundsInRoot.left >= 0f && causeNode.boundsInRoot.right <= narrowW + 1f,
                    "TROP TÔT außerhalb bei Peak-Pop: ${causeNode.boundsInRoot}"
                )
                val marginNode = s.findText("SI PRÈS") ?: error("SI PRÈS fehlt in ${s.labels()}")
                val marginText = marginNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(marginText.contains("\u00A0!"), "NBSP vor '!' fehlt im Margin: '$marginText'")
                assertTrue(
                    marginNode.boundsInRoot.height < 40f * narrowDensity,
                    "Margin umgebrochen: ${marginNode.boundsInRoot}"
                )
                assertTrue(
                    marginNode.boundsInRoot.left >= 0f && marginNode.boundsInRoot.right <= narrowW + 1f,
                    "Margin außerhalb bei Peak-Pop: ${marginNode.boundsInRoot}"
                )
            }

            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = 1.4f) {
                CollectionOverlay(
                    stats = SkinStats(bestScore = 5, bestPerfectStreak = 0, bestDailyStreak = 1, runCount = 2),
                    selected = SkinId.KLASSIK,
                    onSelect = {},
                    selectedScene = SceneId.WIESE,
                    onSelectScene = {},
                    selectedSound = SoundSetId.KLASSIK,
                    onSelectSound = {},
                    onPreviewSound = {},
                    selectedCardFrame = null,
                    onSelectCardFrame = {},
                    onClose = {}
                )
            }.use { s ->
                s.step(0.1)
                s.tap("PRISME")
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "collection-locked-narrow-fr.png"))
                }
                val badge = s.findText("APERÇU") ?: error("APERÇU-Badge fehlt in ${s.labels()}")
                assertTrue(
                    badge.boundsInRoot.height < 28f * narrowDensity,
                    "APERÇU-Badge umgebrochen: ${badge.boundsInRoot}"
                )
                assertTrue(
                    badge.boundsInRoot.left >= 0f && badge.boundsInRoot.right <= narrowW + 1f,
                    "APERÇU-Badge außerhalb: ${badge.boundsInRoot}"
                )
                val statusNode = s.findText("VERROUILLÉ") ?: error("VERROUILLÉ-Status fehlt in ${s.labels()}")
                val statusText = statusNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                assertTrue(
                    statusText.contains("\u00A0:"),
                    "NBSP vor ':' fehlt im gesperrten Hinweis: '$statusText'"
                )
                assertTrue(
                    statusNode.boundsInRoot.left >= 0f && statusNode.boundsInRoot.right <= narrowW + 1f,
                    "VERROUILLÉ-Status außerhalb: ${statusNode.boundsInRoot}"
                )
                val progressNode = s.findText("1/3") ?: error("Fortschritt 1/3 fehlt in ${s.labels()}")
                assertTrue(
                    progressNode.boundsInRoot.height < 24f * narrowDensity,
                    "Fortschrittstext umgebrochen: ${progressNode.boundsInRoot}"
                )
                assertTrue(
                    progressNode.boundsInRoot.left >= 0f && progressNode.boundsInRoot.right <= narrowW + 1f,
                    "Fortschrittstext außerhalb: ${progressNode.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun nochNichtPasstAufSchmalenFranzoesischenBildschirmInRingSehne() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("fr-FR"))
            val narrowDensity = 2f
            val narrowW = 480
            val narrowH = 880
            val readyGame = TimingGame(Random(SEED))
            var safety = 0
            while (readyGame.isInZone && safety++ < 200) {
                readyGame.update(1f / 60f)
            }
            assertTrue(!readyGame.isInZone, "Startpunkt sollte außerhalb der Zone liegen")

            val store = GameStore(FakeKeyValueStore())
            val ring = ringGeometry(Size(narrowW.toFloat(), narrowH.toFloat()))
            val chordPx = notYetChordWidth(
                size = Size(narrowW.toFloat(), narrowH.toFloat()),
                wobbleMargin = 9f * narrowDensity
            )
            var measuredWidthPx = -1f
            var measuredLabel = ""
            ProbeScene(narrowW, narrowH, narrowDensity, fontScale = 1.5f) {
                val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                val text = stringResource(Res.string.start_not_yet)
                measuredLabel = text
                val style = ScoreShadowStyle.copy(
                    fontSize = androidx.compose.ui.unit.TextUnit(
                        notYetFontSizeSp(240.dp, 440.dp, text, 1.5f),
                        androidx.compose.ui.unit.TextUnitType.Sp
                    )
                )
                measuredWidthPx = measurer.measure(
                    text = text,
                    style = style,
                    softWrap = false,
                    maxLines = 1
                ).size.width.toFloat()
                GameScreen(
                    store = store,
                    sounds = NoSounds(),
                    feedback = CountingFeedback(),
                    hooks = PlatformHooks(),
                    game = readyGame,
                    runSeed = SEED
                )
            }.use { s ->
                var safetyTap = 0
                while (readyGame.isInZone && safetyTap++ < 200) {
                    s.step(0.05)
                }
                s.tapAt(Offset(ring.cx, ring.cy))
                s.step(0.05)
                assertTrue(readyGame.phase == GamePhase.READY, "Fehltap in READY darf Lauf nicht starten")
                assertTrue(
                    measuredWidthPx in 1f..chordPx,
                    "'$measuredLabel' überragt die Ringsehne: width=$measuredWidthPx, chord=$chordPx"
                )
                if (shotDir != null) {
                    s.save(File(shotDir, "ready-notyet-narrow-fr.png"))
                }
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun readyHintPasstAufSchmalenFranzoesischenBildschirmUeberLeisteUndZiel() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("fr-FR"))
            val d = 2f
            val noGoalW = 480
            val noGoalH = 880
            ProbeScene(noGoalW, noGoalH, d, fontScale = 1.5f) {
                de.robinrehbein.punkt.ui.theme.PunktTheme {
                    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF4EC0CA))) {
                        ReadyOverlay(
                            bestScore = 12,
                            hint = stringResource(Res.string.ready_hint),
                            dailyStreak = 0,
                            goal = null,
                            onDaily = {},
                            onSkins = {},
                            onStats = {},
                            onSettings = {},
                            goalHidden = true
                        )
                    }
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "ready-hint-narrow-fr.png"))
                }
                val hintNode = s.findText("TOUCHE QUAND") ?: error("ReadyHint fehlt in ${s.labels()}")
                val barTop = noGoalH - TASTER_BAR_HEIGHT_DP * d
                assertTrue(
                    hintNode.boundsInRoot.bottom <= barTop - 4f,
                    "ReadyHint berührt TasterBar: hint=${hintNode.boundsInRoot}, barTop=$barTop"
                )
                assertTrue(
                    hintNode.boundsInRoot.height < 52f * d,
                    "ReadyHint zu hoch (mehr als 2 kompakte Zeilen): ${hintNode.boundsInRoot}"
                )
            }

            val goalW = 540
            val goalH = 1120
            ProbeScene(goalW, goalH, d, fontScale = 1.5f) {
                de.robinrehbein.punkt.ui.theme.PunktTheme {
                    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF4EC0CA))) {
                        ReadyOverlay(
                            bestScore = 12,
                            hint = stringResource(Res.string.ready_hint),
                            dailyStreak = 0,
                            goal = Goal(skin = SkinId.TIGER, scene = null, axis = GoalAxis.RUN_COUNT, current = 12, target = 100),
                            onDaily = {},
                            onSkins = {},
                            onStats = {},
                            onSettings = {},
                            goalHidden = false
                        )
                    }
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "ready-hint-goal-narrow-fr.png"))
                }
                val hintNode = s.findText("TOUCHE QUAND") ?: error("ReadyHint fehlt")
                val goalNode = s.findText("PROCHAIN") ?: s.findText("TIGRE") ?: error("Ziel-Banner fehlt")
                assertTrue(
                    hintNode.boundsInRoot.bottom <= goalNode.boundsInRoot.top - 4f,
                    "ReadyHint zu dicht am Ziel-Banner: hint=${hintNode.boundsInRoot}, goal=${goalNode.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun mehrzeiligeOverlaysBleibenBeiDoppelterSchriftKompakt() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("fr-FR"))
            val d = 2f
            val w = 540
            val h = 1040

            ProbeScene(w, h, d, fontScale = 2.0f) {
                de.robinrehbein.punkt.ui.theme.PunktTheme {
                    HelpOverlay(onClose = {})
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "help-2x-narrow-fr.png"))
                }
                val line2 = s.findText("TOUCHE QUAND IL EST") ?: error("help_line2 fehlt")
                assertTrue(
                    line2.boundsInRoot.height < 96f * d,
                    "HelpLine bei 2× fontScale zu hoch (Material3-lineHeight-Leck?): ${line2.boundsInRoot}"
                )
                assertTrue(
                    line2.boundsInRoot.left >= 0f && line2.boundsInRoot.right <= w + 1f,
                    "HelpLine außerhalb: ${line2.boundsInRoot}"
                )
            }

            ProbeScene(w, h, d, fontScale = 2.0f) {
                de.robinrehbein.punkt.ui.theme.PunktTheme {
                    PromptCard(
                        title = stringResource(Res.string.analytics_ask_title),
                        text = stringResource(Res.string.analytics_ask_text),
                        fine = stringResource(Res.string.analytics_ask_fine),
                        yes = stringResource(Res.string.analytics_ask_yes),
                        onYes = {},
                        no = stringResource(Res.string.analytics_ask_no),
                        onNo = {},
                        onClose = {}
                    )
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "prompt-2x-narrow-fr.png"))
                }
                val body = s.findText("LE JEU PEUT-IL") ?: error("analytics_ask_text fehlt")
                val fine = s.findText("CELA AIDE") ?: error("analytics_ask_fine fehlt")
                assertTrue(
                    body.boundsInRoot.height < 185f * d,
                    "PromptCard-Body bei 2× fontScale zu hoch: ${body.boundsInRoot}"
                )
                assertTrue(
                    fine.boundsInRoot.height < 130f * d,
                    "PromptCard-Kleingedrucktes bei 2× fontScale zu hoch: ${fine.boundsInRoot}"
                )
                assertTrue(
                    body.boundsInRoot.left >= 0f && body.boundsInRoot.right <= w + 1f,
                    "PromptCard-Body außerhalb: ${body.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun gameOverKarteUndEinstellungenBleibenBeiDoppelterSchriftKompakt() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        try {
            val d = 2f
            val w = 540
            val h = 1080

            Locale.setDefault(Locale.forLanguageTag("pt-BR"))
            ProbeScene(w, h, d, fontScale = 2.0f) {
                de.robinrehbein.punkt.ui.theme.PunktTheme {
                    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF4EC0CA))) {
                        GameOverOverlay(
                            score = 18,
                            bestScore = 24,
                            isNewRecord = false,
                            taunt = "QUASE!",
                            daily = false,
                            dailyBest = 0,
                            dailyStreak = 0,
                            skinUnlocked = false,
                            newMedal = false,
                            newTwist = null,
                            goal = null,
                            onShare = {},
                            onMenu = {}
                        )
                    }
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "gameover-2x-narrow-pt.png"))
                }
                val pontos = s.findText("PONTOS") ?: error("PONTOS fehlt")
                val recorde = s.findText("RECORDE") ?: error("RECORDE fehlt")
                val faltam = s.findText("MAIS ") ?: error("medal_next (MAIS) fehlt")
                val toque = s.findText("TOQUE") ?: error("tap_retry (TOQUE) fehlt")
                assertTrue(
                    pontos.boundsInRoot.height < 28f * d,
                    "PONTOS zu hoch bei 2× fontScale: ${pontos.boundsInRoot}"
                )
                assertTrue(
                    recorde.boundsInRoot.height < 28f * d,
                    "RECORDE zu hoch bei 2× fontScale: ${recorde.boundsInRoot}"
                )
                assertTrue(
                    faltam.boundsInRoot.height < 42f * d,
                    "medal_next zu hoch bei 2× fontScale: ${faltam.boundsInRoot}"
                )
                assertTrue(
                    toque.boundsInRoot.bottom <= h.toFloat(),
                    "tap_retry außerhalb des Viewports: ${toque.boundsInRoot}"
                )
            }

            Locale.setDefault(Locale.forLanguageTag("fr-FR"))
            ProbeScene(w, h, d, fontScale = 2.0f) {
                de.robinrehbein.punkt.ui.theme.PunktTheme {
                    SettingsOverlay(
                        soundOn = true,
                        onToggleSound = {},
                        reminderOn = false,
                        onToggleReminder = {},
                        onHelp = {},
                        onClose = {},
                        removeAdsPrice = "1,99 €",
                        onRemoveAds = {},
                        privacyVisible = true,
                        onPrivacy = {},
                        reminderSupported = true,
                        analyticsSupported = true,
                        analyticsOn = true,
                        onToggleAnalytics = {}
                    )
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "settings-2x-narrow-fr.png"))
                }
                listOf("SON", "RAPPEL", "PARTAGER STATS").forEach { prefix ->
                    val label = s.findText(prefix) ?: error("Schalter '$prefix' fehlt")
                    assertTrue(
                        label.boundsInRoot.height < 52f * d,
                        "Schalter '$prefix' zu hoch bei 2× fontScale: ${label.boundsInRoot}"
                    )
                }
            }

            ProbeScene(w, h, d, fontScale = 2.0f) {
                de.robinrehbein.punkt.ui.theme.PunktTheme {
                    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF4EC0CA))) {
                        ReadyOverlay(
                            bestScore = 10,
                            hint = "TOUCHE QUAND LE POINT EST DANS LE VERT",
                            dailyStreak = 0,
                            goal = null,
                            onDaily = {},
                            onSkins = {},
                            onStats = {},
                            onSettings = {},
                            missionsOpen = 3,
                            banner = { AttentionBanner("SAUVE TA SÉRIE DE 7 JOURS !") {} }
                        )
                    }
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "ready-badges-2x-narrow-fr.png"))
                }
                val bannerText = s.findText("SAUVE TA") ?: error("AttentionBanner fehlt")
                val recordText = s.findText("RECORD") ?: error("RECORD fehlt")
                assertTrue(
                    recordText.boundsInRoot.height < 30f * d,
                    "ReadyOverlay-RECORD zu hoch bei 2× fontScale: ${recordText.boundsInRoot}"
                )
                assertTrue(
                    bannerText.boundsInRoot.height < 30f * d,
                    "AttentionBanner zu hoch bei 2× fontScale: ${bannerText.boundsInRoot}"
                )
                val settingsBtn = s.find("RÉGLAGES") ?: error("RÉGLAGES fehlt in ${s.labels()}")
                val bannerNode = s.find("SAUVE TA") ?: error("AttentionBanner-Knoten fehlt in ${s.labels()}")
                assertTrue(
                    bannerNode.boundsInRoot.top >= settingsBtn.boundsInRoot.bottom,
                    "AttentionBanner überlappt Settings-Knopf: banner=${bannerNode.boundsInRoot}, settings=${settingsBtn.boundsInRoot}"
                )
                val badgeDescs = s.descriptions().filter { "3" in it }
                assertTrue(
                    badgeDescs.isNotEmpty(),
                    "MissionBadge-Beschreibung mit '3' fehlt in ${s.descriptions()}"
                )
            }

            ProbeScene(w, h, d, fontScale = 1.0f) {
                de.robinrehbein.punkt.ui.theme.PunktTheme {
                    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF4EC0CA))) {
                        ReadyOverlay(
                            bestScore = 0,
                            hint = "TOUCHE QUAND LE POINT EST DANS LE VERT",
                            dailyStreak = 0,
                            goal = null,
                            onDaily = {},
                            onSkins = {},
                            onStats = {},
                            onSettings = {},
                            banner = { NewWorldsBanner(listOf(de.robinrehbein.punkt.game.SceneId.WUESTE)) {} }
                        )
                    }
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "ready-banner-zero-best-narrow-fr.png"))
                }
                val settingsBtn = s.find("RÉGLAGES") ?: error("RÉGLAGES fehlt in ${s.labels()}")
                val bannerNode = s.find("NOUVEAU MONDE") ?: error("NewWorldsBanner-Knoten fehlt in ${s.labels()}")
                assertTrue(
                    bannerNode.boundsInRoot.top >= settingsBtn.boundsInRoot.bottom,
                    "NewWorldsBanner bei bestScore=0 überlappt Settings-Knopf: banner=${bannerNode.boundsInRoot}, settings=${settingsBtn.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun scoreHudUndTodesursacheBleibenBeiDoppelterSchriftKompakt() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        try {
            val d = 2f
            val w = 540
            val h = 1080
            Locale.setDefault(Locale.forLanguageTag("fr-FR"))

            ProbeScene(w, h, d, fontScale = 2.0f) {
                de.robinrehbein.punkt.ui.theme.PunktTheme {
                    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF4EC0CA))) {
                        ScoreHud(
                            score = 25,
                            daily = true,
                            banner = "NOUVEAU PALIER !"
                        )
                    }
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "scorehud-2x-narrow-fr.png"))
                }
                val banner = s.findText("NOUVEAU PALIER") ?: error("Banner fehlt in ${s.labels()}")
                val daily = s.findText("DÉFI") ?: error("Daily-Tag fehlt in ${s.labels()}")
                val ringTop = de.robinrehbein.punkt.ui.world.ringExtent(Size(w.toFloat(), h.toFloat())).top
                assertTrue(
                    banner.boundsInRoot.height < 32f * d,
                    "ScoreHud-Banner zu hoch bei 2× fontScale: ${banner.boundsInRoot}"
                )
                assertTrue(
                    daily.boundsInRoot.height < 28f * d,
                    "ScoreHud-Daily zu hoch bei 2× fontScale: ${daily.boundsInRoot}"
                )
                assertTrue(
                    banner.boundsInRoot.bottom < ringTop,
                    "ScoreHud-Banner überlappt Ring (ringTop=$ringTop): ${banner.boundsInRoot}"
                )
            }

            ProbeScene(w, h, d, fontScale = 2.0f) {
                de.robinrehbein.punkt.ui.theme.PunktTheme {
                    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF4EC0CA))) {
                        DeathCauseLabel(
                            cause = DeathCause.TRAP,
                            bombLesson = true,
                            margin = "PRESQUE ! 0,03 S"
                        )
                    }
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "deathcause-2x-narrow-fr.png"))
                }
                val margin = s.findText("PRESQUE") ?: error("Margin fehlt in ${s.labels()}")
                val lesson = s.findText("BOMBE") ?: error("Bomben-Lektion fehlt in ${s.labels()}")
                assertTrue(
                    margin.boundsInRoot.height < 32f * d,
                    "DeathCauseLabel-Margin zu hoch bei 2× fontScale: ${margin.boundsInRoot}"
                )
                assertTrue(
                    lesson.boundsInRoot.height < 28f * d,
                    "DeathCauseLabel-Bomben-Lektion zu hoch bei 2× fontScale: ${lesson.boundsInRoot}"
                )
                assertTrue(
                    lesson.boundsInRoot.bottom <= h.toFloat(),
                    "DeathCauseLabel-Bomben-Lektion außerhalb des Viewports: ${lesson.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun gameOverVollMitZielUndFeiernBleibtBeiDoppelterSchriftKompakt() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        try {
            val d = 2f
            val w = 540
            val h = 1080
            Locale.setDefault(Locale.forLanguageTag("pt-BR"))
            val goal = Goal(
                skin = SkinId.TIGER,
                scene = null,
                axis = GoalAxis.RUN_COUNT,
                current = 50,
                target = 100
            )

            ProbeScene(w, h, d, fontScale = 2.0f) {
                de.robinrehbein.punkt.ui.theme.PunktTheme {
                    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF4EC0CA))) {
                        GameOverOverlay(
                            score = 18,
                            bestScore = 24,
                            isNewRecord = false,
                            taunt = "QUASE!",
                            daily = false,
                            dailyBest = 0,
                            dailyStreak = 0,
                            skinUnlocked = true,
                            newMedal = true,
                            newTwist = null,
                            goal = goal,
                            onShare = {},
                            onMenu = {},
                            cause = { DeathCauseSmall(DeathCause.EARLY, margin = "QUASE! 0,03 S") }
                        )
                    }
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "gameover-full-2x-narrow-pt.png"))
                }
                val causeText = s.findText("CEDO DEMAIS") ?: error("DeathCauseSmall fehlt in ${s.labels()}")
                val newMedal = s.findText("NOVA MEDALHA") ?: error("newMedal fehlt in ${s.labels()}")
                val newSkin = s.findText("NOVA SKIN") ?: error("newSkin fehlt in ${s.labels()}")
                val goalText = s.findText("TIGRE") ?: error("Zieltext 'TIGRE' fehlt in ${s.labels()}")
                val tapRetry = s.findText("TOQUE") ?: error("tapRetry fehlt in ${s.labels()}")
                assertTrue(
                    causeText.boundsInRoot.height < 30f * d,
                    "DeathCauseSmall zu hoch bei 2× fontScale: ${causeText.boundsInRoot}"
                )
                assertTrue(
                    newMedal.boundsInRoot.height < 30f * d,
                    "newMedal zu hoch bei 2× fontScale: ${newMedal.boundsInRoot}"
                )
                assertTrue(
                    newSkin.boundsInRoot.height < 30f * d,
                    "newSkin zu hoch bei 2× fontScale: ${newSkin.boundsInRoot}"
                )
                assertTrue(
                    goalText.boundsInRoot.height < 30f * d,
                    "goalText zu hoch bei 2× fontScale: ${goalText.boundsInRoot}"
                )
                assertTrue(
                    tapRetry.boundsInRoot.height < 34f * d,
                    "tapRetry zu hoch bei 2× fontScale: ${tapRetry.boundsInRoot}"
                )
                assertTrue(
                    tapRetry.boundsInRoot.bottom <= h.toFloat(),
                    "tapRetry außerhalb des Viewports: ${tapRetry.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun automatischeFrageUndEinstellungsSchalterUndRettungsSerieReagierenSauber() {
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMAN)
            val today = deviceCalendar().epochDay

            // 1) Sync während offener Einstellungen darf keine Analytics-Frage öffnen;
            // 2) manuelles Schalten von ERINNERUNG setzt reminderAsked und verhindert ERINNERUNG?.
            val store1 = GameStore(FakeKeyValueStore())
            repeat(4) { store1.submitRun(10, today, 6, 2026) }
            val game1 = TimingGame(Random(SEED))
            ProbeScene(width, height, density) {
                GameScreen(
                    store = store1,
                    sounds = NoSounds(),
                    feedback = CountingFeedback(),
                    hooks = PlatformHooks(
                        analyticsSupported = true,
                        reminderSupported = true,
                        setReminder = { _, cb -> cb(false) }
                    ),
                    game = game1,
                    runSeed = SEED
                )
            }.use { s ->
                s.step(0.1)
                s.tap("EINSTELLUNGEN")
                s.step(0.1)

                store1.applySync(
                    store1.syncState().copy(
                        runCount = 6,
                        dailyDay = today,
                        dailyBest = 8,
                        dailyStreak = 1,
                        bestDailyStreak = 1
                    )
                )
                s.step(0.1)
                assertTrue(
                    s.findText("HILFST DU DOTTIE?") == null,
                    "Analytics-Frage darf nicht hinter offenen Einstellungen aufgehen"
                )
                assertTrue(
                    s.findText("ERINNERUNG?") == null,
                    "Erinnerungs-Frage darf nicht hinter offenen Einstellungen aufgehen"
                )

                s.tap("ERINNERUNG")
                s.step(0.1)
                assertTrue(store1.reminderAsked, "Manuelles Schalten muss reminderAsked setzen")

                s.tap("SCHLIESSEN")
                s.step(0.1)
                assertTrue(
                    s.findText("HILFST DU DOTTIE?") == null,
                    "Analytics-Frage darf nicht unmittelbar nach Schließen erscheinen"
                )
                assertTrue(
                    s.findText("ERINNERUNG?") == null,
                    "Erinnerungs-Frage darf nach manuellem Schalten nicht erscheinen"
                )
            }

            // 3) Sync mit höherer rettbarer Serie aktualisiert Banner und Rettungskarte sofort.
            val store2 = GameStore(FakeKeyValueStore())
            repeat(6) { store2.submitRun(10, today - 2L, 6, 2026) }
            store2.submitDailyRun(today - 4L, 5)
            store2.submitDailyRun(today - 3L, 5)
            store2.submitDailyRun(today - 2L, 5)
            store2.reminderAsked = true
            store2.analyticsConsent = false
            assertTrue(store2.streakRescuableFor(today))

            val game2 = TimingGame(Random(SEED))
            ProbeScene(width, height, density) {
                GameScreen(
                    store = store2,
                    sounds = NoSounds(),
                    feedback = CountingFeedback(),
                    hooks = PlatformHooks(adsEnabled = true, rewardedReady = true),
                    game = game2,
                    runSeed = SEED
                )
            }.use { s ->
                s.step(0.1)
                assertTrue(s.findText("SERIE VON 3") != null, "Erwartet Banner SERIE VON 3 in ${s.labels()}")

                store2.applySync(
                    store2.syncState().copy(
                        dailyDay = today - 2L,
                        dailyBest = 5,
                        dailyStreak = 7,
                        bestDailyStreak = 7
                    )
                )
                s.step(0.1)
                val updatedBanner = s.findText("SERIE VON 7")
                    ?: error("Banner hat sich nach Sync nicht auf SERIE VON 7 aktualisiert: ${s.labels()}")
                s.tapAt(updatedBanner.boundsInRoot.center)
                s.step(0.1)
                val rescueNode = s.findText("DU HAST DIE DAILY")
                    ?: error("Rettungskarte fehlt nach Banner-Tap: ${s.labels()}")
                val rescueText = rescueNode.config.getOrNull(SemanticsProperties.Text)?.joinToString().orEmpty()
                assertTrue(
                    "SERIE VON 7" in rescueText,
                    "Rettungskarte muss aktualisierte Serie 7 zeigen, war: '$rescueText'"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun ersteRekordHaptikUndGleichzeitigeStufenFeierKollidierenNicht() {
        class RecordingSounds : GameSounds {
            val events = mutableListOf<String>()
            override var muted = false
            override var soundSet = SoundSetId.KLASSIK
            override fun start() { events += "start" }
            override fun hit(score: Int) { events += "hit" }
            override fun perfect(streak: Int) { events += "perfect" }
            override fun chain() { events += "chain" }
            override fun unlock() { events += "unlock" }
            override fun death() { events += "death" }
            override fun thud() { events += "thud" }
            override fun newRecord() { events += "newRecord" }
            override fun preview(set: SoundSetId) { events += "preview" }
            override fun release() {}
        }

        class RecordingFeedback : GameFeedback {
            val events = mutableListOf<String>()
            override fun score() { events += "score" }
            override fun perfect() { events += "perfect" }
            override fun unlock() { events += "unlock" }
            override fun death() { events += "death" }
            override fun thud() { events += "thud" }
            override fun newRecord() { events += "newRecord" }
            override fun tap() { events += "tap" }
        }

        // 1) Erster Lauf (bestScore == 0): Beim Tod darf newRecord die Todes-Haptik
        //    nicht sofort überschreiben; erst bei GameEventSettled spielen Sound und
        //    Haptik gemeinsam newRecord statt thud.
        val firstStore = GameStore(FakeKeyValueStore())
        val firstSounds = RecordingSounds()
        val firstFeedback = RecordingFeedback()
        val firstGame = TimingGame(Random(SEED))
        now = 0L
        ImageComposeScene(width, height, Density(density)) {
            GameScreen(
                store = firstStore,
                sounds = firstSounds,
                feedback = firstFeedback,
                game = firstGame,
                runSeed = SEED
            )
        }.use { scene ->
            scene.step(0.2)
            firstGame.start()
            scene.step(0.016)
            var frames = 0
            while (firstGame.score < 1 && firstGame.phase == GamePhase.RUNNING && frames++ < 400) {
                if (firstGame.isInZone) {
                    scene.tap(width / 2f, height / 2f)
                } else {
                    scene.step(0.016)
                }
            }
            assertTrue(firstGame.score >= 1, "Erster Treffer wurde nicht erreicht")
            firstSounds.events.clear()
            firstFeedback.events.clear()

            frames = 0
            while (firstGame.phase != GamePhase.DYING && firstGame.phase != GamePhase.OVER && frames++ < 600) {
                scene.step(0.016)
            }
            assertEquals(GamePhase.DYING, firstGame.phase, "DYING-Phase nicht erreicht")
            assertTrue("death" in firstFeedback.events, "death-Haptik fehlt: ${firstFeedback.events}")
            assertEquals(0, firstFeedback.events.count { it == "newRecord" }, "newRecord darf nicht im Tod feuern")

            frames = 0
            while (firstGame.phase != GamePhase.OVER && frames++ < 600) {
                scene.step(0.016)
            }
            assertEquals(GamePhase.OVER, firstGame.phase, "OVER-Phase nicht erreicht")
            assertEquals(1, firstSounds.events.count { it == "newRecord" }, "newRecord-Sound fehlt: ${firstSounds.events}")
            assertEquals(1, firstFeedback.events.count { it == "newRecord" }, "newRecord-Haptik fehlt: ${firstFeedback.events}")
            assertEquals(0, firstSounds.events.count { it == "thud" }, "thud-Sound unerwartet: ${firstSounds.events}")
            assertEquals(0, firstFeedback.events.count { it == "thud" }, "thud-Haptik unerwartet: ${firstFeedback.events}")
        }

        // 2) Live-Rekord auf der 5er-Grenze (bestScore == 4 -> >= 5 mit Twist-Freischaltung):
        //    Es spielt nur NEW_RECORD, kein zusätzliches unlock().
        val secondStore = GameStore(FakeKeyValueStore()).apply {
            submitRun(score = 4, epochDay = 20_600L, month = 6, year = 2026)
        }
        val secondSounds = RecordingSounds()
        val secondFeedback = RecordingFeedback()
        val secondGame = TimingGame(Random(SEED))
        now = 0L
        ImageComposeScene(width, height, Density(density)) {
            GameScreen(
                store = secondStore,
                sounds = secondSounds,
                feedback = secondFeedback,
                game = secondGame,
                runSeed = SEED
            )
        }.use { scene ->
            scene.step(0.2)
            secondGame.start()
            scene.step(0.016)
            var frames = 0
            while (secondGame.score < 5 && secondGame.phase == GamePhase.RUNNING && frames++ < 1_600) {
                if (secondGame.isInZone) {
                    if (secondGame.score in 3..4) {
                        secondSounds.events.clear()
                        secondFeedback.events.clear()
                    }
                    scene.tap(width / 2f, height / 2f)
                    if (secondGame.score < 5) {
                        scene.step(0.016)
                    }
                } else {
                    scene.step(0.016)
                }
            }
            assertTrue(secondGame.score >= 5, "Score 5 nicht erreicht (phase=${secondGame.phase}, score=${secondGame.score})")
            scene.step(0.016)
            assertEquals(1, secondSounds.events.count { it == "newRecord" }, "newRecord-Sound fehlt: ${secondSounds.events}")
            assertEquals(1, secondFeedback.events.count { it == "newRecord" }, "newRecord-Haptik fehlt: ${secondFeedback.events}")
            assertEquals(0, secondSounds.events.count { it == "unlock" }, "unlock-Sound darf nicht doppelt laufen: ${secondSounds.events}")
            assertEquals(0, secondFeedback.events.count { it == "unlock" }, "unlock-Haptik darf nicht doppelt laufen: ${secondFeedback.events}")

            frames = 0
            while (secondGame.phase != GamePhase.OVER && frames++ < 800) {
                scene.step(0.016)
            }
            assertEquals(GamePhase.OVER, secondGame.phase, "OVER-Phase im zweiten Lauf nicht erreicht")
            assertTrue(Twist.PULSE.name in secondStore.explainedTwists, "Twist PULSE muss trotz Live-Rekord erklärt werden")
        }
    }

    @Test
    fun readyOverlayVerhindertHintZielUeberlappungMitNavigationsleisteUndFaltbildschirm() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("fr-FR"))
            val d = 2f
            val compactW = 720
            val compactH = 1280
            val nav48 = WindowInsets(top = 24.dp, bottom = 48.dp)
            val frGoal = Goal(skin = SkinId.REGENBOGEN, scene = null, axis = GoalAxis.RUN_COUNT, current = 12, target = 20)
            ProbeScene(compactW, compactH, d, fontScale = 1.2f) {
                de.robinrehbein.punkt.ui.theme.PunktTheme {
                    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF4EC0CA))) {
                        ReadyOverlay(
                            bestScore = 12,
                            hint = stringResource(Res.string.ready_hint),
                            dailyStreak = 0,
                            goal = frGoal,
                            onDaily = {},
                            onSkins = {},
                            onStats = {},
                            onSettings = {},
                            goalHidden = false,
                            systemBarsInsets = nav48
                        )
                    }
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "ready-compact-nav48-fr.png"))
                }
                val hintNode = s.findText("TOUCHE QUAND") ?: error("ReadyHint fehlt in ${s.labels()}")
                val goalNode = s.findText("PROCHAIN") ?: s.findText("ARC-EN-CIEL") ?: error("Ziel-Banner fehlt in ${s.labels()}")
                val barTop = (640f - 48f - TASTER_BAR_HEIGHT_DP) * d
                assertTrue(
                    hintNode.boundsInRoot.bottom <= goalNode.boundsInRoot.top - 4f,
                    "ReadyHint überlappt Ziel bei 3-Tasten-Nav: hint=${hintNode.boundsInRoot}, goal=${goalNode.boundsInRoot}"
                )
                assertTrue(
                    goalNode.boundsInRoot.bottom <= barTop + 1f,
                    "Ziel-Banner ragt in TasterBar: goal=${goalNode.boundsInRoot}, barTop=$barTop"
                )
            }

            val foldW = 1200
            val foldH = 1200
            val nav24 = WindowInsets(top = 24.dp, bottom = 24.dp)
            ProbeScene(foldW, foldH, d, fontScale = 1.0f) {
                de.robinrehbein.punkt.ui.theme.PunktTheme {
                    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF4EC0CA))) {
                        ReadyOverlay(
                            bestScore = 12,
                            hint = stringResource(Res.string.ready_hint),
                            dailyStreak = 0,
                            goal = frGoal,
                            onDaily = {},
                            onSkins = {},
                            onStats = {},
                            onSettings = {},
                            goalHidden = false,
                            systemBarsInsets = nav24
                        )
                    }
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "ready-foldable-600x600.png"))
                }
                val goalNode = s.findText("PROCHAIN") ?: s.findText("ARC-EN-CIEL") ?: error("Ziel-Banner fehlt in ${s.labels()}")
                val barTop = (600f - 24f - TASTER_BAR_HEIGHT_DP) * d
                assertTrue(
                    goalNode.boundsInRoot.bottom <= barTop + 1f,
                    "Ziel-Banner ragt auf 600x600 in TasterBar: goal=${goalNode.boundsInRoot}, barTop=$barTop"
                )
                assertTrue(
                    s.findText("TOUCHE QUAND") == null,
                    "ReadyHint muss auf engem 600x600 mit 24dp Insets zugunsten des Ziels weichen"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun kurzeFlaechenUndSchaufensterZeichnenBodenUndSkylineOhneArtefakte() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        ProbeScene(1080, 1920, density = 3f, fontScale = 1.0f) {
            CollectionOverlay(
                stats = SkinStats(bestScore = 40, bestPerfectStreak = 0, bestDailyStreak = 0, runCount = 20),
                selected = SkinId.KLASSIK,
                onSelect = {},
                selectedScene = SceneId.MEER,
                onSelectScene = {},
                selectedSound = SoundSetId.KLASSIK,
                onSelectSound = {},
                onPreviewSound = {},
                selectedCardFrame = null,
                onSelectCardFrame = {},
                onClose = {},
                initialTab = CollectionTab.WELT
            )
        }.use { s ->
            s.step(0.1)
            if (shotDir != null) {
                s.save(File(shotDir, "showcase-meer-3x.png"))
            }
            assertTrue(s.findText("MEER") != null || s.findText("SEA") != null, "MEER-Vorschau fehlt in ${s.labels()}")
        }

        for (sceneId in listOf(SceneId.WIESE, SceneId.MEER, SceneId.STADT)) {
            val game = TimingGame(Random(SEED))
            ProbeScene(540, 240, density = 1f, fontScale = 1.0f) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawTimingWorld(game, FxState(), SkinId.KLASSIK, sceneId, hour = 12, month = 6)
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null && sceneId != SceneId.STADT) {
                    s.save(File(shotDir, "world-${sceneId.name.lowercase()}-short.png"))
                }
            }
        }
    }

    @Test
    fun gameOverPanelMitKronePasstAufSchmaleDisplays() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("pt-BR"))
            val cases = listOf(
                Triple(540, 1120, "gameover-krone-270-pt.png"),
                Triple(640, 1280, "gameover-krone-320-pt.png")
            )
            val d = 2f
            for ((w, h, shotName) in cases) {
                val outerMarginPx = (if (w / d < 320f) 12f else 16f) * d
                ProbeScene(w, h, d, fontScale = 1.5f) {
                    de.robinrehbein.punkt.ui.theme.PunktTheme {
                        Box(Modifier.fillMaxSize().background(Color(0xFF4EC0CA))) {
                            GameOverOverlay(
                                score = 125,
                                bestScore = 1234,
                                isNewRecord = false,
                                taunt = "QUASE!",
                                daily = false,
                                dailyBest = 0,
                                dailyStreak = 0,
                                skinUnlocked = false,
                                newMedal = false,
                                newTwist = null,
                                goal = null,
                                onShare = {},
                                onMenu = {},
                                cardFrame = CardFrame.KRONE
                            )
                        }
                    }
                }.use { s ->
                    s.step(0.1)
                    if (shotDir != null) {
                        s.save(File(shotDir, shotName))
                    }
                    val diamante = s.findText("DIAMANTE") ?: error("DIAMANTE fehlt in ${s.labels()}")
                    val pontos = s.findText("PONTOS") ?: error("PONTOS fehlt in ${s.labels()}")
                    val score125 = s.findText("125") ?: error("125 fehlt in ${s.labels()}")
                    val recorde = s.findText("RECORDE") ?: error("RECORDE fehlt in ${s.labels()}")
                    val best1234 = s.findText("1234") ?: error("1234 fehlt in ${s.labels()}")
                    for ((label, node) in listOf(
                        "DIAMANTE" to diamante,
                        "PONTOS" to pontos,
                        "125" to score125,
                        "RECORDE" to recorde,
                        "1234" to best1234
                    )) {
                        assertTrue(
                            node.boundsInRoot.left >= outerMarginPx - 1f &&
                                node.boundsInRoot.right <= w - outerMarginPx + 1f,
                            "$shotName: '$label' ragt aus Panel-Rand: ${node.boundsInRoot}, margin=$outerMarginPx, w=$w"
                        )
                    }
                    assertTrue(
                        diamante.boundsInRoot.right <= pontos.boundsInRoot.left - 1f &&
                            diamante.boundsInRoot.right <= recorde.boundsInRoot.left - 1f,
                        "$shotName: DIAMANTE überlappt rechte Spalte: diamante=${diamante.boundsInRoot}, pontos=${pontos.boundsInRoot}, recorde=${recorde.boundsInRoot}"
                    )
                }
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun twistErklaerungWirdErstBeiGameOverPersistiertNichtSchonInDying() {
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMAN)
            val store = GameStore(FakeKeyValueStore())
            val game = TimingGame(Random(SEED))
            ProbeScene(width, height, density) {
                GameScreen(
                    store = store,
                    sounds = NoSounds(),
                    feedback = CountingFeedback(),
                    hooks = PlatformHooks(),
                    game = game,
                    runSeed = SEED
                )
            }.use { s ->
                s.step(0.2)
                game.start()
                s.step(0.016)
                var frames = 0
                while (game.score < 5 && game.phase == GamePhase.RUNNING && frames++ < 1_600) {
                    if (game.isInZone) {
                        s.tapAt(Offset(width / 2f, height / 2f))
                    }
                    s.step(0.016)
                }
                assertTrue(game.score >= 5, "Score 5 nicht erreicht (phase=${game.phase}, score=${game.score})")

                frames = 0
                while (game.isInZone && game.phase == GamePhase.RUNNING && frames++ < 200) {
                    s.step(0.016)
                }
                if (game.phase == GamePhase.RUNNING) {
                    s.tapAt(Offset(width / 2f, height / 2f))
                    s.step(0.016)
                }
                assertEquals(GamePhase.DYING, game.phase, "DYING-Phase nach Fehltap erwartet")
                assertTrue(
                    Twist.PULSE.name !in store.explainedTwists,
                    "Twist PULSE darf nicht schon in DYING als erklärt gespeichert werden: ${store.explainedTwists}"
                )

                frames = 0
                while (game.phase != GamePhase.OVER && frames++ < 800) {
                    s.step(0.016)
                }
                assertEquals(GamePhase.OVER, game.phase, "OVER-Phase nicht erreicht")
                s.step(0.05)
                assertTrue(
                    Twist.PULSE.name in store.explainedTwists,
                    "Twist PULSE muss nach GameEventSettled gespeichert sein: ${store.explainedTwists}"
                )
                assertTrue(
                    s.findText("NEU: PULS") != null || s.findText("NEU") != null,
                    "TwistLessonShield für PULS fehlt im GameOverOverlay: ${s.labels()}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun weltUndSchaufensterUeberstehenEntarteteUndSchmaleGroessen() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val bitmap = androidx.compose.ui.graphics.ImageBitmap(1, 1)
        val canvas = androidx.compose.ui.graphics.Canvas(bitmap)
        val drawScope = androidx.compose.ui.graphics.drawscope.CanvasDrawScope()
        val degenerateSizes = listOf(Size.Zero, Size(0f, 400f), Size(400f, 0f))
        for (sceneId in SceneId.entries) {
            val game = TimingGame(Random(SEED)).apply {
                twistOverride = setOf(Twist.GHOST, Twist.FAKE)
                reseed(SEED)
                start()
            }
            val fx = FxState().apply { skyPhase = 5f }
            for (size in degenerateSizes) {
                drawScope.draw(
                    density = Density(1f),
                    layoutDirection = LayoutDirection.Ltr,
                    canvas = canvas,
                    size = size
                ) {
                    drawTimingWorld(game, fx, SkinId.KLASSIK, sceneId, hour = 22, month = 6)
                }
            }
        }

        val desertGame = TimingGame(Random(SEED))
        ProbeScene(240, 1600, density = 1f, fontScale = 1.0f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawTimingWorld(desertGame, FxState(), SkinId.KLASSIK, SceneId.WUESTE, hour = 12, month = 6)
            }
        }.use { s ->
            s.step(0.1)
            if (shotDir != null) {
                s.save(File(shotDir, "world-wueste-narrow.png"))
            }
        }

        for (sceneId in listOf(SceneId.WIESE, SceneId.STADT)) {
            val nightGame = TimingGame(Random(SEED))
            val fx = FxState().apply { skyPhase = 5f }
            ProbeScene(240, 120, density = 1f, fontScale = 1.0f) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawTimingWorld(nightGame, fx, SkinId.KLASSIK, sceneId, hour = 22, month = 6)
                }
            }.use { s ->
                s.step(0.1)
            }
        }
    }

    @Test
    fun frageUndDailyKarteNutzenBreiteAuf320Und360Dp() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.FRENCH)
            ProbeScene(640, 1280, density = 2f, fontScale = 1.2f) {
                de.robinrehbein.punkt.ui.theme.PunktTheme {
                    PromptCard(
                        title = stringResource(Res.string.reminder_ask_title),
                        text = stringResource(Res.string.reminder_ask_text),
                        fine = null,
                        yes = stringResource(Res.string.reminder_ask_yes),
                        onYes = {},
                        no = stringResource(Res.string.reminder_ask_no),
                        onNo = {},
                        onClose = {}
                    )
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "prompt-320-fr.png"))
                }
                val yesBtn = s.find("OUI, VOLONTIERS")
                    ?: error("OUI-Knopf fehlt in ${s.labels()}")
                assertTrue(
                    yesBtn.boundsInRoot.width >= 400f,
                    "PromptCard-Knopf auf 320dp zu schmal: ${yesBtn.boundsInRoot}"
                )
                assertTrue(
                    yesBtn.boundsInRoot.left >= 0f && yesBtn.boundsInRoot.right <= 640f,
                    "PromptCard-Knopf außerhalb: ${yesBtn.boundsInRoot}"
                )
            }

            Locale.setDefault(Locale.GERMAN)
            ProbeScene(720, 1560, density = 2f, fontScale = 1.2f) {
                de.robinrehbein.punkt.ui.theme.PunktTheme {
                    DailyIntroCard(onStart = {}, onClose = {})
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "daily-intro-360-de.png"))
                }
                val title = s.findText("TAGESLAUF")
                    ?: error("TAGESLAUF-Titel fehlt in ${s.labels()}")
                val startBtn = s.find("START")
                    ?: error("START-Knopf fehlt in ${s.labels()}")
                assertTrue(
                    title.boundsInRoot.left >= 0f && title.boundsInRoot.right <= 720f,
                    "DailyIntroCard-Titel außerhalb: ${title.boundsInRoot}"
                )
                assertTrue(
                    startBtn.boundsInRoot.width >= 400f,
                    "DailyIntroCard START-Knopf auf 360dp zu schmal: ${startBtn.boundsInRoot}"
                )
                assertTrue(
                    startBtn.boundsInRoot.left >= 0f && startBtn.boundsInRoot.right <= 720f,
                    "DailyIntroCard START-Knopf außerhalb: ${startBtn.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun gameOverBelohnungsZeilenBrechenAufSchmalemPortugiesischSauberUm() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val narrowW = 500
        val narrowH = 1200
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("pt-BR"))
            ProbeScene(narrowW, narrowH, density = 2f, fontScale = 1.2f) {
                GameOverOverlay(
                    score = 36,
                    bestScore = 100,
                    isNewRecord = false,
                    taunt = "QUASE LÁ!",
                    daily = true,
                    dailyBest = 36,
                    dailyStreak = 5,
                    skinUnlocked = false,
                    newMedal = false,
                    newTwist = null,
                    goal = null,
                    rewards = RunRewards(
                        missionsDone = listOf(Mission(MissionType.BLIND_HITS, 3)),
                        allDone = true,
                        jokerEarned = true,
                        jokerUsed = true
                    ),
                    onMenu = {},
                    onShare = {},
                    barLocked = false,
                    restartLocked = false
                )
            }.use { s ->
                s.step(0.5)
                if (shotDir != null) {
                    s.save(File(shotDir, "gameover-rewards-narrow-pt.png"))
                }
                val jokerNode = s.findText("SALVA-SEQUÊNCIA USADO")
                    ?: error("Joker-Zeile fehlt in ${s.labels()}")
                val jokerText = jokerNode.config.getOrNull(SemanticsProperties.Text)?.joinToString()
                assertEquals("SALVA-SEQUÊNCIA USADO\nSEQUÊNCIA MANTIDA!", jokerText)
                assertTrue(
                    jokerNode.boundsInRoot.left >= 0f && jokerNode.boundsInRoot.right <= narrowW + 1f,
                    "Joker-Zeile außerhalb: ${jokerNode.boundsInRoot}"
                )

                val bonusNode = s.findText("TODAS AS 3 FEITAS!")
                    ?: error("Bonus-Zeile fehlt in ${s.labels()}")
                val bonusText = bonusNode.config.getOrNull(SemanticsProperties.Text)?.joinToString()
                assertEquals("TODAS AS 3 FEITAS!\n+1 SALVA-SEQUÊNCIA", bonusText)
                assertTrue(
                    bonusNode.boundsInRoot.left >= 0f && bonusNode.boundsInRoot.right <= narrowW + 1f,
                    "Bonus-Zeile außerhalb: ${bonusNode.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun serienRettungWartetAufGeladenenSpot() {
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMAN)
            val today = deviceCalendar().epochDay
            val store = GameStore(FakeKeyValueStore()).apply {
                analyticsConsent = true
                reminderAsked = true
                applySync(
                    SyncState(
                        dailyDay = today - 2L,
                        dailyBest = 12,
                        dailyStreak = 3,
                        bestDailyStreak = 3
                    )
                )
            }
            var rewardedReady by mutableStateOf(false)
            var rewardedRequests = 0
            val events = mutableListOf<AnalyticsEvent>()
            val game = TimingGame(Random(SEED))

            ProbeScene(width, height, density) {
                GameScreen(
                    store = store,
                    sounds = NoSounds(),
                    feedback = CountingFeedback(),
                    hooks = PlatformHooks(
                        adsEnabled = true,
                        rewardedReady = rewardedReady,
                        onRewardedNeeded = { rewardedRequests++ },
                        analyticsSupported = true,
                        onAnalytics = { events += it }
                    ),
                    game = game,
                    runSeed = SEED
                )
            }.use { s ->
                s.step(0.1)
                assertEquals(1, rewardedRequests, "Spot sollte im Hintergrund angefordert werden")
                assertEquals(null, s.findText("SERIE VON 3 TAGEN RETTEN?"))
                assertEquals(
                    0,
                    events.count { it.name == "streak_rescue" },
                    "Ohne geladenen Spot darf kein shown-Event gefeuert werden: $events"
                )

                rewardedReady = true
                s.step(0.1)
                val banner = s.find("SERIE VON 3 TAGEN RETTEN?")
                    ?: error("Rettungs-Banner fehlt nach rewardedReady=true in ${s.labels()}")
                assertEquals(
                    1,
                    events.count { it.name == "streak_rescue" && it.params["action"] == "shown" },
                    "Genau ein streak_rescue(shown) erwartet: $events"
                )

                s.tapAt(banner.boundsInRoot.center)
                s.step(0.1)
                assertTrue(s.findText("SERIE IN GEFAHR") != null, "Prompt.RESCUE sollte offen sein: ${s.labels()}")
                assertTrue(s.findText("SPOT ANSEHEN") != null, "SPOT ANSEHEN fehlt in ${s.labels()}")

                rewardedReady = false
                s.step(0.1)
                assertEquals(null, s.findText("SERIE IN GEFAHR"), "Prompt.RESCUE muss sich ohne Spot schliessen")
                assertEquals(null, s.findText("SPOT ANSEHEN"), "SPOT ANSEHEN muss ohne Spot verschwinden")
                assertEquals(null, s.findText("SERIE VON 3 TAGEN RETTEN?"), "Banner muss ohne Spot verschwinden")
                assertTrue(rewardedRequests >= 2, "Ersatz-Spot sollte erneut angefordert werden ($rewardedRequests)")
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun jokerAusDemSpotGehtSofortZurUhr() {
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMAN)
            val today = deviceCalendar().epochDay
            val store = GameStore(FakeKeyValueStore()).apply {
                analyticsConsent = true
                reminderAsked = true
                applySync(SyncState(dailyDay = today - 2L, dailyStreak = 3, bestDailyStreak = 3))
            }
            val veroeffentlicht = mutableListOf<SyncState>()

            ProbeScene(width, height, density) {
                GameScreen(
                    store = store,
                    sounds = NoSounds(),
                    feedback = CountingFeedback(),
                    hooks = PlatformHooks(
                        adsEnabled = true,
                        rewardedReady = true,
                        onWatchAdForJoker = { onEarned -> onEarned() },
                        onPublishSync = { veroeffentlicht += store.syncState() }
                    ),
                    game = TimingGame(Random(SEED)),
                    runSeed = SEED
                )
            }.use { s ->
                s.step(0.1)
                val banner = s.find("SERIE VON 3 TAGEN RETTEN?")
                    ?: error("Rettungs-Banner fehlt in ${s.labels()}")
                s.tapAt(banner.boundsInRoot.center)
                s.step(0.1)
                assertEquals(emptyList<SyncState>(), veroeffentlicht)
                val spot = s.find("SPOT ANSEHEN") ?: error("SPOT ANSEHEN fehlt in ${s.labels()}")
                s.tapAt(spot.boundsInRoot.center)
                s.step(0.1)
                assertEquals(1, store.streakJokers)
                assertEquals(listOf(1), veroeffentlicht.map { it.jokersEarned })
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun werbungEntfernenHinweisSchliesstBeiNeustartUndMenue() {
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMAN)
            val store = GameStore(FakeKeyValueStore()).apply {
                analyticsConsent = true
                reminderAsked = true
            }
            var showNudge by mutableStateOf(false)
            var dismissCalls = 0
            var runEndedCalls = 0
            val events = mutableListOf<AnalyticsEvent>()
            val game = TimingGame(Random(SEED))

            ProbeScene(width, height, density) {
                GameScreen(
                    store = store,
                    sounds = NoSounds(),
                    feedback = CountingFeedback(),
                    hooks = PlatformHooks(
                        adsEnabled = true,
                        removeAdsPrice = "2,99 €",
                        showRemoveAdsNudge = showNudge,
                        onDismissRemoveAdsNudge = {
                            dismissCalls++
                            showNudge = false
                        },
                        onRunEnded = {
                            runEndedCalls++
                            if (runEndedCalls == 1) showNudge = true
                        },
                        analyticsSupported = true,
                        onAnalytics = { events += it }
                    ),
                    game = game,
                    runSeed = SEED
                )
            }.use { s ->
                s.step(0.2)
                game.start()
                var frames = 0
                while (game.phase != GamePhase.OVER && frames++ < 1_000) {
                    s.step(0.016)
                }
                assertEquals(GamePhase.OVER, game.phase, "Erster Lauf erreichte kein Game-Over")
                s.step(0.1)
                assertTrue(showNudge, "Erstes Game-Over sollte den Nudge aktivieren")
                assertTrue(s.findText("WERBUNG ENTFERNEN") != null, "Remove-Ads-Banner fehlt in ${s.labels()}")
                assertEquals(
                    1,
                    events.count { it.name == "iap_offer_shown" },
                    "Genau ein iap_offer_shown erwartet: $events"
                )

                // Nach Ablauf der Neustart-Sperre ins nächste Spiel tippen.
                s.step(0.65)
                s.tapAt(Offset(width / 2f, height / 2f))
                assertEquals(GamePhase.RUNNING, game.phase, "Neustart aus OVER fehlgeschlagen")
                assertTrue(!showNudge, "Nudge muss beim Neustart ausgeblendet werden")
                assertEquals(1, dismissCalls, "onDismissRemoveAdsNudge muss beim Neustart laufen")

                // Zweiter Lauf endet ohne neuen Nudge und ohne doppeltes Telemetrie-Event.
                frames = 0
                while (game.phase != GamePhase.OVER && frames++ < 1_000) {
                    s.step(0.016)
                }
                assertEquals(GamePhase.OVER, game.phase, "Zweiter Lauf erreichte kein Game-Over")
                s.step(0.1)
                assertTrue(!showNudge, "Nudge darf beim zweiten Game-Over nicht kleben bleiben")
                assertEquals(null, s.findText("WERBUNG ENTFERNEN"), "Remove-Ads-Banner darf nicht wieder erscheinen")
                assertEquals(
                    1,
                    events.count { it.name == "iap_offer_shown" },
                    "Kein doppeltes iap_offer_shown erwartet: $events"
                )

                // Erneuten Nudge per MENÜ verlassen.
                showNudge = true
                s.step(0.9)
                assertTrue(s.findText("WERBUNG ENTFERNEN") != null, "Remove-Ads-Banner fehlt vor MENÜ")
                s.tap("MENÜ")
                s.step(0.1)
                assertEquals(GamePhase.READY, game.phase, "MENÜ sollte nach READY führen")
                assertTrue(!showNudge, "Nudge muss beim Wechsel ins Menü ausgeblendet werden")
                assertEquals(2, dismissCalls, "onDismissRemoveAdsNudge muss bei MENÜ laufen")
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun bombenLektionWirdErstBeimAufschlagGespeichert() {
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMAN)
            val store = GameStore(FakeKeyValueStore()).apply {
                reminderAsked = true
                analyticsConsent = false
            }
            val game = TimingGame(Random(SEED))

            fun playUntilTrapDeath(s: ProbeScene) {
                if (game.phase == GamePhase.READY) {
                    game.start()
                    s.step(0.016)
                }
                var frames = 0
                while (game.phase == GamePhase.RUNNING && frames++ < 6_000) {
                    if (
                        game.hasFakeZone &&
                        !game.isInZone &&
                        kotlin.math.abs(TimingGame.wrapToPi(game.angle - game.fakeZoneCenter)) <=
                        game.fakeZoneHalf() * 0.5f
                    ) {
                        s.tapAt(Offset(width / 2f, height / 2f))
                        break
                    } else if (game.isInZone) {
                        s.tapAt(Offset(width / 2f, height / 2f))
                        s.step(0.016)
                    } else {
                        s.step(0.016)
                    }
                }
                s.step(0.016)
            }

            ProbeScene(width, height, density) {
                GameScreen(
                    store = store,
                    sounds = NoSounds(),
                    feedback = CountingFeedback(),
                    game = game,
                    runSeed = SEED
                )
            }.use { s ->
                s.step(0.2)
                playUntilTrapDeath(s)
                assertEquals(GamePhase.DYING, game.phase, "DYING-Phase nach Bomben-Treffer nicht erreicht")
                assertEquals(DeathCause.TRAP, game.lastDeathCause, "Erwartete Todesursache TRAP")
                assertTrue(
                    s.findText("BOMBE = NIE TIPPEN") != null,
                    "Bomben-Lektion muss in DYING sichtbar sein: ${s.labels()}"
                )
                assertTrue(
                    !store.bombLessonSeen,
                    "bombLessonSeen darf erst bei GameEventSettled gesetzt werden"
                )

                var settleFrames = 0
                while (game.phase != GamePhase.OVER && settleFrames++ < 600) {
                    s.step(0.016)
                }
                assertEquals(GamePhase.OVER, game.phase, "OVER-Phase nicht erreicht")
                assertTrue(store.bombLessonSeen, "bombLessonSeen muss nach GameEventSettled true sein")

                // Zweiter Bomben-Tod: die einmalige Lektion kommt nicht erneut.
                s.step(0.65)
                s.tapAt(Offset(width / 2f, height / 2f))
                playUntilTrapDeath(s)
                assertEquals(GamePhase.DYING, game.phase, "Zweite DYING-Phase nicht erreicht")
                assertEquals(DeathCause.TRAP, game.lastDeathCause, "Erwartete zweite Todesursache TRAP")
                assertEquals(
                    null,
                    s.findText("BOMBE = NIE TIPPEN"),
                    "Bomben-Lektion darf beim zweiten Bomben-Tod nicht wiederholt werden"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun bewertungsMeilensteinMeldetDailySerieNurBeimNeuenTageslauf() {
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMAN)
            val today = deviceCalendar().epochDay
            val store = GameStore(FakeKeyValueStore()).apply {
                repeat(5) { submitRun(10, today - 1L, 6, 2026) }
                submitDailyRun(today - 2L, 5)
                submitDailyRun(today - 1L, 5)
                markDailyIntroSeen()
                reminderAsked = true
                analyticsConsent = false
            }
            val reportedStreaks = mutableListOf<Int>()
            val game = TimingGame(Random(SEED))

            fun startFromReady(s: ProbeScene) {
                var frames = 0
                while (!game.isInZone && frames++ < 500) {
                    s.step(0.016)
                }
                assertTrue(game.isInZone, "Vogel erreichte in READY nicht die Zielzone")
                s.tapAt(Offset(width / 2f, height / 2f))
                assertEquals(GamePhase.RUNNING, game.phase, "Lauf startete nicht aus READY")
            }

            fun waitUntilOver(s: ProbeScene) {
                var frames = 0
                while (game.phase != GamePhase.OVER && frames++ < 1_000) {
                    s.step(0.016)
                }
                assertEquals(GamePhase.OVER, game.phase, "Lauf erreichte kein Game-Over")
                s.step(0.05)
            }

            ProbeScene(width, height, density) {
                GameScreen(
                    store = store,
                    sounds = NoSounds(),
                    feedback = CountingFeedback(),
                    hooks = PlatformHooks(
                        onRunMilestone = { _, _, streak, _ ->
                            reportedStreaks += streak
                        }
                    ),
                    game = game,
                    runSeed = SEED
                )
            }.use { s ->
                s.step(0.2)

                // Lauf 1: Klassisch mit bestehender 2-Tage-Serie -> kein Daily-Serien-Meilenstein.
                startFromReady(s)
                waitUntilOver(s)
                assertEquals(listOf(0), reportedStreaks, "Klassischer Lauf darf keine bestehende Daily-Serie melden")

                // Zurück ins Menü und DAILY scharfschalten.
                s.step(0.9)
                s.tap("MENÜ")
                s.step(0.1)
                assertEquals(GamePhase.READY, game.phase, "MENÜ sollte nach READY führen")
                s.tap("DAILY")
                s.step(0.1)
                assertTrue(s.find("DAILY: AN") != null, "DAILY sollte scharf sein: ${s.labels()}")

                // Lauf 2: Erster Daily-Lauf heute verlängert Serie 2 -> 3.
                startFromReady(s)
                waitUntilOver(s)
                assertEquals(3, store.dailyStreak, "Erster Daily-Lauf heute sollte Serie auf 3 erhöhen")
                assertEquals(listOf(0, 3), reportedStreaks, "Erster Daily-Lauf heute muss neue Serie melden")

                // Lauf 3: Wiederholter Daily-Lauf am selben Tag -> kein erneuter Serien-Meilenstein.
                s.step(0.65)
                s.tapAt(Offset(width / 2f, height / 2f))
                assertEquals(GamePhase.RUNNING, game.phase, "Neustart aus OVER fehlgeschlagen")
                waitUntilOver(s)
                assertEquals(
                    listOf(0, 3, 0),
                    reportedStreaks,
                    "Wiederholter Daily-Lauf am selben Tag darf Serie nicht erneut melden"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun dailyTasterMeldetAuswahlzustandUndNudgeTeiltLeistenSperre() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.GERMANY)
        try {
            ProbeScene(width, height, density) {
                ReadyOverlay(
                    bestScore = 10,
                    hint = "TIPPE IM GRÜNEN",
                    dailyStreak = 0,
                    goal = null,
                    onDaily = {},
                    onSkins = {},
                    onStats = {},
                    onSettings = {},
                    dailyArmed = false
                )
            }.use { s ->
                s.step(0.1)
                val daily = s.find("DAILY") ?: error("DAILY fehlt in ${s.labels()}")
                assertEquals(Role.Button, daily.config.getOrNull(SemanticsProperties.Role))
                assertEquals(false, daily.config.getOrNull(SemanticsProperties.Selected))
                val collection = s.find("SAMMLUNG") ?: error("SAMMLUNG fehlt in ${s.labels()}")
                val stats = s.find("STATISTIK") ?: error("STATISTIK fehlt in ${s.labels()}")
                assertEquals(null, collection.config.getOrNull(SemanticsProperties.Selected))
                assertEquals(null, stats.config.getOrNull(SemanticsProperties.Selected))
            }

            ProbeScene(width, height, density) {
                ReadyOverlay(
                    bestScore = 10,
                    hint = "TIPPE IM GRÜNEN",
                    dailyStreak = 0,
                    goal = null,
                    onDaily = {},
                    onSkins = {},
                    onStats = {},
                    onSettings = {},
                    dailyArmed = true
                )
            }.use { s ->
                s.step(0.1)
                val daily = s.find("DAILY: AN") ?: error("DAILY: AN fehlt in ${s.labels()}")
                assertEquals(Role.Button, daily.config.getOrNull(SemanticsProperties.Role))
                assertEquals(true, daily.config.getOrNull(SemanticsProperties.Selected))
                val collection = s.find("SAMMLUNG") ?: error("SAMMLUNG fehlt in ${s.labels()}")
                val stats = s.find("STATISTIK") ?: error("STATISTIK fehlt in ${s.labels()}")
                assertEquals(null, collection.config.getOrNull(SemanticsProperties.Selected))
                assertEquals(null, stats.config.getOrNull(SemanticsProperties.Selected))
            }

            var lockedClicks = 0
            var lockedDismisses = 0
            ProbeScene(width, height, density) {
                RemoveAdsNudgeBanner(
                    text = "WERBUNG ENTFERNEN — 1,99 €",
                    closeDescription = "SCHLIESSEN",
                    onClick = { lockedClicks++ },
                    onDismiss = { lockedDismisses++ },
                    enabled = false
                )
            }.use { s ->
                s.step(0.1)
                val offer = s.find("WERBUNG ENTFERNEN") ?: error("Nudge-Angebot fehlt in ${s.labels()}")
                val close = s.find("SCHLIESSEN") ?: error("Nudge-Schließen fehlt in ${s.labels()}")
                assertTrue(
                    offer.config.getOrNull(SemanticsProperties.Disabled) != null,
                    "Gesperrtes Nudge-Angebot muss Disabled-Semantik setzen"
                )
                assertTrue(
                    close.config.getOrNull(SemanticsProperties.Disabled) != null,
                    "Gesperrter Nudge-Schließen-Knopf muss Disabled-Semantik setzen"
                )
                s.tapAt(offer.boundsInRoot.center)
                s.tapAt(close.boundsInRoot.center)
                assertEquals(0, lockedClicks)
                assertEquals(0, lockedDismisses)
            }

            var unlockedClicks = 0
            var unlockedDismisses = 0
            ProbeScene(width, height, density) {
                RemoveAdsNudgeBanner(
                    text = "WERBUNG ENTFERNEN — 1,99 €",
                    closeDescription = "SCHLIESSEN",
                    onClick = { unlockedClicks++ },
                    onDismiss = { unlockedDismisses++ },
                    enabled = true
                )
            }.use { s ->
                s.step(0.1)
                val offer = s.find("WERBUNG ENTFERNEN") ?: error("Nudge-Angebot fehlt in ${s.labels()}")
                val close = s.find("SCHLIESSEN") ?: error("Nudge-Schließen fehlt in ${s.labels()}")
                assertEquals(null, offer.config.getOrNull(SemanticsProperties.Disabled))
                assertEquals(null, close.config.getOrNull(SemanticsProperties.Disabled))
                s.tapAt(offer.boundsInRoot.center)
                s.tapAt(close.boundsInRoot.center)
                assertEquals(1, unlockedClicks)
                assertEquals(1, unlockedDismisses)
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    private companion object {
        const val SEED = 20260925L
    }
}
