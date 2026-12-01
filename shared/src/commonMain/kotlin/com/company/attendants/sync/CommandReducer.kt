package com.company.attendants.sync

import com.company.attendants.data.repository.AttendanceStateSnapshot
import kotlinx.datetime.daysUntil
import com.company.attendants.domain.engine.AttendanceAndPayrollEngine
import com.company.attendants.domain.model.AdvanceLoan
import com.company.attendants.domain.model.AttendanceRecord
import com.company.attendants.domain.model.AttendanceStatus
import com.company.attendants.domain.model.AuditLogEntry
import com.company.attendants.domain.model.Branch
import com.company.attendants.domain.model.BreakLog
import com.company.attendants.domain.model.CompanyAsset
import com.company.attendants.domain.model.Employee
import com.company.attendants.domain.model.FieldTask
import com.company.attendants.domain.model.FieldTaskStatus
import com.company.attendants.domain.model.HrLetter
import com.company.attendants.domain.model.NoticeItem
import com.company.attendants.domain.model.NotificationChannel
import com.company.attendants.domain.model.RequestStatus
import com.company.attendants.domain.model.RequestType
import com.company.attendants.domain.model.StaffRequest
import com.company.attendants.domain.model.VerificationMethod
import com.company.attendants.domain.model.ShiftType
import com.company.attendants.domain.model.UserRole
import com.company.attendants.sync.AttendanceCommand.AddAsset
import com.company.attendants.sync.AttendanceCommand.CreateEmployee
import com.company.attendants.sync.AttendanceCommand.DeleteShift
import com.company.attendants.sync.AttendanceCommand.SetEmployeeActive
import com.company.attendants.sync.AttendanceCommand.SetEmployeePin
import com.company.attendants.sync.AttendanceCommand.UpdateCompanyName
import com.company.attendants.sync.AttendanceCommand.UpdateBranch
import com.company.attendants.sync.AttendanceCommand.ReviewFace
import com.company.attendants.sync.AttendanceCommand.ResetFace
import com.company.attendants.sync.AttendanceCommand.SetFaceVerification
import com.company.attendants.sync.AttendanceCommand.SetBreakFaceVerification
import com.company.attendants.domain.model.FaceReview
import com.company.attendants.sync.AttendanceCommand.DeleteBranch
import com.company.attendants.sync.AttendanceCommand.UpdateEmployee
import com.company.attendants.sync.AttendanceCommand.UpsertShift
import com.company.attendants.sync.AttendanceCommand.AddBranch
import com.company.attendants.sync.AttendanceCommand.AddSalafa
import com.company.attendants.sync.AttendanceCommand.AdvanceFieldTask
import com.company.attendants.sync.AttendanceCommand.AssignFieldTask
import com.company.attendants.sync.AttendanceCommand.BindDevice
import com.company.attendants.sync.AttendanceCommand.BroadcastNotice
import com.company.attendants.sync.AttendanceCommand.CheckIn
import com.company.attendants.sync.AttendanceCommand.CheckOut
import com.company.attendants.sync.AttendanceCommand.IssueHrLetter
import com.company.attendants.sync.AttendanceCommand.ManualOverride
import com.company.attendants.sync.AttendanceCommand.RecordAudit
import com.company.attendants.sync.AttendanceCommand.EnrollFace
import com.company.attendants.sync.AttendanceCommand.ResetDevice
import com.company.attendants.sync.AttendanceCommand.ReviewRequest
import com.company.attendants.sync.AttendanceCommand.SubmitRequest
import com.company.attendants.sync.AttendanceCommand.ToggleBreak
import com.company.attendants.sync.AttendanceCommand.UpdateGeofence

/** Result of applying one command. [snapshot] may change even when [ok] is false (e.g. a fraud audit entry). */
data class CommandOutcome(
    val snapshot: AttendanceStateSnapshot,
    val ok: Boolean,
    val message: String
)

/**
 * Pure, deterministic state transitions. Used by the app (optimistic, offline) and by the
 * server (authoritative). IDs are derived from the envelope id so both sides generate the same ones.
 */
object CommandReducer {

    /** Returns an error message if [actor] may not run [command], or null if allowed. */
    fun authorize(snapshot: AttendanceStateSnapshot, actor: Employee, command: AttendanceCommand): String? {
        if (!actor.active) return "This account is deactivated."
        val isAdmin = actor.role.hasAdminAccess
        fun self(employeeId: String) = if (isAdmin || actor.id == employeeId) null else "Not allowed for another employee."
        return when (command) {
            is CheckIn -> self(command.employeeId)
            is CheckOut -> self(command.employeeId)
            is ToggleBreak -> self(command.employeeId)
            is SubmitRequest -> self(command.employeeId)
            is BindDevice -> if (actor.id == command.employeeId) null else "Not allowed."
            is AdvanceFieldTask -> {
                val task = snapshot.fieldTasks.firstOrNull { it.id == command.taskId }
                if (isAdmin || task?.employeeId == actor.id) null else "Not allowed for this task."
            }
            is RecordAudit -> null
            is UpdateCompanyName ->
                if (actor.role == UserRole.SUPER_ADMIN) null else "Only a Super Admin can rename the company."
            is CreateEmployee, is UpdateEmployee, is SetEmployeePin, is SetEmployeeActive,
            is UpsertShift, is DeleteShift, is UpdateBranch, is DeleteBranch, is ResetFace, is EnrollFace -> authorizeManagement(snapshot, actor, command)
            is SetFaceVerification, is SetBreakFaceVerification ->
                if (ManagementRules.canManagePeople(actor.role)) null else "Only Super Admin or HR can change this setting." 
            else -> if (isAdmin) null else "Admin access required."
        }
    }

