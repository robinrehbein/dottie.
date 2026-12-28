package de.robinrehbein.punkt.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.asPaddingValues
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.robinrehbein.punkt.game.FrameTone
import de.robinrehbein.punkt.game.Goal
import de.robinrehbein.punkt.ui.components.PixelIcon
import de.robinrehbein.punkt.ui.components.PIXEL_SHADOW
import de.robinrehbein.punkt.ui.components.CORNER_BUTTON_PADDING
import de.robinrehbein.punkt.ui.components.CornerButton
import de.robinrehbein.punkt.ui.components.pixelPressable
import de.robinrehbein.punkt.ui.components.UI_BEVEL_EDGE
import de.robinrehbein.punkt.ui.components.drawFaceBevel
import de.robinrehbein.punkt.ui.resources.Res
import de.robinrehbein.punkt.ui.resources.best_score
import de.robinrehbein.punkt.ui.resources.collection
import de.robinrehbein.punkt.ui.resources.collection_new
import de.robinrehbein.punkt.ui.resources.daily
import de.robinrehbein.punkt.ui.resources.daily_done_cd
import de.robinrehbein.punkt.ui.resources.leaderboard
import de.robinrehbein.punkt.ui.resources.settings
import de.robinrehbein.punkt.ui.resources.start_daily_armed
import de.robinrehbein.punkt.ui.resources.stats
import de.robinrehbein.punkt.ui.resources.missions_badge_cd
import de.robinrehbein.punkt.ui.theme.Bytesized
import de.robinrehbein.punkt.ui.world.DotBody
import de.robinrehbein.punkt.ui.world.OutlineColor
import de.robinrehbein.punkt.ui.world.PanelSand
import de.robinrehbein.punkt.ui.world.RecordRed
import de.robinrehbein.punkt.ui.world.TextDark
import de.robinrehbein.punkt.ui.world.readyHintArea
import org.jetbrains.compose.resources.stringResource

// Der Startbildschirm mit Taster-Leiste. Bis v2.27 Teil von
// GameOverlays.kt (aufgeteilt nach Plan 8.4).

/** Höhe der unteren Taster-Leiste ohne Systemleiste. */
internal const val TASTER_BAR_HEIGHT_DP = 64f

/** Mindesthöhe des kompakten Kopfblocks, damit Banner/Diagnose unter dem Eckknopf (16+48+4 dp) starten. */
internal val COMPACT_HEADER_MIN_HEIGHT = 62.dp

internal fun readyHintFontSize(
    availableWidth: Dp,
    availableHeight: Dp,
    text: String,
    compact: Boolean,
    goalVisible: Boolean,
    fontScale: Float,
    singleLine: Boolean = false
): TextUnit {
    val safeScale = safeFontScale(fontScale)
    val baseSp = if (compact && goalVisible) 16f else 18f
    val cappedVisualSp = baseSp * safeScale.coerceAtMost(1.2f)
    val bound = bindSpacedPunctuation(text)
    val availW = availableWidth.value.coerceAtLeast(24f)
    val letterSpacingDp = 0.5f * safeScale
    val chars = bound.length.coerceAtLeast(1)
    val longestWord = bound.split(' ').maxOfOrNull { it.length }?.coerceAtLeast(1) ?: 1
    val wordUsable = (availW - longestWord * letterSpacingDp).coerceAtLeast(availW * 0.5f)
    val wordVisualSp = wordUsable / (longestWord * 0.54f)
    val availH = availableHeight.value.coerceAtLeast(22f)
    val fittedVisualSp = if (singleLine) {
        val singleLineUsable = (availW - chars * letterSpacingDp).coerceAtLeast(availW * 0.5f)
        val singleLineVisualSp = singleLineUsable / (chars * 0.54f)
        val heightVisualSp = availH / PROPORTIONAL_LINE_HEIGHT_FACTOR
        minOf(cappedVisualSp, wordVisualSp, singleLineVisualSp, heightVisualSp).coerceAtLeast(9.5f)
    } else {
        val twoLineUsable = (availW * 1.75f - chars * letterSpacingDp).coerceAtLeast(availW)
        val twoLineVisualSp = twoLineUsable / (chars * 0.54f)
        val heightVisualSp = availH / (2f * PROPORTIONAL_LINE_HEIGHT_FACTOR)
        minOf(cappedVisualSp, wordVisualSp, twoLineVisualSp, heightVisualSp).coerceAtLeast(9.5f)
    }
    return (fittedVisualSp / safeScale).sp
}

