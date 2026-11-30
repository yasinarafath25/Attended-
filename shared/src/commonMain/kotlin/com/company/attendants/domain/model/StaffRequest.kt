package com.company.attendants.domain.model

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

@Serializable
enum class RequestType {
    LEAVE_ANNUAL,
    LEAVE_SICK,
    LEAVE_CASUAL,
    LEAVE_UNPAID,
    SHORT_PERMISSION,
    WORK_MISSION,
    MISSED_PUNCH,
    EXPENSE_CLAIM
}

@Serializable
enum class RequestStatus {
    PENDING,
    APPROVED,
    REJECTED
}

@Serializable
data class StaffRequest(
    val id: String,
    val employeeId: String,
    val type: RequestType,
    val title: String,
    val reason: String,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val hours: Double? = null,
    val amount: Double? = null,
    val attachmentName: String? = null,
    val status: RequestStatus = RequestStatus.PENDING,
    val reviewerName: String? = null,
    val reviewNote: String? = null
)
