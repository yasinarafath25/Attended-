package com.company.attendants.feature.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.company.attendants.core.designsystem.BackBar
import com.company.attendants.core.designsystem.BrandColors
import com.company.attendants.core.designsystem.ListRow
import com.company.attendants.core.designsystem.PhotoBox
import com.company.attendants.core.designsystem.StatusPill
import com.company.attendants.core.i18n.AppStrings
import com.company.attendants.core.i18n.LocalAppLanguage
import com.company.attendants.core.i18n.localDigits
import com.company.attendants.core.i18n.tr
import com.company.attendants.data.repository.AttendanceStateSnapshot
import com.company.attendants.domain.engine.AttendanceAndPayrollEngine
import com.company.attendants.domain.engine.EosbResult
import com.company.attendants.domain.model.AppLanguage
import com.company.attendants.domain.model.FaceReview
import com.company.attendants.presentation.AdminTool
import com.company.attendants.presentation.AttendanceAppViewModel

/** "More" tab: a plain-language menu of every HR tool; picking one opens it full screen. */
@Composable
internal fun AdminMoreTab(
    tool: AdminTool?,
    snapshot: AttendanceStateSnapshot,
    strings: AppStrings,
    language: AppLanguage,
    lastEosbResult: EosbResult?,
    viewModel: AttendanceAppViewModel
) {
    if (tool != null) {
        Column(modifier = Modifier.fillMaxSize()) {
            BackBar(title = toolTitle(tool), subtitle = toolHint(tool), onBack = viewModel::closeAdminTool)
            Box(modifier = Modifier.weight(1f)) {
                when (tool) {
                    AdminTool.LIVE_ATTENDANCE -> AdminLiveTab(snapshot, strings, language, viewModel)
                    AdminTool.BRANCH_FIELD -> AdminOperationsTab(snapshot, strings, language, viewModel)
                    AdminTool.PAYROLL -> AdminPayrollTab(snapshot, strings, language, lastEosbResult, viewModel)
                    AdminTool.HR_DOCUMENTS -> AdminGovernanceTab(snapshot, strings, language, viewModel)
                    AdminTool.FACE_REVIEW -> FaceReviewScreen(snapshot, viewModel)
                    AdminTool.SETTINGS -> AdminSettingsScreen(snapshot, viewModel)
                }
            }
        }
        return
    }

    val toReview = snapshot.attendanceRecords.count { it.selfiePhotoId != null && it.faceReview == FaceReview.NOT_REVIEWED }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(tr("সব টুল", "All tools", "كل الأدوات"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        val entries = listOf(
            Triple(AdminTool.LIVE_ATTENDANCE, Icons.Rounded.Today, BrandColors.SuccessGreen),
            Triple(AdminTool.FACE_REVIEW, Icons.Rounded.Face, BrandColors.InfoBlue),
            Triple(AdminTool.PAYROLL, Icons.Rounded.Payments, BrandColors.GoldAccent),
            Triple(AdminTool.BRANCH_FIELD, Icons.Rounded.Map, Color(0xFF0891B2)),
            Triple(AdminTool.HR_DOCUMENTS, Icons.Rounded.Badge, Color(0xFF7C3AED)),
            Triple(AdminTool.SETTINGS, Icons.Rounded.Settings, Color(0xFF64748B)),
        )
        items(entries) { (t, icon, color) ->
            ListRow(
                icon, toolTitle(t), toolHint(t), color,
                trailing = if (t == AdminTool.FACE_REVIEW && toReview > 0) localDigits(toReview.toString(), language) else null
            ) { viewModel.openAdminTool(t) }
        }
    }
}

@Composable
private fun toolTitle(t: AdminTool) = when (t) {
    AdminTool.LIVE_ATTENDANCE -> tr("আজকের হাজিরা", "Today's attendance", "حضور اليوم")
    AdminTool.FACE_REVIEW -> tr("মুখ যাচাই (সেলফি)", "Face check (selfies)", "التحقق من الوجه")
    AdminTool.PAYROLL -> tr("বেতন ও অগ্রিম", "Salary & advances", "الرواتب والسلف")
    AdminTool.BRANCH_FIELD -> tr("ফিল্ড কাজ ও কাগজপত্রের মেয়াদ", "Field work & document expiry", "المهام الميدانية والمستندات")
    AdminTool.HR_DOCUMENTS -> tr("নোটিশ, চিঠি, অ্যাসেট ও নিরাপত্তা", "Notices, letters, assets & security", "إعلانات وخطابات وأمان")
    AdminTool.SETTINGS -> tr("সেটিংস", "Settings", "الإعدادات")
}

@Composable
private fun toolHint(t: AdminTool) = when (t) {
    AdminTool.LIVE_ATTENDANCE -> tr("কে কখন এসেছে, কে আসেনি; হাজিরা সংশোধন", "Who came when, who didn't; correct attendance", "من حضر ومتى؛ تصحيح الحضور")
    AdminTool.FACE_REVIEW -> tr("হাজিরার ছবি আর কর্মীর মূল ছবি মিলিয়ে দেখুন", "Compare check-in photos with the employee's photo", "قارن صور الحضور بصورة الموظف")
    AdminTool.PAYROLL -> tr("পে-স্লিপ, ব্যাংক ফাইল (WPS), অগ্রিম টাকা, চাকরি শেষের পাওনা", "Payslips, bank file (WPS), advances, end-of-service", "قسائم، ملف البنك، سلف، نهاية الخدمة")
    AdminTool.BRANCH_FIELD -> tr("কর্মীকে বাইরের কাজ দিন, ইকামা/পাসপোর্টের মেয়াদ দেখুন", "Assign outside work, watch iqama/passport expiry", "تعيين مهام ومتابعة انتهاء المستندات")
    AdminTool.HR_DOCUMENTS -> tr("সবাইকে নোটিশ, সার্টিফিকেট/সতর্কীকরণ চিঠি, ফোন/ল্যাপটপ, ডিভাইস রিসেট, লগ", "Notices, certificates/warnings, devices, phone reset, logs", "إعلانات وشهادات وأجهزة وسجلات")
    AdminTool.SETTINGS -> tr("মুখ যাচাই চালু/বন্ধ, কর্মীদের লগইনের তথ্য", "Face check on/off, staff login info", "تشغيل التحقق ومعلومات الدخول")
}

/** Side-by-side: employee's reference photo vs. the check-in selfie; HR confirms or flags. */
@Composable
internal fun FaceReviewScreen(snapshot: AttendanceStateSnapshot, viewModel: AttendanceAppViewModel) {
    val language = LocalAppLanguage.current
    var showAll by remember { mutableStateOf(false) }
    val records = snapshot.attendanceRecords
        .filter { it.selfiePhotoId != null && (showAll || it.faceReview == FaceReview.NOT_REVIEWED) }
        .sortedWith(compareByDescending<com.company.attendants.domain.model.AttendanceRecord> { it.date }.thenByDescending { it.checkInMinute ?: 0 })
        .take(100)

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!showAll, { showAll = false }, label = { Text(tr("যাচাই বাকি", "To check", "للمراجعة")) })
                FilterChip(showAll, { showAll = true }, label = { Text(tr("সব", "All", "الكل")) })
            }
        }
        item {
            Text(
                tr(
                    "বাঁ পাশে কর্মীর মূল ছবি, ডান পাশে হাজিরার সময়ের সেলফি। একই ব্যক্তি হলে ✓ চাপুন, না হলে ✗ — সন্দেহজনক হাজিরা লগে থাকবে।",
                    "Left: the employee's photo. Right: the check-in selfie. Tap ✓ if it's the same person, ✗ if not — it will be logged.",
                    "يسار: صورة الموظف. يمين: صورة الحضور. اضغط ✓ إن كان نفس الشخص و✗ إن لم يكن."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (records.isEmpty()) {
            item { ListRow(Icons.Rounded.Face, tr("দেখার মতো কিছু নেই ✓", "Nothing to check ✓", "لا شيء للمراجعة ✓"), null, BrandColors.SuccessGreen) }
        }
        items(records, key = { it.id }) { rec ->
            val emp = snapshot.employees.firstOrNull { it.id == rec.employeeId }
            val isReference = emp?.facePhotoId == rec.selfiePhotoId
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(emp?.localizedName(language) ?: rec.employeeId, fontWeight = FontWeight.Bold)
                            Text(
                                localDigits("${rec.date} • ${rec.checkInMinute?.let(AttendanceAndPayrollEngine::formatClockMinute) ?: ""}", language),
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        when (rec.faceReview) {
                            FaceReview.APPROVED -> StatusPill(tr("ঠিক আছে", "OK", "سليم"), BrandColors.SuccessGreen)
                            FaceReview.FLAGGED -> StatusPill(tr("সন্দেহজনক", "Suspicious", "مشبوه"), BrandColors.DangerRed)
                            FaceReview.NOT_REVIEWED -> Unit
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            PhotoBox(emp?.facePhotoId, 120.dp, viewModel::loadPhoto)
                            Text(tr("মূল ছবি", "Reference", "المرجع"), style = MaterialTheme.typography.labelSmall)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            PhotoBox(rec.selfiePhotoId, 120.dp, viewModel::loadPhoto)
                            Text(tr("হাজিরার সেলফি", "Check-in selfie", "صورة الحضور"), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (isReference) {
                        Text(tr("এটিই এই কর্মীর প্রথম (মূল) ছবি — ঠিক মানুষ কিনা নিশ্চিত করুন।", "This is the employee's first (reference) photo — make sure it's the right person.", "هذه الصورة المرجعية الأولى — تأكد من صحتها."),
                            style = MaterialTheme.typography.bodySmall, color = BrandColors.WarningAmber)
                    }
                    rec.faceMatchScore?.let { score ->
                        Text(
                            tr("সার্ভারে মুখ মিলেছে ✓ মিলের মান: ", "Server face match ✓ similarity: ", "تطابق الوجه ✓ التشابه: ") +
                                localDigits("${(score * 100).toInt()}%", language),
                            style = MaterialTheme.typography.bodySmall, color = BrandColors.SuccessGreen
                        )
                    }
                    if (rec.faceReview == FaceReview.NOT_REVIEWED) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { viewModel.reviewFace(rec.id, true) }, modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = BrandColors.SuccessGreen)) {
                                Text(tr("✓ একই ব্যক্তি", "✓ Same person", "✓ نفس الشخص"))
                            }
                            OutlinedButton(onClick = { viewModel.reviewFace(rec.id, false) }, modifier = Modifier.weight(1f)) {
                                Text(tr("✗ মিলছে না", "✗ Not a match", "✗ غير مطابق"), color = BrandColors.DangerRed)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AdminSettingsScreen(snapshot: AttendanceStateSnapshot, viewModel: AttendanceAppViewModel) {
    val sync by viewModel.syncStatus.collectAsState()
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(shape = RoundedCornerShape(16.dp)) {
                Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tr("হাজিরায় মুখ যাচাই বাধ্যতামূলক", "Require face check at check-in", "التحقق من الوجه إلزامي"), fontWeight = FontWeight.Bold)
                        Text(
                            tr(
                                "চালু থাকলে কর্মী ক্যামেরায় মুখ দেখিয়ে পলক ফেললে তবেই হাজিরা হবে, এবং সেলফি সংরক্ষিত থাকবে। iPhone-এ Face ID ব্যবহার হয়।",
                                "When on, staff must show their face and blink to check in; the selfie is kept. iPhones use Face ID.",
                                "عند التشغيل يجب إظهار الوجه والرمش؛ تُحفظ الصورة. يستخدم iPhone بصمة الوجه."
                            ),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.size(8.dp))
                    Switch(checked = snapshot.faceVerificationRequired, onCheckedChange = viewModel::setFaceVerification)
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(16.dp)) {
                Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tr("বিরতিতেও মুখ যাচাই", "Face check for breaks too", "التحقق من الوجه في الاستراحة"), fontWeight = FontWeight.Bold)
                        Text(
                            if (!snapshot.faceVerificationRequired) tr(
                                "আগে উপরের \"হাজিরায় মুখ যাচাই\" চালু করুন।",
                                "Turn on the face check above first.",
                                "فعّل التحقق من الوجه أعلاه أولاً."
                            ) else tr(
                                "চালু করলে খাওয়া, নামাজ বা অন্য বিরতিতে যাওয়ার ও ফেরার সময়ও কর্মীকে মুখ দেখাতে হবে। বন্ধ থাকলে মুখ যাচাই শুধু আসা ও চলে যাওয়ার সময়।",
                                "When on, staff also show their face when leaving for and returning from a break (meal, prayer...). When off, only at arrival and leaving.",
                                "عند التشغيل يُطلب التحقق من الوجه عند بدء الاستراحة والعودة منها. عند الإيقاف فقط عند الحضور والانصراف."
                            ),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.size(8.dp))
                    Switch(
                        checked = snapshot.breakFaceVerificationRequired && snapshot.faceVerificationRequired,
                        enabled = snapshot.faceVerificationRequired,
                        onCheckedChange = viewModel::setBreakFaceVerification
                    )
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tr("কর্মীরা কীভাবে অ্যাপে ঢুকবেন", "How staff sign in", "كيف يسجل الموظفون الدخول"), fontWeight = FontWeight.Bold)
                    Text(tr("১. ফোনে অ্যাপটি ইনস্টল করুন", "1. Install the app on their phone", "1. ثبّت التطبيق"))
                    Text(
                        tr("২. লগইন পাতায় সার্ভার ঘরে লিখুন: ", "2. In the Server box enter: ", "2. في خانة الخادم أدخل: ") +
                            sync.serverUrl.ifBlank { tr("(ডেমো মোড — শুধু এই ফোনে)", "(demo mode — this phone only)", "(وضع تجريبي)") },
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(tr("৩. তাঁর এমপ্লয়ি কোড ও PIN দিন (টিম ট্যাবে যা দিয়েছেন)", "3. Their employee code and PIN (set in the Team tab)", "3. رمز الموظف ورقم PIN"))
                    Text(tr("৪. প্রথম লগইনে ফোনটি সেই কর্মীর নামে লক হয়ে যাবে", "4. The phone gets locked to that employee at first sign-in", "4. يُربط الهاتف بالموظف عند أول دخول"))
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("সার্ভারের সাথে যোগাযোগ", "Server connection", "الاتصال بالخادم"), fontWeight = FontWeight.Bold)
                    Text(
                        if (!sync.serverMode) tr("ডেমো মোড: তথ্য শুধু এই ফোনে থাকে", "Demo mode: data stays on this phone", "وضع تجريبي")
                        else (sync.lastSyncLabel?.let { tr("শেষ সিঙ্ক: ", "Last sync: ", "آخر مزامنة: ") + it } ?: tr("এখনো সিঙ্ক হয়নি", "Not synced yet", "لم تتم المزامنة")),
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (sync.pendingCount > 0) {
                        Text(tr("পাঠানো বাকি: ", "Waiting to send: ", "بانتظار الإرسال: ") + sync.pendingCount, style = MaterialTheme.typography.bodySmall, color = BrandColors.WarningAmber)
                    }
                    if (sync.serverMode) {
                        OutlinedButton(onClick = viewModel::syncNow) { Text(tr("এখনই সিঙ্ক করুন", "Sync now", "زامن الآن")) }
                    }
                }
            }
        }
    }
}
