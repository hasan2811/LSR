package com.example.data

import android.util.Base64
import android.util.Log
import com.example.security.AntiTamperCrypto
import com.example.security.LocationCheckResult
import com.example.security.SecurityNetworkClient
import com.example.security.SecurityVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class EObsLoginResult(
    val token: String,
    val clientId: String,
    val user: EObsUser,
    val userList: List<EObsUser>,
    val settings: EObsMasterSettings
)

data class EObsFeedResult(
    val items: List<EObsObservationEntity>,
    val nextCursor: String?,
    val hasMore: Boolean,
    val etag: String?,
    val notModified: Boolean = false
)

class EObsRepository(private val lsrDao: LsrDao) {

    private val client get() = SecurityNetworkClient.okHttpClient

    fun observeObservations(tenantKey: String): Flow<List<EObsObservationEntity>> =
        lsrDao.getEObsObservationsFlow(tenantKey)

    fun observePendingCount(tenantKey: String): Flow<Int> =
        lsrDao.getUnsyncedEObsCountFlow(tenantKey)

    suspend fun login(
        config: EObsGatewayConfig,
        username: String,
        code: String,
        deviceId: String
    ): Result<EObsLoginResult> = withContext(Dispatchers.IO) {
        try {
            val cleanUser = username.trim()
            val cleanCode = code.trim()
            if (cleanUser.isBlank() || cleanCode.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Username dan kode akses wajib diisi."))
            }

            val payload = JSONObject().apply {
                if (config.mode == EObsGatewayMode.CLOUDFLARE_SAAS) {
                    put("client_id", config.clientId.trim())
                } else {
                    put("action", "login")
                }
                put("username", cleanUser)
                put("code", cleanCode)
                put("deviceId", deviceId)
            }

            val url = when (config.mode) {
                EObsGatewayMode.CLOUDFLARE_SAAS -> "${config.effectiveCloudflareUrl()}/api/login"
                EObsGatewayMode.OWN_GAS -> config.effectiveGasUrl()
            }
            if (!SecurityNetworkClient.isValidHttpsUrl(url)) {
                return@withContext Result.failure(IllegalArgumentException("Endpoint wajib menggunakan HTTPS (TLS 1.3). HTTP cleartext ditolak."))
            }

            val req = SecurityNetworkClient.buildSignedPostRequest(url, payload.toString(), deviceId = deviceId)

            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = parseJsonObjectSafe(raw)
                val status = json?.optString("status").orEmpty()
                if (resp.code == 429 || status.equals("Locked", true)) {
                    return@withContext Result.failure(
                        IllegalStateException(json?.optString("message")?.ifBlank { null } ?: "Akun terkunci sementara karena terlalu banyak percobaan.")
                    )
                }
                if (json == null || !resp.isSuccessful || !status.equals("Success", ignoreCase = true)) {
                    val err = json?.optString("message")?.ifBlank { null }
                        ?: json?.optString("error")?.ifBlank { null }
                        ?: "Login gagal (HTTP ${resp.code})."
                    return@withContext Result.failure(IllegalStateException(err))
                }

                val userObj = json.optJSONObject("user") ?: JSONObject()
                val loggedInUser = EObsUser(
                    name = userObj.optString("name", cleanUser),
                    jabatan = userObj.optString("jabatan", ""),
                    company = userObj.optString("company", ""),
                    isAdmin = userObj.optBoolean("isAdmin", false)
                )

                val userList = parseUserList(json.optJSONArray("userList"))
                val settings = parseSettings(json.optJSONObject("settings"))
                val token = json.optString("token", "")
                val resolvedClientId = json.optString("client_id", config.clientId).ifBlank { config.clientId }

                Result.success(
                    EObsLoginResult(
                        token = token,
                        clientId = resolvedClientId,
                        user = loggedInUser,
                        userList = userList,
                        settings = settings
                    )
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "e.Obs login failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun fetchSettings(
        config: EObsGatewayConfig,
        token: String
    ): Result<EObsMasterSettings> = withContext(Dispatchers.IO) {
        if (token.startsWith("demo_")) {
            return@withContext Result.success(
                EObsMasterSettings(
                    contractors = listOf("PT Zakum Engineering", "HSSE Tech Offshore", "PT Alpha Marine"),
                    locations = listOf("Platform 04", "Rig Bravo", "Main Jetty", "Workshop A")
                )
            )
        }
        try {
            val url = when (config.mode) {
                EObsGatewayMode.CLOUDFLARE_SAAS ->
                    "${config.effectiveCloudflareUrl()}/api/gateway?action=getSettings&force=1"
                EObsGatewayMode.OWN_GAS ->
                    appendQueryParams(config.effectiveGasUrl(), mapOf("action" to "getSettings", "force" to "1"))
            }
            val req = buildGetRequest(config, token, url)
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = parseJsonObjectSafe(raw)
                    ?: return@withContext Result.failure(IllegalStateException("Respons settings tidak valid."))
                if (!resp.isSuccessful || json.optString("status").equals("Error", true)) {
                    return@withContext Result.failure(
                        IllegalStateException(json.optString("message", "Gagal mengambil master settings (HTTP ${resp.code})."))
                    )
                }
                val settingsObj = json.optJSONObject("settings") ?: json
                Result.success(parseSettings(settingsObj))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchFeed(
        config: EObsGatewayConfig,
        token: String,
        cursor: String? = null,
        etag: String? = null,
        limit: Int = 25
    ): Result<EObsFeedResult> = withContext(Dispatchers.IO) {
        if (token.startsWith("demo_")) {
            val localItems = lsrDao.getUnsyncedEObsObservations(config.tenantKey())
            return@withContext Result.success(
                EObsFeedResult(
                    items = localItems,
                    nextCursor = null,
                    hasMore = false,
                    etag = "demo",
                    notModified = true
                )
            )
        }
        try {
            val params = linkedMapOf(
                "action" to "getFeed",
                "limit" to limit.toString(),
                "fields" to "summary"
            )
            if (!cursor.isNullOrBlank()) params["cursor"] = cursor
            if (!etag.isNullOrBlank()) params["etag"] = etag

            val url = when (config.mode) {
                EObsGatewayMode.CLOUDFLARE_SAAS ->
                    appendQueryParams("${config.effectiveCloudflareUrl()}/api/gateway", params)
                EObsGatewayMode.OWN_GAS ->
                    appendQueryParams(config.effectiveGasUrl(), params)
            }

            val req = buildGetRequest(config, token, url)
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = parseJsonObjectSafe(raw)
                    ?: return@withContext Result.failure(IllegalStateException("Respons feed e.Obs tidak valid."))

                val status = json.optString("status", "")
                if (status.equals("not_modified", ignoreCase = true)) {
                    return@withContext Result.success(
                        EObsFeedResult(
                            items = emptyList(),
                            nextCursor = cursor,
                            hasMore = false,
                            etag = etag,
                            notModified = true
                        )
                    )
                }
                if (!resp.isSuccessful || status.equals("Error", ignoreCase = true)) {
                    return@withContext Result.failure(
                        IllegalStateException(json.optString("message", "Gagal memuat feed e.Obs (HTTP ${resp.code})."))
                    )
                }

                val tenantKey = config.tenantKey()
                val itemsArr = json.optJSONArray("items") ?: json.optJSONArray("data") ?: JSONArray()
                val parsed = mutableListOf<EObsObservationEntity>()
                for (i in 0 until itemsArr.length()) {
                    val obj = itemsArr.optJSONObject(i) ?: continue
                    parsed.add(parseObservationItem(tenantKey, obj, System.currentTimeMillis() - i))
                }

                // Protect unsynced local outbox entries from being overwritten by stale remote state
                val unsyncedIds = lsrDao.getUnsyncedEObsObservations(tenantKey).map { it.observationId }.toSet()
                val toUpsert = parsed.filterNot { unsyncedIds.contains(it.observationId) }
                if (toUpsert.isNotEmpty()) {
                    lsrDao.upsertEObsObservations(toUpsert)
                }

                val nextCursor = json.optString("next_cursor", "").ifBlank { null }
                val hasMore = json.optBoolean("has_more", false)
                val newEtag = json.optString("etag", "").ifBlank { null }

                Result.success(
                    EObsFeedResult(
                        items = parsed,
                        nextCursor = nextCursor,
                        hasMore = hasMore,
                        etag = newEtag,
                        notModified = false
                    )
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "e.Obs fetchFeed error: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun fetchDetail(
        config: EObsGatewayConfig,
        token: String,
        observationId: String
    ): Result<EObsObservationEntity> = withContext(Dispatchers.IO) {
        try {
            val params = mapOf("action" to "getDetail", "id" to observationId)
            val url = when (config.mode) {
                EObsGatewayMode.CLOUDFLARE_SAAS ->
                    appendQueryParams("${config.effectiveCloudflareUrl()}/api/gateway", params)
                EObsGatewayMode.OWN_GAS ->
                    appendQueryParams(config.effectiveGasUrl(), params)
            }
            val req = buildGetRequest(config, token, url)
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = parseJsonObjectSafe(raw)
                    ?: return@withContext Result.failure(IllegalStateException("Detail tidak valid."))
                if (!resp.isSuccessful || json.optString("status").equals("Error", true)) {
                    return@withContext Result.failure(
                        IllegalStateException(json.optString("message", "Gagal memuat detail."))
                    )
                }
                val itemObj = json.optJSONObject("item") ?: json.optJSONObject("data") ?: json
                val entity = parseObservationItem(config.tenantKey(), itemObj, System.currentTimeMillis())
                lsrDao.upsertEObsObservation(entity)
                Result.success(entity)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchTracker(
        config: EObsGatewayConfig,
        token: String
    ): Result<List<EObsObservationEntity>> = withContext(Dispatchers.IO) {
        if (token.startsWith("demo_")) {
            return@withContext Result.success(emptyList())
        }
        try {
            val tenantKey = config.tenantKey()
            val url = when (config.mode) {
                EObsGatewayMode.CLOUDFLARE_SAAS ->
                    "${config.effectiveCloudflareUrl()}/api/tracker?client=${URLEncoder.encode(config.clientId.trim(), "UTF-8")}"
                EObsGatewayMode.OWN_GAS ->
                    appendQueryParams(config.effectiveTrackerUrl(), mapOf("action" to "list"))
            }
            val req = buildGetRequest(config, token, url)
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val items = parseTrackerArray(tenantKey, raw)
                if (resp.isSuccessful && items != null) {
                    return@withContext Result.success(items)
                }
            }

            // Fallback for GAS deployments that only expose getFeed
            if (config.mode == EObsGatewayMode.OWN_GAS && SecurityNetworkClient.isValidHttpsUrl(config.effectiveGasUrl())) {
                val fallbackUrl = appendQueryParams(
                    config.effectiveGasUrl(),
                    mapOf("action" to "getFeed", "limit" to "500", "fields" to "full")
                )
                val fallbackReq = buildGetRequest(config, token, fallbackUrl)
                client.newCall(fallbackReq).execute().use { resp2 ->
                    val raw2 = resp2.body?.string().orEmpty()
                    val items2 = parseTrackerArray(tenantKey, raw2)
                    if (resp2.isSuccessful && items2 != null) {
                        return@withContext Result.success(items2)
                    }
                }
            }
            Result.failure(IllegalStateException("Gagal mengambil data Tracker dari Gateway."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun requestAiAssist(
        config: EObsGatewayConfig,
        token: String,
        description: String,
        contractor: String,
        location: String,
        settings: EObsMasterSettings
    ): Result<EObsAiAssistResult> = withContext(Dispatchers.IO) {
        try {
            if (description.trim().length < 4) {
                return@withContext Result.failure(IllegalArgumentException("Tuliskan uraian observasi singkat terlebih dahulu."))
            }
            if (token.startsWith("demo_")) {
                val lower = description.lowercase()
                val isPositive = lower.contains("baik") || lower.contains("bagus") || lower.contains("good") || lower.contains("patuh") || lower.contains("aman")
                val fType = when {
                    isPositive && (lower.contains("lantai") || lower.contains("area") || lower.contains("rambu") || lower.contains("rapi") || lower.contains("kondisi")) -> "Safe Condition"
                    isPositive -> "Safe Action"
                    lower.contains("hampir") || lower.contains("near") -> "Nearmiss"
                    lower.contains("kabel") || lower.contains("lantai") || lower.contains("bocoran") || lower.contains("rusak") -> "Unsafe Condition"
                    else -> "Unsafe Action"
                }
                val hType = when {
                    lower.contains("tinggi") || lower.contains("scaffold") || lower.contains("height") -> "Working at Height"
                    lower.contains("angkat") || lower.contains("crane") || lower.contains("lifting") -> "Lifting Operations"
                    lower.contains("las") || lower.contains("api") || lower.contains("hot") -> "Hot Work"
                    lower.contains("listrik") || lower.contains("kabel") || lower.contains("electr") -> "Electrical"
                    lower.contains("helm") || lower.contains("apd") || lower.contains("ppe") -> "PPE"
                    else -> settings.hazardTypes.firstOrNull() ?: "Other"
                }
                val sev = if (isPositive) "Positive" else if (lower.contains("kritis") || lower.contains("serius") || lower.contains("jatuh")) "Serious" else "Major"
                return@withContext Result.success(
                    EObsAiAssistResult(
                        refinedDescription = "[HSE Refined] $description (Area: $location, Kontraktor: $contractor).".take(500),
                        findingType = fType,
                        hazardType = hType,
                        severity = sev,
                        recommendationAction = (
                            if (isPositive) "Pertahankan kepatuhan K3 dan apresiasi tim di Toolbox Meeting."
                            else "Hentikan pekerjaan tidak aman sementara, pasang barikade, dan lakukan tindakan koreksi oleh PIC."
                            ).take(400)
                    )
                )
            }

            val normalizedTypes = EObsMasterSettings.normalizeFindingTypes(settings.findingTypes)
            val normalizedSevs = EObsMasterSettings.normalizeNegativeSeverities(settings.severities)

            if (config.mode == EObsGatewayMode.OWN_GAS) {
                if (config.groqApiKey.isNotBlank()) {
                    return@withContext callGroqDirect(config.groqApiKey.trim(), description, contractor, location, settings)
                }
                // Try custom GAS aiAssist endpoint if present, otherwise guide user
                val gasBody = JSONObject().apply {
                    put("action", "aiAssist")
                    put("data", JSONObject().apply {
                        put("description", description.take(500))
                        put("contractor", contractor)
                        put("location", location)
                        put("findingTypes", JSONArray(normalizedTypes))
                        put("hazardTypes", JSONArray(settings.hazardTypes))
                        put("severities", JSONArray(normalizedSevs))
                    })
                }
                val req = buildPostRequest(config, token, config.effectiveGasUrl(), gasBody)
                client.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    val json = parseJsonObjectSafe(raw)
                    val resObj = json?.optJSONObject("result")
                    if (resp.isSuccessful && json?.optString("status").equals("Success", true) && resObj != null) {
                        return@withContext Result.success(parseAiResult(resObj, description, settings))
                    }
                }
                return@withContext Result.failure(
                    IllegalStateException("Mode GAS Mandiri memerlukan Groq API Key di Pengaturan Gateway untuk AI HSE Assist, atau gunakan Gateway Cloudflare SaaS.")
                )
            }

            // CLOUDFLARE_SAAS
            val body = JSONObject().apply {
                put("action", "aiAssist")
                put("data", JSONObject().apply {
                    put("description", description.take(500))
                    put("contractor", contractor)
                    put("location", location)
                    put("findingTypes", JSONArray(normalizedTypes))
                    put("hazardTypes", JSONArray(settings.hazardTypes))
                    put("severities", JSONArray(normalizedSevs))
                })
            }
            val url = "${config.effectiveCloudflareUrl()}/api/gateway"
            val req = buildPostRequest(config, token, url, body)
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = parseJsonObjectSafe(raw)
                    ?: return@withContext Result.failure(IllegalStateException("Respons AI Assist tidak valid."))
                if (!resp.isSuccessful || !json.optString("status").equals("Success", true)) {
                    return@withContext Result.failure(
                        IllegalStateException(json.optString("message", "AI HSE Assist gagal (HTTP ${resp.code})."))
                    )
                }
                val resObj = json.optJSONObject("result") ?: json
                Result.success(parseAiResult(resObj, description, settings))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun callGroqDirect(
        apiKey: String,
        description: String,
        contractor: String,
        location: String,
        settings: EObsMasterSettings
    ): Result<EObsAiAssistResult> {
        val normalizedTypes = EObsMasterSettings.normalizeFindingTypes(settings.findingTypes)
        val normalizedSevs = EObsMasterSettings.normalizeNegativeSeverities(settings.severities)
        val systemPrompt = """
            You are a Senior HSE Expert & Master Workplace Hazard Observer.
            Refine the field observation into clear, professional HSE language (max 500 characters) and classify it using ONLY the provided allowed options.
            Allowed findingType: ${normalizedTypes.joinToString(", ")}
            Allowed hazardType: ${settings.hazardTypes.joinToString(", ")}
            Allowed severity for negative findings (Unsafe Action, Unsafe Condition, Nearmiss): ${normalizedSevs.joinToString(", ")}.
            For positive findings (Safe Action, Safe Condition), set severity to "Positive".
            Provide a practical recommendationAction (max 400 characters).
            Respond ONLY as valid JSON with keys: refinedDescription, findingType, hazardType, severity, recommendationAction.
        """.trimIndent()

        val userPrompt = "Contractor: $contractor\nLocation: $location\nObservation: ${description.take(500)}"
        val body = JSONObject().apply {
            put("model", "openai/gpt-oss-120b")
            put("temperature", 0.2)
            put("response_format", JSONObject().put("type", "json_object"))
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemPrompt))
                put(JSONObject().put("role", "user").put("content", userPrompt))
            })
        }

        val req = Request.Builder()
            .url("https://api.groq.com/openai/v1/chat/completions")
            .header("Authorization", "Bearer $apiKey")
            .post(body.toString().toRequestBody(SecurityNetworkClient.JSON_MEDIA))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            val json = parseJsonObjectSafe(raw)
            if (!resp.isSuccessful || json == null) {
                val errMsg = json?.optJSONObject("error")?.optString("message")
                    ?: "Groq API error (HTTP ${resp.code})"
                return Result.failure(IllegalStateException(errMsg))
            }
            val content = json.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                .orEmpty()
            val parsed = parseJsonObjectSafe(content)
                ?: return Result.failure(IllegalStateException("Format JSON Groq tidak valid."))
            return Result.success(parseAiResult(parsed, description, settings))
        }
    }

    suspend fun submitNewObservation(
        config: EObsGatewayConfig,
        token: String,
        reporter: EObsUser,
        contractor: String,
        location: String,
        description: String,
        findingType: String,
        hazardType: String,
        severity: String,
        correctiveAction: String,
        dueDate: String,
        assignedTo: String,
        capturedEvidence: CapturedEvidenceResult?,
        locationFix: LocationCheckResult.VerifiedFix,
        entryFlag: String = "ON_TIME",
        incidentDate: String = "",
        lateEntryReason: String = ""
    ): Result<EObsObservationEntity> = withContext(Dispatchers.IO) {
        if (capturedEvidence == null || !capturedEvidence.file.exists()) {
            return@withContext Result.failure(IllegalArgumentException("Foto bukti wajib diambil langsung melalui Kamera Vault (Anti-Galeri)."))
        }
        val normalizedFlag = if (entryFlag == "LATE_ENTRY") "LATE_ENTRY" else "ON_TIME"
        if (normalizedFlag == "LATE_ENTRY" && (incidentDate.isBlank() || lateEntryReason.isBlank())) {
            return@withContext Result.failure(IllegalArgumentException("Tanggal kejadian & alasan wajib diisi untuk mode LATE ENTRY."))
        }

        val tenantKey = config.tenantKey()
        val capturedAt = capturedEvidence.capturedAt
        val gpsTime = capturedEvidence.gpsTime
        val obsId = "OBS-$capturedAt-${(1000..9999).random()}"
        val dateText = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(capturedAt))
        val isPositive = EObsMasterSettings.isPositiveFindingType(findingType) ||
            severity.contains("positive", ignoreCase = true) ||
            severity.equals("Safe", ignoreCase = true)
        val normalizedSeverity = if (isPositive) {
            "Positive"
        } else {
            val trimmedSev = severity.trim()
            if (EObsMasterSettings.NEGATIVE_SEVERITIES.any { it.equals(trimmedSev, ignoreCase = true) }) {
                trimmedSev
            } else {
                return@withContext Result.failure(
                    IllegalArgumentException("Temuan negatif ($findingType) wajib memilih tingkat keparahan: Minor, Major, atau Serious.")
                )
            }
        }
        val statusVal = if (isPositive) "Closed" else "Open"

        val prevHash = lsrDao.getLatestAuditLedgerEvent()?.recordHash ?: AntiTamperCrypto.GENESIS_HASH
        val canonical = AntiTamperCrypto.buildEObsCanonicalString(
            recordId = obsId,
            eventType = "OBSERVATION_CREATED",
            capturedAt = capturedAt,
            gpsTime = gpsTime,
            lat = locationFix.latitude,
            lng = locationFix.longitude,
            accuracyMeters = locationFix.accuracyMeters,
            category = findingType,
            status = statusVal,
            photoSha256 = capturedEvidence.photoSha256,
            prevHash = prevHash
        )
        val recordHash = AntiTamperCrypto.sha256Hex(canonical)
        val hmacSig = SecurityNetworkClient.computeRequestSignature(recordHash, capturedAt)

        val localDraft = EObsObservationEntity(
            tenantKey = tenantKey,
            observationId = obsId,
            timestampText = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(capturedAt)),
            dateText = dateText,
            weekText = "W${SimpleDateFormat("ww", Locale.US).format(Date(capturedAt))}",
            location = location,
            generalContractor = contractor,
            typeOfFinding = findingType,
            typeOfHazard = hazardType,
            findingDescription = description,
            photoOfFindingUrl = "",
            findingSeverity = normalizedSeverity,
            correctiveAction = correctiveAction,
            dueDate = dueDate,
            status = statusVal,
            reportedBy = reporter.name,
            assignedTo = assignedTo,
            rating = if (isPositive) 5 else 0,
            isOverdue = false,
            isSynced = false,
            pendingAction = "newReport",
            localPhotoUri = capturedEvidence.file.absolutePath,
            updatedAt = capturedAt,
            capturedAt = capturedAt,
            gpsTime = gpsTime,
            serverReceivedAt = 0L,
            latitude = locationFix.latitude,
            longitude = locationFix.longitude,
            accuracyMeters = locationFix.accuracyMeters,
            photoSha256 = capturedEvidence.photoSha256,
            prevHash = prevHash,
            recordHash = recordHash,
            entryFlag = normalizedFlag,
            incidentDate = if (normalizedFlag == "LATE_ENTRY") incidentDate.trim() else "",
            lateEntryReason = if (normalizedFlag == "LATE_ENTRY") lateEntryReason.trim() else ""
        )

        val encryptedOutbox = SecurityVault.encrypt(
            JSONObject().apply {
                put("observationId", obsId)
                put("contractor", contractor)
                put("location", location)
                put("description", description)
                put("findingType", findingType)
                put("status", statusVal)
                put("capturedAt", capturedAt)
                put("gpsTime", gpsTime)
                put("photoSha256", capturedEvidence.photoSha256)
                put("recordHash", recordHash)
                put("entryFlag", normalizedFlag)
                put("incidentDate", localDraft.incidentDate)
                put("lateEntryReason", localDraft.lateEntryReason)
            }.toString()
        )

        // Persist append-only ledger + materialized entity locally BEFORE remote sync
        val seqIdx = lsrDao.appendAuditLedgerEvent(
            AuditLedgerEvent(
                recordId = obsId,
                module = "EOBS",
                eventType = "OBSERVATION_CREATED",
                lsrRuleId = hazardType,
                category = findingType,
                status = statusVal,
                actorId = reporter.name,
                capturedAt = capturedAt,
                gpsTime = gpsTime,
                serverReceivedAt = 0L,
                latitude = locationFix.latitude,
                longitude = locationFix.longitude,
                accuracyMeters = locationFix.accuracyMeters,
                photoPath = capturedEvidence.file.absolutePath,
                photoSha256 = capturedEvidence.photoSha256,
                prevHash = prevHash,
                recordHash = recordHash,
                entryFlag = normalizedFlag,
                incidentDate = localDraft.incidentDate,
                lateEntryReason = localDraft.lateEntryReason,
                encryptedPayload = encryptedOutbox,
                hmacSignature = hmacSig,
                isSynced = token.startsWith("demo_")
            )
        )

        if (token.startsWith("demo_")) {
            val nowServer = System.currentTimeMillis()
            val demoObs = localDraft.copy(
                isSynced = true,
                pendingAction = "",
                serverReceivedAt = nowServer
            )
            lsrDao.upsertEObsObservation(demoObs)
            lsrDao.markAuditLedgerSynced(seqIdx, nowServer)
            return@withContext Result.success(demoObs)
        }

        lsrDao.upsertEObsObservation(localDraft)
        val encoded = encodeFileToBase64(capturedEvidence.file)
            ?: return@withContext Result.success(localDraft)

        val remoteResult = pushNewReportPayload(config, token, localDraft, reporter, encoded)
        return@withContext if (remoteResult.isSuccess) {
            val synced = remoteResult.getOrThrow()
            lsrDao.upsertEObsObservation(synced)
            lsrDao.markAuditLedgerSynced(seqIdx, synced.serverReceivedAt)
            Result.success(synced)
        } else {
            Result.success(localDraft)
        }
    }

    private fun pushNewReportPayload(
        config: EObsGatewayConfig,
        token: String,
        entity: EObsObservationEntity,
        reporter: EObsUser,
        base64Image: String
    ): Result<EObsObservationEntity> {
        return try {
            val body = JSONObject().apply {
                put("action", "newReport")
                put("observationId", entity.observationId)
                put("image", base64Image)
                put("mimeType", "image/jpeg")
                put("contractor", entity.generalContractor)
                put("location", entity.location)
                put("date", entity.dateText)
                put("description", entity.findingDescription)
                put("findingType", entity.typeOfFinding)
                put("hazardType", entity.typeOfHazard)
                put("severity", entity.findingSeverity)
                put("correctiveAction", entity.correctiveAction)
                put("dueDate", entity.dueDate)
                put("assignedTo", entity.assignedTo)
                put("reporterName", reporter.name)
                put("reporterJabatan", reporter.jabatan)
                put("reporterCompany", reporter.company)
                put("capturedAt", entity.capturedAt)
                put("gpsTime", entity.gpsTime)
                put("latitude", entity.latitude)
                put("longitude", entity.longitude)
                put("accuracyMeters", entity.accuracyMeters)
                put("photoSha256", entity.photoSha256)
                put("prevHash", entity.prevHash)
                put("recordHash", entity.recordHash)
                put("entryFlag", entity.entryFlag)
                put("incidentDate", entity.incidentDate)
                put("lateEntryReason", entity.lateEntryReason)
            }

            val url = when (config.mode) {
                EObsGatewayMode.CLOUDFLARE_SAAS -> "${config.effectiveCloudflareUrl()}/api/gateway"
                EObsGatewayMode.OWN_GAS -> config.effectiveGasUrl()
            }
            val req = buildPostRequest(config, token, url, body)
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = parseJsonObjectSafe(raw)
                if (!resp.isSuccessful || json == null || !json.optString("status").equals("Success", true)) {
                    return Result.failure(
                        IllegalStateException(json?.optString("message", "Gagal mengirim e.Obs (HTTP ${resp.code}).") ?: "Network error")
                    )
                }
                val serverReceipt = json.optLong("serverTime", System.currentTimeMillis()).takeIf { it > 0L }
                    ?: System.currentTimeMillis()
                val remotePhotoRaw = json.optString("photoUrl", "").trim()
                val resolvedRemotePhoto = extractDriveFileId(remotePhotoRaw)?.let {
                    if (config.mode == EObsGatewayMode.OWN_GAS) "https://lh3.googleusercontent.com/d/$it" else remotePhotoRaw
                } ?: remotePhotoRaw
                val synced = entity.copy(
                    photoOfFindingUrl = resolvedRemotePhoto.ifBlank { entity.photoOfFindingUrl },
                    isSynced = true,
                    pendingAction = "",
                    serverReceivedAt = serverReceipt,
                    updatedAt = System.currentTimeMillis()
                )
                Result.success(synced)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateObservationAction(
        config: EObsGatewayConfig,
        token: String,
        entity: EObsObservationEntity,
        newStatus: String,
        notes: String,
        rating: Int = 0,
        actorName: String,
        locationFix: LocationCheckResult.VerifiedFix,
        capturedEvidence: CapturedEvidenceResult? = null
    ): Result<EObsObservationEntity> = withContext(Dispatchers.IO) {
        try {
            val capturedAt = capturedEvidence?.capturedAt ?: locationFix.capturedAt
            val gpsTime = capturedEvidence?.gpsTime ?: locationFix.gpsTime
            val photoHash = capturedEvidence?.photoSha256
                ?: entity.photoSha256.ifBlank { AntiTamperCrypto.EMPTY_PHOTO_HASH }
            val photoPath = capturedEvidence?.file?.absolutePath ?: entity.localPhotoUri
            val base64Evidence = capturedEvidence?.file?.let { encodeFileToBase64(it) }

            val prevHash = lsrDao.getLatestAuditLedgerEvent()?.recordHash ?: AntiTamperCrypto.GENESIS_HASH
            val canonical = AntiTamperCrypto.buildEObsCanonicalString(
                recordId = entity.observationId,
                eventType = "STATUS_UPDATED",
                capturedAt = capturedAt,
                gpsTime = gpsTime,
                lat = locationFix.latitude,
                lng = locationFix.longitude,
                accuracyMeters = locationFix.accuracyMeters,
                category = entity.typeOfFinding,
                status = newStatus,
                photoSha256 = photoHash,
                prevHash = prevHash
            )
            val recordHash = AntiTamperCrypto.sha256Hex(canonical)
            val hmacSig = SecurityNetworkClient.computeRequestSignature(recordHash, capturedAt)

            val encryptedOutbox = SecurityVault.encrypt(
                JSONObject().apply {
                    put("observationId", entity.observationId)
                    put("status", newStatus)
                    put("correctiveAction", notes)
                    put("rating", rating)
                    put("actorName", actorName)
                    put("recordHash", recordHash)
                }.toString()
            )

            // Append-Only: Never overwrite history — append new ledger event referencing same observationId
            val seqIdx = lsrDao.appendAuditLedgerEvent(
                AuditLedgerEvent(
                    recordId = entity.observationId,
                    module = "EOBS",
                    eventType = "STATUS_UPDATED",
                    lsrRuleId = entity.typeOfHazard,
                    category = entity.typeOfFinding,
                    status = newStatus,
                    actorId = actorName,
                    capturedAt = capturedAt,
                    gpsTime = gpsTime,
                    serverReceivedAt = 0L,
                    latitude = locationFix.latitude,
                    longitude = locationFix.longitude,
                    accuracyMeters = locationFix.accuracyMeters,
                    photoPath = photoPath,
                    photoSha256 = photoHash,
                    prevHash = prevHash,
                    recordHash = recordHash,
                    entryFlag = "ON_TIME",
                    encryptedPayload = encryptedOutbox,
                    hmacSignature = hmacSig,
                    isSynced = token.startsWith("demo_")
                )
            )

            val body = JSONObject().apply {
                put("action", "updateReport")
                put("observationId", entity.observationId)
                put("status", newStatus)
                put("correctiveAction", notes)
                if (rating > 0) put("rating", rating)
                put("updatedBy", actorName)
                put("capturedAt", capturedAt)
                put("gpsTime", gpsTime)
                put("latitude", locationFix.latitude)
                put("longitude", locationFix.longitude)
                put("accuracyMeters", locationFix.accuracyMeters)
                put("photoSha256", photoHash)
                put("prevHash", prevHash)
                put("recordHash", recordHash)
                if (!base64Evidence.isNullOrBlank()) {
                    put("image", base64Evidence)
                    put("mimeType", "image/jpeg")
                }
            }

            val localCloseOutPath = capturedEvidence?.file?.absolutePath ?: entity.closeOutEvidenceUrl
            val updatedLocal = entity.copy(
                status = newStatus,
                correctiveAction = notes.ifBlank { entity.correctiveAction },
                rating = if (rating > 0) rating else entity.rating,
                closeOutEvidenceUrl = localCloseOutPath,
                isSynced = token.startsWith("demo_"),
                pendingAction = if (token.startsWith("demo_")) "" else "updateReport",
                prevHash = prevHash,
                recordHash = recordHash,
                photoSha256 = photoHash,
                updatedAt = System.currentTimeMillis()
            )
            lsrDao.upsertEObsObservation(updatedLocal)

            if (token.startsWith("demo_")) {
                val demoServerTs = System.currentTimeMillis()
                lsrDao.markAuditLedgerSynced(seqIdx, demoServerTs)
                lsrDao.markEObsObservationSynced(entity.tenantKey, entity.observationId, demoServerTs)
                return@withContext Result.success(updatedLocal.copy(serverReceivedAt = demoServerTs))
            }

            val url = when (config.mode) {
                EObsGatewayMode.CLOUDFLARE_SAAS -> "${config.effectiveCloudflareUrl()}/api/gateway"
                EObsGatewayMode.OWN_GAS -> config.effectiveGasUrl()
            }
            val req = buildPostRequest(config, token, url, body)
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = parseJsonObjectSafe(raw)
                if (!resp.isSuccessful || json == null || !json.optString("status").equals("Success", true)) {
                    return@withContext Result.failure(
                        IllegalStateException(json?.optString("message", "Gagal memperbarui status (HTTP ${resp.code}).") ?: "Network error")
                    )
                }
                val serverTs = json.optLong("serverTime", System.currentTimeMillis()).takeIf { it > 0L }
                    ?: System.currentTimeMillis()
                val remoteCloseRaw = json.optString("closeOutEvidenceUrl", "").trim()
                val resolvedCloseUrl = extractDriveFileId(remoteCloseRaw)?.let {
                    if (config.mode == EObsGatewayMode.OWN_GAS) "https://lh3.googleusercontent.com/d/$it" else remoteCloseRaw
                } ?: remoteCloseRaw
                val remoteAction = json.optString("correctiveAction", "").trim()
                val synced = updatedLocal.copy(
                    correctiveAction = remoteAction.ifBlank { updatedLocal.correctiveAction },
                    closeOutEvidenceUrl = resolvedCloseUrl.ifBlank { updatedLocal.closeOutEvidenceUrl },
                    isSynced = true,
                    pendingAction = "",
                    serverReceivedAt = serverTs
                )
                lsrDao.upsertEObsObservation(synced)
                lsrDao.markAuditLedgerSynced(seqIdx, serverTs)
                Result.success(synced)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendReminder(
        config: EObsGatewayConfig,
        token: String,
        observationId: String,
        senderName: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (token.startsWith("demo_")) {
                return@withContext Result.success("Pengingat demo dikirim untuk $observationId.")
            }
            val body = JSONObject().apply {
                put("action", "sendReminder")
                put("observationId", observationId)
                put("senderName", senderName)
            }
            val url = when (config.mode) {
                EObsGatewayMode.CLOUDFLARE_SAAS -> "${config.effectiveCloudflareUrl()}/api/gateway"
                EObsGatewayMode.OWN_GAS -> config.effectiveGasUrl()
            }
            val req = buildPostRequest(config, token, url, body)
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = parseJsonObjectSafe(raw)
                if (!resp.isSuccessful || json == null || !json.optString("status").equals("Success", true)) {
                    return@withContext Result.failure(
                        IllegalStateException(json?.optString("message", "Gagal mengirim pengingat.") ?: "Network error")
                    )
                }
                Result.success(json.optString("message", "Reminder berhasil dikirim."))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun flushPendingOutbox(
        config: EObsGatewayConfig,
        token: String,
        reporter: EObsUser
    ): Int = withContext(Dispatchers.IO) {
        val tenantKey = config.tenantKey()
        val pending = lsrDao.getUnsyncedEObsObservations(tenantKey)
        var syncedCount = 0
        val url = when (config.mode) {
            EObsGatewayMode.CLOUDFLARE_SAAS -> "${config.effectiveCloudflareUrl()}/api/gateway"
            EObsGatewayMode.OWN_GAS -> config.effectiveGasUrl()
        }
        pending.forEach { item ->
            if (item.pendingAction == "newReport" && item.localPhotoUri.isNotBlank()) {
                val base64 = encodeFileToBase64(File(item.localPhotoUri))
                if (!base64.isNullOrBlank()) {
                    val res = pushNewReportPayload(config, token, item, reporter, base64)
                    if (res.isSuccess) {
                        val synced = res.getOrThrow()
                        lsrDao.upsertEObsObservation(synced)
                        lsrDao.markEObsObservationSynced(tenantKey, item.observationId, synced.serverReceivedAt)
                        syncedCount++
                    }
                }
            } else if (item.pendingAction == "updateReport" || item.pendingAction == "updateAction") {
                try {
                    val localClosePath = item.closeOutEvidenceUrl.removePrefix("file://").trim()
                    val base64Close = if (localClosePath.startsWith("/")) encodeFileToBase64(File(localClosePath)) else null
                    val body = JSONObject().apply {
                        put("action", "updateReport")
                        put("observationId", item.observationId)
                        put("status", item.status)
                        put("correctiveAction", item.correctiveAction)
                        if (item.rating > 0) put("rating", item.rating)
                        put("updatedBy", reporter.name)
                        put("capturedAt", item.capturedAt)
                        put("gpsTime", item.gpsTime)
                        put("latitude", item.latitude)
                        put("longitude", item.longitude)
                        put("accuracyMeters", item.accuracyMeters)
                        put("photoSha256", item.photoSha256)
                        put("prevHash", item.prevHash)
                        put("recordHash", item.recordHash)
                        if (!base64Close.isNullOrBlank()) {
                            put("image", base64Close)
                            put("mimeType", "image/jpeg")
                        }
                    }
                    val req = buildPostRequest(config, token, url, body)
                    client.newCall(req).execute().use { resp ->
                        val raw = resp.body?.string().orEmpty()
                        val json = parseJsonObjectSafe(raw)
                        if (resp.isSuccessful && json != null && json.optString("status").equals("Success", true)) {
                            val serverTs = json.optLong("serverTime", System.currentTimeMillis()).takeIf { it > 0L }
                                ?: System.currentTimeMillis()
                            val remoteClose = json.optString("closeOutEvidenceUrl", "").trim()
                            val remoteAction = json.optString("correctiveAction", "").trim()
                            val synced = item.copy(
                                correctiveAction = remoteAction.ifBlank { item.correctiveAction },
                                closeOutEvidenceUrl = remoteClose.ifBlank { item.closeOutEvidenceUrl },
                                isSynced = true,
                                pendingAction = "",
                                serverReceivedAt = serverTs
                            )
                            lsrDao.upsertEObsObservation(synced)
                            lsrDao.markEObsObservationSynced(tenantKey, item.observationId, serverTs)
                            syncedCount++
                        }
                    }
                } catch (_: Exception) {
                }
            }
        }
        syncedCount
    }

    private fun buildGetRequest(config: EObsGatewayConfig, token: String, url: String): Request {
        val safeUrl = SecurityNetworkClient.requireHttpsUrl(url)
        val builder = Request.Builder().url(safeUrl).get()
        if (config.mode == EObsGatewayMode.CLOUDFLARE_SAAS) {
            if (token.isNotBlank()) builder.header("Authorization", "Bearer $token")
            if (config.clientId.isNotBlank()) builder.header("X-Client-Id", config.clientId.trim())
        }
        return builder.build()
    }

    private fun buildPostRequest(
        config: EObsGatewayConfig,
        token: String,
        url: String,
        body: JSONObject
    ): Request {
        val headers = mutableMapOf<String, String>()
        if (config.mode == EObsGatewayMode.CLOUDFLARE_SAAS) {
            if (token.isNotBlank()) headers["Authorization"] = "Bearer $token"
            if (config.clientId.isNotBlank()) headers["X-Client-Id"] = config.clientId.trim()
        }
        return SecurityNetworkClient.buildSignedPostRequest(
            url = url,
            jsonBody = body.toString(),
            extraHeaders = headers
        )
    }

    private fun parseTrackerArray(tenantKey: String, raw: String): List<EObsObservationEntity>? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val arr = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val obj = parseJsonObjectSafe(trimmed) ?: return null
            if (obj.optString("status").equals("Error", true) || obj.optBoolean("ok", true).not()) {
                return null
            }
            obj.optJSONArray("data") ?: obj.optJSONArray("items") ?: return null
        }
        val out = mutableListOf<EObsObservationEntity>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            out.add(parseObservationItem(tenantKey, obj, System.currentTimeMillis() - i))
        }
        return out
    }

    private fun parseUserList(arr: JSONArray?): List<EObsUser> {
        if (arr == null) return emptyList()
        val list = mutableListOf<EObsUser>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("name", "").trim()
            if (name.isNotBlank()) {
                list.add(
                    EObsUser(
                        name = name,
                        jabatan = obj.optString("jabatan", ""),
                        company = obj.optString("company", ""),
                        isAdmin = obj.optBoolean("isAdmin", false)
                    )
                )
            }
        }
        return list
    }

    private fun parseSettings(obj: JSONObject?): EObsMasterSettings {
        if (obj == null) return EObsMasterSettings()
        fun strList(key: String, fallback: List<String> = emptyList()): List<String> {
            val arr = obj.optJSONArray(key) ?: return fallback
            val out = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val s = arr.optString(i, "").trim()
                if (s.isNotBlank()) out.add(s)
            }
            return out.ifEmpty { fallback }
        }
        return EObsMasterSettings(
            contractors = strList("contractors"),
            locations = strList("locations"),
            findingTypes = EObsMasterSettings.normalizeFindingTypes(strList("findingTypes", EObsMasterSettings.DEFAULT_FINDING_TYPES)),
            hazardTypes = strList("hazardTypes", EObsMasterSettings.DEFAULT_HAZARD_TYPES),
            severities = EObsMasterSettings.normalizeNegativeSeverities(strList("severities", EObsMasterSettings.NEGATIVE_SEVERITIES)),
            supportWhatsapp = obj.optString("supportWhatsapp", ""),
            projectStartDate = obj.optString("projectStartDate", "")
        )
    }

    private fun parseAiResult(
        obj: JSONObject,
        fallbackDesc: String,
        settings: EObsMasterSettings
    ): EObsAiAssistResult {
        val rawType = obj.optString("findingType", settings.findingTypes.firstOrNull().orEmpty())
        val normalizedType = EObsMasterSettings.normalizeSingleFindingType(rawType)
        val isPositive = EObsMasterSettings.isPositiveFindingType(normalizedType)
        val rawSev = obj.optString("severity", "")
        val normalizedSev = if (isPositive) {
            "Positive"
        } else {
            EObsMasterSettings.NEGATIVE_SEVERITIES.find { it.equals(rawSev.trim(), ignoreCase = true) } ?: "Major"
        }
        return EObsAiAssistResult(
            refinedDescription = obj.optString("refinedDescription", fallbackDesc)
                .ifBlank { fallbackDesc }
                .take(500),
            findingType = normalizedType,
            hazardType = obj.optString("hazardType", settings.hazardTypes.firstOrNull().orEmpty()),
            severity = normalizedSev,
            recommendationAction = obj.optString("recommendationAction", "").take(400)
        )
    }

    private fun encodeFileToBase64(file: File): String? {
        return try {
            if (!file.exists()) return null
            val bytes = file.readBytes()
            val baos = ByteArrayOutputStream()
            baos.write(bytes)
            Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val TAG = "EObsRepository"

        fun appendQueryParams(baseUrl: String, params: Map<String, String>): String {
            val sep = if (baseUrl.contains("?")) "&" else "?"
            val query = params.entries.joinToString("&") { (k, v) ->
                "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
            }
            return "$baseUrl$sep$query"
        }

        fun parseJsonObjectSafe(raw: String): JSONObject? {
            return try {
                val trimmed = raw.trim()
                if (trimmed.startsWith("{")) JSONObject(trimmed) else null
            } catch (_: Exception) {
                null
            }
        }

        fun extractDriveFileId(raw: String): String? {
            val s = raw.trim()
            if (s.isBlank()) return null
            Regex("[?&]id=([A-Za-z0-9_-]{15,})").find(s)?.let { return it.groupValues[1] }
            Regex("/d/([A-Za-z0-9_-]{15,})").find(s)?.let { return it.groupValues[1] }
            if (Regex("^[A-Za-z0-9_-]{20,}$").matches(s)) return s
            return null
        }

        fun resolveImageUrl(config: EObsGatewayConfig, rawUrl: String): String {
            val clean = rawUrl.trim()
            if (clean.isBlank()) return ""
            if (clean.startsWith("file://") || clean.startsWith("/data/")) return clean
            val driveId = extractDriveFileId(clean)
            return when (config.mode) {
                EObsGatewayMode.CLOUDFLARE_SAAS -> {
                    val base = config.effectiveCloudflareUrl()
                    when {
                        clean.startsWith("/api/img") -> "$base$clean"
                        driveId != null -> "$base/api/img?id=$driveId"
                        else -> clean
                    }
                }
                EObsGatewayMode.OWN_GAS -> {
                    if (driveId != null) "https://lh3.googleusercontent.com/d/$driveId" else clean
                }
            }
        }

        fun parseObservationItem(
            tenantKey: String,
            obj: JSONObject,
            fallbackTs: Long
        ): EObsObservationEntity {
            fun str(vararg keys: String): String {
                for (k in keys) {
                    val v = obj.optString(k, "").trim()
                    if (v.isNotBlank() && !v.equals("null", true)) return v
                }
                return ""
            }
            val obsId = str("Observation_ID", "observationId", "id")
                .ifBlank { "OBS-${fallbackTs}" }
            val tsText = str("Timestamp", "timestamp")
            val dateText = str("Date", "date")
            val parsedEpoch = parseFlexibleTimestamp(tsText.ifBlank { dateText }) ?: fallbackTs

            return EObsObservationEntity(
                tenantKey = tenantKey,
                observationId = obsId,
                timestampText = tsText,
                dateText = dateText,
                weekText = str("Week", "week"),
                location = str("Location", "location"),
                generalContractor = str("General_Contractor", "contractor", "generalContractor"),
                typeOfFinding = str("Type_of_Finding", "findingType", "typeOfFinding"),
                typeOfHazard = str("Type_of_Hazard", "hazardType", "typeOfHazard"),
                findingDescription = str("Finding_Description", "description", "findingDescription"),
                photoOfFindingUrl = str("Photo_of_Finding_URL", "photoUrl", "photoOfFindingUrl"),
                findingSeverity = str("Finding_Severity", "severity", "findingSeverity"),
                correctiveAction = str("Corrective_Action", "correctiveAction"),
                dueDate = str("Due_Date", "dueDate"),
                status = str("Status", "status").ifBlank { "Open" },
                closeOutEvidenceUrl = str("Close_Out_Evidence_URL", "closeOutEvidenceUrl"),
                reportedBy = str("Reported_By", "reportedBy"),
                assignedTo = str("Assigned_To", "assignedTo"),
                rating = obj.optInt("Rating", obj.optInt("rating", 0)),
                isOverdue = obj.optBoolean("isOverdue", false),
                isSynced = true,
                pendingAction = "",
                localPhotoUri = "",
                updatedAt = parsedEpoch
            )
        }

        private fun parseFlexibleTimestamp(raw: String): Long? {
            if (raw.isBlank()) return null
            val patterns = listOf(
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd HH:mm:ss",
                "yyyy-MM-dd HH:mm",
                "yyyy-MM-dd",
                "dd/MM/yyyy HH:mm:ss",
                "dd/MM/yyyy"
            )
            for (p in patterns) {
                try {
                    val sdf = SimpleDateFormat(p, Locale.US)
                    sdf.parse(raw)?.time?.let { return it }
                } catch (_: Exception) {
                }
            }
            return null
        }
    }
}
