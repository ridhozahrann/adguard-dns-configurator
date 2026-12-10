# TECH SPEC — AdGuard DNS Configurator (M0–M1)

**Versi:** 1.0
**Status:** Siap dieksekusi
**Prasyarat:** PRD `PRD-AdGuard-DNS-Configurator.md`
**Target milestone:** M0 (Foundation) + M1 (Read & Toggle)
**API acuan:** `https://api.adguard-dns.io/oapi` — spec `v1.17.4`

---

## 0. Ruang Lingkup Dokumen

M0–M1 harus menghasilkan aplikasi yang **bisa dipakai harian untuk melihat dan mengubah setting**:

| Masuk M1 | Tidak masuk (M2+) |
| :--- | :--- |
| Onboarding + API key (Keystore) | Devices CRUD & DoH auth |
| Multi-account + server switcher | Filter lists browser |
| Home (protection, limits, license, health score, connection check) | User rules editor |
| Semua toggle server settings (advanced) dengan optimistic update + rollback | Parental services & jadwal |
| Read-only mode untuk VIEWER | Query log & stats |
| Cache + offline read-only + error mapping | Preset, backup/restore |

**Definition of Done M1:** pengguna bisa login, memilih server, mematikan/menyalakan proteksi dan
mengubah semua field settings, dengan rollback akurat saat gagal, plus health score dan connection check.

---

## 1. Keputusan Teknis (ringkas)

| Topik | Keputusan | Alasan |
| :--- | :--- | :--- |
| Module | **Single module `:app`**, package-per-feature | Build cepat, APK kecil |
| DI | **Manual `AppContainer`** (constructor injection) | Hindari Hilt di awal; mudah diganti nanti |
| Serialization | `kotlinx.serialization` + `ignoreUnknownKeys` | Defensive parsing |
| Enum di DTO | **`String?` + mapper ke enum domain** | Nilai enum baru dari API tidak bikin crash |
| Partial update | **`JsonObject` builder** (bukan data class nullable) | Hanya kirim field yang berubah |
| Nested object update | **Hanya subfield yang berubah** | Terverifikasi: update nested bersifat merge (§18) |
| Concurrency | `Mutex` per server + debounce per field | Cegah interleaving PUT |
| Cache | DataStore (prefs) + file JSON per server | Room belum perlu sampai query log |
| Error | `ApiResult<T>` sealed, `ApiError` terstruktur | Satu jalur error ke UI |
| Auth | `Authorization: ApiKey {key}` | Tanpa approval B2B |
| Chart | Belum relevan di M1 | — |

**Versi toolchain (pin saat init, jangan dikarang ulang):**
JDK 17 · Kotlin 2.x stable · Compose BOM terbaru stabil · `compileSdk/targetSdk 36` · `minSdk 26` ·
OkHttp 4.12+ · kotlinx-serialization 1.7+ · AndroidX DataStore 1.1+ · Lifecycle 2.8+.

---

## 2. Struktur Project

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
settings_catalog.json     # metadata tampilan tiap field
```

---

## 3. Network Layer

### 3.1 Konfigurasi

```kotlin
const val BASE_URL = "https://api.adguard-dns.io/oapi/"

val json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true   // enum/null tak dikenal → default, tidak throw
    isLenient = false
}

val okHttp = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(25, TimeUnit.SECONDS)
    .writeTimeout(25, TimeUnit.SECONDS)
    .retryOnConnectionFailure(false)     // retry dikelola RetryPolicy
    .addInterceptor(AuthInterceptor(sessionProvider))
    .addInterceptor(AccountInterceptor(accountProvider))
    .addInterceptor(LocaleInterceptor())
    .apply {
        if (BuildConfig.DEBUG) addInterceptor(loggingInterceptor()) // redact Authorization
    }
    .build()
