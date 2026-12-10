package dev.ridho.agdnsc

import dev.ridho.agdnsc.core.prefs.SessionPrefs
import dev.ridho.agdnsc.core.security.ApiKeyVault

class FakeVault : ApiKeyVault {
    var key: String? = null
        private set

    override fun put(apiKey: String) {
        key = apiKey
    }

    override fun get(): String? = key

    override fun clear() {
        key = null
    }
}

class FakePrefs : SessionPrefs {
    override var accountId: Long? = null
    override var serverId: String? = null
    override var lastSyncAt: Long = 0
    override var cachedSessionJson: String? = null
    override var cachedServersJson: String? = null

    override fun clearSession() {
        accountId = null
        serverId = null
        lastSyncAt = 0
        cachedSessionJson = null
        cachedServersJson = null
    }
}
