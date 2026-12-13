package dev.ridho.agdnsc.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.ErrorMapper
import dev.ridho.agdnsc.data.mapper.DnsSettingsPatch
import dev.ridho.agdnsc.di.AppContainer
import dev.ridho.agdnsc.domain.model.AccountLimits
import dev.ridho.agdnsc.domain.model.BlockingMode
import dev.ridho.agdnsc.domain.model.ConnectionStatus
import dev.ridho.agdnsc.domain.model.DnsServer
import dev.ridho.agdnsc.domain.model.FilterList
import dev.ridho.agdnsc.domain.model.FixAction
import dev.ridho.agdnsc.domain.model.HealthReport
import dev.ridho.agdnsc.domain.model.LicenseInfo
import dev.ridho.agdnsc.domain.model.ServerSettings
import dev.ridho.agdnsc.domain.model.SessionState
import dev.ridho.agdnsc.domain.model.SessionStatus
import dev.ridho.agdnsc.domain.model.StatsSummary
import dev.ridho.agdnsc.feature.presets.PresetKind
import dev.ridho.agdnsc.feature.presets.PresetMatchInfo
import dev.ridho.agdnsc.feature.presets.PresetMatcher
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface HomeEvent {
    data object ProtectionTurnedOff : HomeEvent
    data object FixApplied : HomeEvent
}

data class HomeUiState(
    val loading: Boolean = true,
    val server: DnsServer? = null,
    val settings: ServerSettings? = null,
    val license: LicenseInfo? = null,
    val limits: AccountLimits? = null,
    val catalog: List<FilterList> = emptyList(),
    val health: HealthReport? = null,
    val presetMatch: PresetKind? = null,
    val closestPreset: PresetMatchInfo? = null,
    val weeklyStats: StatsSummary? = null,
    val privateDns: PrivateDnsState = PrivateDnsState(),
    val connection: ConnectionStatus = ConnectionStatus.UNKNOWN,
    val checkingConnection: Boolean = false,
    val stale: Boolean = false,
    val offline: Boolean = false,
    val readOnly: Boolean = false,
    val noServers: Boolean = false,
    val refreshing: Boolean = false,
    val lastUpdatedAt: Long? = null,
    val error: String? = null
)

class HomeViewModel(private val container: AppContainer) : ViewModel() {

