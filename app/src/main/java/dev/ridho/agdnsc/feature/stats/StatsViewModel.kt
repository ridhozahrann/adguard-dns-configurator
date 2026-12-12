package dev.ridho.agdnsc.feature.stats

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.ErrorMapper
import dev.ridho.agdnsc.di.AppContainer
import dev.ridho.agdnsc.domain.model.DomainStat
import dev.ridho.agdnsc.domain.model.RankItem
import dev.ridho.agdnsc.domain.model.SessionStatus
import dev.ridho.agdnsc.domain.model.StatsBucket
import dev.ridho.agdnsc.domain.model.StatsSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

enum class StatsTimespan(val apiValue: String) {
    DAY("LAST_HOUR_24"),
    WEEK("LAST_DAYS_7"),
    MONTH("LAST_DAYS_30"),
    QUARTER("LAST_DAYS_90")
}

data class StatsUiState(
    val loading: Boolean = true,
    val timespan: StatsTimespan = StatsTimespan.DAY,
    val buckets: List<StatsBucket> = emptyList(),
    val domains: List<DomainStat> = emptyList(),
    val devices: List<RankItem> = emptyList(),
    val companies: List<RankItem> = emptyList(),
    val categories: List<RankItem> = emptyList(),
    val countries: List<RankItem> = emptyList(),
    val filters: List<RankItem> = emptyList(),
    val summary: StatsSummary = StatsSummary(),
    val serverId: String? = null,
    val refreshing: Boolean = false,
    val message: String? = null,
    val error: String? = null
) {
    val maxQueries: Long get() = buckets.maxOfOrNull { it.queries } ?: 0
}

class StatsViewModel(private val container: AppContainer) : ViewModel() {

    private val sessionRepo = container.sessionRepository
    private val analytics = container.analyticsRepository

    private val _state = MutableStateFlow(StatsUiState())
    val state: StateFlow<StatsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(sessionRepo.activeServerId, sessionRepo.state) { id, session -> id to session }
                .collectLatest { (serverId, session) ->
                    _state.update { it.copy(serverId = serverId) }
                    if (session.status == SessionStatus.SIGNED_IN) {
                        load(serverId, _state.value.timespan)
                    }
                }
        }
    }

    fun setTimespan(timespan: StatsTimespan) {
        _state.update { it.copy(timespan = timespan) }
        viewModelScope.launch { load(_state.value.serverId, timespan) }
    }

    fun refresh() {
        _state.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            load(_state.value.serverId, _state.value.timespan)
            _state.update { it.copy(refreshing = false) }
        }
    }

    fun clearError() = _state.update { it.copy(error = null) }

    fun clearMessage() = _state.update { it.copy(message = null) }

    /** Tulis ringkasan, deret waktu, dan semua peringkat ke satu file CSV. */
    fun writeCsv(uri: Uri) {
        val snapshot = _state.value
        viewModelScope.launch {
            val text = buildCsv(snapshot)
            val written = withContext(Dispatchers.IO) {
                runCatching {
                    container.appContext.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(text.toByteArray())
                    } ?: false
                }.isSuccess
            }
            _state.update {
                it.copy(
                    message = if (written) {
                        container.appContext.getString(R.string.stats_csv_exported)
                    } else {
                        null
                    },
                    error = if (written) null else container.appContext.getString(R.string.stats_csv_failed)
                )
            }
        }
    }

    private fun buildCsv(state: StatsUiState): String = buildString {
        appendLine("section,label,queries,blocked")
        appendLine("summary,total,${state.summary.queries},${state.summary.blocked}")
        state.buckets.forEach { bucket ->
            appendLine(
                "time,${Instant.ofEpochMilli(bucket.timeMillis)},${bucket.queries},${bucket.blocked}"
            )
        }
        state.domains.forEach { row ->
            appendLine("domain,${csvCell(row.domain)},${row.queries},${row.blocked}")
        }
        state.devices.forEach { row ->
            appendLine("device,${csvCell(row.label)},${row.queries},${row.blocked}")
        }
        state.companies.forEach { row ->
            appendLine("company,${csvCell(row.label)},${row.queries},${row.blocked}")
        }
        state.categories.forEach { row ->
            appendLine("category,${csvCell(row.label)},${row.queries},${row.blocked}")
        }
        state.countries.forEach { row ->
            appendLine("country,${csvCell(row.label)},${row.queries},${row.blocked}")
        }
        state.filters.forEach { row ->
            appendLine("filter,${csvCell(row.label)},${row.queries},${row.blocked}")
        }
    }

    private fun csvCell(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' }) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }

    private suspend fun load(serverId: String?, timespan: StatsTimespan) {
        _state.update { it.copy(loading = true) }

        when (val time = analytics.statsTime(timespan.apiValue, serverId)) {
            is ApiResult.Success -> {
                val summary = StatsSummary(
                    queries = time.data.sumOf { it.queries },
                    blocked = time.data.sumOf { it.blocked }
                )
                _state.update {
                    it.copy(loading = false, buckets = time.data, summary = summary, error = null)
                }
            }
            is ApiResult.Failure -> {
                _state.update {
                    it.copy(
                        loading = false,
                        error = ErrorMapper.userMessage(container.appContext, time.error)
                    )
                }
                return
            }
        }

        when (val domains = analytics.statsDomains(timespan.apiValue, serverId)) {
            is ApiResult.Success -> _state.update { it.copy(domains = domains.data) }
            is ApiResult.Failure -> _state.update {
                it.copy(error = ErrorMapper.userMessage(container.appContext, domains.error))
            }
        }

        // Peringkat tambahan: satu gagal tidak menghentikan yang lain.
        val devices = analytics.statsDevices(timespan.apiValue, serverId)
        val companies = analytics.statsCompanies(timespan.apiValue, serverId)
        val categories = analytics.statsCategories(timespan.apiValue, serverId)
        val countries = analytics.statsCountries(timespan.apiValue, serverId)
        val filters = analytics.statsFilterLists(timespan.apiValue, serverId)

        _state.update {
            it.copy(
                devices = (devices as? ApiResult.Success)?.data.orEmpty(),
                companies = (companies as? ApiResult.Success)?.data.orEmpty(),
                categories = (categories as? ApiResult.Success)?.data.orEmpty(),
                countries = (countries as? ApiResult.Success)?.data.orEmpty(),
                filters = (filters as? ApiResult.Success)?.data.orEmpty()
            )
        }
    }
}
