package com.company.attendants.feature.employee

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.company.attendants.core.designsystem.ActionTile
import com.company.attendants.core.designsystem.BrandColors
import com.company.attendants.core.designsystem.KpiTile
import com.company.attendants.core.designsystem.SectionHeader
import com.company.attendants.core.i18n.AppStrings
import com.company.attendants.core.i18n.localDigits
import com.company.attendants.core.i18n.tr
import com.company.attendants.data.repository.AttendanceStateSnapshot
import com.company.attendants.domain.engine.AttendanceAndPayrollEngine
import com.company.attendants.domain.model.AppLanguage
import com.company.attendants.domain.model.Employee
import com.company.attendants.domain.model.FieldTaskStatus
import com.company.attendants.presentation.AttendanceAppViewModel
import com.company.attendants.presentation.EmployeeTab
import com.company.attendants.sync.ManagementRules
import kotlinx.coroutines.delay
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

private enum class DutyState { NOT_IN, ON_DUTY, ON_BREAK, DONE }

@Composable
internal fun EmployeeHomeTab(
    employee: Employee,
    snapshot: AttendanceStateSnapshot,
    strings: AppStrings,
    language: AppLanguage,
    viewModel: AttendanceAppViewModel,
    checkInBusy: Boolean = false
) {
    val branch = snapshot.branches.firstOrNull { it.id == employee.branchId }
    val shift = snapshot.shifts.firstOrNull { it.id == employee.shiftId }
    val today = snapshot.attendanceRecords.firstOrNull { it.employeeId == employee.id && it.date == snapshot.today }
    val state = when {
        today?.checkInMinute == null -> DutyState.NOT_IN
        today.checkOutMinute != null -> DutyState.DONE
        today.breaks.any { it.endMinute == null } -> DutyState.ON_BREAK
        else -> DutyState.ON_DUTY
    }
    val unsynced = snapshot.attendanceRecords.count { it.employeeId == employee.id && !it.synced }
    val myTasks = snapshot.fieldTasks.filter { it.employeeId == employee.id && it.status != FieldTaskStatus.COMPLETED }
    val myPending = snapshot.requests.count { it.employeeId == employee.id && it.status == com.company.attendants.domain.model.RequestStatus.PENDING }
    val faceOn = snapshot.faceVerificationRequired
    fun d(text: String) = localDigits(text, language)

    // Live clock for the "on duty" timer.
    var nowSecondOfDay by remember { mutableLongStateOf(secondOfDay()) }
    LaunchedEffect(state) {
        while (state == DutyState.ON_DUTY || state == DutyState.ON_BREAK) {
            nowSecondOfDay = secondOfDay()
            delay(1000)
        }
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // Index of the "My tasks" header (items before it depend on what's shown).
    val tasksIndex = 2 + (if (state == DutyState.NOT_IN) 1 + (if (faceOn && employee.facePhotoId == null) 1 else 0) else 0) +
        (if (unsynced > 0) 1 else 0) + 2

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Greeting
        item {
            val hour = (secondOfDay() / 3600).toInt()
            Column {
                Text(
                    "${greeting(hour)}, ${employee.localizedName(language).substringBefore(' ')}",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    d(
                        listOfNotNull(
                            snapshot.today.toString(),
                            shift?.let { "${ManagementRules.formatClock(it.startMinute)}–${ManagementRules.formatClock(it.endMinute)}" },
                            branch?.name
                        ).joinToString(" • ")
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 2. Today's status + the one main button
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val (title, detail) = when (state) {
                        DutyState.NOT_IN -> tr("আজ এখনো হাজিরা দেননি", "You haven't checked in today", "لم تسجل حضورك اليوم") to
                            tr("অফিসে পৌঁছে নিচের বোতামটি চাপুন", "Arrive at the office and tap the button below", "عند وصولك اضغط الزر أدناه")
                        DutyState.ON_DUTY -> tr("আপনি কাজে আছেন", "You are on duty", "أنت في العمل") to
                            tr("হাজিরা দিয়েছেন", "Checked in at", "وقت الحضور") + " " + d(AttendanceAndPayrollEngine.formatClockMinute(today!!.checkInMinute!!))
                        DutyState.ON_BREAK -> tr("আপনি বিরতিতে আছেন", "You are on a break", "أنت في استراحة") to
                            tr("বিরতি শেষ হলে বোতাম চাপুন", "Tap the button when your break is over", "اضغط الزر عند انتهاء الاستراحة")
                        DutyState.DONE -> tr("আজকের কাজ শেষ ✓", "Done for today ✓", "انتهى عمل اليوم ✓") to
                            tr("আজ কাজ করেছেন", "Worked today", "عملت اليوم") + " " + d(AttendanceAndPayrollEngine.formatMinutes(today!!.workedMinutes))
                    }
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

                    if (state == DutyState.ON_DUTY || state == DutyState.ON_BREAK) {
                        val worked = (nowSecondOfDay - today!!.checkInMinute!! * 60L).coerceAtLeast(0)
                        Text(
                            d("${(worked / 3600).toString().padStart(2, '0')}:${((worked % 3600) / 60).toString().padStart(2, '0')}:${(worked % 60).toString().padStart(2, '0')}"),
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = BrandColors.EmeraldPrimary
                        )
                    }

                    if (checkInBusy) {
                        CircularProgressIndicator()
                        Text(tr("লোকেশন যাচাই হচ্ছে…", "Checking your location…", "جارٍ التحقق من الموقع…"))
                    } else {
                        when (state) {
                            DutyState.NOT_IN -> BigRoundButton(
                                icon = if (faceOn) Icons.Rounded.Face else Icons.Rounded.Fingerprint,
                                label = tr("হাজিরা দিন", "Check in", "تسجيل الحضور"),
                                color = BrandColors.EmeraldPrimary,
                                onClick = { viewModel.startCheckIn(field = false) }
                            )
                            DutyState.ON_DUTY -> BigRoundButton(
                                icon = Icons.AutoMirrored.Rounded.Logout,
                                label = tr("ছুটি নিন", "Check out", "تسجيل الانصراف"),
                                color = BrandColors.DangerRed,
                                onClick = viewModel::checkOut
                            )
                            DutyState.ON_BREAK -> BigRoundButton(
                                icon = Icons.Rounded.Coffee,
                                label = tr("বিরতি শেষ", "End break", "إنهاء الاستراحة"),
                                color = BrandColors.WarningAmber,
                                onClick = viewModel::toggleBreak
                            )
                            DutyState.DONE -> BigRoundButton(
                                icon = Icons.Rounded.CheckCircle,
                                label = tr("আজ সম্পন্ন", "All done", "تم"),
                                color = BrandColors.SuccessGreen,
                                onClick = null
                            )
                        }
                    }

                    if (!checkInBusy && state == DutyState.ON_DUTY) {
                        OutlinedButton(onClick = viewModel::toggleBreak) {
                            Icon(Icons.Rounded.Coffee, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(tr("বিরতি নিন (নামাজ / খাবার)", "Take a break (prayer / meal)", "استراحة (صلاة / طعام)"))
                        }
                    }
                    if (!checkInBusy && state == DutyState.NOT_IN && employee.isFieldStaff) {
                        OutlinedButton(onClick = { viewModel.startCheckIn(field = true) }) {
                            Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(tr("অফিসের বাইরে থেকে হাজিরা (ফিল্ড)", "Check in from a field site", "حضور من موقع ميداني"))
                        }
                    }
                }
            }
        }

        // 3. How it works (only before check-in)
        if (state == DutyState.NOT_IN) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    HowStep("১", Icons.Rounded.TouchApp, tr("বোতাম চাপুন", "Tap the button", "اضغط الزر"), Modifier.weight(1f))
                    if (faceOn) HowStep("২", Icons.Rounded.Face, tr("মুখ দেখিয়ে পলক ফেলুন", "Show face & blink", "أظهر وجهك وارمش"), Modifier.weight(1f))
                    HowStep(if (faceOn) "৩" else "২", Icons.Rounded.LocationOn, tr("অফিসে থাকলে হাজিরা হবে", "Recorded if at office", "يُسجّل إن كنت في المكتب"), Modifier.weight(1f))
                }
            }
            if (faceOn && employee.facePhotoId == null) {
                item {
                    Text(
                        tr(
                            "এইচআর এখনো আপনার মুখের ছবি যোগ করেননি। ছবি যোগ না হওয়া পর্যন্ত মুখ দেখিয়ে হাজিরা দেওয়া যাবে না — এইচআরকে জানান।",
                            "HR has not added your face photo yet. Face check-in works after HR adds it — please tell HR.",
                            "لم تُضف الموارد البشرية صورة وجهك بعد. أبلغهم من فضلك."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandColors.DangerRed
                    )
                }
            }
        }

        // 4. Data waiting for internet
        if (unsynced > 0) {
            item {
                Surface(shape = RoundedCornerShape(14.dp), color = BrandColors.GoldContainer) {
                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = BrandColors.WarningAmber)
                        Spacer(Modifier.size(10.dp))
                        Text(
                            tr(
                                "${d(unsynced.toString())}টি হাজিরা ফোনে জমা আছে — ইন্টারনেট এলে নিজে থেকেই পাঠানো হবে।",
                                "$unsynced attendance record(s) saved on this phone — sent automatically when online.",
                                "$unsynced سجل محفوظ على الهاتف — سيُرسل تلقائيًا."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF423000)
                        )
                    }
                }
            }
        }

        // 5. Shortcuts
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionTile(
                        Icons.Rounded.EventNote, tr("ছুটি / অনুমতির আবেদন", "Leave / permission request", "طلب إجازة / استئذان"),
                        if (myPending > 0) tr("${d(myPending.toString())}টি অপেক্ষায়", "$myPending waiting", "$myPending بانتظار") else null,
                        BrandColors.InfoBlue, Modifier.weight(1f)
                    ) { viewModel.selectEmployeeTab(EmployeeTab.REQUESTS) }
                    ActionTile(
                        Icons.Rounded.DateRange, tr("আমার হাজিরার হিসাব", "My attendance", "حضوري"),
                        tr("এই মাসের দিনগুলো", "This month's days", "أيام هذا الشهر"),
                        BrandColors.EmeraldPrimary, Modifier.weight(1f)
                    ) { viewModel.selectEmployeeTab(EmployeeTab.CALENDAR) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionTile(
                        Icons.Rounded.Payments, tr("বেতন ও কাগজপত্র", "Salary & documents", "الراتب والمستندات"),
                        tr("পে-স্লিপ, চিঠি", "Payslip, letters", "قسيمة الراتب"),
                        BrandColors.GoldAccent, Modifier.weight(1f)
                    ) { viewModel.selectEmployeeTab(EmployeeTab.PAYSLIP) }
                    ActionTile(
                        Icons.Rounded.TaskAlt, tr("আমার কাজ", "My tasks", "مهامي"),
                        if (myTasks.isEmpty()) tr("কোনো কাজ নেই", "No tasks", "لا مهام") else tr("${d(myTasks.size.toString())}টি বাকি", "${myTasks.size} open", "${myTasks.size} مفتوحة"),
                        BrandColors.SuccessGreen, Modifier.weight(1f)
                    ) { if (myTasks.isNotEmpty()) scope.launch { listState.animateScrollToItem(tasksIndex) } }
                }
            }
        }

        // 6. Leave balance
        item {
            SectionHeader(title = tr("ছুটি বাকি আছে", "Leave remaining", "الإجازات المتبقية"))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiTile(tr("বার্ষিক", "Annual", "سنوية"), d("${employee.annualLeaveBalance}") + " " + tr("দিন", "days", "يوم"), BrandColors.EmeraldPrimary, Modifier.weight(1f))
                KpiTile(tr("অসুস্থতা", "Sick", "مرضية"), d("${employee.sickLeaveBalance}") + " " + tr("দিন", "days", "يوم"), BrandColors.InfoBlue, Modifier.weight(1f))
                KpiTile(tr("নৈমিত্তিক", "Casual", "عارضة"), d("${employee.casualLeaveBalance}") + " " + tr("দিন", "days", "يوم"), BrandColors.GoldAccent, Modifier.weight(1f))
            }
        }

        // 7. Tasks
        if (myTasks.isNotEmpty()) {
            item { SectionHeader(title = tr("আমার কাজ", "My tasks", "مهامي")) }
            items(myTasks) { task ->
                Card(shape = RoundedCornerShape(16.dp)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(task.title, fontWeight = FontWeight.SemiBold)
                            Text("${task.clientName} • ${task.locationName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(onClick = { viewModel.advanceTaskStatus(task.id) }) {
                            Text(if (task.status == FieldTaskStatus.ASSIGNED) tr("শুরু করুন", "Start", "ابدأ") else tr("শেষ করুন", "Finish", "إنهاء"))
                        }
                    }
                }
            }
        }

        // 8. Notices
        if (snapshot.notices.isNotEmpty()) {
            item { SectionHeader(title = tr("অফিসের নোটিশ", "Office notices", "إعلانات")) }
            items(snapshot.notices.take(5)) { notice ->
                Card(shape = RoundedCornerShape(16.dp)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                        Icon(Icons.Rounded.Campaign, contentDescription = null, tint = BrandColors.GoldAccent)
                        Spacer(Modifier.size(10.dp))
                        Column {
                            Text(notice.title, fontWeight = FontWeight.Bold)
                            Text(notice.body, style = MaterialTheme.typography.bodySmall)
                            Text(d(notice.dateLabel), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BigRoundButton(icon: ImageVector, label: String, color: Color, onClick: (() -> Unit)?) {
    Surface(
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        shape = CircleShape,
        color = color,
        shadowElevation = 8.dp,
        modifier = Modifier.size(168.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(54.dp))
            Spacer(Modifier.height(6.dp))
            Text(label, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun HowStep(number: String, icon: ImageVector, text: String, modifier: Modifier) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier.size(26.dp).clip(CircleShape).background(BrandColors.EmeraldContainer),
            contentAlignment = Alignment.Center
        ) { Text(number, fontWeight = FontWeight.Bold, color = BrandColors.EmeraldDark) }
        Icon(icon, contentDescription = null, tint = BrandColors.EmeraldPrimary, modifier = Modifier.size(22.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
    }
}

@Composable
private fun greeting(hour: Int): String = when (hour) {
    in 0..3 -> tr("শুভ রাত্রি", "Good night", "تصبح على خير")
    in 4..11 -> tr("শুভ সকাল", "Good morning", "صباح الخير")
    in 12..16 -> tr("শুভ দুপুর", "Good afternoon", "مساء الخير")
    else -> tr("শুভ সন্ধ্যা", "Good evening", "مساء الخير")
}

private fun secondOfDay(): Long {
    val t = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
    return t.hour * 3600L + t.minute * 60L + t.second
}
