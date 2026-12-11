# UX & Dashboard Polish Plan

- **Status:** decided (keputusan owner sudah dicatat; Batch 1–2 sudah ada di kode)
- **Baseline:** `v1.3.0` (`da8e7eb`)
- **Scope:** Home dashboard, navigasi, state restoration, Simple Mode, preset feedback, onboarding, empty state.
- **Non-goal:** perubahan API/domain model, fitur baru (widget, snapshot persisten, statistik parental).
- **Catatan:** penilaian ini dari review kode/alur, **bukan** QA visual di perangkat. Belum ada emulator/HP yang terpasang.

---

## 1. Verdict

Fondasi aplikasi sudah bagus dan **dashboard di Home memang ada**. Tapi belum bisa disebut "easy to use" sepenuhnya karena ada tiga friction utama:

1. Back Android tidak menavigasi ke halaman induk.
2. Dashboard bisa menampilkan data basi setelah user mengubah setting.
3. State navigasi hilang saat rotasi.

Target UX pass ini: **dari "lengkap tapi padat" menjadi "jelas, cepat, dan tidak menyesatkan"** — tanpa mengorbankan Advanced Mode.

---

## 2. Dashboard saat ini (Home)

File: `app/src/main/java/dev/ridho/agdnsc/feature/home/HomeScreen.kt`

| Bagian | Isi | Catatan |
|---|---|---|
| Protection hero | ON/OFF, nama server, tombol turn on/off | Konfirmasi saat mematikan proteksi |
| Monthly quota | `used / limit`, progress bar, devices, badge plan | Warna bar: normal / 80% / 95% |
| Configuration health | Skor 0–100, severity, temuan + tombol **Fix** | Semua temuan dirender inline |
| DNS connection check | Status + tombol check ulang | Probe jaringan |
| Manage server | Tombol menuju tab Settings | Tidak membuka server manager |
| Presets | Satu tombol menuju layar Presets | Tidak ada indikator preset aktif |
| Activity | 3 TextButton sebaris: Stats / Query log / Devices | Target tap kecil, rawan overflow |
| Banner | Offline, stale, read-only, no server, error | Refresh hanya lewat banner stale |
| Footer | Disclaimer non-affiliation | — |

Shell/navigasi: `app/src/main/java/dev/ridho/agdnsc/feature/shell/AppShell.kt`

- Bottom nav: **Home / Settings / App**
- Top bar: nama server + `Switch server`
- Nested page memakai state internal `HomePage` dan `SettingsPage`

---

## 3. Temuan

### P1 — bug UX

#### P1-1. Tombol back Android keluar dari app
- **Bukti:** tidak ada `BackHandler` di seluruh `app/src/main/java/dev/ridho/agdnsc`.
- **Dampak:** dari Stats/Query Log/Devices/Presets atau sub-halaman Settings, tekan back → activity selesai, bukan kembali satu level.
- **Target:** back = tutup dialog/sheet → kembali ke halaman induk → baru keluar.

#### P1-2. Dashboard bisa basi
- **Bukti:**
  - `HomeViewModel` hanya reload saat `sessionRepo.activeServerId/state/servers` berubah.
  - `SettingsViewModel.flushLoop()` memanggil `serverRepo.patchSettings()` + `fetchSettings()`, tapi tidak memicu emisi `sessionRepo`.
  - Tidak ada pull-to-refresh (tidak ada `PullToRefresh*` di repo).
- **Dampak:** ubah setting atau apply preset → balik ke Home → health score, quota, dan status masih nilai lama sampai app di-restart / ganti server.
- **Target:** reload saat Home kembali aktif + pull-to-refresh + indikator "last updated".

#### P1-3. State navigasi hilang saat rotasi
- **Bukti:** `AppShell.kt` baris 133–135 memakai `remember`, bukan `rememberSaveable`.
- **Dampak:** rotasi / process recreation → balik ke Home tab dan halaman root.
- **Target:** tab dan nested page dipertahankan.

### P2 — kerapian & information architecture

