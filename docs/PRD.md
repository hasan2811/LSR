# Product Requirements Document (PRD)

## Project Title: HSSE.Tech — E.OBS & Life-Saving Rules (LSR) Inspector
**Classification**: Enterprise Safety Management, Anti-Tamper Field Audit & Safety Observation System  
**Baseline Version**: Architecture 2.4 / App Version 1.1 (`versionCode = 2`)  
**Standard Compliance**: IOGP Report 459 / OSHA 1910 & 1926 Standards  
**Application ID**: `com.lowerzakum.lsr`  
**Maintainer**: HSSE.Tech / Lower Zakum HSSE Operations Technology

---

## 1. Executive Summary & Problem Statement

### 1.1 Background
Dalam industri berisiko tinggi (*Oil & Gas, Petrochemical, Mining, Heavy Construction*), pelanggaran terhadap Life-Saving Rules dan kondisi/tindakan tidak aman (*UA/UC*) menjadi penyebab utama insiden fatalitas. Sistem pengawasan HSSE di lapangan tidak hanya butuh kecepatan input offline, tetapi juga **jaminan integritas bukti audit** agar laporan tidak dapat dimanipulasi.

### 1.2 Core Problem
1. **Audit Kertas & Sistem Lama Rawan Manipulasi**: Foto lama dapat diunggah ulang dari galeri, koordinat dapat dipalsukan dengan aplikasi *Fake GPS*, waktu kejadian bisa di-*backdate* diam-diam, dan temuan sensitif berisiko dihapus atau diubah secara historis.
2. **Ketiadaan Konektivitas Lapangan**: Lokasi operasi (*offshore platform, tank farm, remote wellhead*) minim sinyal internet, sehingga aplikasi berbasis web murni gagal bekerja.
3. **Ketiadaan Akuntabilitas PIC & Terpecahnya Modul**: Observasi harian (`e.Obs`) dan audit `LSR` sering terpisah aplikasi tanpa pelacakan SLA dan penugasan PIC terpadu.

### 1.3 Solution
**HSSE.Tech (`e.Obs` & `LSR`)** adalah aplikasi Android *offline-first* dengan **Arsitektur Anti-Manipulasi & Auditability 3 Lapis**:
- **Lapis Input**: Kamera langsung CameraX + Anti-Fake GPS + watermark piksel permanen + EXIF + waktu terkunci (*read-only*) dan mode eksplisit `LATE ENTRY`.
- **Lapis Transmisi & Penyimpanan Lokal**: Enkripsi AES-256-GCM (Android Keystore), HTTPS TLS 1.3 + tanda tangan HMAC-SHA256, private vault terisolasi, dan aturan ketat *Append-Only* (tanpa penghapusan histori).
- **Lapis Database & Audit**: `photo_sha256`, rantai hash SHA-256 (`prev_hash -> record_hash`), serta fitur verifikasi end-to-end **`Verify Integrity`** di dalam aplikasi.

---

## 2. User Personas & Target Audience

| Persona | Peran | Kebutuhan Utama |
| :--- | :--- | :--- |
| **Lead HSE Inspector** | Pemimpin audit keselamatan & investigator | Audit cepat 42 rules + `e.Obs`, jaminan foto bukti sah (*live CameraX + GPS*), dan alat audit **`Verify Integrity`** untuk memeriksa keaslian rantai hash. |
| **Rig / Field Supervisor** | Pengawas mekanikal/elektrikal/operasi | Memantau feed terpadu `All Activity`, memfilter isu terbuka di areanya, dan mengajukan tindakan korektif PIC menggunakan kamera vault. |
| **Safety Officer / Assessor** | Auditor harian lapangan | Mencatat temuan `e.Obs`/`LSR` secara offline, menggunakan mode `LATE ENTRY` bila pelaporan tertunda karena kondisi darurat/blank-spot, dan melampirkan alasan resmi. |
| **Corporate HSSE Management** | Manajemen eksekutif & auditor kepatuhan | Memerlukan KPI *Close-Out Rate*, Tracker `e.Obs`, jaminan *Segregation of Duties*, serta log `Audit_Ledger` yang tidak dapat dihapus atau dimanipulasi. |

---

## 3. Product Scope & Functional Requirements

