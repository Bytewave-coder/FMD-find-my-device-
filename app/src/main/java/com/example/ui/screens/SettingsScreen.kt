package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import kotlinx.coroutines.launch

private data class SettingsMenuItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

@Composable
fun SettingsScreen(
    onOpenStolenConfig: () -> Unit,
    onOpenCustomServer: () -> Unit,
    onOpenGeneral: () -> Unit,
    onOpenServer: () -> Unit,
    onOpenAccessControl: () -> Unit,
    onOpenCell: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenTroubleshooting: () -> Unit,
    onOpenAbout: () -> Unit,
    onExport: (Uri, String?) -> Unit,
    onImport: (Uri, String?) -> Unit,
    isBackupEncrypted: suspend (Uri) -> Boolean
) {
    val scope = rememberCoroutineScope()
    var pendingExportUri by remember { mutableStateOf<Uri?>(null) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var passwordInput by remember { mutableStateOf("") }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            passwordInput = ""
            pendingExportUri = uri
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                if (isBackupEncrypted(uri)) {
                    passwordInput = ""
                    pendingImportUri = uri
                } else {
                    onImport(uri, null)
                }
            }
        }
    }

    val items = listOf(
        SettingsMenuItem("stolen", "Stolen / Lost Mode", "Owner phone, recovery password, siren & GPS lock", Icons.Filled.Shield, onOpenStolenConfig),
        SettingsMenuItem("custom_server", stringResource(R.string.settings_custom_server), stringResource(R.string.settings_custom_server_sub), Icons.Filled.Dashboard, onOpenCustomServer),
        SettingsMenuItem("general", stringResource(R.string.settings_general), stringResource(R.string.settings_general_sub), Icons.Filled.Settings, onOpenGeneral),
        SettingsMenuItem("server", stringResource(R.string.settings_server), stringResource(R.string.settings_server_sub), Icons.Filled.Cloud, onOpenServer),
        SettingsMenuItem("access", stringResource(R.string.settings_access), stringResource(R.string.settings_access_sub), Icons.Filled.Security, onOpenAccessControl),
        SettingsMenuItem("cell", stringResource(R.string.settings_cell), stringResource(R.string.settings_cell_sub), Icons.Filled.CellTower, onOpenCell),
        SettingsMenuItem("appearance", stringResource(R.string.settings_appearance), stringResource(R.string.settings_appearance_sub), Icons.Filled.Palette, onOpenAppearance),
        SettingsMenuItem("export", stringResource(R.string.settings_export), stringResource(R.string.settings_export_sub), Icons.Filled.FileUpload) {
            exportLauncher.launch("fmd-settings-backup.json")
        },
        SettingsMenuItem("import", stringResource(R.string.settings_import), stringResource(R.string.settings_import_sub), Icons.Filled.FileDownload) {
            importLauncher.launch(arrayOf("application/json", "*/*"))
        },
        SettingsMenuItem("logs", stringResource(R.string.settings_logs), stringResource(R.string.settings_logs_sub), Icons.Filled.Description, onOpenLogs),
        SettingsMenuItem("troubleshooting", stringResource(R.string.settings_troubleshooting), stringResource(R.string.settings_troubleshooting_sub), Icons.Filled.Build, onOpenTroubleshooting),
        SettingsMenuItem("about", stringResource(R.string.settings_about), stringResource(R.string.settings_about_sub), Icons.Filled.Info, onOpenAbout)
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(items, key = { it.id }) { item ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { item.onClick() }
                        .testTag("settings_item_${item.id}"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    item.icon,
                                    contentDescription = item.title,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                item.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    pendingExportUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingExportUri = null },
            title = { Text("Encrypt backup?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Enter an optional password to encrypt your backup with AES-256-GCM, or leave blank for plain JSON.")
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text("Backup password (optional)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onExport(uri, passwordInput.ifEmpty { null })
                    pendingExportUri = null
                }) { Text("Export") }
            },
            dismissButton = {
                TextButton(onClick = { pendingExportUri = null }) { Text("Cancel") }
            }
        )
    }

    pendingImportUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImportUri = null },
            title = { Text("Decrypt backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("This backup file is encrypted. Enter its password to restore settings.")
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text("Backup password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onImport(uri, passwordInput)
                    pendingImportUri = null
                }) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportUri = null }) { Text("Cancel") }
            }
        )
    }
}
