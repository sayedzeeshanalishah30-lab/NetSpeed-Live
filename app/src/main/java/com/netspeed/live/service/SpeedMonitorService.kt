package com.netspeed.live.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.netspeed.live.R
import com.netspeed.live.data.PrefsManager
import com.netspeed.live.model.SpeedSnapshot
import com.netspeed.live.ui.MainActivity
import com.netspeed.live.util.DataUsageTracker
import com.netspeed.live.util.IconGenerator
import com.netspeed.live.util.SpeedFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Foreground service that samples TrafficStats every second and displays a dynamic
 * bitmap speed icon in the status bar plus detailed Download/Upload and daily usage
 * metrics inside the expanded notification shade.
 */
class SpeedMonitorService : Service() {

    private lateinit var prefs: PrefsManager
    private lateinit var notificationManager: NotificationManager
    private lateinit var tracker: DataUsageTracker
    private lateinit var iconGenerator: IconGenerator

    private val handler = Handler(Looper.getMainLooper())
    private var isScreenInteractive = true
    private var isMonitoring = false

    private val updateRunnable = object : Runnable {
        override fun run() {
            if (!isMonitoring) return

            val sample = tracker.sample()
            _speedFlow.value = SpeedSnapshot(
                isRunning = true,
                downloadBytesPerSec = sample.downloadBytesPerSec,
                uploadBytesPerSec = sample.uploadBytesPerSec,
                totalBytesPerSec = sample.totalBytesPerSec,
                wifiBytesToday = sample.wifiBytesToday,
                mobileBytesToday = sample.mobileBytesToday,
                networkLabel = sample.networkLabel
            )

            notificationManager.notify(NOTIFICATION_ID, buildNotification(sample))
            handler.postDelayed(this, UPDATE_INTERVAL_MS)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenInteractive = false
                    handler.removeCallbacks(updateRunnable)
                }
                Intent.ACTION_SCREEN_ON -> {
                    isScreenInteractive = true
                    if (isMonitoring) {
                        // Record bytes used while screen was off without creating a speed spike.
                        tracker.accumulateWithoutSpeed()
                        handler.removeCallbacks(updateRunnable)
                        handler.post(updateRunnable)
                    }
                }
                ACTION_RESET_USAGE -> {
                    tracker.resetTodayUsage()
                    val sample = tracker.sample()
                    _speedFlow.value = _speedFlow.value.copy(
                        wifiBytesToday = sample.wifiBytesToday,
                        mobileBytesToday = sample.mobileBytesToday
                    )
                    if (isMonitoring) {
                        notificationManager.notify(NOTIFICATION_ID, buildNotification(sample))
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = PrefsManager(this)
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        tracker = DataUsageTracker(this, prefs)
        iconGenerator = IconGenerator()
        createNotificationChannel()

        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        isScreenInteractive = powerManager.isInteractive

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(ACTION_RESET_USAGE)
        }
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopMonitoring()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_RESET_USAGE -> {
                tracker.resetTodayUsage()
                val sample = tracker.sample()
                _speedFlow.value = _speedFlow.value.copy(
                    wifiBytesToday = sample.wifiBytesToday,
                    mobileBytesToday = sample.mobileBytesToday
                )
                if (isMonitoring) {
                    notificationManager.notify(NOTIFICATION_ID, buildNotification(sample))
                    return START_STICKY
                }
                return START_NOT_STICKY
            }
            else -> {
                startMonitoring()
                return START_STICKY
            }
        }
    }

    private fun startMonitoring() {
        prefs.isServiceEnabled = true
        tracker.resetBaseline()

        val initialSample = DataUsageTracker.Sample(
            downloadBytesPerSec = 0L,
            uploadBytesPerSec = 0L,
            totalBytesPerSec = 0L,
            wifiBytesToday = prefs.wifiBytesToday,
            mobileBytesToday = prefs.mobileBytesToday,
            networkLabel = "Connected"
        )

        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(initialSample),
            foregroundType
        )

