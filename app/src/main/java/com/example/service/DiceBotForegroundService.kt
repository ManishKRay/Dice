package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * In-process coordinator linking the persistent Foreground Service notification's
 * "Stop Run" button directly back to DiceBotViewModel cleanly with zero broadcasts needed.
 */
object BackgroundRunCoordinator {
    private val _stopRequests = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val stopRequests: SharedFlow<String> = _stopRequests.asSharedFlow()

    fun requestStop(reason: String = "Stopped from background notification") {
        _stopRequests.tryEmit(reason)
    }
}

/**
 * Android 7.0 (API 24) -> Android 16 (API 36) compliant Foreground Service (`dataSync`).
 * Keeps Auto, Bot, and Script loops running reliably when the screen turns off,
 * displays live Profit / Balance / W-L status, and offers a one-tap Stop action.
 */
class DiceBotForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: android.net.wifi.WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_UPDATE
        if (action == ACTION_STOP_FROM_NOTIFICATION) {
            BackgroundRunCoordinator.requestStop("Stopped from notification")
            stopServiceCleanly()
            return START_NOT_STICKY
        }
        if (action == ACTION_STOP_SERVICE) {
            stopServiceCleanly()
            return START_NOT_STICKY
        }

        val modeLabel = intent?.getStringExtra(EXTRA_MODE) ?: "Bot"
        val balanceText = intent?.getStringExtra(EXTRA_BALANCE) ?: "0.00000000"
        val profitText = intent?.getStringExtra(EXTRA_PROFIT) ?: "0.00000000"
        val wins = intent?.getIntExtra(EXTRA_WINS, 0) ?: 0
        val losses = intent?.getIntExtra(EXTRA_LOSSES, 0) ?: 0

        acquireCpuAndWifiLocksSafely()

        val notification = buildNotification(
            modeLabel = modeLabel,
            balanceText = balanceText,
            profitText = profitText,
            wins = wins,
            losses = losses,
        )

        try {
            val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgType)
        } catch (_: Exception) {
            // Gracefully handle OEM restrictions on API 34+ without crashing the app
        }

        return START_STICKY
    }

    private fun buildNotification(
        modeLabel: String,
        balanceText: String,
        profitText: String,
        wins: Int,
        losses: Int,
    ): Notification {
        val pendingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(this, 1001, openIntent, pendingFlags)

        val stopIntent = Intent(this, DiceBotForegroundService::class.java).apply {
            action = ACTION_STOP_FROM_NOTIFICATION
        }
        val stopPending = PendingIntent.getService(this, 1002, stopIntent, pendingFlags)

        val bodyLine = "Bal: $balanceText • Profit: $profitText"
        val bigLine = "Bal: $balanceText\nProfit: $profitText  |  Wins: $wins  Losses: $losses"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("DiceBot • $modeLabel Running (Screen-Off Active)")
            .setContentText(bodyLine)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigLine))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPending)
            .addAction(0, "Stop Run", stopPending)
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "DiceBot Background Runner",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Keeps Auto, Bot, and Script sessions active while screen is off."
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun acquireCpuAndWifiLocksSafely() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm != null) {
                val current = wakeLock
                if (current == null || !current.isHeld) {
                    val lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DiceBot::ScreenOffRunnerLock")
                    lock.setReferenceCounted(false)
                    lock.acquire(12 * 60 * 60 * 1000L)
                    wakeLock = lock
                }
            }
        } catch (_: Exception) {
            // Safe fallback if WakeLock unavailable
        }

        try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
            if (wm != null) {
                val currentWifi = wifiLock
                if (currentWifi == null || !currentWifi.isHeld) {
                    val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        android.net.wifi.WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                    } else {
                        @Suppress("DEPRECATION")
                        android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF
                    }
                    val wLock = wm.createWifiLock(mode, "DiceBot::ScreenOffWifiLock")
                    wLock.setReferenceCounted(false)
                    wLock.acquire()
                    wifiLock = wLock
                }
            }
        } catch (_: Exception) {
            // Safe fallback if WifiLock unavailable
        }
    }

    private fun releaseCpuAndWifiLocksSafely() {
        try {
            wakeLock?.let { if (it.isHeld) it.release() }
            wakeLock = null
        } catch (_: Exception) {
            wakeLock = null
        }
        try {
            wifiLock?.let { if (it.isHeld) it.release() }
            wifiLock = null
        } catch (_: Exception) {
            wifiLock = null
        }
    }

    private fun stopServiceCleanly() {
        releaseCpuAndWifiLocksSafely()
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
            // Ignore
        }
        stopSelf()
    }

    override fun onDestroy() {
        releaseCpuAndWifiLocksSafely()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "dicebot_runner_channel"
        private const val NOTIFICATION_ID = 4201
        private const val ACTION_UPDATE = "com.example.action.UPDATE_RUNNER"
        private const val ACTION_STOP_SERVICE = "com.example.action.STOP_SERVICE"
        private const val ACTION_STOP_FROM_NOTIFICATION = "com.example.action.STOP_FROM_NOTIF"

        private const val EXTRA_MODE = "extra_mode"
        private const val EXTRA_BALANCE = "extra_balance"
        private const val EXTRA_PROFIT = "extra_profit"
        private const val EXTRA_WINS = "extra_wins"
        private const val EXTRA_LOSSES = "extra_losses"

        fun startOrUpdate(
            context: Context,
            modeLabel: String,
            balanceText: String,
            profitText: String,
            wins: Int,
            losses: Int,
        ) {
            try {
                val intent = Intent(context, DiceBotForegroundService::class.java).apply {
                    action = ACTION_UPDATE
                    putExtra(EXTRA_MODE, modeLabel)
                    putExtra(EXTRA_BALANCE, balanceText)
                    putExtra(EXTRA_PROFIT, profitText)
                    putExtra(EXTRA_WINS, wins)
                    putExtra(EXTRA_LOSSES, losses)
                }
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
                // Safe no-op on restricted background starts or JVM unit tests
            }
        }

        fun stop(context: Context) {
            try {
                val intent = Intent(context, DiceBotForegroundService::class.java).apply {
                    action = ACTION_STOP_SERVICE
                }
                context.stopService(intent)
            } catch (_: Exception) {
                // Safe no-op
            }
        }
    }
}
