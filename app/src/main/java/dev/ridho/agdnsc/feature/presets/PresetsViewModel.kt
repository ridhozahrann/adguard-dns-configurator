package dev.ridho.agdnsc.feature.presets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.ErrorMapper
import dev.ridho.agdnsc.data.mapper.SettingsCodec
import dev.ridho.agdnsc.di.AppContainer
import dev.ridho.agdnsc.domain.model.FilterList
import dev.ridho.agdnsc.domain.model.LicenseType
import dev.ridho.agdnsc.domain.model.ServerSettings
import dev.ridho.agdnsc.domain.model.SessionStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PresetsUiState(
    val loading: Boolean = true,
    val serverId: String? = null,
    val current: ServerSettings? = null,
    val previewing: PresetKind? = null,
    val preview: ServerSettings? = null,
    val changes: List<PresetChange> = emptyList(),
    val applying: Boolean = false,
    val undo: ServerSettings? = null,
    val readOnly: Boolean = false,
    val licenseType: LicenseType = LicenseType.UNKNOWN,
    val catalog: List<FilterList> = emptyList(),
    val filtersEnabled: Int = 0,
    val filtersDisabled: Int = 0,
    val filtersMissing: List<String> = emptyList(),
    val matchedFilters: List<FilterList> = emptyList(),
    val error: String? = null,
    val applied: Boolean = false,
    val reverted: Boolean = false,
    val clearUserRules: Boolean = false,
    val clearAccessRules: Boolean = false,
    val bestMatch: PresetKind? = null,
    val matchInfos: Map<PresetKind, PresetMatchInfo> = emptyMap(),
    val snapshots: List<PresetSnapshot> = emptyList()
)

class PresetsViewModel(private val container: AppContainer) : ViewModel() {

    private val sessionRepo = container.sessionRepository
    private val serverRepo = container.serverRepository
    private val snapshotStore = PresetSnapshotStore(container.appContext, container.json)

