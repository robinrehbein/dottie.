package de.robinrehbein.punkt.ui.platform

/**
 * Der VIBRATION-Schalter vor der Haptik der Plattform.
 *
 * Steht im gemeinsamen Code und umschließt das ganze [GameFeedback], samt
 * Knopf-Tick: So kann keine Plattform und keine neue Stelle im Spiel ihn
 * vergessen. [enabled] wird bei jedem Aufruf gefragt, der Schalter wirkt
 * also sofort.
 */
internal class SwitchableFeedback(
    private val target: GameFeedback,
    private val enabled: () -> Boolean
) : GameFeedback {
    override fun score() = ifOn { target.score() }
    override fun perfect() = ifOn { target.perfect() }
    override fun unlock() = ifOn { target.unlock() }
    override fun death() = ifOn { target.death() }
    override fun thud() = ifOn { target.thud() }
    override fun newRecord() = ifOn { target.newRecord() }
    override fun tap() = ifOn { target.tap() }

    private inline fun ifOn(play: () -> Unit) {
        if (enabled()) play()
    }
}
