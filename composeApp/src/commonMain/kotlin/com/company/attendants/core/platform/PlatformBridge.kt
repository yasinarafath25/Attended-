package com.company.attendants.core.platform

import com.company.attendants.domain.model.VerificationMethod

data class BiometricAuthResult(
    val success: Boolean,
    val method: VerificationMethod,
    val message: String
)

data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    val isMock: Boolean,
    val accuracyMeters: Float,
    val isSimulatedFallback: Boolean = false
)

data class ExportResult(
    val success: Boolean,
    val filePath: String,
    val message: String
)

interface PlatformBridge {
    val platformName: String
    fun getStableDeviceId(): String
    suspend fun authenticateBiometric(title: String, subtitle: String): BiometricAuthResult
    suspend fun captureCurrentLocation(fallbackLat: Double, fallbackLng: Double): LocationFix
    fun exportAndShareTextFile(fileName: String, content: String, mimeType: String): ExportResult
    fun exportAndSharePdf(fileName: String, title: String, lines: List<String>): ExportResult

    /** Lets the user pick a text/CSV file and returns its content, or null if cancelled/unsupported. */
    suspend fun pickTextFile(): String? = null

    /** Lets the user pick a photo from the gallery; returns it upright as a JPEG (longest side <= [maxSide]). */
    suspend fun pickImageJpeg(maxSide: Int = 640): ByteArray? = null

    val supportsImagePick: Boolean get() = false

    /** True when this platform has the in-app camera face check (live selfie + blink). */
    val supportsFaceCapture: Boolean get() = false
}

expect fun providePlatformBridge(): PlatformBridge
