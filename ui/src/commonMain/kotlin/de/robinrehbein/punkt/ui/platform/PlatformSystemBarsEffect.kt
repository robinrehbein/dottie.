package de.robinrehbein.punkt.ui.platform

import androidx.compose.runtime.Composable

/**
 * Schaltet die Farbe der Status- und Navigationsleisten-Symbole passend zum Hintergrund:
 * - [lightIcons] = `true` fuer dunkle Statusleisten-Hintergruende (Overlays,
 *   dunkle Himmel, WELTRAUM); `false` fuer helle Himmel.
 * - [lightNavigationIcons] = `true` fuer dunkle Navigationsleisten-Hintergruende
 *   (Overlays, dunkle Boeden im Lauf); `false` fuer helle Boeden oder die
 *   helle Sand-/Gold-Leiste in READY/OVER.
 *
 * Auf Android ueber `WindowCompat.getInsetsController`; iOS und JVM
 * (headless Screenshots/Tests) sind ein No-Op.
 */
@Composable
expect fun PlatformSystemBarsEffect(
    lightIcons: Boolean,
    lightNavigationIcons: Boolean = lightIcons
)
