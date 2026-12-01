package com.company.attendants.feature.admin

import androidx.compose.foundation.horizontalScroll
import com.company.attendants.core.i18n.pick
import com.company.attendants.core.i18n.LocalAppLanguage
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.company.attendants.core.designsystem.BrandColors
import com.company.attendants.core.i18n.AppStrings
import com.company.attendants.data.repository.AttendanceStateSnapshot
import com.company.attendants.domain.model.CurrencyCode
import com.company.attendants.domain.model.Employee
import com.company.attendants.domain.model.SalaryStructure
import com.company.attendants.domain.model.UserRole
import com.company.attendants.presentation.AttendanceAppViewModel
import com.company.attendants.sync.EmployeeProfile
import com.company.attendants.sync.ManagementRules
import kotlinx.datetime.LocalDate

/** Add (existing == null) or edit an employee. */
@Composable
internal fun EmployeeEditor(
    existing: Employee?,
    snapshot: AttendanceStateSnapshot,
    strings: AppStrings,
    actorRole: UserRole,
    actorId: String,
    viewModel: AttendanceAppViewModel,
    onClose: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val isNew = existing == null
    val p = existing?.let(EmployeeProfile::from)
    val num = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    val digits = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)

    // New employee: next serial code (EMP001, EMP002…) filled in automatically — HR can still change it.
    var code by remember {
        mutableStateOf(p?.employeeCode ?: ManagementRules.nextEmployeeCode(snapshot.employees.map { it.employeeCode }))
    }
    var fullName by remember { mutableStateOf(p?.fullName.orEmpty()) }
    var nameBn by remember { mutableStateOf(p?.fullNameBn.orEmpty()) }
    var nameAr by remember { mutableStateOf(p?.fullNameAr.orEmpty()) }
    var email by remember { mutableStateOf(p?.email.orEmpty()) }
    var phone by remember { mutableStateOf(p?.phone.orEmpty()) }
    var role by remember { mutableStateOf(p?.role ?: UserRole.EMPLOYEE) }
    var department by remember { mutableStateOf(p?.department.orEmpty()) }
    var designation by remember { mutableStateOf(p?.designation.orEmpty()) }
    // Office: filled in automatically (the HR person's own office, else the first one) — can be changed.
    var branchId by remember {
        mutableStateOf(
            p?.branchId
                ?: snapshot.employees.firstOrNull { it.id == actorId }?.branchId?.takeIf { b -> snapshot.branches.any { it.id == b } }
                ?: snapshot.branches.firstOrNull()?.id.orEmpty()
        )
    }
    // Work hours are typed by HR (no fixed default). Existing employee: their current hours.
    val currentShift = p?.shiftId?.let { id -> snapshot.shifts.firstOrNull { it.id == id } }
    var startText by remember { mutableStateOf(currentShift?.let { ManagementRules.formatClock(it.startMinute) }.orEmpty()) }
    var endText by remember { mutableStateOf(currentShift?.let { ManagementRules.formatClock(it.endMinute) }.orEmpty()) }
    var joining by remember { mutableStateOf((p?.joiningDate ?: snapshot.today).toString()) }
    var fieldStaff by remember { mutableStateOf(p?.isFieldStaff ?: false) }
    val salary = p?.salaryStructure
    var basic by remember { mutableStateOf(salary?.basicSalary?.toString() ?: "") }
    var housing by remember { mutableStateOf(salary?.housingAllowance?.toString() ?: "0") }
    var transport by remember { mutableStateOf(salary?.transportAllowance?.toString() ?: "0") }
    var food by remember { mutableStateOf(salary?.foodAllowance?.toString() ?: "0") }
    var other by remember { mutableStateOf(salary?.otherAllowance?.toString() ?: "0") }
    // New employee: the currency most staff are paid in (else Taka).
    var currency by remember {
        mutableStateOf(
            salary?.currency
                ?: snapshot.employees.groupingBy { it.salaryStructure.currency }.eachCount().maxByOrNull { it.value }?.key
                ?: CurrencyCode.BDT
        )
    }
    // Leave balances start empty for a new employee — HR fills them (empty = 0).
    var annual by remember { mutableStateOf(p?.annualLeaveBalance?.toString().orEmpty()) }
    var sick by remember { mutableStateOf(p?.sickLeaveBalance?.toString().orEmpty()) }
    var casual by remember { mutableStateOf(p?.casualLeaveBalance?.toString().orEmpty()) }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDeactivate by remember { mutableStateOf(false) }

    val roles = UserRole.entries.filter { it != UserRole.SUPER_ADMIN || actorRole == UserRole.SUPER_ADMIN || role == UserRole.SUPER_ADMIN }
    val editingSelf = existing?.id == actorId

    fun save() {
        val date = runCatching { LocalDate.parse(joining.trim()) }.getOrNull()
        val basicVal = basic.toDoubleOrNull()
        val allowances = listOf(housing, transport, food, other).map { it.ifBlank { "0" }.toDoubleOrNull() }
        val leaves = listOf(annual, sick, casual).map { it.trim().ifBlank { "0" }.toIntOrNull() }
        val startMin = ManagementRules.parseClock(startText)
        val endMin = ManagementRules.parseClock(endText)
        error = when {
            date == null -> pick(lang, "যোগদানের তারিখ YYYY-MM-DD আকারে লিখুন (যেমন 2026-01-15)।", "Joining date must be YYYY-MM-DD.", "يجب أن يكون تاريخ الالتحاق بصيغة YYYY-MM-DD.")
            basicVal == null -> pick(lang, "সঠিক মূল বেতন লিখুন।", "Enter a valid basic salary.", "أدخل راتبًا أساسيًا صحيحًا.")
            allowances.any { it == null } -> pick(lang, "ভাতাগুলো সংখ্যায় লিখুন।", "Allowances must be numbers.", "يجب أن تكون البدلات أرقامًا.")
            startMin == null || endMin == null -> pick(lang,
                "কাজ শুরু ও শেষের সময় লিখুন, যেমন 09:00 ও 18:00 (২৪ ঘণ্টা হিসেবে)।",
                "Enter work start and end time, e.g. 09:00 and 18:00 (24-hour).",
                "أدخل وقت بدء العمل وانتهائه، مثل 09:00 و 18:00.")
            leaves.any { it == null } -> pick(lang, "ছুটির দিন পূর্ণ সংখ্যায় লিখুন।", "Leave balances must be whole numbers.", "يجب أن تكون أرصدة الإجازات أرقامًا صحيحة.")
            isNew && pin.isBlank() -> pick(lang, "নতুন কর্মীর জন্য লগইন PIN দিন।", "Set a sign-in PIN for the new employee.", "عيّن رقم PIN للموظف الجديد.")
            pin.isNotBlank() -> ManagementRules.validatePin(pin.trim())
            else -> null
        }
        if (error != null) return
        // Hours unchanged -> keep the employee's current shift (it may be a split/flexible one).
        val shiftId = currentShift?.takeIf { it.startMinute == startMin && it.endMinute == endMin }?.id
            ?: viewModel.shiftForHours(startMin!!, endMin!!)
        if (shiftId == null) {
            error = viewModel.uiState.value.bannerMessage
            return
        }
        val profile = EmployeeProfile(
            employeeCode = code,
            fullName = fullName,
            fullNameAr = nameAr,
            fullNameBn = nameBn,
            email = email,
            phone = phone,
            role = role,
            department = department,
            designation = designation,
            branchId = branchId,
            shiftId = shiftId,
            joiningDate = date!!,
            isFieldStaff = fieldStaff,
            salaryStructure = SalaryStructure(
                basicSalary = basicVal!!,
                housingAllowance = allowances[0]!!,
                transportAllowance = allowances[1]!!,
                foodAllowance = allowances[2]!!,
                otherAllowance = allowances[3]!!,
                currency = currency
            ),
            annualLeaveBalance = leaves[0]!!,
            sickLeaveBalance = leaves[1]!!,
            casualLeaveBalance = leaves[2]!!
        )
        if (viewModel.saveEmployee(existing?.id, profile, pin)) onClose()
        else error = viewModel.uiState.value.bannerMessage
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.cancel) }
            Text(
                if (isNew) strings.addEmployee else "${existing!!.fullName} (${existing.employeeCode})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        EditorCard(pick(lang, "পরিচয়", "Identity", "الهوية")) {
            Field(pick(lang, "এমপ্লয়ি কোড * (লগইনে লাগবে)", "Employee code * (used to sign in)", "رمز الموظف *"), code) { code = it.uppercase() }
            if (isNew) Text(
                pick(lang, "ক্রমিক নম্বর অনুযায়ী নিজে থেকে বসানো হয়েছে — চাইলে বদলাতে পারেন।",
                    "Filled in automatically by serial number — you can change it.",
                    "تمت تعبئته تلقائيًا حسب التسلسل — يمكنك تغييره."),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Field(pick(lang, "পুরো নাম (ইংরেজিতে) *", "Full name (English) *", "الاسم الكامل *"), fullName) { fullName = it }
            Field("নাম (বাংলা)", nameBn) { nameBn = it }
            Field("الاسم (العربية)", nameAr) { nameAr = it }
            Field(pick(lang, "ইমেইল", "Email", "البريد"), email, KeyboardOptions(keyboardType = KeyboardType.Email)) { email = it }
            Field(pick(lang, "ফোন নম্বর", "Phone", "الهاتف"), phone, KeyboardOptions(keyboardType = KeyboardType.Phone)) { phone = it }
        }

        EditorCard(pick(lang, "চাকরি", "Job", "الوظيفة")) {
            ChoiceChips(pick(lang, "ভূমিকা (কী করতে পারবেন)", "Role (what they can do)", "الدور"), roles, role, { com.company.attendants.core.i18n.roleLabel(it) }) { if (!editingSelf) role = it }
            if (editingSelf) Text(pick(lang, "নিজের ভূমিকা নিজে বদলানো যায় না।", "You cannot change your own role.", "لا يمكنك تغيير دورك بنفسك."), style = MaterialTheme.typography.labelSmall)
            Field(pick(lang, "বিভাগ", "Department", "القسم"), department) { department = it }
            Field(pick(lang, "পদবি", "Designation", "المسمى"), designation) { designation = it }
            ChoiceChips(pick(lang, "কোন অফিসে (নিজে থেকে বসানো — বদলাতে অন্যটায় চাপুন)", "Office / branch (filled in — tap another to change)", "الفرع (تلقائي — اضغط لتغييره)"), snapshot.branches.map { it.id }, branchId, { id -> snapshot.branches.first { it.id == id }.name }) { branchId = it }
            Text(pick(lang, "কাজের সময় * (নিজে লিখুন, ২৪ ঘণ্টা হিসেবে)", "Work hours * (type them, 24-hour)", "ساعات العمل * (اكتبها بنظام 24 ساعة)"),
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(pick(lang, "শুরু (যেমন 09:00)", "Start (e.g. 09:00)", "البداية (09:00)"), startText, KeyboardOptions(keyboardType = KeyboardType.Number), Modifier.weight(1f)) { startText = it }
                Field(pick(lang, "শেষ (যেমন 18:00)", "End (e.g. 18:00)", "النهاية (18:00)"), endText, KeyboardOptions(keyboardType = KeyboardType.Number), Modifier.weight(1f)) { endText = it }
            }
            val s = ManagementRules.parseClock(startText)
            val e = ManagementRules.parseClock(endText)
            if (s != null && e != null) {
                val len = ManagementRules.shiftLength(s, e)
                Text(
                    com.company.attendants.core.i18n.localDigits(
                        pick(lang, "মোট ${len / 60} ঘণ্টা ${len % 60} মিনিট", "Total ${len / 60} h ${len % 60} min", "المجموع ${len / 60} س ${len % 60} د") +
                            if (e < s) pick(lang, " (রাতের শিফট — পরদিন শেষ)", " (night shift — ends next day)", " (وردية ليلية)") else "",
                        lang
                    ),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (snapshot.shifts.isNotEmpty()) {
                Text(pick(lang, "অথবা আগের কোনো সময় থেকে বসান:", "Or copy hours from an existing shift:", "أو انسخ من وردية موجودة:"), style = MaterialTheme.typography.labelSmall)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    snapshot.shifts.forEach { sh ->
                        androidx.compose.material3.AssistChip(
                            onClick = {
                                startText = ManagementRules.formatClock(sh.startMinute)
                                endText = ManagementRules.formatClock(sh.endMinute)
                            },
                            label = { Text("${sh.name} (${ManagementRules.formatClock(sh.startMinute)}–${ManagementRules.formatClock(sh.endMinute)})") }
                        )
                    }
                }
            }
            Field(pick(lang, "যোগদানের তারিখ (YYYY-MM-DD)", "Joining date (YYYY-MM-DD)", "تاريخ الالتحاق"), joining) { joining = it }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = fieldStaff, onCheckedChange = { fieldStaff = it })
                Spacer(Modifier.size(8.dp))
                Text(pick(lang, "ফিল্ড কর্মী (অফিসের বাইরে থেকেও হাজিরা দিতে পারবেন)", "Field staff (may check in outside the office area)", "موظف ميداني (يمكنه الحضور خارج نطاق المكتب)"), style = MaterialTheme.typography.bodySmall)
            }
        }

        EditorCard(pick(lang, "মাসিক বেতন", "Monthly salary", "الراتب الشهري")) {
            Text(pick(lang, "মুদ্রা (চাপ দিয়ে তালিকা থেকে বাছাই করুন)", "Currency (tap to choose from the list)", "العملة (اضغط للاختيار)"), style = MaterialTheme.typography.labelMedium)
            com.company.attendants.core.designsystem.CurrencyPickerButton(currency, { currency = it })
            Field(pick(lang, "মূল বেতন *", "Basic salary *", "الأساسي *"), basic, num) { basic = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(pick(lang, "বাসা ভাতা", "Housing", "السكن"), housing, num, Modifier.weight(1f)) { housing = it }
                Field(pick(lang, "যাতায়াত", "Transport", "النقل"), transport, num, Modifier.weight(1f)) { transport = it }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(pick(lang, "খাবার", "Food", "الطعام"), food, num, Modifier.weight(1f)) { food = it }
                Field(pick(lang, "অন্যান্য", "Other", "أخرى"), other, num, Modifier.weight(1f)) { other = it }
            }
        }

        EditorCard(pick(lang, "ছুটি বাকি (দিন)", "Leave balance (days)", "رصيد الإجازات")) {
            Text(
                pick(lang, "প্রতিটি ধরনের জন্য কত দিন ছুটি পাবেন লিখুন। খালি রাখলে ০ ধরা হবে, পরে যেকোনো সময় বদলানো যাবে।",
                    "Enter leave days for each type. Empty = 0; you can change them any time.",
                    "أدخل أيام الإجازة لكل نوع. فارغ = 0، ويمكن التعديل لاحقًا."),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(pick(lang, "বার্ষিক", "Annual", "سنوية"), annual, num, Modifier.weight(1f)) { annual = it }
                Field(pick(lang, "অসুস্থতা", "Sick", "مرضية"), sick, num, Modifier.weight(1f)) { sick = it }
                Field(pick(lang, "নৈমিত্তিক", "Casual", "عارضة"), casual, num, Modifier.weight(1f)) { casual = it }
            }
        }

        EditorCard(if (isNew) pick(lang, "লগইন PIN *", "Sign-in PIN *", "رقم PIN *") else pick(lang, "PIN বদলান", "Change PIN", "تغيير PIN")) {
            OutlinedTextField(
                value = pin,
                onValueChange = { v -> pin = v.filter { it.isDigit() }.take(ManagementRules.MAX_PIN) },
                label = { Text(if (isNew) "${ManagementRules.MIN_PIN}-${ManagementRules.MAX_PIN} digit PIN" else pick(lang, "আগের PIN রাখতে খালি রাখুন", "Leave blank to keep current PIN", "اتركه فارغًا للإبقاء على رقم PIN الحالي")) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = digits,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (!isNew) {
            EditorCard(com.company.attendants.core.i18n.tr("মুখের ছবি (ফেস ভেরিফিকেশন)", "Face photo (face verification)", "صورة الوجه")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    com.company.attendants.core.designsystem.PhotoBox(existing!!.facePhotoId, 96.dp, viewModel::loadPhoto)
                    Spacer(Modifier.size(12.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            if (existing.facePhotoId == null) com.company.attendants.core.i18n.tr(
                                "এখনো ছবি নেই। ছবি না দিলে এই কর্মী মুখ দেখিয়ে হাজিরা দিতে পারবেন না।",
                                "No photo yet. Without it, this employee cannot check in with their face.",
                                "لا توجد صورة بعد. بدونها لا يمكن للموظف تسجيل الحضور بالوجه.")
                            else com.company.attendants.core.i18n.tr(
                                "প্রতিদিন ক্যামেরার সামনের মুখ এই ছবির সাথে মেলানো হয়। না মিললে হাজিরা হবে না।",
                                "Every check-in face is matched with this photo. No match = no attendance.",
                                "يُطابق وجه كل حضور مع هذه الصورة. لا تطابق = لا حضور."),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (existing.facePhotoId == null) com.company.attendants.core.designsystem.BrandColors.DangerRed
                                else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.Button(onClick = { viewModel.startFaceEnroll(existing!!.id) }, modifier = Modifier.weight(1f)) {
                        Icon(androidx.compose.material.icons.Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(com.company.attendants.core.i18n.tr("ছবি তুলুন", "Take photo", "التقاط صورة"))
                    }
                    if (viewModel.supportsFacePhotoPick) {
                        OutlinedButton(onClick = { viewModel.enrollFaceFromGallery(existing!!.id) }, modifier = Modifier.weight(1f)) {
                            Icon(androidx.compose.material.icons.Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(com.company.attendants.core.i18n.tr("গ্যালারি থেকে", "From gallery", "من المعرض"))
                        }
                    }
                }
                if (existing!!.facePhotoId != null) {
                    androidx.compose.material3.TextButton(onClick = { viewModel.resetFace(existing.id) }) {
                        Text(com.company.attendants.core.i18n.tr("ছবি মুছে ফেলুন", "Remove photo", "حذف الصورة"),
                            color = com.company.attendants.core.designsystem.BrandColors.DangerRed)
                    }
                }
            }

            EditorCard(pick(lang, "অ্যাকাউন্ট", "Account", "الحساب")) {
                Text(
                    if (existing!!.boundDeviceId == null) pick(lang, "এখনো কোনো ফোনে লগইন করেননি", "Not signed in on any phone yet", "لم يسجّل الدخول من أي هاتف بعد") else pick(lang, "একটি ফোনে লক আছে", "Locked to a phone", "مرتبط بهاتف"),
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedButton(onClick = { viewModel.resetEmployeeDevice(existing.id) }, enabled = existing.boundDeviceId != null) {
                    Icon(Icons.Rounded.LockReset, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text(strings.resetDevice)
                }
                if (!editingSelf) {
                    if (existing.active) {
                        OutlinedButton(onClick = { confirmDeactivate = true }) {
                            Text(pick(lang, "অ্যাকাউন্ট নিষ্ক্রিয় করুন", "Deactivate account", "تعطيل الحساب"), color = BrandColors.DangerRed)
                        }
                    } else {
                        OutlinedButton(onClick = { viewModel.setEmployeeActive(existing.id, true) }) {
                            Text(pick(lang, "অ্যাকাউন্ট আবার চালু করুন", "Reactivate account", "إعادة التفعيل"))
                        }
                    }
                }
            }
        }

        EditorActions(strings, error, onCancel = onClose, onSave = ::save)
        Spacer(Modifier.size(24.dp))
    }

    if (confirmDeactivate && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDeactivate = false },
            title = { Text("${existing.fullName} — " + pick(lang, "নিষ্ক্রিয় করবেন?", "deactivate?", "تعطيل؟")) },
            text = { Text(pick(lang, "তিনি আর লগইন করতে পারবেন না। হাজিরা ও বেতনের ইতিহাস থেকে যাবে, পরে আবার চালু করা যাবে।", "They will no longer be able to sign in. Attendance and payroll history is kept, and you can reactivate later.", "لن يتمكن من تسجيل الدخول. يبقى سجل الحضور والرواتب، ويمكنك إعادة تفعيله لاحقًا.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeactivate = false
                    viewModel.setEmployeeActive(existing.id, false)
                    onClose()
                }) { Text(pick(lang, "নিষ্ক্রিয় করুন", "Deactivate", "تعطيل"), color = BrandColors.DangerRed) }
            },
            dismissButton = { TextButton(onClick = { confirmDeactivate = false }) { Text(strings.cancel) } }
        )
    }
}

@Composable
internal fun EditorCard(title: String, content: @Composable () -> Unit) {
    Card(shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
internal fun Field(
    label: String,
    value: String,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = keyboard,
        modifier = modifier
    )
}
