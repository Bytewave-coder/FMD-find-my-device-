package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.SettingsSnapshot

@Composable
fun GeneralSettingsScreen(
    state: SettingsSnapshot,
    onSave: (String, String, Boolean, String?, String) -> Unit
) {
    var triggerWord by remember(state.triggerWord) { mutableStateOf(state.triggerWord) }
    var lockMessage by remember(state.lockScreenMessage) { mutableStateOf(state.lockScreenMessage) }
    var wipeEnabled by remember(state.wipeEnabled) { mutableStateOf(state.wipeEnabled) }
    var newWipePw by remember { mutableStateOf("") }
    var ringtoneUri by remember(state.ringtoneUri) { mutableStateOf(state.ringtoneUri) }

    val ringtoneLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val picked: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            ringtoneUri = picked?.toString().orEmpty()
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Commands & Lock Screen", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = triggerWord,
                        onValueChange = { triggerWord = it },
                        label = { Text("Command trigger keyword") },
                        supportingText = { Text("Example: \"$triggerWord locate\"") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("trigger_word_input")
                    )
                    OutlinedTextField(
                        value = lockMessage,
                        onValueChange = { lockMessage = it },
                        label = { Text("Default lock screen message") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select alarm ringtone")
                            }
                            runCatching { ringtoneLauncher.launch(intent) }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.MusicNote, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (ringtoneUri.isBlank()) "Select alarm ringtone (Default)" else "Change alarm ringtone")
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Remote Wipe Guard", style = MaterialTheme.typography.titleMedium)
                    ToggleRow(
                        title = "Enable delete command",
                        subtitle = "Allows authorized factory reset via \"delete <password>\".",
                        checked = wipeEnabled,
                        onCheckedChange = { wipeEnabled = it }
                    )
                    OutlinedTextField(
                        value = newWipePw,
                        onValueChange = { newWipePw = it },
                        label = {
                            Text(if (state.hasWipePassword) "New wipe password (blank keeps current)" else "Wipe password")
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        supportingText = { Text("Wipe password is never included in exported backups.") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Button(
                onClick = {
                    onSave(triggerWord, lockMessage, wipeEnabled, newWipePw.ifBlank { null }, ringtoneUri)
                    newWipePw = ""
                },
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_general_settings_button")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Save General Settings")
            }
        }
    }
}
