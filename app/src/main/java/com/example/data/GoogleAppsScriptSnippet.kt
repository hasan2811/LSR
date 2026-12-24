package com.example.data

object GoogleAppsScriptSnippet {
    const val DEFAULT_WEBHOOK_URL: String =
        "https://script.google.com/macros/s/AKfycbzjSqa_Glj2UTJ3Y2Dpp78h7Ga2V6QZsLLJNJ1lkNZpMZZrcPIieniRmopB6FRClf63hw/exec"

    val CODE_GS: String = """
/**
 * ============================================================================
 * HSSE.Tech — UNIFIED GOOGLE APPS SCRIPT BACKEND v4.0
 * (LSR + e.Obs + Master_Settings + user + Audit_Ledger + Google Drive Vault)
 * ============================================================================
 * 1 Integrated Spreadsheet mengelola seluruh modul:
 * - Sheet "Observations"    : Data e.Obs (Feed, Form, Tracker, Close-Out)
 * - Sheet "Master_Settings" : Dropdown dinamis (Contractors, Locations, Finding/Hazard Types, Severities)
 * - Sheet "LSR_Inspections" : Rekap audit Life-Saving Rules (LSR)
 * - Sheet "LSR_Findings"    : Temuan ketidaksesuaian LSR + Evidence Photo URL
 * - Sheet "user"            : Direktori & autentikasi user terpusat (5 starter user siap pakai)
 * - Sheet "Audit_Ledger"    : Jejak audit Append-Only anti-manipulasi (LSR + e.Obs)
 *
 * Google Drive Evidence Vault (otomatis dibuat saat ada upload foto):
 * - Folder Utama : HSSE_Tech_Evidence_Vault
 *   - Subfolder  : eObs_Photos  (foto temuan & close-out e.Obs)
 *   - Subfolder  : LSR_Photos   (foto bukti temuan LSR)
 * - Format URL   : https://lh3.googleusercontent.com/d/<FILE_ID>
 *
 * CARA SETUP AWAL / UPDATE DEPLOYMENT (URL /exec TETAP SAMA):
 * 1. Buka Google Sheets -> Ekstensi -> Apps Script.
 * 2. Ganti seluruh isi Code.gs dengan kode ini, lalu Simpan (Ctrl+S / Cmd+S).
 * 3. Pilih fungsi "setupSheets" di dropdown atas -> klik "Run" (berikan izin Sheets & Drive).
 * 4. Klik "Terapkan" (Deploy) -> "Kelola penerapan" -> edit -> "Versi baru" (atau Penerapan baru).
 * 5. Pilih "Aplikasi Web" (Web App), "Jalankan sebagai: Saya", "Yang memiliki akses: Siapa saja" (Anyone).
 * 6. Salin URL Web App (.../exec) ke aplikasi HSSE.Tech.
 */

var SHEET_INSPECTIONS = "LSR_Inspections";
var SHEET_INSPECTIONS_LEGACY = "Inspeksi_LSR";
var SHEET_FINDINGS = "LSR_Findings";
var SHEET_OBSERVATIONS = "Observations";
var SHEET_MASTER_SETTINGS = "Master_Settings";
var SHEET_USERS = "user";
var SHEET_AUDIT_LEDGER = "Audit_Ledger";

var DRIVE_ROOT_FOLDER = "HSSE_Tech_Evidence_Vault";
var DRIVE_EOBS_FOLDER = "eObs_Photos";
var DRIVE_LSR_FOLDER = "LSR_Photos";
var DRIVE_PROFILE_FOLDER = "Profile_Photos";

var AUDIT_LEDGER_HEADERS = [
  "sequence_index",
  "record_id",
  "module",
  "event_type",
  "lsr_rule_id",
  "category",
  "status",
  "actor_id",
  "captured_at",
  "gps_time",
  "server_received_at",
  "latitude",
  "longitude",
  "accuracy_meters",
  "photo_sha256",
  "prev_hash",
  "record_hash",
  "entry_flag",
  "incident_date",
  "late_entry_reason",
  "hmac_signature"
];

var INSPECTION_HEADERS = [
  "Timestamp (ISO)",
  "Timestamp (ms)",
  "Inspection ID",
  "Inspector Name",
  "Company",
  "Area / Location",
  "Compliance Score (%)",
  "LSR Categories",
  "Total Rules",
  "YES",
  "NO",
  "NA",
  "Raw Answers JSON",
  "Entry Flag",
  "Incident Date",
  "Late Entry Reason",
  "Record Hash"
];

var FINDINGS_HEADERS = [
  "Timestamp (ISO)",
  "Timestamp (ms)",
  "Finding Key",
  "Inspection ID",
  "Inspector Name",
  "Company",
  "Area / Location",
  "Rule ID",
  "Category",
  "Violation Question",
  "Standard Reference",
  "Severity",
  "PIC Name",
  "PIC Email",
  "Observation Notes",
  "Corrective Action",
  "Status",
  "Rating",
  "Updated At (ms)",
  "Evidence Photo URL"
];

var OBSERVATION_HEADERS = [
  "Observation_ID",
  "Timestamp",
  "Date",
  "Week",
  "Location",
  "General_Contractor",
  "Type_of_Finding",
  "Type_of_Hazard",
  "Finding_Description",
  "Photo_of_Finding_URL",
  "Finding_Severity",
  "Corrective_Action",
  "Due_Date",
  "Status",
  "Close_Out_Evidence_URL",
  "Reported_By",
  "Assigned_To",
  "Rating",
  "Updated_At_Ms",
  "Entry_Flag",
  "Incident_Date",
  "Late_Entry_Reason",
  "Photo_SHA256",
  "Record_Hash"
];

var MASTER_SETTINGS_HEADERS = [
  "Contractors",
  "Locations",
  "Finding_Types",
  "Hazard_Types",
  "Severities",
  "Support_Whatsapp",
  "Project_Start_Date"
];

var USER_HEADERS = [
  "name",
  "email",
  "role",
  "company",
  "password",
  "uid",
  "created_at",
  "updated_at",
  "photo_url"
];

/**
 * Jalankan fungsi ini secara manual di editor Apps Script (Run -> setupSheets)
 * untuk membuat semua tab terintegrasi + folder Drive Evidence Vault.
 */
function setupSheets() {
  var ss = SpreadsheetApp.getActiveSpreadsheet();
  getOrCreateSheet(ss, SHEET_OBSERVATIONS, OBSERVATION_HEADERS);
  var settingsSheet = getOrCreateSheet(ss, SHEET_MASTER_SETTINGS, MASTER_SETTINGS_HEADERS);
  seedMasterSettingsIfEmpty(settingsSheet);
  getOrCreateSheet(ss, SHEET_INSPECTIONS, INSPECTION_HEADERS);
  getOrCreateSheet(ss, SHEET_FINDINGS, FINDINGS_HEADERS);
  getOrCreateSheet(ss, SHEET_AUDIT_LEDGER, AUDIT_LEDGER_HEADERS);
  var userSheet = getUsersSheet(ss, true);
  ensureHeadersPresent(userSheet, USER_HEADERS);
  seedStarterUsersIfEmpty(ss, userSheet);

  // Pastikan folder Google Drive Evidence Vault juga langsung siap
  try {
    getOrCreateDriveSubfolder(DRIVE_ROOT_FOLDER, DRIVE_EOBS_FOLDER);
    getOrCreateDriveSubfolder(DRIVE_ROOT_FOLDER, DRIVE_LSR_FOLDER);
    getOrCreateDriveSubfolder(DRIVE_ROOT_FOLDER, DRIVE_PROFILE_FOLDER);
  } catch (driveErr) {
    Logger.log("Drive folder init note: " + driveErr.toString());
  }

  SpreadsheetApp.flush();
  Logger.log("Setup selesai: Observations, Master_Settings, LSR_Inspections, LSR_Findings, Audit_Ledger, user (5 starter user), dan Drive Vault siap.");
  return "Setup selesai: Semua sheet terintegrasi & Drive Vault siap.";
}

function seedMasterSettingsIfEmpty(sheet) {
  if (!sheet || sheet.getLastRow() > 1) return;
  var contractors = ["HSSE Tech Operations", "PT Main Contractor", "PT Vendor Maintenance"];
  var locations = ["Platform 04", "Rig Bravo", "Main Jetty", "Workshop A", "Warehouse B"];
  var findingTypes = ["Unsafe Action", "Unsafe Condition", "Nearmiss", "Safe Action", "Safe Condition"];
  var hazardTypes = ["Working at Height", "Lifting Operations", "Hot Work", "Electrical", "Confined Space", "Housekeeping", "PPE", "Other"];
  var severities = ["Minor", "Major", "Serious"];

  var maxLen = Math.max(contractors.length, locations.length, findingTypes.length, hazardTypes.length, severities.length);
  var rows = [];
  for (var i = 0; i < maxLen; i++) {
    rows.push([
      contractors[i] || "",
      locations[i] || "",
      findingTypes[i] || "",
      hazardTypes[i] || "",
      severities[i] || "",
      i === 0 ? "" : "",
      i === 0 ? "" : ""
    ]);
  }
  sheet.getRange(2, 1, rows.length, MASTER_SETTINGS_HEADERS.length).setValues(rows);
}

function seedStarterUsersIfEmpty(ss, sheet) {
  if (!sheet || sheet.getLastRow() > 1) return;
  var tz = ss.getSpreadsheetTimeZone() || "Asia/Jakarta";
  var nowIso = Utilities.formatDate(new Date(), tz, "yyyy-MM-dd HH:mm:ss");
  var defaultHash = hashPasswordServer("hsse1234");
  var starters = [
    { name: "Ahmad Fauzi", email: "ahmad.fauzi@hssetech.id", role: "Lead HSE Inspector", company: "HSSE Tech Operations", uid: "starter_1" },
    { name: "Eka Wijaya", email: "eka.wijaya@hssetech.id", role: "HSE Manager / Admin", company: "HSSE Tech Operations", uid: "starter_2" },
    { name: "Budi Santoso", email: "budi.santoso@maincon.id", role: "Supervisor", company: "PT Main Contractor", uid: "starter_3" },
    { name: "Citra Lestari", email: "citra.lestari@maincon.id", role: "Field PIC", company: "PT Main Contractor", uid: "starter_4" },
    { name: "Dedi Pratama", email: "dedi.pratama@vendor.id", role: "Field PIC", company: "PT Vendor Maintenance", uid: "starter_5" }
  ];
  for (var i = 0; i < starters.length; i++) {
    var u = starters[i];
    appendRowByHeaders(sheet, USER_HEADERS, {
      "name": sanitizeSheetText(u.name),
      "email": sanitizeSheetText(u.email),
      "role": sanitizeSheetText(u.role),
      "company": sanitizeSheetText(u.company),
      "password": sanitizeSheetText(defaultHash),
      "uid": sanitizeSheetText(u.uid),
      "created_at": nowIso,
      "updated_at": nowIso
    });
  }
}

function doGet(e) {
  try {
    var params = (e && e.parameter) ? e.parameter : {};
    if (!validateRequestToken(params.token || "")) {
      return jsonResponse({
        status: "error",
        version: "4.0",
        code: "UNAUTHORIZED",
        message: "Token aplikasi tidak valid."
      });
    }
    var action = (params.action || "sync_all").toString();
    var limit = Math.min(Math.max(parseInt(params.limit || "60", 10) || 60, 1), 500);
    var since = parseInt(params.since || "0", 10) || 0;

    if (action === "ping") {
      return jsonResponse({
        status: "online",
        version: "4.0",
        supportsPull: true,
        supportsEObs: true,
        supportsDriveUpload: true,
        supportsUserAuth: true,
        supportsAuditLedger: true,
        appendOnlyEnforced: true,
        lockProtected: true,
        appTokenProtected: getConfiguredAppToken() !== "",
        service: "HSSE.Tech Unified Webhook v4.0 (LSR + e.Obs + Drive Vault)",
        serverTime: new Date().getTime(),
        message: "doGet & doPost active (LSR + e.Obs + Drive Vault + Audit_Ledger + LockService ready)."
      });
    }

    var ss = SpreadsheetApp.getActiveSpreadsheet();

    if (action === "setup") {
      setupSheets();
      return jsonResponse({
        status: "online",
        version: "4.0",
        message: "Sheets & Drive Vault initialized: Observations, Master_Settings, LSR_Inspections, LSR_Findings, Audit_Ledger, user",
        serverTime: new Date().getTime()
      });
    }

    if (action === "getSettings") {
      var settingsData = readMasterSettings(ss);
      return jsonResponse({
        status: "Success",
        version: "4.0",
        settings: settingsData,
        serverTime: new Date().getTime()
      });
    }

    if (action === "getFeed") {
      var feedLimit = Math.min(Math.max(parseInt(params.limit || "25", 10) || 25, 1), 500);
      var offset = Math.max(parseInt(params.cursor || "0", 10) || 0, 0);
      var clientEtag = String(params.etag || "").trim();
      var obsPage = readObservationsPage(ss, feedLimit, offset);
      if (offset === 0 && clientEtag !== "" && clientEtag === obsPage.etag) {
        return jsonResponse({
          status: "not_modified",
          version: "4.0",
          etag: obsPage.etag,
          serverTime: new Date().getTime()
        });
      }
      return jsonResponse({
        status: "Success",
        version: "4.0",
        items: obsPage.items,
        data: obsPage.items,
        next_cursor: obsPage.nextCursor,
        has_more: obsPage.hasMore,
        etag: obsPage.etag,
        serverTime: new Date().getTime()
      });
    }

    if (action === "list" || action === "getTracker") {
      var allObs = readObservationsPage(ss, 500, 0);
      return jsonResponse({
        status: "Success",
        version: "4.0",
        data: allObs.items,
        items: allObs.items,
        serverTime: new Date().getTime()
      });
    }

    if (action === "getDetail") {
      var targetId = String(params.id || params.observationId || "").trim();
      var detailItem = findObservationById(ss, targetId);
      if (!detailItem) {
        return jsonResponse({
          status: "Error",
          version: "4.0",
          message: "Observasi tidak ditemukan: " + targetId
        });
      }
      return jsonResponse({
        status: "Success",
        version: "4.0",
        item: detailItem,
        serverTime: new Date().getTime()
      });
    }

    var inspections = [];
    var findings = [];
    var users = [];
    var observations = [];
    var settings = readMasterSettings(ss);
    var companies = settings.contractors.slice();
    var seenCompanies = {};
    for (var sc = 0; sc < companies.length; sc++) {
      seenCompanies[companies[sc].toLowerCase()] = true;
    }

    if (action === "sync_all" || action === "inspections") {
      inspections = readInspectionsFromSheet(ss, limit, since);
    }
    if (action === "sync_all" || action === "findings") {
      findings = readFindingsFromSheet(ss, limit, since);
    }
    if (action === "sync_all" || action === "observations") {
      observations = readObservationsPage(ss, limit, 0).items;
    }
    if (action === "sync_all" || action === "users") {
      users = readUsersFromSheet(ss, 200);
      for (var c = 0; c < users.length; c++) {
        var comp = String(users[c].company || "").trim();
        var compKey = comp.toLowerCase();
        if (comp !== "" && !seenCompanies[compKey]) {
          seenCompanies[compKey] = true;
          companies.push(comp);
        }
      }
    }

    return jsonResponse({
      status: "online",
      version: "4.0",
      supportsPull: true,
      supportsEObs: true,
      supportsDriveUpload: true,
      supportsUserAuth: true,
      supportsAuditLedger: true,
      appendOnlyEnforced: true,
      lockProtected: true,
      service: "HSSE.Tech Unified Webhook v4.0",
      serverTime: new Date().getTime(),
      counts: {
        inspections: inspections.length,
        findings: findings.length,
        observations: observations.length,
        users: users.length,
        companies: companies.length
      },
      inspections: inspections,
      findings: findings,
      observations: observations,
      users: users,
      companies: companies,
      locations: settings.locations,
      settings: settings
    });
  } catch (err) {
    return jsonResponse({
      status: "error",
      version: "4.0",
      message: err.toString()
    });
  }
}

function doPost(e) {
  var lock = LockService.getScriptLock();
  var lockAcquired = false;
  try {
    if (!e || !e.postData || !e.postData.contents) {
      return jsonResponse({ status: "error", message: "No post data received" });
    }

    var data = JSON.parse(e.postData.contents);
    var paramToken = (e && e.parameter && e.parameter.token) ? e.parameter.token : "";
    if (!validateRequestToken(data.appToken || paramToken)) {
      return jsonResponse({
        status: "error",
        version: "4.0",
        code: "UNAUTHORIZED",
        message: "Token aplikasi tidak valid."
      });
    }
    var action = (data.action || "submit_inspection").toString();

    if (action === "ping") {
      return jsonResponse({
        status: "success",
        version: "4.0",
        supportsPull: true,
        supportsEObs: true,
        supportsDriveUpload: true,
        supportsUserAuth: true,
        supportsAuditLedger: true,
        appendOnlyEnforced: true,
        lockProtected: true,
        appTokenProtected: getConfiguredAppToken() !== "",
        message: "Google Apps Script v4.0 connected (LSR + e.Obs + Drive Vault + Audit_Ledger + user ready)",
        serverTime: new Date().getTime()
      });
    }

    lockAcquired = lock.tryLock(25000);
    if (!lockAcquired) {
      return jsonResponse({
        status: "error",
        version: "4.0",
        message: "Server sibuk memproses sinkronisasi lain, silakan coba beberapa detik lagi."
      });
    }

    var ss = SpreadsheetApp.getActiveSpreadsheet();

    // e.Obs Unified Auth (username/email + code/password)
    if (action === "login") {
      var eobsLoginRes = loginEObsInSheet(ss, data);
      SpreadsheetApp.flush();
      return jsonResponse(eobsLoginRes);
    }

    // LSR / Main Auth Actions
    if (action === "register_user") {
      var regResult = registerUserInSheet(ss, data);
      SpreadsheetApp.flush();
      return jsonResponse(regResult);
    }

    if (action === "login_user") {
      var loginResult = loginUserInSheet(ss, data);
      SpreadsheetApp.flush();
      return jsonResponse(loginResult);
    }

    if (action === "sync_user" || action === "upsert_user") {
      var syncedUser = upsertUserInSheet(ss, data);
      SpreadsheetApp.flush();
      return jsonResponse({
        status: "success",
        version: "4.0",
        action: "sync_user",
        user: syncedUser,
        serverTime: new Date().getTime()
      });
    }

    if (action === "delete_user") {
      var delUserRes = deleteUserInSheet(ss, data);
      SpreadsheetApp.flush();
      return jsonResponse(delUserRes);
    }

    if (action === "delete" || action === "deleteReport" || action === "delete_finding") {
      return jsonResponse({
        status: "error",
        version: "4.0",
        code: "APPEND_ONLY_VIOLATION",
        message: "Penghapusan data (DELETE) diblokir oleh arsitektur Anti-Manipulasi Append-Only."
      });
    }

    // e.Obs Write Actions
    if (action === "newReport") {
      var newObsRes = newObservationReport(ss, data);
      SpreadsheetApp.flush();
      return jsonResponse(newObsRes);
    }

    if (action === "updateReport" || action === "updateAction") {
      var updateObsRes = updateObservationReport(ss, data);
      SpreadsheetApp.flush();
      return jsonResponse(updateObsRes);
    }

    if (action === "editReport") {
      var editObsRes = editObservationReport(ss, data);
      SpreadsheetApp.flush();
      return jsonResponse(editObsRes);
    }

    if (action === "sendReminder") {
      return jsonResponse({
        status: "Success",
        version: "4.0",
        message: "Pengingat tercatat untuk observasi " + String(data.observationId || "") + ".",
        serverTime: new Date().getTime()
      });
    }

    // Audit Ledger Append
    if (action === "append_ledger") {
      var ledgerReceipt = appendAuditLedgerRow(ss, data);
      SpreadsheetApp.flush();
      return jsonResponse({
        status: "success",
        version: "4.0",
        action: "append_ledger",
        serverTime: ledgerReceipt.serverReceivedAt,
        recordHash: ledgerReceipt.recordHash
      });
    }

    // LSR Finding Update (including optional Drive photo upload -> LSR_Photos)
    if (action === "update_finding") {
      var findingPhotoUrl = "";
      if (data.image || data.photoBase64) {
        var fKeySafe = String(data.findingKey || ("LSR_" + (data.timestamp || new Date().getTime())))
          .replace(new RegExp("[^A-Za-z0-9_-]", "g"), "_");
        findingPhotoUrl = saveEvidencePhotoToDrive(
          data.image || data.photoBase64,
          data.mimeType || "image/jpeg",
          "LSR_" + fKeySafe + "_" + new Date().getTime() + ".jpg",
          DRIVE_LSR_FOLDER
        );
        if (findingPhotoUrl !== "") {
          data.evidencePhotoUrl = findingPhotoUrl;
        }
      }

      var updated = upsertFindingRow(ss, data);
      if (data.recordHash) {
        appendAuditLedgerRow(ss, {
          sequenceIndex: data.sequenceIndex || 0,
          recordId: data.findingKey || ("LSR-" + (data.timestamp || new Date().getTime())),
          module: "LSR",
          eventType: findingPhotoUrl !== "" ? "EVIDENCE_PHOTO_SYNCED" : "STATUS_UPDATED",
          lsrRuleId: data.ruleId || "",
          category: data.category || "",
          status: normalizeStatusServer(data.status || "OPEN"),
          actorId: data.picEmail || data.inspectorName || "",
          capturedAt: data.capturedAt || new Date().getTime(),
          gpsTime: data.gpsTime || 0,
          latitude: data.latitude || 0,
          longitude: data.longitude || 0,
          accuracyMeters: data.accuracyMeters || 0,
          photoSha256: data.photoSha256 || "NO_PHOTO",
          prevHash: data.prevHash || "",
          recordHash: data.recordHash || "",
          entryFlag: data.entryFlag || "ON_TIME",
          incidentDate: data.incidentDate || "",
          lateEntryReason: data.lateEntryReason || "",
          hmacSignature: data.hmacSignature || ""
        });
      }
      SpreadsheetApp.flush();
      return jsonResponse({
        status: "success",
        version: "4.0",
        action: "update_finding",
        updated: updated,
        photoUrl: findingPhotoUrl,
        serverTime: new Date().getTime()
      });
    }

    // Default: submit_inspection (LSR Audit)
    var inspectionSheet = getOrCreateSheet(ss, SHEET_INSPECTIONS, INSPECTION_HEADERS);
    var findingsSheet = getOrCreateSheet(ss, SHEET_FINDINGS, FINDINGS_HEADERS);

    var timestampMs = Number(data.timestamp || new Date().getTime());
    var dateObj = new Date(timestampMs);
    var tz = ss.getSpreadsheetTimeZone() || "Asia/Jakarta";
    var formattedIso = Utilities.formatDate(dateObj, tz, "yyyy-MM-dd HH:mm:ss");

    var inspectionId = (data.inspectionId || ("LSR-" + timestampMs)).toString();
    var inspectorName = (data.inspectorName || "-").toString();
    var company = (data.company || "-").toString();
    var area = (data.area || "-").toString();
    var score = data.score !== undefined ? Number(data.score) : 0;
    var lsrCategories = Array.isArray(data.applicableModules)
      ? data.applicableModules.join(", ")
      : (data.lsrCategories || "").toString();
    var totalQuestions = Number(data.totalQuestions || (data.answers ? data.answers.length : 0));
    var yesCount = Number(data.yesCount || 0);
    var noCount = Number(data.noCount || 0);
    var naCount = Number(data.naCount || 0);
    var rawJson = JSON.stringify(data.answers || []);

    if (!hasInspectionSignature(inspectionSheet, timestampMs, inspectorName, area)) {
      appendRowByHeaders(inspectionSheet, INSPECTION_HEADERS, {
        "Timestamp (ISO)": formattedIso,
        "Timestamp (ms)": timestampMs,
        "Inspection ID": sanitizeSheetText(inspectionId),
        "Inspector Name": sanitizeSheetText(inspectorName),
        "Company": sanitizeSheetText(company),
        "Area / Location": sanitizeSheetText(area),
        "Compliance Score (%)": score + "%",
        "LSR Categories": sanitizeSheetText(lsrCategories),
        "Total Rules": totalQuestions,
        "YES": yesCount,
        "NO": noCount,
        "NA": naCount,
        "Raw Answers JSON": rawJson,
        "Entry Flag": sanitizeSheetText(String(data.entryFlag || "ON_TIME")),
        "Incident Date": sanitizeSheetText(String(data.incidentDate || "")),
        "Late Entry Reason": sanitizeSheetText(String(data.lateEntryReason || "")),
        "Record Hash": sanitizeSheetText(String(data.recordHash || ""))
      });

      if (data.recordHash) {
        appendAuditLedgerRow(ss, {
          sequenceIndex: 0,
          recordId: "LSR-AUDIT-" + inspectionId,
          module: "LSR",
          eventType: "INSPECTION_SUBMITTED",
          lsrRuleId: lsrCategories || "LSR-AUDIT",
          category: lsrCategories,
          status: "SCORE_" + score,
          actorId: inspectorName,
          capturedAt: data.capturedAt || timestampMs,
          gpsTime: data.gpsTime || 0,
          latitude: data.latitude || 0,
          longitude: data.longitude || 0,
          accuracyMeters: data.accuracyMeters || 0,
          photoSha256: "NO_PHOTO",
          prevHash: data.prevHash || "",
          recordHash: data.recordHash || "",
          entryFlag: data.entryFlag || "ON_TIME",
          incidentDate: data.incidentDate || "",
          lateEntryReason: data.lateEntryReason || "",
          hmacSignature: data.hmacSignature || ""
        });
      }
    }

    var findingsList = Array.isArray(data.findings) ? data.findings : [];
    var findingPhotos = {};
    for (var i = 0; i < findingsList.length; i++) {
      var f = findingsList[i];
      var fKey = f.findingKey || (timestampMs + "_" + (f.ruleId || "") + "_" + (f.area || area));
      var fPhotoUrl = normalizeDriveLh3Url(f.evidencePhotoUrl || "");
      if ((f.image || f.photoBase64) && fPhotoUrl === "") {
        fPhotoUrl = saveEvidencePhotoToDrive(
          f.image || f.photoBase64,
          "image/jpeg",
          "LSR_" + (f.ruleId || "ITEM") + "_" + timestampMs + ".jpg",
          DRIVE_LSR_FOLDER
        );
      }
      if (fPhotoUrl !== "") {
        findingPhotos[fKey] = fPhotoUrl;
      }
      upsertFindingRow(ss, {
        timestamp: f.timestamp || timestampMs,
        findingKey: fKey,
        inspectionId: inspectionId,
        inspectorName: f.inspectorName || inspectorName,
        company: f.company || company,
        area: f.area || area,
        ruleId: f.ruleId || "-",
        category: f.category || "-",
        itemText: f.itemText || "-",
        standardRef: f.standardRef || "IOGP LSR",
        isCritical: Boolean(f.isCritical),
        picName: f.picName || f.assignedPicName || "Unassigned",
        picEmail: f.picEmail || f.assignedPicEmail || "",
        notes: f.inspectorNotes || f.notes || "-",
        correctiveAction: f.correctiveAction || "-",
        status: normalizeStatusServer(f.status || "OPEN"),
        rating: f.rating || 0,
        evidencePhotoUrl: fPhotoUrl
      }, findingsSheet);
    }

    SpreadsheetApp.flush();

    return jsonResponse({
      status: "success",
      version: "4.0",
      message: "Inspection & Findings saved atomically to Google Sheets",
      inspectionId: inspectionId,
      findingPhotos: findingPhotos,
      serverTime: new Date().getTime()
    });
  } catch (err) {
    return jsonResponse({
      status: "error",
      version: "4.0",
      message: err.toString()
    });
  } finally {
    if (lockAcquired) {
      try { lock.releaseLock(); } catch (ignore) {}
    }
  }
}

// ============================================================================
// GOOGLE DRIVE EVIDENCE VAULT (https://lh3.googleusercontent.com/d/<FILE_ID>)
// ============================================================================

function getOrCreateDriveSubfolder(rootName, subName) {
  var rootFolders = DriveApp.getFoldersByName(rootName);
  var rootFolder = rootFolders.hasNext() ? rootFolders.next() : DriveApp.createFolder(rootName);
  var subFolders = rootFolder.getFoldersByName(subName);
  return subFolders.hasNext() ? subFolders.next() : rootFolder.createFolder(subName);
}

function saveEvidencePhotoToDrive(base64Input, mimeType, fileName, subFolderName) {
  if (!base64Input) return "";
  var raw = String(base64Input).trim();
  if (raw === "") return "";
  if (raw.indexOf("http://") === 0 || raw.indexOf("https://") === 0) {
    return normalizeDriveLh3Url(raw);
  }

  var commaIdx = raw.indexOf(",");
  var cleanBase64 = (raw.indexOf("data:") === 0 && commaIdx !== -1) ? raw.substring(commaIdx + 1) : raw;
  var bytes = Utilities.base64Decode(cleanBase64);
  var blob = Utilities.newBlob(bytes, mimeType || "image/jpeg", fileName || ("evidence_" + new Date().getTime() + ".jpg"));
  var folder = getOrCreateDriveSubfolder(DRIVE_ROOT_FOLDER, subFolderName || DRIVE_EOBS_FOLDER);
  var file = folder.createFile(blob);

  try {
    file.setSharing(DriveApp.Access.ANYONE_WITH_LINK, DriveApp.Permission.VIEW);
  } catch (shareErr) {
    try {
      file.setSharing(DriveApp.Access.ANYONE, DriveApp.Permission.VIEW);
    } catch (ignore) {}
  }

  return "https://lh3.googleusercontent.com/d/" + file.getId();
}

function normalizeDriveLh3Url(rawUrl) {
  var s = String(rawUrl || "").trim();
  if (s === "") return "";
  var qMatch = s.match(new RegExp("[?&]id=([A-Za-z0-9_-]{15,})"));
  if (qMatch && qMatch[1]) {
    return "https://lh3.googleusercontent.com/d/" + qMatch[1];
  }
  var dMatch = s.match(new RegExp("/d/([A-Za-z0-9_-]{15,})"));
  if (dMatch && dMatch[1]) {
    return "https://lh3.googleusercontent.com/d/" + dMatch[1];
  }
  if (new RegExp("^[A-Za-z0-9_-]{20,}$").test(s)) {
    return "https://lh3.googleusercontent.com/d/" + s;
  }
  return s;
}

// ============================================================================
// e.Obs OBSERVATIONS & MASTER SETTINGS MANAGEMENT
// ============================================================================

function readMasterSettings(ss) {
  var sheet = getOrCreateSheet(ss, SHEET_MASTER_SETTINGS, MASTER_SETTINGS_HEADERS);
  seedMasterSettingsIfEmpty(sheet);

  var values = sheet.getDataRange().getValues();
  var headerMap = getHeaderMapFromRow(values[0]);

  function readColumnList(colName, fallbackIdx) {
    var out = [];
    var seen = {};
    for (var r = 1; r < values.length; r++) {
      var val = unsanitizeText(getColValue(values[r], headerMap, colName, fallbackIdx)).trim();
      var key = val.toLowerCase();
      if (val !== "" && !seen[key]) {
        seen[key] = true;
        out.push(val);
      }
    }
    return out;
  }

  var contractors = readColumnList("Contractors", 0);
  var locations = readColumnList("Locations", 1);
  var findingTypes = readColumnList("Finding_Types", 2);
  var hazardTypes = readColumnList("Hazard_Types", 3);
  var severities = readColumnList("Severities", 4);
  var supportWa = values.length > 1 ? unsanitizeText(getColValue(values[1], headerMap, "Support_Whatsapp", 5)).trim() : "";
  var startDate = values.length > 1 ? String(getColValue(values[1], headerMap, "Project_Start_Date", 6) || "").trim() : "";

  // Gabungkan otomatis company yang ada di sheet "user" ke daftar Contractors
  var users = readUsersFromSheet(ss, 200);
  var seenCont = {};
  for (var i = 0; i < contractors.length; i++) {
    seenCont[contractors[i].toLowerCase()] = true;
  }
  for (var u = 0; u < users.length; u++) {
    var comp = String(users[u].company || "").trim();
    if (comp !== "" && comp.toLowerCase() !== "unassigned" && !seenCont[comp.toLowerCase()]) {
      seenCont[comp.toLowerCase()] = true;
      contractors.push(comp);
    }
  }

  if (findingTypes.length === 0) {
    findingTypes = ["Unsafe Action", "Unsafe Condition", "Nearmiss", "Safe Action", "Safe Condition"];
  }
  if (hazardTypes.length === 0) {
    hazardTypes = ["Working at Height", "Lifting Operations", "Hot Work", "Electrical", "Confined Space", "Housekeeping", "PPE", "Other"];
  }
  if (severities.length === 0) {
    severities = ["Minor", "Major", "Serious"];
  }

  return {
    contractors: contractors,
    locations: locations,
    findingTypes: findingTypes,
    hazardTypes: hazardTypes,
    severities: severities,
    supportWhatsapp: supportWa,
    projectStartDate: startDate
  };
}

function isPositiveFindingServer(findingType) {
  var t = String(findingType || "").trim().toLowerCase();
  return t === "safe action" || t === "safe condition" || t.indexOf("safe ") === 0 || t.indexOf("positive") !== -1;
}

function computeIsOverdueServer(dueDateStr, statusStr) {
  if (String(statusStr || "").trim().toLowerCase() === "closed") return false;
  var raw = String(dueDateStr || "").trim();
  if (raw === "" || raw === "-") return false;
  var parsed = Date.parse(raw);
  if (isNaN(parsed)) return false;
  var todayStart = new Date();
  todayStart.setHours(0, 0, 0, 0);
  return parsed < todayStart.getTime();
}

function buildObservationObjectFromRow(row, headerMap) {
  var obsId = unsanitizeText(getColValue(row, headerMap, "Observation_ID", 0)).trim();
  if (obsId === "") return null;
  var statusVal = unsanitizeText(getColValue(row, headerMap, "Status", 13)).trim() || "Open";
  var dueVal = String(getColValue(row, headerMap, "Due_Date", 12) || "").trim();
  var rawPhoto = unsanitizeText(getColValue(row, headerMap, "Photo_of_Finding_URL", 9)).trim();
  var rawCloseOut = unsanitizeText(getColValue(row, headerMap, "Close_Out_Evidence_URL", 14)).trim();

  return {
    Observation_ID: obsId,
    Timestamp: String(getColValue(row, headerMap, "Timestamp", 1) || ""),
    Date: String(getColValue(row, headerMap, "Date", 2) || ""),
    Week: String(getColValue(row, headerMap, "Week", 3) || ""),
    Location: unsanitizeText(getColValue(row, headerMap, "Location", 4)),
    General_Contractor: unsanitizeText(getColValue(row, headerMap, "General_Contractor", 5)),
    Type_of_Finding: unsanitizeText(getColValue(row, headerMap, "Type_of_Finding", 6)),
    Type_of_Hazard: unsanitizeText(getColValue(row, headerMap, "Type_of_Hazard", 7)),
    Finding_Description: unsanitizeText(getColValue(row, headerMap, "Finding_Description", 8)),
    Photo_of_Finding_URL: normalizeDriveLh3Url(rawPhoto),
    Finding_Severity: unsanitizeText(getColValue(row, headerMap, "Finding_Severity", 10)),
    Corrective_Action: unsanitizeText(getColValue(row, headerMap, "Corrective_Action", 11)),
    Due_Date: dueVal,
    Status: statusVal,
    Close_Out_Evidence_URL: normalizeDriveLh3Url(rawCloseOut),
    Reported_By: unsanitizeText(getColValue(row, headerMap, "Reported_By", 15)),
    Assigned_To: unsanitizeText(getColValue(row, headerMap, "Assigned_To", 16)),
    Rating: Number(getColValue(row, headerMap, "Rating", 17) || 0),
    Updated_At_Ms: Number(getColValue(row, headerMap, "Updated_At_Ms", 18) || 0),
    Entry_Flag: unsanitizeText(getColValue(row, headerMap, "Entry_Flag", 19) || "ON_TIME"),
    Incident_Date: unsanitizeText(getColValue(row, headerMap, "Incident_Date", 20)),
    Late_Entry_Reason: unsanitizeText(getColValue(row, headerMap, "Late_Entry_Reason", 21)),
    Photo_SHA256: unsanitizeText(getColValue(row, headerMap, "Photo_SHA256", 22)),
    Record_Hash: unsanitizeText(getColValue(row, headerMap, "Record_Hash", 23)),
    isOverdue: computeIsOverdueServer(dueVal, statusVal)
  };
}

function readObservationsPage(ss, limit, offset) {
  var sheet = getOrCreateSheet(ss, SHEET_OBSERVATIONS, OBSERVATION_HEADERS);
  var lastRow = sheet.getLastRow();
  if (lastRow <= 1) {
    return { items: [], nextCursor: "", hasMore: false, etag: "obs_empty_0" };
  }
  var values = sheet.getDataRange().getValues();
  var headerMap = getHeaderMapFromRow(values[0]);

  var allItems = [];
  var maxUpdated = 0;
  for (var i = values.length - 1; i >= 1; i--) {
    var obj = buildObservationObjectFromRow(values[i], headerMap);
    if (!obj) continue;
    if (obj.Updated_At_Ms > maxUpdated) maxUpdated = obj.Updated_At_Ms;
    allItems.push(obj);
  }

  var safeOffset = Math.max(0, offset || 0);
  var slice = allItems.slice(safeOffset, safeOffset + (limit || 25));
  var nextIdx = safeOffset + slice.length;
  var hasMore = nextIdx < allItems.length;
  var etag = "obs_" + allItems.length + "_" + maxUpdated;

  return {
    items: slice,
    nextCursor: hasMore ? String(nextIdx) : "",
    hasMore: hasMore,
    etag: etag
  };
}

function findObservationById(ss, obsId) {
  if (!obsId) return null;
  var sheet = getOrCreateSheet(ss, SHEET_OBSERVATIONS, OBSERVATION_HEADERS);
  if (sheet.getLastRow() <= 1) return null;
  var values = sheet.getDataRange().getValues();
  var headerMap = getHeaderMapFromRow(values[0]);
  for (var i = values.length - 1; i >= 1; i--) {
    var rowId = unsanitizeText(getColValue(values[i], headerMap, "Observation_ID", 0)).trim();
    if (rowId === obsId) {
      return buildObservationObjectFromRow(values[i], headerMap);
    }
  }
  return null;
}

function newObservationReport(ss, data) {
  var sheet = getOrCreateSheet(ss, SHEET_OBSERVATIONS, OBSERVATION_HEADERS);
  var nowMs = new Date().getTime();
  var capturedAt = Number(data.capturedAt || nowMs);
  var tz = ss.getSpreadsheetTimeZone() || "Asia/Jakarta";
  var capDate = new Date(capturedAt);
  var timestampIso = Utilities.formatDate(capDate, tz, "yyyy-MM-dd HH:mm:ss");
  var dateStr = String(data.date || Utilities.formatDate(capDate, tz, "yyyy-MM-dd")).trim();
  var weekStr = "W" + Utilities.formatDate(capDate, tz, "ww");

  var obsId = String(data.observationId || ("OBS-" + capturedAt)).trim();

  // Idempotency check
  var existing = findObservationById(ss, obsId);
  if (existing) {
    return {
      status: "Success",
      version: "4.0",
      observationId: obsId,
      photoUrl: existing.Photo_of_Finding_URL,
      serverTime: nowMs
    };
  }

  var photoUrl = "";
  if (data.image || data.photoBase64) {
    photoUrl = saveEvidencePhotoToDrive(
      data.image || data.photoBase64,
      data.mimeType || "image/jpeg",
      obsId + "_finding.jpg",
      DRIVE_EOBS_FOLDER
    );
  }

  var findingType = String(data.findingType || "").trim();
  var isPositive = isPositiveFindingServer(findingType);
  var severity = isPositive ? "Positive" : (String(data.severity || "Major").trim() || "Major");
  var statusVal = isPositive ? "Closed" : "Open";
  var ratingVal = isPositive ? 5 : 0;

  appendRowByHeaders(sheet, OBSERVATION_HEADERS, {
    "Observation_ID": sanitizeSheetText(obsId),
    "Timestamp": timestampIso,
    "Date": dateStr,
    "Week": weekStr,
    "Location": sanitizeSheetText(String(data.location || "")),
    "General_Contractor": sanitizeSheetText(String(data.contractor || "")),
    "Type_of_Finding": sanitizeSheetText(findingType),
    "Type_of_Hazard": sanitizeSheetText(String(data.hazardType || "")),
    "Finding_Description": sanitizeSheetText(String(data.description || "")),
    "Photo_of_Finding_URL": photoUrl,
    "Finding_Severity": sanitizeSheetText(severity),
    "Corrective_Action": sanitizeSheetText(String(data.correctiveAction || "")),
    "Due_Date": sanitizeSheetText(String(data.dueDate || "")),
    "Status": statusVal,
    "Close_Out_Evidence_URL": "",
    "Reported_By": sanitizeSheetText(String(data.reporterName || "")),
    "Assigned_To": sanitizeSheetText(String(data.assignedTo || "")),
    "Rating": ratingVal,
    "Updated_At_Ms": nowMs,
    "Entry_Flag": sanitizeSheetText(String(data.entryFlag || "ON_TIME")),
    "Incident_Date": sanitizeSheetText(String(data.incidentDate || "")),
    "Late_Entry_Reason": sanitizeSheetText(String(data.lateEntryReason || "")),
    "Photo_SHA256": sanitizeSheetText(String(data.photoSha256 || "")),
    "Record_Hash": sanitizeSheetText(String(data.recordHash || ""))
  });

  appendAuditLedgerRow(ss, {
    sequenceIndex: 0,
    recordId: obsId,
    module: "EOBS",
    eventType: "OBSERVATION_CREATED",
    lsrRuleId: data.hazardType || "",
    category: findingType,
    status: statusVal,
    actorId: data.reporterName || "",
    capturedAt: capturedAt,
    gpsTime: data.gpsTime || 0,
    latitude: data.latitude || 0,
    longitude: data.longitude || 0,
    accuracyMeters: data.accuracyMeters || 0,
    photoSha256: data.photoSha256 || "NO_PHOTO",
    prevHash: data.prevHash || "",
    recordHash: data.recordHash || "",
    entryFlag: data.entryFlag || "ON_TIME",
    incidentDate: data.incidentDate || "",
    lateEntryReason: data.lateEntryReason || "",
    hmacSignature: data.hmacSignature || ""
  });

  return {
    status: "Success",
    version: "4.0",
    observationId: obsId,
    photoUrl: photoUrl,
    serverTime: nowMs
  };
}

function updateObservationReport(ss, data) {
  var sheet = getOrCreateSheet(ss, SHEET_OBSERVATIONS, OBSERVATION_HEADERS);
  var obsId = String(data.observationId || "").trim();
  if (obsId === "" || sheet.getLastRow() <= 1) {
    return { status: "Error", version: "4.0", message: "Observation_ID tidak ditemukan." };
  }

  var nowMs = new Date().getTime();
  var tz = ss.getSpreadsheetTimeZone() || "Asia/Jakarta";
  var nowIso = Utilities.formatDate(new Date(nowMs), tz, "yyyy-MM-dd HH:mm");

  var values = sheet.getDataRange().getValues();
  var headerMap = getHeaderMapFromRow(values[0]);

  for (var i = 1; i < values.length; i++) {
    var row = values[i];
    var rowId = unsanitizeText(getColValue(row, headerMap, "Observation_ID", 0)).trim();
    if (rowId === obsId) {
      var r = i + 1;
      var newStatus = String(data.status || "In Progress").trim();
      var updatedBy = String(data.updatedBy || "HSE User").trim();
      var noteInput = String(data.correctiveAction || "").trim();
      var existingAction = unsanitizeText(getColValue(row, headerMap, "Corrective_Action", 11)).trim();

      var finalAction = existingAction;
      if (noteInput !== "") {
        var storyEntry = "[UPDATE " + nowIso + " - " + updatedBy + " (" + newStatus + ")]: " + noteInput;
        finalAction = existingAction !== "" ? (existingAction + "\n\n" + storyEntry) : storyEntry;
      }

      var closeOutUrl = normalizeDriveLh3Url(unsanitizeText(getColValue(row, headerMap, "Close_Out_Evidence_URL", 14)));
      if (data.image || data.photoBase64) {
        var uploadedUrl = saveEvidencePhotoToDrive(
          data.image || data.photoBase64,
          data.mimeType || "image/jpeg",
          obsId + "_closeout_" + nowMs + ".jpg",
          DRIVE_EOBS_FOLDER
        );
        if (uploadedUrl !== "") closeOutUrl = uploadedUrl;
      }

      setCellByHeader(sheet, headerMap, r, "Status", newStatus);
      setCellByHeader(sheet, headerMap, r, "Corrective_Action", sanitizeSheetText(finalAction));
      if (closeOutUrl !== "") {
        setCellByHeader(sheet, headerMap, r, "Close_Out_Evidence_URL", closeOutUrl);
      }
      if (data.rating !== undefined && Number(data.rating) > 0) {
        setCellByHeader(sheet, headerMap, r, "Rating", Number(data.rating));
      }
      setCellByHeader(sheet, headerMap, r, "Updated_At_Ms", nowMs);

      appendAuditLedgerRow(ss, {
        sequenceIndex: 0,
        recordId: obsId,
        module: "EOBS",
        eventType: "STATUS_UPDATED",
        lsrRuleId: unsanitizeText(getColValue(row, headerMap, "Type_of_Hazard", 7)),
        category: unsanitizeText(getColValue(row, headerMap, "Type_of_Finding", 6)),
        status: newStatus,
        actorId: updatedBy,
        capturedAt: data.capturedAt || nowMs,
        gpsTime: data.gpsTime || 0,
        latitude: data.latitude || 0,
        longitude: data.longitude || 0,
        accuracyMeters: data.accuracyMeters || 0,
        photoSha256: data.photoSha256 || "NO_PHOTO",
        prevHash: data.prevHash || "",
        recordHash: data.recordHash || "",
        entryFlag: "ON_TIME",
        hmacSignature: data.hmacSignature || ""
      });

      return {
        status: "Success",
        version: "4.0",
        observationId: obsId,
        closeOutEvidenceUrl: closeOutUrl,
        correctiveAction: finalAction,
        serverTime: nowMs
      };
    }
  }

  return { status: "Error", version: "4.0", message: "Observation_ID tidak ditemukan: " + obsId };
}

function editObservationReport(ss, data) {
  var sheet = getOrCreateSheet(ss, SHEET_OBSERVATIONS, OBSERVATION_HEADERS);
  var obsId = String(data.observationId || "").trim();
  if (obsId === "" || sheet.getLastRow() <= 1) {
    return { status: "Error", version: "4.0", message: "Observation_ID tidak ditemukan." };
  }
  var nowMs = new Date().getTime();
  var values = sheet.getDataRange().getValues();
  var headerMap = getHeaderMapFromRow(values[0]);

  for (var i = 1; i < values.length; i++) {
    var row = values[i];
    var rowId = unsanitizeText(getColValue(row, headerMap, "Observation_ID", 0)).trim();
    if (rowId === obsId) {
      var r = i + 1;
      if (data.location) setCellByHeader(sheet, headerMap, r, "Location", sanitizeSheetText(String(data.location)));
      if (data.contractor) setCellByHeader(sheet, headerMap, r, "General_Contractor", sanitizeSheetText(String(data.contractor)));
      if (data.findingType) setCellByHeader(sheet, headerMap, r, "Type_of_Finding", sanitizeSheetText(String(data.findingType)));
      if (data.hazardType) setCellByHeader(sheet, headerMap, r, "Type_of_Hazard", sanitizeSheetText(String(data.hazardType)));
      if (data.description) setCellByHeader(sheet, headerMap, r, "Finding_Description", sanitizeSheetText(String(data.description)));
      if (data.severity) setCellByHeader(sheet, headerMap, r, "Finding_Severity", sanitizeSheetText(String(data.severity)));
      if (data.dueDate !== undefined) setCellByHeader(sheet, headerMap, r, "Due_Date", sanitizeSheetText(String(data.dueDate)));
      if (data.assignedTo !== undefined) setCellByHeader(sheet, headerMap, r, "Assigned_To", sanitizeSheetText(String(data.assignedTo)));
      setCellByHeader(sheet, headerMap, r, "Updated_At_Ms", nowMs);

      appendAuditLedgerRow(ss, {
        sequenceIndex: 0,
        recordId: obsId,
        module: "EOBS",
        eventType: "OBSERVATION_EDITED",
        lsrRuleId: data.hazardType || "",
        category: data.findingType || "",
        status: unsanitizeText(getColValue(row, headerMap, "Status", 13)),
        actorId: data.updatedBy || "HSE User",
        capturedAt: nowMs,
        gpsTime: 0,
        latitude: 0,
        longitude: 0,
        accuracyMeters: 0,
        photoSha256: "NO_PHOTO",
        prevHash: data.prevHash || "",
        recordHash: data.recordHash || "",
        entryFlag: "ON_TIME"
      });

      return { status: "Success", version: "4.0", observationId: obsId, serverTime: nowMs };
    }
  }
  return { status: "Error", version: "4.0", message: "Observation_ID tidak ditemukan: " + obsId };
}

// ============================================================================
// USER SHEET MANAGEMENT ("user": name, email, role, company, password)
// ============================================================================

function getUsersSheet(ss, createIfMissing) {
  var sheet = ss.getSheetByName(SHEET_USERS);
  if (!sheet) {
    var allSheets = ss.getSheets();
    for (var i = 0; i < allSheets.length; i++) {
      var sName = allSheets[i].getName().trim().toLowerCase();
      if (sName === "user" || sName === "users") {
        sheet = allSheets[i];
        break;
      }
    }
  }
  if (!sheet && createIfMissing) {
    sheet = getOrCreateSheet(ss, SHEET_USERS, USER_HEADERS);
  }
  return sheet;
}

function readUsersFromSheet(ss, limit) {
  var sheet = getUsersSheet(ss, false);
  if (!sheet || sheet.getLastRow() <= 1) return [];

  var values = sheet.getDataRange().getValues();
  var headerMap = getHeaderMapFromRow(values[0]);
  var results = [];
  var maxRows = limit || 200;

  for (var i = 1; i < values.length && results.length < maxRows; i++) {
    var row = values[i];
    var email = unsanitizeText(getColValue(row, headerMap, "email", 1)).trim();
    var name = unsanitizeText(getColValue(row, headerMap, "name", 0)).trim();
    if (email === "" && name === "") continue;

    var role = unsanitizeText(getColValue(row, headerMap, "role", 2)).trim();
    var company = unsanitizeText(getColValue(row, headerMap, "company", 3)).trim();
    var uid = unsanitizeText(getColValue(row, headerMap, "uid", 5)).trim();
    var updatedAt = String(getColValue(row, headerMap, "updated_at", 7) || "");
    var photoUrl = normalizeDriveLh3Url(unsanitizeText(getColValue(row, headerMap, "photo_url", 8)).trim());

    // Password sengaja TIDAK pernah dikembalikan di doGet demi keamanan
    results.push({
      name: name || email.split("@")[0],
      email: email,
      role: role || "HSE Officer",
      company: company || "HSSE Operations",
      uid: uid,
      updatedAt: updatedAt,
      photoUrl: photoUrl
    });
  }
  return results;
}

function loginEObsInSheet(ss, data) {
  var sheet = getUsersSheet(ss, true);
  seedStarterUsersIfEmpty(ss, sheet);

  var usernameInput = String(data.username || data.email || "").trim().toLowerCase();
  var codeInput = String(data.code || data.password || "");
  if (usernameInput === "" || codeInput === "") {
    return { status: "Error", version: "4.0", message: "Username/email dan kode akses wajib diisi." };
  }

  var lastRow = sheet.getLastRow();
  var values = sheet.getDataRange().getValues();
  var headerMap = getHeaderMapFromRow(values[0]);
  var matchedUser = null;

  for (var i = 1; i < values.length; i++) {
    var row = values[i];
    var rowName = unsanitizeText(getColValue(row, headerMap, "name", 0)).trim();
    var rowEmail = unsanitizeText(getColValue(row, headerMap, "email", 1)).trim().toLowerCase();
    var rowRole = unsanitizeText(getColValue(row, headerMap, "role", 2)).trim() || "HSE Officer";
    var rowCompany = unsanitizeText(getColValue(row, headerMap, "company", 3)).trim() || "HSSE Tech Operations";
    var rowPhotoUrl = normalizeDriveLh3Url(unsanitizeText(getColValue(row, headerMap, "photo_url", 8)).trim());
    var storedPassword = getColValue(row, headerMap, "password", 4);

    if (rowEmail === usernameInput || rowName.toLowerCase() === usernameInput) {
      if (!verifyPasswordServer(codeInput, storedPassword)) {
        return { status: "Error", version: "4.0", message: "Kode akses / kata sandi salah." };
      }
      var roleLower = rowRole.toLowerCase();
      matchedUser = {
        name: rowName || rowEmail.split("@")[0],
        jabatan: rowRole,
        company: rowCompany,
        photoUrl: rowPhotoUrl,
        isAdmin: roleLower.indexOf("admin") !== -1 || roleLower.indexOf("lead") !== -1 || roleLower.indexOf("manager") !== -1
      };
      break;
    }
  }

  if (!matchedUser) {
    return { status: "Error", version: "4.0", message: "User tidak ditemukan di sheet 'user'." };
  }

  var allUsersRaw = readUsersFromSheet(ss, 200);
  var eobsUserList = [];
  for (var j = 0; j < allUsersRaw.length; j++) {
    var u = allUsersRaw[j];
    var rLower = String(u.role || "").toLowerCase();
    eobsUserList.push({
      name: u.name,
      jabatan: u.role,
      company: u.company,
      isAdmin: rLower.indexOf("admin") !== -1 || rLower.indexOf("lead") !== -1 || rLower.indexOf("manager") !== -1
    });
  }

  return {
    status: "Success",
    version: "4.0",
    token: "gas_" + new Date().getTime(),
    client_id: "own_gas",
    user: matchedUser,
    userList: eobsUserList,
    settings: readMasterSettings(ss),
    serverTime: new Date().getTime()
  };
}

function registerUserInSheet(ss, data) {
  var sheet = getUsersSheet(ss, true);
  var email = String(data.email || "").trim().toLowerCase();
  var password = String(data.password || "");
  var name = String(data.name || data.displayName || "").trim();
  var role = String(data.role || "Lead HSE Inspector").trim();
  var company = String(data.company || "HSSE Tech Operations").trim();
  var uid = String(data.uid || ("gas_" + new Date().getTime())).trim();

  if (email === "" || password === "") {
    return {
      status: "error",
      version: "4.0",
      code: "INVALID_INPUT",
      message: "Email dan kata sandi wajib diisi."
    };
  }

  var lastRow = sheet.getLastRow();
  var headerMap = getHeaderMapFromRow(sheet.getRange(1, 1, 1, sheet.getLastColumn()).getValues()[0]);

  if (lastRow > 1) {
    var values = sheet.getRange(2, 1, lastRow - 1, sheet.getLastColumn()).getValues();
    for (var i = 0; i < values.length; i++) {
      var rowEmail = unsanitizeText(getColValue(values[i], headerMap, "email", 1)).trim().toLowerCase();
      if (rowEmail === email) {
        return {
          status: "error",
          version: "4.0",
          code: "EMAIL_EXISTS",
          message: "Email ini sudah terdaftar di sheet 'user'. Silakan masuk."
        };
      }
    }
  }

  var tz = ss.getSpreadsheetTimeZone() || "Asia/Jakarta";
  var nowIso = Utilities.formatDate(new Date(), tz, "yyyy-MM-dd HH:mm:ss");
  var finalName = name || email.split("@")[0];

  appendRowByHeaders(sheet, USER_HEADERS, {
    "name": sanitizeSheetText(finalName),
    "email": sanitizeSheetText(email),
    "role": sanitizeSheetText(role),
    "company": sanitizeSheetText(company),
    "password": sanitizeSheetText(hashPasswordServer(password)),
    "uid": sanitizeSheetText(uid),
    "created_at": nowIso,
    "updated_at": nowIso
  });

  return {
    status: "success",
    version: "4.0",
    action: "register_user",
    user: {
      name: finalName,
      email: email,
      role: role,
      company: company,
      uid: uid
    },
    serverTime: new Date().getTime()
  };
}

function loginUserInSheet(ss, data) {
  var sheet = getUsersSheet(ss, true);
  seedStarterUsersIfEmpty(ss, sheet);

  var email = String(data.email || "").trim().toLowerCase();
  var password = String(data.password || "");

  if (email === "" || password === "") {
    return {
      status: "error",
      version: "4.0",
      code: "INVALID_INPUT",
      message: "Email dan kata sandi wajib diisi."
    };
  }

  var lastRow = sheet.getLastRow();
  if (lastRow <= 1) {
    return {
      status: "error",
      version: "4.0",
      code: "USER_NOT_FOUND",
      message: "Belum ada akun di sheet 'user'."
    };
  }

  var headerMap = getHeaderMapFromRow(sheet.getRange(1, 1, 1, sheet.getLastColumn()).getValues()[0]);
  var values = sheet.getRange(2, 1, lastRow - 1, sheet.getLastColumn()).getValues();

  for (var i = 0; i < values.length; i++) {
    var row = values[i];
    var rowEmail = unsanitizeText(getColValue(row, headerMap, "email", 1)).trim().toLowerCase();
    if (rowEmail === email) {
      var storedPassword = getColValue(row, headerMap, "password", 4);
      if (!verifyPasswordServer(password, storedPassword)) {
        return {
          status: "error",
          version: "4.0",
          code: "INVALID_PASSWORD",
          message: "Kata sandi salah. Periksa kembali password Anda di sheet 'user'."
        };
      }

      var r = i + 2;
      var tz = ss.getSpreadsheetTimeZone() || "Asia/Jakarta";
      var nowIso = Utilities.formatDate(new Date(), tz, "yyyy-MM-dd HH:mm:ss");
      var existingUid = unsanitizeText(getColValue(row, headerMap, "uid", 5)).trim();
      var uidToUse = existingUid || String(data.uid || ("gas_" + new Date().getTime()));

      setCellByHeader(sheet, headerMap, r, "updated_at", nowIso);
      if (!existingUid && uidToUse !== "") {
        setCellByHeader(sheet, headerMap, r, "uid", sanitizeSheetText(uidToUse));
      }

      return {
        status: "success",
        version: "4.0",
        action: "login_user",
        user: {
          name: unsanitizeText(getColValue(row, headerMap, "name", 0)).trim() || email.split("@")[0],
          email: rowEmail,
          role: unsanitizeText(getColValue(row, headerMap, "role", 2)).trim() || "HSE Officer",
          company: unsanitizeText(getColValue(row, headerMap, "company", 3)).trim() || "HSSE Operations",
          uid: uidToUse,
          photoUrl: normalizeDriveLh3Url(unsanitizeText(getColValue(row, headerMap, "photo_url", 8)).trim())
        },
        serverTime: new Date().getTime()
      };
    }
  }

  return {
    status: "error",
    version: "4.0",
    code: "USER_NOT_FOUND",
    message: "Email belum terdaftar di sheet 'user'."
  };
}

function upsertUserInSheet(ss, data) {
  var sheet = getUsersSheet(ss, true);
  ensureHeadersPresent(sheet, USER_HEADERS);
  var email = String(data.email || "").trim().toLowerCase();
  if (email === "") return null;

  var name = String(data.name || data.displayName || email.split("@")[0]).trim();
  var role = String(data.role || "HSE Officer").trim();
  var company = String(data.company || "HSSE Operations").trim();
  var uid = String(data.uid || "").trim();
  var rawPassword = String(data.password || "");
  var photoUrl = normalizeDriveLh3Url(String(data.photoUrl || "").trim());
  if (data.image || data.photoBase64) {
    var safeUserKey = email.replace(new RegExp("[^A-Za-z0-9_-]", "g"), "_");
    var uploadedProfile = saveEvidencePhotoToDrive(
      data.image || data.photoBase64,
      data.mimeType || "image/jpeg",
      "profile_" + safeUserKey + "_" + new Date().getTime() + ".jpg",
      DRIVE_PROFILE_FOLDER
    );
    if (uploadedProfile !== "") {
      photoUrl = uploadedProfile;
    }
  }

  var tz = ss.getSpreadsheetTimeZone() || "Asia/Jakarta";
  var nowIso = Utilities.formatDate(new Date(), tz, "yyyy-MM-dd HH:mm:ss");
  var lastRow = sheet.getLastRow();
  var headerMap = getHeaderMapFromRow(sheet.getRange(1, 1, 1, sheet.getLastColumn()).getValues()[0]);

  if (lastRow > 1) {
    var values = sheet.getRange(2, 1, lastRow - 1, sheet.getLastColumn()).getValues();
    for (var i = 0; i < values.length; i++) {
      var rowEmail = unsanitizeText(getColValue(values[i], headerMap, "email", 1)).trim().toLowerCase();
      if (rowEmail === email) {
        var r = i + 2;
        if (name !== "") setCellByHeader(sheet, headerMap, r, "name", sanitizeSheetText(name));
        if (role !== "") setCellByHeader(sheet, headerMap, r, "role", sanitizeSheetText(role));
        if (company !== "") setCellByHeader(sheet, headerMap, r, "company", sanitizeSheetText(company));
        if (uid !== "") setCellByHeader(sheet, headerMap, r, "uid", sanitizeSheetText(uid));
        if (photoUrl !== "") setCellByHeader(sheet, headerMap, r, "photo_url", photoUrl);
        setCellByHeader(sheet, headerMap, r, "updated_at", nowIso);
        var finalPhoto = photoUrl || normalizeDriveLh3Url(unsanitizeText(getColValue(values[i], headerMap, "photo_url", 8)).trim());
        return { name: name, email: email, role: role, company: company, uid: uid, photoUrl: finalPhoto };
      }
    }
  }

  var finalUid = uid || ("gas_" + new Date().getTime());
  appendRowByHeaders(sheet, USER_HEADERS, {
    "name": sanitizeSheetText(name),
    "email": sanitizeSheetText(email),
    "role": sanitizeSheetText(role),
    "company": sanitizeSheetText(company),
    "password": rawPassword !== "" ? sanitizeSheetText(hashPasswordServer(rawPassword)) : "",
    "uid": sanitizeSheetText(finalUid),
    "created_at": nowIso,
    "updated_at": nowIso,
    "photo_url": photoUrl
  });

  return { name: name, email: email, role: role, company: company, uid: finalUid, photoUrl: photoUrl };
}

function deleteUserInSheet(ss, data) {
  var sheet = getUsersSheet(ss, true);
  var email = String(data.email || "").trim().toLowerCase();
  var uid = String(data.uid || "").trim();
  if (email === "" && uid === "") {
    return { status: "error", version: "4.0", message: "Email or UID required." };
  }
  var tz = ss.getSpreadsheetTimeZone() || "Asia/Jakarta";
  var nowIso = Utilities.formatDate(new Date(), tz, "yyyy-MM-dd HH:mm:ss");
  var lastRow = sheet.getLastRow();
  if (lastRow > 1) {
    var headerMap = getHeaderMapFromRow(sheet.getRange(1, 1, 1, sheet.getLastColumn()).getValues()[0]);
    var values = sheet.getRange(2, 1, lastRow - 1, sheet.getLastColumn()).getValues();
    for (var i = 0; i < values.length; i++) {
      var rowEmail = unsanitizeText(getColValue(values[i], headerMap, "email", 1)).trim().toLowerCase();
      var rowUid = unsanitizeText(getColValue(values[i], headerMap, "uid", 5)).trim();
      if ((email !== "" && rowEmail === email) || (uid !== "" && rowUid === uid)) {
        var r = i + 2;
        var tag = uid !== "" ? uid.substring(0, 8) : ("row_" + r);
        setCellByHeader(sheet, headerMap, r, "name", sanitizeSheetText("Deleted Account"));
        setCellByHeader(sheet, headerMap, r, "email", sanitizeSheetText("deleted_" + tag + "@deleted.local"));
        setCellByHeader(sheet, headerMap, r, "role", sanitizeSheetText(""));
        setCellByHeader(sheet, headerMap, r, "company", sanitizeSheetText(""));
        if (headerMap["password"] !== undefined && headerMap["password"] >= 0) {
          sheet.getRange(r, headerMap["password"] + 1).clearContent();
        }
        setCellByHeader(sheet, headerMap, r, "updated_at", nowIso);
        return { status: "success", version: "4.0", action: "delete_user", scrubbed: true };
      }
    }
  }
  return { status: "success", version: "4.0", action: "delete_user", scrubbed: false };
}

function hashPasswordServer(plain) {
  var s = String(plain || "");
  if (s.indexOf("sha256:") === 0) return s;
  var digest = Utilities.computeDigest(Utilities.DigestAlgorithm.SHA_256, s, Utilities.Charset.UTF_8);
  var hex = "";
  for (var i = 0; i < digest.length; i++) {
    var byteVal = digest[i];
    if (byteVal < 0) byteVal += 256;
    var h = byteVal.toString(16);
    if (h.length === 1) h = "0" + h;
    hex += h;
  }
  return "sha256:" + hex;
}

function verifyPasswordServer(inputPass, storedPass) {
  var input = String(inputPass || "");
  var stored = unsanitizeText(storedPass);
  if (stored === "" || input === "") return false;
  if (stored.indexOf("sha256:") === 0) {
    return hashPasswordServer(input) === stored;
  }
  return input === stored;
}

// ============================================================================
// LSR INSPECTIONS & FINDINGS READ/WRITE
// ============================================================================

function readInspectionsFromSheet(ss, limit, since) {
  var sheet = ss.getSheetByName(SHEET_INSPECTIONS);
  var isLegacy = false;
  if (!sheet || sheet.getLastRow() <= 1) {
    var legacy = ss.getSheetByName(SHEET_INSPECTIONS_LEGACY);
    if (legacy && legacy.getLastRow() > 1) {
      sheet = legacy;
      isLegacy = true;
    }
  }
  if (!sheet || sheet.getLastRow() <= 1) return [];

  var values = sheet.getDataRange().getValues();
  var headerMap = getHeaderMapFromRow(values[0]);
  var results = [];

  for (var i = values.length - 1; i >= 1 && results.length < limit; i--) {
    var row = values[i];
    if (isLegacy) {
      var tsLegacy = Number(row[1] || 0);
      if (since > 0 && tsLegacy <= since) continue;
      results.push({
        inspectionId: String(tsLegacy),
        timestamp: tsLegacy,
        dateFormatted: String(row[0] || ""),
        inspectorName: unsanitizeText(row[2]),
        company: "",
        area: unsanitizeText(row[3]),
        score: parseInt(String(row[4] || "0").replace("%", ""), 10) || 0,
        lsrCategories: "",
        answersJson: String(row[5] || "[]")
      });
    } else {
      var ts = Number(getColValue(row, headerMap, "Timestamp (ms)", 1) || 0);
      if (since > 0 && ts <= since) continue;
      var rawScore = String(getColValue(row, headerMap, "Compliance Score (%)", 6) || "0").replace("%", "");
      results.push({
        inspectionId: unsanitizeText(getColValue(row, headerMap, "Inspection ID", 2) || ts),
        timestamp: ts,
        dateFormatted: String(getColValue(row, headerMap, "Timestamp (ISO)", 0) || ""),
        inspectorName: unsanitizeText(getColValue(row, headerMap, "Inspector Name", 3)),
        company: unsanitizeText(getColValue(row, headerMap, "Company", 4)),
        area: unsanitizeText(getColValue(row, headerMap, "Area / Location", 5)),
        score: parseInt(rawScore, 10) || 0,
        lsrCategories: unsanitizeText(getColValue(row, headerMap, "LSR Categories", 7)),
        answersJson: String(getColValue(row, headerMap, "Raw Answers JSON", 12) || "[]")
      });
    }
  }
  return results;
}

function readFindingsFromSheet(ss, limit, since) {
  var sheet = ss.getSheetByName(SHEET_FINDINGS);
  if (!sheet || sheet.getLastRow() <= 1) return [];

  var values = sheet.getDataRange().getValues();
  var headerMap = getHeaderMapFromRow(values[0]);
  var results = [];

  for (var i = values.length - 1; i >= 1 && results.length < limit; i--) {
    var row = values[i];
    var ts = Number(getColValue(row, headerMap, "Timestamp (ms)", 1) || 0);
    var updatedAt = Number(getColValue(row, headerMap, "Updated At (ms)", 18) || ts);
    if (since > 0 && updatedAt <= since) continue;

    var rawPhotoUrl = unsanitizeText(getColValue(row, headerMap, "Evidence Photo URL", 19));

    results.push({
      timestamp: ts,
      dateFormatted: String(getColValue(row, headerMap, "Timestamp (ISO)", 0) || ""),
      findingKey: unsanitizeText(getColValue(row, headerMap, "Finding Key", 2)),
      inspectionId: unsanitizeText(getColValue(row, headerMap, "Inspection ID", 3)),
      inspectorName: unsanitizeText(getColValue(row, headerMap, "Inspector Name", 4)),
      company: unsanitizeText(getColValue(row, headerMap, "Company", 5)),
      area: unsanitizeText(getColValue(row, headerMap, "Area / Location", 6)),
      ruleId: unsanitizeText(getColValue(row, headerMap, "Rule ID", 7)),
      category: unsanitizeText(getColValue(row, headerMap, "Category", 8)),
      itemText: unsanitizeText(getColValue(row, headerMap, "Violation Question", 9)),
      standardRef: unsanitizeText(getColValue(row, headerMap, "Standard Reference", 10)),
      isCritical: String(getColValue(row, headerMap, "Severity", 11) || "").indexOf("CRITICAL") !== -1,
      picName: unsanitizeText(getColValue(row, headerMap, "PIC Name", 12)),
      picEmail: unsanitizeText(getColValue(row, headerMap, "PIC Email", 13)),
      notes: unsanitizeText(getColValue(row, headerMap, "Observation Notes", 14)),
      correctiveAction: unsanitizeText(getColValue(row, headerMap, "Corrective Action", 15)),
      status: normalizeStatusServer(getColValue(row, headerMap, "Status", 16) || "OPEN"),
      rating: Number(getColValue(row, headerMap, "Rating", 17) || 0),
      updatedAt: updatedAt,
      evidencePhotoUrl: normalizeDriveLh3Url(rawPhotoUrl)
    });
  }
  return results;
}

function upsertFindingRow(ss, payload, existingSheet) {
  var sheet = existingSheet || getOrCreateSheet(ss, SHEET_FINDINGS, FINDINGS_HEADERS);
  ensureHeadersPresent(sheet, FINDINGS_HEADERS);

  var ts = Number(payload.timestamp || new Date().getTime());
  var now = new Date().getTime();
  var tz = ss.getSpreadsheetTimeZone() || "Asia/Jakarta";
  var formattedIso = Utilities.formatDate(new Date(ts), tz, "yyyy-MM-dd HH:mm:ss");
  var key = (payload.findingKey || (ts + "_" + (payload.ruleId || "") + "_" + (payload.area || ""))).toString();
  var normalizedPhotoUrl = normalizeDriveLh3Url(payload.evidencePhotoUrl || "");

  var lastRow = sheet.getLastRow();
  var headerMap = getHeaderMapFromRow(sheet.getRange(1, 1, 1, sheet.getLastColumn()).getValues()[0]);

  if (lastRow > 1) {
    var values = sheet.getRange(2, 1, lastRow - 1, sheet.getLastColumn()).getValues();
    for (var i = 0; i < values.length; i++) {
      var row = values[i];
      var rowKey = unsanitizeText(getColValue(row, headerMap, "Finding Key", 2));
      var rowTs = Number(getColValue(row, headerMap, "Timestamp (ms)", 1) || 0);
      var rowRule = unsanitizeText(getColValue(row, headerMap, "Rule ID", 7));
      var rowArea = unsanitizeText(getColValue(row, headerMap, "Area / Location", 6));

      if ((key !== "" && rowKey === key) || (rowTs === ts && rowRule === String(payload.ruleId || "") && rowArea === String(payload.area || ""))) {
        var r = i + 2;
        if (payload.picName !== undefined && payload.picName !== "") setCellByHeader(sheet, headerMap, r, "PIC Name", sanitizeSheetText(payload.picName));
        if (payload.picEmail !== undefined && payload.picEmail !== "") setCellByHeader(sheet, headerMap, r, "PIC Email", sanitizeSheetText(payload.picEmail));
        if (payload.correctiveAction !== undefined && payload.correctiveAction !== "") setCellByHeader(sheet, headerMap, r, "Corrective Action", sanitizeSheetText(payload.correctiveAction));
        if (payload.status !== undefined && payload.status !== "") setCellByHeader(sheet, headerMap, r, "Status", normalizeStatusServer(payload.status));
        if (payload.rating !== undefined && Number(payload.rating) > 0) setCellByHeader(sheet, headerMap, r, "Rating", Number(payload.rating));
        if (normalizedPhotoUrl !== "") setCellByHeader(sheet, headerMap, r, "Evidence Photo URL", normalizedPhotoUrl);
        setCellByHeader(sheet, headerMap, r, "Updated At (ms)", now);
        return true;
      }
    }
  }

  appendRowByHeaders(sheet, FINDINGS_HEADERS, {
    "Timestamp (ISO)": formattedIso,
    "Timestamp (ms)": ts,
    "Finding Key": sanitizeSheetText(key),
    "Inspection ID": sanitizeSheetText((payload.inspectionId || "-").toString()),
    "Inspector Name": sanitizeSheetText((payload.inspectorName || "-").toString()),
    "Company": sanitizeSheetText((payload.company || "-").toString()),
    "Area / Location": sanitizeSheetText((payload.area || "-").toString()),
    "Rule ID": sanitizeSheetText((payload.ruleId || "-").toString()),
    "Category": sanitizeSheetText((payload.category || "-").toString()),
    "Violation Question": sanitizeSheetText((payload.itemText || "-").toString()),
    "Standard Reference": sanitizeSheetText((payload.standardRef || "IOGP LSR").toString()),
    "Severity": payload.isCritical ? "CRITICAL (Fatal Risk)" : "Standard",
    "PIC Name": sanitizeSheetText((payload.picName || "Unassigned").toString()),
    "PIC Email": sanitizeSheetText((payload.picEmail || "").toString()),
    "Observation Notes": sanitizeSheetText((payload.notes || "-").toString()),
    "Corrective Action": sanitizeSheetText((payload.correctiveAction || "-").toString()),
    "Status": normalizeStatusServer(payload.status || "OPEN"),
    "Rating": Number(payload.rating || 0),
    "Updated At (ms)": now,
    "Evidence Photo URL": normalizedPhotoUrl
  });
  return true;
}

function hasInspectionSignature(sheet, ts, inspectorName, area) {
  var lastRow = sheet.getLastRow();
  if (lastRow <= 1) return false;
  var values = sheet.getDataRange().getValues();
  var headerMap = getHeaderMapFromRow(values[0]);
  for (var i = values.length - 1; i >= 1; i--) {
    var row = values[i];
    var rowTs = Number(getColValue(row, headerMap, "Timestamp (ms)", 1) || 0);
    var rowInsp = unsanitizeText(getColValue(row, headerMap, "Inspector Name", 3));
    var rowArea = unsanitizeText(getColValue(row, headerMap, "Area / Location", 5));
    if (rowTs === ts && isSamePersonServer(rowInsp, inspectorName) && rowArea === area) {
      return true;
    }
  }
  return false;
}

function ensureHeadersPresent(sheet, requiredHeaders) {
  if (!sheet) return;
  var lastCol = sheet.getLastColumn();
  if (lastCol <= 0) return;
  var currentHeaders = sheet.getRange(1, 1, 1, lastCol).getValues()[0];
  var existingMap = getHeaderMapFromRow(currentHeaders);
  for (var i = 0; i < requiredHeaders.length; i++) {
    var h = requiredHeaders[i];
    if (existingMap[h.toLowerCase()] === undefined) {
      lastCol++;
      var cell = sheet.getRange(1, lastCol);
      cell.setValue(h);
      cell.setBackground("#059669");
      cell.setFontColor("#FFFFFF");
      cell.setFontWeight("bold");
      cell.setHorizontalAlignment("center");
    }
  }
}

function getHeaderMapFromRow(headerRow) {
  var map = {};
  if (!headerRow) return map;
  for (var c = 0; c < headerRow.length; c++) {
    var name = String(headerRow[c] || "").trim();
    if (name !== "") {
      map[name] = c;
      map[name.toLowerCase()] = c;
    }
  }
  return map;
}

function getColValue(row, headerMap, colName, fallbackIdx) {
  var lower = colName.toLowerCase();
  var idx = headerMap[colName] !== undefined
    ? headerMap[colName]
    : (headerMap[lower] !== undefined ? headerMap[lower] : fallbackIdx);
  return (idx >= 0 && idx < row.length) ? row[idx] : "";
}

function setCellByHeader(sheet, headerMap, rowIndex, colName, value) {
  var lower = colName.toLowerCase();
  var idx = headerMap[colName] !== undefined ? headerMap[colName] : headerMap[lower];
  if (idx !== undefined && idx >= 0) {
    sheet.getRange(rowIndex, idx + 1).setValue(value);
  }
}

function appendRowByHeaders(sheet, defaultHeaders, obj) {
  var lastCol = sheet.getLastColumn();
  var headers = lastCol > 0 ? sheet.getRange(1, 1, 1, lastCol).getValues()[0] : defaultHeaders;
  var lowerObj = {};
  for (var k in obj) {
    if (obj.hasOwnProperty(k)) lowerObj[k.toLowerCase()] = obj[k];
  }
  var row = [];
  for (var i = 0; i < headers.length; i++) {
    var h = String(headers[i] || "").trim();
    var hLower = h.toLowerCase();
    if (obj[h] !== undefined) {
      row.push(obj[h]);
    } else if (lowerObj[hLower] !== undefined) {
      row.push(lowerObj[hLower]);
    } else {
      row.push("");
    }
  }
  sheet.appendRow(row);
}

function sanitizeSheetText(val) {
  if (val === null || val === undefined) return "";
  var s = String(val);
  if (s === "-" || s === "") return s;
  var first = s.charAt(0);
  if (first === "=" || first === "+" || first === "-" || first === "@") {
    return "'" + s;
  }
  return s;
}

function unsanitizeText(val) {
  if (val === null || val === undefined) return "";
  var s = String(val);
  if (s.length > 1 && s.charAt(0) === "'") {
    var second = s.charAt(1);
    if (second === "=" || second === "+" || second === "-" || second === "@") {
      return s.substring(1);
    }
  }
  return s;
}

function normalizeStatusServer(raw) {
  var s = String(raw || "OPEN").trim().toUpperCase();
  if (s === "PENDING" || s === "IN_REVIEW") return "ACTION_SUBMITTED";
  if (s === "OPEN" || s === "ACTION_SUBMITTED" || s === "CLOSED" || s === "REOPENED") return s;
  return "OPEN";
}

function isSamePersonServer(a, b) {
  var norm = function(str) {
    return String(str || "").split("(")[0].trim().toLowerCase().replace(new RegExp("\\s+", "g"), " ");
  };
  var na = norm(a);
  var nb = norm(b);
  return na !== "" && na === nb;
}

function getOrCreateSheet(spreadsheet, sheetName, headers) {
  var sheet = spreadsheet.getSheetByName(sheetName);
  if (!sheet) {
    sheet = spreadsheet.insertSheet(sheetName);
    sheet.appendRow(headers);
    var headerRange = sheet.getRange(1, 1, 1, headers.length);
    headerRange.setBackground("#059669");
    headerRange.setFontColor("#FFFFFF");
    headerRange.setFontWeight("bold");
    headerRange.setHorizontalAlignment("center");
    sheet.setFrozenRows(1);
  }
  return sheet;
}

function getConfiguredAppToken() {
  try {
    return String(PropertiesService.getScriptProperties().getProperty("APP_API_TOKEN") || "").trim();
  } catch (e) {
    return "";
  }
}

function validateRequestToken(tokenCandidate) {
  var expected = getConfiguredAppToken();
  if (expected === "") return true;
  return String(tokenCandidate || "").trim() === expected;
}

function appendAuditLedgerRow(ss, data) {
  var sheet = getOrCreateSheet(ss, SHEET_AUDIT_LEDGER, AUDIT_LEDGER_HEADERS);
  var serverReceivedAt = new Date().getTime();
  var recordHash = String(data.recordHash || "");
  appendRowByHeaders(sheet, AUDIT_LEDGER_HEADERS, {
    "sequence_index": Number(data.sequenceIndex || 0),
    "record_id": sanitizeSheetText(String(data.recordId || "")),
    "module": sanitizeSheetText(String(data.module || "LSR")),
    "event_type": sanitizeSheetText(String(data.eventType || "EVENT")),
    "lsr_rule_id": sanitizeSheetText(String(data.lsrRuleId || "")),
    "category": sanitizeSheetText(String(data.category || "")),
    "status": sanitizeSheetText(String(data.status || "")),
    "actor_id": sanitizeSheetText(String(data.actorId || "")),
    "captured_at": Number(data.capturedAt || 0),
    "gps_time": Number(data.gpsTime || 0),
    "server_received_at": serverReceivedAt,
    "latitude": Number(data.latitude || 0),
    "longitude": Number(data.longitude || 0),
    "accuracy_meters": Number(data.accuracyMeters || 0),
    "photo_sha256": sanitizeSheetText(String(data.photoSha256 || "NO_PHOTO")),
    "prev_hash": sanitizeSheetText(String(data.prevHash || "")),
    "record_hash": sanitizeSheetText(recordHash),
    "entry_flag": sanitizeSheetText(String(data.entryFlag || "ON_TIME")),
    "incident_date": sanitizeSheetText(String(data.incidentDate || "")),
    "late_entry_reason": sanitizeSheetText(String(data.lateEntryReason || "")),
    "hmac_signature": sanitizeSheetText(String(data.hmacSignature || ""))
  });
  return { serverReceivedAt: serverReceivedAt, recordHash: recordHash };
}

function jsonResponse(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
    """.trimIndent()
}
