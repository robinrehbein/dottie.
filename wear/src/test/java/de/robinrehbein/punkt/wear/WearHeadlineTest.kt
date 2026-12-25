package de.robinrehbein.punkt.wear

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import de.robinrehbein.punkt.game.DayCycle
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import org.junit.Assert.assertTrue
import org.junit.Test

/** Dieselbe Zusage wie HeadlineContrastTest am Telefon, für die Uhr. */
class WearHeadlineTest {

    private fun contrast(a: Color, b: Color): Float {
        val la = a.luminance()
        val lb = b.luminance()
        return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
    }

    private fun assertReadable(name: String, background: Color) {
        val best = maxOf(contrast(WearHeadlineOrange, background), contrast(WearHeadlineOutline, background))
        assertTrue("$name: $best", best >= 3f)
    }

    @Test
    fun `die orange Zeile hebt sich von jedem Himmel und jeder Wolke ab`() {
        for (scene in SceneId.entries) for (stage in 0..6) {
            assertReadable("$scene Himmel $stage", Color(ScenePaint.of(scene).sky[stage]))
            DayCycle.cloud(scene, stage)?.let {
                assertReadable("$scene Wolke $stage", Color(it))
                assertReadable("$scene Wolkenkante $stage", Color(DayCycle.cloudLight(scene, stage)))
            }
        }
        // Auch vor den Tönen zwischen zwei Stufen: Grau durchläuft jede Helligkeit.
        for (v in 0..255) assertReadable("Grau $v", Color(v, v, v))
        assertTrue(contrast(WearHeadlineOrange, WearHeadlineOutline) >= 4.5f)
    }
}