    private fun authorizeManagement(snapshot: AttendanceStateSnapshot, actor: Employee, command: AttendanceCommand): String? {
        if (!ManagementRules.canManagePeople(actor.role)) return "Only Super Admin or HR can manage employees and shifts."
        val isSuper = actor.role == UserRole.SUPER_ADMIN
        fun target(id: String) = snapshot.employees.firstOrNull { it.id == id }
        val superOnly = "Only a Super Admin can manage Super Admin accounts."
        return when (command) {
            is CreateEmployee -> if (command.profile.role == UserRole.SUPER_ADMIN && !isSuper) superOnly else null
            is UpdateEmployee -> {
                val t = target(command.employeeId)
                when {
                    !isSuper && (t?.role == UserRole.SUPER_ADMIN || command.profile.role == UserRole.SUPER_ADMIN) -> superOnly
                    t?.id == actor.id && command.profile.role != actor.role -> "You cannot change your own role."
                    else -> null
                }
            }
            is SetEmployeePin -> {
                val t = target(command.employeeId)
                if (!isSuper && t?.role == UserRole.SUPER_ADMIN && t.id != actor.id) superOnly else null
            }
            is SetEmployeeActive -> {
                val t = target(command.employeeId)
                when {
                    t?.id == actor.id -> "You cannot deactivate your own account."
                    !isSuper && t?.role == UserRole.SUPER_ADMIN -> superOnly
                    else -> null
                }
            }
            else -> null
        }
    }

    fun apply(snapshot: AttendanceStateSnapshot, envelope: CommandEnvelope): CommandOutcome {
        val actor = snapshot.employees.firstOrNull { it.id == envelope.actorId }
        val ctx = Ctx(snapshot, envelope, actor?.fullName ?: "System")
        return when (val c = envelope.command) {
            is CheckIn -> ctx.checkIn(c)
            is ToggleBreak -> ctx.toggleBreak(c)
            is CheckOut -> ctx.checkOut(c)
            is SubmitRequest -> ctx.submitRequest(c)
            is ReviewRequest -> ctx.reviewRequest(c)
            is BindDevice -> ctx.bindDevice(c)
            is ResetDevice -> ctx.resetDevice(c)
            is UpdateGeofence -> ctx.updateGeofence(c)
            is AddBranch -> ctx.addBranch(c)
            is ManualOverride -> ctx.manualOverride(c)
            is AssignFieldTask -> ctx.assignFieldTask(c)
            is AdvanceFieldTask -> ctx.advanceFieldTask(c)
            is AddSalafa -> ctx.addSalafa(c)
            is IssueHrLetter -> ctx.issueHrLetter(c)
            is AddAsset -> ctx.addAsset(c)
            is BroadcastNotice -> ctx.broadcastNotice(c)
            is RecordAudit -> ctx.ok(ctx.audit(snapshot, c.action, c.targetSummary, c.details), "Logged.")
            is CreateEmployee -> ctx.createEmployee(c)
            is UpdateEmployee -> ctx.updateEmployee(c)
            is SetEmployeePin -> ctx.setEmployeePin(c)
            is SetEmployeeActive -> ctx.setEmployeeActive(c)
            is UpsertShift -> ctx.upsertShift(c)
            is DeleteShift -> ctx.deleteShift(c)
            is UpdateCompanyName -> ctx.updateCompanyName(c)
            is UpdateBranch -> ctx.updateBranch(c)
            is DeleteBranch -> ctx.deleteBranch(c)
            is ReviewFace -> ctx.reviewFace(c)
            is ResetFace -> ctx.resetFace(c)
            is EnrollFace -> ctx.enrollFace(c)
            is SetFaceVerification -> ctx.setFaceVerification(c)
            is SetBreakFaceVerification -> ctx.setBreakFaceVerification(c)
        }
    }

    /** Deterministic short number (1000..9999) from the command id, used for reference numbers. */
    fun refNumber(seed: String): Int {
        var h = 7
        for (ch in seed) h = (h * 31 + ch.code) and 0x7fffffff
        return 1000 + h % 9000
    }

    private class Ctx(val snap: AttendanceStateSnapshot, val env: CommandEnvelope, val actorName: String) {
        val date get() = env.date

        fun id(prefix: String) = "$prefix-${env.id}"

        fun ok(s: AttendanceStateSnapshot, msg: String) = CommandOutcome(s, true, msg)
        fun fail(msg: String, s: AttendanceStateSnapshot = snap) = CommandOutcome(s, false, msg)

