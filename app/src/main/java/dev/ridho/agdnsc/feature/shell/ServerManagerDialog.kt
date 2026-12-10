package dev.ridho.agdnsc.feature.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.domain.model.DnsServer

@Composable
fun ServerManagerDialog(
    servers: List<DnsServer>,
    activeServerId: String?,
    readOnly: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onCreate: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDuplicate: (String) -> Unit
) {
    var renaming by remember { mutableStateOf<DnsServer?>(null) }
    var deleting by remember { mutableStateOf<DnsServer?>(null) }
    var creating by remember { mutableStateOf(false) }
    val defaultLabel = stringResource(R.string.server_default_badge)

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.manage_servers_title)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.manage_servers_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                if (servers.isEmpty()) {
                    Text(stringResource(R.string.no_server_yet))
                }
                Column(
                    modifier = Modifier
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    servers.forEach { server ->
                        Column(modifier = Modifier.fillMaxWidth()) {
                            TextButton(
                                onClick = { onSelect(server.id) },
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    buildString {
                                        if (server.id == activeServerId) append("✓ ")
                                        append(server.name)
                                        if (server.isDefault) append(" · ").append(defaultLabel)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Start,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = { renaming = server },
                                    enabled = !readOnly && !busy
                                ) { Text(stringResource(R.string.rename)) }
                                TextButton(
                                    onClick = { deleting = server },
                                    enabled = !readOnly && !busy
                                ) { Text(stringResource(R.string.delete)) }
                                TextButton(
                                    onClick = { onDuplicate(server.id) },
                                    enabled = !readOnly && !busy
                                ) { Text(stringResource(R.string.duplicate)) }
                            }
                        }
                    }
                }
                if (readOnly) {
                    Text(
                        stringResource(R.string.read_only_servers),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { creating = true }, enabled = !readOnly && !busy) {
                Text(stringResource(R.string.add_server))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    )

    renaming?.let { server ->
        NameDialog(
            title = stringResource(R.string.rename_server),
            initial = server.name,
            confirmLabel = stringResource(R.string.save),
            busy = busy,
            onDismiss = { renaming = null },
            onConfirm = { name ->
                onRename(server.id, name)
                renaming = null
            }
        )
    }

    if (creating) {
        NameDialog(
            title = stringResource(R.string.new_server),
            initial = "",
            confirmLabel = stringResource(R.string.create),
            busy = busy,
            onDismiss = { creating = false },
            onConfirm = { name ->
                onCreate(name)
                creating = false
            }
        )
    }

    deleting?.let { server ->
        AlertDialog(
            onDismissRequest = { if (!busy) deleting = null },
            title = { Text(stringResource(R.string.delete_server_title)) },
            text = { Text(stringResource(R.string.delete_server_text, server.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(server.id)
                        deleting = null
                    },
                    enabled = !busy
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun NameDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var value by remember { mutableStateOf(initial) }
    val valid = value.trim().isNotEmpty()

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it.take(60) },
                singleLine = true,
                label = { Text(stringResource(R.string.server_name)) }
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value.trim()) }, enabled = valid && !busy) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.cancel)) }
        }
    )
}
