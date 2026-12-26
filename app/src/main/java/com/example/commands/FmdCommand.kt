package com.example.commands

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Looper
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R
import com.example.data.FmdLocation
import com.example.data.SettingsRepository
import com.example.data.fmdLog
import com.example.net.CustomServerRepository
import com.example.permissions.FmdAppPermission
import com.example.receiver.DeviceAdminReceiver
import com.example.services.FmdScreenshotService
import com.example.stolen.StolenModeManager
import com.example.transports.CustomServerTransport
import com.example.transports.Transport
import com.example.ui.CameraCaptureActivity
import com.example.ui.LockScreenMessageActivity
import com.example.ui.RingerActivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import java.net.NetworkInterface

abstract class FmdCommand(val context: Context) {
    abstract val keyword: String
    abstract val usage: String
    abstract val permission: FmdPermission
    abstract val icon: ImageVector
    abstract val shortDescRes: Int
    abstract val longDescRes: Int
    abstract val requiredPermissions: List<FmdAppPermission>
    open val optionalPermissions: List<FmdAppPermission> = emptyList()

    fun missingPermissions(): List<FmdAppPermission> =
        requiredPermissions.filter { !it.isGranted(context) }

    suspend fun execute(args: List<String>, transport: Transport) {
        val missing = missingPermissions()
        if (missing.isNotEmpty()) {
            val names = missing.joinToString(", ") { it.title }
            val msg = context.getString(R.string.cmd_missing_android_permissions, keyword, names)
            context.fmdLog().add("WARN", "Command:$keyword", msg)
            transport.send(context, msg)
            return
        }
        executeInternal(args, transport)
    }

    protected abstract suspend fun executeInternal(args: List<String>, transport: Transport)
}

class LocateCommand(context: Context) : FmdCommand(context) {
    override val keyword = "locate"
    override val usage = "locate [last | all | cell | fused | gps]"
    override val permission = FmdPermission.LOCATE
    override val icon = Icons.Filled.LocationOn
    override val shortDescRes = R.string.cmd_locate_short
    override val longDescRes = R.string.cmd_locate_long
    override val requiredPermissions = listOf(FmdAppPermission.LOCATION)
    override val optionalPermissions = listOf(FmdAppPermission.WRITE_SECURE_SETTINGS)

    @SuppressLint("MissingPermission")
    override suspend fun executeInternal(args: List<String>, transport: Transport) {
        val settings = SettingsRepository.getInstance(context)
        if (args.contains("last")) {
            val last = settings.getLastLocation()
            if (last != null) {
                transport.sendLocation(context, last)
            } else {
                transport.send(context, "No last known location recorded yet. Run \"locate\" without \"last\" to fetch a fresh fix.")
            }
            return
        }

        val lm = context.getSystemService(LocationManager::class.java)
        val provider = when {
            args.contains("gps") -> LocationManager.GPS_PROVIDER
            else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                LocationManager.FUSED_PROVIDER
            } else {
                LocationManager.NETWORK_PROVIDER
            }
        }

        val lastFix = runCatching {
            lm?.getLastKnownLocation(provider)
                ?: lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        }.getOrNull()

        val freshFix = if (lm != null && runCatching { lm.isProviderEnabled(provider) }.getOrDefault(false)) {
            withTimeoutOrNull(8_000L) {
                val deferred = CompletableDeferred<Location?>()
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        deferred.complete(location)
                        lm.removeUpdates(this)
                    }
                }
                withContext(Dispatchers.Main) {
                    runCatching {
                        lm.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
                    }.onFailure { deferred.complete(null) }
                }
                deferred.await()
            }
        } else null

        val best = freshFix ?: lastFix
        if (best != null) {
            val loc = FmdLocation(
                lat = best.latitude,
                lon = best.longitude,
                accuracy = best.accuracy,
                altitude = best.altitude,
                bearing = best.bearing,
                speed = best.speed,
                provider = best.provider ?: provider,
                timestampMillis = best.time.takeIf { it > 0 } ?: System.currentTimeMillis()
            )
            settings.saveLastLocation(loc)
            transport.sendLocation(context, loc)
        } else {
            transport.send(
                context,
                "Unable to obtain a live location fix right now. Ensure Location Services are enabled and try again."
            )
        }
    }
}

