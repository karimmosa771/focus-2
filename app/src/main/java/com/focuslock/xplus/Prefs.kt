package com.focuslock.xplus

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(c: Context) {
        if (!::sp.isInitialized) sp = c.applicationContext.getSharedPreferences("fl", Context.MODE_PRIVATE)
    }

    private fun s(k: String): String = sp.getString(k, "") ?: ""
    private fun put(k: String, v: String) { sp.edit().putString(k, v).apply() }
    private fun putL(k: String, v: Long) { sp.edit().putLong(k, v).apply() }
    private fun putB(k: String, v: Boolean) { sp.edit().putBoolean(k, v).apply() }

    var host: String
        get() = s("host")
        set(v) = put("host", v)
    var pin: String
        get() = s("pin")
        set(v) = put("pin", v)
    var month: String
        get() = s("month")
        set(v) = put("month", v)
    var timings: String
        get() = s("timings")
        set(v) = put("timings", v)
    var adhanFired: String
        get() = s("adhanFired")
        set(v) = put("adhanFired", v)
    var usedBytes: Long
        get() = sp.getLong("used", 0L)
        set(v) = putL("used", v)
    var lastTotal: Long
        get() = sp.getLong("lastTotal", -1L)
        set(v) = putL("lastTotal", v)
    var lastPcUsed: Long
        get() = sp.getLong("lastPcUsed", 0L)
        set(v) = putL("lastPcUsed", v)
    var lockActive: Boolean
        get() = sp.getBoolean("lock", false)
        set(v) = putB("lock", v)
    var onlyWifi: Boolean
        get() = sp.getBoolean("onlyWifi", true)
        set(v) = putB("onlyWifi", v)
    var allowed: Set<String>
        get() = sp.getStringSet("allowed", emptySet()) ?: emptySet()
        set(v) { sp.edit().putStringSet("allowed", HashSet(v)).apply() }

    fun base(): String = "http://$host"
}
