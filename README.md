# DNS Configurator for AdGuard DNS

An unofficial Android app to manage **AdGuard DNS** configuration through its official REST API.
This project is **not affiliated with AdGuard** and does not use the AdGuard logo or trademark.

v1.0 target: Simple Mode as the default, full Advanced Mode, no telemetry.

> Status: **M0 + M1 done** — debug and release builds pass, unit tests green.
> Core API behaviour is verified against a real STARTER account (see *API verification*).

---

## M0 + M1 features

- API key onboarding; the key is stored encrypted in the **Android Keystore** (AES-256-GCM).
- Multi-account support and a DNS server switcher (bottom sheet with search).
- Server management: select a server, rename it, create a new server, delete a server (with confirmation).
- App tab: theme (system/light/dark), Simple/Advanced mode, account info, sign out, about.
- Two languages: English and Bahasa Indonesia, from `values/` and `values-in/`. The app follows the system language.
- Home: protection status, quota and license, configuration health score, DNS connection check.
- All server setting toggles: protection, privacy (prefetch/Canary/Private Relay), safebrowsing,
  filter lists, parental control, user rules, access settings.
- Filter lists: catalog from `GET /oapi/v2/filter_lists`, search, category chips, and a per-filter switch.
- User rules: editor with one rule per line, line count and basic validation, saved as a whole array.
- Parental control: blocked web services from `GET /oapi/v1/web_services`, plus a screen time schedule per day.
- Access rules: add and remove allowed clients, blocked clients, and blocked domain rules.
- Stats: query totals, blocked share, timeline, and top domains for 24 h, 7, 30, or 90 days.
- Query log: the latest entries for the active server, with search and clear.
- Devices: list the devices of the active server and switch protection per device.
- Presets: four built-in presets with a change preview before apply and one-tap undo.
- Backup: export all server settings to JSON and restore them by server name.
- Optimistic update with automatic rollback when a PUT fails, 350 ms debounce per batch.
- Read-only mode for `VIEWER` accounts.
- Per-server cache: the UI marks data *stale* after 60 seconds and drops the cache after 7 days.
- Structured error mapping (`INSUFFICIENT_LICENSE_TYPE`, `RESOURCE_REACHED_LIMIT`, 401, 429, offline).
- Cursor pagination for the server list (v2, with v1 fallback).

Not in M1 yet (planned for M2+): filter list editor, chip-based user rules editor,
parental schedule, devices CRUD, DoH auth, query log, statistics.

## Running

Requirements: JDK 21, Android SDK (compileSdk 36). The Gradle wrapper is included.

`gradle.properties` deliberately does not store `org.gradle.java.home`, because that path differs
per machine. Set `JAVA_HOME` to JDK 21 before running Gradle, or run the build from Android Studio.

```powershell
.\gradlew.bat assembleDebug          # debug APK
.\gradlew.bat testDebugUnitTest      # JVM unit tests
.\gradlew.bat assembleRelease        # release APK (minify + shrink)
```

Debug APK: `app\build\outputs\apk\debug\app-debug.apk`.

`local.properties` holds `sdk.dir` and is not committed.

## Architecture

```
app/src/main/java/dev/ridho/agdnsc/
├── core/
│   ├── cache/        # JSON cache per server + stale/expiry rules
│   ├── network/      # ApiClient (OkHttp), ApiResult, interceptors, paging, error mapper
│   ├── prefs/        # non-sensitive SharedPreferences
│   └── security/     # ApiKeyVault, KeyStoreVault
├── data/
│   ├── dto/          # kotlinx.serialization DTOs (every field has a default)
│   ├── mapper/       # DTO ⇄ domain, DnsSettingsPatch
│   └── repository/   # SessionRepository, DnsServerRepository
├── domain/model/     # pure domain models
├── feature/          # onboarding, session, home, settings, shell
├── di/AppContainer.kt
└── ui/               # theme + Compose components
```

Key decisions:

- **No Retrofit/Hilt/Room** at this stage; manual DI through `AppContainer`.
- `ignoreUnknownKeys = true` and enums stored as `String?` in DTOs, so new fields or enums
  from the API cannot crash the app.
