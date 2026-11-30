package com.company.attendants.sync

import com.company.attendants.data.repository.AttendanceStateSnapshot
import com.company.attendants.domain.model.CurrencyCode
import com.company.attendants.domain.model.Employee
import com.company.attendants.domain.model.SalaryStructure
import com.company.attendants.domain.model.UserRole
import kotlinx.datetime.LocalDate

/** One data row of an import file after checking. [profile] is null when the row could not be read. */
data class CsvImportRow(
    val line: Int,
    val employeeCode: String,
    val fullName: String,
    val profile: EmployeeProfile?,
    val pin: String,
    val error: String?
) {
    val isReady: Boolean get() = error == null && profile != null
}

data class CsvImportPreview(
    val rows: List<CsvImportRow>,
    /** File-level problem (missing columns, empty file, too many rows). When set, nothing can be imported. */
    val fileError: String? = null
) {
    val readyRows: List<CsvImportRow> get() = if (fileError != null) emptyList() else rows.filter { it.isReady }
    val errorCount: Int get() = rows.count { !it.isReady }
}

/**
 * Bulk employee import from CSV (e.g. "Save as CSV UTF-8" from Excel / Google Sheets).
 * Every row is checked with exactly the same rules as adding one employee by hand
 * ([CommandReducer] + [ManagementRules]), including duplicates inside the file.
 */
object EmployeeCsv {
    const val MAX_ROWS = 1000

    val COLUMNS = listOf(
        "employee_code", "full_name", "full_name_bn", "full_name_ar", "email", "phone",
        "role", "department", "designation", "branch", "shift", "joining_date", "field_staff",
        "basic_salary", "housing", "transport", "food", "other", "currency",
        "annual_leave", "sick_leave", "casual_leave", "pin"
    )
    val REQUIRED = listOf("employee_code", "full_name", "branch", "shift", "basic_salary", "pin")

    private val ALIASES = mapOf(
        "code" to "employee_code", "emp_code" to "employee_code", "employee_id" to "employee_code",
        "name" to "full_name", "name_en" to "full_name", "name_bn" to "full_name_bn", "name_ar" to "full_name_ar",
        "mobile" to "phone", "salary" to "basic_salary", "basic" to "basic_salary", "join_date" to "joining_date",
        "joining" to "joining_date", "branch_name" to "branch", "shift_name" to "shift"
    )

    /** A ready-to-fill template with one example row using this company's first branch and shift. */
    fun template(snapshot: AttendanceStateSnapshot): String {
        val branch = snapshot.branches.firstOrNull()?.name ?: "Head Office"
        val shift = snapshot.shifts.firstOrNull()?.name ?: "General"
        val currency = defaultCurrency(snapshot).code
        val example = listOf(
            "EMP001", "Example Person", "উদাহরণ নাম", "", "example@company.com", "+8801700000000",
            "EMPLOYEE", "Sales", "Sales Officer", branch, shift, snapshot.today.toString(), "no",
            "25000", "5000", "2000", "0", "0", currency, "21", "14", "7", "4821"
        )
        return "﻿" + COLUMNS.joinToString(",") + "\r\n" + example.joinToString(",") { quote(it) } + "\r\n"
    }

    /** Parses and fully validates [text] as [actor] would import it, without changing any data. */
    fun preview(text: String, snapshot: AttendanceStateSnapshot, actor: Employee): CsvImportPreview {
        val table = parse(text)
        if (table.isEmpty()) return CsvImportPreview(emptyList(), "The file is empty.")
        val header = table.first().map { normalizeHeader(it) }
        val missing = REQUIRED.filter { it !in header }
        if (missing.isNotEmpty()) {
            return CsvImportPreview(emptyList(), "Missing column(s): ${missing.joinToString()}. Download the template to see the format.")
        }
        val dataRows = table.drop(1).withIndex().filter { (_, cells) -> cells.any { it.isNotBlank() } }
        if (dataRows.isEmpty()) return CsvImportPreview(emptyList(), "No employee rows found under the header.")
        if (dataRows.size > MAX_ROWS) return CsvImportPreview(emptyList(), "Too many rows (${dataRows.size}). Import at most $MAX_ROWS at a time.")

        val col = header.withIndex().associate { (i, h) -> h to i }
        val currency = defaultCurrency(snapshot)
        var working = snapshot
        val rows = dataRows.map { (idx, cells) ->
            val line = idx + 2 // 1-based, after header
            fun v(name: String) = col[name]?.let { cells.getOrNull(it) }?.trim().orEmpty()
            val code = v("employee_code").uppercase()
            val name = v("full_name")
            val pin = v("pin")
            val (profile, readError) = readProfile(::v, working, currency)
            val error = readError
                ?: ManagementRules.validatePin(pin)
                ?: run {
                    val cmd = AttendanceCommand.CreateEmployee(profile!!, pin)
                    CommandReducer.authorize(working, actor, cmd)
                        ?: run {
                            val out = CommandReducer.apply(
                                working,
                                CommandEnvelope("csv-preview-$line", actor.id, snapshot.today, "", cmd)
                            )
                            if (out.ok) {
                                working = out.snapshot
                                null
                            } else out.message
                        }
                }
            CsvImportRow(line, code, name, if (readError == null) profile else null, pin, error)
        }
        return CsvImportPreview(rows)
    }

