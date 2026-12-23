package de.robinrehbein.punkt.ui.data

import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import de.robinrehbein.punkt.game.Season
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SoundSetId
import de.robinrehbein.punkt.game.SyncState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Der Abgleich mit der Uhr, von der Speicher-Seite aus gesehen.
 *
 * Zwei Eigenschaften hängen hier dran, die man am Gerät erst merkt, wenn
 * sie fehlen: dass die Oberfläche vom Merge überhaupt erfährt
 * ([GameStore.syncRevision]), und dass eine abgelehnte Wahl der Uhr beim
 * nächsten Abgleich wieder anklopft (der Zeitstempel bleibt stehen).
 */
class GameStoreSyncTest {

    private fun store() = GameStore(FakeKeyValueStore())

    @Test
    fun `ein uebernommener Abgleich meldet sich bei der Oberflaeche`() {
        val store = store()
        assertEquals(0, store.syncRevision)

        assertTrue(store.applySync(SyncState(bestScore = 42)))

        assertEquals(42, store.bestScore)
        assertEquals(1, store.syncRevision, "Die Oberfläche muss nachziehen können")
    }

    @Test
    fun `ein Abgleich ohne Neuigkeit meldet sich nicht`() {
        val store = store()
        store.applySync(SyncState(bestScore = 42))
        val vorher = store.syncRevision

        // Derselbe Stand ein zweites Mal: Der Merge ist idempotent, also
        // gibt es auch nichts nachzuziehen.
        store.applySync(store.syncState())

        assertEquals(vorher, store.syncRevision)
    }

    @Test
    fun `jede uebernommene Entscheidung zaehlt einzeln`() {
        val store = store()
        store.applySync(SyncState(bestScore = 10))
        store.applySync(SyncState(bestScore = 20))

        assertEquals(2, store.syncRevision)
        assertEquals(20, store.bestScore)
    }

    @Test
    fun `der gewaehlte Skin kommt aus dem Abgleich in den Speicher`() {
        val store = store()

        store.applySync(
            SyncState(bestScore = 15, skin = SkinId.MINZE.name, skinChangedAt = 5_000L)
        )

        assertEquals(SkinId.MINZE, store.selectedSkin)
        assertEquals(
            5_000L,
            store.syncState().skinChangedAt,
            "Eine uebernommene Wahl schreibt ihren Zeitstempel fort"
        )
    }

    @Test
    fun `ein abgelehnter Goenner-Skin klopft nach dem Kauf erneut an`() {
        val store = store()
        val vonDerUhr = SyncState(skin = SkinId.DIAMANT.name, skinChangedAt = 9_000L)

        assertFalse(store.applySync(vonDerUhr), "Keine lokale Aenderung darf false liefern")
        assertEquals(0, store.syncRevision, "Ohne Schreibvorgang keine Revision")

        // Der Kauf ist hier noch nicht bekannt — also bleibt die Wahl aus.
        assertEquals(SkinId.KLASSIK, store.selectedSkin)
        assertEquals(
            0L,
            store.syncState().skinChangedAt,
            "Ohne Uebernahme darf der Zeitstempel nicht mitwandern"
        )

        // Play meldet den Gönner-Kauf nach: Jetzt muss dieselbe Wahl
        // durchgehen. Mit fortgeschriebenem Zeitstempel waere sie fuer
        // immer verschluckt gewesen.
        store.patronOwned = true
        assertTrue(store.applySync(vonDerUhr))
        assertEquals(1, store.syncRevision)

        assertEquals(SkinId.DIAMANT, store.selectedSkin)
        assertEquals(9_000L, store.syncState().skinChangedAt)
    }

    @Test
    fun `ein aelterer Uhr-Skin neben einem Tagespass erzeugt kein No-op-Publish`() {
        val prefs = FakeKeyValueStore()
        val store = GameStore(prefs)
        val day = 20_600L
        store.grantSkinPass(day, SkinId.GOLD)
        store.selectedSkin = SkinId.GOLD
        val stamp = prefs.long("skin_changed_at", 0L)
        assertTrue(stamp > 0L)

        val vonDerUhr = SyncState(skin = SkinId.KLASSIK.name, skinChangedAt = stamp - 1L)
        assertFalse(store.applySync(vonDerUhr))
        assertEquals(0, store.syncRevision)
        assertEquals(SkinId.GOLD, store.selectedSkin)
    }

