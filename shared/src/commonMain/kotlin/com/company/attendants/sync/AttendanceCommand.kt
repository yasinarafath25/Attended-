package com.company.attendants.sync

import com.company.attendants.domain.model.AssetCategory
import com.company.attendants.domain.model.AttendanceStatus
import com.company.attendants.domain.model.Branch
import com.company.attendants.domain.model.HrLetterType
import com.company.attendants.domain.model.NotificationChannel
import com.company.attendants.domain.model.RequestType
import com.company.attendants.domain.model.Shift
import com.company.attendants.domain.model.VerificationMethod
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator

/**
 * Every change to app data is expressed as a command.
 * The phone applies it immediately (offline-first) and queues it; the server applies the
 * same command with the same [CommandReducer], so both sides end up with identical data.
 */
@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("kind")
sealed interface AttendanceCommand {

    @Serializable
    @SerialName("check_in")
    data class CheckIn(
        val employeeId: String,
        val minuteOfDay: Int,
        val verificationMethod: VerificationMethod,
        val latitude: Double,
        val longitude: Double,
        val isMockLocation: Boolean,
        val isFieldRemote: Boolean,
        val note: String = "",
        /** Live selfie photo id (uploaded separately), when face verification was done with the camera. */
        val selfiePhotoId: String? = null,
        /** The blink/liveness check passed on the device. */
        val livenessPassed: Boolean = false,
        /**
         * Similarity of the selfie to the HR reference photo (0..1), filled in ONLY by the server after
         * it matched the faces. A value sent by a device is always replaced by the server.
         */
        val faceMatchScore: Double? = null
    ) : AttendanceCommand

    @Serializable
    @SerialName("toggle_break")
    data class ToggleBreak(
        val employeeId: String,
        val minuteOfDay: Int,
        /** Live selfie when going on / coming back from a break (meal, prayer...). */
        val selfiePhotoId: String? = null,
        val livenessPassed: Boolean = false,
        /** FACE_BIOMETRIC = device Face ID (iPhone) instead of the camera check. */
        val verificationMethod: VerificationMethod? = null,
        /** Filled in ONLY by the server after matching the selfie with the HR photo. */
        val faceMatchScore: Double? = null
    ) : AttendanceCommand

    @Serializable
    @SerialName("check_out")
    data class CheckOut(
        val employeeId: String,
        val minuteOfDay: Int,
        /** Live selfie taken when leaving (same face check as check-in). */
        val selfiePhotoId: String? = null,
        val livenessPassed: Boolean = false,
        /** FACE_BIOMETRIC = device Face ID (iPhone) instead of the camera check. */
        val verificationMethod: VerificationMethod? = null,
        /** Filled in ONLY by the server after matching the selfie with the HR photo. */
        val faceMatchScore: Double? = null
    ) : AttendanceCommand

    @Serializable
    @SerialName("submit_request")
    data class SubmitRequest(
        val employeeId: String,
        val type: RequestType,
        val title: String,
        val reason: String,
        val startDate: LocalDate,
        val endDate: LocalDate,
        val hours: Double? = null,
        val amount: Double? = null,
        val attachmentName: String? = null
    ) : AttendanceCommand

    @Serializable
    @SerialName("review_request")
    data class ReviewRequest(val requestId: String, val approve: Boolean, val note: String = "") : AttendanceCommand

    @Serializable
    @SerialName("bind_device")
    data class BindDevice(val employeeId: String, val deviceId: String) : AttendanceCommand

    @Serializable
    @SerialName("reset_device")
    data class ResetDevice(val employeeId: String) : AttendanceCommand

    @Serializable
    @SerialName("update_geofence")
    data class UpdateGeofence(val branchId: String, val radiusMeters: Double) : AttendanceCommand

    @Serializable
    @SerialName("add_branch")
    data class AddBranch(
        val name: String,
        val city: String,
        val latitude: Double,
        val longitude: Double,
        val radiusMeters: Double
    ) : AttendanceCommand

    @Serializable
    @SerialName("manual_override")
    data class ManualOverride(
        val employeeId: String,
        val status: AttendanceStatus,
        val overtimeMinutes: Int,
        val reason: String
    ) : AttendanceCommand

