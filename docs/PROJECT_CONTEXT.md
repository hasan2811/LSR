# Project Context & Vibecoding Handover Snapshot

Dokumen ini adalah **ringkasan konteks hidup (*living snapshot*)** agar setiap sesi *vibecoding* baru (Antigravity, Cursor, Claude Code, Copilot, Gemini CLI) langsung memahami status terkini aplikasi **HSSE.Tech (`e.Obs` & `LSR`)** tanpa harus menelusuri seluruh codebase dari awal.

---

## 1. Snapshot Baseline Saat Ini

| Komponen | Status Terkini |
| :--- | :--- |
| **App Name / ID & Version** | **HSSE.Tech** (`com.lowerzakum.lsr`, **Version 1.1** `versionCode = 2`, **© 2025 HSSE.Tech**) -> Firebase Project `lowerzakum-482af` |
| **GitHub Repository (`origin`)** | `https://github.com/hasan2811/LSR.git` (branch utama: `main` — selalu push ke remote ini) |
| **Build & Dependencies** | Kotlin `2.2.10`, AGP `9.5.3`, KSP `2.3.6`, Compose BoM `2024.09.00`, Firebase BoM `34.15.0`, Room `2.7.0`, CameraX `1.5.0`, Play Services Location `21.3.0`, ExifInterface `1.4.2`, WorkManager `2.12.0` |
| **Database Lokal** | Room `2.7.0` (`AppDatabase` **v8**, migrasi non-destruktif `MIGRATION_3_4`, `MIGRATION_4_5`, `MIGRATION_5_6`, `MIGRATION_6_7`, `MIGRATION_7_8`) |
| **Keamanan & Anti-Manipulasi** | **3 Lapis Pertahanan**: `CameraXCaptureDialog` + `LocationGuard` (Anti-Fake GPS) + `EvidencePhotoHelper` (Canvas Watermark + EXIF + `filesDir/evidence_vault/` + `photo_sha256`), `SecurityVault` (Android Keystore AES-256-GCM), `SecurityNetworkClient` (TLS 1.3 HTTPS-only + HMAC-SHA256), `AntiTamperCrypto` (SHA-256 Hash Chain), & `IntegrityVerifierScreen` (`AppNavTab.INTEGRITY`) |
| **Splash & UI Theme** | Clean Splash (`HsseSplashScreen.kt`: helm `#059669` statis + setengah gear 8-gigi `#262626` berputar 360°, tanpa loading bar, `HSSE.Tech`, `© 2025 HSSE.Tech • Version 1.1`), Emerald `#059669` + Slate `#F8FAFC`, `AppThemeMode` (`SYSTEM`, `LIGHT`, `DARK`) |
| **Navigasi & Portal** | **3-Tier Portal Terisolasi** (`OnboardingModels.kt`, `GetStartedScreen.kt`: `STARTER_GAS` default `< 50` user, `GROWTH_CLOUDFLARE`, `ENTERPRISE_FIREBASE`) + Clean Header + Rich Sidebar (`HsseSidebarDrawer.kt` + kartu profil user, tanpa tombol logout) + **3-Item Floating `+` Bottom Bar** (`Issues/Activity`, floating `+` **LSR/e.Obs** adaptif, `Dashboard`) |
| **Testing** | `ScaleFeaturesUnitTest.kt` + `ExampleRobolectricTest.kt` + `ExampleUnitTest.kt` (**46 unit tests** lulus: SLA, CSV anti-injection, RBAC/SoD, score parity, 25s lock, GAS v4.0, Filter, Theme, L1 cap, TTL safety, `e.Obs` Tracker/Gateway/Company, `lh3` URL normalization, Splash `v1.1`, Onboarding 3-Tier, LSR Roster filter, paritas ID/EN, SHA-256 Hash Chain & tamper checks, AES-256-GCM round-trip, & HMAC HTTPS) |
| **Credential & Backup Safety** | `.gitignore` memblokir `google-services.json`, `.env`, keystores, `local.properties`; `MainActivity.kt` bebas hardcoded key; `backup_rules.xml` & `data_extraction_rules.xml` mengecualikan `lsr_auth_prefs.xml` & `lsr_prefs.xml`; `network_security_config.xml` memblokir cleartext HTTP (`cleartextTrafficPermitted="false"`) |

---

## 2. Fitur & Teknologi yang Sudah Selesai

