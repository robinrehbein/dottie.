package de.robinrehbein.punkt.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.robinrehbein.punkt.game.DailyChallenge
import de.robinrehbein.punkt.game.Goal
import de.robinrehbein.punkt.game.MissionDay
import de.robinrehbein.punkt.game.GoalAxis
import de.robinrehbein.punkt.game.MedalId
import de.robinrehbein.punkt.game.MedalPaint
import de.robinrehbein.punkt.game.Progress
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import de.robinrehbein.punkt.game.SkinFamily
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SkinPaint
import de.robinrehbein.punkt.game.SkinStats
import de.robinrehbein.punkt.game.SoundBank
import de.robinrehbein.punkt.game.SoundSetId
import de.robinrehbein.punkt.game.TrailId
import de.robinrehbein.punkt.game.TrailPaint
import de.robinrehbein.punkt.ui.components.PixelButton
import de.robinrehbein.punkt.ui.components.UI_BEVEL_EDGE
import de.robinrehbein.punkt.ui.components.drawFaceBevel
import de.robinrehbein.punkt.ui.resources.Res
import de.robinrehbein.punkt.ui.resources.goal_axis_daily_runs
import de.robinrehbein.punkt.ui.resources.goal_axis_days
import de.robinrehbein.punkt.ui.resources.goal_axis_mastery
import de.robinrehbein.punkt.ui.resources.goal_axis_missions
import de.robinrehbein.punkt.ui.resources.goal_axis_months
import de.robinrehbein.punkt.ui.resources.goal_axis_total_blind
import de.robinrehbein.punkt.ui.resources.goal_axis_total_perfects
import de.robinrehbein.punkt.ui.resources.missions_title
import de.robinrehbein.punkt.ui.resources.stats_blind_hits
import de.robinrehbein.punkt.ui.resources.stats_daily_runs
import de.robinrehbein.punkt.ui.resources.stats_jokers
import de.robinrehbein.punkt.ui.resources.stats_missions
import de.robinrehbein.punkt.ui.resources.stats_total_perfects
import de.robinrehbein.punkt.ui.resources.stats_trails
import de.robinrehbein.punkt.ui.resources.goal_axis_perfect
import de.robinrehbein.punkt.ui.resources.goal_axis_points
import de.robinrehbein.punkt.ui.resources.goal_axis_runs
import de.robinrehbein.punkt.ui.resources.goal_axis_scenes
import de.robinrehbein.punkt.ui.resources.goal_axis_skins
import de.robinrehbein.punkt.ui.resources.goal_axis_total
import de.robinrehbein.punkt.ui.resources.goal_next_scene
import de.robinrehbein.punkt.ui.resources.goal_next_skin
import de.robinrehbein.punkt.ui.resources.goal_next_sound
import de.robinrehbein.punkt.ui.resources.goal_next_trail
import de.robinrehbein.punkt.ui.resources.goal_progress
import de.robinrehbein.punkt.ui.resources.leaderboard
import de.robinrehbein.punkt.ui.resources.record_label
import de.robinrehbein.punkt.ui.resources.scenes
import de.robinrehbein.punkt.ui.resources.skins
import de.robinrehbein.punkt.ui.resources.sounds
import de.robinrehbein.punkt.ui.resources.stats
import de.robinrehbein.punkt.ui.resources.stats_daily_streak
import de.robinrehbein.punkt.ui.resources.stats_days
import de.robinrehbein.punkt.ui.resources.stats_goals
import de.robinrehbein.punkt.ui.resources.stats_months
import de.robinrehbein.punkt.ui.resources.stats_perfect
import de.robinrehbein.punkt.ui.resources.stats_runs
import de.robinrehbein.punkt.ui.resources.stats_total_score
import de.robinrehbein.punkt.ui.text.familyTitle
import de.robinrehbein.punkt.ui.text.medalName
import de.robinrehbein.punkt.ui.text.sceneHint
import de.robinrehbein.punkt.ui.text.sceneTitle
import de.robinrehbein.punkt.ui.text.skinHint
import de.robinrehbein.punkt.ui.text.skinTitle
import de.robinrehbein.punkt.ui.text.soundHint
import de.robinrehbein.punkt.ui.text.soundTitle
import de.robinrehbein.punkt.ui.text.trailTitle
import de.robinrehbein.punkt.ui.theme.Bytesized
import de.robinrehbein.punkt.ui.world.DotBody
import de.robinrehbein.punkt.ui.world.GroundSandShade
import de.robinrehbein.punkt.ui.world.OutlineColor
import de.robinrehbein.punkt.ui.world.PanelSand
import de.robinrehbein.punkt.ui.world.TextDark
import kotlin.math.max
import org.jetbrains.compose.resources.stringResource
// AP-14: X-Knopf der Statistik (am Ende, damit AP-15 oben ungestört ergänzt).
import de.robinrehbein.punkt.ui.components.CORNER_BUTTON_PADDING
import de.robinrehbein.punkt.ui.components.OverlayCloseButton
import de.robinrehbein.punkt.ui.resources.ctl_close

