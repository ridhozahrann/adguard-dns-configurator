# PRD — AdGuard DNS Configurator (Unofficial, Android)

**Document version:** 1.0 (Draft)
**Status:** For review
**Target platform:** Android (API 26+), Material Design 3
**Main integration:** AdGuard DNS User API — `https://api.adguard-dns.io/oapi/v1` & `/oapi/v2`
**Reference product:** `nextdns-configurator` (Kotlin + Jetpack Compose)
**Working name:** AdGuard DNS Configurator

**Final decisions (v1.0):**
- Platform: **Android native — Kotlin + Jetpack Compose + Material 3**.
- Target users: **balanced** — *Simple Mode* as the default, but **full Advanced Mode is part of the MVP**
  (not postponed to v1.1).

> This document is a PRD, not a final technical specification. Plan limits, filter list IDs, and endpoint
> details **are always read from the API at runtime**, never hardcoded, because AdGuard can change them
> at any time (see §8).

---

## 1. Product summary

### 1.1 Problem

AdGuard DNS has a complete public API, but the **only way to manage configuration is the web dashboard**
(`adguard-dns.io/dashboard`), which is heavy on a phone. As a result:

- Changing one toggle (for example, pausing protection) needs a web login → several navigation steps → save.
- Regular users do not understand the difference between **DNS server**, **device**, **filter list**,
  **user rules**, and **access settings** → they fear breaking their internet.
- When a site or app cannot open, there is no quick "why is it blocked → allow it" flow.
- There are no ready-made community presets, no health check, and no configuration backup/restore.
- Family members or team admins have no safe way to grant limited (read-only) access from mobile.

### 1.2 Solution

A lightweight native Android app that manages an **AdGuard DNS account** through the official API:

- **Mobile-first dashboard** for quick toggles, protection status, and plan quota.
- **Safe by default**: plain-language explanations, confirmation for risky actions, optimistic UI + rollback.
- **Troubleshooter**: see the domains blocked recently → allow in 1 tap (compiled automatically into a user rule).
- **Curated presets** (Set & Forget, Strict, Family, Low-blocking) that are non-destructive + Undo.
- **Query log and statistics** with filters, search, and quick actions.
- **Multi-account / multi-DNS-server** with role enforcement (OWNER / ADMIN / VIEWER).
- **JSON backup & restore** of all server configuration + devices.

### 1.3 Why build it now

1. The official API is stable, documented with OpenAPI (`https://api.adguard-dns.io/swagger/openapi.json`),
   and supports API keys (no approval needed).
2. AdGuard does not provide a mobile app to **manage** the AdGuard DNS service
   (AdGuard for Android is an ad blocker/VPN, not a management dashboard).
3. The AdGuard DNS data model (server → device) fits a much simpler UI than the web dashboard.
4. There is room for features the dashboard does not have: presets, health audit, connection check,
   backup/restore, and a "why is this blocked?" flow.

### 1.4 Non-goals

- **NOT** a local VPN / on-device DNS proxy. The app only manages cloud configuration.
  Device DNS activation still uses Android **Private DNS (DoT)** or an official DNS client.
- **NOT** a replacement for AdGuard for Android (ad blocker), AdGuard VPN, or **AdGuard Home** (self-hosted).
- **NOT** billing or purchase of an AdGuard DNS subscription.
- Does not store user DNS traffic, has no third-party analytics, and has no telemetry.

---

## 2. Data model & API context (most important)

### 2.1 Hierarchy

```
Account
  └── DNS Server (profile/settings)  — limited by plan (Starter/PERSONAL/TEAM/ENTERPRISE)
        └── Device (physical device) — has its own settings (protection_enabled, DoH auth)
Query Log & Stats  → account level (can be filtered per DNS server / device)
```

**UX implication:** the user must always know "which server am I configuring" and
"does this device get the effect or not". The TopAppBar must have a persistent **server switcher**.

### 2.2 Authentication

| Method | Header | Status |
| :--- | :--- | :--- |
| **API key** (recommended for the MVP) | `Authorization: ApiKey {key}` | Available to all users |
| Access token (OAuth password/refresh) | `Authorization: Bearer {token}` | Needs account credentials; not used in the MVP |
| Authorization Code + PKCE | `Bearer` | **Needs AdGuard B2B approval** (`b2b@adguard.com`) → P2 |

> API keys are created and revoked in the dashboard: *User preferences → API keys*. The app must not
> store the user email/password in any form.

### 2.3 Headers & pagination

- `X-Account-Id` (optional header) → for shared accounts. Account list: `GET /oapi/v1/accounts`.
- Cursor-based pagination (`cursor`, `limit`) → response `{ items, navigation }`.
- `Accept-Language` is sent so built-in (INTERNAL) filter lists appear localised.
- There is no ETag or conditional request → use a local cache with a TTL.
- **Spec version when this PRD was written: `v1.17.4` (30 Oct 2026).** Source: official Overview, Reference,
  and Changelog (`https://adguard-dns.io/kb/private-dns/api/changelog/`). The API evolves quickly
  (v1.0 Feb 2022 → v1.17.4), so treat the version as something to handle, not to assume.

