package dev.ridho.agdnsc.core.network

class AuthState {
    @Volatile
    var apiKey: String? = null

    @Volatile
    var accountId: Long? = null

    fun clear() {
        apiKey = null
        accountId = null
    }
}
