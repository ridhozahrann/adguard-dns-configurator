package dev.ridho.agdnsc.feature.querylog

import android.annotation.SuppressLint
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.domain.model.QueryLogEntry
import dev.ridho.agdnsc.ui.components.Banner
import dev.ridho.agdnsc.ui.components.ChipRow
import dev.ridho.agdnsc.ui.components.ConfirmDialog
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
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }
    var pendingRule by remember { mutableStateOf<PendingRule?>(null) }
    var deviceMenu by remember { mutableStateOf(false) }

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
        ConfirmDialog(
            title = stringResource(R.string.query_log_rule_title, rule.domain),
            text = stringResource(R.string.query_log_rule_text),
            confirmLabel = stringResource(R.string.add_entry),
            onConfirm = {
                viewModel.addRule(rule.domain, rule.allow)
                pendingRule = null
            },
            onDismiss = { pendingRule = null }
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 16.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
            Spacer(Modifier.weight(1f))
            if (state.loading || state.clearing) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                TextButton(onClick = { confirmClear = true }, enabled = !state.readOnly) {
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
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item {
                    Text(
                        stringResource(R.string.query_log_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        stringResource(R.string.query_log_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                state.error?.let { error ->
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
                        }
                        Box {
                            TextButton(onClick = { deviceMenu = true }, enabled = state.devices.isNotEmpty()) {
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
                    }
                }

                if (state.entries.isEmpty() && !state.loading) {
                    item {
                        Text(
                            stringResource(R.string.query_log_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                items(items = state.visible) { entry ->
                    QueryLogRow(
                        entry = entry,
                        actionsEnabled = !state.readOnly,
                        onRule = { allow -> pendingRule = PendingRule(entry.domain, allow) }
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
private fun QueryLogRow(
    entry: QueryLogEntry,
    actionsEnabled: Boolean,
    onRule: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(entry.domain, style = MaterialTheme.typography.bodyMedium)
            Text(
                buildString {
                    append(formatTime(entry.timeMillis))
                    entry.category?.let { append(" · "); append(it) }
                    entry.source?.let { append(" · "); append(it) }
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(8.dp))
        Surface(
            color = (if (entry.blocked) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = 0.14f),
            shape = MaterialTheme.shapes.small
        ) {
            Text(
                stringResource(if (entry.blocked) R.string.query_log_blocked else R.string.query_log_allowed),
                color = if (entry.blocked) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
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

// Satu instance format dipakai ulang. Membuat SimpleDateFormat per baris mahal
// dan hanya terjadi di main thread.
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
