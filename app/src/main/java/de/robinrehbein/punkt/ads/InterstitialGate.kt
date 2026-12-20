package de.robinrehbein.punkt.ads

/**
 * Frequenz-Deckel für Interstitials — bewusst als reine Kotlin-Logik
 * ohne Android-Bezug, damit die Regel testbar bleibt statt im
 * AdMob-Wrapper zu verschwinden.
 *
 * Zwei Bremsen, beide müssen erfüllt sein:
 * 1. Die ersten [MIN_DEATHS] Tode einer Sitzung bleiben werbefrei — wer
 *    gerade erst angefangen hat, soll das Spiel kennenlernen und nicht
 *    nach dem ersten Fehlversuch abgewürgt werden.
 * 2. Danach mindestens [MIN_INTERVAL_MILLIS] Abstand zum letzten
 *    gezeigten Spot. Dottie.-Läufe dauern oft nur Sekunden — ohne
 *    Zeitfenster käme sonst nach jedem zweiten Lauf Werbung.
 *
 * Beide Werte sind bewusst zurückhaltend gewählt: Das Spiel lebt vom
 * sofortigen nächsten Versuch ("noch einmal, jetzt klappt's"), und
 * genau diesen Reflex zerschneidet ein Vollbild-Spot. Lieber seltener
 * Werbung als ein Spiel, das man nach zehn Minuten weglegt.
 *
 * Die Uhr wird injiziert ([nowMillis]), damit Tests keine echte Zeit
 * abwarten müssen. Die Instanz lebt genau eine App-Sitzung: der
 * Todeszähler startet bei jedem Kaltstart neu.
 */
class InterstitialGate(private val nowMillis: () -> Long) {

    /** Ab dem wievielten Tod einer Sitzung Werbung erlaubt ist (konfigurierbar). */
    var minDeaths: Int = MIN_DEATHS
        private set

    /** Mindestabstand zwischen zwei Interstitials in Millisekunden (konfigurierbar). */
    var minIntervalMillis: Long = MIN_INTERVAL_MILLIS
        private set

    /** Tode in dieser Sitzung — die Zählung startet bei jedem App-Start neu. */
    var deathCount: Int = 0
        private set

    /** Zeitpunkt des zuletzt gezeigten Interstitials, null = noch keins. */
    private var lastShownAt: Long? = null

    /**
     * Übernimmt Schwellen aus Remote Config und klemmt sie in sichere Grenzen
     * (`2..20` Tode, `30_000L..600_000L` ms), damit Fehlkonfigurationen
     * weder Spam noch komplette Abschaltung erzeugen.
     */
    fun updateConfig(minDeaths: Int, minIntervalMillis: Long) {
        this.minDeaths = minDeaths.coerceIn(MIN_DEATHS_LOWER, MIN_DEATHS_UPPER)
        this.minIntervalMillis = minIntervalMillis.coerceIn(MIN_INTERVAL_LOWER, MIN_INTERVAL_UPPER)
    }

    /**
     * Meldet einen Tod und beantwortet in einem Rutsch, ob dafür ein
     * Interstitial gezeigt werden darf. Bewusst kombiniert: So kann der
     * Zähler nicht aus Versehen doppelt oder gar nicht hochlaufen.
     */
    fun onDeathShouldShow(): Boolean {
        deathCount++
        if (deathCount < minDeaths) return false
        val last = lastShownAt ?: return true
        val elapsed = nowMillis() - last
        return elapsed < 0L || elapsed >= minIntervalMillis
    }

    /**
     * Bestätigt, dass wirklich ein Spot gelaufen ist. Getrennt vom
     * Fragen, weil der Spot trotz Erlaubnis ausfallen kann (nichts
     * geladen, kein Consent) — dann darf das Zeitfenster nicht
     * verbrannt werden.
     */
    fun markShown() {
        lastShownAt = nowMillis()
    }

    companion object {
        /** Ab dem wievielten Tod einer Sitzung Werbung erlaubt ist. */
        const val MIN_DEATHS = 6

        /** Mindestabstand zwischen zwei Interstitials. */
        const val MIN_INTERVAL_MILLIS = 180_000L

        const val MIN_DEATHS_LOWER = 2
        const val MIN_DEATHS_UPPER = 20
        const val MIN_INTERVAL_LOWER = 30_000L
        const val MIN_INTERVAL_UPPER = 600_000L
    }
}
