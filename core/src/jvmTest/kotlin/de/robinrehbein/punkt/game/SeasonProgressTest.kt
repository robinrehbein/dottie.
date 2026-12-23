package de.robinrehbein.punkt.game

import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Saison-Tage über beide Geräte: Kein Tag darf doppelt zählen, und keiner
 * verlorengehen, auch nicht der Zähler aus einer älteren Version.
 */
class SeasonProgressTest {

    private fun tag(jahr: Int, monat: Int, tag: Int) = LocalDate.of(jahr, monat, tag).toEpochDay()

    private fun SeasonProgress.play(jahr: Int, monat: Int, vararg tage: Int) =
        tage.fold(this) { stand, t -> stand.played(tag(jahr, monat, t), jahr * 100 + monat) }

    private fun oktober(vararg tage: Int) = SeasonProgress().play(2026, 10, *tage)

    private fun altbestand(tage: Int, letzter: Int) =
        SeasonProgress.fromLegacy(202_610, tage, tag(2026, 10, letzter))

    @Test
    fun `drei plus zwei Tage verdienen den Kuerbis in beiden Richtungen`() {
        val telefon = SyncState(season = oktober(1, 3, 5))
        val uhr = SyncState(season = oktober(2, 4))
        for (merged in listOf(telefon.mergedWith(uhr), uhr.mergedWith(telefon))) {
            assertEquals(5, merged.season.days)
            assertEquals(Season.KUERBIS.bit, merged.seasonEarned)
        }
    }

    @Test
    fun `derselbe Tag zaehlt einmal`() {
        val merged = SyncState(season = oktober(1, 2, 3)).mergedWith(SyncState(season = oktober(1, 2, 3)))
        assertEquals(3, merged.season.days)
        assertEquals(0, merged.seasonEarned)
    }

    @Test
    fun `nach dem Monatswechsel gewinnt das neuere Fenster, Verdientes bleibt`() {
        val alt = SyncState(seasonEarned = Season.HERZ.bit, season = oktober(1, 2, 3, 4))
        val neu = SyncState(season = SeasonProgress().play(2026, 12, 1))
        for (merged in listOf(alt.mergedWith(neu), neu.mergedWith(alt))) {
            assertEquals(202_612, merged.season.window)
            assertEquals(1, merged.season.days)
            assertEquals(Season.HERZ.bit, merged.seasonEarned)
        }
        assertEquals("ein Jahr später von vorn", 1, oktober(1, 2, 3, 4).play(2027, 10, 9).days)
        assertEquals("zurück geht es nicht", oktober(1, 2), oktober(1, 2).play(2026, 4, 9))
    }

    @Test
    fun `der erste und der letzte Tag jedes Saison-Monats zaehlen`() {
        for (jahr in 2024..2101) for (season in Season.entries) {
            val letzter = LocalDate.of(jahr, season.month, 1).lengthOfMonth()
            val stand = SeasonProgress().play(jahr, season.month, 1, letzter)
            assertEquals("$season $jahr", 1 or (1 shl (letzter - 1)), stand.dayMask)
            // Ein Tag aus einem anderen Monat gehört nicht hinein.
            val fremd = tag(jahr, season.month, letzter) + 1L
            assertEquals(stand, stand.played(fremd, stand.window))
        }
    }

    @Test
    fun `der Zaehler einer aelteren Version bleibt erhalten und zaehlt weiter`() {
        val alt = altbestand(tage = 3, letzter = 10)
        assertEquals(3, alt.days)
        assertEquals("am selben Tag nichts Neues", 3, alt.play(2026, 10, 10).days)
        assertEquals(5, alt.play(2026, 10, 11, 12).days)
        assertEquals(Season.KUERBIS.bit, alt.play(2026, 10, 11, 12).earnedBit)
        assertEquals("ein einzelner Tag ist mit seinem Bit ganz bekannt", oktober(7), altbestand(1, 7))
    }

    @Test
    fun `Altbestand und Maske ueber dieselben Tage blaehen nichts auf`() {
        // Beide haben 2, 5 und 10 gespielt; einer weiß nur noch "drei".
        val alt = altbestand(3, 10)
        assertEquals(3, alt.mergedWith(oktober(2, 5, 10)).days)
        // Bekannte Untergrenze: 1 und 3 sind andere Tage, das ist aber
        // nicht zu erkennen. Der höhere Wert gilt, nicht die Summe.
        assertEquals(3, alt.mergedWith(oktober(1, 3)).days)
        // Nach dem Altbestand ist es sicher ein anderer Tag.
        assertEquals(4, alt.mergedWith(oktober(5, 11)).days)
    }

    @Test
    fun `Altbestand auf beiden Geraeten verliert auf keiner Seite`() {
        val telefon = altbestand(2, 5).play(2026, 10, 6, 7)
        val uhr = altbestand(3, 20)
        assertEquals(4, telefon.days)
        // Zwei bis zum 5., dazu der 6., der 7. und der bekannte 20.
        assertEquals(5, telefon.mergedWith(uhr).days)
        assertEquals(telefon.mergedWith(uhr), uhr.mergedWith(telefon))
    }