    @Test
    fun `eine noch ungedeckte Kulisse kommt spaeter erneut an`() {
        val store = store()
        // STADT haengt an Rekord 100 — den kennt hier noch niemand.
        val vonDerUhr = SyncState(
            bestScore = 50,
            scene = SceneId.STADT.name,
            sceneChangedAt = 7_000L
        )

        store.applySync(vonDerUhr)

        assertEquals(SceneId.WIESE, store.selectedScene)
        assertEquals(0L, store.syncState().sceneChangedAt)

        // Der Rekord kommt nach — beim naechsten Abgleich ist die Kulisse
        // gedeckt und wird uebernommen.
        store.submitRun(score = 100, epochDay = 20_000L, month = 6, year = 2026)
        store.applySync(vonDerUhr)

        assertEquals(SceneId.STADT, store.selectedScene)
        assertEquals(7_000L, store.syncState().sceneChangedAt)
    }

    // ===== Bestandsschutz der Welten (AP-13) =====

    /**
     * Ein Speicher, wie ihn die App vor der Welten-Leiter hinterlassen
     * hat: Rekord 90, die STADT gewählt, kein Versionsmerker.
     */
    private fun bestandMitRekord90(): FakeKeyValueStore = FakeKeyValueStore().apply {
        edit {
            putInt("best_score_timing", 90)
            putInt("run_count_timing", 40)
            putString("selected_scene", SceneId.STADT.name)
            putLong("scene_changed_at", 3_000L)
        }
    }

    @Test
    fun `Rekord 90 vor dem Update behaelt die STADT, und sie bleibt gewaehlt`() {
        val store = GameStore(bestandMitRekord90())

        assertTrue(SceneId.STADT.name in store.ownedScenes)
        assertTrue(ScenePaint.isUnlocked(SceneId.STADT, store.stats()))
        assertEquals(SceneId.STADT, store.selectedScene)
        // Die Wahl gilt auch im Austausch als gedeckt, sonst fiele die Uhr
        // auf die WIESE zurück.
        assertEquals(SceneId.STADT.name, store.syncState().scene)
        assertEquals(3_000L, store.syncState().sceneChangedAt)
    }

    @Test
    fun `ein frischer Spieler mit Rekord 90 bekommt die STADT nicht`() {
        val store = store()
        store.submitRun(score = 90, epochDay = 20_000L, month = 6, year = 2026)

        assertFalse(ScenePaint.isUnlocked(SceneId.STADT, store.stats()))
        assertFalse(SceneId.STADT.name in store.ownedScenes)

        // Auch ein Neustart holt die alte Regel nicht zurück.
        val prefs = FakeKeyValueStore()
        GameStore(prefs).submitRun(score = 90, epochDay = 20_000L, month = 6, year = 2026)
        assertFalse(ScenePaint.isUnlocked(SceneId.STADT, GameStore(prefs).stats()))
    }

    @Test
    fun `die Uebernahme laeuft genau einmal`() {
        val prefs = bestandMitRekord90()
        GameStore(prefs)
        assertEquals(setOf(SceneId.WIESE.name, SceneId.STADT.name), GameStore(prefs).ownedScenes)

        // Jemand räumt die Menge leer (etwa ein kaputtes Backup): Ein
        // zweiter Start darf die Übernahme nicht wiederholen, der Merker
        // steht.
        prefs.edit { putString("owned_scenes", "") }
        assertEquals(emptySet<String>(), GameStore(prefs).ownedScenes)
        assertFalse(ScenePaint.isUnlocked(SceneId.STADT, GameStore(prefs).stats()))
    }

    @Test
    fun `eine erfuellte Regel kommt dauerhaft in die Menge`() {
        val store = store()
        store.submitRun(score = 100, epochDay = 20_000L, month = 6, year = 2026)

        assertTrue(ScenePaint.isUnlocked(SceneId.STADT, store.stats()))
        assertTrue(SceneId.STADT.name in store.ownedScenes, "Die Welt steht jetzt im Besitz")
    }

