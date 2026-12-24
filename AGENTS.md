# AI Agent Guidelines & Vibecoding Ruleset

This document defines the operating rules, architectural boundaries, and coding standards for all AI agents (Antigravity, Cursor, Claude Code, Copilot, Gemini CLI) collaborating on the **HSE LSR Inspector** codebase.

---

## 1. Core Operating Philosophy: Ponytail Mode (Lazy Senior Dev)

> *"The best code is the code never written. Solve the whole problem with the smallest, cleanest, most robust change."*

1. **YAGNI (You Aren't Gonna Need It)**:
   - Do not invent speculative abstractions, premature generic interfaces, or boilerplate wrappers for hypothetical future requirements.
   - Always prefer standard Kotlin / Jetpack Compose / Android SDK constructs over custom reinventions.
2. **Minimal Working Diffs**:
   - Touch only the lines, callers, and tests required to fulfill the user's intent.
   - Clean, readable, surgical code changes beat 500-line rewrites every time.
3. **Preserve Existing Architecture**:
   - Adhere to the established MVI/MVVM StateFlow pattern, Room DAO contracts, and Firestore Manager structures.
   - Reuse existing UI components (`HseBrandLogo`, `HseBrandBadge`, `StandardActionScreen`) rather than building duplicates.
4. **Safety & Zero Data Loss**:
   - Never skip error boundaries, trust validations, or Room database transactions.
   - In field safety inspections, audit data loss is a critical incident. Always ensure optimistic local persistence before remote sync.

---

## 2. Technical Stack Snapshot

| Layer | Technologies |
| :--- | :--- |
| **Platform** | Android (Min SDK 24, Target SDK 36, Compile SDK 36) |
| **Language & Tooling** | Kotlin 2.2.10, AGP 9.5.3, KSP 2.3.6 |
| **UI Toolkit** | Jetpack Compose (BOM 2024.09.00), Material 3 |
| **Local Storage** | Room 2.7.0 (`AppDatabase` v8, `LsrDao`, `MIGRATION_3_4`..`MIGRATION_7_8`), `SecurityVault` (Android Keystore AES-256-GCM), `filesDir/evidence_vault/` |
| **Capture & Anti-Tamper** | CameraX 1.5.0, Play Services Location 21.3.0 (`LocationGuard`), `ExifInterface` 1.4.2, `AntiTamperCrypto` (SHA-256 hash chain + HMAC-SHA256), `SecurityNetworkClient` (TLS 1.3 HTTPS-only) |
| **Cloud & Realtime** | Firebase BoM 34.15.0 (Firestore 100 MB persistent cache + `startAfter` cursor + `updatedAt` delta, Auth, Storage, FCM), WorkManager 2.12.0 (`SyncWorker`, `DraftReminderWorker`, `CacheEvictionWorker`), Google Apps Script v4.0 (`Audit_Ledger`), Cloudflare SaaS / Own GAS (`e.Obs`) |
| **Serialization** | Moshi Kotlin Codegen 1.15.2 |
| **Architecture** | Single-Activity (`MainActivity`), StateFlow, AndroidViewModel |

---

## 3. Tool Usage Guardrails for AI

1. **File Edits**:
   - **Never** use shell commands (`sed`, `awk`, `cat >`, `echo`) to modify source code files.
   - Always use IDE-integrated editing tools (`replace_file_content`, `multi_replace_file_content`, `write_file`) to preserve IDE memory buffers.
2. **File Inspection**:
   - Always use `read_file`, `find_files`, `find_declaration`, and `grep`.
   - Never run raw shell `find` or `grep` when native tools are available.
3. **Build & Test Verification**:
   - After modifying Kotlin code or Gradle files, trigger `:app:installDebug` or `:app:testDebugUnitTest` to ensure zero compilation regressions.

---

## 4. Documentation Map for AI Context

Before writing code or answering structural questions, consult in this order:
- [`docs/PROJECT_CONTEXT.md`](file:///Users/rullyberiandi/StudioProjects/LSR/docs/PROJECT_CONTEXT.md) – **Start here**: living baseline, completed features, technical gotchas, and handover snapshot.
- [`docs/ARCHITECTURE_AND_RULES.md`](file:///Users/rullyberiandi/StudioProjects/LSR/docs/ARCHITECTURE_AND_RULES.md) – Single source of truth: Room v8, Anti-Manipulation 3-Layer Defense, dual-pipeline sync, cursor pagination, RBAC + SoD matrix, and tech debt.
- [`CHANGELOG.md`](file:///Users/rullyberiandi/StudioProjects/LSR/CHANGELOG.md) – Versioned release notes (`v2.4.0` / App `v1.1`).
- [`docs/PRD.md`](file:///Users/rullyberiandi/StudioProjects/LSR/docs/PRD.md) – Functional requirements, persona workflows, IOGP 459 & OSHA compliance rules, Anti-Tamper & Integrity UI.
- [`docs/ARCHITECTURE.md`](file:///Users/rullyberiandi/StudioProjects/LSR/docs/ARCHITECTURE.md) – Technical data flow, Compose hierarchy, Security layer, Room & Firestore schemas.
- [`docs/APPS_SCRIPT_BLUEPRINT.md`](file:///Users/rullyberiandi/StudioProjects/LSR/docs/APPS_SCRIPT_BLUEPRINT.md) – Google Apps Script v4.0 architecture, `LockService`, 25s mutation lock, `Audit_Ledger` append-only sheet, and sheet schema.
- [`docs/PERMISSIONS_AND_SECURITY.md`](file:///Users/rullyberiandi/StudioProjects/LSR/docs/PERMISSIONS_AND_SECURITY.md) – Anti-Manipulation 3 layers, Role-based access control, SoD, security rules, signing keys.
- [`docs/AI_DEVELOPMENT_GUIDE.md`](file:///Users/rullyberiandi/StudioProjects/LSR/docs/AI_DEVELOPMENT_GUIDE.md) – Step-by-step recipes for adding rules, endpoints, screens, and debugging anti-tamper flows.

---

## 5. UI/UX, Anti-Manipulation & Production Baseline Rules (v1.1+)

- **App Identity & Version**: **HSSE.Tech** (`applicationId = "com.lowerzakum.lsr"`, `versionCode = 2`, `versionName = "1.1"`, **© 2025 HSSE.Tech**), mendukung 3-tier progressive portal (**Starter GAS** `< 50` user sebagai default entry via sheet `user`, **Growth Cloudflare SaaS** `> 50` user, & **Enterprise Firebase** `lowerzakum-482af`) dengan isolasi penuh per portal aktif, zero auto-defaulting ke tenant enterprise sebelum setup, dan `.gitignore` credential hygiene.
- **Canonical GitHub Repository**: Remote `origin` is always `https://github.com/hasan2811/LSR.git` (default branch `main`). Always verify `git remote -v` points to `https://github.com/hasan2811/LSR.git` and push to `origin main` after confirming zero tracked secrets.
- **Non-Negotiable Anti-Manipulation Rules (NEVER REINTRODUCE VIOLATIONS)**:
  1. **No Gallery / External Camera (Photos Optional via CameraX Only)**: Never add `PickVisualMedia`, `GetContent`, or `TakePicture` external camera pickers. Field evidence & profile photos MUST use `CameraXCaptureDialog` + `EvidencePhotoHelper.processCapturedCameraPhoto` saving exclusively to `filesDir/evidence_vault/` (foto temuan bersifat opsional di form e.Obs & LSR, namun jika dilampirkan wajib via CameraX).
  2. **All Remote Image URLs Must Normalize to `lh3`**: Always pass Drive / gateway image URLs through `EObsRepository.normalizeLh3Url()` (`https://lh3.googleusercontent.com/d/<FILE_ID>`) across repositories, GAS responses, Firestore sync, and UI loaders while preserving local `filesDir/evidence_vault/` paths.
  3. **No Mock GPS & No Manual Backdate**: Never allow manual date/time overrides for `capturedAt` or `gpsTime`. `LocationGuard.acquireVerifiedLocation` MUST block mock locations (`isMock` / `isFromMockProvider`) and unavailable GPS fixes. Delayed reporting MUST use explicit `entryFlag = "LATE_ENTRY"` with `incidentDate` + `lateEntryReason` while keeping `capturedAt` locked to real capture time.
  4. **Strict Append-Only**: Never add `DELETE` queries, `deleteFinding`, `deleteEObs*`, or finding cache eviction. Status transitions MUST append a new `AuditLedgerEvent` chained via `prevHash -> recordHash` (`AntiTamperCrypto`).
  5. **HTTPS-Only & Keystore Encryption**: Never allow `http://` (`cleartextTrafficPermitted="false"`, `SecurityNetworkClient.isValidHttpsUrl`). Sensitive tokens, credentials, and offline ledger payloads MUST be encrypted with `SecurityVault` (Android Keystore AES-256-GCM) and POST/PUT requests signed with HMAC-SHA256 (`X-Signature`).
- **Clean Navigation, Card & Filter UX Structure**:
  - **Shell**: Minimal header (`☰` + active page title | Bell | Profile), Rich Sidebar (`HsseSidebarDrawerContent` with clickable User Profile Photo card, `Issues`, `Dashboard`, `Verify Integrity`, `Settings`, `Support` — **no Logout button in sidebar**), and **3-Item Bottom Bar** (`Issues/Activity` | **Adaptive Floating `+` Form CTA** for `LSR` / `e.Obs` | `Dashboard`).
  - **Cards & Filters**: Keep feed cards clean without heavy capsules (bare bold colored `UA`/`UC`/`SA`/`SC`/`NM` text + top-right **circular severity-colored ring around status icon**). Filter bottom sheets (`ActivityFilterBottomSheet`, `DashboardFilterBottomSheet`) and LSR PIC picker must use `SleekDropdownField` (`SleekPickerComponents.kt`) rather than sprawling pill grids.
- **Localization Parity**: Never display raw underscore keys. Every `AppStrings.get(key, language)` call must exist in both `idStrings` and `enStrings` in `AppLanguage.kt`.
- **Ergonomic Field Controls & Inputs**: Survey answer buttons (`YA` / `TIDAK` / `N/A`) must remain single-line (`maxLines = 1, softWrap = false`), minimum `56.dp` height, empty states must center-align both title and description, and compact search inputs must use `SleekSearchFilterBar` (`BasicTextField`) rather than height-constrained M3 `OutlinedTextField`.
