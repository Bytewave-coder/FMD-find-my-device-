package com.example.net

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.util.Base64
import com.example.data.FmdLocation
import com.example.data.SettingsRepository
import com.example.data.fmdLog
import com.example.permissions.FmdAppPermission
import com.example.services.FmdScreenshotService
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class CustomServerCommand(
    @SerializedName("id") val id: String = "",
    @SerializedName("raw") val raw: String = "",
    @SerializedName("createdAt") val createdAt: Long = 0L
)

private data class NextCommandsResponse(
    @SerializedName("commands") val commands: List<CustomServerCommand> = emptyList()
)

private data class HealthResponse(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("name") val name: String = "",
    @SerializedName("version") val version: String = ""
)

/**
 * REST client for the user's self-hosted HTML/CSS/JS Command Control Dashboard (web-dashboard/server.js).
 */
class CustomServerRepository(private val context: Context) {
    private val settings = SettingsRepository.getInstance(context)
    private val gson = Gson()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun buildClient(token: String = settings.getCustomDeviceToken()): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val reqBuilder = chain.request().newBuilder()
                    .header("Accept", "application/json")
                if (token.isNotBlank()) {
                    reqBuilder.header("Authorization", "Bearer $token")
                }
                chain.proceed(reqBuilder.build())
            }
            .build()

    private fun validateBaseUrl(url: String): String {
        val cleaned = url.trim().trimEnd('/')
        val allowed = cleaned.startsWith("https://") ||
            cleaned.startsWith("http://localhost") ||
            cleaned.startsWith("http://10.0.2.2") ||
            cleaned.startsWith("http://127.0.0.1")
        require(allowed) {
            "Use HTTPS for remote dashboard URLs (http allowed for localhost / 10.0.2.2 / 127.0.0.1)."
        }
        return cleaned
    }

    suspend fun testConnection(urlOverride: String? = null): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = validateBaseUrl(urlOverride ?: settings.getCustomServerUrl())
            val req = Request.Builder().url("$base/api/health").get().build()
            buildClient("").newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("HTTP ${res.code}: ${body.take(120)}")
                val health = runCatching { gson.fromJson(body, HealthResponse::class.java) }.getOrNull()
                if (health?.ok != true) error("Endpoint did not respond with FMD health status.")
                val label = "${health.name} v${health.version}".trim()
                settings.updateCustomSyncStatus("Reachable ($label)")
                label
            }
        }.onFailure { err ->
            settings.updateCustomSyncStatus("Connection failed: ${err.message?.take(60)}")
            context.fmdLog().add("WARN", TAG, "Health check failed: ${err.message}")
        }
    }

    suspend fun sendHeartbeat(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = validateBaseUrl(settings.getCustomServerUrl())
            val token = settings.getCustomDeviceToken()
            require(token.isNotBlank()) { "Device pairing token is missing." }

            val bm = context.getSystemService(BatteryManager::class.java)
            val batteryPct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL

            val payload = mapOf(
                "deviceId" to settings.getCustomDeviceId(),
                "model" to "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
                "androidVersion" to Build.VERSION.RELEASE.orEmpty(),
                "batteryPct" to batteryPct,
                "charging" to charging,
                "stolenModeActive" to settings.isStolenModeActive(),
                "triggerWord" to settings.getTriggerWord(),
                "screenshotReady" to FmdScreenshotService.isAvailable(),
                "cameraReady" to FmdAppPermission.CAMERA.isGranted(context),
                "deviceAdminReady" to FmdAppPermission.DEVICE_ADMIN.isGranted(context)
            )
            val req = Request.Builder()
                .url("$base/api/device/heartbeat")
                .post(gson.toJson(payload).toRequestBody(jsonMediaType))
                .build()
            buildClient(token).newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("Heartbeat HTTP ${res.code}")
                settings.updateCustomSyncStatus("Connected")
            }
        }.onFailure { err ->
            settings.updateCustomSyncStatus("Sync error: ${err.message?.take(60)}")
            context.fmdLog().add("WARN", TAG, "Heartbeat failed: ${err.message}")
        }
    }

    suspend fun pollNextCommands(): Result<List<CustomServerCommand>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = validateBaseUrl(settings.getCustomServerUrl())
            val token = settings.getCustomDeviceToken()
            require(token.isNotBlank()) { "Device pairing token is missing." }
            val deviceIdEncoded = URLEncoder.encode(settings.getCustomDeviceId(), Charsets.UTF_8.name())
            val req = Request.Builder()
                .url("$base/api/device/commands/next?deviceId=$deviceIdEncoded")
                .get()
                .build()
            buildClient(token).newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("Poll HTTP ${res.code}")
                val parsed = gson.fromJson(body, NextCommandsResponse::class.java)
                settings.updateCustomSyncStatus("Connected • Listening")
                parsed?.commands.orEmpty()
            }
        }
    }

    suspend fun reportCommandResult(
        commandId: String,
        status: String,
        output: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (commandId.isBlank()) return@runCatching
            val base = validateBaseUrl(settings.getCustomServerUrl())
            val token = settings.getCustomDeviceToken()
            val payload = mapOf(
                "status" to status,
                "output" to output.take(2000)
            )
            val safeId = URLEncoder.encode(commandId, Charsets.UTF_8.name())
            val req = Request.Builder()
                .url("$base/api/device/commands/$safeId/result")
                .post(gson.toJson(payload).toRequestBody(jsonMediaType))
                .build()
            buildClient(token).newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("Result HTTP ${res.code}")
            }
        }
    }

    suspend fun uploadLocation(location: FmdLocation): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = validateBaseUrl(settings.getCustomServerUrl())
            val token = settings.getCustomDeviceToken()
            require(token.isNotBlank()) { "Device pairing token is missing." }
            val payload = mapOf(
                "deviceId" to settings.getCustomDeviceId(),
                "lat" to location.lat,
                "lon" to location.lon,
                "accuracy" to location.accuracy,
                "altitude" to location.altitude,
                "speed" to location.speed,
                "provider" to location.provider,
                "timestampMillis" to location.timestampMillis
            )
            val req = Request.Builder()
                .url("$base/api/device/location")
                .post(gson.toJson(payload).toRequestBody(jsonMediaType))
                .build()
            buildClient(token).newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("Location HTTP ${res.code}")
                context.fmdLog().add("INFO", TAG, "Uploaded location to custom dashboard.")
            }
        }
    }

    suspend fun uploadMedia(
        type: String,
        imageBytes: ByteArray,
        caption: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = validateBaseUrl(settings.getCustomServerUrl())
            val token = settings.getCustomDeviceToken()
            require(token.isNotBlank()) { "Device pairing token is missing." }
            require(imageBytes.isNotEmpty() && imageBytes.size <= 6 * 1024 * 1024) {
                "Image size out of range."
            }
            val b64 = Base64.encodeToString(imageBytes, Base64.NO_WRAP)
            val payload = mapOf(
                "deviceId" to settings.getCustomDeviceId(),
                "type" to type,
                "imageBase64" to b64,
                "caption" to caption.take(200)
            )
            val req = Request.Builder()
                .url("$base/api/device/media")
                .post(gson.toJson(payload).toRequestBody(jsonMediaType))
                .build()
            buildClient(token).newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("Media upload HTTP ${res.code}")
                context.fmdLog().add("INFO", TAG, "Uploaded $type image (${imageBytes.size} bytes) to dashboard.")
            }
        }
    }

    companion object {
        private const val TAG = "CustomServer"
    }
}
