# DNS Configurator untuk AdGuard DNS

Aplikasi Android tidak resmi untuk mengelola konfigurasi **AdGuard DNS** lewat REST API resminya.
Proyek ini **tidak berafiliasi dengan AdGuard** dan tidak memakai logo/merek AdGuard.

Target rilis v1.0: Simple Mode sebagai default, Advanced Mode lengkap, tanpa telemetri.

> Status: **M0 + M1 selesai** — build debug & release lolos, unit test hijau.
> Semantik API utama sudah diverifikasi dengan akun STARTER nyata (lihat *Verifikasi API*).

---

## Fitur M0 + M1

- Onboarding API key; disimpan terenkripsi di **Android Keystore** (AES-256-GCM).
- Multi-account dan pemilih DNS server.
- Kelola server: pilih server, ubah nama, buat server baru, hapus server (dengan konfirmasi).
- Home: status proteksi, kuota & lisensi, skor kesehatan konfigurasi, cek koneksi DNS.
- Semua toggle server settings: proteksi, privasi (prefetch/Canary/Private Relay), safebrowsing,
  filter lists, parental control, user rules, access settings.
- Optimistic update + rollback otomatis saat PUT gagal, debounce 350 ms per batch.
- Mode read-only untuk akun `VIEWER`.
- Cache per server: UI menandai data *stale* setelah 60 detik, cache dibuang setelah 7 hari.
- Mapping error terstruktur (`INSUFFICIENT_LICENSE_TYPE`, `RESOURCE_REACHED_LIMIT`, 401, 429, offline).
- Pagination cursor untuk daftar server (v2, fallback v1).

Belum masuk M1 (direncanakan M2+): editor filter lists, editor user rules berbasis chip,
jadwal parental, devices CRUD, DoH auth, query log, statistik.

## Menjalankan

Prasyarat: JDK 21, Android SDK (compileSdk 36), Gradle wrapper sudah disertakan.

`gradle.properties` sengaja tidak menyimpan `org.gradle.java.home` (path tiap mesin berbeda).
Set `JAVA_HOME` ke JDK 21 sebelum menjalankan Gradle, atau jalankan dari Android Studio.

```powershell
.\gradlew.bat assembleDebug          # APK debug
.\gradlew.bat testDebugUnitTest      # unit test JVM
.\gradlew.bat assembleRelease        # APK release (minify + shrink)
```

APK debug: `app\build\outputs\apk\debug\app-debug.apk`.

`local.properties` berisi `sdk.dir` dan tidak di-commit.

## Arsitektur

```
app/src/main/java/dev/ridho/agdnsc/
├── core/
│   ├── cache/        # cache JSON per server + aturan stale/kedaluwarsa
│   ├── network/      # ApiClient (OkHttp), ApiResult, interceptor, paging, error mapper
│   ├── prefs/        # SharedPreferences non-sensitif
│   └── security/     # KeyStoreVault
├── data/
│   ├── dto/          # DTO kotlinx.serialization (semua field punya default)
│   ├── mapper/       # DTO ⇄ domain, DnsSettingsPatch
│   └── repository/   # SessionRepository, DnsServerRepository
├── domain/model/     # model domain murni
├── feature/          # onboarding, session, home, settings, shell
├── di/AppContainer.kt
└── ui/               # theme + komponen Compose
```

Keputusan penting:

- **Tanpa Retrofit/Hilt/Room** di tahap ini; DI manual lewat `AppContainer`.
- `ignoreUnknownKeys = true` + enum disimpan sebagai `String?` di DTO → field/enum baru dari API
  tidak membuat aplikasi crash.
- Patch PUT hanya berisi field yang berubah. **Nested object juga dikirim parsial** (hanya subfield
  yang berubah), karena verifikasi API menunjukkan nested update bersifat *merge*, bukan replace.
  Ini menghindari penghapusan jadwal parental, filter list, dan field baru yang belum dikenal.

## Keamanan

