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

/**
 * خدمة المزامنة والحساب:
 *  - بتحسب استهلاك الواي فاي محليًا (شغالة دايمًا حتى لو الكمبيوتر مش موجود)
 *  - لو الكمبيوتر مربوط (Prefs.host مش فاضي): بتاخد أوامره وتبعتله الاستهلاك
 *  - لو الكمبيوتر مش مربوط أو مش متاح: الهاتف يشتغل مستقل بالكامل
 *  - بتطبق: قطع النت (VPN) + قفل التطبيقات (Accessibility) + إشعار الأذان
 *  - مفيش فك حظر تلقائي لما الكمبيوتر يفصل — الهاتف يفضل شغال مستقل
 */
class SyncService : Service() {

    companion object {
        // لا نفك الحظر تلقائيًا أبدًا. الهاتف يفضل شغال مستقل.
        const val OFFLINE_RELEASE_MS = Long.MAX_VALUE
        const val RETRY_PC_EVERY_MS = 60_000L  // نحاول نتصل بالكمبيوتر كل دقيقة لو مربوط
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
        // ملاحظة: مش بنفك القفل ولا الحظر عند تدمير الخدمة،
        // لأن ده معناه إن النظام يقدر يفك الحظر لوحده. الحالة بتتحفظ في Prefs.
        super.onDestroy()
    }

    private fun loop() {
        while (running) {
            try {
                tick()
            } catch (e: SecurityException) {
                setText("🔑 كود الـ PIN غلط — اربط تاني")
            } catch (e: Exception) {
                // أي خطأ في الكمبيوتر مش بيوقف الحساب المحلي
            }
            try { adhanCheck() } catch (_: Exception) {}
            try { Thread.sleep(5000) } catch (_: InterruptedException) { break }
        }
    }

    private fun tick() {
        // ============ 1) الحساب المحلي (شغال دايمًا) ============
        val total = wifiBytes()
        if (total >= 0) {
            val last = Prefs.lastTotal
            val delta = when {
                last < 0 -> 0L
                total < last -> total          // الموبايل اتعمله ريستارت
                else -> total - last
            }
            Prefs.usedBytes = Prefs.usedBytes + delta
            Prefs.lastTotal = total
        }

        // ============ 2) الاتصال بالكمبيوتر (اختياري) ============
        val pcBound = Prefs.host.isNotEmpty() && Prefs.pin.isNotEmpty()
        if (!pcBound) {
            // الهاتف مستقل — نطبق الحالة المحلية وخلاص
            setText("🟢 مستقل — بحسب استهلاكي")
            applyLocalState()
            return
        }

        // لو مربوط، نحاول نتصل بالكمبيوتر كل دقيقة على الأقل
        val now = System.currentTimeMillis()
        if (now - lastPcTryAt < RETRY_PC_EVERY_MS && lastOkAt > 0) {
            // لسه محاولناش قريب، نطبق الحالة المحلية ونكمل
            applyLocalState()
            return
        }
        lastPcTryAt = now

        try {
            val st = Api.call("/api/status")

            // بيانات الحصة من الكمبيوتر
            val q = st.optJSONObject("quota")
            if (q != null) {
                val month = q.optString("month")
                val pcUsed = q.optLong("used_bytes")
                if (Prefs.month != month || pcUsed + 1_000_000L < Prefs.lastPcUsed) {
                    Prefs.usedBytes = 0L   // شهر جديد أو تصفير من الكمبيوتر
                }
                Prefs.month = month
                Prefs.lastPcUsed = pcUsed
            }

            // إبلاغ الكمبيوتر باستهلاك الموبايل
            try {
                Api.call("/api/phone_quota", JSONObject()
                    .put("device_name", Build.MODEL ?: "Android")
                    .put("used_bytes", Prefs.usedBytes)
                    .put("quota_bytes", 0)
                    .put("wifi_ssid", ""))
            } catch (_: Exception) {}

            // أوامر الكمبيوتر: وقت المذاكرة
            val phase = st.optJSONObject("study")?.optString("phase")
            if (phase != null) {
                Prefs.lockActive = (phase == "study")
            }

            // أوامر الكمبيوتر: قطع النت
            val blockedFromPc = q?.optBoolean("blocked") ?: false
            val localBlocked = Prefs.vpnRequested
            val finalBlocked = blockedFromPc || localBlocked
            setVpn(finalBlocked && (!Prefs.onlyWifi || onWifi()))

            // مواقيت الصلاة من الكمبيوتر
            val tm = st.optJSONObject("prayer")?.optJSONObject("timings")
            if (tm != null) Prefs.timings = tm.toString()

            lastOkAt = System.currentTimeMillis()
            setText("🟢 متصل بالكمبيوتر")
        } catch (e: SecurityException) {
            setText("🔑 كود الـ PIN غلط — اربط تاني")
            applyLocalState()
        } catch (e: Exception) {
            // الكمبيوتر مش متاح — الهاتف يفضل مستقل ويحسب
            setText("🟡 الكمبيوتر مش متاح — مستقل")
            applyLocalState()
        }
    }

