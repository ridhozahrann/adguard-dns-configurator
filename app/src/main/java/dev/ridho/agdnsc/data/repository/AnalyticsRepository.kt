package dev.ridho.agdnsc.data.repository

import dev.ridho.agdnsc.core.network.ApiClient
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.Endpoints
import dev.ridho.agdnsc.core.network.RawResponse
import dev.ridho.agdnsc.core.network.collectAllPages
import dev.ridho.agdnsc.core.network.map
import dev.ridho.agdnsc.data.dto.CategoryQueriesStatsListDto
import dev.ridho.agdnsc.data.dto.CompanyQueriesStatsListDto
import dev.ridho.agdnsc.data.dto.CountryQueriesStatsListDto
import dev.ridho.agdnsc.data.dto.DedicatedIpsDto
import dev.ridho.agdnsc.data.dto.DeviceDto
import dev.ridho.agdnsc.data.dto.DeviceQueriesStatsListDto
import dev.ridho.agdnsc.data.dto.DomainQueriesStatsListDto
import dev.ridho.agdnsc.data.dto.FilterListQueriesStatsListDto
import dev.ridho.agdnsc.data.dto.PagedDto
import dev.ridho.agdnsc.data.dto.QueryLogResponseDto
import dev.ridho.agdnsc.data.dto.TimeQueriesStatsListDto
import dev.ridho.agdnsc.data.mapper.Mappers
import dev.ridho.agdnsc.domain.model.Device
import dev.ridho.agdnsc.domain.model.DomainStat
import dev.ridho.agdnsc.domain.model.QueryLogEntry
import dev.ridho.agdnsc.domain.model.QueryLogPage
import dev.ridho.agdnsc.domain.model.RankItem
import dev.ridho.agdnsc.domain.model.StatsBucket
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/** Statistik, query log, dan devices. */
class AnalyticsRepository(private val api: ApiClient) {

    // ---- Statistics ---------------------------------------------------------

    suspend fun statsTime(timespan: String, serverId: String?): ApiResult<List<StatsBucket>> =
        api.getJson<TimeQueriesStatsListDto>(Endpoints.STATS_TIME, query(timespan, serverId))
            .map { response -> response.stats.sortedBy { it.timeMillis }.map { Mappers.toDomain(it) } }

    suspend fun statsDomains(
        timespan: String,
        serverId: String?,
        limit: Int = 10
    ): ApiResult<List<DomainStat>> =
        api.getJson<DomainQueriesStatsListDto>(
            Endpoints.STATS_DOMAINS,
            query(timespan, serverId) + ("limit" to limit.toString())
        ).map { response -> response.stats.map { Mappers.toDomain(it) } }

    suspend fun statsDevices(timespan: String, serverId: String?, limit: Int = 10): ApiResult<List<RankItem>> =
        api.getJson<DeviceQueriesStatsListDto>(
            Endpoints.STATS_DEVICES,
            query(timespan, serverId) + ("limit" to limit.toString())
        ).map { response ->
            response.stats.map { Mappers.toDomain(it) }.sortedByDescending { it.queries }.take(limit)
        }

    suspend fun statsCompanies(timespan: String, serverId: String?, limit: Int = 10): ApiResult<List<RankItem>> =
        api.getJson<CompanyQueriesStatsListDto>(
            Endpoints.STATS_COMPANIES,
            query(timespan, serverId) + ("limit" to limit.toString())
        ).map { response ->
            response.stats.map { Mappers.toDomain(it) }.sortedByDescending { it.queries }.take(limit)
        }

    suspend fun statsCategories(timespan: String, serverId: String?, limit: Int = 10): ApiResult<List<RankItem>> =
        api.getJson<CategoryQueriesStatsListDto>(Endpoints.STATS_CATEGORIES, query(timespan, serverId))
            .map { response ->
                response.stats.map { Mappers.toDomain(it) }
                    .sortedByDescending { it.queries }
                    .take(limit)
            }

