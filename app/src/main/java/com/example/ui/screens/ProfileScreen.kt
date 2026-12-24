package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.components.CameraXCaptureDialog
import com.example.ui.components.ComplianceLinks
import com.example.ui.theme.*
import java.io.File

@Composable
fun ProfileAccountContent(
    language: AppLanguage,
    inspectorName: String,
    companyName: String,
    inspectorRole: String,
    inspectorCert: String,
    currentUser: UserProfile?,
    onSaveProfile: (company: String, role: String, cert: String) -> Unit,
    onUpdateProfilePhoto: (CapturedEvidenceResult) -> Unit = {},
    onOpenAuthDialog: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: (
        currentPassword: String?,
        onSuccess: () -> Unit,
        onRequiresReauth: (String) -> Unit,
        onError: (String) -> Unit
    ) -> Unit = { _, _, _, _ -> }
) {
    val context = LocalContext.current
    val isId = language == AppLanguage.ID
    var inputCompany by remember(companyName) { mutableStateOf(companyName) }
    var inputRole by remember(inspectorRole) { mutableStateOf(inspectorRole) }
    var inputCert by remember(inspectorCert) { mutableStateOf(inspectorCert) }

    var showProfileCamera by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var deletePassword by remember { mutableStateOf("") }
    var deletePasswordVisible by remember { mutableStateOf(false) }
    var requirePasswordField by remember { mutableStateOf(false) }
    var isDeletingAccount by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }

    if (showProfileCamera) {
        CameraXCaptureDialog(
            recordId = "PROFILE_${currentUser?.uid ?: "USER"}",
            statusLabel = "PROFILE_PHOTO",
            entryFlag = "ON_TIME",
            onDismiss = { showProfileCamera = false },
            onCaptured = { captured ->
                onUpdateProfilePhoto(captured)
                showProfileCamera = false
            }
        )
    }

    val resolvedDisplayName = currentUser?.displayName?.ifBlank { inspectorName.ifBlank { "Inspector HSE" } }
        ?: inspectorName.ifBlank { "Inspector HSE" }
    val avatarInitials = resolvedDisplayName.split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.take(1).uppercase() }
        .ifBlank { "HS" }
    val normalizedPhoto = EObsRepository.normalizeLh3Url(currentUser?.photoUrl.orEmpty())

    // Clean Portal-Neutral Account & Profile Photo Card
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, BrandEmerald.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (currentUser != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clickable { showProfileCamera = true }
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = BrandEmerald,
                            border = BorderStroke(2.dp, BrandEmerald.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxSize()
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
                                        contentDescription = resolvedDisplayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Text(
                                        text = avatarInitials,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.5.dp, BrandEmerald),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(24.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.CameraAlt,
                                    contentDescription = AppStrings.get("change_photo_btn", language),
                                    tint = BrandEmerald,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = resolvedDisplayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (currentUser.email.isNotBlank()) {
                            Text(
                                text = currentUser.email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "${inputRole.ifBlank { "HSE Lead" }} • ${inputCompany.ifBlank { "Operations" }}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = BrandEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedButton(
                    onClick = { showProfileCamera = true },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, BrandEmerald.copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandEmerald),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = AppStrings.get("change_photo_btn", language),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenAuthDialog,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.SwitchAccount, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isId) "Ganti Akun" else "Switch Account",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }

                    Button(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isId) "Keluar" else "Sign Out",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = AppStrings.get("not_logged_in_title", language),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = AppStrings.get("not_logged_in_desc", language),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = onOpenAuthDialog,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SafetyBlue),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(AppStrings.get("open_auth_btn", language), fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // Inspector Profile Edit Card
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        elevation = CardDefaults.cardElevation(2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = AppStrings.get("inspector_profile_section", language),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = inputCompany,
                onValueChange = { inputCompany = it },
                label = { Text(AppStrings.get("company_label", language)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = inputRole,
                onValueChange = { inputRole = it },
                label = { Text(AppStrings.get("role_label", language)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = inputCert,
                onValueChange = { inputCert = it },
                label = { Text(AppStrings.get("cert_label", language)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = { onSaveProfile(inputCompany, inputRole, inputCert) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SafetyBlue),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(AppStrings.get("save_profile_btn", language), fontWeight = FontWeight.Bold)
            }
        }
    }

    if (currentUser != null) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = DangerRed.copy(alpha = 0.06f)),
            border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, tint = DangerRed, modifier = Modifier.size(20.dp))
                    Text(
                        text = AppStrings.get("delete_account_section", language),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = DangerRed
                    )
                }
                Text(
                    text = AppStrings.get("delete_account_desc", language),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = {
                        deleteError = null
                        deletePassword = ""
                        requirePasswordField = false
                        showDeleteConfirm = true
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                    border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.PersonRemove, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(AppStrings.get("delete_account_btn", language), fontWeight = FontWeight.Bold)
                }
                TextButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, ComplianceLinks.ACCOUNT_DELETION_URL.toUri()))
                        }
                    },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp), tint = SafetyBlue)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = AppStrings.get("delete_account_web_btn", language),
                        fontSize = 12.sp,
                        color = SafetyBlue
                    )
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { if (!isDeletingAccount) showDeleteConfirm = false },
            icon = { Icon(Icons.Default.WarningAmber, contentDescription = null, tint = DangerRed) },
            title = {
                Text(
                    text = AppStrings.get("delete_account_confirm_title", language),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = AppStrings.get("delete_account_confirm_desc", language),
                        style = MaterialTheme.typography.bodySmall
                    )
                    val isFirebaseAccount = currentUser != null &&
                        !currentUser.uid.startsWith("demo_") &&
                        !currentUser.uid.startsWith("gas_")
                    if (isFirebaseAccount && requirePasswordField) {
                        OutlinedTextField(
                            value = deletePassword,
                            onValueChange = {
                                deletePassword = it
                                deleteError = null
                            },
                            label = { Text(AppStrings.get("delete_account_password_label", language)) },
                            placeholder = { Text(AppStrings.get("delete_account_password_hint", language), fontSize = 12.sp) },
                            singleLine = true,
                            visualTransformation = if (deletePasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { deletePasswordVisible = !deletePasswordVisible }) {
                                    Icon(
                                        imageVector = if (deletePasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = null
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (!deleteError.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = DangerRed.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = deleteError.orEmpty(),
                                color = DangerRed,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isDeletingAccount = true
                        deleteError = null
                        onDeleteAccount(
                            deletePassword.takeIf { it.isNotBlank() },
                            {
                                isDeletingAccount = false
                                showDeleteConfirm = false
                            },
                            { msg ->
                                isDeletingAccount = false
                                requirePasswordField = true
                                deleteError = msg
                            },
                            { msg ->
                                isDeletingAccount = false
                                deleteError = msg
                            }
                        )
                    },
                    enabled = !isDeletingAccount,
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) {
                    if (isDeletingAccount) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(AppStrings.get("delete_account_btn", language), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    enabled = !isDeletingAccount
                ) {
                    Text(AppStrings.get("cancel_btn", language))
                }
            }
        )
    }
}
