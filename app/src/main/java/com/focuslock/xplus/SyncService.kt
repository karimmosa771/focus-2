package com.focuslock.xplus

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.net.VpnService
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SyncService : Service() {

    companion object {
        const val OFFLINE_RELEASE_MS = Long.MAX_VALUE
        const val RETRY_PC_EVERY_MS = 60_000L
    }

    @Volatile private var running = false
    private var worker: Thread? = null
    private var lastOkAt = System.currentTimeMillis()
    private var lastPcTryAt = 0L
    private var lastText = ""

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        createChannels()
    }

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        val n = buildNotif("جاري التشغيل...")
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
        if (!running) {
            running = true
            worker = Thread { loop() }.apply { isDaemon = true; start() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        worker?.interrupt()
        super.onDestroy()
    }

    private fun loop() {
        while (running) {
            try {
                tick()
            } catch (e: SecurityException) {
                setText("🔑 كود الـ PIN غلط — اربط تاني")
            } catch (e: Exception) {
            }
            try { adhanCheck() } catch (_: Exception) {}
            try { Thread.sleep(5000) } catch (_: InterruptedException) { break }
        }
    }

    private fun tick() {
        val total = wifiBytes()
        if (total >= 0) {
            val last = Prefs.lastTotal
            val delta = when {
                last < 0 -> 0L
                total < last -> total
                else -> total - last
            }
            Prefs.usedBytes = Prefs.usedBytes + delta
            Prefs.lastTotal = total
        }

        val pcBound = Prefs.pcConnected
        if (!pcBound) {
            setText("🟢 مستقل — بحسب استهلاكي")
            applyLocalState()
            return
        }

        val now = System.currentTimeMillis()
        if (now - lastPcTryAt < RETRY_PC_EVERY_MS && lastOkAt > 0) {
            applyLocalState()
            return
        }
        lastPcTryAt = now

        try {
            val st = Api.call("/api/status")
            val q = st.optJSONObject("quota")
            if (q != null) {
                val month = q.optString("month")
                val pcUsed = q.optLong("used_bytes")
                if (Prefs.month != month || pcUsed + 1_000_000L < Prefs.lastPcUsed) {
                    Prefs.usedBytes = 0L
                }
                Prefs.month = month
                Prefs.lastPcUsed = pcUsed
            }

            try {
                Api.call("/api/phone_quota", JSONObject()
                    .put("device_name", Build.MODEL ?: "Android")
                    .put("used_bytes", Prefs.usedBytes)
                    .put("quota_bytes", 0)
                    .put("wifi_ssid", ""))
            } catch (_: Exception) {}

            val phase = st.optJSONObject("study")?.optString("phase")
            if (phase != null) {
                Prefs.lockActive = (phase == "study")
            }

            val blockedFromPc = q?.optBoolean("blocked") ?: false
            val localBlocked = Prefs.vpnRequested
            val finalBlocked = blockedFromPc || localBlocked
            setVpn(finalBlocked && (!Prefs.onlyWifi || onWifi()))

            val tm = st.optJSONObject("prayer")?.optJSONObject("timings")
            if (tm != null) Prefs.timings = tm.toString()

            lastOkAt = System.currentTimeMillis()
            setText("🟢 متصل بالكمبيوتر")
        } catch (e: SecurityException) {
            setText("🔑 كود الـ PIN غلط — اربط تاني")
            applyLocalState()
        } catch (e: Exception) {
            setText("🟡 الكمبيوتر مش متاح — مستقل")
            applyLocalState()
        }
    }

    private fun applyLocalState() {
        setVpn(Prefs.vpnRequested && (!Prefs.onlyWifi || onWifi()))
    }

    private fun wifiBytes(): Long {
        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        if (rx < 0 || tx < 0) return -1
        val mrx = TrafficStats.getMobileRxBytes().coerceAtLeast(0)
        val mtx = TrafficStats.getMobileTxBytes().coerceAtLeast(0)
        return (rx + tx - mrx - mtx).coerceAtLeast(0)
    }

    @Suppress("DEPRECATION")
    private fun onWifi
