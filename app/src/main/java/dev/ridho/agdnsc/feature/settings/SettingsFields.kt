package dev.ridho.agdnsc.feature.settings

import dev.ridho.agdnsc.domain.model.BlockingMode
import dev.ridho.agdnsc.domain.model.ServerSettings

/**
 * Baca/tulis satu field settings berdasarkan id field di UI.
 *
 * Dipakai untuk optimistic update dan rollback: nilai lama dibaca dari state
 * sebelum perubahan, lalu ditulis balik persis saat PUT gagal.
 */
object SettingsFields {

    val ALL: List<String> = listOf(
        "protection_enabled",
        "ip_log_enabled",
        "block_chrome_prefetch",
        "block_firefox_canary",
        "block_private_relay",
        "auto_connect_devices_enabled",
        "block_ttl_seconds",
        "blocking_mode_settings",
        "safebrowsing_settings.enabled",
        "safebrowsing_settings.block_dangerous_domains",
        "safebrowsing_settings.block_nrd",
        "safebrowsing_settings.homoglyph_protection_enabled",
        "safebrowsing_settings.typosquatting_protection_enabled",
        "parental_control_settings.enabled",
        "parental_control_settings.block_adult_websites_enabled",
        "parental_control_settings.engines_safe_search_enabled",
        "parental_control_settings.youtube_safe_search_enabled",
        "filter_lists_settings.enabled",
        "user_rules_settings.enabled",
        "access_settings.enabled",
        "access_settings.block_known_scanners"
    )

    fun read(settings: ServerSettings, field: String): Any? = when (field) {
        "protection_enabled" -> settings.protectionEnabled
        "ip_log_enabled" -> settings.ipLogEnabled
        "block_chrome_prefetch" -> settings.blockChromePrefetch
        "block_firefox_canary" -> settings.blockFirefoxCanary
        "block_private_relay" -> settings.blockPrivateRelay
        "auto_connect_devices_enabled" -> settings.autoConnectDevicesEnabled
        "block_ttl_seconds" -> settings.blockTtlSeconds
        "blocking_mode_settings" -> settings.blockingMode.mode
        "safebrowsing_settings.enabled" -> settings.safebrowsing.enabled
        "safebrowsing_settings.block_dangerous_domains" -> settings.safebrowsing.blockDangerousDomains
        "safebrowsing_settings.block_nrd" -> settings.safebrowsing.blockNrd
        "safebrowsing_settings.homoglyph_protection_enabled" -> settings.safebrowsing.homoglyph
        "safebrowsing_settings.typosquatting_protection_enabled" -> settings.safebrowsing.typosquatting
        "parental_control_settings.enabled" -> settings.parental.enabled
        "parental_control_settings.block_adult_websites_enabled" -> settings.parental.blockAdult
        "parental_control_settings.engines_safe_search_enabled" -> settings.parental.enginesSafeSearch
        "parental_control_settings.youtube_safe_search_enabled" -> settings.parental.youtubeSafeSearch
        "filter_lists_settings.enabled" -> settings.filterLists.enabled
        "user_rules_settings.enabled" -> settings.userRules.enabled
        "access_settings.enabled" -> settings.access.enabled
        "access_settings.block_known_scanners" -> settings.access.blockKnownScanners
        else -> null
    }

    fun write(settings: ServerSettings, field: String, value: Any?): ServerSettings = when (field) {
        "protection_enabled" -> settings.copy(protectionEnabled = value as? Boolean ?: false)
        "ip_log_enabled" -> settings.copy(ipLogEnabled = value as? Boolean ?: false)
        "block_chrome_prefetch" -> settings.copy(blockChromePrefetch = value as? Boolean ?: false)
        "block_firefox_canary" -> settings.copy(blockFirefoxCanary = value as? Boolean ?: false)
        "block_private_relay" -> settings.copy(blockPrivateRelay = value as? Boolean ?: false)
        "auto_connect_devices_enabled" ->
            settings.copy(autoConnectDevicesEnabled = value as? Boolean ?: false)
        "block_ttl_seconds" ->
            settings.copy(blockTtlSeconds = value as? Int ?: settings.blockTtlSeconds)
        "blocking_mode_settings" -> settings.copy(
            blockingMode = settings.blockingMode.copy(
                mode = value as? BlockingMode ?: BlockingMode.UNKNOWN
            )
        )
        "safebrowsing_settings.enabled" ->
            settings.copy(safebrowsing = settings.safebrowsing.copy(enabled = value as? Boolean ?: false))
        "safebrowsing_settings.block_dangerous_domains" ->
            settings.copy(
                safebrowsing = settings.safebrowsing.copy(
                    blockDangerousDomains = value as? Boolean ?: false
                )
            )
        "safebrowsing_settings.block_nrd" ->
            settings.copy(safebrowsing = settings.safebrowsing.copy(blockNrd = value as? Boolean ?: false))
        "safebrowsing_settings.homoglyph_protection_enabled" ->
            settings.copy(safebrowsing = settings.safebrowsing.copy(homoglyph = value as? Boolean ?: false))
        "safebrowsing_settings.typosquatting_protection_enabled" ->
            settings.copy(
                safebrowsing = settings.safebrowsing.copy(typosquatting = value as? Boolean ?: false)
            )
        "parental_control_settings.enabled" ->
            settings.copy(parental = settings.parental.copy(enabled = value as? Boolean ?: false))
        "parental_control_settings.block_adult_websites_enabled" ->
            settings.copy(parental = settings.parental.copy(blockAdult = value as? Boolean ?: false))
        "parental_control_settings.engines_safe_search_enabled" ->
            settings.copy(parental = settings.parental.copy(enginesSafeSearch = value as? Boolean ?: false))
        "parental_control_settings.youtube_safe_search_enabled" ->
            settings.copy(parental = settings.parental.copy(youtubeSafeSearch = value as? Boolean ?: false))
        "filter_lists_settings.enabled" ->
            settings.copy(filterLists = settings.filterLists.copy(enabled = value as? Boolean ?: false))
        "user_rules_settings.enabled" ->
            settings.copy(userRules = settings.userRules.copy(enabled = value as? Boolean ?: false))
        "access_settings.enabled" ->
            settings.copy(access = settings.access.copy(enabled = value as? Boolean ?: false))
        "access_settings.block_known_scanners" ->
            settings.copy(access = settings.access.copy(blockKnownScanners = value as? Boolean ?: false))
        else -> settings
    }
}
