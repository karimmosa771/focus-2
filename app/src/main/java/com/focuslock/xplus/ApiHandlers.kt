package com.focuslock.xplus

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.min

object ApiHandlers {
    private val ctx: Context? get() = ApiServer.appContext
    private fun store() = Store(ctx!!)

    fun status(): JSONObject {
        val s = store()
        val st = JSONObject()
        st.put("study", JSONObject().put("phase", if (s.lockActive) "study" else "idle"))
        st.put("cycles", s.cyclesToday())
        st.put("streak", s.streak())
        return st
    }

    fun quota(): JSONObject {
        val s = store()
        val usedPhone = s.phoneUsedBytes
        val pcUsed = s.pcUsedBytes
        val limit = s.quotaLimitBytes
        val o = JSONObject()
        o.put("phone_used_gb", usedPhone / 1e9)
        o.put("pc_used_gb", pcUsed / 1e9)
        o.put("total_gb", (usedPhone + pcUsed) / 1e9)
        o.put("limit_gb", limit / 1e9)
        o.put("blocked", s.blocked)
        return o
    }

    fun tasks(): JSONObject {
        val s = store()
        val arr = JSONArray()
        s.getTasks().forEach { arr.put(JSONObject().put("text", it.first).put("done", it.second)) }
        return JSONObject().put("items", arr)
    }

    fun schedule(): JSONObject {
        val s = store()
        val arr = JSONArray()
        s.getSchedule().forEach { d ->
            arr.put(JSONObject().put("name", d.name).put("sub1", d.sub1).put("sub2", d.sub2))
        }
        return JSONObject().put("days", arr)
    }

    fun alarms(): JSONObject {
        val s = store()
        val arr = JSONArray()
        s.getAlarms().forEach { a ->
            arr.put(JSONObject().put("label", a.label).put("hour", a.hour).put("minute", a.minute).put("enabled", a.enabled))
        }
        return JSONObject().put("items", arr)
    }

    fun prayer(): JSONObject {
        val s = store()
        val cached = s.prayerTimings
        if (cached != null) return JSONObject(cached)
        val city = s.city
        val timings = fetchPrayer(city.first, city.second) ?: JSONObject()
        val out = JSONObject().put("timings", timings)
        s.prayerTimings = out.toString()
        return out
    }

    private fun fetchPrayer(lat: Double, lon: Double): JSONObject? {
        return try {
            val today = SimpleDateFormat("dd-MM-yyyy", Locale.US).format(Date())
            val u = URL("http://api.aladhan.com/v1/timings/$today?latitude=$lat&longitude=$lon&method=5&school=0")
            val c = u.openConnection() as HttpURLConnection
            c.connectTimeout = 8000; c.readTimeout = 8000
            val txt = c.inputStream.bufferedReader().readText()
            val data = JSONObject(txt).getJSONObject("data").getJSONObject("timings")
            val keep = listOf("Fajr","Sunrise","Dhuhr","Asr","Maghrib","Isha")
            val out = JSONObject()
            keep.forEach { k -> if (data.has(k)) out.put(k, data.getString(k).substringBefore(" ")) }
            out
        } catch (_: Exception) { null }
    }

    fun hadith(): JSONObject {
        val s = store()
        val list = s.hadiths
        val idx = (s.hadithCursor % list.size)
        s.hadithCursor = s.hadithCursor + 1
        return JSONObject().put("text", list[idx])
    }

    fun tasbeeh(): JSONObject {
        val s = store()
        val types = listOf(
            Triple("سُبْحَانَ اللَّهِ", 33, s.tasbeeh1),
            Triple("الْحَمْدُ لِلَّهِ", 33, s.tasbeeh2),
            Triple("اللَّهُ أَكْبَرُ", 34, s.tasbeeh3),
            Triple("لَا إِلَهَ إِلَّا اللَّهُ", 100, s.tasbeeh4),
            Triple("أَسْتَغْفِرُ اللَّهَ", 100, s.tasbeeh5)
        )
        val idx = s.tasbeehIdx % types.size
        val t = types[idx]
        return JSONObject().put("text", t.first).put("count", t.third).put("target", t.second).put("idx", idx)
    }

    fun settings(): JSONObject = JSONObject().put("ok", true)

    fun server(): JSONObject {
        val s = store()
        return JSONObject()
            .put("ip", ApiServer.ipAddress())
            .put("running", ApiServer.isRunning())
            .put("pcConnected", s.pcHost.isNotEmpty())
            .put("onlyWifi", s.onlyWifi)
    }

    fun quranPage(page: Int): ByteArray? {
        val p = page.coerceIn(1, 604)
        val urls = listOf(
            "https://quran.islam-db.com/data/pages/quranpages_1024/images/page%03d.png".format(p),
            "https://android.quran.com/data/width_1024/page%03d.png".format(p)
        )
        urls.forEach { u ->
            try {
                val c = URL(u).openConnection() as HttpURLConnection
                c.connectTimeout = 6000; c.readTimeout = 8000
                c.setRequestProperty("User-Agent", "Mozilla/5.0 FocusLock")
                val b = c.inputStream.readBytes()
                if (b.size > 2000) return b
            } catch (_: Exception) {}
        }
        return null
    }
}
