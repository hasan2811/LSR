# Permissions, Authority & Anti-Manipulation Security Matrix

## Overview
**HSSE.Tech (`e.Obs` & `LSR`)** beroperasi pada lingkungan industri berisiko tinggi (*Oil & Gas, Petrochemical, Mining*). Dokumen ini menguraikan **Arsitektur Anti-Manipulasi 3 Lapis**, model otorisasi berbasis peran (**RBAC + Segregation of Duties**), aturan keamanan Cloud Firestore, perizinan runtime Android (*Least Privilege*), dan keamanan keystore.

---

## 1. Arsitektur Anti-Manipulasi & Auditability (3 Lapis Pertahanan)

| Lapis Pertahanan | Mekanisme Teknis | Implementasi Kode |
| :--- | :--- | :--- |
| **Lapis 1: Input Lapangan** | • **Live In-App CameraX Only** (`1.5.0`) — unggahan galeri (`PickVisualMedia`) & kamera eksternal (`TakePicture`) **dihapus total**. Foto temuan e.Obs/LSR bersifat opsional, namun bila dilampirkan (serta foto profil) wajib lewat CameraX.<br>• **Anti-Fake GPS**: Blokir shutter kamera & dialog submit jika `location.isMock` / `isFromMockProvider` atau GPS tidak tersedia.<br>• **Permanent Pixel Watermark + EXIF**: Stempel `HSSE.Tech | recordId | status | entryFlag`, `CAP/SAT` UTC, `Lat/Lng ±Acc` di atas piksel JPEG + tag EXIF.<br>• **Anti-Backdate Time Rules**: `capturedAt` & `gpsTime` *read-only* (picker tanggal manual dihapus); pelaporan terlambat wajib lewat toggle **`LATE ENTRY`** (`incidentDate`, `lateEntryReason`) tanpa mengubah `capturedAt`. | `CameraXCaptureDialog.kt`, `LocationGuard.kt`, `EvidencePhotoHelper.kt`, `EObsScreen.kt`, `ProfileScreen.kt`, `FindingDetailScreen.kt`, `LsrInspectionApp.kt` |
| **Lapis 2: Transmisi & Penyimpanan Lokal** | • **Android Keystore AES-256-GCM**: Enkripsi token sesi, API key, & `AuditLedgerEvent.encryptedPayload` (StrongBox + TEE fallback).<br>• **Private Vault Terisolasi + `lh3` Normalization**: Foto disimpan hanya di `context.filesDir/evidence_vault/` dan URL remote dinormalisasi ke `https://lh3.googleusercontent.com/d/<FILE_ID>`.<br>• **HTTPS-Only TLS 1.3 + HMAC-SHA256**: `cleartextTrafficPermitted="false"`, menolak semua `http://`, menyertakan `X-Signature` & `X-Request-Timestamp`.<br>• **Strict Append-Only**: Seluruh fungsi hapus (`deleteFinding`, `deleteEObs*`, eviksi temuan `CLOSED`) **dihapus total**. | `SecurityVault.kt`, `SecurityNetworkClient.kt`, `EObsRepository.kt`, `network_security_config.xml`, `LsrDao.kt`, `SyncWorker.kt` (`CacheEvictionWorker`) |
| **Lapis 3: Database & Audit** | • **`photo_sha256` + SHA-256 Hash Chaining**: Rantai `GENESIS_HASH -> prevHash -> recordHash` terstandar untuk `e.Obs` & `LSR`.<br>• **Immutable Audit Ledger**: Room v8 (`audit_ledger_events`), Firestore `audit_ledger`, & GAS v4.0 (`Audit_Ledger`, tolak `APPEND_ONLY_VIOLATION`).<br>• **End-to-End `Verify Integrity`**: Verifikasi ulang hash, keterhubungan rantai, drift GPS/Server, & `photo_sha256` dengan status **`VERIFIED / AUDITABLE`** vs **`TAMPERED`**. | `AntiTamperCrypto.kt`, `AppDatabase.kt` (v8), `IntegrityVerifierScreen.kt`, `GoogleAppsScriptSnippet.kt` |

---

## 2. Role-Based Access Control (RBAC) & Segregation of Duties (SoD)

| Peran (Role) | Deskripsi Personil | Cakupan Izin & Otoritas |
| :--- | :--- | :--- |
| **HSSE Operations Lead / Admin** | Pimpinan operasi HSE proyek | **Audit & Governance Lead**: Mengelola workspace (`lowerzakum-482af`), verifikasi & rating akhir (*Sign-off*), audit rantai hash (`Verify Integrity`), dan konfigurasi cloud HTTPS (`Settings -> Cloud Sync & Gateway`). |
| **Lead HSE Inspector** | Auditor keselamatan utama | **Audit Lead**: Menjalankan inspeksi 42 rules & observasi `e.Obs` (via CameraX + Verified GPS), menugaskan PIC, dan memverifikasi temuan pihak lain. |
| **Rig / Field Supervisor / Specialist** | Pengawas mekanikal, elektrikal, & operasi | **Field Supervisor**: Melihat temuan terbuka di areanya, memantau feed & tracker, dan menindaklanjuti perbaikan lapangan. |
| **Contractor Field PIC** | Penanggung jawab perbaikan dari kontraktor | **Remediation PIC**: Mengajukan bukti tindakan korektif via CameraX Vault (`ACTION_SUBMITTED`). **Dilarang** memverifikasi/menutup, membuka kembali, atau mengganti PIC. |

