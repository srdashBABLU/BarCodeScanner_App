package com.truelokal.barcodescanner

import android.Manifest
import android.content.Context
import android.media.MediaActionSound
import android.os.Vibrator
import android.os.VibrationEffect
import android.util.Log
import android.util.Size
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.TorchState
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as ComposeSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import androidx.compose.runtime.rememberCoroutineScope
import org.apache.commons.validator.routines.checkdigit.EAN13CheckDigit
import kotlin.math.abs

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun ScannerScreen(
    onBarcodeScanned: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cameraPermissionState = rememberMultiplePermissionsState(
        permissions = listOf(Manifest.permission.CAMERA)
    )

    // State for scanner enhancements
    val scannerState = rememberScannerState()

    LaunchedEffect(Unit) {
        cameraPermissionState.launchMultiplePermissionRequest()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (cameraPermissionState.allPermissionsGranted) {
            EnhancedCameraPreview(
                onBarcodeScanned = onBarcodeScanned,
                scannerState = scannerState
            )
            ScannerOverlayWithFocus()

            // Controls
            ScannerControls(
                scannerState = scannerState,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
            )
        } else {
            PermissionRequiredScreen()
        }
    }
}

@Composable
fun rememberScannerState(): ScannerState {
    return remember {
        ScannerState()
    }
}

class ScannerState {
    var torchEnabled by mutableStateOf(false)
    var zoomLevel by mutableStateOf(1.0f)
    var enableAutoFocus by mutableStateOf(true)
    var requireValidation by mutableStateOf(true) // Require multiple detections
    var lastDetectionTime by mutableStateOf(0L)
    var recentDetections by mutableStateOf(emptyList<Detection>())
    var scanQuality by mutableStateOf("")
}

data class Detection(
    val barcode: String,
    val timestamp: Long,
    val confidence: Float = 0.5f
)

@Composable
fun EnhancedCameraPreview(
    onBarcodeScanned: (String) -> Unit,
    scannerState: ScannerState
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    // Barcode scanner with optimized settings
    val barcodeScanner = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_CODE_39,
                Barcode.FORMAT_CODE_93,
                Barcode.FORMAT_CODABAR,
                Barcode.FORMAT_ITF,
                Barcode.FORMAT_QR_CODE
            )
            .enableAllPotentialBarcodes() // Get all potential barcodes for better accuracy
            .build()
        BarcodeScanning.getClient(options)
    }

    // Vibration for feedback
    val vibrator = remember {
        ContextCompat.getSystemService(context, Vibrator::class.java)
    }

    AndroidView(
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val cameraExecutor = Executors.newSingleThreadExecutor()
            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)

            cameraProviderFuture.addListener({
                val cameraProvider: ProcessCameraProvider = cameraProviderFuture.get()

                // Build preview with better quality
                val preview = Preview.Builder()
                    .setTargetResolution(Size(2560, 1440)) // Higher resolution
                    .build()
                preview.setSurfaceProvider(previewView.surfaceProvider)

                // Build image analysis with optimal settings for barcode scanning
                val imageAnalysis = ImageAnalysis.Builder()
                    .setTargetResolution(Size(1920, 1080)) // Optimal for barcode scanning
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                    .build()

                imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                    processImageWithEnhancements(
                        barcodeScanner = barcodeScanner,
                        imageProxy = imageProxy,
                        scannerState = scannerState,
                        onBarcodeScanned = { barcode ->
                            // Provide haptic feedback
                            scope.launch {
                                vibrator?.vibrate(
                                    VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE)
                                )

                                // Play sound feedback
                                val sound = MediaActionSound()
                                sound.play(MediaActionSound.SHUTTER_CLICK)
                            }

                            onBarcodeScanned(barcode)
                        },
                        context = context
                    )
                }

                // Camera selector with back camera
                val cameraSelector = CameraSelector.Builder()
                    .requireLensFacing(CameraSelector.LENS_FACING_BACK)
                    .build()

                try {
                    cameraProvider.unbindAll()
                    val camera = cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        cameraSelector,
                        preview,
                        imageAnalysis
                    )

                    // Configure camera for better barcode scanning
                    camera.cameraControl.enableTorch(scannerState.torchEnabled)

                    // Set zoom if supported
                    val zoomState = camera.cameraInfo.zoomState.value
                    zoomState?.let {
                        val maxZoom = it.maxZoomRatio
                        val minZoom = it.minZoomRatio
                        val targetZoom = minZoom + (maxZoom - minZoom) * 0.0f // 30% zoom
                        camera.cameraControl.setZoomRatio(targetZoom)
                    }

                } catch (exc: Exception) {
                    Log.e("EnhancedCamera", "Camera setup failed", exc)
                }
            }, ContextCompat.getMainExecutor(ctx))

            previewView
        },
        modifier = Modifier.fillMaxSize()
    )
}

