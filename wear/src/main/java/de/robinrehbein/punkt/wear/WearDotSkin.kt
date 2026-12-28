package de.robinrehbein.punkt.wear

import androidx.compose.ui.graphics.Color
import de.robinrehbein.punkt.game.BevelPaint
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SkinPaint
import de.robinrehbein.punkt.game.SkinState
import de.robinrehbein.punkt.game.SkinStats

/**
 * Freischaltbare Punkt-Skins auf der Uhr. Farben und Freischalt-Schwellen
 * kommen aus SkinPaint in :core — derselben Quelle wie am Phone, die
 * beiden können also nicht mehr auseinanderlaufen. Eine eigene Aufzählung
 * bleibt trotzdem: Sie legt die Reihenfolge zum Durchschalten fest, und
 * :wear hat bewusst keine Abhängigkeit auf :app (wie WearMedalTier).
 *
 * Freischaltungen hängen wie am Phone an dauerhaften Leistungen (Rekord,
 * beste Perfekt-Serie, Daily-Serie) und an Ausdauer (Läufe, Punktesumme,
 * Tage, Monate, Saison) und werden bei jedem Öffnen des Skin-Wählers
 * frisch aus den gespeicherten Ständen abgeleitet — nichts wird separat
 * persistiert, ein neuer Rekord macht den Skin also automatisch wählbar.
 *
 * Die Reihenfolge ist die von [SkinId], damit die Liste auf der Uhr in
 * derselben Ordnung steht wie die Sammlung am Phone.
 *
 * Der Name der Aufzählung ist zugleich die Bezeichnung auf dem Display:
 * Die Uhr ist einsprachig, eine eigene Namens-Ressource je Skin wäre für
 * 42 Einträge viel Ballast für einen bewusst abgespeckten Prototyp.
 */
internal enum class WearDotSkin(val id: SkinId) {
    KLASSIK(SkinId.KLASSIK),
    MINZE(SkinId.MINZE),
    LAVA(SkinId.LAVA),
    GOLD(SkinId.GOLD),
    FROST(SkinId.FROST),
    SCHATTEN(SkinId.SCHATTEN),
    PRISMA(SkinId.PRISMA),
    MATCHA(SkinId.MATCHA),

    // Gemustert
    BIENE(SkinId.BIENE),
    MELONE(SkinId.MELONE),
    PILZ(SkinId.PILZ),
    KOI(SkinId.KOI),
    GALAXIE(SkinId.GALAXIE),
    KARO(SkinId.KARO),
    EI(SkinId.EI),
    TIGER(SkinId.TIGER),
    PINGUIN(SkinId.PINGUIN),
    FUSSBALL(SkinId.FUSSBALL),
    DONUT(SkinId.DONUT),
    TOFFIFEE(SkinId.TOFFIFEE),
    TENNISBALL(SkinId.TENNISBALL),
    BASKETBALL(SkinId.BASKETBALL),

    // Bewegt
    REGENBOGEN(SkinId.REGENBOGEN),
    AURORA(SkinId.AURORA),
    MAGMA(SkinId.MAGMA),
    NEON(SkinId.NEON),
    CHROM(SkinId.CHROM),
    WELLE(SkinId.WELLE),
    GEWITTER(SkinId.GEWITTER),
    KONFETTI(SkinId.KONFETTI),
    DISCO(SkinId.DISCO),
    HOLO(SkinId.HOLO),

    // Reagierend
    CHAMAELEON(SkinId.CHAMAELEON),
    KOMBO(SkinId.KOMBO),
    TINTE(SkinId.TINTE),
    THERMO(SkinId.THERMO),
    MEDAILLE(SkinId.MEDAILLE),
    TAGESZEIT(SkinId.TAGESZEIT),
    JAHRESZEIT(SkinId.JAHRESZEIT),

    // Aufgaben — verdient am Telefon, die Zahl kommt über den Abgleich
    STERNCHEN(SkinId.STERNCHEN),
    ORDEN(SkinId.ORDEN),
    POKAL(SkinId.POKAL),

    // Meister — Langzeit- und Endgame-Ziele
    SMARAGD(SkinId.SMARAGD),
    RUBIN(SkinId.RUBIN),
    SAPHIR(SkinId.SAPHIR),
    STERNENSTAUB(SkinId.STERNENSTAUB),
    SUPERNOVA(SkinId.SUPERNOVA),
    KRONJUWEL(SkinId.KRONJUWEL),
    ZEITGEIST(SkinId.ZEITGEIST),
    MONDLANDE(SkinId.MONDLANDE),
    EWIGKEIT(SkinId.EWIGKEIT),
    MARATHON(SkinId.MARATHON),
    LEGION(SkinId.LEGION),
    UNSTERBLICH(SkinId.UNSTERBLICH),
    MILLIONAER(SkinId.MILLIONAER),
    TITAN(SkinId.TITAN),
    KALENDER(SkinId.KALENDER),
    JAHRESRING(SkinId.JAHRESRING),
    JAHRESLAUF(SkinId.JAHRESLAUF),
    AUFTRAG(SkinId.AUFTRAG),
    BLINDFLUG(SkinId.BLINDFLUG),
    KOSMOS(SkinId.KOSMOS),

