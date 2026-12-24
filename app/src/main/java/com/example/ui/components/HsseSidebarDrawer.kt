package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HsseSidebarDrawerContent(
    language: AppLanguage,
    activeProject: FirestoreProject?,
    currentTab: AppNavTab,
    openFindingsCount: Int,
    openEObsCount: Int,
    currentUser: UserProfile? = null,
    inspectorName: String = "",
    inspectorRole: String = "",
    companyName: String = "",
    onCloseDrawer: () -> Unit,
    onSelectActivity: () -> Unit,
    onSelectDashboard: () -> Unit,
    onOpenSettingsSection: (SettingsSection) -> Unit,
    onOpenProfile: () -> Unit = { onOpenSettingsSection(SettingsSection.PROFILE) }
) {

    ModalDrawerSheet(
        modifier = Modifier.widthIn(min = 276.dp, max = 316.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            // Clean Sidebar Header: Transparent Logo + Active Project Name (Personal Workspace)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HseBrandLogo(size = 30.dp)
                    Text(
                        text = activeProject?.name?.takeIf { it.isNotBlank() } ?: "Workspace",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onCloseDrawer, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Clickable User Profile Card in Sidebar (Photo + Name + Role/Company, opens Profile photo & account)
            val displayName = currentUser?.displayName?.ifBlank { inspectorName.ifBlank { "Inspector HSE" } }
                ?: inspectorName.ifBlank { "Inspector HSE" }
            val displayRole = inspectorRole.ifBlank { currentUser?.role ?: "HSE Inspector" }
            val displayCompany = companyName.ifBlank { currentUser?.company ?: "" }
            val initials = displayName.split(" ")
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.take(1).uppercase() }
                .ifBlank { "HS" }
            val normalizedPhoto = EObsRepository.normalizeLh3Url(currentUser?.photoUrl.orEmpty())

            Surface(
                onClick = onOpenProfile,
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = BrandEmerald,
                        border = BorderStroke(1.5.dp, BrandEmerald.copy(alpha = 0.35f)),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (normalizedPhoto.isNotBlank()) {
                                val photoModel: Any = if (normalizedPhoto.startsWith("/")) {
                                    File(normalizedPhoto)
                                } else {
                                    normalizedPhoto
                                }
                                AsyncImage(
                                    model = photoModel,
                                    contentDescription = displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = initials,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = displayName,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = listOf(displayRole, displayCompany).filter { it.isNotBlank() }.joinToString(" • "),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Primary Workspace Destinations: Feed & Dashboard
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

            Spacer(modifier = Modifier.weight(1f))

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )

            // Bottom Footer: Settings & Support Guide (Logout lives in top-right profile menu)
            SidebarMenuItem(
                icon = Icons.Outlined.Settings,
                label = AppStrings.get("profile_menu_settings", language),
                selected = currentTab == AppNavTab.SETTINGS,
                accentColor = SafetyBlue,
                onClick = { onOpenSettingsSection(SettingsSection.HUB) }
            )
            SidebarMenuItem(
                icon = Icons.AutoMirrored.Filled.HelpOutline,
                label = AppStrings.get("sidebar_guide", language),
                onClick = { onOpenSettingsSection(SettingsSection.SUPPORT) }
            )
        }
    }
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