private fun processImageWithEnhancements(
    barcodeScanner: com.google.mlkit.vision.barcode.BarcodeScanner,
    imageProxy: ImageProxy,
    scannerState: ScannerState,
    onBarcodeScanned: (String) -> Unit,
    context: Context
) {
    val currentTime = System.currentTimeMillis()

    // Rate limiting - don't process too frequently
    if (currentTime - scannerState.lastDetectionTime < 200) { // 300ms cooldown
        imageProxy.close()
        return
    }

    val mediaImage = imageProxy.image
    if (mediaImage != null) {
        val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)

        barcodeScanner.process(image)
            .addOnSuccessListener { barcodes ->
                if (barcodes.isNotEmpty()) {
                    // Sort by confidence if available, or by bounding box size
                    val sortedBarcodes = barcodes.sortedByDescending { barcode ->
                        // Prefer barcodes with larger bounding boxes (closer/more centered)
                        barcode.boundingBox?.let { box ->
                            box.width() * box.height()
                        } ?: 0
                    }

                    for (barcode in sortedBarcodes.take(3)) { // Process top 3 candidates
                        val rawValue = barcode.rawValue
                        val format = barcode.format

                        if (rawValue != null && isProductBarcode(format)) {
                            // Validate barcode checksum
                            if (isValidBarcode(rawValue, format)) {
                                handleBarcodeDetection(
                                    rawValue = rawValue,
                                    format = format,
                                    scannerState = scannerState,
                                    onBarcodeScanned = onBarcodeScanned,
                                    context = context
                                )
                                break // Process only the best candidate
                            }
                        }
                    }
                }
                scannerState.lastDetectionTime = currentTime
            }
            .addOnFailureListener { exception ->
                Log.e("BarcodeScanner", "Scanning failed", exception)
                scannerState.lastDetectionTime = currentTime
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    } else {
        imageProxy.close()
        scannerState.lastDetectionTime = currentTime
    }
}

private fun handleBarcodeDetection(
    rawValue: String,
    format: Int,
    scannerState: ScannerState,
    onBarcodeScanned: (String) -> Unit,
    context: Context
) {
    val currentTime = System.currentTimeMillis()

    if (scannerState.requireValidation) {
        // Add to recent detections
        val newDetections = (scannerState.recentDetections + Detection(rawValue, currentTime))
            .filter { currentTime - it.timestamp < 2000 } // Keep last 2 seconds

        scannerState.recentDetections = newDetections

        // Check if we have enough consistent detections
        val sameBarcodeCount = newDetections.count { it.barcode == rawValue }

        // Require at least 2 detections of the same barcode within 2 seconds
        if (sameBarcodeCount >= 2) {
            // Clear recent detections to avoid duplicate scanning
            scannerState.recentDetections = emptyList()

            // Additional validation: check barcode length and format
            if (isBarcodeLengthValid(rawValue, format)) {
                onBarcodeScanned(rawValue)
            }
        }
    } else {
        // No validation required, scan immediately
        if (isBarcodeLengthValid(rawValue, format)) {
            onBarcodeScanned(rawValue)
        }
    }
}

private fun isProductBarcode(format: Int): Boolean {
    return when (format) {
        Barcode.FORMAT_EAN_13,
        Barcode.FORMAT_EAN_8,
        Barcode.FORMAT_UPC_A,
        Barcode.FORMAT_UPC_E,
        Barcode.FORMAT_CODE_128,
        Barcode.FORMAT_CODE_39,
        Barcode.FORMAT_CODE_93 -> true
        else -> false
    }
}

private fun isValidBarcode(barcode: String, format: Int): Boolean {
    return try {
        when (format) {

            Barcode.FORMAT_EAN_13 -> EAN13CheckDigit.EAN13_CHECK_DIGIT.isValid(barcode)

            Barcode.FORMAT_EAN_8 -> isValidEAN8(barcode)

            Barcode.FORMAT_UPC_A -> isValidUPCA(barcode)

            Barcode.FORMAT_UPC_E -> {
                // UPC-E is already validated by the scanner
                barcode.length == 8 || barcode.length == 7
            }

            Barcode.FORMAT_CODE_128,
            Barcode.FORMAT_CODE_39,
            Barcode.FORMAT_CODE_93 -> {
                // These formats do NOT use check digits
                barcode.isNotBlank() && barcode.length in 1..100
            }

            else -> true
        }
    } catch (e: Exception) {
        false
    }
}

private fun isBarcodeLengthValid(barcode: String, format: Int): Boolean {
    return when (format) {
        Barcode.FORMAT_EAN_13 -> barcode.length == 13
        Barcode.FORMAT_EAN_8 -> barcode.length == 8
        Barcode.FORMAT_UPC_A -> barcode.length == 12
        Barcode.FORMAT_UPC_E -> barcode.length in 7..8
        Barcode.FORMAT_CODE_128 -> barcode.length in 1..100
        Barcode.FORMAT_CODE_39 -> barcode.length in 1..100
        Barcode.FORMAT_CODE_93 -> barcode.length in 1..100
        else -> true
    }
}