internal fun readyTitleFontSize(
    maxWidth: Dp,
    compact: Boolean,
    fontScale: Float,
    hasTwoTopButtons: Boolean = false
): TextUnit {
    val safeFontScale = if (fontScale.isFinite() && fontScale > 0f) fontScale else 1f
    val baseSp = if (compact) 44f else 64f
    val cappedVisualSp = baseSp * safeFontScale.coerceAtMost(1.15f)
    // Im kompakten Modus teilt sich „DOTTIE.“ die obere Zeile mit dem
    // rechten Eckknopf (16 dp Rand + 48 dp Knopf + 4 dp Schatten + 8 dp Luft)
    // bzw. mit beiden Knöpfen oben rechts (132 dp rechts + 16 dp links = 148 dp).
    val horizontalMargin = when {
        compact && hasTwoTopButtons -> 148.dp
        compact -> 152.dp
        else -> 32.dp
    }
    val availableDp = (maxWidth - horizontalMargin).value.coerceAtLeast(48f)
    val fittedVisualSp = (availableDp / (7f * 0.62f)).coerceAtLeast(16f)
    return (minOf(cappedVisualSp, fittedVisualSp) / safeFontScale).sp
}

internal fun readyBestScoreFontSize(
    maxWidth: Dp,
    compact: Boolean,
    text: String,
    fontScale: Float,
    hasTwoTopButtons: Boolean = false
): TextUnit {
    // Im kompakten Modus liegt die Rekord-Zeile noch auf Höhe der rechten
    // Eckknöpfe (132 dp rechts + 16 dp links bei zwei Knöpfen, sonst 76 dp je Seite).
    val horizontalMargin = when {
        compact && hasTwoTopButtons -> 148.dp
        compact -> 152.dp
        else -> 48.dp
    }
    return singleLineFitSize(
        availableWidth = (maxWidth - horizontalMargin).coerceAtLeast(48.dp),
        text = text,
        fontScale = fontScale,
        baseSp = if (compact) 18f else 22f,
        minSp = if (compact) 11f else 14f,
        maxFontScale = 1.2f
    )
}

internal fun tasterLabelFontSize(maxWidth: Dp, text: String, fontScale: Float): TextUnit {
    val safeFontScale = if (fontScale.isFinite() && fontScale > 0f) fontScale else 1f
    val cappedVisualSp = 16f * safeFontScale.coerceAtMost(1.15f)
    val chars = text.length.coerceAtLeast(1)
    // Bytesized hat exakt 0,5 em Laufweite je Zeichen; Material3 addiert bis zu 0,5 sp Zeichenabstand.
    val letterSpacingDp = chars * 0.5f * safeFontScale
    val availableDp = (maxWidth.value - letterSpacingDp - 2f).coerceAtLeast(24f)
    val fittedVisualSp = (availableDp / (chars * 0.54f)).coerceAtLeast(8f)
    return (minOf(cappedVisualSp, fittedVisualSp) / safeFontScale).sp
}

internal data class ReadyGoalHeadlineLayout(
    val text: String,
    val fontSize: TextUnit
)

internal fun readyGoalHeadlineLayout(
    availableWidth: Dp,
    text: String,
    fontScale: Float,
    preferSingleLine: Boolean = false
): ReadyGoalHeadlineLayout {
    val bound = bindSpacedPunctuation(text)
    val safeScale = safeFontScale(fontScale)
    val sep = bound.indexOf(" — ")
    if (sep > 0) {
        val singleLineSize = singleLineFitSize(
            availableWidth = availableWidth,
            text = bound,
            fontScale = fontScale,
            baseSp = 15f,
            minSp = 1f
        )
        val singleLineThresholdSp = if (preferSingleLine) 10.5f else 12.5f
        if (singleLineSize.value * safeScale >= singleLineThresholdSp) {
            return ReadyGoalHeadlineLayout(text = bound, fontSize = singleLineSize)
        }
        val head = bound.substring(0, sep)
        val body = bound.substring(sep + 3)
        val longestLine = if (head.length >= body.length) head else body
        return ReadyGoalHeadlineLayout(
            text = "$head\n$body",
            fontSize = singleLineFitSize(
                availableWidth = availableWidth,
                text = longestLine,
                fontScale = fontScale,
                baseSp = 15f,
                minSp = 10.5f
            )
        )
    }
    return ReadyGoalHeadlineLayout(
        text = bound,
        fontSize = singleLineFitSize(
            availableWidth = availableWidth,
            text = bound,
            fontScale = fontScale,
            baseSp = 15f,
            minSp = 10.5f
        )
    )
}

