# Architecture & Business Rules (Single Source of Truth)

Dokumen ini menyatukan **status arsitektur sistem terkini**, **arsitektur Anti-Manipulasi 3 Lapis**, **skema database & API**, **matriks otorisasi (RBAC + Segregation of Duties)**, serta **daftar roadmap & tech debt** sebagai panduan tunggal pengembangan **HSSE.Tech (`e.Obs` & `LSR`)** (`com.lowerzakum.lsr`).

---

## 1. System Snapshot & Tech Stack

| Komponen | Nilai / Standar Terkini |
| :--- | :--- |
| **Application Name / ID / Version** | **HSSE.Tech** (`com.lowerzakum.lsr`, **Version 1.1** `versionCode = 2`, **© 2025 HSSE.Tech**) |
| **Firebase Project** | `lowerzakum-482af` |
| **Android SDK / Language** | Min SDK 24, Target/Compile SDK 36, Kotlin `2.2.10`, AGP `9.5.3`, KSP `2.3.6` |
| **UI Layer** | Clean Splash (`HsseSplashScreen.kt`, tanpa loading bar) + **3-Tier Portal Onboarding (`GetStartedScreen.kt`)** + Clean Header & Rich Sidebar (`HsseSidebarDrawer.kt` + kartu profil user, tanpa tombol logout) + **3-Item Floating `+` Bottom Bar** (`Issues/Activity`, floating `+` **LSR/e.Obs** adaptif, `Dashboard`) + `UnifiedActivityScreen` (isu negatif saja, kode bare tanpa kapsul + cincin severity ikon status) + `IntegrityVerifierScreen` (`AppNavTab.INTEGRITY`) |
| **Local Storage & Vault** | Room `2.7.0` (`AppDatabase` **v8**, non-destructive `MIGRATION_3_4`..`MIGRATION_7_8`), `SecurityVault` (Android Keystore AES-256-GCM), Isolated Private Photo Vault (`filesDir/evidence_vault/`), `SharedPreferences` (dikecualikan dari cloud backup & device transfer) |
| **Capture, GPS & Anti-Tamper** | CameraX `1.5.0` (`CameraXCaptureDialog`, foto temuan **opsional** di e.Obs & LSR, foto profil via CameraX), Play Services Location `21.3.0` (`LocationGuard`), `ExifInterface` `1.4.2` (`EvidencePhotoHelper`), `AntiTamperCrypto` (SHA-256 Hash Chain + HMAC-SHA256), `SecurityNetworkClient` (TLS 1.3 HTTPS-only + `cleartextTrafficPermitted="false"`), semua URL gambar dinormalisasi ke `lh3` (`EObsRepository.normalizeLh3Url`) |
| **Cloud Backend 1** | Firebase Auth, Cloud Firestore (100 MB disk cache + cursor `startAfter` + delta `updatedAt` + `audit_ledger`), Firebase Storage, FCM |
| **Cloud Backend 2 & e.Obs** | **3-Tier Portal** (`STARTER_GAS` default `< 50` user, `GROWTH_CLOUDFLARE` `> 50` user, `ENTERPRISE_FIREBASE`) — Google Apps Script **`v4.0`** (`GoogleAppsScriptSnippet.kt` — `Audit_Ledger` + `append_ledger` + `photo_url` + `Profile_Photos`) + e.Obs Dual-Gateway (**Cloudflare SaaS** `/api/login`, `/api/gateway`, `/api/tracker` **atau** **Own GAS** HTTPS `/exec` + opsional Groq API) |
| **Background Engine** | WorkManager `2.12.0` (`SyncWorker`, `DraftReminderWorker`, `CacheEvictionWorker`) + Foreground Polling (`20s` dengan backoff `20s -> 40s -> 80s -> 180s`) |
| **Test Suite** | `ScaleFeaturesUnitTest.kt` + `ExampleRobolectricTest.kt` + `ExampleUnitTest.kt` — **46 unit tests lulus** |

---

## 2. Arsitektur Anti-Manipulasi & Auditability (3 Lapis Pertahanan)