    @Test
    fun `der Abgleich zweier Geraete vereinigt die Mengen`() {
        val telefon = GameStore(bestandMitRekord90())
        val uhr = SyncState(
            bestScore = 20,
            ownedScenes = setOf(SceneId.BERG.name, "AUS_EINER_NEUEREN_VERSION")
        )

        assertTrue(telefon.applySync(telefon.syncState().mergedWith(uhr)))

        assertEquals(
            setOf(SceneId.WIESE.name, SceneId.STADT.name, SceneId.BERG.name, "AUS_EINER_NEUEREN_VERSION"),
            telefon.ownedScenes
        )
        assertTrue(ScenePaint.isUnlocked(SceneId.BERG, telefon.stats()))
        // Und die Gegenseite bekommt die STADT über dieselbe Vereinigung.
        val zurueck = uhr.mergedWith(telefon.syncState())
        assertTrue(SceneId.STADT.name in zurueck.ownedScenes)
        assertEquals(zurueck, telefon.syncState().mergedWith(uhr), "kommutativ")
        assertEquals(zurueck, zurueck.mergedWith(zurueck), "idempotent")
    }

    @Test
    fun `eine Welt aus dem Besitz der Gegenseite darf gewaehlt uebernommen werden`() {
        val store = store()
        val vonDerUhr = SyncState(
            bestScore = 90,
            scene = SceneId.STADT.name,
            sceneChangedAt = 8_000L,
            ownedScenes = setOf(SceneId.STADT.name)
        )

        store.applySync(vonDerUhr)

        assertEquals(SceneId.STADT, store.selectedScene)
        assertEquals(8_000L, store.syncState().sceneChangedAt)
    }

    @Test
    fun `Teilmengen-Bitmasken melden keine falsche Aenderung`() {
        val store = store()
        assertTrue(
            store.applySync(
                SyncState(
                    monthsPlayed = 0b0101,
                    seasonEarned = 0b0011
                )
            )
        )
        val revBefore = store.syncRevision

        assertFalse(
            store.applySync(
                SyncState(
                    monthsPlayed = 0b0001,
                    seasonEarned = 0b0010
                )
            )
        )
        assertEquals(revBefore, store.syncRevision)
        assertEquals(0b0101, store.monthsPlayedMask)
        assertEquals(0b0011, store.seasonEarned)
    }

    @Test
    fun `abgelaufener Tagespass-Fallback erlaubt Uebernahme einer Uhr-Wahl`() {
        val store = store()
        val day = 20_600L
        store.grantSkinPass(day, SkinId.GOLD)
        store.grantScenePass(day, SceneId.STADT)
        store.grantSoundPass(day, SoundSetId.LASER)
        store.selectedSkin = SkinId.GOLD
        store.selectedScene = SceneId.STADT
        store.selectedSound = SoundSetId.LASER

        store.resetExpiredSkinFallback()
        store.resetExpiredSceneFallback()
        store.resetExpiredSoundFallback()

        assertEquals(SkinId.KLASSIK, store.selectedSkin)
        assertEquals(SceneId.WIESE, store.selectedScene)
        assertEquals(SoundSetId.KLASSIK, store.selectedSound)
        assertEquals(0L, store.syncState().skinChangedAt)
        assertEquals(0L, store.syncState().sceneChangedAt)
        assertEquals(0L, store.syncState().soundChangedAt)

        assertTrue(
            store.applySync(
                SyncState(
                    bestScore = 15,
                    runCount = 100,
                    totalScore = 10_000,
                    skin = SkinId.MINZE.name,
                    skinChangedAt = 1_000L,
                    scene = SceneId.WUESTE.name,
                    sceneChangedAt = 1_000L,
                    sound = SoundSetId.ROBOTER.name,
                    soundChangedAt = 1_000L
                )
            )
        )
        assertEquals(SkinId.MINZE, store.selectedSkin)
        assertEquals(SceneId.WUESTE, store.selectedScene)
        assertEquals(SoundSetId.ROBOTER, store.selectedSound)
    }

