package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import com.example.BuildConfig
import com.example.commands.FmdPermission

enum class AppThemeMode(val value: Int, val label: String) {
    SYSTEM(0, "Follow system"),
    LIGHT(1, "Light"),
    DARK(2, "Dark");

    companion object {
        fun fromValue(value: Int): AppThemeMode = entries.firstOrNull { it.value == value } ?: SYSTEM
    }
}

data class BackgroundLocationType(
    val fused: Boolean = false,
    val gps: Boolean = false,
    val cell: Boolean = false
) {
    fun encode(): Int {
        var state = BASE
        if (fused) state = state or FUSED
        if (gps) state = state or GPS
        if (cell) state = state or CELL
        return state
    }

    fun summary(): String {
        val parts = buildList {
            if (fused) add("Fused")
            if (gps) add("GPS")
            if (cell) add("Cell")
        }
        return if (parts.isEmpty()) "None" else parts.joinToString(", ")
    }

    companion object {
        private const val BASE = 0x1000
        private const val FUSED = 0x1
        private const val GPS = 0x2
        private const val CELL = 0x4

        fun decode(encoded: Int): BackgroundLocationType = BackgroundLocationType(
            fused = (encoded and FUSED) != 0,
            gps = (encoded and GPS) != 0,
            cell = (encoded and CELL) != 0
        )
    }
}

data class FmdLocation(
    val lat: Double,
    val lon: Double,
    val accuracy: Float = 0f,
    val altitude: Double = 0.0,
    val bearing: Float = 0f,
    val speed: Float = 0f,
    val provider: String = "unknown",
    val timestampMillis: Long = System.currentTimeMillis()
) {
    fun toFormattedMessage(): String = buildString {
        appendLine("Provider: $provider")
        appendLine("Lat: %.6f".format(lat))
        appendLine("Lon: %.6f".format(lon))
        if (accuracy > 0f) appendLine("Accuracy: %.1f m".format(accuracy))
        if (altitude != 0.0) appendLine("Altitude: %.1f m".format(altitude))
        append("OpenStreetMap: https://www.openstreetmap.org/?mlat=$lat&mlon=$lon#map=16/$lat/$lon")
    }
}

data class SettingsSnapshot(
    val triggerWord: String,
    val wipeEnabled: Boolean,
    val hasWipePassword: Boolean,
    val lockScreenMessage: String,
    val ringtoneUri: String,
    val openCellIdApiKey: String,
    val useBeaconDb: Boolean,
    val serverUrl: String,
    val serverUsername: String,
    val serverFingerprint: String,
    val serverConnected: Boolean,
    val serverPermissions: Long,
    val serverUploadIntervalMinutes: Int,
    val serverLocationType: BackgroundLocationType,
    val serverLowBatteryUpload: Boolean,
    val serverCheckIntervalHours: Int,
    val serverNotifyAfterHours: Int,
    val serverLastConnectivityMillis: Long,
    val serverPushUrl: String,
    val lastLocation: FmdLocation?,
    val themeMode: AppThemeMode,
    val dynamicColors: Boolean,
    val stolenModeActive: Boolean,
    val ownerPhoneNumber: String,
    val stolenAlertMessage: String,
    val hasStolenPassword: Boolean,
    val stolenVoiceEnabled: Boolean,
    val stolenVolumeLockEnabled: Boolean,
    val stolenAutoLockEnabled: Boolean,
    val stolenTrackingIntervalSec: Int,
    val stolenLastUploadStatus: String,
    val alwaysShowSplashOnLock: Boolean,
    val stolenAudio1Path: String,
    val stolenAudio1Name: String,
    val stolenAudio2Path: String,
    val stolenAudio2Name: String,
    val customServerEnabled: Boolean,
    val customServerUrl: String,
    val customDeviceId: String,
    val customHasDeviceToken: Boolean,
    val customPollIntervalSec: Int,
    val customLastSyncStatus: String,
    val customLastSyncTimeMillis: Long
)

