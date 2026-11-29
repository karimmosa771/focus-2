package com.focuslock.xplus

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ApiHandlers {
    private val ctx: Context? get() = ApiServer.appContext
    private fun p() = Prefs

    // ==================== الحالة ====================
    fun status(): JSONObject {
        val st = JSONObject()
        st.put("study", JSONObject().put("phase", if (p().lockActive) "study" else "idle"))
        st.put("cycles", p().cyclesToday)
        st.put("streak", p().streak)
        st.put("blocked", p().blockedNow)
        st.put("vpn_requested", p().vpnRequested)
        st.put("server_running", ApiServer.isRunning())
        st.put("pc_connected", p().pcConnected)
        return st
    }

    // ==================== الحصة ====================
    fun quota(): JSONObject {
        val phoneUsed = p().usedBytes
        val pcUsed = p().lastPcUsed
        val limit = p().quotaLimitBytes
        val o = JSONObject()
        o.put("phone_used_bytes", phoneUsed)
        o.put("pc_used_bytes", pcUsed)
        o.put("total_bytes", phoneUsed + pcUsed)
        o.put("phone_used_gb", phoneUsed / 1e9)
        o.put("pc_used_gb", pcUsed / 1e9)
        o.put("total_gb", (phoneUsed + pcUsed) / 1e9)
        o.put("limit_gb", limit / 1e9)
        o.put("limit_bytes", limit)
        o.put("blocked", p().blockedNow)
        return o
    }

    fun quotaSet(body: JSONObject): JSONObject {
        val gb = body.optDouble("limit_gb", -1.0)
        if (gb > 0) p().quotaLimitBytes = (gb * 1024 * 1024 * 1024).toLong()
        return quota()
    }

    // ==================== المهام ====================
    fun tasks(): JSONObject {
        val raw = p().tasksJson
        val arr = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
        return JSONObject().put("items", arr)
    }

    fun tasksAction(body: JSONObject): JSONObject {
        val action = body.optString("action", "")
        val arr = try { JSONArray(p().tasksJson) } catch (_: Exception) { JSONArray() }
        when (action) {
            "add" -> {
                val text = body.optString("text", "").trim()
                if (text.isNotEmpty()) arr.put(JSONObject().put("text", text).put("done", false))
            }
            "toggle" -> {
                val idx = body.optInt("index", -1)
                if (idx in 0 until arr.length()) {
                    val o = arr.getJSONObject(idx)
                    o.put("done", !o.optBoolean("done"))
                    arr.put(idx, o)
                }
            }
            "del" -> {
                val idx = body.optInt("index", -1)
                if (idx in 0 until arr.length()) {
                    val newArr = JSONArray()
                    for (i in 0 until arr.length()) if (i != idx) newArr.put(arr.get(i))
                    p().tasksJson = newArr.toString()
                    return JSONObject().put("items", newArr)
                }
            }
        }
        p().tasksJson = arr.toString()
        return JSONObject().put("items", arr)
    }

    // ==================== الجدول ====================
    fun schedule(): JSONObject {
        val raw = p().scheduleJson
        val arr = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
        if (arr.length() == 0) {
            val def = listOf("السبت","الأحد","الاثنين","الثلاثاء","الأربعاء","الخميس","الجمعة")
            def.forEach { arr.put(JSONObject().put("name", it).put("sub1", "").put("sub2", "")) }
            p().scheduleJson = arr.toString()
        }
        return JSONObject().put("days", arr)
    }

    fun scheduleSet(body: JSONObject): JSONObject {
        val days = body.optJSONArray("days") ?: return schedule()
        p().scheduleJson = days.toString()
        return JSONObject().put("days", days)
    }

    // ==================== المنبهات ====================
    fun alarms(): JSONObject {
        val raw = p().alarmsJson
        val arr = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
        return JSONObject().put("items", arr)
    }

    fun alarmsAction(body: JSONObject): JSONObject {
        val action = body.optString("action", "")
        val arr = try { JSONArray(p().alarmsJson) } catch (_: Exception) { JSONArray() }
        when (action) {
            "add" -> {
                val label = body.optString("label", "منبه")
                val h = body.optInt("hour", 0)
                val m = body.optInt("minute", 0)
                arr.put(JSONObject().put("label", label).put("hour", h).put("minute", m).put("enabled", true))
            }
            "del" -> {
                val idx = body.optInt("index", -1)
                if (idx in 0 until arr.length()) {
                    val newArr = JSONArray()
                    for (i in 0 until arr.length()) if (i != idx) newArr.put(arr.get(i))
                    p().alarmsJson = newArr.toString()
                    return JSONObject().put("items", newArr)
                }
            }
            "toggle" -> {
                val idx = body.optInt("index", -1)
                if (idx in 0 until arr.length()) {
                    val o = arr.getJSONObject(idx)
                    o.put("enabled", !o.optBoolean("enabled", true))
                    arr.put(idx, o)
                }
            }
        }
        p().alarmsJson = arr.toString()
        return JSONObject().put("items", arr)
    }

    // ==================== الصلاة ====================
    fun prayer(): JSONObject {
        val cached = p().timings
        if (cached.isNotEmpty()) {
            try { return JSONObject(cached) } catch (_: Exception) {}
        }
        val timings = fetchPrayer(p().cityLat, p().cityLon)
        val out = JSONObject().put("timings", timings ?: JSONObject())
        if (timings != null) p().timings = out.toString()
        return out
    }

    private fun fetchPrayer(lat: Double, lon: Double): JSONObject? {
        return try {
            val today = SimpleDateFormat("dd-MM-yyyy", Locale.US).format(Date())
            val u = URL("http://api.aladhan.com/v1/timings/$today?latitude=$lat&longitude=$lon&method=5&school=0")
            val c = u.openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 8000
            val txt = c.inputStream.bufferedReader().readText()
            val data = JSONObject(txt).getJSONObject("data").getJSONObject("timings")
            val keep = listOf("Fajr","Sunrise","Dhuhr","Asr","Maghrib","Isha")
            val out = JSONObject()
            keep.forEach { k -> if (data.has(k)) out.put(k, data.getString(k).substringBefore(" ")) }
            out
        } catch (_: Exception) { null }
    }

    // ==================== الأحاديث ====================
    private val hadiths = listOf(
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

    fun hadith(): JSONObject {
        val idx = (p().hadithCursor % hadiths.size)
        p().hadithCursor = p().hadithCursor + 1
        return JSONObject().put("text", hadiths[idx])
    }

    // ==================== السبحة ====================
    private val tasbeehTypes = listOf(
        Triple("سُبْحَانَ اللَّهِ", 33, "t1"),
        Triple("الْحَمْدُ لِلَّهِ", 33, "t2"),
        Triple("اللَّهُ أَكْبَرُ", 34, "t3"),
        Triple("لَا إِلَهَ إِلَّا اللَّهُ", 100, "t4"),
        Triple("أَسْتَغْفِرُ اللَّهَ", 100, "t5")
    )

    fun tasbeeh(): JSONObject {
        val idx = p().tasbeehIdx % tasbeehTypes.size
        val t = tasbeehTypes[idx]
        return JSONObject()
            .put("text", t.first)
            .put("count", p().tasbeehCount)
            .put("target", t.second)
            .put("idx", idx)
            .put("total", p().tasbeehTotal)
            .put("rounds", p().tasbeehRounds)
    }

    fun tasbeehAction(body: JSONObject): JSONObject {
        when (body.optString("action", "")) {
            "tap" -> {
                val idx = p().tasbeehIdx % tasbeehTypes.size
                val target = tasbeehTypes[idx].second
                var count = p().tasbeehCount + 1
                p().tasbeehTotal = p().tasbeehTotal + 1
                if (count >= target) {
                    count = 0
                    p().tasbeehRounds = p().tasbeehRounds + 1
                    p().tasbeehIdx = (idx + 1) % tasbeehTypes.size
                }
                p().tasbeehCount = count
            }
            "reset" -> p().tasbeehCount = 0
            "resetAll" -> {
                p().tasbeehCount = 0
                p().tasbeehTotal = 0
                p().tasbeehRounds = 0
                p().tasbeehIdx = 0
            }
            "select" -> {
                p().tasbeehIdx = body.optInt("index", 0) % tasbeehTypes.size
                p().tasbeehCount = 0
            }
        }
        return tasbeeh()
    }

    // ==================== الإعدادات ====================
    fun settings(): JSONObject {
        return JSONObject()
            .put("only_wifi", p().onlyWifi)
            .put("adhan_enabled", p().adhanEnabled)
            .put("vpn_requested", p().vpnRequested)
            .put("lock_active", p().lockActive)
            .put("server_enabled", p().serverEnabled)
            .put("pc_connected", p().pcConnected)
    }

    fun settingsSet(body: JSONObject): JSONObject {
        if (body.has("only_wifi")) p().onlyWifi = body.optBoolean("only_wifi")
        if (body.has("adhan_enabled")) p().adhanEnabled = body.optBoolean("adhan_enabled")
        if (body.has("vpn_requested")) p().vpnRequested = body.optBoolean("vpn_requested")
        if (body.has("lock_active")) p().lockActive = body.optBoolean("lock_active")
        if (body.has("server_enabled")) p().serverEnabled = body.optBoolean("server_enabled")
        return settings()
    }

    // ==================== السيرفر ====================
    fun server(): JSONObject {
        return JSONObject()
            .put("ip", ApiServer.ipAddress())
            .put("port", ApiServer.PORT)
            .put("running", ApiServer.isRunning())
            .put("pc_connected", p().pcConnected)
            .put("only_wifi", p().onlyWifi)
    }

    fun serverAction(body: JSONObject): JSONObject {
        when (body.optString("action", "")) {
            "start" -> { ApiServer.start(ctx!!); p().serverEnabled = true }
            "stop" -> { ApiServer.stop(); p().serverEnabled = false }
            "toggle" -> {
                if (ApiServer.isRunning()) { ApiServer.stop(); p().serverEnabled = false }
                else { ApiServer.start(ctx!!); p().serverEnabled = true }
            }
        }
        return server()
    }

    // ==================== المصحف ====================
    fun quranPage(page: Int): ByteArray? {
        val p = page.coerceIn(1, 604)
        val urls = listOf(
            "https://quran.islam-db.com/data/pages/quranpages_1024/images/page%03d.png".format(p),
            "https://android.quran.com/data/width_1024/page%03d.png".format(p)
        )
        urls.forEach { u ->
            try {
                val c = URL(u).openConnection() as HttpURLConnection
                c.connectTimeout = 6000
                c.readTimeout = 10000
                c.setRequestProperty("User-Agent", "Mozilla/5.0 FocusLock")
                val b = c.inputStream.readBytes()
                if (b.size > 2000) return b
            } catch (_: Exception) {}
        }
        return null
    }
}
