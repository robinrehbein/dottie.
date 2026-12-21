package de.robinrehbein.punkt.ui.platform

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

@Composable
actual fun PlatformSystemBarsEffect(
    lightIcons: Boolean,
    lightNavigationIcons: Boolean
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(view, lightIcons, lightNavigationIcons) {
            val window = view.context.findActivity()?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !lightIcons
                controller.isAppearanceLightNavigationBars = !lightNavigationIcons
            }
            onDispose {}
        }
    }
}

internal fun Context.findActivity(): Activity? {
    var current: Context? = this
    var steps = 0
    while (current is ContextWrapper && current !is Activity && steps++ < MAX_CONTEXT_UNWRAP_DEPTH) {
        val next = current.baseContext
        if (next == null || next === current) return null
        current = next
    }
    return current as? Activity
}

private const val MAX_CONTEXT_UNWRAP_DEPTH = 32
