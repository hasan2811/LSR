package com.example.security

import com.example.data.AuditLedgerEvent
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

enum class IntegrityStatus {
    VERIFIED_AUDITABLE,
    TAMPERED,
    EMPTY
}

enum class TamperReason {
    HASH_MISMATCH,
    CHAIN_BROKEN,
    PHOTO_HASH_MISMATCH,
    CLOCK_ANOMALY_GPS_DRIFT,
    CLOCK_ANOMALY_SERVER_FUTURE,
    CLOCK_ANOMALY_NON_MONOTONIC
}

data class RowVerificationResult(
    val sequenceIndex: Long,
    val rowNumber: Int,
    val recordId: String,
    val module: String,
    val eventType: String,
    val entryFlag: String,
    val capturedAt: Long,
    val gpsTime: Long,
    val serverReceivedAt: Long,
    val photoSha256: String,
    val prevHash: String,
    val storedRecordHash: String,
    val recomputedRecordHash: String,
    val isValid: Boolean,
    val failureReasons: List<TamperReason> = emptyList()
)

data class IntegrityAuditReport(
    val status: IntegrityStatus,
    val totalRows: Int,
    val verifiedRows: Int,
    val tamperedRows: Int,
    val results: List<RowVerificationResult>,
    val auditedAt: Long = System.currentTimeMillis()
)

object AntiTamperCrypto {

    const val GENESIS_HASH: String = "0000000000000000000000000000000000000000000000000000000000000000"
    const val EMPTY_PHOTO_HASH: String = "NO_PHOTO"
    const val MAX_GPS_CLOCK_DRIFT_MS: Long = 5L * 60_000L
    const val MAX_SERVER_FUTURE_SKEW_MS: Long = 2L * 60_000L

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun sha256Hex(input: String): String = sha256Hex(input.toByteArray(Charsets.UTF_8))