    @Test
    fun `leere Namen im Abgleich ueberschreiben keine gewaehlte Auswahl`() {
        val store = store()
        store.applySync(
            SyncState(
                bestScore = 15,
                runCount = 100,
                totalScore = 10_000,
                skin = SkinId.MINZE.name,
                skinChangedAt = 1_000L,
                scene = SceneId.WUESTE.name,
                sceneChangedAt = 1_000L,
                sound = SoundSetId.ROBOTER.name,
                soundChangedAt = 1_000L
            )
        )
        val revBefore = store.syncRevision

        assertFalse(
            store.applySync(
                SyncState(
                    skin = "",
                    skinChangedAt = 9_000L,
                    scene = "   ",
                    sceneChangedAt = 9_000L,
                    sound = "",
                    soundChangedAt = 9_000L
                )
            )
        )
        assertEquals(revBefore, store.syncRevision)
        assertEquals(SkinId.MINZE, store.selectedSkin)
        assertEquals(SceneId.WUESTE, store.selectedScene)
        assertEquals(SoundSetId.ROBOTER, store.selectedSound)
        assertEquals(1_000L, store.syncState().skinChangedAt)
        assertEquals(1_000L, store.syncState().sceneChangedAt)
        assertEquals(1_000L, store.syncState().soundChangedAt)
    }

    @Test
    fun `lokaleAuswahlSchlaegtVorgehendenUhrZeitstempel`() {
        val store = store()
        val futureStamp = epochMillis() + 60_000L
        assertTrue(
            store.applySync(
                SyncState(
                    bestScore = 15,
                    runCount = 100,
                    totalScore = 10_000,
                    skin = SkinId.MINZE.name,
                    skinChangedAt = futureStamp,
                    scene = SceneId.WUESTE.name,
                    sceneChangedAt = futureStamp,
                    sound = SoundSetId.ROBOTER.name,
                    soundChangedAt = futureStamp
                )
            )
        )

        store.selectedSkin = SkinId.KLASSIK
        store.selectedScene = SceneId.WIESE
        store.selectedSound = SoundSetId.KLASSIK

        assertEquals(futureStamp + 1L, store.syncState().skinChangedAt)
        assertEquals(futureStamp + 1L, store.syncState().sceneChangedAt)
        assertEquals(futureStamp + 1L, store.syncState().soundChangedAt)

        // Eine Wiederholung des aelteren Uhr-Stands darf die lokale Wahl nicht mehr ueberschreiben.
        assertFalse(
            store.applySync(
                SyncState(
                    bestScore = 15,
                    runCount = 100,
                    totalScore = 10_000,
                    skin = SkinId.MINZE.name,
                    skinChangedAt = futureStamp,
                    scene = SceneId.WUESTE.name,
                    sceneChangedAt = futureStamp,
                    sound = SoundSetId.ROBOTER.name,
                    soundChangedAt = futureStamp
                )
            )
        )
        assertEquals(SkinId.KLASSIK, store.selectedSkin)
        assertEquals(SceneId.WIESE, store.selectedScene)
        assertEquals(SoundSetId.KLASSIK, store.selectedSound)
    }

    @Test
    fun `leerer oder aelterer Daily-Stand ueberschreibt lokalen Stand nicht`() {
        val store = store()
        store.submitDailyRun(epochDay = 20_600L, score = 22)
        store.submitDailyRun(epochDay = 20_601L, score = 15)
        val revBefore = store.syncRevision

        assertFalse(store.applySync(SyncState()))
        assertEquals(revBefore, store.syncRevision)
        assertEquals(20_601L, store.dailyDay)
        assertEquals(15, store.dailyBest)
        assertEquals(2, store.dailyStreak)
        assertEquals(2, store.bestDailyStreak)

        assertFalse(
            store.applySync(
                SyncState(
                    dailyDay = 20_599L,
                    dailyBest = 99,
                    dailyStreak = 1,
                    bestDailyStreak = 1
                )
            )
        )
        assertEquals(revBefore, store.syncRevision)
        assertEquals(20_601L, store.dailyDay)
        assertEquals(15, store.dailyBest)
        assertEquals(2, store.dailyStreak)
        assertEquals(2, store.bestDailyStreak)
    }

    @Test
    fun `aufeinanderfolgende Daily-Tage verlaengern Serie und schalten PRISMA im selben Abgleich frei`() {
        val store = store()
        store.submitDailyRun(epochDay = 20_600L, score = 10)
        store.submitDailyRun(epochDay = 20_601L, score = 12)
        assertEquals(2, store.bestDailyStreak)

        assertTrue(
            store.applySync(
                SyncState(
                    dailyDay = 20_602L,
                    dailyBest = 18,
                    dailyStreak = 1,
                    bestDailyStreak = 1,
                    skin = SkinId.PRISMA.name,
                    skinChangedAt = 9_000L
                )
            )
        )
        assertEquals(20_602L, store.dailyDay)
        assertEquals(18, store.dailyBest)
        assertEquals(3, store.dailyStreak)
        assertEquals(3, store.bestDailyStreak)
        assertEquals(SkinId.PRISMA, store.selectedSkin)
        assertEquals(9_000L, store.syncState().skinChangedAt)
    }