class RingCommand(context: Context) : FmdCommand(context) {
    override val keyword = "ring"
    override val usage = "ring [long | seconds]"
    override val permission = FmdPermission.RING
    override val icon = Icons.Filled.VolumeUp
    override val shortDescRes = R.string.cmd_ring_short
    override val longDescRes = R.string.cmd_ring_long
    override val requiredPermissions = emptyList<FmdAppPermission>()
    override val optionalPermissions = listOf(FmdAppPermission.DND_ACCESS)

    override suspend fun executeInternal(args: List<String>, transport: Transport) {
        val durationSec = when (val arg = args.firstOrNull().orEmpty()) {
            "long" -> 180
            else -> arg.toIntOrNull()?.coerceIn(5, 300) ?: 30
        }
        val intent = Intent(context, RingerActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(RingerActivity.EXTRA_DURATION_SECS, durationSec)
        }
        context.startActivity(intent)
        transport.send(context, "Ringing device for ${durationSec}s.")
    }
}

class LockCommand(context: Context) : FmdCommand(context) {
    override val keyword = "lock"
    override val usage = "lock [message]"
    override val permission = FmdPermission.LOCK
    override val icon = Icons.Filled.Lock
    override val shortDescRes = R.string.cmd_lock_short
    override val longDescRes = R.string.cmd_lock_long
    override val requiredPermissions = listOf(FmdAppPermission.DEVICE_ADMIN)

    override suspend fun executeInternal(args: List<String>, transport: Transport) {
        val settings = SettingsRepository.getInstance(context)
        val message = args.joinToString(" ").ifBlank {
            if (settings.isAlwaysShowSplashOnLock()) {
                settings.getEffectiveSplashMessage()
            } else {
                settings.getLockScreenMessage()
            }
        }
        val intent = Intent(context, LockScreenMessageActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(LockScreenMessageActivity.EXTRA_MESSAGE, message)
        }
        context.startActivity(intent)
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(context, DeviceAdminReceiver::class.java)
        if (dpm?.isAdminActive(admin) == true) {
            runCatching { dpm.lockNow() }
        }
        transport.send(context, "Device locked with recovery message.")
    }
}

class FlashCommand(context: Context) : FmdCommand(context) {
    override val keyword = "flash"
    override val usage = "flash"
    override val permission = FmdPermission.FLASH
    override val icon = Icons.Filled.FlashlightOn
    override val shortDescRes = R.string.cmd_flash_short
    override val longDescRes = R.string.cmd_flash_long
    override val requiredPermissions = listOf(FmdAppPermission.CAMERA)

    override suspend fun executeInternal(args: List<String>, transport: Transport) {
        val cm = context.getSystemService(CameraManager::class.java)
        val camId = cm?.cameraIdList?.firstOrNull { id ->
            runCatching {
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }.getOrDefault(false)
        }
        if (cm == null || camId == null) {
            transport.send(context, "No camera flashlight found on this device.")
            return
        }
        transport.send(context, "Flashing camera light.")
        repeat(4) {
            runCatching { cm.setTorchMode(camId, true) }
            delay(350)
            runCatching { cm.setTorchMode(camId, false) }
            delay(250)
        }
    }
}

class CameraCommand(context: Context) : FmdCommand(context) {
    override val keyword = "camera"
    override val usage = "camera [front | back] [flash]"
    override val permission = FmdPermission.CAMERA
    override val icon = Icons.Filled.CameraAlt
    override val shortDescRes = R.string.cmd_camera_short
    override val longDescRes = R.string.cmd_camera_long
    override val requiredPermissions = listOf(FmdAppPermission.CAMERA)

    override suspend fun executeInternal(args: List<String>, transport: Transport) {
        val settings = SettingsRepository.getInstance(context)
        val lens = if (args.any { it.equals("front", ignoreCase = true) }) "front" else "back"
        if (!settings.isCustomServerConfigured()) {
            transport.send(
                context,
                "Cannot upload $lens photo: configure your Custom Command Server URL & pairing token first."
            )
            return
        }
        val cmdId = (transport as? CustomServerTransport)?.commandId.orEmpty()
        CameraCaptureActivity.launch(context, lens, cmdId)
        transport.send(context, "Camera capture started ($lens lens). Photo will appear on the dashboard shortly.")
    }
}

class ScreenshotCommand(context: Context) : FmdCommand(context) {
    override val keyword = "screenshot"
    override val usage = "screenshot"
    override val permission = FmdPermission.SCREENSHOT
    override val icon = Icons.Filled.Screenshot
    override val shortDescRes = R.string.cmd_screenshot_short
    override val longDescRes = R.string.cmd_screenshot_long
    override val requiredPermissions = emptyList<FmdAppPermission>()

