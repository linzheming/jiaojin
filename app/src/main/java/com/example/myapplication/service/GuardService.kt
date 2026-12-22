package com.example.myapplication.service

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.myapplication.R
import com.example.myapplication.alert.ActiveAlert
import com.example.myapplication.alert.AlarmPlayer
import com.example.myapplication.alert.AlertModes
import com.example.myapplication.alert.AlertStatus
import com.example.myapplication.alert.FlashPlayer
import com.example.myapplication.data.SettingsStore
import com.example.myapplication.notification.AlertNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class GuardService : Service() {
    private lateinit var settingsStore: SettingsStore
    private lateinit var alarmPlayer: AlarmPlayer
    private lateinit var flashPlayer: FlashPlayer
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var alertJob: Job? = null
    private var guarding = false
    private var screenReceiverRegistered = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF, Intent.ACTION_SCREEN_ON -> {
                    if (AlertStatus.activeAlert.value != null) {
                        stopAlert()
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        settingsStore = SettingsStore(this)
        alarmPlayer = AlarmPlayer(this)
        flashPlayer = FlashPlayer(this)
        AlertNotifier.createChannels(this)
        AlertStatus.serviceRunning.value = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            restoreAfterStickyRestart()
            return START_STICKY
        }
        when (intent.action) {
            ACTION_START_GUARD -> startGuard()
            ACTION_STOP_GUARD -> stopGuard()
            ACTION_TRIGGER_ALERT -> {
                val alert = ActiveAlert(
                    sender = intent.getStringExtra(EXTRA_SENDER).orEmpty(),
                    body = intent.getStringExtra(EXTRA_BODY).orEmpty(),
                    matchedKeywords = intent.getStringArrayListExtra(EXTRA_MATCHED_KEYWORDS).orEmpty(),
                    triggeredAt = System.currentTimeMillis(),
                )
                alertJob?.cancel()
                guarding = true
                startForeground(AlertNotifier.ID_GUARD, AlertNotifier.buildGuardNotification(this))
                presentAlert(alert)
            }
            ACTION_TEST_ALERT -> {
                val alert = ActiveAlert(
                    sender = getString(R.string.test_alert_sender),
                    body = getString(R.string.test_alert_body),
                    matchedKeywords = listOf(getString(R.string.test_keyword_label)),
                    triggeredAt = System.currentTimeMillis(),
                )
                alertJob?.cancel()
                if (guarding) {
                    startForeground(AlertNotifier.ID_GUARD, AlertNotifier.buildGuardNotification(this))
                } else {
                    startForeground(AlertNotifier.ID_ALERT, AlertNotifier.buildAlertNotification(this, alert))
                }
                presentAlert(alert)
            }
            ACTION_STOP_ALERT -> stopAlert()
        }
        return if (guarding) START_STICKY else START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        alertJob?.cancel()
        alarmPlayer.stop()
        flashPlayer.stop()
        unregisterScreenReceiver()
        AlertStatus.activeAlert.value = null
        AlertStatus.serviceRunning.value = false
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startGuard() {
        guarding = true
        startForeground(AlertNotifier.ID_GUARD, AlertNotifier.buildGuardNotification(this))
        AlertStatus.activeAlert.value?.let { AlertNotifier.notifyAlert(this, it) }
    }

    private fun presentAlert(alert: ActiveAlert) {
        alertJob?.cancel()
        alertJob = serviceScope.launch {
            val modes = settingsStore.snapshot().modes
            showAlert(alert, modes)
        }
    }

    private fun showAlert(alert: ActiveAlert, modes: AlertModes) {
        val wasAlerting = AlertStatus.activeAlert.value != null
        AlertStatus.activeAlert.value = alert
        if (!wasAlerting) {
            registerScreenReceiver()
            if (modes.anyEnabled) {
                alarmPlayer.start(modes)
                if (modes.flash) {
                    flashPlayer.start()
                }
            }
        }
        if (guarding) {
            AlertNotifier.notifyAlert(this, alert)
        }
    }

    private fun stopAlert() {
        alertJob?.cancel()
        alertJob = null
        alarmPlayer.stop()
        flashPlayer.stop()
        unregisterScreenReceiver()
        AlertStatus.activeAlert.value = null
        AlertNotifier.cancelLowPriorityAlerts(this)
        if (guarding) {
            startForeground(AlertNotifier.ID_GUARD, AlertNotifier.buildGuardNotification(this))
        } else {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun stopGuard() {
        alertJob?.cancel()
        alertJob = null
        alarmPlayer.stop()
        flashPlayer.stop()
        unregisterScreenReceiver()
        AlertStatus.activeAlert.value = null
        AlertNotifier.cancelLowPriorityAlerts(this)
        guarding = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun restoreAfterStickyRestart() {
        serviceScope.launch {
            val settings = settingsStore.snapshot()
            if (settings.guardEnabled) {
                startGuard()
            } else {
                stopSelf()
            }
        }
    }

    private fun registerScreenReceiver() {
        if (screenReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        // SCREEN_ON/OFF 是系统受保护广播；导出注册以确保 Android 13+ 上仍能收到。
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        screenReceiverRegistered = true
    }

    private fun unregisterScreenReceiver() {
        if (!screenReceiverRegistered) return
        screenReceiverRegistered = false
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: IllegalArgumentException) {
        }
    }

    companion object {
        const val ACTION_START_GUARD = "com.example.myapplication.action.START_GUARD"
        const val ACTION_STOP_GUARD = "com.example.myapplication.action.STOP_GUARD"
        const val ACTION_TRIGGER_ALERT = "com.example.myapplication.action.TRIGGER_ALERT"
        const val ACTION_TEST_ALERT = "com.example.myapplication.action.TEST_ALERT"
        const val ACTION_STOP_ALERT = "com.example.myapplication.action.STOP_ALERT"
        const val EXTRA_SENDER = "sender"
        const val EXTRA_BODY = "body"
        const val EXTRA_MATCHED_KEYWORDS = "matched_keywords"

        fun startGuard(context: Context) {
            try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, GuardService::class.java).setAction(ACTION_START_GUARD),
                )
            } catch (_: IllegalStateException) {
            } catch (_: SecurityException) {
            }
        }

        fun stopGuard(context: Context) {
            try {
                context.startService(
                    Intent(context, GuardService::class.java).setAction(ACTION_STOP_GUARD),
                )
            } catch (_: IllegalStateException) {
            } catch (_: SecurityException) {
            }
        }

        fun stopAlert(context: Context) {
            try {
                context.startService(
                    Intent(context, GuardService::class.java).setAction(ACTION_STOP_ALERT),
                )
            } catch (_: IllegalStateException) {
            } catch (_: SecurityException) {
            }
        }

        fun testAlert(context: Context) {
            try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, GuardService::class.java).setAction(ACTION_TEST_ALERT),
                )
            } catch (_: IllegalStateException) {
            } catch (_: SecurityException) {
            }
        }
    }
}
