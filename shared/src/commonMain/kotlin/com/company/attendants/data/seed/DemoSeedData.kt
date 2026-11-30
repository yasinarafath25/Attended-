package com.company.attendants.data.seed

import com.company.attendants.data.repository.AttendanceStateSnapshot
import com.company.attendants.domain.engine.AttendanceAndPayrollEngine
import com.company.attendants.domain.engine.EosbResult
import com.company.attendants.domain.model.AdvanceLoan
import com.company.attendants.domain.model.AssetCategory
import com.company.attendants.domain.model.AttendanceRecord
import com.company.attendants.domain.model.AttendanceStatus
import com.company.attendants.domain.model.AuditLogEntry
import com.company.attendants.domain.model.Branch
import com.company.attendants.domain.model.BreakLog
import com.company.attendants.domain.model.CompanyAsset
import com.company.attendants.domain.model.CurrencyCode
import com.company.attendants.domain.model.DocumentExpiryAlert
import com.company.attendants.domain.model.DocumentType
import com.company.attendants.domain.model.Employee
import com.company.attendants.domain.model.EmployeeDocument
import com.company.attendants.domain.model.FieldTask
import com.company.attendants.domain.model.FieldTaskStatus
import com.company.attendants.domain.model.HrLetter
import com.company.attendants.domain.model.HrLetterType
import com.company.attendants.domain.model.NoticeItem
import com.company.attendants.domain.model.NotificationChannel
import com.company.attendants.domain.model.PayrollSlip
import com.company.attendants.domain.model.RequestStatus
import com.company.attendants.domain.model.RequestType
import com.company.attendants.domain.model.SalaryStructure
import com.company.attendants.domain.model.Shift
import com.company.attendants.domain.model.ShiftType
import com.company.attendants.domain.model.StaffRequest
import com.company.attendants.domain.model.UserRole
import com.company.attendants.domain.model.VerificationMethod
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

/**
 * Demo company data used on first launch (before anything is persisted).
 */
object DemoSeedData {
    fun create(today: LocalDate): AttendanceStateSnapshot {
        val branches = listOf(
            Branch(
                id = "BR-RUH",
                name = "Riyadh HQ",
                city = "Riyadh, KSA",
                latitude = 24.7136,
                longitude = 46.6753,
                geofenceRadiusMeters = 150.0,
                officeWifiSsid = "ALNOOR-HQ-5G",
                qrCodeToken = "QR-RUH-2026"
            ),
            Branch(
                id = "BR-JED",
                name = "Jeddah Logistics Hub",
                city = "Jeddah, KSA",
                latitude = 21.4858,
                longitude = 39.1925,
                geofenceRadiusMeters = 200.0,
                officeWifiSsid = "ALNOOR-JED-OPS",
                qrCodeToken = "QR-JED-2026"
            ),
            Branch(
                id = "BR-DAC",
                name = "Dhaka Tech Office",
                city = "Dhaka, BD",
                latitude = 23.8103,
                longitude = 90.4125,
                geofenceRadiusMeters = 100.0,
                officeWifiSsid = "ALNOOR-DAC-DEV",
                qrCodeToken = "QR-DAC-2026"
            )
        )

        val shifts = listOf(
            Shift(
                id = "SH-DAY",
                name = "Morning Office (08:00 - 16:00)",
                type = ShiftType.FIXED,
                startMinute = 8 * 60,
                endMinute = 16 * 60,
                gracePeriodMinutes = 15,
                requiredDailyMinutes = 480,
                weeklyOffDays = setOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY)
            ),
            Shift(
                id = "SH-SPLIT",
                name = "GCC Split Duty (08:30-12:30 & 16:00-20:00)",
                type = ShiftType.SPLIT,
                startMinute = 8 * 60 + 30,
                endMinute = 12 * 60 + 30,
                splitSecondStartMinute = 16 * 60,
                splitSecondEndMinute = 20 * 60,
                gracePeriodMinutes = 15,
                requiredDailyMinutes = 480,
                weeklyOffDays = setOf(DayOfWeek.FRIDAY)
            ),
            Shift(
                id = "SH-FLEX",
                name = "Field & Sales Flexible (8h)",
                type = ShiftType.FLEXIBLE,
                startMinute = 9 * 60,
                endMinute = 17 * 60,
                gracePeriodMinutes = 30,
                requiredDailyMinutes = 480,
                weeklyOffDays = setOf(DayOfWeek.FRIDAY)
            )
        )