internal data class ReadyBottomBandLayout(
    val compact: Boolean,
    val goalBottomPadding: Dp,
    val goalLayout: ReadyGoalHeadlineLayout?,
    val showHint: Boolean,
    val hintFontSize: TextUnit,
    val hintMaxLines: Int
)

internal fun resolveReadyBottomBandLayout(
    viewportWidth: Dp,
    viewportHeight: Dp,
    topInset: Dp,
    bottomInset: Dp,
    hint: String,
    goalHeadlineText: String?,
    fontScale: Float
): ReadyBottomBandLayout {
    val safeScale = safeFontScale(fontScale)
    val safeTopInset = topInset.coerceAtLeast(0.dp)
    val safeBottomInset = bottomInset.coerceAtLeast(0.dp)
    val innerHeight = (viewportHeight - safeTopInset - safeBottomInset).coerceAtLeast(0.dp)
    val compact = innerHeight < COMPACT_HEIGHT
    val area = readyHintArea(Size(viewportWidth.value.coerceAtLeast(1f), viewportHeight.value.coerceAtLeast(1f)))
    val areaTopDp = area.top.dp
    val areaWidthDp = area.width.dp
    val boundHint = bindSpacedPunctuation(hint)
    val stdPadding = if (compact) 72.dp else 84.dp

    if (goalHeadlineText == null) {
        val availH = (viewportHeight - areaTopDp - (safeBottomInset + TASTER_BAR_HEIGHT_DP.dp + 8.dp))
            .coerceAtLeast(24.dp)
        val hintSize = readyHintFontSize(
            availableWidth = areaWidthDp,
            availableHeight = availH,
            text = boundHint,
            compact = compact,
            goalVisible = false,
            fontScale = fontScale
        )
        return ReadyBottomBandLayout(
            compact = compact,
            goalBottomPadding = stdPadding,
            goalLayout = null,
            showHint = true,
            hintFontSize = hintSize,
            hintMaxLines = 2
        )
    }

    fun estimateGoalHeightDp(layout: ReadyGoalHeadlineLayout): Dp {
        val lines = if ('\n' in layout.text) 2 else 1
        val visualSp = layout.fontSize.value * safeScale
        return (lines * visualSp * PROPORTIONAL_LINE_HEIGHT_FACTOR + 6f + 5f + 12f).dp
    }

    fun canFitSingleLineHint(maxHeightDp: Dp): TextUnit? {
        if (maxHeightDp.value < 9.5f * PROPORTIONAL_LINE_HEIGHT_FACTOR) return null
        val oneLine = singleLineFitSize(
            availableWidth = areaWidthDp,
            text = boundHint,
            fontScale = fontScale,
            baseSp = if (compact) 16f else 18f,
            minSp = 1f,
            maxFontScale = 1.2f
        )
        val widthVisual = oneLine.value * safeScale
        val heightVisual = maxHeightDp.value / PROPORTIONAL_LINE_HEIGHT_FACTOR
        val resolvedVisual = minOf(widthVisual, heightVisual)
        return if (resolvedVisual >= 9.5f) (resolvedVisual / safeScale).sp else null
    }

    val goalAvailWidth = (viewportWidth - 60.dp).coerceAtLeast(120.dp)
    val stdGoal = readyGoalHeadlineLayout(goalAvailWidth, goalHeadlineText, fontScale, preferSingleLine = false)
    val stdGoalTop = viewportHeight - safeBottomInset - stdPadding - estimateGoalHeightDp(stdGoal)
    val stdGap = stdGoalTop - areaTopDp - 4.dp
    if (stdGap >= 28.dp) {
        val hintSize = readyHintFontSize(
            availableWidth = areaWidthDp,
            availableHeight = stdGap,
            text = boundHint,
            compact = compact,
            goalVisible = true,
            fontScale = fontScale
        )
        return ReadyBottomBandLayout(
            compact = compact,
            goalBottomPadding = stdPadding,
            goalLayout = stdGoal,
            showHint = true,
            hintFontSize = hintSize,
            hintMaxLines = 2
        )
    }

    val tightPadding = 68.dp
    val tightGoal = readyGoalHeadlineLayout(goalAvailWidth, goalHeadlineText, fontScale, preferSingleLine = true)
    val tightGoalTop = viewportHeight - safeBottomInset - tightPadding - estimateGoalHeightDp(tightGoal)
    val tightGap = tightGoalTop - areaTopDp - 4.dp
    val minTwoLineDp = (2f * 9.5f * PROPORTIONAL_LINE_HEIGHT_FACTOR).dp
    if (tightGap >= minTwoLineDp) {
        val hintSize = readyHintFontSize(
            availableWidth = areaWidthDp,
            availableHeight = tightGap,
            text = boundHint,
            compact = compact,
            goalVisible = true,
            fontScale = fontScale
        )
        return ReadyBottomBandLayout(
            compact = compact,
            goalBottomPadding = tightPadding,
            goalLayout = tightGoal,
            showHint = true,
            hintFontSize = hintSize,
            hintMaxLines = 2
        )
    }

    val singleLineSize = canFitSingleLineHint(tightGap)
    return if (singleLineSize != null) {
        ReadyBottomBandLayout(
            compact = compact,
            goalBottomPadding = tightPadding,
            goalLayout = tightGoal,
            showHint = true,
            hintFontSize = singleLineSize,
            hintMaxLines = 1
        )
    } else {
        ReadyBottomBandLayout(
            compact = compact,
            goalBottomPadding = tightPadding,
            goalLayout = tightGoal,
            showHint = false,
            hintFontSize = 16.sp,
            hintMaxLines = 1
        )
    }
}

