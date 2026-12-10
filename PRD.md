# PRD — AdGuard DNS Configurator (Unofficial, Android)

**Versi Dokumen:** 1.0 (Draft)
**Status:** Untuk direview
**Platform Target:** Android (API 26+), Material Design 3
**Integrasi Utama:** AdGuard DNS User API — `https://api.adguard-dns.io/oapi/v1` & `/oapi/v2`
**Referensi Produk Sejenis:** `nextdns-configurator` (Kotlin + Jetpack Compose)
**Nama Kerja:** AdGuard DNS Configurator

**Keputusan final (v1.0):**
- Platform: **Android native — Kotlin + Jetpack Compose + Material 3**.
- Target pengguna: **seimbang** — *Simple Mode* sebagai default, tetapi **Advanced Mode lengkap ikut MVP**
  (bukan ditunda ke v1.1).

> Dokumen ini adalah PRD, bukan spesifikasi teknis final. Angka limit paket, ID filter list, dan detail
> endpoint **selalu dibaca dari API saat runtime**, bukan di-hardcode, karena AdGuard dapat mengubahnya
> sewaktu-waktu (lihat §8).

---

## 1. Ringkasan Produk

### 1.1 Masalah

AdGuard DNS punya API publik yang lengkap, tetapi **satu-satunya cara mengelola konfigurasi adalah
dashboard web** (`adguard-dns.io/dashboard`) yang berat di ponsel. Akibatnya:

- Mengubah satu toggle (mis. mematikan proteksi sementara) butuh login web → navigasi bertingkat → simpan.
- Pengguna awam tidak paham beda **DNS server**, **device**, **filter list**, **user rules**, dan
  **access settings** → takut salah setting sampai internet "rusak".
- Saat sebuah situs/aplikasi tidak bisa dibuka, tidak ada alur cepat "kenapa diblokir → izinkan".
- Tidak ada preset komunitas siap pakai, tidak ada health check, tidak ada backup/restore konfigurasi.
- Anggota keluarga / admin tim tidak punya cara aman memberi akses terbatas (read-only) lewat mobile.

### 1.2 Solusi

Aplikasi Android native ringan yang mengelola **akun AdGuard DNS** lewat API resmi:

- **Mobile-first dashboard** untuk toggle cepat, status proteksi, dan kuota paket.
- **Safe-by-default**: penjelasan bahasa manusia, konfirmasi untuk aksi berisiko, optimistic UI + rollback.
- **Troubleshooter**: lihat domain yang baru diblokir → izinkan dalam 1 tap (compile otomatis ke user rule).
- **Preset terkurasi** (Set & Forget, Strict, Family, Low-blocking) yang non-destruktif + Undo.
- **Query log & statistik** dengan filter, pencarian, dan aksi cepat.
- **Multi-account / multi-DNS-server** dengan role enforcement (OWNER / ADMIN / VIEWER).
- **Backup & restore JSON** seluruh konfigurasi server + devices.

### 1.3 Kenapa layak dibuat sekarang

1. API resmi sudah stabil, terdokumentasi OpenAPI (`https://api.adguard-dns.io/swagger/openapi.json`),
   dan mendukung API key (tanpa perlu approval).
2. AdGuard tidak menyediakan aplikasi mobile khusus untuk **mengelola** layanan AdGuard DNS
   (aplikasi AdGuard for Android adalah ad blocker/VPN, bukan dashboard manajemen).
3. Model data AdGuard DNS (server → device) sangat cocok untuk UI yang lebih sederhana daripada dashboard web.
4. Ada peluang fitur yang tidak ada di dashboard: preset, health audit, connection check, backup/restore,
   dan "why is this blocked?" flow.

### 1.4 Non-Goals (di luar cakupan)

- **BUKAN** VPN lokal / DNS proxy on-device. Aplikasi hanya mengelola konfigurasi cloud.
  Aktivasi DNS di perangkat tetap lewat **Private DNS (DoT)** Android atau klien DNS resmi.
- **BUKAN** pengganti AdGuard for Android (ad blocker), AdGuard VPN, atau **AdGuard Home** (self-hosted).
- **BUKAN** billing/pembelian langganan AdGuard DNS.
- Tidak menyimpan traffic DNS pengguna, tidak ada analytics pihak ketiga, tidak ada telemetry.

---

## 2. Model Data & Konteks API (paling penting)

### 2.1 Hierarki

```
Account
  └── DNS Server (profil/settings)  — dibatasi plan (Starter/PERSONAL/TEAM/ENTERPRISE)
        └── Device (perangkat fisik) — punya settings sendiri (protection_enabled, DoH auth)
Query Log & Stats  → level Account (bisa difilter per DNS server / device)
```

**Implikasi UX:** pengguna harus selalu tahu "saya sedang mengatur server yang mana" dan
"device-nya kena efek atau tidak". TopAppBar wajib punya **server switcher** yang persisten.

### 2.2 Autentikasi

| Metode | Header | Status |
| :--- | :--- | :--- |
| **API Key** (direkomendasikan MVP) | `Authorization: ApiKey {key}` | Tersedia untuk semua user |
| Access token (OAuth password/refresh) | `Authorization: Bearer {token}` | Butuh kredensial akun; tidak dipakai MVP |
| Authorization Code + PKCE | `Bearer` | **Butuh approval B2B AdGuard** (`b2b@adguard.com`) → P2 |