        val employees = listOf(
            Employee(
                id = "EMP-01",
                employeeCode = "ADM001",
                fullName = "Tariq Al-Harbi",
                fullNameAr = "طارق الحربي",
                fullNameBn = "তারিক আল-হারবি",
                email = "admin@alnoor.co",
                phone = "+966501110001",
                pinCode = "1234",
                role = UserRole.SUPER_ADMIN,
                department = "Executive & HR",
                designation = "Operations Director",
                branchId = "BR-RUH",
                shiftId = "SH-DAY",
                joiningDate = LocalDate(2020, 3, 15),
                boundDeviceId = null,
                salaryStructure = SalaryStructure(14000.0, 3500.0, 1500.0, 500.0, currency = CurrencyCode.SAR)
            ),
            Employee(
                id = "EMP-02",
                employeeCode = "EMP101",
                fullName = "Rafiqul Islam",
                fullNameAr = "رفيق الإسلام",
                fullNameBn = "রফিকুল ইসলাম",
                email = "rafiq@alnoor.co",
                phone = "+966502220101",
                pinCode = "1111",
                role = UserRole.EMPLOYEE,
                department = "Engineering",
                designation = "Site Supervisor",
                branchId = "BR-RUH",
                shiftId = "SH-SPLIT",
                joiningDate = LocalDate(2022, 6, 1),
                boundDeviceId = null,
                isFieldStaff = true,
                salaryStructure = SalaryStructure(4500.0, 1200.0, 600.0, 400.0, currency = CurrencyCode.SAR)
            ),
            Employee(
                id = "EMP-03",
                employeeCode = "HR002",
                fullName = "Nadia Al-Qahtani",
                fullNameAr = "نادية القحطاني",
                fullNameBn = "নাদিয়া আল-কাহতানি",
                email = "hr@alnoor.co",
                phone = "+966503330002",
                pinCode = "2222",
                role = UserRole.HR_ADMIN,
                department = "Human Resources",
                designation = "HR Manager",
                branchId = "BR-RUH",
                shiftId = "SH-DAY",
                joiningDate = LocalDate(2021, 1, 10),
                boundDeviceId = "IOS-A92F8C110B",
                salaryStructure = SalaryStructure(9000.0, 2250.0, 900.0, 350.0, currency = CurrencyCode.SAR)
            ),
            Employee(
                id = "EMP-04",
                employeeCode = "MGR003",
                fullName = "Kamrul Hasan",
                fullNameAr = "كامرول حسن",
                fullNameBn = "কামরুল হাসান",
                email = "manager@alnoor.co",
                phone = "+966504440003",
                pinCode = "3333",
                role = UserRole.MANAGER,
                department = "Logistics",
                designation = "Fleet Manager",
                branchId = "BR-JED",
                shiftId = "SH-DAY",
                joiningDate = LocalDate(2021, 9, 5),
                boundDeviceId = "AND-7C8E2F4A19",
                salaryStructure = SalaryStructure(7500.0, 1800.0, 800.0, 400.0, currency = CurrencyCode.SAR)
            ),
            Employee(
                id = "EMP-05",
                employeeCode = "EMP102",
                fullName = "Salman Al-Dosari",
                fullNameAr = "سلمان الدوسري",
                fullNameBn = "সালমান আল-দোসারি",
                email = "salman@alnoor.co",
                phone = "+966505550102",
                pinCode = "4444",
                role = UserRole.EMPLOYEE,
                department = "Sales & Field",
                designation = "Field Representative",
                branchId = "BR-JED",
                shiftId = "SH-FLEX",
                joiningDate = LocalDate(2023, 4, 12),
                boundDeviceId = "AND-91A2B3C4D5",
                isFieldStaff = true,
                salaryStructure = SalaryStructure(5200.0, 1300.0, 1000.0, 300.0, currency = CurrencyCode.SAR)
            ),
            Employee(
                id = "EMP-06",
                employeeCode = "EMP103",
                fullName = "Mehedi Hasan",
                fullNameAr = "مهدي حسن",
                fullNameBn = "মেহেদী হাসান",
                email = "mehedi@alnoor.co",
                phone = "+8801711000103",
                pinCode = "5555",
                role = UserRole.EMPLOYEE,
                department = "IT & Mobile",
                designation = "KMP Engineer",
                branchId = "BR-DAC",
                shiftId = "SH-DAY",
                joiningDate = LocalDate(2023, 11, 1),
                boundDeviceId = "AND-5F2B8E10AA",
                salaryStructure = SalaryStructure(65000.0, 15000.0, 5000.0, 3000.0, currency = CurrencyCode.BDT)
            )
        )

