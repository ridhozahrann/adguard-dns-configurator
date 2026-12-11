package dev.ridho.agdnsc.feature.presets

import dev.ridho.agdnsc.domain.model.FilterList
import dev.ridho.agdnsc.domain.model.ServerSettings

/**
 * Cari preset yang paling cocok dengan pengaturan saat ini. Hasilnya dipakai
 * sebagai petunjuk ("mirip"), bukan klaim mutlak.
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

    private fun signature(settings: ServerSettings): List<Any> = listOf(
        settings.protectionEnabled,
        settings.filterLists.enabled,
        settings.filterLists.filters.filter { it.enabled }.map { it.filterId }.toSet(),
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