    override suspend fun executeInternal(args: List<String>, transport: Transport) {
        val settings = SettingsRepository.getInstance(context)
        if (!settings.isCustomServerConfigured()) {
            transport.send(context, "Cannot upload screenshot: configure your Custom Command Server first.")
            return
        }
        if (!FmdScreenshotService.isAvailable()) {
            transport.send(
                context,
                "Screenshot requires enabling \"FMD Screenshot Helper\" in Android Accessibility Settings (Android 11+)."
            )
            return
        }
        val bytesRes = FmdScreenshotService.captureScreenshot()
        val bytes = bytesRes.getOrElse { err ->
            transport.send(context, "Screenshot failed: ${err.message}")
            return
        }
        val uploadRes = CustomServerRepository(context)
            .uploadMedia("screenshot", bytes, "Captured via screenshot command")
        if (uploadRes.isSuccess) {
            transport.send(context, "Screenshot uploaded to dashboard (${bytes.size / 1024} KB).")
        } else {
            transport.send(context, "Screenshot upload failed: ${uploadRes.exceptionOrNull()?.message}")
        }
    }
}

class PitbullCommand(context: Context) : FmdCommand(context) {
    override val keyword = "pitbull"
    override val usage = "pitbull [front | back]"
    override val permission = FmdPermission.PITBULL
    override val icon = Icons.Filled.Pets
    override val shortDescRes = R.string.cmd_pitbull_short
    override val longDescRes = R.string.cmd_pitbull_long
    override val requiredPermissions = emptyList<FmdAppPermission>()
    override val optionalPermissions = listOf(
        FmdAppPermission.LOCATION,
        FmdAppPermission.CAMERA
    )

    override suspend fun executeInternal(args: List<String>, transport: Transport) {
        val settings = SettingsRepository.getInstance(context)
        val lens = if (args.any { it.equals("front", ignoreCase = true) }) "front" else "back"
        val report = mutableListOf<String>()

        // 1. Live GPS location capture & upload
        val locStatus = StolenModeManager.captureAndSyncLocation(context)
        val lastLoc = settings.getLastLocation()
        if (lastLoc != null) {
            report.add("Location: %.5f, %.5f (±%.0fm) • %s".format(lastLoc.lat, lastLoc.lon, lastLoc.accuracy, locStatus))
        } else {
            report.add("Location: $locStatus")
        }

        // 2. Camera capture & upload
        if (FmdAppPermission.CAMERA.isGranted(context) && settings.isCustomServerConfigured()) {
            CameraCaptureActivity.launch(context, lens, "")
            report.add("Camera: Capturing $lens photo for dashboard")
        } else if (!FmdAppPermission.CAMERA.isGranted(context)) {
            report.add("Camera: Skipped (CAMERA permission missing)")
        } else {
            report.add("Camera: Skipped (Custom Command Server not configured)")
        }

        // 3. Screenshot capture & upload (if optional Accessibility helper is enabled)
        if (FmdScreenshotService.isAvailable() && settings.isCustomServerConfigured()) {
            val shotRes = FmdScreenshotService.captureScreenshot()
            shotRes.fold(
                onSuccess = { bytes ->
                    val up = CustomServerRepository(context)
                        .uploadMedia("screenshot", bytes, "Captured via Pitbull command")
                    report.add(
                        if (up.isSuccess) "Screenshot: Uploaded (${bytes.size / 1024} KB)"
                        else "Screenshot: Upload failed (${up.exceptionOrNull()?.message})"
                    )
                },
                onFailure = { err ->
                    report.add("Screenshot: Failed (${err.message})")
                }
            )
        } else {
            report.add("Screenshot: Enable FMD Screenshot Helper in Accessibility Settings for silent screenshots")
        }

        // 4. Device status snapshot
        val bm = context.getSystemService(BatteryManager::class.java)
        val battery = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        report.add("Battery: ${if (battery >= 0) "$battery%" else "Unknown"} • Stolen Mode: ${if (settings.isStolenModeActive()) "ACTIVE" else "Standby"}")

        transport.send(context, "PITBULL REPORT:\n" + report.joinToString("\n"))
    }
}

