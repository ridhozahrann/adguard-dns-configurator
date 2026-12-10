package dev.ridho.agdnsc.feature.presets

import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.domain.model.BlockingMode
import dev.ridho.agdnsc.domain.model.FilterItem
import dev.ridho.agdnsc.domain.model.FilterList
import dev.ridho.agdnsc.domain.model.ServerSettings

enum class PresetKind {
    SET_AND_FORGET,
    STRICT,
    FAMILY,
    LOW_BLOCKING;

    /** Nama filter dari katalog API; dicari saat preset diterapkan, bukan ID tetap. */
    val filterNames: List<String>
        get() = when (this) {
            SET_AND_FORGET -> listOf("AdGuard DNS filter")
            STRICT -> listOf(
                "AdGuard DNS filter",
                "AdAway",
                "AdGuard Mobile Ads filter",
                "Peter Lowe's list"
            )
            FAMILY -> listOf("AdGuard DNS filter", "AdGuard Family")
            LOW_BLOCKING -> listOf("AdGuard DNS filter")
        }

    val titleRes: Int
        get() = when (this) {
            SET_AND_FORGET -> R.string.preset_set_forget
            STRICT -> R.string.preset_strict
            FAMILY -> R.string.preset_family
            LOW_BLOCKING -> R.string.preset_low_blocking
        }

    val descriptionRes: Int
        get() = when (this) {
            SET_AND_FORGET -> R.string.preset_set_forget_desc
            STRICT -> R.string.preset_strict_desc
            FAMILY -> R.string.preset_family_desc
            LOW_BLOCKING -> R.string.preset_low_blocking_desc
        }
}

data class PresetChange(val labelRes: Int, val from: String, val to: String)

data class PresetOutcome(
    val settings: ServerSettings,
    val filtersEnabled: Int = 0,
    val filtersMissing: List<String> = emptyList()
)

/**
 * Preset dihitung dari pengaturan saat ini, tanpa menghapus user rules atau filter kustom.
 * Filter hanya diaktifkan lewat sakelar induk, jadi tidak ada ID filter yang di-hardcode.
 */
object PresetCatalog {

    /**
     * Terapkan preset. Filter dicari lewat nama di katalog; filter yang tidak ada dilewati
     * dan dilaporkan (partial apply), sesuai PRD FR-P1.
     */
    fun apply(
        kind: PresetKind,
        current: ServerSettings,
        catalog: List<FilterList> = emptyList()
    ): PresetOutcome {
        val base = applyToggles(kind, current)
        if (catalog.isEmpty()) {
            return PresetOutcome(base, filtersEnabled = 0, filtersMissing = kind.filterNames)
        }

        val matched = mutableListOf<FilterList>()
        val missing = mutableListOf<String>()
        kind.filterNames.forEach { name ->
            val found = catalog.firstOrNull { it.name.equals(name, ignoreCase = true) }
                ?: catalog.firstOrNull { it.name.contains(name, ignoreCase = true) }
            if (found == null) missing += name
            else if (matched.none { it.id == found.id }) matched += found
        }

        if (matched.isEmpty()) {
            return PresetOutcome(base.copy(filterLists = base.filterLists.copy(enabled = true)), 0, missing)
        }

        val enabledIds = matched.map { it.id }.toSet()
        val existing = base.filterLists.filters
        val merged = linkedMapOf<String, Boolean>()
        existing.forEach { merged[it.filterId] = it.enabled }
        enabledIds.forEach { id -> merged[id] = true }

        return PresetOutcome(
            settings = base.copy(
                filterLists = base.filterLists.copy(
                    enabled = true,
                    filters = merged.map { FilterItem(it.key, it.value) }
                )
            ),
            filtersEnabled = enabledIds.size,
            filtersMissing = missing
        )
    }

