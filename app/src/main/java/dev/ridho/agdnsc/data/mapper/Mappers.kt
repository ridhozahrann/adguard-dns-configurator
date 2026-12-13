package dev.ridho.agdnsc.data.mapper

import dev.ridho.agdnsc.data.dto.AccessSettingsDto
import dev.ridho.agdnsc.data.dto.AccessibleAccountDto
import dev.ridho.agdnsc.data.dto.AccountLimitsDto
import dev.ridho.agdnsc.data.dto.BlockingModeSettingsDto
import dev.ridho.agdnsc.data.dto.CategoryQueriesStatsDto
import dev.ridho.agdnsc.data.dto.CompanyQueriesStatsDto
import dev.ridho.agdnsc.data.dto.CountryQueriesStatsDto
import dev.ridho.agdnsc.data.dto.DeviceDto
import dev.ridho.agdnsc.data.dto.DeviceQueriesStatsDto
import dev.ridho.agdnsc.data.dto.DomainQueriesStatsDto
import dev.ridho.agdnsc.data.dto.FilterListQueriesStatsDto
import dev.ridho.agdnsc.data.dto.QueryLogItemDto
import dev.ridho.agdnsc.data.dto.QueriesStatsDto
import dev.ridho.agdnsc.data.dto.TimeQueriesStatsDto
import dev.ridho.agdnsc.data.dto.DnsServerDto
import dev.ridho.agdnsc.data.dto.DnsServerSettingsDto
import dev.ridho.agdnsc.data.dto.FilterListItemDto
import dev.ridho.agdnsc.data.dto.FilterListV2Dto
import dev.ridho.agdnsc.data.dto.FilterListsSettingsDto
import dev.ridho.agdnsc.data.dto.LicenseInfoDto
import dev.ridho.agdnsc.data.dto.LimitDto
import dev.ridho.agdnsc.data.dto.ParentalControlSettingsDto
import dev.ridho.agdnsc.data.dto.SafebrowsingSettingsDto
import dev.ridho.agdnsc.data.dto.ScheduleDayDto
import dev.ridho.agdnsc.data.dto.ScheduleTimeDto
import dev.ridho.agdnsc.data.dto.UserRulesSettingsDto
import dev.ridho.agdnsc.data.dto.WebServiceDto
import dev.ridho.agdnsc.domain.model.AccessLevel
import dev.ridho.agdnsc.domain.model.AccessSettings
import dev.ridho.agdnsc.domain.model.Account
import dev.ridho.agdnsc.domain.model.AccountLimits
import dev.ridho.agdnsc.domain.model.BlockedCategory
import dev.ridho.agdnsc.domain.model.BlockedService
import dev.ridho.agdnsc.domain.model.BlockingMode
import dev.ridho.agdnsc.domain.model.BlockingModeSettings
import dev.ridho.agdnsc.domain.model.Device
import dev.ridho.agdnsc.domain.model.DeviceDnsAddresses
import dev.ridho.agdnsc.domain.model.DnsServer
import dev.ridho.agdnsc.domain.model.DomainStat
import dev.ridho.agdnsc.domain.model.FilterItem
import dev.ridho.agdnsc.domain.model.FilterList
import dev.ridho.agdnsc.domain.model.FilterListType
import dev.ridho.agdnsc.domain.model.FilterListsSettings
import dev.ridho.agdnsc.domain.model.LicenseInfo
import dev.ridho.agdnsc.domain.model.LicenseType
import dev.ridho.agdnsc.domain.model.Limit
import dev.ridho.agdnsc.domain.model.QueryLogEntry
import dev.ridho.agdnsc.domain.model.RankItem
import dev.ridho.agdnsc.domain.model.StatsBucket
import dev.ridho.agdnsc.domain.model.StatsSummary
import dev.ridho.agdnsc.domain.model.ParentalSettings
import dev.ridho.agdnsc.domain.model.SafebrowsingSettings
import dev.ridho.agdnsc.domain.model.ScheduleDay
import dev.ridho.agdnsc.domain.model.SchedulePeriod
import dev.ridho.agdnsc.domain.model.ScheduleTime
import dev.ridho.agdnsc.domain.model.ServerSettings
import dev.ridho.agdnsc.domain.model.UserRulesSettings
import dev.ridho.agdnsc.domain.model.WebService

object Mappers {

    fun toDomain(dto: AccessibleAccountDto) = Account(
        id = dto.accountId,
        accessLevel = AccessLevel.from(dto.accessLevel),
        ownerEmail = dto.ownerEmail,
        organizationName = dto.organizationName
    )

