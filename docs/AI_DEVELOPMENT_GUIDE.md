# AI Development & Vibecoding Guide

Panduan ini ditujukan bagi AI coding agent (Antigravity, Cursor, Claude Code, GitHub Copilot) dan insinyur perangkat lunak untuk mengembangkan, memelihara, dan men-debug basis kode **HSSE.Tech (`e.Obs` & `LSR`)** dengan kecepatan tinggi (*vibecoding*) tanpa merusak **Arsitektur Anti-Manipulasi 3 Lapis**.

---

## 1. Aturan Emas Ponytail & Anti-Tamper untuk AI Agent

1. **Pragmatic Senior Engineer Persona (YAGNI)**: Pilihan paling sederhana, bersih, dan aman yang menyelesaikan masalah secara tuntas adalah pilihan terbaik.
2. **Reuse Sebelum Create**: Gunakan kembali komponen dan helper yang sudah ada (`CameraXCaptureDialog`, `LocationGuard`, `SecurityVault`, `SecurityNetworkClient`, `AntiTamperCrypto`, `EObsRepository.normalizeLh3Url`, `HseBrandLogo`, `HseBrandBadge`, `SleekSearchFilterBar`, `SleekDropdownField`).
3. **Surgical Diffs & IDE Tools Only**: Jangan gunakan `sed`/`cat`/`grep` di shell; selalu gunakan tool edit/baca bawaan IDE.
4. **Dilarang Melanggar Aturan Anti-Manipulasi & UX Bersih**:
   - **Jangan** tambahkan galeri picker (`PickVisualMedia`), kamera eksternal (`TakePicture`), atau izin `READ_MEDIA_IMAGES` (foto temuan boleh opsional, namun tetap wajib CameraX bila dilampirkan).
   - **Jangan** tambahkan picker tanggal manual untuk `capturedAt` / `gpsTime` (gunakan mode `LATE_ENTRY` eksplisit bila pelaporan tertunda).
   - **Jangan** tambahkan tombol atau query `DELETE` pada `finding_items`, `eobs_observations`, `audit_ledger_events`, atau file `filesDir/evidence_vault/`.
   - **Jangan** izinkan URL `http://` (semua endpoint harus divalidasi dengan `SecurityNetworkClient.isValidHttpsUrl`).
   - **Normalisasi `lh3` & Portal Isolation**: Selalu normalkan URL gambar lewat `EObsRepository.normalizeLh3Url()`, jangan auto-defaulting ke tenant enterprise sebelum onboarding, dan pastikan filter/PIC baru memakai `SleekDropdownField`.

---

## 2. Peta Direktori & Navigasi Cepat

