package de.robinrehbein.punkt.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rahmen und Beiname sind die beiden Aussagen der Score-Karte, die nicht
 * aus dem Lauf kommen, sondern aus allem davor. Beide werden hier an
 * ihren Kanten geprüft: Ein Rahmen, der eine Stufe zu früh springt,
 * verschenkt die Freude, und ein Beiname, der bei zwei erfüllten
 * Bedingungen mal so und mal so ausfällt, ist keine Auszeichnung mehr,
 * sondern Zufall.
 */
class CardStyleTest {

    private val leer = SkinStats(bestScore = 0, bestPerfectStreak = 0, bestDailyStreak = 0)

    /** Ein Spielstand, der jede Bedingung dieser Datei erfüllt. */
    private val alles = SkinStats(
        bestScore = 999,
        bestPerfectStreak = 99,
        bestDailyStreak = 120,
        runCount = 9_999,
        totalScore = 999_999,
        daysPlayed = 365,
        monthsPlayed = 12,
        seasonEarned = (1 shl Season.entries.size) - 1,
        patronOwned = true,
        missionsDone = 9_999,
        totalPerfects = 9_999,
        totalBlindHits = 999,
        dailyRuns = 365
    )

    /**
     * Die Bedingung jedes Beinamens, gespiegelt aus [CardStyle.qualifies].
     */
    private val schwellen: Map<Epithet, Pair<(SkinStats, Int) -> SkinStats, Int>> = mapOf(
        Epithet.MYTHOS to (::mitBestScore to 200),
        Epithet.GROSSMEISTER to (::mitPerfektGesamt to 1_000),
        Epithet.NEBELGEIST to (::mitBlindTreffern to 100),
        Epithet.ZEITLOS to (::mitMonaten to 12),
        Epithet.LEGENDE to (::mitBestScore to 80),
        Epithet.UHRWERK to (::mitPerfektserie to 15),
        Epithet.UNBEIRRBAR to (::mitTagesserie to 30),
        Epithet.STEHAUFMAENNCHEN to (::mitLaeufen to 500),
        Epithet.PUNKTESAMMLER to (::mitPunkten to 10_000),
        Epithet.SCHARFSCHUETZE to (::mitPerfektserie to 8),
        Epithet.STAMMGAST to (::mitTagen to 30),
        Epithet.EINGESPIELT to (::mitLaeufen to 25)
    )

    /**
     * Ein Spielstand, dessen Sammlung genau auf [ziel] steht.
     *
     * Die unteren vier Stufen hängen an der Zahl gesammelter Skins und
     * werden deshalb gesucht statt gerechnet: Welcher Skin bei welchem
     * Stand fällt, weiß allein [SkinPaint]. Eine hier nachgebaute Formel
     * wäre eine zweite Wahrheit, die beim nächsten neuen Skin still
     * falsch würde — der Test soll die Rahmen prüfen, nicht die
     * Skin-Schwellen kopieren.
     *
     * Für die oberen drei geht das nicht: Sie hängen an drei verschiedenen
     * Sammlungen, und ein Stand, der auf einer Achse wächst, reißt
     * unterwegs alle drei auf einmal ein. Sie stehen deshalb als
     * ausgeschriebene Ausnahmen vom vollen Stand — und jede Ausnahme sagt
     * genau, welche Sammlung ihr noch fehlt. Die Achsen dafür sind mit
     * Bedacht gewählt: `monthsPlayed` und `daysPlayed` tragen nur Skins,
     * `bestPerfectStreak` nur Töne (und Skins), `bestScore` auch Kulissen.
     */
    private fun standFuer(ziel: CardFrame): SkinStats = when (ziel) {
        CardFrame.OLYMP -> alles
        CardFrame.KLANGKRONE -> alles.copy(totalPerfects = 1_999)
        CardFrame.STERNENBAND -> alles.copy(totalBlindHits = 49)
        CardFrame.KRONE -> alles.copy(dailyRuns = 24)
        CardFrame.PERLENKRANZ -> alles.copy(monthsPlayed = 0)
        CardFrame.KASKADE -> alles.copy(bestPerfectStreak = 19)
        CardFrame.PRACHT -> alles.copy(bestScore = 99)
        else -> gesuchterSkinStand(ziel)
    }