    private val sessionRepo = container.sessionRepository
    private val serverRepo = container.serverRepository
    private val analyticsRepo = container.analyticsRepository
    private val probe = ConnectionProbe()

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<HomeEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<HomeEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            combine(
                sessionRepo.activeServerId,
                sessionRepo.state,
                sessionRepo.servers,
                serverRepo.settingsRevision
            ) { serverId, session, servers, _ -> Triple(serverId, session, servers) }
                .collectLatest { (serverId, session, servers) ->
                    if (session.status != SessionStatus.SIGNED_IN) return@collectLatest
                    if (serverId == null || servers.isEmpty()) {
                        _state.update {
                            it.copy(
                                loading = false,
                                noServers = true,
                                server = null,
                                license = session.data?.license,
                                limits = session.data?.limits,
                                offline = session.data?.offline == true
                            )
                        }
                        return@collectLatest
                    }
                    _state.update { it.copy(noServers = false) }
                    load(serverId, session, servers)
                }
        }
    }

    private suspend fun load(
        serverId: String,
        session: SessionState,
        servers: List<DnsServer>
    ) {
        val server = servers.firstOrNull { it.id == serverId }
        val data = session.data

        _state.update {
            it.copy(
                loading = true,
                server = server,
                license = data?.license,
                limits = data?.limits,
                offline = data?.offline == true,
                readOnly = data?.accessLevel?.canEdit == false
            )
        }

        if (_state.value.catalog.isEmpty()) {
            when (val catalog = serverRepo.listFilterLists()) {
                is ApiResult.Success -> _state.update { it.copy(catalog = catalog.data) }
                is ApiResult.Failure -> Unit
            }
        }

        val cached = serverRepo.cachedSettings(serverId)
        if (cached != null && _state.value.settings == null) {
            _state.update { it.copy(settings = cached.value, stale = true) }
            recompute()
        }

        when (val result = serverRepo.fetchSettings(serverId)) {
            is ApiResult.Success -> {
                _state.update {
                    it.copy(
                        settings = result.data,
                        stale = false,
                        loading = false,
                        lastUpdatedAt = System.currentTimeMillis(),
                        error = null
                    )
                }
                recompute()
            }
            is ApiResult.Failure -> {
                _state.update {
                    it.copy(
                        loading = false,
                        stale = cached != null,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
                recompute()
            }
        }

        when (val weekly = analyticsRepo.statsTime("LAST_DAYS_7", serverId)) {
            is ApiResult.Success -> {
                val queries = weekly.data.sumOf { it.queries }
                val blocked = weekly.data.sumOf { it.blocked }
                _state.update { it.copy(weeklyStats = StatsSummary(queries, blocked)) }
            }
            is ApiResult.Failure -> Unit
        }
    }

    fun refresh() {
        if (_state.value.refreshing) return
        _state.update { it.copy(refreshing = true, error = null) }
        viewModelScope.launch {
            try {
                sessionRepo.refresh()
                val serverId = sessionRepo.activeServerId.value ?: return@launch
                when (val result = serverRepo.fetchSettings(serverId)) {
                    is ApiResult.Success -> {
                        _state.update {
                            it.copy(
                                settings = result.data,
                                stale = false,
                                lastUpdatedAt = System.currentTimeMillis(),
                                error = null
                            )
                        }
                        recompute()
                    }
                    is ApiResult.Failure -> _state.update {
                        it.copy(error = ErrorMapper.userMessage(container.appContext, result.error))
                    }
                }
            } finally {
                _state.update { it.copy(refreshing = false) }
            }
        }
    }

    /** Muat ulang saat Home kembali aktif, tapi jangan spam jaringan. */
    fun refreshIfStale(maxAgeMs: Long = 30_000) {
        val current = _state.value
        if (current.loading || current.refreshing || current.noServers) return
        val last = current.lastUpdatedAt ?: return refresh()
        if (System.currentTimeMillis() - last > maxAgeMs) refresh()
    }

    fun setProtection(enabled: Boolean, fromFix: Boolean = false) {
        val snapshot = _state.value
        val settings = snapshot.settings ?: return
        val serverId = snapshot.server?.id ?: return
        if (snapshot.readOnly) return

        _state.update { it.copy(settings = settings.copy(protectionEnabled = enabled)) }
        recompute()

        viewModelScope.launch {
            val patch = DnsSettingsPatch().protectionEnabled(enabled).build()
            when (val result = serverRepo.patchSettings(serverId, patch)) {
                is ApiResult.Success -> {
                    if (!enabled) _events.tryEmit(HomeEvent.ProtectionTurnedOff)
                    else if (fromFix) _events.tryEmit(HomeEvent.FixApplied)
                }
                is ApiResult.Failure -> {
                    _state.update {
                        it.copy(
                            settings = it.settings?.copy(protectionEnabled = settings.protectionEnabled),
                            error = ErrorMapper.userMessage(container.appContext, result.error)
                        )
                    }
                    recompute()
                }
            }
        }
    }

    fun applyFix(action: FixAction) {
        when (action) {
            is FixAction.SetProtection -> setProtection(action.enabled, fromFix = true)
            is FixAction.SetSafebrowsing -> setSafebrowsing(action.enabled)
            is FixAction.SetBlockingMode -> setBlockingMode(action.mode)
            is FixAction.SetUserRulesEnabled -> setUserRulesEnabled(action.enabled)
            is FixAction.SetBlockPrivateRelay -> setBlockPrivateRelay(action.enabled)
            else -> Unit
        }
    }

    private fun setSafebrowsing(enabled: Boolean) {
        val snapshot = _state.value
        val settings = snapshot.settings ?: return
        val serverId = snapshot.server?.id ?: return
        if (snapshot.readOnly) return

        val updated = settings.copy(
            safebrowsing = settings.safebrowsing.copy(
                enabled = enabled,
                blockDangerousDomains = if (enabled) true else settings.safebrowsing.blockDangerousDomains
            )
        )
        _state.update { it.copy(settings = updated) }
        recompute()

        viewModelScope.launch {
            val patch = DnsSettingsPatch()
                .nestedBoolean("safebrowsing_settings", "enabled", enabled)
                .apply {
                    if (enabled) {
                        nestedBoolean("safebrowsing_settings", "block_dangerous_domains", true)
                    }
                }
                .build()
            when (val result = serverRepo.patchSettings(serverId, patch)) {
                is ApiResult.Success -> _events.tryEmit(HomeEvent.FixApplied)
                is ApiResult.Failure -> {
                    _state.update {
                        it.copy(
                            settings = it.settings?.copy(safebrowsing = settings.safebrowsing),
                            error = ErrorMapper.userMessage(container.appContext, result.error)
                        )
                    }
                    recompute()
                }
            }
        }
    }

    private fun setBlockingMode(mode: BlockingMode) {
        val snapshot = _state.value
        val settings = snapshot.settings ?: return
        val serverId = snapshot.server?.id ?: return
        if (snapshot.readOnly) return

        val updated = settings.copy(blockingMode = settings.blockingMode.copy(mode = mode))
        _state.update { it.copy(settings = updated) }
        recompute()

        viewModelScope.launch {
            val apiValue = mode.apiValue ?: return@launch
            val patch = DnsSettingsPatch()
                .nestedString("blocking_mode_settings", "blocking_mode", apiValue)
                .build()
            when (val result = serverRepo.patchSettings(serverId, patch)) {
                is ApiResult.Success -> _events.tryEmit(HomeEvent.FixApplied)
                is ApiResult.Failure -> {
                    _state.update {
                        it.copy(
                            settings = it.settings?.copy(blockingMode = settings.blockingMode),
                            error = ErrorMapper.userMessage(container.appContext, result.error)
                        )
                    }
                    recompute()
                }
            }
        }
    }

    private fun setUserRulesEnabled(enabled: Boolean) {
        val snapshot = _state.value
        val settings = snapshot.settings ?: return
        val serverId = snapshot.server?.id ?: return
        if (snapshot.readOnly) return

        val updated = settings.copy(userRules = settings.userRules.copy(enabled = enabled))
        _state.update { it.copy(settings = updated) }
        recompute()

        viewModelScope.launch {
            val patch = DnsSettingsPatch()
                .nestedBoolean("user_rules_settings", "enabled", enabled)
                .build()
            when (val result = serverRepo.patchSettings(serverId, patch)) {
                is ApiResult.Success -> _events.tryEmit(HomeEvent.FixApplied)
                is ApiResult.Failure -> {
                    _state.update {
                        it.copy(
                            settings = it.settings?.copy(userRules = settings.userRules),
                            error = ErrorMapper.userMessage(container.appContext, result.error)
                        )
                    }
                    recompute()
                }
            }
        }
    }

    private fun setBlockPrivateRelay(enabled: Boolean) {
        val snapshot = _state.value
        val settings = snapshot.settings ?: return
        val serverId = snapshot.server?.id ?: return
        if (snapshot.readOnly) return

        val updated = settings.copy(blockPrivateRelay = enabled)
        _state.update { it.copy(settings = updated) }
        recompute()

        viewModelScope.launch {
            val patch = DnsSettingsPatch()
                .blockPrivateRelay(enabled)
                .build()
            when (val result = serverRepo.patchSettings(serverId, patch)) {
                is ApiResult.Success -> _events.tryEmit(HomeEvent.FixApplied)
                is ApiResult.Failure -> {
                    _state.update {
                        it.copy(
                            settings = it.settings?.copy(blockPrivateRelay = settings.blockPrivateRelay),
                            error = ErrorMapper.userMessage(container.appContext, result.error)
                        )
                    }
                    recompute()
                }
            }
        }
    }

    fun checkConnection() {
        if (_state.value.checkingConnection) return
        _state.update {
            it.copy(
                checkingConnection = true,
                privateDns = PrivateDnsInspector.inspect(container.appContext)
            )
        }
        viewModelScope.launch {
            val status = probe.check()
            _state.update {
                it.copy(
                    connection = status,
                    privateDns = PrivateDnsInspector.inspect(container.appContext),
                    checkingConnection = false
                )
            }
        }
    }

    fun clearError() = _state.update { it.copy(error = null) }

    private fun recompute() {
        val current = _state.value
        val settings = current.settings ?: return
        val report = HealthAudit.evaluate(
            settings = settings,
            devicesCount = current.server?.devicesCount ?: 0,
            limits = current.limits ?: AccountLimits(),
            catalog = current.catalog,
            licenseType = current.license?.type ?: dev.ridho.agdnsc.domain.model.LicenseType.UNKNOWN
        )
        val preset = PresetMatcher.bestMatch(settings, current.catalog)
        val closest = PresetMatcher.closestMatch(settings, current.catalog)
        _state.update { it.copy(health = report, presetMatch = preset, closestPreset = closest) }
    }
}