```

**Header wajib:**
```
Authorization: ApiKey {key}          // AuthInterceptor; jangan di-log
X-Account-Id: {accountId}            // hanya jika akun aktif != akun sendiri (tipe INTEGER)
Accept-Language: id-ID,id;q=0.9,en;q=0.8
Accept: application/json
```

> Catatan: `X-Account-Id` bertipe **integer** di spec. Simpan sebagai `Long`, kirim sebagai string header.

### 3.2 ApiClient

Satu helper generik, tanpa library Retrofit:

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

Aturan implementasi:
- Bangun URL dengan `HttpUrl.Builder` (jangan string concat; ID bisa mengandung karakter khusus).
- **Jangan** otomatis retry `POST/PUT/DELETE`.
- Body `JsonObject` → `toRequestBody("application/json".toMediaType())`.
- Respons 200 tanpa body (PUT settings, DELETE) → `Unit`.
- Baca `Retry-After` (detik atau HTTP-date) → simpan di `ApiError.Http`.

### 3.3 ApiResult & ApiError

```kotlin
sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>
    data class Failure(val error: ApiError) : ApiResult<Nothing>
}

sealed interface ApiError {
    data class Http(
        val status: Int,
        val code: String?,            // error_code dari ErrorResponse
        val message: String?,
        val fields: List<FieldError>,
        val retryAfterSeconds: Long?
    ) : ApiError

    data class Network(val cause: IOException) : ApiError
    data class Parse(val cause: Throwable, val status: Int) : ApiError
    data object Unauthorized : ApiError            // 401 → sesi berakhir
    data object Forbidden : ApiError               // 403 tanpa error_code
    data object RateLimited                        // dipakai saat sengaja ditahan client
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
    // retry hanya untuk GET dan hanya pada:
    // - IOException
    // - 429 (pakai Retry-After, fallback 2s/4s/8s)
    // - 502/503/504
    // backoff: delay = min(base * 2^attempt, 15s) + jitter(0..300ms)
}
```

`RequestGate` (single-flight + debounce):
- `MutationQueue`: `Mutex` per `serverId`, memastikan hanya 1 PUT settings berjalan.
- `Debouncer`: 350 ms setelah perubahan terakhir field yang sama; perubahan ke field berbeda
  digabung menjadi **satu** PUT (patch map).
- Jika 429 saat PUT: jangan rollback otomatis; tampilkan state "menunggu" dan retry manual/otomatis
  setelah `Retry-After`.

### 3.5 Paging

```kotlin
data class Paged<T>(val items: List<T>, val nextCursor: String?)

suspend fun <T> collectAllPages(
    initial: Map<String, String>,
    request: suspend (cursor: String?) -> ApiResult<Paged<T>>
): ApiResult<List<T>>
```

- `navigation.next.page_cursor` = cursor halaman berikutnya.
- `limit` default 10, maksimum 1000 → pakai **100** untuk list server (hemat request).
- Filter yang sama **wajib** dikirim ulang di setiap halaman (khusus stats/log; untuk M1 cukup server list).

---

## 4. DTO (kontrak JSON)

Semua `@Serializable`, semua field punya default agar respons parsial tidak crash.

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
    // deprecated: hanya dibaca sebagai fallback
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

1. `String?` → enum domain dengan `fromApiOrNull()`; nilai tak dikenal → `null` (UI menampilkan raw/unknown).
2. `null` nested object → objek default **tetapi** ditandai `isIncomplete=true` agar UI tidak mengirim
   update nested yang belum pernah dimuat.
3. Angka → `Long` untuk semua counter (`limit`, `used`, `rules_count` boleh `Int`).
4. **Jangan** ekspos DTO ke Composable.

---

## 5. Partial Update (Patch Builder)

`PUT /dns_servers/{id}/settings` menerima semua field opsional. Kita kirim **hanya yang berubah**.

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

    // nested: hanya subfield yang berubah, digabung per object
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

**Aturan keras:**
- Jangan pernah kirim `null` untuk nested object (bisa diartikan "reset").
- Update nested bersifat **merge**: cukup kirim subfield yang berubah. Ini juga menghindari hilangnya
  field yang tidak dikembalikan response (mis. `blocked_filtering_categories`) dan jadwal hari yang
  dinonaktifkan (`periods: []`).
- `filter_lists_settings.filter_list` adalah array → **wajib** kirim seluruh array (merge manual di client).
  Gagal merge = filter user hilang → ini bug paling berbahaya. Tambahkan unit test khusus.
- `block_ttl_seconds` validasi **0–3600** (batas atas dikonfirmasi dari schema `DNSServerSettingsUpdate`).

---

## 6. Secure Storage (API Key)

```kotlin
class KeyStoreVault {
    private val alias = "agdnsc_api_key_v1"
    private val transformation = "AES/GCM/NoPadding"
    private val aad = "agdnsc-api-key".toByteArray()