    /** Der kleinste Stand, dessen Skin-Sammlung genau auf [ziel] steht. */
    private fun gesuchterSkinStand(ziel: CardFrame): SkinStats {
        var stufe = 0
        while (stufe <= 400) {
            val stand = leer.copy(
                bestScore = stufe,
                bestPerfectStreak = stufe / 8,
                bestDailyStreak = stufe / 6,
                runCount = stufe * 4,
                totalScore = stufe * 200,
                daysPlayed = stufe / 4,
                // Ein Bit je angefangenem Dutzend Stufen: Die Maske muss
                // wachsen, nicht bloß größer werden.
                monthsPlayed = (1 shl ((stufe / 12).coerceAtMost(12))) - 1
            )
            if (CardStyle.frame(stand) == ziel) return stand
            stufe++
        }
        throw AssertionError("Kein Spielstand gefunden, der auf $ziel steht")
    }

    private fun mitBestScore(s: SkinStats, v: Int) = s.copy(bestScore = v)
    private fun mitPerfektserie(s: SkinStats, v: Int) = s.copy(bestPerfectStreak = v)
    private fun mitTagesserie(s: SkinStats, v: Int) = s.copy(bestDailyStreak = v)
    private fun mitLaeufen(s: SkinStats, v: Int) = s.copy(runCount = v)
    private fun mitPunkten(s: SkinStats, v: Int) = s.copy(totalScore = v)
    private fun mitTagen(s: SkinStats, v: Int) = s.copy(daysPlayed = v)
    private fun mitPerfektGesamt(s: SkinStats, v: Int) = s.copy(totalPerfects = v)
    private fun mitBlindTreffern(s: SkinStats, v: Int) = s.copy(totalBlindHits = v)
    private fun mitMonaten(s: SkinStats, v: Int) = s.copy(monthsPlayed = v)

    // ===== Rahmen =====

    @Test
    fun `jede Rahmenstufe faellt genau an ihrer Schwelle`() {
        // Die Skin-Schwellen tragen die unteren vier Stufen; darüber
        // wechselt die Achse auf Kulissen und Töne.
        assertEquals(3, CardStyle.FRAME_STEPS.size)
        assertEquals(CardFrame.PRACHT.ordinal, CardStyle.FRAME_STEPS.size)
        CardStyle.FRAME_STEPS.forEachIndexed { i, schwelle ->
            assertEquals(
                "bei $schwelle gesammelten Skins steht Stufe ${i + 1}",
                CardFrame.entries[i + 1], CardStyle.frame(schwelle)
            )
            assertEquals(
                "bei ${schwelle - 1} steht noch Stufe $i",
                CardFrame.entries[i], CardStyle.frame(schwelle - 1)
            )
        }
    }

    @Test
    fun `ohne Sammlung der schlichte Rand, mit allen Sammlungen die Krone`() {
        assertEquals(CardFrame.SCHLICHT, CardStyle.frame(0))
        assertEquals(CardFrame.SCHLICHT, CardStyle.frame(leer))
        // Die Skin-Sammlung allein trägt höchstens die Pracht — alles
        // darüber verlangt die anderen Sammlungen dazu.
        assertEquals(CardFrame.PRACHT, CardStyle.frame(SkinPaint.collectableCount()))
        assertEquals(CardFrame.OLYMP, CardStyle.frame(alles))
    }

