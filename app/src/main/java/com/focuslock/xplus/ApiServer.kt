package com.focuslock.xplus

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

object ApiServer {
    const val PORT = 47655
    private var server: ServerSocket? = null
    private val running = AtomicBoolean(false)
    @Volatile var appContext: Context? = null

    fun start(ctx: Context): Boolean {
        if (running.get()) return true
        appContext = ctx.applicationContext
        return try {
            server = ServerSocket(PORT)
            running.set(true)
            thread(isDaemon = true, name = "ApiServer") {
                while (running.get()) {
                    try {
                        val s = server?.accept() ?: break
                        thread(isDaemon = true) { handle(s) }
                    } catch (_: Exception) { break }
                }
            }
            true
        } catch (_: Exception) { false }
    }

    fun stop() {
        running.set(false)
        try { server?.close() } catch (_: Exception) {}
        server = null
    }

    fun isRunning() = running.get()

    fun ipAddress(): String {
        try {
            java.net.NetworkInterface.getNetworkInterfaces().toList().forEach { ni ->
                ni.inetAddresses.toList().forEach { a ->
                    if (!a.isLoopbackAddress && a is java.net.Inet4Address) return a.hostAddress ?: ""
                }
            }
        } catch (_: Exception) {}
        return "127.0.0.1"
    }

    private fun handle(socket: Socket) {
        try {
            socket.soTimeout = 15000
            val input = BufferedInputStream(socket.getInputStream())
            val reqLine = readLine(input) ?: return
            val parts = reqLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val rawPath = parts[1]
            // skip headers
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
            }
            val url = rawPath.split("?")[0]
            val query = if (rawPath.contains("?")) rawPath.substringAfter("?") else ""
            val out = BufferedOutputStream(socket.getOutputStream())

            when {
                url == "/" || url == "/index.html" -> serveAsset(out, "ui/index.html", "text/html; charset=utf-8")
                url == "/style.css" -> serveAsset(out, "ui/style.css", "text/css; charset=utf-8")
                url == "/app.js" -> serveAsset(out, "ui/app.js", "application/javascript; charset=utf-8")
                url.startsWith("/api/") -> handleApi(out, url, query)
                else -> writeResponse(out, 404, "text/plain", "Not Found")
            }
        } catch (_: Exception) {
        } finally {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val c = input.read()
            if (c == -1) return if (sb.isEmpty()) null else sb.toString()
            if (c == '\n'.code) break
            if (c != '\r'.code) sb.append(c.toChar())
            if (sb.length > 8192) break
        }
        return sb.toString()
    }

    private fun serveAsset(out: OutputStream, path: String, mime: String) {
        try {
            val ctx = appContext ?: return writeResponse(out, 500, "text/plain", "no ctx")
            val bytes = ctx.assets.open(path).readBytes()
            writeResponse(out, 200, mime, bytes)
        } catch (_: Exception) { writeResponse(out, 404, "text/plain", "missing") }
    }

    private fun writeResponse(out: OutputStream, code: Int, mime: String, body: ByteArray) {
        val head = "HTTP/1.1 $code OK\r\nContent-Type: $mime\r\nContent-Length: ${body.size}\r\nAccess-Control-Allow-Origin: *\r\nConnection: close\r\n\r\n"
        out.write(head.toByteArray()); out.write(body); out.flush()
    }
    private fun writeResponse(out: OutputStream, code: Int, mime: String, body: String) =
        writeResponse(out, code, mime, body.toByteArray(Charsets.UTF_8))

    private fun handleApi(out: OutputStream, url: String, query: String) {
        try {
            val body = when (url) {
                "/api/status" -> ApiHandlers.status()
                "/api/quota" -> ApiHandlers.quota()
                "/api/tasks" -> ApiHandlers.tasks()
                "/api/schedule" -> ApiHandlers.schedule()
                "/api/alarms" -> ApiHandlers.alarms()
                "/api/prayer" -> ApiHandlers.prayer()
                "/api/hadith" -> ApiHandlers.hadith()
                "/api/tasbeeh" -> ApiHandlers.tasbeeh()
                "/api/settings" -> ApiHandlers.settings()
                "/api/server" -> ApiHandlers.server()
                else -> {
                    if (url.startsWith("/api/quran/page/")) {
                        val page = url.substringAfterLast("/").toIntOrNull() ?: 1
                        val bytes = ApiHandlers.quranPage(page)
                        if (bytes != null) return writeResponse(out, 200, "image/png", bytes)
                        return writeResponse(out, 404, "text/plain", "no page")
                    }
                    return writeResponse(out, 404, "application/json", "{\"error\":\"not found\"}")
                }
            }
            writeResponse(out, 200, "application/json; charset=utf-8", body.toString())
        } catch (e: Exception) {
            writeResponse(out, 500, "application/json", "{\"error\":\"${e.message}\"}")
        }
    }
}
