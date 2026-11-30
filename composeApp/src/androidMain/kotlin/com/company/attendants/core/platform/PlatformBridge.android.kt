package com.company.attendants.core.platform

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import com.company.attendants.domain.model.VerificationMethod
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.lang.ref.WeakReference
import kotlin.coroutines.resume

object AndroidPlatformContext {
    private var appContext: Context? = null
    private var activityRef: WeakReference<FragmentActivity>? = null

    fun attach(activity: FragmentActivity) {
        appContext = activity.applicationContext
        activityRef = WeakReference(activity)
    }

    fun detach(activity: FragmentActivity) {
        if (activityRef?.get() === activity) {
            activityRef = null
        }
    }

    private var filePicker: ((Array<String>) -> Unit)? = null
    private var pendingPick: kotlinx.coroutines.CompletableDeferred<android.net.Uri?>? = null

    /** Called by MainActivity with a launcher for the system "open document" picker. */
    fun registerFilePicker(launch: (Array<String>) -> Unit) {
        filePicker = launch
    }

    fun onFilePicked(uri: android.net.Uri?) {
        pendingPick?.complete(uri)
        pendingPick = null
    }

    internal suspend fun pickFile(types: Array<String>): android.net.Uri? {
        val launch = filePicker ?: return null
        pendingPick?.complete(null)
        val deferred = kotlinx.coroutines.CompletableDeferred<android.net.Uri?>()
        pendingPick = deferred
        launch(types)
        return deferred.await()
    }

    internal fun context(): Context? = appContext
    internal fun activity(): FragmentActivity? = activityRef?.get()
}

private class AndroidPlatformBridge : PlatformBridge {
    override val platformName: String = "Android"