    @Test
    fun `die drei obersten Stufen fallen genau mit ihrer Sammlung`() {
        // Jede hängt an genau einer Sammlung, und jede wird einmal knapp
        // davor und einmal genau darauf geprüft. Die übrigen Achsen
        // stehen dabei voll — was fehlt, ist immer nur die eine.

        // ohneKulisse / ohneTon / ohneSkin verwenden classicUnlockedCount, also
        // bleiben KASKADE, PERLENKRANZ und KRONE bestandssicher.
        val ohneKulisse = alles.copy(bestScore = 99, bestPerfectStreak = 19)
        assertTrue(ScenePaint.classicUnlockedCount(ohneKulisse) < ScenePaint.CLASSIC_SCENES.size + 1)
        assertEquals(CardFrame.PRACHT, CardStyle.frame(ohneKulisse))
        assertEquals(CardFrame.KASKADE, CardStyle.frame(ohneKulisse.copy(bestScore = 100)))

        assertEquals(
            CardFrame.KASKADE,
            CardStyle.frame(ohneKulisse.copy(ownedScenes = setOf(SceneId.STADT.name)))
        )

        val ohneTon = alles.copy(monthsPlayed = 0, bestPerfectStreak = 19)
        assertTrue(SoundBank.classicUnlockedCount(ohneTon) < SoundBank.CLASSIC_SOUNDS.size)
        assertEquals(CardFrame.KASKADE, CardStyle.frame(ohneTon))
        assertEquals(
            CardFrame.PERLENKRANZ,
            CardStyle.frame(ohneTon.copy(bestPerfectStreak = 20))
        )

        val ohneSkin = alles.copy(monthsPlayed = 0)
        assertTrue(SkinPaint.unlockedCount(ohneSkin) < SkinPaint.collectableCount())
        assertEquals(CardFrame.PERLENKRANZ, CardStyle.frame(ohneSkin))
        assertEquals(CardFrame.KRONE, CardStyle.frame(alles.copy(dailyRuns = 24)))
        assertEquals(CardFrame.STERNENBAND, CardStyle.frame(alles.copy(totalBlindHits = 49)))
        assertEquals(CardFrame.KLANGKRONE, CardStyle.frame(alles.copy(totalPerfects = 1_999)))
        assertEquals(CardFrame.OLYMP, CardStyle.frame(alles))
    }

    @Test
    fun `eine obere Sammlung ueberspringt keine Stufe darunter`() {
        // Der Fall, den die Rangfolge entscheiden muss: alle sechs
        // Kulissen beisammen, aber die Skin-Sammlung noch dünn. Die
        // Kaskade ist der Schritt NACH der Pracht und kein Seitenweg an
        // ihr vorbei — sonst hiesse "höchste verdiente Stufe" bei zwei
        // Spielständen zweierlei.
        val nurKulissen = SkinStats(
            bestScore = 100, bestPerfectStreak = 0, bestDailyStreak = 1,
            runCount = 100, totalScore = 2_500
        )
        assertTrue(
            "alle Kulissen offen",
            CardStyle.earns(CardFrame.KASKADE, nurKulissen)
        )
        assertTrue(
            "aber keine 30 Skins",
            !CardStyle.earns(CardFrame.PRACHT, nurKulissen)
        )
        assertEquals(
            CardStyle.frame(SkinPaint.unlockedCount(nurKulissen)),
            CardStyle.frame(nurKulissen)
        )
        assertTrue(
            "die Kaskade bleibt zu, solange die Pracht fehlt",
            !CardStyle.isUnlocked(CardFrame.KASKADE, nurKulissen)
        )
    }

    @Test
    fun `zu jeder Stufe gibt es einen Spielstand, der genau auf ihr steht`() {
        // Die Gegenprobe zur Rangfolge: Keine Stufe ist unerreichbar,
        // weil die nächste sie im selben Moment mitnähme.
        CardFrame.entries.forEach { stufe ->
            assertEquals(stufe, CardStyle.frame(standFuer(stufe)))
        }
    }

