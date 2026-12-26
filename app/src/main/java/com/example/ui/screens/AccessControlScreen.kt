package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.commands.FmdPermission
import com.example.commands.enabledPermissionLabels
import com.example.commands.hasPermission
import com.example.commands.setPermission
import com.example.database.NotificationPassword
import com.example.database.PhoneNumber
import com.example.database.SmsPassword

@Composable
fun AccessControlScreen(
    phoneNumbers: List<PhoneNumber>,
    smsPasswords: List<SmsPassword>,
    notifPasswords: List<NotificationPassword>,
    serverPermissions: Long,
    onAddPhone: (String, String) -> Unit,
    onUpdatePhone: (PhoneNumber) -> Unit,
    onDeletePhone: (PhoneNumber) -> Unit,
    onAddSmsPw: (String, String) -> Unit,
    onUpdateSmsPw: (SmsPassword) -> Unit,
    onDeleteSmsPw: (SmsPassword) -> Unit,
    onAddNotifPw: (String, String) -> Unit,
    onUpdateNotifPw: (NotificationPassword) -> Unit,
    onDeleteNotifPw: (NotificationPassword) -> Unit,
    onUpdateServerPerms: (Long) -> Unit
) {
    var tabIndex by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }
    var permEditorTitle by remember { mutableStateOf<String?>(null) }
    var permEditorMask by remember { mutableLongStateOf(0L) }
    var permEditorSave by remember { mutableStateOf<(Long) -> Unit>({}) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            TabRow(selectedTabIndex = tabIndex) {
                Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text(stringResource(R.string.access_tab_numbers)) })
                Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text(stringResource(R.string.access_tab_sms_pw)) })
                Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text(stringResource(R.string.access_tab_notif_pw)) })
                Tab(selected = tabIndex == 3, onClick = { tabIndex = 3 }, text = { Text(stringResource(R.string.access_tab_server)) })
            }

            when (tabIndex) {
                0 -> AccessItemList(
                    emptyText = "No allowlisted phone numbers yet. Tap + to add a trusted number.",
                    items = phoneNumbers,
                    title = { it.name.ifBlank { it.number } },
                    subtitle = { it.number },
                    permissions = { it.permissions },
                    onEditPerms = { item ->
                        permEditorTitle = item.name.ifBlank { item.number }
                        permEditorMask = item.permissions
                        permEditorSave = { mask -> onUpdatePhone(item.copy(permissions = mask)) }
                    },
                    onDelete = onDeletePhone
                )
                1 -> AccessItemList(
                    emptyText = "No SMS passwords set yet. Passwords grant temporary 10-minute access to any number.",
                    items = smsPasswords,
                    title = { it.label },
                    subtitle = { "PBKDF2 hashed password" },
                    permissions = { it.permissions },
                    onEditPerms = { item ->
                        permEditorTitle = item.label
                        permEditorMask = item.permissions
                        permEditorSave = { mask -> onUpdateSmsPw(item.copy(permissions = mask)) }
                    },
                    onDelete = onDeleteSmsPw
                )
                2 -> AccessItemList(
                    emptyText = "No notification reply passwords set yet.",
                    items = notifPasswords,
                    title = { it.label },
                    subtitle = { "PBKDF2 hashed password" },
                    permissions = { it.permissions },
                    onEditPerms = { item ->
                        permEditorTitle = item.label
                        permEditorMask = item.permissions
                        permEditorSave = { mask -> onUpdateNotifPw(item.copy(permissions = mask)) }
                    },
                    onDelete = onDeleteNotifPw
                )
                3 -> Column(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("FMD Server Command Permissions", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Allowed: ${serverPermissions.enabledPermissionLabels().joinToString(", ").ifBlank { "None" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(onClick = {
                                permEditorTitle = "FMD Server"
                                permEditorMask = serverPermissions
                                permEditorSave = onUpdateServerPerms
                            }) {
                                Icon(Icons.Filled.Security, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Edit permissions")
                            }
                        }
                    }
                }
            }
        }

        if (tabIndex in 0..2) {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("access_add_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add entry")
            }
        }
    }

    if (showAddDialog) {
        var first by remember { mutableStateOf("") }
        var second by remember { mutableStateOf("") }
        val isPhone = tabIndex == 0
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = {
                Text(
                    when (tabIndex) {
                        0 -> "Add phone number"
                        1 -> "Add SMS password"
                        else -> "Add notification password"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = first,
                        onValueChange = { first = it },
                        label = { Text(if (isPhone) "Name" else "Label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = second,
                        onValueChange = { second = it },
                        label = { Text(if (isPhone) "Phone number" else "Password") },
                        visualTransformation = if (isPhone) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when (tabIndex) {
                            0 -> onAddPhone(first, second)
                            1 -> onAddSmsPw(first, second)
                            2 -> onAddNotifPw(first, second)
                        }
                        showAddDialog = false
                    },
                    enabled = first.isNotBlank() && second.isNotBlank()
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }

    permEditorTitle?.let { title ->
        AlertDialog(
            onDismissRequest = { permEditorTitle = null },
            title = { Text("Permissions: $title") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    FmdPermission.entries.forEach { perm ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (perm != FmdPermission.HELP) {
                                        permEditorMask = permEditorMask.setPermission(perm, !permEditorMask.hasPermission(perm))
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = permEditorMask.hasPermission(perm),
                                enabled = perm != FmdPermission.HELP,
                                onCheckedChange = { checked ->
                                    permEditorMask = permEditorMask.setPermission(perm, checked)
                                }
                            )
                            Text(perm.label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    permEditorSave(permEditorMask)
                    permEditorTitle = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { permEditorTitle = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun <T> AccessItemList(
    emptyText: String,
    items: List<T>,
    title: (T) -> String,
    subtitle: (T) -> String,
    permissions: (T) -> Long,
    onEditPerms: (T) -> Unit,
    onDelete: (T) -> Unit
) {
    if (items.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(items) { item ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title(item), style = MaterialTheme.typography.titleMedium)
                            Text(subtitle(item), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onDelete(item) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                    Text(
                        "Allowed: ${permissions(item).enabledPermissionLabels().joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(onClick = { onEditPerms(item) }) {
                        Icon(Icons.Filled.Security, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Edit permissions")
                    }
                }
            }
        }
    }
}
