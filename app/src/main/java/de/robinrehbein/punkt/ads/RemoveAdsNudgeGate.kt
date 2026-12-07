package de.robinrehbein.punkt.ads

/**
 * Entscheidet pro Sitzung, wann nach einem gezeigten Interstitial ein
 * dezenter "Werbung entfernen"-Hinweis im Game-Over-Screen erscheinen darf.
 *
 * Reine Kotlin-Logik ohne Android-Bezug:
 * - Nach dem 1. Spot noch still (nicht sofort mit dem Kauf drängeln).
 * - Nach dem 2. Spot erstmals sichtbar.
 * - Danach selten (alle 3 weiteren Spots: 5., 8.) und höchstens 3× pro
 *   Sitzung, damit der Hinweis Angebot bleibt und nicht nervt.
 */
class RemoveAdsNudgeGate {

    var interstitialsShown: Int = 0
        private set

    var nudgesShown: Int = 0
        private set

    var shouldShow: Boolean = false
        private set

    /**
     * Meldet einen tatsächlich gezeigten Interstitial-Spot und gibt zurück,
     * ob der Hinweis danach angezeigt werden soll.
     */
    fun onInterstitialShown(): Boolean {
        interstitialsShown++
        val trigger = nudgesShown < MAX_NUDGES_PER_SESSION &&
            interstitialsShown >= FIRST_AT_SPOT &&
            (interstitialsShown - FIRST_AT_SPOT) % REPEAT_EVERY_SPOTS == 0
        if (trigger) {
            nudgesShown++
        }
        shouldShow = trigger
        return trigger
    }

    /** Blendet den aktuellen Hinweis sauber aus. */
    fun dismiss() {
        shouldShow = false
    }

    companion object {
        const val FIRST_AT_SPOT = 2
        const val REPEAT_EVERY_SPOTS = 3
        const val MAX_NUDGES_PER_SESSION = 3
    }
}
