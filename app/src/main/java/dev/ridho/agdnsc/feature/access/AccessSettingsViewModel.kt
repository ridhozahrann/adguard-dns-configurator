package dev.ridho.agdnsc.feature.access

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.ErrorMapper
import dev.ridho.agdnsc.data.mapper.DnsSettingsPatch
import dev.ridho.agdnsc.di.AppContainer
import dev.ridho.agdnsc.domain.model.SessionStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Field array di `access_settings` yang bisa diedit. */
enum class AccessField(val apiField: String) {
    ALLOWED("allowed_clients"),
    BLOCKED("blocked_clients"),
    DOMAINS("blocked_domain_rules")
}

data class AccessUiState(
    val loading: Boolean = true,
    val serverId: String? = null,
    val enabled: Boolean = false,
    val allowed: List<String> = emptyList(),
    val blocked: List<String> = emptyList(),
    val domains: List<String> = emptyList(),
    val pending: Set<String> = emptySet(),
    val readOnly: Boolean = false,
    val error: String? = null
) {
    fun items(field: AccessField): List<String> = when (field) {
        AccessField.ALLOWED -> allowed
        AccessField.BLOCKED -> blocked
        AccessField.DOMAINS -> domains
    }
}

class AccessSettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val sessionRepo = container.sessionRepository
    private val serverRepo = container.serverRepository

    private val _state = MutableStateFlow(AccessUiState())
    val state: StateFlow<AccessUiState> = _state.asStateFlow()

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
                    if (session.status == SessionStatus.SIGNED_IN && serverId != null) {
                        load(serverId)
                    }
                }
        }
    }

    private suspend fun load(serverId: String) {
        _state.update { it.copy(loading = true) }
        when (val result = serverRepo.fetchSettings(serverId)) {
            is ApiResult.Success -> {
                val access = result.data.access
                _state.update {
                    it.copy(
                        loading = false,
                        enabled = access.enabled,
                        allowed = access.allowedClients,
                        blocked = access.blockedClients,
                        domains = access.blockedDomainRules,
                        error = null
                    )
                }
            }
            is ApiResult.Failure -> _state.update {
                it.copy(
                    loading = false,
                    error = ErrorMapper.userMessage(container.appContext, result.error)
                )
            }
        }
    }

    fun refresh() {
        val serverId = _state.value.serverId ?: return
        viewModelScope.launch { load(serverId) }
    }

    fun clearError() = _state.update { it.copy(error = null) }

    fun add(field: AccessField, value: String) {
        val entry = value.trim()
        if (entry.isEmpty()) return
        if (entry in _state.value.items(field)) return
        setList(field, _state.value.items(field) + entry)
    }

    fun remove(field: AccessField, value: String) {
        setList(field, _state.value.items(field) - value)
    }

    private fun setList(field: AccessField, values: List<String>) {
        val current = _state.value
        val serverId = current.serverId ?: return
        if (current.readOnly || field.apiField in current.pending) return

        val previous = current.items(field)

        _state.update {
            it.copy(
                allowed = if (field == AccessField.ALLOWED) values else it.allowed,
                blocked = if (field == AccessField.BLOCKED) values else it.blocked,
                domains = if (field == AccessField.DOMAINS) values else it.domains,
                pending = it.pending + field.apiField,
                error = null
            )
        }

        viewModelScope.launch {
            val patch = DnsSettingsPatch()
                .nestedStrings("access_settings", field.apiField, values)
                .build()

            when (val result = serverRepo.patchSettings(serverId, patch)) {
                is ApiResult.Success -> _state.update {
                    it.copy(pending = it.pending - field.apiField)
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        allowed = if (field == AccessField.ALLOWED) previous else it.allowed,
                        blocked = if (field == AccessField.BLOCKED) previous else it.blocked,
                        domains = if (field == AccessField.DOMAINS) previous else it.domains,
                        pending = it.pending - field.apiField,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
            }
        }
    }
}
