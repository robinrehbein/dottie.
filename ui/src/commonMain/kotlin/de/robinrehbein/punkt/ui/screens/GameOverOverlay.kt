package de.robinrehbein.punkt.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.robinrehbein.punkt.game.CardFrame
import de.robinrehbein.punkt.game.Goal
import de.robinrehbein.punkt.game.MedalPaint
import de.robinrehbein.punkt.game.Twist
import de.robinrehbein.punkt.ui.components.PixelButton
import de.robinrehbein.punkt.ui.data.RunUnlock
import de.robinrehbein.punkt.ui.data.unlockLines
import de.robinrehbein.punkt.ui.resources.Res
import de.robinrehbein.punkt.ui.resources.collection_new_world
import de.robinrehbein.punkt.ui.resources.daily
import de.robinrehbein.punkt.ui.resources.game_over
import de.robinrehbein.punkt.ui.resources.medal
import de.robinrehbein.punkt.ui.resources.medal_next
import de.robinrehbein.punkt.ui.resources.menu
import de.robinrehbein.punkt.ui.resources.new_daily_best
import de.robinrehbein.punkt.ui.resources.new_medal
import de.robinrehbein.punkt.ui.resources.new_record
import de.robinrehbein.punkt.ui.resources.new_skin_unlocked
import de.robinrehbein.punkt.ui.resources.points_label
import de.robinrehbein.punkt.ui.resources.record_label
import de.robinrehbein.punkt.ui.resources.share
import de.robinrehbein.punkt.ui.resources.tap_retry
import de.robinrehbein.punkt.ui.resources.taunts_close
import de.robinrehbein.punkt.ui.resources.taunts_default
import de.robinrehbein.punkt.ui.resources.taunts_low
import de.robinrehbein.punkt.ui.resources.taunts_zero
import de.robinrehbein.punkt.ui.resources.today_score
import de.robinrehbein.punkt.ui.resources.unlock_frame
import de.robinrehbein.punkt.ui.resources.unlock_skin
import de.robinrehbein.punkt.ui.resources.unlock_sound
import de.robinrehbein.punkt.ui.text.frameTitle
import de.robinrehbein.punkt.ui.text.medalName
import de.robinrehbein.punkt.ui.text.sceneTitle
import de.robinrehbein.punkt.ui.text.skinTitle
import de.robinrehbein.punkt.ui.text.soundTitle
import de.robinrehbein.punkt.ui.theme.Bytesized
import de.robinrehbein.punkt.ui.world.DotBody
import de.robinrehbein.punkt.ui.world.OutlineColor
import de.robinrehbein.punkt.ui.world.PanelSand
import de.robinrehbein.punkt.ui.world.RecordRed
import de.robinrehbein.punkt.ui.world.TextDark
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

// Das Game-Over mit Spott-Texten. Bis v2.27 Teil einer gemeinsamen
// Overlay-Datei (aufgeteilt nach Plan 8.4). Das „?“ oben rechts ist weg
// (Plan 7.3): Todesursache und Twist-Lektion erklären den Tod, die Hilfe
// liegt in den Einstellungen.

