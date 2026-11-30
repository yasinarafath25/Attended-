package com.company.attendants.feature.employee

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.company.attendants.core.designsystem.BrandColors
import com.company.attendants.core.designsystem.KpiTile
import com.company.attendants.core.designsystem.SectionHeader
import com.company.attendants.core.designsystem.StatusPill
import com.company.attendants.core.i18n.AppStrings
import com.company.attendants.core.i18n.LocalAppLanguage
import com.company.attendants.core.i18n.dateLabel
import com.company.attendants.core.i18n.hoursText
import com.company.attendants.core.i18n.localDigits
import com.company.attendants.core.i18n.statusLabel
import com.company.attendants.core.i18n.tr
import com.company.attendants.data.repository.AttendanceStateSnapshot
import com.company.attendants.domain.engine.AttendanceAndPayrollEngine
import com.company.attendants.domain.model.AttendanceStatus
import com.company.attendants.domain.model.Employee
import com.company.attendants.presentation.AttendanceAppViewModel

/** "My month": a simple day-by-day list of the employee's own attendance. */
@Composable
internal fun EmployeeCalendarTab(
    employee: Employee,
    snapshot: AttendanceStateSnapshot,
    strings: AppStrings,
    viewModel: AttendanceAppViewModel
) {
    val language = LocalAppLanguage.current
    val records = snapshot.attendanceRecords.filter { it.employeeId == employee.id }.sortedByDescending { it.date }
    val presentDays = records.count { it.checkInMinute != null }
    val lateDays = records.count { it.status == AttendanceStatus.LATE }
    val leaveDays = records.count { it.status == AttendanceStatus.ON_LEAVE }
    val overtime = records.sumOf { it.overtimeMinutes }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SectionHeader(title = tr("এই মাসে আমার হাজিরা", "My attendance this month", "حضوري هذا الشهر"), subtitle = snapshot.activeMonthLabel)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiTile(tr("এসেছি", "Present", "حضرت"), localDigits("$presentDays", language) + " " + tr("দিন", "d", "يوم"), BrandColors.SuccessGreen, Modifier.weight(1f))
                KpiTile(tr("দেরি", "Late", "تأخر"), localDigits("$lateDays", language) + " " + tr("দিন", "d", "يوم"), BrandColors.WarningAmber, Modifier.weight(1f))
                KpiTile(tr("ছুটি", "Leave", "إجازة"), localDigits("$leaveDays", language) + " " + tr("দিন", "d", "يوم"), BrandColors.InfoBlue, Modifier.weight(1f))
            }
            if (overtime > 0) {
                Text(
                    tr("অতিরিক্ত কাজ (ওভারটাইম): ", "Extra time (overtime): ", "العمل الإضافي: ") + hoursText(overtime, language),
                    modifier = Modifier.padding(top = 8.dp), fontWeight = FontWeight.SemiBold, color = BrandColors.EmeraldPrimary
                )
            }
        }
        if (records.isEmpty()) {
            item { Text(tr("এখনো কোনো হাজিরা নেই।", "No attendance yet.", "لا يوجد حضور بعد."), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(records, key = { it.id }) { rec ->
            val color = when (rec.status) {
                AttendanceStatus.PRESENT -> BrandColors.SuccessGreen
                AttendanceStatus.LATE -> BrandColors.WarningAmber
                AttendanceStatus.MISSION -> BrandColors.InfoBlue
                AttendanceStatus.ON_LEAVE -> BrandColors.GoldAccent
                AttendanceStatus.HOLIDAY -> BrandColors.EmeraldPrimary
                else -> BrandColors.DangerRed
            }
            Card(shape = RoundedCornerShape(14.dp)) {
                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(dateLabel(rec.date), fontWeight = FontWeight.Bold)
                        if (rec.checkInMinute != null) {
                            val inT = AttendanceAndPayrollEngine.formatClockMinute(rec.checkInMinute!!)
                            val outT = rec.checkOutMinute?.let(AttendanceAndPayrollEngine::formatClockMinute) ?: tr("এখনো যাননি", "not out yet", "لم ينصرف")
                            Text(localDigits(tr("এসেছেন ", "In ", "حضور ") + inT + " • " + tr("গেছেন ", "Out ", "انصراف ") + outT, language),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val extras = buildList {
                            if (rec.workedMinutes > 0) add(tr("কাজ ", "Worked ", "عمل ") + hoursText(rec.workedMinutes, language))
                            if (rec.lateMinutes > 0) add(localDigits(tr("${rec.lateMinutes} মি. দেরি", "${rec.lateMinutes}m late", "تأخر ${rec.lateMinutes}د"), language))
                            if (rec.overtimeMinutes > 0) add(tr("ওভারটাইম ", "OT ", "إضافي ") + hoursText(rec.overtimeMinutes, language))
                            if (!rec.synced) add(tr("ফোনে জমা, পাঠানো বাকি", "saved on phone, not sent yet", "محفوظ، لم يُرسل"))
                        }
                        if (extras.isNotEmpty()) {
                            Text(extras.joinToString(" • "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    StatusPill(statusLabel(rec.status), color)
                }
            }
        }
    }
}
