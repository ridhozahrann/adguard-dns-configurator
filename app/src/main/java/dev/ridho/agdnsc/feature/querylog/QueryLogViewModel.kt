package dev.ridho.agdnsc.feature.querylog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.ErrorMapper
import dev.ridho.agdnsc.di.AppContainer
import dev.ridho.agdnsc.domain.model.QueryLogEntry
import dev.ridho.agdnsc.domain.model.SessionStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class QueryLogUiState(
    val loading: Boolean = true,
    val entries: List<QueryLogEntry> = emptyList(),
    val query: String = "",
    val serverId: String? = null,
    val readOnly: Boolean = false,
    val clearing: Boolean = false,
    val cleared: Boolean = false,
    val error: String? = null
) {
    val visible: List<QueryLogEntry>
        get() {
            val needle = query.trim()
            if (needle.isEmpty()) return entries
            return entries.filter { it.domain.contains(needle, ignoreCase = true) }
        }
}

class QueryLogViewModel(private val container: AppContainer) : ViewModel() {

    private val sessionRepo = container.sessionRepository
    private val analytics = container.analyticsRepository

    private val _state = MutableStateFlow(QueryLogUiState())
    val state: StateFlow<QueryLogUiState> = _state.asStateFlow()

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
                        load(serverId)
                    }
                }
        }
    }

    fun setQuery(value: String) = _state.update { it.copy(query = value) }

    fun refresh() {
        viewModelScope.launch { load(_state.value.serverId) }
    }

    fun clearError() = _state.update { it.copy(error = null) }

    fun clear() {
        val current = _state.value
        if (current.readOnly || current.clearing) return

        _state.update { it.copy(clearing = true, error = null, cleared = false) }

        viewModelScope.launch {
            when (val result = analytics.clearQueryLog()) {
                is ApiResult.Success -> {
                    _state.update { it.copy(clearing = false, cleared = true, entries = emptyList()) }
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

    private suspend fun load(serverId: String?) {
        _state.update { it.copy(loading = true) }

        when (val result = analytics.queryLog(serverId = serverId, search = null)) {
            is ApiResult.Success -> _state.update {
                it.copy(
                    loading = false,
                    entries = result.data,
                    error = null,
                    cleared = false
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
}
