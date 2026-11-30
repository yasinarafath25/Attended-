package com.company.attendants.domain.model

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

@Serializable
data class PayrollSlip(
    val employeeId: String,
    val employeeCode: String,
    val employeeName: String,
    val department: String,
    val monthLabel: String,
    val currency: CurrencyCode,
    val workingDays: Int,
    val presentDays: Int,
    val lateDays: Int,
    val absentDays: Int,
    val halfDays: Int,
    val leaveDays: Int,
    val totalWorkedMinutes: Int,
    val regularOvertimeMinutes: Int,
    val holidayOvertimeMinutes: Int,
    val basicSalary: Double,
    val totalAllowances: Double,
    val overtimePay: Double,
    val approvedExpenses: Double,
    val bonus: Double,
    val lateDeduction: Double,
    val absentDeduction: Double,
    val salafaInstallment: Double,
    val netPayable: Double
) {
    val totalOvertimeMinutes: Int
        get() = regularOvertimeMinutes + holidayOvertimeMinutes

    val totalDeductions: Double
        get() = lateDeduction + absentDeduction + salafaInstallment
}