    fun put(apiKey: String)   // generate key di AndroidKeyStore (setUserAuthenticationRequired=false)
    fun get(): String?        // null jika belum ada / didekripsi gagal
    fun clear()
}
```

Detail:
- Simpan `iv + ciphertext` (Base64) di DataStore/prefs biasa; kunci tetap di Keystore.
- `setRandomizedEncryptionRequired(true)`.
- Jika dekripsi gagal (key invalidated) → hapus ciphertext, arahkan login ulang. **Jangan crash.**
- Tidak ada key di `SharedPreferences` plaintext, tidak ada di log, tidak ada di backup (`allowBackup=false`).
- Opsional M1: `FLAG_SECURE` saat layar menampilkan key/password.

---

## 7. Preferences & Cache

```kotlin
data class AppPrefs(
    val accountId: Long?,           // akun aktif (null = akun sendiri)
    val serverId: String?,          // server aktif
    val advancedMode: Boolean,
    val theme: ThemeMode,
    val language: String?,          // null = ikut sistem
    val lastSyncAt: Long?
)
```

Cache file: `filesDir/cache/server_<id>.json` berisi `DnsServerSettingsDto` mentah + `fetchedAt`.

```kotlin
class SettingsCache(private val dir: File, private val json: Json) {
    fun read(serverId: String): Cached<DnsServerSettingsDto>?
    fun write(serverId: String, settings: DnsServerSettingsDto)
    fun clear()
}
data class Cached<T>(val value: T, val fetchedAt: Long)
```

Aturan:
- TTL fresh = **60 detik**; 60s–7d = *stale* (tampil + banner "data mungkin usang"); > 7d = buang.
- Saat membuka Settings: emit cache dulu (jika ada), lalu refresh di background.
- Setelah PUT sukses: tulis state baru ke cache (bukan respons API, karena respons kosong).
- Setelah PUT gagal: cache tidak diubah.

---

## 8. Repository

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

Alur `signIn` (urutan tepat):
1. Simpan key **sementara** di memori (belum persist).
2. `GET /oapi/v1/user` → validasi key (401 = key salah).
3. `GET /oapi/v1/accounts` → pilih akun sendiri (`access_level=OWNER`) atau pertama.
4. `GET /oapi/v1/account/license` + `GET /oapi/v1/account/limits` (dengan `X-Account-Id`).
5. `GET /oapi/v2/dns_servers?limit=100` → minimal 1 server; jika kosong izinkan masuk dengan empty state.
6. Persist key + prefs **hanya setelah** langkah 1–5 sukses. Jika gagal di tengah → hapus key sementara.
7. Simpan `serverId` = server `default=true` atau item pertama.

Penanganan 401 di request mana pun: `SessionState.Expired` → shell menampilkan layar login, cache tetap ada
(read-only dibuang), tidak menghapus konfigurasi.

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

Catatan:
- List server: coba **v2** dulu; jika `404/410` → fallback `GET /oapi/v1/dns_servers`
  (respons v1 = `{ items: [...] }` tanpa `navigation`).
- `v2` menerima `search`; gunakan untuk fitur cari server jika > 10 server.
- Setelah `create`/`rename`/`delete` → refresh list **dan** limits (`dns_servers.used`).

### 8.3 AccountRepository

`refreshLimits()`, `refreshLicense()`, `getAccessLevel()`. Dipanggil saat Home dibuka (bukan tiap toggle).

---

## 9. State Management — Optimistic Update

### 9.1 Bentuk state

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

### 9.2 Alur toggle (wajib sama untuk semua field)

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
     if (patch contains nested object) refresh settings (opsional, 1x)
  on failure:
     settings = writeField(settings, fieldId, old)   // rollback exact
     clear pending[fieldId]
     lastError = UiError(fieldId, mappedMessage, canRetry = true)
     Snackbar dengan aksi Retry (ulangi patch yang sama)
```