    @Serializable
    @SerialName("assign_field_task")
    data class AssignFieldTask(
        val employeeId: String,
        val title: String,
        val clientName: String,
        val locationName: String
    ) : AttendanceCommand

    @Serializable
    @SerialName("advance_field_task")
    data class AdvanceFieldTask(val taskId: String, val note: String = "") : AttendanceCommand

    @Serializable
    @SerialName("add_salafa")
    data class AddSalafa(
        val employeeId: String,
        val totalAmount: Double,
        val monthlyInstallment: Double,
        val reason: String
    ) : AttendanceCommand

    @Serializable
    @SerialName("issue_hr_letter")
    data class IssueHrLetter(val employeeId: String, val type: HrLetterType, val summary: String) : AttendanceCommand

    @Serializable
    @SerialName("add_asset")
    data class AddAsset(
        val employeeId: String,
        val assetTag: String,
        val category: AssetCategory,
        val modelName: String
    ) : AttendanceCommand

    @Serializable
    @SerialName("broadcast_notice")
    data class BroadcastNotice(
        val title: String,
        val body: String,
        val targetBranchId: String? = null,
        val channels: Set<NotificationChannel>
    ) : AttendanceCommand

    // ---------------------------------------------------------------- people & shift management

    /** [pin] is plain on the device; the server replaces it with a hash before applying. */
    @Serializable
    @SerialName("create_employee")
    data class CreateEmployee(val profile: EmployeeProfile, val pin: String) : AttendanceCommand

    @Serializable
    @SerialName("update_employee")
    data class UpdateEmployee(val employeeId: String, val profile: EmployeeProfile) : AttendanceCommand

    @Serializable
    @SerialName("set_employee_pin")
    data class SetEmployeePin(val employeeId: String, val pin: String) : AttendanceCommand

    @Serializable
    @SerialName("set_employee_active")
    data class SetEmployeeActive(val employeeId: String, val active: Boolean) : AttendanceCommand

    /** Blank [Shift.id] creates a new shift. */
    @Serializable
    @SerialName("upsert_shift")
    data class UpsertShift(val shift: Shift) : AttendanceCommand

    @Serializable
    @SerialName("delete_shift")
    data class DeleteShift(val shiftId: String) : AttendanceCommand

    /** Edit an existing branch (name, location, geofence, Wi-Fi, QR token). */
    @Serializable
    @SerialName("update_branch")
    data class UpdateBranch(val branch: Branch) : AttendanceCommand

    @Serializable
    @SerialName("delete_branch")
    data class DeleteBranch(val branchId: String) : AttendanceCommand

    /** HR marks a check-in selfie as matching (or not) the employee's reference photo. */
    @Serializable
    @SerialName("review_face")
    data class ReviewFace(val recordId: String, val approved: Boolean) : AttendanceCommand

    /** HR registers the employee's reference face photo (uploaded separately as [photoId]). */
    @Serializable
    @SerialName("enroll_face")
    data class EnrollFace(val employeeId: String, val photoId: String) : AttendanceCommand

    /** HR removes the reference photo (a new one must be added before face check-in works again). */
    @Serializable
    @SerialName("reset_face")
    data class ResetFace(val employeeId: String) : AttendanceCommand

    @Serializable
    @SerialName("set_face_verification")
    data class SetFaceVerification(val required: Boolean) : AttendanceCommand

    /** HR turns the face check for breaks (meal, prayer...) on or off. */
    @Serializable
    @SerialName("set_break_face_verification")
    data class SetBreakFaceVerification(val required: Boolean) : AttendanceCommand

    @Serializable
    @SerialName("update_company_name")
    data class UpdateCompanyName(val companyName: String) : AttendanceCommand

    /** Audit-only entry (e.g. a WPS export happened on a device). */
    @Serializable
    @SerialName("record_audit")
    data class RecordAudit(val action: String, val targetSummary: String, val details: String) : AttendanceCommand
}

/** A command plus who issued it and when. [id] is globally unique and makes sync idempotent. */
@Serializable
data class CommandEnvelope(
    val id: String,
    val actorId: String,
    val date: LocalDate,
    val timestampLabel: String,
    val command: AttendanceCommand
)
