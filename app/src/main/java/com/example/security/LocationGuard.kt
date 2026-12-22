package com.example.security

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed class LocationCheckResult {
    data class VerifiedFix(
        val latitude: Double,
        val longitude: Double,
        val accuracyMeters: Float,
        val gpsTime: Long,
        val capturedAt: Long
    ) : LocationCheckResult()

    data class MockDetected(
        val provider: String,
        val message: String
    ) : LocationCheckResult()

    data class Unavailable(
        val reason: String
    ) : LocationCheckResult()
}

object LocationGuard {

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun isLocationMocked(location: Location): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            location.isMock
        } else {
            @Suppress("DEPRECATION")
            location.isFromMockProvider
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun acquireVerifiedLocation(context: Context): LocationCheckResult = withContext(Dispatchers.IO) {
        if (!hasLocationPermission(context)) {
            return@withContext LocationCheckResult.Unavailable("Izin lokasi GPS belum diberikan.")
        }

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val gpsEnabled = lm?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true ||
            lm?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true
        if (!gpsEnabled) {
            return@withContext LocationCheckResult.Unavailable("GPS perangkat dalam keadaan mati. Aktifkan lokasi terlebih dahulu.")
        }

        val fusedClient = LocationServices.getFusedLocationProviderClient(context)
        var bestLocation: Location? = null

        try {
            val cts = CancellationTokenSource()
            bestLocation = fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token).await()
        } catch (_: Exception) {
        }

        if (bestLocation == null) {
            try {
                bestLocation = fusedClient.lastLocation.await()
            } catch (_: Exception) {
            }
        }

        if (bestLocation == null) {
            val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            for (p in providers) {
                runCatching { lm.getLastKnownLocation(p) }.getOrNull()?.let { loc ->
                    val currentBest = bestLocation
                    if (currentBest == null || loc.time > currentBest.time) {
                        bestLocation = loc
                    }
                }
            }
        }

        val loc = bestLocation
            ?: return@withContext LocationCheckResult.Unavailable("Sinyal satelit GPS belum terkunci. Coba bergerak ke area terbuka.")

        if (isLocationMocked(loc)) {
            return@withContext LocationCheckResult.MockDetected(
                provider = loc.provider ?: "mock",
                message = "Fake GPS / Mock Location terdeteksi (${loc.provider ?: "mock"}). Akses kamera & pengiriman laporan DIBLOKIR."
            )
        }

        val capturedAt = System.currentTimeMillis()
        val gpsTime = loc.time.takeIf { it > 0L } ?: capturedAt
        LocationCheckResult.VerifiedFix(
            latitude = loc.latitude,
            longitude = loc.longitude,
            accuracyMeters = loc.accuracy,
            gpsTime = gpsTime,
            capturedAt = capturedAt
        )
    }
}
