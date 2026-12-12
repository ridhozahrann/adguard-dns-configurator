package dev.ridho.agdnsc.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import dev.ridho.agdnsc.domain.model.DnsServer
import dev.ridho.agdnsc.domain.model.ServerSettings
import dev.ridho.agdnsc.ui.components.Banner
import dev.ridho.agdnsc.ui.components.ChipRow
import dev.ridho.agdnsc.ui.components.ConfirmDialog
import dev.ridho.agdnsc.ui.components.Divider
import dev.ridho.agdnsc.ui.components.ExpandableSectionCard
import dev.ridho.agdnsc.ui.components.KeyValueRow
import dev.ridho.agdnsc.ui.components.SectionCard
import dev.ridho.agdnsc.ui.components.ToggleRow

/** Status lipat satu kartu pengaturan. */
private data class Expander(
    val expanded: Boolean,
    val highlighted: Boolean,
    val summary: String?,
    val onToggle: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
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
    var copyOpen by remember { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf("") }
    // Kartu yang terbuka disimpan sebagai teks agar tetap terbuka setelah rotasi.
    var expandedCsv by rememberSaveable { mutableStateOf("protection") }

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

    val expandedKeys = remember(expandedCsv) {
        expandedCsv.split(',').filter { it.isNotEmpty() }.toSet()
    }
    val toggleExpanded: (String) -> Unit = { key ->
        expandedCsv = if (key in expandedKeys) (expandedKeys - key).joinToString(",")
        else (expandedKeys + key).joinToString(",")
    }

    val on = stringResource(R.string.state_on)
    val off = stringResource(R.string.state_off)
    val protectionSummary = settings?.let { if (it.protectionEnabled) on else off }
    val privacyFlags = settings?.let {
        listOf(
            it.blockChromePrefetch, it.blockFirefoxCanary, it.blockPrivateRelay,
            it.ipLogEnabled, it.autoConnectDevicesEnabled
        )
    }.orEmpty()
    val privacySummary = stringResource(
        R.string.settings_switches_summary,
        privacyFlags.count { flag -> flag },
        if (state.advanced) privacyFlags.size else 3
    )
    val safebrowsingSummary = settings?.let { if (it.safebrowsing.enabled) on else off }
    val filtersSummary = settings?.let {
        "${it.filterLists.filters.count { item -> item.enabled }} / ${it.filterLists.filters.size}"
    }
    val parentalSummary = settings?.let { if (it.parental.enabled) on else off }
    val rulesSummary = settings?.let { "${it.userRules.rules.size}" }
    val accessSummary = settings?.let { if (it.access.enabled) on else off }

    LaunchedEffect(state.error) {
        state.error?.let {
            onMessage(it)
            viewModel.clearError()
        }
    }

    LaunchedEffect(state.message) {
        state.message?.let {
            onMessage(it)
            viewModel.clearMessage()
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

    if (copyOpen) {
        CopySettingsDialog(
            servers = state.servers.filter { it.id != state.serverId },
            copying = state.copying,
            onApply = { ids ->
                viewModel.copySettingsTo(ids)
                copyOpen = false
            },
            onDismiss = { copyOpen = false }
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

    PullToRefreshBox(
        isRefreshing = state.loading,
        onRefresh = viewModel::refresh,
        modifier = modifier.fillMaxWidth()
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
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
                    TextButton(
                        onClick = { copyOpen = true },
                        enabled = !state.readOnly && !state.copying
                    ) {
                        Text(stringResource(R.string.settings_copy_title))
                    }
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

        showCard("protection", protectionKeys, needle, expandedKeys, toggleExpanded, protectionSummary) { card ->
            ProtectionSection(
                card = card,
                settings = settings,
                readOnly = state.readOnly,
                pending = state.pending,
                onToggle = viewModel::setBoolean,
                onEditTtl = { showTtlDialog = true }
            )
        }

        if (state.advanced) {
            showCard("privacy", privacyKeys, needle, expandedKeys, toggleExpanded, privacySummary) { card ->
                PrivacySection(
                    card = card,
                    settings = settings,
                    advanced = true,
                    readOnly = state.readOnly,
                    pending = state.pending,
                    onToggle = viewModel::setBoolean
                )
            }

            showCard("safebrowsing", safebrowsingKeys, needle, expandedKeys, toggleExpanded, safebrowsingSummary) { card ->
                SafebrowsingSection(
                    card = card,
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

        showCard("filters", filterKeys, needle, expandedKeys, toggleExpanded, filtersSummary) { card ->
            FilterSection(
                card = card,
                settings = settings,
                readOnly = state.readOnly,
                pending = state.pending,
                onToggle = viewModel::setBoolean,
                onOpenFilters = onOpenFilters
            )
        }

        if (state.advanced) {
            showCard("parental", parentalKeys, needle, expandedKeys, toggleExpanded, parentalSummary) { card ->
                ParentalSection(
                    card = card,
                    settings = settings,
                    readOnly = state.readOnly,
                    pending = state.pending,
                    onToggle = viewModel::setBoolean,
                    onOpenServices = onOpenServices,
                    onOpenSchedule = onOpenSchedule,
                    onOpenCategories = onOpenCategories
                )
            }

            showCard("rules", rulesKeys, needle, expandedKeys, toggleExpanded, rulesSummary) { card ->
                UserRulesSection(
                    card = card,
                    settings = settings,
                    readOnly = state.readOnly,
                    pending = state.pending,
                    onToggle = viewModel::setBoolean,
                    onOpenRules = onOpenRules
                )
            }

            showCard("access", accessKeys, needle, expandedKeys, toggleExpanded, accessSummary) { card ->
                AccessSection(
                    card = card,
                    settings = settings,
                    readOnly = state.readOnly,
                    pending = state.pending,
                    onToggle = viewModel::setBoolean,
                    onOpenAccess = onOpenAccess
                )
            }
        } else {
            showCard("summary", filterKeys + rulesKeys, needle, expandedKeys, toggleExpanded, null) { card ->
                SimpleSummarySection(
                    card = card,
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
}

@Composable
private fun ProtectionSection(
    card: Expander,
    settings: ServerSettings,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onEditTtl: () -> Unit
) {
    ExpandableSectionCard(
        title = stringResource(R.string.protection_title),
        subtitle = stringResource(R.string.protection_subtitle),
        summary = card.summary,
        expanded = card.expanded,
        highlighted = card.highlighted,
        onToggle = card.onToggle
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
    card: Expander,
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
    ExpandableSectionCard(
        title = stringResource(R.string.settings_quick_summary),
        subtitle = stringResource(R.string.settings_quick_summary_sub),
        summary = card.summary,
        expanded = card.expanded,
        highlighted = card.highlighted,
        onToggle = card.onToggle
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
    card: Expander,
    settings: ServerSettings,
    advanced: Boolean,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit
) {
    ExpandableSectionCard(
        title = stringResource(R.string.privacy_title),
        subtitle = stringResource(R.string.privacy_subtitle),
        summary = card.summary,
        expanded = card.expanded,
        highlighted = card.highlighted,
        onToggle = card.onToggle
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
    card: Expander,
    settings: ServerSettings,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onModeChange: (BlockingMode) -> Unit
) {
    val safe = settings.safebrowsing
    ExpandableSectionCard(
        title = stringResource(R.string.safebrowsing_title),
        subtitle = stringResource(R.string.safebrowsing_subtitle),
        summary = card.summary,
        expanded = card.expanded,
        highlighted = card.highlighted,
        onToggle = card.onToggle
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

/**
 * Tambah kartu hanya jika kata kuncinya cocok dengan pencarian. Kartu yang cocok
 * otomatis terbuka dan diberi warna berbeda, jadi pengguna langsung melihat barisnya.
 */
private fun androidx.compose.foundation.lazy.LazyListScope.showCard(
    key: String,
    keys: List<String>,
    needle: String,
    expandedKeys: Set<String>,
    onToggleExpand: (String) -> Unit,
    summary: String?,
    content: @Composable (Expander) -> Unit
) {
    val matches = needle.isEmpty() || keys.any { it.lowercase().contains(needle) }
    if (!matches) return
    item {
        content(
            Expander(
                expanded = key in expandedKeys || needle.isNotEmpty(),
                highlighted = needle.isNotEmpty(),
                summary = summary,
                onToggle = { onToggleExpand(key) }
            )
        )
    }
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
    card: Expander,
    settings: ServerSettings,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onOpenFilters: () -> Unit
) {
    val filters = settings.filterLists
    val active = filters.filters.count { it.enabled }
    ExpandableSectionCard(
        title = stringResource(R.string.filters_title),
        subtitle = stringResource(R.string.filters_subtitle),
        summary = card.summary,
        expanded = card.expanded,
        highlighted = card.highlighted,
        onToggle = card.onToggle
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
    card: Expander,
    settings: ServerSettings,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onOpenServices: () -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenCategories: () -> Unit
) {
    val parental = settings.parental
    ExpandableSectionCard(
        title = stringResource(R.string.parental_title),
        subtitle = stringResource(R.string.parental_subtitle),
        summary = card.summary,
        expanded = card.expanded,
        highlighted = card.highlighted,
        onToggle = card.onToggle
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
    card: Expander,
    settings: ServerSettings,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onOpenRules: () -> Unit
) {
    ExpandableSectionCard(
        title = stringResource(R.string.user_rules_title),
        subtitle = stringResource(R.string.user_rules_subtitle),
        summary = card.summary,
        expanded = card.expanded,
        highlighted = card.highlighted,
        onToggle = card.onToggle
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
    card: Expander,
    settings: ServerSettings,
    readOnly: Boolean,
    pending: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onOpenAccess: () -> Unit
) {
    val access = settings.access
    ExpandableSectionCard(
        title = stringResource(R.string.access_title),
        subtitle = stringResource(R.string.access_subtitle),
        summary = card.summary,
        expanded = card.expanded,
        highlighted = card.highlighted,
        onToggle = card.onToggle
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

/** Salin sakelar utama ke server lain dalam akun yang sama. */
@Composable
private fun CopySettingsDialog(
    servers: List<DnsServer>,
    copying: Boolean,
    onApply: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var picked by remember { mutableStateOf<Set<String>>(emptySet()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_copy_title)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.settings_copy_sub),
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                if (servers.isEmpty()) {
                    Text(
                        stringResource(R.string.settings_copy_none),
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        servers.forEach { server ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        picked = if (server.id in picked) picked - server.id
                                        else picked + server.id
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = server.id in picked, onCheckedChange = null)
                                Spacer(Modifier.width(8.dp))
                                Text(server.name, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onApply(picked.toList()) },
                enabled = picked.isNotEmpty() && !copying
            ) {
                Text(stringResource(R.string.settings_copy_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
