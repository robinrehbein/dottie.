package de.robinrehbein.punkt.wear

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import de.robinrehbein.punkt.game.DeathCause
import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.LeaderboardBoard
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.SoundSetId
import de.robinrehbein.punkt.game.Twist
import de.robinrehbein.punkt.game.SkinPaint
import de.robinrehbein.punkt.game.TimingGame
import de.robinrehbein.punkt.game.TrailId
import de.robinrehbein.punkt.game.TrailPaint
import de.robinrehbein.punkt.game.TrailTile
import de.robinrehbein.punkt.game.countsAsOwnTap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.isActive

/** Rot fürs "neuer Rekord"-Feedback, wie RecordRed in ui/.../world/Palette.kt. */
private val WearRecordRed = Color(0xFFE53935)

/** Feier-Gold, wie in ScoreHud/GameOverOverlay am Phone. */
private val WearCelebrateGold = Color(0xFFFFE95E)

/** Über diese Restzeit blendet das Rekord-Banner am Ende weich aus. */
private const val BANNER_FADE_SECONDS = 0.4f

/**
 * Abdunklung hinter den Wählern. Nicht ganz deckend: Die Bahn dahinter
 * bleibt als Kontext sichtbar, die Namen bleiben trotzdem lesbar.
 */
private val WearScrim = Color(0xF00E1018)

/**
 * Taster-Maße der Uhr (siehe WearTaster.kt): Randstufe, Schatten und
 * Bevel-Kante, verkleinert gegenüber PixelButton am Telefon (4 dp Rand,
 * 4 dp Schatten, 1,5 dp Kante) — auf 1,4 Zoll trägt der Rahmen sonst
 * mehr als die Fläche.
 */
private val TASTER_BORDER = 1.5.dp
private val TASTER_SHADOW = 2.dp
private val TASTER_EDGE = 1.dp

/** Kantenlänge eines Symbol-Tasters der Startzeile, ohne Schatten. */
private val ICON_TASTER = 24.dp

/** Breite je Hälfte des Modus-Schalters: KLASSIK/CLASSIC passt hinein. */
private val MODE_HALF = 56.dp

/** Die Todesursache auf Sand: das Banner-Orange wäre dort zu hell. */
private val WearCauseOnSand = Color(0xFFC0572E)

internal fun clampedWearFontSp(base: Float, fontScale: Float, maxScale: Float = 1.15f): Float {
    if (!fontScale.isFinite() || fontScale <= 0f) return base
    return base * fontScale.coerceAtMost(maxScale) / fontScale
}

internal const val WEAR_LINE_HEIGHT_FACTOR = 1.15f

internal fun wearLineHeightSp(fontSizeSp: Float): Float =
    fontSizeSp * WEAR_LINE_HEIGHT_FACTOR

private fun wearLineHeight(fontSize: TextUnit): TextUnit =
    wearLineHeightSp(fontSize.value).sp

internal fun wearOverPanelInnerWidthDp(overlayWidthDp: Float, horizontalPadDp: Float = 14f): Float =
    (wearRingChordWidthDp(overlayWidthDp, 0.72f) - horizontalPadDp * 2f).coerceAtLeast(72f)

/**
 * Oberkante des Banners als Anteil der Höhe: unter der Bahn (Radius 0,38)
 * und über dem Score. Weiter oben lag es quer über den Perlen der Bahn.
 */
private const val WEAR_BANNER_TOP_SHARE = 0.225f

internal fun wearTopBannerHorizontalInsetDp(screenWidthDp: Float): Float =
    maxOf(20f, screenWidthDp * 0.15f)

internal fun wearRingChordWidthDp(overlayWidthDp: Float, fraction: Float = 0.60f): Float =
    (overlayWidthDp * fraction).coerceAtLeast(80f)

internal fun wearFitFontSp(
    availableWidthDp: Float,
    text: String,
    fontScale: Float,
    baseSp: Float,
    minSp: Float,
    maxScale: Float = 1.15f
): Float {
    val safeScale = if (fontScale.isFinite() && fontScale > 0f) fontScale else 1f
    val cappedVisualSp = baseSp * safeScale.coerceAtMost(maxScale)
    val chars = text.length.coerceAtLeast(1)
    val usableDp = availableWidthDp.coerceAtLeast(48f)
    val letterSpacingDp = 0.5f * safeScale
    val netDp = (usableDp - chars * letterSpacingDp).coerceAtLeast(usableDp * 0.5f)
    val fittedVisualSp = (netDp / (chars * 0.52f)).coerceAtLeast(minSp)
    return minOf(cappedVisualSp, fittedVisualSp) / safeScale
}

internal fun wearModeHalfFontSp(label: String, fontScale: Float, halfWidthDp: Float = MODE_HALF.value): Float =
    wearFitFontSp(
        availableWidthDp = (halfWidthDp - 6f).coerceAtLeast(36f),
        text = label,
        fontScale = fontScale,
        baseSp = 12f,
        minSp = 8.5f,
        maxScale = 1.1f
    )

internal fun wearRoundChordMaxHeightDp(
    diameterDp: Float,
    elementWidthDp: Float,
    bezelMarginDp: Float = 2f
): Float {
    if (!diameterDp.isFinite() || diameterDp <= 0f || !elementWidthDp.isFinite() || !bezelMarginDp.isFinite()) {
        return 0f
    }
    val radius = (diameterDp / 2f - bezelMarginDp.coerceAtLeast(0f)).coerceAtLeast(0f)
    val halfWidth = (elementWidthDp / 2f).coerceAtLeast(0f)
    return if (halfWidth >= radius) 0f else 2f * sqrt(radius * radius - halfWidth * halfWidth)
}

internal data class WearOverLayoutMetrics(
    val scoreBaseSp: Float,
    val causeBaseSp: Float,
    val medalBaseSp: Float,
    val bestBaseSp: Float,
    val subtitleBaseSp: Float,
    val dailyBaseSp: Float,
    val tapBaseSp: Float,
    val medalCoinDp: Float,
    val panelPadHDp: Float,
    val panelPadVDp: Float,
    val subtitleGapDp: Float,
    val dailyGapDp: Float,
    val tapGapDp: Float,
    val modeGapDp: Float,
    val modeHalfDp: Float,
    val modeHalfPadVDp: Float,
    val modeOuterPadVDp: Float,
    val estimatedHeightDp: Float,
    val maxChordHeightDp: Float
)

private data class WearOverTierSpec(
    val scoreBaseSp: Float,
    val causeBaseSp: Float,
    val medalBaseSp: Float,
    val bestBaseSp: Float,
    val subtitleBaseSp: Float,
    val dailyBaseSp: Float,
    val tapBaseSp: Float,
    val medalCoinDp: Float,
    val panelPadHDp: Float,
    val panelPadVDp: Float,
    val subtitleGapDp: Float,
    val dailyGapDp: Float,
    val tapGapDp: Float,
    val modeGapDp: Float,
    val modeHalfDp: Float,
    val modeHalfPadVDp: Float,
    val modeOuterPadVDp: Float
)

private val WEAR_OVER_TIERS = listOf(
    WearOverTierSpec(
        scoreBaseSp = 34f, causeBaseSp = 12f, medalBaseSp = 12f, bestBaseSp = 15f,
        subtitleBaseSp = 12f, dailyBaseSp = 12f, tapBaseSp = 16f, medalCoinDp = 14f,
        panelPadHDp = 14f, panelPadVDp = 3f, subtitleGapDp = 3f, dailyGapDp = 2f,
        tapGapDp = 6f, modeGapDp = 2f, modeHalfDp = 56f, modeHalfPadVDp = 4f, modeOuterPadVDp = 2f
    ),
    WearOverTierSpec(
        scoreBaseSp = 28f, causeBaseSp = 11f, medalBaseSp = 11f, bestBaseSp = 13.5f,
        subtitleBaseSp = 11f, dailyBaseSp = 11f, tapBaseSp = 14f, medalCoinDp = 12f,
        panelPadHDp = 12f, panelPadVDp = 2f, subtitleGapDp = 2f, dailyGapDp = 1.5f,
        tapGapDp = 4f, modeGapDp = 1.5f, modeHalfDp = 50f, modeHalfPadVDp = 3f, modeOuterPadVDp = 1.5f
    ),
    WearOverTierSpec(
        scoreBaseSp = 21f, causeBaseSp = 10f, medalBaseSp = 10f, bestBaseSp = 12f,
        subtitleBaseSp = 10f, dailyBaseSp = 10f, tapBaseSp = 11.5f, medalCoinDp = 11f,
        panelPadHDp = 10f, panelPadVDp = 1f, subtitleGapDp = 1f, dailyGapDp = 1f,
        tapGapDp = 2f, modeGapDp = 1f, modeHalfDp = 46f, modeHalfPadVDp = 2f, modeOuterPadVDp = 1f
    )
)

internal data class ResolvedWearOverLayout(
    val metrics: WearOverLayoutMetrics,
    val subtitleLayout: WearSubtitleLayout?
)