    fun toDomain(dto: LicenseInfoDto) = LicenseInfo(
        type = LicenseType.from(dto.licenseType),
        status = dto.status,
        expirationDate = dto.expirationDate
    )

    fun toDomain(dto: DnsServerDto) = DnsServer(
        id = dto.id,
        name = dto.name,
        isDefault = dto.isDefault,
        devicesCount = dto.devicesCount
    )

    fun toDomain(dto: LimitDto) = Limit(limit = dto.limit, used = dto.used)

    fun toDomain(dto: AccountLimitsDto) = AccountLimits(
        requests = toDomain(dto.requests),
        devices = toDomain(dto.devices),
        dnsServers = toDomain(dto.dnsServers),
        userRules = toDomain(dto.userRules),
        accessRules = toDomain(dto.accessRules),
        dedicatedIpv4 = toDomain(dto.dedicatedIpv4)
    )

    fun toDomain(dto: DnsServerSettingsDto) = ServerSettings(
        protectionEnabled = dto.protectionEnabled,
        blockTtlSeconds = dto.blockTtlSeconds,
        ipLogEnabled = dto.ipLogEnabled,
        blockChromePrefetch = dto.blockChromePrefetch,
        blockFirefoxCanary = dto.blockFirefoxCanary,
        blockPrivateRelay = dto.blockPrivateRelay,
        autoConnectDevicesEnabled = dto.autoConnectDevicesEnabled,
        blockingMode = toDomain(dto.blockingMode),
        safebrowsing = toDomain(dto.safebrowsing),
        parental = toDomain(dto.parental),
        filterLists = toDomain(dto.filterLists),
        userRules = toDomain(dto.userRules),
        access = toDomain(dto.access)
    )

    private fun toDomain(dto: BlockingModeSettingsDto?) = BlockingModeSettings(
        mode = BlockingMode.from(dto?.blockingMode),
        ipv4 = dto?.ipv4,
        ipv6 = dto?.ipv6
    )

    private fun toDomain(dto: SafebrowsingSettingsDto?) = SafebrowsingSettings(
        enabled = dto?.enabled ?: false,
        blockDangerousDomains = dto?.blockDangerousDomains ?: false,
        blockNrd = dto?.blockNrd ?: false,
        homoglyph = dto?.homoglyph ?: false,
        typosquatting = dto?.typosquatting ?: false,
        blockingMode = toDomain(dto?.blockingMode)
    )

    fun toDomain(dto: FilterListV2Dto) = FilterList(
        id = dto.filterId,
        name = dto.name,
        type = FilterListType.from(dto.type),
        description = dto.description?.takeIf { it.isNotBlank() },
        rulesCount = dto.rulesCount ?: 0,
        categories = dto.internalDetails?.categories
            ?.mapNotNull { it.value ?: it.description }
            ?.filter { it.isNotBlank() }
            .orEmpty(),
        homepageUrl = dto.internalDetails?.homepageUrl,
        sourceUrl = dto.internalDetails?.sourceUrl ?: dto.custom?.source?.sourceUrl,
        updatedAt = dto.timeUpdated,
        syncStatus = dto.custom?.syncStatus,
        availabilityStatus = dto.custom?.availabilityStatus
    )

    fun toDomain(dto: WebServiceDto) = WebService(id = dto.id, name = dto.name)

    fun toDomain(dto: QueriesStatsDto) = StatsSummary(
        queries = dto.queries,
        blocked = dto.blocked,
        companies = dto.companies
    )

    fun toDomain(dto: TimeQueriesStatsDto) = StatsBucket(
        timeMillis = dto.timeMillis,
        queries = dto.value.queries,
        blocked = dto.value.blocked
    )

    fun toDomain(dto: DomainQueriesStatsDto) = DomainStat(
        domain = dto.domain,
        queries = dto.value.queries,
        blocked = dto.value.blocked
    )

    fun toDomain(dto: DeviceDto) = Device(
        id = dto.id,
        name = dto.name,
        type = dto.deviceType,
        protectionEnabled = dto.settings?.protectionEnabled ?: false,
        serverId = dto.dnsServerId,
        dohAuthEnabled = dto.settings?.dohAuthEnabled ?: false,
        detectDohAuthOnly = dto.settings?.detectDohAuthOnly ?: false,
        addresses = DeviceDnsAddresses(
            doh = dto.dnsAddresses?.doh,
            dohAuth = dto.dnsAddresses?.dohAuth,
            dot = dto.dnsAddresses?.dot,
            doq = dto.dnsAddresses?.doq,
            bootstrap = dto.dnsAddresses?.bootstrap.orEmpty()
        )
    )

