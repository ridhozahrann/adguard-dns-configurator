package dev.ridho.agdnsc.feature.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.ErrorMapper
import dev.ridho.agdnsc.data.repository.SessionRepository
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

class SessionViewModel(private val repository: SessionRepository) : ViewModel() {

    val state: StateFlow<SessionState> = repository.state
    val servers: StateFlow<List<DnsServer>> = repository.servers
    val activeServerId: StateFlow<String?> = repository.activeServerId

    private val _login = MutableStateFlow(LoginUiState())
    val login: StateFlow<LoginUiState> = _login.asStateFlow()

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
                    error = ErrorMapper.userMessage(result.error)
                )
            }
        }
    }

    fun signOut() = viewModelScope.launch { repository.signOut() }

    fun selectServer(serverId: String) = viewModelScope.launch { repository.selectServer(serverId) }

    fun refresh() = viewModelScope.launch { repository.refresh() }

    fun clearLoginError() = _login.update { it.copy(error = null) }
}