private fun evaluateWearOverTier(
    tier: WearOverTierSpec,
    diameter: Float,
    safeScale: Float,
    modeTextH: Float,
    shadowDp: Float,
    hasCause: Boolean,
    hasMedal: Boolean,
    hasSubtitle: Boolean,
    subtitleLines: Int,
    hasDailyLine: Boolean
): WearOverLayoutMetrics {
    val lines = subtitleLines.coerceIn(1, 2)
    val scoreH = wearLineHeightSp(clampedWearFontSp(tier.scoreBaseSp, safeScale, maxScale = 1.1f)) * safeScale
    val causeH = if (hasCause) wearLineHeightSp(clampedWearFontSp(tier.causeBaseSp, safeScale)) * safeScale else 0f
    val medalH = if (hasMedal) {
        maxOf(tier.medalCoinDp, wearLineHeightSp(clampedWearFontSp(tier.medalBaseSp, safeScale)) * safeScale)
    } else {
        0f
    }
    val bestH = wearLineHeightSp(clampedWearFontSp(tier.bestBaseSp, safeScale)) * safeScale
    val panelH = shadowDp + 2f * tier.panelPadVDp + scoreH + causeH + medalH + bestH
    val subH = if (hasSubtitle) {
        tier.subtitleGapDp + lines * wearLineHeightSp(clampedWearFontSp(tier.subtitleBaseSp, safeScale)) * safeScale
    } else {
        0f
    }
    val dailyH = if (hasDailyLine) {
        tier.dailyGapDp + wearLineHeightSp(clampedWearFontSp(tier.dailyBaseSp, safeScale)) * safeScale
    } else {
        0f
    }
    val tapH = tier.tapGapDp + wearLineHeightSp(clampedWearFontSp(tier.tapBaseSp, safeScale)) * safeScale
    val modeH = tier.modeGapDp + 2f * tier.modeOuterPadVDp + shadowDp + 2f * tier.modeHalfPadVDp + modeTextH
    val estimatedH = panelH + subH + dailyH + tapH + modeH
    val maxChordH = wearRoundChordMaxHeightDp(
        diameterDp = diameter,
        elementWidthDp = 2f * tier.modeHalfDp + 8f + shadowDp
    )
    return WearOverLayoutMetrics(
        scoreBaseSp = tier.scoreBaseSp,
        causeBaseSp = tier.causeBaseSp,
        medalBaseSp = tier.medalBaseSp,
        bestBaseSp = tier.bestBaseSp,
        subtitleBaseSp = tier.subtitleBaseSp,
        dailyBaseSp = tier.dailyBaseSp,
        tapBaseSp = tier.tapBaseSp,
        medalCoinDp = tier.medalCoinDp,
        panelPadHDp = tier.panelPadHDp,
        panelPadVDp = tier.panelPadVDp,
        subtitleGapDp = tier.subtitleGapDp,
        dailyGapDp = tier.dailyGapDp,
        tapGapDp = tier.tapGapDp,
        modeGapDp = tier.modeGapDp,
        modeHalfDp = tier.modeHalfDp,
        modeHalfPadVDp = tier.modeHalfPadVDp,
        modeOuterPadVDp = tier.modeOuterPadVDp,
        estimatedHeightDp = estimatedH,
        maxChordHeightDp = maxChordH
    )
}

internal fun wearOverLayoutMetrics(
    overlayWidthDp: Float,
    overlayHeightDp: Float,
    fontScale: Float,
    hasCause: Boolean,
    hasMedal: Boolean,
    hasSubtitle: Boolean,
    subtitleLines: Int,
    hasDailyLine: Boolean
): WearOverLayoutMetrics {
    val safeScale = if (fontScale.isFinite() && fontScale > 0f) fontScale else 1f
    val diameter = if (overlayWidthDp.isFinite() && overlayHeightDp.isFinite()) {
        minOf(overlayWidthDp, overlayHeightDp).takeIf { it > 0f } ?: 192f
    } else {
        192f
    }
    val modeTextH = wearLineHeightSp(clampedWearFontSp(12f, safeScale, maxScale = 1.1f)) * safeScale
    val shadowDp = TASTER_SHADOW.value

    var fallback: WearOverLayoutMetrics? = null
    for (tier in WEAR_OVER_TIERS) {
        val candidate = evaluateWearOverTier(
            tier = tier,
            diameter = diameter,
            safeScale = safeScale,
            modeTextH = modeTextH,
            shadowDp = shadowDp,
            hasCause = hasCause,
            hasMedal = hasMedal,
            hasSubtitle = hasSubtitle,
            subtitleLines = subtitleLines,
            hasDailyLine = hasDailyLine
        )
        if (candidate.estimatedHeightDp <= candidate.maxChordHeightDp) return candidate
        fallback = candidate
    }
    return fallback ?: evaluateWearOverTier(
        tier = WEAR_OVER_TIERS.last(),
        diameter = diameter,
        safeScale = safeScale,
        modeTextH = modeTextH,
        shadowDp = shadowDp,
        hasCause = hasCause,
        hasMedal = hasMedal,
        hasSubtitle = hasSubtitle,
        subtitleLines = subtitleLines,
        hasDailyLine = hasDailyLine
    )
}

internal fun resolveWearOverLayout(
    overlayWidthDp: Float,
    overlayHeightDp: Float,
    fontScale: Float,
    hasCause: Boolean,
    hasMedal: Boolean,
    subtitle: String,
    subtitleWidthDp: Float,
    hasDailyLine: Boolean
): ResolvedWearOverLayout {
    val safeScale = if (fontScale.isFinite() && fontScale > 0f) fontScale else 1f
    val diameter = if (overlayWidthDp.isFinite() && overlayHeightDp.isFinite()) {
        minOf(overlayWidthDp, overlayHeightDp).takeIf { it > 0f } ?: 192f
    } else {
        192f
    }
    val safeSubtitleWidth = if (subtitleWidthDp.isFinite() && subtitleWidthDp > 0f) subtitleWidthDp else 152f
    val modeTextH = wearLineHeightSp(clampedWearFontSp(12f, safeScale, maxScale = 1.1f)) * safeScale
    val shadowDp = TASTER_SHADOW.value
    val hasSubtitle = subtitle.isNotEmpty()

    var fallback: ResolvedWearOverLayout? = null
    for (tier in WEAR_OVER_TIERS) {
        val sub = if (hasSubtitle) {
            wearSubtitleLayout(
                availableWidthDp = safeSubtitleWidth,
                text = subtitle,
                fontScale = safeScale,
                baseSp = tier.subtitleBaseSp,
                minSingleSp = minOf(11f, tier.subtitleBaseSp),
                minSp = minOf(9f, tier.subtitleBaseSp)
            )
        } else {
            null
        }
        val lines = if (sub != null && '\n' in sub.text) 2 else 1
        val candidate = evaluateWearOverTier(
            tier = tier,
            diameter = diameter,
            safeScale = safeScale,
            modeTextH = modeTextH,
            shadowDp = shadowDp,
            hasCause = hasCause,
            hasMedal = hasMedal,
            hasSubtitle = hasSubtitle,
            subtitleLines = lines,
            hasDailyLine = hasDailyLine
        )
        val resolved = ResolvedWearOverLayout(metrics = candidate, subtitleLayout = sub)
        if (candidate.estimatedHeightDp <= candidate.maxChordHeightDp) return resolved
        fallback = resolved
    }
    return checkNotNull(fallback)
}

internal fun wearPickerRowFontSp(availableWidthDp: Float, label: String, fontScale: Float): Float =
    wearFitFontSp(
        availableWidthDp = availableWidthDp,
        text = label,
        fontScale = fontScale,
        baseSp = 14f,
        minSp = 9.5f
    )

internal data class WearSubtitleLayout(
    val text: String,
    val fontSizeSp: Float
)

internal fun wearSubtitleLayout(
    availableWidthDp: Float,
    text: String,
    fontScale: Float,
    baseSp: Float = 12f,
    minSingleSp: Float = 11f,
    minSp: Float = 9f,
    maxScale: Float = 1.15f
): WearSubtitleLayout {
    val safeScale = if (fontScale.isFinite() && fontScale > 0f) fontScale else 1f
    val singleSp = wearFitFontSp(
        availableWidthDp = availableWidthDp,
        text = text,
        fontScale = safeScale,
        baseSp = baseSp,
        minSp = minSp,
        maxScale = maxScale
    )
    val sep = text.indexOf(" - ")
    if (sep > 0) {
        val singleVisual = singleSp * safeScale
        if (singleVisual >= minSingleSp) {
            return WearSubtitleLayout(text = text, fontSizeSp = singleSp)
        }
        val head = text.substring(0, sep).trimEnd()
        val body = text.substring(sep + 3).trimStart()
        if (head.isNotEmpty() && body.isNotEmpty()) {
            val longest = if (head.length >= body.length) head else body
            val splitSp = wearFitFontSp(
                availableWidthDp = availableWidthDp,
                text = longest,
                fontScale = safeScale,
                baseSp = baseSp,
                minSp = minSp,
                maxScale = maxScale
            )
            return WearSubtitleLayout(text = "$head\n$body", fontSizeSp = splitSp)
        }
    }
    return WearSubtitleLayout(text = text, fontSizeSp = singleSp)
}

@Composable
private fun wearSp(base: Float, maxScale: Float = 1.15f): TextUnit =
    clampedWearFontSp(base, LocalDensity.current.fontScale, maxScale).sp