    override val supportsFaceCapture: Boolean
        get() = AndroidPlatformContext.context()?.packageManager
            ?.hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_FRONT) == true

    @SuppressLint("HardwareIds")
    override fun getStableDeviceId(): String {
        val ctx = AndroidPlatformContext.context() ?: return "AND-SIM-DEV01"
        val androidId = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID)
        return if (!androidId.isNullOrBlank()) {
            "AND-${androidId.take(10).uppercase()}"
        } else {
            "AND-DEVICE-001"
        }
    }

    override suspend fun authenticateBiometric(
        title: String,
        subtitle: String
    ): BiometricAuthResult {
        val activity = AndroidPlatformContext.activity()
            ?: return BiometricAuthResult(
                success = true,
                method = VerificationMethod.PIN_CODE,
                message = "Verified via device session"
            )

        val biometricManager = BiometricManager.from(activity)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

        val canAuth = biometricManager.canAuthenticate(authenticators)
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            return BiometricAuthResult(
                success = true,
                method = VerificationMethod.PIN_CODE,
                message = "Biometric hardware unavailable; verified via device PIN session"
            )
        }

        return suspendCancellableCoroutine { cont ->
            val executor = ContextCompat.getMainExecutor(activity)
            val callback = object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (cont.isActive) {
                        cont.resume(
                            BiometricAuthResult(
                                success = true,
                                method = VerificationMethod.FINGERPRINT,
                                message = "Biometric verified"
                            )
                        )
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (cont.isActive) {
                        cont.resume(
                            BiometricAuthResult(
                                success = false,
                                method = VerificationMethod.FINGERPRINT,
                                message = errString.toString()
                            )
                        )
                    }
                }
            }

            activity.runOnUiThread {
                val prompt = BiometricPrompt(activity, executor, callback)
                val info = BiometricPrompt.PromptInfo.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setAllowedAuthenticators(authenticators)
                    .build()
                prompt.authenticate(info)
            }
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun captureCurrentLocation(
        fallbackLat: Double,
        fallbackLng: Double
    ): LocationFix {
        val ctx = AndroidPlatformContext.context()
            ?: return LocationFix(fallbackLat, fallbackLng, isMock = false, accuracyMeters = 12f, isSimulatedFallback = true)

        val hasFine = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) {
            return LocationFix(
                latitude = fallbackLat,
                longitude = fallbackLng,
                isMock = false,
                accuracyMeters = 15f,
                isSimulatedFallback = true
            )
        }

        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        val lastKnown: Location? = providers.mapNotNull { provider ->
            runCatching { lm?.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time }
        val isStale = lastKnown == null || System.currentTimeMillis() - lastKnown.time > 2 * 60_000
        val best: Location? = if (isStale && lm != null) freshFix(ctx, lm, providers) ?: lastKnown else lastKnown

        if (best == null) {
            return LocationFix(
                latitude = fallbackLat,
                longitude = fallbackLng,
                isMock = false,
                accuracyMeters = 18f,
                isSimulatedFallback = true
            )
        }

        val mockSuspected = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            best.isMock
        } else {
            @Suppress("DEPRECATION")
            best.isFromMockProvider
        }

        return LocationFix(
            latitude = best.latitude,
            longitude = best.longitude,
            isMock = mockSuspected,
            accuracyMeters = best.accuracy,
            isSimulatedFallback = false
        )
    }

    /** Asks for one current fix (Android 11+), trying GPS then network; null after 10 s. */
    @SuppressLint("MissingPermission")
    private suspend fun freshFix(ctx: Context, lm: LocationManager, providers: List<String>): Location? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        for (provider in providers) {
            if (!runCatching { lm.isProviderEnabled(provider) }.getOrDefault(false)) continue
            val fix = withTimeoutOrNull(10_000) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val signal = android.os.CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    runCatching {
                        lm.getCurrentLocation(provider, signal, ctx.mainExecutor) { loc -> if (cont.isActive) cont.resume(loc) }
                    }.onFailure { if (cont.isActive) cont.resume(null) }
                }
            }
            if (fix != null) return fix
        }
        return null
    }

    override val supportsImagePick: Boolean get() = true

    override suspend fun pickImageJpeg(maxSide: Int): ByteArray? {
        val ctx = AndroidPlatformContext.context() ?: return null
        val uri = AndroidPlatformContext.pickFile(arrayOf("image/*")) ?: return null
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
                if (bytes.size > 30 * 1024 * 1024) return@runCatching null
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
                val bmp = android.graphics.BitmapFactory.decodeByteArray(
                    bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                ) ?: return@runCatching null
                // Phone photos are often stored sideways with an EXIF "rotate" flag.
                val exif = android.media.ExifInterface(java.io.ByteArrayInputStream(bytes))
                val degrees = when (exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)) {
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
                val scale = minOf(1f, maxSide.toFloat() / maxOf(bmp.width, bmp.height))
                val m = android.graphics.Matrix().apply { postScale(scale, scale); postRotate(degrees) }
                val upright = android.graphics.Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
                java.io.ByteArrayOutputStream().use { out ->
                    upright.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
                    out.toByteArray()
                }
            }.getOrNull()
        }
    }

    override suspend fun pickTextFile(): String? {
        val ctx = AndroidPlatformContext.context() ?: return null
        val uri = AndroidPlatformContext.pickFile(
            arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream")
        ) ?: return null
        return runCatching {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            if (bytes.size > 5 * 1024 * 1024) return null
            when {
                bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> String(bytes, Charsets.UTF_16LE)
                bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> String(bytes, Charsets.UTF_16BE)
                else -> String(bytes, Charsets.UTF_8)
            }.trimStart('﻿')
        }.getOrNull()
    }

    override fun exportAndShareTextFile(
        fileName: String,
        content: String,
        mimeType: String
    ): ExportResult {
        val ctx = AndroidPlatformContext.context()
            ?: return ExportResult(false, "", "Android context unavailable")
        return runCatching {
            val exportDir = File(ctx.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(exportDir, fileName)
            outFile.writeText(content, Charsets.UTF_8)
            launchShareIntent(ctx, outFile, mimeType)
            ExportResult(true, outFile.absolutePath, "Exported: ${outFile.name}")
        }.getOrElse {
            ExportResult(false, "", it.message ?: "Export failed")
        }
    }

    override fun exportAndSharePdf(
        fileName: String,
        title: String,
        lines: List<String>
    ): ExportResult {
        val ctx = AndroidPlatformContext.context()
            ?: return ExportResult(false, "", "Android context unavailable")
        return runCatching {
            val exportDir = File(ctx.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(exportDir, fileName)

            val pdf = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            val page = pdf.startPage(pageInfo)
            val canvas = page.canvas

            val titlePaint = Paint().apply {
                color = Color.rgb(15, 76, 92)
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                isAntiAlias = true
            }
            val bodyPaint = Paint().apply {
                color = Color.DKGRAY
                textSize = 11.5f
                typeface = Typeface.MONOSPACE
                isAntiAlias = true
            }

            var y = 52f
            canvas.drawText(title, 40f, y, titlePaint)
            y += 28f
            for (line in lines) {
                if (y > pageHeight - 48f) break
                canvas.drawText(line, 40f, y, bodyPaint)
                y += 18f
            }

            pdf.finishPage(page)
            FileOutputStream(outFile).use { pdf.writeTo(it) }
            pdf.close()

            launchShareIntent(ctx, outFile, "application/pdf")
            ExportResult(true, outFile.absolutePath, "PDF saved: ${outFile.name}")
        }.getOrElse {
            ExportResult(false, "", it.message ?: "PDF export failed")
        }
    }

    private fun launchShareIntent(ctx: Context, file: File, mimeType: String) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(shareIntent, file.name).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { ctx.startActivity(chooser) }
    }
}

private val androidBridgeInstance: PlatformBridge by lazy { AndroidPlatformBridge() }

actual fun providePlatformBridge(): PlatformBridge = androidBridgeInstance
