# AdGuard DNS Configurator

An Android app to manage an [AdGuard DNS](https://adguard-dns.io/) account from a phone. It works through the official AdGuard DNS API. It is not a VPN and it does not change the device DNS automatically.

> Not affiliated with AdGuard. The API key is stored encrypted on the device and is sent only to `api.adguard-dns.io`.

## Features

- **Onboarding** with a guided API key setup.
- **Home** dashboard: protection toggle, monthly quota, configuration health, connection check.
- **Server settings**: protection, safe browsing, filters, parental control, user rules, access rules, blocking mode, TTL.
- **Devices**: create, edit, copy DoH/DoT/DoQ addresses, DoH authentication, iOS profiles, dedicated IPv4.
- **Activity**: query log with filters and allow/block actions, statistics, top domains/devices/companies.
- **Presets**: ready-made configurations with a diff preview before apply.
- **Backup/restore**: export and import server settings as JSON, with rollback on failure.
- **App settings**: theme, simple/advanced mode, account switch, biometric lock, cache clear, update check.
- **Offline mode** with cached data and stale indicators.

## Tech stack

- Kotlin, Jetpack Compose, Material 3
- OkHttp, kotlinx.serialization, kotlinx.coroutines
- Min SDK 26, Target/Compile SDK 36

## Requirements

- Android Studio with JDK 17
- Android SDK 36
- (For release builds) a signing keystore

## Getting started

```bash
# Debug build
export JAVA_HOME="/c/Program Files/Java/jdk-21.0.11"
./gradlew assembleDebug

# Unit tests
./gradlew testDebugUnitTest
```

The debug APK is written to `app/build/outputs/apk/debug/`.

## Release build

Signing is read from environment variables:

```bash
export AGDNSC_KEYSTORE=/path/to/keystore.jks
export AGDNSC_KEYSTORE_PASSWORD=...
export AGDNSC_KEY_ALIAS=...
export AGDNSC_KEY_PASSWORD=...
./gradlew assembleRelease
```

The release APK is written to `app/build/outputs/apk/release/`.

## Project structure

```
app/src/main/java/dev/ridho/agdnsc/
  core/        network, prefs, security, update
  data/        dto, mapper, repository
  domain/      models
  feature/     screens and view models by feature
  ui/          theme
```

## Disclaimer

This project is not affiliated with AdGuard. It only changes configuration through the official AdGuard DNS API. Use at your own risk.

## License

All rights reserved. See repository owner for licensing terms.