        fun audit(
            s: AttendanceStateSnapshot,
            action: String,
            target: String,
            details: String,
            actor: String = actorName
        ): AttendanceStateSnapshot = s.copy(
            auditLogs = listOf(
                AuditLogEntry(id("AUD"), env.timestampLabel, actor, action, target, details)
            ) + s.auditLogs
        )

        fun employee(id: String) = snap.employees.firstOrNull { it.id == id }
        fun todayRecord(employeeId: String) =
            snap.attendanceRecords.firstOrNull { it.employeeId == employeeId && it.date == date }

        fun checkIn(c: CheckIn): CommandOutcome {
            val emp = employee(c.employeeId) ?: return fail("Employee not found")
            val branch = snap.branches.firstOrNull { it.id == emp.branchId } ?: snap.branches.first()
            val shift = snap.shifts.firstOrNull { it.id == emp.shiftId } ?: snap.shifts.first()
            val existing = todayRecord(c.employeeId)
            if (existing != null && existing.checkInMinute != null && existing.checkOutMinute == null) {
                return fail("Already checked in today.")
            }
            val geo = AttendanceAndPayrollEngine.evaluateGeofence(c.latitude, c.longitude, branch, c.isMockLocation)
            if (c.isMockLocation) {
                val s = audit(
                    snap, "MOCK_GPS_ALERT", "${emp.fullName} (${emp.employeeCode})",
                    "Blocked check-in attempt with suspected mock/fake GPS location.", actor = "Anti-Fraud Guard"
                )
                return fail("Fake / Mock GPS detected! Check-in blocked and Admin alerted.", s)
            }
            if (!c.isFieldRemote && !emp.isFieldStaff && !geo.isWithinGeofence) {
                return fail("Outside branch geofence (${geo.distanceMeters}m > ${branch.geofenceRadiusMeters.toInt()}m).")
            }
            val faceOk = (c.selfiePhotoId != null && c.livenessPassed) ||
                c.verificationMethod == VerificationMethod.FACE_BIOMETRIC
            if (snap.faceVerificationRequired && !faceOk) {
                return fail("Face verification is required for check-in.")
            }
            val isHoliday = shift.weeklyOffDays.contains(date.dayOfWeek)
            val eval = AttendanceAndPayrollEngine.evaluateAttendance(shift, c.minuteOfDay, null, 0, isHoliday)
            val record = AttendanceRecord(
                id = id("ATT"),
                employeeId = c.employeeId,
                date = date,
                branchId = branch.id,
                checkInMinute = c.minuteOfDay,
                verificationMethod = if (c.isFieldRemote) VerificationMethod.FIELD_GPS else c.verificationMethod,
                latitude = c.latitude,
                longitude = c.longitude,
                distanceFromBranchMeters = geo.distanceMeters,
                isWithinGeofence = geo.isWithinGeofence || c.isFieldRemote,
                status = if (c.isFieldRemote) AttendanceStatus.MISSION else eval.status,
                lateMinutes = eval.lateMinutes,
                isHolidayWork = isHoliday,
                synced = false,
                note = c.note.ifBlank { if (c.isFieldRemote) "Field Check-In" else branch.name },
                selfiePhotoId = c.selfiePhotoId,
                faceMatchScore = c.faceMatchScore,
                // The server only fills the score when the selfie matched the HR photo.
                faceReview = if (c.faceMatchScore != null) FaceReview.APPROVED else FaceReview.NOT_REVIEWED
            )
            val rest = snap.attendanceRecords.filterNot { it.employeeId == c.employeeId && it.date == date }
            val next = snap.copy(attendanceRecords = listOf(record) + rest)
            return ok(
                next,
                "Checked in at ${AttendanceAndPayrollEngine.formatClockMinute(c.minuteOfDay)}"
            )
        }

        fun toggleBreak(c: ToggleBreak): CommandOutcome {
            val record = todayRecord(c.employeeId) ?: return fail("Please check in first.")
            if (record.checkOutMinute != null) return fail("Shift already checked out.")
            val active = record.breaks.lastOrNull { it.endMinute == null }
            val faceOk = (c.selfiePhotoId != null && c.livenessPassed) ||
                c.verificationMethod == VerificationMethod.FACE_BIOMETRIC
            if (snap.faceVerificationRequired && snap.breakFaceVerificationRequired && !faceOk) {
                return fail("Face verification is required for breaks.")
            }
            val breaks = if (active == null) {
                record.breaks + BreakLog(
                    startMinute = c.minuteOfDay,
                    startSelfiePhotoId = c.selfiePhotoId,
                    startFaceMatchScore = c.faceMatchScore
                )
            } else {
                record.breaks.dropLast(1) + active.copy(
                    endMinute = c.minuteOfDay,
                    endSelfiePhotoId = c.selfiePhotoId,
                    endFaceMatchScore = c.faceMatchScore
                )
            }
            val s = snap.copy(attendanceRecords = snap.attendanceRecords.map {
                if (it.id == record.id) it.copy(breaks = breaks, synced = false) else it
            })
            return if (active == null) {
                ok(s, "Break started at ${AttendanceAndPayrollEngine.formatClockMinute(c.minuteOfDay)}")
            } else {
                ok(s, "Break ended (${active.durationMinutes(c.minuteOfDay)} min)")
            }
        }

