package com.example.data

import androidx.room.Entity
import androidx.room.Index
import kotlin.math.roundToInt

enum class EObsGatewayMode {
    CLOUDFLARE_SAAS,
    OWN_GAS
}

data class EObsGatewayConfig(
    val mode: EObsGatewayMode = EObsGatewayMode.CLOUDFLARE_SAAS,
    val cloudflareUrl: String = DEFAULT_CLOUDFLARE_URL,
    val clientId: String = "",
    val ownGasUrl: String = "",
    val ownTrackerGasUrl: String = "",
    val groqApiKey: String = ""
) {
    fun effectiveCloudflareUrl(): String = cloudflareUrl.trim().ifBlank { DEFAULT_CLOUDFLARE_URL }.trimEnd('/')

    fun effectiveGasUrl(): String = ownGasUrl.trim()

    fun effectiveTrackerUrl(): String = ownTrackerGasUrl.trim().ifBlank { ownGasUrl.trim() }

    fun tenantKey(): String = when (mode) {
        EObsGatewayMode.CLOUDFLARE_SAAS -> "cf:${clientId.trim().lowercase().ifBlank { "default" }}"
        EObsGatewayMode.OWN_GAS -> "gas:${ownGasUrl.trim().lowercase().hashCode()}"
    }

    fun isConfiguredForLogin(): Boolean = when (mode) {
        EObsGatewayMode.CLOUDFLARE_SAAS -> effectiveCloudflareUrl().startsWith("https://", ignoreCase = true) && clientId.isNotBlank()
        EObsGatewayMode.OWN_GAS -> ownGasUrl.trim().startsWith("https://", ignoreCase = true)
    }

    companion object {
        const val DEFAULT_CLOUDFLARE_URL = "https://app.hsse.tech"
    }
}

data class EObsUser(
    val name: String,
    val jabatan: String = "",
    val company: String = "",
    val isAdmin: Boolean = false,
    val photoUrl: String = ""
)

data class EObsMasterSettings(
    val contractors: List<String> = emptyList(),
    val locations: List<String> = emptyList(),
    val findingTypes: List<String> = DEFAULT_FINDING_TYPES,
    val hazardTypes: List<String> = DEFAULT_HAZARD_TYPES,
    val severities: List<String> = DEFAULT_SEVERITIES,
    val supportWhatsapp: String = "",
    val projectStartDate: String = ""
) {
    companion object {
        val DEFAULT_FINDING_TYPES = listOf(
            "Unsafe Action",
            "Unsafe Condition",
            "Nearmiss",
            "Safe Action",
            "Safe Condition"
        )
        val DEFAULT_HAZARD_TYPES = listOf(
            "Working at Height",
            "Lifting Operations",
            "Hot Work",
            "Electrical",
            "Confined Space",
            "Housekeeping",
            "PPE",
            "Other"
        )
        val NEGATIVE_SEVERITIES = listOf(
            "Minor",
            "Major",
            "Serious"
        )
        val DEFAULT_SEVERITIES = NEGATIVE_SEVERITIES

        fun isPositiveFindingType(type: String): Boolean {
            val t = type.trim().lowercase()
            if (t.isBlank()) return false
            return t == "safe action" ||
                t == "safe condition" ||
                t.startsWith("safe ") ||
                t.contains("positive")
        }

        fun isNegativeFindingType(type: String): Boolean =
            type.isNotBlank() && !isPositiveFindingType(type)

        fun normalizeFindingTypes(remoteTypes: List<String>): List<String> {
            if (remoteTypes.isEmpty()) return DEFAULT_FINDING_TYPES
            val hasSafeSplit = remoteTypes.any { it.equals("Safe Action", ignoreCase = true) } &&
                remoteTypes.any { it.equals("Safe Condition", ignoreCase = true) }
            if (hasSafeSplit) {
                return remoteTypes.map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
            }
            val mapped = remoteTypes.flatMap { raw ->
                when (raw.trim().lowercase()) {
                    "positive observation" -> listOf("Safe Action", "Safe Condition")
                    "unsafe act" -> listOf("Unsafe Action")
                    "near miss" -> listOf("Nearmiss")
                    else -> listOf(raw.trim())
                }
            }.filter { it.isNotBlank() }
            val merged = (DEFAULT_FINDING_TYPES + mapped).distinctBy { it.lowercase() }
            return merged.ifEmpty { DEFAULT_FINDING_TYPES }
        }

        fun normalizeSingleFindingType(rawType: String): String {
            return when (rawType.trim().lowercase()) {
                "unsafe act", "unsafe action" -> "Unsafe Action"
                "unsafe condition" -> "Unsafe Condition"
                "near miss", "nearmiss" -> "Nearmiss"
                "safe action" -> "Safe Action"
                "safe condition" -> "Safe Condition"
                "positive observation" -> "Safe Action"
                else -> rawType.trim().ifBlank { DEFAULT_FINDING_TYPES.first() }
            }
        }

        fun normalizeNegativeSeverities(remoteSeverities: List<String>): List<String> {
            val filtered = remoteSeverities
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.contains("positive", ignoreCase = true) && !it.equals("safe", ignoreCase = true) }
                .distinctBy { it.lowercase() }
            return filtered.ifEmpty { NEGATIVE_SEVERITIES }
        }
    }
}

