package de.robinrehbein.punkt.wear

import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.SyncState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Die Kulissen-Wahl im Abgleich (WearSyncMerge.sceneToAdopt), gleiche
 * Neuer-gewinnt-Regel wie beim Skin: Nur eine wirklich neuere Wahl schlägt
 * die bestehende, und nur wenn die zusammengeführten Stände sie hergeben.
 * Die Uhr wählt selbst nie eine Kulisse — sie prüft hier nur, was sie vom
 * Telefon übernehmen darf.
 */
class WearSceneSyncTest {

    /** Alles, was für STADT (Rekord 100) und WÜSTE/MEER/BERG längst reicht. */
    private fun state(scene: String, changedAt: Long, bestScore: Int = 100) = SyncState(
        bestScore = bestScore,
        runCount = 600,
        totalScore = 20_000,
        dailyStreak = 40,
        scene = scene,
        sceneChangedAt = changedAt
    )

    @Test
    fun `Eine neuere Kulisse wird uebernommen`() {
        val before = state(SceneId.WIESE.name, changedAt = 1_000L)
        val incoming = state(SceneId.STADT.name, changedAt = 2_000L)
        assertEquals(SceneId.STADT, WearSyncMerge.sceneToAdopt(before, incoming, patronOwned = false))
    }

    @Test
    fun `Eine aeltere Kulisse wird nicht uebernommen`() {
        val before = state(SceneId.STADT.name, changedAt = 2_000L)
        val incoming = state(SceneId.WIESE.name, changedAt = 1_000L)
        assertNull(WearSyncMerge.sceneToAdopt(before, incoming, patronOwned = false))
    }

    @Test
    fun `Gleicher Zeitstempel wird nicht uebernommen`() {
        // ">" ist die Regel, nicht ">=" — ein Echo mit demselben Stempel
        // darf keine erneute Uebernahme (und keinen neuen Abgleich) ausloesen.
        val before = state(SceneId.WIESE.name, changedAt = 1_000L)
        val incoming = state(SceneId.STADT.name, changedAt = 1_000L)
        assertNull(WearSyncMerge.sceneToAdopt(before, incoming, patronOwned = false))
    }

    @Test
    fun `Eine neuere aber noch nicht freigeschaltete Kulisse wird nicht uebernommen`() {
        // WELTRAUM braucht alle anderen Welten gesammelt — hier fehlt
        // WUESTE (100 Laeufe) auf beiden Seiten.
        val before = state(SceneId.WIESE.name, changedAt = 1_000L, bestScore = 0).copy(
            runCount = 0, totalScore = 0, dailyStreak = 0
        )
        val incoming = state(SceneId.WELTRAUM.name, changedAt = 2_000L, bestScore = 0).copy(
            runCount = 0, totalScore = 0, dailyStreak = 0
        )
        assertNull(WearSyncMerge.sceneToAdopt(before, incoming, patronOwned = false))
    }

    @Test
    fun `Eine Welt aus dem Besitz des Telefons wird auch unter der Schwelle uebernommen`() {
        // Bestandsschutz: Rekord 90 hat die STADT vor der Welten-Leiter
        // freigeschaltet. Das Telefon schickt sie in seiner Besitz-Menge
        // mit, die Uhr kennt selbst keine.
        val before = state(SceneId.WIESE.name, changedAt = 1_000L, bestScore = 90)
        val incoming = state(SceneId.STADT.name, changedAt = 2_000L, bestScore = 90)
        assertNull(WearSyncMerge.sceneToAdopt(before, incoming, patronOwned = false))
        val mitBesitz = incoming.copy(ownedScenes = setOf(SceneId.STADT.name))
        assertEquals(SceneId.STADT, WearSyncMerge.sceneToAdopt(before, mitBesitz, patronOwned = false))
    }

    @Test
    fun `Ein unbekannter Kulissen-Name wird nicht uebernommen`() {
        val before = state(SceneId.STADT.name, changedAt = 1_000L)
        val incoming = state("GIBTSNICHT", changedAt = 2_000L)
        assertNull(WearSyncMerge.sceneToAdopt(before, incoming, patronOwned = false))
    }
}

/**
 * Welt und Ton-Set, die auf der Uhr gewählt werden, gehen über
 * SyncState.mergedWith zum Telefon — und eine neuere Wahl des Telefons
 * kommt nach denselben Regeln zurück (WearSyncMerge.soundToAdopt).
 */
class WearChoiceSyncTest {

    private fun state(scene: String, sceneAt: Long, sound: String, soundAt: Long) = de.robinrehbein.punkt.game.SyncState(
        bestScore = 100,
        runCount = 600,
        totalScore = 30_000,
        bestPerfectStreak = 25,
        dailyStreak = 40,
        bestDailyStreak = 40,
        daysPlayed = 40,
        scene = scene,
        sceneChangedAt = sceneAt,
        sound = sound,
        soundChangedAt = soundAt
    )

    @Test
    fun `Eine auf der Uhr gewaehlte Welt gewinnt im Abgleich, wenn sie neuer ist`() {
        val uhr = state("BERG", 5_000L, "KLASSIK", 0L)
        val telefon = state("WIESE", 1_000L, "KLASSIK", 0L)
        assertEquals("BERG", telefon.mergedWith(uhr).scene)
        assertEquals("BERG", uhr.mergedWith(telefon).scene)
    }

