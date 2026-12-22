package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.*
import com.example.security.SecurityNetworkClient
import com.example.ui.components.CameraXCaptureDialog
import com.example.ui.components.HseBrandBadge
import com.example.ui.components.SleekDropdownField
import com.example.ui.components.SleekFilterChipDropdown
import com.example.ui.components.SleekPickerOption
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun EObsScreen(
    language: AppLanguage,
    gatewayConfig: EObsGatewayConfig,
    eobsToken: String,
    eobsUser: EObsUser?,
    userList: List<EObsUser>,
    masterSettings: EObsMasterSettings,
    observations: List<EObsObservationEntity>,
    trackerStats: EObsTrackerStats,
    pendingCount: Int,
    hasMore: Boolean,
    isLoading: Boolean,
    isSubmitting: Boolean,
    isAiLoading: Boolean,
    authError: String?,
    onSaveGatewayConfig: (EObsGatewayConfig) -> Unit,
    onLogin: (username: String, code: String) -> Unit,
    onLogout: () -> Unit,
    onClearAuthError: () -> Unit,
    onRefreshFeed: () -> Unit,
    onLoadMoreFeed: () -> Unit,
    onRefreshTracker: () -> Unit,
    onFlushOutbox: () -> Unit,
    onRequestAiAssist: (description: String, contractor: String, location: String, onResult: (EObsAiAssistResult) -> Unit) -> Unit,
    onSubmitObservation: (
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
        entryFlag: String,
        incidentDate: String,
        lateEntryReason: String,
        onSuccess: () -> Unit
    ) -> Unit,
    onUpdateObservationAction: (
        entity: EObsObservationEntity,
        newStatus: String,
        notes: String,
        rating: Int,
        capturedEvidence: CapturedEvidenceResult?,
        onDone: () -> Unit
    ) -> Unit,
    onSendReminder: (observationId: String) -> Unit,
    showHeader: Boolean = true,
    showSubTabs: Boolean = true,
    externalSubTab: Int? = null,
    onExternalSubTabChange: ((Int) -> Unit)? = null,
    currentUserName: String = "",
    currentUserCompany: String = "",
    modifier: Modifier = Modifier
) {
    val isId = language == AppLanguage.ID
    var showGatewayDialog by remember { mutableStateOf(false) }
    var internalSubTab by remember { mutableIntStateOf(0) } // 0 = All Obs, 1 = + New Obs, 2 = Tracker
    val selectedSubTab = externalSubTab ?: internalSubTab
    val setSelectedSubTab: (Int) -> Unit = { idx ->
        internalSubTab = idx
        onExternalSubTabChange?.invoke(idx)
    }
    var selectedObsForDetail by remember { mutableStateOf<EObsObservationEntity?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (showHeader) {
            // Top Header with HSSE Tech Badge + Free Gateway Mode Pill
            Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        HseBrandBadge(containerSize = 40.dp, logoSize = 26.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = AppStrings.get("eobs_title", language),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (eobsUser != null)
                                    "${eobsUser.name} • ${eobsUser.company.ifBlank { eobsUser.jabatan.ifBlank { "HSSE Tech" } }}"
                                else
                                    AppStrings.get("eobs_subtitle", language),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Free Gateway Mode Pill (clickable anytime)
                        val isCf = gatewayConfig.mode == EObsGatewayMode.CLOUDFLARE_SAAS
                        Surface(
                            onClick = { showGatewayDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            color = (if (isCf) BrandEmerald else SafetyTeal).copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, (if (isCf) BrandEmerald else SafetyTeal).copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isCf) Icons.Default.Cloud else Icons.Default.Dns,
                                    contentDescription = null,
                                    tint = if (isCf) BrandEmerald else SafetyTeal,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (isCf) "Cloudflare" else "Own GAS",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCf) BrandEmerald else SafetyTeal,
                                    maxLines = 1
                                )
                            }
                        }

                        if (eobsUser != null) {
                            IconButton(
                                onClick = {
                                    if (selectedSubTab == 2) onRefreshTracker() else onRefreshFeed()
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = "Refresh",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = onLogout,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = AppStrings.get("eobs_logout_btn", language),
                                    tint = DangerRed,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // 3 Sub-Tabs when logged in (All Obs, + New Obs, Tracker)
                if (eobsUser != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val tabs = listOf(
                            0 to AppStrings.get("eobs_tab_feed", language),
                            1 to AppStrings.get("eobs_tab_new", language),
                            2 to AppStrings.get("eobs_tab_tracker", language)
                        )
                        tabs.forEach { (idx, label) ->
                            val selected = selectedSubTab == idx
                                Surface(
                                    onClick = {
                                        setSelectedSubTab(idx)
                                        if (idx == 2) onRefreshTracker()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) BrandEmerald else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!showHeader && showSubTabs && eobsUser != null) {
            // Compact sub-bar for Unified Feed (All Obs | Tracker | Gateway)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    0 to AppStrings.get("eobs_tab_feed", language),
                    2 to AppStrings.get("eobs_tab_tracker", language)
                ).forEach { (idx, label) ->
                    val selected = selectedSubTab == idx
                    FilterChip(
                        selected = selected,
                        onClick = {
                            setSelectedSubTab(idx)
                            if (idx == 2) onRefreshTracker()
                        },
                        label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BrandEmerald.copy(alpha = 0.16f),
                            selectedLabelColor = BrandEmerald
                        )
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                val isCf = gatewayConfig.mode == EObsGatewayMode.CLOUDFLARE_SAAS
                Surface(
                    onClick = { showGatewayDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    color = (if (isCf) BrandEmerald else SafetyTeal).copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, (if (isCf) BrandEmerald else SafetyTeal).copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isCf) Icons.Default.Cloud else Icons.Default.Dns,
                            contentDescription = null,
                            tint = if (isCf) BrandEmerald else SafetyTeal,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (isCf) "Cloudflare" else "Own GAS",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isCf) BrandEmerald else SafetyTeal
                        )
                    }
                }
            }
        }

        if (eobsUser == null) {
            EObsGatewayAndLoginView(
                language = language,
                gatewayConfig = gatewayConfig,
                isLoading = isLoading,
                authError = authError,
                onSaveGatewayConfig = onSaveGatewayConfig,
                onLogin = onLogin,
                onClearAuthError = onClearAuthError
            )
        } else {
            // Pending offline outbox banner
            if (pendingCount > 0) {
                Surface(
                    color = AmberGold.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isId) "$pendingCount observasi menunggu sinkronisasi" else "$pendingCount observations queued offline",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AmberGold,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onFlushOutbox) {
                            Text(AppStrings.get("feed_sync_now", language), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            when (selectedSubTab) {
                0 -> EObsFeedContent(
                    language = language,
                    gatewayConfig = gatewayConfig,
                    eobsToken = eobsToken,
                    observations = observations,
                    hasMore = hasMore,
                    isLoading = isLoading,
                    currentUserName = currentUserName.ifBlank { eobsUser.name },
                    currentUserCompany = currentUserCompany.ifBlank { eobsUser.company },
                    onRefresh = onRefreshFeed,
                    onLoadMore = onLoadMoreFeed,
                    onSelectObs = { selectedObsForDetail = it }
                )

                1 -> EObsNewObservationForm(
                    language = language,
                    masterSettings = masterSettings,
                    userList = userList,
                    isAiLoading = isAiLoading,
                    isSubmitting = isSubmitting,
                    isDemoMode = false,
                    onRequestAiAssist = onRequestAiAssist,
                    onSubmit = { contractor, location, desc, fType, hType, sev, action, due, assigned, captured, entryFlag, incidentDate, lateReason ->
                        onSubmitObservation(
                            contractor, location, desc, fType, hType, sev, action, due, assigned, captured, entryFlag, incidentDate, lateReason
                        ) {
                            setSelectedSubTab(0)
                        }
                    }
                )

                2 -> EObsTrackerContent(
                    language = language,
                    stats = trackerStats,
                    observations = observations,
                    gatewayConfig = gatewayConfig,
                    isLoading = isLoading,
                    onRefresh = onRefreshTracker,
                    onOpenGateway = { showGatewayDialog = true }
                )
            }
        }
    }

    if (showGatewayDialog) {
        EObsGatewayConfigDialog(
            language = language,
            currentConfig = gatewayConfig,
            onSave = {
                onSaveGatewayConfig(it)
                showGatewayDialog = false
            },
            onDismiss = { showGatewayDialog = false }
        )
    }

    selectedObsForDetail?.let { obs ->
        val latestObs = observations.find { it.observationId == obs.observationId } ?: obs
        EObsDetailDialog(
            language = language,
            gatewayConfig = gatewayConfig,
            eobsToken = eobsToken,
            observation = latestObs,
            currentUserName = currentUserName.ifBlank { eobsUser?.name.orEmpty() },
            isSubmitting = isSubmitting,
            onDismiss = { selectedObsForDetail = null },
            onUpdateAction = { newStatus, notes, rating, captured ->
                onUpdateObservationAction(latestObs, newStatus, notes, rating, captured) {
                    selectedObsForDetail = null
                }
            },
            onSendReminder = { onSendReminder(latestObs.observationId) }
        )
    }
}

@Composable
private fun EObsGatewayAndLoginView(
    language: AppLanguage,
    gatewayConfig: EObsGatewayConfig,
    isLoading: Boolean,
    authError: String?,
    onSaveGatewayConfig: (EObsGatewayConfig) -> Unit,
    onLogin: (String, String) -> Unit,
    onClearAuthError: () -> Unit
) {
    var mode by remember(gatewayConfig.mode) { mutableStateOf(gatewayConfig.mode) }
    var cfUrl by remember(gatewayConfig.cloudflareUrl) { mutableStateOf(gatewayConfig.cloudflareUrl) }
    var clientId by remember(gatewayConfig.clientId) { mutableStateOf(gatewayConfig.clientId) }
    var gasUrl by remember(gatewayConfig.ownGasUrl) { mutableStateOf(gatewayConfig.ownGasUrl) }
    var trackerGasUrl by remember(gatewayConfig.ownTrackerGasUrl) { mutableStateOf(gatewayConfig.ownTrackerGasUrl) }
    var groqKey by remember(gatewayConfig.groqApiKey) { mutableStateOf(gatewayConfig.groqApiKey) }

    var username by remember { mutableStateOf("") }
    var accessCode by remember { mutableStateOf("") }
    var codeVisible by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Gateway Switcher Card
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = AppStrings.get("eobs_gateway_title", language),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isCf = mode == EObsGatewayMode.CLOUDFLARE_SAAS
                    Surface(
                        onClick = { mode = EObsGatewayMode.CLOUDFLARE_SAAS },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isCf) BrandEmerald else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, if (isCf) BrandEmerald else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Default.Cloud,
                                contentDescription = null,
                                tint = if (isCf) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = AppStrings.get("eobs_gateway_cf", language),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isCf) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }

                    Surface(
                        onClick = { mode = EObsGatewayMode.OWN_GAS },
                        shape = RoundedCornerShape(12.dp),
                        color = if (!isCf) SafetyTeal else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, if (!isCf) SafetyTeal else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Default.Dns,
                                contentDescription = null,
                                tint = if (!isCf) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = AppStrings.get("eobs_gateway_gas", language),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (!isCf) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }

                Text(
                    text = if (mode == EObsGatewayMode.CLOUDFLARE_SAAS)
                        AppStrings.get("eobs_gateway_cf_desc", language)
                    else
                        AppStrings.get("eobs_gateway_gas_desc", language),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (mode == EObsGatewayMode.CLOUDFLARE_SAAS) {
                    OutlinedTextField(
                        value = cfUrl,
                        onValueChange = { cfUrl = it },
                        label = { Text(AppStrings.get("eobs_cf_url_label", language)) },
                        placeholder = { Text(EObsGatewayConfig.DEFAULT_CLOUDFLARE_URL) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = clientId,
                        onValueChange = { clientId = it },
                        label = { Text(AppStrings.get("eobs_client_id_label", language)) },
                        placeholder = { Text("e.g., demo, zakum, contractor-a") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = gasUrl,
                        onValueChange = { gasUrl = it },
                        label = { Text(AppStrings.get("eobs_gas_url_label", language)) },
                        placeholder = { Text("https://script.google.com/macros/s/.../exec") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = trackerGasUrl,
                        onValueChange = { trackerGasUrl = it },
                        label = { Text(AppStrings.get("eobs_tracker_gas_url_label", language)) },
                        placeholder = { Text("https://script.google.com/macros/s/.../exec") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = groqKey,
                        onValueChange = { groqKey = it },
                        label = { Text(AppStrings.get("eobs_groq_key_label", language)) },
                        placeholder = { Text("gsk_...") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedButton(
                    onClick = {
                        onSaveGatewayConfig(
                            EObsGatewayConfig(
                                mode = mode,
                                cloudflareUrl = cfUrl,
                                clientId = clientId,
                                ownGasUrl = gasUrl,
                                ownTrackerGasUrl = trackerGasUrl,
                                groqApiKey = groqKey
                            )
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(AppStrings.get("eobs_save_gateway_btn", language), fontWeight = FontWeight.Bold)
                }
            }
        }

        // Login Card
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, BrandEmerald.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = AppStrings.get("eobs_login_title", language),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold
                )

                if (!authError.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = DangerRed.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = DangerRed, modifier = Modifier.size(18.dp))
                            Text(authError, fontSize = 12.sp, color = DangerRed, modifier = Modifier.weight(1f))
                            IconButton(onClick = onClearAuthError, modifier = Modifier.size(20.dp)) {
                                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(AppStrings.get("eobs_username_label", language)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = accessCode,
                    onValueChange = { accessCode = it },
                    label = { Text(AppStrings.get("eobs_code_label", language)) },
                    visualTransformation = if (codeVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { codeVisible = !codeVisible }) {
                            Icon(if (codeVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff, contentDescription = null)
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        // Persist latest gateway edits automatically before signing in
                        onSaveGatewayConfig(
                            EObsGatewayConfig(
                                mode = mode,
                                cloudflareUrl = cfUrl,
                                clientId = clientId,
                                ownGasUrl = gasUrl,
                                ownTrackerGasUrl = trackerGasUrl,
                                groqApiKey = groqKey
                            )
                        )
                        onLogin(username, accessCode)
                    },
                    enabled = !isLoading && username.isNotBlank() && accessCode.isNotBlank() &&
                        ((mode == EObsGatewayMode.CLOUDFLARE_SAAS && clientId.isNotBlank()) ||
                            (mode == EObsGatewayMode.OWN_GAS && SecurityNetworkClient.isValidHttpsUrl(gasUrl))),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandEmerald),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                    } else {
                        Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = AppStrings.get("eobs_login_btn", language),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EObsFeedContent(
    language: AppLanguage,
    gatewayConfig: EObsGatewayConfig,
    eobsToken: String,
    observations: List<EObsObservationEntity>,
    hasMore: Boolean,
    isLoading: Boolean,
    currentUserName: String = "",
    currentUserCompany: String = "",
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onSelectObs: (EObsObservationEntity) -> Unit
) {
    val isId = language == AppLanguage.ID
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") } // ALL, OPEN, IN_PROGRESS, CLOSED
    var scopeFilter by remember { mutableStateOf("MY_RESPONSIBILITY") } // MY_RESPONSIBILITY, ALL, MY_COMPANY, MY_SUBMISSION
    var primaryTypeFilter by remember { mutableStateOf("ALL") } // ALL, NEARMISS, SA, SC, UA, UC
    var scopeDropdownExpanded by remember { mutableStateOf(false) }
    var primaryTypeExpanded by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    fun matchesTypeScope(obs: EObsObservationEntity, typeKey: String): Boolean = when (typeKey) {
        "ALL" -> true
        "NEARMISS" -> EObsTrackerStats.findingTypeShortCode(obs.typeOfFinding) == "NM"
        else -> EObsTrackerStats.findingTypeShortCode(obs.typeOfFinding) == typeKey
    }

    fun matchesActivityScope(obs: EObsObservationEntity, scopeKey: String): Boolean = when (scopeKey) {
        "MY_RESPONSIBILITY" -> if (currentUserName.isBlank()) true else
            EObsTrackerStats.isSamePerson(currentUserName, obs.reportedBy) ||
                EObsTrackerStats.isSamePerson(currentUserName, obs.assignedTo)
        "MY_COMPANY" -> if (currentUserCompany.isBlank()) true else
            EObsTrackerStats.isSameCompany(obs.generalContractor, currentUserCompany)
        "MY_SUBMISSION" -> if (currentUserName.isBlank()) true else
            EObsTrackerStats.isSamePerson(currentUserName, obs.reportedBy)
        else -> true
    }

    val myRespCount = remember(observations, currentUserName, primaryTypeFilter) {
        observations.count { matchesTypeScope(it, primaryTypeFilter) && matchesActivityScope(it, "MY_RESPONSIBILITY") }
    }
    val allCount = remember(observations, primaryTypeFilter) {
        observations.count { matchesTypeScope(it, primaryTypeFilter) }
    }
    val myCompanyCount = remember(observations, currentUserCompany, primaryTypeFilter) {
        observations.count { matchesTypeScope(it, primaryTypeFilter) && matchesActivityScope(it, "MY_COMPANY") }
    }
    val submissionCount = remember(observations, currentUserName, primaryTypeFilter) {
        observations.count { matchesTypeScope(it, primaryTypeFilter) && matchesActivityScope(it, "MY_SUBMISSION") }
    }

    val scopedObservations = remember(observations, scopeFilter, primaryTypeFilter, searchQuery, currentUserName, currentUserCompany) {
        val q = searchQuery.trim().lowercase()
        observations.filter { obs ->
            if (!matchesTypeScope(obs, primaryTypeFilter)) return@filter false
            if (!matchesActivityScope(obs, scopeFilter)) return@filter false
            q.isBlank() ||
                obs.observationId.lowercase().contains(q) ||
                obs.findingDescription.lowercase().contains(q) ||
                obs.generalContractor.lowercase().contains(q) ||
                obs.location.lowercase().contains(q) ||
                obs.typeOfHazard.lowercase().contains(q) ||
                obs.assignedTo.lowercase().contains(q) ||
                obs.reportedBy.lowercase().contains(q)
        }
    }

    val filtered = remember(scopedObservations, statusFilter) {
        scopedObservations.filter { obs ->
            when (statusFilter) {
                "OPEN" -> obs.status.equals("Open", true) || obs.status.isBlank()
                "IN_PROGRESS" -> obs.status.equals("In Progress", true)
                "CLOSED" -> obs.status.equals("Closed", true)
                else -> true
            }
        }
    }

    val openCount = remember(scopedObservations) {
        scopedObservations.count { it.status.equals("Open", true) || it.status.isBlank() }
    }
    val inProgressCount = remember(scopedObservations) {
        scopedObservations.count { it.status.equals("In Progress", true) }
    }
    val closedCount = remember(scopedObservations) {
        scopedObservations.count { it.status.equals("Closed", true) }
    }

    // 75% scroll prefetch trigger
    LaunchedEffect(listState, filtered.size, hasMore, isLoading) {
        snapshotFlow {
            val layout = listState.layoutInfo
            val total = layout.totalItemsCount
            val last = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && last >= (total * 0.75).toInt()
        }.collect { shouldPrefetch ->
            if (shouldPrefetch && hasMore && !isLoading) {
                onLoadMore()
            }
        }
    }

    val activeFiltersCount = (if (searchQuery.isNotBlank()) 1 else 0) +
        (if (statusFilter != "ALL") 1 else 0) +
        (if (primaryTypeFilter != "ALL") 1 else 0)

    val scopeTitle = when (scopeFilter) {
        "MY_RESPONSIBILITY" -> if (isId) "Tanggung Jawab Saya" else "My Responsibility"
        "MY_COMPANY" -> if (isId) "Perusahaan Saya" else "My Company"
        "MY_SUBMISSION" -> if (isId) "Laporan Saya" else "My Submission"
        else -> if (isId) "Semua Aktivitas" else "All Activity"
    }

    val primaryTypeLabel = when (primaryTypeFilter) {
        "NEARMISS" -> "Nearmiss (NM)"
        "SA" -> "Safe Action (SA)"
        "SC" -> "Safe Condition (SC)"
        "UA" -> "Unsafe Action (UA)"
        "UC" -> "Unsafe Condition (UC)"
        else -> if (isId) "Semua Tipe (e.Obs)" else "All e.Obs"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Row 1: Activity Scope Dropdown (Default: My Responsibility) + Count (Left), Refresh & Filter (Right)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Surface(
                    onClick = { scopeDropdownExpanded = true },
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Transparent
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp)
                    ) {
                        Text(
                            text = scopeTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = BrandEmerald.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "${filtered.size}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = BrandEmerald,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = scopeDropdownExpanded,
                    onDismissRequest = { scopeDropdownExpanded = false }
                ) {
                    val scopeOptions = listOf(
                        Triple("MY_RESPONSIBILITY", if (isId) "Tanggung Jawab Saya" else "My Responsibility", Pair(Icons.Default.VerifiedUser, myRespCount)),
                        Triple("ALL", if (isId) "Semua Aktivitas" else "All Activity", Pair(Icons.Default.Public, allCount)),
                        Triple("MY_COMPANY", if (isId) "Perusahaan Saya" else "My Company", Pair(Icons.Default.Business, myCompanyCount)),
                        Triple("MY_SUBMISSION", if (isId) "Laporan Saya" else "My Submission", Pair(Icons.AutoMirrored.Outlined.FactCheck, submissionCount))
                    )
                    scopeOptions.forEach { (key, label, iconCount) ->
                        DropdownMenuItem(
                            text = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = label,
                                        fontWeight = if (scopeFilter == key) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = "${iconCount.second}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = BrandEmerald
                                    )
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = iconCount.first,
                                    contentDescription = null,
                                    tint = if (scopeFilter == key) BrandEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                scopeFilter = key
                                scopeDropdownExpanded = false
                            }
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onRefresh,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                BadgedBox(
                    badge = {
                        if (activeFiltersCount > 0) {
                            Badge(containerColor = DangerRed, contentColor = Color.White) {
                                Text("$activeFiltersCount", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                ) {
                    Surface(
                        onClick = { showFilterSheet = true },
                        shape = CircleShape,
                        color = BrandEmerald,
                        shadowElevation = 3.dp,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Filter",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Row 2: Primary Scope Dropdown
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                Surface(
                    onClick = { primaryTypeExpanded = true },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (primaryTypeFilter != "ALL") BrandEmerald.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FilterList,
                            contentDescription = null,
                            tint = if (primaryTypeFilter != "ALL") BrandEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Scope: $primaryTypeLabel",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (primaryTypeFilter != "ALL") BrandEmerald else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = primaryTypeExpanded,
                    onDismissRequest = { primaryTypeExpanded = false }
                ) {
                    val typeOptions = listOf(
                        "ALL" to (if (isId) "Semua Tipe (e.Obs)" else "All e.Obs"),
                        "NEARMISS" to "Nearmiss (NM)",
                        "UA" to "Unsafe Action (UA)",
                        "UC" to "Unsafe Condition (UC)",
                        "SA" to "Safe Action (SA)",
                        "SC" to "Safe Condition (SC)"
                    )
                    typeOptions.forEach { (key, label) ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = label,
                                    fontWeight = if (primaryTypeFilter == key) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            },
                            onClick = {
                                primaryTypeFilter = key
                                primaryTypeExpanded = false
                            }
                        )
                    }
                }
            }

            if (searchQuery.isNotBlank()) {
                InputChip(
                    selected = true,
                    onClick = { searchQuery = "" },
                    label = { Text("\"$searchQuery\"", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) },
                    trailingIcon = { Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(13.dp)) }
                )
            }
        }

        // Row 3: Exactly 4 Clean Status Pills (All Record | Open | In Progress | Close)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val chips = listOf(
                Triple("ALL", "ALL RECORD (${scopedObservations.size})", null as Color?),
                Triple("OPEN", "OPEN ($openCount)", DangerRed),
                Triple("IN_PROGRESS", "IN PROGRESS ($inProgressCount)", AmberGold),
                Triple("CLOSED", "CLOSE ($closedCount)", BrandEmerald)
            )
            items(chips) { (key, label, dotColor) ->
                val selected = statusFilter == key
                Surface(
                    onClick = { statusFilter = if (statusFilter == key && key != "ALL") "ALL" else key },
                    shape = RoundedCornerShape(20.dp),
                    color = if (selected) DarkNavySurface else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (selected) DarkNavySurface else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (dotColor != null && !selected) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                        }
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty() && !isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(28.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = BrandEmerald.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, BrandEmerald.copy(alpha = 0.25f)),
                            modifier = Modifier.size(56.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.FactCheck,
                                    contentDescription = null,
                                    tint = BrandEmerald,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Text(
                            text = AppStrings.get("eobs_empty_feed_title", language),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = AppStrings.get("eobs_empty_feed_desc", language),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        FilledTonalButton(onClick = onRefresh) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(AppStrings.get("paging_retry_btn", language))
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(filtered, key = { "${it.tenantKey}_${it.observationId}" }) { item ->
                    EObsObservationCard(
                        gatewayConfig = gatewayConfig,
                        eobsToken = eobsToken,
                        obs = item,
                        onClick = { onSelectObs(item) }
                    )
                }

                if (isLoading) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = BrandEmerald, modifier = Modifier.size(24.dp))
                        }
                    }
                } else if (!hasMore && filtered.isNotEmpty()) {
                    item {
                        Text(
                            text = "• ${filtered.size} observations •",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        ModalBottomSheet(onDismissRequest = { showFilterSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = if (isId) "Cari & Filter Observasi e.Obs" else "Search & Filter e.Obs",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(AppStrings.get("feed_search_placeholder", language), fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = null)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            searchQuery = ""
                            statusFilter = "ALL"
                            scopeFilter = "ALL"
                            showFilterSheet = false
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(AppStrings.get("filter_reset_btn", language), fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { showFilterSheet = false },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandEmerald),
                        modifier = Modifier.weight(1.3f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(AppStrings.get("filter_apply_btn", language), fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
internal fun EObsObservationCard(
    gatewayConfig: EObsGatewayConfig,
    eobsToken: String,
    obs: EObsObservationEntity,
    showSourceBadge: Boolean = false,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val statusColor = when {
        obs.status.equals("Closed", true) -> BrandEmerald
        obs.status.equals("In Progress", true) -> AmberGold
        else -> DangerRed
    }
    val thumbUrl = remember(obs.localPhotoUri, obs.photoOfFindingUrl, gatewayConfig) {
        obs.localPhotoUri.ifBlank { EObsRepository.resolveImageUrl(gatewayConfig, obs.photoOfFindingUrl) }
    }
    val thumbModel = remember(thumbUrl, gatewayConfig, eobsToken) {
        buildEObsImageRequest(context, thumbUrl, gatewayConfig, eobsToken)
    }
    val findingBadge = remember(obs.typeOfFinding) {
        findingTypeBadgeInfo(obs.typeOfFinding)
    }
    val latestUpdate = remember(obs.correctiveAction, obs.status) {
        extractEObsLatestUpdate(obs.correctiveAction, obs.status)
    }
    val cleanReporter = remember(obs.reportedBy) {
        obs.reportedBy.substringBefore(" (").substringBefore(" - ").trim().ifBlank { "-" }
    }
    val cardDate = remember(obs.dateText, obs.timestampText, obs.observationId) {
        formatEObsCardDate(obs.dateText.ifBlank { obs.timestampText }, obs.observationId)
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            // Left Vertical Colored Accent Strip
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(statusColor)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Top Row: Source Badge (optional) + Category Pill + Flags on Left, Rating & Status on Right
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f).padding(end = 6.dp)
                    ) {
                        if (showSourceBadge) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = BrandEmerald.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, BrandEmerald.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = "e.Obs",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = BrandEmerald,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Text(
                                text = obs.typeOfHazard.ifBlank { obs.observationId },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (obs.entryFlag == "LATE_ENTRY") {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = AmberGold.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = "LATE",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black,
                                    color = AmberGold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (!obs.isSynced) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = AmberGold.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = "Queue",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AmberGold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (obs.rating > 0) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = AmberGold.copy(alpha = 0.15f),
                                border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = "★ ${obs.rating}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = AmberGold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (obs.status.equals("Closed", true)) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = "Closed",
                                tint = BrandEmerald,
                                modifier = Modifier.size(19.dp)
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = statusColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = obs.status,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = statusColor,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                // Body Row: Thumbnail on Left + Description & Location on Right
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    if (thumbUrl.isNotBlank()) {
                        AsyncImage(
                            model = thumbModel,
                            contentDescription = obs.observationId,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(66.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = obs.findingDescription.ifBlank { "-" },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = obs.location.ifBlank { "-" }.uppercase(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Highlighted Latest Update / Corrective Action Box (Parsed cleanly like HTML)
                if (latestUpdate.noteText.isNotBlank()) {
                    val boxColor = when {
                        obs.status.equals("Closed", true) -> BrandEmerald
                        obs.status.equals("In Progress", true) -> AmberGold
                        else -> SafetyTeal
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = boxColor.copy(alpha = 0.06f),
                        border = BorderStroke(1.dp, boxColor.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = latestUpdate.statusLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = boxColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = latestUpdate.noteText,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                // Footer Metadata Row: By • [UA/UC/SA/SC/NM] • Severity • To + Contractor • Date
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "By: $cleanReporter",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = findingBadge.color.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, findingBadge.color.copy(alpha = 0.35f)),
                            modifier = Modifier.padding(horizontal = 4.dp)
                        ) {
                            Text(
                                text = findingBadge.code,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = findingBadge.color,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (obs.findingSeverity.isNotBlank()) {
                            val sevBadgeColor = severityColor(obs.findingSeverity, obs.typeOfFinding)
                            val sevBadgeLabel = if (
                                EObsMasterSettings.isPositiveFindingType(obs.typeOfFinding) ||
                                obs.findingSeverity.contains("positive", ignoreCase = true)
                            ) {
                                "Safe"
                            } else {
                                obs.findingSeverity
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = sevBadgeColor.copy(alpha = 0.16f),
                                modifier = Modifier.padding(end = 4.dp)
                            ) {
                                Text(
                                    text = sevBadgeLabel,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (obs.findingSeverity.equals("Minor", true)) Color(0xFFB45309) else sevBadgeColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (obs.assignedTo.isNotBlank()) {
                            val cleanAssignee = obs.assignedTo.substringBefore(" (").substringBefore(" - ").trim()
                            Text(
                                text = "To: $cleanAssignee",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = BrandEmerald,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 115.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = obs.generalContractor.ifBlank { "-" },
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = cardDate,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EObsNewObservationForm(
    language: AppLanguage,
    masterSettings: EObsMasterSettings,
    userList: List<EObsUser>,
    isAiLoading: Boolean,
    isSubmitting: Boolean,
    isDemoMode: Boolean = false,
    onRequestAiAssist: (description: String, contractor: String, location: String, onResult: (EObsAiAssistResult) -> Unit) -> Unit,
    onSubmit: (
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
        entryFlag: String,
        incidentDate: String,
        lateEntryReason: String
    ) -> Unit
) {
    val isId = language == AppLanguage.ID

    var capturedEvidence by remember { mutableStateOf<CapturedEvidenceResult?>(null) }
    var showCameraDialog by remember { mutableStateOf(false) }
    var isLateEntry by remember { mutableStateOf(false) }
    var incidentDate by remember { mutableStateOf("") }
    var lateEntryReason by remember { mutableStateOf("") }

    val availableFindingTypes = remember(masterSettings.findingTypes) {
        EObsMasterSettings.normalizeFindingTypes(masterSettings.findingTypes)
    }
    val availableSeverities = remember(masterSettings.severities) {
        EObsMasterSettings.normalizeNegativeSeverities(masterSettings.severities)
    }

    var contractor by remember { mutableStateOf("") }
    var location by remember(masterSettings.locations) {
        mutableStateOf(masterSettings.locations.firstOrNull().orEmpty())
    }
    val lockedCapturedAtDisplay = remember(capturedEvidence) {
        val ts = capturedEvidence?.capturedAt ?: System.currentTimeMillis()
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(ts))
    }
    var description by remember { mutableStateOf("") }
    var findingType by remember(availableFindingTypes) {
        mutableStateOf(availableFindingTypes.firstOrNull() ?: "Unsafe Action")
    }
    var hazardType by remember(masterSettings.hazardTypes) {
        mutableStateOf(masterSettings.hazardTypes.firstOrNull().orEmpty())
    }
    var severity by remember { mutableStateOf("") }
    var correctiveAction by remember { mutableStateOf("") }
    var dueDate by remember {
        val threeDaysLater = Date(System.currentTimeMillis() + 3L * 86_400_000L)
        mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(threeDaysLater))
    }
    var assignedTo by remember { mutableStateOf("") }
    var showAllUsersFallback by remember { mutableStateOf(false) }

    val isPositiveFinding = EObsMasterSettings.isPositiveFindingType(findingType)
    val isSeverityValid = isPositiveFinding || availableSeverities.any { it.equals(severity, ignoreCase = true) }

    val handleContractorChange: (String) -> Unit = { nextContractor ->
        if (!contractor.equals(nextContractor, ignoreCase = true)) {
            assignedTo = ""
        }
        contractor = nextContractor
        showAllUsersFallback = false
    }

    val handleFindingTypeChange: (String, String?) -> Unit = { chosen, suggestedSeverity ->
        findingType = chosen
        if (EObsMasterSettings.isPositiveFindingType(chosen)) {
            severity = "Positive"
        } else if (!suggestedSeverity.isNullOrBlank()) {
            severity = availableSeverities.firstOrNull { it.equals(suggestedSeverity, ignoreCase = true) }.orEmpty()
        } else if (severity.equals("Positive", ignoreCase = true)) {
            severity = ""
        }
    }

    // Strictly filter Assign To by selected Contractor using EObsTrackerStats.isSameCompany
    val filteredUsers = remember(userList, contractor, showAllUsersFallback) {
        when {
            contractor.isBlank() -> emptyList()
            showAllUsersFallback -> userList
            else -> userList.filter { EObsTrackerStats.isSameCompany(it.company, contractor) }
        }
    }

    LaunchedEffect(filteredUsers) {
        if (assignedTo.isNotBlank() && filteredUsers.none { it.name == assignedTo }) {
            assignedTo = ""
        }
    }

    if (showCameraDialog) {
        CameraXCaptureDialog(
            recordId = "EOBS-NEW",
            statusLabel = "OPEN",
            entryFlag = if (isLateEntry) "LATE_ENTRY" else "ON_TIME",
            onDismiss = { showCameraDialog = false },
            onCaptured = { res ->
                capturedEvidence = res
                showCameraDialog = false
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ============================================================
        // CARD 1: OBSERVATION INFO (Contractor -> Location -> Date -> Detail + AI -> Finding -> Hazard)
        // ============================================================
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.FactCheck,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "OBSERVATION INFO",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = BrandEmerald.copy(alpha = 0.12f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Storage,
                                contentDescription = null,
                                tint = BrandEmerald,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = "Sheet Synced",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = BrandEmerald,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // 1. Contractor
                val contractorOptions = remember(masterSettings.contractors) {
                    masterSettings.contractors.map { SleekPickerOption(value = it, label = it) }
                }
                SleekDropdownField(
                    label = if (isId) "1. Kontraktor / Perusahaan *" else "1. Contractor *",
                    value = contractor,
                    options = contractorOptions,
                    onValueChange = handleContractorChange,
                    placeholder = if (isId) "Pilih kontraktor terlebih dahulu" else "Select contractor first",
                    leadingIcon = Icons.Default.Business,
                    accentColor = BrandEmerald,
                    allowCustomInput = true,
                    customInputLabel = if (isId) "Ketik perusahaan lain" else "Enter custom company",
                    searchPlaceholder = if (isId) "Cari kontraktor..." else "Search contractor..."
                )

                // 2. Location
                val locationOptions = remember(masterSettings.locations) {
                    masterSettings.locations.map { SleekPickerOption(value = it, label = it) }
                }
                SleekDropdownField(
                    label = if (isId) "2. Lokasi Area Kerja *" else "2. Work Location *",
                    value = location,
                    options = locationOptions,
                    onValueChange = { location = it },
                    placeholder = if (isId) "Pilih lokasi observasi" else "Select work location",
                    leadingIcon = Icons.Default.LocationOn,
                    accentColor = SafetyTeal,
                    allowCustomInput = true,
                    customInputLabel = if (isId) "Ketik lokasi lain" else "Enter custom location",
                    searchPlaceholder = if (isId) "Cari lokasi..." else "Search location..."
                )

                // 3. Date & Time (Auto: Current vs Late Entry)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isLateEntry) AmberGold.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(1.dp, if (isLateEntry) AmberGold.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (isId) "3. Tanggal & Waktu *" else "3. Date & Time *",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (isLateEntry) AmberGold.copy(alpha = 0.18f) else BrandEmerald.copy(alpha = 0.14f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isLateEntry) AmberGold.copy(alpha = 0.45f) else BrandEmerald.copy(alpha = 0.35f)
                                        )
                                    ) {
                                        Text(
                                            text = if (isLateEntry) "Late Entry" else "Auto: Current",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isLateEntry) AmberGold else BrandEmerald,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = if (isId)
                                        "Jam perangkat terkunci real-time (anti-backdate)."
                                    else
                                        "Device timestamp stays locked to real-time clock.",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = isLateEntry,
                                onCheckedChange = { isLateEntry = it }
                            )
                        }
                        OutlinedTextField(
                            value = lockedCapturedAtDisplay,
                            onValueChange = {},
                            readOnly = true,
                            enabled = false,
                            leadingIcon = { Icon(Icons.Default.LockClock, contentDescription = null) },
                            label = { Text(AppStrings.get("captured_at_locked", language)) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (isLateEntry) {
                            OutlinedTextField(
                                value = incidentDate,
                                onValueChange = { incidentDate = it },
                                label = { Text(AppStrings.get("late_entry_incident_date", language)) },
                                placeholder = { Text("YYYY-MM-DD HH:mm") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = lateEntryReason,
                                onValueChange = { lateEntryReason = it },
                                label = { Text(AppStrings.get("late_entry_reason", language)) },
                                minLines = 2,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // 4. Observation Detail (max 500 chars) + inline AI HSE Assist pill + counter
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isId) "4. Uraian Observasi *" else "4. Observation Detail *",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val canAi = !isAiLoading && description.trim().length >= 4
                            Surface(
                                onClick = {
                                    if (canAi) {
                                        onRequestAiAssist(description, contractor, location) { res ->
                                            description = res.refinedDescription.take(500)
                                            val nextType = res.findingType.ifBlank { findingType }
                                            handleFindingTypeChange(nextType, res.severity)
                                            if (res.hazardType.isNotBlank()) hazardType = res.hazardType
                                            if (res.recommendationAction.isNotBlank()) {
                                                correctiveAction = res.recommendationAction.take(400)
                                            }
                                        }
                                    }
                                },
                                enabled = canAi,
                                shape = RoundedCornerShape(999.dp),
                                color = Color.Transparent,
                                shadowElevation = if (canAi) 2.dp else 0.dp
                            ) {
                                Box(
                                    modifier = Modifier
                                        .background(
                                            brush = Brush.horizontalGradient(
                                                colors = if (canAi) listOf(BrandEmerald, SafetyTeal)
                                                else listOf(
                                                    MaterialTheme.colorScheme.surfaceVariant,
                                                    MaterialTheme.colorScheme.surfaceVariant
                                                )
                                            ),
                                            shape = RoundedCornerShape(999.dp)
                                        )
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (isAiLoading) {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = AppStrings.get("eobs_ai_assisting", language),
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        } else {
                                            Icon(
                                                Icons.Default.AutoAwesome,
                                                contentDescription = null,
                                                tint = if (canAi) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = AppStrings.get("eobs_ai_assist_btn", language),
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (canAi) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                            Text(
                                text = "${description.length} / 500",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                color = if (description.length >= 450) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it.take(500) },
                        placeholder = {
                            Text(
                                if (isId) "Jelaskan temuan / tindakan keselamatan secara detail (maks. 500 karakter)..."
                                else "Describe the unsafe act/condition or positive observation in detail..."
                            )
                        },
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = if (isId)
                            "Tip: Tulis temuan di atas lalu klik AI HSE Assist untuk isi otomatis Finding, Hazard, Severity & Action."
                        else
                            "Tip: Write observation above then tap AI HSE Assist to auto-fill Finding, Hazard, Severity & Action.",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 14.sp
                    )
                }

                // 5. Type of Finding
                val findingTypeOptions = remember(availableFindingTypes, isId) {
                    availableFindingTypes.map { ft ->
                        val isPos = EObsMasterSettings.isPositiveFindingType(ft)
                        SleekPickerOption(
                            value = ft,
                            label = ft,
                            subtitle = if (isPos) {
                                if (isId) "Auto: Closed • Otomatis tercatat aman" else "Auto: Closed • Automatically recorded safe"
                            } else {
                                if (isId) "Auto: Open • Wajib pilih Minor / Major / Serious" else "Auto: Open • Requires Minor / Major / Serious"
                            },
                            badge = if (isPos) "Auto: Closed" else "Auto: Open",
                            badgeColor = if (isPos) BrandEmerald else CriticalOrange
                        )
                    }
                }
                SleekDropdownField(
                    label = if (isId) "5. Tipe Temuan *" else "5. Type of Finding *",
                    value = findingType,
                    options = findingTypeOptions,
                    onValueChange = { chosen -> handleFindingTypeChange(chosen, null) },
                    placeholder = if (isId) "Pilih tipe temuan" else "Select finding type",
                    leadingIcon = Icons.Default.Category,
                    accentColor = if (isPositiveFinding) BrandEmerald else CriticalOrange,
                    searchable = false
                )

                // 6. Type of Hazard
                val hazardTypeOptions = remember(masterSettings.hazardTypes) {
                    masterSettings.hazardTypes.map { SleekPickerOption(value = it, label = it) }
                }
                SleekDropdownField(
                    label = if (isId) "6. Kategori Bahaya *" else "6. Type of Hazard *",
                    value = hazardType,
                    options = hazardTypeOptions,
                    onValueChange = { hazardType = it },
                    placeholder = if (isId) "Pilih kategori bahaya" else "Select hazard category",
                    leadingIcon = Icons.Default.WarningAmber,
                    accentColor = AmberGold,
                    allowCustomInput = true,
                    customInputLabel = if (isId) "Ketik kategori bahaya lain" else "Enter custom hazard category",
                    searchPlaceholder = if (isId) "Cari kategori bahaya..." else "Search hazard category..."
                )
            }
        }

        // ============================================================
        // CARD 2: ASSIGNMENT & ACTION (Assign To -> Severity -> Action -> Due Date + System Status)
        // ============================================================
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PersonPin,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isId) "ASSIGNMENT & ACTION" else "ASSIGNMENT & ACTION",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Assign To (strictly filtered by selected Contractor; disabled until Contractor selected)
                val picPickerOptions = remember(filteredUsers) {
                    filteredUsers.map { u ->
                        SleekPickerOption(
                            value = u.name,
                            label = u.name,
                            subtitle = listOfNotNull(
                                u.jabatan.takeIf { it.isNotBlank() },
                                u.company.takeIf { it.isNotBlank() }
                            ).joinToString(" • "),
                            badge = if (u.isAdmin) "ADMIN" else ""
                        )
                    }
                }
                SleekDropdownField(
                    label = if (isId) "Tugaskan Ke (PIC Kontraktor)" else "Assign To *",
                    value = assignedTo,
                    options = picPickerOptions,
                    onValueChange = { assignedTo = it },
                    placeholder = when {
                        contractor.isBlank() ->
                            if (isId) "Pilih Kontraktor terlebih dahulu..." else "Select Contractor first..."
                        else ->
                            if (isId) "Pilih PIC sesuai perusahaan" else "Select PIC matched to company"
                    },
                    leadingIcon = Icons.Default.PersonPin,
                    accentColor = BrandEmerald,
                    allowCustomInput = contractor.isNotBlank(),
                    customInputLabel = if (isId) "Ketik nama PIC manual" else "Enter PIC name manually",
                    searchPlaceholder = if (isId) "Cari nama atau jabatan PIC..." else "Search PIC name or role...",
                    emptyMessage = if (isId) "Tidak ada personil untuk kontraktor $contractor." else "No personnel matched $contractor.",
                    emptyActionLabel = if (contractor.isNotBlank() && userList.isNotEmpty() && !showAllUsersFallback) {
                        if (isId) "Tampilkan Semua Personil" else "Show All Personnel"
                    } else null,
                    onEmptyAction = { showAllUsersFallback = true },
                    enabled = contractor.isNotBlank()
                )

                // Smart Severity Scale
                if (isPositiveFinding) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = BrandEmerald.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, BrandEmerald.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = BrandEmerald,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isId) "Positive Observation • Auto: Closed" else "Positive Observation • Auto: Closed",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = BrandEmerald
                                )
                                Text(
                                    text = if (isId)
                                        "Tidak perlu memilih severity • Otomatis tercatat aman."
                                    else
                                        "No severity selection needed • Automatically recorded safe.",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isId) "Tingkat Keparahan (Wajib Pilih) *" else "Severity *",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            if (!isSeverityValid) {
                                Text(
                                    text = if (isId) "Pilih 1 opsi" else "Required",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DangerRed
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            availableSeverities.forEach { sev ->
                                val isSelected = severity.equals(sev, true)
                                val sevColor = severityColor(sev, findingType)
                                val isMinor = sev.equals("Minor", ignoreCase = true)
                                val selectedTextColor = if (isMinor) Color(0xFF1E293B) else Color.White
                                val unselectedTextColor = if (isMinor) Color(0xFFB45309) else sevColor
                                Surface(
                                    onClick = { severity = sev },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) sevColor else sevColor.copy(alpha = 0.12f),
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = sevColor.copy(alpha = if (isSelected) 1f else 0.55f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 50.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = sev,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isSelected) selectedTextColor else unselectedTextColor,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Recommendation Action (max 400 chars with top-right counter matching HTML)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isId) "Rekomendasi Tindakan" else "Recommendation Action",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${correctiveAction.length} / 400",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = if (correctiveAction.length >= 360) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedTextField(
                        value = correctiveAction,
                        onValueChange = { correctiveAction = it.take(400) },
                        placeholder = {
                            Text(
                                if (isId) "Tulis rekomendasi perbaikan atau pencegahan..."
                                else "Write the recommended corrective or preventive action clearly..."
                            )
                        },
                        minLines = 3,
                        maxLines = 5,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // 2-Column Row: Due Date + System Status Badge (exact HTML parity!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    OutlinedTextField(
                        value = dueDate,
                        onValueChange = { dueDate = it },
                        label = { Text(if (isId) "Batas Waktu" else "Due Date") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (isId) "Status Sistem" else "System Status",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val autoStatusColor = if (isPositiveFinding) BrandEmerald else DangerRed
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = autoStatusColor.copy(alpha = 0.09f),
                            border = BorderStroke(1.dp, autoStatusColor.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(autoStatusColor)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isPositiveFinding) "Auto: Closed" else "Auto: Open",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = autoStatusColor,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // ============================================================
        // CARD 3: EVIDENCE PHOTO (Dashed Dropzone Look + Live CameraX Vault ONLY)
        // ============================================================
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = AppStrings.get("photo_evidence_title", language).uppercase(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.6.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = BrandEmerald.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "LIVE CAMERA",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            color = BrandEmerald,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                val dashOutlineColor = if (capturedEvidence != null) BrandEmerald else MaterialTheme.colorScheme.outline
                Surface(
                    onClick = { showCameraDialog = true },
                    shape = RoundedCornerShape(16.dp),
                    color = if (capturedEvidence != null) BrandEmerald.copy(alpha = 0.05f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            drawRoundRect(
                                color = dashOutlineColor.copy(alpha = 0.65f),
                                style = Stroke(
                                    width = 2.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f), 0f)
                                ),
                                cornerRadius = CornerRadius(16.dp.toPx())
                            )
                        }
                ) {
                    if (capturedEvidence == null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp, horizontal = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = BrandEmerald.copy(alpha = 0.12f),
                                modifier = Modifier.size(54.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.CameraAlt,
                                        contentDescription = null,
                                        tint = BrandEmerald,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            Text(
                                text = AppStrings.get("camera_vault_btn", language),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = AppStrings.get("camera_vault_only_note", language),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AsyncImage(
                                model = capturedEvidence!!.file,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(185.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = null,
                                        tint = BrandEmerald,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isId)
                                            "Terverifikasi • ${(capturedEvidence!!.file.length() / 1024L).coerceAtLeast(1L)} KB"
                                        else
                                            "Verified • ${(capturedEvidence!!.file.length() / 1024L).coerceAtLeast(1L)} KB",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = BrandEmerald
                                    )
                                }
                                Text(
                                    text = if (isId) "Ambil Ulang" else "Retake",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandEmerald
                                )
                            }
                        }
                    }
                }
            }
        }

        // Submit CTA Button
        Button(
            onClick = {
                onSubmit(
                    contractor,
                    location,
                    description,
                    findingType,
                    hazardType,
                    if (isPositiveFinding) "Positive" else severity,
                    correctiveAction,
                    dueDate,
                    assignedTo,
                    capturedEvidence,
                    if (isLateEntry) "LATE_ENTRY" else "ON_TIME",
                    incidentDate,
                    lateEntryReason
                )
            },
            enabled = !isSubmitting &&
                (isDemoMode || capturedEvidence != null) &&
                contractor.isNotBlank() &&
                location.isNotBlank() &&
                description.isNotBlank() &&
                isSeverityValid &&
                (!isLateEntry || (incidentDate.isNotBlank() && lateEntryReason.isNotBlank())),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = BrandEmerald),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
        ) {
            if (isSubmitting) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
            } else {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = AppStrings.get("eobs_submit_btn", language).uppercase(),
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp,
                fontSize = 14.sp
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
internal fun EObsTrackerContent(
    language: AppLanguage,
    stats: EObsTrackerStats,
    observations: List<EObsObservationEntity> = emptyList(),
    gatewayConfig: EObsGatewayConfig = EObsGatewayConfig(),
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onOpenGateway: () -> Unit = {}
) {
    val isId = language == AppLanguage.ID
    var statusFilter by remember { mutableStateOf("ALL") }
    var selectedContractor by remember { mutableStateOf("ALL") }
    var selectedLocation by remember { mutableStateOf("ALL") }

    val contractors = remember(observations) {
        listOf("ALL") + observations.map { it.generalContractor.trim() }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val locations = remember(observations) {
        listOf("ALL") + observations.map { it.location.trim() }.filter { it.isNotBlank() }.distinct().sorted()
    }

    val hasLocalFilter = statusFilter != "ALL" || selectedContractor != "ALL" || selectedLocation != "ALL"
    val filteredObs = remember(observations, statusFilter, selectedContractor, selectedLocation) {
        observations.filter { obs ->
            val matchStatus = when (statusFilter) {
                "OPEN" -> obs.status.equals("Open", true)
                "IN_PROGRESS" -> obs.status.equals("In Progress", true)
                "CLOSED" -> obs.status.equals("Closed", true)
                else -> true
            }
            val matchContractor = selectedContractor == "ALL" || obs.generalContractor.equals(selectedContractor, true)
            val matchLocation = selectedLocation == "ALL" || obs.location.equals(selectedLocation, true)
            matchStatus && matchContractor && matchLocation
        }
    }

    val effectiveStats = remember(stats, observations, filteredObs, hasLocalFilter) {
        if (!hasLocalFilter && stats.totalRecords > 0) {
            stats
        } else {
            val pos = filteredObs.count { EObsMasterSettings.isPositiveFindingType(it.typeOfFinding) }
            val neg = filteredObs.size - pos
            val open = filteredObs.count { it.status.equals("Open", true) }
            val prog = filteredObs.count { it.status.equals("In Progress", true) }
            val closed = filteredObs.count { it.status.equals("Closed", true) }
            val closeRate = if (filteredObs.isNotEmpty()) (closed * 100) / filteredObs.size else 0
            val openRate = if (filteredObs.isNotEmpty()) ((open + prog) * 100) / filteredObs.size else 0
            EObsTrackerStats(
                totalRecords = filteredObs.size,
                positiveCount = pos,
                totalNegative = neg,
                openCount = open,
                inProgressCount = prog,
                closedCount = closed,
                overdueCount = stats.overdueCount,
                closeOutRate = closeRate,
                openRate = openRate,
                byContractor = filteredObs.groupingBy { it.generalContractor.ifBlank { "-" } }.eachCount(),
                byLocation = filteredObs.groupingBy { it.location.ifBlank { "-" } }.eachCount()
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Clean Tracker Header + Gateway Pill + Refresh
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isId) "Tracker Observasi" else "Observation Tracker",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = if (isId) "Ringkasan & filter penutupan e.Obs" else "e.Obs close-out summary & filters",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val isCf = gatewayConfig.mode == EObsGatewayMode.CLOUDFLARE_SAAS
                Surface(
                    onClick = onOpenGateway,
                    shape = RoundedCornerShape(10.dp),
                    color = (if (isCf) BrandEmerald else SafetyTeal).copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, (if (isCf) BrandEmerald else SafetyTeal).copy(alpha = 0.35f))
                ) {
                    Text(
                        text = if (isCf) "Cloudflare" else "Own GAS",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isCf) BrandEmerald else SafetyTeal,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
                Surface(
                    onClick = onRefresh,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Direct Filter Buttons (Status + Contractor + Location)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "ALL" to (if (isId) "Semua Status" else "All Status"),
                "OPEN" to "Open",
                "IN_PROGRESS" to "In Progress",
                "CLOSED" to "Closed"
            ).forEach { (key, label) ->
                val active = statusFilter == key
                Surface(
                    onClick = { statusFilter = key },
                    shape = RoundedCornerShape(20.dp),
                    color = if (active) DarkNavySurface else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (active) DarkNavySurface else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                ) {
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }

            SleekFilterChipDropdown(
                label = if (isId) "Kontraktor" else "Contractor",
                selectedValue = selectedContractor,
                allValue = "ALL",
                allDisplayLabel = if (isId) "Semua Kontraktor" else "All Contractors",
                options = contractors,
                onSelect = { selectedContractor = it },
                accentColor = BrandEmerald,
                leadingIcon = Icons.Default.Business,
                searchPlaceholder = if (isId) "Cari kontraktor..." else "Search contractor..."
            )

            SleekFilterChipDropdown(
                label = if (isId) "Lokasi" else "Location",
                selectedValue = selectedLocation,
                allValue = "ALL",
                allDisplayLabel = if (isId) "Semua Lokasi" else "All Locations",
                options = locations,
                onSelect = { selectedLocation = it },
                accentColor = SafetyTeal,
                leadingIcon = Icons.Default.LocationOn,
                searchPlaceholder = if (isId) "Cari lokasi..." else "Search location..."
            )
        }

        if (isLoading) {
            LinearProgressIndicator(
                color = BrandEmerald,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // KPI Grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TrackerStatTile("Total", "${effectiveStats.totalRecords}", BrandEmerald, Modifier.weight(1f))
            TrackerStatTile("Positive", "${effectiveStats.positiveCount}", SafetyTeal, Modifier.weight(1f))
            TrackerStatTile("Open", "${effectiveStats.openCount}", DangerRed, Modifier.weight(1f))
            TrackerStatTile("Closed", "${effectiveStats.closedCount}", BrandEmerald, Modifier.weight(1f))
        }

        // Close-Out vs Open Rate + Sign-Off Status Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${AppStrings.get("eobs_closeout_rate", language)} vs ${AppStrings.get("eobs_open_rate", language)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${effectiveStats.closeOutRate}% / ${effectiveStats.openRate}%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = BrandEmerald
                    )
                }

                LinearProgressIndicator(
                    progress = { (effectiveStats.closeOutRate / 100f).coerceIn(0f, 1f) },
                    color = BrandEmerald,
                    trackColor = if (effectiveStats.totalNegative > 0) DangerRed.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(6.dp))
                )

                Text(
                    text = if (isId)
                        "Temuan Negatif: ${effectiveStats.totalNegative} • Overdue: ${effectiveStats.overdueCount} • In Progress: ${effectiveStats.inProgressCount}"
                    else
                        "Negative Findings: ${effectiveStats.totalNegative} • Overdue: ${effectiveStats.overdueCount} • In Progress: ${effectiveStats.inProgressCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Top Contractors Breakdown
        if (effectiveStats.byContractor.isNotEmpty()) {
            TrackerBreakdownCard(
                title = if (isId) "Distribusi per Kontraktor" else "Breakdown by Contractor",
                data = effectiveStats.byContractor,
                total = effectiveStats.totalRecords.coerceAtLeast(1),
                barColor = BrandEmerald
            )
        }

        // Top Locations Breakdown
        if (effectiveStats.byLocation.isNotEmpty()) {
            TrackerBreakdownCard(
                title = if (isId) "Top Lokasi Observasi" else "Top Observation Locations",
                data = effectiveStats.byLocation,
                total = effectiveStats.totalRecords.coerceAtLeast(1),
                barColor = SafetyTeal
            )
        }
    }
}

@Composable
private fun TrackerStatTile(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.09f)),
        border = BorderStroke(1.dp, color.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                color = color
            )
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TrackerBreakdownCard(
    title: String,
    data: Map<String, Int>,
    total: Int,
    barColor: Color
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            data.entries.take(6).forEach { (name, count) ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = name,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$count",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = barColor
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (count.toFloat() / total.toFloat()).coerceIn(0.05f, 1f) },
                        color = barColor,
                        trackColor = barColor.copy(alpha = 0.14f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }
        }
    }
}

@Composable
private fun EObsGatewayConfigDialog(
    language: AppLanguage,
    currentConfig: EObsGatewayConfig,
    onSave: (EObsGatewayConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var mode by remember { mutableStateOf(currentConfig.mode) }
    var cfUrl by remember { mutableStateOf(currentConfig.cloudflareUrl) }
    var clientId by remember { mutableStateOf(currentConfig.clientId) }
    var gasUrl by remember { mutableStateOf(currentConfig.ownGasUrl) }
    var trackerUrl by remember { mutableStateOf(currentConfig.ownTrackerGasUrl) }
    var groqKey by remember { mutableStateOf(currentConfig.groqApiKey) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(AppStrings.get("eobs_gateway_title", language), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == EObsGatewayMode.CLOUDFLARE_SAAS,
                        onClick = { mode = EObsGatewayMode.CLOUDFLARE_SAAS },
                        label = { Text(AppStrings.get("eobs_gateway_cf", language)) }
                    )
                    FilterChip(
                        selected = mode == EObsGatewayMode.OWN_GAS,
                        onClick = { mode = EObsGatewayMode.OWN_GAS },
                        label = { Text(AppStrings.get("eobs_gateway_gas", language)) }
                    )
                }
                if (mode == EObsGatewayMode.CLOUDFLARE_SAAS) {
                    OutlinedTextField(
                        value = cfUrl,
                        onValueChange = { cfUrl = it },
                        label = { Text(AppStrings.get("eobs_cf_url_label", language)) },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = clientId,
                        onValueChange = { clientId = it },
                        label = { Text(AppStrings.get("eobs_client_id_label", language)) },
                        singleLine = true
                    )
                } else {
                    OutlinedTextField(
                        value = gasUrl,
                        onValueChange = { gasUrl = it },
                        label = { Text(AppStrings.get("eobs_gas_url_label", language)) },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = trackerUrl,
                        onValueChange = { trackerUrl = it },
                        label = { Text(AppStrings.get("eobs_tracker_gas_url_label", language)) },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = groqKey,
                        onValueChange = { groqKey = it },
                        label = { Text(AppStrings.get("eobs_groq_key_label", language)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        EObsGatewayConfig(
                            mode = mode,
                            cloudflareUrl = cfUrl,
                            clientId = clientId,
                            ownGasUrl = gasUrl,
                            ownTrackerGasUrl = trackerUrl,
                            groqApiKey = groqKey
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = BrandEmerald)
            ) {
                Text(AppStrings.get("eobs_save_gateway_btn", language))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(AppStrings.get("cancel_btn", language))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EObsDetailDialog(
    language: AppLanguage,
    gatewayConfig: EObsGatewayConfig,
    eobsToken: String,
    observation: EObsObservationEntity,
    currentUserName: String = "",
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onUpdateAction: (newStatus: String, notes: String, rating: Int, capturedEvidence: CapturedEvidenceResult?) -> Unit,
    onSendReminder: () -> Unit
) {
    val context = LocalContext.current
    val isId = language == AppLanguage.ID
    var activeActionMode by remember { mutableStateOf<String?>(null) } // null, "IN_PROGRESS", "CLOSE", "REOPEN"
    var notes by remember(observation.observationId) { mutableStateOf("") }
    var selectedRating by remember(observation.observationId) { mutableIntStateOf(if (observation.rating > 0) observation.rating else 5) }
    var capturedCloseOut by remember { mutableStateOf<CapturedEvidenceResult?>(null) }
    var showCloseOutCamera by remember { mutableStateOf(false) }

    val canTakeAction = remember(observation, currentUserName) {
        EObsTrackerStats.canUserTakeEObsAction(observation, currentUserName)
    }
    val canConfirmClose = remember(observation, currentUserName) {
        EObsTrackerStats.canUserConfirmCloseEObs(observation, currentUserName)
    }
    val canReopen = remember(observation, currentUserName) {
        EObsTrackerStats.canUserReopenEObs(observation, currentUserName)
    }
    val isOpenStatus = observation.status.isBlank() || observation.status.equals("Open", true)
    val isInProgressStatus = observation.status.equals("In Progress", true)

    val photoUrl = remember(observation, gatewayConfig) {
        observation.localPhotoUri.ifBlank { EObsRepository.resolveImageUrl(gatewayConfig, observation.photoOfFindingUrl) }
    }
    val photoModel = remember(photoUrl, gatewayConfig, eobsToken) {
        buildEObsImageRequest(context, photoUrl, gatewayConfig, eobsToken)
    }
    val closeOutUrl = remember(observation, gatewayConfig) {
        EObsRepository.resolveImageUrl(gatewayConfig, observation.closeOutEvidenceUrl)
    }
    val closeOutModel = remember(closeOutUrl, gatewayConfig, eobsToken) {
        buildEObsImageRequest(context, closeOutUrl, gatewayConfig, eobsToken)
    }
    val statusColor = when {
        observation.status.equals("Closed", true) -> BrandEmerald
        observation.status.equals("In Progress", true) -> AmberGold
        else -> DangerRed
    }
    val sevColor = severityColor(observation.findingSeverity, observation.typeOfFinding)
    val parsedStory = remember(observation.correctiveAction) {
        parseEObsActionStory(observation.correctiveAction)
    }

    if (showCloseOutCamera) {
        CameraXCaptureDialog(
            recordId = observation.observationId,
            statusLabel = "CLOSE_OUT",
            entryFlag = observation.entryFlag,
            onDismiss = { showCloseOutCamera = false },
            onCaptured = { res ->
                capturedCloseOut = res
                showCloseOutCamera = false
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Surface(
                                onClick = onDismiss,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowBackIosNew,
                                        contentDescription = "Back",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isId) "Detail Observasi" else "Detail Observation",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "#${observation.observationId}",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = BrandEmerald.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = "APPEND-ONLY",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black,
                                    color = BrandEmerald,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = statusColor.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = when {
                                            observation.status.equals("Closed", true) -> Icons.Outlined.CheckCircle
                                            observation.status.equals("In Progress", true) -> Icons.Outlined.Schedule
                                            else -> Icons.Outlined.ErrorOutline
                                        },
                                        contentDescription = observation.status,
                                        tint = statusColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.navigationBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when {
                            isOpenStatus -> {
                                if (canTakeAction) {
                                    Button(
                                        onClick = {
                                            notes = ""
                                            capturedCloseOut = null
                                            activeActionMode = "IN_PROGRESS"
                                        },
                                        enabled = !isSubmitting,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = AmberGold),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Text(
                                            text = if (isId) "Tindak Lanjut" else "Take Action",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = AmberGold.copy(alpha = 0.1f),
                                        border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.LockClock,
                                                contentDescription = null,
                                                tint = AmberGold,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = if (isId)
                                                    "Menunggu PIC: ${observation.assignedTo.ifBlank { "-" }}"
                                                else
                                                    "Awaiting PIC: ${observation.assignedTo.ifBlank { "-" }}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            isInProgressStatus -> {
                                if (canConfirmClose || canReopen) {
                                    OutlinedButton(
                                        onClick = {
                                            notes = ""
                                            capturedCloseOut = null
                                            activeActionMode = "REOPEN"
                                        },
                                        enabled = !isSubmitting,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.55f)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                                        modifier = Modifier
                                            .weight(0.85f)
                                            .height(48.dp)
                                    ) {
                                        Text(
                                            text = AppStrings.get("eobs_reopen_btn", language),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            notes = ""
                                            capturedCloseOut = null
                                            selectedRating = 5
                                            activeActionMode = "CLOSE"
                                        },
                                        enabled = !isSubmitting,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = BrandEmerald),
                                        modifier = Modifier
                                            .weight(1.25f)
                                            .height(48.dp)
                                    ) {
                                        Text(
                                            text = if (isId) "Verifikasi & Tutup" else "Confirm & Close",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = SafetyBlue.copy(alpha = 0.1f),
                                        border = BorderStroke(1.dp, SafetyBlue.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.VerifiedUser,
                                                contentDescription = null,
                                                tint = SafetyBlue,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = if (isId)
                                                    "Menunggu verifikasi pembuat (${observation.reportedBy.ifBlank { "-" }})"
                                                else
                                                    "Awaiting creator review (${observation.reportedBy.ifBlank { "-" }})",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            else -> {
                                if (canReopen) {
                                    OutlinedButton(
                                        onClick = {
                                            notes = ""
                                            capturedCloseOut = null
                                            activeActionMode = "REOPEN"
                                        },
                                        enabled = !isSubmitting,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Text(
                                            text = AppStrings.get("eobs_reopen_btn", language),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = BrandEmerald.copy(alpha = 0.1f),
                                        border = BorderStroke(1.dp, BrandEmerald.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = BrandEmerald,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (isId) "Terverifikasi & Ditutup" else "Verified & Closed",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = BrandEmerald,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Surface(
                            onClick = onSendReminder,
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = AppStrings.get("eobs_reminder_btn", language),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
            ) {
                // Hero Photo Banner with Gradient Overlay (HTML #detailView parity)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    if (photoUrl.isNotBlank()) {
                        AsyncImage(
                            model = photoModel,
                            contentDescription = observation.observationId,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ImageNotSupported,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.size(48.dp)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = observation.typeOfHazard.ifBlank { observation.typeOfFinding },
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = observation.dateText.ifBlank { observation.timestampText }.ifBlank { "-" },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF6EE7B7)
                            )
                            Text(
                                text = observation.location.ifBlank { "-" }.uppercase(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF6EE7B7),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Emerald Highlight PIC Card
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = BrandEmerald.copy(alpha = 0.09f),
                        border = BorderStroke(1.dp, BrandEmerald.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = BrandEmerald.copy(alpha = 0.2f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.PersonPin,
                                        contentDescription = null,
                                        tint = BrandEmerald,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "RESPONSIBILITY ASSIGNED TO (PIC)",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.6.sp,
                                    color = BrandEmerald
                                )
                                Text(
                                    text = observation.assignedTo.ifBlank { "-" },
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    // 2-Column Metadata Grid Card
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                DetailMetaItem(
                                    label = "CONTRACTOR",
                                    value = observation.generalContractor.ifBlank { "-" },
                                    modifier = Modifier.weight(1f)
                                )
                                DetailMetaItem(
                                    label = "FINDING TYPE",
                                    value = observation.typeOfFinding.ifBlank { "-" },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                DetailMetaItem(
                                    label = "LOCATION / AREA",
                                    value = observation.location.ifBlank { "-" }.uppercase(),
                                    modifier = Modifier.weight(1f)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "SEVERITY",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = sevColor.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, sevColor.copy(alpha = 0.35f))
                                    ) {
                                        Text(
                                            text = if (EObsMasterSettings.isPositiveFindingType(observation.typeOfFinding)) "Positive Observation" else observation.findingSeverity.ifBlank { "-" },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (observation.findingSeverity.equals("Minor", true)) Color(0xFFB45309) else sevColor,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "REPORTED BY (OBSERVER)",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = observation.reportedBy.ifBlank { "-" },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "DUE DATE",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = observation.dueDate.ifBlank { "-" },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    if (observation.entryFlag == "LATE_ENTRY") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = AmberGold.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("LATE ENTRY", fontSize = 10.sp, fontWeight = FontWeight.Black, color = AmberGold)
                                if (observation.incidentDate.isNotBlank()) {
                                    Text("Incident Date: ${observation.incidentDate}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                                if (observation.lateEntryReason.isNotBlank()) {
                                    Text("Reason: ${observation.lateEntryReason}", fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    if (observation.recordHash.isNotBlank() || observation.photoSha256.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = BrandEmerald.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, BrandEmerald.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VerifiedUser,
                                    contentDescription = null,
                                    tint = BrandEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isId) "Bukti & Rekam Jejak Terverifikasi" else "Verified Evidence & Audit Trail",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandEmerald
                                )
                            }
                        }
                    }

                    // Observation Detail Card
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "OBSERVATION DETAIL",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp,
                                color = BrandEmerald
                            )
                            Text(
                                text = observation.findingDescription.ifBlank { "-" },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 19.sp
                            )
                        }
                    }

                    // Action Story & History Card
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "ACTION STORY & HISTORY",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp,
                                color = BrandEmerald
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "RECOMMENDATION ACTION",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = parsedStory.first.ifBlank { "-" },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = 18.sp
                                    )
                                }
                            }
                            if (parsedStory.second.isNotEmpty()) {
                                parsedStory.second.forEach { (header, body) ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = BrandEmerald.copy(alpha = 0.05f),
                                        border = BorderStroke(1.dp, BrandEmerald.copy(alpha = 0.2f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = header,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = BrandEmerald
                                            )
                                            Text(
                                                text = body,
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Close-Out Evidence Card
                    if (closeOutUrl.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "ACTION / CLOSE OUT EVIDENCE",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.6.sp,
                                    color = BrandEmerald
                                )
                                AsyncImage(
                                    model = closeOutModel,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(180.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            }
                        }
                    }

                    // Observer Satisfaction Rating Card
                    if (observation.rating > 0) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = AmberGold.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "OBSERVER SATISFACTION RATING",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = AmberGold
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = AmberGold.copy(alpha = 0.2f)
                                    ) {
                                        Text(
                                            text = "${observation.rating} / 5",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = AmberGold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    (1..5).forEach { star ->
                                        Icon(
                                            imageVector = if (star <= observation.rating) Icons.Default.Star else Icons.Outlined.StarBorder,
                                            contentDescription = null,
                                            tint = AmberGold,
                                            modifier = Modifier.size(22.dp)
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

    // Follow-Up Action Bottom Sheet (HTML #actionModal parity)
    if (activeActionMode != null) {
        val targetStatus = when (activeActionMode) {
            "CLOSE" -> "Closed"
            "REOPEN" -> "Open"
            else -> "In Progress"
        }
        val targetBannerColor = when (activeActionMode) {
            "CLOSE" -> BrandEmerald
            "REOPEN" -> DangerRed
            else -> AmberGold
        }
        ModalBottomSheet(onDismissRequest = { activeActionMode = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column {
                    Text(
                        text = when (activeActionMode) {
                            "CLOSE" -> if (isId) "Verifikasi & Tutup Observasi" else "Verify & Close Observation"
                            "REOPEN" -> if (isId) "Buka Ulang Observasi" else "Reopen Observation"
                            else -> if (isId) "Tindak Lanjut Observasi" else "Follow-up Action"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "#${observation.observationId}",
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = BrandEmerald
                    )
                }

                // Target Status Banner
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = targetBannerColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, targetBannerColor.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(targetBannerColor)
                        )
                        Text(
                            text = when (activeActionMode) {
                                "CLOSE" -> "Closed & Verified"
                                "REOPEN" -> "Reopened (Open)"
                                else -> "In Progress (Review by Observer)"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = targetBannerColor
                        )
                    }
                }

                // Satisfaction Star Picker (only when closing)
                if (activeActionMode == "CLOSE") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = AmberGold.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (isId) "BERI RATING KEPUASAN (1 - 5 BINTANG) *" else "GIVE SATISFACTION RATING (1 - 5 STARS) *",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = AmberGold
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                (1..5).forEach { star ->
                                    IconButton(
                                        onClick = { selectedRating = star },
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (star <= selectedRating) Icons.Default.Star else Icons.Outlined.StarBorder,
                                            contentDescription = "$star",
                                            tint = AmberGold,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "$selectedRating / 5",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = AmberGold
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = {
                        Text(
                            when (activeActionMode) {
                                "REOPEN" -> if (isId) "Alasan Pembukaan Ulang *" else "Reopen Reason *"
                                else -> if (isId) "Catatan Tindak Lanjut *" else "Action Remark *"
                            }
                        )
                    },
                    minLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (activeActionMode != "REOPEN") {
                    capturedCloseOut?.let { cap ->
                        AsyncImage(
                            model = cap.file,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                    OutlinedButton(
                        onClick = { showCloseOutCamera = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (capturedCloseOut != null)
                                (if (isId) "Foto Bukti Siap (Ambil Ulang)" else "Evidence Ready (Retake)")
                            else
                                (if (isId) "Ambil Foto Bukti Tindakan (Kamera)" else "Capture Action Photo (Camera)")
                        )
                    }
                }

                Button(
                    onClick = {
                        val ratingToSend = if (activeActionMode == "CLOSE") selectedRating else 0
                        val evidenceToSend = if (activeActionMode == "REOPEN") null else capturedCloseOut
                        activeActionMode = null
                        onUpdateAction(targetStatus, notes, ratingToSend, evidenceToSend)
                    },
                    enabled = !isSubmitting && notes.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = targetBannerColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Text(
                        text = AppStrings.get("eobs_submit_btn", language).uppercase(),
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailMetaItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private data class EObsBadgeInfo(val code: String, val color: Color)
private data class EObsLatestUpdateInfo(val statusLabel: String, val noteText: String)

private fun findingTypeBadgeInfo(findingType: String): EObsBadgeInfo {
    val code = EObsTrackerStats.findingTypeShortCode(findingType)
    val color = when (code) {
        "SA", "SC" -> BrandEmerald
        "UC" -> AmberGold
        "UA" -> DangerRed
        "NM" -> Color(0xFF9333EA)
        else -> SafetyTeal
    }
    return EObsBadgeInfo(code, color)
}

private fun extractEObsLatestUpdate(rawAction: String, status: String): EObsLatestUpdateInfo {
    val trimmed = rawAction.trim()
    val parts = trimmed.split(Regex("\\r?\\n\\r?\\n\\[UPDATE "))
    if (parts.size > 1) {
        val lastPart = parts.last()
        val splitIdx = lastPart.indexOf("]:")
        if (splitIdx > -1) {
            val header = lastPart.substring(0, splitIdx).trim()
            val note = lastPart.substring(splitIdx + 2).trim()
            val prefix = when {
                status.equals("Closed", true) -> "CLOSED & VERIFIED"
                status.equals("In Progress", true) -> "ACTION SUBMITTED"
                else -> "UPDATED"
            }
            return EObsLatestUpdateInfo("$prefix ($header)", note)
        }
    }
    val defaultLabel = when {
        status.equals("Closed", true) -> "LATEST UPDATE: RESOLVED"
        status.equals("In Progress", true) -> "IN PROGRESS VERIFICATION"
        else -> "RECOMMENDED CORRECTIVE ACTION"
    }
    return EObsLatestUpdateInfo(defaultLabel, trimmed)
}

private fun parseEObsActionStory(rawAction: String): Pair<String, List<Pair<String, String>>> {
    val trimmed = rawAction.trim()
    if (trimmed.isBlank()) return "" to emptyList()
    val parts = trimmed.split(Regex("\\r?\\n\\r?\\n\\[UPDATE "))
    val baseRecommendation = parts.firstOrNull().orEmpty().trim()
    val updates = parts.drop(1).mapNotNull { chunk ->
        val splitIdx = chunk.indexOf("]:")
        if (splitIdx > -1) {
            val header = chunk.substring(0, splitIdx).trim()
            val body = chunk.substring(splitIdx + 2).trim()
            header to body
        } else {
            null
        }
    }
    return baseRecommendation to updates
}

private fun formatEObsCardDate(rawDate: String, fallbackId: String): String {
    val raw = rawDate.trim()
    if (raw.isBlank()) return fallbackId
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd HH:mm:ss",
        "yyyy-MM-dd HH:mm",
        "yyyy-MM-dd"
    )
    for (pattern in patterns) {
        val parsed = runCatching {
            SimpleDateFormat(pattern, Locale.US).apply {
                if (pattern.endsWith("'Z'")) timeZone = TimeZone.getTimeZone("UTC")
            }.parse(raw)
        }.getOrNull()
        if (parsed != null) {
            val diffMs = System.currentTimeMillis() - parsed.time
            if (diffMs in 0 until 86_400_000L) {
                val mins = diffMs / 60_000L
                return when {
                    mins < 1L -> "Just now"
                    mins < 60L -> "${mins}m"
                    else -> "${mins / 60L}h"
                }
            }
            return SimpleDateFormat("dd MMM yy", Locale.US).format(parsed)
        }
    }
    return raw
}

private fun buildEObsImageRequest(
    context: android.content.Context,
    url: String,
    gatewayConfig: EObsGatewayConfig,
    token: String
): Any {
    if (url.isBlank() || url.startsWith("file://") || url.startsWith("/data/")) return url
    val builder = ImageRequest.Builder(context).data(url).crossfade(true)
    if (gatewayConfig.mode == EObsGatewayMode.CLOUDFLARE_SAAS && url.contains("/api/img")) {
        if (token.isNotBlank()) builder.addHeader("Authorization", "Bearer $token")
        if (gatewayConfig.clientId.isNotBlank()) builder.addHeader("X-Client-Id", gatewayConfig.clientId)
    }
    return builder.build()
}

private fun severityColor(severity: String, findingType: String): Color {
    if (EObsMasterSettings.isPositiveFindingType(findingType)) return BrandEmerald
    val s = severity.lowercase()
    return when {
        s.contains("positive") -> BrandEmerald
        s.contains("serious") || s.contains("critical") -> DangerRed
        s.contains("major") -> CriticalOrange
        s.contains("minor") -> Color(0xFFEAB308) // Yellow for Minor
        else -> BrandEmerald
    }
}
