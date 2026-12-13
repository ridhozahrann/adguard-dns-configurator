package dev.ridho.agdnsc.data.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class UserInfoDto(
    val email: String? = null
)

@Serializable
data class AccessibleAccountDto(
    @SerialName("account_id") val accountId: Long = 0,
    @SerialName("access_level") val accessLevel: String? = null,
    @SerialName("account_type") val accountType: String? = null,
    @SerialName("organization_name") val organizationName: String? = null,
    @SerialName("owner_email") val ownerEmail: String? = null
)

@Serializable
data class LicenseInfoDto(
    @SerialName("license_type") val licenseType: String? = null,
    val status: String? = null,
    @SerialName("expiration_date") val expirationDate: String? = null
)

@Serializable
data class LimitDto(
    val limit: Long = 0,
    val used: Long = 0
)

@Serializable
data class AccountLimitsDto(
    val requests: LimitDto = LimitDto(),
    val devices: LimitDto = LimitDto(),
    @SerialName("dns_servers") val dnsServers: LimitDto = LimitDto(),
    @SerialName("user_rules") val userRules: LimitDto = LimitDto(),
    @SerialName("access_rules") val accessRules: LimitDto = LimitDto(),
    @SerialName("dedicated_ipv4") val dedicatedIpv4: LimitDto = LimitDto()
)

@Serializable
data class NavigationPageDto(
    @SerialName("page_cursor") val pageCursor: String? = null,
    @SerialName("page_number") val pageNumber: Int = 0
)

@Serializable
data class NavigationDto(
    val next: NavigationPageDto? = null,
    val prev: NavigationPageDto? = null
)

@Serializable
data class PagedDto<T>(
    val items: List<T> = emptyList(),
    val navigation: NavigationDto? = null
)

@Serializable
data class DnsServerDto(
    val id: String = "",
    val name: String = "",
    @SerialName("default") val isDefault: Boolean = false,
    @SerialName("devices_count") val devicesCount: Int = 0,
    val settings: DnsServerSettingsDto? = null
)

@Serializable
data class DnsServerSettingsDto(
    @SerialName("protection_enabled") val protectionEnabled: Boolean = false,
    @SerialName("block_ttl_seconds") val blockTtlSeconds: Int = 0,
    @SerialName("ip_log_enabled") val ipLogEnabled: Boolean = false,
    @SerialName("block_chrome_prefetch") val blockChromePrefetch: Boolean = false,
    @SerialName("block_firefox_canary") val blockFirefoxCanary: Boolean = false,
    @SerialName("block_private_relay") val blockPrivateRelay: Boolean = false,
    @SerialName("auto_connect_devices_enabled") val autoConnectDevicesEnabled: Boolean = false,
    @SerialName("blocking_mode_settings") val blockingMode: BlockingModeSettingsDto? = null,
    @SerialName("safebrowsing_settings") val safebrowsing: SafebrowsingSettingsDto? = null,
    @SerialName("parental_control_settings") val parental: ParentalControlSettingsDto? = null,
    @SerialName("filter_lists_settings") val filterLists: FilterListsSettingsDto? = null,
    @SerialName("user_rules_settings") val userRules: UserRulesSettingsDto? = null,
    @SerialName("access_settings") val access: AccessSettingsDto? = null
)

@Serializable
data class BlockingModeSettingsDto(
    @SerialName("blocking_mode") val blockingMode: String? = null,
    @SerialName("ipv4_blocking_address") val ipv4: String? = null,
    @SerialName("ipv6_blocking_address") val ipv6: String? = null
)

@Serializable
data class SafebrowsingSettingsDto(
    val enabled: Boolean = false,
    @SerialName("block_dangerous_domains") val blockDangerousDomains: Boolean = false,
    @SerialName("block_nrd") val blockNrd: Boolean = false,
    @SerialName("homoglyph_protection_enabled") val homoglyph: Boolean = false,
    @SerialName("typosquatting_protection_enabled") val typosquatting: Boolean = false,
    @SerialName("blocking_mode_settings") val blockingMode: BlockingModeSettingsDto? = null
)

@Serializable
data class ParentalControlSettingsDto(
    val enabled: Boolean = false,
    @SerialName("block_adult_websites_enabled") val blockAdult: Boolean = false,
    @SerialName("engines_safe_search_enabled") val enginesSafeSearch: Boolean = false,
    @SerialName("youtube_safe_search_enabled") val youtubeSafeSearch: Boolean = false,
    @SerialName("blocked_services") val blockedServices: List<BlockedWebServiceDto> = emptyList(),
    /**
     * Nullable dan bukan default list: GET settings belum tentu mengembalikan field ini
     * (lihat TECHSPEC §18). Nilai null berarti status kategori tidak bisa dibaca.
     */
    @SerialName("blocked_filtering_categories") val blockedCategories: List<BlockedCategoryDto>? = null,
    @SerialName("screen_time_schedule") val schedule: ScheduleWeekDto? = null
)

