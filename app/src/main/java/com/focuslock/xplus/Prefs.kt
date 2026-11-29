package com.focuslock.xplus

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(c: Context) {
        if (!::sp.isInitialized) {
            sp = c.applicationContext.getSharedPreferences("fl", Context.MODE_PRIVATE)
        }
    }

    private fun s(k: String): String = sp.getString(k, "") ?: ""
    private fun put(k: String, v: String) { sp.edit().putString(k, v).apply() }
    private fun putL(k: String, v: Long) { sp.edit().putLong(k, v).apply() }
    private fun putB(k: String, v: Boolean) { sp.edit().putBoolean(k, v).apply() }
    private fun putI(k: String, v: Int) { sp.edit().putInt(k, v).apply() }
    private fun putF(k: String, v: Float) { sp.edit().putFloat(k, v).apply() }

    // ==================== الربط بالكمبيوتر ====================
    var host: String
        get() = s("host")
        set(v) = put("host", v)

    var pin: String
        get() = s("pin")
        set(v) = put("pin", v)

    /** هل في كمبيوتر مربوط فعلًا (عنوان + PIN). */
    val pcConnected: Boolean
        get() = host.isNotEmpty() && pin.isNotEmpty()

    fun base(): String = "http://$host"

    fun clearPc() {
        host = ""
        pin = ""
        month = ""
        lastPcUsed = 0L
    }

    // ==================== الحصة والاستهلاك ====================
    var usedBytes: Long
        get() = sp.getLong("used", 0L)
        set(v) = putL("used", v)

    var lastTotal: Long
        get() = sp.getLong("lastTotal", -1L)
        set(v) = putL("lastTotal", v)

    var lastPcUsed: Long
        get() = sp.getLong("lastPcUsed", 0L)
        set(v) = putL("lastPcUsed", v)

    var month: String
        get() = s("month")
        set(v) = put("month", v)

    /** حد الحصة بالبايت (افتراضي 10 GB). */
    var quotaLimitBytes: Long
        get() = sp.getLong("quotaLimit", 10L * 1024 * 1024 * 1024)
        set(v) = putL("quotaLimit", v)

    /** المستخدم طلب قطع النت محليًا (بدون كمبيوتر). */
    var vpnRequested: Boolean
        get() = sp.getBoolean("vpnReq", false)
        set(v) = putB("vpnReq", v)

    /** هل النت مقطوع فعليًا الآن (بتتحدث من SyncService). */
    var blockedNow: Boolean
        get() = sp.getBoolean("blockedNow", false)
        set(v) = putB("blockedNow", v)

    // ==================== القفل ====================
    var lockActive: Boolean
        get() = sp.getBoolean("lock", false)
        set(v) = putB("lock", v)

    var onlyWifi: Boolean
        get() = sp.getBoolean("onlyWifi", true)
        set(v) = putB("onlyWifi", v)

    var allowed: Set<String>
        get() = sp.getStringSet("allowed", emptySet()) ?: emptySet()
        set(v) { sp.edit().putStringSet("allowed", HashSet(v)).apply() }

    // ==================== السيرفر المحلي ====================
    /** هل المستخدم فعّل السيرفر المحلي على الهاتف. */
    var serverEnabled: Boolean
        get() = sp.getBoolean("serverEnabled", true)
        set(v) = putB("serverEnabled", v)

    // ==================== الصلاة والأذان ====================
    var timings: String
        get() = s("timings")
        set(v) = put("timings", v)

    var adhanFired: String
        get() = s("adhanFired")
        set(v) = put("adhanFired", v)

    var adhanEnabled: Boolean
        get() = sp.getBoolean("adhanEnabled", true)
        set(v) = putB("adhanEnabled", v)

    var cityLat: Double
        get() = sp.getFloat("lat", 30.0444f).toDouble()
        set(v) = putF("lat", v.toFloat())

    var cityLon: Double
        get() = sp.getFloat("lon", 31.2357f).toDouble()
        set(v) = putF("lon", v.toFloat())

    var cityName: String
        get() = s("cityName")
        set(v) = put("cityName", v)

    // ==================== الإحصائيات ====================
    var lastCycleDay: String
        get() = s("lastCycleDay")
        set(v) = put("lastCycleDay", v)

    var cyclesToday: Int
        get() = sp.getInt("cyclesToday", 0)
        set(v) = putI("cyclesToday", v)

    var streak: Int
        get() = sp.getInt("streak", 0)
        set(v) = putI("streak", v)

    // ==================== المهام ====================
    var tasksJson: String
        get() = s("tasksJson").ifEmpty { "[]" }
        set(v) = put("tasksJson", v)

    // ==================== الجدول ====================
    var scheduleJson: String
        get() = s("scheduleJson").ifEmpty { "[]" }
        set(v) = put("scheduleJson", v)

    // ==================== المنبهات ====================
    var alarmsJson: String
        get() = s("alarmsJson").ifEmpty { "[]" }
        set(v) = put("alarmsJson", v)

    // ==================== السبحة ====================
    var tasbeehIdx: Int
        get() = sp.getInt("tIdx", 0)
        set(v) = putI("tIdx", v)

    var tasbeehCount: Int
        get() = sp.getInt("tCount", 0)
        set(v) = putI("tCount", v)

    var tasbeehTotal: Int
        get() = sp.getInt("tTotal", 0)
        set(v) = putI("tTotal", v)

    var tasbeehRounds: Int
        get() = sp.getInt("tRounds", 0)
        set(v) = putI("tRounds", v)

    // ==================== الأحاديث ====================
    var hadithCursor: Int
        get() = sp.getInt("hadithCursor", 0)
        set(v) = putI("hadithCursor", v)

    // ==================== مسح كامل ====================
    fun clearAll() {
        sp.edit().clear().apply()
    }
}
