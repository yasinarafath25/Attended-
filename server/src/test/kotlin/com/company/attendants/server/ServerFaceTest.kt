package com.company.attendants.server

import com.company.attendants.data.repository.SnapshotJson
import com.company.attendants.domain.model.FaceReview
import com.company.attendants.domain.model.VerificationMethod
import com.company.attendants.sync.ApiRoutes
import com.company.attendants.sync.AttendanceCommand
import com.company.attendants.sync.CommandEnvelope
import com.company.attendants.sync.FaceCheckResponse
import com.company.attendants.sync.FaceVerifyResponse
import com.company.attendants.sync.LoginRequest
import com.company.attendants.sync.LoginResponse
import com.company.attendants.sync.SyncRequest
import com.company.attendants.sync.SyncResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfByte
import org.opencv.core.MatOfInt
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Full anti-proxy flow over HTTP with the real OpenCV matcher: HR photo -> live photo -> attendance or not. */
class ServerFaceTest {
    private val matcher = OpenCvFaceMatcher(File("models"))

    private fun jpeg(m: Mat): ByteArray {
        val out = MatOfByte()
        Imgcodecs.imencode(".jpg", m, out, MatOfInt(Imgcodecs.IMWRITE_JPEG_QUALITY, 70))
        return out.toArray()
    }

    private fun photo(name: String) = File("src/test/resources/faces/$name").readBytes()

    /** Same face, new "shot": mirrored like a phone selfie, smaller and darker. */
    private fun liveShot(name: String): ByteArray {
        val src = Imgcodecs.imdecode(MatOfByte(*photo(name)), Imgcodecs.IMREAD_COLOR)
        val f = Mat().also { Core.flip(src, it, 1) }
        val s = Mat().also { Imgproc.resize(f, it, Size(), 0.6, 0.6, Imgproc.INTER_AREA) }
        val d = Mat().also { s.convertTo(it, -1, 0.85, -12.0) }
        return jpeg(d)
    }

    private fun blank() = jpeg(Mat(300, 300, CvType.CV_8UC3, Scalar(190.0, 190.0, 190.0)))

    private fun ApplicationTestBuilder.jsonClient(): HttpClient = createClient {
        install(ContentNegotiation) { json(SnapshotJson) }
    }

    private suspend fun HttpClient.login(code: String, pin: String, device: String): LoginResponse =
        post(ApiRoutes.LOGIN) {
            contentType(ContentType.Application.Json)
            setBody(LoginRequest(code, pin, device))
        }.body()

    private suspend fun HttpClient.upload(token: String, id: String, bytes: ByteArray) {
        val status = post("${ApiRoutes.PHOTOS}/$id") {
            bearerAuth(token); contentType(ContentType.Image.JPEG); setBody(bytes)
        }.status
        assertEquals(HttpStatusCode.NoContent, status)
    }

    private suspend fun HttpClient.sync(token: String, actor: String, id: String, command: AttendanceCommand): SyncResponse =
        post(ApiRoutes.SYNC) {
            bearerAuth(token)
            contentType(ContentType.Application.Json)
            setBody(SyncRequest(listOf(CommandEnvelope(id, actor, kotlinx.datetime.LocalDate(2026, 12, 1), "2026-12-01 08:00", command))))
        }.body()

