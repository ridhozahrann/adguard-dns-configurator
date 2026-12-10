package dev.ridho.agdnsc.feature.devices

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.ErrorMapper
import dev.ridho.agdnsc.di.AppContainer
import dev.ridho.agdnsc.domain.model.Device
import dev.ridho.agdnsc.domain.model.SessionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DevicesUiState(
    val loading: Boolean = true,
    val devices: List<Device> = emptyList(),
    val serverId: String? = null,
    val pending: Set<String> = emptySet(),
    val readOnly: Boolean = false,
    val query: String = "",
    val selected: Device? = null,
    val detailLoading: Boolean = false,
    val busy: Boolean = false,
    val dedicatedIpv4: List<String> = emptyList(),
    val dedicatedIpv6: List<String> = emptyList(),
    val dedicatedLimit: Long = 0,
    val error: String? = null,
    val message: String? = null
) {
    val visible: List<Device>
        get() {
            val needle = query.trim()
            if (needle.isEmpty()) return devices
            return devices.filter { it.name.contains(needle, ignoreCase = true) }
        }
}

/** Pesan sekali pakai ditampilkan sebagai teks, bukan resource, agar ViewModel tetap bebas Context. */
object DeviceMessages {
    const val CREATED = "created"
    const val DELETED = "deleted"
    const val SAVED = "saved"
    const val PROFILE_SAVED = "profile_saved"
    const val PROFILE_FAILED = "profile_failed"
    const val DOH_AUTH_ON = "doh_auth_on"
    const val DOH_AUTH_OFF = "doh_auth_off"
    const val PASSWORD_RESET = "password_reset"
}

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

    fun setQuery(value: String) = _state.update { it.copy(query = value) }

    fun refresh() {
        val current = _state.value
        viewModelScope.launch {
            load(current.serverId)
            current.selected?.let { openDevice(it.id) }
        }
    }

    fun clearError() = _state.update { it.copy(error = null) }

    fun clearMessage() = _state.update { it.copy(message = null) }

    // ---- List ---------------------------------------------------------------

    fun openDevice(deviceId: String) {
        _state.update { it.copy(detailLoading = true, error = null) }
        viewModelScope.launch {
            when (val result = analytics.device(deviceId)) {
                is ApiResult.Success -> {
                    _state.update { it.copy(selected = result.data, detailLoading = false) }
                    loadDedicated(deviceId)
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        detailLoading = false,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
            }
        }
    }

    fun closeDevice() = _state.update {
        it.copy(selected = null, dedicatedIpv4 = emptyList(), dedicatedIpv6 = emptyList())
    }

    fun create(name: String, type: String) {
        val current = _state.value
        val serverId = current.serverId ?: return
        if (current.readOnly || current.busy) return
        if (name.isBlank()) {
            _state.update { it.copy(error = container.appContext.getString(dev.ridho.agdnsc.R.string.device_name_required)) }
            return
        }

        _state.update { it.copy(busy = true, error = null, message = null) }
        viewModelScope.launch {
            when (val result = analytics.createDevice(name.trim(), type, serverId)) {
                is ApiResult.Success -> {
                    _state.update {
                        it.copy(busy = false, message = DeviceMessages.CREATED, query = "")
                    }
                    load(serverId)
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        busy = false,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
            }
        }
    }

    fun deleteDevice(deviceId: String) {
        val current = _state.value
        if (current.readOnly || current.busy) return
        _state.update { it.copy(busy = true, error = null, message = null) }
        viewModelScope.launch {
            when (val result = analytics.deleteDevice(deviceId)) {
                is ApiResult.Success -> {
                    _state.update {
                        it.copy(
                            busy = false,
                            selected = null,
                            devices = it.devices.filterNot { device -> device.id == deviceId },
                            message = DeviceMessages.DELETED
                        )
                    }
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        busy = false,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
            }
        }
    }

    // ---- Detail -------------------------------------------------------------

    fun saveName(name: String) {
        val device = _state.value.selected ?: return
        if (_state.value.readOnly || name.isBlank() || name.trim() == device.name) return

        _state.update { it.copy(busy = true, error = null, message = null) }
        viewModelScope.launch {
            when (val result = analytics.updateDevice(device.id, name = name.trim())) {
                is ApiResult.Success -> {
                    _state.update {
                        it.copy(
                            busy = false,
                            message = DeviceMessages.SAVED,
                            devices = it.devices.map { item ->
                                if (item.id == device.id) item.copy(name = name.trim()) else item
                            }
                        )
                    }
                    openDevice(device.id)
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        busy = false,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
            }
        }
    }

    fun saveType(type: String) {
        val device = _state.value.selected ?: return
        if (_state.value.readOnly || type == device.type) return

        _state.update { it.copy(busy = true, error = null, message = null) }
        viewModelScope.launch {
            when (val result = analytics.updateDevice(device.id, type = type)) {
                is ApiResult.Success -> {
                    _state.update { it.copy(busy = false, message = DeviceMessages.SAVED) }
                    openDevice(device.id)
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        busy = false,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
            }
        }
    }

    fun setProtection(deviceId: String, enabled: Boolean) {
        val current = _state.value
        if (current.readOnly || deviceId in current.pending) return

        val previous = current.devices
        val previousSelected = current.selected
        _state.update {
            it.copy(
                devices = it.devices.map { device ->
                    if (device.id == deviceId) device.copy(protectionEnabled = enabled) else device
                },
                selected = it.selected?.let { device ->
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
                        selected = previousSelected,
                        pending = it.pending - deviceId,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
            }
        }
    }

    fun setDetectDohAuthOnly(enabled: Boolean) {
        val device = _state.value.selected ?: return
        if (_state.value.readOnly) return
        if (enabled && !device.dohAuthEnabled) {
            _state.update {
                it.copy(error = container.appContext.getString(dev.ridho.agdnsc.R.string.device_doh_auth_first))
            }
            return
        }

        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            when (val result = analytics.setDetectDohAuthOnly(device.id, enabled)) {
                is ApiResult.Success -> {
                    _state.update {
                        it.copy(
                            busy = false,
                            selected = it.selected?.copy(detectDohAuthOnly = enabled),
                            message = DeviceMessages.SAVED
                        )
                    }
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        busy = false,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
            }
        }
    }

    fun enableDohAuth() {
        val device = _state.value.selected ?: return
        runDeviceAction(DeviceMessages.DOH_AUTH_ON) { analytics.enableDohAuth(device.id) }
    }

    fun disableDohAuth() {
        val device = _state.value.selected ?: return
        runDeviceAction(DeviceMessages.DOH_AUTH_OFF) { analytics.disableDohAuth(device.id) }
    }

    fun resetDohPassword() {
        val device = _state.value.selected ?: return
        runDeviceAction(DeviceMessages.PASSWORD_RESET) { analytics.resetDohPassword(device.id) }
    }

    fun downloadProfile(doh: Boolean, uri: Uri) {
        val device = _state.value.selected ?: return
        _state.update { it.copy(busy = true, error = null, message = null) }
        viewModelScope.launch {
            when (val result = analytics.mobileConfig(device.id, doh)) {
                is ApiResult.Success -> {
                    val saved = withContext(Dispatchers.IO) {
                        runCatching {
                            container.appContext.contentResolver.openOutputStream(uri)?.use { stream ->
                                stream.write(result.data.toByteArray())
                            }
                        }.isSuccess
                    }
                    _state.update {
                        it.copy(
                            busy = false,
                            message = if (saved) DeviceMessages.PROFILE_SAVED else null,
                            error = if (saved) null
                            else container.appContext.getString(dev.ridho.agdnsc.R.string.device_profile_failed)
                        )
                    }
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        busy = false,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
            }
        }
    }

    // ---- Dedicated IPv4 -----------------------------------------------------

    fun linkDedicatedIpv4(ip: String) {
        val device = _state.value.selected ?: return
        if (ip.isBlank() || _state.value.readOnly) return
        _state.update { it.copy(busy = true, error = null, message = null) }
        viewModelScope.launch {
            when (val result = analytics.linkDedicatedIpv4(device.id, ip.trim())) {
                is ApiResult.Success -> {
                    _state.update { it.copy(busy = false, message = DeviceMessages.SAVED) }
                    loadDedicated(device.id)
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        busy = false,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
            }
        }
    }

    fun unlinkDedicatedIpv4(ip: String) {
        val device = _state.value.selected ?: return
        if (_state.value.readOnly) return
        _state.update { it.copy(busy = true, error = null, message = null) }
        viewModelScope.launch {
            when (val result = analytics.unlinkDedicatedIpv4(device.id, ip)) {
                is ApiResult.Success -> {
                    _state.update {
                        it.copy(
                            busy = false,
                            dedicatedIpv4 = it.dedicatedIpv4 - ip,
                            message = DeviceMessages.SAVED
                        )
                    }
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        busy = false,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
            }
        }
    }

    // ---- Internals ----------------------------------------------------------

    private fun runDeviceAction(successMessage: String, block: suspend () -> ApiResult<Unit>) {
        val device = _state.value.selected ?: return
        if (_state.value.readOnly || _state.value.busy) return
        _state.update { it.copy(busy = true, error = null, message = null) }
        viewModelScope.launch {
            when (val result = block()) {
                is ApiResult.Success -> {
                    _state.update { it.copy(busy = false, message = successMessage) }
                    openDevice(device.id)
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        busy = false,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
            }
        }
    }

    private fun loadDedicated(deviceId: String) {
        val limit = sessionRepo.state.value.data?.limits?.dedicatedIpv4?.limit ?: 0
        _state.update { it.copy(dedicatedLimit = limit) }
        if (limit <= 0) return

        viewModelScope.launch {
            when (val result = analytics.dedicatedAddresses(deviceId)) {
                is ApiResult.Success -> _state.update {
                    it.copy(dedicatedIpv4 = result.data.first, dedicatedIpv6 = result.data.second)
                }
                is ApiResult.Failure -> Unit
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
