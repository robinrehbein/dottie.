package de.robinrehbein.punkt.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.robinrehbein.punkt.game.DeathCause
import de.robinrehbein.punkt.ui.resources.Res
import de.robinrehbein.punkt.ui.resources.death_bomb_lesson
import de.robinrehbein.punkt.ui.resources.death_cause_margin
import de.robinrehbein.punkt.ui.resources.death_early
import de.robinrehbein.punkt.ui.resources.death_late
import de.robinrehbein.punkt.ui.resources.death_missed
import de.robinrehbein.punkt.ui.resources.death_trap
import de.robinrehbein.punkt.ui.world.DOT_RADIUS_SHARE
import de.robinrehbein.punkt.ui.world.ringGeometry
import kotlin.math.min
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Todesursache nach jedem Aus (Plan 3.2): ZU FRÜH, ZU SPÄT, VERPASST oder
 * BOOM!. Wer sieht, WARUM es vorbei ist, ärgert sich über sich selbst
 * statt über das Spiel — und will es gleich noch einmal wissen.
 *
 * Die Quelle ist allein [de.robinrehbein.punkt.game.TimingGame.lastDeathCause]:
 * Die Engine hält die Ursache im Moment des Taps fest. Aus dem Zustand
 * beim späteren Died-Event ließe sie sich nicht mehr sicher ablesen
 * (Plan 8.7).
 */

/** Der Text zu einer Ursache, oder null für [DeathCause.NONE]. */
internal fun deathCauseText(cause: DeathCause): StringResource? = when (cause) {
    DeathCause.NONE -> null
    DeathCause.EARLY -> Res.string.death_early
    DeathCause.LATE -> Res.string.death_late
    DeathCause.MISSED -> Res.string.death_missed
    DeathCause.TRAP -> Res.string.death_trap
}

/**
 * Die Fläche für die Ursache am Ring: direkt unter der Kreisbahn, mit
 * Abstand für den Vogel (der über die Bahn hinausragt) und die Bahn
 * selbst. Nicht im Ring: Dort stehen Zone und Fallen, und der Vogel
 * hüpft beim Sturz hindurch. Nicht darüber: Dort steht die Punktzahl,
 * und auf kurzen Displays reicht der Platz zwischen ihr und dem Ring
 * nicht für zwei Zeilen.
 *
 * Eine reine Funktion der Bildgröße, damit ein Test sie auf jedem
 * Format gegen [ringGeometry] prüfen kann.
 */
fun deathCauseLabelArea(size: Size): Rect {
    val ring = ringGeometry(size)
    val top = ring.cy + ring.radius + size.height * (DOT_RADIUS_SHARE + LABEL_GAP_SHARE)
    val bottom = min(top + size.height * LABEL_HEIGHT_SHARE, size.height * LABEL_MAX_BOTTOM_SHARE)
    return Rect(
        left = size.width * LABEL_SIDE_SHARE,
        top = top,
        right = size.width * (1f - LABEL_SIDE_SHARE),
        bottom = bottom
    )
}

/** Luft zwischen Vogel-Unterkante und Text, relativ zur Bildhöhe. */
private const val LABEL_GAP_SHARE = 0.012f

/** Höhe der Fläche, relativ zur Bildhöhe. */
private const val LABEL_HEIGHT_SHARE = 0.16f

/** Tiefer als hier beginnt die Gestenleiste. */
private const val LABEL_MAX_BOTTOM_SHARE = 0.95f

/** Seitlicher Rand der Fläche, relativ zur Bildbreite. */
private const val LABEL_SIDE_SHARE = 0.04f

/** Höhe, die Ursache und Lektion zusammen brauchen (siehe [DeathCauseLabel]). */
internal val DEATH_LABEL_CONTENT_HEIGHT = 76.dp

/**
 * Alle Ursachen in Weiß mit dunklem Schatten: Farbig (BOOM! in Orange
 * oder Rot) versank der Text vor dem Abendhimmel der Stufe 1.
 */
private val CauseColor = Color.White

/**
 * Die Ursache am Ring, während DYING (Freeze und Sturz). Beim ersten
 * Bomben-Tod steht darunter „BOMBE = NIE TIPPEN“ ([bombLesson]).
 * Füllt den ganzen Bildschirm, damit sich die Lage aus derselben
 * Bildgröße rechnet wie die Kreisbahn.
 */
internal const val DEATH_CAUSE_POP_PEAK_SCALE = 1.16f