        fun checkOut(c: CheckOut): CommandOutcome {
            val emp = employee(c.employeeId) ?: return fail("Employee not found")
            val shift = snap.shifts.firstOrNull { it.id == emp.shiftId } ?: snap.shifts.first()
            val record = todayRecord(c.employeeId) ?: return fail("No active check-in found for today.")
            val inMin = record.checkInMinute ?: return fail("Invalid check-in time.")
            if (record.checkOutMinute != null) return fail("Already checked out today.")
            val faceOk = (c.selfiePhotoId != null && c.livenessPassed) ||
                c.verificationMethod == VerificationMethod.FACE_BIOMETRIC
            if (snap.faceVerificationRequired && !faceOk) {
                return fail("Face verification is required for check-out.")
            }
            val now = c.minuteOfDay.coerceAtLeast(inMin + 1)
            val closed = record.breaks.map { if (it.endMinute == null) it.copy(endMinute = now) else it }
            val breakMinutes = closed.sumOf { it.durationMinutes(now) }
            val eval = AttendanceAndPayrollEngine.evaluateAttendance(shift, inMin, now, breakMinutes, record.isHolidayWork)
            val updated = record.copy(
                checkOutMinute = now,
                breaks = closed,
                status = if (record.status == AttendanceStatus.MISSION) AttendanceStatus.MISSION else eval.status,
                lateMinutes = eval.lateMinutes,
                earlyLeaveMinutes = eval.earlyLeaveMinutes,
                workedMinutes = eval.workedMinutes,
                overtimeMinutes = eval.overtimeMinutes,
                synced = false,
                checkOutSelfiePhotoId = c.selfiePhotoId,
                checkOutFaceMatchScore = c.faceMatchScore
            )
            return ok(
                snap.copy(attendanceRecords = snap.attendanceRecords.map { if (it.id == record.id) updated else it }),
                "Checked out at ${AttendanceAndPayrollEngine.formatClockMinute(now)} • Worked ${AttendanceAndPayrollEngine.formatMinutes(eval.workedMinutes)}"
            )
        }

        fun submitRequest(c: SubmitRequest): CommandOutcome {
            employee(c.employeeId) ?: return fail("Employee not found")
            val req = StaffRequest(
                id = id("REQ"),
                employeeId = c.employeeId,
                type = c.type,
                title = c.title.ifBlank { c.type.name.replace("_", " ") },
                reason = c.reason.ifBlank { "Submitted via mobile app" },
                startDate = c.startDate,
                endDate = c.endDate,
                hours = c.hours,
                amount = c.amount,
                attachmentName = c.attachmentName
            )
            return ok(snap.copy(requests = listOf(req) + snap.requests), "Request submitted for Manager/HR approval.")
        }

        fun reviewRequest(c: ReviewRequest): CommandOutcome {
            val target = snap.requests.firstOrNull { it.id == c.requestId } ?: return fail("Request not found")
            if (target.status != RequestStatus.PENDING) return fail("Request was already reviewed.")
            val status = if (c.approve) RequestStatus.APPROVED else RequestStatus.REJECTED
            // Leave is deducted for every day of the request (start..end inclusive), not just one.
            val leaveDays = (target.startDate.daysUntil(target.endDate) + 1).coerceAtLeast(1)
            val requests = snap.requests.map {
                if (it.id == c.requestId) it.copy(status = status, reviewerName = actorName, reviewNote = c.note) else it
            }
            val employees = if (!c.approve) snap.employees else snap.employees.map { emp ->
                if (emp.id != target.employeeId) emp else when (target.type) {
                    RequestType.LEAVE_ANNUAL -> emp.copy(annualLeaveBalance = (emp.annualLeaveBalance - leaveDays).coerceAtLeast(0))
                    RequestType.LEAVE_SICK -> emp.copy(sickLeaveBalance = (emp.sickLeaveBalance - leaveDays).coerceAtLeast(0))
                    RequestType.LEAVE_CASUAL -> emp.copy(casualLeaveBalance = (emp.casualLeaveBalance - leaveDays).coerceAtLeast(0))
                    else -> emp
                }
            }
            val s = audit(
                snap.copy(requests = requests, employees = employees),
                if (c.approve) "REQUEST_APPROVED" else "REQUEST_REJECTED",
                "${target.title} (${target.type.name})",
                c.note.ifBlank { "Reviewed by $actorName" }
            )
            return ok(s, if (c.approve) "Request approved & logged." else "Request rejected & logged.")
        }

        fun bindDevice(c: BindDevice): CommandOutcome {
            val emp = employee(c.employeeId) ?: return fail("Employee not found")
            if (emp.boundDeviceId != null) {
                return if (emp.boundDeviceId == c.deviceId) ok(snap, "Device verified.")
                else fail("Proxy Blocked: Account locked to device ${emp.boundDeviceId}. Ask Admin to reset device.")
            }
            val s = audit(
                snap.copy(employees = snap.employees.map { if (it.id == emp.id) it.copy(boundDeviceId = c.deviceId) else it }),
                "DEVICE_BOUND", "${emp.employeeCode} -> ${c.deviceId}", "Initial anti-proxy device binding registered.",
                actor = emp.fullName
            )
            return ok(s, "Device bound.")
        }