    private val _state = MutableStateFlow(PresetsUiState())
    val state: StateFlow<PresetsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(sessionRepo.activeServerId, sessionRepo.state) { id, session -> id to session }
                .collectLatest { (serverId, session) ->
                    _state.update {
                        it.copy(
                            serverId = serverId,
                            readOnly = session.data?.accessLevel?.canEdit == false,
                            licenseType = session.data?.license?.type ?: LicenseType.UNKNOWN
                        )
                    }
                    if (session.status == SessionStatus.SIGNED_IN && serverId != null) {
                        load(serverId)
                    }
                }
        }
    }

    fun preview(kind: PresetKind) {
        val current = _state.value.current ?: return
        val outcome = PresetCatalog.apply(kind, current, _state.value.catalog)
        _state.update {
            it.copy(
                previewing = kind,
                preview = outcome.settings,
                changes = PresetCatalog.changes(current, outcome.settings),
                filtersEnabled = outcome.filtersEnabled,
                filtersDisabled = outcome.filtersDisabled,
                filtersMissing = outcome.filtersMissing,
                matchedFilters = outcome.matchedFilters
            )
        }
    }

    fun dismissPreview() = _state.update {
        it.copy(
            previewing = null,
            preview = null,
            changes = emptyList(),
            matchedFilters = emptyList(),
            clearUserRules = false,
            clearAccessRules = false
        )
    }

    fun setClearUserRules(value: Boolean) = _state.update { it.copy(clearUserRules = value) }

    fun setClearAccessRules(value: Boolean) = _state.update { it.copy(clearAccessRules = value) }

    fun clearError() = _state.update { it.copy(error = null) }

    fun apply() {
        val current = _state.value
        val serverId = current.serverId ?: return
        val next = current.preview ?: return
        val before = current.current
        val presetKind = current.previewing
        if (current.readOnly || current.applying) return

        _state.update { it.copy(applying = true, error = null, applied = false, reverted = false) }

        viewModelScope.launch {
            val body = SettingsCodec.encode(
                next,
                clearUserRules = current.clearUserRules,
                clearAccessRules = current.clearAccessRules
            )
            val applied = next.copy(
                userRules = if (current.clearUserRules) {
                    next.userRules.copy(rules = emptyList(), rulesCount = 0)
                } else {
                    next.userRules
                },
                access = if (current.clearAccessRules) {
                    next.access.copy(
                        allowedClients = emptyList(),
                        blockedClients = emptyList(),
                        blockedDomainRules = emptyList()
                    )
                } else {
                    next.access
                }
            )
            if (before != null && presetKind != null) {
                val beforeJson = container.json.encodeToString(
                    kotlinx.serialization.json.JsonObject.serializer(),
                    SettingsCodec.encode(before)
                )
                snapshotStore.save(
                    serverId = serverId,
                    presetName = container.appContext.getString(presetKind.titleRes),
                    settingsJson = beforeJson
                )
            }
            when (val result = serverRepo.patchSettings(serverId, body)) {
                is ApiResult.Success -> _state.update {
                    val catalog = it.catalog
                    it.copy(
                        applying = false,
                        current = applied,
                        undo = before,
                        previewing = null,
                        preview = null,
                        changes = emptyList(),
                        applied = true,
                        filtersEnabled = current.filtersEnabled,
                        filtersDisabled = current.filtersDisabled,
                        filtersMissing = current.filtersMissing,
                        clearUserRules = false,
                        clearAccessRules = false,
                        bestMatch = PresetMatcher.bestMatch(applied, catalog),
                        matchInfos = computeMatchInfos(applied, catalog),
                        snapshots = snapshotStore.list(serverId)
                    )
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        applying = false,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
            }
        }
    }

    fun undo() {
        val current = _state.value
        val serverId = current.serverId ?: return
        val snapshot = current.undo ?: return
        if (current.readOnly || current.applying) return

        _state.update { it.copy(applying = true, error = null) }

        viewModelScope.launch {
            when (val result = serverRepo.patchSettings(serverId, SettingsCodec.encode(snapshot))) {
                is ApiResult.Success -> _state.update {
                    it.copy(
                        applying = false,
                        current = snapshot,
                        undo = null,
                        applied = false,
                        reverted = true,
                        bestMatch = PresetMatcher.bestMatch(snapshot, it.catalog),
                        matchInfos = computeMatchInfos(snapshot, it.catalog)
                    )
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        applying = false,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
            }
        }
    }

    fun restoreSnapshot(snapshot: PresetSnapshot) {
        val current = _state.value
        val serverId = current.serverId ?: return
        if (current.readOnly || current.applying) return

        val jsonObj = runCatching {
            container.json.parseToJsonElement(snapshot.settingsJson)
                as? kotlinx.serialization.json.JsonObject
        }.getOrNull() ?: return
        val restored = runCatching { SettingsCodec.decode(container.json, jsonObj) }.getOrNull() ?: return

        _state.update { it.copy(applying = true, error = null, applied = false, reverted = false) }

        viewModelScope.launch {
            when (val result = serverRepo.patchSettings(serverId, SettingsCodec.encode(restored))) {
                is ApiResult.Success -> _state.update {
                    it.copy(
                        applying = false,
                        current = restored,
                        undo = current.current,
                        reverted = true,
                        bestMatch = PresetMatcher.bestMatch(restored, it.catalog),
                        matchInfos = computeMatchInfos(restored, it.catalog)
                    )
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        applying = false,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
            }
        }
    }

    fun deleteSnapshot(snapshot: PresetSnapshot) {
        val serverId = _state.value.serverId ?: return
        snapshotStore.remove(serverId, snapshot.id)
        _state.update { it.copy(snapshots = snapshotStore.list(serverId)) }
    }

    private suspend fun load(serverId: String) {
        _state.update { it.copy(loading = true, snapshots = snapshotStore.list(serverId)) }
        if (_state.value.catalog.isEmpty()) {
            when (val catalog = serverRepo.listFilterLists()) {
                is ApiResult.Success -> _state.update { it.copy(catalog = catalog.data) }
                is ApiResult.Failure -> Unit
            }
        }
        when (val result = serverRepo.fetchSettings(serverId)) {
            is ApiResult.Success -> _state.update {
                val catalog = it.catalog
                it.copy(
                    loading = false,
                    current = result.data,
                    error = null,
                    bestMatch = PresetMatcher.bestMatch(result.data, catalog),
                    matchInfos = computeMatchInfos(result.data, catalog),
                    snapshots = snapshotStore.list(serverId)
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

    private fun computeMatchInfos(
        settings: ServerSettings,
        catalog: List<FilterList>
    ): Map<PresetKind, PresetMatchInfo> =
        PresetKind.entries.associateWith { PresetMatcher.matchDetails(settings, catalog, it) }
}
