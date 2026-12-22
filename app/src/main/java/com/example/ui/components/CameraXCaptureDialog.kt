package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.CapturedEvidenceResult
import com.example.data.EvidencePhotoHelper
import com.example.security.LocationCheckResult
import com.example.security.LocationGuard
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.Executors

/**
 * In-app CameraX capture dialog enforcing:
 * - No gallery uploads (live camera only)
 * - Live GPS + Anti-Fake GPS check before shutter unlock
 * - Permanent Canvas watermark + EXIF + SHA-256 saved in app-private evidence_vault
 */
@Composable
fun CameraXCaptureDialog(
    recordId: String,
    statusLabel: String,
    entryFlag: String,
    onDismiss: () -> Unit,
    onCaptured: (CapturedEvidenceResult) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasPermissions by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
                LocationGuard.hasLocationPermission(context)
        )
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val camOk = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val locOk = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            LocationGuard.hasLocationPermission(context)
        hasPermissions = camOk && locOk
    }

    var locationState by remember { mutableStateOf<LocationCheckResult?>(null) }
    var checkingGps by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    var captureError by remember { mutableStateOf<String?>(null) }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_AUTO) }

    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose { cameraExecutor.shutdown() }
    }

    fun refreshLocation() {
        scope.launch {
            checkingGps = true
            captureError = null
            locationState = LocationGuard.acquireVerifiedLocation(context)
            checkingGps = false
        }
    }

    LaunchedEffect(Unit) {
        if (hasPermissions) {
            refreshLocation()
        }
    }

    LaunchedEffect(hasPermissions) {
        if (hasPermissions && locationState == null && !checkingGps) {
            refreshLocation()
        }
    }

    val previewView = remember {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    LaunchedEffect(hasPermissions, lensFacing, flashMode) {
        if (!hasPermissions) return@LaunchedEffect
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            runCatching {
                val cameraProvider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val captureUseCase = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setFlashMode(flashMode)
                    .build()
                val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, captureUseCase)
                imageCapture = captureUseCase
            }.onFailure { err ->
                Log.e("CameraXCapture", "Bind failed: ${err.message}", err)
                captureError = "Kamera gagal diinisialisasi: ${err.message}"
            }
        }, ContextCompat.getMainExecutor(context))
    }

    Dialog(
        onDismissRequest = { if (!capturing) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF070C15))
        ) {
            if (!hasPermissions) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(56.dp))
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Izin Kamera & Lokasi GPS",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "HSSE Tech mengakses kamera langsung dan lokasi GPS presisi (hanya saat aplikasi digunakan) untuk menyematkan watermark bukti inspeksi yang akurat dan mencegah manipulasi lokasi. Tidak ada pelacakan latar belakang.",
                        color = Color(0xFFCBD5E1),
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155))
                        ) { Text("Batal") }
                        Button(
                            onClick = {
                                permLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.CAMERA,
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669))
                        ) { Text("Setuju & Berikan Izin") }
                    }
                }
            } else {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize()
                )

                // Top Bar + GPS Integrity Pill
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Color(0xAA070C15))
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { if (!capturing) onDismiss() }) {
                            Icon(Icons.Default.Close, contentDescription = "Tutup", tint = Color.White)
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "CAMERA VAULT (NO GALLERY)",
                                color = Color(0xFF34D399),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "$recordId • $entryFlag",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row {
                            IconButton(onClick = {
                                flashMode = when (flashMode) {
                                    ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                                    ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_OFF
                                    else -> ImageCapture.FLASH_MODE_AUTO
                                }
                            }) {
                                Icon(
                                    imageVector = when (flashMode) {
                                        ImageCapture.FLASH_MODE_ON -> Icons.Default.FlashOn
                                        ImageCapture.FLASH_MODE_OFF -> Icons.Default.FlashOff
                                        else -> Icons.Default.FlashAuto
                                    },
                                    contentDescription = "Flash",
                                    tint = Color.White
                                )
                            }
                            IconButton(onClick = {
                                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                    CameraSelector.LENS_FACING_FRONT
                                } else {
                                    CameraSelector.LENS_FACING_BACK
                                }
                            }) {
                                Icon(Icons.Default.Cameraswitch, contentDescription = "Flip Camera", tint = Color.White)
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    // GPS Guard Status Banner (Clean frontend UX; full coordinates stay in backend/vault)
                    val (bgColor, icon, statusText) = when (val loc = locationState) {
                        is LocationCheckResult.VerifiedFix -> Triple(
                            Color(0xCC064E3B),
                            Icons.Default.VerifiedUser,
                            "Lokasi Terverifikasi"
                        )
                        is LocationCheckResult.MockDetected -> Triple(
                            Color(0xDC991B1B),
                            Icons.Default.Warning,
                            loc.message
                        )
                        is LocationCheckResult.Unavailable -> Triple(
                            Color(0xDC92400E),
                            Icons.Default.GpsOff,
                            loc.reason
                        )
                        null -> Triple(
                            Color(0xCC1E293B),
                            Icons.Default.GpsFixed,
                            "Mengunci lokasi..."
                        )
                    }

                    Surface(
                        color = bgColor,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .semantics(mergeDescendants = true) {},
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (checkingGps) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = statusText,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { refreshLocation() },
                                enabled = !checkingGps && !capturing,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Refresh GPS", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    captureError?.let { err ->
                        Spacer(Modifier.height(6.dp))
                        Surface(color = Color(0xDC991B1B), shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = err,
                                color = Color.White,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Bottom Shutter Bar
                val verifiedFix = locationState as? LocationCheckResult.VerifiedFix
                val shutterEnabled = verifiedFix != null && !checkingGps && !capturing && imageCapture != null

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(Color(0xAA070C15))
                        .navigationBarsPadding()
                        .padding(vertical = 18.dp, horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Kamera langsung aktif • Bukti otomatis terverifikasi",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            val cap = imageCapture ?: return@Button
                            scope.launch {
                                capturing = true
                                captureError = null
                                // Re-verify GPS right at capture moment (Anti-Fake GPS at capture)
                                val freshLoc = LocationGuard.acquireVerifiedLocation(context)
                                locationState = freshLoc
                                if (freshLoc !is LocationCheckResult.VerifiedFix) {
                                    capturing = false
                                    return@launch
                                }
                                val rawFile = File(context.cacheDir, "raw_cam_${System.currentTimeMillis()}.jpg")
                                val opts = ImageCapture.OutputFileOptions.Builder(rawFile).build()
                                cap.takePicture(
                                    opts,
                                    cameraExecutor,
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                            scope.launch {
                                                val res = EvidencePhotoHelper.processCapturedCameraPhoto(
                                                    context = context,
                                                    tempRawFile = rawFile,
                                                    recordId = recordId,
                                                    statusLabel = statusLabel,
                                                    entryFlag = entryFlag,
                                                    locationFix = freshLoc
                                                )
                                                capturing = false
                                                res.onSuccess { captured ->
                                                    onCaptured(captured)
                                                }.onFailure { err ->
                                                    captureError = err.message ?: "Gagal memproses foto."
                                                }
                                            }
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            capturing = false
                                            captureError = "Capture gagal: ${exception.message}"
                                        }
                                    }
                                )
                            }
                        },
                        enabled = shutterEnabled,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (shutterEnabled) Color(0xFF10B981) else Color(0xFF475569),
                            disabledContainerColor = Color(0xFF334155)
                        ),
                        modifier = Modifier
                            .size(72.dp)
                            .border(3.dp, Color.White, CircleShape)
                    ) {
                        if (capturing) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(26.dp),
                                strokeWidth = 2.5.dp
                            )
                        } else {
                            Icon(Icons.Default.CameraAlt, contentDescription = "Ambil Foto", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                    }
                }
            }
        }
    }
}
