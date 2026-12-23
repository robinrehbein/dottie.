package de.robinrehbein.punkt.game

/**
 * Tage, die in der Zukunft liegen, weil die Uhr des Geräts einmal
 * vorging. Wer damit gespielt hat, hätte sonst nach dem Zurückstellen
 * keine Daily, keine Tage und keine Saison mehr, bis der Kalender die
 * falsche Zukunft eingeholt hat.
 */
object ClockGuard {

    /**
     * 22. Dezember 2026, der Tag vor dem ersten Stand mit dieser Regel.
     * Eine Uhr, die davor steht, geht sicher NACH (leerer Akku, frisch
     * aufgesetzt). Dann ist der gespeicherte Tag der richtige und die Uhr
     * der Fehler, und es wird nichts zurückgenommen.
     */
    const val RELEASE_DAY = 20_809L

    /** Mehr als einen Tag voraus; einer ist nur eine andere Zeitzone. */
    fun isFuture(storedDay: Long, today: Long): Boolean =
        today >= RELEASE_DAY && storedDay > today + 1L
}

/**
 * Der Daily-Stand eines Geräts: letzter Tag, dessen Tagesbest, die Serie,
 * und was sie belegt.
 */
data class DailyStand(
    val day: Long,
    val best: Int,
    val streak: Int,
    val log: DailyLog,
    val jokerDays: Set<Long>
) {

    /**
     * Der Stand, der am Tag [today] gilt. Liegt der letzte Tag
     * [WRONG_CLOCK_DAYS] oder mehr voraus, ging die Uhr falsch: Dann gilt
     * der letzte glaubwürdige Tag aus dem Logbuch samt seiner Serie. Heute
     * schon gespielt bleibt dabei heute schon gespielt.
     *
     * Ein näherer Tag in der Zukunft bindet weiter, denn dort lässt sich
     * eine falsche Uhr nicht von einer absichtlich zurückgestellten
     * unterscheiden: Wer nach einer gerissenen Serie schon wieder gespielt
     * hat, könnte sonst die Uhr zurückdrehen, die verpassten Tage nachholen
     * und die alte Serie wiederbeleben. So bräuchte er dafür eine Lücke
     * von vier Wochen und müsste jeden Tag davon wirklich spielen. Der
     * Preis: Wer sich um weniger vertut, wartet, bis der Kalender
     * aufgeholt hat — höchstens [WRONG_CLOCK_DAYS] Tage.
     *
     * Der Bestwert der Serie steht bewusst nicht hier: Er fällt nie.
     */
    fun asOf(today: Long): DailyStand {
        if (today < ClockGuard.RELEASE_DAY || day < today + WRONG_CLOCK_DAYS) return this
        return notAfter(today + WRONG_CLOCK_DAYS - 1L)
    }

    /**
     * Der Stand ohne alles nach [latest]. Der Tagesbest gehörte zum
     * weggefallenen Tag und gilt nicht mehr; ein Joker, der eine Lücke in
     * der falschen Zukunft überbrückt hat, wird wieder frei.
     */
    fun notAfter(latest: Long): DailyStand {
        val jokers = jokerDays.filterTo(LinkedHashSet()) { it <= latest }
        if (day <= latest) return copy(jokerDays = jokers)
        val plausible = log.notAfter(latest)
        val last = plausible.proven(jokers).entries.lastOrNull()
        return DailyStand(last?.key ?: 0L, 0, last?.value ?: 0, plausible, jokers)
    }

    companion object {
        /** Ab so vielen Tagen Vorsprung ist es die Uhr (ein Monat verstellt). */
        const val WRONG_CLOCK_DAYS = 28L
    }
}
