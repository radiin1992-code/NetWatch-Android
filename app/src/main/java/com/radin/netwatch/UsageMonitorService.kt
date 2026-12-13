package com.radin.netwatch

import android.app.Notification
import android.app.NotificationChannel
import android.app.Service
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import android.provider.Settings
import android.net.ConnectivityManager
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

class UsageMonitorService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var counterView: TextView? = null
    private val prefs by lazy { getSharedPreferences("netwatch_monitor", Context.MODE_PRIVATE) }
    private val tick = object : Runnable {
        override fun run() {
            updateCounter()
            handler.postDelayed(this, 15000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(2201, buildNotification("در حال آماده‌سازی شمارنده…"))
        showOverlay()
        updateCounter()
        handler.postDelayed(tick, 15000L)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (prefs.getLong(KEY_START, 0L) == 0L) {
            prefs.edit().putLong(KEY_START, System.currentTimeMillis()).apply()
        }
        return START_STICKY
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL, "شمارنده دائمی اینترنت", NotificationManager.IMPORTANCE_LOW)
            channel.description = "نمایش جمع مصرف اینترنت تا زمان خاموش کردن شمارنده"
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    @Suppress("DEPRECATION")
    private fun buildNotification(message: String): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, CHANNEL)
        else Notification.Builder(this)
        return builder.setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("NetWatch فعال است")
            .setContentText(message)
            .setOngoing(true)
            .build()
    }

    @Suppress("DEPRECATION")
    private fun showOverlay() {
        if (!Settings.canDrawOverlays(this)) return
        try {
            windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
            val view = TextView(this).apply {
                text = "NetWatch • در حال محاسبه…  ×"
                textSize = 13f
                setTextColor(Color.WHITE)
                setPadding(16, 10, 16, 10)
                setBackgroundColor(Color.rgb(25, 38, 55))
                elevation = 12f
                setOnClickListener {
                    startService(Intent(this@UsageMonitorService, UsageMonitorService::class.java).setAction(ACTION_STOP))
                }
            }
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = 38
            }
            counterView = view
            windowManager?.addView(view, params)
        } catch (_: Exception) {
            counterView = null
        }
    }

    private fun queryTotalSince(start: Long): Long? {
        return try {
            val manager = getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
            var total = 0L
            var gotAny = false
            for (type in intArrayOf(ConnectivityManager.TYPE_WIFI, ConnectivityManager.TYPE_MOBILE)) {
                try {
                    @Suppress("DEPRECATION")
                    val stats = manager.querySummary(type, null, start, System.currentTimeMillis())
                    val bucket = NetworkStats.Bucket()
                    while (stats.hasNextBucket()) {
                        stats.getNextBucket(bucket)
                        total += bucket.rxBytes + bucket.txBytes
                        gotAny = true
                    }
                    stats.close()
                } catch (_: Exception) { }
            }
            if (gotAny) total else null
        } catch (_: Exception) { null }
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var index = -1
        do { value /= 1024.0; index++ } while (value >= 1024.0 && index < units.lastIndex)
        return DecimalFormat("0.##", DecimalFormatSymbols(Locale.US)).format(value) + " " + units[index]
    }

    private fun updateCounter() {
        val start = prefs.getLong(KEY_START, System.currentTimeMillis())
        val total = queryTotalSince(start)
        val message = if (total == null) "آمار در دسترس نیست؛ دسترسی Usage را بررسی کن"
            else "مصرف کل: ${formatBytes(total)}  •  برای خاموش کردن لمس کن"
        counterView?.text = "NetWatch  |  $message"
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        manager.notify(2201, buildNotification(message))
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        try { counterView?.let { windowManager?.removeView(it) } } catch (_: Exception) { }
        counterView = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.radin.netwatch.STOP_MONITOR"
        const val CHANNEL = "persistent_usage_monitor"
        const val KEY_START = "monitor_start_ms"
    }
}