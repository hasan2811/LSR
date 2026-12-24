# Blueprint Arsitektur & Integrasi Google Apps Script (GAS v4.0)

Dokumen ini menjadi **panduan arsitektur resmi** untuk integrasi **Google Apps Script + Google Sheets** di **HSSE.Tech (`e.Obs` & `LSR`)**. Blueprint v4.0 memperluas fondasi v3.2 (*LockService*, anti-race-condition, anti-formula-injection, auth tab `user`, `APP_API_TOKEN`) dengan **Append-Only Ledger (`Audit_Ledger`)**, pencatatan **`server_received_at`**, serta penolakan aksi hapus (`APPEND_ONLY_VIOLATION`).

---

## 1. Arsitektur Dual-Backend (Zero-Latency + Atomic & Append-Only Sheets)

```mermaid
flowchart LR
    UI["Jetpack Compose UI\n(LSR, e.Obs, IntegrityVerifier)"] <-->|"StateFlow (0ms Render)"| VM["LsrViewModel"]
    VM <-->|"Read/Write + 25s Mutation Lock"| Repo["LsrRepository / EObsRepository"]
    Repo <-->|"Room v8 + AES-256-GCM Vault"| Room["Room DB (AppDatabase v8)"]
    Repo <-->|"TLS 1.3 + Delta + audit_ledger"| FS["Firebase Firestore / Storage"]
    Repo -->|"HTTPS POST + X-Signature HMAC (LockService + flush)"| GAS["Google Apps Script (v4.0)"]
    GAS -->|"HTTPS GET ?action=sync_all&t=epoch"| Repo
    GAS <-->|"Dynamic Header Mapping + Append-Only"| Sheets["Google Sheets:\nLSR_Inspections | LSR_Findings | Audit_Ledger | user"]
    WM["WorkManager (SyncWorker)"] -->|"Offline Retry Queue (Inspections, Findings, Ledger)"| GAS
```

**Komponen Kunci:**
- **Server (`GoogleAppsScriptSnippet.CODE_GS` v4.0 & `Code.gs`)**: Webhook Apps Script **v4.0** yang melayani `doGet(e)` (pull data) dan `doPost(e)` (push inspeksi, upsert status temuan, `append_ledger` ke `Audit_Ledger`, serta auth tab `user`).
- **Client Transport (`SecurityNetworkClient.kt`)**: Mewajibkan URL **`https://`** (memblokir cleartext HTTP), mengaktifkan TLS 1.3/1.2 + `followRedirects = true`, dan menambahkan header **`X-Signature`** (HMAC-SHA256), **`X-Request-Timestamp`**, dan **`X-Integrity-Version: anti-tamper-v1`** pada POST.
- **Sync Orchestrator (`LsrViewModel.kt`, `LsrInspectionApp.kt`, & `SyncWorker.kt`)**: Menjalankan `silentBackgroundSync()` saat startup, saat kembali ke layar (`ON_RESUME`), *silent polling* tiap **20 detik** dengan *exponential backoff* (`20s -> 40s -> 80s -> 180s`), serta retry offline via `SyncWorker` yang mengirim antrean `AuditLedgerEvent` ke Firestore `audit_ledger` dan GAS `action=append_ledger` lalu menyimpan `serverReceivedAt`.

---

## 2. Pengamanan Konkurensi, Anti-Tamper & Integritas Google Sheets (GAS v4.0)

