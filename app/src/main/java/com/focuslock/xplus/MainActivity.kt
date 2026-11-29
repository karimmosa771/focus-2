package com.focuslock.xplus

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject

class MainActivity : Activity() {
    private val bg = Color.parseColor("#0b1120")
    private val panel = Color.parseColor("#131c31")
    private val green = Color.parseColor("#10b981")
    private val dim = Color.parseColor("#94a3b8")
    private var web: WebView? = null

    private fun dp(x: Int) = (x * resources.displayMetrics.density).toInt()
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Prefs.init(this)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        render()
    }

    override fun onResume() {
        super.onResume()
        if (Prefs.host.isNotEmpty() && Prefs.pin.isNotEmpty()) startSync()
    }

    private fun render() {
        web = null
        if (Prefs.host.isEmpty() || Prefs.pin.isEmpty()) setup() else main()
    }

    private fun startSync() {
        try { startForegroundService(Intent(this, SyncService::class.java)) } catch (_: Exception) {}
    }

    private fun tv(t: String, size: Float, color: Int) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color); setPadding(0, dp(6), 0, dp(6))
    }

    private fun edit(hint: String) = EditText(this).apply {
        this.hint = hint; setTextColor(Color.WHITE); setHintTextColor(dim); setBackgroundColor(panel); setPadding(dp(12), dp(12), dp(12), dp(12))
    }

    private fun button(t: String, onClick: () -> Unit) = Button(this).apply {
        text = t; setTextColor(green); setBackgroundColor(panel); setOnClickListener { onClick() }
    }

    private fun root(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setBackgroundColor(bg); layoutDirection = View.LAYOUT_DIRECTION_RTL
    }

    // ---------- شاشة الربط ----------
    private fun setup() {
        val box = root().apply { setPadding(dp(20), dp(48), dp(20), dp(20)) }
        box.addView(tv("📱 FocusLock XPLUS", 24f, green))
        box.addView(tv("افتح البرنامج على الكمبيوتر ← أيقونة 📱 ربط الهاتف، وانسخ العنوان والـ PIN.", 13f, dim))
        val e1 = edit("عنوان الكمبيوتر — مثال: 192.168.1.5:47655")
        val e2 = edit("كود PIN (6 أرقام)").apply { inputType = InputType.TYPE_CLASS_NUMBER }
        val status = tv("", 13f, Color.parseColor("#f59e0b"))
        box.addView(e1); box.addView(e2)
        box.addView(button("🔗 اتصال") {
            val h = e1.text.toString().trim().removePrefix("http://").removePrefix("https://").trimEnd('/')
            val host = if (h.contains(":")) h else "$h:47655"
            val pin = e2.text.toString().trim()
            if (h.isEmpty() || pin.isEmpty()) { status.text = "اكتب العنوان والـ PIN"; return@button }
            status.text = "جاري الاتصال..."
            Thread {
                val oldHost = Prefs.host; val oldPin = Prefs.pin
                Prefs.host = host; Prefs.pin = pin
                val err = try { Api.call("/api/status"); null }
                catch (e: SecurityException) { "كود الـ PIN غلط" }
                catch (e: Exception) { "مقدرتش أوصل للكمبيوتر (نفس الواي فاي؟ البرنامج شغّال؟ الفايروول مفتوح؟)" }
                runOnUiThread {
                    if (err != null) { Prefs.host = oldHost; Prefs.pin = oldPin; status.text = "⚠ $err" }
                    else { startSync(); render() }
                }
            }.start()
        })
        box.addView(status)
        setContentView(box)
    }

    // ---------- الشاشة الرئيسية (نفس واجهة الكمبيوتر عبر WebView) ----------
    private fun main() {
        val box = root()
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setBackgroundColor(panel) }
        bar.addView(button("🔑 الصلاحيات") { permsDialog() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(button("📚 تطبيقات مسموحة") { allowedDialog() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(button("🔌 فصل") { disconnect() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val w = WebView(this)
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.setBackgroundColor(bg)
        w.webViewClient = object : WebViewClient() {
            override fun onPageFinished(v: WebView, url: String?) {
                val pin = JSONObject.quote(Prefs.pin)
                v.evaluateJavascript("try{localStorage.setItem('fl_pin',$pin);if(typeof PIN!=='undefined'&&PIN!==$pin){PIN=$pin;load();}}catch(e){}", null)
            }
        }
        w.loadUrl(Prefs.base() + "/")
        web = w
        box.addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(w, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(box)
        startSync()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val w = web
        if (w != null && w.canGoBack()) w.goBack() else super.onBackPressed()
    }

    private fun disconnect() {
        AlertDialog.Builder(this).setTitle("فصل الموبايل عن الكمبيوتر؟")
            .setPositiveButton("فصل") { _, _ ->
                stopService(Intent(this, SyncService::class.java))
                Prefs.host = ""; Prefs.pin = ""
                render()
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun permsDialog() {
        val items = arrayOf(
            "1) تفعيل قفل التطبيقات وقت المذاكرة (Accessibility)",
            "2) السماح بحجب النت (VPN)",
            "3) استثناء البطارية (عشان الاتصال يفضل شغال)",
            "4) إعدادات الإشعارات (للأذان)"
        )
        AlertDialog.Builder(this).setTitle("الصلاحيات المطلوبة").setItems(items) { _, i ->
            when (i) {
                0 -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                1 -> {
                    val p = VpnService.prepare(this)
                    if (p != null) startActivityForResult(p, 77) else toast("✔ صلاحية VPN مفعّلة")
                }
                2 -> try {
                    startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
                } catch (e: Exception) {
                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
                3 -> startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }
        }.show()
    }

    @Suppress("DEPRECATION")
    private fun allowedDialog() {
        val pm = packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }
            .filter { it.first != packageName }
            .sortedBy { it.second.lowercase() }
        val names = apps.map { it.second }.toTypedArray()
        val checked = BooleanArray(apps.size) { Prefs.allowed.contains(apps[it].first) }
        AlertDialog.Builder(this).setTitle("التطبيقات المسموحة وقت المذاكرة")
            .setMultiChoiceItems(names, checked) { _, i, c -> checked[i] = c }
            .setPositiveButton("حفظ") { _, _ ->
                Prefs.allowed = apps.indices.filter { checked[it] }.map { apps[it].first }.toSet()
                toast("✔ اتحفظ")
            }
            .setNegativeButton("إلغاء", null).show()
    }
}