        isMonitoring = true
        _speedFlow.value = SpeedSnapshot(
            isRunning = true,
            wifiBytesToday = initialSample.wifiBytesToday,
            mobileBytesToday = initialSample.mobileBytesToday,
            networkLabel = initialSample.networkLabel
        )

        handler.removeCallbacks(updateRunnable)
        if (isScreenInteractive) {
            handler.postDelayed(updateRunnable, UPDATE_INTERVAL_MS)
        }
    }

    private fun stopMonitoring() {
        isMonitoring = false
        handler.removeCallbacks(updateRunnable)
        prefs.isServiceEnabled = false
        _speedFlow.value = SpeedSnapshot(
            isRunning = false,
            wifiBytesToday = prefs.wifiBytesToday,
            mobileBytesToday = prefs.mobileBytesToday,
            networkLabel = "Stopped"
        )
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun buildNotification(sample: DataUsageTracker.Sample): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, SpeedMonitorService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val totalText = SpeedFormatter.formatSpeed(sample.totalBytesPerSec)
        val downText = SpeedFormatter.formatSpeed(sample.downloadBytesPerSec)
        val upText = SpeedFormatter.formatSpeed(sample.uploadBytesPerSec)
        val wifiText = SpeedFormatter.formatDataUsage(sample.wifiBytesToday)
        val mobileText = SpeedFormatter.formatDataUsage(sample.mobileBytesToday)

        val expandedView = RemoteViews(packageName, R.layout.notification_speed_expanded).apply {
            setTextViewText(R.id.tvNotifTotalSpeed, totalText)
            setTextViewText(R.id.tvNotifNetworkLabel, sample.networkLabel)
            setTextViewText(R.id.tvNotifDownload, downText)
            setTextViewText(R.id.tvNotifUpload, upText)
            setTextViewText(R.id.tvNotifWifiUsage, wifiText)
            setTextViewText(R.id.tvNotifMobileUsage, mobileText)
        }

        val icon = iconGenerator.getIcon(sample.totalBytesPerSec)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(icon)
            .setContentTitle(getString(R.string.notif_title_format, totalText))
            .setContentText(getString(R.string.notif_compact_format, downText, upText))
            .setSubText(sample.networkLabel)
            .setCustomBigContentView(expandedView)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setContentIntent(openAppPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(
                R.drawable.ic_stop,
                getString(R.string.action_stop),
                stopPendingIntent
            )
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
                setSound(null, null)
                enableLights(false)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(updateRunnable)
        isMonitoring = false
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: IllegalArgumentException) {
            // Receiver was already unregistered.
        }
        if (_speedFlow.value.isRunning) {
            _speedFlow.value = _speedFlow.value.copy(isRunning = false, networkLabel = "Stopped")
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "netspeed_live_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.netspeed.live.action.START"
        const val ACTION_STOP = "com.netspeed.live.action.STOP"
        const val ACTION_RESET_USAGE = "com.netspeed.live.action.RESET_USAGE"
        private const val UPDATE_INTERVAL_MS = 1000L

        private val _speedFlow = MutableStateFlow(SpeedSnapshot())
        val speedFlow: StateFlow<SpeedSnapshot> = _speedFlow.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, SpeedMonitorService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, SpeedMonitorService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun resetUsage(context: Context) {
            val prefs = PrefsManager(context)
            prefs.resetDailyUsage(DataUsageTracker.todayString())
            if (_speedFlow.value.isRunning) {
                val intent = Intent(context, SpeedMonitorService::class.java).apply {
                    action = ACTION_RESET_USAGE
                }
                context.startService(intent)
            } else {
                _speedFlow.value = _speedFlow.value.copy(
                    wifiBytesToday = 0L,
                    mobileBytesToday = 0L
                )
            }
        }
    }
}
