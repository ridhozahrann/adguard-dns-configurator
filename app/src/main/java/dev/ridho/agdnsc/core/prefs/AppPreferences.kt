package dev.ridho.agdnsc.core.prefs

import android.content.Context

class AppPreferences(context: Context) : SessionPrefs {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override var accountId: Long?
        get() = prefs.getLong(KEY_ACCOUNT_ID, NO_ACCOUNT).takeIf { it != NO_ACCOUNT }
        set(value) {
            prefs.edit().apply {
                if (value == null) remove(KEY_ACCOUNT_ID) else putLong(KEY_ACCOUNT_ID, value)
            }.apply()
        }

    override var serverId: String?
        get() = prefs.getString(KEY_SERVER_ID, null)
        set(value) {
            prefs.edit().apply {
                if (value == null) remove(KEY_SERVER_ID) else putString(KEY_SERVER_ID, value)
            }.apply()
        }

    var advancedMode: Boolean
        get() = prefs.getBoolean(KEY_ADVANCED, false)
        set(value) = prefs.edit().putBoolean(KEY_ADVANCED, value).apply()

    var themeMode: String
        get() = prefs.getString(KEY_THEME, "SYSTEM") ?: "SYSTEM"
        set(value) = prefs.edit().putString(KEY_THEME, value).apply()

    var biometricLock: Boolean
        get() = prefs.getBoolean(KEY_BIOMETRIC, false)
        set(value) = prefs.edit().putBoolean(KEY_BIOMETRIC, value).apply()

    var quotaAlertsEnabled: Boolean
        get() = prefs.getBoolean(KEY_QUOTA_ALERTS, false)
        set(value) = prefs.edit().putBoolean(KEY_QUOTA_ALERTS, value).apply()

    override var cachedSessionJson: String?
        get() = prefs.getString(KEY_SESSION_CACHE, null)
        set(value) = prefs.edit().putString(KEY_SESSION_CACHE, value).apply()

    override var cachedServersJson: String?
        get() = prefs.getString(KEY_SERVERS_CACHE, null)
        set(value) = prefs.edit().putString(KEY_SERVERS_CACHE, value).apply()

    override var lastSyncAt: Long
        get() = prefs.getLong(KEY_LAST_SYNC, 0)
        set(value) = prefs.edit().putLong(KEY_LAST_SYNC, value).apply()

    override fun clearSession() {
        prefs.edit()
            .remove(KEY_ACCOUNT_ID)
            .remove(KEY_SERVER_ID)
            .remove(KEY_SESSION_CACHE)
            .remove(KEY_SERVERS_CACHE)
            .remove(KEY_LAST_SYNC)
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "agdnsc_prefs"
        const val KEY_ACCOUNT_ID = "account_id"
        const val KEY_SERVER_ID = "server_id"
        const val KEY_ADVANCED = "advanced_mode"
        const val KEY_THEME = "theme_mode"
        const val KEY_BIOMETRIC = "biometric_lock"
        const val KEY_QUOTA_ALERTS = "quota_alerts"
        const val KEY_SESSION_CACHE = "session_cache"
        const val KEY_SERVERS_CACHE = "servers_cache"
        const val KEY_LAST_SYNC = "last_sync"
        const val NO_ACCOUNT = -1L
    }
}
