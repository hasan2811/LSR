package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.components.HseBrandBadge
import com.example.ui.theme.*

private enum class OnboardingMode {
    WELCOME,
    CREATE,
    JOIN
}

@Composable
fun GetStartedScreen(
    language: AppLanguage,
    existingConfig: ProjectSetupConfig?,
    hasCompletedOnboardingBefore: Boolean,
    onToggleLanguage: () -> Unit,
    onCompleteCreateProject: (ProjectSetupConfig) -> Boolean,
    onCompleteJoinProject: (projectCode: String, backendTier: BackendTier, gatewayUrl: String, clientId: String) -> Boolean,
    onSkipToLogin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    var mode by remember { mutableStateOf(OnboardingMode.WELCOME) }
    var createStep by remember { mutableIntStateOf(0) } // 0, 1, 2
    var errorText by remember { mutableStateOf<String?>(null) }
    var infoBanner by remember { mutableStateOf<String?>(null) }
    var showGasGuideDialog by remember { mutableStateOf(false) }

    val downloadCodeGsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(GoogleAppsScriptSnippet.CODE_GS.toByteArray(Charsets.UTF_8))
                } ?: error("OutputStream null")
            }.onSuccess {
                infoBanner = AppStrings.get("gs_code_saved_ok", language)
            }.onFailure {
                errorText = AppStrings.get("gs_code_save_failed", language)
            }
        }
    }

    // Create Project state (prefilled from existingConfig if re-opening)
    var projectName by remember(existingConfig) {
        mutableStateOf(existingConfig?.projectName.orEmpty())
    }
    var projectCode by remember(existingConfig) {
        mutableStateOf(
            existingConfig?.projectCode?.takeIf { it.isNotBlank() }
                ?: ProjectSetupConfig.generateProjectCode("HSSE")
        )
    }
    var codeEditedManually by remember(existingConfig) {
        mutableStateOf(!existingConfig?.projectCode.isNullOrBlank())
    }
    var selectedTier by remember(existingConfig) {
        mutableStateOf(existingConfig?.backendTier ?: BackendTier.STARTER_GAS)
    }
    var gasUrlInput by remember(existingConfig) {
        mutableStateOf(
            if (existingConfig?.backendTier == BackendTier.STARTER_GAS) existingConfig.gatewayUrl else ""
        )
    }
    var cloudflareUrlInput by remember(existingConfig) {
        mutableStateOf(
            if (existingConfig?.backendTier == BackendTier.GROWTH_CLOUDFLARE && existingConfig.gatewayUrl.isNotBlank())
                existingConfig.gatewayUrl
            else EObsGatewayConfig.DEFAULT_CLOUDFLARE_URL
        )
    }
    var clientIdInput by remember(existingConfig) {
        mutableStateOf(existingConfig?.clientId.orEmpty())
    }

    // Master Data Dropdown builders (pre-filled with starter presets when creating new project)
    var locations by remember(existingConfig) {
        mutableStateOf(
            existingConfig?.normalizedLocations() ?: ProjectSetupConfig.DEFAULT_SUGGESTED_LOCATIONS
        )
    }
    var newLocationInput by remember { mutableStateOf("") }

    var companies by remember(existingConfig) {
        mutableStateOf(
            existingConfig?.normalizedCompanies() ?: ProjectSetupConfig.DEFAULT_SUGGESTED_COMPANIES
        )
    }
    var newCompanyInput by remember { mutableStateOf("") }

    // Initial Users builder (5 company-matched starter users)
    var draftUsers by remember(existingConfig) {
        mutableStateOf(
            existingConfig?.normalizedUsers() ?: ProjectSetupConfig.DEFAULT_STARTER_USERS
        )
    }
    var newUserName by remember { mutableStateOf("") }
    var newUserEmail by remember { mutableStateOf("") }
    var newUserRole by remember { mutableStateOf(ProjectSetupConfig.DEFAULT_ROLE_OPTIONS.first()) }
    var newUserCompany by remember(companies) {
        mutableStateOf(companies.firstOrNull().orEmpty())
    }

    // Join Project state
    var joinProjectCode by remember { mutableStateOf(existingConfig?.projectCode.orEmpty()) }
    var joinTier by remember { mutableStateOf(existingConfig?.backendTier ?: BackendTier.STARTER_GAS) }
    var joinGasUrl by remember { mutableStateOf("") }
    var joinCfUrl by remember { mutableStateOf(EObsGatewayConfig.DEFAULT_CLOUDFLARE_URL) }
    var joinClientId by remember { mutableStateOf("") }

    fun resolveErrorMessage(err: OnboardingValidationError): String {
        val key = when (err) {
            OnboardingValidationError.PROJECT_NAME_REQUIRED -> "gs_err_name_required"
            OnboardingValidationError.PROJECT_CODE_REQUIRED -> "gs_err_code_required"
            OnboardingValidationError.HTTPS_URL_REQUIRED -> "gs_err_url_required"
            OnboardingValidationError.INVALID_HTTPS_URL -> "gs_err_url_https"
            OnboardingValidationError.CLIENT_ID_REQUIRED -> "gs_err_client_id"
        }
        return AppStrings.get(key, language)
    }

    fun buildCreateConfig(): ProjectSetupConfig = ProjectSetupConfig(
        projectName = projectName,
        projectCode = projectCode,
        backendTier = selectedTier,
        gatewayUrl = when (selectedTier) {
            BackendTier.STARTER_GAS -> gasUrlInput
            BackendTier.GROWTH_CLOUDFLARE -> cloudflareUrlInput
            BackendTier.ENTERPRISE_FIREBASE -> ""
        },
        clientId = clientIdInput,
        locations = locations,
        companies = companies,
        users = draftUsers
    )

    val isId = language == AppLanguage.ID
    val stepProgress by animateFloatAsState(
        targetValue = when (mode) {
            OnboardingMode.CREATE -> (createStep + 1) / 3f
            OnboardingMode.JOIN -> 1f
            OnboardingMode.WELCOME -> 0f
        },
        label = "onboardingProgress"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        DarkNavySurface,
                        Color(0xFF0F172A),
                        Color(0xFF080D16)
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Header Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (mode == OnboardingMode.WELCOME) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = BrandEmerald.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, BrandEmerald.copy(alpha = 0.42f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                Icons.Default.RocketLaunch,
                                contentDescription = null,
                                tint = DarkPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = AppStrings.get("gs_badge", language),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = DarkPrimary,
                                letterSpacing = 0.6.sp
                            )
                        }
                    }
                } else {
                    Surface(
                        onClick = {
                            errorText = null
                            infoBanner = null
                            if (mode == OnboardingMode.CREATE && createStep > 0) {
                                createStep -= 1
                            } else {
                                mode = OnboardingMode.WELCOME
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = AppStrings.get("back", language),
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            if (mode == OnboardingMode.CREATE) {
                                Text(
                                    text = "${AppStrings.get("gs_step_label", language)} ${createStep + 1}/3",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            } else {
                                Text(
                                    text = AppStrings.get("back", language),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                FilledTonalButton(
                    onClick = onToggleLanguage,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color.White.copy(alpha = 0.1f),
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        Icons.Default.Language,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isId) "ID 🇮🇩" else "EN 🇬🇧",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (mode == OnboardingMode.CREATE) {
                LinearProgressIndicator(
                    progress = { stepProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = DarkPrimary,
                    trackColor = Color.White.copy(alpha = 0.1f)
                )
            }

            if (!errorText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = DangerRed.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = Color(0xFFFCA5A5),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = errorText.orEmpty(),
                            fontSize = 12.sp,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { errorText = null },
                            modifier = Modifier.size(20.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            if (!infoBanner.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = BrandEmerald.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, DarkPrimary.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = DarkPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = infoBanner.orEmpty(),
                            fontSize = 12.sp,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = Pair(mode, createStep),
                label = "getStartedContent"
            ) { (currentMode, step) ->
                when (currentMode) {
                    OnboardingMode.WELCOME -> {
                        WelcomeChoiceContent(
                            language = language,
                            hasCompletedOnboardingBefore = hasCompletedOnboardingBefore,
                            existingConfig = existingConfig,
                            onChooseCreate = {
                                errorText = null
                                createStep = 0
                                mode = OnboardingMode.CREATE
                            },
                            onChooseJoin = {
                                errorText = null
                                mode = OnboardingMode.JOIN
                            },
                            onSkipToLogin = onSkipToLogin
                        )
                    }

                    OnboardingMode.CREATE -> {
                        when (step) {
                            0 -> CreateStep1ProjectAndServer(
                                language = language,
                                projectName = projectName,
                                onProjectNameChange = { nextName ->
                                    projectName = nextName
                                    if (!codeEditedManually) {
                                        projectCode = ProjectSetupConfig.generateProjectCode(nextName)
                                    }
                                },
                                projectCode = projectCode,
                                onProjectCodeChange = { nextCode ->
                                    codeEditedManually = true
                                    projectCode = nextCode.uppercase()
                                },
                                onRegenerateCode = {
                                    codeEditedManually = false
                                    projectCode = ProjectSetupConfig.generateProjectCode(projectName)
                                },
                                onCopyCode = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(ClipData.newPlainText("Project Code", projectCode))
                                    infoBanner = AppStrings.get("gs_code_copied", language)
                                },
                                selectedTier = selectedTier,
                                onSelectTier = { selectedTier = it },
                                gasUrl = gasUrlInput,
                                onGasUrlChange = { gasUrlInput = it },
                                cloudflareUrl = cloudflareUrlInput,
                                onCloudflareUrlChange = { cloudflareUrlInput = it },
                                clientId = clientIdInput,
                                onClientIdChange = { clientIdInput = it },
                                onDownloadCodeGs = { downloadCodeGsLauncher.launch("Code.gs") },
                                onOpenGasGuide = { showGasGuideDialog = true },
                                onNext = {
                                    focusManager.clearFocus()
                                    val validation = ProjectSetupConfig.validateCreateConfig(buildCreateConfig())
                                    if (validation != null) {
                                        errorText = resolveErrorMessage(validation)
                                    } else {
                                        errorText = null
                                        infoBanner = null
                                        createStep = 1
                                    }
                                }
                            )

                            1 -> CreateStep2MasterDropdowns(
                                language = language,
                                locations = locations,
                                newLocationInput = newLocationInput,
                                onNewLocationChange = { newLocationInput = it },
                                onAddLocation = { loc ->
                                    val clean = loc.trim()
                                    if (clean.isNotBlank() && locations.none { it.equals(clean, ignoreCase = true) }) {
                                        locations = locations + clean
                                    }
                                    newLocationInput = ""
                                },
                                onRemoveLocation = { loc ->
                                    locations = locations.filterNot { it.equals(loc, ignoreCase = true) }
                                },
                                companies = companies,
                                newCompanyInput = newCompanyInput,
                                onNewCompanyChange = { newCompanyInput = it },
                                onAddCompany = { comp ->
                                    val clean = comp.trim()
                                    if (clean.isNotBlank() && companies.none { it.equals(clean, ignoreCase = true) }) {
                                        companies = companies + clean
                                        if (newUserCompany.isBlank()) newUserCompany = clean
                                    }
                                    newCompanyInput = ""
                                },
                                onRemoveCompany = { comp ->
                                    companies = companies.filterNot { it.equals(comp, ignoreCase = true) }
                                    if (newUserCompany.equals(comp, ignoreCase = true)) {
                                        newUserCompany = companies.firstOrNull().orEmpty()
                                    }
                                },
                                onLoadPreset = {
                                    locations = ProjectSetupConfig.DEFAULT_SUGGESTED_LOCATIONS
                                    companies = ProjectSetupConfig.DEFAULT_SUGGESTED_COMPANIES
                                    draftUsers = ProjectSetupConfig.DEFAULT_STARTER_USERS
                                    if (newUserCompany.isBlank()) {
                                        newUserCompany = companies.firstOrNull().orEmpty()
                                    }
                                },
                                onClearAll = {
                                    locations = emptyList()
                                    companies = emptyList()
                                    draftUsers = emptyList()
                                    newUserCompany = ""
                                },
                                onNext = {
                                    focusManager.clearFocus()
                                    if (newUserCompany.isBlank()) {
                                        newUserCompany = companies.firstOrNull().orEmpty()
                                    }
                                    errorText = null
                                    createStep = 2
                                }
                            )

                            else -> CreateStep3UsersAndSummary(
                                language = language,
                                projectName = projectName,
                                projectCode = projectCode,
                                selectedTier = selectedTier,
                                locationsCount = locations.size,
                                companies = companies,
                                draftUsers = draftUsers,
                                newUserName = newUserName,
                                onNewUserNameChange = { newUserName = it },
                                newUserEmail = newUserEmail,
                                onNewUserEmailChange = { newUserEmail = it },
                                newUserRole = newUserRole,
                                onNewUserRoleChange = { onNewUserRole -> newUserRole = onNewUserRole },
                                newUserCompany = newUserCompany,
                                onNewUserCompanyChange = { newUserCompany = it },
                                onAddUser = {
                                    val cleanName = newUserName.trim()
                                    if (cleanName.isNotBlank()) {
                                        draftUsers = draftUsers + OnboardingUserDraft(
                                            name = cleanName,
                                            email = newUserEmail.trim(),
                                            role = newUserRole,
                                            company = newUserCompany.ifBlank { companies.firstOrNull().orEmpty() }
                                        )
                                        newUserName = ""
                                        newUserEmail = ""
                                    }
                                },
                                onRemoveUser = { target ->
                                    draftUsers = draftUsers.filterNot { it == target }
                                },
                                onLoadStarterUsers = {
                                    val mergedCompanies = (companies + ProjectSetupConfig.DEFAULT_SUGGESTED_COMPANIES)
                                        .distinctBy { it.lowercase() }
                                    companies = mergedCompanies
                                    if (newUserCompany.isBlank()) {
                                        newUserCompany = mergedCompanies.firstOrNull().orEmpty()
                                    }
                                    draftUsers = ProjectSetupConfig.DEFAULT_STARTER_USERS
                                },
                                onClearUsers = {
                                    draftUsers = emptyList()
                                },
                                onFinish = {
                                    focusManager.clearFocus()
                                    val cfg = buildCreateConfig()
                                    val validation = ProjectSetupConfig.validateCreateConfig(cfg)
                                    if (validation != null) {
                                        errorText = resolveErrorMessage(validation)
                                    } else {
                                        errorText = null
                                        onCompleteCreateProject(cfg)
                                    }
                                }
                            )
                        }
                    }

                    OnboardingMode.JOIN -> {
                        JoinProjectContent(
                            language = language,
                            projectCode = joinProjectCode,
                            onProjectCodeChange = { joinProjectCode = it.uppercase() },
                            selectedTier = joinTier,
                            onSelectTier = { joinTier = it },
                            gasUrl = joinGasUrl,
                            onGasUrlChange = { joinGasUrl = it },
                            cloudflareUrl = joinCfUrl,
                            onCloudflareUrlChange = { joinCfUrl = it },
                            clientId = joinClientId,
                            onClientIdChange = { joinClientId = it },
                            onDownloadCodeGs = { downloadCodeGsLauncher.launch("Code.gs") },
                            onOpenGasGuide = { showGasGuideDialog = true },
                            onFinishJoin = {
                                focusManager.clearFocus()
                                val url = when (joinTier) {
                                    BackendTier.STARTER_GAS -> joinGasUrl
                                    BackendTier.GROWTH_CLOUDFLARE -> joinCfUrl
                                    BackendTier.ENTERPRISE_FIREBASE -> ""
                                }
                                val validation = ProjectSetupConfig.validateJoinConfig(
                                    projectCode = joinProjectCode,
                                    backendTier = joinTier,
                                    gatewayUrl = url,
                                    clientId = joinClientId
                                )
                                if (validation != null) {
                                    errorText = resolveErrorMessage(validation)
                                } else {
                                    errorText = null
                                    onCompleteJoinProject(joinProjectCode, joinTier, url, joinClientId)
                                }
                            }
                        )
                    }
                }
            }
        }

        if (showGasGuideDialog) {
            GasGuideDialog(
                language = language,
                onDismiss = { showGasGuideDialog = false },
                onCodeCopied = {
                    infoBanner = AppStrings.get("gs_code_copied", language)
                }
            )
        }
    }
}

@Composable
private fun WelcomeChoiceContent(
    language: AppLanguage,
    hasCompletedOnboardingBefore: Boolean,
    existingConfig: ProjectSetupConfig?,
    onChooseCreate: () -> Unit,
    onChooseJoin: () -> Unit,
    onSkipToLogin: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        HseBrandBadge(
            containerSize = 82.dp,
            logoSize = 54.dp
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = AppStrings.get("gs_welcome_title", language),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Text(
                text = AppStrings.get("gs_welcome_subtitle", language),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.75f),
                textAlign = TextAlign.Center,
                lineHeight = 18.sp
            )
        }

        if (existingConfig != null && existingConfig.projectCode.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = BrandEmerald.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, DarkPrimary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = DarkPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${AppStrings.get("gs_active_project_label", language)}: ${existingConfig.projectName}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${existingConfig.projectCode} • ${tierShortLabel(existingConfig.backendTier, language)}",
                            fontSize = 11.sp,
                            color = DarkPrimary,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        // Option 1: Create New Project
        OnboardingChoiceCard(
            title = AppStrings.get("gs_create_title", language),
            description = AppStrings.get("gs_create_desc", language),
            icon = Icons.Default.AddBusiness,
            accentColor = BrandEmerald,
            badgeText = "NEW",
            modifier = Modifier.testTag("btn_get_started_create"),
            onClick = onChooseCreate
        )

        // Option 2: Join Existing Project
        OnboardingChoiceCard(
            title = AppStrings.get("gs_join_title", language),
            description = AppStrings.get("gs_join_desc", language),
            icon = Icons.Default.GroupAdd,
            accentColor = SafetyTeal,
            badgeText = "JOIN",
            modifier = Modifier.testTag("btn_get_started_join"),
            onClick = onChooseJoin
        )

        // Progressive 3-Tier Server Path Overview
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF1E293B).copy(alpha = 0.72f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = AppStrings.get("gs_tier_road_title", language),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White.copy(alpha = 0.7f),
                    letterSpacing = 0.4.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TierMiniPill(
                        label = AppStrings.get("gs_tier_starter_short", language),
                        color = DarkPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.4f),
                        modifier = Modifier.size(12.dp)
                    )
                    TierMiniPill(
                        label = AppStrings.get("gs_tier_growth_short", language),
                        color = AmberGold,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.4f),
                        modifier = Modifier.size(12.dp)
                    )
                    TierMiniPill(
                        label = AppStrings.get("gs_tier_enterprise_short", language),
                        color = Color(0xFF60A5FA),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        TextButton(
            onClick = onSkipToLogin,
            modifier = Modifier.testTag("btn_get_started_skip")
        ) {
            Text(
                text = AppStrings.get(
                    if (hasCompletedOnboardingBefore) "gs_back_to_login" else "gs_skip_to_login",
                    language
                ),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = DarkPrimary
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = DarkPrimary,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun OnboardingChoiceCard(
    title: String,
    description: String,
    icon: ImageVector,
    accentColor: Color,
    badgeText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF1E293B).copy(alpha = 0.94f),
        border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.45f)),
        shadowElevation = 4.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = accentColor.copy(alpha = 0.18f),
                modifier = Modifier.size(50.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accentColor.copy(alpha = 0.22f)
                    ) {
                        Text(
                            text = badgeText,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = description,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.72f),
                    lineHeight = 16.sp
                )
            }

            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun TierMiniPill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.32f)),
        modifier = modifier
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 13.sp,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun CreateStep1ProjectAndServer(
    language: AppLanguage,
    projectName: String,
    onProjectNameChange: (String) -> Unit,
    projectCode: String,
    onProjectCodeChange: (String) -> Unit,
    onRegenerateCode: () -> Unit,
    onCopyCode: () -> Unit,
    selectedTier: BackendTier,
    onSelectTier: (BackendTier) -> Unit,
    gasUrl: String,
    onGasUrlChange: (String) -> Unit,
    cloudflareUrl: String,
    onCloudflareUrlChange: (String) -> Unit,
    clientId: String,
    onClientIdChange: (String) -> Unit,
    onDownloadCodeGs: () -> Unit,
    onOpenGasGuide: () -> Unit,
    onNext: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        StepHeaderBlock(
            title = AppStrings.get("gs_step_1_title", language),
            subtitle = AppStrings.get("gs_step_1_desc", language)
        )

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B).copy(alpha = 0.94f)),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SleekDarkInput(
                    label = AppStrings.get("gs_project_name_label", language),
                    value = projectName,
                    onValueChange = onProjectNameChange,
                    placeholder = AppStrings.get("gs_project_name_hint", language),
                    leadingIcon = Icons.Default.Apartment,
                    capitalization = KeyboardCapitalization.Words
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = AppStrings.get("gs_project_code_label", language),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SleekDarkTextBox(
                            value = projectCode,
                            onValueChange = onProjectCodeChange,
                            placeholder = AppStrings.get("gs_project_code_hint", language),
                            leadingIcon = Icons.Default.QrCode2,
                            monospace = true,
                            capitalization = KeyboardCapitalization.Characters,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            onClick = onRegenerateCode,
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = "Generate",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Surface(
                            onClick = onCopyCode,
                            shape = RoundedCornerShape(12.dp),
                            color = BrandEmerald.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, BrandEmerald.copy(alpha = 0.45f)),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "Copy",
                                    tint = DarkPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Text(
            text = AppStrings.get("gs_backend_tier_label", language),
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White.copy(alpha = 0.85f)
        )

        BackendTierSelectorCards(
            language = language,
            selectedTier = selectedTier,
            onSelectTier = onSelectTier,
            gasUrl = gasUrl,
            onGasUrlChange = onGasUrlChange,
            gasPlaceholder = AppStrings.get("gs_gas_url_optional_hint", language),
            cloudflareUrl = cloudflareUrl,
            onCloudflareUrlChange = onCloudflareUrlChange,
            clientId = clientId,
            onClientIdChange = onClientIdChange,
            onDownloadCodeGs = onDownloadCodeGs,
            onOpenGasGuide = onOpenGasGuide
        )

        Button(
            onClick = onNext,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("btn_gs_step1_next"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = BrandEmerald)
        ) {
            Text(
                text = AppStrings.get("gs_next_btn", language),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun BackendTierSelectorCards(
    language: AppLanguage,
    selectedTier: BackendTier,
    onSelectTier: (BackendTier) -> Unit,
    gasUrl: String,
    onGasUrlChange: (String) -> Unit,
    gasPlaceholder: String,
    cloudflareUrl: String,
    onCloudflareUrlChange: (String) -> Unit,
    clientId: String,
    onClientIdChange: (String) -> Unit,
    onDownloadCodeGs: () -> Unit,
    onOpenGasGuide: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Tier 1: Starter GAS (Code.gs)
        TierOptionCard(
            title = AppStrings.get("gs_tier_starter_title", language),
            badge = AppStrings.get("gs_tier_starter_badge", language),
            description = AppStrings.get("gs_tier_starter_desc", language),
            icon = Icons.Default.TableChart,
            accent = DarkPrimary,
            selected = selectedTier == BackendTier.STARTER_GAS,
            onClick = { onSelectTier(BackendTier.STARTER_GAS) }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DatabaseGuidingBox(
                    language = language,
                    accent = DarkPrimary,
                    dbText = AppStrings.get("gs_guide_starter_db", language),
                    useText = AppStrings.get("gs_guide_starter_use", language),
                    stepsText = AppStrings.get("gs_guide_starter_steps", language)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDownloadCodeGs,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, DarkPrimary.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DarkPrimary),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = AppStrings.get("gs_download_code_gs", language),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenGasGuide,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            Icons.Default.Code,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = AppStrings.get("gs_guide_open_btn", language),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                SleekDarkInput(
                    label = AppStrings.get("gs_gas_url_label", language),
                    value = gasUrl,
                    onValueChange = onGasUrlChange,
                    placeholder = gasPlaceholder,
                    leadingIcon = Icons.Default.Link,
                    keyboardType = KeyboardType.Uri
                )
            }
        }

        // Tier 2: Growth Cloudflare SaaS
        TierOptionCard(
            title = AppStrings.get("gs_tier_growth_title", language),
            badge = AppStrings.get("gs_tier_growth_badge", language),
            description = AppStrings.get("gs_tier_growth_desc", language),
            icon = Icons.Default.CloudSync,
            accent = AmberGold,
            selected = selectedTier == BackendTier.GROWTH_CLOUDFLARE,
            onClick = { onSelectTier(BackendTier.GROWTH_CLOUDFLARE) }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DatabaseGuidingBox(
                    language = language,
                    accent = AmberGold,
                    dbText = AppStrings.get("gs_guide_growth_db", language),
                    useText = AppStrings.get("gs_guide_growth_use", language),
                    stepsText = AppStrings.get("gs_guide_growth_steps", language)
                )
                SleekDarkInput(
                    label = AppStrings.get("gs_cf_url_label", language),
                    value = cloudflareUrl,
                    onValueChange = onCloudflareUrlChange,
                    placeholder = EObsGatewayConfig.DEFAULT_CLOUDFLARE_URL,
                    leadingIcon = Icons.Default.Public,
                    keyboardType = KeyboardType.Uri
                )
                SleekDarkInput(
                    label = AppStrings.get("gs_cf_client_id_label", language),
                    value = clientId,
                    onValueChange = onClientIdChange,
                    placeholder = AppStrings.get("gs_cf_client_id_hint", language),
                    leadingIcon = Icons.Default.Key
                )
            }
        }

        // Tier 3: Enterprise Firebase
        TierOptionCard(
            title = AppStrings.get("gs_tier_enterprise_title", language),
            badge = AppStrings.get("gs_tier_enterprise_badge", language),
            description = AppStrings.get("gs_tier_enterprise_desc", language),
            icon = Icons.Default.Hub,
            accent = Color(0xFF60A5FA),
            selected = selectedTier == BackendTier.ENTERPRISE_FIREBASE,
            onClick = { onSelectTier(BackendTier.ENTERPRISE_FIREBASE) }
        ) {
            DatabaseGuidingBox(
                language = language,
                accent = Color(0xFF60A5FA),
                dbText = AppStrings.get("gs_guide_enterprise_db", language),
                useText = AppStrings.get("gs_guide_enterprise_use", language),
                stepsText = AppStrings.get("gs_guide_enterprise_steps", language)
            )
        }
    }
}

@Composable
private fun DatabaseGuidingBox(
    language: AppLanguage,
    accent: Color,
    dbText: String,
    useText: String,
    stepsText: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.32f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = AppStrings.get("gs_guide_steps_label", language),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent
                )
            }
            Text(
                text = "${AppStrings.get("gs_guide_db_label", language)} $dbText",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                lineHeight = 15.sp
            )
            Text(
                text = "${AppStrings.get("gs_guide_use_label", language)} $useText",
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.8f),
                lineHeight = 15.sp
            )
            Text(
                text = stepsText,
                fontSize = 10.sp,
                color = Color.White.copy(alpha = 0.88f),
                lineHeight = 14.sp
            )
        }
    }
}

