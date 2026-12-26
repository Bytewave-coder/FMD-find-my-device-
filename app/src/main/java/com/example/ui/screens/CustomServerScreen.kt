package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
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
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.SettingsSnapshot
import com.example.permissions.FmdAppPermission
import com.example.services.FmdScreenshotService
import com.example.ui.theme.AlertAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CustomServerScreen(
    state: SettingsSnapshot,
    isBusy: Boolean,
    statusText: String?,
    onSave: (
        serverUrl: String,
        deviceId: String,
        newDeviceToken: String?,
        pollIntervalSec: Int,
        enabled: Boolean
    ) -> Unit,
    onTestConnection: (String) -> Unit,
    onPollNow: () -> Unit,
    onRequestCameraPermission: () -> Unit
) {
    val context = LocalContext.current
    var serverUrl by remember(state.customServerUrl) { mutableStateOf(state.customServerUrl) }
    var deviceId by remember(state.customDeviceId) { mutableStateOf(state.customDeviceId) }
    var tokenInput by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }
    var intervalText by remember(state.customPollIntervalSec) {
        mutableStateOf(state.customPollIntervalSec.toString())
    }
    var enabled by remember(state.customServerEnabled) { mutableStateOf(state.customServerEnabled) }

    val cameraOk = FmdAppPermission.CAMERA.isGranted(context)
    val adminOk = FmdAppPermission.DEVICE_ADMIN.isGranted(context)
    val screenshotOk = FmdScreenshotService.isAvailable()

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live Connection Status Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Dashboard,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Self-Hosted Command Dashboard", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Connect directly to your own HTML/CSS/JS dashboard (included in the project's web-dashboard/ folder) instead of an external FMD Server.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Status: ${state.customLastSyncStatus}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (state.customLastSyncTimeMillis > 0L) {
                                val ts = remember(state.customLastSyncTimeMillis) {
                                    SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault())
                                        .format(Date(state.customLastSyncTimeMillis))
                                }
                                Text(
                                    text = "Last check: $ts",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!statusText.isNullOrBlank()) {
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // Server Pairing Form
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Connection & Pairing", style = MaterialTheme.typography.titleMedium)
                    ToggleRow(
                        title = "Enable live dashboard listener",
                        subtitle = "Runs a persistent low-priority foreground connection to execute lock, Pitbull, locate, camera, and screenshot commands automatically.",
                        checked = enabled,
                        onCheckedChange = { enabled = it }
                    )
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = { Text("Dashboard Server URL") },
                        placeholder = { Text("https://my-fmd.example.com") },
                        supportingText = { Text("Use https:// when hosted online (http://10.0.2.2:3000 for emulator).") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("custom_server_url_input")
                    )
                    OutlinedTextField(
                        value = deviceId,
                        onValueChange = { deviceId = it },
                        label = { Text("Device ID") },
                        placeholder = { Text("my-phone") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("custom_device_id_input")
                    )
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = {
                            Text(
                                if (state.customHasDeviceToken) "New Pairing Token (leave blank to keep saved)"
                                else "Device Pairing Token (from dashboard)"
                            )
                        },
                        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showToken = !showToken }) {
                                Icon(
                                    imageVector = if (showToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showToken) "Hide token" else "Show token"
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("custom_device_token_input")
                    )
                    OutlinedTextField(
                        value = intervalText,
                        onValueChange = { intervalText = it.filter(Char::isDigit) },
                        label = { Text("Command check interval (seconds)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        supportingText = { Text("Between 5 and 120 seconds.") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("custom_poll_interval_input")
                    )
                }
            }

            Button(
                onClick = {
                    onSave(
                        serverUrl,
                        deviceId,
                        tokenInput.ifBlank { null },
                        intervalText.toIntOrNull() ?: 10,
                        enabled
                    )
                    tokenInput = ""
                },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_custom_server_button")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Save & Apply Connection")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onTestConnection(serverUrl) },
                    enabled = !isBusy && serverUrl.isNotBlank(),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("test_custom_server_button")
                ) {
                    Icon(Icons.Filled.WifiTethering, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Test URL")
                }
                OutlinedButton(
                    onClick = onPollNow,
                    enabled = !isBusy && state.customHasDeviceToken && state.customServerUrl.isNotBlank(),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("poll_custom_server_button")
                ) {
                    Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Poll Now")
                }
            }

            // Capabilities for Pitbull, Camera, Lock & Screenshot
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Remote Command Readiness", style = MaterialTheme.typography.titleMedium)
                    CapabilityRow("Auto-lock (Device Admin)", adminOk)
                    CapabilityRow("Camera photos (Camera2)", cameraOk)
                    CapabilityRow("Silent screenshots (Accessibility Helper)", screenshotOk)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!cameraOk) {
                            OutlinedButton(
                                onClick = onRequestCameraPermission,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("grant_camera_button")
                            ) {
                                Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Grant Camera")
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                }
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("open_screenshot_accessibility_button")
                        ) {
                            Icon(Icons.Filled.Screenshot, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (screenshotOk) "Helper Active" else "Screenshot Helper")
                        }
                    }
                    Text(
                        text = "Tip: Run \"pitbull\" from your website dashboard to send live location, snap a camera photo, attempt a screenshot (when the optional helper is turned on), and return battery stats in one click.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CapabilityRow(label: String, granted: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
            contentDescription = null,
            tint = if (granted) MaterialTheme.colorScheme.primary else AlertAmber,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (granted) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
