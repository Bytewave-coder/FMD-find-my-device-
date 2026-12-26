package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.SettingsRepository
import com.example.data.fmdLog
import com.example.services.CustomServerSyncService
import com.example.stolen.StolenModeManager

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val settings = SettingsRepository.getInstance(context)
        context.fmdLog().add("INFO", "BootReceiver", "Device boot completed.")
        if (settings.isStolenModeActive()) {
            context.fmdLog().add("WARN", "BootReceiver", "Stolen Mode active across reboot — relaunching alert.")
            StolenModeManager.launchAlertScreen(context)
        }
        if (settings.isCustomServerEnabled() && settings.isCustomServerConfigured()) {
            context.fmdLog().add("INFO", "BootReceiver", "Restarting Custom Command Server listener.")
            CustomServerSyncService.start(context)
        }
    }
}
