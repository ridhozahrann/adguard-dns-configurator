package dev.ridho.agdnsc.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.ErrorMapper
import dev.ridho.agdnsc.data.mapper.DnsSettingsPatch
import dev.ridho.agdnsc.di.AppContainer
import dev.ridho.agdnsc.domain.model.BlockingMode
import dev.ridho.agdnsc.domain.model.ServerSettings
import dev.ridho.agdnsc.domain.model.SessionStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val loading: Boolean = true,
    val serverName: String = "",
    val serverId: String? = null,
    val settings: ServerSettings? = null,
    val pending: Set<String> = emptySet(),
    val stale: Boolean = false,
    val offline: Boolean = false,
    val readOnly: Boolean = false,
    val advanced: Boolean = false,
    val error: String? = null,
    val message: String? = null
)

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val sessionRepo = container.sessionRepository
    private val serverRepo = container.serverRepository

    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    private val pendingChanges = linkedMapOf<String, Any>()
    private val previousValues = mutableMapOf<String, Any?>()
    private var debounceJob: Job? = null
    private var flushing = false

    init {
        viewModelScope.launch {
            combine(
                sessionRepo.activeServerId,
                sessionRepo.state,
                sessionRepo.servers
            ) { serverId, session, servers -> Triple(serverId, session, servers) }
                .collectLatest { (serverId, session, servers) ->
                    if (session.status != SessionStatus.SIGNED_IN) return@collectLatest
                    val data = session.data
                    val server = servers.firstOrNull { it.id == serverId }
                    if (serverId == null || server == null) {
                        _state.update {
                            it.copy(
                                loading = false,
                                serverId = serverId,
                                serverName = "",
                                settings = null,
                                readOnly = data?.accessLevel?.canEdit == false,
                                offline = data?.offline == true,
                                advanced = container.prefs.advancedMode
                            )
                        }
                        return@collectLatest
                    }
                    _state.update {
                        it.copy(
                            serverId = serverId,
                            serverName = server.name,
                            readOnly = data?.accessLevel?.canEdit == false,
                            offline = data?.offline == true,
                            advanced = container.prefs.advancedMode
                        )
                    }
                    load(serverId)
                }
        }
    }

    private suspend fun load(serverId: String) {
        _state.update { it.copy(loading = true) }

        val cached = serverRepo.cachedSettings(serverId)
        if (cached != null) {
            _state.update { it.copy(settings = cached.value, stale = true, loading = false) }
        }

        when (val result = serverRepo.fetchSettings(serverId)) {
            is ApiResult.Success -> _state.update {
                it.copy(settings = result.data, stale = false, loading = false, error = null)
            }
            is ApiResult.Failure -> _state.update {
                it.copy(
                    loading = false,
                    stale = cached != null,
                    error = ErrorMapper.userMessage(result.error)
                )
            }
        }
    }

    fun setAdvanced(value: Boolean) {
        container.prefs.advancedMode = value
        _state.update { it.copy(advanced = value) }
    }

    fun setBoolean(field: String, value: Boolean) {
        val current = _state.value
        val settings = current.settings ?: return
        if (current.readOnly) return

        previousValues.putIfAbsent(field, readField(settings, field))
        _state.update {
            it.copy(
                settings = writeField(it.settings ?: settings, field, value),
                pending = it.pending + field,
                error = null
            )
        }
        pendingChanges[field] = value
        scheduleFlush()
    }

    fun setBlockTtlSeconds(value: Int) {
        val clamped = value.coerceIn(0, 3600)
        val current = _state.value
        val settings = current.settings ?: return
        if (current.readOnly) return

        previousValues.putIfAbsent("block_ttl_seconds", settings.blockTtlSeconds)
        _state.update {
            it.copy(
                settings = (it.settings ?: settings).copy(blockTtlSeconds = clamped),
                pending = it.pending + "block_ttl_seconds"
            )
        }
        pendingChanges["block_ttl_seconds"] = clamped
        scheduleFlush()
    }

    fun setBlockingMode(mode: BlockingMode) {
        if (mode == BlockingMode.UNKNOWN) return
        val current = _state.value
        val settings = current.settings ?: return
        if (current.readOnly) return

        previousValues.putIfAbsent("blocking_mode_settings", settings.blockingMode.mode)
        _state.update {
            it.copy(
                settings = (it.settings ?: settings).copy(
                    blockingMode = (it.settings ?: settings).blockingMode.copy(mode = mode)
                ),
                pending = it.pending + "blocking_mode_settings"
            )
        }
        pendingChanges["blocking_mode_settings"] = mode
        scheduleFlush()
    }

    fun refresh() {
        val serverId = _state.value.serverId ?: return
        viewModelScope.launch { load(serverId) }
    }

    fun clearError() = _state.update { it.copy(error = null) }

    // ---- Optimistic queue ----------------------------------------------------

    private fun scheduleFlush() {
        if (flushing) return
        debounceJob?.cancel()
        debounceJob = viewModelScope.launch {
            delay(DEBOUNCE_MS)
            flushLoop()
        }
    }

    private suspend fun flushLoop() {
        if (flushing) return
        flushing = true
        try {
            while (pendingChanges.isNotEmpty()) {
                val batch = pendingChanges.toMap()
                pendingChanges.clear()
                val serverId = _state.value.serverId ?: break
                if (_state.value.settings == null) break

                val patch = buildPatch(batch)
                if (patch.isEmpty()) {
                    markDone(batch.keys)
                    continue
                }

                when (val result = serverRepo.patchSettings(serverId, patch.build())) {
                    is ApiResult.Success -> {
                        markDone(batch.keys)
                        serverRepo.fetchSettings(serverId)
                    }
                    is ApiResult.Failure -> {
                        rollback(batch.keys)
                        _state.update {
                            it.copy(error = ErrorMapper.userMessage(result.error))
                        }
                        return
                    }
                }
            }
        } finally {
            flushing = false
            if (pendingChanges.isNotEmpty()) scheduleFlush()
        }
    }

    private fun buildPatch(batch: Map<String, Any>): DnsSettingsPatch {
        val patch = DnsSettingsPatch()
        batch.forEach { (field, value) ->
            when (field) {
                "protection_enabled" -> patch.boolean(field, value as Boolean)
                "ip_log_enabled" -> patch.boolean(field, value as Boolean)
                "block_chrome_prefetch" -> patch.boolean(field, value as Boolean)
                "block_firefox_canary" -> patch.boolean(field, value as Boolean)
                "block_private_relay" -> patch.boolean(field, value as Boolean)
                "auto_connect_devices_enabled" -> patch.boolean(field, value as Boolean)
                "block_ttl_seconds" -> patch.int(field, value as Int)

                "safebrowsing_settings.enabled" ->
                    patch.nestedBoolean("safebrowsing_settings", "enabled", value as Boolean)
                "safebrowsing_settings.block_dangerous_domains" ->
                    patch.nestedBoolean("safebrowsing_settings", "block_dangerous_domains", value as Boolean)
                "safebrowsing_settings.block_nrd" ->
                    patch.nestedBoolean("safebrowsing_settings", "block_nrd", value as Boolean)
                "safebrowsing_settings.homoglyph_protection_enabled" ->
                    patch.nestedBoolean("safebrowsing_settings", "homoglyph_protection_enabled", value as Boolean)
                "safebrowsing_settings.typosquatting_protection_enabled" ->
                    patch.nestedBoolean("safebrowsing_settings", "typosquatting_protection_enabled", value as Boolean)

                "parental_control_settings.enabled" ->
                    patch.nestedBoolean("parental_control_settings", "enabled", value as Boolean)
                "parental_control_settings.block_adult_websites_enabled" ->
                    patch.nestedBoolean("parental_control_settings", "block_adult_websites_enabled", value as Boolean)
                "parental_control_settings.engines_safe_search_enabled" ->
                    patch.nestedBoolean("parental_control_settings", "engines_safe_search_enabled", value as Boolean)
                "parental_control_settings.youtube_safe_search_enabled" ->
                    patch.nestedBoolean("parental_control_settings", "youtube_safe_search_enabled", value as Boolean)

                "filter_lists_settings.enabled" ->
                    patch.nestedBoolean("filter_lists_settings", "enabled", value as Boolean)
                "user_rules_settings.enabled" ->
                    patch.nestedBoolean("user_rules_settings", "enabled", value as Boolean)

                "access_settings.enabled" ->
                    patch.nestedBoolean("access_settings", "enabled", value as Boolean)
                "access_settings.block_known_scanners" ->
                    patch.nestedBoolean("access_settings", "block_known_scanners", value as Boolean)

                "blocking_mode_settings" -> {
                    val mode = value as? BlockingMode ?: return@forEach
                    val apiValue = mode.apiValue ?: return@forEach
                    patch.nestedString("blocking_mode_settings", "blocking_mode", apiValue)
                }
            }
        }
        return patch
    }

    private fun markDone(keys: Set<String>) {
        _state.update { it.copy(pending = it.pending - keys) }
        keys.forEach { previousValues.remove(it) }
    }

    private fun rollback(keys: Set<String>) {
        _state.update { state ->
            var settings = state.settings
            keys.forEach { field ->
                if (settings != null && previousValues.containsKey(field)) {
                    settings = writeField(settings, field, previousValues[field])
                }
            }
            state.copy(settings = settings, pending = state.pending - keys)
        }
        keys.forEach { previousValues.remove(it) }
    }

    private fun readField(settings: ServerSettings, field: String): Any? = when (field) {
        "protection_enabled" -> settings.protectionEnabled
        "ip_log_enabled" -> settings.ipLogEnabled
        "block_chrome_prefetch" -> settings.blockChromePrefetch
        "block_firefox_canary" -> settings.blockFirefoxCanary
        "block_private_relay" -> settings.blockPrivateRelay
        "auto_connect_devices_enabled" -> settings.autoConnectDevicesEnabled
        "block_ttl_seconds" -> settings.blockTtlSeconds
        "blocking_mode_settings" -> settings.blockingMode.mode
        "safebrowsing_settings.enabled" -> settings.safebrowsing.enabled
        "safebrowsing_settings.block_dangerous_domains" -> settings.safebrowsing.blockDangerousDomains
        "safebrowsing_settings.block_nrd" -> settings.safebrowsing.blockNrd
        "safebrowsing_settings.homoglyph_protection_enabled" -> settings.safebrowsing.homoglyph
        "safebrowsing_settings.typosquatting_protection_enabled" -> settings.safebrowsing.typosquatting
        "parental_control_settings.enabled" -> settings.parental.enabled
        "parental_control_settings.block_adult_websites_enabled" -> settings.parental.blockAdult
        "parental_control_settings.engines_safe_search_enabled" -> settings.parental.enginesSafeSearch
        "parental_control_settings.youtube_safe_search_enabled" -> settings.parental.youtubeSafeSearch
        "filter_lists_settings.enabled" -> settings.filterLists.enabled
        "user_rules_settings.enabled" -> settings.userRules.enabled
        "access_settings.enabled" -> settings.access.enabled
        "access_settings.block_known_scanners" -> settings.access.blockKnownScanners
        else -> null
    }

    private fun writeField(settings: ServerSettings, field: String, value: Any?): ServerSettings = when (field) {
        "protection_enabled" -> settings.copy(protectionEnabled = value as? Boolean ?: false)
        "ip_log_enabled" -> settings.copy(ipLogEnabled = value as? Boolean ?: false)
        "block_chrome_prefetch" -> settings.copy(blockChromePrefetch = value as? Boolean ?: false)
        "block_firefox_canary" -> settings.copy(blockFirefoxCanary = value as? Boolean ?: false)
        "block_private_relay" -> settings.copy(blockPrivateRelay = value as? Boolean ?: false)
        "auto_connect_devices_enabled" -> settings.copy(autoConnectDevicesEnabled = value as? Boolean ?: false)
        "block_ttl_seconds" -> settings.copy(blockTtlSeconds = value as? Int ?: settings.blockTtlSeconds)
        "blocking_mode_settings" -> settings.copy(
            blockingMode = settings.blockingMode.copy(
                mode = value as? BlockingMode ?: BlockingMode.UNKNOWN
            )
        )
        "safebrowsing_settings.enabled" ->
            settings.copy(safebrowsing = settings.safebrowsing.copy(enabled = value as? Boolean ?: false))
        "safebrowsing_settings.block_dangerous_domains" ->
            settings.copy(safebrowsing = settings.safebrowsing.copy(blockDangerousDomains = value as? Boolean ?: false))
        "safebrowsing_settings.block_nrd" ->
            settings.copy(safebrowsing = settings.safebrowsing.copy(blockNrd = value as? Boolean ?: false))
        "safebrowsing_settings.homoglyph_protection_enabled" ->
            settings.copy(safebrowsing = settings.safebrowsing.copy(homoglyph = value as? Boolean ?: false))
        "safebrowsing_settings.typosquatting_protection_enabled" ->
            settings.copy(safebrowsing = settings.safebrowsing.copy(typosquatting = value as? Boolean ?: false))
        "parental_control_settings.enabled" ->
            settings.copy(parental = settings.parental.copy(enabled = value as? Boolean ?: false))
        "parental_control_settings.block_adult_websites_enabled" ->
            settings.copy(parental = settings.parental.copy(blockAdult = value as? Boolean ?: false))
        "parental_control_settings.engines_safe_search_enabled" ->
            settings.copy(parental = settings.parental.copy(enginesSafeSearch = value as? Boolean ?: false))
        "parental_control_settings.youtube_safe_search_enabled" ->
            settings.copy(parental = settings.parental.copy(youtubeSafeSearch = value as? Boolean ?: false))
        "filter_lists_settings.enabled" ->
            settings.copy(filterLists = settings.filterLists.copy(enabled = value as? Boolean ?: false))
        "user_rules_settings.enabled" ->
            settings.copy(userRules = settings.userRules.copy(enabled = value as? Boolean ?: false))
        "access_settings.enabled" ->
            settings.copy(access = settings.access.copy(enabled = value as? Boolean ?: false))
        "access_settings.block_known_scanners" ->
            settings.copy(access = settings.access.copy(blockKnownScanners = value as? Boolean ?: false))
        else -> settings
    }

    private companion object {
        const val DEBOUNCE_MS = 350L
    }
}
