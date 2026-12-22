package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck

import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppLanguage
import com.example.data.AppStrings
import com.example.data.AuditLedgerEvent
import com.example.security.IntegrityAuditReport
import com.example.security.IntegrityStatus
import com.example.security.RowVerificationResult
import com.example.security.TamperReason
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun IntegrityVerifierScreen(
    language: AppLanguage,
    ledgerEvents: List<AuditLedgerEvent>,
    report: IntegrityAuditReport?,
    onRunVerify: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isId = language == AppLanguage.ID

    LaunchedEffect(ledgerEvents.size) {
        onRunVerify()
    }

    val statusColor = when (report?.status) {
        IntegrityStatus.VERIFIED_AUDITABLE -> BrandEmerald
        IntegrityStatus.TAMPERED -> DangerRed
        else -> SafetyBlue
    }

    val statusTitle = when (report?.status) {
        IntegrityStatus.VERIFIED_AUDITABLE -> AppStrings.get("integrity_status_verified", language)
        IntegrityStatus.TAMPERED -> AppStrings.get("integrity_status_tampered", language)
        else -> AppStrings.get("integrity_status_empty", language)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Card
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = DarkNavySurface),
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = AppStrings.get("verify_integrity_title", language),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            text = if (isId)
                                "Rantai hash SHA-256 append-only, validasi foto vault, dan sinkronisasi jam GPS/Server."
                            else
                                "Append-only SHA-256 hash chain, vault photo verification, and GPS/Server clock audit.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = statusColor.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, statusColor),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = when (report?.status) {
                                    IntegrityStatus.VERIFIED_AUDITABLE -> Icons.Default.VerifiedUser
                                    IntegrityStatus.TAMPERED -> Icons.Default.GppBad
                                    else -> Icons.Default.Shield
                                },
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                // Status Banner
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = statusColor.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = statusTitle,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            color = statusColor,
                            letterSpacing = 0.5.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AuditCounterPill(
                                label = if (isId) "Total Row" else "Total Rows",
                                value = "${report?.totalRows ?: ledgerEvents.size}",
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            AuditCounterPill(
                                label = if (isId) "Terverifikasi" else "Verified",
                                value = "${report?.verifiedRows ?: 0}",
                                color = BrandEmeraldLight,
                                modifier = Modifier.weight(1f)
                            )
                            AuditCounterPill(
                                label = "Tampered",
                                value = "${report?.tamperedRows ?: 0}",
                                color = if ((report?.tamperedRows ?: 0) > 0) DangerRed else Color(0xFF94A3B8),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Button(
                    onClick = onRunVerify,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandEmerald),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.FactCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = AppStrings.get("verify_integrity_btn", language),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp
                    )
                }
            }
        }

        val rows = report?.results.orEmpty()
        if (rows.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = SafetyBlue,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = AppStrings.get("integrity_status_empty", language),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (isId)
                                "Setiap laporan e.Obs maupun LSR yang dikirim akan otomatis dirangkai ke dalam buku besar hash SHA-256."
                            else
                                "Every submitted e.Obs or LSR report will automatically be chained into this SHA-256 audit ledger.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(
                    items = rows.reversed(),
                    key = { it.sequenceIndex }
                ) { row ->
                    LedgerRowAuditCard(language = language, row = row)
                }
            }
        }
    }
}

@Composable
private fun AuditCounterPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = Color.White.copy(alpha = 0.08f)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontWeight = FontWeight.Black,
                fontSize = 16.sp,
                color = color
            )
            Text(
                text = label,
                fontSize = 10.sp,
                color = Color(0xFFCBD5E1),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LedgerRowAuditCard(
    language: AppLanguage,
    row: RowVerificationResult
) {
    val isId = language == AppLanguage.ID
    val utcFmt = remember {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    }
    val accent = if (row.isValid) BrandEmerald else DangerRed

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accent.copy(alpha = if (row.isValid) 0.4f else 0.8f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = DarkNavySurface
                    ) {
                        Text(
                            text = "#${row.rowNumber}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = (if (row.module == "EOBS") BrandEmerald else SafetyBlue).copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = row.module,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (row.module == "EOBS") BrandEmerald else SafetyBlue,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    if (row.entryFlag == "LATE_ENTRY") {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = AmberGold.copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = "LATE ENTRY",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                color = AmberGold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                        Text(
                            text = if (row.isValid) "VERIFIED" else "TAMPERED",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = accent
                        )
                    }
                }
            }

            Text(
                text = "${row.recordId} • ${row.eventType}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Failure chips if tampered
            if (row.failureReasons.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.failureReasons.forEach { reason ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = DangerRed.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "⚠️ ${formatTamperReason(reason, isId)}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = DangerRed,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            Text(
                text = "CAP: ${utcFmt.format(Date(row.capturedAt))}",
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "GPS: ${if (row.gpsTime > 0L) utcFmt.format(Date(row.gpsTime)) else "N/A"}",
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "SRV: ${if (row.serverReceivedAt > 0L) utcFmt.format(Date(row.serverReceivedAt)) else (if (isId) "Menunggu Sync" else "Pending Sync")}",
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "PHOTO SHA-256: ${row.photoSha256}",
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "PREV: ${row.prevHash.take(24)}...",
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "HASH: ${row.storedRecordHash.take(24)}...",
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = accent
            )
        }
    }
}

private fun formatTamperReason(reason: TamperReason, isId: Boolean): String = when (reason) {
    TamperReason.HASH_MISMATCH ->
        if (isId) "HASH_MISMATCH: Data telah dimodifikasi setelah dicatat" else "HASH_MISMATCH: Record payload altered after sealing"
    TamperReason.CHAIN_BROKEN ->
        if (isId) "CHAIN_BROKEN: Rantai prev_hash terputus / ada baris dihapus" else "CHAIN_BROKEN: prev_hash linkage broken / missing row"
    TamperReason.PHOTO_HASH_MISMATCH ->
        if (isId) "PHOTO_HASH_MISMATCH: File foto bukti berbeda dengan SHA-256" else "PHOTO_HASH_MISMATCH: Evidence JPEG bytes differ from SHA-256"
    TamperReason.CLOCK_ANOMALY_GPS_DRIFT ->
        if (isId) "CLOCK_ANOMALY_GPS_DRIFT: Jam perangkat selisih > 5 menit dari jam satelit GPS" else "CLOCK_ANOMALY_GPS_DRIFT: Device clock drifted > 5 min from GPS time"
    TamperReason.CLOCK_ANOMALY_SERVER_FUTURE ->
        if (isId) "CLOCK_ANOMALY_SERVER_FUTURE: captured_at mendahului server_received_at" else "CLOCK_ANOMALY_SERVER_FUTURE: captured_at ahead of server_received_at"
    TamperReason.CLOCK_ANOMALY_NON_MONOTONIC ->
        if (isId) "CLOCK_ANOMALY_NON_MONOTONIC: Urutan waktu mundur (indikasi backdate)" else "CLOCK_ANOMALY_NON_MONOTONIC: Non-monotonic timestamp sequence"
}
