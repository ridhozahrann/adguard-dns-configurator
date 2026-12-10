package dev.ridho.agdnsc.feature.backup

import dev.ridho.agdnsc.data.mapper.SettingsCodec
import dev.ridho.agdnsc.domain.model.BlockingMode
import dev.ridho.agdnsc.domain.model.FilterItem
import dev.ridho.agdnsc.domain.model.ServerSettings
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    @Test
    fun `settings encode and decode keep values`() {
        val settings = ServerSettings(
            protectionEnabled = true,
            blockTtlSeconds = 30,
            filterLists = dev.ridho.agdnsc.domain.model.FilterListsSettings(
                enabled = true,
                filters = listOf(FilterItem("adguard_dns_filter", true))
            ),
            safebrowsing = dev.ridho.agdnsc.domain.model.SafebrowsingSettings(
                enabled = true,
                blockDangerousDomains = true,
                blockingMode = dev.ridho.agdnsc.domain.model.BlockingModeSettings(
                    mode = BlockingMode.NXDOMAIN
                )
            )
        )

        val encoded = SettingsCodec.encode(settings)
        val decoded = SettingsCodec.decode(json, encoded)

        assertTrue(decoded.protectionEnabled)
        assertEquals(30, decoded.blockTtlSeconds)
        assertEquals(BlockingMode.NXDOMAIN, decoded.safebrowsing.blockingMode.mode)
        assertEquals(1, decoded.filterLists.filters.size)
        assertTrue(decoded.filterLists.filters.first().enabled)
    }

    @Test
    fun `backup round trip keeps server names`() {
        val settings = SettingsCodec.encode(ServerSettings(protectionEnabled = true))
        val root = BackupCodec.build(
            licenseType = "STARTER",
            exportedAt = "2026-01-01T00:00:00Z",
            servers = listOf(BackupServer("Home", true, settings)),
            devices = listOf(BackupDevice("Phone", "ANDROID", "Home", true))
        )

        val parsed = BackupCodec.parse(json, json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), root))

        assertEquals(1, parsed!!.servers.size)
        assertEquals("Home", parsed.servers.first().name)
        assertEquals(1, parsed.devices.size)
        assertTrue(parsed.devices.first().protectionEnabled)
    }

    @Test
    fun `foreign json is rejected`() {
        assertNull(BackupCodec.parse(json, """{"app":"other","schema_version":1,"servers":[]}"""))
        assertNull(BackupCodec.parse(json, "not json"))
    }
}
