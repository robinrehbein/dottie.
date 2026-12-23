package de.robinrehbein.punkt.wear

import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.Season
import de.robinrehbein.punkt.game.SeasonProgress
import de.robinrehbein.punkt.game.SoundSetId
import de.robinrehbein.punkt.game.SyncState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Der Abgleich mit dem Telefon, so wie ihn applySync rechnet: Zahlen
 * wachsen nur, Masken werden verodert. Beides muss stimmen, sonst nimmt
 * ein Abgleich der Uhr etwas weg, das sie sich verdient hat.
 */
class WearSyncMergeTest {

    private val leer = SyncState()

    @Test
    fun `Zahlen nehmen das Maximum, egal von welcher Seite`() {
        val uhr = SyncState(
            bestScore = 42, bestPerfectStreak = 3, bestDailyStreak = 9,
            runCount = 12, totalScore = 800, daysPlayed = 4
        )
        val telefon = SyncState(
            bestScore = 17, bestPerfectStreak = 11, bestDailyStreak = 2,
            runCount = 300, totalScore = 120, daysPlayed = 9
        )
        val merged = WearSyncMerge.skinStats(uhr, telefon, patronOwned = false)
        assertEquals(42, merged.bestScore)
        assertEquals(11, merged.bestPerfectStreak)
        assertEquals(9, merged.bestDailyStreak)
        assertEquals(300, merged.runCount)
        assertEquals(800, merged.totalScore)
        assertEquals(9, merged.daysPlayed)
    }

    @Test
    fun `Das Zusammenfuehren ist von der Reihenfolge unabhaengig`() {
        val uhr = SyncState(bestScore = 42, monthsPlayed = 0b0101, runCount = 3)
        val telefon = SyncState(bestScore = 17, monthsPlayed = 0b1010, runCount = 99)
        assertEquals(
            WearSyncMerge.skinStats(uhr, telefon, patronOwned = false),
            WearSyncMerge.skinStats(telefon, uhr, patronOwned = false)
        )
    }

    /**
     * Der Kern der Sache: Für die Freischaltungen zählt der Bestwert der
     * Daily-Serie, nicht die laufende. Sonst nähme ein Abgleich, bei dem
     * eine Seite gerade nach einer Lücke neu angefangen hat, einen längst
     * verdienten Skin wieder weg.
     */
    @Test
    fun `Die Daily-Serie zaehlt mit ihrem Bestwert, nicht mit dem laufenden Stand`() {
        // Auf der Uhr sind einmal 14 Tage am Stück zusammengekommen —
        // AURORA ist verdient. Jetzt läuft dort eine frische Serie.
        val uhr = SyncState(dailyStreak = 1, bestDailyStreak = 14)
        val telefon = SyncState(dailyStreak = 1, bestDailyStreak = 1)
        val merged = WearSyncMerge.skinStats(uhr, telefon, patronOwned = false)
        assertEquals(14, merged.bestDailyStreak)
        assertTrue(WearDotSkin.AURORA.isUnlocked(merged))
        // Und in der anderen Richtung genauso.
        assertTrue(
            WearDotSkin.AURORA.isUnlocked(
                WearSyncMerge.skinStats(telefon, uhr, patronOwned = false)
            )
        )
    }

    @Test
    fun `Monats-Masken werden verodert und als Anzahl gezaehlt`() {
        // Uhr: Maerz und Mai. Telefon: Mai und August. Zusammen drei.
        val uhr = SyncState(monthsPlayed = (1 shl 2) or (1 shl 4))
        val telefon = SyncState(monthsPlayed = (1 shl 4) or (1 shl 7))
        val merged = WearSyncMerge.skinStats(uhr, telefon, patronOwned = false)
        assertEquals(3, merged.monthsPlayed)
        // Genau die Schwelle von JAHRESZEIT (drei verschiedene Monate).
        assertTrue(WearDotSkin.JAHRESZEIT.isUnlocked(merged))
    }

