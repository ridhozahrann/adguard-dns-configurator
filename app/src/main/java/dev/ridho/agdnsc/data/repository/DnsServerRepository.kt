package dev.ridho.agdnsc.data.repository

import dev.ridho.agdnsc.core.cache.Cached
import dev.ridho.agdnsc.core.cache.SettingsCache
import dev.ridho.agdnsc.core.network.ApiClient
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.Endpoints
import dev.ridho.agdnsc.data.dto.DnsServerSettingsDto
import dev.ridho.agdnsc.data.mapper.Mappers
import dev.ridho.agdnsc.domain.model.ServerSettings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

class DnsServerRepository(
    private val api: ApiClient,
    private val cache: SettingsCache,
    private val json: Json
) {
    fun cachedSettings(serverId: String): Cached<ServerSettings>? =
        cache.read(serverId)?.let { Cached(Mappers.toDomain(it.value), it.fetchedAt) }

    suspend fun fetchSettings(serverId: String): ApiResult<ServerSettings> {
        return when (val result = api.getJson<DnsServerSettingsDto>(Endpoints.settings(serverId))) {
            is ApiResult.Success -> {
                cache.write(serverId, result.data)
                ApiResult.Success(Mappers.toDomain(result.data))
            }
            is ApiResult.Failure -> ApiResult.Failure(result.error)
        }
    }

    suspend fun patchSettings(serverId: String, patch: JsonObject): ApiResult<Unit> {
        if (patch.isEmpty()) return ApiResult.Success(Unit)
        return when (val result = api.put(Endpoints.settings(serverId), patch)) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Failure -> ApiResult.Failure(result.error)
        }
    }

    suspend fun rename(serverId: String, name: String): ApiResult<Unit> {
        val body = buildJsonObject { put("name", JsonPrimitive(name.trim())) }
        return when (val result = api.put(Endpoints.server(serverId), body)) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Failure -> ApiResult.Failure(result.error)
        }
    }

    suspend fun create(name: String): ApiResult<Unit> {
        val body = buildJsonObject { put("name", JsonPrimitive(name.trim())) }
        return when (val result = api.post(Endpoints.DNS_SERVERS_V1, body)) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Failure -> ApiResult.Failure(result.error)
        }
    }

    suspend fun delete(serverId: String): ApiResult<Unit> {
        return when (val result = api.delete(Endpoints.server(serverId))) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Failure -> ApiResult.Failure(result.error)
        }
    }
}