@Serializable
data class BlockedCategoryDto(
    val id: String = "",
    val enabled: Boolean = false
)

/** Item dari GET /oapi/v1/parental_control_categories. API hanya mengirim id. */
@Serializable
data class ParentalCategoryDto(
    val id: String = ""
)

@Serializable
data class BlockedWebServiceDto(
    val id: String = "",
    val enabled: Boolean = false
)

@Serializable
data class ScheduleWeekDto(
    @SerialName("daily_schedule") val days: List<ScheduleDayDto> = emptyList()
)

@Serializable
data class ScheduleDayDto(
    @SerialName("day_of_week") val dayOfWeek: String? = null,
    val periods: List<SchedulePeriodDto> = emptyList(),
    val enabled: Boolean? = null,
    @SerialName("from_time") val fromTime: ScheduleTimeDto? = null,
    @SerialName("to_time") val toTime: ScheduleTimeDto? = null
)

@Serializable
data class SchedulePeriodDto(
    val start: ScheduleTimeDto? = null,
    val end: ScheduleTimeDto? = null
)

@Serializable
data class ScheduleTimeDto(
    val hours: Int = 0,
    val minutes: Int = 0
)

@Serializable
data class FilterListsSettingsDto(
    val enabled: Boolean = false,
    @SerialName("filter_list") val filterList: List<FilterListItemDto> = emptyList()
)

@Serializable
data class WebServiceDto(
    val id: String = "",
    val name: String = "",
    @SerialName("icon_svg") val iconSvg: String? = null
)

@Serializable
data class FilterListItemDto(
    val enabled: Boolean = false,
    @SerialName("filter_id") val filterId: String = ""
)

@Serializable
data class FilterListsResponseDto(
    val items: List<FilterListV2Dto> = emptyList()
)

/** Item dari GET /oapi/v2/filter_lists (skema FilterListV2). */
@Serializable
data class FilterListV2Dto(
    @SerialName("filter_id") val filterId: String = "",
    val name: String = "",
    val type: String? = null,
    val description: String? = null,
    @SerialName("rules_count") val rulesCount: Int? = null,
    @SerialName("time_updated") val timeUpdated: String? = null,
    @SerialName("internal") val internalDetails: InternalFilterListDto? = null,
    val custom: CustomFilterListDto? = null
)

@Serializable
data class InternalFilterListDto(
    val categories: List<FilterListCategoryDto> = emptyList(),
    @SerialName("homepage_url") val homepageUrl: String? = null,
    @SerialName("source_url") val sourceUrl: String? = null,
    val tags: List<String> = emptyList()
)

@Serializable
data class FilterListCategoryDto(
    val category: String? = null,
    val description: String? = null,
    val value: String? = null
)

@Serializable
data class CustomFilterListDto(
    @SerialName("availability_status") val availabilityStatus: String? = null,
    val source: CustomFilterListSourceDto? = null,
    @SerialName("sync_status") val syncStatus: String? = null
)

@Serializable
data class CustomFilterListSourceDto(
    @SerialName("source_url") val sourceUrl: String? = null
)

@Serializable
data class UserRulesSettingsDto(
    val enabled: Boolean = false,
    val rules: List<String> = emptyList(),
    @SerialName("rules_count") val rulesCount: Int = 0
)

@Serializable
data class AccessSettingsDto(
    val enabled: Boolean = false,
    @SerialName("block_known_scanners") val blockKnownScanners: Boolean = false,
    @SerialName("allowed_clients") val allowedClients: List<String> = emptyList(),
    @SerialName("blocked_clients") val blockedClients: List<String> = emptyList(),
    @SerialName("blocked_domain_rules") val blockedDomainRules: List<String> = emptyList()
)

@Serializable
data class QueriesStatsDto(
    val queries: Long = 0,
    val blocked: Long = 0,
    val companies: Int = 0
)

@Serializable
data class TimeQueriesStatsDto(
    @SerialName("time_millis") val timeMillis: Long = 0,
    val value: QueriesStatsDto = QueriesStatsDto()
)

@Serializable
data class TimeQueriesStatsListDto(
    val stats: List<TimeQueriesStatsDto> = emptyList()
)

@Serializable
data class DomainQueriesStatsDto(
    val domain: String = "",
    val value: QueriesStatsDto = QueriesStatsDto()
)

@Serializable
data class DomainQueriesStatsListDto(
    val stats: List<DomainQueriesStatsDto> = emptyList()
)

