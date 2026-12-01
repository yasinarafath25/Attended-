package com.company.attendants.sync

import com.company.attendants.data.repository.AttendanceStateSnapshot
import com.company.attendants.domain.model.Employee
import kotlinx.serialization.Serializable

/** REST contract between the app and the server. Paths are in [ApiRoutes]. */
object ApiRoutes {
    const val HEALTH = "/health"
    const val LOGIN = "/api/auth/login"
    const val LOGOUT = "/api/auth/logout"
    /** First start only: create the company and its first admin from the app (needs the server's setup code). */
    const val SIGNUP = "/api/auth/signup"
    const val SYNC = "/api/sync"
    /** POST (upload JPEG body) / GET (download) a face photo: /api/photos/{id} */
    const val PHOTOS = "/api/photos"
    /** POST a JPEG (HR): is it a usable reference photo? -> [FaceCheckResponse] */
    const val FACE_CHECK = "/api/face/check"
    /** POST a JPEG (employee): does this live photo match my HR photo? -> [FaceVerifyResponse] */
    const val FACE_VERIFY = "/api/face/verify"
}

@Serializable
data class FaceCheckResponse(val ok: Boolean, val faceCount: Int, val message: String, val enabled: Boolean = true)

@Serializable
data class FaceVerifyResponse(
    /** false = the server does not match faces (photo is only kept for HR review). */
    val enabled: Boolean,
    val match: Boolean,
    val score: Double = 0.0,
    val message: String = ""
)

@Serializable
data class LoginRequest(val identifier: String, val pin: String, val deviceId: String)

@Serializable
data class SignupRequest(
    val companyName: String,
    val adminName: String,
    val adminCode: String,
    val pin: String,
    val deviceId: String,
    /** One-time code printed in the server log on first start (blank in demo / local mode). */
    val setupCode: String = "",
    val currency: String = "BDT"
)

@Serializable
data class LoginResponse(val token: String, val employeeId: String, val snapshot: AttendanceStateSnapshot)

@Serializable
data class SyncRequest(val commands: List<CommandEnvelope> = emptyList())

@Serializable
data class CommandResult(val id: String, val ok: Boolean, val message: String)

@Serializable
data class SyncResponse(
    val snapshot: AttendanceStateSnapshot,
    val results: List<CommandResult> = emptyList(),
    val serverTime: String = ""
)

@Serializable
data class ApiError(val message: String)

/** What a given signed-in user is allowed to see. PINs are always stripped. */
object SnapshotVisibility {
    fun forViewer(snapshot: AttendanceStateSnapshot, viewer: Employee): AttendanceStateSnapshot {
        val stripped = snapshot.copy(employees = snapshot.employees.map { it.copy(pinCode = "") })
        if (viewer.role.hasAdminAccess) return stripped
        val me = viewer.id
        return stripped.copy(
            employees = stripped.employees.filter { it.id == me },
            attendanceRecords = snapshot.attendanceRecords.filter { it.employeeId == me },
            requests = snapshot.requests.filter { it.employeeId == me },
            documents = snapshot.documents.filter { it.employeeId == me },
            advances = snapshot.advances.filter { it.employeeId == me },
            fieldTasks = snapshot.fieldTasks.filter { it.employeeId == me },
            assets = snapshot.assets.filter { it.employeeId == me },
            hrLetters = snapshot.hrLetters.filter { it.employeeId == me },
            notices = snapshot.notices.filter { it.targetBranchId == null || it.targetBranchId == viewer.branchId },
            auditLogs = emptyList()
        )
    }
}