    @Test
    fun `die Stufe steigt nie wieder ab`() {
        var vorher = CardFrame.SCHLICHT
        for (n in 0..SkinPaint.collectableCount()) {
            val jetzt = CardStyle.frame(n)
            assertTrue("Stufe faellt bei $n zurueck", jetzt.ordinal >= vorher.ordinal)
            vorher = jetzt
        }
    }

    @Test
    fun `ohne Wahl traegt die Karte die hoechste verdiente Stufe`() {
        // Der wichtigste Fall der ganzen Wahl: Sie darf niemandem etwas
        // wegnehmen. Wer die Auswahl nie anfasst, bekommt genau das, was
        // er vorher auch bekam — sonst wäre die Einführung der Wahl für
        // jeden bestehenden Spielstand ein stiller Rückschritt.
        CardFrame.entries.forEach { erwartet ->
            val stand = standFuer(erwartet)
            assertEquals(erwartet, CardStyle.frame(null, stand))
            assertEquals(CardStyle.frame(stand), CardStyle.frame(null, stand))
        }
    }

    @Test
    fun `eine verdiente Wahl gewinnt gegen die Vorgabe`() {
        // Der Sinn der Sache: absteigen dürfen. Wer die Pracht hat, darf
        // trotzdem schlicht teilen.
        val voll = alles
        CardFrame.entries.forEach { gewaehlt ->
            assertEquals(
                "$gewaehlt ist verdient und muss gelten",
                gewaehlt, CardStyle.frame(gewaehlt, voll)
            )
        }
    }

    @Test
    fun `eine ungedeckte Wahl verliert gegen den Spielstand`() {
        // Kann beim Abgleich mit einem weiteren Geraet entstehen, dessen
        // Stand weiter war, oder beim Zuruecklesen eines Backups. Die
        // Karte darf nie einen Rahmen tragen, den ihr Stand nicht deckt.
        val nichts = leer
        assertEquals(CardFrame.SCHLICHT, CardStyle.frame(CardFrame.KRONE, nichts))
        assertEquals(CardFrame.SCHLICHT, CardStyle.frame(CardFrame.PERLENKRANZ, nichts))
        assertEquals(CardFrame.SCHLICHT, CardStyle.frame(CardFrame.PRACHT, nichts))
        assertEquals(CardFrame.SCHLICHT, CardStyle.frame(CardFrame.ZINNEN, nichts))

        val mittig = standFuer(CardFrame.ZINNEN)
        assertEquals(CardFrame.ZINNEN, CardStyle.frame(CardFrame.PRACHT, mittig))
        // Was darunter liegt, bleibt aber erlaubt.
        assertEquals(CardFrame.SCHLICHT, CardStyle.frame(CardFrame.SCHLICHT, mittig))
    }

    @Test
    fun `die Stufen bauen aufeinander auf`() {
        // Anders als Skins und Ton-Sets haengen die Rahmen an einer
        // einzigen Achse. Wer Stufe drei hat, hat auch Stufe zwei — eine
        // eigene Schwellenliste je Stufe waere hier eine Luege.
        CardFrame.entries.forEach { stand ->
            val stats = standFuer(stand)
            CardFrame.entries.forEach { frage ->
                assertEquals(
                    "bei Stand $stand muss $frage ${if (frage.ordinal <= stand.ordinal) "offen" else "zu"} sein",
                    frage.ordinal <= stand.ordinal,
                    CardStyle.isUnlocked(frage, stats)
                )
            }
            assertEquals(stand.ordinal + 1, CardStyle.unlockedCount(stats))
        }
    }

    @Test
    fun `gespeicherte Namen finden zurueck, alles andere ist keine Wahl`() {
        CardFrame.entries.forEach {
            assertEquals(it, CardStyle.fromName(it.name))
        }
        // Kein Fallback auf die erste Stufe: "unbekannt" heisst "nie
        // gewaehlt", und das ist etwas anderes als SCHLICHT.
        assertNull(CardStyle.fromName(null))
        assertNull(CardStyle.fromName(""))
        assertNull(CardStyle.fromName("GOLDRAHMEN"))
    }

