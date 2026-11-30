package com.company.attendants.feature.employee

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.BeachAccess
import androidx.compose.material.icons.rounded.BusinessCenter
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.MoneyOff
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.company.attendants.core.designsystem.BackBar
import com.company.attendants.core.designsystem.BrandColors
import com.company.attendants.core.designsystem.ListRow
import com.company.attendants.core.designsystem.SectionHeader
import com.company.attendants.core.designsystem.StatusPill
import com.company.attendants.core.i18n.AppStrings
import com.company.attendants.core.i18n.LocalAppLanguage
import com.company.attendants.core.i18n.localDigits
import com.company.attendants.core.i18n.tr
import com.company.attendants.data.repository.AttendanceStateSnapshot
import com.company.attendants.domain.model.Employee
import com.company.attendants.domain.model.RequestStatus
import com.company.attendants.domain.model.RequestType
import com.company.attendants.presentation.AttendanceAppViewModel
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime

private data class RequestKind(
    val type: RequestType,
    val icon: ImageVector,
    val color: Color,
    val titleBn: String, val titleEn: String, val titleAr: String,
    val hintBn: String, val hintEn: String, val hintAr: String
) {
    val usesDateRange get() = type.name.startsWith("LEAVE_") || type == RequestType.WORK_MISSION
}

private val KINDS = listOf(
    RequestKind(RequestType.LEAVE_ANNUAL, Icons.Rounded.BeachAccess, BrandColors.EmeraldPrimary,
        "বার্ষিক ছুটি", "Annual leave", "إجازة سنوية",
        "আগে থেকে পরিকল্পনা করা ছুটি", "Planned holiday", "إجازة مخططة"),
    RequestKind(RequestType.LEAVE_SICK, Icons.Rounded.LocalHospital, BrandColors.InfoBlue,
        "অসুস্থতার ছুটি", "Sick leave", "إجازة مرضية",
        "অসুস্থ হলে / ডাক্তারের কাছে গেলে", "When you are ill", "عند المرض"),
    RequestKind(RequestType.LEAVE_CASUAL, Icons.Rounded.WbSunny, BrandColors.GoldAccent,
        "নৈমিত্তিক ছুটি", "Casual leave", "إجازة عارضة",
        "হঠাৎ ব্যক্তিগত কাজে", "Sudden personal need", "حاجة شخصية طارئة"),
    RequestKind(RequestType.SHORT_PERMISSION, Icons.Rounded.HourglassTop, BrandColors.WarningAmber,
        "কয়েক ঘণ্টার অনুমতি", "Leave for a few hours", "استئذان لساعات",
        "দেরিতে আসা / আগে যাওয়া", "Come late / leave early", "تأخر أو خروج مبكر"),
    RequestKind(RequestType.MISSED_PUNCH, Icons.Rounded.Schedule, BrandColors.DangerRed,
        "হাজিরা দিতে ভুলে গেছি", "Forgot to check in/out", "نسيت تسجيل الحضور",
        "সময় সংশোধনের আবেদন", "Ask HR to correct the time", "طلب تصحيح الوقت"),
    RequestKind(RequestType.WORK_MISSION, Icons.Rounded.BusinessCenter, Color(0xFF7C3AED),
        "অফিসের কাজে বাইরে", "Work outside (mission)", "مهمة عمل",
        "ক্লায়েন্ট / সাইট ভিজিট", "Client or site visit", "زيارة عميل أو موقع"),
    RequestKind(RequestType.EXPENSE_CLAIM, Icons.Rounded.ReceiptLong, BrandColors.SuccessGreen,
        "খরচের টাকা ফেরত", "Expense refund", "استرداد مصاريف",
        "অফিসের কাজে নিজের টাকা খরচ হলে", "You paid for work costs", "دفعت مصاريف للعمل"),
    RequestKind(RequestType.LEAVE_UNPAID, Icons.Rounded.MoneyOff, Color(0xFF64748B),
        "বিনা বেতনে ছুটি", "Unpaid leave", "إجازة بدون راتب",
        "ছুটি শেষ হয়ে গেলে", "When leave balance is used up", "عند نفاد الرصيد"),
)

