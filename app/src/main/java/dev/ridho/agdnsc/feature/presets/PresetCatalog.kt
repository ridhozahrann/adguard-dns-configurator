package dev.ridho.agdnsc.feature.presets

import dev.ridho.agdnsc.R
import dev.ridho.agdnsc.domain.model.BlockingMode
import dev.ridho.agdnsc.domain.model.FilterItem
import dev.ridho.agdnsc.domain.model.FilterList
import dev.ridho.agdnsc.domain.model.ServerSettings

/** Kelompok preset di layar: dua gaya referensi komunitas + preset tambahan. */
enum class PresetGuide(val titleRes: Int, val noteRes: Int, val sourceUrl: String?) {
    YOKOFFING(
        R.string.guide_yokoffing,
        R.string.guide_yokoffing_note,
        "https://github.com/yokoffing/NextDNS-Config"
    ),
    KHANH(
        R.string.guide_khanh,
        R.string.guide_khanh_note,
        "https://github.com/khanh0209q/NextDNS-Config-Set-And-Forget"
    ),
    OTHER(R.string.guide_other, R.string.guide_other_note, null)
}

private const val ADGUARD_DNS = "AdGuard DNS filter"
private const val HAGEZI_NORMAL = "HaGeZi's Normal Blocklist"
private const val HAGEZI_PRO = "HaGeZi's Pro Blocklist"
private const val HAGEZI_PROPP = "HaGeZi's Pro++ Blocklist"
private const val HAGEZI_THREAT = "HaGeZi's Threat Intelligence Feeds"
private const val HAGEZI_REBIND = "HaGeZi's DNS Rebind Protection"
private const val HAGEZI_DYNDNS = "HaGeZi's DynDNS Blocklist"
private const val HAGEZI_BYPASS = "HaGeZi's Encrypted DNS/VPN/TOR/Proxy Bypass"
private const val HAGEZI_GAMBLING = "HaGeZi's Gambling Blocklist"
private const val OISD_SMALL = "OISD Blocklist Small"

enum class PresetKind(val guide: PresetGuide) {
    // Gaya yokoffing: tingkat blokir
    SET_AND_FORGET(PresetGuide.YOKOFFING),
    BALANCED(PresetGuide.YOKOFFING),
    STRICT(PresetGuide.YOKOFFING),

    // Gaya khanh: skenario pemakaian
    PHONE_LAPTOP(PresetGuide.KHANH),
    HOME_PC(PresetGuide.KHANH),
    OFFICE(PresetGuide.KHANH),

    // Tambahan
    FAMILY(PresetGuide.OTHER),
    LOW_BLOCKING(PresetGuide.OTHER);

    /**
     * Nama filter dari katalog API (HostlistsRegistry); dicari saat preset diterapkan,
     * bukan ID tetap. Nama yang tidak ada dilewati dan dilaporkan.
     */
    val filterNames: List<String>
        get() = when (this) {
            SET_AND_FORGET -> listOf(HAGEZI_NORMAL, OISD_SMALL, HAGEZI_THREAT)
            BALANCED -> listOf(HAGEZI_PRO, HAGEZI_THREAT)
            STRICT -> listOf(HAGEZI_PROPP, HAGEZI_THREAT, HAGEZI_REBIND, HAGEZI_DYNDNS)
            PHONE_LAPTOP -> listOf(HAGEZI_NORMAL, OISD_SMALL, HAGEZI_THREAT)
            HOME_PC -> listOf(HAGEZI_NORMAL, OISD_SMALL, HAGEZI_THREAT, HAGEZI_REBIND, HAGEZI_DYNDNS)
            OFFICE -> listOf(HAGEZI_NORMAL, OISD_SMALL, HAGEZI_THREAT, HAGEZI_REBIND, HAGEZI_BYPASS)
            FAMILY -> listOf(HAGEZI_NORMAL, HAGEZI_GAMBLING)
            LOW_BLOCKING -> listOf(ADGUARD_DNS)
        }

