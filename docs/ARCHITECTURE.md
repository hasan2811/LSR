# System Architecture & Technical Design

## Overview
**HSSE.Tech (`e.Obs` & `LSR`)** dirancang menggunakan arsitektur modern Android berbasis **Unidirectional Data Flow (UDF)** dengan pola **MVI / MVVM (Model-View-Intent / Model-View-ViewModel)** untuk Jetpack Compose, diperkuat oleh **Arsitektur Anti-Manipulasi & Auditability 3 Lapis** (`com.example.security` + Room v8 + CameraX Vault).

---

## 1. High-Level Architecture Diagram

```mermaid
flowchart TD
    subgraph UI_Layer ["Presentation Layer (Jetpack Compose M3)"]
        Activity["MainActivity.kt (Single Activity + HsseSplashScreen)"]
        AppShell["LsrInspectionApp.kt (ModalNavigationDrawer + 3-Item Floating '+' Bottom Bar)"]
        Screens["Screens & Dialogs:\n• GetStartedScreen (3-Tier Onboarding) • LoginGateScreen\n• DashboardScreen • UnifiedActivityScreen / FeedScreen • EObsScreen\n• FindingsScreen & FindingDetailScreen\n• IntegrityVerifierScreen (Verify Integrity)\n• CameraXCaptureDialog (Live Camera + GPS)\n• SettingsScreen & ProfileScreen (Photo Vault + lh3)"]
    end

    subgraph Security_Layer ["Anti-Manipulation Security Layer (com.example.security)"]
        LocGuard["LocationGuard.kt\n(GPS Fix + Mock Location Blocker)"]
        Crypto["AntiTamperCrypto.kt\n(SHA-256 Hash Chain + HMAC-SHA256 + Verify)"]
        Vault["SecurityVault.kt\n(Android Keystore AES-256-GCM)"]
        NetSec["SecurityNetworkClient.kt\n(TLS 1.3 HTTPS-Only + X-Signature)"]
    end

    subgraph State_Layer ["State Management & ViewModel"]
        VM["LsrViewModel.kt (AndroidViewModel + StateFlow)"]
    end

    subgraph Data_Layer ["Data & Persistence Layer (Offline-First Append-Only)"]
        subgraph Local_Storage ["Local Persistence & Vault"]
            Room["Room SQLite v8 (AppDatabase.kt + MIGRATION_7_8)"]
            DAO["LsrDao.kt:\n• active_answers • inspection_records\n• finding_items • action_history_logs\n• audit_ledger_events (Append-Only)\n• eobs_observations • app_notifications"]
            PhotoVault["EvidencePhotoHelper.kt\n(Canvas Watermark + EXIF -> filesDir/evidence_vault/)"]
        end

        subgraph Cloud_Pipelines ["Dual-Pipe Cloud & Gateway Integration"]
            AuthMgr["FirebaseAuthManager.kt\n(Firebase Auth)"]
            FirestoreMgr["FirestoreManager.kt\n(Projects, Findings, Notifications, audit_ledger)"]
            Repo["LsrRepository.kt & EObsRepository.kt\n(GAS v4.0, Cloudflare SaaS, RTDB)"]
            Workers["SyncWorker / DraftReminderWorker / CacheEvictionWorker"]
        end
    end

    Activity --> AppShell
    AppShell --> Screens
    Screens -->|User Intents| VM
    Screens -->|Live Capture| LocGuard
    LocGuard -->|VerifiedFix| PhotoVault
    VM --> Security_Layer
    VM --> Local_Storage
    VM --> Cloud_Pipelines
    Cloud_Pipelines -->|HTTPS TLS 1.3 + X-Signature| NetSec
    FirestoreMgr <-->|Realtime Listeners| RemoteFirestore[("Cloud Firestore\nlowerzakum-482af")]
    Repo <-->|Signed HTTPS JSON| GoogleSheets[("Google Apps Script v4.0 /\nCloudflare SaaS")]
```

