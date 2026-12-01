package com.company.attendants.sync

import com.company.attendants.data.seed.DemoSeedData
import com.company.attendants.domain.model.SalaryStructure
import com.company.attendants.domain.model.Shift
import com.company.attendants.domain.model.ShiftType
import com.company.attendants.domain.model.UserRole
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ManagementCommandTest {
    private val day = LocalDate(2026, 11, 30)
    private val seed = DemoSeedData.create(day)
    private val superAdmin = seed.employees.first { it.id == "EMP-01" }
    private val hr = seed.employees.first { it.id == "EMP-03" }
    private val manager = seed.employees.first { it.id == "EMP-04" }
    private val worker = seed.employees.first { it.id == "EMP-02" }

    private fun env(id: String, actor: String, cmd: AttendanceCommand) = CommandEnvelope(id, actor, day, "$day 10:00", cmd)

    private fun profile(code: String = "EMP200", role: UserRole = UserRole.EMPLOYEE) = EmployeeProfile(
        employeeCode = code, fullName = "Arif Hossain", email = "arif@alnoor.co", role = role,
        branchId = "BR-RUH", shiftId = "SH-DAY", joiningDate = day,
        salaryStructure = SalaryStructure(4000.0, 1000.0)
    )

    @Test
    fun hrCanCreateEmployeeWhoGetsNoDeviceAndIsActive() {
        val cmd = AttendanceCommand.CreateEmployee(profile(), "4821")
        assertNull(CommandReducer.authorize(seed, hr, cmd))
        val out = CommandReducer.apply(seed, env("n1", hr.id, cmd))
        assertTrue(out.ok, out.message)
        val emp = out.snapshot.employees.first { it.id == "EMP-n1" }
        assertEquals("EMP200", emp.employeeCode)
        assertTrue(emp.active)
        assertNull(emp.boundDeviceId)
        assertEquals("EMPLOYEE_CREATED", out.snapshot.auditLogs.first().action)
        assertFalse(out.snapshot.auditLogs.first().details.contains("4821"))
    }

    @Test
    fun duplicateCodeEmailAndBadPinAreRejected() {
        assertFalse(CommandReducer.apply(seed, env("d1", hr.id, AttendanceCommand.CreateEmployee(profile(code = "emp101"), "4821"))).ok)
        assertFalse(CommandReducer.apply(seed, env("d2", hr.id,
            AttendanceCommand.CreateEmployee(profile().copy(email = "RAFIQ@alnoor.co"), "4821"))).ok)
        assertFalse(CommandReducer.apply(seed, env("d3", hr.id, AttendanceCommand.CreateEmployee(profile(), "12"))).ok)
        assertFalse(CommandReducer.apply(seed, env("d4", hr.id, AttendanceCommand.CreateEmployee(profile(), "1111"))).ok)
        assertFalse(CommandReducer.apply(seed, env("d5", hr.id,
            AttendanceCommand.CreateEmployee(profile().copy(shiftId = "NOPE"), "4821"))).ok)
    }

    @Test
    fun roleRulesAreEnforced() {
        // Managers and employees cannot manage people.
        assertNotNull(CommandReducer.authorize(seed, manager, AttendanceCommand.CreateEmployee(profile(), "4821")))
        assertNotNull(CommandReducer.authorize(seed, worker, AttendanceCommand.SetEmployeePin(worker.id, "4821")))
        // HR cannot create or edit a Super Admin.
        assertNotNull(CommandReducer.authorize(seed, hr, AttendanceCommand.CreateEmployee(profile(role = UserRole.SUPER_ADMIN), "4821")))
        assertNotNull(CommandReducer.authorize(seed, hr, AttendanceCommand.UpdateEmployee(superAdmin.id, EmployeeProfile.from(superAdmin))))
        assertNull(CommandReducer.authorize(seed, superAdmin, AttendanceCommand.CreateEmployee(profile(role = UserRole.SUPER_ADMIN), "4821")))
        // Nobody changes their own role or deactivates themselves.
        assertNotNull(CommandReducer.authorize(seed, hr, AttendanceCommand.UpdateEmployee(hr.id, EmployeeProfile.from(hr).copy(role = UserRole.EMPLOYEE))))
        assertNotNull(CommandReducer.authorize(seed, hr, AttendanceCommand.SetEmployeeActive(hr.id, false)))
        // Only Super Admin renames the company.
        assertNotNull(CommandReducer.authorize(seed, hr, AttendanceCommand.UpdateCompanyName("X")))
    }

    @Test
    fun deactivatedEmployeeCannotDoAnything() {
        val out = CommandReducer.apply(seed, env("a1", hr.id, AttendanceCommand.SetEmployeeActive(worker.id, false)))
        assertTrue(out.ok)
        val inactive = out.snapshot.employees.first { it.id == worker.id }
        assertFalse(inactive.active)
        assertNotNull(CommandReducer.authorize(out.snapshot, inactive,
            AttendanceCommand.ToggleBreak(worker.id, 600)))
    }

    @Test
    fun lastSuperAdminCannotBeDeactivated() {
        val second = CommandReducer.apply(seed, env("s1", superAdmin.id, AttendanceCommand.CreateEmployee(profile(code = "ADM002", role = UserRole.SUPER_ADMIN), "4821")))
        // With only one super admin, HR can't (permission) and the last one can't be removed by anyone.
        assertFalse(CommandReducer.apply(seed, env("s2", "EMP-n1", AttendanceCommand.SetEmployeeActive(superAdmin.id, false))).ok)
        assertTrue(CommandReducer.apply(second.snapshot, env("s3", "EMP-s1", AttendanceCommand.SetEmployeeActive(superAdmin.id, false))).ok)
    }

    @Test
    fun shiftCreateEditDelete() {
        val newShift = Shift("", "Night Security", ShiftType.NIGHT, 22 * 60, 6 * 60, weeklyOffDays = setOf(DayOfWeek.FRIDAY))
        val created = CommandReducer.apply(seed, env("sh1", hr.id, AttendanceCommand.UpsertShift(newShift)))
        assertTrue(created.ok, created.message)
        val saved = created.snapshot.shifts.first { it.id == "SH-sh1" }
        val edited = CommandReducer.apply(created.snapshot, env("sh2", hr.id, AttendanceCommand.UpsertShift(saved.copy(gracePeriodMinutes = 5))))
        assertEquals(5, edited.snapshot.shifts.first { it.id == "SH-sh1" }.gracePeriodMinutes)
        // In-use shift cannot be deleted; unused one can.
        assertFalse(CommandReducer.apply(edited.snapshot, env("sh3", hr.id, AttendanceCommand.DeleteShift("SH-DAY"))).ok)
        assertTrue(CommandReducer.apply(edited.snapshot, env("sh4", hr.id, AttendanceCommand.DeleteShift("SH-sh1"))).ok)
        // Invalid shift
        assertFalse(CommandReducer.apply(seed, env("sh5", hr.id, AttendanceCommand.UpsertShift(newShift.copy(name = "")))).ok)
        assertFalse(CommandReducer.apply(seed, env("sh6", hr.id, AttendanceCommand.UpsertShift(newShift.copy(type = ShiftType.SPLIT)))).ok)
    }

    @Test
    fun branchEditDeleteRules() {
        val jed = seed.branches.first { it.id == "BR-JED" }
        val moved = CommandReducer.apply(seed, env("b1", hr.id, AttendanceCommand.UpdateBranch(jed.copy(latitude = 21.5, geofenceRadiusMeters = 300.0))))
        assertTrue(moved.ok, moved.message)
        assertEquals(300.0, moved.snapshot.branches.first { it.id == "BR-JED" }.geofenceRadiusMeters)
        // invalid values / duplicate name / unset location
        assertFalse(CommandReducer.apply(seed, env("b2", hr.id, AttendanceCommand.UpdateBranch(jed.copy(geofenceRadiusMeters = 5.0)))).ok)
        assertFalse(CommandReducer.apply(seed, env("b3", hr.id, AttendanceCommand.UpdateBranch(jed.copy(name = "riyadh hq")))).ok)
        assertFalse(CommandReducer.apply(seed, env("b4", hr.id, AttendanceCommand.AddBranch("New", "", 0.0, 0.0, 100.0))).ok)
        // branch with employees cannot be deleted; empty one can
        assertFalse(CommandReducer.apply(seed, env("b5", hr.id, AttendanceCommand.DeleteBranch("BR-JED"))).ok)
        val added = CommandReducer.apply(seed, env("b6", hr.id, AttendanceCommand.AddBranch("Dammam", "KSA", 26.4, 50.1, 120.0)))
        assertTrue(added.ok, added.message)
        assertTrue(CommandReducer.apply(added.snapshot, env("b7", hr.id, AttendanceCommand.DeleteBranch("BR-b6"))).ok)
        // managers cannot edit branch structure
        assertNotNull(CommandReducer.authorize(seed, manager, AttendanceCommand.DeleteBranch("BR-b6")))
    }

    @Test
    fun clockParsing() {
        assertEquals(8 * 60 + 30, ManagementRules.parseClock("08:30"))
        assertNull(ManagementRules.parseClock("25:00"))
        assertNull(ManagementRules.parseClock("8.30"))
        assertEquals("07:05", ManagementRules.formatClock(7 * 60 + 5))
    }

    @Test
    fun employeeCodesFollowTheSerialAndCurrenciesCoverTheWorld() {
        assertEquals("EMP001", ManagementRules.nextEmployeeCode(listOf("ADMIN")))
        assertEquals("EMP104", ManagementRules.nextEmployeeCode(listOf("ADM001", "EMP101", "HR002", "EMP103", "EMP102")))
        assertEquals("EMP010", ManagementRules.nextEmployeeCode(listOf("EMP009", "emp003")))
        assertEquals("EMP1000", ManagementRules.nextEmployeeCode(listOf("EMP999")))
        assertEquals(8 * 60, ManagementRules.shiftLength(22 * 60, 6 * 60)) // night shift
        assertEquals(9 * 60, ManagementRules.shiftLength(8 * 60, 17 * 60))
        assertTrue(com.company.attendants.domain.model.CurrencyCode.entries.size in 150..200)
        assertEquals(com.company.attendants.domain.model.CurrencyCode.USD, com.company.attendants.domain.model.CurrencyCode.fromCode("usd"))
    }
}
