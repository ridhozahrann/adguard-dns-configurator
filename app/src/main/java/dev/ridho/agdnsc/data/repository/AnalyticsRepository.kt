package dev.ridho.agdnsc.data.repository

import dev.ridho.agdnsc.core.network.ApiClient
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.Endpoints
import dev.ridho.agdnsc.core.network.collectAllPages
import dev.ridho.agdnsc.core.network.map
import dev.ridho.agdnsc.data.dto.DeviceDto
import dev.ridho.agdnsc.data.dto.DomainQueriesStatsListDto
import dev.ridho.agdnsc.data.dto.PagedDto
import dev.ridho.agdnsc.data.dto.QueryLogResponseDto
import dev.ridho.agdnsc.data.dto.TimeQueriesStatsListDto
import dev.ridho.agdnsc.data.mapper.Mappers
import dev.ridho.agdnsc.domain.model.Device
import dev.ridho.agdnsc.domain.model.DomainStat
import dev.ridho.agdnsc.domain.model.QueryLogEntry
import dev.ridho.agdnsc.domain.model.StatsBucket
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/** Statistik, query log, dan devices. Semua read-only kecuali proteksi device. */
class AnalyticsRepository(private val api: ApiClient) {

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

    suspend fun queryLog(
        serverId: String?,
        search: String?,
        limit: Int = 100
    ): ApiResult<List<QueryLogEntry>> {
        val params = buildMap {
            put("limit", limit.toString())
            if (!serverId.isNullOrBlank()) put("dns_servers", serverId)
            if (!search.isNullOrBlank()) put("search", search.trim())
        }
        return api.getJson<QueryLogResponseDto>(Endpoints.QUERY_LOG, params)
            .map { response -> response.items.map { Mappers.toDomain(it) } }
    }

    suspend fun clearQueryLog(): ApiResult<Unit> =
        when (val result = api.delete(Endpoints.QUERY_LOG)) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Failure -> ApiResult.Failure(result.error)
        }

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

    suspend fun setDeviceProtection(deviceId: String, enabled: Boolean): ApiResult<Unit> {
        val body = buildJsonObject { put("protection_enabled", JsonPrimitive(enabled)) }
        return when (val result = api.put(Endpoints.deviceSettings(deviceId), body)) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Failure -> ApiResult.Failure(result.error)
        }
    }

    private fun query(timespan: String, serverId: String?): Map<String, String> = buildMap {
        put("timespan", timespan)
        if (!serverId.isNullOrBlank()) put("dns_servers", serverId)
    }
}
