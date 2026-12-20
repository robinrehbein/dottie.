package de.robinrehbein.punkt.ui.screens

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OverlayTitleSizeTest {

    @Test
    fun standardPhoneKeepsLegacyCappedSize() {
        val normal = overlayTitleSize(maxWidth = 360.dp, text = "EINSTELLUNGEN", fontScale = 1.0f)
        assertEquals(32.sp, normal)

        val largeFont = overlayTitleSize(maxWidth = 360.dp, text = "ESTADÍSTICAS", fontScale = 1.5f)
        assertTrue(abs(largeFont.value - (32f * 1.2f / 1.5f)) < 0.01f, "Expected ~25.6sp, got $largeFont")
    }

    @Test
    fun narrowViewportShrinksLongSingleWordsOnly() {
        val maxCappedSp = 32f * 1.2f / 1.3f
        val de = overlayTitleSize(maxWidth = 270.dp, text = "EINSTELLUNGEN", fontScale = 1.3f)
        val pt = overlayTitleSize(maxWidth = 270.dp, text = "CONFIGURAÇÕES", fontScale = 1.3f)
        assertTrue(de.value < maxCappedSp, "Expected EINSTELLUNGEN to shrink below $maxCappedSp, got $de")
        assertTrue(pt.value < maxCappedSp, "Expected CONFIGURAÇÕES to shrink below $maxCappedSp, got $pt")
        assertTrue(abs(de.value - pt.value) < 0.01f)

        val help = overlayTitleSize(maxWidth = 270.dp, text = "SO GEHT STOPP", fontScale = 1.3f)
        val stats = overlayTitleSize(maxWidth = 270.dp, text = "STATS", fontScale = 1.3f)
        assertTrue(abs(help.value - maxCappedSp) < 0.01f, "Multi-word title should keep capped size: $help")
        assertTrue(abs(stats.value - maxCappedSp) < 0.01f, "Short title should keep capped size: $stats")
    }

    @Test
    fun invalidFontScaleFallsBackSafely() {
        val zero = overlayTitleSize(maxWidth = 360.dp, text = "STATS", fontScale = 0f)
        val nan = overlayTitleSize(maxWidth = 360.dp, text = "STATS", fontScale = Float.NaN)
        assertEquals(32.sp, zero)
        assertEquals(32.sp, nan)
    }
}
