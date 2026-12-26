package com.example.services

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.commands.CommandHandler
import com.example.data.SettingsRepository
import com.example.data.fmdLog
import com.example.net.CustomServerRepository
import com.example.transports.CustomServerTransport
import com.example.ui.MainActivity
import com.example.utils.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground polling service that connects the Android app to the user's
 * self-hosted Command Control Dashboard, sends periodic heartbeats, and executes
 * queued commands immediately (lock, pitbull, locate, camera, screenshot, ring, etc.).
 */
class CustomServerSyncService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loopJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            SettingsRepository.getInstance(this).setCustomServerEnabled(false)
            stopSelf()
            return START_NOT_STICKY
        }

        val settings = SettingsRepository.getInstance(this)
        if (!settings.isCustomServerConfigured()) {
            settings.updateCustomSyncStatus("Configure URL & pairing token first")
            stopSelf()
            return START_NOT_STICKY
        }

        startAsForeground()
        if (loopJob?.isActive != true) {
            loopJob = serviceScope.launch { runPollLoop() }
        }
        return START_STICKY
    }

    private fun startAsForeground() {
        Notifications.createChannels(this)
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, CustomServerSyncService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification: Notification = NotificationCompat.Builder(this, Notifications.CHANNEL_SERVER)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Command Dashboard Connected")
            .setContentText("Listening for remote lock, Pitbull, location, and camera commands.")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                } else 0
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private suspend fun runPollLoop() {
        val settings = SettingsRepository.getInstance(this)
        val repo = CustomServerRepository(this)
        var heartbeatCounter = 0

        while (serviceScope.isActive && settings.isCustomServerEnabled() && settings.isCustomServerConfigured()) {
            try {
                if (heartbeatCounter % 2 == 0) {
                    repo.sendHeartbeat()
                }
                heartbeatCounter++

                val pollRes = repo.pollNextCommands()
                pollRes.onSuccess { commands ->
                    for (cmd in commands) {
                        executeDashboardCommand(this@CustomServerSyncService, repo, settings, cmd.id, cmd.raw)
                    }
                }.onFailure { err ->
                    settings.updateCustomSyncStatus("Poll failed: ${err.message?.take(60)}")
                }
            } catch (err: Exception) {
                fmdLog().add("WARN", TAG, "Loop error: ${err.message}")
            }
            val delayMs = settings.getCustomPollIntervalSec().coerceIn(5, 120) * 1000L
            delay(delayMs)
        }
        stopSelf()
    }

    override fun onDestroy() {
        loopJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "CustomServerService"
        private const val NOTIFICATION_ID = 4401
        const val ACTION_STOP = "com.example.action.STOP_CUSTOM_SERVER"

        fun start(context: Context) {
            val intent = Intent(context, CustomServerSyncService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, CustomServerSyncService::class.java))
        }

        suspend fun pollOnceNow(context: Context): String {
            val settings = SettingsRepository.getInstance(context)
            if (!settings.isCustomServerConfigured()) {
                return "Configure server URL and pairing token first."
            }
            val repo = CustomServerRepository(context)
            val hb = repo.sendHeartbeat()
            if (hb.isFailure) {
                return "Sync failed: ${hb.exceptionOrNull()?.message}"
            }
            val commands = repo.pollNextCommands().getOrElse {
                return "Poll failed: ${it.message}"
            }
            if (commands.isEmpty()) {
                return "Connected! No queued commands."
            }
            for (cmd in commands) {
                executeDashboardCommand(context, repo, settings, cmd.id, cmd.raw)
            }
            return "Executed ${commands.size} command(s)."
        }

        private suspend fun executeDashboardCommand(
            context: Context,
            repo: CustomServerRepository,
            settings: SettingsRepository,
            commandId: String,
            rawCommand: String
        ) {
            val trigger = settings.getTriggerWord()
            val trimmed = rawCommand.trim()
            if (trimmed.isEmpty()) {
                repo.reportCommandResult(commandId, "error", "Empty command.")
                return
            }
            // Allow dashboard buttons to send bare keywords like "lock", "pitbull", "camera back"
            // as well as trigger-prefixed commands like "fmd lock".
            val normalized = if (
                trimmed.startsWith("$trigger ", ignoreCase = true) ||
                trimmed.equals(trigger, ignoreCase = true)
            ) {
                trimmed
            } else {
                "$trigger $trimmed"
            }

            val replies = mutableListOf<String>()
            val transport = CustomServerTransport(
                context = context,
                commandId = commandId,
                onReply = { msg -> replies.add(msg) }
            )
            val summary = CommandHandler(transport, showUsageNotification = true)
                .execute(context, normalized)
            val output = if (replies.isNotEmpty()) replies.joinToString("\n") else summary
            repo.reportCommandResult(commandId, "completed", output)
        }
    }
}