### Module 1: Enterprise Gateway, Splash & Identity (`HsseSplashScreen` & `LoginGateScreen`)
- **FR-1.1**: Splash screen bersih (`HsseSplashScreen`) dengan logo helm hijau `#059669` + setengah roda gigi `#262626` berputar 360° tanpa progress bar, branding `HSSE.Tech`, dan footer `© 2025 HSSE.Tech • Version 1.1`.
- **FR-1.2**: Autentikasi via Firebase Auth (`lowerzakum-482af`) dan/atau Google Apps Script `user` sheet (wajib kata sandi), ditambah 3 **Akun Dummy 1-Tap** (`inspector@hsse.demo`, `pic@hsse.demo`, `admin@hsse.demo`) untuk pengujian alur lokal sebelum terhubung ke server produksi.
- **FR-1.3**: Pengaturan URL database/gateway wajib menggunakan **HTTPS** (`https://`), dengan Admin Setup Lock SHA-256 (lockout 30 detik setelah 5x gagal) dan sinkronisasi global `system/config`.
- **FR-1.4**: Pengalih bahasa pra-login (`ID 🇮🇩` / `EN 🇬🇧`).

### Module 2: Beranda, Navigasi Bersih & Workspace Management (`DashboardScreen` & `HsseSidebarDrawer`)
- **FR-2.1**: Header ringkas (`☰ HSSE Tech` | Bell Notifikasi | Avatar Profil) dan Sidebar Drawer terpusat (`Verify Integrity`, `e.Obs Form`, `LSR Form`, `Modules`, `Cloud Sync & Gateway`, `Alerts`, Tema `System/Light/Dark`, Bahasa `ID/EN`, `GAS Guide`, `Support` WhatsApp direct, `About`, `Logout`).
- **FR-2.2**: **3-Item Bottom Bar dengan Floating `+` CTA**: `ACTIVITY` (kiri), tombol `+` kontekstual Form **e.Obs / LSR** (tengah), dan `DASHBOARD` (kanan).
- **FR-2.3**: Workspace Proyek Firestore aktif (`Lower Zakum Offshore Operations`), KPI terpadu, shortcut `Verify Integrity • SHA-256 Chain`, dan filter modul.

### Module 3: LSR Survey & Audit Engine (`SurveyView` & `SubmitConfirmationDialog`)
- **FR-3.1**: Navigasi berurutan 42 aturan (7 modul IOGP 459 / OSHA) dengan *Quick-Jumper Matrix Strip* dan auto-save draf ke Room.
- **FR-3.2**: Tombol jawaban tri-state ergonomis (`56dp`, single-line): **YA (Patuh)**, **TIDAK (Temuan)**, dan **N/A** + *haptic feedback* opsional.
- **FR-3.3**: Skor kepatuhan real-time: `round((YES / (YES + NO)) * 100%)`.
- **FR-3.4**: `SubmitConfirmationDialog` menjalankan cek GPS langsung (`LocationGuard`)—memblokir submit jika GPS mati atau terdeteksi Mock GPS—serta menyediakan toggle **`Late Entry Mode`** (`incident_date` + `late_entry_reason`) tanpa mengubah `captured_at`.

### Module 4: Unified Activity Feed, `e.Obs` & Findings (`UnifiedActivityScreen`, `EObsScreen`, `FindingsScreen`, `FindingDetailScreen`)
- **FR-4.1**: **Unified Activity Feed** menggabungkan temuan LSR dan observasi `e.Obs` dalam 1 feed berbadge asal (`LSR` / `e.Obs`), lengkap dengan tombol sirkular **Refresh** & **Filter**, pill status, *75% infinite scroll cursor pagination*, dan *Sleek Search*.
- **FR-4.2**: **Formulir `e.Obs` & Dual-Gateway**: Mendukung pemilihan **Cloudflare SaaS Gateway** atau **Own GAS (HTTPS `/exec`)**, **AI HSE Assist**, filter ketat *Assign To* per perusahaan kontraktor, kolom **`Captured At (Locked Device Clock)`** *read-only*, **`Late Entry Mode`**, dan **CameraX Vault** (tanpa picker tanggal manual & tanpa galeri).
- **FR-4.3**: **Siklus Hidup Append-Only & Segregation of Duties (SoD)**: `OPEN` -> `ACTION_SUBMITTED / IN_REVIEW` -> `CLOSED` / `REOPENED` + rating 1–5 bintang. Seluruh fitur hapus (`DELETE`) ditiadakan; header detail menampilkan badge `APPEND-ONLY` dan kartu `CRYPTOGRAPHIC AUDIT PROOF`. PIC dilarang menutup temuannya sendiri (ditegakkan di UI dan `firestore.rules`).
- **FR-4.4**: **Komunikasi Langsung & Ekspor**: Chat (`COMMENT`) & pengingat (`REMINDER_PING`) lintas pengguna via Firestore/FCM, serta ekspor PDF A4 & CSV (dilindungi anti-formula injection).