### 2.3.1 Release schedule & constraints confirmed by the changelog

| API behaviour | Product implication |
| :--- | :--- |
| Parental schedule: **max 5 periods per day**, **inclusive** `[start,end]` bounds, **periods may not overlap or touch**, **no period across midnight**, `start ≤ end` | The schedule UI **must not** offer "20:00–06:00". For night hours, the user creates 2 periods (20:00–23:59 and 00:00–06:00) — or the app splits them automatically and explains. "All day" = `00:00–23:59`. Validate on the client; do not wait for a 400. |
| `periods: []` = a day without blocking; `enabled`/`from_time`/`to_time` are **deprecated** (since v1.17) | Never write deprecated fields on PUT; read them only as a fallback. |
| `detect_doh_auth_only = true` is **rejected with 400** when the device has no DoH password; `dns_over_https_with_auth_url` is `null` until DoH auth is enabled (v1.17.1) | UI flow: enable DoH auth (POST `doh_password`) **first**, then allow `detect_doh_auth_only`. Explain the order. |
| Counters use `long` (v1.9) | Do not use `Int` for `queries`, `blocked`, `used` — they can overflow on large accounts. |
| `GET /oapi/v1/stats/filter_lists` & `/oapi/v2/filter_lists` (v1.17.3) | Show "which filter blocks the most" on the Statistics screen. |
| `timespan` for all stats + query log (v1.17.4) | Send `timespan` only (simpler); without `timespan`, `time_from_millis` & `time_to_millis` are **required**. Reversed bounds → 400. When paginating with a cursor, send `timespan` again so the window stays consistent. |
| Multi-account + `x-required-account-access-level` (v1.17.2) | Actions that need ADMIN/OWNER are disabled for VIEWER **before** the request, not only through a 403. |
| API key (v1.11), PKCE (v1.13) | API key is the main path; PKCE still needs a `client_id` from B2B approval. |

### 2.4 Important deprecation

`GET /oapi/v1/devices` and `GET /oapi/v1/dns_servers` are **deprecated and scheduled for removal in January 2027**.
Use **`GET /oapi/v2/devices`** and **`GET /oapi/v2/dns_servers`** from day one. Details:

- v1 GET = unpaginated list (legacy), v2 GET = **paginated + search + filter**.
- Create/update/delete operations are still on v1 (`POST/PUT/DELETE /oapi/v1/devices/{id}`,
  `/oapi/v1/dns_servers/{id}`).
- If the API changes: automatic fallback v2 → v1 on 404/410, and show a banner "A new API version is available".

### 2.5 Quota & plan gating

- `GET /oapi/v1/account/limits` → `{ requests, devices, dns_servers, user_rules, access_rules, dedicated_ipv4 }`,
  each `{ limit, used }`.
- `GET /oapi/v1/account/license` → `{ license_type: STARTER|PERSONAL|TEAM|ENTERPRISE, status, expiration_date }`.
- `GET /oapi/v1/accounts/{...}` → `access_level: OWNER|ADMIN|VIEWER` (VIEWER = read-only).

**UI rules:** features that the plan does not support are **hidden or disabled with a clear reason**
("Needs the Personal plan"), not left to produce a raw 403 error. Remaining quota is shown on Home.

**error_code → UX mapping (from the `ErrorCodes` schema):**

| `error_code` | Meaning | UI action |
| :--- | :--- | :--- |
| `INSUFFICIENT_LICENSE_TYPE` | Feature not available on this plan | Disable the feature + plan label, no retry |
| `RESOURCE_REACHED_LIMIT` | Resource limit (device/server) reached | "Quota full" dialog + used/limit info |
| `FIELD_REACHED_LIMIT` | `user_rules` / `access_rules` limit reached | Rule counter + point the user to delete a rule |
| `TOO_MANY_REQUESTS` | Rate limit | Backoff + show "try again in Xs" |
| `ACCESS_FORBIDDEN` | VIEWER / no account access | Read-only mode banner |
| `FIELD_REQUIRED` / `FIELD_WRONG_VALUE` | Server validation | Inline error on the related field (`fields[]`) |
| `CUSTOM_FILTER_SOURCE_UNREACHABLE` | Custom filter source is down | Show sync status, do not crash |

---

## 3. Personas & user stories

| Persona | Main need | Example story |
| :--- | :--- | :--- |
| **Regular user / family** | Understands the impact of settings, afraid of breaking the internet | "I want to block adult content for my child, but WhatsApp must keep working." |
| **Home/office admin** | Manages several servers and devices, needs backup | "I want to copy my home server settings to the office server." |
| **Power user** | Full control, logs, statistics | "Show the domains blocked in the last hour, then allow one of them." |

---

## 4. UX principles (anti-overthinking)

