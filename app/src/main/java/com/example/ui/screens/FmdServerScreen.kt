package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.BackgroundLocationType
import com.example.data.SettingsSnapshot

@Composable
fun FmdServerScreen(
    state: SettingsSnapshot,
    isBusy: Boolean,
    statusText: String?,
    onCheckConnection: (String) -> Unit,
    onLogin: (String, String, String) -> Unit,
    onRegister: (String, String, String, String) -> Unit,
    onLogout: () -> Unit,
    onDeleteAccount: () -> Unit,
    onSaveSync: (String, Int, BackgroundLocationType, Boolean, Int, Int) -> Unit
) {
    val context = LocalContext.current
    var serverUrl by remember(state.serverUrl) { mutableStateOf(state.serverUrl) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var regToken by remember { mutableStateOf("") }
    var authTab by remember { mutableIntStateOf(0) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    var uploadMinutes by remember(state.serverUploadIntervalMinutes) {
        mutableStateOf(state.serverUploadIntervalMinutes.toString())
    }
    var locFused by remember(state.serverLocationType) { mutableStateOf(state.serverLocationType.fused) }
    var locGps by remember(state.serverLocationType) { mutableStateOf(state.serverLocationType.gps) }
    var locCell by remember(state.serverLocationType) { mutableStateOf(state.serverLocationType.cell) }
    var lowBattery by remember(state.serverLowBatteryUpload) { mutableStateOf(state.serverLowBatteryUpload) }
    var checkHours by remember(state.serverCheckIntervalHours) {
        mutableStateOf(state.serverCheckIntervalHours.toString())
    }
    var notifyHours by remember(state.serverNotifyAfterHours) {
        mutableStateOf(state.serverNotifyAfterHours.toString())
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
            if (statusText != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (!state.serverConnected) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Cloud, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Connect to FMD Server Site", style = MaterialTheme.typography.titleMedium)
                        }
                        OutlinedTextField(
                            value = serverUrl,
                            onValueChange = { serverUrl = it },
                            label = { Text("Server URL") },
                            placeholder = { Text("https://server.fmd-foss.org") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("server_url_input")
                        )
                        OutlinedButton(
                            onClick = { onCheckConnection(serverUrl) },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Test connection")
                        }
                        TabRow(selectedTabIndex = authTab) {
                            Tab(selected = authTab == 0, onClick = { authTab = 0 }, text = { Text("Log in") })
                            Tab(selected = authTab == 1, onClick = { authTab = 1 }, text = { Text("Register") })
                        }
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Username") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (authTab == 1) {
                            OutlinedTextField(
                                value = regToken,
                                onValueChange = { regToken = it },
                                label = { Text("Registration token (optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Button(
                            onClick = {
                                if (authTab == 0) onLogin(serverUrl, username, password)
                                else onRegister(serverUrl, username, password, regToken)
                            },
                            enabled = !isBusy && username.isNotBlank() && password.isNotBlank(),
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) {
                            if (isBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            else Text(if (authTab == 0) "Sign in" else "Create account")
                        }
                    }
                }
            } else {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Connected Account", style = MaterialTheme.typography.titleMedium)
                        }
                        Text("Server: ${state.serverUrl}", style = MaterialTheme.typography.bodyMedium)
                        Text("Username: ${state.serverUsername}", style = MaterialTheme.typography.bodyMedium)
                        Text("Fingerprint: ${state.serverFingerprint}", style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(state.serverUrl))) }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Open Site")
                            }
                            OutlinedButton(
                                onClick = { onCheckConnection(state.serverUrl) },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f)
                            ) { Text("Ping") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = onLogout, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Log out")
                            }
                            OutlinedButton(
                                onClick = { showDeleteConfirm = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Delete")
                            }
                        }
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Background Location Sync", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = uploadMinutes,
                        onValueChange = { uploadMinutes = it.filter(Char::isDigit) },
                        label = { Text("Upload interval (minutes, 0 = manual only)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Location sources", style = MaterialTheme.typography.labelLarge)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = locFused, onCheckedChange = { locFused = it })
                        Text("Fused")
                        Spacer(Modifier.width(12.dp))
                        Checkbox(checked = locGps, onCheckedChange = { locGps = it })
                        Text("GPS")
                        Spacer(Modifier.width(12.dp))
                        Checkbox(checked = locCell, onCheckedChange = { locCell = it })
                        Text("Cell")
                    }
                    ToggleRow(
                        title = "Upload on low battery",
                        subtitle = "Send a final location fix when battery drops low.",
                        checked = lowBattery,
                        onCheckedChange = { lowBattery = it }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = checkHours,
                            onValueChange = { checkHours = it.filter(Char::isDigit) },
                            label = { Text("Ping (hrs)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = notifyHours,
                            onValueChange = { notifyHours = it.filter(Char::isDigit) },
                            label = { Text("Alert after (hrs)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Button(
                        onClick = {
                            onSaveSync(
                                serverUrl,
                                uploadMinutes.toIntOrNull() ?: 60,
                                BackgroundLocationType(locFused, locGps, locCell),
                                lowBattery,
                                checkHours.toIntOrNull() ?: 0,
                                notifyHours.toIntOrNull() ?: 24
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Save Sync Settings") }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete FMD Server account?") },
            text = { Text("This deletes your account and uploaded data on the server.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete account") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}