        fun resetDevice(c: ResetDevice): CommandOutcome {
            val emp = employee(c.employeeId) ?: return fail("Employee not found")
            val s = audit(
                snap.copy(employees = snap.employees.map { if (it.id == emp.id) it.copy(boundDeviceId = null) else it }),
                "DEVICE_RESET", "${emp.fullName} (${emp.employeeCode})",
                "Admin unlocked bound device so employee can register a new phone."
            )
            return ok(s, "Device binding reset. Employee can sign in from a new phone.")
        }

        fun updateGeofence(c: UpdateGeofence): CommandOutcome {
            val branch = snap.branches.firstOrNull { it.id == c.branchId } ?: return fail("Branch not found")
            val s = audit(
                snap.copy(branches = snap.branches.map {
                    if (it.id == c.branchId) it.copy(geofenceRadiusMeters = c.radiusMeters) else it
                }),
                "GEOFENCE_UPDATED", branch.name,
                "Radius updated from ${branch.geofenceRadiusMeters.toInt()}m to ${c.radiusMeters.toInt()}m"
            )
            return ok(s, "Branch geofence updated to ${c.radiusMeters.toInt()}m.")
        }

        fun addBranch(c: AddBranch): CommandOutcome {
            val name = c.name.trim()
            ManagementRules.validateBranch(name, c.latitude, c.longitude, c.radiusMeters)?.let { return fail(it) }
            if (snap.branches.any { it.name.equals(name, ignoreCase = true) }) return fail("A branch named $name already exists.")
            val branch = Branch(
                id = id("BR"),
                name = name,
                city = c.city.trim(),
                latitude = c.latitude,
                longitude = c.longitude,
                geofenceRadiusMeters = c.radiusMeters,
                officeWifiSsid = "${name.take(8).uppercase()}-OFFICE",
                qrCodeToken = "QR-${name.take(4).uppercase()}-${refNumber(env.id)}"
            )
            val s = audit(
                snap.copy(branches = snap.branches + branch),
                "BRANCH_CREATED", "${branch.name} (${branch.city})", "Geofence radius: ${c.radiusMeters.toInt()}m"
            )
            return ok(s, "Added new branch: $name")
        }

        fun manualOverride(c: ManualOverride): CommandOutcome {
            val emp = employee(c.employeeId) ?: return fail("Employee not found")
            val existing = todayRecord(c.employeeId)
            val updated = existing?.copy(
                status = c.status,
                overtimeMinutes = c.overtimeMinutes,
                note = "Admin override: ${c.reason}",
                synced = false
            ) ?: AttendanceRecord(
                id = id("ATT"),
                employeeId = c.employeeId,
                date = date,
                branchId = emp.branchId,
                checkInMinute = 8 * 60,
                checkOutMinute = 16 * 60 + c.overtimeMinutes,
                workedMinutes = 480 + c.overtimeMinutes,
                overtimeMinutes = c.overtimeMinutes,
                status = c.status,
                verificationMethod = VerificationMethod.PIN_CODE,
                synced = false,
                note = "Admin override: ${c.reason}"
            )
            val rest = snap.attendanceRecords.filterNot { it.employeeId == c.employeeId && it.date == date }
            val s = audit(
                snap.copy(attendanceRecords = listOf(updated) + rest),
                "MANUAL_ATTENDANCE_OVERRIDE", "${emp.fullName} (${emp.employeeCode})",
                "Status=${c.status}, OT=${c.overtimeMinutes}m • Reason: ${c.reason}"
            )
            return ok(s, "Attendance overridden and recorded in Audit Log.")
        }

        fun assignFieldTask(c: AssignFieldTask): CommandOutcome {
            val emp = employee(c.employeeId) ?: return fail("Employee not found")
            val task = FieldTask(
                id = id("TSK"),
                employeeId = c.employeeId,
                title = c.title,
                clientName = c.clientName,
                locationName = c.locationName,
                dueDate = date
            )
            val s = audit(
                snap.copy(fieldTasks = listOf(task) + snap.fieldTasks),
                "TASK_ASSIGNED", "${emp.fullName}: ${c.title}", "Client: ${c.clientName} (${c.locationName})"
            )
            return ok(s, "Field task assigned.")
        }

        fun advanceFieldTask(c: AdvanceFieldTask): CommandOutcome {
            if (snap.fieldTasks.none { it.id == c.taskId }) return fail("Task not found")
            val s = snap.copy(fieldTasks = snap.fieldTasks.map { task ->
                if (task.id != c.taskId) task else {
                    val next = when (task.status) {
                        FieldTaskStatus.ASSIGNED -> FieldTaskStatus.IN_PROGRESS
                        FieldTaskStatus.IN_PROGRESS, FieldTaskStatus.COMPLETED -> FieldTaskStatus.COMPLETED
                    }
                    task.copy(status = next, completionNote = c.note.ifBlank { task.completionNote })
                }
            })
            return ok(s, "Field task status updated.")
        }