/**
 * Der Startbildschirm. Er zeigt bewusst nur noch acht Dinge: Titel,
 * Rekord, den Hinweis unter dem Ring, das Zahnrad, die drei Knöpfe und die
 * eine Ziel-Zeile.
 *
 * Alles, was vorher hier stand und nur selten gebraucht wird, ist
 * umgezogen: Ton, Erinnerung, Hilfe, Werbe-Kauf und Datenschutz in das
 * Einstellungs-Overlay hinter dem Zahnrad, die Rangliste in die
 * Statistik. Die Daily-Serie hängt als Abzeichen am DAILY-Knopf, und
 * statt Versuchszähler und Tageswerten trägt eine einzige Zeile mit
 * Balken das nächste Ziel — dieselbe Rechnung wie im Game-Over.
 */
@Composable
fun ReadyOverlay(
    bestScore: Int,
    hint: String,
    dailyStreak: Int,
    // Ist der Tageslauf von heute schon gespielt? Daran hängt die Serie,
    // also muss man es dem DAILY-Taster ansehen.
    dailyDone: Boolean = false,
    // Das nächstliegende offene Ziel — null, wenn alles gesammelt ist.
    // Dann fällt die Zeile ersatzlos weg: Es gibt nichts mehr zu zeigen.
    goal: Goal?,
    onDaily: () -> Unit,
    onSkins: () -> Unit,
    onStats: () -> Unit,
    onSettings: () -> Unit,
    // Versteckte Diagnose: langer Druck auf den Titel blendet den
    // Klartext-Zustand von Werbung und Kauf ein. Nach aussen sieht
    // "keine Einwilligung" genauso aus wie "keine Anzeige verfuegbar" —
    // ohne Rechner ist das sonst nicht auseinanderzuhalten. Ein langer
    // Druck auf eine Ueberschrift passiert niemandem versehentlich.
    diagnostics: String? = null,
    onToggleDiagnostics: () -> Unit = {},
    // Gibt es in der Sammlung etwas Neues, das noch niemand angesehen
    // hat? Bis AP-15 ohne Wirkung (Plan 8.3).
    collectionHasNew: Boolean = false,
    // Platz für ein Banner unter Titel und Rekord ("NEUE WELTEN: …").
    // Leer, solange niemand etwas hineinreicht (Plan 8.3).
    banner: @Composable () -> Unit = {},
    // DAILY ist scharf: Der nächste Lauf ist der Tageslauf (Plan 8.6 #4).
    dailyArmed: Boolean = false,
    // Die Zielzeile fällt während der Stützräder weg (Plan 8.6 #7).
    goalHidden: Boolean = false,
    // Offene Tagesaufgaben (ab v2.36): als Zahl am STATISTIK-Taster, in
    // derselben Ecke wie die Serie am DAILY-Taster. 0 = kein Abzeichen.
    missionsOpen: Int = 0,
    onLeaderboard: (() -> Unit)? = null,
    systemBarsInsets: WindowInsets = WindowInsets.systemBars
) {

    // Die Taster-Leiste zeichnet bis an den physischen Bildschirmrand,
    // deshalb liegt sie außerhalb des Inset-Paddings — alles andere bleibt
    // wie bisher innerhalb der Systemleisten.
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val viewportWidth = maxWidth
        val viewportHeight = maxHeight
        val insetsPadding = systemBarsInsets.asPaddingValues()
        val topInset = insetsPadding.calculateTopPadding()
        val bottomInset = insetsPadding.calculateBottomPadding()
        val rawFontScale = LocalDensity.current.fontScale
        val goalText = if (goal != null && !goalHidden) goalHeadline(goal) else null
        val bottomBand = resolveReadyBottomBandLayout(
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            topInset = topInset,
            bottomInset = bottomInset,
            hint = hint,
            goalHeadlineText = goalText,
            fontScale = rawFontScale
        )
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(systemBarsInsets)
        ) {
            // Ein Zahnrad statt dreier Einzel-Icons: Ton, Erinnerung und Hilfe
            // sind Einstellungen, keine Spielzüge — sie gehören hinter eine Tür.
            // Derselbe Eckknopf wie das X der Overlays: Öffnet man die
            // Einstellungen, liegt das X genau hier.
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(CORNER_BUTTON_PADDING),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onLeaderboard != null) {
                    CornerButton(
                        icon = PixelIcon.TROPHY,
                        contentDescription = stringResource(Res.string.leaderboard),
                        onClick = onLeaderboard
                    )
                }
                CornerButton(
                    icon = PixelIcon.SLIDERS,
                    contentDescription = stringResource(Res.string.settings),
                    onClick = onSettings
                )
            }

            // Auf kurzen Bildschirmen (720×1280) reicht der Ring bis dicht
            // unter den Titel. Die Titelspalte rückt dann nach oben und der
            // Titel wird kleiner, damit Rekord und Welten-Banner über
            // „NOCH NICHT“ und der Hand enden (Plan 8.5 AP-22).
            val compact = bottomBand.compact
            val availableWidth = maxWidth
            val fontScale = safeFontScale(rawFontScale)
            val textScale = fontScale.coerceAtMost(1.2f) / fontScale
            val currentOnToggleDiagnostics by rememberUpdatedState(onToggleDiagnostics)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = if (compact) 8.dp else 80.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.heightIn(min = if (compact) COMPACT_HEADER_MIN_HEIGHT else 0.dp)
                ) {
                    val hasTwoTopButtons = onLeaderboard != null
                    val titleSize = readyTitleFontSize(availableWidth, compact, fontScale, hasTwoTopButtons)
                    Text(
                        // "DOTTIE." ist mit 7 Zeichen schmal genug für die vollen
                        // 64.sp — auch auf 360-dp-Displays ohne Umbruch.
                        text = "DOTTIE.",
                        style = ScoreShadowStyle,
                        fontSize = titleSize,
                        lineHeight = proportionalLineHeight(titleSize, factor = 1.08f),
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .then(
                                if (compact && hasTwoTopButtons) {
                                    Modifier.padding(start = 16.dp, end = 132.dp)
                                } else {
                                    Modifier.padding(horizontal = if (compact) 76.dp else 16.dp)
                                }
                            )
                            .pointerInput(Unit) {
                                detectTapGestures(onLongPress = { currentOnToggleDiagnostics() })
                            }
                    )
                    if (bestScore > 0) {
                        val bestText = bindSpacedPunctuation(stringResource(Res.string.best_score, bestScore))
                        val bestSize = readyBestScoreFontSize(
                            availableWidth,
                            compact,
                            bestText,
                            rawFontScale,
                            hasTwoTopButtons
                        )
                        // Mit Kontur: Auf hohen Telefonen zieht die kleine
                        // Wolke genau hinter dieser Zeile durch.
                        OutlinedText(
                            text = bestText,
                            fontSize = bestSize,
                            lineHeight = proportionalLineHeight(bestSize, factor = 1.12f),
                            color = Color.White,
                            modifier = if (compact && hasTwoTopButtons) {
                                Modifier.padding(start = 16.dp, end = 132.dp)
                            } else {
                                Modifier.padding(horizontal = if (compact) 76.dp else 24.dp)
                            }
                        )
                    }
                }
                if (diagnostics != null) {
                    val diagSize = (11f * textScale).sp
                    Text(
                        text = diagnostics,
                        fontFamily = Bytesized,
                        fontSize = diagSize,
                        lineHeight = proportionalLineHeight(diagSize),
                        color = Color.White.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 6.dp, start = 16.dp, end = 16.dp)
                    )
                }
                // == AP-15 sammlung ==
                banner()
                // == /AP-15 ==
            }

            // Eine Zeile statt einer Zahlenwand: der eine Grund, gleich noch
            // einmal zu spielen. Sie steht dort, wo früher die Knopfreihe
            // schwebte — die Achse bleibt dabei, "MEDAILLE 199/200" allein
            // läse sich als Medaillen.
            val goalLayout = bottomBand.goalLayout
            if (goal != null && goalLayout != null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = bottomBand.goalBottomPadding)
                ) {
                    // Dunkler Pixel-Untergrund wie bei den Schildern im
                    // Game-Over: Die Zeile liegt ueber Grasnarbe, Huegeln
                    // oder Schnee und bleibt so in jeder Welt klar lesbar.
                    Text(
                        text = goalLayout.text,
                        style = ScoreShadowStyle,
                        fontSize = goalLayout.fontSize,
                        lineHeight = proportionalLineHeight(goalLayout.fontSize),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .background(OutlineColor.copy(alpha = 0.72f))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    GoalBar(
                        fraction = goal.fraction,
                        modifier = Modifier.width(minOf(244.dp, (availableWidth - 32.dp).coerceAtLeast(160.dp)))
                    )
                }
            }
        }

        // Der Hinweis steht unter dem Ring, ohne Blinken (Plan 3.1): Ein
        // blinkender Text sagt „jetzt tippen“, und genau das soll man
        // hier nicht blind tun. Die Fläche rechnet sich aus derselben
        // Bildgröße wie die Kreisbahn (readyHintArea), deshalb liegt er
        // außerhalb des Inset-Paddings, wie der Ring selbst.
        if (bottomBand.showHint) {
            ReadyHint(
                hint = hint,
                hintFontSize = bottomBand.hintFontSize,
                maxLines = bottomBand.hintMaxLines
            )
        }

        // Drei Taster statt dreier schwebender Knöpfe: Die Statistik
        // gehört auf den Startscreen, nicht in ein Untermenü — sie ist
        // der Grund, den nächsten Lauf zu starten.
        TasterBar(
            dailyStreak = dailyStreak,
            dailyDone = dailyDone,
            dailyArmed = dailyArmed,
            collectionHasNew = collectionHasNew,
            missionsOpen = missionsOpen,
            onDaily = onDaily,
            onSkins = onSkins,
            onStats = onStats,
            bottomInset = bottomInset,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

/**
 * Die Taster-Leiste am unteren Bildschirmrand: drei gleich breite Felder,
 * randlos von ganz links bis ganz rechts, nur durch Outline-Linien
 * getrennt — wie Taster an einem Gerät. Sie zeichnet unter die
 * Systemleiste (Edge-to-Edge); deren Höhe landet als Innenabstand unter
 * der Beschriftung, damit die Fläche bis an den Rand reicht, der Text
 * aber über der Gesten-Zone steht.
 */
@Composable
private fun TasterBar(
    dailyStreak: Int,
    dailyDone: Boolean,
    dailyArmed: Boolean,
    collectionHasNew: Boolean,
    missionsOpen: Int,
    onDaily: () -> Unit,
    onSkins: () -> Unit,
    onStats: () -> Unit,
    bottomInset: Dp,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier.fillMaxWidth().height(TASTER_BAR_HEIGHT_DP.dp + bottomInset)) {
        // DAILY ist sandfarben wie die anderen Taster und kein zweites
        // „Spielen“ mehr (Plan 7.2). Scharf geschaltet trägt er das Gelb
        // des Vogels und sagt es: DAILY: AN.
        Taster(
            text = if (dailyArmed) stringResource(Res.string.start_daily_armed)
            else stringResource(Res.string.daily),
            onClick = onDaily,
            backgroundColor = if (dailyArmed) DailyArmedColor else PanelSand,
            bottomInset = bottomInset,
            selected = dailyArmed,
            modifier = Modifier.weight(1f)
        ) {
            // Die laufende Serie hängt als Abzeichen am Taster, zu dem sie
            // gehört. Sie rückt in die Ecke hinein: Am Bildschirmrand gibt
            // es kein Außen mehr, über das sie wie früher hinausragen
            // könnte, ohne abgeschnitten zu werden.
            // Rot heißt „heute noch offen“, Gold mit Haken „erledigt“.
            // Ohne Serie steht nur etwas da, wenn es den Haken gibt.
            if (dailyStreak >= 1 || dailyDone) {
                StreakBadge(
                    days = dailyStreak,
                    done = dailyDone,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 5.dp, end = 5.dp)
                )
            }
        }
        Taster(
            text = stringResource(Res.string.collection),
            onClick = onSkins,
            backgroundColor = PanelSand,
            bottomInset = bottomInset,
            divider = true,
            modifier = Modifier.weight(1f)
        ) {
            // == AP-15 sammlung ==
            // Roter Punkt, solange in der Sammlung etwas NEU ist — in
            // derselben Ecke, in der am DAILY-Taster die Serie hängt.
            if (collectionHasNew) {
                NewDot(
                    contentDescription = stringResource(Res.string.collection_new),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 6.dp, end = 6.dp)
                )
            }
            // == /AP-15 ==
        }
        Taster(
            text = stringResource(Res.string.stats),
            onClick = onStats,
            backgroundColor = PanelSand,
            bottomInset = bottomInset,
            divider = true,
            modifier = Modifier.weight(1f)
        ) {
            // Die offenen Tagesaufgaben: dasselbe Abzeichen wie die Serie,
            // nur mit der Zahl dessen, was heute noch zu tun ist. Sind alle
            // erledigt, verschwindet es — der gewollte Endzustand des Tages.
            if (missionsOpen > 0) {
                CountBadge(
                    count = missionsOpen,
                    description = stringResource(Res.string.missions_badge_cd, missionsOpen),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 5.dp, end = 5.dp)
                )
            }
        }
    }
}