#### P2-4. Home terlalu panjang dan tidak fokus
- Kartu Presets hanya berisi satu tombol; Activity berisi 3 TextButton sebaris.
- Health findings tidak dibatasi → makin banyak temuan, makin panjang.
- **Target:** quick actions ringkas + health maksimal 3 temuan + "Lihat semua".

#### P2-5. Duplikasi status
- Status proteksi muncul di hero card dan di finding health `protection`.
- **Target:** hero tetap sebagai status utama; finding tetap ada untuk audit, tapi beri label berbeda (mis. "Detail audit").

#### P2-6. Simple Mode belum benar-benar simpel
- **Bukti:** `SettingsScreen.kt` menampilkan Protection, Privacy, Safe Browsing (5 toggle), Filter, Parental, dan User Rules di Simple Mode. Yang disembunyikan hanya IP log, auto-connect, dan Access.
- **Target:** Simple Mode = ringkasan + link; detail toggle hanya di Advanced.

#### P2-7. Penamaan tab membingungkan
- Tab **Settings** = setting DNS per-server; tab **App** = setting aplikasi.
- Kartu **Manage server** justru pindah ke tab Settings.
- **Target:** rename tab (mis. **Home / DNS / App**) dan buat "Manage server" membuka server manager langsung.

#### P2-8. Feedback apply preset kurang
- Setelah apply hanya muncul banner + hitungan filter.
- Filter yang missing hanya terlihat di dialog preview; setelah dialog tertutup informasinya hilang.
- **Target:** kartu hasil apply (enabled/disabled/missing + link ke Filter lists), dan indikator preset aktif di Home/Presets.

#### P2-9. Onboarding & empty state
- API key field belum ada tombol paste; language picker belum ada.
- "No server" hanya banner; belum ada CTA membuat server.
- **Target:** paste button, CTA create server, empty state yang actionable.

---

## 4. Rencana implementasi

### Batch 1 — Navigasi & freshness (P1)

**1.1 BackHandler**
File: `AppShell.kt`

```kotlin
BackHandler(
    enabled = managerOpen || switcherOpen ||
        homePage != HomePage.MAIN || settingsPage != SettingsPage.SERVER || tab != 0
) {
    when {
        managerOpen -> managerOpen = false
        switcherOpen -> switcherOpen = false
        tab == 0 && homePage != HomePage.MAIN -> homePage = HomePage.MAIN
        tab == 1 && settingsPage != SettingsPage.SERVER -> settingsPage = SettingsPage.SERVER
        tab != 0 -> tab = 0
    }
}
```

Urutan prioritas: dialog/sheet → nested page → tab root → keluar app.

**1.2 State restoration**
File: `AppShell.kt`
- Ganti `remember` → `rememberSaveable` untuk `tab`, `homePage`, `settingsPage`.
- Enum aman disimpan sebagai `name`/ordinal bila ada masalah Bundle; rekomendasi: simpan ordinal.

```kotlin
var tab by rememberSaveable { mutableIntStateOf(0) }
var homePageIndex by rememberSaveable { mutableIntStateOf(0) }
var settingsPageIndex by rememberSaveable { mutableIntStateOf(0) }
```

**1.3 Pull-to-refresh + reload saat kembali**
File: `HomeScreen.kt`, `HomeViewModel.kt`, `AppShell.kt`
- Tambah `refreshing: Boolean` dan `lastUpdatedAt: Long?` di `HomeUiState`.
- `refresh()` set `refreshing = true`, selesai → `false` + `lastUpdatedAt = System.currentTimeMillis()`.
- Bungkus `LazyColumn` dengan `PullToRefreshBox` (Material 3; opt-in `@OptIn(ExperimentalMaterial3Api::class)`).
- Reload saat Home aktif kembali, dengan guard umur data (mis. 30 detik):

```kotlin
LaunchedEffect(tab, homePage) {
    if (tab == 0 && homePage == HomePage.MAIN) homeViewModel.refreshIfStale()
}
```

- `refreshIfStale()` juga memanggil `sessionRepo.refresh()` agar quota ikut ter-update.
- Tampilkan "Updated X min ago" di bawah top bar atau di kartu quota/health.