    fun sha256File(file: File): String? {
        if (!file.exists() || !file.isFile) return null
        val md = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
        file.inputStream().use { input ->
            var read = input.read(buffer)
            while (read != -1) {
                md.update(buffer, 0, read)
                read = input.read(buffer)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun hmacSha256Hex(secret: String, data: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(data.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    fun formatGeoTuple(lat: Double, lng: Double, accuracyMeters: Float): String {
        return String.format(Locale.US, "%.6f,%.6f,%.1f", lat, lng, accuracyMeters)
    }

    /**
     * Canonical format for e.Obs (UA/UC):
     * record_id | event_type | captured_at | gps_time | lat,lng,acc | category | status | photo_sha256 | prev_hash
     */
    fun buildEObsCanonicalString(
        recordId: String,
        eventType: String,
        capturedAt: Long,
        gpsTime: Long,
        lat: Double,
        lng: Double,
        accuracyMeters: Float,
        category: String,
        status: String,
        photoSha256: String,
        prevHash: String
    ): String {
        val normalizedPhotoHash = photoSha256.ifBlank { EMPTY_PHOTO_HASH }
        val geo = formatGeoTuple(lat, lng, accuracyMeters)
        return listOf(
            recordId.trim(),
            eventType.trim(),
            capturedAt.toString(),
            gpsTime.toString(),
            geo,
            category.trim(),
            status.trim(),
            normalizedPhotoHash.trim(),
            prevHash.trim()
        ).joinToString(" | ")
    }

    /**
     * Canonical format for LSR (Life-Saving Rules):
     * record_id | lsr_rule_id | check_result | inspector_id | captured_at | gps_time | lat,lng,acc | photo_sha256 | prev_hash
     */
    fun buildLsrCanonicalString(
        recordId: String,
        lsrRuleId: String,
        checkResult: String,
        inspectorId: String,
        capturedAt: Long,
        gpsTime: Long,
        lat: Double,
        lng: Double,
        accuracyMeters: Float,
        photoSha256: String,
        prevHash: String
    ): String {
        val normalizedPhotoHash = photoSha256.ifBlank { EMPTY_PHOTO_HASH }
        val geo = formatGeoTuple(lat, lng, accuracyMeters)
        return listOf(
            recordId.trim(),
            lsrRuleId.trim(),
            checkResult.trim(),
            inspectorId.trim(),
            capturedAt.toString(),
            gpsTime.toString(),
            geo,
            normalizedPhotoHash.trim(),
            prevHash.trim()
        ).joinToString(" | ")
    }

    fun computeRecordHashForEvent(event: AuditLedgerEvent): String {
        val canonical = if (event.module.equals("EOBS", ignoreCase = true)) {
            buildEObsCanonicalString(
                recordId = event.recordId,
                eventType = event.eventType,
                capturedAt = event.capturedAt,
                gpsTime = event.gpsTime,
                lat = event.latitude,
                lng = event.longitude,
                accuracyMeters = event.accuracyMeters,
                category = event.category,
                status = event.status,
                photoSha256 = event.photoSha256,
                prevHash = event.prevHash
            )
        } else {
            buildLsrCanonicalString(
                recordId = event.recordId,
                lsrRuleId = event.lsrRuleId.ifBlank { event.eventType },
                checkResult = event.status,
                inspectorId = event.actorId,
                capturedAt = event.capturedAt,
                gpsTime = event.gpsTime,
                lat = event.latitude,
                lng = event.longitude,
                accuracyMeters = event.accuracyMeters,
                photoSha256 = event.photoSha256,
                prevHash = event.prevHash
            )
        }
        return sha256Hex(canonical)
    }

    /**
     * End-to-End Audit Verification ("Verify Integrity"):
     * 1. Recomputes record_hash from canonical fields and checks against stored recordHash.
     * 2. Validates prevHash linkage starting from GENESIS_HASH.
     * 3. Compares capturedAt, gpsTime, and serverReceivedAt for backdate/time anomalies.
     * 4. Recomputes photo_sha256 from local photo file when available.
     */
    fun verifyLedgerChain(
        events: List<AuditLedgerEvent>,
        localPhotoHashResolver: (AuditLedgerEvent) -> String? = { event ->
            if (event.photoPath.isNotBlank()) sha256File(File(event.photoPath)) else null
        }
    ): IntegrityAuditReport {
        val sorted = events.sortedBy { it.sequenceIndex }
        if (sorted.isEmpty()) {
            return IntegrityAuditReport(
                status = IntegrityStatus.EMPTY,
                totalRows = 0,
                verifiedRows = 0,
                tamperedRows = 0,
                results = emptyList()
            )
        }

        val results = mutableListOf<RowVerificationResult>()
        var expectedPrevHash = GENESIS_HASH
        var prevCapturedAt = 0L

        sorted.forEachIndexed { idx, event ->
            val reasons = mutableListOf<TamperReason>()
            if (event.prevHash != expectedPrevHash) {
                reasons.add(TamperReason.CHAIN_BROKEN)
            }
            val recomputed = computeRecordHashForEvent(event)
            if (!recomputed.equals(event.recordHash, ignoreCase = false)) {
                reasons.add(TamperReason.HASH_MISMATCH)
            }
            if (event.gpsTime > 0L && abs(event.capturedAt - event.gpsTime) > MAX_GPS_CLOCK_DRIFT_MS) {
                reasons.add(TamperReason.CLOCK_ANOMALY_GPS_DRIFT)
            }
            if (event.serverReceivedAt > 0L && event.capturedAt > event.serverReceivedAt + MAX_SERVER_FUTURE_SKEW_MS) {
                reasons.add(TamperReason.CLOCK_ANOMALY_SERVER_FUTURE)
            }
            if (prevCapturedAt > 0L && event.capturedAt < prevCapturedAt) {
                reasons.add(TamperReason.CLOCK_ANOMALY_NON_MONOTONIC)
            }
            if (event.photoSha256.isNotBlank() && event.photoSha256 != EMPTY_PHOTO_HASH) {
                val actualPhotoHash = localPhotoHashResolver(event)
                if (actualPhotoHash != null && !actualPhotoHash.equals(event.photoSha256, ignoreCase = false)) {
                    reasons.add(TamperReason.PHOTO_HASH_MISMATCH)
                }
            }

            results.add(
                RowVerificationResult(
                    sequenceIndex = event.sequenceIndex,
                    rowNumber = idx + 1,
                    recordId = event.recordId,
                    module = event.module,
                    eventType = event.eventType,
                    entryFlag = event.entryFlag,
                    capturedAt = event.capturedAt,
                    gpsTime = event.gpsTime,
                    serverReceivedAt = event.serverReceivedAt,
                    photoSha256 = event.photoSha256,
                    prevHash = event.prevHash,
                    storedRecordHash = event.recordHash,
                    recomputedRecordHash = recomputed,
                    isValid = reasons.isEmpty(),
                    failureReasons = reasons
                )
            )
            expectedPrevHash = event.recordHash
            prevCapturedAt = event.capturedAt
        }

        val verified = results.count { it.isValid }
        val tampered = results.size - verified
        return IntegrityAuditReport(
            status = if (tampered == 0) IntegrityStatus.VERIFIED_AUDITABLE else IntegrityStatus.TAMPERED,
            totalRows = results.size,
            verifiedRows = verified,
            tamperedRows = tampered,
            results = results
        )
    }
}
