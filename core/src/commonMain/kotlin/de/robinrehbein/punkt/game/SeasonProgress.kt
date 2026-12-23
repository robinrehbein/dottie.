package de.robinrehbein.punkt.game

/**
 * Der Fortschritt im laufenden Saison-Fenster: WELCHE Tage gespielt
 * wurden, nicht nur wie viele. Aus zwei bloßen Zählern ließe sich beim
 * Abgleich nicht erkennen, ob Telefon und Uhr denselben Tag meinen — aus
 * zwei Masken schon.
 *
 * Eine Saison ist immer genau ein Kalendermonat ([Season.month]) und ihr
 * Fenster Jahr*100+Monat. 31 Tagesbits reichen deshalb, ein Int hat Platz.
 *
 * [mergedWith] ist kommutativ, assoziativ und idempotent: Das neuere
 * Fenster gewinnt, im selben Fenster werden beide Mengen vereinigt.
 */
data class SeasonProgress(
    /** Fenster als Jahr*100+Monat, 0 = keins. */
    val window: Int = 0,
    /** Gespielte Tage des Monats, Bit 0 = der Erste. */
    val dayMask: Int = 0,
    /**
     * Altbestand aus Versionen, die nur einen Zähler und den letzten Tag
     * kannten, je Eintrag "mindestens n Tage bis einschließlich Tag t" als
     * t*100+n. Welche Tage das waren, weiß niemand mehr; geratene Bits
     * könnten neben den echten der Gegenseite doppelt zählen. Deshalb
     * bleibt die Aussage stehen, wie sie ist, und [days] rechnet mit ihr.
     *
     * Es entsteht höchstens ein Eintrag je Gerät, die Menge bleibt klein.
     */
    val legacy: Set<Int> = emptySet()
) {

    /**
     * Wie viele Tage sicher gespielt sind. Ein Tag NACH einem Altbestand
     * ist bestimmt ein anderer und zählt dazu; einer davor oder darin kann
     * derselbe sein und zählt nicht extra.
     *
     * Damit wird nie ein Tag doppelt gezählt, und das Zusammenführen senkt
     * den Zähler nie. Der Preis: Hatten Telefon und Uhr vor dem Update
     * VERSCHIEDENE Tage gesammelt, zählt der überlappende Zeitraum nur
     * mit dem größeren der beiden Werte statt mit der Summe.
     */
    val days: Int
        get() = maxOf(
            dayMask.countOneBits(),
            legacy.maxOfOrNull { it % LEGACY_BASE + (dayMask ushr (it / LEGACY_BASE)).countOneBits() } ?: 0
        )

    /** Der erste Tag des Fensters, 0 ohne Fenster. */
    val firstDay: Long get() = if (window == 0) 0L else firstDay(window)

    /** Das Bit des Saison-Skins, wenn die Tage dafür reichen, sonst 0. */
    val earnedBit: Int
        get() = Season.forMonth(window % 100)?.takeIf { days >= it.requiredDays }?.bit ?: 0

    /**
     * Ein Lauf am Tag [epochDay] im Fenster [window]. Ein älteres Fenster
     * ändert nichts, ein neueres fängt von vorn an — sonst ließe sich ein
     * Skin über Jahre zusammenstückeln. Nur ein gespeichertes Fenster weit in
     * der Zukunft weicht: Es sperrte die Saison sonst womöglich ein Jahr.
     * Die Speicher legen es vorher beiseite (siehe [ClockState]).
     */
    fun played(epochDay: Long, window: Int): SeasonProgress {
        val stale = this.window > window && ClockGuard.isWrongClock(firstDay(this.window), epochDay)
        if (window < this.window && !stale) return this
        val day = epochDay - firstDay(window) + 1L
        if (day !in 1L..monthLength(window).toLong()) return this
        val base = if (window == this.window) this else SeasonProgress(window)
        return base.copy(dayMask = base.dayMask or (1 shl (day.toInt() - 1)))
    }

    fun mergedWith(other: SeasonProgress): SeasonProgress = when {
        window > other.window -> this
        window < other.window -> other
        else -> SeasonProgress(window, dayMask or other.dayMask, legacy + other.legacy)
    }

    /**
     * Ohne alles, was nach [latest] liegt: Ein Gerät mit verstellter Uhr
     * soll weder den echten Monat verdrängen noch Tage beisteuern, die es
     * noch gar nicht gab. Ein Altbestand, der bis in die Zukunft reicht,
     * fällt ganz weg — wie viele seiner Tage echt sind, ist nicht zu sehen.
     */
    fun notAfter(latest: Long): SeasonProgress {
        if (window == 0) return this
        val lastDay = latest - firstDay(window) + 1L
        if (lastDay >= monthLength(window)) return this
        if (lastDay < 1L) return SeasonProgress()
        return SeasonProgress(
            window,
            dayMask and firstDays(lastDay.toInt()),
            legacy.filterTo(LinkedHashSet()) { it / LEGACY_BASE <= lastDay }
        ).orNone()
    }

    /** Nur, was ein echter Stand enthalten kann — für Werte von außen. */
    fun sanitized(): SeasonProgress {
        if (window <= 0 || Season.forMonth(window % 100) == null) return SeasonProgress()
        val length = monthLength(window)
        return SeasonProgress(
            window,
            // Wie bei seasonEarned: Negativ ist kaputt, nicht "alle Tage".
            dayMask.coerceAtLeast(0) and firstDays(length),
            legacy.filterTo(LinkedHashSet()) {
                val until = it / LEGACY_BASE
                until in 1..length && it % LEGACY_BASE in 1..until
            }
        ).orNone()
    }

    private fun orNone() = if (dayMask == 0 && legacy.isEmpty()) SeasonProgress() else this

    companion object {
        private const val LEGACY_BASE = 100

        /**
         * Übernimmt den Stand einer älteren Version. Der letzte Tag ist
         * bekannt und bekommt sein Bit; steht der Zähler höher, bleibt der
         * Rest als Aussage in [legacy].
         */
        fun fromLegacy(window: Int, days: Int, lastDay: Long): SeasonProgress {
            if (window <= 0 || days <= 0) return SeasonProgress()
            val length = monthLength(window)
            val last = lastDay - firstDay(window) + 1L
            // Ein letzter Tag außerhalb des Monats ist kaputt. Der Zähler
            // gilt trotzdem weiter, nur ohne bekanntes Datum.
            val known = last in 1L..length.toLong()
            val until = if (known) last.toInt() else length
            val count = days.coerceAtMost(until)
            return SeasonProgress(
                window,
                if (known) 1 shl (until - 1) else 0,
                if (known && count == 1) emptySet() else setOf(until * LEGACY_BASE + count)
            )
        }

        /** [legacy] als Text, denn der gemeinsame Speicher kennt keine Mengen. */
        fun encodeLegacy(legacy: Set<Int>): String = legacy.sorted().joinToString(",")

        /** Gegenstück zu [encodeLegacy]; Unlesbares fällt still heraus. */
        fun decodeLegacy(raw: String?): Set<Int> =
            raw?.split(',')?.mapNotNull { it.trim().toIntOrNull() }?.filter { it > 0 }?.toSet() ?: emptySet()

        /** Maske der ersten [count] Tage; 31 ist der größte Wert, der vorkommt. */
        private fun firstDays(count: Int): Int = Int.MAX_VALUE ushr (31 - count)

        private fun monthLength(window: Int): Int = (firstDay(nextMonth(window)) - firstDay(window)).toInt()

        private fun nextMonth(window: Int): Int =
            if (window % 100 == 12) window + 100 - 11 else window + 1

        /**
         * Der Erste des Fensters als Epoch-Day, wie LocalDate.toEpochDay —
         * das gibt es hier im gemeinsamen Code nicht. Das Jahr beginnt in
         * der Rechnung am 1. März, dann fällt der Schalttag ans Ende.
         */
        private fun firstDay(window: Int): Long {
            val month = window % 100
            val year = (if (month <= 2) window / 100 - 1 else window / 100).toLong()
            val dayOfYear = (153 * (if (month > 2) month - 3 else month + 9) + 2) / 5
            return year * 365L + year / 4L - year / 100L + year / 400L + dayOfYear - 719468L
        }
    }
}
