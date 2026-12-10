package dev.ridho.agdnsc.feature.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.ErrorMapper
import dev.ridho.agdnsc.di.AppContainer
import dev.ridho.agdnsc.domain.model.Device
import dev.ridho.agdnsc.domain.model.SessionStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DevicesUiState(
    val loading: Boolean = true,
    val devices: List<Device> = emptyList(),
    val serverId: String? = null,
    val pending: Set<String> = emptySet(),
    val readOnly: Boolean = false,
    val error: String? = null
)

class DevicesViewModel(private val container: AppContainer) : ViewModel() {

    private val sessionRepo = container.sessionRepository
    private val analytics = container.analyticsRepository

    private val _state = MutableStateFlow(DevicesUiState())
    val state: StateFlow<DevicesUiState> = _state.asStateFlow()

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

    fun refresh() {
        viewModelScope.launch { load(_state.value.serverId) }
    }

    fun clearError() = _state.update { it.copy(error = null) }

    fun setProtection(deviceId: String, enabled: Boolean) {
        val current = _state.value
        if (current.readOnly || deviceId in current.pending) return

        val previous = current.devices
        _state.update {
            it.copy(
                devices = it.devices.map { device ->
                    if (device.id == deviceId) device.copy(protectionEnabled = enabled) else device
                },
                pending = it.pending + deviceId,
                error = null
            )
        }

        viewModelScope.launch {
            when (val result = analytics.setDeviceProtection(deviceId, enabled)) {
                is ApiResult.Success -> _state.update {
                    it.copy(pending = it.pending - deviceId)
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        devices = previous,
                        pending = it.pending - deviceId,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
            }
        }
    }

    private suspend fun load(serverId: String?) {
        _state.update { it.copy(loading = true) }
        when (val result = analytics.devices(serverId = serverId)) {
            is ApiResult.Success -> _state.update {
                it.copy(
                    loading = false,
                    devices = result.data.sortedBy { device -> device.name.lowercase() },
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
}