        fun addSalafa(c: AddSalafa): CommandOutcome {
            val emp = employee(c.employeeId) ?: return fail("Employee not found")
            if (c.totalAmount <= 0 || c.monthlyInstallment <= 0) return fail("Amounts must be greater than zero.")
            val loan = AdvanceLoan(
                id = id("SLF"),
                employeeId = c.employeeId,
                totalAmount = c.totalAmount,
                monthlyInstallment = c.monthlyInstallment,
                remainingAmount = c.totalAmount,
                reason = c.reason,
                approvedDate = date
            )
            val s = audit(
                snap.copy(advances = listOf(loan) + snap.advances),
                "SALAFA_APPROVED", "${emp.fullName} • ${c.totalAmount} ${emp.salaryStructure.currency.code}",
                "Monthly installment: ${c.monthlyInstallment} • ${c.reason}"
            )
            return ok(s, "Salafa advance added; monthly installment linked to payroll.")
        }

        fun issueHrLetter(c: IssueHrLetter): CommandOutcome {
            val emp = employee(c.employeeId) ?: return fail("Employee not found")
            val letter = HrLetter(
                id = id("LTR"),
                employeeId = c.employeeId,
                type = c.type,
                issuedDate = date,
                referenceNo = "HR-${date.year}-${refNumber(env.id)}",
                summary = c.summary,
                issuedBy = actorName
            )
            val s = audit(
                snap.copy(hrLetters = listOf(letter) + snap.hrLetters),
                "HR_LETTER_ISSUED", "${c.type.name} -> ${emp.fullName}", "Ref: ${letter.referenceNo} • ${c.summary}"
            )
            return ok(s, "${c.type.name.replace('_', ' ')} issued (${letter.referenceNo}).")
        }

        fun addAsset(c: AddAsset): CommandOutcome {
            val emp = employee(c.employeeId) ?: return fail("Employee not found")
            val asset = CompanyAsset(
                id = id("AST"),
                employeeId = c.employeeId,
                assetTag = c.assetTag,
                category = c.category,
                modelName = c.modelName,
                assignedDate = date
            )
            val s = audit(
                snap.copy(assets = listOf(asset) + snap.assets),
                "ASSET_ASSIGNED", "${c.modelName} (${c.assetTag}) -> ${emp.fullName}", "Category: ${c.category.name}"
            )
            return ok(s, "Company asset assigned & logged.")
        }

        // ------------------------------------------------------------ people & shift management

        /** Returns an error if the profile is invalid for employee [selfId] (null = new employee). */
        fun validateProfile(p: EmployeeProfile, selfId: String?): String? {
            val others = snap.employees.filter { it.id != selfId }
            val code = p.employeeCode.trim()
            return when {
                code.isEmpty() -> "Employee code is required."
                code.contains(' ') -> "Employee code cannot contain spaces."
                p.fullName.isBlank() -> "Full name is required."
                others.any { it.employeeCode.equals(code, ignoreCase = true) } -> "Employee code $code is already used."
                p.email.isNotBlank() && others.any { it.email.equals(p.email.trim(), ignoreCase = true) } ->
                    "Email is already used by another employee."
                p.phone.isNotBlank() && others.any { it.phone.replace(" ", "") == p.phone.replace(" ", "") } ->
                    "Phone is already used by another employee."
                snap.branches.none { it.id == p.branchId } -> "Select a valid branch."
                snap.shifts.none { it.id == p.shiftId } -> "Select a valid shift."
                p.salaryStructure.basicSalary < 0 || p.salaryStructure.totalAllowances < 0 -> "Salary values cannot be negative."
                p.annualLeaveBalance < 0 || p.sickLeaveBalance < 0 || p.casualLeaveBalance < 0 -> "Leave balances cannot be negative."
                else -> null
            }
        }

        /** PIN format is checked for plain PINs; the server hashes before applying. */
        fun pinError(pin: String): String? =
            if (pin.startsWith("pbkdf2$")) null else ManagementRules.validatePin(pin)

        fun createEmployee(c: CreateEmployee): CommandOutcome {
            validateProfile(c.profile, null)?.let { return fail(it) }
            pinError(c.pin)?.let { return fail(it) }
            val emp = c.profile.applyTo(
                Employee(
                    id = id("EMP"), employeeCode = "", fullName = "", fullNameAr = "", fullNameBn = "",
                    email = "", phone = "", pinCode = c.pin, role = c.profile.role, department = "",
                    designation = "", branchId = c.profile.branchId, shiftId = c.profile.shiftId,
                    joiningDate = c.profile.joiningDate, boundDeviceId = null,
                    salaryStructure = c.profile.salaryStructure
                )
            )
            val s = audit(
                snap.copy(employees = snap.employees + emp),
                "EMPLOYEE_CREATED", "${emp.fullName} (${emp.employeeCode})", "Role: ${emp.role.name} • ${emp.designation}"
            )
            return ok(s, "Employee ${emp.employeeCode} added.")
        }