    @Test
    fun `Ein auf der Uhr gewaehltes Ton-Set gewinnt im Abgleich, wenn es neuer ist`() {
        val uhr = state("WIESE", 0L, "GLOCKE", 5_000L)
        val telefon = state("WIESE", 0L, "ORGEL", 1_000L)
        assertEquals("GLOCKE", telefon.mergedWith(uhr).sound)
        assertEquals("GLOCKE", uhr.mergedWith(telefon).sound)
    }

    @Test
    fun `Ein neueres Ton-Set des Telefons wird uebernommen`() {
        val uhr = state("WIESE", 0L, "KLASSIK", 1_000L)
        val telefon = state("WIESE", 0L, "LASER", 2_000L)
        assertEquals(de.robinrehbein.punkt.game.SoundSetId.LASER, WearSyncMerge.soundToAdopt(uhr, telefon, false))
        assertNull(WearSyncMerge.soundToAdopt(telefon, uhr, false))
    }

    @Test
    fun `Ein nicht verdientes Ton-Set wird nicht uebernommen`() {
        // GLOCKE braucht eine Perfekt-Serie von 20 — hier auf beiden Seiten 0.
        val uhr = state("WIESE", 0L, "KLASSIK", 1_000L).copy(bestPerfectStreak = 0)
        val telefon = state("WIESE", 0L, "GLOCKE", 2_000L).copy(bestPerfectStreak = 0)
        assertNull(WearSyncMerge.soundToAdopt(uhr, telefon, false))
    }

    @Test
    fun `Ein neuerer freigeschalteter Skin wird uebernommen`() {
        val uhr = state("WIESE", 0L, "KLASSIK", 0L).copy(skin = WearDotSkin.KLASSIK.name, skinChangedAt = 1_000L)
        val telefon = uhr.copy(skin = WearDotSkin.MINZE.name, skinChangedAt = 2_000L)
        assertEquals(WearDotSkin.MINZE, WearSyncMerge.skinToAdopt(uhr, telefon, patronOwned = false))
        assertNull(WearSyncMerge.skinToAdopt(telefon, uhr, patronOwned = false))
        assertNull(WearSyncMerge.skinToAdopt(uhr, telefon.copy(skinChangedAt = 1_000L), patronOwned = false))
    }

    @Test
    fun `Ein Goenner-Skin wird erst mit Kauf uebernommen`() {
        val uhr = state("WIESE", 0L, "KLASSIK", 0L).copy(skin = WearDotSkin.KLASSIK.name, skinChangedAt = 1_000L)
        val telefon = uhr.copy(skin = WearDotSkin.DIAMANT.name, skinChangedAt = 2_000L)
        assertNull(WearSyncMerge.skinToAdopt(uhr, telefon, patronOwned = false))
        assertEquals(WearDotSkin.DIAMANT, WearSyncMerge.skinToAdopt(uhr, telefon, patronOwned = true))
    }

    @Test
    fun `Leere Namen werden trotz neuerem Zeitstempel nicht uebernommen`() {
        val uhr = state("WUESTE", 1_000L, "ROBOTER", 1_000L).copy(
            skin = WearDotSkin.MINZE.name,
            skinChangedAt = 1_000L
        )
        val incomingEmpty = uhr.copy(
            skin = "",
            skinChangedAt = 5_000L,
            scene = "",
            sceneChangedAt = 5_000L,
            sound = "",
            soundChangedAt = 5_000L
        )
        val incomingBlank = incomingEmpty.copy(skin = "   ", scene = "   ", sound = "   ")

        assertNull(WearSyncMerge.skinToAdopt(uhr, incomingEmpty, patronOwned = true))
        assertNull(WearSyncMerge.sceneToAdopt(uhr, incomingEmpty, patronOwned = true))
        assertNull(WearSyncMerge.soundToAdopt(uhr, incomingEmpty, patronOwned = true))
        assertNull(WearSyncMerge.skinToAdopt(uhr, incomingBlank, patronOwned = true))
        assertNull(WearSyncMerge.sceneToAdopt(uhr, incomingBlank, patronOwned = true))
        assertNull(WearSyncMerge.soundToAdopt(uhr, incomingBlank, patronOwned = true))
    }

    @Test
    fun `Unbekannte Namen werden trotz neuerem Zeitstempel nicht uebernommen`() {
        val uhr = state("WUESTE", 1_000L, "ROBOTER", 1_000L).copy(
            skin = WearDotSkin.MINZE.name,
            skinChangedAt = 1_000L
        )
        val incomingUnknown = uhr.copy(
            skin = "AUS_NEUERER_VERSION_SKIN",
            skinChangedAt = 5_000L,
            scene = "AUS_NEUERER_VERSION_WELT",
            sceneChangedAt = 5_000L,
            sound = "AUS_NEUERER_VERSION_TON",
            soundChangedAt = 5_000L
        )

        assertNull(WearSyncMerge.skinToAdopt(uhr, incomingUnknown, patronOwned = true))
        assertNull(WearSyncMerge.sceneToAdopt(uhr, incomingUnknown, patronOwned = true))
        assertNull(WearSyncMerge.soundToAdopt(uhr, incomingUnknown, patronOwned = true))
    }
}
