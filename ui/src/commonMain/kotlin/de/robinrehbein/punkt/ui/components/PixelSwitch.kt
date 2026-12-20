package de.robinrehbein.punkt.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.robinrehbein.punkt.ui.theme.Bytesized
import de.robinrehbein.punkt.ui.world.PanelSand
import de.robinrehbein.punkt.ui.world.TextDark

/**
 * Eine Einstellungszeile: Beschriftung links, Pixel-Schalter rechts.
 *
 * Ersetzt die Zustands-Knöpfe „TON: AN“, bei denen offen blieb, ob der
 * Text den Zustand oder die Aktion meint (Plan 7.2). Die Beschriftung
 * bleibt gleich („TON“), den Zustand zeigt der Schalter: aus = Knebel
 * links auf Graugrün, an = Knebel rechts auf Grün.
 *
 * Die ganze Zeile ist antippbar (mindestens 48 dp hoch), ohne
 * Material-Welle, mit Haptik-Tick über [LocalPressFeedback] und der
 * Rolle „Schalter“ für Vorleser.
 *
 * @param icon Optionales Symbol vor der Beschriftung, etwa
 *   [PixelIcon.SPEAKER_ON] oder [PixelIcon.BELL_ON]. Es wird so gezeichnet,
 *   wie es übergeben wird; die Aus-Varianten streichen es durch.
 */
@Composable
fun PixelSwitchRow(
    label: String,
    checked: Boolean,
    icon: PixelIcon?,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 244.dp
) {
    val feedback = LocalPressFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Row(
        modifier = modifier
            .width(width)
            .heightIn(min = 48.dp)
            .toggleable(
                value = checked,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch
            ) { on ->
                feedback.tap()
                onCheckedChange(on)
            }
            .drawBehind {
                val b = ROW_BORDER.toPx()
                drawRect(color = TextDark)
                val innerW = size.width - 2f * b
                val innerH = size.height - 2f * b
                if (innerW > 0f && innerH > 0f) {
                    val innerTopLeft = Offset(b, b)
                    val innerSize = Size(innerW, innerH)
                    drawRect(
                        color = PanelSand,
                        topLeft = innerTopLeft,
                        size = innerSize
                    )
                    // Dieselbe Kante wie die Knöpfe darunter: Die Zeile ist
                    // selbst ein Knopf, nur einer ohne Schatten.
                    drawFaceBevel(
                        base = PanelSand,
                        topLeft = innerTopLeft,
                        size = innerSize,
                        edge = UI_BEVEL_EDGE.toPx(),
                        pressed = pressed
                    )
                }
            }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (icon != null) {
            Canvas(modifier = Modifier.size(24.dp)) {
                drawPixelIcon(icon, TextDark, SwitchStrike, PanelSand)
            }
        }
        val fontScale = LocalDensity.current.fontScale
        val labelSize = (16f * fontScale.coerceAtMost(1.2f) / fontScale).sp
        Text(
            text = label,
            fontFamily = Bytesized,
            fontSize = labelSize,
            color = TextDark,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(2.dp))
        Canvas(modifier = Modifier.size(SWITCH_W, SWITCH_H)) {
            drawPixelSwitch(checked)
        }
    }
}

private val ROW_BORDER = 3.dp
private val SWITCH_W = 52.dp
private val SWITCH_H = 26.dp

/** Grün für „an“, wie die Zone im Spiel. */
private val SwitchOn = Color(0xFF74BF2E)

/** Gedecktes Graugrün für „aus“: der Sand, eine Stufe dunkler. */
private val SwitchOff = Color(0xFFB9B28A)

private val SwitchStrike = Color(0xFFE53935)

/**
 * Der Schalter nach dem Mockup (docs/bedienelemente.html, `.sw`):
 * 52 × 26 mit 3er-Rand; der Knebel 16 × 16 steht 2 vom Rand, aus links
 * dunkel, an rechts weiß mit dunklem Rand.
 */
private fun DrawScope.drawPixelSwitch(checked: Boolean) {
    val u = size.height / 26f
    val border = 3f * u
    drawRect(color = TextDark)
    val innerW = size.width - 2f * border
    val innerH = size.height - 2f * border
    if (innerW <= 0f || innerH <= 0f) return
    drawRect(
        color = if (checked) SwitchOn else SwitchOff,
        topLeft = Offset(border, border),
        size = Size(innerW, innerH)
    )
    val knob = 16f * u
    val top = border + 2f * u
    val left = if (checked) size.width - border - 2f * u - knob else border + 2f * u
    drawRect(color = TextDark, topLeft = Offset(left, top), size = Size(knob, knob))
    // Der Knebel bekommt die Bevel-Kante, die Bahn bleibt flach — sie ist
    // eine Rinne, kein Knopf. An: Kante auf der weißen Fläche im Rand,
    // dort zeigt sich nur der Schatten unten rechts. Aus: Der Knebel ist
    // ganz dunkel, die Kante liegt auf ihm selbst, und nur das Licht oben
    // links hebt ihn von der Bahn ab.
    val edge = 1.5f * u
    if (checked) {
        val knobInner = knob - 2f * border
        if (knobInner > 0f) {
            val innerTopLeft = Offset(left + border, top + border)
            val innerSize = Size(knobInner, knobInner)
            drawRect(
                color = Color.White,
                topLeft = innerTopLeft,
                size = innerSize
            )
            drawFaceBevel(
                base = Color.White,
                topLeft = innerTopLeft,
                size = innerSize,
                edge = edge
            )
        }
    } else {
        drawFaceBevel(
            base = TextDark,
            topLeft = Offset(left, top),
            size = Size(knob, knob),
            edge = edge
        )
    }
}