    private fun readProfile(
        v: (String) -> String,
        snapshot: AttendanceStateSnapshot,
        defaultCurrency: CurrencyCode
    ): Pair<EmployeeProfile?, String?> {
        val branchText = v("branch")
        val branch = snapshot.branches.firstOrNull { it.id.equals(branchText, true) || it.name.equals(branchText, true) }
            ?: return null to "Unknown branch \"$branchText\". Use a branch name from the Team tab."
        val shiftText = v("shift")
        val shift = snapshot.shifts.firstOrNull { it.id.equals(shiftText, true) || it.name.equals(shiftText, true) }
            ?: return null to "Unknown shift \"$shiftText\". Use a shift name from the Team tab."
        val role = parseRole(v("role")) ?: return null to "Unknown role \"${v("role")}\" (EMPLOYEE, MANAGER, HR_ADMIN, SUPER_ADMIN)."
        val joining = v("joining_date").let { if (it.isBlank()) snapshot.today else parseDate(it) }
            ?: return null to "Joining date \"${v("joining_date")}\" must be YYYY-MM-DD or DD/MM/YYYY."
        fun money(name: String, required: Boolean = false): Double? {
            val raw = v(name).replace(",", "").replace(" ", "")
            if (raw.isEmpty()) return if (required) null else 0.0
            return raw.toDoubleOrNull()
        }
        val basic = money("basic_salary", required = true) ?: return null to "basic_salary must be a number."
        val allowances = listOf("housing", "transport", "food", "other").map { it to money(it) }
        allowances.firstOrNull { it.second == null }?.let { return null to "${it.first} must be a number." }
        fun days(name: String, default: Int): Int? = v(name).let { if (it.isEmpty()) default else it.toIntOrNull() }
        val annual = days("annual_leave", 21) ?: return null to "annual_leave must be a whole number."
        val sick = days("sick_leave", 14) ?: return null to "sick_leave must be a whole number."
        val casual = days("casual_leave", 7) ?: return null to "casual_leave must be a whole number."
        val currency = v("currency").let { c ->
            if (c.isEmpty()) defaultCurrency else CurrencyCode.entries.firstOrNull { it.code.equals(c, true) }
        } ?: return null to "Unknown currency \"${v("currency")}\"."
        val fieldStaff = v("field_staff").lowercase() in setOf("yes", "y", "true", "1", "হ্যাঁ")
        return EmployeeProfile(
            employeeCode = v("employee_code").uppercase(),
            fullName = v("full_name"),
            fullNameBn = v("full_name_bn"),
            fullNameAr = v("full_name_ar"),
            email = v("email"),
            phone = v("phone"),
            role = role,
            department = v("department"),
            designation = v("designation"),
            branchId = branch.id,
            shiftId = shift.id,
            joiningDate = joining,
            isFieldStaff = fieldStaff,
            salaryStructure = SalaryStructure(
                basicSalary = basic,
                housingAllowance = allowances[0].second!!,
                transportAllowance = allowances[1].second!!,
                foodAllowance = allowances[2].second!!,
                otherAllowance = allowances[3].second!!,
                currency = currency
            ),
            annualLeaveBalance = annual,
            sickLeaveBalance = sick,
            casualLeaveBalance = casual
        ) to null
    }

    private fun defaultCurrency(snapshot: AttendanceStateSnapshot): CurrencyCode =
        snapshot.employees.groupingBy { it.salaryStructure.currency }.eachCount().maxByOrNull { it.value }?.key
            ?: CurrencyCode.SAR

    private fun parseRole(text: String): UserRole? {
        if (text.isBlank()) return UserRole.EMPLOYEE
        val key = text.trim().uppercase().replace(' ', '_').replace('-', '_')
        return when (key) {
            "HR", "HR_MANAGER" -> UserRole.HR_ADMIN
            "ADMIN", "SUPERADMIN" -> UserRole.SUPER_ADMIN
            "STAFF", "WORKER" -> UserRole.EMPLOYEE
            else -> UserRole.entries.firstOrNull { it.name == key }
        }
    }

    private fun parseDate(text: String): LocalDate? {
        runCatching { return LocalDate.parse(text.trim()) }
        val p = text.trim().split('/', '-', '.')
        if (p.size != 3) return null
        val (d, m, y) = Triple(p[0].toIntOrNull(), p[1].toIntOrNull(), p[2].toIntOrNull())
        if (d == null || m == null || y == null || y < 1900) return null
        return runCatching { LocalDate(y, m, d) }.getOrNull()
    }

    private fun normalizeHeader(h: String): String {
        val key = h.trim().trimStart('﻿').lowercase().replace(' ', '_').replace('-', '_')
        return ALIASES[key] ?: key
    }

    private fun quote(s: String) = if (s.any { it == ',' || it == '"' || it == '\n' || it == ';' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    /** RFC-4180 style parser; auto-detects comma / semicolon / tab from the header line. */
    fun parse(text: String): List<List<String>> {
        val src = text.trimStart('﻿')
        if (src.isBlank()) return emptyList()
        val firstLine = src.substringBefore('\n')
        val delimiter = listOf(',', ';', '\t').maxByOrNull { d -> firstLine.count { it == d } } ?: ','
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < src.length) {
            val c = src[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < src.length && src[i + 1] == '"') { cell.append('"'); i++ } else inQuotes = false
                } else cell.append(c)
            } else when (c) {
                '"' -> inQuotes = true
                delimiter -> { row.add(cell.toString()); cell.clear() }
                '\r' -> Unit
                '\n' -> { row.add(cell.toString()); cell.clear(); rows.add(row); row = mutableListOf() }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row.add(cell.toString()); rows.add(row) }
        return rows
    }
}