    /** تطبيق الحالة المحلية (اللي المستخدم ظبطها من الواجهة أو السيرفر المحلي). */
    private fun applyLocalState() {
        // قطع النت المحلي
        setVpn(Prefs.vpnRequested && (!Prefs.onlyWifi || onWifi()))
        // قفل التطبيقات المحلي
        // Prefs.lockActive بتتظبط من الواجهة/الجدول المحلي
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
    private fun onWifi(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java)
        for (n in cm.allNetworks) {
            val c = cm.getNetworkCapabilities(n) ?: continue
            if (c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return true
        }
        return false
    }

    private fun setVpn(want: Boolean) {
        if (want == BlockVpnService.running) return
        if (want && VpnService.prepare(this) != null) {
            setText("⚠ فعّل صلاحية حجب النت من التطبيق (الصلاحيات ← VPN)")
            return
        }
        try {
            startService(Intent(this, BlockVpnService::class.java).setAction(if (want) "start" else "stop"))
        } catch (_: Exception) {}
    }

    // ---------- الأذان ----------
    private val prayerNames = mapOf(
        "Fajr" to "الفجر",
        "Dhuhr" to "الظهر",
        "Asr" to "العصر",
        "Maghrib" to "المغرب",
        "Isha" to "العشاء"
    )

    private fun adhanCheck() {
        val t = Prefs.timings
        if (t.isEmpty()) return
        val js = try { JSONObject(t) } catch (_: Exception) { return }
        val now = Date()
        val hm = SimpleDateFormat("HH:mm", Locale.US).format(now)
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now)
        for ((k, ar) in prayerNames) {
            if (js.optString(k).take(5) == hm && Prefs.adhanFired != day + k) {
                Prefs.adhanFired = day + k
                val n = Notification.Builder(this, "adhan")
                    .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                    .setContentTitle("🕌 حان الآن وقت صلاة $ar")
                    .setContentText("حيّ على الصلاة")
                    .setAutoCancel(true)
                    .build()
                getSystemService(NotificationManager::class.java).notify(2, n)
            }
        }
    }

    // ---------- الإشعارات ----------
    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("sync", "الحالة", NotificationManager.IMPORTANCE_LOW)
        )
        val ch = NotificationChannel("adhan", "الأذان", NotificationManager.IMPORTANCE_HIGH)
        ch.setSound(
            Settings.System.DEFAULT_ALARM_ALERT_URI,
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        nm.createNotificationChannel(ch)
    }

    private fun buildNotif(text: String): Notification {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, "sync")
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("FocusLock XPLUS")
            .setContentText(text)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
    }

    private fun setText(t: String) {
        if (t == lastText) return
        lastText = t
        getSystemService(NotificationManager::class.java).notify(1, buildNotif(t))
    }
}