**Detail penting:**
- Simpan `previousValue` dari **state sebelum perubahan**, bukan dari cache.
- Rollback mengembalikan subfield yang gagal saja; patch juga hanya mengirim subfield tersebut
  (nested update = merge, §18).
- Jika dua field berubah bersamaan dan satu gagal → rollback hanya field yang gagal.
- Tampilkan indikator kecil (`CircularProgressIndicator` 12dp) di baris yang pending.
- VIEWER → semua switch `enabled=false`, banner "Akses lihat saja".
- Plan-gated → disabled + label "Personal".

### 9.3 Katalog settings (UI-driven)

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

- Renderer membaca katalog; field di API yang tidak ada di katalog → section **"Terdeteksi otomatis"**
  (boolean → switch, string → read-only text) sesuai §8 PRD.
- Jangan render `filter_lists_settings.filter_list`, `user_rules_settings.rules`, dan `access_settings`
  sebagai toggle generik — mereka punya layar khusus (M2).
- Untuk M1, group yang tampil: Protection, Privacy, Safebrowsing (tanpa services), Blocking mode,
  advanced scalars.

---

## 10. Home, Health, Connection Probe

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

| Cek | Bobot | Fix |
| :--- | :--- | :--- |
| `protection_enabled` | 25 | SetProtection(true) |
| minimal 1 filter aktif (`filter_lists_settings.enabled && any enabled`) | 20 | (M2: buka filter) |
| `safebrowsing.enabled && block_dangerous_domains` | 15 | EnableSafebrowsing(true) |
| `blocking_mode != NONE` | 10 | SetBlockingMode(NULL_IP) |
| tidak ada konflik user rules | 10 | OpenUserRules |
| `devicesCount > 0` | 10 | OpenDevices |
| kuota request < 80% | 10 | null (info) |

Skor = jumlah bobot yang lolos (maks 100). Severity: 0–49 `Critical`, 50–79 `Warning`, 80–100 `Good`.

### 10.3 ConnectionProbe

```kotlin
interface DnsResolverProbe { suspend fun resolve(host: String): ProbeResult }
data class ProbeResult(val status: ResolveStatus, val addresses: List<String>)

class ConnectionProbe(private val probe: DnsResolverProbe) {
    suspend fun check(): ConnectionStatus   // Blocked | NotBlocked | Inconclusive
}
```

- Domain uji: `doubleclick.net`, `ads.google.com`, `pagead2.googlesyndication.com`.
- Jalankan paralel dengan `withTimeout(4s)` per domain; total maks 5s.
- Klasifikasi per domain: `NXDOMAIN`/`0.0.0.0`/`::`/`127.0.0.1` → blocked; IP publik → not blocked;
  timeout/IO → unknown.
- >= 2 blocked → `Blocked`; >= 2 not blocked → `NotBlocked`; selain itu `Inconclusive`.
- Copy wajib: "Hasil bisa berbeda jika memakai VPN, DoH di browser, atau DNS per aplikasi."
- Implementasi resolver nyata memakai `InetAddress.getAllByName` di `Dispatchers.IO`; di unit test
  gunakan fake probe (jangan pernah DNS lookup nyata di test).

---

## 11. Feature M1

### 11.1 Onboarding

Komponen: logo, 3 bullet (cloud vs device, API key, privasi), tombol deep link dashboard,
`OutlinedTextField` API key (password toggle), tombol "Hubungkan", error inline, link "Cara membuat API key".
State: `Idle → Validating → Success | Error`. Tidak ada tombol back ke layar utama sebelum sukses.

### 11.2 Shell

- `NavigationBar`: Home · Settings (2 tujuan di M1; Log/Devices ditambah M3).
- `TopAppBar`: **server switcher** (nama + badge Default) → bottom sheet daftar server + tombol
  "Kelola server" (rename/create/delete).
- Banner kondisi: read-only, license expired, quota > 90%, stale cache, offline.

### 11.3 Home

Kartu: Protection hero (switch + subtitle), Quota (progress + used/limit format ringkas `1.2K/300K`),
Plan badge, Health score (circle + list temuan, tombol Fix), Connection check (status pill + tombol
"Cek ulang", tips), Quick actions (buka Settings, copy DoH server dari `dns_addresses` tidak tersedia di
level server — **hanya** di level device, jadi di M1 ganti dengan "Buka dashboard").

