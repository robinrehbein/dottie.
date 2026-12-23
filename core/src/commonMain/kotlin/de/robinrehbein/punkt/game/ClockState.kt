package de.robinrehbein.punkt.game

/**
 * Etwas Gespeichertes, das nicht zur Uhr passte und deshalb wartet.
 * [day] ist sein letzter Tag, [seen] der späteste Tag, den die Uhr
 * seither gezeigt hat.
 */
data class Parked<T>(val day: Long, val seen: Long, val value: T) {

    /**
     * Liegt der Tag noch vor uns? Sonst ist es ein Stand, der bei einem
     * Sprung am Tag [seen] einem anderen Platz gemacht hat.
     */
    val isAhead: Boolean get() = seen < day

    /**
     * Ist der Kalender beim wartenden Tag angekommen, und zwar mit einem
     * Sprung? Dann ging die Uhr bis eben nach, und der Tag ist echt. Wer
     * dagegen Tag für Tag dort ankommt, hat ihn in Wahrheit erst jetzt vor
     * sich: Damals ging die Uhr vor.
     *
     * Der Sprung ist bei einer nachgehenden Uhr immer groß genug: Sie ging
     * um mindestens [ClockGuard.WRONG_CLOCK_DAYS] nach, sonst wäre nichts
     * beiseitegelegt worden.
     */
    fun returnsBy(today: Long): Boolean =
        isAhead && today >= day && today - seen >= ClockGuard.WRONG_CLOCK_DAYS

    /** Der Eintrag nach einem Blick auf die Uhr; null, wenn er falsch war. */
    fun lookedAt(today: Long): Parked<T>? = when {
        !isAhead -> this
        today >= day -> null
        else -> copy(seen = maxOf(seen, today))
    }
}

/**
 * Was beiseiteliegt, weil es nicht zur Uhr passt. Rein lokal: Es geht nie
 * zum anderen Gerät, denn ob es stimmt, ist noch offen.
 */
data class ClockParking(
    val stands: List<Parked<DailyStand>> = emptyList(),
    val season: Parked<SeasonProgress>? = null,
    val lastPlayed: Parked<Long>? = null
) {

    /** Als Text, denn der gemeinsame Speicher kennt nichts anderes. */
    fun encode(): String = buildList {
        stands.forEach { (day, seen, stand) ->
            add(
                listOf(
                    DAILY, day, seen, stand.best, stand.streak, stand.log.encode(),
                    DailyChallenge.encodeJokerDays(stand.jokerDays)
                )
            )
        }
        season?.let { (day, seen, season) ->
            add(listOf(SEASON, day, seen, season.window, season.dayMask, SeasonProgress.encodeLegacy(season.legacy)))
        }
        lastPlayed?.let { add(listOf(LAST_PLAYED, it.day, it.seen)) }
    }.joinToString(";") { it.joinToString("|") }

    companion object {
        private const val DAILY = "d"
        private const val SEASON = "s"
        private const val LAST_PLAYED = "p"

        /**
         * So viele Daily-Stände warten höchstens. Einer reicht für eine
         * falsche Uhr; der Rest ist Platz für mehrere Irrtümer.
         */
        const val MAX_STANDS = 8

        /** Gegenstück zu [encode]; Unlesbares fällt still heraus. */
        fun decode(raw: String?): ClockParking {
            var parking = ClockParking()
            raw?.split(';')?.forEach { line ->
                val part = line.split('|')
                val day = part.getOrNull(1)?.toLongOrNull() ?: return@forEach
                val seen = part.getOrNull(2)?.toLongOrNull() ?: return@forEach
                when (part[0]) {
                    DAILY -> {
                        val best = part.getOrNull(3)?.toIntOrNull() ?: return@forEach
                        val streak = part.getOrNull(4)?.toIntOrNull() ?: return@forEach
                        val stand = DailyStand(
                            day, best, streak,
                            DailyLog.decode(part.getOrNull(5)),
                            DailyChallenge.decodeJokerDays(part.getOrNull(6))
                        )
                        parking = parking.copy(stands = parking.stands + Parked(day, seen, stand))
                    }
                    SEASON -> {
                        val window = part.getOrNull(3)?.toIntOrNull() ?: return@forEach
                        val mask = part.getOrNull(4)?.toIntOrNull() ?: return@forEach
                        val season = SeasonProgress(window, mask, SeasonProgress.decodeLegacy(part.getOrNull(5)))
                        parking = parking.copy(season = Parked(day, seen, season))
                    }
                    LAST_PLAYED -> parking = parking.copy(lastPlayed = Parked(day, seen, day))
                }
            }
            return parking
        }
    }
}