@Composable
private fun rememberTasterMetrics(): WearTasterMetrics {
    val density = LocalDensity.current
    return remember(density) {
        with(density) {
            WearTasterMetrics(
                border = TASTER_BORDER.toPx(),
                shadow = TASTER_SHADOW.toPx(),
                edge = TASTER_EDGE.toPx()
            )
        }
    }
}

/**
 * Wear-OS-Version von "STOPP": Classic- und Daily-Modus aus :core, alle
 * Twists mit derselben Rückmeldung wie am Telefon (PERFEKT, BLIND, KETTE,
 * Todesursache, Twist-Erklärung) und eine kleine Sammlung aus Vogel, Welt
 * und Ton — kein Teilen, keine Notifications, keine Statistik-Seite.
 * Feedback über Haptik plus dieselben Chiptune-Sounds wie am Phone
 * (WearAudio). Stände und Wahl liegen lokal auf der Uhr und gleichen sich
 * mit dem Telefon ab (StatsSync).
 *
 * `controller` lebt in MainActivity statt hier via remember{}, damit
 * onKeyDown (Hardware-Tasten) und dieser Screen denselben Zustand
 * und denselben tap()-Weg teilen.
 */
@Composable
internal fun WearGameScreen(controller: WearGameController) {
    // Frame-Loop: ein controller.update() pro gerendertem Frame, wie am
    // Phone (siehe TimingGameScreen.kt) — dt-Clamping übernimmt TimingGame
    // selbst.
    LaunchedEffect(controller) {
        var lastFrameNanos = 0L
        while (isActive) {
            withFrameNanos { now ->
                val dt = if (lastFrameNanos == 0L) 0f else (now - lastFrameNanos) / 1_000_000_000f
                lastFrameNanos = now
                controller.update(dt)
            }
        }
    }

    // System-Zurück (Geste, Predictive Back, TalkBack) schließt den offenen
    // Wähler und schreibt die Wahl fest, statt die gesamte App zu beenden.
    // Physisches KEYCODE_BACK verbraucht MainActivity.onKeyDown bereits vorab.
    BackHandler(enabled = WearKeys.shouldInterceptSystemBack(controller.pickerOpen)) {
        controller.closePicker()
    }

    // Schwellen statt Rohwerte: phaseElapsed und notYetTimeLeft ändern
    // sich in jedem Frame. Direkt im Body gelesen, setzte das den ganzen
    // Screen 60-mal pro Sekunde neu zusammen; derivedStateOf meldet nur
    // den Wechsel der Schwelle.
    val tapHintVisible by remember(controller) {
        derivedStateOf { controller.phaseElapsed >= TimingGame.RESTART_LOCK_SECONDS }
    }
    val modeSwitchLocked by remember(controller) {
        derivedStateOf {
            controller.phase == GamePhase.OVER &&
                !WearNotYet.canToggleMode(controller.phase, controller.phaseElapsed)
        }
    }
    val notYetVisible by remember(controller) {
        derivedStateOf { controller.notYetTimeLeft > 0f }
    }

    MaterialTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(controller) {
                    // Ganzflächiger Tap-Handler: TimingGame regelt READY/
                    // RUNNING/OVER (inkl. RESTART_LOCK) selbst — hier reicht
                    // es, den Tap durchzureichen. Gezählt wird beim
                    // AUFSETZEN des Fingers, wie am Telefon und wie bei den
                    // Hardware-Tasten: onTap käme erst beim Loslassen, also
                    // je nach Finger 50-150 ms zu spät.
                    //
                    // Bewusst rohe Events statt detectTapGestures(onPress):
                    // onPress startet dort per launch{} eine eigene
                    // Coroutine, die erst mit der nächsten Runde des
                    // UI-Dispatchers läuft — oft ein ganzer Frame später.
                    // Dann wertete TimingGame den Tap an einer Stelle, an der
                    // der Punkt schon weitergeflogen ist. Hier läuft tap()
                    // synchron im Touch-Event selbst.
                    //
                    // Die Knöpfe der Overlays verbrauchen ihr Aufsetzen
                    // selbst (Main-Pass: Kinder vor Eltern), changedToDown
                    // überspringt verbrauchte Downs — dort startet also
                    // weiterhin kein Lauf mit.
                    //
                    // Und wie am Telefon nicht awaitEachGesture: Das wartet,
                    // bis alle Finger oben sind, und verschluckt so lange
                    // jeden weiteren Tap. Verworfen wird nur der zweite
                    // Kontakt desselben Taps (countsAsOwnTap).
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
                                if (!down.changedToDown()) return@forEach
                                // Nur ein ANDERER Zeiger: Eine Maus behält ihre Kennung.
                                val fingerStillDown = event.changes.any {
                                    it.id == lastTapFinger && it.id != down.id && it.pressed
                                }
                                if (!controller.pickerOpen &&
                                    countsAsOwnTap(down.uptimeMillis, lastTapMillis, fingerStillDown)
                                ) {
                                    lastTapFinger = down.id
                                    lastTapMillis = down.uptimeMillis
                                    controller.tap()
                                }
                                down.consume()
                            }
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                controller.frameTick // Frame-Abhängigkeit: erzwingt Neuzeichnen.
                drawWearWorld(
                    game = controller.game,
                    skin = controller.skin,
                    hour = controller.clockHour,
                    month = controller.clockMonth,
                    scene = controller.scene,
                    dotWobble = WearNotYet.wobble(controller.notYetTimeLeft),
                    fx = controller.fx,
                    notYetBeckonZone = WearNotYet.beckonZone(controller.game.phase, controller.notYetTimeLeft),
                    trail = controller.trail
                )
            }

            val recordBannerLeft = remember(controller) {
                { if (controller.phase == GamePhase.RUNNING) controller.recordBannerTimeLeft else 0f }
            }
            val chainBannerLeft = remember(controller) {
                { if (controller.phase == GamePhase.RUNNING) controller.chainBannerTimeLeft else 0f }
            }
            if (!controller.pickerOpen) {
                when (controller.phase) {
                    GamePhase.READY -> WearReadyOverlay(
                        notYet = notYetVisible,
                        bestScore = controller.bestScore,
                        soundOn = controller.soundOn,
                        dailyMode = controller.dailyMode,
                        dailyBestToday = controller.dailyBestToday,
                        dailyStreak = controller.dailyStreak,
                        onToggleMode = { controller.toggleDailyMode() },
                        skin = controller.skin,
                        scene = controller.scene,
                        hour = controller.clockHour,
                        month = controller.clockMonth,
                        onOpen = { controller.openPicker(it) }
                    )
                    GamePhase.RUNNING, GamePhase.DYING ->
                        WearRunningOverlay(
                            score = controller.score,
                            daily = controller.dailyMode,
                            // Banner nur im Lauf — während der Todes-Animation
                            // gehört die Bühne dem fallenden Vogel. Als Lambdas
                            // übergeben: Die Restzeiten laufen jeden Frame ab und
                            // werden erst dort gelesen, wo sie gebraucht werden
                            // (siehe WearRunningOverlay).
                            recordBannerTimeLeft = recordBannerLeft,
                            chainBannerTimeLeft = chainBannerLeft,
                            perfectPoints = controller.perfectPoints,
                            deathCause = if (controller.phase == GamePhase.DYING)
                                controller.deathCause else DeathCause.NONE
                        )
                    GamePhase.OVER -> WearOverOverlay(
                        score = controller.score,
                        bestScore = controller.bestScore,
                        isNewRecord = controller.isNewRecord,
                        taunt = controller.taunt,
                        deathCause = controller.deathCause,
                        lesson = controller.lesson,
                        tapHintVisible = tapHintVisible,
                        modeSwitchLocked = modeSwitchLocked,
                        dailyMode = controller.dailyMode,
                        dailyBestToday = controller.dailyBestToday,
                        dailyStreak = controller.dailyStreak,
                        onToggleMode = { controller.toggleDailyMode() }
                    )
                }

                // BLIND! +n am Ring, an der Stelle des Treffers ein Stück zur
                // Mitte hin — wie BlindPop am Telefon.
                if (controller.blindPoints > 0 && controller.phase == GamePhase.RUNNING) {
                    WearBlindPop(points = controller.blindPoints, angle = controller.blindAngle)
                }
            }

            // Der Wähler liegt über allem: Sein eigener Tap-Handler
            // schluckt den ganzflächigen Start-Tap der Parent-Box, damit
            // ein Griff daneben nicht mitten in der Auswahl einen Lauf
            // startet.
            when (controller.picker) {
                WearPickerKind.SKIN -> WearPickerList(
                    header = stringResource(R.string.skins, controller.collectedSkins, SkinPaint.collectableCount()),
                    entries = controller.unlockedSkins,
                    selected = controller.skin,
                    extraTop = 0,
                    onClose = { controller.closePicker() }
                ) { entry, isSelected ->
                    WearPickerRow(
                        label = entry.name,
                        selected = isSelected,
                        onPick = { controller.chooseSkin(entry) }
                    ) { drawWearSkinCoin(entry, controller.clockHour, controller.clockMonth) }
                }
                WearPickerKind.SCENE -> WearPickerList(
                    header = stringResource(R.string.worlds, controller.unlockedScenes.size, SceneId.entries.size),
                    entries = controller.unlockedScenes,
                    selected = controller.scene,
                    extraTop = 0,
                    onClose = { controller.closePicker() }
                ) { entry, isSelected ->
                    WearPickerRow(
                        label = stringResource(sceneNameRes(entry)),
                        selected = isSelected,
                        onPick = { controller.chooseScene(entry) }
                    ) { drawWearSceneCoin(entry) }
                }
                WearPickerKind.SOUND -> WearPickerList(
                    header = stringResource(R.string.sounds, controller.unlockedSounds.size, SoundSetId.entries.size),
                    entries = controller.unlockedSounds,
                    selected = controller.soundSet,
                    // Oben im Ton-Wähler steht der Schalter TON: AN/AUS —
                    // er ist vom Startbildschirm hierher umgezogen, damit
                    // dort Platz für Vogel, Welt und Ton nebeneinander ist.
                    extraTop = 1,
                    top = {
                        // TON: AN/AUS als Taster wie am Telefon: Sand,
                        // Rahmen, Schatten — die Zeilen darunter sind Wahl,
                        // dieser eine ist ein Schalter.
                        val m = rememberTasterMetrics()
                        val currentToggleSound by rememberUpdatedState { controller.toggleSound() }
                        var pressed by remember { mutableStateOf(false) }
                        val sink = if (pressed) TASTER_SHADOW else 0.dp
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onPress = {
                                            pressed = true
                                            try {
                                                tryAwaitRelease()
                                            } finally {
                                                pressed = false
                                            }
                                        },
                                        onTap = { currentToggleSound() }
                                    )
                                }
                                .semantics(mergeDescendants = true) {
                                    role = Role.Switch
                                    toggleableState = ToggleableState(controller.soundOn)
                                    onClick {
                                        currentToggleSound()
                                        true
                                    }
                                }
                                .heightIn(min = 38.dp)
                                .padding(vertical = 4.dp)
                                .drawBehind { drawWearTaster(m, pressed = pressed) }
                                .padding(end = TASTER_SHADOW, bottom = TASTER_SHADOW)
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            val soundToggleSize = wearSp(14f)
                            Text(
                                text = stringResource(if (controller.soundOn) R.string.sound_on else R.string.sound_off),
                                color = WearTextDark,
                                fontSize = soundToggleSize,
                                lineHeight = wearLineHeight(soundToggleSize),
                                fontFamily = WearBytesized,
                                modifier = Modifier.offset(x = sink, y = sink)
                            )
                        }
                    },
                    onClose = { controller.closePicker() }
                ) { entry, isSelected ->
                    WearPickerRow(
                        label = stringResource(soundNameRes(entry)),
                        selected = isSelected,
                        onPick = { controller.chooseSound(entry) }
                    ) { drawWearSoundBars(entry, if (isSelected) WearDotBody else Color.White) }
                }
                WearPickerKind.TRAIL -> WearPickerList(
                    header = stringResource(R.string.trails, controller.unlockedTrails.size, TrailId.entries.size),
                    entries = controller.unlockedTrails,
                    selected = controller.trail,
                    extraTop = 0,
                    onClose = { controller.closePicker() }
                ) { entry, isSelected ->
                    WearPickerRow(
                        label = stringResource(trailNameRes(entry)),
                        selected = isSelected,
                        onPick = { controller.chooseTrail(entry) }
                    ) { drawWearTrailSwatch(entry) }
                }
                WearPickerKind.LEADERBOARD -> WearLeaderboardOverlay(
                    board = controller.leaderboardBoard,
                    entries = controller.leaderboardEntries,
                    loading = controller.leaderboardLoading,
                    error = controller.leaderboardError,
                    hasName = controller.leaderboardName.isNotBlank(),
                    onSwitchBoard = { controller.switchLeaderboardBoard(it) },
                    onClose = { controller.closePicker() }
                )
                null -> Unit
            }
        }
    }
}

