package de.robinrehbein.punkt.ui.platform

import androidx.compose.runtime.Composable

/**
 * Schaltet die Farbe der Statusleisten-Symbole passend zum Hintergrund:
 * - [lightIcons] = `true` fuer dunkle Overlays (Sammlung, Statistik,
 *   Einstellungen, Hilfe, Daily-Karte), WELTRAUM oder Nachthimmel.
 * - [lightIcons] = `false` fuer helle Tageshimmel.
 *
 * Auf Android ueber `WindowCompat.getInsetsController`; iOS und JVM
 * (headless Screenshots/Tests) sind ein No-Op.
 */
@Composable
expect fun PlatformSystemBarsEffect(lightIcons: Boolean)
