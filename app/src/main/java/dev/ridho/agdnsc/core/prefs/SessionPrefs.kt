package dev.ridho.agdnsc.core.prefs

/**
 * Data sesi yang perlu disimpan antar proses.
 *
 * Implementasi nyata: [AppPreferences] (SharedPreferences).
 */
interface SessionPrefs {
    var accountId: Long?
    var serverId: String?
    var lastSyncAt: Long
    var cachedSessionJson: String?
    var cachedServersJson: String?
    fun clearSession()
}
