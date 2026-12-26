package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.commands.CommandHandler
import com.example.data.AccessRepository
import com.example.data.AppThemeMode
import com.example.data.BackgroundLocationType
import com.example.data.LogRepository
import com.example.data.SettingsImportExporter
import com.example.data.SettingsRepository
import com.example.data.SettingsSnapshot
import com.example.database.NotificationPassword
import com.example.database.PhoneNumber
import com.example.database.SmsPassword
import com.example.net.CustomServerRepository
import com.example.net.FmdServerRepository
import com.example.services.CustomServerSyncService
import com.example.stolen.DualAudioLoopPlayer
import com.example.stolen.StolenModeManager
import com.example.transports.InAppTransport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    val settings = SettingsRepository.getInstance(appContext)
    val accessRepo = AccessRepository.getInstance(appContext)
    val logRepo = LogRepository.getInstance(appContext)
    private val serverRepo = FmdServerRepository(appContext)
    private val exporter = SettingsImportExporter(appContext)

    val settingsState: StateFlow<SettingsSnapshot> = settings.snapshot
    val logsState = logRepo.logs
    val phoneNumbers = accessRepo.observePhoneNumbers()
    val smsPasswords = accessRepo.observeSmsPasswords()
    val notifPasswords = accessRepo.observeNotificationPasswords()
    val tempNumbers = accessRepo.observeActiveTempNumbers()

    private val _lastCommandOutput = MutableStateFlow<String?>(null)
    val lastCommandOutput: StateFlow<String?> = _lastCommandOutput.asStateFlow()

    private val _commandRunning = MutableStateFlow(false)
    val commandRunning: StateFlow<Boolean> = _commandRunning.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _serverBusy = MutableStateFlow(false)
    val serverBusy: StateFlow<Boolean> = _serverBusy.asStateFlow()

    private val _serverResult = MutableStateFlow<String?>(null)
    val serverResult: StateFlow<String?> = _serverResult.asStateFlow()

    private val _customServerBusy = MutableStateFlow(false)
    val customServerBusy: StateFlow<Boolean> = _customServerBusy.asStateFlow()

    private val _customServerResult = MutableStateFlow<String?>(null)
    val customServerResult: StateFlow<String?> = _customServerResult.asStateFlow()

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun clearCommandOutput() {
        _lastCommandOutput.value = null
    }

    fun executeInAppCommand(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            _commandRunning.value = true
            val replies = mutableListOf<String>()
            val transport = InAppTransport { msg -> replies.add(msg) }
            val result = CommandHandler(transport, showUsageNotification = true).execute(appContext, trimmed)
            _lastCommandOutput.value = if (replies.isNotEmpty()) {
                replies.joinToString("\n\n---\n\n")
            } else {
                result
            }
            _commandRunning.value = false
        }
    }

    fun activateStolenMode(reason: String = "Protect dashboard") {
        StolenModeManager.activate(appContext, reason)
        viewModelScope.launch {
            val status = StolenModeManager.captureAndSyncLocation(appContext)
            _statusMessage.value = "Stolen Mode active • $status"
        }
    }

    fun syncLocationNow() {
        viewModelScope.launch {
            _statusMessage.value = "Acquiring GPS fix..."
            val status = StolenModeManager.captureAndSyncLocation(appContext)
            _statusMessage.value = status
        }
    }

    // Stolen Mode Settings
    fun saveStolenConfig(
        ownerPhone: String,
        alertMessage: String,
        alwaysShowSplashOnLock: Boolean,
        newPassword: String?,
        voiceEnabled: Boolean,
        volumeLockEnabled: Boolean,
        autoLockEnabled: Boolean,
        intervalSec: Int
    ) {
        settings.setOwnerPhoneNumber(ownerPhone)
        settings.setStolenAlertMessage(alertMessage)
        settings.setAlwaysShowSplashOnLock(alwaysShowSplashOnLock)
        if (alwaysShowSplashOnLock && alertMessage.isNotBlank()) {
            settings.setLockScreenMessage(alertMessage.trim())
        }
        if (!newPassword.isNullOrBlank()) {
            settings.setStolenPassword(newPassword)
        }
        settings.setStolenVoiceEnabled(voiceEnabled)
        settings.setStolenVolumeLockEnabled(volumeLockEnabled)
        settings.setStolenAutoLockEnabled(autoLockEnabled)
        settings.setStolenTrackingIntervalSec(intervalSec)
        _statusMessage.value = "Stolen Mode settings saved."
    }

    fun importStolenAudio(slot: Int, uri: Uri) {
        viewModelScope.launch {
            val res = DualAudioLoopPlayer.importAudioToPrivateStorage(appContext, slot, uri)
            res.fold(
                onSuccess = { meta ->
                    if (slot == 1) {
                        settings.setStolenAudio1(meta.path, meta.displayName)
                    } else {
                        settings.setStolenAudio2(meta.path, meta.displayName)
                    }
                    _statusMessage.value = "Audio $slot saved: ${meta.displayName}"
                },
                onFailure = { err ->
                    _statusMessage.value = "Could not load Audio $slot: ${err.message}"
                }
            )
        }
    }

    fun clearStolenAudio(slot: Int) {
        if (slot == 1) {
            DualAudioLoopPlayer.deleteSlotFile(settings.getStolenAudio1Path())
            settings.setStolenAudio1("", "")
        } else {
            DualAudioLoopPlayer.deleteSlotFile(settings.getStolenAudio2Path())
            settings.setStolenAudio2("", "")
        }
        _statusMessage.value = "Audio $slot removed."
    }

    // General Settings
    fun saveGeneralSettings(
        triggerWord: String,
        lockMessage: String,
        wipeEnabled: Boolean,
        newWipePassword: String?,
        ringtoneUri: String
    ) {
        settings.setTriggerWord(triggerWord)
        settings.setLockScreenMessage(lockMessage)
        settings.setWipeEnabled(wipeEnabled)
        if (!newWipePassword.isNullOrBlank()) {
            settings.setWipePassword(newWipePassword)
        }
        settings.setRingtoneUri(ringtoneUri)
        _statusMessage.value = "General settings saved."
    }

    fun saveCellSettings(openCellIdKey: String, useBeaconDb: Boolean) {
        settings.setOpenCellIdApiKey(openCellIdKey)
        settings.setUseBeaconDb(useBeaconDb)
        _statusMessage.value = "Cell location settings saved."
    }

    fun setThemeMode(mode: AppThemeMode) = settings.setThemeMode(mode)
    fun setDynamicColors(enabled: Boolean) = settings.setDynamicColorsEnabled(enabled)

    // FMD Server
    fun checkServerConnection(url: String) {
        viewModelScope.launch {
            _serverBusy.value = true
            val res = serverRepo.checkConnection(url)
            _serverResult.value = res.fold(
                onSuccess = { "Connected • Server version: $it" },
                onFailure = { "Connection failed: ${it.message}" }
            )
            _serverBusy.value = false
        }
    }

    fun loginServer(url: String, username: String, password: String) {
        viewModelScope.launch {
            _serverBusy.value = true
            val res = serverRepo.login(url, username, password)
            _serverResult.value = res.fold(
                onSuccess = { "Signed in! Key fingerprint: $it" },
                onFailure = { it.message ?: "Login failed" }
            )
            _serverBusy.value = false
        }
    }

    fun registerServer(url: String, username: String, password: String, token: String) {
        viewModelScope.launch {
            _serverBusy.value = true
            val res = serverRepo.register(url, username, password, token)
            _serverResult.value = res.fold(
                onSuccess = { "Account registered! Fingerprint: $it" },
                onFailure = { it.message ?: "Registration failed" }
            )
            _serverBusy.value = false
        }
    }

    fun logoutServer() {
        viewModelScope.launch {
            _serverBusy.value = true
            serverRepo.logout()
            _serverResult.value = "Logged out from FMD Server."
            _serverBusy.value = false
        }
    }

    fun deleteServerAccount() {
        viewModelScope.launch {
            _serverBusy.value = true
            val res = serverRepo.deleteAccount()
            _serverResult.value = res.fold(
                onSuccess = { "Account deleted from server." },
                onFailure = { "Delete failed: ${it.message}" }
            )
            _serverBusy.value = false
        }
    }

    fun updateServerSyncSettings(
        serverUrl: String,
        uploadMinutes: Int,
        locType: BackgroundLocationType,
        lowBattery: Boolean,
        checkHours: Int,
        notifyHours: Int
    ) {
        settings.setServerUrl(serverUrl)
        settings.setUploadIntervalMinutes(uploadMinutes)
        settings.setBackgroundLocationType(locType)
        settings.setLowBatteryUploadEnabled(lowBattery)
        settings.setCheckIntervalHours(checkHours)
        settings.setNotifyAfterHours(notifyHours)
        _statusMessage.value = "FMD Server sync preferences updated."
    }

    // Custom Self-Hosted Command Server
    fun saveCustomServerConfig(
        serverUrl: String,
        deviceId: String,
        newDeviceToken: String?,
        pollIntervalSec: Int,
        enabled: Boolean
    ) {
        settings.setCustomServerUrl(serverUrl)
        settings.setCustomDeviceId(deviceId)
        if (!newDeviceToken.isNullOrBlank()) {
            settings.setCustomDeviceToken(newDeviceToken)
        }
        settings.setCustomPollIntervalSec(pollIntervalSec)
        settings.setCustomServerEnabled(enabled)
        if (enabled && settings.isCustomServerConfigured()) {
            CustomServerSyncService.start(appContext)
            _statusMessage.value = "Custom dashboard listener started."
            _customServerResult.value = "Listener active • Checking every ${settings.getCustomPollIntervalSec()}s"
        } else {
            CustomServerSyncService.stop(appContext)
            _statusMessage.value = if (enabled) {
                "Saved. Enter both Server URL and Pairing Token to start listener."
            } else {
                "Custom dashboard settings saved (listener paused)."
            }
            _customServerResult.value = if (enabled) "Waiting for URL and pairing token" else "Listener stopped"
        }
    }

    fun testCustomServerConnection(serverUrl: String) {
        viewModelScope.launch {
            _customServerBusy.value = true
            val res = CustomServerRepository(appContext).testConnection(serverUrl)
            _customServerResult.value = res.fold(
                onSuccess = { "Connected to $it" },
                onFailure = { "Connection failed: ${it.message}" }
            )
            _customServerBusy.value = false
        }
    }

    fun pollCustomServerNow() {
        viewModelScope.launch {
            _customServerBusy.value = true
            val msg = CustomServerSyncService.pollOnceNow(appContext)
            _customServerResult.value = msg
            _statusMessage.value = msg
            _customServerBusy.value = false
        }
    }

    // Access Control CRUD
    fun addPhoneNumber(name: String, number: String) {
        viewModelScope.launch { accessRepo.addPhoneNumber(name, number) }
    }

    fun updatePhoneNumber(item: PhoneNumber) {
        viewModelScope.launch { accessRepo.updatePhoneNumber(item) }
    }

    fun deletePhoneNumber(item: PhoneNumber) {
        viewModelScope.launch { accessRepo.deletePhoneNumber(item) }
    }

    fun addSmsPassword(label: String, password: String) {
        viewModelScope.launch { accessRepo.addSmsPassword(label, password) }
    }

    fun updateSmsPassword(item: SmsPassword) {
        viewModelScope.launch { accessRepo.updateSmsPassword(item) }
    }

    fun deleteSmsPassword(item: SmsPassword) {
        viewModelScope.launch { accessRepo.deleteSmsPassword(item) }
    }

    fun addNotifPassword(label: String, password: String) {
        viewModelScope.launch { accessRepo.addNotificationPassword(label, password) }
    }

    fun updateNotifPassword(item: NotificationPassword) {
        viewModelScope.launch { accessRepo.updateNotificationPassword(item) }
    }

    fun deleteNotifPassword(item: NotificationPassword) {
        viewModelScope.launch { accessRepo.deleteNotificationPassword(item) }
    }

    fun updateServerPermissions(mask: Long) = settings.setServerPermissions(mask)

    // Backup
    fun exportSettings(uri: Uri, password: String?) {
        viewModelScope.launch {
            val res = exporter.exportToUri(uri, password)
            _statusMessage.value = res.fold(
                onSuccess = { "Settings exported successfully." },
                onFailure = { "Export failed: ${it.message}" }
            )
        }
    }

    fun importSettings(uri: Uri, password: String?) {
        viewModelScope.launch {
            val res = exporter.importFromUri(uri, password)
            _statusMessage.value = res.fold(
                onSuccess = { "Imported $it settings successfully." },
                onFailure = { "Import failed: ${it.message}" }
            )
        }
    }

    suspend fun isBackupEncrypted(uri: Uri): Boolean = exporter.isBackupEncrypted(uri)
}
