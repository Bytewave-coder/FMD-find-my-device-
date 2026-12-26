package com.example.stolen

import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.provider.Settings
import com.example.data.FmdLocation
import com.example.data.SettingsRepository
import com.example.data.fmdLog
import com.example.net.CustomServerRepository
import com.example.net.FmdServerRepository
import com.example.permissions.FmdAppPermission
import com.example.receiver.DeviceAdminReceiver
import com.example.ui.StolenAlertActivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object StolenModeManager {
    private const val TAG = "StolenMode"

    fun activate(context: Context, reason: String = "Manual activation") {
        val settings = SettingsRepository.getInstance(context)
        settings.setStolenModeActive(true)
        context.fmdLog().add("WARN", TAG, "STOLEN MODE ACTIVATED ($reason)")

        // Try enabling GPS automatically if WRITE_SECURE_SETTINGS is granted
        tryEnableGps(context)

        // Lock device immediately via Device Admin if enabled
        if (settings.isStolenAutoLockEnabled()) {
            val dpm = context.getSystemService(DevicePolicyManager::class.java)
            val admin = ComponentName(context, DeviceAdminReceiver::class.java)
            if (dpm?.isAdminActive(admin) == true) {
                runCatching {
                    dpm.lockNow()
                    context.fmdLog().add("INFO", TAG, "Device locked via DevicePolicyManager.")
                }
            }
        }

        launchAlertScreen(context)
    }

    fun deactivateWithPassword(context: Context, password: String): Boolean {
        val settings = SettingsRepository.getInstance(context)
        val ok = if (!settings.hasStolenPassword()) {
            // If no password configured yet, allow disarm so user isn't permanently locked out
            true
        } else {
            settings.verifyStolenPassword(password)
        }
        if (ok) {
            settings.setStolenModeActive(false)
            settings.setStolenLastUploadStatus("Disarmed")
            context.fmdLog().add("INFO", TAG, "Stolen Mode disarmed by owner password.")
        } else {
            context.fmdLog().add("WARN", TAG, "Invalid password attempt during Stolen Mode!")
        }
        return ok
    }

    fun launchAlertScreen(context: Context) {
        val intent = Intent(context, StolenAlertActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            context.fmdLog().add("ERROR", TAG, "Failed to launch StolenAlertActivity: ${it.message}")
        }
    }

    fun tryEnableGps(context: Context): Boolean {
        if (!FmdAppPermission.WRITE_SECURE_SETTINGS.isGranted(context)) return false
        return runCatching {
            @Suppress("DEPRECATION")
            Settings.Secure.putInt(
                context.contentResolver,
                Settings.Secure.LOCATION_MODE,
                Settings.Secure.LOCATION_MODE_HIGH_ACCURACY
            )
            context.fmdLog().add("INFO", TAG, "GPS automatically switched to High Accuracy.")
            true
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    suspend fun captureAndSyncLocation(context: Context): String {
        val settings = SettingsRepository.getInstance(context)
        if (!FmdAppPermission.LOCATION.isGranted(context)) {
            val status = "Location permission missing"
            settings.setStolenLastUploadStatus(status)
            return status
        }

        val lm = context.getSystemService(LocationManager::class.java)
        val provider = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            LocationManager.FUSED_PROVIDER
        } else {
            LocationManager.GPS_PROVIDER
        }

        val fresh = if (lm != null && runCatching { lm.isProviderEnabled(provider) }.getOrDefault(false)) {
            withTimeoutOrNull(6_000L) {
                val d = CompletableDeferred<Location?>()
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        d.complete(location)
                        lm.removeUpdates(this)
                    }
                }
                withContext(Dispatchers.Main) {
                    runCatching {
                        lm.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
                    }.onFailure { d.complete(null) }
                }
                d.await()
            }
        } else null

        val best = fresh
            ?: runCatching { lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()
            ?: runCatching { lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()
            ?: return run {
                val s = "Waiting for GPS fix..."
                settings.setStolenLastUploadStatus(s)
                s
            }

        val loc = FmdLocation(
            lat = best.latitude,
            lon = best.longitude,
            accuracy = best.accuracy,
            altitude = best.altitude,
            bearing = best.bearing,
            speed = best.speed,
            provider = best.provider ?: provider,
            timestampMillis = System.currentTimeMillis()
        )
        settings.saveLastLocation(loc)
        context.fmdLog().add(
            "INFO",
            TAG,
            "Live fix: %.5f, %.5f (±%.0fm)".format(loc.lat, loc.lon, loc.accuracy)
        )

        val statuses = mutableListOf<String>()
        if (settings.isCustomServerConfigured()) {
            val customRes = CustomServerRepository(context).uploadLocation(loc)
            if (customRes.isSuccess) {
                statuses.add("Synced to custom dashboard")
            } else {
                statuses.add("Dashboard upload failed: ${customRes.exceptionOrNull()?.message?.take(36)}")
            }
        }
        if (settings.serverAccountExists()) {
            val res = FmdServerRepository(context).uploadLocation(loc)
            if (res.isSuccess) {
                statuses.add("Synced to FMD Server")
            } else {
                statuses.add("FMD Server failed: ${res.exceptionOrNull()?.message?.take(36)}")
            }
        }
        val status = if (statuses.isNotEmpty()) {
            statuses.joinToString(" • ")
        } else {
            "Saved locally (connect your dashboard or FMD Server to sync online)"
        }
        settings.setStolenLastUploadStatus(status)
        return status
    }
}
