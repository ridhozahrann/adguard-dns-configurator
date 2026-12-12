package dev.ridho.agdnsc.feature.stats

import android.annotation.SuppressLint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.ui.components.Banner
import dev.ridho.agdnsc.ui.components.ChipRow
import dev.ridho.agdnsc.ui.components.ScreenTopBar
import dev.ridho.agdnsc.ui.components.SectionCard
import dev.ridho.agdnsc.ui.components.shortCount
import dev.ridho.agdnsc.ui.components.withSeparators
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    viewModel: StatsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenDomain: (String) -> Unit = {},
    onMessage: (String) -> Unit = {}
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> uri?.let(viewModel::writeCsv) }
    val csvFileName = stringResource(R.string.stats_csv_file_name)

    LaunchedEffect(state.error) {
        state.error?.let {
            onMessage(it)
            viewModel.clearError()
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        ScreenTopBar(
            title = stringResource(R.string.stats_title),
            onBack = onBack
        ) {
            if (!state.loading && state.buckets.isNotEmpty()) {
                IconButton(onClick = { exportLauncher.launch(csvFileName) }) {
                    Icon(
                        Icons.Filled.Share,
                        contentDescription = stringResource(R.string.stats_csv_export)
                    )
                }
            }
        }
    PullToRefreshBox(
        isRefreshing = state.refreshing,
        onRefresh = viewModel::refresh,
        modifier = Modifier.fillMaxWidth()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    stringResource(R.string.stats_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            item {
                ChipRow {
                    StatsTimespan.entries.forEach { span ->
                        FilterChip(
                            selected = state.timespan == span,
                            onClick = { viewModel.setTimespan(span) },
                            label = { Text(stringResource(timespanLabel(span))) }
                        )
                    }
                }
            }

            state.message?.let { message ->
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.weight(1f)) { Banner(message) }
                        TextButton(onClick = viewModel::clearMessage) {
                            Text(stringResource(R.string.dismiss))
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
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenDomain(domain.domain) }
                                    .padding(vertical = 6.dp)
                            ) {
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
    // Skala memakai batang tertinggi, bukan total periode. Dengan total,
    // setiap batang dari 24 jam hanya setinggi beberapa persen.
    val max = state.maxQueries.coerceAtLeast(1)
    var selected by remember(state.buckets) { mutableStateOf<Int?>(null) }
    val bucket = selected?.let { state.buckets.getOrNull(it) }
    // Pembaca layar tidak bisa membaca batang grafik, jadi isinya diringkas dalam teks.
    val peak = state.buckets.maxByOrNull { it.queries }
    val chartDescription = if (peak == null) {
        stringResource(R.string.stats_empty)
    } else {
        stringResource(
            R.string.stats_chart_summary,
            state.buckets.size,
            peak.queries.withSeparators(),
            formatBucketTime(peak.timeMillis, state.timespan)
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(110.dp)
            .semantics { contentDescription = chartDescription },
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        state.buckets.forEachIndexed { index, item ->
            val fraction = (item.queries.toFloat() / max.toFloat()).coerceIn(0f, 1f)
            val isSelected = selected == index
            val barLabel = stringResource(
                R.string.stats_bucket,
                formatBucketTime(item.timeMillis, state.timespan),
                item.queries.withSeparators(),
                item.blocked.withSeparators()
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(fraction.coerceAtLeast(0.02f))
                    .semantics { contentDescription = barLabel }
                    .background(
                        when {
                            isSelected -> MaterialTheme.colorScheme.tertiary
                            item.blocked > 0 -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        },
                        MaterialTheme.shapes.extraSmall
                    )
                    .clickable { selected = if (isSelected) null else index }
            )
        }
    }
    Spacer(Modifier.height(6.dp))
    if (bucket != null) {
        Text(
            stringResource(
                R.string.stats_bucket,
                formatBucketTime(bucket.timeMillis, state.timespan),
                bucket.queries.withSeparators(),
                bucket.blocked.withSeparators()
            ),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium
        )
    } else {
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
    Text(
        stringResource(R.string.stats_timeline_hint),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 2.dp)
    )
}

// Dibuat sekali dengan locale saat layar dibuka; mengganti bahasa butuh mulai ulang.
@SuppressLint("ConstantLocale")
private val bucketHourFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

@SuppressLint("ConstantLocale")
private val bucketDateFormat = SimpleDateFormat("d MMM HH:mm", Locale.getDefault())

private fun formatBucketTime(millis: Long, span: StatsTimespan): String {
    if (millis <= 0) return ""
    val format = if (span == StatsTimespan.DAY) bucketHourFormat else bucketDateFormat
    return format.format(Date(millis))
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