class BluetoothCommand(context: Context) : FmdCommand(context) {
    override val keyword = "bluetooth"
    override val usage = "bluetooth [on | off]"
    override val permission = FmdPermission.BLUETOOTH
    override val icon = Icons.Filled.Bluetooth
    override val shortDescRes = R.string.cmd_bluetooth_short
    override val longDescRes = R.string.cmd_bluetooth_long
    override val requiredPermissions = listOf(FmdAppPermission.BLUETOOTH)

    override suspend fun executeInternal(args: List<String>, transport: Transport) {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null) {
            transport.send(context, "This device does not have Bluetooth hardware.")
            return
        }
        val state = if (adapter.isEnabled) "on" else "off"
        if (args.isEmpty()) {
            transport.send(context, "Bluetooth is currently $state.")
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            transport.send(context, "Bluetooth is currently $state. Android 13+ restricts apps from toggling Bluetooth programmatically.")
        } else {
            @Suppress("DEPRECATION")
            val ok = when (args.first().lowercase()) {
                "on" -> adapter.enable()
                "off" -> adapter.disable()
                else -> false
            }
            transport.send(context, if (ok) "Bluetooth state updated." else "Unable to toggle Bluetooth (currently $state).")
        }
    }
}

class BluetoothScanCommand(context: Context) : FmdCommand(context) {
    override val keyword = "bluetoothscan"
    override val usage = "bluetoothscan"
    override val permission = FmdPermission.BLUETOOTH_SCAN
    override val icon = Icons.Filled.BluetoothSearching
    override val shortDescRes = R.string.cmd_bluetoothscan_short
    override val longDescRes = R.string.cmd_bluetoothscan_long
    override val requiredPermissions = listOf(FmdAppPermission.BLUETOOTH)

    @SuppressLint("MissingPermission")
    override suspend fun executeInternal(args: List<String>, transport: Transport) {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null || !adapter.isEnabled) {
            transport.send(context, "Bluetooth is unavailable or turned off.")
            return
        }
        val bonded = runCatching { adapter.bondedDevices.orEmpty() }.getOrDefault(emptySet())
        if (bonded.isEmpty()) {
            transport.send(context, "No paired Bluetooth devices found.")
        } else {
            val list = bonded.joinToString("\n\n") { "Name: ${it.name ?: "Unknown"}\nAddress: ${it.address}" }
            transport.send(context, "Paired Bluetooth devices:\n\n$list")
        }
    }
}

class GpsCommand(context: Context) : FmdCommand(context) {
    override val keyword = "gps"
    override val usage = "gps [on | off]"
    override val permission = FmdPermission.GPS
    override val icon = Icons.Filled.GpsFixed
    override val shortDescRes = R.string.cmd_gps_short
    override val longDescRes = R.string.cmd_gps_long
    override val requiredPermissions = emptyList<FmdAppPermission>()
    override val optionalPermissions = listOf(FmdAppPermission.WRITE_SECURE_SETTINGS)

    override suspend fun executeInternal(args: List<String>, transport: Transport) {
        val lm = context.getSystemService(LocationManager::class.java)
        val isOn = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) lm?.isLocationEnabled == true
            else lm?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true
        }.getOrDefault(false)
        val state = if (isOn) "on" else "off"
        if (args.isEmpty() || !FmdAppPermission.WRITE_SECURE_SETTINGS.isGranted(context)) {
            val note = if (args.isNotEmpty()) " (WRITE_SECURE_SETTINGS required to toggle automatically)" else ""
            transport.send(context, "Location Services are currently $state.$note")
            return
        }
        val mode = when (args.first().lowercase()) {
            "on" -> android.provider.Settings.Secure.LOCATION_MODE_HIGH_ACCURACY
            "off" -> android.provider.Settings.Secure.LOCATION_MODE_OFF
            else -> null
        }
        if (mode == null) {
            transport.send(context, "Location Services are currently $state. Usage: $usage")
            return
        }
        @Suppress("DEPRECATION")
        val ok = runCatching {
            android.provider.Settings.Secure.putInt(
                context.contentResolver,
                android.provider.Settings.Secure.LOCATION_MODE,
                mode
            )
        }.isSuccess
        transport.send(context, if (ok) "Location Services set to ${args.first()}." else "Failed to toggle Location Services.")
    }
}

class NoDisturbCommand(context: Context) : FmdCommand(context) {
    override val keyword = "nodisturb"
    override val usage = "nodisturb [on | off]"
    override val permission = FmdPermission.NO_DISTURB
    override val icon = Icons.Filled.DoNotDisturbOn
    override val shortDescRes = R.string.cmd_nodisturb_short
    override val longDescRes = R.string.cmd_nodisturb_long
    override val requiredPermissions = listOf(FmdAppPermission.DND_ACCESS)

