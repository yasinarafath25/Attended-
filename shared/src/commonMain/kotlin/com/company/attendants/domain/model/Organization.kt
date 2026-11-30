package com.company.attendants.domain.model

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

@Serializable
enum class ShiftType {
    FIXED,
    FLEXIBLE,
    SPLIT,
    NIGHT
}

@Serializable
data class Shift(
    val id: String,
    val name: String,
    val type: ShiftType,
    val startMinute: Int,
    val endMinute: Int,
    val splitSecondStartMinute: Int? = null,
    val splitSecondEndMinute: Int? = null,
    val gracePeriodMinutes: Int = 15,
    val requiredDailyMinutes: Int = 480,
    val overtimeThresholdMinutes: Int = 30,
    val regularOvertimeMultiplier: Double = 1.5,
    val holidayOvertimeMultiplier: Double = 2.0,
    val weeklyOffDays: Set<DayOfWeek> = setOf(DayOfWeek.FRIDAY)
)

@Serializable
data class Branch(
    val id: String,
    val name: String,
    val city: String,
    val latitude: Double,
    val longitude: Double,
    val geofenceRadiusMeters: Double = 120.0,
    val officeWifiSsid: String = "",
    val qrCodeToken: String = ""
)
