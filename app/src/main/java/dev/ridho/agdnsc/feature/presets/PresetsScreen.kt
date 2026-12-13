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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import dev.ridho.agdnsc.ui.components.Badge
import dev.ridho.agdnsc.ui.components.Banner
import dev.ridho.agdnsc.ui.components.ChipRow
import dev.ridho.agdnsc.ui.components.Divider
import dev.ridho.agdnsc.ui.components.ScreenTopBar
import dev.ridho.agdnsc.ui.components.SectionCard
import dev.ridho.agdnsc.ui.components.ToggleRow
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PresetsScreen(
    viewModel: PresetsViewModel,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onOpenFilters: () -> Unit = {},
    onMessage: (String) -> Unit = {}
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.error) {
        state.error?.let {
            onMessage(it)
            viewModel.clearError()
        }
    }
    var guide by rememberSaveable { mutableStateOf(PresetGuide.YOKOFFING) }
    var expandedKind by rememberSaveable { mutableStateOf<PresetKind?>(null) }
    var snapshotsOpen by remember { mutableStateOf(false) }
    var wizardOpen by remember { mutableStateOf(false) }

    if (wizardOpen) {
        ScenarioWizardDialog(
            onPick = { picked ->
                wizardOpen = false
                guide = picked.guide
                viewModel.preview(picked)
            },
            onDismiss = { wizardOpen = false }
        )
    }

    if (snapshotsOpen) {
        SnapshotsSheet(
            snapshots = state.snapshots,
            readOnly = state.readOnly,
            busy = state.applying,
            onRestore = {
                viewModel.restoreSnapshot(it)
                snapshotsOpen = false
            },
            onDelete = viewModel::deleteSnapshot,
            onDismiss = { snapshotsOpen = false }
        )
    }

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

    Column(modifier = modifier.fillMaxWidth()) {
        ScreenTopBar(
            title = stringResource(R.string.presets_title),
            onBack = onBack
        ) {
            if (state.snapshots.isNotEmpty()) {
                TextButton(onClick = { snapshotsOpen = true }) {
                    Text(stringResource(R.string.preset_snapshots_button, state.snapshots.size))
                }
            }
        }
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                stringResource(R.string.presets_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
                    onClick = { wizardOpen = true },
                    enabled = !state.readOnly && !state.applying && state.current != null
                ) {
                    Text(stringResource(R.string.preset_wizard_button))
                }
                TextButton(
                    onClick = { viewModel.preview(PresetKind.SET_AND_FORGET) },
                    enabled = !state.readOnly && !state.applying && state.current != null
                ) {
                    Text(stringResource(R.string.preset_reset))
                }
            }
        }

        item {
            ChipRow {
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
                val isActive = state.bestMatch == kind
                val matchInfo = state.matchInfos[kind]
                SectionCard(
                    title = stringResource(kind.titleRes),
                    subtitle = stringResource(kind.descriptionRes)
                ) {
                    if (isActive || matchInfo != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(bottom = 6.dp)
                        ) {
                            if (isActive) {
                                Badge(
                                    stringResource(R.string.preset_active_badge),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (matchInfo != null && matchInfo.total > 0) {
                                Badge(
                                    stringResource(
                                        R.string.preset_match_ratio,
                                        matchInfo.matched,
                                        matchInfo.total
                                    ),
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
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
                    changes.groupBy { it.section }.forEach { (section, sectionChanges) ->
                        Spacer(Modifier.height(4.dp))
                        Text(
                            stringResource(section.titleRes),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        sectionChanges.forEach { change ->
                            val from = stringResource(change.fromRes)
                            val to = stringResource(change.toRes)
                            val isRelaxing = change.fromRes == R.string.state_on &&
                                change.toRes == R.string.state_off
                            Text(
                                "• ${stringResource(change.labelRes)}: $from → $to",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isRelaxing) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SnapshotsSheet(
    snapshots: List<PresetSnapshot>,
    readOnly: Boolean,
    busy: Boolean,
    onRestore: (PresetSnapshot) -> Unit,
    onDelete: (PresetSnapshot) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                stringResource(R.string.preset_snapshots_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                stringResource(R.string.preset_snapshots_sub),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Divider()
            if (snapshots.isEmpty()) {
                Text(
                    stringResource(R.string.preset_snapshots_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                snapshots.forEach { snap ->
                    val time = remember(snap.timestampMillis) {
                        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                            .format(Date(snap.timestampMillis))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.preset_snapshot_before, snap.presetName),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                time,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = { onDelete(snap) },
                            enabled = !busy
                        ) {
                            Text(stringResource(R.string.delete))
                        }
                        TextButton(
                            onClick = { onRestore(snap) },
                            enabled = !readOnly && !busy
                        ) {
                            Text(stringResource(R.string.preset_restore))
                        }
                    }
                    Divider()
                }
            }
        }
    }
}

@Composable
private fun ScenarioWizardDialog(
    onPick: (PresetKind) -> Unit,
    onDismiss: () -> Unit
) {
    val scenarios = listOf(
        Triple(PresetKind.PHONE_LAPTOP, R.string.wizard_phone_title, R.string.wizard_phone_sub),
        Triple(PresetKind.BALANCED, R.string.wizard_balanced_title, R.string.wizard_balanced_sub),
        Triple(PresetKind.FAMILY, R.string.wizard_family_title, R.string.wizard_family_sub),
        Triple(PresetKind.OFFICE, R.string.wizard_office_title, R.string.wizard_office_sub)
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.preset_wizard_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.preset_wizard_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                scenarios.forEach { (kind, titleRes, subRes) ->
                    SectionCard(
                        title = stringResource(titleRes),
                        subtitle = stringResource(subRes)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { onPick(kind) }) {
                                Text(stringResource(R.string.preset_preview))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
