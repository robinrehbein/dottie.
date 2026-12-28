package de.robinrehbein.punkt.wear

import de.robinrehbein.punkt.game.Season
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.LocalDate

/**
 * Die Ausdauer-Buchführung der Uhr (WearProgress). Sie trägt alle Skins,
 * die nicht am Rekord hängen — geht hier etwas verloren, merkt es niemand
 * sofort, aber der Skin kommt nie.
 */
class WearProgressTest {

    private val oct = { day: Int -> LocalDate.of(2025, 10, day) }

    @Test
    fun `Jeder Lauf zaehlt Laeufe und Gesamtpunkte`() {
        val after = WearProgress()
            .afterRun(7, oct(1))
            .afterRun(5, oct(1))
        assertEquals(2, after.runCount)
        assertEquals(12, after.totalScore)
    }

    @Test
    fun `Ein Nuller-Lauf zaehlt trotzdem als Lauf`() {
        val after = WearProgress().afterRun(0, oct(1))
        assertEquals(1, after.runCount)
        assertEquals(0, after.totalScore)
    }

    @Test
    fun `Mehrere Laeufe an einem Tag zaehlen nur einen Tag`() {
        val after = WearProgress()
            .afterRun(3, oct(1))
            .afterRun(9, oct(1))
            .afterRun(4, oct(1))
        assertEquals(1, after.daysPlayed)
        assertEquals(oct(1).toEpochDay(), after.lastPlayedDay)
    }

    @Test
    fun `Ein neuer Kalendertag zaehlt dazu`() {
        val after = WearProgress()
            .afterRun(3, oct(1))
            .afterRun(3, oct(2))
        assertEquals(2, after.daysPlayed)
    }

    @Test
    fun `Der Monat steht als Bit, derselbe Monat zaehlt nur einmal`() {
        val after = WearProgress()
            .afterRun(1, LocalDate.of(2025, 3, 4))
            .afterRun(1, LocalDate.of(2025, 3, 28))
            .afterRun(1, LocalDate.of(2026, 3, 2))
            .afterRun(1, LocalDate.of(2026, 5, 2))
        // Bit 0 = Januar, also Maerz = Bit 2 und Mai = Bit 4.
        assertEquals((1 shl 2) or (1 shl 4), after.monthsPlayed)
        assertEquals(2, Integer.bitCount(after.monthsPlayed))
    }

    /**
     * Der Kern der Tag-Fixierung: Der Lauf bringt seinen Tag mit (in
     * prepareRun beim Start festgelegt). Ein Lauf, der um 23:59 beginnt
     * und nach Mitternacht endet, gehoert deshalb ganz dem Starttag —
     * sonst zaehlte eine Nacht als zwei Tage.
     */
    @Test
    fun `Ein Lauf ueber Mitternacht faellt in genau einen Tagestopf`() {
        val start = LocalDate.of(2025, 3, 31)
        val ende = start.plusDays(1)
        val after = WearProgress()
            .afterRun(5, start)
            // Zweiter Lauf desselben Abends, ebenfalls ueber Mitternacht.
            .afterRun(8, start)
        assertEquals(1, after.daysPlayed)
        assertEquals(2, after.runCount)
        assertEquals(start.toEpochDay(), after.lastPlayedDay)
        // Nur Maerz, nicht April — der Endtag spielt keine Rolle.
        assertEquals(1 shl 2, after.monthsPlayed)
        assertNotEquals(ende.toEpochDay(), after.lastPlayedDay)
    }

    // ===== Saison =====

    @Test
    fun `Saison-Skin nach genug Tagen im Fenster`() {
        val kuerbis = Season.KUERBIS
        var p = WearProgress()
        for (day in 1 until kuerbis.requiredDays) {
            p = p.afterRun(1, oct(day))
            assertEquals("nach $day Tagen noch nicht verdient", 0, p.seasonEarned)
        }
        p = p.afterRun(1, oct(kuerbis.requiredDays))
        assertEquals(kuerbis.bit, p.seasonEarned and kuerbis.bit)
    }

    @Test
    fun `Mehrere Laeufe an einem Tag bringen den Saison-Zaehler nur einmal weiter`() {
        var p = WearProgress()
        repeat(10) { p = p.afterRun(1, oct(1)) }
        assertEquals(1, p.seasonDays)
        assertEquals(0, p.seasonEarned)
    }