| Safeguard | Implementasi di GAS v4.0 | Masalah yang Dicegah |
| :--- | :--- | :--- |
| **Script Lock 25s** | `LockService.getScriptLock().tryLock(25000)` + `finally { lock.releaseLock() }` pada `doPost` | Menimpa baris (*row collision*) saat beberapa inspektur/PIC mengirim data bersamaan. |
| **Atomic Flush** | `SpreadsheetApp.flush()` sebelum merespons JSON | Memaksa penulisan selesai ke disk Sheets sebelum client melakukan `doGet` berikutnya. |
| **Append-Only Ledger Guard** | Action `append_ledger` (`appendAuditLedgerRow`) hanya melakukan `appendRowByHeaders`; action hapus ditolak dengan `code: "APPEND_ONLY_VIOLATION"` | Mencegah penghapusan atau modifikasi historis rantai SHA-256 (`Audit_Ledger`). |
| **Server Receipt Timestamp** | `server_received_at` diisi `new Date().getTime()` di server Apps Script & dikembalikan sebagai `serverTime` | Mencegah pemalsuan waktu penerimaan server dari klien (audit *server future skew* & *backdate*). |
| **Dynamic Header Mapping** | `getHeaderMapFromRow()`, `getColValue()`, `setCellByHeader()`, `appendRowByHeaders()` | Mencegah data berantakan jika admin menggeser atau menambah kolom di Google Sheets. |
| **Anti-Formula Injection** | `sanitizeSheetText()` (prefix `'=` / `'+` / `'-` / `'@` / `'\t` / `'\r`) & `unsanitizeText()` saat read | Melindungi spreadsheet admin dari payload berbahaya yang diawali karakter formula Excel/Sheets. |
| **Optional App Token Guard** | `getConfiguredAppToken()` & `validateRequestToken()` (`PropertiesService.getScriptProperties()`) | Memblokir request pihak luar jika admin mengaktifkan `APP_API_TOKEN` pada Script Properties. |
| **Password Non-Overwrite** | `upsertUserInSheet()` hanya memperbarui `name`, `role`, `company`, `uid`, `updated_at` | Mencegah sinkronisasi profil (`sync_user`/`upsert_user`) menimpa kata sandi pengguna yang sudah ada. |
| **Anti-Duplikasi & Upsert** | `hasInspectionSignature()` & `upsertFindingRow()` berbasis `Finding Key` (`timestamp_ruleId_area`) | Mencegah baris inspeksi ganda saat retry jaringan dan melakukan update status temuan *in-place*. |

---

## 3. Ketahanan Klien: Mutation Lock 25 Detik & Aturan Jaringan

### A. 25-Second Mutation Lock (`pendingLocalMutations`)
Saat user mengubah status temuan (assign PIC, submit perbaikan, verifikasi tutup, atau reopen), UI langsung diperbarui di Room (*optimistic UI*) sementara `WorkManager` / `pushFindingUpdateToGas` menulis ke Google Sheets. Selama **25.000 ms** (`MUTATION_LOCK_DURATION_MS`), `pullFromGasWebhook` melewati penimpaan untuk kunci `${timestamp}_${ruleId.lowercase()}_${area.lowercase()}` agar tidak terjadi *state flicker*.

### B. Aturan Jaringan Google Apps Script (Wajib Dipatuhi)
1. **HTTPS Wajib (`SecurityNetworkClient`)**: URL webhook GAS harus diawali `https://`. URL `http://` ditolak sebelum request dibuat.
2. **Tanpa Custom Header pada `GET`**: Jangan mengirim header tambahan pada `doGet`, karena memicu kegagalan preflight/redirect pada endpoint `/exec`.
3. **Cache-Busting `?t=`**: Selalu sertakan `&t=${System.currentTimeMillis()}` pada URL `doGet` (`action=sync_all` & `action=ping`).
4. **Follow Redirects**: `SecurityNetworkClient.okHttpClient` mengaktifkan `.followRedirects(true)` dan `.followSslRedirects(true)` karena Apps Script merespons `302` ke `script.googleusercontent.com`.

---

## 4. Skema Sheet (`LSR_Inspections`, `LSR_Findings`, `Audit_Ledger`, dan `user`)

- **`LSR_Inspections`** *(fallback baca otomatis ke legacy `Inspeksi_LSR`)*:
  `Timestamp (ISO)` | `Timestamp (ms)` | `Inspection ID` | `Inspector Name` | `Company` | `Area / Location` | `Compliance Score (%)` | `LSR Categories` | `Total Rules` | `YES` | `NO` | `NA` | `Raw Answers JSON`
- **`LSR_Findings`**:
  `Timestamp (ISO)` | `Timestamp (ms)` | `Finding Key` | `Inspection ID` | `Inspector Name` | `Company` | `Area / Location` | `Rule ID` | `Category` | `Violation Question` | `Standard Reference` | `Severity` | `PIC Name` | `PIC Email` | `Observation Notes` | `Corrective Action` | `Status` | `Rating` | `Updated At (ms)`
