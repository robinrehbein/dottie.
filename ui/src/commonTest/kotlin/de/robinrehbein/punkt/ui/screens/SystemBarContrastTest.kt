package de.robinrehbein.punkt.ui.screens

import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SystemBarContrastTest {

    private fun contrastRatio(l1: Float, l2: Float): Float {
        val hi = maxOf(l1, l2)
        val lo = minOf(l1, l2)
        return (hi + 0.05f) / (lo + 0.05f)
    }

    @Test
    fun statusBarPicksHighestContrastAcrossAllScenesAndStages() {
        for (scene in SceneId.entries) {
            for (stage in 0..6) {
                val score = stage * 5
                val sky = ScenePaint.skyFor(scene, score)
                val lum = relativeLuminance(sky)
                val lightIcons = statusBarNeedsLightIcons(scene, score, darkOverlayOpen = false)
                val chosenContrast = if (lightIcons) contrastRatio(1f, lum) else contrastRatio(lum, 0f)
                val otherContrast = if (lightIcons) contrastRatio(lum, 0f) else contrastRatio(1f, lum)
                assertTrue(
                    chosenContrast >= otherContrast,
                    "Expected higher contrast for $scene stage $stage (lum=$lum, light=$lightIcons)"
                )
                assertTrue(
                    chosenContrast >= 4.58f,
                    "Expected WCAG contrast >= 4.58 for $scene stage $stage, got $chosenContrast (lum=$lum)"
                )
                assertTrue(statusBarNeedsLightIcons(scene, score, darkOverlayOpen = true))
            }
        }
    }

    @Test
    fun previouslyInvertedSkyStagesNowMatchLuminance() {
        assertTrue(statusBarNeedsLightIcons(SceneId.WIESE, score = 10, darkOverlayOpen = false))
        assertFalse(statusBarNeedsLightIcons(SceneId.WIESE, score = 20, darkOverlayOpen = false))
        assertTrue(statusBarNeedsLightIcons(SceneId.MEER, score = 10, darkOverlayOpen = false))
        assertFalse(statusBarNeedsLightIcons(SceneId.MEER, score = 20, darkOverlayOpen = false))
        assertTrue(statusBarNeedsLightIcons(SceneId.BERG, score = 15, darkOverlayOpen = false))
        assertFalse(statusBarNeedsLightIcons(SceneId.BERG, score = 20, darkOverlayOpen = false))
        assertTrue(statusBarNeedsLightIcons(SceneId.STADT, score = 10, darkOverlayOpen = false))
        assertFalse(statusBarNeedsLightIcons(SceneId.STADT, score = 20, darkOverlayOpen = false))
        for (stage in 0..6) {
            assertTrue(statusBarNeedsLightIcons(SceneId.WELTRAUM, score = stage * 5, darkOverlayOpen = false))
        }
    }

    @Test
    fun navigationBarContrastCoversOverlaysBarsAndAllGrounds() {
        for (scene in SceneId.entries) {
            for (phase in GamePhase.entries) {
                assertTrue(
                    navigationBarNeedsLightIcons(scene, score = 0, phase = phase, darkOverlayOpen = true),
                    "Dark overlay must always request light nav icons ($scene, $phase)"
                )
            }
            assertFalse(navigationBarNeedsLightIcons(scene, score = 0, phase = GamePhase.READY, darkOverlayOpen = false))
            assertFalse(navigationBarNeedsLightIcons(scene, score = 30, phase = GamePhase.OVER, darkOverlayOpen = false))
            for (stage in 0..6) {
                val score = stage * 5
                val surface = navigationBarSurfaceArgb(scene, score)
                val lum = relativeLuminance(surface)
                for (phase in listOf(GamePhase.RUNNING, GamePhase.DYING)) {
                    val lightNav = navigationBarNeedsLightIcons(scene, score, phase, darkOverlayOpen = false)
                    val chosenContrast = if (lightNav) contrastRatio(1f, lum) else contrastRatio(lum, 0f)
                    assertTrue(
                        chosenContrast >= 4.58f,
                        "Expected nav WCAG contrast >= 4.58 for $scene stage $stage $phase, got $chosenContrast"
                    )
                    when (scene) {
                        SceneId.MEER, SceneId.STADT, SceneId.WELTRAUM,
                        SceneId.VULKAN, SceneId.TIEFSEE, SceneId.FABRIK -> assertTrue(
                            lightNav,
                            "Expected light nav icons for $scene stage $stage $phase"
                        )
                        SceneId.WIESE, SceneId.WUESTE, SceneId.BERG,
                        SceneId.KIRSCHBLUETE, SceneId.POLARLICHT -> assertFalse(
                            lightNav,
                            "Expected dark nav icons for $scene stage $stage $phase"
                        )
                    }
                }
            }
        }
        assertEquals(0.0f, relativeLuminance(0xFF000000L), 1e-6f)
        assertEquals(1.0f, relativeLuminance(0xFFFFFFFFL), 1e-6f)
    }

    @Test
    fun `unter der Abdunklung des Game-Overs sind die Statussymbole hell`() {
        for (scene in SceneId.entries) for (stage in 0..6) {
            val dimmed = underGameOverScrim(ScenePaint.of(scene).sky[stage])
            assertEquals(
                needsLightSystemIcons(dimmed),
                statusBarNeedsLightIcons(scene, score = stage * 5, darkOverlayOpen = false, scrimmed = true),
                "$scene $stage"
            )
        }
        // Der helle Taghimmel braucht dunkle Symbole, abgedunkelt helle.
        assertFalse(statusBarNeedsLightIcons(SceneId.WIESE, score = 0, darkOverlayOpen = false))
        assertTrue(statusBarNeedsLightIcons(SceneId.WIESE, score = 0, darkOverlayOpen = false, scrimmed = true))
    }
}