> API key dibuat/dicabut di dashboard: *User preferences → API keys*. App tidak boleh menyimpan
> email/password pengguna dalam bentuk apa pun.

### 2.3 Header & paginasi

- `X-Account-Id` (header opsional) → untuk akun yang di-share. Daftar akun: `GET /oapi/v1/accounts`.
- Paginasi berbasis **cursor** (`cursor`, `limit`) → respons `{ items, navigation }`.
- `Accept-Language` dikirim agar filter list bawaan (INTERNAL) tampil terlokalisasi.
- Tidak ada ETag / conditional request → pakai cache lokal ber-TTL.
- **Versi spec saat PRD ditulis: `v1.17.4` (30 Okt 2026).** Sumber: Overview, Reference, dan Changelog resmi
  (`https://adguard-dns.io/kb/private-dns/api/changelog/`). API ini berevolusi cepat (v1.0 Feb 2022 → v1.17.4),
  jadi perlakukan versi sebagai sesuatu yang harus ditangani, bukan diasumsikan.

### 2.3.1 Jadwal rilis & batasan yang sudah dikonfirmasi changelog

| Perilaku API | Implikasi produk |
| :--- | :--- |
| Jadwal parental: **maks. 5 periode per hari**, batas **inklusif** `[start,end]`, **tidak boleh overlap/bersambung**, **tidak ada lintas tengah malam**, `start ≤ end` | UI jadwal **tidak boleh** menawarkan "20:00–06:00". Untuk malam hari, pengguna membuat 2 periode (20:00–23:59 dan 00:00–06:00) — atau app otomatis memecahnya dan menjelaskan. "All day" = `00:00–23:59`. Validasi di client, jangan menunggu 400. |
| `periods: []` = hari tanpa blokir; `enabled`/`from_time`/`to_time` **deprecated** (sejak v1.17) | Jangan tulis field deprecated saat PUT; hanya baca sebagai fallback. |
| `detect_doh_auth_only = true` **ditolak 400** jika device belum punya password DoH; `dns_over_https_with_auth_url` bernilai `null` sampai DoH auth diaktifkan (v1.17.1) | Alur UI: aktifkan DoH auth (POST `doh_password`) **dulu**, baru izinkan `detect_doh_auth_only`. Jelaskan urutannya. |
| Counter memakai `long` (v1.9) | Jangan pakai `Int` untuk `queries`, `blocked`, `used` — bisa overflow pada akun besar. |
| `GET /oapi/v1/stats/filter_lists` & `/oapi/v2/filter_lists` (v1.17.3) | Tampilkan "filter mana yang paling banyak memblokir" di layar Statistik. |
| `timespan` untuk semua stats + query log (v1.17.4) | Kirim `timespan` saja (lebih simpel); tanpa `timespan`, `time_from_millis` & `time_to_millis` **wajib**. Bound terbalik → 400. Saat paginasi dengan cursor, sertakan `timespan` lagi agar window konsisten. |
| Multi-akun + `x-required-account-access-level` (v1.17.2) | Aksi yang butuh ADMIN/OWNER di-disable untuk VIEWER **sebelum** request, bukan hanya mengandalkan 403. |
| API key (v1.11), PKCE (v1.13) | API key = jalur utama; PKCE tetap butuh `client_id` hasil approval B2B. |

### 2.4 Deprecation penting

`GET /oapi/v1/devices` dan `GET /oapi/v1/dns_servers` **deprecated, dijadwalkan dihapus Januari 2027**.
Gunakan **`GET /oapi/v2/devices`** dan **`GET /oapi/v2/dns_servers`** sejak hari pertama.
Detail:

- v1 GET = list tanpa paginasi (legacy), v2 GET = **paginated + search + filter**.
- Operasi create/update/delete masih di v1 (`POST/PUT/DELETE /oapi/v1/devices/{id}`,
  `/oapi/v1/dns_servers/{id}`).
- Jika API berubah: fallback otomatis v2 → v1 saat 404/410, dan tampilkan banner "API versi baru tersedia".

### 2.5 Quota & plan gating

- `GET /oapi/v1/account/limits` → `{ requests, devices, dns_servers, user_rules, access_rules, dedicated_ipv4 }`
  masing-masing `{ limit, used }`.
- `GET /oapi/v1/account/license` → `{ license_type: STARTER|PERSONAL|TEAM|ENTERPRISE, status, expiration_date }`.
- `GET /oapi/v1/accounts/{...}` → `access_level: OWNER|ADMIN|VIEWER` (VIEWER = read-only).

**Aturan UI:** fitur yang tidak didukung plan **disembunyikan atau di-disable dengan alasan jelas**
("Butuh paket Personal"), bukan menghasilkan error 403 mentah. Sisa kuota ditampilkan di Home.

**Pemetaan error_code → UX (dari schema `ErrorCodes`):**

| `error_code` | Arti | Aksi UI |
| :--- | :--- | :--- |
| `INSUFFICIENT_LICENSE_TYPE` | Fitur tak tersedia di plan ini | Disable fitur + label plan, tanpa retry |
| `RESOURCE_REACHED_LIMIT` | Limit resource (device/server) habis | Dialog "Kuota penuh" + info used/limit |
| `FIELD_REACHED_LIMIT` | Limit `user_rules` / `access_rules` tercapai | Counter rule + arahkan hapus rule |
| `TOO_MANY_REQUESTS` | Rate limit | Backoff + tampilkan "coba lagi dalam Xs" |
| `ACCESS_FORBIDDEN` | VIEWER / tanpa akses akun | Mode read-only banner |
| `FIELD_REQUIRED` / `FIELD_WRONG_VALUE` | Validasi server | Error inline di field terkait (`fields[]`) |
| `CUSTOM_FILTER_SOURCE_UNREACHABLE` | Sumber filter custom mati | Tampilkan status sync, jangan crash |

