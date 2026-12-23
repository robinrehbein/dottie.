package de.robinrehbein.punkt.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf

@Composable
actual fun PlatformKeepScreenOnEffect(keepOn: Boolean) = Unit

/**
 * Die Desktop-JVM kennt keinen App-Lebenszyklus. Headless-Tests stellen
 * über [LocalJvmLifecycle] einen bereit und lösen ihn von Hand aus — sonst
 * wäre der Weg durch den Hintergrund nur am Gerät prüfbar.
 */
internal class JvmLifecycle {
    var pause: () -> Unit = {}
    var resume: () -> Unit = {}
}

internal val LocalJvmLifecycle = staticCompositionLocalOf<JvmLifecycle?> { null }

@Composable
actual fun PlatformPauseEffect(onPause: () -> Unit, onResume: () -> Unit) {
    val lifecycle = LocalJvmLifecycle.current ?: return
    SideEffect {
        lifecycle.pause = onPause
        lifecycle.resume = onResume
    }
}
