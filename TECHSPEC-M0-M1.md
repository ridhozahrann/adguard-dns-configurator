# TECH SPEC — AdGuard DNS Configurator (M0–M1)

**Version:** 1.0
**Status:** Ready to execute
**Prerequisite:** PRD `PRD-AdGuard-DNS-Configurator.md`
**Target milestone:** M0 (Foundation) + M1 (Read & Toggle)
**Reference API:** `https://api.adguard-dns.io/oapi` — spec `v1.17.4`

---

## 0. Document scope

M0–M1 must produce an app that is **usable daily to view and change settings**:

| In M1 | Not in M1 (M2+) |
| :--- | :--- |
| Onboarding + API key (Keystore) | Devices CRUD & DoH auth |
| Multi-account + server switcher | Filter list browser |
| Home (protection, limits, license, health score, connection check) | User rules editor |
| All server setting toggles (advanced) with optimistic update + rollback | Parental services & schedule |
| Read-only mode for VIEWER | Query log & stats |
| Cache + offline read-only + error mapping | Preset, backup/restore |

**Definition of Done M1:** the user can log in, pick a server, turn protection on/off, and change
every settings field, with accurate rollback on failure, plus the health score and connection check.

---

## 1. Technical decisions (summary)

| Topic | Decision | Reason |
| :--- | :--- | :--- |
| Module | **Single module `:app`**, package-per-feature | Fast build, small APK |
| DI | **Manual `AppContainer`** (constructor injection) | Avoid Hilt early; easy to replace later |
| Serialization | `kotlinx.serialization` + `ignoreUnknownKeys` | Defensive parsing |
| Enums in DTOs | **`String?` + mapper to a domain enum** | New enum values from the API cannot crash |
| Partial update | **`JsonObject` builder** (not a nullable data class) | Send only changed fields |
| Nested object update | **Only changed subfields** | Verified: nested updates are a merge (§18) |
| Concurrency | `Mutex` per server + per-field debounce | Prevent interleaved PUTs |
| Cache | DataStore (prefs) + a JSON file per server | Room is not needed until the query log |
| Error | `ApiResult<T>` sealed, structured `ApiError` | One error path to the UI |
| Auth | `Authorization: ApiKey {key}` | No B2B approval needed |
| Chart | Not relevant in M1 | — |

**Toolchain versions (pin at init, do not invent new ones):**
JDK 17 · Kotlin 2.x stable · latest stable Compose BOM · `compileSdk/targetSdk 36` · `minSdk 26` ·
OkHttp 4.12+ · kotlinx-serialization 1.7+ · AndroidX DataStore 1.1+ · Lifecycle 2.8+.

---

## 2. Project structure

```
app/src/main/java/dev/ridho/agdnsc/
├── App.kt
├── MainActivity.kt
├── di/AppContainer.kt
├── core/
│   ├── network/
│   │   ├── ApiClient.kt              # OkHttp + Json + request helpers
│   │   ├── AuthInterceptor.kt        # Authorization header
│   │   ├── AccountInterceptor.kt     # X-Account-Id
│   │   ├── LocaleInterceptor.kt      # Accept-Language
│   │   ├── ApiResult.kt              # Success/Failure
│   │   ├── ApiError.kt               # Http/Network/Parse + error_code
│   │   ├── ErrorMapper.kt            # error_code/HTTP → UI action
│   │   ├── Paging.kt                 # cursor loop helper
│   │   ├── RetryPolicy.kt            # backoff, Retry-After
│   │   └── Endpoints.kt              # path constants
│   ├── security/KeyStoreVault.kt
│   ├── prefs/AppPreferences.kt
│   ├── cache/SettingsCache.kt
│   ├── catalog/SettingsCatalog.kt    # assets/settings_catalog.json
│   └── util/ResultExt.kt
├── domain/model/                     # Session, Account, DnsServer, Settings..., HealthReport
│   ├── Session.kt
│   ├── Account.kt
│   ├── DnsServer.kt
│   ├── ServerSettings.kt
│   ├── Health.kt
│   └── ConnectionStatus.kt
├── data/
│   ├── dto/                          # *Dto.kt
│   ├── mapper/                       # DtoMappers.kt, PatchBuilder.kt
│   └── repository/
│       ├── AuthRepository.kt
│       ├── AccountRepository.kt
│       ├── DnsServerRepository.kt
│       └── SettingsRepository.kt
├── feature/
│   ├── onboarding/ OnboardingScreen.kt, OnboardingViewModel.kt
│   ├── shell/      AppShell.kt, ServerSwitcher.kt, SessionBanner.kt
│   ├── home/       HomeScreen.kt, HomeViewModel.kt, HealthAudit.kt, ConnectionProbe.kt
│   └── settings/   SettingsScreen.kt, SettingsViewModel.kt, SettingsItem.kt
└── ui/
    ├── theme/      Color.kt, Type.kt, Theme.kt
    └── components/ SectionCard.kt, ToggleRow.kt, ErrorBanner.kt, Loading.kt, PlanBadge.kt
```

`assets/`:
```
settings_catalog.json     # display metadata for each field
```

---