internal fun deathCauseFitWidth(areaWidth: Dp): Dp =
    (areaWidth / DEATH_CAUSE_POP_PEAK_SCALE).coerceAtLeast(24.dp)

@Composable
fun DeathCauseLabel(
    cause: DeathCause,
    bombLesson: Boolean,
    modifier: Modifier = Modifier,
    /**
     * „KNAPP! 0,03 S" unter der Ursache (ab v2.36) — null, wenn es nichts
     * zu zeigen gibt (siehe [deathMarginText]).
     */
    margin: String? = null
) {
    val text = deathCauseText(cause) ?: return
    val pop = remember { Animatable(DEATH_CAUSE_POP_PEAK_SCALE) }
    LaunchedEffect(cause) {
        pop.snapTo(DEATH_CAUSE_POP_PEAK_SCALE)
        pop.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing)
        )
    }
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val area = with(density) {
            deathCauseLabelArea(Size(maxWidth.toPx(), maxHeight.toPx()))
        }
        val areaWidth = with(density) { area.width.toDp() }
        val fitWidth = deathCauseFitWidth(areaWidth)
        val causeLabel = bindSpacedPunctuation(stringResource(text))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(
                    x = with(density) { area.left.toDp() },
                    y = with(density) { area.top.toDp() }
                )
                .width(areaWidth)
                .graphicsLayer {
                    scaleX = pop.value
                    scaleY = pop.value
                }
        ) {
            val causeSize = singleLineFitSize(
                availableWidth = fitWidth,
                text = causeLabel,
                fontScale = density.fontScale,
                baseSp = 36f,
                minSp = 16f
            )
            Text(
                text = causeLabel,
                style = ScoreShadowStyle,
                fontSize = causeSize,
                lineHeight = proportionalLineHeight(causeSize, factor = 1.1f),
                color = CauseColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = fitWidth)
            )
            if (margin != null) {
                val boundMargin = bindSpacedPunctuation(margin)
                Spacer(modifier = Modifier.height(4.dp))
                val marginSize = singleLineFitSize(
                    availableWidth = fitWidth,
                    text = boundMargin,
                    fontScale = density.fontScale,
                    baseSp = 20f,
                    minSp = 10f
                )
                Text(
                    text = boundMargin,
                    style = ScoreShadowStyle,
                    fontSize = marginSize,
                    lineHeight = proportionalLineHeight(marginSize, factor = 1.15f),
                    color = CauseColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = fitWidth)
                )
            }
            if (bombLesson && cause == DeathCause.TRAP) {
                val bombLessonText = bindSpacedPunctuation(stringResource(Res.string.death_bomb_lesson))
                Spacer(modifier = Modifier.height(6.dp))
                val lessonSize = singleLineFitSize(
                    availableWidth = fitWidth,
                    text = bombLessonText,
                    fontScale = density.fontScale,
                    baseSp = 16f,
                    minSp = 9f
                )
                Text(
                    text = bombLessonText,
                    style = ScoreShadowStyle,
                    fontSize = lessonSize,
                    lineHeight = proportionalLineHeight(lessonSize, factor = 1.15f),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = fitWidth)
                )
            }
        }
    }
}

/**
 * Die Ursache in klein, für den Platz unter „GAME OVER“. Im Game-Over
 * steht sie noch einmal, weil der Blick dort landet, wenn der Sturz
 * vorbei ist.
 */
@Composable
fun DeathCauseSmall(cause: DeathCause, modifier: Modifier = Modifier, margin: String? = null) {
    val text = deathCauseText(cause) ?: return
    val label = stringResource(text)
    // „ZU FRÜH · KNAPP! 0,03 S" — der Abstand steht hinter der Ursache,
    // damit die Zeile auch ohne ihn aussieht wie bisher.
    val fullText = bindSpacedPunctuation(
        if (margin == null) label else stringResource(Res.string.death_cause_margin, label, margin)
    )
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = modifier.fillMaxWidth()
    ) {
        val smallSize = singleLineFitSize(
            availableWidth = (maxWidth - 32.dp).coerceAtLeast(24.dp),
            text = fullText,
            fontScale = fontScale,
            baseSp = 20f,
            minSp = 11f
        )
        Text(
            text = fullText,
            style = ScoreShadowStyle,
            fontSize = smallSize,
            lineHeight = proportionalLineHeight(smallSize, factor = 1.15f),
            color = CauseColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
    }
}
