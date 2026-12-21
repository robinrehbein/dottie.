package de.robinrehbein.punkt.ui.screens

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import de.robinrehbein.punkt.game.TimingGame
import de.robinrehbein.punkt.ui.resources.Res
import de.robinrehbein.punkt.ui.resources.fog_blind_plus
import de.robinrehbein.punkt.ui.world.ringGeometry
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import org.jetbrains.compose.resources.stringResource

/**
 * Kurze Pop- und Schwebe-Kurve fuer Treffer-Rufe (`PERFEKT! +n`, `BLIND! +1`).
 *
 * Bei `progress <= 0f` ruht der Ruf in voller Groesse und Deckkraft — so
 * bleiben Standbilder und bestehende Tests unveraendert. Ueber `0..1`
 * ploppt er knapp ein, steigt leicht auf und blendet im letzten Drittel aus.
 */
data class CalloutMotion(
    val scale: Float,
    val alpha: Float,
    val liftFraction: Float
)

fun calloutMotion(progress: Float): CalloutMotion {
    if (!progress.isFinite() || progress <= 0f) return CalloutMotion(1f, 1f, 0f)
    val p = progress.coerceIn(0f, 1f)
    val scale = when {
        p < 0.16f -> 0.86f + (p / 0.16f) * 0.28f
        p < 0.32f -> 1.14f - ((p - 0.16f) / 0.16f) * 0.14f
        else -> 1f
    }
    val alpha = if (p <= 0.68f) 1f else (1f - (p - 0.68f) / 0.32f).coerceIn(0f, 1f)
    val lift = 1f - (1f - p) * (1f - p)
    return CalloutMotion(scale = scale, alpha = alpha, liftFraction = lift)
}

/** Sichtbarkeitsdauer der Treffer-Rufe in Sekunden. */
internal const val HIT_CALLOUT_SECONDS = 0.6f

/** Groesste Pop-Skalierung der Treffer-Rufe (`calloutMotion`). */
internal const val CALLOUT_POP_PEAK_SCALE = 1.14f

/**
 * BLIND! +1 nach einem Treffer, solange der Punkt noch im Nebel steckte
 * (Plan 3.3, 8.6 #1). Der Pop nennt nur den Bonus, nicht den ganzen
 * Treffer: Der Treffer selbst zählt wie immer +1, der Nebel gibt +1 dazu.
 *
 * Er steht am Ring, dort, wo getroffen wurde, ein Stück zur Mitte hin
 * ([blindPopAnchor]): Der Blick ist in diesem Moment beim Vogel, nicht
 * unten bei den Bäumen, wo PERFEKT steht. Beides zugleich gibt es nicht,
 * der PERFEKT-Kern liegt immer hinter dem Nebel.
 *
 * Die Farbe ist das Weiß der Wolkenoberkante mit einem Hauch Blau, damit
 * der Pop zum Nebel gehört und nicht mit dem gelben PERFEKT verwechselt
 * wird. Wann er steht, sagt `isBlindPopShown`.
 *
 * @param bonus die Extrapunkte des Blindtreffers ([blindBonusPoints])
 * @param angle der Winkel des Vogels beim Treffer, wie `TimingGame.angle`
 */
internal fun blindPopFontSize(
    maxWidth: Dp,
    maxHeight: Dp,
    text: String,
    fontScale: Float
): TextUnit {
    val ringDiameter = minOf(maxWidth.value * 0.72f, maxHeight.value * 0.56f).dp
    val availableWidth = (minOf(maxWidth - 16.dp, ringDiameter) / CALLOUT_POP_PEAK_SCALE)
        .coerceAtLeast(24.dp)
    return singleLineFitSize(
        availableWidth = availableWidth,
        text = text,
        fontScale = fontScale,
        baseSp = 28f,
        minSp = 14f,
        maxFontScale = 1.2f
    )
}

internal fun clampPopOrigin(
    anchor: Float,
    size: Int,
    container: Int,
    pad: Int,
    peakScale: Float = CALLOUT_POP_PEAK_SCALE
): Int {
    val scale = if (peakScale.isFinite() && peakScale > 1f) peakScale else 1f
    val overhang = ceil(size * (scale - 1f) / 2f).toInt()
    val minPos = pad + overhang
    val maxPos = container - size - pad - overhang
    return if (minPos <= maxPos) {
        (anchor - size / 2f).roundToInt().coerceIn(minPos, maxPos)
    } else {
        ((container - size) / 2f).roundToInt()
    }
}

@Composable
fun BlindPop(
    bonus: Int,
    angle: Float,
    modifier: Modifier = Modifier,
    progress: () -> Float = { 0f }
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val label = bindSpacedPunctuation(stringResource(Res.string.fog_blind_plus, bonus))
        val popFontSize = blindPopFontSize(maxWidth, maxHeight, label, density.fontScale)
        val anchor = with(density) {
            blindPopAnchor(Size(maxWidth.toPx(), maxHeight.toPx()), angle)
        }
        Text(
            text = label,
            style = ScoreShadowStyle,
            fontSize = popFontSize,
            lineHeight = proportionalLineHeight(popFontSize, factor = 1.1f),
            color = BlindPopColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            // Mittig auf den Ankerpunkt setzen, ohne die Breite zu kennen.
            modifier = Modifier
                .layout { measurable, constraints ->
                    val pad = 8.dp.roundToPx()
                    val placeable = measurable.measure(
                        constraints.copy(
                            minWidth = 0,
                            minHeight = 0,
                            maxWidth = (constraints.maxWidth - 2 * pad).coerceAtLeast(0)
                        )
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        val placeX = clampPopOrigin(anchor.x, placeable.width, constraints.maxWidth, pad)
                        val placeY = clampPopOrigin(anchor.y, placeable.height, constraints.maxHeight, pad)
                        placeable.place(placeX, placeY)
                    }
                }
                .graphicsLayer {
                    val motion = calloutMotion(progress())
                    scaleX = motion.scale
                    scaleY = motion.scale
                    alpha = motion.alpha
                    translationY = -16.dp.toPx() * motion.liftFraction
                }
        )
    }
}

/**
 * Die Extrapunkte des letzten Treffers durch den Nebel. Ein Blindtreffer
 * ist nie PERFEKT (der Kern liegt hinter dem Nebel), er zählt also 1 plus
 * Bonus. Die Engine hält den Bonus privat, deshalb die Differenz.
 */
fun blindBonusPoints(game: TimingGame): Int = (game.lastHitPoints - 1).coerceAtLeast(0)

/**
 * Mitte des Pops: auf dem Strahl vom Ringmittelpunkt zum Trefferpunkt,
 * bei [BLIND_POP_RING_SHARE] des Radius. So liegt er im Ring, neben der
 * Stelle des Treffers, und nie auf der Landschaft unter dem Ring.
 */
fun blindPopAnchor(size: Size, angle: Float): Offset {
    val ring = ringGeometry(size)
    val d = ring.radius * BLIND_POP_RING_SHARE
    return Offset(ring.cx + cos(angle) * d, ring.cy + sin(angle) * d)
}

/** Abstand des Pops vom Ringmittelpunkt, relativ zum Radius. */
internal const val BLIND_POP_RING_SHARE = 0.5f

/** Wolkenweiß mit Blaustich, zwischen top und mid des Wiesennebels (FogPaint). */
private val BlindPopColor = Color(0xFFE8F2FF)
