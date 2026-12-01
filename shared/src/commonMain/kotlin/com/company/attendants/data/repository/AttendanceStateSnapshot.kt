package com.company.attendants.data.repository

import com.company.attendants.domain.model.AdvanceLoan
import com.company.attendants.domain.model.AttendanceRecord
import com.company.attendants.domain.model.AuditLogEntry
import com.company.attendants.domain.model.Branch
import com.company.attendants.domain.model.CompanyAsset
import com.company.attendants.domain.model.Employee
import com.company.attendants.domain.model.EmployeeDocument
import com.company.attendants.domain.model.FieldTask
import com.company.attendants.domain.model.HrLetter
import com.company.attendants.domain.model.NoticeItem
import com.company.attendants.domain.model.Shift
import com.company.attendants.domain.model.StaffRequest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** JSON codec for persisting [AttendanceStateSnapshot]; tolerant to added/removed fields. */
val SnapshotJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/** Whole app data set. Serialized as JSON for on-device persistence. */
@Serializable
data class AttendanceStateSnapshot(
    val companyName: String = "Al-Noor Contracting & Tech LLC",
    val activeMonthLabel: String = "November 2026",
    val today: LocalDate,
    val offlineModeSimulated: Boolean = false,
    /** Company rule: check-in needs face verification (live selfie, or device Face ID on iPhone). */
    val faceVerificationRequired: Boolean = true,
    /** Company rule (HR switch, off by default): breaks (meal, prayer...) also need a face check, going and coming back. */
    val breakFaceVerificationRequired: Boolean = false,
    /** Set by the server: it matches every check-in selfie with the HR photo (no match = no attendance). */
    val serverFaceMatching: Boolean = false,
    val branches: List<Branch> = emptyList(),
    val shifts: List<Shift> = emptyList(),
    val employees: List<Employee> = emptyList(),
    val attendanceRecords: List<AttendanceRecord> = emptyList(),
    val requests: List<StaffRequest> = emptyList(),
    val documents: List<EmployeeDocument> = emptyList(),
    val advances: List<AdvanceLoan> = emptyList(),
    val fieldTasks: List<FieldTask> = emptyList(),
    val assets: List<CompanyAsset> = emptyList(),
    val hrLetters: List<HrLetter> = emptyList(),
    val notices: List<NoticeItem> = emptyList(),
    val auditLogs: List<AuditLogEntry> = emptyList()
)