    @Test
    fun `der Rahmen haengt am gezaehlten Bestand, nicht an der Zahl daneben`() {
        val stand = SkinStats(bestScore = 45, bestPerfectStreak = 8, bestDailyStreak = 7)
        assertEquals(CardStyle.frame(SkinPaint.unlockedCount(stand)), CardStyle.frame(stand))
    }

    /**
     * Ein gekaufter Rahmen wäre etwas anderes als ein verdienter — deshalb
     * darf das Gönner-Paket die Stufe nicht bewegen. Dasselbe gilt für die
     * Saison-Skins, die am Kalender hängen und nicht am Können.
     */
    @Test
    fun `Goenner- und Saison-Skins bewegen den Rahmen nicht`() {
        for (score in 0..90 step 5) {
            val stand = SkinStats(
                bestScore = score,
                bestPerfectStreak = score / 6,
                bestDailyStreak = score / 4,
                runCount = score * 6,
                totalScore = score * 200,
                daysPlayed = score
            )
            assertEquals(
                "Score $score: Gönner-Paket verschiebt den Rahmen",
                CardStyle.frame(stand), CardStyle.frame(stand.copy(patronOwned = true))
            )
            assertEquals(
                "Score $score: Saison-Bits verschieben den Rahmen",
                CardStyle.frame(stand), CardStyle.frame(stand.copy(seasonEarned = 0b1111))
            )
        }
    }

    // ===== Beinamen =====

    @Test
    fun `zu jedem Beinamen steht eine Bedingung in der Tabelle`() {
        assertEquals(Epithet.entries.size, schwellen.size)
        assertEquals("zwölf Beinamen", 12, Epithet.entries.size)
    }

    @Test
    fun `jede Bedingung traegt ihren Beinamen und faellt eine Stufe darunter nicht`() {
        schwellen.forEach { (beiname, regel) ->
            val (setzen, schwelle) = regel
            assertTrue(
                "$beiname greift an seiner Schwelle",
                CardStyle.qualifies(beiname, setzen(leer, schwelle))
            )
            assertTrue(
                "$beiname greift unter seiner Schwelle",
                !CardStyle.qualifies(beiname, setzen(leer, schwelle - 1))
            )
            // Auf der Kante gewinnt er auch die Auswahl: Höher gereihte
            // Beinamen hängen an höheren Zahlen derselben oder einer
            // anderen Achse, also kann ihn hier keiner überholen.
            assertEquals(
                "$beiname wird an seiner Schwelle auch getragen",
                beiname, CardStyle.epithet(setzen(leer, schwelle))
            )
            assertNotEquals(
                "$beiname wird eine Stufe darunter nicht getragen",
                beiname, CardStyle.epithet(setzen(leer, schwelle - 1))
            )
        }
    }

    @Test
    fun `in den ersten Laeufen traegt niemand einen Beinamen`() {
        assertNull(CardStyle.epithet(leer))
        assertNull(CardStyle.epithet(leer.copy(runCount = 24, bestScore = 9)))
    }

    /**
     * Der Kern der Sache: Wer lange spielt, erfüllt mehrere Bedingungen
     * gleichzeitig. Getragen wird immer der oberste Eintrag — nie der
     * zuletzt erreichte, nie der zufällig erste in einer Schleife.
     */
    @Test
    fun `bei mehreren erfuellten Bedingungen gewinnt immer der oberste Eintrag`() {
        assertSame(Epithet.entries.first(), CardStyle.epithet(alles))

        // Paarweise: Erfüllt ein Stand die Bedingungen zweier Beinamen,
        // trägt er den mit dem kleineren Rang.
        Epithet.entries.forEach { a ->
            Epithet.entries.forEach { b ->
                if (a == b) return@forEach
                val (setzenA, schwelleA) = schwellen.getValue(a)
                val (setzenB, schwelleB) = schwellen.getValue(b)
                val beide = setzenB(setzenA(leer, schwelleA), schwelleB)
                if (!CardStyle.qualifies(a, beide) || !CardStyle.qualifies(b, beide)) {
                    // Zwei Bedingungen auf derselben Achse schließen sich
                    // aus (die kleinere Zahl überschreibt die größere) —
                    // dann gibt es hier nichts zu entscheiden.
                    return@forEach
                }
                val erwartet = if (a.ordinal < b.ordinal) a else b
                assertEquals("$a gegen $b", erwartet, CardStyle.epithet(beide))
            }
        }
    }

