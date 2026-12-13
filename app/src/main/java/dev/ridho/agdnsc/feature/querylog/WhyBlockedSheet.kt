package dev.ridho.agdnsc.feature.querylog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.domain.model.QueryLogEntry
import dev.ridho.agdnsc.feature.rules.RuleCodec
import dev.ridho.agdnsc.ui.components.Badge
import dev.ridho.agdnsc.ui.components.Divider
import dev.ridho.agdnsc.ui.components.KeyValueRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhyBlockedSheet(
    entry: QueryLogEntry,
    filterName: String?,
    readOnly: Boolean,
    onRequestRule: (domain: String, allow: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val root = RuleCodec.rootDomain(entry.domain)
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
                    stringResource(
                        if (entry.blocked) R.string.why_blocked_title else R.string.why_allowed_title
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Badge(
                    stringResource(
                        if (entry.blocked) R.string.query_log_blocked else R.string.query_log_allowed
                    ),
                    color = if (entry.blocked) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary
                )
            }

            Text(
                entry.domain,
                style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                fontWeight = FontWeight.Medium
            )

            Text(
                stringResource(sourceExplanationRes(entry.source, entry.blocked)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Divider()

            val resolvedFilter = filterName ?: entry.filterId
            if (!resolvedFilter.isNullOrBlank()) {
                KeyValueRow(stringResource(R.string.why_filter_list), resolvedFilter)
            }
            entry.filterRule?.takeIf { it.isNotBlank() }?.let { rule ->
                KeyValueRow(stringResource(R.string.why_matched_rule), rule)
            }
            entry.blockedServiceId?.takeIf { it.isNotBlank() }?.let { service ->
                KeyValueRow(stringResource(R.string.why_blocked_service), service)
            }
            (entry.filteringCategoryId ?: entry.category)?.takeIf { it.isNotBlank() }?.let { cat ->
                KeyValueRow(stringResource(R.string.why_category), cat)
            }
            entry.dnsProto?.takeIf { it.isNotBlank() }?.let { proto ->
                KeyValueRow(stringResource(R.string.why_protocol), proto)
            }
            entry.requestType?.takeIf { it.isNotBlank() }?.let { req ->
                KeyValueRow(stringResource(R.string.why_request_type), req)
            }
            KeyValueRow(
                stringResource(R.string.why_dnssec),
                stringResource(if (entry.dnssec) R.string.state_on else R.string.state_off)
            )
            entry.company?.takeIf { it.isNotBlank() }?.let { company ->
                KeyValueRow(stringResource(R.string.why_company), company)
            }
            entry.country?.takeIf { it.isNotBlank() }?.let { country ->
                KeyValueRow(stringResource(R.string.why_country), country)
            }
            entry.network?.takeIf { it.isNotBlank() }?.let { net ->
                val netText = if (entry.asn != null) "$net (AS${entry.asn})" else net
                KeyValueRow(stringResource(R.string.why_network), netText)
            }

            if (!readOnly) {
                Spacer(Modifier.height(8.dp))
                if (entry.blocked) {
                    Button(
                        onClick = { onRequestRule(entry.domain, true) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.why_allow_exact, entry.domain))
                    }
                    if (root != null) {
                        OutlinedButton(
                            onClick = { onRequestRule(root, true) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.why_allow_root, root))
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = { onRequestRule(entry.domain, false) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.why_block_domain, entry.domain))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TroubleshooterSheet(
    entries: List<QueryLogEntry>,
    filterNames: Map<String, String>,
    loading: Boolean,
    readOnly: Boolean,
    onRefresh: () -> Unit,
    onAllowDomain: (String) -> Unit,
    onOpenPacks: () -> Unit,
    onOpenFullLog: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.troubleshooter_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (loading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    TextButton(onClick = onRefresh) {
                        Text(stringResource(R.string.refresh))
                    }
                }
            }

            Text(
                stringResource(R.string.troubleshooter_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenPacks, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.troubleshooter_open_packs))
                }
                TextButton(onClick = onOpenFullLog) {
                    Text(stringResource(R.string.open_query_log))
                }
            }

            Divider()

            if (entries.isEmpty() && !loading) {
                Text(
                    stringResource(R.string.troubleshooter_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(entries, key = { it.domain + ":" + it.timeMillis }) { item ->
                        val sourceLabel = item.filterId?.let { filterNames[it] ?: it }
                            ?: item.source
                            ?: item.category
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.domain, style = MaterialTheme.typography.bodyMedium)
                                if (!sourceLabel.isNullOrBlank()) {
                                    Text(
                                        sourceLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (!readOnly) {
                                TextButton(onClick = { onAllowDomain(item.domain) }) {
                                    Text(stringResource(R.string.query_log_allow))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

fun sourceExplanationRes(source: String?, blocked: Boolean): Int = when (source?.uppercase()) {
    "FILTERS" -> R.string.why_source_filters
    "USER_FILTER" -> if (blocked) R.string.why_source_user_block else R.string.why_source_user_allow
    "SAFEBROWSING" -> R.string.why_source_safebrowsing
    "NEWLY_REGISTERED_DOMAINS" -> R.string.why_source_nrd
    "TYPOSQUATTING" -> R.string.why_source_typosquatting
    "HOMOGLYPH" -> R.string.why_source_homoglyph
    "PARENTAL_ADULT" -> R.string.why_source_parental_adult
    "PARENTAL_BLOCKED_SERVICE" -> R.string.why_source_parental_service
    "PARENTAL_FILTERING_CATEGORY" -> R.string.why_source_parental_category
    "PARENTAL_SCHEDULE" -> R.string.why_source_parental_schedule
    "PARENTAL_SAFE_SEARCH", "PARENTAL_YOUTUBE" -> R.string.why_source_parental_safesearch
    else -> if (blocked) R.string.why_source_unknown_block else R.string.why_source_allowed
}
