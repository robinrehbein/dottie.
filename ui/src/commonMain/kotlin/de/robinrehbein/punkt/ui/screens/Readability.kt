package de.robinrehbein.punkt.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import de.robinrehbein.punkt.game.GamePhase

// Was Schrift vor dem Spielhintergrund lesbar hält: die Kontur um die
// Schlagzeilen und die Abdunklung hinter dem Game-Over. Beide Werte sind
// gegen jeden Himmel jeder Welt geprüft (HeadlineContrastTest).

/**
 * Das Orange der Schlagzeilen: „GAME OVER“ und die Banner im Lauf. Eine
 * Spur heller als das übrige Orange (0xFFFF8A3C): Erst damit liegen Füllung
 * und [HeadlineOutline] so weit auseinander, dass vor JEDER Farbe eine von
 * beiden 3 zu 1 erreicht, auch vor den mittleren Tönen dazwischen.
 */
internal val HeadlineOrange = Color(0xFFFF9A4A)

/**
 * Die Kontur um Schrift, die frei vor dem Himmel steht. Orange allein
 * verschwand vor dem orangen Abendhimmel (1,03 zu 1) — und eine andere
 * Füllfarbe verschwände vor einem anderen: Der Himmel läuft durch alle
 * Helligkeiten. Vor hellem Himmel trägt deshalb die Kontur, vor dunklem
 * das Orange. Dunkler als [de.robinrehbein.punkt.ui.world.OutlineColor],
 * weil deren Pflaume vor den mittleren Tönen (tiefes Blau, Rostrot) selbst
 * unter 3 zu 1 bleibt.
 */
internal val HeadlineOutline = Color(0xFF180B12)

/** Breite der Kontur im Verhältnis zur Schriftgröße, knapp ein halber Schriftpixel. */
private const val HEADLINE_OUTLINE_EM = 0.055f

/** Schatten der Kontur nach rechts unten, wie bei [ScoreShadowStyle] in Pixeln. */
private val HeadlineShadow = Shadow(color = HeadlineOutline, offset = Offset(4f, 4f), blurRadius = 0f)

/**
 * Eine Zeile mit dunkler Pixelkontur ringsum. Die Kontur ist derselbe
 * gesetzte Text, nur als Strich darunter: Die Schrift besteht aus Quadraten,
 * mit spitzen Ecken (Miter) bleibt also auch ihre Kontur im Raster. Ein
 * Text-Knoten statt neun versetzter, damit die Bedienungshilfe ihn einmal
 * vorliest.
 */
@Composable
internal fun OutlinedText(
    text: String,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    color: Color,
    modifier: Modifier = Modifier
) {
    var laidOut by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = text,
        style = ScoreShadowStyle.copy(shadow = null),
        fontSize = fontSize,
        lineHeight = lineHeight,
        color = color,
        textAlign = TextAlign.Center,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { laidOut = it },
        modifier = modifier
            // Platz für die Kontur innerhalb der Ebene: Ein halb
            // durchsichtiges Banner wird sonst an der Textkante beschnitten.
            .padding(horizontal = 4.dp)
            .drawBehind {
                laidOut?.let {
                    drawText(
                        textLayoutResult = it,
                        color = HeadlineOutline,
                        shadow = HeadlineShadow,
                        drawStyle = Stroke(
                            width = fontSize.toPx() * HEADLINE_OUTLINE_EM * 2f,
                            join = StrokeJoin.Miter
                        )
                    )
                }
            }
    )
}

/**
 * Die Abdunklung hinter dem Game-Over. Sie liegt über der ganzen Welt statt
 * nur über Ring und Wolken: Weiße und gelbe Zeilen stehen auch vor dem
 * blanken Taghimmel der WÜSTE bei nur 1,5 zu 1.
 */
internal val GameOverScrim = HeadlineOutline

/**
 * So viel, dass Gelb selbst auf einer weißen Wolkenkante 3 zu 1 erreicht,
 * und so wenig, dass Ring und Zone dahinter zu erkennen bleiben.
 */
internal const val GAME_OVER_SCRIM_ALPHA = 0.55f

/** So schnell wird abgedunkelt; bei weniger Bewegung sofort. */
private const val GAME_OVER_SCRIM_FADE_SECONDS = 0.2f

/**
 * Deckkraft der Abdunklung. Nur in OVER: Im Freeze und im Sturz (DYING)
 * muss man sehen, wo man gestorben ist. Gerechnet aus der Spielzeit seit
 * dem Aufschlag, damit es keine zweite Uhr gibt.
 */
internal fun gameOverScrimAlpha(phase: GamePhase, elapsed: Float, reducedMotion: Boolean): Float = when {
    phase != GamePhase.OVER -> 0f
    reducedMotion -> GAME_OVER_SCRIM_ALPHA
    else -> GAME_OVER_SCRIM_ALPHA * (elapsed / GAME_OVER_SCRIM_FADE_SECONDS).coerceIn(0f, 1f)
}