---

## 2. Layer Responsibilities & Contracts

### 2.1 Presentation Layer (`com.example.ui`)
- **Single-Activity Architecture**: [`MainActivity.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/MainActivity.kt) menjalankan `enableEdgeToEdge()`, inisialisasi Firebase (`lowerzakum-482af`), dan `HsseSplashScreen` (animasi helm `#059669` + half-gear `#262626` berputar 360°, tanpa loading bar, `HSSE.Tech`, `© 2025 HSSE.Tech • Version 1.1`).
- **Root Screen Shell**: [`LsrInspectionApp.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/ui/LsrInspectionApp.kt) mengelola `ModalNavigationDrawer` (`HsseSidebarDrawerContent` dengan kartu profil user & tanpa tombol logout), header bersih (judul halaman aktif, Notifikasi, Profil), **Bottom Bar 3 Tombol dengan Floating Center `+` CTA** (otomatis membuka Form `LSR` atau `e.Obs` sesuai modul aktif), `SurveyView` (dengan context gate Area + Company, dropdown PIC per company, & foto opsional CameraX saat `NO`), `EObsNewObservationForm`, dan `SubmitConfirmationDialog` (dengan cek `LocationGuard` real-time & mode `LATE ENTRY`).
- **Komponen Keamanan, Filter & Layar Fitur** (`com.example.ui.components` & `com.example.ui.screens`):
  - `GetStartedScreen` & `OnboardingModels`: Wizard 3-Tier portal progresif (`STARTER_GAS`, `GROWTH_CLOUDFLARE`, `ENTERPRISE_FIREBASE`) + isolasi konfigurasi Cloud per portal.
  - `CameraXCaptureDialog`: Dialog kamera CameraX `1.5.0` terintegrasi `LocationGuard`. Memblokir tombol shutter jika GPS mati atau terdeteksi *Mock Location*.
  - `SleekPickerComponents` & `ActivityFilterSheet`: `SleekDropdownField`, `SleekSearchFilterBar`, `ActivityFilterBottomSheet`, dan `ActivityDateRangePickerDialog` (layout rentang tanggal satu baris tanpa bertumpuk).
  - `IntegrityVerifierScreen`: Layar audit rantai hash (`AppNavTab.INTEGRITY`) yang menjalankan `verifyLedgerChain()` dan menampilkan status **`VERIFIED / AUDITABLE`**, **`TAMPERED`**, atau **`NO LEDGER EVENTS YET`**, lengkap dengan alasan kegagalan per baris.
  - `UnifiedActivityScreen` / `EObsScreen` / `FindingsScreen`: Menampilkan feed isu negatif terpadu `e.Obs` + `LSR`, tombol **Refresh** & **Filter** sirkular, kode tipe `UA`/`UC`/`SA`/`SC`/`NM` tanpa kapsul, serta **ikon status di dalam cincin melingkar berwarna severity** di pojok kanan atas kartu.
  - `FindingDetailScreen` & `EObsDetailDialog`: Detail deviasi *append-only* (`APPEND-ONLY` badge), tombol **Live Camera (Vault)**, penugasan PIC + SoD, normalisasi foto `lh3`, komunikasi langsung, dan kartu **`CRYPTOGRAPHIC AUDIT PROOF`** (`photoSha256`, `recordHash`, `prevHash`, `entryFlag`, `capturedAt`, `gpsTime`, `serverReceivedAt`).

### 2.2 Security Layer (`com.example.security`)
- [`LocationGuard.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/security/LocationGuard.kt): Mengambil lokasi akurasi tinggi via `FusedLocationProviderClient` (`PRIORITY_HIGH_ACCURACY`), memeriksa `location.isMock` (Android 12+) / `isFromMockProvider`, dan mengembalikan `LocationCheckResult` (`VerifiedFix`, `MockDetected`, `Unavailable`).
- [`SecurityVault.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/security/SecurityVault.kt): Mengelola kunci Master AES-256-GCM di `AndroidKeyStore` (`hsse_tech_aes256_gcm_master_v1`, StrongBox dengan fallback TEE) dengan format cipher `ENC_GCM_V1:<ivBase64>:<ctBase64>`, mengenkripsi pref sensitif (`writeSecurePref`/`readSecurePref`) serta `AuditLedgerEvent.encryptedPayload`.
- [`SecurityNetworkClient.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/security/SecurityNetworkClient.kt): Menyediakan `OkHttpClient` dengan `ConnectionSpec.MODERN_TLS` (TLS 1.3 & fallback TLS 1.2), interceptor pemblokir cleartext HTTP, `isValidHttpsUrl()` / `requireHttpsUrl()`, serta `buildSignedPostRequest()` & `buildSignedPutRequest()` (menghitung `X-Signature` HMAC-SHA256 atas `"$ts.$jsonBody"` + `X-Request-Timestamp` + `X-Integrity-Version` + `X-Device-Id`).
- [`AntiTamperCrypto.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/security/AntiTamperCrypto.kt): Menghitung SHA-256 file foto & string kanonik `e.Obs`/`LSR`, HMAC-SHA256, dan melakukan verifikasi berantai `verifyLedgerChain()` mulai dari `GENESIS_HASH`.

### 2.3 State Layer (`com.example.ui.LsrViewModel`)
- `LsrViewModel` bertindak sebagai *single source of truth* melalui `StateFlow`.
- Mengorkestrasi `auto-save` draf inspeksi, eksekusi `runIntegrityAudit()` untuk `IntegrityVerifierScreen`, sinkronisasi dual-pipeline, filter multi-dimensi, dan manajemen session `e.Obs` & LSR.

### 2.4 Data Layer (`com.example.data`)

#### A. Database Lokal (Room v8)
- [`AppDatabase.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/data/AppDatabase.kt): SQLite Room (`version = 8`) dengan migrasi non-destruktif berantai `MIGRATION_3_4`, `MIGRATION_4_5`, `MIGRATION_5_6`, `MIGRATION_6_7`, dan `MIGRATION_7_8` (`dropAllTables = false`).
- **7 Entitas Utama**:
  1. `ActiveAnswer`: Draf survei LSR aktif.
  2. `InspectionRecord` (+ `InspectionSummary`): Arsip inspeksi LSR + metadata forensik (`capturedAt`, `gpsTime`, `serverReceivedAt`, `latitude`, `longitude`, `accuracyMeters`, `entryFlag`, `incidentDate`, `lateEntryReason`, `prevHash`, `recordHash`).
  3. `FindingItem`: Temuan K3 (`OPEN` / `ACTION_SUBMITTED` / `IN_REVIEW` / `CLOSED` / `REOPENED`), SLA, bukti vault, `photoSha256`, & hash chain.
  4. `ActionHistoryLog`: Log aktivitas & komentar langsung per temuan.
  5. `AuditLedgerEvent` (`audit_ledger_events`): Tabel *append-only* (`@Insert(onConflict = ABORT)`) yang mencatat setiap event `LSR` / `EOBS` beserta `prevHash`, `recordHash`, `photoSha256`, `encryptedPayload` (AES-256-GCM), `hmacSignature`, dan `serverReceivedAt`.
  6. `AppNotification`: Notifikasi & pengingat lintas pengguna dengan deduplikasi `remoteId`.
  7. `EObsObservationEntity`: Cache observasi `e.Obs` per `tenantKey` + kolom forensik & hash.

#### B. Private Evidence Vault (`EvidencePhotoHelper.kt`)
- `processCapturedCameraPhoto(...)` menerima file mentah hasil `CameraX`, memutar sesuai orientasi EXIF, mengubah ukuran maks `1280px`, membakar watermark piksel permanen via `android.graphics.Canvas` (`HSSE.Tech | recordId | status | entryFlag`, waktu UTC `CAP / SAT`, koordinat `Lat/Lng ±Acc`), menyimpannya **eksklusif** di `context.filesDir/evidence_vault/`, menyematkan tag EXIF GPS/DateTime, lalu menghitung SHA-256 pada byte JPEG final (`photoSha256`).

#### C. Background Sync & Maintenance (`SyncWorker.kt`)
- **`SyncWorker`**: Mem-flush `InspectionRecord`, `FindingItem`, dan `AuditLedgerEvent` (`isSynced = 0`) ke Firestore (`projects/{id}/audit_ledger`) serta GAS v4.0 (`action=append_ledger`) melalui `SecurityNetworkClient` bertanda tangan HMAC, lalu merekam `serverReceivedAt` dari server.
- **`CacheEvictionWorker`**: Berjalan tiap 24 jam, mematuhi aturan **Append-Only**: tidak pernah menghapus `finding_items` maupun file di `evidence_vault/`. Hanya memangkas notifikasi dibaca > 30 hari dan folder legacy `evidence/`.
- **`ReportExporter`**: Ekspor PDF A4 & CSV via `FileProvider` (dilindungi `csvEscape()` anti-formula injection).

---

## 3. Data Flow: Alur Bukti Lapangan & Hash Chaining Anti-Manipulasi

```mermaid
sequenceDiagram
    autonumber
    actor User as Inspector / PIC
    participant Cam as CameraXCaptureDialog
    participant GPS as LocationGuard
    participant Vault as EvidencePhotoHelper
    participant Sec as SecurityVault & AntiTamperCrypto
    participant DB as Room v8 (AuditLedgerEvent)
    participant Net as SecurityNetworkClient (TLS 1.3 + HMAC)

    User->>Cam: Buka Live Camera (Vault)
    Cam->>GPS: acquireVerifiedLocation()
    alt Mock GPS / GPS Mati
        GPS-->>Cam: MockDetected / Unavailable
        Cam-->>User: Blokir Shutter & Tampilkan Peringatan
    else VerifiedFix (Lat, Lng, Acc, gpsTime)
        User->>Cam: Ambil Foto Langsung (CameraX)
        Cam->>Vault: processCapturedCameraPhoto()
        Vault->>Vault: Canvas Watermark + EXIF + Save filesDir/evidence_vault/
        Vault-->>Cam: CapturedEvidenceResult (photoSha256, capturedAt, gpsTime, geo)
    end

    User->>DB: Submit Laporan / Update Status (Opsional LATE_ENTRY)
    DB->>Sec: Ambil prevHash terakhir (atau GENESIS_HASH)
    Sec->>Sec: Hitung recordHash (SHA-256) & Enkripsi Payload (AES-256-GCM)
    Sec->>DB: Append AuditLedgerEvent (onConflict = ABORT)
    DB->>Net: SyncWorker -> buildSignedPostRequest() (HTTPS + X-Signature)
    Net-->>DB: serverReceivedAt dicatat (Read-Only Receipt)
```

---

## 4. Keandalan Offline-First & Strict Localization Parity
1. **Penyimpanan Lokal Terenkripsi Sebagai Prioritas**: Semua mutasi dicatat ke Room v8 dan dienkripsi `SecurityVault` sebelum pengiriman jaringan.
2. **Real Cloud State (Zero Dummy Mixing)**: `FirestoreManager` memulai state `users` dan `projects` sebagai list kosong; mode Demo Dummy (`DUMMY_ACCOUNTS`) hanya aktif jika user secara eksplisit memilih 1-Tap Demo Login.
3. **Strict Localization Parity**: Seluruh teks UI (termasuk 17 key `verify_integrity_*`, `late_entry_*`, `camera_vault_*`, dan `append_only_badge`) dirujuk lewat `AppStrings.get(key, language)` pada [`AppLanguage.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/data/AppLanguage.kt) dengan paritas 100% ID & EN.
