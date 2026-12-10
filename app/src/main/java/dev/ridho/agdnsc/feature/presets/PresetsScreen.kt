package dev.ridho.agdnsc.feature.presets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.ui.components.Banner
import dev.ridho.agdnsc.ui.components.SectionCard

@Composable
fun PresetsScreen(
    viewModel: PresetsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    if (state.previewing != null) {
        PresetPreviewDialog(
            kind = state.previewing!!,
            changes = state.changes,
            filtersEnabled = state.filtersEnabled,
            filtersMissing = state.filtersMissing,
            applying = state.applying,
            onConfirm = viewModel::apply,
            onDismiss = viewModel::dismissPreview
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
                Spacer(Modifier.weight(1f))
                if (state.loading || state.applying) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            }
            Text(
                stringResource(R.string.presets_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                stringResource(R.string.presets_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        val error = state.error
        if (error != null) {
            item {
                Column {
                    Banner(error, isError = true)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = viewModel::clearError) {
                            Text(stringResource(R.string.dismiss))
                        }
                    }
                }
            }
        }
        if (state.readOnly) {
            item { Banner(stringResource(R.string.read_only)) }
        }
        if (state.applied) {
            item { Banner(stringResource(R.string.preset_applied)) }
        }
        if (state.reverted) {
            item { Banner(stringResource(R.string.preset_undo_done)) }
        }
        if (state.undo != null) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.preset_undo_hint),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = viewModel::undo, enabled = !state.applying) {
                        Text(stringResource(R.string.preset_undo))
                    }
                }
            }
        }

        PresetKind.entries.forEach { kind ->
            item {
                SectionCard(
                    title = stringResource(kind.titleRes),
                    subtitle = stringResource(kind.descriptionRes)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            onClick = { viewModel.preview(kind) },
                            enabled = !state.readOnly && !state.applying && state.current != null
                        ) {
                            Text(stringResource(R.string.preset_preview))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetPreviewDialog(
    kind: PresetKind,
    changes: List<PresetChange>,
    filtersEnabled: Int,
    filtersMissing: List<String>,
    applying: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!applying) onDismiss() },
        title = { Text(stringResource(kind.titleRes)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.preset_change_count, changes.size),
                    style = MaterialTheme.typography.labelLarge
                )
                Spacer(Modifier.height(8.dp))
                if (changes.isEmpty()) {
                    Text(
                        stringResource(R.string.preset_no_changes),
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    changes.forEach { change ->
                        Text(
                            "• ${stringResource(change.labelRes)}: ${change.from} → ${change.to}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                if (filtersEnabled > 0) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.preset_filters_applied, filtersEnabled),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (filtersMissing.isNotEmpty()) {
                    Text(
                        stringResource(R.string.preset_filters_missing, filtersMissing.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.preset_keeps_rules),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = changes.isNotEmpty() && !applying) {
                Text(stringResource(R.string.preset_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !applying) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