1. **One screen = one decision.** Home only contains: protection status, quota, health score, quick actions.
2. **Human language + real impact.** Every toggle has 1 line "what this is" and 1 line "the risk".
3. **Simple Mode vs Advanced Mode.**
   - *Simple*: protection, main filter lists, parental on/off, safebrowsing, blocking mode.
   - *Advanced*: access settings, raw user rules, TTL, DoH auth, dedicated IP, custom blocking IP.
4. **Optimistic UI + rollback.** The switch changes instantly; if the PUT fails → revert + Snackbar `Undo/Retry`.
5. **Confirmation only for risky actions** (turn protection off, delete server/device, clear log, enable
   broad service blocking). Do not add a dialog to everything.
6. **Non-destructive.** Toggle off ≠ delete. Presets do not delete user rules unless explicitly asked.
7. **Always undoable.** Every large mutation has Undo or a snapshot before the change.

---

## 5. Scope

> Because the v1.0 target is **balanced**, the MVP covers *Simple* **and** *Advanced* fully.
> The Simple/Advanced split is only about **presentation**, not about postponed features.

| Area | MVP (v1.0) | v1.1 | v2.0 (optional) |
| :--- | :--- | :--- | :--- |
| Auth & accounts | API key (Keystore), multi-account, read-only role | OAuth password/refresh | OAuth PKCE (if B2B approves) |
| DNS server | List, select, rename, create, delete, duplicate configuration | — | — |
| Protection | Hero toggle per server + device toggle | Widget / quick settings tile | Wear OS tile |
| Settings | **All** server toggles (privacy, safebrowsing, blocking mode, TTL, logging, access settings, raw user rules) | Import/export + diff | Sync across devices |
| Filter lists | Filter list (INTERNAL+CUSTOM), enable/disable per server, search, metadata | Preset-based recommendations | Update custom source |
| User rules | **Both** chip mode **and** full rule editor + validation + guardrails | Bulk import TXT | Sync with a gist/GitHub |
| Parental | Enable, adult, safe search, services, weekly schedule | Saved schedule profiles | — |
| Access settings | Allowed/blocked clients (IP/CIDR/ASN), block scanners, blocked domain rules | ASN lookup validation | — |
| Devices | List (paginated, search), create/edit/delete, protection, copy DoH/DoT/DoQ, DoH auth + password, iOS mobileconfig, dedicated IPv4 | QR pairing | — |
| Query log | List + filters by status/device/category/company/country + search + cursor pagination, clear log, allow/block action | Live streaming (needs validation) | — |
| Stats | Timespan, total/blocked/queries, top domain/device/company/category/country, time series | Interactive chart | CSV export |
| Preset | 4 built-in presets (bundled) + diff preview + Undo | GitHub sync (ETag) | — |
| Backup | JSON export/import + diff preview + snapshot rollback | Optional file encryption | Automatic snapshots |
| App | en + id, light/dark/dynamic color, update checker, optional biometrics | More themes | — |

---

## 6. Feature details

### 6.1 Onboarding & authentication

**FR-A1** The welcome screen explains: this app configures **the cloud**, not a VPN; device DNS is set
through Private DNS. Button "Open the dashboard to create an API key" (deep link to
`https://adguard-dns.io/en/dashboard/user-settings/api-keys`).

**FR-A2** API key input → validate with `GET /oapi/v1/user` + `GET /oapi/v1/account/license`.
Specific error messages: 401 (wrong key), 403 (access denied), offline, 429.

**FR-A3** The key is stored in the **Android Keystore (AES-256-GCM)**, never logged, never sent
to any host other than `api.adguard-dns.io`. The "Delete key & sign out" option clears the whole cache.

**FR-A4** After login: load accounts (`/accounts`), DNS servers (v2), limits, license → pick the server
with `default: true`, or the first server.

### 6.2 Navigation shell

`NavigationBar` with 4 destinations: **Home · Log · Devices · Settings**.
Server switcher + Simple/Advanced indicator in the `TopAppBar`. Tablet → `NavigationRail`.
Global banner when: VIEWER (read-only), plan expired, quota > 90%, offline/stale cache.

### 6.3 Home — "Calm Protection"

| Element | API source | Notes |
| :--- | :--- | :--- |
| Hero protection card | `DNSServerSettings.protection_enabled` | Big switch; when off, show a red banner + "Turn on again" |
| Monthly quota | `account/limits.requests {used, limit}` | Linear progress, amber > 80%, red > 95% |
| Plan badge | `account/license.license_type` | STARTER is marked "Free" |
| Health score 0–100 | local aggregation (see below) | "Fix" button per finding |
| Connection check | system resolver + check | "DNS active / not active / uncertain" |
| Preset summary | bundled catalog | 4 preset chips + "See details" |
| Quick actions | — | "Block a domain", "Clear log", "Copy server DoH" |

**Health audit (local, deterministic rule engine):**