> Catatan: `dns_addresses` ada di **Device**, bukan di DNS Server. Jadi quick action "salin DoH" ditunda ke M3.

### 11.4 Settings

- Group cards dari katalog.
- `ToggleRow`: title, subtitle, risk badge, switch, pending spinner.
- Dialog konfirmasi untuk: mematikan `protection_enabled`, mengubah `blocking_mode` ke `NONE`,
  mengubah `block_ttl_seconds` ke 0.
- `block_ttl_seconds`: input angka + slider opsional (0–86400), simpan on blur/debounce.
- Safebrowsing: parent switch `enabled` + 3 child switch (disabled saat parent off).
- Advanced mode toggle di App Settings memfilter item `advanced=true`.

---

## 12. Testing Plan (M0–M1)

### 12.1 Fixtures (di `app/src/test/resources/fixtures/`)

| File | Isi |
| :--- | :--- |
| `user_ok.json` | `{"email":"a@b.c"}` |
| `accounts_ok.json` | OWNER + VIEWER |
| `license_personal.json` / `license_starter_expired.json` | varian status |
| `limits_ok.json` | angka > `Int.MAX_VALUE` untuk `used` |
| `dns_servers_v2_page1.json` / `_page2.json` | `navigation.next.page_cursor` |
| `dns_servers_v1_fallback.json` | respons legacy tanpa `navigation` |
| `server_settings_full.json` | semua field terisi |
| `server_settings_future.json` | field tak dikenal + enum baru |
| `device_v2_page1.json` | untuk M3, disiapkan sekarang |
| `error_401.json`, `error_403_license.json`, `error_429.json` | `error_code` + `Retry-After` |
| `error_field_limit.json` | `FIELD_REACHED_LIMIT` + `fields[]` |
| `settings_update_no_content.json` | respons 200 kosong |

### 12.2 Unit test wajib

| Test | Ekspektasi |
| :--- | :--- |
| `SignInTest` | urutan call benar, key tidak persist saat gagal |
| `SignIn401Test` | `SessionState.Expired`, tanpa crash |
| `UnknownFieldsTest` | `server_settings_future.json` parse sukses |
| `UnknownEnumTest` | `blocking_mode: "SOMETHING_NEW"` → null, tidak throw |
| `PatchBuilderTest` | toggle 1 boolean → body **hanya** 1 key |
| `NestedPatchTest` | ubah 1 field safebrowsing → nested hanya berisi subfield itu |
| `FilterListMergeTest` | update 1 filter tidak menghapus filter lain |
| `RollbackTest` | PUT 500 → nilai kembali persis, error tercatat |
| `DebounceTest` | 3 toggle cepat → 1 PUT dengan 3 key |
| `ViewerReadOnlyTest` | semua mutasi diblokir di UI/VM |
| `PagingTest` | 2 halaman digabung urut, cursor dipakai benar |
| `V2FallbackTest` | 404 v2 → v1, hasil sama |
| `HealthAuditTest` | skor 0, 50, 100 sesuai kombinasi |
| `ConnectionProbeTest` | blocked/not/inconclusive via fake resolver |
| `LimitsLongTest` | `used = 3_000_000_000` tidak overflow |
| `CacheStaleTest` | 61s → stale, 8d → dibuang |
| `RetryAfterTest` | `Retry-After: 7` dihormati |
| `KeystoreVaultTest` (instrumented) | put/get/clear, dekripsi gagal → null |

### 12.3 MockWebServer scenario

1. Login sukses penuh → Home tampil.
2. Login key salah → error inline, tidak navigasi.
3. PUT settings: assert **request body** (bukan hanya respons).
4. PUT 429 lalu 200 → state akhir benar, hanya 1 perubahan.
5. PUT 400 `FIELD_WRONG_VALUE` → error inline pada field.
6. GET settings 500 + cache ada → tampil stale + banner.
7. Rotasi server saat PUT pending → patch tetap ke server asal (test race condition).

**Larangan:** tidak ada network nyata di unit test. Instrumented test hanya untuk Keystore UI.

