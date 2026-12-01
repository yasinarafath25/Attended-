package com.company.attendants.sync

import com.company.attendants.domain.model.Employee
import com.company.attendants.domain.model.SalaryStructure
import com.company.attendants.domain.model.UserRole
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/** Editable employee fields (everything except id, PIN, device binding and active flag). */
@Serializable
data class EmployeeProfile(
    val employeeCode: String,
    val fullName: String,
    val fullNameAr: String = "",
    val fullNameBn: String = "",
    val email: String = "",
    val phone: String = "",
    val role: UserRole = UserRole.EMPLOYEE,
    val department: String = "",
    val designation: String = "",
    val branchId: String,
    val shiftId: String,
    val joiningDate: LocalDate,
    val isFieldStaff: Boolean = false,
    val salaryStructure: SalaryStructure,
    val annualLeaveBalance: Int = 21,
    val sickLeaveBalance: Int = 14,
    val casualLeaveBalance: Int = 7
) {
    fun applyTo(e: Employee): Employee = e.copy(
        employeeCode = employeeCode.trim(),
        fullName = fullName.trim(),
        fullNameAr = fullNameAr.trim(),
        fullNameBn = fullNameBn.trim(),
        email = email.trim(),
        phone = phone.trim(),
        role = role,
        department = department.trim(),
        designation = designation.trim(),
        branchId = branchId,
        shiftId = shiftId,
        joiningDate = joiningDate,
        isFieldStaff = isFieldStaff,
        salaryStructure = salaryStructure,
        annualLeaveBalance = annualLeaveBalance,
        sickLeaveBalance = sickLeaveBalance,
        casualLeaveBalance = casualLeaveBalance
    )

    companion object {
        fun from(e: Employee) = EmployeeProfile(
            employeeCode = e.employeeCode,
            fullName = e.fullName,
            fullNameAr = e.fullNameAr,
            fullNameBn = e.fullNameBn,
            email = e.email,
            phone = e.phone,
            role = e.role,
            department = e.department,
            designation = e.designation,
            branchId = e.branchId,
            shiftId = e.shiftId,
            joiningDate = e.joiningDate,
            isFieldStaff = e.isFieldStaff,
            salaryStructure = e.salaryStructure,
            annualLeaveBalance = e.annualLeaveBalance,
            sickLeaveBalance = e.sickLeaveBalance,
            casualLeaveBalance = e.casualLeaveBalance
        )
    }
}

/** Who may manage people/shifts, and input rules shared by app UI, reducer and server. */
object ManagementRules {
    const val MIN_PIN = 4
    const val MAX_PIN = 8

    fun canManagePeople(role: UserRole) = role == UserRole.SUPER_ADMIN || role == UserRole.HR_ADMIN

    /** Returns an error message or null if the PIN is acceptable. */
    fun validatePin(pin: String): String? = when {
        pin.length !in MIN_PIN..MAX_PIN -> "PIN must be $MIN_PIN-$MAX_PIN digits."
        !pin.all { it.isDigit() } -> "PIN must contain digits only."
        pin.toSet().size == 1 -> "PIN cannot be the same digit repeated."
        else -> null
    }

    const val MIN_GEOFENCE_M = 20.0
    const val MAX_GEOFENCE_M = 5000.0

    /** Returns an error message or null if the branch fields are acceptable. */
    fun validateBranch(name: String, latitude: Double, longitude: Double, radiusMeters: Double): String? = when {
        name.isBlank() -> "Branch name is required."
        latitude !in -90.0..90.0 -> "Latitude must be between -90 and 90."
        longitude !in -180.0..180.0 -> "Longitude must be between -180 and 180."
        latitude == 0.0 && longitude == 0.0 -> "Set the branch location (latitude/longitude)."
        radiusMeters !in MIN_GEOFENCE_M..MAX_GEOFENCE_M -> "Geofence radius must be ${MIN_GEOFENCE_M.toInt()}-${MAX_GEOFENCE_M.toInt()} m."
        else -> null
    }

    /** "HH:MM" -> minute of day, or null if invalid. */
    fun parseClock(text: String): Int? {
        val parts = text.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    fun formatClock(minute: Int): String =
        "${(minute / 60).toString().padStart(2, '0')}:${(minute % 60).toString().padStart(2, '0')}"

    /**
     * Next employee code by serial: EMP001, EMP002 … (after the highest EMPnnn already used).
     * Other codes (ADMIN, HR002…) are ignored, so the staff serial keeps going.
     */
    fun nextEmployeeCode(existingCodes: Collection<String>, prefix: String = "EMP"): String {
        val pattern = Regex("^${Regex.escape(prefix)}(\\d+)$", RegexOption.IGNORE_CASE)
        val numbers = existingCodes.mapNotNull { pattern.find(it.trim())?.groupValues?.get(1) }
        val width = maxOf(3, numbers.maxOfOrNull { it.length } ?: 3)
        val taken = existingCodes.map { it.trim().uppercase() }.toSet()
        var next = (numbers.maxOfOrNull { it.toLong() } ?: 0L) + 1
        while ("$prefix${next.toString().padStart(width, '0')}".uppercase() in taken) next++
        return prefix + next.toString().padStart(width, '0')
    }

    /** Working minutes between two clock times (overnight allowed: 22:00 → 06:00 = 8 h). */
    fun shiftLength(startMinute: Int, endMinute: Int): Int = ((endMinute - startMinute) % 1440 + 1440) % 1440
}
