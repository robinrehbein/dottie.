package de.robinrehbein.punkt.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import de.robinrehbein.punkt.game.CardFrame
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.SkinId
import de.robinrehbein.punkt.game.SkinStats
import de.robinrehbein.punkt.game.SoundSetId
import de.robinrehbein.punkt.ui.data.CollectionSeen
import de.robinrehbein.punkt.ui.theme.PunktTheme
import de.robinrehbein.punkt.ui.world.OutlineColor
import java.io.File
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Die Sammlung (Plan 7.1, AP-15) headless bedient: Auswahl lässt sie
 * offen, Gesperrtes lässt sich ansehen, aber nicht wählen, Töne sind
 * auch gesperrt probehörbar, der Spot nie für Gönner, das X schließt.
 */
class CollectionOverlayTest {

    private val width = 720
    private val height = 1280
    private val density = 2f

    private var vorher: Locale = Locale.getDefault()

    @BeforeTest
    fun deutsch() {
        vorher = Locale.getDefault()
        Locale.setDefault(Locale.GERMANY)
    }

    @AfterTest
    fun zurueck() {
        Locale.setDefault(vorher)
    }

    /** Rekord 30: MINZE, LAVA, GOLD offen, SCHATTEN (Perfekt-Serie 4) zu. */
    private val stats = SkinStats(bestScore = 30, bestPerfectStreak = 0, bestDailyStreak = 0)

    private class Calls {
        val selected = mutableListOf<SkinId>()
        val scenes = mutableListOf<SceneId>()
        val sounds = mutableListOf<SoundSetId>()
        val previews = mutableListOf<SoundSetId>()
        val frames = mutableListOf<CardFrame>()
        val ads = mutableListOf<SkinId>()
        val sceneAds = mutableListOf<SceneId>()
        val soundAds = mutableListOf<SoundSetId>()
        val seen = mutableListOf<String>()
        var closed = 0
    }

    private fun scene(
        calls: Calls,
        selected: SkinId = SkinId.KLASSIK,
        newKeys: Set<String> = emptySet(),
        adOfferReady: Boolean = true,
        scenePass: SceneId? = null,
        soundPass: SoundSetId? = null,
        stats: SkinStats = this.stats,
        patronPrice: String? = null,
        fontScale: Float = 1f
    ) = ProbeScene(width, height, density, fontScale) {
        CollectionOverlay(
            stats = stats,
            selected = selected,
            onSelect = { calls.selected += it },
            selectedScene = SceneId.WIESE,
            onSelectScene = { calls.scenes += it },
            selectedSound = SoundSetId.KLASSIK,
            onSelectSound = { calls.sounds += it },
            onPreviewSound = { calls.previews += it },
            selectedCardFrame = null,
            onSelectCardFrame = { calls.frames += it },
            onClose = { calls.closed++ },
            newKeys = newKeys,
            onSeen = { calls.seen += it },
            adOfferReady = adOfferReady,
            onWatchAdFor = { calls.ads += it },
            patronPrice = patronPrice,
            scenePass = scenePass,
            onWatchAdForScene = { calls.sceneAds += it },
            soundPass = soundPass,
            onWatchAdForSound = { calls.soundAds += it }
        )
    }

    @Test
    fun eineAuswahlSchliesstDieSammlungNicht() {
        val calls = Calls()
        scene(calls).use { s ->
            s.step(0.2)
            s.tap("MINZE")
            assertEquals(listOf(SkinId.MINZE), calls.selected)
            assertEquals(0, calls.closed)
            s.tap("WELT")
            s.tap("WIESE")
            assertEquals(0, calls.closed)
        }
    }

    @Test
    fun gesperrtAnsehenJaWaehlenNeinSpotAlsKnopf() {
        val calls = Calls()
        scene(calls).use { s ->
            s.step(0.2)
            s.tap("SCHATTEN")
            assertTrue(calls.selected.isEmpty(), "gesperrter Skin wurde gewählt: ${calls.selected}")
            // Das Schaufenster zeigt ihn, darunter der Spot als Knopf.
            s.tap("HEUTE PER SPOT TESTEN")
            assertEquals(listOf(SkinId.SCHATTEN), calls.ads)
            assertEquals(0, calls.closed)
        }
    }