---

## 13. Build, CI, dan Release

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
            signingConfig = signingConfigs.getByName("release") // dari env
        }
    }
}
```

`proguard-rules.pro` minimal:
```
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class * { kotlinx.serialization.KSerializer serializer(...); }
-dontwarn kotlinx.serialization.**
```

CI (`.github/workflows/ci.yml`):
- Job `test`: `./gradlew testDebugUnitTest lint`
- Job `assemble`: `./gradlew assembleDebug`
- Job `release` (tag `v*`): sign + `sha256sum` + upload GitHub Release.
- Cache Gradle; JDK 17; `chmod +x gradlew` tidak perlu di Windows runner — pakai `ubuntu-latest`.

---

## 14. Definition of Done

**M0**
- [ ] Project build & APK debug terpasang.
- [ ] `ApiClient` + interceptors + error mapping + retry/gate selesai.
- [ ] DTO + mapper semua resource M1 + fixture test hijau.
- [ ] `KeyStoreVault` + `AppPreferences` + `SettingsCache`.
- [ ] `AppContainer` + tema + shell kosong.

**M1**
- [ ] Onboarding → login → Home (data nyata).
- [ ] Server switcher + rename/create/delete + limits refresh.
- [ ] Semua toggle settings berfungsi, patch minimal, rollback akurat.
- [ ] Health score + fix actions.
- [ ] Connection check dengan disclaimer.
- [ ] Read-only VIEWER + plan gating.
- [ ] Cache stale + offline banner.
- [ ] ≥ 25 unit test hijau, lint bersih, APK release < 4 MB.
- [ ] Tidak ada key/ciphertext di log (`grep` manual + test).

---

## 15. Risiko Teknis & Verifikasi Awal (lakukan di hari pertama M0)

| # | Asumsi | Cara verifikasi | Jika salah |
| :--- | :--- | :--- | :--- |
| 1 | PUT settings menerima **partial body** | PUT 1 field ke akun tes, cek field lain tidak berubah | Kirim settings lengkap (read-modify-write) |
| 2 | Nested object = **replace** penuh | PUT safebrowsing tanpa `block_nrd`, cek nilainya | Hanya kirim subfield (sudah jadi aturan) |
| 3 | `periods` maksimal 5 | PUT 6 periode | Batasi di UI |
| 4 | `block_ttl_seconds` batas atas | PUT 100000 | Klamp 0–3600 (terkonfirmasi schema) |
| 5 | `filter_list` array replace | PUT array parsial | Wajib merge penuh (sudah jadi aturan) |
| 6 | Respons PUT = 200 kosong | Cek di sandbox | Tangani body opsional |
| 7 | Rate limit per menit | Spike 30 request | Turunkan debounce / tambah antrean |
| 8 | VIEWER bisa GET settings | Login akun shared | Fallback read-only cache |
| 9 | v1 fallback masih hidup | GET v1 | Hapus fallback setelah 2027 |

**Status verifikasi (10 Des 2026):** #1, #2, #3, #4, #5, #6, dan #9 sudah dikonfirmasi dengan akun
STARTER nyata; hasil dan tindakan kode ada di §18. #7 tidak terpicu pada 30 request, #8 masih perlu
akun shared.

**Catatan:** verifikasi memakai akun uji nyata (plan Starter). Jangan menguji pada akun produksi yang
dipakai keluarga/kantor.

---

## 16. Urutan Task (estimasi 3 minggu)

| Hari | Task |
| :--- | :--- |
| 1 | Init project, versi, tema, CI skeleton; verifikasi risiko #1–#6 |
| 2 | `ApiClient`, interceptors, `ApiResult/ApiError`, retry, gate |
| 3 | DTO + fixture + mapper + test parsing |
| 4 | Keystore + prefs + cache |
| 5–6 | AuthRepository + Onboarding + shell |
| 7–8 | DnsServerRepository (v2 + fallback) + switcher + rename/create/delete |
| 9–10 | SettingsRepository + patch builder + semua toggle + rollback |
| 11 | Katalog + advanced mode + plan/read-only gating |
| 12 | Home + limits/license + health audit |
| 13 | Connection probe + quick actions |
| 14 | Test lengkap + lint + release build + dokumentasi singkat |
| 15 | Buffer / bugfix / uji di device nyata |

---

## 17. Yang Sengaja Ditunda (jangan dikerjakan di M1)

- Room, query log, stats, chart.
- Filter list browser & custom lists.
- User rules editor (M2) — di M1 `user_rules_settings` hanya ditampilkan read-only.
- Parental services & schedule editor (M2) — tampil sebagai read-only ringkas.
- Devices CRUD, DoH auth, mobileconfig (M3).
- Preset, backup/restore (M4).
- OAuth, widget, biometric (pasca-M1).

---

## 18. Hasil Verifikasi API (10 Desember 2026)

Diverifikasi dengan API key nyata, plan **STARTER**, satu DNS server, satu akun (`OWNER`).
Alat: `tools/verify-api.ps1` + request HTTP langsung; setiap mutasi uji dikembalikan ke nilai awal.

| # | Asumsi | Hasil | Tindakan di kode |
| :--- | :--- | :--- | :--- |
| 1 | PUT settings menerima partial body | **LULUS** — field lain tidak berubah | Patch minimal dipertahankan |
| 2 | Nested object = replace penuh | **REVISI** — nested object ternyata **merge/partial** | Patch nested kini hanya mengirim subfield yang berubah |
| 3 | `periods` maksimal 5 per hari | **LULUS** — 6 periode ditolak `FIELD_REACHED_LIMIT` ("Reached maximum number of periods per day: 5"); 5 periode diterima | Editor M2 membatasi 5 periode/hari |
| 4 | Batas `block_ttl_seconds` | **3600** (dari schema `DNSServerSettingsUpdate`) | UI/VM diklamp `0..3600` |
| 5 | `filter_list` array replace | **LULUS** — menambah filter kedua lalu mengirim ulang array tanpa filter itu menghapusnya; restore berhasil | M1 hanya mengubah `enabled`; M2 wajib merge array penuh |
| 6 | Respons PUT = 200 body kosong | **LULUS** — body length 0 | Ditangani sebagai sukses |
| 7 | Rate limit per menit | **Tidak terpicu** pada 30 request berurutan; tidak ada header rate-limit | Debounce 350 ms + retry 429 dipertahankan |
| 8 | VIEWER bisa GET settings | Belum diuji (tidak ada akun shared) | Fallback cache + read-only tetap ada |
| 9 | v1 fallback masih hidup | **LULUS** — `GET /v1/dns_servers` HTTP 200 | Fallback v2 → v1 dipertahankan |

Temuan tambahan:

- `GET /v1/user` dengan API key mengembalikan `{"email": null}` (bukan email pemilik). Email tidak
  boleh dijadikan identitas utama; gunakan `owner_email` dari `/v1/accounts`.
- `GET /v1/accounts` benar-benar array JSON telanjang.
- `access_settings` **bisa di-PUT pada plan STARTER** (HTTP 200). Gating "wajib paket berbayar"
  dihapus; error `INSUFFICIENT_LICENSE_TYPE` tetap dipetakan bila API menolak.
- `parental_control_settings` pada schema update memuat `blocked_filtering_categories`, tetapi schema
  response tidak mengembalikannya. Karena nested update bersifat merge, M1 tidak mengirim object
  parental penuh sehingga field tersebut tidak tersentuh.
- `periods` adalah **array replace per hari**: mengirim `[]` menghapus jadwal hari itu dan harinya
  hilang dari `daily_schedule` response. Mengirim `periods` baru mengganti seluruh periode hari itu.
- Response jadwal masih menyertakan field legacy `from_time`, `to_time`, dan `enabled`; DTO
  mengabaikannya (`ignoreUnknownKeys`) dan hanya memakai `day_of_week` + `periods`.
- `PUT filter_lists_settings.filter_list` **mengganti seluruh array**. Aplikasi wajib mengirim ulang
  semua filter yang dipertahankan, bukan hanya yang berubah.
- Hari jadwal parental yang dinonaktifkan mengembalikan `periods: []`; mengirim ulang array kosong
  akan menghapus jadwal tersimpan. Patch minimal menghindari risiko ini.
