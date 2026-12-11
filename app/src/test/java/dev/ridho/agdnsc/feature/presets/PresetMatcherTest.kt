package dev.ridho.agdnsc.feature.presets

import dev.ridho.agdnsc.domain.model.FilterItem
import dev.ridho.agdnsc.domain.model.FilterList
import dev.ridho.agdnsc.domain.model.ServerSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PresetMatcherTest {

    private val catalog = listOf(
        FilterList(id = "1", name = "AdGuard DNS filter"),
        FilterList(id = "48", name = "HaGeZi's Pro Blocklist"),
        FilterList(id = "44", name = "HaGeZi's Threat Intelligence Feeds")
    )

    @Test
    fun matchesAppliedPreset() {
        val settings = PresetCatalog.apply(PresetKind.BALANCED, ServerSettings(), catalog).settings
        assertEquals(PresetKind.BALANCED, PresetMatcher.bestMatch(settings, catalog))
    }

    @Test
    fun returnsNullWhenNoPresetMatches() {
        val settings = ServerSettings().copy(
            protectionEnabled = true,
            filterLists = ServerSettings().filterLists.copy(
                enabled = true,
                filters = listOf(FilterItem("1", true))
            )
        )
        assertNull(PresetMatcher.bestMatch(settings, catalog))
    }

    @Test
    fun returnsNullWithoutCatalog() {
        assertNull(PresetMatcher.bestMatch(ServerSettings(), emptyList()))
    }
}