### Module 5: Anti-Manipulation, Cryptographic Vault & Integrity Verification *(Lapis Keamanan Inti)*
- **FR-5.1 — Live CameraX Vault Only (`CameraXCaptureDialog`)**: Semua pengambilan foto bukti (LSR & `e.Obs`) wajib melalui kamera langsung CameraX dalam aplikasi. Unggah galeri dan kamera eksternal dilarang dan dihapus.
- **FR-5.2 — Anti-Fake GPS (`LocationGuard`)**: Shutter kamera dan submit laporan diblokir secara otomatis apabila `location.isMock` / `isFromMockProvider` terdeteksi atau GPS tidak tersedia.
- **FR-5.3 — Permanent Pixel Watermark + EXIF + Private Vault (`EvidencePhotoHelper`)**: Setiap foto otomatis dibakar stempel permanen (`HSSE.Tech | recordId | status | entryFlag`, `CAP / SAT` UTC, `Lat/Lng ±Acc`), disematkan EXIF GPS & timestamp, disimpan hanya di `filesDir/evidence_vault/`, dan dihitung `photo_sha256`.
- **FR-5.4 — Keystore Encryption & Signed HTTPS (`SecurityVault` & `SecurityNetworkClient`)**: Token, kredensial gateway, dan `AuditLedgerEvent.encryptedPayload` dienkripsi menggunakan **Android Keystore AES-256-GCM**. Seluruh lalu lintas HTTP non-HTTPS diblokir (`cleartextTrafficPermitted="false"`), dan request POST/PUT ditandatangani dengan **HMAC-SHA256** (`X-Signature`, `X-Request-Timestamp`).
- **FR-5.5 — SHA-256 Hash Chaining (`AntiTamperCrypto`)**: Setiap pembuatan dan pembaruan status `LSR` / `e.Obs` menambahkan baris baru ke `audit_ledger_events` dengan `prev_hash -> record_hash` sejak `GENESIS_HASH`, dan disinkronkan ke Firestore `audit_ledger` serta GAS v4.0 `Audit_Ledger`.
- **FR-5.6 — Layar `Verify Integrity` (`IntegrityVerifierScreen`)**: Auditor dapat membuka menu **Verify Integrity** dari Sidebar atau Dashboard untuk menghitung ulang seluruh rantai hash lokal, memverifikasi `photo_sha256` pada file vault, dan mengaudit selisih `captured_at` vs `gps_time` vs `server_received_at` dengan hasil **`VERIFIED / AUDITABLE`** atau **`TAMPERED`** (beserta detail kegagalan per baris).

### Module 6: Centralized Settings Hub (`SettingsScreen` & `ProfileScreen`)
- Profil & Akun Inspektur, Modul LSR (42 rules & custom checklist JSON), Cloud & Workspace (Firestore + GAS HTTPS + `e.Obs` Dual-Gateway), Bahasa (`ID`/`EN`), Tema (`Sistem`/`Terang`/`Gelap`), Notifikasi & Haptic, Bantuan & Support WhatsApp, dan Tentang Aplikasi (`v1.1`).

---

## 4. Kepatuhan Standar K3: 42 Rules Checklist Taxonomy
7 modul aktif (42 aturan) berbasis standar **IOGP Report 459 & OSHA**:
1. **Working at Height** (6 aturan)
2. **Confined Space Entry** (6 aturan)
3. **Energy Isolation / LOTO** (6 aturan)
4. **Safe Mechanical Lifting** (6 aturan)
5. **Excavation Safety** (6 aturan)
6. **Hot Work** (6 aturan)
7. **Line Break & Bypassing Safety Controls** (6 aturan)

---

## 5. Spesifikasi Form Observasi & AI HSE Assist

### A. Urutan Field pada Card *Observation Info*
1. **Contractor** (`#contractor`): Wajib dipilih pertama. Mengubah Contractor otomatis memicu `handleContractorChange()` (me-reset pilihan PIC lama yang tidak sesuai perusahaan baru dan memuat daftar personil perusahaan terkait).
2. **Location** (`#location`): Lokasi temuan / area kerja dari master dropdown (mendukung input lokasi khusus jika diperlukan).
3. **Date & Time** (`#date`):
   - **Default (Toggle OFF — `Auto: Current`)**: Terisi otomatis dengan timestamp real-time perangkat (`capturedAt`, *read-only*), dan dikunci ulang tepat ke waktu saat foto diambil/laporan dikirim (*Anti-Backdate*).
   - **Toggle ON (`Late Entry / Custom`)**: Membuka input tanggal/waktu kejadian (`incidentDate`) dan alasan keterlambatan (`lateEntryReason`) apabila pelaporan tertunda (mis. *offshore blind-spot*), dengan tetap mengunci `capturedAt` ke waktu real-time perangkat untuk kepatuhan audit anti-manipulasi.