| Check | Weight | 1-tap fix |
| :--- | :--- | :--- |
| Server protection ON | 25 | PUT settings |
| At least 1 active filter list | 20 | enable the AdGuard DNS filter |
| Safebrowsing ON (dangerous domains) | 15 | PUT safebrowsing |
| Blocking mode ≠ NONE | 10 | set NULL_IP |
| No conflicting user rules | 10 | open the editor |
| At least 1 connected device | 10 | add a device |
| Logging/IP log matches the privacy preference | 10 | open settings |

**Connection check (honest about its limits):** resolve 3 test domains (for example `doubleclick.net`,
`ads.google.com`, `googleads.g.doubleclick.net`) with the system resolver. Classification:
NXDOMAIN / 0.0.0.0 / :: → *blocked*; normal IP → *not blocked*; mixed/timeout → *uncertain*.
Show a note: DoH in the browser, a VPN, or per-app DNS can change the result.

### 6.4 Server settings

Grouped cards, each item with a `Switch`/`Dropdown` + impact subtitle:

- **Protection:** `protection_enabled`, `block_ttl_seconds` (0–3600), `ip_log_enabled`.
- **Privacy:** `block_chrome_prefetch`, `block_firefox_canary`, `block_private_relay`.
- **Auto-connect:** `auto_connect_devices_enabled` (allow devices to auto-connect through a link) — shown as
  an advanced toggle with a risk explanation.
- **Safebrowsing:** `enabled`, `block_dangerous_domains`, `block_nrd`, `homoglyph_protection_enabled`,
  `typosquatting_protection_enabled`, `blocking_mode_settings`.
- **Blocking mode:** `NONE | NULL_IP | REFUSED | NXDOMAIN | CUSTOM_IP` (+ custom IPv4/IPv6, IP validation).
- **User rules:** `user_rules_settings { enabled, rules[] }`.
- **Access settings:** `enabled`, `allowed_clients[]`, `blocked_clients[]`, `block_known_scanners`,
  `blocked_domain_rules[]`.

**FR-S1** All updates use `PUT /oapi/v1/dns_servers/{id}/settings` with a **partial payload**
(only changed fields) + optimistic UI + rollback.
**FR-S2** 350 ms debounce per field; combine consecutive changes into one PUT.
**FR-S3** Do not hard-gate features by plan. `access_settings` turned out to be accepted on the
STARTER plan; if the API refuses, show the message from `INSUFFICIENT_LICENSE_TYPE`. Custom blocking IP
follows the API validation.

### 6.5 Filter lists

- Source: `GET /oapi/v2/filter_lists` (INTERNAL + CUSTOM, `type`, `rules_count`, `categories`, `tags`).
- Active state: `DNSServerSettings.filter_lists_settings.filter_list[{filter_id, enabled}]` + the global `enabled`.
- UI: `SearchBar`, category `FilterChip`, item with a switch; `CUSTOM` badge, short `rules_count`
  (1.2K, 45K), relative `time_updated`.
- Toggle per item → PUT the whole array (the field is an array), merge on the client so other filters
  are not removed. Global `enabled` OFF → show the banner "All filters are off".
- **Not available through the API:** creating or editing custom filter lists (read-only) → mark it clearly.
- Localisation: send `Accept-Language: id-ID` so INTERNAL filter names/descriptions match the language.

### 6.6 User rules (allow/block domain) — the main differentiator

AdGuard DNS does **not** have a separate denylist/allowlist endpoint; everything is in **AdBlock rule syntax**
under `user_rules_settings.rules` (for example `||ads.example.com^`, `@@||site.com^`, `@@||site.com^$important`).

**FR-R1** Two UI modes:
1. **Chip mode (default, friendly):** a list of domains with a *Block/Allow* switch. The app compiles
   to a rule (`||domain^` to block, `@@||domain^` to allow) and keeps the origin mapping so round-trips stay stable.
2. **Editor mode (advanced):** monospace textarea, light syntax highlighting, per-line validation.

**FR-R2** Validation: domains (including wildcard/`*`), comments (`!`), cosmetic rules marked "not supported by DNS".
Show inline errors; never send an invalid payload.

**FR-R3** Guardrails for important domains (like in the NextDNS reference): a special confirmation before blocking
WhatsApp/Google/banking/AdGuard domains themselves; a trade-off warning when allowing shared ad domains
(for example `doubleclick.net`).

**FR-R4** Conflict detection: a block and an allow rule for the same domain → "Conflict" badge, with an explanation
of who wins (allow rules usually win; still show it for transparency).

**FR-R5** The rule limit is read from `limits.user_rules` → counter "12 / 100 rules".

### 6.7 Parental control

`parental_control_settings`: `enabled`, `block_adult_websites_enabled`, `engines_safe_search_enabled`,
`youtube_safe_search_enabled`, `blocked_services[{id, enabled}]`, `screen_time_schedule`.

