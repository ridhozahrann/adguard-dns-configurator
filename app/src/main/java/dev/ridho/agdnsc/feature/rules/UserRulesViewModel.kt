package dev.ridho.agdnsc.feature.rules

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.ErrorMapper
import dev.ridho.agdnsc.data.mapper.DnsSettingsPatch
import dev.ridho.agdnsc.di.AppContainer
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

data class UserRulesUiState(
    val loading: Boolean = true,
    val serverId: String? = null,
    val rulesEnabled: Boolean = false,
    val savedRules: List<String> = emptyList(),
    val draft: String = "",
    val pending: Boolean = false,
    val readOnly: Boolean = false,
    val maxRules: Int = MAX_RULES,
    val error: String? = null,
    val message: String? = null
) {
    /** Baris kosong dibuang, spasi di ujung dipangkas. */
    val rules: List<String>
        get() = draft.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()

    /** Nomor baris (mulai 1) yang berisi spasi di tengah, atau null jika semua valid. */
    val invalidLine: Int?
        get() = rules.indexOfFirst { it.any(Char::isWhitespace) }.takeIf { it >= 0 }?.plus(1)

    val dirty: Boolean get() = rules != savedRules
    val canSave: Boolean get() = dirty && invalidLine == null && rules.size <= maxRules
}

const val MAX_RULES = 5000

class UserRulesViewModel(private val container: AppContainer) : ViewModel() {

    private val sessionRepo = container.sessionRepository
    private val serverRepo = container.serverRepository

    private val _state = MutableStateFlow(UserRulesUiState())
    val state: StateFlow<UserRulesUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(sessionRepo.activeServerId, sessionRepo.state) { id, session -> id to session }
                .collectLatest { (serverId, session) ->
                    _state.update {
                        val apiLimit = session.data?.limits?.userRules?.limit?.toInt() ?: 0
                        it.copy(
                            serverId = serverId,
                            readOnly = session.data?.accessLevel?.canEdit == false,
                            maxRules = if (apiLimit > 0) apiLimit else MAX_RULES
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
                val rules = result.data.userRules.rules
                _state.update {
                    it.copy(
                        loading = false,
                        rulesEnabled = result.data.userRules.enabled,
                        savedRules = rules,
                        draft = rules.joinToString("\n"),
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

    fun setDraft(value: String) = _state.update { it.copy(draft = value, message = null) }

    fun refresh() {
        val serverId = _state.value.serverId ?: return
        viewModelScope.launch { load(serverId) }
    }

    fun clearError() = _state.update { it.copy(error = null) }

    /** Simpan aturan yang sudah tersimpan ke file TXT, satu aturan per baris. */
    fun writeExport(uri: Uri) {
        val rules = _state.value.savedRules
        viewModelScope.launch {
            val written = withContext(Dispatchers.IO) {
                runCatching {
                    container.appContext.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(rules.joinToString("\n").toByteArray())
                    } ?: false
                }.isSuccess
            }
            _state.update {
                it.copy(
                    message = if (written) EXPORT_OK else null,
                    error = if (written) null else {
                        container.appContext.getString(R.string.user_rules_import_failed)
                    }
                )
            }
        }
    }

    /** Gabungkan aturan dari file TXT ke draft, tanpa duplikat. */
    fun readImport(uri: Uri) {
        val current = _state.value
        if (current.readOnly || current.pending) return
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    container.appContext.contentResolver.openInputStream(uri)
                        ?.bufferedReader()
                        ?.use { it.readText() }
                }.getOrNull()
            }
            if (text == null) {
                _state.update {
                    it.copy(error = container.appContext.getString(R.string.user_rules_import_failed))
                }
                return@launch
            }
            val incoming = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }
            val merged = (current.rules + incoming).distinct()
            if (merged.size > current.maxRules) {
                _state.update {
                    it.copy(
                        error = container.appContext.getString(
                            R.string.user_rules_import_too_many,
                            current.maxRules
                        )
                    )
                }
                return@launch
            }
            _state.update {
                it.copy(draft = merged.joinToString("\n"), message = IMPORT_OK, error = null)
            }
        }
    }

    fun save() {
        val current = _state.value
        if (current.readOnly || current.pending || !current.canSave) return
        applyRules(current.rules)
    }

    /** Mode chip: ganti aturan satu domain tanpa menyentuh aturan lain. */
    fun setRuleForDomain(domain: String, allow: Boolean) {
        val current = _state.value
        if (current.readOnly || current.pending) return
        val next = RuleCodec.withRule(current.rules, domain, allow)
        if (next == current.rules) return
        applyRules(next)
    }

    fun removeDomain(domain: String) {
        val current = _state.value
        if (current.readOnly || current.pending) return
        applyRules(RuleCodec.withoutDomain(current.rules, domain))
    }

    fun applyPack(pack: AllowlistPack) {
        val current = _state.value
        if (current.readOnly || current.pending) return
        val next = TroubleshootingPacks.applyPack(current.rules, pack)
        if (next.size > current.maxRules) return
        if (next == current.rules && current.rulesEnabled) return
        applyRules(next, enableIfNeeded = true)
    }

    fun removePack(pack: AllowlistPack) {
        val current = _state.value
        if (current.readOnly || current.pending) return
        val next = TroubleshootingPacks.removePack(current.rules, pack)
        if (next == current.rules) return
        applyRules(next)
    }

    private fun applyRules(rules: List<String>, enableIfNeeded: Boolean = false) {
        val current = _state.value
        val serverId = current.serverId ?: return
        val shouldEnable = enableIfNeeded && !current.rulesEnabled
        // Tampilkan dulu, kirim sesudahnya; jika gagal, kembalikan draft lama.
        _state.update {
            it.copy(
                draft = rules.joinToString("\n"),
                pending = true,
                error = null,
                message = null
            )
        }

        viewModelScope.launch {
            val builder = DnsSettingsPatch()
                .nestedStrings("user_rules_settings", "rules", rules)
            if (shouldEnable) {
                builder.nestedBoolean("user_rules_settings", "enabled", true)
            }
            val patch = builder.build()

            when (val result = serverRepo.patchSettings(serverId, patch)) {
                is ApiResult.Success -> _state.update {
                    it.copy(
                        savedRules = rules,
                        rulesEnabled = if (shouldEnable) true else it.rulesEnabled,
                        pending = false,
                        message = SAVED
                    )
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        draft = current.savedRules.joinToString("\n"),
                        pending = false,
                        error = ErrorMapper.userMessage(container.appContext, result.error)
                    )
                }
            }
        }
    }

    private companion object {
        const val SAVED = "SAVED"
        const val EXPORT_OK = "export_ok"
        const val IMPORT_OK = "import_ok"
    }
}
