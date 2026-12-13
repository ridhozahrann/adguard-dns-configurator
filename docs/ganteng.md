# ganteng.md: Rencana Fitur dan UI/UX AdGuard DNS Configurator

Kumpulan semua ide fitur dan perbaikan UI/UX setelah rilis v1.2.0, hasil dari:
- membaca OpenAPI AdGuard DNS resmi (v1.17.4),
- membandingkan dengan app referensi [ridhozahrann/nextdns-configurator](https://github.com/ridhozahrann/nextdns-configurator) (README, struktur file, screenshot),
- membaca kode app ini.

Dokumen ini pelengkap [ROADMAP_PRESETS_AND_FEATURES.md](ROADMAP_PRESETS_AND_FEATURES.md). Roadmap itu mencatat apa yang sudah selesai (Fase 1 sampai 3 awal), sedangkan dokumen ini mencatat apa yang berikutnya.

> Status verifikasi: semua poin UI/UX berasal dari pembacaan kode dan screenshot referensi. **UI app ini belum pernah dilihat langsung di perangkat.** Prioritas dan bentuk akhirnya perlu dikonfirmasi setelah uji manual.

## Yang sudah ada (jangan dikerjakan ulang)

| Item | Lokasi |
|---|---|
| Quick Settings tile untuk proteksi | `feature/tile/ProtectionTileService.kt` |
| Notifikasi kuota (WorkManager) | `core/notify/QuotaAlerts.kt` |
| `BackHandler` di shell dan layar perangkat | `feature/shell/AppShell.kt`, `feature/devices/DevicesScreen.kt` |
| Dynamic Color, ikon monokrom, tema teal | `ui/theme/Theme.kt`, `mipmap-anydpi-v26` |
| Kunci biometrik, AES-256-GCM, manifest ketat | `core/security`, `AndroidManifest.xml` |
| Retry 429 dengan `Retry-After` | `core/network/ApiClient.kt` |
| Allow/Block dari query log, guardrail domain penting, deteksi konflik | `feature/querylog`, `feature/rules/RuleCodec.kt` |
| Preset dua gaya, packs troubleshoot, custom list, health audit lanjutan | rilis v1.2.0 |

## Ringkasan prioritas

| Paket | Isi | Dampak | Usaha |
|---|---|---|---|
| **A. Query log pintar** | Why blocked, Recently blocked, Live mode, filter tambahan | Tinggi | Sedang |
| **B. Navigasi dan Home** | Bottom nav baru, Home sebagai ringkasan, troubleshooter sheet | Tinggi | Besar |
| **C. Preset lanjutan** | Kecocokan preset, snapshot rollback, apply per langkah | Tinggi | Sedang |
| **D. Polish UI** | Top app bar, skeleton, banner status, dialog preview, i18n diff | Sedang | Kecil sampai sedang |
| **E. Bantuan perangkat** | Private DNS inspector, onboarding wizard, regional filter | Sedang | Sedang |
| **F. Pengetahuan dan kualitas** | Katalog metadata, guardrail iklan, profile compare, UI test, SHA-256 | Sedang | Sedang |
| **G. Parental dan statistik** | Kategori parental, statistik tambahan | Sedang | Sedang |

Urutan yang disarankan: **D (kecil) lalu A, C, B, lalu E, F, G**. Alasannya, D cepat dan aman, A dan C memakai fondasi yang sudah ada, sedangkan B mengubah banyak layar dan sebaiknya dilakukan setelah isi layarnya matang.

---

## Paket A: Query log pintar

### Fakta dari OpenAPI
Setiap `QueryLogItem` membawa `filtering_info` berisi:
- `filtering_status`: `REQUEST_BLOCKED`, `RESPONSE_BLOCKED`, `REQUEST_ALLOWED`, `RESPONSE_ALLOWED`, `MODIFIED`, `NONE`, `UNKNOWN`.
- `filtering_type` (sumber): `FILTERS`, `USER_FILTER`, `SAFEBROWSING`, `NEWLY_REGISTERED_DOMAINS`, `TYPOSQUATTING`, `HOMOGLYPH`, `PARENTAL_ADULT`, `PARENTAL_BLOCKED_SERVICE`, `PARENTAL_FILTERING_CATEGORY`, `PARENTAL_SCHEDULE`, `PARENTAL_SAFE_SEARCH`, `PARENTAL_YOUTUBE`.
- `filter_id`, `filter_rule`, `blocked_service_id`, `filtering_category_id`.

Field lain per item: `dnssec`, `dns_proto_type`, `network`, `asn`, `client_country`, `response_country`, `company_id`.
Parameter server-side: `statuses`, `devices`, `countries`, `companies`, `categories`, `search`, `limit`, `cursor`, `timespan`, `time_from_millis`, `time_to_millis`.

`FilteringInfoDto` di app sudah menerima semua field itu, tetapi `QueryLogEntry` hanya meneruskan sebagian. Jadi alasan blokir bisa ditampilkan **tanpa perubahan API**.

### Tugas
- [x] Tambah ke `QueryLogEntry` dan `Mappers.toDomain(QueryLogItemDto)`: `filterRule`, `blockedServiceId`, `filteringCategoryId`, `dnssec`, `dnsProto`, `network`, `asn`. Perbarui fixture dan test mapper (`QueryLogInspectorTest`).
- [x] **Sheet "Kenapa diblokir?"** (`WhyBlockedSheet`, ketuk baris log):
  - penjelasan sumber dalam bahasa awam (tabel `filtering_type` ke teks EN/ID),
  - nama filter dari katalog (`filter_id` dicocokkan dengan `listFilterLists`), plus `filter_rule` bila ada,
  - layanan atau kategori parental bila relevan,
  - tombol **Allow exact** (`@@||sub.example.org^`) dan **Allow root** (`@@||example.org^`, mencakup subdomain via `RuleCodec.rootDomain`),
  - tombol Block/Allow tetap melewati guardrail domain penting dan guardrail iklan bersama.
- [x] **Daftar "Baru diblokir"** (`recentlyBlocked` + `TroubleshooterSheet`): query log berstatus blocked, urut terbaru, dikelompokkan per domain, tombol Allow satu ketukan.
- [x] **Live mode**: auto-refresh 10, 15, atau 30 detik. Polling halaman pertama, berhenti saat layar tidak aktif (`DisposableEffect`), dan berhenti otomatis bila gagal/429.
- [x] Badge nama filter berwarna di tiap baris log, mengikuti sumber (filter, user rule, safebrowsing, parental).
- [x] Ringkasan di atas log: total, blocked (persen), allowed, dan top blocked domains.
- [x] Filter tambahan di UI: negara dan kategori (didukung `AnalyticsRepository.queryLog` + dropdown filter di `QueryLogScreen`).
- [ ] Banner khusus bila query log kosong karena logging dimatikan/retensi (perlu verifikasi gejala live API).

**Selesai bila:** ketuk baris blocked membuka sheet dengan filter dan aturan yang benar, Allow root menambah aturan ke user rules, Live mode tidak membanjiri API.

---

## Paket B: Navigasi dan Home

### Masalah saat ini (dari kode)
- Bottom nav hanya 3 tab (Home, Settings, App). Log, Presets, Devices, dan Stats tersembunyi di balik kartu di Home lewat state `homePage`, jadi butuh dua ketukan.
- Home berisi banyak kartu terpisah (proteksi, health, koneksi, manage server, presets, activity) dan terasa seperti menu, bukan ringkasan status.

### Tugas
- [x] **Bottom nav 4 tab**: Home, Logs, Rules (User rules + Filter lists), Settings (dengan App & Backup 1 ketuk dari header atau Settings). Backstack & `BackHandler` terjaga.
- [x] **Home sebagai ringkasan**:
  - kartu proteksi + kuota + tren 7 hari + skor health yang bisa diketuk (membuka `HealthAuditSheet`),
  - kartu ringkasan preset dengan kecocokan terdekat,
  - kartu "Something not loading?" yang membuka `TroubleshooterSheet`,
  - kartu koneksi (`ConnectionCard`) dengan status Android Private DNS dan pintasan pengaturan jaringan.
- [x] **Health audit sebagai bottom sheet** (`HealthAuditSheet`) dari kartu skor, dengan temuan diurutkan berdasarkan keparahan (`CRITICAL` dulu).
- [x] **Troubleshooter sheet**: memakai daftar "Baru diblokir" dari Paket A, plus akses ke paket allowlist.
- [x] **Server switcher** di header dengan ikon App Settings di kanan.

**Selesai bila:** semua fitur utama maksimal satu ketukan dari tab bawah, dan tidak ada regresi pada back gesture.

---

## Paket C: Preset lanjutan

- [x] **Kecocokan preset** di Home dan layar preset (`PresetMatcher.matchDetails` & `closestMatch`): tampilkan rasio kecocokan (`X/Y match`) dan badge "Active".
- [x] **Snapshot rollback persisten** (`PresetSnapshotStore`): simpan hingga 5 snapshot per server sebelum apply, dengan `SnapshotsSheet` (History) untuk Restore / Delete kapan saja.
- [ ] **Apply per langkah dengan retry parsial**: catatan — API AdGuard menerima 1 PUT atomik untuk seluruh settings (berbeda dengan NextDNS); saat ini memakai PUT atomik + snapshot rollback agar lebih hemat kuota dan aman dari 429.
- [x] **Opsi bersihkan user rules / access rules** saat apply (default: pertahankan).
- [x] **Reset ke Set & Forget** sebagai pintasan.
- [x] **Dialog preview** dikelompokkan per bagian (Security, Privacy, Parental, Filtering) dengan pewarnaan saat melonggarkan aturan.
- [x] **i18n diff**: `"ON"`, `"OFF"`, dan `BlockingMode` di `PresetCatalog.changes()` memakai string resource EN/ID.

---

## Paket D: Polish UI (kecil sampai sedang)

- [x] **Top app bar standar** (`ScreenTopBar` dipakai di semua sub-halaman).
- [x] **Skeleton loading** (`SkeletonCard`) untuk Home dan Query Log saat muat awal.
- [x] **Banner status sinkron** dan shared error snackbar.
- [x] **SettingsGroup / ExpandableSectionCard** sudah diterapkan di `SettingsScreen`.
- [ ] **Sticky header** untuk pencarian/chip di log & daftar filter (belum dibuat sticky).
- [x] **Konfirmasi Fix**: snackbar konfirmasi (`HomeEvent.FixApplied`) setelah tombol Fix di health audit berhasil.
- [x] **Empty state** dengan kartu & aksi Refresh pada Query Log.
- [ ] **Aksesibilitas & uji kontras manual** di perangkat.
- [ ] Rapikan teks panjang di perangkat setelah inspeksi visual langsung.

---

## Paket E: Bantuan perangkat dan onboarding

- [x] **Private DNS inspector (Android)** (`PrivateDnsInspector`): deteksi mode Private DNS (off, otomatis, hostname ketat), cocokkan dengan DoT device (langsung & label terbalik), dan tombol **Network settings** di Home & Devices.
- [x] **Scenario preset wizard** (`ScenarioWizardDialog` di layar Presets: Phone & Laptop, Balanced, Family, Office). Onboarding post-login terpisah belum ditambahkan.
- [x] **Regional filter** (`RegionalFilters`): saran filter kategori `REGIONAL` berdasarkan locale dan timezone perangkat tanpa GPS/IP, tampil di `FilterListsScreen`.
- [ ] **Mode "Cek aplikasi bermasalah"** berbasis nama aplikasi (baru ada paket allowlist per kategori di User Rules + Troubleshooter sheet).

---

## Paket F: Pengetahuan dan kualitas

- [x] **Guardrail iklan** (`RuleCodec.isSharedAdDomain`): peringatan sebelum meng-allow domain jaringan iklan bersama di User Rules & Query Log.
- [ ] **Katalog metadata terpisah** (`features_catalog.json` / sync GitHub).
- [x] **Profile compare** (`ServerCompareDialog`): bandingkan dua server (filter aktif, user rules, dan diff pengaturan) dari App Settings.
- [x] **Verifikasi SHA-256** pada `UpdateChecker` (membaca aset `.sha256` dari GitHub Releases) dan `.github/workflows/release.yml` (menghasilkan `app-release.apk.sha256`).
- [x] **Ekspor/impor user rules** (sudah ada di `UserRulesScreen`) dan backup JSON.
- [ ] **UI test Compose (`androidTest`)** (saat ini sudah ada 102 unit test, `androidTest` belum dibuat).
- [ ] **Verifikasi API live** dengan `tools/verify-api.ps1` (perlu dijalankan pemilik akun).

---

## Paket G: Parental dan statistik

- [x] **Kategori parental** (`ParentalCategoriesScreen` sudah tersedia dengan pengaman read-only bila status GET tidak terbaca).
- [ ] **Statistik kategori parental** (`stats/blocked_parental_categories`).
- [ ] **Statistik perusahaan terperinci** (`stats/companies/detailed`).
- [ ] **Tampilan dedicated IPv4 tingkat akun** (`/v1/dedicated_addresses/ipv4`).
- [x] **Ringkasan tren 7 hari** di Home (`QuotaCard` menampilkan total kueri dan persentase blokir 7 hari terakhir dari `stats/time`).

---

## Tidak diambil dari referensi

| Fitur referensi | Alasan |
|---|---|
| DNSSEC agregat, GAFAM share, breakdown protokol | AdGuard tidak punya endpoint agregat. Hanya ada per item log (`dnssec`, `dns_proto_type`) |
| Peran profil bersama (Owner/Editor/Viewer) | Model akses AdGuard berbeda (`AccessLevel` per akun) |
| Pembuatan custom blocklist URL dari app | API tidak menyediakan endpoint pembuatan atau penghapusan |
| Tile, kunci biometrik, dan notifikasi kuota | Sudah ada di app ini |

## Risiko dan catatan

| Risiko | Mitigasi |
|---|---|
| Restrukturisasi navigasi (Paket B) menyentuh banyak layar | Lakukan setelah Paket A dan D, uji back gesture dan state per tab |
| Live mode memicu 429 | Interval minimum, hentikan di background, hormati `Retry-After` |
| Nama filter di katalog akun live berbeda dari registry publik | Jalankan `verify-api.ps1`, pencocokan lewat nama dengan fallback |
| Snapshot lokal berisi konfigurasi sensitif | Simpan lokal saja, kecualikan dari backup perangkat (sudah `allowBackup=false`) |
| Teks UI baru harus dua bahasa | Wajib EN dan ID untuk setiap string baru, cek di review |

## Definisi selesai (berlaku untuk semua paket)

- [x] String baru tersedia di `values/strings.xml` dan `values-in/strings.xml`.
- [x] Unit test untuk logika baru, dan `./gradlew testDebugUnitTest` lulus (102 test, 0 gagal).
- [x] `./gradlew assembleDebug` berhasil (`app-debug.apk`).
- [ ] Diuji manual di perangkat, termasuk mode gelap, ukuran font besar, dan akun Viewer (read-only).
- [x] README dan roadmap diperbarui.
