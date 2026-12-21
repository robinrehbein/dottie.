package de.robinrehbein.punkt.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.robinrehbein.punkt.game.TrapPaint
import de.robinrehbein.punkt.ui.components.MineIcon
import de.robinrehbein.punkt.ui.components.drawFaceBevel
import de.robinrehbein.punkt.ui.resources.Res
import de.robinrehbein.punkt.ui.resources.help_line1
import de.robinrehbein.punkt.ui.resources.help_line2
import de.robinrehbein.punkt.ui.resources.help_line3
import de.robinrehbein.punkt.ui.resources.help_line4
import de.robinrehbein.punkt.ui.resources.help_line5
import de.robinrehbein.punkt.ui.resources.help_max_twists
import de.robinrehbein.punkt.ui.resources.help_title
import de.robinrehbein.punkt.ui.resources.help_twists
import de.robinrehbein.punkt.ui.resources.twist_chain_text
import de.robinrehbein.punkt.ui.resources.twist_mirror_text
import de.robinrehbein.punkt.ui.resources.twist_mirror_title
import de.robinrehbein.punkt.ui.resources.twist_tempo_text
import de.robinrehbein.punkt.ui.resources.twist_tempo_title
import de.robinrehbein.punkt.game.TrackMark
import de.robinrehbein.punkt.game.TrackMarks
import de.robinrehbein.punkt.ui.resources.twist_chain_title
import de.robinrehbein.punkt.ui.resources.twist_drift_text
import de.robinrehbein.punkt.ui.resources.twist_drift_title
import de.robinrehbein.punkt.ui.resources.twist_fake_text
import de.robinrehbein.punkt.ui.resources.twist_fake_title
import de.robinrehbein.punkt.ui.resources.twist_ghost_text
import de.robinrehbein.punkt.ui.resources.twist_ghost_title
import de.robinrehbein.punkt.ui.resources.twist_pulse_text
import de.robinrehbein.punkt.ui.resources.twist_pulse_title
import de.robinrehbein.punkt.ui.theme.Bytesized
import de.robinrehbein.punkt.ui.world.CloudColor
import de.robinrehbein.punkt.ui.world.DotBody
import de.robinrehbein.punkt.ui.world.GrassLight
import de.robinrehbein.punkt.ui.world.OutlineColor
import org.jetbrains.compose.resources.stringResource
// AP-14: X-Knopf der Hilfe (am Ende, damit AP-12 oben ungestört ergänzt).
import de.robinrehbein.punkt.ui.components.CORNER_BUTTON_PADDING
import de.robinrehbein.punkt.ui.components.OverlayCloseButton
import de.robinrehbein.punkt.ui.resources.ctl_close

// Die Spiel-Erklärung. Bis v2.27 Teil von GameOverlays.kt
// (aufgeteilt nach Plan 8.4).

// ===== Hilfe / Anleitung =====

/**
 * Vollflächige Spiel-Erklärung über dunklem Scrim. Ein Tap irgendwo
 * schließt sie — und wird dabei konsumiert, damit er nicht gleichzeitig
 * als Spiel-Tap (Sofort-Neustart!) durchschlägt.
 */
@Composable
fun HelpOverlay(onClose: () -> Unit) {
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
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(top = 72.dp, bottom = 32.dp)
        ) {
            StopHelpContent(availableWidth)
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

@Composable
private fun StopHelpContent(maxWidth: Dp) {
    val narrow = maxWidth < 340.dp
    val linePadding = if (narrow) 20.dp else 32.dp
    val twistPadding = if (narrow) 20.dp else 40.dp
    HelpHeading(stringResource(Res.string.help_title), maxWidth)
    HelpLine(stringResource(Res.string.help_line1), horizontalPadding = linePadding)
    HelpLine(stringResource(Res.string.help_line2), horizontalPadding = linePadding)
    HelpLine(stringResource(Res.string.help_line3), DotBody, horizontalPadding = linePadding)
    HelpLine(stringResource(Res.string.help_line4), DotBody, horizontalPadding = linePadding)
    HelpLine(stringResource(Res.string.help_line5), horizontalPadding = linePadding)

    val fontScale = LocalDensity.current.fontScale
    val twistsTitle = stringResource(Res.string.help_twists)
    val twistsTitleSize = overlayTitleSize(maxWidth, twistsTitle, fontScale, baseSp = 24f)
    Spacer(modifier = Modifier.height(18.dp))
    Text(
        text = twistsTitle,
        style = ScoreShadowStyle,
        fontSize = twistsTitleSize,
        lineHeight = proportionalLineHeight(twistsTitleSize),
        color = Color(0xFFFF8A3C),
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 24.dp)
    )
    Spacer(modifier = Modifier.height(8.dp))

    TwistHelpRow(
        GrassLight,
        stringResource(Res.string.twist_pulse_title),
        stringResource(Res.string.twist_pulse_text),
        horizontalPadding = twistPadding
    )
    TwistHelpRow(
        Color(0xFF5B9BD5),
        stringResource(Res.string.twist_drift_title),
        stringResource(Res.string.twist_drift_text),
        horizontalPadding = twistPadding
    )
    TwistHelpRow(
        CloudColor,
        stringResource(Res.string.twist_ghost_title),
        stringResource(Res.string.twist_ghost_text),
        horizontalPadding = twistPadding
    )
    TwistHelpRow(
        Color(TrapPaint.RED),
        stringResource(Res.string.twist_fake_title),
        stringResource(Res.string.twist_fake_text),
        icon = { MineIcon(size = 16.dp) },
        horizontalPadding = twistPadding
    )
    TwistHelpRow(
        Color(0xFFFF8A3C),
        stringResource(Res.string.twist_chain_title),
        stringResource(Res.string.twist_chain_text),
        icon = { ChainIcon(Color(0xFFFF8A3C)) },
        horizontalPadding = twistPadding
    )
    // Die späten Twists (ab v2.36) in den Farben ihrer Bahn-Markierung,
    // mit dem Pfeil aus der Bahn, damit man sie im Lauf sofort wiedererkennt.
    TwistHelpRow(
        Color(TrackMarks.face(TrackMark.ONWARD)),
        stringResource(Res.string.twist_mirror_title),
        stringResource(Res.string.twist_mirror_text),
        icon = { TrackMarkHelpIcon(Color(TrackMarks.face(TrackMark.ONWARD))) },
        horizontalPadding = twistPadding
    )
    TwistHelpRow(
        Color(TrackMarks.face(TrackMark.FAST)),
        stringResource(Res.string.twist_tempo_title),
        stringResource(Res.string.twist_tempo_text),
        icon = { TrackMarkHelpIcon(Color(TrackMarks.face(TrackMark.FAST))) },
        horizontalPadding = twistPadding
    )

    Spacer(modifier = Modifier.height(10.dp))
    HelpLine(stringResource(Res.string.help_max_twists), horizontalPadding = linePadding)
}

