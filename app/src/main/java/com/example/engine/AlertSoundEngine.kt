package com.example.engine

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class AlertSoundProfile(val id: String, val label: String) {
    CHIME("chime", "Chime"),
    DOUBLE_BEEP("double_beep", "Double Beep"),
    ALARM_PULSE("alarm_pulse", "Alarm Pulse"),
    CLASSIC_BELL("classic_bell", "Classic Bell"),
    SILENT("silent", "Silent");

    companion object {
        fun fromId(id: String?): AlertSoundProfile {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: DOUBLE_BEEP
        }
    }
}

enum class AlertVibrationType {
    BIG_HIT,
    TARGET_PROFIT,
    STOP_GUARD,
    CUSTOM_SUGGESTION,
    QUICK_TEST,
}

object AlertSoundEngine {
    const val CHANNEL_ID_BIG_HITS = "dicebot_big_hit_alerts"
    private const val CHANNEL_NAME_BIG_HITS = "DiceBot Big Hits & Guard Alerts"
    private const val NOTIFICATION_ID_BIG_HIT = 9410
    private const val NOTIFICATION_ID_GUARD_STOP = 9411

    private val audioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun playAlert(
        context: Context,
        profile: AlertSoundProfile,
        hapticEnabled: Boolean,
        audibleEnabled: Boolean,
        vibrationType: AlertVibrationType,
    ) {
        if (hapticEnabled) {
            vibratePattern(context, vibrationType)
        }
        if (audibleEnabled && profile != AlertSoundProfile.SILENT) {
            playToneProfile(profile)
        }
    }

    fun playPreview(context: Context, profile: AlertSoundProfile) {
        vibratePattern(context, AlertVibrationType.QUICK_TEST)
        if (profile != AlertSoundProfile.SILENT) {
            playToneProfile(profile)
        }
    }

    private fun playToneProfile(profile: AlertSoundProfile) {
        audioScope.launch {
            var tg: ToneGenerator? = null
            try {
                tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
                when (profile) {
                    AlertSoundProfile.CHIME -> {
                        tg.startTone(ToneGenerator.TONE_PROP_ACK, 180)
                        delay(210L)
                        tg.startTone(ToneGenerator.TONE_PROP_PROMPT, 240)
                        delay(280L)
                    }
                    AlertSoundProfile.DOUBLE_BEEP -> {
                        tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 160)
                        delay(210L)
                        tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 200)
                        delay(250L)
                    }
                    AlertSoundProfile.ALARM_PULSE -> {
                        repeat(3) {
                            tg.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 150)
                            delay(200L)
                        }
                    }
                    AlertSoundProfile.CLASSIC_BELL -> {
                        tg.startTone(ToneGenerator.TONE_SUP_RINGTONE, 360)
                        delay(420L)
                    }
                    AlertSoundProfile.SILENT -> Unit
                }
            } catch (_: Exception) {
                // Ignore audio hardware restrictions or headless test environments
            } finally {
                try {
                    tg?.release()
                } catch (_: Exception) {
                    // Ignore release failure
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun vibratePattern(context: Context, type: AlertVibrationType) {
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator == null || !vibrator.hasVibrator()) return

            val timings = when (type) {
                AlertVibrationType.BIG_HIT -> longArrayOf(0, 90, 60, 140, 60, 200)
                AlertVibrationType.TARGET_PROFIT -> longArrayOf(0, 120, 80, 180)
                AlertVibrationType.STOP_GUARD -> longArrayOf(0, 220, 90, 220)
                AlertVibrationType.CUSTOM_SUGGESTION -> longArrayOf(0, 150, 80, 150, 80, 260)
                AlertVibrationType.QUICK_TEST -> longArrayOf(0, 80)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(timings, -1))
            } else {
                vibrator.vibrate(timings, -1)
            }
        } catch (_: Exception) {
            // Ignore vibrator restrictions
        }
    }

    fun postBigHitNotification(
        context: Context,
        multiplier: Double,
        rolledNumber: Double,
        profit: Double,
        coinSymbol: String,
    ) {
        val title = "Big Hit ${Formatters.roll2(multiplier)}x!"
        val body = "Roll ${Formatters.roll2(rolledNumber)} • Profit ${Formatters.cryptoSigned8(profit)} $coinSymbol"
        postAlertNotification(context, NOTIFICATION_ID_BIG_HIT, title, body)
    }

    fun postGuardStopNotification(
        context: Context,
        reason: String,
    ) {
        postAlertNotification(context, NOTIFICATION_ID_GUARD_STOP, "DiceBot Alert", reason)
    }

    fun postCustomSuggestionNotification(
        context: Context,
        title: String,
        message: String,
        notificationKey: String = "",
    ) {
        val safeId = 9420 + ((notificationKey.hashCode() and 0x7fffffff) % 40)
        postAlertNotification(context, safeId, title, message)
    }

    private fun postAlertNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
    ) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (nm.getNotificationChannel(CHANNEL_ID_BIG_HITS) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID_BIG_HITS,
                        CHANNEL_NAME_BIG_HITS,
                        NotificationManager.IMPORTANCE_HIGH,
                    ).apply {
                        description = "Alerts for Big Multiplier hits, Target Profit, and Safety Guard stops"
                        enableVibration(true)
                    }
                    nm.createNotificationChannel(channel)
                }
            }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID_BIG_HITS)
                .setSmallIcon(R.drawable.ic_dicebot_logo)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            nm.notify(notificationId, notification)
        } catch (_: Exception) {
            // Never crash on notification delivery issues
        }
    }
}