| Jalur File | Deskripsi & Tanggung Jawab |
| :--- | :--- |
| `app/src/main/java/com/example/MainActivity.kt` | Entry point aplikasi, `enableEdgeToEdge()`, `HsseSplashScreen`, & pengikatan `AppThemeMode`. |
| `app/src/main/java/com/example/security/AntiTamperCrypto.kt` | SHA-256 file & kanonik (`e.Obs` / `LSR`), `GENESIS_HASH`, HMAC-SHA256, & `verifyLedgerChain()`. |
| `app/src/main/java/com/example/security/LocationGuard.kt` | Verifikasi GPS akurasi tinggi (`FusedLocationProviderClient`) & pemblokiran Mock Location (`isMock`). |
| `app/src/main/java/com/example/security/SecurityVault.kt` | Android Keystore AES-256-GCM (`ENC_GCM_V1:`), StrongBox + TEE fallback, enkripsi pref & payload outbox. |
| `app/src/main/java/com/example/security/SecurityNetworkClient.kt` | OkHttpClient TLS 1.3 HTTPS-only, `isValidHttpsUrl()`, & penandatanganan HMAC (`X-Signature`). |
| `app/src/main/java/com/example/ui/LsrInspectionApp.kt` | Shell navigasi bersih (`ModalNavigationDrawer`, **3-Item Floating `+` Bottom Bar**, `SurveyView` + context gate & foto opsional, `EObsNewObservationForm`, `SubmitConfirmationDialog` + GPS & `LATE ENTRY`). |
| `app/src/main/java/com/example/ui/LsrViewModel.kt` | ViewModel terpusat (`StateFlow`), `AppNavTab` (termasuk `INTEGRITY`), `runIntegrityAudit()`, `filterRosterByCompany()`, `updateProfilePhoto()`, `e.Obs` & LSR state. |
| `app/src/main/java/com/example/ui/components/CameraXCaptureDialog.kt` | Dialog kamera CameraX `1.5.0` terintegrasi `LocationGuard` & `EvidencePhotoHelper`. |
| `app/src/main/java/com/example/ui/components/HsseSidebarDrawer.kt` | Sidebar bersih dengan kartu profil user (tanpa tombol logout), navigasi utama, `Verify Integrity`, & `NotificationsQuickSheet`. |
| `app/src/main/java/com/example/ui/components/ActivityFilterSheet.kt` & `SleekPickerComponents.kt` | `SleekSearchFilterBar`, `SleekDropdownField`, `ActivityFilterBottomSheet`, & `ActivityDateRangePickerDialog`. |
| `app/src/main/java/com/example/ui/screens/` | Layar fitur (`HsseSplashScreen`, `GetStartedScreen`, `LoginGateScreen`, `DashboardScreen`, `UnifiedActivityScreen`, `EObsScreen`, `FeedScreen`, `FindingsScreen`, `FindingDetailScreen`, `IntegrityVerifierScreen`, `SettingsScreen`, `ProfileScreen`). |
| `app/src/main/java/com/example/data/OnboardingModels.kt` | Model 3-tier backend (`STARTER_GAS`, `GROWTH_CLOUDFLARE`, `ENTERPRISE_FIREBASE`) & validasi `ProjectSetupConfig`. |
| `app/src/main/java/com/example/data/AppDatabase.kt` | Database Room **v8** dengan `MIGRATION_3_4` s/d `MIGRATION_7_8` non-destruktif (`dropAllTables = false`). |
| `app/src/main/java/com/example/data/EvidencePhotoHelper.kt` | Rotasi EXIF, resize `1280px`, `Canvas` watermark permanen, EXIF GPS/DateTime, simpan ke `filesDir/evidence_vault/`, upload Storage profil/temuan, & hitung `photoSha256`. |
| `app/src/main/java/com/example/data/AppLanguage.kt` | Kamus lokalisasi dwibahasa (`ID` & `EN`) termasuk `verify_integrity_*`, `late_entry_*`, `camera_vault_*`, `gs_*`, `photo_optional_badge`. |
| `app/src/main/java/com/example/data/LsrChecklist.kt` | Definisi 42 butir aturan Life-Saving Rules (7 modul IOGP/OSHA) dwibahasa. |
| `app/src/main/java/com/example/data/EObsModels.kt` & `EObsRepository.kt` | Model, Room entity, Dual-Gateway HTTPS (`Cloudflare SaaS` / `Own GAS`), `normalizeLh3Url()`, AI HSE Assist, & Append-Only Ledger `e.Obs`. |
| `app/src/main/java/com/example/data/LsrModel.kt` & `LsrDao.kt` | Room entities (`AuditLedgerEvent`, `FindingItem`, `InspectionRecord`, dll.) & query keyset cursor tanpa `DELETE` historis. |
| `app/src/main/java/com/example/data/LsrRepository.kt` | Pipeline Room + GAS v4.0 + RTDB, L1 bounded cache (`250` + `LruCache(200)`), `uploadProfilePhotoToGas()`, `appendLsrLifecycleLedger()`, & 25s mutation lock. |
| `app/src/main/java/com/example/data/FirestoreManager.kt` | Firestore (cache 100 MB), cursor `startAfter` + delta `updatedAt`, `photoURL` (`lh3`), notifikasi lintas user, & `action_logs`. |
| `app/src/main/java/com/example/data/SyncWorker.kt` | `SyncWorker` (termasuk sync `audit_ledger` & `append_ledger` + `lh3` normalization), `DraftReminderWorker`, & `CacheEvictionWorker` (append-only safe). |
| `app/src/main/res/xml/network_security_config.xml` | Konfigurasi `cleartextTrafficPermitted="false"` memblokir seluruh HTTP non-HTTPS. |
| `app/src/main/java/com/example/data/GoogleAppsScriptSnippet.kt` | Script Google Apps Script **v4.0** (`Audit_Ledger`, `append_ledger`, `APPEND_ONLY_VIOLATION`, `LockService`, tab `user` + `photo_url`, `Profile_Photos`). |
| `app/src/test/java/com/example/ScaleFeaturesUnitTest.kt` | **46 unit tests** (SLA, CSV, RBAC/SoD, Filter, L1, GAS v4.0, `e.Obs`, `lh3`, 3-Tier Onboarding, LSR Roster, Hash Chain, Tamper checks, AES-256-GCM, & HMAC HTTPS). |