```mermaid
flowchart TD
    L1["LAPIS 1: INPUT LAPANGAN\n• CameraXCaptureDialog (Live Camera Only, NO Gallery)\n• LocationGuard (Block Mock GPS / Unavailable GPS)\n• Canvas Watermark + EXIF GPS/Time + filesDir/evidence_vault/\n• capturedAt & gpsTime Read-Only + Mode LATE ENTRY"]
    L2["LAPIS 2: TRANSMISI & PENYIMPANAN LOKAL\n• SecurityVault (Android Keystore AES-256-GCM)\n• SecurityNetworkClient (TLS 1.3 HTTPS-Only, cleartext=false)\n• HMAC-SHA256 (X-Signature + X-Request-Timestamp)\n• Strict Append-Only (NO DELETE / NO Historical Overwrite)"]
    L3["LAPIS 3: DATABASE & AUDIT\n• photo_sha256 + SHA-256 Hash Chaining (prevHash -> recordHash)\n• Room v8 (audit_ledger_events) + Firestore audit_ledger + GAS v4.0 Audit_Ledger\n• IntegrityVerifierScreen (Verify Integrity: VERIFIED / AUDITABLE vs TAMPERED)"]

    L1 --> L2 --> L3
```

### Aturan Kriptografi & Waktu (`AntiTamperCrypto.kt`)
1. **Genesis Hash**: `0000000000000000000000000000000000000000000000000000000000000000` (64 karakter `0`).
2. **Format Kanonik SHA-256**:
   - **e.Obs (UA/UC)**:
     `record_id | event_type | captured_at | gps_time | lat,lng,acc | category | status | photo_sha256 | prev_hash`
     *(Format `lat,lng,acc` memakai `Locale.US`: `%.6f,%.6f,%.1f`; jika tanpa foto memakai `"NO_PHOTO"`).*
   - **LSR (Life-Saving Rules)**:
     `record_id | lsr_rule_id | check_result | inspector_id | captured_at | gps_time | lat,lng,acc | photo_sha256 | prev_hash`
3. **Aturan Anti-Backdate & `LATE ENTRY`**:
   - `capturedAt` dan `gpsTime` berasal mutlak dari sistem/satelit saat kejadian dibuat (`read-only`, picker tanggal manual dihapus).
   - Mode pelaporan tertunda (`entryFlag = "LATE_ENTRY"`) mewajibkan `incidentDate` + `lateEntryReason` tanpa pernah mengubah `capturedAt`.
4. **Deteksi Tamper (`verifyLedgerChain`)**:
   - `CHAIN_BROKEN`: `event.prevHash != expectedPrevHash` (dimulai dari `GENESIS_HASH`).
   - `HASH_MISMATCH`: `computeRecordHashForEvent(event) != event.recordHash`.
   - `PHOTO_HASH_MISMATCH`: Hash SHA-256 file di `filesDir/evidence_vault/` tidak cocok dengan `event.photoSha256`.
   - `CLOCK_ANOMALY_GPS_DRIFT`: `|capturedAt - gpsTime| > 5 menit` (`300.000 ms`).
   - `CLOCK_ANOMALY_SERVER_FUTURE`: `capturedAt > serverReceivedAt + 2 menit` (`120.000 ms`).
   - `CLOCK_ANOMALY_NON_MONOTONIC`: `capturedAt < prevCapturedAt`.

---

## 3. Arsitektur Aliran Data Dual-Pipeline

```mermaid
flowchart TD
    UI["Jetpack Compose UI\n(SurveyView, EObsForm, Dashboard, Feed, FindingDetail, IntegrityVerifier)"] -->|"Intents / Actions"| VM["LsrViewModel (StateFlow)"]
    VM -->|"LocationGuard + Optimistic Append-Only Write"| Repo["LsrRepository / EObsRepository"]
    Repo -->|"Room v8 + AES-256-GCM Encrypted Outbox"| Room["Room SQLite (AppDatabase v8)"]
    Repo -->|"WorkManager Outbox & Maintenance"| Worker["SyncWorker / CacheEvictionWorker"]
    Repo -->|"TLS 1.3 + Cursor startAfter + Delta + audit_ledger"| FS["Cloud Firestore (lowerzakum-482af)"]
    Repo -->|"Watermarked JPEG <=1280px"| Storage["Firebase Storage"]
    Repo -->|"HTTPS + HMAC X-Signature + 25s Mutation Lock"| GAS["Google Apps Script v4.0 / Cloudflare SaaS"]
    Worker -->|"Retry Inspections, Findings & AuditLedgerEvent"| GAS
    GAS <-->|"LockService + flush() + Append-Only Ledger"| Sheets["Google Sheets:\nLSR_Inspections | LSR_Findings | Audit_Ledger | user"]
```