    @Test
    fun `die Auswahl ist immer der erste passende Eintrag der Aufzaehlung`() {
        // Ein grobes Gitter über alle sechs Achsen: Was die Auswahl
        // liefert, muss Eintrag für Eintrag nachrechenbar sein.
        for (a in 0..100 step 20) {
            for (b in 0..20 step 5) {
                for (c in 0..600 step 150) {
                    val stand = SkinStats(
                        bestScore = a,
                        bestPerfectStreak = b,
                        bestDailyStreak = b * 2,
                        runCount = c,
                        totalScore = c * 25,
                        daysPlayed = c / 10
                    )
                    assertEquals(
                        Epithet.entries.firstOrNull { CardStyle.qualifies(it, stand) },
                        CardStyle.epithet(stand)
                    )
                }
            }
        }
    }

    // ===== Texte =====

    @Test
    fun `es, pt und fr haben eigene Titel`() {
        Epithet.entries.forEach { beiname ->
            listOf("es" to beiname.es, "pt" to beiname.pt, "fr" to beiname.fr).forEach { (sprache, titel) ->
                assertEquals(titel, CardStyle.label(beiname, sprache))
                assertTrue("$beiname ohne Titel für $sprache", titel.isNotBlank())
                assertTrue("$beiname ist für $sprache nur Englisch", titel != beiname.en)
                assertEquals("$beiname steht nicht in Kapitälchen", titel.uppercase(), titel)
            }
        }
        assertEquals("TENTETIESO", CardStyle.label(Epithet.STEHAUFMAENNCHEN, "es"))
        assertEquals("NUNCA DESISTE", CardStyle.label(Epithet.STEHAUFMAENNCHEN, "pt"))
        assertEquals("INCREVABLE", CardStyle.label(Epithet.STEHAUFMAENNCHEN, "fr"))
    }

    @Test
    fun `eine Sprache ohne Titel faellt auf Englisch zurueck`() {
        Epithet.entries.forEach { beiname ->
            listOf("it", "ja", "").forEach { assertEquals(beiname.en, CardStyle.label(beiname, it)) }
        }
    }

    @Test
    fun `jeder Beiname hat einen deutschen und einen englischen Namen`() {
        Epithet.entries.forEach { beiname ->
            assertTrue("$beiname ohne deutschen Namen", beiname.de.isNotBlank())
            assertTrue("$beiname ohne englischen Namen", beiname.en.isNotBlank())
            assertEquals(beiname.de, CardStyle.label(beiname, "de"))
            assertEquals(beiname.en, CardStyle.label(beiname, "en"))
        }
        assertEquals(
            "zwei Beinamen teilen sich einen deutschen Namen",
            Epithet.entries.size, Epithet.entries.map { it.de }.toSet().size
        )
        assertEquals(
            "zwei Beinamen teilen sich einen englischen Namen",
            Epithet.entries.size, Epithet.entries.map { it.en }.toSet().size
        )
    }