---

## 3. Persona & User Story

| Persona | Kebutuhan utama | Story contoh |
| :--- | :--- | :--- |
| **Awam / keluarga** | Paham dampak setting, takut merusak internet | "Saya mau blokir konten dewasa untuk anak, tapi jangan sampai WhatsApp mati." |
| **Admin rumah/kantor** | Kelola beberapa server & device, backup | "Saya mau salin setting server rumah ke server kantor." |
| **Power user** | Kontrol penuh, log, statistik | "Tampilkan domain yang diblokir 1 jam terakhir, lalu allow salah satunya." |

---

## 4. Prinsip UX (Anti-Overthinking)

1. **Satu layar = satu keputusan.** Home hanya berisi: status proteksi, kuota, health score, aksi cepat.
2. **Language manusiawi + dampak nyata.** Setiap toggle punya 1 baris "apa ini" dan 1 baris "risikonya".
3. **Simple Mode vs Advanced Mode.**
   - *Simple*: protection, filter lists utama, parental on/off, safebrowsing, blocking mode.
   - *Advanced*: access settings, user rules mentah, TTL, DoH auth, dedicated IP, custom blocking IP.
4. **Optimistic UI + rollback.** Switch berubah instan; jika PUT gagal → kembali + Snackbar `Undo/Retry`.
5. **Konfirmasi hanya untuk aksi berisiko** (matikan proteksi, hapus server/device, clear log, aktifkan
   blokir layanan luas). Jangan bikin dialog untuk setiap hal.
6. **Non-destruktif.** Toggle off ≠ hapus. Preset tidak menghapus user rules kecuali diminta eksplisit.
7. **Selalu bisa dibatalkan.** Setiap mutasi besar punya Undo atau snapshot sebelum perubahan.

---

## 5. Ruang Lingkup

> Karena target v1.0 adalah **keduanya seimbang**, MVP mencakup *Simple* **dan** *Advanced* secara penuh.
> Pembagian Simple/Advanced hanya soal **penyajian**, bukan soal fitur yang ditunda.

| Area | MVP (v1.0) | v1.1 | v2.0 (opsional) |
| :--- | :--- | :--- | :--- |
| Auth & akun | API key (Keystore), multi-account, role read-only | OAuth password/refresh | OAuth PKCE (jika disetujui B2B) |
| DNS server | List, pilih, rename, buat, hapus, duplikasi konfigurasi | — | — |
| Protection | Hero toggle server + device toggle | Widget / quick settings tile | Wear OS tile |
| Settings | **Semua** toggle server (privacy, safebrowsing, blocking mode, TTL, logging, access settings, user rules mentah) | Import/export + diff | Sinkronisasi antar device |
| Filter lists | Daftar filter (INTERNAL+CUSTOM), enable/disable per server, pencarian, metadata | Rekomendasi berbasis preset | Update custom source |
| User rules | Chip mode **dan** editor rule lengkap + validasi + guardrail | Bulk import TXT | Sinkronisasi gist/GitHub |
| Parental | Enable, adult, safe search, services, jadwal mingguan | Profil jadwal tersimpan | — |
| Access settings | Allowed/blocked clients (IP/CIDR/ASN), block scanners, blocked domain rules | Validasi ASN lookup | — |
| Devices | List (paginated, search), buat/edit/hapus, protection, salin DoH/DoT/DoQ, DoH auth + password, mobileconfig iOS, dedicated IPv4 | QR pairing | — |
| Query log | List + filter status/device/kategori/company/country + search + cursor pagination, clear log, aksi allow/block | Live streaming (perlu validasi) | — |
| Stats | Timespan, total/blocked/queries, top domain/device/company/category/country, time series | Chart interaktif | Export CSV |
| Preset | 4 preset bawaan (bundled) + diff preview + Undo | Sinkronisasi GitHub (ETag) | — |
| Backup | Export/import JSON + preview diff + snapshot rollback | Enkripsi file opsional | Snapshot otomatis |
| App | en + id, light/dark/dynamic color, update checker, biometrik opsional | Themes tambahan | — |

---

## 6. Fitur Detail

### 6.1 Onboarding & Autentikasi

**FR-A1** Layar sambutan menjelaskan: app ini mengatur **cloud**, bukan VPN; DNS di HP diatur lewat
Private DNS. Tombol "Buka dashboard untuk buat API key" (deep link ke
`https://adguard-dns.io/en/dashboard/user-settings/api-keys`).

**FR-A2** Input API key → validasi dengan `GET /oapi/v1/user` + `GET /oapi/v1/account/license`.
Pesan error spesifik: 401 (key salah), 403 (akses ditolak), offline, 429.

**FR-A3** Key disimpan di **Android Keystore (AES-256-GCM)**, tidak pernah di-log, tidak pernah dikirim
ke host selain `api.adguard-dns.io`. Opsi "Hapus key & keluar" membersihkan seluruh cache.

