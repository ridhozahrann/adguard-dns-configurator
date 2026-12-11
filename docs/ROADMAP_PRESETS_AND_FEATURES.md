# Roadmap: Community Presets & Feature Parity (AdGuard DNS Configurator)

Tujuan: aplikasi yang benar-benar berguna untuk pengguna AdGuard DNS. Pengguna harus bisa setup aman dalam 1 menit, memahami apa yang terjadi, dan tidak takut merusak konfigurasi.

Referensi: [ridhozahrann/nextdns-configurator](https://github.com/ridhozahrann/nextdns-configurator),
[yokoffing/NextDNS-Config](https://github.com/yokoffing/NextDNS-Config),
[khanh0209q/NextDNS-Config-Set-And-Forget](https://github.com/khanh0209q/NextDNS-Config-Set-And-Forget).

> Prinsip: **jangan menyalin mentah-mentah**. Preset NextDNS memakai HaGeZi/OISD, sedangkan katalog AdGuard DNS berbeda. Terjemahkan *prinsipnya* (tier blokir, skenario pemakaian, minim breakage) ke filter yang ada di AdGuard DNS.

## 0. Kondisi saat ini (baseline)

- Sudah ada: onboarding, Home (quota, health audit, connection probe), server settings, devices, query log, stats, user rules, access settings, parental (services + schedule), backup/restore dengan rollback, offline cache, update checker, multi-server.
- Preset: 4 preset generik (`SET_AND_FORGET`, `STRICT`, `FAMILY`, `LOW_BLOCKING`) di `feature/presets/PresetCatalog.kt`. Filter dicari lewat **nama** di katalog API (tahan perubahan ID), dan apply parsial dilaporkan.

## Fase 1: Validasi katalog filter (WAJIB sebelum desain preset)

- [x] Ambil daftar filter dari API (`tools/verify-api.ps1` atau endpoint filter lists) dan simpan snapshot nama, ID, kategori, dan jumlah rule ke `docs/filter-catalog-snapshot.json`.
- [x] Cek: apakah ada HaGeZi / OISD / 1Hosts / dsb. di katalog bawaan? Jika tidak, tandai sebagai kandidat **custom blocklist URL** (cek apakah API mendukung dan batas rule per tier akun).
- [x] Buat tabel mapping "konsep â†’ filter AdGuard" (lihat Fase 2) dan tandai filter yang tidak tersedia.
- Selesai bila: setiap preset punya daftar filter yang terverifikasi ada di katalog.

### Hasil Fase 1 (registry + katalog live)

Sumber: [AdguardTeam/HostlistsRegistry](https://github.com/AdguardTeam/HostlistsRegistry) (66 filter), disimpan di [filter-catalog-snapshot.json](filter-catalog-snapshot.json).

- **HaGeZi dan OISD tersedia**: HaGeZi Normal / Pro / Pro++ / Ultimate / Threat Intelligence / Most Abused TLDs / Bypass (DoH/VPN/TOR) / DynDNS / Badware Hoster, serta OISD Small dan Big. Jadi preset gaya yokoffing dan khanh bisa dibuat hampir setara, tanpa custom URL.
- **Tidak ada di registry**: "AdAway", "AdGuard Mobile Ads filter", "AdGuard Family". Preset `STRICT` dan `FAMILY` saat ini memakai nama itu, jadi kemungkinan hanya jalan parsial dan perlu diperbaiki. Family kemungkinan lebih tepat memakai Parental Control, bukan filter list.
- Catatan: registry publik sudah dikonfirmasi lewat `GET /oapi/v2/filter_lists` pada akun uji (66 entri, tanpa pagination).

Draft mapping (konsep â†’ filter, nama persis di registry):

| Konsep | Filter |
|---|---|
| Dasar | AdGuard DNS filter |
| Balanced / Pro | HaGeZi's Pro Blocklist atau OISD Blocklist Small |
| Strict / Pro++ | HaGeZi's Pro++ Blocklist (opsional OISD Big) |
| Threat | HaGeZi's Threat Intelligence Feeds, Phishing Army, Phishing URL Blocklist |
| Opsional ketat | HaGeZi's The World's Most Abused TLDs, Badware Hoster, DynDNS |
| Anti-bypass (Office) | HaGeZi's Encrypted DNS/VPN/TOR/Proxy Bypass |
| Tracker vendor | HaGeZi Samsung / Xiaomi / Apple / Windows-Office / dll. |
| Tambahan | HaGeZi Gambling, Anti-Piracy (opsional), Scam Blocklist, NoCoin |

Peringatan: HaGeZi Pro++/Ultimate dan OISD Big bisa melebihi batas rule akun. Tampilkan jumlah rule dan peringatan sebelum apply.

### Hasil pembacaan OpenAPI resmi (v1.17.4)

Sumber: `https://adguard-dns.io/api/swagger/openapi.json`.

- `GET /v2/filter_lists` mengembalikan filter **INTERNAL** dan **CUSTOM** (dengan `rules_count`). Satu ruang `filter_id` dipakai bersama settings server. Ini cukup untuk menampilkan jumlah rule dan peringatan batas.
- **Tidak ada endpoint untuk membuat/menghapus custom filter list** (hanya baca dan enable/disable lewat `FilterListItemUpdate{filter_id, enabled}`). Jadi fitur "tambah custom blocklist URL" **dicoret dari roadmap**, kecuali custom list sudah dibuat dari dashboard web. Kalau ada, app cukup menampilkan dan mengaktifkannya.
- Katalog internal punya kategori: `GENERAL`, `SECURITY`, `REGIONAL`, `OTHER`. Bisa dipakai untuk mengelompokkan UI preset dan saran filter regional.
- `GET /v1/account/limits` memberi batas `user_rules`, `access_rules`, `devices`, `dns_servers`, `dedicated_ipv4`, `requests`. Dipakai untuk peringatan sebelum apply.
- **Endpoint yang belum dipakai app**: `GET /v1/parental_control_categories` dan field `blocked_filtering_categories` (kategori parental di luar services), `GET /v1/stats/blocked_parental_categories`, `GET /v1/stats/companies/detailed`, serta dedicated IPv4 tingkat akun (`/v1/dedicated_addresses/ipv4`).
- **Setting server yang sudah ada di DTO**: `block_chrome_prefetch`, `block_firefox_canary`, `block_private_relay`, `ip_log_enabled`, `auto_connect_devices_enabled`, dan `access_settings.block_known_scanners`. Semuanya bisa masuk ke preset.
- Tidak ada endpoint filter lokal untuk rewrite atau schedule terpisah. Rewrite hanya lewat user rules (`$dnsrewrite`), dan schedule lewat `screen_time_schedule` di parental control.

Dampak ke rencana:
- Preset boleh mengatur: filter list, safebrowsing (4 toggle + blocking mode), parental (adult, safe search, kategori, services), `block_chrome_prefetch/firefox_canary/private_relay`, `ip_log_enabled`, `block_known_scanners`, dan `block_ttl_seconds`.
- Tambahkan di Fase 3: layar **kategori parental** (pakai `parental_control_categories`) dan statistik kategori parental yang diblokir.

## Fase 2: Preset bergaya referensi

Struktur data baru (ganti enum datar `PresetKind`):

```
PresetGuide (id, nama, sumber URL, deskripsi, catatan)
 â””â”€ Preset (id, guide, tier/skenario, filterNames[], toggles, logRetention, rules?, notes[])
```

### 2a. Guide "yokoffing-style" (tingkat blokir)
| Preset | Isi (diterjemahkan ke AdGuard) |
|---|---|
| Set & Forget | AdGuard DNS filter, Safe Browsing aktif, NRD/typosquat off, blocking mode default |
| Balanced | Set & Forget + AdAway + AdGuard Mobile Ads, dangerous domains on |
| Strict | Balanced + Peter Lowe's + tracker/threat filter yang tersedia, NRD + homoglyph + typosquat on |

### 2b. Guide "khanh-style" (skenario pemakaian)
| Preset | Isi |
|---|---|
| Phone & Laptop | Blokir ringan, zero-breakage, allowlist minimal |
| Home & PC | Blokir sedang, log retention pendek, DoH auth disarankan |
| Office | Blokir ketat untuk threat/phishing, access rules/IP dibatasi, parental off |

### 2c. Preset tambahan
- Family (sudah ada): AdGuard Family + parental + safe search.
- Low Blocking / Troubleshooting (sudah ada).

### 2d. UX preset
- [x] Switcher guide (chip/segmented) + kartu preset + catatan "kenapa filter ini" (expandable).
- [x] Diff preview sebelum apply (sudah ada, tampilkan juga filter yang **missing**).
- [x] **Snapshot otomatis sebelum apply**, lalu tombol **Undo** dan **Reset ke Set & Forget** (snapshot in-memory per sesi).
- [x] Apply per langkah dengan retry untuk kegagalan parsial.
- [x] Opsi "pertahankan / bersihkan" user rules dan access rules. Default: pertahankan.
- [x] String ID + EN untuk semua teks baru.
- Selesai bila: tiap preset bisa diterapkan, di-undo, dan hasilnya sesuai diff di server uji.

## Fase 3: Fitur AdGuard DNS yang bernilai bagi pengguna

Urut berdasarkan manfaat per usaha. Verifikasi dukungan endpoint dulu (API v1 bisa berubah).

1. **Troubleshooter 1-tap** (bernilai tinggi): ketika app/link gagal, tampilkan domain yang baru diblokir dari query log lalu "Allow" dengan 1 ketukan. Plus paket allowlist untuk app umum (WhatsApp, banking, dsb.) lewat user rules. Memakai `QueryLog` + `UserRules` yang sudah ada.
2. **Guardrail domain**: peringatan sebelum memblokir domain penting (Google, WhatsApp, banking, `adguard-dns.io`) atau mengizinkan domain iklan bersama.
3. **Health Audit lebih dalam**: tambahkan cek konflik allow/deny, filter tumpang tindih, kuota, dan tombol **Fix** 1-tap (perluas `HealthAudit.kt`).
4. ~~Custom blocklist URL~~: **tidak didukung API** (lihat hasil OpenAPI). Ganti dengan: tampilkan dan aktifkan custom list yang sudah ada di akun, plus kategori parental (`parental_control_categories`).
5. **DNS rewrites / rule syntax helper**: editor user rules dengan validasi, contoh `||domain^`, `@@||domain^`, `$dnsrewrite`, dan impor/ekspor.
6. **Private DNS helper (Android)**: salin hostname DoT, buka pengaturan jaringan, penamaan perangkat agar muncul di log. Connection probe sudah ada, lengkapi petunjuknya.
7. **Notifikasi/kuota**: peringatan saat kuota bulanan hampir habis (opsional WorkManager).
8. **Regional filters**: sarankan filter regional (mis. Indonesia) berdasarkan locale perangkat, tanpa GPS atau IP tracking.
9. **Widget / Quick Settings tile**: toggle protection cepat.
10. **Backup lanjutan**: paste JSON, diff live, daftar snapshot rollback.

## Fase 4: Kualitas & rilis

- [x] Unit test: `PresetCatalog` per preset (toggle, filter missing, idempotent), diff, undo/rollback (settings round-trip via `RollbackTest`).
- [ ] Fixture katalog filter asli di `app/src/test/resources/fixtures/`.
- [x] Perbarui README (daftar preset, guide, kredit sumber referensi). Screenshot baru masih perlu diambil.
- [ ] Uji manual di perangkat: apply, undo, offline, akun viewer/read-only.
- [ ] Rilis lewat workflow `release.yml` yang sudah ada.

## Urutan pengerjaan yang disarankan

1. Fase 1 (validasi katalog) â†’ 2. Fase 2 (preset + undo) â†’ 3. Troubleshooter + guardrail â†’ 4. Health Audit & custom blocklist â†’ 5. sisanya sesuai prioritas.

## Risiko

| Risiko | Mitigasi |
|---|---|
| Filter HaGeZi/OISD tidak ada di katalog AdGuard | Pakai padanan terdekat; tampilkan "missing"; opsi custom URL |
| Preset ketat merusak app harian | Default ke Balanced/Set & Forget, guardrail, Undo, troubleshooter |
| API berubah | Pencocokan filter lewat nama, `verify-api.ps1`, live smoke test |
| Batas rule custom list per tier | Tampilkan batas dan jumlah rule sebelum menambah |

## Keputusan (dari user)

- Bahasa dokumentasi: **English** (README dan docs berikutnya ditulis EN; UI tetap EN + ID).
- Preset: **dua gaya** (yokoffing + khanh). Sudah diimplementasikan di Fase 2.
- Custom blocklist: diminta "ya, sesuai tier akun". Catatan: API **tidak** punya endpoint pembuatan custom list, jadi yang bisa dilakukan adalah menampilkan dan mengaktifkan custom list yang sudah ada di akun (`type = CUSTOM`), serta menghormati batas tier lewat `account/limits` dan `license`.

## Status Fase 2 & Fase 3 (selesai)

- Fase 2: 8 preset dalam 3 kelompok (`yokoffing`, `khanh`, `Other`), filter sesuai nama di registry, tier eksklusif, catatan "Kenapa filter ini?" per preset, toggle `block_chrome_prefetch`, `block_firefox_canary`, `block_private_relay`, dan `block_known_scanners`, preview scrollable dengan daftar filter + peringatan total rule (>200k), plus unit test di `PresetCatalogTest`.
- Fase 2d (UX): switcher guide + kartu preset + catatan expandable, diff preview dengan filter **missing**, snapshot in-memory sebelum apply + tombol **Undo**, tombol **Reset ke Set & Forget**, dan opsi apply untuk **menghapus user rules / access rules** (default: pertahankan). Snapshot/rollback memakai mekanisme `SettingsCodec` + patch yang sudah ada.
- Fase 3 (item 1 — Troubleshooter): tab **Troubleshoot** di User Rules (`TroubleshootingPacks`) berisi 5 paket allowlist terkurasi (Messaging & Push, Microsoft & Windows Update, Apple & iCloud, Android & Samsung, Referral & Short Links), dengan inspeksi per domain, switch per domain, apply/remove 1-tap (otomatis mengaktifkan `user_rules_settings.enabled`), dan unit test di `TroubleshootingPacksTest`.
- Fase 3 (item 2 — Custom blocklists & batas tier akun): tab **All / Built-in / Custom** di `FilterListsScreen`, status sync/availability & URL sumber pada list `CUSTOM`, total aturan aktif + peringatan batas per tier (`STARTER` vs berbayar) di `FilterListsScreen` & `PresetsScreen`, serta batas `user_rules` dinamis dari `AccountLimits` di `UserRulesViewModel`, plus unit test di `FilterListsUiStateTest`.
- Fase 3 (item 3 — Health Audit lebih dalam): cek konflik allow/deny (dengan modifier `$important`, aturan domain polos, dan subdomain yang tidak dianggap konflik), deteksi filter tumpang tindih satu keluarga (HaGeZi Normal/Pro/Pro++/Ultimate, OISD Small/Big), peringatan total aturan aktif vs tier (`filter_rules_high`), plus 4 cek advisory sebelumnya (`user_rules_off`, `parental_bypass`, `too_many_filters`, `user_rules_limit`). Tombol **Fix** 1-tap membuka Devices, Filter lists, atau User Rules. Unit test di `HealthAuditTest`.
- Fase 3 (item 4 — Kategori parental): layar **Categories** dengan katalog dari `GET /v1/parental_control_categories`. Status per server dibaca dari `blocked_filtering_categories` dan **hanya bisa diedit bila field itu benar-benar dikembalikan** oleh `GET /settings`; jika tidak (perilaku akun saat ini), layar menampilkan katalog sebagai referensi dan penjelasan bahwa status tidak bisa dibaca, sehingga tidak pernah menimpa kategori secara buta. Label kategori tersedia EN + ID.
- Fase 3 (item 7 — Notifikasi kuota): worker WorkManager harian (opt-in), permission `POST_NOTIFICATIONS`, notifikasi 80% dan 95% maksimum sekali per level per bulan, toggle di App Settings.
- Fase 3 (item 9 — Quick Settings tile): `ProtectionTileService` untuk toggle proteksi server aktif, dengan state aktif/nonaktif/read-only/signed-out; `onClick` membaca settings terbaru sebelum menulis agar tidak membalik nilai yang sudah berubah di web.
- Fase 4 (parsial): README.md (EN) diperbarui dengan preset, troubleshooting packs, batasan API custom blocklist, kategori parental, quota alerts, tile, dan kredit referensi.

## UX & Dashboard Polish (v1.4.0)

- **Navigasi prediktif:** `BackHandler` menutup dialog/sheet, kembali ke halaman induk, lalu ke root tab; state tab dan nested page disimpan dengan `rememberSaveable` sehingga bertahan saat rotasi. Navigasi bottom bar selalu mereset nested page agar back tidak "nyangkut".
- **Dashboard selalu segar:** `DnsServerRepository` memancarkan `settingsRevision` setiap PUT settings berhasil, `HomeViewModel` berlangganan sehingga health/quota/protection ikut berubah setelah edit dari layar lain; ditambah pull-to-refresh, tombol refresh, dan label "Updated X min ago".
- **Home lebih ringkas:** hero protection, timestamp, quota, health (maksimal 3 temuan + "See all"), dan grid 6 aksi cepat (Presets, Filters, Rules, Devices, Stats, Log). Kartu Manage Server yang redundan dihapus; akses server manager lewat top bar.
- **Simple Mode:** ringkasan inti (Safe Browsing, Parental, User Rules) + link ke Services/Schedule/Categories/Rules; toggle detail hanya di Advanced. Header Settings punya pintasan ke tab App.
- **Feedback preset:** kartu hasil apply menampilkan filter aktif/nonaktif, filter yang dilewati, dan tombol **View filters**, tidak hilang setelah dialog ditutup.
- **Onboarding:** tombol **Paste** untuk API key. Language picker sengaja ditunda (butuh appcompat locales).
- **Rename:** label aplikasi menjadi **Adguard DNS Configurator** (EN + ID).

## Dicoret / tidak didukung API

- **Custom blocklist URL baru**: tidak ada endpoint create/delete. App hanya menampilkan dan mengaktifkan list `CUSTOM` yang sudah ada di akun.
- **Statistik kategori parental** (`GET /v1/stats/blocked_parental_categories`): belum diimplementasikan; katalog + status kategori lebih bernilai lebih dulu.
- **Widget home screen / snapshot rollback persisten**: tile Quick Settings sudah ada; widget penuh dan riwayat snapshot lintas sesi belum dikerjakan.

## Sisa yang belum dikerjakan

- Uji manual di perangkat untuk tile, quota notification, dan alur kategori parental pada akun yang mengembalikan field kategori.
- Widget home screen (opsional) dan riwayat snapshot rollback persisten.
- Rotasi API key uji setelah verifikasi.
- Asumsi #8 (VIEWER dapat `GET /settings`) masih perlu akun shared/VIEWER.