@Composable
fun GameOverOverlay(
    score: Int,
    bestScore: Int,
    isNewRecord: Boolean,
    taunt: String,
    daily: Boolean,
    dailyBest: Int,
    dailyStreak: Int,
    /** Ein Saison-Skin ist dazugekommen — alles andere steht in [unlocks]. */
    skinUnlocked: Boolean,
    newMedal: Boolean,
    /**
     * Der Twist, den dieser Lauf freigeschaltet hat und der noch nie
     * erklärt wurde — null, wenn es nichts zu erklären gibt (siehe
     * TwistLessons). Höchstens einer je Game-Over.
     */
    newTwist: Twist?,
    // Das nächstliegende offene Ziel — null, wenn alles gesammelt ist.
    goal: Goal?,
    /** null = diese Plattform kann nicht teilen; dann faellt der Knopf weg. */
    onShare: (() -> Unit)?,
    onMenu: () -> Unit,
    /**
     * Der Rahmen um die Punkte-Box — der, den auch die geteilte Karte
     * traegt. Die Vorgabe ist der Bestand: Wer diese Zeile nicht setzt,
     * bekommt das Panel von vorher.
     */
    cardFrame: CardFrame = CardFrame.SCHLICHT,
    /** Bester Daily-Lauf des Tages, siehe [showsNewDailyBest]. */
    newDailyBest: Boolean = false,
    /** Welten, Skins, Töne und Rahmen, die dieser Lauf geöffnet hat. */
    unlocks: List<RunUnlock> = emptyList(),
    /**
     * Platz direkt unter "GAME OVER", etwa für die Todesursache in klein
     * (Plan 3.2, AP-11). Leer, solange niemand etwas hineinreicht.
     */
    cause: @Composable () -> Unit = {},
    /**
     * Die Leiste unten ist gesperrt: blass, und Taps auf ihr verpuffen,
     * statt als Neustart durchzuschlagen (Plan 7.1, 8.6 #13). GameScreen
     * setzt das, solange `game.elapsed < GAME_OVER_BAR_LOCK_SECONDS` in OVER.
     */
    barLocked: Boolean = false,
    restartLocked: Boolean = false,
    /**
     * Zeilen unter den Feiern (ab v2.36): erledigte Tagesaufgaben und ein
     * eingesetzter Serien-Joker. Belohnung wie Medaille und Skin, deshalb
     * im selben Block.
     */
    extras: @Composable () -> Unit = {},
    /**
     * Optionaler dezenter Remove-Ads-Hinweis direkt ueber der unteren
     * Game-Over-Leiste — teilt sich den Tap-Schutz waehrend [barLocked].
     */
    removeAdsNudge: @Composable () -> Unit = {}
) {
    val blinkAlpha = rememberInfiniteTransition(label = "overBlink").animateFloat(
        initialValue = 1f,
        targetValue = 0.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "overBlinkAlpha"
    )

    // Wie im Startbildschirm zeichnet die Leiste bis an den physischen
    // Rand; oberer Inhalt liegt in weight(1f) davor, damit kurze Displays
    // auch mit Nudge, Twist-Lektion und Feier-Zeilen nie überlappen.
    Column(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
        ) {
            val compact = maxHeight < GAME_OVER_COMPACT_HEIGHT
            val availableWidth = maxWidth
            val narrow = availableWidth < 320.dp
            // Oben verankert statt zentriert: Jede Zusatzzeile (Medaille, Skin,
            // Twist, Ziel) wächst nach unten und schiebt nichts mehr, was man
            // sich merken muss. Alles hier oben heißt „nochmal“.
            //
            // „NOCHMAL“ steht außerhalb des rollenden Teils: Kommt auf einem
            // kleinen Bildschirm alles auf einmal, wird darüber erst
            // verkleinert und dann gerollt — die Zeile selbst bleibt sichtbar.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(bottom = if (compact) 6.dp else 12.dp)
            ) {
                BoxWithConstraints(modifier = Modifier.weight(1f, fill = false)) {
                    val roomForLines = maxHeight
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .shrinkToHeight(roomForLines)
                            .padding(top = if (compact) 10.dp else GAME_OVER_TOP)
                    ) {
                        val rawFontScale = LocalDensity.current.fontScale
                        val safeFontScale = if (rawFontScale.isFinite() && rawFontScale > 0f) rawFontScale else 1f
                        val textScale = safeFontScale.coerceAtMost(1.2f) / safeFontScale
                        val gameOverText = stringResource(Res.string.game_over)
                        val titleSize = singleLineFitSize(
                            availableWidth = availableWidth - 32.dp,
                            text = gameOverText,
                            fontScale = rawFontScale,
                            baseSp = if (compact) 34f else 48f,
                            minSp = 22f
                        )
                        Text(
                            text = gameOverText,
                            style = ScoreShadowStyle,
                            fontSize = titleSize,
                            lineHeight = proportionalLineHeight(titleSize, factor = 1.08f),
                            color = Color(0xFFFF8A3C),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        cause()

                        Spacer(modifier = Modifier.height(if (compact) 6.dp else 16.dp))

                        val tier = MedalPaint.forScore(score)
                        val medalLabelText = tier?.let { medalName(it) } ?: stringResource(Res.string.medal)
                        val pointsLabelText = stringResource(Res.string.points_label)
                        val recordLabelText = stringResource(Res.string.record_label)
                        val scoreText = score.toString()
                        val bestText = bestScore.toString()
                        val panelMetrics = gameOverPanelMetrics(
                            availableWidth = availableWidth,
                            compact = compact,
                            cardFrame = cardFrame,
                            medalLabel = medalLabelText,
                            pointsLabel = pointsLabelText,
                            recordLabel = recordLabelText,
                            scoreText = scoreText,
                            bestText = bestText,
                            fontScale = rawFontScale
                        )

                        PixelPanel(
                            frame = cardFrame,
                            horizontalPadding = panelMetrics.horizontalPadding,
                            verticalPadding = if (compact) 12.dp else 24.dp,
                            modifier = Modifier.padding(horizontal = panelMetrics.outerMargin)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.widthIn(max = panelMetrics.leftMaxWidth)
                                ) {
                                    // Medaille ploppt mit kleinem Überschwinger ein.
                                    val pop = remember { Animatable(0f) }
                                    LaunchedEffect(Unit) {
                                        pop.animateTo(
                                            targetValue = 1f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessLow
                                            )
                                        )
                                    }
                                    MedalBadge(
                                        score = score,
                                        badgeSize = panelMetrics.badgeSize,
                                        modifier = Modifier.graphicsLayer {
                                            scaleX = pop.value
                                            scaleY = pop.value
                                        }
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = medalLabelText,
                                        fontFamily = Bytesized,
                                        fontSize = panelMetrics.medalLabelSize,
                                        lineHeight = proportionalLineHeight(panelMetrics.medalLabelSize),
                                        color = TextDark,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    // Nahziel: "NOCH 4 BIS GOLD" — gibt jedem Run ein Ziel.
                                    MedalPaint.next(score)?.let { next ->
                                        Text(
                                            text = stringResource(
                                                Res.string.medal_next,
                                                MedalPaint.threshold(next) - score,
                                                medalName(next)
                                            ),
                                            fontFamily = Bytesized,
                                            fontSize = panelMetrics.medalNextSize,
                                            lineHeight = proportionalLineHeight(panelMetrics.medalNextSize),
                                            color = Color(0xFF6E6342),
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(panelMetrics.columnGap))
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.widthIn(max = panelMetrics.rightMaxWidth)
                                ) {
                                    Text(
                                        text = pointsLabelText,
                                        fontFamily = Bytesized,
                                        fontSize = panelMetrics.metricLabelSize,
                                        lineHeight = proportionalLineHeight(panelMetrics.metricLabelSize),
                                        color = TextDark,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = scoreText,
                                        fontFamily = Bytesized,
                                        fontSize = panelMetrics.metricScoreSize,
                                        lineHeight = proportionalLineHeight(panelMetrics.metricScoreSize, factor = 1.08f),
                                        color = TextDark,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = recordLabelText,
                                        fontFamily = Bytesized,
                                        fontSize = panelMetrics.metricLabelSize,
                                        lineHeight = proportionalLineHeight(panelMetrics.metricLabelSize),
                                        color = if (isNewRecord) RecordRed else TextDark,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = bestText,
                                        fontFamily = Bytesized,
                                        fontSize = panelMetrics.metricScoreSize,
                                        lineHeight = proportionalLineHeight(panelMetrics.metricScoreSize, factor = 1.08f),
                                        color = if (isNewRecord) RecordRed else TextDark,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(if (compact) 8.dp else 12.dp))

                        val headlineLayout = gameOverHeadlineLayout(
                            availableWidth = (availableWidth - 48.dp).coerceAtLeast(24.dp),
                            text = if (isNewRecord) stringResource(Res.string.new_record) else taunt,
                            isNewRecord = isNewRecord,
                            fontScale = rawFontScale
                        )
                        Text(
                            text = headlineLayout.text,
                            style = ScoreShadowStyle,
                            fontSize = headlineLayout.fontSize,
                            lineHeight = proportionalLineHeight(headlineLayout.fontSize),
                            color = if (isNewRecord) Color(0xFFFFE95E) else Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = if (isNewRecord) 1 else 2,
                            softWrap = !isNewRecord,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )

                        if (daily) {
                            Spacer(modifier = Modifier.height(if (compact) 4.dp else 6.dp))
                            val dailyLayout = gameOverDailyLayout(
                                availableWidth = (availableWidth - 48.dp).coerceAtLeast(24.dp),
                                daily = stringResource(Res.string.daily),
                                todayScore = stringResource(Res.string.today_score, dailyBest),
                                streak = if (dailyStreak > 0) streakLabel(dailyStreak) else null,
                                fontScale = rawFontScale
                            )
                            Text(
                                text = dailyLayout.text,
                                style = ScoreShadowStyle,
                                fontSize = dailyLayout.fontSize,
                                lineHeight = proportionalLineHeight(dailyLayout.fontSize),
                                color = DotBody,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 24.dp)
                            )
                        }

                        if (newDailyBest) {
                            CelebrationLine(stringResource(Res.string.new_daily_best), availableWidth, compact)
                        }

                        if (newMedal) {
                            CelebrationLine(stringResource(Res.string.new_medal), availableWidth, compact, minSp = 12f)
                        }

                        // Was der Lauf geöffnet hat, beim Namen: höchstens zwei
                        // Zeilen, der Rest als „+3“ hinter der letzten.
                        if (skinUnlocked) {
                            CelebrationLine(stringResource(Res.string.new_skin_unlocked), availableWidth, compact)
                        }
                        val unlockLines = unlockLines(unlocks, seasonSkin = skinUnlocked)
                        unlockLines.shown.forEachIndexed { i, unlock ->
                            val rest = if (i == unlockLines.shown.lastIndex) unlockLines.more else 0
                            val label = unlockLabel(unlock)
                            CelebrationLine(if (rest > 0) "$label  +$rest" else label, availableWidth, compact)
                        }

                        extras()

                        // Die Twist-Erklärung sitzt UNTER den Feier-Zeilen und ÜBER
                        // dem Ziel-Balken, und das ist der Platz, der den bestehenden
                        // Rhythmus am wenigsten stört: Darüber steht, wie der Lauf
                        // war — Spott oder Rekord, Daily-Stand, Medaille, Skin. Das
                        // ist ein zusammenhängender Block aus Ergebnis und Belohnung,
                        // und eine Lehrzeile mittendrin (oder gar über dem Spott)
                        // würde den Blick vom Ergebnis wegziehen, das man nach dem
                        // Tod zuerst sucht. Darunter steht, was als Nächstes kommt —
                        // dorthin gehört auch der neue Twist, denn er ist keine
                        // Belohnung, sondern eine Ansage für den nächsten Versuch.
                        if (newTwist != null) {
                            Spacer(modifier = Modifier.height(if (compact) 6.dp else 10.dp))
                            TwistLessonShield(newTwist)
                        }

                        // Das nächste Ziel: eine Zeile, ein Balken, mehr nicht. Hier
                        // stirbt gerade jemand und will neu starten — der Fortschritt
                        // soll ihn dabei anschieben, nicht aufhalten.
                        if (goal != null) {
                            val goalText = bindSpacedPunctuation(goalLabel(goal))
                            Spacer(modifier = Modifier.height(if (compact) 6.dp else 10.dp))
                            val goalSize = singleLineFitSize(
                                availableWidth = (availableWidth - 60.dp).coerceAtLeast(120.dp),
                                text = goalText,
                                fontScale = rawFontScale,
                                baseSp = 16f,
                                minSp = 10.5f
                            )
                            Text(
                                text = goalText,
                                style = ScoreShadowStyle,
                                fontSize = goalSize,
                                lineHeight = proportionalLineHeight(goalSize),
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .padding(horizontal = 20.dp)
                                    .background(OutlineColor.copy(alpha = 0.72f))
                                    .padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                            Spacer(modifier = Modifier.height(5.dp))
                            GoalBar(
                                fraction = goal.fraction,
                                modifier = Modifier.width(minOf(220.dp, (availableWidth - 32.dp).coerceAtLeast(160.dp)))
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(if (compact) 8.dp else 24.dp))

                // Kein NOCHMAL-Button: Tap irgendwo startet sofort neu (nach
                // kurzer Wut-Tap-Sperre) — der blinkende Hinweis ist die
                // einzige Restart-Affordanz und darf deshalb auffallen.
                val tapRetryText = stringResource(Res.string.tap_retry)
                val tapRetrySize = singleLineFitSize(
                    availableWidth = (availableWidth - 32.dp).coerceAtLeast(24.dp),
                    text = tapRetryText,
                    fontScale = LocalDensity.current.fontScale,
                    baseSp = if (compact) 22f else 26f,
                    minSp = 14f
                )
                Text(
                    text = tapRetryText,
                    style = ScoreShadowStyle,
                    fontSize = tapRetrySize,
                    lineHeight = proportionalLineHeight(tapRetrySize),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .graphicsLayer {
                            alpha = if (restartLocked) 0f else blinkAlpha.value
                        }
                        .then(if (restartLocked) Modifier.clearAndSetSemantics {} else Modifier)
                )
            }
        }

        val gesperrt by rememberUpdatedState(barLocked)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier.pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (gesperrt) event.changes.forEach { it.consume() }
                        }
                    }
                }
            ) {
                removeAdsNudge()
            }
            GameOverBar(
                onMenu = onMenu,
                onShare = onShare,
                locked = barLocked
            )
        }
    }
}