    @Test
    fun keinSpotFuerGoennerSkins() {
        val calls = Calls()
        // DIAMANT steht beim Öffnen im Schaufenster (gewählt ist er nicht
        // gedeckt, aber das Schaufenster zeigt die eigene Wahl).
        scene(calls, selected = SkinId.DIAMANT).use { s ->
            s.step(0.2)
            assertNull(s.find("HEUTE PER SPOT TESTEN"), "Spot-Angebot für einen Gönner-Skin: ${s.labels()}")
        }
    }

    @Test
    fun gesperrteToeneSindProbehoerbar() {
        val calls = Calls()
        scene(calls).use { s ->
            s.step(0.2)
            s.tap("TON")
            s.tap("GLOCKE")
            assertEquals(listOf(SoundSetId.GLOCKE), calls.previews)
            assertTrue(calls.sounds.isEmpty(), "gesperrtes Set wurde gewählt")
            // Offenes Set: Hörprobe und Wahl.
            s.tap("KLASSIK")
            assertEquals(SoundSetId.KLASSIK, calls.previews.last())
        }
    }

    @Test
    fun xSchliesst() {
        val calls = Calls()
        scene(calls).use { s ->
            s.step(0.2)
            s.tap("SCHLIESSEN")
            assertEquals(1, calls.closed)
        }
    }

    @Test
    fun neuIstMarkiertUndAngesehenWirdGemeldet() {
        val calls = Calls()
        val minze = CollectionSeen.key(SkinId.MINZE)
        scene(calls, newKeys = setOf(minze)).use { s ->
            s.step(0.2)
            assertTrue(s.labels().any { it == "MINZE, NEU" }, "${s.labels()}")
            s.tap("MINZE")
            assertEquals(listOf(minze), calls.seen)
        }
    }

    @Test
    fun alleKnoepfeHabenEineRolle() {
        scene(Calls()).use { s ->
            s.step(0.2)
            val roles = s.clickables()
            assertTrue(roles.size > 10, "$roles")
            roles.forEach { (label, role, _) ->
                assertTrue(role == Role.Button || role == Role.Tab, "„$label“ hat die Rolle $role")
            }
            assertEquals(5, roles.count { it.second == Role.Tab })
        }
    }

    /**
     * Absturz vom Gerät: Mit großer Systemschrift drückten Name, Bedingung
     * und Fortschritt eines gesperrten Tons den HÖRPROBE-Knopf unter seine
     * Schattenhöhe, und das Zeichnen warf. Jetzt behält der Knopf seine
     * Höhe, und die Hörprobe kommt an.
     */
    @Test
    fun hoerprobeUeberstehtGrosseSchrift() {
        val bestand = SkinStats(
            bestScore = 116,
            bestPerfectStreak = 14,
            bestDailyStreak = 1,
            totalScore = 21_000,
            runCount = 300
        )
        for (scale in listOf(1f, 1.3f, 1.5f, 2f)) {
            val calls = Calls()
            scene(calls, stats = bestand, fontScale = scale).use { s ->
                s.step(0.2)
                s.tap("TON")
                for (ton in listOf("GLOCKE", "AMBOSS")) {
                    s.tap(ton)
                    s.tap("HÖRPROBE")
                    s.step(0.2)
                }
                assertEquals(
                    listOf(SoundSetId.GLOCKE, SoundSetId.GLOCKE, SoundSetId.AMBOSS, SoundSetId.AMBOSS),
                    calls.previews,
                    "Schriftgröße $scale"
                )
            }
        }
    }