- A PUT patch contains only the changed fields. **Nested objects are also sent partially**
  (changed subfields only), because API verification showed nested updates are *merged*, not replaced.
  This avoids wiping the parental schedule, the filter list, and unknown future fields.

## Security

- The API key is sent only to `https://api.adguard-dns.io` (HTTPS, cleartext disabled).
- No analytics, crash reporting, or telemetry.
- `allowBackup=false` and `dataExtractionRules` exclude sensitive data.
- The API key is encrypted with a non-exportable key in the Android Keystore.

## Tests

43 JVM unit tests (+1 optional live smoke test) cover:

| Area | Test |
| :--- | :--- |
| Patch builder | 1 toggle → 1 key; nested object sends only changed subfields |
| Mapper | unknown fields, new enums, filter list is not wiped |
| Limits | values above `Int.MAX_VALUE` do not overflow |
| Health audit | score 100 / 75 / 0, rule conflict detection |
| Connection probe | blocked / not blocked / inconclusive via a fake resolver |
| Paging | page merging and repeated cursor guard |
| Cache | stale after 60 s, expired after 7 days, corrupt file |
| API client | 401, 429 + `Retry-After`, field errors, empty 200 on PUT, auth headers |
| Login | correct call order, key saved only on success, 401 saves nothing |
| Server list | v2 404 → v1 fallback |
| Rollback | every field restored exactly, unknown field is safe |
| Debounce | 3 quick changes → 1 execution |
| Read-only | VIEWER and unknown levels cannot change settings |

The live smoke test runs only when `ADGUARD_API_KEY`, `ADGUARD_ACCOUNT_ID`, and `ADGUARD_SERVER_ID`
are set. It sends a no-op patch through the real `DnsServerRepository` and checks that settings
did not change.

Fixtures are in `app/src/test/resources/fixtures/`.

## CI & signing

`.github/workflows/ci.yml` runs `testDebugUnitTest` and `assembleDebug` on every push to `main`
and on every pull request.

A release build is signed only when these environment variables are set:
`AGDNSC_KEYSTORE`, `AGDNSC_KEYSTORE_PASSWORD`, `AGDNSC_KEY_ALIAS`, `AGDNSC_KEY_PASSWORD`.
Without them, `assembleRelease` still runs and produces an unsigned APK.

## API verification

Nine API assumptions were tested against a real **STARTER** account (10 Dec 2026) with
`tools/verify-api.ps1`. Summary:

| # | Assumption | Result |
| :--- | :--- | :--- |
| 1 | Partial PUT | ✅ other fields unchanged |
| 2 | Nested object | ✅ **partial merge**, not replace |
| 3 | Max 5 periods per day | ✅ 6 rejected with `FIELD_REACHED_LIMIT`, 5 accepted |
| 4 | TTL bound | ✅ max **3600** seconds (API schema) |
| 5 | `filter_list` array | ✅ **full replace**; an array without a filter removes it |
| 6 | Empty 200 on PUT | ✅ |
| 7 | Rate limit | ⏳ not triggered in 30 requests; no rate-limit header |
| 8 | VIEWER GET settings | ⏳ needs a shared account |
| 9 | v1 fallback | ✅ still alive |

Other findings: `GET /v1/user` returns `{"email":null}` for API key auth; the owner email is in
`owner_email` on `/v1/accounts`. `access_settings` can be PUT on the STARTER plan, so the paid-plan
gating was removed. Both `periods` and `filter_list` are **array replaces**; a day with
`periods: []` disappears from the response. Full details are in `TECHSPEC-M0-M1.md` §18.

To repeat the verification:

```powershell
pwsh tools/verify-api.ps1 -ApiKey "<API_KEY>" -AccountId <ACCOUNT_ID> -ServerId "<SERVER_ID>" -Write
```

## Documents

- `PRD.md` — product requirements and API mapping.
- `TECHSPEC-M0-M1.md` — technical design, DTOs, test plan, definition of done.