    val titleRes: Int
        get() = when (this) {
            SET_AND_FORGET -> R.string.preset_set_forget
            BALANCED -> R.string.preset_balanced
            STRICT -> R.string.preset_strict
            PHONE_LAPTOP -> R.string.preset_phone_laptop
            HOME_PC -> R.string.preset_home_pc
            OFFICE -> R.string.preset_office
            FAMILY -> R.string.preset_family
            LOW_BLOCKING -> R.string.preset_low_blocking
        }

    val descriptionRes: Int
        get() = when (this) {
            SET_AND_FORGET -> R.string.preset_set_forget_desc
            BALANCED -> R.string.preset_balanced_desc
            STRICT -> R.string.preset_strict_desc
            PHONE_LAPTOP -> R.string.preset_phone_laptop_desc
            HOME_PC -> R.string.preset_home_pc_desc
            OFFICE -> R.string.preset_office_desc
            FAMILY -> R.string.preset_family_desc
            LOW_BLOCKING -> R.string.preset_low_blocking_desc
        }

    val whyFiltersRes: Int
        get() = when (this) {
            SET_AND_FORGET -> R.string.preset_set_forget_why
            BALANCED -> R.string.preset_balanced_why
            STRICT -> R.string.preset_strict_why
            PHONE_LAPTOP -> R.string.preset_phone_laptop_why
            HOME_PC -> R.string.preset_home_pc_why
            OFFICE -> R.string.preset_office_why
            FAMILY -> R.string.preset_family_why
            LOW_BLOCKING -> R.string.preset_low_blocking_why
        }

    companion object {
        /** Semua filter yang dikelola preset; yang tidak dipilih preset aktif akan dimatikan. */
        val managedFilterNames: Set<String> by lazy {
            entries.flatMap { it.filterNames }.toSet()
        }
    }
}

enum class PresetSection(val titleRes: Int) {
    SECURITY(R.string.preset_section_security),
    PRIVACY(R.string.preset_section_privacy),
    PARENTAL(R.string.preset_section_parental),
    FILTERS(R.string.preset_section_filters)
}

data class PresetChange(
    val labelRes: Int,
    val fromRes: Int,
    val toRes: Int,
    val section: PresetSection
)

data class PresetOutcome(
    val settings: ServerSettings,
    val filtersEnabled: Int = 0,
    val filtersDisabled: Int = 0,
    val filtersMissing: List<String> = emptyList(),
    val matchedFilters: List<FilterList> = emptyList()
)

/**
 * Preset dihitung dari pengaturan saat ini, tanpa menghapus user rules atau filter kustom.
 * Filter yang dikelola preset bersifat eksklusif (tier lain dimatikan); filter lain milik
 * pengguna tidak disentuh.
 */
object PresetCatalog {

