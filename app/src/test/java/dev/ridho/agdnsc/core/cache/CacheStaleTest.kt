package dev.ridho.agdnsc.core.cache

import dev.ridho.agdnsc.TestJson
import dev.ridho.agdnsc.data.dto.DnsServerSettingsDto
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CacheStaleTest {

    private val json = TestJson.instance
    private val now = 1_800_000_000_000L

    @Test
    fun `cache 61 detik dianggap stale`() {
        assertTrue(SettingsCache.isStale(fetchedAt = now - 61_000, now = now))
        assertFalse(SettingsCache.isStale(fetchedAt = now - 59_000, now = now))
    }

    @Test
    fun `cache lebih dari 7 hari dianggap kedaluwarsa`() {
        val eightDays = 8L * 24 * 60 * 60 * 1000
        assertTrue(SettingsCache.isExpired(fetchedAt = now - eightDays, now = now))
        assertFalse(SettingsCache.isExpired(fetchedAt = now - 1_000, now = now))
    }

    @Test
    fun `tulis lalu baca mengembalikan settings yang sama`() {
        val dir = Files.createTempDirectory("agdnsc-cache").toFile()
        try {
            val cache = SettingsCache(dir, json)
            val settings = DnsServerSettingsDto(protectionEnabled = true, blockTtlSeconds = 60)

            cache.write("server-1", settings)
            val cached = cache.read("server-1")

            assertEquals(settings, cached?.value)
            assertTrue(cached!!.fetchedAt > 0)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `file rusak dihapus dan menghasilkan null`() {
        val dir = Files.createTempDirectory("agdnsc-cache-bad").toFile()
        try {
            val cache = SettingsCache(dir, json)
            java.io.File(dir, "settings_server-1.json").writeText("{ bukan json")

            assertNull(cache.read("server-1"))
            assertFalse(java.io.File(dir, "settings_server-1.json").exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
