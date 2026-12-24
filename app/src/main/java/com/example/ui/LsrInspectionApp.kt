package com.example.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.*
import com.example.security.LocationCheckResult
import com.example.security.LocationGuard
import com.example.ui.components.CameraXCaptureDialog
import com.example.ui.components.HsseSidebarDrawerContent
import com.example.ui.components.HseBrandBadge
import com.example.ui.components.HseBrandLogo
import com.example.ui.components.NotificationsQuickSheet
import com.example.ui.components.SleekDropdownField
import com.example.ui.components.SleekPickerOption
import com.example.ui.screens.*
import com.example.ui.theme.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LsrInspectionApp(
    viewModel: LsrViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onAppForegroundChanged(true)
                Lifecycle.Event.ON_PAUSE -> viewModel.onAppForegroundChanged(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val appLanguage by viewModel.appLanguage.collectAsState()
    val checklistItems by viewModel.checklistItems.collectAsState()
    val filteredChecklistItems by viewModel.filteredChecklistItems.collectAsState()
    val selectedCategories by viewModel.selectedCategories.collectAsState()
    val availableCategories by viewModel.availableCategories.collectAsState()
    val isInspecting by viewModel.isInspecting.collectAsState()
    val activeAnswers by viewModel.activeAnswers.collectAsState()
    val activeAnswerPhotos by viewModel.activeAnswerPhotos.collectAsState()
    val historyRecords by viewModel.historyRecords.collectAsState()
    val findings by viewModel.findings.collectAsState()
    val unreadNotificationsCount by viewModel.unreadNotificationsCount.collectAsState()
    val teamRoster = viewModel.teamRoster
    val firestoreUsers by viewModel.firestoreUsers.collectAsState()
    val firestoreProjects by viewModel.firestoreProjects.collectAsState()
    val activeProject by viewModel.activeProject.collectAsState()
    val combinedTeamRoster by viewModel.teamRosterFlow.collectAsState()

    val inspectorName by viewModel.inspectorName.collectAsState()
    val area by viewModel.area.collectAsState()
    val inspectionCompany by viewModel.inspectionCompany.collectAsState()
    val companyName by viewModel.companyName.collectAsState()
    val inspectorRole by viewModel.inspectorRole.collectAsState()
    val inspectorCert by viewModel.inspectorCert.collectAsState()
    val scriptUrl by viewModel.scriptUrl.collectAsState()
    val isGasEnabled by viewModel.isGasEnabled.collectAsState()
    val isDatabaseAdminUnlocked by viewModel.isDatabaseAdminUnlocked.collectAsState()
    val firebaseUrl by viewModel.firebaseUrl.collectAsState()
    val isFirebaseEnabled by viewModel.isFirebaseEnabled.collectAsState()
    val currentTab by viewModel.currentTab.collectAsState()
    val activeFeedModule by viewModel.activeFeedModule.collectAsState()
    val isCreatingEObs by viewModel.isCreatingEObs.collectAsState()
    val settingsSection by viewModel.settingsSection.collectAsState()
    val notifPicAlerts by viewModel.notifPicAlerts.collectAsState()
    val notifCriticalAlerts by viewModel.notifCriticalAlerts.collectAsState()
    val notifDraftReminder by viewModel.notifDraftReminder.collectAsState()
    val hapticFeedbackEnabled by viewModel.hapticFeedbackEnabled.collectAsState()
    val isSubmitting by viewModel.isSubmitting.collectAsState()
    val feedSummaries by viewModel.feedSummaries.collectAsState()
    val totalAuditsCount by viewModel.totalAuditsCount.collectAsState()
    val dashboardMetrics by viewModel.dashboardMetrics.collectAsState()
    val dashboardPerspective by viewModel.dashboardPerspective.collectAsState()
    val notificationsWindow by viewModel.notificationsWindow.collectAsState()
    val totalNotificationsCount by viewModel.totalNotificationsCount.collectAsState()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val isCloudSyncing by viewModel.isCloudSyncing.collectAsState()
    val lastCloudSyncAt by viewModel.lastCloudSyncAt.collectAsState()
    val appThemeMode by viewModel.appThemeMode.collectAsState()
    val feedFilterCriteria by viewModel.feedFilterCriteria.collectAsState()
    val findingsFilterCriteria by viewModel.findingsFilterCriteria.collectAsState()
    val pagedFeedState by viewModel.pagedFeedState.collectAsState()
    val auditLedgerEvents by viewModel.auditLedgerEvents.collectAsState()
    val integrityAuditReport by viewModel.integrityAuditReport.collectAsState()

    // e.Obs Native Module States
    val eobsGatewayConfig by viewModel.eobsGatewayConfig.collectAsState()
    val eobsToken by viewModel.eobsToken.collectAsState()
    val eobsUser by viewModel.eobsUser.collectAsState()
    val eobsUserList by viewModel.eobsUserList.collectAsState()
    val eobsMasterSettings by viewModel.eobsMasterSettings.collectAsState()
    val eobsObservations by viewModel.eobsObservations.collectAsState()
    val eobsTrackerStats by viewModel.eobsTrackerStats.collectAsState()
    val eobsPendingCount by viewModel.eobsPendingCount.collectAsState()
    val eobsHasMore by viewModel.eobsHasMore.collectAsState()
    val eobsIsLoading by viewModel.eobsIsLoading.collectAsState()
    val eobsIsSubmitting by viewModel.eobsIsSubmitting.collectAsState()
    val eobsIsAiLoading by viewModel.eobsIsAiLoading.collectAsState()
    val eobsAuthError by viewModel.eobsAuthError.collectAsState()

    // Firebase Auth & Get Started Onboarding states
    val currentUser by viewModel.currentUser.collectAsState()
    val isAuthLoading by viewModel.isAuthLoading.collectAsState()
    val authErrorMessage by viewModel.authErrorMessage.collectAsState()
    val projectSetupConfig by viewModel.projectSetupConfig.collectAsState()
    val activeBackendTier by viewModel.activeBackendTier.collectAsState()
    val hasCompletedOnboarding by viewModel.hasCompletedOnboarding.collectAsState()
    val showGetStarted by viewModel.showGetStarted.collectAsState()

    var activityPrimaryScope by remember { mutableStateOf("ALL") } // ALL, EOBS, LSR, NEARMISS
    var selectedObsForDetail by remember { mutableStateOf<EObsObservationEntity?>(null) }
    var selectedFindingForDetail by remember { mutableStateOf<FindingItem?>(null) }
    var showFormChooserSheet by remember { mutableStateOf(false) }
    var showAuthDialog by remember { mutableStateOf(false) }
    var showProjectSelectDialog by remember { mutableStateOf(false) }
    var showChecklistManagerDialog by remember { mutableStateOf(false) }
    var showGasGuideDialog by remember { mutableStateOf(false) }
    var showSubmitConfirmationDialog by remember { mutableStateOf(false) }
    var showRecordDetailDialog by remember { mutableStateOf<InspectionRecord?>(null) }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var showProfileMenu by remember { mutableStateOf(false) }
    var requestedNotifPermission by remember { mutableStateOf(false) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val drawerScope = rememberCoroutineScope()

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Permission result handled gracefully by NotificationHelper */ }

    // Count open issues across LSR + negative e.Obs (exclude Positive/Safe observations)
    val openFindingsCount = remember(findings) {
        findings.count { !it.status.equals("CLOSED", ignoreCase = true) }
    }
    val openEObsCount = remember(eobsObservations) {
        eobsObservations.count {
            !EObsMasterSettings.isPositiveFindingType(it.typeOfFinding) &&
                !it.status.equals("Closed", ignoreCase = true)
        }
    }
    val totalOpenIssuesCount = openFindingsCount + openEObsCount

    // Collect UI messages
    LaunchedEffect(Unit) {
        viewModel.uiMessage.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Reset detail overlays on sign out + Request Android 13+ notification permission once logged in
    LaunchedEffect(currentUser?.uid) {
        if (currentUser == null) {
            selectedObsForDetail = null
            selectedFindingForDetail = null
        } else if (!requestedNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestedNotifPermission = true
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // FIRST-TIME GET STARTED ONBOARDING + MANDATORY AUTHENTICATION GATE
    if (currentUser == null) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (!hasCompletedOnboarding || showGetStarted) {
                GetStartedScreen(
                    language = appLanguage,
                    existingConfig = projectSetupConfig,
                    hasCompletedOnboardingBefore = hasCompletedOnboarding,
                    onToggleLanguage = { viewModel.toggleLanguage() },
                    onCompleteCreateProject = { cfg ->
                        viewModel.completeCreateProjectOnboarding(cfg)
                    },
                    onCompleteJoinProject = { code, tier, url, clientId ->
                        viewModel.completeJoinProjectOnboarding(code, tier, url, clientId)
                    },
                    onSkipToLogin = { viewModel.skipGetStartedToLogin() }
                )
            } else {
                LoginGateScreen(
                    language = appLanguage,
                    isLoading = isAuthLoading,
                    errorMessage = authErrorMessage,
                    firestoreUsers = firestoreUsers,
                    firestoreProjects = firestoreProjects,
                    projectSetupConfig = projectSetupConfig,
                    activeBackendTier = activeBackendTier,
                    onChangeProject = { viewModel.reopenGetStarted() },
                    onLogin = { email, pass ->
                        viewModel.login(email, pass)
                    },
                    onRegister = { email, pass, name, comp, role, cert ->
                        viewModel.register(email, pass, name, comp, role, cert)
                    },
                    onResetPassword = { email ->
                        viewModel.sendPasswordReset(email)
                    },
                    onClearError = {
                        viewModel.clearAuthError()
                    },
                    onToggleLanguage = {
                        viewModel.toggleLanguage()
                    },
                    scriptUrl = scriptUrl,
                    isGasEnabled = isGasEnabled,
                    isDatabaseAdminUnlocked = isDatabaseAdminUnlocked,
                    onUnlockDatabaseAdmin = { pass -> viewModel.unlockDatabaseAdmin(pass) },
                    onSaveAndTestDatabaseSetup = { adminPass, newUrl, gasEn, pubGlobal, onRes ->
                        viewModel.saveAndTestDatabaseSetupFromLogin(adminPass, newUrl, gasEn, pubGlobal, onRes)
                    }
                )
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(12.dp)
            )
        }
        return
    }

    val currentActiveObs = remember(selectedObsForDetail, eobsObservations) {
        selectedObsForDetail?.let { sel ->
            eobsObservations.find { it.observationId == sel.observationId } ?: sel
        }
    }
    val currentActiveFinding = remember(selectedFindingForDetail, findings) {
        selectedFindingForDetail?.let { sel ->
            findings.find { it.id == sel.id } ?: sel
        }
    }

    val isFullScreenForm = isInspecting || isCreatingEObs || currentActiveObs != null || currentActiveFinding != null

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !isFullScreenForm,
        drawerContent = {
            HsseSidebarDrawerContent(
                language = appLanguage,
                activeProject = activeProject,
                currentTab = currentTab,
                openFindingsCount = openFindingsCount,
                openEObsCount = openEObsCount,
                currentUser = currentUser,
                inspectorName = inspectorName,
                inspectorRole = inspectorRole,
                companyName = companyName,
                onCloseDrawer = { drawerScope.launch { drawerState.close() } },
                onSelectActivity = {
                    viewModel.selectTab(AppNavTab.FEED)
                    drawerScope.launch { drawerState.close() }
                },
                onSelectDashboard = {
                    viewModel.selectTab(AppNavTab.DASHBOARD)
                    drawerScope.launch { drawerState.close() }
                },
                onOpenSettingsSection = { sec ->
                    viewModel.openSettingsSection(sec)
                    drawerScope.launch { drawerState.close() }
                },
                onOpenProfile = {
                    viewModel.openSettingsSection(SettingsSection.PROFILE)
                    drawerScope.launch { drawerState.close() }
                }
            )
        }
    ) {
    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            if (!isFullScreenForm) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Left: Sidebar Trigger + Active Page Title (Clean Native Header without logo/app brand)
                        val headerTitle = when (currentTab) {
                            AppNavTab.DASHBOARD -> AppStrings.get("tab_dashboard", appLanguage)
                            AppNavTab.SETTINGS -> when (settingsSection) {
                                SettingsSection.HUB -> AppStrings.get("profile_menu_settings", appLanguage)
                                SettingsSection.PROFILE -> AppStrings.get("settings_profile_title", appLanguage)
                                SettingsSection.MODULES -> AppStrings.get("settings_modules_title", appLanguage)
                                SettingsSection.CLOUD -> AppStrings.get("settings_cloud_title", appLanguage)
                                SettingsSection.NOTIFICATIONS -> AppStrings.get("settings_notifications_title", appLanguage)
                                SettingsSection.SUPPORT -> AppStrings.get("settings_support_title", appLanguage)
                                SettingsSection.ABOUT -> AppStrings.get("settings_about_title", appLanguage)
                            }
                            AppNavTab.LSR_RECAP -> if (appLanguage == AppLanguage.ID) "Rekap LSR" else "LSR Recap"
                            AppNavTab.INTEGRITY -> if (appLanguage == AppLanguage.ID) "Verifikasi Integritas" else "Verify Integrity"
                            else -> AppStrings.get("tab_feed", appLanguage)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(onClick = { drawerScope.launch { drawerState.open() } }) {
                                Icon(
                                    imageVector = Icons.Default.Menu,
                                    contentDescription = "Menu",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = headerTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Right: Notification Bell + Profile with Photo
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(onClick = { showNotificationsSheet = true }) {
                                BadgedBox(
                                    badge = {
                                        if (unreadNotificationsCount > 0) {
                                            Badge(
                                                containerColor = DangerRed,
                                                contentColor = Color.White
                                            ) {
                                                Text(
                                                    text = if (unreadNotificationsCount > 99) "99+" else "$unreadNotificationsCount",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 9.sp
                                                )
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Notifications,
                                        contentDescription = "Notifications",
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            val profileName = currentUser?.displayName?.ifBlank { currentUser?.email?.substringBefore("@") ?: "User" }
                                ?: inspectorName.ifBlank { "User" }
                            val initials = profileName.split(" ").filter { it.isNotBlank() }.take(2)
                                .joinToString("") { it.take(1).uppercase() }.ifBlank { "HS" }

                            Box {
                                Surface(
                                    onClick = { showProfileMenu = true },
                                    shape = CircleShape,
                                    color = BrandEmerald,
                                    border = BorderStroke(1.5.dp, BrandEmerald.copy(alpha = 0.35f)),
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        val rawTopAvatar = currentUser?.photoUrl.orEmpty()
                                        val normalizedTopAvatar = EObsRepository.normalizeLh3Url(rawTopAvatar)
                                        if (normalizedTopAvatar.isNotBlank()) {
                                            val avatarModel: Any = if (normalizedTopAvatar.startsWith("/")) {
                                                java.io.File(normalizedTopAvatar)
                                            } else {
                                                normalizedTopAvatar
                                            }
                                            AsyncImage(
                                                model = avatarModel,
                                                contentDescription = profileName,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Text(
                                                text = initials,
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }
                                }

                                DropdownMenu(
                                    expanded = showProfileMenu,
                                    onDismissRequest = { showProfileMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(AppStrings.get("profile_menu_profile", appLanguage), fontWeight = FontWeight.SemiBold) },
                                        leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null, tint = BrandEmerald) },
                                        onClick = {
                                            showProfileMenu = false
                                            viewModel.openSettingsSection(SettingsSection.PROFILE)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(AppStrings.get("profile_menu_settings", appLanguage), fontWeight = FontWeight.SemiBold) },
                                        leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null, tint = SafetyBlue) },
                                        onClick = {
                                            showProfileMenu = false
                                            viewModel.openSettingsSection(SettingsSection.HUB)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(AppStrings.get("profile_menu_support", appLanguage), fontWeight = FontWeight.SemiBold) },
                                        leadingIcon = { Icon(Icons.Outlined.SupportAgent, contentDescription = null, tint = SafetyTeal) },
                                        onClick = {
                                            showProfileMenu = false
                                            viewModel.openSettingsSection(SettingsSection.SUPPORT)
                                        }
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text(AppStrings.get("profile_menu_logout", appLanguage), fontWeight = FontWeight.Bold, color = DangerRed) },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = DangerRed) },
                                        onClick = {
                                            showProfileMenu = false
                                            viewModel.signOut()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            if (!isFullScreenForm) {
                val isFeedSelected = currentTab == AppNavTab.FEED
                val isDashSelected = currentTab == AppNavTab.DASHBOARD
                val isLsrContext = when {
                    currentTab == AppNavTab.LSR_RECAP -> true
                    currentTab == AppNavTab.FEED -> activityPrimaryScope == "LSR" || activeFeedModule == FeedModule.LSR
                    else -> false
                }
                val isDirectEObsContext = currentTab == AppNavTab.FEED &&
                    (activityPrimaryScope == "EOBS" || activityPrimaryScope == "NEARMISS")
                val feedAccent = if (isLsrContext) SafetyBlue else BrandEmerald
                val formBg = if (isLsrContext) SafetyBlue else BrandEmerald
                val formLabel = if (isLsrContext) AppStrings.get("form_lsr_btn", appLanguage) else AppStrings.get("form_eobs_btn", appLanguage)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(26.dp),
                        tonalElevation = 8.dp,
                        shadowElevation = 12.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Left: Activity (Unified Feed)
                            Surface(
                                onClick = { viewModel.selectTab(AppNavTab.FEED) },
                                shape = RoundedCornerShape(16.dp),
                                color = Color.Transparent,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.padding(vertical = 2.dp)
                                ) {
                                    BadgedBox(
                                        badge = {
                                            if (totalOpenIssuesCount > 0) {
                                                Badge(
                                                    containerColor = DangerRed,
                                                    contentColor = Color.White
                                                ) {
                                                    Text("$totalOpenIssuesCount", fontWeight = FontWeight.Bold, fontSize = 9.sp)
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (isFeedSelected) Icons.Filled.Public else Icons.Outlined.Public,
                                            contentDescription = AppStrings.get("tab_feed", appLanguage),
                                            tint = if (isFeedSelected) feedAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Text(
                                        text = AppStrings.get("tab_feed", appLanguage).uppercase(),
                                        fontWeight = if (isFeedSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        fontSize = 10.sp,
                                        color = if (isFeedSelected) feedAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }

                            // Center spacer under floating '+' FAB
                            Spacer(modifier = Modifier.weight(0.75f))

                            // Right: Dashboard
                            Surface(
                                onClick = { viewModel.selectTab(AppNavTab.DASHBOARD) },
                                shape = RoundedCornerShape(16.dp),
                                color = Color.Transparent,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.padding(vertical = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isDashSelected) Icons.Filled.BarChart else Icons.Outlined.BarChart,
                                        contentDescription = AppStrings.get("tab_dashboard", appLanguage),
                                        tint = if (isDashSelected) SafetyBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = AppStrings.get("tab_dashboard", appLanguage).uppercase(),
                                        fontWeight = if (isDashSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        fontSize = 10.sp,
                                        color = if (isDashSelected) SafetyBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Prominent Floating Center '+' Form Button (Adaptive: LSR / e.Obs / 2-Option Chooser)
                    Surface(
                        onClick = {
                            when {
                                isLsrContext -> viewModel.startInspection()
                                isDirectEObsContext -> viewModel.openEObsForm()
                                else -> showFormChooserSheet = true
                            }
                        },
                        shape = CircleShape,
                        color = formBg,
                        border = BorderStroke(4.dp, MaterialTheme.colorScheme.surface),
                        shadowElevation = 10.dp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = (-18).dp)
                            .size(58.dp)
                            .testTag("btn_center_plus_form")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = formLabel,
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            }
        },
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AnimatedContent(
                targetState = when {
                    isInspecting && filteredChecklistItems.isNotEmpty() -> 1
                    isCreatingEObs -> 2
                    currentActiveObs != null -> 3
                    currentActiveFinding != null -> 4
                    else -> 0
                },
                transitionSpec = {
                    slideInHorizontally { width -> width } + fadeIn() togetherWith
                            slideOutHorizontally { width -> -width } + fadeOut()
                },
                label = "ScreenTransition"
            ) { screenState ->
                when (screenState) {
                    1 -> {
                        val lsrLocationOptions = remember(activeProject, eobsMasterSettings) {
                            (activeProject?.customLocations.orEmpty().ifEmpty { eobsMasterSettings.locations })
                                .map { it.trim() }
                                .filter { it.isNotBlank() }
                                .distinct()
                        }
                        val lsrCompanyOptions = remember(activeProject, eobsMasterSettings, combinedTeamRoster) {
                            (activeProject?.customCompanies.orEmpty().ifEmpty { eobsMasterSettings.contractors } +
                                combinedTeamRoster.map { it.department })
                                .map { it.trim() }
                                .filter { it.isNotBlank() }
                                .distinct()
                        }
                        SurveyView(
                            language = appLanguage,
                            checklistItems = filteredChecklistItems,
                            activeAnswers = activeAnswers,
                            activeAnswerPhotos = activeAnswerPhotos,
                            area = area,
                            availableLocations = lsrLocationOptions,
                            onAreaChange = { newArea ->
                                viewModel.setInspectorDetails(inspectorName, newArea)
                            },
                            company = inspectionCompany,
                            availableCompanies = lsrCompanyOptions,
                            onCompanyChange = { newCompany ->
                                viewModel.setInspectionCompany(newCompany)
                            },
                            teamRoster = combinedTeamRoster.ifEmpty { teamRoster },
                            inspectorInitials = if (inspectorName.isNotBlank()) inspectorName.take(2).uppercase() else "IN",
                            hapticFeedbackEnabled = hapticFeedbackEnabled,
                            onAnswerSelected = { itemId, type ->
                                val curNotes = activeAnswers[itemId]?.notes.orEmpty()
                                viewModel.updateAnswer(itemId, type, curNotes)
                            },
                            onNotesChanged = { itemId, notes ->
                                val curAns = activeAnswers[itemId]?.answer ?: AnswerType.UNANSWERED
                                viewModel.updateAnswer(itemId, curAns, notes)
                            },
                            onPicSelected = { itemId, member ->
                                viewModel.setPicForQuestion(itemId, member)
                            },
                            onAttachQuestionPhoto = { itemId, captured ->
                                viewModel.attachSurveyQuestionPhoto(itemId, captured)
                            },
                            onClearQuestionPhoto = { itemId ->
                                viewModel.clearSurveyQuestionPhoto(itemId)
                            },
                            onSaveDraft = { viewModel.saveDraft() },
                            onBackClicked = { viewModel.exitInspection() },
                            onSubmitClicked = { showSubmitConfirmationDialog = true }
                        )
                    }
                    2 -> {
                        // Full-screen e.Obs New Observation Form
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                                .statusBarsPadding()
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 3.dp,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    IconButton(onClick = { viewModel.closeEObsForm() }) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = AppStrings.get("form_eobs_btn", appLanguage),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = AppStrings.get("eobs_subtitle", appLanguage),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = BrandEmerald
                                        )
                                    }
                                }
                            }
                            EObsNewObservationForm(
                                language = appLanguage,
                                masterSettings = eobsMasterSettings,
                                userList = eobsUserList,
                                isAiLoading = eobsIsAiLoading,
                                isSubmitting = eobsIsSubmitting,
                                isDemoMode = false,
                                onRequestAiAssist = { desc, cont, loc, onRes ->
                                    viewModel.requestEObsAiAssist(desc, cont, loc, onRes)
                                },
                                onSubmit = { cont, loc, desc, fType, hType, sev, act, due, assign, captured, entryFlag, incidentDate, lateReason ->
                                    viewModel.submitEObsObservation(
                                        contractor = cont,
                                        location = loc,
                                        description = desc,
                                        findingType = fType,
                                        hazardType = hType,
                                        severity = sev,
                                        correctiveAction = act,
                                        dueDate = due,
                                        assignedTo = assign,
                                        capturedEvidence = captured,
                                        entryFlag = entryFlag,
                                        incidentDate = incidentDate,
                                        lateEntryReason = lateReason
                                    ) {
                                        viewModel.closeEObsForm()
                                        viewModel.selectFeedModule(FeedModule.EOBS)
                                        viewModel.selectTab(AppNavTab.FEED)
                                    }
                                }
                            )
                        }
                    }
                    3 -> {
                        currentActiveObs?.let { obs ->
                            EObsDetailScreen(
                                language = appLanguage,
                                gatewayConfig = eobsGatewayConfig,
                                eobsToken = eobsToken,
                                observation = obs,
                                currentUserName = (eobsUser?.name?.takeIf { it.isNotBlank() } ?: inspectorName).ifBlank { currentUser?.displayName.orEmpty() },
                                isSubmitting = eobsIsSubmitting,
                                onDismiss = { selectedObsForDetail = null },
                                onUpdateAction = { newStatus, notes, rating, captured ->
                                    viewModel.updateEObsObservationAction(obs, newStatus, notes, rating, captured) {
                                        selectedObsForDetail = null
                                    }
                                },
                                onSendReminder = { viewModel.sendEObsReminder(obs.observationId) }
                            )
                        }
                    }
                    4 -> {
                        currentActiveFinding?.let { finding ->
                            FindingDetailScreen(
                                language = appLanguage,
                                finding = finding,
                                teamRoster = combinedTeamRoster.ifEmpty { teamRoster },
                                actionLogsFlow = viewModel.getActionLogsFlow(finding.id),
                                canManageFinding = viewModel.canManageOrVerifyFinding(finding),
                                canTakeAction = viewModel.canSubmitFindingAction(finding),
                                onBack = { selectedFindingForDetail = null },
                                onAssignPic = { name, email, role ->
                                    viewModel.assignPicToFinding(finding.id, name, email, role)
                                },
                                onSubmitAction = { action, evidence ->
                                    viewModel.submitPicAction(finding.id, action, evidence)
                                },
                                onVerifyAndClose = { rating, comment ->
                                    viewModel.verifyAndCloseFinding(finding.id, rating, comment)
                                },
                                onReopen = { reason ->
                                    viewModel.reopenFinding(finding.id, reason)
                                },
                                onAttachEvidencePhoto = { captured ->
                                    viewModel.attachFindingEvidencePhoto(finding.id, captured)
                                },
                                onSendMessage = { msg ->
                                    viewModel.sendFindingMessage(finding.id, msg)
                                },
                                onSendReminder = {
                                    viewModel.sendReminderPing(finding.id)
                                }
                            )
                        }
                    }
                    else -> {
                        // Switch between Feed (Generalized LSR + e.Obs), Dashboard, and Sidebar Settings
                        AnimatedContent(
                            targetState = currentTab,
                            transitionSpec = {
                                if (targetState.ordinal > initialState.ordinal) {
                                    slideInHorizontally { width -> width } + fadeIn() togetherWith
                                            slideOutHorizontally { width -> -width } + fadeOut()
                                } else {
                                    slideInHorizontally { width -> -width } + fadeIn() togetherWith
                                            slideOutHorizontally { width -> width } + fadeOut()
                                }
                            },
                            label = "TabDirectionalTransition"
                        ) { tab ->
                            when (tab) {
                                AppNavTab.DASHBOARD -> {
                                    DashboardScreen(
                                        language = appLanguage,
                                        inspectorName = inspectorName,
                                        historyRecords = historyRecords,
                                        dashboardMetrics = dashboardMetrics,
                                        pendingSyncCount = pendingSyncCount,
                                        dashboardPerspective = dashboardPerspective,
                                        onPerspectiveChanged = { viewModel.setDashboardPerspective(it) },
                                        findings = findings,
                                        eobsObservations = eobsObservations,
                                        currentUser = currentUser,
                                        activeProject = activeProject,
                                        availableLocations = activeProject?.customLocations.orEmpty()
                                            .ifEmpty { eobsMasterSettings.locations },
                                        availableCompanies = activeProject?.customCompanies.orEmpty()
                                            .ifEmpty { eobsMasterSettings.contractors },
                                        isCloudSyncing = isCloudSyncing,
                                        onSyncNow = { viewModel.refreshAllData() }
                                    )
                                }
                                AppNavTab.FEED, AppNavTab.EOBS, AppNavTab.FINDINGS -> {
                                    // Unified Activity Feed: All negative e.Obs + LSR issues in 1 clean list (no double header)
                                    UnifiedActivityScreen(
                                        language = appLanguage,
                                        observations = eobsObservations,
                                        findings = findings,
                                        teamRoster = combinedTeamRoster.ifEmpty { teamRoster },
                                        gatewayConfig = eobsGatewayConfig,
                                        eobsToken = eobsToken,
                                        pendingEObsCount = eobsPendingCount,
                                        isRefreshing = isRefreshing || eobsIsLoading,
                                        currentUserName = inspectorName.ifBlank { currentUser?.displayName.orEmpty() },
                                        currentUserCompany = companyName.ifBlank { currentUser?.company.orEmpty() },
                                        filterCriteria = findingsFilterCriteria,
                                        onFilterCriteriaChange = { viewModel.setFindingsFilterCriteria(it) },
                                        availableCompanies = activeProject?.customCompanies ?: emptyList(),
                                        availableLocations = activeProject?.customLocations ?: emptyList(),
                                        onRefresh = {
                                            viewModel.refreshAllData()
                                            viewModel.refreshEObsFeed(reset = true)
                                        },
                                        onFlushEObsOutbox = { viewModel.flushEObsOutbox() },
                                        primaryScopeFilter = activityPrimaryScope,
                                        onPrimaryScopeFilterChange = { next ->
                                            activityPrimaryScope = next
                                            when (next) {
                                                "LSR" -> viewModel.selectFeedModule(FeedModule.LSR)
                                                "EOBS", "NEARMISS" -> viewModel.selectFeedModule(FeedModule.EOBS)
                                            }
                                        },
                                        onOpenObservationDetail = { obs -> selectedObsForDetail = obs },
                                        onOpenFindingDetail = { finding -> selectedFindingForDetail = finding }
                                    )
                                }
                                AppNavTab.LSR_RECAP -> {
                                    // LSR Recap (Audit Summaries including positive/compliant answers; '+' creates LSR Audit)
                                    val resolvedRosterNames = remember(combinedTeamRoster, teamRoster) {
                                        (combinedTeamRoster.ifEmpty { teamRoster }).map { it.name }.distinct()
                                    }
                                    FeedScreen(
                                        language = appLanguage,
                                        feedSummaries = feedSummaries,
                                        totalAuditsCount = totalAuditsCount,
                                        notifications = notificationsWindow,
                                        totalNotificationsCount = totalNotificationsCount,
                                        unreadCount = unreadNotificationsCount,
                                        pendingSyncCount = pendingSyncCount,
                                        isRefreshing = isRefreshing,
                                        currentInspectorName = inspectorName,
                                        filterCriteria = feedFilterCriteria,
                                        onFilterCriteriaChange = { viewModel.setFeedFilterCriteria(it) },
                                        availableUsers = resolvedRosterNames,
                                        availableLsrTypes = availableCategories,
                                        availableCompanies = activeProject?.customCompanies ?: emptyList(),
                                        availableLocations = activeProject?.customLocations ?: emptyList(),
                                        onRecordClicked = { recordId ->
                                            viewModel.loadRecordDetail(recordId) { loaded ->
                                                showRecordDetailDialog = loaded
                                            }
                                        },
                                        onLoadMoreFeed = { viewModel.loadMoreFeed() },
                                        onLoadMoreNotifications = { viewModel.loadMoreNotifications() },
                                        onRefresh = { viewModel.refreshAllData() },
                                        onRetrySync = { viewModel.retryPendingSync() },
                                        onExportCsv = {
                                            viewModel.exportBatchCsv { uri ->
                                                shareExportedFile(
                                                    context = context,
                                                    uri = uri,
                                                    mimeType = "text/csv",
                                                    chooserTitle = if (appLanguage == AppLanguage.ID) "Ekspor Batch CSV" else "Export Batch CSV"
                                                )
                                            }
                                        },
                                        onMarkNotificationRead = { id -> viewModel.markNotificationRead(id) },
                                        onMarkAllNotificationsRead = { viewModel.markAllNotificationsRead() },
                                        onDeleteReadNotifications = { viewModel.deleteReadNotifications() },
                                        isCloudSyncing = isCloudSyncing,
                                        lastCloudSyncAt = lastCloudSyncAt,
                                        pagedFeedState = pagedFeedState,
                                        initialSubTab = 1
                                    )
                                }
                                AppNavTab.TRACKER -> {
                                    // Dedicated e.Obs Tracker (no double header)
                                    EObsScreen(
                                        language = appLanguage,
                                        gatewayConfig = eobsGatewayConfig,
                                        eobsToken = eobsToken,
                                        eobsUser = eobsUser,
                                        userList = eobsUserList,
                                        masterSettings = eobsMasterSettings,
                                        observations = eobsObservations,
                                        trackerStats = eobsTrackerStats,
                                        pendingCount = eobsPendingCount,
                                        hasMore = eobsHasMore,
                                        isLoading = eobsIsLoading,
                                        isSubmitting = eobsIsSubmitting,
                                        isAiLoading = eobsIsAiLoading,
                                        authError = eobsAuthError,
                                        onSaveGatewayConfig = { cfg -> viewModel.saveEObsGatewayConfig(cfg) },
                                        onLogin = { u, c -> viewModel.loginEObs(u, c) },
                                        onLogout = { viewModel.logoutEObs() },
                                        onClearAuthError = { viewModel.clearEObsAuthError() },
                                        onRefreshFeed = { viewModel.refreshEObsFeed(reset = true) },
                                        onLoadMoreFeed = { viewModel.loadMoreEObsFeed() },
                                        onRefreshTracker = { viewModel.refreshEObsTracker() },
                                        onFlushOutbox = { viewModel.flushEObsOutbox() },
                                        onRequestAiAssist = { desc, cont, loc, onRes ->
                                            viewModel.requestEObsAiAssist(desc, cont, loc, onRes)
                                        },
                                        onSubmitObservation = { cont, loc, desc, fType, hType, sev, act, due, assign, captured, entryFlag, incidentDate, lateReason, onOk ->
                                            viewModel.submitEObsObservation(
                                                contractor = cont,
                                                location = loc,
                                                description = desc,
                                                findingType = fType,
                                                hazardType = hType,
                                                severity = sev,
                                                correctiveAction = act,
                                                dueDate = due,
                                                assignedTo = assign,
                                                capturedEvidence = captured,
                                                entryFlag = entryFlag,
                                                incidentDate = incidentDate,
                                                lateEntryReason = lateReason,
                                                onSuccess = onOk
                                            )
                                        },
                                        onUpdateObservationAction = { obs, st, notes, rating, captured, onDone ->
                                            viewModel.updateEObsObservationAction(obs, st, notes, rating, captured, onDone)
                                        },
                                        onSendReminder = { obsId -> viewModel.sendEObsReminder(obsId) },
                                        showHeader = false,
                                        showSubTabs = false,
                                        externalSubTab = 2,
                                        currentUserName = inspectorName.ifBlank { currentUser?.displayName.orEmpty() },
                                        currentUserCompany = companyName.ifBlank { currentUser?.company.orEmpty() }
                                    )
                                }
                                AppNavTab.INTEGRITY -> {
                                    IntegrityVerifierScreen(
                                        language = appLanguage,
                                        ledgerEvents = auditLedgerEvents,
                                        report = integrityAuditReport,
                                        onRunVerify = { viewModel.runVerifyIntegrity() }
                                    )
                                }
                                AppNavTab.SETTINGS -> {
                                    BackHandler(enabled = settingsSection == SettingsSection.HUB) {
                                        viewModel.selectTab(AppNavTab.FEED)
                                    }
                                    SettingsScreen(
                                        currentSection = settingsSection,
                                        onSelectSection = { section -> viewModel.openSettingsSection(section) },
                                        language = appLanguage,
                                        inspectorName = inspectorName,
                                        companyName = companyName,
                                        inspectorRole = inspectorRole,
                                        inspectorCert = inspectorCert,
                                        currentUser = currentUser,
                                        activeProject = activeProject,
                                        checklistItems = checklistItems,
                                        availableCategories = availableCategories,
                                        selectedCategories = selectedCategories,
                                        onToggleCategory = { viewModel.toggleCategory(it) },
                                        onSelectAllCategories = { viewModel.selectAllCategories() },
                                        scriptUrl = scriptUrl,
                                        isGasEnabled = isGasEnabled,
                                        firebaseUrl = firebaseUrl,
                                        isFirebaseEnabled = isFirebaseEnabled,
                                        notifPicAlerts = notifPicAlerts,
                                        notifCriticalAlerts = notifCriticalAlerts,
                                        notifDraftReminder = notifDraftReminder,
                                        hapticFeedbackEnabled = hapticFeedbackEnabled,
                                        pendingSyncCount = pendingSyncCount,
                                        onRetryPendingSync = { viewModel.retryPendingSync() },
                                        isCloudSyncing = isCloudSyncing,
                                        lastCloudSyncAt = lastCloudSyncAt,
                                        themeMode = appThemeMode,
                                        onThemeModeChange = { viewModel.setAppThemeMode(it) },
                                        onToggleNotifPic = { viewModel.setNotifPicAlerts(it) },
                                        onToggleNotifCritical = { viewModel.setNotifCriticalAlerts(it) },
                                        onToggleNotifDraft = { viewModel.setNotifDraftReminder(it) },
                                        onToggleHaptic = { viewModel.setHapticFeedbackEnabled(it) },
                                        onLanguageChange = { viewModel.setLanguage(it) },
                                        onSaveProfile = { comp, role, cert ->
                                            viewModel.saveProfileDetails(comp, role, cert)
                                        },
                                        onUpdateProfilePhoto = { captured ->
                                            viewModel.updateProfilePhoto(captured)
                                        },
                                        onSaveCloudSettings = { sUrl, gEn, fUrl, fEn, pubGlobal ->
                                            viewModel.saveCloudSettings(sUrl, gEn, fUrl, fEn, pubGlobal)
                                        },
                                        isDatabaseAdminUnlocked = isDatabaseAdminUnlocked,
                                        onUnlockDatabaseAdmin = { pass -> viewModel.unlockDatabaseAdmin(pass) },
                                        onLockDatabaseAdmin = { viewModel.lockDatabaseAdmin() },
                                        onTestGas = { viewModel.testGasConnection() },
                                        onTestFirebase = { viewModel.testFirebaseConnection() },
                                        onRefreshCloud = { viewModel.refreshFirestoreData() },
                                        onOpenProjectDialog = { showProjectSelectDialog = true },
                                        onOpenGasGuide = { showGasGuideDialog = true },
                                        onOpenChecklistManager = { showChecklistManagerDialog = true },
                                        onOpenAuthDialog = { showAuthDialog = true },
                                        onSignOut = { viewModel.signOut() },
                                        onDeleteAccount = { pass, onSuccess, onRequiresReauth, onError ->
                                            viewModel.deleteMyAccount(pass, onSuccess, onRequiresReauth, onError)
                                        },
                                        eobsGatewayMode = eobsGatewayConfig.mode,
                                        onOpenEObsGateway = { viewModel.selectTab(AppNavTab.TRACKER) },
                                        activeBackendTier = activeBackendTier,
                                        onOpenGetStarted = { viewModel.reopenGetStarted() }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Progress bar overlay while submitting
            if (isSubmitting) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.5f))
                        .clickable(enabled = false) {},
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            CircularProgressIndicator(
                                color = SafetyBlue,
                                strokeWidth = 4.dp,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = if (appLanguage == AppLanguage.ID) "Mengirim Laporan Inspeksi & Sinkronisasi..." else "Submitting Inspection & Syncing...",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (appLanguage == AppLanguage.ID) "Menyimpan ke database lokal, Google Sheets & Firebase..." else "Saving to local database, Google Sheets & Firebase...",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
    }

    if (showNotificationsSheet) {
        NotificationsQuickSheet(
            language = appLanguage,
            notifications = notificationsWindow,
            unreadCount = unreadNotificationsCount,
            onMarkRead = { viewModel.markNotificationRead(it) },
            onMarkAllRead = { viewModel.markAllNotificationsRead() },
            onOpenInFeed = { notif ->
                showNotificationsSheet = false
                if (notif.ruleId.startsWith("OBS-", ignoreCase = true) || notif.title.contains("e.Obs", ignoreCase = true)) {
                    viewModel.selectFeedModule(FeedModule.EOBS)
                } else {
                    viewModel.selectFeedModule(FeedModule.LSR)
                }
                viewModel.selectTab(AppNavTab.FEED)
            },
            onDismiss = { showNotificationsSheet = false }
        )
    }

    // Modal Dialogs
    if (showGasGuideDialog) {
        GasGuideDialog(
            language = appLanguage,
            onDismiss = { showGasGuideDialog = false },
            onCodeCopied = { /* Handled in dialog with toast */ }
        )
    }

    if (showChecklistManagerDialog) {
        ChecklistManagerDialog(
            language = appLanguage,
            currentChecklist = checklistItems,
            onExport = { viewModel.exportChecklistJson() },
            onImport = { json -> viewModel.importChecklistJson(json) },
            onResetToDefault = { viewModel.resetChecklistToDefault() },
            onGetSampleTemplate = { viewModel.getSampleTemplateJson() },
            onDismiss = { showChecklistManagerDialog = false }
        )
    }

    if (showSubmitConfirmationDialog) {
        val totalCount = filteredChecklistItems.size
        val answeredCount = activeAnswers.values.count { it.answer != AnswerType.UNANSWERED }
        val unansweredCount = (totalCount - answeredCount).coerceAtLeast(0)

        SubmitConfirmationDialog(
            language = appLanguage,
            answeredCount = answeredCount,
            unansweredCount = unansweredCount,
            totalCount = totalCount,
            isSubmitting = isSubmitting,
            onSubmit = { entryFlag, incidentDate, lateReason ->
                showSubmitConfirmationDialog = false
                viewModel.submitReport(entryFlag, incidentDate, lateReason)
            },
            onDismiss = {
                if (!isSubmitting) showSubmitConfirmationDialog = false
            }
        )
    }

    showRecordDetailDialog?.let { record ->
        RecordDetailDialog(
            language = appLanguage,
            record = record,
            checklistItems = checklistItems,
            onExportPdf = {
                viewModel.exportRecordToPdf(record) { uri ->
                    shareExportedFile(
                        context = context,
                        uri = uri,
                        mimeType = "application/pdf",
                        chooserTitle = if (appLanguage == AppLanguage.ID) "Bagikan PDF Laporan K3" else "Share HSE Audit PDF"
                    )
                }
            },
            onDismiss = { showRecordDetailDialog = null }
        )
    }

    if (showFormChooserSheet) {
        ModalBottomSheet(onDismissRequest = { showFormChooserSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = AppStrings.get("choose_form_title", appLanguage),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = AppStrings.get("choose_form_subtitle", appLanguage),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    onClick = {
                        showFormChooserSheet = false
                        viewModel.openEObsForm()
                    },
                    shape = RoundedCornerShape(18.dp),
                    color = BrandEmerald.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, BrandEmerald.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = BrandEmerald,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Visibility, contentDescription = null, tint = Color.White)
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = AppStrings.get("form_eobs_btn", appLanguage),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = BrandEmerald
                            )
                            Text(
                                text = AppStrings.get("form_eobs_desc", appLanguage),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = BrandEmerald)
                    }
                }

                Surface(
                    onClick = {
                        showFormChooserSheet = false
                        viewModel.startInspection()
                    },
                    shape = RoundedCornerShape(18.dp),
                    color = SafetyBlue.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, SafetyBlue.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SafetyBlue,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.AssignmentTurnedIn, contentDescription = null, tint = Color.White)
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = AppStrings.get("form_lsr_btn", appLanguage),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = SafetyBlue
                            )
                            Text(
                                text = AppStrings.get("form_lsr_desc", appLanguage),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = SafetyBlue)
                    }
                }
            }
        }
    }

    if (showAuthDialog) {
        AuthDialog(
            language = appLanguage,
            isLoading = isAuthLoading,
            errorMessage = authErrorMessage,
            onClearError = { viewModel.clearAuthError() },
            onLogin = { email, pass ->
                viewModel.login(email, pass, onSuccess = { showAuthDialog = false })
            },
            onRegister = { email, pass, name, comp, role, cert ->
                viewModel.register(email, pass, name, comp, role, cert, onSuccess = { showAuthDialog = false })
            },
            onResetPassword = { email ->
                viewModel.sendPasswordReset(email)
            },
            onDismiss = {
                viewModel.clearAuthError()
                showAuthDialog = false
            },
            activeBackendTier = activeBackendTier
        )
    }

    if (showProjectSelectDialog) {
        val currentFirestoreUser = firestoreUsers.find {
            it.uid == currentUser?.uid || it.email.equals(currentUser?.email, ignoreCase = true)
        }
        val accessibleProjects = remember(firestoreProjects, currentUser, currentFirestoreUser) {
            val uid = currentUser?.uid ?: ""
            val userEmail = currentUser?.email ?: ""
            val filtered = firestoreProjects.filter { proj ->
                proj.isOpen ||
                proj.ownerUid == uid ||
                proj.memberUids.contains(uid) ||
                (currentFirestoreUser?.projectIds?.contains(proj.id) == true)
            }
            if (filtered.isNotEmpty()) filtered else firestoreProjects
        }

        ProjectSelectionDialog(
            language = appLanguage,
            currentUser = currentUser,
            currentFirestoreUser = currentFirestoreUser,
            projects = accessibleProjects,
            activeProject = activeProject,
            onSelectProject = { proj ->
                viewModel.selectActiveProject(proj)
            },
            onRefresh = {
                viewModel.refreshFirestoreData()
            },
            onDismiss = {
                showProjectSelectDialog = false
            }
        )
    }
}

// ==========================================
// 1. SINGLE-PAGE LSR INSPECTION FORM (COMPACT & GLOVE-FRIENDLY)
// ==========================================
@Composable
fun SurveyView(
    language: AppLanguage,
    checklistItems: List<LsrItem>,
    activeAnswers: Map<String, AnswerData>,
    activeAnswerPhotos: Map<String, CapturedEvidenceResult> = emptyMap(),
    area: String,
    availableLocations: List<String>,
    onAreaChange: (String) -> Unit,
    company: String = "",
    availableCompanies: List<String> = emptyList(),
    onCompanyChange: (String) -> Unit = {},
    teamRoster: List<TeamRosterMember> = emptyList(),
    inspectorInitials: String,
    hapticFeedbackEnabled: Boolean = true,
    onAnswerSelected: (itemId: String, AnswerType) -> Unit,
    onNotesChanged: (itemId: String, String) -> Unit,
    onPicSelected: (itemId: String, TeamRosterMember) -> Unit = { _, _ -> },
    onAttachQuestionPhoto: (itemId: String, CapturedEvidenceResult) -> Unit = { _, _ -> },
    onClearQuestionPhoto: (itemId: String) -> Unit = {},
    onSaveDraft: () -> Unit,
    onBackClicked: () -> Unit,
    onSubmitClicked: () -> Unit
) {
    var showExitDialog by remember { mutableStateOf(false) }
    var selectedCategoryFilter by remember { mutableStateOf("") } // "" = All categories
    var expandedNotesIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var cameraTargetQuestionId by remember { mutableStateOf<String?>(null) }

    cameraTargetQuestionId?.let { qId ->
        CameraXCaptureDialog(
            recordId = "LSR-$qId",
            statusLabel = "NON_COMPLIANT",
            entryFlag = "ON_TIME",
            onDismiss = { cameraTargetQuestionId = null },
            onCaptured = { captured ->
                onAttachQuestionPhoto(qId, captured)
                cameraTargetQuestionId = null
            }
        )
    }

    BackHandler { showExitDialog = true }

    val isContextReady = company.isNotBlank() && area.isNotBlank()
    val categories = remember(checklistItems, language) {
        checklistItems.map { it.getLocalizedCategory(language) }.distinct()
    }
    val displayedItems = remember(checklistItems, selectedCategoryFilter, language) {
        if (selectedCategoryFilter.isBlank()) checklistItems
        else checklistItems.filter { it.getLocalizedCategory(language) == selectedCategoryFilter }
    }

    val totalQuestions = checklistItems.size
    val answeredCount = remember(activeAnswers) {
        activeAnswers.values.count { it.answer != AnswerType.UNANSWERED }
    }
    val yesCount = remember(activeAnswers) {
        activeAnswers.values.count { it.answer == AnswerType.YES }
    }
    val noCount = remember(activeAnswers) {
        activeAnswers.values.count { it.answer == AnswerType.NO }
    }
    val evaluatedCount = yesCount + noCount
    val liveScore = remember(yesCount, evaluatedCount) {
        if (evaluatedCount > 0) ((yesCount.toDouble() / evaluatedCount) * 100).toInt() else 100
    }
    val companyOptions = remember(availableCompanies) {
        availableCompanies.map { SleekPickerOption(value = it, label = it) }
    }
    val locationOptions = remember(availableLocations) {
        availableLocations.map { SleekPickerOption(value = it, label = it) }
    }
    val companyFilteredRoster = remember(teamRoster, company) {
        LsrViewModel.filterRosterByCompany(teamRoster, company)
    }
    val picDropdownOptions = remember(companyFilteredRoster) {
        companyFilteredRoster.map { member ->
            SleekPickerOption(
                value = member.email.ifBlank { member.name },
                label = member.name,
                subtitle = listOf(member.role, member.email).filter { it.isNotBlank() }.joinToString(" • "),
                badge = member.department
            )
        }
    }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = {
                Text(
                    text = AppStrings.get("exit_confirm_title", language),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = AppStrings.get("exit_confirm_desc", language),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExitDialog = false
                        onBackClicked()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SafetyBlue)
                ) {
                    Text(AppStrings.get("exit_confirm_btn", language))
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitDialog = false }) {
                    Text(AppStrings.get("cancel_btn", language), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Compact Top Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            shadowElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.statusBarsPadding()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { showExitDialog = true },
                        modifier = Modifier.testTag("survey_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                    ) {
                        Text(
                            text = AppStrings.get("form_lsr_btn", language),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "$answeredCount/$totalQuestions ${AppStrings.get("rule_progress", language)}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (liveScore >= 85) SafetyTeal.copy(alpha = 0.15f) else DangerRed.copy(alpha = 0.15f)
                            ) {
                                Text(
                                    text = "$liveScore% HSE",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (liveScore >= 85) SafetyTeal else DangerRed,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            onClick = onSaveDraft,
                            modifier = Modifier.testTag("save_draft_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Save,
                                contentDescription = "Save Draft",
                                tint = SafetyBlue
                            )
                        }

                        Surface(
                            shape = CircleShape,
                            color = SafetyBlue.copy(alpha = 0.15f),
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = inspectorInitials,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = SafetyBlue
                                )
                            }
                        }
                    }
                }

                val progress = if (totalQuestions > 0) answeredCount.toFloat() / totalQuestions.toFloat() else 0f
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                    color = SafetyBlue,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            }
        }

        // Single-Page Scrollable Checklist Form
        val haptic = LocalHapticFeedback.current
        val quickTags = if (language == AppLanguage.ID) {
            listOf("Sesuai SOP", "APD Lengkap", "Barikade Kurang", "Izin Kerja Valid", "Butuh Tindakan Cepat")
        } else {
            listOf("Compliant SOP", "Full PPE", "Inadequate Barricade", "Valid PTW", "Needs Immediate Action")
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Context Card: Required Company + Location/Area & Category Filter
            item(key = "lsr_header_context") {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SleekDropdownField(
                            label = AppStrings.get("lsr_company_label", language),
                            value = company,
                            options = companyOptions,
                            onValueChange = onCompanyChange,
                            placeholder = if (language == AppLanguage.ID) "Pilih perusahaan / kontraktor..." else "Select company / contractor...",
                            leadingIcon = Icons.Default.Business,
                            accentColor = BrandEmerald,
                            allowCustomInput = true,
                            customInputLabel = if (language == AppLanguage.ID) "Tulis perusahaan manual" else "Enter company manually",
                            searchPlaceholder = if (language == AppLanguage.ID) "Cari perusahaan..." else "Search company..."
                        )

                        SleekDropdownField(
                            label = AppStrings.get("lsr_area_label", language),
                            value = area,
                            options = locationOptions,
                            onValueChange = onAreaChange,
                            placeholder = if (language == AppLanguage.ID) "Pilih atau tulis lokasi inspeksi..." else "Select or enter area...",
                            leadingIcon = Icons.Default.LocationOn,
                            accentColor = SafetyBlue,
                            allowCustomInput = true,
                            customInputLabel = if (language == AppLanguage.ID) "Tulis lokasi manual" else "Enter location manually",
                            searchPlaceholder = if (language == AppLanguage.ID) "Cari lokasi..." else "Search location..."
                        )

                        if (isContextReady && categories.size > 1) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                item {
                                    FilterChip(
                                        selected = selectedCategoryFilter.isBlank(),
                                        onClick = { selectedCategoryFilter = "" },
                                        label = {
                                            Text(
                                                text = AppStrings.get("lsr_category_all", language),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    )
                                }
                                items(categories) { cat ->
                                    FilterChip(
                                        selected = selectedCategoryFilter == cat,
                                        onClick = {
                                            selectedCategoryFilter = if (selectedCategoryFilter == cat) "" else cat
                                        },
                                        label = {
                                            Text(
                                                text = cat,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!isContextReady) {
                item(key = "lsr_context_gate") {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = SafetyBlue.copy(alpha = 0.06f)
                        ),
                        border = BorderStroke(1.dp, SafetyBlue.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = SafetyBlue.copy(alpha = 0.14f),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Shield,
                                        contentDescription = null,
                                        tint = SafetyBlue,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Text(
                                text = AppStrings.get("lsr_context_required_title", language),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = AppStrings.get("lsr_context_required_desc", language),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
            } else {
            // All LSR Rule Cards on 1 scrollable page
            items(
                items = displayedItems,
                key = { it.id }
            ) { item ->
                val answerData = activeAnswers[item.id] ?: AnswerData(item.id, AnswerType.UNANSWERED, "")
                val isNo = answerData.answer == AnswerType.NO
                val isYes = answerData.answer == AnswerType.YES
                val isNa = answerData.answer == AnswerType.NA
                val showNotes = isNo || answerData.notes.isNotBlank() || expandedNotesIds.contains(item.id)

                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        when (answerData.answer) {
                            AnswerType.YES -> SafetyTeal.copy(alpha = 0.45f)
                            AnswerType.NO -> DangerRed.copy(alpha = 0.6f)
                            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        }
                    ),
                    elevation = CardDefaults.cardElevation(2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("question_card_${item.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = item.id,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Text(
                                    text = item.getLocalizedCategory(language),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (item.is_critical) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = CriticalOrange.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, CriticalOrange.copy(alpha = 0.4f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Warning,
                                            contentDescription = "Critical",
                                            tint = CriticalOrange,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = AppStrings.get("critical_badge", language),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Black,
                                            color = CriticalOrange
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = item.getLocalizedText(language),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 21.sp
                        )

                        // Glove-friendly 56dp single-line YA / TIDAK / N/A buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (hapticFeedbackEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onAnswerSelected(item.id, AnswerType.YES)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(56.dp)
                                    .testTag("btn_answer_yes_${item.id}"),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isYes) SafetyTeal else MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if (isYes) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                elevation = if (isYes) ButtonDefaults.buttonElevation(4.dp) else ButtonDefaults.buttonElevation(0.dp)
                            ) {
                                Icon(
                                    imageVector = if (isYes) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
                                    contentDescription = "Yes",
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (language == AppLanguage.ID) "YA" else "YES",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Button(
                                onClick = {
                                    if (hapticFeedbackEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onAnswerSelected(item.id, AnswerType.NO)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(56.dp)
                                    .testTag("btn_answer_no_${item.id}"),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isNo) DangerRed else MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if (isNo) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                elevation = if (isNo) ButtonDefaults.buttonElevation(4.dp) else ButtonDefaults.buttonElevation(0.dp)
                            ) {
                                Icon(
                                    imageVector = if (isNo) Icons.Filled.Cancel else Icons.Outlined.Cancel,
                                    contentDescription = "No",
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (language == AppLanguage.ID) "TIDAK" else "NO",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    if (hapticFeedbackEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onAnswerSelected(item.id, AnswerType.NA)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(56.dp)
                                    .testTag("btn_answer_na_${item.id}"),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (isNa) Color(0xFF475569) else Color.Transparent,
                                    contentColor = if (isNa) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                border = if (isNa) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Text(
                                    text = "N/A",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        if (!showNotes) {
                            TextButton(
                                onClick = { expandedNotesIds = expandedNotesIds + item.id },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                            ) {
                                Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (language == AppLanguage.ID) "+ Catatan Lapangan" else "+ Field Notes",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        } else {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(quickTags) { tag ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                                        modifier = Modifier.clickable {
                                            val newNotes = if (answerData.notes.isBlank()) tag else "${answerData.notes}, $tag"
                                            onNotesChanged(item.id, newNotes)
                                        }
                                    ) {
                                        Text(
                                            text = "+ $tag",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = answerData.notes,
                                onValueChange = { onNotesChanged(item.id, it) },
                                label = { Text(AppStrings.get("notes_label", language), fontSize = 12.sp) },
                                placeholder = { Text(AppStrings.get("notes_placeholder", language), fontSize = 12.sp) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("survey_notes_field_${item.id}"),
                                shape = RoundedCornerShape(12.dp),
                                minLines = 2,
                                maxLines = 4
                            )
                        }

                        // PIC Assignment Block for Non-Compliant (NO) Issues (Company-Filtered Searchable Dropdown)
                        if (isNo) {
                            val selectedPicValue = remember(
                                answerData.assignedPicEmail,
                                answerData.assignedPicName,
                                companyFilteredRoster
                            ) {
                                val matched = companyFilteredRoster.firstOrNull { member ->
                                    (answerData.assignedPicEmail.isNotBlank() &&
                                        member.email.equals(answerData.assignedPicEmail, ignoreCase = true)) ||
                                        (answerData.assignedPicName.isNotBlank() &&
                                            EObsTrackerStats.isSamePerson(member.name, answerData.assignedPicName))
                                }
                                matched?.let { it.email.ifBlank { it.name } } ?: ""
                            }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = DangerRed.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Default.PersonSearch, contentDescription = null, tint = DangerRed, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = if (language == AppLanguage.ID) {
                                                "Penugasan PIC ($company):"
                                            } else {
                                                "Assign PIC ($company):"
                                            },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = DangerRed
                                        )
                                    }

                                    SleekDropdownField(
                                        label = AppStrings.get("lsr_pic_dropdown_label", language),
                                        value = selectedPicValue,
                                        options = picDropdownOptions,
                                        onValueChange = { pickedKey ->
                                            val pickedMember = companyFilteredRoster.firstOrNull { member ->
                                                member.email.equals(pickedKey, ignoreCase = true) ||
                                                    member.name.equals(pickedKey, ignoreCase = true)
                                            }
                                            if (pickedMember != null) {
                                                onPicSelected(item.id, pickedMember)
                                            }
                                        },
                                        placeholder = AppStrings.get("lsr_pic_dropdown_placeholder", language),
                                        leadingIcon = Icons.Default.Person,
                                        accentColor = DangerRed,
                                        searchable = true,
                                        searchPlaceholder = if (language == AppLanguage.ID) {
                                            "Cari nama / jabatan PIC..."
                                        } else {
                                            "Search PIC name / role..."
                                        },
                                        allowCustomInput = false,
                                        emptyMessage = if (language == AppLanguage.ID) {
                                            "Belum ada user terdaftar untuk perusahaan \"$company\""
                                        } else {
                                            "No registered users found for company \"$company\""
                                        }
                                    )

                                    val attachedPhoto = activeAnswerPhotos[item.id]
                                    if (attachedPhoto == null) {
                                        OutlinedButton(
                                            onClick = { cameraTargetQuestionId = item.id },
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, BrandEmerald.copy(alpha = 0.45f)),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandEmerald),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CameraAlt,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (language == AppLanguage.ID) {
                                                    "Tambah Foto Bukti (Opsional)"
                                                } else {
                                                    "Add Evidence Photo (Optional)"
                                                },
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            AsyncImage(
                                                model = attachedPhoto.file,
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(140.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = if (language == AppLanguage.ID) {
                                                        "Foto terlampir • ${(attachedPhoto.file.length() / 1024L).coerceAtLeast(1L)} KB"
                                                    } else {
                                                        "Photo attached • ${(attachedPhoto.file.length() / 1024L).coerceAtLeast(1L)} KB"
                                                    },
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = BrandEmerald
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                    Text(
                                                        text = if (language == AppLanguage.ID) "Ulang" else "Retake",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = BrandEmerald,
                                                        modifier = Modifier.clickable { cameraTargetQuestionId = item.id }
                                                    )
                                                    Text(
                                                        text = if (language == AppLanguage.ID) "Hapus" else "Remove",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = DangerRed,
                                                        modifier = Modifier.clickable { onClearQuestionPhoto(item.id) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
        }

        // Sticky Bottom Bar: Draft + Submit LSR Audit
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onSaveDraft,
                    modifier = Modifier
                        .weight(0.9f)
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Save,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (language == AppLanguage.ID) "Simpan Draft" else "Save Draft",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Button(
                    onClick = onSubmitClicked,
                    enabled = isContextReady && answeredCount > 0,
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                        .testTag("survey_submit_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SafetyTeal),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = Color.White
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = AppStrings.get("lsr_submit_summary", language),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

// ==========================================
// 2. CHECKLIST MANAGER & IMPORT/EXPORT MODAL
// ==========================================
@Composable
fun ChecklistManagerDialog(
    language: AppLanguage,
    currentChecklist: List<LsrItem>,
    onExport: () -> String,
    onImport: (String) -> Boolean,
    onResetToDefault: () -> Unit,
    onGetSampleTemplate: () -> String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var jsonInputText by remember { mutableStateOf("") }
    var showResetConfirm by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(0) }
    var exportCopySuccess by remember { mutableStateOf(false) }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = {
                Text(
                    text = AppStrings.get("reset_confirm_title", language),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = AppStrings.get("reset_confirm_desc", language)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        onResetToDefault()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) {
                    Text(AppStrings.get("reset_default_btn", language))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(AppStrings.get("cancel_btn", language))
                }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
                .padding(vertical = 12.dp),
            elevation = CardDefaults.cardElevation(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SafetyBlue.copy(alpha = 0.12f),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Tune, contentDescription = null, tint = SafetyBlue)
                            }
                        }
                        Column {
                            Text(
                                text = AppStrings.get("manage_checklist_title", language),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${currentChecklist.size} ${AppStrings.get("active_items_count", language)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close")
                    }
                }

                // Tab Switcher
                TabRow(
                    selectedTabIndex = activeTab,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp))
                ) {
                    Tab(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        text = { Text(AppStrings.get("export_btn", language), fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                    )
                    Tab(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        text = { Text(AppStrings.get("import_btn", language), fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                    )
                }

                // Body content based on tab
                if (activeTab == 0) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = AppStrings.get("manage_checklist_subtitle", language),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = AppStrings.get("export_dialog_title", language),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )

                                    Button(
                                        onClick = {
                                            val json = onExport()
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            val clip = ClipData.newPlainText("LSR_Checklist_JSON", json)
                                            clipboard.setPrimaryClip(clip)
                                            exportCopySuccess = true
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = SafetyBlue),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (exportCopySuccess) AppStrings.get("copied_success", language) else AppStrings.get("copy_clipboard", language),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = DarkNavySurface,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = onExport().take(300) + "\n... (Total ${currentChecklist.size} items)",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            color = Color(0xFF80D8FF)
                                        ),
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { showResetConfirm = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                            border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(AppStrings.get("reset_default_btn", language), fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    // TAB 1: Import JSON
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = AppStrings.get("import_instructions", language),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        FilledTonalButton(
                            onClick = {
                                jsonInputText = onGetSampleTemplate()
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.DataObject, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(AppStrings.get("load_sample_template", language), fontSize = 12.sp)
                        }

                        OutlinedTextField(
                            value = jsonInputText,
                            onValueChange = { jsonInputText = it },
                            placeholder = { Text(AppStrings.get("paste_json_placeholder", language), fontSize = 11.sp) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                            shape = RoundedCornerShape(12.dp),
                            textStyle = TextStyle(fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        )

                        Button(
                            onClick = {
                                val success = onImport(jsonInputText.trim())
                                if (success) onDismiss()
                            },
                            enabled = jsonInputText.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SafetyTeal),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(AppStrings.get("apply_checklist_btn", language), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// 3. SUBMIT CONFIRMATION DIALOG
// ==========================================
@Composable
fun SubmitConfirmationDialog(
    language: AppLanguage,
    answeredCount: Int,
    unansweredCount: Int,
    totalCount: Int,
    isSubmitting: Boolean = false,
    onSubmit: (entryFlag: String, incidentDate: String, lateEntryReason: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var locState by remember { mutableStateOf<LocationCheckResult?>(null) }
    var checkingGps by remember { mutableStateOf(true) }
    var isLateEntry by remember { mutableStateOf(false) }
    var incidentDate by remember { mutableStateOf("") }
    var lateEntryReason by remember { mutableStateOf("") }

    var hasLocationPermission by remember {
        mutableStateOf(LocationGuard.hasLocationPermission(context))
    }

    val locPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasLocationPermission = LocationGuard.hasLocationPermission(context)
        if (hasLocationPermission) {
            scope.launch {
                checkingGps = true
                locState = LocationGuard.acquireVerifiedLocation(context)
                checkingGps = false
            }
        } else {
            checkingGps = false
        }
    }

    LaunchedEffect(Unit) {
        if (hasLocationPermission) {
            checkingGps = true
            locState = LocationGuard.acquireVerifiedLocation(context)
            checkingGps = false
        } else {
            checkingGps = false
        }
    }

    val isGpsVerified = locState is LocationCheckResult.VerifiedFix
    val canSubmit = !isSubmitting && isGpsVerified && (!isLateEntry || (incidentDate.isNotBlank() && lateEntryReason.isNotBlank()))

    Dialog(onDismissRequest = { if (!isSubmitting) onDismiss() }) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Send,
                        contentDescription = null,
                        tint = SafetyTeal,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = AppStrings.get("submit_confirm_title", language),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = AppStrings.get("submit_confirm_desc", language),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(if (language == AppLanguage.ID) "Item Terisi:" else "Completed Items:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("$answeredCount / $totalCount", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = SafetyTeal)
                        }
                        if (unansweredCount > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(if (language == AppLanguage.ID) "Belum Dijawab:" else "Unanswered:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("$unansweredCount item", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DangerRed)
                            }
                        }
                    }
                }

                // Live Anti-Fake GPS Verification Banner
                val gpsColor = when (locState) {
                    is LocationCheckResult.VerifiedFix -> BrandEmerald
                    is LocationCheckResult.MockDetected -> DangerRed
                    else -> AmberGold
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = gpsColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, gpsColor.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isGpsVerified) Icons.Default.GpsFixed else Icons.Default.GpsOff,
                            contentDescription = null,
                            tint = gpsColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = when (val st = locState) {
                                is LocationCheckResult.VerifiedFix ->
                                    if (language == AppLanguage.ID) "Lokasi perangkat terverifikasi"
                                    else "Device location verified"
                                is LocationCheckResult.MockDetected -> st.message
                                is LocationCheckResult.Unavailable -> st.reason
                                null -> if (checkingGps) "Memverifikasi lokasi..." else "Menunggu lokasi..."
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = gpsColor,
                            modifier = Modifier.weight(1f)
                        )
                        if (!hasLocationPermission) {
                            TextButton(onClick = {
                                locPermLauncher.launch(
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                                )
                            }) {
                                Text(
                                    text = AppStrings.get("loc_disclosure_agree", language),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else if (!isGpsVerified) {
                            TextButton(onClick = {
                                scope.launch {
                                    checkingGps = true
                                    locState = LocationGuard.acquireVerifiedLocation(context)
                                    checkingGps = false
                                }
                            }) {
                                Text("Retry", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (!hasLocationPermission) {
                    Text(
                        text = AppStrings.get("loc_disclosure_body", language),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp
                    )
                }

                // Late Entry Mode Toggle (captured_at stays locked to device real-time)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isLateEntry) AmberGold.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(1.dp, if (isLateEntry) AmberGold.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = AppStrings.get("late_entry_toggle", language),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(checked = isLateEntry, onCheckedChange = { isLateEntry = it })
                        }
                        if (isLateEntry) {
                            OutlinedTextField(
                                value = incidentDate,
                                onValueChange = { incidentDate = it },
                                label = { Text(AppStrings.get("late_entry_incident_date", language), fontSize = 11.sp) },
                                placeholder = { Text("YYYY-MM-DD HH:mm") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = lateEntryReason,
                                onValueChange = { lateEntryReason = it },
                                label = { Text(AppStrings.get("late_entry_reason", language), fontSize = 11.sp) },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isSubmitting
                    ) {
                        Text(AppStrings.get("cancel_btn", language))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onSubmit(
                                if (isLateEntry) "LATE_ENTRY" else "ON_TIME",
                                incidentDate.trim(),
                                lateEntryReason.trim()
                            )
                        },
                        enabled = canSubmit,
                        colors = ButtonDefaults.buttonColors(containerColor = SafetyTeal),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(AppStrings.get("submit_now_btn", language), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun shareExportedFile(
    context: Context,
    uri: Uri,
    mimeType: String,
    chooserTitle: String
) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(sendIntent, chooserTitle))
}

// ==========================================
// 4. FULL-PAGE RECORD DETAIL DIALOG
// ==========================================
@Composable
fun RecordDetailDialog(
    language: AppLanguage,
    record: InspectionRecord,
    checklistItems: List<LsrItem>,
    onExportPdf: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedFilter by remember { mutableStateOf("ALL") } // "ALL", "NO", "YES", "NA"

    // Parse answers and applicable modules from JSON
    val parsedData = remember(record.answersJson) {
        val modules = mutableListOf<String>()
        val answersMap = mutableMapOf<String, Pair<String, String>>() // id -> (answer, notes)
        try {
            val root = JSONObject(record.answersJson)
            if (root.has("applicableModules")) {
                val arr = root.optJSONArray("applicableModules")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        modules.add(arr.optString(i))
                    }
                }
            }
            val answersObj = if (root.has("answers")) root.optJSONObject("answers") ?: JSONObject() else root
            val keys = answersObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (key == "applicableModules") continue
                val obj = answersObj.optJSONObject(key)
                if (obj != null) {
                    val ans = obj.optString("answer", "UNANSWERED")
                    val notes = obj.optString("notes", "")
                    answersMap[key] = Pair(ans, notes)
                }
            }
        } catch (e: Exception) {
            // Fallback
        }
        Pair(modules, answersMap)
    }

    val applicableModules = parsedData.first
    val recordedAnswers = parsedData.second

    // Evaluated items: items present in recordedAnswers, or all checklistItems if no specific map
    val evaluatedItems = remember(checklistItems, recordedAnswers) {
        if (recordedAnswers.isNotEmpty()) {
            checklistItems.filter { recordedAnswers.containsKey(it.id) }
        } else {
            checklistItems
        }
    }

    val yesItems = evaluatedItems.filter { (recordedAnswers[it.id]?.first ?: "UNANSWERED") in listOf("YES", "NA") }
    val noItems = evaluatedItems.filter { (recordedAnswers[it.id]?.first ?: "UNANSWERED") == "NO" }
    val naItems = evaluatedItems.filter { (recordedAnswers[it.id]?.first ?: "UNANSWERED") == "NA" }

    val displayedItems = when (selectedFilter) {
        "NO" -> noItems
        "YES" -> evaluatedItems.filter { (recordedAnswers[it.id]?.first ?: "UNANSWERED") == "YES" }
        "NA" -> naItems
        else -> evaluatedItems
    }

    val dateStr = remember(record.timestamp) {
        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(record.timestamp))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Scaffold(
                topBar = {
                    Surface(
                        tonalElevation = 4.dp,
                        shadowElevation = 6.dp,
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(onClick = onDismiss) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Close",
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Column {
                                    Text(
                                        text = if (language == AppLanguage.ID) "Detail Laporan Audit Lapangan" else "Field HSE Audit Report",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${record.area} • $dateStr",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            IconButton(
                                onClick = {
                                    val summary = buildString {
                                        appendLine("📋 *HSSE LIFE-SAVING RULES AUDIT REPORT*")
                                        appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                                        appendLine("📍 Lokasi / Area : ${record.area}")
                                        appendLine("👤 Inspektur     : ${record.inspectorName}")
                                        appendLine("📅 Tanggal       : $dateStr")
                                        appendLine("📊 Kepatuhan     : ${record.score}% (${if (record.score >= 80) "SESUAI / AMAN" else "PERLU TINDAKAN KOREKTIF"})")
                                        appendLine("📝 Evaluasi      : ${evaluatedItems.size} Aturan • ${noItems.size} Temuan")
                                        if (applicableModules.isNotEmpty()) {
                                            appendLine("🎯 Modul Relevan : ${applicableModules.joinToString(", ")}")
                                        }
                                        if (noItems.isNotEmpty()) {
                                            appendLine("\n🚨 *DAFTAR TEMUAN NON-COMPLIANCE (NO):*")
                                            noItems.forEachIndexed { i, itm ->
                                                val note = recordedAnswers[itm.id]?.second
                                                appendLine("${i + 1}. [${itm.id}] ${itm.getLocalizedCategory(language)}: ${itm.getLocalizedText(language)}")
                                                if (!note.isNullOrBlank()) appendLine("   Catatan: $note")
                                            }
                                        }
                                        appendLine("\nGenerated via HSSE Tech Life-Saving Rules Inspection App")
                                    }
                                    val sendIntent = Intent().apply {
                                        action = Intent.ACTION_SEND
                                        putExtra(Intent.EXTRA_TEXT, summary)
                                        type = "text/plain"
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Share HSE Audit Report"))
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "Share",
                                    tint = SafetyBlue
                                )
                            }
                        }
                    }
                },
                bottomBar = {
                    Surface(
                        tonalElevation = 8.dp,
                        shadowElevation = 12.dp,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FilledTonalButton(
                                onClick = onExportPdf,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = AppStrings.get("export_pdf_btn", language),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Button(
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = SafetyBlue)
                            ) {
                                Text(if (language == AppLanguage.ID) "Tutup Laporan" else "Close Report", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            ) { innerPadding ->
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(top = 16.dp, bottom = 24.dp)
                ) {
                    // 1. Executive Compliance Score Card
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = DarkNavySurface),
                            elevation = CardDefaults.cardElevation(4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = if (language == AppLanguage.ID) "TINGKAT KEPATUHAN K3" else "HSE COMPLIANCE SCORE",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF93C5FD)
                                        )
                                        Row(
                                            verticalAlignment = Alignment.Bottom,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "${record.score}%",
                                                fontSize = 38.sp,
                                                fontWeight = FontWeight.Black,
                                                color = if (record.score >= 80) SafetyTeal else DangerRed
                                            )
                                            Text(
                                                text = if (record.score >= 80) (if (language == AppLanguage.ID) "SESUAI / AMAN" else "COMPLIANT") else (if (language == AppLanguage.ID) "PERLU TINDAKAN" else "ACTION REQ."),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (record.score >= 80) SafetyTeal else DangerRed,
                                                modifier = Modifier.padding(bottom = 8.dp)
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (record.isSynced) SafetyTeal.copy(alpha = 0.2f) else AmberGold.copy(alpha = 0.2f),
                                        border = BorderStroke(1.dp, if (record.isSynced) SafetyTeal.copy(alpha = 0.4f) else AmberGold.copy(alpha = 0.4f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (record.isSynced) Icons.Default.CloudDone else Icons.Default.CloudUpload,
                                                contentDescription = null,
                                                tint = if (record.isSynced) SafetyTeal else AmberGold,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = if (record.isSynced) (if (language == AppLanguage.ID) "Tersinkron Cloud" else "Cloud Synced") else (if (language == AppLanguage.ID) "Lokal Saja" else "Local Only"),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (record.isSynced) SafetyTeal else AmberGold
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(color = Color.White.copy(alpha = 0.15f))

                                // Grid stats
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(if (language == AppLanguage.ID) "Inspektur" else "Inspector", fontSize = 11.sp, color = Color(0xFF94A3B8))
                                        Text(record.inspectorName, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                    Column {
                                        Text(if (language == AppLanguage.ID) "Lokasi / Area" else "Area", fontSize = 11.sp, color = Color(0xFF94A3B8))
                                        Text(record.area, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                    Column {
                                        Text(if (language == AppLanguage.ID) "Temuan K3" else "Findings", fontSize = 11.sp, color = Color(0xFF94A3B8))
                                        Text("${noItems.size} Item", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (noItems.isNotEmpty()) DangerRed else SafetyTeal)
                                    }
                                }
                            }
                        }
                    }

                    // 2. Applicable Modules Scope Card (if available)
                    if (applicableModules.isNotEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Default.Category, contentDescription = null, tint = SafetyBlue, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = if (language == AppLanguage.ID) "Modul LSR Relevan di Area Ini:" else "Applicable LSR Modules in Area:",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }

                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        items(applicableModules) { mod ->
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = SafetyTeal.copy(alpha = 0.12f),
                                                border = BorderStroke(1.dp, SafetyTeal.copy(alpha = 0.3f))
                                            ) {
                                                Text(
                                                    text = "✓ $mod",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = SafetyTeal,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 3. Filter Tabs (All, NO, YES, NA)
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedFilter == "ALL",
                                onClick = { selectedFilter = "ALL" },
                                label = { Text(if (language == AppLanguage.ID) "Semua (${evaluatedItems.size})" else "All (${evaluatedItems.size})", fontSize = 11.sp) },
                                shape = RoundedCornerShape(10.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SafetyBlue.copy(alpha = 0.2f),
                                    selectedLabelColor = SafetyBlue
                                )
                            )

                            FilterChip(
                                selected = selectedFilter == "NO",
                                onClick = { selectedFilter = "NO" },
                                label = { Text("🚨 Temuan (${noItems.size})", fontSize = 11.sp, fontWeight = if (noItems.isNotEmpty()) FontWeight.Bold else FontWeight.Normal) },
                                shape = RoundedCornerShape(10.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = DangerRed.copy(alpha = 0.2f),
                                    selectedLabelColor = DangerRed
                                )
                            )

                            FilterChip(
                                selected = selectedFilter == "YES",
                                onClick = { selectedFilter = "YES" },
                                label = { Text("✅ Sesuai (${yesItems.size - naItems.size})", fontSize = 11.sp) },
                                shape = RoundedCornerShape(10.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SafetyTeal.copy(alpha = 0.2f),
                                    selectedLabelColor = SafetyTeal
                                )
                            )

                            if (naItems.isNotEmpty()) {
                                FilterChip(
                                    selected = selectedFilter == "NA",
                                    onClick = { selectedFilter = "NA" },
                                    label = { Text("N/A (${naItems.size})", fontSize = 11.sp) },
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }
                        }
                    }

                    // 4. Evaluated Checklist Item Cards
                    items(displayedItems) { item ->
                        val ansData = recordedAnswers[item.id]
                        val ansType = ansData?.first ?: "UNANSWERED"
                        val notes = ansData?.second ?: ""

                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(
                                1.dp,
                                when (ansType) {
                                    "NO" -> DangerRed.copy(alpha = 0.5f)
                                    "YES" -> SafetyTeal.copy(alpha = 0.4f)
                                    else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                }
                            ),
                            elevation = CardDefaults.cardElevation(2.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = SafetyBlue.copy(alpha = 0.12f)
                                        ) {
                                            Text(
                                                text = item.id,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = SafetyBlue,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Text(
                                            text = item.getLocalizedCategory(language),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    // Answer Status Pill
                                    when (ansType) {
                                        "YES" -> {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = SafetyTeal.copy(alpha = 0.18f),
                                                border = BorderStroke(1.dp, SafetyTeal.copy(alpha = 0.5f))
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SafetyTeal, modifier = Modifier.size(14.dp))
                                                    Text(if (language == AppLanguage.ID) "SESUAI" else "COMPLIANT", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = SafetyTeal)
                                                }
                                            }
                                        }
                                        "NO" -> {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = DangerRed.copy(alpha = 0.18f),
                                                border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.5f))
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(Icons.Default.Warning, contentDescription = null, tint = DangerRed, modifier = Modifier.size(14.dp))
                                                    Text(if (language == AppLanguage.ID) "NON-COMPLIANCE" else "NON-COMPLIANT", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = DangerRed)
                                                }
                                            }
                                        }
                                        "NA" -> {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant
                                            ) {
                                                Text("N/A", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                            }
                                        }
                                        else -> {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant
                                            ) {
                                                Text(if (language == AppLanguage.ID) "Belum Dijawab" else "Unanswered", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                            }
                                        }
                                    }
                                }

                                Text(
                                    text = item.getLocalizedText(language),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium
                                )

                                // Standard reference pill
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Default.MenuBook, contentDescription = null, tint = SafetyBlue, modifier = Modifier.size(12.dp))
                                    Text(
                                        text = item.standard_ref,
                                        fontSize = 10.sp,
                                        color = SafetyBlue,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                // Inspector Notes if present
                                if (notes.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (ansType == "NO") DangerRed.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        border = BorderStroke(1.dp, if (ansType == "NO") DangerRed.copy(alpha = 0.3f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.EditNote,
                                                contentDescription = null,
                                                tint = if (ansType == "NO") DangerRed else MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Column {
                                                Text(
                                                    text = if (language == AppLanguage.ID) "Catatan Lapangan & Temuan:" else "Field Observation Notes:",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (ansType == "NO") DangerRed else MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = notes,
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
