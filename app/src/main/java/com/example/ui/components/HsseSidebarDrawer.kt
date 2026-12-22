package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.AppNavTab
import com.example.ui.SettingsSection
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HsseSidebarDrawerContent(
    language: AppLanguage,
    currentUser: UserProfile?,
    inspectorName: String,
    companyName: String,
    inspectorRole: String,
    activeProject: FirestoreProject?,
    currentTab: AppNavTab,
    openFindingsCount: Int,
    openEObsCount: Int,
    checklistCount: Int,
    themeMode: AppThemeMode,
    onCloseDrawer: () -> Unit,
    onSelectActivity: () -> Unit,
    onSelectDashboard: () -> Unit,
    onSelectLsrRecap: () -> Unit,
    onOpenEObsTracker: () -> Unit,
    onSelectVerifyIntegrity: () -> Unit = {},
    onStartLsrForm: () -> Unit,
    onStartEObsForm: () -> Unit,
    onOpenProjectDialog: () -> Unit,
    onOpenSettingsSection: (SettingsSection) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onToggleLanguage: () -> Unit,
    onOpenGasGuide: () -> Unit,
    onSignOut: () -> Unit
) {
    val isId = language == AppLanguage.ID
    val displayName = currentUser?.displayName?.ifBlank { inspectorName } ?: inspectorName.ifBlank { "Inspector" }
    val displayRole = currentUser?.role?.ifBlank { inspectorRole } ?: inspectorRole.ifBlank { "HSE Inspector" }
    val displayCompany = currentUser?.company?.ifBlank { companyName } ?: companyName.ifBlank { "HSSE Tech" }
    val isDemo = currentUser?.uid?.startsWith("demo_") == true
    val initials = displayName.split(" ").filter { it.isNotBlank() }.take(2)
        .joinToString("") { it.take(1).uppercase() }.ifBlank { "HS" }

    ModalDrawerSheet(
        modifier = Modifier.widthIn(min = 290.dp, max = 330.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
        ) {
            // Rich User & Workspace Profile Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(DarkNavySurface, Color(0xFF1E293B))
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HseBrandBadge(containerSize = 32.dp, logoSize = 20.dp)
                            Text(
                                text = "HSSE Tech",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                color = Color.White
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isDemo) BrandEmerald.copy(alpha = 0.24f) else SafetyBlue.copy(alpha = 0.24f),
                            border = BorderStroke(1.dp, (if (isDemo) BrandEmeraldLight else SafetyBlue).copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = if (isDemo) "DEMO MODE" else "CLOUD",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.clickable { onOpenSettingsSection(SettingsSection.PROFILE) }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(BrandEmerald),
                            contentAlignment = Alignment.Center
                        ) {
                            val photoUrl = currentUser?.photoUrl
                            if (!photoUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = photoUrl,
                                    contentDescription = displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = initials,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.sp
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$displayRole • $displayCompany",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = currentUser?.email.orEmpty(),
                                fontSize = 10.sp,
                                color = BrandEmeraldLight,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        onClick = onOpenProjectDialog,
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.09f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.FolderSpecial, contentDescription = null, tint = BrandEmeraldLight, modifier = Modifier.size(16.dp))
                                Text(
                                    text = activeProject?.name ?: (if (isId) "Workspace Default" else "Default Workspace"),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = if (isId) "Ganti" else "Switch",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = BrandEmeraldLight
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Section 1: Menu (Short & Clean)
            SidebarSectionTitle(AppStrings.get("sidebar_modules", language))
            val totalOpenIssues = openFindingsCount + openEObsCount
            SidebarMenuItem(
                icon = Icons.Outlined.DynamicFeed,
                label = AppStrings.get("tab_feed", language),
                badgeText = if (totalOpenIssues > 0) "$totalOpenIssues" else null,
                selected = currentTab == AppNavTab.FEED,
                accentColor = BrandEmerald,
                onClick = onSelectActivity
            )
            SidebarMenuItem(
                icon = Icons.Outlined.Dashboard,
                label = AppStrings.get("tab_dashboard", language),
                selected = currentTab == AppNavTab.DASHBOARD,
                accentColor = SafetyBlue,
                onClick = onSelectDashboard
            )
            SidebarMenuItem(
                icon = Icons.Outlined.Shield,
                label = AppStrings.get("nav_lsr_recap", language),
                selected = currentTab == AppNavTab.LSR_RECAP,
                accentColor = SafetyBlue,
                onClick = onSelectLsrRecap
            )
            SidebarMenuItem(
                icon = Icons.Outlined.Analytics,
                label = AppStrings.get("nav_tracker", language),
                selected = currentTab == AppNavTab.TRACKER,
                accentColor = BrandEmerald,
                onClick = onOpenEObsTracker
            )
            SidebarMenuItem(
                icon = Icons.Outlined.VerifiedUser,
                label = AppStrings.get("verify_integrity_btn", language),
                selected = currentTab == AppNavTab.INTEGRITY,
                accentColor = BrandEmerald,
                onClick = onSelectVerifyIntegrity
            )
            SidebarMenuItem(
                icon = Icons.Outlined.AddCircleOutline,
                label = AppStrings.get("form_eobs_btn", language),
                accentColor = BrandEmerald,
                onClick = onStartEObsForm
            )
            SidebarMenuItem(
                icon = Icons.Outlined.AssignmentTurnedIn,
                label = AppStrings.get("form_lsr_btn", language),
                accentColor = SafetyBlue,
                onClick = onStartLsrForm
            )

            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Section 2: Settings
            SidebarSectionTitle(AppStrings.get("sidebar_settings", language))
            SidebarMenuItem(
                icon = Icons.Outlined.ManageAccounts,
                label = AppStrings.get("profile_menu_profile", language),
                onClick = { onOpenSettingsSection(SettingsSection.PROFILE) }
            )
            SidebarMenuItem(
                icon = Icons.Outlined.Checklist,
                label = if (isId) "Modul LSR" else "Modules",
                badgeText = "$checklistCount",
                onClick = { onOpenSettingsSection(SettingsSection.MODULES) }
            )
            SidebarMenuItem(
                icon = Icons.Outlined.CloudSync,
                label = "Cloud Sync",
                badgeText = "CF/GAS",
                onClick = { onOpenSettingsSection(SettingsSection.CLOUD) }
            )
            SidebarMenuItem(
                icon = Icons.Outlined.NotificationsActive,
                label = if (isId) "Notifikasi" else "Alerts",
                onClick = { onOpenSettingsSection(SettingsSection.NOTIFICATIONS) }
            )

            // Quick Theme & Language Controls inside Sidebar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        AppThemeMode.SYSTEM to AppStrings.get("theme_system", language),
                        AppThemeMode.LIGHT to AppStrings.get("theme_light", language),
                        AppThemeMode.DARK to AppStrings.get("theme_dark", language)
                    ).forEach { (mode, label) ->
                        val active = themeMode == mode
                        FilterChip(
                            selected = active,
                            onClick = { onThemeModeChange(mode) },
                            label = { Text(label, fontSize = 10.sp, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedButton(
                    onClick = onToggleLanguage,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isId) "Bahasa: ID 🇮🇩" else "Language: EN 🇬🇧",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Section 3: Support & Account
            SidebarSectionTitle(AppStrings.get("sidebar_support", language))
            SidebarMenuItem(
                icon = Icons.AutoMirrored.Filled.MenuBook,
                label = if (isId) "Panduan GAS" else "GAS Guide",
                onClick = onOpenGasGuide
            )
            SidebarMenuItem(
                icon = Icons.AutoMirrored.Filled.HelpOutline,
                label = AppStrings.get("profile_menu_support", language),
                onClick = { onOpenSettingsSection(SettingsSection.SUPPORT) }
            )
            SidebarMenuItem(
                icon = Icons.Outlined.Info,
                label = if (isId) "Tentang" else "About",
                onClick = { onOpenSettingsSection(SettingsSection.ABOUT) }
            )
            SidebarMenuItem(
                icon = Icons.AutoMirrored.Filled.Logout,
                label = AppStrings.get("profile_menu_logout", language),
                accentColor = DangerRed,
                onClick = onSignOut
            )
            Spacer(modifier = Modifier.height(6.dp))
            TextButton(
                onClick = onCloseDrawer,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(if (isId) "Tutup Menu" else "Close Menu", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SidebarSectionTitle(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.7.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)
    )
}

@Composable
private fun SidebarMenuItem(
    icon: ImageVector,
    label: String,
    badgeText: String? = null,
    selected: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit
) {
    NavigationDrawerItem(
        icon = { Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp)) },
        label = {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        badge = badgeText?.let {
            {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accentColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = it,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        },
        selected = selected,
        onClick = onClick,
        colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = accentColor.copy(alpha = 0.13f),
            selectedIconColor = accentColor,
            selectedTextColor = accentColor,
            unselectedIconColor = if (accentColor == DangerRed) DangerRed else MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = if (accentColor == DangerRed) DangerRed else MaterialTheme.colorScheme.onSurface
        ),
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsQuickSheet(
    language: AppLanguage,
    notifications: List<AppNotification>,
    unreadCount: Int,
    onMarkRead: (Int) -> Unit,
    onMarkAllRead: () -> Unit,
    onOpenInFeed: (AppNotification) -> Unit,
    onDismiss: () -> Unit
) {
    val isId = language == AppLanguage.ID
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = AppStrings.get("notifications_title", language),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = if (unreadCount > 0)
                            (if (isId) "$unreadCount notifikasi belum dibaca" else "$unreadCount unread notifications")
                        else
                            (if (isId) "Semua notifikasi telah dibaca" else "All caught up"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (unreadCount > 0) {
                    TextButton(onClick = onMarkAllRead) {
                        Text(AppStrings.get("mark_all_read", language), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (notifications.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Outlined.NotificationsOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(36.dp))
                    Text(AppStrings.get("no_notifications", language), fontWeight = FontWeight.Bold)
                    Text(
                        AppStrings.get("no_notifications_desc", language),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(notifications.take(20), key = { it.id }) { notif ->
                        val dateStr = SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(Date(notif.timestamp))
                        Surface(
                            onClick = {
                                if (!notif.isRead) onMarkRead(notif.id)
                                onOpenInFeed(notif)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (notif.isRead) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f) else BrandEmerald.copy(alpha = 0.1f),
                            border = BorderStroke(
                                1.dp,
                                if (notif.isRead) MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f) else BrandEmerald.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 4.dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (notif.isRead) Color.Transparent else BrandEmerald)
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(notif.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(notif.message, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(dateStr, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
