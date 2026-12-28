package de.robinrehbein.punkt.game

/**
 * Der Spielstand, den sich Telefon und Uhr teilen — als reine Daten, ohne
 * Android, damit die Zusammenführung als Unit-Test prüfbar bleibt.
 *
 * Beide Geräte spielen unabhängig weiter, auch ohne Verbindung. Wenn sie
 * sich wiedersehen, gibt es keinen "Server", der recht hat: Jede Seite
 * bekommt den Stand der anderen und führt ihn mit ihrem eigenen zusammen.
 * Damit dabei nichts verloren geht und beide garantiert beim selben
 * Ergebnis landen, ist [mergedWith] bewusst
 *
 *  - **kommutativ** (a.mergedWith(b) == b.mergedWith(a)) und
 *  - **idempotent** (a.mergedWith(a) == a).
 *
 * Ohne diese beiden Eigenschaften könnten sich zwei Geräte gegenseitig
 * endlos neue Stände schicken, oder das Ergebnis hinge davon ab, wer
 * zuerst online war.
 */
data class SyncState(
    val bestScore: Int = 0,
    val runCount: Int = 0,
    val bestPerfectStreak: Int = 0,
    /** Tag des letzten Daily-Laufs als Epoch-Day, 0 = noch nie gespielt. */
    val dailyDay: Long = 0L,
    val dailyBest: Int = 0,
    val dailyStreak: Int = 0,
    /**
     * Beste je erreichte Daily-Serie. Anders als [dailyStreak] fällt sie
     * nie zurück: An ihr hängen die Freischaltungen (PRISMA, KOI, AURORA,
     * DISCO, Kulisse BERG), und verdient bleibt verdient — eine Lücke im
     * Kalender darf einen gefeierten Skin nicht wieder zusperren.
     *
     * Fehlt das Feld in einer Nachricht, weil die Gegenseite noch eine
     * ältere App fährt, bleibt es 0. Verloren geht dadurch nichts: Das
     * Zusammenführen nimmt ohnehin den größeren Wert, und beim Lesen aus
     * dem Data Layer tritt die dort laufende Serie als Untergrenze ein
     * (siehe StatsSync).
     */
    val bestDailyStreak: Int = 0,
    /**
     * Summe aller je erspielten Punkte. Wie [runCount] keine echte Summe
     * über beide Geräte — ohne Verlaufswissen ließe sie sich nicht bilden.
     * Das Maximum ist die einzige Wahl, die beim wiederholten
     * Zusammenführen stabil bleibt.
     */
    val totalScore: Int = 0,
    /** Anzahl Kalendertage mit mindestens einem Lauf. */
    val daysPlayed: Int = 0,
    /** Letzter gespielter Kalendertag als Epoch-Day, 0 = noch nie. */
    val lastPlayedDay: Long = 0L,
    /**
     * Bitmaske der Kalendermonate (Bit 0 = Januar), in denen je gespielt
     * wurde. Masken werden verodert statt maximiert: Wer im März auf der
     * Uhr und im Mai am Telefon gespielt hat, hat beide Monate gesehen.
     */
    val monthsPlayed: Int = 0,
    /** Bitmaske der verdienten Saison-Skins (siehe Season.bit). */
    val seasonEarned: Int = 0,
    /**
     * Die gespielten Tage im laufenden Saison-Fenster. Ohne sie zählte
     * jedes Gerät für sich, und drei Tage am Telefon plus zwei auf der Uhr
     * ergäben nie den Fünf-Tage-Skin. Fehlt das Feld (ältere Gegenseite),
     * bleibt es leer und ändert nichts.
     */
    val season: SeasonProgress = SeasonProgress(),
    /** Name des gewählten Skins; leer = nie bewusst gewählt. */
    val skin: String = "",
    /**
     * Wann der Skin zuletzt bewusst gewechselt wurde (Millisekunden seit
     * 1970). Der einzige Wert, bei dem "neuer gewinnt" gilt statt "größer
     * gewinnt" — eine Skin-Wahl ist eine Entscheidung, kein Rekord.
     */
    val skinChangedAt: Long = 0L,
    /** Name der gewählten Kulisse; leer = nie bewusst gewählt. */
    val scene: String = "",
    /**
     * Wann die Kulisse zuletzt bewusst gewechselt wurde. Wie
     * [skinChangedAt] eine Entscheidung und kein Rekord — auch hier
     * gewinnt die neuere Wahl, nicht die "größere".
     */
    val sceneChangedAt: Long = 0L,
    /** Name des gewählten Ton-Sets; leer = nie bewusst gewählt. */
    val sound: String = "",
    /**
     * Wann das Ton-Set zuletzt bewusst gewechselt wurde. Die dritte
     * Entscheidung neben Skin und Kulisse, und deshalb dieselbe Regel:
     * neuer gewinnt, nicht größer.
     */
    val soundChangedAt: Long = 0L,
    /**
     * Besitz-Menge der Welten als Namen (siehe [SkinStats.ownedScenes]).
     * Sie wird vereinigt, nicht maximiert: Eine Welt, die eine Seite aus
     * dem Bestand mitgebracht hat, darf beim Zusammenführen nicht
     * verlorengehen, auch wenn die Zahlen der anderen Seite sie heute
     * nicht mehr hergäben. Vereinigung ist wie Oder kommutativ und
     * idempotent.
     *
     * Fehlt das Feld, weil die Gegenseite eine ältere App fährt, bleibt
     * die Menge leer — verloren geht dadurch nichts.
     */
    val ownedScenes: Set<String> = emptySet(),
    /**
     * Erledigte Tagesaufgaben insgesamt (ab v2.36). Aufgaben gibt es nur
     * am Telefon; die Uhr bekommt die Zahl trotzdem, damit sie die drei
     * Aufgaben-Skins als verdient erkennt und eine Wahl des Telefons
     * übernehmen kann. Wie die Läufe keine echte Summe, sondern das
     * Maximum — die einzige Wahl, die wiederholtes Zusammenführen stabil
     * übersteht. Fehlt das Feld (ältere Gegenseite), bleibt es 0.
     */
    val missionsDone: Int = 0,
    /**
     * Je verdiente Serien-Joker, über die ganze Lebenszeit. Nur das
     * Telefon zählt hier hoch, deshalb reicht das Maximum. Der Vorrat
     * selbst steht bewusst nicht im Abgleich (siehe
     * [DailyChallenge.jokerBalance]).
     */
    val jokersEarned: Int = 0,
    /**
     * Tage (Epoch-Day), die ein Joker überbrückt hat. Vereinigt und nie
     * gekürzt: Überbrücken beide Geräte dieselbe Lücke, steht der Tag nur
     * einmal darin und kostet nur einen Joker. Ein vergessener Tag käme
     * dagegen als Joker zurück in den Vorrat.
     *
     * Hat das andere Gerät an einem überbrückten Tag doch gespielt, bleibt
     * der Joker ausgegeben. Eine Erstattung hinge am [dailyLog], und das
     * wird gekürzt: Mit dem Tag verschwände auch sie, und der Vorrat hinge
     * davon ab, wer wann wen getroffen hat.
     */
    val jokerDays: Set<Long> = emptySet(),
    /**
     * Die gespielten Daily-Tage (siehe [DailyLog]). Beide App-Speicher
     * liefern es immer mit; leer heißt: noch nie Daily gespielt, oder die
     * Gegenseite fährt eine ältere App und kennt nur [dailyDay] und
     * [dailyStreak].
     */
    val dailyLog: DailyLog = DailyLog(),
    val totalPerfects: Int = 0,
    val totalBlindHits: Int = 0,
    val dailyRuns: Int = 0,
    val trail: String = "",
    val trailChangedAt: Long = 0L,
    val leaderboardName: String = "",
    val leaderboardNameChangedAt: Long = 0L
) {

    /**
     * Führt zwei Stände zu dem zusammen, den beide Geräte danach tragen.
     *
     * Bestleistungen nehmen jeweils den höheren Wert — ein Rekord, der
     * einmal existiert hat, darf durch das Zusammenführen nie
     * verschwinden. Das gilt auch für die Anzahl der Läufe: Sie ist keine
     * echte Summe (die ließe sich ohne Verlaufswissen nicht bilden), aber
     * das Maximum ist die einzige Wahl, die beim wiederholten
     * Zusammenführen stabil bleibt.
     */
    fun mergedWith(other: SyncState): SyncState {
        val daily = mergeDaily(other)
        val mergedSeason = season.mergedWith(other.season)
        // Gleichstand beim Zeitstempel: Der alphabetisch kleinere Name
        // gewinnt. Willkürlich, aber auf beiden Geräten dieselbe Regel —
        // sonst behielte jede Seite ihren eigenen Skin und die beiden
        // würden sich gegenseitig ewig überschreiben.
        val skinFromOther = when {
            other.skinChangedAt > skinChangedAt -> true
            other.skinChangedAt < skinChangedAt -> false
            else -> other.skin < skin
        }
        // Dieselbe Regel für die Kulisse — sie ist die zweite Sammlung
        // und damit die zweite Entscheidung, nicht die zweite Bestleistung.
        val sceneFromOther = when {
            other.sceneChangedAt > sceneChangedAt -> true
            other.sceneChangedAt < sceneChangedAt -> false
            else -> other.scene < scene
        }
        // Und dieselbe für das Ton-Set. Dass hier zum dritten Mal
        // derselbe Dreisatz steht, ist Absicht: Eine gemeinsame
        // Hilfsfunktion würde die Regel verstecken, und genau an dieser
        // Regel hängt, dass zwei Geräte je zur Ruhe kommen.
        val soundFromOther = when {
            other.soundChangedAt > soundChangedAt -> true
            other.soundChangedAt < soundChangedAt -> false
            else -> other.sound < sound
        }
        val trailFromOther = when {
            other.trailChangedAt > trailChangedAt -> true
            other.trailChangedAt < trailChangedAt -> false
            else -> other.trail < trail
        }
        val leaderboardNameFromOther = when {
            other.leaderboardNameChangedAt > leaderboardNameChangedAt -> true
            other.leaderboardNameChangedAt < leaderboardNameChangedAt -> false
            else -> other.leaderboardName < leaderboardName
        }
        return SyncState(
            bestScore = maxOf(bestScore, other.bestScore),
            runCount = maxOf(runCount, other.runCount),
            bestPerfectStreak = maxOf(bestPerfectStreak, other.bestPerfectStreak),
            dailyDay = daily.dailyDay,
            dailyBest = daily.dailyBest,
            dailyStreak = daily.dailyStreak,
            // Der Bestwert zählt auch die soeben zusammengeführte Serie
            // mit: Wer gestern auf der Uhr und heute am Telefon gespielt
            // hat, steht danach bei einer Serie, die keine der beiden
            // Seiten für sich je gesehen hat.
            bestDailyStreak = maxOf(bestDailyStreak, other.bestDailyStreak, daily.bestDailyStreak),
            totalScore = maxOf(totalScore, other.totalScore),
            daysPlayed = maxOf(daysPlayed, other.daysPlayed),
            lastPlayedDay = maxOf(lastPlayedDay, other.lastPlayedDay),
            // Masken werden verodert: Beide Seiten kennen Monate und
            // Saison-Erfolge, die die andere nie gesehen hat. Oder ist
            // kommutativ und idempotent, genau wie Maximum.
            monthsPlayed = monthsPlayed or other.monthsPlayed,
            // Reichen erst die Tage beider Seiten zusammen, ist der Skin
            // damit verdient, genau wie nach einem Lauf.
            seasonEarned = seasonEarned or other.seasonEarned or mergedSeason.earnedBit,
            season = mergedSeason,
            skin = if (skinFromOther) other.skin else skin,
            skinChangedAt = maxOf(skinChangedAt, other.skinChangedAt),
            scene = if (sceneFromOther) other.scene else scene,
            sceneChangedAt = maxOf(sceneChangedAt, other.sceneChangedAt),
            sound = if (soundFromOther) other.sound else sound,
            soundChangedAt = maxOf(soundChangedAt, other.soundChangedAt),
            ownedScenes = ownedScenes + other.ownedScenes,
            missionsDone = maxOf(missionsDone, other.missionsDone),
            jokersEarned = maxOf(jokersEarned, other.jokersEarned),
            jokerDays = jokerDays + other.jokerDays,
            dailyLog = daily.dailyLog,
            totalPerfects = maxOf(totalPerfects, other.totalPerfects),
            totalBlindHits = maxOf(totalBlindHits, other.totalBlindHits),
            dailyRuns = maxOf(dailyRuns, other.dailyRuns),
            trail = if (trailFromOther) other.trail else trail,
            trailChangedAt = maxOf(trailChangedAt, other.trailChangedAt),
            leaderboardName = if (leaderboardNameFromOther) other.leaderboardName else leaderboardName,
            leaderboardNameChangedAt = maxOf(leaderboardNameChangedAt, other.leaderboardNameChangedAt)
        )
    }

    /**
     * Der Daily-Teil ist der einzige, der nicht einfach das Maximum
     * nehmen darf: Die Serie beschreibt eine Kette von Tagen, und die
     * kann über beide Geräte verteilt entstanden sein.
     *
     * Der jüngere Tag gewinnt, seine Serie ist das Größte, was sich sicher
     * sagen lässt:
     *  - was dort ohnehin steht (am selben Tag das Bessere von beiden),
     *  - was das vereinigte [dailyLog] belegt,
     *  - was aus den bloßen Zählern folgt ([joinedByCounters]) — für
     *    Bestände und Gegenseiten ohne Logbuch.
     *
     * Jede der drei ist eine wahre Untergrenze, also auch ihr Maximum.
     *
     * Joker ausgegeben werden hier nie, auch wenn der Vorrat die Lücke
     * decken würde: Ein veralteter Stand könnte sonst eine längst
     * gerissene Serie wiederbeleben.
     *
     * Der Tag einer Gegenseite ohne Logbuch kommt nicht hinein, solange er
     * der ältere ist: Für ihn gilt weiter allein die vorsichtigere
     * Zähler-Regel, denn ihre Joker sind womöglich nirgends notiert.
     */
    private fun mergeDaily(other: SyncState): SyncState {
        val newer = if (dailyDay >= other.dailyDay) this else other
        val older = if (dailyDay >= other.dailyDay) other else this
        val sameDay = dailyDay == other.dailyDay
        val covered = jokerDays + other.jokerDays
        val joined = ownLog().mergedWith(other.ownLog())
        val proven = joined.proven(covered)
        val streak = maxOf(
            proven[newer.dailyDay] ?: 0,
            if (sameDay) maxOf(dailyStreak, other.dailyStreak) else joinedByCounters(newer, older, covered, joined)
        )
        return newer.copy(
            dailyBest = if (sameDay) maxOf(dailyBest, other.dailyBest) else newer.dailyBest,
            dailyStreak = streak,
            // Auch eine Kette, die inzwischen gerissen ist, kann erst
            // zusammen ihre wahre Länge zeigen — und die war erreicht.
            bestDailyStreak = maxOf(streak, proven.values.maxOrNull() ?: 0),
            dailyLog = if (joined.isEmpty) joined else joined.covering(newer.dailyDay, streak, covered)
        )
    }

    /**
     * Das eigene Logbuch, das auch [dailyStreak] belegt. Ohne Logbuch
     * bleibt es leer, damit ein alter Stand als solcher erkennbar ist.
     */
    private fun ownLog(): DailyLog =
        if (dailyLog.isEmpty) dailyLog else dailyLog.covering(dailyDay, dailyStreak, jokerDays)

    /**
     * Die Serie am jüngeren Tag, nur aus je einem Tag und einer Zahl.
     *
     *  - **Lückenlos**: Die Serie des jüngeren Stands deckt die Tage bis
     *    zu ihrem Anfang, und jeder Tag davor bis zum älteren Stand ist
     *    per Joker überbrückt (oder es gibt keinen). Dann ist es eine
     *    einzige Kette, und die Tage seit dem älteren Stand kommen auf
     *    dessen Serie obendrauf. Überbrückte Tage zählen dabei nicht mit,
     *    genau wie in [DailyChallenge.nextStreak].
     *  - **Lücke**: Ein Tag ohne Lauf und ohne Joker reißt die Serie.
     *    Dann zählt allein der jüngere Tag mit dem, was dort steht.
     *
     * Der Anfang der jüngeren Serie ist bewusst der SPÄTESTMÖGLICHE.
     * Liegen in ihr überbrückte Tage, begann sie früher — aber ob ein
     * Joker-Tag in der Serie steckt, ohne gezählt zu sein, weiß man nicht:
     * Das andere Gerät kann an ihm gespielt haben. Im Zweifel bleibt es
     * bei der Serie, die sicher ist; eine geschenkte wäre die schlechtere
     * Wahl.
     */
    private fun joinedByCounters(newer: SyncState, older: SyncState, covered: Set<Long>, joined: DailyLog): Int {
        if (older.dailyDay == 0L) return newer.dailyStreak
        // Kennen beide ein Logbuch und der ältere Tag ist aus dem
        // gemeinsamen herausgefallen, zählt er nicht mehr — sonst hinge
        // das Ergebnis daran, wer sich zuerst getroffen hat.
        val bothLogged = !newer.dailyLog.isEmpty && !older.dailyLog.isEmpty
        if (bothLogged && older.dailyDay !in joined.streaks) return newer.dailyStreak
        // Am jüngeren Tag wurde gespielt, die Serie ist also mindestens 1.
        val lastOpenDay = newer.dailyDay - newer.dailyStreak.coerceAtLeast(1)
        if (!DailyLog.allCovered(older.dailyDay, lastOpenDay + 1L, covered)) return newer.dailyStreak
        // Ältere Versionen haben Joker ausgegeben, ohne den Tag zu notieren.
        // Ist die jüngere Serie länger als die ältere, kann sie deren
        // Fortsetzung mit so einem Joker sein; Aufaddieren zählte dann den
        // verpassten Tag mit. Im Zweifel bleibt sie stehen — das kostet
        // höchstens die Tage dazwischen, nie die Serie. Ausgeschlossen ist
        // der Fall, wenn der ältere Tag selbst überbrückt wurde: Dann
        // kannte die jüngere Seite ihn nicht und setzt ihn nicht fort.
        if (newer.dailyStreak > older.dailyStreak && older.dailyDay !in covered) return newer.dailyStreak
        val span = newer.dailyDay - older.dailyDay
        val played = span - covered.count { it > older.dailyDay && it <= newer.dailyDay }
        return maxOf(
            newer.dailyStreak,
            (older.dailyStreak + played).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        )
    }
}
