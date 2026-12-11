package com.reamix.remote.ui.connection

import android.util.Size
import android.view.HapticFeedbackConstants
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.reamix.remote.data.parser.ReaMixQrConnectConfig
import com.reamix.remote.data.parser.ReaMixQrUriParser
import com.reamix.remote.ui.theme.ImmersiveWindowEffect
import com.reamix.remote.ui.theme.LocalImmersiveMode
import com.reamix.remote.ui.theme.StudioColors
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Full-screen dark studio QR Scanner Dialog powered by CameraX + ML Kit Barcode Scanning.
 * Displays a cyan viewfinder frame, animated scan laser, torch toggle, and Cancel button.
 */
@OptIn(ExperimentalGetImage::class)
@Composable
fun QrScannerOverlay(
    onQrConfigScanned: (ReaMixQrConnectConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = LocalView.current

    var torchEnabled by remember { mutableStateOf(false) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var statusHint by remember {
        mutableStateOf("Point your camera at the QR code shown in ReaMix PC Companion.")
    }
    var statusIsWarning by remember { mutableStateOf(false) }

    val handledFlag = remember { AtomicBoolean(false) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val barcodeScanner = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
        BarcodeScanning.getClient(options)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "qr_laser")
    val scanLineProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "qr_laser_progress"
    )

    DisposableEffect(Unit) {
        onDispose {
            try {
                boundCamera?.cameraControl?.enableTorch(false)
            } catch (_: Exception) {
            }
            barcodeScanner.close()
            analysisExecutor.shutdown()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        ImmersiveWindowEffect()
        val isImmersive = LocalImmersiveMode.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            // Live CameraX Preview + ML Kit QR Analyzer
            AndroidView(
                factory = { ctx ->
                    val previewView = PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                    val providerFuture = ProcessCameraProvider.getInstance(ctx)
                    providerFuture.addListener({
                        try {
                            val cameraProvider = providerFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }

                            val resolutionSelector = ResolutionSelector.Builder()
                                .setResolutionStrategy(
                                    ResolutionStrategy(
                                        Size(1280, 720),
                                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                    )
                                )
                                .build()

                            val imageAnalysis = ImageAnalysis.Builder()
                                .setResolutionSelector(resolutionSelector)
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()

                            imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                val mediaImage = imageProxy.image
                                if (mediaImage == null || handledFlag.get()) {
                                    imageProxy.close()
                                    return@setAnalyzer
                                }

                                val inputImage = InputImage.fromMediaImage(
                                    mediaImage,
                                    imageProxy.imageInfo.rotationDegrees
                                )

                                barcodeScanner.process(inputImage)
                                    .addOnSuccessListener { barcodes ->
                                        if (handledFlag.get()) return@addOnSuccessListener
                                        for (barcode in barcodes) {
                                            val raw = barcode.rawValue ?: continue
                                            val parsed = ReaMixQrUriParser.parse(raw)
                                            if (parsed != null) {
                                                if (handledFlag.compareAndSet(false, true)) {
                                                    ContextCompat.getMainExecutor(ctx).execute {
                                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                                        onQrConfigScanned(parsed)
                                                    }
                                                }
                                                break
                                            } else {
                                                ContextCompat.getMainExecutor(ctx).execute {
                                                    statusIsWarning = true
                                                    statusHint = "Not a ReaMix Quick-Connect QR code. Scan the QR code inside ReaMix PC Companion."
                                                }
                                            }
                                        }
                                    }
                                    .addOnCompleteListener {
                                        imageProxy.close()
                                    }
                            }

                            cameraProvider.unbindAll()
                            val camera = cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                imageAnalysis
                            )
                            boundCamera = camera
                            hasFlashUnit = camera.cameraInfo.hasFlashUnit()
                        } catch (exc: Exception) {
                            statusIsWarning = true
                            statusHint = "Unable to start camera: ${exc.localizedMessage ?: "Camera unavailable"}"
                        }
                    }, ContextCompat.getMainExecutor(ctx))

                    previewView
                },
                modifier = Modifier.fillMaxSize()
            )

            // Studio Dark Scrim with Clear Center Cutout + Cyan Viewfinder Brackets + Scan Line
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            ) {
                val frameSide = (minOf(size.width, size.height) * 0.64f).coerceIn(210.dp.toPx(), 300.dp.toPx())
                val left = (size.width - frameSide) / 2f
                val top = (size.height - frameSide) / 2f
                val rect = Rect(left, top, left + frameSide, top + frameSide)

                // Dark dimmed outer overlay
                drawRect(color = Color(0xB80B0E14))

                // Transparent cutout hole
                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = rect.topLeft,
                    size = rect.size,
                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                    blendMode = BlendMode.Clear
                )

                // Subtle cyan border
                drawRoundRect(
                    color = StudioColors.SelectedAccent.copy(alpha = 0.35f),
                    topLeft = rect.topLeft,
                    size = rect.size,
                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx())
                )

                // Crisp cyan corner brackets
                val cornerLen = 28.dp.toPx()
                val strokeW = 3.8.dp.toPx()
                val accent = StudioColors.SelectedAccent

                // Top-Left
                drawLine(accent, Offset(rect.left, rect.top + cornerLen), Offset(rect.left, rect.top), strokeW, StrokeCap.Round)
                drawLine(accent, Offset(rect.left, rect.top), Offset(rect.left + cornerLen, rect.top), strokeW, StrokeCap.Round)
                // Top-Right
                drawLine(accent, Offset(rect.right - cornerLen, rect.top), Offset(rect.right, rect.top), strokeW, StrokeCap.Round)
                drawLine(accent, Offset(rect.right, rect.top), Offset(rect.right, rect.top + cornerLen), strokeW, StrokeCap.Round)
                // Bottom-Left
                drawLine(accent, Offset(rect.left, rect.bottom - cornerLen), Offset(rect.left, rect.bottom), strokeW, StrokeCap.Round)
                drawLine(accent, Offset(rect.left, rect.bottom), Offset(rect.left + cornerLen, rect.bottom), strokeW, StrokeCap.Round)
                // Bottom-Right
                drawLine(accent, Offset(rect.right - cornerLen, rect.bottom), Offset(rect.right, rect.bottom), strokeW, StrokeCap.Round)
                drawLine(accent, Offset(rect.right, rect.bottom), Offset(rect.right, rect.bottom - cornerLen), strokeW, StrokeCap.Round)

                // Animated cyan scan laser inside viewfinder
                val laserY = rect.top + 14.dp.toPx() + scanLineProgress * (rect.height - 28.dp.toPx())
                drawLine(
                    color = accent.copy(alpha = 0.85f),
                    start = Offset(rect.left + 12.dp.toPx(), laserY),
                    end = Offset(rect.right - 12.dp.toPx(), laserY),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Top Overlay Header: Title + Torch Toggle + Cancel
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .then(if (isImmersive) Modifier.displayCutoutPadding() else Modifier.statusBarsPadding())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xCC1B1F27))
                        .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cancel",
                        tint = StudioColors.TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Cancel",
                        color = StudioColors.TextPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Text(
                    text = "SCAN PC QR CODE",
                    color = StudioColors.SelectedAccent,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )

                if (hasFlashUnit) {
                    IconButton(
                        onClick = {
                            val next = !torchEnabled
                            torchEnabled = next
                            boundCamera?.cameraControl?.enableTorch(next)
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (torchEnabled) StudioColors.SelectedAccent.copy(alpha = 0.25f)
                                else Color(0xCC1B1F27)
                            )
                            .border(
                                1.dp,
                                if (torchEnabled) StudioColors.SelectedAccent else StudioColors.Border,
                                CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                            contentDescription = if (torchEnabled) "Turn Flashlight Off" else "Turn Flashlight On",
                            tint = if (torchEnabled) StudioColors.SelectedAccent else StudioColors.TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(40.dp))
                }
            }

            // Bottom Hint Pill
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .then(if (isImmersive) Modifier else Modifier.navigationBarsPadding())
                    .padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xD91B1F27))
                        .border(
                            1.dp,
                            if (statusIsWarning) StudioColors.SoloActive else StudioColors.SelectedAccent.copy(alpha = 0.55f),
                            RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = statusHint,
                        color = if (statusIsWarning) StudioColors.SoloActive else StudioColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
