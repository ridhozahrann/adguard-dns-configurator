package dev.ridho.agdnsc.di

import android.content.Context
import dev.ridho.agdnsc.core.cache.SettingsCache
import dev.ridho.agdnsc.core.network.AccountInterceptor
import dev.ridho.agdnsc.core.network.ApiClient
import dev.ridho.agdnsc.core.network.AuthInterceptor
import dev.ridho.agdnsc.core.network.AuthState
import dev.ridho.agdnsc.core.network.ErrorMapper
import dev.ridho.agdnsc.core.network.LocaleInterceptor
import dev.ridho.agdnsc.core.prefs.AppPreferences
import dev.ridho.agdnsc.core.security.KeyStoreVault
import dev.ridho.agdnsc.data.repository.AnalyticsRepository
import dev.ridho.agdnsc.data.repository.DnsServerRepository
import dev.ridho.agdnsc.data.repository.SessionRepository
import dev.ridho.agdnsc.domain.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext

    val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        encodeDefaults = true
        isLenient = false
    }

    val authState = AuthState()
    val vault = KeyStoreVault(context)
    val prefs = AppPreferences(context)

    val themeMode = MutableStateFlow(ThemeMode.from(prefs.themeMode))
    val advancedMode = MutableStateFlow(prefs.advancedMode)
    val biometricLock = MutableStateFlow(prefs.biometricLock)
    val quotaAlerts = MutableStateFlow(prefs.quotaAlertsEnabled)

    val updateChecker = dev.ridho.agdnsc.core.update.UpdateChecker(json = json)

    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .addInterceptor(AuthInterceptor(authState))
        .addInterceptor(AccountInterceptor(authState))
        .addInterceptor(LocaleInterceptor())
        .build()

    val api = ApiClient(http, json)

    private val settingsCache = SettingsCache(File(context.cacheDir, "settings"), json)

    val serverRepository = DnsServerRepository(
        api = api,
        cache = settingsCache,
        json = json
    )

    val analyticsRepository = AnalyticsRepository(api)

    val sessionRepository = SessionRepository(
        api = api,
        vault = vault,
        prefs = prefs,
        authState = authState,
        settingsCache = settingsCache,
        serverRepository = serverRepository,
        json = json,
        messages = { error -> ErrorMapper.userMessage(appContext, error) }
    )

    fun setThemeMode(mode: ThemeMode) {
        prefs.themeMode = mode.name
        themeMode.value = mode
    }

    fun setAdvancedMode(enabled: Boolean) {
        prefs.advancedMode = enabled
        advancedMode.value = enabled
    }

    fun setBiometricLock(enabled: Boolean) {
        prefs.biometricLock = enabled
        biometricLock.value = enabled
    }

    fun setQuotaAlerts(enabled: Boolean) {
        prefs.quotaAlertsEnabled = enabled
        quotaAlerts.value = enabled
    }

    /** Hapus cache pengaturan dan salinan sesi offline. Tidak menghapus API key. */
    fun clearCache() {
        settingsCache.clear()
        prefs.cachedSessionJson = null
        prefs.cachedServersJson = null
        prefs.lastSyncAt = 0
    }
}
