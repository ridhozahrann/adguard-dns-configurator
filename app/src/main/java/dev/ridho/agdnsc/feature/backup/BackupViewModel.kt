package dev.ridho.agdnsc.feature.backup

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.ErrorMapper
import dev.ridho.agdnsc.data.mapper.SettingsCodec
import dev.ridho.agdnsc.di.AppContainer
import dev.ridho.agdnsc.domain.model.SessionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

data class BackupUiState(
    val working: Boolean = false,
    val pendingRestore: BackupFile? = null,
    val pendingText: String? = null,
    val pendingPlan: BackupPlan? = null,
    val snapshots: Map<String, kotlinx.serialization.json.JsonObject> = emptyMap(),
    val message: String? = null,
    val error: String? = null
)

class BackupViewModel(private val container: AppContainer) : ViewModel() {

    private val sessionRepo = container.sessionRepository
    private val serverRepo = container.serverRepository
    private val analytics = container.analyticsRepository

    private val _state = MutableStateFlow(BackupUiState())
    val state: StateFlow<BackupUiState> = _state.asStateFlow()

    fun clearError() = _state.update { it.copy(error = null) }

    fun clearMessage() = _state.update { it.copy(message = null) }

    fun dismissRestore() = _state.update {
        it.copy(pendingRestore = null, pendingText = null, pendingPlan = null, snapshots = emptyMap())
    }

    fun writeExport(uri: Uri) {
        val session = sessionRepo.state.value
        if (session.status != SessionStatus.SIGNED_IN) return
        val data = session.data ?: return

        viewModelScope.launch {
            _state.update { it.copy(working = true, error = null, message = null) }

            val servers = mutableListOf<BackupServer>()
            val devices = mutableListOf<BackupDevice>()

            for (server in sessionRepo.servers.value) {
                when (val settings = serverRepo.fetchSettings(server.id)) {
                    is ApiResult.Success -> servers += BackupServer(
                        name = server.name,
                        isDefault = server.isDefault,
                        settings = SettingsCodec.encode(settings.data)
                    )
                    is ApiResult.Failure -> {
                        _state.update {
                            it.copy(
                                working = false,
                                error = ErrorMapper.userMessage(container.appContext, settings.error)
                            )
                        }
                        return@launch
                    }
                }

                when (val list = analytics.devices(server.id)) {
                    is ApiResult.Success -> list.data.forEach { device ->
                        devices += BackupDevice(
                            name = device.name,
                            type = device.type,
                            serverName = server.name,
                            protectionEnabled = device.protectionEnabled
                        )
                    }
                    is ApiResult.Failure -> Unit
                }
            }

            val json = BackupCodec.build(
                licenseType = data.license.type.name,
                exportedAt = Instant.now().toString(),
                servers = servers,
                devices = devices
            )

            val text = container.json.encodeToString(
                kotlinx.serialization.json.JsonObject.serializer(),
                json
            )

            val written = withContext(Dispatchers.IO) {
                runCatching {
                    container.appContext.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(text.toByteArray())
                    } ?: false
                }.isSuccess
            }

            _state.update {
                it.copy(
                    working = false,
                    message = if (written) EXPORT_OK else null,
                    error = if (written) null else EXPORT_FAILED
                )
            }
        }
    }

    fun readImport(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(working = true, error = null, message = null) }

            val text = withContext(Dispatchers.IO) {
                runCatching {
                    container.appContext.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.readBytes().decodeToString()
                    }
                }.getOrNull()
            }

            val parsed = text?.let { BackupCodec.parse(container.json, it) }
            if (parsed == null) {
                _state.update { it.copy(working = false, error = ERROR_PARSE) }
                return@launch
            }

            // Bandingkan dengan pengaturan sekarang sebelum menampilkan dialog.
            val servers = sessionRepo.servers.value
            val snapshots = mutableMapOf<String, kotlinx.serialization.json.JsonObject>()
            var matchedServers = 0
            var serverChanges = 0

            parsed.servers.forEach { entry ->
                val target = servers.firstOrNull { it.name.equals(entry.name, ignoreCase = true) }
                    ?: return@forEach
                matchedServers++
                val current = serverRepo.fetchSettings(target.id) as? ApiResult.Success ?: return@forEach
                val before = SettingsCodec.encode(current.data)
                snapshots[target.id] = before
                serverChanges += BackupDiff.count(before, entry.settings)
            }

            val known = servers.associateBy { it.name.lowercase() }
            var deviceTargets = 0
            parsed.devices.forEach { entry ->
                val server = known[entry.serverName?.lowercase() ?: ""] ?: return@forEach
                val devices = (analytics.devices(server.id) as? ApiResult.Success)?.data
                    ?: return@forEach
                if (devices.any { it.name.equals(entry.name, ignoreCase = true) }) deviceTargets++
            }

            _state.update {
                it.copy(
                    working = false,
                    pendingRestore = parsed,
                    pendingText = text,
                    pendingPlan = BackupPlan(serverChanges, matchedServers, deviceTargets),
                    snapshots = snapshots
                )
            }
        }
    }

    /**
     * Restore berurutan: server dicocokkan lewat nama, device lewat nama + nama server.
     * Hasil akhir melaporkan berapa yang berhasil.
     */
    fun applyRestore() {
        val pending = _state.value.pendingRestore ?: return
        val servers = sessionRepo.servers.value
        if (servers.isEmpty()) {
            _state.update { it.copy(error = ERROR_PARSE) }
            return
        }

        viewModelScope.launch {
            _state.update {
                it.copy(working = true, error = null, message = null, pendingRestore = null, pendingText = null)
            }

            var serverOk = 0
            var deviceOk = 0
            var attempted = 0
            var failed = 0
            val applied = mutableListOf<String>()

            pending.servers.forEach { entry ->
                val target = servers.firstOrNull { it.name.equals(entry.name, ignoreCase = true) }
                    ?: return@forEach
                attempted++
                when (serverRepo.patchSettings(target.id, entry.settings)) {
                    is ApiResult.Success -> {
                        serverOk++
                        applied += target.id
                    }
                    is ApiResult.Failure -> failed++
                }
            }

            if (pending.devices.isNotEmpty()) {
                val known = servers.associateBy { it.name.lowercase() }
                pending.devices.forEach { entry ->
                    val server = known[entry.serverName?.lowercase()] ?: return@forEach
                    val match = (analytics.devices(server.id) as? ApiResult.Success)?.data
                        ?.firstOrNull { it.name.equals(entry.name, ignoreCase = true) }
                        ?: return@forEach
                    attempted++
                    if (analytics.setDeviceProtection(match.id, entry.protectionEnabled) is ApiResult.Success) {
                        deviceOk++
                    } else {
                        failed++
                    }
                }
            }

            // Rollback otomatis jika lebih dari separuh langkah gagal.
            val rolledBack = attempted > 0 && failed * 2 > attempted
            if (rolledBack) {
                val snapshots = _state.value.snapshots
                applied.forEach { serverId ->
                    snapshots[serverId]?.let { snapshot ->
                        serverRepo.patchSettings(serverId, snapshot)
                    }
                }
            }

            _state.update {
                it.copy(
                    working = false,
                    snapshots = emptyMap(),
                    message = if (rolledBack) ROLLED_BACK
                    else "restored:$serverOk:${pending.servers.size}:$deviceOk:${pending.devices.size}"
                )
            }
        }
    }

    private companion object {
        const val EXPORT_OK = "export_ok"
        const val EXPORT_FAILED = "export_failed"
        const val ERROR_PARSE = "error_parse"
        const val ROLLED_BACK = "rolled_back"
    }
}