    // Saison — nur im eigenen Monat verdienbar, dann für immer
    KUERBIS(SkinId.KUERBIS),
    ZUCKERSTANGE(SkinId.ZUCKERSTANGE),
    HERZ(SkinId.HERZ),
    OSTEREI(SkinId.OSTEREI),
    SCHNEEMANN(SkinId.SCHNEEMANN),
    KLEEBLATT(SkinId.KLEEBLATT),
    MAIKAEFER(SkinId.MAIKAEFER),
    SONNENBLUME(SkinId.SONNENBLUME),
    EISCREME(SkinId.EISCREME),
    MUSCHEL(SkinId.MUSCHEL),
    DRACHEN(SkinId.DRACHEN),
    AHORN(SkinId.AHORN),

    // Gönner — gekauft; die Uhr fragt Play selbst danach (WearPatron)
    DIAMANT(SkinId.DIAMANT),
    PHOENIX(SkinId.PHOENIX),
    ONYX(SkinId.ONYX);

    /** Stellvertreter-Farben für Münze und Glanzpunkt. */
    val body: Color get() = Color(SkinPaint.body(id))
    val shade: Color get() = Color(SkinPaint.shade(id))
    val shine: Color get() = Color(SkinPaint.shine(id))

    /** Farbe eines Rasterfelds des Vogels — siehe SkinPaint.cell. */
    fun cell(col: Int, row: Int, state: SkinState = SkinState()): Color =
        Color(SkinPaint.cell(id, col, row, state))

    /** Glanzfarbe als ARGB-Long, für [kugelCell]. Einmal je Bild holen, nicht je Feld. */
    fun shineArgb(state: SkinState = SkinState()): Long = SkinPaint.shine(id, state)

    /**
     * Feldfarbe mit den Kugel-Stufen aus [BevelPaint.kugel]: Licht oben
     * links zur Glanzfarbe [shine] hin, Schatten unten rechts, dunkle
     * Musterzellen unberührt — derselbe Vogel wie am Telefon
     * (docs/bevel-look.md, Abschnitt 4).
     */
    fun kugelCell(col: Int, row: Int, state: SkinState, shine: Long): Color =
        Color(BevelPaint.kugel(col, row, SkinPaint.cell(id, col, row, state), shine))

    val hasTrail: Boolean get() = SkinPaint.hasTrail(id)

    /** Braucht das Auge eine Kontur zum Körper hin? Siehe SkinPaint. */
    val needsEyeOutline: Boolean get() = SkinPaint.needsEyeOutline(id)

    /**
     * Alle Stände, gegen die Freischaltungen geprüft werden: erst die
     * Bestleistungen (Können), dann die Ausdauer-Zähler (Menge). Die
     * Trennung ist dieselbe wie in SkinStats — die Uhr spiegelt sie nur.
     *
     * [monthsPlayed] ist bereits die ANZAHL gesetzter Bits, nicht die
     * Maske: SkinStats erwartet an dieser Stelle den Zähler.
     *
     * [patronOwned] ist kein Verdienst, sondern der Kauf des
     * Gönner-Pakets. Die Uhr fragt ihn über Play selbst ab ([WearPatron])
     * und spiegelt ihn lokal — er hängt am Google-Konto, nicht am Gerät.
     * Ohne Play (seitlich installiert, keine Play-Dienste) bleibt er
     * false und die drei Gönner-Skins damit gesperrt.
     *
     * [ownedScenes] ist die Besitz-Menge der Welten (Bestandsschutz der
     * Welten-Leiter), wie sie über den Abgleich vom Telefon kommt. Die
     * Uhr wählt selbst keine Welt, sie prüft damit nur, welche Wahl des
     * Telefons sie übernehmen darf (WearSyncMerge.sceneToAdopt).
     *
     * [missionsDone] zählt die erledigten Tagesaufgaben. Aufgaben gibt es
     * nur am Telefon, die Zahl kommt über den Abgleich — die Uhr spiegelt
     * sie, damit STERNCHEN, ORDEN und POKAL auch hier wählbar sind.
     */
    data class Stats(
        val bestScore: Int,
        val bestPerfectStreak: Int,
        val bestDailyStreak: Int,
        val runCount: Int = 0,
        val totalScore: Int = 0,
        val daysPlayed: Int = 0,
        val monthsPlayed: Int = 0,
        val seasonEarned: Int = 0,
        val patronOwned: Boolean = false,
        val ownedScenes: Set<String> = emptySet(),
        val missionsDone: Int = 0,
        val totalPerfects: Int = 0,
        val totalBlindHits: Int = 0,
        val dailyRuns: Int = 0
    ) {
        /** Übersetzung ins Format von :core — dort liegen die Schwellen. */
        fun toSkinStats(): SkinStats = SkinStats(
            bestScore = bestScore,
            bestPerfectStreak = bestPerfectStreak,
            bestDailyStreak = bestDailyStreak,
            runCount = runCount,
            totalScore = totalScore,
            daysPlayed = daysPlayed,
            monthsPlayed = monthsPlayed,
            seasonEarned = seasonEarned,
            patronOwned = patronOwned,
            ownedScenes = ownedScenes,
            missionsDone = missionsDone,
            totalPerfects = totalPerfects,
            totalBlindHits = totalBlindHits,
            dailyRuns = dailyRuns
        )
    }

    /** Gleiche Schwellen wie am Phone — beide fragen SkinPaint. */
    fun isUnlocked(stats: Stats): Boolean = SkinPaint.isUnlocked(id, stats.toSkinStats())

    companion object {
        /** Skin zu einem gespeicherten Namen, KLASSIK als Fallback. */
        fun fromName(name: String?): WearDotSkin =
            entries.firstOrNull { it.name == name } ?: KLASSIK
    }
}
