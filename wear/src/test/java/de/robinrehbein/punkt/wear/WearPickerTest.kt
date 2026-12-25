package de.robinrehbein.punkt.wear

import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.SoundSetId
import de.robinrehbein.punkt.game.Twist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cursor der Wähler (Krone) und die Twist-Erklärung im Game-Over. */
class WearPickerTest {

    private val worlds = listOf(SceneId.WIESE, SceneId.WUESTE, SceneId.BERG)

    @Test
    fun `Die Krone schiebt den Cursor zyklisch in beide Richtungen`() {
        assertEquals(SceneId.WUESTE, WearPickerCursor.step(worlds, SceneId.WIESE, 1))
        assertEquals(SceneId.WIESE, WearPickerCursor.step(worlds, SceneId.BERG, 1))
        assertEquals(SceneId.BERG, WearPickerCursor.step(worlds, SceneId.WIESE, -1))
        assertEquals(SceneId.WUESTE, WearPickerCursor.step(worlds, SceneId.WIESE, 7))
    }

    @Test
    fun `Ein Eintrag ausserhalb der Liste startet beim ersten`() {
        // Eine Welt, die nur über den Abgleich kam und hier nicht als offen gilt.
        assertEquals(SceneId.WUESTE, WearPickerCursor.step(worlds, SceneId.STADT, 1))
    }

    @Test
    fun `Eine leere Liste laesst die Wahl stehen`() {
        assertEquals(SoundSetId.ORGEL, WearPickerCursor.step(emptyList(), SoundSetId.ORGEL, 1))
    }

    @Test
    fun `Erklaert wird der erste neue Twist des Laufs`() {
        val run = listOf(Twist.PULSE, Twist.DRIFT)
        assertEquals(Twist.PULSE, WearLessons.next(run, emptySet(), diedInTrap = false))
        assertEquals(Twist.DRIFT, WearLessons.next(run, setOf("PULSE"), diedInTrap = false))
        assertNull(WearLessons.next(run, setOf("PULSE", "DRIFT"), diedInTrap = false))
    }

    @Test
    fun `Nach einem Tod in den Bomben draengelt deren Erklaerung vor`() {
        assertEquals(Twist.FAKE, WearLessons.next(listOf(Twist.PULSE), emptySet(), diedInTrap = true))
        assertEquals(Twist.PULSE, WearLessons.next(listOf(Twist.PULSE), setOf("FAKE"), diedInTrap = true))
    }

    @Test
    fun zoneOfDeathIsExplainedFirstLikeOnThePhone() {
        val run = listOf(Twist.PULSE, Twist.DRIFT, Twist.GHOST)
        fun next(explained: Set<String>, active: Set<Twist>, trap: Boolean = false) =
            WearLessons.next(run, explained, diedInTrap = trap, activeAtDeath = active)

        assertEquals(Twist.DRIFT, next(emptySet(), linkedSetOf(Twist.GHOST, Twist.DRIFT)))
        assertEquals(Twist.PULSE, next(setOf("GHOST"), setOf(Twist.GHOST)))
        assertEquals(Twist.FAKE, next(emptySet(), setOf(Twist.DRIFT, Twist.FAKE), trap = true))
        assertEquals(Twist.TEMPO, next(emptySet(), setOf(Twist.TEMPO)))
    }

    @Test
    fun `Erklaerte Twists ueberstehen Speichern und Laden`() {
        val stored = WearLessons.encode(listOf("FAKE", "CHAIN"))
        assertEquals(setOf("FAKE", "CHAIN"), WearLessons.decode(stored))
        assertEquals(emptySet<String>(), WearLessons.decode(null))
        assertEquals(emptySet<String>(), WearLessons.decode(""))
    }

