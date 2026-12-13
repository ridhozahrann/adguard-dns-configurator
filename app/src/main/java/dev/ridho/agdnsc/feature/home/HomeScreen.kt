package dev.ridho.agdnsc.feature.home

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.domain.model.ConnectionStatus
import dev.ridho.agdnsc.domain.model.Finding
import dev.ridho.agdnsc.domain.model.FixAction
import dev.ridho.agdnsc.domain.model.Severity
import dev.ridho.agdnsc.domain.model.StatsSummary
import dev.ridho.agdnsc.feature.presets.PresetKind
import dev.ridho.agdnsc.feature.presets.PresetMatchInfo
import dev.ridho.agdnsc.feature.querylog.QueryLogViewModel
import dev.ridho.agdnsc.feature.querylog.TroubleshooterSheet
import dev.ridho.agdnsc.ui.components.Badge
import dev.ridho.agdnsc.ui.components.Banner
import dev.ridho.agdnsc.ui.components.ConfirmDialog
import dev.ridho.agdnsc.ui.components.Divider
import dev.ridho.agdnsc.ui.components.KeyValueRow
import dev.ridho.agdnsc.ui.components.SectionCard
import dev.ridho.agdnsc.ui.components.SkeletonCard
import dev.ridho.agdnsc.ui.components.shortCount
import dev.ridho.agdnsc.ui.components.withSeparators

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    queryLogViewModel: QueryLogViewModel,
    onOpenStats: () -> Unit,
    onOpenQueryLog: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenPresets: () -> Unit,
    onNotify: (String, (() -> Unit)?) -> Unit,
    modifier: Modifier = Modifier,
    onOpenFilters: () -> Unit = {},
    onOpenUserRules: () -> Unit = {},
    onManageServers: () -> Unit = {}
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val logState by queryLogViewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmProtectionOff by remember { mutableStateOf(false) }
    var healthSheetOpen by remember { mutableStateOf(false) }
    var troubleshooterOpen by remember { mutableStateOf(false) }
    val protectionOffMessage = stringResource(R.string.protection_off_snackbar)
    val fixAppliedMessage = stringResource(R.string.health_fix_applied)

    val handleFix: (FixAction) -> Unit = { action ->
        when (action) {
            FixAction.OpenDevices -> {
                healthSheetOpen = false
                onOpenDevices()
            }
            FixAction.OpenFilters -> {
                healthSheetOpen = false
                onOpenFilters()
            }
            FixAction.OpenUserRules -> {
                healthSheetOpen = false
                onOpenUserRules()
            }
            else -> viewModel.applyFix(action)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.checkConnection()
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                HomeEvent.ProtectionTurnedOff -> onNotify(
                    protectionOffMessage,
                    { viewModel.setProtection(true) }
                )
                HomeEvent.FixApplied -> onNotify(fixAppliedMessage, null)
            }
        }
    }

    if (confirmProtectionOff) {
        ConfirmDialog(
            title = stringResource(R.string.confirm_protection_off_title),
            text = stringResource(R.string.confirm_protection_off_text),
            confirmLabel = stringResource(R.string.turn_off),
            danger = true,
            onConfirm = {
                confirmProtectionOff = false
                viewModel.setProtection(false)
            },
            onDismiss = { confirmProtectionOff = false }
        )
    }

    if (healthSheetOpen) {
        HealthAuditSheet(
            score = state.health?.score,
            severity = state.health?.severity,
            findings = state.health?.findings.orEmpty(),
            onFix = handleFix,
            onDismiss = { healthSheetOpen = false }
        )
    }

    if (troubleshooterOpen) {
        TroubleshooterSheet(
            entries = logState.recentlyBlocked,
            filterNames = logState.filterNames,
            loading = logState.loading || logState.refreshing,
            readOnly = state.readOnly,
            onRefresh = queryLogViewModel::refresh,
            onAllowDomain = { domain ->
                queryLogViewModel.addRule(domain, allow = true)
                onNotify(context.getString(R.string.query_log_rule_added), null)
            },
            onOpenPacks = {
                troubleshooterOpen = false
                onOpenUserRules()
            },
            onOpenFullLog = {
                troubleshooterOpen = false
                onOpenQueryLog()
            },
            onDismiss = { troubleshooterOpen = false }
        )
    }

    PullToRefreshBox(
        isRefreshing = state.refreshing,
        onRefresh = viewModel::refresh,
        modifier = modifier.fillMaxWidth()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                        }
                    }
                }
            }
            if (state.offline) {
                item { Banner(stringResource(R.string.home_offline)) }
            }
            if (state.readOnly) {
                item { Banner(stringResource(R.string.read_only)) }
            }
            if (state.stale) {
                item { Banner(stringResource(R.string.home_stale)) }
            }

            if (state.noServers) {
                item { NoServerCard(onManageServers) }
            } else if (state.loading && state.settings == null) {
                items(3) { SkeletonCard(lines = 3) }
            } else {
                item {
                    ProtectionCard(
                        enabled = state.settings?.protectionEnabled ?: false,
                        loading = false,
                        readOnly = state.readOnly,
                        serverName = state.server?.name.orEmpty(),
                        onToggle = { enabled ->
                            if (enabled) {
                                viewModel.setProtection(true)
                            } else {
                                confirmProtectionOff = true
                            }
                        }
                    )
                }

                item {
                    UpdatedRow(
                        lastUpdatedAt = state.lastUpdatedAt,
                        refreshing = state.refreshing,
                        onRefresh = viewModel::refresh
                    )
                }

                item {
                    QuotaCard(
                        used = state.limits?.requests?.used ?: 0,
                        limit = state.limits?.requests?.limit ?: 0,
                        fraction = state.limits?.requests?.fraction ?: 0f,
                        license = state.license?.type?.name ?: "—",
                        devicesUsed = state.limits?.devices?.used ?: 0,
                        devicesLimit = state.limits?.devices?.limit ?: 0,
                        weeklyStats = state.weeklyStats
                    )
                }

                item {
                    HealthSummaryCard(
                        score = state.health?.score,
                        severity = state.health?.severity,
                        findings = state.health?.findings.orEmpty(),
                        loading = state.loading && state.settings == null,
                        onOpenSheet = { healthSheetOpen = true },
                        onFix = handleFix
                    )
                }

                item {
                    PresetSummaryCard(
                        exactMatch = state.presetMatch,
                        closestMatch = state.closestPreset,
                        onOpenPresets = onOpenPresets
                    )
                }

                item {
                    SectionCard(
                        title = stringResource(R.string.troubleshooter_card_title),
                        subtitle = stringResource(R.string.troubleshooter_card_sub)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    queryLogViewModel.refresh()
                                    troubleshooterOpen = true
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(stringResource(R.string.troubleshooter_open))
                            }
                            TextButton(onClick = onOpenUserRules) {
                                Text(stringResource(R.string.troubleshooter_open_packs))
                            }
                        }
                    }
                }

                item {
                    QuickActionsCard(
                        onOpenPresets = onOpenPresets,
                        onOpenFilters = onOpenFilters,
                        onOpenUserRules = onOpenUserRules,
                        onOpenDevices = onOpenDevices,
                        onOpenStats = onOpenStats,
                        onOpenQueryLog = onOpenQueryLog
                    )
                }

                item {
                    ConnectionCard(
                        status = state.connection,
                        privateDns = state.privateDns,
                        checking = state.checkingConnection,
                        onCheck = viewModel::checkConnection,
                        onOpenNetworkSettings = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_WIRELESS_SETTINGS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    )
                }
            }

            item {
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.home_disclaimer),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun UpdatedRow(
    lastUpdatedAt: Long?,
    refreshing: Boolean,
    onRefresh: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = lastUpdatedText(lastUpdatedAt),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onRefresh, enabled = !refreshing) {
            if (refreshing) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
                Text(stringResource(R.string.refresh))
            }
        }
    }
}

