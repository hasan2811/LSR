package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import com.example.security.AntiTamperCrypto
import com.example.security.IntegrityAuditReport
import com.example.security.LocationCheckResult
import com.example.security.LocationGuard
import com.example.security.SecurityNetworkClient
import com.example.security.SecurityVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.UUID

enum class AppNavTab {
    FEED, DASHBOARD, LSR_RECAP, TRACKER, INTEGRITY, EOBS, FINDINGS, SETTINGS
}

enum class FeedModule {
    LSR, EOBS
}

enum class SettingsSection {
    HUB, PROFILE, MODULES, CLOUD, NOTIFICATIONS, SUPPORT, ABOUT
}

data class PagedFindingsUiState(
    val items: List<FindingItem> = emptyList(),
    val isInitialLoading: Boolean = true,
    val isAppending: Boolean = false,
    val appendError: String? = null,
    val endReached: Boolean = false,
    val searchQuery: String = "",
    val statusFilter: String = "ALL"
)

data class PagedFeedUiState(
    val isFeedAppending: Boolean = false,
    val feedAppendError: String? = null,
    val feedEndReached: Boolean = false,
    val isNotifAppending: Boolean = false,
    val notifAppendError: String? = null,
    val notifEndReached: Boolean = false
)

class LsrViewModel(application: Application) : AndroidViewModel(application) {

    private val sharedPrefs = application.getSharedPreferences("lsr_prefs", Context.MODE_PRIVATE)
    private val authPrefs = application.getSharedPreferences("lsr_auth_prefs", Context.MODE_PRIVATE)
    private val database = AppDatabase.getDatabase(application)
    private val repository = LsrRepository(database.lsrDao())
    private val eobsRepository = EObsRepository(database.lsrDao())
    val checklistStore = CustomChecklistStore(application)
    val authManager = FirebaseAuthManager(application)
    val firestoreManager = FirestoreManager(application)

    // First-Time "Get Started" Workspace Onboarding State
    private val _projectSetupConfig = MutableStateFlow(
        ProjectSetupConfig.fromJsonString(sharedPrefs.getString("project_setup_config", null))
    )
    val projectSetupConfig: StateFlow<ProjectSetupConfig?> = _projectSetupConfig.asStateFlow()

    private val _activeBackendTier = MutableStateFlow(
        _projectSetupConfig.value?.backendTier ?: when {
            sharedPrefs.getBoolean("is_firebase_sync_enabled", false) -> BackendTier.ENTERPRISE_FIREBASE
            sharedPrefs.getString("eobs_gateway_mode", "") == EObsGatewayMode.CLOUDFLARE_SAAS.name &&
                !sharedPrefs.getString("eobs_client_id", "").isNullOrBlank() -> BackendTier.GROWTH_CLOUDFLARE
            else -> BackendTier.STARTER_GAS
        }
    )
    val activeBackendTier: StateFlow<BackendTier> = _activeBackendTier.asStateFlow()

    // Firestore + Google Sheet "user" Directory & Projects (Strictly isolated by activeBackendTier)
    private val _gasUsers = MutableStateFlow<List<FirestoreUser>>(emptyList())