- Service list: `GET /oapi/v1/web_services` (id, name, icon_svg) → render the SVG icon with an initial fallback.
- Schedule: weekly editor (`daily_schedule[]`: `day_of_week`, `periods[{start:{hours,minutes}, end:{...}}]`).
  **API constraints (confirmed by the v1.17 changelog):**
  - At most **5 periods per day**.
  - **Inclusive** bounds `[start,end]`; periods **may not overlap** and **may not touch**
    (for example 08:00–12:00 then 12:00–15:00 is rejected).
  - **No period across midnight**; `start` may not be greater than `end`.
  - `periods: []` = a day without blocking. "Block all day" = one period `00:00–23:59`.
  - `enabled`, `from_time`, `to_time` are **deprecated** → do not send them on PUT; read them only as a fallback.
- **Required UX:** if the user picks a night range (for example 20:00–06:00), the app **splits it automatically**
  into `20:00–23:59` + `00:00–06:00` on the same day, with the preview "split into 2 periods (AdGuard limit)".
  Never let the request fail with a 400.
- Material 3 time picker, overlap and order validation on the client, compact per-day preview.
- The "Block all services" action needs confirmation (large impact).

### 6.8 Devices

List: `GET /oapi/v2/devices?cursor&limit&search&dns_servers` (newest first).

Device card: name, type (`WINDOWS|ANDROID|MAC|IOS|LINUX|ROUTER|SMART_TV|GAME_CONSOLE|UNKNOWN`),
protection status, related DNS server.

Device detail:
- **Connection:** copy DoH/DoT/DoQ (`dns_addresses.*`), copy the auth URL, Android Private DNS note
  (`dns_over_tls_url`), "Open network settings" button.
- **Protection:** `PUT /oapi/v1/devices/{id}/settings` — `protection_enabled`, `detect_doh_auth_only`.
- **DoH auth:** POST/DELETE `/devices/{id}/doh_password`, PUT `/devices/{id}/doh_password/reset`.
  The password is shown once (blurred + reveal button), never cached.
  **Required order:** enable the password first → only then allow `detect_doh_auth_only`
  (otherwise the API returns `400`). `dns_addresses.*_with_auth_url` is `null` until DoH auth is enabled —
  show the "not enabled yet" state, not an empty URL.
- **iOS profile:** download `doh.mobileconfig` / `dot.mobileconfig` through `ACTION_CREATE_DOCUMENT` + the share sheet.
- **Dedicated IPv4 (paid):** `GET /devices/{id}/dedicated_addresses`, POST/DELETE
  `/devices/{id}/dedicated_addresses/ipv4`; shown from `account/limits.dedicated_ipv4`.
- **Edit/delete:** `PUT/DELETE /oapi/v1/devices/{id}`; deletion needs confirmation + a statement of consequences.

**FR-D1** Create device: pick `dns_server_id` + `name` + `device_type` (default ANDROID). Validate the
`limits.devices` limit before sending; when full, show an upgrade info CTA (no checkout link).
**FR-D2** Empty state with 3-step instructions ("Create device → copy DoT → paste it in Private DNS").

### 6.9 Query log

`GET /oapi/v1/query_log?timespan=LAST_HOUR_24&...&limit&cursor`.

- Each item shows: domain, relative time, device, status (`filtering_info.filtering_status`), source
  (`filtering_type`: FILTERS / USER_FILTER / SAFEBROWSING / PARENTAL_* / TYPOSQUATTING / …), category,
  company, country, DNSSEC.
- Filters: status (BLOCKED/ALLOWED/MODIFIED/ALL), device, category, company, country, domain search.
  Parameters are sent as lists — **the same filters must be sent again on every cursor page**.
- Timespan: 1 hour, 24 hours, 7 days, 30 days, 90 days (plan dependent; on 403 → show a retention notice).
- Pagination: infinite scroll with `cursor`; pull-to-refresh resets the cursor.
- Row actions: **Allow** / **Block** → add a user rule (with confirmation, because it affects all devices
  on the server) + Undo.
- Clear log: `DELETE /oapi/v1/query_log` + double confirmation (destructive and cannot be undone).

### 6.10 Statistics

Endpoints: `/stats/time`, `/stats/domains`, `/stats/devices`, `/stats/companies`,
`/stats/companies/detailed`, `/stats/categories`, `/stats/countries`, `/stats/filter_lists`,
`/stats/blocked_parental_categories`.

- Summary: `queries`, `blocked`, `companies` (from `QueriesStats`).
- Timeline: lightweight bar/line chart (Compose Canvas, no heavy library), buckets from `time_millis`.
- Ranking list: top 10 domains/devices/companies/categories/countries with proportional bars + drill-down filter.
- Global filters (server/device/country) stay in sync with the Log screen.
- All data is cached per (timespan, filter) with a 60 second TTL.

### 6.11 Curated presets

Stored as a **bundled JSON catalog** (`presets.json`) + app version; v1.1 can sync from GitHub.

