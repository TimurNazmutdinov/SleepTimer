package com.example.sleeptimer

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/** Гасит экран как кнопка питания (отпечаток после этого работает). События не читает. */
class LockService : AccessibilityService() {
    companion object {
        @Volatile private var instance: LockService? = null
        fun isOn() = instance != null
        fun lock() { instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) }
    }

    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: android.content.Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) { }
    override fun onInterrupt() { }
}