/**
 * Ein Feld der [TasterBar]: Fläche, Oberkante, links optional die
 * Trennlinie zum Nachbarn. Unter- und Seitenkanten gibt es nicht — die
 * Leiste endet am Bildschirmrand, nicht an einem Rahmen.
 *
 * Gedrückt wie die übrigen Pixel-Knöpfe (Plan 7.2): keine Material-Welle,
 * ein Haptik-Tick über [pixelPressable], und das Feld sinkt ein — die
 * Fläche dunkelt um eine Stufe ab und die Beschriftung rutscht um den
 * Pixelschatten nach unten. Auch die Game-Over-Leiste baut darauf auf.
 *
 * @param enabled Ist das Feld gesperrt, löst ein Tap nichts aus. Er wird
 *   dabei aber nicht verbraucht (siehe [pixelPressable]); wer ihn
 *   schlucken will, muss das außen tun.
 */
@Composable
internal fun Taster(
    text: String,
    onClick: () -> Unit,
    backgroundColor: Color,
    bottomInset: Dp,
    modifier: Modifier = Modifier,
    divider: Boolean = false,
    enabled: Boolean = true,
    selected: Boolean? = null,
    badge: @Composable BoxScope.() -> Unit = {}
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = modifier
            .fillMaxHeight()
            .pixelPressable(
                enabled = enabled,
                interactionSource = interactionSource,
                onClick = onClick
            )
            .then(
                if (selected != null) Modifier.semantics { this.selected = selected } else Modifier
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val border = 4.dp.toPx()
            drawRect(color = backgroundColor)
            // Die Fläche unter Oberkante und Trennlinie bekommt dieselbe
            // Bevel-Kante wie die Pixel-Knöpfe, gedrückt mit umgekehrtem
            // Licht. Die Abdunklung liegt danach darüber, über Fläche und
            // Kante zugleich — das ganze Feld sinkt eine Stufe ein.
            val links = if (divider) border else 0f
            drawFaceBevel(
                base = backgroundColor,
                topLeft = Offset(links, border),
                size = Size(size.width - links, size.height - border),
                edge = UI_BEVEL_EDGE.toPx(),
                pressed = pressed
            )
            if (pressed) drawRect(color = OutlineColor.copy(alpha = TASTER_PRESSED_SHADE))
            drawRect(color = OutlineColor, size = Size(size.width, border))
            if (divider) drawRect(color = OutlineColor, size = Size(border, size.height))
        }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 6.dp, end = 6.dp, top = 12.dp, bottom = bottomInset)
                .offset(y = if (pressed) PIXEL_SHADOW else 0.dp),
            contentAlignment = Alignment.Center
        ) {
            val fontScale = LocalDensity.current.fontScale
            val size = tasterLabelFontSize(maxWidth, text, fontScale)
            Text(
                text = text,
                fontFamily = Bytesized,
                fontSize = size,
                lineHeight = proportionalLineHeight(size),
                color = TextDark,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset(y = if (pressed) PIXEL_SHADOW else 0.dp)
        ) {
            badge()
        }
    }
}

