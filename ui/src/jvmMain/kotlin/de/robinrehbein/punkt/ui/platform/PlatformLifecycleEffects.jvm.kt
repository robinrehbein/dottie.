package de.robinrehbein.punkt.ui.platform

import androidx.compose.runtime.Composable

@Composable
actual fun PlatformKeepScreenOnEffect(keepOn: Boolean) = Unit

@Composable
actual fun PlatformPauseEffect(onPause: () -> Unit, onResume: () -> Unit) = Unit
