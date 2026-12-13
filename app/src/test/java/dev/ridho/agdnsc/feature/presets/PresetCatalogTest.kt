package dev.ridho.agdnsc.feature.presets

import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.domain.model.FilterItem
import dev.ridho.agdnsc.domain.model.FilterList
import dev.ridho.agdnsc.domain.model.ServerSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetCatalogTest {

    private val catalog = listOf(
        FilterList(id = "1", name = "AdGuard DNS filter"),
        FilterList(id = "34", name = "HaGeZi's Normal Blocklist"),
        FilterList(id = "48", name = "HaGeZi's Pro Blocklist"),
        FilterList(id = "51", name = "HaGeZi's Pro++ Blocklist"),
        FilterList(id = "44", name = "HaGeZi's Threat Intelligence Feeds"),
        FilterList(id = "5", name = "OISD Blocklist Small"),
        FilterList(id = "99", name = "Some User List")
    )

    private fun withFilters(vararg items: FilterItem): ServerSettings {
        val s = ServerSettings()
        return s.copy(filterLists = s.filterLists.copy(enabled = true, filters = items.toList()))
    }

    @Test
    fun balancedEnablesProAndThreat_withoutRedundantAdGuardFilter() {
        val out = PresetCatalog.apply(PresetKind.BALANCED, ServerSettings(), catalog)
        val enabled = out.settings.filterLists.filters.filter { it.enabled }.map { it.filterId }.toSet()
        assertEquals(setOf("48", "44"), enabled)
        assertTrue(out.filtersMissing.isEmpty())
        assertFalse(out.settings.safebrowsing.blockNrd)
        assertFalse(out.settings.safebrowsing.homoglyph)
    }

    @Test
    fun switchingTierDisablesOtherManagedFilters_butKeepsUserLists() {
        val current = withFilters(
            FilterItem("51", true),
            FilterItem("99", true)
        )
        val out = PresetCatalog.apply(PresetKind.SET_AND_FORGET, current, catalog)
        val map = out.settings.filterLists.filters.associate { it.filterId to it.enabled }
        assertEquals(true, map["34"])
        assertEquals(true, map["5"])
        assertEquals(true, map["44"])
        assertEquals(false, map["51"])
        assertEquals(true, map["99"])
        assertEquals(1, out.filtersDisabled)
    }

    @Test
    fun khanhHomeAndOfficeFollowSplitRules() {
        val home = PresetCatalog.apply(PresetKind.HOME_PC, ServerSettings(), catalog).settings
        val office = PresetCatalog.apply(PresetKind.OFFICE, ServerSettings(), catalog).settings

        assertFalse(home.safebrowsing.homoglyph)
        assertFalse(home.safebrowsing.typosquatting)
        assertFalse(home.safebrowsing.blockNrd)

        assertTrue(office.safebrowsing.homoglyph)
        assertTrue(office.safebrowsing.typosquatting)
        assertFalse(office.safebrowsing.blockNrd)
        assertTrue(office.blockPrivateRelay)
    }

    @Test
    fun missingFiltersArePartialApply() {
        val out = PresetCatalog.apply(PresetKind.OFFICE, ServerSettings(), catalog)
        assertTrue(out.filtersMissing.isNotEmpty())
        assertTrue(out.settings.filterLists.enabled)
    }

    @Test
    fun applyIsIdempotent() {
        val once = PresetCatalog.apply(PresetKind.STRICT, ServerSettings(), catalog).settings
        val twice = PresetCatalog.apply(PresetKind.STRICT, once, catalog).settings
        assertEquals(once, twice)
    }

    @Test
    fun strictEnablesPrivacyAndRelayBlocking_whileLowBlockingDisablesThem() {
        val strict = PresetCatalog.apply(PresetKind.STRICT, ServerSettings(), catalog).settings
        assertTrue(strict.blockChromePrefetch)
        assertTrue(strict.blockFirefoxCanary)
        assertTrue(strict.blockPrivateRelay)
        assertTrue(strict.access.blockKnownScanners)

        val low = PresetCatalog.apply(PresetKind.LOW_BLOCKING, strict, catalog).settings
        assertEquals(false, low.blockChromePrefetch)
        assertEquals(false, low.blockFirefoxCanary)
        assertEquals(false, low.blockPrivateRelay)

        val changes = PresetCatalog.changes(strict, low)
        assertTrue(
            changes.any {
                it.fromRes == R.string.state_on && it.toRes == R.string.state_off
            }
        )
    }

    @Test
    fun presetMatcherComputesMatchRatioAndClosest() {
        val balanced = PresetCatalog.apply(PresetKind.BALANCED, ServerSettings(), catalog).settings
        val info = PresetMatcher.matchDetails(balanced, catalog, PresetKind.BALANCED)
        assertEquals(info.total, info.matched)
        assertEquals(PresetKind.BALANCED, PresetMatcher.closestMatch(balanced, catalog)?.kind)
    }
}