**1.4 Empty state CTA**
- Banner "no server" diberi tombol **Create server** yang membuka `ServerManagerDialog` langsung (bukan pindah tab).

**Acceptance Batch 1**
- Back dari tiap nested page kembali satu level; back di root keluar app.
- Rotasi tetap di tab/halaman yang sama.
- Ubah setting → balik Home → nilai ter-update (tanpa restart).
- Pull-to-refresh berfungsi; timestamp terlihat.

---

### Batch 2 — Rapikan dashboard (P2)

**2.1 Quick actions**
- Ganti kartu Presets + Activity dengan grid 2 kolom (atau `FlowRow`) berisi:
  **Presets, Filters, User rules, Devices, Stats, Query log**.
- Tiap item: icon + label + target minimal 48dp; tidak ada teks sebaris yang bisa overflow.
- Pastikan tetap muat di lebar 320dp dan font scale 1.3×.

**2.2 Health card ringkas**
- Tampilkan maksimal 3 temuan (prioritas severity tertinggi).
- Tombol **See all (N)** → bottom sheet / halaman `HomePage.HEALTH` yang memuat semua temuan + Fix.
- Jika tidak ada temuan: tampilkan state "All good" yang ringkas.

**2.3 Status & hierarki**
- Hero protection tetap paling atas.
- Quota dan health jadi dua kartu informasi utama berikutnya.
- Connection check dipindah ke bawah quick actions (info sekunder).
- Hapus kartu "Manage server" terpisah; pindahkan aksi rename/create/delete ke server switcher / top bar.

**2.4 Preset aktif (opsional, nilainya tinggi)**
- Tambah helper `PresetMatcher.bestMatch(settings, catalog): PresetKind?` yang membandingkan filter aktif + toggle utama.
- Tampilkan chip "Preset: Balanced" di kartu Presets; tap → buka layar Presets dengan guide yang sesuai.
- Tidak perlu menyimpan state tambahan; dihitung dari settings.

**Acceptance Batch 2**
- Home muat dalam ±1 layar tanpa scroll berlebihan pada HP standar.
- Semua quick action reachable 1 tap.
- Tidak ada overflow pada locale ID atau font besar.

---

### Batch 3 — Simple Mode & IA (P2)

**3.1 Rename tab**
- EN: **Home / DNS / App**
- ID: **Beranda / DNS / Aplikasi**
- Update `nav_*`, dokumentasi, dan screenshot. Perlu keputusan final dari owner.

**3.2 Simple Mode = ringkasan**
- `SettingsScreen`:
  - Simple: kartu ringkasan (Protection, Filters count, Safe Browsing, Parental) + tombol menuju detail.
  - Advanced: semua section yang sekarang.
- Tambahkan chip **Simple / Advanced** di header Settings agar mudah ditemukan (saat ini hanya di tab App).

**3.3 Konsistensi komponen**
- Gunakan `SectionCard` + `ToggleRow` yang sama; hindari campuran Button vs Switch untuk aksi yang sama.
- Pastikan semua toggle punya state pending + rollback (sudah ada; pertahankan).

**Acceptance Batch 3**
- User baru bisa menyelesaikan alur "apply preset → cek status" tanpa membuka Advanced.
- Simple Mode tidak menampilkan toggle tingkat lanjut.

---

### Batch 4 — Preset feedback & onboarding (P2)

**4.1 Hasil apply preset**
- Simpan `PresetOutcome` terakhir di `PresetsUiState`.
- Setelah sukses, tampilkan kartu:
  - filter enabled / disabled
  - daftar filter missing (jika ada)
  - tombol **View filters** dan **Undo**
- Jangan hilangkan informasi missing setelah dialog ditutup.

**4.2 Onboarding**
- Tombol **Paste** pada field API key (`LocalClipboardManager`).
- Link bantuan yang sudah ada dipertahankan.
- Language picker: **tunda** — butuh `AppCompatDelegate.setApplicationLocales` / appcompat dependency. Catat sebagai keputusan terpisah.

**4.3 Empty state Home**
- Saat `noServers`: ilustrasi/teks singkat + CTA **Create server** + **Refresh**.

---

## 5. File yang akan disentuh

