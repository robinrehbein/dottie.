package de.robinrehbein.punkt.ui.platform

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * „Animationen entfernen“ in den Bedienungshilfen setzt die Dauer-Skala auf
 * 0. Eine eigene Abfrage dafür gibt es auf Android nicht.
 */
@Composable
actual fun rememberReducedMotionQuery(): () -> Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    }
}