## 3. Network layer

### 3.1 Configuration

```kotlin
const val BASE_URL = "https://api.adguard-dns.io/oapi/"

val json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true   // unknown enum/null → default, no throw
    isLenient = false
}

val okHttp = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(25, TimeUnit.SECONDS)
    .writeTimeout(25, TimeUnit.SECONDS)
    .retryOnConnectionFailure(false)     // retry is handled by RetryPolicy
    .addInterceptor(AuthInterceptor(sessionProvider))
    .addInterceptor(AccountInterceptor(accountProvider))
    .addInterceptor(LocaleInterceptor())
    .apply {
        if (BuildConfig.DEBUG) addInterceptor(loggingInterceptor()) // redact Authorization
    }
    .build()
```

**Required headers:**
```
Authorization: ApiKey {key}          // AuthInterceptor; never log it
X-Account-Id: {accountId}            // only when the active account != own account (INTEGER type)
Accept-Language: id-ID,id;q=0.9,en;q=0.8
Accept: application/json
```

> Note: `X-Account-Id` is an **integer** in the spec. Store it as `Long`, send it as a header string.

### 3.2 ApiClient

One generic helper, no Retrofit:

```kotlin
class ApiClient(private val http: OkHttpClient, private val json: Json) {

    suspend inline fun <reified T> get(
        path: String,
        query: Map<String, String> = emptyMap()
    ): ApiResult<T> = request("GET", path, query = query)

    suspend inline fun <reified T> send(
        method: String,
        path: String,
        body: JsonElement? = null,
        query: Map<String, String> = emptyMap()
    ): ApiResult<T> = request(method, path, body, query)

    suspend fun sendUnit(method: String, path: String, body: JsonElement? = null): ApiResult<Unit>
}
```

Implementation rules:
- Build the URL with `HttpUrl.Builder` (no string concat; IDs can contain special characters).
- **Do not** retry `POST/PUT/DELETE` automatically.
- `JsonObject` body → `toRequestBody("application/json".toMediaType())`.
- A 200 response without a body (PUT settings, DELETE) → `Unit`.
- Read `Retry-After` (seconds or HTTP-date) → store it in `ApiError.Http`.

### 3.3 ApiResult & ApiError

```kotlin
sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>
    data class Failure(val error: ApiError) : ApiResult<Nothing>
}

sealed interface ApiError {
    data class Http(
        val status: Int,
        val code: String?,            // error_code from ErrorResponse
        val message: String?,
        val fields: List<FieldError>,
        val retryAfterSeconds: Long?
    ) : ApiError

    data class Network(val cause: IOException) : ApiError
    data class Parse(val cause: Throwable, val status: Int) : ApiError
    data object Unauthorized : ApiError            // 401 → session ended
    data object Forbidden : ApiError               // 403 without error_code
    data object RateLimited                        // used when the client deliberately holds back
}
```

`ErrorResponse` DTO:
```kotlin
@Serializable data class FieldErrorDto(val field: String? = null, val msg: String? = null)
@Serializable data class ErrorResponseDto(
    @SerialName("error_code") val errorCode: String? = null,
    val message: String? = null,
    val fields: List<FieldErrorDto> = emptyList()
)
```

### 3.4 Retry & rate limit

```kotlin
class RetryPolicy(maxAttempts: Int = 3) {
    // retry only for GET, and only on:
    // - IOException
    // - 429 (use Retry-After, fallback 2s/4s/8s)
    // - 502/503/504
    // backoff: delay = min(base * 2^attempt, 15s) + jitter(0..300ms)
}
```

`RequestGate` (single-flight + debounce):
- `MutationQueue`: a `Mutex` per `serverId`, ensuring only 1 settings PUT runs at a time.
- `Debouncer`: 350 ms after the last change of the same field; changes to different fields are
  combined into **one** PUT (patch map).
- On a 429 during PUT: do not roll back automatically; show a "waiting" state and retry manually or
  automatically after `Retry-After`.

### 3.5 Paging

```kotlin
data class Paged<T>(val items: List<T>, val nextCursor: String?)

suspend fun <T> collectAllPages(
    initial: Map<String, String>,
    request: suspend (cursor: String?) -> ApiResult<Paged<T>>
): ApiResult<List<T>>
```

- `navigation.next.page_cursor` = the next page cursor.
- `limit` defaults to 10, maximum 1000 → use **100** for the server list (fewer requests).
- The same filters **must** be sent again on every page (stats/log only; for M1 the server list is enough).

---

## 4. DTOs (JSON contract)

All `@Serializable`, every field has a default so a partial response cannot crash.

