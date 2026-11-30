package com.company.attendants.domain.model

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

@Serializable
enum class NotificationChannel {
    PUSH,
    WHATSAPP,
    SMS,
    TELEGRAM
}

@Serializable
data class NoticeItem(
    val id: String,
    val title: String,
    val body: String,
    val targetBranchId: String? = null,
    val channels: Set<NotificationChannel> = setOf(NotificationChannel.PUSH),
    val dateLabel: String,
    val authorName: String
)

@Serializable
data class AuditLogEntry(
    val id: String,
    val timestampLabel: String,
    val actorName: String,
    val action: String,
    val targetSummary: String,
    val details: String
)