@Serializable
data class FilteringInfoDto(
    @SerialName("filtering_status") val filteringStatus: String? = null,
    @SerialName("filtering_type") val filteringType: String? = null,
    @SerialName("filter_id") val filterId: String? = null,
    @SerialName("blocked_service_id") val blockedServiceId: String? = null,
    @SerialName("filtering_category_id") val categoryId: String? = null,
    @SerialName("filter_rule") val filterRule: String? = null
)

@Serializable
data class QueryLogItemDto(
    val domain: String = "",
    @SerialName("device_id") val deviceId: String? = null,
    @SerialName("time_millis") val timeMillis: Long = 0,
    @SerialName("category_type") val categoryType: String? = null,
    @SerialName("company_id") val companyId: String? = null,
    @SerialName("response_country") val responseCountry: String? = null,
    @SerialName("dns_request_type") val requestType: String? = null,
    @SerialName("dns_proto_type") val dnsProtoType: String? = null,
    val dnssec: Boolean = false,
    val network: String? = null,
    val asn: Int? = null,
    @SerialName("filtering_info") val filteringInfo: FilteringInfoDto? = null
)

@Serializable
data class QueryLogResponseDto(
    val items: List<QueryLogItemDto> = emptyList(),
    val pages: List<PageDto> = emptyList()
)

@Serializable
data class DeviceQueriesStatsDto(
    @SerialName("device_id") val deviceId: String = "",
    val value: QueriesStatsDto = QueriesStatsDto()
)

@Serializable
data class DeviceQueriesStatsListDto(
    val stats: List<DeviceQueriesStatsDto> = emptyList()
)

@Serializable
data class CompanyQueriesStatsDto(
    @SerialName("company_name") val companyName: String = "",
    val value: QueriesStatsDto = QueriesStatsDto()
)

@Serializable
data class CompanyQueriesStatsListDto(
    val stats: List<CompanyQueriesStatsDto> = emptyList()
)

@Serializable
data class CategoryQueriesStatsDto(
    @SerialName("category_type") val categoryType: String? = null,
    val queries: Long = 0
)

@Serializable
data class CategoryQueriesStatsListDto(
    val stats: List<CategoryQueriesStatsDto> = emptyList()
)

@Serializable
data class CountryQueriesStatsDto(
    val country: String = "",
    val value: QueriesStatsDto = QueriesStatsDto()
)

@Serializable
data class CountryQueriesStatsListDto(
    val stats: List<CountryQueriesStatsDto> = emptyList()
)

@Serializable
data class FilterListQueriesStatsDto(
    @SerialName("filter_id") val filterId: String = "",
    val blocked: Long = 0
)

@Serializable
data class FilterListQueriesStatsListDto(
    val stats: List<FilterListQueriesStatsDto> = emptyList()
)

@Serializable
data class DeviceSettingsDto(
    @SerialName("protection_enabled") val protectionEnabled: Boolean = false,
    @SerialName("doh_auth_enabled") val dohAuthEnabled: Boolean = false,
    @SerialName("detect_doh_auth_only") val detectDohAuthOnly: Boolean = false
)

@Serializable
data class DeviceDto(
    val id: String = "",
    val name: String = "",
    @SerialName("device_type") val deviceType: String? = null,
    @SerialName("dns_server_id") val dnsServerId: String? = null,
    val settings: DeviceSettingsDto? = null,
    @SerialName("dns_addresses") val dnsAddresses: DnsAddressesDto? = null
)

@Serializable
data class DnsAddressesDto(
    @SerialName("dns_over_https_url") val doh: String? = null,
    @SerialName("dns_over_https_with_auth_url") val dohAuth: String? = null,
    @SerialName("dns_over_tls_url") val dot: String? = null,
    @SerialName("dns_over_quic_url") val doq: String? = null,
    @SerialName("bootstrap_addresses") val bootstrap: List<String> = emptyList(),
    @SerialName("ip_addresses") val ipAddresses: List<IpAddressDto> = emptyList()
)

@Serializable
data class IpAddressDto(
    @SerialName("ip_address") val ip: String = "",
    @SerialName("type") val type: String? = null
)

@Serializable
data class DedicatedIpsDto(
    val ipv4: List<String> = emptyList(),
    val ipv6: List<String> = emptyList()
)

@Serializable
data class PageDto(
    @SerialName("page_cursor") val pageCursor: String = "",
    @SerialName("page_number") val pageNumber: Int = 0,
    @SerialName("current") val current: Boolean = false
)

@Serializable
data class FieldErrorDto(
    val field: String? = null,
    val msg: String? = null
)

@Serializable
data class ErrorResponseDto(
    @SerialName("error_code") val errorCode: String? = null,
    val message: String? = null,
    val fields: List<FieldErrorDto> = emptyList()
)
