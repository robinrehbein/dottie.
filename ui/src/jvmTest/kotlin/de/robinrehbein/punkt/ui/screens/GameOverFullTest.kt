package de.robinrehbein.punkt.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import de.robinrehbein.punkt.game.DeathCause
import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.Goal
import de.robinrehbein.punkt.game.GoalAxis
import de.robinrehbein.punkt.game.Mission
import de.robinrehbein.punkt.game.MissionType
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SoundSetId
import de.robinrehbein.punkt.game.TimingGame
import de.robinrehbein.punkt.game.Twist
import de.robinrehbein.punkt.ui.data.DeviceCalendar
import de.robinrehbein.punkt.ui.data.FakeKeyValueStore
import de.robinrehbein.punkt.ui.data.GameStore
import de.robinrehbein.punkt.ui.data.RunUnlock
import de.robinrehbein.punkt.ui.data.fixedCalendarForTools
import de.robinrehbein.punkt.ui.platform.GameFeedback
import de.robinrehbein.punkt.ui.platform.GameSounds
import de.robinrehbein.punkt.ui.theme.PunktTheme
import java.io.File
import java.util.Locale
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Das Game-Over mit jeder Zeile, die es kennt, auf einmal: Es darf auf
 * kleinen Bildschirmen nichts verlieren, und „NOCHMAL“ steht immer im
 * Bild. Mit SHOTS_DIR entstehen dabei Bilder (SHOTS_DIR/gameover-voll).
 */
class GameOverFullTest {

    /** Sprache, „NOCHMAL“, Zieltext und die Freischalt-Zeilen. */
    private data class Sprache(
        val tag: String,
        val retry: String,
        val goal: String,
        val feiern: List<String>
    )

    private val sprachen = listOf(
        Sprache("en", "TAP = RETRY", "GOLD 23/50", listOf("NEW DAILY BEST!", "NEW WORLD: DESERT", "NEW SKIN: BASKETBALL  +1")),
        Sprache("de", "TIPPEN = NOCHMAL", "GOLD 23/50", listOf("NEUER TAGESREKORD!", "NEUE WELT: WÜSTE", "NEUER SKIN: BASKETBALL  +1")),
        Sprache("es", "TOCA = REINTENTAR", "ORO 23/50", listOf("¡NUEVO RÉCORD DEL DÍA!", "NUEVO MUNDO: DESIERTO", "NUEVA SKIN: BALONCESTO  +1")),
        Sprache("pt-BR", "TOQUE = TENTAR DE NOVO", "OURO 23/50", listOf("NOVO RECORDE DO DIA!", "NOVO MUNDO: DESERTO", "NOVA SKIN: BASQUETE  +1")),
        Sprache("fr", "TOUCHER = REJOUER", "OR 23/50", listOf("NOUVEAU RECORD DU JOUR\u00A0!", "NOUVEAU MONDE\u00A0: DÉSERT", "NOUVEAU SKIN\u00A0: BASKET  +1"))
    )

    @Composable
    private fun VollesGameOver() = PunktTheme {
        Box(Modifier.fillMaxSize().background(Color(0xFF4EC0CA))) {
            GameOverOverlay(
                score = 26,
                bestScore = 45,
                isNewRecord = false,
                taunt = "L'ÉCHAUFFEMENT NE COMPTE PAS.",
                daily = true,
                dailyBest = 26,
                dailyStreak = 12,
                skinUnlocked = false,
                newMedal = true,
                newTwist = Twist.TEMPO,
                goal = Goal(skin = SkinId.GOLD, scene = null, axis = GoalAxis.BEST_SCORE, current = 23, target = 50),
                onShare = {},
                onMenu = {},
                newDailyBest = true,
                unlocks = listOf(
                    RunUnlock.Scene(SceneId.WUESTE),
                    RunUnlock.Skin(SkinId.BASKETBALL),
                    RunUnlock.Sound(SoundSetId.TROMMEL)
                ),
                cause = { DeathCauseSmall(DeathCause.LATE, margin = "0,03 S") },
                extras = {
                    GameOverRewardLines(
                        missionsDone = listOf(
                            Mission(MissionType.BLIND_HITS, 3),
                            Mission(MissionType.POINTS_TODAY, 30),
                            Mission(MissionType.PERFECT_STREAK, 3)
                        ),
                        allDone = true,
                        jokerEarned = true,
                        jokerUsed = true
                    )
                },
                removeAdsNudge = { RemoveAdsNudgeBanner(NUDGE, "X", onClick = {}, onDismiss = {}) }
            )
        }
    }

