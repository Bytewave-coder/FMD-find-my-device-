package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.example.commands.CommandHandler
import com.example.data.fmdLog
import com.example.transports.SmsTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isEmpty()) return

        val sender = messages.firstOrNull()?.originatingAddress ?: return
        val body = messages.joinToString("") { it.messageBody.orEmpty() }.trim()
        if (body.isEmpty()) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                context.fmdLog().add("DEBUG", "SmsReceiver", "Incoming SMS from $sender")
                val handler = CommandHandler(SmsTransport(context.applicationContext, sender))
                handler.execute(context.applicationContext, body)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
