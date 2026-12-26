package com.example.services

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.commands.CommandHandler
import com.example.data.SettingsRepository
import com.example.transports.NotificationReplyTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class FmdNotificationListenerService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        if (sbn.packageName == packageName) return
        val text = notification.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
            ?: return
        val trigger = SettingsRepository.getInstance(this).getTriggerWord()
        if (!text.lowercase().startsWith(trigger.lowercase())) return

        val replyAction = notification.actions?.firstOrNull { !it.remoteInputs.isNullOrEmpty() }
            ?: return
        val sender = notification.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ?: sbn.packageName

        CoroutineScope(Dispatchers.IO).launch {
            val transport = NotificationReplyTransport(this@FmdNotificationListenerService, sender) { reply ->
                sendInlineReply(replyAction, reply)
            }
            CommandHandler(transport).execute(this@FmdNotificationListenerService, text)
        }
    }

    private fun sendInlineReply(action: Notification.Action, replyText: String) {
        val remoteInputs = action.remoteInputs ?: return
        val intent = Intent()
        val bundle = Bundle()
        for (input in remoteInputs) {
            bundle.putCharSequence(input.resultKey, replyText)
        }
        RemoteInput.addResultsToIntent(remoteInputs, intent, bundle)
        runCatching {
            action.actionIntent.send(this, 0, intent)
        }
    }
}
