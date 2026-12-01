package com.company.attendants.feature.admin

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.company.attendants.core.designsystem.BrandColors
import com.company.attendants.core.i18n.AppStrings
import com.company.attendants.core.i18n.assetLabel
import com.company.attendants.core.i18n.channelLabel
import com.company.attendants.core.i18n.dateLabel
import com.company.attendants.core.i18n.letterLabel
import com.company.attendants.core.i18n.localDigits
import com.company.attendants.core.i18n.tr
import com.company.attendants.data.repository.AttendanceStateSnapshot
import com.company.attendants.domain.model.AppLanguage
import com.company.attendants.domain.model.AssetCategory
import com.company.attendants.domain.model.Employee
import com.company.attendants.domain.model.HrLetterType
import com.company.attendants.domain.model.NotificationChannel
import com.company.attendants.presentation.AttendanceAppViewModel

private enum class HrSection { NOTICE, LETTER, ASSET, DEVICE, LOG }

/** One tool at a time: send a notice, issue a letter, record company items, reset a phone, see the log. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdminGovernanceTab(
    snapshot: AttendanceStateSnapshot,
    strings: AppStrings,
    language: AppLanguage,
    viewModel: AttendanceAppViewModel
) {
    var section by remember { mutableStateOf(HrSection.NOTICE) }
    val active = snapshot.employees.filter { it.active }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(section == HrSection.NOTICE, { section = HrSection.NOTICE }, label = { Text(tr("নোটিশ পাঠান", "Send notice", "إعلان")) })
            FilterChip(section == HrSection.LETTER, { section = HrSection.LETTER }, label = { Text(tr("চিঠি / সার্টিফিকেট", "Letters", "خطابات")) })
            FilterChip(section == HrSection.ASSET, { section = HrSection.ASSET }, label = { Text(tr("অফিসের জিনিস", "Company items", "العهد")) })
            FilterChip(section == HrSection.DEVICE, { section = HrSection.DEVICE }, label = { Text(tr("ফোন রিসেট", "Phone reset", "إعادة الهاتف")) })
            FilterChip(section == HrSection.LOG, { section = HrSection.LOG }, label = { Text(tr("কাজের লগ", "Activity log", "السجل")) })
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (section) {
                HrSection.NOTICE -> {
                    item { NoticeForm(viewModel) }
                    items(snapshot.notices, key = { it.id }) { n ->
                        Card(shape = RoundedCornerShape(14.dp)) {
                            Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(n.title, fontWeight = FontWeight.Bold)
                                Text(n.body, style = MaterialTheme.typography.bodySmall)
                                Text(localDigits(n.dateLabel, language) + " • " + n.authorName + " • " + n.channels.map { channelLabel(it) }.joinToString(),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                HrSection.LETTER -> {
                    item { LetterForm(active, language, viewModel) }
                    items(snapshot.hrLetters, key = { it.id }) { letter ->
                        val emp = snapshot.employees.firstOrNull { it.id == letter.employeeId }
                        Card(shape = RoundedCornerShape(14.dp)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${letterLabel(letter.type)} • ${emp?.localizedName(language) ?: ""}", fontWeight = FontWeight.Bold)
                                    Text(dateLabel(letter.issuedDate) + " • " + letter.referenceNo, style = MaterialTheme.typography.labelSmall)
                                    Text(letter.summary, style = MaterialTheme.typography.bodySmall)
                                }
                                TextButton(onClick = { viewModel.exportLetterPdf(letter) }) { Text(tr("PDF ডাউনলোড", "PDF", "PDF")) }
                            }
                        }
                    }
                }
                HrSection.ASSET -> {
                    item { AssetForm(active, language, viewModel) }
                    items(snapshot.assets, key = { it.id }) { a ->
                        val emp = snapshot.employees.firstOrNull { it.id == a.employeeId }
                        Card(shape = RoundedCornerShape(14.dp)) {
                            Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                                Text("${a.modelName} — ${emp?.localizedName(language) ?: ""}", fontWeight = FontWeight.Bold)
                                Text("${assetLabel(a.category)} • ${a.assetTag} • " + dateLabel(a.assignedDate), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                HrSection.DEVICE -> {
                    item {
                        Text(
                            tr("প্রতিটি অ্যাকাউন্ট একটি ফোনে লক থাকে, যাতে অন্য কেউ হাজিরা দিতে না পারে। কর্মী ফোন বদলালে এখানে রিসেট করুন — পরের লগইনে নতুন ফোন লক হবে।",
                                "Each account is locked to one phone so nobody can check in for someone else. If an employee changes phone, reset here — the next sign-in locks the new phone.",
                                "كل حساب مرتبط بهاتف واحد. أعد التعيين عند تغيير الهاتف."),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    items(active, key = { it.id }) { emp ->
                        Card(shape = RoundedCornerShape(14.dp)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(emp.localizedName(language), fontWeight = FontWeight.Bold)
                                    Text(
                                        if (emp.boundDeviceId == null) tr("এখনো কোনো ফোনে লগইন করেননি", "Not signed in on any phone yet", "لم يسجل الدخول بعد")
                                        else tr("একটি ফোনে লক আছে", "Locked to a phone", "مرتبط بهاتف"),
                                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(onClick = { viewModel.resetEmployeeDevice(emp.id) }, enabled = emp.boundDeviceId != null) {
                                    Icon(Icons.Rounded.LockReset, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text(tr("রিসেট", "Reset", "إعادة"))
                                }
                            }
                        }
                    }
                }
                HrSection.LOG -> {
                    item {
                        Text(tr("কে কখন কী পরিবর্তন করেছেন — এই তালিকা মোছা যায় না।", "Who changed what and when — this list can't be erased.", "من غيّر ماذا ومتى."),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    items(snapshot.auditLogs.take(100), key = { it.id }) { entry ->
                        Card(shape = RoundedCornerShape(12.dp)) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Text(actionLabel(entry.action), fontWeight = FontWeight.Bold, color = BrandColors.EmeraldPrimary, modifier = Modifier.weight(1f))
                                    Text(localDigits(entry.timestampLabel, language), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("${entry.actorName} → ${entry.targetSummary}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(entry.details, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    item { DemoResetButton(viewModel) }
                }
            }
        }
    }
}

@Composable
private fun EmployeePicker(employees: List<Employee>, selected: String?, language: AppLanguage, onPick: (String) -> Unit) {
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        employees.forEach { e -> FilterChip(selected == e.id, { onPick(e.id) }, label = { Text(e.localizedName(language)) }) }
    }
}

@Composable
private fun NoticeForm(viewModel: AttendanceAppViewModel) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var whatsapp by remember { mutableStateOf(false) }
    var sms by remember { mutableStateOf(false) }
    Card(shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("সব কর্মীকে নোটিশ", "Notice to all staff", "إعلان لجميع الموظفين"), fontWeight = FontWeight.Bold)
            Text(tr("সবাই অ্যাপের হোম পাতায় দেখবেন।", "Everyone sees it on their home screen.", "يظهر للجميع في الصفحة الرئيسية."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(title, { title = it }, label = { Text(tr("শিরোনাম", "Title", "العنوان")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(body, { body = it }, label = { Text(tr("বার্তা", "Message", "الرسالة")) }, minLines = 3, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(whatsapp, { whatsapp = !whatsapp }, label = { Text("WhatsApp") })
                FilterChip(sms, { sms = !sms }, label = { Text("SMS") })
            }
            Text(tr("WhatsApp/SMS শুধু চিহ্ন হিসেবে রাখা হয় — আসলে পাঠাতে আলাদা সার্ভিস যুক্ত করতে হবে।",
                "WhatsApp/SMS are recorded only — sending them needs a messaging service to be connected.",
                "يُسجّل فقط — الإرسال يحتاج خدمة رسائل."),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = {
                val channels = buildSet {
                    add(NotificationChannel.PUSH)
                    if (whatsapp) add(NotificationChannel.WHATSAPP)
                    if (sms) add(NotificationChannel.SMS)
                }
                viewModel.broadcastNotice(title.trim(), body.trim().ifBlank { title.trim() }, channels)
                title = ""; body = ""
            }, enabled = title.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text(tr("পাঠান", "Send", "إرسال")) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LetterForm(employees: List<Employee>, language: AppLanguage, viewModel: AttendanceAppViewModel) {
    var empId by remember { mutableStateOf<String?>(null) }
    var type by remember { mutableStateOf(HrLetterType.SALARY_CERTIFICATE) }
    var text by remember { mutableStateOf("") }
    Card(shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("চিঠি বা সার্টিফিকেট দিন", "Issue a letter or certificate", "إصدار خطاب"), fontWeight = FontWeight.Bold)
            Text(tr("কর্মী অ্যাপের \"বেতন\" ট্যাবে PDF হিসেবে পাবেন।", "The employee gets it as a PDF in their Salary tab.", "يحصل عليه الموظف كملف PDF."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            EmployeePicker(employees, empId, language) { empId = it }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HrLetterType.entries.forEach { t -> FilterChip(type == t, { type = t }, label = { Text(letterLabel(t)) }) }
            }
            OutlinedTextField(text, { text = it }, label = { Text(tr("চিঠিতে কী লেখা থাকবে", "What the letter says", "نص الخطاب")) }, minLines = 3, modifier = Modifier.fillMaxWidth())
            Button(onClick = { viewModel.issueHrLetter(empId!!, type, text.trim()); text = "" },
                enabled = empId != null && text.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text(tr("চিঠি দিন", "Issue", "إصدار")) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssetForm(employees: List<Employee>, language: AppLanguage, viewModel: AttendanceAppViewModel) {
    var empId by remember { mutableStateOf<String?>(null) }
    var category by remember { mutableStateOf(AssetCategory.MOBILE) }
    var model by remember { mutableStateOf("") }
    var tag by remember { mutableStateOf("") }
    Card(shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("কর্মীকে অফিসের জিনিস দিন", "Give a company item to an employee", "تسليم عهدة"), fontWeight = FontWeight.Bold)
            Text(tr("ফোন, ল্যাপটপ, গাড়ি ইত্যাদির হিসাব রাখুন।", "Keep track of phones, laptops, vehicles, etc.", "تتبع الهواتف والحواسيب والمركبات."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            EmployeePicker(employees, empId, language) { empId = it }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AssetCategory.entries.forEach { c -> FilterChip(category == c, { category = c }, label = { Text(assetLabel(c)) }) }
            }
            OutlinedTextField(model, { model = it }, label = { Text(tr("কোন জিনিস (মডেল)", "Which item (model)", "الطراز")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(tag, { tag = it }, label = { Text(tr("ট্যাগ / সিরিয়াল নম্বর", "Tag / serial number", "الرقم التسلسلي")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(onClick = { viewModel.addAsset(empId!!, tag.trim(), category, model.trim()); model = ""; tag = "" },
                enabled = empId != null && model.isNotBlank() && tag.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text(tr("দিন", "Assign", "تسليم")) }
        }
    }
}

@Composable
private fun DemoResetButton(viewModel: AttendanceAppViewModel) {
    val sync by viewModel.syncStatus.collectAsState()
    if (sync.serverMode) return // server data is managed on the server
    var confirm by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth()) {
        Text(tr("ডেমো ডাটা আবার শুরু করুন", "Reset demo data", "إعادة البيانات التجريبية"), color = BrandColors.DangerRed)
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(tr("সব ডাটা মুছবেন?", "Erase all data?", "مسح كل البيانات؟")) },
            text = { Text(tr("এই ফোনের সব হাজিরা ও পরিবর্তন মুছে ডেমো কোম্পানি ফিরে আসবে।", "All attendance and changes on this phone will be erased and the demo company restored.", "سيتم مسح كل البيانات.")) },
            confirmButton = { TextButton(onClick = { confirm = false; viewModel.resetDemoData() }) { Text(tr("মুছুন", "Erase", "مسح"), color = BrandColors.DangerRed) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(tr("বাতিল", "Cancel", "إلغاء")) } }
        )
    }
}

/** Audit codes in plain language (unknown codes are shown as-is). */
@Composable
private fun actionLabel(code: String): String = when (code) {
    "DEVICE_BOUND" -> tr("ফোন লক হলো", "Phone locked", "ربط الهاتف")
    "DEVICE_RESET" -> tr("ফোন রিসেট", "Phone reset", "إعادة الهاتف")
    "REQUEST_APPROVED" -> tr("আবেদন অনুমোদন", "Request approved", "موافقة")
    "REQUEST_REJECTED" -> tr("আবেদন বাতিল", "Request rejected", "رفض")
    "MOCK_GPS_ALERT" -> tr("নকল লোকেশন ধরা পড়েছে", "Fake location caught", "موقع مزيف")
    "MANUAL_ATTENDANCE_OVERRIDE" -> tr("হাজিরা সংশোধন", "Attendance corrected", "تصحيح حضور")
    "EMPLOYEE_CREATED" -> tr("নতুন কর্মী", "Employee added", "موظف جديد")
    "EMPLOYEE_UPDATED" -> tr("কর্মীর তথ্য বদল", "Employee updated", "تعديل موظف")
    "EMPLOYEE_DEACTIVATED" -> tr("কর্মী নিষ্ক্রিয়", "Employee deactivated", "تعطيل موظف")
    "EMPLOYEE_REACTIVATED" -> tr("কর্মী আবার সক্রিয়", "Employee reactivated", "تفعيل موظف")
    "EMPLOYEES_IMPORTED" -> tr("CSV থেকে কর্মী যোগ", "Employees imported", "استيراد موظفين")
    "PIN_RESET" -> tr("PIN বদল", "PIN changed", "تغيير PIN")
    "FACE_ENROLLED" -> tr("মুখের ছবি যোগ", "Face photo added", "إضافة صورة الوجه")
    "FACE_MISMATCH" -> tr("মুখ মেলেনি — হাজিরা বাতিল", "Face mismatch — check-in blocked", "وجه غير مطابق — رُفض الحضور")
    "FACE_APPROVED" -> tr("মুখ মিলেছে", "Face confirmed", "تأكيد الوجه")
    "FACE_FLAGGED" -> tr("মুখ মেলেনি", "Face not matching", "وجه غير مطابق")
    "FACE_RESET" -> tr("মুখের ছবি রিসেট", "Face photo reset", "إعادة صورة الوجه")
    "FACE_POLICY" -> tr("মুখ যাচাই নিয়ম বদল", "Face check setting", "إعداد التحقق")
    "BREAK_FACE_POLICY" -> tr("বিরতিতে মুখ যাচাই নিয়ম বদল", "Break face check setting", "إعداد التحقق في الاستراحة")
    "SHIFT_CREATED", "SHIFT_UPDATED", "SHIFT_DELETED" -> tr("শিফট বদল", "Shift changed", "تعديل وردية")
    "BRANCH_CREATED", "BRANCH_UPDATED", "BRANCH_DELETED", "GEOFENCE_UPDATED" -> tr("ব্রাঞ্চ বদল", "Branch changed", "تعديل فرع")
    "SALAFA_APPROVED" -> tr("অগ্রিম টাকা", "Salary advance", "سلفة")
    "HR_LETTER_ISSUED" -> tr("চিঠি দেওয়া", "Letter issued", "إصدار خطاب")
    "ASSET_ASSIGNED" -> tr("জিনিস দেওয়া", "Item assigned", "تسليم عهدة")
    "NOTICE_BROADCAST" -> tr("নোটিশ পাঠানো", "Notice sent", "إرسال إعلان")
    "TASK_ASSIGNED" -> tr("কাজ দেওয়া", "Task assigned", "تعيين مهمة")
    "WPS_CSV_EXPORTED" -> tr("বেতন ফাইল তৈরি", "Salary file exported", "تصدير ملف الرواتب")
    "COMPANY_CREATED", "COMPANY_RENAMED" -> tr("কোম্পানির তথ্য", "Company details", "بيانات الشركة")
    else -> code.lowercase().replace('_', ' ')
}