class SettingsRepository private constructor(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _snapshot = MutableStateFlow(readSnapshot())
    val snapshot: StateFlow<SettingsSnapshot> = _snapshot.asStateFlow()

    fun getTriggerWord(): String =
        prefs.getString(KEY_TRIGGER_WORD, BuildConfig.DEFAULT_FMD_COMMAND)
            ?.trim()?.ifEmpty { BuildConfig.DEFAULT_FMD_COMMAND }
            ?: BuildConfig.DEFAULT_FMD_COMMAND

    fun setTriggerWord(word: String) {
        val cleaned = word.trim().lowercase().ifEmpty { BuildConfig.DEFAULT_FMD_COMMAND }
        prefs.edit().putString(KEY_TRIGGER_WORD, cleaned).apply()
        refresh()
    }

    fun isWipeEnabled(): Boolean = prefs.getBoolean(KEY_WIPE_ENABLED, false)
    fun setWipeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WIPE_ENABLED, enabled).apply()
        refresh()
    }

    fun setWipePassword(password: String) {
        val trimmed = password.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY_WIPE_PASSWORD_HASH).apply()
        } else {
            prefs.edit().putString(KEY_WIPE_PASSWORD_HASH, hashLocalPassword(trimmed)).apply()
        }
        refresh()
    }

    fun verifyWipePassword(password: String): Boolean {
        val stored = prefs.getString(KEY_WIPE_PASSWORD_HASH, null) ?: return false
        return constantTimeEquals(stored, hashLocalPassword(password))
    }

    fun getLockScreenMessage(): String =
        prefs.getString(KEY_LOCK_MESSAGE, "This device is lost. Please contact the owner.") ?: ""

    fun setLockScreenMessage(message: String) {
        prefs.edit().putString(KEY_LOCK_MESSAGE, message).apply()
        refresh()
    }

    fun getRingtoneUri(): String = prefs.getString(KEY_RINGTONE_URI, "") ?: ""
    fun setRingtoneUri(uri: String) {
        prefs.edit().putString(KEY_RINGTONE_URI, uri).apply()
        refresh()
    }

    fun getOpenCellIdApiKey(): String = prefs.getString(KEY_OPENCELLID_KEY, "") ?: ""
    fun setOpenCellIdApiKey(key: String) {
        prefs.edit().putString(KEY_OPENCELLID_KEY, key.trim()).apply()
        refresh()
    }

    fun isUseBeaconDb(): Boolean = prefs.getBoolean(KEY_USE_BEACONDB, true)
    fun setUseBeaconDb(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_USE_BEACONDB, enabled).apply()
        refresh()
    }

    fun getServerUrl(): String =
        prefs.getString(KEY_SERVER_URL, BuildConfig.DEFAULT_FMD_SERVER_URL)
            ?.trim()?.ifEmpty { BuildConfig.DEFAULT_FMD_SERVER_URL }
            ?: BuildConfig.DEFAULT_FMD_SERVER_URL

    fun setServerUrl(url: String) {
        prefs.edit().putString(KEY_SERVER_URL, url.trim().trimEnd('/')).apply()
        refresh()
    }

    fun serverAccountExists(): Boolean =
        !prefs.getString(KEY_SERVER_USERNAME, null).isNullOrBlank()

    fun getServerUsername(): String = prefs.getString(KEY_SERVER_USERNAME, "") ?: ""

    fun saveServerAccount(url: String, username: String, accessToken: String, fingerprint: String) {
        prefs.edit()
            .putString(KEY_SERVER_URL, url.trim().trimEnd('/'))
            .putString(KEY_SERVER_USERNAME, username.trim())
            .putString(KEY_SERVER_TOKEN, accessToken)
            .putString(KEY_SERVER_FINGERPRINT, fingerprint)
            .putLong(KEY_SERVER_LAST_CONNECTIVITY, System.currentTimeMillis())
            .apply()
        refresh()
    }

    fun getServerToken(): String = prefs.getString(KEY_SERVER_TOKEN, "") ?: ""

    fun updateLastConnectivity(timeMillis: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_SERVER_LAST_CONNECTIVITY, timeMillis).apply()
        refresh()
    }

    fun clearServerAccount() {
        prefs.edit()
            .remove(KEY_SERVER_USERNAME)
            .remove(KEY_SERVER_TOKEN)
            .remove(KEY_SERVER_FINGERPRINT)
            .remove(KEY_SERVER_PUSH_URL)
            .apply()
        refresh()
    }

    fun getServerPermissions(): Long =
        prefs.getLong(KEY_SERVER_PERMISSIONS, FmdPermission.ALL)

    fun setServerPermissions(mask: Long) {
        prefs.edit().putLong(KEY_SERVER_PERMISSIONS, mask).apply()
        refresh()
    }

    fun getUploadIntervalMinutes(): Int = prefs.getInt(KEY_UPLOAD_INTERVAL_MIN, 60)
    fun setUploadIntervalMinutes(minutes: Int) {
        prefs.edit().putInt(KEY_UPLOAD_INTERVAL_MIN, minutes.coerceAtLeast(0)).apply()
        refresh()
    }

    fun getBackgroundLocationType(): BackgroundLocationType =
        BackgroundLocationType.decode(prefs.getInt(KEY_BG_LOCATION_TYPE, BackgroundLocationType(fused = true).encode()))

    fun setBackgroundLocationType(type: BackgroundLocationType) {
        prefs.edit().putInt(KEY_BG_LOCATION_TYPE, type.encode()).apply()
        refresh()
    }

    fun isLowBatteryUploadEnabled(): Boolean = prefs.getBoolean(KEY_LOW_BAT_UPLOAD, true)
    fun setLowBatteryUploadEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOW_BAT_UPLOAD, enabled).apply()
        refresh()
    }

    fun getCheckIntervalHours(): Int = prefs.getInt(KEY_CHECK_INTERVAL_HOURS, 0)
    fun setCheckIntervalHours(hours: Int) {
        prefs.edit().putInt(KEY_CHECK_INTERVAL_HOURS, hours.coerceAtLeast(0)).apply()
        refresh()
    }

    fun getNotifyAfterHours(): Int = prefs.getInt(KEY_NOTIFY_AFTER_HOURS, 24)
    fun setNotifyAfterHours(hours: Int) {
        prefs.edit().putInt(KEY_NOTIFY_AFTER_HOURS, hours.coerceAtLeast(1)).apply()
        refresh()
    }

    fun setServerPushUrl(url: String) {
        prefs.edit().putString(KEY_SERVER_PUSH_URL, url.trim()).apply()
        refresh()
    }

    fun saveLastLocation(location: FmdLocation) {
        prefs.edit()
            .putString(KEY_LAST_LAT, location.lat.toString())
            .putString(KEY_LAST_LON, location.lon.toString())
            .putFloat(KEY_LAST_ACC, location.accuracy)
            .putString(KEY_LAST_ALT, location.altitude.toString())
            .putFloat(KEY_LAST_BEARING, location.bearing)
            .putFloat(KEY_LAST_SPEED, location.speed)
            .putString(KEY_LAST_PROVIDER, location.provider)
            .putLong(KEY_LAST_TIME, location.timestampMillis)
            .apply()
        refresh()
    }

    fun getLastLocation(): FmdLocation? {
        val lat = prefs.getString(KEY_LAST_LAT, null)?.toDoubleOrNull() ?: return null
        val lon = prefs.getString(KEY_LAST_LON, null)?.toDoubleOrNull() ?: return null
        return FmdLocation(
            lat = lat,
            lon = lon,
            accuracy = prefs.getFloat(KEY_LAST_ACC, 0f),
            altitude = prefs.getString(KEY_LAST_ALT, null)?.toDoubleOrNull() ?: 0.0,
            bearing = prefs.getFloat(KEY_LAST_BEARING, 0f),
            speed = prefs.getFloat(KEY_LAST_SPEED, 0f),
            provider = prefs.getString(KEY_LAST_PROVIDER, "saved") ?: "saved",
            timestampMillis = prefs.getLong(KEY_LAST_TIME, 0L)
        )
    }

    fun getThemeMode(): AppThemeMode = AppThemeMode.fromValue(prefs.getInt(KEY_THEME_MODE, 0))
    fun setThemeMode(mode: AppThemeMode) {
        prefs.edit().putInt(KEY_THEME_MODE, mode.value).apply()
        refresh()
    }

    fun isDynamicColorsEnabled(): Boolean = prefs.getBoolean(KEY_DYNAMIC_COLORS, false)
    fun setDynamicColorsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DYNAMIC_COLORS, enabled).apply()
        refresh()
    }

    fun isStolenModeActive(): Boolean = prefs.getBoolean(KEY_STOLEN_ACTIVE, false)
    fun setStolenModeActive(active: Boolean) {
        prefs.edit().putBoolean(KEY_STOLEN_ACTIVE, active).apply()
        refresh()
    }

    fun getOwnerPhoneNumber(): String = prefs.getString(KEY_OWNER_PHONE, "") ?: ""
    fun setOwnerPhoneNumber(phone: String) {
        prefs.edit().putString(KEY_OWNER_PHONE, phone.trim()).apply()
        refresh()
    }

    fun getStolenAlertMessage(): String =
        prefs.getString(
            KEY_STOLEN_MESSAGE,
            "THIS PHONE IS LOST / STOLEN. Please contact the owner and return this phone immediately."
        ) ?: ""

    fun setStolenAlertMessage(message: String) {
        prefs.edit().putString(KEY_STOLEN_MESSAGE, message.trim()).apply()
        refresh()
    }

    fun hasStolenPassword(): Boolean =
        !prefs.getString(KEY_STOLEN_PASSWORD_HASH, null).isNullOrEmpty()

    fun setStolenPassword(password: String) {
        val trimmed = password.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY_STOLEN_PASSWORD_HASH).apply()
        } else {
            prefs.edit().putString(KEY_STOLEN_PASSWORD_HASH, hashLocalPassword(trimmed)).apply()
        }
        refresh()
    }

    fun verifyStolenPassword(password: String): Boolean {
        val stored = prefs.getString(KEY_STOLEN_PASSWORD_HASH, null) ?: return false
        return constantTimeEquals(stored, hashLocalPassword(password))
    }

    fun isStolenVoiceEnabled(): Boolean = prefs.getBoolean(KEY_STOLEN_VOICE, true)
    fun setStolenVoiceEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_STOLEN_VOICE, enabled).apply()
        refresh()
    }

    fun isStolenVolumeLockEnabled(): Boolean = prefs.getBoolean(KEY_STOLEN_VOLUME_LOCK, true)
    fun setStolenVolumeLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_STOLEN_VOLUME_LOCK, enabled).apply()
        refresh()
    }

    fun isStolenAutoLockEnabled(): Boolean = prefs.getBoolean(KEY_STOLEN_AUTO_LOCK, true)
    fun setStolenAutoLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_STOLEN_AUTO_LOCK, enabled).apply()
        refresh()
    }

    fun getStolenTrackingIntervalSec(): Int = prefs.getInt(KEY_STOLEN_INTERVAL_SEC, 20)
    fun setStolenTrackingIntervalSec(seconds: Int) {
        prefs.edit().putInt(KEY_STOLEN_INTERVAL_SEC, seconds.coerceIn(5, 300)).apply()
        refresh()
    }

    fun getStolenLastUploadStatus(): String =
        prefs.getString(KEY_STOLEN_UPLOAD_STATUS, "Idle") ?: "Idle"

    fun setStolenLastUploadStatus(status: String) {
        prefs.edit().putString(KEY_STOLEN_UPLOAD_STATUS, status).apply()
        refresh()
    }

    fun isAlwaysShowSplashOnLock(): Boolean = prefs.getBoolean(KEY_ALWAYS_SHOW_SPLASH, true)
    fun setAlwaysShowSplashOnLock(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ALWAYS_SHOW_SPLASH, enabled).apply()
        refresh()
    }

    fun getStolenAudio1Path(): String = prefs.getString(KEY_STOLEN_AUDIO_1_PATH, "") ?: ""
    fun getStolenAudio1Name(): String = prefs.getString(KEY_STOLEN_AUDIO_1_NAME, "") ?: ""
    fun setStolenAudio1(path: String, displayName: String) {
        prefs.edit()
            .putString(KEY_STOLEN_AUDIO_1_PATH, path)
            .putString(KEY_STOLEN_AUDIO_1_NAME, displayName)
            .apply()
        refresh()
    }

    fun getStolenAudio2Path(): String = prefs.getString(KEY_STOLEN_AUDIO_2_PATH, "") ?: ""
    fun getStolenAudio2Name(): String = prefs.getString(KEY_STOLEN_AUDIO_2_NAME, "") ?: ""
    fun setStolenAudio2(path: String, displayName: String) {
        prefs.edit()
            .putString(KEY_STOLEN_AUDIO_2_PATH, path)
            .putString(KEY_STOLEN_AUDIO_2_NAME, displayName)
            .apply()
        refresh()
    }

    fun getEffectiveSplashMessage(): String =
        getStolenAlertMessage().ifBlank { getLockScreenMessage() }

    // Custom Self-Hosted Command Server
    fun isCustomServerEnabled(): Boolean = prefs.getBoolean(KEY_CUSTOM_SERVER_ENABLED, false)
    fun setCustomServerEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CUSTOM_SERVER_ENABLED, enabled).apply()
        refresh()
    }

    fun getCustomServerUrl(): String = prefs.getString(KEY_CUSTOM_SERVER_URL, "")?.trim()?.trimEnd('/') ?: ""
    fun setCustomServerUrl(url: String) {
        prefs.edit().putString(KEY_CUSTOM_SERVER_URL, url.trim().trimEnd('/')).apply()
        refresh()
    }

    fun getCustomDeviceId(): String =
        prefs.getString(KEY_CUSTOM_DEVICE_ID, "my-phone")?.trim()?.ifBlank { "my-phone" } ?: "my-phone"
    fun setCustomDeviceId(deviceId: String) {
        val clean = deviceId.trim().replace(Regex("[^a-zA-Z0-9._-]"), "-").take(64).ifBlank { "my-phone" }
        prefs.edit().putString(KEY_CUSTOM_DEVICE_ID, clean).apply()
        refresh()
    }

    fun getCustomDeviceToken(): String = prefs.getString(KEY_CUSTOM_DEVICE_TOKEN, "")?.trim() ?: ""
    fun hasCustomDeviceToken(): Boolean = getCustomDeviceToken().isNotBlank()
    fun setCustomDeviceToken(token: String) {
        prefs.edit().putString(KEY_CUSTOM_DEVICE_TOKEN, token.trim()).apply()
        refresh()
    }

    fun getCustomPollIntervalSec(): Int = prefs.getInt(KEY_CUSTOM_POLL_INTERVAL_SEC, 10)
    fun setCustomPollIntervalSec(seconds: Int) {
        prefs.edit().putInt(KEY_CUSTOM_POLL_INTERVAL_SEC, seconds.coerceIn(5, 120)).apply()
        refresh()
    }

    fun getCustomLastSyncStatus(): String = prefs.getString(KEY_CUSTOM_LAST_SYNC_STATUS, "Not connected") ?: "Not connected"
    fun getCustomLastSyncTimeMillis(): Long = prefs.getLong(KEY_CUSTOM_LAST_SYNC_TIME, 0L)
    fun updateCustomSyncStatus(status: String, timeMillis: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putString(KEY_CUSTOM_LAST_SYNC_STATUS, status.take(180))
            .putLong(KEY_CUSTOM_LAST_SYNC_TIME, timeMillis)
            .apply()
        refresh()
    }

    fun isCustomServerConfigured(): Boolean =
        getCustomServerUrl().isNotBlank() && hasCustomDeviceToken()

    fun hashLocalPassword(password: String): String {
        val salt = getOrCreateSalt()
        val spec = PBEKeySpec(password.toCharArray(), salt, 60_000, 256)
        val skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val derived = skf.generateSecret(spec).encoded
        return Base64.encodeToString(derived, Base64.NO_WRAP)
    }

    private fun getOrCreateSalt(): ByteArray {
        val existing = prefs.getString(KEY_LOCAL_SALT_B64, null)
        if (!existing.isNullOrEmpty()) {
            return Base64.decode(existing, Base64.NO_WRAP)
        }
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        prefs.edit().putString(KEY_LOCAL_SALT_B64, Base64.encodeToString(bytes, Base64.NO_WRAP)).apply()
        return bytes
    }

    fun exportAllAsMap(): Map<String, String> = buildMap {
        put("triggerWord", getTriggerWord())
        put("wipeEnabled", isWipeEnabled().toString())
        put("lockScreenMessage", getLockScreenMessage())
        put("ringtoneUri", getRingtoneUri())
        put("openCellIdApiKey", getOpenCellIdApiKey())
        put("useBeaconDb", isUseBeaconDb().toString())
        put("serverUrl", getServerUrl())
        put("serverUploadIntervalMinutes", getUploadIntervalMinutes().toString())
        put("serverLocationType", getBackgroundLocationType().encode().toString())
        put("serverLowBatteryUpload", isLowBatteryUploadEnabled().toString())
        put("serverCheckIntervalHours", getCheckIntervalHours().toString())
        put("serverNotifyAfterHours", getNotifyAfterHours().toString())
        put("serverPermissions", getServerPermissions().toString())
        put("themeMode", getThemeMode().value.toString())
        put("dynamicColors", isDynamicColorsEnabled().toString())
        put("ownerPhoneNumber", getOwnerPhoneNumber())
        put("stolenAlertMessage", getStolenAlertMessage())
        put("stolenVoiceEnabled", isStolenVoiceEnabled().toString())
        put("stolenVolumeLockEnabled", isStolenVolumeLockEnabled().toString())
        put("stolenAutoLockEnabled", isStolenAutoLockEnabled().toString())
        put("stolenTrackingIntervalSec", getStolenTrackingIntervalSec().toString())
        put("alwaysShowSplashOnLock", isAlwaysShowSplashOnLock().toString())
        put("customServerUrl", getCustomServerUrl())
        put("customDeviceId", getCustomDeviceId())
        put("customPollIntervalSec", getCustomPollIntervalSec().toString())
    }

    fun importFromMap(map: Map<String, String>) {
        val edit = prefs.edit()
        map["triggerWord"]?.let { if (it.isNotBlank()) edit.putString(KEY_TRIGGER_WORD, it.trim().lowercase()) }
        map["wipeEnabled"]?.toBooleanStrictOrNull()?.let { edit.putBoolean(KEY_WIPE_ENABLED, it) }
        map["lockScreenMessage"]?.let { edit.putString(KEY_LOCK_MESSAGE, it) }
        map["ringtoneUri"]?.let { edit.putString(KEY_RINGTONE_URI, it) }
        map["openCellIdApiKey"]?.let { edit.putString(KEY_OPENCELLID_KEY, it) }
        map["useBeaconDb"]?.toBooleanStrictOrNull()?.let { edit.putBoolean(KEY_USE_BEACONDB, it) }
        map["serverUrl"]?.let { if (it.isNotBlank()) edit.putString(KEY_SERVER_URL, it.trim().trimEnd('/')) }
        map["serverUploadIntervalMinutes"]?.toIntOrNull()?.let { edit.putInt(KEY_UPLOAD_INTERVAL_MIN, it) }
        map["serverLocationType"]?.toIntOrNull()?.let { edit.putInt(KEY_BG_LOCATION_TYPE, it) }
        map["serverLowBatteryUpload"]?.toBooleanStrictOrNull()?.let { edit.putBoolean(KEY_LOW_BAT_UPLOAD, it) }
        map["serverCheckIntervalHours"]?.toIntOrNull()?.let { edit.putInt(KEY_CHECK_INTERVAL_HOURS, it) }
        map["serverNotifyAfterHours"]?.toIntOrNull()?.let { edit.putInt(KEY_NOTIFY_AFTER_HOURS, it) }
        map["serverPermissions"]?.toLongOrNull()?.let { edit.putLong(KEY_SERVER_PERMISSIONS, it) }
        map["themeMode"]?.toIntOrNull()?.let { edit.putInt(KEY_THEME_MODE, it) }
        map["dynamicColors"]?.toBooleanStrictOrNull()?.let { edit.putBoolean(KEY_DYNAMIC_COLORS, it) }
        map["ownerPhoneNumber"]?.let { edit.putString(KEY_OWNER_PHONE, it.trim()) }
        map["stolenAlertMessage"]?.let { edit.putString(KEY_STOLEN_MESSAGE, it.trim()) }
        map["stolenVoiceEnabled"]?.toBooleanStrictOrNull()?.let { edit.putBoolean(KEY_STOLEN_VOICE, it) }
        map["stolenVolumeLockEnabled"]?.toBooleanStrictOrNull()?.let { edit.putBoolean(KEY_STOLEN_VOLUME_LOCK, it) }
        map["stolenAutoLockEnabled"]?.toBooleanStrictOrNull()?.let { edit.putBoolean(KEY_STOLEN_AUTO_LOCK, it) }
        map["stolenTrackingIntervalSec"]?.toIntOrNull()?.let { edit.putInt(KEY_STOLEN_INTERVAL_SEC, it.coerceIn(5, 300)) }
        map["alwaysShowSplashOnLock"]?.toBooleanStrictOrNull()?.let { edit.putBoolean(KEY_ALWAYS_SHOW_SPLASH, it) }
        map["customServerUrl"]?.let { edit.putString(KEY_CUSTOM_SERVER_URL, it.trim().trimEnd('/')) }
        map["customDeviceId"]?.let { if (it.isNotBlank()) edit.putString(KEY_CUSTOM_DEVICE_ID, it.trim()) }
        map["customPollIntervalSec"]?.toIntOrNull()?.let { edit.putInt(KEY_CUSTOM_POLL_INTERVAL_SEC, it.coerceIn(5, 120)) }
        edit.apply()
        refresh()
    }

    fun refresh() {
        _snapshot.value = readSnapshot()
    }

    private fun readSnapshot() = SettingsSnapshot(
        triggerWord = getTriggerWord(),
        wipeEnabled = isWipeEnabled(),
        hasWipePassword = !prefs.getString(KEY_WIPE_PASSWORD_HASH, null).isNullOrEmpty(),
        lockScreenMessage = getLockScreenMessage(),
        ringtoneUri = getRingtoneUri(),
        openCellIdApiKey = getOpenCellIdApiKey(),
        useBeaconDb = isUseBeaconDb(),
        serverUrl = getServerUrl(),
        serverUsername = getServerUsername(),
        serverFingerprint = prefs.getString(KEY_SERVER_FINGERPRINT, "") ?: "",
        serverConnected = serverAccountExists(),
        serverPermissions = getServerPermissions(),
        serverUploadIntervalMinutes = getUploadIntervalMinutes(),
        serverLocationType = getBackgroundLocationType(),
        serverLowBatteryUpload = isLowBatteryUploadEnabled(),
        serverCheckIntervalHours = getCheckIntervalHours(),
        serverNotifyAfterHours = getNotifyAfterHours(),
        serverLastConnectivityMillis = prefs.getLong(KEY_SERVER_LAST_CONNECTIVITY, 0L),
        serverPushUrl = prefs.getString(KEY_SERVER_PUSH_URL, "") ?: "",
        lastLocation = getLastLocation(),
        themeMode = getThemeMode(),
        dynamicColors = isDynamicColorsEnabled(),
        stolenModeActive = isStolenModeActive(),
        ownerPhoneNumber = getOwnerPhoneNumber(),
        stolenAlertMessage = getStolenAlertMessage(),
        hasStolenPassword = hasStolenPassword(),
        stolenVoiceEnabled = isStolenVoiceEnabled(),
        stolenVolumeLockEnabled = isStolenVolumeLockEnabled(),
        stolenAutoLockEnabled = isStolenAutoLockEnabled(),
        stolenTrackingIntervalSec = getStolenTrackingIntervalSec(),
        stolenLastUploadStatus = getStolenLastUploadStatus(),
        alwaysShowSplashOnLock = isAlwaysShowSplashOnLock(),
        stolenAudio1Path = getStolenAudio1Path(),
        stolenAudio1Name = getStolenAudio1Name(),
        stolenAudio2Path = getStolenAudio2Path(),
        stolenAudio2Name = getStolenAudio2Name(),
        customServerEnabled = isCustomServerEnabled(),
        customServerUrl = getCustomServerUrl(),
        customDeviceId = getCustomDeviceId(),
        customHasDeviceToken = hasCustomDeviceToken(),
        customPollIntervalSec = getCustomPollIntervalSec(),
        customLastSyncStatus = getCustomLastSyncStatus(),
        customLastSyncTimeMillis = getCustomLastSyncTimeMillis()
    )

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].code xor b[i].code)
        return diff == 0
    }

    companion object {
        private const val PREFS_NAME = "fmd_settings"
        private const val KEY_TRIGGER_WORD = "trigger_word"
        private const val KEY_WIPE_ENABLED = "wipe_enabled"
        private const val KEY_WIPE_PASSWORD_HASH = "wipe_password_hash"
        private const val KEY_LOCK_MESSAGE = "lock_screen_message"
        private const val KEY_RINGTONE_URI = "ringtone_uri"
        private const val KEY_OPENCELLID_KEY = "opencellid_api_key"
        private const val KEY_USE_BEACONDB = "use_beacondb"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_SERVER_USERNAME = "server_username"
        private const val KEY_SERVER_TOKEN = "server_token"
        private const val KEY_SERVER_FINGERPRINT = "server_fingerprint"
        private const val KEY_SERVER_PERMISSIONS = "server_permissions"
        private const val KEY_UPLOAD_INTERVAL_MIN = "upload_interval_min"
        private const val KEY_BG_LOCATION_TYPE = "bg_location_type"
        private const val KEY_LOW_BAT_UPLOAD = "low_bat_upload"
        private const val KEY_CHECK_INTERVAL_HOURS = "check_interval_hours"
        private const val KEY_NOTIFY_AFTER_HOURS = "notify_after_hours"
        private const val KEY_SERVER_LAST_CONNECTIVITY = "server_last_connectivity"
        private const val KEY_SERVER_PUSH_URL = "server_push_url"
        private const val KEY_LAST_LAT = "last_lat"
        private const val KEY_LAST_LON = "last_lon"
        private const val KEY_LAST_ACC = "last_acc"
        private const val KEY_LAST_ALT = "last_alt"
        private const val KEY_LAST_BEARING = "last_bearing"
        private const val KEY_LAST_SPEED = "last_speed"
        private const val KEY_LAST_PROVIDER = "last_provider"
        private const val KEY_LAST_TIME = "last_time"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DYNAMIC_COLORS = "dynamic_colors"
        private const val KEY_LOCAL_SALT_B64 = "local_password_salt_b64"
        private const val KEY_STOLEN_ACTIVE = "stolen_mode_active"
        private const val KEY_OWNER_PHONE = "owner_phone_number"
        private const val KEY_STOLEN_MESSAGE = "stolen_alert_message"
        private const val KEY_STOLEN_PASSWORD_HASH = "stolen_password_hash"
        private const val KEY_STOLEN_VOICE = "stolen_voice_enabled"
        private const val KEY_STOLEN_VOLUME_LOCK = "stolen_volume_lock_enabled"
        private const val KEY_STOLEN_AUTO_LOCK = "stolen_auto_lock_enabled"
        private const val KEY_STOLEN_INTERVAL_SEC = "stolen_tracking_interval_sec"
        private const val KEY_STOLEN_UPLOAD_STATUS = "stolen_last_upload_status"
        private const val KEY_ALWAYS_SHOW_SPLASH = "always_show_splash_on_lock"
        private const val KEY_STOLEN_AUDIO_1_PATH = "stolen_audio_1_path"
        private const val KEY_STOLEN_AUDIO_1_NAME = "stolen_audio_1_name"
        private const val KEY_STOLEN_AUDIO_2_PATH = "stolen_audio_2_path"
        private const val KEY_STOLEN_AUDIO_2_NAME = "stolen_audio_2_name"
        private const val KEY_CUSTOM_SERVER_ENABLED = "custom_server_enabled"
        private const val KEY_CUSTOM_SERVER_URL = "custom_server_url"
        private const val KEY_CUSTOM_DEVICE_ID = "custom_device_id"
        private const val KEY_CUSTOM_DEVICE_TOKEN = "custom_device_token"
        private const val KEY_CUSTOM_POLL_INTERVAL_SEC = "custom_poll_interval_sec"
        private const val KEY_CUSTOM_LAST_SYNC_STATUS = "custom_last_sync_status"
        private const val KEY_CUSTOM_LAST_SYNC_TIME = "custom_last_sync_time"

        @Volatile
        private var instance: SettingsRepository? = null

        fun getInstance(context: Context): SettingsRepository =
            instance ?: synchronized(this) {
                instance ?: SettingsRepository(context.applicationContext).also { instance = it }
            }
    }
}
