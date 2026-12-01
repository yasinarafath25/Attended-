package com.company.attendants.sync

import com.company.attendants.data.repository.SnapshotJson
import com.company.attendants.data.seed.DemoSeedData
import com.company.attendants.domain.model.AttendanceStatus
import com.company.attendants.domain.model.RequestStatus
import com.company.attendants.domain.model.RequestType
import com.company.attendants.domain.model.VerificationMethod
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CommandReducerTest {
    // A Monday (Riyadh HQ day shift works Mon)
    private val day = LocalDate(2026, 11, 30)
    private val seed = DemoSeedData.create(day)

    private fun env(id: String, actor: String, cmd: AttendanceCommand) =
        CommandEnvelope(id = id, actorId = actor, date = day, timestampLabel = "$day 09:00", command = cmd)

    private val riyadhCheckIn = AttendanceCommand.CheckIn(
        employeeId = "EMP-01", minuteOfDay = 8 * 60 + 40, verificationMethod = VerificationMethod.FINGERPRINT,
        latitude = 24.7136, longitude = 46.6753, isMockLocation = false, isFieldRemote = false,
        selfiePhotoId = "PH-test", livenessPassed = true
    )

    @Test
    fun checkInThenCheckOutComputesWorkedTime() {
        val a = CommandReducer.apply(seed, env("c1", "EMP-01", riyadhCheckIn))
        assertTrue(a.ok, a.message)
        val rec = a.snapshot.attendanceRecords.first { it.employeeId == "EMP-01" && it.date == day }
        assertEquals("ATT-c1", rec.id)
        assertEquals(AttendanceStatus.LATE, rec.status) // 08:40 > 08:00 + 15 grace
        assertEquals(25, rec.lateMinutes)

        // Breaks: no face check by default (one tap)...
        val plain = CommandReducer.apply(a.snapshot, env("b00", "EMP-01", AttendanceCommand.ToggleBreak("EMP-01", 12 * 60)))
        assertTrue(plain.ok, plain.message)
        // ...only employees cannot change the rule; HR turns it on -> face check when going and coming back.
        val worker = seed.employees.first { it.id == "EMP-02" }
        assertTrue(CommandReducer.authorize(seed, worker, AttendanceCommand.SetBreakFaceVerification(true)) != null)
        val strict = CommandReducer.apply(a.snapshot, env("pol", "EMP-03", AttendanceCommand.SetBreakFaceVerification(true)))
        assertTrue(strict.snapshot.breakFaceVerificationRequired)
        assertFalse(CommandReducer.apply(strict.snapshot, env("b0", "EMP-01", AttendanceCommand.ToggleBreak("EMP-01", 13 * 60))).ok)
        val goOut = CommandReducer.apply(strict.snapshot, env("b1", "EMP-01",
            AttendanceCommand.ToggleBreak("EMP-01", 13 * 60, selfiePhotoId = "PH-b1", livenessPassed = true)))
        assertTrue(goOut.ok, goOut.message)
        val back = CommandReducer.apply(goOut.snapshot, env("b2", "EMP-01",
            AttendanceCommand.ToggleBreak("EMP-01", 13 * 60 + 30, selfiePhotoId = "PH-b2", livenessPassed = true)))
        assertTrue(back.ok, back.message)
        val brk = back.snapshot.attendanceRecords.first { it.id == "ATT-c1" }.breaks.single()
        assertEquals("PH-b1", brk.startSelfiePhotoId)
        assertEquals("PH-b2", brk.endSelfiePhotoId)
        assertEquals(30, brk.durationMinutes(0))

        // Leaving also needs the face check.
        assertFalse(CommandReducer.apply(a.snapshot, env("c2x", "EMP-01", AttendanceCommand.CheckOut("EMP-01", 17 * 60))).ok)
        val b = CommandReducer.apply(a.snapshot, env("c2", "EMP-01",
            AttendanceCommand.CheckOut("EMP-01", 17 * 60, selfiePhotoId = "PH-out", livenessPassed = true, faceMatchScore = 0.8)))
        assertTrue(b.ok, b.message)
        assertEquals("PH-out", b.snapshot.attendanceRecords.first { it.id == "ATT-c1" }.checkOutSelfiePhotoId)
        assertEquals(500, b.snapshot.attendanceRecords.first { it.id == "ATT-c1" }.workedMinutes)
    }

    @Test
    fun faceRulesEnrollReviewAndPolicy() {
        // No selfie / no liveness -> rejected while the company requires face verification.
        assertFalse(CommandReducer.apply(seed, env("f1", "EMP-01", riyadhCheckIn.copy(selfiePhotoId = null))).ok)
        assertFalse(CommandReducer.apply(seed, env("f2", "EMP-01", riyadhCheckIn.copy(livenessPassed = false))).ok)
        // Device Face ID (iPhone) satisfies the rule without a selfie.
        assertTrue(CommandReducer.apply(seed, env("f3", "EMP-01",
            riyadhCheckIn.copy(selfiePhotoId = null, livenessPassed = false, verificationMethod = VerificationMethod.FACE_BIOMETRIC))).ok)

        // HR registers the reference photo; employees cannot.
        val emp = seed.employees.first { it.id == "EMP-02" }
        assertTrue(CommandReducer.authorize(seed, emp, AttendanceCommand.EnrollFace("EMP-01", "PH-ref1")) != null)
        val enrolled = CommandReducer.apply(seed, env("f3b", "EMP-03", AttendanceCommand.EnrollFace("EMP-01", "PH-ref1")))
        assertTrue(enrolled.ok, enrolled.message)
        assertEquals("PH-ref1", enrolled.snapshot.employees.first { it.id == "EMP-01" }.facePhotoId)
        assertEquals("FACE_ENROLLED", enrolled.snapshot.auditLogs.first().action)

        // A selfie check-in never replaces the HR photo; a server-matched one is approved automatically.
        val first = CommandReducer.apply(enrolled.snapshot, env("f4", "EMP-01", riyadhCheckIn.copy(faceMatchScore = 0.71)))
        assertTrue(first.ok, first.message)
        assertEquals("PH-ref1", first.snapshot.employees.first { it.id == "EMP-01" }.facePhotoId)
        val matched = first.snapshot.attendanceRecords.first { it.employeeId == "EMP-01" && it.date == day }
        assertEquals(com.company.attendants.domain.model.FaceReview.APPROVED, matched.faceReview)
        assertEquals(0.71, matched.faceMatchScore)

        // HR flags the check-in selfie.
        val recId = first.snapshot.attendanceRecords.first { it.employeeId == "EMP-01" && it.date == day }.id
        val flagged = CommandReducer.apply(first.snapshot, env("f5", "EMP-03", AttendanceCommand.ReviewFace(recId, approved = false)))
        assertEquals(com.company.attendants.domain.model.FaceReview.FLAGGED,
            flagged.snapshot.attendanceRecords.first { it.id == recId }.faceReview)

        // Reset clears the reference photo; employees cannot do it.
        assertTrue(CommandReducer.authorize(seed, emp, AttendanceCommand.ResetFace("EMP-01")) != null)
        val reset = CommandReducer.apply(flagged.snapshot, env("f6", "EMP-03", AttendanceCommand.ResetFace("EMP-01")))
        assertEquals(null, reset.snapshot.employees.first { it.id == "EMP-01" }.facePhotoId)

        // Policy off -> fingerprint-only check-in allowed.
        val off = CommandReducer.apply(seed, env("f7", "EMP-03", AttendanceCommand.SetFaceVerification(false))).snapshot
        assertTrue(CommandReducer.apply(off, env("f8", "EMP-01", riyadhCheckIn.copy(selfiePhotoId = null, livenessPassed = false))).ok)
    }

    @Test
    fun mockGpsIsBlockedAndAudited() {
        val out = CommandReducer.apply(seed, env("m1", "EMP-01", riyadhCheckIn.copy(isMockLocation = true)))
        assertFalse(out.ok)
        assertEquals("MOCK_GPS_ALERT", out.snapshot.auditLogs.first().action)
    }

    @Test
    fun outsideGeofenceIsRejectedForOfficeStaff() {
        val out = CommandReducer.apply(seed, env("g1", "EMP-01", riyadhCheckIn.copy(latitude = 25.0)))
        assertFalse(out.ok)
    }

    @Test
    fun sameCommandGivesSameResultOnBothSides() {
        val cmd = env("same", "EMP-02", AttendanceCommand.SubmitRequest("EMP-02", RequestType.LEAVE_SICK, "Flu", "", day, day))
        assertEquals(CommandReducer.apply(seed, cmd).snapshot, CommandReducer.apply(seed, cmd).snapshot)
    }

    @Test
    fun approvalDeductsLeaveBalance() {
        val sub = CommandReducer.apply(seed, env("r1", "EMP-02", AttendanceCommand.SubmitRequest("EMP-02", RequestType.LEAVE_SICK, "Flu", "", day, day)))
        val rev = CommandReducer.apply(sub.snapshot, env("r2", "EMP-03", AttendanceCommand.ReviewRequest("REQ-r1", approve = true)))
        assertTrue(rev.ok)
        assertEquals(RequestStatus.APPROVED, rev.snapshot.requests.first { it.id == "REQ-r1" }.status)
        assertEquals(13, rev.snapshot.employees.first { it.id == "EMP-02" }.sickLeaveBalance)
        val again = CommandReducer.apply(rev.snapshot, env("r3", "EMP-03", AttendanceCommand.ReviewRequest("REQ-r1", approve = false)))
        assertFalse(again.ok)
    }

    @Test
    fun multiDayLeaveDeductsEveryDay() {
        val sub = CommandReducer.apply(seed, env("m1", "EMP-02",
            AttendanceCommand.SubmitRequest("EMP-02", RequestType.LEAVE_ANNUAL, "Trip", "", day, LocalDate(2026, 12, 2))))
        val rev = CommandReducer.apply(sub.snapshot, env("m2", "EMP-03", AttendanceCommand.ReviewRequest("REQ-m1", approve = true)))
        assertEquals(21 - 3, rev.snapshot.employees.first { it.id == "EMP-02" }.annualLeaveBalance) // Nov 30 .. Dec 2
    }

    @Test
    fun employeesCannotRunAdminCommandsOrActForOthers() {
        val emp = seed.employees.first { it.id == "EMP-02" }
        assertNotNull(CommandReducer.authorize(seed, emp, AttendanceCommand.ResetDevice("EMP-02")))
        assertNotNull(CommandReducer.authorize(seed, emp, riyadhCheckIn))
        assertNull(CommandReducer.authorize(seed, emp, riyadhCheckIn.copy(employeeId = "EMP-02")))
        val admin = seed.employees.first { it.id == "EMP-01" }
        assertNull(CommandReducer.authorize(seed, admin, AttendanceCommand.ResetDevice("EMP-02")))
    }

    @Test
    fun employeeViewSeesOnlyOwnDataAndNoPins() {
        val emp = seed.employees.first { it.id == "EMP-02" }
        val view = SnapshotVisibility.forViewer(seed, emp)
        assertEquals(listOf("EMP-02"), view.employees.map { it.id })
        assertTrue(view.attendanceRecords.all { it.employeeId == "EMP-02" })
        assertTrue(view.auditLogs.isEmpty())
        assertEquals("", view.employees.single().pinCode)
    }

    @Test
    fun envelopesRoundTripAsJson() {
        val e = env("j1", "EMP-01", riyadhCheckIn)
        val json = SnapshotJson.encodeToString(SyncRequest.serializer(), SyncRequest(listOf(e)))
        assertEquals(e, SnapshotJson.decodeFromString(SyncRequest.serializer(), json).commands.single())
    }
}
