package com.example.myapplication.service

import android.Manifest
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.example.myapplication.R
import com.example.myapplication.alert.ActiveAlert
import com.example.myapplication.alert.AlarmPlayer
import com.example.myapplication.alert.AlertModes
import com.example.myapplication.alert.AlertStatus
import com.example.myapplication.alert.FlashPlayer
import com.example.myapplication.data.SettingsStore
import com.example.myapplication.notification.AlertNotifier
import com.example.myapplication.sms.matchKeywords
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GuardService : Service() {
    private lateinit var settingsStore: SettingsStore
    private lateinit var alarmPlayer: AlarmPlayer
    private lateinit var flashPlayer: FlashPlayer
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var alertJob: Job? = null
    private var guarding = false
    private var screenReceiverRegistered = false
    private var smsObserver: ContentObserver? = null
    private var smsObserverJob: Job? = null
    private var smsCheckJob: Job? = null
    private var inboxPollJob: Job? = null
    private var lastSeenSmsId = -1L
    private var lastSeenSmsDate = 0L
    private var lastAlertSignature: String? = null
    private var lastAlertAt = 0L

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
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
                triggerAlert(
                    sender = intent.getStringExtra(EXTRA_SENDER).orEmpty(),
                    body = intent.getStringExtra(EXTRA_BODY).orEmpty(),
                    matchedKeywords = intent.getStringArrayListExtra(EXTRA_MATCHED_KEYWORDS).orEmpty(),
                )
            }
            ACTION_TEST_ALERT -> {
                val alert = ActiveAlert(
                    sender = getString(R.string.test_alert_sender),
                    body = getString(R.string.test_alert_body),
                    matchedKeywords = listOf(getString(R.string.test_keyword_label)),
                    triggeredAt = System.currentTimeMillis(),
                )
                alertJob?.cancel()
                serviceScope.launch {
                    val modes = settingsStore.snapshot().modes
                    if (guarding) {
                        startForeground(AlertNotifier.ID_GUARD, AlertNotifier.buildGuardNotification(this@GuardService))
                    } else {
                        startForeground(
                            AlertNotifier.ID_ALERT,
                            AlertNotifier.buildAlertNotification(
                                this@GuardService,
                                alert,
                                fullScreen = modes.screenFlash,
                            ),
                        )
                    }
                    presentAlert(alert)
                }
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
        stopSmsObserver()
        AlertStatus.activeAlert.value = null
        AlertStatus.serviceRunning.value = false
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startGuard() {
        guarding = true
        startForeground(AlertNotifier.ID_GUARD, AlertNotifier.buildGuardNotification(this))
        AlertStatus.activeAlert.value?.let { alert ->
            serviceScope.launch {
                val modes = settingsStore.snapshot().modes
                AlertNotifier.notifyAlert(this@GuardService, alert, modes.screenFlash)
            }
        }
        startSmsObserver()
    }

    private fun triggerAlert(sender: String, body: String, matchedKeywords: List<String>) {
        val signature = "$sender|$body"
        val now = System.currentTimeMillis()
        if (signature == lastAlertSignature && now - lastAlertAt < DUPLICATE_ALERT_WINDOW_MS) return
        lastAlertSignature = signature
        lastAlertAt = now
        val alert = ActiveAlert(
            sender = sender,
            body = body,
            matchedKeywords = matchedKeywords,
            triggeredAt = now,
        )
        alertJob?.cancel()
        guarding = true
        startForeground(AlertNotifier.ID_GUARD, AlertNotifier.buildGuardNotification(this))
        startSmsObserver()
        presentAlert(alert)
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
            AlertNotifier.notifyAlert(this, alert, modes.screenFlash)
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
        stopSmsObserver()
        clearInboxBaseline()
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


    private fun startSmsObserver() {
        if (smsObserver != null || smsObserverJob?.isActive == true) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        smsObserverJob = serviceScope.launch {
            val baseline = withContext(Dispatchers.IO) { loadInboxBaseline() }
            if (smsObserver != null) return@launch
            lastSeenSmsId = baseline.first
            lastSeenSmsDate = baseline.second
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    checkNewInboxMessages()
                }
            }
            try {
                contentResolver.registerContentObserver(
                    Telephony.Sms.CONTENT_URI,
                    true,
                    observer,
                )
                smsObserver = observer
            } catch (_: SecurityException) {
                return@launch
            }
            startInboxPolling()
            checkNewInboxMessages()
        }
    }

    private fun stopSmsObserver() {
        smsObserver?.let { observer ->
            try {
                contentResolver.unregisterContentObserver(observer)
            } catch (_: IllegalArgumentException) {
            }
        }
        smsObserver = null
        smsObserverJob?.cancel()
        smsObserverJob = null
        smsCheckJob?.cancel()
        smsCheckJob = null
        inboxPollJob?.cancel()
        inboxPollJob = null
    }

    private fun startInboxPolling() {
        if (inboxPollJob?.isActive == true) return
        inboxPollJob = serviceScope.launch {
            while (isActive) {
                delay(INBOX_POLL_INTERVAL_MS)
                checkNewInboxMessages()
            }
        }
    }

    private fun loadInboxBaseline(): Pair<Long, Long> {
        val prefs = getSharedPreferences(STATE_PREFS_NAME, MODE_PRIVATE)
        if (prefs.getBoolean(KEY_BASELINE_INITIALIZED, false)) {
            return prefs.getLong(KEY_LAST_SMS_ID, 0L) to prefs.getLong(KEY_LAST_SMS_DATE, 0L)
        }
        val snapshot = queryLatestInboxSnapshot()
        saveInboxBaseline(snapshot.first, snapshot.second)
        return snapshot
    }

    private fun saveInboxBaseline(id: Long, date: Long) {
        getSharedPreferences(STATE_PREFS_NAME, MODE_PRIVATE).edit()
            .putBoolean(KEY_BASELINE_INITIALIZED, true)
            .putLong(KEY_LAST_SMS_ID, id)
            .putLong(KEY_LAST_SMS_DATE, date)
            .apply()
    }

    private fun clearInboxBaseline() {
        getSharedPreferences(STATE_PREFS_NAME, MODE_PRIVATE).edit()
            .remove(KEY_BASELINE_INITIALIZED)
            .remove(KEY_LAST_SMS_ID)
            .remove(KEY_LAST_SMS_DATE)
            .apply()
    }

    private fun checkNewInboxMessages() {
        if (smsCheckJob?.isActive == true) return
        smsCheckJob = serviceScope.launch {
            val rows = withContext(Dispatchers.IO) {
                queryNewInboxMessages(lastSeenSmsId, lastSeenSmsDate)
            }
            if (rows.isEmpty()) return@launch
            lastSeenSmsId = maxOf(lastSeenSmsId, rows.maxOf { it.id })
            lastSeenSmsDate = maxOf(lastSeenSmsDate, rows.maxOf { it.date })
            withContext(Dispatchers.IO) { saveInboxBaseline(lastSeenSmsId, lastSeenSmsDate) }
            val settings = settingsStore.snapshot()
            if (!settings.guardEnabled) return@launch
            rows.sortedWith(compareBy({ it.date }, { it.id })).forEach { row ->
                val matched = matchKeywords(row.body, settings.keywords)
                if (matched.isNotEmpty()) {
                    triggerAlert(row.address, row.body, matched)
                }
            }
        }
    }

    private fun queryLatestInboxSnapshot(): Pair<Long, Long> {
        var maxId = 0L
        var maxDate = 0L
        try {
            contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms._ID),
                null,
                null,
                "${Telephony.Sms._ID} DESC",
            )?.use { cursor -> if (cursor.moveToFirst()) maxId = cursor.getLong(0) }
            contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms.DATE),
                null,
                null,
                "${Telephony.Sms.DATE} DESC",
            )?.use { cursor -> if (cursor.moveToFirst()) maxDate = cursor.getLong(0) }
        } catch (_: Exception) {
        }
        return maxId to maxDate
    }

    private fun queryNewInboxMessages(afterId: Long, afterDate: Long): List<InboxMessage> {
        val result = mutableListOf<InboxMessage>()
        try {
            contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(
                    Telephony.Sms._ID,
                    Telephony.Sms.ADDRESS,
                    Telephony.Sms.BODY,
                    Telephony.Sms.DATE,
                ),
                "${Telephony.Sms._ID} > ? OR ${Telephony.Sms.DATE} > ?",
                arrayOf(afterId.toString(), afterDate.toString()),
                "${Telephony.Sms.DATE} ASC, ${Telephony.Sms._ID} ASC",
            )?.use { cursor ->
                while (cursor.moveToNext() && result.size < MAX_INBOX_BATCH) {
                    val body = cursor.getString(2).orEmpty()
                    if (body.isBlank()) continue
                    result.add(
                        InboxMessage(
                            id = cursor.getLong(0),
                            address = cursor.getString(1).orEmpty(),
                            body = body,
                            date = cursor.getLong(3),
                        ),
                    )
                }
            }
        } catch (_: Exception) {
        }
        return result
    }

    private data class InboxMessage(
        val id: Long,
        val address: String,
        val body: String,
        val date: Long,
    )

    companion object {
        private const val DUPLICATE_ALERT_WINDOW_MS = 10_000L
        private const val MAX_INBOX_BATCH = 20
        private const val INBOX_POLL_INTERVAL_MS = 2_000L
        private const val STATE_PREFS_NAME = "guard_state"
        private const val KEY_BASELINE_INITIALIZED = "inbox_baseline_initialized"
        private const val KEY_LAST_SMS_ID = "last_seen_sms_id"
        private const val KEY_LAST_SMS_DATE = "last_seen_sms_date"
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
