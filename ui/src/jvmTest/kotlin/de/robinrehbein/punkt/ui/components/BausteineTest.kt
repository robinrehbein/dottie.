package de.robinrehbein.punkt.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import de.robinrehbein.punkt.game.BevelPaint
import de.robinrehbein.punkt.ui.screens.ProbeScene
import de.robinrehbein.punkt.ui.theme.PunktTheme
import de.robinrehbein.punkt.ui.world.PanelSand
import de.robinrehbein.punkt.ui.world.TextDark
import de.robinrehbein.punkt.ui.world.toArgbLong
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Die Bedien-Bausteine aus Plan 7.1/7.2 headless gedrückt: Tick über
 * [LocalPressFeedback], Einsinken um den Pixelschatten, Schalter und X.
 *
 * Mit SHOTS_DIR schreibt der Test zusätzlich `bausteine.png` und
 * `bausteine-gedrueckt.png` dorthin.
 */
class BausteineTest {

    private val density = 2f
    private fun dp(v: Float) = v * density

    private class Zaehler : PressFeedback {
        var ticks = 0
        override fun tap() {
            ticks++
        }
    }

    private var now = 0L
    private fun ImageComposeScene.frame(): Image {
        now += 16_000_000L
        return render(now)
    }

    private fun ImageComposeScene.press(x: Float, y: Float) {
        sendPointerEvent(PointerEventType.Press, Offset(x, y))
        frame()
        frame()
    }

    private fun ImageComposeScene.release(x: Float, y: Float) {
        sendPointerEvent(PointerEventType.Release, Offset(x, y))
        frame()
        frame()
    }

    private fun ImageComposeScene.tapAt(x: Float, y: Float) {
        press(x, y)
        release(x, y)
    }

    private fun Image.pixel(x: Float, y: Float): Int =
        Bitmap.makeFromImage(this).getColor(x.toInt(), y.toInt())

    // Aufbau: Knopf oben links bei (0,0) 120×40 dp + 4 dp Schatten,
    // X-Knopf bei (0,60) 48 dp, Schalterzeile bei (0,120) 244 dp breit.
    private fun scene(
        zaehler: Zaehler,
        clicks: IntArray,
        switch: () -> Boolean,
        onSwitch: (Boolean) -> Unit,
        enabled: Boolean = true
    ) = ImageComposeScene(width = 600, height = 420, density = Density(density)) {
        CompositionLocalProvider(LocalPressFeedback provides zaehler) {
            Box(Modifier.fillMaxSize().background(Color(0xFF4EC0CA))) {
                PixelButton(
                    text = "MENÜ",
                    onClick = { clicks[0]++ },
                    backgroundColor = PanelSand,
                    borderColor = TextDark,
                    textColor = TextDark,
                    width = 120.dp,
                    height = 40.dp,
                    borderWidth = 3.dp,
                    enabled = enabled
                )
                OverlayCloseButton(
                    onClose = { clicks[1]++ },
                    modifier = Modifier.padding(top = 60.dp),
                    contentDescription = "SCHLIESSEN"
                )
                PixelSwitchRow(
                    label = "TON",
                    checked = switch(),
                    icon = PixelIcon.SPEAKER_ON,
                    onCheckedChange = onSwitch,
                    modifier = Modifier.padding(top = 120.dp)
                )
            }
        }
    }

    @Test
    fun knopfTicktSinktEinUndKlickt() {
        val zaehler = Zaehler()
        val clicks = IntArray(2)
        scene(zaehler, clicks, { false }, {}).use { s ->
            val vorher = s.frame()
            // Oben links am Rand: ungedrückt dunkler Rand, gedrückt
            // (4 dp eingesunken) liegt dort der Hintergrund.
            val probeX = dp(1.5f)
            val probeY = dp(1.5f)
            val randFarbe = vorher.pixel(probeX, probeY)
            // Die Schattenecke unten rechts: ungedrückt Schatten, gedrückt Knopf.
            val schattenX = dp(122f)
            val schattenY = dp(42f)
            val schatten = vorher.pixel(schattenX, schattenY)

            s.press(dp(60f), dp(20f))
            val gedrueckt = s.frame()
            assertNotEquals(randFarbe, gedrueckt.pixel(probeX, probeY), "Knopf sinkt nicht ein")
            assertNotEquals(schatten, gedrueckt.pixel(schattenX, schattenY), "Schatten bleibt beim Drücken")
            assertEquals(0, zaehler.ticks, "Tick erst beim Loslassen")

            s.release(dp(60f), dp(20f))
            assertEquals(1, clicks[0])
            assertEquals(1, zaehler.ticks)
            assertEquals(randFarbe, s.frame().pixel(probeX, probeY), "Knopf kommt nicht zurück")
        }
    }

