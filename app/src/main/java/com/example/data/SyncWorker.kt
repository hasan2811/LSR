package com.example.data

import android.content.Context
import android.util.Base64
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.security.SecurityNetworkClient
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val okHttpClient get() = SecurityNetworkClient.okHttpClient

    override suspend fun doWork(): Result {
        val dao = AppDatabase.getDatabase(applicationContext).lsrDao()
        val prefs = applicationContext.getSharedPreferences("lsr_prefs", Context.MODE_PRIVATE)
        val fsPrefs = applicationContext.getSharedPreferences("lsr_firestore_prefs", Context.MODE_PRIVATE)

        val isGasEnabled = prefs.getBoolean("is_gas_sync_enabled", false)
        val scriptUrl = prefs.getString("script_url", "")?.trim().orEmpty()
        val isFirebaseEnabled = prefs.getBoolean("is_firebase_sync_enabled", false)
        val firebaseUrl = prefs.getString("firebase_url", "") ?: ""
        val activeProjId = fsPrefs.getString("active_project_id", "default_proj")?.ifBlank { "default_proj" } ?: "default_proj"

        val db by lazy { FirebaseFirestore.getInstance() }
        val currentUser by lazy { FirebaseAuth.getInstance().currentUser }
        var anyTransientFailure = false

        // 1. Flush unsynced Inspection Records
        val unsyncedRecords = dao.getUnsyncedRecords()
        for (record in unsyncedRecords) {
            var synced = false
            val projId = record.projectId.ifBlank { activeProjId }

            if (isFirebaseEnabled) {
                try {
                    val doc = hashMapOf<String, Any>(
                        "inspectionId" to record.id,
                        "projectId" to projId,
                        "inspectorName" to record.inspectorName,
                        "userUid" to (currentUser?.uid ?: ""),
                        "userEmail" to (currentUser?.email ?: ""),
                        "area" to record.area,
                        "timestamp" to record.timestamp,
                        "updatedAt" to System.currentTimeMillis(),
                        "dateFormatted" to SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(record.timestamp)),
                        "score" to record.score,
                        "answersJson" to record.answersJson
                    )
                    db.collection("projects")
                        .document(projId)
                        .collection("inspections")
                        .document("inspection_${record.id}")
                        .set(doc, SetOptions.merge())
                        .await()
                    synced = true
                } catch (e: Exception) {
                    Log.w("SyncWorker", "Firestore record sync failed for #${record.id}: ${e.message}")
                    anyTransientFailure = true
                }

                if (!synced && SecurityNetworkClient.isValidHttpsUrl(firebaseUrl)) {
                    try {
                        val idToken = currentUser?.getIdToken(false)?.await()?.token
                        val cleanUrl = firebaseUrl.trimEnd('/')
                        val baseEndpoint = if (cleanUrl.endsWith(".json")) cleanUrl else "$cleanUrl/inspections/inspection_${record.id}.json"
                        val finalUrl = if (!idToken.isNullOrBlank()) "$baseEndpoint?auth=$idToken" else baseEndpoint
                        val payload = JSONObject().apply {
                            put("inspectionId", record.id)
                            put("inspectorName", record.inspectorName)
                            put("area", record.area)
                            put("timestamp", record.timestamp)
                            put("capturedAt", record.capturedAt)
                            put("gpsTime", record.gpsTime)
                            put("recordHash", record.recordHash)
                            put("score", record.score)
                        }
                        val req = SecurityNetworkClient.buildSignedPutRequest(finalUrl, payload.toString())
                        okHttpClient.newCall(req).execute().use { resp ->
                            if (resp.isSuccessful) synced = true
                        }
                    } catch (e: Exception) {
                        Log.w("SyncWorker", "RTDB fallback failed for #${record.id}: ${e.message}")
                    }
                }
            }

            if (isGasEnabled && SecurityNetworkClient.isValidHttpsUrl(scriptUrl)) {
                try {
                    val parsedAnswersArr = JSONArray()
                    val parsedModulesArr = JSONArray()
                    var yesCount = 0
                    var noCount = 0
                    var naCount = 0
                    runCatching {
                        val root = JSONObject(record.answersJson)
                        val mods = root.optJSONArray("applicableModules")
                        if (mods != null) {
                            for (i in 0 until mods.length()) parsedModulesArr.put(mods.optString(i))
                        }
                        val ansObj = root.optJSONObject("answers") ?: JSONObject()
                        val keys = ansObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val item = ansObj.optJSONObject(k) ?: continue
                            val ans = item.optString("answer", "UNANSWERED")
                            when (ans) {
                                "YES" -> yesCount++
                                "NO" -> noCount++
                                "NA" -> naCount++
                            }
                            parsedAnswersArr.put(JSONObject().apply {
                                put("id", k)
                                put("answer", ans)
                                put("notes", item.optString("notes", ""))
                            })
                        }
                    }
                    val linkedFindings = dao.getFindingsByInspectionRecordId(record.id)
                    val findingsArr = JSONArray().apply {
                        linkedFindings.forEach { f ->
                            put(JSONObject().apply {
                                put("findingKey", "${f.timestamp}_${f.ruleId}_${f.area}")
                                put("timestamp", f.timestamp)
                                put("ruleId", f.ruleId)
                                put("category", f.category)
                                put("itemText", f.itemText)
                                put("standardRef", f.standardRef)
                                put("isCritical", f.isCritical)
                                put("picName", f.assignedPicName)
                                put("picEmail", f.assignedPicEmail)
                                put("inspectorNotes", f.notes)
                                put("correctiveAction", f.correctiveAction)
                                put("status", f.status)
                                put("rating", f.satisfactionRating)
                                put("photoSha256", f.photoSha256)
                                if (f.evidencePhotoUrl.isNotBlank()) {
                                    put("evidencePhotoUrl", EObsRepository.normalizeLh3Url(f.evidencePhotoUrl))
                                } else if (f.evidencePhotoUri.isNotBlank()) {
                                    runCatching {
                                        val file = File(f.evidencePhotoUri.removePrefix("file://").trim())
                                        if (file.exists()) {
                                            put("image", Base64.encodeToString(file.readBytes(), Base64.NO_WRAP))
                                            put("mimeType", "image/jpeg")
                                        }
                                    }
                                }
                            })
                        }
                    }

                    val payload = JSONObject().apply {
                        put("action", "submit_inspection")
                        put("inspectionId", record.id)
                        put("inspectorName", record.inspectorName)
                        put("company", record.company)
                        put("lsrCategories", record.lsrCategories)
                        put("area", record.area)
                        put("timestamp", record.timestamp)
                        put("score", record.score)
                        put("totalQuestions", parsedAnswersArr.length())
                        put("yesCount", yesCount)
                        put("noCount", noCount)
                        put("naCount", naCount)
                        put("applicableModules", parsedModulesArr)
                        put("answers", parsedAnswersArr)
                        put("findings", findingsArr)
                        put("capturedAt", record.capturedAt)
                        put("gpsTime", record.gpsTime)
                        put("latitude", record.latitude)
                        put("longitude", record.longitude)
                        put("accuracyMeters", record.accuracyMeters)
                        put("entryFlag", record.entryFlag)
                        put("incidentDate", record.incidentDate)
                        put("lateEntryReason", record.lateEntryReason)
                        put("prevHash", record.prevHash)
                        put("recordHash", record.recordHash)
                    }
                    val req = SecurityNetworkClient.buildSignedPostRequest(scriptUrl, payload.toString())
                    okHttpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) synced = true
                    }
                } catch (e: Exception) {
                    Log.w("SyncWorker", "GAS sync failed for #${record.id}: ${e.message}")
                }
            }

            if (synced) {
                dao.markRecordSynced(record.id, System.currentTimeMillis())
            }
        }

        // 2. Flush unsynced Findings (including evidence photo upload if present)
        val unsyncedFindings = dao.getUnsyncedFindings()
        for (finding in unsyncedFindings) {
            val projId = finding.projectId.ifBlank { activeProjId }
            var photoUrl = finding.evidencePhotoUrl
            if (isFirebaseEnabled && finding.evidencePhotoUri.isNotBlank() && photoUrl.isBlank()) {
                val uploadRes = EvidencePhotoHelper.uploadEvidenceToFirebaseStorage(
                    localFilePath = finding.evidencePhotoUri,
                    projectId = projId,
                    findingId = finding.id
                )
                if (uploadRes.isSuccess) {
                    photoUrl = uploadRes.getOrDefault("")
                    dao.updateFindingEvidencePhoto(
                        id = finding.id,
                        localUri = finding.evidencePhotoUri,
                        remoteUrl = photoUrl,
                        photoSha256 = finding.photoSha256
                    )
                }
            }

            if (isGasEnabled && SecurityNetworkClient.isValidHttpsUrl(scriptUrl)) {
                try {
                    val base64Photo = if (finding.evidencePhotoUri.isNotBlank() && photoUrl.isBlank()) {
                        runCatching {
                            val file = File(finding.evidencePhotoUri.removePrefix("file://").trim())
                            if (file.exists()) Base64.encodeToString(file.readBytes(), Base64.NO_WRAP) else null
                        }.getOrNull()
                    } else null

                    val payload = JSONObject().apply {
                        put("action", "update_finding")
                        put("findingKey", "${finding.timestamp}_${finding.ruleId}_${finding.area}")
                        put("timestamp", finding.timestamp)
                        put("inspectionId", finding.inspectionRecordId)
                        put("inspectorName", finding.inspectorName)
                        put("company", finding.company)
                        put("area", finding.area)
                        put("ruleId", finding.ruleId)
                        put("category", finding.category)
                        put("itemText", finding.itemText)
                        put("standardRef", finding.standardRef)
                        put("isCritical", finding.isCritical)
                        put("picName", finding.assignedPicName)
                        put("picEmail", finding.assignedPicEmail)
                        put("notes", finding.notes)
                        put("correctiveAction", finding.correctiveAction)
                        put("status", finding.status)
                        put("rating", finding.satisfactionRating)
                        put("capturedAt", finding.capturedAt)
                        put("gpsTime", finding.gpsTime)
                        put("photoSha256", finding.photoSha256)
                        put("prevHash", finding.prevHash)
                        put("recordHash", finding.recordHash)
                        put("entryFlag", finding.entryFlag)
                        put("incidentDate", finding.incidentDate)
                        put("lateEntryReason", finding.lateEntryReason)
                        if (photoUrl.isNotBlank()) put("evidencePhotoUrl", photoUrl)
                        if (!base64Photo.isNullOrBlank()) {
                            put("image", base64Photo)
                            put("mimeType", "image/jpeg")
                        }
                    }
                    val req = SecurityNetworkClient.buildSignedPostRequest(scriptUrl, payload.toString())
                    okHttpClient.newCall(req).execute().use { resp ->
                            val raw = resp.body?.string().orEmpty()
                            if (resp.isSuccessful) {
                                var serverTs = System.currentTimeMillis()
                                if (raw.trimStart().startsWith("{")) {
                                    val json = JSONObject(raw)
                                    serverTs = json.optLong("serverTime", serverTs).takeIf { it > 0L } ?: serverTs
                                    val uploadedUrl = json.optString("photoUrl", "").trim()
                                    val normalizedUrl = EObsRepository.normalizeLh3Url(uploadedUrl)
                                    if (normalizedUrl.isNotBlank()) {
                                        photoUrl = normalizedUrl
                                        dao.updateFindingEvidencePhoto(
                                            id = finding.id,
                                            localUri = finding.evidencePhotoUri,
                                            remoteUrl = normalizedUrl,
                                            photoSha256 = finding.photoSha256
                                        )
                                    }
                                }
                                if (!isFirebaseEnabled) {
                                    dao.markFindingSynced(finding.id, serverTs)
                                }
                            }
                    }
                } catch (e: Exception) {
                    Log.w("SyncWorker", "GAS finding sync failed for #${finding.id}: ${e.message}")
                }
            }

            if (isFirebaseEnabled) {
                try {
                    val now = System.currentTimeMillis()
                    val doc = hashMapOf<String, Any>(
                        "id" to "finding_${finding.id}",
                        "projectId" to projId,
                        "ruleId" to finding.ruleId,
                        "checklistCategory" to finding.category,
                        "questionText" to finding.itemText,
                        "description" to finding.notes,
                        "location" to finding.area,
                        "severity" to if (finding.isCritical) "CRITICAL" else "HIGH",
                        "status" to finding.status,
                        "creatorName" to finding.inspectorName,
                        "creatorEmail" to finding.inspectorEmail,
                        "creatorUid" to finding.inspectorUid,
                        "picName" to finding.assignedPicName,
                        "picEmail" to finding.assignedPicEmail,
                        "picRole" to finding.assignedPicRole,
                        "actionTaken" to finding.correctiveAction,
                        "actionEvidenceNotes" to finding.actionEvidenceNotes,
                        "picRating" to finding.satisfactionRating,
                        "verificationRemarks" to finding.inspectorComment,
                        "reopenReason" to finding.reopenReason,
                        "proofPhotos" to if (photoUrl.isNotBlank()) listOf(photoUrl) else emptyList<String>(),
                        "createdAt" to finding.timestamp,
                        "updatedAt" to now
                    )
                    db.collection("projects")
                        .document(projId)
                        .collection("findings")
                        .document("finding_${finding.id}")
                        .set(doc, SetOptions.merge())
                        .await()
                    dao.markFindingSynced(finding.id)
                } catch (e: Exception) {
                    Log.w("SyncWorker", "Finding sync failed for #${finding.id}: ${e.message}")
                    anyTransientFailure = true
                }
            }
        }

        // 2B. Flush Append-Only Audit Ledger Events
        val unsyncedLedger = dao.getUnsyncedAuditLedgerEvents()
        for (ev in unsyncedLedger) {
            var ledgerSynced = false
            var serverReceiptTs = 0L
            if (isFirebaseEnabled) {
                try {
                    val docId = "seq_${ev.sequenceIndex}_${ev.recordHash.take(12)}"
                    val doc = hashMapOf<String, Any>(
                        "sequenceIndex" to ev.sequenceIndex,
                        "recordId" to ev.recordId,
                        "module" to ev.module,
                        "eventType" to ev.eventType,
                        "lsrRuleId" to ev.lsrRuleId,
                        "category" to ev.category,
                        "status" to ev.status,
                        "actorId" to ev.actorId,
                        "capturedAt" to ev.capturedAt,
                        "gpsTime" to ev.gpsTime,
                        "serverReceivedAt" to FieldValue.serverTimestamp(),
                        "latitude" to ev.latitude,
                        "longitude" to ev.longitude,
                        "accuracyMeters" to ev.accuracyMeters,
                        "photoSha256" to ev.photoSha256,
                        "prevHash" to ev.prevHash,
                        "recordHash" to ev.recordHash,
                        "entryFlag" to ev.entryFlag,
                        "incidentDate" to ev.incidentDate,
                        "lateEntryReason" to ev.lateEntryReason,
                        "hmacSignature" to ev.hmacSignature
                    )
                    db.collection("projects")
                        .document(activeProjId)
                        .collection("audit_ledger")
                        .document(docId)
                        .set(doc, SetOptions.merge())
                        .await()
                    ledgerSynced = true
                    serverReceiptTs = System.currentTimeMillis()
                } catch (e: Exception) {
                    Log.w("SyncWorker", "Ledger Firestore sync failed seq=${ev.sequenceIndex}: ${e.message}")
                    anyTransientFailure = true
                }
            }

            if (isGasEnabled && SecurityNetworkClient.isValidHttpsUrl(scriptUrl)) {
                try {
                    val payload = JSONObject().apply {
                        put("action", "append_ledger")
                        put("sequenceIndex", ev.sequenceIndex)
                        put("recordId", ev.recordId)
                        put("module", ev.module)
                        put("eventType", ev.eventType)
                        put("lsrRuleId", ev.lsrRuleId)
                        put("category", ev.category)
                        put("status", ev.status)
                        put("actorId", ev.actorId)
                        put("capturedAt", ev.capturedAt)
                        put("gpsTime", ev.gpsTime)
                        put("latitude", ev.latitude)
                        put("longitude", ev.longitude)
                        put("accuracyMeters", ev.accuracyMeters)
                        put("photoSha256", ev.photoSha256)
                        put("prevHash", ev.prevHash)
                        put("recordHash", ev.recordHash)
                        put("entryFlag", ev.entryFlag)
                        put("incidentDate", ev.incidentDate)
                        put("lateEntryReason", ev.lateEntryReason)
                        put("hmacSignature", ev.hmacSignature)
                    }
                    val req = SecurityNetworkClient.buildSignedPostRequest(scriptUrl, payload.toString())
                    okHttpClient.newCall(req).execute().use { resp ->
                        val raw = resp.body?.string().orEmpty()
                        if (resp.isSuccessful) {
                            ledgerSynced = true
                            val parsedServerTime = runCatching { JSONObject(raw).optLong("serverTime", 0L) }.getOrDefault(0L)
                            if (parsedServerTime > 0L) serverReceiptTs = parsedServerTime
                        }
                    }
                } catch (e: Exception) {
                    Log.w("SyncWorker", "GAS ledger sync failed seq=${ev.sequenceIndex}: ${e.message}")
                }
            }

            if (ledgerSynced) {
                dao.markAuditLedgerSynced(ev.sequenceIndex, serverReceiptTs.takeIf { it > 0L } ?: System.currentTimeMillis())
            }
        }

        // 3. Update pre-aggregated project summary counters
        if (isFirebaseEnabled && activeProjId.isNotBlank()) {
            try {
                val findingsSnap = db.collection("projects").document(activeProjId).collection("findings").get().await()
                if (!findingsSnap.isEmpty) {
                    val totalF = findingsSnap.size()
                    val closedF = findingsSnap.documents.count { (it.getString("status") ?: "").equals("CLOSED", ignoreCase = true) }
                    val openF = totalF - closedF
                    db.collection("projects").document(activeProjId).set(
                        mapOf(
                            "totalFindings" to totalF,
                            "openFindings" to openF,
                            "closedFindings" to closedF,
                            "updatedAt" to System.currentTimeMillis()
                        ),
                        SetOptions.merge()
                    ).await()
                }
            } catch (e: Exception) {
                Log.d("SyncWorker", "Project summary rollup note: ${e.message}")
            }
        }

        return if (anyTransientFailure) Result.retry() else Result.success()
    }
}

class DraftReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("lsr_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("notif_draft_reminder", true)) return Result.success()

        val dao = AppDatabase.getDatabase(applicationContext).lsrDao()
        val draftCount = dao.getActiveAnswers().count { it.answer != "UNANSWERED" }
        if (draftCount > 0) {
            val isId = prefs.getString("app_lang", "id") == "id"
            val title = if (isId) "📝 Draft Inspeksi LSR Belum Dikirim" else "📝 Unsubmitted LSR Inspection Draft"
            val body = if (isId) {
                "Anda memiliki $draftCount jawaban tersimpan di draft lokal. Lanjutkan dan kirim laporan inspeksi Anda."
            } else {
                "You have $draftCount saved answers in your local draft. Resume and submit your inspection report."
            }
            NotificationHelper.showNotification(
                context = applicationContext,
                notificationId = 45901,
                title = title,
                message = body,
                isCritical = false
            )
        }
        return Result.success()
    }
}

class CacheEvictionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        private const val NOTIFICATION_TTL_DAYS = 30L
        private const val MAX_EVIDENCE_CACHE_BYTES = 50L * 1024L * 1024L // 50 MB

        fun isSafeToEvictFinding(
            isSynced: Boolean,
            status: String,
            cachedAt: Long,
            cutoffTimestamp: Long
        ): Boolean {
            return isSynced && status.equals("CLOSED", ignoreCase = true) && cachedAt < cutoffTimestamp
        }
    }

    override suspend fun doWork(): Result {
        return try {
            val dao = AppDatabase.getDatabase(applicationContext).lsrDao()
            val now = System.currentTimeMillis()
            val notifCutoff = now - NOTIFICATION_TTL_DAYS * 86_400_000L

            // 1. Purge read notifications older than 30 days
            dao.purgeOldReadNotifications(notifCutoff)

            // 2. Append-Only Rule: NEVER evict or delete finding_items or evidence_vault photos!
            // Only trim legacy pre-vault cache folder while protecting all referenced photos.
            val protectedPaths = (dao.getProtectedEvidencePhotoPaths() + dao.getProtectedVaultPhotoPaths()).toSet()
            trimEvidencePhotoCache(
                cacheDir = File(applicationContext.filesDir, "evidence"),
                maxBytes = MAX_EVIDENCE_CACHE_BYTES,
                protectedPaths = protectedPaths
            )

            Log.d(
                "CacheEvictionWorker",
                "Append-only maintenance complete (vault & findings preserved, protected=${protectedPaths.size})"
            )
            Result.success()
        } catch (e: Exception) {
            Log.w("CacheEvictionWorker", "Cache eviction note: ${e.message}")
            Result.retry()
        }
    }

    private fun trimEvidencePhotoCache(
        cacheDir: java.io.File,
        maxBytes: Long,
        protectedPaths: Set<String>
    ) {
        if (!cacheDir.exists() || !cacheDir.isDirectory) return
        val files = cacheDir.listFiles()?.filter { it.isFile }?.sortedBy { it.lastModified() } ?: return
        var totalSize = files.sumOf { it.length() }
        for (file in files) {
            if (totalSize <= maxBytes) break
            if (protectedPaths.contains(file.absolutePath)) continue
            val size = file.length()
            if (file.delete()) {
                totalSize -= size
            }
        }
    }
}

object SyncScheduler {
    private const val SYNC_WORK_NAME = "lsr_outbox_sync"
    private const val DRAFT_REMINDER_WORK_NAME = "lsr_draft_reminder"
    private const val CACHE_EVICTION_WORK_NAME = "lsr_cache_eviction_periodic"

    fun enqueueImmediateSync(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            SYNC_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun scheduleDraftReminder(context: Context, enabled: Boolean) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) {
            wm.cancelUniqueWork(DRAFT_REMINDER_WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<DraftReminderWorker>(12, TimeUnit.HOURS).build()
        wm.enqueueUniquePeriodicWork(
            DRAFT_REMINDER_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun scheduleCacheEviction(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<CacheEvictionWorker>(24, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            CACHE_EVICTION_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