/**
 * Steht „NEUER TAGESREKORD!“ da? Nicht neben „NEUER REKORD!“: Der
 * größere Titel schließt den kleineren ein. Und nicht, wenn ein Abgleich
 * mit der Uhr im Game-Over einen besseren Lauf von heute nachgereicht hat.
 */
internal fun showsNewDailyBest(beaten: Boolean, isNewRecord: Boolean, score: Int, dailyBest: Int): Boolean =
    beaten && !isNewRecord && score >= dailyBest

/**
 * Verkleinert den Inhalt als Ganzes, bis er in [room] passt, höchstens auf
 * [GAME_OVER_MIN_SCALE] — darunter wäre die kleinste Zeile nicht mehr zu
 * lesen, dann rollt der Rest. Passt alles, ändert sich nichts.
 */
private fun Modifier.shrinkToHeight(room: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val scale = if (placeable.height <= 0) {
        1f
    } else {
        (room.toPx() / placeable.height).coerceIn(GAME_OVER_MIN_SCALE, 1f)
    }
    layout(placeable.width, (placeable.height * scale).roundToInt()) {
        if (scale < 1f) {
            placeable.placeWithLayer(0, 0) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0.5f, 0f)
            }
        } else {
            placeable.place(0, 0)
        }
    }
}