### Aturan Sinkronisasi, Pagination & Append-Only Caching
1. **Offline-First & Zero Data Loss**: Setiap jawaban survei, temuan, observasi `e.Obs`, dan event ledger ditulis lebih dulu ke Room v8 sebelum dikirim ke cloud.
2. **Cursor-Based Pagination (Keyset, bukan `OFFSET`)**: Daftar Temuan dan Aktivitas memuat batch `25` item memakai keyset `(timestamp, id)` di Room dan `startAfter(lastVisibleSnapshot)` + `FieldPath.documentId()` di Firestore, dipicu otomatis oleh *prefetching* pada **75% posisi scroll**.
3. **Multi-Layer Smart Cache & Append-Only Maintenance**:
   - L1 dibatasi maks. `250` item aktif (`capL1Window`) + `LruCache(200)` detail; L2 Room v8 + Firestore 100 MB di-revalidate via delta `updatedAt` (throttle 30s).
   - `CacheEvictionWorker` (setiap 24 jam) **TIDAK PERNAH menghapus `finding_items`, `eobs_observations`, `audit_ledger_events`, maupun file foto di `filesDir/evidence_vault/`**. Worker hanya memangkas notifikasi dibaca > 30 hari dan folder legacy `filesDir/evidence/` (> 50 MB) sambil melindungi semua path foto aktif.
4. **Rumus Skor Kepatuhan Tunggal**: `LsrRepository.calculateComplianceScore(yesCount, noCount)` menghitung `round((yes * 100.0) / (yes + no))` (`100` jika `yes + no == 0`). Nilai `NA` **tidak** dimasukkan ke penyebut maupun pembilang.
5. **25-Second Mutation Lock**: Mutasi temuan lokal menandai kunci `${timestamp}_${ruleId}_${area}` di `pendingLocalMutations` selama 25 detik agar polling latar belakang dari GAS tidak menimpa perubahan optimistik (*state flicker*).
6. **Full Retry Payload di `SyncWorker`**: Saat `SyncWorker` mengirim ulang `InspectionRecord` tertunda, daftar temuan terkait diambil ulang via `LsrDao.getFindingsByInspectionRecordId(recordId)`, dan seluruh `AuditLedgerEvent` yang belum sinkron (`isSynced = 0`) dikirim ke Firestore `audit_ledger` dan GAS `action=append_ledger` bertanda tangan HMAC.

---

## 4. Skema Data & Endpoint Kontrak

### A. Room Database v8 (`AppDatabase.kt`, `LsrModel.kt`, `EObsModels.kt`)
- `active_answers`: Draf jawaban survei LSR aktif.
- `inspection_records`: Arsip audit LSR + kolom forensik (`capturedAt`, `gpsTime`, `serverReceivedAt`, `latitude`, `longitude`, `accuracyMeters`, `entryFlag`, `incidentDate`, `lateEntryReason`, `prevHash`, `recordHash`).
- `finding_items`: Temuan deviasi K3 + lifecycle + SLA + kolom forensik & `photoSha256`.
- `action_history_logs`: Jejak log tindakan & komentar per temuan.
- `audit_ledger_events`: Buku besar kriptografi *append-only* (`sequenceIndex`, `recordId`, `module`, `eventType`, `lsrRuleId`, `category`, `status`, `actorId`, `capturedAt`, `gpsTime`, `serverReceivedAt`, `latitude`, `longitude`, `accuracyMeters`, `photoPath`, `photoSha256`, `prevHash`, `recordHash`, `entryFlag`, `incidentDate`, `lateEntryReason`, `encryptedPayload`, `hmacSignature`, `isSynced`).
- `app_notifications`: Notifikasi & pengingat lintas pengguna.
- `eobs_observations`: Cache observasi `e.Obs` terisolasi per `tenantKey` + kolom forensik & `photoSha256`.

