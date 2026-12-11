package com.smartprocopy.app

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Opt-in accessibility integration. Android only exposes text from windows
 * that permit accessibility inspection. No text is collected or transmitted.
 */
class ScreenTextAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Screen text selection / X-Ray is not implemented in this starter build.
    }
    override fun onInterrupt() = Unit
}
