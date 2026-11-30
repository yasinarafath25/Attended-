package com.company.attendants.feature.admin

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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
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
import androidx.compose.ui.unit.dp
import com.company.attendants.core.designsystem.BrandColors
import com.company.attendants.core.designsystem.ListRow
import com.company.attendants.core.designsystem.SectionHeader
import com.company.attendants.core.designsystem.StatusPill
import com.company.attendants.core.i18n.AppStrings
import com.company.attendants.core.i18n.localDigits
import com.company.attendants.core.i18n.requestTypeLabel
import com.company.attendants.core.i18n.tr
import com.company.attendants.data.repository.AttendanceStateSnapshot
import com.company.attendants.domain.model.AppLanguage
import com.company.attendants.domain.model.RequestStatus
import com.company.attendants.domain.model.RequestType
import com.company.attendants.domain.model.StaffRequest
import com.company.attendants.presentation.AttendanceAppViewModel
import kotlinx.datetime.daysUntil

@Composable
internal fun AdminApprovalsTab(
    snapshot: AttendanceStateSnapshot,
    strings: AppStrings,
    language: AppLanguage,
    viewModel: AttendanceAppViewModel
) {
    val pending = snapshot.requests.filter { it.status == RequestStatus.PENDING }.sortedBy { it.startDate }
    val reviewed = snapshot.requests.filter { it.status != RequestStatus.PENDING }.take(30)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                tr("অপেক্ষায় থাকা আবেদন", "Requests waiting", "طلبات بانتظار الرد") + " (" + localDigits(pending.size.toString(), language) + ")",
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold
            )
            Text(
                tr("প্রতিটি দেখে অনুমোদন বা বাতিল করুন। কর্মী সাথে সাথে ফলাফল দেখতে পাবেন।",
                    "Approve or reject each one. The employee sees the result right away.",
                    "وافق أو ارفض كل طلب. يرى الموظف النتيجة فورًا."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (pending.isEmpty()) {
            item {
                ListRow(Icons.Rounded.CheckCircle, tr("কোনো আবেদন অপেক্ষায় নেই ✓", "Nothing waiting ✓", "لا توجد طلبات ✓"), null, BrandColors.SuccessGreen)
            }
        }
        items(pending, key = { it.id }) { req -> PendingCard(req, snapshot, language, viewModel) }

        if (reviewed.isNotEmpty()) {
            item { Spacer(Modifier.height(6.dp)); SectionHeader(title = tr("আগে যা দেখেছেন", "Already reviewed", "تمت مراجعتها")) }
            items(reviewed, key = { "r-" + it.id }) { req ->
                val emp = snapshot.employees.firstOrNull { it.id == req.employeeId }
                Card(shape = RoundedCornerShape(14.dp)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${emp?.localizedName(language) ?: req.employeeId} • ${requestTypeLabel(req.type)}", fontWeight = FontWeight.SemiBold)
                            Text(localDigits(dateText(req), language), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (req.status == RequestStatus.APPROVED) StatusPill(tr("অনুমোদিত", "Approved", "مقبول"), BrandColors.SuccessGreen)
                        else StatusPill(tr("বাতিল", "Rejected", "مرفوض"), BrandColors.DangerRed)
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingCard(req: StaffRequest, snapshot: AttendanceStateSnapshot, language: AppLanguage, viewModel: AttendanceAppViewModel) {
    val emp = snapshot.employees.firstOrNull { it.id == req.employeeId }
    var note by remember(req.id) { mutableStateOf("") }
    val days = req.startDate.daysUntil(req.endDate) + 1
    val balance = when (req.type) {
        RequestType.LEAVE_ANNUAL -> emp?.annualLeaveBalance
        RequestType.LEAVE_SICK -> emp?.sickLeaveBalance
        RequestType.LEAVE_CASUAL -> emp?.casualLeaveBalance
        else -> null
    }
    Card(shape = RoundedCornerShape(18.dp)) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(emp?.localizedName(language) ?: req.employeeId, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                listOfNotNull(emp?.designation?.takeIf { it.isNotBlank() }, emp?.employeeCode).joinToString(" • "),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusPill(requestTypeLabel(req.type), BrandColors.InfoBlue)
                Spacer(Modifier.size(8.dp))
                Text(localDigits(dateText(req), language), fontWeight = FontWeight.SemiBold)
            }
            if (req.type.name.startsWith("LEAVE_") || req.type == RequestType.WORK_MISSION) {
                Text(
                    localDigits(tr("মোট $days দিন", "$days day(s)", "$days يوم"), language) +
                        (balance?.let { localDigits(tr(" • ছুটি বাকি আছে $it দিন", " • $it day(s) left", " • المتبقي $it"), language) } ?: ""),
                    color = if (balance != null && days > balance) BrandColors.DangerRed else MaterialTheme.colorScheme.onSurface
                )
            }
            req.hours?.let { Text(localDigits(tr("সময়: $it ঘণ্টা", "Hours: $it", "الساعات: $it"), language)) }
            req.amount?.let { Text(localDigits(tr("টাকা: ", "Amount: ", "المبلغ: ") + "$it ${emp?.salaryStructure?.currency?.code ?: ""}", language), fontWeight = FontWeight.SemiBold) }
            if (req.reason.isNotBlank() && req.reason != "Submitted via mobile app") {
                Text(tr("কারণ: ", "Reason: ", "السبب: ") + req.reason, style = MaterialTheme.typography.bodyMedium)
            }
            OutlinedTextField(
                note, { note = it },
                label = { Text(tr("কর্মীর জন্য মন্তব্য (ঐচ্ছিক)", "Note to employee (optional)", "ملاحظة (اختياري)")) },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { viewModel.reviewRequest(req.id, approve = true, note = note) },
                    modifier = Modifier.weight(1f).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandColors.SuccessGreen)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(tr("অনুমোদন", "Approve", "موافقة"), fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = { viewModel.reviewRequest(req.id, approve = false, note = note) }, modifier = Modifier.weight(1f).height(48.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = BrandColors.DangerRed, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(tr("বাতিল", "Reject", "رفض"), color = BrandColors.DangerRed)
                }
            }
        }
    }
}

private fun dateText(req: StaffRequest) =
    if (req.startDate == req.endDate) "${req.startDate}" else "${req.startDate} → ${req.endDate}"
