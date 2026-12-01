package com.company.attendants.feature.admin

import com.company.attendants.core.i18n.pick
import com.company.attendants.core.i18n.LocalAppLanguage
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.company.attendants.core.designsystem.BrandColors
import com.company.attendants.core.designsystem.SectionHeader
import com.company.attendants.core.designsystem.StatusPill
import com.company.attendants.core.i18n.AppStrings
import com.company.attendants.data.repository.AttendanceStateSnapshot
import com.company.attendants.domain.model.AppLanguage
import com.company.attendants.domain.model.Branch
import com.company.attendants.domain.model.Employee
import com.company.attendants.domain.model.Shift
import com.company.attendants.domain.model.UserRole
import com.company.attendants.presentation.AttendanceAppViewModel
import com.company.attendants.presentation.TeamLaunch
import com.company.attendants.sync.ManagementRules

/** Sub-screen shown inside the Team tab. */
private sealed interface TeamScreen {
    data object List : TeamScreen
    data class EditEmployee(val employeeId: String?) : TeamScreen // null = new
    data class EditShift(val shiftId: String?) : TeamScreen // null = new
    data class EditBranch(val branchId: String?) : TeamScreen // null = new
    data object ImportCsv : TeamScreen
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdminTeamTab(
    snapshot: AttendanceStateSnapshot,
    strings: AppStrings,
    language: AppLanguage,
    viewModel: AttendanceAppViewModel
) {
    val lang = LocalAppLanguage.current
    var screen by remember { mutableStateOf<TeamScreen>(TeamScreen.List) }
    // Dashboard shortcuts ("Add employee", "Import", ...) open the right sub-screen directly.
    LaunchedEffect(Unit) {
        when (viewModel.consumeTeamLaunch()) {
            TeamLaunch.ADD_EMPLOYEE -> screen = TeamScreen.EditEmployee(null)
            TeamLaunch.IMPORT_CSV -> screen = TeamScreen.ImportCsv
            TeamLaunch.ADD_BRANCH -> screen = TeamScreen.EditBranch(null)
            TeamLaunch.ADD_SHIFT -> screen = TeamScreen.EditShift(null)
            null -> Unit
        }
    }
    val actor = viewModel.currentEmployee()
    val canManage = actor != null && ManagementRules.canManagePeople(actor.role)

    when (val s = screen) {
        is TeamScreen.EditEmployee -> {
            EmployeeEditor(
                existing = s.employeeId?.let { id -> snapshot.employees.firstOrNull { it.id == id } },
                snapshot = snapshot,
                strings = strings,
                actorRole = actor?.role ?: UserRole.EMPLOYEE,
                actorId = actor?.id.orEmpty(),
                viewModel = viewModel,
                onClose = { screen = TeamScreen.List }
            )
            return
        }
        is TeamScreen.EditShift -> {
            ShiftEditor(
                existing = s.shiftId?.let { id -> snapshot.shifts.firstOrNull { it.id == id } },
                strings = strings,
                viewModel = viewModel,
                onClose = { screen = TeamScreen.List }
            )
            return
        }
        is TeamScreen.EditBranch -> {
            BranchEditor(
                existing = s.branchId?.let { id -> snapshot.branches.firstOrNull { it.id == id } },
                strings = strings,
                viewModel = viewModel,
                onClose = { screen = TeamScreen.List }
            )
            return
        }
        TeamScreen.ImportCsv -> {
            EmployeeImportScreen(strings = strings, viewModel = viewModel, onClose = { screen = TeamScreen.List })
            return
        }
        TeamScreen.List -> Unit
    }

    var search by remember { mutableStateOf("") }
    var showInactive by remember { mutableStateOf(false) }
    var companyName by remember(snapshot.companyName) { mutableStateOf(snapshot.companyName) }
    var shiftToDelete by remember { mutableStateOf<Shift?>(null) }
    var branchToDelete by remember { mutableStateOf<Branch?>(null) }

    val query = search.trim().lowercase()
    val employees = snapshot.employees
        .filter { showInactive || it.active }
        .filter {
            query.isEmpty() || it.fullName.lowercase().contains(query) || it.employeeCode.lowercase().contains(query) ||
                it.department.lowercase().contains(query) || it.phone.contains(query)
        }
        .sortedWith(compareBy({ !it.active }, { it.employeeCode }))

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!canManage) {
            item {
                Text(
                    pick(lang, "শুধু দেখতে পারবেন — কর্মী ও শিফট যোগ/এডিট করতে পারেন মালিক বা এইচআর।", "View only — Owner or HR can add and edit employees and shifts.", "للعرض فقط — المالك أو الموارد البشرية فقط يضيفون ويعدّلون الموظفين والورديات."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Company profile
        if (actor?.role == UserRole.SUPER_ADMIN) {
            item {
                SectionHeader(title = strings.companyProfile)
                Card(shape = RoundedCornerShape(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = companyName,
                            onValueChange = { companyName = it },
                            label = { Text(pick(lang, "কোম্পানির নাম", "Company name", "اسم الشركة")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { viewModel.updateCompanyName(companyName) },
                            enabled = companyName.isNotBlank() && companyName.trim() != snapshot.companyName
                        ) { Text(strings.save) }
                    }
                }
            }
        }

        // Branches (office locations + geofence)
        item {
            SectionHeader(
                title = "${strings.teamBranches} (${snapshot.branches.size})",
                trailing = if (!canManage) null else {
                    {
                        Button(onClick = { screen = TeamScreen.EditBranch(null) }) {
                            Icon(Icons.Rounded.AddLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(strings.addBranch)
                        }
                    }
                }
            )
        }
        items(snapshot.branches, key = { "br-" + it.id }) { br ->
            val users = snapshot.employees.count { it.branchId == br.id }
            val unset = br.latitude == 0.0 && br.longitude == 0.0
            OutlinedCard(
                onClick = { if (canManage) screen = TeamScreen.EditBranch(br.id) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(br.name, fontWeight = FontWeight.Bold)
                        Text(
                            "${br.city.ifBlank { "—" }} • " + pick(lang, "সীমা ", "radius ", "نطاق ") + com.company.attendants.core.i18n.localDigits("${br.geofenceRadiusMeters.toInt()}", lang) + pick(lang, " মি. • ", "m • ", "م • ") + com.company.attendants.core.i18n.localDigits("$users", lang) + pick(lang, " জন কর্মী", " employee(s)", " موظف"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (unset) {
                            Text(pick(lang, "লোকেশন সেট হয়নি — সেট না করা পর্যন্ত কেউ হাজিরা দিতে পারবে না।", "Location not set — nobody can check in until it's set.", "الموقع غير محدد."), style = MaterialTheme.typography.labelSmall, color = BrandColors.DangerRed)
                        }
                    }
                    if (canManage) {
                        IconButton(onClick = { branchToDelete = br }, enabled = users == 0 && snapshot.branches.size > 1) {
                            Icon(Icons.Rounded.Delete, contentDescription = pick(lang, "ব্রাঞ্চ মুছুন", "Delete branch", "حذف الفرع"))
                        }
                    }
                }
            }
        }

        // Employees
        item {
            Spacer(Modifier.size(8.dp))
            SectionHeader(
                title = "${strings.teamEmployees} (${snapshot.employees.count { it.active }})",
                trailing = if (!canManage) null else {
                    {
                        Button(onClick = { screen = TeamScreen.EditEmployee(null) }) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(strings.addEmployee)
                        }
                    }
                }
            )
        }
        if (canManage) {
            item {
                OutlinedButton(onClick = { screen = TeamScreen.ImportCsv }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(pick(lang, "অনেক কর্মী একসাথে যোগ (Excel / CSV)", "Add many employees (Excel / CSV)", "إضافة موظفين (Excel)"))
                }
            }
        }
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text(pick(lang, "নাম, কোড, বিভাগ বা ফোন দিয়ে খুঁজুন", "Search name, code, department, phone", "ابحث")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = showInactive, onCheckedChange = { showInactive = it })
                Spacer(Modifier.size(8.dp))
                Text(pick(lang, "নিষ্ক্রিয় কর্মীও দেখান", "Show inactive", "إظهار غير النشطين") + " (${snapshot.employees.count { !it.active }})", style = MaterialTheme.typography.bodySmall)
            }
        }
        items(employees, key = { it.id }) { emp ->
            EmployeeRow(
                emp = emp,
                language = language,
                strings = strings,
                branchName = snapshot.branches.firstOrNull { it.id == emp.branchId }?.name ?: "—",
                shiftName = snapshot.shifts.firstOrNull { it.id == emp.shiftId }?.name ?: "—",
                onClick = if (canManage) ({ screen = TeamScreen.EditEmployee(emp.id) }) else null
            )
        }
        if (employees.isEmpty()) {
            item { Text(pick(lang, "কাউকে পাওয়া যায়নি।", "No employees match.", "لا نتائج."), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }

        // Shifts
        item {
            Spacer(Modifier.size(8.dp))
            SectionHeader(
                title = "${strings.teamShifts} (${snapshot.shifts.size})",
                trailing = if (!canManage) null else {
                    {
                        Button(onClick = { screen = TeamScreen.EditShift(null) }) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(strings.addShift)
                        }
                    }
                }
            )
        }
        items(snapshot.shifts, key = { it.id }) { shift ->
            val users = snapshot.employees.count { it.shiftId == shift.id }
            OutlinedCard(
                onClick = { if (canManage) screen = TeamScreen.EditShift(shift.id) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(shift.name, fontWeight = FontWeight.Bold)
                        Text(
                            com.company.attendants.core.i18n.shiftTypeLabel(shift.type) + " • ${ManagementRules.formatClock(shift.startMinute)}–${ManagementRules.formatClock(shift.endMinute)}" +
                                (if (shift.splitSecondStartMinute != null && shift.splitSecondEndMinute != null)
                                    " & ${ManagementRules.formatClock(shift.splitSecondStartMinute!!)}–${ManagementRules.formatClock(shift.splitSecondEndMinute!!)}" else "") +
                                " • " + pick(lang, "ছাড় ", "grace ", "سماح ") + com.company.attendants.core.i18n.localDigits("${shift.gracePeriodMinutes}", lang) + pick(lang, " মি.", "m", "د"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            pick(lang, "ছুটি: ", "Off: ", "عطلة: ") + shift.weeklyOffDays.sortedBy { it.ordinal }.map { com.company.attendants.core.i18n.weekdayLabel(it) }.joinToString() + " • " + com.company.attendants.core.i18n.localDigits("$users", lang) + pick(lang, " জন কর্মী", " employee(s)", " موظف"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (canManage) {
                        IconButton(onClick = { shiftToDelete = shift }, enabled = users == 0) {
                            Icon(Icons.Rounded.Delete, contentDescription = pick(lang, "শিফট মুছুন", "Delete shift", "حذف الوردية"))
                        }
                    }
                }
            }
        }
    }

    branchToDelete?.let { br ->
        AlertDialog(
            onDismissRequest = { branchToDelete = null },
            title = { Text(pick(lang, "ব্রাঞ্চটি মুছবেন?", "Delete branch?", "حذف الفرع؟")) },
            text = { Text("\"${br.name}\" " + pick(lang, "মুছে যাবে। এটা ফেরানো যাবে না।", "will be removed. This cannot be undone.", "سيُحذف نهائيًا.")) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteBranch(br.id)
                    branchToDelete = null
                }) { Text(pick(lang, "মুছুন", "Delete", "حذف"), color = BrandColors.DangerRed) }
            },
            dismissButton = { TextButton(onClick = { branchToDelete = null }) { Text(strings.cancel) } }
        )
    }

    shiftToDelete?.let { sh ->
        AlertDialog(
            onDismissRequest = { shiftToDelete = null },
            title = { Text(pick(lang, "শিফটটি মুছবেন?", "Delete shift?", "حذف الوردية؟")) },
            text = { Text("\"${sh.name}\" " + pick(lang, "মুছে যাবে। এটা ফেরানো যাবে না।", "will be removed. This cannot be undone.", "سيُحذف نهائيًا.")) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteShift(sh.id)
                    shiftToDelete = null
                }) { Text(pick(lang, "মুছুন", "Delete", "حذف"), color = BrandColors.DangerRed) }
            },
            dismissButton = { TextButton(onClick = { shiftToDelete = null }) { Text(strings.cancel) } }
        )
    }
}

@Composable
private fun EmployeeRow(
    emp: Employee,
    language: AppLanguage,
    strings: AppStrings,
    branchName: String,
    shiftName: String,
    onClick: (() -> Unit)?
) {
    val lang = LocalAppLanguage.current
    val content: @Composable () -> Unit = {
        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(emp.localizedName(language), fontWeight = FontWeight.Bold)
                Text(
                    "${emp.employeeCode} • ${emp.designation.ifBlank { "—" }} • ${emp.department.ifBlank { "—" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "$branchName • $shiftName",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusPill(
                    text = com.company.attendants.core.i18n.roleLabel(emp.role),
                    color = if (emp.role.hasAdminAccess) BrandColors.EmeraldPrimary else BrandColors.InfoBlue
                )
                if (!emp.active) StatusPill(text = strings.inactive, color = BrandColors.DangerRed)
            }
        }
    }
    if (onClick != null) {
        OutlinedCard(onClick = onClick, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) { content() }
    } else {
        OutlinedCard(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) { content() }
    }
}

/** Chip group for picking one value. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> ChoiceChips(
    label: String,
    options: List<T>,
    selected: T?,
    optionLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { option ->
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    label = { Text(optionLabel(option)) }
                )
            }
        }
    }
}

/** Shared bottom bar for the editors. */
@Composable
internal fun EditorActions(strings: AppStrings, error: String?, onCancel: () -> Unit, onSave: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        error?.let { Text(it, color = BrandColors.DangerRed, style = MaterialTheme.typography.bodySmall) }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text(strings.cancel) }
            Button(onClick = onSave, modifier = Modifier.weight(1f)) { Text(strings.save, fontWeight = FontWeight.Bold) }
        }
    }
}
