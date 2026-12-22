package com.example.myapplication.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.example.myapplication.alert.ActiveAlert
import com.example.myapplication.data.SettingsStore
import com.example.myapplication.notification.AlertNotifier
import com.example.myapplication.service.GuardService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (messages.isEmpty()) return

        val sender = messages.firstNotNullOfOrNull {
            it.displayOriginatingAddress ?: it.originatingAddress
        }.orEmpty()
        val body = messages.mapNotNull { it.messageBody }.joinToString("")
        if (body.isBlank()) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val settings = SettingsStore(appContext).snapshot()
                if (!settings.guardEnabled) return@launch
                val matched = matchKeywords(body, settings.keywords)
                if (matched.isEmpty()) return@launch

                val serviceIntent = Intent(appContext, GuardService::class.java).apply {
                    action = GuardService.ACTION_TRIGGER_ALERT
                    putExtra(GuardService.EXTRA_SENDER, sender)
                    putExtra(GuardService.EXTRA_BODY, body)
                    putStringArrayListExtra(GuardService.EXTRA_MATCHED_KEYWORDS, ArrayList(matched))
                }
                try {
                    appContext.startService(serviceIntent)
                } catch (_: IllegalStateException) {
                    postFallback(appContext, sender, body, matched, settings.modes.screenFlash)
                } catch (_: SecurityException) {
                    postFallback(appContext, sender, body, matched, settings.modes.screenFlash)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postFallback(
        context: Context,
        sender: String,
        body: String,
        matched: List<String>,
        screenFlash: Boolean,
    ) {
        AlertNotifier.createChannels(context)
        AlertNotifier.notifyFallback(
            context,
            ActiveAlert(
                sender = sender,
                body = body,
                matchedKeywords = matched,
                triggeredAt = System.currentTimeMillis(),
            ),
            fullScreen = screenFlash,
        )
    }
}