    private fun findFilter(catalog: List<FilterList>, name: String): FilterList? =
        catalog.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: catalog.firstOrNull { it.name.contains(name, ignoreCase = true) }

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
            return PresetOutcome(base, filtersMissing = kind.filterNames)
        }

        val matched = mutableListOf<FilterList>()
        val missing = mutableListOf<String>()
        kind.filterNames.forEach { name ->
            val found = findFilter(catalog, name)
            if (found == null) missing += name
            else if (matched.none { it.id == found.id }) matched += found
        }

        if (matched.isEmpty()) {
            return PresetOutcome(
                base.copy(filterLists = base.filterLists.copy(enabled = true)),
                filtersMissing = missing
            )
        }

        val enabledIds = matched.map { it.id }.toSet()
        // Filter terkelola yang bukan bagian preset ini dimatikan (tier eksklusif).
        val managedOffIds = PresetKind.managedFilterNames
            .mapNotNull { findFilter(catalog, it)?.id }
            .toSet() - enabledIds

        val merged = linkedMapOf<String, Boolean>()
        base.filterLists.filters.forEach { merged[it.filterId] = it.enabled }
        var disabled = 0
        managedOffIds.forEach { id ->
            if (merged[id] == true) {
                merged[id] = false
                disabled++
            }
        }
        enabledIds.forEach { id -> merged[id] = true }

        return PresetOutcome(
            settings = base.copy(
                filterLists = base.filterLists.copy(
                    enabled = true,
                    filters = merged.map { FilterItem(it.key, it.value) }
                )
            ),
            filtersEnabled = enabledIds.size,
            filtersDisabled = disabled,
            filtersMissing = missing,
            matchedFilters = matched
        )
    }

    private fun ServerSettings.withBaseline(
        nrd: Boolean,
        homoglyph: Boolean,
        typosquatting: Boolean,
        dangerous: Boolean = true,
        blockBrowserTelemetry: Boolean = true,
        blockPrivateRelay: Boolean = false,
        blockKnownScanners: Boolean? = null
    ): ServerSettings = copy(
        protectionEnabled = true,
        blockChromePrefetch = blockBrowserTelemetry,
        blockFirefoxCanary = blockBrowserTelemetry,
        blockPrivateRelay = blockPrivateRelay,
        safebrowsing = safebrowsing.copy(
            enabled = true,
            blockDangerousDomains = dangerous,
            blockNrd = nrd,
            homoglyph = homoglyph,
            typosquatting = typosquatting,
            blockingMode = safebrowsing.blockingMode.copy(mode = BlockingMode.NULL_IP)
        ),
        filterLists = filterLists.copy(enabled = true),
        access = if (blockKnownScanners != null) {
            access.copy(blockKnownScanners = blockKnownScanners)
        } else {
            access
        }
    )

    private fun applyToggles(kind: PresetKind, current: ServerSettings): ServerSettings = when (kind) {
        PresetKind.SET_AND_FORGET -> current
            .withBaseline(nrd = false, homoglyph = false, typosquatting = false)
            .let { it.copy(parental = it.parental.copy(enabled = false)) }

        // yokoffing Balanced: HaGeZi Pro + Threat Intel, tanpa AI/NRD agar minim breakage.
        PresetKind.BALANCED -> current
            .withBaseline(
                nrd = false,
                homoglyph = false,
                typosquatting = false,
                blockKnownScanners = true
            )

        // yokoffing Strict: Pro++ + proteksi penuh (NRD, homoglyph, typosquatting) + anti-bypass.
        PresetKind.STRICT -> current
            .withBaseline(
                nrd = true,
                homoglyph = true,
                typosquatting = true,
                blockPrivateRelay = true,
                blockKnownScanners = true
            )

        // khanh Phone & Laptop: zero-breakage, tanpa rebind protection agar captive portal lancar.
        PresetKind.PHONE_LAPTOP -> current
            .withBaseline(nrd = false, homoglyph = false, typosquatting = false)

        // khanh Home & PC: Normal + OISD + Threat Intel + rebind/DynDNS, AI/NRD tetap OFF.
        PresetKind.HOME_PC -> current
            .withBaseline(
                nrd = false,
                homoglyph = false,
                typosquatting = false,
                blockKnownScanners = true
            )

        // khanh Office: tambah homoglyph/typosquatting + bypass blocking, NRD tetap OFF.
        PresetKind.OFFICE -> current
            .withBaseline(
                nrd = false,
                homoglyph = true,
                typosquatting = true,
                blockPrivateRelay = true,
                blockKnownScanners = true
            )

        PresetKind.FAMILY -> current
            .withBaseline(
                nrd = false,
                homoglyph = false,
                typosquatting = false,
                blockPrivateRelay = true
            )
            .let {
                it.copy(
                    parental = it.parental.copy(
                        enabled = true,
                        blockAdult = true,
                        enginesSafeSearch = true,
                        youtubeSafeSearch = true
                    )
                )
            }

        PresetKind.LOW_BLOCKING -> current
            .withBaseline(
                nrd = false,
                homoglyph = false,
                typosquatting = false,
                dangerous = false,
                blockBrowserTelemetry = false,
                blockPrivateRelay = false
            )
            .let { it.copy(parental = it.parental.copy(enabled = false)) }
    }

    fun changes(before: ServerSettings, after: ServerSettings): List<PresetChange> {
        val changes = mutableListOf<PresetChange>()

        fun bool(section: PresetSection, label: Int, from: Boolean, to: Boolean) {
            if (from != to) changes += PresetChange(label, onOffRes(from), onOffRes(to), section)
        }

        bool(PresetSection.SECURITY, R.string.protection_title, before.protectionEnabled, after.protectionEnabled)
        bool(PresetSection.SECURITY, R.string.enable_safebrowsing, before.safebrowsing.enabled, after.safebrowsing.enabled)
        bool(
            PresetSection.SECURITY,
            R.string.block_dangerous,
            before.safebrowsing.blockDangerousDomains,
            after.safebrowsing.blockDangerousDomains
        )
        bool(PresetSection.SECURITY, R.string.block_nrd, before.safebrowsing.blockNrd, after.safebrowsing.blockNrd)
        bool(PresetSection.SECURITY, R.string.homoglyph, before.safebrowsing.homoglyph, after.safebrowsing.homoglyph)
        bool(
            PresetSection.SECURITY,
            R.string.typosquatting,
            before.safebrowsing.typosquatting,
            after.safebrowsing.typosquatting
        )
        if (before.safebrowsing.blockingMode.mode != after.safebrowsing.blockingMode.mode) {
            changes += PresetChange(
                labelRes = R.string.blocking_mode,
                fromRes = blockingModeRes(before.safebrowsing.blockingMode.mode),
                toRes = blockingModeRes(after.safebrowsing.blockingMode.mode),
                section = PresetSection.SECURITY
            )
        }
        bool(PresetSection.PRIVACY, R.string.chrome_prefetch, before.blockChromePrefetch, after.blockChromePrefetch)
        bool(PresetSection.PRIVACY, R.string.firefox_canary, before.blockFirefoxCanary, after.blockFirefoxCanary)
        bool(PresetSection.PRIVACY, R.string.private_relay, before.blockPrivateRelay, after.blockPrivateRelay)
        bool(PresetSection.SECURITY, R.string.block_scanners, before.access.blockKnownScanners, after.access.blockKnownScanners)
        bool(PresetSection.PARENTAL, R.string.enable_parental, before.parental.enabled, after.parental.enabled)
        bool(PresetSection.PARENTAL, R.string.block_adult, before.parental.blockAdult, after.parental.blockAdult)
        bool(PresetSection.PARENTAL, R.string.safe_search, before.parental.enginesSafeSearch, after.parental.enginesSafeSearch)
        bool(
            PresetSection.PARENTAL,
            R.string.youtube_safe,
            before.parental.youtubeSafeSearch,
            after.parental.youtubeSafeSearch
        )
        bool(PresetSection.FILTERS, R.string.enable_all_filters, before.filterLists.enabled, after.filterLists.enabled)

        return changes
    }

    private fun onOffRes(value: Boolean): Int = if (value) R.string.state_on else R.string.state_off

    private fun blockingModeRes(mode: BlockingMode): Int = when (mode) {
        BlockingMode.NONE -> R.string.mode_off
        BlockingMode.NULL_IP -> R.string.mode_null_ip
        BlockingMode.REFUSED -> R.string.mode_refused
        BlockingMode.NXDOMAIN -> R.string.mode_nxdomain
        BlockingMode.CUSTOM_IP -> R.string.mode_null_ip
        BlockingMode.UNKNOWN -> R.string.no_value
    }
}
