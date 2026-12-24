# Changelog

Seluruh perubahan penting pada **HSSE.Tech — E.OBS & LSR** (`com.lowerzakum.lsr`, App `versionName "1.1"`) didokumentasikan di file ini mengikuti standar [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

---

## [2.5.0] - 2026-12-24 — 3-Tier Portal Onboarding, Unified Issue Feed, Profile Photo, `lh3` Normalization & Clean Card/Filter UX

### Added
- **3-Tier Progressive Portal & Onboarding Wizard (`OnboardingModels.kt`, `GetStartedScreen.kt`)**:
  - Jalur masuk progresif tanpa auto-defaulting ke tenant enterprise: **Starter (`STARTER_GAS`)** sebagai default (< 50 user via GAS + Google Sheets tab `user`), **Growth (`GROWTH_CLOUDFLARE`)** (> 50 user via Cloudflare SaaS), dan **Enterprise (`ENTERPRISE_FIREBASE`)** (skala ribuan user via Firebase).
  - Isolasi portal penuh di `Settings -> Cloud Sync & Gateway`: hanya menampilkan konfigurasi portal aktif.
- **Foto Profil User & Dukungan `lh3` Penuh (`ProfileScreen.kt`, `HsseSidebarDrawer.kt`, `EvidencePhotoHelper.kt`, `GoogleAppsScriptSnippet.kt`)**:
  - Kartu Profil User di Sidebar (foto bulat/inisial, nama, role, perusahaan) + tombol **"Ubah Foto"** di `ProfileAccountContent` menggunakan live `CameraXCaptureDialog` dan menghapus kartu gelap `"CONNECTED FIREBASE AUTH"`.
  - Seluruh URL gambar (`EObsRepository.normalizeLh3Url`) dinormalisasi ke `https://lh3.googleusercontent.com/d/<FILE_ID>` di repositori, `SyncWorker`, Firestore (`photoURL`), `FindingDetailScreen`, dan GAS v4.0 (`Profile_Photos`, kolom `photo_url`, dan `findingPhotos`).
- **Foto Opsional pada e.Obs & LSR (`EObsScreen.kt`, `LsrInspectionApp.kt`, `LsrViewModel.kt`, `LsrRepository.kt`)**:
  - Form e.Obs menandai foto `(OPSIONAL)` dengan tombol hapus dan submit tetap aktif tanpa foto wajib; form LSR `SurveyView` memungkinkan lampiran foto CameraX opsional saat jawaban `NO`.
- **Unit Tests (`ScaleFeaturesUnitTest.kt`)**: Total **46 unit tests** lulus (termasuk normalisasi `lh3`, LSR roster filtering per company, onboarding validation, dan paritas lokalisasi ID/EN).

### Changed
- **Unified Issues Feed & Clean Card Visuals (`UnifiedActivityScreen.kt`, `EObsScreen.kt`, `FindingsScreen.kt`)**:
  - Penggabungan isu negatif e.Obs + temuan LSR `NO` ke satu feed terpadu; observasi positif (`SA`/`SC`) dan kepatuhan LSR `YES` dihitung pada KPI Dashboard.
  - Kode `UA`/`UC`/`SA`/`SC`/`NM` dan `LSR` tampil sebagai teks tebal berwarna tanpa kapsul; status (`Open`/`In Progress`/`Closed`) dan severity (`Minor` kuning, `Major` oranye, `Serious`/`Critical` merah, `Safe` hijau) diringkas menjadi **ikon status di dalam cincin melingkar berwarna** di pojok kanan atas kartu.
- **Filter Dropdown & Date Range Picker (`ActivityFilterSheet.kt`, `DashboardScreen.kt`, `SleekPickerComponents.kt`)**:
  - Seluruh panel filter dan pemilih PIC LSR terfilter per perusahaan menggunakan `SleekDropdownField`, serta perbaikan `ActivityDateRangePickerDialog` (`showModeToggle = false` dengan pill rentang tanggal satu baris).
- **LSR Context Gate & SoD Lifecycle**: Form LSR mewajibkan pemilihan Area/Lokasi & Perusahaan terlebih dahulu; alur SoD disatukan (`Open` hanya `Take Action` oleh Assigned PIC -> `In Progress` hanya `Confirm & Close` / `Reopen` oleh Pembuat).

---

## [2.4.0] - 2026-12-17 — Arsitektur Anti-Manipulasi 3 Lapis, CameraX Vault, Anti-Fake GPS & SHA-256 Audit Ledger

### Added
- **Lapis 1 — Input Lapangan Anti-Spoofing (`CameraXCaptureDialog.kt`, `LocationGuard.kt`, `EvidencePhotoHelper.kt`)**:
  - **In-App Live CameraX (`1.5.0`) Only**: Pengambilan foto bukti lapangan wajib melalui kamera langsung dalam aplikasi.
  - **Anti-Fake GPS (`LocationGuard`)**: Memvalidasi ketersediaan GPS dan memblokir `location.isMock` / `isFromMockProvider` sebelum shutter kamera maupun dialog submit laporan (`SubmitConfirmationDialog`) dapat dilanjutkan.
  - **Permanent Pixel Watermark + EXIF + `photo_sha256`**: Membakar stempel permanen di atas piksel JPEG (`HSSE.Tech | recordId | status | entryFlag`, `CAP/SAT` UTC, `Lat/Lng ±Acc`), menyematkan metadata EXIF GPS/DateTime (`androidx.exifinterface`), menyimpan file secara terisolasi di `filesDir/evidence_vault/`, lalu menghitung `photo_sha256` dari byte final.
  - **Mode `LATE ENTRY` Anti-Backdate**: `capturedAt` dan `gpsTime` dikunci *read-only*. Pelaporan tertunda menggunakan toggle eksplisit `LATE ENTRY` (`entry_flag = "LATE_ENTRY"`, `incident_date`, `late_entry_reason`) tanpa memodifikasi `captured_at`.
- **Lapis 2 — Transmisi & Vault Terenkripsi (`SecurityVault.kt`, `SecurityNetworkClient.kt`, `network_security_config.xml`)**:
  - **Android Keystore AES-256-GCM (`SecurityVault`)**: Mengenkripsi token sesi, API key, kredensial gateway, serta `AuditLedgerEvent.encryptedPayload` menggunakan hardware-backed Android Keystore (StrongBox dengan fallback TEE).
  - **HTTPS-Only (TLS 1.3) + HMAC-SHA256**: `network_security_config.xml` (`cleartextTrafficPermitted="false"`) dan `SecurityNetworkClient` memblokir semua trafik `http://` serta menandatangani request POST/PUT dengan header `X-Signature`, `X-Request-Timestamp`, `X-Integrity-Version`, dan `X-Device-Id`.
- **Lapis 3 — Append-Only Ledger, SHA-256 Hash Chaining & Integrity Verifier (`AppDatabase` v8, `AntiTamperCrypto.kt`, `IntegrityVerifierScreen.kt`)**:
  - **Room Database v8 (`MIGRATION_7_8`)**: Penambahan tabel `audit_ledger_events` serta kolom forensik (`capturedAt`, `gpsTime`, `serverReceivedAt`, `latitude`, `longitude`, `accuracyMeters`, `photoSha256`, `prevHash`, `recordHash`, `entryFlag`, `incidentDate`, `lateEntryReason`) ke `inspection_records`, `finding_items`, dan `eobs_observations`.
  - **Hash Chaining (`AntiTamperCrypto`)**: Menghitung `recordHash` dari `GENESIS_HASH` (`0` × 64) memakai format kanonik terstandar untuk `e.Obs` dan `LSR`, serta mendeteksi `HASH_MISMATCH`, `CHAIN_BROKEN`, `PHOTO_HASH_MISMATCH`, `CLOCK_ANOMALY_GPS_DRIFT`, `CLOCK_ANOMALY_SERVER_FUTURE`, dan `CLOCK_ANOMALY_NON_MONOTONIC`.
  - **UI `Verify Integrity` (`IntegrityVerifierScreen.kt`, `AppNavTab.INTEGRITY`)**: Layar audit end-to-end (akses dari Sidebar & Dashboard) yang menampilkan status **`VERIFIED / AUDITABLE`** vs **`TAMPERED`**, kartu **`CRYPTOGRAPHIC AUDIT PROOF`** pada detail LSR/e.Obs, serta **17 key lokalisasi** simetris ID/EN di `AppLanguage.kt`.
  - **Google Apps Script v4.0 (`GoogleAppsScriptSnippet.kt`)**: Penambahan sheet `Audit_Ledger`, endpoint `append_ledger`, dan penolakan `APPEND_ONLY_VIOLATION` untuk operasi hapus/timpa histori.
- **Unit Tests (`ScaleFeaturesUnitTest.kt` + Robolectric)**: Total **32 unit tests** lulus (termasuk verifikasi hash chain `e.Obs`/`LSR`, deteksi tamper foto/hash/chain/clock, AES-256-GCM round-trip, dan HTTPS + HMAC signature).

### Removed (Radical Anti-Tamper Enforcement)
- **Penghapusan Total Unggah Galeri & Kamera Eksternal**: Dihapus seluruh `PickVisualMedia` dan `TakePicture` dari `FindingDetailScreen.kt`, `FindingsScreen.kt`, `EObsScreen.kt`, `LsrInspectionApp.kt`, serta izin `READ_MEDIA_IMAGES` di `AndroidManifest.xml`.
- **Penghapusan Picker Tanggal Manual**: Dihapus mode tanggal `Auto`/`Custom` di formulir `e.Obs` dan `LSR`.
- **Penghapusan Seluruh Fitur Hapus / Overwrite Historis**: Dihapus `deleteFinding`, `deleteEObsObservation`, `deleteObservation`, `clearSyncedEObsCache`, tombol hapus UI, serta penghapusan temuan `CLOSED` di `CacheEvictionWorker` (kini hanya memangkas notifikasi dibaca > 30 hari dan folder legacy `evidence/`).
- **Penghapusan Cleartext HTTP**: Dihapus seluruh toleransi `http://` pada validator URL dan konfigurasi jaringan.

---

## [1.1.0] - 2026-12-17 — Clean HSSE.Tech Splash, Unified Feed, Floating `+` Bottom Bar & Dummy Demo Accounts

### Added
- **Clean Animated Splash Screen (`HsseSplashScreen.kt`)**:
  - Logo SVG helm HSE hijau (`#059669`) statis berpadu setengah roda gigi charcoal 8-gigi (`#262626`) berputar mulus 360° (*GPU-accelerated*), tanpa progress bar loading, dilengkapi branding **`HSSE.Tech`** dan footer **`© 2025 HSSE.Tech • Version 1.1`** (`versionCode = 2`, `versionName = "1.1"` di `app/build.gradle.kts`).
- **Clean Header, Rich Sidebar & 3-Item Floating `+` Bottom Bar (`LsrInspectionApp.kt`, `HsseSidebarDrawer.kt`)**:
  - Header ringkas: tombol **Sidebar** + logo + `"HSSE Tech"` di kiri, **Notifikasi Bell** (dengan badge unread → `NotificationsQuickSheet`) dan **Profil** (foto/inisial → Settings Profil) di kanan.
  - **Sidebar Drawer (`ModalNavigationDrawer`)**: Memusatkan seluruh modul (`Home`, `LSR Audit`, `e.Obs`, `e.Obs Tracker`, `LSR Form`, `e.Obs Form`), seluruh `Settings`, tema, bahasa `ID`/`EN`, panduan Apps Script, Support, About, dan Sign Out.
  - **Bottom Bar 3 Tombol**: Kiri (`Feed`), Tengah **Floating Circular `+` FAB** yang otomatis menyesuaikan form **LSR** atau **e.Obs** sesuai modul Feed aktif (`resolveContextFormModule`), dan Kanan (`Dashboard`).
- **Clean Feed & Right-Side Circular Filter (`FindingsScreen.kt`, `EObsScreen.kt`, `ActivityFilterSheet.kt`)**:
  - Header Feed bersih dengan tombol sirkular **Refresh** dan **Filter (`🎛️`)** di sisi kanan, pill filter status (`ALL RECORDS`, `OPEN`, `IN PROGRESS`/`IN REVIEW`, `CLOSED`, `MY PIC`), serta kartu beraksen warna kiri.
- **1-Tap Dummy Demo Accounts (`LsrViewModel.kt`, `LoginGateScreen.kt`, `EObsRepository.kt`)**:
  - 3 akun dummy siap pakai (`inspector@hsse.demo`, `pic@hsse.demo`, `admin@hsse.demo`, sandi `demo123`) beserta auto-seed data temuan LSR, observasi e.Obs, dan notifikasi PIC lokal untuk uji alur end-to-end sebelum koneksi backend aktif.

---

## [2.3.0] - 2026-12-17 — HSSE Tech Unified Branding, Native e.Obs Module & Dual-Gateway (Cloudflare SaaS / Own GAS)

### Added
- **Native `e.Obs` Module di Jetpack Compose (`EObsModels.kt`, `EObsRepository.kt`, `EObsScreen.kt`, `LsrViewModel.kt`)**:
  - **Pilihan Bebas API Gateway (`EObsGatewayMode`)**:
    1. **Cloudflare SaaS Gateway** (`https://app.hsse.tech` atau URL Worker kustom + `client_id`, autentikasi JWT Bearer via `/api/login`, `/api/gateway`, `/api/tracker`, `/api/img?id=...`, serta `aiAssist` bawaan).
    2. **GAS Mandiri / Own GAS** (pengguna bebas memakai URL Web App Google Apps Script `/exec` miliknya sendiri, opsional Tracker GAS URL, dan opsional Groq API Key pribadi untuk AI HSE Assist).
  - **Alur Lengkap `e.Obs`**: Session login & device ID, Feed **All Obs** dengan pencarian + filter status + *75% infinite scroll prefetch*, formulir terstruktur **+ New Obs** (`Photo` -> `Contractor` -> `Location` -> `Date/Time` -> `Detail` + **AI HSE Assist** -> `Type of Finding` -> `Type of Hazard` -> `Severity` -> `Assign To` terfilter ketat berdasarkan perusahaan kontraktor), detail observasi (*Take Action / In Progress*, *Confirm & Rate 1–5*, *Reopen*, *Send Reminder*, *Delete*), dan dashboard analitik **Tracker** (*Close-Out Rate + Open Rate = 100%*, distribusi kontraktor & lokasi).
- **Room Database v7 (`AppDatabase.kt`, `LsrDao.kt`)**:
  - Penambahan entitas `EObsObservationEntity` (`eobs_observations`) dengan *composite primary key* `(tenantKey, observationId)`, indeks performa `idx_eobs_tenant_ts` & `idx_eobs_sync`, serta migrasi non-destruktif `MIGRATION_6_7` dan dukungan outbox offline per tenant/gateway.
- **Unit Tests (`ScaleFeaturesUnitTest.kt`, `ExampleRobolectricTest.kt`)**:
  - Penambahan cakupan test hingga **25 unit tests** (KPI math `EObsTrackerStats`, pencocokan perusahaan kontraktor `isSameCompany`, resolusi URL gambar & config `Cloudflare` vs `Own GAS`, serta paritas **34 key lokalisasi `eobs_*` / `tab_eobs`** dalam ID & EN).

### Changed
- **Unified HSSE Tech Branding, Logo & Emerald Theme (`strings.xml`, `ic_launcher_*`, `ic_hse_logo.xml`, `Color.kt`, `Theme.kt`, `HseBrandLogo.kt`, `LoginGateScreen.kt`)**:
  - Nama aplikasi diperbarui menjadi **HSSE Tech**, dengan logo vektor dual-tone helm & industrial half-gear (**Emerald `#059669`** + **Charcoal `#262626`**), palet tema Emerald & Clean Slate (`#F8FAFC`), serta `HseBrandBadge` berbingkai emerald.
  - Navigasi bawah diperluas menjadi 5 tab ringkas (`Home`, `e.Obs`, `Activity`, `Findings`, `Settings`) di `LsrInspectionApp.kt`, lengkap dengan pintasan `e.Obs` di `DashboardScreen.kt` dan kartu gateway di `SettingsScreen.kt`.

---

## [2.2.0] - 2026-11-25 — Cursor-Based Infinite Scroll & Multi-Layer Smart Caching

### Added
- **Cursor-Based Pagination (Keyset, bukan `OFFSET`)**:
  - Room L2 menggunakan keyset cursor `(timestamp, id)` dengan batch size `25` item dan indeks komposit pada `inspection_records`, `finding_items`, dan `notifications` (`LsrDao`, `LsrModel`).
  - Cloud Firestore menggunakan `startAfter(lastVisibleSnapshot)` dengan tie-breaker `FieldPath.documentId()` (`FirestoreManager.fetchFindingsPageByCursor`) dan indeks komposit baru di `firestore.indexes.json`.
  - Compose UI (`FindingsScreen`, `FeedScreen`) menambahkan **75% scroll threshold prefetching** berbasis `snapshotFlow`, skeleton loader (*Initial Loading*), spinner bawah (*Append Loading*), banner *Append Error + Retry* tanpa menghapus data yang sudah tampil, serta footer *End-of-List*.
- **Multi-Layer Smart Caching & TTL Eviction (`LsrRepository`, `AppDatabase` v6, `CacheEvictionWorker`)**:
  - **L1 Memory Cache**: Bounded UI window (`MAX_L1_WINDOW_ITEMS = 250`) via `LsrRepository.capL1Window` + `LruCache<Int, FindingItem>(200)`.
  - **L2 Local Single Source of Truth**: `AppDatabase` ditingkatkan ke **v6** dengan migrasi non-destruktif `MIGRATION_5_6` (kolom `remoteDocId`, `updatedAt`, `cachedAt`, plus 10 indeks SQLite).
  - **Stale-While-Revalidate Delta Sync**: `revalidateFindingsDeltaIfStale` menarik dokumen Firestore dengan `updatedAt > MAX(updatedAt)` dan throttle 30 detik.
  - **Smart TTL Eviction (`CacheEvictionWorker`)**: Terjadwal setiap 24 jam via `WorkManager` untuk membersihkan temuan `CLOSED` yang sudah tersinkronisasi > 7 hari (cap 5.000 baris), notifikasi dibaca > 30 hari, dan cache foto lokal > 50 MB sambil melindungi seluruh foto temuan belum tersinkronisasi/belum `CLOSED`.
- **Resilience & Unit Tests (`LsrViewModel`, `ScaleFeaturesUnitTest`)**:
  - Search debounce 300ms dengan pembatalan `Job` aktif saat filter/pencarian/proyek berubah serta guard anti-double-fetch.
  - Penambahan cakupan test hingga **21 unit tests** (`l1WindowCap_retainsBoundedItemsWithoutDuplicates`, `cacheEviction_neverEvictsUnsyncedOrOpenFindings`, serta 6 key lokalisasi `paging_*`).

---

## [2.1.0] - 2026-11-25 — Enterprise Security Hardening, RBAC & GAS v3.2

### Added
- **Segregation of Duties (SoD) & RBAC (`LsrViewModel`, `FindingDetailScreen`, `FindingsScreen`, `firestore.rules`)**:
  - Penambahan `LsrViewModel.canManageOrVerifyFinding(...)` untuk membatasi aksi *Assign/Ganti PIC*, *Verify & Close*, *Reopen*, dan *Delete* hanya untuk peran berwenang (`HSSE Operations Lead`, `Lead HSE Inspector`, `Auditor`, `Supervisor`, `Inspector`, `Officer`, `Admin`) sekaligus melarang PIC yang ditugaskan memverifikasi atau menutup temuannya sendiri.
  - UI `FindingDetailScreen` menyembunyikan tombol hapus/ubah PIC dan menampilkan banner info Segregation of Duties untuk pengguna non-otoritas atau self-PIC.
- **Google Apps Script v3.2 Token Protection & Sheet User Auth (`Code.gs`, `GoogleAppsScriptSnippet.kt`)**:
  - Dukungan opsional `APP_API_TOKEN` melalui `PropertiesService.getScriptProperties()` (`validateRequestToken` pada `doGet` & `doPost`), serta indikator `appTokenProtected` pada respons `ping`.
  - Penambahan tab `user` terpusat + `setupSheets()`, `register_user`, `login_user`, dan hashing SHA-256 server-side.
- **Global Config Sync via Firestore (`system/config`) & Admin Database Lock (`LoginGateScreen`, `SettingsScreen`)**:
  - Konfigurasi URL `/exec` dapat dikunci dengan password admin SHA-256 dan dipublikasikan ke Firestore `system/config` oleh pengguna dengan custom claim `admin == true`.
- **Unit Tests (`ScaleFeaturesUnitTest.kt`)**:
  - Penambahan cakupan test hingga **19 unit tests** (CSV formula injection, paritas rumus skor kepatuhan, RBAC + Segregation of Duties, Admin password hash, 25s Mutation Lock, GAS v3.2 security invariants, filter multi-dimensi, dan paritas lokalisasi).

### Changed
- **Sync & Retry Resilience (`SyncWorker.kt`, `LsrDao.kt`, `LsrViewModel.kt`)**:
  - `SyncWorker.doWork` kini merekonstruksi payload penuh (`answers`, `applicableModules`, counts, dan `findings` via `LsrDao.getFindingsByInspectionRecordId`) saat melakukan retry `submit_inspection` ke GAS.
  - Polling latar belakang GAS (`silentBackgroundSync` & loop foreground) menerapkan *exponential backoff* (`20s -> 40s -> 80s -> 180s`) saat terjadi kegagalan beruntun.
- **Login Flow Security (`LoginGateScreen.kt`)**:
  - Tab `Akun Terdaftar` kini mengisi email ke formulir `Masuk`, mengosongkan input kata sandi, dan menampilkan banner pengingat agar pengguna selalu terautentikasi melalui kata sandi yang valid.

### Fixed
- **Audit Temuan Kepatuhan & Skor (`LsrRepository.kt`)**:
  - Penyelarasan rumus skor kepatuhan melalui `LsrRepository.calculateComplianceScore(yesCount, noCount)` (`YES / (YES + NO)`, `100%` jika 0 item dievaluasi) agar tidak menghitung item `NA` ke dalam pembilang/penyebut.
- **Double-Submit Protection (`LsrViewModel.kt`, `LsrInspectionApp.kt`)**:
  - Penambahan guard `_isSubmitting` pada `submitReport()` serta penonaktifan tombol konfirmasi/batal pada `SubmitConfirmationDialog` selama proses pengiriman berlangsung.
- **Firestore Path & Allowlist Alignment (`LsrRepository.kt`, `SyncWorker.kt`, `firestore.rules`)**:
  - Penghapusan penulisan ke koleksi root `findings` yang tidak memiliki matcher; seluruh operasi inspeksi dan temuan kini konsisten di bawah `projects/{projectId}/inspections` dan `projects/{projectId}/findings`.
  - Penambahan field `actionEvidenceNotes`, `reopenReason`, dan `ruleId` pada `isValidFindingWrite` di `firestore.rules` agar sync tidak ditolak `PERMISSION_DENIED`.
- **Admin Feedback Transparency (`LsrViewModel.kt`)**:
  - Kegagalan publikasi ke Firestore `system/config` (misalnya karena akun belum memiliki custom claim `admin`) kini menampilkan pesan peringatan yang jelas alih-alih tersimpan diam-diam.

### Security
- **Menghapus Celah Login Tanpa Password**: Penghapusan `onQuickLogin` dan `loginWithFirestoreUser` dari `LoginGateScreen` dan `LsrViewModel`.
- **Anti-Brute-Force Admin Unlock**: Penambahan lockout **30 detik** setelah **5 kali** percobaan password salah pada menu *Setup Database Apps Script* (`unlockDatabaseAdmin` & `saveAndTestDatabaseSetupFromLogin`).
- **Proteksi Password User Sheet (`Code.gs`)**: Penghapusan penimpaan kolom `password` pada `upsertUserInSheet` sehingga sinkronisasi profil (`sync_user` / `upsert_user`) tidak pernah menimpa kredensial pengguna yang sudah terdaftar.
- **Firestore Rules Hardening (`firestore.rules`)**:
  - Penambahan `isNotSelfPicClosure()` untuk memblokir penutupan temuan (`status == 'CLOSED'`) oleh PIC yang ditugaskan.
  - Pengetatan penghapusan inspeksi/temuan hanya untuk `isProjectAdminOrLead(projectId)`.
  - Pemisahan `/system/config` (tulis khusus `request.auth.token.admin == true`) dan `/system/ping`.
- **CSV Formula Injection Protection (`ReportExporter.kt`)**: `csvEscape()` kini menambahkan prefix `'` sebelum nilai yang diawali karakter formula (`=`, `+`, `-`, `@`, `\t`, `\r`).
- **Device Backup & Transfer Exclusion (`backup_rules.xml`, `data_extraction_rules.xml`)**: Mengecualikan `lsr_auth_prefs.xml` dan `lsr_prefs.xml` dari Auto Backup dan Device Transfer Android.

---

## [2.0.0] - 2026-10-15 — Dual-Pipeline Cloud, Multi-Filter & Settings Hub

### Added
- **Firebase Production Baseline (`lowerzakum-482af`)**: Autentikasi terverifikasi, `PersistentCacheSettings` 100 MB, upload foto bukti terkompresi (`EvidencePhotoHelper`), dan notifikasi FCM lintas pengguna (`LsrMessagingService`).
- **Google Apps Script 2-Way Connector (`v3.1`)**: `LockService.getScriptLock()`, `SpreadsheetApp.flush()`, dynamic header mapping, `sanitizeSheetText()`, dan **25-second Mutation Lock** di klien.
- **4-Tab Navigation & Settings Hub**: `DASHBOARD`, `FEED`, `FINDINGS`, `SETTINGS` dengan tema `SYSTEM`, `LIGHT`, dan `DARK` obsidian kontras tinggi.
- **Multi-Dimensional Filtering & Export**: `SleekSearchFilterBar` + `ActivityFilterBottomSheet` (Tanggal, Pengguna, Tipe LSR, Perusahaan, Lokasi) serta ekspor PDF A4 & CSV (`ReportExporter`).

---

## [1.0.0] - 2026-08-01 — Initial Offline-First Field Audit Engine

### Added
- **42 Rules IOGP Report 459 & OSHA Audit Engine**: 7 modul LSR dwibahasa (`ID`/`EN`) dengan tombol lapangan ergonomis `56dp`.
- **Room Persistence (`AppDatabase`) & SLA Engine**: Penyimpanan draf otomatis, manajemen siklus temuan (`OPEN` -> `IN_REVIEW` -> `CLOSED` / `REOPENED`), dan SLA otomatis 24 jam (Kritis) / 72 jam (Tinggi).
