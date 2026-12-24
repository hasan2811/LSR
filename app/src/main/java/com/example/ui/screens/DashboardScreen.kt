package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.components.ActivityDateRangePickerDialog
import com.example.ui.components.SleekDropdownField
import com.example.ui.components.SleekPickerOption
import com.example.ui.components.formatCustomDateRangeLabel
import com.example.ui.theme.*
import org.json.JSONArray

@Composable
fun DashboardScreen(
    language: AppLanguage,
    inspectorName: String,
    historyRecords: List<InspectionRecord>,
    dashboardMetrics: DashboardMetrics,
    pendingSyncCount: Int,
    dashboardPerspective: DashboardPerspective,
    onPerspectiveChanged: (DashboardPerspective) -> Unit,
    findings: List<FindingItem>,
    eobsObservations: List<EObsObservationEntity> = emptyList(),
    currentUser: UserProfile?,
    activeProject: FirestoreProject? = null,
    availableLocations: List<String> = emptyList(),
    availableCompanies: List<String> = emptyList(),
    isCloudSyncing: Boolean = false,
    onSyncNow: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isId = language == AppLanguage.ID
    var dashModuleFilter by remember { mutableStateOf("ALL") } // ALL, EOBS, LSR
    var dashStatusFilter by remember { mutableStateOf("ALL") } // ALL, OPEN, CLOSED
    var dashFilterCriteria by remember { mutableStateOf(ActivityFilterCriteria()) }
    var showDashFilterSheet by remember { mutableStateOf(false) }

    val availableDashLocations = remember(findings, eobsObservations, historyRecords, availableLocations, activeProject) {
        (
            availableLocations +
                activeProject?.customLocations.orEmpty() +
                findings.map { it.area } +
                eobsObservations.map { it.location } +
                historyRecords.map { it.area }
            )
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .sorted()
    }

    val availableDashCompanies = remember(findings, eobsObservations, historyRecords, availableCompanies, activeProject) {
        (
            availableCompanies +
                activeProject?.customCompanies.orEmpty() +
                findings.map { it.company } +
                eobsObservations.map { it.generalContractor } +
                historyRecords.map { it.company }
            )
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .sorted()
    }

    val userEmail = currentUser?.email ?: ""
    val scopedFindings = remember(findings, dashboardPerspective, userEmail, inspectorName, dashModuleFilter, dashStatusFilter, dashFilterCriteria) {
        if (dashModuleFilter == "EOBS") emptyList() else findings.filter { f ->
            val matchPersp = when (dashboardPerspective) {
                DashboardPerspective.ALL -> true
                DashboardPerspective.PIC_TASKS -> !f.status.equals("CLOSED", true) && (
                    (userEmail.isNotBlank() && f.assignedPicEmail.equals(userEmail, true)) ||
                    (inspectorName.isNotBlank() && f.assignedPicName.equals(inspectorName, true))
                )
                DashboardPerspective.INSPECTOR_VERIFY -> f.status.equals("ACTION_SUBMITTED", true) ||
                    f.status.equals("IN_REVIEW", true)
                DashboardPerspective.HIGH_RISK -> !f.status.equals("CLOSED", true) && (f.isCritical || f.isOverdue())
            }
            val matchStatus = when (dashStatusFilter) {
                "OPEN" -> !f.status.equals("CLOSED", true)
                "CLOSED" -> f.status.equals("CLOSED", true)
                else -> true
            }
            val matchSheet = dashFilterCriteria.matches(
                timestamp = f.timestamp,
                users = emptyList(),
                lsrTypes = "",
                itemCompany = f.company,
                itemLocation = f.area
            )
            matchPersp && matchStatus && matchSheet
        }
    }

    val scopedEObsAll = remember(eobsObservations, dashboardPerspective, inspectorName, dashModuleFilter, dashStatusFilter, dashFilterCriteria) {
        if (dashModuleFilter == "LSR") emptyList() else eobsObservations.filter { o ->
            val matchPersp = when (dashboardPerspective) {
                DashboardPerspective.ALL -> true
                DashboardPerspective.PIC_TASKS -> !o.status.equals("Closed", true) &&
                    inspectorName.isNotBlank() && o.assignedTo.contains(inspectorName, true)
                DashboardPerspective.INSPECTOR_VERIFY -> o.status.equals("In Progress", true)
                DashboardPerspective.HIGH_RISK -> !o.status.equals("Closed", true) && (
                    o.isOverdue || o.findingSeverity.contains("Serious", true) || o.findingSeverity.contains("Major", true)
                )
            }
            val matchStatus = when (dashStatusFilter) {
                "OPEN" -> !o.status.equals("Closed", true)
                "CLOSED" -> o.status.equals("Closed", true)
                else -> true
            }
            val matchSheet = dashFilterCriteria.matches(
                timestamp = parseEObsTimestampMs(o),
                users = emptyList(),
                lsrTypes = "",
                itemCompany = o.generalContractor,
                itemLocation = o.location
            )
            matchPersp && matchStatus && matchSheet
        }
    }

    // Separate negative issues vs positive observations (Safe Action / Safe Condition + LSR YES)
    val scopedNegativeEObs = remember(scopedEObsAll) {
        scopedEObsAll.filter { !EObsMasterSettings.isPositiveFindingType(it.typeOfFinding) }
    }
    val positiveEObsCount = remember(scopedEObsAll) {
        scopedEObsAll.count { EObsMasterSettings.isPositiveFindingType(it.typeOfFinding) }
    }
    val scopedRecords = remember(historyRecords, dashModuleFilter, dashFilterCriteria) {
        if (dashModuleFilter == "EOBS") emptyList()
        else historyRecords.filter { rec ->
            dashFilterCriteria.matches(
                timestamp = rec.timestamp,
                users = emptyList(),
                lsrTypes = "",
                itemCompany = rec.company,
                itemLocation = rec.area
            )
        }
    }
    val positiveLsrCount = remember(scopedRecords) {
        scopedRecords.sumOf { countPositiveAnswersInJson(it.answersJson) }
    }
    val positiveNotesCount = positiveEObsCount + positiveLsrCount

    val openFindingsCount = remember(scopedFindings, scopedNegativeEObs) {
        scopedFindings.count { !it.status.equals("CLOSED", ignoreCase = true) } +
            scopedNegativeEObs.count { !it.status.equals("Closed", ignoreCase = true) }
    }
    val closedTotalCount = remember(scopedFindings, scopedNegativeEObs) {
        scopedFindings.count { it.status.equals("CLOSED", ignoreCase = true) } +
            scopedNegativeEObs.count { it.status.equals("Closed", ignoreCase = true) }
    }
    val totalIssueRecords = scopedFindings.size + scopedNegativeEObs.size
    val closeOutRatePercent = remember(totalIssueRecords, closedTotalCount) {
        if (totalIssueRecords > 0) (closedTotalCount * 100) / totalIssueRecords else 100
    }
    val overdueCount = remember(scopedFindings, scopedNegativeEObs) {
        scopedFindings.count { it.isOverdue() } + scopedNegativeEObs.count { it.isOverdue && !it.status.equals("Closed", true) }
    }
    val avgScore = if (scopedRecords.isNotEmpty()) {
        (scopedRecords.sumOf { it.score } / scopedRecords.size)
    } else if (dashboardMetrics.totalAudits > 0) {
        dashboardMetrics.avgScore
    } else 100
    val totalAuditsCount = scopedRecords.size

    val topRecurringCategories = remember(scopedFindings) {
        scopedFindings.groupBy { it.category }
            .mapValues { it.value.size }
            .entries
            .sortedByDescending { it.value }
            .take(4)
    }

    val activeFilterCount = dashFilterCriteria.activeCount +
        (if (dashModuleFilter != "ALL") 1 else 0) +
        (if (dashStatusFilter != "ALL") 1 else 0) +
        (if (dashboardPerspective != DashboardPerspective.ALL) 1 else 0)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Clean Analytics Header + Top-Right Refresh & Unified Filter Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = if (isId) "Dashboard Analitik K3" else "HSE Analytics Dashboard",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val projName = activeProject?.name?.takeIf { it.isNotBlank() }
                val scopeLabel = if (dashboardPerspective != DashboardPerspective.ALL) {
                    if (isId) dashboardPerspective.titleId else dashboardPerspective.titleEn
                } else null
                val subtitleText = listOfNotNull(projName, scopeLabel).joinToString(" • ")
                if (subtitleText.isNotBlank()) {
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.labelMedium,
                        color = BrandEmerald,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (pendingSyncCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AmberGold.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "⏳ $pendingSyncCount",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = AmberGold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Surface(
                    onClick = onSyncNow,
                    enabled = !isCloudSyncing,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint = if (isCloudSyncing) SafetyBlue else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                BadgedBox(
                    badge = {
                        if (activeFilterCount > 0) {
                            Badge(containerColor = DangerRed, contentColor = Color.White) {
                                Text(
                                    text = "$activeFilterCount",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                ) {
                    Surface(
                        onClick = { showDashFilterSheet = true },
                        shape = CircleShape,
                        color = if (activeFilterCount > 0) DarkNavySurface else BrandEmerald,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = AppStrings.get("filter_sheet_title", language),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // KPI Summary Grid (Issues + Positive Notes + Close-Out + LSR Score)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DashboardKpiCard(
                title = if (isId) "Total Isu Keselamatan" else "Total Safety Issues",
                value = "$totalIssueRecords",
                icon = Icons.Default.ReportProblem,
                color = SafetyBlue,
                modifier = Modifier.weight(1f)
            )
            DashboardKpiCard(
                title = AppStrings.get("kpi_positive_obs", language),
                value = "$positiveNotesCount",
                icon = Icons.Default.ThumbUp,
                color = BrandEmerald,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DashboardKpiCard(
                title = AppStrings.get("kpi_open_findings", language),
                value = "$openFindingsCount",
                icon = Icons.Default.Warning,
                color = if (openFindingsCount > 0) DangerRed else SafetyTeal,
                modifier = Modifier.weight(1f)
            )
            DashboardKpiCard(
                title = AppStrings.get("eobs_closeout_rate", language),
                value = "$closeOutRatePercent%",
                icon = Icons.Default.VerifiedUser,
                color = if (closeOutRatePercent >= 80) BrandEmerald else AmberGold,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DashboardKpiCard(
                title = "${AppStrings.get("kpi_avg_score", language)} ($totalAuditsCount)",
                value = if (totalAuditsCount > 0) "$avgScore%" else "100%",
                icon = Icons.Default.Shield,
                color = SafetyBlue,
                modifier = Modifier.weight(1f)
            )
            DashboardKpiCard(
                title = AppStrings.get("sla_overdue", language),
                value = "$overdueCount",
                icon = Icons.Default.Schedule,
                color = if (overdueCount > 0) CriticalOrange else SafetyTeal,
                modifier = Modifier.weight(1f)
            )
        }

        // Module Breakdown Card (e.Obs Issues vs LSR Deviations vs Positive)
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isId) "Ringkasan Status Modul" else "Module Status Breakdown",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                val eobsOpen = scopedNegativeEObs.count { !it.status.equals("Closed", true) }
                val eobsClosed = scopedNegativeEObs.count { it.status.equals("Closed", true) }
                val lsrOpen = scopedFindings.count { !it.status.equals("CLOSED", true) }
                val lsrClosed = scopedFindings.count { it.status.equals("CLOSED", true) }

                ModuleStatBarRow(
                    label = if (isId) "e.Obs (Unsafe Act / Cond)" else "e.Obs (Unsafe Act / Cond)",
                    openCount = eobsOpen,
                    closedCount = eobsClosed,
                    accent = BrandEmerald
                )
                ModuleStatBarRow(
                    label = if (isId) "LSR Audit (Deviasi)" else "LSR Audit (Deviations)",
                    openCount = lsrOpen,
                    closedCount = lsrClosed,
                    accent = SafetyBlue
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isId) "Catatan Positif (Safe + LSR YA)" else "Positive Notes (Safe + LSR YES)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$positiveEObsCount e.Obs  •  $positiveLsrCount LSR YA",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = BrandEmerald
                    )
                }
            }
        }

        // LSR Compliance Trend & Top Recurring Deviations Chart
        if (scopedRecords.isNotEmpty() || topRecurringCategories.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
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
                        Text(
                            text = if (isId) "Tren Skor LSR & Top Deviasi" else "LSR Score Trend & Top Deviations",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (scopedRecords.isNotEmpty()) {
                            Text(
                                text = if (isId) "${scopedRecords.take(7).size} Audit Terakhir" else "Last ${scopedRecords.take(7).size} Audits",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (scopedRecords.isNotEmpty()) {
                        val recent = scopedRecords.take(7).reversed()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(60.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            recent.forEach { rec ->
                                val barFraction = (rec.score / 100f).coerceIn(0.15f, 1f)
                                val barColor = if (rec.score >= 85) SafetyTeal else if (rec.score >= 60) AmberGold else DangerRed
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Bottom
                                ) {
                                    Text(
                                        text = "${rec.score}%",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = barColor
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height((36 * barFraction).dp)
                                            .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                                            .background(barColor.copy(alpha = 0.85f))
                                    )
                                }
                            }
                        }
                    }

                    if (topRecurringCategories.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        topRecurringCategories.forEach { (cat, count) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${LsrChecklist.getCategoryIcon(cat)} $cat",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = DangerRed.copy(alpha = 0.12f)
                                ) {
                                    Text(
                                        text = "$count ${if (isId) "temuan" else "issues"}",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = DangerRed,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDashFilterSheet) {
        DashboardFilterBottomSheet(
            language = language,
            currentPerspective = dashboardPerspective,
            currentModule = dashModuleFilter,
            currentStatus = dashStatusFilter,
            currentCriteria = dashFilterCriteria,
            availableCompanies = availableDashCompanies,
            availableLocations = availableDashLocations,
            onApply = { scope, module, status, criteria ->
                onPerspectiveChanged(scope)
                dashModuleFilter = module
                dashStatusFilter = status
                dashFilterCriteria = criteria
                showDashFilterSheet = false
            },
            onDismiss = { showDashFilterSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DashboardFilterBottomSheet(
    language: AppLanguage,
    currentPerspective: DashboardPerspective,
    currentModule: String,
    currentStatus: String,
    currentCriteria: ActivityFilterCriteria,
    availableCompanies: List<String>,
    availableLocations: List<String>,
    onApply: (DashboardPerspective, String, String, ActivityFilterCriteria) -> Unit,
    onDismiss: () -> Unit
) {
    val isId = language == AppLanguage.ID
    var draftScope by remember(currentPerspective) { mutableStateOf(currentPerspective) }
    var draftModule by remember(currentModule) { mutableStateOf(currentModule) }
    var draftStatus by remember(currentStatus) { mutableStateOf(currentStatus) }
    var draftCriteria by remember(currentCriteria) { mutableStateOf(currentCriteria) }
    var showDateRangePicker by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val allLabel = AppStrings.get("filter_all", language)

    val totalDraftCount = draftCriteria.activeCount +
        (if (draftScope != DashboardPerspective.ALL) 1 else 0) +
        (if (draftModule != "ALL") 1 else 0) +
        (if (draftStatus != "ALL") 1 else 0)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = DarkNavySurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isId) "Filter Dashboard Analitik" else "Analytics Dashboard Filters",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = AppStrings.get("filter_sheet_subtitle", language),
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = SafetyTeal.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = "$totalDraftCount",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = SafetyTeal,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Scope / Perspektif Dropdown
                val scopeOptions = remember(isId) {
                    DashboardPerspective.entries.map {
                        SleekPickerOption(it.name, if (isId) it.titleId else it.titleEn)
                    }
                }
                SleekDropdownField(
                    label = if (isId) "Scope / Perspektif" else "Scope / Perspective",
                    value = draftScope.name,
                    options = scopeOptions,
                    onValueChange = { picked ->
                        draftScope = runCatching { DashboardPerspective.valueOf(picked) }
                            .getOrDefault(DashboardPerspective.ALL)
                    },
                    leadingIcon = Icons.Default.Visibility,
                    accentColor = SafetyBlue,
                    searchable = false
                )

                // 2. Module Dropdown
                val moduleOptions = remember(isId) {
                    listOf(
                        SleekPickerOption("ALL", if (isId) "Semua Modul" else "All Modules"),
                        SleekPickerOption("EOBS", "e.Obs"),
                        SleekPickerOption("LSR", "LSR")
                    )
                }
                SleekDropdownField(
                    label = if (isId) "Modul" else "Module",
                    value = draftModule,
                    options = moduleOptions,
                    onValueChange = { draftModule = it },
                    leadingIcon = Icons.Default.Widgets,
                    accentColor = SafetyTeal,
                    searchable = false
                )

                // 3. Status Dropdown
                val statusOptions = remember(allLabel) {
                    listOf(
                        SleekPickerOption("ALL", allLabel),
                        SleekPickerOption("OPEN", "Open"),
                        SleekPickerOption("CLOSED", "Closed")
                    )
                }
                SleekDropdownField(
                    label = "Status",
                    value = draftStatus,
                    options = statusOptions,
                    onValueChange = { draftStatus = it },
                    leadingIcon = Icons.Default.Flag,
                    accentColor = SafetyBlue,
                    searchable = false
                )

                // 4. Date Range Dropdown + Calendar Picker Action
                val customLabelText = if (draftCriteria.dateRange == DateRangeFilter.CUSTOM) {
                    formatCustomDateRangeLabel(
                        draftCriteria.customStartDateMs,
                        draftCriteria.customEndDateMs,
                        AppStrings.get("filter_date_custom", language)
                    )
                } else {
                    AppStrings.get("filter_date_custom", language)
                }
                val dateOptions = remember(language, customLabelText) {
                    listOf(
                        SleekPickerOption(DateRangeFilter.ALL.name, AppStrings.get("filter_date_all", language)),
                        SleekPickerOption(DateRangeFilter.TODAY.name, AppStrings.get("filter_date_today", language)),
                        SleekPickerOption(DateRangeFilter.LAST_7_DAYS.name, AppStrings.get("filter_date_7d", language)),
                        SleekPickerOption(DateRangeFilter.LAST_30_DAYS.name, AppStrings.get("filter_date_30d", language)),
                        SleekPickerOption(DateRangeFilter.CUSTOM.name, customLabelText)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    SleekDropdownField(
                        label = AppStrings.get("filter_date_label", language),
                        value = draftCriteria.dateRange.name,
                        options = dateOptions,
                        onValueChange = { picked ->
                            if (picked == DateRangeFilter.CUSTOM.name) {
                                showDateRangePicker = true
                            } else {
                                val mode = runCatching { DateRangeFilter.valueOf(picked) }
                                    .getOrDefault(DateRangeFilter.ALL)
                                draftCriteria = draftCriteria.copy(
                                    dateRange = mode,
                                    customStartDateMs = null,
                                    customEndDateMs = null
                                )
                            }
                        },
                        leadingIcon = Icons.Default.DateRange,
                        accentColor = SafetyBlue,
                        searchable = false,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        onClick = { showDateRangePicker = true },
                        shape = RoundedCornerShape(14.dp),
                        color = if (draftCriteria.dateRange == DateRangeFilter.CUSTOM) SafetyBlue else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(
                            1.dp,
                            if (draftCriteria.dateRange == DateRangeFilter.CUSTOM) SafetyBlue else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier.size(50.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = AppStrings.get("filter_date_pick_range", language),
                                tint = if (draftCriteria.dateRange == DateRangeFilter.CUSTOM) Color.White else SafetyBlue,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }

                // 5. Company Dropdown
                if (availableCompanies.isNotEmpty()) {
                    val companyOptions = remember(availableCompanies, allLabel) {
                        listOf(SleekPickerOption("__ALL__", allLabel)) +
                            availableCompanies.map { SleekPickerOption(it, it) }
                    }
                    SleekDropdownField(
                        label = AppStrings.get("filter_company_label", language),
                        value = draftCriteria.company.ifBlank { "__ALL__" },
                        options = companyOptions,
                        onValueChange = { picked ->
                            draftCriteria = draftCriteria.copy(
                                company = if (picked == "__ALL__") "" else picked
                            )
                        },
                        leadingIcon = Icons.Default.Business,
                        accentColor = SafetyBlue,
                        searchable = availableCompanies.size > 6
                    )
                }

                // 6. Location Dropdown
                if (availableLocations.isNotEmpty()) {
                    val locationOptions = remember(availableLocations, allLabel) {
                        listOf(SleekPickerOption("__ALL__", allLabel)) +
                            availableLocations.map { SleekPickerOption(it, it) }
                    }
                    SleekDropdownField(
                        label = AppStrings.get("filter_location_label", language),
                        value = draftCriteria.location.ifBlank { "__ALL__" },
                        options = locationOptions,
                        onValueChange = { picked ->
                            draftCriteria = draftCriteria.copy(
                                location = if (picked == "__ALL__") "" else picked
                            )
                        },
                        leadingIcon = Icons.Default.LocationOn,
                        accentColor = SafetyBlue,
                        searchable = availableLocations.size > 6
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        draftScope = DashboardPerspective.ALL
                        draftModule = "ALL"
                        draftStatus = "ALL"
                        draftCriteria = ActivityFilterCriteria()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = AppStrings.get("filter_reset_btn", language),
                        fontWeight = FontWeight.Bold
                    )
                }
                Button(
                    onClick = { onApply(draftScope, draftModule, draftStatus, draftCriteria) },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DarkNavySurface)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = AppStrings.get("filter_apply_btn", language),
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }

    if (showDateRangePicker) {
        ActivityDateRangePickerDialog(
            language = language,
            initialStartMs = draftCriteria.customStartDateMs,
            initialEndMs = draftCriteria.customEndDateMs,
            onDismiss = { showDateRangePicker = false },
            onConfirm = { startMs, endMs ->
                draftCriteria = draftCriteria.copy(
                    dateRange = DateRangeFilter.CUSTOM,
                    customStartDateMs = startMs,
                    customEndDateMs = endMs
                )
                showDateRangePicker = false
            }
        )
    }
}

@Composable
private fun ModuleStatBarRow(
    label: String,
    openCount: Int,
    closedCount: Int,
    accent: Color
) {
    val total = openCount + closedCount
    val closedFraction = if (total > 0) closedCount.toFloat() / total.toFloat() else 1f
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Open: $openCount • Closed: $closedCount",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LinearProgressIndicator(
            progress = { closedFraction },
            color = accent,
            trackColor = DangerRed.copy(alpha = if (openCount > 0) 0.25f else 0.1f),
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(999.dp))
        )
    }
}

@Composable
fun DashboardKpiCard(
    title: String,
    value: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        elevation = CardDefaults.cardElevation(2.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = CircleShape,
                    color = color.copy(alpha = 0.12f),
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
                    }
                }
            }

            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = color
            )
        }
    }
}

private fun countPositiveAnswersInJson(answersJson: String): Int {
    if (answersJson.isBlank()) return 0
    return runCatching {
        val arr = JSONArray(answersJson)
        var count = 0
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.optString("answer").equals("YES", ignoreCase = true)) {
                count++
            }
        }
        count
    }.getOrDefault(0)
}