**FR-A4** Setelah login: muat akun (`/accounts`), DNS server (v2), limits, license → pilih server default
`default: true`, atau server pertama.

### 6.2 Shell Navigasi

`NavigationBar` 4 tujuan: **Home · Log · Devices · Settings**.
Server switcher + indikator Simple/Advanced di `TopAppBar`. Tablet → `NavigationRail`.
Banner global saat: VIEWER (read-only), plan expired, kuota > 90%, offline/stale cache.

### 6.3 Home — "Calm Protection"

| Elemen | Sumber API | Catatan |
| :--- | :--- | :--- |
| Hero protection card | `DNSServerSettings.protection_enabled` | Switch besar; kalau off tampilkan banner merah + "Aktifkan lagi" |
| Kuota bulanan | `account/limits.requests {used, limit}` | Progress linear, warna amber > 80%, merah > 95% |
| Plan badge | `account/license.license_type` | STARTER ditandai "Free" |
| Health score 0–100 | agregasi lokal (lihat di bawah) | Tombol "Perbaiki" per temuan |
| Connection check | resolver sistem + kontrol | "DNS aktif / tidak aktif / tidak pasti" |
| Preset ringkas | bundled catalog | 4 chip preset + "Lihat detail" |
| Aksi cepat | — | "Blokir domain", "Bersihkan log", "Salin DoH server" |

**Health audit (rule engine lokal, deterministik):**

| Cek | Bobot | Fix 1-tap |
| :--- | :--- | :--- |
| Protection server ON | 25 | PUT settings |
| Minimal 1 filter list aktif | 20 | aktifkan AdGuard DNS filter |
| Safebrowsing ON (dangerous domains) | 15 | PUT safebrowsing |
| Blocking mode ≠ NONE | 10 | set NULL_IP |
| Tidak ada konflik user rules | 10 | buka editor |
| Minimal 1 device terhubung | 10 | tambah device |
| Logging/IP log sesuai preferensi privasi | 10 | buka settings |

**Connection check (jujur soal keterbatasan):** resolve 3 domain uji (mis. `doubleclick.net`,
`ads.google.com`, `googleads.g.doubleclick.net`) memakai resolver sistem. Klasifikasi:
NXDOMAIN / 0.0.0.0 / :: → *terblokir*; IP normal → *tidak terblokir*; campuran/timeout → *tidak pasti*.
Tampilkan catatan: DoH di browser, VPN, atau per-app DNS dapat mengubah hasil.

### 6.4 Server Settings

Grup kartu, tiap item `Switch`/`Dropdown` + subtitle dampak:

- **Proteksi:** `protection_enabled`, `block_ttl_seconds` (0–3600), `ip_log_enabled`.
- **Privasi:** `block_chrome_prefetch`, `block_firefox_canary`, `block_private_relay`.
- **Koneksi otomatis:** `auto_connect_devices_enabled` (izinkan device auto-connect via link) — tampil sebagai
  toggle advanced dengan penjelasan risiko.
- **Safebrowsing:** `enabled`, `block_dangerous_domains`, `block_nrd`, `homoglyph_protection_enabled`,
  `typosquatting_protection_enabled`, `blocking_mode_settings`.
- **Blocking mode:** `NONE | NULL_IP | REFUSED | NXDOMAIN | CUSTOM_IP` (+IPv4/IPv6 custom, validasi IP).
- **User rules:** `user_rules_settings { enabled, rules[] }`.
- **Access settings:** `enabled`, `allowed_clients[]`, `blocked_clients[]`, `block_known_scanners`,
  `blocked_domain_rules[]`.

**FR-S1** Semua update memakai `PUT /oapi/v1/dns_servers/{id}/settings` dengan **payload parsial**
(hanya field yang berubah) + optimistic UI + rollback.
**FR-S2** Debounce 350 ms per field; gabungkan perubahan berurutan menjadi satu PUT.
**FR-S3** Jangan hard-gate fitur berdasarkan plan. `access_settings` ternyata diterima pada plan
STARTER; bila API menolak, tampilkan pesan dari `INSUFFICIENT_LICENSE_TYPE`. Custom blocking IP
mengikuti validasi API.

### 6.5 Filter Lists

- Sumber: `GET /oapi/v2/filter_lists` (INTERNAL + CUSTOM, `type`, `rules_count`, `categories`, `tags`).
- Status aktif: `DNSServerSettings.filter_lists_settings.filter_list[{filter_id, enabled}]` + global `enabled`.
- UI: `SearchBar`, `FilterChip` kategori, item dengan switch; badge `CUSTOM`, `rules_count` versi pendek
  (1.2K, 45K), `time_updated` relatif.
- Toggle per item → PUT dengan seluruh array (karena field berupa array), merge di client agar tidak
  menghapus filter lain. Global `enabled` OFF → tampilkan banner "Semua filter dimatikan".
- **Tidak tersedia via API:** membuat/mengedit custom filter list (hanya baca) → tandai jelas.
- Lokalisasi: kirim `Accept-Language: id-ID` agar nama/deskripsi filter INTERNAL sesuai bahasa.

### 6.6 User Rules (Allow/Block domain) — pembeda utama

AdGuard DNS **tidak** punya endpoint denylist/allowlist terpisah; semuanya berupa **rule syntax AdBlock**
di `user_rules_settings.rules` (contoh: `||ads.example.com^`, `@@||site.com^`, `@@||site.com^$important`).

