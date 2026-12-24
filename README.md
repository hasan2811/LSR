# HSSE.Tech — E.OBS & Life-Saving Rules (LSR) Inspector (Version 1.1)

[![Version](https://img.shields.io/badge/Version-1.1-emerald.svg)](CHANGELOG.md)
[![Android 14+](https://img.shields.io/badge/Platform-Android%2024%2B-green.svg)](https://developer.android.com)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20M3-blue.svg)](https://developer.android.com/jetpack/compose)
[![Compliance](https://img.shields.io/badge/Standard-IOGP%20459%20%7C%20OSHA-orange.svg)](https://www.iogp.org)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-purple.svg)](https://kotlinlang.org)

**HSSE.Tech (E.OBS & LSR)** adalah sistem pengawasan keselamatan kerja lapangan (*Health, Safety & Environment*) skala enterprise yang menggabungkan modul **e.Obs (Safety Observation)** dan **Life-Saving Rules (LSR) Audit** dalam satu aplikasi Android native dengan **Arsitektur Anti-Manipulasi & Auditability 3 Lapis** untuk industri berisiko tinggi (*Oil & Gas, Petrochemical, Mining, Heavy Construction*).

Aplikasi ini mendigitalisasi observasi bahaya & audit kepatuhan berbasis **IOGP Report 459** dan **OSHA 1910/1926**, menjamin keandalan *offline-first* (Room v8), mendukung sinkronisasi **Firebase Firestore**, **Google Apps Script v4.0 (`Audit_Ledger`)**, serta memberikan pilihan bebas API Gateway untuk `e.Obs` (**Cloudflare SaaS** atau **GAS Mandiri / Own GAS**).

---

## 📑 Dokumentasi Resmi Proyek

Untuk mempermudah pemahaman arsitektur, kepatuhan, dan panduan kontribusi bagi pengembang maupun AI agents:

| Dokumen | Deskripsi |
| :--- | :--- |
| 🧠 [**Project Context & Handover Snapshot**](docs/PROJECT_CONTEXT.md) | **Baca pertama kali** saat lanjut *vibecoding*: ringkasan baseline, fitur aktif, gotchas, & prompt sesi baru. |
| 📐 [**Architecture & Business Rules**](docs/ARCHITECTURE_AND_RULES.md) | *Single Source of Truth*: Room v8, Anti-Manipulasi 3 Lapis, skema Firestore/GAS v4.0, matriks RBAC + SoD, & roadmap. |
| 📝 [**Changelog (v2.5.0 / App v1.1)**](CHANGELOG.md) | Riwayat rilis terstruktur, 3-tier portal, foto profil `lh3`, UI/UX ringkas, dan anti-manipulasi. |
| 📘 [**Product Requirements Document (PRD)**](docs/PRD.md) | Visi produk, persona pengguna, cakupan 42 audit rules IOGP/OSHA, alur anti-spoofing, dan KPI. |
| 🏛️ [**System Architecture & Technical Design**](docs/ARCHITECTURE.md) | Arsitektur data MVI/MVVM, Security Layer, Room v8, Dual-Pipe Sync Engine, dan alur kriptografi. |
| 📊 [**Google Apps Script Blueprint (v4.0)**](docs/APPS_SCRIPT_BLUEPRINT.md) | Blueprint integrasi Sheets dua arah: `Audit_Ledger` append-only, `LockService`, 25s mutation lock, auth tab `user`, & HMAC. |
| 🛡️ [**Permissions, Authority & Security Matrix**](docs/PERMISSIONS_AND_SECURITY.md) | Arsitektur Anti-Manipulasi 3 Lapis, matriks hak akses (RBAC & SoD), aturan Firestore, & backup hardening. |
| 🤖 [**AI Development & Vibecoding Guide**](docs/AI_DEVELOPMENT_GUIDE.md) | Panduan komprehensif bagi AI Agent & Developer, aturan Ponytail YAGNI, indeks file kode, & resep debugging. |
| ⚡ [**AI Agents Ruleset**](AGENTS.md) | Aturan operasional global untuk coding assistant (Claude, Antigravity, Cursor). |

---

## 🚀 Fitur Utama

- **Arsitektur Anti-Manipulasi & Auditability 3 Lapis**:
  1. *Lapis Input (Lapangan)*: **Live In-App CameraX Only** (`CameraXCaptureDialog` — tanpa galeri/kamera eksternal), **Anti-Fake GPS** (`LocationGuard` memblokir Mock Location), stempel watermark piksel permanen + metadata EXIF + `photo_sha256` di `filesDir/evidence_vault/`, serta kunci waktu `captured_at` / `gps_time` dengan mode eksplisit **`LATE ENTRY`**.
  2. *Lapis Transmisi & Penyimpanan Lokal*: Enkripsi **Android Keystore AES-256-GCM** (`SecurityVault`), jaringan **HTTPS-Only TLS 1.3 + HMAC-SHA256** (`X-Signature`, `cleartextTrafficPermitted="false"`), dan penyimpanan lokal **Append-Only** (tanpa fitur hapus/overwrite histori).
  3. *Lapis Database & Audit*: **SHA-256 Hash Chaining** (`prev_hash -> record_hash` dari `GENESIS_HASH`) di tabel `audit_ledger_events` (Room v8), sinkron ke Firestore `audit_ledger` & GAS `Audit_Ledger`, serta layar audit mandiri **`Verify Integrity`** (`IntegrityVerifierScreen`).
- **Offline-First Resilience & Multi-Layer Smart Cache**: Data audit dan `e.Obs` tersimpan aman di database lokal Room (`AppDatabase` v8, migrasi non-destruktif `MIGRATION_3_4` s/d `MIGRATION_7_8`) dengan *L1 bounded window (`250`) + `LruCache(200)`*, **cursor-based infinite scroll** (batch `25` + 75% prefetching), outbox `WorkManager` (`SyncWorker`, `CacheEvictionWorker`), dan *100 MB Persistent Cache* Firestore.
- **Native e.Obs Module & Dual-Gateway (Cloudflare SaaS / Own GAS)**: Pengguna bebas menghubungkan `e.Obs` ke **Cloudflare SaaS Gateway** (`https://app.hsse.tech` + `client_id` + JWT Bearer + AI HSE Assist) **atau** URL Web App HTTPS **Google Apps Script (`/exec`)** miliknya sendiri (dengan Tracker & Groq AI Assist opsional).
- **Dual-Pipeline Cloud Synchronization**:
  1. *Firebase Auth, Cloud Firestore & Storage (`lowerzakum-482af`)*: Autentikasi terverifikasi, multi-tenant workspace proyek (`Lower Zakum Offshore Operations`), sinkronisasi foto bukti lapangan berwatermark ke Firebase Storage, dan live stream tanpa data dummy.
  2. *Google Apps Script Enterprise Connector (`v4.0`)*: Ekspor data inspeksi, temuan, dan `Audit_Ledger` *append-only* ke Google Sheets.
- **Cross-User Push Notifications & Direct Communication**: Sinkronisasi token FCM (`LsrMessagingService`), notifikasi tugas PIC real-time, pesan langsung (`COMMENT`), dan tombol **Kirim Pengingat** (`REMINDER_PING`) langsung dari detail temuan.
- **Multi-Dimensional Filtering & Sleek Search**: Pencarian cepat (*clipping-free*) dan filter terpadu berdasarkan **Tanggal**, **Pengguna (Inspektur/PIC)**, **Tipe LSR**, **Perusahaan**, dan **Lokasi** pada tab Aktivitas & Temuan.
- **42 Rules Audit Engine & SLA Tracking**: Penilaian kepatuhan berbasis 7 modul LSR (42 aturan IOGP Report 459 & OSHA) dengan tombol jawaban ergonomis (*56dp*), pelacakan SLA otomatis (24 jam Kritis / 72 jam Tinggi), penugasan PIC, rating auditor (1–5 bintang), serta ekspor laporan **PDF** dan **CSV** (anti-formula injection).
- **3-Tier Progressive Portal & Isolasi Workspace (`GetStartedScreen.kt`)**: Pengguna baru masuk lewat jalur paling ringan (**Starter GAS** `< 50` user via tab `user` Google Sheets) sebelum naik ke **Cloudflare SaaS** (`> 50` user) atau **Firebase Enterprise** (skala ribuan user) — tanpa langsung diarahkan ke tenant enterprise sebelum setup, serta panel Cloud Settings yang otomatis menyembunyikan opsi gateway lain.
- **Unified Issues Feed, Clean Card & Dropdown Filter (`UnifiedActivityScreen.kt`, `ActivityFilterSheet.kt`)**: Seluruh isu negatif (`UA`/`UC`/`NM` + temuan LSR `NO`) menyatu dalam satu feed dengan filter **Dropdown (`SleekDropdownField`)** lengkap (Scope, Status, Custom Date Range, User, LSR Type, Company, Location). Kartu feed tampil bersih dengan kode tipe tanpa kapsul serta **ikon status di dalam cincin melingkar berwarna severity** (*Minor* kuning, *Major* oranye, *Serious* merah, *Safe* hijau).
- **Foto Profil, Foto Bukti Opsional & Normalisasi `lh3`**: Foto temuan pada form `e.Obs` & `LSR` bersifat **opsional** (namun tetap wajib via live **CameraX Vault** bila dilampirkan), foto profil dapat diubah dari halaman Profil/Sidebar, dan seluruh URL gambar cloud otomatis dinormalisasi ke `https://lh3.googleusercontent.com/d/<FILE_ID>`.
- **Clean Splash Screen & HSSE.Tech Branding (Version 1.1)**: Animasi SVG bersih helm HSE hijau statis (`#059669`) dengan roda gigi 8-gigi hitam charcoal (`#262626`) berputar mulus 360° tanpa loading bar, footer **© 2025 HSSE.Tech • Version 1.1**, header minimalis (hanya judul halaman aktif + notifikasi + profil), Sidebar Drawer (`HsseSidebarDrawer`) dengan kartu profil user (tanpa tombol logout di sidebar), serta **Bottom Bar 3 Tombol dengan Floating Center `+` CTA** adaptif (**LSR** / **e.Obs**).

---

## 🛠️ Persyaratan Sistem & Tech Stack

- **Android Studio**: Ladybug / Meerkat atau versi lebih baru
- **JDK**: Java 17 atau Java 21 (bundled JBR)
- **Android SDK**: Min SDK 24 (Android 7.0), Target SDK 36 (Android 16), Compile SDK 36
- **Gradle**: Gradle 9.6+ dengan AGP `9.5.3`, Kotlin `2.2.10`, KSP `2.3.6`
- **UI Framework**: Jetpack Compose (BoM `2024.09.00`) dengan Material 3
- **Database Lokal & Vault**: Android Room `2.7.0` (`AppDatabase` v8), Android Keystore AES-256-GCM
- **Kamera, Lokasi & Keamanan**: CameraX `1.5.0`, Play Services Location `21.3.0`, ExifInterface `1.4.2`, OkHttp `4.10.0` (TLS 1.3 + HMAC-SHA256)
- **Cloud & Background**: Firebase BoM `34.15.0` (Auth, Firestore, Storage, FCM), WorkManager `2.12.0`

---

## ⚡ Panduan Instalasi & Menjalankan Proyek

### 1. Clone & Konfigurasi Firebase Lokal
1. Clone repository resmi proyek dari GitHub (`origin`, branch `main`):
   ```bash
   git clone https://github.com/hasan2811/LSR.git
   ```
   *(Pastikan `git remote -v` selalu mengarah ke `https://github.com/hasan2811/LSR.git` saat melakukan `git push origin main`.)*
2. Buka Android Studio, pilih **Open** dan arahkan ke direktori root repository ini.
3. Letakkan file **`google-services.json`** proyek Firebase Anda ke folder `app/google-services.json` (file ini sengaja dikecualikan di `.gitignore` demi keamanan credential; project tetap dapat di-build tanpa file tersebut berkat `googleServices.missing.passthrough=true`).

### 2. Konfigurasi Keystore Debug
Aplikasi menggunakan keystore debug lokal. Jika file `debug.keystore` belum tersedia di direktori root, buat menggunakan JDK keytool:
```bash
keytool -genkey -v -keystore debug.keystore -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
```

### 3. Build, Unit Test & Install ke Emulator / Device
Jalankan Gradle task melalui Android Studio Terminal:
```bash
./gradlew :app:testDebugUnitTest :app:installDebug
```

Untuk meluncurkan aplikasi langsung ke perangkat (`package_name: com.lowerzakum.lsr`):
```bash
adb shell am start -n com.lowerzakum.lsr/com.example.MainActivity
```

---

## 🏛️ Struktur Direktori Proyek

```
LSR/
├── .gitignore                      # Proteksi secret (google-services.json, .env, *.jks, local.properties)
├── firebase.json                   # Konfigurasi Firebase CLI (rules & indexes)
├── firestore.rules                 # Security Rules Firestore (Validator Pattern + RBAC + SoD)
├── firestore.indexes.json          # Definisi indeks komposit Firestore (notifications & findings)
├── app/
│   ├── build.gradle.kts            # Konfigurasi modul aplikasi (applicationId: com.lowerzakum.lsr, v1.1)
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml # Izin least-privilege (INTERNET, CAMERA, LOCATION, POST_NOTIFICATIONS)
│       │   ├── res/xml/            # network_security_config.xml (cleartext=false), backup & file_paths
│       │   └── java/com/example/
│       │       ├── MainActivity.kt # Entry point activity, HsseSplashScreen & tema (AppThemeMode)
│       │       ├── security/       # Lapis Keamanan Anti-Manipulasi
│       │       │   ├── AntiTamperCrypto.kt      # SHA-256 hash chaining, HMAC, verifyLedgerChain()
│       │       │   ├── LocationGuard.kt         # GPS verification & Mock Location blocker
│       │       │   ├── SecurityNetworkClient.kt # TLS 1.3 HTTPS-only + X-Signature HMAC
│       │       │   └── SecurityVault.kt         # Android Keystore AES-256-GCM encrypted vault
│       │       ├── data/           # Layer Data (Room v8, Firestore, Auth, FCM, Sync, Export)
│       │       │   ├── AppDatabase.kt
│       │       │   ├── AppLanguage.kt
│       │       │   ├── CustomChecklistStore.kt
│       │       │   ├── EObsModels.kt & EObsRepository.kt
│       │       │   ├── EvidencePhotoHelper.kt   # Canvas watermark, EXIF, filesDir/evidence_vault/
│       │       │   ├── FirebaseAuthManager.kt
│       │       │   ├── FirestoreManager.kt
│       │       │   ├── FirestoreModels.kt
│       │       │   ├── GoogleAppsScriptSnippet.kt # Blueprint GAS v4.0 (Audit_Ledger)
│       │       │   ├── LsrChecklist.kt
│       │       │   ├── LsrDao.kt                # Append-only ledger & keyset cursor queries
│       │       │   ├── LsrMessagingService.kt
│       │       │   ├── LsrModel.kt              # Room entities incl. AuditLedgerEvent
│       │       │   ├── LsrRepository.kt
│       │       │   ├── NotificationHelper.kt
│       │       │   ├── ReportExporter.kt
│       │       │   └── SyncWorker.kt            # SyncWorker, DraftReminderWorker, CacheEvictionWorker
│       │       └── ui/             # Layer Presentasi (Compose Screens & Components)
│       │           ├── LsrInspectionApp.kt      # Shell navigasi, 3-item bottom bar & Survey/Submit
│       │           ├── LsrViewModel.kt          # State holder MVI/MVVM, Integrity & Dual-Module
│       │           ├── components/              # CameraXCaptureDialog, HsseSidebarDrawer, FilterSheet, SleekPickerComponents, Logo
│       │           ├── screens/                 # Layar fitur terisolasi
│       │           │   ├── HsseSplashScreen.kt
│       │           │   ├── GetStartedScreen.kt  # Wizard 3-Tier (Starter GAS / Cloudflare / Firebase)
│       │           │   ├── LoginGateScreen.kt
│       │           │   ├── DashboardScreen.kt
│       │           │   ├── UnifiedActivityScreen.kt # Feed isu terpadu (e.Obs + LSR)
│       │           │   ├── EObsScreen.kt
│       │           │   ├── FeedScreen.kt
│       │           │   ├── FindingsScreen.kt
│       │           │   ├── FindingDetailScreen.kt
│       │           │   ├── IntegrityVerifierScreen.kt # Layar Verifikasi Hash Chain & Audit Log
│       │           │   ├── SettingsScreen.kt
│       │           │   └── ProfileScreen.kt
│       │           └── theme/                   # Design System M3 (Color, Theme, Type)
│       └── test/java/com/example/
│           └── ScaleFeaturesUnitTest.kt         # Unit tests + Robolectric (46 tests total)
├── CHANGELOG.md                    # Riwayat versi & audit keamanan rilis
├── Code.gs                         # Script Google Apps Script (sync dengan GoogleAppsScriptSnippet.kt v4.0 sebelum deploy)
├── docs/                           # Dokumentasi Arsitektur, Rules, PRD, dan Security
├── AGENTS.md                       # Ruleset AI vibecoding & Ponytail YAGNI
└── gradle/                         # Wrapper & Version Catalog (libs.versions.toml)
```

---

## 🔒 Lisensi & Hak Cipta
Hak Cipta © 2025 HSSE.Tech (Version 1.1). Sesuai standar IOGP 459 & OSHA compliance standards.
