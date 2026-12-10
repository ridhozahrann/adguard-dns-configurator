package dev.ridho.agdnsc.data.repository

import dev.ridho.agdnsc.core.cache.SettingsCache
import dev.ridho.agdnsc.core.network.ApiClient
import dev.ridho.agdnsc.core.network.ApiError
import dev.ridho.agdnsc.core.network.ApiResult
import dev.ridho.agdnsc.core.network.AuthState
import dev.ridho.agdnsc.core.network.Endpoints
import dev.ridho.agdnsc.core.network.ErrorMapper
import dev.ridho.agdnsc.core.prefs.SessionPrefs
import dev.ridho.agdnsc.core.security.ApiKeyVault
import dev.ridho.agdnsc.data.dto.AccessibleAccountDto
import dev.ridho.agdnsc.data.dto.AccountLimitsDto
import dev.ridho.agdnsc.data.dto.DnsServerDto
import dev.ridho.agdnsc.data.dto.LicenseInfoDto
import dev.ridho.agdnsc.data.dto.UserInfoDto
import dev.ridho.agdnsc.data.mapper.Mappers
import dev.ridho.agdnsc.domain.model.AccessLevel
import dev.ridho.agdnsc.domain.model.AccountLimits
import dev.ridho.agdnsc.domain.model.DnsServer
import dev.ridho.agdnsc.domain.model.LicenseInfo
import dev.ridho.agdnsc.domain.model.SessionData
import dev.ridho.agdnsc.domain.model.SessionState
import dev.ridho.agdnsc.domain.model.SessionStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

@Serializable
private data class CachedSessionDto(
    val email: String? = null,
    val accountId: Long = 0,
    val accessLevel: String? = null,
    val license: LicenseInfoDto? = null,
    val limits: AccountLimitsDto? = null
)

