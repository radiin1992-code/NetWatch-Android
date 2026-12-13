package com.radin.netwatch

import android.Manifest
import android.app.AppOpsManager
import android.app.AlertDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.TrafficStats
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class MainActivity : android.app.Activity() {
    private val worker = Executors.newSingleThreadScheduledExecutor()
    private val prefs by lazy { getSharedPreferences("netwatch_settings", Context.MODE_PRIVATE) }
    private lateinit var status: TextView
    private lateinit var todayValue: TextView
    private lateinit var weekValue: TextView
    private lateinit var monthValue: TextView
    private lateinit var wifiValue: TextView
    private lateinit var mobileValue: TextView
    private lateinit var speedValue: TextView
    private lateinit var appsContainer: LinearLayout
    private lateinit var alertValue: TextView
    private var lastRx = TrafficStats.getTotalRxBytes()
    private var lastTx = TrafficStats.getTotalTxBytes()
    private var lastAt = System.currentTimeMillis()
    @Volatile private var refreshRunning = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(10, 17, 29)
        window.navigationBarColor = Color.rgb(10, 17, 29)
        createNotificationChannel()
        buildUi()
        refresh()
        worker.scheduleAtFixedRate({ runOnUiThread { updateSpeed() } }, 1, 1, TimeUnit.SECONDS)
    }

    override fun onResume() {
        super.onResume()
        if (::status.isInitialized) refresh()
    }

    private fun buildUi() {
        window.statusBarColor = Color.rgb(8, 15, 27)
        window.navigationBarColor = Color.rgb(8, 15, 27)
        val scroll = ScrollView(this).apply { isFillViewport = true; clipToPadding = false }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 24, 20, 32)
            setBackgroundColor(Color.rgb(8, 15, 27))
        }
        scroll.addView(root)
        setContentView(scroll)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(label("NETWATCH", 25, Color.WHITE, true))
        brand.addView(label("کنترل هوشمند مصرف اینترنت", 13, Color.rgb(147, 164, 187), false))
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(label("● LIVE", 12, Color.rgb(93, 224, 177), true).apply {
            setPadding(12, 8, 12, 8); background = rounded(Color.rgb(20, 57, 55), 30)
        })
        root.addView(header)
        status = label("در حال آماده‌سازی…", 12, Color.rgb(151, 174, 197), false).apply { setPadding(0, 15, 0, 14) }
        root.addView(status)

        root.addView(section("نمای کلی مصرف"))
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 19, 20, 20)
            background = rounded(Color.rgb(20, 42, 59), 24)
        }
        hero.addView(label("مجموع مصرف امروز", 13, Color.rgb(177, 197, 216), false))
        todayValue = label("—", 34, Color.rgb(106, 231, 183), true).apply { setPadding(0, 7, 0, 4) }
        hero.addView(todayValue)
        hero.addView(label("دانلود + آپلود  •  Wi-Fi و داده همراه", 11, Color.rgb(145, 169, 191), false))
        root.addView(hero, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 10 })

        val periods = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        weekValue = miniCard("این هفته")
        monthValue = miniCard("این ماه")
        periods.addView(weekValue, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = 6 })
        periods.addView(monthValue, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = 6 })
        root.addView(periods)

        root.addView(section("شبکه و سرعت"))
        val networkRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        wifiValue = infoCard("WI-FI", "در انتظار دسترسی")
        mobileValue = infoCard("داده همراه", "در انتظار دسترسی")
        networkRow.addView(wifiValue, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = 6 })
        networkRow.addView(mobileValue, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = 6 })
        root.addView(networkRow)
        speedValue = infoCard("سرعت دانلود / آپلود", "در حال اندازه‌گیری…")
        root.addView(speedValue)

        root.addView(section("کنترل مصرف"))
        alertValue = infoCard("سقف روزانه", alertDescription())
        root.addView(alertValue)
        root.addView(primaryButton("تنظیم هشدار مصرف", "تنظیم سقف روزانه") { showLimitDialog() })

        root.addView(section("ابزارهای سریع"))
        root.addView(actionButton("شروع شمارنده شناور", "نمایش مصرف روی برنامه‌های دیگر") { enableFloatingMonitor() })
        root.addView(actionButton("توقف شمارنده شناور", "خاموش‌کردن پنجره شناور") {
            stopService(Intent(this@MainActivity, UsageMonitorService::class.java))
            Toast.makeText(this@MainActivity, "شمارنده متوقف شد", Toast.LENGTH_SHORT).show()
        })
        root.addView(actionButton("به‌روزرسانی آمار", "دریافت تازه‌ترین آمار اندروید") { refresh() })
        root.addView(actionButton("دسترسی آمار برنامه‌ها", "فعال‌سازی Usage Access") {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        })

        root.addView(section("برنامه‌های پرمصرف امروز"))
        root.addView(label("بر پایه آمار شبکه‌ای که اندروید در اختیار برنامه می‌گذارد.", 11, Color.rgb(143, 161, 184), false))
        appsContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(appsContainer)

        root.addView(section("NetWatch Pro"))
        root.addView(planCard("FREE", "رایگان", "مصرف روزانه و دوره‌ای • سرعت شبکه • هشدار مصرف • شمارنده شناور", Color.rgb(23, 48, 62)))
        root.addView(planCard("PRO", "امکانات حرفه‌ای", "گزارش پیشرفته • خروجی CSV • تاریخچه بلندمدت • تجربه بدون تبلیغ", Color.rgb(40, 38, 72)))
        root.addView(primaryButton("آشنایی با نسخه Pro", "جزئیات امکانات و وضعیت خرید") { showProInfo() })

        root.addView(section("گزارش و پشتیبانی"))
        root.addView(actionButton("اشتراک‌گذاری گزارش", "ارسال خلاصه مصرف امروز، هفته و ماه") { shareUsageReport() })
        root.addView(actionButton("راهنما و حریم خصوصی", "نحوه دسترسی‌ها و کارکرد برنامه") { showSettingsInfo() })
        root.addView(label("تبلیغات واقعی و پرداخت Pro هنوز فعال نشده‌اند. برای فعال‌سازی امن آن‌ها به حساب ناشر، شناسه‌های معتبر و تنظیمات حریم خصوصی نیاز است.", 11, Color.rgb(153, 169, 190), false).apply {
            setPadding(14, 14, 14, 14)
            background = rounded(Color.rgb(28, 35, 54), 16)
        })
        root.addView(label("اطلاعات مصرف از سرویس‌های خود اندروید خوانده می‌شود؛ ممکن است به‌دلیل محدودیت سازنده یا تأخیر سیستم دقیقاً لحظه‌ای نباشد.", 10, Color.rgb(115, 135, 158), false).apply { setPadding(2, 18, 2, 0) })
    }

    private fun rounded(color: Int, radius: Int): android.graphics.drawable.GradientDrawable =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
        }

    private fun primaryButton(title: String, subtitle: String, action: () -> Unit): View =
        actionButton(title, subtitle, action, true)

    private fun actionButton(title: String, subtitle: String, action: () -> Unit, primary: Boolean = false): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 14, 16, 14)
            background = rounded(if (primary) Color.rgb(27, 91, 83) else Color.rgb(21, 33, 49), 17)
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }
        box.addView(label(title, 14, Color.WHITE, true))
        box.addView(label(subtitle, 11, Color.rgb(165, 184, 203), false).apply { setPadding(0, 4, 0, 0) })
        box.layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 8 }
        return box
    }


    private fun planCard(tag: String, title: String, details: String, color: Int): TextView =
        label("$tag   •   $title\n$details", 14, Color.WHITE, true).apply {
            setPadding(18, 18, 18, 18)
            background = rounded(color, 19)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 9 }
        }

    private fun showProInfo() {
        AlertDialog.Builder(this)
            .setTitle("NetWatch Pro")
            .setMessage("امکانات برنامه‌ریزی‌شده Pro:\\n\\n• گزارش‌ها و نمودارهای پیشرفته\\n• تاریخچه طولانی‌تر مصرف\\n• خروجی CSV و گزارش قابل اشتراک\\n• ابزارک‌ها و هشدارهای بیشتر\\n• تجربه بدون تبلیغات\\n\\nخرید واقعی هنوز فعال نشده است؛ چون به حساب توسعه‌دهنده، محصول پرداختی و تأیید فروشگاه نیاز دارد. در این نسخه هیچ پرداختی از تو دریافت نمی‌شود.")
            .setPositiveButton("متوجه شدم", null)
            .show()
    }

    private fun shareUsageReport() {
        if (!hasUsageAccess()) {
            Toast.makeText(this, "اول دسترسی آمار مصرف را فعال کن", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            return
        }
        worker.execute {
            val now = System.currentTimeMillis()
            val today = combinedBytes(startOfDay(), now)
            val week = combinedBytes(startOfWeek(), now)
            val month = combinedBytes(startOfMonth(), now)
            val report = "NetWatch — گزارش مصرف اینترنت\\nامروز: ${formatBytes(today)}\\nاین هفته: ${formatBytes(week)}\\nاین ماه: ${formatBytes(month)}\\nزمان گزارش: ${Date()}"
            runOnUiThread {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "گزارش مصرف اینترنت NetWatch")
                    putExtra(Intent.EXTRA_TEXT, report)
                }
                startActivity(Intent.createChooser(send, "اشتراک‌گذاری گزارش"))
            }
        }
    }

    private fun showSettingsInfo() {
        AlertDialog.Builder(this)
            .setTitle("تنظیمات و راهنما")
            .setMessage("• برای آمار برنامه‌ها، Usage Access را فعال کن.\\n• برای شمارنده روی برنامه‌های دیگر، اجازه نمایش روی سایر برنامه‌ها را بده.\\n• شمارنده شناور با لمس نوار خاموش می‌شود.\\n• محدودیت‌های باتری MIUI ممکن است سرویس پس‌زمینه را متوقف کند؛ در صورت نیاز اجازه اجرای پس‌زمینه را برای NetWatch فعال کن.\\n• داده‌ها روی همین دستگاه خوانده می‌شوند و به سرور ارسال نمی‌شوند.")
            .setPositiveButton("باشه", null)
            .show()
    }
