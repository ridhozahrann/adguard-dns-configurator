package dev.ridho.agdnsc.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.domain.model.ConnectionStatus
import dev.ridho.agdnsc.domain.model.Finding
import dev.ridho.agdnsc.domain.model.FixAction
import dev.ridho.agdnsc.domain.model.Severity
import dev.ridho.agdnsc.ui.components.Banner
import dev.ridho.agdnsc.ui.components.Badge
import dev.ridho.agdnsc.ui.components.ConfirmDialog
import dev.ridho.agdnsc.ui.components.KeyValueRow
import dev.ridho.agdnsc.ui.components.SectionCard
import dev.ridho.agdnsc.ui.components.shortCount
import dev.ridho.agdnsc.ui.components.withSeparators

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenSettings: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenQueryLog: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenPresets: () -> Unit,
    onOpenFilters: () -> Unit = {},
    onOpenUserRules: () -> Unit = {},
    onNotify: (String, (() -> Unit)?) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmProtectionOff by remember { mutableStateOf(false) }
    val protectionOffMessage = stringResource(R.string.protection_off_snackbar)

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

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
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
        if (state.noServers) {
            item { Banner(stringResource(R.string.home_no_server)) }
        }
        if (state.readOnly) {
            item { Banner(stringResource(R.string.read_only)) }
        }
        if (state.stale) {
            item {
                Column {
                    Banner(stringResource(R.string.home_stale))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = viewModel::refresh) {
                            Text(stringResource(R.string.refresh))
                        }
                    }
                }
            }
        }

        item {
            ProtectionCard(
                enabled = state.settings?.protectionEnabled ?: false,
                loading = state.loading && state.settings == null,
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
            QuotaCard(
                used = state.limits?.requests?.used ?: 0,
                limit = state.limits?.requests?.limit ?: 0,
                fraction = state.limits?.requests?.fraction ?: 0f,
                license = state.license?.type?.name ?: "—",
                devicesUsed = state.limits?.devices?.used ?: 0,
                devicesLimit = state.limits?.devices?.limit ?: 0
            )
        }

        item {
            HealthCard(
                score = state.health?.score,
                severity = state.health?.severity,
                findings = state.health?.findings.orEmpty(),
                loading = state.loading && state.settings == null,
                onFix = { action ->
                    when (action) {
                        FixAction.OpenDevices -> onOpenDevices()
                        FixAction.OpenFilters -> onOpenFilters()
                        FixAction.OpenUserRules -> onOpenUserRules()
                        else -> viewModel.applyFix(action)
                    }
                }
            )
        }

        item {
            ConnectionCard(
                status = state.connection,
                checking = state.checkingConnection,
                onCheck = viewModel::checkConnection
            )
        }

        item {
            SectionCard(
                title = stringResource(R.string.manage_server_card),
                subtitle = stringResource(R.string.manage_server_card_sub)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(onClick = onOpenSettings, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.open_settings))
                    }
                }
            }
        }

        item {
            SectionCard(
                title = stringResource(R.string.presets_title),
                subtitle = stringResource(R.string.presets_short)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onOpenPresets) {
                        Text(stringResource(R.string.presets_open))
                    }
                }
            }
        }

        item {
            SectionCard(
                title = stringResource(R.string.activity_title),
                subtitle = stringResource(R.string.activity_subtitle)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = onOpenStats, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.open_stats))
                    }
                    TextButton(onClick = onOpenQueryLog, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.open_query_log))
                    }
                    TextButton(onClick = onOpenDevices, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.open_devices))
                    }
                }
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
    devicesLimit: Long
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
    }
}

@Composable
private fun HealthCard(
    score: Int?,
    severity: Severity?,
    findings: List<Finding>,
    loading: Boolean,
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

        Row(verticalAlignment = Alignment.CenterVertically) {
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
        }

        if (findings.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.no_findings), style = MaterialTheme.typography.bodySmall)
            return@SectionCard
        }

        Spacer(Modifier.height(12.dp))
        findings.forEach { finding ->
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
    }
}

@Composable
private fun ConnectionCard(
    status: ConnectionStatus,
    checking: Boolean,
    onCheck: () -> Unit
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
        Spacer(Modifier.height(8.dp))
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