    fun toDomain(dto: QueryLogItemDto): QueryLogEntry {
        val status = dto.filteringInfo?.filteringStatus
        return QueryLogEntry(
            domain = dto.domain,
            deviceId = dto.deviceId,
            timeMillis = dto.timeMillis,
            blocked = status?.contains("BLOCKED", ignoreCase = true) == true,
            status = status,
            source = dto.filteringInfo?.filteringType,
            filterId = dto.filteringInfo?.filterId,
            category = dto.filteringInfo?.categoryId ?: dto.categoryType,
            company = dto.companyId,
            country = dto.responseCountry,
            requestType = dto.requestType,
            filterRule = dto.filteringInfo?.filterRule,
            blockedServiceId = dto.filteringInfo?.blockedServiceId,
            filteringCategoryId = dto.filteringInfo?.categoryId,
            dnssec = dto.dnssec,
            dnsProto = dto.dnsProtoType,
            network = dto.network,
            asn = dto.asn
        )
    }

    fun toDomain(dto: DeviceQueriesStatsDto) = RankItem(
        label = dto.deviceId,
        queries = dto.value.queries,
        blocked = dto.value.blocked
    )

    fun toDomain(dto: CompanyQueriesStatsDto) = RankItem(
        label = dto.companyName,
        queries = dto.value.queries,
        blocked = dto.value.blocked
    )

    fun toDomain(dto: CategoryQueriesStatsDto) = RankItem(
        label = dto.categoryType ?: "UNKNOWN",
        queries = dto.queries
    )

    fun toDomain(dto: CountryQueriesStatsDto) = RankItem(
        label = dto.country,
        queries = dto.value.queries,
        blocked = dto.value.blocked
    )

    fun toDomain(dto: FilterListQueriesStatsDto) = RankItem(
        label = dto.filterId,
        queries = dto.blocked,
        blocked = dto.blocked
    )

    internal fun toDomain(dto: FilterListsSettingsDto?) = FilterListsSettings(
        enabled = dto?.enabled ?: false,
        filters = dto?.filterList.orEmpty().map { FilterItem(it.filterId, it.enabled) }
    )

    private fun toDomain(dto: UserRulesSettingsDto?) = UserRulesSettings(
        enabled = dto?.enabled ?: false,
        rules = dto?.rules.orEmpty(),
        rulesCount = dto?.rulesCount ?: 0
    )

    private fun toDomain(dto: AccessSettingsDto?) = AccessSettings(
        enabled = dto?.enabled ?: false,
        blockKnownScanners = dto?.blockKnownScanners ?: false,
        allowedClients = dto?.allowedClients.orEmpty(),
        blockedClients = dto?.blockedClients.orEmpty(),
        blockedDomainRules = dto?.blockedDomainRules.orEmpty()
    )

    private fun toDomain(dto: ParentalControlSettingsDto?) = ParentalSettings(
        enabled = dto?.enabled ?: false,
        blockAdult = dto?.blockAdult ?: false,
        enginesSafeSearch = dto?.enginesSafeSearch ?: false,
        youtubeSafeSearch = dto?.youtubeSafeSearch ?: false,
        blockedServices = dto?.blockedServices.orEmpty().map { BlockedService(it.id, it.enabled) },
        blockedCategories = dto?.blockedCategories?.map { BlockedCategory(it.id, it.enabled) },
        schedule = dto?.schedule?.days.orEmpty().map { toDomain(it) }
    )

    private fun toDomain(dto: ScheduleDayDto): ScheduleDay {
        val periods = dto.periods.mapNotNull { period ->
            val start = period.start ?: return@mapNotNull null
            val end = period.end ?: return@mapNotNull null
            SchedulePeriod(toDomain(start), toDomain(end))
        }
        return ScheduleDay(
            dayOfWeek = dto.dayOfWeek.orEmpty(),
            periods = periods
        )
    }

    private fun toDomain(dto: ScheduleTimeDto) = ScheduleTime(dto.hours, dto.minutes)

    // ---- domain -> dto (untuk patch nested) ---------------------------------

    fun toDto(settings: FilterListsSettings) = FilterListsSettingsDto(
        enabled = settings.enabled,
        filterList = settings.filters.map { FilterListItemDto(it.enabled, it.filterId) }
    )
}