- **`Audit_Ledger`** *(21 kolom Append-Only untuk rantai hash `e.Obs` & `LSR`)*:
  `sequence_index` | `record_id` | `module` | `event_type` | `lsr_rule_id` | `category` | `status` | `actor_id` | `captured_at` | `gps_time` | `server_received_at` | `latitude` | `longitude` | `accuracy_meters` | `photo_sha256` | `prev_hash` | `record_hash` | `entry_flag` | `incident_date` | `late_entry_reason` | `hmac_signature`
- **`user`**:
  `name` | `email` | `role` | `company` | `password` (`sha256:...`, **tidak pernah** dikirim via `doGet`) | `uid` | `created_at` | `updated_at` | `photo_url` (`https://lh3.googleusercontent.com/d/<FILE_ID>`)

---

## 5. Aturan Ekstensi & Sinkronisasi `Code.gs` vs `GoogleAppsScriptSnippet.kt`

1. **Status Saat Ini (Penting untuk Deploy)**:
   - [`GoogleAppsScriptSnippet.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/data/GoogleAppsScriptSnippet.kt) (`CODE_GS`) berisi versi terbaru **v4.0** (termasuk folder Drive `Profile_Photos`, kolom `photo_url`, dukungan `findingPhotos` untuk LSR, normalisasi `lh3`, `Audit_Ledger`, `append_ledger`, dan `APPEND_ONLY_VIOLATION`, diuji oleh [`ScaleFeaturesUnitTest.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/test/java/com/example/ScaleFeaturesUnitTest.kt)).
   - Pastikan [`Code.gs`](file:///Users/rullyberiandi/StudioProjects/LSR/Code.gs) di root repository juga disinkronkan dari `GoogleAppsScriptSnippet.CODE_GS` setiap kali melakukan rilis ke editor Apps Script agar selalu identik.
2. **Standar URL Gambar `lh3` & Media**:
   - Bukti foto berwatermark & foto profil disimpan di `filesDir/evidence_vault/`, dan saat diunggah ke Google Drive Apps Script (`eObs_Photos`, `LSR_Photos`, `Profile_Photos`) selalu mengembalikan URL kanonik **`https://lh3.googleusercontent.com/d/<FILE_ID>`** serta `photo_sha256` ke `Audit_Ledger`.
3. **Admin Database Lock & Config Global Firestore (`system/config`)**:
   - Pengaturan URL HTTPS `/exec` di [`LoginGateScreen.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/ui/screens/LoginGateScreen.kt) dan [`SettingsScreen.kt`](file:///Users/rullyberiandi/StudioProjects/LSR/app/src/main/java/com/example/ui/screens/SettingsScreen.kt) dilindungi password Admin SHA-256 (`LsrViewModel.verifyAdminDatabasePassword`, lockout 5x/30s) dan dipublikasikan ke `system/config`.

---

## 6. Cara Setup Sheet & Update Web App Deployment (Tanpa Mengubah URL `/exec`)

1. Buka Google Sheets -> **Ekstensi** -> **Apps Script**.
2. Salin seluruh isi `GoogleAppsScriptSnippet.CODE_GS` (**v4.0**) ke editor Apps Script, lalu simpan (`Cmd+S` / `Ctrl+S`).
3. Pilih fungsi **`setupSheets`** pada dropdown di toolbar atas -> klik **Run** -> izinkan akses. Keempat tab (`LSR_Inspections`, `LSR_Findings`, `Audit_Ledger`, dan `user`) akan otomatis terbuat beserta header-nya.
4. *(Opsional)* Tambahkan Script Property `APP_API_TOKEN` untuk token pengaman tambahan.
5. Klik **Terapkan (Deploy)** -> **Kelola penerapan (Manage deployments)** -> Edit -> **Versi baru (New version)** -> *Who has access* = **Anyone** -> **Deploy**.
6. Buka **Sidebar -> Cloud Sync & Gateway** di aplikasi Android lalu tekan **Tes Koneksi GAS** untuk memastikan respons terbaca **`v4.0`**.