    @Test
    fun `listIndex beruecksichtigt Kopfzeile und Vorzeilen und klemmt sicher`() {
        assertEquals(1, WearPickerCursor.listIndex(worlds, SceneId.WIESE, extraTop = 0))
        assertEquals(3, WearPickerCursor.listIndex(worlds, SceneId.BERG, extraTop = 0))
        assertEquals(4, WearPickerCursor.listIndex(worlds, SceneId.BERG, extraTop = 1))
        assertEquals(2, WearPickerCursor.listIndex(worlds, SceneId.STADT, extraTop = 1))
        assertEquals(2, WearPickerCursor.listIndex(worlds, SceneId.WUESTE, extraTop = -2))
    }

    @Test
    fun `Waehler duerfen nur in READY geoeffnet werden`() {
        assertTrue(WearPickerCursor.canOpenPicker(GamePhase.READY))
        assertFalse(WearPickerCursor.canOpenPicker(GamePhase.RUNNING))
        assertFalse(WearPickerCursor.canOpenPicker(GamePhase.DYING))
        assertFalse(WearPickerCursor.canOpenPicker(GamePhase.OVER))
    }

    @Test
    fun `markSettledPersistsOnlyAfterSettleAndIsIdempotent`() {
        assertEquals(emptySet<String>(), WearLessons.markSettled(null, emptySet()))
        assertEquals(setOf("PULSE"), WearLessons.markSettled(Twist.PULSE, emptySet()))
        val already = setOf("PULSE", "DRIFT")
        assertEquals(already, WearLessons.markSettled(Twist.PULSE, already))
        assertEquals(emptySet<String>(), WearLessons.markSettled(null, emptySet()))
        assertEquals(
            Twist.PULSE,
            WearLessons.next(listOf(Twist.PULSE), WearLessons.markSettled(null, emptySet()), diedInTrap = false)
        )
    }

    @Test
    fun `markSettledDoesNotConsumeLessonHiddenByNewRecord`() {
        assertNull(WearLessons.displayedLesson(Twist.PULSE, isNewRecord = true))
        assertEquals(Twist.PULSE, WearLessons.displayedLesson(Twist.PULSE, isNewRecord = false))
        assertNull(WearLessons.displayedLesson(null, isNewRecord = false))

        val afterRecord = WearLessons.markSettled(Twist.PULSE, emptySet(), isNewRecord = true)
        assertEquals(emptySet<String>(), afterRecord)
        assertEquals(
            Twist.PULSE,
            WearLessons.next(listOf(Twist.PULSE), afterRecord, diedInTrap = false)
        )
        assertEquals(
            setOf("PULSE"),
            WearLessons.markSettled(Twist.PULSE, emptySet(), isNewRecord = false)
        )
    }

    @Test
    fun `shouldPersistOnSyncTriggersOnlyWhenOverRecordIsSuperseded`() {
        assertTrue(
            WearLessons.shouldPersistOnSync(
                phase = GamePhase.OVER,
                wasNewRecord = true,
                isNewRecord = false,
                pending = Twist.PULSE
            )
        )
        assertFalse(
            WearLessons.shouldPersistOnSync(
                phase = GamePhase.DYING,
                wasNewRecord = true,
                isNewRecord = false,
                pending = Twist.PULSE
            )
        )
        assertFalse(
            WearLessons.shouldPersistOnSync(
                phase = GamePhase.RUNNING,
                wasNewRecord = true,
                isNewRecord = false,
                pending = Twist.PULSE
            )
        )
        assertFalse(
            WearLessons.shouldPersistOnSync(
                phase = GamePhase.READY,
                wasNewRecord = true,
                isNewRecord = false,
                pending = Twist.PULSE
            )
        )
        assertFalse(
            WearLessons.shouldPersistOnSync(
                phase = GamePhase.OVER,
                wasNewRecord = false,
                isNewRecord = false,
                pending = Twist.PULSE
            )
        )
        assertFalse(
            WearLessons.shouldPersistOnSync(
                phase = GamePhase.OVER,
                wasNewRecord = true,
                isNewRecord = true,
                pending = Twist.PULSE
            )
        )
        assertFalse(
            WearLessons.shouldPersistOnSync(
                phase = GamePhase.OVER,
                wasNewRecord = true,
                isNewRecord = false,
                pending = null
            )
        )
    }
}
