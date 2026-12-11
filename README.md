<div align="center">

# AdGuard DNS Configurator

**A native Android client for managing [AdGuard DNS](https://adguard-dns.io/) servers, presets, filters, devices, and logs via the official API.**

Built with **Kotlin**, **Jetpack Compose**, and **Material Design 3**. Designed to make DNS protection, troubleshooting, and server management clear and safe from your phone — with zero VPN overhead.

<p>
  <a href="https://github.com/ridhozahrann/adguard-dns-configurator/releases/latest">
    <img src="https://img.shields.io/github/v/release/ridhozahrann/adguard-dns-configurator?style=for-the-badge&logo=android&color=2E7D32" alt="Latest Release" />
  </a>
  <a href="https://github.com/ridhozahrann/adguard-dns-configurator/actions/workflows/ci.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/ridhozahrann/adguard-dns-configurator/ci.yml?branch=main&style=for-the-badge&logo=githubactions&label=CI" alt="CI Status" />
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-Compose%20M3-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin & Compose M3" />
</p>

<p>
  <a href="#key-features">Features</a> •
  <a href="#community-presets">Presets</a> •
  <a href="#security--architecture">Security &amp; Architecture</a> •
  <a href="#getting-started">Getting Started</a> •
  <a href="#credits--acknowledgements">Credits</a>
</p>

</div>

---

> [!NOTE]
> Not affiliated with AdGuard. This app configures your **AdGuard DNS cloud servers** via the official AdGuard DNS API (`https://api.adguard-dns.io/oapi/`). It is **not a VPN** and does not alter your Android device DNS automatically; device encryption continues to use native Android **Private DNS (DoT)** or DoH/DoQ.

---

## Key Features

### 1. Home Dashboard & Health Audit
- **Protection, Quota & Freshness:** Toggle server protection, inspect monthly request quota, see when data was last refreshed, and pull down to refresh. The dashboard reloads automatically after settings change on another screen, so the health score never shows stale values.
- **Quick Actions:** One-tap access to Presets, Filters, User Rules, Devices, Stats, and Query Log, without digging through tabs.
- **Configuration Health Audit (`0–100`):** Audits core protection, active filters, Safe Browsing, blocking mode, User Rules conflicts, connected devices, and request quota — plus deep advisory checks for disabled User Rules, iCloud Private Relay parental bypass, excessive active filter lists, overlapping filter families (e.g. HaGeZi Pro + Pro++), very high active rule counts for your tier, and User Rules approaching your tier limit, complete with **1-tap Fix** buttons. The dashboard shows the top 3 findings with a **See all** expansion.
- **Predictable Navigation:** Android back returns one level (dialog → sub-page → tab), and tab/page state survives rotation.
- **Multi-Server & Account Support:** Switch between accounts and servers, create or duplicate servers, with automatic read-only enforcement for Viewer accounts.

### 2. Community-Inspired Presets
Switch between curated preset styles with an expandable **"Why these filters?"** breakdown, a live **diff preview** (including matched/missing filters and tier-aware rule-count warnings), and **Undo** support:

| Guide | Presets | Focus |
| :--- | :--- | :--- |
| **yokoffing-style** | **Set & Forget** · **Balanced** · **Strict** | Tiered blocking using AdGuard DNS filter, HaGeZi (Pro / Pro++ / Threat Intelligence), and Phishing Army, plus Safe Browsing and browser telemetry toggles. |
| **khanh-style** | **Phone & Laptop** · **Home & PC** · **Office** | Scenario-based daily-driver setups built on HaGeZi Normal, OISD Small, Threat Intelligence, and VPN/proxy bypass blocking for managed environments. |
| **Other** | **Family** · **Low blocking** | Parental control with Private Relay blocking for families, or minimal dangerous-domain-only filtering for latency-sensitive apps. |

> Switching between presets turns off filters managed by other preset tiers while keeping your personal/custom filter lists and User Rules intact. A **Reset to Set & Forget** action returns to the safest baseline, and the apply dialog can optionally clear User Rules or access rules (Undo restores the previous snapshot).

### 3. Built-in & Custom Filter Lists
- **All / Built-in / Custom Tabs:** Browse and search the server's filter catalog by category or type.
- **Custom Blocklist Visibility:** View `CUSTOM` blocklists attached to your account, inspect their source URL, availability, and sync status, and toggle them per server.
- **Tier-Aware Rule Summaries:** Shows total active filter rules alongside your license tier (`STARTER`, `PERSONAL`, `TEAM`, `ENTERPRISE`) and warns when rule counts are high for your plan.

### 4. User Rules & Troubleshooting Allowlist Packs
- **3 Modes (`Domains` · `Troubleshoot` · `Editor`):** Manage individual `||domain^` / `@@||domain^` rules, inspect raw AdGuard syntax, or apply curated allowlist packs in one tap.
- **Troubleshooting Allowlist Packs:** Expandable packs for *Messaging & Push Notifications*, *Microsoft & Windows Update*, *Apple & iCloud Services*, *Android & Samsung Connectivity*, and *Referral & Short Links* (with trade-off notes). Applying a pack automatically turns on `user_rules_settings` if disabled.
- **Domain Safety Guardrails:** Warns before blocking essential domains (e.g., WhatsApp, Google, banking, `adguard-dns.io`), flags allow/block conflicts, and enforces your account's `user_rules` limit.

### 5. Devices, Activity & Backup
- **Devices:** Create/edit devices, copy DoH/DoT/DoQ addresses, manage DoH authentication, download `.mobileconfig` profiles, and manage dedicated IPv4 addresses.
- **Activity & Analytics:** Query log with status/device/time filters and instant Allow/Block actions, plus statistics for top domains, devices, companies, categories, countries, and filters.
- **Parental Control & Access:** Web service blocking, parental categories (editable only when the API returns their state, so existing settings are never guessed or overwritten), screen-time schedules (with night-split rules), allowed/blocked clients, and known scanner blocking.
- **Backup & Restore:** Export and restore server/device configurations as JSON with diff preview and automatic rollback on failure.
- **App Settings & Offline Mode:** Light/Dark/System themes, Simple/Advanced mode (Simple shows a core summary, filters, and links; Advanced exposes every toggle), biometric/device screen lock, cached offline views with stale indicators, bilingual UI (**English** & **Bahasa Indonesia**), and GitHub Releases update checker.
- **Optional Quota Alerts:** Opt-in daily background check (WorkManager) that notifies at 80% and 95% of the monthly request quota, at most once per level per month.
- **Quick Settings Tile:** Toggle protection for the active server from the Android Quick Settings panel, with read-only and signed-out states handled safely.

---

## Custom Blocklists & API Limitations

The official AdGuard DNS OpenAPI (`v1.17.4`) exposes `GET /oapi/v2/filter_lists` to read built-in (`INTERNAL`) and existing custom (`CUSTOM`) filter lists and allows toggling them per server, **but does not provide endpoints to create or delete custom blocklist URLs**.

To use external custom URLs (such as HaGeZi Ultimate or OISD Big), add them first from your [AdGuard DNS web dashboard](https://adguard-dns.io/), then refresh the **Filter lists** screen in the app to manage them.

---

## Security & Architecture

- **Encrypted API Key Storage:** API keys are encrypted using **AES-256-GCM** backed by **AndroidKeyStore** (`KeyStoreVault`) and transmitted exclusively to `api.adguard-dns.io`.
- **Clean Layered Architecture:**
  ```text
  app/src/main/java/dev/ridho/agdnsc/
    core/        OkHttp client, endpoints, cache, prefs, KeyStoreVault, updater
    data/        kotlinx.serialization DTOs, mappers, SettingsCodec, repositories
    domain/      Immutable domain models and health models
    feature/     Compose screens & ViewModels (home, presets, filters, rules, devices, querylog, stats, parental, access, backup, settings)
    ui/          Material 3 theme and shared components
  ```

---

## Getting Started

### Requirements
- Android Studio / Android SDK **36** (`minSdk 26`, `targetSdk 36`)
- **JDK 21** (matching `.github/workflows/ci.yml`; `compileOptions` target JVM 17)

### Build & Test

```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK (written to app/build/outputs/apk/debug/)
./gradlew assembleDebug
```

### Release Signing

Release builds enable R8 minification and resource shrinking, reading signing credentials from environment variables:

```bash
export AGDNSC_KEYSTORE=/path/to/keystore.jks
export AGDNSC_KEYSTORE_PASSWORD=...
export AGDNSC_KEY_ALIAS=...
export AGDNSC_KEY_PASSWORD=...
./gradlew assembleRelease
```

### Live API Verification (Optional)

You can verify live account catalog names and `PUT` settings behavior against your own account with PowerShell 7:

```powershell
pwsh tools/verify-api.ps1 -ApiKey "YOUR_API_KEY" -AccountId 12345
```

---

## Credits & Acknowledgements

This app builds upon the work of DNS guide authors, blocklist maintainers, and open-source library developers:

### Reference Guides & Companion Inspiration
- **[yokoffing/NextDNS-Config](https://github.com/yokoffing/NextDNS-Config)** — Inspiration for tiered blocking levels (*Set & Forget*, *Balanced*, *Strict*), breakage-first defaults, and troubleshooting allowlist concepts.
- **[khanh0209q/NextDNS-Config-Set-And-Forget](https://github.com/khanh0209q/NextDNS-Config-Set-And-Forget)** — Inspiration for scenario-based profiles (*Phone & Laptop*, *Home & PC*, *Office*) and minimal-breakage setups.
- **[ridhozahrann/nextdns-configurator](https://github.com/ridhozahrann/nextdns-configurator)** — Companion project inspiring the health audit, community preset UX, and troubleshooting workflow.

### DNS Platform & Filter List Maintainers
- **[AdGuard DNS](https://adguard-dns.io/)** ([OpenAPI Spec](https://adguard-dns.io/api/swagger/openapi.json), [AdGuardSDNSFilter](https://github.com/AdguardTeam/AdGuardSDNSFilter), [HostlistsRegistry](https://github.com/AdguardTeam/HostlistsRegistry)) — Official API platform and core filter lists.
- **[HaGeZi (Gerd Zimmerman)](https://github.com/hagezi/dns-blocklists)** — HaGeZi Normal, Pro, Pro++, Threat Intelligence Feeds, Gambling, and Encrypted DNS/VPN/TOR/Proxy Bypass blocklists.
- **[OISD](https://oisd.nl/)** — OISD Blocklist Small.
- **[Phishing Army](https://phishing.army/)** — Phishing domain blocklist.

### Open-Source Libraries & Tooling
- **[Kotlin](https://kotlinlang.org/)**, **[Jetpack Compose](https://developer.android.com/compose)**, & **[Material Design 3](https://m3.material.io/)** — UI, state management, and AndroidX (`core-ktx`, `lifecycle`, `activity-compose`).
- **[OkHttp & MockWebServer](https://square.github.io/okhttp/)** — HTTP client and API mock testing.
- **[kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization)** & **[kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines)** — JSON codec and structured concurrency.
- **[JUnit 4](https://junit.org/junit4/)** — Unit testing framework.

---

## Disclaimer

This project is an independent third-party client and is **not affiliated with, endorsed by, or sponsored by AdGuard**. All server changes are performed through the official AdGuard DNS API. Use at your own risk.

## License

All rights reserved. See repository owner for licensing terms.
