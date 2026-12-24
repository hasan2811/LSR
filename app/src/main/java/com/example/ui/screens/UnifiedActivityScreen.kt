package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.components.ActivityFilterBottomSheet
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Locale

private sealed interface UnifiedActivityEntry {
    val sortTimeMs: Long
    val uniqueKey: String

    data class EObs(
        val obs: EObsObservationEntity,
        override val sortTimeMs: Long
    ) : UnifiedActivityEntry {
        override val uniqueKey: String get() = "eobs_${obs.tenantKey}_${obs.observationId}"
    }

    data class Lsr(
        val finding: FindingItem,
        override val sortTimeMs: Long
    ) : UnifiedActivityEntry {
        override val uniqueKey: String get() = "lsr_${finding.id}"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnifiedActivityScreen(
    language: AppLanguage,
    observations: List<EObsObservationEntity>,
    findings: List<FindingItem>,
    teamRoster: List<TeamRosterMember>,
    gatewayConfig: EObsGatewayConfig,
    eobsToken: String,
    pendingEObsCount: Int,
    isRefreshing: Boolean,
    currentUserName: String,
    currentUserCompany: String = "",
    filterCriteria: ActivityFilterCriteria,
    onFilterCriteriaChange: (ActivityFilterCriteria) -> Unit,
    availableCompanies: List<String>,
    availableLocations: List<String>,
    onRefresh: () -> Unit,
    onFlushEObsOutbox: () -> Unit,
    primaryScopeFilter: String = "ALL",
    onPrimaryScopeFilterChange: (String) -> Unit = {},
    onOpenObservationDetail: (EObsObservationEntity) -> Unit = {},
    onOpenFindingDetail: (FindingItem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isId = language == AppLanguage.ID
    // Default Activity Scope = My Responsibility ("MY_RESPONSIBILITY")
    var activityScope by remember { mutableStateOf("MY_RESPONSIBILITY") } // MY_RESPONSIBILITY, ALL, MY_COMPANY, MY_SUBMISSION
    var statusFilter by remember { mutableStateOf("ALL") } // ALL, OPEN, IN_PROGRESS, CLOSED
    var activityScopeExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showFilterSheet by remember { mutableStateOf(false) }

    // Activity records safety issues only: negative e.Obs + LSR NO findings
    // (Positive e.Obs & LSR YES compliance are tallied on Dashboard)
    val combinedEntries = remember(observations, findings) {
        val eobsItems = observations
            .filter { !EObsMasterSettings.isPositiveFindingType(it.typeOfFinding) }
            .map { obs -> UnifiedActivityEntry.EObs(obs, parseEObsTimestampMs(obs)) }
        val lsrItems = findings.map { finding ->
            UnifiedActivityEntry.Lsr(finding, finding.timestamp)
        }
        (eobsItems + lsrItems).sortedByDescending { it.sortTimeMs }
    }

    fun matchesPrimaryScope(entry: UnifiedActivityEntry, scope: String): Boolean = when (scope) {
        "EOBS" -> entry is UnifiedActivityEntry.EObs
        "LSR" -> entry is UnifiedActivityEntry.Lsr
        "NEARMISS" -> entry is UnifiedActivityEntry.EObs &&
            entry.obs.typeOfFinding.contains("near", ignoreCase = true)
        else -> true
    }

    fun matchesActivityScope(entry: UnifiedActivityEntry, scope: String): Boolean = when (scope) {
        "MY_RESPONSIBILITY" -> if (currentUserName.isBlank()) true else when (entry) {
            is UnifiedActivityEntry.EObs ->
                EObsTrackerStats.isSamePerson(currentUserName, entry.obs.reportedBy) ||
                    EObsTrackerStats.isSamePerson(currentUserName, entry.obs.assignedTo)
            is UnifiedActivityEntry.Lsr ->
                EObsTrackerStats.isSamePerson(currentUserName, entry.finding.inspectorName) ||
                    EObsTrackerStats.isSamePerson(currentUserName, entry.finding.assignedPicName)
        }
        "MY_COMPANY" -> if (currentUserCompany.isBlank()) true else when (entry) {
            is UnifiedActivityEntry.EObs ->
                EObsTrackerStats.isSameCompany(entry.obs.generalContractor, currentUserCompany)
            is UnifiedActivityEntry.Lsr ->
                EObsTrackerStats.isSameCompany(entry.finding.company, currentUserCompany)
        }
        "MY_SUBMISSION" -> if (currentUserName.isBlank()) true else when (entry) {
            is UnifiedActivityEntry.EObs ->
                EObsTrackerStats.isSamePerson(currentUserName, entry.obs.reportedBy)
            is UnifiedActivityEntry.Lsr ->
                EObsTrackerStats.isSamePerson(currentUserName, entry.finding.inspectorName)
        }
        else -> true
    }

    // Counts per Activity Scope (respecting Primary Scope)
    val myRespCount = remember(combinedEntries, primaryScopeFilter, currentUserName) {
        combinedEntries.count { matchesPrimaryScope(it, primaryScopeFilter) && matchesActivityScope(it, "MY_RESPONSIBILITY") }
    }
    val allScopeCount = remember(combinedEntries, primaryScopeFilter) {
        combinedEntries.count { matchesPrimaryScope(it, primaryScopeFilter) }
    }
    val myCompanyCount = remember(combinedEntries, primaryScopeFilter, currentUserCompany) {
        combinedEntries.count { matchesPrimaryScope(it, primaryScopeFilter) && matchesActivityScope(it, "MY_COMPANY") }
    }
    val mySubmissionCount = remember(combinedEntries, primaryScopeFilter, currentUserName) {
        combinedEntries.count { matchesPrimaryScope(it, primaryScopeFilter) && matchesActivityScope(it, "MY_SUBMISSION") }
    }

    // Base scoped entries before 4-status filter
    val scopedEntries = remember(
        combinedEntries,
        activityScope,
        primaryScopeFilter,
        searchQuery,
        filterCriteria,
        currentUserName,
        currentUserCompany
    ) {
        val q = searchQuery.trim()
        combinedEntries.filter { entry ->
            if (!matchesPrimaryScope(entry, primaryScopeFilter)) return@filter false
            if (!matchesActivityScope(entry, activityScope)) return@filter false
            when (entry) {
                is UnifiedActivityEntry.EObs -> {
                    val o = entry.obs
                    val matchSearch = q.isBlank() ||
                        o.findingDescription.contains(q, true) ||
                        o.location.contains(q, true) ||
                        o.generalContractor.contains(q, true) ||
                        o.typeOfHazard.contains(q, true) ||
                        o.reportedBy.contains(q, true) ||
                        o.assignedTo.contains(q, true) ||
                        o.observationId.contains(q, true)
                    val matchSheet = filterCriteria.matches(
                        timestamp = entry.sortTimeMs,
                        users = listOf(o.reportedBy, o.assignedTo),
                        lsrTypes = "${o.typeOfHazard} ${o.typeOfFinding}",
                        itemCompany = o.generalContractor,
                        itemLocation = o.location
                    )
                    matchSearch && matchSheet
                }
                is UnifiedActivityEntry.Lsr -> {
                    val f = entry.finding
                    val matchSearch = q.isBlank() ||
                        f.ruleId.contains(q, true) ||
                        f.itemText.contains(q, true) ||
                        f.category.contains(q, true) ||
                        f.area.contains(q, true) ||
                        f.assignedPicName.contains(q, true) ||
                        f.inspectorName.contains(q, true)
                    val matchSheet = filterCriteria.matches(
                        timestamp = f.timestamp,
                        users = listOf(f.inspectorName, f.assignedPicName),
                        lsrTypes = "${f.ruleId} ${f.category}",
                        itemCompany = f.company,
                        itemLocation = f.area
                    )
                    matchSearch && matchSheet
                }
            }
        }
    }

    val filteredEntries = remember(scopedEntries, statusFilter) {
        scopedEntries.filter { entry ->
            when (entry) {
                is UnifiedActivityEntry.EObs -> when (statusFilter) {
                    "OPEN" -> entry.obs.status.equals("Open", true) || entry.obs.status.isBlank()
                    "IN_PROGRESS" -> entry.obs.status.equals("In Progress", true)
                    "CLOSED" -> entry.obs.status.equals("Closed", true)
                    else -> true
                }
                is UnifiedActivityEntry.Lsr -> {
                    val norm = entry.finding.status.uppercase()
                    when (statusFilter) {
                        "OPEN" -> norm == "OPEN" || norm == "REOPENED"
                        "IN_PROGRESS" -> norm == "ACTION_SUBMITTED" || norm == "IN_REVIEW" || norm == "IN_PROGRESS"
                        "CLOSED" -> norm == "CLOSED"
                        else -> true
                    }
                }
            }
        }
    }

    val openCount = remember(scopedEntries) {
        scopedEntries.count {
            when (it) {
                is UnifiedActivityEntry.EObs -> it.obs.status.equals("Open", true) || it.obs.status.isBlank()
                is UnifiedActivityEntry.Lsr -> it.finding.status.equals("OPEN", true) || it.finding.status.equals("REOPENED", true)
            }
        }
    }
    val inProgressCount = remember(scopedEntries) {
        scopedEntries.count {
            when (it) {
                is UnifiedActivityEntry.EObs -> it.obs.status.equals("In Progress", true)
                is UnifiedActivityEntry.Lsr -> it.finding.status.equals("ACTION_SUBMITTED", true) ||
                    it.finding.status.equals("IN_REVIEW", true) ||
                    it.finding.status.equals("IN_PROGRESS", true)
            }
        }
    }
    val closedCount = remember(scopedEntries) {
        scopedEntries.count {
            when (it) {
                is UnifiedActivityEntry.EObs -> it.obs.status.equals("Closed", true)
                is UnifiedActivityEntry.Lsr -> it.finding.status.equals("CLOSED", true)
            }
        }
    }

    val resolvedUsers = remember(teamRoster, observations, findings) {
        (teamRoster.map { it.name } +
            observations.flatMap { listOf(it.reportedBy, it.assignedTo) } +
            findings.flatMap { listOf(it.inspectorName, it.assignedPicName) })
            .map { it.trim() }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val resolvedCompanies = remember(availableCompanies, observations, findings) {
        (availableCompanies +
            observations.map { it.generalContractor } +
            findings.map { it.company })
            .map { it.trim() }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val resolvedLocations = remember(availableLocations, observations, findings) {
        (availableLocations +
            observations.map { it.location } +
            findings.map { it.area })
            .map { it.trim() }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val resolvedTypes = remember(observations, findings) {
        (observations.map { it.typeOfHazard } + findings.map { it.category })
            .map { it.trim() }.filter { it.isNotBlank() }.distinct().sorted()
    }

    val activityScopeTitle = when (activityScope) {
        "MY_RESPONSIBILITY" -> if (isId) "Tanggung Jawab Saya" else "My Responsibility"
        "MY_COMPANY" -> if (isId) "Perusahaan Saya" else "My Company"
        "MY_SUBMISSION" -> if (isId) "Laporan Saya" else "My Submission"
        else -> if (isId) "Semua Isu" else "All Issues"
    }

    val activeFilterBadgeCount = filterCriteria.activeCount +
        (if (searchQuery.isNotBlank()) 1 else 0) +
        (if (primaryScopeFilter != "ALL") 1 else 0)
    val hasAdvancedFilter = activeFilterBadgeCount > 0

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Row 1: Activity Scope Dropdown (Default: My Responsibility) + Count (Left) & Refresh + Filter (Right)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Surface(
                    onClick = { activityScopeExpanded = true },
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Transparent
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp)
                    ) {
                        Text(
                            text = activityScopeTitle,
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
                                text = "${filteredEntries.size}",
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
                    expanded = activityScopeExpanded,
                    onDismissRequest = { activityScopeExpanded = false }
                ) {
                    val scopeOptions = listOf(
                        Triple("MY_RESPONSIBILITY", if (isId) "Tanggung Jawab Saya" else "My Responsibility", Pair(Icons.Default.VerifiedUser, myRespCount)),
                        Triple("ALL", if (isId) "Semua Isu" else "All Issues", Pair(Icons.Default.Public, allScopeCount)),
                        Triple("MY_COMPANY", if (isId) "Perusahaan Saya" else "My Company", Pair(Icons.Default.Business, myCompanyCount)),
                        Triple("MY_SUBMISSION", if (isId) "Laporan Saya" else "My Submission", Pair(Icons.AutoMirrored.Outlined.FactCheck, mySubmissionCount))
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
                                        fontWeight = if (activityScope == key) FontWeight.Bold else FontWeight.Medium,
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
                                    tint = if (activityScope == key) BrandEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                activityScope = key
                                activityScopeExpanded = false
                            }
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = onRefresh,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                BadgedBox(
                    badge = {
                        if (activeFilterBadgeCount > 0) {
                            Badge(containerColor = DangerRed, contentColor = Color.White) {
                                Text(
                                    text = "$activeFilterBadgeCount",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                ) {
                    Surface(
                        onClick = { showFilterSheet = true },
                        shape = CircleShape,
                        color = if (hasAdvancedFilter) DarkNavySurface else BrandEmerald,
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

        if (pendingEObsCount > 0) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                color = AmberGold.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isId) "$pendingEObsCount observasi menunggu sinkronisasi" else "$pendingEObsCount queued offline",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AmberGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onFlushEObsOutbox) {
                        Text(AppStrings.get("feed_sync_now", language), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Row 3: Exactly 4 Clean Status Pills (All Record | Open | In Progress | Close)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            @Composable
            fun ActivityPill(
                label: String,
                selected: Boolean,
                dotColor: Color? = null,
                onClick: () -> Unit
            ) {
                Surface(
                    onClick = onClick,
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

            ActivityPill(
                label = "ALL RECORD (${scopedEntries.size})",
                selected = statusFilter == "ALL",
                onClick = { statusFilter = "ALL" }
            )
            ActivityPill(
                label = "OPEN ($openCount)",
                selected = statusFilter == "OPEN",
                dotColor = DangerRed,
                onClick = { statusFilter = if (statusFilter == "OPEN") "ALL" else "OPEN" }
            )
            ActivityPill(
                label = "IN PROGRESS ($inProgressCount)",
                selected = statusFilter == "IN_PROGRESS",
                dotColor = AmberGold,
                onClick = { statusFilter = if (statusFilter == "IN_PROGRESS") "ALL" else "IN_PROGRESS" }
            )
            ActivityPill(
                label = "CLOSE ($closedCount)",
                selected = statusFilter == "CLOSED",
                dotColor = BrandEmerald,
                onClick = { statusFilter = if (statusFilter == "CLOSED") "ALL" else "CLOSED" }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        val listState = rememberLazyListState()
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (filteredEntries.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = BrandEmerald.copy(alpha = 0.14f),
                                modifier = Modifier.size(56.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = BrandEmerald,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (isId) "Belum Ada Isu Sesuai Filter" else "No Matching Issues",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = if (isId)
                                    "Semua isu yang sesuai filter atau tanggung jawab Anda akan tampil di sini."
                                else
                                    "All safety issues matching your filter or responsibility will appear here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(
                        items = filteredEntries,
                        key = { it.uniqueKey }
                    ) { entry ->
                        when (entry) {
                            is UnifiedActivityEntry.EObs -> EObsObservationCard(
                                gatewayConfig = gatewayConfig,
                                eobsToken = eobsToken,
                                obs = entry.obs,
                                showSourceBadge = false,
                                onClick = { onOpenObservationDetail(entry.obs) }
                            )
                            is UnifiedActivityEntry.Lsr -> EnterpriseFindingCard(
                                language = language,
                                finding = entry.finding,
                                showSourceBadge = false,
                                onClick = { onOpenFindingDetail(entry.finding) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        ActivityFilterBottomSheet(
            language = language,
            currentCriteria = filterCriteria,
            availableUsers = resolvedUsers,
            availableLsrTypes = resolvedTypes,
            availableCompanies = resolvedCompanies,
            availableLocations = resolvedLocations,
            onApply = onFilterCriteriaChange,
            onDismiss = { showFilterSheet = false },
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            searchPlaceholder = if (isId) "Cari observasi, temuan, area, atau PIC..." else "Search observation, finding, area, or PIC...",
            primaryScopeFilter = primaryScopeFilter,
            onPrimaryScopeFilterChange = onPrimaryScopeFilterChange
        )
    }
}

internal fun parseEObsTimestampMs(obs: EObsObservationEntity): Long {
    val candidates = listOf(obs.timestampText, obs.dateText)
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd HH:mm:ss",
        "yyyy-MM-dd HH:mm",
        "yyyy-MM-dd",
        "dd MMM yyyy, HH:mm",
        "dd MMM yyyy"
    )
    for (raw in candidates) {
        val text = raw.trim()
        if (text.isBlank()) continue
        text.toLongOrNull()?.let { return it }
        for (pattern in patterns) {
            runCatching {
                SimpleDateFormat(pattern, Locale.US).parse(text)?.time
            }.getOrNull()?.let { return it }
        }
    }
    return obs.updatedAt
}
