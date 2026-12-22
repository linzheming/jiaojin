package com.example.myapplication.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.myapplication.MainActivity
import com.example.myapplication.R
import com.example.myapplication.alert.ActiveAlert
import com.example.myapplication.alert.ScreenFlashActivity
import com.example.myapplication.service.GuardService

object AlertNotifier {
    const val CHANNEL_GUARD = "sms_guard"
    const val CHANNEL_ALERT = "sms_alert"
    const val CHANNEL_FALLBACK = "sms_alert_fallback"
    const val ID_GUARD = 1001
    const val ID_ALERT = 1002
    const val ID_FALLBACK = 1003

    private const val REQUEST_OPEN_GUARD = 100
    private const val REQUEST_OPEN_ALERT = 101
    private const val REQUEST_STOP_ALERT = 102
    private const val REQUEST_FULL_SCREEN_ALERT = 103

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val guardChannel = NotificationChannel(
            CHANNEL_GUARD,
            context.getString(R.string.channel_guard_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.channel_guard_description)
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }

        val alertChannel = NotificationChannel(
            CHANNEL_ALERT,
            context.getString(R.string.channel_alert_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.channel_alert_description)
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val fallbackSound = runCatching {
            RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
        }.getOrNull() ?: Settings.System.DEFAULT_ALARM_ALERT_URI
        val fallbackChannel = NotificationChannel(
            CHANNEL_FALLBACK,
            context.getString(R.string.channel_fallback_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.channel_fallback_description)
            setSound(fallbackSound, alarmAudioAttributes())
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 800, 500)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        manager.createNotificationChannels(listOf(guardChannel, alertChannel, fallbackChannel))
    }

    private fun alarmAudioAttributes(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    fun buildGuardNotification(context: Context): Notification {
        val openIntent = PendingIntent.getActivity(
            context,
            REQUEST_OPEN_GUARD,
            openAppIntent(context),
            pendingFlags(),
        )
        return NotificationCompat.Builder(context, CHANNEL_GUARD)
            .setSmallIcon(R.drawable.ic_stat_alert)
            .setContentTitle(context.getString(R.string.guard_notification_title))
            .setContentText(context.getString(R.string.guard_notification_text))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    fun buildAlertNotification(
        context: Context,
        alert: ActiveAlert,
        fallback: Boolean = false,
        fullScreen: Boolean = false,
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            context,
            REQUEST_OPEN_ALERT,
            openAppIntent(context),
            pendingFlags(),
        )
        val stopIntent = PendingIntent.getService(
            context,
            REQUEST_STOP_ALERT,
            Intent(context, GuardService::class.java).setAction(GuardService.ACTION_STOP_ALERT),
            pendingFlags(),
        )
        val sender = alert.sender.ifBlank { context.getString(R.string.alert_notification_unknown_sender) }
        val body = alert.body.trim()

        val builder = NotificationCompat.Builder(
            context,
            if (fallback) CHANNEL_FALLBACK else CHANNEL_ALERT,
        )
            .setSmallIcon(R.drawable.ic_stat_alert)
            .setContentTitle(
                if (fallback) {
                    context.getString(R.string.fallback_notification_title)
                } else {
                    context.getString(R.string.alert_notification_title, sender)
                }
            )
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openIntent)
            .setWhen(alert.triggeredAt)
            .setShowWhen(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setColor(ContextCompat.getColor(context, R.color.alert_red))

        if (fullScreen) {
            val fullScreenIntent = Intent(context, ScreenFlashActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val fullScreenPendingIntent = PendingIntent.getActivity(
                context,
                REQUEST_FULL_SCREEN_ALERT,
                fullScreenIntent,
                pendingFlags(),
            )
            builder.setFullScreenIntent(fullScreenPendingIntent, true)
        }

        if (fallback) {
            builder
                .setSubText(sender)
                .setOngoing(false)
                .setAutoCancel(true)
                .addAction(0, context.getString(R.string.action_open_app), openIntent)
        } else {
            builder
                .setSubText(context.getString(R.string.alert_notification_hint))
                .setOngoing(true)
                .setAutoCancel(false)
                .addAction(0, context.getString(R.string.action_stop_alert), stopIntent)
        }
        return builder.build()
    }

    fun notifyAlert(context: Context, alert: ActiveAlert, fullScreen: Boolean = false) {
        notify(context, ID_ALERT, buildAlertNotification(context, alert, fullScreen = fullScreen))
    }

    fun notifyFallback(context: Context, alert: ActiveAlert, fullScreen: Boolean = false) {
        notify(
            context,
            ID_FALLBACK,
            buildAlertNotification(context, alert, fallback = true, fullScreen = fullScreen),
        )
    }

    fun cancelLowPriorityAlerts(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID_ALERT)
        NotificationManagerCompat.from(context).cancel(ID_FALLBACK)
    }

    private fun notify(context: Context, id: Int, notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
        }
    }

    private fun openAppIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

    private fun pendingFlags(): Int = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
}