        val records = mutableListOf<AttendanceRecord>()
        var recSeq = 1
        // Seed 18 prior working days for realistic monthly summary & payroll calculation
        for (offset in 1..18) {
            val d = today.minus(DatePeriod(days = offset))
            if (d.dayOfWeek == DayOfWeek.FRIDAY) continue
            employees.forEachIndexed { idx, emp ->
                val isLate = (offset + idx) % 6 == 0
                val isOt = (offset + idx) % 3 == 0
                val isLeave = idx == 4 && offset == 5
                val inMin = if (isLate) 8 * 60 + 28 else 8 * 60 + 4
                val outMin = if (isOt) 17 * 60 + 45 else 16 * 60 + 10
                val worked = if (isLeave) 0 else (outMin - inMin)
                val ot = if (!isLeave && isOt) (worked - 480).coerceAtLeast(0) else 0
                records += AttendanceRecord(
                    id = "ATT-${recSeq++}",
                    employeeId = emp.id,
                    date = d,
                    branchId = emp.branchId,
                    checkInMinute = if (isLeave) null else inMin,
                    checkOutMinute = if (isLeave) null else outMin,
                    verificationMethod = if (emp.isFieldStaff) VerificationMethod.FIELD_GPS else VerificationMethod.FACE_BIOMETRIC,
                    isWithinGeofence = true,
                    status = when {
                        isLeave -> AttendanceStatus.ON_LEAVE
                        isLate -> AttendanceStatus.LATE
                        else -> AttendanceStatus.PRESENT
                    },
                    lateMinutes = if (isLate) 13 else 0,
                    workedMinutes = worked,
                    overtimeMinutes = ot,
                    isHolidayWork = false,
                    synced = true,
                    note = if (isLeave) "Approved Sick Leave" else "Auto-verified"
                )
            }
        }
        // Today's live status for teammates (leaving EMP-01 & EMP-02 ready to punch in live!)
        records += AttendanceRecord(
            id = "ATT-TODAY-03",
            employeeId = "EMP-03",
            date = today,
            branchId = "BR-RUH",
            checkInMinute = 8 * 60 + 5,
            verificationMethod = VerificationMethod.FACE_BIOMETRIC,
            status = AttendanceStatus.PRESENT,
            synced = true,
            note = "Riyadh HQ • Face ID"
        )
        records += AttendanceRecord(
            id = "ATT-TODAY-04",
            employeeId = "EMP-04",
            date = today,
            branchId = "BR-JED",
            checkInMinute = 8 * 60 + 32,
            verificationMethod = VerificationMethod.FINGERPRINT,
            status = AttendanceStatus.LATE,
            lateMinutes = 17,
            synced = true,
            note = "Jeddah Hub • Late 17m"
        )
        records += AttendanceRecord(
            id = "ATT-TODAY-05",
            employeeId = "EMP-05",
            date = today,
            branchId = "BR-JED",
            checkInMinute = 8 * 60 + 50,
            verificationMethod = VerificationMethod.FIELD_GPS,
            status = AttendanceStatus.MISSION,
            synced = false,
            note = "Client Site Visit (Queued Offline)"
        )

