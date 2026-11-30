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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.Approval
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.company.attendants.core.designsystem.ActionTile
import com.company.attendants.core.designsystem.BrandColors
import com.company.attendants.core.designsystem.ListRow
import com.company.attendants.core.designsystem.SectionHeader
import com.company.attendants.core.i18n.AppStrings
import com.company.attendants.core.i18n.LocalAppLanguage
import com.company.attendants.core.i18n.localDigits
import com.company.attendants.core.i18n.tr
import com.company.attendants.data.repository.AttendanceStateSnapshot
import com.company.attendants.domain.model.AttendanceStatus
import com.company.attendants.domain.model.FaceReview
import com.company.attendants.domain.model.RequestStatus
import com.company.attendants.presentation.AdminTab
import com.company.attendants.presentation.AdminTool
import com.company.attendants.presentation.AttendanceAppViewModel
import com.company.attendants.presentation.TeamLaunch

@Composable
internal fun AdminDashboardTab(
    snapshot: AttendanceStateSnapshot,
    strings: AppStrings,
    viewModel: AttendanceAppViewModel
) {
    val language = LocalAppLanguage.current
    fun d(n: Any) = localDigits(n.toString(), language)

    val active = snapshot.employees.filter { it.active }
    val todayRecs = snapshot.attendanceRecords.filter { it.date == snapshot.today && active.any { e -> e.id == it.employeeId } }
    val onLeave = todayRecs.count { it.status == AttendanceStatus.ON_LEAVE }
    val late = todayRecs.count { it.status == AttendanceStatus.LATE }
    val present = todayRecs.count { it.checkInMinute != null }
    val notIn = (active.size - present - onLeave).coerceAtLeast(0)

    val pendingRequests = snapshot.requests.count { it.status == RequestStatus.PENDING }
    val selfiesToCheck = snapshot.attendanceRecords.count { it.selfiePhotoId != null && it.faceReview == FaceReview.NOT_REVIEWED }
    val flagged = snapshot.attendanceRecords.count { it.date == snapshot.today && it.faceReview == FaceReview.FLAGGED }
    val noLocation = snapshot.branches.count { it.latitude == 0.0 && it.longitude == 0.0 }
    val expiring = viewModel.getDocumentAlerts().count { it.daysRemaining <= 30 }
    val noFace = if (snapshot.faceVerificationRequired) active.count { it.facePhotoId == null } else 0
    val isNewCompany = active.size <= 1 || noLocation > 0

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(snapshot.companyName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(tr("আজ", "Today", "اليوم") + " " + d(snapshot.today), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // 0. First-time setup checklist
        if (isNewCompany) {
            item {
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = BrandColors.EmeraldContainer)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(tr("শুরু করতে এই ৪টি কাজ করুন", "Get started in 4 steps", "ابدأ في 4 خطوات"),
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = BrandColors.EmeraldDark)
                        SetupStep(noLocation == 0, tr("১. অফিসের লোকেশন সেট করুন", "1. Set the office location", "1. حدد موقع المكتب")) { viewModel.openTeam(null) }
                        SetupStep(snapshot.shifts.isNotEmpty(), tr("২. কাজের সময় (শিফট) দেখে নিন", "2. Check work hours (shift)", "2. راجع ساعات العمل")) { viewModel.openTeam(null) }
                        SetupStep(active.size > 1, tr("৩. কর্মী যোগ করুন", "3. Add employees", "3. أضف الموظفين")) { viewModel.openTeam(TeamLaunch.ADD_EMPLOYEE) }
                        SetupStep(false, tr("৪. কর্মীদের অ্যাপ, সার্ভার ঠিকানা ও তাদের কোড/PIN দিন", "4. Give staff the app, server address and their code/PIN", "4. أعطِ الموظفين التطبيق ورموزهم")) {
                            viewModel.openAdminTool(AdminTool.SETTINGS, fromDashboard = true)
                        }
                    }
                }
            }
        }

        // 1. Today in numbers
        item {
            SectionHeader(title = tr("আজকের হাজিরা", "Today's attendance", "حضور اليوم"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CountTile(d(present), tr("এসেছেন", "Present", "حاضر"), BrandColors.SuccessGreen, Modifier.weight(1f)) { viewModel.openAdminTool(AdminTool.LIVE_ATTENDANCE, fromDashboard = true) }
                CountTile(d(late), tr("দেরিতে", "Late", "متأخر"), BrandColors.WarningAmber, Modifier.weight(1f)) { viewModel.openAdminTool(AdminTool.LIVE_ATTENDANCE, fromDashboard = true) }
                CountTile(d(notIn), tr("আসেননি", "Not in", "غائب"), BrandColors.DangerRed, Modifier.weight(1f)) { viewModel.openAdminTool(AdminTool.LIVE_ATTENDANCE, fromDashboard = true) }
                CountTile(d(onLeave), tr("ছুটিতে", "On leave", "إجازة"), BrandColors.InfoBlue, Modifier.weight(1f)) { viewModel.openAdminTool(AdminTool.LIVE_ATTENDANCE, fromDashboard = true) }
            }
        }

        // 2. Needs attention
        item { SectionHeader(title = tr("যা আপনার দেখা দরকার", "Needs your attention", "يحتاج انتباهك")) }
        val todos = buildList<@Composable () -> Unit> {
            if (pendingRequests > 0) add {
                ListRow(Icons.Rounded.Approval, tr("ছুটি / অনুমতির আবেদন অপেক্ষায়", "Requests waiting for approval", "طلبات بانتظار الموافقة"),
                    tr("অনুমোদন বা বাতিল করুন", "Approve or reject", "وافق أو ارفض"), BrandColors.WarningAmber, trailing = d(pendingRequests)) {
                    viewModel.selectAdminTab(AdminTab.APPROVALS)
                }
            }
            if (flagged > 0) add {
                ListRow(Icons.Rounded.Warning, tr("সন্দেহজনক হাজিরা", "Suspicious check-ins", "حضور مشبوه"),
                    tr("মুখ মেলেনি বলে চিহ্নিত", "Marked as face not matching", "الوجه غير مطابق"), BrandColors.DangerRed, trailing = d(flagged)) {
                    viewModel.openAdminTool(AdminTool.FACE_REVIEW, fromDashboard = true)
                }
            }
            if (selfiesToCheck > 0) add {
                ListRow(Icons.Rounded.Face, tr("হাজিরার সেলফি মিলিয়ে দেখুন", "Check attendance selfies", "راجع صور الحضور"),
                    tr("একই ব্যক্তি কিনা দেখুন", "Confirm it's the same person", "تأكد أنه نفس الشخص"), BrandColors.InfoBlue, trailing = d(selfiesToCheck)) {
                    viewModel.openAdminTool(AdminTool.FACE_REVIEW, fromDashboard = true)
                }
            }
            if (noLocation > 0) add {
                ListRow(Icons.Rounded.LocationOff, tr("অফিসের লোকেশন সেট হয়নি", "Office location not set", "موقع المكتب غير محدد"),
                    tr("না করলে কেউ হাজিরা দিতে পারবে না", "Nobody can check in until it's set", "لا يمكن لأحد تسجيل الحضور"), BrandColors.DangerRed, trailing = d(noLocation)) {
                    viewModel.openTeam(null)
                }
            }
            if (expiring > 0) add {
                ListRow(Icons.Rounded.Schedule, tr("কাগজপত্রের মেয়াদ শেষ হচ্ছে", "Documents expiring soon", "مستندات تنتهي قريبًا"),
                    tr("ইকামা / পাসপোর্ট / ভিসা — ৩০ দিনের মধ্যে", "Iqama / passport / visa within 30 days", "خلال 30 يومًا"), BrandColors.WarningAmber, trailing = d(expiring)) {
                    viewModel.openAdminTool(AdminTool.BRANCH_FIELD, fromDashboard = true)
                }
            }
            if (noFace > 0) add {
                ListRow(Icons.Rounded.PersonOff, tr("মুখের ছবি নেই এমন কর্মী", "Staff without a face photo", "موظفون بلا صورة وجه"),
                    tr("ছবি না দিলে তারা হাজিরা দিতে পারবেন না — কর্মী খুলে \"ছবি তুলুন\" চাপুন", "They can't check in until you add it — open the employee, tap \"Take photo\"", "لا يمكنهم الحضور قبل إضافتها"), BrandColors.DangerRed, trailing = d(noFace)) {
                    viewModel.openTeam(null)
                }
            }
        }
        if (todos.isEmpty()) {
            item {
                ListRow(Icons.Rounded.CheckCircle, tr("সব ঠিক আছে ✓", "All clear ✓", "كل شيء على ما يرام ✓"),
                    tr("এই মুহূর্তে আপনার কিছু করার নেই", "Nothing needs you right now", "لا شيء يحتاجك الآن"), BrandColors.SuccessGreen)
            }
        } else {
            todos.forEach { row -> item { row() } }
        }

        // 3. Quick actions
        item { SectionHeader(title = tr("দ্রুত কাজ", "Quick actions", "إجراءات سريعة")) }
        val tiles = listOf<@Composable (Modifier) -> Unit>(
            { m -> ActionTile(Icons.Rounded.PersonAdd, tr("নতুন কর্মী যোগ", "Add employee", "إضافة موظف"), tr("একজন করে", "One at a time", "واحدًا تلو الآخر"), BrandColors.EmeraldPrimary, m) { viewModel.openTeam(TeamLaunch.ADD_EMPLOYEE) } },
            { m -> ActionTile(Icons.Rounded.UploadFile, tr("অনেক কর্মী একসাথে", "Many employees", "موظفون كثيرون"), tr("Excel / CSV থেকে", "From Excel / CSV", "من Excel"), BrandColors.EmeraldDark, m) { viewModel.openTeam(TeamLaunch.IMPORT_CSV) } },
            { m -> ActionTile(Icons.Rounded.Approval, tr("আবেদন অনুমোদন", "Approve requests", "الموافقة على الطلبات"), tr("ছুটি, অনুমতি, খরচ", "Leave, permission, expenses", "إجازات ومصاريف"), BrandColors.WarningAmber, m, badge = pendingRequests) { viewModel.selectAdminTab(AdminTab.APPROVALS) } },
            { m -> ActionTile(Icons.Rounded.Today, tr("আজ কে কে এসেছে", "Who is in today", "من حضر اليوم"), tr("সময় ও লোকেশনসহ", "With time & location", "مع الوقت والموقع"), BrandColors.SuccessGreen, m) { viewModel.openAdminTool(AdminTool.LIVE_ATTENDANCE, fromDashboard = true) } },
            { m -> ActionTile(Icons.Rounded.Face, tr("মুখ যাচাই", "Face check", "التحقق من الوجه"), tr("সেলফি মিলিয়ে দেখুন", "Review selfies", "راجع الصور"), BrandColors.InfoBlue, m, badge = selfiesToCheck) { viewModel.openAdminTool(AdminTool.FACE_REVIEW, fromDashboard = true) } },
            { m -> ActionTile(Icons.Rounded.Payments, tr("বেতন", "Salary", "الرواتب"), tr("পে-স্লিপ, অগ্রিম, এক্সপোর্ট", "Payslips, advances, export", "قسائم وسلف"), BrandColors.GoldAccent, m) { viewModel.openAdminTool(AdminTool.PAYROLL, fromDashboard = true) } },
            { m -> ActionTile(Icons.Rounded.Campaign, tr("নোটিশ পাঠান", "Send a notice", "إرسال إعلان"), tr("সব কর্মীকে জানান", "Tell all staff", "أبلغ الجميع"), Color(0xFF7C3AED), m) { viewModel.openAdminTool(AdminTool.HR_DOCUMENTS, fromDashboard = true) } },
            { m -> ActionTile(Icons.Rounded.AddLocationAlt, tr("ব্রাঞ্চ ও শিফট", "Branches & shifts", "الفروع والورديات"), tr("অফিস, কাজের সময়", "Offices, work hours", "المكاتب والأوقات"), BrandColors.DangerRed, m) { viewModel.openTeam(null) } },
            { m -> ActionTile(Icons.Rounded.AccessTime, tr("ফিল্ড কাজ", "Field tasks", "المهام الميدانية"), tr("কাজ দিন, মেয়াদ দেখুন", "Assign work, expiries", "تعيين المهام"), Color(0xFF0891B2), m) { viewModel.openAdminTool(AdminTool.BRANCH_FIELD, fromDashboard = true) } },
            { m -> ActionTile(Icons.Rounded.Settings, tr("সেটিংস", "Settings", "الإعدادات"), tr("মুখ যাচাই চালু/বন্ধ", "Face check on/off", "تشغيل/إيقاف"), Color(0xFF64748B), m) { viewModel.openAdminTool(AdminTool.SETTINGS, fromDashboard = true) } },
        )
        tiles.chunked(2).forEach { pair ->
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { tile -> tile(Modifier.weight(1f)) }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun CountTile(value: String, label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = color)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun SetupStep(done: Boolean, text: String, onClick: () -> Unit) {
    Card(onClick = onClick, shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (done) BrandColors.SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.size(10.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = if (done) FontWeight.Normal else FontWeight.SemiBold)
        }
    }
}
