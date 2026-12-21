package de.robinrehbein.punkt.ui.platform

import androidx.compose.runtime.Composable

/**
 * Hält den Bildschirm während aktiver Läufe wach.
 */
@Composable
expect fun PlatformKeepScreenOnEffect(keepOn: Boolean)

/**
 * Reagiert auf das Pausieren und Fortsetzen der App (z. B. Anruf oder
 * Hintergrundwechsel), damit Audio pausiert und unterbrochene Läufe sauber
 * auf READY zurückgesetzt werden können.
 */
@Composable
expect fun PlatformPauseEffect(onPause: () -> Unit, onResume: () -> Unit = {})
