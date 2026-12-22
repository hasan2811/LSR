package com.example.ui.components

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import com.example.data.AppLanguage
import com.example.data.AppStrings
import com.example.ui.theme.BrandEmerald
import com.example.ui.theme.SafetyBlue

object ComplianceLinks {
    const val PRIVACY_POLICY_URL = "https://hasan2811.github.io/LSR/privacy-policy.html"
    const val ACCOUNT_DELETION_URL = "https://hasan2811.github.io/LSR/delete-account.html"
}

@Composable
fun PrivacyPolicyDialog(
    language: AppLanguage,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isId = language == AppLanguage.ID

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth(0.93f)
                .fillMaxHeight(0.84f)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PrivacyTip, contentDescription = null, tint = SafetyBlue)
                        Text(
                            text = AppStrings.get("privacy_policy_title", language),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PolicySection(
                        title = if (isId) "1. Data yang Dikumpulkan" else "1. Data Collected",
                        body = if (isId) {
                            "• Identitas Akun: Nama lengkap, alamat email, UID, perusahaan, dan jabatan untuk autentikasi serta penugasan PIC.\n" +
                                "• Foto Bukti Lapangan: Diambil langsung lewat kamera dalam aplikasi (CameraX), tanpa akses galeri.\n" +
                                "• Lokasi GPS (Akurat & Perkiraan): Diakses hanya saat aplikasi digunakan (foreground) ketika memotret atau mengirim laporan demi akurasi koordinat & anti-Fake GPS. Tidak ada pelacakan latar belakang.\n" +
                                "• Token Notifikasi (FCM): Untuk peringatan tugas dan temuan kritis."
                        } else {
                            "• Account Identity: Full name, email, UID, company, and job role for authentication and PIC assignment.\n" +
                                "• Field Evidence Photos: Captured live via the in-app camera (CameraX) with no gallery upload.\n" +
                                "• GPS Location (Precise & Approximate): Accessed only in the foreground during photo capture or report submission to verify location integrity and block mock GPS. No background tracking.\n" +
                                "• Notification Token (FCM): Used solely for assignment and critical safety alerts."
                        }
                    )

                    PolicySection(
                        title = if (isId) "2. Pemrosesan & Pihak Ketiga" else "2. Third-Party Processors",
                        body = if (isId) {
                            "Data dikirim aman melalui HTTPS (TLS) ke backend workspace pilihan organisasi Anda: Google Firebase (Auth, Firestore, Storage, FCM), Google Apps Script / Sheets & Drive (mode Starter), Cloudflare Workers (mode Growth), serta Groq AI hanya bila Anda menekan tombol AI HSE Assist. Aplikasi ini tidak menampilkan iklan dan tidak menjual data pengguna."
                        } else {
                            "Data is transmitted securely over HTTPS (TLS) to your organization's selected backend: Google Firebase (Auth, Firestore, Storage, FCM), Google Apps Script / Sheets & Drive (Starter), Cloudflare Workers (Growth), and Groq AI only when you tap AI HSE Assist. This app displays no ads and never sells user data."
                        }
                    )

                    PolicySection(
                        title = if (isId) "3. Penghapusan Akun & Retensi" else "3. Account Deletion & Retention",
                        body = if (isId) {
                            "Anda dapat menghapus akun secara instan lewat Pengaturan → Profil & Akun → Hapus Akun Permanen, atau melalui tautan web penghapusan akun. Data autentikasi dan profil pribadi akan dihapus/dianonimkan, sementara jejak audit keselamatan (IOGP 459/OSHA) disimpan secara anonim demi kepatuhan regulasi."
                        } else {
                            "You may delete your account anytime via Settings → Profile & Account → Delete Account Permanently, or through our web deletion page. Authentication and personal profile records are deleted or anonymized, while signed workplace safety audit logs remain anonymized for compliance."
                        }
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, ComplianceLinks.PRIVACY_POLICY_URL.toUri()))
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(AppStrings.get("privacy_policy_open_web", language), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = BrandEmerald),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(AppStrings.get("close_btn", language), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun PolicySection(title: String, body: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = SafetyBlue)
            Text(text = body, style = MaterialTheme.typography.bodySmall, lineHeight = 19.sp)
        }
    }
}
