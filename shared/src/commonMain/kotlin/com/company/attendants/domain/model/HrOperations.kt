package com.company.attendants.domain.model

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

@Serializable
data class AdvanceLoan(
    val id: String,
    val employeeId: String,
    val totalAmount: Double,
    val monthlyInstallment: Double,
    val remainingAmount: Double,
    val reason: String,
    val approvedDate: LocalDate,
    val active: Boolean = true
)

@Serializable
enum class FieldTaskStatus {
    ASSIGNED,
    IN_PROGRESS,
    COMPLETED
}

@Serializable
data class FieldTask(
    val id: String,
    val employeeId: String,
    val title: String,
    val clientName: String,
    val locationName: String,
    val dueDate: LocalDate,
    val status: FieldTaskStatus = FieldTaskStatus.ASSIGNED,
    val completionNote: String = ""
)

@Serializable
enum class AssetCategory {
    LAPTOP,
    MOBILE,
    VEHICLE,
    SIM_CARD,
    ACCESS_CARD
}

@Serializable
data class CompanyAsset(
    val id: String,
    val employeeId: String,
    val assetTag: String,
    val category: AssetCategory,
    val modelName: String,
    val assignedDate: LocalDate,
    val condition: String = "Good"
)

@Serializable
enum class HrLetterType {
    WARNING_LETTER,
    SALARY_CERTIFICATE,
    NOC_LETTER,
    APPRECIATION
}

@Serializable
data class HrLetter(
    val id: String,
    val employeeId: String,
    val type: HrLetterType,
    val issuedDate: LocalDate,
    val referenceNo: String,
    val summary: String,
    val issuedBy: String
)