    private fun applyToggles(kind: PresetKind, current: ServerSettings): ServerSettings = when (kind) {
        PresetKind.SET_AND_FORGET -> current.copy(
            protectionEnabled = true,
            safebrowsing = current.safebrowsing.copy(
                enabled = true,
                blockDangerousDomains = true,
                blockNrd = false,
                homoglyph = false,
                typosquatting = false,
                blockingMode = current.safebrowsing.blockingMode.copy(mode = BlockingMode.NULL_IP)
            ),
            parental = current.parental.copy(enabled = false),
            filterLists = current.filterLists.copy(enabled = true)
        )

        PresetKind.STRICT -> current.copy(
            protectionEnabled = true,
            safebrowsing = current.safebrowsing.copy(
                enabled = true,
                blockDangerousDomains = true,
                blockNrd = true,
                homoglyph = true,
                typosquatting = true,
                blockingMode = current.safebrowsing.blockingMode.copy(mode = BlockingMode.NULL_IP)
            ),
            filterLists = current.filterLists.copy(enabled = true)
        )

        PresetKind.FAMILY -> current.copy(
            protectionEnabled = true,
            safebrowsing = current.safebrowsing.copy(
                enabled = true,
                blockDangerousDomains = true,
                blockingMode = current.safebrowsing.blockingMode.copy(mode = BlockingMode.NULL_IP)
            ),
            parental = current.parental.copy(
                enabled = true,
                blockAdult = true,
                enginesSafeSearch = true,
                youtubeSafeSearch = true
            ),
            filterLists = current.filterLists.copy(enabled = true)
        )

        PresetKind.LOW_BLOCKING -> current.copy(
            protectionEnabled = true,
            safebrowsing = current.safebrowsing.copy(
                enabled = true,
                blockDangerousDomains = false,
                blockNrd = false,
                homoglyph = false,
                typosquatting = false,
                blockingMode = current.safebrowsing.blockingMode.copy(mode = BlockingMode.NULL_IP)
            ),
            parental = current.parental.copy(enabled = false),
            filterLists = current.filterLists.copy(enabled = true)
        )
    }

    fun changes(before: ServerSettings, after: ServerSettings): List<PresetChange> {
        val changes = mutableListOf<PresetChange>()

        fun bool(label: Int, from: Boolean, to: Boolean) {
            if (from != to) changes += PresetChange(label, onOff(from), onOff(to))
        }

        bool(R.string.protection_title, before.protectionEnabled, after.protectionEnabled)
        bool(R.string.enable_safebrowsing, before.safebrowsing.enabled, after.safebrowsing.enabled)
        bool(
            R.string.block_dangerous,
            before.safebrowsing.blockDangerousDomains,
            after.safebrowsing.blockDangerousDomains
        )
        bool(R.string.block_nrd, before.safebrowsing.blockNrd, after.safebrowsing.blockNrd)
        bool(R.string.homoglyph, before.safebrowsing.homoglyph, after.safebrowsing.homoglyph)
        bool(
            R.string.typosquatting,
            before.safebrowsing.typosquatting,
            after.safebrowsing.typosquatting
        )
        if (before.safebrowsing.blockingMode.mode != after.safebrowsing.blockingMode.mode) {
            changes += PresetChange(
                R.string.blocking_mode,
                before.safebrowsing.blockingMode.mode.name,
                after.safebrowsing.blockingMode.mode.name
            )
        }
        bool(R.string.enable_parental, before.parental.enabled, after.parental.enabled)
        bool(R.string.block_adult, before.parental.blockAdult, after.parental.blockAdult)
        bool(R.string.safe_search, before.parental.enginesSafeSearch, after.parental.enginesSafeSearch)
        bool(
            R.string.youtube_safe,
            before.parental.youtubeSafeSearch,
            after.parental.youtubeSafeSearch
        )
        bool(R.string.enable_all_filters, before.filterLists.enabled, after.filterLists.enabled)

        return changes
    }

    private fun onOff(value: Boolean): String = if (value) "ON" else "OFF"
}