    /**
     * Die Pixelschrift der Karte kennt keine Umlaute und kein ß — und sie
     * kennt keine Kleinbuchstaben. Ein Titel, der das verletzt, fällt auf
     * der Karte als Lücke auf, nicht im Code.
     */
    @Test
    fun `deutsche Beinamen kommen ohne Umlaute aus`() {
        Epithet.entries.forEach { beiname ->
            assertTrue(
                "$beiname schreibt Umlaute aus",
                !beiname.de.any { it in "ÄÖÜäöüß" }
            )
            listOf(beiname.de, beiname.en).forEach { text ->
                assertEquals("$beiname steht nicht in Versalien", text.uppercase(), text)
                assertTrue("$beiname ist zu lang fuer die Karte", text.length <= 16)
            }
        }
    }

    @Test
    fun `SCHLICHT ist Pixel fuer Pixel der Bestand`() {
        // Dieselbe Regel wie bei der WIESE unter den Kulissen: Eine
        // Sammlung faengt bei dem an, was schon da war. Sonst aendert sich
        // die geteilte Karte fuer alle, die nichts gesammelt haben — und
        // niemand kann sagen, ob das Absicht war oder ein Versehen.
        //
        // Die Zahlen stammen aus der Karte vor den Rahmen (ScoreCard.kt
        // in f1afb57). Wer sie hier aendert, aendert fremde Karten.
        val schlicht = CardStyle.layout(CardFrame.SCHLICHT)
        assertEquals(0.14f, schlicht.title, 0f)
        assertEquals(130f, schlicht.titleSize, 0f)
        assertEquals(0.20f, schlicht.subline, 0f)
        assertEquals(56f, schlicht.sublineSize, 0f)
        assertEquals(0.32f, schlicht.dot, 0f)
        assertEquals(110f, schlicht.dotRadius, 0f)
        assertEquals(0.945f, schlicht.challenge, 0f)
    }

    @Test
    fun `nur SCHLICHT traegt die Masse des Bestands`() {
        // Die Gegenprobe: Wuerden alle Stufen dasselbe Layout benutzen,
        // ginge der Test oben durch, ohne irgendetwas zu sichern.
        CardFrame.entries.filter { it != CardFrame.SCHLICHT }.forEach {
            val andere = CardStyle.layout(it)
            assertNotEquals(
                "$it darf nicht die Masse des Bestands tragen — sein Rahmen ist breiter",
                CardStyle.layout(CardFrame.SCHLICHT),
                andere
            )
            assertTrue("$it muss den Inhalt nach innen ruecken", andere.title > CardStyle.PLAIN_TITLE)
            assertTrue("$it muss die Aufforderung hochziehen", andere.challenge < CardStyle.PLAIN_CHALLENGE)
        }
    }

    @Test
    fun `je breiter der Rahmen, desto weiter innen sitzt der Inhalt`() {
        // Der Grund, warum es überhaupt mehr als einen Maßsatz gibt: Ein
        // Titel, der im Rahmen klemmt, sieht nach Fehler aus. Geprüft
        // wird deshalb gegen die Breite des Musters und nicht gegen die
        // Reihenfolge der Stufen.
        CardFrame.entries.forEach { a ->
            CardFrame.entries.forEach { b ->
                if (CardStyle.thickness(a) >= CardStyle.thickness(b)) return@forEach
                assertTrue(
                    "$b ist breiter als $a und muss den Titel tiefer setzen",
                    CardStyle.layout(b).title >= CardStyle.layout(a).title
                )
                assertTrue(
                    "$b ist breiter als $a und muss die Aufforderung hoeher setzen",
                    CardStyle.layout(b).challenge <= CardStyle.layout(a).challenge
                )
            }
        }
        // Und das Muster darf nirgends unter die Zeile reichen, die es
        // freihalten soll: Die Karte ist 225 Felder hoch.
        CardFrame.entries.forEach {
            val untenFrei = 225 - CardStyle.thickness(it)
            assertTrue(
                "$it: die Aufforderung liegt unter dem Rahmen",
                CardStyle.layout(it).challenge * 225 < untenFrei
            )
        }
    }
}