| Preset | Contents (summary) | Target |
| :--- | :--- | :--- |
| **Set & Forget** | Protection ON, AdGuard DNS filter + low-breakage community filters, safebrowsing ON, blocking NULL_IP, parental OFF | New users |
| **Strict** | + aggressive filters, NRD, typosquatting, homoglyph | Power users |
| **Family** | + adult block, safe search, block selected services, schedule | Families |
| **Low-blocking / Gaming** | Minimal filters, NRD OFF, allowlist for games/voice | Gamers |

**FR-P1** Reference filters **by name/tag**, never by hardcoded ID; resolve them at apply time.
If a filter is unavailable → partial apply + report "3 of 4 filters applied".
**FR-P2** Before apply: diff dialog ("+5 changes, -1 change"), save a snapshot, then PUT.
**FR-P3** 1-tap Undo (restore the snapshot) during the session.
**FR-P4** By default, do not delete user rules; the "clear extra rules" option is advanced only.

### 6.12 Backup & restore (JSON)

Schema:

```json
{
  "app": "adguard-dns-configurator",
  "schema_version": 1,
  "exported_at": "2026-01-01T00:00:00Z",
  "license_type": "PERSONAL",
  "servers": [
    { "name": "...", "is_source_default": true, "settings": { "...": "DNSServerSettings" } }
  ],
  "devices": [
    { "name": "...", "device_type": "ANDROID", "server_name": "...", "settings": { "...": "DeviceSettings" } }
  ]
}
```

- Does **not** include the API key, DoH password, or internal IDs (IDs are remapped on import).
- Import: file picker / paste JSON → schema validation → **diff preview** → sequential execution with progress
  + retry per step; automatic snapshot rollback if more than 50% of the steps fail.
- The export contains a warning that the file holds sensitive configuration (not credential secrets).

### 6.13 App settings

- Simple/Advanced mode, show experimental features.
- Language (en/id, follow the system), theme (System/Light/Dark), Dynamic Color (Android 12+), monochrome icon.
- Manage the API key, active account, clear cache.
- Update checker (GitHub Releases + SHA-256), license info & disclaimer.
- Optional biometric lock when opening the app.

---

## 7. API → UI module mapping

| Module | Endpoint | Main fields | M3 component |
| :--- | :--- | :--- | :--- |
| Login | `GET /oapi/v1/user`, `/account/license` | email, license_type | `OutlinedTextField`, `Button`, `Snackbar` |
| Shell/account | `GET /oapi/v1/accounts` | account_id, access_level | `DropdownMenu`, `AssistChip` |
| Server list | `GET /oapi/v2/dns_servers` | id, name, default, devices_count | `ListItem`, `RadioButton` |
| Server CRUD | `POST/PUT/DELETE /oapi/v1/dns_servers` | name | `AlertDialog` |
| Settings | `GET/PUT /oapi/v1/dns_servers/{id}/settings` | all fields §6.4 | `Card`, `Switch`, `SegmentedButton` |
| Filter lists | `GET /oapi/v2/filter_lists` + settings | filter_id, type, rules_count | `SearchBar`, `FilterChip` |
| User rules | settings `user_rules_settings` | rules[] | `TextArea`, `Chip`, `Badge` |
| Parental | settings `parental_control_settings`, `GET /web_services` | services, schedule | `Switch`, `TimePicker`, `Dialog` |
| Access | settings `access_settings` | clients[], domain rules | `TextField` + validation |
| Devices | `GET /oapi/v2/devices`, `POST /oapi/v1/devices` | name, type, dns_addresses | `LazyColumn`, `FAB` |
| Device detail | `GET/PUT /devices/{id}/settings`, `doh_password`, `mobileconfig` | protection, DoH URL | `Card`, `Button`, copy chip |
| Query log | `GET /oapi/v1/query_log` | domain, time, filtering_info | `ListItem`, `FilterChip`, status pill |
| Stats | `/stats/*` | QueriesStats | Canvas chart, ranking rows |
| Limits | `GET /account/limits` | used/limit | `LinearProgressIndicator` |
| Backup | client-side | JSON | file picker, `AlertDialog` diff |

---

## 8. Future-proofing & API resilience

1. **Defensive parsing:** `ignoreUnknownKeys = true`, every non-essential field nullable + default.
2. **Dynamic boolean discovery:** a new boolean key in settings that is not in the catalog → render it under
   "New feature detected" and send it back with its real name.
3. **Separate catalog** (`settings_catalog.json`): title, description, risk level, simple/advanced,
   plan gating, order. Can be updated without an app release (v1.1: remote catalog).
4. **Versioning:** check the v2 path first; 404/410 → fall back to v1; if v1 is gone → ask the user to update the app.
5. **Plan-aware:** every feature is read from `license_type` + `limits`, never hardcoded.
6. **Graceful degradation:** 429 → backoff + `Retry-After`; 5xx → stale cache + "data may be outdated" banner;
   offline → read-only from cache.
