package com.company.attendants.domain.model

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

@Serializable
enum class DocumentType {
    IQAMA,
    PASSPORT,
    VISA,
    HEALTH_CARD,
    CONTRACT
}

@Serializable
enum class ExpirySeverity {
    EXPIRED,
    CRITICAL_7D,
    WARNING_30D,
    NOTICE_60D,
    VALID
}

@Serializable
data class EmployeeDocument(
    val id: String,
    val employeeId: String,
    val type: DocumentType,
    val documentNumber: String,
    val expiryDate: LocalDate,
    val notes: String = ""
)

@Serializable
data class DocumentExpiryAlert(
    val document: EmployeeDocument,
    val daysRemaining: Int,
    val severity: ExpirySeverity
)