```kotlin
@Serializable data class UserInfoDto(val email: String? = null)

@Serializable data class AccessibleAccountDto(
    @SerialName("account_id") val accountId: Long = 0,
    @SerialName("access_level") val accessLevel: String? = null,   // OWNER|ADMIN|VIEWER
    @SerialName("account_type") val accountType: String? = null,
    @SerialName("organization_name") val organizationName: String? = null,
    @SerialName("owner_email") val ownerEmail: String? = null
)

@Serializable data class LicenseInfoDto(
    @SerialName("license_type") val licenseType: String? = null,   // STARTER|PERSONAL|TEAM|ENTERPRISE
    val status: String? = null,
    @SerialName("expiration_date") val expirationDate: String? = null
)

@Serializable data class LimitDto(val limit: Long = 0, val used: Long = 0)

@Serializable data class AccountLimitsDto(
    val requests: LimitDto = LimitDto(),
    val devices: LimitDto = LimitDto(),
    @SerialName("dns_servers") val dnsServers: LimitDto = LimitDto(),
    @SerialName("user_rules") val userRules: LimitDto = LimitDto(),
    @SerialName("access_rules") val accessRules: LimitDto = LimitDto(),
    @SerialName("dedicated_ipv4") val dedicatedIpv4: LimitDto = LimitDto()
)

@Serializable data class NavigationPageDto(
    @SerialName("page_cursor") val pageCursor: String? = null,
    @SerialName("page_number") val pageNumber: Int = 0
)
@Serializable data class NavigationDto(
    val next: NavigationPageDto? = null,
    val prev: NavigationPageDto? = null
)
@Serializable data class PagedDto<T>(
    val items: List<T> = emptyList(),
    val navigation: NavigationDto? = null
)

@Serializable data class DnsServerDto(
    val id: String = "",
    val name: String = "",
    @SerialName("default") val isDefault: Boolean = false,
    @SerialName("devices_count") val devicesCount: Int = 0,
    val settings: DnsServerSettingsDto? = null
)
```

### 4.1 Settings DTO

```kotlin
@Serializable data class DnsServerSettingsDto(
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

@Serializable data class BlockingModeSettingsDto(
    @SerialName("blocking_mode") val blockingMode: String? = null,
    @SerialName("ipv4_blocking_address") val ipv4: String? = null,
    @SerialName("ipv6_blocking_address") val ipv6: String? = null
)

@Serializable data class SafebrowsingSettingsDto(
    val enabled: Boolean = false,
    @SerialName("block_dangerous_domains") val blockDangerousDomains: Boolean = false,
    @SerialName("block_nrd") val blockNrd: Boolean = false,
    @SerialName("homoglyph_protection_enabled") val homoglyph: Boolean = false,
    @SerialName("typosquatting_protection_enabled") val typosquatting: Boolean = false,
    @SerialName("blocking_mode_settings") val blockingMode: BlockingModeSettingsDto? = null
)

@Serializable data class ParentalControlSettingsDto(
    val enabled: Boolean = false,
    @SerialName("block_adult_websites_enabled") val blockAdult: Boolean = false,
    @SerialName("engines_safe_search_enabled") val enginesSafeSearch: Boolean = false,
    @SerialName("youtube_safe_search_enabled") val youtubeSafeSearch: Boolean = false,
    @SerialName("blocked_services") val blockedServices: List<BlockedWebServiceDto> = emptyList(),
    @SerialName("screen_time_schedule") val schedule: ScheduleWeekDto? = null
)

@Serializable data class BlockedWebServiceDto(val id: String = "", val enabled: Boolean = false)

@Serializable data class ScheduleWeekDto(
    @SerialName("daily_schedule") val days: List<ScheduleDayDto> = emptyList()
)
@Serializable data class ScheduleDayDto(
    @SerialName("day_of_week") val dayOfWeek: String? = null,
    val periods: List<SchedulePeriodDto> = emptyList(),
    // deprecated: read only as a fallback
    val enabled: Boolean? = null,
    @SerialName("from_time") val fromTime: ScheduleTimeDto? = null,
    @SerialName("to_time") val toTime: ScheduleTimeDto? = null
)
@Serializable data class SchedulePeriodDto(
    val start: ScheduleTimeDto? = null,
    val end: ScheduleTimeDto? = null
)
@Serializable data class ScheduleTimeDto(val hours: Int = 0, val minutes: Int = 0)

@Serializable data class FilterListsSettingsDto(
    val enabled: Boolean = false,
    @SerialName("filter_list") val filterList: List<FilterListItemDto> = emptyList()
)
@Serializable data class FilterListItemDto(val enabled: Boolean = false, @SerialName("filter_id") val filterId: String = "")

@Serializable data class UserRulesSettingsDto(
    val enabled: Boolean = false,
    val rules: List<String> = emptyList(),
    @SerialName("rules_count") val rulesCount: Int = 0
)

@Serializable data class AccessSettingsDto(
    val enabled: Boolean = false,
    @SerialName("block_known_scanners") val blockKnownScanners: Boolean = false,
    @SerialName("allowed_clients") val allowedClients: List<String> = emptyList(),
    @SerialName("blocked_clients") val blockedClients: List<String> = emptyList(),
    @SerialName("blocked_domain_rules") val blockedDomainRules: List<String> = emptyList()
)
```

### 4.2 Mapper rules

1. `String?` → domain enum with `fromApiOrNull()`; an unknown value → `null` (the UI shows raw/unknown).
2. A `null` nested object → default object **but** marked `isIncomplete=true` so the UI does not send
   an update for nested data that was never loaded.