    @Test
    fun `ein kaputter letzter Tag kostet den Zaehler nicht`() {
        assertEquals(4, SeasonProgress.fromLegacy(202_610, 4, Long.MIN_VALUE).days)
        assertEquals(SeasonProgress(), SeasonProgress.fromLegacy(0, 0, Long.MIN_VALUE))
    }

    @Test
    fun `der Altbestand uebersteht das Speichern als Text`() {
        assertEquals("503,1204", SeasonProgress.encodeLegacy(setOf(1204, 503)))
        assertEquals(setOf(503, 1204), SeasonProgress.decodeLegacy("503,x,, 1204,-3"))
        assertEquals(emptySet<Int>(), SeasonProgress.decodeLegacy(null))
        assertEquals(emptySet<Int>(), SeasonProgress.decodeLegacy(""))
    }

    /** Ein Gerät, das bis [update] nur zählt und danach Tage merkt. */
    private fun zufaelligesGeraet(random: Random, fenster: Int): Pair<SeasonProgress, Set<Int>> {
        val gespielt = (1..28).filter { random.nextInt(5) == 0 }
        val update = random.nextInt(0, 29)
        val vorher = gespielt.filter { it <= update }
        val start = if (vorher.isEmpty()) SeasonProgress() else {
            SeasonProgress.fromLegacy(fenster, vorher.size, tag(fenster / 100, fenster % 100, vorher.last()))
        }
        val stand = start.play(fenster / 100, fenster % 100, *gespielt.filter { it > update }.toIntArray())
        assertEquals(gespielt.size, stand.days)
        return stand to gespielt.toSet()
    }

    @Test
    fun `zufaellige Staende - kommutativ, assoziativ, idempotent, nie zu viel und nie weniger`() {
        val fenster = listOf(202_604, 202_610, 202_612)
        repeat(5_000) { seed ->
            val random = Random(seed)
            val geraete = List(3) {
                val f = fenster.random(random)
                val (stand, tage) = zufaelligesGeraet(random, f)
                Triple(stand, f, tage)
            }
            val (a, b, c) = geraete.map { it.first }
            assertEquals("Seed $seed", a.mergedWith(b), b.mergedWith(a))
            assertEquals("Seed $seed", a.mergedWith(b).mergedWith(c), a.mergedWith(b.mergedWith(c)))
            assertEquals("Seed $seed", a, a.mergedWith(a))
            val ab = a.mergedWith(b)
            assertEquals("Seed $seed", ab, ab.mergedWith(b))

            val alle = ab.mergedWith(c)
            val gleiche = geraete.filter { it.first.window == alle.window && it.first.window != 0 }
            val wahr = gleiche.flatMapTo(HashSet()) { it.third }.size
            val bester = gleiche.maxOfOrNull { it.first.days } ?: 0
            assertTrue("Seed $seed: ${alle.days} statt höchstens $wahr", alle.days <= wahr)
            assertTrue("Seed $seed: ${alle.days} statt mindestens $bester", alle.days >= bester)

            // Der ganze Stand, so wie ein Gerät ihn trägt: Volle Tage
            // haben ihr Bit schon.
            fun voll(s: SeasonProgress) = SyncState(seasonEarned = s.earnedBit, season = s)
            val x = voll(a)
            val y = voll(b)
            val xy = x.mergedWith(y)
            assertEquals("Seed $seed", xy, y.mergedWith(x))
            assertEquals("Seed $seed", x, x.mergedWith(x))
            assertEquals("Seed $seed", xy, xy.mergedWith(x))
            if (setOf(a.window, b.window, c.window).size == 1) {
                assertEquals("Seed $seed", xy.mergedWith(voll(c)), x.mergedWith(y.mergedWith(voll(c))))
            }
        }
    }

    @Test
    fun `ein Fenster aus der falschen Zukunft weicht dem echten`() {
        // 5. Februar 2027; gespeichert ist der Oktober danach.
        val heute = java.time.LocalDate.of(2027, 2, 5).toEpochDay()
        val falsch = SeasonProgress(202_710, 0b111)
        assertEquals(SeasonProgress(202_702, 0b10000), falsch.played(heute, 202_702))

        // Der Monat danach ist um Mitternacht schon die andere Zeitzone.
        val silvester = java.time.LocalDate.of(2027, 9, 30).toEpochDay()
        assertEquals(falsch, falsch.played(silvester, 202_709))

        // Vor dem Erscheinen dieser Regel geht die Uhr nach: nichts verlieren.
        val alt = java.time.LocalDate.of(2020, 2, 5).toEpochDay()
        assertEquals(falsch, falsch.played(alt, 202_002))
    }
}
