package dev.ridho.agdnsc.feature.querylog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.ErrorMapper
import dev.ridho.agdnsc.di.AppContainer
import dev.ridho.agdnsc.domain.model.Device
import dev.ridho.agdnsc.domain.model.QueryLogEntry
import dev.ridho.agdnsc.domain.model.SessionStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class LogStatus(val apiStatuses: List<String>) {
    ALL(emptyList()),
    BLOCKED(listOf("REQUEST_BLOCKED", "RESPONSE_BLOCKED")),
    ALLOWED(listOf("REQUEST_ALLOWED", "RESPONSE_ALLOWED", "NONE"))
}

enum class LogTimespan(val apiValue: String) {
    HOUR("LAST_HOUR_1"),
    DAY("LAST_HOUR_24"),
    WEEK("LAST_DAYS_7")
}

data class LogSummary(
    val total: Int,
    val blocked: Int,
    val allowed: Int,
    val blockedPercent: Int,
    val topBlocked: List<Pair<String, Int>>
)

data class QueryLogUiState(
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val entries: List<QueryLogEntry> = emptyList(),
    val query: String = "",
    val status: LogStatus = LogStatus.ALL,
    val timespan: LogTimespan = LogTimespan.DAY,
    val deviceId: String? = null,
    val categoryFilter: String? = null,
    val countryFilter: String? = null,
    val devices: List<Device> = emptyList(),
    val filterNames: Map<String, String> = emptyMap(),
    val serverId: String? = null,
    val readOnly: Boolean = false,
    val clearing: Boolean = false,
    val cleared: Boolean = false,
    val refreshing: Boolean = false,
    val liveEnabled: Boolean = false,
    val liveIntervalSec: Int = 15,
    val nextCursor: String? = null,
    val error: String? = null,
    val message: String? = null
) {
    val visible: List<QueryLogEntry>
        get() {
            val needle = query.trim()
            if (needle.isEmpty()) return entries
            return entries.filter { it.domain.contains(needle, ignoreCase = true) }
        }

    val hasMore: Boolean get() = nextCursor != null

    val availableCategories: List<String>
        get() = entries.mapNotNull { it.category?.takeIf(String::isNotBlank) }.distinct().sorted()

    val availableCountries: List<String>
        get() = entries.mapNotNull { it.country?.takeIf(String::isNotBlank) }.distinct().sorted()

    val summary: LogSummary
        get() {
            val total = entries.size
            val blocked = entries.count { it.blocked }
            val allowed = total - blocked
            val percent = if (total == 0) 0 else ((blocked * 100f) / total).toInt()
            val top = entries.asSequence()
                .filter { it.blocked }
                .groupingBy { it.domain }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .take(3)
                .map { it.key to it.value }
            return LogSummary(total, blocked, allowed, percent, top)
        }

    val recentlyBlocked: List<QueryLogEntry>
        get() = entries.asSequence()
            .filter { it.blocked }
            .sortedByDescending { it.timeMillis }
            .distinctBy { it.domain.lowercase() }
            .take(30)
            .toList()
}

class QueryLogViewModel(private val container: AppContainer) : ViewModel() {

    private val sessionRepo = container.sessionRepository
    private val analytics = container.analyticsRepository
    private val serverRepo = container.serverRepository

    private val _state = MutableStateFlow(QueryLogUiState())
    val state: StateFlow<QueryLogUiState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var liveJob: Job? = null

    init {
        viewModelScope.launch {
            combine(sessionRepo.activeServerId, sessionRepo.state) { id, session -> id to session }
                .collectLatest { (serverId, session) ->
                    _state.update {
                        it.copy(
                            serverId = serverId,
                            readOnly = session.data?.accessLevel?.canEdit == false
                        )
                    }
                    if (session.status == SessionStatus.SIGNED_IN) {
                        loadFilterCatalog()
                        loadDevices(serverId)
                        load(serverId)
                    }
                }
        }
    }

    fun setQuery(value: String) {
        _state.update { it.copy(query = value) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(400)
            load(_state.value.serverId)
        }
    }

    fun setStatus(status: LogStatus) {
        if (_state.value.status == status) return
        _state.update { it.copy(status = status) }
        viewModelScope.launch { load(_state.value.serverId) }
    }

    fun setTimespan(timespan: LogTimespan) {
        if (_state.value.timespan == timespan) return
        _state.update { it.copy(timespan = timespan) }
        viewModelScope.launch { load(_state.value.serverId) }
    }

    fun setDevice(deviceId: String?) {
        if (_state.value.deviceId == deviceId) return
        _state.update { it.copy(deviceId = deviceId) }
        viewModelScope.launch { load(_state.value.serverId) }
    }

    fun setCategory(category: String?) {
        if (_state.value.categoryFilter == category) return
        _state.update { it.copy(categoryFilter = category) }
        viewModelScope.launch { load(_state.value.serverId) }
    }

    fun setCountry(country: String?) {
        if (_state.value.countryFilter == country) return
        _state.update { it.copy(countryFilter = country) }
        viewModelScope.launch { load(_state.value.serverId) }
    }

    fun toggleLive() {
        val next = !_state.value.liveEnabled
        _state.update { it.copy(liveEnabled = next) }
        if (next) startLiveLoop() else stopLiveLoop()
    }