    private fun jedeSprache(w: Int, h: Int, fontScale: Float, block: ProbeScene.(Sprache) -> Unit) {
        val shotDir = System.getenv("SHOTS_DIR")?.let { File(it, "gameover-voll") }
        val vorher = Locale.getDefault()
        try {
            for (sprache in sprachen) {
                Locale.setDefault(Locale.forLanguageTag(sprache.tag))
                ProbeScene(w, h, DENSITY, fontScale) { VollesGameOver() }.use { s ->
                    s.step(1.0)
                    if (shotDir != null) s.save(File(shotDir, "${sprache.tag}-${w}x$h-$fontScale.png"))
                    s.block(sprache)
                }
            }
        } finally {
            Locale.setDefault(vorher)
        }
    }

    @Test
    fun jedeZeileAufEinmalPasstAuf720x1280() = jedeSprache(720, 1280, 1f) { sprache ->
        val nudge = findText(NUDGE)!!.boundsInRoot
        val retry = assertNotNull(findText(sprache.retry), "${sprache.tag}: NOCHMAL fehlt").boundsInRoot
        val goal = assertNotNull(findText(sprache.goal), "${sprache.tag}: Ziel fehlt").boundsInRoot
        var oben = 0f
        for (zeile in sprache.feiern) {
            val b = assertNotNull(findText(zeile), "${sprache.tag}: „$zeile“ fehlt").boundsInRoot
            assertTrue(b.left >= 0f && b.right <= width && b.top >= oben, "${sprache.tag} „$zeile“: $b")
            assertTrue(b.height < 30f * DENSITY, "${sprache.tag} „$zeile“ umgebrochen: $b")
            oben = b.bottom
        }
        // Das Ziel ist die letzte Zeile vor dem Balken: Ist sie samt Balken
        // über „NOCHMAL“, ist nichts hinausgerollt (Bounds sind beschnitten).
        assertTrue(goal.height > 8f * DENSITY && goal.top > oben, "${sprache.tag}: Ziel abgeschnitten: $goal")
        assertTrue(goal.bottom <= retry.top, "${sprache.tag}: Ziel unter NOCHMAL: $goal, $retry")
        // Der Balken selbst hat keine Semantik, also am Bild: Unter seiner
        // Füllung muss noch sein unterer Rand stehen, sonst ist er angeschnitten.
        val bild = bitmap()
        val spalte = (goal.bottom.toInt() until retry.top.toInt()).map { bild.getColor(width / 2, it) }
        val fuellung = spalte.indexOfLast { it == GOAL_TRACK || it == GOAL_FILL }
        assertTrue(fuellung >= 0, "${sprache.tag}: Ziel-Balken fehlt")
        assertTrue(OUTLINE in spalte.drop(fuellung), "${sprache.tag}: Ziel-Balken angeschnitten")
        assertTrue(retry.bottom <= nudge.top, "${sprache.tag}: NOCHMAL $retry unter dem Hinweis $nudge")
    }

    @Test
    fun nochmalBleibtAuchNochKleinerImBild() {
        for ((w, h, fontScale) in listOf(Triple(640, 1136, 1f), Triple(540, 1080, 1.5f), Triple(720, 1280, 2f))) {
            jedeSprache(w, h, fontScale) { sprache ->
                val nudge = findText(NUDGE.substringBefore(" "))!!.boundsInRoot
                val retry = findText(sprache.retry)!!.boundsInRoot
                assertTrue(
                    retry.height > 12f * DENSITY && retry.bottom <= nudge.top,
                    "${sprache.tag} ${w}x$h@$fontScale: $retry über $nudge"
                )
            }
        }
    }

