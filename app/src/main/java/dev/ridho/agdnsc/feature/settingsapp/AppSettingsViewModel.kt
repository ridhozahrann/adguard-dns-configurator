package dev.ridho.agdnsc.feature.settingsapp

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.ridho.agdnsc.BuildConfig
import dev.ridho.agdnsc.core.notify.QuotaAlerts
import dev.ridho.agdnsc.core.update.UpdateInfo
import dev.ridho.agdnsc.core.update.VersionCompare
import dev.ridho.agdnsc.data.repository.SessionRepository
import dev.ridho.agdnsc.di.AppContainer
import dev.ridho.agdnsc.domain.model.Account
import dev.ridho.agdnsc.domain.model.SessionState
import dev.ridho.agdnsc.domain.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UpdateUiState(
    val checking: Boolean = false,
    val latest: UpdateInfo? = null,
    val upToDate: Boolean = false,
    val failed: Boolean = false
)

class AppSettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val repository: SessionRepository = container.sessionRepository

    val themeMode: StateFlow<ThemeMode> = container.themeMode
    val advancedMode: StateFlow<Boolean> = container.advancedMode
    val biometricLock: StateFlow<Boolean> = container.biometricLock
    val quotaAlerts: StateFlow<Boolean> = container.quotaAlerts
    val session: StateFlow<SessionState> = container.sessionRepository.state

    private val _update = MutableStateFlow(UpdateUiState())
    val update: StateFlow<UpdateUiState> = _update.asStateFlow()

    fun setTheme(mode: ThemeMode) = container.setThemeMode(mode)

    fun setAdvanced(enabled: Boolean) = container.setAdvancedMode(enabled)

    fun setBiometric(enabled: Boolean) = container.setBiometricLock(enabled)

    fun setQuotaAlerts(enabled: Boolean) {
        container.setQuotaAlerts(enabled)
        if (enabled) QuotaAlerts.schedule(container.appContext)
        else QuotaAlerts.cancel(container.appContext)
    }

    fun clearCache() {
        container.clearCache()
        val current = session.value
        if (current.data != null) {
            viewModelScope.launch { repository.refresh() }
        }
    }

    fun switchAccount(accountId: Long) {
        viewModelScope.launch { repository.switchAccount(accountId) }
    }

    fun accounts(): List<Account> = session.value.data?.accounts.orEmpty()

    fun checkUpdates() {
        if (_update.value.checking) return
        _update.value = UpdateUiState(checking = true)
        viewModelScope.launch {
            val latest = container.updateChecker.latest()
            _update.update {
                when {
                    latest == null -> UpdateUiState(failed = true)
                    VersionCompare.isNewer(latest.version, BuildConfig.VERSION_NAME) ->
                        UpdateUiState(latest = latest)
                    else -> UpdateUiState(upToDate = true)
                }
            }
        }
    }
}