/** Eine goldene Feier-Zeile im Game-Over, immer einzeilig. */
@Composable
private fun CelebrationLine(text: String, availableWidth: Dp, compact: Boolean, minSp: Float = 11f) {
    Spacer(modifier = Modifier.height(if (compact) 4.dp else 6.dp))
    val bound = bindSpacedPunctuation(text)
    val fontSize = singleLineFitSize(
        availableWidth = (availableWidth - 32.dp).coerceAtLeast(24.dp),
        text = bound,
        fontScale = LocalDensity.current.fontScale,
        baseSp = 18f,
        minSp = minSp
    )
    Text(
        text = bound,
        style = ScoreShadowStyle,
        fontSize = fontSize,
        lineHeight = proportionalLineHeight(fontSize),
        color = Color(0xFFFFE95E),
        textAlign = TextAlign.Center,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
private fun unlockLabel(unlock: RunUnlock): String = when (unlock) {
    is RunUnlock.Scene -> stringResource(Res.string.collection_new_world, sceneTitle(unlock.id))
    is RunUnlock.Skin -> stringResource(Res.string.unlock_skin, skinTitle(unlock.id))
    is RunUnlock.Sound -> stringResource(Res.string.unlock_sound, soundTitle(unlock.id))
    is RunUnlock.Frame -> stringResource(Res.string.unlock_frame, frameTitle(unlock.id))
}

internal data class GameOverPanelMetrics(
    val outerMargin: Dp,
    val horizontalPadding: Dp,
    val effectiveHorizontalPadding: Dp,
    val badgeSize: Dp,
    val columnGap: Dp,
    val leftMaxWidth: Dp,
    val rightMaxWidth: Dp,
    val medalLabelSize: TextUnit,
    val medalNextSize: TextUnit,
    val metricLabelSize: TextUnit,
    val metricScoreSize: TextUnit
)

internal fun gameOverPanelMetrics(
    availableWidth: Dp,
    compact: Boolean,
    cardFrame: CardFrame,
    medalLabel: String,
    pointsLabel: String,
    recordLabel: String,
    scoreText: String,
    bestText: String,
    fontScale: Float
): GameOverPanelMetrics {
    val narrow = availableWidth < 320.dp
    val safeScale = safeFontScale(fontScale)
    val textScale = safeScale.coerceAtMost(1.2f) / safeScale
    val outerMargin = if (narrow) 12.dp else 16.dp
    val basePadH = if (narrow) 18.dp else 32.dp
    val effectivePadH = maxOf(panelFrameBorderWidth(cardFrame) + 6.dp, basePadH)
    val innerWidth = (availableWidth - outerMargin * 2 - effectivePadH * 2).coerceAtLeast(140.dp)
    val columnGap = when {
        innerWidth < 210.dp -> 10.dp
        innerWidth < 250.dp -> 14.dp
        else -> 20.dp
    }
    val badgeSize = when {
        innerWidth < 190.dp -> 54.dp
        innerWidth < 220.dp -> 62.dp
        else -> 72.dp
    }
    val leftMaxWidth = minOf(
        if (narrow) 116.dp else 160.dp,
        ((innerWidth - columnGap) * 0.56f).coerceAtLeast(badgeSize + 8.dp)
    )
    val rightMaxWidth = (innerWidth - columnGap - leftMaxWidth).coerceAtLeast(64.dp)
    val medalLabelSize = singleLineFitSize(leftMaxWidth, medalLabel, fontScale, baseSp = 12f, minSp = 8.5f)
    val medalNextSize = ((if (leftMaxWidth < 105.dp) 10f else 11f) * textScale).sp
    val longestLabel = if (pointsLabel.length >= recordLabel.length) pointsLabel else recordLabel
    val metricLabelSize = singleLineFitSize(
        availableWidth = rightMaxWidth,
        text = longestLabel,
        fontScale = fontScale,
        baseSp = if (narrow) 14f else 16f,
        minSp = 9.5f
    )
    val longestScore = if (scoreText.length >= bestText.length) scoreText else bestText
    val metricScoreSize = singleLineFitSize(
        availableWidth = rightMaxWidth,
        text = longestScore,
        fontScale = fontScale,
        baseSp = if (compact && narrow) 28f else if (compact) 32f else 40f,
        minSp = 16f
    )
    return GameOverPanelMetrics(
        outerMargin = outerMargin,
        horizontalPadding = basePadH,
        effectiveHorizontalPadding = effectivePadH,
        badgeSize = badgeSize,
        columnGap = columnGap,
        leftMaxWidth = leftMaxWidth,
        rightMaxWidth = rightMaxWidth,
        medalLabelSize = medalLabelSize,
        medalNextSize = medalNextSize,
        metricLabelSize = metricLabelSize,
        metricScoreSize = metricScoreSize
    )
}

internal data class GameOverHeadlineLayout(
    val text: String,
    val fontSize: TextUnit
)

internal fun gameOverHeadlineLayout(
    availableWidth: Dp,
    text: String,
    isNewRecord: Boolean,
    fontScale: Float
): GameOverHeadlineLayout {
    val bound = bindSpacedPunctuation(text)
    if (isNewRecord) {
        return GameOverHeadlineLayout(
            text = bound,
            fontSize = singleLineFitSize(
                availableWidth = availableWidth,
                text = bound,
                fontScale = fontScale,
                baseSp = 24f,
                minSp = 14f
            )
        )
    }
    val safeScale = safeFontScale(fontScale)
    val cappedVisualSp = 24f * safeScale.coerceAtMost(1.2f)
    val availableDp = availableWidth.value.coerceAtLeast(24f)
    val letterSpacingDp = 0.5f * safeScale
    val longestToken = bound.split(' ').maxOfOrNull { it.length }?.coerceAtLeast(1) ?: 1
    val tokenUsableDp = (availableDp - longestToken * letterSpacingDp).coerceAtLeast(availableDp * 0.5f)
    val tokenVisualSp = tokenUsableDp / (longestToken * 0.52f)
    val chars = bound.length.coerceAtLeast(1)
    val twoLineUsableDp = (availableDp * 1.75f - chars * letterSpacingDp).coerceAtLeast(availableDp)
    val twoLineVisualSp = twoLineUsableDp / (chars * 0.52f)
    val fittedVisualSp = minOf(cappedVisualSp, tokenVisualSp, twoLineVisualSp).coerceAtLeast(14f)
    return GameOverHeadlineLayout(
        text = bound,
        fontSize = (fittedVisualSp / safeScale).sp
    )
}

internal data class GameOverDailyLayout(
    val text: String,
    val fontSize: TextUnit
)

internal fun gameOverDailyLayout(
    availableWidth: Dp,
    daily: String,
    todayScore: String,
    streak: String?,
    fontScale: Float
): GameOverDailyLayout {
    val safeScale = safeFontScale(fontScale)
    val boundDaily = bindSpacedPunctuation(daily)
    val boundToday = bindSpacedPunctuation(todayScore)
    val boundStreak = streak?.let(::bindSpacedPunctuation)
    val prefix = "$boundDaily  ·  $boundToday"
    if (boundStreak == null) {
        return GameOverDailyLayout(
            text = prefix,
            fontSize = singleLineFitSize(
                availableWidth = availableWidth,
                text = prefix,
                fontScale = fontScale,
                baseSp = 16f,
                minSp = 12f
            )
        )
    }
    val singleLine = "$prefix  ·  $boundStreak"
    val singleLineSize = singleLineFitSize(
        availableWidth = availableWidth,
        text = singleLine,
        fontScale = fontScale,
        baseSp = 16f,
        minSp = 1f
    )
    if (singleLineSize.value * safeScale >= 13f) {
        return GameOverDailyLayout(
            text = singleLine,
            fontSize = singleLineSize
        )
    }
    val longestLine = if (prefix.length >= boundStreak.length) prefix else boundStreak
    return GameOverDailyLayout(
        text = "$prefix\n$boundStreak",
        fontSize = singleLineFitSize(
            availableWidth = availableWidth,
            text = longestLine,
            fontScale = fontScale,
            baseSp = 16f,
            minSp = 12f
        )
    )
}

/**
 * Wie lange die Game-Over-Leiste nach dem Aufschlag gesperrt ist, in
 * Spielsekunden (`game.elapsed` in OVER, nicht Echtzeit). Länger als die
 * Neustart-Sperre [de.robinrehbein.punkt.game.TimingGame.RESTART_LOCK_SECONDS]:
 * Wer nach dem Tod wild weitertippt, landet im nächsten Lauf, nicht im
 * Menü oder im Teilen-Dialog (Plan 7.1, 7.5).
 */
const val GAME_OVER_BAR_LOCK_SECONDS = 0.8f

/** Abstand des Game-Over-Inhalts von oben: unter dem „?“ (16 + 48 dp). */
private val GAME_OVER_TOP = 72.dp

/** Unter dieser Resthoehe rueckt das Game-Over kompakter zusammen (720x1280). */
private val GAME_OVER_COMPACT_HEIGHT = 620.dp

/** Kleiner wird das Game-Over nie, auch wenn alle Zeilen auf einmal kommen. */
private const val GAME_OVER_MIN_SCALE = 0.7f

/** Höhe der Leiste ohne Systemleiste, wie die Taster-Leiste im Start. */
private val GAME_OVER_BAR_HEIGHT = 64.dp

/**
 * Die feste Leiste am unteren Rand mit MENÜ links und TEILEN rechts, im
 * Stil der Taster-Leiste des Startbildschirms. Sie steht immer an
 * derselben Stelle, egal wie viele Zeilen das Game-Over darüber hat.
 *
 * Gesperrt schluckt sie jeden Tap selbst, bevor er die Taster oder die
 * Tipp-Geste des Spielbildschirms erreicht (Plan 8.7). Sie sieht dabei
 * aus wie entsperrt: Eine blasse Leiste, die nach 0,8 s aufspringt, wirkte
 * wie ein Flackern.
 * Ob ein Knopf mit `enabled = false` den Tap verbraucht, hängt an der
 * Compose-Version (1.7.3 tut es, ältere nicht); die Leiste verlässt sich
 * nicht darauf, sonst startete ein Wut-Tap auf sie womöglich neu.
 */
@Composable
private fun GameOverBar(
    onMenu: () -> Unit,
    onShare: (() -> Unit)?,
    locked: Boolean,
    modifier: Modifier = Modifier
) {
    val bottomInset = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()
    val gesperrt by rememberUpdatedState(locked)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(GAME_OVER_BAR_HEIGHT + bottomInset)
            .pointerInput(Unit) {
                // Erster Durchgang (Initial): vor den Tastern und vor der
                // Geste außen. Gesperrt wird alles verbraucht — Aufsetzen,
                // Ziehen und Loslassen —, damit nichts davon als Tap zählt.
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (gesperrt) event.changes.forEach { it.consume() }
                    }
                }
            }
    ) {
        Taster(
            text = stringResource(Res.string.menu),
            onClick = onMenu,
            backgroundColor = PanelSand,
            bottomInset = bottomInset,
            enabled = !locked,
            modifier = Modifier.weight(1f)
        )
        if (onShare != null) {
            Taster(
                text = stringResource(Res.string.share),
                onClick = onShare,
                backgroundColor = DotBody,
                bottomInset = bottomInset,
                divider = true,
                enabled = !locked,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

// ===== Spott-Texte für den Rage-Faktor =====

/**
 * Liefert eine Funktion, die zu einem Lauf den passenden Spott-Text
 * waehlt.
 *
 * Der Umweg ueber eine zurueckgegebene Funktion hat einen Grund: Der
 * Text wird im Moment des Todes gebraucht — in einem Ereignis-Handler,
 * nicht beim Zeichnen. Texte lassen sich aber nur waehrend der
 * Zusammensetzung lesen. Also werden die vier Listen einmal gelesen und
 * die Auswahl bleibt eine reine Rechnung.
 */
@Composable
fun rememberTaunter(): (score: Int, previousBest: Int, isNewRecord: Boolean) -> String {
    val record = stringResource(Res.string.new_record)
    val zero = stringArrayResource(Res.array.taunts_zero)
    val close = stringArrayResource(Res.array.taunts_close)
    val low = stringArrayResource(Res.array.taunts_low)
    val default = stringArrayResource(Res.array.taunts_default)
    return remember(record, zero, close, low, default) {
        { score, previousBest, isNewRecord ->
            if (isNewRecord) {
                record
            } else {
                val gap = previousBest - score
                val pool = when {
                    score == 0 -> zero
                    gap in 1..3 -> close
                    score < previousBest / 2 -> low
                    else -> default
                }
                if (pool.isEmpty()) return@remember ""
                val idx = ((score + previousBest) % pool.size + pool.size) % pool.size
                val line = pool[idx]
                // Nur die "knapp daneben"-Zeilen tragen einen
                // %1$d-Platzhalter. `String.format` gibt es nur auf der
                // JVM — hier reicht Ersetzen.
                if (line.contains("%1\$d")) line.replace("%1\$d", gap.toString()) else line
            }
        }
    }
}