    @Test
    fun `Ein verdienter Saison-Skin geht beim Zusammenfuehren nicht verloren`() {
        // Nur die Uhr war im Oktober fleissig, das Telefon weiss nichts.
        val uhr = SyncState(seasonEarned = Season.KUERBIS.bit)
        val merged = WearSyncMerge.skinStats(uhr, leer, patronOwned = false)
        assertEquals(Season.KUERBIS.bit, merged.seasonEarned)
        assertTrue(WearDotSkin.KUERBIS.isUnlocked(merged))
        // Und andersherum genauso.
        val andersherum = WearSyncMerge.skinStats(leer, uhr, patronOwned = false)
        assertTrue(WearDotSkin.KUERBIS.isUnlocked(andersherum))
    }

    @Test
    fun `Saison-Masken beider Seiten stehen danach nebeneinander`() {
        val uhr = SyncState(seasonEarned = Season.KUERBIS.bit)
        val telefon = SyncState(seasonEarned = Season.OSTEREI.bit)
        val merged = WearSyncMerge.skinStats(uhr, telefon, patronOwned = false)
        assertTrue(WearDotSkin.KUERBIS.isUnlocked(merged))
        assertTrue(WearDotSkin.OSTEREI.isUnlocked(merged))
        assertFalse(WearDotSkin.HERZ.isUnlocked(merged))
    }

    /**
     * Der Gönner-Kauf steht bewusst NICHT im Austauschformat: Er käme über
     * den Data Layer fälschbar herein. Es zählt allein, was Play der Uhr
     * selbst gesagt hat.
     */
    @Test
    fun `Der Goenner-Kauf kommt vom Geraet, nicht aus dem Abgleich`() {
        val ohne = WearSyncMerge.skinStats(leer, leer, patronOwned = false)
        assertFalse(ohne.patronOwned)
        assertFalse(WearDotSkin.DIAMANT.isUnlocked(ohne))

        val mit = WearSyncMerge.skinStats(leer, leer, patronOwned = true)
        assertTrue(mit.patronOwned)
        // Genau der Fall aus applySync: Das Telefon schickt DIAMANT als
        // gewaehlten Skin — sobald der Kauf hier bekannt ist, geht er durch.
        assertTrue(WearDotSkin.fromName("DIAMANT").isUnlocked(mit))
    }

    @Test
    fun `nextSelectionTimestamp bleibt bei nachgehender Uhr monoton und ueberlauft nicht`() {
        assertEquals(5_000L, WearSyncMerge.nextSelectionTimestamp(nowMillis = 5_000L, previousStamp = 1_000L))
        assertEquals(9_001L, WearSyncMerge.nextSelectionTimestamp(nowMillis = 5_000L, previousStamp = 9_000L))
        assertEquals(1L, WearSyncMerge.nextSelectionTimestamp(nowMillis = -50L, previousStamp = -10L))
        assertEquals(Long.MAX_VALUE, WearSyncMerge.nextSelectionTimestamp(nowMillis = 10L, previousStamp = Long.MAX_VALUE))
    }

    @Test
    fun `shareable Auswahl exportiert nur lokal gedeckte Werte`() {
        val leerStats = WearDotSkin.Stats(bestScore = 0, bestPerfectStreak = 0, bestDailyStreak = 0)
        assertEquals("" to 0L, WearSyncMerge.shareableSkin(WearDotSkin.DIAMANT, leerStats, changedAt = 1234L))
        assertEquals("" to 0L, WearSyncMerge.shareableScene(SceneId.WUESTE, leerStats, changedAt = 1234L))
        assertEquals("" to 0L, WearSyncMerge.shareableSound(SoundSetId.ROBOTER, leerStats, changedAt = 1234L))

        val patronStats = leerStats.copy(patronOwned = true, runCount = 100, totalScore = 10_000)
        assertEquals(
            WearDotSkin.DIAMANT.name to 1234L,
            WearSyncMerge.shareableSkin(WearDotSkin.DIAMANT, patronStats, changedAt = 1234L)
        )
        assertEquals(
            SceneId.WUESTE.name to 1234L,
            WearSyncMerge.shareableScene(SceneId.WUESTE, patronStats, changedAt = 1234L)
        )
        assertEquals(
            SoundSetId.ROBOTER.name to 0L,
            WearSyncMerge.shareableSound(SoundSetId.ROBOTER, patronStats, changedAt = -5L)
        )
    }