1. **Arsitektur Anti-Manipulasi & Auditability 3 Lapis (Strict Enforcement)**:
   - **Lapis 1 (Input Lapangan)**:
     - [`CameraXCaptureDialog.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/ui/components/CameraXCaptureDialog.kt): Kamera langsung dalam aplikasi (*no gallery*, *no external camera*).
     - [`LocationGuard.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/security/LocationGuard.kt): Memblokir *Mock Location* (`location.isMock` / `isFromMockProvider`) sebelum shutter kamera maupun dialog konfirmasi submit di [`LsrInspectionApp.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/ui/LsrInspectionApp.kt).
     - [`EvidencePhotoHelper.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/data/EvidencePhotoHelper.kt): Rotasi EXIF, resize maks `1280px`, watermark piksel permanen (`HSSE.Tech | recordId | status | entryFlag`, `CAP/SAT` UTC, `Lat/Lng ±Acc`), simpan ke `filesDir/evidence_vault/`, tanam EXIF GPS + DateTime, lalu hitung `photo_sha256`.
     - **Anti-Backdate & Mode `LATE ENTRY`**: `capturedAt` dan `gpsTime` dikunci *read-only*. Pelaporan terlambat memakai toggle `LATE ENTRY` (`entryFlag = "LATE_ENTRY"`, `incidentDate`, `lateEntryReason`) tanpa mengubah `capturedAt`.
   - **Lapis 2 (Transmisi & Penyimpanan Lokal)**:
     - [`SecurityVault.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/security/SecurityVault.kt): Enkripsi Android Keystore AES-256-GCM (`hsse_tech_aes256_gcm_master_v1`, StrongBox + TEE fallback) untuk token, API key, dan `AuditLedgerEvent.encryptedPayload`.
     - [`SecurityNetworkClient.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/security/SecurityNetworkClient.kt) + [`network_security_config.xml`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/res/xml/network_security_config.xml): Wajib HTTPS TLS 1.3 (`cleartextTrafficPermitted="false"`) dan header HMAC-SHA256 (`X-Signature`, `X-Request-Timestamp`).
     - **Strict Append-Only**: Seluruh operasi hapus (`deleteFinding`, `deleteEObsObservation`, `deleteObservation`, `clearSyncedEObsCache`) dan eviksi temuan `CLOSED` sudah dihapus total.
   - **Lapis 3 (Database & Audit Verification)**:
     - [`AntiTamperCrypto.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/security/AntiTamperCrypto.kt): Hash chaining `prev_hash -> record_hash` dari `GENESIS_HASH` (`64 × 0`) untuk format kanonik `e.Obs` dan `LSR`, serta deteksi anomali (`HASH_MISMATCH`, `CHAIN_BROKEN`, `PHOTO_HASH_MISMATCH`, `CLOCK_ANOMALY_GPS_DRIFT`, `CLOCK_ANOMALY_SERVER_FUTURE`, `CLOCK_ANOMALY_NON_MONOTONIC`).
     - [`IntegrityVerifierScreen.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/ui/screens/IntegrityVerifierScreen.kt): Layar **`Verify Integrity`** (di Sidebar & Dashboard) yang menghitung ulang seluruh rantai ledger dan menampilkan status **`VERIFIED / AUDITABLE`** vs **`TAMPERED`**, plus kartu **`CRYPTOGRAPHIC AUDIT PROOF`** di detail LSR & `e.Obs`.
2. **Inspeksi 42 Rules IOGP 459 / OSHA**:
   - Auto-save draf ke Room, tombol lapangan ergonomis (`56dp`, single-line), opsi *haptic feedback*, skor kepatuhan real-time, dan `SubmitConfirmationDialog` dengan validasi GPS + opsi `LATE ENTRY`.
3. **Temuan, PIC, Foto Bukti Vault & SLA Tracking**:
   - Siklus hidup *append-only* `OPEN` -> `ACTION_SUBMITTED / IN_REVIEW` -> `CLOSED` / `REOPENED` + rating auditor 1–5 bintang + *Audit Trail Timeline* + rantai `AuditLedgerEvent`.
   - Indikator SLA otomatis: **24 jam** untuk risiko Kritis, **72 jam** untuk risiko Tinggi.
4. **Push Notification & Komunikasi Langsung Lintas Pengguna**:
   - Token FCM perangkat disinkronkan ke `users/{uid}` (`FirestoreManager.syncFcmToken`), saluran `projects/{id}/notifications` dengan deduplikasi `remoteId`, serta pesan (`COMMENT`) dan pengingat (`REMINDER_PING`).
