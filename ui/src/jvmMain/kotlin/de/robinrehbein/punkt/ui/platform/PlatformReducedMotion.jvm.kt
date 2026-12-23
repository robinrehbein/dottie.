package de.robinrehbein.punkt.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/** Der Desktop kennt die Einstellung nicht; Tests reichen hier ihre Antwort herein. */
internal val LocalJvmReducedMotion = staticCompositionLocalOf<() -> Boolean> { { false } }

@Composable
actual fun rememberReducedMotionQuery(): () -> Boolean = LocalJvmReducedMotion.current