    val firestoreUsers: StateFlow<List<FirestoreUser>> = combine(
        firestoreManager.users,
        _gasUsers,
        _activeBackendTier
    ) { fUsers, gUsers, tier ->
        if (tier == BackendTier.ENTERPRISE_FIREBASE) mergeDirectoryUsers(fUsers, gUsers) else gUsers
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val firestoreProjects: StateFlow<List<FirestoreProject>> = combine(
        firestoreManager.projects,
        _activeBackendTier
    ) { fProjects, tier ->
        if (tier == BackendTier.ENTERPRISE_FIREBASE) fProjects else emptyList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _hasCompletedOnboarding = MutableStateFlow(
        sharedPrefs.getBoolean("onboarding_completed", authManager.currentUser.value != null)
    )
    val hasCompletedOnboarding: StateFlow<Boolean> = _hasCompletedOnboarding.asStateFlow()

    private val _showGetStarted = MutableStateFlow(
        !sharedPrefs.getBoolean("onboarding_completed", authManager.currentUser.value != null)
    )
    val showGetStarted: StateFlow<Boolean> = _showGetStarted.asStateFlow()

    val activeProject: StateFlow<FirestoreProject?> = combine(
        firestoreManager.activeProject,
        _projectSetupConfig,
        _activeBackendTier
    ) { fsProj, setupCfg, tier ->
        when {
            tier != BackendTier.ENTERPRISE_FIREBASE -> {
                setupCfg?.takeIf { it.projectCode.isNotBlank() }?.let { cfg ->
                    FirestoreProject(
                        id = cfg.projectCode.lowercase(),
                        name = cfg.projectName.ifBlank { cfg.projectCode },
                        code = cfg.projectCode,
                        isOpen = true,
                        customCompanies = cfg.normalizedCompanies(),
                        customLocations = cfg.normalizedLocations()
                    )
                }
            }
            setupCfg != null && setupCfg.projectCode.isNotBlank() &&
                (fsProj == null || fsProj.code.equals(setupCfg.projectCode, ignoreCase = true)) -> {
                FirestoreProject(
                    id = setupCfg.projectCode.lowercase(),
                    name = setupCfg.projectName.ifBlank { fsProj?.name ?: "HSE Project" },
                    code = setupCfg.projectCode,
                    isOpen = true,
                    customCompanies = setupCfg.normalizedCompanies().ifEmpty { fsProj?.customCompanies.orEmpty() },
                    customLocations = setupCfg.normalizedLocations().ifEmpty { fsProj?.customLocations.orEmpty() },
                    totalFindings = fsProj?.totalFindings ?: 0,
                    openFindings = fsProj?.openFindings ?: 0,
                    closedFindings = fsProj?.closedFindings ?: 0
                )
            }
            else -> fsProj
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Dashboard Perspective / Role Filter
    private val _dashboardPerspective = MutableStateFlow(DashboardPerspective.ALL)
    val dashboardPerspective: StateFlow<DashboardPerspective> = _dashboardPerspective.asStateFlow()

    fun setDashboardPerspective(perspective: DashboardPerspective) {
        _dashboardPerspective.value = perspective
    }

    // Debounced User Search in Circle
    private val _userSearchQuery = MutableStateFlow("")
    val userSearchQuery: StateFlow<String> = _userSearchQuery.asStateFlow()

    fun setUserSearchQuery(query: String) {
        _userSearchQuery.value = query
    }

    // Circle Members (Strict project isolation, includes Sheet 'user' directory when open)
    val circleUsersFlow: StateFlow<List<FirestoreUser>> = combine(
        firestoreUsers,
        activeProject
    ) { users, activeProj ->
        val projId = activeProj?.id ?: ""
        if (projId.isBlank() || activeProj?.isOpen == true) {
            users
        } else {
            users.filter { u ->
                (activeProj?.memberUids?.contains(u.uid) == true) ||
                activeProj?.ownerUid == u.uid ||
                u.projectIds.contains(projId)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Debounced Searched Users Flow (300ms debounce)
    @OptIn(FlowPreview::class)
    val searchedCircleUsers: StateFlow<List<FirestoreUser>> = _userSearchQuery
        .debounce(300)
        .combine(circleUsersFlow) { query, circleUsers ->
            val clean = query.trim().lowercase()
            if (clean.isBlank()) {
                circleUsers
            } else {
                circleUsers.filter { u ->
                    u.displayName.lowercase().contains(clean) ||
                    u.email.lowercase().contains(clean) ||
                    u.position.lowercase().contains(clean) ||
                    u.company.lowercase().contains(clean)
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())



    // Current Navigation Tab & Unified Feed Module (Default: Activity with e.Obs context form)
    private val _currentTab = MutableStateFlow(AppNavTab.FEED)
    val currentTab: StateFlow<AppNavTab> = _currentTab.asStateFlow()

    private val _activeFeedModule = MutableStateFlow(FeedModule.EOBS)
    val activeFeedModule: StateFlow<FeedModule> = _activeFeedModule.asStateFlow()

    private val _isCreatingEObs = MutableStateFlow(false)
    val isCreatingEObs: StateFlow<Boolean> = _isCreatingEObs.asStateFlow()

    private val _eobsShowTracker = MutableStateFlow(false)
    val eobsShowTracker: StateFlow<Boolean> = _eobsShowTracker.asStateFlow()

    // Firebase Auth State
    val currentUser: StateFlow<UserProfile?> = authManager.currentUser
    private val _isAuthLoading = MutableStateFlow(false)
    val isAuthLoading: StateFlow<Boolean> = _isAuthLoading.asStateFlow()

    private val _authErrorMessage = MutableStateFlow<String?>(null)
    val authErrorMessage: StateFlow<String?> = _authErrorMessage.asStateFlow()

    // Language state
    private val _appLanguage = MutableStateFlow(
        if (sharedPrefs.getString("app_lang", "id") == "en") AppLanguage.EN else AppLanguage.ID
    )
    val appLanguage: StateFlow<AppLanguage> = _appLanguage.asStateFlow()

    // Dynamic Checklist items (Standard or Custom imported)
    val checklistItems: StateFlow<List<LsrItem>> = checklistStore.currentChecklist

    // Modular Checklist Filtering (Applicable Work Activities in specific Area)
    private val _selectedCategories = MutableStateFlow<Set<String>>(emptySet())
    val selectedCategories: StateFlow<Set<String>> = _selectedCategories.asStateFlow()

    val availableCategories: StateFlow<List<String>> = checklistItems.map { items ->
        items.map { it.category }.distinct()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredChecklistItems: StateFlow<List<LsrItem>> = combine(checklistItems, _selectedCategories) { items, selectedCats ->
        if (selectedCats.isEmpty()) {
            items
        } else {
            items.filter { selectedCats.contains(it.category) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Inspector Details & Profile
    private val _inspectorName = MutableStateFlow(sharedPrefs.getString("inspector_name", "") ?: "")
    val inspectorName: StateFlow<String> = _inspectorName.asStateFlow()

    private val _area = MutableStateFlow(sharedPrefs.getString("area_name", "") ?: "")
    val area: StateFlow<String> = _area.asStateFlow()

    private val _inspectionCompany = MutableStateFlow(sharedPrefs.getString("lsr_inspection_company", "") ?: "")
    val inspectionCompany: StateFlow<String> = _inspectionCompany.asStateFlow()

    private val _companyName = MutableStateFlow(sharedPrefs.getString("company_name", "HSSE Tech Operations") ?: "HSSE Tech Operations")
    val companyName: StateFlow<String> = _companyName.asStateFlow()

    private val _inspectorRole = MutableStateFlow(sharedPrefs.getString("inspector_role", "Lead HSE Inspector") ?: "Lead HSE Inspector")
    val inspectorRole: StateFlow<String> = _inspectorRole.asStateFlow()

    private val _inspectorCert = MutableStateFlow(sharedPrefs.getString("inspector_cert", "NEBOSH / AK3 Umum / OSHA 30") ?: "NEBOSH / AK3 Umum / OSHA 30")
    val inspectorCert: StateFlow<String> = _inspectorCert.asStateFlow()

    // Cloud Integration Settings (Clean start: configured via Get Started or Cloud Settings, HTTPS TLS 1.3 only)
    private val _scriptUrl = MutableStateFlow(
        sharedPrefs.getString("script_url", "")
            ?.trim()
            ?.takeIf { SecurityNetworkClient.isValidHttpsUrl(it) }
            ?: ""
    )
    val scriptUrl: StateFlow<String> = _scriptUrl.asStateFlow()

    private val _isGasSyncEnabled = MutableStateFlow(sharedPrefs.getBoolean("is_gas_sync_enabled", false))
    val isGasEnabled: StateFlow<Boolean> = _isGasSyncEnabled.asStateFlow()

    private val _isDatabaseAdminUnlocked = MutableStateFlow(false)
    val isDatabaseAdminUnlocked: StateFlow<Boolean> = _isDatabaseAdminUnlocked.asStateFlow()

    private val _firebaseUrl = MutableStateFlow(
        sharedPrefs.getString("firebase_url", "") ?: ""
    )
    val firebaseUrl: StateFlow<String> = _firebaseUrl.asStateFlow()

    private val _isFirebaseSyncEnabled = MutableStateFlow(sharedPrefs.getBoolean("is_firebase_sync_enabled", false))
    val isFirebaseEnabled: StateFlow<Boolean> = _isFirebaseSyncEnabled.asStateFlow()

    // Centralized Settings Navigation & Preferences
    private val _settingsSection = MutableStateFlow(SettingsSection.HUB)
    val settingsSection: StateFlow<SettingsSection> = _settingsSection.asStateFlow()

    private val _notifPicAlerts = MutableStateFlow(sharedPrefs.getBoolean("notif_pic_alerts", true))
    val notifPicAlerts: StateFlow<Boolean> = _notifPicAlerts.asStateFlow()

    private val _notifCriticalAlerts = MutableStateFlow(sharedPrefs.getBoolean("notif_critical_alerts", true))
    val notifCriticalAlerts: StateFlow<Boolean> = _notifCriticalAlerts.asStateFlow()

    private val _notifDraftReminder = MutableStateFlow(sharedPrefs.getBoolean("notif_draft_reminder", true))
    val notifDraftReminder: StateFlow<Boolean> = _notifDraftReminder.asStateFlow()

    private val _hapticFeedbackEnabled = MutableStateFlow(sharedPrefs.getBoolean("haptic_feedback_enabled", true))
    val hapticFeedbackEnabled: StateFlow<Boolean> = _hapticFeedbackEnabled.asStateFlow()

    private val _appThemeMode = MutableStateFlow(
        when (sharedPrefs.getString("app_theme_mode", "SYSTEM")) {
            "LIGHT" -> AppThemeMode.LIGHT
            "DARK" -> AppThemeMode.DARK
            else -> AppThemeMode.SYSTEM
        }
    )
    val appThemeMode: StateFlow<AppThemeMode> = _appThemeMode.asStateFlow()

    private val _feedFilterCriteria = MutableStateFlow(ActivityFilterCriteria())
    val feedFilterCriteria: StateFlow<ActivityFilterCriteria> = _feedFilterCriteria.asStateFlow()

    private val _findingsFilterCriteria = MutableStateFlow(ActivityFilterCriteria())
    val findingsFilterCriteria: StateFlow<ActivityFilterCriteria> = _findingsFilterCriteria.asStateFlow()

    // Inspection Survey State
    private val _isInspecting = MutableStateFlow(false)
    val isInspecting: StateFlow<Boolean> = _isInspecting.asStateFlow()

    private val _currentIndex = MutableStateFlow(0)
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    // Active answers (Mapped by Question ID)
    private val _activeAnswers = MutableStateFlow<Map<String, AnswerData>>(emptyMap())
    val activeAnswers: StateFlow<Map<String, AnswerData>> = _activeAnswers.asStateFlow()

    // Optional CameraX evidence photos attached per LSR Question ID
    private val _activeAnswerPhotos = MutableStateFlow<Map<String, CapturedEvidenceResult>>(emptyMap())
    val activeAnswerPhotos: StateFlow<Map<String, CapturedEvidenceResult>> = _activeAnswerPhotos.asStateFlow()

    // Cursor-Based Pagination for Feed Audits & Notifications (L1 capped at 250 items)
    private val _feedSummaries = MutableStateFlow<List<InspectionSummary>>(emptyList())
    val feedSummaries: StateFlow<List<InspectionSummary>> = _feedSummaries.asStateFlow()

    private val _notificationsWindow = MutableStateFlow<List<AppNotification>>(emptyList())
    val notificationsWindow: StateFlow<List<AppNotification>> = _notificationsWindow.asStateFlow()

    private val _pagedFeedState = MutableStateFlow(PagedFeedUiState())
    val pagedFeedState: StateFlow<PagedFeedUiState> = _pagedFeedState.asStateFlow()

    private var feedCursor: KeysetCursor? = null
    private var notifCursor: KeysetCursor? = null
    private var feedAppendJob: Job? = null
    private var notifAppendJob: Job? = null

    val totalAuditsCount: StateFlow<Int> = repository.totalInspectionCountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val dashboardMetrics: StateFlow<DashboardMetrics> = repository.dashboardMetricsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardMetrics())

    // History logs (retained for detail & analytics)
    val historyRecords: StateFlow<List<InspectionRecord>> = repository.inspectionRecordsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Non-Compliance Findings list (retained for KPI counts & instant lookup)
    val findings: StateFlow<List<FindingItem>> = repository.findingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Cursor-Based Paged Findings State (L1 Window + L2 Room + Firestore startAfter)
    private val _pagedFindingsState = MutableStateFlow(PagedFindingsUiState())
    val pagedFindingsState: StateFlow<PagedFindingsUiState> = _pagedFindingsState.asStateFlow()

    private val findingsSearchInput = MutableStateFlow("")
    private val findingsStatusInput = MutableStateFlow("ALL")
    private var findingsCursor: FindingCursor? = null
    private var activeFindingsPageJob: Job? = null
    private var findingsDeltaJob: Job? = null

    val totalNotificationsCount: StateFlow<Int> = repository.totalNotificationsCountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val notifications: StateFlow<List<AppNotification>> = repository.notificationsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unreadNotificationsCount: StateFlow<Int> = repository.unreadNotificationsCountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val pendingSyncCount: StateFlow<Int> = repository.pendingSyncCountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val allActionLogs: StateFlow<List<ActionHistoryLog>> = repository.allActionLogsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val auditLedgerEvents: StateFlow<List<AuditLedgerEvent>> = repository.auditLedgerFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _integrityAuditReport = MutableStateFlow<IntegrityAuditReport?>(null)
    val integrityAuditReport: StateFlow<IntegrityAuditReport?> = _integrityAuditReport.asStateFlow()

    fun runVerifyIntegrity() {
        viewModelScope.launch {
            val events = repository.getAllAuditLedgerEvents()
            val report = withContext(Dispatchers.IO) {
                AntiTamperCrypto.verifyLedgerChain(events)
            }
            _integrityAuditReport.value = report
        }
    }

    fun getActionLogsFlow(findingId: Int): Flow<List<ActionHistoryLog>> {
        val localFlow = repository.getActionLogsFlow(findingId)
        val projId = activeProject.value?.id ?: ""
        if (_activeBackendTier.value != BackendTier.ENTERPRISE_FIREBASE || projId.isBlank()) return localFlow

        val remoteFlow = firestoreManager.observeFindingActionLogs(projId, "finding_$findingId")
            .catch { emit(emptyList()) }

        return combine(localFlow, remoteFlow) { localLogs, remoteLogs ->
            val mappedRemote = remoteLogs.map { r ->
                ActionHistoryLog(
                    id = 0,
                    findingId = findingId,
                    ruleId = "",
                    actorName = r.actorName,
                    actorEmail = "",
                    actorRole = r.actorRole,
                    actionType = r.actionType,
                    oldStatus = r.oldStatus,
                    newStatus = r.newStatus,
                    notes = r.remarks,
                    rating = r.rating,
                    timestamp = r.timestamp,
                    isSynced = true
                )
            }
            val merged = (localLogs + mappedRemote)
                .distinctBy { "${it.actionType}|${it.actorName}|${it.notes}|${it.timestamp / 1000L}" }
                .sortedBy { it.timestamp }
            merged
        }
    }

    // UI Status
    private val _uiMessage = MutableSharedFlow<String>()
    val uiMessage: SharedFlow<String> = _uiMessage.asSharedFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _isCloudSyncing = MutableStateFlow(false)
    val isCloudSyncing: StateFlow<Boolean> = _isCloudSyncing.asStateFlow()

    private val _lastCloudSyncAt = MutableStateFlow(sharedPrefs.getLong("last_cloud_sync_at", 0L))
    val lastCloudSyncAt: StateFlow<Long> = _lastCloudSyncAt.asStateFlow()

    private val _isAppForeground = MutableStateFlow(true)
    private var consecutiveGasFailures = 0
    private var adminFailedAttempts = 0
    private var adminLockoutUntilMs = 0L

    // ==================== e.Obs Native Module & Dual-Gateway (Initialized Before init) ====================

    private val _eobsGatewayConfig = MutableStateFlow(
        EObsGatewayConfig(
            mode = if (sharedPrefs.getString("eobs_gateway_mode", "CLOUDFLARE_SAAS") == "OWN_GAS")
                EObsGatewayMode.OWN_GAS else EObsGatewayMode.CLOUDFLARE_SAAS,
            cloudflareUrl = sharedPrefs.getString("eobs_cf_url", EObsGatewayConfig.DEFAULT_CLOUDFLARE_URL)
                ?: EObsGatewayConfig.DEFAULT_CLOUDFLARE_URL,
            clientId = sharedPrefs.getString("eobs_client_id", "") ?: "",
            ownGasUrl = sharedPrefs.getString("eobs_own_gas_url", "") ?: "",
            ownTrackerGasUrl = sharedPrefs.getString("eobs_own_tracker_url", "") ?: "",
            groqApiKey = SecurityVault.readSecurePref(authPrefs, "eobs_groq_key")
        )
    )
    val eobsGatewayConfig: StateFlow<EObsGatewayConfig> = _eobsGatewayConfig.asStateFlow()

    private val _eobsToken = MutableStateFlow(SecurityVault.readSecurePref(authPrefs, "eobs_token"))
    val eobsToken: StateFlow<String> = _eobsToken.asStateFlow()
    private val _eobsUser = MutableStateFlow<EObsUser?>(
        authPrefs.getString("eobs_user_name", "")?.takeIf { it.isNotBlank() }?.let { uname ->
            EObsUser(
                name = uname,
                jabatan = authPrefs.getString("eobs_user_jabatan", "") ?: "",
                company = authPrefs.getString("eobs_user_company", "") ?: "",
                isAdmin = authPrefs.getBoolean("eobs_user_admin", false)
            )
        }
    )
    val eobsUser: StateFlow<EObsUser?> = _eobsUser.asStateFlow()

    private val _eobsUserList = MutableStateFlow<List<EObsUser>>(emptyList())
    val eobsUserList: StateFlow<List<EObsUser>> = _eobsUserList.asStateFlow()

    // Dynamic combined team roster for PIC selection (merges workspace directory + e.Obs users with company)
    val teamRosterFlow: StateFlow<List<TeamRosterMember>> = combine(
        circleUsersFlow,
        _eobsUserList
    ) { fUsers, eUsers ->
        val byKey = linkedMapOf<String, TeamRosterMember>()
        fUsers.forEach { u ->
            val name = u.displayName.ifBlank { u.email.substringBefore("@") }
            val member = TeamRosterMember(
                name = name,
                email = u.email,
                role = u.getEffectiveRole(),
                department = u.getEffectiveCompany()
            )
            val key = member.email.trim().lowercase().ifBlank { member.name.trim().lowercase() }
            if (key.isNotBlank()) byKey[key] = member
        }
        eUsers.forEach { eu ->
            val cleanName = eu.name.trim()
            if (cleanName.isNotBlank()) {
                val matchedExisting = byKey.values.firstOrNull { existing ->
                    EObsTrackerStats.isSamePerson(existing.name, cleanName)
                }
                if (matchedExisting == null) {
                    byKey[cleanName.lowercase()] = TeamRosterMember(
                        name = cleanName,
                        email = "",
                        role = eu.jabatan.ifBlank { "Field Team" },
                        department = eu.company.trim()
                    )
                } else if (matchedExisting.department.isBlank() && eu.company.isNotBlank()) {
                    val existingKey = matchedExisting.email.trim().lowercase()
                        .ifBlank { matchedExisting.name.trim().lowercase() }
                    byKey[existingKey] = matchedExisting.copy(department = eu.company.trim())
                }
            }
        }
        byKey.values.toList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Backward compatibility property
    val teamRoster: List<TeamRosterMember>
        get() = teamRosterFlow.value.ifEmpty {
            firestoreManager.getTeamRosterFromUsers()
        }

    private val _eobsMasterSettings = MutableStateFlow(EObsMasterSettings())
    val eobsMasterSettings: StateFlow<EObsMasterSettings> = _eobsMasterSettings.asStateFlow()

    private val _eobsTrackerItems = MutableStateFlow<List<EObsObservationEntity>>(emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val eobsObservations: StateFlow<List<EObsObservationEntity>> = _eobsGatewayConfig
        .map { it.tenantKey() }
        .distinctUntilChanged()
        .flatMapLatest { key -> eobsRepository.observeObservations(key) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val eobsPendingCount: StateFlow<Int> = _eobsGatewayConfig
        .map { it.tenantKey() }
        .distinctUntilChanged()
        .flatMapLatest { key -> eobsRepository.observePendingCount(key) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val eobsTrackerStats: StateFlow<EObsTrackerStats> = combine(
        _eobsTrackerItems,
        eobsObservations
    ) { remoteTracker, cachedFeed ->
        val source = if (remoteTracker.isNotEmpty()) remoteTracker else cachedFeed
        EObsTrackerStats.computeTrackerStats(source)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), EObsTrackerStats())

    private val _eobsIsLoading = MutableStateFlow(false)
    val eobsIsLoading: StateFlow<Boolean> = _eobsIsLoading.asStateFlow()

    private val _eobsIsSubmitting = MutableStateFlow(false)
    val eobsIsSubmitting: StateFlow<Boolean> = _eobsIsSubmitting.asStateFlow()

    private val _eobsIsAiLoading = MutableStateFlow(false)
    val eobsIsAiLoading: StateFlow<Boolean> = _eobsIsAiLoading.asStateFlow()

    private val _eobsHasMore = MutableStateFlow(false)
    val eobsHasMore: StateFlow<Boolean> = _eobsHasMore.asStateFlow()

    private val _eobsAuthError = MutableStateFlow<String?>(null)
    val eobsAuthError: StateFlow<String?> = _eobsAuthError.asStateFlow()

    private var eobsNextCursor: String? = null
    private var eobsEtag: String? = null

    init {
        val existingSetup = _projectSetupConfig.value
        if (existingSetup != null) {
            applyProjectSetupConfigToRuntime(existingSetup)
        } else {
            if (_activeBackendTier.value == BackendTier.ENTERPRISE_FIREBASE) {
                firestoreManager.startRealtimeListeners()
            } else {
                firestoreManager.stopRealtimeListeners()
            }
            seedStarterDirectoryAndDropdowns()
        }

        // Retention policy: auto-purge read notifications > 30 days, schedule cache TTL eviction (24h) & sync
        viewModelScope.launch {
            repository.purgeOldReadNotifications(days = 30)
            SyncScheduler.scheduleDraftReminder(application, _notifDraftReminder.value)
            SyncScheduler.scheduleCacheEviction(application)
            SyncScheduler.enqueueImmediateSync(application)
            reloadFeedFirstPage()
            reloadNotificationsFirstPage()
            silentBackgroundSync()
        }

        // Observe debounced search, status filter, advanced filter sheet, and active project for Cursor Pagination
        @OptIn(FlowPreview::class)
        viewModelScope.launch {
            combine(
                activeProject.map { it?.id ?: "" }.distinctUntilChanged(),
                findingsSearchInput.debounce(300L).distinctUntilChanged(),
                findingsStatusInput,
                _findingsFilterCriteria
            ) { projId, query, status, criteria ->
                QuadFilter(projId, query.trim(), status, criteria)
            }.collectLatest { (projId, query, status, criteria) ->
                resetAndLoadFindingsFirstPage(projId, query, status, criteria)
            }
        }

        // Keep Page 1 / visible findings reactive whenever Room findings change locally (create/PIC/close/delete)
        viewModelScope.launch {
            repository.findingsFlow
                .drop(1)
                .collect {
                    refreshVisibleFindingsFromCache()
                }
        }

        // Keep Feed Audits & Notifications reactive when Room counts/rows change locally
        viewModelScope.launch {
            repository.totalInspectionCountFlow
                .drop(1)
                .collect { reloadFeedFirstPage() }
        }
        viewModelScope.launch {
            repository.notificationsFlow
                .drop(1)
                .collect { reloadNotificationsFirstPage() }
        }

        // Ingest Firestore realtime findings updates into Room L2 cache (Enterprise Firebase only)
        viewModelScope.launch {
            firestoreManager.remoteFindings.collect { remoteDocs ->
                if (_activeBackendTier.value != BackendTier.ENTERPRISE_FIREBASE) return@collect
                val projId = activeProject.value?.id ?: ""
                if (remoteDocs.isNotEmpty() && projId.isNotBlank()) {
                    repository.ingestRemoteFindingDocs(projId, remoteDocs)
                }
            }
        }

        // Option B: Sync centralized Google Apps Script URL from Firestore `system/config` (Enterprise Firebase only)
        viewModelScope.launch {
            firestoreManager.remoteGasConfig.filterNotNull().collect { remoteCfg ->
                if (_activeBackendTier.value != BackendTier.ENTERPRISE_FIREBASE) return@collect
                val localUpdatedAt = sharedPrefs.getLong("script_url_updated_at", 0L)
                val cleanRemote = remoteCfg.webhookUrl.trim()
                if (SecurityNetworkClient.isValidHttpsUrl(cleanRemote) &&
                    (remoteCfg.updatedAt >= localUpdatedAt || localUpdatedAt == 0L) &&
                    (cleanRemote != _scriptUrl.value || remoteCfg.isGasEnabled != _isGasSyncEnabled.value)
                ) {
                    _scriptUrl.value = cleanRemote
                    _isGasSyncEnabled.value = remoteCfg.isGasEnabled
                    sharedPrefs.edit().apply {
                        putString("script_url", cleanRemote)
                        putBoolean("is_gas_sync_enabled", remoteCfg.isGasEnabled)
                        putLong("script_url_updated_at", remoteCfg.updatedAt)
                        apply()
                    }
                    silentBackgroundSync()
                }
            }
        }

        // Foreground periodic background polling (20s base with exponential backoff up to 180s)
        viewModelScope.launch {
            while (isActive) {
                val backoffDelay = when {
                    consecutiveGasFailures <= 0 -> 20_000L
                    consecutiveGasFailures == 1 -> 40_000L
                    consecutiveGasFailures == 2 -> 80_000L
                    else -> 180_000L
                }
                delay(backoffDelay)
                if (_isAppForeground.value && !_isInspecting.value && !_isSubmitting.value && currentUser.value != null) {
                    silentBackgroundSync()
                }
            }
        }

        // Start cross-user realtime notifications listener when user & active project are ready (Enterprise Firebase only)
        viewModelScope.launch {
            combine(currentUser, activeProject, _activeBackendTier) { user, proj, tier -> Triple(user, proj, tier) }
                .collect { (user, proj, tier) ->
                    if (tier == BackendTier.ENTERPRISE_FIREBASE && user != null && proj != null && proj.id.isNotBlank()) {
                        firestoreManager.syncFcmToken(user.uid)
                        firestoreManager.startScopedNotificationsListener(
                            projectId = proj.id,
                            userUid = user.uid,
                            userEmail = user.email
                        )
                    }
                }
        }

        // Ingest incoming remote notifications into Room and trigger system push notifications
        viewModelScope.launch {
            firestoreManager.remoteNotifications.collect { remoteNotifs ->
                if (_activeBackendTier.value != BackendTier.ENTERPRISE_FIREBASE) return@collect
                val uid = currentUser.value?.uid ?: ""
                if (remoteNotifs.isNotEmpty() && uid.isNotBlank()) {
                    val fresh = repository.ingestRemoteNotifications(
                        remoteList = remoteNotifs,
                        currentUserUid = uid,
                        notifPicAlerts = _notifPicAlerts.value,
                        notifCriticalAlerts = _notifCriticalAlerts.value
                    )
                    fresh.forEach { n ->
                        NotificationHelper.showNotification(
                            context = getApplication(),
                            notificationId = n.id.hashCode(),
                            title = n.title,
                            message = n.message,
                            isCritical = n.isCritical
                        )
                    }
                }
            }
        }

        // Load active answers from Room on startup to restore drafts mapped against current checklist
        viewModelScope.launch {
            combine(repository.activeAnswersFlow, checklistItems) { answersList, items ->
                items.associate { item ->
                    val saved = answersList.find { it.questionId == item.id }
                    val answerType = when (saved?.answer) {
                        "YES" -> AnswerType.YES
                        "NO" -> AnswerType.NO
                        "NA" -> AnswerType.NA
                        else -> AnswerType.UNANSWERED
                    }
                    item.id to AnswerData(
                        id = item.id,
                        answer = answerType,
                        notes = saved?.notes ?: "",
                        assignedPicName = saved?.assignedPicName ?: "",
                        assignedPicEmail = saved?.assignedPicEmail ?: "",
                        assignedPicRole = saved?.assignedPicRole ?: ""
                    )
                }
            }.collect { map ->
                _activeAnswers.value = map
            }
        }

        // Auto-sync profile info when Firebase user logs in or updates
        viewModelScope.launch {
            currentUser.collect { user ->
                if (user != null) {
                    if (user.displayName.isNotBlank()) {
                        _inspectorName.value = user.displayName
                    }
                    if (user.company.isNotBlank()) {
                        _companyName.value = user.company
                    }
                    if (user.role.isNotBlank()) {
                        _inspectorRole.value = user.role
                    }
                    if (user.certification.isNotBlank()) {
                        _inspectorCert.value = user.certification
                    }
                    syncEObsSessionFromCurrentUser()
                    if (_activeBackendTier.value == BackendTier.ENTERPRISE_FIREBASE) {
                        viewModelScope.launch {
                            firestoreManager.syncUserToFirestore(
                                uid = user.uid,
                                displayName = user.displayName,
                                email = user.email,
                                company = user.company,
                                position = user.role
                            )
                            firestoreManager.ensureDefaultWorkspace(
                                creatorUid = user.uid,
                                creatorEmail = user.email,
                                creatorCompany = user.company
                            )
                        }
                    }
                }
            }
        }
    }

    fun selectTab(tab: AppNavTab) {
        if (tab != AppNavTab.SETTINGS) {
            _settingsSection.value = SettingsSection.HUB
        }
        when (tab) {
            AppNavTab.FEED -> {
                _eobsShowTracker.value = false
                _currentTab.value = AppNavTab.FEED
            }
            AppNavTab.LSR_RECAP -> {
                _activeFeedModule.value = FeedModule.LSR
                _eobsShowTracker.value = false
                _currentTab.value = AppNavTab.FEED
            }
            AppNavTab.TRACKER -> {
                _activeFeedModule.value = FeedModule.EOBS
                _eobsShowTracker.value = true
                _currentTab.value = AppNavTab.TRACKER
                refreshEObsTracker()
            }
            AppNavTab.EOBS -> {
                _activeFeedModule.value = FeedModule.EOBS
                _eobsShowTracker.value = false
                _currentTab.value = AppNavTab.FEED
            }
            AppNavTab.FINDINGS -> {
                _activeFeedModule.value = FeedModule.LSR
                _eobsShowTracker.value = false
                _currentTab.value = AppNavTab.FEED
            }
            else -> _currentTab.value = tab
        }
    }

    fun selectFeedModule(module: FeedModule) {
        _activeFeedModule.value = module
        if (module == FeedModule.EOBS && _eobsUser.value == null) {
            syncEObsSessionFromCurrentUser()
        }
    }

    fun setEObsShowTracker(show: Boolean) {
        _eobsShowTracker.value = show
        if (show) refreshEObsTracker()
    }

    fun openEObsTracker() {
        _activeFeedModule.value = FeedModule.EOBS
        _eobsShowTracker.value = true
        _currentTab.value = AppNavTab.TRACKER
        refreshEObsTracker()
    }

    fun openContextForm() {
        when (resolveContextFormModule(_activeFeedModule.value)) {
            FeedModule.LSR -> startInspection()
            FeedModule.EOBS -> openEObsForm()
        }
    }

    fun openEObsForm() {
        if (_eobsUser.value == null) {
            syncEObsSessionFromCurrentUser()
        }
        _isCreatingEObs.value = true
    }

    fun closeEObsForm() {
        _isCreatingEObs.value = false
    }

    fun openSettingsSection(section: SettingsSection) {
        _settingsSection.value = section
        _currentTab.value = AppNavTab.SETTINGS
    }

    fun setNotifPicAlerts(enabled: Boolean) {
        _notifPicAlerts.value = enabled
        sharedPrefs.edit().putBoolean("notif_pic_alerts", enabled).apply()
    }

    fun setNotifCriticalAlerts(enabled: Boolean) {
        _notifCriticalAlerts.value = enabled
        sharedPrefs.edit().putBoolean("notif_critical_alerts", enabled).apply()
    }

    fun setNotifDraftReminder(enabled: Boolean) {
        _notifDraftReminder.value = enabled
        sharedPrefs.edit().putBoolean("notif_draft_reminder", enabled).apply()
        SyncScheduler.scheduleDraftReminder(getApplication(), enabled)
    }

    fun setHapticFeedbackEnabled(enabled: Boolean) {
        _hapticFeedbackEnabled.value = enabled
        sharedPrefs.edit().putBoolean("haptic_feedback_enabled", enabled).apply()
    }

    fun setAppThemeMode(mode: AppThemeMode) {
        _appThemeMode.value = mode
        sharedPrefs.edit().putString("app_theme_mode", mode.name).apply()
    }

    fun setFeedFilterCriteria(criteria: ActivityFilterCriteria) {
        _feedFilterCriteria.value = criteria
    }

    fun resetFeedFilterCriteria() {
        _feedFilterCriteria.value = ActivityFilterCriteria()
    }

    fun setFindingsFilterCriteria(criteria: ActivityFilterCriteria) {
        _findingsFilterCriteria.value = criteria
    }

    fun resetFindingsFilterCriteria() {
        _findingsFilterCriteria.value = ActivityFilterCriteria()
    }

    fun setLanguage(language: AppLanguage) {
        _appLanguage.value = language
        sharedPrefs.edit().putString("app_lang", language.code).apply()
    }

    fun toggleLanguage() {
        val next = if (_appLanguage.value == AppLanguage.ID) AppLanguage.EN else AppLanguage.ID
        setLanguage(next)
    }

    fun setInspectorDetails(name: String, area: String) {
        _inspectorName.value = name
        _area.value = area
        sharedPrefs.edit().apply {
            putString("inspector_name", name)
            putString("area_name", area)
            apply()
        }
    }

    fun setInspectionCompany(company: String) {
        val clean = company.trim()
        _inspectionCompany.value = clean
        sharedPrefs.edit().putString("lsr_inspection_company", clean).apply()

        // Clear any assigned PIC whose company no longer matches the selected inspection company
        val roster = teamRosterFlow.value
        val updated = _activeAnswers.value.toMutableMap()
        var changed = false
        updated.forEach { (qId, ans) ->
            if (ans.assignedPicName.isNotBlank()) {
                val matchedMember = roster.firstOrNull { member ->
                    (ans.assignedPicEmail.isNotBlank() && member.email.equals(ans.assignedPicEmail, ignoreCase = true)) ||
                        EObsTrackerStats.isSamePerson(member.name, ans.assignedPicName)
                }
                val belongsToCompany = clean.isNotBlank() &&
                    matchedMember != null &&
                    EObsTrackerStats.isSameCompany(matchedMember.department, clean)
                if (!belongsToCompany) {
                    val cleared = ans.copy(assignedPicName = "", assignedPicEmail = "", assignedPicRole = "")
                    updated[qId] = cleared
                    changed = true
                    viewModelScope.launch {
                        repository.saveActiveAnswer(
                            questionId = qId,
                            answer = cleared.answer.name,
                            notes = cleared.notes,
                            picName = "",
                            picEmail = "",
                            picRole = ""
                        )
                    }
                }
            }
        }
        if (changed) {
            _activeAnswers.value = updated
        }
    }

    fun saveProfileDetails(company: String, role: String, cert: String) {
        _companyName.value = company
        _inspectorRole.value = role
        _inspectorCert.value = cert
        sharedPrefs.edit().apply {
            putString("company_name", company)
            putString("inspector_role", role)
            putString("inspector_cert", cert)
            apply()
        }
        authManager.updateProfileLocal(company, role, cert)
        val current = currentUser.value
        viewModelScope.launch {
            if (current != null) {
                    if (_activeBackendTier.value == BackendTier.ENTERPRISE_FIREBASE) {
                        firestoreManager.syncUserToFirestore(
                            uid = current.uid,
                            displayName = current.displayName,
                            email = current.email,
                            company = company,
                            position = role,
                            photoURL = current.photoUrl.takeIf { it.startsWith("https://", ignoreCase = true) }
                        )
                    }
                    if (_isGasSyncEnabled.value && SecurityNetworkClient.isValidHttpsUrl(_scriptUrl.value)) {
                        repository.syncUserToGas(
                            scriptUrl = _scriptUrl.value,
                            name = current.displayName,
                            email = current.email,
                            role = role,
                            company = company,
                            uid = current.uid
                        )
                    }
                }
                _uiMessage.emit(if (_appLanguage.value == AppLanguage.ID) "Profil berhasil diperbarui." else "Profile updated successfully.")
            }
        }

    fun updateProfilePhoto(captured: CapturedEvidenceResult) {
        val localPath = captured.file.absolutePath
        authManager.updateProfilePhoto(localPath)
        val current = currentUser.value
        viewModelScope.launch {
            if (current == null) {
                _uiMessage.emit(
                    if (_appLanguage.value == AppLanguage.ID) "Foto profil disimpan." else "Profile photo saved."
                )
                return@launch
            }
            var finalUrl = ""
            if (_isGasSyncEnabled.value && SecurityNetworkClient.isValidHttpsUrl(_scriptUrl.value)) {
                val res = repository.uploadProfilePhotoToGas(
                    scriptUrl = _scriptUrl.value,
                    name = current.displayName,
                    email = current.email,
                    role = _inspectorRole.value.ifBlank { current.role },
                    company = _companyName.value.ifBlank { current.company },
                    uid = current.uid,
                    photoFile = captured.file
                )
                if (res.isSuccess) {
                    val uploaded = res.getOrDefault("").trim()
                    if (uploaded.isNotBlank()) finalUrl = uploaded
                }
            }
            if (_activeBackendTier.value == BackendTier.ENTERPRISE_FIREBASE) {
                val fbUpload = EvidencePhotoHelper.uploadUserProfilePhotoToFirebaseStorage(
                    localFilePath = localPath,
                    uid = current.uid
                )
                val fbUrl = fbUpload.getOrNull()?.let { EObsRepository.normalizeLh3Url(it) }.orEmpty()
                if (fbUrl.isNotBlank()) {
                    if (finalUrl.isBlank()) finalUrl = fbUrl
                    firestoreManager.syncUserToFirestore(
                        uid = current.uid,
                        displayName = current.displayName,
                        email = current.email,
                        company = _companyName.value.ifBlank { current.company },
                        position = _inspectorRole.value.ifBlank { current.role },
                        photoURL = finalUrl
                    )
                }
            }
            if (finalUrl.isNotBlank()) {
                authManager.updateProfilePhoto(finalUrl)
                _eobsUser.value = _eobsUser.value?.copy(photoUrl = finalUrl)
            }
            _uiMessage.emit(
                if (_appLanguage.value == AppLanguage.ID) {
                    if (finalUrl.isNotBlank()) "Foto profil berhasil diperbarui & tersinkron!" else "Foto profil disimpan lokal."
                } else {
                    if (finalUrl.isNotBlank()) "Profile photo updated & synced!" else "Profile photo saved locally."
                }
            )
        }
    }

    // Authentication Actions (Strictly isolated by activeBackendTier)
    fun login(email: String, pass: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val trimmedEmail = email.trim()
            if (trimmedEmail.isBlank() || pass.isBlank()) {
                val err = if (_appLanguage.value == AppLanguage.ID) "Email dan kata sandi wajib diisi." else "Email and password are required."
                _authErrorMessage.value = err
                _uiMessage.emit(err)
                return@launch
            }

            _isAuthLoading.value = true
            _authErrorMessage.value = null

            when (_activeBackendTier.value) {
                BackendTier.STARTER_GAS -> {
                    val gasEnabled = _isGasSyncEnabled.value && SecurityNetworkClient.isValidHttpsUrl(_scriptUrl.value)
                    if (!gasEnabled) {
                        _isAuthLoading.value = false
                        val err = if (_appLanguage.value == AppLanguage.ID) {
                            "URL Google Apps Script (/exec) belum diatur. Silakan isi link /exec di Portal Start atau Setup Database Admin."
                        } else {
                            "Google Apps Script (/exec) URL is not configured yet. Please set it in Portal Setup or Admin Setup."
                        }
                        _authErrorMessage.value = err
                        _uiMessage.emit(err)
                        return@launch
                    }
                    when (val gasOutcome = repository.loginUserViaGas(_scriptUrl.value, trimmedEmail, pass)) {
                        is LsrRepository.GasAuthOutcome.Success -> {
                            val gasUser = gasOutcome.user
                            val resolvedUid = gasUser.uid.ifBlank { "gas_${trimmedEmail.lowercase().hashCode()}" }
                            val profile = UserProfile(
                                uid = resolvedUid,
                                email = gasUser.email,
                                displayName = gasUser.displayName,
                                company = gasUser.getEffectiveCompany(),
                                role = gasUser.getEffectiveRole(),
                                certification = _inspectorCert.value.ifBlank { "NEBOSH / AK3 Umum" },
                                photoUrl = EObsRepository.normalizeLh3Url(gasUser.photoURL.orEmpty())
                            )
                            authManager.loginDirectly(profile)
                            _inspectorName.value = profile.displayName
                            _companyName.value = profile.company
                            _inspectorRole.value = profile.role
                            syncEObsSessionFromCurrentUser()
                            _isAuthLoading.value = false
                            silentBackgroundSync()
                            val greeting = if (_appLanguage.value == AppLanguage.ID) {
                                "Selamat datang, ${profile.displayName} (${profile.role})!"
                            } else {
                                "Welcome back, ${profile.displayName} (${profile.role})!"
                            }
                            _uiMessage.emit(greeting)
                            onSuccess()
                        }
                        is LsrRepository.GasAuthOutcome.WrongPassword -> {
                            _isAuthLoading.value = false
                            _authErrorMessage.value = gasOutcome.message
                            _uiMessage.emit(gasOutcome.message)
                        }
                        is LsrRepository.GasAuthOutcome.ServerOutdated -> {
                            _isAuthLoading.value = false
                            val msg = if (_appLanguage.value == AppLanguage.ID) {
                                "Apps Script masih v${gasOutcome.version.ifBlank { "3.1" }} — deploy Code.gs v4.0 (Versi baru) agar sheet 'user' aktif."
                            } else {
                                "Apps Script is still v${gasOutcome.version.ifBlank { "3.1" }} — deploy Code.gs v4.0 (New version) to enable 'user' sheet login."
                            }
                            _authErrorMessage.value = msg
                            _uiMessage.emit(msg)
                        }
                        is LsrRepository.GasAuthOutcome.UserNotFound -> {
                            _isAuthLoading.value = false
                            val msg = if (_appLanguage.value == AppLanguage.ID) {
                                "Email belum terdaftar di tab 'user' Google Sheets."
                            } else {
                                "Email is not registered in Google Sheets 'user' tab."
                            }
                            _authErrorMessage.value = msg
                            _uiMessage.emit(msg)
                        }
                        is LsrRepository.GasAuthOutcome.EmailExists -> {
                            _isAuthLoading.value = false
                        }
                        is LsrRepository.GasAuthOutcome.NetworkOrServerError -> {
                            _isAuthLoading.value = false
                            _authErrorMessage.value = gasOutcome.message
                            _uiMessage.emit(gasOutcome.message)
                        }
                    }
                    return@launch
                }

                BackendTier.GROWTH_CLOUDFLARE -> {
                    val cfg = _eobsGatewayConfig.value
                    val res = eobsRepository.login(cfg, trimmedEmail, pass, getOrCreateDeviceId())
                    _isAuthLoading.value = false
                    if (res.isSuccess) {
                        val data = res.getOrThrow()
                        _eobsToken.value = data.token
                        SecurityVault.writeSecurePref(authPrefs, "eobs_token", data.token)
                        _eobsUser.value = data.user
                        _eobsUserList.value = data.userList
                        _eobsMasterSettings.value = data.settings.copy(
                            contractors = data.settings.contractors.ifEmpty { _eobsMasterSettings.value.contractors },
                            locations = data.settings.locations.ifEmpty { _eobsMasterSettings.value.locations }
                        )
                        val profile = UserProfile(
                            uid = "cf_${trimmedEmail.lowercase().hashCode()}",
                            email = trimmedEmail,
                            displayName = data.user.name.ifBlank { trimmedEmail },
                            company = data.user.company.ifBlank { _companyName.value },
                            role = data.user.jabatan.ifBlank { "HSE Inspector" },
                            certification = _inspectorCert.value.ifBlank { "NEBOSH / AK3 Umum" },
                            photoUrl = EObsRepository.normalizeLh3Url(data.user.photoUrl)
                        )
                        authManager.loginDirectly(profile)
                        _inspectorName.value = profile.displayName
                        _companyName.value = profile.company
                        _inspectorRole.value = profile.role
                        silentBackgroundSync()
                        val greeting = if (_appLanguage.value == AppLanguage.ID) {
                            "Selamat datang, ${profile.displayName}!"
                        } else {
                            "Welcome back, ${profile.displayName}!"
                        }
                        _uiMessage.emit(greeting)
                        onSuccess()
                    } else {
                        val err = res.exceptionOrNull()?.message ?: "Login Cloudflare gagal."
                        _authErrorMessage.value = err
                        _uiMessage.emit(err)
                    }
                    return@launch
                }

                BackendTier.ENTERPRISE_FIREBASE -> {
                    val result = authManager.login(trimmedEmail, pass, _appLanguage.value)
                    _isAuthLoading.value = false
                    if (result.isSuccess) {
                        val profile = result.getOrNull()
                        if (profile != null) {
                            syncEObsSessionFromCurrentUser()
                            firestoreManager.syncUserToFirestore(
                                uid = profile.uid,
                                displayName = profile.displayName,
                                email = profile.email,
                                company = profile.company,
                                position = profile.role
                            )
                            firestoreManager.ensureDefaultWorkspace(
                                creatorUid = profile.uid,
                                creatorEmail = profile.email,
                                creatorCompany = profile.company
                            )
                        }
                        val greeting = if (_appLanguage.value == AppLanguage.ID) {
                            "Selamat datang, ${profile?.displayName ?: "Inspektur"}!"
                        } else {
                            "Welcome back, ${profile?.displayName ?: "Inspector"}!"
                        }
                        silentBackgroundSync()
                        _uiMessage.emit(greeting)
                        onSuccess()
                    } else {
                        val fbErr = result.exceptionOrNull()?.message ?: "Login gagal."
                        _authErrorMessage.value = fbErr
                        _uiMessage.emit(fbErr)
                    }
                }
            }
        }
    }

    fun register(
        email: String,
        pass: String,
        displayName: String,
        company: String,
        role: String,
        certification: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isAuthLoading.value = true
            _authErrorMessage.value = null

            when (_activeBackendTier.value) {
                BackendTier.STARTER_GAS -> {
                    val gasEnabled = _isGasSyncEnabled.value && SecurityNetworkClient.isValidHttpsUrl(_scriptUrl.value)
                    if (!gasEnabled) {
                        _isAuthLoading.value = false
                        val err = if (_appLanguage.value == AppLanguage.ID) {
                            "URL Google Apps Script (/exec) belum diatur. Isi di Portal Start atau Setup Database Admin dulu."
                        } else {
                            "Google Apps Script (/exec) URL is not configured. Set it in Portal Setup or Admin Setup first."
                        }
                        _authErrorMessage.value = err
                        _uiMessage.emit(err)
                        return@launch
                    }
                    val cleanEmail = email.trim().lowercase()
                    val resolvedUid = "gas_${cleanEmail.hashCode()}"
                    val regGas = repository.registerUserInGas(
                        scriptUrl = _scriptUrl.value,
                        name = displayName.trim(),
                        email = cleanEmail,
                        role = role.trim().ifBlank { "Lead HSE Inspector" },
                        company = company.trim().ifBlank { _companyName.value.ifBlank { "HSSE Tech Operations" } },
                        password = pass,
                        uid = resolvedUid
                    )
                    if (regGas is LsrRepository.GasAuthOutcome.Success) {
                        val gasUser = regGas.user
                        val profile = UserProfile(
                            uid = gasUser.uid.ifBlank { resolvedUid },
                            email = gasUser.email,
                            displayName = gasUser.displayName,
                            company = gasUser.getEffectiveCompany(),
                            role = gasUser.getEffectiveRole(),
                            certification = certification.ifBlank { "NEBOSH / AK3 Umum" },
                            photoUrl = EObsRepository.normalizeLh3Url(gasUser.photoURL.orEmpty())
                        )
                        authManager.loginDirectly(profile)
                        _inspectorName.value = profile.displayName
                        _companyName.value = profile.company
                        _inspectorRole.value = profile.role
                        syncEObsSessionFromCurrentUser()
                        _isAuthLoading.value = false
                        val msg = if (_appLanguage.value == AppLanguage.ID) {
                            "Akun berhasil dibuat di Google Sheets untuk ${profile.displayName}!"
                        } else {
                            "Account created in Google Sheets for ${profile.displayName}!"
                        }
                        _uiMessage.emit(msg)
                        onSuccess()
                    } else if (regGas is LsrRepository.GasAuthOutcome.EmailExists) {
                        _isAuthLoading.value = false
                        _authErrorMessage.value = regGas.message
                        _uiMessage.emit(regGas.message)
                    } else if (regGas is LsrRepository.GasAuthOutcome.NetworkOrServerError) {
                        _isAuthLoading.value = false
                        _authErrorMessage.value = regGas.message
                        _uiMessage.emit(regGas.message)
                    } else {
                        _isAuthLoading.value = false
                        val err = if (_appLanguage.value == AppLanguage.ID) "Registrasi Google Sheets gagal." else "Google Sheets registration failed."
                        _authErrorMessage.value = err
                        _uiMessage.emit(err)
                    }
                    return@launch
                }

                BackendTier.GROWTH_CLOUDFLARE -> {
                    _isAuthLoading.value = false
                    val err = if (_appLanguage.value == AppLanguage.ID) {
                        "Akun Cloudflare SaaS didaftarkan oleh Admin Tenant. Gunakan tab Masuk dengan username & kode akses Anda."
                    } else {
                        "Cloudflare SaaS accounts are provisioned by your Tenant Admin. Use Sign In with your username & access code."
                    }
                    _authErrorMessage.value = err
                    _uiMessage.emit(err)
                    return@launch
                }

                BackendTier.ENTERPRISE_FIREBASE -> {
                    val result = authManager.register(
                        email = email,
                        pass = pass,
                        displayName = displayName,
                        company = company,
                        role = role,
                        certification = certification,
                        language = _appLanguage.value
                    )
                    if (result.isSuccess) {
                        val profile = result.getOrNull()
                        if (profile != null) {
                            syncEObsSessionFromCurrentUser()
                            firestoreManager.syncUserToFirestore(
                                uid = profile.uid,
                                displayName = profile.displayName,
                                email = profile.email,
                                company = profile.company,
                                position = profile.role
                            )
                            firestoreManager.ensureDefaultWorkspace(
                                creatorUid = profile.uid,
                                creatorEmail = profile.email,
                                creatorCompany = profile.company
                            )
                        }
                        _isAuthLoading.value = false
                        val msg = if (_appLanguage.value == AppLanguage.ID) {
                            "Akun HSE berhasil dibuat untuk ${profile?.displayName ?: displayName}!"
                        } else {
                            "HSE Account successfully created for ${profile?.displayName ?: displayName}!"
                        }
                        _uiMessage.emit(msg)
                        onSuccess()
                    } else {
                        _isAuthLoading.value = false
                        val errorMsg = result.exceptionOrNull()?.message ?: "Registrasi gagal."
                        _authErrorMessage.value = errorMsg
                        _uiMessage.emit(errorMsg)
                    }
                }
            }
        }
    }

    fun sendPasswordReset(email: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isAuthLoading.value = true
            _authErrorMessage.value = null
            val result = authManager.sendPasswordReset(email, _appLanguage.value)
            _isAuthLoading.value = false
            if (result.isSuccess) {
                val msg = if (_appLanguage.value == AppLanguage.ID) {
                    "Email reset password telah dikirim ke $email"
                } else {
                    "Password reset email sent to $email"
                }
                _uiMessage.emit(msg)
                onSuccess()
            } else {
                val errorMsg = result.exceptionOrNull()?.message ?: "Gagal mengirim link reset."
                _authErrorMessage.value = errorMsg
                _uiMessage.emit(errorMsg)
            }
        }
    }

    private fun syncEObsSessionFromCurrentUser() {
        val profile = currentUser.value ?: return
        val role = profile.role.ifBlank { _inspectorRole.value }
        val company = profile.company.ifBlank { _companyName.value }
        val isAdmin = role.contains("Admin", true) || role.contains("Lead", true) || role.contains("Manager", true)
        val activeUser = EObsUser(
            name = profile.displayName.ifBlank { _inspectorName.value },
            jabatan = role,
            company = company,
            isAdmin = isAdmin,
            photoUrl = profile.photoUrl
        )
        _eobsUser.value = activeUser

        val setupCfg = _projectSetupConfig.value
        val fallbackUsers = if (setupCfg == null && _eobsUserList.value.isEmpty()) {
            ProjectSetupConfig.DEFAULT_STARTER_USERS
        } else {
            setupCfg?.normalizedUsers().orEmpty()
        }
        val configuredUsers = fallbackUsers.map {
            EObsUser(
                name = it.name,
                jabatan = it.role,
                company = it.company.ifBlank { company },
                isAdmin = it.role.contains("Admin", true) || it.role.contains("Lead", true) || it.role.contains("Manager", true)
            )
        }
        val mergedRoster = (listOf(activeUser) + configuredUsers + _eobsUserList.value)
            .filter { it.name.isNotBlank() }
            .distinctBy { it.name.lowercase() }
        _eobsUserList.value = mergedRoster

        val currentSettings = _eobsMasterSettings.value
        val resolvedCompanies = (
            setupCfg?.normalizedCompanies().orEmpty() +
                currentSettings.contractors
            ).ifEmpty { ProjectSetupConfig.DEFAULT_SUGGESTED_COMPANIES }
            .distinctBy { it.lowercase() }
        val resolvedLocations = (
            setupCfg?.normalizedLocations().orEmpty() +
                currentSettings.locations
            ).ifEmpty { ProjectSetupConfig.DEFAULT_SUGGESTED_LOCATIONS }
            .distinctBy { it.lowercase() }

        _eobsMasterSettings.value = currentSettings.copy(
            contractors = resolvedCompanies,
            locations = resolvedLocations,
            findingTypes = EObsMasterSettings.normalizeFindingTypes(currentSettings.findingTypes),
            severities = EObsMasterSettings.normalizeNegativeSeverities(currentSettings.severities)
        )

        if (profile.uid.startsWith("demo_")) {
            val demoTok = "demo_${profile.uid}"
            _eobsToken.value = demoTok
            SecurityVault.writeSecurePref(authPrefs, "eobs_token", demoTok)
        } else if (
            _eobsGatewayConfig.value.mode == EObsGatewayMode.OWN_GAS &&
            (_eobsToken.value.isBlank() || _eobsToken.value.startsWith("demo_"))
        ) {
            val gasTok = "gas_${profile.uid.ifBlank { "session" }}"
            _eobsToken.value = gasTok
            SecurityVault.writeSecurePref(authPrefs, "eobs_token", gasTok)
        }

        authPrefs.edit().apply {
            putString("eobs_user_name", activeUser.name)
            putString("eobs_user_jabatan", activeUser.jabatan)
            putString("eobs_user_company", activeUser.company)
            putBoolean("eobs_user_admin", activeUser.isAdmin)
            apply()
        }
    }

    fun signOut() {
        _isDatabaseAdminUnlocked.value = false
        if (_eobsToken.value.startsWith("demo_")) {
            logoutEObs(silent = true)
        }
        _activeFeedModule.value = FeedModule.EOBS
        _currentTab.value = AppNavTab.FEED
        authManager.signOut()
        viewModelScope.launch {
            val msg = if (_appLanguage.value == AppLanguage.ID) "Berhasil keluar dari akun." else "Signed out successfully."
            _uiMessage.emit(msg)
        }
    }

    fun deleteMyAccount(
        currentPassword: String? = null,
        onSuccess: () -> Unit = {},
        onRequiresReauth: (String) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val profile = authManager.currentUser.value ?: run {
            onError(if (_appLanguage.value == AppLanguage.ID) "Tidak ada sesi akun aktif." else "No active account session.")
            return
        }
        viewModelScope.launch {
            _isAuthLoading.value = true
            _authErrorMessage.value = null
            val lang = _appLanguage.value
            val isFirebaseAccount = _activeBackendTier.value == BackendTier.ENTERPRISE_FIREBASE &&
                !profile.uid.startsWith("demo_") &&
                !profile.uid.startsWith("gas_") &&
                !profile.uid.startsWith("cf_")

            if (isFirebaseAccount) {
                val reauthRes = authManager.reauthenticateIfNeeded(currentPassword, lang)
                if (reauthRes.isFailure) {
                    val err = reauthRes.exceptionOrNull()
                    _isAuthLoading.value = false
                    if (err is FirebaseAuthManager.RequiresRecentLoginException) {
                        onRequiresReauth(err.message ?: "")
                    } else {
                        onError(err?.message ?: if (lang == AppLanguage.ID) "Verifikasi kata sandi gagal." else "Password verification failed.")
                    }
                    return@launch
                }

                // Scrub/delete Firestore user profile while FirebaseAuth token is still valid
                firestoreManager.deleteOrScrubUserDocument(profile.uid)
            }

            if (_isGasSyncEnabled.value && SecurityNetworkClient.isValidHttpsUrl(_scriptUrl.value)) {
                repository.deleteUserInGas(_scriptUrl.value, profile.email, profile.uid)
            }

            if (isFirebaseAccount) {
                val delRes = authManager.deleteCurrentFirebaseUser(lang)
                if (delRes.isFailure) {
                    val err = delRes.exceptionOrNull()
                    _isAuthLoading.value = false
                    if (err is FirebaseAuthManager.RequiresRecentLoginException) {
                        onRequiresReauth(err.message ?: "")
                    } else {
                        onError(err?.message ?: if (lang == AppLanguage.ID) "Gagal menghapus akun." else "Failed to delete account.")
                    }
                    return@launch
                }
            } else {
                authManager.clearLocalAccountState(profile.uid)
            }

            _isDatabaseAdminUnlocked.value = false
            logoutEObs(silent = true)
            _inspectorName.value = ""
            _companyName.value = ""
            _inspectorRole.value = ""
            _inspectorCert.value = ""
            _activeFeedModule.value = FeedModule.EOBS
            _currentTab.value = AppNavTab.FEED
            _isAuthLoading.value = false

            _uiMessage.emit(AppStrings.get("delete_account_success", lang))
            onSuccess()
        }
    }

    fun selectActiveProject(project: FirestoreProject) {
        firestoreManager.selectActiveProject(project)
        if (project.customLocations.isNotEmpty() && _area.value.isBlank()) {
            _area.value = project.customLocations.first()
        }
        if (project.customCompanies.isNotEmpty() && _companyName.value.isBlank()) {
            _companyName.value = project.customCompanies.first()
        }
        viewModelScope.launch {
            val msg = if (_appLanguage.value == AppLanguage.ID) {
                "Workspace aktif: ${project.name}"
            } else {
                "Active workspace: ${project.name}"
            }
            _uiMessage.emit(msg)
        }
    }

    fun refreshFirestoreData() {
        firestoreManager.fetchAllNow()
        viewModelScope.launch {
            val msg = if (_appLanguage.value == AppLanguage.ID) {
                "Data user & proyek Firestore diperbarui."
            } else {
                "Firestore users & projects refreshed."
            }
            _uiMessage.emit(msg)
        }
    }

    fun getAccessibleProjects(): List<FirestoreProject> {
        val user = currentUser.value ?: return emptyList()
        return firestoreManager.getAccessibleProjectsForUser(user.uid, user.email)
    }

    fun clearAuthError() {
        _authErrorMessage.value = null
    }

    fun getAdminLockoutRemainingSeconds(nowMs: Long = System.currentTimeMillis()): Long {
        val rem = adminLockoutUntilMs - nowMs
        return if (rem > 0L) (rem + 999L) / 1000L else 0L
    }

    fun unlockDatabaseAdmin(password: String): Boolean {
        val now = System.currentTimeMillis()
        if (now < adminLockoutUntilMs) {
            return false
        }
        val ok = verifyAdminDatabasePassword(password)
        if (ok) {
            adminFailedAttempts = 0
            adminLockoutUntilMs = 0L
            _isDatabaseAdminUnlocked.value = true
        } else {
            adminFailedAttempts++
            if (adminFailedAttempts >= 5) {
                adminLockoutUntilMs = now + 30_000L
                adminFailedAttempts = 0
            }
        }
        return ok
    }

    fun lockDatabaseAdmin() {
        _isDatabaseAdminUnlocked.value = false
    }

    fun saveAndTestDatabaseSetupFromLogin(
        adminPassword: String,
        newScriptUrl: String,
        gasEnabled: Boolean,
        publishGlobal: Boolean = false,
        onResult: (success: Boolean, message: String) -> Unit
    ) {
        val lockoutRem = getAdminLockoutRemainingSeconds()
        if (!_isDatabaseAdminUnlocked.value && lockoutRem > 0L) {
            val err = if (_appLanguage.value == AppLanguage.ID) {
                "Terlalu banyak percobaan salah. Coba lagi dalam ${lockoutRem} detik."
            } else {
                "Too many failed attempts. Try again in ${lockoutRem}s."
            }
            onResult(false, err)
            return
        }
        if (!_isDatabaseAdminUnlocked.value && !unlockDatabaseAdmin(adminPassword)) {
            val remAfter = getAdminLockoutRemainingSeconds()
            val err = if (_appLanguage.value == AppLanguage.ID) {
                if (remAfter > 0L) "Terlalu banyak percobaan salah. Terkunci ${remAfter} detik."
                else "Kata sandi Admin salah. Akses setup database ditolak."
            } else {
                if (remAfter > 0L) "Too many failed attempts. Locked for ${remAfter}s."
                else "Incorrect Admin password. Database setup access denied."
            }
            onResult(false, err)
            return
        }
        _isDatabaseAdminUnlocked.value = true

        val cleanUrl = newScriptUrl.trim().ifBlank { GoogleAppsScriptSnippet.DEFAULT_WEBHOOK_URL }
        if (gasEnabled && !SecurityNetworkClient.isValidHttpsUrl(cleanUrl)) {
            val err = if (_appLanguage.value == AppLanguage.ID) {
                "URL Google Apps Script harus diawali https://"
            } else {
                "Google Apps Script URL must start with https://"
            }
            onResult(false, err)
            return
        }

        val now = System.currentTimeMillis()
        _scriptUrl.value = cleanUrl
        _isGasSyncEnabled.value = gasEnabled
        sharedPrefs.edit().apply {
            putString("script_url", cleanUrl)
            putBoolean("is_gas_sync_enabled", gasEnabled)
            putLong("script_url_updated_at", now)
            apply()
        }

        viewModelScope.launch {
            if (!gasEnabled) {
                val msg = if (_appLanguage.value == AppLanguage.ID) {
                    "Apps Script dinonaktifkan. Login memakai Firebase Auth."
                } else {
                    "Apps Script disabled. Login will use Firebase Auth."
                }
                _uiMessage.emit(msg)
                onResult(true, msg)
                return@launch
            }

            val pingRes = repository.testGasConnection(cleanUrl)
            if (pingRes.isFailure) {
                val err = pingRes.exceptionOrNull()?.message ?: "Gagal terhubung ke Apps Script"
                onResult(false, "❌ $err")
                return@launch
            }

            val pullRes = repository.pullFromGasWebhook(cleanUrl)
            var usersLoaded = 0
            var gasVersion = ""
            pullRes.onSuccess { stats ->
                applyPulledGasUsers(stats.users, stats.companies, stats.locations)
                usersLoaded = stats.users.size
                gasVersion = stats.version
            }

            var globalNote = ""
            if (publishGlobal) {
                val actor = currentUser.value?.email ?: "AdminSetup"
                val pubRes = firestoreManager.publishGasConfigToFirestore(cleanUrl, true, actor)
                globalNote = if (pubRes.isSuccess) {
                    if (_appLanguage.value == AppLanguage.ID) " • Disimpan ke Config Global" else " • Published Globally"
                } else {
                    if (_appLanguage.value == AppLanguage.ID) {
                        " • Config lokal aktif (Config Global butuh login claim admin Firebase)"
                    } else {
                        " • Saved locally (Global Config requires Firebase admin claim)"
                    }
                }
            }

            val versionWarning = if (gasVersion.isNotBlank() && gasVersion != "4.0") {
                if (_appLanguage.value == AppLanguage.ID) {
                    "\n⚠️ Server masih v$gasVersion (deploy Code.gs v4.0 sebagai 'Versi baru' agar semua fitur aktif)"
                } else {
                    "\n⚠️ Server is still v$gasVersion (deploy Code.gs v4.0 as 'New version' to enable all features)"
                }
            } else ""

            val okMsg = if (_appLanguage.value == AppLanguage.ID) {
                "✅ ${pingRes.getOrNull()} ($usersLoaded user dimuat)$globalNote$versionWarning"
            } else {
                "✅ ${pingRes.getOrNull()} ($usersLoaded users loaded)$globalNote$versionWarning"
            }
            _uiMessage.emit(okMsg)
            onResult(true, okMsg)
        }
    }

    // ==================== Get Started Onboarding (3-Tier Setup) ====================

    fun reopenGetStarted() {
        _showGetStarted.value = true
    }

    fun skipGetStartedToLogin() {
        _hasCompletedOnboarding.value = true
        _showGetStarted.value = false
        sharedPrefs.edit().putBoolean("onboarding_completed", true).apply()
    }

    fun completeCreateProjectOnboarding(config: ProjectSetupConfig): Boolean {
        val error = ProjectSetupConfig.validateCreateConfig(config)
        if (error != null) {
            emitOnboardingValidationError(error)
            return false
        }
        val normalized = config.copy(
            projectName = config.projectName.trim(),
            projectCode = config.projectCode.trim().uppercase(),
            gatewayUrl = config.effectiveGatewayUrl(),
            clientId = if (config.backendTier == BackendTier.GROWTH_CLOUDFLARE) config.effectiveClientId() else config.clientId.trim(),
            locations = config.normalizedLocations(),
            companies = config.normalizedCompanies(),
            users = config.normalizedUsers(),
            updatedAt = System.currentTimeMillis()
        )
        persistAndApplyOnboarding(normalized)
        viewModelScope.launch {
            val msg = if (_appLanguage.value == AppLanguage.ID) {
                "Proyek ${normalized.projectName} (${normalized.projectCode}) siap digunakan."
            } else {
                "Project ${normalized.projectName} (${normalized.projectCode}) is ready."
            }
            _uiMessage.emit(msg)
        }
        return true
    }

    fun completeJoinProjectOnboarding(
        projectCode: String,
        backendTier: BackendTier,
        gatewayUrl: String,
        clientId: String
    ): Boolean {
        val cleanCode = projectCode.trim().uppercase()
        val error = ProjectSetupConfig.validateJoinConfig(cleanCode, backendTier, gatewayUrl, clientId)
        if (error != null) {
            emitOnboardingValidationError(error)
            return false
        }
        val existing = _projectSetupConfig.value?.takeIf { it.projectCode.equals(cleanCode, ignoreCase = true) }
        val normalized = ProjectSetupConfig(
            projectName = existing?.projectName?.ifBlank { cleanCode } ?: cleanCode,
            projectCode = cleanCode,
            backendTier = backendTier,
            gatewayUrl = when (backendTier) {
                BackendTier.STARTER_GAS -> gatewayUrl.trim()
                BackendTier.GROWTH_CLOUDFLARE -> gatewayUrl.trim().ifBlank { EObsGatewayConfig.DEFAULT_CLOUDFLARE_URL }.trimEnd('/')
                BackendTier.ENTERPRISE_FIREBASE -> ""
            },
            clientId = if (backendTier == BackendTier.GROWTH_CLOUDFLARE) {
                clientId.trim().ifBlank { cleanCode.lowercase().replace(Regex("[^a-z0-9_-]"), "") }
            } else "",
            locations = existing?.normalizedLocations().orEmpty(),
            companies = existing?.normalizedCompanies().orEmpty(),
            users = existing?.normalizedUsers().orEmpty(),
            updatedAt = System.currentTimeMillis()
        )
        persistAndApplyOnboarding(normalized)

        // Best-effort prefetch of user directory when joining an Apps Script project
        if (backendTier == BackendTier.STARTER_GAS && SecurityNetworkClient.isValidHttpsUrl(normalized.gatewayUrl)) {
            viewModelScope.launch {
                repository.pullFromGasWebhook(normalized.gatewayUrl).onSuccess { stats ->
                    applyPulledGasUsers(stats.users, stats.companies, stats.locations)
                }
            }
        }

        viewModelScope.launch {
            val msg = if (_appLanguage.value == AppLanguage.ID) {
                "Terhubung ke proyek $cleanCode."
            } else {
                "Joined project $cleanCode."
            }
            _uiMessage.emit(msg)
        }
        return true
    }

    private fun emitOnboardingValidationError(error: OnboardingValidationError) {
        val key = when (error) {
            OnboardingValidationError.PROJECT_NAME_REQUIRED -> "gs_err_name_required"
            OnboardingValidationError.PROJECT_CODE_REQUIRED -> "gs_err_code_required"
            OnboardingValidationError.HTTPS_URL_REQUIRED -> "gs_err_url_required"
            OnboardingValidationError.INVALID_HTTPS_URL -> "gs_err_url_https"
            OnboardingValidationError.CLIENT_ID_REQUIRED -> "gs_err_client_id"
        }
        viewModelScope.launch {
            _uiMessage.emit(AppStrings.get(key, _appLanguage.value))
        }
    }

    private fun persistAndApplyOnboarding(config: ProjectSetupConfig) {
        _projectSetupConfig.value = config
        _hasCompletedOnboarding.value = true
        _showGetStarted.value = false
        sharedPrefs.edit()
            .putString("project_setup_config", config.toJsonString())
            .putBoolean("onboarding_completed", true)
            .apply()
        applyProjectSetupConfigToRuntime(config)
    }

    private fun applyProjectSetupConfigToRuntime(config: ProjectSetupConfig) {
        val locs = config.normalizedLocations()
        val comps = config.normalizedCompanies()
        val draftUsers = config.normalizedUsers()

        _activeBackendTier.value = config.backendTier

        // 1. Apply strict 1-door backend routing
        when (config.backendTier) {
            BackendTier.STARTER_GAS -> {
                firestoreManager.stopRealtimeListeners()
                _isFirebaseSyncEnabled.value = false
                sharedPrefs.edit().putBoolean("is_firebase_sync_enabled", false).apply()

                val cleanGasUrl = config.gatewayUrl.trim()
                val validGas = SecurityNetworkClient.isValidHttpsUrl(cleanGasUrl)
                _scriptUrl.value = if (validGas) cleanGasUrl else ""
                _isGasSyncEnabled.value = validGas
                sharedPrefs.edit()
                    .putString("script_url", _scriptUrl.value)
                    .putBoolean("is_gas_sync_enabled", validGas)
                    .apply()
                val updatedGateway = _eobsGatewayConfig.value.copy(
                    mode = EObsGatewayMode.OWN_GAS,
                    ownGasUrl = if (validGas) cleanGasUrl else ""
                )
                _eobsGatewayConfig.value = updatedGateway
                sharedPrefs.edit()
                    .putString("eobs_gateway_mode", EObsGatewayMode.OWN_GAS.name)
                    .putString("eobs_own_gas_url", updatedGateway.ownGasUrl)
                    .apply()
            }
            BackendTier.GROWTH_CLOUDFLARE -> {
                firestoreManager.stopRealtimeListeners()
                _isFirebaseSyncEnabled.value = false
                _isGasSyncEnabled.value = false
                sharedPrefs.edit()
                    .putBoolean("is_firebase_sync_enabled", false)
                    .putBoolean("is_gas_sync_enabled", false)
                    .apply()
                val cfUrl = config.effectiveGatewayUrl()
                val cfClient = config.effectiveClientId()
                _eobsGatewayConfig.value = _eobsGatewayConfig.value.copy(
                    mode = EObsGatewayMode.CLOUDFLARE_SAAS,
                    cloudflareUrl = cfUrl,
                    clientId = cfClient
                )
                sharedPrefs.edit()
                    .putString("eobs_gateway_mode", EObsGatewayMode.CLOUDFLARE_SAAS.name)
                    .putString("eobs_cf_url", cfUrl)
                    .putString("eobs_client_id", cfClient)
                    .apply()
            }
            BackendTier.ENTERPRISE_FIREBASE -> {
                _isFirebaseSyncEnabled.value = true
                _isGasSyncEnabled.value = false
                sharedPrefs.edit()
                    .putBoolean("is_firebase_sync_enabled", true)
                    .putBoolean("is_gas_sync_enabled", false)
                    .apply()
                firestoreManager.startRealtimeListeners()
            }
        }

        // 2. Apply Location & Company dropdown master data (fallback to starter presets if empty)
        val effectiveLocs = locs.ifEmpty { ProjectSetupConfig.DEFAULT_SUGGESTED_LOCATIONS }
        val effectiveComps = comps.ifEmpty { ProjectSetupConfig.DEFAULT_SUGGESTED_COMPANIES }
        val effectiveUsers = draftUsers.ifEmpty { ProjectSetupConfig.DEFAULT_STARTER_USERS }

        _eobsMasterSettings.value = _eobsMasterSettings.value.copy(
            locations = effectiveLocs,
            contractors = effectiveComps,
            findingTypes = EObsMasterSettings.DEFAULT_FINDING_TYPES,
            severities = EObsMasterSettings.NEGATIVE_SEVERITIES
        )
        _area.value = effectiveLocs.firstOrNull().orEmpty()
        sharedPrefs.edit().putString("area_name", _area.value).apply()
        if (effectiveComps.isNotEmpty()) {
            _companyName.value = effectiveComps.first()
            sharedPrefs.edit().putString("company_name", effectiveComps.first()).apply()
        }

        // 3. Apply initial project users to directory & e.Obs user list
        val mappedFsUsers = effectiveUsers.mapIndexed { idx, u ->
            FirestoreUser(
                uid = "setup_${config.projectCode.lowercase()}_$idx",
                displayName = u.name,
                displayNameLowercase = u.name.lowercase(),
                email = u.email,
                company = u.company.ifBlank { effectiveComps.firstOrNull() ?: "HSSE Tech Operations" },
                position = u.role,
                projectIds = listOf(config.projectCode.lowercase())
            )
        }
        _gasUsers.value = mappedFsUsers
        _eobsUserList.value = effectiveUsers.map { u ->
            EObsUser(
                name = u.name,
                jabatan = u.role,
                company = u.company.ifBlank { effectiveComps.firstOrNull() ?: "" },
                isAdmin = u.role.contains("Admin", true) || u.role.contains("Lead", true) || u.role.contains("Manager", true)
            )
        }
        if (currentUser.value != null) {
            syncEObsSessionFromCurrentUser()
        }
    }

    private fun seedStarterDirectoryAndDropdowns() {
        val locs = ProjectSetupConfig.DEFAULT_SUGGESTED_LOCATIONS
        val comps = ProjectSetupConfig.DEFAULT_SUGGESTED_COMPANIES
        val starters = ProjectSetupConfig.DEFAULT_STARTER_USERS
        _eobsMasterSettings.value = _eobsMasterSettings.value.copy(
            locations = _eobsMasterSettings.value.locations.ifEmpty { locs },
            contractors = _eobsMasterSettings.value.contractors.ifEmpty { comps },
            findingTypes = EObsMasterSettings.DEFAULT_FINDING_TYPES,
            severities = EObsMasterSettings.NEGATIVE_SEVERITIES
        )
        if (_gasUsers.value.isEmpty()) {
            _gasUsers.value = starters.mapIndexed { idx, u ->
                FirestoreUser(
                    uid = "starter_$idx",
                    displayName = u.name,
                    displayNameLowercase = u.name.lowercase(),
                    email = u.email,
                    company = u.company,
                    position = u.role
                )
            }
        }
        if (_eobsUserList.value.isEmpty()) {
            _eobsUserList.value = starters.map { u ->
                EObsUser(
                    name = u.name,
                    jabatan = u.role,
                    company = u.company,
                    isAdmin = u.role.contains("Admin", true) || u.role.contains("Lead", true) || u.role.contains("Manager", true)
                )
            }
        }
        if (_area.value.isBlank() && locs.isNotEmpty()) {
            _area.value = locs.first()
        }
    }

    fun saveCloudSettings(
        scriptUrl: String,
        isGasEnabled: Boolean,
        firebaseUrl: String,
        isFirebaseEnabled: Boolean,
        publishGlobal: Boolean = false
    ) {
        val cleanGasUrl = scriptUrl.trim().ifBlank { GoogleAppsScriptSnippet.DEFAULT_WEBHOOK_URL }
        val cleanFirebaseUrl = firebaseUrl.trim()
        if ((isGasEnabled && !SecurityNetworkClient.isValidHttpsUrl(cleanGasUrl)) ||
            (cleanFirebaseUrl.isNotBlank() && !SecurityNetworkClient.isValidHttpsUrl(cleanFirebaseUrl))
        ) {
            viewModelScope.launch {
                _uiMessage.emit(
                    if (_appLanguage.value == AppLanguage.ID) {
                        "🔒 Hanya endpoint HTTPS (TLS 1.3) yang diizinkan. HTTP cleartext ditolak."
                    } else {
                        "🔒 Only HTTPS (TLS 1.3) endpoints are permitted. Cleartext HTTP is blocked."
                    }
                )
            }
            return
        }
        val gasModified = (cleanGasUrl != _scriptUrl.value) || (isGasEnabled != _isGasSyncEnabled.value)

        if (gasModified && !_isDatabaseAdminUnlocked.value) {
            viewModelScope.launch {
                _uiMessage.emit(
                    if (_appLanguage.value == AppLanguage.ID) {
                        "🔒 Buka kunci Admin terlebih dahulu untuk mengubah link Apps Script."
                    } else {
                        "🔒 Unlock Admin access first to modify the Apps Script link."
                    }
                )
            }
            return
        }

        val now = System.currentTimeMillis()
        if (!gasModified || _isDatabaseAdminUnlocked.value) {
            _scriptUrl.value = cleanGasUrl
            _isGasSyncEnabled.value = isGasEnabled
        }
        _firebaseUrl.value = cleanFirebaseUrl
        _isFirebaseSyncEnabled.value = isFirebaseEnabled

        sharedPrefs.edit().apply {
            if (!gasModified || _isDatabaseAdminUnlocked.value) {
                putString("script_url", cleanGasUrl)
                putBoolean("is_gas_sync_enabled", isGasEnabled)
                if (gasModified) putLong("script_url_updated_at", now)
            }
            putString("firebase_url", cleanFirebaseUrl)
            putBoolean("is_firebase_sync_enabled", isFirebaseEnabled)
            apply()
        }

        viewModelScope.launch {
            if (publishGlobal && _isDatabaseAdminUnlocked.value) {
                val actor = currentUser.value?.email ?: currentUser.value?.displayName ?: "Admin"
                firestoreManager.publishGasConfigToFirestore(cleanGasUrl, isGasEnabled, actor)
            }
            _uiMessage.emit(if (_appLanguage.value == AppLanguage.ID) "Pengaturan sinkronisasi cloud disimpan." else "Cloud synchronization settings saved.")
        }
    }

    fun setScriptUrl(url: String) {
        _scriptUrl.value = url
        sharedPrefs.edit().putString("script_url", url).apply()
    }

    fun testGasConnection() {
        viewModelScope.launch {
            val result = repository.testGasConnection(_scriptUrl.value)
            if (result.isSuccess) {
                _uiMessage.emit("✅ " + (result.getOrNull() ?: "Google Apps Script OK"))
            } else {
                _uiMessage.emit("❌ " + (result.exceptionOrNull()?.message ?: "Gagal terhubung ke GAS"))
            }
        }
    }

    fun testFirebaseConnection() {
        viewModelScope.launch {
            val result = repository.testFirebaseConnection(_firebaseUrl.value)
            if (result.isSuccess) {
                _uiMessage.emit("✅ " + (result.getOrNull() ?: "Firebase Realtime DB OK"))
            } else {
                _uiMessage.emit("❌ " + (result.exceptionOrNull()?.message ?: "Gagal terhubung ke Firebase"))
            }
        }
    }

    fun toggleCategory(category: String) {
        val current = _selectedCategories.value.toMutableSet()
        if (current.isEmpty()) {
            // First toggle after default 'all': start with all minus this, or if wanting to select specific
            val all = availableCategories.value.toMutableSet()
            if (all.contains(category)) {
                all.remove(category)
                _selectedCategories.value = all
            }
        } else {
            if (current.contains(category)) {
                current.remove(category)
            } else {
                current.add(category)
            }
            _selectedCategories.value = current
        }
    }

    fun selectAllCategories() {
        _selectedCategories.value = emptySet() // emptySet means All
    }

    fun selectOnlyCategories(categories: Set<String>) {
        _selectedCategories.value = categories
    }

    fun clearCategories() {
        _selectedCategories.value = emptySet()
    }

    fun startInspection() {
        if (_inspectorName.value.isBlank()) {
            val fallbackName = currentUser.value?.displayName?.ifBlank { currentUser.value?.email?.substringBefore("@") }
            if (!fallbackName.isNullOrBlank()) {
                _inspectorName.value = fallbackName
                sharedPrefs.edit().putString("inspector_name", fallbackName).apply()
            }
        }
        if (_activeAnswers.value.isEmpty()) {
            _area.value = ""
            _inspectionCompany.value = ""
            sharedPrefs.edit()
                .remove("area_name")
                .remove("lsr_inspection_company")
                .apply()
        }
        if (_inspectorName.value.isBlank()) {
            viewModelScope.launch {
                val msg = AppStrings.get("fill_inspector_details", _appLanguage.value)
                _uiMessage.emit(msg)
            }
            return
        }
        if (filteredChecklistItems.value.isEmpty()) {
            viewModelScope.launch {
                val msg = if (_appLanguage.value == AppLanguage.ID) {
                    "Pilih setidaknya 1 modul LSR untuk memulai inspeksi."
                } else {
                    "Select at least 1 LSR module to start inspection."
                }
                _uiMessage.emit(msg)
            }
            return
        }
        _currentIndex.value = 0
        _isInspecting.value = true
    }

    fun exitInspection() {
        _isInspecting.value = false
    }

    fun updateAnswer(
        questionId: String,
        answer: AnswerType,
        notes: String,
        picName: String = "",
        picEmail: String = "",
        picRole: String = ""
    ) {
        val currentMap = _activeAnswers.value.toMutableMap()
        val existing = currentMap[questionId]
        val resolvedPicName = if (picName.isNotBlank()) picName else (existing?.assignedPicName ?: "")
        val resolvedPicEmail = if (picEmail.isNotBlank()) picEmail else (existing?.assignedPicEmail ?: "")
        val resolvedPicRole = if (picRole.isNotBlank()) picRole else (existing?.assignedPicRole ?: "")

        currentMap[questionId] = AnswerData(
            id = questionId,
            answer = answer,
            notes = notes,
            assignedPicName = resolvedPicName,
            assignedPicEmail = resolvedPicEmail,
            assignedPicRole = resolvedPicRole
        )
        _activeAnswers.value = currentMap

        // Save immediately to Room draft
        viewModelScope.launch {
            repository.saveActiveAnswer(
                questionId = questionId,
                answer = answer.name,
                notes = notes,
                picName = resolvedPicName,
                picEmail = resolvedPicEmail,
                picRole = resolvedPicRole
            )
        }
    }

    fun setPicForQuestion(questionId: String, member: TeamRosterMember) {
        val currentMap = _activeAnswers.value.toMutableMap()
        val current = currentMap[questionId] ?: AnswerData(questionId, AnswerType.UNANSWERED, "")
        val updated = current.copy(
            assignedPicName = member.name,
            assignedPicEmail = member.email,
            assignedPicRole = member.role
        )
        currentMap[questionId] = updated
        _activeAnswers.value = currentMap

        viewModelScope.launch {
            repository.saveActiveAnswer(
                questionId = questionId,
                answer = updated.answer.name,
                notes = updated.notes,
                picName = member.name,
                picEmail = member.email,
                picRole = member.role
            )
        }
    }

    fun canManageOrVerifyFinding(finding: FindingItem): Boolean {
        val user = currentUser.value
        val activeEmail = user?.email.orEmpty()
        val activeName = _eobsUser.value?.name?.takeIf { it.isNotBlank() }
            ?: _inspectorName.value.ifBlank { user?.displayName.orEmpty() }
        val activeUid = user?.uid.orEmpty()
        val effectiveRole = _inspectorRole.value.ifBlank { user?.role.orEmpty() }
        if (activeEmail.isBlank() && activeName.isBlank() && activeUid.isBlank()) return false
        return canManageOrVerifyFinding(
            userEmail = activeEmail,
            userRole = effectiveRole,
            finding = finding,
            userName = activeName,
            userUid = activeUid
        )
    }

    fun canSubmitFindingAction(finding: FindingItem): Boolean {
        val user = currentUser.value
        val activeEmail = user?.email.orEmpty()
        val activeName = _eobsUser.value?.name?.takeIf { it.isNotBlank() }
            ?: _inspectorName.value.ifBlank { user?.displayName.orEmpty() }
        return canSubmitFindingAction(
            userEmail = activeEmail,
            userName = activeName,
            finding = finding
        )
    }

    fun assignPicToFinding(
        findingId: Int,
        picName: String,
        picEmail: String,
        picRole: String
    ) {
        viewModelScope.launch {
            val findingItem = findings.value.find { it.id == findingId }
            if (findingItem != null && !canManageOrVerifyFinding(findingItem)) {
                _uiMessage.emit(
                    if (_appLanguage.value == AppLanguage.ID) {
                        "🔒 Akses ditolak: hanya Auditor/Lead HSE non-PIC yang dapat mengubah penugasan PIC."
                    } else {
                        "🔒 Access denied: only an authorized non-PIC HSE Lead/Auditor can reassign PIC."
                    }
                )
                return@launch
            }
            val user = currentUser.value
            val actor = if (_inspectorName.value.isNotBlank()) _inspectorName.value else (user?.displayName ?: "Inspector")
            val email = user?.email ?: ""
            val role = if (_inspectorRole.value.isNotBlank()) _inspectorRole.value else "Lead Auditor"

            repository.assignFindingPic(
                findingId = findingId,
                picName = picName,
                picEmail = picEmail,
                picRole = picRole,
                actorName = actor,
                actorEmail = email,
                actorRole = role
            )

            // Sync denormalized finding and audit log to Firestore (Enterprise Firebase only)
            val projId = activeProject.value?.id ?: "default_proj"
            if (_activeBackendTier.value == BackendTier.ENTERPRISE_FIREBASE) {
                firestoreManager.saveFindingToFirestore(
                    FirestoreFindingDocument(
                        id = "finding_$findingId",
                        projectId = projId,
                        picName = picName,
                        picEmail = picEmail,
                        picRole = picRole,
                        creatorName = actor,
                        creatorEmail = email,
                        creatorRole = role,
                        status = "OPEN"
                    )
                )
                firestoreManager.recordAuditActionLog(
                    FirestoreActionLog(
                        findingId = "finding_$findingId",
                        projectId = projId,
                        actorUid = user?.uid ?: "",
                        actorName = actor,
                        actorRole = role,
                        actionType = "ASSIGNED_TO_PIC",
                        oldStatus = "OPEN",
                        newStatus = "OPEN",
                        remarks = "Assigned to PIC $picName ($picRole)"
                    )
                )
                firestoreManager.pushCrossUserNotification(
                    FirestoreNotification(
                        projectId = projId,
                        findingId = findingId.toString(),
                        recipientEmail = picEmail,
                        senderUid = user?.uid ?: "",
                        senderName = actor,
                        senderEmail = email,
                        title = "⚠️ Tugas Temuan Baru: ${findingItem?.ruleId ?: "#$findingId"}",
                        message = "Anda ditunjuk oleh $actor sebagai PIC di ${findingItem?.area ?: "Area Lapangan"}.",
                        type = "ASSIGNMENT",
                        isCritical = findingItem?.isCritical ?: false
                    )
                )
            }

            val msg = if (_appLanguage.value == AppLanguage.ID) {
                "Temuan berhasil ditugaskan kepada PIC: $picName"
            } else {
                "Finding successfully assigned to PIC: $picName"
            }
            SyncScheduler.enqueueImmediateSync(getApplication())
            if (_isGasSyncEnabled.value && _scriptUrl.value.isNotBlank()) {
                findingItem?.let {
                    repository.pushFindingUpdateToGas(
                        _scriptUrl.value,
                        it.copy(assignedPicName = picName, assignedPicEmail = picEmail, assignedPicRole = picRole, status = "OPEN")
                    )
                }
            }
            _uiMessage.emit(msg)
        }
    }

    fun submitPicAction(
        findingId: Int,
        correctiveAction: String,
        evidenceNotes: String
    ) {
        viewModelScope.launch {
            val findingItem = findings.value.find { it.id == findingId }
            if (findingItem != null && !canSubmitFindingAction(findingItem)) {
                _uiMessage.emit(
                    if (_appLanguage.value == AppLanguage.ID) {
                        "🔒 Hanya PIC yang ditugaskan (${findingItem.assignedPicName.ifBlank { "-" }}) yang dapat melakukan Take Action saat status masih Open."
                    } else {
                        "🔒 Only the assigned PIC (${findingItem.assignedPicName.ifBlank { "-" }}) can take action while status is Open."
                    }
                )
                return@launch
            }
            val user = currentUser.value
            val actor = _eobsUser.value?.name?.takeIf { it.isNotBlank() }
                ?: if (_inspectorName.value.isNotBlank()) _inspectorName.value else (user?.displayName ?: "Field PIC")
            val email = user?.email ?: ""
            val role = if (_inspectorRole.value.isNotBlank()) _inspectorRole.value else "PIC / Field Team"

            repository.submitPicAction(
                findingId = findingId,
                correctiveAction = correctiveAction,
                evidenceNotes = evidenceNotes,
                submittedBy = actor,
                submittedByEmail = email,
                actorRole = role
            )

            val projId = activeProject.value?.id ?: "default_proj"
            if (_activeBackendTier.value == BackendTier.ENTERPRISE_FIREBASE) {
                firestoreManager.saveFindingToFirestore(
                    FirestoreFindingDocument(
                        id = "finding_$findingId",
                        projectId = projId,
                        actionTaken = correctiveAction,
                        status = "IN_REVIEW",
                        actionSubmittedByUid = user?.uid ?: "",
                        actionSubmittedTimestamp = System.currentTimeMillis()
                    )
                )
                firestoreManager.recordAuditActionLog(
                    FirestoreActionLog(
                        findingId = "finding_$findingId",
                        projectId = projId,
                        actorUid = user?.uid ?: "",
                        actorName = actor,
                        actorRole = role,
                        actionType = "ACTION_SUBMITTED",
                        oldStatus = "OPEN",
                        newStatus = "IN_REVIEW",
                        remarks = correctiveAction
                    )
                )
                firestoreManager.pushCrossUserNotification(
                    FirestoreNotification(
                        projectId = projId,
                        findingId = findingId.toString(),
                        recipientUid = findingItem?.inspectorUid ?: "",
                        recipientEmail = findingItem?.inspectorEmail ?: "",
                        senderUid = user?.uid ?: "",
                        senderName = actor,
                        senderEmail = email,
                        title = "🛠️ Perbaikan Diajukan: ${findingItem?.ruleId ?: "#$findingId"}",
                        message = "$actor mengajukan tindakan perbaikan di ${findingItem?.area ?: "Area"}. Silakan verifikasi.",
                        type = "ACTION_SUBMITTED",
                        isCritical = false
                    )
                )
            }

            val msg = if (_appLanguage.value == AppLanguage.ID) {
                "Tindakan perbaikan berhasil diajukan untuk review auditor."
            } else {
                "Corrective action submitted for auditor review."
            }
            SyncScheduler.enqueueImmediateSync(getApplication())
            if (_isGasSyncEnabled.value && _scriptUrl.value.isNotBlank()) {
                findingItem?.let {
                    repository.pushFindingUpdateToGas(
                        _scriptUrl.value,
                        it.copy(correctiveAction = correctiveAction, status = "ACTION_SUBMITTED")
                    )
                }
            }
            _uiMessage.emit(msg)
        }
    }

    fun verifyAndCloseFinding(
        findingId: Int,
        rating: Int,
        comment: String
    ) {
        viewModelScope.launch {
            val findingItem = findings.value.find { it.id == findingId }
            if (findingItem != null && !canManageOrVerifyFinding(findingItem)) {
                _uiMessage.emit(
                    if (_appLanguage.value == AppLanguage.ID) {
                        "🔒 Akses ditolak: hanya pembuat temuan (${findingItem.inspectorName.ifBlank { "Creator" }}) yang dapat memberi bintang & menutup temuan."
                    } else {
                        "🔒 Access denied: only the creator (${findingItem.inspectorName.ifBlank { "Creator" }}) can rate & confirm close."
                    }
                )
                return@launch
            }
            if (findingItem != null && findingItem.status.uppercase() !in setOf("ACTION_SUBMITTED", "IN_REVIEW", "IN_PROGRESS")) {
                _uiMessage.emit(
                    if (_appLanguage.value == AppLanguage.ID) {
                        "⏳ Belum bisa ditutup: tunggu PIC melakukan Take Action (status In Progress) terlebih dahulu."
                    } else {
                        "⏳ Cannot close yet: awaiting PIC Take Action (In Progress) first."
                    }
                )
                return@launch
            }
            val user = currentUser.value
            val actor = if (_inspectorName.value.isNotBlank()) _inspectorName.value else (user?.displayName ?: "Lead Auditor")
            val email = user?.email ?: ""
            val role = if (_inspectorRole.value.isNotBlank()) _inspectorRole.value else "Lead HSE Inspector"

            repository.verifyAndCloseFinding(
                findingId = findingId,
                verifiedBy = actor,
                verifiedByEmail = email,
                rating = rating,
                comment = comment,
                actorRole = role
            )

            val projId = activeProject.value?.id ?: "default_proj"
            if (_activeBackendTier.value == BackendTier.ENTERPRISE_FIREBASE) {
                firestoreManager.saveFindingToFirestore(
                    FirestoreFindingDocument(
                        id = "finding_$findingId",
                        projectId = projId,
                        status = "CLOSED",
                        picRating = rating,
                        verificationRemarks = comment,
                        verifiedByUid = user?.uid ?: "",
                        verifiedTimestamp = System.currentTimeMillis()
                    )
                )
                firestoreManager.recordAuditActionLog(
                    FirestoreActionLog(
                        findingId = "finding_$findingId",
                        projectId = projId,
                        actorUid = user?.uid ?: "",
                        actorName = actor,
                        actorRole = role,
                        actionType = "VERIFIED_AND_CLOSED",
                        oldStatus = "IN_REVIEW",
                        newStatus = "CLOSED",
                        remarks = comment,
                        rating = rating
                    )
                )
                firestoreManager.pushCrossUserNotification(
                    FirestoreNotification(
                        projectId = projId,
                        findingId = findingId.toString(),
                        recipientEmail = findingItem?.assignedPicEmail ?: "",
                        senderUid = user?.uid ?: "",
                        senderName = actor,
                        senderEmail = email,
                        title = "✅ Temuan Ditutup ($rating/5 ⭐): ${findingItem?.ruleId ?: "#$findingId"}",
                        message = "Audit di ${findingItem?.area ?: "Area"} telah diverifikasi & ditutup oleh $actor.",
                        type = "CLOSED",
                        isCritical = false
                    )
                )
            }

            val msg = if (_appLanguage.value == AppLanguage.ID) {
                "Temuan berhasil diverifikasi dan DITUTUP dengan Rating $rating ⭐"
            } else {
                "Finding verified and CLOSED with Rating $rating ⭐"
            }
            SyncScheduler.enqueueImmediateSync(getApplication())
            if (_isGasSyncEnabled.value && _scriptUrl.value.isNotBlank()) {
                findingItem?.let {
                    repository.pushFindingUpdateToGas(
                        _scriptUrl.value,
                        it.copy(status = "CLOSED", satisfactionRating = rating)
                    )
                }
            }
            _uiMessage.emit(msg)
        }
    }

    fun reopenFinding(
        findingId: Int,
        reopenReason: String
    ) {
        viewModelScope.launch {
            val findingItem = findings.value.find { it.id == findingId }
            if (findingItem != null && !canManageOrVerifyFinding(findingItem)) {
                _uiMessage.emit(
                    if (_appLanguage.value == AppLanguage.ID) {
                        "🔒 Akses ditolak: hanya Auditor/Lead HSE non-PIC yang dapat membuka kembali temuan."
                    } else {
                        "🔒 Access denied: only an authorized non-PIC HSE Lead/Auditor can reopen findings."
                    }
                )
                return@launch
            }
            val user = currentUser.value
            val actor = if (_inspectorName.value.isNotBlank()) _inspectorName.value else (user?.displayName ?: "Lead Auditor")
            val email = user?.email ?: ""
            val role = if (_inspectorRole.value.isNotBlank()) _inspectorRole.value else "Lead HSE Inspector"

            repository.reopenFinding(
                findingId = findingId,
                reopenReason = reopenReason,
                actorName = actor,
                actorEmail = email,
                actorRole = role
            )

            val projId = activeProject.value?.id ?: "default_proj"
            if (_activeBackendTier.value == BackendTier.ENTERPRISE_FIREBASE) {
                firestoreManager.saveFindingToFirestore(
                    FirestoreFindingDocument(
                        id = "finding_$findingId",
                        projectId = projId,
                        status = "REJECTED"
                    )
                )
                firestoreManager.recordAuditActionLog(
                    FirestoreActionLog(
                        findingId = "finding_$findingId",
                        projectId = projId,
                        actorUid = user?.uid ?: "",
                        actorName = actor,
                        actorRole = role,
                        actionType = "REOPENED_BY_INSPECTOR",
                        oldStatus = "IN_REVIEW",
                        newStatus = "REJECTED",
                        remarks = reopenReason
                    )
                )
                firestoreManager.pushCrossUserNotification(
                    FirestoreNotification(
                        projectId = projId,
                        findingId = findingId.toString(),
                        recipientEmail = findingItem?.assignedPicEmail ?: "",
                        senderUid = user?.uid ?: "",
                        senderName = actor,
                        senderEmail = email,
                        title = "🔄 Perbaikan Ditolak: ${findingItem?.ruleId ?: "#$findingId"}",
                        message = "Catatan $actor: $reopenReason",
                        type = "REOPENED",
                        isCritical = true
                    )
                )
            }
            val msg = if (_appLanguage.value == AppLanguage.ID) {
                "Temuan ditolak dan dibuka kembali untuk perbaikan ulang."
            } else {
                "Finding rejected and reopened for corrective revision."
            }
            SyncScheduler.enqueueImmediateSync(getApplication())
            if (_isGasSyncEnabled.value && _scriptUrl.value.isNotBlank()) {
                findingItem?.let {
                    repository.pushFindingUpdateToGas(
                        _scriptUrl.value,
                        it.copy(status = "REOPENED")
                    )
                }
            }
            _uiMessage.emit(msg)
        }
    }

    fun sendFindingMessage(findingId: Int, message: String) {
        if (message.isBlank()) return
        viewModelScope.launch {
            val user = currentUser.value
            val actor = if (_inspectorName.value.isNotBlank()) _inspectorName.value else (user?.displayName ?: "User")
            val email = user?.email ?: ""
            val role = if (_inspectorRole.value.isNotBlank()) _inspectorRole.value else "HSE Team"
            val projId = activeProject.value?.id ?: "default_proj"

            val docs = repository.sendFindingCommentOrReminder(
                findingId = findingId,
                actorUid = user?.uid ?: "",
                actorName = actor,
                actorEmail = email,
                actorRole = role,
                message = message,
                isReminder = false,
                projectId = projId
            )
            if (docs != null) {
                if (_activeBackendTier.value == BackendTier.ENTERPRISE_FIREBASE) {
                    firestoreManager.recordAuditActionLog(docs.first)
                    firestoreManager.pushCrossUserNotification(docs.second)
                }
                _uiMessage.emit(if (_appLanguage.value == AppLanguage.ID) "Pesan terkirim ke tim terkait." else "Message sent to assignee.")
            }
        }
    }

    fun sendReminderPing(findingId: Int) {
        viewModelScope.launch {
            val user = currentUser.value
            val actor = if (_inspectorName.value.isNotBlank()) _inspectorName.value else (user?.displayName ?: "Inspector")
            val email = user?.email ?: ""
            val role = if (_inspectorRole.value.isNotBlank()) _inspectorRole.value else "HSE Team"
            val projId = activeProject.value?.id ?: "default_proj"

            val defaultReminder = if (_appLanguage.value == AppLanguage.ID) {
                "🔔 Pengingat Prioritas dari $actor: Mohon segera perbarui status tindak lanjut temuan ini."
            } else {
                "🔔 Priority Reminder from $actor: Please update corrective action progress on this finding."
            }

            val docs = repository.sendFindingCommentOrReminder(
                findingId = findingId,
                actorUid = user?.uid ?: "",
                actorName = actor,
                actorEmail = email,
                actorRole = role,
                message = defaultReminder,
                isReminder = true,
                projectId = projId
            )
            if (docs != null) {
                if (_activeBackendTier.value == BackendTier.ENTERPRISE_FIREBASE) {
                    firestoreManager.recordAuditActionLog(docs.first)
                    firestoreManager.pushCrossUserNotification(docs.second)
                }
                _uiMessage.emit(if (_appLanguage.value == AppLanguage.ID) "🔔 Reminder push notification dikirim!" else "🔔 Reminder push notification sent!")
            }
        }
    }

    // =========================================================================
    // Cursor-Based Pagination & Multi-Layer Smart Cache Controls
    // =========================================================================

    private data class QuadFilter(
        val projectId: String,
        val query: String,
        val status: String,
        val criteria: ActivityFilterCriteria
    )

    fun onFindingsSearchChanged(query: String) {
        _pagedFindingsState.update { it.copy(searchQuery = query) }
        findingsSearchInput.value = query
    }

    fun onFindingsFilterTabChanged(status: String) {
        _pagedFindingsState.update { it.copy(statusFilter = status) }
        findingsStatusInput.value = status
    }

    private fun resetAndLoadFindingsFirstPage(
        projectId: String,
        query: String,
        status: String,
        criteria: ActivityFilterCriteria
    ) {
        activeFindingsPageJob?.cancel()
        findingsDeltaJob?.cancel()
        findingsCursor = null
        repository.resetRemoteFindingCursor()

        _pagedFindingsState.update {
            it.copy(
                items = emptyList(),
                isInitialLoading = true,
                isAppending = false,
                appendError = null,
                endReached = false
            )
        }

        // 1. Tampilkan cache L2 Room instan (<100ms)
        val fbMgr = if (_activeBackendTier.value == BackendTier.ENTERPRISE_FIREBASE) firestoreManager else null
        activeFindingsPageJob = viewModelScope.launch {
            val res = repository.loadFindingsPage(
                projectId = projectId,
                statusFilter = status,
                query = query,
                criteria = criteria,
                cursor = null,
                firestoreManager = fbMgr,
                pageSize = LsrRepository.DEFAULT_PAGE_SIZE
            )
            res.fold(
                onSuccess = { page ->
                    findingsCursor = page.nextCursor
                    _pagedFindingsState.update {
                        it.copy(
                            items = page.items,
                            isInitialLoading = false,
                            endReached = page.endReached,
                            appendError = null
                        )
                    }
                },
                onFailure = { err ->
                    _pagedFindingsState.update {
                        it.copy(
                            isInitialLoading = false,
                            appendError = err.localizedMessage ?: AppStrings.get("paging_error_append", _appLanguage.value)
                        )
                    }
                }
            )
        }

        // 2. Stale-While-Revalidate Delta Sync di background (Enterprise Firebase only)
        if (fbMgr != null && projectId.isNotBlank()) {
            findingsDeltaJob = viewModelScope.launch {
                val deltaCount = repository.revalidateFindingsDeltaIfStale(projectId, fbMgr)
                    .getOrDefault(0)
                if (deltaCount > 0 && _pagedFindingsState.value.items.size <= LsrRepository.DEFAULT_PAGE_SIZE * 2) {
                    refreshVisibleFindingsFromCache()
                }
            }
        }
    }

    private suspend fun refreshVisibleFindingsFromCache() {
        val state = _pagedFindingsState.value
        if (state.isInitialLoading || state.isAppending) return
        val projId = activeProject.value?.id ?: ""
        val currentLimit = state.items.size.coerceAtLeast(LsrRepository.DEFAULT_PAGE_SIZE)
            .coerceAtMost(LsrRepository.MAX_L1_WINDOW_ITEMS)
        val res = repository.loadFindingsPage(
            projectId = projId,
            statusFilter = state.statusFilter,
            query = state.searchQuery.trim(),
            criteria = _findingsFilterCriteria.value,
            cursor = null,
            firestoreManager = null,
            pageSize = currentLimit
        )
        res.onSuccess { page ->
            findingsCursor = page.nextCursor
            _pagedFindingsState.update {
                it.copy(
                    items = page.items,
                    endReached = page.endReached && state.endReached
                )
            }
        }
    }

    fun loadNextFindingsPage() {
        val state = _pagedFindingsState.value
        if (state.isInitialLoading ||
            state.isAppending ||
            state.endReached ||
            state.appendError != null ||
            activeFindingsPageJob?.isActive == true
        ) {
            return
        }
        executeFindingsAppend()
    }

    fun retryFindingsAppend() {
        val state = _pagedFindingsState.value
        if (state.isAppending) return
        executeFindingsAppend()
    }

    private fun executeFindingsAppend() {
        val state = _pagedFindingsState.value
        val projId = activeProject.value?.id ?: ""
        val fbMgr = if (_activeBackendTier.value == BackendTier.ENTERPRISE_FIREBASE) firestoreManager else null
        activeFindingsPageJob = viewModelScope.launch {
            _pagedFindingsState.update { it.copy(isAppending = true, appendError = null) }
            val res = repository.loadFindingsPage(
                projectId = projId,
                statusFilter = state.statusFilter,
                query = state.searchQuery.trim(),
                criteria = _findingsFilterCriteria.value,
                cursor = findingsCursor,
                firestoreManager = fbMgr,
                pageSize = LsrRepository.DEFAULT_PAGE_SIZE
            )
            res.fold(
                onSuccess = { page ->
                    findingsCursor = page.nextCursor
                    _pagedFindingsState.update { current ->
                        val capped = LsrRepository.capL1Window(
                            existing = current.items,
                            incoming = page.items,
                            keySelector = { it.id },
                            maxItems = LsrRepository.MAX_L1_WINDOW_ITEMS
                        )
                        current.copy(
                            items = capped,
                            isAppending = false,
                            endReached = page.endReached || page.items.isEmpty(),
                            appendError = null
                        )
                    }
                },
                onFailure = { err ->
                    _pagedFindingsState.update {
                        it.copy(
                            isAppending = false,
                            appendError = err.localizedMessage ?: AppStrings.get("paging_error_append", _appLanguage.value)
                        )
                    }
                }
            )
        }
    }

    private fun reloadFeedFirstPage() {
        feedAppendJob?.cancel()
        viewModelScope.launch {
            val targetSize = _feedSummaries.value.size
                .coerceAtLeast(LsrRepository.DEFAULT_PAGE_SIZE)
                .coerceAtMost(LsrRepository.MAX_L1_WINDOW_ITEMS)
            val page = repository.loadInspectionSummariesPageByCursor(null, targetSize)
            feedCursor = page.lastOrNull()?.let { KeysetCursor(it.timestamp, it.id) }
            _feedSummaries.value = page
            _pagedFeedState.update {
                it.copy(
                    isFeedAppending = false,
                    feedAppendError = null,
                    feedEndReached = page.size < targetSize
                )
            }
        }
    }

    private fun reloadNotificationsFirstPage() {
        notifAppendJob?.cancel()
        viewModelScope.launch {
            val targetSize = _notificationsWindow.value.size
                .coerceAtLeast(LsrRepository.DEFAULT_PAGE_SIZE)
                .coerceAtMost(LsrRepository.MAX_L1_WINDOW_ITEMS)
            val page = repository.loadNotificationsPageByCursor(null, targetSize)
            notifCursor = page.lastOrNull()?.let { KeysetCursor(it.timestamp, it.id) }
            _notificationsWindow.value = page
            _pagedFeedState.update {
                it.copy(
                    isNotifAppending = false,
                    notifAppendError = null,
                    notifEndReached = page.size < targetSize
                )
            }
        }
    }

    fun loadMoreFeed() {
        val state = _pagedFeedState.value
        if (state.isFeedAppending || state.feedEndReached || feedAppendJob?.isActive == true) return
        feedAppendJob = viewModelScope.launch {
            _pagedFeedState.update { it.copy(isFeedAppending = true, feedAppendError = null) }
            try {
                val page = repository.loadInspectionSummariesPageByCursor(
                    cursor = feedCursor,
                    pageSize = LsrRepository.DEFAULT_PAGE_SIZE
                )
                feedCursor = page.lastOrNull()?.let { KeysetCursor(it.timestamp, it.id) } ?: feedCursor
                _feedSummaries.value = LsrRepository.capL1Window(
                    existing = _feedSummaries.value,
                    incoming = page,
                    keySelector = { it.id },
                    maxItems = LsrRepository.MAX_L1_WINDOW_ITEMS
                )
                _pagedFeedState.update {
                    it.copy(
                        isFeedAppending = false,
                        feedEndReached = page.size < LsrRepository.DEFAULT_PAGE_SIZE,
                        feedAppendError = null
                    )
                }
            } catch (e: Exception) {
                _pagedFeedState.update {
                    it.copy(
                        isFeedAppending = false,
                        feedAppendError = e.localizedMessage ?: AppStrings.get("paging_error_append", _appLanguage.value)
                    )
                }
            }
        }
    }

    fun loadMoreNotifications() {
        val state = _pagedFeedState.value
        if (state.isNotifAppending || state.notifEndReached || notifAppendJob?.isActive == true) return
        notifAppendJob = viewModelScope.launch {
            _pagedFeedState.update { it.copy(isNotifAppending = true, notifAppendError = null) }
            try {
                val page = repository.loadNotificationsPageByCursor(
                    cursor = notifCursor,
                    pageSize = LsrRepository.DEFAULT_PAGE_SIZE
                )
                notifCursor = page.lastOrNull()?.let { KeysetCursor(it.timestamp, it.id) } ?: notifCursor
                _notificationsWindow.value = LsrRepository.capL1Window(
                    existing = _notificationsWindow.value,
                    incoming = page,
                    keySelector = { it.id },
                    maxItems = LsrRepository.MAX_L1_WINDOW_ITEMS
                )
                _pagedFeedState.update {
                    it.copy(
                        isNotifAppending = false,
                        notifEndReached = page.size < LsrRepository.DEFAULT_PAGE_SIZE,
                        notifAppendError = null
                    )
                }
            } catch (e: Exception) {
                _pagedFeedState.update {
                    it.copy(
                        isNotifAppending = false,
                        notifAppendError = e.localizedMessage ?: AppStrings.get("paging_error_append", _appLanguage.value)
                    )
                }
            }
        }
    }

    fun loadRecordDetail(recordId: Int, onLoaded: (InspectionRecord) -> Unit) {
        viewModelScope.launch {
            val record = repository.getInspectionRecordById(recordId)
            if (record != null) {
                onLoaded(record)
            }
        }
    }

    fun onAppForegroundChanged(inForeground: Boolean) {
        val wasBackground = !_isAppForeground.value
        _isAppForeground.value = inForeground
        if (inForeground && wasBackground && currentUser.value != null && !_isInspecting.value) {
            silentBackgroundSync()
        }
    }

    private fun applyPulledGasUsers(
        pulledUsers: List<FirestoreUser>,
        pulledCompanies: List<String> = emptyList(),
        pulledLocations: List<String> = emptyList()
    ) {
        if (pulledUsers.isNotEmpty()) {
            _gasUsers.value = pulledUsers
            _eobsUserList.value = pulledUsers.map { u ->
                val role = u.getEffectiveRole()
                EObsUser(
                    name = u.displayName.ifBlank { u.email.substringBefore("@") },
                    jabatan = role,
                    company = u.getEffectiveCompany(),
                    isAdmin = role.contains("Admin", true) || role.contains("Lead", true) || role.contains("Manager", true)
                )
            }
        }

        val derivedCompanies = pulledUsers
            .map { it.company.trim() }
            .filter { it.isNotBlank() && !it.equals("Unassigned", true) }
        val configuredCompanies = _projectSetupConfig.value?.normalizedCompanies().orEmpty()
        val mergedCompanies = (pulledCompanies + derivedCompanies + configuredCompanies)
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }

        val currentSettings = _eobsMasterSettings.value
        val mergedLocations = if (pulledLocations.isNotEmpty()) {
            (pulledLocations + _projectSetupConfig.value?.normalizedLocations().orEmpty())
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }
        } else {
            currentSettings.locations
        }

        if (mergedCompanies.isNotEmpty() || mergedLocations.isNotEmpty()) {
            _eobsMasterSettings.value = currentSettings.copy(
                contractors = if (mergedCompanies.isNotEmpty()) mergedCompanies else currentSettings.contractors,
                locations = mergedLocations,
                findingTypes = EObsMasterSettings.normalizeFindingTypes(currentSettings.findingTypes),
                severities = EObsMasterSettings.normalizeNegativeSeverities(currentSettings.severities)
            )
        }

        // Also keep activeProject setup config synced when Spreadsheet updates companies/locations/users
        val setupCfg = _projectSetupConfig.value
        if (setupCfg != null && (mergedCompanies.isNotEmpty() || pulledUsers.isNotEmpty())) {
            val updatedCfg = setupCfg.copy(
                companies = mergedCompanies.ifEmpty { setupCfg.companies },
                locations = mergedLocations.ifEmpty { setupCfg.locations },
                users = if (pulledUsers.isNotEmpty()) {
                    pulledUsers.map { u ->
                        OnboardingUserDraft(
                            name = u.displayName,
                            email = u.email,
                            role = u.getEffectiveRole(),
                            company = u.getEffectiveCompany()
                        )
                    }
                } else setupCfg.users
            )
            if (updatedCfg != setupCfg) {
                _projectSetupConfig.value = updatedCfg
                sharedPrefs.edit().putString("project_setup_config", updatedCfg.toJsonString()).apply()
            }
        }

        val loggedInEmail = currentUser.value?.email?.trim()?.lowercase() ?: return
        val matched = pulledUsers.find { it.email.trim().lowercase() == loggedInEmail } ?: return
        val effectiveRole = matched.getEffectiveRole()
        val effectiveCompany = matched.getEffectiveCompany()
        if (matched.displayName.isNotBlank()) _inspectorName.value = matched.displayName
        _companyName.value = effectiveCompany
        _inspectorRole.value = effectiveRole
        authManager.updateProfileLocal(effectiveCompany, effectiveRole, _inspectorCert.value)
    }

    /**
     * Stale-While-Revalidate silent background sync:
     * UI renders immediately from Room & Firestore 100MB disk cache,
     * while latest Sheets (doGet) & Firestore delta sync quietly in background.
     */
    private fun silentBackgroundSync() {
        viewModelScope.launch {
            if (_isCloudSyncing.value) return@launch
            _isCloudSyncing.value = true
            try {
                if (_activeBackendTier.value == BackendTier.ENTERPRISE_FIREBASE) {
                    firestoreManager.syncDeltaForActiveProject()
                }
                if (_isGasSyncEnabled.value && SecurityNetworkClient.isValidHttpsUrl(_scriptUrl.value)) {
                    val pullRes = repository.pullFromGasWebhook(_scriptUrl.value)
                    if (pullRes.isSuccess) {
                        consecutiveGasFailures = 0
                        pullRes.getOrNull()?.let { stats ->
                            applyPulledGasUsers(stats.users, stats.companies, stats.locations)
                        }
                    } else {
                        consecutiveGasFailures++
                    }
                } else {
                    consecutiveGasFailures = 0
                }
                val eobsCfg = _eobsGatewayConfig.value
                val eobsTok = _eobsToken.value
                if (_eobsUser.value != null && eobsTok.isNotBlank() && !eobsTok.startsWith("demo_")) {
                    eobsRepository.fetchSettings(eobsCfg, eobsTok).onSuccess { remoteSettings ->
                        _eobsMasterSettings.value = remoteSettings.copy(
                            contractors = remoteSettings.contractors.ifEmpty { _eobsMasterSettings.value.contractors },
                            locations = remoteSettings.locations.ifEmpty { _eobsMasterSettings.value.locations }
                        )
                    }
                    refreshEObsFeedInternal(eobsCfg, reset = true)
                    refreshEObsTrackerInternal(eobsCfg)
                }
                val now = System.currentTimeMillis()
                _lastCloudSyncAt.value = now
                sharedPrefs.edit().putLong("last_cloud_sync_at", now).apply()
            } catch (_: Exception) {
                consecutiveGasFailures++
            } finally {
                _isCloudSyncing.value = false
            }
        }
    }

    fun refreshAllData() {
        viewModelScope.launch {
            _isRefreshing.value = true
            _isCloudSyncing.value = true
            var gasSummary = ""
            try {
                if (_activeBackendTier.value == BackendTier.ENTERPRISE_FIREBASE) {
                    firestoreManager.refreshData()
                    firestoreManager.syncDeltaForActiveProject()
                }
                SyncScheduler.enqueueImmediateSync(getApplication())

                if (_isGasSyncEnabled.value && SecurityNetworkClient.isValidHttpsUrl(_scriptUrl.value)) {
                    val pullRes = repository.pullFromGasWebhook(_scriptUrl.value)
                    pullRes.onSuccess { stats ->
                        applyPulledGasUsers(stats.users, stats.companies, stats.locations)
                        if (stats.inspectionsAdded > 0 || stats.findingsMerged > 0 || stats.users.isNotEmpty()) {
                            gasSummary = if (_appLanguage.value == AppLanguage.ID) {
                                " (+${stats.inspectionsAdded} audit, ${stats.findingsMerged} temuan, ${stats.users.size} user)"
                            } else {
                                " (+${stats.inspectionsAdded} audits, ${stats.findingsMerged} findings, ${stats.users.size} users)"
                            }
                        }
                    }
                }

                val eobsCfg = _eobsGatewayConfig.value
                val eobsTok = _eobsToken.value
                if (_eobsUser.value != null && eobsTok.isNotBlank() && !eobsTok.startsWith("demo_")) {
                    eobsRepository.flushPendingOutbox(eobsCfg, eobsTok, _eobsUser.value!!)
                    eobsRepository.fetchSettings(eobsCfg, eobsTok).onSuccess { remoteSettings ->
                        _eobsMasterSettings.value = remoteSettings.copy(
                            contractors = remoteSettings.contractors.ifEmpty { _eobsMasterSettings.value.contractors },
                            locations = remoteSettings.locations.ifEmpty { _eobsMasterSettings.value.locations }
                        )
                    }
                    refreshEObsFeedInternal(eobsCfg, reset = true)
                    refreshEObsTrackerInternal(eobsCfg)
                }

                val now = System.currentTimeMillis()
                _lastCloudSyncAt.value = now
                sharedPrefs.edit().putLong("last_cloud_sync_at", now).apply()
            } finally {
                _isRefreshing.value = false
                _isCloudSyncing.value = false
            }
            val msg = if (_appLanguage.value == AppLanguage.ID) {
                "Sinkronisasi selesai$gasSummary."
            } else {
                "Sync complete$gasSummary."
            }
            _uiMessage.emit(msg)
        }
    }

    fun retryPendingSync() {
        SyncScheduler.enqueueImmediateSync(getApplication())
        viewModelScope.launch {
            _isCloudSyncing.value = true
            try {
                if (_activeBackendTier.value == BackendTier.ENTERPRISE_FIREBASE) {
                    firestoreManager.syncDeltaForActiveProject()
                }
                if (_isGasSyncEnabled.value && SecurityNetworkClient.isValidHttpsUrl(_scriptUrl.value)) {
                    repository.pullFromGasWebhook(_scriptUrl.value).onSuccess { stats ->
                        applyPulledGasUsers(stats.users, stats.companies, stats.locations)
                    }
                }
                val now = System.currentTimeMillis()
                _lastCloudSyncAt.value = now
                sharedPrefs.edit().putLong("last_cloud_sync_at", now).apply()
            } finally {
                _isCloudSyncing.value = false
            }
            val msg = if (_appLanguage.value == AppLanguage.ID) {
                "Antrean sinkronisasi & tarik data Sheets dijalankan."
            } else {
                "Sync queue & Sheets pull triggered."
            }
            _uiMessage.emit(msg)
        }
    }

    fun deleteReadNotifications() {
        viewModelScope.launch {
            repository.deleteReadNotifications()
            val msg = if (_appLanguage.value == AppLanguage.ID) {
                "Notifikasi yang sudah dibaca dibersihkan."
            } else {
                "Read notifications cleared."
            }
            _uiMessage.emit(msg)
        }
    }

    fun attachFindingEvidencePhoto(findingId: Int, captured: CapturedEvidenceResult) {
        viewModelScope.launch {
            val actor = _inspectorName.value.ifBlank { currentUser.value?.displayName ?: "Field User" }
            repository.attachFindingEvidencePhoto(
                findingId = findingId,
                captured = captured,
                actorName = actor
            )
            if (_isGasSyncEnabled.value && SecurityNetworkClient.isValidHttpsUrl(_scriptUrl.value)) {
                database.lsrDao().getFindingById(findingId)?.let { updatedFinding ->
                    repository.pushFindingUpdateToGas(
                        scriptUrl = _scriptUrl.value,
                        finding = updatedFinding,
                        markSyncedOnSuccess = !_isFirebaseSyncEnabled.value
                    )
                }
            }
            SyncScheduler.enqueueImmediateSync(getApplication())
            val msg = if (_appLanguage.value == AppLanguage.ID) {
                "Foto bukti (${captured.file.length() / 1024} KB) tersimpan & siap sinkron."
            } else {
                "Evidence photo (${captured.file.length() / 1024} KB) saved & queued."
            }
            _uiMessage.emit(msg)
        }
    }

    fun exportRecordToPdf(record: InspectionRecord, onReady: (Uri) -> Unit) {
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) {
                ReportExporter.exportAuditPdf(
                    context = getApplication(),
                    record = record,
                    checklistItems = checklistItems.value,
                    language = _appLanguage.value
                )
            }
            onReady(uri)
        }
    }

    fun exportBatchCsv(onReady: (Uri) -> Unit) {
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) {
                ReportExporter.exportBatchCsv(
                    context = getApplication(),
                    summaries = feedSummaries.value,
                    findings = findings.value
                )
            }
            onReady(uri)
        }
    }

    fun markNotificationRead(id: Int) {
        viewModelScope.launch {
            repository.markNotificationRead(id)
        }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            repository.markAllNotificationsRead()
            val msg = if (_appLanguage.value == AppLanguage.ID) "Semua notifikasi ditandai telah dibaca." else "All notifications marked as read."
            _uiMessage.emit(msg)
        }
    }

    fun clearNotifications() {
        viewModelScope.launch {
            repository.clearNotifications()
        }
    }

    fun nextQuestion() {
        val listSize = filteredChecklistItems.value.size
        if (_currentIndex.value < listSize - 1) {
            _currentIndex.value += 1
        }
    }

    fun prevQuestion() {
        if (_currentIndex.value > 0) {
            _currentIndex.value -= 1
        }
    }

    fun selectQuestionIndex(index: Int) {
        if (index in filteredChecklistItems.value.indices) {
            _currentIndex.value = index
        }
    }

    fun saveDraft() {
        viewModelScope.launch {
            val msg = AppStrings.get("draft_saved_msg", _appLanguage.value)
            _uiMessage.emit(msg)
            _isInspecting.value = false
        }
    }

    fun attachSurveyQuestionPhoto(questionId: String, captured: CapturedEvidenceResult) {
        _activeAnswerPhotos.update { it + (questionId to captured) }
    }

    fun clearSurveyQuestionPhoto(questionId: String) {
        _activeAnswerPhotos.update { it - questionId }
    }

    fun resetDraft() {
        viewModelScope.launch {
            repository.clearActiveAnswers()
            _activeAnswerPhotos.value = emptyMap()
            _currentIndex.value = 0
            val msg = AppStrings.get("draft_cleared_msg", _appLanguage.value)
            _uiMessage.emit(msg)
        }
    }

    fun updateFindingStatus(findingId: Int, status: String, correctiveAction: String) {
        viewModelScope.launch {
            repository.updateFinding(findingId, status, correctiveAction)
            SyncScheduler.enqueueImmediateSync(getApplication())
            val msg = if (_appLanguage.value == AppLanguage.ID) {
                "Status temuan berhasil diubah menjadi $status"
            } else {
                "Finding status updated to $status"
            }
            _uiMessage.emit(msg)
        }
    }

    fun submitReport(
        entryFlag: String = "ON_TIME",
        incidentDate: String = "",
        lateEntryReason: String = ""
    ) {
        if (_isSubmitting.value) return
        if (_area.value.isBlank() || _inspectionCompany.value.isBlank()) {
            viewModelScope.launch {
                _uiMessage.emit(AppStrings.get("lsr_context_required_title", _appLanguage.value))
            }
            return
        }
        _isSubmitting.value = true
        viewModelScope.launch {
            try {
                val locResult = LocationGuard.acquireVerifiedLocation(getApplication())
                val locationFix = when (locResult) {
                    is LocationCheckResult.VerifiedFix -> locResult
                    is LocationCheckResult.MockDetected -> {
                        _uiMessage.emit("🚨 ${locResult.message}")
                        return@launch
                    }
                    is LocationCheckResult.Unavailable -> {
                        _uiMessage.emit("📍 ${locResult.reason}")
                        return@launch
                    }
                }

                val applicableItems = filteredChecklistItems.value
                val applicableItemIds = applicableItems.map { it.id }.toSet()

                val activeList = _activeAnswers.value.values
                    .filter { applicableItemIds.contains(it.id) }
                    .map {
                        ActiveAnswer(
                            questionId = it.id,
                            answer = it.answer.name,
                            notes = it.notes,
                            assignedPicName = it.assignedPicName,
                            assignedPicEmail = it.assignedPicEmail,
                            assignedPicRole = it.assignedPicRole
                        )
                    }

                val chosenModules = if (_selectedCategories.value.isEmpty()) {
                    availableCategories.value
                } else {
                    _selectedCategories.value.toList()
                }

                val user = currentUser.value
                val projId = activeProject.value?.id ?: ""
                val inspectedCompany = _inspectionCompany.value.trim()
                val result = repository.submitInspection(
                    inspectorName = _inspectorName.value,
                    area = _area.value,
                    activeAnswers = activeList,
                    checklistItems = applicableItems,
                    applicableModules = chosenModules,
                    scriptUrl = _scriptUrl.value,
                    isGasSyncEnabled = _isGasSyncEnabled.value,
                    firebaseUrl = _firebaseUrl.value,
                    isFirebaseSyncEnabled = _isFirebaseSyncEnabled.value,
                    userUid = user?.uid ?: "",
                    userEmail = user?.email ?: "",
                    projectId = projId,
                    company = inspectedCompany,
                    notifPicAlerts = _notifPicAlerts.value,
                    notifCriticalAlerts = _notifCriticalAlerts.value,
                    locationFix = locationFix,
                    entryFlag = entryFlag,
                    incidentDate = incidentDate,
                    lateEntryReason = lateEntryReason,
                    answerPhotos = _activeAnswerPhotos.value
                )

                // Push cross-user notifications for newly assigned PICs & critical alerts (Enterprise Firebase only)
                if (_activeBackendTier.value == BackendTier.ENTERPRISE_FIREBASE && projId.isNotBlank()) {
                    val itemMap = applicableItems.associateBy { it.id }
                    activeList.filter { it.answer == AnswerType.NO.name }.forEach { ans ->
                        val rule = itemMap[ans.questionId]
                        if (ans.assignedPicName.isNotBlank() && ans.assignedPicEmail.isNotBlank()) {
                            firestoreManager.pushCrossUserNotification(
                                FirestoreNotification(
                                    projectId = projId,
                                    findingId = ans.questionId,
                                    recipientEmail = ans.assignedPicEmail,
                                    senderUid = user?.uid ?: "",
                                    senderName = _inspectorName.value,
                                    senderEmail = user?.email ?: "",
                                    title = "⚠️ Tugas Temuan Baru: ${ans.questionId}",
                                    message = "Ditugaskan oleh ${_inspectorName.value} di ${_area.value}: ${rule?.item_text ?: ""}",
                                    type = "ASSIGNMENT",
                                    isCritical = rule?.is_critical ?: false
                                )
                            )
                        } else if (rule?.is_critical == true) {
                            firestoreManager.pushCrossUserNotification(
                                FirestoreNotification(
                                    projectId = projId,
                                    findingId = ans.questionId,
                                    senderUid = user?.uid ?: "",
                                    senderName = _inspectorName.value,
                                    senderEmail = user?.email ?: "",
                                    title = "🚨 Temuan Kritis LSR: ${ans.questionId}",
                                    message = "Risiko fatal di ${_area.value} ($inspectedCompany): ${rule.item_text}",
                                    type = "CRITICAL",
                                    isCritical = true,
                                    isBroadcast = true
                                )
                            )
                        }
                    }
                }

                SyncScheduler.enqueueImmediateSync(getApplication())

                if (result.isSuccess) {
                    _uiMessage.emit(AppStrings.get("inspection_success_msg", _appLanguage.value))
                    _activeAnswerPhotos.value = emptyMap()
                    _area.value = ""
                    _inspectionCompany.value = ""
                    sharedPrefs.edit()
                        .remove("area_name")
                        .remove("lsr_inspection_company")
                        .apply()
                    _isInspecting.value = false
                    _currentIndex.value = 0
                } else {
                    val errorMsg = result.exceptionOrNull()?.message ?: "Gagal mengirim data."
                    _uiMessage.emit(errorMsg)
                    _isInspecting.value = false
                    _currentIndex.value = 0
                }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    // ==================== e.Obs Native Module & Dual-Gateway (Cloudflare SaaS / Own GAS) ====================

    private fun getOrCreateDeviceId(): String {
        val existing = sharedPrefs.getString("eobs_device_id", "")
        if (!existing.isNullOrBlank()) return existing
        val created = "AND-${UUID.randomUUID().toString().take(12).uppercase()}"
        sharedPrefs.edit().putString("eobs_device_id", created).apply()
        return created
    }

    fun saveEObsGatewayConfig(newConfig: EObsGatewayConfig) {
        val normalized = newConfig.copy(
            cloudflareUrl = newConfig.effectiveCloudflareUrl(),
            clientId = newConfig.clientId.trim(),
            ownGasUrl = newConfig.ownGasUrl.trim(),
            ownTrackerGasUrl = newConfig.ownTrackerGasUrl.trim(),
            groqApiKey = newConfig.groqApiKey.trim()
        )
        val endpointUrl = if (normalized.mode == EObsGatewayMode.CLOUDFLARE_SAAS) normalized.cloudflareUrl else normalized.ownGasUrl
        if (endpointUrl.isNotBlank() && !SecurityNetworkClient.isValidHttpsUrl(endpointUrl)) {
            viewModelScope.launch {
                _uiMessage.emit("🔒 Gateway wajib menggunakan HTTPS (TLS 1.3). HTTP cleartext ditolak.")
            }
            return
        }
        if (normalized.ownTrackerGasUrl.isNotBlank() && !SecurityNetworkClient.isValidHttpsUrl(normalized.ownTrackerGasUrl)) {
            viewModelScope.launch {
                _uiMessage.emit("🔒 Tracker GAS URL wajib menggunakan HTTPS (TLS 1.3).")
            }
            return
        }
        val prevKey = _eobsGatewayConfig.value.tenantKey()
        _eobsGatewayConfig.value = normalized
        sharedPrefs.edit().apply {
            putString("eobs_gateway_mode", normalized.mode.name)
            putString("eobs_cf_url", normalized.cloudflareUrl)
            putString("eobs_client_id", normalized.clientId)
            putString("eobs_own_gas_url", normalized.ownGasUrl)
            putString("eobs_own_tracker_url", normalized.ownTrackerGasUrl)
            apply()
        }
        SecurityVault.writeSecurePref(authPrefs, "eobs_groq_key", normalized.groqApiKey)

        if (prevKey != normalized.tenantKey()) {
            eobsNextCursor = null
            eobsEtag = null
            _eobsHasMore.value = false
            _eobsTrackerItems.value = emptyList()
            // Clear stale session when switching gateway/tenant
            logoutEObs(silent = true)
        }
        viewModelScope.launch {
            _uiMessage.emit(
                if (_appLanguage.value == AppLanguage.ID)
                    "Konfigurasi Gateway e.Obs disimpan (${if (normalized.mode == EObsGatewayMode.CLOUDFLARE_SAAS) "Cloudflare SaaS" else "GAS Mandiri"})."
                else
                    "e.Obs Gateway saved (${if (normalized.mode == EObsGatewayMode.CLOUDFLARE_SAAS) "Cloudflare SaaS" else "Own GAS"})."
            )
        }
    }

    fun clearEObsAuthError() {
        _eobsAuthError.value = null
    }

    fun loginEObs(username: String, code: String) {
        if (_eobsIsLoading.value) return
        _eobsAuthError.value = null
        _eobsIsLoading.value = true
        viewModelScope.launch {
            try {
                val cfg = _eobsGatewayConfig.value
                val res = eobsRepository.login(cfg, username, code, getOrCreateDeviceId())
                if (res.isSuccess) {
                    val data = res.getOrThrow()
                    val updatedCfg = if (data.clientId.isNotBlank() && data.clientId != cfg.clientId) {
                        cfg.copy(clientId = data.clientId).also {
                            _eobsGatewayConfig.value = it
                            sharedPrefs.edit().putString("eobs_client_id", it.clientId).apply()
                        }
                    } else cfg

                    _eobsToken.value = data.token
                    _eobsUser.value = data.user
                    _eobsUserList.value = data.userList
                    _eobsMasterSettings.value = data.settings
                    SecurityVault.writeSecurePref(authPrefs, "eobs_token", data.token)
                    authPrefs.edit().apply {
                        putString("eobs_user_name", data.user.name)
                        putString("eobs_user_jabatan", data.user.jabatan)
                        putString("eobs_user_company", data.user.company)
                        putBoolean("eobs_user_admin", data.user.isAdmin)
                        apply()
                    }
                    eobsNextCursor = null
                    eobsEtag = null
                    refreshEObsFeedInternal(updatedCfg, reset = true)
                    refreshEObsTrackerInternal(updatedCfg)
                    _uiMessage.emit(
                        if (_appLanguage.value == AppLanguage.ID) "Terhubung ke e.Obs sebagai ${data.user.name}"
                        else "Connected to e.Obs as ${data.user.name}"
                    )
                } else {
                    _eobsAuthError.value = res.exceptionOrNull()?.message ?: "Login gagal."
                }
            } finally {
                _eobsIsLoading.value = false
            }
        }
    }

    fun logoutEObs(silent: Boolean = false) {
        _eobsToken.value = ""
        _eobsUser.value = null
        _eobsUserList.value = emptyList()
        _eobsTrackerItems.value = emptyList()
        eobsNextCursor = null
        eobsEtag = null
        _eobsHasMore.value = false
        authPrefs.edit().apply {
            remove("eobs_token")
            remove("eobs_user_name")
            remove("eobs_user_jabatan")
            remove("eobs_user_company")
            remove("eobs_user_admin")
            apply()
        }
        if (!silent) {
            viewModelScope.launch {
                _uiMessage.emit(
                    if (_appLanguage.value == AppLanguage.ID) "Sesi e.Obs diakhiri." else "Signed out of e.Obs session."
                )
            }
        }
    }

    fun refreshEObsFeed(reset: Boolean = true) {
        if (_eobsIsLoading.value) return
        viewModelScope.launch {
            _eobsIsLoading.value = true
            try {
                val cfg = _eobsGatewayConfig.value
                val user = _eobsUser.value
                if (user != null) {
                    eobsRepository.flushPendingOutbox(cfg, _eobsToken.value, user)
                    eobsRepository.fetchSettings(cfg, _eobsToken.value).onSuccess {
                        _eobsMasterSettings.value = it
                    }
                }
                refreshEObsFeedInternal(cfg, reset = reset)
            } finally {
                _eobsIsLoading.value = false
            }
        }
    }

    fun loadMoreEObsFeed() {
        if (_eobsIsLoading.value || !_eobsHasMore.value) return
        viewModelScope.launch {
            _eobsIsLoading.value = true
            try {
                refreshEObsFeedInternal(_eobsGatewayConfig.value, reset = false)
            } finally {
                _eobsIsLoading.value = false
            }
        }
    }

    private suspend fun refreshEObsFeedInternal(cfg: EObsGatewayConfig, reset: Boolean) {
        if (reset) {
            eobsNextCursor = null
        }
        val res = eobsRepository.fetchFeed(
            config = cfg,
            token = _eobsToken.value,
            cursor = if (reset) null else eobsNextCursor,
            etag = if (reset) eobsEtag else null,
            limit = 25
        )
        res.onSuccess { feed ->
            if (!feed.notModified) {
                eobsNextCursor = feed.nextCursor
                _eobsHasMore.value = feed.hasMore
                eobsEtag = feed.etag
            }
        }.onFailure { err ->
            if (reset) {
                _uiMessage.emit(err.message ?: "Gagal memuat feed e.Obs.")
            }
        }
    }

    fun refreshEObsTracker() {
        viewModelScope.launch {
            _eobsIsLoading.value = true
            try {
                refreshEObsTrackerInternal(_eobsGatewayConfig.value)
            } finally {
                _eobsIsLoading.value = false
            }
        }
    }

    private suspend fun refreshEObsTrackerInternal(cfg: EObsGatewayConfig) {
        eobsRepository.fetchTracker(cfg, _eobsToken.value).onSuccess { list ->
            _eobsTrackerItems.value = list
        }
    }

    fun requestEObsAiAssist(
        description: String,
        contractor: String,
        location: String,
        onResult: (EObsAiAssistResult) -> Unit
    ) {
        if (_eobsIsAiLoading.value) return
        _eobsIsAiLoading.value = true
        viewModelScope.launch {
            try {
                val res = eobsRepository.requestAiAssist(
                    config = _eobsGatewayConfig.value,
                    token = _eobsToken.value,
                    description = description,
                    contractor = contractor,
                    location = location,
                    settings = _eobsMasterSettings.value
                )
                if (res.isSuccess) {
                    onResult(res.getOrThrow())
                } else {
                    _uiMessage.emit(res.exceptionOrNull()?.message ?: "AI HSE Assist gagal.")
                }
            } finally {
                _eobsIsAiLoading.value = false
            }
        }
    }

    fun submitEObsObservation(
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
        entryFlag: String = "ON_TIME",
        incidentDate: String = "",
        lateEntryReason: String = "",
        onSuccess: () -> Unit
    ) {
        if (_eobsIsSubmitting.value) return
        val user = _eobsUser.value ?: EObsUser(
            name = _inspectorName.value.ifBlank { "Inspector" },
            jabatan = _inspectorRole.value,
            company = _companyName.value
        )
        _eobsIsSubmitting.value = true
        viewModelScope.launch {
            try {
                val locCheck = LocationGuard.acquireVerifiedLocation(getApplication())
                val locationFix = when (locCheck) {
                    is LocationCheckResult.VerifiedFix -> locCheck
                    is LocationCheckResult.MockDetected -> {
                        _uiMessage.emit("🚨 ${locCheck.message}")
                        return@launch
                    }
                    is LocationCheckResult.Unavailable -> {
                        _uiMessage.emit("📍 ${locCheck.reason}")
                        return@launch
                    }
                }
                val res = eobsRepository.submitNewObservation(
                    config = _eobsGatewayConfig.value,
                    token = _eobsToken.value,
                    reporter = user,
                    contractor = contractor,
                    location = location,
                    description = description,
                    findingType = findingType,
                    hazardType = hazardType,
                    severity = severity,
                    correctiveAction = correctiveAction,
                    dueDate = dueDate,
                    assignedTo = assignedTo,
                    capturedEvidence = capturedEvidence,
                    locationFix = locationFix,
                    entryFlag = entryFlag,
                    incidentDate = incidentDate,
                    lateEntryReason = lateEntryReason
                )
                if (res.isSuccess) {
                    val saved = res.getOrThrow()
                    if (assignedTo.isNotBlank()) {
                        database.lsrDao().insertNotification(
                            AppNotification(
                                title = "e.Obs PIC: ${saved.observationId}",
                                message = "$assignedTo ditugaskan sebagai PIC untuk $hazardType di $location ($contractor).",
                                type = "PIC_ASSIGNMENT",
                                ruleId = saved.observationId,
                                senderName = user.name,
                                recipientName = assignedTo,
                                timestamp = System.currentTimeMillis()
                            )
                        )
                    }
                    _uiMessage.emit(
                        if (saved.isSynced)
                            (if (_appLanguage.value == AppLanguage.ID) "Observasi ${saved.observationId} berhasil dikirim!" else "Observation ${saved.observationId} submitted!")
                        else
                            (if (_appLanguage.value == AppLanguage.ID) "Disimpan ke antrean offline e.Obs." else "Saved to e.Obs offline queue.")
                    )
                    onSuccess()
                    refreshEObsFeedInternal(_eobsGatewayConfig.value, reset = true)
                    refreshEObsTrackerInternal(_eobsGatewayConfig.value)
                } else {
                    _uiMessage.emit(res.exceptionOrNull()?.message ?: "Gagal mengirim observasi.")
                }
            } finally {
                _eobsIsSubmitting.value = false
            }
        }
    }

    fun updateEObsObservationAction(
        entity: EObsObservationEntity,
        newStatus: String,
        notes: String,
        rating: Int = 0,
        capturedEvidence: CapturedEvidenceResult? = null,
        onDone: () -> Unit = {}
    ) {
        if (_eobsIsSubmitting.value) return
        val actor = _eobsUser.value?.name?.takeIf { it.isNotBlank() }
            ?: _inspectorName.value.ifBlank { currentUser.value?.displayName.orEmpty().ifBlank { "Inspector" } }
        val isId = _appLanguage.value == AppLanguage.ID
        val normalizedTarget = newStatus.trim()
        val guardFailure: String? = when {
            normalizedTarget.equals("In Progress", ignoreCase = true) -> {
                if (!EObsTrackerStats.canUserTakeEObsAction(entity, actor)) {
                    if (isId) "🔒 Hanya PIC yang ditugaskan (${entity.assignedTo.ifBlank { "-" }}) yang dapat melakukan Take Action saat status Open."
                    else "🔒 Only the assigned PIC (${entity.assignedTo.ifBlank { "-" }}) can take action while status is Open."
                } else null
            }
            normalizedTarget.equals("Closed", ignoreCase = true) -> {
                if (!EObsTrackerStats.canUserConfirmCloseEObs(entity, actor)) {
                    if (isId) "🔒 Hanya pembuat observasi (${entity.reportedBy.ifBlank { "-" }}) yang dapat Confirm Close & beri bintang setelah status In Progress."
                    else "🔒 Only the creator (${entity.reportedBy.ifBlank { "-" }}) can confirm close & rate once status is In Progress."
                } else null
            }
            normalizedTarget.equals("Open", ignoreCase = true) -> {
                if (!EObsTrackerStats.canUserReopenEObs(entity, actor)) {
                    if (isId) "🔒 Hanya pembuat observasi (${entity.reportedBy.ifBlank { "-" }}) yang dapat membuka ulang observasi ini."
                    else "🔒 Only the creator (${entity.reportedBy.ifBlank { "-" }}) can reopen this observation."
                } else null
            }
            else -> null
        }
        if (guardFailure != null) {
            viewModelScope.launch { _uiMessage.emit(guardFailure) }
            return
        }
        _eobsIsSubmitting.value = true
        viewModelScope.launch {
            try {
                val locCheck = LocationGuard.acquireVerifiedLocation(getApplication())
                val locationFix = when (locCheck) {
                    is LocationCheckResult.VerifiedFix -> locCheck
                    is LocationCheckResult.MockDetected -> {
                        _uiMessage.emit("🚨 ${locCheck.message}")
                        return@launch
                    }
                    is LocationCheckResult.Unavailable -> {
                        _uiMessage.emit("📍 ${locCheck.reason}")
                        return@launch
                    }
                }
                val res = eobsRepository.updateObservationAction(
                    config = _eobsGatewayConfig.value,
                    token = _eobsToken.value,
                    entity = entity,
                    newStatus = newStatus,
                    notes = notes,
                    rating = rating,
                    actorName = actor,
                    locationFix = locationFix,
                    capturedEvidence = capturedEvidence
                )
                if (res.isSuccess) {
                    _uiMessage.emit(
                        if (_appLanguage.value == AppLanguage.ID) "Event status baru ditambahkan ke Audit Ledger ($newStatus)." else "New status event appended to Audit Ledger ($newStatus)."
                    )
                    onDone()
                    refreshEObsTrackerInternal(_eobsGatewayConfig.value)
                } else {
                    _uiMessage.emit(res.exceptionOrNull()?.message ?: "Gagal memperbarui observasi.")
                }
            } finally {
                _eobsIsSubmitting.value = false
            }
        }
    }

    fun sendEObsReminder(observationId: String) {
        val sender = _eobsUser.value?.name ?: _inspectorName.value.ifBlank { "HSE Inspector" }
        viewModelScope.launch {
            val res = eobsRepository.sendReminder(_eobsGatewayConfig.value, _eobsToken.value, observationId, sender)
            _uiMessage.emit(res.getOrElse { it.message ?: "Gagal mengirim pengingat." })
        }
    }

    fun flushEObsOutbox() {
        val user = _eobsUser.value ?: return
        viewModelScope.launch {
            val count = eobsRepository.flushPendingOutbox(_eobsGatewayConfig.value, _eobsToken.value, user)
            if (count > 0) {
                _uiMessage.emit(
                    if (_appLanguage.value == AppLanguage.ID) "$count observasi offline tersinkronkan." else "$count offline observations synced."
                )
                refreshEObsFeedInternal(_eobsGatewayConfig.value, reset = true)
            }
        }
    }

    fun exportChecklistJson(): String = checklistStore.exportAsJson()

    fun importChecklistJson(json: String): Boolean {
        val result = checklistStore.importFromJson(json)
        viewModelScope.launch {
            if (result.isSuccess) {
                val count = result.getOrNull()?.size ?: 0
                _uiMessage.emit("${AppStrings.get("import_success", _appLanguage.value)} $count ${AppStrings.get("import_items_count", _appLanguage.value)}")
            } else {
                _uiMessage.emit(AppStrings.get("import_error", _appLanguage.value))
            }
        }
        return result.isSuccess
    }

    fun resetChecklistToDefault() {
        checklistStore.resetToDefault()
        viewModelScope.launch {
            _uiMessage.emit(AppStrings.get("reset_default_btn", _appLanguage.value))
        }
    }

    fun getSampleTemplateJson(): String = checklistStore.getSampleTemplateJson()

    companion object {
        fun resolveContextFormModule(activeFeedModule: FeedModule): FeedModule = activeFeedModule

        // SHA-256 of default Admin Database Setup password (never stored in plain text)
        const val DEFAULT_ADMIN_PASSWORD_HASH =
            "a641a87f7d42b81817a4eaf9bbd58b5d4fa062235037b83505596432c5b8b09a"

        fun sha256Hex(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun verifyAdminDatabasePassword(input: String): Boolean {
            val clean = input.trim()
            if (clean.isEmpty()) return false
            return sha256Hex(clean) == DEFAULT_ADMIN_PASSWORD_HASH
        }

        fun canSubmitFindingAction(
            userEmail: String,
            userName: String,
            finding: FindingItem
        ): Boolean {
            val statusNorm = finding.status.trim().uppercase()
            if (statusNorm !in setOf("OPEN", "REOPENED", "")) return false
            val cleanEmail = userEmail.trim().lowercase()
            val cleanPicEmail = finding.assignedPicEmail.trim().lowercase()
            val hasPicEmail = cleanPicEmail.isNotBlank()
            val hasPicName = finding.assignedPicName.isNotBlank() &&
                !finding.assignedPicName.equals("Unassigned / HSE Field Team", ignoreCase = true)
            if (!hasPicEmail && !hasPicName) return false
            val emailMatch = hasPicEmail && cleanEmail.isNotBlank() && cleanEmail == cleanPicEmail
            val nameMatch = hasPicName && userName.isNotBlank() &&
                EObsTrackerStats.isSamePerson(userName, finding.assignedPicName)
            return emailMatch || nameMatch
        }

        fun canManageOrVerifyFinding(
            userEmail: String,
            userRole: String,
            finding: FindingItem,
            userName: String = "",
            userUid: String = ""
        ): Boolean {
            val cleanRole = userRole.trim().lowercase()
            val isPrivilegedRole = cleanRole.contains("lead") ||
                cleanRole.contains("auditor") ||
                cleanRole.contains("inspector") ||
                cleanRole.contains("hsse") ||
                cleanRole.contains("officer") ||
                cleanRole.contains("supervisor") ||
                cleanRole.contains("manager") ||
                cleanRole.contains("admin")
            val isContractorOnlyPic = cleanRole.contains("pic") && !isPrivilegedRole
            if (isContractorOnlyPic || !isPrivilegedRole) return false
            val cleanEmail = userEmail.trim().lowercase()
            val cleanPicEmail = finding.assignedPicEmail.trim().lowercase()
            val isAssignedPic = (cleanEmail.isNotBlank() && cleanPicEmail.isNotBlank() && cleanEmail == cleanPicEmail) ||
                (userName.isNotBlank() && finding.assignedPicName.isNotBlank() &&
                    EObsTrackerStats.isSamePerson(userName, finding.assignedPicName))
            if (isAssignedPic) return false

            // Creator / Raiser enforcement: only the person who raised the observation can confirm close / reopen
            val uidMatch = userUid.isNotBlank() && finding.inspectorUid.isNotBlank() &&
                userUid.trim() == finding.inspectorUid.trim()
            val emailMatch = cleanEmail.isNotBlank() && finding.inspectorEmail.isNotBlank() &&
                cleanEmail == finding.inspectorEmail.trim().lowercase()
            val nameMatch = userName.isNotBlank() && finding.inspectorName.isNotBlank() &&
                EObsTrackerStats.isSamePerson(userName, finding.inspectorName)
            val legacyLocalEmailMatch = finding.inspectorEmail.isBlank() && finding.inspectorUid.isBlank() &&
                userName.isBlank() && finding.inspectorName.isNotBlank() && cleanEmail.isNotBlank() &&
                cleanEmail.substringBefore("@").contains(finding.inspectorName.trim().lowercase())
            return uidMatch || emailMatch || nameMatch || legacyLocalEmailMatch
        }

        fun filterRosterByCompany(
            roster: List<TeamRosterMember>,
            company: String
        ): List<TeamRosterMember> {
            val clean = company.trim()
            if (clean.isBlank()) return emptyList()
            return roster.filter { member ->
                EObsTrackerStats.isSameCompany(member.department, clean)
            }
        }

        fun mergeDirectoryUsers(
            firestoreList: List<FirestoreUser>,
            gasList: List<FirestoreUser>
        ): List<FirestoreUser> {
            if (gasList.isEmpty()) return firestoreList
            val byKey = linkedMapOf<String, FirestoreUser>()
            firestoreList.forEach { u ->
                val key = u.email.trim().lowercase().ifBlank { u.uid }
                byKey[key] = u
            }
            gasList.forEach { g ->
                val key = g.email.trim().lowercase().ifBlank { g.uid }
                val existing = byKey[key]
                if (existing == null) {
                    byKey[key] = g
                } else {
                    byKey[key] = existing.copy(
                        displayName = g.displayName.ifBlank { existing.displayName },
                        displayNameLowercase = g.displayName.ifBlank { existing.displayName }.lowercase(),
                        company = if (g.company.isNotBlank() && g.company != "Unassigned") g.company else existing.company,
                        position = if (g.position.isNotBlank() && g.position != "Not Set") g.position else existing.position
                    )
                }
            }
            return byKey.values.toList()
        }
    }
}