/**
 * Alles an einem Gerät, was an einem Kalendertag hängt, samt dem, was
 * gerade beiseiteliegt.
 *
 * Eine Uhr, die Monate vorging, und eine, die Monate nachgeht, sehen im
 * Speicher gleich aus: Der letzte Tag liegt weit voraus. Im ersten Fall
 * ist er Unsinn, im zweiten die echte Serie. Darum wird hier nichts
 * gelöscht, sondern beiseitegelegt, bis der Kalender verrät, welcher Fall
 * es war (siehe [Parked.returnsBy]).
 *
 * Zwei Stände werden dabei nie vermischt, es gilt immer einer ganz. Sonst
 * füllte ein Lauf mit zurückgestellter Uhr eine alte Lücke, und aus zwei
 * Serien würde eine, die niemand gespielt hat.
 */
data class ClockState(
    val stand: DailyStand,
    val season: SeasonProgress,
    val lastPlayedDay: Long,
    val parking: ClockParking = ClockParking()
) {

    /**
     * Der Stand, der am Tag [today] gilt. Muss gespeichert werden, sobald
     * er sich ändert, und nicht erst mit dem nächsten Lauf: Sonst rückt
     * der falsche Tag mit der Zeit unter die Schwelle und bindet wieder.
     */
    fun settle(today: Long): ClockState {
        // So eine Uhr geht sicher nach und sagt über nichts etwas aus.
        if (today < ClockGuard.RELEASE_DAY) return this
        return settleStand(today).settleSeason(today).settleLastPlayed(today)
    }

    private fun settleStand(today: Long): ClockState {
        var current = stand
        var waiting = parking.stands
        // Hat ein Sprung den Stand gewechselt, der jetzt widerrufen ist?
        // Dann gilt wieder der von davor, ganz und nicht nur, was das
        // Logbuch des anderen noch von ihm weiß.
        val undone = waiting.filter { !it.isAhead && ClockGuard.isWrongClock(it.seen, today) }
        if (undone.isNotEmpty()) {
            val before = undone.minBy { it.seen }
            waiting = waiting - undone.toSet() +
                (undone - before).map { it.copy(seen = today) } +
                Parked(current.day, today, current)
            current = before.value
        }
        if (ClockGuard.isWrongClock(current.day, today)) {
            waiting = waiting + Parked(current.day, today, current)
            current = current.asOf(today)
        }
        val back = waiting.filter { it.returnsBy(today) }.maxWithOrNull(newest)
        if (back != null && newest.compare(back, Parked(current.day, today, current)) > 0) {
            waiting = waiting - back
            if (current.day > 0L) waiting = waiting + Parked(current.day, today, current)
            current = back.value
        }
        waiting = waiting.mapNotNull { it.lookedAt(today) }
        while (waiting.size > ClockParking.MAX_STANDS) {
            waiting = waiting - waiting.minBy { it.value.streak }
        }
        return copy(stand = current, parking = parking.copy(stands = waiting))
    }

    /** Wie beim Daily, nur mit einem Platz: Der Monat mit mehr Tagen bleibt. */
    private fun settleSeason(today: Long): ClockState {
        val waiting = parking.season
        val start = season.firstDay
        if (ClockGuard.isWrongClock(start, today)) {
            val parked = listOfNotNull(waiting?.lookedAt(today), Parked(start, today, season))
                .maxBy { it.value.days }
            return copy(season = SeasonProgress(), parking = parking.copy(season = parked))
        }
        if (waiting == null) return this
        return copy(
            season = if (waiting.returnsBy(today)) season.mergedWith(waiting.value) else season,
            parking = parking.copy(season = waiting.lookedAt(today))
        )
    }

    private fun settleLastPlayed(today: Long): ClockState {
        val waiting = parking.lastPlayed
        if (ClockGuard.isWrongClock(lastPlayedDay, today)) {
            // Die Marke rückt auf heute, ohne zu zählen: Ob heute schon
            // gezählt ist, weiß niemand mehr.
            val parked = listOfNotNull(waiting?.lookedAt(today), Parked(lastPlayedDay, today, lastPlayedDay))
                .maxBy { it.day }
            return copy(lastPlayedDay = today, parking = parking.copy(lastPlayed = parked))
        }
        if (waiting == null) return this
        return copy(
            lastPlayedDay = if (waiting.returnsBy(today)) maxOf(lastPlayedDay, waiting.day) else lastPlayedDay,
            parking = parking.copy(lastPlayed = waiting.lookedAt(today))
        )
    }

    private companion object {
        /** Der spätere letzte Tag gilt, bei Gleichstand die längere Serie. */
        val newest = compareBy<Parked<DailyStand>>({ it.day }, { it.value.streak })
    }
}
