package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.SettingsSnapshot
import com.example.stolen.DualAudioLoopPlayer
import com.example.ui.theme.AlertCrimson

@Composable
fun StolenConfigScreen(
    state: SettingsSnapshot,
    onSave: (
        ownerPhone: String,
        alertMessage: String,
        alwaysShowSplashOnLock: Boolean,
        newPassword: String?,
        voiceEnabled: Boolean,
        volumeLockEnabled: Boolean,
        autoLockEnabled: Boolean,
        intervalSec: Int
    ) -> Unit,
    onPickAudio1: (Uri) -> Unit,
    onPickAudio2: (Uri) -> Unit,
    onClearAudio1: () -> Unit,
    onClearAudio2: () -> Unit,
    onTestAlert: () -> Unit
) {
    val context = LocalContext.current
    var ownerPhone by remember(state.ownerPhoneNumber) { mutableStateOf(state.ownerPhoneNumber) }
    var alertMessage by remember(state.stolenAlertMessage) { mutableStateOf(state.stolenAlertMessage) }
    var alwaysShowSplash by remember(state.alwaysShowSplashOnLock) { mutableStateOf(state.alwaysShowSplashOnLock) }
    var newPassword by remember { mutableStateOf("") }
    var voiceEnabled by remember(state.stolenVoiceEnabled) { mutableStateOf(state.stolenVoiceEnabled) }
    var volumeLock by remember(state.stolenVolumeLockEnabled) { mutableStateOf(state.stolenVolumeLockEnabled) }
    var autoLock by remember(state.stolenAutoLockEnabled) { mutableStateOf(state.stolenAutoLockEnabled) }
    var intervalText by remember(state.stolenTrackingIntervalSec) {
        mutableStateOf(state.stolenTrackingIntervalSec.toString())
    }

    // Preview player state
    var playingSlotLabel by remember { mutableStateOf<String?>(null) }
    var playingMode by remember { mutableStateOf<String?>(null) } // "slot1", "slot2", "loop", or null

    val previewPlayer = remember(context) {
        DualAudioLoopPlayer(
            context = context,
            onTrackChanged = { slot, name ->
                playingSlotLabel = "Audio $slot: $name"
            },
            onFallbackRequired = {
                playingSlotLabel = null
                playingMode = null
            }
        )
    }

    DisposableEffect(previewPlayer) {
        onDispose { previewPlayer.stop() }
    }

    val audio1Picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            previewPlayer.stop()
            playingMode = null
            playingSlotLabel = null
            onPickAudio1(uri)
        }
    }

    val audio2Picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            previewPlayer.stop()
            playingMode = null
            playingSlotLabel = null
            onPickAudio2(uri)
        }
    }

    val hasAudio1 = state.stolenAudio1Path.isNotBlank()
    val hasAudio2 = state.stolenAudio2Path.isNotBlank()

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Always-On Lock Splash Message & Owner Contact
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Always-On Lock Splash Message", style = MaterialTheme.typography.titleMedium)
                    ToggleRow(
                        title = "Always show splash message when locked",
                        subtitle = "Displays your custom message prominently whenever the phone is locked by this protection app.",
                        checked = alwaysShowSplash,
                        onCheckedChange = { alwaysShowSplash = it }
                    )
                    OutlinedTextField(
                        value = alertMessage,
                        onValueChange = { alertMessage = it },
                        label = { Text("Lock splash message") },
                        placeholder = { Text("This phone is lost or stolen. Please call the owner to return it.") },
                        minLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stolen_message_input")
                    )
                    OutlinedTextField(
                        value = ownerPhone,
                        onValueChange = { ownerPhone = it },
                        label = { Text("Owner contact phone number") },
                        placeholder = { Text("+91 98765 43210") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("owner_phone_input")
                    )
                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = {
                            Text(
                                if (state.hasStolenPassword) "New recovery password (leave blank to keep)"
                                else "Set recovery password (required to stop alarm)"
                            )
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stolen_password_input")
                    )
                }
            }

            // Dual Alternating Audio Loop Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Repeat,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Dual Alternating Audio Loop (1 → 2 → 1 → 2)",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Text(
                        text = "Add two audio files. When locked by Stolen Mode, Audio 1 plays through first, then Audio 2 plays through, repeating continuously until disarmed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    AudioSlotCard(
                        slotNumber = 1,
                        fileName = state.stolenAudio1Name,
                        isSet = hasAudio1,
                        isPreviewing = playingMode == "slot1",
                        onPick = { audio1Picker.launch(arrayOf("audio/*")) },
                        onTogglePreview = {
                            if (playingMode == "slot1") {
                                previewPlayer.stop()
                                playingMode = null
                                playingSlotLabel = null
                            } else {
                                if (previewPlayer.startSingleSlotPreview(1)) {
                                    playingMode = "slot1"
                                }
                            }
                        },
                        onRemove = {
                            if (playingMode == "slot1" || playingMode == "loop") {
                                previewPlayer.stop()
                                playingMode = null
                                playingSlotLabel = null
                            }
                            onClearAudio1()
                        }
                    )

                    AudioSlotCard(
                        slotNumber = 2,
                        fileName = state.stolenAudio2Name,
                        isSet = hasAudio2,
                        isPreviewing = playingMode == "slot2",
                        onPick = { audio2Picker.launch(arrayOf("audio/*")) },
                        onTogglePreview = {
                            if (playingMode == "slot2") {
                                previewPlayer.stop()
                                playingMode = null
                                playingSlotLabel = null
                            } else {
                                if (previewPlayer.startSingleSlotPreview(2)) {
                                    playingMode = "slot2"
                                }
                            }
                        },
                        onRemove = {
                            if (playingMode == "slot2" || playingMode == "loop") {
                                previewPlayer.stop()
                                playingMode = null
                                playingSlotLabel = null
                            }
                            onClearAudio2()
                        }
                    )

                    if (playingSlotLabel != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MusicNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Playing: $playingSlotLabel",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            if (playingMode == "loop") {
                                previewPlayer.stop()
                                playingMode = null
                                playingSlotLabel = null
                            } else {
                                if (previewPlayer.startFromSettings()) {
                                    playingMode = "loop"
                                }
                            }
                        },
                        enabled = hasAudio1 || hasAudio2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("preview_dual_loop_button")
                    ) {
                        Icon(
                            imageVector = if (playingMode == "loop") Icons.Filled.Stop else Icons.Filled.PlayArrow,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when {
                                playingMode == "loop" -> "Stop Loop Preview"
                                hasAudio1 && hasAudio2 -> "Preview 1 → 2 Loop"
                                hasAudio1 -> "Preview Audio 1 Loop"
                                hasAudio2 -> "Preview Audio 2 Loop"
                                else -> "Add Audio to Preview Loop"
                            }
                        )
                    }
                    if (!hasAudio1 && !hasAudio2) {
                        Text(
                            text = "No custom audio selected — the default alarm ringtone will loop instead.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Alarm & Lockdown Behavior
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Alarm & Lockdown Behavior", style = MaterialTheme.typography.titleMedium)
                    ToggleRow(
                        title = "Lock device automatically",
                        subtitle = "Calls Device Admin lockNow() when Stolen Mode triggers.",
                        checked = autoLock,
                        onCheckedChange = { autoLock = it }
                    )
                    ToggleRow(
                        title = "Lock volume at maximum",
                        subtitle = "Continuously forces alarm & media volume to 100%.",
                        checked = volumeLock,
                        onCheckedChange = { volumeLock = it }
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ToggleRow(
                            title = "Spoken \"phone is stolen\" alert",
                            subtitle = "Uses Text-to-Speech in public repeating your contact number.",
                            checked = voiceEnabled,
                            onCheckedChange = { voiceEnabled = it }
                        )
                        Text(
                            text = "Tip: Turn off Voice Alert if your custom audio files already contain spoken warnings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    OutlinedTextField(
                        value = intervalText,
                        onValueChange = { intervalText = it.filter(Char::isDigit) },
                        label = { Text("Live GPS upload interval (seconds)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        supportingText = { Text("Between 5 and 300 seconds while Stolen Mode is active.") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Button(
                onClick = {
                    previewPlayer.stop()
                    playingMode = null
                    playingSlotLabel = null
                    onSave(
                        ownerPhone,
                        alertMessage,
                        alwaysShowSplash,
                        newPassword.ifBlank { null },
                        voiceEnabled,
                        volumeLock,
                        autoLock,
                        intervalText.toIntOrNull() ?: 20
                    )
                    newPassword = ""
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_stolen_config_button")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Save Stolen Mode Settings")
            }

            OutlinedButton(
                onClick = {
                    previewPlayer.stop()
                    playingMode = null
                    playingSlotLabel = null
                    onSave(
                        ownerPhone,
                        alertMessage,
                        alwaysShowSplash,
                        newPassword.ifBlank { null },
                        voiceEnabled,
                        volumeLock,
                        autoLock,
                        intervalText.toIntOrNull() ?: 20
                    )
                    newPassword = ""
                    onTestAlert()
                },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("test_stolen_alert_button")
            ) {
                Icon(Icons.Filled.Warning, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Save & Test Alert Screen")
            }
        }
    }
}

@Composable
private fun AudioSlotCard(
    slotNumber: Int,
    fileName: String,
    isSet: Boolean,
    isPreviewing: Boolean,
    onPick: () -> Unit,
    onTogglePreview: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.AudioFile,
                        contentDescription = null,
                        tint = if (isSet) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Audio $slotNumber",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isSet) fileName.ifBlank { "Custom audio saved" } else "Not selected",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (isSet) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onTogglePreview,
                            modifier = Modifier.testTag("preview_audio_${slotNumber}_button")
                        ) {
                            Icon(
                                imageVector = if (isPreviewing) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                contentDescription = if (isPreviewing) "Stop Audio $slotNumber preview" else "Preview Audio $slotNumber"
                            )
                        }
                        IconButton(
                            onClick = onRemove,
                            modifier = Modifier.testTag("remove_audio_${slotNumber}_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "Remove Audio $slotNumber",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = onPick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("pick_audio_${slotNumber}_button")
            ) {
                Icon(Icons.Filled.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (isSet) "Replace Audio $slotNumber" else "Choose Audio $slotNumber")
            }
        }
    }
}

@Composable
internal fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