/**
 * Ein Wähler: scrollbare Liste der freigeschalteten Einträge unter einer
 * Kopfzeile mit dem Sammlungsstand. Dieselbe Bedienung für Vogel, Welt
 * und Ton:
 *
 * - Wischen scrollt, ein Tap auf eine Zeile wählt (Vogel und Welt
 *   schließen dabei, Ton spielt die Hörprobe und bleibt offen).
 * - Die Drehkrone/Lünette schiebt den Cursor Eintrag für Eintrag weiter
 *   (MainActivity leitet sie dorthin um, solange ein Wähler offen ist).
 * - Eine Multifunktionstaste oder ZURÜCK bestätigt und schließt, ein Tap
 *   neben die Liste oder auf die letzte Zeile ebenso.
 *
 * Der Cursor wählt sofort sichtbar aus; festgeschrieben (und ans Telefon
 * gemeldet) wird beim Schließen, siehe WearGameController.closePicker.
 *
 * Warum eine Liste statt einer Durchtipp-Münze: Mit 46 Skins wäre „einen
 * weiter je Tap“ im Schnitt ein Dutzend Taps für einen bestimmten, und
 * man sähe dabei nie, was noch kommt.
 */
@Composable
private fun <T> WearPickerList(
    header: String,
    entries: List<T>,
    selected: T,
    extraTop: Int,
    onClose: () -> Unit,
    top: (@Composable () -> Unit)? = null,
    row: @Composable (entry: T, selected: Boolean) -> Unit
) {
    val targetIndex = WearPickerCursor.listIndex(entries, selected, extraTop)
    val listState = rememberScalingLazyListState(initialCenterItemIndex = targetIndex)
    val currentOnClose by rememberUpdatedState(onClose)
    // Die Liste startet sofort beim gewählten Eintrag und zieht danach dem
    // Cursor bei Krone oder Live-Updates sanft nach.
    var initialCentered by remember { mutableStateOf(false) }
    LaunchedEffect(targetIndex) {
        if (initialCentered) {
            listState.animateScrollToItem(targetIndex)
        } else {
            initialCentered = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(WearScrim)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { currentOnClose() })
            }
    ) {
        Scaffold(
            positionIndicator = {
                PositionIndicator(scalingLazyListState = listState)
            }
        ) {
            ScalingLazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                item {
                    val headerSize = wearSp(13f)
                    Text(
                        text = header,
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = headerSize,
                        lineHeight = wearLineHeight(headerSize),
                        fontFamily = WearBytesized
                    )
                }
                if (top != null) item { top() }
                items(entries.size, key = { index -> entries[index].toString() }) { index ->
                    val entry = entries[index]
                    row(entry, entry == selected)
                }
                item {
                    val backSize = wearSp(13f)
                    Text(
                        text = stringResource(R.string.back),
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = backSize,
                        lineHeight = wearLineHeight(backSize),
                        fontFamily = WearBytesized,
                        modifier = Modifier
                            .pointerInput(Unit) {
                                detectTapGestures(onTap = { currentOnClose() })
                            }
                            .semantics {
                                role = Role.Button
                                onClick {
                                    currentOnClose()
                                    true
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

/**
 * Eine Zeile eines Wählers: Vorschau plus Name. Der gewählte Eintrag
 * liegt auf einem Sand-Panel mit Kante — wie die gewählte Kachel der
 * Sammlung am Telefon —, das reicht als Marke und spart ein
 * Häkchen-Symbol auf einer ohnehin schmalen Zeile.
 */
@Composable
private fun WearPickerRow(
    label: String,
    selected: Boolean,
    onPick: () -> Unit,
    preview: DrawScope.() -> Unit
) {
    val m = rememberTasterMetrics()
    val currentOnPick by rememberUpdatedState(onPick)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 38.dp)
            // Tap-Fläche über die ganze Zeilenbreite inkl. Polster — auf
            // dem kleinen Display zählt jedes zusätzliche Pixel Ziel.
            .pointerInput(label) {
                detectTapGestures(onTap = { currentOnPick() })
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                this.selected = selected
                onClick {
                    currentOnPick()
                    true
                }
            }
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .then(if (selected) Modifier.drawBehind { drawWearPanel(m) } else Modifier)
            .padding(end = TASTER_SHADOW, bottom = TASTER_SHADOW)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Canvas(modifier = Modifier.size(18.dp)) { preview() }
        Spacer(modifier = Modifier.width(8.dp))
        BoxWithConstraints(modifier = Modifier.weight(1f)) {
            val rowSize = wearPickerRowFontSp(maxWidth.value, label, LocalDensity.current.fontScale).sp
            Text(
                text = label,
                color = if (selected) WearTextDark else Color.White,
                fontSize = rowSize,
                lineHeight = wearLineHeight(rowSize),
                fontFamily = WearBytesized,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * BLIND! +n nach einem Treffer im Nebel: auf dem Strahl von der Mitte
 * zum Trefferpunkt, innerhalb des Rings — wie blindPopAnchor am Telefon.
 * Wolkenweiß mit Blaustich, damit es nicht mit dem gelben PERFEKT
 * verwechselt wird.
 */
internal fun wearBlindPopOffset(
    viewportWidth: Int,
    viewportHeight: Int,
    textWidth: Int,
    textHeight: Int,
    angle: Float,
    marginPx: Int
): IntOffset {
    val centerX = viewportWidth / 2f
    val centerY = viewportHeight / 2f
    val safeRadius = minOf(viewportWidth, viewportHeight) / 2f - marginPx
    val reach = minOf(viewportWidth, viewportHeight) * 0.38f * 0.62f
    val cx = centerX + cos(angle) * reach
    val cy = centerY + sin(angle) * reach
    val top = if (textHeight + 2 * marginPx >= viewportHeight || safeRadius <= 0f) {
        ((viewportHeight - textHeight) / 2f).roundToInt()
    } else {
        val maxHalfY = sqrt((safeRadius * safeRadius - (textWidth / 2f) * (textWidth / 2f)).coerceAtLeast(0f))
        val minTop = maxOf(marginPx, ceil(centerY - maxHalfY).toInt())
        val maxTop = minOf(viewportHeight - marginPx - textHeight, floor(centerY + maxHalfY - textHeight).toInt())
        if (minTop > maxTop) {
            ((viewportHeight - textHeight) / 2f).roundToInt()
        } else {
            (cy - textHeight / 2f).roundToInt().coerceIn(minTop, maxTop)
        }
    }
    val left = if (textWidth + 2 * marginPx >= viewportWidth || safeRadius <= 0f) {
        ((viewportWidth - textWidth) / 2f).roundToInt()
    } else {
        val farthestDy = maxOf(abs(top - centerY), abs(top + textHeight - centerY))
        val halfChord = sqrt((safeRadius * safeRadius - farthestDy * farthestDy).coerceAtLeast(0f))
        val minLeft = maxOf(marginPx, ceil(centerX - halfChord).toInt())
        val maxLeft = minOf(viewportWidth - marginPx - textWidth, floor(centerX + halfChord - textWidth).toInt())
        if (minLeft > maxLeft) {
            ((viewportWidth - textWidth) / 2f).roundToInt()
        } else {
            (cx - textWidth / 2f).roundToInt().coerceIn(minLeft, maxLeft)
        }
    }
    return IntOffset(left, top)
}

internal fun wearBlindPopFontSp(
    overlayWidthDp: Float,
    text: String,
    fontScale: Float
): Float = wearFitFontSp(
    availableWidthDp = wearRingChordWidthDp(overlayWidthDp, 0.56f),
    text = text,
    fontScale = fontScale,
    baseSp = 14f,
    minSp = 10f,
    maxScale = 1.15f
)

@Composable
private fun WearBlindPop(points: Int, angle: Float) {
    val density = LocalDensity.current
    val blindText = stringResource(R.string.blind_plus, points)
    val marginPx = with(density) { 12.dp.roundToPx() }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val popSize = wearBlindPopFontSp(
            overlayWidthDp = maxWidth.value,
            text = blindText,
            fontScale = density.fontScale
        ).sp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layout { measurable, constraints ->
                    val maxTextWidth = (constraints.maxWidth - 2 * marginPx).coerceAtLeast(0)
                    val placeable = measurable.measure(
                        constraints.copy(
                            minWidth = 0,
                            maxWidth = maxTextWidth,
                            minHeight = 0
                        )
                    )
                    val w = constraints.maxWidth
                    val h = constraints.maxHeight
                    val offset = wearBlindPopOffset(
                        viewportWidth = w,
                        viewportHeight = h,
                        textWidth = placeable.width,
                        textHeight = placeable.height,
                        angle = angle,
                        marginPx = marginPx
                    )
                    layout(w, h) {
                        placeable.place(offset.x, offset.y)
                    }
                }
        ) {
            Text(
                text = blindText,
                color = WearBlindColor,
                fontSize = popSize,
                lineHeight = wearLineHeight(popSize),
                fontFamily = WearBytesized,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Wolkenweiß mit Blaustich, wie BlindPopColor am Telefon. */
private val WearBlindColor = Color(0xFFE8F2FF)

/** Text zu einer Todesursache, oder null für NONE. */
private fun deathCauseRes(cause: DeathCause): Int? = when (cause) {
    DeathCause.NONE -> null
    DeathCause.EARLY -> R.string.death_early
    DeathCause.LATE -> R.string.death_late
    DeathCause.MISSED -> R.string.death_missed
    DeathCause.TRAP -> R.string.death_trap
}

/** Kurze Twist-Erklärung fürs Game-Over. */
private fun lessonRes(twist: Twist): Int = when (twist) {
    Twist.PULSE -> R.string.lesson_pulse
    Twist.DRIFT -> R.string.lesson_drift
    Twist.GHOST -> R.string.lesson_ghost
    Twist.FAKE -> R.string.lesson_fake
    Twist.CHAIN -> R.string.lesson_chain
    Twist.MIRROR -> R.string.lesson_mirror
    Twist.TEMPO -> R.string.lesson_tempo
}

/** Name einer Welt, wie am Telefon übersetzt. */
private fun sceneNameRes(scene: SceneId): Int = when (scene) {
    SceneId.WIESE -> R.string.scene_wiese
    SceneId.WUESTE -> R.string.scene_wueste
    SceneId.MEER -> R.string.scene_meer
    SceneId.BERG -> R.string.scene_berg
    SceneId.STADT -> R.string.scene_stadt
    SceneId.WELTRAUM -> R.string.scene_weltraum
    SceneId.VULKAN -> R.string.scene_vulkan
    SceneId.TIEFSEE -> R.string.scene_tiefsee
    SceneId.KIRSCHBLUETE -> R.string.scene_kirschbluete
    SceneId.POLARLICHT -> R.string.scene_polarlicht
    SceneId.FABRIK -> R.string.scene_fabrik
}

/** Name eines Ton-Sets, wie am Telefon übersetzt. */
private fun soundNameRes(set: SoundSetId): Int = when (set) {
    SoundSetId.KLASSIK -> R.string.sound_klassik
    SoundSetId.GLOCKE -> R.string.sound_glocke
    SoundSetId.AMBOSS -> R.string.sound_amboss
    SoundSetId.TROMMEL -> R.string.sound_trommel
    SoundSetId.ORGEL -> R.string.sound_orgel
    SoundSetId.PFEIFE -> R.string.sound_pfeife
    SoundSetId.LASER -> R.string.sound_laser
    SoundSetId.ROBOTER -> R.string.sound_roboter
    SoundSetId.SUBBASS -> R.string.sound_subbass
    SoundSetId.HARFE -> R.string.sound_harfe
    SoundSetId.SYNTH -> R.string.sound_synth
    SoundSetId.KRISTALL -> R.string.sound_kristall
}

/** Name eines Schweifs, wie am Telefon übersetzt. */
private fun trailNameRes(trail: TrailId): Int = when (trail) {
    TrailId.KEINE -> R.string.trail_keine
    TrailId.FUNKEN -> R.string.trail_funken
    TrailId.SCHATTEN -> R.string.trail_schatten
    TrailId.STERNE -> R.string.trail_sterne
    TrailId.FEUER -> R.string.trail_feuer
    TrailId.EIS -> R.string.trail_eis
    TrailId.BLITZ -> R.string.trail_blitz
    TrailId.HERZEN -> R.string.trail_herzen
    TrailId.REGENBOGEN -> R.string.trail_regenbogen
    TrailId.KOSMOS -> R.string.trail_kosmos
}

@Composable
private fun WearReadyOverlay(
    notYet: Boolean,
    bestScore: Int,
    soundOn: Boolean,
    dailyMode: Boolean,
    dailyBestToday: Int,
    dailyStreak: Int,
    onToggleMode: () -> Unit,
    skin: WearDotSkin,
    scene: SceneId,
    hour: Int,
    month: Int,
    onOpen: (WearPickerKind) -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val overlayWidth = maxWidth
        val fontScale = LocalDensity.current.fontScale
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // TIPP steht ruhig (Plan 8.5 AP-24): Der Lauf startet erst mit
            // einem Tap im Grün, ein blinkendes TIPP lockte zum Tap zur
            // falschen Zeit. Ein Tap daneben ersetzt es 0,7 s lang durch
            // NOCH NICHT, auf jedem Eingabeweg. Feste Zeilenhöhe, damit
            // der Wechsel die Zeilen darunter nicht verschiebt.
            Box(modifier = Modifier.heightIn(min = 34.dp), contentAlignment = Alignment.Center) {
                if (notYet) {
                    val notYetText = stringResource(R.string.not_yet)
                    val notYetSize = wearFitFontSp(
                        availableWidthDp = wearRingChordWidthDp(overlayWidth.value, 0.60f),
                        text = notYetText,
                        fontScale = fontScale,
                        baseSp = 20f,
                        minSp = 13f
                    ).sp
                    WearHeadline(
                        text = notYetText,
                        fontSize = notYetSize,
                        lineHeight = wearLineHeight(notYetSize)
                    )
                } else {
                    val tapSize = wearSp(26f)
                    Text(
                        text = stringResource(R.string.tap),
                        color = Color.White,
                        fontSize = tapSize,
                        lineHeight = wearLineHeight(tapSize),
                        fontFamily = WearBytesized
                    )
                }
            }
            if (dailyMode) {
                // Im DAILY-Modus zählen die Tages-Stände statt des
                // Classic-Rekords: Tagesbest und Serie in einer Zeile —
                // sie fehlt, solange beides bei 0 steht (wie am Phone).
                if (dailyBestToday > 0 || dailyStreak > 0) {
                    val dailyLineText = formatWearDailyLine(
                        todayText = if (dailyBestToday > 0) {
                            stringResource(R.string.today_score, dailyBestToday)
                        } else {
                            null
                        },
                        streakText = if (dailyStreak > 0) {
                            stringResource(R.string.streak, dailyStreak)
                        } else {
                            null
                        }
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val dailyLineSize = wearFitFontSp(
                        availableWidthDp = wearRingChordWidthDp(overlayWidth.value, 0.70f),
                        text = dailyLineText,
                        fontScale = LocalDensity.current.fontScale,
                        baseSp = 14f,
                        minSp = 9.5f
                    ).sp
                    Text(
                        text = dailyLineText,
                        color = WearDotBody,
                        fontSize = dailyLineSize,
                        lineHeight = wearLineHeight(dailyLineSize),
                        fontFamily = WearBytesized,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            } else if (bestScore > 0) {
                // Wie am Phone: BEST nur zeigen, wenn schon ein Lauf gezählt
                // hat — ab Bronze mit der aktuellen Medaillen-Münze daneben.
                Spacer(modifier = Modifier.height(4.dp))
                val tier = WearMedalTier.forScore(bestScore)
                val bestText = stringResource(R.string.best, bestScore)
                val bestAvailableDp = (wearRingChordWidthDp(overlayWidth.value, 0.68f) - if (tier != null) 19f else 0f)
                    .coerceAtLeast(64f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    tier?.let {
                        WearMedalCoin(tier = it, coinSize = 14.dp)
                        Spacer(modifier = Modifier.width(5.dp))
                    }
                    val bestSize = wearFitFontSp(
                        availableWidthDp = bestAvailableDp,
                        text = bestText,
                        fontScale = fontScale,
                        baseSp = 16f,
                        minSp = 11f
                    ).sp
                    Text(
                        text = bestText,
                        color = Color.White,
                        fontSize = bestSize,
                        lineHeight = wearLineHeight(bestSize),
                        fontFamily = WearBytesized,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            WearModeSwitch(dailyMode = dailyMode, onToggle = onToggleMode)
            Spacer(modifier = Modifier.height(4.dp))
            // Untere Zeile: die kleine Sammlung — Vogel, Welt, Ton. Jeder
            // Knopf hat einen eigenen Tap-Handler: detectTapGestures
            // verbraucht das Aufsetzen, dadurch startet der ganzflächige
            // Tap der Parent-Box hier nicht mit. Das Padding liegt
            // INNERHALB des pointerInput-Knotens und vergrößert so die
            // Tap-Fläche. Die Knöpfe zeigen die aktuelle Wahl — nicht der
            // (in READY weiter kreisende) Vogel: Ein bewegtes Ziel wäre
            // auf dem kleinen Display kaum zu treffen.
            Row(verticalAlignment = Alignment.CenterVertically) {
                WearIconButton(
                    contentDescription = stringResource(R.string.cd_skins),
                    onTap = { onOpen(WearPickerKind.SKIN) }
                ) {
                    drawWearSkinCoin(skin, hour, month)
                }
                WearIconButton(
                    contentDescription = stringResource(R.string.cd_worlds),
                    onTap = { onOpen(WearPickerKind.SCENE) }
                ) {
                    drawWearSceneCoin(scene)
                }
                WearIconButton(
                    contentDescription = stringResource(R.string.cd_sounds),
                    onTap = { onOpen(WearPickerKind.SOUND) }
                ) {
                    drawWearSpeaker(muted = !soundOn, color = WearTextDark)
                }
                WearIconButton(
                    contentDescription = stringResource(R.string.cd_trails),
                    onTap = { onOpen(WearPickerKind.TRAIL) }
                ) {
                    drawWearTrailIcon()
                }
                WearIconButton(
                    contentDescription = stringResource(R.string.cd_leaderboard),
                    onTap = { onOpen(WearPickerKind.LEADERBOARD) }
                ) {
                    drawWearTrophyIcon()
                }
            }
        }
    }
}

/**
 * Ein Symbol-Taster der Startzeile wie der Eckknopf am Telefon: Sand im
 * Pixelrahmen, Schatten unten rechts, beim Drücken sinkt er samt Symbol
 * in den Schatten ein. 3 dp Tap-Polster ringsum, das Polster liegt im
 * pointerInput-Knoten und zählt mit.
 */
@Composable
private fun WearIconButton(
    contentDescription: String,
    onTap: () -> Unit,
    icon: DrawScope.() -> Unit
) {
    val m = rememberTasterMetrics()
    val currentOnTap by rememberUpdatedState(onTap)
    var pressed by remember { mutableStateOf(false) }
    val sink = if (pressed) TASTER_SHADOW else 0.dp
    Box(
        modifier = Modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        try {
                            tryAwaitRelease()
                        } finally {
                            pressed = false
                        }
                    },
                    onTap = { currentOnTap() }
                )
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                this.contentDescription = contentDescription
                onClick {
                    currentOnTap()
                    true
                }
            }
            .padding(2.dp)
    ) {
        Canvas(modifier = Modifier.size(ICON_TASTER + TASTER_SHADOW)) {
            drawWearTaster(m, pressed)
        }
        Box(
            modifier = Modifier
                .size(ICON_TASTER)
                .offset(x = sink, y = sink),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(14.dp)) { icon() }
        }
    }
}

/**
 * Modus-Umschalter CLASSIC/DAILY als Kippschalter: ein Taster mit zwei
 * Hälften, die aktive steht erhaben in Sand, die andere liegt
 * eingedrückt und dunkler daneben (drawWearModeSwitch). Nur zwei Modi,
 * darum reicht ein gemeinsames Tap-Ziel für den ganzen Schalter
 * (größer und damit treffsicherer als zwei einzelne Wörter).
 */
@Composable
private fun WearModeSwitch(
    dailyMode: Boolean,
    onToggle: () -> Unit,
    halfWidth: Dp = MODE_HALF,
    halfVerticalPad: Dp = 4.dp,
    outerVerticalPad: Dp = 2.dp,
    locked: Boolean = false
) {
    val m = rememberTasterMetrics()
    val currentOnToggle by rememberUpdatedState(onToggle)
    val isLocked by rememberUpdatedState(locked)
    val classicLabel = stringResource(R.string.classic)
    val dailyLabel = stringResource(R.string.daily)
    Row(
        modifier = Modifier
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (isLocked) event.changes.forEach { it.consume() }
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onTap = { if (!isLocked) currentOnToggle() })
            }
            .semantics(mergeDescendants = true) {
                role = Role.Switch
                toggleableState = ToggleableState(dailyMode)
                stateDescription = if (dailyMode) dailyLabel else classicLabel
                if (locked) disabled()
                onClick {
                    if (!isLocked) {
                        currentOnToggle()
                        true
                    } else {
                        false
                    }
                }
            }
            .padding(horizontal = 4.dp, vertical = outerVerticalPad)
            .drawBehind { drawWearModeSwitch(m, activeRight = dailyMode) }
            .padding(end = TASTER_SHADOW, bottom = TASTER_SHADOW)
    ) {
        WearModeHalf(label = classicLabel, active = !dailyMode, halfWidth = halfWidth, verticalPad = halfVerticalPad)
        WearModeHalf(label = dailyLabel, active = dailyMode, halfWidth = halfWidth, verticalPad = halfVerticalPad)
    }
}

@Composable
private fun WearModeHalf(
    label: String,
    active: Boolean,
    halfWidth: Dp = MODE_HALF,
    verticalPad: Dp = 4.dp
) {
    Box(
        modifier = Modifier
            .width(halfWidth)
            .padding(vertical = verticalPad),
        contentAlignment = Alignment.Center
    ) {
        val modeSize = wearModeHalfFontSp(label, LocalDensity.current.fontScale, halfWidth.value).sp
        Text(
            text = label,
            color = WearTextDark.copy(alpha = if (active) 1f else 0.5f),
            fontSize = modeSize,
            lineHeight = wearLineHeight(modeSize),
            fontFamily = WearBytesized,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun WearRunningOverlay(
    score: Int,
    daily: Boolean,
    recordBannerTimeLeft: () -> Float,
    chainBannerTimeLeft: () -> Float,
    perfectPoints: Int,
    deathCause: DeathCause
) {
    val scoreScale = remember { Animatable(1f) }
    LaunchedEffect(score) {
        if (score <= 0) {
            scoreScale.snapTo(1f)
        } else {
            scoreScale.snapTo(if (perfectPoints > 0) 1.20f else 1.12f)
            scoreScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing)
            )
        }
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val overlayWidth = maxWidth
        val overlayHeight = maxHeight
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val runningScoreSize = wearSp(44f, maxScale = 1.1f)
            Text(
                text = score.toString(),
                color = Color.White,
                fontSize = runningScoreSize,
                lineHeight = wearLineHeight(runningScoreSize),
                fontFamily = WearScoreDigits,
                modifier = Modifier.graphicsLayer {
                    scaleX = scoreScale.value
                    scaleY = scoreScale.value
                }
            )
            // Dezenter Modus-Hinweis direkt unterm Score (wie ScoreHud am
            // Phone) — oben gehört der Platz dem Rekord-Banner, und am
            // runden Rand würde die Zeile ohnehin angeschnitten.
            if (daily) {
                val dailyLabelSize = wearSp(12f)
                Text(
                    text = stringResource(R.string.daily),
                    color = WearDotBody,
                    fontSize = dailyLabelSize,
                    lineHeight = wearLineHeight(dailyLabelSize),
                    fontFamily = WearBytesized
                )
            }
            // Feste Zeilenhöhe für PERFEKT bzw. die Todesursache, damit
            // der Score nicht bei jedem Perfekt-Treffer hüpft. Am Telefon
            // stehen beide unter dem Ring; auf der Uhr ist unter dem Ring
            // kein Platz, dafür liegt der Blick ohnehin in der Mitte.
            Box(modifier = Modifier.heightIn(min = 20.dp), contentAlignment = Alignment.Center) {
                val fontScale = LocalDensity.current.fontScale
                val feedbackWidthDp = wearRingChordWidthDp(overlayWidth.value, 0.62f)
                val cause = deathCauseRes(deathCause)
                when {
                    cause != null -> {
                        val causeText = stringResource(cause)
                        val causeSize = wearFitFontSp(
                            availableWidthDp = feedbackWidthDp,
                            text = causeText,
                            fontScale = fontScale,
                            baseSp = 16f,
                            minSp = 11f
                        ).sp
                        WearHeadline(
                            text = causeText,
                            fontSize = causeSize,
                            lineHeight = wearLineHeight(causeSize)
                        )
                    }
                    perfectPoints > 0 -> {
                        val perfectText = stringResource(R.string.perfect_plus, perfectPoints)
                        val perfectSize = wearFitFontSp(
                            availableWidthDp = feedbackWidthDp,
                            text = perfectText,
                            fontScale = fontScale,
                            baseSp = 15f,
                            minSp = 11f
                        ).sp
                        Text(
                            text = perfectText,
                            color = WearCelebrateGold,
                            fontSize = perfectSize,
                            lineHeight = wearLineHeight(perfectSize),
                            fontFamily = WearBytesized,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        // "REKORD GEKNACKT!" oben im Ring, sobald der Lauf den alten
        // Bestwert überholt (Timer im Controller, wie die Live-Feier am
        // Phone) — blendet am Ende weich aus statt hart zu verschwinden.
        // „NOCH EINE!“ (KETTE) steht an derselben Stelle; der Rekord hat
        // Vorrang, wie am Telefon (Priorität 2 gegen 1).
        //
        // Welches Banner steht, entscheidet derivedStateOf — das ändert
        // sich nur beim Ein- und Ausblenden. Die Restzeit selbst liest
        // erst graphicsLayer: Das Ausblenden kostet so je Frame nur eine
        // Layer-Eigenschaft statt Recomposition plus Text-Neuzeichnen.
        val bannerRes by remember(recordBannerTimeLeft, chainBannerTimeLeft) {
            derivedStateOf {
                when {
                    recordBannerTimeLeft() > 0f -> R.string.banner_record
                    chainBannerTimeLeft() > 0f -> R.string.banner_chain
                    else -> null
                }
            }
        }
        bannerRes?.let { res ->
            val bannerText = stringResource(res)
            val bannerInset = wearTopBannerHorizontalInsetDp(overlayWidth.value).dp
            val bannerSize = wearFitFontSp(
                availableWidthDp = wearRingChordWidthDp(overlayWidth.value, 0.54f),
                text = bannerText,
                fontScale = LocalDensity.current.fontScale,
                baseSp = 14f,
                minSp = 9.5f,
                maxScale = 1.1f
            ).sp
            WearHeadline(
                text = bannerText,
                fontSize = bannerSize,
                lineHeight = wearLineHeight(bannerSize),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = overlayHeight * WEAR_BANNER_TOP_SHARE, start = bannerInset, end = bannerInset)
                    .graphicsLayer {
                        val left = if (res == R.string.banner_record) recordBannerTimeLeft() else chainBannerTimeLeft()
                        alpha = (left / BANNER_FADE_SECONDS).coerceIn(0f, 1f)
                    }
            )
        }
    }
}

@Composable
private fun WearOverOverlay(
    score: Int,
    bestScore: Int,
    isNewRecord: Boolean,
    taunt: String,
    deathCause: DeathCause,
    lesson: Twist?,
    tapHintVisible: Boolean,
    dailyMode: Boolean,
    dailyBestToday: Int,
    dailyStreak: Int,
    onToggleMode: () -> Unit,
    modeSwitchLocked: Boolean = false
) {
    val m = rememberTasterMetrics()
    BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val overlayWidth = maxWidth
        val overlayHeight = maxHeight
        val fontScale = LocalDensity.current.fontScale
        val cause = deathCauseRes(deathCause)
        val tier = WearMedalTier.forScore(score)
        // Bei neuem Rekord gewinnt die Feier, danach die Erklärung
        // eines neuen Twists (einmal je Twist, siehe WearLessons), sonst
        // der Spott — höchstens zwei Zeilen, mehr trägt das runde Display nicht.
        val displayedLesson = WearLessons.displayedLesson(lesson, isNewRecord)
        val subtitle = when {
            isNewRecord -> stringResource(R.string.new_record)
            displayedLesson != null -> stringResource(lessonRes(displayedLesson))
            else -> taunt
        }
        val showDailyLine = dailyMode && (dailyBestToday > 0 || dailyStreak > 0)
        val subtitleWidthDp = (overlayWidth - 40.dp).value
        val resolved = resolveWearOverLayout(
            overlayWidthDp = overlayWidth.value,
            overlayHeightDp = overlayHeight.value,
            fontScale = fontScale,
            hasCause = cause != null,
            hasMedal = tier != null,
            subtitle = subtitle,
            subtitleWidthDp = subtitleWidthDp,
            hasDailyLine = showDailyLine
        )
        val layout = resolved.metrics
        val panelInnerWidthDp = wearOverPanelInnerWidthDp(overlayWidth.value, layout.panelPadHDp)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Score, Ursache, Medaille und Rekord liegen auf einem
            // Sand-Panel wie die Game-Over-Karte am Telefon; Spott, TIPP
            // und Schalter stehen darunter frei auf der Welt.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .drawBehind { drawWearPanel(m) }
                    .padding(end = TASTER_SHADOW, bottom = TASTER_SHADOW)
                    .padding(horizontal = layout.panelPadHDp.dp, vertical = layout.panelPadVDp.dp)
            ) {
                val overScoreSize = wearSp(layout.scoreBaseSp, maxScale = 1.1f)
                Text(
                    text = score.toString(),
                    color = WearTextDark,
                    fontSize = overScoreSize,
                    lineHeight = wearLineHeight(overScoreSize),
                    fontFamily = WearScoreDigits
                )
                // Warum es vorbei ist, klein unter dem Score — wie am Telefon
                // unter dem Titel des Game-Overs.
                cause?.let { causeRes ->
                    val causeText = stringResource(causeRes)
                    val causeSize = wearFitFontSp(
                        availableWidthDp = panelInnerWidthDp,
                        text = causeText,
                        fontScale = fontScale,
                        baseSp = layout.causeBaseSp,
                        minSp = minOf(9.5f, layout.causeBaseSp)
                    ).sp
                    Text(
                        text = causeText,
                        color = WearCauseOnSand,
                        fontSize = causeSize,
                        lineHeight = wearLineHeight(causeSize),
                        fontFamily = WearBytesized,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                // Medaillen-Zeile ab Bronze: Münze plus Stufen-Name — klein
                // unter dem Score, der bleibt der Star. Der Name steht in
                // Dunkel: Die Medaillenfarben verschwinden auf Sand.
                tier?.let { medalTier ->
                    val medalText = stringResource(medalTier.nameRes)
                    val medalSize = wearFitFontSp(
                        availableWidthDp = (panelInnerWidthDp - layout.medalCoinDp - 5f).coerceAtLeast(54f),
                        text = medalText,
                        fontScale = fontScale,
                        baseSp = layout.medalBaseSp,
                        minSp = minOf(9.5f, layout.medalBaseSp)
                    ).sp
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        WearMedalCoin(tier = medalTier, coinSize = layout.medalCoinDp.dp)
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = medalText,
                            color = WearTextDark,
                            fontSize = medalSize,
                            lineHeight = wearLineHeight(medalSize),
                            fontFamily = WearBytesized,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                val bestText = stringResource(R.string.best, bestScore)
                val bestSize = wearFitFontSp(
                    availableWidthDp = panelInnerWidthDp,
                    text = bestText,
                    fontScale = fontScale,
                    baseSp = layout.bestBaseSp,
                    minSp = minOf(10f, layout.bestBaseSp)
                ).sp
                Text(
                    text = bestText,
                    color = if (isNewRecord) WearRecordRed else WearTextDark,
                    fontSize = bestSize,
                    lineHeight = wearLineHeight(bestSize),
                    fontFamily = WearBytesized,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            resolved.subtitleLayout?.let { subtitleLayout ->
                val subtitleSize = subtitleLayout.fontSizeSp.sp
                Spacer(modifier = Modifier.height(layout.subtitleGapDp.dp))
                Text(
                    text = subtitleLayout.text,
                    color = when {
                        isNewRecord -> WearCelebrateGold
                        displayedLesson != null -> WearDotBody
                        else -> Color.White.copy(alpha = 0.8f)
                    },
                    fontSize = subtitleSize,
                    lineHeight = wearLineHeight(subtitleSize),
                    fontFamily = WearBytesized,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
            }
            // Nach einem Daily-Lauf: Tagesbest und Serie kompakt in einer
            // Zeile (wie die Daily-Zeile im GameOverOverlay am Phone).
            if (showDailyLine) {
                val dailyLineText = formatWearDailyLine(
                    todayText = if (dailyBestToday > 0) {
                        stringResource(R.string.today_score, dailyBestToday)
                    } else {
                        null
                    },
                    streakText = if (dailyStreak > 0) {
                        stringResource(R.string.streak, dailyStreak)
                    } else {
                        null
                    }
                )
                val dailyLineSize = wearFitFontSp(
                    availableWidthDp = wearRingChordWidthDp(overlayWidth.value, 0.72f),
                    text = dailyLineText,
                    fontScale = fontScale,
                    baseSp = layout.dailyBaseSp,
                    minSp = minOf(9f, layout.dailyBaseSp)
                ).sp
                Spacer(modifier = Modifier.height(layout.dailyGapDp.dp))
                Text(
                    text = dailyLineText,
                    color = WearDotBody,
                    fontSize = dailyLineSize,
                    lineHeight = wearLineHeight(dailyLineSize),
                    fontFamily = WearBytesized,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
            }
            // Erst nach RESTART_LOCK zeigen, sonst wirkt ein Wut-Tap direkt
            // nach dem Tod wie eine funktionslose Anzeige statt wie eine
            // echte Sperre. Ohne Blinken, wie im READY.
            Spacer(modifier = Modifier.height(layout.tapGapDp.dp))
            val overTapSize = wearSp(layout.tapBaseSp)
            Text(
                text = stringResource(R.string.tap),
                color = Color.White,
                fontSize = overTapSize,
                lineHeight = wearLineHeight(overTapSize),
                fontFamily = WearBytesized,
                modifier = Modifier
                    .graphicsLayer { alpha = if (tapHintVisible) 1f else 0f }
                    .then(if (!tapHintVisible) Modifier.clearAndSetSemantics {} else Modifier)
            )
            // Der Umschalter auch hier: Ein Tap in OVER startet sofort den
            // nächsten Lauf, zurück ins READY-Overlay führt sonst kein Weg —
            // ohne diese Zeile käme man aus der Daily nie zurück zu CLASSIC
            // (und umgekehrt), ohne die App zu verlassen.
            Spacer(modifier = Modifier.height(layout.modeGapDp.dp))
            WearModeSwitch(
                dailyMode = dailyMode,
                onToggle = onToggleMode,
                halfWidth = layout.modeHalfDp.dp,
                halfVerticalPad = layout.modeHalfPadVDp.dp,
                outerVerticalPad = layout.modeOuterPadVDp.dp,
                locked = modeSwitchLocked
            )
        }
    }
}

internal fun formatWearDailyLine(todayText: String?, streakText: String?): String = when {
    todayText != null && streakText != null -> "$todayText  ·  $streakText"
    todayText != null -> todayText
    streakText != null -> streakText
    else -> ""
}

/** Das Standbild einer Spur im Wähler, dasselbe wie in der Sammlung am Telefon. */
private fun DrawScope.drawWearTrailSwatch(trail: TrailId) {
    val d = size.minDimension
    if (trail == TrailId.KEINE) {
        drawRect(Color(TrailPaint.of(trail).primary), Offset(d * 0.4f, d * 0.4f), Size(d * 0.2f, d * 0.2f))
        return
    }
    clipRect(0f, 0f, d, d) { drawWearTrailRects(TrailTile.of(trail).rects(d)) }
}

private fun DrawScope.drawWearTrailIcon() {
    val d = size.minDimension
    drawRect(WearTextDark, androidx.compose.ui.geometry.Offset(d * 0.12f, d * 0.62f), androidx.compose.ui.geometry.Size(d * 0.2f, d * 0.2f))
    drawRect(Color(0xFFFF8A2B), androidx.compose.ui.geometry.Offset(d * 0.38f, d * 0.40f), androidx.compose.ui.geometry.Size(d * 0.24f, d * 0.24f))
    drawRect(WearDotBody, androidx.compose.ui.geometry.Offset(d * 0.64f, d * 0.14f), androidx.compose.ui.geometry.Size(d * 0.28f, d * 0.28f))
}

private fun DrawScope.drawWearTrophyIcon() {
    val d = size.minDimension
    val u = d / 7f
    drawRect(WearTextDark, androidx.compose.ui.geometry.Offset(u, 0f), androidx.compose.ui.geometry.Size(5 * u, 3 * u))
    drawRect(WearDotBody, androidx.compose.ui.geometry.Offset(2 * u, u), androidx.compose.ui.geometry.Size(3 * u, 2 * u))
    drawRect(WearTextDark, androidx.compose.ui.geometry.Offset(3 * u, 3 * u), androidx.compose.ui.geometry.Size(u, 2 * u))
    drawRect(WearTextDark, androidx.compose.ui.geometry.Offset(2 * u, 5 * u), androidx.compose.ui.geometry.Size(3 * u, u))
}

@Composable
private fun WearLeaderboardOverlay(
    board: LeaderboardBoard,
    entries: List<de.robinrehbein.punkt.game.LeaderboardEntry>,
    loading: Boolean,
    error: Boolean,
    hasName: Boolean,
    onSwitchBoard: (LeaderboardBoard) -> Unit,
    onClose: () -> Unit
) {
    val listState = rememberScalingLazyListState(initialCenterItemIndex = 0)
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
    BackHandler(onBack = onClose)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.90f))
            .pointerInput(Unit) { detectTapGestures(onTap = {}) }
    ) {
        Scaffold(
            positionIndicator = {
                PositionIndicator(scalingLazyListState = listState)
            }
        ) {
            ScalingLazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .rotaryScrollable(
                        behavior = RotaryScrollableDefaults.behavior(scrollableState = listState),
                        focusRequester = focusRequester
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                item {
                    val headSize = wearSp(14f)
                    Text(
                        text = stringResource(R.string.leaderboard),
                        color = WearDotBody,
                        fontSize = headSize,
                        lineHeight = wearLineHeight(headSize),
                        fontFamily = WearBytesized
                    )
                }
                item {
                    Row(modifier = Modifier.padding(vertical = 4.dp)) {
                        listOf(LeaderboardBoard.ALL_TIME to R.string.lb_alltime, LeaderboardBoard.DAILY to R.string.lb_daily).forEach { (b, resId) ->
                            val active = board == b
                            Text(
                                text = stringResource(resId),
                                color = if (active) WearTextDark else Color.White,
                                fontSize = wearSp(11f),
                                fontFamily = WearBytesized,
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .background(if (active) WearDotBody else WearOutlineColor)
                                    .pointerInput(b) { detectTapGestures(onTap = { onSwitchBoard(b) }) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                if (!hasName) {
                    item {
                        Text(
                            text = stringResource(R.string.lb_set_name_phone),
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = wearSp(9f),
                            fontFamily = WearBytesized,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                        )
                    }
                }
                when {
                    loading -> item {
                        Text(
                            text = stringResource(R.string.lb_loading),
                            color = Color.White,
                            fontSize = wearSp(11f),
                            fontFamily = WearBytesized,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                    error -> item {
                        Text(
                            text = stringResource(R.string.lb_error),
                            color = WearRecordRed,
                            fontSize = wearSp(11f),
                            fontFamily = WearBytesized,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                    entries.isEmpty() -> item {
                        Text(
                            text = stringResource(R.string.lb_empty),
                            color = Color.White.copy(alpha = 0.75f),
                            fontSize = wearSp(11f),
                            fontFamily = WearBytesized,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                    else -> items(entries.size) { index ->
                        val e = entries[index]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth(0.76f)
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${index + 1}.",
                                color = if (index < 3) WearDotBody else Color.White.copy(alpha = 0.65f),
                                fontSize = wearSp(10f),
                                fontFamily = WearBytesized,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.width(24.dp)
                            )
                            Text(
                                text = e.name,
                                color = Color.White,
                                fontSize = wearSp(10f),
                                fontFamily = WearBytesized,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = e.score.toString(),
                                color = WearDotBody,
                                fontSize = wearSp(10f),
                                fontFamily = WearBytesized,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                item {
                    Text(
                        text = stringResource(R.string.back),
                        color = WearTextDark,
                        fontSize = wearSp(11f),
                        fontFamily = WearBytesized,
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .background(WearDotBody)
                            .pointerInput(Unit) { detectTapGestures(onTap = { onClose() }) }
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun WearMedalCoin(tier: WearMedalTier, coinSize: Dp) {
    Canvas(modifier = Modifier.size(coinSize)) {
        drawWearMedalCoin(tier)
    }
}
