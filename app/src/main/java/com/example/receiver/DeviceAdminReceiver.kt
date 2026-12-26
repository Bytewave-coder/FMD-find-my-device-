package com.example.receiver

import android.app.admin.DeviceAdminReceiver as AndroidDeviceAdminReceiver
import android.content.Context
import android.content.Intent
import com.example.data.fmdLog

class DeviceAdminReceiver : AndroidDeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        context.fmdLog().add("INFO", "DeviceAdmin", "Device Administrator enabled.")
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        context.fmdLog().add("WARN", "DeviceAdmin", "Device Administrator disabled.")
    }
}