    override suspend fun executeInternal(args: List<String>, transport: Transport) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        when (args.firstOrNull()?.lowercase()) {
            "on" -> {
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE)
                transport.send(context, "Do Not Disturb turned on.")
            }
            "off" -> {
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                transport.send(context, "Do Not Disturb turned off.")
            }
            else -> {
                val active = nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
                transport.send(context, "Do Not Disturb is currently ${if (active) "on" else "off"}.")
            }
        }
    }
}

class RingerModeCommand(context: Context) : FmdCommand(context) {
    override val keyword = "ringermode"
    override val usage = "ringermode [normal | vibrate | silent]"
    override val permission = FmdPermission.RINGER_MODE
    override val icon = Icons.Filled.NotificationsActive
    override val shortDescRes = R.string.cmd_ringermode_short
    override val longDescRes = R.string.cmd_ringermode_long
    override val requiredPermissions = listOf(FmdAppPermission.DND_ACCESS)

    override suspend fun executeInternal(args: List<String>, transport: Transport) {
        val am = context.getSystemService(AudioManager::class.java) ?: return
        fun label(mode: Int) = when (mode) {
            AudioManager.RINGER_MODE_NORMAL -> "normal"
            AudioManager.RINGER_MODE_VIBRATE -> "vibrate"
            AudioManager.RINGER_MODE_SILENT -> "silent"
            else -> "unknown"
        }
        val old = label(am.ringerMode)
        val target = when (args.firstOrNull()?.lowercase()) {
            "normal" -> AudioManager.RINGER_MODE_NORMAL
            "vibrate" -> AudioManager.RINGER_MODE_VIBRATE
            "silent" -> AudioManager.RINGER_MODE_SILENT
            else -> null
        }
        if (target == null) {
            transport.send(context, "Current ringer mode is \"$old\".")
        } else {
            am.ringerMode = target
            transport.send(context, "Ringer mode changed from \"$old\" to \"${label(target)}\".")
        }
    }
}

class StatsCommand(context: Context) : FmdCommand(context) {
    override val keyword = "stats"
    override val usage = "stats"
    override val permission = FmdPermission.STATS
    override val icon = Icons.Filled.BatteryChargingFull
    override val shortDescRes = R.string.cmd_stats_short
    override val longDescRes = R.string.cmd_stats_long
    override val requiredPermissions = emptyList<FmdAppPermission>()
    override val optionalPermissions = listOf(FmdAppPermission.LOCATION)

    @SuppressLint("MissingPermission")
    override suspend fun executeInternal(args: List<String>, transport: Transport) {
        val bm = context.getSystemService(BatteryManager::class.java)
        val batteryPct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val isCharging = bm?.isCharging == true

        val ips = buildList {
            runCatching {
                NetworkInterface.getNetworkInterfaces()?.toList()?.forEach { iface ->
                    iface.inetAddresses?.toList()?.forEach { addr ->
                        if (!addr.isLoopbackAddress && addr is Inet4Address) {
                            add("${iface.name}: ${addr.hostAddress}")
                        }
                    }
                }
            }
        }

        val wifiSummary = if (FmdAppPermission.LOCATION.isGranted(context)) {
            val wm = context.applicationContext.getSystemService(WifiManager::class.java)
            val results = runCatching { wm?.scanResults.orEmpty().take(5) }.getOrDefault(emptyList())
            if (results.isEmpty()) "None cached"
            else results.joinToString("\n") { res ->
                val ssid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    res.wifiSsid?.toString()?.trim('"') ?: "Hidden"
                } else {
                    @Suppress("DEPRECATION")
                    res.SSID.ifBlank { "Hidden" }
                }
                "$ssid (${res.BSSID})"
            }
        } else {
            "Grant Location permission to read nearby Wi-Fi networks."
        }

        val msg = buildString {
            appendLine("Device Statistics:")
            appendLine("Battery: ${if (batteryPct >= 0) "$batteryPct%" else "Unknown"} (${if (isCharging) "charging" else "discharging"})")
            appendLine()
            appendLine("IPv4 Addresses:")
            appendLine(if (ips.isEmpty()) "None active" else ips.joinToString("\n"))
            appendLine()
            appendLine("Wi-Fi Networks:")
            append(wifiSummary)
        }
        transport.send(context, msg)
    }
}

