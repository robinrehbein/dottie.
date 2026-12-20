package de.robinrehbein.punkt.ui.screens

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.robinrehbein.punkt.game.TrackMark
import de.robinrehbein.punkt.game.TrackMarks
import de.robinrehbein.punkt.game.Twist
import de.robinrehbein.punkt.ui.components.MineIcon
import de.robinrehbein.punkt.ui.components.UI_BEVEL_EDGE
import de.robinrehbein.punkt.ui.components.drawFaceBevel
import de.robinrehbein.punkt.ui.text.twistLesson
import de.robinrehbein.punkt.ui.theme.Bytesized
import de.robinrehbein.punkt.ui.world.OutlineColor

// Die einmalige Twist-Erklärung im Game-Over. Bis v2.27 Teil von
// GameOverlays.kt (aufgeteilt nach Plan 8.4).

/**
 * Die einmalige Twist-Erklärung: dunkles Pflaumen-Schild, gelber Text.
 * Dieselben zwei Farben, aus denen im Game-Over ohnehin alles gebaut ist
 * — der Pixelrahmen der Punkte-Tafel und die Feier-Zeilen darunter.
 *
 * Die Mine ([MineIcon]) gibt es nur bei der FALLE, und sie steht VOR der
 * Zeile statt mitten im Satz: Genauso zeigt die Hilfe ihre Twists (siehe
 * [TwistHelpRow]), und die Stelle hängt an keiner Wortstellung, die sich
 * zwischen Deutsch und Englisch verschiebt. Die Warnung hängt damit am
 * Bild der Bombe, nicht an einer Farbe — und wer die Minen im nächsten
 * Lauf sieht, erkennt sie wieder.
 */
@Composable
internal fun TwistLessonShield(twist: Twist) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(horizontal = 20.dp)
            .drawBehind {
                // Das Schild als Fläche mit Bevel-Kante. Die dunkle Kante
                // mischt zur Kontur hin und ist auf der Kontur selbst
                // unsichtbar; es bleibt die helle oben und links, und die
                // hebt das Schild vom Scrim ab, ohne den gelben Text zu
                // berühren.
                drawRect(OutlineColor)
                drawFaceBevel(
                    base = OutlineColor,
                    topLeft = Offset.Zero,
                    size = size,
                    edge = UI_BEVEL_EDGE.toPx()
                )
            }
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        when (twist) {
            Twist.FAKE -> {
                MineIcon(size = 16.dp)
                Spacer(modifier = Modifier.width(8.dp))
            }
            Twist.CHAIN -> {
                ChainIcon(Color(0xFFFF8A3C))
                Spacer(modifier = Modifier.width(8.dp))
            }
            Twist.MIRROR -> {
                TrackMarkHelpIcon(Color(TrackMarks.face(TrackMark.ONWARD)))
                Spacer(modifier = Modifier.width(8.dp))
            }
            Twist.TEMPO -> {
                TrackMarkHelpIcon(Color(TrackMarks.face(TrackMark.FAST)))
                Spacer(modifier = Modifier.width(8.dp))
            }
            else -> Unit
        }
        val rawFontScale = LocalDensity.current.fontScale
        val fontScale = if (rawFontScale.isFinite() && rawFontScale > 0f) rawFontScale else 1f
        Text(
            text = twistLesson(twist),
            fontFamily = Bytesized,
            fontSize = (14f * fontScale.coerceAtMost(1.2f) / fontScale).sp,
            color = Color(0xFFFFE95E),
            textAlign = TextAlign.Center
        )
    }
}
