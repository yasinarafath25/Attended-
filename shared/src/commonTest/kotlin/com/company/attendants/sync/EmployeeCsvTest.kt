package com.company.attendants.sync

import com.company.attendants.data.seed.DemoSeedData
import com.company.attendants.domain.model.CurrencyCode
import com.company.attendants.domain.model.UserRole
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EmployeeCsvTest {
    private val day = LocalDate(2026, 11, 30)
    private val seed = DemoSeedData.create(day)
    private val hr = seed.employees.first { it.id == "EMP-03" }
    private val header = "employee_code,full_name,branch,shift,basic_salary,pin"

    @Test
    fun templateRoundTripsAndIsValid() {
        val preview = EmployeeCsv.preview(EmployeeCsv.template(seed), seed, hr)
        assertNull(preview.fileError)
        assertEquals(1, preview.readyRows.size, preview.rows.firstOrNull()?.error)
        val p = preview.readyRows.single().profile!!
        assertEquals("উদাহরণ নাম", p.fullNameBn)
        assertEquals("BR-RUH", p.branchId)
    }

    @Test
    fun goodAndBadRowsAreReportedPerLine() {
        val csv = """
            $header,role,currency,joining_date
            emp900,Karim Uddin,Riyadh HQ,SH-DAY,"4,500",4821,employee,bdt,15/01/2025
            EMP901,Duplicate Of Existing,Riyadh HQ,SH-DAY,3000,4821,,,
            EMP101,Existing Code,Riyadh HQ,SH-DAY,3000,4821,,,
            EMP902,Bad Branch,Nowhere,SH-DAY,3000,4821,,,
            EMP903,Weak Pin,Riyadh HQ,SH-DAY,3000,1111,,,
            EMP900,Same Code Twice In File,Riyadh HQ,SH-DAY,3000,4821,,,
            EMP904,Super By HR,Riyadh HQ,SH-DAY,3000,4821,super admin,,
        """.trimIndent()
        val pv = EmployeeCsv.preview(csv, seed, hr)
        assertNull(pv.fileError)
        val byLine = pv.rows.associateBy { it.line }
        val first = byLine.getValue(2)
        assertTrue(first.isReady, first.error)
        assertEquals("EMP900", first.profile!!.employeeCode)
        assertEquals(4500.0, first.profile!!.salaryStructure.basicSalary)
        assertEquals(CurrencyCode.BDT, first.profile!!.salaryStructure.currency)
        assertEquals(LocalDate(2025, 1, 15), first.profile!!.joiningDate)
        assertTrue(byLine.getValue(3).isReady)
        assertNotNull(byLine.getValue(4).error) // existing code
        assertTrue(byLine.getValue(5).error!!.contains("branch"))
        assertTrue(byLine.getValue(6).error!!.contains("PIN"))
        assertNotNull(byLine.getValue(7).error) // duplicate inside file
        assertNotNull(byLine.getValue(8).error) // HR cannot create super admin
        assertEquals(2, pv.readyRows.size)
    }

    @Test
    fun semicolonExcelExportWithBomAndQuotesWorks() {
        val csv = "﻿Code;Name;Branch;Shift;Salary;PIN;Role\r\nEMP950;\"Hasan; Jr.\";Jeddah Logistics Hub;Field & Sales Flexible (8h);2000;48213;manager\r\n"
        val pv = EmployeeCsv.preview(csv, seed, hr)
        assertNull(pv.fileError)
        val row = pv.readyRows.single()
        assertEquals("Hasan; Jr.", row.profile!!.fullName)
        assertEquals(UserRole.MANAGER, row.profile!!.role)
    }

    @Test
    fun fileLevelProblems() {
        assertNotNull(EmployeeCsv.preview("", seed, hr).fileError)
        assertTrue(EmployeeCsv.preview("full_name,branch\nA,B", seed, hr).fileError!!.contains("employee_code"))
        assertNotNull(EmployeeCsv.preview(header + "\n\n", seed, hr).fileError)
        val manager = seed.employees.first { it.id == "EMP-04" }
        val pv = EmployeeCsv.preview("$header\nEMP960,X,Riyadh HQ,SH-DAY,1,4821", seed, manager)
        assertEquals(0, pv.readyRows.size) // managers may not add employees
    }
}