4. **Observation Detail** (`#description`): Deskripsi temuan lapangan (maks. **500 karakter** dengan penghitung aktif). Di samping labelnya terdapat tombol **AI HSE Assist** (`#btnAiAnalyze`).
5. **Type of Finding** (`#findingType`): Terhubung ke `handleFindingTypeChange()` dengan 5 tipe kanonik:
   - **Negatif (`Auto: Open`)**: `Unsafe Action`, `Unsafe Condition`, `Nearmiss` — **wajib** memilih tingkat keparahan (`Minor`, `Major`, atau `Serious`).
   - **Positif (`Auto: Closed`)**: `Safe Action`, `Safe Condition` (serta kompatibel mundur dengan data historis `Positive Observation`) — menyembunyikan pilihan `Minor/Major/Serious` dan otomatis tercatat aman (`severity = "Positive"`, `status = "Closed"`).
6. **Type of Hazard** (`#hazardType`): Kategori bahaya kerja (`Working at Height`, `Lifting Operations`, `Hot Work`, `Electrical`, `Confined Space`, `Housekeeping`, `PPE`, `Other`).
7. **Corrective Action & Due Date**: Rencana tindakan perbaikan (maks. **400 karakter**) dan batas waktu penyelesaian.

### B. Filter *Assign To* Berdasarkan Company (`populateAssignees`)
- Dropdown **Assign To** (`#assignedTo`) **hanya menampilkan user dari company yang sesuai dengan `#contractor` yang dipilih** (dicocokkan melalui `EObsTrackerStats.isSameCompany(userCompany, selectedContractor)` dari `userList` / `hse_userList`).
- Jika `#contractor` belum dipilih, `#assignedTo` dinonaktifkan (`enabled = false`) dengan placeholder `"Pilih Kontraktor terlebih dahulu..."` / `"Select Contractor first..."`.
- Pada mode Edit / detail historis, nilai `assignedTo` lama tetap dipertahankan agar kompatibel dengan data historis.

### C. AI HSE Assist (`action: 'aiAssist'` via Groq) & Skala Warna Severity
- Mengirim `description`, `contractor`, `location`, serta daftar opsi aktif `findingTypes`, `hazardTypes`, dan `severities` ke `POST /api/gateway` (atau Groq Direct pada mode Own GAS).
- Backend memanggil Groq (`openai/gpt-oss-120b`, `response_format: { type: 'json_object' }`) dengan persona **Senior HSE Expert & Master Workplace Hazard Observer**.
- Memperbaiki typo/tata bahasa teks observasi (`refinedDescription`, maks. 500 karakter) dan mengisi otomatis `#findingType`, `#hazardType`, `#severity`, serta `#correctiveAction` (`recommendationAction`, maks. 400 karakter), lalu memicu logika `handleFindingTypeChange()` agar aturan `Auto: Open` vs `Auto: Closed` tetap berjalan konsisten.
- **Skala Warna Badge Severity** (`severityColor` / `getSeverityBadgeClass`):
  - `Minor`: **Kuning** (`#EAB308`)
  - `Major`: **Oranye** (`#EA580C`)
  - `Serious`: **Merah** (`#DC2626`)
  - `Safe Action` / `Safe Condition` / `Positive Observation`: **Hijau** (`#059669`)

---

## 6. Non-Functional Requirements (NFR)

- **Tamper-Evidence & Auditability**: 100% perubahan status tercatat *append-only* pada `audit_ledger_events`; modifikasi 1 karakter metadata atau 1 piksel foto vault akan langsung mengubah `recordHash` / `photoSha256` dan terdeteksi `TAMPERED` oleh `Verify Integrity`.
- **Transport & Storage Security**: Zero cleartext HTTP (`TLS 1.3` mandatory), enkripsi at-rest `AES-256-GCM` via Android Keystore, dan isolasi foto di `filesDir/evidence_vault/`.
- **Performance & Memory Safety**: Render Compose 60/120fps, tampil instan `< 100ms` dari Room L2 (`AppDatabase` v8), L1 window maks `250` item + `LruCache(200)`, dan Firestore `100 MB` persistent cache.
- **Offline Reliability**: 100% inspeksi, pencatatan observasi `e.Obs`, kamera vault, hash chaining lokal, dan outbox `SyncWorker` beroperasi penuh tanpa internet.
- **Accessibility**: Rasio kontras min **4.5:1 (WCAG AA)** dan target sentuh lapangan min **48x48dp** (tombol survei **56dp**).
