package com.example.ui.screens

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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.data.SettingsSnapshot
import com.example.transports.availableTransports
import com.example.ui.theme.AlertAmber

@Composable
fun TransportsScreen(
    state: SettingsSnapshot,
    onOpenAccessControl: () -> Unit,
    onOpenFmdServer: () -> Unit,
    onOpenWarnings: () -> Unit,
    onOpenCommands: () -> Unit
) {
    val context = LocalContext.current
    val transports = remember(context, state.triggerWord) { availableTransports(context) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(transports, key = { it.id }) { transport ->
                val missing = transport.requiredPermissions.filter { !it.isGranted(context) }
                val ready = when (transport.id) {
                    "server" -> state.serverConnected
                    else -> missing.isEmpty()
                }
                Card(
                    modifier = Modifier.fillMaxWidth().testTag("transport_card_${transport.id}"),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        transport.icon,
                                        contentDescription = stringResource(transport.titleRes),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(transport.titleRes),
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (ready) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                                        contentDescription = null,
                                        tint = if (ready) MaterialTheme.colorScheme.primary else AlertAmber,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = when {
                                            transport.id == "server" && state.serverConnected ->
                                                "Connected (${state.serverUsername})"
                                            transport.id == "server" -> "Not connected"
                                            missing.isEmpty() -> "Ready"
                                            else -> "Missing: ${missing.joinToString { it.title }}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Text(transport.description, style = MaterialTheme.typography.bodyMedium)

                        transport.authDescription?.let { auth ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = auth,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        transport.note?.let { note ->
                            Text(
                                text = note,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            when (transport.id) {
                                "sms", "notif" -> {
                                    FilledTonalButton(onClick = onOpenAccessControl) {
                                        Text("Access control")
                                    }
                                    if (missing.isNotEmpty()) {
                                        Button(onClick = onOpenWarnings) {
                                            Text("Grant permission")
                                        }
                                    }
                                }
                                "server" -> {
                                    Button(onClick = onOpenFmdServer) {
                                        Text(if (state.serverConnected) "Manage server" else "Connect server")
                                    }
                                }
                                "inapp" -> {
                                    FilledTonalButton(onClick = onOpenCommands) {
                                        Text("Open runner")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
