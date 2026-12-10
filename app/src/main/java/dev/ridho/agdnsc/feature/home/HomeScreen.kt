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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    onNotify: (String, (() -> Unit)?) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmProtectionOff by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.checkConnection()
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                HomeEvent.ProtectionTurnedOff -> onNotify(
                    "Protection is off. Devices on this server are not filtered.",
                    { viewModel.setProtection(true) }
                )
            }
        }
    }

    if (confirmProtectionOff) {
        ConfirmDialog(
            title = "Turn protection off?",
            text = "All devices on this server stop filtering ads, trackers, and dangerous sites " +
                "until you turn protection back on.",
            confirmLabel = "Turn off",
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
                        TextButton(onClick = viewModel::clearError) { Text("Dismiss") }
                    }
                }
            }
        }
        if (state.offline) {
            item { Banner("Offline mode: showing the last saved data.") }
        }
        if (state.noServers) {
            item {
                Banner(
                    "This account has no DNS server yet. Create one in the AdGuard DNS dashboard, " +
                        "then refresh the data."
                )
            }
        }
        if (state.readOnly) {
            item { Banner("This account is read-only.") }
        }
        if (state.stale) {
            item {
                Column {
                    Banner("Data may be out of date.")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = viewModel::refresh) { Text("Refresh") }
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
                onFix = viewModel::applyFix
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
            SectionCard(title = "Manage server", subtitle = "All settings are in the Settings tab.") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(onClick = onOpenSettings, modifier = Modifier.weight(1f)) {
                        Text("Open all settings")
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(8.dp))
            Text(
                "This app is not affiliated with AdGuard. The connection check can differ if you use a VPN or DoH in the browser.",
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
                if (enabled) "Protection on" else "Protection off",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                when {
                    serverName.isNotBlank() -> serverName
                    loading -> "Loading server..."
                    else -> "No DNS server"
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
                    Text(if (enabled) "Turn protection off" else "Turn protection on")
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
        title = "Monthly quota",
        subtitle = "Request limit for your account plan."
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
            Badge(if (license == "STARTER") "Free" else license)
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
        KeyValueRow("Requests used", "${used.withSeparators()} / ${if (limit > 0) limit.withSeparators() else "∞"}")
        KeyValueRow("Devices", "$devicesUsed / ${if (devicesLimit > 0) devicesLimit.toString() else "∞"}")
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
    SectionCard(title = "Configuration health", subtitle = "Local audit of this server settings.") {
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
                when (severity) {
                    Severity.GOOD -> "Your configuration looks good."
                    Severity.WARNING -> "A few things can be improved."
                    else -> "The configuration is risky. Fix the findings below."
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
        }

        if (findings.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("No findings.", style = MaterialTheme.typography.bodySmall)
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
                    Text(finding.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(
                        finding.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (finding.fix != null && finding.fix != FixAction.None) {
                    TextButton(onClick = { onFix(finding.fix) }) { Text("Fix") }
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
    SectionCard(title = "DNS connection check", subtitle = "Tests whether this device uses AdGuard DNS.") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val (label, color) = when (status) {
                ConnectionStatus.BLOCKED -> "AdGuard DNS is active" to MaterialTheme.colorScheme.primary
                ConnectionStatus.NOT_BLOCKED -> "Not using AdGuard DNS" to MaterialTheme.colorScheme.error
                ConnectionStatus.INCONCLUSIVE -> "Inconclusive" to Color(0xFFF59E0B)
                ConnectionStatus.UNKNOWN -> "Not checked yet" to MaterialTheme.colorScheme.onSurfaceVariant
            }
            Surface(color = color.copy(alpha = 0.14f), shape = MaterialTheme.shapes.small) {
                Text(
                    label,
                    color = color,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            if (checking) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                TextButton(onClick = onCheck) { Text("Check again") }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "The test uses the system resolver. A VPN, DoH in the browser, or per-app DNS can change the result.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