    suspend fun statsCountries(timespan: String, serverId: String?, limit: Int = 10): ApiResult<List<RankItem>> =
        api.getJson<CountryQueriesStatsListDto>(Endpoints.STATS_COUNTRIES, query(timespan, serverId))
            .map { response ->
                response.stats.map { Mappers.toDomain(it) }
                    .sortedByDescending { it.queries }
                    .take(limit)
            }

    suspend fun statsFilterLists(
        timespan: String,
        serverId: String?,
        limit: Int = 10
    ): ApiResult<List<RankItem>> =
        api.getJson<FilterListQueriesStatsListDto>(Endpoints.STATS_FILTER_LISTS, query(timespan, serverId))
            .map { response ->
                response.stats.map { Mappers.toDomain(it) }
                    .sortedByDescending { it.blocked }
                    .take(limit)
            }

    // ---- Query log ----------------------------------------------------------

    /**
     * Satu halaman query log. Filter yang sama harus dikirim ulang pada setiap halaman;
     * cursor diambil dari daftar `pages` (halaman setelah halaman aktif).
     */
    suspend fun queryLog(
        serverId: String?,
        search: String?,
        timespan: String = "LAST_HOUR_24",
        statuses: List<String> = emptyList(),
        devices: List<String> = emptyList(),
        countries: List<String> = emptyList(),
        companies: List<String> = emptyList(),
        categories: List<String> = emptyList(),
        limit: Int = 100,
        cursor: String? = null
    ): ApiResult<QueryLogPage> {
        val params = buildMap {
            put("limit", limit.toString())
            put("timespan", timespan)
            if (!serverId.isNullOrBlank()) put("dns_servers", serverId)
            if (!search.isNullOrBlank()) put("search", search.trim())
            if (!cursor.isNullOrBlank()) put("cursor", cursor)
        }
        val arrays = buildMap {
            if (statuses.isNotEmpty()) put("statuses", statuses)
            if (devices.isNotEmpty()) put("devices", devices)
            if (countries.isNotEmpty()) put("countries", countries)
            if (companies.isNotEmpty()) put("companies", companies)
            if (categories.isNotEmpty()) put("categories", categories)
        }
        return api.getJson<QueryLogResponseDto>(Endpoints.QUERY_LOG, params, arrays).map { response ->
            val currentPage = response.pages.firstOrNull { it.current }?.pageNumber
            val next = response.pages
                .filter { !it.current && (currentPage == null || it.pageNumber > currentPage) }
                .minByOrNull { it.pageNumber }
            QueryLogPage(
                entries = response.items.map { Mappers.toDomain(it) },
                nextCursor = next?.pageCursor?.takeIf { it.isNotBlank() }
            )
        }
    }

