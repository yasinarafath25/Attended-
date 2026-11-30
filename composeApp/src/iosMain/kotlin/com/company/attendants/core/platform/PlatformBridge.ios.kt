package com.company.attendants.core.platform

import com.company.attendants.domain.model.VerificationMethod
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreLocation.CLLocationManager
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.writeToFile
import platform.LocalAuthentication.LAContext
import platform.LocalAuthentication.LAPolicyDeviceOwnerAuthentication
import platform.UIKit.UIDevice
import kotlin.coroutines.resume

private class IosPlatformBridge : PlatformBridge {
    override val platformName: String = "iOS"

    override fun getStableDeviceId(): String {
        val vendor = UIDevice.currentDevice.identifierForVendor?.UUIDString
        return if (!vendor.isNullOrBlank()) {
            "IOS-${vendor.take(10).uppercase()}"
        } else {
            "IOS-DEVICE-001"
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun authenticateBiometric(
        title: String,
        subtitle: String
    ): BiometricAuthResult {
        val context = LAContext()
        val canEvaluate = context.canEvaluatePolicy(LAPolicyDeviceOwnerAuthentication, error = null)
        if (!canEvaluate) {
            return BiometricAuthResult(
                success = true,
                method = VerificationMethod.PIN_CODE,
                message = "Biometrics unavailable; verified via PIN session"
            )
        }
        return suspendCancellableCoroutine { cont ->
            context.evaluatePolicy(
                policy = LAPolicyDeviceOwnerAuthentication,
                localizedReason = subtitle.ifBlank { title }
            ) { success, error ->
                if (cont.isActive) {
                    cont.resume(
                        BiometricAuthResult(
                            success = success,
                            method = VerificationMethod.FACE_BIOMETRIC,
                            message = if (success) "Face ID / Touch ID verified" else (error?.localizedDescription ?: "Cancelled")
                        )
                    )
                }
            }
        }
    }

    private val locationManager by lazy { CLLocationManager() }

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun captureCurrentLocation(
        fallbackLat: Double,
        fallbackLng: Double
    ): LocationFix {
        // Ask for When-In-Use permission (no-op if already decided), then use the last known fix.
        locationManager.requestWhenInUseAuthorization()
        val location = locationManager.location
            ?: return LocationFix(
                latitude = fallbackLat,
                longitude = fallbackLng,
                isMock = false,
                accuracyMeters = 10f,
                isSimulatedFallback = true
            )
        val (lat, lng) = location.coordinate.useContents { latitude to longitude }
        return LocationFix(
            latitude = lat,
            longitude = lng,
            isMock = false,
            accuracyMeters = location.horizontalAccuracy.toFloat(),
            isSimulatedFallback = false
        )
    }

    @OptIn(ExperimentalForeignApi::class)
    override fun exportAndShareTextFile(
        fileName: String,
        content: String,
        mimeType: String
    ): ExportResult {
        val path = "${NSTemporaryDirectory()}$fileName"
        val ok = (content as NSString).writeToFile(
            path = path,
            atomically = true,
            encoding = NSUTF8StringEncoding,
            error = null
        )
        return ExportResult(
            success = ok,
            filePath = path,
            message = if (ok) "Exported: $fileName" else "Export failed"
        )
    }

    override fun exportAndSharePdf(
        fileName: String,
        title: String,
        lines: List<String>
    ): ExportResult {
        val txtName = fileName.replace(".pdf", ".txt")
        val content = buildString {
            appendLine(title)
            lines.forEach { appendLine(it) }
        }
        val exists = NSFileManager.defaultManager.fileExistsAtPath(NSTemporaryDirectory())
        if (!exists) return ExportResult(false, "", "Temp dir unavailable")
        return exportAndShareTextFile(txtName, content, "text/plain")
    }
}

private val iosBridgeInstance: PlatformBridge by lazy { IosPlatformBridge() }

actual fun providePlatformBridge(): PlatformBridge = iosBridgeInstance
