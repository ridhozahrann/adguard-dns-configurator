package dev.ridho.agdnsc.feature.access

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.ui.components.Banner
import dev.ridho.agdnsc.ui.components.SectionCard

@Composable
fun AccessSettingsScreen(
    viewModel: AccessSettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf<AccessField?>(null) }

    adding?.let { field ->
        EntryDialog(
            onDismiss = { adding = null },
            onConfirm = { value ->
                viewModel.add(field, value)
                adding = null
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
            Spacer(Modifier.weight(1f))
            if (state.loading) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        }

        Text(
            stringResource(R.string.access_rules_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            stringResource(R.string.access_rules_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(12.dp))

        val error = state.error
        if (error != null) {
            Banner(error, isError = true)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = viewModel::clearError) { Text(stringResource(R.string.dismiss)) }
                TextButton(onClick = viewModel::refresh) { Text(stringResource(R.string.refresh)) }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (!state.enabled) {
            Banner(stringResource(R.string.access_off_banner))
            Spacer(Modifier.height(8.dp))
        }
        if (state.readOnly) {
            Banner(stringResource(R.string.read_only))
            Spacer(Modifier.height(8.dp))
        }

        EntrySection(
            title = stringResource(R.string.allowed_clients_label),
            entries = state.allowed,
            pending = "allowed_clients" in state.pending,
            readOnly = state.readOnly,
            onAdd = { adding = AccessField.ALLOWED },
            onRemove = { viewModel.remove(AccessField.ALLOWED, it) }
        )
        Spacer(Modifier.height(12.dp))
        EntrySection(
            title = stringResource(R.string.blocked_clients_label),
            entries = state.blocked,
            pending = "blocked_clients" in state.pending,
            readOnly = state.readOnly,
            onAdd = { adding = AccessField.BLOCKED },
            onRemove = { viewModel.remove(AccessField.BLOCKED, it) }
        )
        Spacer(Modifier.height(12.dp))
        EntrySection(
            title = stringResource(R.string.blocked_domains_label),
            entries = state.domains,
            pending = "blocked_domain_rules" in state.pending,
            readOnly = state.readOnly,
            onAdd = { adding = AccessField.DOMAINS },
            onRemove = { viewModel.remove(AccessField.DOMAINS, it) }
        )
    }
}

@Composable
private fun EntrySection(
    title: String,
    entries: List<String>,
    pending: Boolean,
    readOnly: Boolean,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit
) {
    SectionCard(title = title, subtitle = stringResource(R.string.entry_count, entries.size)) {
        if (entries.isEmpty()) {
            Text(
                stringResource(R.string.no_entries),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        entries.forEach { entry ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    entry,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { onRemove(entry) }, enabled = !readOnly && !pending) {
                    Text(stringResource(R.string.remove_entry))
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (pending) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                TextButton(onClick = onAdd, enabled = !readOnly) {
                    Text(stringResource(R.string.add_entry))
                }
            }
        }
    }
}

@Composable
private fun EntryDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var value by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_entry)) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it.take(1024) },
                singleLine = true,
                label = { Text(stringResource(R.string.access_entry_hint)) }
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value) }, enabled = value.isNotBlank()) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