3. Numbers → `Long` for every counter (`limit`, `used`, `rules_count` may be `Int`).
4. **Do not** expose DTOs to a Composable.

---

## 5. Partial update (patch builder)

`PUT /dns_servers/{id}/settings` accepts every field as optional. We send **only what changed**.

```kotlin
class DnsSettingsPatch {
    private val fields = linkedMapOf<String, JsonElement>()

    fun boolean(apiField: String, v: Boolean) = apply { fields[apiField] = JsonPrimitive(v) }
    fun int(apiField: String, v: Int) = apply { fields[apiField] = JsonPrimitive(v) }

    fun protectionEnabled(v: Boolean) = boolean("protection_enabled", v)
    fun blockTtlSeconds(v: Int) = int("block_ttl_seconds", v)
    fun ipLogEnabled(v: Boolean) = boolean("ip_log_enabled", v)
    fun blockChromePrefetch(v: Boolean) = boolean("block_chrome_prefetch", v)
    fun blockFirefoxCanary(v: Boolean) = boolean("block_firefox_canary", v)
    fun blockPrivateRelay(v: Boolean) = boolean("block_private_relay", v)
    fun autoConnectDevices(v: Boolean) = boolean("auto_connect_devices_enabled", v)

    // nested: only the changed subfield, merged per object
    fun nestedBoolean(apiField: String, key: String, v: Boolean) =
        apply { mergeNested(apiField, key, JsonPrimitive(v)) }
    fun nestedString(apiField: String, key: String, v: String) =
        apply { mergeNested(apiField, key, JsonPrimitive(v)) }

    private fun mergeNested(apiField: String, key: String, value: JsonElement) {
        val existing = fields[apiField] as? JsonObject ?: JsonObject(emptyMap())
        fields[apiField] = JsonObject(existing + (key to value))
    }

    fun isEmpty() = fields.isEmpty()
    fun build() = JsonObject(fields)
}
```

**Hard rules:**
- Never send `null` for a nested object (it can mean "reset").
- Nested updates are a **merge**: sending only the changed subfield is enough. This also avoids losing
  fields that the response does not return (for example `blocked_filtering_categories`) and days that are
  disabled (`periods: []`).
- `filter_lists_settings.filter_list` is an array → **must** send the whole array (merge manually on the client).
  A failed merge = the user filters are lost → this is the most dangerous bug. Add a dedicated unit test.
- `block_ttl_seconds` is validated **0–3600** (upper bound confirmed from the `DNSServerSettingsUpdate` schema).

---

## 6. Secure storage (API key)

```kotlin
class KeyStoreVault {
    private val alias = "agdnsc_api_key_v1"
    private val transformation = "AES/GCM/NoPadding"
    private val aad = "agdnsc-api-key".toByteArray()

    fun put(apiKey: String)   // generate the key in AndroidKeyStore (setUserAuthenticationRequired=false)
    fun get(): String?        // null when missing or decryption fails
    fun clear()
}
```

Detail:
- Store `iv + ciphertext` (Base64) in DataStore/regular prefs; the key stays in the Keystore.
- `setRandomizedEncryptionRequired(true)`.
- If decryption fails (key invalidated) → delete the ciphertext, send the user back to login. **Do not crash.**
- No key in plaintext `SharedPreferences`, no key in logs, no key in backups (`allowBackup=false`).
- Optional in M1: `FLAG_SECURE` while a screen shows the key/password.

---

## 7. Preferences & cache

```kotlin
data class AppPrefs(
    val accountId: Long?,           // active account (null = own account)
    val serverId: String?,          // active server
    val advancedMode: Boolean,
    val theme: ThemeMode,
    val language: String?,          // null = follow the system
    val lastSyncAt: Long?
)
```

Cache file: `filesDir/cache/server_<id>.json` holding the raw `DnsServerSettingsDto` + `fetchedAt`.

```kotlin
class SettingsCache(private val dir: File, private val json: Json) {
    fun read(serverId: String): Cached<DnsServerSettingsDto>?
    fun write(serverId: String, settings: DnsServerSettingsDto)
    fun clear()
}
data class Cached<T>(val value: T, val fetchedAt: Long)
```

Rules:
- Fresh TTL = **60 seconds**; 60s–7d = *stale* (show it + banner "data may be outdated"); > 7d = discard.
- When opening Settings: emit the cache first (if present), then refresh in the background.
- After a successful PUT: write the new state to the cache (not the API response, because the response is empty).
- After a failed PUT: the cache is not changed.

---

## 8. Repositories

### 8.1 AuthRepository

```kotlin
sealed interface SessionState {
    data object SignedOut : SessionState
    data class SignedIn(
        val email: String?,
        val accounts: List<Account>,
        val activeAccountId: Long,
        val accessLevel: AccessLevel,   // OWNER|ADMIN|VIEWER|UNKNOWN
        val license: LicenseInfo,
        val limits: AccountLimits
    ) : SessionState
    data class Expired(val reason: String) : SessionState
}

interface AuthRepository {
    val session: StateFlow<SessionState>
    suspend fun signIn(apiKey: String): ApiResult<SessionState.SignedIn>
    suspend fun refreshSession(): ApiResult<Unit>
    suspend fun switchAccount(accountId: Long): ApiResult<Unit>
    suspend fun signOut()
}
```