### Segregation of Duties (SoD) & Append-Only Rule
- **Client Enforcement ([`LsrViewModel.canManageOrVerifyFinding`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/ui/LsrViewModel.kt))**: Aksi *Assign/Ganti PIC*, *Verify & Close*, dan *Reopen* hanya diizinkan untuk peran berwenang **dan** ditolak bila email pengguna sama dengan `assignedPicEmail`. [`FindingDetailScreen.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/ui/screens/FindingDetailScreen.kt) menampilkan badge **`APPEND-ONLY`** serta menyembunyikan aksi sensitif bagi self-PIC.
- **Zero Deletion Policy**: Baik auditor, PIC, maupun admin **tidak memiliki tombol atau query hapus** terhadap temuan LSR, observasi `e.Obs`, atau `AuditLedgerEvent`.
- **Backend Enforcement ([`firestore.rules`](file:///Users/rullyberiandi/StudioProjects/LSR/firestore.rules))**: `isNotSelfPicClosure()` memblokir penutupan (`status == 'CLOSED'`) oleh UID/email PIC yang ditugaskan.

---

## 3. Aturan Keamanan Cloud Firestore (*Security Rules*)

Prototipe aturan keamanan dikelola di [`firestore.rules`](file:///Users/rullyberiandi/StudioProjects/LSR/firestore.rules) menggunakan **Validator Function Pattern**:
- **`users/{userId}`**: Baca untuk pengguna terautentikasi; tulis hanya oleh pemilik `request.auth.uid == userId` (`aiEnabled` immutable).
- **`projects/{projectId}`**: Baca/buat untuk pengguna terautentikasi; update/hapus dibatasi untuk `ownerUid` atau `memberUids`.
- **`projects/{projectId}/inspections/{inspectionId}`**: Baca/tulis untuk anggota proyek (`isProjectMember`).
- **`projects/{projectId}/findings/{findingId}`**: Validasi skema `isValidFindingWrite()` + penegakan `isNotSelfPicClosure()`.
- **`projects/{projectId}/action_logs/{logId}`**: *Append-only* (`allow update, delete: if false`).
- **`projects/{projectId}/audit_ledger/{eventId}`** *(target deploy produksi)*: *Append-only* (`allow create: if isProjectMember(projectId); allow update, delete: if false`).
- **`projects/{projectId}/notifications/{notificationId}`**: Pengiriman tugas, chat, dan pengingat lintas pengguna (`isValidNotificationWrite()`).
- **`system/config` & `system/ping`**: `system/config` baca publik untuk bootstrap login, tulis khusus token **`request.auth.token.admin == true`**.

---

## 4. Izin Runtime Android (*Least Privilege*)

Sesuai [`AndroidManifest.xml`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/AndroidManifest.xml), izin galeri (`READ_MEDIA_IMAGES`) telah **dihapus total**. Izin aktif saat ini:

| Izin Android | Tujuan & Penggunaan | Waktu Permintaan |
| :--- | :--- | :--- |
| `android.permission.INTERNET` | Menghubungi Firebase, Cloudflare SaaS, & GAS v4.0 melalui HTTPS TLS 1.3. | Otomatis saat instalasi. |
| `android.permission.ACCESS_NETWORK_STATE` | Mendeteksi konektivitas jaringan untuk `WorkManager` outbox sync (`SyncWorker`). | Otomatis saat instalasi. |
| `android.permission.POST_NOTIFICATIONS` *(Android 13+)* | Menampilkan push notification FCM tugas PIC, chat, pengingat, & draft reminder. | Runtime prompt saat login. |
| `android.permission.CAMERA` | Mengambil foto bukti langsung via **CameraX** (`CameraXCaptureDialog`). | Runtime prompt saat membuka kamera vault. |
| `android.permission.ACCESS_FINE_LOCATION` & `ACCESS_COARSE_LOCATION` | Validasi posisi GPS nyata (`LocationGuard`), deteksi Mock Location, & stamping koordinat/waktu satelit. | Runtime prompt saat membuka kamera vault / submit laporan. |

---

## 5. Keamanan Keystore, Backup Exclusion & Kebersihan Repository

1. **Signing Config**: `debugConfig` memakai `debug.keystore` lokal (ignored `.gitignore`); `release` membaca `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` dari Environment Variables.
2. **Android Keystore at Rest (`SecurityVault`)**: Kunci `hsse_tech_aes256_gcm_master_v1` disimpan di hardware Keystore (StrongBox bila tersedia, fallback TEE) untuk mengenkripsi pref sensitif & `AuditLedgerEvent.encryptedPayload`.
3. **Cleartext Blocked**: [`network_security_config.xml`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/res/xml/network_security_config.xml) menetapkan `cleartextTrafficPermitted="false"`.
4. **Backup & Transfer Exclusion**: [`backup_rules.xml`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/res/xml/backup_rules.xml) dan [`data_extraction_rules.xml`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/res/xml/data_extraction_rules.xml) mengecualikan `lsr_auth_prefs.xml` dan `lsr_prefs.xml`.
5. **Credential Hygiene & Anti-Injection**: [`.gitignore`](file:///Users/rullyberiandi/StudioProjects/LSR/.gitignore) memblokir `google-services.json`, `.env`, `local.properties`, dan `*.jks`; [`ReportExporter.csvEscape`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/data/ReportExporter.kt) dan `sanitizeSheetText()` menetralkan payload formula CSV/Sheets (`=`, `+`, `-`, `@`, `\t`, `\r`).
