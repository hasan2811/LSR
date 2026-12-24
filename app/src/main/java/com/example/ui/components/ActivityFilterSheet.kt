package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ActivityFilterCriteria
import com.example.data.AppLanguage
import com.example.data.AppStrings
import com.example.data.DateRangeFilter
import com.example.ui.theme.DarkNavySurface
import com.example.ui.theme.SafetyBlue
import com.example.ui.theme.SafetyTeal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun formatCustomDateRangeLabel(
    startMs: Long?,
    endMs: Long?,
    fallback: String
): String {
    if (startMs == null && endMs == null) return fallback
    val fmt = SimpleDateFormat("dd MMM yy", Locale.getDefault())
    val s = startMs?.let { fmt.format(Date(it)) } ?: "..."
    val e = endMs?.let { fmt.format(Date(it)) } ?: s
    return if (s == e) s else "$s - $e"
}

@Composable
fun SleekSearchFilterBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    activeFilterCount: Int,
    onOpenFilterSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                1.dp,
                if (query.isNotBlank()) SafetyBlue.copy(alpha = 0.6f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
            ),
            shadowElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = if (query.isNotBlank()) SafetyBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = placeholder,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(SafetyBlue),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .clickable { onQueryChange("") }
                    )
                }
            }
        }

        // High-Contrast Obsidian/Navy Filter Settings Button
        BadgedBox(
            badge = {
                if (activeFilterCount > 0) {
                    Badge(containerColor = SafetyTeal, contentColor = Color.White) {
                        Text(
                            text = activeFilterCount.toString(),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        ) {
            Surface(
                onClick = onOpenFilterSheet,
                shape = RoundedCornerShape(16.dp),
                color = if (activeFilterCount > 0) DarkNavySurface else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (activeFilterCount > 0) DarkNavySurface else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                ),
                shadowElevation = 2.dp,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = AppStrings.get("filter_sheet_title", AppLanguage.ID),
                        tint = if (activeFilterCount > 0) Color.White else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun ActiveFilterSummaryStrip(
    language: AppLanguage,
    criteria: ActivityFilterCriteria,
    onUpdate: (ActivityFilterCriteria) -> Unit,
    onResetAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (criteria.activeCount == 0) return

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (criteria.dateRange != DateRangeFilter.ALL) {
            val dateLabel = when (criteria.dateRange) {
                DateRangeFilter.TODAY -> AppStrings.get("filter_date_today", language)
                DateRangeFilter.LAST_7_DAYS -> AppStrings.get("filter_date_7d", language)
                DateRangeFilter.LAST_30_DAYS -> AppStrings.get("filter_date_30d", language)
                DateRangeFilter.CUSTOM -> formatCustomDateRangeLabel(
                    criteria.customStartDateMs,
                    criteria.customEndDateMs,
                    AppStrings.get("filter_date_custom", language)
                )
                else -> ""
            }
            ActivePill(label = "📅 $dateLabel") {
                onUpdate(
                    criteria.copy(
                        dateRange = DateRangeFilter.ALL,
                        customStartDateMs = null,
                        customEndDateMs = null
                    )
                )
            }
        }
        if (criteria.userName.isNotBlank()) {
            ActivePill(label = "👤 ${criteria.userName}") {
                onUpdate(criteria.copy(userName = ""))
            }
        }
        if (criteria.lsrType.isNotBlank()) {
            ActivePill(label = "🛡️ ${criteria.lsrType}") {
                onUpdate(criteria.copy(lsrType = ""))
            }
        }
        if (criteria.company.isNotBlank()) {
            ActivePill(label = "🏢 ${criteria.company}") {
                onUpdate(criteria.copy(company = ""))
            }
        }
        if (criteria.location.isNotBlank()) {
            ActivePill(label = "📍 ${criteria.location}") {
                onUpdate(criteria.copy(location = ""))
            }
        }
        TextButton(
            onClick = onResetAll,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text(
                text = AppStrings.get("filter_reset_btn", language),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = SafetyBlue
            )
        }
    }
}

@Composable
private fun ActivePill(label: String, onRemove: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = DarkNavySurface,
        modifier = Modifier.clickable { onRemove() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Remove",
                tint = Color(0xFF94A3B8),
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityFilterBottomSheet(
    language: AppLanguage,
    currentCriteria: ActivityFilterCriteria,
    availableUsers: List<String>,
    availableLsrTypes: List<String>,
    availableCompanies: List<String>,
    availableLocations: List<String>,
    onApply: (ActivityFilterCriteria) -> Unit,
    onDismiss: () -> Unit,
    searchQuery: String = "",
    onSearchQueryChange: ((String) -> Unit)? = null,
    searchPlaceholder: String = AppStrings.get("feed_search_placeholder", language),
    primaryScopeFilter: String? = null,
    onPrimaryScopeFilterChange: ((String) -> Unit)? = null
) {
    val isId = language == AppLanguage.ID
    var draft by remember(currentCriteria) { mutableStateOf(currentCriteria) }
    var draftSearch by remember(searchQuery) { mutableStateOf(searchQuery) }
    var draftScope by remember(primaryScopeFilter) { mutableStateOf(primaryScopeFilter ?: "ALL") }
    var showDateRangePicker by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val totalDraftCount = draft.activeCount +
        (if (draftSearch.isNotBlank()) 1 else 0) +
        (if (onPrimaryScopeFilterChange != null && draftScope != "ALL") 1 else 0)
    val allLabel = AppStrings.get("filter_all", language)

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
            // Header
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
                            text = AppStrings.get("filter_sheet_title", language),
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
                if (onSearchQueryChange != null) {
                    OutlinedTextField(
                        value = draftSearch,
                        onValueChange = { draftSearch = it },
                        placeholder = { Text(searchPlaceholder, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (draftSearch.isNotEmpty()) {
                                IconButton(onClick = { draftSearch = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // 0. Module / Scope Dropdown
                if (onPrimaryScopeFilterChange != null) {
                    val scopeOptions = remember(isId) {
                        listOf(
                            SleekPickerOption("ALL", if (isId) "Semua (e.Obs & LSR)" else "All (e.Obs & LSR)"),
                            SleekPickerOption("EOBS", "e.Obs"),
                            SleekPickerOption("LSR", "LSR"),
                            SleekPickerOption("NEARMISS", "Nearmiss (NM)")
                        )
                    }
                    SleekDropdownField(
                        label = if (isId) "Scope / Modul" else "Scope / Module",
                        value = draftScope,
                        options = scopeOptions,
                        onValueChange = { draftScope = it },
                        leadingIcon = Icons.Default.FilterList,
                        accentColor = SafetyTeal,
                        searchable = false
                    )
                }

                // 1. Date Range Dropdown + Calendar Picker Action
                val customLabelText = if (draft.dateRange == DateRangeFilter.CUSTOM) {
                    formatCustomDateRangeLabel(
                        draft.customStartDateMs,
                        draft.customEndDateMs,
                        AppStrings.get("filter_date_custom", language)
                    )
                } else {
                    AppStrings.get("filter_date_custom", language)
                }
                val dateDropdownOptions = remember(language, customLabelText) {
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
                        value = draft.dateRange.name,
                        options = dateDropdownOptions,
                        onValueChange = { picked ->
                            if (picked == DateRangeFilter.CUSTOM.name) {
                                showDateRangePicker = true
                            } else {
                                val mode = runCatching { DateRangeFilter.valueOf(picked) }
                                    .getOrDefault(DateRangeFilter.ALL)
                                draft = draft.copy(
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
                        color = if (draft.dateRange == DateRangeFilter.CUSTOM) SafetyBlue else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(
                            1.dp,
                            if (draft.dateRange == DateRangeFilter.CUSTOM) SafetyBlue else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier.size(50.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = AppStrings.get("filter_date_pick_range", language),
                                tint = if (draft.dateRange == DateRangeFilter.CUSTOM) Color.White else SafetyBlue,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }

                // 2. User / Inspector / PIC Dropdown
                if (availableUsers.isNotEmpty()) {
                    val userOptions = remember(availableUsers, allLabel) {
                        listOf(SleekPickerOption("__ALL__", allLabel)) +
                            availableUsers.map { SleekPickerOption(it, it) }
                    }
                    SleekDropdownField(
                        label = AppStrings.get("filter_user_label", language),
                        value = draft.userName.ifBlank { "__ALL__" },
                        options = userOptions,
                        onValueChange = { picked ->
                            draft = draft.copy(userName = if (picked == "__ALL__") "" else picked)
                        },
                        leadingIcon = Icons.Default.Person,
                        accentColor = SafetyBlue,
                        searchable = availableUsers.size > 6
                    )
                }

                // 3. LSR Rule Type Dropdown
                if (availableLsrTypes.isNotEmpty()) {
                    val lsrOptions = remember(availableLsrTypes, allLabel) {
                        listOf(SleekPickerOption("__ALL__", allLabel)) +
                            availableLsrTypes.map { SleekPickerOption(it, it) }
                    }
                    SleekDropdownField(
                        label = AppStrings.get("filter_lsr_label", language),
                        value = draft.lsrType.ifBlank { "__ALL__" },
                        options = lsrOptions,
                        onValueChange = { picked ->
                            draft = draft.copy(lsrType = if (picked == "__ALL__") "" else picked)
                        },
                        leadingIcon = Icons.Default.Security,
                        accentColor = SafetyBlue,
                        searchable = availableLsrTypes.size > 6
                    )
                }

                // 4. Company Dropdown
                if (availableCompanies.isNotEmpty()) {
                    val companyOptions = remember(availableCompanies, allLabel) {
                        listOf(SleekPickerOption("__ALL__", allLabel)) +
                            availableCompanies.map { SleekPickerOption(it, it) }
                    }
                    SleekDropdownField(
                        label = AppStrings.get("filter_company_label", language),
                        value = draft.company.ifBlank { "__ALL__" },
                        options = companyOptions,
                        onValueChange = { picked ->
                            draft = draft.copy(company = if (picked == "__ALL__") "" else picked)
                        },
                        leadingIcon = Icons.Default.Business,
                        accentColor = SafetyBlue,
                        searchable = availableCompanies.size > 6
                    )
                }

                // 5. Location Dropdown
                if (availableLocations.isNotEmpty()) {
                    val locationOptions = remember(availableLocations, allLabel) {
                        listOf(SleekPickerOption("__ALL__", allLabel)) +
                            availableLocations.map { SleekPickerOption(it, it) }
                    }
                    SleekDropdownField(
                        label = AppStrings.get("filter_location_label", language),
                        value = draft.location.ifBlank { "__ALL__" },
                        options = locationOptions,
                        onValueChange = { picked ->
                            draft = draft.copy(location = if (picked == "__ALL__") "" else picked)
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
                        draft = ActivityFilterCriteria()
                        draftSearch = ""
                        draftScope = "ALL"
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
                    onClick = {
                        onSearchQueryChange?.invoke(draftSearch)
                        onPrimaryScopeFilterChange?.invoke(draftScope)
                        onApply(draft)
                        onDismiss()
                    },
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
            initialStartMs = draft.customStartDateMs,
            initialEndMs = draft.customEndDateMs,
            onDismiss = { showDateRangePicker = false },
            onConfirm = { startMs, endMs ->
                draft = draft.copy(
                    dateRange = DateRangeFilter.CUSTOM,
                    customStartDateMs = startMs,
                    customEndDateMs = endMs
                )
                showDateRangePicker = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityDateRangePickerDialog(
    language: AppLanguage,
    initialStartMs: Long?,
    initialEndMs: Long?,
    onDismiss: () -> Unit,
    onConfirm: (startMs: Long, endMs: Long) -> Unit
) {
    val isId = language == AppLanguage.ID
    val pickerState = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initialStartMs,
        initialSelectedEndDateMillis = initialEndMs?.let { it - 86_399_999L }?.coerceAtLeast(initialStartMs ?: 0L)
    )
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val start = pickerState.selectedStartDateMillis ?: return@TextButton
                    val endRaw = pickerState.selectedEndDateMillis ?: start
                    val minDate = minOf(start, endRaw)
                    val maxDateEndOfDay = maxOf(start, endRaw) + 86_399_999L
                    onConfirm(minDate, maxDateEndOfDay)
                },
                enabled = pickerState.selectedStartDateMillis != null
            ) {
                Text(
                    text = AppStrings.get("filter_apply_btn", language),
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(AppStrings.get("cancel_btn", language))
            }
        }
    ) {
        DateRangePicker(
            state = pickerState,
            showModeToggle = false,
            title = {
                Text(
                    text = AppStrings.get("filter_date_pick_range", language),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 6.dp)
                )
            },
            headline = {
                val startText = pickerState.selectedStartDateMillis?.let { dateFmt.format(Date(it)) }
                    ?: (if (isId) "Tanggal Mulai" else "Start Date")
                val endText = pickerState.selectedEndDateMillis?.let { dateFmt.format(Date(it)) }
                    ?: (if (isId) "Tanggal Akhir" else "End Date")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (pickerState.selectedStartDateMillis != null) SafetyBlue.copy(alpha = 0.12f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(
                            1.dp,
                            if (pickerState.selectedStartDateMillis != null) SafetyBlue.copy(alpha = 0.4f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = startText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (pickerState.selectedStartDateMillis != null) SafetyBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                    Text(
                        text = "–",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (pickerState.selectedEndDateMillis != null) SafetyBlue.copy(alpha = 0.12f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(
                            1.dp,
                            if (pickerState.selectedEndDateMillis != null) SafetyBlue.copy(alpha = 0.4f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = endText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (pickerState.selectedEndDateMillis != null) SafetyBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(450.dp)
        )
    }
}