`signIn` flow (exact order):
1. Store the key **temporarily** in memory (not persisted yet).
2. `GET /oapi/v1/user` → validate the key (401 = wrong key).
3. `GET /oapi/v1/accounts` → pick the own account (`access_level=OWNER`) or the first one.
4. `GET /oapi/v1/account/license` + `GET /oapi/v1/account/limits` (with `X-Account-Id`).
5. `GET /oapi/v2/dns_servers?limit=100` → at least 1 server; if empty, let the user in with an empty state.
6. Persist the key + prefs **only after** steps 1–5 succeed. If a step fails → delete the temporary key.
7. Store `serverId` = the `default=true` server or the first item.

Handling a 401 on any request: `SessionState.Expired` → the shell shows the login screen, the cache stays
(read-only is dropped), and the configuration is not deleted.

### 8.2 DnsServerRepository

```kotlin
interface DnsServerRepository {
    suspend fun listServers(forceRefresh: Boolean = false): ApiResult<List<DnsServer>>
    suspend fun getSettings(serverId: String, forceRefresh: Boolean = false): Flow<SettingsState>
    suspend fun patchSettings(serverId: String, patch: JsonObject): ApiResult<Unit>
    suspend fun rename(serverId: String, name: String): ApiResult<Unit>
    suspend fun create(name: String): ApiResult<DnsServer>
    suspend fun delete(serverId: String): ApiResult<Unit>
}

sealed interface SettingsState {
    data class Ready(val settings: ServerSettings, val cachedAt: Long, val isStale: Boolean) : SettingsState
    data class Loading(val cached: ServerSettings?) : SettingsState
    data class Failed(val cached: ServerSettings?, val error: ApiError) : SettingsState
}
```

Notes:
- Server list: try **v2** first; on `404/410` → fall back to `GET /oapi/v1/dns_servers`
  (the v1 response is `{ items: [...] }` without `navigation`).
- `v2` accepts `search`; use it for server search when there are more than 10 servers.
- After `create`/`rename`/`delete` → refresh the list **and** the limits (`dns_servers.used`).

### 8.3 AccountRepository

`refreshLimits()`, `refreshLicense()`, `getAccessLevel()`. Called when Home opens (not on every toggle).

---

## 9. State management — optimistic update

### 9.1 State shape

```kotlin
data class SettingsUiState(
    val server: DnsServer,
    val settings: ServerSettings,
    val pending: Map<String, PendingField> = emptyMap(),   // fieldId -> pending
    val stale: Boolean = false,
    val readOnly: Boolean = false,
    val lastError: UiError? = null
)

data class PendingField(val previousValue: Any?, val targetValue: Any?)
```

### 9.2 Toggle flow (must be the same for every field)

```
onToggle(fieldId, newValue):
  if (readOnly) return
  old = readField(settings, fieldId)
  state = state.copy(settings = writeField(settings, fieldId, newValue),
                     pending = pending + (fieldId to PendingField(old, newValue)))
  debounce 350ms per fieldId
  -> enqueue patch(serverId) { patch[fieldId] = newValue }

  on success:
     clear pending[fieldId]
     write cache
     if (patch contains a nested object) refresh settings (optional, once)
  on failure:
     settings = writeField(settings, fieldId, old)   // exact rollback
     clear pending[fieldId]
     lastError = UiError(fieldId, mappedMessage, canRetry = true)
     Snackbar with a Retry action (repeat the same patch)
```

**Important details:**
- Store `previousValue` from the **state before the change**, not from the cache.
- The rollback restores only the failed subfield; the patch also sends only that subfield
  (nested update = merge, §18).
- If two fields change at the same time and one fails → roll back only the failed field.
- Show a small indicator (`CircularProgressIndicator` 12dp) on the pending row.
- VIEWER → every switch `enabled=false`, banner "Read-only access".
- Plan-gated → disabled + label "Personal".

### 9.3 Settings catalog (UI-driven)

`assets/settings_catalog.json`:

```json
{
  "version": 1,
  "groups": [
    {
      "id": "protection",
      "title": { "en": "Protection", "id": "Proteksi" },
      "advanced": false,
      "items": [
        {
          "field": "protection_enabled",
          "title": { "en": "Block ads and trackers", "id": "Blokir iklan & pelacak" },
          "subtitle": { "en": "Master switch for this DNS server.", "id": "Sakelar utama untuk server DNS ini." },
          "risk": "high",
          "requires": null
        },
        {
          "field": "block_ttl_seconds",
          "title": { "en": "Blocked response TTL", "id": "TTL respons blokir" },
          "type": "int",
          "min": 0, "max": 86400,
          "advanced": true
        }
      ]
    }
  ]
}
```

- The renderer reads the catalog; an API field that is not in the catalog → section **"Detected automatically"**
  (boolean → switch, string → read-only text) per PRD §8.
- Do not render `filter_lists_settings.filter_list`, `user_rules_settings.rules`, and `access_settings`
  as generic toggles — they get dedicated screens (M2).