    @Test
    fun weltUndTonTagespassSindAuswaehlbarUndOhnePassPerSpotTestbar() {
        val calls = Calls()
        scene(calls).use { s ->
            s.step(0.2)
            s.tap("WELT")
            s.tap("STADT")
            assertTrue(calls.scenes.isEmpty(), "gesperrte Welt ohne Pass darf nicht gewählt werden")
            s.tap("WELT HEUTE PER SPOT TESTEN")
            assertEquals(listOf(SceneId.STADT), calls.sceneAds)

            s.tap("TON")
            s.tap("GLOCKE")
            assertTrue(calls.sounds.isEmpty(), "gesperrtes Ton-Set ohne Pass darf nicht gewählt werden")
            s.tap("TON HEUTE PER SPOT TESTEN")
            assertEquals(listOf(SoundSetId.GLOCKE), calls.soundAds)
        }

        val passCalls = Calls()
        scene(passCalls, scenePass = SceneId.STADT, soundPass = SoundSetId.GLOCKE).use { s ->
            s.step(0.2)
            s.tap("WELT")
            s.tap("STADT")
            assertEquals(listOf(SceneId.STADT), passCalls.scenes)
            assertNull(s.find("WELT HEUTE PER SPOT TESTEN"))

            s.tap("TON")
            s.tap("GLOCKE")
            assertEquals(listOf(SoundSetId.GLOCKE), passCalls.sounds)
            assertNull(s.find("TON HEUTE PER SPOT TESTEN"))
        }
    }

    @Test
    fun schaufensterUndAlleReiterLaufenUeberZeitStabil() {
        val calls = Calls()
        scene(calls).use { s ->
            s.step(1.0)
            s.tap("WELT")
            s.step(0.5)
            s.tap("TON")
            s.step(0.5)
            s.tap("RAHMEN")
            s.tap("ZINNEN")
            s.step(0.5)
            s.tap("KRONE")
            s.step(0.5)
            s.tap("DOTTIE")
            s.scroll(androidx.compose.ui.geometry.Offset(width / 2f, height * 0.8f), 10f, 5)
            s.step(0.5)
            assertTrue(s.find("DOTTIE") != null)
            assertEquals(0, calls.closed)
        }
    }

