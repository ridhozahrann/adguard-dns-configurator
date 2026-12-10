package dev.ridho.agdnsc.feature.filters

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import dev.ridho.agdnsc.domain.model.FilterList
import dev.ridho.agdnsc.domain.model.FilterListType
import dev.ridho.agdnsc.domain.model.LicenseType
import dev.ridho.agdnsc.ui.components.Badge
import dev.ridho.agdnsc.ui.components.Banner
import dev.ridho.agdnsc.ui.components.shortCount

@Composable
fun FilterListsScreen(
    viewModel: FilterListsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 16.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
            Spacer(Modifier.weight(1f))
            if (state.loading) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Text(
                    stringResource(R.string.filter_lists_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    stringResource(R.string.filter_lists_subtitle, state.activeCount, state.allFilters.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (state.activeRulesCount > 0 || state.licenseType != LicenseType.UNKNOWN) {
                    val rulesLabel = stringResource(
                        R.string.filter_active_rules_summary,
                        state.activeRulesCount.toLong().shortCount()
                    )
                    val summary = if (state.licenseType != LicenseType.UNKNOWN) {
                        "$rulesLabel · ${state.licenseType.name}"
                    } else {
                        rulesLabel
                    }
                    Text(
                        summary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val error = state.error
            if (error != null) {
                item {
                    Column {
                        Banner(error, isError = true)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = viewModel::clearError) {
                                Text(stringResource(R.string.dismiss))
                            }
                            TextButton(onClick = viewModel::refresh) {
                                Text(stringResource(R.string.refresh))
                            }
                        }
                    }
                }
            }

            if (!state.globalEnabled) {
                item { Banner(stringResource(R.string.filter_lists_global_off)) }
            }
            if (state.readOnly) {
                item { Banner(stringResource(R.string.read_only)) }
            }
            if (state.activeRulesCount > state.tierRuleThreshold) {
                item {
                    Banner(
                        stringResource(
                            R.string.filter_tier_limit_warning,
                            state.activeRulesCount.toLong().shortCount()
                        )
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::setQuery,
                    label = { Text(stringResource(R.string.search_filter)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = state.typeFilter == FilterTypeTab.ALL,
                        onClick = { viewModel.setTypeFilter(FilterTypeTab.ALL) },
                        label = { Text(stringResource(R.string.filter_type_all)) }
                    )
                    FilterChip(
                        selected = state.typeFilter == FilterTypeTab.INTERNAL,
                        onClick = { viewModel.setTypeFilter(FilterTypeTab.INTERNAL) },
                        label = { Text(stringResource(R.string.filter_type_builtin)) }
                    )
                    FilterChip(
                        selected = state.typeFilter == FilterTypeTab.CUSTOM,
                        onClick = { viewModel.setTypeFilter(FilterTypeTab.CUSTOM) },
                        label = {
                            Text(stringResource(R.string.filter_type_custom, state.customCount))
                        }
                    )
                }
            }

            if (state.categories.isNotEmpty() && state.typeFilter != FilterTypeTab.CUSTOM) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = state.category == null,
                            onClick = { viewModel.setCategory(null) },
                            label = { Text(stringResource(R.string.filter_all_categories)) }
                        )
                        state.categories.forEach { category ->
                            FilterChip(
                                selected = state.category == category,
                                onClick = { viewModel.setCategory(category) },
                                label = { Text(category) }
                            )
                        }
                    }
                }
            }

            if (state.allFilters.isEmpty() && !state.loading) {
                item {
                    Text(
                        if (state.query.isBlank()) stringResource(R.string.filter_catalog_empty)
                        else stringResource(R.string.no_filter_match),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (state.typeFilter == FilterTypeTab.CUSTOM && state.customCount == 0 && !state.loading) {
                item {
                    Banner(stringResource(R.string.filter_custom_empty_note))
                }
            } else if (state.allFilters.isNotEmpty() && state.visibleFilters.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.no_filter_match),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(items = state.visibleFilters, key = { it.id }) { filter ->
                FilterRow(
                    filter = filter,
                    enabled = filter.id in state.enabledIds,
                    pending = filter.id in state.pending,
                    readOnly = state.readOnly,
                    onToggle = { checked -> viewModel.toggle(filter.id, checked) }
                )
            }
        }
    }
}

@Composable
private fun FilterRow(
    filter: FilterList,
    enabled: Boolean,
    pending: Boolean,
    readOnly: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    filter.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                if (filter.type == FilterListType.CUSTOM) {
                    Spacer(Modifier.size(6.dp))
                    Badge(
                        stringResource(R.string.custom_badge),
                        color = MaterialTheme.colorScheme.primary
                    )
                    val status = filter.availabilityStatus ?: filter.syncStatus
                    if (!status.isNullOrBlank()) {
                        Spacer(Modifier.size(4.dp))
                        val isIssue = status.contains("UNAVAILABLE", ignoreCase = true) ||
                            status.contains("ERROR", ignoreCase = true) ||
                            status.contains("FAILED", ignoreCase = true)
                        Badge(
                            status,
                            color = if (isIssue) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
            val rulesText = stringResource(
                R.string.filter_rules_count,
                filter.rulesCount.toLong().shortCount()
            )
            val meta = buildString {
                if (filter.rulesCount > 0) append(rulesText)
                if (filter.categories.isNotEmpty()) {
                    if (isNotEmpty()) append(" · ")
                    append(filter.categories.joinToString(", "))
                }
            }
            if (meta.isNotEmpty()) {
                Text(
                    meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (filter.type == FilterListType.CUSTOM && !filter.sourceUrl.isNullOrBlank()) {
                Text(
                    filter.sourceUrl,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            filter.description?.let { description ->
                Spacer(Modifier.height(2.dp))
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }
        if (pending) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                enabled = !readOnly
            )
        }
    }
}
