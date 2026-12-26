package com.example.permissions

import android.Manifest
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.receiver.DeviceAdminReceiver

enum class FmdAppPermission(
    val title: String,
    val description: String,
    val runtimePermissions: List<String> = emptyList(),
    val isSpecial: Boolean = false
) {
    LOCATION(
        title = "Location",
        description = "Required for locate and stats Wi-Fi scanning.",
        runtimePermissions = listOf(
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION
        )
    ),
    NOTIFICATIONS(
        title = "Post notifications",
        description = "Shows command execution alerts and in-app replies.",
        runtimePermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(Manifest.permission.POST_NOTIFICATIONS)
        } else emptyList()
    ),
    SMS(
        title = "SMS receive & send",
        description = "Allows sending commands and receiving replies over SMS.",
        runtimePermissions = listOf(
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.SEND_SMS
        )
    ),
    CAMERA(
        title = "Camera",
        description = "Required for camera capture and flashlight control.",
        runtimePermissions = listOf(Manifest.permission.CAMERA)
    ),
    BLUETOOTH(
        title = "Bluetooth",
        description = "Required on Android 12+ for Bluetooth scan and state commands.",
        runtimePermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
        } else emptyList()
    ),
    DND_ACCESS(
        title = "Do Not Disturb access",
        description = "Needed for nodisturb, ringermode, and loud ring overrides.",
        isSpecial = true
    ),
    DEVICE_ADMIN(
        title = "Device Administrator",
        description = "Required to lock the screen remotely or execute wipe commands.",
        isSpecial = true
    ),
    NOTIFICATION_ACCESS(
        title = "Notification listener",
        description = "Allows listening for commands in incoming messaging notifications.",
        isSpecial = true
    ),
    BATTERY_OPTIMIZATION(
        title = "Unrestricted battery",
        description = "Helps FMD respond reliably in the background.",
        isSpecial = true
    ),
    WRITE_SECURE_SETTINGS(
        title = "Write secure settings",
        description = "Optional ADB permission to toggle GPS automatically.",
        isSpecial = true
    );

    fun isGranted(context: Context): Boolean = when (this) {
        LOCATION, SMS, CAMERA -> runtimePermissions.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        NOTIFICATIONS -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else true
        BLUETOOTH -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED
        } else true
        DND_ACCESS -> {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm?.isNotificationPolicyAccessGranted == true
        }
        DEVICE_ADMIN -> {
            val dpm = context.getSystemService(DevicePolicyManager::class.java)
            val admin = ComponentName(context, DeviceAdminReceiver::class.java)
            dpm?.isAdminActive(admin) == true
        }
        NOTIFICATION_ACCESS ->
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        BATTERY_OPTIMIZATION -> {
            val pm = context.getSystemService(PowerManager::class.java)
            pm?.isIgnoringBatteryOptimizations(context.packageName) == true
        }
        WRITE_SECURE_SETTINGS ->
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_SECURE_SETTINGS) ==
                PackageManager.PERMISSION_GRANTED
    }

    fun buildSettingsIntent(context: Context): Intent? = when (this) {
        DND_ACCESS -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        NOTIFICATION_ACCESS -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        DEVICE_ADMIN -> Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(
                DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                ComponentName(context, DeviceAdminReceiver::class.java)
            )
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "FMD needs Device Admin to lock the screen remotely or execute an authorized wipe."
            )
        }
        BATTERY_OPTIMIZATION -> Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        else -> null
    }
}
