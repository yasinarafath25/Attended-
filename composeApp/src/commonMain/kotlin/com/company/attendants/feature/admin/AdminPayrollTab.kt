package com.company.attendants.feature.admin

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.company.attendants.core.designsystem.BrandColors
import com.company.attendants.core.designsystem.SectionHeader
import com.company.attendants.core.i18n.AppStrings
import com.company.attendants.core.i18n.localDigits
import com.company.attendants.core.i18n.moneyText
import com.company.attendants.core.i18n.tr
import com.company.attendants.data.repository.AttendanceStateSnapshot
import com.company.attendants.domain.engine.EosbResult
import com.company.attendants.domain.model.AppLanguage
import com.company.attendants.domain.model.Employee
import com.company.attendants.presentation.AttendanceAppViewModel
import kotlinx.datetime.daysUntil
import kotlin.math.ceil

/** Salary: this month's pay per person, bank file, salary advances and end-of-service calculator. */
@Composable
internal fun AdminPayrollTab(
    snapshot: AttendanceStateSnapshot,
    strings: AppStrings,
    language: AppLanguage,
    lastEosbResult: EosbResult?,
    viewModel: AttendanceAppViewModel
) {
    val slips = viewModel.getAllPayrollSlips()
    val active = snapshot.employees.filter { it.active }
    fun d(x: Any) = localDigits(x.toString(), language)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Total + bank file
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = BrandColors.EmeraldContainer)) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tr("এ মাসে মোট বেতন", "Total salary this month", "إجمالي رواتب الشهر") + " • " + snapshot.activeMonthLabel,
                        color = BrandColors.EmeraldDark, fontWeight = FontWeight.SemiBold)
                    slips.groupBy { it.currency }.forEach { (cur, list) ->
                        Text(moneyText(list.sumOf { it.netPayable }, cur, language), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(d(slips.size) + " " + tr("জন কর্মী", "employees", "موظف"), style = MaterialTheme.typography.bodySmall)
                    Button(onClick = viewModel::exportWpsCsv, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text(tr("ব্যাংকে দেওয়ার বেতন ফাইল (CSV)", "Salary file for the bank (CSV)", "ملف الرواتب للبنك"), fontWeight = FontWeight.Bold)
                    }
                    Text(tr("সৌদি ব্যাংকের WPS ফরম্যাট; Excel-এও খোলা যায়।", "Saudi WPS bank format; also opens in Excel.", "صيغة WPS؛ يفتح في Excel."),
                        style = MaterialTheme.typography.labelSmall, color = BrandColors.EmeraldDark)
                }
            }
        }

        // 2. Per employee
        item { SectionHeader(title = tr("প্রত্যেকের বেতন", "Pay per employee", "راتب كل موظف")) }
        items(slips, key = { it.employeeId }) { slip ->
            Card(shape = RoundedCornerShape(14.dp)) {
                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(slip.employeeName, fontWeight = FontWeight.Bold)
                        Text(
                            d(tr("এসেছেন ${slip.presentDays}/${slip.workingDays} দিন", "Present ${slip.presentDays}/${slip.workingDays} days", "حضر ${slip.presentDays}/${slip.workingDays}")) +
                                (if (slip.lateDays > 0) " • " + d(tr("দেরি ${slip.lateDays}", "late ${slip.lateDays}", "تأخر ${slip.lateDays}")) else ""),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(moneyText(slip.netPayable, slip.currency, language), fontWeight = FontWeight.Bold, color = BrandColors.EmeraldPrimary)
                    }
                    OutlinedButton(onClick = { viewModel.exportPayslipPdf(slip.employeeId) }) { Text(tr("পে-স্লিপ", "Payslip", "القسيمة")) }
                }
            }
        }

        // 3. Salary advance
        item { AdvanceCard(active, language, viewModel) }

        // 4. End of service
        item { EndOfServiceCard(active, snapshot, language, lastEosbResult, viewModel) }
    }
}

@Composable
private fun EmployeeChips(employees: List<Employee>, selected: String?, language: AppLanguage, onPick: (String) -> Unit) {
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        employees.forEach { e -> FilterChip(selected == e.id, { onPick(e.id) }, label = { Text(e.localizedName(language)) }) }
    }
}

