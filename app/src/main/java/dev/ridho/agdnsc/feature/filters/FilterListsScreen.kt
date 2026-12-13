package dev.ridho.agdnsc.feature.filters

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import dev.ridho.agdnsc.domain.model.FilterListType
import dev.ridho.agdnsc.domain.model.LicenseType
import dev.ridho.agdnsc.ui.components.Badge
import dev.ridho.agdnsc.ui.components.Banner
import dev.ridho.agdnsc.ui.components.Divider
import dev.ridho.agdnsc.ui.components.ScreenTopBar
import dev.ridho.agdnsc.ui.components.SectionCard
import dev.ridho.agdnsc.ui.components.shortCount

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterListsScreen(
    viewModel: FilterListsViewModel,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onMessage: (String) -> Unit = {}
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.error) {
        state.error?.let {
            onMessage(it)
            viewModel.clearError()
        }
    }
    // Null berarti belum disentuh: pakai default (grup dengan filter aktif terbuka).
    var expandedKeys by rememberSaveable { mutableStateOf<List<String>?>(null) }

    val defaultExpanded = state.groups
        .filter { it.enabledCount > 0 }
        .map { it.key }
        .toSet()
    // Saat mencari, semua grup dibuka agar hasil langsung terlihat.
    val expanded = if (state.hasActiveCriteria) {
        state.groups.map { it.key }.toSet()
    } else {
        expandedKeys?.toSet() ?: defaultExpanded
    }

    Column(modifier = modifier.fillMaxWidth()) {
        ScreenTopBar(
            title = stringResource(R.string.filter_lists_title),
            onBack = onBack
        )

        PullToRefreshBox(
            isRefreshing = state.loading,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxWidth()
        ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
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
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = if (state.query.isEmpty()) null else {
                        {
                            IconButton(onClick = { viewModel.setQuery("") }) {
                                Icon(
                                    Icons.Filled.Clear,
                                    contentDescription = stringResource(R.string.filter_search_clear)
                                )
                            }
                        }
                    },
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

            if (!state.hasActiveCriteria && state.allFilters.isNotEmpty()) {
                val regional = RegionalFilters.suggest(state.allFilters)
                if (regional.isNotEmpty()) {
                    item {
                        val country = RegionalFilters.detectCountryCode().orEmpty()
                        SectionCard(
                            title = stringResource(R.string.regional_filters_title, country),
                            subtitle = stringResource(R.string.regional_filters_sub)
                        ) {
                            regional.forEach { filter ->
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
            }

            if (state.hasActiveCriteria) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (state.query.isNotBlank()) {
                                FilterChip(
                                    selected = true,
                                    onClick = { viewModel.setQuery("") },
                                    label = {
                                        Text(
                                            stringResource(
                                                R.string.filter_criteria_search,
                                                state.query.trim()
                                            )
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            Icons.Filled.Clear,
                                            contentDescription = stringResource(R.string.filter_search_clear),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                            if (state.typeFilter != FilterTypeTab.ALL) {
                                FilterChip(
                                    selected = true,
                                    onClick = { viewModel.setTypeFilter(FilterTypeTab.ALL) },
                                    label = {
                                        Text(
                                            stringResource(
                                                R.string.filter_criteria_type,
                                                typeLabel(state.typeFilter, state.customCount)
                                            )
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            Icons.Filled.Clear,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }
                        TextButton(onClick = viewModel::resetFilters) {
                            Text(stringResource(R.string.filter_criteria_reset))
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

            items(items = state.groups, key = { "group-${it.key}" }) { group ->
                FilterGroupCard(
                    group = group,
                    expanded = group.key in expanded,
                    expandable = !state.hasActiveCriteria,
                    enabledIds = state.enabledIds,
                    pending = state.pending,
                    readOnly = state.readOnly,
                    onToggleExpand = {
                        val current = expanded
                        expandedKeys = if (group.key in current) {
                            (current - group.key).toList()
                        } else {
                            (current + group.key).toList()
                        }
                    },
                    onToggle = { filterId, enabled -> viewModel.toggle(filterId, enabled) }
                )
            }
        }
        }
    }
}

@Composable
private fun typeLabel(tab: FilterTypeTab, customCount: Int): String = when (tab) {
    FilterTypeTab.ALL -> stringResource(R.string.filter_type_all)
    FilterTypeTab.INTERNAL -> stringResource(R.string.filter_type_builtin)
    FilterTypeTab.CUSTOM -> stringResource(R.string.filter_type_custom, customCount)
}

/** Satu kategori sebagai kartu yang bisa dilipat; header menampilkan jumlah filter aktif. */
@Composable
private fun FilterGroupCard(
    group: FilterGroup,
    expanded: Boolean,
    expandable: Boolean,
    enabledIds: Set<String>,
    pending: Set<String>,
    readOnly: Boolean,
    onToggleExpand: () -> Unit,
    onToggle: (String, Boolean) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier.padding(
                start = 16.dp,
                end = 8.dp,
                top = 12.dp,
                bottom = if (expanded) 12.dp else 8.dp
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // Seluruh header bisa diketuk, tidak hanya ikon panah.
                    .then(
                        if (expandable) Modifier.clickable(onClick = onToggleExpand)
                        else Modifier
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        group.category ?: stringResource(R.string.filter_group_uncategorized),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        stringResource(
                            R.string.filter_group_summary,
                            group.enabledCount,
                            group.filters.size
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (expandable) {
                    IconButton(onClick = onToggleExpand) {
                        Icon(
                            if (expanded) Icons.Filled.KeyboardArrowUp
                            else Icons.Filled.KeyboardArrowDown,
                            contentDescription = stringResource(
                                if (expanded) R.string.filter_group_collapse
                                else R.string.filter_group_expand
                            )
                        )
                    }
                }
            }
            if (expanded) {
                Spacer(Modifier.height(4.dp))
                group.filters.forEachIndexed { index, filter ->
                    if (index > 0) Divider()
                    FilterRow(
                        filter = filter,
                        enabled = filter.id in enabledIds,
                        pending = filter.id in pending,
                        readOnly = readOnly,
                        onToggle = { checked -> onToggle(filter.id, checked) }
                    )
                }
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
