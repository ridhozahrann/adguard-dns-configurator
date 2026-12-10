package dev.ridho.agdnsc.core.security

/**
 * Kontrak penyimpanan API key.
 *
 * Implementasi nyata: [KeyStoreVault] (Android Keystore).
 * Test JVM memakai implementasi in-memory.
 */
interface ApiKeyVault {
    fun put(apiKey: String)
    fun get(): String?
    fun clear()
}
