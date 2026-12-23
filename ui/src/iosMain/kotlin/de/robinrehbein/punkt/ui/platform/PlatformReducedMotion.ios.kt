package de.robinrehbein.punkt.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled

@Composable
actual fun rememberReducedMotionQuery(): () -> Boolean = remember { { UIAccessibilityIsReduceMotionEnabled() } }