    @Test
    fun `November zaehlt jetzt fuer den Saison-Skin AHORN`() {
        var p = WearProgress().afterRun(1, LocalDate.of(2025, 11, 3))
        assertEquals(202_511, p.seasonWindow)
        assertEquals(1, p.seasonDays)
        assertEquals(0, p.seasonEarned)
        for (day in 4..7) p = p.afterRun(1, LocalDate.of(2025, 11, day))
        assertEquals(5, p.seasonDays)
        assertEquals(Season.AHORN.bit, p.seasonEarned and Season.AHORN.bit)
    }

    @Test
    fun `Das Fenster faengt im naechsten Jahr von vorn an`() {
        // Vier Tage im Oktober 2025 — einer zu wenig fuer den Kuerbis.
        var p = WearProgress()
        for (day in 1..4) p = p.afterRun(1, oct(day))
        assertEquals(4, p.seasonDays)
        // Ein Tag im Oktober 2026 stueckelt den Rest NICHT zusammen.
        p = p.afterRun(1, LocalDate.of(2026, 10, 1))
        assertEquals(1, p.seasonDays)
        assertEquals(2026 * 100 + 10, p.seasonWindow)
        assertEquals(0, p.seasonEarned)
    }

    @Test
    fun `Eine verdiente Saison-Maske wird nie zurueckgenommen`() {
        var p = WearProgress()
        for (day in 1..Season.KUERBIS.requiredDays) p = p.afterRun(1, oct(day))
        val earned = p.seasonEarned
        assertEquals(Season.KUERBIS.bit, earned)
        // Weiterspielen im November, im naechsten Oktober, im Februar:
        // Der Kuerbis bleibt in jedem Fall.
        p = p.afterRun(1, LocalDate.of(2025, 11, 2))
        p = p.afterRun(1, LocalDate.of(2026, 10, 9))
        p = p.afterRun(1, LocalDate.of(2027, 2, 1))
        assertEquals(earned, p.seasonEarned and earned)
    }

    @Test
    fun `Ein zweiter Saison-Skin kommt neben den ersten`() {
        var p = WearProgress()
        for (day in 1..Season.KUERBIS.requiredDays) p = p.afterRun(1, oct(day))
        for (day in 1..Season.HERZ.requiredDays) {
            p = p.afterRun(1, LocalDate.of(2026, 2, day))
        }
        assertEquals(Season.KUERBIS.bit or Season.HERZ.bit, p.seasonEarned)
    }

    @Test
    fun `Negative Punkte werden geklemmt und Zaehler laufen nicht ueber`() {
        val clamped = WearProgress().afterRun(-12, oct(1))
        assertEquals(1, clamped.runCount)
        assertEquals(0, clamped.totalScore)
        assertEquals(1, clamped.daysPlayed)

        val saturated = WearProgress(
            runCount = Int.MAX_VALUE,
            totalScore = Int.MAX_VALUE - 4,
            daysPlayed = Int.MAX_VALUE,
            lastPlayedDay = oct(1).toEpochDay()
        ).afterRun(10, oct(2))
        assertEquals(Int.MAX_VALUE, saturated.runCount)
        assertEquals(Int.MAX_VALUE, saturated.totalScore)
        assertEquals(Int.MAX_VALUE, saturated.daysPlayed)
        assertEquals(oct(2).toEpochDay(), saturated.lastPlayedDay)
    }

    @Test
    fun `Rueckwaerts springende Uhr zaehlt Tage und Saison nicht doppelt`() {
        val after = WearProgress()
            .afterRun(5, oct(2))
            .afterRun(4, oct(3))
            // Rueckwaerts im selben Monat: Zaehler und Saison duerfen nicht steigen.
            .afterRun(3, oct(2))
            .afterRun(2, oct(3))
        assertEquals(4, after.runCount)
        assertEquals(14, after.totalScore)
        assertEquals(2, after.daysPlayed)
        assertEquals(oct(3).toEpochDay(), after.lastPlayedDay)
        assertEquals(2, after.seasonDays)
        assertEquals(2025 * 100 + 10, after.seasonWindow)

        // Rueckwaerts in einen aelteren Saison-Monat: Oktober-Fenster bleibt erhalten.
        val afterOldSeason = after.afterRun(1, LocalDate.of(2025, 2, 1))
        assertEquals(5, afterOldSeason.runCount)
        assertEquals(15, afterOldSeason.totalScore)
        assertEquals(2, afterOldSeason.daysPlayed)
        assertEquals(oct(3).toEpochDay(), afterOldSeason.lastPlayedDay)
        assertEquals(2, afterOldSeason.seasonDays)
        assertEquals(2025 * 100 + 10, afterOldSeason.seasonWindow)
    }
}