**FR-R1** Dua mode UI:
1. **Chip mode (default, ramah awam):** daftar domain dengan switch *Blokir/Izinkan*. Aplikasi meng-compile
   ke rule (`||domain^` untuk blokir, `@@||domain^` untuk izin) dan menyimpan origin mapping agar round-trip stabil.
2. **Editor mode (advanced):** textarea monospace, syntax highlight ringan, validasi per baris.

**FR-R2** Validasi: domain (termasuk wildcard/`*`), komentar (`!`), kosmetik rule ditandai "tidak didukung DNS".
Tampilkan error inline, jangan kirim payload invalid.

**FR-R3** Guardrail domain penting (seperti di referensi NextDNS): konfirmasi khusus sebelum memblokir
WhatsApp/Google/banking/domain AdGuard itu sendiri; peringatan trade-off saat mengizinkan domain iklan
bersama (mis. `doubleclick.net`).

**FR-R4** Deteksi konflik: rule blokir dan izin untuk domain sama → badge "Konflik", dengan penjelasan siapa menang
(allow rule biasanya menang; tetap tampilkan agar transparan).

**FR-R5** Batas jumlah rule dibaca dari `limits.user_rules` → counter "12 / 100 rule".

### 6.7 Parental Control

`parental_control_settings`: `enabled`, `block_adult_websites_enabled`, `engines_safe_search_enabled`,
`youtube_safe_search_enabled`, `blocked_services[{id, enabled}]`, `screen_time_schedule`.

- Daftar layanan: `GET /oapi/v1/web_services` (id, name, icon_svg) → render ikon SVG dengan fallback inisial.
- Jadwal: editor mingguan (`daily_schedule[]`: `day_of_week`, `periods[{start:{hours,minutes}, end:{...}}]`).
  **Batasan API (terkonfirmasi changelog v1.17):**
  - Maksimal **5 periode per hari**.
  - Batas **inklusif** `[start,end]`; periode **tidak boleh overlap** dan **tidak boleh bersambung**
    (mis. 08:00–12:00 lalu 12:00–15:00 ditolak).
  - **Tidak ada periode lintas tengah malam**; `start` tidak boleh > `end`.
  - `periods: []` = hari tanpa blokir. "Blokir sepanjang hari" = satu periode `00:00–23:59`.
  - `enabled`, `from_time`, `to_time` **deprecated** → jangan dikirim saat PUT; hanya dibaca sebagai fallback.
- **UX wajib:** kalau pengguna memilih rentang malam (mis. 20:00–06:00), app **memecah otomatis** menjadi
  `20:00–23:59` + `00:00–06:00` di hari yang sama, dengan preview "dipecah jadi 2 periode (batasan AdGuard)".
  Jangan biarkan request gagal 400.
- Time picker Material 3, validasi overlap & urutan di client, preview ringkas per hari.
- Aksi "Blokir semua layanan" butuh konfirmasi (dampak besar).

### 6.8 Devices

List: `GET /oapi/v2/devices?cursor&limit&search&dns_servers` (newest-first).

Kartu device: nama, tipe (`WINDOWS|ANDROID|MAC|IOS|LINUX|ROUTER|SMART_TV|GAME_CONSOLE|UNKNOWN`),
status proteksi, DNS server terkait.

Detail device:
- **Koneksi:** salin DoH/DoT/DoQ (`dns_addresses.*`), salin URL dengan auth, catatan Private DNS Android
  (`dns_over_tls_url`), tombol "Buka pengaturan jaringan".
- **Proteksi:** `PUT /oapi/v1/devices/{id}/settings` — `protection_enabled`, `detect_doh_auth_only`.
- **DoH auth:** POST/DELETE `/devices/{id}/doh_password`, PUT `/devices/{id}/doh_password/reset`.
  Password ditampilkan sekali (blur + tombol reveal), tidak di-cache.
  **Urutan wajib:** aktifkan password dulu → baru boleh menyalakan `detect_doh_auth_only`
  (jika tidak, API menolak `400`). `dns_addresses.*_with_auth_url` bernilai `null` sampai DoH auth aktif —
  tampilkan state "belum diaktifkan", bukan URL kosong.
- **iOS profile:** unduh `doh.mobileconfig` / `dot.mobileconfig` via `ACTION_CREATE_DOCUMENT` + share sheet.
- **Dedicated IPv4 (paid):** `GET /devices/{id}/dedicated_addresses`, POST/DELETE
  `/devices/{id}/dedicated_addresses/ipv4`; tampil dari `account/limits.dedicated_ipv4`.
- **Edit/hapus:** `PUT/DELETE /oapi/v1/devices/{id}`; hapus butuh konfirmasi + sebutkan konsekuensinya.

**FR-D1** Create device: pilih `dns_server_id` + `name` + `device_type` (default ANDROID). Validasi limit
`limits.devices` sebelum kirim; jika penuh tampilkan CTA upgrade info (tanpa link checkout).
**FR-D2** Empty state dengan instruksi 3 langkah ("Buat device → salin DoT → tempel di Private DNS").

### 6.9 Query Log

`GET /oapi/v1/query_log?timespan=LAST_HOUR_24&...&limit&cursor`.

- Item menampilkan: domain, waktu relatif, device, status (`filtering_info.filtering_status`), sumber
  (`filtering_type`: FILTERS / USER_FILTER / SAFEBROWSING / PARENTAL_* / TYPOSQUATTING / …), kategori,
  company, negara, DNSSEC.
