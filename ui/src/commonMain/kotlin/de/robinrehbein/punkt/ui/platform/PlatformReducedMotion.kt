package de.robinrehbein.punkt.ui.platform

import androidx.compose.runtime.Composable

/**
 * Will der Spieler laut System weniger Bewegung? Android: Animationen in
 * den Bedienungshilfen aus. iOS: „Bewegung reduzieren“.
 *
 * Geliefert wird eine Abfrage statt eines Werts: Umgestellt wird in den
 * Systemeinstellungen, also während die App im Hintergrund liegt. Der
 * Spielbildschirm fragt beim Aufbau und bei jeder Rückkehr.
 */
@Composable
expect fun rememberReducedMotionQuery(): () -> Boolean