@Composable
private fun AdvanceCard(employees: List<Employee>, language: AppLanguage, viewModel: AttendanceAppViewModel) {
    var empId by remember { mutableStateOf<String?>(null) }
    var total by remember { mutableStateOf("") }
    var monthly by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val emp = employees.firstOrNull { it.id == empId }
    val t = total.replace(",", "").toDoubleOrNull()
    val mth = monthly.replace(",", "").toDoubleOrNull()
    val msgPick = tr("কর্মী বাছাই করুন", "Pick an employee", "اختر موظفًا")
    val msgAmounts = tr("সঠিক টাকার পরিমাণ লিখুন (মাসিক কিস্তি মোটের চেয়ে বেশি নয়)", "Enter valid amounts (monthly ≤ total)", "أدخل مبالغ صحيحة")

    Card(shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("অগ্রিম টাকা দিন (সালাফা)", "Give a salary advance", "منح سلفة"), fontWeight = FontWeight.Bold)
            Text(tr("কর্মীকে এখন টাকা দিন; প্রতি মাসের বেতন থেকে কিস্তিতে কেটে নেওয়া হবে।",
                "Pay the employee now; it's deducted from salary in monthly parts.", "تُدفع الآن وتُخصم شهريًا من الراتب."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            EmployeeChips(employees, empId, language) { empId = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(total, { total = it }, label = { Text(tr("মোট টাকা", "Total", "الإجمالي")) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                OutlinedTextField(monthly, { monthly = it }, label = { Text(tr("মাসে কাটবে", "Per month", "شهريًا")) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
            }
            if (t != null && mth != null && mth > 0 && emp != null) {
                Text(localDigits(tr("${ceil(t / mth).toInt()} মাসে শোধ হবে", "Repaid in ${ceil(t / mth).toInt()} months", "يُسدد خلال ${ceil(t / mth).toInt()} شهر"), language),
                    style = MaterialTheme.typography.bodySmall, color = BrandColors.EmeraldPrimary)
            }
            OutlinedTextField(reason, { reason = it }, label = { Text(tr("কারণ", "Reason", "السبب")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            error?.let { Text(it, color = BrandColors.DangerRed, style = MaterialTheme.typography.bodySmall) }
            Button(onClick = {
                error = when {
                    empId == null -> msgPick
                    t == null || mth == null || t <= 0 || mth <= 0 || mth > t -> msgAmounts
                    else -> null
                }
                if (error == null) {
                    viewModel.addSalafa(empId!!, t!!, mth!!, reason.ifBlank { "Salary advance" })
                    total = ""; monthly = ""; reason = ""
                }
            }, modifier = Modifier.fillMaxWidth()) { Text(tr("অগ্রিম দিন", "Give advance", "منح السلفة")) }
        }
    }
}

@Composable
private fun EndOfServiceCard(
    employees: List<Employee>,
    snapshot: AttendanceStateSnapshot,
    language: AppLanguage,
    result: EosbResult?,
    viewModel: AttendanceAppViewModel
) {
    var empId by remember { mutableStateOf<String?>(null) }
    var years by remember { mutableStateOf("") }
    var resigned by remember { mutableStateOf(false) }
    var calculatedFor by remember { mutableStateOf<String?>(null) }
    val emp = employees.firstOrNull { it.id == empId }

    Card(shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("চাকরি শেষের পাওনা হিসাব", "End-of-service payment", "مكافأة نهاية الخدمة"), fontWeight = FontWeight.Bold)
            Text(tr("সৌদি শ্রম আইন অনুযায়ী চাকরি ছাড়ার সময় কর্মী কত টাকা পাবেন।",
                "How much an employee gets when leaving, under Saudi labour law.", "حسب نظام العمل السعودي."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            EmployeeChips(employees, empId, language) { id ->
                empId = id
                // Pre-fill years from the joining date.
                employees.firstOrNull { it.id == id }?.let { e ->
                    val y = e.joiningDate.daysUntil(snapshot.today) / 365.25
                    years = ((y * 10).toInt() / 10.0).toString()
                }
            }
            OutlinedTextField(years, { years = it }, label = { Text(tr("কত বছর চাকরি করেছেন", "Years worked", "سنوات الخدمة")) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(!resigned, { resigned = false }, label = { Text(tr("কোম্পানি চুক্তি শেষ করেছে", "Company ended contract", "أنهت الشركة العقد")) })
                FilterChip(resigned, { resigned = true }, label = { Text(tr("কর্মী নিজে ছাড়ছেন", "Employee resigned", "استقالة")) })
            }
            Button(
                onClick = { empId?.let { viewModel.calculateEosb(it, years.toDoubleOrNull() ?: 0.0, resigned); calculatedFor = it } },
                enabled = emp != null && years.toDoubleOrNull() != null,
                modifier = Modifier.fillMaxWidth()
            ) { Text(tr("হিসাব করুন", "Calculate", "احسب")) }
            if (result != null && calculatedFor != null && calculatedFor == empId && emp != null) {
                HorizontalDivider()
                val cur = emp.salaryStructure.currency
                Text(tr("পাবেন: ", "Payable: ", "المستحق: ") + moneyText(result.payableAmount, cur, language),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = BrandColors.EmeraldPrimary)
                if (result.entitlementRatio < 1.0) {
                    Text(localDigits(tr("পূর্ণ পাওনা ${moneyText(result.fullBenefitAmount, cur, language)}-এর ${(result.entitlementRatio * 100).toInt()}% (নিজে ছাড়ার কারণে)",
                        "${(result.entitlementRatio * 100).toInt()}% of full ${moneyText(result.fullBenefitAmount, cur, language)} (resignation)",
                        "${(result.entitlementRatio * 100).toInt()}٪ من المبلغ الكامل"), language), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
