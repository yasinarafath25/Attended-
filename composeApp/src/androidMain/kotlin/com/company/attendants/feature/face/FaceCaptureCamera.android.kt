package com.company.attendants.feature.face

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
actual fun FaceCaptureCamera(
    modifier: Modifier,
    onStep: (LivenessStep) -> Unit,
    onCaptured: (ByteArray) -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnStep by rememberUpdatedState(onStep)
    val currentOnCaptured by rememberUpdatedState(onCaptured)
    val currentOnError by rememberUpdatedState(onError)

    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (!granted) currentOnError("Camera permission is needed for face verification. Allow it in Settings.")
    }
    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }
    if (!hasPermission) return

    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val tracker = remember { LivenessTracker() }
    val captured = remember { AtomicBoolean(false) }
    val detector = remember {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL) // eye-open probabilities
                .setMinFaceSize(0.15f)
                .build()
        )
    }

    DisposableEffect(lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)
        providerFuture.addListener({
            val provider = runCatching { providerFuture.get() }.getOrElse {
                currentOnError("Camera unavailable: ${it.message}")
                return@addListener
            }
            val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(analysisExecutor) { proxy ->
                analyze(proxy, detector, tracker, captured,
                    onStep = { step -> mainExecutor.execute { currentOnStep(step) } },
                    onJpeg = { jpeg -> mainExecutor.execute { currentOnCaptured(jpeg) } })
            }
            runCatching {
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis)
            }.onFailure { currentOnError("Front camera not available: ${it.message}") }
        }, mainExecutor)

        onDispose {
            runCatching { providerFuture.get().unbindAll() }
            detector.close()
            analysisExecutor.shutdown()
        }
    }

    AndroidView(factory = { previewView }, modifier = modifier)
}

@OptIn(ExperimentalGetImage::class)
private fun analyze(
    proxy: ImageProxy,
    detector: com.google.mlkit.vision.face.FaceDetector,
    tracker: LivenessTracker,
    captured: AtomicBoolean,
    onStep: (LivenessStep) -> Unit,
    onJpeg: (ByteArray) -> Unit
) {
    val media = proxy.image
    if (media == null || captured.get()) {
        proxy.close()
        return
    }
    val rotation = proxy.imageInfo.rotationDegrees
    val uprightWidth = if (rotation == 90 || rotation == 270) proxy.height else proxy.width
    detector.process(InputImage.fromMediaImage(media, rotation))
        .addOnSuccessListener { faces ->
            val face = faces.maxByOrNull { it.boundingBox.width() }
            val step = tracker.update(
                FaceObservation(
                    faceCount = faces.size,
                    faceWidthRatio = (face?.boundingBox?.width() ?: 0) / uprightWidth.toFloat(),
                    yawDegrees = face?.headEulerAngleY ?: 0f,
                    leftEyeOpen = face?.leftEyeOpenProbability,
                    rightEyeOpen = face?.rightEyeOpenProbability
                )
            )
            onStep(step)
            if (step == LivenessStep.DONE && face != null && captured.compareAndSet(false, true)) {
                runCatching { faceJpeg(proxy, rotation, face) }.getOrNull()?.let(onJpeg)
            }
        }
        .addOnCompleteListener { proxy.close() }
}

/** Upright, cropped (face + margin), mirrored like a selfie, max 360 px, JPEG ~20-40 KB. */
private fun faceJpeg(proxy: ImageProxy, rotation: Int, face: Face): ByteArray {
    val raw = proxy.toBitmap()
    val upright = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
    val box = face.boundingBox
    val margin = (box.width() * 0.35f).toInt()
    val crop = Rect(
        (box.left - margin).coerceAtLeast(0),
        (box.top - margin).coerceAtLeast(0),
        (box.right + margin).coerceAtMost(upright.width),
        (box.bottom + margin).coerceAtMost(upright.height)
    )
    val cropped = Bitmap.createBitmap(upright, crop.left, crop.top, crop.width().coerceAtLeast(1), crop.height().coerceAtLeast(1))
    val scale = (360f / maxOf(cropped.width, cropped.height)).coerceAtMost(1f)
    val mirror = Matrix().apply { postScale(-scale, scale) }
    val out = Bitmap.createBitmap(cropped, 0, 0, cropped.width, cropped.height, mirror, true)
    return ByteArrayOutputStream().use { stream ->
        out.compress(Bitmap.CompressFormat.JPEG, 80, stream)
        stream.toByteArray()
    }
}
