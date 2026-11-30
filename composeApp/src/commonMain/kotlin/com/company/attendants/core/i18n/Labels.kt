package com.company.attendants.core.i18n

import androidx.compose.runtime.Composable
import com.company.attendants.domain.model.AppLanguage
import com.company.attendants.domain.model.AssetCategory
import com.company.attendants.domain.model.AttendanceStatus
import com.company.attendants.domain.model.CurrencyCode
import com.company.attendants.domain.model.DocumentType
import com.company.attendants.domain.model.HrLetterType
import com.company.attendants.domain.model.NotificationChannel
import com.company.attendants.domain.model.ShiftType
import com.company.attendants.domain.model.UserRole
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlin.math.abs
import kotlin.math.roundToLong

/** Plain-language names for the app's codes, shared by every screen. */

@Composable
fun statusLabel(s: AttendanceStatus): String = when (s) {
    AttendanceStatus.PRESENT -> tr("উপস্থিত", "Present", "حاضر")
    AttendanceStatus.LATE -> tr("দেরিতে", "Late", "متأخر")
    AttendanceStatus.HALF_DAY -> tr("অর্ধেক দিন", "Half day", "نصف يوم")
    AttendanceStatus.ABSENT -> tr("অনুপস্থিত", "Absent", "غائب")
    AttendanceStatus.ON_LEAVE -> tr("ছুটিতে", "On leave", "إجازة")
    AttendanceStatus.MISSION -> tr("বাইরের কাজে", "Field / mission", "مهمة")
    AttendanceStatus.HOLIDAY -> tr("ছুটির দিনে কাজ", "Worked on holiday", "عمل في عطلة")
}

@Composable
fun documentLabel(t: DocumentType): String = when (t) {
    DocumentType.IQAMA -> tr("ইকামা", "Iqama", "الإقامة")
    DocumentType.PASSPORT -> tr("পাসপোর্ট", "Passport", "جواز السفر")
    DocumentType.VISA -> tr("ভিসা", "Visa", "التأشيرة")
    DocumentType.HEALTH_CARD -> tr("হেলথ কার্ড", "Health card", "البطاقة الصحية")
    DocumentType.CONTRACT -> tr("চাকরির চুক্তি", "Contract", "العقد")
}

@Composable
fun assetLabel(c: AssetCategory): String = when (c) {
    AssetCategory.LAPTOP -> tr("ল্যাপটপ", "Laptop", "حاسوب")
    AssetCategory.MOBILE -> tr("মোবাইল ফোন", "Mobile phone", "هاتف")
    AssetCategory.VEHICLE -> tr("গাড়ি", "Vehicle", "مركبة")
    AssetCategory.SIM_CARD -> tr("সিম কার্ড", "SIM card", "شريحة")
    AssetCategory.ACCESS_CARD -> tr("অফিস কার্ড", "Access card", "بطاقة دخول")
}

@Composable
fun letterLabel(t: HrLetterType): String = when (t) {
    HrLetterType.WARNING_LETTER -> tr("সতর্কীকরণ চিঠি", "Warning letter", "إنذار")
    HrLetterType.SALARY_CERTIFICATE -> tr("বেতনের সার্টিফিকেট", "Salary certificate", "شهادة راتب")
    HrLetterType.NOC_LETTER -> tr("অনাপত্তি পত্র (NOC)", "No-objection letter (NOC)", "عدم ممانعة")
    HrLetterType.APPRECIATION -> tr("প্রশংসাপত্র", "Appreciation letter", "شكر وتقدير")
}

@Composable
fun roleLabel(r: UserRole): String = when (r) {
    UserRole.SUPER_ADMIN -> tr("মালিক / সুপার অ্যাডমিন", "Owner / Super admin", "المالك")
    UserRole.HR_ADMIN -> tr("এইচআর", "HR", "الموارد البشرية")
    UserRole.MANAGER -> tr("ম্যানেজার", "Manager", "مدير")
    UserRole.EMPLOYEE -> tr("কর্মী", "Employee", "موظف")
}

@Composable
fun shiftTypeLabel(t: ShiftType): String = when (t) {
    ShiftType.FIXED -> tr("নির্দিষ্ট সময়", "Fixed hours", "ثابت")
    ShiftType.FLEXIBLE -> tr("নমনীয় সময়", "Flexible", "مرن")
    ShiftType.SPLIT -> tr("দুই ভাগে", "Split (two parts)", "مقسم")
    ShiftType.NIGHT -> tr("রাতের শিফট", "Night shift", "ليلي")
}

@Composable
fun channelLabel(c: NotificationChannel): String = when (c) {
    NotificationChannel.PUSH -> tr("অ্যাপে", "In app", "في التطبيق")
    NotificationChannel.WHATSAPP -> "WhatsApp"
    NotificationChannel.SMS -> "SMS"
    NotificationChannel.TELEGRAM -> "Telegram"
}

@Composable
fun weekdayLabel(d: DayOfWeek): String = when (d) {
    DayOfWeek.SATURDAY -> tr("শনি", "Sat", "السبت")
    DayOfWeek.SUNDAY -> tr("রবি", "Sun", "الأحد")
    DayOfWeek.MONDAY -> tr("সোম", "Mon", "الاثنين")
    DayOfWeek.TUESDAY -> tr("মঙ্গল", "Tue", "الثلاثاء")
    DayOfWeek.WEDNESDAY -> tr("বুধ", "Wed", "الأربعاء")
    DayOfWeek.THURSDAY -> tr("বৃহস্পতি", "Thu", "الخميس")
    else -> tr("শুক্র", "Fri", "الجمعة")
}

/** "রবি, ০১-১২-২০২৬" style date. */
@Composable
fun dateLabel(date: LocalDate): String =
    localDigits("${weekdayLabel(date.dayOfWeek)}, ${date.dayOfMonth.toString().padStart(2, '0')}-${date.monthNumber.toString().padStart(2, '0')}-${date.year}", LocalAppLanguage.current)

/** 12,345.50 BDT / ১২,৩৪৫.৫০ ৳ */
fun moneyText(amount: Double, currency: CurrencyCode, language: AppLanguage): String {
    val cents = (abs(amount) * 100).roundToLong()
    val whole = (cents / 100).toString().reversed().chunked(3).joinToString(",").reversed()
    val frac = (cents % 100).toString().padStart(2, '0')
    val sign = if (amount < 0) "-" else ""
    val number = if (frac == "00") "$sign$whole" else "$sign$whole.$frac"
    val unit = if (language == AppLanguage.BANGLA && currency == CurrencyCode.BDT) "টাকা" else currency.code
    return localDigits("$number $unit", language)
}

/** "৮ ঘণ্টা ১০ মি." */
fun hoursText(minutes: Int, language: AppLanguage): String {
    val h = minutes / 60
    val m = minutes % 60
    return localDigits(pick(language, "$h ঘণ্টা $m মি.", "${h}h ${m}m", "$h س $m د"), language)
}
