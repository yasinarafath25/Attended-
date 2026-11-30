package com.company.attendants.domain.model

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

@Serializable
enum class AppLanguage(val code: String, val nativeLabel: String, val isRtl: Boolean) {
    BANGLA("bn", "বাংলা", false),
    ARABIC("ar", "العربية", true),
    ENGLISH("en", "English", false)
}

@Serializable
enum class CurrencyCode(val code: String, val symbol: String) {
    SAR("SAR", "SAR"),
    AED("AED", "AED"),
    QAR("QAR", "QAR"),
    KWD("KWD", "KWD"),
    BDT("BDT", "৳")
}

@Serializable
enum class UserRole {
    SUPER_ADMIN,
    HR_ADMIN,
    MANAGER,
    EMPLOYEE;

    val hasAdminAccess: Boolean
        get() = this == SUPER_ADMIN || this == HR_ADMIN || this == MANAGER
}