### B. Cloud Firestore (`firestore.rules` & `firestore.indexes.json`)
| Path Koleksi | Fungsi | Kebijakan Akses |
| :--- | :--- | :--- |
| `users/{userId}` | Profil personil, `position`, `company`, `fcmToken`, `projectIds` | Read: authenticated; Create/Update: `request.auth.uid == userId` (`aiEnabled` immutable); Delete: `false`. |
| `projects/{projectId}` | Metadata workspace proyek, `ownerUid`, `memberUids`, `roles` | Read: authenticated; Create: `ownerUid == uid`; Update: `ownerUid` / `memberUids`; Delete: `ownerUid`. |
| `projects/{projectId}/inspections/{inspectionId}` | Arsip hasil audit LSR per proyek | Read/Create/Update: `isProjectMember(projectId)`; Delete: `isProjectAdminOrLead(projectId)`. |
| `projects/{projectId}/findings/{findingId}` | Temuan deviasi K3 + status lifecycle + SLA + evidence URL | Read/Create: `isProjectMember`; Update: `isProjectMember` + **SoD (`status != 'CLOSED' || isNotSelfPicClosure()`)**; Delete: `isProjectAdminOrLead`. |
| `projects/{projectId}/findings/{findingId}/action_logs/{logId}` | Jejak audit permanen & komentar langsung | Read/Create: `isProjectMember`; Update/Delete: `false` (*append-only*). |
| `projects/{projectId}/audit_ledger/{eventId}` | Ledger hash chain sinkron dari `SyncWorker` *(wajib tambah matcher append-only di `firestore.rules`)* | Append-only (`create` untuk member proyek, `update/delete: false`). |
| `projects/{projectId}/notifications/{notificationId}` | Tugas PIC, chat, dan pengingat push lintas user | Read/Create: `isProjectMember`; Update: hanya field `isRead`; Delete: `false`. |
| `system/config` | Global GAS Webhook URL & toggle sync | Read: `true` (non-PII agar Login Gate dapat bootstrap); Write: **`request.auth.token.admin == true`**. |
| `system/ping` | Verifikasi konektivitas Firestore | Read/Write: authenticated (`keys().hasOnly(['ping', 'user'])`). |

### C. Google Apps Script (`GoogleAppsScriptSnippet.kt` v4.0) & Google Sheets
- **Sheet `LSR_Inspections`**: `Timestamp (ISO)`, `Timestamp (ms)`, `Inspection ID`, `Inspector Name`, `Company`, `Area / Location`, `Compliance Score (%)`, `LSR Categories`, `Total Rules`, `YES`, `NO`, `NA`, `Raw Answers JSON`.
- **Sheet `LSR_Findings`**: `Timestamp (ISO)`, `Timestamp (ms)`, `Finding Key`, `Inspection ID`, `Inspector Name`, `Company`, `Area / Location`, `Rule ID`, `Category`, `Violation Question`, `Standard Reference`, `Severity`, `PIC Name`, `PIC Email`, `Observation Notes`, `Corrective Action`, `Status`, `Rating`, `Updated At (ms)`.
- **Sheet `Audit_Ledger`** *(21 kolom append-only)*: `sequence_index`, `record_id`, `module`, `event_type`, `lsr_rule_id`, `category`, `status`, `actor_id`, `captured_at`, `gps_time`, `server_received_at`, `latitude`, `longitude`, `accuracy_meters`, `photo_sha256`, `prev_hash`, `record_hash`, `entry_flag`, `incident_date`, `late_entry_reason`, `hmac_signature`.
- **Sheet `user`**: `name`, `email`, `role`, `company`, `password` (`sha256:...`), `uid`, `created_at`, `updated_at`, `photo_url` (`https://lh3.googleusercontent.com/d/<FILE_ID>`).
- **Endpoint Actions**:
  - `doGet`: `ping` (`version: "4.0"`), `sync_all`, `users`, `setup`.
  - `doPost`: `submit_inspection`, `update_finding`, `append_ledger`, `register_user`, `login_user`, `sync_user` / `upsert_user`, `setup`. Aksi `delete_*` ditolak dengan `code: "APPEND_ONLY_VIOLATION"`.

---

## 5. Aturan Otorisasi & Keamanan Aplikasi

