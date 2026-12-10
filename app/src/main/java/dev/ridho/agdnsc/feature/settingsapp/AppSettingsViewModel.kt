package dev.ridho.agdnsc.feature.settingsapp

import androidx.lifecycle.ViewModel
import dev.ridho.agdnsc.di.AppContainer
import dev.ridho.agdnsc.domain.model.SessionState
import dev.ridho.agdnsc.domain.model.ThemeMode
import kotlinx.coroutines.flow.StateFlow

class AppSettingsViewModel(private val container: AppContainer) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = container.themeMode
    val advancedMode: StateFlow<Boolean> = container.advancedMode
    val session: StateFlow<SessionState> = container.sessionRepository.state

    fun setTheme(mode: ThemeMode) = container.setThemeMode(mode)

    fun setAdvanced(enabled: Boolean) = container.setAdvancedMode(enabled)
}