    fun setLiveInterval(seconds: Int) {
        if (_state.value.liveIntervalSec == seconds) return
        _state.update { it.copy(liveIntervalSec = seconds) }
        if (_state.value.liveEnabled) startLiveLoop()
    }

    fun stopLive() {
        if (_state.value.liveEnabled) {
            _state.update { it.copy(liveEnabled = false) }
        }
        stopLiveLoop()
    }

    private fun startLiveLoop() {
        liveJob?.cancel()
        liveJob = viewModelScope.launch {
            while (isActive && _state.value.liveEnabled) {
                delay(_state.value.liveIntervalSec * 1000L)
                if (!_state.value.liveEnabled) break
                when (val result = fetch(_state.value, null)) {
                    is ApiResult.Success -> _state.update {
                        it.copy(
                            entries = result.data.entries,
                            nextCursor = result.data.nextCursor,
                            error = null
                        )
                    }
                    is ApiResult.Failure -> {
                        // Hentikan polling saat gagal/rate-limit agar tidak membanjiri API.
                        _state.update {
                            it.copy(
                                liveEnabled = false,
                                error = ErrorMapper.userMessage(container.appContext, result.error)
                            )
                        }
                        break
                    }
                }
            }
        }
    }

    private fun stopLiveLoop() {
        liveJob?.cancel()
        liveJob = null
    }

    fun refresh() {
        _state.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            load(_state.value.serverId)
            _state.update { it.copy(refreshing = false) }
        }
    }

    /** Isi kolom cari dari layar lain, mis. domain yang diketuk di Statistik. */
    fun setFilter(domain: String) {
        _state.update { it.copy(query = domain, status = LogStatus.ALL) }
        viewModelScope.launch { load(_state.value.serverId) }
    }

    fun clearError() = _state.update { it.copy(error = null) }

    fun clearMessage() = _state.update { it.copy(message = null) }

    fun loadMore() {
        val current = _state.value
        val cursor = current.nextCursor ?: return
        if (current.loadingMore) return
        _state.update { it.copy(loadingMore = true, error = null) }

        viewModelScope.launch {
            when (val result = fetch(current, cursor)) {
                is ApiResult.Success -> _state.update {
                    val known = it.entries.map { entry -> entry.timeMillis to entry.domain }.toSet()
                    val extra = result.data.entries.filter { entry ->
                        (entry.timeMillis to entry.domain) !in known
                    }
                    it.copy(
                        loadingMore = false,
                        entries = it.entries + extra,
                        nextCursor = result.data.nextCursor
                    )
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        loadingMore = false,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
            }
        }
    }

    fun clear() {
        val current = _state.value
        if (current.readOnly || current.clearing) return

        _state.update { it.copy(clearing = true, error = null, cleared = false) }

        viewModelScope.launch {
            when (val result = analytics.clearQueryLog()) {
                is ApiResult.Success -> {
                    _state.update {
                        it.copy(clearing = false, cleared = true, entries = emptyList(), nextCursor = null)
                    }
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        clearing = false,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
            }
        }
    }

    /** Tambah aturan blokir/izin untuk domain dari log. */
    fun addRule(domain: String, allow: Boolean) {
        val current = _state.value
        val serverId = current.serverId ?: return
        if (current.readOnly) return

        val rule = if (allow) "@@||$domain^" else "||$domain^"
        _state.update { it.copy(message = null, error = null) }
        viewModelScope.launch {
            when (val result = serverRepo.addUserRule(serverId, rule)) {
                is ApiResult.Success -> _state.update {
                    it.copy(message = container.appContext.getString(R.string.query_log_rule_added))
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(error = ErrorMapper.userMessage(container.appContext, result.error))
                }
            }
        }
    }

    private suspend fun loadFilterCatalog() {
        if (_state.value.filterNames.isNotEmpty()) return
        when (val result = serverRepo.listFilterLists()) {
            is ApiResult.Success -> _state.update {
                it.copy(filterNames = result.data.associate { f -> f.id to f.name })
            }
            is ApiResult.Failure -> Unit
        }
    }

    private suspend fun loadDevices(serverId: String?) {
        when (val result = analytics.devices(serverId)) {
            is ApiResult.Success -> _state.update { it.copy(devices = result.data) }
            is ApiResult.Failure -> Unit
        }
    }

    private suspend fun load(serverId: String?) {
        _state.update { it.copy(loading = true, cleared = false) }
        when (val result = fetch(_state.value, null)) {
            is ApiResult.Success -> _state.update {
                it.copy(
                    loading = false,
                    entries = result.data.entries,
                    nextCursor = result.data.nextCursor,
                    error = null
                )
            }
            is ApiResult.Failure -> _state.update {
                it.copy(
                    loading = false,
                    error = ErrorMapper.userMessage(container.appContext, result.error)
                )
            }
        }
    }

    private suspend fun fetch(
        state: QueryLogUiState,
        cursor: String?
    ) = analytics.queryLog(
        serverId = state.serverId,
        search = state.query,
        timespan = state.timespan.apiValue,
        statuses = state.status.apiStatuses,
        devices = listOfNotNull(state.deviceId),
        countries = listOfNotNull(state.countryFilter),
        categories = listOfNotNull(state.categoryFilter),
        cursor = cursor
    )
}
