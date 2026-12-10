package dev.ridho.agdnsc.feature.shell

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
    onDelete: (String) -> Unit
) {
    var renaming by remember { mutableStateOf<DnsServer?>(null) }
    var deleting by remember { mutableStateOf<DnsServer?>(null) }
    var creating by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Kelola server DNS") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Pilih server yang dipakai. Ubah nama atau hapus server langsung dikirim ke AdGuard DNS.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                if (servers.isEmpty()) {
                    Text("Belum ada server di akun ini.")
                }
                servers.forEach { server ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { onSelect(server.id) }, enabled = !busy) {
                            Text(
                                buildString {
                                    append(server.name)
                                    if (server.isDefault) append(" · default")
                                    if (server.id == activeServerId) append(" · aktif")
                                },
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(
                            onClick = { renaming = server },
                            enabled = !readOnly && !busy
                        ) { Text("Ubah") }
                        TextButton(
                            onClick = { deleting = server },
                            enabled = !readOnly && !busy
                        ) { Text("Hapus") }
                    }
                }
                if (readOnly) {
                    Text(
                        "Akun read-only: nama server tidak bisa diubah.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { creating = true }, enabled = !readOnly && !busy) {
                Text("Tambah server")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )

    renaming?.let { server ->
        NameDialog(
            title = "Ubah nama server",
            initial = server.name,
            confirmLabel = "Simpan",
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
            title = "Server DNS baru",
            initial = "",
            confirmLabel = "Buat",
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
            title = { Text("Hapus server?") },
            text = {
                Text(
                    "Server \"${server.name}\" akan dihapus beserta pengaturannya. " +
                        "Tindakan ini tidak bisa dibatalkan."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(server.id)
                        deleting = null
                    },
                    enabled = !busy
                ) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("Batal") }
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
                label = { Text("Nama server") }
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value.trim()) }, enabled = valid && !busy) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Batal") }
        }
    )
}