    @Test
    fun onlyTheRegisteredFaceCanCheckIn() = testApplication {
        application { attendantsModule(AttendanceService(InMemoryServerStore(), faceMatcher = matcher)) }
        val client = jsonClient()
        val hr = client.login("HR002", "2222", "PHONE-HR")
        val emp = client.login("EMP101", "1111", "PHONE-A")
        assertTrue(emp.snapshot.serverFaceMatching)
        val me = emp.snapshot.employees.first { it.id == emp.employeeId }
        val branch = emp.snapshot.branches.first { it.id == me.branchId }

        // HR: a photo without a face is refused, a clear one is accepted.
        suspend fun check(bytes: ByteArray): FaceCheckResponse = client.post(ApiRoutes.FACE_CHECK) {
            bearerAuth(hr.token); contentType(ContentType.Image.JPEG); setBody(bytes)
        }.body()
        assertFalse(check(blank()).ok)
        assertTrue(check(photo("lena.jpg")).ok)
        // Employees cannot use the HR check.
        assertEquals(HttpStatusCode.Forbidden, client.post(ApiRoutes.FACE_CHECK) {
            bearerAuth(emp.token); contentType(ContentType.Image.JPEG); setBody(photo("lena.jpg"))
        }.status)

        val checkIn = AttendanceCommand.CheckIn(
            employeeId = me.id, minuteOfDay = 8 * 60, verificationMethod = VerificationMethod.LIVE_SELFIE,
            latitude = branch.latitude, longitude = branch.longitude, isMockLocation = false, isFieldRemote = false,
            selfiePhotoId = "PH-live0001", livenessPassed = true
        )

        // No HR photo yet -> no attendance.
        client.upload(emp.token, "PH-live0001", liveShot("lena.jpg"))
        val noRef = client.sync(emp.token, me.id, "c-noref", checkIn).results.single()
        assertFalse(noRef.ok)
        assertEquals(FaceMatcher.MSG_NO_REFERENCE, noRef.message)

        // HR registers the employee's photo (a blank photo is refused).
        client.upload(hr.token, "PH-blank001", blank())
        assertFalse(client.sync(hr.token, hr.employeeId, "e-blank", AttendanceCommand.EnrollFace(me.id, "PH-blank001")).results.single().ok)
        client.upload(hr.token, "PH-ref00001", photo("lena.jpg"))
        val enrolled = client.sync(hr.token, hr.employeeId, "e-ok", AttendanceCommand.EnrollFace(me.id, "PH-ref00001")).results.single()
        assertTrue(enrolled.ok, enrolled.message)

        // Instant check on the phone.
        suspend fun verify(bytes: ByteArray): FaceVerifyResponse = client.post(ApiRoutes.FACE_VERIFY) {
            bearerAuth(emp.token); contentType(ContentType.Image.JPEG); setBody(bytes)
        }.body()
        assertFalse(verify(liveShot("messi5.jpg")).match)
        assertTrue(verify(liveShot("lena.jpg")).match)

        // Someone else in front of the camera -> refused + security alert for HR.
        client.upload(emp.token, "PH-proxy001", liveShot("messi5.jpg"))
        val proxy = client.sync(emp.token, me.id, "c-proxy", checkIn.copy(selfiePhotoId = "PH-proxy001")).results.single()
        assertFalse(proxy.ok)
        val hrView = client.sync(hr.token, hr.employeeId, "noop-1", AttendanceCommand.RecordAudit("TEST", "t", "t")).snapshot
        assertTrue(hrView.auditLogs.any { it.action == "FACE_MISMATCH" })
        assertTrue(hrView.attendanceRecords.none { it.employeeId == me.id && it.selfiePhotoId == "PH-proxy001" })

        // The right person -> attendance recorded and auto-approved. A forged score from the phone is replaced.
        val good = client.sync(emp.token, me.id, "c-good", checkIn.copy(faceMatchScore = 0.999))
        assertTrue(good.results.single().ok, good.results.single().message)
        val rec = good.snapshot.attendanceRecords.first { it.selfiePhotoId == "PH-live0001" }
        assertEquals(FaceReview.APPROVED, rec.faceReview)
        assertNotEquals(0.999, rec.faceMatchScore)
        assertTrue((rec.faceMatchScore ?: 0.0) >= OpenCvFaceMatcher.DEFAULT_THRESHOLD)

        // Breaks: by default no face check (one tap), even with matching on.
        assertTrue(client.sync(emp.token, me.id, "p-go", AttendanceCommand.ToggleBreak(me.id, 12 * 60)).results.single().ok)
        assertTrue(client.sync(emp.token, me.id, "p-back", AttendanceCommand.ToggleBreak(me.id, 12 * 60 + 10)).results.single().ok)
        // HR turns on "face check for breaks" -> face check when going AND when coming back.
        assertTrue(client.sync(hr.token, hr.employeeId, "pol-on", AttendanceCommand.SetBreakFaceVerification(true)).results.single().ok)
        assertFalse(client.sync(emp.token, me.id, "p-noface", AttendanceCommand.ToggleBreak(me.id, 12 * 60 + 30)).results.single().ok)
        val brk = AttendanceCommand.ToggleBreak(me.id, 13 * 60, selfiePhotoId = "PH-brk0proxy", livenessPassed = true)
        client.upload(emp.token, "PH-brk0proxy", liveShot("messi5.jpg"))
        assertFalse(client.sync(emp.token, me.id, "b-proxy", brk).results.single().ok)
        client.upload(emp.token, "PH-brk0go", liveShot("lena.jpg"))
        assertTrue(client.sync(emp.token, me.id, "b-go", brk.copy(selfiePhotoId = "PH-brk0go")).results.single().ok)
        client.upload(emp.token, "PH-brk1proxy", liveShot("messi5.jpg"))
        assertFalse(client.sync(emp.token, me.id, "b-back-proxy",
            brk.copy(minuteOfDay = 13 * 60 + 40, selfiePhotoId = "PH-brk1proxy")).results.single().ok)
        client.upload(emp.token, "PH-brk0back", liveShot("lena.jpg"))
        val back = client.sync(emp.token, me.id, "b-back", brk.copy(minuteOfDay = 13 * 60 + 40, selfiePhotoId = "PH-brk0back"))
        assertTrue(back.results.single().ok, back.results.single().message)
        val breakLog = back.snapshot.attendanceRecords.first { it.selfiePhotoId == "PH-live0001" }.breaks.last()
        assertEquals("PH-brk0go", breakLog.startSelfiePhotoId)
        assertEquals("PH-brk0back", breakLog.endSelfiePhotoId)
        assertTrue((breakLog.endFaceMatchScore ?: 0.0) >= OpenCvFaceMatcher.DEFAULT_THRESHOLD)

        // Leaving needs the same face check: someone else cannot check the employee out.
        val checkOut = AttendanceCommand.CheckOut(me.id, 17 * 60, selfiePhotoId = "PH-out0proxy", livenessPassed = true)
        client.upload(emp.token, "PH-out0proxy", liveShot("messi5.jpg"))
        assertFalse(client.sync(emp.token, me.id, "o-proxy", checkOut).results.single().ok)
        // Without a photo at all -> refused.
        assertFalse(client.sync(emp.token, me.id, "o-none", checkOut.copy(selfiePhotoId = null, livenessPassed = false)).results.single().ok)
        // The right person -> checked out, score from the server.
        client.upload(emp.token, "PH-out0good", liveShot("lena.jpg"))
        val out = client.sync(emp.token, me.id, "o-good", checkOut.copy(selfiePhotoId = "PH-out0good", faceMatchScore = 0.999))
        assertTrue(out.results.single().ok, out.results.single().message)
        val closed = out.snapshot.attendanceRecords.first { it.selfiePhotoId == "PH-live0001" }
        assertEquals("PH-out0good", closed.checkOutSelfiePhotoId)
        assertTrue(closed.checkOutMinute != null)
        assertNotEquals(0.999, closed.checkOutFaceMatchScore)
        assertTrue((closed.checkOutFaceMatchScore ?: 0.0) >= OpenCvFaceMatcher.DEFAULT_THRESHOLD)
    }

    @Test
    fun withoutMatcherSelfiesAreKeptForReviewOnly() = testApplication {
        application { attendantsModule(AttendanceService(InMemoryServerStore())) }
        val client = jsonClient()
        val emp = client.login("EMP101", "1111", "PHONE-A")
        assertFalse(emp.snapshot.serverFaceMatching)
        val verify: FaceVerifyResponse = client.post(ApiRoutes.FACE_VERIFY) {
            bearerAuth(emp.token); contentType(ContentType.Image.JPEG); setBody(photo("lena.jpg"))
        }.body()
        assertFalse(verify.enabled)
    }
}