    @Test
    fun `mergedDaily verliert keinen neueren Stand und verlaengert aufeinanderfolgende Tage`() {
        val local = SyncState(
            dailyDay = 20_601L,
            dailyBest = 15,
            dailyStreak = 2,
            bestDailyStreak = 2
        )
        assertEquals(local, WearSyncMerge.mergedDaily(local, SyncState()))
        assertEquals(
            local,
            WearSyncMerge.mergedDaily(
                local,
                SyncState(dailyDay = 20_600L, dailyBest = 99, dailyStreak = 1, bestDailyStreak = 1)
            )
        )

        val sameDay = WearSyncMerge.mergedDaily(
            local,
            SyncState(dailyDay = 20_601L, dailyBest = 25, dailyStreak = 1, bestDailyStreak = 1)
        )
        assertEquals(20_601L, sameDay.dailyDay)
        assertEquals(25, sameDay.dailyBest)
        assertEquals(2, sameDay.dailyStreak)
        assertEquals(2, sameDay.bestDailyStreak)

        val nextDay = SyncState(dailyDay = 20_602L, dailyBest = 18, dailyStreak = 1, bestDailyStreak = 1)
        val extended = WearSyncMerge.mergedDaily(local, nextDay)
        assertEquals(20_602L, extended.dailyDay)
        assertEquals(18, extended.dailyBest)
        assertEquals(3, extended.dailyStreak)
        assertEquals(3, extended.bestDailyStreak)

        val mergedStatsAB = WearSyncMerge.skinStats(local, nextDay, patronOwned = false)
        val mergedStatsBA = WearSyncMerge.skinStats(nextDay, local, patronOwned = false)
        assertEquals(mergedStatsAB, mergedStatsBA)
        assertEquals(3, mergedStatsAB.bestDailyStreak)
        assertTrue(WearDotSkin.PRISMA.isUnlocked(mergedStatsAB))
    }

    @Test
    fun `Auswahluebernahme respektiert rohen lokalen Zeitstempel`() {
        val before = SyncState(
            bestScore = 100,
            runCount = 150,
            totalScore = 10_000,
            skin = "",
            skinChangedAt = 0L,
            scene = "",
            sceneChangedAt = 0L,
            sound = "",
            soundChangedAt = 0L
        )
        val older = before.copy(
            skin = WearDotSkin.MINZE.name,
            skinChangedAt = 4_000L,
            scene = SceneId.WUESTE.name,
            sceneChangedAt = 4_000L,
            sound = SoundSetId.ROBOTER.name,
            soundChangedAt = 4_000L
        )
        assertEquals(
            null,
            WearSyncMerge.skinToAdopt(before, older, patronOwned = false, localChangedAt = 5_000L)
        )
        assertEquals(
            null,
            WearSyncMerge.sceneToAdopt(before, older, patronOwned = false, localChangedAt = 5_000L)
        )
        assertEquals(
            null,
            WearSyncMerge.soundToAdopt(before, older, patronOwned = false, localChangedAt = 5_000L)
        )

        val newer = older.copy(
            skinChangedAt = 6_000L,
            sceneChangedAt = 6_000L,
            soundChangedAt = 6_000L
        )
        assertEquals(
            WearDotSkin.MINZE,
            WearSyncMerge.skinToAdopt(before, newer, patronOwned = false, localChangedAt = 5_000L)
        )
        assertEquals(
            SceneId.WUESTE,
            WearSyncMerge.sceneToAdopt(before, newer, patronOwned = false, localChangedAt = 5_000L)
        )
        assertEquals(
            SoundSetId.ROBOTER,
            WearSyncMerge.soundToAdopt(before, newer, patronOwned = false, localChangedAt = 5_000L)
        )
    }

