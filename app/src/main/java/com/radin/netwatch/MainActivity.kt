package com.radin.netwatch

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.TrafficStats
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Button
import java.text.DecimalFormat
import java.util.Calendar
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class MainActivity : android.app.Activity() {
    private val worker = Executors.newSingleThreadScheduledExecutor()
    private lateinit var root: LinearLayout
    private lateinit var status: TextView
    private lateinit var todayValue: TextView
    private lateinit var weekValue: TextView
    private lateinit var monthValue: TextView
    private lateinit var wifiValue: TextView
    private lateinit var mobileValue: TextView
    private lateinit var speedValue: TextView
    private var lastRx = TrafficStats.getTotalRxBytes()
    private var lastTx = TrafficStats.getTotalTxBytes()
    private var lastAt = System.currentTimeMillis()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(10, 17, 29)
        window.navigationBarColor = Color.rgb(10, 17, 29)
        buildUi()
        refresh()
        worker.scheduleAtFixedRate({ runOnUiThread { updateSpeed() } }, 1, 1, TimeUnit.SECONDS)
    }

    private fun buildUi() {
        val scroll = ScrollView(this)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 28, 22, 28)
            setBackgroundColor(Color.rgb(10, 17, 29))
        }
        scroll.addView(root)
        setContentView(scroll)
        root.addView(label("NETWATCH", 27, Color.WHITE, true))
        root.addView(label("نمای کلی مصرف اینترنت", 14, Color.rgb(153, 169, 190), false))
        status = label("در حال آماده‌سازی…", 13, Color.rgb(102, 210, 170), false)
        status.setPadding(0, 18, 0, 18)
        root.addView(status)
        root.addView(section("مصرف امروز"))
        todayValue = valueCard()
        root.addView(todayValue)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        weekValue = miniCard("این هفته")
        monthValue = miniCard("این ماه")
        row.addView(weekValue, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = 7 })
        row.addView(monthValue, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = 7 })
        root.addView(row)
        root.addView(section("تفکیک شبکه"))
        wifiValue = infoCard("Wi-Fi", "در انتظار دسترسی")
        mobileValue = infoCard("داده همراه", "در انتظار دسترسی")
        root.addView(wifiValue); root.addView(mobileValue)
        root.addView(section("سرعت لحظه‌ای"))
        speedValue = infoCard("دانلود / آپلود", "در حال اندازه‌گیری…")
        root.addView(speedValue)
        root.addView(Button(this).apply {
            text = "فعال‌سازی دسترسی آمار مصرف"
            setOnClickListener { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 18 })
        root.addView(Button(this).apply {
            text = "به‌روزرسانی آمار"
            setOnClickListener { refresh() }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 8 })
        root.addView(label("نکته: آمار سیستمی ممکن است با تأخیر به‌روزرسانی شود. برای مشاهده مصرف، دسترسی Usage Access را فعال کن.", 12, Color.rgb(145, 159, 178), false).apply { setPadding(2, 18, 2, 12) })
    }

    private fun label(text: String, size: Int, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            this.text = text; textSize = size.toFloat(); setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.START; textDirection = View.TEXT_DIRECTION_FIRST_STRONG
        }
    private fun section(title: String) = label(title, 16, Color.WHITE, true).apply { setPadding(0, 22, 0, 10) }
    private fun valueCard() = label("—", 30, Color.rgb(102, 210, 170), true).apply {
        setPadding(18, 20, 18, 20); setBackgroundColor(Color.rgb(22, 37, 54))
    }
    private fun miniCard(title: String) = label("$title\n—", 17, Color.WHITE, true).apply {
        setPadding(15, 17, 15, 17); setBackgroundColor(Color.rgb(22, 37, 54))
    }
    private fun infoCard(title: String, value: String) = label("$title\n$value", 15, Color.WHITE, true).apply {
        setPadding(16, 15, 16, 15); setBackgroundColor(Color.rgb(22, 37, 54))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 8 }
    }
    private fun hasUsageAccess(): Boolean {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        val mode = ops.checkOpNoThrow("android:get_usage_stats", Process.myUid(), packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }
    private fun bytesFor(type: Int, start: Long, end: Long): Long = try {
        val manager = getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
        @Suppress("DEPRECATION")
        val stats = manager.querySummary(type, null, start, end)
        var total = 0L
        val bucket = NetworkStats.Bucket()
        while (stats.hasNextBucket()) {
            stats.getNextBucket(bucket); total += bucket.rxBytes + bucket.txBytes
        }
        stats.close(); total
    } catch (_: Exception) { -1L }

    private fun startOf(dayOffset: Int): Long {
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_YEAR, dayOffset)
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }
    private fun formatBytes(bytes: Long): String {
        if (bytes < 0) return "نامشخص"
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var n = bytes.toDouble(); var i = -1
        do { n /= 1024.0; i++ } while (n >= 1024 && i < units.lastIndex)
        return "${DecimalFormat("0.##").format(n)} ${units[i]}"
    }
    private fun refresh() {
        if (!hasUsageAccess()) {
            status.text = "برای آمار روزانه و تفکیک شبکه، Usage Access را فعال کن."
            todayValue.text = "دسترسی لازم است"; weekValue.text = "این هفته\n—"; monthValue.text = "این ماه\n—"
            wifiValue.text = "Wi-Fi\nدسترسی لازم است"; mobileValue.text = "داده همراه\nدسترسی لازم است"
            return
        }
        status.text = "دسترسی آمار فعال است"
        worker.execute {
            val now = System.currentTimeMillis()
            val today = bytesFor(ConnectivityManager.TYPE_WIFI, startOf(0), now) + bytesFor(ConnectivityManager.TYPE_MOBILE, startOf(0), now)
            val weekStart = Calendar.getInstance().apply {
                set(Calendar.DAY_OF_WEEK, firstDayOfWeek); set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val monthStart = Calendar.getInstance().apply {
                set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val week = bytesFor(ConnectivityManager.TYPE_WIFI, weekStart, now) + bytesFor(ConnectivityManager.TYPE_MOBILE, weekStart, now)
            val month = bytesFor(ConnectivityManager.TYPE_WIFI, monthStart, now) + bytesFor(ConnectivityManager.TYPE_MOBILE, monthStart, now)
            val wifi = bytesFor(ConnectivityManager.TYPE_WIFI, startOf(0), now)
            val mobile = bytesFor(ConnectivityManager.TYPE_MOBILE, startOf(0), now)
            runOnUiThread {
                todayValue.text = formatBytes(today); weekValue.text = "این هفته\n${formatBytes(week)}"
                monthValue.text = "این ماه\n${formatBytes(month)}"
                wifiValue.text = "Wi-Fi\n${formatBytes(wifi)}"; mobileValue.text = "داده همراه\n${formatBytes(mobile)}"
            }
        }
    }
    private fun updateSpeed() {
        val rx = TrafficStats.getTotalRxBytes(); val tx = TrafficStats.getTotalTxBytes()
        val now = System.currentTimeMillis()
        if (rx >= 0 && tx >= 0 && lastRx >= 0 && lastTx >= 0) {
            val seconds = ((now - lastAt).coerceAtLeast(1)) / 1000.0
            val down = ((rx - lastRx).coerceAtLeast(0) / seconds).toLong()
            val up = ((tx - lastTx).coerceAtLeast(0) / seconds).toLong()
            speedValue.text = "دانلود / آپلود\n${formatBytes(down)}/s  •  ${formatBytes(up)}/s"
        } else speedValue.text = "دانلود / آپلود\nشمارنده شبکه در دسترس نیست"
        lastRx = rx; lastTx = tx; lastAt = now
    }
    override fun onDestroy() { worker.shutdownNow(); super.onDestroy() }
}
