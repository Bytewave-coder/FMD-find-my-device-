package com.example.utils

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.R

object Notifications {
    const val CHANNEL_USAGE = "fmd_usage"
    const val CHANNEL_INAPP = "fmd_inapp"
    const val CHANNEL_SERVER = "fmd_server"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val channels = listOf(
            NotificationChannel(CHANNEL_USAGE, "Command usage", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(CHANNEL_INAPP, "In-app replies", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(CHANNEL_SERVER, "FMD Server alerts", NotificationManager.IMPORTANCE_HIGH)
        )
        nm.createNotificationChannels(channels)
    }

    fun show(context: Context, title: String, message: String, channelId: String) {
        createChannels(context)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .build()
        runCatching {
            nm.notify((System.currentTimeMillis() and 0x7FFFFFFF).toInt(), notification)
        }
    }
}
