package dev.ridho.agdnsc.feature.presets

import dev.ridho.agdnsc.domain.model.FilterList
import dev.ridho.agdnsc.domain.model.ServerSettings

data class PresetMatchInfo(
    val kind: PresetKind,
    val matched: Int,
    val total: Int
)

/**
 * Cari preset yang paling cocok dengan pengaturan saat ini dan hitung rasio kecocokan.
 */
object PresetMatcher {

    fun bestMatch(settings: ServerSettings, catalog: List<FilterList>): PresetKind? {
        if (catalog.isEmpty()) return null
        val target = signature(settings)
        return PresetKind.entries.firstOrNull { kind ->
            val outcome = PresetCatalog.apply(kind, settings, catalog)
            outcome.filtersMissing.isEmpty() &&
                signature(outcome.settings) == target
        }
    }

    fun matchDetails(
        settings: ServerSettings,
        catalog: List<FilterList>,
        kind: PresetKind
    ): PresetMatchInfo {
        val outcome = PresetCatalog.apply(kind, settings, catalog)
        val cur = checks(settings)
        val target = checks(outcome.settings)
        var matched = cur.zip(target).count { (a, b) -> a == b }
        var total = cur.size

        if (catalog.isNotEmpty()) {
            val activeFilters = settings.filterLists.filters
                .filter { it.enabled }
                .map { it.filterId }
                .toSet()
            val expectedFilters = outcome.settings.filterLists.filters
                .filter { it.enabled }
                .map { it.filterId }
                .toSet()
            val relevantIds = outcome.matchedFilters.map { it.id }.toSet()
            total += relevantIds.size
            matched += relevantIds.count { (it in activeFilters) == (it in expectedFilters) }
        }

        return PresetMatchInfo(kind, matched, total)
    }

    fun closestMatch(settings: ServerSettings, catalog: List<FilterList>): PresetMatchInfo? {
        if (catalog.isEmpty()) return null
        return PresetKind.entries
            .map { matchDetails(settings, catalog, it) }
            .maxByOrNull { info -> if (info.total == 0) 0f else info.matched.toFloat() / info.total }
    }

    private fun signature(settings: ServerSettings): List<Any> =
        checks(settings) + listOf(
            settings.filterLists.filters.filter { it.enabled }.map { it.filterId }.toSet()
        )

    private fun checks(settings: ServerSettings): List<Any> = listOf(
        settings.protectionEnabled,
        settings.filterLists.enabled,
        settings.safebrowsing.enabled,
        settings.safebrowsing.blockDangerousDomains,
        settings.safebrowsing.blockNrd,
        settings.safebrowsing.homoglyph,
        settings.safebrowsing.typosquatting,
        settings.safebrowsing.blockingMode.mode,
        settings.blockChromePrefetch,
        settings.blockFirefoxCanary,
        settings.blockPrivateRelay,
        settings.access.blockKnownScanners,
        settings.parental.enabled,
        settings.parental.blockAdult,
        settings.parental.enginesSafeSearch,
        settings.parental.youtubeSafeSearch
    )
}