/**
 * Die Statistik-Seite: alle Zähler auf einen Blick und darunter die
 * nächsten Freischaltungen mit Balken.
 *
 * Der Anlass: Seit v2.20 laufen vier Ausdauer-Achsen mit, und sichtbar
 * war davon nichts. Wer bei Rekord 25 hängenbleibt, sah nur eine Zahl —
 * dass der nächste Skin in 30 Läufen fällt, stand nirgends. Ein Balken
 * bei 72 % ist der stärkste Grund, noch einen Lauf zu starten, den
 * dieses Spiel hat; eine Zahlenwand ist es nicht, deshalb stehen die
 * Ziele unter den Zahlen und nicht umgekehrt.
 *
 * Aufbau wie Hilfe und Skin-Auswahl: dunkler Scrim, scrollbare Spalte,
 * ein Tap irgendwo schließt (und wird konsumiert, damit er nicht als
 * Spiel-Tap durchschlägt).
 */
@Composable
fun StatsOverlay(
    stats: SkinStats,
    goals: List<Goal>,
    onClose: () -> Unit,
    // Die Rangliste stand früher auf dem Startbildschirm. Sie gehört
    // hierher: Wer den eigenen Stand ansieht, ist der Einzige, den der
    // Stand der anderen interessiert. Die Bedingung ist unverändert —
    // nur sichtbar, wenn Play Games konfiguriert und angemeldet ist.
    leaderboardAvailable: Boolean = false,
    onLeaderboard: () -> Unit = {},
    // Die Tagesaufgaben stehen ganz oben (ab v2.36): Sie sind das, was
    // HEUTE zu tun ist — die Zahlen darunter ändern sich nur langsam.
    missionDay: MissionDay? = null,
    // Serien-Joker auf Vorrat (0..2), null = keine Zeile.
    jokers: Int? = null
) {
    val currentOnClose by rememberUpdatedState(onClose)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(OutlineColor.copy(alpha = 0.92f))
            .pointerInput(Unit) {
                detectTapGestures(onTap = { currentOnClose() })
            }
            .windowInsetsPadding(WindowInsets.systemBars),
        contentAlignment = Alignment.Center
    ) {
        val availableWidth = maxWidth
        val rowHorizontalPadding = if (availableWidth < 340.dp) 24.dp else 48.dp
        val buttonWidth = minOf(244.dp, (availableWidth - 32.dp).coerceAtLeast(180.dp))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(top = 72.dp, bottom = 32.dp)
        ) {
            val fontScale = LocalDensity.current.fontScale
            val title = stringResource(Res.string.stats)
            val titleSize = overlayTitleSize(availableWidth, title, fontScale)
            Text(
                text = title,
                style = ScoreShadowStyle,
                fontSize = titleSize,
                lineHeight = proportionalLineHeight(titleSize),
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp)
            )

            if (missionDay != null) {
                SkinFamilyHeading(stringResource(Res.string.missions_title))
                MissionRows(missionDay, horizontalPadding = rowHorizontalPadding)
                Spacer(modifier = Modifier.height(12.dp))
            }

            StatRow(stringResource(Res.string.record_label), stats.bestScore.toString(), horizontalPadding = rowHorizontalPadding)
            StatRow(stringResource(Res.string.stats_runs), stats.runCount.toString(), horizontalPadding = rowHorizontalPadding)
            StatRow(stringResource(Res.string.stats_total_score), stats.totalScore.toString(), horizontalPadding = rowHorizontalPadding)
            StatRow(stringResource(Res.string.stats_days), stats.daysPlayed.toString(), horizontalPadding = rowHorizontalPadding)
            StatRow(stringResource(Res.string.stats_months), stats.monthsPlayed.toString(), horizontalPadding = rowHorizontalPadding)
            StatRow(stringResource(Res.string.stats_perfect), stats.bestPerfectStreak.toString(), horizontalPadding = rowHorizontalPadding)
            StatRow(stringResource(Res.string.stats_daily_streak), stats.bestDailyStreak.toString(), horizontalPadding = rowHorizontalPadding)
            if (jokers != null) {
                StatRow(
                    stringResource(Res.string.stats_jokers),
                    "$jokers/${DailyChallenge.MAX_JOKERS}",
                    horizontalPadding = rowHorizontalPadding
                )
            }
            StatRow(stringResource(Res.string.stats_missions), stats.missionsDone.toString(), horizontalPadding = rowHorizontalPadding)
            StatRow(stringResource(Res.string.stats_total_perfects), stats.totalPerfects.toString(), horizontalPadding = rowHorizontalPadding)
            StatRow(stringResource(Res.string.stats_blind_hits), stats.totalBlindHits.toString(), horizontalPadding = rowHorizontalPadding)
            StatRow(stringResource(Res.string.stats_daily_runs), stats.dailyRuns.toString(), horizontalPadding = rowHorizontalPadding)
            // Alle Sammlungen als Stand "12/39" usw.
            StatRow(
                stringResource(Res.string.skins),
                "${SkinPaint.unlockedCount(stats)}/${SkinPaint.collectableCount()}",
                horizontalPadding = rowHorizontalPadding
            )
            StatRow(
                stringResource(Res.string.scenes),
                "${ScenePaint.unlockedCount(stats)}/${ScenePaint.ORDER.size}",
                horizontalPadding = rowHorizontalPadding
            )
            StatRow(
                stringResource(Res.string.sounds),
                "${SoundBank.unlockedCount(stats)}/${SoundBank.ORDER.size}",
                horizontalPadding = rowHorizontalPadding
            )
            StatRow(
                stringResource(Res.string.stats_trails),
                "${TrailPaint.unlockedCount(stats)}/${TrailPaint.ORDER.size}",
                horizontalPadding = rowHorizontalPadding
            )

            if (goals.isNotEmpty()) {
                SkinFamilyHeading(stringResource(Res.string.stats_goals))
                goals.forEach { goal -> GoalRow(goal, horizontalPadding = rowHorizontalPadding) }
            }

            if (leaderboardAvailable) {
                Spacer(modifier = Modifier.height(20.dp))
                PixelButton(
                    text = stringResource(Res.string.leaderboard),
                    onClick = onLeaderboard,
                    backgroundColor = PanelSand,
                    borderColor = TextDark,
                    textColor = TextDark,
                    width = buttonWidth,
                    height = 48.dp,
                    borderWidth = 3.dp,
                    steppedBorder = false
                )
            }

        }

        // Der sichtbare Ausgang statt „TIPPEN ZUM SCHLIESSEN“ (Plan 7.2).
        // Tippen daneben schließt weiterhin.
        OverlayCloseButton(
            onClose = onClose,
            contentDescription = stringResource(Res.string.ctl_close),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(CORNER_BUTTON_PADDING)
        )
    }
}