        fun updateEmployee(c: UpdateEmployee): CommandOutcome {
            val existing = employee(c.employeeId) ?: return fail("Employee not found")
            validateProfile(c.profile, existing.id)?.let { return fail(it) }
            val updated = c.profile.applyTo(existing)
            val s = audit(
                snap.copy(employees = snap.employees.map { if (it.id == existing.id) updated else it }),
                "EMPLOYEE_UPDATED", "${updated.fullName} (${updated.employeeCode})", "Profile updated."
            )
            return ok(s, "Saved ${updated.employeeCode}.")
        }

        fun setEmployeePin(c: SetEmployeePin): CommandOutcome {
            val emp = employee(c.employeeId) ?: return fail("Employee not found")
            pinError(c.pin)?.let { return fail(it) }
            val s = audit(
                snap.copy(employees = snap.employees.map { if (it.id == emp.id) it.copy(pinCode = c.pin) else it }),
                "PIN_RESET", "${emp.fullName} (${emp.employeeCode})", "Sign-in PIN changed."
            )
            return ok(s, "PIN updated for ${emp.employeeCode}.")
        }

        fun setEmployeeActive(c: SetEmployeeActive): CommandOutcome {
            val emp = employee(c.employeeId) ?: return fail("Employee not found")
            if (emp.active == c.active) return ok(snap, "No change.")
            val activeSupers = snap.employees.count { it.role == UserRole.SUPER_ADMIN && it.active }
            if (!c.active && emp.role == UserRole.SUPER_ADMIN && activeSupers <= 1) {
                return fail("Cannot deactivate the last active Super Admin.")
            }
            val s = audit(
                snap.copy(employees = snap.employees.map { if (it.id == emp.id) it.copy(active = c.active) else it }),
                if (c.active) "EMPLOYEE_REACTIVATED" else "EMPLOYEE_DEACTIVATED",
                "${emp.fullName} (${emp.employeeCode})",
                if (c.active) "Account re-enabled." else "Account disabled; sign-in blocked."
            )
            return ok(s, if (c.active) "${emp.employeeCode} reactivated." else "${emp.employeeCode} deactivated.")
        }

        fun upsertShift(c: UpsertShift): CommandOutcome {
            val sh = c.shift
            val error = when {
                sh.name.isBlank() -> "Shift name is required."
                sh.startMinute !in 0..1439 || sh.endMinute !in 0..1439 -> "Invalid start/end time."
                sh.startMinute == sh.endMinute -> "Start and end time cannot be the same."
                sh.gracePeriodMinutes !in 0..240 -> "Grace period must be 0-240 minutes."
                sh.requiredDailyMinutes !in 60..1440 -> "Required hours must be 1-24."
                sh.overtimeThresholdMinutes < 0 -> "Overtime threshold cannot be negative."
                sh.regularOvertimeMultiplier < 1.0 || sh.holidayOvertimeMultiplier < 1.0 -> "Overtime multipliers must be at least 1.0."
                sh.weeklyOffDays.size >= 7 -> "At least one working day is required."
                sh.type == ShiftType.SPLIT && (sh.splitSecondStartMinute == null || sh.splitSecondEndMinute == null) ->
                    "Split shift needs a second period."
                else -> null
            }
            if (error != null) return fail(error)
            val isNew = sh.id.isBlank()
            if (!isNew && snap.shifts.none { it.id == sh.id }) return fail("Shift not found")
            val saved = if (isNew) sh.copy(id = id("SH"), name = sh.name.trim()) else sh.copy(name = sh.name.trim())
            val shifts = if (isNew) snap.shifts + saved else snap.shifts.map { if (it.id == saved.id) saved else it }
            val s = audit(
                snap.copy(shifts = shifts),
                if (isNew) "SHIFT_CREATED" else "SHIFT_UPDATED", saved.name,
                "${ManagementRules.formatClock(saved.startMinute)}-${ManagementRules.formatClock(saved.endMinute)}, grace ${saved.gracePeriodMinutes}m"
            )
            return ok(s, if (isNew) "Shift '${saved.name}' created." else "Shift '${saved.name}' saved.")
        }

        fun deleteShift(c: DeleteShift): CommandOutcome {
            val sh = snap.shifts.firstOrNull { it.id == c.shiftId } ?: return fail("Shift not found")
            val users = snap.employees.count { it.shiftId == sh.id }
            if (users > 0) return fail("Shift is assigned to $users employee(s). Move them to another shift first.")
            if (snap.shifts.size <= 1) return fail("At least one shift must remain.")
            val s = audit(snap.copy(shifts = snap.shifts.filterNot { it.id == sh.id }), "SHIFT_DELETED", sh.name, "Shift removed.")
            return ok(s, "Shift '${sh.name}' deleted.")
        }

        fun updateBranch(c: UpdateBranch): CommandOutcome {
            val b = c.branch
            val old = snap.branches.firstOrNull { it.id == b.id } ?: return fail("Branch not found")
            val name = b.name.trim()
            ManagementRules.validateBranch(name, b.latitude, b.longitude, b.geofenceRadiusMeters)?.let { return fail(it) }
            if (snap.branches.any { it.id != b.id && it.name.equals(name, ignoreCase = true) }) {
                return fail("A branch named $name already exists.")
            }
            val saved = b.copy(name = name, city = b.city.trim(), officeWifiSsid = b.officeWifiSsid.trim(), qrCodeToken = b.qrCodeToken.trim())
            val moved = old.latitude != saved.latitude || old.longitude != saved.longitude
            val s = audit(
                snap.copy(branches = snap.branches.map { if (it.id == saved.id) saved else it }),
                "BRANCH_UPDATED", "${saved.name} (${saved.city})",
                (if (moved) "Location moved to ${saved.latitude}, ${saved.longitude}. " else "") +
                    "Geofence ${saved.geofenceRadiusMeters.toInt()}m"
            )
            return ok(s, "Branch ${saved.name} saved.")
        }

