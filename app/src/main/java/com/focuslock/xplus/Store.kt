package com.focuslock.xplus

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("fl", Context.MODE_PRIVATE)

    // ===== هوست وبين =====
    var pcHost: String get() = sp.getString("pcHost", "") ?: ""; set(v) = sp.edit().putString("pcHost", v).apply()
    var pcPin: String get() = sp.getString("pcPin", "") ?: ""; set(v) = sp.edit().putString("pcPin", v).apply()

    // ===== حصة =====
    var phoneUsedBytes: Long get() = sp.getLong("phoneUsed", 0L); set(v) = sp.edit().putLong("phoneUsed", v).apply()
    var pcUsedBytes: Long get() = sp.getLong("pcUsed", 0L); set(v) = sp.edit().putLong("pcUsed", v).apply()
    var quotaLimitBytes: Long get() = sp.getLong("limit", 10L * 1024 * 1024 * 1024); set(v) = sp.edit().putLong("limit", v).apply()
    var blocked: Boolean get() = sp.getBoolean("blocked", false); set(v) = sp.edit().putBoolean("blocked", v).apply()

    // ===== قفل =====
    var lockActive: Boolean get() = sp.getBoolean("lock", false); set(v) = sp.edit().putBoolean("lock", v).apply()
    var onlyWifi: Boolean get() = sp.getBoolean("onlyWifi", true); set(v) = sp.edit().putBoolean("onlyWifi", v).apply()

    // ===== موقع =====
    var cityLat: Double get() = sp.getFloat("lat", 30.0444f).toDouble(); set(v) = sp.edit().putFloat("lat", v.toFloat()).apply()
    var cityLon: Double get() = sp.getFloat("lon", 31.2357f).toDouble(); set(v) = sp.edit().putFloat("lon", v.toFloat()).apply()
    val city get() = Pair(cityLat, cityLon)

    var prayerTimings: String? get() = sp.getString("prayerTimings", null); set(v) { sp.edit().putString("prayerTimings", v).apply() }

    // ===== مهام =====
    fun getTasks(): List<Pair<String, Boolean>> {
        val raw = sp.getString("tasks", "[]") ?: "[]"
        return try {
            val a = JSONArray(raw); val out = mutableListOf<Pair<String, Boolean>>()
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                out.add(Pair(o.optString("t"), o.optBoolean("d")))
            }
            out
        } catch (_: Exception) { emptyList() }
    }
    fun setTasks(l: List<Pair<String, Boolean>>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("t", it.first).put("d", it.second)) }
        sp.edit().putString("tasks", a.toString()).apply()
    }

    // ===== جدول =====
    data class Day(val name: String, val sub1: String, val sub2: String)
    fun getSchedule(): List<Day> {
        val raw = sp.getString("schedule", "") ?: ""
        if (raw.isBlank()) return listOf(
            Day("السبت","",""), Day("الأحد","",""), Day("الاثنين","",""),
            Day("الثلاثاء","",""), Day("الأربعاء","",""), Day("الخميس","",""), Day("الجمعة","","")
        )
        return try {
            val a = JSONArray(raw); val out = mutableListOf<Day>()
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                out.add(Day(o.optString("n"), o.optString("a"), o.optString("b")))
            }
            out
        } catch (_: Exception) { emptyList() }
    }

    // ===== منبهات =====
    data class Alarm(val label: String, val hour: Int, val minute: Int, val enabled: Boolean)
    fun getAlarms(): List<Alarm> {
        val raw = sp.getString("alarms", "[]") ?: "[]"
        return try {
            val a = JSONArray(raw); val out = mutableListOf<Alarm>()
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                out.add(Alarm(o.optString("l"), o.optInt("h"), o.optInt("m"), o.optBoolean("e", true)))
            }
            out
        } catch (_: Exception) { emptyList() }
    }
    fun setAlarms(l: List<Alarm>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("l", it.label).put("h", it.hour).put("m", it.minute).put("e", it.enabled)) }
        sp.edit().putString("alarms", a.toString()).apply()
    }

    // ===== أحاديث =====
    val hadiths = listOf(
        "قال رسول الله ﷺ: «إنما الأعمال بالنيات، وإنما لكل امرئ ما نوى»",
        "قال ﷺ: «من كان يؤمن بالله واليوم الآخر فليقل خيراً أو ليصمت»",
        "قال ﷺ: «المسلم من سلم المسلمون من لسانه ويده»",
        "قال ﷺ: «لا يؤمن أحدكم حتى يحب لأخيه ما يحب لنفسه»",
        "قال ﷺ: «من سلك طريقاً يلتمس فيه علماً سهّل الله له به طريقاً إلى الجنة»",
        "قال ﷺ: «إن الله يحب إذا عمل أحدكم عملاً أن يتقنه»",
        "قال ﷺ: «الكلمة الطيبة صدقة»",
        "قال ﷺ: «تبسمك في وجه أخيك صدقة»",
        "قال ﷺ: «خيركم من تعلم القرآن وعلمه»",
        "قال ﷺ: «كلمتان خفيفتان على اللسان، ثقيلتان في الميزان: سبحان الله وبحمده، سبحان الله العظيم»"
    )
    var hadithCursor: Int get() = sp.getInt("hadithCursor", 0); set(v) = sp.edit().putInt("hadithCursor", v).apply()

    // ===== سبحة =====
    var tasbeehIdx: Int get() = sp.getInt("tIdx", 0); set(v) = sp.edit().putInt("tIdx", v).apply()
    var tasbeeh1: Int get() = sp.getInt("t1", 0); set(v) = sp.edit().putInt("t1", v).apply()
    var tasbeeh2: Int get() = sp.getInt("t2", 0); set(v) = sp.edit().putInt("t2", v).apply()
    var tasbeeh3: Int get() = sp.getInt("t3", 0); set(v) = sp.edit().putInt("t3", v).apply()
    var tasbeeh4: Int get() = sp.getInt("t4", 0); set(v) = sp.edit().putInt("t4", v).apply()
    var tasbeeh5: Int get() = sp.getInt("t5", 0); set(v) = sp.edit().putInt("t5", v).apply()

    // ===== إحصائيات =====
    fun cyclesToday(): Int {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return if (sp.getString("lastCycleDay", "") == today) sp.getInt("cyclesToday", 0) else 0
    }
    fun bumpCycle() {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (sp.getString("lastCycleDay", "") != today) {
            sp.edit().putString("lastCycleDay", today).putInt("cyclesToday", 0).apply()
        }
        sp.edit().putInt("cyclesToday", cyclesToday() + 1).apply()
    }
    fun streak(): Int = sp.getInt("streak", 0)
}