7. **API key expiry/revoke:** detect 401 → re-login flow without deleting local data.
8. **Changelog watch:** monitor `https://adguard-dns.io/api/CHANGELOG.md` (raw markdown, also used by the KB site).
   Minimum target: check on every app release + subscribe to the RSS/commit feed. Every new deprecation is recorded
   in the backlog (real examples: `device_ids`, `safebrowsing_enabled`, `from_time/to_time`).
9. **Deprecated fields:** `DNSServer.device_ids` (removed Jan 2027) — do not use it to count devices;
   use `devices_count`.

---

## 9. Non-functional requirements

| Aspect | Target |
| :--- | :--- |
| APK size | < 4 MB (R8 + resource shrinking) |
| Cold start | < 1.2 s (mid-range) |
| Permissions | Only `INTERNET` + `ACCESS_NETWORK_STATE` |
| Security | HTTPS-only (`usesCleartextTraffic=false`), `allowBackup=false`, key in Keystore, no credential logs |
| Privacy | No analytics/crash SDK from third parties; no host other than `api.adguard-dns.com` (+ GitHub for updates) |
| Accessibility | 48dp touch targets, WCAG AA contrast, 200% font scale support, TalkBack labels |
| i18n | English + Bahasa Indonesia (MVP), string resources, RTL-safe |
| Offline | Cache the last settings & log (Room/DataStore + TTL) |
| Rate limit | Per-field debounce, single-flight per endpoint, exponential backoff |

---

## 10. Architecture & tech stack

| Layer | Technology |
| :--- | :--- |
| Language | Kotlin, Coroutines, `StateFlow`/`SharedFlow` |
| UI | Jetpack Compose, Material 3, Dynamic Color, Compose Canvas for charts |
| Networking | OkHttp, `kotlinx.serialization` |
| Storage | Android Keystore (AES/GCM/NoPadding), DataStore/Room for cache |
| DI | Hilt (or manual DI to keep the APK small) |
| Testing | JUnit, Turbine, MockWebServer (fixtures from the OpenAPI spec), screenshot tests |
| Build/CI | Gradle KTS, GitHub Actions, R8, signing via secrets |

Module structure (single module + packages):
`core/{network,keystore,model,catalog}` · `data/{repository,cache}` · `feature/{onboarding,home,settings,filters,rules,parental,access,devices,logs,stats,presets,backup,settingsApp}` · `ui/theme`.

Principles: one repository per resource, `Result`-based error model, no business logic in a Composable.

---

## 11. Testing

- **Contract tests:** JSON fixtures from the real spec; make sure new or changed fields do not crash.
- **Pagination:** cursor, filters repeated per page, reset on refresh.
- **Schedule:** inclusive bounds, max 5 periods, touching periods rejected, **automatic night split**,
  all-day `00:00–23:59`, save/load round-trip without deprecated fields.
- **DoH auth ordering:** `detect_doh_auth_only` without a password must be prevented in the UI (not a 400).
- **Cursor + timespan:** the time window stays consistent across statistics pages.
- **`long` counters:** parsing numbers above `Int.MAX_VALUE` does not overflow.
- **Rule compiler:** `domain → rule → domain` round-trip; invalid rules rejected; conflicts detected.
- **Optimistic rollback:** a failed/timeout PUT restores the exact state.
- **Plan gating:** no hard gating; `INSUFFICIENT_LICENSE_TYPE` maps to a message. All actions disabled for VIEWER.
- **Backup:** corrupt/different-version/foreign-ID files → clear message, no partial change without a report.
- **Security:** the key is not in logs or cache files; the app screenshot is masked in the background (optional FLAG_SECURE).

Target: ≥ 80% coverage on the repository/rule engine layers; ≥ 100 unit tests.

---

## 12. Success metrics

- Time to turn protection off after the app opens: **< 5 seconds**.
- Time from "domain blocked → allowed": **< 15 seconds**.
- Zero crashes when the API adds a new field (test with a "future" fixture).
- 100% of destructive actions have confirmation or undo.
- Mutation error ratio (PUT failures that are not rolled back): **0**.
- D7 retention for users who finish onboarding: target ≥ 30%.

---

## 13. Risks & mitigation

| Risk | Impact | Mitigation |
| :--- | :--- | :--- |
| API v1 devices/dns_servers removed Jan 2027 | Old app breaks | Use v2 from the start + fallback + update banner |
| OAuth PKCE needs B2B approval | Login feels "manual" | MVP API key + dashboard deep link; apply for PKCE if needed |
| Undocumented rate limit | Toggle fails | Debounce, single-flight, backoff, mutation queue |
| Confusing plan gating | Angry users | Show the reason + plan badge; no raw errors |
| Community filter list IDs change | Preset fails | Resolve by name/tag + partial apply + report |
| Complex rule syntax | Users misconfigure | Chip mode by default, validation, critical-domain guardrails |
| Large query log | Slow app | Cursor pagination, cache, 100 items by default |
| "AdGuard" trademark | Play Store rejection / takedown | Neutral name, "not affiliated" disclaimer, no AdGuard logo, GitHub/F-Droid distribution |

