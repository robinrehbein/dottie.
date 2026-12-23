package de.robinrehbein.punkt.game

/**
 * Das Logbuch der Daily-Serie: an welchen Tagen gespielt wurde und welche
 * Serie das Gerät damals zählte. Ein letzter Tag und eine Zahl allein
 * reichen beim Abgleich nicht — wer ohne Verbindung Tag für Tag zwischen
 * Telefon und Uhr wechselt, hat auf jedem Gerät nur Lücken, zusammen aber
 * keine einzige.
 *
 * Jeder Eintrag "Tag → Serie" sagt zweierlei, und beides bleibt für immer
 * wahr: An dem Tag wurde gespielt, und die Serie war an ihm MINDESTENS so
 * lang. Deshalb ist [mergedWith] einfach die Vereinigung mit dem Maximum
 * je Tag. Was daraus folgt, rechnet [proven] bei Bedarf aus. Es steht
 * bewusst nicht mit in den Einträgen, sonst hinge der Inhalt davon ab, in
 * welcher Reihenfolge sich die Geräte getroffen haben.
 */
data class DailyLog(val streaks: Map<Long, Int> = emptyMap()) {

    val isEmpty: Boolean get() = streaks.isEmpty()

    /** Trägt einen Daily-Tag mit der Serie ein, die an ihm mindestens galt. */
    fun with(day: Long, streak: Int): DailyLog =
        if (day <= 0L || streak <= 0) this else mergedWith(DailyLog(mapOf(day to streak)))

    /**
     * Kommutativ, assoziativ und idempotent, auch mit der Kürzung: Die
     * neuesten [MAX_DAYS] einer Vereinigung sind dieselben, egal ob vorher
     * schon gekürzt wurde. Gekürzt wird nach Anzahl statt nach Abstand zum
     * neuesten Tag, damit ein einziger Lauf mit weit vorgestellter Uhr
     * nicht das ganze Logbuch löscht.
     *
     * Eine Serie über mehr als [MAX_DAYS] Tage verliert dadurch nichts:
     * Der älteste verbliebene Eintrag trägt ihre Länge bis dahin.
     */
    fun mergedWith(other: DailyLog): DailyLog {
        if (other.streaks == streaks) return this
        val all = streaks.toMutableMap()
        for ((day, streak) in other.streaks) all[day] = maxOf(all[day] ?: 0, streak)
        return newest(all)
    }

    /**
     * Die sicher belegte Serie an jedem Tag des Logbuchs. Zwei Tage
     * gehören zu derselben Kette, wenn zwischen ihnen nur Tage liegen, die
     * ein Joker überbrückt hat ([jokerDays]); überbrückte Tage zählen wie
     * in [DailyChallenge.nextStreak] nicht mit. Ein Tag, für den hier ein
     * Joker ausgegeben und der drüben doch gespielt wurde, steht im
     * Logbuch und zählt — der Joker bleibt trotzdem ausgegeben (siehe
     * [SyncState.jokerDays]).
     *
     * Nie zu viel: Jeder Schritt verlängert nur eine wahre Aussage um
     * einen Tag, an dem wirklich gespielt wurde.
     */
    fun proven(jokerDays: Set<Long>): Map<Long, Int> {
        val result = LinkedHashMap<Long, Int>()
        var previousDay = 0L
        var previousStreak = 0
        for (day in streaks.keys.sorted()) {
            val own = streaks.getValue(day)
            val joined = previousDay > 0L && allCovered(previousDay, day, jokerDays)
            val streak = if (joined) maxOf(own, previousStreak.coerceAtMost(Int.MAX_VALUE - 1) + 1) else own
            result[day] = streak
            previousDay = day
            previousStreak = streak
        }
        return result
    }

    /**
     * Dasselbe Logbuch, das mindestens die Serie [streak] am Tag [day]
     * belegt. So kommen Bestände dazu, die nur diese beiden Zahlen haben.
     */
    fun covering(day: Long, streak: Int, jokerDays: Set<Long>): DailyLog =
        if ((proven(jokerDays)[day] ?: 0) >= streak) this else with(day, streak)

    /** Ohne alles, was nach [latest] liegt — für Stände mit verstellter Uhr. */
    fun notAfter(latest: Long): DailyLog =
        if (streaks.keys.all { it <= latest }) this else DailyLog(streaks.filterKeys { it <= latest })

    /** Als Text ("20001:5,20002:6"), für Speicher und Abgleich. */
    fun encode(): String =
        streaks.entries.sortedBy { it.key }.joinToString(",") { "${it.key}:${it.value}" }

    companion object {
        /**
         * So viele Daily-Tage hält das Logbuch. Erst wer länger ohne einen
         * einzigen Abgleich zwischen den Geräten wechselt, verliert etwas.
         */
        const val MAX_DAYS = 60

        /** Gegenstück zu [encode]; Unlesbares fällt still heraus. */
        fun decode(raw: String?): DailyLog {
            val all = mutableMapOf<Long, Int>()
            raw?.split(',')?.forEach { entry ->
                val day = entry.substringBefore(':').trim().toLongOrNull() ?: return@forEach
                val streak = entry.substringAfter(':', "").trim().toIntOrNull() ?: return@forEach
                if (day > 0L && streak > 0) all[day] = maxOf(all[day] ?: 0, streak)
            }
            return newest(all)
        }

        /**
         * Ist jeder Tag zwischen [after] und [before] überbrückt (oder
         * keiner dazwischen)? Gezählt statt abgelaufen: Ein kaputter Tag am
         * anderen Ende des Zahlenraums darf den Abgleich nicht aufhängen.
         */
        internal fun allCovered(after: Long, before: Long, jokerDays: Set<Long>): Boolean {
            val between = before - after - 1L
            return between <= 0L || jokerDays.count { it > after && it < before }.toLong() == between
        }

        private fun newest(all: Map<Long, Int>): DailyLog =
            if (all.size <= MAX_DAYS) DailyLog(all)
            else DailyLog(all.keys.sortedDescending().take(MAX_DAYS).associateWith { all.getValue(it) })
    }
}