        val requests = listOf(
            StaffRequest(
                id = "REQ-1",
                employeeId = "EMP-02",
                type = RequestType.SHORT_PERMISSION,
                title = "2h Bank Visit Permission (استئذان)",
                reason = "Iqama bank KYC update near Olaya St.",
                startDate = today,
                endDate = today,
                hours = 2.0,
                status = RequestStatus.PENDING
            ),
            StaffRequest(
                id = "REQ-2",
                employeeId = "EMP-05",
                type = RequestType.WORK_MISSION,
                title = "Client Handover — Red Sea Mall (مهام عمل)",
                reason = "On-site equipment inspection & client sign-off",
                startDate = today,
                endDate = today.plus(DatePeriod(days = 1)),
                status = RequestStatus.PENDING
            ),
            StaffRequest(
                id = "REQ-3",
                employeeId = "EMP-02",
                type = RequestType.EXPENSE_CLAIM,
                title = "Site Fuel & Toll Voucher",
                reason = "Riyadh North project site travel",
                startDate = today.minus(DatePeriod(days = 2)),
                endDate = today.minus(DatePeriod(days = 2)),
                amount = 185.0,
                attachmentName = "fuel_receipt_02.jpg",
                status = RequestStatus.APPROVED,
                reviewerName = "Nadia Al-Qahtani"
            ),
            StaffRequest(
                id = "REQ-4",
                employeeId = "EMP-06",
                type = RequestType.LEAVE_ANNUAL,
                title = "Annual Family Leave (3 Days)",
                reason = "Family program in Chattogram",
                startDate = today.plus(DatePeriod(days = 7)),
                endDate = today.plus(DatePeriod(days = 9)),
                status = RequestStatus.PENDING
            ),
            StaffRequest(
                id = "REQ-5",
                employeeId = "EMP-04",
                type = RequestType.MISSED_PUNCH,
                title = "Missed Check-Out Correction",
                reason = "Phone battery died after 17:15 warehouse dispatch",
                startDate = today.minus(DatePeriod(days = 1)),
                endDate = today.minus(DatePeriod(days = 1)),
                status = RequestStatus.PENDING
            )
        )

        val documents = listOf(
            EmployeeDocument(
                id = "DOC-1",
                employeeId = "EMP-02",
                type = DocumentType.IQAMA,
                documentNumber = "2489103452",
                expiryDate = today.plus(DatePeriod(days = 5)),
                notes = "Urgent Jawazat renewal required"
            ),
            EmployeeDocument(
                id = "DOC-2",
                employeeId = "EMP-04",
                type = DocumentType.HEALTH_CARD,
                documentNumber = "HC-JED-8821",
                expiryDate = today.minus(DatePeriod(days = 2)),
                notes = "Expired — schedule clinic renewal"
            ),
            EmployeeDocument(
                id = "DOC-3",
                employeeId = "EMP-05",
                type = DocumentType.VISA,
                documentNumber = "VSA-991044",
                expiryDate = today.plus(DatePeriod(days = 22)),
                notes = "Exit/Re-entry validity"
            ),
            EmployeeDocument(
                id = "DOC-4",
                employeeId = "EMP-02",
                type = DocumentType.PASSPORT,
                documentNumber = "A09823411",
                expiryDate = today.plus(DatePeriod(days = 48)),
                notes = "Embassy renewal slot pending"
            ),
            EmployeeDocument(
                id = "DOC-5",
                employeeId = "EMP-03",
                type = DocumentType.CONTRACT,
                documentNumber = "QIWA-2026-003",
                expiryDate = today.plus(DatePeriod(days = 210)),
                notes = "Active Qiwa contract"
            )
        )

        val advances = listOf(
            AdvanceLoan(
                id = "SLF-1",
                employeeId = "EMP-02",
                totalAmount = 2000.0,
                monthlyInstallment = 500.0,
                remainingAmount = 1500.0,
                reason = "Family housing deposit (Salafa)",
                approvedDate = today.minus(DatePeriod(days = 45)),
                active = true
            ),
            AdvanceLoan(
                id = "SLF-2",
                employeeId = "EMP-05",
                totalAmount = 1200.0,
                monthlyInstallment = 300.0,
                remainingAmount = 600.0,
                reason = "Vehicle maintenance advance",
                approvedDate = today.minus(DatePeriod(days = 65)),
                active = true
            )
        )

