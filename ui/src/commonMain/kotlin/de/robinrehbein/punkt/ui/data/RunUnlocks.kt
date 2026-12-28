package de.robinrehbein.punkt.ui.data

import de.robinrehbein.punkt.game.CardFrame
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SkinPaint
import de.robinrehbein.punkt.game.SkinStats
import de.robinrehbein.punkt.game.SoundBank
import de.robinrehbein.punkt.game.SoundSetId
import de.robinrehbein.punkt.game.TrailId
import de.robinrehbein.punkt.game.TrailPaint

/** Eine Kachel der Sammlung, die ein Lauf geöffnet hat. */
sealed interface RunUnlock {
    data class Scene(val id: SceneId) : RunUnlock
    data class Skin(val id: SkinId) : RunUnlock
    data class Sound(val id: SoundSetId) : RunUnlock
    data class Frame(val id: CardFrame) : RunUnlock
    data class Trail(val id: TrailId) : RunUnlock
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
        TrailPaint.ORDER.forEach { if (CollectionSeen.key(it) in neu) add(RunUnlock.Trail(it)) }
        CardFrame.entries.forEach { if (CollectionSeen.key(it) in neu) add(RunUnlock.Frame(it)) }
    }
}

/** Wie die Freischaltungen eines Laufs in ihre eine Zeile passen. */
internal sealed interface UnlockSummary {
    /** Genau eine: Sie steht beim Namen da, das ist der Moment der Belohnung. */
    data class Named(val unlock: RunUnlock) : UnlockSummary

    /** Genau eine, und zwar der Saison-Skin: Seine Zeile kennt keinen Namen. */
    data object SeasonSkin : UnlockSummary

    /** Mehrere: gezählt je Art, damit keine Art hinter der anderen verschwindet. */
    data class Counts(val scenes: Int, val skins: Int, val sounds: Int, val frames: Int, val trails: Int = 0) : UnlockSummary
}

/**
 * Fasst zusammen, was der Lauf geöffnet hat, oder null, wenn nichts.
 *
 * Bis v2.42 standen zwei Funde beim Namen da und der Rest als „+3“ — wer
 * nach einem guten Lauf acht Skins bekam, las zwei Zeilen und wusste
 * trotzdem nicht, was die übrigen waren. Namen und Kacheln zeigt die
 * Sammlung, dort tragen sie ihr NEU-Schild.
 */
internal fun unlockSummary(unlocks: List<RunUnlock>, seasonSkin: Boolean): UnlockSummary? {
    val total = unlocks.size + if (seasonSkin) 1 else 0
    return when {
        total == 0 -> null
        total == 1 -> unlocks.singleOrNull()?.let { UnlockSummary.Named(it) } ?: UnlockSummary.SeasonSkin
        else -> UnlockSummary.Counts(
            scenes = unlocks.count { it is RunUnlock.Scene },
            skins = unlocks.count { it is RunUnlock.Skin } + if (seasonSkin) 1 else 0,
            sounds = unlocks.count { it is RunUnlock.Sound },
            frames = unlocks.count { it is RunUnlock.Frame },
            trails = unlocks.count { it is RunUnlock.Trail }
        )
    }
}
