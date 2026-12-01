package com.company.attendants.domain.model

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

@Serializable
enum class VerificationMethod {
    FACE_BIOMETRIC,
    FINGERPRINT,
    PIN_CODE,
    LIVE_SELFIE,
    WIFI_QR,
    FIELD_GPS
}

@Serializable
enum class AttendanceStatus {
    PRESENT,
    LATE,
    HALF_DAY,
    ABSENT,
    ON_LEAVE,
    MISSION,
    HOLIDAY
}

@Serializable
data class BreakLog(
    val startMinute: Int,
    val endMinute: Int? = null,
    /** Face photos (and server match scores) when leaving for and returning from the break. */
    val startSelfiePhotoId: String? = null,
    val endSelfiePhotoId: String? = null,
    val startFaceMatchScore: Double? = null,
    val endFaceMatchScore: Double? = null
) {
    fun durationMinutes(fallbackCurrentMinute: Int): Int {
        val end = endMinute ?: fallbackCurrentMinute
        return (end - startMinute).coerceAtLeast(0)
    }
}

@Serializable
data class AttendanceRecord(
    val id: String,
    val employeeId: String,
    val date: LocalDate,
    val branchId: String,
    val checkInMinute: Int? = null,
    val checkOutMinute: Int? = null,
    val breaks: List<BreakLog> = emptyList(),
    val verificationMethod: VerificationMethod = VerificationMethod.FACE_BIOMETRIC,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val distanceFromBranchMeters: Double? = null,
    val isWithinGeofence: Boolean = true,
    val isMockLocationSuspected: Boolean = false,
    val status: AttendanceStatus = AttendanceStatus.PRESENT,
    val lateMinutes: Int = 0,
    val earlyLeaveMinutes: Int = 0,
    val workedMinutes: Int = 0,
    val overtimeMinutes: Int = 0,
    val isHolidayWork: Boolean = false,
    val synced: Boolean = true,
    val note: String = "",
    /** Live selfie taken at check-in (photo id; the image is stored separately). */
    val selfiePhotoId: String? = null,
    /** HR's look at the selfie vs. the employee's reference photo (APPROVED automatically when the server matched it). */
    val faceReview: FaceReview = FaceReview.NOT_REVIEWED,
    /** Server face-match similarity (0..1) of the selfie vs. the HR photo; null = not matched by the server. */
    val faceMatchScore: Double? = null,
    /** Live selfie taken at check-out, and its server match score. */
    val checkOutSelfiePhotoId: String? = null,
    val checkOutFaceMatchScore: Double? = null
)

@Serializable
enum class FaceReview {
    NOT_REVIEWED,
    APPROVED,
    FLAGGED
}
