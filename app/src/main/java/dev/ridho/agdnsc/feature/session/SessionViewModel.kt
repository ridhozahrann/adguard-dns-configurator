package dev.ridho.agdnsc.feature.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.ErrorMapper
import dev.ridho.agdnsc.di.AppContainer
import dev.ridho.agdnsc.domain.model.DnsServer
import dev.ridho.agdnsc.domain.model.SessionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val loading: Boolean = false,
    val error: String? = null
)

data class ServerActionState(
    val busy: Boolean = false,
    val message: String? = null,
    val error: String? = null
)

class SessionViewModel(private val container: AppContainer) : ViewModel() {

    private val repository = container.sessionRepository

    val state: StateFlow<SessionState> = repository.state
    val servers: StateFlow<List<DnsServer>> = repository.servers
    val activeServerId: StateFlow<String?> = repository.activeServerId

    private val _login = MutableStateFlow(LoginUiState())
    val login: StateFlow<LoginUiState> = _login.asStateFlow()

    private val _action = MutableStateFlow(ServerActionState())
    val action: StateFlow<ServerActionState> = _action.asStateFlow()

    init {
        viewModelScope.launch { repository.bootstrap() }
    }

    fun signIn(apiKey: String) {
        if (_login.value.loading) return
        _login.value = LoginUiState(loading = true)
        viewModelScope.launch {
            when (val result = repository.signIn(apiKey)) {
                is ApiResult.Success -> _login.value = LoginUiState()
                is ApiResult.Failure -> _login.value = LoginUiState(
                    error = ErrorMapper.userMessage(container.appContext, result.error)
                )
            }
        }
    }

    fun signOut() = viewModelScope.launch { repository.signOut() }

    fun selectServer(serverId: String) = viewModelScope.launch { repository.selectServer(serverId) }

    fun refresh() = viewModelScope.launch { repository.refresh() }

    fun renameServer(serverId: String, name: String) = runAction(R.string.server_renamed) {
        repository.renameServer(serverId, name)
    }

    fun createServer(name: String) = runAction(R.string.server_created) {
        repository.createServer(name)
    }

    fun deleteServer(serverId: String) = runAction(R.string.server_deleted) {
        repository.deleteServer(serverId)
    }

    fun duplicateServer(serverId: String) = runAction(R.string.server_duplicated) {
        repository.duplicateServer(serverId)
    }

    fun consumeAction() = _action.update { ServerActionState() }

    fun clearLoginError() = _login.update { it.copy(error = null) }

    private fun runAction(
        successMessageRes: Int,
        block: suspend () -> ApiResult<Unit>
    ) {
        if (_action.value.busy) return
        _action.value = ServerActionState(busy = true)
        viewModelScope.launch {
            when (val result = block()) {
                is ApiResult.Success -> _action.value = ServerActionState(
                    message = container.appContext.getString(successMessageRes)
                )
                is ApiResult.Failure -> _action.value = ServerActionState(
                    error = ErrorMapper.userMessage(container.appContext, result.error)
                )
            }
        }
    }
}
