package dev.ridho.agdnsc.feature.querylog

import android.annotation.SuppressLint
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.domain.model.QueryLogEntry
import dev.ridho.agdnsc.feature.rules.RuleCodec
import dev.ridho.agdnsc.ui.components.Badge
import dev.ridho.agdnsc.ui.components.Banner
import dev.ridho.agdnsc.ui.components.ChipRow
import dev.ridho.agdnsc.ui.components.ConfirmDialog
import dev.ridho.agdnsc.ui.components.ScreenTopBar
import dev.ridho.agdnsc.ui.components.SectionCard
import dev.ridho.agdnsc.ui.components.SkeletonCard
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import java.util.Locale

private data class PendingRule(val domain: String, val allow: Boolean)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueryLogScreen(
    viewModel: QueryLogViewModel,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onOpenStats: (() -> Unit)? = null,
    onMessage: (String) -> Unit = {}
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        onDispose { viewModel.stopLive() }
    }

    LaunchedEffect(state.error) {
        state.error?.let {
            onMessage(it)
            viewModel.clearError()
        }
    }
    var confirmClear by remember { mutableStateOf(false) }
    var pendingRule by remember { mutableStateOf<PendingRule?>(null) }
    var inspectedEntry by remember { mutableStateOf<QueryLogEntry?>(null) }
    var deviceMenu by remember { mutableStateOf(false) }
    var categoryMenu by remember { mutableStateOf(false) }
    var countryMenu by remember { mutableStateOf(false) }
    var liveIntervalMenu by remember { mutableStateOf(false) }

    val requestRule: (String, Boolean) -> Unit = { targetDomain, allow ->
        pendingRule = PendingRule(targetDomain, allow)
    }

    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(R.string.query_log_clear_title),
            text = stringResource(R.string.query_log_clear_text),
            confirmLabel = stringResource(R.string.query_log_clear),
            danger = true,
            onConfirm = {
                confirmClear = false
                viewModel.clear()
            },
            onDismiss = { confirmClear = false }
        )
    }

    pendingRule?.let { rule ->
        val isImportantBlock = !rule.allow && RuleCodec.isImportant(rule.domain)
        val isSharedAdAllow = rule.allow && RuleCodec.isSharedAdDomain(rule.domain)
        val title = when {
            isImportantBlock -> stringResource(R.string.user_rules_important_title)
            isSharedAdAllow -> stringResource(R.string.ad_guardrail_title)
            else -> stringResource(R.string.query_log_rule_title, rule.domain)
        }
        val text = when {
            isImportantBlock -> stringResource(R.string.user_rules_important_text, rule.domain)
            isSharedAdAllow -> stringResource(R.string.ad_guardrail_text, rule.domain)
            else -> stringResource(R.string.query_log_rule_text)
        }
        ConfirmDialog(
            title = title,
            text = text,
            confirmLabel = stringResource(
                if (rule.allow) R.string.query_log_allow else R.string.query_log_block
            ),
            danger = isImportantBlock || isSharedAdAllow,
            onConfirm = {
                viewModel.addRule(rule.domain, rule.allow)
                pendingRule = null
                inspectedEntry = null
            },
            onDismiss = { pendingRule = null }
        )
    }

    inspectedEntry?.let { entry ->
        WhyBlockedSheet(
            entry = entry,
            filterName = entry.filterId?.let { state.filterNames[it] },
            readOnly = state.readOnly,
            onRequestRule = requestRule,
            onDismiss = { inspectedEntry = null }
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        ScreenTopBar(
            title = stringResource(R.string.query_log_title),
            onBack = onBack
        ) {
            if (onOpenStats != null) {
                TextButton(onClick = onOpenStats) {
                    Text(stringResource(R.string.quick_stats))
                }
            }
            if (!state.readOnly && !state.loading && !state.clearing) {
                TextButton(onClick = { confirmClear = true }) {
                    Text(stringResource(R.string.query_log_clear))
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Text(
                        stringResource(R.string.query_log_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (state.cleared) {
                    item { Banner(stringResource(R.string.query_log_cleared)) }
                }
                state.message?.let { message ->
                    item {
                        Column {
                            Banner(message)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = viewModel::clearMessage) {
                                    Text(stringResource(R.string.dismiss))
                                }
                            }
                        }
                    }
                }
                if (state.readOnly) {
                    item { Banner(stringResource(R.string.read_only)) }
                }

                item {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = viewModel::setQuery,
                        label = { Text(stringResource(R.string.query_log_search)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            stringResource(R.string.query_log_filters),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        ChipRow {
                            LogStatus.entries.forEach { status ->
                                FilterChip(
                                    selected = state.status == status,
                                    onClick = { viewModel.setStatus(status) },
                                    label = { Text(stringResource(statusLabel(status))) }
                                )
                            }
                        }
                        ChipRow {
                            LogTimespan.entries.forEach { span ->
                                FilterChip(
                                    selected = state.timespan == span,
                                    onClick = { viewModel.setTimespan(span) },
                                    label = { Text(stringResource(timespanLabel(span))) }
                                )
                            }
                            FilterChip(
                                selected = state.liveEnabled,
                                onClick = viewModel::toggleLive,
                                label = {
                                    Text(
                                        if (state.liveEnabled) {
                                            stringResource(R.string.query_log_live_on, state.liveIntervalSec)
                                        } else {
                                            stringResource(R.string.query_log_live)
                                        }
                                    )
                                }
                            )
                            if (state.liveEnabled) {
                                Box {
                                    TextButton(onClick = { liveIntervalMenu = true }) {
                                        Text("${state.liveIntervalSec}s")
                                    }
                                    DropdownMenu(
                                        expanded = liveIntervalMenu,
                                        onDismissRequest = { liveIntervalMenu = false }
                                    ) {
                                        listOf(10, 15, 30).forEach { sec ->
                                            DropdownMenuItem(
                                                text = { Text("${sec}s") },
                                                onClick = {
                                                    viewModel.setLiveInterval(sec)
                                                    liveIntervalMenu = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        ChipRow {
                            Box {
                                TextButton(
                                    onClick = { deviceMenu = true },
                                    enabled = state.devices.isNotEmpty()
                                ) {
                                    Text(
                                        stringResource(
                                            R.string.device_type_value,
                                            state.devices.firstOrNull { it.id == state.deviceId }?.name
                                                ?: stringResource(R.string.query_log_all_devices)
                                        )
                                    )
                                }
                                DropdownMenu(expanded = deviceMenu, onDismissRequest = { deviceMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.query_log_all_devices)) },
                                        onClick = {
                                            viewModel.setDevice(null)
                                            deviceMenu = false
                                        }
                                    )
                                    state.devices.forEach { device ->
                                        DropdownMenuItem(
                                            text = { Text(device.name) },
                                            onClick = {
                                                viewModel.setDevice(device.id)
                                                deviceMenu = false
                                            }
                                        )
                                    }
                                }
                            }

                            if (state.availableCategories.isNotEmpty() || state.categoryFilter != null) {
                                Box {
                                    TextButton(onClick = { categoryMenu = true }) {
                                        Text(
                                            state.categoryFilter
                                                ?: stringResource(R.string.query_log_all_categories)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = categoryMenu,
                                        onDismissRequest = { categoryMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.query_log_all_categories)) },
                                            onClick = {
                                                viewModel.setCategory(null)
                                                categoryMenu = false
                                            }
                                        )
                                        state.availableCategories.forEach { cat ->
                                            DropdownMenuItem(
                                                text = { Text(cat) },
                                                onClick = {
                                                    viewModel.setCategory(cat)
                                                    categoryMenu = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            if (state.availableCountries.isNotEmpty() || state.countryFilter != null) {
                                Box {
                                    TextButton(onClick = { countryMenu = true }) {
                                        Text(
                                            state.countryFilter
                                                ?: stringResource(R.string.query_log_all_countries)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = countryMenu,
                                        onDismissRequest = { countryMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.query_log_all_countries)) },
                                            onClick = {
                                                viewModel.setCountry(null)
                                                countryMenu = false
                                            }
                                        )
                                        state.availableCountries.forEach { country ->
                                            DropdownMenuItem(
                                                text = { Text(country) },
                                                onClick = {
                                                    viewModel.setCountry(country)
                                                    countryMenu = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (state.entries.isNotEmpty()) {
                    item {
                        QuerySummaryCard(summary = state.summary)
                    }
                }

                if (state.loading && state.entries.isEmpty()) {
                    items(4) {
                        SkeletonCard(lines = 2)
                    }
                } else if (state.entries.isEmpty()) {
                    item {
                        SectionCard(
                            title = stringResource(R.string.query_log_empty_title),
                            subtitle = stringResource(R.string.query_log_empty)
                        ) {
                            TextButton(onClick = viewModel::refresh) {
                                Text(stringResource(R.string.refresh))
                            }
                        }
                    }
                }

                items(items = state.visible) { entry ->
                    QueryLogRow(
                        entry = entry,
                        filterName = entry.filterId?.let { state.filterNames[it] },
                        actionsEnabled = !state.readOnly,
                        onInspect = { inspectedEntry = entry },
                        onRule = { allow -> requestRule(entry.domain, allow) }
                    )
                }

                if (state.hasMore) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            if (state.loadingMore) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                TextButton(onClick = viewModel::loadMore) {
                                    Text(stringResource(R.string.query_log_load_more))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuerySummaryCard(summary: LogSummary) {
    SectionCard(title = stringResource(R.string.query_log_summary_title)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SummaryMetric(stringResource(R.string.stats_total_queries), summary.total.toString())
            SummaryMetric(
                stringResource(R.string.query_log_blocked),
                "${summary.blocked} (${summary.blockedPercent}%)"
            )
            SummaryMetric(stringResource(R.string.query_log_allowed), summary.allowed.toString())
        }
        if (summary.topBlocked.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.query_log_top_blocked),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            summary.topBlocked.forEach { (domain, count) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        domain,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text("${count}×", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun SummaryMetric(label: String, value: String) {
    Column {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun QueryLogRow(
    entry: QueryLogEntry,
    filterName: String?,
    actionsEnabled: Boolean,
    onInspect: () -> Unit,
    onRule: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onInspect)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                entry.domain,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                buildString {
                    append(formatTime(entry.timeMillis))
                    entry.category?.let { append(" · "); append(it) }
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val badgeText = when {
                !filterName.isNullOrBlank() -> filterName
                !entry.filterId.isNullOrBlank() -> entry.filterId
                !entry.source.isNullOrBlank() -> entry.source
                else -> null
            }
            if (!badgeText.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Badge(
                    text = badgeText,
                    color = if (entry.blocked) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.secondary
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Surface(
            color = (if (entry.blocked) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.primary).copy(alpha = 0.14f),
            shape = MaterialTheme.shapes.small
        ) {
            Text(
                stringResource(if (entry.blocked) R.string.query_log_blocked else R.string.query_log_allowed),
                color = if (entry.blocked) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        if (actionsEnabled) {
            Spacer(Modifier.width(4.dp))
            TextButton(onClick = { onRule(entry.blocked) }) {
                Text(
                    stringResource(
                        if (entry.blocked) R.string.query_log_allow else R.string.query_log_block
                    ),
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

@SuppressLint("ConstantLocale")
private val timeOfDayFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

@SuppressLint("ConstantLocale")
private val shortDateTimeFormat = SimpleDateFormat("d MMM HH:mm", Locale.getDefault())

@SuppressLint("ConstantLocale")
private val fullDateTimeFormat = SimpleDateFormat("d MMM yyyy HH:mm", Locale.getDefault())

private fun formatTime(millis: Long): String {
    if (millis <= 0) return ""
    val now = System.currentTimeMillis()
    val zone = ZoneId.systemDefault()
    val day = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val ageDays = java.time.temporal.ChronoUnit.DAYS.between(day, today)
    val format = when {
        ageDays <= 0L -> timeOfDayFormat
        ageDays <= 7L -> shortDateTimeFormat
        else -> fullDateTimeFormat
    }
    return format.format(Date(millis))
}

private fun statusLabel(status: LogStatus): Int = when (status) {
    LogStatus.ALL -> R.string.query_log_status_all
    LogStatus.BLOCKED -> R.string.query_log_status_blocked
    LogStatus.ALLOWED -> R.string.query_log_status_allowed
}

private fun timespanLabel(span: LogTimespan): Int = when (span) {
    LogTimespan.HOUR -> R.string.timespan_1h
    LogTimespan.DAY -> R.string.timespan_24h
    LogTimespan.WEEK -> R.string.timespan_7d
}