@Composable
private fun HelpHeading(text: String, maxWidth: Dp) {
    val fontScale = LocalDensity.current.fontScale
    val bound = bindSpacedPunctuation(text)
    val titleSize = overlayTitleSize(maxWidth, bound, fontScale)
    Text(
        text = bound,
        style = ScoreShadowStyle,
        fontSize = titleSize,
        lineHeight = proportionalLineHeight(titleSize),
        color = Color.White,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp)
    )
}

@Composable
private fun HelpLine(text: String, color: Color = Color.White, horizontalPadding: Dp = 32.dp) {
    val fontScale = safeFontScale(LocalDensity.current.fontScale)
    val textScale = fontScale.coerceAtMost(1.2f) / fontScale
    val lineSize = (15f * textScale).sp
    Text(
        text = bindSpacedPunctuation(text),
        fontFamily = Bytesized,
        fontSize = lineSize,
        lineHeight = proportionalLineHeight(lineSize),
        color = color,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 4.dp)
    )
}

/**
 * Eine Zeile der Twist-Liste: Symbol, Titel in der Farbe des Twists,
 * darunter der Satz. Das Symbol ist ein Farbquadrat, außer ein Twist
 * bringt ein eigenes Bild mit ([icon], etwa die Mine der Falle).
 */
@Composable
private fun TwistHelpRow(
    color: Color,
    title: String,
    text: String,
    icon: (@Composable () -> Unit)? = null,
    horizontalPadding: Dp = 40.dp
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 5.dp)
    ) {
        if (icon != null) {
            icon()
        } else {
            TwistSwatchIcon(color)
        }
        Spacer(modifier = Modifier.width(12.dp))
        val fontScale = safeFontScale(LocalDensity.current.fontScale)
        val textScale = fontScale.coerceAtMost(1.2f) / fontScale
        Column {
            val titleSize = (15f * textScale).sp
            val bodySize = (14f * textScale).sp
            Text(
                text = bindSpacedPunctuation(title),
                fontFamily = Bytesized,
                fontSize = titleSize,
                lineHeight = proportionalLineHeight(titleSize),
                color = color
            )
            Text(
                text = bindSpacedPunctuation(text),
                fontFamily = Bytesized,
                fontSize = bodySize,
                lineHeight = proportionalLineHeight(bodySize),
                color = Color.White.copy(alpha = 0.85f)
            )
        }
    }
}

/** Pixel-Block im Stil der Bahn als Symbol fuer Twists ohne eigenes Bild. */
@Composable
private fun TwistSwatchIcon(color: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val u = size.minDimension / 6f
        drawRect(OutlineColor, Offset.Zero, size)
        val inner = Size(size.width - u * 2f, size.height - u * 2f)
        drawRect(color, Offset(u, u), inner)
        drawFaceBevel(color, Offset(u, u), inner, edge = u)
    }
}

/** Zwei versetzte Bloecke fuer KETTE (zwei Zonen nacheinander). */
@Composable
internal fun ChainIcon(color: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val u = size.minDimension / 8f
        drawChainBlock(0f, 0f, u, color)
        drawChainBlock(u * 3f, u * 3f, u, color)
    }
}

private fun DrawScope.drawChainBlock(x: Float, y: Float, u: Float, color: Color) {
    drawRect(OutlineColor, Offset(x, y), Size(u * 5f, u * 5f))
    val inner = Size(u * 3f, u * 3f)
    drawRect(color, Offset(x + u, y + u), inner)
    drawFaceBevel(color, Offset(x + u, y + u), inner, edge = u)
}

/** Bahn-Block mit Pfeil ">" fuer SPIEGEL und TEMPO (wie drawTrackMark). */
@Composable
internal fun TrackMarkHelpIcon(face: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val u = size.minDimension / 6f
        drawRect(OutlineColor, Offset.Zero, size)
        val inner = Size(size.width - u * 2f, size.height - u * 2f)
        drawRect(face, Offset(u, u), inner)
        drawFaceBevel(face, Offset(u, u), inner, edge = u)
        // Pfeil ">" aus drei Pixeln mittig im Block.
        drawRect(OutlineColor, Offset(u * 2f, u * 1.5f), Size(u, u))
        drawRect(OutlineColor, Offset(u * 3f, u * 2.5f), Size(u, u))
        drawRect(OutlineColor, Offset(u * 2f, u * 3.5f), Size(u, u))
    }
}