- For M1, the visible groups are: Protection, Privacy, Safebrowsing (without services), Blocking mode,
  advanced scalars.

---

## 10. Home, health, connection probe

### 10.1 HomeUiState

```kotlin
data class HomeUiState(
    val loading: Boolean,
    val server: DnsServer?,
    val license: LicenseInfo?,
    val limits: AccountLimits?,
    val health: HealthReport?,
    val connection: ConnectionStatus,
    val error: UiError?
)
```

### 10.2 HealthAudit (pure function, 100% unit-testable)

```kotlin
object HealthAudit {
    fun evaluate(
        settings: ServerSettings,
        devicesCount: Int,
        limits: AccountLimits
    ): HealthReport
}
data class HealthReport(val score: Int, val findings: List<Finding>)
data class Finding(val id: String, val weight: Int, val severity: Severity, val fix: FixAction?)
sealed interface FixAction {
    data class SetProtection(val enabled: Boolean) : FixAction
    data class EnableSafebrowsing(val enabled: Boolean) : FixAction
    data class SetBlockingMode(val mode: BlockingMode) : FixAction
    data object OpenUserRules : FixAction
    data object OpenDevices : FixAction
}
```

| Check | Weight | Fix |
| :--- | :--- | :--- |
| `protection_enabled` | 25 | SetProtection(true) |
| at least 1 active filter (`filter_lists_settings.enabled && any enabled`) | 20 | (M2: open filters) |
| `safebrowsing.enabled && block_dangerous_domains` | 15 | EnableSafebrowsing(true) |
| `blocking_mode != NONE` | 10 | SetBlockingMode(NULL_IP) |
| no conflicting user rules | 10 | OpenUserRules |
| `devicesCount > 0` | 10 | OpenDevices |
| request quota < 80% | 10 | null (info) |

Score = sum of the passed weights (max 100). Severity: 0–49 `Critical`, 50–79 `Warning`, 80–100 `Good`.

### 10.3 ConnectionProbe

```kotlin
interface DnsResolverProbe { suspend fun resolve(host: String): ProbeResult }
data class ProbeResult(val status: ResolveStatus, val addresses: List<String>)

class ConnectionProbe(private val probe: DnsResolverProbe) {
    suspend fun check(): ConnectionStatus   // Blocked | NotBlocked | Inconclusive
}
```

- Test domains: `doubleclick.net`, `ads.google.com`, `pagead2.googlesyndication.com`.
- Run in parallel with `withTimeout(4s)` per domain; 5s total maximum.
- Per-domain classification: `NXDOMAIN`/`0.0.0.0`/`::`/`127.0.0.1` → blocked; a public IP → not blocked;
  timeout/IO → unknown.
- >= 2 blocked → `Blocked`; >= 2 not blocked → `NotBlocked`; otherwise `Inconclusive`.
- Required copy: "The result can differ if you use a VPN, DoH in the browser, or per-app DNS."
- The real resolver uses `InetAddress.getAllByName` on `Dispatchers.IO`; in unit tests use a fake probe
  (never a real DNS lookup in a test).

---

## 11. M1 features

### 11.1 Onboarding

Components: logo, 3 bullets (cloud vs device, API key, privacy), dashboard deep-link button,
`OutlinedTextField` for the API key (password toggle), "Connect" button, inline error, "How to create an API key" link.
State: `Idle → Validating → Success | Error`. No back button to the main screen before success.

### 11.2 Shell

- `NavigationBar`: Home · Settings (2 destinations in M1; Log/Devices are added in M3).
- `TopAppBar`: **server switcher** (name + Default badge) → bottom sheet with the server list + "Manage servers"
  button (rename/create/delete).
- Condition banners: read-only, license expired, quota > 90%, stale cache, offline.

### 11.3 Home

Cards: Protection hero (switch + subtitle), Quota (progress + compact used/limit `1.2K/300K`),
Plan badge, Health score (circle + finding list, Fix button), Connection check (status pill + "Check again"
button, tips), Quick actions (open Settings, copy the server DoH from `dns_addresses`, which is not available at
server level — **only** at device level, so in M1 replace it with "Open dashboard").

> Note: `dns_addresses` is on **Device**, not on the DNS Server. The "copy DoH" quick action is postponed to M3.

### 11.4 Settings

- Group cards from the catalog.
- `ToggleRow`: title, subtitle, risk badge, switch, pending spinner.
- Confirmation dialog for: turning `protection_enabled` off, changing `blocking_mode` to `NONE`,
  changing `block_ttl_seconds` to 0.
- `block_ttl_seconds`: number input + optional slider (0–86400), save on blur/debounce.
- Safebrowsing: parent switch `enabled` + 3 child switches (disabled while the parent is off).
- The advanced mode toggle in App Settings filters items with `advanced=true`.

---

## 12. Testing plan (M0–M1)

### 12.1 Fixtures (in `app/src/test/resources/fixtures/`)