@Composable
private fun lastUpdatedText(lastUpdatedAt: Long?): String {
    if (lastUpdatedAt == null) return stringResource(R.string.home_never_updated)
    val minutes = ((System.currentTimeMillis() - lastUpdatedAt) / 60_000L).coerceAtLeast(0)
    return when {
        minutes < 1 -> stringResource(R.string.home_updated_just_now)
        minutes < 60 -> stringResource(R.string.home_updated_minutes, minutes)
        else -> stringResource(R.string.home_updated_hours, minutes / 60)
    }
}

@Composable
private fun NoServerCard(onManageServers: () -> Unit) {
    SectionCard(
        title = stringResource(R.string.home_no_server_title),
        subtitle = stringResource(R.string.home_no_server)
    ) {
        Button(onClick = onManageServers, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.home_manage_servers))
        }
    }
}

@Composable
private fun PresetSummaryCard(
    exactMatch: PresetKind?,
    closestMatch: PresetMatchInfo?,
    onOpenPresets: () -> Unit
) {
    val subtitle = when {
        exactMatch != null -> stringResource(R.string.preset_match, stringResource(exactMatch.titleRes))
        closestMatch != null -> stringResource(
            R.string.preset_closest_summary,
            stringResource(closestMatch.kind.titleRes),
            closestMatch.matched,
            closestMatch.total
        )
        else -> stringResource(R.string.presets_short)
    }
    SectionCard(
        title = stringResource(R.string.presets_title),
        subtitle = subtitle
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Button(onClick = onOpenPresets) {
                Text(stringResource(R.string.presets_open))
            }
        }
    }
}