data class EObsAiAssistResult(
    val refinedDescription: String,
    val findingType: String,
    val hazardType: String,
    val severity: String,
    val recommendationAction: String
)

data class EObsTrackerStats(
    val totalRecords: Int = 0,
    val positiveCount: Int = 0,
    val openCount: Int = 0,
    val inProgressCount: Int = 0,
    val closedCount: Int = 0,
    val overdueCount: Int = 0,
    val totalNegative: Int = 0,
    val closeOutRate: Int = 0,
    val openRate: Int = 0,
    val byContractor: Map<String, Int> = emptyMap(),
    val byLocation: Map<String, Int> = emptyMap(),
    val bySeverity: Map<String, Int> = emptyMap(),
    val byFindingType: Map<String, Int> = emptyMap()
) {
    companion object {
        fun isSameCompany(companyA: String, companyB: String): Boolean {
            val a = normalizeCompany(companyA)
            val b = normalizeCompany(companyB)
            if (a.isBlank() || b.isBlank()) return false
            if (a == b) return true
            val strippedA = a.removePrefix("pt ").removePrefix("cv ").trim()
            val strippedB = b.removePrefix("pt ").removePrefix("cv ").trim()
            if (strippedA.isNotBlank() && strippedA == strippedB) return true
            return strippedA.length >= 3 && strippedB.length >= 3 &&
                (strippedA.contains(strippedB) || strippedB.contains(strippedA))
        }

        private fun normalizeCompany(raw: String): String {
            return raw.lowercase()
                .replace(".", " ")
                .replace(",", " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        fun normalizePersonName(raw: String): String {
            return raw.substringBefore(" (")
                .substringBefore(" - ")
                .trim()
                .lowercase()
                .replace(Regex("\\s+"), " ")
        }

        fun isSamePerson(personA: String, personB: String): Boolean {
            val a = normalizePersonName(personA)
            val b = normalizePersonName(personB)
            if (a.isBlank() || b.isBlank()) return false
            return a == b
        }

        fun findingTypeShortCode(findingType: String): String {
            val f = findingType.trim().lowercase()
            return when {
                f.contains("unsafe condition") -> "UC"
                f.contains("unsafe act") -> "UA"
                f.contains("near") -> "NM"
                f.contains("safe condition") -> "SC"
                f.contains("safe act") || f.contains("positive") || f.contains("positif") -> "SA"
                else -> findingType.trim().take(2).uppercase().ifBlank { "OB" }
            }
        }

        fun canUserTakeEObsAction(obs: EObsObservationEntity, currentUserName: String): Boolean {
            val st = obs.status.trim()
            val isOpen = st.isBlank() || st.equals("Open", ignoreCase = true)
            if (!isOpen) return false
            if (currentUserName.isBlank()) return false
            return isSamePerson(currentUserName, obs.assignedTo)
        }

        fun canUserConfirmCloseEObs(obs: EObsObservationEntity, currentUserName: String): Boolean {
            if (!obs.status.trim().equals("In Progress", ignoreCase = true)) return false
            if (currentUserName.isBlank()) return false
            return isSamePerson(currentUserName, obs.reportedBy)
        }

        fun canUserReopenEObs(obs: EObsObservationEntity, currentUserName: String): Boolean {
            if (currentUserName.isBlank()) return false
            if (!isSamePerson(currentUserName, obs.reportedBy)) return false
            val st = obs.status.trim()
            if (st.equals("In Progress", ignoreCase = true)) return true
            return st.equals("Closed", ignoreCase = true) && !EObsMasterSettings.isPositiveFindingType(obs.typeOfFinding)
        }

        fun computeTrackerStats(items: List<EObsObservationEntity>): EObsTrackerStats {
            if (items.isEmpty()) return EObsTrackerStats()
            var positiveCount = 0
            var openCount = 0
            var inProgressCount = 0
            var closedCount = 0
            var overdueCount = 0

            val byContractor = linkedMapOf<String, Int>()
            val byLocation = linkedMapOf<String, Int>()
            val bySeverity = linkedMapOf<String, Int>()
            val byFindingType = linkedMapOf<String, Int>()

            items.forEach { item ->
                val findingType = item.typeOfFinding.trim().ifBlank { "Other" }
                val severity = item.findingSeverity.trim().ifBlank { "Minor" }
                val contractor = item.generalContractor.trim().ifBlank { "Unassigned" }
                val location = item.location.trim().ifBlank { "Unknown" }

                byFindingType[findingType] = (byFindingType[findingType] ?: 0) + 1
                bySeverity[severity] = (bySeverity[severity] ?: 0) + 1
                byContractor[contractor] = (byContractor[contractor] ?: 0) + 1
                byLocation[location] = (byLocation[location] ?: 0) + 1

                val isPositive = EObsMasterSettings.isPositiveFindingType(findingType) ||
                    severity.contains("positive", ignoreCase = true) ||
                    severity.equals("Safe", ignoreCase = true)
                if (isPositive) {
                    positiveCount++
                } else {
                    if (item.status.equals("Closed", ignoreCase = true)) {
                        closedCount++
                    } else {
                        openCount++
                        if (item.status.equals("In Progress", ignoreCase = true)) {
                            inProgressCount++
                        }
                        if (item.isOverdue) {
                            overdueCount++
                        }
                    }
                }
            }

            val totalNegative = openCount + closedCount
            val closeOutRate = if (totalNegative > 0) {
                ((closedCount * 100.0) / totalNegative).roundToInt().coerceIn(0, 100)
            } else {
                0
            }
            val openRate = if (totalNegative > 0) 100 - closeOutRate else 0

            return EObsTrackerStats(
                totalRecords = items.size,
                positiveCount = positiveCount,
                openCount = openCount,
                inProgressCount = inProgressCount,
                closedCount = closedCount,
                overdueCount = overdueCount,
                totalNegative = totalNegative,
                closeOutRate = closeOutRate,
                openRate = openRate,
                byContractor = byContractor.entries.sortedByDescending { it.value }.associate { it.key to it.value },
                byLocation = byLocation.entries.sortedByDescending { it.value }.associate { it.key to it.value },
                bySeverity = bySeverity,
                byFindingType = byFindingType
            )
        }
    }
}

@Entity(
    tableName = "eobs_observations",
    primaryKeys = ["tenantKey", "observationId"],
    indices = [
        Index(value = ["tenantKey", "updatedAt"], name = "idx_eobs_tenant_ts"),
        Index(value = ["tenantKey", "isSynced"], name = "idx_eobs_sync")
    ]
)
data class EObsObservationEntity(
    val tenantKey: String,
    val observationId: String,
    val timestampText: String = "",
    val dateText: String = "",
    val weekText: String = "",
    val location: String = "",
    val generalContractor: String = "",
    val typeOfFinding: String = "",
    val typeOfHazard: String = "",
    val findingDescription: String = "",
    val photoOfFindingUrl: String = "",
    val findingSeverity: String = "",
    val correctiveAction: String = "",
    val dueDate: String = "",
    val status: String = "Open",
    val closeOutEvidenceUrl: String = "",
    val reportedBy: String = "",
    val assignedTo: String = "",
    val rating: Int = 0,
    val isOverdue: Boolean = false,
    val isSynced: Boolean = true,
    val pendingAction: String = "",
    val localPhotoUri: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val capturedAt: Long = updatedAt,
    val gpsTime: Long = 0L,
    val serverReceivedAt: Long = 0L,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Float = 0f,
    val photoSha256: String = "",
    val prevHash: String = "",
    val recordHash: String = "",
    val entryFlag: String = "ON_TIME",
    val incidentDate: String = "",
    val lateEntryReason: String = ""
)