    @Test
    fun knopfflaecheHatBevelKante() {
        // MENÜ: 120 × 40 dp, 3 dp Rand, bei Dichte 2 also 6 px Rand und
        // 3 px Kante (UI_BEVEL_EDGE 1,5 dp). Oben und unten liegt das
        // schmale Band (2 dp innen vom Rand), links und rechts in der
        // Mitte das breite (direkt am Rand).
        val licht = Color(BevelPaint.light(PanelSand.toArgbLong())).toArgb()
        val schatten = Color(BevelPaint.dark(PanelSand.toArgbLong())).toArgb()
        val flaeche = PanelSand.toArgb()
        val oben = Offset(dp(60f), 7f)
        val links = Offset(7f, dp(18f))
        val unten = Offset(dp(60f), dp(40f) - 8f)
        val rechts = Offset(dp(120f) - 8f, dp(18f))
        val mitte = Offset(dp(30f), dp(20f))
        scene(Zaehler(), IntArray(2), { false }, {}).use { s ->
            val bild = s.frame()
            assertEquals(licht, bild.pixel(oben.x, oben.y), "Oberkante nicht hell")
            assertEquals(licht, bild.pixel(links.x, links.y), "linke Kante nicht hell")
            assertEquals(schatten, bild.pixel(unten.x, unten.y), "Unterkante nicht dunkel")
            assertEquals(schatten, bild.pixel(rechts.x, rechts.y), "rechte Kante nicht dunkel")
            assertEquals(flaeche, bild.pixel(mitte.x, mitte.y), "Fläche nicht Sand")

            // Gedrückt: um den Schatten (4 dp) versetzt, Licht umgekehrt.
            s.press(dp(60f), dp(20f))
            val gedrueckt = s.frame()
            val p = dp(4f)
            assertEquals(schatten, gedrueckt.pixel(oben.x + p, oben.y + p), "gedrückt: Oberkante nicht dunkel")
            assertEquals(schatten, gedrueckt.pixel(links.x + p, links.y + p), "gedrückt: linke Kante nicht dunkel")
            assertEquals(licht, gedrueckt.pixel(unten.x + p, unten.y + p), "gedrückt: Unterkante nicht hell")
            assertEquals(licht, gedrueckt.pixel(rechts.x + p, rechts.y + p), "gedrückt: rechte Kante nicht hell")
            s.release(dp(60f), dp(20f))
        }
    }

    @Test
    fun gesperrterKnopfTicktNicht() {
        val zaehler = Zaehler()
        val clicks = IntArray(2)
        scene(zaehler, clicks, { false }, {}, enabled = false).use { s ->
            val vorher = s.frame().pixel(dp(1.5f), dp(1.5f))
            s.press(dp(60f), dp(20f))
            assertEquals(vorher, s.frame().pixel(dp(1.5f), dp(1.5f)), "gesperrt sinkt nicht ein")
            s.release(dp(60f), dp(20f))
            assertEquals(0, clicks[0])
            assertEquals(0, zaehler.ticks)
        }
    }

    @Test
    fun schliessenUndSchalterTicken() {
        val zaehler = Zaehler()
        val clicks = IntArray(2)
        var an by mutableStateOf(false)
        scene(zaehler, clicks, { an }, { an = it }).use { s ->
            s.frame()
            s.tapAt(dp(24f), dp(84f))
            assertEquals(1, clicks[1])
            assertEquals(1, zaehler.ticks)

            // Schalter rechts in der Zeile (12 dp Innenabstand, 52 dp breit,
            // Zeile 48 dp hoch): aus = Knebel links dunkel.
            val mitteY = dp(120f + 24f)
            val links = Offset(dp(244f - 12f - 52f + 12f), mitteY)
            val rechts = Offset(dp(244f - 12f - 12f), mitteY)
            val ausBild = s.frame()
            val linksAus = ausBild.pixel(links.x, links.y)
            val rechtsAus = ausBild.pixel(rechts.x, rechts.y)

            // Auf die Beschriftung tippen: die ganze Zeile schaltet.
            s.tapAt(dp(80f), mitteY)
            assertEquals(true, an)
            assertEquals(2, zaehler.ticks)
            val anBild = s.frame()
            assertNotEquals(linksAus, anBild.pixel(links.x, links.y), "Knebel links bleibt")
            assertNotEquals(rechtsAus, anBild.pixel(rechts.x, rechts.y), "Knebel rechts fehlt")

            s.tapAt(dp(80f), mitteY)
            assertEquals(false, an)
            assertEquals(3, zaehler.ticks)
        }
    }

