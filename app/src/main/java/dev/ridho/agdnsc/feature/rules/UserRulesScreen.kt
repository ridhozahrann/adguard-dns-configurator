package dev.ridho.agdnsc.feature.rules

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.ui.components.Badge
import dev.ridho.agdnsc.ui.components.Banner
import dev.ridho.agdnsc.ui.components.ChipRow
import dev.ridho.agdnsc.ui.components.ConfirmDialog
import dev.ridho.agdnsc.ui.components.Divider
import dev.ridho.agdnsc.ui.components.ScreenTopBar
import dev.ridho.agdnsc.ui.components.SectionCard

private enum class RulesTab { DOMAINS, PACKS, EDITOR }

private data class PendingGuardrail(val domain: String, val allow: Boolean)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserRulesScreen(
    viewModel: UserRulesViewModel,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onMessage: (String) -> Unit = {}
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(RulesTab.DOMAINS) }
    var menuOpen by remember { mutableStateOf(false) }
    var expandedPackId by remember { mutableStateOf<String?>(null) }
    var domain by remember { mutableStateOf("") }
    var allow by remember { mutableStateOf(false) }
    var invalid by remember { mutableStateOf(false) }
    var pendingGuardrail by remember { mutableStateOf<PendingGuardrail?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri -> uri?.let(viewModel::writeExport) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::readImport) }
    val rulesFileName = stringResource(R.string.user_rules_file_name)

    LaunchedEffect(state.error) {
        state.error?.let {
            onMessage(it)
            viewModel.clearError()
        }
    }

    pendingGuardrail?.let { pending ->
        val titleRes = if (pending.allow) R.string.ad_guardrail_title else R.string.user_rules_important_title
        val textRes = if (pending.allow) R.string.ad_guardrail_text else R.string.user_rules_important_text
        val labelRes = if (pending.allow) R.string.query_log_allow else R.string.query_log_block
        ConfirmDialog(
            title = stringResource(titleRes),
            text = stringResource(textRes, pending.domain),
            confirmLabel = stringResource(labelRes),
            danger = true,
            onConfirm = {
                viewModel.setRuleForDomain(pending.domain, allow = pending.allow)
                pendingGuardrail = null
            },
            onDismiss = { pendingGuardrail = null }
        )
    }

    val domainRules = RuleCodec.domainRules(state.rules)
    val conflicts = RuleCodec.conflicts(state.rules)
    val otherCount = state.rules.size - domainRules.size

    Column(modifier = modifier.fillMaxWidth()) {
        ScreenTopBar(
            title = stringResource(R.string.user_rules_screen_title),
            onBack = onBack
        ) {
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    enabled = !state.readOnly && !state.pending
                ) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.more_actions)
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.user_rules_export)) },
                        onClick = {
                            menuOpen = false
                            exportLauncher.launch(rulesFileName)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.user_rules_import)) },
                        onClick = {
                            menuOpen = false
                            importLauncher.launch(arrayOf("text/plain"))
                        }
                    )
                }
            }
        }
        PullToRefreshBox(
            isRefreshing = state.loading,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxWidth()
        ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
        ) {
        Text(
            stringResource(R.string.user_rules_screen_subtitle, state.rules.size, state.maxRules),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(12.dp))

        if (!state.rulesEnabled) {
            Banner(stringResource(R.string.user_rules_off_banner))
            Spacer(Modifier.height(8.dp))
        }
        if (state.readOnly) {
            Banner(stringResource(R.string.read_only))
            Spacer(Modifier.height(8.dp))
        }

        ChipRow {
            FilterChip(
                selected = tab == RulesTab.DOMAINS,
                onClick = { tab = RulesTab.DOMAINS },
                label = { Text(stringResource(R.string.user_rules_mode_domains)) }
            )
            FilterChip(
                selected = tab == RulesTab.PACKS,
                onClick = { tab = RulesTab.PACKS },
                label = { Text(stringResource(R.string.user_rules_mode_packs)) }
            )
            FilterChip(
                selected = tab == RulesTab.EDITOR,
                onClick = { tab = RulesTab.EDITOR },
                label = { Text(stringResource(R.string.user_rules_mode_editor)) }
            )
        }

        Spacer(Modifier.height(12.dp))

        when (tab) {
            RulesTab.DOMAINS -> {
            if (domainRules.isEmpty()) {
                Text(
                    stringResource(R.string.user_rules_domains_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            domainRules.forEach { rule ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(rule.domain, style = MaterialTheme.typography.bodyMedium)
                            if (rule.domain in conflicts) {
                                Spacer(Modifier.size(6.dp))
                                Badge(
                                    stringResource(R.string.user_rules_conflict),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        Text(
                            stringResource(
                                if (rule.allow) R.string.user_rules_allowed
                                else R.string.user_rules_blocked
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = rule.allow,
                        enabled = !state.readOnly && !state.pending,
                        onCheckedChange = { checked ->
                            viewModel.setRuleForDomain(rule.domain, checked)
                        }
                    )
                    TextButton(
                        onClick = { viewModel.removeDomain(rule.domain) },
                        enabled = !state.readOnly && !state.pending
                    ) { Text(stringResource(R.string.user_rules_remove)) }
                }
                Divider()
            }

            if (otherCount > 0) {
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.user_rules_other_count, otherCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = { tab = RulesTab.EDITOR }) {
                    Text(stringResource(R.string.user_rules_switch_editor))
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !allow,
                    onClick = { allow = false },
                    label = { Text(stringResource(R.string.query_log_block)) }
                )
                FilterChip(
                    selected = allow,
                    onClick = { allow = true },
                    label = { Text(stringResource(R.string.query_log_allow)) }
                )
            }

            OutlinedTextField(
                value = domain,
                onValueChange = {
                    domain = it
                    invalid = false
                },
                label = { Text(stringResource(R.string.user_rules_domain_hint)) },
                singleLine = true,
                isError = invalid,
                enabled = !state.readOnly,
                modifier = Modifier.fillMaxWidth()
            )
            if (invalid) {
                Text(
                    stringResource(R.string.user_rules_domain_invalid),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(Modifier.height(8.dp))

            val existingAllowed = domainRules.firstOrNull {
                it.domain == RuleCodec.normalizeDomain(domain)
            }?.allow

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Button(
                    onClick = {
                        val clean = RuleCodec.normalizeDomain(domain)
                        if (clean == null) {
                            invalid = true
                            return@Button
                        }
                        if (!allow && RuleCodec.isImportant(clean) && existingAllowed != false) {
                            pendingGuardrail = PendingGuardrail(clean, allow = false)
                        } else if (allow && RuleCodec.isSharedAdDomain(clean) && existingAllowed != true) {
                            pendingGuardrail = PendingGuardrail(clean, allow = true)
                        } else {
                            viewModel.setRuleForDomain(clean, allow)
                        }
                        domain = ""
                    },
                    enabled = !state.readOnly && !state.pending && domain.isNotBlank()
                ) { Text(stringResource(R.string.add_entry)) }
            }
        }
            RulesTab.PACKS -> {
                Text(
                    stringResource(R.string.packs_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                val allowedSet = TroubleshootingPacks.allowedDomains(state.rules)
                TroubleshootingPacks.all.forEach { pack ->
                    val allowedCount = pack.domains.count { it in allowedSet }
                    val allAllowed = allowedCount == pack.domains.size
                    val expanded = expandedPackId == pack.id
                    SectionCard(
                        title = stringResource(pack.titleRes),
                        subtitle = stringResource(pack.descriptionRes)
                    ) {
                        Text(
                            stringResource(R.string.pack_status_count, allowedCount, pack.domains.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        pack.tradeoffRes?.let { res ->
                            Spacer(Modifier.height(4.dp))
                            Text(
                                stringResource(res),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        if (expanded) {
                            Spacer(Modifier.height(6.dp))
                            pack.domains.forEach { d ->
                                val isAllowed = d in allowedSet
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        d,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Switch(
                                        checked = isAllowed,
                                        enabled = !state.readOnly && !state.pending,
                                        onCheckedChange = { checked ->
                                            if (checked) viewModel.setRuleForDomain(d, allow = true)
                                            else viewModel.removeDomain(d)
                                        }
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = {
                                expandedPackId = if (expanded) null else pack.id
                            }) {
                                Text(
                                    stringResource(
                                        if (expanded) R.string.pack_hide_domains
                                        else R.string.pack_inspect_domains
                                    )
                                )
                            }
                            if (allAllowed) {
                                TextButton(
                                    onClick = { viewModel.removePack(pack) },
                                    enabled = !state.readOnly && !state.pending
                                ) {
                                    Text(stringResource(R.string.pack_remove))
                                }
                            } else {
                                Button(
                                    onClick = { viewModel.applyPack(pack) },
                                    enabled = !state.readOnly && !state.pending
                                ) {
                                    Text(stringResource(R.string.pack_allow_all))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
            RulesTab.EDITOR -> {
            OutlinedTextField(
                value = state.draft,
                onValueChange = viewModel::setDraft,
                label = { Text(stringResource(R.string.user_rules_hint)) },
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                minLines = 12,
                isError = state.invalidLine != null,
                enabled = !state.readOnly,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(8.dp))

            when {
                state.invalidLine != null -> Text(
                    stringResource(R.string.user_rules_invalid_line, state.invalidLine ?: 0),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                state.rules.size > state.maxRules -> Text(
                    stringResource(R.string.user_rules_too_many, state.rules.size, state.maxRules),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                state.message == "export_ok" -> Text(
                    stringResource(R.string.user_rules_exported),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                state.message == "import_ok" -> Text(
                    stringResource(R.string.user_rules_imported),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                state.message != null -> Text(
                    stringResource(R.string.user_rules_saved),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                else -> Text(
                    stringResource(R.string.user_rules_format_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = viewModel::save,
                    enabled = state.canSave && !state.pending && !state.readOnly
                ) {
                    Text(stringResource(R.string.save))
                }
            }
        }
        }
        }
        }
    }
}