        fun deleteBranch(c: DeleteBranch): CommandOutcome {
            val b = snap.branches.firstOrNull { it.id == c.branchId } ?: return fail("Branch not found")
            val users = snap.employees.count { it.branchId == b.id }
            if (users > 0) return fail("Branch has $users employee(s). Move them to another branch first.")
            if (snap.branches.size <= 1) return fail("At least one branch must remain.")
            val s = audit(snap.copy(branches = snap.branches.filterNot { it.id == b.id }), "BRANCH_DELETED", b.name, "Branch removed.")
            return ok(s, "Branch ${b.name} deleted.")
        }

        fun reviewFace(c: ReviewFace): CommandOutcome {
            val rec = snap.attendanceRecords.firstOrNull { it.id == c.recordId } ?: return fail("Record not found")
            if (rec.selfiePhotoId == null) return fail("This check-in has no selfie.")
            val emp = employee(rec.employeeId)
            val review = if (c.approved) FaceReview.APPROVED else FaceReview.FLAGGED
            val s = audit(
                snap.copy(attendanceRecords = snap.attendanceRecords.map { if (it.id == rec.id) it.copy(faceReview = review) else it }),
                if (c.approved) "FACE_APPROVED" else "FACE_FLAGGED",
                "${emp?.fullName ?: rec.employeeId} • ${rec.date}",
                if (c.approved) "Selfie matches reference photo." else "Selfie does NOT match — possible proxy attendance."
            )
            return ok(s, if (c.approved) "Marked as verified." else "Marked as suspicious and logged.")
        }

        fun resetFace(c: ResetFace): CommandOutcome {
            val emp = employee(c.employeeId) ?: return fail("Employee not found")
            val s = audit(
                snap.copy(employees = snap.employees.map { if (it.id == emp.id) it.copy(facePhotoId = null) else it }),
                "FACE_RESET", "${emp.fullName} (${emp.employeeCode})", "Reference face photo removed."
            )
            return ok(s, "Face photo removed. Add a new photo for this employee.")
        }

        fun enrollFace(c: EnrollFace): CommandOutcome {
            val emp = employee(c.employeeId) ?: return fail("Employee not found")
            if (c.photoId.isBlank()) return fail("Photo is missing.")
            val s = audit(
                snap.copy(employees = snap.employees.map { if (it.id == emp.id) it.copy(facePhotoId = c.photoId) else it }),
                "FACE_ENROLLED", "${emp.fullName} (${emp.employeeCode})", "Reference face photo added by HR."
            )
            return ok(s, "Face photo saved.")
        }

        fun setBreakFaceVerification(c: SetBreakFaceVerification): CommandOutcome {
            val s = audit(
                snap.copy(breakFaceVerificationRequired = c.required),
                "BREAK_FACE_POLICY", if (c.required) "Break face check ON" else "Break face check OFF",
                "Face check for breaks ${if (c.required) "required" else "not required"}."
            )
            return ok(s, if (c.required) "Face check for breaks is now on." else "Face check for breaks is now off.")
        }

        fun setFaceVerification(c: SetFaceVerification): CommandOutcome {
            val s = audit(
                snap.copy(faceVerificationRequired = c.required),
                "FACE_POLICY", if (c.required) "Face verification ON" else "Face verification OFF",
                "Check-in face verification ${if (c.required) "required" else "optional"}."
            )
            return ok(s, if (c.required) "Face verification is now required." else "Face verification is now optional.")
        }

        fun updateCompanyName(c: UpdateCompanyName): CommandOutcome {
            val name = c.companyName.trim()
            if (name.isEmpty()) return fail("Company name is required.")
            val s = audit(snap.copy(companyName = name), "COMPANY_RENAMED", name, "Previously: ${snap.companyName}")
            return ok(s, "Company name updated.")
        }

        fun broadcastNotice(c: BroadcastNotice): CommandOutcome {
            if (c.title.isBlank()) return fail("Notice title is required.")
            val channels = c.channels.ifEmpty { setOf(NotificationChannel.PUSH) }
            val notice = NoticeItem(
                id = id("NTC"),
                title = c.title,
                body = c.body,
                targetBranchId = c.targetBranchId,
                channels = channels,
                dateLabel = env.timestampLabel,
                authorName = actorName
            )
            val s = audit(
                snap.copy(notices = listOf(notice) + snap.notices),
                "NOTICE_BROADCAST", c.title, "Channels: ${channels.joinToString { it.name }}"
            )
            return ok(s, "Notice broadcast via ${channels.joinToString { it.name }}.")
        }
    }
}