    @Test
    fun derLaufNenntSeineFundeUndEinTapStartetNeu() {
        val store = GameStore(FakeKeyValueStore().apply { edit { putInt("run_count_timing", 99) } })
        val game = TimingGame(Random(SEED))
        val vorher = Locale.getDefault()
        Locale.setDefault(Locale.GERMANY)
        try {
            ProbeScene(720, 1280, DENSITY) {
                GameScreen(store, NoSounds, NoFeedback, game = game, runSeed = SEED)
            }.use { s ->
                s.step(0.3)
                game.start()
                var frames = 0
                while (game.phase != GamePhase.OVER && frames++ < 1_000) s.step(0.016)
                s.step(0.6)
                assertNotNull(s.findText("NEUE WELT: WÜSTE"))
                assertNotNull(s.findText("NEUER SKIN: TIGER"))
                assertEquals(null, s.findText("NEUER SKIN FREIGESCHALTET"), "der Name ersetzt die Zeile ohne Namen")
                s.tapAt(s.findText("NEUE WELT: WÜSTE")!!.boundsInRoot.center)
                assertEquals(GamePhase.RUNNING, game.phase, "ein Tap, auch auf die neuen Zeilen")
            }
        } finally {
            Locale.setDefault(vorher)
        }
    }

    @Test
    fun derBessereZweiteDailyLaufWirdGefeiertAberNichtNebenDemRekord() {
        val vorher = Locale.getDefault()
        val uhr = fixedCalendarForTools
        Locale.setDefault(Locale.GERMANY)
        fixedCalendarForTools = HEUTE
        try {
            // Rekord schon höher (Feier), Rekord gleich mit überboten (keine),
            // erste Daily des Tages (keine).
            for ((rekord, letzterTag, erwartet) in listOf(
                Triple(40, HEUTE.epochDay, true),
                Triple(0, HEUTE.epochDay, false),
                Triple(40, HEUTE.epochDay - 1, false)
            )) {
                val store = GameStore(FakeKeyValueStore().apply { edit { putInt("best_score_timing", rekord) } })
                store.markDailyIntroSeen()
                store.submitDailyRun(letzterTag, 0)
                val game = TimingGame(Random(SEED))
                ProbeScene(720, 1280, DENSITY) {
                    GameScreen(store, NoSounds, NoFeedback, game = game, runSeed = SEED)
                }.use { s ->
                    s.step(0.3)
                    s.tap("DAILY")
                    s.step(0.3)
                    var frames = 0
                    while (!game.isInZone && frames++ < 1_000) s.step(0.016)
                    s.tapAt(Offset(360f, 640f))
                    while (game.phase != GamePhase.OVER && frames++ < 2_000) s.step(0.016)
                    assertTrue(game.score > 0)
                    s.step(0.1)
                    val zeile = s.findText("NEUER TAGESREKORD!")
                    assertEquals(erwartet, zeile != null, "Rekord $rekord, letzte Daily $letzterTag")
                }
            }
        } finally {
            fixedCalendarForTools = uhr
            Locale.setDefault(vorher)
        }
    }

    private object NoSounds : GameSounds {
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

    private object NoFeedback : GameFeedback {
        override fun score() {}
        override fun perfect() {}
        override fun unlock() {}
        override fun death() {}
        override fun thud() {}
        override fun newRecord() {}
    }

    private companion object {
        const val SEED = 42L
        const val GOAL_TRACK = 0xFFD3C87E.toInt()
        const val GOAL_FILL = 0xFFFFD847.toInt()
        const val OUTLINE = 0xFF543847.toInt()
        val HEUTE = DeviceCalendar(epochDay = 20_300L, hour = 12, month = 8, year = 2025)
        const val DENSITY = 2f
        const val NUDGE = "WERBUNG ENTFERNEN — 2,99 €"
    }
}
