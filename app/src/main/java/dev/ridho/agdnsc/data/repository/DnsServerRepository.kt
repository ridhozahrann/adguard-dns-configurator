package dev.ridho.agdnsc.data.repository

import dev.ridho.agdnsc.core.cache.Cached
import dev.ridho.agdnsc.core.cache.SettingsCache
import dev.ridho.agdnsc.core.network.ApiClient
import dev.ridho.agdnsc.core.network.ApiError
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.Endpoints
import dev.ridho.agdnsc.core.network.collectAllPages
import dev.ridho.agdnsc.core.network.map
import dev.ridho.agdnsc.data.dto.DnsServerDto
import dev.ridho.agdnsc.data.dto.DnsServerSettingsDto
import dev.ridho.agdnsc.data.dto.FilterListsResponseDto
import dev.ridho.agdnsc.data.dto.ParentalCategoryDto
import dev.ridho.agdnsc.data.dto.WebServiceDto
import dev.ridho.agdnsc.data.dto.PagedDto
import dev.ridho.agdnsc.data.mapper.DnsSettingsPatch
import dev.ridho.agdnsc.data.mapper.Mappers
import dev.ridho.agdnsc.domain.model.DnsServer
import dev.ridho.agdnsc.domain.model.FilterList
import dev.ridho.agdnsc.domain.model.WebService
import dev.ridho.agdnsc.domain.model.ServerSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

class DnsServerRepository(
    private val api: ApiClient,
    private val cache: SettingsCache,
    private val json: Json
) {

    /**
     * Bertambah setiap PUT settings berhasil. Layar yang menampilkan ringkasan
     * (Home) memakai ini agar tidak menampilkan data lama setelah setting diubah
     * dari tab atau layar lain.
     */
    private val _settingsRevision = MutableStateFlow(0L)
    val settingsRevision: StateFlow<Long> = _settingsRevision.asStateFlow()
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
            is ApiResult.Success -> {
                _settingsRevision.update { it + 1 }
                ApiResult.Success(Unit)
            }
            is ApiResult.Failure -> ApiResult.Failure(result.error)
        }
    }

    /**
     * Daftar server dengan paginasi cursor.
     * Coba v2 dulu; 404/410 (v1 dihapus Jan 2027) → fallback ke v1.
     */
    suspend fun listServers(limit: Int = 100): ApiResult<List<DnsServer>> {
        val v2 = collectServers(Endpoints.DNS_SERVERS_V2, limit)
        if (v2 is ApiResult.Success) return v2

        val error = (v2 as ApiResult.Failure).error
        val fallback = error is ApiError.Http && (error.status == 404 || error.status == 410)
        if (!fallback) return v2

        return collectServers(Endpoints.DNS_SERVERS_V1, limit)
    }

    private suspend fun collectServers(path: String, limit: Int): ApiResult<List<DnsServer>> =
        collectAllPages { cursor ->
            val query = buildMap {
                put("limit", limit.toString())
                if (!cursor.isNullOrBlank()) put("page_cursor", cursor)
            }
            api.getJson<PagedDto<DnsServerDto>>(path, query)
                .map { page ->
                    page.items.map { Mappers.toDomain(it) } to page.navigation?.next?.pageCursor
                }
        }

    /** Katalog filter akun. Endpoint v2 tidak memakai paginasi. */
    suspend fun listFilterLists(): ApiResult<List<FilterList>> =
        api.getJson<FilterListsResponseDto>(Endpoints.FILTER_LISTS)
            .map { response -> response.items.map { Mappers.toDomain(it) } }

    /** Katalog layanan web untuk parental control. Endpoint mengembalikan array langsung. */
    suspend fun listWebServices(): ApiResult<List<WebService>> =
        api.getJson<List<WebServiceDto>>(Endpoints.WEB_SERVICES)
            .map { items -> items.map { Mappers.toDomain(it) } }

    /**
     * Katalog kategori parental. API hanya mengirim id; label diterjemahkan di UI.
     * Status kategori per server dibaca dari settings (bisa null, lihat DTO).
     */
    suspend fun listParentalCategories(): ApiResult<List<String>> =
        api.getJson<List<ParentalCategoryDto>>(Endpoints.PARENTAL_CATEGORIES)
            .map { items -> items.map { it.id }.filter { it.isNotBlank() } }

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

    /** Salin pengaturan lengkap dari satu server ke server lain. */
    suspend fun copySettings(fromId: String, toId: String): ApiResult<Unit> {
        val source = api.getJson<DnsServerSettingsDto>(Endpoints.settings(fromId))
        return when (source) {
            is ApiResult.Success -> when (val result = api.put(
                Endpoints.settings(toId),
                json.encodeToJsonElement(DnsServerSettingsDto.serializer(), source.data)
            )) {
                is ApiResult.Success -> ApiResult.Success(Unit)
                is ApiResult.Failure -> ApiResult.Failure(result.error)
            }
            is ApiResult.Failure -> source
        }
    }

    suspend fun delete(serverId: String): ApiResult<Unit> {
        return when (val result = api.delete(Endpoints.server(serverId))) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Failure -> ApiResult.Failure(result.error)
        }
    }

    // ---- User rules ---------------------------------------------------------

    /** Baca aturan terbaru dari server, ubah, lalu kirim ulang seluruh array. */
    suspend fun updateUserRules(
        serverId: String,
        transform: (List<String>) -> List<String>
    ): ApiResult<List<String>> {
        val settings = when (val result = fetchSettings(serverId)) {
            is ApiResult.Success -> result.data
            is ApiResult.Failure -> return ApiResult.Failure(result.error)
        }
        val current = settings.userRules.rules
        val next = transform(current)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        if (next == current) return ApiResult.Success(current)

        val patch = DnsSettingsPatch()
            .nestedStrings("user_rules_settings", "rules", next)
            .build()
        return when (val result = patchSettings(serverId, patch)) {
            is ApiResult.Success -> ApiResult.Success(next)
            is ApiResult.Failure -> ApiResult.Failure(result.error)
        }
    }

    suspend fun addUserRule(serverId: String, rule: String): ApiResult<List<String>> {
        val clean = rule.trim()
        if (clean.isEmpty()) return ApiResult.Success(emptyList())
        return updateUserRules(serverId) { rules ->
            if (rules.any { it.equals(clean, ignoreCase = true) }) rules else rules + clean
        }
    }

    suspend fun removeUserRule(serverId: String, rule: String): ApiResult<List<String>> =
        updateUserRules(serverId) { rules -> rules.filterNot { it == rule } }

    suspend fun replaceUserRules(serverId: String, rules: List<String>): ApiResult<List<String>> =
        updateUserRules(serverId) { rules }
}
