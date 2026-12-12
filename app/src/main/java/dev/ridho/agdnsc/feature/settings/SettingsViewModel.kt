package dev.ridho.agdnsc.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.ErrorMapper
import dev.ridho.agdnsc.core.util.Debouncer
import dev.ridho.agdnsc.data.mapper.DnsSettingsPatch
import dev.ridho.agdnsc.di.AppContainer
import dev.ridho.agdnsc.domain.model.BlockingMode
import dev.ridho.agdnsc.domain.model.DnsServer
import dev.ridho.agdnsc.domain.model.ServerSettings
import dev.ridho.agdnsc.domain.model.SessionStatus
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
    val servers: List<DnsServer> = emptyList(),
    val copying: Boolean = false,
    val error: String? = null,
    val message: String? = null
)

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val sessionRepo = container.sessionRepository
    private val serverRepo = container.serverRepository

    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    private val pendingChanges = linkedMapOf<String, Any?>()
    private val previousValues = mutableMapOf<String, Any?>()
    private val debouncer = Debouncer(viewModelScope, DEBOUNCE_MS)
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
                    _state.update { it.copy(servers = servers) }
                    if (serverId == null || server == null) {
                        _state.update {
                            it.copy(
                                loading = false,
                                serverId = serverId,
                                serverName = "",
                                settings = null,
                                readOnly = data?.accessLevel?.canEdit == false,
                                offline = data?.offline == true
                            )
                        }
                        return@collectLatest
                    }
                    _state.update {
                        it.copy(
                            serverId = serverId,
                            serverName = server.name,
                            readOnly = data?.accessLevel?.canEdit == false,
                            offline = data?.offline == true
                        )
                    }
                    load(serverId)
                }
        }

        viewModelScope.launch {
            container.advancedMode.collect { value ->
                _state.update { it.copy(advanced = value) }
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
                    error = ErrorMapper.userMessage(container.appContext, result.error)
                )
            }
        }
    }

    fun setBoolean(field: String, value: Boolean) {
        val current = _state.value
        val settings = current.settings ?: return
        if (current.readOnly) return

        previousValues.putIfAbsent(field, SettingsFields.read(settings, field))
        _state.update {
            it.copy(
                settings = SettingsFields.write(it.settings ?: settings, field, value),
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

    fun clearMessage() = _state.update { it.copy(message = null) }

    /**
     * Menyalin sakelar utama ke server lain. Daftar filter, aturan, jadwal, dan entri
     * akses sengaja tidak ikut: array di API bersifat replace, jadi menyalinnya bisa
     * menghapus isi server tujuan.
     */
    fun copySettingsTo(targetIds: List<String>) {
        val settings = _state.value.settings ?: return
        if (targetIds.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(copying = true) }
            val patch = copyPatch(settings).build()
            var done = 0
            var failed = 0
            targetIds.forEach { id ->
                when (serverRepo.patchSettings(id, patch)) {
                    is ApiResult.Success -> done++
                    is ApiResult.Failure -> failed++
                }
            }
            val message = if (failed == 0) {
                container.appContext.resources.getQuantityString(
                    dev.ridho.agdnsc.R.plurals.settings_copy_done,
                    done,
                    done
                )
            } else {
                container.appContext.getString(dev.ridho.agdnsc.R.string.settings_copy_partial, done, failed)
            }
            _state.update { it.copy(copying = false, message = message) }
        }
    }

    private fun copyPatch(settings: ServerSettings): DnsSettingsPatch {
        val safebrowsing = settings.safebrowsing
        val parental = settings.parental
        val patch = DnsSettingsPatch()
            .protectionEnabled(settings.protectionEnabled)
            .blockTtlSeconds(settings.blockTtlSeconds)
            .blockChromePrefetch(settings.blockChromePrefetch)
            .blockFirefoxCanary(settings.blockFirefoxCanary)
            .blockPrivateRelay(settings.blockPrivateRelay)
            .ipLogEnabled(settings.ipLogEnabled)
            .autoConnectDevices(settings.autoConnectDevicesEnabled)
            .nestedBoolean("filter_lists_settings", "enabled", settings.filterLists.enabled)
            .nestedBoolean("user_rules_settings", "enabled", settings.userRules.enabled)
            .nestedBoolean("access_settings", "enabled", settings.access.enabled)
            .nestedBoolean("access_settings", "block_known_scanners", settings.access.blockKnownScanners)
            .nestedBoolean("parental_control_settings", "enabled", parental.enabled)
            .nestedBoolean("parental_control_settings", "block_adult_websites_enabled", parental.blockAdult)
            .nestedBoolean("parental_control_settings", "engines_safe_search_enabled", parental.enginesSafeSearch)
            .nestedBoolean("parental_control_settings", "youtube_safe_search_enabled", parental.youtubeSafeSearch)
            .nestedBoolean("safebrowsing_settings", "enabled", safebrowsing.enabled)
            .nestedBoolean("safebrowsing_settings", "block_dangerous_domains", safebrowsing.blockDangerousDomains)
            .nestedBoolean("safebrowsing_settings", "block_nrd", safebrowsing.blockNrd)
            .nestedBoolean("safebrowsing_settings", "homoglyph_protection_enabled", safebrowsing.homoglyph)
            .nestedBoolean("safebrowsing_settings", "typosquatting_protection_enabled", safebrowsing.typosquatting)
        settings.blockingMode.mode.apiValue?.let { value ->
            patch.nestedString("blocking_mode_settings", "blocking_mode", value)
        }
        return patch
    }

    // ---- Optimistic queue ----------------------------------------------------

    private fun scheduleFlush() {
        if (flushing) return
        debouncer.schedule { flushLoop() }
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
                            it.copy(error = ErrorMapper.userMessage(container.appContext, result.error))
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

    private fun buildPatch(batch: Map<String, Any?>): DnsSettingsPatch {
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
                    settings = SettingsFields.write(settings, field, previousValues[field])
                }
            }
            state.copy(settings = settings, pending = state.pending - keys)
        }
        keys.forEach { previousValues.remove(it) }
    }

    private companion object {
        const val DEBOUNCE_MS = 350L
    }
}
