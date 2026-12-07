package de.robinrehbein.punkt.ui.data

import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SkinPaint
import de.robinrehbein.punkt.game.SoundBank
import de.robinrehbein.punkt.game.SoundSetId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/**
 * Tagespaesse fuer Skin, Welt und Ton-Set: Gewaehrung, Mitternacht-Ablauf,
 * Fallback und strikte Lokalitaet (keine Wirkung auf Sync, Besitz oder Zaehler).
 */
class DayPassTest {

    private fun store() = GameStore(FakeKeyValueStore())

    private val tag = 20_500L

    @Test
    fun `Skin-, Welt- und Ton-Pass gelten genau am Tag der Gewaehrung`() {
        val store = store()
        assertNull(store.skinPassFor(tag))
        assertNull(store.scenePassFor(tag))
        assertNull(store.soundPassFor(tag))

        store.grantSkinPass(tag, SkinId.GALAXIE)
        store.grantScenePass(tag, SceneId.STADT)
        store.grantSoundPass(tag, SoundSetId.GLOCKE)

        assertEquals(SkinId.GALAXIE, store.skinPassFor(tag))
        assertEquals(SceneId.STADT, store.scenePassFor(tag))
        assertEquals(SoundSetId.GLOCKE, store.soundPassFor(tag))

        // Mitternacht-Ablauf: am naechsten Tag sind alle drei wieder null.
        assertNull(store.skinPassFor(tag + 1))
        assertNull(store.scenePassFor(tag + 1))
        assertNull(store.soundPassFor(tag + 1))
    }

    @Test
    fun `ein neuer Tagespass am selben Tag ersetzt den bisherigen`() {
        val store = store()
        store.grantSkinPass(tag, SkinId.GALAXIE)
        store.grantSkinPass(tag, SkinId.AURORA)
        assertEquals(SkinId.AURORA, store.skinPassFor(tag))

        store.grantScenePass(tag, SceneId.MEER)
        store.grantScenePass(tag, SceneId.WELTRAUM)
        assertEquals(SceneId.WELTRAUM, store.scenePassFor(tag))

        store.grantSoundPass(tag, SoundSetId.GLOCKE)
        store.grantSoundPass(tag, SoundSetId.LASER)
        assertEquals(SoundSetId.LASER, store.soundPassFor(tag))
    }

    @Test
    fun `abgelaufene Paesse fallen auf Standardwerte zurueck`() {
        val store = store()
        store.grantSkinPass(tag, SkinId.GALAXIE)
        store.grantScenePass(tag, SceneId.STADT)
        store.grantSoundPass(tag, SoundSetId.LASER)
        store.selectedSkin = SkinId.GALAXIE
        store.selectedScene = SceneId.STADT
        store.selectedSound = SoundSetId.LASER

        // Am naechsten Tag sind die Auswahlen durch nichts mehr gedeckt.
        val nextDay = tag + 1
        val stats = store.stats()
        if (!SkinPaint.isUnlocked(store.selectedSkin, stats) && store.selectedSkin != store.skinPassFor(nextDay)) {
            store.selectedSkin = SkinId.KLASSIK
        }
        if (!ScenePaint.isUnlocked(store.selectedScene, stats) && store.selectedScene != store.scenePassFor(nextDay)) {
            store.selectedScene = SceneId.WIESE
        }
        if (!SoundBank.isUnlocked(store.selectedSound, stats) && store.selectedSound != store.soundPassFor(nextDay)) {
            store.selectedSound = SoundSetId.KLASSIK
        }

        assertEquals(SkinId.KLASSIK, store.selectedSkin)
        assertEquals(SceneId.WIESE, store.selectedScene)
        assertEquals(SoundSetId.KLASSIK, store.selectedSound)
    }

    @Test
    fun `Paesse aendern weder syncState noch ownedScenes noch earnedCount`() {
        val store = store()
        val earnedBefore = SkinPaint.earnedCount(store.stats())
        val scenesBefore = store.ownedScenes
        val sceneCountBefore = ScenePaint.unlockedCount(store.stats())
        val soundCountBefore = SoundBank.unlockedCount(store.stats())

        store.grantSkinPass(tag, SkinId.GALAXIE)
        store.grantScenePass(tag, SceneId.STADT)
        store.grantSoundPass(tag, SoundSetId.GLOCKE)
        store.selectedSkin = SkinId.GALAXIE
        store.selectedScene = SceneId.STADT
        store.selectedSound = SoundSetId.GLOCKE

        assertEquals(earnedBefore, SkinPaint.earnedCount(store.stats()))
        assertEquals(scenesBefore, store.ownedScenes)
        assertEquals(sceneCountBefore, ScenePaint.unlockedCount(store.stats()))
        assertEquals(soundCountBefore, SoundBank.unlockedCount(store.stats()))
        assertFalse(SceneId.STADT.name in store.ownedScenes)

        // Geliehene Auswahlen werden nicht in syncState geteilt.
        val sync = store.syncState()
        assertEquals("", sync.skin)
        assertEquals(0L, sync.skinChangedAt)
        assertEquals("", sync.scene)
        assertEquals(0L, sync.sceneChangedAt)
        assertEquals("", sync.sound)
        assertEquals(0L, sync.soundChangedAt)
        assertFalse(SceneId.STADT.name in sync.ownedScenes)
    }
}
