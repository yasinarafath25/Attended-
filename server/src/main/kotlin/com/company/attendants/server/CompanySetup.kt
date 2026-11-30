package com.company.attendants.server

import com.company.attendants.data.repository.AttendanceStateSnapshot
import com.company.attendants.domain.model.AuditLogEntry
import com.company.attendants.domain.model.Branch
import com.company.attendants.domain.model.CurrencyCode
import com.company.attendants.domain.model.Employee
import com.company.attendants.domain.model.SalaryStructure
import com.company.attendants.domain.model.Shift
import com.company.attendants.domain.model.ShiftType
import com.company.attendants.domain.model.UserRole
import com.company.attendants.sync.ManagementRules
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/**
 * First-start settings for a real (empty) company. Used only when no data file exists yet.
 * Everything else (employees, more branches/shifts) is then added from the app's Team tab.
 */
data class CompanySetup(
    val companyName: String,
    val adminCode: String,
    val adminName: String,
    val adminPin: String,
    val branchName: String = "Head Office",
    val branchCity: String = "",
    val branchLatitude: Double = 0.0,
    val branchLongitude: Double = 0.0,
    val branchRadiusMeters: Double = 150.0,
    val currency: CurrencyCode = CurrencyCode.SAR,
    val weeklyOffDays: Set<DayOfWeek> = setOf(DayOfWeek.FRIDAY)
) {
    /** Returns a list of problems; empty means OK. */
    fun problems(): List<String> = buildList {
        if (companyName.isBlank()) add("COMPANY_NAME is required.")
        if (adminCode.isBlank() || adminCode.contains(' ')) add("ADMIN_CODE must be non-empty without spaces.")
        ManagementRules.validatePin(adminPin)?.let { add("ADMIN_PIN: $it") }
        if (branchRadiusMeters !in ManagementRules.MIN_GEOFENCE_M..ManagementRules.MAX_GEOFENCE_M) add("BRANCH_RADIUS out of range.")
        if (weeklyOffDays.size >= 7) add("WEEKLY_OFF cannot include every day.")
    }

    val hasBranchLocation: Boolean get() = !(branchLatitude == 0.0 && branchLongitude == 0.0)

    /** Builds the starting snapshot. The admin PIN is stored as given; the service hashes it. */
    fun toSnapshot(today: LocalDate, nowLabel: String): AttendanceStateSnapshot {
        val branch = Branch(
            id = "BR-MAIN",
            name = branchName.trim(),
            city = branchCity.trim(),
            latitude = branchLatitude,
            longitude = branchLongitude,
            geofenceRadiusMeters = branchRadiusMeters
        )
        val shift = Shift(
            id = "SH-GENERAL",
            name = "General (09:00 - 17:00)",
            type = ShiftType.FIXED,
            startMinute = 9 * 60,
            endMinute = 17 * 60,
            weeklyOffDays = weeklyOffDays
        )
        val admin = Employee(
            id = "EMP-ADMIN",
            employeeCode = adminCode.trim().uppercase(),
            fullName = adminName.trim(),
            fullNameAr = "",
            fullNameBn = "",
            email = "",
            phone = "",
            pinCode = adminPin,
            role = UserRole.SUPER_ADMIN,
            department = "Management",
            designation = "Administrator",
            branchId = branch.id,
            shiftId = shift.id,
            joiningDate = today,
            boundDeviceId = null,
            salaryStructure = SalaryStructure(basicSalary = 0.0, currency = currency)
        )
        return AttendanceStateSnapshot(
            companyName = companyName.trim(),
            today = today,
            branches = listOf(branch),
            shifts = listOf(shift),
            employees = listOf(admin),
            auditLogs = listOf(
                AuditLogEntry(
                    id = "AUD-SETUP",
                    timestampLabel = nowLabel,
                    actorName = "Server Setup",
                    action = "COMPANY_CREATED",
                    targetSummary = companyName.trim(),
                    details = "Empty company created with Super Admin ${admin.employeeCode}."
                )
            )
        )
    }

    companion object {
        /** Reads setup from environment variables; null when ADMIN_PIN is not set (demo company is used). */
        fun fromEnvironment(env: Map<String, String> = System.getenv()): CompanySetup? {
            val pin = env["ADMIN_PIN"]?.trim().orEmpty()
            if (pin.isEmpty()) return null
            return CompanySetup(
                companyName = env["COMPANY_NAME"]?.trim().orEmpty(),
                adminCode = env["ADMIN_CODE"]?.trim().orEmpty().ifEmpty { "ADMIN" },
                adminName = env["ADMIN_NAME"]?.trim().orEmpty().ifEmpty { "Administrator" },
                adminPin = pin,
                branchName = env["BRANCH_NAME"]?.trim().orEmpty().ifEmpty { "Head Office" },
                branchCity = env["BRANCH_CITY"]?.trim().orEmpty(),
                branchLatitude = env["BRANCH_LAT"]?.toDoubleOrNull() ?: 0.0,
                branchLongitude = env["BRANCH_LNG"]?.toDoubleOrNull() ?: 0.0,
                branchRadiusMeters = env["BRANCH_RADIUS"]?.toDoubleOrNull() ?: 150.0,
                currency = env["CURRENCY"]?.let { c -> CurrencyCode.entries.firstOrNull { it.code.equals(c.trim(), true) } }
                    ?: CurrencyCode.SAR,
                weeklyOffDays = env["WEEKLY_OFF"]?.split(',')?.mapNotNull { d -> parseDay(d) }?.toSet()?.ifEmpty { null }
                    ?: setOf(DayOfWeek.FRIDAY)
            )
        }

        private fun parseDay(text: String): DayOfWeek? = when (text.trim().uppercase().take(3)) {
            "MON" -> DayOfWeek.MONDAY
            "TUE" -> DayOfWeek.TUESDAY
            "WED" -> DayOfWeek.WEDNESDAY
            "THU" -> DayOfWeek.THURSDAY
            "FRI" -> DayOfWeek.FRIDAY
            "SAT" -> DayOfWeek.SATURDAY
            "SUN" -> DayOfWeek.SUNDAY
            else -> null
        }
    }
}
