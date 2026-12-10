package dev.ridho.agdnsc.feature.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.ui.components.Banner
import dev.ridho.agdnsc.ui.components.SectionCard
import dev.ridho.agdnsc.ui.components.shortCount
import dev.ridho.agdnsc.ui.components.withSeparators

@Composable
fun StatsScreen(
    viewModel: StatsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
                Spacer(Modifier.weight(1f))
                if (state.loading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            }
            Text(
                stringResource(R.string.stats_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                stringResource(R.string.stats_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatsTimespan.entries.forEach { span ->
                    FilterChip(
                        selected = state.timespan == span,
                        onClick = { viewModel.setTimespan(span) },
                        label = { Text(stringResource(timespanLabel(span))) }
                    )
                }
            }
        }

        val error = state.error
        if (error != null) {
            item {
                Column {
                    Banner(error, isError = true)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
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

        item {
            SectionCard(
                title = stringResource(R.string.stats_summary),
                subtitle = stringResource(R.string.stats_summary_sub)
            ) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    StatBlock(
                        label = stringResource(R.string.stats_queries),
                        value = state.summary.queries.shortCount(),
                        modifier = Modifier.weight(1f)
                    )
                    StatBlock(
                        label = stringResource(R.string.stats_blocked),
                        value = state.summary.blocked.shortCount(),
                        modifier = Modifier.weight(1f)
                    )
                    StatBlock(
                        label = stringResource(R.string.stats_ratio),
                        value = "${(state.summary.ratio * 100).toInt()}%",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            SectionCard(
                title = stringResource(R.string.stats_timeline),
                subtitle = stringResource(R.string.stats_timeline_sub)
            ) {
                if (state.buckets.isEmpty()) {
                    Text(
                        stringResource(R.string.stats_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    TimelineChart(state = state)
                }
            }
        }

        item {
            SectionCard(
                title = stringResource(R.string.stats_top_domains),
                subtitle = stringResource(R.string.stats_top_domains_sub)
            ) {
                if (state.domains.isEmpty()) {
                    Text(
                        stringResource(R.string.stats_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val max = state.domains.maxOfOrNull { it.queries } ?: 1
                    state.domains.forEach { domain ->
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    domain.domain,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    domain.queries.withSeparators(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(
                                            if (max <= 0) 0f
                                            else (domain.queries.toFloat() / max.toFloat()).coerceIn(0f, 1f)
                                        )
                                        .fillMaxHeight()
                                        .background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small)
                                )
                            }
                        }
                    }
                }
            }
        }

        rankSection(
            titleRes = R.string.stats_top_devices,
            subtitleRes = R.string.stats_top_devices_sub,
            items = state.devices
        )
        rankSection(
            titleRes = R.string.stats_top_companies,
            subtitleRes = R.string.stats_top_companies_sub,
            items = state.companies
        )
        rankSection(
            titleRes = R.string.stats_top_categories,
            subtitleRes = R.string.stats_top_categories_sub,
            items = state.categories
        )
        rankSection(
            titleRes = R.string.stats_top_countries,
            subtitleRes = R.string.stats_top_countries_sub,
            items = state.countries
        )
        rankSection(
            titleRes = R.string.stats_top_filters,
            subtitleRes = R.string.stats_top_filters_sub,
            items = state.filters
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.rankSection(
    titleRes: Int,
    subtitleRes: Int,
    items: List<dev.ridho.agdnsc.domain.model.RankItem>
) {
    if (items.isEmpty()) return
    item {
        SectionCard(title = stringResource(titleRes), subtitle = stringResource(subtitleRes)) {
            val max = items.maxOfOrNull { it.queries } ?: 1
            items.forEach { row ->
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            row.label,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            row.queries.withSeparators(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(
                                    if (max <= 0) 0f
                                    else (row.queries.toFloat() / max.toFloat()).coerceIn(0f, 1f)
                                )
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineChart(state: StatsUiState) {
    val total = state.summary.queries.coerceAtLeast(1)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(110.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        state.buckets.forEach { bucket ->
            val fraction = (bucket.queries.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(fraction.coerceAtLeast(0.02f))
                    .background(
                        if (bucket.blocked > 0) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        MaterialTheme.shapes.extraSmall
                    )
            )
        }
    }
    Spacer(Modifier.height(6.dp))
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.stats_peak, state.maxQueries.withSeparators()),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.weight(1f))
        Text(
            stringResource(R.string.stats_total, state.summary.queries.withSeparators()),
            style = MaterialTheme.typography.labelSmall,
            color = Color.Unspecified
        )
    }
}

@Composable
private fun StatBlock(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun timespanLabel(span: StatsTimespan): Int = when (span) {
    StatsTimespan.DAY -> R.string.timespan_24h
    StatsTimespan.WEEK -> R.string.timespan_7d
    StatsTimespan.MONTH -> R.string.timespan_30d
    StatsTimespan.QUARTER -> R.string.timespan_90d
}