5. **Pencarian, Multi-Filter Dropdown & Clean Feed Cards (`ActivityFilterSheet.kt`, `UnifiedActivityScreen.kt`)**:
   - `SleekSearchFilterBar` (`BasicTextField`) + tombol Filter obsidian + `ActivityFilterBottomSheet` & `DashboardFilterBottomSheet` berbasis **`SleekDropdownField`** (Scope/Modul, Status, Custom Date Range dengan `ActivityDateRangePickerDialog` satu baris, Pengguna, Tipe LSR, Perusahaan, Lokasi).
   - Feed isu terpadu hanya menampilkan isu negatif `e.Obs` + temuan LSR `NO` (observasi positif `SA`/`SC` & LSR `YES` dihitung ke KPI Dashboard).
   - Kartu feed (`EObsObservationCard` & `EnterpriseFindingCard`) menggunakan teks tipe **tanpa kapsul** (`UA`/`UC`/`SA`/`SC`/`NM`) dan **ikon status di dalam cincin melingkar berwarna severity** di pojok kanan atas (*Minor* kuning, *Major* oranye, *Serious/Critical* merah, *Safe* hijau).
6. **3-Tier Portal Onboarding, Profil Foto & Normalisasi `lh3` (`GetStartedScreen.kt`, `ProfileScreen.kt`, `EObsRepository.kt`)**:
   - Jalur default mulai dari **Starter GAS** (< 50 user, login via sheet `user` tanpa Firebase) dengan panduan upgrade ke **Cloudflare SaaS** (> 50 user) atau **Firebase** (enterprise). Tidak ada auto-default tenant enterprise sebelum user membuat/bergabung workspace sendiri.
   - Foto profil user tampil di Sidebar & dapat diubah lewat `CameraXCaptureDialog` di `ProfileScreen` (bebas dari kartu gelap `"CONNECTED FIREBASE AUTH"`).
   - Foto bukti temuan di form `e.Obs` & `LSR` bersifat **opsional**, dan seluruh URL gambar otomatis dinormalisasi ke `https://lh3.googleusercontent.com/d/<FILE_ID>` (`EObsRepository.normalizeLh3Url`).
7. **LSR Context Gate & Alur SoD Konsisten (`LsrInspectionApp.kt`, `LsrViewModel.kt`, `EObsModels.kt`)**:
   - Form LSR mewajibkan pemilihan **Area/Lokasi** dan **Perusahaan** sebelum mengisi daftar periksa; dropdown **Assign PIC** otomatis menyaring `teamRoster` sesuai perusahaan terpilih (`filterRosterByCompany`).
   - Alur SoD: `Open` (hanya Assigned PIC dapat `Take Action` -> `In Progress`) -> `In Progress` (hanya Pembuat yang dapat `Confirm & Close` + rating bintang atau `Reopen`).
8. **Skala, Cursor Pagination & Multi-Layer Smart Caching**:
   - Keyset `(timestamp, id)` di Room L2 + `startAfter` & `FieldPath.documentId()` di Firestore batch `25` item (**75% scroll prefetching**).
   - L1 bounded window `250` + `LruCache(200)`, Firestore `100 MB` cache, Stale-While-Revalidate delta sync (throttle 30 detik), serta `CacheEvictionWorker` 24 jam (hanya memangkas notifikasi dibaca > 30 hari dan folder legacy `evidence/`; `finding_items` dan `evidence_vault/` **tidak pernah dihapus**).
9. **Google Apps Script Blueprint v4.0 (`GoogleAppsScriptSnippet.kt`)**:
   - Sinkronisasi 2 arah (`doGet` + `doPost`) dengan `LockService.getScriptLock()`, `SpreadsheetApp.flush()`, *dynamic header mapping*, `sanitizeSheetText()`, **25-second Mutation Lock**, tab `user` (termasuk kolom `photo_url` & folder `Profile_Photos`), `findingPhotos` untuk LSR, `APP_API_TOKEN`, dan sheet `Audit_Ledger` (`append_ledger`, penolakan `APPEND_ONLY_VIOLATION`).
10. **Hardening Keamanan, RBAC & Segregation of Duties**:
    - `LoginGateScreen` (GAS `login_user` / Cloudflare `/api/login` / Firebase Auth), *Admin Database Setup Lock* (lockout 5x salah -> 30 detik), RBAC + SoD (`canManageOrVerifyFinding` & `isNotSelfPicClosure()`), anti-CSV injection, anti-double-submit (`_isSubmitting`), dan retry `SyncWorker` (termasuk outbox `AuditLedgerEvent`).
11. **Modul Native `e.Obs` & Dual-Gateway Bebas Pilih (`EObsModels.kt`, `EObsRepository.kt`, `EObsScreen.kt`)**:
    - **Cloudflare SaaS Gateway** (`https://app.hsse.tech` + `client_id` + JWT Bearer + AI Assist) **atau** **GAS Mandiri / Own GAS** (HTTPS `/exec` + Tracker GAS URL + opsional Groq API Key), dilengkapi cache Room v8 terisolasi per `tenantKey`, CameraX Vault, `Captured At` terkunci, `LATE ENTRY`, dan **Tracker** (*Close-Out Rate vs Open Rate*).

---

