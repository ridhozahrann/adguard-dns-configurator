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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.domain.model.BlockingMode
import dev.ridho.agdnsc.domain.model.ServerSettings
import dev.ridho.agdnsc.ui.components.Banner
import dev.ridho.agdnsc.ui.components.ChipRow
import dev.ridho.agdnsc.ui.components.ConfirmDialog
import dev.ridho.agdnsc.ui.components.Divider
import dev.ridho.agdnsc.ui.components.KeyValueRow
import dev.ridho.agdnsc.ui.components.SectionCard
import dev.ridho.agdnsc.ui.components.ToggleRow

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenFilters: () -> Unit,
    onOpenRules: () -> Unit,
    onOpenServices: () -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenAccess: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings = state.settings
    var showTtlDialog by remember { mutableStateOf(false) }
    var confirmModeOff by remember { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf("") }

    // Kata kunci per kartu. Kartu yang tidak cocok dengan pencarian disembunyikan.
    val protectionKeys = listOf(
        stringResource(R.string.protection_title),
        stringResource(R.string.block_ads),
        stringResource(R.string.ttl_label)
    )
    val privacyKeys = listOf(
        stringResource(R.string.privacy_title),
        stringResource(R.string.chrome_prefetch),
        stringResource(R.string.firefox_canary),
        stringResource(R.string.private_relay),
        stringResource(R.string.ip_log),
        stringResource(R.string.auto_connect)
    )
    val safebrowsingKeys = listOf(
        stringResource(R.string.safebrowsing_title),
        stringResource(R.string.enable_safebrowsing),
        stringResource(R.string.block_dangerous),
        stringResource(R.string.block_nrd),
        stringResource(R.string.homoglyph),
        stringResource(R.string.typosquatting),
        stringResource(R.string.blocking_mode)
    )
    val filterKeys = listOf(
        stringResource(R.string.filters_title),
        stringResource(R.string.enable_all_filters),
        stringResource(R.string.installed_filters)
    )
    val parentalKeys = listOf(
        stringResource(R.string.parental_title),
        stringResource(R.string.enable_parental),
        stringResource(R.string.block_adult),
        stringResource(R.string.safe_search),
        stringResource(R.string.youtube_safe)
    )
    val rulesKeys = listOf(
        stringResource(R.string.user_rules_title),
        stringResource(R.string.enable_user_rules),
        stringResource(R.string.rule_count)
    )
    val accessKeys = listOf(
        stringResource(R.string.access_title),
        stringResource(R.string.enable_access),
        stringResource(R.string.block_scanners),
        stringResource(R.string.allowed_clients)
    )
    val needle = search.trim().lowercase()
    val anyCardVisible = needle.isEmpty() || listOf(
        protectionKeys, privacyKeys, safebrowsingKeys, filterKeys,
        parentalKeys, rulesKeys, accessKeys
    ).any { keys -> keys.any { it.lowercase().contains(needle) } }

    LaunchedEffect(state.error) {
        state.error?.let {
            onMessage(it)
            viewModel.clearError()
        }
    }

    if (confirmModeOff) {
        ConfirmDialog(
            title = stringResource(R.string.confirm_mode_off_title),
            text = stringResource(R.string.confirm_mode_off_text),
            confirmLabel = stringResource(R.string.turn_off),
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
        if (state.offline) item { Banner(stringResource(R.string.settings_offline)) }
        if (state.readOnly) item { Banner(stringResource(R.string.read_only)) }
        if (state.stale) item { Banner(stringResource(R.string.settings_stale)) }

        item {
            val modeLabel = stringResource(
                if (state.advanced) R.string.mode_advanced else R.string.mode_simple
            )
            SectionCard(
                title = state.serverName.ifBlank { stringResource(R.string.settings_server_title) },
                subtitle = stringResource(R.string.settings_subtitle)
            ) {
                Text(
                    stringResource(R.string.settings_mode, modeLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!state.advanced) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.settings_simple_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onOpenAppSettings) {
                        Text(stringResource(R.string.settings_open_app))
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text(stringResource(R.string.settings_search)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (settings == null) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    if (state.loading) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    } else {
                        Text(
                            stringResource(R.string.settings_unavailable),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            return@LazyColumn
        }

        showCard(protectionKeys, needle) {
            ProtectionSection(
                settings = settings,
                readOnly = state.readOnly,
                pending = state.pending,
                onToggle = viewModel::setBoolean,
                onEditTtl = { showTtlDialog = true }
            )
        }

        if (state.advanced) {
            showCard(privacyKeys, needle) {
                PrivacySection(
                    settings = settings,
                    advanced = true,
                    readOnly = state.readOnly,
                    pending = state.pending,
                    onToggle = viewModel::setBoolean
                )
            }

            showCard(safebrowsingKeys, needle) {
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
        }

        showCard(filterKeys, needle) {
            FilterSection(
                settings = settings,
                readOnly = state.readOnly,
                pending = state.pending,
                onToggle = viewModel::setBoolean,
                onOpenFilters = onOpenFilters
            )
        }

        if (state.advanced) {
            showCard(parentalKeys, needle) {
                ParentalSection(
                    settings = settings,
                    readOnly = state.readOnly,
                    pending = state.pending,
                    onToggle = viewModel::setBoolean,
                    onOpenServices = onOpenServices,
                    onOpenSchedule = onOpenSchedule,
                    onOpenCategories = onOpenCategories
                )
            }

            showCard(rulesKeys, needle) {
                UserRulesSection(
                    settings = settings,
                    readOnly = state.readOnly,
                    pending = state.pending,
                    onToggle = viewModel::setBoolean,
                    onOpenRules = onOpenRules
                )
            }

            showCard(accessKeys, needle) {
                AccessSection(
                    settings = settings,
                    readOnly = state.readOnly,
                    pending = state.pending,
                    onToggle = viewModel::setBoolean,
                    onOpenAccess = onOpenAccess
                )
            }
        } else {
            showCard(filterKeys + rulesKeys, needle) {
                SimpleSummarySection(
                    settings = settings,
                    onOpenFilters = onOpenFilters,
                    onOpenRules = onOpenRules,
                    onOpenServices = onOpenServices,
                    onOpenSchedule = onOpenSchedule,
                    onOpenCategories = onOpenCategories
                )
            }
        }

        if (!anyCardVisible) {
            item {
                Text(
                    stringResource(R.string.settings_no_match),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.later_note),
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
    SectionCard(
        title = stringResource(R.string.protection_title),
        subtitle = stringResource(R.string.protection_subtitle)
    ) {
        ToggleRow(
            title = stringResource(R.string.block_ads),
            subtitle = stringResource(R.string.block_ads_sub),
            checked = settings.protectionEnabled,
            enabled = !readOnly,
            pending = "protection_enabled" in pending,
            badge = stringResource(R.string.important),
            onCheckedChange = { onToggle("protection_enabled", it) }
        )
        Divider()
        KeyValueRow(
            stringResource(R.string.ttl_label),
            stringResource(R.string.ttl_value, settings.blockTtlSeconds)
        )
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onEditTtl, enabled = !readOnly) {
                Text(stringResource(R.string.edit_ttl))
            }
        }
    }
}

@Composable
private fun SimpleSummarySection(
    settings: ServerSettings,
    onOpenFilters: () -> Unit,
    onOpenRules: () -> Unit,
    onOpenServices: () -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenCategories: () -> Unit
) {
    val on = stringResource(R.string.state_on)
    val off = stringResource(R.string.state_off)
    val activeFilters = settings.filterLists.filters.count { it.enabled }
    SectionCard(
        title = stringResource(R.string.settings_quick_summary),
        subtitle = stringResource(R.string.settings_quick_summary_sub)
    ) {
        KeyValueRow(
            stringResource(R.string.protection_title),
            if (settings.protectionEnabled) on else off
        )
        KeyValueRow(
            stringResource(R.string.filters_title),
            "$activeFilters / ${settings.filterLists.filters.size}"
        )
        KeyValueRow(
            stringResource(R.string.summary_safebrowsing),
            if (settings.safebrowsing.enabled) on else off
        )
        KeyValueRow(
            stringResource(R.string.parental_title),
            if (settings.parental.enabled) on else off
        )
        KeyValueRow(
            stringResource(R.string.user_rules_title),
            if (settings.userRules.enabled) on else off
        )
        Divider()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onOpenFilters) {
                Text(stringResource(R.string.manage_filters))
            }
            TextButton(onClick = onOpenServices) {
                Text(stringResource(R.string.manage_services))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onOpenSchedule) {
                Text(stringResource(R.string.set_schedule))
            }
            TextButton(onClick = onOpenCategories) {
                Text(stringResource(R.string.manage_categories))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onOpenRules) {
                Text(stringResource(R.string.edit_rules))
            }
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
        title = stringResource(R.string.privacy_title),
        subtitle = stringResource(R.string.privacy_subtitle)
    ) {
        ToggleRow(
            title = stringResource(R.string.chrome_prefetch),
            subtitle = stringResource(R.string.chrome_prefetch_sub),
            checked = settings.blockChromePrefetch,
            enabled = !readOnly,
            pending = "block_chrome_prefetch" in pending,
            onCheckedChange = { onToggle("block_chrome_prefetch", it) }
        )
        ToggleRow(
            title = stringResource(R.string.firefox_canary),
            subtitle = stringResource(R.string.firefox_canary_sub),
            checked = settings.blockFirefoxCanary,
            enabled = !readOnly,
            pending = "block_firefox_canary" in pending,
            onCheckedChange = { onToggle("block_firefox_canary", it) }
        )
        ToggleRow(
            title = stringResource(R.string.private_relay),
            subtitle = stringResource(R.string.private_relay_sub),
            checked = settings.blockPrivateRelay,
            enabled = !readOnly,
            pending = "block_private_relay" in pending,
            onCheckedChange = { onToggle("block_private_relay", it) }
        )
        if (advanced) {
            Divider()
            ToggleRow(
                title = stringResource(R.string.ip_log),
                subtitle = stringResource(R.string.ip_log_sub),
                checked = settings.ipLogEnabled,
                enabled = !readOnly,
                pending = "ip_log_enabled" in pending,
                badge = stringResource(R.string.advanced_badge),
                onCheckedChange = { onToggle("ip_log_enabled", it) }
            )
            ToggleRow(
                title = stringResource(R.string.auto_connect),
                subtitle = stringResource(R.string.auto_connect_sub),
                checked = settings.autoConnectDevicesEnabled,
                enabled = !readOnly,
                pending = "auto_connect_devices_enabled" in pending,
                badge = stringResource(R.string.advanced_badge),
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
    SectionCard(
        title = stringResource(R.string.safebrowsing_title),
        subtitle = stringResource(R.string.safebrowsing_subtitle)
    ) {
        ToggleRow(
            title = stringResource(R.string.enable_safebrowsing),
            subtitle = stringResource(R.string.enable_safebrowsing_sub),
            checked = safe.enabled,
            enabled = !readOnly,
            pending = "safebrowsing_settings.enabled" in pending,
            onCheckedChange = { onToggle("safebrowsing_settings.enabled", it) }
        )
        ToggleRow(
            title = stringResource(R.string.block_dangerous),
            subtitle = stringResource(R.string.block_dangerous_sub),
            checked = safe.blockDangerousDomains,
            enabled = safe.enabled && !readOnly,
            pending = "safebrowsing_settings.block_dangerous_domains" in pending,
            onCheckedChange = { onToggle("safebrowsing_settings.block_dangerous_domains", it) }
        )
        ToggleRow(
            title = stringResource(R.string.block_nrd),
            subtitle = stringResource(R.string.block_nrd_sub),
            checked = safe.blockNrd,
            enabled = safe.enabled && !readOnly,
            pending = "safebrowsing_settings.block_nrd" in pending,
            onCheckedChange = { onToggle("safebrowsing_settings.block_nrd", it) }
        )
        ToggleRow(
            title = stringResource(R.string.homoglyph),
            subtitle = stringResource(R.string.homoglyph_sub),
            checked = safe.homoglyph,
            enabled = safe.enabled && !readOnly,
            pending = "safebrowsing_settings.homoglyph_protection_enabled" in pending,
            onCheckedChange = { onToggle("safebrowsing_settings.homoglyph_protection_enabled", it) }
        )
        ToggleRow(
            title = stringResource(R.string.typosquatting),
            subtitle = stringResource(R.string.typosquatting_sub),
            checked = safe.typosquatting,
            enabled = safe.enabled && !readOnly,
            pending = "safebrowsing_settings.typosquatting_protection_enabled" in pending,
            onCheckedChange = { onToggle("safebrowsing_settings.typosquatting_protection_enabled", it) }
        )

        Divider()
        Text(
            stringResource(R.string.blocking_mode),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 4.dp)
        )
        ChipRow(modifier = Modifier.padding(top = 6.dp)) {
            BlockingMode.entries
                .filter { it != BlockingMode.UNKNOWN && it != BlockingMode.CUSTOM_IP }
                .forEach { mode ->
                    FilterChip(
                        selected = settings.blockingMode.mode == mode,
                        onClick = { onModeChange(mode) },
                        enabled = !readOnly,
                        label = { Text(stringResource(blockingModeLabel(mode))) }
                    )
                }
        }
    }
}

/** Tambah kartu hanya jika kata kuncinya cocok dengan pencarian. */
private fun androidx.compose.foundation.lazy.LazyListScope.showCard(
    keys: List<String>,
    needle: String,
    content: @Composable () -> Unit
) {
    if (needle.isEmpty() || keys.any { it.lowercase().contains(needle) }) item { content() }
}

private fun blockingModeLabel(mode: BlockingMode): Int = when (mode) {
    BlockingMode.NONE -> R.string.mode_off
    BlockingMode.NULL_IP -> R.string.mode_null_ip
    BlockingMode.REFUSED -> R.string.mode_refused
    BlockingMode.NXDOMAIN -> R.string.mode_nxdomain
    BlockingMode.CUSTOM_IP -> R.string.mode_null_ip
    BlockingMode.UNKNOWN -> R.string.no_value
}

@Composable
private fun FilterSection(
    settings: ServerSettings,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onOpenFilters: () -> Unit
) {
    val filters = settings.filterLists
    val active = filters.filters.count { it.enabled }
    SectionCard(
        title = stringResource(R.string.filters_title),
        subtitle = stringResource(R.string.filters_subtitle)
    ) {
        ToggleRow(
            title = stringResource(R.string.enable_all_filters),
            subtitle = stringResource(R.string.enable_all_filters_sub),
            checked = filters.enabled,
            enabled = !readOnly,
            pending = "filter_lists_settings.enabled" in pending,
            onCheckedChange = { onToggle("filter_lists_settings.enabled", it) }
        )
        Divider()
        KeyValueRow(stringResource(R.string.installed_filters), "${filters.filters.size}")
        KeyValueRow(stringResource(R.string.active_filters), "$active")
        if (filters.filters.isEmpty()) {
            Text(
                stringResource(R.string.no_filters),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onOpenFilters) {
                Text(stringResource(R.string.manage_filters))
            }
        }
    }
}

@Composable
private fun ParentalSection(
    settings: ServerSettings,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onOpenServices: () -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenCategories: () -> Unit
) {
    val parental = settings.parental
    SectionCard(
        title = stringResource(R.string.parental_title),
        subtitle = stringResource(R.string.parental_subtitle)
    ) {
        ToggleRow(
            title = stringResource(R.string.enable_parental),
            subtitle = stringResource(R.string.enable_parental_sub),
            checked = parental.enabled,
            enabled = !readOnly,
            pending = "parental_control_settings.enabled" in pending,
            onCheckedChange = { onToggle("parental_control_settings.enabled", it) }
        )
        ToggleRow(
            title = stringResource(R.string.block_adult),
            subtitle = stringResource(R.string.block_adult_sub),
            checked = parental.blockAdult,
            enabled = parental.enabled && !readOnly,
            pending = "parental_control_settings.block_adult_websites_enabled" in pending,
            onCheckedChange = { onToggle("parental_control_settings.block_adult_websites_enabled", it) }
        )
        ToggleRow(
            title = stringResource(R.string.safe_search),
            subtitle = stringResource(R.string.safe_search_sub),
            checked = parental.enginesSafeSearch,
            enabled = parental.enabled && !readOnly,
            pending = "parental_control_settings.engines_safe_search_enabled" in pending,
            onCheckedChange = { onToggle("parental_control_settings.engines_safe_search_enabled", it) }
        )
        ToggleRow(
            title = stringResource(R.string.youtube_safe),
            subtitle = stringResource(R.string.youtube_safe_sub),
            checked = parental.youtubeSafeSearch,
            enabled = parental.enabled && !readOnly,
            pending = "parental_control_settings.youtube_safe_search_enabled" in pending,
            onCheckedChange = { onToggle("parental_control_settings.youtube_safe_search_enabled", it) }
        )
        if (parental.blockedServices.isNotEmpty()) {
            Divider()
            KeyValueRow(
                stringResource(R.string.blocked_services),
                "${parental.blockedServices.count { it.enabled }}"
            )
        }
        if (parental.schedule.isNotEmpty()) {
            KeyValueRow(stringResource(R.string.schedule), stringResource(R.string.configured))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onOpenServices) {
                Text(stringResource(R.string.manage_services))
            }
            TextButton(onClick = onOpenSchedule) {
                Text(stringResource(R.string.set_schedule))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onOpenCategories) {
                Text(stringResource(R.string.manage_categories))
            }
        }
    }
}

@Composable
private fun UserRulesSection(
    settings: ServerSettings,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onOpenRules: () -> Unit
) {
    SectionCard(
        title = stringResource(R.string.user_rules_title),
        subtitle = stringResource(R.string.user_rules_subtitle)
    ) {
        ToggleRow(
            title = stringResource(R.string.enable_user_rules),
            subtitle = stringResource(R.string.enable_user_rules_sub),
            checked = settings.userRules.enabled,
            enabled = !readOnly,
            pending = "user_rules_settings.enabled" in pending,
            onCheckedChange = { onToggle("user_rules_settings.enabled", it) }
        )
        Divider()
        KeyValueRow(stringResource(R.string.rule_count), "${settings.userRules.rules.size}")
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onOpenRules) {
                Text(stringResource(R.string.edit_rules))
            }
        }
    }
}

@Composable
private fun AccessSection(
    settings: ServerSettings,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onOpenAccess: () -> Unit
) {
    val access = settings.access
    SectionCard(
        title = stringResource(R.string.access_title),
        subtitle = stringResource(R.string.access_subtitle)
    ) {
        ToggleRow(
            title = stringResource(R.string.enable_access),
            subtitle = stringResource(R.string.enable_access_sub),
            checked = access.enabled,
            enabled = !readOnly,
            pending = "access_settings.enabled" in pending,
            onCheckedChange = { onToggle("access_settings.enabled", it) }
        )
        ToggleRow(
            title = stringResource(R.string.block_scanners),
            subtitle = stringResource(R.string.block_scanners_sub),
            checked = access.blockKnownScanners,
            enabled = access.enabled && !readOnly,
            pending = "access_settings.block_known_scanners" in pending,
            onCheckedChange = { onToggle("access_settings.block_known_scanners", it) }
        )
        Divider()
        KeyValueRow(stringResource(R.string.allowed_clients), "${access.allowedClients.size}")
        KeyValueRow(stringResource(R.string.blocked_clients), "${access.blockedClients.size}")
        KeyValueRow(stringResource(R.string.blocked_domain_rules), "${access.blockedDomainRules.size}")
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onOpenAccess) {
                Text(stringResource(R.string.manage_access))
            }
        }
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
        title = { Text(stringResource(R.string.ttl_dialog_title)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.ttl_dialog_text),
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it.filter(Char::isDigit).take(5) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = !valid,
                    label = { Text(stringResource(R.string.seconds)) }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { parsed?.let(onConfirm) }, enabled = valid) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