@Composable
internal fun EmployeeRequestsTab(
    employee: Employee,
    snapshot: AttendanceStateSnapshot,
    strings: AppStrings,
    viewModel: AttendanceAppViewModel
) {
    var chosen by remember { mutableStateOf<RequestKind?>(null) }
    val kind = chosen
    if (kind != null) {
        RequestForm(kind, employee, snapshot, viewModel, onDone = { chosen = null })
        return
    }
    val language = LocalAppLanguage.current
    val mine = snapshot.requests.filter { it.employeeId == employee.id }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(tr("কী দরকার? একটি বেছে নিন", "What do you need? Pick one", "ماذا تحتاج؟ اختر واحدًا"),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        items(KINDS) { k ->
            ListRow(k.icon, tr(k.titleBn, k.titleEn, k.titleAr), tr(k.hintBn, k.hintEn, k.hintAr), k.color, onClick = { chosen = k })
        }

        item { Spacer(Modifier.height(6.dp)); SectionHeader(title = tr("আমার আবেদনগুলো", "My requests", "طلباتي")) }
        if (mine.isEmpty()) {
            item { Text(tr("এখনো কোনো আবেদন করেননি।", "No requests yet.", "لا توجد طلبات بعد."), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(mine) { req ->
            val k = KINDS.firstOrNull { it.type == req.type }
            val (statusText, statusColor) = when (req.status) {
                RequestStatus.PENDING -> tr("অপেক্ষায়", "Waiting", "قيد الانتظار") to BrandColors.WarningAmber
                RequestStatus.APPROVED -> tr("অনুমোদিত ✓", "Approved ✓", "مقبول ✓") to BrandColors.SuccessGreen
                RequestStatus.REJECTED -> tr("বাতিল", "Rejected", "مرفوض") to BrandColors.DangerRed
            }
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(k?.let { tr(it.titleBn, it.titleEn, it.titleAr) } ?: req.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        StatusPill(statusText, statusColor)
                    }
                    Text(
                        localDigits(
                            (if (req.startDate == req.endDate) "${req.startDate}" else "${req.startDate} → ${req.endDate}") +
                                (req.hours?.let { " • ${it}h" } ?: "") +
                                (req.amount?.let { " • $it ${employee.salaryStructure.currency.code}" } ?: ""),
                            language
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (req.reason.isNotBlank()) Text(req.reason, style = MaterialTheme.typography.bodySmall)
                    req.reviewerName?.let {
                        Text(tr("দেখেছেন: ", "Reviewed by: ", "راجعه: ") + it + (req.reviewNote?.takeIf { n -> n.isNotBlank() }?.let { n -> " — $n" } ?: ""),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RequestForm(
    kind: RequestKind,
    employee: Employee,
    snapshot: AttendanceStateSnapshot,
    viewModel: AttendanceAppViewModel,
    onDone: () -> Unit
) {
    val language = LocalAppLanguage.current
    var from by remember { mutableStateOf(snapshot.today) }
    var to by remember { mutableStateOf(snapshot.today) }
    var hours by remember { mutableStateOf("2") }
    var amount by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf<String?>(null) } // "from" | "to"
    var error by remember { mutableStateOf<String?>(null) }

    val days = (from.daysUntil(to) + 1).coerceAtLeast(1)
    val balance = when (kind.type) {
        RequestType.LEAVE_ANNUAL -> employee.annualLeaveBalance
        RequestType.LEAVE_SICK -> employee.sickLeaveBalance
        RequestType.LEAVE_CASUAL -> employee.casualLeaveBalance
        else -> null
    }
    val title = tr(kind.titleBn, kind.titleEn, kind.titleAr)
    val msgReason = tr("কারণ লিখুন", "Please write a reason", "اكتب السبب")
    val msgDates = tr("শেষ তারিখ শুরুর আগে হতে পারে না", "End date can't be before start date", "تاريخ النهاية قبل البداية")
    val msgAmount = tr("সঠিক টাকার পরিমাণ লিখুন", "Enter a valid amount", "أدخل مبلغًا صحيحًا")
    val msgHours = tr("সঠিক ঘণ্টা লিখুন (যেমন 2)", "Enter valid hours (e.g. 2)", "أدخل ساعات صحيحة")

    Column(modifier = Modifier.fillMaxSize()) {
        BackBar(title = title, subtitle = tr(kind.hintBn, kind.hintEn, kind.hintAr), onBack = onDone)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                if (kind.usesDateRange) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DateButton(tr("শুরু", "From", "من"), from, Modifier.weight(1f)) { picking = "from" }
                        DateButton(tr("শেষ", "To", "إلى"), to, Modifier.weight(1f)) { picking = "to" }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        localDigits(tr("মোট $days দিন", "Total $days day(s)", "المجموع $days يوم"), language) +
                            (balance?.let { localDigits(tr(" • বাকি আছে $it দিন", " • $it day(s) left", " • المتبقي $it"), language) } ?: ""),
                        fontWeight = FontWeight.SemiBold
                    )
                    if (balance != null && days > balance) {
                        Text(
                            tr("সতর্কতা: আপনার এত দিনের ছুটি বাকি নেই।", "Warning: you don't have that many days left.", "تنبيه: رصيدك لا يكفي."),
                            color = BrandColors.DangerRed, style = MaterialTheme.typography.bodySmall
                        )
                    }
                } else {
                    DateButton(tr("তারিখ", "Date", "التاريخ"), from, Modifier.fillMaxWidth()) { picking = "from" }
                }
            }
            if (kind.type == RequestType.SHORT_PERMISSION) {
                item {
                    OutlinedTextField(hours, { hours = it }, label = { Text(tr("কত ঘণ্টা?", "How many hours?", "كم ساعة؟")) },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                }
            }
            if (kind.type == RequestType.EXPENSE_CLAIM) {
                item {
                    OutlinedTextField(amount, { amount = it },
                        label = { Text(tr("টাকার পরিমাণ", "Amount", "المبلغ") + " (${employee.salaryStructure.currency.code})") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                }
            }
            item {
                OutlinedTextField(
                    reason, { reason = it },
                    label = {
                        Text(
                            when (kind.type) {
                                RequestType.MISSED_PUNCH -> tr("কখন এসেছিলেন / গিয়েছিলেন? কেন ভুল হলো?", "When did you arrive/leave? What happened?", "متى حضرت/انصرفت؟ ماذا حدث؟")
                                RequestType.EXPENSE_CLAIM -> tr("কী খরচ? (রসিদ এইচআরকে দিন)", "What was it for? (give receipt to HR)", "ما المصروف؟")
                                else -> tr("কারণ", "Reason", "السبب")
                            }
                        )
                    },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            error?.let { item { Text(it, color = BrandColors.DangerRed) } }
            item {
                Button(
                    onClick = {
                        val h = hours.toDoubleOrNull()
                        val a = amount.replace(",", "").toDoubleOrNull()
                        error = when {
                            kind.usesDateRange && to < from -> msgDates
                            kind.type == RequestType.SHORT_PERMISSION && (h == null || h <= 0 || h > 12) -> msgHours
                            kind.type == RequestType.EXPENSE_CLAIM && (a == null || a <= 0) -> msgAmount
                            (kind.type == RequestType.MISSED_PUNCH || kind.type == RequestType.EXPENSE_CLAIM) && reason.isBlank() -> msgReason
                            else -> null
                        }
                        if (error == null) {
                            viewModel.submitRequest(
                                type = kind.type,
                                title = kind.titleEn + if (kind.usesDateRange && days > 1) " ($days days)" else "",
                                reason = reason,
                                startDate = from,
                                endDate = if (kind.usesDateRange) to else from,
                                hours = if (kind.type == RequestType.SHORT_PERMISSION) h else null,
                                amount = if (kind.type == RequestType.EXPENSE_CLAIM) a else null
                            )
                            onDone()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(tr("আবেদন পাঠান", "Send request", "إرسال الطلب"), fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    picking?.let { which ->
        val initial = if (which == "from") from else to
        val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds())
        DatePickerDialog(
            onDismissRequest = { picking = null },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        val date = Instant.fromEpochMilliseconds(ms).toLocalDateTime(TimeZone.UTC).date
                        if (which == "from") { from = date; if (to < date) to = date } else to = date
                    }
                    picking = null
                }) { Text(tr("ঠিক আছে", "OK", "موافق")) }
            },
            dismissButton = { TextButton(onClick = { picking = null }) { Text(tr("বাতিল", "Cancel", "إلغاء")) } }
        ) { DatePicker(state = state) }
    }
}

@Composable
private fun DateButton(label: String, date: LocalDate, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier.height(56.dp), shape = RoundedCornerShape(12.dp)) {
        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(6.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Text(localDigits(date.toString(), LocalAppLanguage.current), fontWeight = FontWeight.Bold)
        }
    }
}