    @Test
    fun schalterZeileKehrtKanteBeimDrueckenUm() {
        val zaehler = Zaehler()
        val clicks = IntArray(2)
        var an by mutableStateOf(false)
        val licht = Color(BevelPaint.light(PanelSand.toArgbLong())).toArgb()
        val schatten = Color(BevelPaint.dark(PanelSand.toArgbLong())).toArgb()
        // Schalterzeile bei y = 120 dp, Höhe 48 dp, Rand 3 dp, Kante 1,5 dp.
        val probeX = dp(120f)
        val obenY = dp(120f + 3f + 0.75f)
        val untenY = dp(120f + 48f - 3f - 0.75f)
        scene(zaehler, clicks, { an }, { an = it }).use { s ->
            val ruhend = s.frame()
            assertEquals(licht, ruhend.pixel(probeX, obenY), "Oberkante ungedrückt nicht hell")
            assertEquals(schatten, ruhend.pixel(probeX, untenY), "Unterkante ungedrückt nicht dunkel")

            s.press(dp(120f), dp(120f + 24f))
            val gedrueckt = s.frame()
            assertEquals(schatten, gedrueckt.pixel(probeX, obenY), "Oberkante gedrückt nicht dunkel")
            assertEquals(licht, gedrueckt.pixel(probeX, untenY), "Unterkante gedrückt nicht hell")

            s.release(dp(120f), dp(120f + 24f))
            val losgelassen = s.frame()
            assertEquals(true, an)
            assertEquals(licht, losgelassen.pixel(probeX, obenY), "Oberkante nach Loslassen nicht hell")
            assertEquals(schatten, losgelassen.pixel(probeX, untenY), "Unterkante nach Loslassen nicht dunkel")
        }
    }

    @Test
    fun eckKnopfKehrtKanteBeimDrueckenUm() {
        val zaehler = Zaehler()
        val clicks = IntArray(2)
        val licht = SandBevelLight.toArgb()
        val schatten = SandBevelDark.toArgb()
        // OverlayCloseButton bei (0, 60 dp), 48 × 48 dp, Rand 3 dp, Kante 1,5 dp, Schatten 4 dp.
        val probeX = dp(24f)
        val obenY = dp(60f + 3f + 0.75f)
        val untenY = dp(60f + 48f - 3f - 0.75f)
        scene(zaehler, clicks, { false }, {}).use { s ->
            val ruhend = s.frame()
            assertEquals(licht, ruhend.pixel(probeX, obenY), "Eckknopf oben ungedrückt nicht hell")
            assertEquals(schatten, ruhend.pixel(probeX, untenY), "Eckknopf unten ungedrückt nicht dunkel")

            s.press(dp(24f), dp(84f))
            val gedrueckt = s.frame()
            val p = dp(4f)
            assertEquals(schatten, gedrueckt.pixel(probeX + p, obenY + p), "Eckknopf oben gedrückt nicht dunkel")
            assertEquals(licht, gedrueckt.pixel(probeX + p, untenY + p), "Eckknopf unten gedrückt nicht hell")

            s.release(dp(24f), dp(84f))
            val losgelassen = s.frame()
            assertEquals(1, clicks[1])
            assertEquals(licht, losgelassen.pixel(probeX, obenY), "Eckknopf oben nach Loslassen nicht hell")
            assertEquals(schatten, losgelassen.pixel(probeX, untenY), "Eckknopf unten nach Loslassen nicht dunkel")
        }
    }