| File | Contents |
| :--- | :--- |
| `user_ok.json` | `{"email":"a@b.c"}` |
| `accounts_ok.json` | OWNER + VIEWER |
| `license_personal.json` / `license_starter_expired.json` | status variants |
| `limits_ok.json` | numbers above `Int.MAX_VALUE` for `used` |
| `dns_servers_v2_page1.json` / `_page2.json` | `navigation.next.page_cursor` |
| `dns_servers_v1_fallback.json` | legacy response without `navigation` |
| `server_settings_full.json` | all fields filled |
| `server_settings_future.json` | unknown fields + new enum |
| `device_v2_page1.json` | for M3, prepared now |
| `error_401.json`, `error_403_license.json`, `error_429.json` | `error_code` + `Retry-After` |
| `error_field_limit.json` | `FIELD_REACHED_LIMIT` + `fields[]` |
| `settings_update_no_content.json` | empty 200 response |

### 12.2 Required unit tests

| Test | Expectation |
| :--- | :--- |
| `SignInTest` | correct call order, the key is not persisted on failure |
| `SignIn401Test` | `SessionState.Expired`, no crash |
| `UnknownFieldsTest` | `server_settings_future.json` parses |
| `UnknownEnumTest` | `blocking_mode: "SOMETHING_NEW"` → null, no throw |
| `PatchBuilderTest` | one boolean toggle → body has **only** 1 key |
| `NestedPatchTest` | change 1 safebrowsing field → nested object has only that subfield |
| `FilterListMergeTest` | updating 1 filter does not delete other filters |
| `RollbackTest` | a 500 PUT → the value returns exactly, the error is recorded |
| `DebounceTest` | 3 quick toggles → 1 PUT with 3 keys |
| `ViewerReadOnlyTest` | every mutation is blocked in the UI/VM |
| `PagingTest` | 2 pages merged in order, cursor used correctly |
| `V2FallbackTest` | v2 404 → v1, same result |
| `HealthAuditTest` | scores 0, 50, 100 for the right combinations |
| `ConnectionProbeTest` | blocked/not/inconclusive through a fake resolver |
| `LimitsLongTest` | `used = 3_000_000_000` does not overflow |
| `CacheStaleTest` | 61s → stale, 8d → discarded |
| `RetryAfterTest` | `Retry-After: 7` is respected |
| `KeystoreVaultTest` (instrumented) | put/get/clear, failed decryption → null |

### 12.3 MockWebServer scenarios

1. Full successful login → Home shows.
2. Wrong key login → inline error, no navigation.
3. PUT settings: assert the **request body** (not just the response).
4. PUT 429 then 200 → final state correct, only 1 change.
5. PUT 400 `FIELD_WRONG_VALUE` → inline error on the field.
6. GET settings 500 with a cache present → stale UI + banner.
7. Server rotation while a PUT is pending → the patch still goes to the original server (race condition test).

**Prohibited:** no real network in unit tests. Instrumented tests only for the Keystore UI.

---

## 13. Build, CI, and release

`app/build.gradle.kts`:
```kotlin
android {
    namespace = "dev.ridho.agdnsc"
    compileSdk = 36
    defaultConfig { minSdk = 26; targetSdk = 36; versionCode = 1; versionName = "0.1.0" }
    buildFeatures { compose = true; buildConfig = true }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release") // from env
        }
    }
}
```

Minimal `proguard-rules.pro`:
```
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class * { kotlinx.serialization.KSerializer serializer(...); }
-dontwarn kotlinx.serialization.**
```

CI (`.github/workflows/ci.yml`):
- Job `test`: `./gradlew testDebugUnitTest lint`
- Job `assemble`: `./gradlew assembleDebug`
- Job `release` (tag `v*`): sign + `sha256sum` + upload the GitHub Release.
- Cache Gradle; JDK 17; no `chmod +x gradlew` needed on a Windows runner — use `ubuntu-latest`.

---

## 14. Definition of Done

**M0**
- [ ] Project builds and the debug APK installs.
- [ ] `ApiClient` + interceptors + error mapping + retry/gate done.
- [ ] DTOs + mappers for all M1 resources + fixture tests green.
- [ ] `KeyStoreVault` + `AppPreferences` + `SettingsCache`.
- [ ] `AppContainer` + theme + empty shell.

**M1**
- [ ] Onboarding → login → Home (real data).
- [ ] Server switcher + rename/create/delete + limits refresh.
- [ ] Every settings toggle works, minimal patch, accurate rollback.
- [ ] Health score + fix actions.
- [ ] Connection check with a disclaimer.
- [ ] Read-only VIEWER + plan gating.
- [ ] Stale cache + offline banner.
- [ ] ≥ 25 green unit tests, clean lint, release APK < 4 MB.
- [ ] No key/ciphertext in logs (manual `grep` + test).

---

## 15. Technical risks & initial verification (do it on day one of M0)