    suspend fun clearQueryLog(): ApiResult<Unit> =
        when (val result = api.delete(Endpoints.QUERY_LOG)) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Failure -> ApiResult.Failure(result.error)
        }

    // ---- Devices ------------------------------------------------------------

    /** Device milik satu server, paginasi cursor v2. */
    suspend fun devices(serverId: String?, limit: Int = 100): ApiResult<List<Device>> =
        collectAllPages { cursor ->
            val params = buildMap {
                put("limit", limit.toString())
                if (!serverId.isNullOrBlank()) put("dns_servers", serverId)
                if (!cursor.isNullOrBlank()) put("cursor", cursor)
            }
            api.getJson<PagedDto<DeviceDto>>(Endpoints.DEVICES_V2, params)
                .map { page -> page.items.map { Mappers.toDomain(it) } to page.navigation?.next?.pageCursor }
        }

    suspend fun device(deviceId: String): ApiResult<Device> =
        api.getJson<DeviceDto>(Endpoints.device(deviceId)).map { Mappers.toDomain(it) }

    suspend fun createDevice(
        name: String,
        type: String,
        serverId: String
    ): ApiResult<Device> {
        val body = buildJsonObject {
            put("name", JsonPrimitive(name.trim()))
            put("device_type", JsonPrimitive(type))
            put("dns_server_id", JsonPrimitive(serverId))
        }
        return api.post(Endpoints.DEVICES_V1, body).bodyAsDevice()
    }

    suspend fun updateDevice(
        deviceId: String,
        name: String? = null,
        type: String? = null,
        serverId: String? = null
    ): ApiResult<Unit> {
        val body = buildJsonObject {
            if (name != null) put("name", JsonPrimitive(name.trim()))
            if (type != null) put("device_type", JsonPrimitive(type))
            if (serverId != null) put("dns_server_id", JsonPrimitive(serverId))
        }
        return api.put(Endpoints.device(deviceId), body).asUnit()
    }

    suspend fun deleteDevice(deviceId: String): ApiResult<Unit> =
        api.delete(Endpoints.device(deviceId)).asUnit()

    suspend fun setDeviceProtection(deviceId: String, enabled: Boolean): ApiResult<Unit> {
        val body = buildJsonObject { put("protection_enabled", JsonPrimitive(enabled)) }
        return api.put(Endpoints.deviceSettings(deviceId), body).asUnit()
    }

    suspend fun setDetectDohAuthOnly(deviceId: String, enabled: Boolean): ApiResult<Unit> {
        val body = buildJsonObject { put("detect_doh_auth_only", JsonPrimitive(enabled)) }
        return api.put(Endpoints.deviceSettings(deviceId), body).asUnit()
    }

    suspend fun enableDohAuth(deviceId: String): ApiResult<Unit> =
        api.post(Endpoints.deviceDohPassword(deviceId)).asUnit()

    suspend fun disableDohAuth(deviceId: String): ApiResult<Unit> =
        api.delete(Endpoints.deviceDohPassword(deviceId)).asUnit()

    suspend fun resetDohPassword(deviceId: String): ApiResult<Unit> =
        api.put(Endpoints.deviceDohPasswordReset(deviceId), buildJsonObject {}).asUnit()

    suspend fun dedicatedAddresses(deviceId: String): ApiResult<Pair<List<String>, List<String>>> =
        api.getJson<DedicatedIpsDto>(Endpoints.deviceDedicated(deviceId))
            .map { it.ipv4 to it.ipv6 }

    suspend fun linkDedicatedIpv4(deviceId: String, ip: String): ApiResult<Unit> {
        val body = buildJsonObject { put("ip", JsonPrimitive(ip.trim())) }
        return api.post(Endpoints.deviceDedicatedIpv4(deviceId), body).asUnit()
    }

    suspend fun unlinkDedicatedIpv4(deviceId: String, ip: String): ApiResult<Unit> =
        api.delete(Endpoints.deviceDedicatedIpv4(deviceId), mapOf("ip" to ip)).asUnit()

    /** Profil .mobileconfig (teks XML) untuk iOS. */
    suspend fun mobileConfig(deviceId: String, doh: Boolean): ApiResult<String> {
        val path = if (doh) Endpoints.deviceDohMobileConfig(deviceId)
        else Endpoints.deviceDotMobileConfig(deviceId)
        return when (val result = api.get(path)) {
            is ApiResult.Success -> ApiResult.Success(result.data.body)
            is ApiResult.Failure -> ApiResult.Failure(result.error)
        }
    }

    // ---- Helpers ------------------------------------------------------------

    private fun query(timespan: String, serverId: String?): Map<String, String> = buildMap {
        put("timespan", timespan)
        if (!serverId.isNullOrBlank()) put("dns_servers", serverId)
    }

    private fun ApiResult<RawResponse>.asUnit(): ApiResult<Unit> =
        when (this) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Failure -> ApiResult.Failure(error)
        }

    private fun ApiResult<RawResponse>.bodyAsDevice(): ApiResult<Device> {
        val raw = when (this) {
            is ApiResult.Success -> data
            is ApiResult.Failure -> return ApiResult.Failure(error)
        }
        return api.decodeBody<DeviceDto>(raw.body).map { Mappers.toDomain(it) }
    }
}
