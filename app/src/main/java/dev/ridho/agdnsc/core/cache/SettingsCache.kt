package dev.ridho.agdnsc.core.cache

import dev.ridho.agdnsc.data.dto.DnsServerSettingsDto
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class CachedSettingsFile(
    val fetchedAt: Long,
    val settings: DnsServerSettingsDto
)

data class Cached<T>(val value: T, val fetchedAt: Long)

class SettingsCache(
    private val dir: File,
    private val json: Json
) {
    fun read(serverId: String): Cached<DnsServerSettingsDto>? {
        val file = fileFor(serverId)
        if (!file.exists()) return null
        return runCatching {
            val cached = json.decodeFromString(CachedSettingsFile.serializer(), file.readText())
            if (isExpired(cached.fetchedAt)) {
                file.delete()
                null
            } else {
                Cached(cached.settings, cached.fetchedAt)
            }
        }.getOrElse {
            file.delete()
            null
        }
    }

    fun write(serverId: String, settings: DnsServerSettingsDto) {
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            val payload = CachedSettingsFile(System.currentTimeMillis(), settings)
            fileFor(serverId).writeText(json.encodeToString(CachedSettingsFile.serializer(), payload))
        }
    }

    fun clear() {
        runCatching { dir.listFiles()?.forEach { it.delete() } }
    }

    private fun fileFor(serverId: String): File {
        val safe = serverId.map { if (it.isLetterOrDigit() || it == '-' || it == '_') it else '_' }
            .joinToString("")
        return File(dir, "settings_$safe.json")
    }

    companion object {
        /** Cache dianggap usang setelah 60 detik; UI menandai "stale". */
        const val STALE_AFTER_MS = 60_000L

        /** Cache lebih tua dari 7 hari dibuang. */
        const val MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000

        fun isStale(fetchedAt: Long, now: Long = System.currentTimeMillis()): Boolean =
            now - fetchedAt > STALE_AFTER_MS

        fun isExpired(fetchedAt: Long, now: Long = System.currentTimeMillis()): Boolean =
            now - fetchedAt > MAX_AGE_MS
    }
}
