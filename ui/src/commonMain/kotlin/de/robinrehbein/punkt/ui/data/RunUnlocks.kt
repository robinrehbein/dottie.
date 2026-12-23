package de.robinrehbein.punkt.ui.data

import de.robinrehbein.punkt.game.CardFrame
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SkinPaint
import de.robinrehbein.punkt.game.SkinStats
import de.robinrehbein.punkt.game.SoundBank
import de.robinrehbein.punkt.game.SoundSetId

/** Eine Kachel der Sammlung, die ein Lauf geöffnet hat. */
sealed interface RunUnlock {
    data class Scene(val id: SceneId) : RunUnlock
    data class Skin(val id: SkinId) : RunUnlock
    data class Sound(val id: SoundSetId) : RunUnlock
    data class Frame(val id: CardFrame) : RunUnlock
}

/**
 * Was zwischen zwei Ständen aufgegangen ist — für die Zeilen im Game-Over.
 *
 * Gefragt wird [CollectionSeen.openKeys], dieselbe Menge wie bei der
 * NEU-Markierung: Was hier gefeiert wird, trägt danach in der Sammlung
 * sein Schild. Saison- und Gönner-Skins fehlen deshalb auch hier.
 *
 * Welten zuerst: Eine Welt ändert das ganze Bild, und das Banner im
 * Startbildschirm sieht nicht, wer im Game-Over gleich weitertippt.
 */
internal fun runUnlocks(before: SkinStats, after: SkinStats): List<RunUnlock> {
    val neu = CollectionSeen.openKeys(after) - CollectionSeen.openKeys(before)
    return buildList {
        ScenePaint.ORDER.forEach { if (CollectionSeen.key(it) in neu) add(RunUnlock.Scene(it)) }
        SkinPaint.ORDER.forEach { if (CollectionSeen.key(it) in neu) add(RunUnlock.Skin(it)) }
        SoundBank.ORDER.forEach { if (CollectionSeen.key(it) in neu) add(RunUnlock.Sound(it)) }
        CardFrame.entries.forEach { if (CollectionSeen.key(it) in neu) add(RunUnlock.Frame(it)) }
    }
}

/** Mehr Zeilen verträgt das Game-Over nicht, ohne dass „NOCHMAL“ wandert. */
internal const val MAX_UNLOCK_LINES = 2

/** Die gezeigten Freischaltungen und wie viele dahinter noch warten („+3“). */
internal data class UnlockLines(val shown: List<RunUnlock>, val more: Int)

/**
 * Verteilt die [MAX_UNLOCK_LINES] Plätze. Ein Saison-Skin ([seasonSkin])
 * hat seine eigene Zeile ohne Namen und belegt damit einen davon.
 */
internal fun unlockLines(unlocks: List<RunUnlock>, seasonSkin: Boolean): UnlockLines {
    val shown = unlocks.take(MAX_UNLOCK_LINES - if (seasonSkin) 1 else 0)
    return UnlockLines(shown = shown, more = unlocks.size - shown.size)
}
