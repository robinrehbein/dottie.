package de.robinrehbein.punkt.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationWillResignActiveNotification

@Composable
actual fun PlatformKeepScreenOnEffect(keepOn: Boolean) {
    DisposableEffect(keepOn) {
        UIApplication.sharedApplication.idleTimerDisabled = keepOn
        onDispose {
            if (keepOn) {
                UIApplication.sharedApplication.idleTimerDisabled = false
            }
        }
    }
}

@Composable
actual fun PlatformPauseEffect(onPause: () -> Unit, onResume: () -> Unit) {
    val currentOnPause by rememberUpdatedState(onPause)
    val currentOnResume by rememberUpdatedState(onResume)
    DisposableEffect(Unit) {
        val center = NSNotificationCenter.defaultCenter
        val pauseObserver = center.addObserverForName(
            name = UIApplicationWillResignActiveNotification,
            `object` = null,
            queue = NSOperationQueue.mainQueue
        ) { _ ->
            currentOnPause()
        }
        val resumeObserver = center.addObserverForName(
            name = UIApplicationDidBecomeActiveNotification,
            `object` = null,
            queue = NSOperationQueue.mainQueue
        ) { _ ->
            currentOnResume()
        }
        onDispose {
            center.removeObserver(pauseObserver)
            center.removeObserver(resumeObserver)
        }
    }
}
