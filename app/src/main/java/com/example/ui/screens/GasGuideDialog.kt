package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AppLanguage
import com.example.data.GoogleAppsScriptSnippet
import com.example.ui.theme.BrandEmerald
import com.example.ui.theme.DarkNavySurface
import com.example.ui.theme.SafetyBlue
import com.example.ui.theme.SafetyTeal

@Composable
fun GasGuideDialog(
    language: AppLanguage,
    onDismiss: () -> Unit,
    onCodeCopied: () -> Unit
) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    var savedFileMessage by remember { mutableStateOf<String?>(null) }

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(GoogleAppsScriptSnippet.CODE_GS.toByteArray(Charsets.UTF_8))
                } ?: error("OutputStream null")
            }.onSuccess {
                savedFileMessage = if (language == AppLanguage.ID) {
                    "File Code.gs v4.0 berhasil disimpan!"
                } else {
                    "Code.gs v4.0 saved successfully!"
                }
            }.onFailure {
                savedFileMessage = if (language == AppLanguage.ID) {
                    "Gagal menyimpan file Code.gs."
                } else {
                    "Failed to save Code.gs file."
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
                .padding(vertical = 12.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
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
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = SafetyBlue)
                            }
                        }
                        Column {
                            Text(
                                text = if (language == AppLanguage.ID) "Panduan Google Apps Script" else "Google Apps Script Guide",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (language == AppLanguage.ID) "v4.0 • Audit_Ledger, Sheets & User Auth" else "v4.0 • Audit_Ledger, Sheets & User Auth",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(modifier = Modifier.height(12.dp))

                // Scrollable Content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (language == AppLanguage.ID) {
                            "Langkah-langkah Menghubungkan ke Google Sheets:"
                        } else {
                            "Steps to Connect to Google Sheets:"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    val steps = if (language == AppLanguage.ID) listOf(
                        "1. Buka spreadsheet baru di Google Sheets (sheets.new).",
                        "2. Klik menu Ekstensi (Extensions) > Apps Script.",
                        "3. Download atau Salin isi Code.gs di bawah, hapus kode default di editor, lalu tempel dan Simpan (Ctrl+S / Cmd+S).",
                        "4. Pilih fungsi 'setupSheets' di toolbar atas -> klik Run (izin akses) untuk membuat 4 tab: LSR_Inspections, LSR_Findings, Audit_Ledger, dan user.",
                        "5. Klik 'Terapkan' (Deploy) > 'Penerapan baru' (New deployment) > Web app ('Jalankan sebagai: Saya' & 'Akses: Siapa saja / Anyone').",
                        "6. Klik Terapkan, izinkan akses, lalu salin URL Web App yang berakhiran /exec.",
                        "7. Tempelkan URL /exec tersebut di Get Started (Starter • Code.gs) atau di menu Settings > Cloud Sync."
                    ) else listOf(
                        "1. Create a new spreadsheet at sheets.new.",
                        "2. Click Extensions > Apps Script.",
                        "3. Download or copy Code.gs below, replace the default editor code, and Save (Ctrl+S / Cmd+S).",
                        "4. Select 'setupSheets' in the top toolbar -> click Run (authorize) to auto-create LSR_Inspections, LSR_Findings, Audit_Ledger, and user tabs.",
                        "5. Click Deploy > New deployment > Web app ('Execute as: Me', 'Who has access: Anyone').",
                        "6. Authorize access and copy the Web App URL ending in /exec.",
                        "7. Paste that /exec URL into Get Started (Starter • Code.gs) or Settings > Cloud Sync."
                    )

                    steps.forEach { stepText ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ) {
                            Text(
                                text = stepText,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                lineHeight = 18.sp
                            )
                        }
                    }

                    savedFileMessage?.let { msg ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = BrandEmerald.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelMedium,
                                color = BrandEmerald,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = "Source Code Code.gs (v4.0 • Audit_Ledger + Findings Tracker):",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )

                    // Code snippet box
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = DarkNavySurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = GoogleAppsScriptSnippet.CODE_GS,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = Color(0xFF80D8FF)
                            ),
                            modifier = Modifier
                                .padding(12.dp)
                                .heightIn(max = 180.dp)
                                .verticalScroll(rememberScrollState())
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Bottom Download + Copy buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { saveFileLauncher.launch("Code.gs") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Download Code.gs",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    Button(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("Google Apps Script Code", GoogleAppsScriptSnippet.CODE_GS)
                            clipboard.setPrimaryClip(clip)
                            copied = true
                            onCodeCopied()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = if (copied) SafetyTeal else SafetyBlue)
                    ) {
                        Icon(
                            if (copied) Icons.Default.CheckCircle else Icons.Default.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (copied) {
                                if (language == AppLanguage.ID) "Tersalin!" else "Copied!"
                            } else {
                                if (language == AppLanguage.ID) "Salin Code.gs" else "Copy Code.gs"
                            },
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