## 3. Aturan Penting & *Gotchas* Teknis (Jangan Dilanggar)

1. **Dilarang Mengembalikan Fitur yang Melanggar Anti-Manipulasi**:
   - **Jangan pernah** menambahkan ulang picker galeri (`PickVisualMedia`), kamera eksternal (`TakePicture`), input tanggal manual (`Auto`/`Custom`), query/tombol `DELETE` temuan/observasi/ledger, atau toleransi URL `http://`.
2. **Jangan Pakai `OutlinedTextField` dengan Tinggi Tetap (`50.dp`)**:
   - Gunakan [`SleekSearchFilterBar`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/ui/components/ActivityFilterSheet.kt) (`BasicTextField` + `Surface`).
3. **Keamanan Query Firestore Sebelum Index Deploy**:
   - `startScopedNotificationsListener` memakai `.orderBy("timestamp", DESCENDING)` lalu memfilter penerima di klien agar tidak crash `FAILED_PRECONDITION` sebelum index komposit di-deploy.
4. **Zero Hardcoded Credentials & Strict HTTPS**:
   - Jangan pernah menulis API key atau `FirebaseOptions` hardcoded di `MainActivity.kt`. Validasi semua URL gateway/Firebase/GAS lewat `SecurityNetworkClient.isValidHttpsUrl(...)`.
5. **Database Room Migrations**:
   - Saat menambah kolom/tabel di `LsrModel.kt`, **wajib** naikkan `version` di `AppDatabase.kt` (saat ini `v8`) dan tulis `MIGRATION_X_Y` non-destruktif (`dropAllTables = false`).
6. **Paritas Bahasa ID & EN**:
   - Setiap key `AppStrings.get(key, language)` wajib ada simetris di `idStrings` dan `enStrings` pada `AppLanguage.kt`.

---

## 4. Tindakan Operasional Cloud & Pengujian Lapangan yang Masih Menunggu

1. **Sinkronkan `Code.gs` di Root dari `GoogleAppsScriptSnippet.CODE_GS` (v4.0) & Deploy**:
   - Saat ini [`GoogleAppsScriptSnippet.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/data/GoogleAppsScriptSnippet.kt) sudah **v4.0** (`Audit_Ledger`, `append_ledger`, `APPEND_ONLY_VIOLATION`), sedangkan [`Code.gs`](file:///Users/rullyberiandi/StudioProjects/LSR/Code.gs) di root masih v3.2. Salin isi `CODE_GS` ke `Code.gs` dan ke editor Google Apps Script, jalankan `setupSheets()`, lalu deploy **New version**.
2. **Deploy Indeks, Database `(default)` & Rules Firestore ke `lowerzakum-482af`**:
   - Logcat emulator menunjukkan database Firestore `(default)` pada project `lowerzakum-482af` belum diaktifkan sehingga Firestore berjalan dalam mode offline. Aktifkan database `(default)` di Firebase Console, tambahkan matcher `projects/{projectId}/audit_ledger/{eventId}` (*append-only*: `allow update, delete: if false`) ke [`firestore.rules`](file:///Users/rullyberiandi/StudioProjects/LSR/firestore.rules), lalu deploy:
   ```bash
   npx -y firebase-tools@latest login
   npx -y firebase-tools@latest deploy --only firestore:indexes,firestore:rules --project lowerzakum-482af
   ```
3. **Verifikasi Perangkat Fisik & Endpoint Produksi**:
   - Uji pada perangkat Android fisik nyata untuk memverifikasi kamera CameraX + watermark + EXIF, kunci GPS satelit riil & pemblokiran Mock GPS, enkripsi hardware StrongBox/TEE (`SecurityVault`), serta respon HMAC `X-Signature` pada Cloudflare Worker / GAS v4.0 live.
4. **Custom Claim `admin: true` & `storage.rules`**:
   - Set custom claim `{ "admin": true }` untuk akun admin `system/config`, dan tambahkan `storage.rules` untuk membatasi path `evidence/**`.

---

## 5. Template Prompt untuk Melanjutkan Vibecoding di Sesi Baru

Kapan pun Anda membuka chat baru untuk lanjut mengembangkan fitur atau memperbaiki bug, cukup salin dan tempel kalimat pembuka ini bersama permintaan baru Anda:

> *"Baca `AGENTS.md`, `docs/PROJECT_CONTEXT.md`, dan `docs/ARCHITECTURE_AND_RULES.md` terlebih dahulu untuk memahami arsitektur Anti-Manipulasi 3 Lapis, baseline Room v8, Firebase `lowerzakum-482af`, RBAC/SoD, cursor pagination, dan aturan Ponytail Mode. Setelah itu bantu saya kerjakan: [TULIS FITUR / BUG BARU DI SINI]."*
