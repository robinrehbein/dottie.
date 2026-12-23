package de.robinrehbein.punkt.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.robinrehbein.punkt.game.DeathCause
import de.robinrehbein.punkt.ui.resources.Res
import de.robinrehbein.punkt.ui.resources.game_over
import de.robinrehbein.punkt.ui.resources.points_label
import org.jetbrains.compose.resources.stringResource

/**
 * Sagt TalkBack und VoiceOver, dass der Lauf vorbei ist, mit Punktzahl und
 * Ursache. Ohne das müsste man das Game-Over erst abtasten, um zu merken,
 * dass es da ist.
 *
 * Der unsichtbare Punkt steht immer da und bekommt im Game-Over nur seinen
 * Text: Angesagt wird eine ÄNDERUNG an einem bekannten Element, ein neu
 * auftauchendes ginge womöglich stumm vorbei. Zurückhaltend (Polite), damit
 * es nichts unterbricht.
 *
 * [score] kommt als Funktion, sonst zöge jeder Treffer die Spielfläche in
 * die Neuberechnung; gebraucht wird die Zahl erst, wenn sie stillsteht.
 */
@Composable
internal fun GameOverAnnouncement(over: Boolean, score: () -> Int, cause: DeathCause) {
    val text = if (over) {
        listOfNotNull(
            stringResource(Res.string.game_over),
            "${stringResource(Res.string.points_label)}: ${score()}",
            deathCauseText(cause)?.let { stringResource(it) }
        ).joinToString(". ")
    } else {
        ""
    }
    // Nicht 0 dp: Was keine Fläche hat, fehlt der Bedienungshilfe ganz.
    Box(
        Modifier
            .size(1.dp)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                if (text.isNotEmpty()) contentDescription = text
            }
    )
}