\n    private fun label(text: String, size: Int, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.START
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
        }

    private fun section(title: String) = label(title, 16, Color.WHITE, true).apply { setPadding(0, 22, 0, 10) }
    private fun valueCard() = label("—", 30, Color.rgb(102, 210, 170), true).apply {
        setPadding(18, 20, 18, 20); setBackgroundColor(Color.rgb(22, 37, 54))
    }
    private fun miniCard(title: String) = label("$title\n—", 17, Color.WHITE, true).apply {
        setPadding(15, 17, 15, 17); background = rounded(Color.rgb(22, 37, 54), 18)
    }
    private fun infoCard(title: String, value: String) = label("$title\n$value", 15, Color.WHITE, true).apply {
        setPadding(14, 15, 14, 15); background = rounded(Color.rgb(22, 37, 54), 17)
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 8 }
    }
    private fun appCard(title: String, value: String) = label("$title\n$value", 14, Color.WHITE, false).apply {
        setPadding(14, 12, 14, 12)
        background = rounded(Color.rgb(22, 37, 54), 15)
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 7 }
    }

    private fun hasUsageAccess(): Boolean {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        val mode = ops.checkOpNoThrow("android:get_usage_stats", Process.myUid(), packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun queryBytes(type: Int, start: Long, end: Long): Long? {
        return try {
            val manager = getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
            @Suppress("DEPRECATION")
            val stats = manager.querySummary(type, null, start, end)
            var total = 0L
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                total += bucket.rxBytes + bucket.txBytes
            }
            stats.close()
            total
        } catch (_: Exception) { null }
    }

    private fun combinedBytes(start: Long, end: Long): Long? {
        val wifi = queryBytes(ConnectivityManager.TYPE_WIFI, start, end)
        val mobile = queryBytes(ConnectivityManager.TYPE_MOBILE, start, end)
        if (wifi == null && mobile == null) return null
        return (wifi ?: 0L) + (mobile ?: 0L)
    }

    private fun appBytes(type: Int, uid: Int, start: Long, end: Long): Long? {
        return try {
            val manager = getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
            @Suppress("DEPRECATION")
            val stats = manager.queryDetailsForUid(type, null, start, end, uid)
            var total = 0L
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                total += bucket.rxBytes + bucket.txBytes
            }
            stats.close()
            total
        } catch (_: Exception) { null }
    }

    private fun startOfDay(): Long {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun startOfWeek(): Long {
        val c = Calendar.getInstance()
        c.set(Calendar.DAY_OF_WEEK, c.firstDayOfWeek)
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    private fun startOfMonth(): Long {
        return Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun formatBytes(bytes: Long?): String {
        if (bytes == null || bytes < 0) return "نامشخص"
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var n = bytes.toDouble()
        var i = -1
        do { n /= 1024.0; i++ } while (n >= 1024 && i < units.lastIndex)
        return "${DecimalFormat("0.##", DecimalFormatSymbols(Locale.US)).format(n)} ${units[i]}"
    }

    private fun alertDescription(): String {
        val limit = prefs.getLong("daily_limit_bytes", 0L)
        return if (limit <= 0L) "غیرفعال" else "هشدار در ${formatBytes(limit)}"
    }

    private fun showLimitDialog() {
        val input = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            hint = "مثلاً 500 (مگابایت)"
            setText(if (prefs.getLong("daily_limit_bytes", 0L) > 0) (prefs.getLong("daily_limit_bytes", 0L) / (1024L * 1024L)).toString() else "")
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 8, 24, 0)
            addView(label("سقف مصرف روزانه بر حسب مگابایت را وارد کن. برای خاموش کردن، صفر بگذار.", 13, Color.DKGRAY, false))
            addView(input)
        }
        AlertDialog.Builder(this)
            .setTitle("هشدار مصرف")
            .setView(box)
            .setNegativeButton("لغو", null)
            .setNeutralButton("خاموش کردن") { _, _ ->
                prefs.edit().putLong("daily_limit_bytes", 0L).apply()
                alertValue.text = "سقف مصرف\nغیرفعال"
            }
            .setPositiveButton("ذخیره") { _, _ ->
                val mb = input.text.toString().toLongOrNull() ?: 0L
                val bytes = (mb.coerceAtLeast(0L) * 1024L * 1024L)
                prefs.edit().putLong("daily_limit_bytes", bytes).apply()
                alertValue.text = "سقف مصرف\n${alertDescription()}"
                refresh()
            }.show()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel("usage_alerts", "هشدار مصرف اینترنت", NotificationManager.IMPORTANCE_DEFAULT)
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    @Suppress("DEPRECATION")
    private fun sendLimitNotification(used: Long, limit: Long) {
        val openApp = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            android.app.Notification.Builder(this, "usage_alerts")
        else android.app.Notification.Builder(this)
        val notification = builder.setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("هشدار مصرف NetWatch")
            .setContentText("مصرف امروز به ${formatBytes(used)} رسید (سقف ${formatBytes(limit)})")
            .setContentIntent(openApp).setAutoCancel(true).build()
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(1001, notification)
    }

    private fun checkDailyLimit(used: Long?) {
        if (used == null) return
        val limit = prefs.getLong("daily_limit_bytes", 0L)
        if (limit <= 0L || used < limit) return
        val todayKey = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        if (prefs.getString("last_alert_day", "") != todayKey) {
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 41)
                return
            }
            prefs.edit().putString("last_alert_day", todayKey).apply()
            sendLimitNotification(used, limit)
        }
    }

    private fun refresh() {
        if (refreshRunning) return
        if (!hasUsageAccess()) {
            status.text = "برای آمار مصرف، دسترسی Usage Access را فعال کن."
            todayValue.text = "دسترسی لازم است"
            weekValue.text = "این هفته\n—"; monthValue.text = "این ماه\n—"
            wifiValue.text = "Wi-Fi\nدسترسی لازم است"
            mobileValue.text = "داده همراه\nدسترسی لازم است"
            appsContainer.removeAllViews()
            appsContainer.addView(appCard("دسترسی لازم است", "برای مشاهده مصرف هر برنامه Usage Access را فعال کن."))
            return
        }
        refreshRunning = true
        status.text = "در حال خواندن آمار دستگاه…"
        worker.execute {
            val now = System.currentTimeMillis()
            val todayStart = startOfDay()
            val today = combinedBytes(todayStart, now)
            val week = combinedBytes(startOfWeek(), now)
            val month = combinedBytes(startOfMonth(), now)
            val wifi = queryBytes(ConnectivityManager.TYPE_WIFI, todayStart, now)
            val mobile = queryBytes(ConnectivityManager.TYPE_MOBILE, todayStart, now)
            val apps = mutableListOf<Pair<String, Long>>()
            try {
                @Suppress("DEPRECATION")
                val installed = packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
                for (info in installed) {
                    if (info.uid < 10000 || info.packageName == packageName) continue
                    val w = appBytes(ConnectivityManager.TYPE_WIFI, info.uid, todayStart, now)
                    val m = appBytes(ConnectivityManager.TYPE_MOBILE, info.uid, todayStart, now)
                    if (w == null && m == null) continue
                    val total = (w ?: 0L) + (m ?: 0L)
                    if (total > 0L) {
                        val name = try { packageManager.getApplicationLabel(info).toString() } catch (_: Exception) { info.packageName }
                        apps.add(name to total)
                    }
                }
            } catch (_: Exception) { }
            val topApps = apps.sortedByDescending { it.second }.take(12)
            runOnUiThread {
                todayValue.text = formatBytes(today)
                weekValue.text = "این هفته\n${formatBytes(week)}"
                monthValue.text = "این ماه\n${formatBytes(month)}"
                wifiValue.text = "Wi-Fi\n${formatBytes(wifi)}"
                mobileValue.text = "داده همراه\n${formatBytes(mobile)}"
                alertValue.text = "سقف مصرف\n${alertDescription()}"
                appsContainer.removeAllViews()
                if (topApps.isEmpty()) {
                    appsContainer.addView(appCard("هنوز آماری موجود نیست", "اگر دسترسی را تازه فعال کردی، کمی صبر کن و دوباره به‌روزرسانی کن."))
                } else {
                    topApps.forEachIndexed { index, item ->
                        appsContainer.addView(appCard("${index + 1}. ${item.first}", formatBytes(item.second)))
                    }
                }
                status.text = "آخرین به‌روزرسانی: ${SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())}"
                checkDailyLimit(today)
                refreshRunning = false
            }
        }
    }

    private fun enableFloatingMonitor() {
        if (!hasUsageAccess()) {
            Toast.makeText(this, "اول دسترسی آمار مصرف را فعال کن", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "اجازه نمایش روی برنامه‌های دیگر را فعال کن", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:$packageName")))
            return
        }
        val monitorPrefs = getSharedPreferences("netwatch_monitor", Context.MODE_PRIVATE)
        if (monitorPrefs.getLong(UsageMonitorService.KEY_START, 0L) == 0L) {
            monitorPrefs.edit().putLong(UsageMonitorService.KEY_START, System.currentTimeMillis()).apply()
        }
        val intent = Intent(this, UsageMonitorService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
        Toast.makeText(this, "شمارنده شناور فعال شد", Toast.LENGTH_SHORT).show()
    }

    private fun updateSpeed() {
        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        val now = System.currentTimeMillis()
        if (rx >= 0 && tx >= 0 && lastRx >= 0 && lastTx >= 0) {
            val seconds = ((now - lastAt).coerceAtLeast(1)) / 1000.0
            val down = ((rx - lastRx).coerceAtLeast(0) / seconds).toLong()
            val up = ((tx - lastTx).coerceAtLeast(0) / seconds).toLong()
            speedValue.text = "دانلود / آپلود\n${formatBytes(down)}/s  •  ${formatBytes(up)}/s"
        } else {
            speedValue.text = "دانلود / آپلود\nشمارنده شبکه در دسترس نیست"
        }
        lastRx = rx; lastTx = tx; lastAt = now
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }
}
