package com.example.data

import com.example.security.SecurityNetworkClient
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

/**
 * 3-tier progressive backend path for HSSE.Tech:
 * 1. STARTER_GAS         -> Lowest cost (Google Apps Script / Code.gs + Google Sheets)
 * 2. GROWTH_CLOUDFLARE   -> Mid scale (Cloudflare SaaS Gateway when GAS hits quota limits)
 * 3. ENTERPRISE_FIREBASE -> Thousands of concurrent users (Firebase / Cloud Firestore)
 */
enum class BackendTier {
    STARTER_GAS,
    GROWTH_CLOUDFLARE,
    ENTERPRISE_FIREBASE
}

data class OnboardingUserDraft(
    val name: String,
    val email: String = "",
    val role: String = "Field PIC",
    val company: String = ""
)

enum class OnboardingValidationError {
    PROJECT_NAME_REQUIRED,
    PROJECT_CODE_REQUIRED,
    HTTPS_URL_REQUIRED,
    INVALID_HTTPS_URL,
    CLIENT_ID_REQUIRED
}

data class ProjectSetupConfig(
    val projectName: String = "",
    val projectCode: String = "",
    val backendTier: BackendTier = BackendTier.STARTER_GAS,
    val gatewayUrl: String = "",
    val clientId: String = "",
    val locations: List<String> = emptyList(),
    val companies: List<String> = emptyList(),
    val users: List<OnboardingUserDraft> = emptyList(),
    val updatedAt: Long = 0L
) {
    fun normalizedLocations(): List<String> =
        locations.map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }

    fun normalizedCompanies(): List<String> =
        companies.map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }

    fun normalizedUsers(): List<OnboardingUserDraft> =
        users
            .map {
                it.copy(
                    name = it.name.trim(),
                    email = it.email.trim(),
                    role = it.role.trim().ifBlank { "Field PIC" },
                    company = it.company.trim()
                )
            }
            .filter { it.name.isNotBlank() }
            .distinctBy { (it.email.ifBlank { it.name }).lowercase() }

    fun effectiveGatewayUrl(): String = when (backendTier) {
        BackendTier.STARTER_GAS -> gatewayUrl.trim()
        BackendTier.GROWTH_CLOUDFLARE -> gatewayUrl.trim().ifBlank { EObsGatewayConfig.DEFAULT_CLOUDFLARE_URL }.trimEnd('/')
        BackendTier.ENTERPRISE_FIREBASE -> ""
    }

    fun effectiveClientId(): String =
        clientId.trim().ifBlank { projectCode.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "") }

    fun toJsonString(): String {
        val root = JSONObject()
        root.put("projectName", projectName.trim())
        root.put("projectCode", projectCode.trim().uppercase())
        root.put("backendTier", backendTier.name)
        root.put("gatewayUrl", effectiveGatewayUrl())
        root.put("clientId", clientId.trim())
        root.put("updatedAt", updatedAt)

        val locArr = JSONArray()
        normalizedLocations().forEach { locArr.put(it) }
        root.put("locations", locArr)

        val compArr = JSONArray()
        normalizedCompanies().forEach { compArr.put(it) }
        root.put("companies", compArr)

        val userArr = JSONArray()
        normalizedUsers().forEach { user ->
            val obj = JSONObject()
            obj.put("name", user.name)
            obj.put("email", user.email)
            obj.put("role", user.role)
            obj.put("company", user.company)
            userArr.put(obj)
        }
        root.put("users", userArr)
        return root.toString()
    }

    companion object {
        val DEFAULT_SUGGESTED_LOCATIONS = listOf(
            "Main Gate",
            "Platform 04",
            "Workshop A",
            "Jetty Area",
            "Office Bldg"
        )

        val DEFAULT_SUGGESTED_COMPANIES = listOf(
            "HSSE Tech Operations",
            "PT Main Contractor",
            "PT Vendor Maintenance"
        )

        val DEFAULT_STARTER_USERS = listOf(
            OnboardingUserDraft(
                name = "Ahmad Fauzi",
                email = "ahmad.fauzi@hssetech.id",
                role = "Lead HSE Inspector",
                company = "HSSE Tech Operations"
            ),
            OnboardingUserDraft(
                name = "Eka Wijaya",
                email = "eka.wijaya@hssetech.id",
                role = "HSE Manager / Admin",
                company = "HSSE Tech Operations"
            ),
            OnboardingUserDraft(
                name = "Budi Santoso",
                email = "budi.santoso@maincon.id",
                role = "Supervisor",
                company = "PT Main Contractor"
            ),
            OnboardingUserDraft(
                name = "Citra Lestari",
                email = "citra.lestari@maincon.id",
                role = "Field PIC",
                company = "PT Main Contractor"
            ),
            OnboardingUserDraft(
                name = "Dedi Pratama",
                email = "dedi.pratama@vendor.id",
                role = "Field PIC",
                company = "PT Vendor Maintenance"
            )
        )

        val DEFAULT_ROLE_OPTIONS = listOf(
            "Lead HSE Inspector",
            "Field PIC",
            "Supervisor",
            "HSE Manager / Admin"
        )

        fun generateProjectCode(projectName: String, suffixOverride: String? = null): String {
            val words = projectName
                .trim()
                .uppercase()
                .replace(Regex("[^A-Z0-9\\s]"), " ")
                .split(Regex("\\s+"))
                .filter { it.isNotBlank() }

            val prefix = when {
                words.isEmpty() -> "HSSE"
                words.size == 1 -> words[0].take(4).padEnd(3, 'X')
                else -> words.take(4).joinToString("") { it.take(1) }.let { initials ->
                    if (initials.length < 3) (words[0].take(2) + words[1].take(2)).take(4) else initials
                }
            }

            val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
            val suffix = suffixOverride?.trim()?.uppercase()?.take(4)?.takeIf { it.isNotBlank() }
                ?: buildString {
                    repeat(4) { append(alphabet[Random.nextInt(alphabet.length)]) }
                }

            return "$prefix-$suffix"
        }

        fun validateCreateConfig(config: ProjectSetupConfig): OnboardingValidationError? {
            if (config.projectName.trim().length < 2) return OnboardingValidationError.PROJECT_NAME_REQUIRED
            if (config.projectCode.trim().length < 2) return OnboardingValidationError.PROJECT_CODE_REQUIRED
            val url = config.gatewayUrl.trim()
            return when (config.backendTier) {
                BackendTier.STARTER_GAS -> {
                    if (url.isNotBlank() && !SecurityNetworkClient.isValidHttpsUrl(url)) {
                        OnboardingValidationError.INVALID_HTTPS_URL
                    } else null
                }
                BackendTier.GROWTH_CLOUDFLARE -> {
                    val effective = config.effectiveGatewayUrl()
                    if (!SecurityNetworkClient.isValidHttpsUrl(effective)) {
                        OnboardingValidationError.INVALID_HTTPS_URL
                    } else null
                }
                BackendTier.ENTERPRISE_FIREBASE -> null
            }
        }

        fun validateJoinConfig(
            projectCode: String,
            backendTier: BackendTier,
            gatewayUrl: String,
            clientId: String
        ): OnboardingValidationError? {
            if (projectCode.trim().length < 2) return OnboardingValidationError.PROJECT_CODE_REQUIRED
            val trimmedUrl = gatewayUrl.trim()
            return when (backendTier) {
                BackendTier.STARTER_GAS -> {
                    when {
                        trimmedUrl.isBlank() -> OnboardingValidationError.HTTPS_URL_REQUIRED
                        !SecurityNetworkClient.isValidHttpsUrl(trimmedUrl) -> OnboardingValidationError.INVALID_HTTPS_URL
                        else -> null
                    }
                }
                BackendTier.GROWTH_CLOUDFLARE -> {
                    val effective = trimmedUrl.ifBlank { EObsGatewayConfig.DEFAULT_CLOUDFLARE_URL }
                    when {
                        !SecurityNetworkClient.isValidHttpsUrl(effective) -> OnboardingValidationError.INVALID_HTTPS_URL
                        clientId.trim().isBlank() && projectCode.trim().isBlank() -> OnboardingValidationError.CLIENT_ID_REQUIRED
                        else -> null
                    }
                }
                BackendTier.ENTERPRISE_FIREBASE -> null
            }
        }

        fun fromJsonString(raw: String?): ProjectSetupConfig? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val root = JSONObject(raw)
                val tier = runCatching {
                    BackendTier.valueOf(root.optString("backendTier", BackendTier.STARTER_GAS.name))
                }.getOrDefault(BackendTier.STARTER_GAS)

                val locations = buildList {
                    val arr = root.optJSONArray("locations") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        arr.optString(i).trim().takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                }
                val companies = buildList {
                    val arr = root.optJSONArray("companies") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        arr.optString(i).trim().takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                }
                val users = buildList {
                    val arr = root.optJSONArray("users") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val name = obj.optString("name").trim()
                        if (name.isBlank()) continue
                        add(
                            OnboardingUserDraft(
                                name = name,
                                email = obj.optString("email").trim(),
                                role = obj.optString("role", "Field PIC").trim().ifBlank { "Field PIC" },
                                company = obj.optString("company").trim()
                            )
                        )
                    }
                }

                ProjectSetupConfig(
                    projectName = root.optString("projectName").trim(),
                    projectCode = root.optString("projectCode").trim().uppercase(),
                    backendTier = tier,
                    gatewayUrl = root.optString("gatewayUrl").trim(),
                    clientId = root.optString("clientId").trim(),
                    locations = locations,
                    companies = companies,
                    users = users,
                    updatedAt = root.optLong("updatedAt", 0L)
                )
            }.getOrNull()
        }
    }
}
