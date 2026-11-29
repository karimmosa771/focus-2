package com.focuslock.xplus

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor

/**
 * "ثقب أسود": بيوجّه كل نت التطبيقات الأخرى لـ TUN محدش بيقرا منه = النت مقطوع.
 * تطبيقنا نفسه مستثنى عشان يفضل متصل بالكمبيوتر ويعرف امتى يفك الحظر.
 */
class BlockVpnService : VpnService() {
    companion object {
        @Volatile var running = false
    }

    private var pfd: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") {
            stopVpn(); stopSelf(); return START_NOT_STICKY
        }
        startVpn()
        return START_STICKY
    }

    private fun startVpn() {
        if (pfd != null) return
        try {
            val b = Builder()
                .setSession("FocusLock")
                .addAddress("10.255.0.2", 32)
                .addAddress("fd00:1::2", 128)
                .addRoute("0.0.0.0", 0)
                .addRoute("::", 0)
                .setMtu(1500)
            try { b.addDisallowedApplication(packageName) } catch (_: Exception) {}
            pfd = b.establish()
            running = pfd != null
        } catch (_: Exception) {
            running = false
        }
    }

    private fun stopVpn() {
        try { pfd?.close() } catch (_: Exception) {}
        pfd = null
        running = false
    }

    override fun onRevoke() { stopVpn(); super.onRevoke() }
    override fun onDestroy() { stopVpn(); super.onDestroy() }
}
