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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.company.attendants.core.designsystem.BrandColors
import com.company.attendants.core.designsystem.SectionHeader
import com.company.attendants.core.designsystem.StatusPill
import com.company.attendants.core.i18n.AppStrings
import com.company.attendants.core.i18n.LocalAppLanguage
import com.company.attendants.core.i18n.assetLabel
import com.company.attendants.core.i18n.dateLabel
import com.company.attendants.core.i18n.documentLabel
import com.company.attendants.core.i18n.hoursText
import com.company.attendants.core.i18n.letterLabel
import com.company.attendants.core.i18n.localDigits
import com.company.attendants.core.i18n.moneyText
import com.company.attendants.core.i18n.tr
import com.company.attendants.data.repository.AttendanceStateSnapshot
import com.company.attendants.domain.model.Employee
import com.company.attendants.domain.model.ExpirySeverity
import com.company.attendants.presentation.AttendanceAppViewModel

/** "Salary": what I'll get this month (added / deducted, in plain words), plus my documents and letters. */
@Composable
internal fun EmployeePayslipTab(
    employee: Employee,
    snapshot: AttendanceStateSnapshot,
    strings: AppStrings,
    viewModel: AttendanceAppViewModel
) {
    val language = LocalAppLanguage.current
    val slip = viewModel.getEmployeePayrollSlip(employee.id)
    val docs = viewModel.getDocumentAlerts().filter { it.document.employeeId == employee.id }
    val letters = snapshot.hrLetters.filter { it.employeeId == employee.id }
    val assets = snapshot.assets.filter { it.employeeId == employee.id }
    val advances = snapshot.advances.filter { it.employeeId == employee.id && it.active }
    fun m(x: Double) = moneyText(x, employee.salaryStructure.currency, language)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (slip != null) {
            item {
                Card(shape = RoundedCornerShape(20.dp), elevation = CardDefaults.cardElevation(2.dp)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(tr("এ মাসে আপনি পাবেন", "You will get this month", "ستحصل هذا الشهر") + " • " + slip.monthLabel,
                            style = MaterialTheme.typography.labelLarge, color = BrandColors.EmeraldPrimary)
                        Text(m(slip.netPayable), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(tr("হিসাবটা এখন পর্যন্তের হাজিরা অনুযায়ী; মাস শেষে বদলাতে পারে।",
                            "Based on attendance so far; may change by month end.", "حسب الحضور حتى الآن."),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        HorizontalDivider()
                        Text(tr("যা যোগ হয়েছে", "Added", "الإضافات"), fontWeight = FontWeight.Bold, color = BrandColors.SuccessGreen)
                        Line(tr("মূল বেতন", "Basic salary", "الراتب الأساسي"), "+" + m(slip.basicSalary), BrandColors.SuccessGreen)
                        Line(tr("ভাতা (বাসা, যাতায়াত, খাবার)", "Allowances (housing, transport, food)", "البدلات"), "+" + m(slip.totalAllowances), BrandColors.SuccessGreen)
                        if (slip.overtimePay > 0) Line(tr("ওভারটাইম", "Overtime", "العمل الإضافي") + " (" + hoursText(slip.totalOvertimeMinutes, language) + ")", "+" + m(slip.overtimePay), BrandColors.SuccessGreen)
                        if (slip.approvedExpenses > 0) Line(tr("খরচের টাকা ফেরত", "Expense refunds", "استرداد مصاريف"), "+" + m(slip.approvedExpenses), BrandColors.SuccessGreen)
                        if (slip.bonus > 0) Line(tr("সময়মতো আসার বোনাস", "On-time bonus", "مكافأة الانضباط"), "+" + m(slip.bonus), BrandColors.SuccessGreen)
                        val cuts = slip.lateDeduction + slip.absentDeduction + slip.salafaInstallment
                        if (cuts > 0) {
                            HorizontalDivider()
                            Text(tr("যা কাটা হয়েছে", "Deducted", "الخصومات"), fontWeight = FontWeight.Bold, color = BrandColors.DangerRed)
                            if (slip.lateDeduction > 0) Line(localDigits(tr("দেরিতে আসা (${slip.lateDays} দিন)", "Late arrival (${slip.lateDays} days)", "التأخير (${slip.lateDays})"), language), "−" + m(slip.lateDeduction), BrandColors.DangerRed)
                            if (slip.absentDeduction > 0) Line(tr("অনুপস্থিত / অর্ধেক দিন", "Absent / half days", "الغياب"), "−" + m(slip.absentDeduction), BrandColors.DangerRed)
                            if (slip.salafaInstallment > 0) Line(tr("অগ্রিম টাকার কিস্তি", "Advance repayment", "قسط السلفة"), "−" + m(slip.salafaInstallment), BrandColors.DangerRed)
                        }
                        Spacer(Modifier.height(4.dp))
                        Button(onClick = { viewModel.exportPayslipPdf(employee.id) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                            Icon(Icons.Rounded.Download, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text(tr("পে-স্লিপ ডাউনলোড (PDF)", "Download payslip (PDF)", "تنزيل القسيمة"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (advances.isNotEmpty()) {
            item { SectionHeader(title = tr("আমার অগ্রিম টাকা (ধার)", "My salary advances", "سلفي")) }
            items(advances) { loan ->
                Card(shape = RoundedCornerShape(14.dp)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(loan.reason, fontWeight = FontWeight.SemiBold)
                        Text(tr("শোধ বাকি: ", "Still to repay: ", "المتبقي: ") + m(loan.remainingAmount) + " / " + m(loan.totalAmount), style = MaterialTheme.typography.bodySmall)
                        Text(tr("প্রতি মাসে বেতন থেকে কাটা হবে: ", "Deducted monthly from salary: ", "يُخصم شهريًا: ") + m(loan.monthlyInstallment), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        if (docs.isNotEmpty()) {
            item { SectionHeader(title = tr("আমার কাগজপত্র", "My documents", "مستنداتي")) }
            items(docs) { alert ->
                val (label, color) = when {
                    alert.daysRemaining < 0 -> tr("মেয়াদ শেষ!", "Expired!", "منتهية!") to BrandColors.DangerRed
                    alert.severity == ExpirySeverity.CRITICAL_7D -> localDigits(tr("${alert.daysRemaining} দিন বাকি", "${alert.daysRemaining} days left", "${alert.daysRemaining} يوم"), language) to BrandColors.DangerRed
                    alert.severity == ExpirySeverity.WARNING_30D -> localDigits(tr("${alert.daysRemaining} দিন বাকি", "${alert.daysRemaining} days left", "${alert.daysRemaining} يوم"), language) to BrandColors.WarningAmber
                    else -> tr("ঠিক আছে", "Valid", "سارية") to BrandColors.SuccessGreen
                }
                Card(shape = RoundedCornerShape(14.dp)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${documentLabel(alert.document.type)} • ${alert.document.documentNumber}", fontWeight = FontWeight.Bold)
                            Text(tr("মেয়াদ শেষ: ", "Expires: ", "تنتهي: ") + dateLabel(alert.document.expiryDate), style = MaterialTheme.typography.bodySmall)
                        }
                        StatusPill(label, color)
                    }
                }
            }
        }

        if (assets.isNotEmpty()) {
            item { SectionHeader(title = tr("অফিস থেকে পাওয়া জিনিস", "Company items with me", "عهدتي")) }
            items(assets) { asset ->
                Card(shape = RoundedCornerShape(14.dp)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                        Text(asset.modelName, fontWeight = FontWeight.SemiBold)
                        Text("${assetLabel(asset.category)} • ${asset.assetTag}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        if (letters.isNotEmpty()) {
            item { SectionHeader(title = tr("আমার চিঠি ও সার্টিফিকেট", "My letters & certificates", "خطاباتي")) }
            items(letters) { letter ->
                Card(shape = RoundedCornerShape(14.dp)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(letterLabel(letter.type), fontWeight = FontWeight.Bold)
                            Text(dateLabel(letter.issuedDate) + " • " + letter.referenceNo, style = MaterialTheme.typography.labelSmall)
                            Text(letter.summary, style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { viewModel.exportLetterPdf(letter) }) { Text(tr("ডাউনলোড", "Download", "تنزيل")) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Line(label: String, value: String, valueColor: Color) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = valueColor)
    }
}
