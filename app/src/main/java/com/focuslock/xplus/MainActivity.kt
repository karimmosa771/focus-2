package com.focuslock.xplus

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var status: TextView
    private lateinit var srvBtn: Button

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Prefs.init(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        buildUi()
        ApiServer.start(this)
        startSync()
    }

    private fun buildUi() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF0B1120.toInt())
            layoutDirection = LinearLayout.LAYOUT_DIRECTION_RTL
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(0xFF131C31.toInt())
            setPadding(8, 8, 8, 8)
        }
        status = TextView(this).apply {
            text = "جاري التحميل..."
            setTextColor(0xFF38BDF8.toInt())
            textSize = 12f
            setPadding(8, 4, 8, 4)
        }
        srvBtn = Button(this).apply {
            text = "🌐 السيرفر"
            setTextColor(0xFF10B981.toInt())
            setBackgroundColor(0xFF1B2742.toInt())
            setOnClickListener { serverDialog() }
        }
        val permBtn = Button(this).apply {
            text = "🔑 الصلاحيات"
            setTextColor(0xFF10B981.toInt())
            setBackgroundColor(0xFF1B2742.toInt())
            setOnClickListener { permsDialog() }
        }
        bar.addView(srvBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(permBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            setBackgroundColor(0xFF0B1120.toInt())
            webViewClient = WebViewClient()
            addJavascriptInterface(Bridge(this@MainActivity), "Android")
        }
        web.loadUrl("http://127.0.0.1:${ApiServer.PORT}/")

        box.addView(bar)
        box.addView(status, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        box.addView(web, LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        setContentView(box)
    }

    private fun startSync() {
        try { startForegroundService(Intent(this, SyncService::class.java)) } catch (_: Exception) {}
    }

    private fun serverDialog() {
        val running = ApiServer.isRunning()
        val ip = ApiServer.ipAddress()
        val msg = if (running)
            "السيرفر شغال على:\nhttp://$ip:${ApiServer.PORT}\n\nأي جهاز على نفس الواي فاي يقدر يفتح العنوان ده."
        else
            "السيرفر متوقف."
        AlertDialog.Builder(this)
            .setTitle("🌐 سيرفر الهاتف")
            .setMessage(msg)
            .setPositiveButton(if (running) "إيقاف" else "تشغيل") { _, _ ->
                if (running) {
                    ApiServer.stop(); toast("تم إيقاف السيرفر")
                } else {
                    val ok = ApiServer.start(this)
                    toast(if (ok) "تم تشغيل السيرفر على المنفذ ${ApiServer.PORT}" else "فشل تشغيل السيرفر")
                }
                refreshStatus()
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun permsDialog() {
        val items = arrayOf(
            "1) تفعيل قفل التطبيقات وقت المذاكرة (Accessibility)",
            "2) السماح بحجب النت (VPN)",
            "3) استثناء البطارية",
            "4) إعدادات الإشعارات"
        )
        AlertDialog.Builder(this).setTitle("الصلاحيات").setItems(items) { _, i ->
            when (i) {
                0 -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                1 -> {
                    val p = VpnService.prepare(this)
                    if (p != null) startActivityForResult(p, 77) else toast("✔ VPN مفعّل")
                }
                2 -> try {
                    startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
                } catch (_: Exception) {
                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
                3 -> startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }
        }.show()
    }

    private fun refreshStatus() {
        val running = ApiServer.isRunning()
        val ip = ApiServer.ipAddress()
        status.text = if (running) "🟢 السيرفر شغال — http://$ip:${ApiServer.PORT}" else "🔴 السيرفر متوقف"
    }

    override fun onResume() { super.onResume(); refreshStatus() }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}

class Bridge(private val act: Activity) {
    @android.webkit.JavascriptInterface
    fun openPerm(kind: String) {
        act.runOnUiThread {
            when (kind) {
                "accessibility" -> act.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                "notifications" -> act.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, act.packageName))
                "battery" -> try {
                    act.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${act.packageName}")))
                } catch (_: Exception) {
                    act.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
                "vpn" -> {
                    val p = VpnService.prepare(act)
                    if (p != null) act.startActivity(p) else Toast.makeText(act, "✔ VPN مفعّل", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