@Composable
private fun TierOptionCard(
    title: String,
    badge: String,
    description: String,
    icon: ImageVector,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    expandedContent: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) Color(0xFF1E293B) else Color(0xFF151E2E),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accent else Color.White.copy(alpha = 0.1f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accent.copy(alpha = 0.16f),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = title,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accent.copy(alpha = 0.18f),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Text(
                            text = badge,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                RadioButton(
                    selected = selected,
                    onClick = onClick,
                    colors = RadioButtonDefaults.colors(
                        selectedColor = accent,
                        unselectedColor = Color.White.copy(alpha = 0.45f)
                    )
                )
            }
            Text(
                text = description,
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.7f),
                lineHeight = 15.sp
            )
            if (selected) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                expandedContent()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateStep2MasterDropdowns(
    language: AppLanguage,
    locations: List<String>,
    newLocationInput: String,
    onNewLocationChange: (String) -> Unit,
    onAddLocation: (String) -> Unit,
    onRemoveLocation: (String) -> Unit,
    companies: List<String>,
    newCompanyInput: String,
    onNewCompanyChange: (String) -> Unit,
    onAddCompany: (String) -> Unit,
    onRemoveCompany: (String) -> Unit,
    onLoadPreset: () -> Unit,
    onClearAll: () -> Unit,
    onNext: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        StepHeaderBlock(
            title = AppStrings.get("gs_step_2_title", language),
            subtitle = AppStrings.get("gs_step_2_desc", language)
        )

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (locations.isNotEmpty() || companies.isNotEmpty())
                BrandEmerald.copy(alpha = 0.12f)
            else
                Color.White.copy(alpha = 0.06f),
            border = BorderStroke(
                1.dp,
                if (locations.isNotEmpty() || companies.isNotEmpty())
                    DarkPrimary.copy(alpha = 0.4f)
                else
                    Color.White.copy(alpha = 0.12f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (locations.isNotEmpty() || companies.isNotEmpty())
                        AppStrings.get("gs_preset_loaded_note", language)
                    else
                        AppStrings.get("gs_empty_dropdown_note", language),
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.88f),
                    lineHeight = 15.sp
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onLoadPreset,
                        shape = RoundedCornerShape(999.dp),
                        color = BrandEmerald.copy(alpha = 0.25f),
                        border = BorderStroke(1.dp, DarkPrimary.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = AppStrings.get("gs_load_preset_btn", language),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    if (locations.isNotEmpty() || companies.isNotEmpty()) {
                        Surface(
                            onClick = onClearAll,
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                        ) {
                            Text(
                                text = AppStrings.get("gs_clear_all_btn", language),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }

        // Locations Editor Card
        DropdownListEditorCard(
            title = AppStrings.get("gs_locations_title", language),
            icon = Icons.Default.LocationOn,
            accent = DarkPrimary,
            items = locations,
            suggestions = ProjectSetupConfig.DEFAULT_SUGGESTED_LOCATIONS,
            inputValue = newLocationInput,
            onInputChange = onNewLocationChange,
            inputHint = AppStrings.get("gs_locations_hint", language),
            addButtonLabel = AppStrings.get("gs_add_btn", language),
            quickAddLabel = AppStrings.get("gs_quick_add", language),
            onAddItem = onAddLocation,
            onRemoveItem = onRemoveLocation
        )

        // Companies Editor Card
        DropdownListEditorCard(
            title = AppStrings.get("gs_companies_title", language),
            icon = Icons.Default.Business,
            accent = SafetyTeal,
            items = companies,
            suggestions = ProjectSetupConfig.DEFAULT_SUGGESTED_COMPANIES,
            inputValue = newCompanyInput,
            onInputChange = onNewCompanyChange,
            inputHint = AppStrings.get("gs_companies_hint", language),
            addButtonLabel = AppStrings.get("gs_add_btn", language),
            quickAddLabel = AppStrings.get("gs_quick_add", language),
            onAddItem = onAddCompany,
            onRemoveItem = onRemoveCompany
        )

        Button(
            onClick = onNext,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("btn_gs_step2_next"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = BrandEmerald)
        ) {
            Text(
                text = AppStrings.get("gs_next_btn", language),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DropdownListEditorCard(
    title: String,
    icon: ImageVector,
    accent: Color,
    items: List<String>,
    suggestions: List<String>,
    inputValue: String,
    onInputChange: (String) -> Unit,
    inputHint: String,
    addButtonLabel: String,
    quickAddLabel: String,
    onAddItem: (String) -> Unit,
    onRemoveItem: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B).copy(alpha = 0.94f)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Text(
                    text = "$title (${items.size})",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SleekDarkTextBox(
                    value = inputValue,
                    onValueChange = onInputChange,
                    placeholder = inputHint,
                    leadingIcon = Icons.Default.AddCircleOutline,
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done,
                    onImeDone = { if (inputValue.isNotBlank()) onAddItem(inputValue) },
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { onAddItem(inputValue) },
                    enabled = inputValue.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(addButtonLabel, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            // Active Items Chips
            if (items.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items.forEach { item ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = accent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                            ) {
                                Text(
                                    text = item,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Remove",
                                    tint = Color.White.copy(alpha = 0.8f),
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .clickable { onRemoveItem(item) }
                                )
                            }
                        }
                    }
                }
            }

            // Quick-add suggestions not yet added
            val remainingSuggestions = suggestions.filter { s ->
                items.none { it.equals(s, ignoreCase = true) }
            }
            if (remainingSuggestions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = quickAddLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.55f)
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        remainingSuggestions.forEach { s ->
                            Surface(
                                onClick = { onAddItem(s) },
                                shape = RoundedCornerShape(999.dp),
                                color = Color.White.copy(alpha = 0.06f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                            ) {
                                Text(
                                    text = "+ $s",
                                    fontSize = 11.sp,
                                    color = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateStep3UsersAndSummary(
    language: AppLanguage,
    projectName: String,
    projectCode: String,
    selectedTier: BackendTier,
    locationsCount: Int,
    companies: List<String>,
    draftUsers: List<OnboardingUserDraft>,
    newUserName: String,
    onNewUserNameChange: (String) -> Unit,
    newUserEmail: String,
    onNewUserEmailChange: (String) -> Unit,
    newUserRole: String,
    onNewUserRoleChange: (String) -> Unit,
    newUserCompany: String,
    onNewUserCompanyChange: (String) -> Unit,
    onAddUser: () -> Unit,
    onRemoveUser: (OnboardingUserDraft) -> Unit,
    onLoadStarterUsers: () -> Unit,
    onClearUsers: () -> Unit,
    onFinish: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        StepHeaderBlock(
            title = AppStrings.get("gs_step_3_title", language),
            subtitle = AppStrings.get("gs_step_3_desc", language)
        )

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B).copy(alpha = 0.94f)),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PeopleAlt, contentDescription = null, tint = DarkPrimary, modifier = Modifier.size(18.dp))
                        Text(
                            text = "${AppStrings.get("gs_users_title", language)} (${draftUsers.size})",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            onClick = onLoadStarterUsers,
                            shape = RoundedCornerShape(999.dp),
                            color = BrandEmerald.copy(alpha = 0.25f),
                            border = BorderStroke(1.dp, DarkPrimary.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = AppStrings.get("gs_load_preset_btn", language),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        if (draftUsers.isNotEmpty()) {
                            Surface(
                                onClick = onClearUsers,
                                shape = RoundedCornerShape(999.dp),
                                color = Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                            ) {
                                Text(
                                    text = AppStrings.get("gs_clear_all_btn", language),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                SleekDarkTextBox(
                    value = newUserName,
                    onValueChange = onNewUserNameChange,
                    placeholder = AppStrings.get("gs_user_name_hint", language),
                    leadingIcon = Icons.Default.Person,
                    capitalization = KeyboardCapitalization.Words
                )

                SleekDarkTextBox(
                    value = newUserEmail,
                    onValueChange = onNewUserEmailChange,
                    placeholder = AppStrings.get("gs_user_email_hint", language),
                    leadingIcon = Icons.Default.Email,
                    keyboardType = KeyboardType.Email
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = AppStrings.get("gs_user_role_label", language),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.75f)
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ProjectSetupConfig.DEFAULT_ROLE_OPTIONS.forEach { role ->
                            val selected = newUserRole == role
                            Surface(
                                onClick = { onNewUserRoleChange(role) },
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) BrandEmerald else Color.White.copy(alpha = 0.06f),
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) DarkPrimary else Color.White.copy(alpha = 0.14f)
                                )
                            ) {
                                Text(
                                    text = role,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                if (companies.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = AppStrings.get("gs_user_company_label", language),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.75f)
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            companies.forEach { comp ->
                                val selected = newUserCompany.equals(comp, ignoreCase = true)
                                Surface(
                                    onClick = { onNewUserCompanyChange(comp) },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (selected) SafetyTeal else Color.White.copy(alpha = 0.06f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) SafetyTeal else Color.White.copy(alpha = 0.14f)
                                    )
                                ) {
                                    Text(
                                        text = comp,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onAddUser,
                    enabled = newUserName.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, DarkPrimary.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DarkPrimary),
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(AppStrings.get("gs_add_user_btn", language), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                if (draftUsers.isEmpty()) {
                    Text(
                        text = AppStrings.get("gs_users_empty", language),
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.6f),
                        lineHeight = 15.sp
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        draftUsers.forEach { user ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.06f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${user.name} • ${user.role}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Text(
                                            text = listOfNotNull(
                                                user.company.takeIf { it.isNotBlank() },
                                                user.email.takeIf { it.isNotBlank() }
                                            ).joinToString(" • "),
                                            fontSize = 10.sp,
                                            color = Color.White.copy(alpha = 0.68f)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRemoveUser(user) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            contentDescription = "Remove",
                                            tint = Color(0xFFFCA5A5),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Live Project Summary Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = BrandEmerald.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, DarkPrimary.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = AppStrings.get("gs_summary_title", language),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = DarkPrimary
                )
                Text(
                    text = "${projectName.trim()}  •  ${projectCode.trim().uppercase()}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White
                )
                Text(
                    text = "${AppStrings.get("gs_db_selected_label", language)}: ${tierDatabaseName(selectedTier, language)}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = DarkPrimary
                )
                Text(
                    text = "$locationsCount Lokasi  •  ${companies.size} Perusahaan  •  ${draftUsers.size} User",
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }
        }

        Button(
            onClick = onFinish,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("btn_gs_finish_create"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = BrandEmerald)
        ) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = AppStrings.get("gs_finish_create_btn", language),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
private fun JoinProjectContent(
    language: AppLanguage,
    projectCode: String,
    onProjectCodeChange: (String) -> Unit,
    selectedTier: BackendTier,
    onSelectTier: (BackendTier) -> Unit,
    gasUrl: String,
    onGasUrlChange: (String) -> Unit,
    cloudflareUrl: String,
    onCloudflareUrlChange: (String) -> Unit,
    clientId: String,
    onClientIdChange: (String) -> Unit,
    onDownloadCodeGs: () -> Unit,
    onOpenGasGuide: () -> Unit,
    onFinishJoin: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        StepHeaderBlock(
            title = AppStrings.get("gs_join_title", language),
            subtitle = AppStrings.get("gs_join_subtitle", language)
        )

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B).copy(alpha = 0.94f)),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SleekDarkInput(
                    label = AppStrings.get("gs_project_code_label", language),
                    value = projectCode,
                    onValueChange = onProjectCodeChange,
                    placeholder = AppStrings.get("gs_project_code_hint", language),
                    leadingIcon = Icons.Default.QrCode2,
                    monospace = true,
                    capitalization = KeyboardCapitalization.Characters
                )
            }
        }

        Text(
            text = AppStrings.get("gs_backend_tier_label", language),
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White.copy(alpha = 0.85f)
        )

        BackendTierSelectorCards(
            language = language,
            selectedTier = selectedTier,
            onSelectTier = onSelectTier,
            gasUrl = gasUrl,
            onGasUrlChange = onGasUrlChange,
            gasPlaceholder = AppStrings.get("gs_gas_url_required_hint", language),
            cloudflareUrl = cloudflareUrl,
            onCloudflareUrlChange = onCloudflareUrlChange,
            clientId = clientId,
            onClientIdChange = onClientIdChange,
            onDownloadCodeGs = onDownloadCodeGs,
            onOpenGasGuide = onOpenGasGuide
        )

        Button(
            onClick = onFinishJoin,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("btn_gs_finish_join"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SafetyTeal)
        ) {
            Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = AppStrings.get("gs_finish_join_btn", language),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
private fun StepHeaderBlock(
    title: String,
    subtitle: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Black,
            color = Color.White
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.72f),
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun SleekDarkInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    leadingIcon: ImageVector,
    monospace: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White.copy(alpha = 0.8f)
        )
        SleekDarkTextBox(
            value = value,
            onValueChange = onValueChange,
            placeholder = placeholder,
            leadingIcon = leadingIcon,
            monospace = monospace,
            keyboardType = keyboardType,
            capitalization = capitalization
        )
    }
}

@Composable
private fun SleekDarkTextBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    leadingIcon: ImageVector,
    modifier: Modifier = Modifier,
    monospace: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    imeAction: ImeAction = ImeAction.Next,
    onImeDone: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF0F172A),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = DarkPrimary,
                modifier = Modifier.size(18.dp)
            )
            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        fontSize = 13.sp,
                        color = Color.White.copy(alpha = 0.42f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default
                    ),
                    cursorBrush = SolidColor(DarkPrimary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = keyboardType,
                        capitalization = capitalization,
                        imeAction = imeAction
                    ),
                    keyboardActions = KeyboardActions(onDone = { onImeDone?.invoke() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

private fun tierShortLabel(tier: BackendTier, language: AppLanguage): String = when (tier) {
    BackendTier.STARTER_GAS -> AppStrings.get("gs_tier_starter_short", language)
    BackendTier.GROWTH_CLOUDFLARE -> AppStrings.get("gs_tier_growth_short", language)
    BackendTier.ENTERPRISE_FIREBASE -> AppStrings.get("gs_tier_enterprise_short", language)
}

private fun tierDatabaseName(tier: BackendTier, language: AppLanguage): String = when (tier) {
    BackendTier.STARTER_GAS -> AppStrings.get("gs_guide_starter_db", language)
    BackendTier.GROWTH_CLOUDFLARE -> AppStrings.get("gs_guide_growth_db", language)
    BackendTier.ENTERPRISE_FIREBASE -> AppStrings.get("gs_guide_enterprise_db", language)
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun GetStartedWelcomePreview() {
    MyApplicationTheme {
        GetStartedScreen(
            language = AppLanguage.ID,
            existingConfig = null,
            hasCompletedOnboardingBefore = false,
            onToggleLanguage = {},
            onCompleteCreateProject = { true },
            onCompleteJoinProject = { _, _, _, _ -> true },
            onSkipToLogin = {}
        )
    }
}