### Matriks RBAC & Segregation of Duties (SoD)
| Aksi | Contractor / Field PIC | Specialist / Supervisor / Inspector | HSSE Operations Lead / Lead HSE Inspector / Admin | Self-Assigned PIC (pada temuan miliknya) |
| :--- | :---: | :---: | :---: | :---: |
| Membuat Inspeksi, Observasi e.Obs & Temuan | Ya (via CameraX + Verified GPS) | Ya (via CameraX + Verified GPS) | Ya (via CameraX + Verified GPS) | Ya |
| Mengirim Bukti Perbaikan (`ACTION_SUBMITTED`) | Ya (via CameraX Vault) | Ya (via CameraX Vault) | Ya (via CameraX Vault) | Ya |
| Menugaskan / Mengganti PIC | Tidak | Ya (bukan self-PIC) | Ya (bukan self-PIC) | **Ditolak (SoD)** |
| Verifikasi, Rating & Tutup (`CLOSED`) | Tidak | Ya (bukan self-PIC) | Ya (bukan self-PIC) | **Ditolak (UI + Firestore Rules)** |
| Membuka Kembali (`REOPENED`) | Tidak | Ya (bukan self-PIC) | Ya (bukan self-PIC) | **Ditolak (SoD)** |
| Menghapus Temuan / Observasi / Ledger | **Dilarang (Append-Only)** | **Dilarang (Append-Only)** | **Dilarang (Append-Only)** | **Dilarang (Append-Only)** |
| Audit Rantai Hash (`Verify Integrity`) | Ya (Read-Only Audit) | Ya (Read-Only Audit) | Ya (Read-Only Audit) | Ya (Read-Only Audit) |
| Ubah Link HTTPS GAS & Publish `system/config` | Tidak | Tidak | Admin Password (SHA-256) + Lockout 5x/30s; Firestore tulis butuh `admin == true` | N/A |

### Checklist Pengamanan Klien & Ekspor
- **Zero Gallery / Zero Mock GPS / Zero Manual Date**: Semua celah spoofing telah dihapus di level UI, Manifest, dan Security layer.
- **Autentikasi Ketat**: Login lewat tab `Akun Terdaftar` hanya melakukan autofill email; verifikasi password tetap wajib melalui Firebase Auth atau GAS `login_user` (plus 3 akun dummy demo eksplisit untuk testing lokal).
- **Proteksi Brute-Force Menu Admin Database**: 5 kali percobaan gagal mengunci input selama **30 detik**.
- **Anti-CSV Injection**: `ReportExporter.csvEscape` menyisipkan apostrof (`'`) di depan nilai berawalan `=`, `+`, `-`, `@`, `\t`, `\r`.
- **Anti-Backup Secret**: `backup_rules.xml` & `data_extraction_rules.xml` mengecualikan `lsr_auth_prefs.xml` dan `lsr_prefs.xml`.
- **Anti-Double Submit**: `LsrViewModel.submitReport()` dilindungi `_isSubmitting` dan live `LocationGuard` check pada `SubmitConfirmationDialog`.

---

## 6. Next Roadmap & Known Tech Debt

1. **Sinkronisasi `Code.gs` Root & Deploy GAS v4.0**:
   - File [`GoogleAppsScriptSnippet.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/data/GoogleAppsScriptSnippet.kt) sudah memakai kode **v4.0** (`Audit_Ledger`, `append_ledger`, `APPEND_ONLY_VIOLATION`), sedangkan [`Code.gs`](file:///Users/rullyberiandi/StudioProjects/LSR/Code.gs) di root masih v3.2. Samakan `Code.gs` dengan `GoogleAppsScriptSnippet.CODE_GS`, jalankan `setupSheets()`, dan deploy **New version** di script.google.com.
2. **Aktifkan Firestore `(default)` & Tambah Matcher `audit_ledger` di `firestore.rules`**:
   - Di Firebase Console (`lowerzakum-482af`): aktifkan database Firestore `(default)` (saat ini di emulator mengembalikan `NOT_FOUND`), tambahkan rule `match /audit_ledger/{eventId}` (*append-only*: `allow create: if isProjectMember(projectId); allow update, delete: if false;`) pada `firestore.rules`, lalu deploy `firestore.rules` & `firestore.indexes.json`.
   - Berikan Firebase Custom Claim `{ "admin": true }` kepada akun Admin untuk sinkronisasi global `system/config`.
3. **Verifikasi HMAC Sisi Server & Penambahan `storage.rules`** *(Tech Debt)*:
   - Pastikan Cloudflare Worker / GAS memverifikasi `X-Signature` & `X-Request-Timestamp` serta menolak replay/tampering.
   - Tambahkan `storage.rules` untuk membatasi upload `evidence/**` hanya bagi pengguna terautentikasi dengan batas ukuran file & tipe `image/*`.
4. **Pengujian Perangkat Fisik Nyata & Isolasi PII `users`**:
   - Uji pada perangkat Android fisik nyata untuk memvalidasi kamera CameraX, GPS satelit asli vs Mock Location, serta StrongBox TEE Keystore (`SecurityVault`).
   - Jika aplikasi berkembang lintas organisasi, pisahkan direktori PIC publik (`user_directory`) dari koleksi PII `users/{userId}`.
