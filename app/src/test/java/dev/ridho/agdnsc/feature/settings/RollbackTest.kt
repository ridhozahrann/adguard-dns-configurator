package dev.ridho.agdnsc.feature.settings

import dev.ridho.agdnsc.domain.model.AccessSettings
import dev.ridho.agdnsc.domain.model.BlockedService
import dev.ridho.agdnsc.domain.model.BlockingMode
import dev.ridho.agdnsc.domain.model.BlockingModeSettings
import dev.ridho.agdnsc.domain.model.FilterItem
import dev.ridho.agdnsc.domain.model.FilterListsSettings
import dev.ridho.agdnsc.domain.model.ParentalSettings
import dev.ridho.agdnsc.domain.model.SafebrowsingSettings
import dev.ridho.agdnsc.domain.model.ServerSettings
import dev.ridho.agdnsc.domain.model.UserRulesSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RollbackTest {

    private val sample = ServerSettings(
        protectionEnabled = true,
        blockTtlSeconds = 60,
        ipLogEnabled = false,
        blockChromePrefetch = true,
        blockFirefoxCanary = false,
        blockPrivateRelay = true,
        autoConnectDevicesEnabled = false,
        blockingMode = BlockingModeSettings(
            mode = BlockingMode.NULL_IP,
            ipv4 = "0.0.0.0",
            ipv6 = "::"
        ),
        safebrowsing = SafebrowsingSettings(
            enabled = true,
            blockDangerousDomains = true,
            blockNrd = false,
            homoglyph = true,
            typosquatting = false
        ),
        parental = ParentalSettings(
            enabled = true,
            blockAdult = true,
            enginesSafeSearch = false,
            youtubeSafeSearch = true,
            blockedServices = listOf(BlockedService("youtube", true))
        ),
        filterLists = FilterListsSettings(enabled = true, filters = listOf(FilterItem("1", true))),
        userRules = UserRulesSettings(enabled = true, rules = listOf("||ads.example^"), rulesCount = 1),
        access = AccessSettings(enabled = true, blockKnownScanners = true, allowedClients = listOf("1.2.3.4"))
    )

    @Test
    fun `setiap field kembali persis seperti semula`() {
        SettingsFields.ALL.forEach { field ->
            val old = SettingsFields.read(sample, field)
            val changed = SettingsFields.write(sample, field, alternate(old))
            assertNotEquals("field $field harus berubah", sample, changed)

            val restored = SettingsFields.write(changed, field, old)
            assertEquals("rollback field $field", sample, restored)
        }
    }

    @Test
    fun `satu field gagal tidak mengubah field lain`() {
        val changed = SettingsFields.write(sample, "safebrowsing_settings.block_nrd", true)
        val restored = SettingsFields.write(
            changed,
            "safebrowsing_settings.block_nrd",
            SettingsFields.read(sample, "safebrowsing_settings.block_nrd")
        )

        assertEquals(sample.protectionEnabled, restored.protectionEnabled)
        assertEquals(sample.parental, restored.parental)
        assertEquals(sample, restored)
    }

    @Test
    fun `field tak dikenal tidak mengubah apa pun`() {
        assertEquals(sample, SettingsFields.write(sample, "field_baru", true))
        assertNull(SettingsFields.read(sample, "field_baru"))
    }

    private fun alternate(value: Any?): Any? = when (value) {
        is Boolean -> !value
        is Int -> value + 1
        is BlockingMode -> if (value == BlockingMode.NULL_IP) BlockingMode.NXDOMAIN else BlockingMode.NULL_IP
        else -> error("Nilai tak terduga: $value")
    }
}