/** Unter dieser Höhe rückt die Titelspalte zusammen (720×1280 sind 640 dp). */
private val COMPACT_HEIGHT = 700.dp

/**
 * „TIPPE, WENN DER PUNKT IM GRÜNEN IST“ in der Fläche aus
 * [readyHintArea]: unter dem Ring, ohne Ring, Zone und Vogel zu berühren.
 */
@Composable
private fun ReadyHint(
    hint: String,
    hintFontSize: TextUnit,
    maxLines: Int
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val area = with(density) { readyHintArea(Size(maxWidth.toPx(), maxHeight.toPx())) }
        val areaTopDp = with(density) { area.top.toDp() }
        val areaWidthDp = with(density) { area.width.toDp() }
        val areaMinHeightDp = with(density) { area.height.toDp() }
        val boundHint = bindSpacedPunctuation(hint)
        with(density) {
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier
                    .offset(x = area.left.toDp(), y = areaTopDp)
                    .width(areaWidthDp)
                    .heightIn(min = areaMinHeightDp)
            ) {
                Text(
                    text = boundHint,
                    style = ScoreShadowStyle,
                    fontSize = hintFontSize,
                    lineHeight = proportionalLineHeight(hintFontSize),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = maxLines,
                    softWrap = maxLines > 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Wie stark ein gedrückter Taster abdunkelt: eine Stufe, kein Schatten-Loch. */
private const val TASTER_PRESSED_SHADE = 0.14f

/**
 * Das Serien-Abzeichen an der Ecke des DAILY-Knopfs: dunkler Pixelrahmen,
 * darin die Zahl der Tage. Rot, solange der heutige Lauf offen ist; golden
 * mit Haken, sobald er gespielt ist. Der Haken trägt den Unterschied auch
 * für alle, die Rot und Gold schlecht auseinanderhalten. Dreistellige
 * Serien gibt es praktisch nicht, deshalb reicht ein kleines Feld.
 */
@Composable
private fun StreakBadge(days: Int, done: Boolean, modifier: Modifier = Modifier) {
    if (!done) {
        CountBadge(count = days, description = streakLabel(days), modifier = modifier)
        return
    }
    val doneText = stringResource(Res.string.daily_done_cd)
    BadgeBox(color = DailyDoneColor, modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (days >= 1) {
                val description = streakLabel(days)
                BadgeNumber(
                    count = days,
                    color = TextDark,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = description }
                )
            }
            PixelCheck(
                modifier = Modifier
                    .padding(start = if (days >= 1) 0.dp else 5.dp, end = 5.dp)
                    .semantics { contentDescription = doneText }
            )
        }
    }
}

/** Das rote Zahlen-Abzeichen am Taster — für Serie und offene Aufgaben. */
@Composable
private fun CountBadge(count: Int, description: String, modifier: Modifier = Modifier) {
    BadgeBox(
        color = RecordRed,
        modifier = modifier.clearAndSetSemantics { contentDescription = description }
    ) {
        BadgeNumber(count = count, color = Color.White)
    }
}

/** Das Feld der Abzeichen: Pixelrahmen in der Konturfarbe, Kern in [color]. */
@Composable
private fun BadgeBox(color: Color, modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = modifier
            .height(20.dp)
            .widthIn(min = 20.dp)
            .drawBehind {
                val border = 2.dp.toPx()
                drawRect(color = OutlineColor)
                val innerW = size.width - 2 * border
                val innerH = size.height - 2 * border
                if (innerW > 0f && innerH > 0f) {
                    drawRect(
                        color = color,
                        topLeft = Offset(border, border),
                        size = Size(innerW, innerH)
                    )
                }
            },
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
private fun BadgeNumber(count: Int, color: Color, modifier: Modifier = Modifier) {
    val fontScale = safeFontScale(LocalDensity.current.fontScale)
    val countSize = (12f * fontScale.coerceAtMost(1.15f) / fontScale).sp
    Text(
        text = count.toString(),
        fontFamily = Bytesized,
        fontSize = countSize,
        lineHeight = proportionalLineHeight(countSize, factor = 1.08f),
        color = color,
        maxLines = 1,
        softWrap = false,
        modifier = modifier.padding(horizontal = 4.dp)
    )
}

/** Ein Haken aus ganzen Blöcken — die Pixelschrift hat kein Häkchen. */
@Composable
private fun PixelCheck(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(width = 10.dp, height = 8.dp)) {
        val block = 2.dp.toPx()
        PIXEL_CHECK.forEachIndexed { row, line ->
            line.forEachIndexed { col, mark ->
                if (mark == '#') {
                    drawRect(
                        color = TextDark,
                        topLeft = Offset(col * block, row * block),
                        size = Size(block, block)
                    )
                }
            }
        }
    }
}

private val PIXEL_CHECK = listOf(
    "....#",
    "...##",
    "#.##.",
    ".##.."
)

private val DailyDoneColor = Color(FrameTone.GOLD.argb)