class DeleteCommand(context: Context) : FmdCommand(context) {
    override val keyword = "delete"
    override val usage = "delete <password> [dryrun]"
    override val permission = FmdPermission.DELETE
    override val icon = Icons.Filled.DeleteForever
    override val shortDescRes = R.string.cmd_delete_short
    override val longDescRes = R.string.cmd_delete_long
    override val requiredPermissions = listOf(FmdAppPermission.DEVICE_ADMIN)

    override suspend fun executeInternal(args: List<String>, transport: Transport) {
        val settings = SettingsRepository.getInstance(context)
        if (!settings.isWipeEnabled()) {
            transport.send(context, "Cannot delete: delete command is disabled in General settings.")
            return
        }
        val pw = args.firstOrNull()
        if (pw.isNullOrEmpty()) {
            transport.send(context, "Cannot delete: missing password. Usage: $usage")
            return
        }
        if (!settings.verifyWipePassword(pw)) {
            transport.send(context, "Cannot delete: incorrect password.")
            return
        }
        if (args.contains("dryrun")) {
            transport.send(context, "Dry run successful: password verified, factory reset skipped.")
            return
        }
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(context, DeviceAdminReceiver::class.java)
        if (dpm?.isAdminActive(admin) != true) {
            transport.send(context, "Cannot delete: Device Administrator is not enabled.")
            return
        }
        transport.send(context, "Initiating authorized device wipe.")
        runCatching { dpm.wipeData(0) }
            .onFailure { transport.send(context, "Wipe failed: ${it.message}") }
    }
}

class StolenCommand(context: Context) : FmdCommand(context) {
    override val keyword = "stolen"
    override val usage = "stolen [on | off <password>]"
    override val permission = FmdPermission.STOLEN
    override val icon = Icons.Filled.Shield
    override val shortDescRes = R.string.cmd_stolen_short
    override val longDescRes = R.string.cmd_stolen_long
    override val requiredPermissions = emptyList<FmdAppPermission>()
    override val optionalPermissions = listOf(
        FmdAppPermission.DEVICE_ADMIN,
        FmdAppPermission.LOCATION,
        FmdAppPermission.DND_ACCESS,
        FmdAppPermission.WRITE_SECURE_SETTINGS
    )

    override suspend fun executeInternal(args: List<String>, transport: Transport) {
        val action = args.firstOrNull()?.lowercase() ?: "on"
        if (action == "off") {
            val pw = args.getOrNull(1).orEmpty()
            val ok = StolenModeManager.deactivateWithPassword(context, pw)
            transport.send(
                context,
                if (ok) "Stolen Mode deactivated." else "Invalid recovery password. Stolen Mode remains active."
            )
            return
        }
        StolenModeManager.activate(context, "Command via ${transport.getDestinationLabel()}")
        val syncStatus = StolenModeManager.captureAndSyncLocation(context)
        transport.send(
            context,
            "STOLEN MODE ACTIVATED: siren locked at max volume, owner contact splashed on screen, GPS sync status: $syncStatus"
        )
    }
}

class HelpCommand(context: Context, private val allCommands: () -> List<FmdCommand>) : FmdCommand(context) {
    override val keyword = "help"
    override val usage = "help"
    override val permission = FmdPermission.HELP
    override val icon = Icons.AutoMirrored.Filled.Help
    override val shortDescRes = R.string.cmd_help_short
    override val longDescRes = R.string.cmd_help_long
    override val requiredPermissions = emptyList<FmdAppPermission>()

    override suspend fun executeInternal(args: List<String>, transport: Transport) {
        val trigger = SettingsRepository.getInstance(context).getTriggerWord()
        val lines = allCommands().joinToString("\n") { "• $trigger ${it.usage}" }
        transport.send(context, "FMD Commands:\n$lines")
    }
}

fun availableCommands(context: Context): List<FmdCommand> {
    lateinit var list: List<FmdCommand>
    list = listOf(
        PitbullCommand(context),
        StolenCommand(context),
        LocateCommand(context),
        RingCommand(context),
        LockCommand(context),
        FlashCommand(context),
        CameraCommand(context),
        ScreenshotCommand(context),
        StatsCommand(context),
        BluetoothCommand(context),
        BluetoothScanCommand(context),
        GpsCommand(context),
        NoDisturbCommand(context),
        RingerModeCommand(context),
        DeleteCommand(context),
        HelpCommand(context) { list }
    )
    return list
}