@Composable
fun ScannerOverlayWithFocus() {
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Darkened overlay
            drawRect(
                color = Color.Black.copy(alpha = 0.5f),
                size = size
            )

            // Clear scanning area with gradient edges
            val scanningWidth = size.minDimension * 0.8f
            val scanningHeight = scanningWidth * 0.4f // Wider rectangle for barcodes

            val topLeft = Offset(
                (size.width - scanningWidth) / 2,
                (size.height - scanningHeight) / 2
            )

            // Draw scanning area with rounded corners
            drawRect(
                color = Color.Transparent,
                topLeft = topLeft,
                size = ComposeSize(scanningWidth, scanningHeight)
            )

            // Draw focus brackets
            val bracketLength = 40.dp.toPx()
            val bracketThickness = 4.dp.toPx()

            // Top-left bracket
            drawRect(
                color = Color.Green,
                topLeft = topLeft,
                size = ComposeSize(bracketLength, bracketThickness)
            )
            drawRect(
                color = Color.Green,
                topLeft = topLeft,
                size = ComposeSize(bracketThickness, bracketLength)
            )

            // Top-right bracket
            drawRect(
                color = Color.Green,
                topLeft = Offset(topLeft.x + scanningWidth - bracketLength, topLeft.y),
                size = ComposeSize(bracketLength, bracketThickness)
            )
            drawRect(
                color = Color.Green,
                topLeft = Offset(topLeft.x + scanningWidth - bracketThickness, topLeft.y),
                size = ComposeSize(bracketThickness, bracketLength)
            )

            // Bottom-left bracket
            drawRect(
                color = Color.Green,
                topLeft = Offset(topLeft.x, topLeft.y + scanningHeight - bracketThickness),
                size = ComposeSize(bracketLength, bracketThickness)
            )
            drawRect(
                color = Color.Green,
                topLeft = Offset(topLeft.x, topLeft.y + scanningHeight - bracketLength),
                size = ComposeSize(bracketThickness, bracketLength)
            )

            // Bottom-right bracket
            drawRect(
                color = Color.Green,
                topLeft = Offset(
                    topLeft.x + scanningWidth - bracketLength,
                    topLeft.y + scanningHeight - bracketThickness
                ),
                size = ComposeSize(bracketLength, bracketThickness)
            )
            drawRect(
                color = Color.Green,
                topLeft = Offset(
                    topLeft.x + scanningWidth - bracketThickness,
                    topLeft.y + scanningHeight - bracketLength
                ),
                size = ComposeSize(bracketThickness, bracketLength)
            )

            // Draw scanning line animation
//            val scanLineOffset = (System.currentTimeMillis() / 50 % scanningHeight).toFloat()
//            drawRect(
//                color = Color.Green.copy(alpha = 0.7f),
//                topLeft = Offset(topLeft.x, topLeft.y + scanLineOffset),
//                size = ComposeSize(scanningWidth, 4.dp.toPx())
//            )
        }

        // Instructions with better visibility
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(bottom = 60.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Align barcode within the frame",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Text(
                text = "Ensure good lighting and steady hands",
                color = Color.White.copy(alpha = 0.8f),
                style = MaterialTheme.typography.bodyMedium
            )
        }

        // Scanning status
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 32.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = Color.Black.copy(alpha = 0.7f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.Green
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Scanning...",
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
fun ScannerControls(
    scannerState: ScannerState,
    modifier: Modifier = Modifier
) {
    var cameraControl by remember { mutableStateOf<CameraControl?>(null) }

    var torchEnabled by remember { mutableStateOf(false) }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Torch control
        FloatingActionButton(
            onClick = {
                scannerState.torchEnabled = !scannerState.torchEnabled
                torchEnabled = !torchEnabled
                cameraControl?.enableTorch(torchEnabled)
            },
            containerColor = Color.Black.copy(alpha = 0.7f),
            contentColor = if (scannerState.torchEnabled) Color.Yellow else Color.White
        ) {
            Icon(
                imageVector = if (scannerState.torchEnabled) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
                contentDescription = "Torch"
            )
        }

        // Validation toggle
        FloatingActionButton(
            onClick = { scannerState.requireValidation = !scannerState.requireValidation },
            containerColor = Color.Black.copy(alpha = 0.7f),
            contentColor = if (scannerState.requireValidation) Color.Green else Color.White
        ) {
            Icon(
                imageVector = if (scannerState.requireValidation) Icons.Filled.Verified else Icons.Filled.NoAdultContent,
                contentDescription = "Validation"
            )
        }

        // Auto-focus toggle
        FloatingActionButton(
            onClick = { scannerState.enableAutoFocus = !scannerState.enableAutoFocus },
            containerColor = Color.Black.copy(alpha = 0.7f),
            contentColor = if (scannerState.enableAutoFocus) Color.Cyan else Color.White
        ) {
            Icon(
                imageVector = Icons.Filled.CenterFocusStrong,
                contentDescription = "Auto Focus"
            )
        }
    }
}

@Composable
fun PermissionRequiredScreen() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Filled.QrCodeScanner,
            contentDescription = "Camera permission needed",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(96.dp)
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "Camera Access Required",
            style = MaterialTheme.typography.headlineSmall
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "To scan barcodes, please grant camera permission.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "This app needs camera access to read barcodes.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        )
    }
}