    /** Werkzeug, kein Prüfstein: Bilder der Bausteine, nur mit SHOTS_DIR. */
    @Test
    fun bilder() {
        val dir = System.getenv("SHOTS_DIR") ?: return
        File(dir).mkdirs()
        val d = 2.625f
        fun bild(name: String, gedrueckt: Boolean) {
            ImageComposeScene(width = 1080, height = 1100, density = Density(d)) {
                Column(
                    Modifier.fillMaxSize().background(Color(0xFF4EC0CA)).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PixelButton(
                            "MENÜ", {}, backgroundColor = PanelSand, borderColor = TextDark,
                            textColor = TextDark, width = 120.dp, height = 44.dp, borderWidth = 3.dp
                        )
                        PixelButton(
                            "TEILEN", {}, backgroundColor = Color(0xFFFFD847), borderColor = TextDark,
                            textColor = TextDark, width = 120.dp, height = 44.dp, borderWidth = 3.dp
                        )
                        PixelIconButton(
                            PixelIcon.SLIDERS, "Einstellungen", {}, backgroundColor = PanelSand,
                            borderColor = TextDark, shadow = 4.dp
                        )
                    }
                    OverlayCloseButton(onClose = {}, contentDescription = "SCHLIESSEN")
                    PixelSwitchRow("TON", true, PixelIcon.SPEAKER_ON, {})
                    PixelSwitchRow("ERINNERUNG", false, PixelIcon.BELL_OFF, {})
                    PixelButton(
                        "HILFE", {}, backgroundColor = PanelSand, borderColor = TextDark,
                        textColor = TextDark, width = 244.dp, height = 48.dp, borderWidth = 3.dp
                    )
                }
            }.use { s ->
                var t = 0L
                s.render(t)
                if (gedrueckt) {
                    // Gehalten wird MENÜ, oben links in der ersten Zeile.
                    s.sendPointerEvent(PointerEventType.Press, Offset((24 + 60) * d, (24 + 22) * d))
                    t += 16_000_000L
                    s.render(t)
                }
                t += 16_000_000L
                val data = s.render(t).encodeToData(EncodedImageFormat.PNG)!!
                File(dir, name).writeBytes(data.bytes)
                println("-> $name")
            }
        }
        bild("bausteine.png", gedrueckt = false)
        bild("bausteine-gedrueckt.png", gedrueckt = true)
    }

    @Test
    fun winzigeKnoepfeRendernOhneAbsturz() {
        ImageComposeScene(width = 100, height = 100, density = Density(density)) {
            Column {
                PixelButton(
                    text = "A",
                    onClick = {},
                    width = 0.dp,
                    height = 0.dp,
                    borderWidth = 4.dp,
                    shadow = 4.dp
                )
                PixelButton(
                    text = "B",
                    onClick = {},
                    width = 2.dp,
                    height = 2.dp,
                    borderWidth = 4.dp,
                    shadow = 0.dp
                )
                PixelIconButton(
                    icon = PixelIcon.SLIDERS,
                    contentDescription = "Winzig",
                    onClick = {},
                    buttonSize = 2.dp,
                    borderWidth = 4.dp,
                    highlightColor = Color.White
                )
            }
        }.use { s ->
            s.frame()
        }
    }

    @Test
    fun schmaleKnoepfeBeiGrosserSchriftBleibenImRahmen() {
        val shotDir = System.getenv("SHOTS_DIR")?.let(::File)?.also { it.mkdirs() }
        val d = 2f
        val shadowPx = PIXEL_SHADOW.value * d
        val cases = listOf(
            Triple("TESTAR MUNDO HOJE (ANÚNCIO)", 218.dp, 40.dp),
            Triple("PROBAR SONIDO HOY (ANUNCIO)", 218.dp, 36.dp),
            Triple("NÃO, OBRIGADO", 140.dp, 48.dp),
            Triple("OK, D'ACCORD !", 160.dp, 52.dp)
        )
        ProbeScene(width = 520, height = 560, density = d, fontScale = 1.5f) {
            PunktTheme {
                Column(
                    modifier = Modifier.fillMaxSize().background(Color(0xFF4EC0CA)).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    cases.forEach { (label, w, h) ->
                        PixelButton(
                            text = label,
                            onClick = {},
                            backgroundColor = PanelSand,
                            borderColor = TextDark,
                            textColor = TextDark,
                            width = w,
                            height = h,
                            borderWidth = 3.dp
                        )
                    }
                }
            }
        }.use { s ->
            s.step(0.05)
            if (shotDir != null) {
                s.save(File(shotDir, "pixel-buttons-narrow-largefont.png"))
            }
            cases.forEach { (label, _, h) ->
                val expectedPrefix = label.take(10)
                val button = s.find(expectedPrefix) ?: error("Button fehlt: $label in ${s.labels()}")
                val textNode = s.findText(expectedPrefix) ?: error("Text fehlt: $label")
                val btnFaceRight = button.boundsInRoot.right - shadowPx
                val btnFaceBottom = button.boundsInRoot.bottom - shadowPx
                val tb = textNode.boundsInRoot
                assertTrue(
                    tb.left >= button.boundsInRoot.left && tb.right <= btnFaceRight + 1f,
                    "'$label' horizontal außerhalb: text=$tb, button=${button.boundsInRoot}, faceRight=$btnFaceRight"
                )
                assertTrue(
                    tb.top >= button.boundsInRoot.top && tb.bottom <= btnFaceBottom + 1f,
                    "'$label' vertikal außerhalb: text=$tb, button=${button.boundsInRoot}, faceBottom=$btnFaceBottom"
                )
                if (h <= 44.dp) {
                    assertTrue(
                        tb.height < 24f * d,
                        "Kompakter Knopf '$label' unerwartet mehrzeilig: $tb"
                    )
                }
                if (label == "OK, D'ACCORD !") {
                    val actual = textNode.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: ""
                    assertTrue(actual.contains("\u00A0!"), "NBSP vor '!' fehlt: '$actual'")
                }
            }
        }
    }
}
