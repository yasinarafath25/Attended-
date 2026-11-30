package com.company.attendants.domain.engine

import com.company.attendants.domain.model.AdvanceLoan
import com.company.attendants.domain.model.AttendanceRecord
import com.company.attendants.domain.model.AttendanceStatus
import com.company.attendants.domain.model.Branch
import com.company.attendants.domain.model.DocumentExpiryAlert
import com.company.attendants.domain.model.Employee
import com.company.attendants.domain.model.EmployeeDocument
import com.company.attendants.domain.model.ExpirySeverity
import com.company.attendants.domain.model.PayrollSlip
import com.company.attendants.domain.model.Shift
import com.company.attendants.domain.model.ShiftType
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

data class GeofenceCheckResult(
    val distanceMeters: Double,
    val isWithinGeofence: Boolean,
    val isMockLocationSuspected: Boolean
)

data class AttendanceEvaluation(
    val status: AttendanceStatus,
    val lateMinutes: Int,
    val earlyLeaveMinutes: Int,
    val workedMinutes: Int,
    val overtimeMinutes: Int
)

data class EosbResult(
    val yearsOfService: Double,
    val isResignation: Boolean,
    val fullBenefitAmount: Double,
    val payableAmount: Double,
    val entitlementRatio: Double
)

object AttendanceAndPayrollEngine {

    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun haversineDistanceMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        val dLat = (lat2 - lat1) * PI / 180.0
        val dLon = (lon2 - lon1) * PI / 180.0
        val rLat1 = lat1 * PI / 180.0
        val rLat2 = lat2 * PI / 180.0
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(rLat1) * cos(rLat2) * sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_METERS * c
    }

    fun evaluateGeofence(
        userLat: Double,
        userLon: Double,
        branch: Branch,
        isMockLocation: Boolean
    ): GeofenceCheckResult {
        val distance = haversineDistanceMeters(userLat, userLon, branch.latitude, branch.longitude)
        val within = !isMockLocation && distance <= branch.geofenceRadiusMeters
        return GeofenceCheckResult(
            distanceMeters = round1(distance),
            isWithinGeofence = within,
            isMockLocationSuspected = isMockLocation
        )
    }

    fun evaluateAttendance(
        shift: Shift,
        checkInMinute: Int,
        checkOutMinute: Int?,
        breakMinutes: Int = 0,
        isHoliday: Boolean = false
    ): AttendanceEvaluation {
        val lateMinutes = if (shift.type == ShiftType.FLEXIBLE || isHoliday) {
            0
        } else {
            val delta = checkInMinute - (shift.startMinute + shift.gracePeriodMinutes)
            delta.coerceAtLeast(0)
        }

        if (checkOutMinute == null) {
            val openStatus = when {
                isHoliday -> AttendanceStatus.HOLIDAY
                lateMinutes > 0 -> AttendanceStatus.LATE
                else -> AttendanceStatus.PRESENT
            }
            return AttendanceEvaluation(
                status = openStatus,
                lateMinutes = lateMinutes,
                earlyLeaveMinutes = 0,
                workedMinutes = 0,
                overtimeMinutes = 0
            )
        }

        val rawSpan = if (checkOutMinute >= checkInMinute) {
            checkOutMinute - checkInMinute
        } else {
            // Overnight / night shift crossing midnight
            (24 * 60 - checkInMinute) + checkOutMinute
        }
        val workedMinutes = (rawSpan - breakMinutes.coerceAtLeast(0)).coerceAtLeast(0)

        val expectedEnd = shift.splitSecondEndMinute ?: shift.endMinute
        val earlyLeaveMinutes = if (shift.type == ShiftType.FLEXIBLE || isHoliday) {
            0
        } else if (shift.type == ShiftType.NIGHT && expectedEnd < shift.startMinute) {
            val normalizedOut = if (checkOutMinute < shift.startMinute) checkOutMinute + 24 * 60 else checkOutMinute
            val normalizedEnd = expectedEnd + 24 * 60
            (normalizedEnd - normalizedOut).coerceAtLeast(0)
        } else {
            (expectedEnd - checkOutMinute).coerceAtLeast(0)
        }

        val overtimeMinutes = if (isHoliday) {
            if (workedMinutes >= shift.overtimeThresholdMinutes) workedMinutes else 0
        } else {
            val extra = workedMinutes - shift.requiredDailyMinutes
            if (extra >= shift.overtimeThresholdMinutes) extra else 0
        }

        val status = when {
            isHoliday -> AttendanceStatus.HOLIDAY
            workedMinutes < shift.requiredDailyMinutes / 2 -> AttendanceStatus.HALF_DAY
            lateMinutes > 0 -> AttendanceStatus.LATE
            else -> AttendanceStatus.PRESENT
        }

        return AttendanceEvaluation(
            status = status,
            lateMinutes = lateMinutes,
            earlyLeaveMinutes = earlyLeaveMinutes,
            workedMinutes = workedMinutes,
            overtimeMinutes = overtimeMinutes
        )
    }

    fun calculatePayrollSlip(
        employee: Employee,
        shift: Shift,
        monthLabel: String,
        workingDays: Int,
        records: List<AttendanceRecord>,
        approvedExpenses: Double = 0.0,
        bonus: Double = 0.0,
        activeSalafas: List<AdvanceLoan> = emptyList(),
        /** Working days that have already passed this month (absences can only be counted for these). */
        elapsedWorkingDays: Int = workingDays
    ): PayrollSlip {
        val presentDays = records.count {
            it.status == AttendanceStatus.PRESENT ||
                it.status == AttendanceStatus.LATE ||
                it.status == AttendanceStatus.MISSION
        }
        val lateDays = records.count { it.status == AttendanceStatus.LATE }
        val halfDays = records.count { it.status == AttendanceStatus.HALF_DAY }
        val leaveDays = records.count { it.status == AttendanceStatus.ON_LEAVE }
        val explicitAbsent = records.count { it.status == AttendanceStatus.ABSENT }

        val accountedDays = presentDays + halfDays + leaveDays
        val inferredAbsent = (elapsedWorkingDays.coerceIn(0, workingDays) - accountedDays).coerceAtLeast(explicitAbsent)

        val totalWorkedMinutes = records.sumOf { it.workedMinutes }
        val regularOvertimeMinutes = records.filter { !it.isHolidayWork }.sumOf { it.overtimeMinutes }
        val holidayOvertimeMinutes = records.filter { it.isHolidayWork }.sumOf { it.overtimeMinutes }
        val totalLateMinutes = records.sumOf { it.lateMinutes }

        val dailyRate = if (workingDays > 0) employee.salaryStructure.grossMonthlySalary / workingDays else 0.0
        val hourlyRate = employee.salaryStructure.hourlyRate(
            workingDaysPerMonth = workingDays.coerceAtLeast(1),
            dailyHours = (shift.requiredDailyMinutes / 60.0).coerceAtLeast(1.0)
        )

        val overtimePay = round2(
            (regularOvertimeMinutes / 60.0) * hourlyRate * shift.regularOvertimeMultiplier +
                (holidayOvertimeMinutes / 60.0) * hourlyRate * shift.holidayOvertimeMultiplier
        )

        val lateDeduction = round2((totalLateMinutes / 60.0) * hourlyRate)
        val absentDeduction = round2((inferredAbsent * dailyRate) + (halfDays * dailyRate * 0.5))
        val salafaInstallment = round2(
            activeSalafas
                .filter { it.active && it.remainingAmount > 0.0 }
                .sumOf { minOf(it.monthlyInstallment, it.remainingAmount) }
        )

        val grossTotal = employee.salaryStructure.basicSalary +
            employee.salaryStructure.totalAllowances +
            overtimePay +
            approvedExpenses +
            bonus

        val netPayable = round2((grossTotal - lateDeduction - absentDeduction - salafaInstallment).coerceAtLeast(0.0))

        return PayrollSlip(
            employeeId = employee.id,
            employeeCode = employee.employeeCode,
            employeeName = employee.fullName,
            department = employee.department,
            monthLabel = monthLabel,
            currency = employee.salaryStructure.currency,
            workingDays = workingDays,
            presentDays = presentDays,
            lateDays = lateDays,
            absentDays = inferredAbsent,
            halfDays = halfDays,
            leaveDays = leaveDays,
            totalWorkedMinutes = totalWorkedMinutes,
            regularOvertimeMinutes = regularOvertimeMinutes,
            holidayOvertimeMinutes = holidayOvertimeMinutes,
            basicSalary = round2(employee.salaryStructure.basicSalary),
            totalAllowances = round2(employee.salaryStructure.totalAllowances),
            overtimePay = overtimePay,
            approvedExpenses = round2(approvedExpenses),
            bonus = round2(bonus),
            lateDeduction = lateDeduction,
            absentDeduction = absentDeduction,
            salafaInstallment = salafaInstallment,
            netPayable = netPayable
        )
    }

    /**
     * GCC / Saudi Labor Law style End-of-Service Benefit (Gratuity / المكافأة):
     * - First 5 years: 0.5 month gross salary per year
     * - Beyond 5 years: 1.0 month gross salary per year
     * - Resignation ratios: <2y = 0%, 2-5y = 1/3, 5-10y = 2/3, >=10y = 100%
     */
    fun calculateEndOfServiceBenefit(
        monthlyGrossSalary: Double,
        yearsOfService: Double,
        isResignation: Boolean
    ): EosbResult {
        val safeYears = yearsOfService.coerceAtLeast(0.0)
        val firstFive = minOf(safeYears, 5.0)
        val remaining = (safeYears - 5.0).coerceAtLeast(0.0)
        val fullBenefit = round2((firstFive * 0.5 + remaining * 1.0) * monthlyGrossSalary)

        val ratio = if (!isResignation) {
            1.0
        } else {
            when {
                safeYears < 2.0 -> 0.0
                safeYears < 5.0 -> 1.0 / 3.0
                safeYears < 10.0 -> 2.0 / 3.0
                else -> 1.0
            }
        }

        return EosbResult(
            yearsOfService = round2(safeYears),
            isResignation = isResignation,
            fullBenefitAmount = fullBenefit,
            payableAmount = round2(fullBenefit * ratio),
            entitlementRatio = round2(ratio)
        )
    }

    fun evaluateDocumentExpiry(
        document: EmployeeDocument,
        today: LocalDate
    ): DocumentExpiryAlert {
        val daysRemaining = today.daysUntil(document.expiryDate)
        val severity = when {
            daysRemaining < 0 -> ExpirySeverity.EXPIRED
            daysRemaining <= 7 -> ExpirySeverity.CRITICAL_7D
            daysRemaining <= 30 -> ExpirySeverity.WARNING_30D
            daysRemaining <= 60 -> ExpirySeverity.NOTICE_60D
            else -> ExpirySeverity.VALID
        }
        return DocumentExpiryAlert(
            document = document,
            daysRemaining = daysRemaining,
            severity = severity
        )
    }

    fun generateWpsCsvReport(slips: List<PayrollSlip>, companyName: String): String {
        val header = listOf(
            "Company",
            "Month",
            "EmployeeCode",
            "EmployeeName",
            "Department",
            "Currency",
            "WorkingDays",
            "PresentDays",
            "LateDays",
            "AbsentDays",
            "OvertimeHours",
            "BasicSalary",
            "Allowances",
            "OvertimePay",
            "ApprovedExpenses",
            "Bonus",
            "LateDeduction",
            "AbsentDeduction",
            "SalafaInstallment",
            "NetPayable"
        ).joinToString(",")

        val rows = slips.joinToString("\n") { s ->
            val otHours = round2(s.totalOvertimeMinutes / 60.0)
            listOf(
                csvEscape(companyName),
                csvEscape(s.monthLabel),
                csvEscape(s.employeeCode),
                csvEscape(s.employeeName),
                csvEscape(s.department),
                s.currency.code,
                s.workingDays.toString(),
                s.presentDays.toString(),
                s.lateDays.toString(),
                s.absentDays.toString(),
                otHours.toString(),
                s.basicSalary.toString(),
                s.totalAllowances.toString(),
                s.overtimePay.toString(),
                s.approvedExpenses.toString(),
                s.bonus.toString(),
                s.lateDeduction.toString(),
                s.absentDeduction.toString(),
                s.salafaInstallment.toString(),
                s.netPayable.toString()
            ).joinToString(",")
        }
        return "$header\n$rows"
    }

    fun generatePayslipDocumentText(
        slip: PayrollSlip,
        employee: Employee,
        companyName: String
    ): String = buildString {
        appendLine("==========================================")
        appendLine(companyName)
        appendLine("MONTHLY DIGITAL PAYSLIP — ${slip.monthLabel}")
        appendLine("==========================================")
        appendLine("Employee : ${employee.fullName} (${employee.employeeCode})")
        appendLine("Dept/Role: ${employee.department} | ${employee.designation}")
        appendLine("Currency : ${slip.currency.code}")
        appendLine("------------------------------------------")
        appendLine("Attendance Summary:")
        appendLine("  Working Days : ${slip.workingDays}")
        appendLine("  Present Days : ${slip.presentDays} (Late: ${slip.lateDays})")
        appendLine("  Leave / Half : ${slip.leaveDays} / ${slip.halfDays}")
        appendLine("  Absent Days  : ${slip.absentDays}")
        appendLine("  Worked Time  : ${formatMinutes(slip.totalWorkedMinutes)}")
        appendLine("  Overtime     : ${formatMinutes(slip.totalOvertimeMinutes)}")
        appendLine("------------------------------------------")
        appendLine("Earnings:")
        appendLine("  Basic Salary      : ${slip.basicSalary} ${slip.currency.code}")
        appendLine("  Allowances        : ${slip.totalAllowances} ${slip.currency.code}")
        appendLine("  Overtime Pay      : ${slip.overtimePay} ${slip.currency.code}")
        appendLine("  Approved Expenses : ${slip.approvedExpenses} ${slip.currency.code}")
        appendLine("  Bonus             : ${slip.bonus} ${slip.currency.code}")
        appendLine("Deductions:")
        appendLine("  Late Penalty      : -${slip.lateDeduction} ${slip.currency.code}")
        appendLine("  Absent / Half-Day : -${slip.absentDeduction} ${slip.currency.code}")
        appendLine("  Salafa / Advance  : -${slip.salafaInstallment} ${slip.currency.code}")
        appendLine("------------------------------------------")
        appendLine("NET PAYABLE         : ${slip.netPayable} ${slip.currency.code}")
        appendLine("==========================================")
    }

    fun formatMinutes(totalMinutes: Int): String {
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        return "${h}h ${m.toString().padStart(2, '0')}m"
    }

    fun formatClockMinute(minuteOfDay: Int): String {
        val normalized = ((minuteOfDay % (24 * 60)) + (24 * 60)) % (24 * 60)
        val h24 = normalized / 60
        val m = normalized % 60
        val amPm = if (h24 < 12) "AM" else "PM"
        val h12 = when (h24 % 12) {
            0 -> 12
            else -> h24 % 12
        }
        return "${h12.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')} $amPm"
    }

    private fun csvEscape(value: String): String =
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }

    private fun round1(value: Double): Double = round(value * 10.0) / 10.0
    private fun round2(value: Double): Double = round(value * 100.0) / 100.0
}