- API key hanya dikirim ke `https://api.adguard-dns.io` (HTTPS, cleartext dimatikan).
- Tidak ada analytics/crash reporting/telemetry.
- `allowBackup=false` dan `dataExtractionRules` mengecualikan data sensitif.
- API key dienkripsi dengan kunci non-exportable di Android Keystore.

## Test

43 unit test JVM (+1 smoke test live opsional) mencakup:

| Area | Test |
| :--- | :--- |
| Patch builder | 1 toggle → 1 key; nested hanya subfield berubah |
| Mapper | field tak dikenal, enum baru, filter list tidak terhapus |
| Limits | nilai > `Int.MAX_VALUE` tidak overflow |
| Health audit | skor 100 / 75 / 0, deteksi konflik aturan |
| Connection probe | blocked / not blocked / inconclusive via resolver palsu |
| Paging | penggabungan halaman + cursor berulang |
| Cache | stale 60 detik, kedaluwarsa 7 hari, file rusak |
| API client | 401, 429 + `Retry-After`, field error, PUT 200 kosong, header auth |
| Login | urutan call benar, key hanya disimpan saat sukses, 401 tidak menyimpan key |
| Daftar server | v2 404 → fallback v1 |
| Rollback | semua field kembali persis, field tak dikenal aman |
| Debounce | 3 perubahan cepat → 1 eksekusi |
| Read-only | VIEWER dan level tak dikenal tidak bisa mengubah |

Smoke test live dijalankan hanya jika env `ADGUARD_API_KEY`, `ADGUARD_ACCOUNT_ID`, dan
`ADGUARD_SERVER_ID` diset. Test mengirim patch no-op lewat `DnsServerRepository` asli lalu memastikan
settings tidak berubah.

Fixture ada di `app/src/test/resources/fixtures/`.

## CI & signing

`.github/workflows/ci.yml` menjalankan `testDebugUnitTest` dan `assembleDebug` di setiap push ke `main`
dan setiap pull request.

Build release ditandatangani hanya jika environment variable berikut diset:
`AGDNSC_KEYSTORE`, `AGDNSC_KEYSTORE_PASSWORD`, `AGDNSC_KEY_ALIAS`, `AGDNSC_KEY_PASSWORD`.
Tanpa variabel itu, `assembleRelease` tetap jalan dan menghasilkan APK unsigned.

## Verifikasi API

Sembilan asumsi API diuji dengan akun **STARTER** nyata (10 Des 2026) memakai
`tools/verify-api.ps1`. Ringkasan:

| # | Asumsi | Hasil |
| :--- | :--- | :--- |
| 1 | Partial PUT | ✅ field lain tidak berubah |
| 2 | Nested object | ✅ **merge parsial**, bukan replace |
| 3 | Maks 5 periode/hari | ✅ 6 ditolak `FIELD_REACHED_LIMIT`, 5 diterima |
| 4 | Batas TTL | ✅ maks **3600** detik (schema API) |
| 5 | `filter_list` array | ✅ **replace penuh**; array tanpa filter tertentu menghapusnya |
| 6 | PUT 200 body kosong | ✅ |
| 7 | Rate limit | ⏳ tidak terpicu pada 30 request; tanpa header rate-limit |
| 8 | VIEWER GET settings | ⏳ butuh akun shared |
| 9 | v1 fallback | ✅ masih hidup |

Temuan lain: `GET /v1/user` mengembalikan `{"email":null}` untuk auth API key; email pemilik ada di
`owner_email` pada `/v1/accounts`. `access_settings` ternyata bisa di-PUT pada plan STARTER, sehingga
gating paket berbayar dihapus. `periods` dan `filter_list` sama-sama **array replace**; hari dengan
`periods: []` hilang dari response. Detail lengkap ada di `TECHSPEC-M0-M1.md` §18.

Untuk mengulang verifikasi:

```powershell
pwsh tools/verify-api.ps1 -ApiKey "<API_KEY>" -AccountId <ACCOUNT_ID> -ServerId "<SERVER_ID>" -Write
```

## Dokumen

- `PRD.md` — kebutuhan produk & pemetaan API.
- `TECHSPEC-M0-M1.md` — desain teknis, DTO, rencana test, definition of done.
