package dev.ridho.agdnsc.feature.settings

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ridho.agdnsc.domain.model.BlockingMode
import dev.ridho.agdnsc.domain.model.ServerSettings
import dev.ridho.agdnsc.ui.components.Banner
import dev.ridho.agdnsc.ui.components.ConfirmDialog
import dev.ridho.agdnsc.ui.components.Divider
import dev.ridho.agdnsc.ui.components.KeyValueRow
import dev.ridho.agdnsc.ui.components.SectionCard
import dev.ridho.agdnsc.ui.components.ToggleRow

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings = state.settings
    var showTtlDialog by remember { mutableStateOf(false) }
    var confirmModeOff by remember { mutableStateOf(false) }

    LaunchedEffect(state.error) {
        state.error?.let {
            onMessage(it)
            viewModel.clearError()
        }
    }

    if (confirmModeOff) {
        ConfirmDialog(
            title = "Turn blocking off?",
            text = "Blocked domains load normally again, including ads, trackers, and dangerous sites.",
            confirmLabel = "Turn off",
            danger = true,
            onConfirm = {
                confirmModeOff = false
                viewModel.setBlockingMode(BlockingMode.NONE)
            },
            onDismiss = { confirmModeOff = false }
        )
    }

    if (showTtlDialog && settings != null) {
        TtlDialog(
            initial = settings.blockTtlSeconds,
            onDismiss = { showTtlDialog = false },
            onConfirm = {
                viewModel.setBlockTtlSeconds(it)
                showTtlDialog = false
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.offline) item { Banner("Offline mode: changes cannot be saved.") }
        if (state.readOnly) item { Banner("This account is read-only.") }
        if (state.stale) item { Banner("Showing saved data, refreshing...") }

        item {
            SectionCard(
                title = state.serverName.ifBlank { "Server settings" },
                subtitle = "Changes are sent to AdGuard DNS right away."
            ) {
                Text(
                    "Mode: ${if (state.advanced) "Advanced" else "Simple"}. " +
                        "You can change it in the App tab.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (settings == null) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    if (state.loading) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Settings are not available.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            return@LazyColumn
        }

        item {
            ProtectionSection(
                settings = settings,
                readOnly = state.readOnly,
                pending = state.pending,
                onToggle = viewModel::setBoolean,
                onEditTtl = { showTtlDialog = true }
            )
        }

        item {
            PrivacySection(
                settings = settings,
                advanced = state.advanced,
                readOnly = state.readOnly,
                pending = state.pending,
                onToggle = viewModel::setBoolean
            )
        }

        item {
            SafebrowsingSection(
                settings = settings,
                readOnly = state.readOnly,
                pending = state.pending,
                onToggle = viewModel::setBoolean,
                onModeChange = { mode ->
                    if (mode == BlockingMode.NONE) confirmModeOff = true
                    else viewModel.setBlockingMode(mode)
                }
            )
        }

        item {
            FilterSection(
                settings = settings,
                readOnly = state.readOnly,
                pending = state.pending,
                onToggle = viewModel::setBoolean
            )
        }

        item {
            ParentalSection(
                settings = settings,
                readOnly = state.readOnly,
                pending = state.pending,
                onToggle = viewModel::setBoolean
            )
        }

        item {
            UserRulesSection(
                settings = settings,
                readOnly = state.readOnly,
                pending = state.pending,
                onToggle = viewModel::setBoolean
            )
        }

        if (state.advanced) {
            item {
                AccessSection(
                    settings = settings,
                    readOnly = state.readOnly,
                    pending = state.pending,
                    onToggle = viewModel::setBoolean
                )
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text(
                "Filter list editor, user rule editor, parental schedule, and access lists arrive in a later release.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ProtectionSection(
    settings: ServerSettings,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onEditTtl: () -> Unit
) {
    SectionCard(title = "Protection", subtitle = "Master switch and blocked response behaviour.") {
        ToggleRow(
            title = "Block ads and trackers",
            subtitle = "Master switch for this server.",
            checked = settings.protectionEnabled,
            enabled = !readOnly,
            pending = "protection_enabled" in pending,
            badge = "Important",
            onCheckedChange = { onToggle("protection_enabled", it) }
        )
        Divider()
        KeyValueRow("Blocked response TTL", "${settings.blockTtlSeconds} seconds")
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onEditTtl, enabled = !readOnly) { Text("Edit TTL") }
        }
    }
}

@Composable
private fun PrivacySection(
    settings: ServerSettings,
    advanced: Boolean,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit
) {
    SectionCard(
        title = "Privacy and connection",
        subtitle = "Blocks data collection mechanisms from the browser and the system."
    ) {
        ToggleRow(
            title = "Block Chrome prefetch",
            subtitle = "Stops Chrome from loading links before you click them.",
            checked = settings.blockChromePrefetch,
            enabled = !readOnly,
            pending = "block_chrome_prefetch" in pending,
            onCheckedChange = { onToggle("block_chrome_prefetch", it) }
        )
        ToggleRow(
            title = "Block Firefox Canary",
            subtitle = "Blocks Firefox experimental telemetry domains.",
            checked = settings.blockFirefoxCanary,
            enabled = !readOnly,
            pending = "block_firefox_canary" in pending,
            onCheckedChange = { onToggle("block_firefox_canary", it) }
        )
        ToggleRow(
            title = "Block Private Relay",
            subtitle = "Prevents use of Apple Private Relay.",
            checked = settings.blockPrivateRelay,
            enabled = !readOnly,
            pending = "block_private_relay" in pending,
            onCheckedChange = { onToggle("block_private_relay", it) }
        )
        if (advanced) {
            Divider()
            ToggleRow(
                title = "Log client IPs",
                subtitle = "Stores IPs in the query log. Turn off for better privacy.",
                checked = settings.ipLogEnabled,
                enabled = !readOnly,
                pending = "ip_log_enabled" in pending,
                badge = "Advanced",
                onCheckedChange = { onToggle("ip_log_enabled", it) }
            )
            ToggleRow(
                title = "Auto-connect devices",
                subtitle = "Let devices connect automatically through a link.",
                checked = settings.autoConnectDevicesEnabled,
                enabled = !readOnly,
                pending = "auto_connect_devices_enabled" in pending,
                badge = "Advanced",
                onCheckedChange = { onToggle("auto_connect_devices_enabled", it) }
            )
        }
    }
}

@Composable
private fun SafebrowsingSection(
    settings: ServerSettings,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onModeChange: (BlockingMode) -> Unit
) {
    val safe = settings.safebrowsing
    SectionCard(title = "Safebrowsing", subtitle = "Protection from dangerous and fraudulent domains.") {
        ToggleRow(
            title = "Enable safebrowsing",
            subtitle = "Master switch for all security options below.",
            checked = safe.enabled,
            enabled = !readOnly,
            pending = "safebrowsing_settings.enabled" in pending,
            onCheckedChange = { onToggle("safebrowsing_settings.enabled", it) }
        )
        ToggleRow(
            title = "Block dangerous domains",
            subtitle = "Phishing, malware, and scams.",
            checked = safe.blockDangerousDomains,
            enabled = safe.enabled && !readOnly,
            pending = "safebrowsing_settings.block_dangerous_domains" in pending,
            onCheckedChange = { onToggle("safebrowsing_settings.block_dangerous_domains", it) }
        )
        ToggleRow(
            title = "Block newly registered domains",
            subtitle = "Newly registered domains are often used for fraud.",
            checked = safe.blockNrd,
            enabled = safe.enabled && !readOnly,
            pending = "safebrowsing_settings.block_nrd" in pending,
            onCheckedChange = { onToggle("safebrowsing_settings.block_nrd", it) }
        )
        ToggleRow(
            title = "Homoglyph protection (IDN)",
            subtitle = "Stops domains that look like other letters or characters.",
            checked = safe.homoglyph,
            enabled = safe.enabled && !readOnly,
            pending = "safebrowsing_settings.homoglyph_protection_enabled" in pending,
            onCheckedChange = { onToggle("safebrowsing_settings.homoglyph_protection_enabled", it) }
        )
        ToggleRow(
            title = "Typosquatting protection",
            subtitle = "Stops misspelled domains that look like popular sites.",
            checked = safe.typosquatting,
            enabled = safe.enabled && !readOnly,
            pending = "safebrowsing_settings.typosquatting_protection_enabled" in pending,
            onCheckedChange = { onToggle("safebrowsing_settings.typosquatting_protection_enabled", it) }
        )

        Divider()
        Text(
            "Blocking mode",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 4.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BlockingMode.entries
                .filter { it != BlockingMode.UNKNOWN && it != BlockingMode.CUSTOM_IP }
                .forEach { mode ->
                    FilterChip(
                        selected = settings.blockingMode.mode == mode,
                        onClick = { onModeChange(mode) },
                        enabled = !readOnly,
                        label = { Text(blockingModeLabel(mode)) }
                    )
                }
        }
    }
}

private fun blockingModeLabel(mode: BlockingMode): String = when (mode) {
    BlockingMode.NONE -> "Off"
    BlockingMode.NULL_IP -> "Null IP"
    BlockingMode.REFUSED -> "Refused"
    BlockingMode.NXDOMAIN -> "NXDOMAIN"
    BlockingMode.CUSTOM_IP -> "Custom IP"
    BlockingMode.UNKNOWN -> "—"
}

@Composable
private fun FilterSection(
    settings: ServerSettings,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit
) {
    val filters = settings.filterLists
    val active = filters.filters.count { it.enabled }
    SectionCard(title = "Filter lists", subtitle = "Filter lists that are active on this server.") {
        ToggleRow(
            title = "Enable all filters",
            subtitle = "Master switch for filter lists.",
            checked = filters.enabled,
            enabled = !readOnly,
            pending = "filter_lists_settings.enabled" in pending,
            onCheckedChange = { onToggle("filter_lists_settings.enabled", it) }
        )
        Divider()
        KeyValueRow("Installed filters", "${filters.filters.size}")
        KeyValueRow("Active filters", "$active")
        if (filters.filters.isEmpty()) {
            Text(
                "No filter is installed yet. Filter management arrives in a later release.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

@Composable
private fun ParentalSection(
    settings: ServerSettings,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit
) {
    val parental = settings.parental
    SectionCard(title = "Parental control", subtitle = "Content control and safe search.") {
        ToggleRow(
            title = "Enable parental control",
            subtitle = "Master switch for all options below.",
            checked = parental.enabled,
            enabled = !readOnly,
            pending = "parental_control_settings.enabled" in pending,
            onCheckedChange = { onToggle("parental_control_settings.enabled", it) }
        )
        ToggleRow(
            title = "Block adult content",
            subtitle = "Blocks sites for age 18+.",
            checked = parental.blockAdult,
            enabled = parental.enabled && !readOnly,
            pending = "parental_control_settings.block_adult_websites_enabled" in pending,
            onCheckedChange = { onToggle("parental_control_settings.block_adult_websites_enabled", it) }
        )
        ToggleRow(
            title = "Search engine safe search",
            subtitle = "Forces safe results on supported search engines.",
            checked = parental.enginesSafeSearch,
            enabled = parental.enabled && !readOnly,
            pending = "parental_control_settings.engines_safe_search_enabled" in pending,
            onCheckedChange = { onToggle("parental_control_settings.engines_safe_search_enabled", it) }
        )
        ToggleRow(
            title = "YouTube safe search",
            subtitle = "Filters videos that are not suitable for children.",
            checked = parental.youtubeSafeSearch,
            enabled = parental.enabled && !readOnly,
            pending = "parental_control_settings.youtube_safe_search_enabled" in pending,
            onCheckedChange = { onToggle("parental_control_settings.youtube_safe_search_enabled", it) }
        )
        if (parental.blockedServices.isNotEmpty()) {
            Divider()
            KeyValueRow("Blocked services", "${parental.blockedServices.count { it.enabled }}")
        }
        if (parental.schedule.isNotEmpty()) {
            KeyValueRow("Schedule", "Configured")
        }
    }
}

@Composable
private fun UserRulesSection(
    settings: ServerSettings,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit
) {
    SectionCard(title = "User rules", subtitle = "Allow or block specific domains (AdGuard syntax).") {
        ToggleRow(
            title = "Enable user rules",
            subtitle = "Turn off for a while without deleting the rules.",
            checked = settings.userRules.enabled,
            enabled = !readOnly,
            pending = "user_rules_settings.enabled" in pending,
            onCheckedChange = { onToggle("user_rules_settings.enabled", it) }
        )
        Divider()
        KeyValueRow("Rule count", "${settings.userRules.rules.size}")
        Text(
            "The rule editor arrives in a later release (M2).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
private fun AccessSection(
    settings: ServerSettings,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit
) {
    val access = settings.access
    SectionCard(
        title = "Access settings",
        subtitle = "Limit which clients may use this server."
    ) {
        ToggleRow(
            title = "Enable access settings",
            subtitle = "Set the list of allowed and blocked clients.",
            checked = access.enabled,
            enabled = !readOnly,
            pending = "access_settings.enabled" in pending,
            onCheckedChange = { onToggle("access_settings.enabled", it) }
        )
        ToggleRow(
            title = "Block known scanners",
            subtitle = "Rejects requests from public DNS scanners.",
            checked = access.blockKnownScanners,
            enabled = access.enabled && !readOnly,
            pending = "access_settings.block_known_scanners" in pending,
            onCheckedChange = { onToggle("access_settings.block_known_scanners", it) }
        )
        Divider()
        KeyValueRow("Allowed clients", "${access.allowedClients.size}")
        KeyValueRow("Blocked clients", "${access.blockedClients.size}")
        KeyValueRow("Blocked domain rules", "${access.blockedDomainRules.size}")
    }
}

@Composable
private fun TtlDialog(
    initial: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var value by remember { mutableStateOf(initial.toString()) }
    val parsed = value.toIntOrNull()
    val valid = parsed != null && parsed in 0..3600

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Blocked response TTL") },
        text = {
            Column {
                Text(
                    "How many seconds clients cache a blocked response (0–3600).",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it.filter(Char::isDigit).take(5) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = !valid,
                    label = { Text("Seconds") }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { parsed?.let(onConfirm) }, enabled = valid) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