---

## 3. Resep Implementasi & Panduan Debugging Cepat

### Resep A: Menambahkan Butir Aturan Checklist K3 Baru
1. Buka [`LsrChecklist.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/data/LsrChecklist.kt) dan tambahkan `LsrItem` baru ke `defaultLsrItems`.
2. UI survei, skor kepatuhan, dan ledger LSR akan otomatis menggunakan `lsrRuleId` baru tersebut.

### Resep B: Menambahkan Event Baru ke Append-Only Audit Ledger
1. Ambil event terakhir melalui `dao.getLatestAuditLedgerEvent()` (ambil `recordHash`, atau `AntiTamperCrypto.GENESIS_HASH` bila masih kosong).
2. Hitung `recordHash` memakai `AntiTamperCrypto.computeRecordHashForEvent(event)` (**jangan** mengubah urutan delimiter `" | "` atau format `Locale.US` koordinat).
3. Enkripsi payload JSON sensitif lewat `SecurityVault.encrypt(json)` dan hitung `hmacSignature` lewat `SecurityNetworkClient.computeRequestSignature(...)`.
4. Simpan via `dao.appendAuditLedgerEvent(event)` (`OnConflictStrategy.ABORT`) lalu jadwalkan `SyncScheduler.triggerImmediateSync(context)`.

### Resep C: Menambahkan Layar atau Sub-Halaman Baru
1. Tambah entri pada `AppNavTab` atau `SettingsSection` di [`LsrViewModel.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/ui/LsrViewModel.kt).
2. Tambah label terjemahan simetris di `idStrings` dan `enStrings` pada [`AppLanguage.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/data/AppLanguage.kt).
3. Hubungkan navigasi melalui [`HsseSidebarDrawer.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/ui/components/HsseSidebarDrawer.kt) / [`LsrInspectionApp.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/ui/LsrInspectionApp.kt) (pertahankan Bottom Bar tetap bersih 3 item).

### Resep D: Checklist Debugging Bug di Lapangan
| Gejala Bug | Sumber Kemungkinan & Cara Cek |
| :--- | :--- |
| **Kamera Vault memblokir shutter / Submit gagal** | Cek `LocationGuard.acquireVerifiedLocation`: pastikan GPS menyala, izin lokasi diberikan, dan tidak ada aplikasi Mock GPS aktif (pada emulator, set lokasi via Extended Controls jika `lastLocation` null). |
| **`Verify Integrity` menampilkan `TAMPERED`** | Periksa `RowVerificationResult.failureReasons` di `IntegrityVerifierScreen`: `HASH_MISMATCH` (isi metadata diubah pasca-simpan), `CHAIN_BROKEN` (`prevHash` terputus), `PHOTO_HASH_MISMATCH` (file di `evidence_vault/` berubah), atau `CLOCK_ANOMALY_*` (selisih clock perangkat vs GPS > 5 menit / vs server > 2 menit). |
| **`SecurityException: Cleartext HTTP blocked`** | Pastikan URL GAS / Cloudflare / RTDB yang disimpan diawali `https://` (`SecurityNetworkClient.isValidHttpsUrl`). |
| **Error SQLite / Crash saat Upgrade App** | Pastikan perubahan entitas Room menaikkan `version` di `AppDatabase.kt` dan menambahkan `Migration(old, new)` non-destruktif; cek logcat untuk `SQLiteException`. |
| **Sync `Audit_Ledger` GAS gagal** | Pastikan Apps Script sudah di-deploy ulang dengan kode **v4.0** dari `GoogleAppsScriptSnippet.CODE_GS` dan `setupSheets()` sudah dijalankan. |

---

## 4. Perintah Validasi & Build
- **Jalankan Unit Tests & Install Debug**:
  ```bash
  ./gradlew :app:testDebugUnitTest :app:installDebug
  ```
- **Jalankan Roborazzi Screenshot Tests**:
  ```bash
  ./gradlew recordRoborazziDebug
  ```
- **Luncurkan App di Emulator / Device**:
  ```bash
  adb shell am start -n com.lowerzakum.lsr/com.example.MainActivity
  ```