- Filter: status (BLOCKED/ALLOWED/MODIFIED/ALL), device, kategori, company, negara, search domain.
  Parameter dikirim sebagai list — **filter yang sama wajib dikirim ulang di setiap halaman cursor**.
- Timespan: 1 jam, 24 jam, 7 hari, 30 hari, 90 hari (sesuai plan; jika 403 → tampilkan notice retensi).
- Pagination: infinite scroll dengan `cursor`; pull-to-refresh mereset cursor.
- Aksi baris: **Izinkan** / **Blokir** → menambahkan user rule (dengan konfirmasi, karena menyentuh semua device
  di server) + Undo.
- Clear log: `DELETE /oapi/v1/query_log` + konfirmasi ganda (aksi destruktif & tidak bisa dibatalkan).

### 6.10 Statistik

Endpoint: `/stats/time`, `/stats/domains`, `/stats/devices`, `/stats/companies`,
`/stats/companies/detailed`, `/stats/categories`, `/stats/countries`, `/stats/filter_lists`,
`/stats/blocked_parental_categories`.

- Ringkasan: `queries`, `blocked`, `companies` (dari `QueriesStats`).
- Timeline: bar/line chart ringan (Compose Canvas, tanpa library berat), bucket dari `time_millis`.
- Ranking list: top 10 domain/device/company/kategori/negara dengan bar proporsional + drill-down filter.
- Filter global (server/device/country) tersinkron dengan halaman Log.
- Semua data di-cache per (timespan, filter) dengan TTL 60 detik.

### 6.11 Preset Terkurasi

Disimpan sebagai katalog **bundled JSON** (`presets.json`) + versi aplikasi; v1.1 bisa sync dari GitHub.

| Preset | Isi (ringkas) | Target |
| :--- | :--- | :--- |
| **Set & Forget** | Protection ON, AdGuard DNS filter + filter komunitas low-breakage, safebrowsing ON, blocking NULL_IP, parental OFF | Pengguna baru |
| **Strict** | + filter agresif, NRD, typosquatting, homoglyph | Power user |
| **Family** | + adult block, safe search, blokir layanan tertentu, jadwal | Keluarga |
| **Low-blocking / Gaming** | Filter minimal, NRD OFF, allowlist game/voice | Gamer |

**FR-P1** Referensi filter **berdasarkan nama/tag**, bukan ID hardcoded; resolusi saat apply.
Jika filter tidak tersedia → apply sebagian + laporan "3 dari 4 filter diterapkan".
**FR-P2** Sebelum apply: dialog diff ("+5 perubahan, -1 perubahan"), simpan snapshot, lalu PUT.
**FR-P3** Undo 1 tap (restore snapshot) selama sesi.
**FR-P4** Default tidak menghapus user rules; opsi "bersihkan rule tambahan" hanya di advanced.

### 6.12 Backup & Restore (JSON)

Skema:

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

- **Tidak** menyertakan API key, DoH password, atau ID internal (ID dipetakan ulang saat import).
- Import: file picker / paste JSON → validasi skema → **diff preview** → eksekusi berurutan dengan progress
  + retry per langkah; rollback snapshot otomatis jika >50% langkah gagal.
- Ekspor berisi peringatan bahwa file memuat konfigurasi sensitif (bukan rahasia kredensial).

### 6.13 App Settings

- Mode Simple/Advanced, tampilkan fitur eksperimental.
- Bahasa (en/id, ikut sistem), tema (System/Light/Dark), Dynamic Color (Android 12+), ikon monokrom.
- Kelola API key, akun aktif, hapus cache.
- Update checker (GitHub Releases + SHA-256), info lisensi & disclaimer.
- Kunci biometrik opsional untuk membuka app.

---

## 7. Pemetaan API → Modul UI

| Modul | Endpoint | Field utama | Komponen M3 |
| :--- | :--- | :--- | :--- |
| Login | `GET /oapi/v1/user`, `/account/license` | email, license_type | `OutlinedTextField`, `Button`, `Snackbar` |
| Shell/akun | `GET /oapi/v1/accounts` | account_id, access_level | `DropdownMenu`, `AssistChip` |
| Server list | `GET /oapi/v2/dns_servers` | id, name, default, devices_count | `ListItem`, `RadioButton` |
| Server CRUD | `POST/PUT/DELETE /oapi/v1/dns_servers` | name | `AlertDialog` |
| Settings | `GET/PUT /oapi/v1/dns_servers/{id}/settings` | semua field §6.4 | `Card`, `Switch`, `SegmentedButton` |
| Filter lists | `GET /oapi/v2/filter_lists` + settings | filter_id, type, rules_count | `SearchBar`, `FilterChip` |
| User rules | settings `user_rules_settings` | rules[] | `TextArea`, `Chip`, `Badge` |
| Parental | settings `parental_control_settings`, `GET /web_services` | services, schedule | `Switch`, `TimePicker`, `Dialog` |
| Access | settings `access_settings` | clients[], domain rules | `TextField` + validasi |
| Devices | `GET /oapi/v2/devices`, `POST /oapi/v1/devices` | name, type, dns_addresses | `LazyColumn`, `FAB` |
| Device detail | `GET/PUT /devices/{id}/settings`, `doh_password`, `mobileconfig` | protection, DoH URL | `Card`, `Button`, copy chip |
| Query log | `GET /oapi/v1/query_log` | domain, time, filtering_info | `ListItem`, `FilterChip`, pill status |
| Stats | `/stats/*` | QueriesStats | Canvas chart, ranking rows |
| Limits | `GET /account/limits` | used/limit | `LinearProgressIndicator` |
| Backup | client-side | JSON | file picker, `AlertDialog` diff |