    @Test
    fun portugiesischeReiterUndTitelUeberstehenGrosseSchrift() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("pt-BR"))
            val calls = Calls()
            val newKeys = setOf(
                CollectionSeen.key(SkinId.MINZE),
                CollectionSeen.key(SceneId.WUESTE),
                CollectionSeen.key(SoundSetId.GLOCKE),
                CollectionSeen.key(CardFrame.ZINNEN)
            )
            scene(calls, newKeys = newKeys, fontScale = 1.5f).use { s ->
                s.step(0.2)
                if (shotDir != null) {
                    s.save(File(shotDir, "collection-pt-largefont.png"))
                }
                s.tap("MUNDO")
                s.tap("SOM")
                s.tap("MOLDURA")
                val closeNode = s.find("FECHAR")
                    ?: error("Schließen-Knopf fehlt in ${s.labels()}")
                assertTrue(
                    closeNode.boundsInRoot.right <= width + 1f,
                    "X-Knopf abgeschnitten: ${closeNode.boundsInRoot}"
                )
                s.tapAt(closeNode.boundsInRoot.center)
                assertEquals(1, calls.closed)
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun tonSpotKnopfBleibtBeiGrosserSchriftLesbar() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val calls = Calls()
        scene(calls, fontScale = 1.5f).use { s ->
            s.step(0.2)
            s.tap("TON")
            s.tap("GLOCKE")
            s.step(0.2)
            if (shotDir != null) {
                s.save(File(shotDir, "collection-sound-offer-largefont.png"))
            }
            s.tap("TON HEUTE PER SPOT TESTEN")
            assertEquals(listOf(SoundSetId.GLOCKE), calls.soundAds)
        }
    }

    @Test
    fun kachelReagiertSichtbarAufDruck() {
        val calls = Calls()
        scene(calls).use { s ->
            s.step(0.2)
            val tile = s.find("MINZE") ?: error("Kachel MINZE fehlt: ${s.labels()}")
            val bounds = tile.boundsInRoot
            val before = s.bitmap()
            s.press("MINZE")
            val pressed = s.bitmap()
            var changed = 0
            val x0 = bounds.left.toInt().coerceIn(0, width - 1)
            val x1 = bounds.right.toInt().coerceIn(x0 + 1, width)
            val y0 = bounds.top.toInt().coerceIn(0, height - 1)
            val y1 = bounds.bottom.toInt().coerceIn(y0 + 1, height)
            for (y in y0 until y1) {
                for (x in x0 until x1) {
                    if (before.getColor(x, y) != pressed.getColor(x, y)) changed++
                }
            }
            assertTrue(changed > 50, "Kachel MINZE zeigte keine sichtbare Druckreaktion (changed=$changed)")
            s.release()
            assertEquals(listOf(SkinId.MINZE), calls.selected)
        }
    }

    @Test
    fun gesperrterPrachtRahmenVorschauBleibtImRahmen() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val calls = Calls()
        scene(calls, fontScale = 1.5f).use { s ->
            s.step(0.2)
            s.tap("RAHMEN")
            s.tap("KRONE")
            s.step(0.2)
            val badge = s.findText("VORSCHAU") ?: s.findText("PREVIEW")
                ?: error("Vorschau-Badge fehlt")
            val frameLeft = 16f * density
            val frameRight = width - 16f * density
            assertTrue(
                badge.boundsInRoot.left >= frameLeft && badge.boundsInRoot.right <= frameRight,
                "Vorschau-Badge ragt über den Rahmen hinaus: ${badge.boundsInRoot} (bounds=$frameLeft..$frameRight)"
            )
            if (shotDir != null) {
                s.save(File(shotDir, "collection-frame-locked-largefont.png"))
            }
        }
    }

    @Test
    fun semantikFuerAuswahlNeuUndGoenner() {
        fun hasUnClearedChildText(node: SemanticsNode, expected: String): Boolean {
            if (node.config.isClearingSemantics) return false
            val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString()
            if (text != null && text.contains(expected)) return true
            return node.children.any { hasUnClearedChildText(it, expected) }
        }

        val minzeKey = CollectionSeen.key(SkinId.MINZE)
        scene(Calls(), selected = SkinId.KLASSIK, newKeys = setOf(minzeKey), patronPrice = "2,99 €").use { s ->
            s.step(0.2)
            val klassik = s.find("KLASSIK") ?: error("KLASSIK fehlt: ${s.labels()}")
            val minze = s.find("MINZE") ?: error("MINZE fehlt: ${s.labels()}")
            assertEquals(true, klassik.config.getOrNull(SemanticsProperties.Selected))
            assertEquals(false, minze.config.getOrNull(SemanticsProperties.Selected))
            assertTrue("NEU" in s.descriptions(), "NewDot-Beschreibung fehlt: ${s.descriptions()}")
            assertTrue(s.labels().any { it == "MINZE, NEU" }, "${s.labels()}")
            assertTrue(
                minze.children.any { it.config.isClearingSemantics },
                "NewBadge sollte seine Kind-Semantik löschen"
            )
            assertTrue(!hasUnClearedChildText(minze, "NEU"), "NewBadge sollte NEU nicht doppelt vorlesen")

            var foundOffer = false
            repeat(12) {
                val offer = s.clickables().firstOrNull { (label, role, _) ->
                    label.contains("2,99 €") && role == Role.Button
                }
                if (offer != null && offer.third.boundsInRoot.bottom < height - 1f) {
                    val offerBounds = offer.third.boundsInRoot
                    assertTrue(
                        offerBounds.height >= 48f * density - 1f,
                        "Gönner-Tippfläche kleiner als 48 dp: $offerBounds"
                    )
                    foundOffer = true
                    return@repeat
                }
                s.scroll(androidx.compose.ui.geometry.Offset(width / 2f, height * 0.8f), 10f, 3)
            }
            assertTrue(foundOffer, "Gönner-Angebot sollte als Knopf sichtbar sein: ${s.labels()}")
        }

        scene(Calls(), stats = stats.copy(patronOwned = true), patronPrice = "2,99 €").use { s ->
            s.step(0.2)
            var foundThankYou = false
            repeat(8) {
                if (s.findText("DANKE") != null) {
                    foundThankYou = true
                    return@repeat
                }
                s.scroll(androidx.compose.ui.geometry.Offset(width / 2f, height * 0.8f), 10f, 3)
            }
            assertTrue(foundThankYou, "Gönner-Danke-Text fehlt")
            assertTrue(
                s.clickables().none { (label, _, _) -> label.contains("DANKE") },
                "Gönner-Danke-Text sollte nicht klickbar sein: ${s.labels()}"
            )
        }

        ProbeScene(width, height, density) {
            ReadyOverlay(
                bestScore = 10,
                hint = "TIPPE IM GRÜNEN",
                dailyStreak = 0,
                goal = null,
                onDaily = {},
                onSkins = {},
                onStats = {},
                onSettings = {},
                collectionHasNew = true
            )
        }.use { s ->
            s.step(0.1)
            assertTrue("NEU" in s.descriptions(), "ReadyOverlay NewDot-Beschreibung fehlt: ${s.descriptions()}")
        }
    }

    @Test
    fun sammlungKopfPasstAufSchmalenBildschirm() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            val calls = Calls()
            ProbeScene(540, 1200, 2f, fontScale = 1.2f) {
                CollectionOverlay(
                    stats = stats,
                    selected = SkinId.KLASSIK,
                    onSelect = { calls.selected += it },
                    selectedScene = SceneId.WIESE,
                    onSelectScene = { calls.scenes += it },
                    selectedSound = SoundSetId.KLASSIK,
                    onSelectSound = { calls.sounds += it },
                    onPreviewSound = { calls.previews += it },
                    selectedCardFrame = null,
                    onSelectCardFrame = { calls.frames += it },
                    onClose = { calls.closed++ }
                )
            }.use { s ->
                s.step(0.2)
                if (shotDir != null) {
                    s.save(File(shotDir, "collection-narrow.png"))
                }
                val title = s.findText("COLLECTION") ?: error("COLLECTION fehlt in ${s.labels()}")
                val close = s.find("CLOSE") ?: error("CLOSE fehlt in ${s.labels()}")
                assertTrue(title.boundsInRoot.left >= 0f, "COLLECTION links abgeschnitten: ${title.boundsInRoot}")
                assertTrue(
                    title.boundsInRoot.right <= close.boundsInRoot.left,
                    "COLLECTION kollidiert mit CLOSE: title=${title.boundsInRoot}, close=${close.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun sammlungReiterSchilderUndGoennerBleibenBeiDoppelterSchriftImRahmen() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.FRENCH)
            val sampleStats = SkinStats(bestScore = 15, bestPerfectStreak = 0, bestDailyStreak = 0, runCount = 20)
            val newKeys = setOf(CollectionSeen.key(SkinId.MINZE), CollectionSeen.key(SceneId.WUESTE))
            ProbeScene(540, 1160, 2f, fontScale = 2.0f) {
                PunktTheme {
                    CollectionOverlay(
                        stats = sampleStats,
                        selected = SkinId.KLASSIK,
                        onSelect = {},
                        selectedScene = SceneId.WIESE,
                        onSelectScene = {},
                        selectedSound = SoundSetId.KLASSIK,
                        onSelectSound = {},
                        onPreviewSound = {},
                        selectedCardFrame = null,
                        onSelectCardFrame = {},
                        onClose = {},
                        newKeys = newKeys,
                        patronPrice = "2,99 €"
                    )
                }
            }.use { s ->
                s.step(0.2)
                if (shotDir != null) {
                    s.save(File(shotDir, "collection-2x-narrow-fr.png"))
                }
                val tab = s.find("DOTTIE") ?: error("DOTTIE-Reiter fehlt in ${s.labels()}")
                val label = s.findText("DOTTIE") ?: error("DOTTIE-Text fehlt in ${s.labels()}")
                val count = s.findText("3/77") ?: error("Zähler '3/77' fehlt in ${s.labels()}")
                assertTrue(
                    tab.boundsInRoot.height <= 53f * 2f,
                    "Tab zu hoch bei 2× fontScale: ${tab.boundsInRoot}"
                )
                assertTrue(
                    label.boundsInRoot.top >= tab.boundsInRoot.top - 1f,
                    "Tab-Label ragt oben heraus: label=${label.boundsInRoot}, tab=${tab.boundsInRoot}"
                )
                assertTrue(
                    count.boundsInRoot.bottom <= tab.boundsInRoot.bottom + 1f,
                    "Tab-Zähler ragt unten heraus: count=${count.boundsInRoot}, tab=${tab.boundsInRoot}"
                )
                val menthe = s.find("MENTHE") ?: error("MENTHE-Kachel fehlt in ${s.labels()}")
                val gapX = (menthe.boundsInRoot.right + 2f).toInt()
                val badgeY = (menthe.boundsInRoot.top + 10f).toInt()
                assertEquals(
                    OutlineColor.toArgb(),
                    s.bitmap().getColor(gapX, badgeY),
                    "NOUVEAU-Schild ragt über den rechten Kachelrand hinaus bei ($gapX, $badgeY)"
                )

                s.tap("MONDE")
                s.step(0.2)
                s.tap("VILLE")
                s.step(0.2)
                if (shotDir != null) {
                    s.save(File(shotDir, "collection-locked-2x-narrow-fr.png"))
                }
                val preview = s.findText("APERÇU") ?: error("Vorschau-Label fehlt in ${s.labels()}")
                val showcaseName = s.findText("VILLE") ?: error("Showcase-Name 'VILLE' fehlt in ${s.labels()}")
                assertTrue(
                    preview.boundsInRoot.height < 28f * 2f,
                    "Showcase-Vorschau-Label zu hoch bei 2× fontScale: ${preview.boundsInRoot}"
                )
                assertTrue(
                    showcaseName.boundsInRoot.height < 32f * 2f,
                    "Showcase-Name 'VILLE' zu hoch bei 2× fontScale: ${showcaseName.boundsInRoot}"
                )
            }

            ProbeScene(540, 720, 2f, fontScale = 2.0f) {
                PunktTheme {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(24.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .background(OutlineColor)
                            .padding(vertical = 24.dp)
                    ) {
                        NewWorldsBanner(listOf(SceneId.WUESTE, SceneId.MEER)) {}
                        NewBadge()
                        PatronOffer(
                            owned = false,
                            price = "2,99 €",
                            adsAlreadyRemoved = false,
                            onPatron = {}
                        )
                    }
                }
            }.use { s ->
                s.step(0.1)
                if (shotDir != null) {
                    s.save(File(shotDir, "collection-badges-patron-2x-narrow-fr.png"))
                }
                val bannerText = s.findText("NOUVEAUX MONDES") ?: error("NewWorldsBanner fehlt in ${s.labels()}")
                val badgeText = s.findText("NOUVEAU") ?: error("NewBadge fehlt in ${s.labels()}")
                val patronText = s.findText("PACK MÉCÈNE") ?: error("PatronOffer fehlt in ${s.labels()}")
                assertTrue(
                    bannerText.boundsInRoot.height < 30f * 2f,
                    "NewWorldsBanner zu hoch bei 2× fontScale: ${bannerText.boundsInRoot}"
                )
                assertTrue(
                    badgeText.boundsInRoot.height < 22f * 2f,
                    "NewBadge zu hoch bei 2× fontScale: ${badgeText.boundsInRoot}"
                )
                assertTrue(
                    patronText.boundsInRoot.height < 56f * 2f,
                    "PatronOffer zu hoch bei 2× fontScale: ${patronText.boundsInRoot}"
                )
                assertTrue(
                    patronText.boundsInRoot.left >= 0f && patronText.boundsInRoot.right <= 540f,
                    "PatronOffer außerhalb: ${patronText.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun gewaehlterTagespassZeigtAusgewaehltUndTagespassHinweis() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMAN)
            val lockedStats = SkinStats(bestScore = 0, bestPerfectStreak = 0, bestDailyStreak = 0)
            ProbeScene(1080, 1920, 3f, fontScale = 1.0f) {
                PunktTheme {
                    CollectionOverlay(
                        stats = lockedStats,
                        selected = SkinId.GALAXIE,
                        onSelect = {},
                        selectedScene = SceneId.WIESE,
                        onSelectScene = {},
                        selectedSound = SoundSetId.KLASSIK,
                        onSelectSound = {},
                        onPreviewSound = {},
                        selectedCardFrame = null,
                        onSelectCardFrame = {},
                        onClose = {},
                        skinPass = SkinId.GALAXIE
                    )
                }
            }.use { s ->
                s.step(0.2)
                if (shotDir != null) {
                    s.save(File(shotDir, "collection-daypass-de.png"))
                }
                val statusNode = s.findText("AUSGEWÄHLT")
                    ?: error("Day-Pass-Status für GALAXIE fehlt in ${s.labels()}")
                val fullText = statusNode.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)
                    ?.joinToString().orEmpty()
                assertTrue(
                    "AUSGEWÄHLT" in fullText && "HEUTE FREI" in fullText,
                    "Erwartet AUSGEWÄHLT + HEUTE FREI, bekommen: '$fullText'"
                )
            }

            Locale.setDefault(Locale.forLanguageTag("pt-BR"))
            ProbeScene(640, 1280, 2f, fontScale = 1.35f) {
                PunktTheme {
                    CollectionOverlay(
                        stats = lockedStats,
                        selected = SkinId.KLASSIK,
                        onSelect = {},
                        selectedScene = SceneId.STADT,
                        onSelectScene = {},
                        selectedSound = SoundSetId.GLOCKE,
                        onSelectSound = {},
                        onPreviewSound = {},
                        selectedCardFrame = null,
                        onSelectCardFrame = {},
                        onClose = {},
                        initialTab = CollectionTab.WELT,
                        scenePass = SceneId.STADT,
                        soundPass = SoundSetId.GLOCKE
                    )
                }
            }.use { s ->
                s.step(0.2)
                if (shotDir != null) {
                    s.save(File(shotDir, "collection-daypass-pt-320.png"))
                }
                val sceneStatus = s.findText("SELECIONADO")
                    ?: error("Day-Pass-Status für STADT fehlt in ${s.labels()}")
                val sceneText = sceneStatus.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)
                    ?.joinToString().orEmpty()
                assertTrue(
                    "SELECIONADO" in sceneText && "PASSE DE MUNDO ATIVO HOJE" in sceneText,
                    "Erwartet SELECIONADO + PASSE DE MUNDO ATIVO HOJE, bekommen: '$sceneText'"
                )
                assertTrue(
                    sceneStatus.boundsInRoot.left >= 0f && sceneStatus.boundsInRoot.right <= 640f,
                    "Welt-Tagespass-Status ragt über Bildrand: ${sceneStatus.boundsInRoot}"
                )

                s.tap("SOM")
                s.step(0.2)
                val soundStatus = s.findText("SELECIONADO")
                    ?: error("Day-Pass-Status für GLOCKE fehlt in ${s.labels()}")
                val soundText = soundStatus.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)
                    ?.joinToString().orEmpty()
                assertTrue(
                    "SELECIONADO" in soundText && "PASSE DE SOM ATIVO HOJE" in soundText,
                    "Erwartet SELECIONADO + PASSE DE SOM ATIVO HOJE, bekommen: '$soundText'"
                )
                assertTrue(
                    soundStatus.boundsInRoot.left >= 0f && soundStatus.boundsInRoot.right <= 640f,
                    "Ton-Tagespass-Status ragt über Bildrand: ${soundStatus.boundsInRoot}"
                )
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }
}
