package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.SettingsSnapshot
import com.example.permissions.FmdAppPermission
import com.example.stolen.StolenModeManager
import com.example.ui.theme.AlertAmber
import com.example.ui.theme.AlertCrimson
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProtectScreen(
    state: SettingsSnapshot,
    onActivateStolenMode: () -> Unit,
    onSyncLocationNow: () -> Unit,
    onOpenStolenConfig: () -> Unit,
    onOpenCustomServer: () -> Unit,
    onOpenServerConfig: () -> Unit,
    onOpenWarnings: () -> Unit,
    onRequestLocation: () -> Unit
) {
    val context = LocalContext.current
    var showConfirmArm by remember { mutableStateOf(false) }

    val checks = remember(state) {
        listOf(
            "Owner contact phone set" to state.ownerPhoneNumber.isNotBlank(),
            "Recovery unlock password set" to state.hasStolenPassword,
            "Device Admin (auto-lock)" to FmdAppPermission.DEVICE_ADMIN.isGranted(context),
            "Location permission (GPS)" to FmdAppPermission.LOCATION.isGranted(context),
            "DND access (loud siren)" to FmdAppPermission.DND_ACCESS.isGranted(context),
            "Command Dashboard / Server connected" to (
                (state.customServerUrl.isNotBlank() && state.customHasDeviceToken) || state.serverConnected
            )
        )
    }
    val passedCount = checks.count { it.second }
    val readiness = passedCount.toFloat() / checks.size.toFloat()

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Banner with custom generated radar artwork
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Box(modifier = Modifier.fillMaxWidth().height(186.dp)) {
                        Image(
                            painter = painterResource(R.drawable.fmd_hero_radar_1798259969487),
                            contentDescription = "Anti-theft protection radar banner",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Black.copy(alpha = 0.15f),
                                            Color.Black.copy(alpha = 0.72f)
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (state.stolenModeActive) AlertCrimson else Color.White.copy(alpha = 0.2f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (state.stolenModeActive) Icons.Filled.Warning else Icons.Filled.Shield,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (state.stolenModeActive) "STOLEN MODE ACTIVE" else "PROTECTION READY $passedCount/${checks.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Anti-Theft Shield",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = "Trigger command: \"${state.triggerWord} stolen\"",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFFD6F9D1)
                                )
                            }
                        }
                    }
                }
            }

            // Primary Panic / Stolen Mode CTA
            item {
                Button(
                    onClick = {
                        if (state.stolenModeActive) {
                            StolenModeManager.launchAlertScreen(context)
                        } else {
                            showConfirmArm = true
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.stolenModeActive) AlertCrimson else MaterialTheme.colorScheme.error,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("activate_stolen_mode_button")
                ) {
                    Icon(
                        imageVector = if (state.stolenModeActive) Icons.Filled.Warning else Icons.Filled.Lock,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (state.stolenModeActive) {
                            "Open Active Stolen Alert Screen"
                        } else {
                            "Activate Stolen / Lost Mode"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Owner Contact Splash Preview
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenStolenConfig() }
                        .testTag("owner_splash_card"),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.Call,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Owner Recovery Splash",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = "Configure stolen mode",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = if (state.ownerPhoneNumber.isNotBlank()) {
                                "Owner phone: ${state.ownerPhoneNumber}"
                            } else {
                                "Tap to add your contact phone number & recovery password"
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (state.ownerPhoneNumber.isNotBlank()) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                AlertAmber
                            }
                        )
                        Text(
                            text = state.stolenAlertMessage.ifBlank { state.lockScreenMessage },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val audioCount = (if (state.stolenAudio1Path.isNotBlank()) 1 else 0) +
                            (if (state.stolenAudio2Path.isNotBlank()) 1 else 0)
                        val audioChipText = when (audioCount) {
                            2 -> "2/2 Audio Loop"
                            1 -> "1/2 Audio Loop"
                            else -> "Default Siren"
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (state.alwaysShowSplashOnLock) {
                                MiniFeatureChip(
                                    icon = Icons.Filled.Message,
                                    text = "Always-on Splash"
                                )
                            }
                            MiniFeatureChip(
                                icon = Icons.Filled.Repeat,
                                text = audioChipText
                            )
                            MiniFeatureChip(
                                icon = Icons.Filled.VolumeUp,
                                text = if (state.stolenVoiceEnabled) "Voice Alert ON" else "Voice Alert OFF"
                            )
                            MiniFeatureChip(
                                icon = Icons.Filled.Lock,
                                text = if (state.stolenVolumeLockEnabled) "Vol Lock ON" else "Vol Lock OFF"
                            )
                        }
                    }
                }
            }

            // Live Location & Site Sync Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Cloud,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Live Location & Connected Site",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        val customReady = state.customServerUrl.isNotBlank() && state.customHasDeviceToken
                        Text(
                            text = when {
                                customReady -> "Custom Dashboard: ${state.customServerUrl} (${state.customLastSyncStatus})"
                                state.serverConnected -> "FMD Server: ${state.serverUrl} (${state.serverUsername})"
                                else -> "Not connected yet • Link your self-hosted HTML dashboard or FMD Server."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (state.lastLocation != null) {
                            val formattedTime = remember(state.lastLocation.timestampMillis) {
                                SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault())
                                    .format(Date(state.lastLocation.timestampMillis))
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        "Last GPS Fix ($formattedTime)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        "%.6f, %.6f  (±%.0fm • %s)".format(
                                            state.lastLocation.lat,
                                            state.lastLocation.lon,
                                            state.lastLocation.accuracy,
                                            state.lastLocation.provider
                                        ),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Text(
                                        "Sync status: ${state.stolenLastUploadStatus}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            Text(
                                "No location fix recorded yet. Tap Sync GPS to test.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (FmdAppPermission.LOCATION.isGranted(context)) {
                                        onSyncLocationNow()
                                    } else {
                                        onRequestLocation()
                                    }
                                },
                                modifier = Modifier.weight(1f).testTag("sync_gps_button")
                            ) {
                                Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sync GPS")
                            }
                            OutlinedButton(
                                onClick = {
                                    when {
                                        state.customServerUrl.isNotBlank() && state.customHasDeviceToken -> {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(state.customServerUrl))
                                                )
                                            }
                                        }
                                        state.serverConnected -> {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(state.serverUrl))
                                                )
                                            }
                                        }
                                        else -> onOpenCustomServer()
                                    }
                                },
                                modifier = Modifier.weight(1f).testTag("open_server_site_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if ((state.customServerUrl.isNotBlank() && state.customHasDeviceToken) || state.serverConnected)
                                        "Open Site"
                                    else
                                        "Connect"
                                )
                            }
                        }
                    }
                }
            }

            // Readiness Checklist
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Protection Readiness", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "$passedCount / ${checks.size}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { readiness },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                        )
                        checks.forEach { (label, ok) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = if (ok) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (ok) MaterialTheme.colorScheme.primary else AlertAmber,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TextButton(
                            onClick = onOpenWarnings,
                            modifier = Modifier.align(Alignment.End).testTag("fix_missing_permissions_button")
                        ) {
                            Text("Fix missing permissions")
                        }
                    }
                }
            }

            // Honest Android OS Security Capabilities Card
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            Icons.Filled.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "Android OS Security Boundaries",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                "• Auto-lock, max locked siren, spoken \"phone is stolen\" alert, owner contact splash, password-protected disarm, and reboot relaunch work directly.\n" +
                                    "• Standard non-rooted Android does not allow apps to block the physical power-off button or take silent background screenshots without system consent.\n" +
                                    "• Automatic GPS toggling uses WRITE_SECURE_SETTINGS (grantable via ADB).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }
        }
    }

    if (showConfirmArm) {
        AlertDialog(
            onDismissRequest = { showConfirmArm = false },
            icon = { Icon(Icons.Filled.Warning, contentDescription = null, tint = AlertCrimson) },
            title = { Text("Activate Stolen Mode?") },
            text = {
                val pwNote = if (state.hasStolenPassword) {
                    "Your recovery password will be required to stop the siren and close the alert."
                } else {
                    "Tip: Set a recovery password in Stolen Mode settings so thieves cannot tap Unlock."
                }
                Text("This will immediately sound the maximum-volume siren with voice announcement, lock the device (if Device Admin is active), splash your owner phone number, and start syncing live GPS coordinates.\n\n$pwNote")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmArm = false
                        onActivateStolenMode()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson, contentColor = Color.White),
                    modifier = Modifier.testTag("confirm_arm_stolen_button")
                ) {
                    Text("Activate Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmArm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun MiniFeatureChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(4.dp))
            Text(text, style = MaterialTheme.typography.bodySmall)
        }
    }
}
