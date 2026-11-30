package com.company.attendants.domain.engine

import com.company.attendants.domain.model.AdvanceLoan
import com.company.attendants.domain.model.AttendanceRecord
import com.company.attendants.domain.model.AttendanceStatus
import com.company.attendants.domain.model.Branch
import com.company.attendants.domain.model.CurrencyCode
import com.company.attendants.domain.model.DocumentType
import com.company.attendants.domain.model.Employee
import com.company.attendants.domain.model.EmployeeDocument
import com.company.attendants.domain.model.ExpirySeverity
import com.company.attendants.domain.model.SalaryStructure
import com.company.attendants.domain.model.Shift
import com.company.attendants.domain.model.ShiftType
import com.company.attendants.domain.model.UserRole
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AttendanceAndPayrollEngineTest {

    private val morningShift = Shift(
        id = "SH-1",
        name = "Morning 8-16",
        type = ShiftType.FIXED,
        startMinute = 8 * 60,
        endMinute = 16 * 60,
        gracePeriodMinutes = 15,
        requiredDailyMinutes = 480,
        overtimeThresholdMinutes = 30,
        regularOvertimeMultiplier = 1.5,
        holidayOvertimeMultiplier = 2.0
    )

    private val riyadhBranch = Branch(
        id = "BR-1",
        name = "Riyadh HQ",
        city = "Riyadh",
        latitude = 24.7136,
        longitude = 46.6753,
        geofenceRadiusMeters = 150.0
    )

    @Test
    fun geofenceAcceptsInsideAndRejectsMockOrFarLocation() {
        val inside = AttendanceAndPayrollEngine.evaluateGeofence(
            userLat = 24.7140,
            userLon = 46.6753,
            branch = riyadhBranch,
            isMockLocation = false
        )
        assertTrue(inside.isWithinGeofence)
        assertFalse(inside.isMockLocationSuspected)

        val mocked = AttendanceAndPayrollEngine.evaluateGeofence(
            userLat = 24.7136,
            userLon = 46.6753,
            branch = riyadhBranch,
            isMockLocation = true
        )
        assertFalse(mocked.isWithinGeofence)
        assertTrue(mocked.isMockLocationSuspected)

        val farAway = AttendanceAndPayrollEngine.evaluateGeofence(
            userLat = 24.7500,
            userLon = 46.7000,
            branch = riyadhBranch,
            isMockLocation = false
        )
        assertFalse(farAway.isWithinGeofence)
        assertTrue(farAway.distanceMeters > 1000.0)
    }

    @Test
    fun attendanceCalculatesLateBreaksAndOvertimeAccurately() {
        // 08:25 check-in (10m past 08:15 grace), 18:00 check-out, 35m break -> worked = 540m (9h), OT = 60m
        val eval = AttendanceAndPayrollEngine.evaluateAttendance(
            shift = morningShift,
            checkInMinute = 8 * 60 + 25,
            checkOutMinute = 18 * 60,
            breakMinutes = 35,
            isHoliday = false
        )
        assertEquals(AttendanceStatus.LATE, eval.status)
        assertEquals(10, eval.lateMinutes)
        assertEquals(540, eval.workedMinutes)
        assertEquals(60, eval.overtimeMinutes)
    }

    @Test
    fun payrollIncludesOvertimeExpensesBonusAndDeductsSalafaAndAbsent() {
        val emp = Employee(
            id = "E1",
            employeeCode = "EMP001",
            fullName = "Test Worker",
            fullNameAr = "عامل",
            fullNameBn = "কর্মী",
            email = "test@alnoor.co",
            phone = "+966500000000",
            pinCode = "1111",
            role = UserRole.EMPLOYEE,
            department = "Ops",
            designation = "Engineer",
            branchId = "BR-1",
            shiftId = "SH-1",
            joiningDate = LocalDate(2022, 1, 1),
            boundDeviceId = null,
            salaryStructure = SalaryStructure(
                basicSalary = 4000.0,
                housingAllowance = 1000.0,
                transportAllowance = 500.0,
                currency = CurrencyCode.SAR
            )
        )

        val records = (1..20).map { day ->
            AttendanceRecord(
                id = "R$day",
                employeeId = "E1",
                date = LocalDate(2026, 11, day),
                branchId = "BR-1",
                checkInMinute = 8 * 60,
                checkOutMinute = 17 * 60,
                status = AttendanceStatus.PRESENT,
                workedMinutes = 540,
                overtimeMinutes = if (day <= 4) 60 else 0 // 4 hours regular OT
            )
        }

        val salafas = listOf(
            AdvanceLoan(
                id = "S1",
                employeeId = "E1",
                totalAmount = 2000.0,
                monthlyInstallment = 500.0,
                remainingAmount = 1500.0,
                reason = "Advance",
                approvedDate = LocalDate(2026, 10, 1),
                active = true
            )
        )

        val slip = AttendanceAndPayrollEngine.calculatePayrollSlip(
            employee = emp,
            shift = morningShift,
            monthLabel = "November 2026",
            workingDays = 20,
            records = records,
            approvedExpenses = 200.0,
            bonus = 100.0,
            activeSalafas = salafas
        )

        assertEquals(20, slip.presentDays)
        assertEquals(0, slip.absentDays)
        assertEquals(240, slip.regularOvertimeMinutes)
        assertEquals(500.0, slip.salafaInstallment)
        // Basic 4000 / (20 * 8) = 25/hr -> 4h * 25 * 1.5 = 150 SAR OT pay
        assertEquals(150.0, slip.overtimePay)
        // Net = 4000 + 1500 + 150 + 200 + 100 - 500 = 5450
        assertEquals(5450.0, slip.netPayable)

        val csv = AttendanceAndPayrollEngine.generateWpsCsvReport(listOf(slip), "Al-Noor LLC")
        assertTrue(csv.contains("EMP001"))
        assertTrue(csv.contains("5450.0"))
    }

    @Test
    fun futureDaysAreNotCountedAsAbsent() {
        val emp = Employee(
            id = "E1", employeeCode = "E1", fullName = "New", fullNameAr = "", fullNameBn = "", email = "", phone = "",
            pinCode = "", role = UserRole.EMPLOYEE, department = "", designation = "", branchId = "BR-1", shiftId = "SH-1",
            joiningDate = LocalDate(2026, 12, 1), boundDeviceId = null,
            salaryStructure = SalaryStructure(basicSalary = 22000.0, currency = CurrencyCode.BDT)
        )
        // First day of the month, nothing worked yet: no absence deductions.
        val start = AttendanceAndPayrollEngine.calculatePayrollSlip(emp, morningShift, "Dec", workingDays = 22, records = emptyList(), elapsedWorkingDays = 0)
        assertEquals(0, start.absentDays)
        assertEquals(22000.0, start.netPayable)
        // 5 days passed, 3 present -> 2 absent days deducted (1,000 each).
        val present = (1..3).map { d ->
            AttendanceRecord(id = "R$d", employeeId = "E1", date = LocalDate(2026, 12, d), branchId = "BR-1",
                checkInMinute = 480, checkOutMinute = 960, status = AttendanceStatus.PRESENT, workedMinutes = 480)
        }
        val mid = AttendanceAndPayrollEngine.calculatePayrollSlip(emp, morningShift, "Dec", workingDays = 22, records = present, elapsedWorkingDays = 5)
        assertEquals(2, mid.absentDays)
        assertEquals(20000.0, mid.netPayable)
    }

    @Test
    fun eosbGratuityFollowsGccLaborRules() {
        // 6 years termination on 10,000 SAR gross: (5 * 0.5 + 1 * 1.0) * 10,000 = 35,000
        val terminated = AttendanceAndPayrollEngine.calculateEndOfServiceBenefit(10000.0, 6.0, isResignation = false)
        assertEquals(35000.0, terminated.fullBenefitAmount)
        assertEquals(35000.0, terminated.payableAmount)

        // Resignation at 4 years -> 1/3 entitlement of (4 * 0.5 * 6000 = 12000) = 4000
        val resigned4y = AttendanceAndPayrollEngine.calculateEndOfServiceBenefit(6000.0, 4.0, isResignation = true)
        assertEquals(12000.0, resigned4y.fullBenefitAmount)
        assertEquals(4000.0, resigned4y.payableAmount)

        // Resignation under 2 years -> 0
        val resigned1y = AttendanceAndPayrollEngine.calculateEndOfServiceBenefit(6000.0, 1.5, isResignation = true)
        assertEquals(0.0, resigned1y.payableAmount)
    }

    @Test
    fun documentExpiryTriggers60_30_7AndExpiredBuckets() {
        val today = LocalDate(2026, 11, 30)
        val expired = EmployeeDocument("1", "E1", DocumentType.HEALTH_CARD, "H1", LocalDate(2026, 11, 28))
        val crit = EmployeeDocument("2", "E1", DocumentType.IQAMA, "I1", LocalDate(2026, 12, 5))
        val warn = EmployeeDocument("3", "E1", DocumentType.VISA, "V1", LocalDate(2026, 12, 20))
        val notice = EmployeeDocument("4", "E1", DocumentType.PASSPORT, "P1", LocalDate(2027, 1, 15))

        assertEquals(ExpirySeverity.EXPIRED, AttendanceAndPayrollEngine.evaluateDocumentExpiry(expired, today).severity)
        assertEquals(ExpirySeverity.CRITICAL_7D, AttendanceAndPayrollEngine.evaluateDocumentExpiry(crit, today).severity)
        assertEquals(ExpirySeverity.WARNING_30D, AttendanceAndPayrollEngine.evaluateDocumentExpiry(warn, today).severity)
        assertEquals(ExpirySeverity.NOTICE_60D, AttendanceAndPayrollEngine.evaluateDocumentExpiry(notice, today).severity)
    }
}
