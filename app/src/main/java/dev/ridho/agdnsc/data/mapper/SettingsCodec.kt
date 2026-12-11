package dev.ridho.agdnsc.data.mapper

import dev.ridho.agdnsc.data.dto.DnsServerSettingsDto
import dev.ridho.agdnsc.domain.model.BlockingMode
import dev.ridho.agdnsc.domain.model.ServerSettings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * Menyusun body PUT berisi seluruh pengaturan yang bisa diedit.
 *
 * Dipakai untuk preset, undo, dan backup. Hanya field yang aman dikirim ulang yang ikut,
 * jadi body ini bisa dipakai langsung untuk restore.
 */
object SettingsCodec {

    fun encode(
        settings: ServerSettings,
        clearUserRules: Boolean = false,
        clearAccessRules: Boolean = false
    ): JsonObject {
        val patch = DnsSettingsPatch()
            .protectionEnabled(settings.protectionEnabled)
            .blockTtlSeconds(settings.blockTtlSeconds)
            .ipLogEnabled(settings.ipLogEnabled)
            .blockChromePrefetch(settings.blockChromePrefetch)
            .blockFirefoxCanary(settings.blockFirefoxCanary)
            .blockPrivateRelay(settings.blockPrivateRelay)
            .autoConnectDevices(settings.autoConnectDevicesEnabled)
            .nestedBoolean("safebrowsing_settings", "enabled", settings.safebrowsing.enabled)
            .nestedBoolean(
                "safebrowsing_settings",
                "block_dangerous_domains",
                settings.safebrowsing.blockDangerousDomains
            )
            .nestedBoolean("safebrowsing_settings", "block_nrd", settings.safebrowsing.blockNrd)
            .nestedBoolean(
                "safebrowsing_settings",
                "homoglyph_protection_enabled",
                settings.safebrowsing.homoglyph
            )
            .nestedBoolean(
                "safebrowsing_settings",
                "typosquatting_protection_enabled",
                settings.safebrowsing.typosquatting
            )
            .nestedBoolean("parental_control_settings", "enabled", settings.parental.enabled)
            .nestedBoolean(
                "parental_control_settings",
                "block_adult_websites_enabled",
                settings.parental.blockAdult
            )
            .nestedBoolean(
                "parental_control_settings",
                "engines_safe_search_enabled",
                settings.parental.enginesSafeSearch
            )
            .nestedBoolean(
                "parental_control_settings",
                "youtube_safe_search_enabled",
                settings.parental.youtubeSafeSearch
            )
            .nestedBoolean("filter_lists_settings", "enabled", settings.filterLists.enabled)
            .nestedBoolean("user_rules_settings", "enabled", settings.userRules.enabled)
            .nestedBoolean("access_settings", "enabled", settings.access.enabled)
            .nestedBoolean(
                "access_settings",
                "block_known_scanners",
                settings.access.blockKnownScanners
            )
            .filterList(settings.filterLists.filters)
            .blockedServices(settings.parental.blockedServices)
            .apply {
                settings.parental.blockedCategories?.let { blockedCategories(it) }
            }
            .screenTimeSchedule(settings.parental.schedule)
            .nestedStrings(
                "user_rules_settings",
                "rules",
                if (clearUserRules) emptyList() else settings.userRules.rules
            )
            .nestedStrings(
                "access_settings",
                "allowed_clients",
                if (clearAccessRules) emptyList() else settings.access.allowedClients
            )
            .nestedStrings(
                "access_settings",
                "blocked_clients",
                if (clearAccessRules) emptyList() else settings.access.blockedClients
            )
            .nestedStrings(
                "access_settings",
                "blocked_domain_rules",
                if (clearAccessRules) emptyList() else settings.access.blockedDomainRules
            )

        val mode = settings.safebrowsing.blockingMode.mode.apiValue
        if (mode != null) {
            patch.nestedObject(
                "safebrowsing_settings",
                "blocking_mode_settings",
                buildJsonObject { put("blocking_mode", JsonPrimitive(mode)) }
            )
        }
        return patch.build()
    }

    fun decode(json: Json, element: JsonObject): ServerSettings =
        Mappers.toDomain(json.decodeFromJsonElement(DnsServerSettingsDto.serializer(), element))

    fun blockingModeOf(settings: ServerSettings): BlockingMode = settings.safebrowsing.blockingMode.mode
}
