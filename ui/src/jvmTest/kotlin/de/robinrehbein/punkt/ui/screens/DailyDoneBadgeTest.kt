package de.robinrehbein.punkt.ui.screens

import de.robinrehbein.punkt.game.FrameTone
import de.robinrehbein.punkt.game.SoundSetId
import de.robinrehbein.punkt.ui.data.DeviceCalendar
import de.robinrehbein.punkt.ui.data.FakeKeyValueStore
import de.robinrehbein.punkt.ui.data.GameStore
import de.robinrehbein.punkt.ui.data.fixedCalendarForTools
import de.robinrehbein.punkt.ui.platform.GameFeedback
import de.robinrehbein.punkt.ui.platform.GameSounds
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Der DAILY-Taster zeigt, ob der heutige Lauf noch offen ist: rotes
 * Abzeichen, solange ja; golden mit Haken, sobald er gespielt ist. Auch
 * nach Mitternacht und nach einem Abgleich, ohne den Bildschirm zu
 * verlassen.
 */
class DailyDoneBadgeTest {

    private class NoSounds : GameSounds {
        override var muted = false
        override var soundSet = SoundSetId.KLASSIK
        override fun start() {}
        override fun hit(score: Int) {}
        override fun perfect(streak: Int) {}
        override fun chain() {}
        override fun unlock() {}
        override fun death() {}
        override fun thud() {}
        override fun newRecord() {}
        override fun preview(set: SoundSetId) {}
        override fun release() {}
    }

    private class NoFeedback : GameFeedback {
        override fun score() {}
        override fun perfect() {}
        override fun unlock() {}
        override fun death() {}
        override fun thud() {}
        override fun newRecord() {}
    }

    private fun startScreen(store: GameStore, block: (ProbeScene) -> Unit) {
        val vorherLocale = Locale.getDefault()
        val vorherUhr = fixedCalendarForTools
        Locale.setDefault(Locale.GERMANY)
        fixedCalendarForTools = TODAY
        try {
            ProbeScene(720, 1280, 2f) {
                GameScreen(store, NoSounds(), NoFeedback())
            }.use { scene ->
                scene.step(0.4)
                block(scene)
            }
        } finally {
            fixedCalendarForTools = vorherUhr
            Locale.setDefault(vorherLocale)
        }
    }

    private fun storeWithDailyOn(vararg days: Long): GameStore {
        val store = GameStore(FakeKeyValueStore())
        days.forEach { store.submitDailyRun(it, 1) }
        return store
    }

    /** Wie viele Pixel der Farbe [argb] im DAILY-Taster liegen. */
    private fun ProbeScene.pixelsInDaily(argb: Long): Int {
        val bounds = checkNotNull(find("DAILY")) { "kein DAILY-Taster: ${labels()}" }.boundsInRoot
        val bild = bitmap()
        var n = 0
        for (x in bounds.left.toInt() until bounds.right.toInt()) {
            for (y in bounds.top.toInt() until bounds.bottom.toInt()) {
                if (bild.getColor(x, y) == argb.toInt()) n++
            }
        }
        return n
    }

    private fun assertOpen(scene: ProbeScene) {
        assertTrue(DONE !in scene.descriptions(), "noch offen: ${scene.descriptions()}")
        assertTrue(scene.pixelsInDaily(RED) > 100, "das Abzeichen ist rot")
        assertEquals(0, scene.pixelsInDaily(GOLD), "nichts Goldenes, solange der Lauf offen ist")
    }

    private fun assertDone(scene: ProbeScene) {
        assertTrue(DONE in scene.descriptions(), "erledigt wird vorgelesen: ${scene.descriptions()}")
        assertTrue(scene.pixelsInDaily(GOLD) > 100, "das Abzeichen ist golden")
        assertEquals(0, scene.pixelsInDaily(RED), "nicht mehr rot")
    }

    @Test
    fun offenerTageslaufBleibtRot() =
        startScreen(storeWithDailyOn(TODAY.epochDay - 1)) { scene ->
            assertOpen(scene)
            assertTrue("SERIE: 1 TAG" in scene.descriptions())
        }

    @Test
    fun gespielterTageslaufIstGoldenMitHaken() =
        startScreen(storeWithDailyOn(TODAY.epochDay - 1, TODAY.epochDay)) { scene ->
            assertDone(scene)
            assertTrue("SERIE: 2 TAGE" in scene.descriptions(), "${scene.descriptions()}")
        }

    @Test
    fun ohneJedenTageslaufStehtKeinAbzeichenDa() =
        startScreen(GameStore(FakeKeyValueStore())) { scene ->
            assertTrue(DONE !in scene.descriptions())
            assertEquals(0, scene.pixelsInDaily(RED))
            assertEquals(0, scene.pixelsInDaily(GOLD))
        }

    @Test
    fun nachMitternachtIstDerTageslaufWiederOffen() =
        startScreen(storeWithDailyOn(TODAY.epochDay)) { scene ->
            assertDone(scene)
            fixedCalendarForTools = TODAY.copy(epochDay = TODAY.epochDay + 1)
            scene.jumpSeconds(65.0)
            scene.step(0.2)
            assertOpen(scene)
        }

    @Test
    fun abgleichMitDemTageslaufDerUhrFaerbtGolden() {
        val store = storeWithDailyOn(TODAY.epochDay - 1)
        startScreen(store) { scene ->
            assertOpen(scene)
            store.applySync(
                store.syncState().copy(dailyDay = TODAY.epochDay, dailyBest = 3, dailyStreak = 2)
            )
            scene.step(0.2)
            assertDone(scene)
        }
    }

    private companion object {
        const val DONE = "DAILY HEUTE GESPIELT"
        val RED = 0xFFE53935
        val GOLD = FrameTone.GOLD.argb
        val TODAY = DeviceCalendar(epochDay = 20_300L, hour = 12, month = 8, year = 2025)
    }
}
