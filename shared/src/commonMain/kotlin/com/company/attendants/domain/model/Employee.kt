package com.company.attendants.domain.model

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

@Serializable
data class SalaryStructure(
    val basicSalary: Double,
    val housingAllowance: Double = 0.0,
    val transportAllowance: Double = 0.0,
    val foodAllowance: Double = 0.0,
    val otherAllowance: Double = 0.0,
    val currency: CurrencyCode = CurrencyCode.SAR
) {
    val totalAllowances: Double
        get() = housingAllowance + transportAllowance + foodAllowance + otherAllowance

    val grossMonthlySalary: Double
        get() = basicSalary + totalAllowances

    fun hourlyRate(workingDaysPerMonth: Int = 26, dailyHours: Double = 8.0): Double =
        if (workingDaysPerMonth <= 0 || dailyHours <= 0.0) 0.0
        else basicSalary / (workingDaysPerMonth * dailyHours)
}

@Serializable
data class Employee(
    val id: String,
    val employeeCode: String,
    val fullName: String,
    val fullNameAr: String,
    val fullNameBn: String,
    val email: String,
    val phone: String,
    val pinCode: String,
    val role: UserRole,
    val department: String,
    val designation: String,
    val branchId: String,
    val shiftId: String,
    val joiningDate: LocalDate,
    val boundDeviceId: String?,
    val isFieldStaff: Boolean = false,
    val salaryStructure: SalaryStructure,
    val annualLeaveBalance: Int = 21,
    val sickLeaveBalance: Int = 14,
    val casualLeaveBalance: Int = 7,
    /** Deactivated employees cannot sign in; their history stays for audit and payroll records. */
    val active: Boolean = true,
    /** Reference face photo registered by HR; every check-in selfie is matched against it. null = not added yet. */
    val facePhotoId: String? = null
) {
    fun localizedName(language: AppLanguage): String = when (language) {
        AppLanguage.ARABIC -> fullNameAr.ifBlank { fullName }
        AppLanguage.BANGLA -> fullNameBn.ifBlank { fullName }
        AppLanguage.ENGLISH -> fullName
    }
}