---

## 14. Roadmap (indicative)

| Milestone | Contents | Estimate |
| :--- | :--- | :--- |
| **M0 — Foundation** | Project setup, API client, auth, keystore, models + fixture tests | 1 week |
| **M1 — Read & Toggle** | Login, account/server switcher, Home, settings toggles with rollback, limits/license | 2 weeks |
| **M2 — Content control** | Filter lists, user rules (chip + full editor), parental + schedule, safebrowsing, access settings | 3 weeks |
| **M3 — Devices & insight** | Devices CRUD, DoH/DoT/DoQ, DoH auth, mobileconfig, dedicated IPv4, query log, stats, clear log | 3 weeks |
| **M4 — Polish & advanced** | Presets, health audit, connection check, backup/restore, Simple/Advanced toggle, i18n, a11y, biometrics | 2 weeks |
| **M5 — Stabilisation** | CI + release signing, 100+ unit tests, docs/GitHub Pages, first release | 1–2 weeks |

Indicative total: **±12–13 weeks** for 1 part-time developer (MVP with full simple + advanced).

---

## 15. Open decisions (remaining, needed before release)

1. **Distribution & name:** GitHub Releases + Obtainium (safe from trademark claims) vs Play Store (needs a neutral
   name & policy)? → recommendation: GitHub Releases first, Play Store later under a non-"AdGuard" name.
2. **Language:** id + en (recommended), or id only for v1?
3. **Presets:** bundled only (offline, simple) or live GitHub sync like the NextDNS reference?
4. **OAuth:** API key only, or apply for B2B to get PKCE (smoother login experience)?

**Already decided:** stack = Kotlin + Compose; target users = balanced (Simple default + full Advanced).

---

## 16. Appendix — endpoint summary

**Auth & account**
`GET /oapi/v1/user` · `GET /oapi/v1/accounts` · `GET /oapi/v1/account/limits` · `GET /oapi/v1/account/license` ·
`POST /oapi/v1/oauth_token` · `POST /oapi/v1/revoke_token`

**DNS server**
`GET /oapi/v2/dns_servers` (cursor, limit, search, dns_servers) · `POST /oapi/v1/dns_servers` ·
`GET|PUT|DELETE /oapi/v1/dns_servers/{id}` · `GET|PUT /oapi/v1/dns_servers/{id}/settings`

**Device**
`GET /oapi/v2/devices` (cursor, limit, search, dns_servers) · `POST /oapi/v1/devices` ·
`GET|PUT|DELETE /oapi/v1/devices/{id}` · `GET|PUT /oapi/v1/devices/{id}/settings` ·
`GET /oapi/v1/devices/{id}/dedicated_addresses` · `POST|DELETE /oapi/v1/devices/{id}/dedicated_addresses/ipv4` ·
`GET /oapi/v1/devices/{id}/doh.mobileconfig` · `GET /oapi/v1/devices/{id}/dot.mobileconfig` ·
`POST|DELETE /oapi/v1/devices/{id}/doh_password` · `PUT /oapi/v1/devices/{id}/doh_password/reset`

**Content & policy**
`GET /oapi/v2/filter_lists` · `GET /oapi/v1/web_services` · `GET /oapi/v1/parental_control_categories` ·
`GET | POST /oapi/v1/dedicated_addresses/ipv4`

**Log & statistics**
`GET|DELETE /oapi/v1/query_log` · `GET /oapi/v1/stats/time` · `/stats/domains` · `/stats/devices` ·
`/stats/companies` · `/stats/companies/detailed` · `/stats/categories` · `/stats/countries` ·
`/stats/filter_lists` · `/stats/blocked_parental_categories`

**Enums & important values**
`ConnectDeviceType`: WINDOWS, ANDROID, MAC, IOS, LINUX, ROUTER, SMART_TV, GAME_CONSOLE, UNKNOWN
`BlockingMode`: NONE, NULL_IP, REFUSED, NXDOMAIN, CUSTOM_IP
`StatsTimespan`: LAST_HOUR_1, LAST_HOUR_24, LAST_DAYS_7, LAST_DAYS_30, LAST_DAYS_90
`CategoryType`: ADS, TRACKERS, SOCIAL_MEDIA, CDN, OTHERS
`AccountAccessLevel`: OWNER, ADMIN, VIEWER
`DNSLicenseType`: STARTER, PERSONAL, TEAM, ENTERPRISE
`FilteringActionSource`: FILTERS, USER_FILTER, SAFEBROWSING, PARENTAL_*, NEWLY_REGISTERED_DOMAINS,
TYPOSQUATTING, HOMOGLYPH

---

*AdGuard DNS Configurator is an independent project and is not affiliated with, sponsored by, or endorsed by
AdGuard Software Ltd. "AdGuard" is a trademark of its owner.*
