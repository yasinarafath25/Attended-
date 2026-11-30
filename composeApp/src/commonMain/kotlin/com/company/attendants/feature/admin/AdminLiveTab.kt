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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.company.attendants.core.designsystem.BrandColors
import com.company.attendants.core.designsystem.PhotoBox
import com.company.attendants.core.designsystem.StatusPill
import com.company.attendants.core.i18n.AppStrings
import com.company.attendants.core.i18n.localDigits
import com.company.attendants.core.i18n.statusLabel
import com.company.attendants.core.i18n.tr
import com.company.attendants.data.repository.AttendanceStateSnapshot
import com.company.attendants.domain.engine.AttendanceAndPayrollEngine
import com.company.attendants.domain.model.AppLanguage
import com.company.attendants.domain.model.AttendanceStatus
import com.company.attendants.domain.model.Employee
import com.company.attendants.domain.model.VerificationMethod
import com.company.attendants.presentation.AttendanceAppViewModel

private enum class LiveFilter { ALL, IN, NOT_IN, LATE }

/** Today's attendance: who came (when, how, where), who didn't; HR can correct a day. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdminLiveTab(
    snapshot: AttendanceStateSnapshot,
    strings: AppStrings,
    language: AppLanguage,
    viewModel: AttendanceAppViewModel
) {
    var branchId by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf(LiveFilter.ALL) }
    var correcting by remember { mutableStateOf<Employee?>(null) }
    fun d(x: Any) = localDigits(x.toString(), language)

    val today = snapshot.attendanceRecords.filter { it.date == snapshot.today }.associateBy { it.employeeId }
    val inBranch = snapshot.employees.filter { it.active && (branchId == null || it.branchId == branchId) }
    val shown = inBranch.filter { e ->
        val r = today[e.id]
        when (filter) {
            LiveFilter.ALL -> true
            LiveFilter.IN -> r?.checkInMinute != null
            LiveFilter.NOT_IN -> r?.checkInMinute == null && r?.status != AttendanceStatus.ON_LEAVE
            LiveFilter.LATE -> r?.status == AttendanceStatus.LATE
        }
    }.sortedBy { today[it.id]?.checkInMinute ?: Int.MAX_VALUE }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(filter == LiveFilter.ALL, { filter = LiveFilter.ALL }, label = { Text(tr("সবাই", "Everyone", "الكل") + " " + d(inBranch.size)) })
                FilterChip(filter == LiveFilter.IN, { filter = LiveFilter.IN }, label = { Text(tr("এসেছেন", "Came in", "حضروا") + " " + d(inBranch.count { today[it.id]?.checkInMinute != null })) })
                FilterChip(filter == LiveFilter.NOT_IN, { filter = LiveFilter.NOT_IN }, label = {
                    Text(tr("আসেননি", "Not in", "لم يحضروا") + " " + d(inBranch.count { today[it.id]?.checkInMinute == null && today[it.id]?.status != AttendanceStatus.ON_LEAVE }))
                })
                FilterChip(filter == LiveFilter.LATE, { filter = LiveFilter.LATE }, label = { Text(tr("দেরিতে", "Late", "متأخرون") + " " + d(inBranch.count { today[it.id]?.status == AttendanceStatus.LATE })) })
            }
        }
        if (snapshot.branches.size > 1) {
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(branchId == null, { branchId = null }, label = { Text(tr("সব অফিস", "All offices", "كل الفروع")) })
                    snapshot.branches.forEach { br -> FilterChip(branchId == br.id, { branchId = br.id }, label = { Text(br.name) }) }
                }
            }
        }
        if (shown.isEmpty()) {
            item { Text(tr("এই তালিকায় কেউ নেই।", "Nobody in this list.", "لا أحد."), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(shown, key = { it.id }) { emp ->
            val rec = today[emp.id]
            val branch = snapshot.branches.firstOrNull { it.id == emp.branchId }
            val (pill, color) = when {
                rec == null || (rec.checkInMinute == null && rec.status != AttendanceStatus.ON_LEAVE) -> tr("আসেননি", "Not in", "لم يحضر") to BrandColors.DangerRed
                else -> statusLabel(rec.status) to when (rec.status) {
                    AttendanceStatus.LATE -> BrandColors.WarningAmber
                    AttendanceStatus.MISSION -> BrandColors.InfoBlue
                    AttendanceStatus.ON_LEAVE -> BrandColors.GoldAccent
                    AttendanceStatus.ABSENT -> BrandColors.DangerRed
                    else -> BrandColors.SuccessGreen
                }
            }
            Card(shape = RoundedCornerShape(16.dp)) {
                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    PhotoBox(rec?.selfiePhotoId ?: emp.facePhotoId, 52.dp, viewModel::loadPhoto)
                    Spacer(Modifier.size(12.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(emp.localizedName(language), fontWeight = FontWeight.Bold)
                        Text(listOfNotNull(emp.designation.takeIf { it.isNotBlank() }, branch?.name).joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (rec?.checkInMinute != null) {
                            val how = when (rec.verificationMethod) {
                                VerificationMethod.LIVE_SELFIE, VerificationMethod.FACE_BIOMETRIC -> tr("মুখ যাচাই", "face check", "وجه")
                                VerificationMethod.FINGERPRINT -> tr("আঙুলের ছাপ", "fingerprint", "بصمة")
                                VerificationMethod.FIELD_GPS -> tr("ফিল্ড থেকে", "from field", "ميداني")
                                else -> tr("PIN", "PIN", "PIN")
                            }
                            val parts = buildList {
                                add(tr("এসেছেন ", "In ", "حضر ") + AttendanceAndPayrollEngine.formatClockMinute(rec.checkInMinute!!))
                                rec.checkOutMinute?.let { add(tr("গেছেন ", "Out ", "انصرف ") + AttendanceAndPayrollEngine.formatClockMinute(it)) }
                                add(how)
                                rec.distanceFromBranchMeters?.let { add(tr("অফিস থেকে ", "", "") + "${it.toInt()} " + tr("মি.", "m from office", "م")) }
                            }
                            Text(d(parts.joinToString(" • ")), style = MaterialTheme.typography.bodySmall)
                        }
                        if (rec?.note?.startsWith("Admin override") == true) {
                            Text(tr("এইচআর সংশোধন করেছেন", "Corrected by HR", "صححه الموارد البشرية"), style = MaterialTheme.typography.labelSmall, color = BrandColors.InfoBlue)
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        StatusPill(pill, color)
                        TextButton(onClick = { correcting = emp }) {
                            Icon(Icons.Rounded.EditCalendar, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(tr("ঠিক করুন", "Correct", "تصحيح"))
                        }
                    }
                }
            }
        }
    }

    correcting?.let { emp -> CorrectionDialog(emp, language, onDismiss = { correcting = null }) { status, ot, reason ->
        viewModel.manualOverride(emp.id, status, ot, reason)
        correcting = null
    } }
}

/** HR sets today's status for one employee; a reason is required and everything is logged. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CorrectionDialog(
    emp: Employee,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onSave: (AttendanceStatus, Int, String) -> Unit
) {
    var status by remember { mutableStateOf(AttendanceStatus.PRESENT) }
    var overtime by remember { mutableStateOf("0") }
    var reason by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("আজকের হাজিরা ঠিক করুন", "Correct today's attendance", "تصحيح حضور اليوم") + " — " + emp.localizedName(language)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(AttendanceStatus.PRESENT, AttendanceStatus.LATE, AttendanceStatus.ABSENT, AttendanceStatus.ON_LEAVE, AttendanceStatus.MISSION)
                        .forEach { s -> FilterChip(status == s, { status = s }, label = { Text(statusLabel(s)) }) }
                }
                OutlinedTextField(overtime, { overtime = it.filter(Char::isDigit) }, singleLine = true,
                    label = { Text(tr("ওভারটাইম (মিনিট)", "Overtime (minutes)", "إضافي (دقائق)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(reason, { reason = it; error = false },
                    label = { Text(tr("কারণ (অবশ্যই লিখুন)", "Reason (required)", "السبب (مطلوب)")) },
                    isError = error, modifier = Modifier.fillMaxWidth())
                Text(tr("এই পরিবর্তন অডিট লগে আপনার নামে থাকবে।", "This change is logged under your name.", "يُسجّل هذا التغيير باسمك."),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (reason.isBlank()) error = true else onSave(status, overtime.toIntOrNull() ?: 0, reason.trim())
            }) { Text(tr("সেভ", "Save", "حفظ")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("বাতিল", "Cancel", "إلغاء")) } }
    )
}