@Composable
private fun QuickActionsCard(
    onOpenPresets: () -> Unit,
    onOpenFilters: () -> Unit,
    onOpenUserRules: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenQueryLog: () -> Unit
) {
    val actions = listOf(
        QuickActionSpec(Icons.Filled.Star, R.string.quick_presets, onOpenPresets),
        QuickActionSpec(Icons.AutoMirrored.Filled.List, R.string.quick_filters, onOpenFilters),
        QuickActionSpec(Icons.Filled.Edit, R.string.quick_rules, onOpenUserRules),
        QuickActionSpec(Icons.Filled.Phone, R.string.quick_devices, onOpenDevices),
        QuickActionSpec(Icons.Filled.DateRange, R.string.quick_stats, onOpenStats),
        QuickActionSpec(Icons.Filled.Search, R.string.quick_log, onOpenQueryLog)
    )

    SectionCard(
        title = stringResource(R.string.home_quick_actions),
        subtitle = stringResource(R.string.home_quick_actions_sub)
    ) {
        actions.chunked(3).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { action ->
                    QuickActionTile(
                        spec = action,
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

private data class QuickActionSpec(
    val icon: ImageVector,
    val labelRes: Int,
    val onClick: () -> Unit
)

@Composable
private fun QuickActionTile(
    spec: QuickActionSpec,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = spec.onClick,
        modifier = modifier.height(84.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = spec.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(spec.labelRes),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ProtectionCard(
    enabled: Boolean,
    loading: Boolean,
    readOnly: Boolean,
    serverName: String,
    onToggle: (Boolean) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (enabled) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.errorContainer
        ),
        shape = MaterialTheme.shapes.extraLarge
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                stringResource(if (enabled) R.string.protection_on else R.string.protection_off),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                when {
                    serverName.isNotBlank() -> serverName
                    loading -> stringResource(R.string.loading_server)
                    else -> stringResource(R.string.no_dns_server)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            } else {
                Button(
                    onClick = { onToggle(!enabled) },
                    enabled = !readOnly
                ) {
                    Text(
                        stringResource(
                            if (enabled) R.string.turn_off_protection else R.string.turn_on_protection
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun QuotaCard(
    used: Long,
    limit: Long,
    fraction: Float,
    license: String,
    devicesUsed: Long,
    devicesLimit: Long,
    weeklyStats: StatsSummary?
) {
    SectionCard(
        title = stringResource(R.string.quota_title),
        subtitle = stringResource(R.string.quota_subtitle)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                used.shortCount(),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                " / ${if (limit > 0) limit.shortCount() else "∞"}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.weight(1f))
            Badge(if (license == "STARTER") stringResource(R.string.free_plan) else license)
        }
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp),
            color = when {
                fraction >= 0.95f -> MaterialTheme.colorScheme.error
                fraction >= 0.8f -> Color(0xFFF59E0B)
                else -> MaterialTheme.colorScheme.primary
            }
        )
        Spacer(Modifier.height(12.dp))
        KeyValueRow(
            stringResource(R.string.requests_used),
            "${used.withSeparators()} / ${if (limit > 0) limit.withSeparators() else "∞"}"
        )
        KeyValueRow(
            stringResource(R.string.devices_label),
            "$devicesUsed / ${if (devicesLimit > 0) devicesLimit.toString() else "∞"}"
        )
        if (weeklyStats != null && weeklyStats.queries > 0) {
            val pct = (weeklyStats.ratio * 100).toInt()
            KeyValueRow(
                stringResource(R.string.home_weekly_trend),
                stringResource(
                    R.string.home_weekly_value,
                    weeklyStats.queries.shortCount(),
                    weeklyStats.blocked.shortCount(),
                    pct
                )
            )
        }
    }
}

@Composable
private fun HealthSummaryCard(
    score: Int?,
    severity: Severity?,
    findings: List<Finding>,
    loading: Boolean,
    onOpenSheet: () -> Unit,
    onFix: (FixAction) -> Unit
) {
    SectionCard(
        title = stringResource(R.string.health_title),
        subtitle = stringResource(R.string.health_subtitle)
    ) {
        if (score == null || loading) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            return@SectionCard
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenSheet),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = when (severity) {
                    Severity.GOOD -> MaterialTheme.colorScheme.primaryContainer
                    Severity.WARNING -> MaterialTheme.colorScheme.secondaryContainer
                    else -> MaterialTheme.colorScheme.errorContainer
                },
                modifier = Modifier.size(56.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("$score", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.width(14.dp))
            Text(
                stringResource(
                    when (severity) {
                        Severity.GOOD -> R.string.health_good
                        Severity.WARNING -> R.string.health_warning
                        else -> R.string.health_critical
                    }
                ),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            if (findings.isNotEmpty()) {
                TextButton(onClick = onOpenSheet) {
                    Text(stringResource(R.string.health_see_all, findings.size))
                }
            }
        }

        val topFinding = findings.firstOrNull()
        if (topFinding != null) {
            Spacer(Modifier.height(10.dp))
            FindingRow(finding = topFinding, onFix = onFix)
        } else {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.no_findings), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HealthAuditSheet(
    score: Int?,
    severity: Severity?,
    findings: List<Finding>,
    onFix: (FixAction) -> Unit,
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.health_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (score != null) {
                    Badge(
                        text = "$score/100",
                        color = when (severity) {
                            Severity.GOOD -> MaterialTheme.colorScheme.primary
                            Severity.WARNING -> MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.error
                        }
                    )
                }
            }
            Divider()
            if (findings.isEmpty()) {
                Text(stringResource(R.string.no_findings), style = MaterialTheme.typography.bodyMedium)
            } else {
                findings.forEach { finding ->
                    FindingRow(finding = finding, onFix = onFix)
                    Divider()
                }
            }
        }
    }
}

@Composable
private fun FindingRow(
    finding: Finding,
    onFix: (FixAction) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                stringResource(findingTitle(finding.id)),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                if (finding.arg != null) {
                    stringResource(findingDetail(finding.id), finding.arg)
                } else {
                    stringResource(findingDetail(finding.id))
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (finding.fix != null && finding.fix != FixAction.None) {
            TextButton(onClick = { onFix(finding.fix) }) {
                Text(stringResource(R.string.fix))
            }
        }
    }
}

@Composable
private fun ConnectionCard(
    status: ConnectionStatus,
    privateDns: PrivateDnsState,
    checking: Boolean,
    onCheck: () -> Unit,
    onOpenNetworkSettings: () -> Unit
) {
    SectionCard(
        title = stringResource(R.string.connection_title),
        subtitle = stringResource(R.string.connection_subtitle)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val labelRes = when (status) {
                ConnectionStatus.BLOCKED -> R.string.conn_blocked
                ConnectionStatus.NOT_BLOCKED -> R.string.conn_not_blocked
                ConnectionStatus.INCONCLUSIVE -> R.string.conn_inconclusive
                ConnectionStatus.UNKNOWN -> R.string.conn_unknown
            }
            val color = when (status) {
                ConnectionStatus.BLOCKED -> MaterialTheme.colorScheme.primary
                ConnectionStatus.NOT_BLOCKED -> MaterialTheme.colorScheme.error
                ConnectionStatus.INCONCLUSIVE -> Color(0xFFF59E0B)
                ConnectionStatus.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Surface(color = color.copy(alpha = 0.14f), shape = MaterialTheme.shapes.small) {
                Text(
                    stringResource(labelRes),
                    color = color,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            if (checking) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                TextButton(onClick = onCheck) { Text(stringResource(R.string.check_again)) }
            }
        }
        if (privateDns.mode != PrivateDnsMode.UNAVAILABLE) {
            Spacer(Modifier.height(8.dp))
            val dnsText = when (privateDns.mode) {
                PrivateDnsMode.STRICT -> stringResource(
                    R.string.private_dns_strict,
                    privateDns.hostname.orEmpty()
                )
                PrivateDnsMode.AUTOMATIC -> stringResource(R.string.private_dns_auto)
                PrivateDnsMode.OFF -> stringResource(R.string.private_dns_off)
                PrivateDnsMode.UNAVAILABLE -> ""
            }
            KeyValueRow(stringResource(R.string.private_dns_label), dnsText)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onOpenNetworkSettings) {
                    Text(stringResource(R.string.open_network_settings))
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.connection_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun findingTitle(id: String): Int = when (id) {
    "protection" -> R.string.health_protection_title
    "filters" -> R.string.health_filters_title
    "safebrowsing" -> R.string.health_safebrowsing_title
    "blocking_mode" -> R.string.health_mode_title
    "rule_conflict" -> R.string.health_conflict_title
    "devices" -> R.string.health_devices_title
    "quota" -> R.string.health_quota_title
    "user_rules_off" -> R.string.health_user_rules_off_title
    "parental_bypass" -> R.string.health_parental_bypass_title
    "too_many_filters" -> R.string.health_too_many_filters_title
    "user_rules_limit" -> R.string.health_user_rules_limit_title
    "filter_overlap" -> R.string.health_filter_overlap_title
    "filter_rules_high" -> R.string.health_filter_rules_high_title
    else -> R.string.health_protection_title
}

private fun findingDetail(id: String): Int = when (id) {
    "protection" -> R.string.health_protection_detail
    "filters" -> R.string.health_filters_detail
    "safebrowsing" -> R.string.health_safebrowsing_detail
    "blocking_mode" -> R.string.health_mode_detail
    "rule_conflict" -> R.string.health_conflict_detail
    "devices" -> R.string.health_devices_detail
    "quota" -> R.string.health_quota_detail
    "user_rules_off" -> R.string.health_user_rules_off_detail
    "parental_bypass" -> R.string.health_parental_bypass_detail
    "too_many_filters" -> R.string.health_too_many_filters_detail
    "user_rules_limit" -> R.string.health_user_rules_limit_detail
    "filter_overlap" -> R.string.health_filter_overlap_detail
    "filter_rules_high" -> R.string.health_filter_rules_high_detail
    else -> R.string.health_protection_detail
}