/** Eine Zeile "LAEUFE ........ 218" — Beschriftung links, Zahl rechts. */
@Composable
private fun StatRow(label: String, value: String, horizontalPadding: Dp = 48.dp) {
    val fontScale = safeFontScale(LocalDensity.current.fontScale)
    val textScale = fontScale.coerceAtMost(1.2f) / fontScale
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 5.dp)
    ) {
        val labelSize = (16f * textScale).sp
        Text(
            text = label,
            fontFamily = Bytesized,
            fontSize = labelSize,
            lineHeight = proportionalLineHeight(labelSize),
            color = Color.White.copy(alpha = 0.8f),
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        val valueSize = (18f * textScale).sp
        Text(
            text = value,
            fontFamily = Bytesized,
            fontSize = valueSize,
            lineHeight = proportionalLineHeight(valueSize),
            color = DotBody,
            maxLines = 1,
            softWrap = false
        )
    }
}

/** Ein Ziel mit Balken: "FUSSBALL 218/300" und darunter der Fortschritt. */
@Composable
fun GoalRow(goal: Goal, horizontalPadding: Dp = 48.dp) {
    val fontScale = safeFontScale(LocalDensity.current.fontScale)
    val textScale = fontScale.coerceAtMost(1.2f) / fontScale
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 6.dp)
    ) {
        val goalSize = (16f * textScale).sp
        Text(
            text = goalLabel(goal),
            fontFamily = Bytesized,
            fontSize = goalSize,
            lineHeight = proportionalLineHeight(goalSize),
            color = Color.White
        )
        Spacer(modifier = Modifier.height(4.dp))
        GoalBar(fraction = goal.fraction, modifier = Modifier.fillMaxWidth())
    }
}