| # | Assumption | How to verify | If wrong |
| :--- | :--- | :--- | :--- |
| 1 | PUT settings accepts a **partial body** | PUT 1 field to a test account, check other fields did not change | Send full settings (read-modify-write) |
| 2 | Nested object = **full replace** | PUT safebrowsing without `block_nrd`, check its value | Send only subfields (already the rule) |
| 3 | `periods` maximum 5 | PUT 6 periods | Limit in the UI |
| 4 | `block_ttl_seconds` upper bound | PUT 100000 | Clamp 0–3600 (confirmed by schema) |
| 5 | `filter_list` array replace | PUT a partial array | Always merge fully (already the rule) |
| 6 | PUT response = empty 200 | Check in the sandbox | Handle an optional body |
| 7 | Per-minute rate limit | Spike 30 requests | Lower the debounce / add a queue |
| 8 | VIEWER can GET settings | Log in with a shared account | Read-only cache fallback |
| 9 | v1 fallback is still alive | GET v1 | Remove the fallback after 2027 |

**Verification status (10 Dec 2026):** #1, #2, #3, #4, #5, #6, and #9 are confirmed with a real
STARTER account; results and code actions are in §18. #7 was not triggered in 30 requests, #8 still needs
a shared account.

**Note:** verification uses a real test account (Starter plan). Do not test on a production account used
by a family or an office.

---

## 16. Task order (estimate 3 weeks)

| Day | Task |
| :--- | :--- |
| 1 | Init the project, versions, theme, CI skeleton; verify risks #1–#6 |
| 2 | `ApiClient`, interceptors, `ApiResult/ApiError`, retry, gate |
| 3 | DTOs + fixtures + mappers + parsing tests |
| 4 | Keystore + prefs + cache |
| 5–6 | AuthRepository + Onboarding + shell |
| 7–8 | DnsServerRepository (v2 + fallback) + switcher + rename/create/delete |
| 9–10 | SettingsRepository + patch builder + all toggles + rollback |
| 11 | Catalog + advanced mode + plan/read-only gating |
| 12 | Home + limits/license + health audit |
| 13 | Connection probe + quick actions |
| 14 | Complete tests + lint + release build + short documentation |
| 15 | Buffer / bugfix / test on a real device |

---

## 17. Deliberately postponed (do not do in M1)

- Room, query log, stats, chart.
- Filter list browser & custom lists.
- User rules editor (M2) — in M1 `user_rules_settings` is shown read-only.
- Parental services & schedule editor (M2) — shown as a compact read-only summary.
- Devices CRUD, DoH auth, mobileconfig (M3).
- Preset, backup/restore (M4).
- OAuth, widget, biometrics (after M1).

---

## 18. API verification results (10 December 2026)

Verified with a real API key, **STARTER** plan, one DNS server, one account (`OWNER`).
Tool: `tools/verify-api.ps1` + direct HTTP requests; every test mutation was restored to its original value.

| # | Assumption | Result | Code action |
| :--- | :--- | :--- | :--- |
| 1 | PUT settings accepts a partial body | **PASS** — other fields unchanged | Minimal patch kept |
| 2 | Nested object = full replace | **REVISED** — nested objects are actually **merged/partial** | The nested patch now sends only changed subfields |
| 3 | `periods` maximum 5 per day | **PASS** — 6 periods rejected with `FIELD_REACHED_LIMIT` ("Reached maximum number of periods per day: 5"); 5 periods accepted | The M2 editor limits 5 periods per day |
| 4 | `block_ttl_seconds` bound | **3600** (from the `DNSServerSettingsUpdate` schema) | UI/VM clamped to `0..3600` |
| 5 | `filter_list` array replace | **PASS** — adding a second filter then resending the array without it deleted it; restore worked | M1 only changes `enabled`; M2 must merge the full array |
| 6 | PUT response = empty 200 body | **PASS** — body length 0 | Handled as success |
| 7 | Per-minute rate limit | **Not triggered** in 30 sequential requests; no rate-limit header | 350 ms debounce + 429 retry kept |
| 8 | VIEWER can GET settings | Not tested (no shared account) | Cache fallback + read-only kept |
| 9 | v1 fallback is alive | **PASS** — `GET /v1/dns_servers` HTTP 200 | v2 → v1 fallback kept |

Additional findings:

- `GET /v1/user` with an API key returns `{"email": null}` (not the owner email). Email must not be
  the primary identity; use `owner_email` from `/v1/accounts`.
- `GET /v1/accounts` is a bare JSON array.
- `access_settings` **can be PUT on the STARTER plan** (HTTP 200). The "requires a paid plan" gating
  is removed; the `INSUFFICIENT_LICENSE_TYPE` error is still mapped if the API refuses.
- The `parental_control_settings` update schema contains `blocked_filtering_categories`, but the response
  schema does not return it. Because nested updates are a merge, M1 never sends the full parental object,
  so that field is not touched.
- `periods` is an **array replace per day**: sending `[]` deletes that day schedule and the day
  disappears from the `daily_schedule` response. Sending new `periods` replaces all periods for that day.
- The schedule response still includes the legacy fields `from_time`, `to_time`, and `enabled`; the DTO
  ignores them (`ignoreUnknownKeys`) and uses only `day_of_week` + `periods`.
- `PUT filter_lists_settings.filter_list` **replaces the whole array**. The app must resend every filter
  it wants to keep, not only the changed one.
- A disabled parental schedule day returns `periods: []`; resending an empty array would delete the saved
  schedule. The minimal patch avoids this risk.
