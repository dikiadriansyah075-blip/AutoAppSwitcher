package com.autoappswitcher

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/**
 * Service aksesibilitas yang aktif atas izin pengguna. Dipakai agar aplikasi
 * diizinkan sistem membuka aplikasi lain dari background (pembatasan Android 10+).
 * Tidak membaca isi layar.
 */
class AutoSwitchAccessibilityService : AccessibilityService() {
    companion object {
        @Volatile var instance: AutoSwitchAccessibilityService? = null
    }

    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onDestroy() { instance = null; super.onDestroy() }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