---

## 8. Future-Proofing & Ketahanan API

1. **Defensive parsing**: `ignoreUnknownKeys = true`, semua field non-esensial nullable + default.
2. **Dynamic boolean discovery**: key boolean baru pada settings yang belum ada di katalog → render di
   section "Fitur baru terdeteksi" dan kirim balik dengan nama aslinya.
3. **Katalog terpisah** (`settings_catalog.json`): title, description, risk level, simple/advanced,
   plan-gating, urutan. Bisa di-update tanpa rilis app (v1.1: remote catalog).
4. **Versioning**: cek path v2 lebih dulu; 404/410 → fallback v1; jika v1 hilang → arahkan user update app.
5. **Plan-aware**: semua fitur dibaca dari `license_type` + `limits`, tidak di-hardcode.
6. **Degradasi anggun**: 429 → backoff + `Retry-After`; 5xx → cache lama + banner "data mungkin usang";
   offline → read-only dari cache.
7. **API key expiry/revoke**: deteksi 401 → alur login ulang tanpa menghapus data lokal.
8. **Changelog watch**: pantau `https://adguard-dns.io/api/CHANGELOG.md` (raw markdown, dipakai juga oleh
   website KB). Target minimal: cek tiap rilis app + langganan RSS/commit. Setiap deprecation baru dicatat
   di backlog (contoh nyata: `device_ids`, `safebrowsing_enabled`, `from_time/to_time`).
9. **Field deprecated**: `DNSServer.device_ids` (dihapus Jan 2027) — jangan dipakai untuk menghitung device;
   gunakan `devices_count`.

---

## 9. Kebutuhan Non-Fungsional

| Aspek | Target |
| :--- | :--- |
| Ukuran APK | < 4 MB (R8 + resource shrinking) |
| Cold start | < 1.2 s (mid-range) |
| Permission | Hanya `INTERNET` + `ACCESS_NETWORK_STATE` |
| Keamanan | HTTPS-only (`usesCleartextTraffic=false`), `allowBackup=false`, key di Keystore, tanpa log kredensial |
| Privasi | Tanpa analytics/crash SDK pihak ketiga; tidak ada host selain `api.adguard-dns.com` (+ GitHub untuk update) |
| Aksesibilitas | Touch target 48dp, kontras WCAG AA, dukung font scale 200%, TalkBack label |
| i18n | English + Bahasa Indonesia (MVP), string resources, RTL-safe |
| Offline | Cache settings & log terakhir (Room/DataStore + TTL) |
| Rate limit | Debounce per field, single-flight per endpoint, backoff eksponensial |

---

## 10. Arsitektur & Tech Stack

| Layer | Teknologi |
| :--- | :--- |
| Bahasa | Kotlin, Coroutines, `StateFlow`/`SharedFlow` |
| UI | Jetpack Compose, Material 3, Dynamic Color, Compose Canvas untuk chart |
| Networking | OkHttp, `kotlinx.serialization` |
| Storage | Android Keystore (AES/GCM/NoPadding), DataStore/Room untuk cache |
| DI | Hilt (atau manual DI agar APK kecil) |
| Testing | JUnit, Turbine, MockWebServer (fixture dari OpenAPI spec), screenshot test |
| Build/CI | Gradle KTS, GitHub Actions, R8, signing via secrets |

Struktur modul (single-module + package):
`core/{network,keystore,model,catalog}` · `data/{repository,cache}` · `feature/{onboarding,home,settings,filters,rules,parental,access,devices,logs,stats,presets,backup,settingsApp}` · `ui/theme`.

Prinsip: repository per resource, `Result`-based error model, tidak ada business logic di Composable.

---

## 11. Pengujian

- **Contract tests**: fixture JSON dari spec asli; pastikan field baru/berubah tidak crash.
- **Pagination**: cursor, filter diulang per halaman, reset saat refresh.
- **Schedule**: batas inklusif, maks 5 periode, periode bersambung ditolak, **split otomatis lintas malam**,
  all-day `00:00–23:59`, save/load round-trip tanpa field deprecated.
- **DoH auth ordering**: `detect_doh_auth_only` tanpa password harus dicegah di UI (bukan 400).
- **Cursor + timespan**: window waktu tetap konsisten antar halaman statistik.
- **Counter `long`**: parsing angka > `Int.MAX_VALUE` tidak overflow.
- **Rule compiler**: `domain → rule → domain` round-trip; rule invalid ditolak; konflik terdeteksi.
- **Optimistic rollback**: PUT gagal/timeout mengembalikan state persis.
- **Plan gating**: tidak hard-gate; error `INSUFFICIENT_LICENSE_TYPE` dipetakan ke pesan. VIEWER semua aksi disabled.
- **Backup**: import file rusak/versi berbeda/ID asing → pesan jelas, tidak ada perubahan parsial tanpa laporan.
- **Security**: key tidak ada di log/cache file; screenshot app di background disamarkan (FLAG_SECURE opsional).

Target: ≥ 80% coverage pada layer repository/rule engine; ≥ 100 unit test.

---

## 12. Metrik Keberhasilan