class SessionRepository(
    private val api: ApiClient,
    private val vault: ApiKeyVault,
    private val prefs: SessionPrefs,
    private val authState: AuthState,
    private val settingsCache: SettingsCache,
    private val serverRepository: DnsServerRepository,
    private val json: Json,
    /** Peta ApiError ke pesan siap tampil. AppContainer memakai resource berbahasa perangkat. */
    private val messages: (ApiError) -> String = { "Request failed." }
) {
    private val _state = MutableStateFlow(SessionState(SessionStatus.LOADING))
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val _servers = MutableStateFlow<List<DnsServer>>(emptyList())
    val servers: StateFlow<List<DnsServer>> = _servers.asStateFlow()

    private val _activeServerId = MutableStateFlow<String?>(null)
    val activeServerId: StateFlow<String?> = _activeServerId.asStateFlow()

    private val mutex = Mutex()

    suspend fun bootstrap() = mutex.withLock {
        val key = vault.get()
        if (key.isNullOrBlank()) {
            _state.value = SessionState(SessionStatus.SIGNED_OUT)
            return@withLock
        }
        authState.apiKey = key
        authState.accountId = prefs.accountId

        when (val result = fetchSession()) {
            is ApiResult.Success -> applyLoaded(result.data)
            is ApiResult.Failure -> {
                if (ErrorMapper.isUnauthorized(result.error)) {
                    hardSignOut()
                } else if (!restoreFromCache()) {
                    _state.value = SessionState(
                        SessionStatus.SIGNED_OUT,
                        error = messages(result.error)
                    )
                }
            }
        }
    }

    suspend fun signIn(apiKey: String): ApiResult<Unit> = mutex.withLock {
        val key = apiKey.trim()
        if (key.isEmpty()) {
            return@withLock ApiResult.Failure(
                ApiError.Http(400, "FIELD_REQUIRED", "API key wajib diisi.")
            )
        }

        authState.apiKey = key
        authState.accountId = null

        when (val result = fetchSession()) {
            is ApiResult.Success -> {
                vault.put(key)
                applyLoaded(result.data)
                ApiResult.Success(Unit)
            }
            is ApiResult.Failure -> {
                authState.clear()
                ApiResult.Failure(result.error)
            }
        }
    }

    suspend fun refresh() = mutex.withLock {
        if (_state.value.status != SessionStatus.SIGNED_IN) return@withLock
        when (val result = fetchSession()) {
            is ApiResult.Success -> applyLoaded(result.data)
            is ApiResult.Failure -> {
                if (ErrorMapper.isUnauthorized(result.error)) {
                    hardSignOut()
                } else {
                    val current = _state.value.data
                    if (current != null) {
                        _state.value = SessionState(
                            SessionStatus.SIGNED_IN,
                            current.copy(offline = true),
                            error = messages(result.error)
                        )
                    }
                }
            }
        }
    }

    suspend fun selectServer(serverId: String) {
        val exists = _servers.value.any { it.id == serverId }
        if (!exists) return
        _activeServerId.value = serverId
        prefs.serverId = serverId
    }

    // ---- Server CRUD ---------------------------------------------------------

    suspend fun renameServer(serverId: String, name: String): ApiResult<Unit> {
        val clean = name.trim()
        if (clean.isEmpty()) {
            return ApiResult.Failure(
                ApiError.Http(400, "FIELD_REQUIRED", "Server name is required.")
            )
        }
        val body = buildJsonObject { put("name", JsonPrimitive(clean)) }
        return when (val result = api.put(Endpoints.server(serverId), body)) {
            is ApiResult.Success -> {
                refreshQuietly()
                ApiResult.Success(Unit)
            }
            is ApiResult.Failure -> ApiResult.Failure(result.error)
        }
    }

    suspend fun createServer(name: String): ApiResult<Unit> {
        val clean = name.trim()
        if (clean.isEmpty()) {
            return ApiResult.Failure(
                ApiError.Http(400, "FIELD_REQUIRED", "Server name is required.")
            )
        }
        val body = buildJsonObject { put("name", JsonPrimitive(clean)) }
        return when (val result = api.post(Endpoints.DNS_SERVERS_V1, body)) {
            is ApiResult.Success -> {
                refreshQuietly()
                ApiResult.Success(Unit)
            }
            is ApiResult.Failure -> ApiResult.Failure(result.error)
        }
    }

    suspend fun deleteServer(serverId: String): ApiResult<Unit> {
        return when (val result = api.delete(Endpoints.server(serverId))) {
            is ApiResult.Success -> {
                refreshQuietly()
                ApiResult.Success(Unit)
            }
            is ApiResult.Failure -> ApiResult.Failure(result.error)
        }
    }

    suspend fun duplicateServer(serverId: String): ApiResult<Unit> {
        val source = _servers.value.firstOrNull { it.id == serverId }
            ?: return ApiResult.Failure(
                ApiError.Http(404, "SERVER_NOT_FOUND", "Server not found.")
            )

        val beforeIds = _servers.value.map { it.id }.toSet()
        val name = "${source.name} copy"

        when (val created = createServer(name)) {
            is ApiResult.Success -> Unit
            is ApiResult.Failure -> return ApiResult.Failure(created.error)
        }

        val newId = _servers.value.firstOrNull { it.id !in beforeIds }?.id
            ?: return ApiResult.Failure(
                ApiError.Http(500, "CREATE_FAILED", "New server not found.")
            )

        return when (val copied = serverRepository.copySettings(serverId, newId)) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Failure -> ApiResult.Failure(copied.error)
        }
    }

    /** Muat ulang daftar server + limits setelah mutasi, tanpa melempar error ke UI. */
    private suspend fun refreshQuietly() {
        val result = serverRepository.listServers()
        if (result !is ApiResult.Success) return

        _servers.value = result.data
        val active = _activeServerId.value
        if (result.data.any { it.id == active }) return

        val next = result.data.firstOrNull { it.isDefault }?.id
            ?: result.data.firstOrNull()?.id
        _activeServerId.value = next
        prefs.serverId = next
    }

    suspend fun switchAccount(accountId: Long): ApiResult<Unit> = mutex.withLock {
        prefs.accountId = accountId
        authState.accountId = accountId
        when (val result = fetchSession()) {
            is ApiResult.Success -> {
                applyLoaded(result.data)
                ApiResult.Success(Unit)
            }
            is ApiResult.Failure -> ApiResult.Failure(result.error)
        }
    }

    suspend fun signOut() = mutex.withLock { hardSignOut() }

    private suspend fun hardSignOut() {
        vault.clear()
        prefs.clearSession()
        settingsCache.clear()
        authState.clear()
        _servers.value = emptyList()
        _activeServerId.value = null
        _state.value = SessionState(SessionStatus.SIGNED_OUT)
    }

    // ---- Loading -------------------------------------------------------------

    private data class Loaded(
        val data: SessionData,
        val servers: List<DnsServer>
    )

    private suspend fun fetchSession(): ApiResult<Loaded> {
        authState.accountId = null

        val user = when (val result = api.getJson<UserInfoDto>(Endpoints.USER)) {
            is ApiResult.Success -> result.data
            is ApiResult.Failure -> return ApiResult.Failure(result.error)
        }

        val accounts = when (val result = api.getJson<List<AccessibleAccountDto>>(Endpoints.ACCOUNTS)) {
            is ApiResult.Success -> result.data
            is ApiResult.Failure -> return ApiResult.Failure(result.error)
        }
        if (accounts.isEmpty()) {
            return ApiResult.Failure(ApiError.Http(500, "UNKNOWN", "No accessible account."))
        }

        val preferred = prefs.accountId?.let { id -> accounts.firstOrNull { it.accountId == id } }
        val active = preferred
            ?: accounts.firstOrNull { AccessLevel.from(it.accessLevel) == AccessLevel.OWNER }
            ?: accounts.first()

        authState.accountId = active.accountId

        val license = when (val result = api.getJson<LicenseInfoDto>(Endpoints.LICENSE)) {
            is ApiResult.Success -> result.data
            is ApiResult.Failure -> return ApiResult.Failure(result.error)
        }

        val limits = when (val result = api.getJson<AccountLimitsDto>(Endpoints.LIMITS)) {
            is ApiResult.Success -> result.data
            is ApiResult.Failure -> return ApiResult.Failure(result.error)
        }

        val servers = when (val result = loadServers()) {
            is ApiResult.Success -> result.data
            is ApiResult.Failure -> return ApiResult.Failure(result.error)
        }

        val data = SessionData(
            email = user.email ?: active.ownerEmail,
            accounts = accounts.map { Mappers.toDomain(it) },
            activeAccountId = active.accountId,
            accessLevel = AccessLevel.from(active.accessLevel),
            license = Mappers.toDomain(license),
            limits = Mappers.toDomain(limits)
        )
        return ApiResult.Success(Loaded(data, servers))
    }

    private suspend fun loadServers(): ApiResult<List<DnsServer>> = serverRepository.listServers()

    private fun applyLoaded(loaded: Loaded) {
        _servers.value = loaded.servers

        val stored = prefs.serverId
        val activeId = stored?.takeIf { id -> loaded.servers.any { it.id == id } }
            ?: loaded.servers.firstOrNull { it.isDefault }?.id
            ?: loaded.servers.firstOrNull()?.id

        _activeServerId.value = activeId
        prefs.serverId = activeId
        prefs.accountId = loaded.data.activeAccountId
        prefs.lastSyncAt = System.currentTimeMillis()
        _state.value = SessionState(SessionStatus.SIGNED_IN, loaded.data)

        // cache untuk mode offline
        runCatching {
            val sessionDto = CachedSessionDto(
                email = loaded.data.email,
                accountId = loaded.data.activeAccountId,
                accessLevel = loaded.data.accessLevel.name,
                license = LicenseInfoDto(
                    licenseType = loaded.data.license.type.name,
                    status = loaded.data.license.status,
                    expirationDate = loaded.data.license.expirationDate
                ),
                limits = toDto(loaded.data.limits)
            )
            prefs.cachedSessionJson = json.encodeToString(CachedSessionDto.serializer(), sessionDto)
            prefs.cachedServersJson = json.encodeToString(
                ListSerializer(DnsServerDto.serializer()),
                loaded.servers.map { DnsServerDto(it.id, it.name, it.isDefault, it.devicesCount) }
            )
        }
    }

    private fun restoreFromCache(): Boolean {
        val sessionJson = prefs.cachedSessionJson ?: return false
        val serversJson = prefs.cachedServersJson ?: return false
        return runCatching {
            val cached = json.decodeFromString(CachedSessionDto.serializer(), sessionJson)
            val servers = json.decodeFromString(
                ListSerializer(DnsServerDto.serializer()),
                serversJson
            ).map { Mappers.toDomain(it) }

            val data = SessionData(
                email = cached.email,
                accounts = listOf(
                    dev.ridho.agdnsc.domain.model.Account(
                        id = cached.accountId,
                        accessLevel = AccessLevel.from(cached.accessLevel),
                        ownerEmail = cached.email,
                        organizationName = null
                    )
                ),
                activeAccountId = cached.accountId,
                accessLevel = AccessLevel.from(cached.accessLevel),
                license = cached.license?.let { Mappers.toDomain(it) }
                    ?: LicenseInfo(dev.ridho.agdnsc.domain.model.LicenseType.UNKNOWN, null, null),
                limits = cached.limits?.let { Mappers.toDomain(it) } ?: AccountLimits(),
                offline = true
            )

            _servers.value = servers
            val activeId = prefs.serverId?.takeIf { id -> servers.any { it.id == id } }
                ?: servers.firstOrNull { it.isDefault }?.id
                ?: servers.firstOrNull()?.id
            _activeServerId.value = activeId
            _state.value = SessionState(SessionStatus.SIGNED_IN, data)
            true
        }.getOrDefault(false)
    }

    private fun toDto(limits: AccountLimits) = AccountLimitsDto(
        requests = dev.ridho.agdnsc.data.dto.LimitDto(limits.requests.limit, limits.requests.used),
        devices = dev.ridho.agdnsc.data.dto.LimitDto(limits.devices.limit, limits.devices.used),
        dnsServers = dev.ridho.agdnsc.data.dto.LimitDto(limits.dnsServers.limit, limits.dnsServers.used),
        userRules = dev.ridho.agdnsc.data.dto.LimitDto(limits.userRules.limit, limits.userRules.used),
        accessRules = dev.ridho.agdnsc.data.dto.LimitDto(limits.accessRules.limit, limits.accessRules.used),
        dedicatedIpv4 = dev.ridho.agdnsc.data.dto.LimitDto(limits.dedicatedIpv4.limit, limits.dedicatedIpv4.used)
    )
}
