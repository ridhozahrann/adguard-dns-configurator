package dev.ridho.agdnsc.domain.model

data class UserInfo(val email: String?)

enum class ThemeMode {
    SYSTEM, LIGHT, DARK;

    companion object {
        fun from(value: String?): ThemeMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: SYSTEM
    }
}

enum class AccessLevel {
    OWNER, ADMIN, VIEWER, UNKNOWN;

    val canEdit: Boolean get() = this == OWNER || this == ADMIN

    companion object {
        fun from(value: String?): AccessLevel =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: UNKNOWN
    }
}

data class Account(
    val id: Long,
    val accessLevel: AccessLevel,
    val ownerEmail: String?,
    val organizationName: String?
)

enum class LicenseType {
    STARTER, PERSONAL, TEAM, ENTERPRISE, UNKNOWN;

    val isPaid: Boolean get() = this != STARTER && this != UNKNOWN

    companion object {
        fun from(value: String?): LicenseType =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: UNKNOWN
    }
}

data class LicenseInfo(
    val type: LicenseType,
    val status: String?,
    val expirationDate: String?
)

data class Limit(val limit: Long, val used: Long) {
    val fraction: Float
        get() = if (limit <= 0) 0f else (used.toFloat() / limit.toFloat()).coerceIn(0f, 1f)

    val isNearLimit: Boolean get() = limit > 0 && used.toFloat() / limit >= 0.9f
}

data class AccountLimits(
    val requests: Limit = Limit(0, 0),
    val devices: Limit = Limit(0, 0),
    val dnsServers: Limit = Limit(0, 0),
    val userRules: Limit = Limit(0, 0),
    val accessRules: Limit = Limit(0, 0),
    val dedicatedIpv4: Limit = Limit(0, 0)
)

data class DnsServer(
    val id: String,
    val name: String,
    val isDefault: Boolean,
    val devicesCount: Int
)

enum class BlockingMode(val apiValue: String?) {
    NONE("NONE"),
    NULL_IP("NULL_IP"),
    REFUSED("REFUSED"),
    NXDOMAIN("NXDOMAIN"),
    CUSTOM_IP("CUSTOM_IP"),
    UNKNOWN(null);

    companion object {
        fun from(value: String?): BlockingMode =
            entries.firstOrNull { it.apiValue != null && it.apiValue.equals(value, ignoreCase = true) }
                ?: UNKNOWN
    }
}

data class BlockingModeSettings(
    val mode: BlockingMode = BlockingMode.UNKNOWN,
    val ipv4: String? = null,
    val ipv6: String? = null
)

data class SafebrowsingSettings(
    val enabled: Boolean = false,
    val blockDangerousDomains: Boolean = false,
    val blockNrd: Boolean = false,
    val homoglyph: Boolean = false,
    val typosquatting: Boolean = false,
    val blockingMode: BlockingModeSettings = BlockingModeSettings()
)

data class FilterItem(val filterId: String, val enabled: Boolean)

enum class FilterListType {
    INTERNAL, CUSTOM, UNKNOWN;

    companion object {
        fun from(value: String?): FilterListType =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: UNKNOWN
    }
}

/** Satu daftar filter dari katalog akun (bukan status aktif server). */
data class FilterList(
    val id: String,
    val name: String,
    val type: FilterListType = FilterListType.UNKNOWN,
    val description: String? = null,
    val rulesCount: Int = 0,
    val categories: List<String> = emptyList(),
    val homepageUrl: String? = null,
    val sourceUrl: String? = null,
    val updatedAt: String? = null,
    val syncStatus: String? = null,
    val availabilityStatus: String? = null
)

data class FilterListsSettings(
    val enabled: Boolean = false,
    val filters: List<FilterItem> = emptyList()
) {
    val hasActiveFilter: Boolean get() = enabled && filters.any { it.enabled }
}

data class UserRulesSettings(
    val enabled: Boolean = false,
    val rules: List<String> = emptyList(),
    val rulesCount: Int = 0
)

data class AccessSettings(
    val enabled: Boolean = false,
    val blockKnownScanners: Boolean = false,
    val allowedClients: List<String> = emptyList(),
    val blockedClients: List<String> = emptyList(),
    val blockedDomainRules: List<String> = emptyList()
)

data class ScheduleTime(val hours: Int, val minutes: Int) {
    val minutesOfDay: Int get() = hours * 60 + minutes
    override fun toString(): String = "%02d:%02d".format(hours, minutes)
}

data class SchedulePeriod(val start: ScheduleTime, val end: ScheduleTime)