/** "FUSSBALL 218/300" — Name der Belohnung plus Stand auf ihrer Achse. */
@Composable
fun goalLabel(goal: Goal): String =
    stringResource(Res.string.goal_progress, goalName(goal), goal.current, goal.target)

/**
 * Die lange Fassung für den Startbildschirm:
 * "NAECHSTER SKIN: MEDAILLE — 199/200 LAEUFE".
 *
 * Dort steht das Ziel allein und ohne Überschrift, deshalb muss die Zeile
 * beides selbst sagen: was es freischaltet und worauf gezählt wird. Ohne
 * die Achse läse sich "MEDAILLE 199/200" als 199 von 200 Medaillen.
 */
@Composable
fun goalHeadline(goal: Goal): String = stringResource(
    when {
        goal.skin != null -> Res.string.goal_next_skin
        goal.scene != null -> Res.string.goal_next_scene
        goal.sound != null -> Res.string.goal_next_sound
        else -> Res.string.goal_next_trail
    },
    goalName(goal),
    goal.current,
    goal.target,
    stringResource(goalAxisText(goal.axis))
)

/** Name der Belohnung — Skin, Kulisse, Ton-Set oder Schweif, je nach Ziel. */
@Composable
private fun goalName(goal: Goal): String {
    val skin = goal.skin
    val scene = goal.scene
    val sound = goal.sound
    return when {
        skin != null -> skinTitle(skin)
        scene != null -> sceneTitle(scene)
        sound != null -> soundTitle(sound)
        else -> trailTitle(goal.trail!!)
    }
}

internal fun goalAxisText(axis: GoalAxis) = when (axis) {
    GoalAxis.BEST_SCORE -> Res.string.goal_axis_points
    GoalAxis.TOTAL_SCORE -> Res.string.goal_axis_total
    GoalAxis.PERFECT_STREAK -> Res.string.goal_axis_perfect
    GoalAxis.DAILY_STREAK, GoalAxis.DAYS_PLAYED, GoalAxis.SEASON_DAYS -> Res.string.goal_axis_days
    GoalAxis.MONTHS_PLAYED -> Res.string.goal_axis_months
    GoalAxis.RUN_COUNT -> Res.string.goal_axis_runs
    GoalAxis.SKIN_COLLECTION -> Res.string.goal_axis_skins
    GoalAxis.SCENE_COLLECTION -> Res.string.goal_axis_scenes
    GoalAxis.MISSIONS_DONE -> Res.string.goal_axis_missions
    GoalAxis.TOTAL_PERFECTS -> Res.string.goal_axis_total_perfects
    GoalAxis.TOTAL_BLIND_HITS -> Res.string.goal_axis_total_blind
    GoalAxis.DAILY_RUNS -> Res.string.goal_axis_daily_runs
    GoalAxis.MASTERY_COLLECTION -> Res.string.goal_axis_mastery
}

/**
 * Der Fortschrittsbalken im Pixel-Look: dunkler Rahmen, Sandbett, gold
 * gefüllte Blöcke. Der Füllstand rastet bewusst auf ganze Blöcke ein —
 * ein weicher Balken wäre der einzige stufenlose Verlauf im ganzen Spiel.
 */
@Composable
fun GoalBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    height: Dp = 12.dp
) {
    Canvas(modifier = modifier.height(height)) {
        val border = 2.dp.toPx()
        val innerW = max(0f, size.width - border * 2f)
        val innerH = max(0f, size.height - border * 2f)

        drawRect(color = OutlineColor)
        drawRect(
            color = GroundSandShade,
            topLeft = Offset(border, border),
            size = Size(innerW, innerH)
        )

        // Wie viele Blöcke leuchten, rechnet :core — so ist derselbe Stand
        // in App, PWA und iOS gleich weit gefüllt.
        val unit = innerW / Progress.BAR_BLOCKS
        val filled = Progress.filledBlocks(fraction)
        if (filled > 0) {
            drawRect(
                color = DotBody,
                topLeft = Offset(border, border),
                size = Size(unit * filled, innerH)
            )
            // Die gefüllten Blöcke als eine Fläche mit Bevel-Kante; das
            // Sandbett bleibt flach, es ist die Rinne, in der sie liegen.
            // Ein Füllstand unter drei Stufen bleibt flach (drawFaceBevel).
            drawFaceBevel(
                base = DotBody,
                topLeft = Offset(border, border),
                size = Size(unit * filled, innerH),
                edge = UI_BEVEL_EDGE.toPx()
            )
        }
    }
}