        val tasks = listOf(
            FieldTask(
                id = "TSK-1",
                employeeId = "EMP-02",
                title = "Inspect Site B Electrical Panel",
                clientName = "Al-Rajhi Logistics Park",
                locationName = "Riyadh Exit 18",
                dueDate = today,
                status = FieldTaskStatus.IN_PROGRESS
            ),
            FieldTask(
                id = "TSK-2",
                employeeId = "EMP-05",
                title = "Deliver Signed Annual AMC Contract",
                clientName = "Red Sea Medical Center",
                locationName = "Jeddah Corniche",
                dueDate = today,
                status = FieldTaskStatus.ASSIGNED
            )
        )

        val assets = listOf(
            CompanyAsset("AST-1", "EMP-02", "VEH-RUH-09", AssetCategory.VEHICLE, "Toyota Hilux 2025", LocalDate(2025, 2, 1)),
            CompanyAsset("AST-2", "EMP-02", "SIM-STC-441", AssetCategory.SIM_CARD, "STC Business Unlimited", LocalDate(2024, 1, 15)),
            CompanyAsset("AST-3", "EMP-06", "LTP-DAC-12", AssetCategory.LAPTOP, "MacBook Pro 14 M4", LocalDate(2025, 5, 10)),
            CompanyAsset("AST-4", "EMP-05", "MOB-JED-04", AssetCategory.MOBILE, "Samsung Galaxy S25", LocalDate(2025, 7, 20))
        )

        val letters = listOf(
            HrLetter(
                id = "LTR-1",
                employeeId = "EMP-02",
                type = HrLetterType.SALARY_CERTIFICATE,
                issuedDate = today.minus(DatePeriod(days = 10)),
                referenceNo = "HR-2026-1042",
                summary = "Official salary certificate addressed to Al Rajhi Bank confirming gross salary 6,700 SAR.",
                issuedBy = "Nadia Al-Qahtani"
            )
        )

        val notices = listOf(
            NoticeItem(
                id = "NTC-1",
                title = "Monthly Payroll & WPS Processing",
                body = "All overtime and missed-punch requests must be submitted before the 28th for automated WPS payroll processing.",
                channels = setOf(NotificationChannel.PUSH, NotificationChannel.WHATSAPP),
                dateLabel = "${today.minus(DatePeriod(days = 1))} 09:30",
                authorName = "Tariq Al-Harbi"
            ),
            NoticeItem(
                id = "NTC-2",
                title = "Iqama Renewal Reminder",
                body = "Staff whose Iqama or Health Card expires within 30 days should upload documents in the app.",
                channels = setOf(NotificationChannel.PUSH, NotificationChannel.SMS),
                dateLabel = "${today.minus(DatePeriod(days = 3))} 11:00",
                authorName = "Nadia Al-Qahtani"
            )
        )

        val auditLogs = listOf(
            AuditLogEntry(
                id = "AUD-1",
                timestampLabel = "${today} 08:35",
                actorName = "System Engine",
                action = "EXPIRY_SCAN",
                targetSummary = "2 urgent document alerts",
                details = "Detected 1 expired Health Card and 1 Iqama expiring in 5 days."
            ),
            AuditLogEntry(
                id = "AUD-2",
                timestampLabel = "${today.minus(DatePeriod(days = 1))} 16:40",
                actorName = "Nadia Al-Qahtani",
                action = "REQUEST_APPROVED",
                targetSummary = "Expense Claim • 185 SAR",
                details = "Approved Rafiqul Islam site fuel voucher for November payroll."
            )
        )

        return AttendanceStateSnapshot(
            today = today,
            branches = branches,
            shifts = shifts,
            employees = employees,
            attendanceRecords = records,
            requests = requests,
            documents = documents,
            advances = advances,
            fieldTasks = tasks,
            assets = assets,
            hrLetters = letters,
            notices = notices,
            auditLogs = auditLogs
        )
    }
}
