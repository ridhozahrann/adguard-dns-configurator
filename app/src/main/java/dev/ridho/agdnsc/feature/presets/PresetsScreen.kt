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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.domain.model.FilterList
import dev.ridho.agdnsc.domain.model.LicenseType
import dev.ridho.agdnsc.ui.components.Banner
import dev.ridho.agdnsc.ui.components.SectionCard
import dev.ridho.agdnsc.ui.components.ToggleRow

@Composable
fun PresetsScreen(
    viewModel: PresetsViewModel,
    onBack: () -> Unit,
    onOpenFilters: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var guide by rememberSaveable { mutableStateOf(PresetGuide.YOKOFFING) }
    var expandedKind by rememberSaveable { mutableStateOf<PresetKind?>(null) }

    if (state.previewing != null) {
        PresetPreviewDialog(
            kind = state.previewing!!,
            changes = state.changes,
            filtersEnabled = state.filtersEnabled,
            filtersDisabled = state.filtersDisabled,
            filtersMissing = state.filtersMissing,
            matchedFilters = state.matchedFilters,
            licenseType = state.licenseType,
            applying = state.applying,
            clearUserRules = state.clearUserRules,
            clearAccessRules = state.clearAccessRules,
            onClearUserRules = viewModel::setClearUserRules,
            onClearAccessRules = viewModel::setClearAccessRules,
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
            item {
                SectionCard(
                    title = stringResource(R.string.preset_applied),
                    subtitle = stringResource(
                        R.string.preset_result_summary,
                        state.filtersEnabled,
                        state.filtersDisabled
                    )
                ) {
                    if (state.filtersMissing.isNotEmpty()) {
                        Text(
                            stringResource(
                                R.string.preset_missing_names,
                                state.filtersMissing.joinToString(", ")
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onOpenFilters) {
                            Text(stringResource(R.string.preset_view_filters))
                        }
                    }
                }
            }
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

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.preset_reset_hint),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { viewModel.preview(PresetKind.SET_AND_FORGET) },
                    enabled = !state.readOnly && !state.applying && state.current != null
                ) {
                    Text(stringResource(R.string.preset_reset))
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PresetGuide.entries.forEach { g ->
                    FilterChip(
                        selected = guide == g,
                        onClick = { guide = g },
                        label = { Text(stringResource(g.titleRes)) }
                    )
                }
            }
            Text(
                stringResource(guide.noteRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        PresetKind.entries.filter { it.guide == guide }.forEach { kind ->
            item {
                val expanded = expandedKind == kind
                SectionCard(
                    title = stringResource(kind.titleRes),
                    subtitle = stringResource(kind.descriptionRes)
                ) {
                    if (expanded) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            stringResource(kind.whyFiltersRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.preset_included_filters),
                            style = MaterialTheme.typography.labelMedium
                        )
                        kind.filterNames.forEach { name ->
                            val match = state.catalog.firstOrNull {
                                it.name.equals(name, ignoreCase = true) ||
                                    it.name.contains(name, ignoreCase = true)
                            }
                            val line = if (match != null && match.rulesCount > 0) {
                                "• $name (${match.rulesCount})"
                            } else {
                                "• $name"
                            }
                            Text(
                                line,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = {
                            expandedKind = if (expanded) null else kind
                        }) {
                            Text(
                                stringResource(
                                    if (expanded) R.string.preset_hide_why
                                    else R.string.preset_why_filters
                                )
                            )
                        }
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
    filtersDisabled: Int,
    filtersMissing: List<String>,
    matchedFilters: List<FilterList>,
    licenseType: LicenseType,
    applying: Boolean,
    clearUserRules: Boolean,
    clearAccessRules: Boolean,
    onClearUserRules: (Boolean) -> Unit,
    onClearAccessRules: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val totalRules = matchedFilters.sumOf { it.rulesCount }
    val ruleLimitThreshold = if (licenseType == LicenseType.STARTER) 100_000 else 200_000
    AlertDialog(
        onDismissRequest = { if (!applying) onDismiss() },
        title = { Text(stringResource(kind.titleRes)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(kind.whyFiltersRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.preset_change_count, changes.size),
                    style = MaterialTheme.typography.labelLarge
                )
                Spacer(Modifier.height(4.dp))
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
                    matchedFilters.forEach { filter ->
                        val label = if (filter.rulesCount > 0) {
                            "• ${filter.name} (${filter.rulesCount})"
                        } else {
                            "• ${filter.name}"
                        }
                        Text(
                            label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (totalRules > ruleLimitThreshold) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.preset_rule_limit_warn, totalRules),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (filtersDisabled > 0) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.preset_filters_disabled, filtersDisabled),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (filtersMissing.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.preset_filters_missing, filtersMissing.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    filtersMissing.forEach { missing ->
                        Text(
                            "• $missing",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                ToggleRow(
                    title = stringResource(R.string.preset_clear_rules),
                    subtitle = stringResource(R.string.preset_clear_rules_sub),
                    checked = clearUserRules,
                    enabled = !applying,
                    onCheckedChange = onClearUserRules
                )
                ToggleRow(
                    title = stringResource(R.string.preset_clear_access),
                    subtitle = stringResource(R.string.preset_clear_access_sub),
                    checked = clearAccessRules,
                    enabled = !applying,
                    onCheckedChange = onClearAccessRules
                )
                Text(
                    stringResource(R.string.preset_keeps_rules),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            val canApply = changes.isNotEmpty() || filtersEnabled > 0 || filtersDisabled > 0 ||
                clearUserRules || clearAccessRules
            TextButton(onClick = onConfirm, enabled = canApply && !applying) {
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