| File | Perubahan |
|---|---|
| `feature/shell/AppShell.kt` | BackHandler, rememberSaveable, refresh on return, server manager CTA |
| `feature/home/HomeScreen.kt` | Pull-to-refresh, quick actions, health ringkas, empty state, timestamp |
| `feature/home/HomeViewModel.kt` | `refreshing`, `lastUpdatedAt`, `refreshIfStale()` |
| `feature/settings/SettingsScreen.kt` | Simple/Advanced summary |
| `feature/presets/PresetsScreen.kt` / `PresetsViewModel.kt` | Hasil apply persisten di state |
| `feature/onboarding/OnboardingScreen.kt` | Paste button |
| `res/values/strings.xml`, `res/values-in/strings.xml` | String baru EN/ID |
| `README.md`, `docs/ROADMAP_PRESETS_AND_FEATURES.md` | Update setelah implementasi |

Tidak ada perubahan pada layer network/DTO/domain, kecuali helper murni `PresetMatcher` (opsional).

---

## 6. Verifikasi

**Build & test (JDK 21):**

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug assembleRelease --console=plain `
  "-Dorg.gradle.java.home=C:\Program Files\Java\jdk-21.0.11"
```

**Manual QA (wajib, belum pernah dilakukan):**

- [ ] Back dari Stats, Query Log, Devices, Presets, dan tiap sub-halaman Settings
- [ ] Rotasi di tiap tab dan nested page
- [ ] Pull-to-refresh Home; ubah setting di tab lain → kembali → data ter-update
- [ ] Offline: banner + data cache + refresh gagal dengan pesan jelas
- [ ] Read-only (VIEWER): semua aksi edit nonaktif, banner terlihat
- [ ] Tanpa server: CTA create server berfungsi
- [ ] Lebar 320dp, font scale 1.3× dan 2.0×, locale ID (teks panjang)
- [ ] Dark/light/system theme
- [ ] Apply preset → hasil + Undo; filter missing terlihat setelah dialog ditutup

**Test otomatis yang layak ditambah:**
- Unit test `refreshIfStale` (guard umur data) jika logika diekstrak.
- Unit test `PresetMatcher` (jika Batch 2.4 dikerjakan).
- Tidak ada UI test instrumented saat ini; bisa ditunda.

---

## 7. Risiko & keputusan

| Risiko | Mitigasi |
|---|---|
| `PullToRefreshBox` masih experimental | Opt-in annotation; API stabil di Compose BOM 2025.04.01 |
| Auto-refresh menambah request | Guard 30 detik + hanya saat Home aktif |
| BackHandler bentrok dengan sheet/dialog | Prioritas eksplisit: dialog → sheet → nested → tab |
| Rename tab mengubah screenshot/docs | Lakukan di Batch 3, update README sekaligus |
| Simple Mode menyembunyikan aksi penting | Sediakan link jelas ke detail; Advanced tetap 1 tap |
| PresetMatcher false positive | Bandingkan filter terkelola + toggle utama; tampilkan sebagai "mirip", bukan klaim mutlak |

---

## 8. Urutan kerja yang disarankan

1. **Batch 1** — BackHandler + rememberSaveable + pull-to-refresh (paling terasa, risiko rendah).
2. Build + QA manual Batch 1, commit.
3. **Batch 2** — quick actions + health ringkas + empty state.
4. **Batch 3** — Simple Mode + rename tab (butuh keputusan owner).
5. **Batch 4** — preset feedback + onboarding paste.
6. Update README/roadmap + ambil screenshot.

Setiap batch: build hijau → commit terpisah → push. Jangan gabung Batch 1 dan Batch 3 dalam satu commit agar mudah di-review/rollback.

---

## 9. Keputusan (dari owner)

1. Nama tab: **Home / DNS / App** (ID: **Beranda / DNS / Aplikasi**).
2. Preset aktif di Home: **deteksi otomatis** dengan label "mirip" (Batch 2.4).
3. Simple Mode: **ringkasan + link saja**; semua toggle pindah ke Advanced.
4. Language picker: **ditunda**; UI mengikuti bahasa sistem.
