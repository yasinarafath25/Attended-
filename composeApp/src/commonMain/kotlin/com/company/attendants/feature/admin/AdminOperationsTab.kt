package com.company.attendants.feature.admin

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.company.attendants.core.designsystem.BrandColors
import com.company.attendants.core.designsystem.ListRow
import com.company.attendants.core.designsystem.SectionHeader
import com.company.attendants.core.designsystem.StatusPill
import com.company.attendants.core.i18n.AppStrings
import com.company.attendants.core.i18n.dateLabel
import com.company.attendants.core.i18n.documentLabel
import com.company.attendants.core.i18n.localDigits
import com.company.attendants.core.i18n.tr
import com.company.attendants.data.repository.AttendanceStateSnapshot
import com.company.attendants.domain.model.AppLanguage
import com.company.attendants.domain.model.FieldTaskStatus
import com.company.attendants.presentation.AttendanceAppViewModel

/** Field work (assign outside tasks) and document expiry (iqama, passport, visa...). */
@Composable
internal fun AdminOperationsTab(
    snapshot: AttendanceStateSnapshot,
    strings: AppStrings,
    language: AppLanguage,
    viewModel: AttendanceAppViewModel
) {
    val alerts = viewModel.getDocumentAlerts()
    var showAllDocs by remember { mutableStateOf(false) }
    val shownDocs = if (showAllDocs) alerts else alerts.filter { it.daysRemaining <= 60 }
    val active = snapshot.employees.filter { it.active }
    var taskEmp by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var client by remember { mutableStateOf("") }
    var place by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val msgTask = tr("কর্মী বাছাই করুন এবং কাজের নাম ও জায়গা লিখুন", "Pick an employee and enter the task and place", "اختر موظفًا وأدخل المهمة والمكان")

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Field tasks
        item {
            SectionHeader(title = tr("বাইরের কাজ দিন", "Assign outside work", "تعيين مهمة ميدانية"))
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("কর্মী অ্যাপে কাজটি দেখবেন এবং \"শুরু\" / \"শেষ\" চাপবেন।", "The employee sees it in the app and taps Start / Finish.", "يرى الموظف المهمة في التطبيق."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        active.sortedByDescending { it.isFieldStaff }.forEach { e ->
                            FilterChip(taskEmp == e.id, { taskEmp = e.id }, label = { Text(e.localizedName(language)) })
                        }
                    }
                    OutlinedTextField(title, { title = it }, label = { Text(tr("কী কাজ?", "What is the task?", "ما المهمة؟")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(client, { client = it }, label = { Text(tr("ক্লায়েন্ট / কার কাছে (ঐচ্ছিক)", "Client (optional)", "العميل (اختياري)")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(place, { place = it }, label = { Text(tr("কোথায়?", "Where?", "أين؟")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    error?.let { Text(it, color = BrandColors.DangerRed, style = MaterialTheme.typography.bodySmall) }
                    Button(onClick = {
                        if (taskEmp == null || title.isBlank() || place.isBlank()) error = msgTask
                        else {
                            viewModel.assignFieldTask(taskEmp!!, title.trim(), client.trim(), place.trim())
                            title = ""; client = ""; place = ""; error = null
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text(tr("কাজ দিন", "Assign task", "تعيين")) }
                }
            }
        }
        val openTasks = snapshot.fieldTasks.sortedBy { it.status == FieldTaskStatus.COMPLETED }
        items(openTasks, key = { it.id }) { t ->
            val emp = snapshot.employees.firstOrNull { it.id == t.employeeId }
            val (label, color) = when (t.status) {
                FieldTaskStatus.ASSIGNED -> tr("দেওয়া হয়েছে", "Assigned", "مُسندة") to BrandColors.InfoBlue
                FieldTaskStatus.IN_PROGRESS -> tr("চলছে", "In progress", "قيد التنفيذ") to BrandColors.WarningAmber
                FieldTaskStatus.COMPLETED -> tr("শেষ ✓", "Done ✓", "منتهية ✓") to BrandColors.SuccessGreen
            }
            Card(shape = RoundedCornerShape(14.dp)) {
                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(t.title, fontWeight = FontWeight.Bold)
                        Text(listOfNotNull(emp?.localizedName(language), t.clientName.takeIf { it.isNotBlank() }, t.locationName.takeIf { it.isNotBlank() }).joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall)
                    }
                    StatusPill(label, color)
                }
            }
        }

        // 2. Document expiry
        item {
            SectionHeader(title = tr("কাগজপত্রের মেয়াদ", "Document expiry", "انتهاء المستندات"))
            Text(tr("যেসব ইকামা/পাসপোর্ট/ভিসা/হেলথ কার্ডের মেয়াদ ৬০ দিনের মধ্যে শেষ হবে।", "Iqama / passport / visa / health cards expiring within 60 days.", "المستندات التي تنتهي خلال 60 يومًا."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (shownDocs.isEmpty()) {
            item { ListRow(Icons.Rounded.AddLocationAlt, tr("শিগগিরই কোনো মেয়াদ শেষ হচ্ছে না ✓", "Nothing expiring soon ✓", "لا شيء ينتهي قريبًا ✓"), null, BrandColors.SuccessGreen) }
        }
        items(shownDocs, key = { it.document.id }) { alert ->
            val emp = snapshot.employees.firstOrNull { it.id == alert.document.employeeId }
            val (label, color) = when {
                alert.daysRemaining < 0 -> tr("মেয়াদ শেষ!", "Expired!", "منتهية!") to BrandColors.DangerRed
                alert.daysRemaining <= 7 -> localDigits(tr("${alert.daysRemaining} দিন বাকি", "${alert.daysRemaining} days left", "${alert.daysRemaining} يوم"), language) to BrandColors.DangerRed
                alert.daysRemaining <= 30 -> localDigits(tr("${alert.daysRemaining} দিন বাকি", "${alert.daysRemaining} days left", "${alert.daysRemaining} يوم"), language) to BrandColors.WarningAmber
                else -> localDigits(tr("${alert.daysRemaining} দিন বাকি", "${alert.daysRemaining} days left", "${alert.daysRemaining} يوم"), language) to BrandColors.InfoBlue
            }
            Card(shape = RoundedCornerShape(14.dp)) {
                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${emp?.localizedName(language) ?: ""} — ${documentLabel(alert.document.type)}", fontWeight = FontWeight.Bold)
                        Text(alert.document.documentNumber + " • " + tr("মেয়াদ ", "expires ", "تنتهي ") + dateLabel(alert.document.expiryDate), style = MaterialTheme.typography.bodySmall)
                        if (alert.document.notes.isNotBlank()) Text(alert.document.notes, style = MaterialTheme.typography.labelSmall, color = color)
                    }
                    StatusPill(label, color)
                }
            }
        }
        if (!showAllDocs && alerts.size > shownDocs.size) {
            item { TextButton(onClick = { showAllDocs = true }) { Text(tr("সব কাগজপত্র দেখুন", "Show all documents", "عرض الكل")) } }
        }

        // 3. Branches live in the Team tab now.
        item {
            ListRow(Icons.Rounded.AddLocationAlt, tr("অফিস / ব্রাঞ্চ ও লোকেশন", "Offices / branches & location", "الفروع والموقع"),
                tr("কর্মী ট্যাবে সেট করুন (GPS দিয়ে)", "Set them in the People tab (with GPS)", "من تبويب الموظفين"), BrandColors.EmeraldPrimary) {
                viewModel.openTeam(null)
            }
        }
    }
}