    @Test
    fun `reconcileRecordState verhindert Doppeljubel und veralteten Rekordstatus`() {
        val runningLower = WearSyncMerge.reconcileRecordState(
            phase = GamePhase.RUNNING,
            runScore = 15,
            previousBestScore = 10,
            syncedBestScore = 12,
            recordCelebrated = true,
            isNewRecord = false
        )
        assertEquals(WearSyncMerge.RecordReconciliation(true, false, false), runningLower)

        val runningHigher = WearSyncMerge.reconcileRecordState(
            phase = GamePhase.RUNNING,
            runScore = 15,
            previousBestScore = 10,
            syncedBestScore = 15,
            recordCelebrated = true,
            isNewRecord = false
        )
        assertEquals(WearSyncMerge.RecordReconciliation(false, false, false), runningHigher)

        val dyingSameScore = WearSyncMerge.reconcileRecordState(
            phase = GamePhase.DYING,
            runScore = 15,
            previousBestScore = 15,
            syncedBestScore = 15,
            recordCelebrated = true,
            isNewRecord = true
        )
        assertEquals(WearSyncMerge.RecordReconciliation(true, true, false), dyingSameScore)

        val dyingFirstRun = WearSyncMerge.reconcileRecordState(
            phase = GamePhase.DYING,
            runScore = 15,
            previousBestScore = 15,
            syncedBestScore = 15,
            recordCelebrated = false,
            isNewRecord = true
        )
        assertEquals(WearSyncMerge.RecordReconciliation(false, true, false), dyingFirstRun)

        val dyingSuperseded = WearSyncMerge.reconcileRecordState(
            phase = GamePhase.DYING,
            runScore = 15,
            previousBestScore = 15,
            syncedBestScore = 20,
            recordCelebrated = true,
            isNewRecord = true
        )
        assertEquals(WearSyncMerge.RecordReconciliation(true, false, true), dyingSuperseded)

        val overSupersededRecord = WearSyncMerge.reconcileRecordState(
            phase = GamePhase.OVER,
            runScore = 15,
            previousBestScore = 15,
            syncedBestScore = 20,
            recordCelebrated = true,
            isNewRecord = true
        )
        assertEquals(WearSyncMerge.RecordReconciliation(true, false, true), overSupersededRecord)

        val overSupersededTaunt = WearSyncMerge.reconcileRecordState(
            phase = GamePhase.OVER,
            runScore = 15,
            previousBestScore = 18,
            syncedBestScore = 25,
            recordCelebrated = false,
            isNewRecord = false
        )
        assertEquals(WearSyncMerge.RecordReconciliation(false, false, true), overSupersededTaunt)

        val overUnchangedBest = WearSyncMerge.reconcileRecordState(
            phase = GamePhase.OVER,
            runScore = 15,
            previousBestScore = 18,
            syncedBestScore = 18,
            recordCelebrated = false,
            isNewRecord = false
        )
        assertEquals(WearSyncMerge.RecordReconciliation(false, false, false), overUnchangedBest)

        val ready = WearSyncMerge.reconcileRecordState(
            phase = GamePhase.READY,
            runScore = 15,
            previousBestScore = 15,
            syncedBestScore = 20,
            recordCelebrated = true,
            isNewRecord = true
        )
        assertEquals(WearSyncMerge.RecordReconciliation(false, false, false), ready)
    }

    @Test
    fun `ein durch den Abgleich verdienter Saison-Skin kann im selben Zug gewaehlt werden`() {
        val uhr = SyncState(season = SeasonProgress(202_610, 0b01010))
        val telefon = SyncState(
            season = SeasonProgress(202_610, 0b10101),
            skin = WearDotSkin.KUERBIS.name,
            skinChangedAt = 5L
        )
        assertEquals(WearDotSkin.KUERBIS, WearSyncMerge.skinToAdopt(uhr, telefon, patronOwned = false))
    }
}
