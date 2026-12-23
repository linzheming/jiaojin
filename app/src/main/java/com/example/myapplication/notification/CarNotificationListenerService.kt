package com.example.myapplication.notification

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.myapplication.alert.ActiveAlert
import com.example.myapplication.alert.AlertDeduplicator
import com.example.myapplication.data.SettingsStore
import com.example.myapplication.service.GuardService
import com.example.myapplication.sms.matchKeywords
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class CarNotificationListenerService : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val deduplicator = AlertDeduplicator(DEDUP_WINDOW_MS)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val sourceName = TARGET_APPS[sbn.packageName] ?: return
        val notification = sbn.notification ?: return
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val content = listOf(
            Notification.EXTRA_TEXT,
            Notification.EXTRA_BIG_TEXT,
            Notification.EXTRA_SUB_TEXT,
        ).mapNotNull { key ->
            extras.getCharSequence(key)?.toString()?.trim()
        }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(" ")
        if (title.isBlank() && content.isBlank()) return

        val body = content.ifBlank { title }
        val fullText = listOf(title, body).filter { it.isNotEmpty() }.distinct().joinToString(" ")
        val signature = "${sbn.packageName}|$title|$body"
        val now = System.currentTimeMillis()
        if (!deduplicator.shouldTrigger(signature, now)) return

        val appContext = applicationContext
        serviceScope.launch {
            val settings = SettingsStore(appContext).snapshot()
            if (!settings.guardEnabled) return@launch
            val matched = matchKeywords(fullText, settings.keywords)
            if (matched.isEmpty()) return@launch
            triggerAlert(appContext, sourceName, body, matched, settings.modes.screenFlash, now)
        }
    }

    private fun triggerAlert(
        context: Context,
        sender: String,
        body: String,
        matched: List<String>,
        screenFlash: Boolean,
        triggeredAt: Long,
    ) {
        val serviceIntent = Intent(context, GuardService::class.java).apply {
            action = GuardService.ACTION_TRIGGER_ALERT
            putExtra(GuardService.EXTRA_SENDER, sender)
            putExtra(GuardService.EXTRA_BODY, body)
            putStringArrayListExtra(GuardService.EXTRA_MATCHED_KEYWORDS, ArrayList(matched))
        }
        try {
            context.startService(serviceIntent)
        } catch (_: IllegalStateException) {
            postFallback(context, sender, body, matched, screenFlash, triggeredAt)
        } catch (_: SecurityException) {
            postFallback(context, sender, body, matched, screenFlash, triggeredAt)
        }
    }

    private fun postFallback(
        context: Context,
        sender: String,
        body: String,
        matched: List<String>,
        screenFlash: Boolean,
        triggeredAt: Long,
    ) {
        AlertNotifier.createChannels(context)
        AlertNotifier.notifyFallback(
            context,
            ActiveAlert(
                sender = sender,
                body = body,
                matchedKeywords = matched,
                triggeredAt = triggeredAt,
            ),
            fullScreen = screenFlash,
        )
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val DEDUP_WINDOW_MS = 10_000L

        // 后续扩展多应用时，在这里补充包名与显示名称即可。
        private val TARGET_APPS = mapOf(
            "com.tmri.app.main" to "交管12123",
        )
    }
}