- Waktu untuk mematikan proteksi dari app dibuka: **< 5 detik**.
- Waktu "domain diblokir → diizinkan": **< 15 detik**.
- Nol crash saat API menambah field baru (uji dengan fixture "future").
- 100% aksi destruktif punya konfirmasi/undo.
- Rasio error mutasi (PUT gagal yang tidak ter-rollback): **0**.
- Retensi D7 untuk pengguna yang menyelesaikan onboarding: target ≥ 30%.

---

## 13. Risiko & Mitigasi

| Risiko | Dampak | Mitigasi |
| :--- | :--- | :--- |
| API v1 devices/dns_servers dihapus Jan 2027 | App lama rusak | Pakai v2 sejak awal + fallback + banner update |
| OAuth PKCE butuh approval B2B | Login terasa "manual" | MVP API key + deep link ke dashboard; ajukan PKCE jika perlu |
| Rate limit tak terdokumentasi | Toggle gagal | Debounce, single-flight, backoff, antrean mutasi |
| Plan gating membingungkan | User marah | Tampilkan alasan + badge plan; jangan error mentah |
| Filter list komunitas berubah ID | Preset gagal | Resolusi by name/tag + partial apply + laporan |
| Rule syntax kompleks | User salah config | Chip mode default, validasi, guardrail domain kritis |
| Query log besar | App lambat | Pagination cursor, cache, batasi default 100 item |
| Merek dagang "AdGuard" | Tak bisa di Play Store / takedown | Nama netral, disclaimer "tidak berafiliasi", tanpa logo AdGuard, distribusi GitHub/F-Droid |

---

## 14. Roadmap (indikatif)

| Milestone | Isi | Estimasi |
| :--- | :--- | :--- |
| **M0 — Foundation** | Project setup, API client, auth, keystore, model + fixture test | 1 minggu |
| **M1 — Read & Toggle** | Login, account/server switcher, Home, settings toggle dengan rollback, limits/license | 2 minggu |
| **M2 — Kontrol Konten** | Filter lists, user rules (chip + editor lengkap), parental + jadwal, safebrowsing, access settings | 3 minggu |
| **M3 — Devices & Insight** | Devices CRUD, DoH/DoT/DoQ, DoH auth, mobileconfig, dedicated IPv4, query log, stats, clear log | 3 minggu |
| **M4 — Polish & Advanced** | Preset, health audit, connection check, backup/restore, Simple/Advanced toggle, i18n, a11y, biometrik | 2 minggu |
| **M5 — Stabilisasi** | CI + release signing, 100+ unit test, docs/GitHub Pages, rilis pertama | 1–2 minggu |

Total indikatif: **±12–13 minggu** untuk 1 developer paruh waktu (MVP simple + advanced lengkap).

---

## 15. Open Decisions (sisa, butuh keputusan sebelum rilis)

1. **Distribusi & nama:** GitHub Releases + Obtainium (aman dari klaim merek) vs Play Store (perlu nama netral
   & kebijakan)? → rekomendasi: GitHub Releases dulu, Play Store menyusul dengan nama non-"AdGuard".
2. **Bahasa:** id + en (rekomendasi), atau id saja untuk v1?
3. **Preset:** bundled saja (offline, simpel) atau live-sync GitHub seperti referensi NextDNS?
4. **OAuth:** cukup API key, atau ajukan B2B untuk PKCE (pengalaman login lebih mulus)?

**Sudah diputuskan:** stack = Kotlin + Compose; target pengguna = seimbang (Simple default + Advanced lengkap).

---

## 16. Lampiran — Ringkasan Endpoint

**Auth & akun**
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

**Konten & policy**
`GET /oapi/v2/filter_lists` · `GET /oapi/v1/web_services` · `GET /oapi/v1/parental_control_categories` ·
`GET | POST /oapi/v1/dedicated_addresses/ipv4`

**Log & statistik**
`GET|DELETE /oapi/v1/query_log` · `GET /oapi/v1/stats/time` · `/stats/domains` · `/stats/devices` ·
`/stats/companies` · `/stats/companies/detailed` · `/stats/categories` · `/stats/countries` ·
`/stats/filter_lists` · `/stats/blocked_parental_categories`

**Enum & nilai penting**
`ConnectDeviceType`: WINDOWS, ANDROID, MAC, IOS, LINUX, ROUTER, SMART_TV, GAME_CONSOLE, UNKNOWN
`BlockingMode`: NONE, NULL_IP, REFUSED, NXDOMAIN, CUSTOM_IP
`StatsTimespan`: LAST_HOUR_1, LAST_HOUR_24, LAST_DAYS_7, LAST_DAYS_30, LAST_DAYS_90
`CategoryType`: ADS, TRACKERS, SOCIAL_MEDIA, CDN, OTHERS
`AccountAccessLevel`: OWNER, ADMIN, VIEWER
`DNSLicenseType`: STARTER, PERSONAL, TEAM, ENTERPRISE
`FilteringActionSource`: FILTERS, USER_FILTER, SAFEBROWSING, PARENTAL_*, NEWLY_REGISTERED_DOMAINS,
TYPOSQUATTING, HOMOGLYPH

---

*AdGuard DNS Configurator adalah proyek independen dan tidak berafiliasi dengan, tidak disponsori oleh,
dan tidak didukung oleh AdGuard Software Ltd. "AdGuard" adalah merek dagang pemiliknya.*
