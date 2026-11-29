package com.focuslock.xplus

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object Api {
    /** يرمي SecurityException لو الـ PIN غلط، و IOException لو الكمبيوتر مش متاح. */
    fun call(path: String, body: JSONObject? = null, timeoutMs: Int = 4000): JSONObject {
        val c = URL(Prefs.base() + path).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            c.setRequestProperty("X-Pin", Prefs.pin)
            if (body != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            if (code == 401) throw SecurityException("PIN غلط")
            if (code !in 200..299) throw IOException("HTTP $code")
            val txt = c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return JSONObject(txt)
        } finally {
            c.disconnect()
        }
    }
}