data class ScheduleDay(
    val dayOfWeek: String,
    val periods: List<SchedulePeriod> = emptyList()
)

data class ParentalSettings(
    val enabled: Boolean = false,
    val blockAdult: Boolean = false,
    val enginesSafeSearch: Boolean = false,
    val youtubeSafeSearch: Boolean = false,
    val blockedServices: List<BlockedService> = emptyList(),
    /**
     * Null berarti server tidak mengembalikan `blocked_filtering_categories`; UI tidak
     * boleh menebak isinya karena update array bersifat replace.
     */
    val blockedCategories: List<BlockedCategory>? = null,
    val schedule: List<ScheduleDay> = emptyList()
)

data class BlockedService(val id: String, val enabled: Boolean)

data class BlockedCategory(val id: String, val enabled: Boolean)

/** Layanan web dari katalog akun (GET /oapi/v1/web_services). */
data class WebService(val id: String, val name: String)

data class StatsSummary(
    val queries: Long = 0,
    val blocked: Long = 0,
    val companies: Int = 0
) {
    val ratio: Float get() = if (queries <= 0) 0f else blocked.toFloat() / queries.toFloat()
}

data class StatsBucket(val timeMillis: Long, val queries: Long, val blocked: Long)

data class DomainStat(val domain: String, val queries: Long, val blocked: Long)

data class QueryLogEntry(
    val domain: String,
    val deviceId: String?,
    val timeMillis: Long,
    val blocked: Boolean,
    val status: String?,
    val source: String?,
    val filterId: String?,
    val category: String?,
    val company: String?,
    val country: String?,
    val requestType: String?,
    val filterRule: String? = null,
    val blockedServiceId: String? = null,
    val filteringCategoryId: String? = null,
    val dnssec: Boolean = false,
    val dnsProto: String? = null,
    val network: String? = null,
    val asn: Int? = null
)

data class QueryLogPage(val entries: List<QueryLogEntry>, val nextCursor: String?)

data class DeviceDnsAddresses(
    val doh: String? = null,
    val dohAuth: String? = null,
    val dot: String? = null,
    val doq: String? = null,
    val bootstrap: List<String> = emptyList()
) {
    val isEmpty: Boolean get() = doh == null && dot == null && doq == null
}

enum class DeviceType(val apiValue: String) {
    ANDROID("ANDROID"),
    IOS("IOS"),
    WINDOWS("WINDOWS"),
    MAC("MAC"),
    LINUX("LINUX"),
    ROUTER("ROUTER"),
    SMART_TV("SMART_TV"),
    GAME_CONSOLE("GAME_CONSOLE"),
    UNKNOWN("UNKNOWN");

    companion object {
        fun from(value: String?): DeviceType =
            entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) } ?: UNKNOWN
    }
}

data class Device(
    val id: String,
    val name: String,
    val type: String?,
    val protectionEnabled: Boolean,
    val serverId: String?,
    val dohAuthEnabled: Boolean = false,
    val detectDohAuthOnly: Boolean = false,
    val addresses: DeviceDnsAddresses = DeviceDnsAddresses()
)

/** Satu baris peringkat statistik (device, company, kategori, negara, filter). */
data class RankItem(val label: String, val queries: Long, val blocked: Long = 0)

data class ServerSettings(
    val protectionEnabled: Boolean = false,
    val blockTtlSeconds: Int = 0,
    val ipLogEnabled: Boolean = false,
    val blockChromePrefetch: Boolean = false,
    val blockFirefoxCanary: Boolean = false,
    val blockPrivateRelay: Boolean = false,
    val autoConnectDevicesEnabled: Boolean = false,
    val blockingMode: BlockingModeSettings = BlockingModeSettings(),
    val safebrowsing: SafebrowsingSettings = SafebrowsingSettings(),
    val parental: ParentalSettings = ParentalSettings(),
    val filterLists: FilterListsSettings = FilterListsSettings(),
    val userRules: UserRulesSettings = UserRulesSettings(),
    val access: AccessSettings = AccessSettings()
) {
    companion object {
        val EMPTY = ServerSettings()
    }
}

data class SessionData(
    val email: String?,
    val accounts: List<Account>,
    val activeAccountId: Long,
    val accessLevel: AccessLevel,
    val license: LicenseInfo,
    val limits: AccountLimits,
    val offline: Boolean = false
)

enum class SessionStatus { LOADING, SIGNED_OUT, SIGNED_IN }

data class SessionState(
    val status: SessionStatus,
    val data: SessionData? = null,
    val error: String? = null
)