    @Test
    fun `unbekannte Namen im Abgleich ueberschreiben Auswahl und Zeitstempel nicht`() {
        val store = store()
        store.applySync(
            SyncState(
                bestScore = 15,
                runCount = 100,
                totalScore = 10_000,
                skin = SkinId.MINZE.name,
                skinChangedAt = 1_000L,
                scene = SceneId.WUESTE.name,
                sceneChangedAt = 1_000L,
                sound = SoundSetId.ROBOTER.name,
                soundChangedAt = 1_000L
            )
        )
        val revBefore = store.syncRevision

        assertFalse(
            store.applySync(
                SyncState(
                    skin = "AUS_NEUERER_VERSION_SKIN",
                    skinChangedAt = 9_000L,
                    scene = "AUS_NEUERER_VERSION_WELT",
                    sceneChangedAt = 9_000L,
                    sound = "AUS_NEUERER_VERSION_TON",
                    soundChangedAt = 9_000L
                )
            )
        )
        assertEquals(revBefore, store.syncRevision)
        assertEquals(SkinId.MINZE, store.selectedSkin)
        assertEquals(SceneId.WUESTE, store.selectedScene)
        assertEquals(SoundSetId.ROBOTER, store.selectedSound)
        assertEquals(1_000L, store.syncState().skinChangedAt)
        assertEquals(1_000L, store.syncState().sceneChangedAt)
        assertEquals(1_000L, store.syncState().soundChangedAt)
    }

    // ===== Saison-Tage über beide Geräte =====

    /** 1. Oktober 2026 als Epoch-Day. */
    private val okt1 = 20_727L

    private fun GameStore.spieleOktober(vararg tage: Int) = tage.forEach {
        submitRun(score = 1, epochDay = okt1 + it - 1, month = 10, year = 2026)
    }

    private fun GameStore.oktoberTage() = seasonDaysFor(month = 10, year = 2026)

    @Test
    fun `drei Tage am Telefon und zwei auf der Uhr verdienen den Kuerbis auf beiden`() {
        val telefon = store()
        val uhr = store()
        telefon.spieleOktober(1, 3, 5)
        uhr.spieleOktober(2, 4)
        assertEquals(0, telefon.seasonEarned)

        assertTrue(telefon.applySync(telefon.syncState().mergedWith(uhr.syncState())))
        assertEquals(5, telefon.oktoberTage())
        assertEquals(Season.KUERBIS.bit, telefon.seasonEarned)

        assertTrue(uhr.applySync(uhr.syncState().mergedWith(telefon.syncState())))
        assertEquals(Season.KUERBIS.bit, uhr.seasonEarned)

        // Danach ist Ruhe: Beide tragen denselben Stand.
        assertFalse(telefon.applySync(telefon.syncState().mergedWith(uhr.syncState())))
    }

    @Test
    fun `derselbe Tag auf beiden Geraeten zaehlt einmal`() {
        val telefon = store()
        val uhr = store()
        telefon.spieleOktober(1, 2, 3)
        uhr.spieleOktober(2, 3, 4)
        telefon.applySync(uhr.syncState())
        assertEquals(4, telefon.oktoberTage())
        assertEquals(0, telefon.seasonEarned)
        telefon.spieleOktober(4)
        assertEquals(4, telefon.oktoberTage(), "den Vierten hat schon die Uhr gebracht")
        telefon.spieleOktober(5)
        assertEquals(Season.KUERBIS.bit, telefon.seasonEarned)
    }

    @Test
    fun `ein durch den Abgleich verdienter Saison-Skin kann im selben Zug gewaehlt werden`() {
        val telefon = store()
        val uhr = store()
        telefon.spieleOktober(1, 2, 3)
        uhr.spieleOktober(4, 5)
        telefon.applySync(uhr.syncState().copy(skin = SkinId.KUERBIS.name, skinChangedAt = 5L))
        assertEquals(SkinId.KUERBIS, telefon.selectedSkin)
    }

