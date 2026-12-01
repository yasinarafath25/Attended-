package com.company.attendants.feature.admin

import com.company.attendants.core.i18n.pick
import com.company.attendants.core.i18n.LocalAppLanguage
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.company.attendants.core.i18n.AppStrings
import com.company.attendants.domain.model.Shift
import com.company.attendants.domain.model.ShiftType
import com.company.attendants.presentation.AttendanceAppViewModel
import com.company.attendants.sync.ManagementRules.formatClock
import com.company.attendants.sync.ManagementRules.parseClock
import kotlinx.datetime.DayOfWeek

/** Add (existing == null) or edit a shift. Times are entered as HH:MM (24h). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ShiftEditor(
    existing: Shift?,
    strings: AppStrings,
    viewModel: AttendanceAppViewModel,
    onClose: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val num = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var type by remember { mutableStateOf(existing?.type ?: ShiftType.FIXED) }
    var start by remember { mutableStateOf(formatClock(existing?.startMinute ?: 8 * 60)) }
    var end by remember { mutableStateOf(formatClock(existing?.endMinute ?: 16 * 60)) }
    var start2 by remember { mutableStateOf(existing?.splitSecondStartMinute?.let(::formatClock) ?: "16:00") }
    var end2 by remember { mutableStateOf(existing?.splitSecondEndMinute?.let(::formatClock) ?: "20:00") }
    var grace by remember { mutableStateOf((existing?.gracePeriodMinutes ?: 15).toString()) }
    var hours by remember { mutableStateOf(((existing?.requiredDailyMinutes ?: 480) / 60.0).toString()) }
    var otThreshold by remember { mutableStateOf((existing?.overtimeThresholdMinutes ?: 30).toString()) }
    var otRate by remember { mutableStateOf((existing?.regularOvertimeMultiplier ?: 1.5).toString()) }
    var holidayRate by remember { mutableStateOf((existing?.holidayOvertimeMultiplier ?: 2.0).toString()) }
    var offDays by remember { mutableStateOf(existing?.weeklyOffDays ?: setOf(DayOfWeek.FRIDAY)) }
    var error by remember { mutableStateOf<String?>(null) }

    fun save() {
        val s = parseClock(start)
        val e = parseClock(end)
        val s2 = if (type == ShiftType.SPLIT) parseClock(start2) else null
        val e2 = if (type == ShiftType.SPLIT) parseClock(end2) else null
        val g = grace.toIntOrNull()
        val h = hours.toDoubleOrNull()
        val ot = otThreshold.toIntOrNull()
        val r1 = otRate.toDoubleOrNull()
        val r2 = holidayRate.toDoubleOrNull()
        error = when {
            s == null || e == null -> pick(lang, "সময় ২৪-ঘণ্টা HH:MM আকারে লিখুন, যেমন 08:00 বা 17:30।", "Times must be HH:MM (24-hour), e.g. 08:00.", "يجب أن تكون الأوقات بصيغة HH:MM (24 ساعة)، مثل 08:00.")
            type == ShiftType.SPLIT && (s2 == null || e2 == null) -> pick(lang, "দ্বিতীয় ভাগের সময় HH:MM আকারে লিখুন।", "Second period times must be HH:MM.", "يجب أن تكون أوقات الفترة الثانية بصيغة HH:MM.")
            g == null || ot == null -> pick(lang, "ছাড়ের সময় ও ওভারটাইম মিনিটে (পূর্ণ সংখ্যায়) লিখুন।", "Grace and overtime threshold must be whole minutes.", "يجب أن تكون مهلة التأخير وحد العمل الإضافي دقائق صحيحة.")
            h == null -> pick(lang, "দিনে কত ঘণ্টা কাজ — সংখ্যায় লিখুন, যেমন 8।", "Required hours must be a number, e.g. 8 or 7.5.", "يجب أن تكون الساعات المطلوبة رقمًا، مثل 8 أو 7.5.")
            r1 == null || r2 == null -> pick(lang, "ওভারটাইম হার সংখ্যায় লিখুন, যেমন 1.5।", "Overtime rates must be numbers, e.g. 1.5.", "يجب أن تكون معدلات العمل الإضافي أرقامًا، مثل 1.5.")
            else -> null
        }
        if (error != null) return
        val shift = Shift(
            id = existing?.id.orEmpty(),
            name = name,
            type = type,
            startMinute = s!!,
            endMinute = e!!,
            splitSecondStartMinute = s2,
            splitSecondEndMinute = e2,
            gracePeriodMinutes = g!!,
            requiredDailyMinutes = (h!! * 60).toInt(),
            overtimeThresholdMinutes = ot!!,
            regularOvertimeMultiplier = r1!!,
            holidayOvertimeMultiplier = r2!!,
            weeklyOffDays = offDays
        )
        if (viewModel.saveShift(shift)) onClose() else error = viewModel.uiState.value.bannerMessage
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.cancel) }
            Text(
                if (existing == null) strings.addShift else existing.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        EditorCard(pick(lang, "শিফট", "Shift", "الوردية")) {
            Field(pick(lang, "নাম * (যেমন সকালের শিফট)", "Name * (e.g. Morning shift)", "الاسم *"), name) { name = it }
            ChoiceChips(pick(lang, "ধরন", "Type", "النوع"), ShiftType.entries, type, { com.company.attendants.core.i18n.shiftTypeLabel(it) }) { type = it }
            Text(
                when (type) {
                    ShiftType.FIXED -> pick(lang, "শুরুর সময় + ছাড়ের পরে এলে \"দেরি\" ধরা হবে।", "Late after start time + grace.", "Late after start time + grace.")
                    ShiftType.FLEXIBLE -> pick(lang, "দেরি ধরা হয় না; শুধু মোট ঘণ্টা দেখা হয়।", "No late marking; only total hours count.", "بدون احتساب تأخير؛ تُحسب الساعات الإجمالية فقط.")
                    ShiftType.SPLIT -> pick(lang, "একদিনে দুই ভাগে কাজ (যেমন সকাল ও সন্ধ্যা)।", "Two periods in one day (e.g. morning + evening).", "فترتان في يوم واحد (مثل صباحية + مسائية).")
                    ShiftType.NIGHT -> pick(lang, "শেষ সময় মধ্যরাতের পরে হতে পারে।", "End time may be after midnight.", "قد يكون وقت الانتهاء بعد منتصف الليل.")
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(pick(lang, "শুরু (HH:MM)", "Start (HH:MM)", "البداية"), start, modifier = Modifier.weight(1f)) { start = it }
                Field(pick(lang, "শেষ (HH:MM)", "End (HH:MM)", "النهاية"), end, modifier = Modifier.weight(1f)) { end = it }
            }
            if (type == ShiftType.SPLIT) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(pick(lang, "২য় ভাগ শুরু", "2nd start", "بداية 2"), start2, modifier = Modifier.weight(1f)) { start2 = it }
                    Field(pick(lang, "২য় ভাগ শেষ", "2nd end", "نهاية 2"), end2, modifier = Modifier.weight(1f)) { end2 = it }
                }
            }
        }

        EditorCard(pick(lang, "নিয়ম", "Rules", "القواعد")) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(pick(lang, "দেরির ছাড় (মিনিট)", "Grace (min)", "سماح"), grace, num, Modifier.weight(1f)) { grace = it }
                Field(pick(lang, "দিনে কত ঘণ্টা", "Hours per day", "ساعات/يوم"), hours, num, Modifier.weight(1f)) { hours = it }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(pick(lang, "কত মিনিট পর ওভারটাইম", "Overtime after (min)", "إضافي بعد"), otThreshold, num, Modifier.weight(1f)) { otThreshold = it }
                Field(pick(lang, "ওভারটাইম হার", "OT rate", "معدل"), otRate, num, Modifier.weight(1f)) { otRate = it }
                Field(pick(lang, "ছুটির দিনের হার", "Holiday rate", "معدل العطلة"), holidayRate, num, Modifier.weight(1f)) { holidayRate = it }
            }
        }

        EditorCard(pick(lang, "সাপ্তাহিক ছুটির দিন", "Weekly days off", "أيام العطلة")) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    DayOfWeek.SATURDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
                    DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY
                ).forEach { day ->
                    FilterChip(
                        selected = day in offDays,
                        onClick = { offDays = if (day in offDays) offDays - day else offDays + day },
                        label = { Text(com.company.attendants.core.i18n.weekdayLabel(day)) }
                    )
                }
            }
        }

        EditorActions(strings, error, onCancel = onClose, onSave = ::save)
        Spacer(Modifier.size(24.dp))
    }
}
