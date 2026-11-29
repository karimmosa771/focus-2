package com.focuslock.xplus

import android.content.Context
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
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

    fun isRunning(): Boolean = running.get()

    fun ipAddress(): String {
        try {
            val ifaces = java.net.NetworkInterface.getNetworkInterfaces()
            while (ifaces.hasMoreElements()) {
                val ni = ifaces.nextElement()
                val addrs = ni.inetAddresses
                while (addrs.hasMoreElements()) {
                    val a = addrs.nextElement()
                    if (!a.isLoopbackAddress && a is java.net.Inet4Address) {
                        return a.hostAddress ?: ""
                    }
                }
            }
        } catch (_: Exception) {}
        return "127.0.0.1"
    }

    private fun handle(socket: Socket) {
        try {
            socket.soTimeout = 20000
            val input = BufferedInputStream(socket.getInputStream())
            val reqLine = readLine(input) ?: return
            val parts = reqLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val rawPath = parts[1]

            var contentLength = 0
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                if (line.lowercase().startsWith("content-length:")) {
                    contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                }
            }

            val bodyBytes: ByteArray = if (contentLength > 0) {
                val buf = ByteArray(contentLength)
                var read = 0
                while (read < contentLength) {
                    val r = input.read(buf, read, contentLength - read)
                    if (r <= 0) break
                    read += r
                }
                buf.copyOf(read)
            } else ByteArray(0)

            val bodyJson: JSONObject? = if (bodyBytes.isNotEmpty()) {
                try { JSONObject(String(bodyBytes, Charsets.UTF_8)) } catch (_: Exception) { null }
            } else null

            val url = rawPath.split("?")[0]
            val out = BufferedOutputStream(socket.getOutputStream())

            when {
                url == "/" || url == "/index.html" -> serveAsset(out, "ui/index.html", "text/html; charset=utf-8")
                url == "/style.css" -> serveAsset(out, "ui/style.css", "text/css; charset=utf-8")
                url == "/app.js" -> serveAsset(out, "ui/app.js", "application/javascript; charset=utf-8")
                url.startsWith("/api/") -> handleApi(out, url, method, bodyJson)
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
            val ctx = appContext
            if (ctx == null) {
                writeResponse(out, 500, "text/plain", "no ctx")
                return
            }
            val bytes = ctx.assets.open(path).readBytes()
            writeResponse(out, 200, mime, bytes)
        } catch (_: Exception) {
            writeResponse(out, 404, "text/plain", "missing")
        }
    }

    private fun writeResponse(out: OutputStream, code: Int, mime: String, body: ByteArray) {
        val head = "HTTP/1.1 $code OK\r\nContent-Type: $mime\r\nContent-Length: ${body.size}\r\nAccess-Control-Allow-Origin: *\r\nConnection: close\r\n\r\n"
        out.write(head.toByteArray())
        out.write(body)
        out.flush()
    }

    private fun writeResponse(out: OutputStream, code: Int, mime: String, body: String) {
        writeResponse(out, code, mime, body.toByteArray(Charsets.UTF_8))
    }

    private fun handleApi(out: OutputStream, url: String, method: String, body: JSONObject?) {
        try {
            val result: Any = when (url) {
                "/api/status" -> ApiHandlers.status()
                "/api/quota" -> if (method == "POST" && body != null) ApiHandlers.quotaSet(body) else ApiHandlers.quota()
                "/api/tasks" -> if (method == "POST" && body != null) ApiHandlers.tasksAction(body) else ApiHandlers.tasks()
                "/api/schedule" -> if (method == "POST" && body != null) ApiHandlers.scheduleSet(body) else ApiHandlers.schedule()
                "/api/alarms" -> if (method == "POST" && body != null) ApiHandlers.alarmsAction(body) else ApiHandlers.alarms()
                "/api/prayer" -> ApiHandlers.prayer()
                "/api/hadith" -> ApiHandlers.hadith()
                "/api/tasbeeh" -> if (method == "POST" && body != null) ApiHandlers.tasbeehAction(body) else ApiHandlers.tasbeeh()
                "/api/settings" -> if (method == "POST" && body != null) ApiHandlers.settingsSet(body) else ApiHandlers.settings()
                "/api/server" -> if (method == "POST" && body != null) ApiHandlers.serverAction(body) else ApiHandlers.server()
                else -> {
                    if (url.startsWith("/api/quran/page/")) {
                        val page = url.substringAfterLast("/").toIntOrNull() ?: 1
                        val bytes = ApiHandlers.quranPage(page)
                        if (bytes != null) {
                            writeResponse(out, 200, "image/png", bytes)
                            return
                        }
                        writeResponse(out, 404, "text/plain", "no page")
                        return
                    }
                    writeResponse(out, 404, "application/json", "{\"error\":\"not found\"}")
                    return
                }
            }
            writeResponse(out, 200, "application/json; charset=utf-8", result.toString())
        } catch (e: Exception) {
            writeResponse(out, 500, "application/json", "{\"error\":\"${e.message}\"}")
        }
    }
}
