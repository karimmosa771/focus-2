package com.focuslock.xplus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Prefs.init(c)
        if (Prefs.host.isNotEmpty() && Prefs.pin.isNotEmpty()) {
            try { c.startForegroundService(Intent(c, SyncService::class.java)) } catch (_: Exception) {}
        }
    }
}
