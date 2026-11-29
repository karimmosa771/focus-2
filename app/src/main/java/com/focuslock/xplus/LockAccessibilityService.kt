package com.focuslock.xplus

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

/** وقت المذاكرة (حسب الكمبيوتر): أي تطبيق مش مسموح = رجوع للشاشة الرئيسية. */
class LockAccessibilityService : AccessibilityService() {
    private var lastToast = 0L

    override fun onServiceConnected() { Prefs.init(this) }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e == null || e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        Prefs.init(this)
        if (!Prefs.lockActive) return
        val pkg = e.packageName?.toString() ?: return
        if (isAllowed(pkg)) return
        performGlobalAction(GLOBAL_ACTION_HOME)
        val now = System.currentTimeMillis()
        if (now - lastToast > 3000) {
            lastToast = now
            Toast.makeText(this, "🔒 وقت مذاكرة — التطبيق ده مقفول", Toast.LENGTH_SHORT).show()
        }
    }

    private fun isAllowed(pkg: String): Boolean {
        if (pkg == packageName || pkg == "android" || pkg == "com.android.systemui") return true
        if (pkg.contains("inputmethod") || pkg.contains("keyboard")) return true
        if (Prefs.allowed.contains(pkg)) return true
        val pm = packageManager
        val home = pm.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        val dial = pm.resolveActivity(Intent(Intent.ACTION_DIAL), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        return pkg == home || pkg == dial
    }

    override fun onInterrupt() {}
}
