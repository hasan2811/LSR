package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.example.security.AntiTamperCrypto
import com.example.security.LocationCheckResult
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class CapturedEvidenceResult(
    val file: File,
    val photoSha256: String,
    val capturedAt: Long,
    val gpsTime: Long,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float
)

object EvidencePhotoHelper {

    private const val TAG = "EvidencePhotoHelper"
    private const val VAULT_DIR = "evidence_vault"
    private const val MAX_DIMENSION = 1280
    private const val JPEG_QUALITY = 82

    fun getVaultDir(context: Context): File = File(context.filesDir, VAULT_DIR).apply { mkdirs() }

    /**
     * Processes a live CameraX-captured raw JPEG file:
     * 1. Rotates according to EXIF orientation and scales <= 1280px.
     * 2. Burns permanent tamper-evident pixel watermark (ID, status, entry flag, capturedAt, gpsTime, Lat/Lng/Acc).
     * 3. Saves ONLY to isolated app-private `files/evidence_vault/`.
     * 4. Embeds GPS & timestamp metadata via androidx.exifinterface.
     * 5. Computes SHA-256 fingerprint on the final finalized bytes.
     */
    suspend fun processCapturedCameraPhoto(
        context: Context,
        tempRawFile: File,
        recordId: String,
        statusLabel: String,
        entryFlag: String,
        locationFix: LocationCheckResult.VerifiedFix
    ): Result<CapturedEvidenceResult> = withContext(Dispatchers.IO) {
        try {
            if (!tempRawFile.exists()) {
                return@withContext Result.failure(IllegalStateException("File kamera mentah tidak ditemukan."))
            }

            val rawExif = runCatching { ExifInterface(tempRawFile.absolutePath) }.getOrNull()
            val orientation = rawExif?.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            ) ?: ExifInterface.ORIENTATION_NORMAL

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tempRawFile.absolutePath, bounds)
            val srcW = bounds.outWidth.coerceAtLeast(1)
            val srcH = bounds.outHeight.coerceAtLeast(1)
            var inSampleSize = 1
            while (srcW / inSampleSize > MAX_DIMENSION * 2 || srcH / inSampleSize > MAX_DIMENSION * 2) {
                inSampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                this.inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(tempRawFile.absolutePath, decodeOpts)
                ?: return@withContext Result.failure(IllegalStateException("Gagal membaca bitmap kamera."))

            val oriented = rotateBitmapIfNeeded(decoded, orientation)
            if (oriented !== decoded) decoded.recycle()

            val scaled = scaleBitmapIfNeeded(oriented, MAX_DIMENSION)
            if (scaled !== oriented) oriented.recycle()

            val watermarked = burnAuditWatermark(
                source = scaled,
                recordId = recordId,
                statusLabel = statusLabel,
                entryFlag = entryFlag,
                locationFix = locationFix
            )
            if (watermarked !== scaled) scaled.recycle()

            val safeId = recordId.replace(Regex("[^A-Za-z0-9_-]"), "_").take(32).ifBlank { "EVIDENCE" }
            val outFile = File(getVaultDir(context), "${safeId}_${locationFix.capturedAt}.jpg")
            FileOutputStream(outFile).use { fos ->
                watermarked.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
            }
            watermarked.recycle()

            // Embed GPS & Capture Time in EXIF before hashing final bytes
            runCatching {
                val outExif = ExifInterface(outFile.absolutePath)
                outExif.setLatLong(locationFix.latitude, locationFix.longitude)
                val exifDate = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date(locationFix.capturedAt))
                outExif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, exifDate)
                outExif.setAttribute(ExifInterface.TAG_DATETIME, exifDate)
                outExif.setAttribute(
                    ExifInterface.TAG_IMAGE_DESCRIPTION,
                    "HSSE.Tech|$recordId|$statusLabel|$entryFlag|gps=${locationFix.gpsTime}|acc=${locationFix.accuracyMeters}"
                )
                outExif.saveAttributes()
            }.onFailure {
                Log.w(TAG, "EXIF write partial failure: ${it.message}")
            }

            runCatching { tempRawFile.delete() }

            val photoSha256 = AntiTamperCrypto.sha256File(outFile)
                ?: return@withContext Result.failure(IllegalStateException("Gagal menghitung SHA-256 foto."))

            Log.d(TAG, "Vault evidence saved: ${outFile.name}, sha256=$photoSha256 (${outFile.length() / 1024} KB)")
            Result.success(
                CapturedEvidenceResult(
                    file = outFile,
                    photoSha256 = photoSha256,
                    capturedAt = locationFix.capturedAt,
                    gpsTime = locationFix.gpsTime,
                    latitude = locationFix.latitude,
                    longitude = locationFix.longitude,
                    accuracyMeters = locationFix.accuracyMeters
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to process CameraX evidence: ${e.message}", e)
            Result.failure(e)
        }
    }

    private fun burnAuditWatermark(
        source: Bitmap,
        recordId: String,
        statusLabel: String,
        entryFlag: String,
        locationFix: LocationCheckResult.VerifiedFix
    ): Bitmap {
        val mutable = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(mutable)
        val w = mutable.width.toFloat()
        val h = mutable.height.toFloat()

        val textSize = (w * 0.026f).coerceIn(18f, 34f)
        val lineSpacing = textSize * 1.32f
        val pad = textSize * 0.85f
        val bannerHeight = pad * 2f + lineSpacing * 3f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(195, 10, 18, 30)
            style = Paint.Style.FILL
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (entryFlag == "LATE_ENTRY") Color.rgb(245, 158, 11) else Color.rgb(16, 185, 129)
            style = Paint.Style.FILL
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            this.textSize = textSize
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setShadowLayer(2f, 1f, 1f, Color.BLACK)
        }

        val top = (h - bannerHeight).coerceAtLeast(0f)
        canvas.drawRect(RectF(0f, top, w, h), bgPaint)
        canvas.drawRect(RectF(0f, top, (w * 0.014f).coerceAtLeast(8f), h), accentPaint)

        val isoFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val capStr = isoFmt.format(Date(locationFix.capturedAt))
        val gpsStr = isoFmt.format(Date(locationFix.gpsTime))
        val geoStr = String.format(
            Locale.US,
            "GPS: %.6f, %.6f (±%.1fm) | VERIFIED",
            locationFix.latitude,
            locationFix.longitude,
            locationFix.accuracyMeters
        )

        val x = pad + (w * 0.018f).coerceAtLeast(10f)
        canvas.drawText("HSSE.Tech | $recordId | $statusLabel | $entryFlag", x, top + pad + textSize, textPaint)
        canvas.drawText("CAP: $capStr | SAT: $gpsStr", x, top + pad + textSize + lineSpacing, textPaint)
        canvas.drawText(geoStr, x, top + pad + textSize + lineSpacing * 2f, textPaint)

        return mutable
    }

    private fun rotateBitmapIfNeeded(bitmap: Bitmap, orientation: Int): Bitmap {
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    suspend fun uploadEvidenceToFirebaseStorage(
        localFilePath: String,
        projectId: String,
        findingId: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val file = File(localFilePath)
            if (!file.exists()) {
                return@withContext Result.failure(IllegalStateException("Local photo file missing"))
            }
            val safeProj = projectId.ifBlank { "default_proj" }
            val ref = FirebaseStorage.getInstance()
                .reference
                .child("evidence/$safeProj/finding_${findingId}/${file.name}")

            ref.putFile(Uri.fromFile(file)).await()
            val downloadUrl = ref.downloadUrl.await().toString()
            Log.d(TAG, "Uploaded evidence to Firebase Storage: $downloadUrl")
            Result.success(downloadUrl)
        } catch (e: Exception) {
            Log.w(TAG, "Firebase Storage upload skipped/failed: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun uploadUserProfilePhotoToFirebaseStorage(
        localFilePath: String,
        uid: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanPath = localFilePath.removePrefix("file://").trim()
            val file = File(cleanPath)
            if (!file.exists()) {
                return@withContext Result.failure(IllegalStateException("Local profile photo missing"))
            }
            val safeUid = uid.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "user" }
            val ref = FirebaseStorage.getInstance()
                .reference
                .child("profile_photos/$safeUid/${file.name}")

            ref.putFile(Uri.fromFile(file)).await()
            val downloadUrl = ref.downloadUrl.await().toString()
            Log.d(TAG, "Uploaded profile photo to Firebase Storage: $downloadUrl")
            Result.success(downloadUrl)
        } catch (e: Exception) {
            Log.w(TAG, "Firebase profile photo upload skipped/failed: ${e.message}")
            Result.failure(e)
        }
    }

    private fun scaleBitmapIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val longest = maxOf(width, height)
        if (longest <= maxEdge) return bitmap

        val ratio = maxEdge.toFloat() / longest.toFloat()
        val targetW = (width * ratio).toInt().coerceAtLeast(1)
        val targetH = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