    @Test
    fun `ein Bestand mit blossem Zaehler behaelt seine Tage`() {
        val prefs = FakeKeyValueStore()
        prefs.edit {
            putInt("season_window", 202_610)
            putInt("season_days", 3)
            putLong("season_last_day", okt1 + 9)
        }
        val telefon = GameStore(prefs)
        assertEquals(3, telefon.oktoberTage())
        telefon.spieleOktober(10)
        assertEquals(3, telefon.oktoberTage(), "der letzte Tag war schon gezählt")

        // Die Uhr hat vielleicht dieselben Tage gesehen: keiner kommt dazu.
        val uhr = store()
        uhr.spieleOktober(8, 9)
        telefon.applySync(uhr.syncState())
        assertEquals(3, telefon.oktoberTage())

        telefon.spieleOktober(11)
        assertEquals(4, GameStore(prefs).oktoberTage(), "übersteht das Speichern")
        telefon.spieleOktober(12)
        assertEquals(Season.KUERBIS.bit, telefon.seasonEarned)
    }

    @Test
    fun `eine aeltere Gegenseite ohne Saison-Tage aendert nichts`() {
        val telefon = store()
        telefon.spieleOktober(1, 2)
        assertFalse(telefon.applySync(SyncState()))
        assertEquals(2, telefon.oktoberTage())
    }

    // ===== Daily-Tage über beide Geräte =====

    @Test
    fun `abwechselnd ohne Verbindung gespielt haelt die Serie auf beiden Geraeten`() {
        val telefon = store()
        val uhr = store()
        for (tag in 20_600L..20_609L) telefon.submitDailyRun(tag, 5)
        uhr.applySync(telefon.syncState())

        uhr.submitDailyRun(20_610L, 5)
        telefon.submitDailyRun(20_611L, 5)
        uhr.submitDailyRun(20_612L, 5)
        telefon.submitDailyRun(20_613L, 5)
        assertEquals(1, telefon.dailyStreak)

        val vonDerUhr = uhr.syncState()
        assertTrue(uhr.applySync(telefon.syncState()))
        assertTrue(telefon.applySync(vonDerUhr))
        for (geraet in listOf(telefon, uhr)) {
            assertEquals(20_613L, geraet.dailyDay)
            assertEquals(14, geraet.dailyStreak)
            assertEquals(14, geraet.bestDailyStreak)
        }
        assertFalse(telefon.applySync(uhr.syncState()), "beide sind am selben Punkt")
        assertFalse(uhr.applySync(telefon.syncState()), "beide sind am selben Punkt")

        uhr.submitDailyRun(20_614L, 5)
        assertEquals(15, uhr.dailyStreak)
        telefon.applySync(uhr.syncState())
        assertEquals(15, telefon.dailyStreak)
    }

    @Test
    fun `ein Bestand ohne Logbuch behaelt seine Serie und haelt sie im Wechsel`() {
        fun bestand() = GameStore(
            FakeKeyValueStore().apply {
                edit {
                    putLong("daily_day", 20_600L)
                    putInt("daily_streak", 30)
                    putInt("best_daily_streak", 30)
                }
            }
        )
        val telefon = bestand()
        val uhr = bestand()
        assertFalse(telefon.applySync(uhr.syncState()), "das Update allein ist keine Neuigkeit")

        telefon.submitDailyRun(20_601L, 5)
        uhr.submitDailyRun(20_602L, 5)
        telefon.submitDailyRun(20_603L, 5)
        assertEquals(1, telefon.dailyStreak)
        assertTrue(telefon.applySync(uhr.syncState()))
        assertEquals(33, telefon.dailyStreak)
        assertEquals(33, telefon.bestDailyStreak)
    }

    @Test
    fun `gleiche Serie, aber neue Tage im Logbuch werden trotzdem gemerkt`() {
        val telefon = store()
        val uhr = store()
        telefon.submitDailyRun(20_600L, 5)
        uhr.submitDailyRun(20_601L, 5)
        telefon.submitDailyRun(20_603L, 5)
        // An der laufenden Serie ändert Tag 601 nichts, er fehlte aber beim
        // nächsten Gerät, das Tag 602 kennt.
        assertTrue(telefon.applySync(uhr.syncState()))
        assertEquals(1, telefon.dailyStreak)
        val drittes = store()
        drittes.submitDailyRun(20_602L, 5)
        telefon.applySync(drittes.syncState())
        assertEquals(4, telefon.dailyStreak)
    }
}
